package app.trueride.core.calc

import java.math.BigDecimal
import java.math.MathContext

enum class Incadrare { CIM, PFA_NORMA, PFA_REAL, SRL }

/** Rata de credit nu e cheltuiala deductibila (scade doar din ce-ti ramane); leasingul e. */
enum class TipRata { CREDIT, LEASING }

/** Costurile fixe ale masinii, pe luna. */
data class CosturiFixe(val alte: BigDecimal, val rata: BigDecimal, val tipRata: TipRata)

/** Flota: comisionul ei din incasari, taxa fixa pe saptamana, TVA pe comisioanele platformelor. */
data class Flota(
    val comisionProcent: BigDecimal,
    val taxaSaptamanala: BigDecimal,
    val tva: Boolean,
    val comisionUberProcent: BigDecimal,
    val comisionBoltProcent: BigDecimal,
)

/**
 * Intrarea bonului pe o perioada de [zile]. [masinaVar] = costul pe km × km al perioadei, calculat in stratul app
 * (D-470, D-478); null = necunoscut. [brut] si [perioada] se folosesc la CIM si SRL, [norma] (pe an) si
 * [reducereProcent] la PFA pe norma. [alteLunar], [perioada] si [reducereProcent] n-au valoare implicita: stratul app
 * spune explicit 0 sau H1/H2, ca un camp uitat sa nu devina tacit zero (invariantul 6).
 */
data class IntrareBon(
    val incadrare: Incadrare,
    val zile: Int,
    val incasatUber: BigDecimal,
    val incasatBolt: BigDecimal,
    val masinaVar: BigDecimal?,
    val fixe: CosturiFixe? = null,
    val alteLunar: BigDecimal,
    val flota: Flota? = null,
    val brut: BigDecimal? = null,
    val perioada: PerioadaSalariu,
    val norma: BigDecimal? = null,
    val reducereProcent: BigDecimal,
)

enum class TipRand { INCASAT, BRUT, MASINA, COMISION, TAXA_FLOTA, TVA, ALTE, MICRO, CAS, CASS, IMPOZIT, CAM, IMPOZIT_DIV, CASS_DIV }

data class RandBon(val tip: TipRand, val suma: BigDecimal)

/** Bara in 3 bucati; suma lor = plecarea. [taxe] = tot ce nu e masina. */
data class BaraBon(val ramane: BigDecimal, val masina: BigDecimal, val taxe: BigDecimal)

sealed interface RezultatBon {
    /**
     * [randuri]: primul e plecarea (incasat sau brut), restul se scad. [taxe] = doar randurile de taxa.
     * Nu compara cu `==`: BigDecimal tine scala (937.5 ≠ 937.50); compara sumele cu `compareTo`.
     */
    data class Calculat(
        val randuri: List<RandBon>,
        val plecare: BigDecimal,
        val ramane: BigDecimal,
        val taxe: BigDecimal,
        val bara: BaraBon,
    ) : RezultatBon

    /** O intrare lipsa sau imposibila: bonul nu arata cifre (invariantul 6). */
    data object Necunoscut : RezultatBon
}

/**
 * Bonul „Ce iti ramane” al perioadei (D-476), portat 1:1 din `taxe.bon` din oracolul
 * oracolul privat `calc.js`. Rotunjirea la 16 cifre doar unde o face oracolul: zile/365, sumele lunare
 * si anuale aduse la perioada, ÷zile, ÷7; restul exact. Fara rotunjire la bani: aceea e la afisare.
 */
object BonRamane {
    private val MC: MathContext = OfferCalculator.WORKING_PRECISION
    private val TAXE = setOf(TipRand.MICRO, TipRand.CAS, TipRand.CASS, TipRand.IMPOZIT, TipRand.CAM, TipRand.IMPOZIT_DIV, TipRand.CASS_DIV, TipRand.TVA)
    private val ZERO = BigDecimal.ZERO

    /** Aduce sume lunare si anuale la perioada si o suma a perioadei inapoi la an. */
    private class Perioada(private val zile: Int) {
        private val f = BigDecimal(zile).divide(BigDecimal(365), MC)
        fun luna(v: BigDecimal): BigDecimal = v.multiply(BigDecimal(12)).multiply(f).round(MC)
        fun an(v: BigDecimal): BigDecimal = v.multiply(f).round(MC)
        fun inapoi(v: BigDecimal): BigDecimal = v.multiply(BigDecimal(365)).divide(BigDecimal(zile), MC)
    }

    /** Randurile scazute; cele optionale cu suma zero nu apar pe bon. */
    private class Randuri {
        val lista = mutableListOf<RandBon>()
        fun scade(tip: TipRand, suma: BigDecimal, optional: Boolean = false) {
            if (!(optional && suma.signum() == 0)) lista.add(RandBon(tip, suma))
        }
    }

    fun calculeaza(x: IntrareBon): RezultatBon {
        val masinaVar = x.masinaVar ?: return RezultatBon.Necunoscut
        if (x.zile <= 0 || masinaVar.signum() < 0) return RezultatBon.Necunoscut
        val p = Perioada(x.zile)
        val r = Randuri()
        val plecare = if (x.incadrare == Incadrare.CIM) {
            cim(x, masinaVar, p, r)
        } else {
            // CIM nu foloseste incasarile, costurile fixe si flota: doar firma le verifica.
            if (!campuriFirmaValide(x)) return RezultatBon.Necunoscut
            firma(x, masinaVar, p, r)
        } ?: return RezultatBon.Necunoscut
        val randuri = listOf(RandBon(if (x.incadrare == Incadrare.CIM) TipRand.BRUT else TipRand.INCASAT, plecare)) + r.lista
        fun sumaDe(cond: (RandBon) -> Boolean) = r.lista.filter(cond).fold(ZERO) { a, y -> a.add(y.suma) }
        val masina = sumaDe { it.tip == TipRand.MASINA }
        val taxeBara = sumaDe { it.tip != TipRand.MASINA }
        val ramane = plecare.subtract(masina).subtract(taxeBara)
        return RezultatBon.Calculat(randuri, plecare, ramane, sumaDe { it.tip in TAXE }, BaraBon(ramane, masina, taxeBara))
    }

    private fun nenegativ(v: BigDecimal?) = v != null && v.signum() >= 0

    private fun campuriFirmaValide(x: IntrareBon): Boolean {
        val fixe = x.fixe
        val fl = x.flota
        return nenegativ(x.incasatUber) && nenegativ(x.incasatBolt) && nenegativ(x.alteLunar) &&
            (fixe == null || (nenegativ(fixe.alte) && nenegativ(fixe.rata))) &&
            (
                fl == null || (
                    nenegativ(fl.taxaSaptamanala) && RegimFiscal2026.intreProcente(fl.comisionProcent) &&
                        RegimFiscal2026.intreProcente(fl.comisionUberProcent) && RegimFiscal2026.intreProcente(fl.comisionBoltProcent)
                    )
                )
    }

    /** CIM: pleaca de la brutul perioadei; masina si darile salariului se scad. Null = brut necunoscut. */
    private fun cim(x: IntrareBon, masinaVar: BigDecimal, p: Perioada, r: Randuri): BigDecimal? {
        val brut = x.brut ?: return null
        val s = RegimFiscal2026.salariu(brut, x.perioada) ?: return null
        r.scade(TipRand.MASINA, masinaVar)
        r.scade(TipRand.CAS, p.luna(s.cas))
        r.scade(TipRand.CASS, p.luna(s.cass))
        r.scade(TipRand.IMPOZIT, p.luna(s.impozit))
        return p.luna(brut)
    }

    /** PFA si SRL: pleaca de la incasari; costurile, flota, apoi darile incadrarii. Null = intrare necunoscuta. */
    private fun firma(x: IntrareBon, masinaVar: BigDecimal, p: Perioada, r: Randuri): BigDecimal? {
        val plecare = x.incasatUber.add(x.incasatBolt)
        val fixe = x.fixe ?: CosturiFixe(ZERO, ZERO, TipRata.CREDIT)
        val fl = x.flota
        val rata = p.luna(fixe.rata)
        val credit = if (fixe.tipRata == TipRata.CREDIT) rata else ZERO
        val masina = masinaVar.add(p.luna(fixe.alte)).add(rata)
        val comision = if (fl == null) ZERO else RegimFiscal2026.pc(plecare, fl.comisionProcent)
        val taxaFlota = if (fl == null) ZERO else fl.taxaSaptamanala.multiply(BigDecimal(x.zile)).divide(BigDecimal(7), MC)
        val tva = if (fl == null || !fl.tva) {
            ZERO
        } else {
            // O-35: incasatul e deja dupa comision, deci comisionul real = incasat × p/(100−p); 100 % = necunoscut.
            val uber = comisionReal(x.incasatUber, fl.comisionUberProcent) ?: return null
            val bolt = comisionReal(x.incasatBolt, fl.comisionBoltProcent) ?: return null
            RegimFiscal2026.pc(uber.add(bolt), BigDecimal(21))
        }
        val alte = p.luna(x.alteLunar)
        r.scade(TipRand.MASINA, masina)
        r.scade(TipRand.COMISION, comision, optional = true)
        r.scade(TipRand.TAXA_FLOTA, taxaFlota, optional = true)
        r.scade(TipRand.TVA, tva, optional = true)
        r.scade(TipRand.ALTE, alte, optional = true)
        // Rata de credit scade din ce-ti ramane, dar nu e deductibila (D-485).
        val deductibil = masina.add(comision).add(taxaFlota).add(tva).add(alte).subtract(credit)
        return if (dari(x, p, r, plecare, deductibil)) plecare else null
    }

    private fun comisionReal(incasat: BigDecimal, procent: BigDecimal): BigDecimal? =
        (CascadaPlatforma.estimat(incasat, procent) as? EstimatPlatforma.Calculat)?.comision

    /** Randurile de dari ale PFA/SRL. False = norma sau brut necunoscut. */
    private fun dari(x: IntrareBon, p: Perioada, r: Randuri, plecare: BigDecimal, deductibil: BigDecimal): Boolean {
        when (x.incadrare) {
            Incadrare.PFA_NORMA, Incadrare.PFA_REAL -> {
                val t = if (x.incadrare == Incadrare.PFA_NORMA) {
                    RegimFiscal2026.norma(x.norma ?: return false, x.reducereProcent) ?: return false
                } else {
                    RegimFiscal2026.real(p.inapoi(plecare.subtract(deductibil)))
                }
                r.scade(TipRand.CAS, p.an(t.cas))
                r.scade(TipRand.CASS, p.an(t.cass))
                r.scade(TipRand.IMPOZIT, p.an(t.impozit))
            }
            Incadrare.SRL -> {
                val t = RegimFiscal2026.srl(p.inapoi(plecare), p.inapoi(deductibil), x.brut ?: return false, x.perioada) ?: return false
                r.scade(TipRand.MICRO, p.an(t.micro))
                r.scade(TipRand.CAS, p.luna(t.salariu.cas))
                r.scade(TipRand.CASS, p.luna(t.salariu.cass))
                r.scade(TipRand.IMPOZIT, p.luna(t.salariu.impozit))
                r.scade(TipRand.CAM, p.luna(t.salariu.cam))
                r.scade(TipRand.IMPOZIT_DIV, p.an(t.impozitDividende), optional = true)
                r.scade(TipRand.CASS_DIV, p.an(t.cassDividende), optional = true)
            }
            Incadrare.CIM -> return false // nu se ajunge aici: CIM trece prin cim(); stare, nu exceptie
        }
        return true
    }
}
