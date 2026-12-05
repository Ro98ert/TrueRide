package app.trueride.core.parse.metamorfic

import app.trueride.core.model.ParsedOffer
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals

class JudecatorTest {
    private fun o(price: String? = null, currency: String? = null, km: String? = null) =
        ParsedOffer(price = price?.let(::BigDecimal), currency = currency, tripDistance = km?.let(::BigDecimal))

    @Test fun `aceeasi valoare scrisa altfel e IDENTIC`() =
        assertEquals(Verdict.IDENTIC, Judecator.judeca(o(price = "4"), o(price = "4.00"))["price"])
    @Test fun `valoare devenita necunoscuta e PIERDUT`() =
        assertEquals(Verdict.PIERDUT, Judecator.judeca(o(price = "12.34"), o())["price"])
    @Test fun `alta valoare e ALTA_CIFRA`() =
        assertEquals(Verdict.ALTA_CIFRA, Judecator.judeca(o(km = "4.5"), o(km = "45"))["tripDistance"])
    @Test fun `necunoscut ramas necunoscut e IDENTIC`() =
        assertEquals(Verdict.IDENTIC, Judecator.judeca(o(), o())["pickupMinutes"])
    @Test fun `valoare aparuta din necunoscut e APARUT`() =
        assertEquals(Verdict.APARUT, Judecator.judeca(o(), o(price = "9.99"))["price"])
    @Test fun `moneda se judeca la fel ca o cifra`() {
        assertEquals(Verdict.ALTA_CIFRA, Judecator.judeca(o(currency = "RON"), o(currency = "EUR"))["currency"])
        assertEquals(Verdict.PIERDUT, Judecator.judeca(o(currency = "RON"), o())["currency"])
    }
    @Test fun `harta are exact cele sase campuri`() =
        assertEquals(Judecator.CAMPURI.toSet(), Judecator.judeca(o(), o()).keys)
    @Test fun `cel mai grav verdict castiga`() =
        assertEquals(Verdict.ALTA_CIFRA, listOf(Verdict.PIERDUT, Verdict.ALTA_CIFRA, Verdict.APARUT).maxOrNull())
}
