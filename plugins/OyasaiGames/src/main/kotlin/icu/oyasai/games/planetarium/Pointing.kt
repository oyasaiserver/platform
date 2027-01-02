package icu.oyasai.games.planetarium

import icu.oyasai.games.planetarium.Glow.Part
import java.util.UUID
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.joml.Vector3f

/** 観客が星を指した印と、2人の視線が重なったときに浮かぶ星座。中にいる全員に見せる。 */
class Pointing(private val plugin: Plugin, private val center: Location) {
  /** 1人が指している天体。[slot] は同じ天体を指す人の中での順番。 */
  private class Pointer(val who: UUID, val target: CelestialTarget, val slot: Int, val glow: Glow)

  private val glows = ArrayList<Glow>()
  private val pointers = HashMap<UUID, Pointer>()

  /** 星座の略号またはスポットの ID と、共鳴で浮かんだ光。 */
  private val figures = HashMap<String, Glow>()
  private val resonance = Resonance()
  private var tick = 0

  private val chord = Chord()

  val size
    get() = glows.sumOf { it.size }

  /** [player] が指した [target] を、中にいる全員に知らせる。 */
  fun point(player: Player, target: CelestialTarget, scene: Show.Scene, audience: List<Player>) {
    val who = player.uniqueId
    if (!resonance.ready(who, tick)) return
    val direction =
        when (target) {
          is Star -> Projector.direction(scene, target.body)
          is Hotspot -> Vector3f(target.position(scene) ?: return).normalize()
        }
    pointers.remove(who)?.glow?.release()
    val taken = pointers.values.filter { it.target.id == target.id }.map { it.slot }
    val slot = generateSequence(0) { it + 1 }.first { it !in taken }
    val glow = glow(target, POINTER, POINTER_FADE, reticle(target, player, slot))
    glows += glow
    pointers[who] = Pointer(who, target, slot, glow)
    val pitch =
        when (target) {
          is Star -> pitch(target)
          is Hotspot -> (ROOT * SCALE[target.step]).toFloat()
        }
    Glow.chime(audience, pitch, direction, VOLUME)
    val match = resonance.point(who, target, tick) ?: return
    val id = if (target is Star) target.constellation else target.id
    if (figures[id]?.fading == false) return
    chord.play(HARMONY, direction, 4, 4)
    val parts =
        when (target) {
          is Star -> figure(match.first as Star, target, scene)
          is Hotspot -> frame(target, GOLD, 1.85)
        }
    if (parts.isEmpty()) return
    figures[id] = glow(target, FIGURE, FIGURE_FADE, parts).also(glows::add)
  }

  /** [star] の音を、[player] にだけ鳴らす。 */
  fun ring(player: Player, star: Star, scene: Show.Scene) =
      Glow.chime(listOf(player), pitch(star), Projector.direction(scene, star.body), VOLUME)

  private fun glow(target: CelestialTarget, life: Int, fade: Int, parts: List<Part>) =
      Glow(plugin, center, life, fade, parts, target)

  private fun frame(target: CelestialTarget, color: Int, size: Double) =
      (0 until 4).map { turn ->
        Part(null, color, .8) { scene, breath ->
          target.position(scene)?.let { Glow.side(it, turn, size * (1 + .07 * breath)) }
        }
      }

  /** 天体を囲む4本の細い線と、指した人の名前。 */
  private fun reticle(target: CelestialTarget, player: Player, slot: Int): List<Part> {
    val color =
        when (target) {
          is Hotspot -> target.color
          is Star -> if (target.bv < .4) SILVER else if (target.bv < .9) IVORY else AMBER
        }
    val size = .95 + .25 * slot
    val text = "· ${player.name}"
    val beside = (size + .3 + width(text) * NAME / 2).toFloat()
    val label =
        Part(Component.text(text), 0xD5DAE4, .8) { scene, _ ->
          target.position(scene)?.let {
            Projector.textAt(
                Vector3f(it).mul(Projector.LABEL / Projector.STAR),
                beside,
                -.12f * NAME - .6f * slot,
                NAME,
            )
          }
        }
    return frame(target, color, size) + label
  }

  /** 重なった星座の線と名前。線のない星座なら、2つの星を結ぶ。 */
  private fun figure(first: Star, second: Star, scene: Show.Scene): List<Part> {
    val id = second.constellation
    val sides = Catalog.segments.filter { it.constellation == id }.map { it.a to it.b }
    val lines = sides.ifEmpty {
      if (first === second) emptyList() else listOf(first.body to second.body)
    }
    val parts = lines.map { (a, b) ->
      Part(null, GOLD, .6) { now, _ ->
        Glow.line(now, a, b, FIGURE_RADIUS, .075f)
      }
    }
    // コースが名前を出しているなら、重ねて書かない
    if (sides.isEmpty() || scene.name(id) > 0) return parts
    val (name, at) = Catalog.figureNames.getValue(id)
    return parts +
        Part(Component.text(name), GOLD, .85) { now, _ ->
          val p = now.rotation.transform(Vector3f(at)).mul(Projector.LABEL)
          if (Projector.isBelowFloor(p.y, 1f)) null else Projector.textAt(p, 0f, -.4f, 3.2f)
        }
  }

  fun tick(scene: (Int) -> Show.Scene, audience: List<Player>, limit: Int = Int.MAX_VALUE) {
    tick++
    // 大勢で一斉に指したときは、古い印から一組ずつ片付けて新しい印を残す。
    while (glows.isNotEmpty() && size > limit) glows.removeAt(0).remove()
    chord.tick(audience, VOLUME)
    glows.removeIf { g -> (!g.tick(scene, audience)).also { if (it) g.remove() } }
    pointers.values.removeIf { it.glow !in glows }
    figures.values.removeIf { it !in glows }
  }

  fun clear() {
    glows.forEach(Glow::remove)
    glows.clear()
    pointers.clear()
    figures.clear()
    chord.clear()
    resonance.clear()
  }

  companion object {
    /** 五音音階（ド・レ・ミ・ソ・ラ）の周波数の比。どれを重ねても濁らない。 */
    val SCALE = listOf(1.0, 9 / 8.0, 5 / 4.0, 3 / 2.0, 5 / 3.0)

    /** 音階のドの、音の高さの倍率。 */
    const val ROOT = .75

    /** 視線が重なったときに続けて鳴らすソと、1オクターブ上のド。 */
    val HARMONY = listOf(ROOT * SCALE[3], ROOT * 2).map(Double::toFloat)

    /** 赤い星ほど低く、青い星ほど高い。 */
    fun pitch(star: Star): Float {
      val step = listOf(1.4, .9, .4, 0.0).count { star.bv < it }
      return (ROOT * SCALE[step]).toFloat()
    }

    /** 倍率1のときの、文字の幅（ブロック）のおよその値。 */
    private fun width(text: String) = text.map { NARROW[it] ?: 6 }.sum() / 40.0

    private val NARROW =
        mapOf('i' to 2, '·' to 2, 'l' to 3, 't' to 4, 'I' to 4, ' ' to 4, 'f' to 5, 'k' to 5)

    /** もとの音が小さいので、大きめの値でも控えめに聞こえる。 */
    private const val VOLUME = 1.4f
    private const val NAME = 2.3f

    private const val AMBER = 0xE9C88E
    private const val IVORY = 0xEFE4CC
    private const val SILVER = 0xD6E0F0
    private const val GOLD = 0xE8CC8C

    /** 印と星座を出しておく長さと、浮かぶ・消えるのにかける長さ（tick）。 */
    private const val POINTER = 92
    private const val POINTER_FADE = 14
    private const val FIGURE = 100
    private const val FIGURE_FADE = 24

    /** 星座線のすぐ手前。 */
    private const val FIGURE_RADIUS = Projector.LINE - .15f
  }
}
