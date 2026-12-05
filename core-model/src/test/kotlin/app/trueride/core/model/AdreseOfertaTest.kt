package app.trueride.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * D-495.7 pasul 4: adresele ofertei stau intr-un tip separat de [ParsedOffer] (care ramane fara text liber,
 * vezi [ContractFaraTextLiberTest]) si nu apar niciodata prin `toString`: un log, un mesaj de exceptie sau un
 * breadcrumb Sentry care afiseaza obiectul nu trebuie sa scoata adresa (invariantul 2, D-456.2).
 */
class AdreseOfertaTest {

    private val canar = "Strada Canarului 17"

    @Test
    fun `toString nu contine adresa de preluare sau de destinatie`() {
        val text = AdreseOferta(preluare = canar, destinatie = "Bulevardul Canarului 3").toString()

        assertFalse("Canarului" in text, "toString a scos adresa")
        assertFalse("17" in text, "toString a scos numarul strazii")
    }

    @Test
    fun `toString spune doar daca fiecare adresa a fost citita`() {
        assertEquals("AdreseOferta(preluare=citita, destinatie=necitita)", AdreseOferta(preluare = canar, destinatie = null).toString())
    }

    @Test
    fun `adresele raman accesibile codului care le trimite la rutare`() {
        assertEquals(canar, AdreseOferta(preluare = canar, destinatie = null).preluare)
    }
}
