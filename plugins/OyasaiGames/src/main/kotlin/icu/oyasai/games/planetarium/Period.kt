package icu.oyasai.games.planetarium

import kotlin.math.max

/** 星座または図形1つを出しておく間。線も名前も [start] から [full] にかけて一斉に浮かび、[fade] から [end] にかけて消える。時刻は開始からの tick。 */
class Period(val start: Int, val fade: Int) {
  val full = start + FADE
  val end = fade + FADE

  /** 名前の濃さ。 */
  fun name(tick: Double) = Show.clamp((tick - start) / FADE) * Show.clamp((end - tick) / FADE)

  companion object {
    /** 浮かぶ・消えるのにかける tick 数。 */
    const val FADE = 24

    /** 線は出す少し前に、見えないまま今の位置へ置いておく。その tick 数。 */
    const val LEAD = 2

    /** [spans] の予定。重なるものは、消さずに続ける。 */
    fun of(course: Course, spans: List<Course.Span>): List<Period> {
      val periods = ArrayList<Period>()
      for (s in spans.sortedBy { it.from }) {
        val start = max(LEAD + 1, course.tickAt(s.from))
        val fade = max(start + FADE + LEAD, course.tickAt(s.to) - FADE)
        val last = periods.lastOrNull()
        if (last == null || last.end < start - LEAD) periods += Period(start, fade)
        else periods[periods.lastIndex] = Period(last.start, max(last.fade, fade))
      }
      return periods
    }
  }
}
