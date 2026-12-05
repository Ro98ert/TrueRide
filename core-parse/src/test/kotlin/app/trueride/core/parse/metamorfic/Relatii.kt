package app.trueride.core.parse.metamorfic

import app.trueride.core.parse.BOLT_RO_V1
import app.trueride.core.parse.Cutie
import app.trueride.core.parse.LinieOcr
import app.trueride.core.parse.UBER_EN_V1
import app.trueride.core.parse.UBER_RO_V1
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Random

data class Varianta(val nume: String, val linii: List<LinieOcr>)

enum class Relatie(val id: String, val faraPierdere: Boolean) {
    R1_SCARA("R1_scara", false),
    R2_MUTARE("R2_mutare", true),
    R3_TREMUR("R3_tremur", false),
    R4_RAND_STRAIN("R4_rand_strain", false),
    R5I_NBSP_IN_SPATIU("R5i_nbsp_spatiu", true),
    R5II_SPATIU_IN_NBSP("R5ii_spatiu_nbsp", false),
    R6_ORDINE("R6_ordine", true);

    fun incalcare(v: Verdict): Boolean =
        v == Verdict.ALTA_CIFRA || v == Verdict.APARUT || (v == Verdict.PIERDUT && faraPierdere)
}

object Relatii {
    const val TEXT_STRAIN = "Ajutor"

    fun variante(r: Relatie, linii: List<LinieOcr>, saminta: Int): List<Varianta> = when (r) {
        Relatie.R1_SCARA -> scara(linii)
        Relatie.R2_MUTARE -> mutare(linii)
        Relatie.R3_TREMUR -> tremur(linii, saminta)
        Relatie.R4_RAND_STRAIN -> randStrain(linii)
        Relatie.R5I_NBSP_IN_SPATIU -> nbspInSpatiu(linii)
        Relatie.R5II_SPATIU_IN_NBSP -> spatiuInNbsp(linii)
        Relatie.R6_ORDINE -> ordine(linii, saminta)
    }

    private fun scara(linii: List<LinieOcr>): List<Varianta> =
        listOf("0.8", "0.9", "1.1", "1.2").map { factor ->
            val f = BigDecimal(factor)
            fun scalat(coordonata: Int): Int =
                BigDecimal(coordonata).multiply(f).setScale(0, RoundingMode.HALF_UP).intValueExact()
            Varianta("f$factor", linii.map { linie ->
                val c = linie.cutie
                val sus = scalat(c.sus)
                val jos = scalat(c.jos).let { if (it <= sus) sus + 1 else it }
                linie.copy(cutie = c.copy(stanga = scalat(c.stanga), sus = sus,
                    dreapta = scalat(c.dreapta), jos = jos))
            })
        }

    private fun mutare(linii: List<LinieOcr>): List<Varianta> =
        listOf(37, 211).map { dy ->
            Varianta("dy$dy", linii.map { linie ->
                val c = linie.cutie
                linie.copy(cutie = c.copy(stanga = c.stanga + 13, dreapta = c.dreapta + 13,
                    sus = c.sus + dy, jos = c.jos + dy))
            })
        }

    private fun tremur(linii: List<LinieOcr>, saminta: Int): List<Varianta> =
        (0..2).map { k ->
            val random = Random((saminta + k).toLong())
            fun pas(): Int = (random.nextInt(3) + 1) * if (random.nextBoolean()) 1 else -1
            Varianta("s$k", linii.map { linie ->
                val c = linie.cutie
                val sus = c.sus + pas()
                val jos = (c.jos + pas()).let { if (it <= sus) sus + 1 else it }
                linie.copy(cutie = c.copy(sus = sus, jos = jos))
            })
        }

    private fun randStrain(linii: List<LinieOcr>): List<Varianta> {
        if (linii.isEmpty()) return emptyList()
        val median = (linii.size - 1) / 2
        val inaltime = linii.map { it.cutie.inaltime }.sorted()[median]
        val stanga = linii.minOf { it.cutie.stanga }
        val pozitii = listOf(
            Triple("sus", 0, linii.minOf { it.cutie.sus } - 10 - inaltime),
            Triple("mijloc", linii.size / 2, linii.map { it.cutie.sus }.sorted()[median]),
            Triple("jos", linii.size, linii.maxOf { it.cutie.jos } + 10),
        )
        return pozitii.map { (nume, index, sus) ->
            val strain = LinieOcr(TEXT_STRAIN, Cutie(stanga, sus, stanga + 200, sus + inaltime))
            Varianta(nume, linii.toMutableList().apply { add(index, strain) })
        }
    }

    private fun nbspInSpatiu(linii: List<LinieOcr>): List<Varianta> =
        listOf(Varianta("nbsp_spatiu", linii.map { it.copy(text = it.text.replace('\u00A0', ' ')) }))

    private fun spatiuInNbsp(linii: List<LinieOcr>): List<Varianta> {
        val sume = listOf(UBER_RO_V1, UBER_EN_V1, BOLT_RO_V1).map { Regex(it.reguli.sumaPattern) }
        return listOf(Varianta("spatiu_nbsp", linii.map { linie ->
            if (sume.any { it.containsMatchIn(linie.text) })
                linie.copy(text = linie.text.replace(' ', '\u00A0'))
            else linie
        }))
    }

    private fun ordine(linii: List<LinieOcr>, saminta: Int): List<Varianta> =
        (0..2).map { k -> Varianta("perm$k", linii.shuffled(Random((saminta + k).toLong()))) } +
            Varianta("invers", linii.reversed())
}
