package cz.spanelskaslovicka.app

import java.io.File
import java.util.zip.ZipFile
import org.json.JSONArray
import org.json.JSONObject

private fun JSONArray.values() = List(length()) { getString(it) }
fun main(args:Array<String>) {
    val root = File(args.single())
    val assets = File("app/src/main/assets/books")
    val catalog = JSONArray(File(assets,"index.json").readText())
    val spanish = List(catalog.length()) {
        val s = catalog.getJSONObject(it)
        Book(s.getString("id"),JSONObject(File(assets,s.getString("file")).readText()),s.optInt("extra",-1))
    }
    val english = ZipFile("app/src/androidTest/assets/english-v2.zip").use { zip ->
        val data = JSONObject(zip.getInputStream(zip.entries().nextElement()).reader().readText()).getJSONArray("sources")
        List(data.length()) {
            val s = data.getJSONObject(it)
            Book(s.getString("package_id"),s,-1)
        }
    }
    for ((language,books) in listOf("es" to spanish,"en" to english)) for (reverse in listOf(false,true)) {
        val dir = if (reverse) "cs-es" else "es-cs"
        val index = Distractors(if (reverse) language else "cs")
        val missing = mutableSetOf<String>()
        val counts = linkedMapOf<String,Int>()
        val skipped = mutableMapOf<String,Int>()
        fun test(key:String,q:Question,correct:String) {
            counts[key] = (counts[key] ?: 0)+1
            val accepted = if(key=="fiesta_1") q.answers.flatMap(::forms) else q.answers
            val options = index.select(key,q.prompt,correct,accepted)
            if (options.size==3) return
            check(options.isEmpty() && missing.add(q.id))
            check(Session.select(listOf(Candidate(q.id,null,dir,q.prompt)),0,direction=dir)==listOf(q.id))
            check(Session.grade(correct,accepted,reverse && language=="es")==Result.CORRECT) { q.id }
            skipped[key]=(skipped[key] ?: 0)+1
            println("write $key $dir ${q.id}")
        }
        if(language=="es") File(root,"vocabulary").forEachLine {
            val v=JSONArray(it)
            index.add("general",v.getString(if(reverse) 1 else 0),v.getString(if(reverse) 0 else 1),
                JSONArray(v.optString(if(reverse) 2 else 3,"[]")).values())
        }
        books.forEach { it.index(index,reverse) }
        if(language=="es") File(root,"questions").forEachLine {
            val v=JSONArray(it)
            if(v.getString(1)==dir) test("general",Question(v.getString(0),v.getString(2),
                JSONArray(v.getString(3)).values(),emptyList(),-1,dir),JSONArray(v.getString(4)).getString(v.getInt(5)))
        }
        for(book in books) for(item in book.candidates(dir,book.lessons.keys,emptyMap())) {
            val q=checkNotNull(book.lookup(item.id))
            test(book.key,q,q.answers.first())
        }
        for ((key,n) in counts) println("$key ${if(reverse) "cs-$language" else "$language-cs"} ${skipped[key] ?: 0}/$n")
    }
}
