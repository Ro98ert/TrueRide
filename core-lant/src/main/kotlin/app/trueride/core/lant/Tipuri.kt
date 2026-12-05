package app.trueride.core.lant

import app.trueride.core.model.CostInput
import app.trueride.core.model.DistanceUnit
import app.trueride.core.model.Evaluation
import app.trueride.core.model.OfferField
import app.trueride.core.model.ParsedOffer
import app.trueride.core.model.Thresholds
import app.trueride.core.parse.LinieOcr

/** Din pachetul aplicatiei din prim-plan. NECUNOSCUTA = serviciul Accessibility nu e conectat. */
enum class PlatformaSofer { UBER, BOLT, NECUNOSCUTA }

enum class MotivEroare { NECITIBILA, ECRAN_PROTEJAT }

/**
 * Cele 4 stari din E6 (D-035, D-074): ce e pe ecran, nu ce face lantul.
 * `Gol` = cardul e scos de pe ecran, nu golit — si in timpul citirii unei oferte
 * cand pe ecran nu era niciun rezultat (lantul lucreaza in fundal, vezi [Etapa]).
 */
sealed interface StareCard {
    data object Gol : StareCard

    /** D-074: doar cercul, fara text si fara cifre, intre doua oferte inlantuite. */
    data class Incarcare(val platforma: PlatformaSofer) : StareCard
    data class Eroare(val platforma: PlatformaSofer, val motiv: MotivEroare) : StareCard
    data class Succes(
        val platforma: PlatformaSofer,
        val oferta: ParsedOffer,
        val evaluare: Evaluation,
    ) : StareCard
}

/** Ce are nevoie automatul din E3/E4. `cost` null = profil necompletat (necunoscut, nu zero). */
data class Setari(
    val cost: CostInput?,
    val praguri: Thresholds,
    val unitateImplicita: DistanceUnit = DistanceUnit.KM,
)

/**
 * Tot ce poate schimba cardul. `n` = numarul de ordine al schimbarii de ecran
 * care a produs evenimentul; un rezultat cu `n` depasit se ignora (invariantul 5).
 */
sealed interface Eveniment {
    /** `negru`: cadrul care a produs schimbarea e negru (FLAG_SECURE, D-048); D-225 pastreaza atunci mesajul. */
    data class EcranSchimbat(val n: Long, val platforma: PlatformaSofer, val negru: Boolean = false) : Eveniment

    /** Nu e `data class`: un `toString` generat ar scrie textul liniilor in orice log. */
    class NoduriCitite(val n: Long, val linii: List<LinieOcr>) : Eveniment {
        override fun toString() = "NoduriCitite(n=$n, linii=${linii.size})"
    }

    /** Idem [NoduriCitite]. */
    class OcrCitit(val n: Long, val linii: List<LinieOcr>) : Eveniment {
        override fun toString() = "OcrCitit(n=$n, linii=${linii.size})"
    }

    data class OcrEsuat(val n: Long) : Eveniment

    /**
     * D-394: a doua citire a cardului [idCard] s-a terminat ([linii] null = esec). Cardul nu are cum sa se schimbe din ea;
     * evenimentul doar duce rezultatul in coada, unde se ia verdictul. Nu e `data class`, ca [NoduriCitite]: `toString`
     * generat ar scrie textul liniilor.
     */
    class VerificareCitita(val idCard: Long, val linii: List<LinieOcr>?) : Eveniment {
        override fun toString() = "VerificareCitita(idCard=$idCard, linii=${linii?.size})"
    }
    data class CadruNegru(val n: Long) : Eveniment
    data object Inchis : Eveniment

    /**
     * Accessibility e conectat, dar in prim-plan nu e o aplicatie de sofer
     * (D-069). Cifrele unei oferte anterioare nu raman peste alta aplicatie
     * (invariantul 5). Diferit de [Inchis]: acolo soferul a inchis cardul.
     */
    data object AltaAplicatie : Eveniment

    data class SetariSchimbate(val setari: Setari) : Eveniment
    data object Oprit : Eveniment

    /**
     * Pixelii nu mai vin: ecran stins sau proiectie oprita de sistem la blocare (F-008, D-084).
     * Ca [Oprit], cardul devine Gol, iar o citire in curs nu mai reafiseaza cifre cand se
     * termina (invariantul 5). Diferit de [Oprit]: tura continua.
     */
    data object CapturaIntrerupta : Eveniment

    /**
     * Au trecut [LIMITA_CERC_MS] de cand a pornit cercul schimbarii [n] (D-074).
     * Emis de lumea din afara la cererea [Comanda.PornesteAsteptare]: automatul
     * nu tine ceas.
     */
    data class AsteptareExpirata(val n: Long) : Eveniment
}

/** Ce cere automatul lumii din afara. */
sealed interface Comanda {
    data class CitesteNoduri(val n: Long) : Comanda
    data class FaOcr(val n: Long) : Comanda

    /** Trimite [Eveniment.AsteptareExpirata] cu acelasi [n] peste [LIMITA_CERC_MS] (D-074). */
    data class PornesteAsteptare(val n: Long) : Comanda
}

/** D-074.3: cat sta cercul de incarcare pe ecran fara rezultatul urmator. */
const val LIMITA_CERC_MS = 3_000L

/** Ce rezultat asteapta automatul pentru `ultimulN`. GATA = niciunul. */
enum class Etapa { NODURI, OCR, GATA }

data class StareLant(
    val setari: Setari,
    val card: StareCard = StareCard.Gol,
    val ultimulN: Long = 0,
    val etapa: Etapa = Etapa.GATA,
    val platforma: PlatformaSofer = PlatformaSofer.NECUNOSCUTA,
    /**
     * `n`-ul schimbarii care a pus cercul pe ecran (D-074). Are sens doar cat
     * cardul e [StareCard.Incarcare]; schimbarile urmatoare nu il muta, deci
     * limita curge de la aparitia cercului, nu de la ultima schimbare.
     */
    val nCerc: Long = 0,
    /**
     * D-303: ultimul rezultat OCR a avut segment fara pret, pe o oferta noua; limita [nCerc]
     * da atunci [MotivEroare.NECITIBILA]. Se sterge la orice rezultat acceptat sau schimbare
     * de ecran (`incheie`, `EcranSchimbat`); `SetariSchimbate` o pastreaza.
     */
    val eroarePendinta: Boolean = false,
)

/**
 * [dezacord] (D-368): campurile cu valori cunoscute diferite intre citirea acceptata acum si cardul cu cifre pe care
 * a ramas pana la ea (aceeasi oferta, D-134). Doar nume de campuri; gol = nicio citire sau nicio diferenta.
 *
 * [sonde] (F-067, D-542): ce a decis pasul (RC-05, RC-13, RC-17), ca [SondaCard]; app-produs le numara.
 */
data class Pas(
    val stare: StareLant,
    val comenzi: List<Comanda> = emptyList(),
    val dezacord: List<OfferField> = emptyList(),
    val sonde: List<SondaCard> = emptyList(),
)

/**
 * F-067 (D-542): perechile semnal/valoare ale metricii `alternare.observatii` pe care le poate da automatul. Clasa cu
 * constructor privat, nu text: [Pas] nu poarta text liber, iar vocabularul e inchis prin constructie (constantele si
 * fabricile de mai jos, doar etichete si bucket-uri, niciun `n`, nicio cifra, invariantul 2). [TOATE] le enumera pe toate.
 * Sensul fiecarui semnal: `AutomatCardSondeTest`, `AutomatCardSondeCitireTest`.
 */
@ConsistentCopyVisibility
data class SondaCard private constructor(val semnal: String, val valoare: String) {
    companion object {
        val PARTIAL_0 = SondaCard("partial", "0")
        val PARTIAL_1 = SondaCard("partial", "1")
        val SEGMENT_FARA_PRET_0 = SondaCard("segment_fara_pret", "0")
        val SEGMENT_FARA_PRET_1 = SondaCard("segment_fara_pret", "1")
        val RECITIT_INAINTE_EXPIRARE_0 = SondaCard("recitit_inainte_expirare", "0")
        val RECITIT_INAINTE_EXPIRARE_1 = SondaCard("recitit_inainte_expirare", "1")
        val PASTRARE_D134 = SondaCard("pastrare", "D134")
        val PASTRARE_D303 = SondaCard("pastrare", "D303")
        val PASTRARE_NU = SondaCard("pastrare", "nu")
        val ALTERNARE_AMONTE_0 = SondaCard("alternare_amonte", "0")
        val ALTERNARE_AMONTE_1 = SondaCard("alternare_amonte", "1")
        val TERMEN_NOU = SondaCard("termen", "nou")
        val TERMEN_MOSTENIT = SondaCard("termen", "mostenit")
        val EXPIRARE_ASCUNDE = SondaCard("expirare", "ascunde")
        val EXPIRARE_NECITIBILA = SondaCard("expirare", "NECITIBILA")
        val EXPIRARE_IGNORAT = SondaCard("expirare", "ignorat")
        val PENDINTA_RESET_0 = SondaCard("pendinta_reset", "0")
        val PENDINTA_RESET_1 = SondaCard("pendinta_reset", "1")

        /** RC-04: ancorele de segment gasite de parserul Bolt; 3 inseamna ≥3. */
        internal fun ancore(k: Int) = SondaCard("bolt_ancore", k.coerceIn(0, 3).toString())

        /** RC-04: masca campurilor cunoscute, bitul = `OfferField.ordinal` (5 campuri -> 0..31). */
        internal fun prezente(masca: Int) = SondaCard("prezente", masca.toString())

        /** RC-09 (aproximat): masca campurilor cunoscute pe cardul afisat si necunoscute in citirea noua (0..31). */
        internal fun pierdute(masca: Int) = SondaCard("campuri_pierdute", masca.toString())

        val TOATE: List<SondaCard> = listOf(
            PARTIAL_0, PARTIAL_1, SEGMENT_FARA_PRET_0, SEGMENT_FARA_PRET_1,
            RECITIT_INAINTE_EXPIRARE_0, RECITIT_INAINTE_EXPIRARE_1, PASTRARE_D134, PASTRARE_D303, PASTRARE_NU,
            ALTERNARE_AMONTE_0, ALTERNARE_AMONTE_1, TERMEN_NOU, TERMEN_MOSTENIT,
            EXPIRARE_ASCUNDE, EXPIRARE_NECITIBILA, EXPIRARE_IGNORAT, PENDINTA_RESET_0, PENDINTA_RESET_1,
        ) + (0..3).map(::ancore) + (0..31).map(::prezente) + (0..31).map(::pierdute)
    }
}
