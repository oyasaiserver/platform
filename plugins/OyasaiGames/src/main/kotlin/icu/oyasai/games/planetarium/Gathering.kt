package icu.oyasai.games.planetarium

import java.util.UUID
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.joml.Vector3f

/** 『おやさいの空』の1回の上映。プレイヤーの星、みんなの星座、描いている途中の星座をまとめる。 */
class Gathering(
    private val plugin: Plugin,
    private val center: Location,
    private val community: Community,
    /** その人にだけ、星の説明を出す。 */
    private val introduce: (Player, Star) -> Unit,
) {
  private class Sketching(val draft: Draft, val sketch: Sketch)

  private val lights = Lights(plugin, center)
  private val exhibit = Exhibit(plugin, center)
  private val sketches = HashMap<UUID, Sketching>()

  /** 描き終わって、消えていく途中のもの。 */
  private val ending = ArrayList<Sketch>()

  /** 自分の星の場所を伝え終わった人と、「このあと昇る」とだけ伝えた人。 */
  private val greeted = HashSet<UUID>()
  private val waiting = HashSet<UUID>()

  /** この上映で、灯ったことを知らせた人。出入りを繰り返しても何度も知らせない。 */
  private val announced = HashSet<UUID>()
  private var tick = 0

  val size
    get() =
        lights.size +
            exhibit.size +
            sketches.values.sumOf { it.sketch.size } +
            ending.sumOf { it.size }

  val stars: List<Star>
    get() = lights.stars

  fun tick(scene: (Int) -> Show.Scene, audience: List<Player>) {
    val now = scene(0)
    if (tick++ % GATHER == 0) {
      for (r in lights.gather(community.gather(), now.seconds)) arrive(r, now, audience)
    }
    lights.tick(scene, audience)
    val inside = audience.mapTo(HashSet()) { it.uniqueId }
    exhibit.tick(
        scene,
        audience,
        community.drawings.all,
        sketches.values.mapNotNull { it.draft.middle },
    ) { d ->
      if (d.author in inside) 0 else if (community.star(d.author)?.online == true) 1 else 2
    }
    for (s in sketches.values) s.sketch.tick(s.draft, scene)
    ending.removeIf { !it.leave(scene) }
    if (tick % GATHER == 0 && now.seconds > DARK) for (p in audience) greet(p, now)
  }

  private fun arrive(r: Resident, scene: Show.Scene, audience: List<Player>) {
    // 上映を見ている本人が入り直したときは、下の [greet] で伝える
    if (!announced.add(r.who)) return
    val at = Projector.direction(scene, r.body)
    val where = if (at.y > LOW) Show.direction(at) + "に　" else ""
    val others = audience.filter { it.uniqueId != r.who }
    say(others, "$where${r.owner} さんの星が灯りました", NamedTextColor.GRAY)
    Glow.chime(others, CHIME, if (at.y > 0) at else UP, .8f)
  }

  /** 自分の星がどこにあるかを、見える高さに来てから1度だけ伝える。 */
  private fun greet(player: Player, now: Show.Scene) {
    val who = player.uniqueId
    if (who in greeted) return
    val star = lights.stars.firstOrNull { it.who == who } ?: return
    val at = Projector.direction(now, star.body)
    if (at.y > LOW) {
      greeted += who
      say(listOf(player), "あなたの星は　${Show.direction(at)}で光っています", NamedTextColor.AQUA)
      introduce(player, star)
      return
    }
    if (!waiting.add(who)) return
    val rises =
        generateSequence(now.t) { it + .1 }
            .takeWhile { it < now.show.course.minutes - .1 }
            .any { now.show.sky(it).transform(Vector3f(star.direction)).y > LOW }
    say(
        listOf(player),
        if (rises) "あなたの星は　このあと東の空から昇ってきます" else "あなたの星は　もう地平線に沈みました　次の上映で会えます",
        NamedTextColor.AQUA,
    )
  }

  private fun say(to: List<Player>, text: String, color: NamedTextColor) = to.forEach {
    it.sendMessage(Component.text(text, color))
  }

  /** [player] が描いている途中の [draft] を、本人に見せる。 */
  fun sketch(player: Player, draft: Draft) {
    if (sketches[player.uniqueId]?.draft === draft) return
    stopSketch(player.uniqueId)
    sketches[player.uniqueId] = Sketching(draft, Sketch(plugin, center, player))
  }

  fun stopSketch(who: UUID) {
    sketches.remove(who)?.let { ending += it.sketch }
  }

  fun reveal(d: Drawing, scene: Show.Scene) = exhibit.reveal(d, scene)

  fun clear() {
    lights.clear()
    exhibit.clear()
    sketches.values.forEach { it.sketch.clear() }
    sketches.clear()
    ending.forEach(Sketch::clear)
    ending.clear()
    greeted.clear()
    waiting.clear()
    announced.clear()
    tick = 0
  }

  private companion object {
    /** 出入りを調べる間隔（tick）。 */
    const val GATHER = 10

    /** 星が出そろうころ（秒）。 */
    const val DARK = 5.0

    /** 高さ12度の sin。 */
    val LOW = kotlin.math.sin(Math.toRadians(12.0)).toFloat()
    val UP = Vector3f(0f, 1f, 0f)
    const val CHIME = 1.5f
  }
}
