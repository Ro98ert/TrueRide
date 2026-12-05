package app.trueride.core.calc

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IndexLocalitatiTest {

    @Test
    fun `sugestii repetate pastreaza diacriticele ordinea si omonimele`() {
        val index = IndexLocalitati(listOf(
            Localitate(1, "Ștefănești Noi", "arges", null, emptyList()),
            Localitate(2, "Ștefănești", "arges", null, emptyList()),
            Localitate(3, "Ștefănești", "botosani", null, emptyList()),
        ))
        repeat(3) {
            assertEquals(listOf(2, 3, 1), index.sugestii(" STEFANESTI ").map { it.siruta })
            assertEquals(listOf(1, 2, 3), index.sugestii("ștef").map { it.siruta })
        }
    }

    @Test
    fun `cauta gaseste o forma alternativa`() {
        val index = IndexLocalitati.dinTsv(
            "siruta\tnume\tjudet\tlat\tlon\talte\n" +
                "1\tȘtefănești\targes\t44.8600\t24.9500\tȘtefănești|Ștefănești-Vechi|Orașul Ștefănești\n" +
                "2\tȘtefănești-Vechi\targes\t\t\t\n" +
                "3\tȘtefănești\tbotosani\t\t\t\n",
        )

        assertEquals(listOf(1, 2), index.cauta("  ȘTEFĂNEȘTI---VECHI ").map { it.siruta })
        assertEquals(listOf(1, 3), index.cauta("stefanesti").map { it.siruta })
        assertEquals(listOf(index.toate[0]), index.cauta("orasul stefanesti"))
        assertEquals(emptyList(), index.cauta("necunoscut"))
        assertEquals(emptyList(), index.cauta(""))
        assertEquals(listOf("Ștefănești", "Ștefănești-Vechi", "Orașul Ștefănești"), index.toate[0].alte)
    }

    @Test
    fun `cauta gaseste sectorul 3 ca localitate`() {
        val index = IndexLocalitati.dinTsv(
            "siruta\tnume\tjudet\tlat\tlon\talte\n" +
                "3\tSector 3\tbucuresti\t44.4200\t26.1500\t",
        )

        assertEquals(
            listOf(Localitate(3, "Sector 3", "bucuresti", PunctGeo(44.4200, 26.1500), emptyList())),
            index.cauta("sector 3"),
        )
    }

    @Test
    fun `cauta nu gaseste Bucurestiul fara sector`() {
        val index = IndexLocalitati.dinTsv(
            "siruta\tnume\tjudet\tlat\tlon\talte\n" +
                "3\tSector 3\tbucuresti\t44.4200\t26.1500\t\n",
        )

        assertEquals(emptyList(), index.cauta("București"))
    }

    @Test
    fun `cea mai apropiata localitate are coordonate`() {
        val index = IndexLocalitati.dinTsv(
            "siruta\tnume\tjudet\tlat\tlon\talte\n" +
                "1\tLocalitate ambiguă\tdolj\t\t\t\n" +
                "2\tFiliași\tdolj\t44.5500\t23.5100\t\n" +
                "3\tCraiova\tdolj\t44.3200\t23.8000\t\n" +
                "4\tCalafat\tdolj\t43.9900\t22.9300\t\n",
        )

        assertNull(index.toate[0].punct)
        assertEquals(index.toate[2], index.ceaMaiApropiata(PunctGeo(44.3210, 23.8010)))
    }

    @Test
    fun `fara nicio localitate cu coordonate cea mai apropiata e null`() {
        val index = IndexLocalitati.dinTsv(
            "siruta\tnume\tjudet\tlat\tlon\talte\n" +
                "1\tLocalitate ambiguă\tdolj\t\t\t\n",
        )

        assertNull(index.ceaMaiApropiata(PunctGeo(44.3200, 23.8000)))
        val gol = IndexLocalitati.dinTsv("siruta\tnume\tjudet\tlat\tlon\talte\n")
        assertEquals(emptyList(), gol.toate)
        assertNull(gol.ceaMaiApropiata(PunctGeo(44.3200, 23.8000)))
    }

    @Test
    fun `sugestiile pun potrivirea exacta inaintea prefixului`() {
        val index = IndexLocalitati.dinTsv(
            "siruta\tnume\tjudet\tlat\tlon\talte\n" +
                "1\tCraiovița\tdolj\t\t\t\n" +
                "2\tCraiova Nouă\tdolj\t\t\t\n" +
                "3\tCraiova\tdolj\t\t\t\n" +
                "4\tCraiova\tolt\t\t\t\n" +
                "5\tAlt oraș\tdolj\t\t\tCraiova Veche\n",
        )

        assertEquals(listOf(3, 4, 2), index.sugestii(" CRAIOVA ").map { it.siruta })
        assertEquals(listOf(1, 2, 3, 4), index.sugestii("craIov").map { it.siruta })
        assertEquals(listOf(1), index.sugestii("craioviț").map { it.siruta })
        assertEquals(listOf(3), index.sugestii("craiova", max = 1).map { it.siruta })
        assertEquals(emptyList(), index.sugestii("craiova", max = 0))
        assertEquals(emptyList(), index.sugestii(" \t "))
        assertEquals(emptyList(), index.sugestii("necunoscut"))
        val multe = IndexLocalitati((1..25).map { Localitate(it, "Oraș $it", "dolj", null, emptyList()) })
        assertEquals((1..20).toList(), multe.sugestii("oras").map { it.siruta })
    }

    @Test
    fun `un rand tsv stricat opreste incarcarea cu numarul randului`() {
        val randuriStricate = listOf(
            "1\tNume\tdolj\t\t",
            "1\tNume\tdolj\t\t\t\textra",
            "invalid\tNume\tdolj\t\t\t",
            "1\tNume\tdolj\t44.3200\t\t",
            "1\tNume\tdolj\t\t23.8000\t",
            "1\tNume\tdolj\tinvalid\t23.8000\t",
            "1\tNume\tdolj\t44.3200\tinvalid\t",
            "",
        )
        for (rand in randuriStricate) {
            val eroare = assertFailsWith<IllegalArgumentException> {
                IndexLocalitati.dinTsv(
                    "siruta\tnume\tjudet\tlat\tlon\talte\n" +
                        "2\tValid\tdolj\t\t\t\n" + rand + "\n" +
                        "4\tValid\tdolj\t\t\t",
                )
            }
            assertTrue(eroare.message.orEmpty().contains("3"))
        }
        val eroare = assertFailsWith<IllegalArgumentException> {
            IndexLocalitati.dinTsv("siruta\tnume\tjudet\tlat\tlon\talte\nstricat")
        }
        assertTrue(eroare.message.orEmpty().contains("2"))
    }
}
