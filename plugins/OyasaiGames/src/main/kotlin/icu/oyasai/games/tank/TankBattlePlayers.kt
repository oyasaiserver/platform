package icu.oyasai.games.tank

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent
import icu.oyasai.games.pvp.PlayerStore
import java.util.UUID
import java.util.logging.Level
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.entity.FoodLevelChangeEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.PlayerCommandPreprocessEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerPickupArrowEvent
import org.bukkit.event.player.PlayerPortalEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.plugin.Plugin

/** 参加者の退避と保護。復元中や再接続時の退避ファイルは参加資格として扱わない。 */
internal class TankBattlePlayers(
    private val plugin: Plugin,
    private val isPlaying: (UUID) -> Boolean,
    private val leave: (Player) -> Unit,
) : Listener {
  companion object {
    private const val DIRECTORY = "tank/players"

    /** 前回の異常終了後に戦車を設定で無効にしても、ログイン時に元の持ち物に戻す。 */
    @JvmStatic
    fun enableRecoveryIfNeeded(plugin: Plugin) {
      if (plugin.dataFolder.resolve(DIRECTORY).listFiles()?.any { it.extension == "yml" } == true)
          TankBattlePlayers(plugin, { false }, {}).enableRecovery()
    }
  }

  var menu: (Player) -> Unit = {}
  private val store = PlayerStore(plugin.dataFolder.resolve(DIRECTORY))
  private val teleporting = mutableSetOf<UUID>()

  private val recoveryListener =
      object : Listener {
        @EventHandler fun join(event: PlayerJoinEvent) = restore(event.player)

        @EventHandler fun respawn(event: PlayerPostRespawnEvent) = restore(event.player)
      }

  private fun enableRecovery() {
    plugin.server.pluginManager.registerEvents(recoveryListener, plugin)
    plugin.server.onlinePlayers.forEach(::restore)
  }

  fun enable() {
    enableRecovery()
    plugin.server.pluginManager.registerEvents(this, plugin)
  }

  fun disable() {
    HandlerList.unregisterAll(this)
    plugin.server.onlinePlayers.forEach(::restore)
    // 復元待ちの人のため、プラグインが無効になるまでは recoveryListener を残す。
  }

  /** 参加登録前に呼ぶ。退避後に準備が失敗した場合も元に戻す。 */
  fun capture(player: Player) {
    check(!isPlaying(player.uniqueId) && !player.isDead && !player.isInsideVehicle) {
      "今は参加できません。"
    }
    check(!store.pending(player)) { "前回の戦車バトルの復元が未完了です。" }
    try {
      store.capture(player)
      player.inventory.clear()
      player.activePotionEffects.forEach { player.removePotionEffect(it.type) }
      player.gameMode = GameMode.ADVENTURE
      check(player.gameMode == GameMode.ADVENTURE) { "ゲームモードを変更できませんでした。" }
      player.isFlying = false
      player.allowFlight = false
      player.isCollidable = false
      player.fireTicks = 0
      player.fallDistance = 0f
      player.foodLevel = 20
    } catch (failure: Exception) {
      restore(player)
      throw failure
    }
  }

  /** 退出時は参加登録を解除し、戦車を片付けた後で呼ぶ。死亡中は復活後、切断済みなら再接続後に復元する。 */
  fun restore(player: Player) {
    if (isPlaying(player.uniqueId) || !player.isOnline || !store.pending(player)) return
    try {
      if (store.restore(player)) player.sendMessage("戦車バトルの参加前の持ち物と場所に戻しました。")
    } catch (failure: Exception) {
      // PlayerStore が退避ファイルを残し、不完全な状態でのプレイを防ぐ。
      plugin.logger.log(Level.SEVERE, "戦車バトルの持ち物の復元に失敗しました。", failure)
    }
  }

  fun teleport(player: Player, destination: Location) {
    val id = player.uniqueId
    check(teleporting.add(id))
    try {
      check(player.teleport(destination)) { "出撃地点に移動できませんでした。" }
    } finally {
      teleporting.remove(id)
    }
  }

  @EventHandler
  fun quit(event: PlayerQuitEvent) {
    if (isPlaying(event.player.uniqueId)) leave(event.player)
  }

  // 車両の撃破とは別に、外部要因でプレイヤー本人が死亡した場合は退出する。
  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun death(event: PlayerDeathEvent) {
    if (!isPlaying(event.entity.uniqueId)) return
    event.drops.clear()
    event.droppedExp = 0
    event.keepInventory = true
    event.keepLevel = true
    leave(event.entity)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun damage(event: EntityDamageEvent) {
    val source = (event as? EntityDamageByEntityEvent)?.damager
    val attacker = (if (source is Projectile) source.shooter else source) as? Player
    if (isPlaying(event.entity.uniqueId) || attacker != null && isPlaying(attacker.uniqueId))
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun move(event: PlayerMoveEvent) {
    if (
        isPlaying(event.player.uniqueId) &&
            !event.player.isInsideVehicle &&
            event.hasChangedPosition()
    )
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun teleport(event: PlayerTeleportEvent) {
    val id = event.player.uniqueId
    if (
        isPlaying(id) &&
            id !in teleporting &&
            event.cause != PlayerTeleportEvent.TeleportCause.DISMOUNT
    )
        event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun portal(event: PlayerPortalEvent) {
    if (isPlaying(event.player.uniqueId)) event.isCancelled = true
  }

  @EventHandler(ignoreCancelled = true)
  fun command(event: PlayerCommandPreprocessEvent) {
    if (!isPlaying(event.player.uniqueId)) return
    val command = event.message.lowercase().split(' ').filter { it.isNotEmpty() }
    if (
        command.firstOrNull() in setOf("/tank", "/oyasaigames:tank") &&
            command.getOrNull(1) == "spawn"
    ) {
      event.isCancelled = true
      event.player.sendMessage("試合中は待機中に右クリックの出撃メニューから車種を選んでください。")
      menu(event.player)
      return
    }
    if (
        command.firstOrNull() !in setOf("/tank", "/oyasaigames:tank") ||
            command.getOrNull(1) !in
                setOf("join", "select", "leave", "status", "start", "stop", "pack")
    ) {
      event.isCancelled = true
      event.player.sendMessage("戦車バトル中は /tank の試合用コマンドだけ使えます。退出は /tank leave です。")
    }
  }

  @EventHandler
  fun interact(event: PlayerInteractEvent) {
    if (!isPlaying(event.player.uniqueId)) return
    event.isCancelled = true
    if (
        event.hand == org.bukkit.inventory.EquipmentSlot.HAND &&
            event.action.isRightClick &&
            event.item?.type == org.bukkit.Material.COMPASS
    )
        menu(event.player)
  }

  @EventHandler
  fun interactEntity(event: PlayerInteractEntityEvent) {
    if (isPlaying(event.player.uniqueId)) event.isCancelled = true
  }

  @EventHandler
  fun click(event: InventoryClickEvent) {
    if (isPlaying(event.whoClicked.uniqueId)) event.isCancelled = true
  }

  @EventHandler
  fun drag(event: InventoryDragEvent) {
    if (isPlaying(event.whoClicked.uniqueId)) event.isCancelled = true
  }

  @EventHandler
  fun drop(event: PlayerDropItemEvent) {
    if (isPlaying(event.player.uniqueId)) event.isCancelled = true
  }

  @EventHandler
  fun swap(event: PlayerSwapHandItemsEvent) {
    if (isPlaying(event.player.uniqueId)) event.isCancelled = true
  }

  @EventHandler
  fun pickup(event: EntityPickupItemEvent) {
    if (isPlaying(event.entity.uniqueId)) event.isCancelled = true
  }

  @EventHandler
  fun arrow(event: PlayerPickupArrowEvent) {
    if (isPlaying(event.player.uniqueId)) event.isCancelled = true
  }

  @EventHandler
  fun hunger(event: FoodLevelChangeEvent) {
    if (isPlaying(event.entity.uniqueId)) event.isCancelled = true
  }
}
