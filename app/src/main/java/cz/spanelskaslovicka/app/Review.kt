package cz.spanelskaslovicka.app

data class Progress(val stage: Int = 0, val due: Long = 0, val lastAdvance: Long? = null)
enum class Result { CORRECT, PARTIAL, WRONG, UNKNOWN }
object Review {
    private val intervals = longArrayOf(1,3,7,14,30,60,120)
    fun update(p: Progress, result: Result, day: Long): Progress {
        require(p.stage in 0..intervals.size)
        if (result == Result.WRONG || result == Result.UNKNOWN) return Progress(0, day + 1, p.lastAdvance)
        if (result == Result.PARTIAL) return p.copy(due = day + 1)
        if (p.lastAdvance != null && p.lastAdvance >= day || p.due > day) return p
        val stage = (p.stage + 1).coerceAtMost(intervals.size)
        return Progress(stage, day + intervals[stage-1], day)
    }
}
