package icu.oyasai.games.planetarium

import java.util.UUID
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.joml.Vector3f

/** プレイヤーの星。サーバーにいる人の星は、にじみをまとってゆっくり息づく。 */
class Lights(plugin: Plugin, center: Location) {
  /** [since] は、最後に明るさが変わり始めた時刻（上映開始からの秒）。 */
  private class Light(val star: Resident, val born: Double) {
    var online = star.online
    var since = -SETTLED

    /** 0で微光星、1で一等星。 */
    fun level(s: Double): Double {
      val u = Show.clamp((s - since) / TURN)
      val eased = u * u * (3 - 2 * u)
      return if (online) eased else 1 - eased
    }

    /** 灯った瞬間に、大きく広がって収まる光。 */
    fun flare(s: Double): Double {
      val u = s - since
      return if (!online || u <= 0 || u > SETTLED) 0.0
      else sin(PI * Show.clamp(u / .9) / 2) * exp(-u / 1.6)
    }
  }

  private val swarm = Swarm(plugin, center, Swarm.Plan(0.0, emptyList()))
  private val lights = LinkedHashMap<UUID, Light>()

  val size
    get() = swarm.size

  /** 出ている星。左クリックで選べる。 */
  val stars
    get() = lights.values.map { it.star }

  /** [residents] にそろえ、新しくサーバーに入った人の星を返す。いなくなった人の星は、上映の間は残す。 */
  fun gather(residents: List<Resident>, seconds: Double): List<Resident> {
    val first = lights.isEmpty()
    val arrived = ArrayList<Resident>()
    for (r in residents) {
      if (r.who in lights) continue
      val light = Light(r, seconds)
      lights[r.who] = light
      if (r.online && !first) {
        light.since = seconds
        arrived += r
      }
      swarm.add(List(LAYERS) { layer -> Swarm.Part { pose(it, light, layer) } })
    }
    for (light in lights.values) {
      if (light.online == light.star.online) continue
      light.online = light.star.online
      light.since = seconds
      if (light.online) arrived += light.star
    }
    return arrived
  }

  fun tick(scene: (Int) -> Show.Scene, audience: List<Player>) = swarm.tick(scene, audience)

  fun clear() {
    swarm.clear()
    lights.clear()
  }

  /** 芯の1枚と、回して重ねたにじみ。 */
  private fun pose(scene: Show.Scene, light: Light, layer: Int): Swarm.Pose? {
    val star = light.star
    val p = Projector.direction(scene, star.body)
    if (Projector.isBelowFloor(p.y * RADIUS, 1f)) return null
    val s = scene.seconds
    val level = light.level(s)
    if (layer > 0 && level <= 0) return null
    val dark = Show.clamp((scene.limitingMagnitude - star.magnitude) / 1.2)
    val shown = dark * Show.clamp((s - light.born) / 1.5)
    val breath = sin(2 * PI * (s / BREATH + star.phase)) * level
    val flare = light.flare(s)
    val (side, rgb, alpha) =
        if (layer == 0) {
          // 灯っている間は、芯を白へ寄せる
          Triple(
              QUIET + (BRIGHT - QUIET) * level * (1 + .12 * breath) + .35 * flare,
              Projector.dim(star.color, .72 + .28 * level),
              .8 + .2 * level,
          )
        } else {
          val spread = SPREAD[layer - 1]
          Triple(
              BRIGHT * spread * (1 + .14 * breath + 1.3 * flare),
              star.color,
              level * (HAZE[layer - 1] * (1 + .4 * breath) + .3 * flare / layer),
          )
        }
    val turn = (PI / 4 + layer * PI / 6).toFloat()
    val facing = Sky.facing(p, LEVEL).rotateZ(turn)
    val at = Vector3f(p).mul(RADIUS + .02f * layer)
    val width = (Math.toRadians(side) * RADIUS).toFloat()
    return Swarm.Pose(
        Projector.plateAt(at, facing, width, width),
        Swarm.argb(rgb, Show.clamp(alpha * shown)),
    )
  }

  private companion object {
    /** にじみの大きさ（芯の何倍か）と濃さ。外ほど淡くして、四角い縁を目立たせない。 */
    val SPREAD = listOf(1.5, 2.2, 3.1, 4.1)
    val HAZE = listOf(.32, .16, .09, .05)
    val LAYERS = 1 + SPREAD.size
    const val RADIUS = Projector.STAR - .1f

    /** 芯の一辺（度）。 */
    const val QUIET = .34
    const val BRIGHT = .62

    /** 1回の呼吸と、明るさが変わりきるまで（秒）。 */
    const val BREATH = 4.6
    const val TURN = 2.2
    const val SETTLED = 12.0
    val LEVEL = Vector3f(0f, 1f, 0f)
  }
}
