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
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.plugin.Plugin
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f

/** 選んだ星の印と説明。押した人にだけ見せる。その場に浮かんで消え、出ている間は空と一緒に動く。 */
class StarCard(
    plugin: Plugin,
    private val center: Location,
    player: Player,
    val target: CelestialTarget,
    scene: Show.Scene,
) {
  private val details = target.lines
  private val lines = 1 + details.size
  private val at =
      when (target) {
        is Star -> Projector.direction(scene, target.body).mul(Projector.STAR)
        is Hotspot -> target.at
      }
  private val life = if (target is Hotspot) 160 else LIFE
  /** 星のすぐ後ろに置く、ひし形の光。 */
  private val halo = spawn(Component.text(" "))
  private val card =
      spawn(
          Component.text(target.title, TextColor.color(0xFFE08A))
              .append(
                  Component.text(
                      details.joinToString("") { "\n$it" },
                      TextColor.color(0xE6EBF5),
                  )
              )
      )

  /** 押したときの目の位置（中心から）。あとで歩いても、カードは動かさない。 */
  private val eye = player.eyeLocation.toVector().subtract(center.toVector()).toVector3f()

  /** 押したときの画面の右。真上の星でも、押した人から水平に読める。 */
  private val right =
      Math.toRadians(player.eyeLocation.yaw.toDouble()).let {
        Vector3f(-cos(it).toFloat(), 0f, -sin(it).toFloat())
      }

  /** 低い星は地平線に隠れないよう上へ、ほかは下へ出す。途中では変えない。 */
  private val above = at.y < .42f * at.length()
  private var age = 0
  private var placed: Vector3f? = null

  init {
    fade(0.0)
    aim(at, 0)
    player.showEntity(plugin, halo)
    player.showEntity(plugin, card)
  }

  private fun spawn(text: Component) =
      center.world.spawn(center, TextDisplay::class.java) { e ->
        e.isPersistent = false
        e.isVisibleByDefault = false
        e.addScoreboardTag(Projector.TAG)
        e.brightness = Display.Brightness(15, 15)
        e.billboard = Display.Billboard.FIXED
        e.lineWidth = 1000
        e.text(text)
      }

  /**
   * 1 tick 進める。出し終わったら false。
   *
   * [scene] は今から何 tick か後の空。[rest] は星が次に送り直されるまでの tick 数で、[updated] なら今送り直した。
   */
  fun tick(rest: Int, updated: Boolean, scene: (Int) -> Show.Scene): Boolean {
    age++
    // 消える直前からフェード。星表の星は従来どおり投影機の更新に合わせる。
    if (target is Hotspot && age >= FADE && target.position(scene(FADE)) == null) release()
    val alpha = min(age, life - age) / FADE.toDouble()
    if (alpha <= 0 || !halo.isValid) return false
    if (alpha < 1) {
      // 文字の濃さはクライアントの補間に任せると途中で飛ぶことがあるので、1 tick ずつ送る
      val now =
          when (target) {
            is Star -> Projector.direction(scene(0), target.body).mul(Projector.STAR)
            is Hotspot -> target.position(scene(-Projector.LAG)) ?: return false
          }
      aim(now, 0)
      fade(alpha)
    } else {
      if (age == FADE) fade(1.0)
      when (target) {
        is Star ->
            if (age == FADE || updated)
                aim(Projector.direction(scene(rest), target.body).mul(Projector.STAR), rest + 2)
        is Hotspot ->
            if (age % Swarm.SWIFT == 0)
                aim(
                    target.position(scene(Swarm.SWIFT)) ?: return false,
                    Swarm.SWIFT + Projector.LAG,
                )
      }
    }
    return true
  }

  /** 残り時間を待たずに消し始める。 */
  fun release() {
    age = max(age, life - FADE)
  }

  private fun fade(alpha: Double) {
    // 0..3 は不透明扱いになるので、消えているときは 4 にする
    card.textOpacity = max(4, (255 * alpha).toInt()).toByte()
    card.backgroundColor = Color.fromARGB((255 * alpha).toInt() shl 24 or CARD_COLOR)
    halo.backgroundColor = Color.fromARGB((HALO_ALPHA * alpha).toInt() shl 24 or HALO_COLOR)
  }

  /** 天体の位置 [position] に合わせた位置へ、[ticks] かけて動かす。 */
  private fun aim(position: Vector3f, ticks: Int) {
    // 同じ位置を送り直すと、クライアントは直前の動きを最初から再生してしまう
    if (placed?.equals(position, 1e-6f) == true) return
    placed = position
    // 奥行きの異なる板でも、押した席から見た方向を保ってカードだけを手前に置く。
    val at =
        if (target is Hotspot) Vector3f(eye).lerp(position, RADIUS / position.length())
        else Vector3f(position).mul(RADIUS / Projector.STAR)
    val to = Vector3f(at).sub(eye)
    // どの席からでも同じ大きさに見せ、見ている人のほうへまっすぐ向ける
    val size = to.length() / RADIUS
    val facing = Sky.facing(to, right)
    val back = Vector3f(position).mul((Projector.STAR + .05f) / Projector.STAR)
    halo.interpolationDelay = 0
    halo.interpolationDuration = ticks
    halo.setTransformation(
        Projector.plateAt(back, Quaternionf(facing).rotateZ(PI.toFloat() / 4), HALO, HALO)
    )
    val height = .25f * CARD * size * lines
    val gap = 1.1f * size
    val up = if (above) gap else -gap - height
    card.interpolationDelay = 0
    card.interpolationDuration = ticks
    card.setTransformation(
        Transformation(
            at.add(facing.transform(Vector3f(0f, up, 0f))),
            facing,
            Vector3f(CARD * size, CARD * size, 1f),
            Quaternionf(),
        )
    )
  }

  fun remove() {
    halo.remove()
    card.remove()
  }

  companion object {
    /** 星や文字より手前。カードは平らなので、端が奥の文字に届かないよう余裕を取る。 */
    private const val RADIUS = 18.5f
    private const val CARD = 2.3f
    private const val CARD_COLOR = 0x0A0E1C
    private const val HALO = .75f
    private const val HALO_COLOR = 0xFFC850
    private const val HALO_ALPHA = 0x90

    /** 出してから消えるまでと、浮かぶ・消えるのにかける tick 数。 */
    private const val LIFE = 170
    private const val FADE = 10
  }
}
