package app.trueride.core.parse

import app.trueride.core.model.DistanceUnit
import app.trueride.core.model.PriceBasis
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Linii sintetice (cifre inventate) in forma nodurilor Bolt RO, cu spatiul neintrerupt U+00A0 din noduri. */
class ReguliBoltRoTest {

    private val parser = OfferParser(BOLT_RO_V1)
    private val nb = "\u00A0"

    // D-581: ramura fara km a ancorei cere o cifra inainte, prin lookbehind; potrivirea incepe tot la „min”, pentru ca
    // LiniaMinutePreluare (D-367) citeste textul dinaintea ancorei. Un tipar care consuma cifra muta inceputul si pica aici.
    private val ancora = Regex(BOLT_RO_V1.reguli.segmentAncoraPattern)
    private val distanta = Regex(BOLT_RO_V1.reguli.distantaPattern)

    private fun linie(text: String, sus: Int, inaltime: Int = 82) =
        LinieOcr(text, Cutie(152, sus, 962, sus + inaltime))

    private val corp = listOf(500, 700, 900).map { linie("▢ ▢", it) }
    private fun oferta(pret: String = "21,40${nb}lei (▢, ▢ ▢)") = corp + listOf(
        linie(pret, sus = 1375, inaltime = 114),
        linie("5 min$nb• 2.3 km", sus = 1650),
        linie("11 min$nb• 6.4 km", sus = 1875),
    )

    private fun egal(asteptat: String, real: BigDecimal?) =
        assertEquals(0, BigDecimal(asteptat).compareTo(requireNotNull(real) { "asteptat $asteptat, primit null" }))

    @Test
    fun `pretul cu virgula si lei dupa numar se citeste net, in RON (D-564)`() {
        val o = parser.parseaza(oferta())

        egal("21.40", o.price)
        assertEquals("RON", o.currency)
        assertEquals(PriceBasis.NET, o.priceBasis)
    }

    @Test
    fun `segmentele cu punct-mijloc si spatiu neintrerupt dau minute si km in ordine`() {
        val o = parser.parseaza(oferta())

        egal("5", o.pickupMinutes)
        egal("2.3", o.pickupDistance)
        egal("11", o.tripMinutes)
        egal("6.4", o.tripDistance)
        assertEquals(DistanceUnit.KM, o.distanceUnitDetected)
    }

    @Test
    fun `km fara zecimale se citesc`() {
        val o = parser.parseaza(corp + listOf(linie("9,00${nb}lei", 1375, 114), linie("2 min$nb• 1 km", 1650), linie("4 min$nb• 3 km", 1875)))

        egal("1", o.pickupDistance)
        egal("3", o.tripDistance)
    }

    @Test
    fun `o suma fara segmente pe ecran nu e pret`() {
        assertNull(parser.parseaza(corp + linie("104,73${nb}lei", sus = 162, inaltime = 74)).price)
    }

    @Test
    fun `o suma fara bani nu e pret`() {
        val o = parser.parseaza(oferta(pret = "▢ 400${nb}lei"))

        assertNull(o.price)
    }

    @Test
    fun `un singur segment lasa campurile segmentelor necunoscute`() {
        val o = parser.parseaza(corp + listOf(linie("21,40${nb}lei", 1375, 114), linie("5 min$nb• 2.3 km", 1650)))

        assertNull(o.pickupMinutes)
        assertNull(o.tripDistance)
    }

    // F-049 (D-581): 5 oferte reale (trei telefoane de sofer; noduri) au deasupra segmentelor un rand mai mic, cu litere
    // si „min •”, dar fara cifra inaintea lui „min”; parserul il numara ca al treilea segment si le pierde pe toate (ANCORE_NUMAR).
    @Test
    fun `un rand cu litere si min fara cifra inainte nu e segment`() {
        val o = parser.parseaza(corp + listOf(
            linie("21,40${nb}lei", 1375, 114),
            linie("Xyzmin$nb• 4,9", sus = 1550, inaltime = 64),
            linie("5 min$nb• 2.3 km", 1650),
            linie("11 min$nb• 6.4 km", 1875),
        ))

        egal("5", o.pickupMinutes)
        egal("2.3", o.pickupDistance)
        egal("11", o.tripMinutes)
        egal("6.4", o.tripDistance)
    }

    @Test
    fun `cifra si min cu bulina, fara km, e ancora care incepe la min`() {
        val linie = "5 min$nb•"

        assertEquals(linie.indexOf("min"), ancora.find(linie)?.range?.first)
    }

    @Test
    fun `min cu bulina fara cifra inainte si fara km nu e ancora`() {
        assertNull(ancora.find("Xyzmin$nb• 4,9"))
    }

    // D-583 (F-049 b, rescrisa dupa replay): o citire OCR reala are bulina celuilalt segment citita ca punct; cu o singura
    // ancora parserul pierde toate segmentele (ANCORE_NUMAR). Randul are ambele unitati, deci nu se ghiceste pozitia (I4).
    @Test
    fun `punctul in locul bulinei e segment si da km`() {
        val o = parser.parseaza(corp + listOf(
            linie("21,40${nb}lei", 1375, 114),
            linie("5 min . 2.3 km", 1650),
            linie("11 min$nb• 6.4 km", 1875),
        ))

        egal("5", o.pickupMinutes)
        egal("2.3", o.pickupDistance)
        egal("11", o.tripMinutes)
        egal("6.4", o.tripDistance)
    }

    @Test
    fun `doar minute fara bulina nu e ancora`() {
        assertNull(ancora.find("5 min"))
    }

    // Ramura fara bulina si fara punct nu repara nicio tinta si schimba 6 citiri fara pret (D-583, rescriere).
    @Test
    fun `minute si km fara bulina si fara punct nu sunt ancora si nu dau km`() {
        assertNull(ancora.find("5 min 2.3 km"))
        assertNull(distanta.find("5 min 2.3 km"))
    }

    @Test
    fun `km dupa punct cu doua zecimale raman necunoscuti`() {
        assertNull(distanta.find("5 min . 0.23 km"))
    }

    @Test
    fun `km dupa punct fara cifra si min imediat inainte nu se citesc`() {
        assertNull(distanta.find("Xyz . 2.3 km"))
        assertNull(distanta.find("min . 2.3 km"))
    }

    // Ramura cu punct a ancorei cere ambele conditii; fara ele orice „min .” dintr-un banner ar deveni segment.
    @Test
    fun `punct dupa min fara km dupa nu e ancora`() {
        assertNull(ancora.find("5 min . "))
        assertNull(ancora.find("5 min . abc"))
    }

    @Test
    fun `punct dupa min fara cifra inainte nu e ancora`() {
        assertNull(ancora.find("min . 2.3 km"))
        assertNull(ancora.find("Xyzmin . 2.3 km"))
    }

    @Test
    fun `punctul lipit de min si de km e ancora si da km`() {
        val linie = "5 min.2.3 km"

        assertEquals(linie.indexOf("min"), ancora.find(linie)?.range?.first)
        assertEquals("2.3", distanta.find(linie)?.groupValues?.get(1))
    }

    @Test
    fun `punctul intre spatii neintrerupte cu virgula zecimala da km`() {
        assertEquals("2,3", distanta.find("5${nb}min$nb.${nb}2,3${nb}km")?.groupValues?.get(1))
    }

    // D-584: ancora si km folosesc aceeasi limita de spatii intre „min” si punct; altfel un rand ar fi segment cu km necunoscuti.
    @Test
    fun `peste trei spatii intre min si punct nu e ancora si nu da km`() {
        val linie = "5 min    . 2.3 km"

        assertNull(ancora.find(linie))
        assertNull(distanta.find(linie))
    }

    @Test
    fun `trei spatii intre min si punct e ancora si da km`() {
        val linie = "5 min   . 2.3 km"

        assertEquals(linie.indexOf("min"), ancora.find(linie)?.range?.first)
        assertEquals("2.3", distanta.find(linie)?.groupValues?.get(1))
    }

    // D-584: „.5 km” lipit poate fi 0.5 km cu zeroul pierdut; 5 km ar fi de 10 ori mai mult. Nu se ghiceste (D-315):
    // randul ramane segment (ambele unitati), km raman necunoscuti.
    @Test
    fun `punct lipit de km intregi e ancora dar km raman necunoscuti`() {
        val linie = "5 min .5 km"

        assertEquals(linie.indexOf("min"), ancora.find(linie)?.range?.first)
        assertNull(distanta.find(linie))
    }

    @Test
    fun `punct cu spatiu inainte de km intregi da km, si cu spatiu neintrerupt`() {
        assertEquals("5", distanta.find("5 min . 5 km")?.groupValues?.get(1))
        assertEquals("5", distanta.find("5${nb}min$nb.${nb}5 km")?.groupValues?.get(1))
    }

    @Test
    fun `punct lipit de km intregi cu spatiu neintrerupt inainte de km ramane necunoscut`() {
        assertNull(distanta.find("5${nb}min$nb.5${nb}km"))
    }

    @Test
    fun `punct lipit de km cu zecimala proprie da km`() {
        assertEquals("2.3", distanta.find("5 min .2.3 km")?.groupValues?.get(1))
    }

    @Test
    fun `versiunea si limba setului`() {
        assertEquals("1.11.0", BOLT_RO_V1.version)
        assertEquals("ro-RO", BOLT_RO_V1.locale)
    }
}
