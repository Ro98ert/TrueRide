package app.trueride.core.calc

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

// Valorile asteptate vin din oracol: oracolul privat `calc.js` (`taxe`), rulat in node dupa D-486.
// Se compara textul fara zerouri de coada, nu BigDecimal cu assertEquals: 937.5 si 937.50 au scale diferite.
class RegimFiscal2026Test {

    private fun bd(x: String) = BigDecimal(x)
    private fun eq(asteptat: String, real: BigDecimal) = assertEquals(asteptat, real.stripTrailingZeros().toPlainString())

    private fun sal(brut: String, per: PerioadaSalariu) = assertNotNull(RegimFiscal2026.salariu(bd(brut), per))

    // ——— salariul (CIM, administratorul SRL) ———

    @Test
    fun `salariul minim ian-iun scade suma netaxata din CAS, CASS, impozit si CAM`() {
        val s = sal("4050", RegimFiscal2026.H1)
        eq("937.5", s.cas)
        eq("375", s.cass)
        eq("162.75", s.impozit)
        eq("84.375", s.cam) // D-486: 2,25 % × (4050 − 300)
        eq("2574.75", s.net)
    }

    @Test
    fun `salariul minim din iulie scade 200 si din baza CAM`() {
        val s = sal("4325", RegimFiscal2026.H2)
        eq("2699.625", s.net)
        eq("92.8125", s.cam)
    }

    @Test
    fun `brutul peste minim sub plafon nu primeste suma netaxata`() {
        val s = sal("4200", RegimFiscal2026.H1)
        eq("1050", s.cas)
        eq("420", s.cass)
        eq("94.5", s.cam)
        eq("2531.925", s.net)
    }

    @Test
    fun `brutul sub minim are deducerea intreaga de 20 la suta si nicio suma netaxata`() {
        val s = sal("3000", RegimFiscal2026.H1)
        eq("750", s.cas)
        eq("114", s.impozit) // 10 % × (3000 − 750 − 300 − 810)
        eq("67.5", s.cam)
    }

    @Test
    fun `primul leu peste minim coboara deducerea o treapta, la 19,5 la suta`() {
        eq("184.34", sal("4051", RegimFiscal2026.H1).impozit)
    }

    @Test
    fun `minim plus 50 ramane pe prima treapta, minim plus 51 trece pe a doua`() {
        eq("187.525", sal("4100", RegimFiscal2026.H1).impozit)
        eq("189.615", sal("4101", RegimFiscal2026.H1).impozit)
    }

    @Test
    fun `brutul peste plafonul legii dar sub minim plus 2000 tot are deducere`() {
        eq("219.175", sal("4400", RegimFiscal2026.H1).impozit)
    }

    @Test
    fun `la minim plus 1450 deducerea e inca 5,5 la suta, nu zero`() {
        eq("335.225", sal("5500", RegimFiscal2026.H1).impozit) // treapta 29: 10 % × (5500 − 1375 − 550 − 222,75)
    }

    @Test
    fun `deducerea ajunge la zero la minim plus 2000 si ramane zero peste`() {
        eq("393.185", sal("6049", RegimFiscal2026.H1).impozit) // treapta 40: 0 %
        eq("393.25", sal("6050", RegimFiscal2026.H1).impozit)
        eq("393.315", sal("6051", RegimFiscal2026.H1).impozit)
    }

    @Test
    fun `peste minim plus 2000 impozitul e 10 la suta din brut minus CAS si CASS`() {
        val s = sal("7000", RegimFiscal2026.H2)
        eq("1750", s.cas)
        eq("455", s.impozit)
        eq("4095", s.net)
    }

    @Test
    fun `brutul zero sau negativ e necunoscut, nu salariu de zero`() {
        assertNull(RegimFiscal2026.salariu(BigDecimal.ZERO, RegimFiscal2026.H1))
        assertNull(RegimFiscal2026.salariu(bd("-1"), RegimFiscal2026.H1))
    }

    // ——— PFA pe norma ———

    @Test
    fun `norma Bucuresti 54500 da 5450 impozit, 12150 CAS, 5450 CASS`() {
        val t = assertNotNull(RegimFiscal2026.norma(bd("54500"), BigDecimal.ZERO))
        eq("5450", t.impozit)
        eq("12150", t.cas)
        eq("5450", t.cass)
    }

    @Test
    fun `norma redusa sub 12 salarii nu are CAS si are CASS la baza minima de 6 salarii`() {
        val t = assertNotNull(RegimFiscal2026.norma(bd("48600"), bd("60")))
        eq("1944", t.impozit)
        eq("0", t.cas)
        eq("2430", t.cass)
    }

    @Test
    fun `norma peste 24 de salarii are CAS pe baza de 24`() {
        eq("24300", assertNotNull(RegimFiscal2026.norma(bd("100000"), BigDecimal.ZERO)).cas)
    }

    @Test
    fun `CASS pe norma se opreste la plafonul de 72 de salarii`() {
        eq("29160", assertNotNull(RegimFiscal2026.norma(bd("300000"), BigDecimal.ZERO)).cass)
    }

    @Test
    fun `norma zero sau reducere in afara 0-100 e necunoscuta`() {
        assertNull(RegimFiscal2026.norma(BigDecimal.ZERO, BigDecimal.ZERO))
        assertNull(RegimFiscal2026.norma(bd("54500"), bd("-1")))
        assertNull(RegimFiscal2026.norma(bd("54500"), bd("100.01")))
    }

    // ——— PFA in sistem real ———

    @Test
    fun `PFA real 60000 scade CAS si CASS din baza impozitului`() {
        val t = RegimFiscal2026.real(bd("60000"))
        eq("12150", t.cas)
        eq("6000", t.cass)
        eq("4185", t.impozit)
    }

    @Test
    fun `PFA real sub 6 salarii are CASS minim, dar impozitul scade doar CASS-ul pe venitul real`() {
        val t = RegimFiscal2026.real(bd("10000"))
        eq("0", t.cas)
        eq("2430", t.cass)
        eq("900", t.impozit) // 10 % × (10000 − 1000)
    }

    @Test
    fun `PFA real peste 72 de salarii plafoneaza CASS si in baza impozitului`() {
        val t = RegimFiscal2026.real(bd("300000"))
        eq("24300", t.cas)
        eq("29160", t.cass)
        eq("24654", t.impozit)
    }

    @Test
    fun `pierderea sau venitul zero la PFA real nu datoreaza nimic`() {
        for (net in listOf("-100", "0")) {
            val t = RegimFiscal2026.real(bd(net))
            eq("0", t.cas.add(t.cass).add(t.impozit))
        }
    }

    // ——— SRL micro (D-482) ———

    @Test
    fun `SRL exemplul D-482 cu CAM-ul din D-486`() {
        val r = assertNotNull(RegimFiscal2026.srl(bd("120000"), bd("43200"), bd("4050"), RegimFiscal2026.H1))
        eq("1200", r.micro)
        eq("25987.5", r.profit)
        eq("4158", r.impozitDividende)
        eq("21829.5", r.dividendNet)
        eq("0", r.cassDividende) // sub 6 salarii
        eq("52726.5", r.ramane)
        eq("84.375", r.salariu.cam)
    }

    @Test
    fun `SRL cu dividend net peste 6 si peste 24 de salarii plateste CASS pe treapta`() {
        eq("4860", assertNotNull(RegimFiscal2026.srl(bd("200000"), bd("43200"), bd("4050"), RegimFiscal2026.H1)).cassDividende)
        val mare = assertNotNull(RegimFiscal2026.srl(bd("400000"), bd("43200"), bd("4050"), RegimFiscal2026.H1))
        eq("9720", mare.cassDividende)
        eq("275854.5", mare.ramane)
    }

    @Test
    fun `SRL cu dividend net intre 6 si 12 salarii plateste CASS pe baza de 6`() {
        val r = assertNotNull(RegimFiscal2026.srl(bd("130000"), bd("43200"), bd("4050"), RegimFiscal2026.H1))
        eq("30145.5", r.dividendNet)
        eq("2430", r.cassDividende)
        eq("58612.5", r.ramane)
    }

    @Test
    fun `SRL in pierdere nu are dividend si pierderea scade din ce ramane`() {
        val r = assertNotNull(RegimFiscal2026.srl(bd("50000"), bd("43200"), bd("4050"), RegimFiscal2026.H1))
        eq("-43312.5", r.profit)
        eq("0", r.impozitDividende)
        eq("0", r.dividendNet)
        eq("-12415.5", r.ramane)
    }

    @Test
    fun `SRL cu venit sau cheltuieli negative sau fara salariu e necunoscut`() {
        assertNull(RegimFiscal2026.srl(bd("-1"), bd("0"), bd("4050"), RegimFiscal2026.H1))
        assertNull(RegimFiscal2026.srl(bd("1000"), bd("-1"), bd("4050"), RegimFiscal2026.H1))
        assertNull(RegimFiscal2026.srl(bd("1000"), bd("0"), BigDecimal.ZERO, RegimFiscal2026.H1))
    }

    // ——— limitele exacte: un `>=` schimbat in `>` muta doar aceste cazuri ———

    @Test
    fun `norma exact 12 salarii are CAS pe baza de 12, exact 24 pe baza de 24`() {
        eq("12150", assertNotNull(RegimFiscal2026.norma(bd("48600"), BigDecimal.ZERO)).cas)
        eq("24300", assertNotNull(RegimFiscal2026.norma(bd("97200"), BigDecimal.ZERO)).cas)
    }

    @Test
    fun `PFA real exact 12 si exact 24 de salarii are CAS pe treapta respectiva`() {
        val t12 = RegimFiscal2026.real(bd("48600"))
        eq("12150", t12.cas)
        eq("3159", t12.impozit)
        val t24 = RegimFiscal2026.real(bd("97200"))
        eq("24300", t24.cas)
        eq("6318", t24.impozit)
    }

    @Test
    fun `reducere de 100 la suta lasa doar CASS-ul minim pe 6 salarii`() {
        val t = assertNotNull(RegimFiscal2026.norma(bd("54500"), bd("100")))
        eq("0", t.impozit)
        eq("0", t.cas)
        eq("2430", t.cass)
    }

    @Test
    fun `salariul foarte mic nu are impozit negativ`() {
        val s = sal("100", RegimFiscal2026.H1)
        eq("0", s.impozit) // 100 − 25 − 10 − deducerea de 810 < 0
        eq("65", s.net)
    }

    @Test
    fun `SRL din iulie cu brut peste minim nu primeste suma netaxata`() {
        val r = assertNotNull(RegimFiscal2026.srl(bd("150000"), bd("20000"), bd("5000"), RegimFiscal2026.H2))
        eq("1250", r.salariu.cas)
        eq("268.775", r.salariu.impozit)
        eq("112.5", r.salariu.cam)
        eq("56406", r.dividendNet)
        eq("4860", r.cassDividende)
        eq("87320.7", r.ramane)
    }
}
