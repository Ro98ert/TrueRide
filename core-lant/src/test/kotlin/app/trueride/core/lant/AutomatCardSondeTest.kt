package app.trueride.core.lant

import app.trueride.core.lant.Eveniment.AsteptareExpirata
import app.trueride.core.lant.Eveniment.EcranSchimbat
import app.trueride.core.lant.Eveniment.NoduriCitite
import app.trueride.core.lant.Eveniment.OcrCitit
import app.trueride.core.lant.PlatformaSofer.BOLT
import app.trueride.core.lant.PlatformaSofer.UBER
import app.trueride.core.model.Thresholds
import app.trueride.core.parse.BOLT_RO_V1
import app.trueride.core.parse.Cutie
import app.trueride.core.parse.LinieOcr
import app.trueride.core.parse.OfferParser
import app.trueride.core.parse.UBER_RO_V1
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * F-067 (D-542), lotul 7: diagnosticul [Pas.sonde] pentru RC-05, RC-13 si RC-17. Automatul doar descrie ce a facut
 * (perechi semnal/valoare din vocabularul `SondeAlternare`); starea si comenzile raman cele de dinainte, iar suitele
 * AutomatCard* existente pazesc asta. Cifre sintetice (invariantul 2); nicio valoare nu poarta `n`.
 *
 * - RC-05 `partial`: nodurile dau pret, dar lipseste un camp, si cardul se inchide fara OCR (1); oferta completa (0).
 *   `segment_fara_pret`: OCR-ul da segment fara pret (1) sau pret (0). `recitit_inainte_expirare`: o schimbare de
 *   ecran vine cat eroarea D-303 e pendinta (1); limita expira cu eroarea pendinta (0).
 * - RC-13 `pastrare`: peste un card cu cifre, D-134 il tine la schimbarea de ecran, D-303 la acelasi segment fara
 *   pret, altfel `nu`. `alternare_amonte`: schimbarea de ecran peste cifre vine de pe alta platforma (1) sau nu (0).
 * - RC-17 `termen`: cercul pus acum porneste limita lui (`nou`) sau ramane pe limita cercului de dinainte
 *   (`mostenit`). `expirare`: limita ascunde cercul, da NECITIBILA sau e ignorata (n vechi). `pendinta_reset`:
 *   eroarea pendinta e stearsa de o schimbare de ecran de pe alta platforma (1) sau de pe aceeasi (0).
 */
class AutomatCardSondeTest {

    private val uber = OfferParser(UBER_RO_V1)
    private val automat = AutomatCard(
        mapOf(UBER to uber, BOLT to OfferParser(BOLT_RO_V1), PlatformaSofer.NECUNOSCUTA to uber),
    )
    private val start = StareLant(setari = Setari(cost = null, praguri = Thresholds()))

    /** Doar semnalele lotului 7; sondele citirii (grupa C) au testele lor in `AutomatCardSondeCitireTest`. */
    private val Pas.perechi get() = sonde.filter { it.semnal in VOCABULAR_LOT7 }.map { it.semnal to it.valoare }

    private fun dupa(pas: Pas, vararg evenimente: Eveniment): Pas =
        evenimente.fold(pas) { p, e -> automat.trateaza(p.stare, e) }

    private val cuCifre = dupa(Pas(start), EcranSchimbat(1, UBER), NoduriCitite(1, Ecrane.ofertaCompleta))

    private val altSegmentFaraPret: List<LinieOcr> = Ecrane.faraOferta + listOf(
        LinieOcr("6 min. (2.5 km)", Cutie(100, 1700, 700, 1745)),
        LinieOcr("12 min. (7.5 km)", Cutie(100, 1800, 700, 1845)),
    )

    /** Oferta noua n=1 fara pret pe un ecran gol: eroarea pendinta, limita pe n=1. */
    private val pendinta = dupa(
        Pas(start), EcranSchimbat(1, UBER), NoduriCitite(1, emptyList()), OcrCitit(1, Ecrane.ofertaFaraPret),
    )

    // RC-05

    @Test
    fun `nodurile cu oferta completa raporteaza partial 0`() {
        val pas = dupa(Pas(start), EcranSchimbat(1, UBER), NoduriCitite(1, Ecrane.ofertaCompleta))

        assertEquals(listOf("partial" to "0"), pas.perechi)
    }

    @Test
    fun `nodurile cu pret dar fara timpul cursei inchid fara OCR si raporteaza partial 1`() {
        val pas = dupa(Pas(start), EcranSchimbat(1, UBER), NoduriCitite(1, Ecrane.ofertaFaraTimpCursa))

        assertEquals(Etapa.GATA, pas.stare.etapa)
        assertTrue(pas.comenzi.none { it is Comanda.FaOcr })
        assertEquals(listOf("partial" to "1"), pas.perechi)
    }

    @Test
    fun `nodurile fara pret cer OCR si nu raporteaza partial`() {
        val pas = dupa(Pas(start), EcranSchimbat(1, UBER), NoduriCitite(1, emptyList()))

        assertEquals(listOf<Comanda>(Comanda.FaOcr(1)), pas.comenzi)
        assertEquals(emptyList(), pas.perechi)
    }

    @Test
    fun `OCR-ul cu segment fara pret pe oferta noua raporteaza segment_fara_pret 1`() {
        assertEquals(listOf("segment_fara_pret" to "1"), pendinta.perechi)
    }

    @Test
    fun `OCR-ul cu pret raporteaza segment_fara_pret 0`() {
        val pas = dupa(
            Pas(start), EcranSchimbat(1, UBER), NoduriCitite(1, emptyList()), OcrCitit(1, Ecrane.ofertaCompleta),
        )

        assertEquals(listOf("segment_fara_pret" to "0"), pas.perechi)
    }

    @Test
    fun `schimbarea de ecran cat eroarea e pendinta raporteaza recitirea inainte de expirare`() {
        val pas = dupa(pendinta, EcranSchimbat(2, UBER))

        assertTrue("recitit_inainte_expirare" to "1" in pas.perechi, pas.perechi.toString())
    }

    @Test
    fun `limita expirata cu eroarea pendinta raporteaza NECITIBILA si recitit_inainte_expirare 0`() {
        val pas = dupa(pendinta, AsteptareExpirata(1))

        assertEquals(listOf("expirare" to "NECITIBILA", "recitit_inainte_expirare" to "0"), pas.perechi)
    }

    // RC-13

    @Test
    fun `pulsul pe aceeasi platforma peste cifre raporteaza pastrare D134 fara alternare`() {
        val pas = dupa(cuCifre, EcranSchimbat(2, UBER))

        assertEquals(listOf("pastrare" to "D134", "alternare_amonte" to "0"), pas.perechi)
    }

    @Test
    fun `schimbarea pe alta platforma peste cifre raporteaza pastrare nu cu alternare si termen nou`() {
        val pas = dupa(cuCifre, EcranSchimbat(2, BOLT))

        assertEquals(
            listOf("pastrare" to "nu", "alternare_amonte" to "1", "termen" to "nou"),
            pas.perechi,
        )
    }

    @Test
    fun `acelasi segment fara pret peste cifre raporteaza pastrare D303`() {
        val pas = dupa(cuCifre, EcranSchimbat(2, UBER), NoduriCitite(2, emptyList()), OcrCitit(2, Ecrane.ofertaFaraPret))

        assertEquals(listOf("segment_fara_pret" to "1", "pastrare" to "D303"), pas.perechi)
    }

    @Test
    fun `alt segment fara pret peste cifre raporteaza pastrare nu`() {
        val pas = dupa(cuCifre, EcranSchimbat(2, UBER), NoduriCitite(2, emptyList()), OcrCitit(2, altSegmentFaraPret))

        assertEquals(listOf("segment_fara_pret" to "1", "pastrare" to "nu"), pas.perechi)
    }

    // RC-17

    @Test
    fun `a doua schimbare cat cercul e pe ecran mosteneste termenul`() {
        val cerc = dupa(cuCifre, EcranSchimbat(2, BOLT))

        val pas = dupa(cerc, EcranSchimbat(3, UBER))

        assertEquals(3, pas.stare.ultimulN)
        assertEquals(2, pas.stare.nCerc)
        assertEquals(listOf("termen" to "mostenit"), pas.perechi)
    }

    @Test
    fun `limita cercului fara eroare pendinta raporteaza expirare ascunde`() {
        val pas = dupa(cuCifre, EcranSchimbat(2, BOLT), AsteptareExpirata(2))

        assertEquals(listOf("expirare" to "ascunde"), pas.perechi)
    }

    @Test
    fun `limita unui cerc vechi raporteaza expirare ignorat`() {
        val pas = dupa(cuCifre, EcranSchimbat(2, BOLT), AsteptareExpirata(1))

        assertEquals(listOf("expirare" to "ignorat"), pas.perechi)
    }

    @Test
    fun `eroarea pendinta stearsa de alta platforma raporteaza pendinta_reset 1`() {
        val pas = dupa(pendinta, EcranSchimbat(2, BOLT))

        assertEquals(listOf("recitit_inainte_expirare" to "1", "pendinta_reset" to "1"), pas.perechi)
    }

    @Test
    fun `eroarea pendinta stearsa de aceeasi platforma raporteaza pendinta_reset 0`() {
        val pas = dupa(pendinta, EcranSchimbat(2, UBER))

        assertEquals(listOf("recitit_inainte_expirare" to "1", "pendinta_reset" to "0"), pas.perechi)
    }

    // Fara zgomot si vocabular inchis

    @Test
    fun `schimbarea de ecran veche si setarile nu raporteaza nimic`() {
        assertEquals(emptyList(), dupa(cuCifre, EcranSchimbat(1, BOLT)).perechi)
        assertEquals(emptyList(), dupa(cuCifre, Eveniment.SetariSchimbate(start.setari)).perechi)
    }

    @Test
    fun `toate perechile raman in vocabularul inchis, fara n`() {
        val scenarii = listOf(
            listOf(EcranSchimbat(1, UBER), NoduriCitite(1, Ecrane.ofertaCompleta), EcranSchimbat(2, BOLT),
                EcranSchimbat(3, UBER), NoduriCitite(3, emptyList()), OcrCitit(3, Ecrane.ofertaFaraPret),
                AsteptareExpirata(2), EcranSchimbat(4, BOLT), AsteptareExpirata(4)),
            listOf(EcranSchimbat(7, UBER), NoduriCitite(7, emptyList()), OcrCitit(7, altSegmentFaraPret),
                AsteptareExpirata(7), EcranSchimbat(9, UBER), NoduriCitite(9, Ecrane.ofertaFaraTimpCursa)),
        )
        val perechi = scenarii.flatMap { evenimente ->
            evenimente.runningFold(Pas(start)) { p, e -> automat.trateaza(p.stare, e) }.flatMap { it.perechi }
        }

        assertTrue(perechi.size >= 10, perechi.toString())
        val straine = perechi.filterNot { (s, v) -> VOCABULAR_LOT7[s]?.contains(v) == true }
        assertEquals(emptyList(), straine)
    }

    private companion object {
        val B = setOf("0", "1")

        /** Copia locala a randurilor RC-05/13/17 din `SondeAlternare.VOCABULAR` (core-lant nu vede app-produs). */
        val VOCABULAR_LOT7 = mapOf(
            "partial" to B, "segment_fara_pret" to B, "recitit_inainte_expirare" to B,
            "pastrare" to setOf("D134", "D303", "nu"), "alternare_amonte" to B,
            "termen" to setOf("nou", "mostenit"), "expirare" to setOf("ascunde", "NECITIBILA", "ignorat"),
            "pendinta_reset" to B,
        )
    }
}
