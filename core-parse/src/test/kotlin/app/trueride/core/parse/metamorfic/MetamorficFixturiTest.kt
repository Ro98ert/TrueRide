package app.trueride.core.parse.metamorfic

import app.trueride.core.parse.ReplayFixturi
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MetamorficFixturiTest {
    private val radacina = File(requireNotNull(System.getProperty("fixtures.dir")))
    private val fisiere = RulareMetamorfica.fixturi(radacina)

    private fun verifica(r: Relatie) {
        val cazuri = fisiere.flatMap { RulareMetamorfica.cazuriFisier(radacina, it, r) }
        val n = cazuri.sumOf { it.incalcari.size }
        assertEquals(0, n, RulareMetamorfica.raport(r, cazuri))
    }

    @Test fun `fiecare relatie schimba cel putin o varianta pe fixturi`() {
        for (relatie in Relatie.entries) {
            var n = 0
            var schimbate = 0
            for (fisier in fisiere) {
                val linii = ReplayFixturi.linii(fisier)
                val saminta = RulareMetamorfica.nume(radacina, fisier).hashCode()
                val variante = Relatii.variante(relatie, linii, saminta)
                n += variante.size
                schimbate += variante.count { it.linii != linii }
            }
            assertTrue(schimbate > 0, "${relatie.id}: 0 variante schimbate din $n")
        }
    }

    @Test fun `R1 scara nu schimba citirea`() = verifica(Relatie.R1_SCARA)
    @Test fun `R2 mutarea nu schimba citirea`() = verifica(Relatie.R2_MUTARE)
    @Test fun `R3 tremurul nu schimba citirea`() = verifica(Relatie.R3_TREMUR)
    @Test fun `R4 randul strain nu schimba citirea`() = verifica(Relatie.R4_RAND_STRAIN)
    @Test fun `R5i nbsp in spatiu nu schimba citirea`() = verifica(Relatie.R5I_NBSP_IN_SPATIU)
    @Test fun `R5ii spatiu in nbsp nu schimba citirea`() = verifica(Relatie.R5II_SPATIU_IN_NBSP)
    @Test fun `R6 ordinea nu schimba citirea`() = verifica(Relatie.R6_ORDINE)
}
