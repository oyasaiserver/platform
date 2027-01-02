package icu.oyasai.games.planetarium

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.SoundCategory
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.plugin.Plugin
import org.bukkit.util.Transformation
import org.joml.Vector3f

/** 空と一緒に動きながら、浮かんで [life] tick で消える光のひとまとまり。印・星座の線・名前に使う。 */
class Glow(
    private val plugin: Plugin,
    private val center: Location,
    life: Int,
    private val fade: Int,
    private val parts: List<Part>,
    private val follows: CelestialTarget? = null,
) {
  /** 板1枚か文字1つ。[place] は、その時刻と呼吸（-1〜1）での姿。見えないときは null。 */
  class Part(
      val text: Component?,
      val color: Int,
      val alpha: Double,
      val place: (Show.Scene, Double) -> Transformation?,
  )

  private var age = 0

  /** 消え始めた時刻。 */
  private var fadeAt = life - fade
  private val crowd = Crowd(plugin)
  private val entities = parts.map(::spawn)
  private val sent = arrayOfNulls<Transformation>(parts.size)
  val fading
    get() = age >= fadeAt

  val size
    get() = entities.size

  /** 途中でも消し始める。 */
  fun release() {
    fadeAt = min(fadeAt, max(age, Period.LEAD))
  }

  private fun strength(age: Int) =
      Show.clamp((age - Period.LEAD) / fade.toDouble()) *
          Show.clamp(1 - (age - fadeAt) / fade.toDouble())

  private fun spawn(part: Part) =
      center.world.spawn(center, TextDisplay::class.java) { e ->
        e.isPersistent = false
        e.isVisibleByDefault = false
        e.addScoreboardTag(Projector.TAG)
        e.brightness = Display.Brightness(15, 15)
        e.billboard = Display.Billboard.FIXED
        e.lineWidth = 1000
        e.text(part.text?.color(TextColor.color(part.color)) ?: Component.text(" "))
        e.backgroundColor = Color.fromARGB(0)
        e.textOpacity = CLEAR
        e.viewRange = 0f
      }

  /** 1 tick 進める。消え終わったら false。 */
  fun tick(scene: (Int) -> Show.Scene, audience: List<Player>): Boolean {
    age++
    if (age > fadeAt + fade || entities.any { !it.isValid }) return false
    if (follows is Hotspot) {
      if (follows.position(scene(0)) == null) return false
      if (!fading && follows.position(scene(fade)) == null) release()
    }
    val step = if (follows is Hotspot) Swarm.SWIFT else STEP
    // 見える空は [Projector.LAG] だけ遅れているので、同じだけ遅らせる
    if (age == 1) place(scene(-Projector.LAG), 0)
    else if ((age - Period.LEAD) % step == 0) place(scene(step), step + Projector.LAG)
    // 文字の濃さはクライアントの補間に任せると途中で飛ぶので、1 tick ずつ送る
    for ((part, e) in parts.zip(entities)) {
      if (part.text == null) continue
      val alpha = (255 * part.alpha * strength(age) * scene(0).light).toInt()
      e.textOpacity = if (alpha < Projector.MIN_ALPHA) CLEAR else alpha.toByte()
    }
    crowd.sync(audience, entities)
    return true
  }

  private fun place(scene: Show.Scene, ticks: Int) {
    val then = age + ticks
    val breath = sin(2 * PI * then / BREATH)
    val strength = strength(then) * scene.light
    for ((i, part) in parts.withIndex()) {
      val e = entities[i]
      val to = part.place(scene, breath)
      if (to == null) {
        e.viewRange = 0f
        sent[i] = null
        continue
      }
      val alpha = 255 * part.alpha * strength * (.85 + .15 * breath)
      val color = Color.fromARGB(alpha.toInt() shl 24 or part.color)
      val repaint = part.text == null && e.backgroundColor != color
      // 同じ姿を送り直すと、クライアントは直前の動きを最初から再生してしまう
      if (!repaint && sent[i] == to) continue
      e.interpolationDelay = 0
      e.interpolationDuration = if (sent[i] == null) 0 else ticks
      if (repaint) e.backgroundColor = color
      e.setTransformation(to)
      e.viewRange = 1f
      sent[i] = to
    }
  }

  fun remove() = entities.forEach(TextDisplay::remove)

  companion object {
    private const val CLEAR: Byte = 4

    /** 1回の呼吸の長さと、姿を送る間隔（tick）。 */
    private const val BREATH = 36.0
    private const val STEP = 5

    /** 両端がこれより離れた線（cos60°）は出さない。 */
    private const val TORN = .5f

    /** [a] と [b] を結ぶ線。床の下にあるときと、両端が離れすぎたときは null。 */
    fun line(scene: Show.Scene, a: Body, b: Body, radius: Float, width: Float): Transformation? {
      val from = Projector.direction(scene, a)
      val to = Projector.direction(scene, b)
      // 遠くへ行って両端の星が離れたら、客席を横切ってしまう
      if (from.dot(to) < TORN) return null
      from.mul(radius)
      to.mul(radius)
      if (Projector.isBelowFloor(max(from.y, to.y), 0f)) return null
      return Projector.barAt(from, to, width)
    }

    /** [at] を囲むひし形の辺の1本。[turn] は0〜3で、角は少し空ける。[size] は中心から角まで。 */
    fun side(at: Vector3f, turn: Int, size: Double): Transformation {
      val facing = Sky.facing(at, Sky.level(at))
      fun corner(quarter: Int): Vector3f {
        val a = quarter * PI / 2
        return facing.transform(Vector3f((size * cos(a)).toFloat(), (size * sin(a)).toFloat(), 0f))
      }
      val (a, b) = corner(turn) to corner(turn + 1)
      return Projector.barAt(
          Vector3f(at).add(Vector3f(a).lerp(b, .2f)),
          Vector3f(at).add(Vector3f(a).lerp(b, .8f)),
          .08f,
      )
    }

    private const val CHIME = "block.amethyst_block.chime"

    /** 向き [direction] から、それぞれの人にだけ聞こえるように澄んだ音を鳴らす。 */
    fun chime(audience: Collection<Player>, pitch: Float, direction: Vector3f, volume: Float) {
      for (player in audience) {
        val at = player.eyeLocation.add(direction.x * 5.0, direction.y * 5.0, direction.z * 5.0)
        player.playSound(at, CHIME, SoundCategory.PLAYERS, volume, pitch)
      }
    }
  }
}

/** 少しずつ遅らせて鳴らす、和音の1音ずつ。 */
class Chord {
  private class Note(val at: Int, val pitch: Float, val from: Vector3f)

  private val notes = ArrayList<Note>()
  private var tick = 0

  /** [first] tick 後から [gap] tick おきに [pitches] を鳴らす。 */
  fun play(pitches: List<Float>, from: Vector3f, first: Int, gap: Int) =
      pitches.forEachIndexed { i, pitch ->
        notes += Note(tick + first + gap * i, pitch, from)
      }

  fun tick(audience: Collection<Player>, volume: Float) {
    tick++
    notes.removeIf { n ->
      (n.at <= tick).also { if (it) Glow.chime(audience, n.pitch, n.from, volume) }
    }
  }

  fun clear() = notes.clear()
}
