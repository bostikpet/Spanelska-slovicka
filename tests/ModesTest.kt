package cz.spanelskaslovicka.app
import kotlin.random.Random
fun main() {
    val pool = listOf("cs-es","es-cs").flatMap { d -> (1..30).map { Candidate("$d$it", null, d) } }
    for (d in Session.directions) {
        val ids = Session.select(pool+pool, 1, direction=d)
        check(ids.toSet().size == 20)
        check(if(d=="mixed") ids.count { it.startsWith("cs-es") } == 10 else ids.all { it.startsWith(d) })
    }
    val pairs = (1..30).flatMap { n -> listOf("cs-es","es-cs").map { Candidate("book:$it:$n", null, it) } }
    repeat(20) {
        val mixed = Session.select(pairs,1)
        check(mixed.map { it.substringAfterLast(':') }.distinct().size == 20)
        check(mixed.zipWithNext().all { it.first.split(':')[1] != it.second.split(':')[1] })
    }
    check(Session.select(pool.take(33), 1).size==20)
    val shuffles = (1..30).map { Session.choices(listOf("a","b","c"),1,Random(it)) }
    check(shuffles.all { it.first[it.second]=="b" } && shuffles.map { it.second }.toSet().size==3)
    check(Session.grade("mañana",listOf("manana"),true)==Result.WRONG)
    check(Session.grade("camnio",listOf("camino"),true)==Result.PARTIAL)
    check(Session.grade("tata",listOf("táta"),false)==Result.PARTIAL)
    check(Session.grade("pano",listOf("páno","panó"),true)==Result.WRONG)
    check(Session.fold(" ŽLUŤOUČKÝ Niño ")=="zlutoucky niño")
    val p=Progress(4,110,93)
    check(Review.update(p,Result.UNKNOWN,100).stage==0)
    check(Review.update(p,Result.CORRECT,100)==p)
    check(Session.select(listOf(Candidate("x",p)),100,practice=true)==listOf("x"))
    var next=Progress()
    for (interval in listOf(1,3,7,14,30,60,120)) {
        val day=next.due
        next=Review.update(next,Result.CORRECT,day)
        check(next.due==day+interval)
    }
    println("Mixed selection, grading, scheduling and shuffling passed")
}
