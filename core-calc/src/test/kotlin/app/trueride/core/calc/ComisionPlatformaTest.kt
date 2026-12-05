package app.trueride.core.calc

import app.trueride.core.model.PriceBasis
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** D-564.2: pretul brut (o platforma viitoare) se reduce cu comisionul platformei inainte de calcul; restul ramane cum e citit. */
class ComisionPlatformaTest {

    private val douazeci = BigDecimal("20")

    @Test
    fun `pretul brut scade comisionul din procent`() {
        val net = ComisionPlatforma.pretNet(BigDecimal("30"), PriceBasis.GROSS, douazeci)
        assertEquals(0, BigDecimal("24").compareTo(net))
    }

    @Test
    fun `pretul brut cu zecimale nu se rotunjeste in calcul`() {
        // 33,33 x 0,8 = 26,664: trei zecimale raman, rotunjirea e doar la afisare.
        val net = ComisionPlatforma.pretNet(BigDecimal("33.33"), PriceBasis.GROSS, douazeci)
        assertEquals(0, BigDecimal("26.664").compareTo(net))
    }

    @Test
    fun `pretul net ramane neschimbat`() {
        assertEquals(BigDecimal("30"), ComisionPlatforma.pretNet(BigDecimal("30"), PriceBasis.NET, douazeci))
    }

    @Test
    fun `baza necunoscuta nu scade nimic`() {
        assertEquals(BigDecimal("30"), ComisionPlatforma.pretNet(BigDecimal("30"), PriceBasis.UNKNOWN, douazeci))
    }

    @Test
    fun `comision zero lasa pretul brut intreg`() {
        val net = ComisionPlatforma.pretNet(BigDecimal("30"), PriceBasis.GROSS, BigDecimal.ZERO)
        assertEquals(0, BigDecimal("30").compareTo(net))
    }

    @Test
    fun `comision o suta da zero lei`() {
        val net = ComisionPlatforma.pretNet(BigDecimal("30"), PriceBasis.GROSS, BigDecimal("100"))
        assertEquals(0, BigDecimal.ZERO.compareTo(net))
    }

    @Test
    fun `comision peste o suta pastreaza pretul negativ, nu il taie la zero`() {
        // Pct. 9 (a): in afara 0-100 % nu se limiteaza; 30 x (1 - 1,2) = -6.
        val net = ComisionPlatforma.pretNet(BigDecimal("30"), PriceBasis.GROSS, BigDecimal("120"))
        assertEquals(0, BigDecimal("-6").compareTo(net), "net = $net")
    }

    @Test
    fun `pretul lipsa ramane necunoscut, nu zero`() {
        assertNull(ComisionPlatforma.pretNet(null, PriceBasis.GROSS, douazeci))
    }
}
