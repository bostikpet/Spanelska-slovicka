package cz.spanelskaslovicka.app

import java.text.Normalizer
import java.util.Locale
import kotlin.random.Random

data class Candidate(val id: String, val progress: Progress?)
object Session {
    fun select(items: List<Candidate>, day: Long, random: Random = Random.Default): List<String> {
        val unique = items.distinctBy { it.id }
        val due = unique.filter { it.progress != null && it.progress.due <= day }.shuffled(random).sortedBy { it.progress!!.due }
        val fresh = unique.filter { it.progress == null }.shuffled(random)
        val first = due.take(16) + fresh.take(4)
        return (first + due.drop(16) + fresh.drop(4)).take(20).shuffled(random).map { it.id }
    }
    fun normalize(s: String) = Normalizer.normalize(s.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " "), Normalizer.Form.NFC)
    private fun accents(s: String) = s.replace('á','a').replace('é','e').replace('í','i').replace('ó','o').replace('ú','u')
    fun grade(input: String, answers: List<String>, spanish: Boolean, articles: Map<String,String> = emptyMap()): Result {
        val value = normalize(input)
        if (value.isBlank()) return Result.WRONG
        val valid = answers.map(::normalize).toSet()
        if (value in valid) return Result.CORRECT
        if (spanish) {
            val article = value.substringBefore(' ')
            val bare = value.substringAfter(' ', "")
            if (article in setOf("el","la","los","las","un","una","unos","unas") && bare in valid && articles[bare] != null) {
                val equivalent = mapOf("un" to "el", "una" to "la", "unos" to "los", "unas" to "las")
                return if ((equivalent[article] ?: article) == articles[bare]) Result.CORRECT else Result.PARTIAL
            }
            if (valid.count { accents(it) == accents(value) } == 1) return Result.PARTIAL
        }
        // Only a missing or duplicated character in a longer word earns partial credit.
        if (value.length >= 5 && valid.any { target ->
            val longer = if(value.length > target.length) value else target
            val shorter = if(value.length > target.length) target else value
            longer.length == shorter.length + 1 && longer.indices.any { i -> longer.removeRange(i,i+1)==shorter }
        }) return Result.PARTIAL
        return Result.WRONG
    }
}
