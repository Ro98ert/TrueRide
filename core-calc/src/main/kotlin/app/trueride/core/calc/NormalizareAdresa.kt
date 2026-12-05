package app.trueride.core.calc

import java.text.Normalizer
import java.util.Locale

object NormalizareAdresa {
    private val DIACRITICE = Regex("\\p{M}+")
    private val SEPARATORI = Regex("[^\\p{L}\\p{N}]+")

    val PREFIXE: Set<String> = setOf(
        "str", "strada", "bd", "bdul", "b dul", "bulevardul", "al", "aleea", "cal", "calea", "sos", "soseaua",
        "pta", "piata", "spl", "splaiul", "int", "intr", "intrarea", "prel", "prelungirea", "drumul", "street", "st", "boulevard", "blvd",
    )
    val CASA: Set<String> = setOf("bl", "sc", "ap", "et")

    /** Litere mici, fără diacritice (ș/ş, ț/ţ → s, t), orice altceva decât litere și cifre → spațiu, spații unite. */
    fun text(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(DIACRITICE, "")
        .lowercase(Locale.ROOT)
        .replace(SEPARATORI, " ")
        .trim()

    /** Cuvintele unei bucăți fără prefixul de la început (o singură dată; un prefix singur rămâne nume). */
    fun faraPrefix(cuvinte: List<String>): List<String> = when {
        cuvinte.size > 2 && "${cuvinte[0]} ${cuvinte[1]}" in PREFIXE -> cuvinte.drop(2)
        cuvinte.size > 1 && cuvinte[0] in PREFIXE -> cuvinte.drop(1)
        else -> cuvinte
    }

    /** Numele străzii SALVATE de șofer, după algoritmul de mai jos. Gol = nu e stradă. */
    fun numeStrada(s: String): List<String> {
        val normalizat = text(s.substringBefore(','))
        if (normalizat.isEmpty()) return emptyList()

        var c = faraPrefix(normalizat.split(" "))
        val ultimulNr = c.lastIndexOf("nr")
        if (ultimulNr >= 0) {
            c = c.take(ultimulNr)
        } else {
            val primaCasa = c.indexOfFirst { it in CASA }
            if (primaCasa >= 0) c = c.take(primaCasa)
        }

        return c.dropLastWhile { cuvant -> cuvant.any { it.isDigit() } }.ifEmpty { c }
    }

    /** Textul CITIT din ofertă, împărțit la virgule; fiecare bucată = cuvintele ei normalizate, fără coduri poștale
     *  (un cuvânt de exact 6 cifre) și fără „romania”; bucățile goale ies. */
    fun segmente(s: String): List<List<String>> = s.split(',')
        .map { bucata ->
            text(bucata).split(" ").filter { cuvant ->
                cuvant.isNotEmpty() && cuvant != "romania" &&
                    !(cuvant.length == 6 && cuvant.all { it.isDigit() })
            }
        }
        .filter { it.isNotEmpty() }
}
