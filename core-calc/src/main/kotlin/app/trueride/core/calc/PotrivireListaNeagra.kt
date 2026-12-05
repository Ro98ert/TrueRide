package app.trueride.core.calc

enum class MotivRapid { GROPI, INCHISA, NU_VREAU }

/** Textul scris de șofer rămâne pe telefon; reprezentarea pentru jurnal este mascată. */
data class MotivLoc(val rapid: MotivRapid?, val text: String?) {
    override fun toString() = "MotivLoc(mascat)"
}

/** Stradă sau zonă salvată de șofer pe lista de locuri evitate. */
sealed interface LocEvitat {
    val id: Long
    val motiv: MotivLoc

    /** Cuvintele străzii și orașul sunt deja normalizate prin [NormalizareAdresa]. */
    data class Strada(
        override val id: Long,
        val cuvinte: List<String>,
        val oras: String,
        override val motiv: MotivLoc,
    ) : LocEvitat {
        override fun toString() = "Strada(mascat)"
    }

    data class Zona(
        override val id: Long,
        val centru: PunctGeo,
        val razaM: Int,
        override val motiv: MotivLoc,
        val strada: List<String>? = null,
        val oras: String? = null,
    ) : LocEvitat {
        override fun toString() = "Zona(mascat)"
    }
}

enum class CapatOferta { PRELUARE, DESTINATIE }

/** Un capăt al ofertei: textul citit (null = necitit) și punctul de la server (null = fără). */
data class CapatCitit(val text: String?, val punct: PunctGeo?) {
    override fun toString() = "CapatCitit(mascat)"
}

enum class Incredere { POSIBIL, SIGUR }

sealed interface VerificareLista {
    data class Avertizare(
        val capete: Set<CapatOferta>,
        val motiv: MotivLoc,
        val niveluri: Map<CapatOferta, Incredere> = capete.associateWith { Incredere.SIGUR },
    ) : VerificareLista
    data object Neverificata : VerificareLista
}

/** Toleranța GPS/TomTom peste raza zonei; aleasă, nu derivată (D-559.1 pct. 2). */
const val TOLERANTA_ZONA_M = 75

object PotrivireListaNeagra {
    /**
     * null = nimic de arătat; [locuri] null = lista încă necitită.
     * [index] null lasă străzile neverificate. [zoneInCurs] omite complet zonele
     * cât timp ruta cardului este încă în zbor. O potrivire are prioritate față de neverificat.
     */
    fun verifica(
        locuri: List<LocEvitat>?,
        preluare: CapatCitit,
        destinatie: CapatCitit,
        index: IndexLocalitati?,
        zoneInCurs: Boolean = false,
    ): VerificareLista? {
        if (locuri == null) return VerificareLista.Neverificata
        if (locuri.isEmpty()) return null

        val niveluri = mutableMapOf<CapatOferta, Incredere>()
        var motiv: MotivLoc? = null
        var nivelMotiv: Incredere? = null
        var neverificata = false
        for ((capat, citit) in listOf(CapatOferta.PRELUARE to preluare, CapatOferta.DESTINATIE to destinatie)) {
            for (loc in locuri) {
                val rezultat = nivelLoc(loc, citit, index, zoneInCurs)
                if (rezultat.neverificat) neverificata = true
                val nivel = rezultat.nivel ?: continue
                niveluri[capat] = maxOf(nivel, niveluri[capat] ?: nivel)
                // Motivul arătat e al primului loc cu nivelul cel mai mare (D-559.1 pct. 1).
                if (nivelMotiv == null || nivel > nivelMotiv) {
                    nivelMotiv = nivel
                    motiv = loc.motiv
                }
            }
        }
        return motiv?.let { VerificareLista.Avertizare(niveluri.keys.toSet(), it, niveluri.toMap()) }
            ?: if (neverificata) VerificareLista.Neverificata else null
    }

    private class NivelLoc(val nivel: Incredere?, val neverificat: Boolean)

    private fun nivelLoc(loc: LocEvitat, citit: CapatCitit, index: IndexLocalitati?, zoneInCurs: Boolean): NivelLoc =
        when (loc) {
            is LocEvitat.Strada -> if (citit.text == null || index == null) {
                NivelLoc(null, neverificat = true)
            } else {
                NivelLoc(nivelStrada(loc.cuvinte, loc.oras, citit.text, index), neverificat = false)
            }
            is LocEvitat.Zona -> {
                // Strada zonei e o singură metodă: singură dă cel mult „posibil”.
                val text = if (loc.strada == null || citit.text == null || index == null) {
                    null
                } else {
                    nivelStrada(loc.strada, loc.oras.orEmpty(), citit.text, index)?.let { Incredere.POSIBIL }
                }
                // Cât ruta e în zbor se sare doar punctul; strada zonei se verifică pe text.
                val punct = citit.punct?.takeUnless { zoneInCurs }
                    ?.let { nivelZona(Distanta.metri(it, loc.centru), loc.razaM) }
                // Text + punct din aceeași zonă se confirmă reciproc (D-559 pct. 2).
                val nivel = if (text != null && punct != null) Incredere.SIGUR else punct ?: text
                NivelLoc(nivel, neverificat = !zoneInCurs && citit.punct == null)
            }
        }

    /** Raza strictă dă „sigur”; banda de min(75 m, rază) peste ea dă „posibil” (D-559.1 pct. 2). */
    internal fun nivelZona(distantaM: Double, razaM: Int): Incredere? = when {
        distantaM <= razaM -> Incredere.SIGUR
        distantaM <= razaM + minOf(TOLERANTA_ZONA_M, razaM) -> Incredere.POSIBIL
        else -> null
    }

    internal fun aceeasiStrada(
        loc: List<String>,
        citita: List<String>,
        index: IndexLocalitati = IndexLocalitati(emptyList()),
    ): Incredere? = potrivireStrada(loc, citita, index)?.nivel

    /** Numele potrivit: câte cuvinte citite a consumat și dacă a avut nevoie de o relaxare. */
    private class Nume(val consumate: Int, val relaxat: Boolean)

    private class PotrivireStrada(val nivel: Incredere, val consumate: Int)

    /**
     * Strict (exact sau 1 literă la ≥ 6 litere, urmat de nimic/`nr`/cifre) = sigur; o singură relaxare
     * (D-559, D-559.1 pct. 5–7) = posibil; două relaxări = nimic.
     */
    private fun potrivireStrada(loc: List<String>, citita: List<String>, index: IndexLocalitati): PotrivireStrada? {
        val nume = numeIntreg(loc, citita) ?: numePartial(loc, citita, index) ?: return null
        val dupa = citita.getOrNull(nume.consumate)
        // Doar cuvântul imediat următor contează: „nr. 12 bl. 2” rămâne strict.
        val casa = when {
            dupa == null || dupa == "nr" || dupa.any { it.isDigit() } -> false
            dupa in NormalizareAdresa.CASA -> true
            else -> return null
        }
        return when {
            nume.relaxat && casa -> null
            nume.relaxat || casa -> PotrivireStrada(Incredere.POSIBIL, nume.consumate)
            else -> PotrivireStrada(Incredere.SIGUR, nume.consumate)
        }
    }

    private fun numeIntreg(loc: List<String>, citita: List<String>): Nume? {
        if (citita.size < loc.size) return null
        val salvata = loc.joinToString(" ")
        val cititaStrada = citita.take(loc.size).joinToString(" ")
        if (salvata == cititaStrada) return Nume(loc.size, relaxat = false)
        val litere = salvata.count { it.isLetter() }
        return when (levenshtein(salvata, cititaStrada)) {
            1 -> when {
                litere >= 6 -> Nume(loc.size, relaxat = false)
                litere >= 4 -> Nume(loc.size, relaxat = true)
                else -> null
            }
            2 -> if (litere >= 10) Nume(loc.size, relaxat = true) else null
            else -> null
        }
    }

    /** Doar ultimul cuvânt, exact, sau inițiala primului + ultimul („M. Viteazul”). */
    private fun numePartial(loc: List<String>, citita: List<String>, index: IndexLocalitati): Nume? {
        if (loc.size < 2) return null
        val ultimul = loc.last()
        if (ultimul.count { it.isLetter() } < 6 || index.cauta(ultimul).isNotEmpty()) return null
        if (citita.firstOrNull() == ultimul) return Nume(1, relaxat = true)
        val initiala = citita.firstOrNull()
        if (initiala?.length == 1 && initiala[0].isLetter() && initiala[0] == loc[0][0] && citita.getOrNull(1) == ultimul) {
            return Nume(2, relaxat = true)
        }
        return null
    }

    /** Nivelul cel mai mare dintre bucățile textului care se potrivesc cu strada și orașul. */
    private fun nivelStrada(locCuvinte: List<String>, oras: String, text: String, index: IndexLocalitati): Incredere? {
        val segmente = NormalizareAdresa.segmente(text)
        return segmente.indices.mapNotNull { pozitie ->
            if (index.cauta(segmente[pozitie].joinToString(" ")).isNotEmpty()) return@mapNotNull null
            val cuvinte = NormalizareAdresa.faraPrefix(segmente[pozitie])
            val potrivire = potrivireStrada(locCuvinte, cuvinte, index) ?: return@mapNotNull null
            val candidati = segmente.filterIndexed { i, _ -> i != pozitie }.map { it.joinToString(" ") }
            val dupaStrada = cuvinte.drop(potrivire.consumate).filterNot { cuvant ->
                cuvant == "nr" || cuvant in NormalizareAdresa.CASA || cuvant.any { it.isDigit() }
            }.joinToString(" ")
            potrivire.nivel.takeIf { orasPotrivit(oras, candidati + listOf(dupaStrada).filter { it.isNotEmpty() }, index) }
        }.maxOrNull()
    }

    /** Orașul salvat câștigă între candidați; lipsa unui oraș recunoscut permite avertizarea. */
    private fun orasPotrivit(oras: String, candidati: List<String>, index: IndexLocalitati): Boolean {
        var altaLocalitate = false
        for (candidat in candidati) {
            val localitati = index.cauta(candidat)
            if (NormalizareAdresa.text(candidat) == oras ||
                localitati.any { NormalizareAdresa.text(it.nume) == oras }
            ) return true
            if (localitati.isNotEmpty()) altaLocalitate = true
        }
        return !altaLocalitate
    }

    private fun levenshtein(a: String, b: String): Int {
        var anterior = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val curent = IntArray(b.length + 1)
            curent[0] = i + 1
            for (j in b.indices) {
                val cost = if (a[i] == b[j]) 0 else 1
                curent[j + 1] = minOf(curent[j] + 1, anterior[j + 1] + 1, anterior[j] + cost)
            }
            anterior = curent
        }
        return anterior[b.length]
    }
}
