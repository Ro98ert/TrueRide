package app.trueride.core.calc

import app.trueride.core.model.PriceBasis
import java.math.BigDecimal

/**
 * Pastrat pentru o platforma viitoare care afiseaza pretul brut (D-564.2). Uber si Bolt afiseaza
 * deja pretul net (D-563.1), deci cardul nu mai apeleaza aceasta functie; pretul brut s-ar reduce
 * cu comisionul platformei, ca cifrele cardului sa spuna cat ramane soferului.
 * Baza necunoscuta nu scade nimic: o deducere ghicita ar fi o cifra inventata.
 */
object ComisionPlatforma {
    private val O_SUTA = BigDecimal("100")

    /** Fara rotunjire: valoarea intra in lantul de calcul, rotunjirea e doar la afisare. */
    fun pretNet(pret: BigDecimal?, baza: PriceBasis, procent: BigDecimal): BigDecimal? {
        if (pret == null || baza != PriceBasis.GROSS) return pret
        val ramas = O_SUTA.subtract(procent).divide(O_SUTA, OfferCalculator.WORKING_PRECISION)
        return pret.multiply(ramas, OfferCalculator.WORKING_PRECISION)
    }
}
