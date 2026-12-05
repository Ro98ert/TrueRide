package app.trueride.core.parse.metamorfic

import app.trueride.core.model.ParsedOffer
import java.math.BigDecimal

enum class Verdict { IDENTIC, PIERDUT, APARUT, ALTA_CIFRA }

object Judecator {
    val CAMPURI: List<String> = listOf("price", "pickupMinutes", "pickupDistance", "tripMinutes", "tripDistance", "currency")

    fun judeca(o: ParsedOffer, oPrim: ParsedOffer): Map<String, Verdict> =
        CAMPURI.associateWith { camp ->
            val (valoare, valoarePrim) = when (camp) {
                "price" -> o.price to oPrim.price
                "pickupMinutes" -> o.pickupMinutes to oPrim.pickupMinutes
                "pickupDistance" -> o.pickupDistance to oPrim.pickupDistance
                "tripMinutes" -> o.tripMinutes to oPrim.tripMinutes
                "tripDistance" -> o.tripDistance to oPrim.tripDistance
                "currency" -> o.currency to oPrim.currency
                else -> error("Camp necunoscut: $camp")
            }
            when {
                valoare == null && valoarePrim == null -> Verdict.IDENTIC
                valoarePrim == null -> Verdict.PIERDUT
                valoare == null -> Verdict.APARUT
                valoare is BigDecimal && valoarePrim is BigDecimal ->
                    if (valoare.compareTo(valoarePrim) == 0) Verdict.IDENTIC else Verdict.ALTA_CIFRA
                valoare == valoarePrim -> Verdict.IDENTIC
                else -> Verdict.ALTA_CIFRA
            }
        }
}
