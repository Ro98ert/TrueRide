package app.trueride.core.parse.metamorfic

import app.trueride.core.model.ParsedOffer
import app.trueride.core.parse.LinieOcr
import app.trueride.core.parse.ReplayFixturi
import java.io.File

data class Caz(
    val fisier: String,
    val relatie: Relatie,
    val varianta: String,
    val campuri: Map<String, Verdict>,
) {
    val verdict: Verdict
        get() = campuri.values.maxOrNull() ?: Verdict.IDENTIC

    val incalcari: List<String>
        get() = campuri.filterValues { relatie.incalcare(it) }.map { (camp, v) ->
            "$fisier · ${relatie.id}/$varianta · $camp · $v"
        }
}

object RulareMetamorfica {
    fun fixturi(radacina: File): List<File> =
        radacina.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".json") && !it.name.endsWith(".asteptat.json") }
            .sortedBy { nume(radacina, it) }
            .toList()

    fun nume(radacina: File, f: File): String = f.relativeTo(radacina).invariantSeparatorsPath

    fun cazuri(
        nume: String,
        linii: List<LinieOcr>,
        relatie: Relatie,
        citeste: (List<LinieOcr>) -> ParsedOffer,
    ): List<Caz> {
        val original = citeste(linii)
        return Relatii.variante(relatie, linii, nume.hashCode()).map { varianta ->
            Caz(nume, relatie, varianta.nume, Judecator.judeca(original, citeste(varianta.linii)))
        }
    }

    fun cazuriFisier(
        radacina: File,
        f: File,
        relatie: Relatie,
        citeste: ((List<LinieOcr>) -> ParsedOffer)? = null,
    ): List<Caz> {
        val parser = citeste ?: ReplayFixturi.parserPentru(ReplayFixturi.aplicatieDin(f))::parseaza
        return cazuri(nume(radacina, f), ReplayFixturi.linii(f), relatie, parser)
    }

    fun raport(relatie: Relatie, cazuri: List<Caz>): String {
        val incalcari = cazuri.flatMap { it.incalcari }.sorted()
        return (listOf("${incalcari.size} incalcari la ${relatie.id} (din ${cazuri.size} cazuri)") + incalcari)
            .joinToString("\n")
    }
}
