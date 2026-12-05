package app.trueride.core.calc

/** O localitate din nomenclator; coordonatele lipsesc pentru intrările ambigue sau fără pereche. */
data class Localitate(
    val siruta: Int,
    val nume: String,
    val judet: String,
    val punct: PunctGeo?,
    val alte: List<String>,
)

/** Index al localităților, independent de Android și de citirea assetului. */
class IndexLocalitati(val toate: List<Localitate>) {
    private val dupaNume: Map<String, List<Localitate>> = buildMap<String, MutableList<Localitate>> {
        for (localitate in toate) {
            val nume = (listOf(localitate.nume) + localitate.alte)
                .map { NormalizareAdresa.text(it) }
                .distinct()
            for (forma in nume) {
                getOrPut(forma) { mutableListOf() }.add(localitate)
            }
        }
    }

    private val numeNormalizate = toate.map { it to NormalizareAdresa.text(it.nume) }

    /** Forma normalizată → localitățile cu acel nume sau formă alternativă, în ordinea din [toate]. */
    fun cauta(segment: String): List<Localitate> = dupaNume[NormalizareAdresa.text(segment)].orEmpty()

    /** Prefix pe nume, cel mult [max] rezultate, cu potrivirile exacte înaintea celorlalte. */
    fun sugestii(text: String, max: Int = 20): List<Localitate> {
        val prefix = NormalizareAdresa.text(text)
        if (prefix.isEmpty()) return emptyList()

        val exacte = mutableListOf<Localitate>()
        val restul = mutableListOf<Localitate>()
        for ((localitate, nume) in numeNormalizate) {
            if (nume == prefix) {
                exacte.add(localitate)
            } else if (nume.startsWith(prefix)) {
                restul.add(localitate)
            }
        }
        return (exacte + restul).take(max)
    }

    /** Scanare liniară a localităților cu coordonate; null dacă nu există niciuna. */
    fun ceaMaiApropiata(p: PunctGeo): Localitate? {
        var apropiata: Localitate? = null
        var distantaMinima = Double.POSITIVE_INFINITY
        for (localitate in toate) {
            val punct = localitate.punct ?: continue
            val distanta = Distanta.metri(p, punct)
            if (distanta < distantaMinima) {
                apropiata = localitate
                distantaMinima = distanta
            }
        }
        return apropiata
    }

    companion object {
        /** Încarcă TSV cu antet; un rând stricat produce o eroare cu numărul liniei, începând de la 1. */
        fun dinTsv(text: String): IndexLocalitati {
            val localitati = text.removeSuffix("\n").lineSequence().drop(1).mapIndexed { index, rand ->
                val eroare = "Rând TSV stricat la linia ${index + 2}"
                val coloane = rand.split('\t')
                require(coloane.size == 6) { eroare }
                val siruta = requireNotNull(coloane[0].toIntOrNull()) { eroare }
                val lat = coloane[3]
                val lon = coloane[4]
                require(lat.isEmpty() == lon.isEmpty()) { eroare }
                val punct = if (lat.isEmpty()) {
                    null
                } else {
                    PunctGeo(
                        requireNotNull(lat.toDoubleOrNull()) { eroare },
                        requireNotNull(lon.toDoubleOrNull()) { eroare },
                    )
                }
                Localitate(
                    siruta = siruta,
                    nume = coloane[1],
                    judet = coloane[2],
                    punct = punct,
                    alte = if (coloane[5].isEmpty()) emptyList() else coloane[5].split('|'),
                )
            }.toList()
            return IndexLocalitati(localitati)
        }
    }
}
