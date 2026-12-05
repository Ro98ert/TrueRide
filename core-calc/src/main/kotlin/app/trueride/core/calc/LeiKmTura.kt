package app.trueride.core.calc

import java.math.BigDecimal
import java.math.MathContext

data class KmTura(val metri: Long?, val golMs: Long)

sealed interface LeiPeKm {
    data object Indisponibil : LeiPeKm
    data class Valoare(val leiPeKm: BigDecimal, val aproximativ: Boolean) : LeiPeKm
}

object LeiKmTura {
    fun calculeaza(bani: BigDecimal, km: KmTura): LeiPeKm {
        val metri = km.metri ?: return LeiPeKm.Indisponibil
        if (metri <= 0) return LeiPeKm.Indisponibil

        return LeiPeKm.Valoare(
            leiPeKm = bani.multiply(BigDecimal("1000"))
                .divide(BigDecimal.valueOf(metri), MathContext.DECIMAL64),
            aproximativ = km.golMs > 0,
        )
    }
}
