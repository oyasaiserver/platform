package io.oyasai.anybuilder.carbuilder2

import java.util.UUID
import org.bukkit.configuration.file.YamlConfiguration

enum class CarDisplaySetting(val label: String) {
  STANDARD("標準"),
  FULL("くっきり"),
  PACK("リソースパック");

  fun maySend(enabled: Boolean, bedrock: Boolean) = this == PACK && enabled && !bedrock
}

internal class CarDisplayPreferences(private val yaml: YamlConfiguration) {
  private val cache = mutableMapOf<UUID, CarDisplaySetting>()

  operator fun get(id: UUID) =
      cache.getOrPut(id) {
        val name = yaml.getString(id.toString())
        CarDisplaySetting.entries.firstOrNull { it.name.equals(name, true) }
            ?: CarDisplaySetting.STANDARD
      }

  fun snapshot() = yaml.getValues(false)

  operator fun set(id: UUID, setting: CarDisplaySetting) {
    cache[id] = setting
    yaml.set(id.toString(), setting.name.lowercase())
  }
}

internal enum class CarView {
  FULL,
  MEDIUM,
  COMPACT,
  LITE,
  PACK,
}

internal class CarViewPolicy(
    val near: Double = 32.0,
    val far: Double = 40.0,
) {
  fun choose(
      setting: CarDisplaySetting,
      previous: CarView?,
      distanceSquared: Double,
      riding: Boolean,
      packLoaded: Boolean,
      distant: CarView = CarView.COMPACT,
  ): CarView {
    if (setting == CarDisplaySetting.PACK && packLoaded) return CarView.PACK
    if (setting == CarDisplaySetting.FULL || riding) return CarView.FULL
    if (distant == CarView.FULL || distant == CarView.MEDIUM) return distant
    val wasDistant = previous == CarView.COMPACT || previous == CarView.LITE
    val farAway = if (wasDistant) distanceSquared > near * near else distanceSquared >= far * far
    return if (farAway) distant else CarView.MEDIUM
  }
}

internal class CarViewers {
  private class State(val current: CarView, val visible: MutableSet<CarView>)

  private val views = mutableMapOf<UUID, State>()

  operator fun get(id: UUID) = views[id]?.current

  fun remove(id: UUID) = views.remove(id)?.visible.orEmpty()

  fun change(
      id: UUID,
      next: CarView,
      show: () -> Unit,
      mount: (Set<CarView>) -> Unit,
      later: (Long, () -> Unit) -> Unit,
      hide: (CarView) -> Unit,
      release: () -> Unit,
  ) {
    val visible = views[id]?.visible ?: mutableSetOf()
    val state = State(next, visible)
    views[id] = state
    if (visible.add(next)) show()
    mount(visible)
    later(1) { if (views[id] === state) mount(visible) }
    if (visible.size == 1) return
    later(3) {
      if (views[id] === state) {
        for (old in visible - next) hide(old)
        visible.retainAll(setOf(next))
        release()
      }
    }
  }

  fun obsolete(active: Set<CarView>) = active - views.values.flatMapTo(hashSetOf()) { it.visible }

  fun departed(nearby: Set<UUID>) = views.keys - nearby
}

internal class CarViewOrigins<T : Any>(val center: T, anchor: T?) {
  val mount = anchor ?: center

  // Mount packets use the raised anchor. Every distance check uses the moving body.
  inline fun nearbyDistanceSquared(distanceFrom: (T) -> Double): Double? =
      distanceFrom(center).takeIf { it <= RADIUS * RADIUS }

  companion object {
    const val RADIUS = 64.0
  }
}
