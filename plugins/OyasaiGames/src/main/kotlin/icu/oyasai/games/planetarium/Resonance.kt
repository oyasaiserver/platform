package icu.oyasai.games.planetarium

import java.util.UUID

/** 誰がいつどの星を指したかを覚え、2人の視線が重なったかを答える。時刻は tick。 */
class Resonance {
  private class Point(val who: UUID, val star: Star, val at: Int)

  /** 重なった2人の星。同じ星のこともある。 */
  class Match(val first: Star, val second: Star)

  /** 1人1つ。古い順。 */
  private val points = ArrayList<Point>()

  /** 続けて指すには早すぎないか。 */
  fun ready(who: UUID, now: Int) = points.none { it.who == who && now - it.at < COOLDOWN }

  /** [who] が [star] を指した。[WINDOW] のうちに別の人が同じ星か同じ星座の星を指していれば、その組を返す。 */
  fun point(who: UUID, star: Star, now: Int): Match? {
    points.removeIf { it.who == who || now - it.at > WINDOW }
    val other =
        points.lastOrNull { it.star === star }
            ?: points.lastOrNull {
              star.constellation.isNotEmpty() && it.star.constellation == star.constellation
            }
    points += Point(who, star, now)
    return other?.let { Match(it.star, star) }
  }

  fun clear() = points.clear()

  companion object {
    const val COOLDOWN = 20
    const val WINDOW = 100
  }
}
