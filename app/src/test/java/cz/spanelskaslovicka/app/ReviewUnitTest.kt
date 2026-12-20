package cz.spanelskaslovicka.app
import org.junit.Test
import org.junit.Assert.assertEquals
class ReviewUnitTest {
 @Test fun schedule() {
  val a = Review.update(Progress(), Result.CORRECT, 100)
  assertEquals(Progress(1,101,100), a)
  assertEquals(a, Review.update(a, Result.CORRECT,100))
  val b = Review.update(a, Result.CORRECT,101)
  assertEquals(Progress(2,104,101), b)
  assertEquals(b, Review.update(b, Result.CORRECT,102))
  assertEquals(0, Review.update(b, Result.WRONG,102).stage)
  assertEquals(2, Review.update(b, Result.PARTIAL,102).stage)
  assertEquals(220L, Review.update(Progress(7,100,99), Result.CORRECT,100).due)
 }
}
