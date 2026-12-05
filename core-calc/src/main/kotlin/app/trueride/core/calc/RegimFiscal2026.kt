package app.trueride.core.calc

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Salariul minim al unei jumatati de an si suma netaxata de la el (OUG 89/2025 art. III, HG 146/2026). */
data class PerioadaSalariu(val minim: BigDecimal, val netaxat: BigDecimal)

/** Contributiile si impozitul unui salariu, pe luna. `cam` e platit de firma, nu scade din net. */
data class Salariu(
    val cas: BigDecimal,
    val cass: BigDecimal,
    val impozit: BigDecimal,
    val cam: BigDecimal,
    val net: BigDecimal,
)

/** Darile unui PFA, pe an. */
data class TaxeAn(val impozit: BigDecimal, val cas: BigDecimal, val cass: BigDecimal)

/** SRL micro pe an: micro 1 %, salariul administratorului, tot profitul ca dividend (D-482). */
data class Srl(
    val micro: BigDecimal,
    val salariu: Salariu,
    val impozitDividende: BigDecimal,
    val dividendNet: BigDecimal,
    val cassDividende: BigDecimal,
    val profit: BigDecimal,
    val ramane: BigDecimal,
)

/**
 * Regulile fiscale 2026 (D-467–D-486), portate 1:1 din oracolul oracolul privat `calc.js` (`taxe`).
 *
 * Fara rotunjire la bani in lant (CLAUDE.md §5): rotunjirea la 2 zecimale se face doar la afisare. Singura
 * rotunjire de aici e la 16 cifre semnificative, dupa fiecare impartire, exact unde o face oracolul; adunarile,
 * scaderile si inmultirile raman exacte. Intrare imposibila (brut sau norma <= 0, procent in afara 0…100,
 * suma negativa) → null, adica „necunoscut”, niciodata 0 (invariantul 6). Clasele de mai sus tin BigDecimal cu scala:
 * nu le compara cu `==` (937.5 ≠ 937.50), ci suma cu suma, prin `compareTo`.
 */
object RegimFiscal2026 {
    private val MC: MathContext = OfferCalculator.WORKING_PRECISION
    private val O_SUTA = BigDecimal(100)

    /** Plafoanele CAS/CASS pe 2026 folosesc salariul minim de la 1 ianuarie (art. 135¹). */
    val SALARIU_MINIM: BigDecimal = BigDecimal("4050")

    /** Ian–iun: 4.050 / 300. Din iulie: 4.325 / 200. Scutirea doar la brut = minimul (D-486). */
    val H1 = PerioadaSalariu(SALARIU_MINIM, BigDecimal("300"))
    val H2 = PerioadaSalariu(BigDecimal("4325"), BigDecimal("200"))

    internal fun pc(x: BigDecimal, procent: BigDecimal): BigDecimal = x.multiply(procent).divide(O_SUTA, MC)
    private fun pc(x: BigDecimal, procent: String) = pc(x, BigDecimal(procent))
    private fun sm(k: Int): BigDecimal = SALARIU_MINIM.multiply(BigDecimal(k))
    private fun max0(x: BigDecimal): BigDecimal = x.max(BigDecimal.ZERO)
    internal fun intreProcente(p: BigDecimal): Boolean = p.signum() >= 0 && p <= O_SUTA

    /**
     * Deducerea personala fara persoane in intretinere (Codul fiscal art. 77, verificat pe legislatie.just.ro,
     * D-486): 20 % din minim la brut <= minim, −0,5 pp la fiecare 50 lei incepute peste minim, 0 peste minim + 2.000.
     */
    private fun deducere(brut: BigDecimal, per: PerioadaSalariu): BigDecimal {
        if (brut > per.minim.add(BigDecimal(2000))) return BigDecimal.ZERO
        val peste = brut.subtract(per.minim)
        // CEILING: 1 leu peste minim incepe deja o treapta noua; impartit in BigDecimal, fara virgula mobila.
        // Abatere voita de la oracol: el rotunjeste peste/50 la 16 cifre inainte de ceil; difera doar peste 16 cifre.
        val trepte = if (peste.signum() <= 0) BigDecimal.ZERO else peste.divide(BigDecimal(50), 0, RoundingMode.CEILING)
        return pc(per.minim, max0(BigDecimal(20).subtract(trepte.multiply(BigDecimal("0.5")))))
    }

    /** Salariul pe luna; null la brut <= 0. */
    fun salariu(brut: BigDecimal, per: PerioadaSalariu): Salariu? {
        if (brut.signum() <= 0) return null
        val netaxat = if (brut.compareTo(per.minim) == 0) per.netaxat else BigDecimal.ZERO // D-486
        val baza = brut.subtract(netaxat)
        val cas = pc(baza, "25")
        val cass = pc(baza, "10")
        val impozit = pc(max0(baza.subtract(cas).subtract(cass).subtract(deducere(brut, per))), "10")
        return Salariu(cas, cass, impozit, cam = pc(baza, "2.25"), net = brut.subtract(cas).subtract(cass).subtract(impozit))
    }

    /** Baza CAS: 24 de salarii, 12, sau nimic sub 12 (art. 148). */
    private fun bazaCas(venit: BigDecimal): BigDecimal? = when {
        venit >= sm(24) -> sm(24)
        venit >= sm(12) -> sm(12)
        else -> null
    }

    /** CASS: venitul, dar minim 6 salarii si maxim 72. */
    private fun cass(venit: BigDecimal): BigDecimal = pc(venit.max(sm(6)).min(sm(72)), "10")

    /** PFA pe norma, pe an; CAS/CASS nu scad din baza impozitului (art. 69², 118). Null la norma <= 0 sau reducere in afara 0…100. */
    fun norma(normaAn: BigDecimal, reducereProcent: BigDecimal): TaxeAn? {
        if (normaAn.signum() <= 0 || !intreProcente(reducereProcent)) return null
        val v = normaAn.subtract(pc(normaAn, reducereProcent))
        val cas = bazaCas(v)?.let { pc(it, "25") } ?: BigDecimal.ZERO
        return TaxeAn(impozit = pc(v, "10"), cas = cas, cass = cass(v))
    }

    /** PFA in sistem real, pe an; pierdere sau zero → nimic de plata (art. 174 alin. (2)). Pierderea e o stare, nu necunoscut. */
    fun real(netAn: BigDecimal): TaxeAn {
        if (netAn.signum() <= 0) return TaxeAn(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO)
        val cas = bazaCas(netAn)?.let { pc(it, "25") } ?: BigDecimal.ZERO
        // In baza impozitului scade CASS-ul pe venitul real (plafonat la 72), nu pe minimul de 6 salarii.
        val cassInBaza = pc(netAn.min(sm(72)), "10")
        return TaxeAn(impozit = pc(max0(netAn.subtract(cas).subtract(cassInBaza)), "10"), cas = cas, cass = cass(netAn))
    }

    /** SRL micro pe an. Null la venit sau cheltuieli negative ori salariu imposibil; profitul negativ e o stare. */
    fun srl(venitAn: BigDecimal, cheltAn: BigDecimal, brut: BigDecimal, per: PerioadaSalariu): Srl? {
        if (venitAn.signum() < 0 || cheltAn.signum() < 0) return null
        val s = salariu(brut, per) ?: return null
        val doisprezece = BigDecimal(12)
        val micro = pc(venitAn, "1")
        val profit = venitAn.subtract(micro).subtract(brut.add(s.cam).multiply(doisprezece)).subtract(cheltAn)
        val divBrut = max0(profit)
        val impDiv = pc(divBrut, "16")
        val divNet = divBrut.subtract(impDiv)
        val bazaCassDiv = when {
            divNet >= sm(24) -> sm(24)
            divNet >= sm(12) -> sm(12)
            divNet >= sm(6) -> sm(6)
            else -> null
        }
        val cassDiv = bazaCassDiv?.let { pc(it, "10") } ?: BigDecimal.ZERO
        val dinFirma = if (profit.signum() < 0) profit else divNet.subtract(cassDiv)
        return Srl(micro, s, impDiv, divNet, cassDiv, profit, ramane = s.net.multiply(doisprezece).add(dinFirma))
    }
}
