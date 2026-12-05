package app.trueride.core.parse

/** Ca ParserRuleSet: date, nu cod (CLAUDE.md §5), ca setul sa poata fi servit remote. */
data class ReguliEcranCursa(
    val version: String,
    val minAppVersion: String,
    val locale: String,
    /** Toate trebuie sa apara, pe linii diferite sau nu. */
    val semnaturi: List<String>,
    /** Oricare gasit anuleaza potrivirea. */
    val excluderi: List<String> = emptyList(),
    val pret: String? = null,
    val excluderiPret: List<String> = emptyList(),
    val maxLiniiDeasupra: Int? = null,
)

// Oferta peste ecranul de drum nu e drum: altfel un refuz din timpul drumului ar confirma oferta.
private val EXCLUDERI_OFERTA = listOf("""(?i)\baccept""")

/**
 * Ecranele reale din Sentry (D-396): pe citirile de oferta niciuna nu se potriveste. Bolt EN n-are set: 5 citiri
 * nu ajung si fara fixture-uri reale detectorul nu se scrie, deci o cursa acolo nu se numara.
 * Spatiul poate fi U+00A0 pe noduri, pe care `\s` din regex-ul Java nu il prinde (ca in ReguliBoltRo).
 */
val UBER_RO_CURSA_V1 = ReguliEcranCursa(
    "1.0.0", "0.1.0", "ro-RO", listOf("""(?i)\bpreia[\s ]+pasagerul\b"""), EXCLUDERI_OFERTA,
)

val UBER_EN_CURSA_V1 = ReguliEcranCursa(
    "1.0.0", "0.1.0", "en-US", listOf("""(?i)\bpicking[\s ]+up\b"""), EXCLUDERI_OFERTA,
)

val BOLT_RO_CURSA_V1 = ReguliEcranCursa(
    "1.0.0", "0.1.0", "ro-RO", listOf("""(?i)\bam[\s ]+ajuns\b"""), EXCLUDERI_OFERTA,
)

val BOLT_RO_PRET_PRELUARE_V1 = ReguliEcranCursa(
    "1.0.0", "0.1.0", "ro-RO", BOLT_RO_CURSA_V1.semnaturi, EXCLUDERI_OFERTA,
    // Cel mult 4 cifre, ca totalul Uber (D-466.6); regula nu e ancorata, deci nici cifra, nici separatorul de mii
    // inainte: 12345,00 nu devine 2345,00 si 1.234,50 nu devine 234,50 (D-466.7 c).
    pret = """(?<![\d.,])(\d{1,4}[.,]\d{2})[\s ]*lei[\s ]+Net""",
)

// Totalul are putine linii deasupra, iar ofertele au mai multe: numaram linii, nu folosim un prag in pixeli,
// fiindca evenimentele lantului nu transmit inaltimea ecranului.
val UBER_TOTAL_ZI_V1 = ReguliEcranCursa(
    "1.0.0", "0.1.0", "*", semnaturi = emptyList(),
    excluderi = EXCLUDERI_OFERTA + """(?i)\bnet[\s ]*fare\b""",
    // Cel mult 4 cifre (9999.99): separatorul de mii nu se citeste oricum, iar o citire uriasa ar ridica pragul (D-466).
    pret = """^[\s ]*(\d{1,4}[.,]\d{2})[\s ]*RON[\s ]*$""",
    maxLiniiDeasupra = 1,
)
