package cz.spanelskaslovicka.app

import kotlin.math.abs

/** One immutable-data index per language and answer direction. No inference of new translations. */
internal class Distractors(private val language: String) {
    private val tags = hashMapOf<String,MutableSet<String>>()
    // A polysemous answer can have a different role for each prompt.
    private val roles = hashMapOf<Triple<String,String,String>,MutableSet<String>>()
    // A source-language hint only influences ranking and never excludes a translation.
    private val probable = hashMapOf<String,MutableSet<String>>()
    private val promptHint = hashMapOf<Pair<String,String>,String>()
    private val hintTypes = setOf("n","adj","v","adv","ordinalAdjective")
    private val byPrompt = hashMapOf<String,MutableSet<String>>()
    private val byAnswer = hashMapOf<String,MutableSet<String>>()
    private val sources = hashMapOf<String,MutableMap<String,Entry>>()
    private val buckets = hashMapOf<String,Map<Int,List<Entry>>>()
    private val command = when (language) {
        "cs" -> Regex("^(?:ne)?(?:[a-záčďéěíňóřšťúůýž]+(?:ej|uj|něte|ujte|ejte|ni)|pojď|běž|věř|dej|buď|řekni|piš|čti|polib|vezmi|stůj|slyš|ukaž|drž|mluv|jdi|sedni|čekej|zavři|otevři|pomoz)(?=\\s|$)")
        "es" -> Regex("^(?:[a-záéíóúñ]+(?:me|nos|te|lo|la)|ven|ve|haz|sé|mira|oye|ten|di|dime|sal|pon|vamos)(?=\\s|$)")
        "en" -> Regex("^(?:please|go|come|give|listen|look|tell|stop|wait|help|take|let|do|don't|believe)(?=\\s|$)")
        else -> null
    }
    private val functionWords = when(language) {
        "cs" -> setOf("mi","mě","si","se","ti","ho","to","je","jsem","jsi","jsme","v","na","do","z","s")
        "es" -> setOf("el","la","los","las","un","una","se","me","te","lo","le","de","a","en","es","hay")
        "en" -> setOf("a","an","the","i","you","he","she","we","it","to","is","are","my","me","do")
        else -> emptySet()
    }
    private fun key(value: String): String {
        val normalized = Session.match(value)
        return if (language=="es") normalized.replace(article,"") else normalized
    }
    private val article = Regex("^(?:el|la|los|las|un|una|unos|unas) +")
    // A weak cue for untagged Czech answers only, never a hard exclusion.
    private fun shape(word: String) = when {
        language!="cs" || ' ' in word -> ""
        word.endsWith("ý") || word.endsWith("ící") -> "adj"
        word.endsWith("ovat") || word.endsWith("nout") || word.endsWith("it") -> "v"
        word.endsWith("ně") || word.endsWith("icky") -> "adv"
        word.endsWith("ost") || word.endsWith("ení") || word.endsWith("ání") -> "n"
        else -> ""
    }
    private inner class Entry(val text: String, val id: String) {
        val hint=shape(id)
        val pos get() = tags[id].orEmpty()
        var lesson: Int? = null
        val tokens = Session.match(text).split(' ')
        val size = text.trim().length
        val grammar = Grammar.read(language,tokens)
        val type = when {
            text.any { it in "¿?？؟" } -> 1
            command?.containsMatchIn(id)==true -> 2
            text.any { it in "¡!！" } -> 3
            text.lastOrNull() in listOf('.','。','…') -> 4
            else -> 0
        }
        val pattern = tokens.map { if(it in functionWords) it else "_" }
        val ending get() = when (language) {
            "es" -> if (id.endsWith("ar") || id.endsWith("er") || id.endsWith("ir")) "inf" else ""
            "cs" -> if (id.endsWith("t") && "v" in pos) "inf" else ""
            else -> ""
        }
    }

    fun link(prompt: String, answer: String) {
        connect(Session.match(prompt),key(answer))
    }

    private fun connect(p: String, id: String) {
        if (id.isBlank() || p.isBlank()) return
        byPrompt.getOrPut(p) { hashSetOf() }.add(id)
        byAnswer.getOrPut(id) { hashSetOf() }.add(p)
    }

    fun add(source: String, prompt: String, answer: String, pos: Collection<String> = emptyList(), lesson: Int? = null, sourcePos: Collection<String> = emptyList()) {
        val id = key(answer)
        if (id.isBlank()) return
        connect(Session.match(prompt),id)
        if (source=="general" && language=="cs" && pos.isEmpty()) {
            val hint=sourcePos.singleOrNull()
            if (hint!=null && hint in hintTypes) {
                probable.getOrPut(id) { hashSetOf() }.add(hint)
                promptHint[Session.match(prompt) to id]=hint
            }
        }
        buckets.remove(source)
        val entry = sources.getOrPut(source) { linkedMapOf() }.getOrPut(id) { Entry(answer,id) }
        if (pos.isNotEmpty()) {
            tags.getOrPut(id) { hashSetOf() }.addAll(pos)
            roles.getOrPut(Triple(source,Session.match(prompt),id)) { hashSetOf() }.addAll(pos)
        }
        if (lesson != null) entry.lesson = lesson
    }

    private fun score(a: Entry, b: Entry, targetPos: Set<String>, preferred: Set<String>): Int {
        val n = a.tokens.size
        val gap = abs(n-b.tokens.size)
        val length = abs(a.size-b.size)
        // Never stretch a word into a clause or pair a short sentence with a paragraph.
        if (gap > maxOf(1,n/3) || length > maxOf(4,minOf(a.size,b.size)*2/3)) return Int.MAX_VALUE
        val kind = when {
            a.type==b.type -> 0
            a.type==1 || b.type==1 -> 3
            a.type==0 || b.type==0 -> 2
            else -> 1
        }
        val pos = when {
            targetPos.isEmpty() || b.pos.any { it in targetPos } -> 0
            b.pos.isEmpty() -> 1
            else -> 2
        }
        // An unknown tag can still match. A known incompatible part of speech cannot.
        if (pos==2 || ("cardinal" in targetPos && "cardinal" !in b.pos)) return Int.MAX_VALUE
        val tier = when {
            kind==0 && pos==0 && gap==0 && length<=maxOf(2,a.size/4) -> 0
            kind==0 && pos<=1 && gap<=1 -> 1
            kind<=1 && pos<=1 -> 2
            else -> 3
        }
        var cost = tier*1000 + kind*100 + pos*80 + gap*48 + length*100/maxOf(a.size,4)
        if (targetPos.isEmpty() && a.hint.isNotEmpty() && a.hint !in b.pos && a.hint!=b.hint) cost+=180
        if (b.pos.isEmpty() && b.hint.isNotEmpty() && b.hint !in targetPos && b.hint!=a.hint) cost+=180
        if (a.ending.isNotEmpty() && a.ending!=b.ending) cost += 75
        if (a.pattern==b.pattern) cost -= 24
        if (a.lesson!=null && a.lesson==b.lesson) cost -= 12
        if (n>1 && a.tokens.any { it in b.tokens }) cost -= 15
        if (a.id.length>=2 && b.id.regionMatches(b.id.length-2,a.id,a.id.length-2,2)) cost -= 5
        if (preferred.isNotEmpty()) {
            val other=b.pos.ifEmpty { probable[b.id].orEmpty() }
            if (other.isEmpty()) cost+=220
            else if (other.none { it in preferred }) cost+=1600
        }
        return cost + a.grammar.penalty(b.grammar)
    }

    // Ambiguous in a bare prompt. Never promote even a repeated confusion to a wrong button.
    private val ambiguous = when (language) {
        "es" -> mapOf("vytáhnout" to "remover", "spojit" to "soldar", "zahrnout" to "agregar", "hnusný" to "malvado",
            "zranit" to "apuñalar", "dezinfikovat" to "esterilizar")
        "cs" -> mapOf("mobiliario" to "inventář", "verdaderamente" to "upřímně",
            "exhortar" to "požádat", "observar" to "detekovat")
        else -> emptyMap()
    }

    // Constrain the reviewed senses, not other meanings of the same words.
    private val peers = when (language) {
        "cs" -> mapOf(
            "tirar la toalla" to setOf("hrát si s ohněm","být jedno ucho","brát v úvahu","jít do důchodu"),
            "vosotros" to setOf("já","ty","on","ona","my","oni","ony"),
            "plebeyo" to peopleCs, "isleño" to peopleCs,
            "ergo" to setOf("ale","nebo","protože","přesto","také","jinak"),
            "ji" to setOf("fí","pí","psí","tau","alfa","beta","gama"),
            "dramaturgo" to peopleCs, "bromista" to peopleCs,
            "sexualidad" to abstractCs, "ilegalidad" to abstractCs)
        "es" -> mapOf(
            "kdy" to setOf("dónde","cómo","adonde","nunca","siempre"),
            "sportovní souprava" to setOf("chaleco","camisa","abrigo","vestido","chaqueta","sombrero"),
            "na" to setOf("sin","tras","desde","entre"),
            "třetí" to setOf("cuarto","quinto","sexto","séptimo","octavo","noveno","décimo"),
            "intelektuál" to setOf("historiador","novelista","periodista","arquitecto",
            "escritor","profesor","compositor","activista","violinista"))
        else -> emptyMap()
    }

    private companion object {
        val peopleCs = setOf("komisař","historik","herec","učitel","novinář","houslista","spisovatel",
            "architekt","klavírista","hudebník","pianista","profesor","dramatik","skladatel","básník")
        val abstractCs = setOf("identita","realita","aktivita","autorita","kapacita","intenzita",
            "stabilita","kriminalita","sexualita","ilegalita","duplicita","nervozita","kvalita")
    }

    /** Order is stable. Session.choices separately randomizes the button positions. */
    fun select(source: String, prompt: String, correct: String, accepted: Collection<String>, confusion: String? = null): List<String> {
        val pool = sources[source] ?: return emptyList()
        val target = pool[key(correct)]?.takeIf { it.text==correct } ?: Entry(correct,key(correct))
        val targetPos = roles[Triple(source,Session.match(prompt),target.id)] ?: target.pos
        val preferred = if (targetPos.isEmpty() && source=="general")
            setOfNotNull(promptHint[Session.match(prompt) to target.id]) else targetPos
        val blocked = accepted.mapTo(hashSetOf(),::key)
        blocked.add(target.id)
        val general = source=="general"
        val promptKey = Session.match(prompt)
        val cohort = if (general) peers[promptKey] else null
        if (general) {
            ambiguous[promptKey]?.let { blocked.add(key(it)) }
            // Valid medical synonym, but too obscure as a distractor.
            if (language=="cs") blocked.add("příjice")
        }
        if (language=="cs" && source=="general" && target.id in listOf("batata","batáta")) {
            blocked.add("batata")
            blocked.add("batáta")
        }
        blocked.addAll(byPrompt[Session.match(prompt)].orEmpty())
        fun excludeRelated(id: String) {
            for (p in byAnswer[id].orEmpty()) blocked.addAll(byPrompt[p].orEmpty())
        }
        blocked.toList().forEach(::excludeRelated)
        val groups = buckets.getOrPut(source) { pool.values.sortedBy { it.size }.groupBy { it.tokens.size } }
        val count = target.tokens.size
        val radius = maxOf(1,count/3)
        val confused = confusion?.let(::key)
        val result = mutableListOf(correct)
        repeat(2) {
            var best: Entry? = null
            var bestCost = Int.MAX_VALUE
            for (distance in 0..radius) {
                for (n in if (distance==0) listOf(count) else listOf(count-distance,count+distance)) {
                    for (candidate in groups[n].orEmpty()) {
                        if (candidate.size > target.size + maxOf(4,target.size*2/3)) break
                        if (candidate.id in blocked || (cohort!=null && candidate.id !in cohort)) continue
                        val base = score(target,candidate,targetPos,preferred)
                        val cost = if (candidate.id==confused && base<2000) base-65 else base
                        if (cost < bestCost || (cost==bestCost && cost!=Int.MAX_VALUE &&
                            (candidate.id.hashCode() xor prompt.hashCode()) < (best!!.id.hashCode() xor prompt.hashCode()))) {
                            best = candidate
                            bestCost = cost
                        }
                    }
                }
                if (bestCost < 500) break
            }
            val winner = best ?: return emptyList()
            result.add(winner.text)
            blocked.add(winner.id)
            excludeRelated(winner.id)
        }
        return result
    }
}
