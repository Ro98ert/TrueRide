package app.trueride.core.parse.metamorfic

import app.trueride.core.parse.BOLT_RO_V1
import app.trueride.core.parse.Cutie
import app.trueride.core.parse.LinieOcr
import app.trueride.core.parse.UBER_EN_V1
import app.trueride.core.parse.UBER_RO_V1
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class RelatiiTest {
    private fun l(text: String, st: Int, sus: Int, dr: Int, jos: Int) = LinieOcr(text, Cutie(st, sus, dr, jos))
    private val ecran = listOf(l("RON12.34", 88, 1469, 568, 1551), l("7 mins (2.9 km) away", 88, 1750, 538, 1798),
        l("11 mins (4.5 km) trip", 88, 1890, 518, 1940), l("12\u00A0RON", 88, 900, 288, 940), l("▢", 88, 1000, 238, 1038))

    @Test fun `R1 scaleaza toate coordonatele cu acelasi factor`() =
        assertEquals(Cutie(106, 1763, 682, 1861), Relatii.variante(Relatie.R1_SCARA, ecran, 1).single { it.nume == "f1.2" }.linii[0].cutie)
    @Test fun `R1 rotunjeste jumatatea in sus`() =
        assertEquals(5, Relatii.variante(Relatie.R1_SCARA, listOf(l("x", 5, 10, 20, 30)), 1).single { it.nume == "f0.9" }.linii[0].cutie.stanga)
    @Test fun `R2 muta toate casetele cu acelasi pas`() {
        val v = Relatii.variante(Relatie.R2_MUTARE, ecran, 1).single { it.nume == "dy211" }
        assertEquals(ecran.map { it.cutie.copy(stanga = it.cutie.stanga + 13, dreapta = it.cutie.dreapta + 13, sus = it.cutie.sus + 211, jos = it.cutie.jos + 211) }, v.linii.map { it.cutie })
        assertEquals(ecran.map { it.text }, v.linii.map { it.text })
    }
    @Test fun `R3 misca marginea cu 1-3 px, iar R1 si R3 pastreaza inaltimea pozitiva`() {
        val mici = ecran + l("x", 0, 100, 10, 101)
        assertEquals(listOf("s0", "s1", "s2"), Relatii.variante(Relatie.R3_TREMUR, mici, 7).map { it.nume })
        for (v in Relatii.variante(Relatie.R3_TREMUR, mici, 7)) mici.zip(v.linii).forEach { (a, b) ->
            assertTrue(abs(b.cutie.sus - a.cutie.sus) in 1..3); assertTrue(b.cutie.jos > b.cutie.sus) }
        // 1502..1503 x 0,8 = 1201,6..1202,4 -> 1202..1202 fara garda
        val variante = Relatii.variante(Relatie.R1_SCARA, listOf(l("x", 0, 1502, 10, 1503)), 1)
        assertEquals(listOf("f0.8", "f0.9", "f1.1", "f1.2"), variante.map { it.nume })
        for (v in variante)
            assertTrue(v.linii[0].cutie.jos > v.linii[0].cutie.sus, v.nume)
    }
    @Test fun `aceeasi saminta da aceleasi variante, alta saminta altele`() {
        assertEquals(Relatii.variante(Relatie.R3_TREMUR, ecran, 7), Relatii.variante(Relatie.R3_TREMUR, ecran, 7))
        assertNotEquals(Relatii.variante(Relatie.R6_ORDINE, ecran, 7), Relatii.variante(Relatie.R6_ORDINE, ecran, 8))
    }
    @Test fun `R4 adauga un singur rand care nu e suma si nici ancora in nicio regula`() {
        val v = Relatii.variante(Relatie.R4_RAND_STRAIN, ecran, 1)
        assertEquals(listOf("sus", "mijloc", "jos"), v.map { it.nume })
        v.forEach { assertEquals(ecran.size + 1, it.linii.size); assertEquals(1, it.linii.count { x -> x.text == Relatii.TEXT_STRAIN }) }
        for (r in listOf(UBER_RO_V1, UBER_EN_V1, BOLT_RO_V1).map { it.reguli })
            for (p in listOf(r.sumaPattern, r.segmentAncoraPattern, r.minutePattern, r.distantaPattern))
                assertFalse(Regex(p).containsMatchIn(Relatii.TEXT_STRAIN))
    }
    @Test fun `R4 pe lista goala nu da variante`() = assertTrue(Relatii.variante(Relatie.R4_RAND_STRAIN, emptyList(), 1).isEmpty())
    @Test fun `R5i scoate NBSP din toate randurile`() =
        assertFalse(Relatii.variante(Relatie.R5I_NBSP_IN_SPATIU, ecran, 1).single().linii.any { '\u00A0' in it.text })
    @Test fun `R5ii pune NBSP doar in randurile cu suma`() {
        val v = Relatii.variante(Relatie.R5II_SPATIU_IN_NBSP, listOf(l("12 RON", 0, 0, 9, 9), l("3 min (1,2 km)", 0, 20, 9, 29)), 1).single()
        assertEquals(listOf("12\u00A0RON", "3 min (1,2 km)"), v.linii.map { it.text })
    }
    @Test fun `R6 pastreaza multimea de randuri`() {
        assertEquals(listOf("perm0", "perm1", "perm2", "invers"), Relatii.variante(Relatie.R6_ORDINE, ecran, 3).map { it.nume })
        Relatii.variante(Relatie.R6_ORDINE, ecran, 3).forEach { assertEquals(ecran.toSet(), it.linii.toSet()); assertEquals(ecran.size, it.linii.size) }
    }
    @Test fun `PIERDUT e incalcare doar la relatiile fara pierdere`() {
        assertEquals(setOf(Relatie.R2_MUTARE, Relatie.R5I_NBSP_IN_SPATIU, Relatie.R6_ORDINE), Relatie.entries.filter { it.incalcare(Verdict.PIERDUT) }.toSet())
        assertTrue(Relatie.entries.all { it.incalcare(Verdict.APARUT) && it.incalcare(Verdict.ALTA_CIFRA) && !it.incalcare(Verdict.IDENTIC) })
    }
}
