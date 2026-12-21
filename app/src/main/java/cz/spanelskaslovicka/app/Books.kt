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

internal class Language(data: JSONObject) {
    val id = data.getString("id")
    val name = data.getString("name")
    val voices = data.getJSONArray("voices").strings()
    val sample = data.getString("sample")
    val theme = data.getString("theme")
    val adverb = data.optString("adverb","")
    val greeting = data.optString("greeting","Ahoj")
}

internal class Books(private val assets: AssetManager, imports: JSONArray = JSONArray()) {
    private fun read(file: String) = assets.open("books/$file").bufferedReader().use { it.readText() }
    private val catalog = JSONArray(read("index.json"))
    val titles = linkedMapOf("general" to "Obecný slovník")
    private val loaders = mutableMapOf<String, Lazy<Book>>()
    private val spanish = Language(JSONObject(read("spanish.json")))
    private val languages = mutableMapOf<String,Language>()
    private val licenses = mutableMapOf<String,String>()
    fun language(source: String) = languages[source] ?: spanish
    fun credits(source: String) = licenses[source].orEmpty()
    init {
        for (i in 0 until imports.length()) {
            val data = imports.getJSONObject(i)
            val key = data.getString("package_id")
            languages[key] = Language(data.getJSONObject("language")).let { if (it.id == spanish.id) spanish else it }
            val info = data.getJSONObject("license")
            licenses[key] = listOf("author","name","url").joinToString("\n") { info.getString(it) }
            loaders[key] = lazy { Book(key,data,-1) }
        }
        for (i in 0 until catalog.length()) {
            val entry = catalog.getJSONObject(i)
            val key = entry.getString("id")
            require(key.matches(Regex("[a-z0-9_]+")) && key !in titles)
            titles[key] = entry.getString("name")
            if (entry.has("credits")) licenses[key] = read(entry.getString("credits"))
            loaders[key] = lazy {
                val file = entry.getString("file")
                check(assets.open("books/$file").sha256() == entry.getString("sha256"))
                Book(key, JSONObject(read(file)), entry.optInt("extra",-1))
            }
        }
        for (i in 0 until imports.length()) {
            val data = imports.getJSONObject(i)
            titles[data.getString("package_id")] = data.getString("name")
        }
    }
    operator fun get(id: String) = loaders[id]?.value
    fun selected(profile: JSONObject) = get(profile.optString("source","general"))
}

internal class Book(val key: String, data: JSONObject, private val extra: Int) {
    private data class Word(val id: String, val lesson: Int, val text: String, val cs: List<String>)
    private val words = mutableListOf<Word>()
    private val rows = mutableMapOf<String, Word>()
    private val translations = mutableMapOf<Pair<String,String>, MutableSet<String>>()
    private val pool = mutableMapOf<String,List<String>>()
    val hasLessons = data.optString("kind",if (key=="fiesta_1") "book" else "phrases") == "book"
    private val legacy = key=="fiesta_1"
    private fun variants(text: String) = if (legacy) forms(text) else setOf(Session.match(text))
    val lessons = linkedMapOf<Int,String>()

    init {
        require(data.getString("package_id")==key && data.getInt("schema_version")==1)
        require(data.getJSONArray("language_pair").strings()==listOf(data.optJSONObject("language")?.getString("id") ?: "es","cs"))
        val groups = data.getJSONArray("lessons")
        for (i in 0 until groups.length()) {
            val group = groups.getJSONObject(i)
            val lesson = group.getInt("id")
            require(lesson !in lessons)
            lessons[lesson] = if (lesson == extra) "Nepřiřazená slovíčka" else "Lekce $lesson"
            val entries = group.getJSONArray("entries")
            for (j in 0 until entries.length()) {
                val e = entries.getJSONObject(j)
                val w = Word(e.getString("id"), lesson, e.getString(if (data.has("language")) "text" else "es"), e.getJSONArray("cs").strings())
                require(w.id.matches(Regex("[a-zA-Z0-9_-]+")) && w.text.isNotBlank() && w.cs.isNotEmpty())
                words.add(w)
                for (dir in listOf("es-cs","cs-es")) {
                    require(rows.put("$key:$dir:${w.id}",w) == null)
                    val reverse = dir == "cs-es"
                    val prompts = if (reverse) w.cs else listOf(w.text)
                    val answers = if (reverse) listOf(w.text) else w.cs
                    for (prompt in prompts) for (form in variants(prompt)) {
                        translations.getOrPut(dir to form) { linkedSetOf() }.addAll(answers)
                    }
                }
            }
        }
        pool["cs-es"] = words.map { it.text }.distinct()
        pool["es-cs"] = words.flatMap { it.cs }.distinct()
    }

    fun selection(p: JSONObject): Set<Int> {
        if (!hasLessons) return lessons.keys
        val array = p.optJSONArray("lessons:$key") ?: return lessons.keys.filter { it != extra }.toSet()
        return List(array.length()) { array.getInt(it) }.intersect(lessons.keys)
    }

    private fun prompt(w: Word, dir: String) = if (dir=="cs-es") w.cs.first() else w.text

    fun candidates(dir: String, selected: Set<Int>, progress: Map<String,Progress>) =
        words.filter { it.lesson in selected }.map {
            val id = "$key:$dir:${it.id}"
            Candidate(id,progress[id],dir,prompt(it,dir))
        }

    fun search(query: String): List<String> {
        val term = Session.fold(query)
        if (term.isBlank()) return emptyList()
        return words.asSequence().filter { w ->
            term in Session.fold(w.text) || w.cs.any { term in Session.fold(it) }
        }.map { it.text + " — " + it.cs.joinToString(", ") }.distinct().take(100).toList()
    }

    fun lesson(id: String) = if (!hasLessons) null else rows[id]?.let { lessons[it.lesson] }

    fun validateOptions() {
        val distinct = pool.mapValues { (_, values) -> values.mapTo(hashSetOf(),Session::match) }
        for ((key, answers) in translations) {
            val blocked = answers.mapTo(hashSetOf(), Session::match)
            val options = distinct.getValue(key.first)
            require(options.size - blocked.count { it in options } >= 2)
        }
    }

    fun lookup(id: String): Question? {
        val w = rows[id] ?: return null
        val dir = id.split(':')[1]
        val prompt = prompt(w,dir)
        val correct = if (dir=="cs-es") w.text else w.cs.first()
        val accepted = linkedSetOf(correct)
        for (form in variants(prompt)) accepted.addAll(translations.getValue(dir to form))
        val blocked = accepted.flatMapTo(mutableSetOf(),::variants)
        val options = mutableListOf(correct)
        for (option in pool.getValue(dir).shuffled()) {
            val keys = variants(option)
            if (keys.any { it in blocked }) continue
            options.add(option)
            blocked.addAll(keys)
            if (options.size == 3) break
        }
        val (choices,index) = Session.choices(options,0)
        return Question(id,prompt,accepted.toList(),choices,index,dir)
    }
}
