package cz.spanelskaslovicka.app

fun main() {
    val original = generateSequence(::readLine).map { it.split('\t') }.toList()
    val reduction=java.io.File("app/src/main/assets/lex-r6.txt").readLines().toSet()
    val protectedWords=java.io.File("tests/lex-protected.txt").readLines().toSet()
    val lex=Lex(original.filter { it[1]=="general" }.map {
        Term(it[2],it[3],it[4].split(',').filter(String::isNotBlank),it[5].split(',').filter(String::isNotBlank))
    },archive=java.io.File("app/src/main/assets/lex-archive.txt").readLines().toSet(),reduction=reduction)
    val active=lex.terms.map { it.es }.toSet()
    check(active.size>=8000 && active.size==8292 && lex.terms.size==11745)
    check(protectedWords.size==999 && active.containsAll(protectedWords))
    check(reduction.size==2549 && active.intersect(reduction).isEmpty())
    check(lex.revision("71ca650d4ad8c4f259d3ee40")?.prompt=="tocaya")
    check(lex.revised.values.none { q ->
        if(q.direction=="es-cs") q.prompt in reduction else q.answers.any { it in reduction }
    })
    check("bandurria" !in active && "tocaya" !in active && "buenos días" in active)
    check(lex.revised.values.none { it.prompt=="espectrómetro de masas" })
    check(lex.revision("024d3828f23611304b1d172b")?.prompt=="espectrómetro de masas")
    check(lex.terms.none { it.es=="guinda" && it.cs=="višně" })
    check(lex.terms.any { it.es=="guinda" && it.cs=="višeň" })
    val translations=lex.terms.groupBy({it.es},{it.cs})
    check(translations["previo"]==listOf("předchozí"))
    check("oběd" !in translations.getValue("cena"))
    check(translations["biberón"]==listOf("kojenecká láhev"))
    check(translations["ignominia"]?.toSet()==setOf("hanba","potupa"))
    check(translations["biográfico"]?.toSet()==setOf("životopisný","biografický"))
    check(translations["tímpano"]?.toSet()==setOf("tympanon","tympán","bubínek"))
    check(translations["náusea"]==listOf("nevolnost"))
    check(translations["chándal"]?.toSet()==setOf("sportovní souprava","tepláková souprava","tepláky"))
    check("plavit se" in translations.getValue("navegar") && "plavit" !in translations.getValue("navegar"))
    check("v jednotě je síla" in translations.getValue("la unión hace la fuerza"))
    check(listOf("cuando","cuándo").all { "kdy" in translations.getValue(it) })
    check(translations["buey"]==listOf("vůl"))
    check(translations["avergonzarse"]==listOf("stydět se"))
    check(translations["convertirse"]==listOf("proměnit se"))
    check(translations["despotricar"]?.toSet()==setOf("nadávat","spílat"))
    check(translations["concentrarse"]==listOf("soustředit se"))
    check(translations["concentrar"]?.contains("soustředit")==true)
    check(translations["pestañear"]?.toSet()==setOf("mrkat","zamrkat"))
    check("vanilla" !in active && translations["vainilla"]==listOf("vanilka"))
    check(translations["roer"]?.toSet()==setOf("hlodat","hryzat"))
    check(translations["sífilis"]?.toSet()==setOf("syfilis","příjice"))
    check(translations["hierro"]==listOf("železo"))
    check(translations["torito"]==listOf("býček"))
    check(translations["emisión"]?.contains("vysílání")==true)
    check(translations["programa"]?.toSet()==setOf("program","pořad"))
    check(translations["impetuoso"]?.containsAll(listOf("bujný","prudký"))==true)
    val rows=lex.terms.map { listOf("es","general",it.es,it.cs,it.esPos.joinToString(","),it.csPos.joinToString(","),"") } +
        original.filter { it[1]!="general" }
    check(rows.map { it[1] }.distinct().size==5)
    for ((language, pairs) in rows.groupBy { it[0] }) for (reverse in listOf(false,true)) {
        val target = if (reverse) language else "cs"
        val index = Distractors(target)
        val a = if (reverse) 2 else 3
        val p = 5-a
        for (r in pairs) index.add(r[1],r[p],r[a],r[a+2].split(',').filter { it.isNotBlank() },r[6].toIntOrNull(),r[p+2].split(',').filter { it.isNotBlank() })
        val known = pairs.groupBy({Session.match(it[p])},{Session.match(it[a])})
        if (language=="es") {
            val cases=if (reverse) mapOf(
                "na" to "de","kdy" to "rápido","třetí" to "sordera",
                "vytáhnout" to "remover","sportovní souprava" to "digital",
                "spojit" to "soldar","zahrnout" to "agregar","intelektuál" to "continental",
                "hnusný" to "malvado","zranit" to "apuñalar","dezinfikovat" to "esterilizar"
            ) else mapOf(
                "vosotros" to "úl","cien" to "gay","mobiliario" to "inventář",
                "tirar la toalla" to "v jednotě je síla","plebeyo" to "oni","ergo" to "dláto",
                "verdaderamente" to "upřímně","isleño" to "pozemský",
                "bromista" to "jaterní","tener en cuenta" to "t cs hryzat","vibración" to "příjice",
                "dramaturgo" to "levitace","ilegalidad" to "houslista","sexualidad" to "aktivista",
                "observar" to "detekovat","exhortar" to "požádat","ji" to "bit"
            )
            for ((prompt,rejected) in cases) {
                val valid=pairs.filter { it[1]=="general" && it[p]==prompt }.map { it[a] }
                check(valid.isNotEmpty())
                for (answer in valid) {
                    val options=index.select("general",prompt,answer,valid,rejected)
                    check(options.size==3 && rejected !in options && options.count { it in valid }==1) { "$prompt / $answer $options" }
                }
            }
        }
        for ((source,entries) in pairs.groupBy { it[1] }) {
            var skipped = 0
            val sample = entries.filterIndexed { i,r -> i%maxOf(1,entries.size/150)==0 || r[2]=="Créeme." }
            for ((i,r) in sample.withIndex()) {
                val answers = known.getValue(Session.match(r[p]))
                val selected = index.select(source,r[p],r[a],answers)
                if (r[2]=="Créeme.") {
                    check(selected.size==3 && selected.all { it.length<=11 && it.last() in ".!" })
                    println("${r[p]} → $selected")
                }
                if (reverse && source=="general") check(selected.all { it in active })
                if (selected.isEmpty()) { skipped++; continue }
                check(selected.size==3 && selected.first()==r[a])
                check(selected.map(Session::match).distinct().size==3)
                check(selected.drop(1).none { Session.match(it) in answers })
                check(selected.all { kotlin.math.abs(it.length-r[a].length)<=maxOf(4,minOf(it.length,r[a].length)*2/3) })
                if (i<3) {
                    check(selected==index.select(source,r[p],r[a],answers))
                    println("${r[p]} → $selected")
                }
            }
            println("$source → $target: ${sample.size-skipped}/${sample.size}")
            check(skipped*10<=sample.size)
        }
    }
    val tiny = Distractors("cs")
    tiny.add("s","x","Jdi.")
    tiny.add("s","y","Běž.")
    tiny.add("other","x","Běž.")
    tiny.add("s","z","Něco zcela mimo přijatelný rozsah.")
    tiny.add("s","a","Stůj.")
    check(tiny.select("s","x","Jdi.",listOf("Jdi.")).isEmpty())
    tiny.add("s","b","Pojď.")
    check(tiny.select("s","x","Jdi.",listOf("Jdi.")).toSet()==setOf("Jdi.","Stůj.","Pojď."))
}
