package cz.spanelskaslovicka.app

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject
import org.json.JSONArray

data class Question(val id: String, val prompt: String, val answers: List<String>, val options: List<String>, val correctIndex: Int, val direction: String)
data class ActiveTest(val direction: String, val mode: String, val ids: List<String>, val position: Int, val results: List<String>, val practice: Boolean)
class LearningStore(context: Context, dbName: String = "learning.sqlite") : SQLiteOpenHelper(context, dbName, null, 3) {
    private val app = context.applicationContext
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE progress(qid TEXT NOT NULL, mode TEXT NOT NULL, stage INTEGER NOT NULL, due INTEGER NOT NULL, last_day INTEGER, PRIMARY KEY(qid,mode))")
        db.execSQL("CREATE TABLE active(id INTEGER PRIMARY KEY CHECK(id=1), direction TEXT NOT NULL, mode TEXT NOT NULL, ids TEXT NOT NULL, position INTEGER NOT NULL, results TEXT NOT NULL)")
        db.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, qid TEXT NOT NULL, mode TEXT NOT NULL, result TEXT NOT NULL, day INTEGER NOT NULL)")
        migrateProfile(db)
        migrateAttempts(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) migrateProfile(db)
        if (oldVersion < 3) migrateAttempts(db)
    }

    private fun migrateAttempts(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE history ADD COLUMN given TEXT")
        db.execSQL("CREATE INDEX history_attempts ON history(mode,qid,id)")
    }

    private fun migrateProfile(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE history ADD COLUMN practice INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE active ADD COLUMN practice INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE TABLE profile(id INTEGER PRIMARY KEY CHECK(id=1), data TEXT NOT NULL)")
        db.execSQL("CREATE TABLE recovery(id INTEGER PRIMARY KEY, data BLOB NOT NULL)")
        val prefs = app.getSharedPreferences("profile", Context.MODE_PRIVATE)
        val mode = prefs.getString("mode", "choice")!!
        val direction = prefs.getString("direction", "es-cs")!!
        val profile = JSONObject().put("name", prefs.getString("name", ""))
            .put("reports", JSONArray(prefs.getString("reports", "[]")))
            .put("mode", mode).put("choice", if (mode == "choice") direction else "es-cs")
            .put("write", if (mode == "write") direction else "cs-es")
        db.execSQL("INSERT INTO profile VALUES(1,?)", arrayOf(profile.toString()))
    }

    // A package can be larger than one CursorWindow. Read the single scalar directly.
    fun profile(): JSONObject = readableDatabase.compileStatement("SELECT data FROM profile").use {
        JSONObject(it.simpleQueryForString())
    }

    private var catalog: Books? = null
    internal fun invalidateBooks() { catalog = null; indexes.clear(); lexicon.invalidate() }
    internal val books: Books get() = catalog ?: Books(app.assets, profile().optJSONArray("packages") ?: JSONArray())
        .also { catalog = it }

    fun saveProfile(profile: JSONObject, restoring: Boolean = false) {
        val prior=profile()
        val lexChanged=prior.optJSONObject("lex")?.toString()!=profile.optJSONObject("lex")?.toString()
        if (lexChanged) {
            require(restoring || active()==null)
            lexicon.validate(profile)
        }
        val packages = profile.optJSONArray("packages")
        val changed = packages?.toString() != prior.optJSONArray("packages")?.toString()
        val replacement = if (changed) Books(app.assets, packages ?: JSONArray()) else null
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL("UPDATE profile SET data=? WHERE id=1", arrayOf(profile.toString()))
            if (lexChanged) invalidateBooks()
            if (replacement != null) {
                indexes.clear()
                catalog = replacement
                reconcile()
            }
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            invalidateBooks()
            throw e
        } finally { db.endTransaction() }
    }

    val backupVersion by lazy {
        (lexicon.version + app.assets.open("books/index.json").sha256()).byteInputStream().sha256()
    }
    val lexicon = Dictionary(app) { profile() }
    private val dictionary get() = lexicon.db
    override fun close() { super.close(); lexicon.close() }

    private fun strings(s: String): List<String> = JSONArray(s).let { a -> List(a.length()) { a.getString(it) } }
    private val indexes = mutableMapOf<Pair<String,Boolean>,Distractors>()

    internal fun prepareChoices(source: String, direction: String) {
        if (direction!="cs-es") index(source,false)
        if (direction!="es-cs") index(source,true)
    }

    private fun index(source: String, reverse: Boolean): Distractors {
        val lang = books.language(source).id
        if (indexes.keys.firstOrNull()?.first != lang) indexes.clear()
        return indexes.getOrPut(lang to reverse) {
            val result = Distractors(if (reverse) lang else "cs")
            if (lang == books.language("general").id) {
                for (term in lexicon.lex.terms) {
                    if (reverse) result.add("general",term.cs,term.es,term.esPos)
                    else result.add("general",term.es,term.cs,term.csPos,sourcePos=term.esPos)
                }
            }
            for (key in books.titles.keys) if (books.language(key).id==lang) books[key]?.index(result,reverse)
            result
        }
    }

    fun lookup(id: String, choices: Boolean = true): Question? {
        val source = id.substringBefore(':',"general")
        var original: String? = null
        val q = if (':' in id) books[source]?.lookup(id) ?: return null
        else lexicon.lex.revision(id)?.let {
            Question(id,it.prompt,it.answers,emptyList(),-1,it.direction)
        } ?: dictionary.rawQuery("SELECT prompt,answers,direction,options,correct_index FROM questions WHERE id=?",arrayOf(id)).use { c ->
            if (!c.moveToFirst()) return null
            if (choices) original = strings(c.getString(3))[c.getInt(4)]
            Question(id,c.getString(0),strings(c.getString(1)),emptyList(),-1,c.getString(2))
        }
        if (!choices) return q
        val accepted = if (source=="fiesta_1") q.answers.flatMap(::forms) else q.answers
        val options = index(source,q.direction=="cs-es").select(source,q.prompt,original ?: q.answers.first(),accepted,confusion(id,"choice"))
        if (options.isEmpty()) return q
        val (buttons, correct) = Session.choices(options,0)
        return q.copy(options=buttons,correctIndex=correct)
    }

    fun grade(q: Question, input: String): Result {
        val spanish = q.direction == "cs-es" && books.language(q.id.substringBefore(':')).id=="es"
        if (':' in q.id) return Session.grade(input, if (q.id.startsWith("fiesta_1:")) q.answers.flatMap(::forms) else q.answers, spanish)
        return Session.grade(input, q.answers, spanish, if (spanish) articles(q.answers) else emptyMap())
    }

    fun articles(answers: List<String>): Map<String,String> = answers.mapNotNull { answer ->
        if (answer=="haya") return@mapNotNull "haya" to "el"
        dictionary.rawQuery("SELECT DISTINCT article FROM vocabulary WHERE es=? AND article IN ('el','la','los','las')",arrayOf(answer)).use { c ->
            if(c.count==1 && c.moveToFirst()) Session.normalize(answer) to c.getString(0) else null
        }
    }.toMap()
    fun active(): ActiveTest? = readableDatabase.rawQuery(
        "SELECT direction,mode,ids,position,results,practice FROM active WHERE id=1",null
    ).use { c ->
        if (!c.moveToFirst()) null else ActiveTest(c.getString(0), c.getString(1),
            strings(c.getString(2)), c.getInt(3), strings(c.getString(4)), c.getInt(5) == 1)
    }

    private fun available(id: String): Boolean {
        val q = lookup(id,false) ?: return false
        if (':' in id) return true
        val lex = lexicon.lex
        return id in lex.revised || (q.direction to q.prompt) !in lex.affected
    }

    // Keep historical IDs even when the current asset no longer contains a question.
    fun reconcile(): Int {
        val a = active() ?: return 0
        val ids = a.ids.take(a.position) + a.ids.drop(a.position).filter(::available)
        if (ids.isEmpty()) writableDatabase.delete("active", null, null)
        else if (ids.size != a.ids.size) writableDatabase.execSQL("UPDATE active SET ids=?", arrayOf(JSONArray(ids).toString()))
        return a.ids.size - ids.size
    }

    // Two matching mistakes since the last success. Never inject untrusted typed text
    // into the buttons: only promote a candidate already accepted by Distractors.
    internal fun confusion(id: String, mode: String): String? {
        val seen = hashSetOf<String>()
        readableDatabase.rawQuery("SELECT result,given FROM history WHERE mode=? AND qid=? AND practice=0 ORDER BY id DESC LIMIT 6",
            arrayOf(mode,id)).use { rows ->
            while (rows.moveToNext()) {
                val result = rows.getString(0)
                if (result=="CORRECT") break
                if (result!="WRONG" || rows.isNull(1)) continue
                val value = Session.match(rows.getString(1))
                if (value.isNotEmpty() && !seen.add(value)) return value
            }
        }
        return null
    }

    private fun signals(candidates: List<Candidate>, mode: String): Pair<Map<String,List<Result>>,Map<String,Int>> {
        val directions = candidates.filter { it.progress!=null }.associate { it.id to it.direction }
        val recent = mutableMapOf<String,MutableList<Result>>()
        val priority = mutableMapOf<String,Int>()
        if (directions.isEmpty()) return recent to priority
        readableDatabase.rawQuery("SELECT qid,result FROM history WHERE mode=? AND practice=0 ORDER BY id DESC",arrayOf(mode)).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val dir = directions[id] ?: continue
                val scores = recent.getOrPut(dir) { mutableListOf() }
                val result = Result.valueOf(c.getString(1))
                if (scores.size<60) scores.add(result)
                if (id !in priority) priority[id] = when (result) {
                    Result.CORRECT -> 0
                    Result.PARTIAL -> 1
                    Result.UNKNOWN -> 2
                    Result.WRONG -> if (confusion(id,mode)!=null) 4 else 3
                }
                if (priority.size==directions.size && recent.values.all { it.size>=60 }) break
            }
        }
        return recent to priority
    }

    // All displayed alternatives belong to the same test identity, even with
    // unrelated SQLite IDs for the reverse direction.
    internal fun expressions(id: String): List<String> {
        val q = lookup(id,false) ?: return emptyList()
        val values = listOf(q.prompt)+q.answers
        return if (id.startsWith("fiesta_1:")) values.flatMap(::forms) else values
    }

    fun start(direction: String, mode: String, day: Long, practice: Boolean = false): ActiveTest? =
        install(plan(direction,mode,day,practice))

    internal fun plan(direction: String, mode: String, day: Long, practice: Boolean): ActiveTest? {
        require(direction in Session.directions && mode in Session.modes)
        val progress = mutableMapOf<String,Progress>()
        readableDatabase.rawQuery("SELECT qid,stage,due,last_day FROM progress WHERE mode=?",arrayOf(mode)).use { c ->
            while(c.moveToNext()) progress[c.getString(0)] = Progress(c.getInt(1),c.getLong(2),if(c.isNull(3)) null else c.getLong(3))
        }
        val candidates = mutableListOf<Candidate>()
        val profile = profile()
        val book = books.selected(profile)
        if (book != null) {
            val selected = book.selection(profile)
            for (dir in listOf("cs-es","es-cs")) if (direction == "mixed" || direction == dir)
                candidates.addAll(book.candidates(dir, selected, progress))
        } else {
            val lex=lexicon.lex
            fun add(id:String,dir:String,text:String) {
                candidates.add(Candidate(id,progress[id],dir,text,lex.band(dir,text)))
            }
            dictionary.rawQuery("SELECT id,direction,prompt FROM questions", null).use { c ->
                while(c.moveToNext()) {
                    val dir=c.getString(1)
                    val text=c.getString(2)
                    if ((dir to text) !in lex.affected) add(c.getString(0),dir,text)
                }
            }
            for (q in lex.revised.values) add(q.id,q.direction,q.prompt)
        }
        val (recent,priority) = signals(candidates,mode)
        val previous=hashSetOf<String>()
        if (book==null && !practice && lexicon.lex.frequency.isNotEmpty())
            readableDatabase.rawQuery("SELECT qid FROM history WHERE mode=? AND practice=0 ORDER BY id DESC LIMIT 20",arrayOf(mode)).use { rows ->
                while(rows.moveToNext()) previous.add(rows.getString(0))
            }
        val ids = Session.select(candidates, day, direction=direction, practice=practice,
            recent=recent,priority=priority,previous=previous,expressions=::expressions) { id ->
            mode!="choice" || lookup(id)?.options?.size==3
        }
        if (ids.isEmpty()) return null
        return ActiveTest(direction,mode,ids,0,emptyList(),practice)
    }

    internal fun install(plan: ActiveTest?): ActiveTest? {
        if (plan==null) return null
        writableDatabase.execSQL("INSERT OR REPLACE INTO active VALUES(1,?,?,?,?,?,?)",
            arrayOf(plan.direction,plan.mode,JSONArray(plan.ids).toString(),0,"[]",if(plan.practice) 1 else 0))
        return active()
    }

    fun answer(expected: ActiveTest, result: Result, day: Long, given: String? = null): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val a = active() ?: return false
            if (a != expected || a.position >= a.ids.size) return false
            val id = a.ids[a.position]
            if (!a.practice) {
                val p = db.rawQuery("SELECT stage,due,last_day FROM progress WHERE qid=? AND mode=?",
                    arrayOf(id,a.mode)).use { c ->
                    if (c.moveToFirst()) Progress(c.getInt(0),c.getLong(1),if(c.isNull(2)) null else c.getLong(2))
                    else Progress()
                }
                val next = Review.update(p,result,day)
                db.execSQL("INSERT OR REPLACE INTO progress VALUES(?,?,?,?,?)",
                    arrayOf(id,a.mode,next.stage,next.due,next.lastAdvance))
            }
            val mistake = if (result==Result.WRONG || result==Result.PARTIAL) given else null
            db.execSQL("INSERT INTO history(qid,mode,result,day,practice,given) VALUES(?,?,?,?,?,?)",
                arrayOf(id,a.mode,result.name,day,if(a.practice) 1 else 0,mistake))
            db.execSQL("UPDATE active SET position=?,results=? WHERE id=1",arrayOf(a.position+1,JSONArray(a.results+result.name).toString()))
            db.setTransactionSuccessful()
            return true
        } finally { db.endTransaction() }
    }
    fun contextLabel(q: Question): String {
        val key = q.id.substringBefore(':',"general")
        return listOfNotNull(books.titles[key], books[key]?.lesson(q.id)).joinToString(" · ")
    }

    private val generalDirections by lazy {
        val map = mutableMapOf<String,String>()
        dictionary.rawQuery("SELECT id,direction FROM questions",null).use { c ->
            while (c.moveToNext()) map[c.getString(0)] = c.getString(1)
        }
        map
    }

    fun statistics(): String {
        val totals = sortedMapOf<String,IntArray>()
        readableDatabase.rawQuery("SELECT qid,mode,practice,COUNT(*),SUM(result='CORRECT')," +
            "SUM(result='PARTIAL'),SUM(result='UNKNOWN') FROM history GROUP BY qid,mode,practice",null).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val key = id.substringBefore(':',"general")
                val dir = if (':' in id) id.split(':')[1] else generalDirections[id] ?: lexicon.lex.revision(id)?.direction
                val code = books.language(key).id.uppercase()
                val arrow = when(dir) { "cs-es" -> "CZ → $code"; "es-cs" -> "$code → CZ"; else -> "Archiv" }
                val mode = if(c.getString(1)=="choice") "výběr" else "psaní"
                val kind = if(c.getInt(2)==1) "Procvičení" else "Test"
                val title = books.titles[key] ?: key
                val label = if (books.titles.values.count { it==title }>1) "$title ($key)" else title
                val row = totals.getOrPut("$label · $arrow · $mode · $kind") { IntArray(4) }
                for (i in row.indices) row[i] += c.getInt(3+i)
            }
        }
        return totals.entries.joinToString("\n\n") { (label,n) ->
            "$label\n${n[1]} správně z ${n[0]}, částečně ${n[2]}, nevím ${n[3]}"
        }.ifEmpty { "Zatím žádné odpovědi" }
    }
    fun retry(a: ActiveTest): Boolean {
        require(a.position==a.ids.size)
        val ids=a.ids.zip(a.results).filter { it.second!="CORRECT" && available(it.first) }.map { it.first }
        if(ids.isEmpty()) return false
        writableDatabase.execSQL("UPDATE active SET practice=1,ids=?,position=0,results='[]' WHERE id=1",arrayOf(JSONArray(ids).toString()))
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
    fun finish() { val a=checkNotNull(active()); check(a.position==a.ids.size); writableDatabase.execSQL("DELETE FROM active WHERE id=1") }
}
