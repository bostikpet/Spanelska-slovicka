package cz.spanelskaslovicka.app

import android.app.Instrumentation
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Uses only private test databases on the disposable CI emulator. */
class RegressionRunner : Instrumentation() {
    override fun onCreate(arguments: Bundle?) { super.onCreate(arguments); start() }

    override fun onStart() {
        val result = Bundle()
        try {
            checks()
            speechChecks()
            result.putString("suite", "PASS_070")
            finish(-1, result)
        } catch (e: Throwable) {
            result.putString("failure", e.stackTraceToString().take(1800))
            finish(0, result)
        }
    }

    private fun speechChecks() {
        val locale = java.util.Locale.forLanguageTag("es-ES")
        fun voice(network: Boolean, flags: Set<String>) = android.speech.tts.Voice(
            "test",locale,300,100,network,flags)
        val local = voice(false,emptySet())
        check(offlineVoice(listOf(local),"es-ES") == local)
        check(offlineVoice(listOf(local),"es-MX") == null)
        check(offlineVoice(listOf(voice(true,emptySet()),voice(false,setOf(android.speech.tts.TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))),"es-ES") == null)
        check(offlineVoice(emptyList(),"es-ES") == null)
        check(spokenSpanish("ver (veo) [nota]") == "ver")
        check(spokenSpanish("aplicar(se)") == "aplicarse")
        check(spokenSpanish("acabar de + inf.") == "acabar de")
        for ((tags, phrase) in listOf(listOf("es-ES","es-MX") to "Buenos días", listOf("en-GB","en-US","en") to "Good morning")) {
        val completed = java.util.concurrent.CountDownLatch(1)
        val speaker = Pronunciation(targetContext,"com.reecedunn.espeak")
        var detail = "timeout"
        runOnMainSync {
            speaker.available(tags) { installed ->
                val region = installed.firstOrNull()
                if (region == null) {
                    detail = "no installed voice $tags"
                    completed.countDown()
                } else {
                    speaker.play(phrase,SpeechSettings(region,true,false)) { success ->
                        detail = if (success) "done" else "failed $region"
                        completed.countDown()
                    }
                }
            }
        }
        completed.await(20,java.util.concurrent.TimeUnit.SECONDS)
        runOnMainSync { speaker.close() }
        check(detail == "done") { "Offline TTS $detail" }
        }
    }

    private fun unique(store: LearningStore, quiz: ActiveTest) {
        val seen = hashSetOf<String>()
        for (id in quiz.ids) {
            val forms = store.expressions(id).map(Adaptive::identity).filter { it.isNotBlank() }.toSet()
            check(forms.none { it in seen })
            seen.addAll(forms)
        }
    }

    // Isolated v1 database and synthetic bands only. Never bundle the private layer.
    private fun lexMigration(profile: JSONObject) {
        val ctx=targetContext
        val name="lex-migration-test.db"
        val old="47319ebc607888fdc32817aa"
        val archived="71ca650d4ad8c4f259d3ee40"
        val replacement="9915ba1b54f43d5d32da95c9"
        ctx.deleteDatabase(name)
        ctx.openOrCreateDatabase(name,0,null).use { db ->
            db.execSQL("CREATE TABLE progress(qid TEXT,mode TEXT,stage INTEGER,due INTEGER,last_day INTEGER,PRIMARY KEY(qid,mode))")
            db.execSQL("CREATE TABLE active(id INTEGER PRIMARY KEY,direction TEXT,mode TEXT,ids TEXT,position INTEGER,results TEXT)")
            db.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT,qid TEXT,mode TEXT,result TEXT,day INTEGER)")
            db.execSQL("INSERT INTO history VALUES(1,?,'write','CORRECT',10)",arrayOf(old))
            db.execSQL("INSERT INTO progress VALUES(?,'write',3,17,10)",arrayOf(old))
            db.execSQL("INSERT INTO active VALUES(1,'mixed','write',?,0,'[]')",arrayOf(JSONArray(listOf(old,archived)).toString()))
            db.version=1
        }
        LearningStore(ctx,name).use { store ->
            check(store.active()!!.ids==listOf(old,archived))
            check(store.lookup(old,false)!!.prompt=="stěžovat")
            check(store.lookup(replacement,false)!!.prompt=="vypátrat")
            store.saveProfile(JSONObject(profile.toString()).put("name","Migration"))
            check(store.answer(store.active()!!,Result.CORRECT,17))
            check(store.reconcile()==1)
            check(store.active()!!.ids==listOf(old) && store.active()!!.position==1)
            check(store.lookup(archived,false)?.prompt=="tocaya")
            store.finish()
            val before=store.exportData().toString()
            check(old in before && replacement !in before)
            val keys=store.lexicon.lex.terms.map { it.es }.distinct().sorted()
            check(keys.joinToString("\n",postfix="\n").byteInputStream().sha256()==
                "a4b2a4dd09c788c9cd64399433c4933bb1176f99c73946ec7d0d3c25675629a3")
            check("espectrómetro de masas" !in keys && "tocaya" !in keys)
            check(store.lookup("024d3828f23611304b1d172b",false)?.prompt=="espectrómetro de masas")
            val bands=JSONArray()
            val priorKeys=ctx.assets.open("lex-r6.txt").bufferedReader().use { it.readLines() }
            check("vanilla" !in keys && "vainilla" in keys)
            (keys + "vanilla" + priorKeys).take(10612).forEachIndexed { i,key -> bands.put(JSONArray().put(key).put(if(i<2487) 2 else 1)) }
            val lex=JSONObject().put("base",store.lexicon.version).put("version",1)
                .put("source","synthetic").put("license","CC0").put("changes",JSONArray()).put("bands",bands)
            val data=JSONObject().put("format",1).put("lex",lex).toString().toByteArray()
            val bytes=java.io.ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(bytes).use {
                it.putNextEntry(java.util.zip.ZipEntry(data.inputStream().sha256()+".json"))
                it.write(data)
            }
            store.saveProfile(Packages.importZip(store.profile(),bytes.toByteArray().inputStream()))
            check(store.exportData().toString()==before)
            check(store.lexicon.lex.frequency.keys==keys.toSet())
            val summary=Packages.coverage(lex,store.lexicon.lex)
            check("10612" in summary && "8292 z 8292" in summary && "100,00" in summary && "v1" in summary)
            val active=checkNotNull(store.start("mixed","choice",18))
            check(active.ids.size==20)
            LearningStore(ctx,"lex-transfer-test.db").use { other ->
                other.saveProfile(JSONObject(profile.toString()))
                val transfer=Backup(other)
                check(transfer.restore(transfer.read(Backup(store).encode().inputStream()))==0)
                check(other.lexicon.lex.frequency==store.lexicon.lex.frequency)
                check(other.profile().getString("name")=="Migration")
                check(other.active()==active && other.exportData().toString()==store.exportData().toString())
                check(other.statistics()==store.statistics())
            }
        }
        ctx.deleteDatabase(name)
        ctx.deleteDatabase("lex-transfer-test.db")
    }

    private fun checks() {
        val ctx = targetContext
        val source = LearningStore(ctx, "source-test.db")
        val target = LearningStore(ctx, "target-test.db")
        val backup = Backup(source)
        val transfer = Backup(target)
        val file = File(ctx.filesDir, "dictionary-${source.lexicon.version}.sqlite")
        file.writeText("interrupted copy")
        check(source.lexicon.search("VODA").isNotEmpty())
        check(file.inputStream().sha256() == source.lexicon.version)
        check(source.lexicon.search("NIÑO").isNotEmpty())
        check(source.lexicon.search("DŮM") == source.lexicon.search("dům"))
        check(source.lexicon.search("dum").any { "dům" in it })
        val profile = source.profile().put("name","Test").put("mode","write").put("write","mixed")
        check(profile.getString("choice") == "es-cs")
        source.saveProfile(profile)
        val spec = ctx.assets.open("PACKAGES.md").bufferedReader().use { it.readText() }
        check("Univerzální zadání pro AI" in spec)
        val example = spec.substringAfter("```json").substringBefore("```").trim().toByteArray()
        val specZip = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(specZip).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry(example.inputStream().sha256()+".json"))
            zip.write(example)
        }
        check(Packages.validate(Packages.importZip(profile,specZip.toByteArray().inputStream())).size==1)
        for (kind in listOf("dictionary","phrases","book")) {
            val sample=ctx.assets.open("examples/$kind.zip").use { it.readBytes() }
            val key="pack_en_sample_$kind"
            val next=Packages.importZip(source.profile(),sample.inputStream())
            source.saveProfile(next)
            val stored=source.profile()
            val entry=Packages.validate(stored).getValue(key)
            check(entry.getString("kind")==kind && entry.getJSONArray("lessons").length()==(if(kind=="book") 2 else 1))
            check(key in source.books.titles)
            val duplicate=runCatching { Packages.importZip(stored,sample.inputStream()) }.exceptionOrNull()
            check(duplicate is Packages.Rejected && "už je" in duplicate.message.orEmpty())
            check(source.profile().toString()==stored.toString())
        }
        source.saveProfile(profile)
        val layer=JSONObject().put("base",source.lexicon.version).put("version",1)
            .put("source","fixture").put("license","CC0").put("bands",JSONArray())
            .put("changes",JSONArray("""[["averiguar","zjistit","zjistit pokusem"]]"""))
        val lexPayload=JSONObject().put("format",1).put("lex",layer).toString().toByteArray()
        val out=java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry(lexPayload.inputStream().sha256()+".json"))
            zip.write(lexPayload)
        }
        fun patch()=Packages.importZip(source.profile(),out.toByteArray().inputStream())
        source.saveProfile(patch())
        check(runCatching { patch() }.isFailure)
        check(runCatching { source.saveProfile(source.profile().put("lex",layer.put("base","wrong"))) }.isFailure)
        transfer.restore(transfer.read(backup.encode().inputStream()))
        check(target.lexicon.search("zjistit pokusem").any { "averiguar" in it })
        source.saveProfile(profile)
        target.saveProfile(profile)
        lexMigration(profile)
        val day = 20500L
        for (mode in Session.modes) for (dir in Session.directions) {
            val a = checkNotNull(source.start(dir, mode, day))
            check(runCatching { source.saveProfile(patch()) }.isFailure)
            unique(source,a)
            check(a.ids.toSet().size == 20 && a.mode == mode)
            val actual = a.ids.map { checkNotNull(source.lookup(it)).direction }
            check(if(dir=="mixed") actual.zipWithNext().all { it.first != it.second } else actual.all { it==dir })
            check(source.answer(a,Result.UNKNOWN,day))
            check(!source.answer(a,Result.UNKNOWN,day))
        }
        check(source.exportData().getJSONArray("history").length() == 6)
        var a = checkNotNull(source.active())
        while (a.position < a.ids.size) {
            check(source.answer(a,Result.CORRECT,day))
            a = checkNotNull(source.active())
        }
        val before = source.exportData().getJSONArray("progress").toString()
        check(source.retry(a))
        val retry = checkNotNull(source.active())
        check(retry.practice && retry.ids.size == 1)
        check(source.answer(retry,Result.CORRECT,day+2))
        check(source.exportData().getJSONArray("progress").toString() == before)
        check("Procvičení" in source.statistics())
        val practice = checkNotNull(source.start("mixed","write",day,true))
        check(source.answer(practice,Result.WRONG,day))
        check(source.exportData().getJSONArray("progress").toString() == before)
        val running = checkNotNull(source.start("mixed","write",day))
        check(source.answer(running,Result.PARTIAL,day,"překlp"))
        val q = checkNotNull(source.lookup(running.ids.first()))
        profile.getJSONArray("reports").put(JSONObject().put("id", q.id).put("prompt",q.prompt)
            .put("answers",JSONArray(q.answers)).put("note","poznámka"))
        source.saveProfile(profile)
        val bytes = backup.encode()
        target.saveProfile(target.profile().put("name","Before"))
        val snapshot = transfer.read(bytes.inputStream())
        check(snapshot.version == 2 && snapshot.created != null)
        check(transfer.restore(snapshot) == 0)
        check(target.profile().toString() == source.profile().toString())
        check(target.exportData().toString() == source.exportData().toString())
        check(target.active() == source.active())
        check(transfer.recovery()!!.profile.getString("name") == "Before")
        val prior = target.exportData().toString()
        check("překlp" in prior)
        val oldRoot = JSONObject(String(bytes))
        val oldPayload = JSONObject(oldRoot.getString("payload"))
        val history = oldPayload.getJSONObject("learning").getJSONArray("history")
        for (i in 0 until history.length()) history.getJSONObject(i).remove("given")
        val payload = oldPayload.toString()
        oldRoot.put("payload",payload).put("sha256",payload.byteInputStream().sha256())
        check(transfer.read(oldRoot.toString().byteInputStream()).learning.getJSONArray("history").getJSONObject(0).isNull("given"))
        val corrupt = JSONObject(String(bytes)).put("sha256","bad").toString()
        for (invalid in listOf(corrupt, """{"version":3}""", String(bytes).dropLast(10))) {
            check(runCatching { transfer.restore(transfer.read(invalid.byteInputStream())) }.isFailure)
            check(target.exportData().toString() == prior)
        }
        // Force a real SQLite failure after earlier deletes to verify rollback.
        target.writableDatabase.execSQL("CREATE TRIGGER failRestore BEFORE INSERT ON history BEGIN SELECT RAISE(ABORT,'test'); END")
        check(runCatching { transfer.restore(snapshot) }.isFailure)
        target.writableDatabase.execSQL("DROP TRIGGER failRestore")
        check(target.exportData().toString() == prior && transfer.recovery()!!.profile.getString("name") == "Before")
        val legacy = source.exportData()
        for (table in listOf("active","history")) {
            val rows = legacy.getJSONArray(table)
            for(i in 0 until rows.length()) rows.getJSONObject(i).remove("practice")
        }
        legacy.getJSONArray("active").getJSONObject(0).put("direction","cs-es")
        val old = legacy.getJSONArray("active").getJSONObject(0)
        val ids = JSONArray(old.getString("ids"))
        val available = (0 until ids.length()).map { ids.getString(it) }.filter { source.lookup(it)!!.direction=="cs-es" }
        old.put("ids",JSONArray(available).toString())
        val v1 = JSONObject().put("version",1).put("name","Legacy").put("learning",legacy)
        transfer.restore(transfer.read(v1.toString().byteInputStream()))
        check(target.profile().getString("name")=="Legacy")
        check(target.active()!!.ids == available)
        val missing = JSONArray(available).put("000000000000000000000000")
        old.put("ids",missing.toString())
        check(transfer.restore(transfer.read(v1.toString().byteInputStream())) == 1)
        check(target.active()!!.ids == available)
        val book = checkNotNull(source.books["fiesta_1"])
        check(book.lessons.size == 16 && book.lessons[16] == "Nepřiřazená slovíčka")
        val settings = source.profile().put("source","fiesta_1").put("lessons:fiesta_1",JSONArray("[1,16]"))
        source.saveProfile(settings)
        check(book.selection(settings) == setOf(1,16))
        check(book.candidates("cs-es",setOf(16),emptyMap()).size == 51)
        for (mode in Session.modes) for (dir in Session.directions) {
            val allowed = listOf("cs-es","es-cs").flatMap {
                book.candidates(it,setOf(1,16),emptyMap())
            }.map { it.id }.toSet()
            val test = checkNotNull(source.start(dir,mode,day))
            unique(source,test)
            check(test.ids.size == 20 && test.ids.all { it in allowed })
            val questions = test.ids.map { checkNotNull(source.lookup(it)) }
            check(test.ids.map { it.substringAfterLast(':') }.distinct().size == 20)
            check(if (dir == "mixed") questions.zipWithNext().all { it.first.direction != it.second.direction }
                  else questions.all { it.direction == dir })
            check(questions.map { it.prompt.lowercase() }.distinct().size == 20)
            for (question in questions) {
                check(question.options.distinct().size == 3)
                check(question.options[question.correctIndex] in question.answers)
                check(question.options.count { it in question.answers } == 1)
            }
            check(source.answer(test,Result.CORRECT,day))
        }
        val lesson = checkNotNull(source.lookup("fiesta_1:cs-es:fiesta1-0385eb85c6b509af"))
        check(source.grade(lesson,"lección") == Result.CORRECT)
        check("ver" in forms("ver (veo)") && "aplicarse" in forms("aplicar(se)"))
        val reverse = checkNotNull(source.lookup("fiesta_1:es-cs:fiesta1-8bef5728526eb449"))
        check(reverse.prompt=="el bar" && source.grade(reverse,"výčep") == Result.CORRECT)
        check(listOf("ES → CZ","CZ → ES","výběr","psaní").all { it in source.statistics() })
        check(SpeechSettings(target.profile()) == SpeechSettings("es-ES",false,false))
        settings.put("speechRegion","es-MX").put("speechSlow",true).put("speechAuto",true)
        settings.put("theme","dark").put("direction","mixed")
        val saved = source.active()
        source.saveProfile(settings.put("lessons:fiesta_1",JSONArray()))
        check(source.start("cs-es","write",day)==null && source.active()==saved)
        source.saveProfile(settings.put("source","general"))
        check(source.active()==saved && source.statistics().contains("Fiesta 1"))
        check(transfer.restore(transfer.read(backup.encode().inputStream()))==0)
        check(target.active()==saved && target.exportData().toString()==source.exportData().toString())
        check(target.profile().toString()==source.profile().toString())
        val fixture = context.assets.open("english.zip").use { it.readBytes() }
        check(source.books.titles.keys.map { source.books.language(it).id }.toSet()==setOf("es"))
        val phrases = "tatoeba_phrases_es_cs"
        val english = "pack_en_demo"
        check(source.books[phrases]?.hasLessons==false)
        for (dir in listOf("es-cs","cs-es")) {
            val id = "$phrases:$dir:tatoeba-es-661625"
            val example = checkNotNull(source.lookup(id))
            check(example.options.size==3 && example.options.all { it.length<=11 && it.last() in ".!" })
            check(example.options.count { source.grade(example,it)==Result.CORRECT }==1)
            check(example.options.toSet()==source.lookup(id)!!.options.toSet())
        }
        check(source.books.credits(phrases).contains("CC BY 2.0 FR"))
        val imported = Packages.importZip(source.profile(),fixture.inputStream())
        source.saveProfile(imported)
        for (invalid in listOf(fixture,fixture.copyOf(fixture.size-1),fixture.clone().apply { this[30]=47 })) {
            check(runCatching { Packages.importZip(source.profile(),invalid.inputStream()) }.isFailure)
        }
        check(source.active()==saved && source.profile().toString()==imported.toString())
        check(source.books.language(english).id=="en")
        for (key in listOf(phrases,english)) {
            source.saveProfile(source.profile().put("source",key))
            for (method in Session.modes) for (dir in Session.directions) {
                val quiz = checkNotNull(source.start(dir,method,day))
                unique(source,quiz)
                check(quiz.ids.size==20 && quiz.ids.all { it.startsWith("$key:") })
                val qs = quiz.ids.map { checkNotNull(source.lookup(it)) }
                check(if (dir=="mixed") qs.zipWithNext().all { it.first.direction!=it.second.direction }
                    else qs.all { it.direction==dir })
                for (q2 in qs) {
                    check(q2.options.size==3 && q2.options.count { source.grade(q2,it)==Result.CORRECT }==1)
                    check(q2.answers.all { source.grade(q2,it)==Result.CORRECT })
                }
                check(source.answer(quiz,Result.CORRECT,day))
            }
        }
        val resume = source.active()
        val progress = source.exportData().toString()
        val upgrade = context.assets.open("english-v2.zip").use { Packages.importZip(source.profile(),it) }
        source.saveProfile(upgrade.put("source","general").put("voice:en","en-US"))
        check(source.active()==resume && source.exportData().toString()==progress)
        check(source.books["pack_en_reader"]?.hasLessons==true)
        check(listOf("EN → CZ","CZ → EN","Fráze a věty","Fiesta 1").all { it in source.statistics() })
        check(transfer.restore(transfer.read(backup.encode().inputStream()))==0)
        check(target.active()==resume && target.exportData().toString()==progress)
        check(target.books.language(english).speechSettings(target.profile()).region=="en-US")
        check(target.books["pack_en_reader"]!=null && target.lookup(resume!!.ids.last())!=null)
        source.saveProfile(source.profile().put("source","pack_en_reader"))
        for (mode in Session.modes) for (dir in Session.directions) {
            val small = checkNotNull(source.start(dir,mode,day))
            check(small.ids.size==6)
            unique(source,small)
            for (id in small.ids) {
                val item = checkNotNull(source.lookup(id))
                check(item.options.size==3 && item.options.count { source.grade(item,it)==Result.CORRECT }==1)
            }
        }
        for (mode in Session.modes) {
            val trial = checkNotNull(source.start("es-cs",mode,day))
            val id = trial.ids.first()
            val item = checkNotNull(source.lookup(id))
            val wrong = if (mode=="write") "jiný výraz" else item.options.first { it !in item.answers }
            check(source.answer(trial,Result.WRONG,day,wrong))
            check(source.confusion(id,mode)==null)
            val repeat = checkNotNull(source.install(trial))
            check(source.answer(repeat,Result.WRONG,day+1,wrong))
            check(source.confusion(id,mode)==Session.match(wrong))
            check(transfer.restore(transfer.read(backup.encode().inputStream()))==0)
            check(target.confusion(id,mode)==Session.match(wrong))
            check(source.answer(checkNotNull(source.install(trial)),Result.CORRECT,day+2))
            check(source.confusion(id,mode)==null)
        }
        source.close()
        target.close()
    }
}
