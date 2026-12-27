package io.oyasai.directstate.whisk.input

import io.oyasai.directstate.Permissions
import io.oyasai.directstate.edit.ToolItems
import io.oyasai.directstate.whisk.WhiskConfig
import io.oyasai.directstate.whisk.WhiskManager
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.FluidCollisionMode
import org.bukkit.GameMode
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.hanging.HangingBreakByEntityEvent
import org.bukkit.event.player.PlayerArmorStandManipulateEvent
import org.bukkit.event.player.PlayerBucketEmptyEvent
import org.bukkit.event.player.PlayerBucketFillEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.util.BlockVector

// ツール持ってるときのクリック・F/Q・バニラ操作キャンセル
internal class WhiskInteractListener(
    private val config: WhiskConfig,
    private val tools: ToolItems,
    private val packetHandler: WhiskPacketHandler,
    private val manager: WhiskManager,
) : Listener {
  private data class RayHit(val position: BlockVector?, val face: BlockFace?)

  // 1 tick に何回イベントが来ても 1 回だけ処理する
  private val lastHandledClickTick = ConcurrentHashMap<UUID, Int>()

  // --- 後片付け ---

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    val player = event.player
    lastHandledClickTick.remove(player.uniqueId)
    manager.removeSession(player)
  }

  @EventHandler
  fun onWorldChange(event: PlayerChangedWorldEvent) {
    manager.sessionIfPresent(event.player)?.clearAll(event.player, false)
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  fun onItemHeld(event: PlayerItemHeldEvent) {
    if (event.newSlot == event.previousSlot) return
    val player = event.player
    val canUseWand =
        player.gameMode == GameMode.CREATIVE && Permissions.has(player, Permissions.WHISK)
    val newItem = player.inventory.getItem(event.newSlot)
    val prevItem = player.inventory.getItem(event.previousSlot)
    if (canUseWand && tools.isWhiskTool(newItem)) {
      manager.session(player).onWandEquipped(player)
    } else if (tools.isWhiskTool(prevItem)) {
      WhiskFeedback.clearSubtitle(player)
    }
  }

  // --- バニラ操作キャンセル ---

  @EventHandler(priority = EventPriority.LOWEST)
  fun onBlockBreak(event: BlockBreakEvent) {
    if (isHoldingWand(event.player)) event.isCancelled = true
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun onBlockPlace(event: BlockPlaceEvent) {
    if (isHoldingWand(event.player)) event.isCancelled = true
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun onBucketEmpty(event: PlayerBucketEmptyEvent) {
    if (isHoldingWand(event.player)) event.isCancelled = true
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun onBucketFill(event: PlayerBucketFillEvent) {
    if (isHoldingWand(event.player)) event.isCancelled = true
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun onArmorStand(event: PlayerArmorStandManipulateEvent) {
    if (isHoldingWand(event.player)) event.isCancelled = true
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun onEntityDamage(event: EntityDamageByEntityEvent) {
    val player = event.damager as? Player ?: return
    if (!isHoldingWand(player)) return
    event.isCancelled = true
    handleClick(player, isLeftClick = true, hit = raycastBlock(player))
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun onHangingBreak(event: HangingBreakByEntityEvent) {
    val player = event.remover as? Player ?: return
    if (!isHoldingWand(player)) return
    event.isCancelled = true
    handleClick(player, isLeftClick = true, hit = raycastBlock(player))
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun onInteractEntity(event: PlayerInteractEntityEvent) {
    if (!isHoldingWand(event.player)) return
    event.isCancelled = true
    if (event.hand == EquipmentSlot.HAND) {
      handleClick(event.player, isLeftClick = false, hit = raycastBlock(event.player))
    }
  }

  @EventHandler(priority = EventPriority.LOWEST)
  fun onInteractAtEntity(event: PlayerInteractAtEntityEvent) {
    if (!isHoldingWand(event.player)) return
    event.isCancelled = true
    if (event.hand == EquipmentSlot.HAND) {
      handleClick(event.player, isLeftClick = false, hit = raycastBlock(event.player))
    }
  }

  // --- クリック・F・Q ---

  @EventHandler(priority = EventPriority.LOWEST)
  fun onInteract(event: PlayerInteractEvent) {
    val player = event.player
    if (!isHoldingWand(player) || event.action == Action.PHYSICAL) return

    // ドアとかチェストが開かないように両手ともキャンセル
    event.isCancelled = true
    event.setUseInteractedBlock(Event.Result.DENY)
    event.setUseItemInHand(Event.Result.DENY)
    if (event.hand != EquipmentSlot.HAND) return

    val clickedBlock = event.clickedBlock
    val hit =
        if (clickedBlock != null) {
          RayHit(BlockVector(clickedBlock.x, clickedBlock.y, clickedBlock.z), event.blockFace)
        } else {
          raycastBlock(player)
        }

    when (event.action) {
      Action.LEFT_CLICK_BLOCK,
      Action.LEFT_CLICK_AIR -> handleClick(player, isLeftClick = true, hit = hit)
      Action.RIGHT_CLICK_BLOCK,
      Action.RIGHT_CLICK_AIR -> handleClick(player, isLeftClick = false, hit = hit)
      else -> {}
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  fun onSwapHand(event: PlayerSwapHandItemsEvent) {
    val player = event.player
    if (!isHoldingWand(player)) return
    event.isCancelled = true
    packetHandler.flushSnapBack(player)

    if (player.isSneaking) {
      manager.openToolMenu(player)
      return
    }

    val session = manager.session(player)
    if (session.isPreviewing) {
      session.togglePreviewMode(player)
    } else {
      val nextMode = session.cycleTool(player)
      tools.updateWhiskWandName(player.inventory.itemInMainHand, nextMode)
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  fun onDrop(event: PlayerDropItemEvent) {
    val player = event.player
    if (
        player.gameMode != GameMode.CREATIVE ||
            !Permissions.has(player, Permissions.WHISK) ||
            !tools.isWhiskTool(event.itemDrop.itemStack)
    ) {
      return
    }
    event.isCancelled = true
    packetHandler.flushSnapBack(player)
    manager.session(player).cancel(player)
  }

  private fun handleClick(player: Player, isLeftClick: Boolean, hit: RayHit) {
    if (!claimTick(player)) return
    packetHandler.flushSnapBack(player)
    val session = manager.session(player)
    if (isLeftClick) {
      if (player.isSneaking) {
        session.shiftLeftClick(player, hit.position, hit.face)
      } else {
        session.leftClick(player, hit.position, hit.face)
      }
    } else {
      session.rightClick(player, hit.position, hit.face)
    }
  }

  private fun raycastBlock(player: Player): RayHit {
    val ray = player.rayTraceBlocks(config.maxRaycastRange, FluidCollisionMode.NEVER)
    val hitBlock = ray?.hitBlock ?: return RayHit(null, null)
    return RayHit(BlockVector(hitBlock.x, hitBlock.y, hitBlock.z), ray.hitBlockFace)
  }

  private fun claimTick(player: Player): Boolean {
    val currentTick = player.ticksLived
    val previousTick = lastHandledClickTick.put(player.uniqueId, currentTick)
    return previousTick == null || previousTick != currentTick
  }

  private fun isHoldingWand(player: Player): Boolean =
      player.gameMode == GameMode.CREATIVE &&
          Permissions.has(player, Permissions.WHISK) &&
          tools.isWhiskTool(player.inventory.itemInMainHand)
}
