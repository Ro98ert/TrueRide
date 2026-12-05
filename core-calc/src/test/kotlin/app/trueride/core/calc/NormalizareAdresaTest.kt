package app.trueride.core.calc

import kotlin.test.Test
import kotlin.test.assertEquals

class NormalizareAdresaTest {

    // "Ştefan cel Mare" și "Ștefan cel Mare" → text → "stefan cel mare" amândouă
    @Test
    fun `diacriticele cu sedila si cu virgula dau aceeasi forma`() {
        assertEquals(listOf("stefan", "cel", "mare"), NormalizareAdresa.text("Ştefan cel Mare").split(" "))
        assertEquals(listOf("stefan", "cel", "mare"), NormalizareAdresa.text("Ștefan cel Mare").split(" "))
    }

    // "Str. Mihai Viteazul 12, Craiova" → p1 [mihai, viteazul, 12] → p2 nimic → p3 scoate 12 → [mihai, viteazul]
    @Test
    fun `prefixul si numarul ies din strada`() {
        assertEquals(listOf("mihai", "viteazul"), NormalizareAdresa.numeStrada("Str. Mihai Viteazul 12, Craiova"))
    }

    // "Bd. Mihai Viteazui 5" → p1 [mihai, viteazui, 5] → p3 → [mihai, viteazui]
    @Test
    fun `bulevardul scris prescurtat e tot prefix`() {
        assertEquals(listOf("mihai", "viteazui"), NormalizareAdresa.numeStrada("Bd. Mihai Viteazui 5"))
    }

    // "Strada 1 Decembrie 1918 nr. 5" → p1 [1, decembrie, 1918, nr, 5] → p2 taie la ultimul nr → [1, decembrie, 1918] → p3 scoate 1918 → [1, decembrie]
    @Test
    fun `numele cu numar pastreaza inceputul fara numarul de la coada`() {
        assertEquals(listOf("1", "decembrie"), NormalizareAdresa.numeStrada("Strada 1 Decembrie 1918 nr. 5"))
    }

    // "Aleea Teiului 3 bl A2 sc 1 ap 4" → p1 [teiului, 3, bl, a2, sc, 1, ap, 4] → p2 taie la primul bl → [teiului, 3] → p3 → [teiului]
    @Test
    fun `numarul cu bloc si apartament iese tot`() {
        assertEquals(listOf("teiului"), NormalizareAdresa.numeStrada("Aleea Teiului 3 bl A2 sc 1 ap 4"))
    }

    // "Calea" → p1 [calea] (prefix singur rămâne) → [calea]
    @Test
    fun `un prefix singur ramane nume`() {
        assertEquals(listOf("calea"), NormalizareAdresa.numeStrada("Calea"))
    }

    // "Strada 1907" → p1 [1907] → p3 ar da [] → întoarce [1907]
    @Test
    fun `un nume numai din cifre ramane`() {
        assertEquals(listOf("1907"), NormalizareAdresa.numeStrada("Strada 1907"))
    }

    // "Str. X 1, 200585 Craiova, Romania" → [[str, x, 1], [craiova]] (200585 și romania ies)
    @Test
    fun `segmentele fara cod postal si fara Romania`() {
        assertEquals(listOf(listOf("str", "x", "1"), listOf("craiova")), NormalizareAdresa.segmente("Str. X 1, 200585 Craiova, Romania"))
    }

    // "" → numeStrada [] ; segmente []
    @Test
    fun `textul gol da strada goala`() {
        assertEquals(emptyList<String>(), NormalizareAdresa.numeStrada(""))
        assertEquals(emptyList<List<String>>(), NormalizareAdresa.segmente(""))
    }
}
