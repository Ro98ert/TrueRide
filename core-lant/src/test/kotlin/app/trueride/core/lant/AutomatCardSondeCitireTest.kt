package app.trueride.core.lant

import app.trueride.core.lant.Eveniment.EcranSchimbat
import app.trueride.core.lant.Eveniment.NoduriCitite
import app.trueride.core.lant.Eveniment.OcrCitit
import app.trueride.core.lant.PlatformaSofer.BOLT
import app.trueride.core.lant.PlatformaSofer.UBER
import app.trueride.core.model.Thresholds
import app.trueride.core.parse.BOLT_RO_V1
import app.trueride.core.parse.Cutie
import app.trueride.core.parse.LinieOcr
import app.trueride.core.parse.OfferParser
import app.trueride.core.parse.UBER_RO_V1
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * F-067 (D-542 pct. 10–11), grupa C: sondele citirii din [AutomatCard]. Cifre sintetice (invariantul 2).
 *
 * - `bolt_ancore` (RC-04): la fiecare parsare pe BOLT, cate ancore de segment a gasit parserul (3 = ≥3).
 * - `prezente` (RC-04): la citirea care decide cardul (noduri cu pret sau OCR), masca campurilor cunoscute,
 *   bitul = `OfferField.ordinal` (pret 1, min. preluare 2, min. cursa 4, km preluare 8, km cursa 16).
 * - `campuri_pierdute` (RC-09, aproximat): tot la citirea care decide, doar peste un card cu cifre de pe aceeasi
 *   platforma: campurile cunoscute pe card si necunoscute in citirea noua. Mastile insele nu se vad din automat.
 */
class AutomatCardSondeCitireTest {

    private val uber = OfferParser(UBER_RO_V1)
    private val automat = AutomatCard(mapOf(UBER to uber, BOLT to OfferParser(BOLT_RO_V1)))
    private val start = StareLant(setari = Setari(cost = null, praguri = Thresholds()))

    private fun dupa(pas: Pas, vararg evenimente: Eveniment): Pas =
        evenimente.fold(pas) { p, e -> automat.trateaza(p.stare, e) }

    private fun Pas.valori(semnal: String) = sonde.filter { it.semnal == semnal }.map { it.valoare }

    private val cuCifre = dupa(Pas(start), EcranSchimbat(1, UBER), NoduriCitite(1, Ecrane.ofertaCompleta))

    private fun linieBolt(text: String, sus: Int, inaltime: Int = 82) = LinieOcr(text, Cutie(152, sus, 962, sus + inaltime))

    private val corpBolt = listOf(500, 700, 900).map { linieBolt("▢ ▢", it) }
    private val pretBolt = linieBolt("21,40 lei (▢, ▢ ▢)", 1375, 114)
    private fun segmenteBolt(k: Int) = (0 until k).map { linieBolt("${5 + it} min • 2.3 km", 1650 + it * 225) }

    // prezente

    @Test
    fun `nodurile cu oferta completa raporteaza toate campurile prezente`() {
        assertEquals(listOf("31"), cuCifre.valori("prezente"))
    }

    @Test
    fun `nodurile cu pret dar fara timpul cursei raporteaza masca fara bitul lui`() {
        val pas = dupa(Pas(start), EcranSchimbat(1, UBER), NoduriCitite(1, Ecrane.ofertaFaraTimpCursa))

        assertEquals(listOf("27"), pas.valori("prezente"))
    }

    @Test
    fun `nodurile fara pret care cer OCR nu raporteaza prezente`() {
        val pas = dupa(Pas(start), EcranSchimbat(1, UBER), NoduriCitite(1, emptyList()))

        assertEquals(emptyList(), pas.valori("prezente"))
    }

    @Test
    fun `OCR-ul cu segment fara pret raporteaza masca fara bitul pretului`() {
        val pas = dupa(
            Pas(start), EcranSchimbat(1, UBER), NoduriCitite(1, emptyList()), OcrCitit(1, Ecrane.ofertaFaraPret),
        )

        assertEquals(listOf("30"), pas.valori("prezente"))
    }

    @Test
    fun `platforma fara parser nu raporteaza nimic despre citire`() {
        val doarBolt = AutomatCard(mapOf(BOLT to OfferParser(BOLT_RO_V1)))
        val pasi = listOf(EcranSchimbat(1, UBER), NoduriCitite(1, Ecrane.ofertaCompleta), OcrCitit(1, Ecrane.ofertaCompleta))
            .runningFold(Pas(start)) { p, e -> doarBolt.trateaza(p.stare, e) }

        assertEquals(emptyList(), pasi.flatMap { it.sonde }.filter { it.semnal in GRUPA_C })
    }

    // bolt_ancore

    @Test
    fun `nodurile Bolt raporteaza cate ancore de segment are oferta`() {
        val pas = dupa(Pas(start), EcranSchimbat(1, BOLT), NoduriCitite(1, corpBolt + pretBolt + segmenteBolt(2)))

        assertEquals(listOf("2"), pas.valori("bolt_ancore"))
    }

    @Test
    fun `peste trei ancore Bolt se raporteaza 3`() {
        val pas = dupa(Pas(start), EcranSchimbat(1, BOLT), NoduriCitite(1, corpBolt + pretBolt + segmenteBolt(5)))

        assertEquals(listOf("3"), pas.valori("bolt_ancore"))
    }

    @Test
    fun `nodurile Bolt fara segment raporteaza zero ancore si pe drumul spre OCR`() {
        val pas = dupa(Pas(start), EcranSchimbat(1, BOLT), NoduriCitite(1, corpBolt))

        assertEquals(listOf<Comanda>(Comanda.FaOcr(1)), pas.comenzi)
        assertEquals(listOf("0"), pas.valori("bolt_ancore"))
    }

    @Test
    fun `citirea Uber nu raporteaza ancore Bolt`() {
        assertEquals(emptyList(), cuCifre.valori("bolt_ancore"))
    }

    // campuri_pierdute

    @Test
    fun `recitirea peste cifre care pierde timpul cursei il raporteaza pierdut`() {
        val pas = dupa(cuCifre, EcranSchimbat(2, UBER), NoduriCitite(2, Ecrane.ofertaFaraTimpCursa))

        assertEquals(listOf("4"), pas.valori("campuri_pierdute"))
    }

    @Test
    fun `recitirea completa peste cifre raporteaza zero campuri pierdute`() {
        val pas = dupa(cuCifre, EcranSchimbat(2, UBER), NoduriCitite(2, Ecrane.ofertaCompleta))

        assertEquals(listOf("0"), pas.valori("campuri_pierdute"))
    }

    @Test
    fun `OCR-ul fara pret peste cifre raporteaza pretul pierdut`() {
        val pas = dupa(cuCifre, EcranSchimbat(2, UBER), NoduriCitite(2, emptyList()), OcrCitit(2, Ecrane.ofertaFaraPret))

        assertEquals(listOf("1"), pas.valori("campuri_pierdute"))
    }

    @Test
    fun `citirea fara card cu cifre nu raporteaza campuri pierdute`() {
        val pas = dupa(Pas(start), EcranSchimbat(1, UBER), NoduriCitite(1, Ecrane.ofertaFaraTimpCursa))

        assertEquals(emptyList(), pas.valori("campuri_pierdute"))
    }

    @Test
    fun `fabricile dau doar valori din vocabular`() {
        assertEquals(listOf("0", "3", "3"), listOf(0, 3, 9).map { SondaCard.ancore(it).valoare })
        val perechi = SondaCard.TOATE.map { it.semnal to it.valoare }
        assertEquals(perechi.size, perechi.toSet().size)
        assertEquals(18 + 4 + 32 + 32, perechi.size)
    }

    /**
     * D-542 pct. 11 (L1): fabricile cu `Int` primesc orice numar; doar automatul le apeleaza, ca un pret sau un numar
     * de minute din alt modul sa nu poata pleca drept masca. `internal` = pe JVM numele primeste sufixul modulului.
     */
    @Test
    fun `fabricile cu Int nu se vad din afara core-lant`() {
        val publice = SondaCard.Companion::class.java.methods.map { it.name }.toSet()
        assertEquals(emptySet(), setOf("ancore", "prezente", "pierdute").intersect(publice))
    }

    private companion object {
        val GRUPA_C = setOf("bolt_ancore", "prezente", "campuri_pierdute")
    }
}
