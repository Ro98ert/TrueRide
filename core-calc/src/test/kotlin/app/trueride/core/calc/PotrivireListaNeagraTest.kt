package app.trueride.core.calc

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

private const val TEXT_ZONA = "Str. Mihai Viteazu 12, Craiova"
private val DEST = CapatOferta.DESTINATIE

class PotrivireListaNeagraTest {
    private val motiv = MotivLoc(MotivRapid.GROPI, "asfalt deteriorat")
    private val centru = PunctGeo(44.3302, 23.7949)
    private val aproape = PunctGeo(centru.lat + 100 / 111195.08, centru.lon)
    private val departe = PunctGeo(centru.lat + 300 / 111195.08, centru.lon)
    private val liber = CapatCitit("Str. Lalelelor 8, Craiova", departe)
    private val index = IndexLocalitati(
        listOf(
            Localitate(1, "Craiova", "Dolj", null, listOf("Municipiul Craiova")),
            Localitate(2, "Filiași", "Dolj", null, emptyList()),
            Localitate(3, "Mihai Viteazu", "Cluj", null, emptyList()),
            Localitate(4, "Sector 2", "bucuresti", null, emptyList()),
            Localitate(5, "Sector 3", "bucuresti", null, emptyList()),
        ),
    )
    private val indexCuBucurestiSiPloiesti = IndexLocalitati(
        index.toate + listOf(
            Localitate(6, "Bucuresti", "Bucuresti", null, emptyList()),
            Localitate(7, "Ploiesti", "Prahova", null, emptyList()),
        ),
    )

    @Test
    fun `localitatea Bucuresti nu avertizeaza pentru strada Bucuresti din Ploiesti`() {
        val loc = strada("Bucuresti", "Ploiesti")

        val rezultat = verifica("Str. Lalelelor 3, Bucuresti", loc, indexCuBucurestiSiPloiesti)

        assertNull(rezultat)
    }

    @Test
    fun `strada Bucuresti cu prefix si numar din Ploiesti avertizeaza`() {
        val loc = strada("Bucuresti", "Ploiesti")

        val rezultat = verifica("Str. Bucuresti 5, Ploiesti", loc, indexCuBucurestiSiPloiesti)

        assertEquals(avertizare(), rezultat)
    }

    @Test
    fun `strada Bucuresti cu numar fara prefix din Ploiesti avertizeaza`() {
        val loc = strada("Bucuresti", "Ploiesti")

        val rezultat = verifica("Bucuresti 5, Ploiesti", loc, indexCuBucurestiSiPloiesti)

        assertEquals(avertizare(), rezultat)
    }

    @Test
    fun `exemplul D-487 Craiova avertizeaza`() {
        assertEquals(avertizare(), verifica("Str. Mihai Viteazul 12, Craiova"))
        assertEquals(avertizare(), verifica("Str. Mihai Viteazul 12, Municipiul Craiova"))
        assertEquals(avertizare(), verifica("Str. Mihai Viteazul 12, Filiași, Craiova"))
        val faraOras = IndexLocalitati(emptyList())
        assertEquals(
            avertizare(),
            PotrivireListaNeagra.verifica(
                listOf(strada()), liber, CapatCitit("Str. Mihai Viteazul 12, Craiova", null), faraOras,
            ),
        )
    }

    @Test
    fun `exemplul D-487 Filiasi nu avertizeaza`() {
        assertNull(verifica("Str. Mihai Viteazul 4, Filiași"))
        assertNull(verifica("Filiași, Str. Mihai Viteazul 4"))
    }

    @Test
    fun `exemplul D-487 Viteazui fara oras avertizeaza`() {
        assertEquals(avertizare(), verifica("Bd. Mihai Viteazui 5"))
    }

    @Test
    fun `un sat cu numele strazii nu schimba orasul`() {
        assertEquals(avertizare(), verifica("Str. Mihai Viteazu 12"))
        assertEquals(avertizare(), verifica("Str. Mihai Viteazu"))
    }

    @Test
    fun `orasul inaintea strazii avertizeaza`() {
        assertEquals(avertizare(), verifica("Craiova, Str. Mihai Viteazul 12"))
        assertEquals(avertizare(), verifica("Craiova, Filiași, Str. Mihai Viteazul 12"))
    }

    @Test
    fun `orasul lipit dupa numar se recunoaste`() {
        assertNull(verifica("Str. Mihai Viteazul 12 Filiași"))
        assertEquals(avertizare(), verifica("Str. Mihai Viteazul 12 Craiova"))
        assertNull(verifica("Str. Mihai Viteazul nr. 12 bl. 2 sc. 1 ap. 3 et. 4 Filiași"))
        assertEquals(avertizare(), verifica("Str. Mihai Viteazul nr. 12 bl. 2 sc. 1 ap. 3 et. 4 Craiova"))
    }

    @Test
    fun `o litera gresita la un nume de 4-5 litere e posibila`() {
        assertEquals(posibil(DEST), verifica("Str. Mori 3", strada("Morii")))
        assertEquals(posibil(DEST), verifica("Str. Gar 3", strada("Gara")))
        assertEquals(avertizare(), verifica("Str. Morii 3", strada("Morii")))
        // Cifrele din nume nu se numără ca litere: altfel „12345 morii” ar trece de pragul de 6.
        assertEquals(
            Incredere.POSIBIL,
            PotrivireListaNeagra.aceeasiStrada(listOf("12345", "morii"), listOf("12345", "mori")),
        )
    }

    @Test
    fun `strada de 3 litere cere potrivire exacta`() {
        assertNull(verifica("Str. Vi 3", strada("Vii")))
        assertEquals(avertizare(), verifica("Str. Vii 3", strada("Vii")))
        assertNull(PotrivireListaNeagra.aceeasiStrada(listOf("12345", "moi"), listOf("12345", "mo")))
    }

    @Test
    fun `o litera lipsa la un nume de 6 litere avertizeaza`() {
        assertEquals(avertizare(), verifica("Str. Teiului 3", strada("Teiulu")))
        assertEquals(avertizare(), verifica("Str. Teiul 3", strada("Teiulu")))
    }

    @Test
    fun `doua litere gresite la minimum 10 litere sunt posibile`() {
        assertEquals(posibil(DEST), verifica("Str. Mihai Viteaxum 3"))
        assertEquals(posibil(DEST), verifica("Str. Libertatea 3", strada("Libertatii")))
        assertEquals(posibil(DEST), verifica("Str. Fratii Bulesti 3", strada("Fratii Golesti")))
        assertNull(verifica("Str. Trandxxir 3", strada("Trandafir")))
        assertNull(verifica("Str. Mihai Vitexxx 3"))
        assertNull(verifica("Str. Mihai 3"))
        assertNull(PotrivireListaNeagra.aceeasiStrada(listOf("mihai", "viteazu"), listOf("mihai")))
    }

    @Test
    fun `cuvant de casa direct dupa nume e posibil`() {
        assertEquals(posibil(DEST), verifica("Str. Mihai Viteazu bl. 2, Craiova"))
        assertEquals(posibil(DEST), verifica("Str. Mihai Viteazul sc. B"))
        assertEquals(avertizare(), verifica("Str. Mihai Viteazu nr. 12 bl. 2, Craiova"))
    }

    @Test
    fun `relaxarile nu se cumuleaza`() {
        assertNull(verifica("Str. Mori bl. 3", strada("Morii")))
        assertNull(verifica("Str. Mihai Viteaxum bl. 3"))
        assertNull(verifica("Str. Viteazu bl. 3"))
        assertNull(verifica("Str. Viteazu 3", strada("Mihai Viteazul")))
    }

    @Test
    fun `ultimul cuvant al numelui sau initiala plus ultimul e posibil`() {
        assertEquals(posibil(DEST), verifica("Str. Viteazu 12, Craiova"))
        assertEquals(posibil(DEST), verifica("Viteazul 5", strada("Mihai Viteazul")))
        assertEquals(posibil(DEST), verifica("Str. M. Viteazul 5", strada("Mihai Viteazul")))
        assertEquals(posibil(DEST), verifica("Str. Cosbuc 3", strada("George Cosbuc")))
    }

    @Test
    fun `numele partial nu prinde alte strazi`() {
        assertNull(verifica("Str. Mihai Bravu 3"))
        assertNull(verifica("Str. Petru Viteazul 3", strada("Mihai Viteazul")))
        assertNull(verifica("Str. P. Viteazul 3", strada("Mihai Viteazul")))
        assertNull(verifica("Str. Mare 3", strada("Stefan cel Mare")))
        assertNull(verifica("Str. Bravu 3", strada("Mihai Bravu")))
        assertNull(verifica("Str. Viteazu 12, Filiași"))
    }

    @Test
    fun `bucata sigura castiga in fata celei posibile din acelasi text`() {
        assertEquals(avertizare(), verifica("Str. Viteazu 3, Str. Mihai Viteazu 12, Craiova"))
    }

    @Test
    fun `ultimul cuvant care e localitate nu prinde`() {
        val cuHunedoara = IndexLocalitati(index.toate + Localitate(8, "Hunedoara", "Hunedoara", null, emptyList()))
        val loc = strada("Iancu de Hunedoara")
        assertNull(verifica("Str. Hunedoara 3", loc, cuHunedoara))
        // Control: fără Hunedoara în index, aceeași ofertă prinde ca nume parțial.
        assertEquals(posibil(DEST), verifica("Str. Hunedoara 3", loc))
    }

    @Test
    fun `strada cu numar in nume se potriveste cu numarul casei dupa`() {
        val loc = strada().copy(cuvinte = listOf("1", "decembrie", "1918"))
        assertEquals(avertizare(), verifica("Strada 1 Decembrie 1918 nr. 7", loc))
        assertEquals(avertizare(), verifica("Strada 1 Decembrie 1918 7, Craiova", loc))
    }

    @Test
    fun `o strada mai lunga cu acelasi inceput de cuvinte nu se potriveste`() {
        assertNull(verifica("Str. Mihai Viteazul 3", strada("Mihai")))
        assertNull(verifica("Str. Mihai Viteazu Eroul 3"))
    }

    @Test
    fun `strada din sector 3 avertizeaza pe oferta din sector 3`() {
        val loc = strada("Str. X", "Sector 3")
        assertEquals(avertizare(), verifica("Str. X 5, Sector 3", loc))
        assertNull(verifica("Str. X 5, Sector 2", loc))
    }

    @Test
    fun `Bucuresti fara sector e oras negasit si avertizeaza`() {
        assertEquals(avertizare(), verifica("Str. X 5, București", strada("Str. X", "Sector 3")))
    }

    @Test
    fun `zona mai aproape decat raza avertizeaza`() {
        assertEquals(avertizare(), verificaZona(aproape))
        assertEquals(avertizare(), verificaZona(centru))
    }

    @Test
    fun `zona mai departe decat raza nu avertizeaza`() {
        assertNull(verificaZona(departe))
    }

    @Test
    fun `distanta egala cu raza avertizeaza sigur iar banda e posibila`() {
        assertEquals(Incredere.SIGUR, PotrivireListaNeagra.nivelZona(150.0, 150))
        assertEquals(Incredere.POSIBIL, PotrivireListaNeagra.nivelZona(150.001, 150))
        assertEquals(Incredere.POSIBIL, PotrivireListaNeagra.nivelZona(225.0, 150))
        assertNull(PotrivireListaNeagra.nivelZona(225.001, 150))
        assertEquals(Incredere.POSIBIL, PotrivireListaNeagra.nivelZona(475.0, 400))
        assertNull(PotrivireListaNeagra.nivelZona(475.001, 400))
    }

    @Test
    fun `punct in raza da avertizare sigura`() {
        val rezultat = verificaZona(aproape) as VerificareLista.Avertizare
        assertEquals(mapOf(CapatOferta.DESTINATIE to Incredere.SIGUR), rezultat.niveluri)
    }

    @Test
    fun `punct in banda da posibil`() {
        assertEquals(posibil(CapatOferta.DESTINATIE), verificaZona(punctLa(190)))
    }

    @Test
    fun `punct dincolo de banda nu avertizeaza`() {
        assertNull(verificaZona(punctLa(240)))
    }

    @Test
    fun `raza mica are banda egala cu raza`() {
        val mica = zona().copy(razaM = 50)
        fun la(m: Int) = PotrivireListaNeagra.verifica(listOf(mica), liber, CapatCitit(null, punctLa(m)), index)
        assertEquals(avertizare(), la(40))
        assertEquals(posibil(CapatOferta.DESTINATIE), la(90))
        assertNull(la(110))
    }

    @Test
    fun `zona cu strada se potriveste pe text fara punct`() {
        assertEquals(
            posibil(CapatOferta.PRELUARE),
            PotrivireListaNeagra.verifica(listOf(zonaCuStrada()), CapatCitit(TEXT_ZONA, null), liber, index),
        )
    }

    @Test
    fun `text si punct din aceeasi zona cu strada dau sigur`() {
        assertEquals(
            avertizare(CapatOferta.PRELUARE),
            PotrivireListaNeagra.verifica(listOf(zonaCuStrada()), CapatCitit(TEXT_ZONA, punctLa(190)), liber, index),
        )
    }

    @Test
    fun `strada zonei si alta zona in banda raman posibil`() {
        val altundeva = zonaCuStrada().copy(id = 4, centru = PunctGeo(45.0, 25.0))
        assertEquals(
            posibil(CapatOferta.PRELUARE),
            PotrivireListaNeagra.verifica(listOf(altundeva, zona()), CapatCitit(TEXT_ZONA, punctLa(190)), liber, index),
        )
    }

    @Test
    fun `text pe preluare si punct pe destinatie nu urca la sigur`() {
        assertEquals(
            posibil(CapatOferta.PRELUARE, CapatOferta.DESTINATIE),
            PotrivireListaNeagra.verifica(
                listOf(zonaCuStrada()), CapatCitit(TEXT_ZONA, null), CapatCitit(null, punctLa(190)), index,
            ),
        )
    }

    @Test
    fun `preluare sigura si destinatie posibila au niveluri separate`() {
        val rezultat = PotrivireListaNeagra.verifica(
            listOf(strada(), zona()), CapatCitit("Str. Mihai Viteazu 12", null), CapatCitit(null, punctLa(190)), index,
        ) as VerificareLista.Avertizare
        assertEquals(
            mapOf(CapatOferta.PRELUARE to Incredere.SIGUR, CapatOferta.DESTINATIE to Incredere.POSIBIL),
            rezultat.niveluri,
        )
        assertEquals(setOf(CapatOferta.PRELUARE, CapatOferta.DESTINATIE), rezultat.capete)
    }

    @Test
    fun `motivul vine de la locul sigur`() {
        val motivZona = MotivLoc(MotivRapid.INCHISA, "alt motiv")
        val rezultat = PotrivireListaNeagra.verifica(
            listOf(zona().copy(motiv = motivZona), strada()),
            CapatCitit("Str. Mihai Viteazu 12", punctLa(190)), liber, index,
        ) as VerificareLista.Avertizare
        assertEquals(motiv, rezultat.motiv)
    }

    @Test
    fun `cu zoneInCurs strada zonei se verifica pe text`() {
        assertEquals(
            posibil(CapatOferta.PRELUARE),
            PotrivireListaNeagra.verifica(listOf(zonaCuStrada()), CapatCitit(TEXT_ZONA, aproape), liber, index, true),
        )
    }

    @Test
    fun `zona cu strada fara punct si text negativ ramane neverificata`() {
        assertEquals(
            VerificareLista.Neverificata,
            PotrivireListaNeagra.verifica(listOf(zonaCuStrada()), CapatCitit("Str. Lalelelor 3", null), liber, index),
        )
    }

    @Test
    fun `orasul precompletat diferit de cel citit nu taie potrivirea pe punct`() {
        val zonaFiliasi = zonaCuStrada(oras = "Filiași")
        fun la(punct: PunctGeo) =
            PotrivireListaNeagra.verifica(listOf(zonaFiliasi), CapatCitit(TEXT_ZONA, punct), liber, index)
        assertEquals(avertizare(CapatOferta.PRELUARE), la(aproape))
        assertEquals(posibil(CapatOferta.PRELUARE), la(punctLa(190)))
    }

    @Test
    fun `zona cu strada fara oras se comporta ca strada fara oras de azi`() {
        val faraOras = zonaCuStrada(oras = null)
        fun zonaPe(text: String) = PotrivireListaNeagra.verifica(listOf(faraOras), CapatCitit(text, null), liber, index)
        fun stradaPe(text: String) = PotrivireListaNeagra.verifica(
            listOf(strada().copy(oras = "")), CapatCitit(text, null), liber, index,
        )
        assertEquals(posibil(CapatOferta.PRELUARE), zonaPe("Str. Mihai Viteazu 12"))
        assertEquals(avertizare(CapatOferta.PRELUARE), stradaPe("Str. Mihai Viteazu 12"))
        assertEquals(VerificareLista.Neverificata, zonaPe(TEXT_ZONA))
        assertNull(stradaPe(TEXT_ZONA))
    }

    @Test
    fun `lista goala nu da nimic`() {
        assertNull(PotrivireListaNeagra.verifica(emptyList(), CapatCitit(null, null), liber, null))
    }

    @Test
    fun `lista necitita da neverificat`() {
        assertEquals(VerificareLista.Neverificata, PotrivireListaNeagra.verifica(null, liber, liber, index))
    }

    @Test
    fun `adresa necitita face strazile neverificate`() {
        val necitit = CapatCitit(null, departe)
        assertEquals(
            VerificareLista.Neverificata,
            PotrivireListaNeagra.verifica(listOf(strada()), necitit, liber, index),
        )
        assertEquals(
            VerificareLista.Neverificata,
            PotrivireListaNeagra.verifica(listOf(strada()), liber, necitit, index),
        )
    }

    @Test
    fun `punct lipsa face zonele neverificate`() {
        assertEquals(VerificareLista.Neverificata, verificaZona(null))
    }

    @Test
    fun `zonele in curs nu dau neverificat`() {
        val necitit = CapatCitit(null, null)
        assertNull(PotrivireListaNeagra.verifica(listOf(zona()), necitit, necitit, index, zoneInCurs = true))
        assertNull(PotrivireListaNeagra.verifica(listOf(zona()), liber, CapatCitit(null, aproape), index, true))
        assertEquals(
            avertizare(),
            PotrivireListaNeagra.verifica(
                listOf(zona(), strada()), liber, CapatCitit("Str. Mihai Viteazu 12", null), index, true,
            ),
        )
    }

    @Test
    fun `index lipsa face strazile neverificate`() {
        assertEquals(
            VerificareLista.Neverificata,
            PotrivireListaNeagra.verifica(listOf(strada()), liber, liber, null),
        )
        assertEquals(avertizare(), PotrivireListaNeagra.verifica(listOf(zona()), liber, CapatCitit(null, aproape), null))
    }

    @Test
    fun `o potrivire are prioritate fata de neverificat`() {
        assertEquals(
            avertizare(),
            PotrivireListaNeagra.verifica(
                listOf(strada(), zona()), CapatCitit(null, null), CapatCitit("Str. Mihai Viteazu 12", null), index,
            ),
        )
        assertEquals(
            avertizare(CapatOferta.PRELUARE),
            PotrivireListaNeagra.verifica(listOf(strada(), zona()), CapatCitit(null, aproape), liber, index),
        )
    }

    @Test
    fun `ambele capete dau un singur rezultat cu motivul primului loc`() {
        val motivDestinatie = MotivLoc(MotivRapid.INCHISA, "lucrari inventate")
        val primul = strada("Morii").copy(id = 2, motiv = motivDestinatie)
        val alDoilea = strada()
        val preluare = CapatCitit("Str. Mihai Viteazu 12", null)
        val destinatie = CapatCitit("Str. Morii 3", null)
        assertEquals(
            avertizare(CapatOferta.PRELUARE, CapatOferta.DESTINATIE),
            PotrivireListaNeagra.verifica(listOf(primul, alDoilea), preluare, destinatie, index),
        )
        assertEquals(
            VerificareLista.Avertizare(setOf(CapatOferta.PRELUARE, CapatOferta.DESTINATIE), motivDestinatie),
            PotrivireListaNeagra.verifica(listOf(primul, primul.copy(motiv = motiv)), destinatie, destinatie, index),
        )
    }

    @Test
    fun `totul verificat fara potrivire nu da nimic`() {
        assertNull(PotrivireListaNeagra.verifica(listOf(strada(), zona()), liber, liber, index))
        assertNull(verifica(""))
        assertNull(verifica(", Romania, 123456"))
    }

    @Test
    fun `locurile si capetele au toString mascat`() {
        val capat = CapatCitit("Str. Mihai Viteazu 12", centru)
        val texte = listOf(strada().toString(), zona().toString(), capat.toString(), motiv.toString())
        assertEquals(
            listOf("Strada(mascat)", "Zona(mascat)", "CapatCitit(mascat)", "MotivLoc(mascat)"), texte,
        )
        for (text in texte) {
            for (cuvant in listOf("mihai", "viteazu", "asfalt", "deteriorat")) {
                assertFalse(text.contains(cuvant, ignoreCase = true))
            }
            assertFalse(text.any { it.isDigit() })
        }
        assertEquals("MotivLoc(mascat)", MotivLoc(MotivRapid.NU_VREAU, null).toString())
    }

    private fun strada(nume: String = "mihai viteazu", oras: String = "Craiova") = LocEvitat.Strada(
        1, NormalizareAdresa.numeStrada(nume), NormalizareAdresa.text(oras), motiv,
    )

    private fun zona() = LocEvitat.Zona(2, centru, 150, motiv)

    private fun zonaCuStrada(oras: String? = "Craiova") = LocEvitat.Zona(
        3, centru, 150, motiv, NormalizareAdresa.numeStrada("mihai viteazu"), oras?.let { NormalizareAdresa.text(it) },
    )

    private fun punctLa(metri: Int) = PunctGeo(centru.lat + metri / 111195.08, centru.lon)

    private fun posibil(vararg capete: CapatOferta) =
        VerificareLista.Avertizare(capete.toSet(), motiv, capete.associateWith { Incredere.POSIBIL })

    private fun avertizare(vararg capete: CapatOferta = arrayOf(CapatOferta.DESTINATIE)) =
        VerificareLista.Avertizare(capete.toSet(), motiv)

    private fun verifica(
        text: String,
        loc: LocEvitat.Strada = strada(),
        indexLocalitati: IndexLocalitati = index,
    ) = PotrivireListaNeagra.verifica(listOf(loc), liber, CapatCitit(text, null), indexLocalitati)

    private fun verificaZona(punct: PunctGeo?) =
        PotrivireListaNeagra.verifica(listOf(zona()), liber, CapatCitit(null, punct), index)
}
