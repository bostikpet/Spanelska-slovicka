package cz.spanelskaslovicka.app

import kotlin.random.Random

fun main() {
    val rows=listOf("averiguar" to "hádat","averiguar" to "zjistit","quejarse" to "stěžovat",
        "gimotear" to "stěžovat si","lloriquear" to "kňourat").map { Term(it.first,it.second,listOf("v"),emptyList()) }
    val freq=mapOf("averiguar" to 2,"quejarse" to 1,"gimotear" to 1,"lloriquear" to 2)
    val lex=Lex(rows,frequency=freq)
    check(lex.band("cs-es","kňourat")==2 && lex.band("es-cs","gimotear")==1)
    check(lex.band("cs-es","missing")==null)
    check(runCatching { Lex(rows,frequency=freq-"averiguar") }.isFailure)
    check(runCatching { Lex(rows,mapOf(("averiguar" to "zjistit") to "vypátrat")) }.isFailure)
    check(lex.revised.getValue("9915ba1b54f43d5d32da95c9").answers==listOf("averiguar"))
    check(lex.revised.keys.none { it in setOf("47319ebc607888fdc32817aa","766348c8d6e52b9c7d27e3e5") })
    check(lex.revised.values.single { it.prompt=="stěžovat si" }.answers==listOf("quejarse"))
    check(lex.revised==Lex(rows.reversed()).revised)
    for (q in lex.revised.values) for (a in q.answers)
        check(Session.grade(a,q.answers,q.direction=="cs-es")==Result.CORRECT)
    val pool=Session.directions.take(2).flatMap { dir ->
        (0..99).map { n ->
            val id="$dir$n"
            Candidate(id,when(n%5) {
                0 -> Progress(0,if(n==0)1 else 10)
                1 -> Progress(3,10)
                4 -> Progress(4,11)
                else -> null
            },dir,id,if(n%5==2)2 else 1)
        }
    }
    val errors=pool.filter { it.progress?.stage==0 }.associate { it.id to 4 }
    for (d in Session.directions) repeat(20) { seed ->
        val ids=Session.select(pool,10,Random(seed),d,priority=errors,previous=errors.keys)
        val chosen=pool.filter { it.id in ids }
        check(chosen.size==20 && chosen.count { it.id in errors }==8)
        check(chosen.any { it.progress?.due==1L })
        check(chosen.count { it.progress==null && it.band==2 }==7)
        check(chosen.count { it.progress?.stage==3 }==4)
        check(chosen.none { it.progress?.due==11L })
        check(chosen.count { it.progress==null && it.band==1 }==1)
    }
    check(Session.select(pool.filter{it.progress==null},10).size==20)
    val index=Distractors("es")
    for (w in listOf("casa","mesa","sopa","piso")) index.add("general","p$w",w,listOf("n"))
    index.add("general","eat","come",listOf("v"))
    index.link("pcasa","mesa")
    check(index.select("general","pcasa","casa",listOf("casa"),"come").toSet()==setOf("casa","sopa","piso"))
    println("LEX revisions, bands, priority, 60 quotas, fallback and exclusion passed")
}
