package cz.spanelskaslovicka.app

import android.content.ContentValues
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.InputStream

data class Snapshot(val profile: JSONObject, val learning: JSONObject, val version: Int,
                    val created: Long?, val dictionary: String?)

class Backup(private val store: LearningStore) {
    private val columns = mapOf(
        "progress" to listOf("qid","mode","stage","due","last_day"),
        "active" to listOf("id","direction","mode","ids","position","results","practice"),
        "history" to listOf("id","qid","mode","result","day","practice","given")
    )
    private val idPattern = Regex("[0-9a-f]{24}|[a-z0-9_]+:(es-cs|cs-es):[a-zA-Z0-9_-]+")
    private val maxBytes = 32 * 1024 * 1024

    fun encode(): ByteArray {
        val content = JSONObject().put("created", System.currentTimeMillis())
            .put("dictionary", store.backupVersion).put("profile", store.profile())
            .put("learning", store.exportData()).toString()
        return JSONObject().put("version", 2).put("payload", content)
            .put("sha256", content.byteInputStream().sha256()).toString().toByteArray()
            .also { require(it.size <= maxBytes) }
    }

    private fun parse(text: String): JSONObject {
        val reader = JSONTokener(text)
        val obj = reader.nextValue() as JSONObject
        require(reader.nextClean() == '\u0000')
        return obj
    }

    fun read(input: InputStream): Snapshot {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16384)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            require(out.size() + n <= maxBytes)
            out.write(buf, 0, n)
        }
        val root = parse(out.toByteArray().decodeToString(throwOnInvalidSequence = true))
        val snapshot = when (root.get("version")) {
            1 -> {
                // Older exports had no preferences or reports. Keep any local ones.
                val profile = store.profile().put("name", root.get("name") as String)
                    .put("speechRegion","es-ES").put("speechSlow",false).put("speechAuto",false)
                val data = root.getJSONObject("learning")
                for (table in listOf("history","active")) {
                    val rows = data.getJSONArray(table)
                    for (i in 0 until rows.length()) rows.getJSONObject(i).put("practice", 0)
                }
                Snapshot(profile, data, 1, null, null)
            }
            2 -> {
                val text = root.get("payload") as String
                require(text.byteInputStream().sha256() == root.getString("sha256"))
                val data = parse(text)
                val version = data.get("dictionary") as String
                require(version.matches(Regex("[a-f0-9]{64}")))
                Snapshot(data.getJSONObject("profile"), data.getJSONObject("learning"), 2,
                    number(data, "created").also { require(it > 0) }, version)
            }
            else -> error("Neznámá verze zálohy")
        }
        validate(snapshot)
        return snapshot
    }

    private fun number(row: JSONObject, key: String): Long {
        val n = row.get(key)
        require(n is Int || n is Long)
        return (n as Number).toLong()
    }

    private fun validate(s: Snapshot) {
        val p = s.profile
        val imported = Packages.validate(p)
        val lex=store.lexicon.validate(p)
        val activeBooks = mutableMapOf<String,Book>()
        for (key in p.keys()) {
            if (key.startsWith("voice:")) {
                val language = key.substringAfter(':')
                val voices = imported.values.first { it.getJSONObject("language").getString("id")==language }
                    .getJSONObject("language").getJSONArray("voices")
                require((0 until voices.length()).any { p.get(key)==voices.getString(it) })
            }
            if (key=="source" || key.startsWith("last:")) {
                val source = p.get(key) as String
                if (source.startsWith("pack_")) {
                    val lang = imported.getValue(source).getJSONObject("language").getString("id")
                    require(key=="source" || key=="last:$lang")
                }
            }
        }
        require((p.get("name") as String).isNotBlank() && p.getString("mode") in Session.modes)
        for (m in Session.modes) require(p.getString(m) in Session.directions)
        if (p.has("speechRegion")) require(p.get("speechRegion") in listOf("es-ES","es-MX"))
        for (key in listOf("speechSlow","speechAuto")) if (p.has(key)) require(p.get(key) is Boolean)
        if (p.has("theme")) require(p.getString("theme") in listOf("system","light","dark"))
        if (p.has("direction")) require(p.getString("direction") in Session.directions)
        if (p.has("source")) require(p.get("source") is String && p.getString("source").matches(Regex("[a-z0-9_]+")))
        if (p.has("bookDirection")) require(p.getString("bookDirection") in listOf("cs-es","es-cs"))
        for (key in p.keys()) if (key.startsWith("lessons:")) {
            val lessons = p.getJSONArray(key)
            for (i in 0 until lessons.length()) require(lessons.get(i) is Int && lessons.getInt(i) >= 0)
        }
        val reports = p.getJSONArray("reports")
        for (i in 0 until reports.length()) {
            val report = reports.getJSONObject(i)
            require(idPattern.matches(report.getString("id")) && report.get("prompt") is String &&
                report.get("note") is String && report.get("answers") is JSONArray &&
                (!report.has("time") || report.get("time") is Number))
        }
        val sameDictionary = s.dictionary == store.backupVersion
        for ((table, fields) in columns) {
            val rows = s.learning.getJSONArray(table)
            require(rows.length() <= if (table == "active") 1 else 500000)
            val seen = hashSetOf<String>()
            for (i in 0 until rows.length()) {
                val r = rows.getJSONObject(i)
                if (table=="history" && !r.has("given")) r.put("given",JSONObject.NULL)
                require(fields.all { r.has(it) } && r.getString("mode") in Session.modes)
                if (table != "progress") require(number(r,"practice") in 0L..1L)
                if (table != "active") require(idPattern.matches(r.getString("qid")))
                when (table) {
                    "history" -> {
                        val id = number(r,"id")
                        require(id in 1 until Long.MAX_VALUE && seen.add(id.toString()))
                        val outcome = Result.valueOf(r.getString("result"))
                        if (!r.isNull("given")) {
                            require(r.get("given") is String && r.getString("given").length<=4096)
                            require(outcome==Result.WRONG || outcome==Result.PARTIAL)
                        }
                        number(r,"day")
                    }
                    "progress" -> {
                        require(seen.add(r.getString("qid") + r.getString("mode")))
                        require(number(r,"stage") in 0L..7L)
                        number(r,"due")
                        if (!r.isNull("last_day")) number(r,"last_day")
                    }
                    "active" -> {
                        val ids = JSONArray(r.get("ids") as String)
                        val results = JSONArray(r.get("results") as String)
                        val direction = r.getString("direction")
                        require(number(r,"id")==1L && direction in Session.directions && ids.length() in 1..20)
                        require(number(r,"position")==results.length().toLong() && results.length() <= ids.length())
                        for (j in 0 until ids.length()) {
                            val id = ids.getString(j)
                            require(idPattern.matches(id) && seen.add(id))
                            // A fresh installation does not yet know the restored catalog.
                            val key = id.substringBefore(':')
                            val q = if (key.startsWith("pack_")) {
                                activeBooks.getOrPut(key) { Book(key,imported.getValue(key),-1) }.lookup(id)
                            } else lex.revision(id)?.let { Question(id,it.prompt,it.answers,emptyList(),-1,it.direction) }
                                ?: store.lookup(id,false)?.takeUnless { store.lexicon.lex.revision(id)!=null }
                            if (q != null) require(direction == "mixed" || q.direction == direction)
                            else require(!sameDictionary || j < results.length())
                        }
                        for (j in 0 until results.length()) Result.valueOf(results.getString(j))
                    }
                }
            }
        }
    }

    fun recovery(): Snapshot? {
        val out = ByteArrayOutputStream()
        store.readableDatabase.rawQuery("SELECT data FROM recovery ORDER BY id", null).use { rows ->
            while (rows.moveToNext()) out.write(rows.getBlob(0))
        }
        return if (out.size()==0) null else read(out.toByteArray().inputStream())
    }

    fun restore(s: Snapshot): Int {
        validate(s)
        val db = store.writableDatabase
        db.beginTransaction()
        try {
            // Keep the rollback copy inside the transaction, below CursorWindow row limits.
            val safety = encode()
            db.delete("recovery", null, null)
            for (offset in safety.indices step 262144) {
                val part = safety.copyOfRange(offset, minOf(safety.size, offset+262144))
                db.execSQL("INSERT INTO recovery VALUES(?,?)", arrayOf(offset, part))
            }
            for ((table, fields) in columns) {
                db.delete(table, null, null)
                val rows = s.learning.getJSONArray(table)
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    val values = ContentValues()
                    for (key in fields) {
                        if (row.isNull(key)) values.putNull(key) else values.put(key, row.getString(key))
                    }
                    db.insertOrThrow(table, null, values)
                }
            }
            store.saveProfile(s.profile,restoring=true)
            val removed = store.reconcile()
            db.setTransactionSuccessful()
            return removed
        } finally {
            db.endTransaction()
            store.invalidateBooks()
        }
    }
}
