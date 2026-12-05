package app.trueride.core.calc

import java.math.BigDecimal
import java.math.RoundingMode.HALF_UP
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LeiKmTuraTest {

    @Test
    fun `tura fara gol da valoarea exacta`() {
        val bani = BigDecimal("412.50")
        val km = KmTura(metri = 182400, golMs = 0)

        val rezultat = LeiKmTura.calculeaza(bani, km)

        val valoare = assertIs<LeiPeKm.Valoare>(rezultat)
        assertEquals(BigDecimal("2.26"), valoare.leiPeKm.setScale(2, HALF_UP))
        assertFalse(valoare.aproximativ)
    }

    @Test
    fun `tura cu gol e aproximativa`() {
        val bani = BigDecimal("412.50")
        val km = KmTura(metri = 182400, golMs = 1_500_000)

        val rezultat = LeiKmTura.calculeaza(bani, km)

        val valoare = assertIs<LeiPeKm.Valoare>(rezultat)
        assertEquals(BigDecimal("2.26"), valoare.leiPeKm.setScale(2, HALF_UP))
        assertTrue(valoare.aproximativ)
    }

    @Test
    fun `tura peste miezul noptii`() {
        val bani = BigDecimal("220.00")
        val km = KmTura(metri = 100000, golMs = 0)

        val rezultat = LeiKmTura.calculeaza(bani, km)

        val valoare = assertIs<LeiPeKm.Valoare>(rezultat)
        assertEquals(BigDecimal("2.20"), valoare.leiPeKm.setScale(2, HALF_UP))
        assertFalse(valoare.aproximativ)
    }

    @Test
    fun `km zero sau necunoscut e indisponibil`() {
        val bani = BigDecimal("412.50")
        val kmZero = KmTura(metri = 0, golMs = 0)
        val kmNecunoscut = KmTura(metri = null, golMs = 0)

        val rezultatZero = LeiKmTura.calculeaza(bani, kmZero)
        val rezultatNecunoscut = LeiKmTura.calculeaza(bani, kmNecunoscut)

        assertEquals(LeiPeKm.Indisponibil, rezultatZero)
        assertEquals(LeiPeKm.Indisponibil, rezultatNecunoscut)
    }

    @Test
    fun `bani zero cu km e zero real`() {
        val bani = BigDecimal.ZERO
        val km = KmTura(metri = 12300, golMs = 0)

        val rezultat = LeiKmTura.calculeaza(bani, km)

        val valoare = assertIs<LeiPeKm.Valoare>(rezultat)
        assertEquals(0, valoare.leiPeKm.compareTo(BigDecimal.ZERO))
        assertFalse(valoare.aproximativ)
    }
}
