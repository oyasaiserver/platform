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

  operator fun set(id: UUID, setting: CarDisplaySetting) {
    cache[id] = setting
    yaml.set(id.toString(), setting.name.lowercase())
  }
}

internal enum class CarView {
  FULL,
  COMPACT,
  LITE,
  PACK,
}

internal class CarViewPolicy(val near: Double = 32.0, val far: Double = 40.0) {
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
    val wasDistant = previous == CarView.COMPACT || previous == CarView.LITE
    val farAway = if (wasDistant) distanceSquared > near * near else distanceSquared >= far * far
    return if (farAway) distant else CarView.FULL
  }
}

internal class CarViewers {
  private val views = mutableMapOf<UUID, CarView>()

  operator fun get(id: UUID) = views[id]

  fun change(id: UUID, next: CarView?) = if (next == null) views.remove(id) else views.put(id, next)

  fun obsolete(active: Set<CarView>) = active - views.values.toSet()

  fun departed(nearby: Set<UUID>) = views.keys - nearby
}
