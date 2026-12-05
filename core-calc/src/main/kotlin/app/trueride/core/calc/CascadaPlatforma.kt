package app.trueride.core.calc

import java.math.BigDecimal

/** Partea platformei estimata din suma incasata (D-563.1); procent imposibil = stare, nu exceptie. */
sealed interface EstimatPlatforma {
    data class Calculat(val platit: BigDecimal, val comision: BigDecimal) : EstimatPlatforma
    data object ProcentInvalid : EstimatPlatforma
}

/**
 * D-563.1: suma citita (Uber si, dupa proba 563.1, si Bolt) e deja dupa comision. Clientul a platit
 * incasat × 100/(100−p); platforma a luat incasat × p/(100−p). Aceeasi formula pentru ambele platforme.
 */
object CascadaPlatforma {
    private val O_SUTA = BigDecimal("100")

    /** Fara rotunjire: valorile intra in cascada, rotunjirea e doar la afisare (ca ComisionPlatforma). */
    fun estimat(incasat: BigDecimal, procent: BigDecimal): EstimatPlatforma {
        // p = 100 ar insemna impartire la zero; intreProcente accepta 100, deci il excludem aici.
        if (!RegimFiscal2026.intreProcente(procent) || procent.compareTo(O_SUTA) == 0) return EstimatPlatforma.ProcentInvalid
        val comision = incasat.multiply(procent).divide(O_SUTA.subtract(procent), OfferCalculator.WORKING_PRECISION)
        return EstimatPlatforma.Calculat(platit = incasat.add(comision), comision = comision)
    }
}
