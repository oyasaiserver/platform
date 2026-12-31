package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Vector2d
import org.joml.Vector3f

/**
 * 架空の惑星の二重の環が、シリウスの手前を横切る。環に隠れた星が、環のすき間でいちど戻る。
 *
 * 環を描く板と星を隠す計算（[veil]）は、同じ帯の範囲と同じ濃さを使う。見えている環の外で星が消えたり、環の奥で光ったりしないようにするため。
 */
internal object RingOccultation {
  /** 環の帯。半径は、環のいちばん外を1とする。[speed] は粒が1秒に進む角度（度）。 */
  enum class Band(val inner: Double, val outer: Double, val color: Int, val speed: Double) {
    HONEY(.56, .70, 0xF3D6A1, 3.0),
    ICE(.82, 1.00, 0xB5EAFF, 2.0);

    /** 半径 [r] が、この帯にどれだけ入っているか。 */
    fun cover(r: Double) =
        ramp(r, inner - EDGE, inner + EDGE) * (1 - ramp(r, outer - EDGE, outer + EDGE))
  }

  private val sheet = Sheet(38.0)

  /** 半径1の環の、投影面での横と縦の広がり。 */
  private const val WIDE = .62
  private const val HIGH = .30

  /** 惑星本体の半径と、それぞれの縁をぼかす幅の半分。 */
  private const val BODY = .085
  private const val BODY_EDGE = .004
  private const val EDGE = .012

  /** 惑星の中心。東へゆっくり動く。 */
  private fun center(s: Double) = Vector2d(-.51 + .0085 * (s - 64), .12)

  private fun point(s: Double, r: Double, angle: Double): Vector2d =
      center(s).add(WIDE * r * cos(angle), HIGH * r * sin(angle))

  private fun leave(s: Double) = 1 - ramp(s, 151.0, 160.0)

  /** 帯 [band] の、[sine]（奥の1〜手前の-1）の所の濃さ。外帯の手前の弧から現れる。 */
  private fun present(band: Band, sine: Double, s: Double): Double {
    val rest = ramp(s, 6.0, 18.0)
    if (band == Band.HONEY) return rest * leave(s)
    val front = ramp(-sine, -.15, .35)
    return (front * ramp(s, 2.0, 6.0) + (1 - front) * rest) * leave(s)
  }

  private fun bodyPresent(s: Double) = ramp(s, 6.0, 18.0) * leave(s)

  /** 向き [p] が環の面のどの半径に当たるか。空の反対側なら null。 */
  fun radius(p: Vector3f, s: Double): Double? =
      sheet.locate(p)?.sub(center(s))?.let { hypot(it.x / WIDE, it.y / HIGH) }

  /** 向き [p] の星が、環と惑星に隠されずに残る割合。 */
  fun veil(p: Vector3f, s: Double): Double {
    val q = sheet.locate(p)?.sub(center(s)) ?: return 1.0
    val r = hypot(q.x / WIDE, q.y / HIGH)
    val body = 1 - ramp(q.length(), BODY - BODY_EDGE, BODY + BODY_EDGE)
    var seen = 1 - body * bodyPresent(s)
    if (r > 0)
        for (band in Band.entries) {
          seen = min(seen, 1 - band.cover(r) * present(band, q.y / HIGH / r, s))
        }
    return seen
  }

  private const val ROWS = 7
  private const val ARCS = 180
  private const val GRAINS = 560
  private const val FILLS = 48
  private const val RIM = 48

  // 星の板（半径21.4）のすぐ奥に置く。離すと、端の席では環と星の重なる時刻がずれて見える
  private const val BODY_AT = 22.0
  private const val GRAIN_AT = 22.1
  private const val RING_AT = 22.2

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(1_610)
    // 手前の弧から先に置く。弧の角度は、手前の真ん中から左右へ広げる
    val arcs =
        List(ARCS) { k -> -PI / 2 + (if (k % 2 == 0) 1 else -1) * ((k + 1) / 2) * 2 * PI / ARCS }
    fun ring(band: Band) = arcs.map { angle ->
      List(ROWS) { row ->
        val grain = rng.nextDouble()
        Swarm.Part { arc(it.t * 60, band, row, angle, grain) }
      }
    }
    // 惑星は1枚ずつの形が見えないよう、同じ tick に送る
    val body =
        List(FILLS) { i -> Swarm.Part { fill(it.t * 60, i) } } +
            List(RIM) { i -> Swarm.Part { rim(it.t * 60, i) } }
    val grains =
        List(GRAINS) { i ->
          val band = Band.entries[i % 2]
          val margin = .012
          val r = rng.nextDouble(band.inner + margin, band.outer - margin)
          val (phase, size) = rng.nextDouble(2 * PI) to rng.nextDouble()
          listOf(Swarm.Part { grain(it.t * 60, band, r, phase, size) })
        }
    return ring(Band.ICE) + listOf(body) + ring(Band.HONEY) + grains
  }

  /** 帯の [row] 列目の細い弧。幅は列の間隔ちょうどにし、すき間へはみ出させない。 */
  private fun arc(s: Double, band: Band, row: Int, angle: Double, grain: Double): Swarm.Pose? {
    val on = present(band, sin(angle), s)
    if (on <= .01) return null
    val gap = (band.outer - band.inner) / ROWS
    val r = band.inner + gap * (row + .5)
    // 隣の弧と重ねて、細い両端が切れ目に見えないようにする
    val span = 1.25 * 2 * PI / ARCS
    fun at(r: Double, angle: Double) = sheet.at(point(s, r, angle), RING_AT)
    val (a, b) = at(r, angle - span) to at(r, angle + span)
    val across = at(r + gap / 2, angle).sub(at(r - gap / 2, angle))
    val thick = across.cross(Vector3f(b).sub(a).normalize()).length().toDouble()
    // 両端の列を明るく、中央には細い濃淡をつける
    val rim = row == 0 || row == ROWS - 1
    val shade = if (rim) .80 else if (row % 2 == 0) .50 else .34
    val light = shade * (.88 + .12 * grain) * on * aboveFloor(at(r, angle))
    if (light <= .008) return null
    val color = if (rim) mixColor(band.color, 0xFFFFFF, .35) else band.color
    return ray(a, b, .95 * thick, color, light, 2.5)
  }

  /** 帯の中を回る氷の粒。 */
  private fun grain(
      s: Double,
      band: Band,
      r: Double,
      phase: Double,
      size: Double,
  ): Swarm.Pose? {
    val angle = phase + Math.toRadians(band.speed) * s
    val at = sheet.at(point(s, r, angle), GRAIN_AT)
    val light = (.45 + .5 * size) * present(band, sin(angle), s) * aboveFloor(at)
    return if (light <= .01) null
    else dot(at, .05 + .05 * size, mixColor(band.color, 0xFFFFFF, .6), light, PI / 4)
  }

  /** 惑星の藍色の面。高さをそろえた短い帯を、重ねずに敷き詰める。 */
  private fun fill(s: Double, i: Int): Swarm.Pose? {
    val rows = FILLS / COLUMNS
    val (row, column) = i / COLUMNS to i % COLUMNS
    val y = (2.0 * (row + .5) / rows - 1) * BODY
    // 段の外側の角が、縁の光より外へ出ない長さ
    val corner = abs(y) + .7 * BODY / rows
    val half = sqrt(BODY * BODY - corner * corner)
    val x = (2.0 * (column + .5) / COLUMNS - 1) * half
    val at = sheet.at(center(s).add(x, y), BODY_AT)
    val light = .96 * bodyPresent(s) * aboveFloor(at)
    if (light <= .01) return null
    // 左上から照らされた丸みと、薄い縞
    val lit = .5 + .5 * (.55 * y - .45 * x) / BODY
    val color = mixColor(mixColor(0x111A45, 0x3E58A8, lit), 0x5E78C4, if (row % 4 == 1) .22 else .0)
    // ellipse は内接する四角を作るので、√2倍すると辺の長さになる
    val scale = BODY_AT * sqrt(2.0) / sqrt(1 + center(s).lengthSquared())
    return glow(
        at,
        LEVEL_X,
        2 * half / COLUMNS * scale * 1.04,
        2 * BODY / rows * scale * 1.04,
        .0,
        color,
        light,
    )
  }

  private const val COLUMNS = 4

  /** 惑星の淡い縁。 */
  private fun rim(s: Double, i: Int): Swarm.Pose? {
    val angle = 2 * PI * i / RIM
    fun at(angle: Double) =
        sheet.at(center(s).add(BODY * cos(angle), BODY * sin(angle)), BODY_AT - .05)
    val span = 1.5 * 2 * PI / RIM
    val lit = .5 + .5 * sin(angle - .7)
    val light = (.45 + .45 * lit) * bodyPresent(s) * aboveFloor(at(angle))
    return if (light <= .01) null
    else ray(at(angle - span), at(angle + span), .16, 0xA9C4FF, light, 4.0)
  }
}
