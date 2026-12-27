package cz.spanelskaslovicka.app

import kotlin.random.Random

fun main() {
    val items = listOf(Candidate("1",null,"es-cs","¿Qué tal?"),
        Candidate("2",null,"cs-es","Jak se máš!"),Candidate("3",null,"cs-es","Jak se máš…"),
        Candidate("4",null,"es-cs","Hola"))
    val answers = mapOf("1" to listOf("Jak se máš?"),"2" to listOf("QUÉ TAL."),
        "3" to listOf("Qué tal"),"4" to listOf("Ahoj"))
    repeat(50) {
        val ids = Session.select(items,0,Random(it),expressions={ id -> answers.getValue(id) })
        check(ids.size==2 && "4" in ids)
    }
    val g=Grammar.read("es",listOf("yo","no","estuve"))
    check(g.penalty(Grammar.read("es",listOf("yo","no","fui")))==0)
    check(g.penalty(Grammar.read("es",listOf("él","está")))>=100)
    check(Grammar.read("en",listOf("she","will")).tense!=Grammar.read("en",listOf("she","was")).tense)
    val kinds = listOf(listOf("Go now.","Go far.","Go out."),
        listOf("Is it?","Do we?","Is he?"),listOf("I run.","I sit.","I eat."))
    val index = Distractors("en")
    kinds.flatten().forEachIndexed { i,text -> index.add("fixture","p$i",text) }
    for ((i,group) in kinds.withIndex()) {
        val options=index.select("fixture","p${3*i}",group.first(),listOf(group.first()))
        check(options.toSet()==group.toSet()) { options }
    }
    val targets=(0..60).map { wins ->
        Adaptive.target(List(60){4}, List(60){ if(it<wins) Result.CORRECT else Result.WRONG })
    }
    check(targets.distinct()==listOf(0,4,8,12,16) && targets==targets.sorted())
    val learners=listOf(Result.CORRECT,Result.WRONG)
    val levels=learners.map { outcome -> Adaptive.target(List(60){2},List(60){outcome}) }
    val pool=(1..100).map { Candidate("f$it",null,prompt=if (it<=50) "extraordinary$it" else "I went to school because I like reading $it") }
    val easy=Adaptive.rank(pool,levels.last(),emptySet()).first()
    val hard=Adaptive.rank(pool,levels.first(),emptySet()).first()
    check(easy.prompt.startsWith("extra") && hard.prompt.startsWith("I "))
    var p=Progress()
    val days=mutableListOf<Long>()
    for(day in 0L..365L) {
        val previous=p
        p=Review.update(p,Result.CORRECT,day)
        if(day<previous.due) check(p==previous) else days.add(day)
        check(Review.update(p,Result.CORRECT,day)==p)
    }
    check(days==listOf(0L,1L,4L,11L,25L,55L,115L,235L,355L))
    println("366 days, advances $days, next due ${p.due}. Difficulty targets $levels. Duplicate and grammar checks passed.")
}
