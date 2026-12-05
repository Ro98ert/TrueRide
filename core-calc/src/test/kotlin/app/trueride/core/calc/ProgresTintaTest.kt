package app.trueride.core.calc

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProgresTintaTest {

    @Test
    fun `doua curse de 24,60 din 200 lasa 150,80 si umplu 0,246`() {
        val p = ProgresTinta.calculeaza(BigDecimal("49.20"), BigDecimal("200"))!!

        assertFalse(p.atinsa)
        assertEquals(0, p.rest.compareTo(BigDecimal("150.80")))
        assertEquals(0, p.surplus.signum())
        assertEquals(0, p.fractie.compareTo(BigDecimal("0.246")))
    }

    @Test
    fun `zero lei azi da bara goala si restul intreg`() {
        val p = ProgresTinta.calculeaza(BigDecimal.ZERO, BigDecimal("200"))!!

        assertFalse(p.atinsa)
        assertEquals(0, p.rest.compareTo(BigDecimal("200")))
        assertEquals(0, p.surplus.signum())
        assertEquals(0, p.fractie.signum())
    }

    @Test
    fun `215 din 200 e atinsa cu surplus 15 si bara plina`() {
        val p = ProgresTinta.calculeaza(BigDecimal("215"), BigDecimal("200"))!!

        assertTrue(p.atinsa)
        assertEquals(0, p.rest.signum())
        assertEquals(0, p.surplus.compareTo(BigDecimal("15")))
        assertEquals(0, p.fractie.compareTo(BigDecimal.ONE))
    }

    @Test
    fun `200,00 fata de 200 e atinsa fara surplus`() {
        val p = ProgresTinta.calculeaza(BigDecimal("200.00"), BigDecimal("200"))!!

        assertTrue(p.atinsa)
        assertEquals(0, p.rest.signum())
        assertEquals(0, p.surplus.compareTo(BigDecimal.ZERO))
        assertEquals(0, p.fractie.compareTo(BigDecimal.ONE))
    }

    @Test
    fun `fara tinta nu exista progres`() {
        assertNull(ProgresTinta.calculeaza(BigDecimal("49.20"), null))
    }
}
