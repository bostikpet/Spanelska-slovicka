package cz.spanelskaslovicka.app

import java.security.MessageDigest

internal data class Term(val es: String, val cs: String, val esPos: List<String>,
                         val csPos: List<String>, val article: String = "")
internal data class Revision(val id: String, val direction: String, val prompt: String,
                             val answers: List<String>)

// Original data stays read-only. Only a changed answer set gets a distinct learning key.
internal class Lex(base: List<Term>, changes: Map<Pair<String,String>,String> = emptyMap(),
                   val frequency: Map<String,Int> = emptyMap()) {
    private val editorial = mapOf(
        ("averiguar" to "hádat") to "vypátrat",
        ("gimotear" to "stěžovat si") to "kňourat",
        ("quejarse" to "stěžovat") to "stěžovat si",
        ("espectrómetro de masas" to "hmotnostní spektrometrie") to "hmotnostní spektrometr",
        ("monopatín" to "koloběžka") to "skateboard",
        ("vejación" to "otravování") to "ponižování",
        ("vejación" to "otrava") to "příkoří"
    )
    // Retire only the incorrect sense from new sessions. The asset remains an archive.
    private val retired = setOf("hierba mora" to "černohlávek obecný", "cagar" to "dělat",
        "semitismo" to "semitism", "runa" to "runy", "repollo" to "kapusta",
        "sur" to "poledne", "profeta" to "prorokyně", "séptimo" to "sedmá")
    private val nouns = setOf("idiota","agente","bastardo","asesino","destruidor","cenozoico",
        "ansiolítico","fumador","fumadora","espectrómetro de masas","monopatín","vejación","haya")
    private fun edit(t: Term): Term {
        val cs = editorial[t.es to t.cs] ?: t.cs
        val es = when (t.es to cs) {
            "fumador" to "kuřačka" -> "fumadora"
            "destruidor" to "ničitelka" -> "destructora"
            "destruidor" to "ničitel" -> "destructor"
            "argemone" to "mák polní" -> "amapola silvestre"
            else -> t.es
        }
        val tag = when {
            es in nouns || es=="destructor" || es=="destructora" -> "n"
            es in setOf("averiguar","gimotear","quejarse","bebe") -> "v"
            (es=="presente" && cs=="přítomný") || (es=="fiscal" && cs=="daňový") ||
                es=="bueno" -> "adj"
            es=="que" && cs=="který" -> "pronoun"
            else -> null
        }
        val tags = tag?.let { listOf(it) }
        return t.copy(es=es,cs=cs,esPos=tags ?: t.esPos,csPos=tags ?: t.csPos,
            article=if (es=="haya" && cs=="buk") "el" else t.article)
    }

    val terms: List<Term>
    val revised = linkedMapOf<String,Revision>()
    val affected = hashSetOf<Pair<String,String>>()
    private val reverseBands = hashMapOf<String,Int>()
    init {
        val remaining = changes.keys.toMutableSet()
        val pairs = hashSetOf<Pair<String,String>>()
        terms = base.mapNotNull { old ->
            if ((old.es to old.cs) in retired) {
                affected.add("es-cs" to old.es)
                affected.add("cs-es" to old.cs)
                return@mapNotNull null
            }
            val t = edit(old)
            val key = t.es to t.cs
            val updated = if (remaining.remove(key)) t.copy(cs=changes.getValue(key),csPos=emptyList()) else t
            require(pairs.add(updated.es to updated.cs))
            if (old.es!=updated.es || old.cs!=updated.cs) {
                for (v in listOf(old,updated)) {
                    affected.add("es-cs" to v.es)
                    affected.add("cs-es" to v.cs)
                }
            }
            frequency[updated.es]?.let { band ->
                reverseBands[updated.cs] = maxOf(band,reverseBands[updated.cs] ?: 0)
            }
            updated
        }
        require(remaining.isEmpty())
        val words = terms.mapTo(hashSetOf()) { it.es }
        if (frequency.isNotEmpty()) require(frequency.keys.all { it in words } &&
            frequency.size*10 >= words.size*9 && frequency.values.all { it in 1..2 })
        val groups = linkedMapOf<Pair<String,String>,MutableList<String>>()
        for (t in terms) for (dir in listOf("es-cs","cs-es")) {
            val key=dir to if (dir=="es-cs") t.es else t.cs
            if (key in affected) groups.getOrPut(key) { mutableListOf() }.add(if (dir=="es-cs") t.cs else t.es)
        }
        for ((key,values) in groups) {
            val (dir,prompt)=key
            val answers=values.sorted()
            val identity=(listOf("lex1",dir,prompt)+answers).joinToString("\u0000")
            val id=if (dir=="cs-es" && prompt=="vypátrat" && answers==listOf("averiguar"))
                "9915ba1b54f43d5d32da95c9"
            else MessageDigest.getInstance("SHA-256").digest(identity.toByteArray()).take(12)
                .joinToString("") { "%02x".format(it) }
            require(revised.put(id,Revision(id,dir,prompt,answers))==null)
        }
    }

    fun band(direction: String, prompt: String) =
        if (direction=="es-cs") frequency[prompt] else reverseBands[prompt]
}
