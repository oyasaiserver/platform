package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.plugin.Plugin
import org.joml.Vector3f

/** 流星群。[radiant] から広がるように流れる。[rate] は1分に流れる数で、キーの間は滑らかに変わる。 */
class Shower(val span: Course.Span, val radiant: Vector3f, val rate: List<Course.Level>) {
  /** コース内の時刻 [t] に、1分あたり流れる数。 */
  fun perMinute(t: Double) =
      if (t < span.from || t >= span.to) 0.0
      else interpolate(rate, t, { it.at }) { it.value }.coerceAtLeast(0.0)
}

/** 時刻と道筋を決めて流す、大きな流れ星1つ。[from]・[to] はゲーム内の向き。 */
class Streak(val at: Double, val from: Vector3f, val to: Vector3f)

/** 流れ星。1つずつ出して、流れ終わったら消す。 */
class Meteors(private val plugin: Plugin, private val center: Location) {
  /** 天井を [from] から [to] へ走る道。 */
  class Path(val from: Vector3f, val to: Vector3f) {
    /** 道のりの割合 [u] の位置。弦の上を進むので、中心からは大円に沿って見える。 */
    fun at(u: Double, radius: Float): Vector3f = Vector3f(from).lerp(to, u.toFloat()).mul(radius)
  }

  /** 流れ星1つの見た目。[rise] は端まで走る tick 数、[fall] は着いてから薄れて消える tick 数。 */
  class Look(
      val width: Float,
      val rise: Int,
      val fall: Int,
      /** 道の長さの倍率。 */
      val stretch: Double,
      val core: Int,
      val glow: Int,
      /** 濃さ（0〜1）。 */
      val light: Double,
      /** 太く明るく、消えたあとに痕を残す。 */
      val fireball: Boolean = false,
  )

  /** 流れ星を作る板1枚。頭から、道の長さの [length] 倍までを覆う。[inward] だけ手前に置く。 */
  private class Layer(val length: Double, val width: Float, val argb: Int, val inward: Float)

  private inner class Meteor(val path: Path, val look: Look, val audience: List<Player>) {
    private var age = 0
    private val layers = layers(look)
    private val plates = layers.map { l ->
      spawn(audience).also { place(it, l, 0.0, 0.0, 0) }
    }

    val size
      get() = plates.size

    /** 頭が伸び、[Layer.length] まで伸びたら滑り、端に着いたら薄れて消える。終わったら false。 */
    fun tick(): Boolean {
      age++
      for ((e, l) in plates.zip(layers)) {
        val grown = max(1, (look.rise * l.length).roundToInt())
        when (age) {
          LEAD -> {
            e.viewRange = 1f
            e.backgroundColor = Color.fromARGB(l.argb)
            place(e, l, 0.0, l.length, grown)
          }
          LEAD + grown -> if (l.length < 1) place(e, l, 1 - l.length, 1.0, look.rise - grown)
        }
        if (age == LEAD + look.rise) {
          // 尾の後ろ半分を縮めながら、走った跡に淡く残って消える
          e.backgroundColor = Color.fromARGB(l.argb and 0xFFFFFF)
          place(e, l, 1 - .6 * l.length, 1.0, look.fall)
        }
      }
      return age < LEAD + look.rise + look.fall && plates.all { it.isValid }
    }

    /** 頭が端に着いた。痕を残すならこのとき。 */
    val burst
      get() = look.fireball && age == LEAD + look.rise - 1

    private fun place(e: TextDisplay, l: Layer, a: Double, b: Double, ticks: Int) {
      e.interpolationDelay = 0
      e.interpolationDuration = ticks
      val radius = RADIUS - l.inward
      // 太さも長さと同じ割合で変える。縦横の比が変わると、補間の途中で向きがぶれる
      val full = min(l.width, path.from.distance(path.to) * RADIUS * l.length.toFloat() / 12)
      val width = full * ((b - a) / l.length).coerceIn(.02, 1.0).toFloat()
      e.setTransformation(
          Cut.needleAt(path.at(a, radius), path.at(max(b, a + .02 * l.length), radius), width)
      )
    }

    fun remove() = plates.forEach(TextDisplay::remove)
  }

  /** 火球の消えたあとに残る淡い痕。上空の風でゆっくり曲がりながら広がり、溶ける。 */
  private inner class Train(path: Path, look: Look, audience: List<Player>) {
    private var age = 0
    private val along = Vector3f(path.to).sub(path.from)
    private val across = Vector3f(path.from).cross(along).normalize()
    private val drift = Random.nextDouble(.35, .75) * if (Random.nextBoolean()) 1 else -1
    private val phase = Random.nextDouble(2 * PI)
    private val nodes = (0..PIECES).map { path.at(.28 + .58 * it / PIECES, RADIUS + .1f) }
    private val moved = nodes.mapIndexed { i, p ->
      val bend = drift * (.6 + sin(phase + i * .8))
      Vector3f(p).add(Vector3f(across).mul(bend.toFloat()))
    }
    private val width = look.width
    private val plates =
        (0 until 2 * PIECES).map { k ->
          spawn(audience).also { e ->
            // 細い芯と、太くにじむ外側。重なりが切れないよう、奥行きを比べずに混ぜる
            e.isSeeThrough = true
            e.viewRange = 1f
            e.backgroundColor = Color.fromARGB(if (k < PIECES) 0x52E4FFF2 else 0x229FF0D8)
            shape(e, k, nodes, 1f, 0)
          }
        }

    val size
      get() = plates.size

    fun tick(): Boolean {
      age++
      if (age == LEAD) {
        plates.forEachIndexed { k, e ->
          // 透明にすると途中で急に消えるので、薄いまま黒へ落とす
          e.backgroundColor = Color.fromARGB(GONE)
          shape(e, k, moved, 2.6f, TRAIN)
        }
      }
      return age < LEAD + TRAIN && plates.all { it.isValid }
    }

    private fun shape(e: TextDisplay, k: Int, points: List<Vector3f>, spread: Float, ticks: Int) {
      val i = k % PIECES
      val w = width * spread * if (k < PIECES) .5f else 1.6f
      e.interpolationDelay = 0
      e.interpolationDuration = ticks
      // 前後の板と深く重ねて、つなぎ目の細りを埋める
      val (a, b) = points[i] to points[i + 1]
      val over = Vector3f(b).sub(a).mul(1.4f)
      e.setTransformation(Cut.needleAt(Vector3f(a).sub(over), Vector3f(b).add(over), w))
    }

    fun remove() = plates.forEach(TextDisplay::remove)
  }

  private fun spawn(audience: List<Player>): TextDisplay =
      Swarm.spawnPlate(center).also { e -> audience.forEach { it.showEntity(plugin, e) } }

  private val flying = ArrayList<Meteor>()
  private val trains = ArrayList<Train>()
  /** 前の tick の時刻。 */
  private var last: Double? = null

  val size
    get() = flying.sumOf { it.size } + trains.sumOf { it.size }

  /** 1 tick 進める。[leaving] なら新しく流さず、流れているものだけを終わらせる。 */
  fun tick(scene: Show.Scene, audience: List<Player>, leaving: Boolean = false) {
    flying.removeIf { m -> (!m.tick()).also { if (it) m.remove() } }
    trains.removeIf { t -> (!t.tick()).also { if (it) t.remove() } }
    if (leaving) return
    for (m in flying) if (m.burst) trains += Train(m.path, m.look, audience)
    for (s in scene.show.course.showers) {
      val radiant = scene.rotation.transform(Vector3f(s.radiant))
      // 1 tick に1つより多く流れることもある
      val expected = s.perMinute(scene.t) * scene.show.course.speed / 1200
      repeat(expected.toInt() + if (Random.nextDouble() < expected % 1) 1 else 0) {
        // 嵐では数を増やしても、目を引く火球が続きすぎないようにする
        val look = look(Random.Default, FIREBALLS * min(1.0, .8 / expected))
        path(radiant, Random.Default, look.stretch)?.let { flying += Meteor(it, look, audience) }
      }
    }
    for (s in scene.show.course.streaks) {
      if ((last ?: scene.t) < s.at && scene.t >= s.at)
          flying += Meteor(Path(s.from, s.to), GREAT, audience)
    }
    last = scene.t
  }

  fun clear() {
    flying.forEach(Meteor::remove)
    trains.forEach(Train::remove)
    flying.clear()
    trains.clear()
    last = null
  }

  companion object {
    private const val RADIUS = 21.2f

    /** 出してから動かし始めるまで。 */
    private const val LEAD = 2

    /** 痕が溶けきるまでと、その折れ線の数。 */
    private const val TRAIN = 48
    private const val PIECES = 8
    private const val GONE = 0x1C000000

    /** 火球になる割合。 */
    const val FIREBALLS = .06

    private const val WHITE = 0xFFFFFF

    /** [Streak] の見た目。 */
    private val GREAT = Look(.34f, 22, 18, 1.0, WHITE, 0x9FD8FF, 1.0, true)

    /** 流れ星1つの見た目を選ぶ。暗いものほど多い。[fireballs] は火球になる割合。 */
    fun look(random: Random, fireballs: Double = FIREBALLS): Look {
      // 0 が多く、1 はまれ
      val bright = -kotlin.math.ln(1 - random.nextDouble() * (1 - exp(-3.2))) / 3.2
      val width = (.1 + .2 * bright).toFloat()
      val light = .62 + .38 * bright
      val kind = random.nextDouble()
      return when {
        kind < fireballs -> {
          val warm = random.nextDouble() < .35
          Look(
              (.24 + .12 * random.nextDouble()).toFloat(),
              random.nextInt(12, 18),
              12,
              random.nextDouble(1.5, 2.0),
              WHITE,
              if (warm) 0xFFB45E else 0x7FE0D0,
              1.0,
              true,
          )
        }
        // 青白く速い
        kind < .52 ->
            Look(
                width,
                random.nextInt(4, 7),
                random.nextInt(20, 32),
                random.nextDouble(1.2, 1.9),
                0xE4F0FF,
                0x6FA4FF,
                light,
            )
        // 標準の白
        kind < .85 ->
            Look(
                width,
                random.nextInt(7, 11),
                random.nextInt(18, 30),
                random.nextDouble(.8, 1.6),
                0xFAFCFF,
                0xA9BEE8,
                light,
            )
        // 琥珀色で遅く、明るめ
        else ->
            Look(
                width * 1.35f,
                random.nextInt(10, 16),
                random.nextInt(20, 34),
                random.nextDouble(1.0, 1.7),
                0xFFF0D2,
                0xFF9A42,
                max(.7, light),
            )
      }
    }

    /** 尾は細く淡く、頭へ向かって太く明るくなるように重ねる。 */
    private fun layers(look: Look): List<Layer> {
      fun argb(rgb: Int, alpha: Double) = (255 * alpha * look.light).toInt() shl 24 or rgb
      val w = look.width
      val tail = Layer(1.0, w * .8f, argb(look.glow, .55), 0f)
      val body = Layer(.62, w * .9f, argb(look.core, .6), .03f)
      val head = Layer(.34, w, argb(look.core, 1.0), .06f)
      return when {
        look.fireball ->
            listOf(
                Layer(1.0, w * 3f, argb(look.glow, .2), -.06f),
                Layer(.7, w * 1.8f, argb(look.glow, .34), -.03f),
                tail,
                body,
                Layer(.36, w * .85f, argb(look.core, 1.0), .06f),
            )
        look.light < .6 -> listOf(tail, Layer(.5, w, argb(look.core, .95), .03f))
        else -> listOf(tail, body, head)
      }
    }

    /** [radiant] から遠ざかる向きの道。放射点に近いほど短い。放射点が沈んでいれば流れない。 */
    fun path(radiant: Vector3f, random: Random, stretch: Double = 1.0): Path? {
      if (radiant.y < 0) return null
      val from = Sky.horizontal(random.nextDouble(360.0), random.nextDouble(14.0, 80.0))
      val apart = acos(from.dot(radiant).toDouble().coerceIn(-1.0, 1.0))
      if (apart < .05 || apart > PI - .05) return null
      val away = Vector3f(from).mul(cos(apart).toFloat()).sub(radiant).normalize()
      val length = Math.toRadians((8 + 22 * sin(apart) * random.nextDouble(.6, 1.0)) * stretch)
      val to = Vector3f(from).mul(cos(length).toFloat()).add(away.mul(sin(length).toFloat()))
      // 地面へ突き抜けるものは出さない
      return if (to.y < .06f) null else Path(from, to)
    }
  }
}
