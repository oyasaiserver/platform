package icu.oyasai.games.planetarium

import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.function.Consumer
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.plugin.Plugin
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f

/** [T] の呼び出しに [answer] で答える代役。 */
inline fun <reified T> proxy(crossinline answer: (Method, Array<out Any?>) -> Any?): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { self, m, args ->
      when (m.name) {
        "hashCode" -> System.identityHashCode(self)
        "equals" -> self === args[0]
        "toString" -> T::class.java.simpleName
        else ->
            answer(m, args ?: emptyArray())
                ?: when (m.returnType) {
                  Boolean::class.java -> false
                  else -> null
                }
      }
    } as T

/** 表示エンティティを受け取り、クライアントに見える姿を1 tick ずつ再現する。 */
class FakeClient {
  /** 表示エンティティ1体。補間の指示が届くと、そのとき見えている姿から次の姿へ動く。 */
  class Shown {
    var viewRange = 1f
    var text = ""
    var color: Color? = null
    var opacity: Byte = -1
    var duration = 0
    var target = Transformation(Vector3f(), Quaternionf(), Vector3f(), Quaternionf())
    var restart = false
    var removed = false
    var sends = 0
    private var from = target
    private var to = target
    private var fromColor = CLEAR
    private var toColor = CLEAR
    private var since = 0
    private var length = 0

    /** 出てきたときの姿。 */
    fun appear() {
      from = target
      to = target
      fromColor = channels()
      toColor = fromColor
      restart = false
    }

    fun receive(now: Int) {
      if (!restart) return
      restart = false
      sends++
      val at = progress(now)
      from = at(at)
      fromColor = color(now)
      to = target
      toColor = channels()
      since = now
      length = duration
    }

    private fun progress(now: Int) =
        if (length == 0) 1f else minOf(1f, (now - since) / length.toFloat())

    private fun at(u: Float) =
        Transformation(
            Vector3f(from.translation).lerp(to.translation, u),
            Quaternionf(from.leftRotation).slerp(to.leftRotation, u),
            Vector3f(from.scale).lerp(to.scale, u),
            Quaternionf(from.rightRotation).slerp(to.rightRotation, u),
        )

    /** 送られた色の、濃さと赤・緑・青。 */
    private fun channels() =
        color?.let { c -> floatArrayOf(c.alpha.f, c.red.f, c.green.f, c.blue.f) } ?: CLEAR

    private val Int.f
      get() = toFloat()

    private fun color(now: Int): FloatArray {
      val u = progress(now)
      return FloatArray(4) { fromColor[it] + (toColor[it] - fromColor[it]) * u }
    }

    fun alpha(now: Int) = color(now)[0]

    /** 黒い天井に対する明るさ（0〜1）。描かれないほど薄いものは0。 */
    fun light(now: Int): Float {
      if (removed || viewRange == 0f) return 0f
      if (text.isNotBlank()) return (opacity.toInt() and 255).let { if (it < 26) 0f else it / 255f }
      val (a, r, g, b) = color(now)
      return if (a < 26) 0f else a * maxOf(r, g, b) / 255 / 255
    }

    fun visible(now: Int) = !removed && viewRange > 0 && alpha(now) >= 26

    /** 板の、左右 [side]・上下 [height]（-1..1）の位置。 */
    fun edge(now: Int, side: Float, height: Float = 0f): Vector3f {
      val t = at(progress(now))
      val local = Vector3f(.0125f + side / 16, .125f + height / 8, 0f)
      t.rightRotation.transform(local).mul(t.scale)
      return t.leftRotation.transform(local).add(t.translation)
    }

    fun position(now: Int): Vector3f = at(progress(now)).translation

    private companion object {
      val CLEAR = FloatArray(4)
    }
  }

  val shown = ArrayList<Shown>()

  private fun display(): TextDisplay {
    val s = Shown().also { shown += it }
    return proxy { method, args ->
      when (method.name) {
        "text" ->
            (args.singleOrNull() as? Component)?.let {
              s.text = PlainTextComponentSerializer.plainText().serialize(it)
            }
        "setViewRange" -> s.viewRange = args[0] as Float
        "setBackgroundColor" -> s.color = args[0] as Color
        "getBackgroundColor" -> return@proxy s.color
        "setTextOpacity" -> s.opacity = args[0] as Byte
        "setInterpolationDuration" -> s.duration = args[0] as Int
        "setInterpolationDelay" -> s.restart = true
        "setTransformation" -> s.target = args[0] as Transformation
        "remove" -> s.removed = true
        "isValid" -> return@proxy !s.removed
      }
      null
    }
  }

  val players = mutableListOf<Player>()
  val world: World = proxy { method, args ->
    if (method.name == "getPlayers") players
    else if (method.name != "spawn") null
    else {
      val entity = display()
      @Suppress("UNCHECKED_CAST") (args.last() as Consumer<TextDisplay>).accept(entity)
      shown.last().appear()
      entity
    }
  }

  /** まだ消していないものの数。 */
  val alive
    get() = shown.count { !it.removed }

  val plugin: Plugin = proxy { _, _ -> null }

  /** 見えているものと、聞こえた音を覚える観客。 */
  inner class Viewer(val name: String) {
    val id: UUID = UUID.randomUUID()
    val visible = HashSet<Entity>()
    val pitches = ArrayList<Float>()
    val messages = ArrayList<String>()
    val location = Location(world, .0, .0, .0)
    var eye = Location(world, .0, .0, .0)
    var admin = false
    val player: Player = proxy { method, args ->
      when (method.name) {
        "getUniqueId" -> return@proxy id
        "getName" -> return@proxy name
        "isConnected" -> return@proxy true
        "getWorld" -> return@proxy world
        "getLocation" -> return@proxy location
        "hasPermission" -> return@proxy admin && args[0] == Screening.ADMIN
        "getEyeLocation" -> return@proxy eye.clone()
        "showEntity" -> visible += args[1] as Entity
        "hideEntity" -> visible -= args[1] as Entity
        "playSound" -> pitches += args.last() as Float
        "sendMessage" ->
            (args.singleOrNull() as? Component)?.let {
              messages += PlainTextComponentSerializer.plainText().serialize(it)
            }
      }
      null
    }
  }
}
