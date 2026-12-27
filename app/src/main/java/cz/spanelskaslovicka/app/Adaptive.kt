package cz.spanelskaslovicka.app

import kotlin.math.abs

// Only explicit cues. Unrecognised features are neutral, not negative evidence.
internal data class Grammar(val person: Int?, val tense: String?, val negative: Boolean) {
    fun penalty(other: Grammar): Int {
        fun mismatch(a: Any?, b: Any?) = if (a==null || a==b) 0 else if (b==null) 12 else 42
        return mismatch(person,other.person) + mismatch(tense,other.tense) +
            if (negative!=other.negative) 56 else 0
    }

    companion object {
        private val people = mapOf(
            "es" to "yo tú él/ella/usted nosotros/nosotras vosotros/vosotras ellos/ellas/ustedes",
            "cs" to "já ty on/ona/ono my vy oni/ony",
            "en" to "i you he/she/it we you they"
        ).mapValues { (_,text) -> text.split(' ').flatMapIndexed { i,s -> s.split('/').map { it to i%3 } }.toMap() }
        private val times = mapOf(
            "es" to listOf("estuve estuviste estuvo estuvimos estuvieron era eras eran tenía tenías tenían hice hizo fui fuiste fue fueron",
                "soy eres somos sois son estoy estás está estamos están tengo tienes tiene tenemos tienen",
                "seré serás será seremos serán estaré estarás estará estaremos estarán"),
            "cs" to listOf("byl byla byli byly bylo měl měla měli měly šel šla šli",
                "jsem jsi jsme jste jsou mám máš má máme mají",
                "budu budeš bude budeme budete budou"),
            "en" to listOf("was were did had went","am is are does","will shall")
        ).mapValues { (_,rows) -> rows.flatMapIndexed { i,row -> row.split(' ').map { it to i.toString() } }.toMap() }
        private val neg = mapOf("es" to setOf("no","nunca","jamás","tampoco"),
            "cs" to setOf("ne","nikdy","není","nejsem","nejsi","nejsme","nejste","nejsou","nemám","nemá","nechci","nebyl","nebyla","nebude"),
            "en" to setOf("no","not","never","cannot"))
        fun read(language: String, tokens: List<String>): Grammar {
            val person = people[language]?.get(tokens.firstOrNull())
            val forms = times[language]
            val tense = if (language=="cs" && tokens.any { forms?.get(it)=="0" }) "0"
                else tokens.firstNotNullOfOrNull { forms?.get(it) }
            val negative = tokens.any { it in neg[language].orEmpty() || (language=="en" && it.endsWith("n't")) }
            return Grammar(person,tense,negative)
        }
    }
}

internal object Adaptive {
    private val clauses = Regex("[,;:，；]|[.!?]\\s")
    private val joiners = setOf("protože","když","aby","pokud","který","že","aunque","porque","cuando","mientras","because","although","while","unless")
    private val quotes = Regex("[“”„«»\"]")
    fun identity(text: String) = Session.match(text.replace('’','\'').replace('‑','-').replace(quotes,""))

    fun target(stages: List<Int>, recent: List<Result>): Int {
        val exposure = (recent.size + stages.size).coerceAtMost(120)
        val success = (recent.sumOf { if (it==Result.CORRECT) 1.0 else if (it==Result.PARTIAL) 0.5 else 0.0 }+2)/(recent.size+4)
        val mastery = stages.average().takeIf { it.isFinite() } ?: 0.0
        // Five targets in the same units as rank(). Recompute in both directions.
        val score = (exposure/12.0 + mastery*2) * success
        return ((score + 2) / 4).toInt().coerceIn(0,4) * 4
    }

    // Document frequency in this training pool only, not a population frequency.
    fun rank(fresh: List<Candidate>, level: Int, everyday: Set<String>): List<Candidate> {
        val counts = hashMapOf<String,Int>()
        val tokens = fresh.map { item ->
            Session.match(item.prompt).split(' ').also { words ->
                for (word in words.distinct()) counts[word]=(counts[word] ?: 0)+1
            }
        }
        val costs = IntArray(fresh.size) { i ->
            val words = tokens[i]
            val common = words.count { (counts[it] ?: 0)>=3 }
            val complexity = clauses.findAll(fresh[i].prompt).take(3).count() + words.count { it in joiners }
            val difficulty = (words.size-1).coerceAtMost(18) + 2*complexity +
                if (words.size==1 && words.first() in everyday) 0 else 2
            val distance = abs(difficulty-level)
            distance*10 - 4*common/words.size
        }
        return fresh.indices.sortedBy { costs[it] }.map { fresh[it] }
    }
}
