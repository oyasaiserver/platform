package icu.oyasai.games.bar.listener

import icu.oyasai.games.bar.config.BarSettings
import icu.oyasai.games.bar.service.DrunkManager
import icu.oyasai.games.bar.util.mini
import org.bukkit.entity.Player
import org.bukkit.event.Cancellable
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerBedLeaveEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.event.player.PlayerToggleFlightEvent
import org.bukkit.event.player.PlayerToggleSneakEvent
import org.bukkit.event.vehicle.VehicleEnterEvent

/** 昏倒・就寝中の行動制限と、死亡・リスポーン・ログアウト時の後始末 */
class DrunkMovementListener(
    private val drunkManager: DrunkManager,
    private val settings: BarSettings,
) : Listener {

  private fun blockIfIncapacitated(player: Player, event: Cancellable) {
    if (drunkManager.isIncapacitated(player)) event.isCancelled = true
  }

  // 空中クリックは最初から「キャンセル扱い」になるため、ignoreCancelled は使わない
  @EventHandler(priority = EventPriority.HIGHEST)
  fun onInteract(event: PlayerInteractEvent) {
    blockIfIncapacitated(event.player, event)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onVehicleEnter(event: VehicleEnterEvent) {
    val player = event.entered as? Player ?: return
    blockIfIncapacitated(player, event)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onBlockBreak(event: BlockBreakEvent) = blockIfIncapacitated(event.player, event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onBlockPlace(event: BlockPlaceEvent) = blockIfIncapacitated(event.player, event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onDropItem(event: PlayerDropItemEvent) = blockIfIncapacitated(event.player, event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onSwapHand(event: PlayerSwapHandItemsEvent) = blockIfIncapacitated(event.player, event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onSneak(event: PlayerToggleSneakEvent) = blockIfIncapacitated(event.player, event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onFlight(event: PlayerToggleFlightEvent) = blockIfIncapacitated(event.player, event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onBedLeave(event: PlayerBedLeaveEvent) = blockIfIncapacitated(event.player, event)

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onMove(event: PlayerMoveEvent) {
    if (!drunkManager.isIncapacitated(event.player)) return
    val from = event.from
    val to = event.to

    // 視線（Yaw / Pitch）の変更のみ許可し、X / Y / Z の位置移動を防止
    if (from.x != to.x || from.y != to.y || from.z != to.z) {
      val newLoc = from.clone()
      newLoc.yaw = to.yaw
      newLoc.pitch = to.pitch
      event.to = newLoc
    }
  }

  // 昏倒・就寝中の落下ダメージは無効化（保護）
  @EventHandler(priority = EventPriority.LOW)
  fun onDamage(event: EntityDamageEvent) {
    val player = event.entity as? Player ?: return
    if (event.cause == EntityDamageEvent.DamageCause.FALL) {
      blockIfIncapacitated(player, event)
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  fun onDeath(event: PlayerDeathEvent) {
    val player = event.player
    val drunk = drunkManager.getDrunkPlayer(player.uniqueId)

    // お酒で死ぬ・倒れている間に死ぬ場合は、どのワールドでも持ち物と経験値を失わせない
    if (drunk.isDoomed || drunk.isIncapacitated) keepBelongings(event)
    if (drunk.isDoomed) {
      event.deathMessage(mini(settings.deathMessage.replace("<player>", player.name)))
    }
    drunkManager.reset(player)
  }

  private fun keepBelongings(event: PlayerDeathEvent) {
    if (!event.keepInventory) {
      // 持ち物は手元に残すので、落ちる側からは取り除く（二重に増えないように）。ほかが足した落とし物は残す
      event.player.inventory.contents.filterNotNull().forEach { event.drops.remove(it) }
      event.keepInventory = true
    }
    event.keepLevel = true
    event.droppedExp = 0
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  fun onRespawn(event: PlayerRespawnEvent) {
    drunkManager.reset(event.player)
  }

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    drunkManager.forget(event.player)
  }
}
