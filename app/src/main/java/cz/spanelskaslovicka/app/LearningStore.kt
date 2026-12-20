package cz.spanelskaslovicka.app

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import org.json.JSONArray

data class Question(val id: String, val prompt: String, val answers: List<String>, val options: List<String>, val correctIndex: Int)
data class ActiveTest(val direction: String, val mode: String, val ids: List<String>, val position: Int, val results: List<String>)
class LearningStore(context: Context) : SQLiteOpenHelper(context, "learning.sqlite", null, 1) {
    private val app = context.applicationContext
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE progress(qid TEXT NOT NULL, mode TEXT NOT NULL, stage INTEGER NOT NULL, due INTEGER NOT NULL, last_day INTEGER, PRIMARY KEY(qid,mode))")
        db.execSQL("CREATE TABLE active(id INTEGER PRIMARY KEY CHECK(id=1), direction TEXT NOT NULL, mode TEXT NOT NULL, ids TEXT NOT NULL, position INTEGER NOT NULL, results TEXT NOT NULL)")
        db.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, qid TEXT NOT NULL, mode TEXT NOT NULL, result TEXT NOT NULL, day INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) { error("Missing migration $oldVersion to $newVersion") }
    private val dictionary by lazy {
        val file = File(app.filesDir,"dictionary-v1.sqlite")
        if (!file.exists()) {
            val tmp = File(app.filesDir,"dictionary-v1.tmp")
            app.assets.open("slovicka.sqlite").use { src -> tmp.outputStream().use { src.copyTo(it) } }
            check(tmp.renameTo(file))
        }
        SQLiteDatabase.openDatabase(file.path,null,SQLiteDatabase.OPEN_READONLY)
    }
    private fun strings(s: String): List<String> = JSONArray(s).let { a -> List(a.length()) { a.getString(it) } }
    fun question(id: String): Question = dictionary.rawQuery("SELECT id,prompt,answers,options,correct_index FROM questions WHERE id=?",arrayOf(id)).use { c ->
        check(c.moveToFirst()); Question(c.getString(0),c.getString(1),strings(c.getString(2)),strings(c.getString(3)),c.getInt(4))
    }
    fun articles(answers: List<String>): Map<String,String> = answers.mapNotNull { answer ->
        dictionary.rawQuery("SELECT DISTINCT article FROM vocabulary WHERE es=? AND article IN ('el','la')",arrayOf(answer)).use { c ->
            if(c.count==1 && c.moveToFirst()) Session.normalize(answer) to c.getString(0) else null
        }
    }.toMap()
    fun active(): ActiveTest? = readableDatabase.rawQuery("SELECT direction,mode,ids,position,results FROM active WHERE id=1",null).use { c ->
        if (!c.moveToFirst()) null else ActiveTest(c.getString(0),c.getString(1),strings(c.getString(2)),c.getInt(3),strings(c.getString(4)))
    }
    fun start(direction: String, mode: String, day: Long): ActiveTest? {
        require(direction in setOf("es-cs","cs-es") && mode in setOf("choice","write"))
        check(active()==null)
        val progress = mutableMapOf<String,Progress>()
        readableDatabase.rawQuery("SELECT qid,stage,due,last_day FROM progress WHERE mode=?",arrayOf(mode)).use { c ->
            while(c.moveToNext()) progress[c.getString(0)] = Progress(c.getInt(1),c.getLong(2),if(c.isNull(3)) null else c.getLong(3))
        }
        val candidates = mutableListOf<Candidate>()
        dictionary.rawQuery("SELECT id FROM questions WHERE direction=?",arrayOf(direction)).use { c -> while(c.moveToNext()) candidates.add(Candidate(c.getString(0),progress[c.getString(0)])) }
        val ids = Session.select(candidates,day)
        if(ids.isEmpty()) return null
        writableDatabase.execSQL("INSERT INTO active VALUES(1,?,?,?,?,?)",arrayOf(direction,mode,JSONArray(ids).toString(),0,"[]"))
        return active()
    }
    fun answer(expectedPosition: Int, result: Result, day: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val a = checkNotNull(active()); check(a.position==expectedPosition && a.position<a.ids.size)
            val id = a.ids[a.position]
            val p = db.rawQuery("SELECT stage,due,last_day FROM progress WHERE qid=? AND mode=?",arrayOf(id,a.mode)).use { c -> if(c.moveToFirst()) Progress(c.getInt(0),c.getLong(1),if(c.isNull(2)) null else c.getLong(2)) else Progress() }
            val next = Review.update(p,result,day)
            db.execSQL("INSERT OR REPLACE INTO progress VALUES(?,?,?,?,?)",arrayOf(id,a.mode,next.stage,next.due,next.lastAdvance))
            db.execSQL("INSERT INTO history(qid,mode,result,day) VALUES(?,?,?,?)",arrayOf(id,a.mode,result.name,day))
            db.execSQL("UPDATE active SET position=?,results=? WHERE id=1",arrayOf(a.position+1,JSONArray(a.results+result.name).toString()))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    fun search(term: String): List<String> {
        if(term.isBlank()) return emptyList()
        val needle = term.trim().lowercase(java.util.Locale.ROOT)
        return dictionary.rawQuery("SELECT es,cs,article FROM vocabulary WHERE instr(lower(es),?)>0 OR instr(lower(cs),?)>0 ORDER BY CASE WHEN lower(es)=? OR lower(cs)=? THEN 0 ELSE 1 END, es,cs LIMIT 100",arrayOf(needle,needle,needle,needle)).use { c ->
            val rows = mutableListOf<String>()
            while(c.moveToNext()) rows.add(listOfNotNull(c.getString(2)?.takeIf { it.isNotBlank() },c.getString(0)).joinToString(" ")+" — "+c.getString(1))
            rows
        }
    }
    fun statistics(): String = readableDatabase.rawQuery("SELECT mode,COUNT(*),SUM(CASE WHEN result='CORRECT' THEN 1 ELSE 0 END) FROM history GROUP BY mode",null).use { c ->
        val rows=mutableListOf<String>()
        while(c.moveToNext()) rows.add((if(c.getString(0)=="choice") "Výběr" else "Psaní")+": "+c.getInt(2)+" správně z "+c.getInt(1))
        if(rows.isEmpty()) "Zatím žádné odpovědi" else rows.joinToString("\n")
    }
    fun retry(a: ActiveTest): Boolean {
        require(a.position==a.ids.size)
        val ids=a.ids.zip(a.results).filter { it.second!="CORRECT" }.map { it.first }
        if(ids.isEmpty()) return false
        writableDatabase.execSQL("UPDATE active SET ids=?,position=0,results='[]' WHERE id=1",arrayOf(JSONArray(ids).toString()))
        return true
    }
    fun exportData(): org.json.JSONObject {
        val out = org.json.JSONObject()
        val db = readableDatabase
        db.beginTransaction()
        try {
            for (table in listOf("progress", "active", "history")) {
                val rows = JSONArray()
                db.rawQuery("SELECT * FROM $table", null).use { c ->
                    while(c.moveToNext()) {
                        val row = org.json.JSONObject()
                        for(i in 0 until c.columnCount) row.put(c.getColumnName(i), when(c.getType(i)) {
                            android.database.Cursor.FIELD_TYPE_NULL -> org.json.JSONObject.NULL
                            android.database.Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
                            else -> c.getString(i)
                        })
                        rows.put(row)
                    }
                }
                out.put(table, rows)
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return out
    }
    fun restoreData(data: org.json.JSONObject) {
        val schemas = mapOf("progress" to listOf("qid","mode","stage","due","last_day"), "active" to listOf("id","direction","mode","ids","position","results"), "history" to listOf("id","qid","mode","result","day"))
        val db = writableDatabase
        db.beginTransaction()
        try {
            for ((table, columns) in schemas) {
                val rows = data.getJSONArray(table)
                require(rows.length() <= 500000 && (table != "active" || rows.length() <= 1))
                db.delete(table,null,null)
                for(i in 0 until rows.length()) {
                    val r = rows.getJSONObject(i)
                    require(r.getString("mode") in setOf("choice","write"))
                    if(table != "active") question(r.getString("qid"))
                    if(table == "progress") require(r.getInt("stage") in 0..7)
                    if(table == "history") Result.valueOf(r.getString("result"))
                    if(table == "active") {
                        val ids = strings(r.getString("ids")); val results = strings(r.getString("results"))
                        require(r.getInt("id")==1 && r.getString("direction") in setOf("es-cs","cs-es") && ids.size in 1..20 && ids.distinct().size==ids.size && r.getInt("position") in 0..ids.size && results.size==r.getInt("position"))
                        ids.forEach { question(it) }; results.forEach { Result.valueOf(it) }
                    }
                    val values = ContentValues()
                    for(k in columns) { require(r.has(k)); if(r.isNull(k)) { require(k=="last_day"); values.putNull(k) } else values.put(k,r.getString(k)) }
                    db.insertOrThrow(table,null,values)
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    fun finish() { val a=checkNotNull(active()); check(a.position==a.ids.size); writableDatabase.execSQL("DELETE FROM active WHERE id=1") }
}
