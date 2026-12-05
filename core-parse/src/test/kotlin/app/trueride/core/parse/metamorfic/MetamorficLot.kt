package app.trueride.core.parse.metamorfic

import app.trueride.core.model.ParsedOffer
import app.trueride.core.parse.LinieOcr
import app.trueride.core.parse.ReplayFixturi
import java.io.File
import kotlin.system.exitProcess

object MetamorficLot {
    private val limba = Regex(""""limba":\s*"([^"]*)"""")
    private const val ANTET = "tip\tgrup\trelatie\tn\tIDENTIC\tPIERDUT\tALTA_CIFRA\tAPARUT"
    private val ordineVerdicte = listOf(Verdict.IDENTIC, Verdict.PIERDUT, Verdict.ALTA_CIFRA, Verdict.APARUT)

    fun ruleaza(
        director: File,
        iesire: File,
        citeste: ((List<LinieOcr>) -> ParsedOffer)? = null,
    ): Int {
        return try {
            if (!director.isDirectory) return 2
            val fisiere = RulareMetamorfica.fixturi(director)
                .sortedBy { RulareMetamorfica.nume(director, it) }
            if (fisiere.isEmpty()) return 3
            val grupe = mutableMapOf<Pair<String, Relatie>, MutableList<Caz>>()
            val incalcari = mutableListOf<String>()
            for (fisier in fisiere) {
                val grup = grup(fisier)
                for (relatie in Relatie.entries) {
                    val cazuri = RulareMetamorfica.cazuriFisier(director, fisier, relatie, citeste)
                    grupe.getOrPut(grup to relatie) { mutableListOf() }.addAll(cazuri)
                    incalcari.addAll(randuriIncalcari(cazuri))
                }
            }
            val numarari = grupe.entries
                .sortedWith(compareBy({ it.key.first }, { it.key.second.ordinal }))
                .map { (cheie, cazuri) -> numarare(cheie.first, cheie.second, cazuri) }
            iesire.absoluteFile.parentFile?.mkdirs()
            iesire.writeText(
                (listOf(ANTET) + numarari + incalcari.sorted()).joinToString("\n", postfix = "\n"),
                Charsets.UTF_8,
            )
            numarari.forEach(::println)
            println("metamorfic: ${fisiere.size} fixturi, ${incalcari.size} incalcari")
            0
        } catch (e: Exception) {
            System.err.println("metamorfic: eroare ${e.javaClass.simpleName}")
            2
        }
    }

    private fun grup(fisier: File): String {
        val aplicatie = runCatching { ReplayFixturi.aplicatieDin(fisier) }.getOrDefault("necunoscuta")
        val limbaFisier = runCatching {
            limba.find(fisier.readText(Charsets.UTF_8))?.groupValues?.get(1)
        }.getOrNull() ?: "?"
        return "${if (aplicatie == "necunoscuta") "?" else aplicatie}/$limbaFisier"
    }

    private fun numarare(grup: String, relatie: Relatie, cazuri: List<Caz>): String {
        val numere = cazuri.groupingBy { it.verdict }.eachCount()
        return (listOf("numarare", grup, relatie.id, cazuri.size.toString()) +
            ordineVerdicte.map { (numere[it] ?: 0).toString() }).joinToString("\t")
    }

    private fun randuriIncalcari(cazuri: List<Caz>): List<String> = cazuri.flatMap { caz ->
        caz.campuri.toSortedMap().mapNotNull { (camp, verdict) ->
            if (verdict == Verdict.ALTA_CIFRA || verdict == Verdict.APARUT) {
                "incalcare\t${caz.fisier}\t${caz.relatie.id}/${caz.varianta}\t$camp\t$verdict"
            } else null
        }
    }
}

fun main(args: Array<String>) {
    if (args.size != 2) exitProcess(2)
    exitProcess(MetamorficLot.ruleaza(File(args[0]), File(args[1])))
}
