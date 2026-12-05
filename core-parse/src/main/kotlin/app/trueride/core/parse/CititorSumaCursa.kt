package app.trueride.core.parse

import java.math.BigDecimal

class CititorSumaCursa(reguli: ReguliEcranCursa) {

    private val semnaturi = reguli.semnaturi.map(::Regex)
    private val excluderi = (reguli.excluderi + reguli.excluderiPret).map(::Regex)
    private val pret = reguli.pret?.let(::Regex)
    private val maxLiniiDeasupra = reguli.maxLiniiDeasupra

    fun suma(linii: List<LinieOcr>): BigDecimal? {
        val tiparPret = pret ?: return null
        if (!semnaturi.all { apare(it, linii) } || excluderi.any { apare(it, linii) }) return null

        for (linie in linii.sortedBy { it.cutie.sus }) {
            val potrivire = tiparPret.find(linie.text) ?: continue
            if (maxLiniiDeasupra != null && linii.count { it.cutie.sus < linie.cutie.sus } > maxLiniiDeasupra) {
                return null
            }
            return BigDecimal(potrivire.groupValues[1].replace(',', '.'))
        }
        return null
    }

    private fun apare(tipar: Regex, linii: List<LinieOcr>) = linii.any { tipar.containsMatchIn(it.text) }
}
