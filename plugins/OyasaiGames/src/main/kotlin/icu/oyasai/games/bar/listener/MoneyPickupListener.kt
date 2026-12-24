package icu.oyasai.games.bar.listener

import icu.oyasai.games.bar.service.BarEconomy
import icu.oyasai.games.bar.service.DrunkManager
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.entity.EntityRemoveEvent
import org.bukkit.event.inventory.InventoryPickupItemEvent
import org.bukkit.event.player.PlayerAttemptPickupItemEvent

class MoneyPickupListener(
    private val economy: BarEconomy,
    private val drunkManager: DrunkManager,
) : Listener {

  companion object {
    private val LOST_CAUSES =
        setOf(
            EntityRemoveEvent.Cause.DESPAWN,
            EntityRemoveEvent.Cause.OUT_OF_WORLD,
            EntityRemoveEvent.Cause.DEATH,
        )
  }

  // 持ち物がいっぱいでも拾えるように、拾おうとした時点で処理する
  @EventHandler(ignoreCancelled = true)
  fun onAttemptPickup(event: PlayerAttemptPickupItemEvent) {
    if (!economy.isMoney(event.item)) return
    event.isCancelled = true

    // 倒れている本人がその場で拾い直さないようにする
    val drunk = drunkManager.getDrunkPlayer(event.player.uniqueId)
    if (drunk.isIncapacitated || event.item.pickupDelay > 0) return
    economy.pickUp(event.player, event.item)
  }

  @EventHandler(ignoreCancelled = true)
  fun onEntityPickup(event: EntityPickupItemEvent) {
    if (event.entity !is Player && economy.isMoney(event.item)) event.isCancelled = true
  }

  // 時間切れ・奈落・破壊で消えた落とし物は、落とした本人に払い戻す（拾われた場合は対象外）
  @EventHandler
  fun onRemove(event: EntityRemoveEvent) {
    val item = event.entity as? Item ?: return
    if (event.cause in LOST_CAUSES && economy.isMoney(item)) economy.refund(item)
  }

  @EventHandler(ignoreCancelled = true)
  fun onHopperPickup(event: InventoryPickupItemEvent) {
    if (economy.isMoney(event.item)) event.isCancelled = true
  }
}
