package app.trueride.core.calc

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class DistantaTest {

    @Test
    fun `doua puncte identice dau zero metri`() {
        val punct = PunctGeo(44.4268, 26.1025)

        assertEquals(0.0, Distanta.metri(punct, punct))
    }

    @Test
    fun `un grad de latitudine pe meridian are 111195 m`() {
        assertEquals(111_195.08, Distanta.metri(0.0, 0.0, 1.0, 0.0), 0.01)
    }

    @Test
    fun `distanta e aceeasi in ambele sensuri`() {
        val a = PunctGeo(44.4268, 26.1025)
        val b = PunctGeo(46.7712, 23.6236)

        assertEquals(Distanta.metri(a, b), Distanta.metri(b, a), 0.01)
    }

    @Test
    fun `punctele antipodale dau jumatate de cerc`() {
        assertEquals(20_015_114.4, Distanta.metri(0.0, 0.0, 0.0, 180.0), 0.5)
    }

    @Test
    fun `PunctGeo are toString mascat`() {
        val punct = PunctGeo(44.4268, 26.1025)

        assertFalse(punct.toString().any { it.isDigit() })
    }
}
