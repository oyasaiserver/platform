package icu.oyasai.games.timer.display

import java.util.UUID
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.entity.Display
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Transformation
import org.joml.AxisAngle4f
import org.joml.Vector3f

/**
 * ワールドの中に浮かせて表示するタイマー（TextDisplay）。1つのグループにつき最大1つ。
 *
 * @param defaultScale 文字の大きさの初期値を返す関数
 * @param audience 見せる相手を返す関数。それ以外のプレイヤーには見えないようにする
 */
class WorldTimerDisplay(
    private val plugin: JavaPlugin,
    private val defaultScale: () -> Float,
    private val audience: () -> List<Player>,
) {
  private var entityId: UUID? = null
  private var fadeTask: BukkitTask? = null

  /** ワールドに設置されているか。 */
  fun isActive(): Boolean = entity() != null

  /**
   * 設置/撤去を切り替える。
   *
   * @return 設置したら true、撤去したら false
   */
  fun toggle(location: Location, scale: Float = defaultScale()): Boolean {
    if (isActive()) {
      remove()
      return false
    }
    spawn(location, scale)
    return true
  }

  /** 指定の場所に設置する。すでにあれば、撤去してから設置し直す（常に1つだけ）。 */
  fun spawn(location: Location, scale: Float = defaultScale()): TextDisplay {
    remove()

    val world = location.world ?: error("World cannot be null")
    val display = world.spawnEntity(location, EntityType.TEXT_DISPLAY) as TextDisplay
    display.isPersistent = false // ワールドに保存させず、置き去りになるのを防ぐ
    display.billboard = Display.Billboard.CENTER
    display.isSeeThrough = false // 壁越しではなく実体として見やすく
    display.isShadowed = true
    display.lineWidth = LINE_WIDTH
    showFully(display)
    display.text(Component.text("タイマー待機中"))
    display.transformation =
        Transformation(
            Vector3f(0f, 0f, 0f),
            AxisAngle4f(0f, 0f, 0f, 1f),
            Vector3f(scale, scale, scale),
            AxisAngle4f(0f, 0f, 0f, 1f),
        )
    display.persistentDataContainer.set(tagKey(plugin), PersistentDataType.BYTE, 1.toByte())

    world.spawnParticle(Particle.HAPPY_VILLAGER, location, 15, 0.4, 0.4, 0.4, 0.05)

    entityId = display.uniqueId
    updateVisibility()
    return display
  }

  /** 表示する文章を更新する。 */
  fun updateText(component: Component) {
    val display = entity() as? TextDisplay ?: return
    showFully(display)
    display.text(component)
  }

  /** 見せる相手にだけ見せて、それ以外のプレイヤーには隠す。 */
  fun updateVisibility() {
    val entity = entity() ?: return
    val viewers = audience()
    for (player in Bukkit.getOnlinePlayers()) {
      if (player in viewers) player.showEntity(plugin, entity)
      else player.hideEntity(plugin, entity)
    }
  }

  fun showTo(player: Player) {
    entity()?.let { player.showEntity(plugin, it) }
  }

  fun hideFrom(player: Player) {
    entity()?.let { player.hideEntity(plugin, it) }
  }

  /** すぐに撤去する。 */
  fun remove() {
    cancelFade()
    entity()?.remove()
    entityId = null
  }

  /** 文字と背景をだんだん透明にして、フェードアウトしながら撤去する。 */
  fun fadeOutAndRemove(durationTicks: Long) {
    cancelFade()
    val display = entity() as? TextDisplay
    if (display == null) {
      remove()
      return
    }

    val interval = (durationTicks / FADE_STEPS).coerceAtLeast(1L)
    var step = 0
    fadeTask =
        Bukkit.getScheduler()
            .runTaskTimer(
                plugin,
                Runnable {
                  step++
                  if (step >= FADE_STEPS || !display.isValid) {
                    remove()
                    return@Runnable
                  }
                  val progress = 1.0f - step.toFloat() / FADE_STEPS
                  display.textOpacity = (255 * progress).toInt().coerceIn(0, 255).toByte()
                  display.backgroundColor = background((BACKGROUND_ALPHA * progress).toInt())
                },
                interval,
                interval,
            )
  }

  fun cancelFade() {
    fadeTask?.cancel()
    fadeTask = null
  }

  /** 設置済みで、まだワールドに存在するエンティティ。なくなっていれば覚えている ID も忘れる。 */
  private fun entity(): Entity? {
    val id = entityId ?: return null
    val entity = Bukkit.getEntity(id)
    if (entity == null || !entity.isValid) {
      entityId = null
      return null
    }
    return entity
  }

  private fun showFully(display: TextDisplay) {
    display.textOpacity = OPAQUE
    display.backgroundColor = background(BACKGROUND_ALPHA)
  }

  private fun background(alpha: Int) = Color.fromARGB(alpha.coerceIn(0, 255), 20, 20, 20)

  companion object {
    private const val LINE_WIDTH = 500
    private const val BACKGROUND_ALPHA = 190 // 半透明の黒背景で見やすく
    private const val FADE_STEPS = 8
    private const val OPAQUE: Byte = -1 // textOpacity は -1 で不透明

    private fun tagKey(plugin: JavaPlugin) = NamespacedKey(plugin, "timer_world_display")

    /** サーバー強制終了などで残った、タグ付きの孤立 TextDisplay をすべて撤去する（起動時に1回呼ぶ）。 */
    fun removeOrphans(plugin: JavaPlugin): Int {
      val key = tagKey(plugin)
      var count = 0
      for (world in Bukkit.getWorlds()) {
        for (entity in world.getEntitiesByClass(TextDisplay::class.java)) {
          if (entity.persistentDataContainer.has(key, PersistentDataType.BYTE)) {
            entity.remove()
            count++
          }
        }
      }
      return count
    }
  }
}
