package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import org.joml.Vector2d
import org.joml.Vector3f

/**
 * 太陽を回る彗星と、性質の違うふたつの尾。青いイオンの尾は太陽の反対へまっすぐ伸び、金色のちりの尾は通ってきた側へ曲がって広がる。
 *
 * 形は見え方をまねた模式図で、実在の彗星の位置や軌道ではない。太陽の目印も演出用の板で、星表の太陽とは別のもの。
 */
internal object CometTails {
  private val sheet = Sheet(40.0)
  private val SUN = Vector2d(.0, -.32)

  private val x =
      Curve(
          .0 to .86,
          24.0 to .63,
          48.0 to .32,
          72.0 to .0,
          96.0 to -.32,
          120.0 to -.63,
          144.0 to -.86,
      )
  private val y =
      Curve(
          .0 to -.16,
          24.0 to -.09,
          48.0 to .02,
          72.0 to .06,
          96.0 to .02,
          120.0 to -.09,
          144.0 to -.16,
      )
  private val length =
      Curve(
          .0 to .05,
          24.0 to .34,
          48.0 to .92,
          72.0 to 1.80,
          96.0 to 1.30,
          120.0 to .48,
          144.0 to .05,
      )

  /** ある時刻の頭と尾の向き。同じ時刻の板で使い回す。 */
  private class Frame(val s: Double) {
    val head = Vector2d(x(s), y(s))
    val away: Vector2d = Vector2d(head).sub(SUN).normalize()
    val reach = length(s)

    /** 尾の根元の幅。短い間は細くする。 */
    val root = .020 * min(1.0, reach / .4)

    /** 短い尾に板が集まりすぎないよう、長さに合わせて出す割合。 */
    val crowd = min(1.0, .22 + .85 * reach)

    /** イオンの尾の、根元から [u]（0〜1）・横へ [v]（-1〜1）の点。 */
    fun ion(u: Double, v: Double): Vector2d {
      val side = v * (.55 * root + .028 * reach * u)
      return Vector2d(
          head.x + reach * u * away.x + side * away.y,
          head.y + reach * u * away.y - side * away.x,
      )
    }

    /** ちりの尾の、根元から [u]（0〜1）・横へ [v]（-1〜1）の点。 */
    fun dust(u: Double, v: Double): Vector2d {
      val (out, back) = .75 * u to .40 * u * u
      // 中心線に直角な向きへ広げる
      val (dx, dy) = .75 * away.x + .80 * u * away.y to .75 * away.y - .80 * u * away.x
      val side = v * spread(u) / hypot(dx, dy)
      return Vector2d(
          head.x + reach * (out * away.x + back * away.y) + side * dy,
          head.y + reach * (out * away.y - back * away.x) - side * dx,
      )
    }

    /** 金色の扇の、中心線から縁まで。 */
    fun spread(u: Double) = root + .15 * reach * u.pow(1.15)
  }

  @Volatile private var last: Frame? = null

  private fun frame(s: Double): Frame = last?.takeIf { it.s == s } ?: Frame(s).also { last = it }

  /** 頭の向き。 */
  fun head(s: Double) = sheet.at(frame(s).head)

  /** 青い尾の中心線の、根元から [u]（0〜1）の向き。 */
  fun ion(s: Double, u: Double) = sheet.at(frame(s).ion(u, .0))

  /** 金色の尾の中心線の、根元から [u]（0〜1）の向き。 */
  fun dust(s: Double, u: Double) = sheet.at(frame(s).dust(u, .0))

  /** にじみの段の数と、1段に重ねる四角の枚数。 */
  private const val STEPS = 26
  private const val TURNS = 3

  // 頭と尾が端の席からも離れて見えないよう、奥行きの差は小さくする
  private const val HEAD = 27.1
  private const val VEIL = 27.5
  private const val ION = 26.95
  private const val DUST = 27.15

  fun targets(s: Double) = buildList {
    if (s in 4.0..140.0)
        add(
            Hotspot(
                "comet.head",
                head(s).mul(HEAD.toFloat()),
                4.0,
                0x8CEBD2,
                2,
                "彗星の核とコマ",
                "氷とちりの小さな核",
                "太陽に近づくと氷が気体になり",
                "核を包む淡い雲が広がります",
            )
        )
    if (s in 16.0..122.0)
        add(
            Hotspot(
                "comet.ion",
                ion(s, .52).mul(ION.toFloat()),
                3.6,
                0x74CCFF,
                4,
                "イオンテイル",
                "青くまっすぐな尾",
                "電気を帯びたガスが太陽風に流され",
                "太陽と反対の側へ伸びます",
            )
        )
    if (s in 33.0..114.0)
        add(
            Hotspot(
                "comet.dust",
                dust(s, .61).mul(DUST.toFloat()),
                4.8,
                0xFFDCA0,
                1,
                "ダストテイル",
                "弧を描くちりの尾",
                "日光に押されたちりが軌道に沿って",
                "広がり、太陽の光を反射します",
            )
        )
  }

  fun parts(): List<List<Swarm.Part>> {
    val rng = Random(1_986)
    val head = halo(rng, 4.2, COMA, 1.0, 4.0, 8.0) { frame(it).head }
    val sun = halo(rng, 2.4, EMBER, 8.0, 14.0, 4.0) { SUN }
    val tails =
        List(280) { ion(rng, true) } +
            List(1050) { ion(rng, false) } +
            List(760) { dust(rng, true) } +
            List(1800) { dust(rng, false) }
    return listOf(head, sun) + tails.shuffled(rng).map(::listOf)
  }

  // ---- 頭と太陽

  /** 中心（0）から縁（1）への色。外へ行くほど空の色へ近づける。 */
  private val COMA =
      Palette(
          .0 to 0xFFFFFF,
          .10 to 0xE4FFF6,
          .24 to 0x8CEBD2,
          .48 to 0x379C88,
          .75 to 0x123C3A,
          1.0 to 0x07161B,
      )
  private val EMBER =
      Palette(
          .0 to 0xFFFDF2,
          .12 to 0xFFECB8,
          .28 to 0xFFB850,
          .50 to 0xB8651C,
          .75 to 0x42200C,
          1.0 to 0x180C09,
      )

  /**
   * 角のない丸いにじみ。大きさも向きも違う板を重ね、1枚ごとの明るさの差を小さくする。
   *
   * [size] は、いちばん外の直径。[start]〜[end] 秒に芯が灯り、[grow] 秒かけて外へ広がる。
   */
  private fun halo(
      rng: Random,
      size: Double,
      color: Palette,
      start: Double,
      end: Double,
      grow: Double,
      at: (Double) -> Vector2d,
  ): List<Swarm.Part> {
    val tilts = List(STEPS) { rng.nextDouble(PI / 2) }
    return List(STEPS * TURNS) { i ->
      // 奥の大きい板から順に置く。同じ段は30度ずつ回して丸に近づけ、段ごとの向きは散らす
      val u = 1 - (i / TURNS) / (STEPS - 1.0)
      val turn = tilts[i / TURNS] + i % TURNS * PI / 6
      val wide = (.07 + .93 * u.pow(1.25)) * size
      val alpha = if (u < .1) .7 else .118 + .10 * (1 - u).pow(2)
      Swarm.Part { scene ->
        val s = scene.t * 60
        val p = sheet.at(at(s), (if (u < .16) HEAD else VEIL) - .004 * i)
        val on = ramp(s, start + grow * u, end + grow * u) * (1 - ramp(s, 140 - 5 * u, 142 - 4 * u))
        val light = alpha * on * aboveFloor(p)
        if (light < Swarm.FAINTEST) null else glow(p, LEVEL_X, wide, wide, turn, color(u), light)
      }
    }
  }

  // ---- 尾

  /** 尾の中を先へ流れる位置。先端から根元へ戻る間は、送る間隔より長く消しておく。 */
  private fun flow(phase: Double, rate: Double, s: Double): Double? =
      ((phase + rate * s) % 1)
          .takeIf { it in REST / 2..1 - REST / 2 }
          ?.let { (it - REST / 2) / (1 - REST) }

  private const val REST = .06

  /** 横の位置。真ん中へ寄せて散らす。 */
  private fun across(rng: Random) = List(3) { rng.nextDouble(-1.0, 1.0) }.average()

  /** 青い尾の光。[bed] は面を作る広く淡い板、そうでなければ細い糸。 */
  private fun ion(rng: Random, bed: Boolean): Swarm.Part {
    val (phase, rate) = rng.nextDouble() to rng.nextDouble(.030, .050)
    val v = across(rng) * if (bed) .9 else 1.4
    val long = if (bed) rng.nextDouble(.10, .24) else rng.nextDouble(.06, .30)
    val thick = if (bed) rng.nextDouble(.45, .95) else rng.nextDouble(.05, .15)
    val alpha = if (bed) rng.nextDouble(.13, .19) else rng.nextDouble(.16, .44)
    val (rank, grain) = rng.nextDouble() to rng.nextDouble()
    val wave = rng.nextDouble(2 * PI)
    return Swarm.Part { scene ->
      val s = scene.t * 60
      val u = flow(phase, rate, s) ?: return@Part null
      val f = frame(s)
      if (rank > f.crowd) return@Part null
      val on =
          ramp(s, 6 + 6 * rank, 10 + 6 * rank) * (1 - ramp(s, 122 + 10 * rank, 126 + 10 * rank))
      // 先端へ行くほど、薄くする代わりに板を減らして細くする
      if (grain > 1.25 - u) return@Part null
      val bend = .22 * sin(7 * u - .5 * s + wave) * u
      val a = f.ion(max(.0, u - long / 2), v)
      val b = f.ion(min(1.03, u + long / 2), v + bend)
      val wide = thick * (.35 + .65 * u) * min(1.0, .3 + f.reach) * (1 - .45 * u * u)
      val color = mixColor(mixColor(0x74CCFF, 0x2E6FD8, u), 0xE6FFFA, .75 * (1 - u).pow(9))
      beam(
          a,
          b,
          ION,
          wide,
          Projector.dim(color, (1 - .80 * u.pow(2.4)) * (.80 + .20 * grain)),
          alpha * on,
      )
    }
  }

  /** 金色の尾の光。[bed] は面を作る広く淡い板、そうでなければ細い筋。 */
  private fun dust(rng: Random, bed: Boolean): Swarm.Part {
    val (phase, rate) = rng.nextDouble() to rng.nextDouble(.010, .018)
    // 淡く広い板は、1枚だけ扇の縁からはみ出すと形が見えるので、内側に置く
    val v =
        if (bed) generateSequence { across(rng) * .95 }.first { abs(it) < .5 }
        else across(rng) * 1.25
    val long = if (bed) rng.nextDouble(.12, .24) else rng.nextDouble(.05, .24)
    val thick = if (bed) rng.nextDouble(.50, .95) else rng.nextDouble(.012, .055)
    val alpha = if (bed) rng.nextDouble(.12, .17) else rng.nextDouble(.13, .32)
    val (rank, grain) = rng.nextDouble() to rng.nextDouble()
    return Swarm.Part { scene ->
      val s = scene.t * 60
      // 先のほうにも板を残し、扇の面が途切れないようにする
      val u = (flow(phase, rate, s) ?: return@Part null).pow(.80)
      val f = frame(s)
      if (rank > f.crowd) return@Part null
      val on =
          ramp(s, 21 + 5 * rank + 5 * u, 25 + 5 * rank + 5 * u) *
              (1 - ramp(s, 112 + 14 * rank, 117 + 14 * rank))
      if (grain > 1.45 - 1.1 * u * u - .8 * v * v) return@Part null
      val a = f.dust(max(.0, u - long / 2), v)
      val b = f.dust(min(1.06, u + long / 2), v)
      // 縁と先端では細くして、空へ溶かす
      val edge = (1 - .72 * min(1.0, abs(v))) * (1 - .45 * u * u)
      val wide = max(.03, thick * f.spread(u) * DUST * edge * if (bed) 1 - .35 * u * u else 1.0)
      val color = mixColor(mixColor(0xFFDCA0, 0xC87A38, u.pow(1.1)), 0xF4FFEE, .7 * (1 - u).pow(9))
      val bright = (1 - .84 * u.pow(2.4)) * (.80 + .20 * grain)
      beam(a, b, DUST, wide, Projector.dim(color, bright), alpha * on)
    }
  }

  private fun beam(
      a: Vector2d,
      b: Vector2d,
      radius: Double,
      width: Double,
      color: Int,
      light: Double,
  ): Swarm.Pose? {
    val (from, to) = sheet.at(a, radius) to sheet.at(b, radius)
    val seen = light * aboveFloor(Vector3f(from).add(to).div(2f))
    return if (seen < Swarm.FAINTEST) null else ray(from, to, width, color, seen, 2.2)
  }
}
