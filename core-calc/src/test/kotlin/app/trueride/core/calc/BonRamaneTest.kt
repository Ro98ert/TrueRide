package app.trueride.core.calc

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

// Valorile asteptate vin din oracol: `taxe.bon` din oracolul privat `calc.js`, rulat in node dupa D-486.
// Cifrele cu 16 cifre semnificative fixeaza si punctele de rotunjire (zile/365, ÷zile, ÷7): o rotunjire mutata
// schimba ultima cifra.
class BonRamaneTest {

    private fun bd(x: String) = BigDecimal(x)
    // Ca `s` din calc.test.js: oracolul pastreaza sumele exacte si le tipareste la 16 cifre semnificative.
    private fun txt(x: BigDecimal) = x.round(OfferCalculator.WORKING_PRECISION).stripTrailingZeros().toPlainString()
    private fun eq(asteptat: String, real: BigDecimal) = assertEquals(asteptat, txt(real))

    private fun calculat(x: IntrareBon): RezultatBon.Calculat {
        val r = assertIs<RezultatBon.Calculat>(BonRamane.calculeaza(x))
        // Bonul se inchide: plecare − randurile scazute = iti raman; cele 3 bucati ale barei = plecare.
        val scazut = r.randuri.drop(1).fold(BigDecimal.ZERO) { a, y -> a.add(y.suma) }
        assertEquals(0, r.plecare.subtract(scazut).compareTo(r.ramane))
        assertEquals(0, r.bara.ramane.add(r.bara.masina).add(r.bara.taxe).compareTo(r.plecare))
        assertEquals(r.plecare, r.randuri.first().suma)
        return r
    }

    private fun randuri(r: RezultatBon.Calculat) = r.randuri.joinToString(" ") { "${it.tip}=${txt(it.suma)}" }

    private val flota10 = Flota(bd("10"), BigDecimal.ZERO, tva = true, comisionUberProcent = bd("25"), comisionBoltProcent = bd("20"))

    private fun real7(tipRata: TipRata) = IntrareBon(
        Incadrare.PFA_REAL, zile = 7, incasatUber = bd("1000"), incasatBolt = bd("1400"), masinaVar = bd("765"),
        fixe = CosturiFixe(alte = bd("300"), rata = bd("1200"), tipRata = tipRata), alteLunar = bd("310"), flota = flota10,
        perioada = RegimFiscal2026.H1, reducereProcent = BigDecimal.ZERO,
    )

    @Test
    fun `PFA real pe 7 zile cu flota si credit da randurile oracolului in ordine`() {
        val r = calculat(real7(TipRata.CREDIT))
        assertEquals(
            "INCASAT=2400 MASINA=1110.205479452055 COMISION=240 TVA=143.5 ALTE=71.34246575342465 " +
                "CAS=233.013698630137 CASS=111.1116438356164 IMPOZIT=76.6991095890411",
            randuri(r),
        )
        eq("414.1276027397261", r.ramane)
        eq("564.3244520547945", r.taxe)
        eq("1110.205479452055", r.bara.masina)
        eq("875.6669178082192", r.bara.taxe)
    }

    @Test
    fun `rata de leasing scade baza impozabila, creditul nu`() {
        val leasing = calculat(real7(TipRata.LEASING))
        eq("302.1408904109589", leasing.taxe)
        eq("676.3111643835617", leasing.ramane)
        eq("0", leasing.randuri.single { it.tip == TipRand.CAS }.suma)
    }

    @Test
    fun `CIM pe un an porneste de la brut si ignora incasarile`() {
        val r = calculat(
            IntrareBon(
                Incadrare.CIM, zile = 365, incasatUber = bd("999"), incasatBolt = BigDecimal.ZERO, masinaVar = BigDecimal.ZERO,
                alteLunar = BigDecimal.ZERO, brut = bd("4325"), perioada = RegimFiscal2026.H2, reducereProcent = BigDecimal.ZERO,
            ),
        )
        assertEquals("BRUT=51900 MASINA=0 CAS=12375 CASS=4950 IMPOZIT=2179.5", randuri(r))
        eq("32395.5", r.ramane) // 12 × 2.699,625
    }

    @Test
    fun `CIM pe 30 de zile ia 12 luni ori 30 supra 365 din salariu`() {
        val r = calculat(
            IntrareBon(
                Incadrare.CIM, zile = 30, incasatUber = BigDecimal.ZERO, incasatBolt = BigDecimal.ZERO, masinaVar = bd("400"),
                alteLunar = BigDecimal.ZERO, brut = bd("4050"), perioada = RegimFiscal2026.H1, reducereProcent = BigDecimal.ZERO,
            ),
        )
        eq("3994.520547945206", r.plecare)
        eq("160.5205479452055", r.randuri.single { it.tip == TipRand.IMPOZIT }.suma)
        eq("2139.479452054795", r.ramane)
    }

    @Test
    fun `PFA pe norma pe 30 de zile omite randurile optionale cu zero`() {
        val r = calculat(
            IntrareBon(
                Incadrare.PFA_NORMA, zile = 30, incasatUber = bd("3000"), incasatBolt = bd("2000"), masinaVar = bd("900"),
                alteLunar = BigDecimal.ZERO, perioada = RegimFiscal2026.H1, norma = bd("54500"), reducereProcent = BigDecimal.ZERO,
            ),
        )
        assertEquals(
            "INCASAT=5000 MASINA=900 CAS=998.6301369863014 CASS=447.9452054794521 IMPOZIT=447.9452054794521",
            randuri(r),
        )
        eq("2205.479452054794", r.ramane)
    }

    @Test
    fun `randurile obligatorii raman pe bon si cand sunt zero`() {
        val r = calculat(
            IntrareBon(
                Incadrare.PFA_NORMA, zile = 30, incasatUber = bd("3000"), incasatBolt = bd("2000"), masinaVar = BigDecimal.ZERO,
                alteLunar = BigDecimal.ZERO, perioada = RegimFiscal2026.H1, norma = bd("20000"), reducereProcent = BigDecimal.ZERO,
            ),
        )
        assertEquals("INCASAT=5000 MASINA=0 CAS=0 CASS=199.7260273972603 IMPOZIT=164.3835616438356", randuri(r))
    }

    @Test
    fun `SRL cu taxa fixa de flota si fara TVA are toate randurile si taxele difera de bara`() {
        val r = calculat(
            IntrareBon(
                Incadrare.SRL, zile = 30, incasatUber = bd("6000"), incasatBolt = bd("5000"), masinaVar = bd("1500"),
                fixe = CosturiFixe(alte = bd("200"), rata = BigDecimal.ZERO, tipRata = TipRata.CREDIT), alteLunar = bd("100"),
                flota = Flota(bd("12"), bd("50"), tva = false, comisionUberProcent = bd("25"), comisionBoltProcent = bd("20")),
                brut = bd("4050"), perioada = RegimFiscal2026.H1, reducereProcent = BigDecimal.ZERO,
            ),
        )
        assertEquals(
            "INCASAT=11000 MASINA=1697.260273972603 COMISION=1320 TAXA_FLOTA=214.2857142857143 ALTE=98.63013698630137 " +
                "MICRO=110 CAS=924.6575342465754 CASS=369.8630136986301 IMPOZIT=160.5205479452055 CAM=83.21917808219178 " +
                "IMPOZIT_DIV=557.133463796477 CASS_DIV=199.7260273972603",
            randuri(r),
        )
        eq("5264.704109589042", r.ramane)
        eq("2405.11976516634", r.taxe) // doar randurile de taxa
        eq("4038.035616438356", r.bara.taxe) // tot ce nu e masina: si comisionul, taxa flotei, alte
    }

    @Test
    fun `SRL in pierdere nu are randuri de dividend`() {
        val r = calculat(
            IntrareBon(
                Incadrare.SRL, zile = 30, incasatUber = bd("2000"), incasatBolt = bd("1000"), masinaVar = bd("800"),
                alteLunar = BigDecimal.ZERO, brut = bd("4050"), perioada = RegimFiscal2026.H1, reducereProcent = BigDecimal.ZERO,
            ),
        )
        assertEquals(
            "INCASAT=3000 MASINA=800 MICRO=30 CAS=924.6575342465754 CASS=369.8630136986301 IMPOZIT=160.5205479452055 " +
                "CAM=83.21917808219178",
            randuri(r),
        )
        eq("631.7397260273972", r.ramane)
    }

    @Test
    fun `iti raman poate fi negativ cand masina costa mai mult decat ai incasat`() {
        val r = calculat(
            IntrareBon(
                Incadrare.PFA_REAL, zile = 7, incasatUber = bd("300"), incasatBolt = BigDecimal.ZERO, masinaVar = bd("500"),
                alteLunar = BigDecimal.ZERO, perioada = RegimFiscal2026.H1, reducereProcent = BigDecimal.ZERO,
            ),
        )
        eq("-200", r.ramane)
        eq("0", r.taxe)
    }

    // ——— Necunoscut: intrare lipsa sau imposibila (invariantul 6), nu exceptie si nu zero ———

    private val bun = IntrareBon(
        Incadrare.PFA_REAL, zile = 7, incasatUber = bd("1000"), incasatBolt = bd("1400"), masinaVar = bd("765"),
        alteLunar = BigDecimal.ZERO, perioada = RegimFiscal2026.H1, reducereProcent = BigDecimal.ZERO,
    )

    private fun necunoscut(x: IntrareBon) = assertEquals(RezultatBon.Necunoscut, BonRamane.calculeaza(x))

    @Test
    fun `intrarea de control e calculata, ca necunoscutele de mai jos sa depinda doar de campul schimbat`() {
        assertTrue(BonRamane.calculeaza(bun) is RezultatBon.Calculat)
    }

    @Test
    fun `zero zile sau zile negative e necunoscut`() {
        necunoscut(bun.copy(zile = 0))
        necunoscut(bun.copy(zile = -1))
    }

    @Test
    fun `costul masinii necunoscut sau negativ e necunoscut`() {
        necunoscut(bun.copy(masinaVar = null))
        necunoscut(bun.copy(masinaVar = bd("-1")))
    }

    @Test
    fun `incasari negative sau alte cheltuieli negative sunt necunoscute`() {
        necunoscut(bun.copy(incasatUber = bd("-1")))
        necunoscut(bun.copy(incasatBolt = bd("-1")))
        necunoscut(bun.copy(alteLunar = bd("-1")))
        necunoscut(bun.copy(fixe = CosturiFixe(bd("-1"), BigDecimal.ZERO, TipRata.CREDIT)))
        necunoscut(bun.copy(fixe = CosturiFixe(BigDecimal.ZERO, bd("-1"), TipRata.CREDIT)))
    }

    @Test
    fun `flota cu procent in afara 0-100 sau taxa negativa e necunoscuta`() {
        necunoscut(bun.copy(flota = flota10.copy(comisionProcent = bd("101"))))
        necunoscut(bun.copy(flota = flota10.copy(comisionUberProcent = bd("-1"))))
        necunoscut(bun.copy(flota = flota10.copy(comisionBoltProcent = bd("100.5"))))
        necunoscut(bun.copy(flota = flota10.copy(taxaSaptamanala = bd("-1"))))
    }

    @Test
    fun `TVA pe comision porneste de la comisionul real, incasat ori p pe 100 minus p`() {
        // O-35: incasatul e deja dupa comision. 21 % × (1000 × 25/75 + 1400 × 20/80) = 21 % × 683,33 = 143,5.
        val r = calculat(real7(TipRata.CREDIT))
        eq("143.5", r.randuri.single { it.tip == TipRand.TVA }.suma)
    }

    @Test
    fun `comision Uber sau Bolt 100 la suta cu TVA e necunoscut, nu impartire la zero`() {
        necunoscut(bun.copy(flota = flota10.copy(comisionUberProcent = bd("100"))))
        necunoscut(bun.copy(flota = flota10.copy(comisionBoltProcent = bd("100"))))
    }

    @Test
    fun `norma lipsa sau imposibila la PFA pe norma e necunoscuta`() {
        val norma = bun.copy(incadrare = Incadrare.PFA_NORMA, norma = bd("54500"))
        assertTrue(BonRamane.calculeaza(norma) is RezultatBon.Calculat)
        necunoscut(norma.copy(norma = null))
        necunoscut(norma.copy(norma = BigDecimal.ZERO))
        necunoscut(norma.copy(reducereProcent = bd("101")))
    }

    @Test
    fun `brutul lipsa sau zero la CIM si la SRL e necunoscut`() {
        for (inc in listOf(Incadrare.CIM, Incadrare.SRL)) {
            val cuBrut = bun.copy(incadrare = inc, brut = bd("4050"))
            assertTrue(BonRamane.calculeaza(cuBrut) is RezultatBon.Calculat)
            necunoscut(cuBrut.copy(brut = null))
            necunoscut(cuBrut.copy(brut = BigDecimal.ZERO))
        }
    }

    // ——— fiecare incadrare isi verifica doar campurile pe care le foloseste ———

    @Test
    fun `CIM nu devine necunoscut din cauza campurilor de firma pe care nu le foloseste`() {
        val cim = bun.copy(incadrare = Incadrare.CIM, brut = bd("4050"))
        val curat = calculat(cim)
        val murdar = cim.copy(
            incasatUber = bd("-1"), incasatBolt = bd("-1"), alteLunar = bd("-1"),
            fixe = CosturiFixe(bd("-1"), bd("-1"), TipRata.CREDIT), flota = flota10.copy(comisionProcent = bd("101")),
        )
        assertEquals(randuri(curat), randuri(calculat(murdar)))
    }

    @Test
    fun `CIM cu costul masinii lipsa sau negativ ramane necunoscut`() {
        val cim = bun.copy(incadrare = Incadrare.CIM, brut = bd("4050"))
        necunoscut(cim.copy(masinaVar = null))
        necunoscut(cim.copy(masinaVar = bd("-1")))
    }

    @Test
    fun `PFA pe norma si SRL verifica in continuare incasarile si flota`() {
        val norma = bun.copy(incadrare = Incadrare.PFA_NORMA, norma = bd("54500"))
        val srl = bun.copy(incadrare = Incadrare.SRL, brut = bd("4050"))
        for (x in listOf(norma, srl)) {
            assertTrue(BonRamane.calculeaza(x) is RezultatBon.Calculat)
            necunoscut(x.copy(incasatUber = bd("-1")))
            necunoscut(x.copy(alteLunar = bd("-1")))
            necunoscut(x.copy(flota = flota10.copy(comisionProcent = bd("101"))))
        }
    }

    // ——— limite si perioade ———

    @Test
    fun `flota cu procente exact 0 si exact 100 e valida`() {
        val zero = calculat(bun.copy(flota = Flota(BigDecimal.ZERO, BigDecimal.ZERO, tva = false, bd("25"), bd("20"))))
        // Comision, taxa si TVA zero sunt optionale: nu apar pe bon.
        assertEquals("INCASAT=2400 MASINA=765 CAS=233.013698630137 CASS=163.5 IMPOZIT=123.8486301369863", randuri(zero))
        eq("1114.637671232877", zero.ramane)
        // Fara TVA, 100 % e valid peste tot; cu TVA, Uber/Bolt 100 % e necunoscut (O-35, testul de mai jos).
        val suta = calculat(bun.copy(flota = Flota(bd("100"), BigDecimal.ZERO, tva = false, bd("100"), bd("100"))))
        assertEquals("INCASAT=2400 MASINA=765 COMISION=2400 CAS=0 CASS=0 IMPOZIT=0", randuri(suta))
        eq("-765", suta.ramane)
    }

    @Test
    fun `PFA real pe o singura zi aduce darile anuale la o zi`() {
        val r = calculat(bun.copy(zile = 1))
        assertEquals("INCASAT=2400 MASINA=765 CAS=66.57534246575342 CASS=79.8904109589041 IMPOZIT=148.8534246575342", randuri(r))
        eq("1339.680821917808", r.ramane)
    }

    @Test
    fun `PFA real pe un an intreg ia incasarile asa cum sunt`() {
        val r = calculat(bun.copy(zile = 365, incasatUber = bd("40000"), incasatBolt = bd("30000"), masinaVar = bd("15000")))
        assertEquals("INCASAT=70000 MASINA=15000 CAS=12150 CASS=5500 IMPOZIT=3735", randuri(r))
        eq("33615", r.ramane)
    }

    @Test
    fun `totul zero e un bon calculat cu zero, nu necunoscut`() {
        val r = calculat(bun.copy(incasatUber = BigDecimal.ZERO, incasatBolt = BigDecimal.ZERO, masinaVar = BigDecimal.ZERO))
        assertEquals("INCASAT=0 MASINA=0 CAS=0 CASS=0 IMPOZIT=0", randuri(r))
        eq("0", r.ramane)
    }
}
