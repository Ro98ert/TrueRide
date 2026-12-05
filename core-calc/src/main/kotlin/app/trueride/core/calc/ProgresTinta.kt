package app.trueride.core.calc

import java.math.BigDecimal
import java.math.MathContext

data class Progres(
    val atinsa: Boolean,
    val rest: BigDecimal,
    val surplus: BigDecimal,
    val fractie: BigDecimal,
)

object ProgresTinta {
    fun calculeaza(suma: BigDecimal, tinta: BigDecimal?): Progres? {
        if (tinta == null) return null

        val atinsa = suma.compareTo(tinta) >= 0
        return Progres(
            atinsa = atinsa,
            rest = tinta.subtract(suma).max(BigDecimal.ZERO),
            surplus = suma.subtract(tinta).max(BigDecimal.ZERO),
            fractie = if (atinsa) {
                BigDecimal.ONE
            } else {
                suma.divide(tinta, MathContext.DECIMAL64)
                    .max(BigDecimal.ZERO)
                    .min(BigDecimal.ONE)
            },
        )
    }
}
