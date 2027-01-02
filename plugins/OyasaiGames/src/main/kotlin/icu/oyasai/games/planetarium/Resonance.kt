package icu.oyasai.games.planetarium

import java.util.UUID

/** 誰がいつどの天体を指したかを覚え、2人の視線が重なったかを答える。時刻は tick。 */
class Resonance {
  private class Point(val who: UUID, val target: CelestialTarget, val at: Int)

  /** 重なった2人の対象。 */
  class Match(val first: CelestialTarget, val second: CelestialTarget)

  /** 1人1つ。古い順。 */
  private val points = ArrayList<Point>()

  /** 続けて指すには早すぎないか。 */
  fun ready(who: UUID, now: Int) = points.none { it.who == who && now - it.at < COOLDOWN }

  /** [who] が [target] を指した。[WINDOW] のうちに別の人が同じ対象か同じ星座の星を指していれば、その組を返す。 */
  fun point(who: UUID, target: CelestialTarget, now: Int): Match? {
    points.removeIf { it.who == who || now - it.at > WINDOW }
    val other =
        points.lastOrNull { it.target.id == target.id }
            ?: points.lastOrNull {
              target is Star &&
                  target.constellation.isNotEmpty() &&
                  it.target is Star &&
                  it.target.constellation == target.constellation
            }
    points += Point(who, target, now)
    return other?.let { Match(it.target, target) }
  }

  fun clear() = points.clear()

  companion object {
    const val COOLDOWN = 20
    const val WINDOW = 100
  }
}
