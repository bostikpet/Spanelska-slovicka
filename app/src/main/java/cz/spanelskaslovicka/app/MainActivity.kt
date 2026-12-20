package cz.spanelskaslovicka.app

import android.app.Activity
import android.os.Bundle
import android.widget.*
import java.util.Calendar

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("profile", MODE_PRIVATE) }
    private val store by lazy { LearningStore(this) }
    private lateinit var panel: LinearLayout
    private fun day(): Long = Calendar.getInstance().let { (it.timeInMillis + it.get(Calendar.ZONE_OFFSET) + it.get(Calendar.DST_OFFSET)) / 86400000L }
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState)
        if ((resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) != android.content.res.Configuration.UI_MODE_NIGHT_YES) setTheme(android.R.style.Theme_Material_Light_NoActionBar)
        home() }
    private fun screen() {
        val pad = (20 * resources.displayMetrics.density).toInt()
        panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad,pad,pad,pad) }
        setContentView(ScrollView(this).apply { addView(panel) })
    }
    private fun label(value: String, size: Float = 18f) { panel.addView(TextView(this).apply { text = value; textSize = size }) }
    private fun button(value: String, action: () -> Unit) { panel.addView(Button(this).apply { text = value; isAllCaps = false; setOnClickListener { action() } }) }
    private fun nameScreen() {
        screen(); label("¡Hola!", 28f); label("Jak se jmenuješ?")
        val input = EditText(this).apply { hint = "Tvoje jméno"; setSingleLine(true); setText(prefs.getString("name", "")) }
        panel.addView(input)
        button("Uložit") { val n = input.text.toString().trim(); if (n.isNotEmpty()) { prefs.edit().putString("name",n).apply(); home() } else input.error = "Zadej jméno" }
    }
    private fun home() {
        val name = prefs.getString("name", "").orEmpty()
        if(name.isBlank()) { nameScreen(); return }
        screen(); label("¡Hola, $name!",28f)
        if(store.active()!=null) button("Pokračovat v testu") { questionScreen() }
        else {
            var direction = prefs.getString("direction","es-cs") ?: "es-cs"
            var mode = prefs.getString("mode","choice") ?: "choice"
            label("Směr překladu")
            val dirs = RadioGroup(this)
            listOf("es-cs" to "Španělština → čeština", "cs-es" to "Čeština → španělština").forEach { (key,title) ->
                val r = RadioButton(this).apply { id = android.view.View.generateViewId(); text = title; tag = key }; dirs.addView(r); if(key==direction) dirs.check(r.id)
            }
            dirs.setOnCheckedChangeListener { g,id -> direction = g.findViewById<RadioButton>(id).tag as String }; panel.addView(dirs)
            label("Způsob odpovědi")
            val modes = RadioGroup(this)
            listOf("choice" to "Výběr ze tří", "write" to "Ruční psaní").forEach { (key,title) ->
                val r = RadioButton(this).apply { id = android.view.View.generateViewId(); text = title; tag = key }; modes.addView(r); if(key==mode) modes.check(r.id)
            }
            modes.setOnCheckedChangeListener { g,id -> mode = g.findViewById<RadioButton>(id).tag as String }; panel.addView(modes)
            button("Zahájit test · 20 slovíček") {
                prefs.edit().putString("direction",direction).putString("mode",mode).apply()
                if(store.start(direction,mode,day())!=null) questionScreen() else label("Dnes nemáš žádná slovíčka k opakování.")
            }
        }
        button("Slovník") { dictionaryScreen() }
        button("Nastavení a výsledky") { settingsScreen() }
    }
    private fun dictionaryScreen() {
        screen(); label("Slovník",28f)
        val input=EditText(this).apply { hint="Španělsky nebo česky"; setSingleLine(true) }; panel.addView(input)
        val results=TextView(this).apply { textSize=17f }
        button("Vyhledat") { results.text=store.search(input.text.toString()).joinToString("\n\n").ifBlank { "Žádný výsledek" } }
        button("Domů") { home() }; panel.addView(results)
    }
    private fun settingsScreen() {
        screen(); label("Nastavení a výsledky",26f); label(store.statistics())
        button("Změnit jméno") { nameScreen() }
        button("Exportovat zálohu") { startActivityForResult(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply { type="application/json"; addCategory(android.content.Intent.CATEGORY_OPENABLE); putExtra(android.content.Intent.EXTRA_TITLE,"spanelstina-zaloha.json") }, 41) }
        button("Obnovit zálohu") { android.app.AlertDialog.Builder(this).setMessage("Obnova nahradí současné výsledky. Pokračovat?").setNegativeButton("Zrušit",null).setPositiveButton("Obnovit") { _,_ -> startActivityForResult(android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply { type="application/json"; addCategory(android.content.Intent.CATEGORY_OPENABLE) },42) }.show() }
        button("Exportovat označené překlady") { startActivityForResult(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply { type="application/json"; addCategory(android.content.Intent.CATEGORY_OPENABLE); putExtra(android.content.Intent.EXTRA_TITLE,"spanelstina-chyby.json") },43) }
        button("Domů") { home() }
    }
    private fun report(q: Question) {
        val input = EditText(this).apply { hint="Co je podle tebe špatně? (nepovinné)" }
        android.app.AlertDialog.Builder(this).setTitle("Označit překlad").setView(input).setNegativeButton("Zrušit",null).setPositiveButton("Uložit") { _,_ ->
            val reports = org.json.JSONArray(prefs.getString("reports","[]"))
            reports.put(org.json.JSONObject().put("id",q.id).put("prompt",q.prompt).put("answers",org.json.JSONArray(q.answers)).put("note",input.text.toString().take(1000)))
            prefs.edit().putString("reports",reports.toString()).apply()
            Toast.makeText(this,"Označeno pouze v telefonu",Toast.LENGTH_SHORT).show()
        }.show()
    }
    private fun questionScreen() {
        val a = store.active() ?: run { home(); return }
        if(a.position==a.ids.size) { summary(a); return }
        val q = store.question(a.ids[a.position]); screen(); label("Otázka ${a.position+1} / ${a.ids.size}"); label(q.prompt,30f)
        fun submit(result: Result) {
            store.answer(a.position,result,day()); screen()
            label(when(result) { Result.CORRECT -> "Správně!"; Result.PARTIAL -> "Téměř správně"; Result.WRONG -> "Příště to zvládneš" },26f)
            label("Správná odpověď: ${q.answers.joinToString(" / ")}")
            button("Označit překlad") { report(q) }; button("Pokračovat") { questionScreen() }; button("Domů") { home() }
        }
        if(a.mode=="choice") q.options.forEachIndexed { index,option -> button(option) { submit(if(index==q.correctIndex) Result.CORRECT else Result.WRONG) } }
        else {
            val input = EditText(this).apply { hint = "Napiš překlad"; setSingleLine(true) }; panel.addView(input)
            button("Ověřit") { if(input.text.isNotBlank()) submit(Session.grade(input.text.toString(),q.answers,a.direction=="cs-es",if(a.direction=="cs-es") store.articles(q.answers) else emptyMap())) else input.error="Napiš odpověď nebo zvol Nevím" }
        }
        button("Nevím") { submit(Result.WRONG) }; button("Domů") { home() }
    }
    private fun summary(a: ActiveTest) {
        screen(); label("Test dokončen",28f); label("Správně: ${a.results.count { it=="CORRECT" }} / ${a.ids.size}"); label("Částečně: ${a.results.count { it=="PARTIAL" }}")
        a.ids.zip(a.results).filter { it.second!="CORRECT" }.forEach { (id,_) -> val q=store.question(id); label("${q.prompt} — ${q.answers.joinToString(" / ")}",16f) }
        if(a.results.any { it!="CORRECT" }) button("Procvičit chyby") { if(store.retry(a)) questionScreen() }
        button("Domů") { store.finish(); home() }
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(resultCode != RESULT_OK || requestCode !in 41..43) return
        val uri = data?.data ?: return
        try {
            if(requestCode == 43) {
                contentResolver.openOutputStream(uri)?.use { it.write(prefs.getString("reports","[]").orEmpty().toByteArray(Charsets.UTF_8)) } ?: error("Nelze otevřít soubor")
            } else if(requestCode == 41) {
                val backup = org.json.JSONObject().put("version",1).put("name",prefs.getString("name", "")).put("learning",store.exportData())
                contentResolver.openOutputStream(uri)?.use { it.write(backup.toString().toByteArray(Charsets.UTF_8)) } ?: error("Nelze otevřít soubor")
            } else {
                val bytes = contentResolver.openInputStream(uri)?.use { stream ->
                    val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192)
                    while(true) { val n=stream.read(buf); if(n<0) break; require(out.size()+n<=32*1024*1024); out.write(buf,0,n) }; out.toByteArray()
                } ?: error("Nelze otevřít soubor")
                val backup = org.json.JSONObject(String(bytes,Charsets.UTF_8)); require(backup.getInt("version")==1)
                val name=backup.getString("name"); require(name.isNotBlank())
                store.restoreData(backup.getJSONObject("learning")); prefs.edit().putString("name",name).apply()
            }
            Toast.makeText(this,"Hotovo",Toast.LENGTH_SHORT).show(); home()
        } catch(e: Exception) { Toast.makeText(this,"Záloha se nepodařila: ${e.message}",Toast.LENGTH_LONG).show() }
    }
    override fun onBackPressed() { home() }
}
