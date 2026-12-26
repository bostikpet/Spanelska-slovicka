package cz.spanelskaslovicka.app

import java.text.Normalizer
import java.util.Locale
import kotlin.random.Random

data class Candidate(val id: String, val progress: Progress?, val direction: String = "es-cs", val prompt: String = "", val band: Int? = null)
object Session {
    val directions = listOf("es-cs", "cs-es", "mixed")
    val modes = listOf("choice", "write")
    private val everyday = ("agua pan leche casa calle coche tren estación tienda dinero comida trabajo tiempo día noche " +
        "hola gracias ayuda comer beber querer tener ir hacer hablar comprar dormir familia amigo escuela ciudad " +
        "voda chléb mléko dům ulice auto vlak nádraží obchod peníze jídlo práce čas den noc ahoj děkuji pomoc " +
        "jíst pít chtít mít jít dělat mluvit koupit spát rodina přítel škola město").split(" ").toSet()

    fun select(items: List<Candidate>, day: Long, random: Random = Random.Default,
               direction: String = "mixed", practice: Boolean = false,
               recent: Map<String,List<Result>> = emptyMap(),
               priority: Map<String,Int> = emptyMap(),
               previous: Set<String> = emptySet(),
               expressions: (String) -> List<String> = { emptyList() },
               eligible: (String) -> Boolean = { true }): List<String> {
        require(direction in directions)
        val unique = items.filter { direction == "mixed" || it.direction == direction }.distinctBy { it.id }
        fun queue(pool: List<Candidate>, limit: Int, first: Boolean): List<Candidate> {
            val known = pool.filter { it.progress != null && (practice || it.progress.due <= day) }
                .shuffled(random).sortedWith(compareBy({ -(priority[it.id] ?: 0) }, { it.progress!!.stage }, { it.progress!!.due }))
            if (practice) return known
            val level = Adaptive.target(pool.mapNotNull { it.progress?.stage },recent[pool.first().direction].orEmpty())
            val fresh = Adaptive.rank(pool.filter { it.progress==null }.shuffled(random),level,
                if (pool.first().id.startsWith("pack_")) emptySet() else everyday)
            if (pool.any { it.band!=null }) {
                // Older overdue mistakes and repeated confusions outrank variety.
                val (errors,reviews)=known.partition { (priority[it.id] ?: 0)>0 }
                val urgent=errors.sortedWith(compareBy<Candidate>(
                    { -(day-it.progress!!.due).coerceAtLeast(0) },
                    { -(priority[it.id] ?: 0) }, { it.id in previous }))
                val rotated=fresh.sortedBy { it.id in previous }
                val common=rotated.filter { it.band==2 }
                val extra=rotated.filter { it.band==1 }
                val n=if (limit==20) 7 else if (first) 4 else 3
                val slots=listOf(limit*2/5,n,limit/5,limit-limit*3/5-n)
                val selected=linkedSetOf<Candidate>()
                val reserved=mutableSetOf<String>()
                val review=reviews.sortedBy { it.id in previous }
                for ((i,group) in listOf(urgent,common,review,extra).withIndex()) {
                    var count=0
                    for (item in group) {
                        if (count==slots[i]) break
                        val keys=(expressions(item.id)+item.prompt).map(Adaptive::identity).filter(String::isNotBlank)
                        if (keys.any { it in reserved } || !eligible(item.id)) continue
                        reserved.addAll(keys)
                        selected.add(item)
                        count++
                    }
                }
                return selected.toList()+(urgent+review+rotated).filterNot { it in selected }
            }
            val dueSlots = limit * 4 / 5
            return known.take(dueSlots) + fresh.take(limit - dueSlots) + known.drop(dueSlots) + fresh.drop(limit - dueSlots)
        }
        val groups = unique.groupBy { it.direction }.values
        if (groups.isEmpty()) return emptyList()
        val queues = groups.shuffled(random).mapIndexed { i,g -> queue(g,20 / groups.size,i==0).iterator() }
        val prompts = mutableSetOf<String>()
        val entries = mutableSetOf<String>()
        val result = mutableListOf<String>()
        while (result.size < 20 && queues.any { it.hasNext() }) {
            for (items in queues) {
                while (items.hasNext() && result.size < 20) {
                    val next = items.next()
                    val prompt = if (next.prompt.isBlank()) next.id else Adaptive.identity(next.prompt)
                    val entry = next.id.replace(":cs-es:",":").replace(":es-cs:",":")
                    if (entry in entries || prompt in prompts || !eligible(next.id)) continue
                    val keys = expressions(next.id).map(Adaptive::identity).filter { it.isNotBlank() }
                    if (keys.any { it in prompts }) continue
                    entries.add(entry)
                    prompts.add(prompt)
                    prompts.addAll(keys)
                    result.add(next.id)
                    break
                }
            }
        }
        return if (queues.size == 1) result.shuffled(random) else result
    }

    fun choices(options: List<String>, correct: Int, random: Random = Random.Default): Pair<List<String>, Int> {
        val order = options.indices.shuffled(random)
        return order.map { options[it] } to order.indexOf(correct)
    }

    private val spaces = Regex("\\s+")
    private val marks = Regex("\\p{M}+")
    fun normalize(s: String) = Normalizer.normalize(s.trim().lowercase(Locale.ROOT).replace(spaces, " "), Normalizer.Form.NFC)
    private val punctuation = Regex("""[¡¿!?…。，、！？]+|(?<![0-9])[.,;:]+|[.,;:]+(?![0-9])""")
    fun match(s: String) = normalize(s.replace(punctuation, " "))
    fun fold(s: String) = normalize(s).split('ñ').joinToString("ñ") {
        Normalizer.normalize(it, Normalizer.Form.NFD).replace(marks, "")
    }

    private fun near(a: String, b: String): Boolean {
        if (a.count { it == 'ñ' } != b.count { it == 'ñ' }) return false
        if (fold(a) == fold(b)) return true
        if (maxOf(a.length, b.length) < 5 || kotlin.math.abs(a.length - b.length) > 1) return false
        val i = a.commonPrefixWith(b).length
        if (a.length != b.length) {
            val (long, short) = if (a.length > b.length) a to b else b to a
            return long.removeRange(i, i + 1) == short
        }
        if (a[i] == 'ñ' || b[i] == 'ñ') return false
        return a.substring(i + 1) == b.substring(i + 1) ||
            (i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] && a[i + 1] != 'ñ' &&
                a.substring(i + 2) == b.substring(i + 2))
    }

    private val articlesMap = mapOf("un" to "el", "una" to "la", "unos" to "los", "unas" to "las",
        "el" to "el", "la" to "la", "los" to "los", "las" to "las")
    fun grade(input: String, answers: List<String>, spanish: Boolean, articles: Map<String,String> = emptyMap()): Result {
        val value = match(input)
        if (value.isBlank()) return Result.WRONG
        val valid = answers.map(::match).toSet()
        if (value in valid) return Result.CORRECT
        val article = if (spanish) articlesMap[value.substringBefore(' ')] else null
        val bare = if (article != null) value.substringAfter(' ', "") else value
        if (article != null && bare in valid && bare in articles)
            return if (article == articles[bare]) Result.CORRECT else Result.PARTIAL
        val matches = valid.filter {
            val typed = if (article != null && it in articles) bare else value
            near(typed, it)
        }
        return if (matches.size == 1) Result.PARTIAL else Result.WRONG
    }
}
