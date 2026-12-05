package app.trueride.core.parse.metamorfic

import app.trueride.core.model.ParsedOffer
import app.trueride.core.parse.LinieOcr
import app.trueride.core.parse.ReplayFixturi
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ControlMetamorficTest {
    private val radacina = File(requireNotNull(System.getProperty("fixtures.dir")))
    private val fisiere = RulareMetamorfica.fixturi(radacina)
    private fun incalcari(r: Relatie, citeste: (File) -> (List<LinieOcr>) -> ParsedOffer) =
        fisiere.flatMap { f -> RulareMetamorfica.cazuriFisier(radacina, f, r, citeste(f)) }.flatMap { it.incalcari }.toSet()
    private fun real(f: File) = ReplayFixturi.parserPentru(ReplayFixturi.aplicatieDin(f))
    // Doar incalcarile pe care parserul real NU le are: altfel o incalcare reala (spec 5.2 prezice la R6) face controlul vacuu.
    private fun noi(r: Relatie, decorat: (File) -> (List<LinieOcr>) -> ParsedOffer) =
        incalcari(r, decorat) - incalcari(r) { f -> real(f)::parseaza }

    // Exportul public are doar seturile publicate din fixtures/ (91 de oferte); setul privat complet are mai multe.
    @Test fun `cititorul vede toate cele 91 de oferte publicate`() = assertTrue(fisiere.size >= 91)
    // Control pozitiv R2: un parser care depinde de pozitia absoluta (sare randurile cu sus >= 1800) trebuie prins.
    @Test fun `un parser dependent de pozitie pica relatia R2`() =
        assertTrue(noi(Relatie.R2_MUTARE) { f -> { l -> real(f).parseaza(l.filter { it.cutie.sus < 1800 }) } }.isNotEmpty())
    // Control pozitiv R6: un parser care sare ultimul rand din lista depinde de ordine.
    @Test fun `un parser dependent de ordine pica relatia R6`() =
        assertTrue(noi(Relatie.R6_ORDINE) { f -> { l -> real(f).parseaza(l.dropLast(1)) } }.isNotEmpty())
    // Control negativ: aceeasi intrare, acelasi rezultat.
    @Test fun `doua rulari dau aceleasi cazuri`() = listOf(Relatie.R3_TREMUR, Relatie.R6_ORDINE).forEach { r ->
        assertEquals(fisiere.flatMap { RulareMetamorfica.cazuriFisier(radacina, it, r) }, fisiere.flatMap { RulareMetamorfica.cazuriFisier(radacina, it, r) }) }
    @Test fun `raportul incepe cu numarul si nu contine textul liniilor`() {
        val c = Caz("uber/a.json", Relatie.R2_MUTARE, "dy37", mapOf("price" to Verdict.PIERDUT))
        val r = RulareMetamorfica.raport(Relatie.R2_MUTARE, listOf(c))
        assertEquals(listOf("1 incalcari la R2_mutare (din 1 cazuri)", "uber/a.json · R2_mutare/dy37 · price · PIERDUT"), r.lines())
    }
}
