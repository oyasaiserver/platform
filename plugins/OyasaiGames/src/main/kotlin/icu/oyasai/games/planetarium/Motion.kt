package icu.oyasai.games.planetarium

import org.joml.Vector3d
import org.joml.Vector3f

/** 太陽系を離れて動く道のり。[at] はコース内の分、[position] は太陽からの位置（光年）。 */
class Waypoint(val at: Double, val position: Vector3f)

/**
 * [keys] を通る滑らかな値の、時刻 [t] での値。
 *
 * 途中のキーでは止まらず、行き過ぎもしない。両端と、折り返すキーと、同じ値を続けて書いた間では止まる。
 */
fun <K> interpolate(
    keys: List<K>,
    t: Double,
    at: (K) -> Double,
    value: (K) -> Double,
): Double {
  if (t <= at(keys.first())) return value(keys.first())
  if (t >= at(keys.last())) return value(keys.last())
  val i = keys.indexOfLast { at(it) <= t }
  fun slope(k: Int) = (value(keys[k + 1]) - value(keys[k])) / (at(keys[k + 1]) - at(keys[k]))
  fun speed(k: Int): Double {
    if (k == 0 || k == keys.lastIndex) return 0.0
    val (before, after) = slope(k - 1) to slope(k)
    return if (before * after <= 0) 0.0 else 2 * before * after / (before + after)
  }
  val span = at(keys[i + 1]) - at(keys[i])
  val u = (t - at(keys[i])) / span
  val a = value(keys[i])
  val eased = a + (value(keys[i + 1]) - a) * u * u * (3 - 2 * u)
  return eased + speed(i) * span * u * (1 - u) * (1 - u) - speed(i + 1) * span * u * u * (1 - u)
}

/** [way] を通る道の、時刻 [t] の位置。遠くの星団の中でも滑らかに動くよう、倍精度で求める。 */
fun glide(way: List<Waypoint>, t: Double): Vector3d {
  if (way.isEmpty()) return Vector3d()
  fun along(axis: Int) = interpolate(way, t, { it.at }) { it.position[axis].toDouble() }
  return Vector3d(along(0), along(1), along(2))
}
