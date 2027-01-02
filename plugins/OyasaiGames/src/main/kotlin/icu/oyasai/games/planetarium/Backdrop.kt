package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan
import org.bukkit.util.Transformation
import org.joml.Vector3f

/** 輪に並べた不透明な板1枚。[angle] は、輪の中心からの角度（ラジアン）。 */
internal class Ringed(val angle: Double, val toward: Vector3f, private val at: Transformation) {
  fun pose(color: Int) = Swarm.Pose(at, color or (255 shl 24), solid = true)
}

/**
 * 空の奥に隙間なく敷く板。向き [center] を囲む同心の輪に並べる。
 *
 * 輪の幅は [edges]（中心からの角度、度）で決める。空の色を中心からの角度だけで決めれば、隣の板と色がそろい、段差は輪の境目にしか出ない。
 */
internal fun rings(center: Vector3f, edges: List<Double>, far: Double): List<Ringed> {
  val side = Vector3f(center).cross(0f, 0f, 1f).normalize()
  val up = Vector3f(center).cross(side)
  return edges.zipWithNext().flatMap { (near, end) ->
    val angle = Math.toRadians((near + end) / 2)
    val widest = if (near < 90 && end > 90) 1.0 else max(sin(near.rad), sin(end.rad))
    val count = (14 + 16 * widest).toInt()
    (0 until count).mapNotNull { i ->
      val around = 2 * PI * (i + .5) / count
      val out =
          Vector3f(side).mul(cos(around).toFloat()).add(Vector3f(up).mul(sin(around).toFloat()))
      val p =
          Vector3f(center).mul(cos(angle).toFloat()).add(Vector3f(out).mul(sin(angle).toFloat()))
      val width = 2 * tan(PI / count) * widest * far * 1.02 + .12
      val height = 2 * tan(((end - near) / 2).rad) * far * 1.04 + .16
      // 床の下にしか映らない板は出さない
      if (p.y * far + max(width, height) / 2 < -3.0) return@mapNotNull null
      val facing = Sky.facing(p, Vector3f(center).cross(out))
      val at = Vector3f(p).mul(far.toFloat())
      Ringed(angle, p, Projector.plateAt(at, facing, width.toFloat(), height.toFloat()))
    }
  }
}

/** [color] が見分けられるほど変わるたびに区切った、[from] から [to] 度までの目盛り。 */
internal fun steps(from: Double, to: Double, least: Double, color: (Double) -> Int): List<Double> {
  val edges = mutableListOf(from)
  var at = from
  while (at < to) {
    val before = color(at)
    var next = at + least
    while (next < min(to, at + 8) && apart(before, color(next)) < 5) next += .25
    at = min(to, next)
    edges += at
  }
  return edges
}

private fun apart(a: Int, b: Int) =
    listOf(16, 8, 0).maxOf { kotlin.math.abs((a shr it and 255) - (b shr it and 255)) }

private val Double.rad
  get() = Math.toRadians(this)
