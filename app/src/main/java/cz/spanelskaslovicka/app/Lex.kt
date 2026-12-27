package cz.spanelskaslovicka.app

import java.security.MessageDigest

internal data class Term(val es: String, val cs: String, val esPos: List<String>,
                         val csPos: List<String>, val article: String = "")
internal data class Revision(val id: String, val direction: String, val prompt: String,
                             val answers: List<String>)

// Original data stays read-only. Only a changed answer set gets a distinct learning key.
internal class Lex(base: List<Term>, changes: Map<Pair<String,String>,String> = emptyMap(),
                   frequency: Map<String,Int> = emptyMap(), archive: Set<String> = emptySet(),
                   reduction: Set<String> = emptySet()) {
    val frequency: Map<String,Int>
    private val archived = mutableMapOf<String,Revision>()
    fun revision(id: String) = revised[id] ?: archived[id]
    private val editorial = mapOf(
        ("cuartel" to "čtvrt") to "kasárna",
        ("almohadilla" to "hashtag") to "mřížka",
        ("armada" to "válecné lodstvo") to "válečné lodstvo",
        ("prebenda" to "věno") to "prebenda",
        ("brecha" to "porušení") to "průlom",
        ("berlín" to "koblihy") to "kobliha",
        ("bacilar" to "bacilonosič") to "bacilární",
        ("adquisición" to "nabývaní") to "nabývání",
        ("tocayo" to "jmenovkyně") to "jmenovec",
        ("extenuación" to "zmírnění") to "vyčerpání",
        ("nomenclátor" to "gazetteer") to "zeměpisný rejstřík",
        ("ajuar" to "výbava nevìsty") to "výbava nevěsty",
        ("burla" to "výsmìch") to "výsměch",
        ("charol" to "lakovaná kùže") to "lakovaná kůže",
        ("genérico" to "generièki") to "obecný",
        ("grueso" to "tìlnatý") to "tělnatý",
        ("pueril" to "dìtinský") to "dětinský",
        ("sempiterno" to "vièný") to "věčný",
        ("ebriedad" to "opilostrad") to "opilost",
        ("claraboya" to "střešní") to "světlík",
        ("coalescencia" to "hromadění") to "splývání",
        ("compilar" to "přeložit") to "kompilovat",
        ("abominable" to "ošklivý") to "odporný",
        ("esquivar" to "vyhnout") to "vyhnout se",
        ("sustantivo colectivo" to "souhrnný pojem") to "hromadné podstatné jméno",
        ("inquietud" to "starostlivost") to "neklid",
        ("acequia" to "žlábek") to "zavlažovací kanál",
        ("regocijar" to "radovat") to "rozradostnit",
        ("escampar" to "vyčistit se") to "přestat pršet",
        ("aerodinámico" to "aerodynamika") to "aerodynamický",
        ("derivar" to "poslat") to "odvodit",
        ("ingerir" to "strávit") to "pozřít",
        ("individualidad" to "jednotlivost") to "individualita",
        ("malentender" to "neporozumět") to "špatně porozumět",
        ("averiguar" to "hádat") to "vypátrat",
        ("gimotear" to "stěžovat si") to "kňourat",
        ("quejarse" to "stěžovat") to "stěžovat si",
        ("espectrómetro de masas" to "hmotnostní spektrometrie") to "hmotnostní spektrometr",
        ("monopatín" to "koloběžka") to "skateboard",
        ("vejación" to "otravování") to "ponižování",
        ("vejación" to "otrava") to "příkoří"
    )
    // Retire only the incorrect sense from new sessions. The asset remains an archive.
    private val retired = setOf(
        "almohadilla" to "heštek",
        "salubre" to "léčivý",
        "libélula" to "libela",
        "maniobra" to "manévry",
        "compasión" to "soustrast",
        "extenuación" to "zmenšení závažnosti",
        "actor" to "sksherceg",
        "desafiar" to "vzdát se",
        "brujo" to "èarodìj",
        "encía" to "dáseò",
        "equino" to "koòský",
        "embriaguez" to "opilostrad",
        "crápula" to "opilostrad",
        "río" to "rijeka",
        "gélido" to "krahová",
        "mesa" to "prkno",
        "pollo" to "slepice",
        "reverso" to "záda",
        "político" to "politička",
        "foca" to "lachtan",
        "granjero" to "pěšec",
        "gallina" to "kuře",
        "gallina" to "kur",
        "pardal" to "žirafa",
        "piscina" to "rybník",
        "fusión nuclear" to "termonukleární fúze",
        "táller" to "tolar",
        "hierba mora" to "černohlávek obecný", "cagar" to "dělat",
        "semitismo" to "semitism", "runa" to "runy", "repollo" to "kapusta",
        "sur" to "poledne", "profeta" to "prorokyně", "séptimo" to "sedmá")
    private val nouns = setOf("idiota","agente","bastardo","asesino","destruidor","cenozoico",
        "ansiolítico","fumador","fumadora","espectrómetro de masas","monopatín","vejación","haya")
    private val feminine = mapOf(
        ("actor" to "herečka") to "actriz",
        ("agrónomo" to "agronomka") to "agrónoma",
        ("antropólogo" to "antropoložka") to "antropóloga",
        ("arquitecto" to "architektka") to "arquitecta",
        ("artesano" to "řemeslnice") to "artesana",
        ("astrónomo" to "astronomka") to "astrónoma",
        ("bibliotecario" to "knihovnice") to "bibliotecaria",
        ("biólogo" to "bioložka") to "bióloga",
        ("bloguero" to "blogerka") to "bloguera",
        ("científico" to "vědkyně") to "científica",
        ("cocinero" to "kuchařka") to "cocinera",
        ("dictador" to "diktátorka") to "dictadora",
        ("escultor" to "sochařka") to "escultora",
        ("fotógrafo" to "fotografka") to "fotógrafa",
        ("geólogo" to "geoložka") to "geóloga",
        ("hechicero" to "kouzelnice") to "hechicera",
        ("historiador" to "historička") to "historiadora",
        ("ingeniero" to "inženýrka") to "ingeniera",
        ("ministro" to "ministryně") to "ministra",
        ("muchacho" to "dívka") to "muchacha",
        ("peluquero" to "kadeřnice") to "peluquera",
        ("pintor" to "malířka") to "pintora",
        ("posadero" to "hospodská") to "posadera",
        ("primo" to "sestřenice") to "prima",
        ("psicólogo" to "psycholožka") to "psicóloga",
        ("relojero" to "hodinářka") to "relojera",
        ("secretario" to "sekretářka") to "secretaria",
        ("tipógrafo" to "typografka") to "tipógrafa",
        ("usuario" to "uživatelka") to "usuaria"
    )
    private val cardinal = setOf("sto","dva","dvě","tři","čtyři","pět","sedm","osm","devět","deset","jedenáct","dvanáct","patnáct","dvacet")
    private val reviewedRoles = mapOf(
        ("tocayo" to "jmenovec") to "n", ("bacilar" to "bacilární") to "adj",
        ("perfeccionista" to "perfekcionistka") to "n", ("antecesor" to "předchůdce") to "n",
        ("raptor" to "únosce") to "n",
        ("moreno" to "brunet") to "n", ("seguido" to "nepřetržitě") to "adv",
        ("acuífero" to "zvodeň") to "n", ("treceavo" to "třináctina") to "n",
        ("sustantivo colectivo" to "hromadné podstatné jméno") to "n",
        ("tarde" to "odpoledne") to "n"
    )
    private fun edit(t: Term): Term {
        val cs = editorial[t.es to t.cs] ?: t.cs
        val female = feminine[t.es to cs]
        val es = female ?: when (t.es to cs) {
            "noveno" to "devátá" -> "novena"
            "perro" to "fena" -> "perra"
            "saboteador" to "sabotérka" -> "saboteadora"
            "fumador" to "kuřačka" -> "fumadora"
            "destruidor" to "ničitelka" -> "destructora"
            "destruidor" to "ničitel" -> "destructor"
            "argemone" to "mák polní" -> "amapola silvestre"
            else -> t.es
        }
        val tag = reviewedRoles[es to cs] ?: when {
            cs in cardinal -> "cardinal"
            female != null -> "n"
            es in setOf("perra","saboteadora","saboteador","inquietud","acequia","individualidad") -> "n"
            es in setOf("regocijar","escampar","derivar","ingerir","malentender") -> "v"
            es=="aerodinámico" -> "adj"
            es in setOf("novena","noveno") -> "ordinalAdjective"
            es in nouns || es=="destructor" || es=="destructora" -> "n"
            es in setOf("averiguar","gimotear","quejarse","bebe") -> "v"
            (es=="presente" && cs=="přítomný") || (es=="fiscal" && cs=="daňový") ||
                es=="bueno" -> "adj"
            es=="que" && cs=="který" -> "pronoun"
            else -> null
        }
        val tags = tag?.let { listOf(it) }
        return t.copy(es=es,cs=cs,esPos=tags ?: t.esPos,csPos=if(es=="catalán" && cs=="katalánsky") listOf("adv") else tags ?: t.csPos,
            article=when {
                female != null -> "la"
                es=="haya" && cs=="buk" -> "el"
                else -> t.article
            })
    }

    // R7 review. Exact pairs allow unrelated senses and profile edits to survive.
    private val withdrawn = setOf("buey" to "býk", "vanilla" to "vanilka",
        "torito" to "holoubek pruhokrídlý",
        "previo" to "předchoz", "cena" to "oběd", "náusea" to "mdlo")
    private val corrected = mapOf(
        ("la unión hace la fuerza" to "v jednote je síla") to "v jednotě je síla",
        ("biberón" to "láhev") to "kojenecká láhev",
        ("biográfico" to "životopisní") to "životopisný",
        ("ignominia" to "podlost") to "potupa",
        ("tímpano" to "lomenice") to "tympanon",
        ("navegar" to "plavit") to "plavit se",
        ("chándal" to "dres") to "sportovní souprava",
        ("chándal" to "tepláková") to "tepláková souprava",
        ("avergonzarse" to "stydět") to "stydět se",
        ("convertirse" to "proměnit") to "proměnit se",
        ("concentrarse" to "soustředit") to "soustředit se",
        ("despotricar" to "křičet") to "nadávat",
        ("despotricar" to "rozkřikovat se") to "spílat",
        ("pestañear" to "mhouřit") to "mrkat",
        ("roer" to "t cs hryzat") to "hryzat",
        ("hierro" to "podkova") to "železo",
        ("programa" to "vysílání") to "pořad",
        ("torito" to "holoubek pikui") to "býček"
    )
    private val additional = mapOf("cuando" to "kdy", "ignominia" to "hanba",
        "emisión" to "vysílání", "impetuoso" to "prudký",
        "soldar" to "svařit", "pestañear" to "zamrkat")

    val terms: List<Term>
    val revised = linkedMapOf<String,Revision>()
    val affected = hashSetOf<Pair<String,String>>()
    private val reverseBands = hashMapOf<String,Int>()
    init {
        val remaining = changes.keys.toMutableSet()
        val pairs = hashSetOf<Pair<String,String>>()
        val addTocaya = base.any { it.es=="tocayo" && it.cs=="jmenovkyně" } &&
            base.none { it.es=="tocaya" && it.cs=="jmenovkyně" }
        val inputs = if (addTocaya) {
            affected.add("es-cs" to "tocaya")
            affected.add("cs-es" to "jmenovkyně")
            base + Term("tocaya","jmenovkyně",listOf("n"),listOf("n"),"la")
        } else base
        val original = inputs.mapNotNull { old ->
            if ((old.es to old.cs) in retired) {
                affected.add("es-cs" to old.es)
                affected.add("cs-es" to old.cs)
                return@mapNotNull null
            }
            val t = edit(old)
            val key = t.es to t.cs
            val updated = if (remaining.remove(key)) t.copy(cs=changes.getValue(key),csPos=emptyList()) else t
            require(pairs.add(updated.es to updated.cs))
            if (old.es!=updated.es || old.cs!=updated.cs) {
                for (v in listOf(old,updated)) {
                    affected.add("es-cs" to v.es)
                    affected.add("cs-es" to v.cs)
                }
            }
            updated
        }
        require(remaining.isEmpty())
        // Apply profile edits against the original R4 vocabulary before filtering.
        val prior = affected.toSet()
        fun mark(t: Term) {
            affected.add("es-cs" to t.es)
            affected.add("cs-es" to t.cs)
        }
        val r5 = if (archive.isEmpty()) original else buildList {
            for (t in original) {
                val key = t.es to t.cs
                if (t.es in archive || key == ("guinda" to "višně")) {
                    mark(t)
                    continue
                }
                val next = when (key) {
                    "saltillo" to "ráz" -> t.copy(cs="hrtanový ráz")
                    "solidaridad" to "vzájemnost" -> t.copy(cs="vzájemná podpora")
                    else -> t
                }
                if (next != t) { mark(t); mark(next) }
                add(next)
            }
            for ((es,cs) in listOf("nos vemos" to "uvidíme se","buenas tardes" to "dobré odpoledne")) {
                if (original.any { it.es==es } && (es to cs) !in pairs) {
                    val extra=Term(es,cs,listOf("interjection"),emptyList())
                    mark(extra)
                    add(extra)
                }
            }
        }
        // Preserve IDs from both previous overlays for history and restored answers.
        if (archive.isNotEmpty()) revisions(original,prior,archived)
        if (reduction.isNotEmpty()) {
            val previous=linkedMapOf<String,Revision>()
            revisions(r5,affected,previous)
            archived.putAll(previous)
        }
        val r6 = r5.filterNot { t ->
            (t.es in reduction).also { removed -> if (removed) mark(t) }
        }
        // Save R6 identities before changing either side of an answer set.
        val beforeReview = affected.toSet()
        terms = buildList {
            for (t in r6) {
                val key = t.es to t.cs
                if (key in withdrawn) {
                    mark(t)
                    continue
                }
                val next = when {
                    key in corrected -> t.copy(cs=corrected.getValue(key))
                    t.cs=="třetí" && (t.es=="tercera" || t.es=="tercero") ->
                        t.copy(esPos=listOf("ordinalAdjective"),csPos=listOf("ordinalAdjective"))
                    key==("plebeyo" to "plebej") || key==("isleño" to "ostrovan") ||
                    t.es=="bromista" || key==("intelectual" to "intelektuál") ->
                        t.copy(esPos=listOf("n"),csPos=listOf("n"))
                    else -> t
                }
                if (next.cs!=t.cs) { mark(t); mark(next) }
                add(next)
            }
            for ((es,cs) in additional) {
                val model=r6.firstOrNull { it.es==es } ?: continue
                if (none { it.es==es && it.cs==cs }) {
                    val extra=model.copy(cs=cs)
                    mark(extra)
                    add(extra)
                }
            }
        }
        val historical=linkedMapOf<String,Revision>()
        revisions(r6,beforeReview,historical)
        archived.putAll(historical)
        require(terms.distinctBy { it.es to it.cs }.size==terms.size)
        val words = terms.mapTo(hashSetOf()) { it.es }
        val activeBands = frequency.filterKeys { it in words }.toMutableMap()
        if (frequency.isNotEmpty()) {
            require(frequency.keys.all { it in words || it in archive || it in reduction || (it=="vanilla" && r6.any { t -> t.es==it }) } &&
                activeBands.size*10 >= words.size*9 && frequency.values.all { it in 1..2 })
            // Older packs predate the separate feminine entry (Wordfreq Zipf 1.98).
            if ("tocaya" in words) activeBands.putIfAbsent("tocaya",1)
        }
        this.frequency=activeBands
        for (t in terms) activeBands[t.es]?.let { band ->
            reverseBands[t.cs] = maxOf(band,reverseBands[t.cs] ?: 0)
        }
        revisions(terms,affected,revised)
        archived.keys.removeAll(revised.keys)
    }

    private fun revisions(rows: List<Term>, keys: Set<Pair<String,String>>, output: MutableMap<String,Revision>) {
        val groups = linkedMapOf<Pair<String,String>,MutableList<String>>()
        for (t in rows) for (dir in listOf("es-cs","cs-es")) {
            val key=dir to if (dir=="es-cs") t.es else t.cs
            if (key in keys) groups.getOrPut(key) { mutableListOf() }.add(if (dir=="es-cs") t.cs else t.es)
        }
        for ((key,values) in groups) {
            val (dir,prompt)=key
            val answers=values.sorted()
            val identity=(listOf("lex1",dir,prompt)+answers).joinToString("\u0000")
            val id=if (dir=="cs-es" && prompt=="vypátrat" && answers==listOf("averiguar"))
                "9915ba1b54f43d5d32da95c9"
            else MessageDigest.getInstance("SHA-256").digest(identity.toByteArray()).take(12)
                .joinToString("") { "%02x".format(it) }
            require(output.put(id,Revision(id,dir,prompt,answers))==null)
        }
    }

    fun band(direction: String, prompt: String) =
        if (direction=="es-cs") frequency[prompt] else reverseBands[prompt]
}
