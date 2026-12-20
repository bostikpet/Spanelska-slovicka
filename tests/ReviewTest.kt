package cz.spanelskaslovicka.app
fun main() {
    val a = Review.update(Progress(), Result.CORRECT, 100)
    check(a == Progress(1,101,100))
    check(Review.update(a, Result.CORRECT,100)==a)
    val b = Review.update(a, Result.CORRECT,101)
    check(b == Progress(2,104,101))
    check(Review.update(b, Result.CORRECT,102)==b)
    check(Review.update(b, Result.WRONG,102).stage==0)
    check(Review.update(b, Result.PARTIAL,102).stage==2)
    check(Review.update(Progress(7,100,99), Result.CORRECT,100).due==220L)
    println("7 review checks passed")
}
