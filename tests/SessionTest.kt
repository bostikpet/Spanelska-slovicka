package cz.spanelskaslovicka.app
import kotlin.random.Random
fun main() {
 val due=(1..30).map { Candidate("d$it",Progress(1,10,9)) }; val fresh=(1..30).map { Candidate("n$it",null) }
 val ids=Session.select(due+fresh,10,Random(1)); check(ids.size==20 && ids.distinct().size==20); check(ids.count{it.startsWith("d")}==16)
 check(Session.select(fresh,10).size==20); check(Session.select(due,9).isEmpty()); check(Session.select(due,10).size==20)
 check(Session.grade("  VENTANA ",listOf("ventana"),true)==Result.CORRECT)
 check(Session.grade("la ventana",listOf("ventana"),true,mapOf("ventana" to "la"))==Result.CORRECT)
 check(Session.grade("el ventana",listOf("ventana"),true,mapOf("ventana" to "la"))==Result.PARTIAL)
 check(Session.grade("corazon",listOf("corazón"),true)==Result.PARTIAL)
 check(Session.grade("ano",listOf("año"),true)==Result.WRONG)
 check(Session.grade("pomocí",listOf("prostřednictvím","pomocí"),false)==Result.CORRECT)
 check(Session.grade("",listOf("okno"),false)==Result.WRONG)
 check(Session.grade("ventanna",listOf("ventana"),true)==Result.PARTIAL)
 check(Session.grade("gato",listOf("perro"),true)==Result.WRONG)
 check(Session.grade("Vítej doma",listOf("Vítej, doma!"),false)==Result.CORRECT)
 check(Session.match("3.14") != Session.match("314"))
 check(Session.match("can't") != Session.match("cant"))
 println("16 session checks passed")
}
