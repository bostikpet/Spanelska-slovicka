package cz.spanelskaslovicka.app

import android.content.res.AssetManager
import org.json.JSONArray
import org.json.JSONObject

private fun JSONArray.strings() = List(length()) { getString(it) }
private val notes = Regex("""\([^)]*\)|\s*\+\s*inf\.?$|\s+\b[fm]\.$""")
private val article = Regex("^(el|la|los|las) +")
private val punctuation = "¡!¿?.".toCharArray()

// Keep the full printed form for feedback. Short forms are only used for matching.
internal fun forms(word: String): Set<String> {
    val full = Session.normalize(word)
    val plain = Session.normalize(full.replace(notes, "")).trim(*punctuation)
    val expanded = full.replace("(se)", "se").replace("(pre)", "pre")
    val variants = when (full) {
        "varios, varias", "los correos, oficina de correos", "el carácter, caracteres" -> full.split(", ")
        "en (por) todas partes" -> listOf("por todas partes")
        else -> emptyList()
    }
    return (listOf(full, plain, expanded) + variants).flatMap { listOf(it, it.replace(article,"")) }
        .filter { it.isNotBlank() }.toSet()
}

internal class Books(private val assets: AssetManager) {
    private fun read(file: String) = assets.open("books/$file").bufferedReader().use { it.readText() }
    private val catalog = JSONArray(read("index.json"))
    val titles = linkedMapOf("general" to "Obecný slovník")
    private val loaders = mutableMapOf<String, Lazy<Book>>()
    init {
        for (i in 0 until catalog.length()) {
            val entry = catalog.getJSONObject(i)
            val key = entry.getString("id")
            require(key.matches(Regex("[a-z0-9_]+")) && key !in titles)
            titles[key] = entry.getString("name")
            loaders[key] = lazy {
                val file = entry.getString("file")
                check(assets.open("books/$file").sha256() == entry.getString("sha256"))
                Book(key, JSONObject(read(file)), entry.optInt("extra",-1))
            }
        }
    }
    operator fun get(id: String) = loaders[id]?.value
    fun selected(profile: JSONObject) = get(profile.optString("source","general"))
}

internal class Book(val key: String, data: JSONObject, private val extra: Int) {
    private data class Word(val id: String, val lesson: Int, val es: String, val cs: List<String>)
    private val words = mutableListOf<Word>()
    private val rows = mutableMapOf<String, Word>()
    private val translations = mutableMapOf<Pair<String,String>, MutableSet<String>>()
    private val pool = mutableMapOf<String,List<String>>()
    val lessons = linkedMapOf<Int,String>()

    init {
        require(data.getString("package_id")==key && data.getInt("schema_version")==1)
        require(data.getJSONArray("language_pair").strings()==listOf("es","cs"))
        val groups = data.getJSONArray("lessons")
        for (i in 0 until groups.length()) {
            val group = groups.getJSONObject(i)
            val lesson = group.getInt("id")
            require(lesson !in lessons)
            lessons[lesson] = if (lesson == extra) "Nepřiřazená slovíčka" else "Lekce $lesson"
            val entries = group.getJSONArray("entries")
            for (j in 0 until entries.length()) {
                val e = entries.getJSONObject(j)
                val w = Word(e.getString("id"), lesson, e.getString("es"), e.getJSONArray("cs").strings())
                require(w.id.matches(Regex("[a-zA-Z0-9_-]+")) && w.es.isNotBlank() && w.cs.isNotEmpty())
                words.add(w)
                for (dir in listOf("es-cs","cs-es")) {
                    require(rows.put("$key:$dir:${w.id}",w) == null)
                    val spanish = dir == "cs-es"
                    val prompts = if (spanish) w.cs else listOf(w.es)
                    val answers = if (spanish) listOf(w.es) else w.cs
                    for (prompt in prompts) for (form in forms(prompt)) {
                        translations.getOrPut(dir to form) { linkedSetOf() }.addAll(answers)
                    }
                }
            }
        }
        pool["cs-es"] = words.map { it.es }.distinct()
        pool["es-cs"] = words.flatMap { it.cs }.distinct()
    }

    fun selection(p: JSONObject): Set<Int> {
        val array = p.optJSONArray("lessons:$key") ?: return lessons.keys.filter { it != extra }.toSet()
        return List(array.length()) { array.getInt(it) }.intersect(lessons.keys)
    }

    private fun prompt(w: Word, dir: String) = if (dir=="cs-es") w.cs.first() else w.es

    fun candidates(dir: String, selected: Set<Int>, progress: Map<String,Progress>) =
        words.filter { it.lesson in selected }.map {
            val id = "$key:$dir:${it.id}"
            Candidate(id,progress[id],dir,prompt(it,dir))
        }

    fun search(query: String): List<String> {
        val term = Session.fold(query)
        if (term.isBlank()) return emptyList()
        return words.asSequence().filter { w ->
            term in Session.fold(w.es) || w.cs.any { term in Session.fold(it) }
        }.map { it.es + " — " + it.cs.joinToString(", ") }.distinct().take(100).toList()
    }

    fun lesson(id: String) = rows[id]?.let { lessons[it.lesson] }

    fun lookup(id: String): Question? {
        val w = rows[id] ?: return null
        val dir = id.split(':')[1]
        val prompt = prompt(w,dir)
        val correct = if (dir=="cs-es") w.es else w.cs.first()
        val accepted = linkedSetOf(correct)
        for (form in forms(prompt)) accepted.addAll(translations.getValue(dir to form))
        val blocked = accepted.flatMapTo(mutableSetOf(),::forms)
        val options = mutableListOf(correct)
        for (option in pool.getValue(dir).shuffled()) {
            val keys = forms(option)
            if (keys.any { it in blocked }) continue
            options.add(option)
            blocked.addAll(keys)
            if (options.size == 3) break
        }
        val (choices,index) = Session.choices(options,0)
        return Question(id,prompt,accepted.toList(),choices,index,dir)
    }
}
