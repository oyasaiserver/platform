package icu.oyasai.games.planetarium

import java.util.UUID
import kotlin.math.min
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

/** 上映の途中で増える表示を、そのとき中にいる人にだけ見せる。 */
class Crowd(private val plugin: Plugin) {
  /** [sent] は見せ終わった数。 */
  private class Watcher(val player: Player, var sent: Int = 0)

  private val watchers = HashMap<UUID, Watcher>()

  /** [entities]（消したものは null）を [audience] に見せ、いなくなった人からは隠す。 */
  fun sync(audience: Collection<Player>, entities: List<Entity?>) {
    val present = audience.associateBy(Player::getUniqueId)
    watchers.values.removeIf { w ->
      (present[w.player.uniqueId] !== w.player).also { gone ->
        if (gone && w.player.isConnected) {
          for (i in 0 until w.sent) entities[i]?.let { w.player.hideEntity(plugin, it) }
        }
      }
    }
    for ((id, player) in present) {
      val w = watchers.getOrPut(id) { Watcher(player) }
      val end = min(entities.size, w.sent + PER_TICK)
      for (i in w.sent until end) entities[i]?.let { player.showEntity(plugin, it) }
      w.sent = end
    }
  }

  fun clear() = watchers.clear()

  private companion object {
    /** 1 tick に1人へ送る数。 */
    const val PER_TICK = 250
  }
}
