package cz.spanelskaslovicka.app

import android.app.Activity
import android.app.AlertDialog
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.os.LocaleList
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.util.Calendar
import java.util.Locale
import java.text.DateFormat

class MainActivity : Activity() {
    private val speech by lazy { Pronunciation(this) }
    private val authors = "Autoři aplikace: Petr Boštík a Ferda"
    private val store by lazy { LearningStore(this) }
    private val backups by lazy { Backup(store) }
    private lateinit var panel: LinearLayout
    private lateinit var ui: Azulejo
    private var night = false
    private val ink get() = ui.ink
    private fun color(light: String, dark: String) = Color.parseColor(if (night) dark else light)
    private fun applyAppearance() {
        night = when (store.profile().optString("theme","system")) {
            "dark" -> true
            "light" -> false
            else -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
        setTheme(if (night) android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar)
    }
    private fun day(): Long = Calendar.getInstance().let { (it.timeInMillis + it.get(Calendar.ZONE_OFFSET) + it.get(Calendar.DST_OFFSET)) / 86400000L }
    private var atHome = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyAppearance()
        home()
    }

    private var showingSpeech = false
    override fun onResume() {
        super.onResume()
        if (showingSpeech) speechSettings()
    }

    override fun onPause() {
        speech.close()
        super.onPause()
    }

    private var importDialog: AlertDialog? = null

    private var preparing: AlertDialog? = null

    // Build the offline indexes off the UI thread, before replacing any existing test.
    private fun withChoices(mode: String, source: String, direction: String, practice: Boolean? = null,
                            ready: (ActiveTest?) -> Unit) {
        if (mode!="choice" && practice==null) return ready(null)
        if (preparing!=null) return
        preparing = AlertDialog.Builder(this).setMessage("Připravuji test…").setCancelable(false).show()
        Thread {
            val result = runCatching {
                if (mode=="choice") store.prepareChoices(source,direction)
                practice?.let { store.plan(direction,mode,day(),it) }
            }
            runOnUiThread {
                preparing?.dismiss()
                preparing = null
                if (isDestroyed || isFinishing) store.close()
                else if (result.isSuccess) ready(result.getOrNull())
                else notice("Nepodařilo se připravit test.")
            }
        }.start()
    }

    override fun onDestroy() {
        importDialog?.dismiss()
        speech.close()
        if (preparing==null) store.close() else preparing?.dismiss()
        super.onDestroy()
    }

    private fun activeLanguage() = store.books.language(store.profile().optString("source","general"))

    private val apkVersion by lazy {
        val info = packageManager.getPackageInfo(packageName,0)
        "${info.versionName} (${info.versionCode})"
    }

    private fun screen(name: String? = null, language: Language = activeLanguage()) {
        speech.stop()
        showingSpeech = false
        atHome = name != null
        currentFocus?.let { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(it.windowToken,0) }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(root) }
        ui = Azulejo(this,root,night,name,language)
        panel = ui.body
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ui.paper)
            addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
            addView(TextView(this@MainActivity).apply {
                text = apkVersion
                textSize = 12f
                setTextColor(ink)
                gravity = android.view.Gravity.END
                val pad = (resources.displayMetrics.density*8).toInt()
                setPadding(pad,0,pad,pad/2)
            },LinearLayout.LayoutParams(-1,-2))
        })
    }

    private fun label(value: String, size: Float = 18f, tint: Int = ink) = ui.label(value,size,tint)
    private fun button(value: String, primary: Boolean = false, action: () -> Unit) =
        ui.button(value,primary,action)

    private fun notice(message: String) = Toast.makeText(this,message,Toast.LENGTH_LONG).show()
    private fun confirm(title: String, message: String, yes: String, action: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("Zrušit",null)
            .setPositiveButton(yes) { _,_ -> action() }.show()
    }

    private fun nameScreen() {
        screen()
        label(getString(R.string.app_name), 26f)
        label("Jak se jmenuješ?")
        val profile = store.profile()
        val input = ui.input().apply { hint = "Tvoje jméno"; setSingleLine(true); setText(profile.getString("name")) }
        panel.addView(input)
        button("Uložit", true) {
            val n = input.text.toString().trim()
            if(n.isNotEmpty()) { store.saveProfile(profile.put("name",n)); home() }
            else input.error = "Zadej jméno"
        }
    }

    private fun lessons(book: Book, profile: org.json.JSONObject) {
        val ids = book.lessons.keys.toList()
        val saved = book.selection(profile)
        val checked = BooleanArray(ids.size) { ids[it] in saved }
        val dialog = AlertDialog.Builder(this).setTitle("Vyber lekce")
            .setMultiChoiceItems(book.lessons.values.toTypedArray(), checked) { _, i, on -> checked[i] = on }
            .setNeutralButton("Vše", null).setNegativeButton("Žádné", null)
            .setPositiveButton("Použít") { _, _ ->
                val selected = ids.filterIndexed { i, _ -> checked[i] }
                store.saveProfile(profile.put("lessons:${book.key}", org.json.JSONArray(selected)))
                home()
            }.show()
        fun mark(on: Boolean) {
            for (i in ids.indices) {
                checked[i] = on
                dialog.listView.setItemChecked(i,on)
            }
        }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { mark(true) }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener { mark(false) }
    }

    private fun home() {
        val profile = store.profile()
        val name = profile.getString("name")
        if(name.isBlank()) { nameScreen(); return }
        screen(name)
        if (store.reconcile() > 0) notice("Nedostupné otázky byly přeskočeny. Historie zůstala zachována.")
        val active = store.active()
        if (active != null) ui.resume(active) {
            val key = active.ids.first().substringBefore(':',"general")
            withChoices(active.mode,key,active.direction) { questionScreen() }
        }
        val book = store.books.selected(profile)
        // Preserve the effective selection from a pre-0.8.1 profile on first use.
        if (!profile.has("direction")) {
            val previous = profile.getString("mode")
            val dir = when {
                book == null -> profile.getString(previous)
                previous == "write" -> "cs-es"
                else -> profile.optString("bookDirection","es-cs")
            }
            store.saveProfile(profile.put("direction",dir))
        }
        val catalog = store.books
        val source = book?.key ?: "general"
        val language = catalog.language(source)
        val languages = catalog.titles.keys.map(catalog::language).distinctBy { it.id }
        if (languages.size > 1) ui.picker("Jazyk · ${language.name}  ▾") {
            AlertDialog.Builder(this).setTitle("Vyber jazyk")
                .setItems(languages.map { it.name }.toTypedArray()) { _, i ->
                    val id = languages[i].id
                    val choices = catalog.titles.keys.filter { catalog.language(it).id == id }
                    val last = profile.optString("last:$id")
                    profile.put("last:${language.id}",source)
                    store.saveProfile(profile.put("source",if (last in choices) last else choices.first()))
                    home()
                }.show()
        }
        val sources = catalog.titles.filterKeys { catalog.language(it).id == language.id }
        ui.picker("Zdroj · ${sources[source]}  ▾") {
            AlertDialog.Builder(this).setTitle("Zdroj slovíček")
                .setItems(sources.values.toTypedArray()) { _, i ->
                    store.saveProfile(profile.put("source",sources.keys.elementAt(i)))
                    home()
                }.show()
        }
        if (book != null && book.hasLessons) {
            val selected = book.selection(profile)
            val summary = when (selected.size) {
                0 -> "Vyber lekce"
                1 -> book.lessons.getValue(selected.first())
                else -> "Vybrané skupiny: ${selected.size} z ${book.lessons.size}"
            }
            ui.picker("$summary  ▾") { lessons(book,profile) }
        }
        val mode = profile.getString("mode")
        ui.select("Způsob odpovědi", R.drawable.ceramic_pen_line, true,
            listOf("choice" to "Výběr ze tří", "write" to "Ruční psaní"),mode) {
            store.saveProfile(profile.put("mode",it))
            home()
        }
        val directions = listOf("es-cs" to "${language.name} → čeština", "cs-es" to "Čeština → ${language.name.lowercase(Locale.forLanguageTag("cs"))}",
            "mixed" to "Oba směry")
        ui.select("Směr překladu", R.drawable.ceramic_arrow_left_right, false, directions,
            profile.getString("direction")) { store.saveProfile(profile.put("direction",it)) }
        fun begin(practice: Boolean) {
            if (book != null && book.hasLessons && book.selection(profile).isEmpty()) {
                lessons(book, profile)
                return
            }
            fun start() = withChoices(mode,source,profile.getString("direction"),practice) { plan ->
                if (store.install(plan) != null) questionScreen()
                else notice(if (mode=="choice") "Chybí další vhodné trojice. Zkus ruční psaní." else if(practice) "V tomto režimu zatím nejsou žádná známá slovíčka." else "Dnes už není co opakovat.")
            }
            if (active != null && active.position < active.ids.size)
                confirm("Ukončit rozpracovaný test?", "Dosavadní odpovědi zůstanou uložené.", "Zahájit nový") { start() }
            else start()
        }
        ui.actions(active != null, ::begin, ::dictionaryScreen, ::settingsScreen)
        label(authors,13f,color("#465E7B","#B2C7E0"))
    }
    private fun dictionaryScreen() {
        screen(); label("Slovník",28f)
        val language = activeLanguage()
        val input=ui.input().apply { hint="${language.name} nebo čeština"; setSingleLine(true) }; panel.addView(input)
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val book = store.books.selected(store.profile())
        button("Vyhledat") {
            speech.stop()
            results.removeAllViews()
            val query = input.text.toString()
            val general = if (language.id == store.books.language("general").id)
                store.lexicon.search(query) else emptyList()
            val matches = (book?.search(query).orEmpty() + general).distinct()
            if (matches.isEmpty()) results.addView(TextView(this).apply {
                text = "Žádný výsledek"
                setTextColor(ink)
            })
            for (line in matches) results.addView(ui.spokenRow(line,17f,ink) {
                play(line.substringBefore(" — "),language)
            })
        }
        button("Domů") { home() }
        panel.addView(results)
    }

    private fun voiceHelp(language: Language) {
        AlertDialog.Builder(this).setTitle("Offline výslovnost")
            .setMessage("V nastavení Androidu vyhledej Převod textu na řeč. U zvoleného modulu otevři ozubené kolečko a instalaci hlasových dat. Stáhni hlas pro jazyk ${language.name} (${language.voices.joinToString()}). Po návratu zkus hlas znovu.")
            .setNegativeButton("Zavřít",null)
            .setPositiveButton("Nastavení Androidu") { _,_ ->
                val intent = android.content.Intent("com.android.settings.TTS_SETTINGS")
                if (intent.resolveActivity(packageManager) != null)
                    runCatching { startActivity(intent) }.onFailure { notice("Otevři nastavení Androidu ručně.") }
                else startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS))
            }.show()
    }

    private fun play(text: String, language: Language, automatic: Boolean = false) {
        speech.play(text,language.speechSettings(store.profile())) { success ->
            if (!success && !isFinishing && !isDestroyed) {
                if (automatic) notice("Hlas není dostupný. Zkontroluj nastavení výslovnosti.")
                else voiceHelp(language)
            }
        }
    }

    private fun speechSettings() {
        screen()
        showingSpeech = true
        label("Výslovnost",26f)
        val p = store.profile()
        val language = activeLanguage()
        val options = language.speechSettings(p)
        label(language.name,18f)
        val status = TextView(this).apply {
            text = "Hledám offline hlasy…"
            setTextColor(ink)
            textSize = 16f
        }
        panel.addView(status)
        val voices = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(voices)
        val regions = language.voices.map { tag ->
            val country = Locale.forLanguageTag(tag).getDisplayCountry(Locale.forLanguageTag("cs"))
            tag to if (country.isBlank()) tag else "$country ($tag)"
        }
        speech.available(language.voices) { available ->
            status.text = if (available.isEmpty()) "Žádný dostupný offline hlas."
                else "Dostupné offline: " + available.joinToString()
            val installed = regions.filter { it.first in available }
            if (installed.isNotEmpty()) {
                ui.select("Hlas",R.drawable.ceramic_speaker,false,installed,options.region,voices) {
                    speech.stop()
                    store.saveProfile(p.put(language.voiceKey,it))
                }
            }
        }
        ui.select("Rychlost",R.drawable.ceramic_speaker,false,
            listOf("normal" to "Normální","slow" to "Pomalejší"),if (options.slow) "slow" else "normal") {
            store.saveProfile(p.put("speechSlow",it=="slow"))
        }
        ui.select("Přehrát po vyhodnocení",R.drawable.ceramic_play,false,
            listOf("off" to "Vypnuto","on" to "Zapnuto"),if (options.automatic) "on" else "off") {
            store.saveProfile(p.put("speechAuto",it=="on"))
        }
        button("Vyzkoušet hlas",true) { play(language.sample,language) }
        button("Jak nainstalovat hlas") { voiceHelp(language) }
        button("Zpět do nastavení") { settingsScreen() }
        button("Domů") { home() }
    }

    private fun settingsScreen() {
        screen()
        label("Nastavení a výsledky",26f)
        val profile = store.profile()
        ui.select("Vzhled", R.drawable.ceramic_settings, false,
            listOf("system" to "Podle systému","light" to "Světlý","dark" to "Tmavý"),
            profile.optString("theme","system")) {
            store.saveProfile(profile.put("theme",it))
            applyAppearance()
            settingsScreen()
        }
        button("Výslovnost") { speechSettings() }
        button("Jazykové balíčky") { packagesScreen() }
        button("Změnit jméno") { nameScreen() }
        button("Exportovat zálohu") { startActivityForResult(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply { type="application/json"; addCategory(android.content.Intent.CATEGORY_OPENABLE); putExtra(android.content.Intent.EXTRA_TITLE,"klabosnik-zaloha.json") }, 41) }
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
            store.profile().optJSONObject("lex")?.let {
                label("Slovník v"+it.getInt("version")+" · "+it.getString("source")+"\n"+it.getString("license"),16f)
            }
            button("Domů") { home() }
            for ((id,title) in store.books.titles) {
                val credits = store.books.credits(id)
                if (credits.isNotBlank()) button("${store.books.language(id).name} · $title") {
                    screen()
                    label(title,24f)
                    button("Zpět do nastavení") { settingsScreen() }
                    label(credits,16f)
                }
            }
            label(assets.open("LICENCE_A_ZDROJE.txt").bufferedReader().use { it.readText() },16f)
        }
        button("Exportovat označené překlady") { startActivityForResult(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply { type="application/json"; addCategory(android.content.Intent.CATEGORY_OPENABLE); putExtra(android.content.Intent.EXTRA_TITLE,"klabosnik-chyby.json") },43) }
        button("Domů") { home() }
        label("O aplikaci",21f)
        label("${getString(R.string.app_name)} · $apkVersion",15f)
        label(authors,14f)
        label("Výsledky",24f)
        label(store.statistics(),16f)
    }
    private val exports = mapOf(45 to "PACKAGES.md",46 to "examples/dictionary.zip",
        47 to "examples/phrases.zip",48 to "examples/book.zip")

    private fun exportPackageFile(request: Int) {
        val path = exports.getValue(request)
        startActivityForResult(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply {
            type = if (path.endsWith(".zip")) "application/zip" else "text/markdown"
            addCategory(android.content.Intent.CATEGORY_OPENABLE)
            putExtra(android.content.Intent.EXTRA_TITLE,path.substringAfterLast('/'))
        },request)
    }

    private fun packagesScreen() {
        screen()
        label("Jazykové balíčky",26f)
        val layer = store.profile().optJSONObject("lex")
        label(Packages.coverage(layer,store.lexicon.lex),16f)
        button("Přidat nebo aktualizovat ze ZIP",true) {
            startActivityForResult(android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
                type="application/zip"
                addCategory(android.content.Intent.CATEGORY_OPENABLE)
            },44)
        }
        button("Zpět do nastavení") { settingsScreen() }
        label("Tvorba balíčků",20f)
        button("Uložit specifikaci") { exportPackageFile(45) }
        button("Kopírovat zadání pro AI") {
            val text = assets.open("PACKAGES.md").bufferedReader().use { it.readText() }
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Klábosník",text))
            notice("Zkopírováno včetně specifikace.")
        }
        button("Uložit vzor slovníku") { exportPackageFile(46) }
        button("Uložit vzor frází") { exportPackageFile(47) }
        button("Uložit vzor učebnice") { exportPackageFile(48) }
        for ((key,title) in store.books.titles) label("${store.books.language(key).name} · $title",16f)
    }

    private fun importPackage(uri: android.net.Uri) {
        val profile = store.profile()
        importDialog = AlertDialog.Builder(this).setMessage("Kontroluji obsah balíčku…")
            .setCancelable(false).show()
        Thread {
            var preview = ""
            val result = runCatching {
                checkNotNull(contentResolver.openInputStream(uri)).use { Packages.importZip(profile,it) }.also {
                    if (it.optJSONObject("lex")?.optInt("version")!=profile.optJSONObject("lex")?.optInt("version"))
                        preview = Packages.coverage(it.getJSONObject("lex"),store.lexicon.validate(it))
                }
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                importDialog?.dismiss()
                importDialog = null
                val updated = result.getOrNull()
                if (updated == null) {
                    val cause = result.exceptionOrNull()
                    notice(when (cause) {
                        is Packages.Rejected -> cause.message!!
                        is java.io.IOException, is SecurityException -> "Soubor nelze přečíst. Zkontroluj přístup."
                        else -> "Neplatná struktura, identifikátory nebo obsah balíčku."
                    })
                    return@runOnUiThread
                }
                val lex=updated.optJSONObject("lex")
                if (lex!=null && lex.getInt("version")!=profile.optJSONObject("lex")?.optInt("version")) {
                    if (store.active()!=null) {
                        notice("Před aktualizací slovníku dokonči rozpracovaný test.")
                        return@runOnUiThread
                    }
                    confirm("Aktualizovat obecný slovník?", preview+"\n"+lex.getString("source")+
                        "\nPoužij pouze důvěryhodný soubor. Předchozí doplněk bude nahrazen. Historie zůstane uložená.", "Nainstalovat") {
                        runCatching { store.saveProfile(updated) }.onSuccess {
                            notice("Slovník aktualizován na verzi "+lex.getInt("version")+".")
                            recreate()
                        }
                            .onFailure { notice("Slovník nelze aktualizovat.") }
                    }
                    return@runOnUiThread
                }
                val before = profile.optJSONArray("packages") ?: org.json.JSONArray()
                val versions = (0 until before.length()).associate {
                    val source = before.getJSONObject(it)
                    source.getString("package_id") to source.getInt("version")
                }
                val after = updated.getJSONArray("packages")
                val summary = (0 until after.length()).mapNotNull {
                    val source = after.getJSONObject(it)
                    val previous = versions[source.getString("package_id")]
                    val version = source.getInt("version")
                    if (previous == version) return@mapNotNull null
                    val change = if (previous == null) "Přidat" else "Aktualizovat"
                    "$change · ${source.getJSONObject("language").getString("name")} · ${source.getString("name")} (v$version)"
                }.joinToString("\n")
                confirm("Nainstalovat balíček?", "$summary\n\nPokrok zůstane uložen.", "Nainstalovat") {
                    try {
                        store.saveProfile(updated)
                        notice("Balíček byl nainstalován.")
                        recreate()
                    } catch (_: Exception) { notice("Balíček nelze uložit.") }
                }
            }
        }.start()
    }

    private fun report(q: Question) {
        val input = ui.input().apply { hint="Co je podle tebe špatně? (nepovinné)" }
        android.app.AlertDialog.Builder(this).setTitle("Nahlásit chybný překlad").setView(input).setNegativeButton("Zrušit",null).setPositiveButton("Uložit") { _,_ ->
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
        val q = store.lookup(a.ids[a.position],a.mode=="choice") ?: return home()
        val language = store.books.language(q.id.substringBefore(':',"general"))
        screen(language = language)
        val foreignAnswer = q.direction == "cs-es"
        label(store.contextLabel(q),17f)
        label(if (foreignAnswer) "Čeština → ${language.name.lowercase(Locale.forLanguageTag("cs"))}" else "${language.name} → čeština",16f)
        label("Otázka ${a.position+1} / ${a.ids.size}",15f)
        ui.meter(a.position+1,a.ids.size)
        val promptSize = if (q.prompt.length > 50) 23f else 30f
        if (foreignAnswer) label(q.prompt,promptSize)
        else panel.addView(ui.spokenRow(q.prompt,promptSize,ink) { play(q.prompt,language) })
        fun submit(result: Result, given: String? = null) {
            if (!store.answer(a,result,day(),given)) return
            screen(language = language)
            val green = color("#17603F","#98E8BA")
            val red = color("#A12736","#FFA4AD")
            val ochre = color("#805400","#FFD177")
            when(result) {
                Result.CORRECT -> label("Správně!",26f,green)
                Result.PARTIAL -> label("Částečně správně",26f,ochre)
                Result.WRONG -> label(if (!a.practice && store.confusion(q.id,a.mode)==given?.let(Session::match) && given!=null)
                    "Opakovaná záměna" else "Nesprávně",26f,red)
                Result.UNKNOWN -> label("Nevím · k opakování",26f,ochre)
            }
            if (foreignAnswer) label(q.prompt,26f)
            else panel.addView(ui.spokenRow(q.prompt,26f,ink) { play(q.prompt,language) })
            if (given != null && result != Result.CORRECT)
                label("Tvoje odpověď: $given",18f,if (result == Result.WRONG) red else ochre)
            label("Správný překlad",16f,green)
            val answers = q.answers.joinToString(" / ")
            if (foreignAnswer) panel.addView(ui.spokenRow(answers,23f,green) { play(answers,language) })
            else label(answers,23f,green)
            if (language.speechSettings(store.profile()).automatic) play(if (foreignAnswer) answers else q.prompt,language,true)
            button(if (a.position+1 == a.ids.size) "Dokončit test" else "Další otázka",true) { questionScreen() }
            button("Domů") { home() }
            button("Nahlásit chybný překlad") { report(q) }
        }
        if(a.mode=="choice" && q.options.size==3) q.options.forEachIndexed { index,option ->
            button(option) { submit(if(index==q.correctIndex) Result.CORRECT else Result.WRONG,option) }
        } else {
            if (a.mode=="choice") label("Pro tuto starší otázku chybí podobné možnosti. Napiš překlad.",16f)
            val input = ui.input().apply {
                filters = arrayOf(android.text.InputFilter.LengthFilter(4096))
                hint = if (!foreignAnswer) "Napiš česky" else if (language.adverb.isNotBlank())
                    "Napiš ${language.adverb}" else "Odpověď · ${language.name}"
                setSingleLine(true)
                setHorizontallyScrolling(false)
                maxLines = 3
                imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                if (android.os.Build.VERSION.SDK_INT >= 24)
                    imeHintLocales = LocaleList(Locale.forLanguageTag(if (foreignAnswer) language.speechSettings(store.profile()).region else "cs-CZ"))
            }
            panel.addView(input)
            val verify = button("Ověřit",true) {
                val value = input.text.toString()
                if(value.isNotBlank()) submit(store.grade(q,value),value)
                else input.error="Napiš odpověď nebo zvol Nevím"
            }
            input.setOnEditorActionListener { _, action, _ ->
                if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) verify.performClick() else false
            }
            val scroll = panel.parent.parent as ScrollView
            scroll.addOnLayoutChangeListener { _,_,_,_,bottom,_,_,_,oldBottom ->
                if (input.hasFocus() && bottom < oldBottom) verify.post {
                    verify.requestRectangleOnScreen(android.graphics.Rect(0,0,verify.width,verify.height),true)
                }
            }
        }
        button("Nevím") { submit(Result.UNKNOWN) }
        button("Domů") { home() }
    }
    private fun summary(a: ActiveTest) {
        screen(); label(if (a.practice) "Procvičení dokončeno" else "Test dokončen",28f); label("Správně: ${a.results.count { it=="CORRECT" }} / ${a.ids.size}"); label("Částečně: ${a.results.count { it=="PARTIAL" }}")
        a.ids.zip(a.results).filter { it.second!="CORRECT" }.forEach { (id,_) -> val q=store.lookup(id,false) ?: return@forEach; label("${q.prompt} — ${q.answers.joinToString(" / ")}",16f) }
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
                applyAppearance()
                notice(if (removed == 0) "Záloha obnovena" else "Obnoveno. Přeskočené otázky: $removed")
                home()
            } catch (e: Exception) { notice("Obnova se nezdařila.") }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(resultCode != RESULT_OK || requestCode !in 41..48) return
        val uri = data?.data ?: return
        try {
            if (requestCode in exports) {
                assets.open(exports.getValue(requestCode)).use { input ->
                    checkNotNull(contentResolver.openOutputStream(uri,"wt")).use { input.copyTo(it) }
                }
                notice("Uloženo")
            } else if (requestCode == 44) importPackage(uri)
            else if (requestCode == 42) {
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
