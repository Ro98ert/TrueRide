package app.trueride.core.model

/**
 * Adresele de preluare si de destinatie citite de pe oferta, doar pentru rutare (D-456.2, D-495).
 *
 * De ce un tip separat si nu doua campuri in [ParsedOffer]: [ParsedOffer] e drumul spre card si ramane fara
 * text liber (D-027 R2, `ContractFaraTextLiberTest`). Adresele au un singur drum, spre serverul de rutare, fara
 * stocare. `toString` e suprascris pentru ca un `data class` l-ar genera cu valorile in clar, iar orice log sau
 * mesaj de exceptie care interpoleaza obiectul ar scoate adresa (invariantul 2).
 */
data class AdreseOferta(val preluare: String?, val destinatie: String?) {
    override fun toString(): String = "AdreseOferta(preluare=${stare(preluare)}, destinatie=${stare(destinatie)})"

    private fun stare(adresa: String?) = if (adresa == null) "necitita" else "citita"
}
