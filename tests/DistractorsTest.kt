package cz.spanelskaslovicka.app

fun main() {
    val original = generateSequence(::readLine).map { it.split('\t') }.toList()
    val reduction=java.io.File("app/src/main/assets/lex-r6.txt").readLines().toSet()
    val protectedWords=java.io.File("tests/lex-protected.txt").readLines().toSet()
    val lex=Lex(original.filter { it[1]=="general" }.map {
        Term(it[2],it[3],it[4].split(',').filter(String::isNotBlank),it[5].split(',').filter(String::isNotBlank))
    },archive=java.io.File("app/src/main/assets/lex-archive.txt").readLines().toSet(),reduction=reduction)
    val active=lex.terms.map { it.es }.toSet()
    check(active.size>=8000 && active.size==8293 && lex.terms.size==11745)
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
