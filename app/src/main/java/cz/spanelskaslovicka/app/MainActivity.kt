package cz.spanelskaslovicka.app

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.LocaleList
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.util.Calendar
import java.util.Locale
import java.text.DateFormat

class MainActivity : Activity() {
    private val store by lazy { LearningStore(this) }
    private val backups by lazy { Backup(store) }
    private lateinit var panel: LinearLayout
    private val night get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private fun color(light: String, dark: String) = Color.parseColor(if (night) dark else light)
    private val accent get() = color("#126446", "#83DFB4")
    private val ink get() = color("#172E27", "#EDF6F1")
    private val paper get() = color("#F6F9F6", "#121B18")
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun day(): Long = Calendar.getInstance().let { (it.timeInMillis + it.get(Calendar.ZONE_OFFSET) + it.get(Calendar.DST_OFFSET)) / 86400000L }
    private var atHome = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!night) setTheme(android.R.style.Theme_Material_Light_NoActionBar)
        window.statusBarColor = Color.rgb(19,63,49)
        home()
    }

    override fun onDestroy() {
        store.close()
        super.onDestroy()
    }

    private fun screen() {
        atHome = false
        currentFocus?.let { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(it.windowToken,0) }
        val pad = dp(20)
        val side = maxOf(pad, (resources.displayMetrics.widthPixels - dp(580)) / 2)
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(side,pad,side,pad)
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(paper); addView(panel) })
    }

    private fun label(value: String, size: Float = 18f, tint: Int = ink) {
        panel.addView(TextView(this).apply {
            text = value
            textSize = size
            setTextColor(tint)
            setPadding(0,dp(6),0,dp(6))
            if (size >= 24f) setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        })
    }

    private fun shape(fill: Int) = GradientDrawable().apply {
        cornerRadius = dp(15).toFloat()
        setColor(fill)
    }

    private fun button(value: String, primary: Boolean = false, action: () -> Unit) {
        val owner = panel
        panel.addView(Button(this).apply {
            text = value
            isAllCaps = false
            textSize = 17f
            minHeight = dp(48)
            setPadding(dp(14),dp(10),dp(14),dp(10))
            elevation = 0f
            setTextColor(if (primary) paper else ink)
            background = android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(0x3367AC88), shape(if (primary) accent else color("#E3EFE8","#233930")), null)
            setOnClickListener { if (panel === owner) action() }
        }, LinearLayout.LayoutParams(-1,-2).apply { setMargins(0,dp(4),0,dp(4)) })
    }

    private fun progress(a: ActiveTest) {
        label("${if(a.practice) "Procvičení" else "Test"} · ${a.position} z ${a.ids.size} hotovo",16f,accent)
        panel.addView(ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply {
            max = a.ids.size
            progress = a.position
            progressTintList = ColorStateList.valueOf(accent)
        })
    }

    private fun notice(message: String) = Toast.makeText(this,message,Toast.LENGTH_LONG).show()
    private fun confirm(title: String, message: String, yes: String, action: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("Zrušit",null)
            .setPositiveButton(yes) { _,_ -> action() }.show()
    }

    private fun nameScreen() {
        screen()
        label("¡Hola!", 28f)
        label("Jak se jmenuješ?")
        val profile = store.profile()
        val input = EditText(this).apply { hint = "Tvoje jméno"; setSingleLine(true); setText(profile.getString("name")) }
        panel.addView(input)
        button("Uložit", true) {
            val n = input.text.toString().trim()
            if(n.isNotEmpty()) { store.saveProfile(profile.put("name",n)); home() }
            else input.error = "Zadej jméno"
        }
    }

    private fun select(options: List<Pair<String,String>>, current: String, changed: (String) -> Unit) {
        val group = RadioGroup(this)
        for ((key,title) in options) {
            val radio = RadioButton(this).apply {
                id = View.generateViewId()
                text = title
                textSize = 17f
                setTextColor(ink)
                minHeight = dp(48)
                buttonTintList = ColorStateList.valueOf(accent)
                tag = key
            }
            group.addView(radio)
            if (key == current) group.check(radio.id)
        }
        group.setOnCheckedChangeListener { g,id -> changed(g.findViewById<RadioButton>(id).tag as String) }
        panel.addView(group)
    }

    private fun home() {
        val profile = store.profile()
        val name = profile.getString("name")
        if(name.isBlank()) { nameScreen(); return }
        screen()
        atHome = true
        label("¡Hola, $name!",28f)
        if (store.reconcile() > 0) notice("Nedostupné otázky byly přeskočeny. Historie zůstala zachována.")
        val active = store.active()
        if (active != null) {
            progress(active)
            button(if (active.position < active.ids.size) "Pokračovat v testu" else "Zobrazit výsledky",true) { questionScreen() }
        }
        val mode = profile.getString("mode")
        label("Způsob odpovědi",16f,accent)
        select(listOf("choice" to "Výběr ze tří", "write" to "Ruční psaní"),mode) {
            store.saveProfile(profile.put("mode",it))
            home()
        }
        label("Směr překladu",16f,accent)
        select(listOf("es-cs" to "Španělština → čeština", "cs-es" to "Čeština → španělština",
            "mixed" to "Oba směry"),profile.getString(mode)) { store.saveProfile(profile.put(mode,it)) }
        fun begin(practice: Boolean) {
            fun start() {
                if (store.start(profile.getString(mode), mode, day(), practice) != null) questionScreen()
                else notice(if(practice) "V tomto režimu zatím nejsou žádná známá slovíčka." else "Dnes už není co opakovat.")
            }
            if (active != null && active.position < active.ids.size)
                confirm("Ukončit rozpracovaný test?", "Dosavadní odpovědi zůstanou uložené.", "Zahájit nový") { start() }
            else start()
        }
        button(if (active == null) "Zahájit test · 20 slovíček" else "Nový test",active==null) { begin(false) }
        button("Procvičit známá slovíčka") { begin(true) }
        button("Slovník") { dictionaryScreen() }
        button("Nastavení a výsledky") { settingsScreen() }
    }
    private fun dictionaryScreen() {
        screen(); label("Slovník",28f)
        val input=EditText(this).apply { hint="Španělsky nebo česky"; setSingleLine(true) }; panel.addView(input)
        val results=TextView(this).apply { textSize=17f }
        button("Vyhledat") { results.text=store.lexicon.search(input.text.toString()).joinToString("\n\n").ifBlank { "Žádný výsledek" } }
        button("Domů") { home() }; results.setTextColor(ink); panel.addView(results)
    }
    private fun settingsScreen() {
        screen(); label("Nastavení a výsledky",26f); label(store.statistics())
        button("Změnit jméno") { nameScreen() }
        button("Exportovat zálohu") { startActivityForResult(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply { type="application/json"; addCategory(android.content.Intent.CATEGORY_OPENABLE); putExtra(android.content.Intent.EXTRA_TITLE,"spanelstina-zaloha.json") }, 41) }
        button("Obnovit zálohu") {
            startActivityForResult(android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
                type="application/json"
                addCategory(android.content.Intent.CATEGORY_OPENABLE)
            },42)
        }
        if (store.readableDatabase.rawQuery("SELECT 1 FROM recovery LIMIT 1",null).use { it.moveToFirst() })
            button("Vrátit poslední obnovu") { runCatching { preview(checkNotNull(backups.recovery())) }.onFailure { notice("Kopii nelze načíst.") } }
        button("Zdroje a licence") {
            screen()
            label("Zdroje a licence",26f)
            button("Domů") { home() }
            label(assets.open("LICENCE_A_ZDROJE.txt").bufferedReader().use { it.readText() },16f)
        }
        button("Exportovat označené překlady") { startActivityForResult(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply { type="application/json"; addCategory(android.content.Intent.CATEGORY_OPENABLE); putExtra(android.content.Intent.EXTRA_TITLE,"spanelstina-chyby.json") },43) }
        button("Domů") { home() }
    }
    private fun report(q: Question) {
        val input = EditText(this).apply { hint="Co je podle tebe špatně? (nepovinné)" }
        android.app.AlertDialog.Builder(this).setTitle("Označit překlad").setView(input).setNegativeButton("Zrušit",null).setPositiveButton("Uložit") { _,_ ->
            val profile = store.profile()
            val reports = profile.getJSONArray("reports")
            reports.put(org.json.JSONObject().put("time",System.currentTimeMillis()).put("id",q.id).put("prompt",q.prompt).put("answers",org.json.JSONArray(q.answers)).put("note",input.text.toString().take(1000)))
            store.saveProfile(profile)
            Toast.makeText(this,"Označeno pouze v telefonu",Toast.LENGTH_SHORT).show()
        }.show()
    }
    private fun questionScreen() {
        val a = store.active() ?: run { home(); return }
        if(a.position==a.ids.size) { summary(a); return }
        val q = store.lookup(a.ids[a.position]) ?: return home()
        screen()
        progress(a)
        val spanish = q.direction == "cs-es"
        label(if (spanish) "Přelož do španělštiny" else "Přelož do češtiny", 16f, accent)
        label("Otázka ${a.position+1} / ${a.ids.size}"); label(q.prompt,30f)
        fun submit(result: Result) {
            if (!store.answer(a,result,day())) return
            screen()
            when(result) {
                Result.CORRECT -> label("Správně!",26f,accent)
                Result.PARTIAL -> label("Částečně správně",26f,color("#975000","#FFCD75"))
                Result.WRONG -> label("Odpověď nerozpoznána",26f,color("#AE3438","#FFAAA7"))
                Result.UNKNOWN -> label("Nevím · k opakování",26f)
            }
            label("Správná odpověď: ${q.answers.joinToString(" / ")}")
            button("Označit překlad") { report(q) }; button("Pokračovat") { questionScreen() }; button("Domů") { home() }
        }
        if(a.mode=="choice") q.options.forEachIndexed { index,option -> button(option) { submit(if(index==q.correctIndex) Result.CORRECT else Result.WRONG) } }
        else {
            val input = EditText(this).apply { hint = "Napiš překlad"
                setSingleLine(true)
                if (android.os.Build.VERSION.SDK_INT >= 24)
                    imeHintLocales = LocaleList(Locale.forLanguageTag(if (spanish) "es-ES" else "cs-CZ"))
                 }; panel.addView(input)
            button("Ověřit") { if(input.text.isNotBlank()) submit(Session.grade(input.text.toString(),q.answers,spanish,if(spanish) store.articles(q.answers) else emptyMap())) else input.error="Napiš odpověď nebo zvol Nevím" }
        }
        button("Nevím") { submit(Result.UNKNOWN) }; button("Domů") { home() }
    }
    private fun summary(a: ActiveTest) {
        screen(); label(if (a.practice) "Procvičení dokončeno" else "Test dokončen",28f); label("Správně: ${a.results.count { it=="CORRECT" }} / ${a.ids.size}"); label("Částečně: ${a.results.count { it=="PARTIAL" }}")
        a.ids.zip(a.results).filter { it.second!="CORRECT" }.forEach { (id,_) -> val q=store.lookup(id) ?: return@forEach; label("${q.prompt} — ${q.answers.joinToString(" / ")}",16f) }
        if(a.results.any { it!="CORRECT" }) button("Procvičit chyby") { if(store.retry(a)) questionScreen() }
        button("Domů") { store.finish(); home() }
    }
    private fun preview(snapshot: Snapshot) {
        val date = snapshot.created?.let { DateFormat.getDateTimeInstance().format(java.util.Date(it)) } ?: "neuvedeno"
        val count = snapshot.learning.getJSONArray("history").length()
        val dictionary = snapshot.dictionary?.take(12) ?: "neuveden"
        val details = "Profil: ${snapshot.profile.getString("name")}\nDatum: $date\nOdpovědí: $count\n" +
            "Formát: ${snapshot.version} · slovník: $dictionary\n" +
            (if (snapshot.version == 1) "Stará záloha nemá kontrolní součet. Nastavení a hlášení zůstanou místní.\n" else "") +
            "Nahradit současná data? Před obnovou se uloží bezpečnostní kopie."
        confirm("Obnovit zálohu?", details, "Obnovit") {
            try {
                val removed = backups.restore(snapshot)
                notice(if (removed == 0) "Záloha obnovena" else "Obnoveno. Přeskočené otázky: $removed")
                home()
            } catch (e: Exception) { notice("Obnova se nezdařila.") }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(resultCode != RESULT_OK || requestCode !in 41..43) return
        val uri = data?.data ?: return
        try {
            if (requestCode == 42) {
                preview(checkNotNull(contentResolver.openInputStream(uri)).use { backups.read(it) })
            } else {
                val bytes = if (requestCode == 43) store.profile().getJSONArray("reports").toString().toByteArray()
                    else backups.encode()
                checkNotNull(contentResolver.openOutputStream(uri,"wt")).use { it.write(bytes) }
                notice("Uloženo")
                home()
            }
        } catch(e: Exception) { notice("Soubor se nepodařilo zpracovat. Zkontrolujte formát a integritu.") }
    }

    override fun onBackPressed() {
        if (atHome || store.profile().getString("name").isBlank()) super.onBackPressed() else home()
    }
}
