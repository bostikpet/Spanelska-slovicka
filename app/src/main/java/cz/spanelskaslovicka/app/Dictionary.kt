package cz.spanelskaslovicka.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

internal fun InputStream.sha256(): String = use { input ->
    val hash = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(32768)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        hash.update(buffer, 0, n)
    }
    hash.digest().joinToString("") { "%02x".format(it) }
}

class Dictionary(private val context: Context, private val profile: () -> org.json.JSONObject = { org.json.JSONObject() }) {
    val version = context.assets.open("SHA256SUMS").bufferedReader().use { it.readLine().substringBefore(' ') }
        .also { require(it.matches(Regex("[a-f0-9]{64}"))) }
    private val file = File(context.filesDir, "dictionary-$version.sqlite")
    private val database = lazy {
        if (!file.isFile || file.inputStream().sha256() != version) {
            val tmp = File.createTempFile("dictionary-", ".tmp", context.filesDir)
            try {
                context.assets.open("slovicka.sqlite").use { src ->
                    tmp.outputStream().use { out -> src.copyTo(out); out.fd.sync() }
                }
                check(tmp.inputStream().sha256() == version)
                open(tmp).use { db ->
                    db.rawQuery("PRAGMA integrity_check", null).use { check(it.moveToFirst() && it.getString(0) == "ok") }
                    db.rawQuery("SELECT count(DISTINCT es) FROM vocabulary", null).use { check(it.moveToFirst() && it.getInt(0) >= 10000) }
                }
                check(tmp.renameTo(file))
            } finally { tmp.delete() }
        }
        open(file)
    }
    private fun open(path: File) = SQLiteDatabase.openDatabase(path.path, null, SQLiteDatabase.OPEN_READONLY)
    val db get() = database.value
    fun close() { if (database.isInitialized()) db.close() }

    private data class Entry(val display: String, val words: List<String>, val folded: List<String>)
    private val base by lazy {
        val tags=mutableMapOf<String,List<String>>()
        fun pos(raw:String?) = tags.getOrPut(raw ?: "[]") {
            val list=org.json.JSONArray(raw ?: "[]")
            List(list.length()) { list.getString(it) }
        }
        val result=mutableListOf<Term>()
        db.rawQuery("SELECT es,cs,es_pos,cs_pos,article FROM vocabulary ORDER BY id",null).use { c ->
            while(c.moveToNext()) result.add(Term(c.getString(0),c.getString(1),pos(c.getString(2)),
                pos(c.getString(3)),c.getString(4).orEmpty()))
        }
        result
    }
    private val archive by lazy {
        context.assets.open("lex-archive.txt").bufferedReader().use { it.readLines().toSet() }
    }
    private val reduction by lazy {
        context.assets.open("lex-r6.txt").bufferedReader().use { it.readLines().toSet() }
    }
    private var current: Lex? = null
    private var entries: List<Entry>? = null
    internal fun validate(p: org.json.JSONObject): Lex {
        val result=Packages.lex(p,base,version,archive,reduction)
        require(result.terms.map { it.es }.distinct().size>=8000)
        db.rawQuery("SELECT id FROM questions",null).use { c ->
            while (c.moveToNext()) require(c.getString(0) !in result.revised)
        }
        return result
    }
    internal val lex get() = current ?: validate(profile()).also { current=it }
    internal fun invalidate() { current=null; entries=null }
    private val index get() = entries ?: lex.terms.map { t ->
        val words=listOf(t.es,t.cs)
        Entry((t.article+" "+t.es).trim()+" — "+t.cs,words.map(Session::normalize),words.map(Session::fold))
    }.also { entries=it }
    fun search(term: String): List<String> {
        val value = Session.normalize(term)
        val folded = Session.fold(value)
        if (folded.isBlank()) return emptyList()
        return index.filter { it.folded.any { word -> folded in word } }.sortedBy {
            when {
                value in it.words -> 0
                folded in it.folded -> 1
                it.folded.any { word -> word.startsWith(folded) } -> 2
                else -> 3
            }
        }.take(100).map { it.display }
    }
}
