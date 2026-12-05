package app.trueride.core.calc

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * D-563.1: suma citita (Uber si Bolt, proba 563.1) e deja dupa comision, deci clientul a platit
 * incasat × 100/(100−p), iar platforma a luat incasat × p/(100−p).
 */
class CascadaPlatformaTest {

    private fun calculat(incasat: String, procent: String) =
        assertIs<EstimatPlatforma.Calculat>(CascadaPlatforma.estimat(BigDecimal(incasat), BigDecimal(procent)))

    @Test
    fun `75 lei incasati la 25 la suta inseamna comision 25 si 100 platiti de clienti`() {
        val e = calculat("75", "25")
        assertEquals(0, BigDecimal("25").compareTo(e.comision))
        assertEquals(0, BigDecimal("100").compareTo(e.platit))
    }

    @Test
    fun `procentul zero nu adauga nimic`() {
        val e = calculat("75", "0")
        assertEquals(0, e.comision.signum())
        assertEquals(0, BigDecimal("75").compareTo(e.platit))
    }

    @Test
    fun `comisionul nu se rotunjeste in calcul`() {
        // 100 × 20/80 = 25; 10 × 30/70 = 4,2857142857…: zecimalele raman, rotunjirea e doar la afisare.
        val e = calculat("10", "30")
        // Precizia de lucru a proiectului: 16 cifre semnificative (OfferCalculator.WORKING_PRECISION).
        assertEquals(0, BigDecimal("4.285714285714286").compareTo(e.comision))
        assertEquals(0, e.platit.compareTo(BigDecimal("10").add(e.comision)))
    }

    @Test
    fun `procentul 100 e stare, nu impartire la zero`() =
        assertEquals(EstimatPlatforma.ProcentInvalid, CascadaPlatforma.estimat(BigDecimal("75"), BigDecimal("100")))

    @Test
    fun `procentul negativ e stare`() =
        assertEquals(EstimatPlatforma.ProcentInvalid, CascadaPlatforma.estimat(BigDecimal("75"), BigDecimal("-1")))

    @Test
    fun `procentul peste 100 e stare`() =
        assertEquals(EstimatPlatforma.ProcentInvalid, CascadaPlatforma.estimat(BigDecimal("75"), BigDecimal("120")))

    @Test
    fun `incasat zero da comision zero`() {
        val e = calculat("0", "25")
        assertEquals(0, e.comision.signum())
        assertEquals(0, e.platit.signum())
    }
}
