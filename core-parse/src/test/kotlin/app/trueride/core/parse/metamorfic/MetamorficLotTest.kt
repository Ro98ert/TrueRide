package app.trueride.core.parse.metamorfic

import app.trueride.core.model.ParsedOffer
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.math.BigDecimal
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.AfterEach

/** D-446: loturi sintetice, cu cifre inventate. */
class MetamorficLotTest {
    private val radacina = createTempDirectory("metamorfic-lot").toFile()
    private val gol = File(radacina, "gol").apply { mkdirs() }
    private val cuOferta = File(radacina, "cu-oferta").apply {
        mkdirs()
        File(this, "oferta.json").writeText(fixtura(cuLimba = true), Charsets.UTF_8)
    }
    private val faraLimba = File(radacina, "fara-limba").apply {
        mkdirs()
        File(this, "oferta.json").writeText(fixtura(cuLimba = false), Charsets.UTF_8)
    }
    private val cuCorupt = File(radacina, "cu-corupt").apply {
        mkdirs()
        File(this, "oferta.json").writeText(fixtura(cuLimba = true), Charsets.UTF_8)
        File(this, "corupt.json").writeText("{", Charsets.UTF_8)
    }
    private val iesire = File(radacina, "iesire.tsv")

    @AfterEach
    fun curata() {
        radacina.deleteRecursively()
    }

    @Test
    fun `director gol e NEMASURABIL cu codul 3`() =
        assertEquals(3, MetamorficLot.ruleaza(gol, iesire))

    @Test
    fun `director inexistent da codul 2`() =
        assertEquals(2, MetamorficLot.ruleaza(File(gol, "nu-exista"), iesire))

    @Test
    fun `o oferta Uber da cate un rand de numarare per relatie`() {
        assertEquals(0, MetamorficLot.ruleaza(cuOferta, iesire))
        val r = iesire.readLines()
        assertEquals("tip\tgrup\trelatie\tn\tIDENTIC\tPIERDUT\tALTA_CIFRA\tAPARUT", r[0])
        assertEquals(
            Relatie.entries.map { it.id },
            r.filter { it.startsWith("numarare\t") }.map { it.split('\t')[2] },
        )
        r.filter { it.startsWith("numarare\t") }.forEach {
            val c = it.split('\t')
            assertEquals(c[3].toInt(), c.drop(4).sumOf(String::toInt))
        }
    }

    @Test
    fun `fara limba grupul e cu semn de intrebare`() {
        MetamorficLot.ruleaza(faraLimba, iesire)
        // In randurile incalcare, coloana 2 este numele fisierului.
        // Fara numaratoare, all{} de mai jos ar trece pe o iesire goala.
        assertEquals(Relatie.entries.size, iesire.readLines().count { it.startsWith("numarare\t") })
        assertTrue(iesire.readLines().filter { it.startsWith("numarare\t") }
            .all { it.split('\t')[1] == "com.ubercab.driver/?" })
    }

    @Test
    fun `fisier corupt se numara si nu opreste rularea`() =
        assertEquals(0, MetamorficLot.ruleaza(cuCorupt, iesire))

    @Test
    fun `parserul care arunca da codul 2 si doar tipul erorii`() {
        val erori = ByteArrayOutputStream()
        val stderr = System.err
        PrintStream(erori, true, Charsets.UTF_8).use { flux ->
            try {
                System.setErr(flux)
                assertEquals(2, MetamorficLot.ruleaza(cuOferta, iesire) {
                    throw IllegalStateException("detalii interne")
                })
            } finally {
                System.setErr(stderr)
            }
        }
        assertEquals(
            "metamorfic: eroare IllegalStateException${System.lineSeparator()}",
            erori.toString(Charsets.UTF_8),
        )
        assertFalse(iesire.exists())
    }

    @Test
    fun `iesirea nu contine textul liniilor`() {
        val mesaje = ByteArrayOutputStream()
        val stdout = System.out
        PrintStream(mesaje, true, Charsets.UTF_8).use { flux ->
            try {
                System.setOut(flux)
                MetamorficLot.ruleaza(cuOferta, iesire)
            } finally {
                System.setOut(stdout)
            }
        }
        // Control pozitiv: intrarea chiar contine textul, iar iesirea are randuri; altfel testul trece vid.
        assertTrue(File(cuOferta, "oferta.json").readText().contains("mins ("))
        assertTrue(iesire.readLines().any { it.startsWith("numarare\t") })
        assertFalse(iesire.readText().contains("mins ("))
        verificaTabel(iesire.readLines(), cuAntet = true)
        val randuriStdout = mesaje.toString(Charsets.UTF_8).reader().readLines()
        assertTrue(
            Regex("metamorfic: [0-9]+ fixturi, [0-9]+ incalcari").matches(randuriStdout.lastOrNull() ?: ""),
            "rand ${randuriStdout.size}, coloana 1",
        )
        verificaTabel(randuriStdout.dropLast(1), cuAntet = false)
    }

    @Test
    fun `randurile de incalcare trec si ele prin lista alba`() {
        // Parser fals: fiecare citire da alt pret, deci fiecare varianta e ALTA_CIFRA (cifre inventate).
        var pret = 0
        assertEquals(0, MetamorficLot.ruleaza(cuOferta, iesire) { ParsedOffer(price = BigDecimal(pret++)) })
        val randuri = iesire.readLines()
        assertTrue(randuri.any { it.startsWith("incalcare\t") && it.endsWith("\tALTA_CIFRA") })
        verificaTabel(randuri, cuAntet = true)
    }

    private fun verificaTabel(randuri: List<String>, cuAntet: Boolean) {
        assertTrue(randuri.isNotEmpty(), "rand 1, coloana 1")
        val antet = listOf("tip", "grup", "relatie", "n", "IDENTIC", "PIERDUT", "ALTA_CIFRA", "APARUT")
        randuri.forEachIndexed { index, rand ->
            val celule = rand.split('\t')
            if (cuAntet && index == 0) {
                assertTrue(celule.size == antet.size, "rand 1, coloana ${minOf(celule.size, antet.size) + 1}")
                celule.forEachIndexed { coloana, celula ->
                    assertTrue(celula == antet[coloana], "rand 1, coloana ${coloana + 1}")
                }
            } else {
                verificaRand(celule, index + 1)
            }
        }
    }

    private fun verificaRand(celule: List<String>, rand: Int) {
        val incalcare = celule[0] == "incalcare"
        val numarColoane = if (incalcare) 5 else 8
        assertTrue(celule.size == numarColoane, "rand $rand, coloana ${minOf(celule.size, numarColoane) + 1}")
        celule.forEachIndexed { coloana, celula ->
            val permis = when (coloana) {
                0 -> celula in setOf("numarare", "incalcare")
                // La incalcare coloana 2 e calea relativa a fixturii (nume de fisier, fara text de oferta).
                1 -> if (incalcare) Regex("[A-Za-z0-9_.-]+(/[A-Za-z0-9_.-]+)*\\.json").matches(celula)
                else Regex("(com\\.ubercab\\.driver|ee\\.mtakso\\.driver|\\?)/(\\?|[a-z]{2}-[A-Z]{2})").matches(celula)
                2 -> {
                    val relatie = celula.substringBefore('/')
                    val varianta = celula.substringAfter('/', "")
                    relatie in Relatie.entries.map { it.id } &&
                        (celula == relatie || (incalcare && Regex("[a-z_]+[0-9.]*").matches(varianta)))
                }
                3 -> if (incalcare) celula in Judecator.CAMPURI else Regex("[0-9]+").matches(celula)
                4 -> if (incalcare) celula in Verdict.entries.map { it.name } else Regex("[0-9]+").matches(celula)
                else -> Regex("[0-9]+").matches(celula)
            }
            assertTrue(permis, "rand $rand, coloana ${coloana + 1}")
        }
    }

    private fun obiect(text: String, sus: Int, h: Int, l: Int) =
        """    { "text": "$text", "stanga": 88, "sus": $sus, "dreapta": ${88 + l}, "jos": ${sus + h} }"""

    private fun fixtura(cuLimba: Boolean) = """{
  "format": 1,
  "aplicatie": "com.ubercab.driver",
${if (cuLimba) "  \"limba\": \"en-RO\",\n" else ""}  "linii": [
${obiect("RON12.34", 1469, 82, 480)},
${obiect("7 mins (2.9 km) away", 1750, 48, 450)},
${obiect("11 mins (4.5 km) trip", 1890, 50, 430)},
${obiect("▢", 900, 40, 200)},
${obiect("▢", 1000, 38, 150)},
${obiect("▢", 2200, 44, 200)}
  ]
}
"""
}
