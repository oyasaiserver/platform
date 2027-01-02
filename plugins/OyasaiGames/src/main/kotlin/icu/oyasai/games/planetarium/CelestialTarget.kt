package icu.oyasai.games.planetarium

import org.joml.Vector3f

/** カードと指差しで共通の対象。id は位置が変わっても同じ。 */
sealed interface CelestialTarget {
  val id: String
  val title: String
  val lines: List<String>
}

/** 演目の見どころ。[at] は実際に映した位置（ドーム中心から、ブロック単位）。 */
internal class Hotspot(
    override val id: String,
    val at: Vector3f,
    val radiusDeg: Double,
    val color: Int,
    val step: Int,
    override val title: String,
    subtitle: String,
    vararg details: String,
) : CelestialTarget {
  override val lines = listOf(subtitle, *details)
}

/** その時刻の投影位置。動くスポットは古い座標を使わず、板と一緒に消す。 */
internal fun CelestialTarget.position(scene: Show.Scene): Vector3f? =
    when (this) {
      is Star -> Projector.position(scene, this)
      is Hotspot -> scene.hotspots.firstOrNull { it.id == id }?.at
    }

/** 枠の内側なら手前の見どころを優先し、重なったら照準に近い方を選ぶ。 */
internal fun Show.Scene.targetAt(
    eye: Vector3f,
    look: Vector3f,
    others: Collection<Star> = emptyList(),
): CelestialTarget? {
  var best: Hotspot? = null
  var nearest = Double.POSITIVE_INFINITY
  for (spot in hotspots) {
    val angle = Math.toDegrees(Vector3f(spot.at).sub(eye).angle(look).toDouble())
    if (angle <= spot.radiusDeg && angle < nearest) {
      best = spot
      nearest = angle
    }
  }
  return best ?: Projector.starAt(this, eye, look, others)
}
