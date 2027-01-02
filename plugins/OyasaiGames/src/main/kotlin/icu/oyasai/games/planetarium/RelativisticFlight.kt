package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.joml.Vector3f

/**
 * 光速に近づく宇宙船から見た星空。星・星座線・天の川が進む向きへ集まり、前は青白く、後ろは赤く暗くなる。
 *
 * 見える向きは光行差の式、色と明るさはドップラー因子で決める。どちらも [squeeze] 1つから求まるので、集まり方と色がいつもそろう。
 *
 * 星表の星と星座線は [Projector] が [lens] で動かし、天の川と暗い星はここで作る。
 */
internal object RelativisticFlight {
  /** 進む向き。南の高い空の、天の川から36度ほど離れた所。天の川の輪が進む向きを囲んで縮み、光の冠になる。 */
  private val ahead: Vector3f = Sky.horizontal(176.0, 62.0)

  /**
   * 正面のドップラー因子。光速の50%で1.7、90%で4.4。
   *
   * 99.9%では本当は45になり、全天の半分が半径3度に収まって点にしか見えない。形の分かる9で止めてある。
   */
  private val squeeze =
      Curve(
          .0 to 1.0,
          15.0 to 1.0,
          36.0 to 1.73,
          47.0 to 1.95,
          72.0 to 4.36,
          84.0 to 4.9,
          106.0 to 8.4,
          124.0 to 9.0,
          130.0 to 8.2,
          150.0 to 1.0,
      )

  fun front(s: Double) = squeeze(s)

  /** 止まっているときの向き [p] が、動く客席から見える向き。 */
  fun lens(p: Vector3f, s: Double): Vector3f {
    val k = squeeze(s)
    if (k == 1.0) return p
    val beta = (k * k - 1) / (k * k + 1)
    val c = p.dot(ahead).toDouble()
    val seen = ((c + beta) / (1 + beta * c)).coerceIn(-1.0, 1.0)
    val side = Vector3f(p).sub(Vector3f(ahead).mul(c.toFloat()))
    val wide = side.length()
    if (wide < 1e-6f) return p
    return side
        .mul((sqrt(1 - seen * seen) / wide).toFloat())
        .add(Vector3f(ahead).mul(seen.toFloat()))
  }

  /** 見える向き [seen] から来る光のドップラー因子。1より大きければ青く明るく、小さければ赤く暗い。 */
  fun doppler(seen: Vector3f, s: Double): Double {
    val k = squeeze(s)
    // 1 / (γ (1 − β cosθ'))
    return 2 / ((k + 1 / k) - (k - 1 / k) * seen.dot(ahead))
  }

  /** 後ろへ回った光の残り方。赤くなりながら沈み、やがて何も見えなくなる。 */
  private fun remains(d: Double) = ramp(d, .17, .62)

  private val GLOWING =
      Palette(
          ln(1200.0) to 0xC81E08,
          ln(2100.0) to 0xFF3E14,
          ln(3200.0) to 0xFF8440,
          ln(4600.0) to 0xFFCB92,
          ln(6200.0) to 0xFFF4E4,
          ln(9000.0) to 0xD2E0FF,
          ln(16_000.0) to 0x9FBEFF,
          ln(30_000.0) to 0x8496FF,
          ln(60_000.0) to 0xA088FF,
      )

  /** 温度 [kelvin] の光が、ドップラー因子 [d] でずれた色。黒い体の光は、温度が [d] 倍になったのと同じ色に見える。 */
  private fun tint(kelvin: Double, d: Double) = GLOWING(ln(min(60_000.0, kelvin * d)))

  // ---- 星表の星

  /** 向き [seen] に見える色指数 [bv] の星の色。 */
  fun color(bv: Double, seen: Vector3f, s: Double): Int {
    val d = doppler(seen, s)
    val kelvin = 4600 * (1 / (.92 * bv + 1.7) + 1 / (.92 * bv + .62))
    // 動いていないときは、ほかの演目と同じ色から始める
    return mixColor(
        Projector.tint(bv),
        mixColor(tint(kelvin, d), 0xFFFFFF, .35 * ramp(ln(d), .4, 2.0)),
        min(1.0, 2.5 * abs(ln(d))),
    )
  }

  /** 前の星は少し大きく、後ろの星は小さくする（等級）。密集した所が塗りつぶされないよう、控えめにしてある。 */
  fun brighter(seen: Vector3f, s: Double) = (.55 * ln(doppler(seen, s))).coerceIn(-1.2, 1.0)

  fun veil(seen: Vector3f, s: Double) = remains(doppler(seen, s))

  fun stars(s: Double) = 1 - ramp(s, 154.0, 160.5)

  // ---- 天の川と、暗い星

  private fun shown(s: Double, late: Double) =
      ramp(s, .6 + 3.0 * late, 2.6 + 3.0 * late) * (1 - ramp(s, 151.5 + 4 * late, 155.5 + 4 * late))

  /** 空に貼り付いた光。[at] は向き、[along] はそのすぐ隣の向き（どちらも赤道座標）。 */
  private class Patch(val at: Vector3f, val along: Vector3f)

  /** いまの見え方。[size] は、止まっているときの何倍の大きさに見えるか。 */
  private class Seen(val at: Vector3f, val along: Vector3f, val doppler: Double) {
    /** 光行差は形を変えずに、大きさだけを変える。 */
    val size = 1 / doppler
  }

  private fun Patch.seen(scene: Show.Scene, s: Double): Seen {
    val p = lens(scene.rotation.transform(Vector3f(at)), s)
    val q = lens(scene.rotation.transform(Vector3f(along)), s)
    return Seen(p, q.sub(p), doppler(p, s))
  }

  private class Cell(
      val l: Double,
      val b: Double,
      val rgb: Int,
      val light: Double,
      val area: Double,
  )

  /** 天の川の写真を分けた表。帯から離れた小さな光（マゼラン雲）は、板の形が見えてしまうので使わない。 */
  private val cells by lazy {
    Catalog.rows("milkyway.csv")
        .map { r ->
          val (l, b, w, h) = r.map { it.toDoubleOrNull() ?: .0 }
          val rgb = r[4].toInt(16)
          val light = maxOf(rgb shr 16 and 255, rgb shr 8 and 255, rgb and 255) / 255.0
          Cell(l, b, rgb, light, w * h * cos(Math.toRadians(b)))
        }
        .filter { abs(it.b) < 27 }
  }

  private fun near(l: Double, b: Double, turn: Double): Patch {
    val at = Sky.galactic(l, b)
    val east = Sky.galactic(l + .5, b).sub(at).normalize()
    val north = Vector3f(at).cross(east)
    val side = east.mul(cos(turn).toFloat()).add(north.mul(sin(turn).toFloat())).mul(.01f).add(at)
    return Patch(at, side.normalize())
  }

  /** 明るい所ほど多く引く。 */
  private fun pick(rng: Random, power: Double): Cell {
    val total = cells.sumOf { it.area * it.light.pow(power) }
    var left = rng.nextDouble(total)
    return cells.first {
      left -= it.area * it.light.pow(power)
      left <= 0
    }
  }

  /** 天の川のにじみ。前へ集まると縮んで濃くなり、輪になって進む向きを囲む。 */
  private fun haze(rng: Random, fine: Boolean): Swarm.Part {
    val cell = pick(rng, if (fine) 1.5 else 1.0)
    val spread = if (fine) 2.0 else 3.5
    val patch =
        near(
            cell.l + rng.nextDouble(-spread, spread),
            cell.b + rng.nextDouble(-spread, spread),
            rng.nextDouble(-.5, .5),
        )
    val length = Math.toRadians(if (fine) rng.nextDouble(2.5, 6.0) else rng.nextDouble(9.0, 16.0))
    val width = length * (if (fine) rng.nextDouble(.16, .34) else rng.nextDouble(.34, .52))
    val (late, grain) = rng.nextDouble() to rng.nextDouble()
    val base = if (fine) .17 else .135
    val kelvin = rng.nextDouble(4700.0, 7200.0)
    val far = 22.6 + 1.2 * grain
    val rest = mixColor(cell.rgb, 0x8C9CC8, .35)
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val p = patch.seen(scene, s)
      val floor = aboveFloor(Vector3f(p.at).mul(21f))
      // 後ろへ回ると大きく広がって板の形が見えるので、星より先に沈める
      val light = ramp(p.doppler, .55, 1.0) * shown(s, late) * floor
      val front = ramp(ln(p.doppler), .3, 1.9)
      // 赤い空の上で灰色に見えないよう、沈む側は色を強める
      val warm = if (p.doppler < 1) p.doppler.pow(2.4) else p.doppler
      val alpha = base * (1 + .9 * front)
      if (light < .05 + .3 * late) return@Part null
      // 前では増光し、後ろでは沈む。明るさは色で付け、濃さは変えない
      val gain = (.35 + .95 * cell.light) * p.doppler.pow(.75)
      val color =
          mixColor(
              mixColor(rest, tint(kelvin, warm), min(1.0, 2.2 * abs(ln(p.doppler)))),
              0xFFFFFF,
              .28 * front,
          )
      val bright =
          light *
              min(if (fine) 1.0 else .55 + .3 * front, gain * (if (fine) .78 else .5)) *
              (.9 + .2 * grain)
      if (bright < .09) return@Part null
      val at = Vector3f(p.at).mul(far.toFloat())
      val (l, w) = min(.6, length * p.size) * far to min(.3, width * p.size) * far
      ray(at, p.along, l, w, tone(color, bright), alpha)
    }
  }

  /** [at] を真ん中に、[along] へ伸びる細い光。 */
  private fun ray(
      at: Vector3f,
      along: Vector3f,
      length: Double,
      width: Double,
      color: Int,
      light: Double,
  ) =
      Swarm.Pose(
          Cut.needle(max(.09, length), max(.03, width)).at(at, Sky.facing(at, along)),
          Swarm.argb(color, light),
      )

  /** 星表にない暗い星。正面に集まると、冠の中の砂粒のような光になる。 */
  private fun faint(rng: Random): Swarm.Part {
    val patch =
        if (rng.nextDouble() < .55) {
          val cell = pick(rng, 1.2)
          near(cell.l + rng.nextDouble(-4.0, 4.0), cell.b + rng.nextDouble(-4.0, 4.0), .3)
        } else
            near(
                rng.nextDouble(360.0),
                Math.toDegrees(PI / 2 - acos(rng.nextDouble(-.98, .98))),
                .3,
            )
    val kelvin = 3400 * 4.2.pow(rng.nextDouble())
    val bright = .30 + .55 * rng.nextDouble().pow(2.5)
    val (late, turn) = rng.nextDouble() to rng.nextDouble(PI)
    val size = .055 + .05 * bright
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val p = patch.seen(scene, s)
      val at = Vector3f(p.at).mul(21.9f)
      val light = bright * remains(p.doppler) * p.doppler.pow(.45) * shown(s, late) * aboveFloor(at)
      if (light < .16) return@Part null
      dot(
          at,
          size * p.doppler.coerceIn(.8, 1.5).pow(.4),
          mixColor(tint(kelvin, p.doppler), 0xFFFFFF, .35 * ramp(ln(p.doppler), .4, 2.0)),
          min(.95, light),
          turn,
      )
    }
  }

  /** 進む向きから [angle]（ラジアン）離れた所の、星の奥の空の色。正面は菫色、横は深い赤、後ろは何もない黒。 */
  private fun depth(angle: Double, s: Double): Int {
    val k = squeeze(s)
    val fast = ramp(ln(k), .25, 2.0)
    val d = 2 / ((k + 1 / k) - (k - 1 / k) * cos(angle))
    val violet = exp(-(angle / (.13 + .19 * fast)).pow(1.35)) * fast
    val red = ramp(d, .15, .58) * (1 - ramp(d, .58, 1.5)) * ramp(ln(k), .2, 1.6)
    val glow = tone(mixColor(0x2C1678, 0x737CFF, violet), .86 * violet)
    return mixColor(glow, 0x360805, .95 * red)
  }

  /** 星の奥に敷く、不透明な輪。 */
  private fun backdrop(): List<Swarm.Part> {
    val edges =
        generateSequence(.0) { it + if (it < 21) 1.3 else if (it < 34) 2.2 else 3.4 }
            .takeWhile { it < 110 }
    return rings(ahead, edges.toList(), BACK).map { plate ->
      Swarm.Part { scene ->
        val color = depth(plate.angle, scene.t * 60)
        if (maxOf(color shr 16 and 255, color and 255) < 3) null else plate.pose(color)
      }
    }
  }

  private const val BACK = 27.0

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(1_905)
    return buildList<List<Swarm.Part>> {
      // 奥の空は継ぎ目が見えないよう、同じ tick に送る
      add(backdrop())
      repeat(1500) { add(listOf(haze(rng, false))) }
      repeat(790) { add(listOf(faint(rng))) }
      repeat(850) { add(listOf(haze(rng, true))) }
    }
  }
}
