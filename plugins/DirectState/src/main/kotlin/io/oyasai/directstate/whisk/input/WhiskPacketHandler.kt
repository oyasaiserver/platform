package io.oyasai.directstate.whisk.input

import io.oyasai.directstate.Permissions
import io.oyasai.directstate.edit.ToolItems
import io.oyasai.directstate.whisk.WhiskManager
import java.util.ArrayDeque
import java.util.Deque
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import net.minecraft.core.BlockPos
import net.minecraft.network.protocol.common.ClientboundPingPacket
import net.minecraft.network.protocol.common.ServerboundPongPacket
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket
import net.minecraft.network.protocol.game.ServerboundPickItemFromBlockPacket
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.BlockVector

// ホイールでプレビュー移動、中クリックでスナップ・回転・Magic Select するパケット処理
// ラグでスクロールが逆に飛ばないように Ping/Pong でスロット戻しを待つ
internal class WhiskPacketHandler(
    private val plugin: JavaPlugin,
    private val tools: ToolItems,
    private val manager: WhiskManager,
) {
  private data class PendingSnap(val pingId: Int, val targetSlot: Int)

  private class ScrollState {
    var virtualSlot = -1
    var lockedToolSlot = -1
    var isSnappedBack = true
    val pendingSnaps: Deque<PendingSnap> = ArrayDeque()
    var snapTask: BukkitTask? = null
  }

  private val scrollStates = ConcurrentHashMap<UUID, ScrollState>()

  fun handleInboundPacket(player: Player, msg: Any): Boolean =
      when (msg) {
        is ServerboundPongPacket -> handlePong(player, msg.id)
        is ServerboundSetCarriedItemPacket -> handleScroll(player, msg.slot)
        is ServerboundPickItemFromBlockPacket -> handlePickBlock(player, msg.pos, msg.includeData)
        else -> false
      }

  fun removePlayer(playerId: UUID) {
    val scrollState = scrollStates.remove(playerId) ?: return
    synchronized(scrollState) {
      cancelSnapTask(scrollState)
    }
  }

  fun clearAll() {
    for (playerId in scrollStates.keys.toList()) {
      removePlayer(playerId)
    }
  }

  fun flushSnapBack(player: Player) {
    val scrollState = scrollStates[player.uniqueId] ?: return
    synchronized(scrollState) {
      cancelSnapTask(scrollState)
      if (!scrollState.isSnappedBack && scrollState.lockedToolSlot >= 0 && player.isOnline) {
        sendSnapBackLocked(player, scrollState, player.inventory.heldItemSlot)
      }
    }
  }

  private fun handlePong(player: Player, pingId: Int): Boolean {
    val scrollState = scrollStates[player.uniqueId] ?: return false
    synchronized(scrollState) {
      if (scrollState.pendingSnaps.none { it.pingId == pingId }) return false
      // 返ってきた Ping までの待ちを消化してスロットを確定
      while (scrollState.pendingSnaps.isNotEmpty()) {
        val head = scrollState.pendingSnaps.pollFirst()
        scrollState.virtualSlot = head.targetSlot
        if (head.pingId == pingId) break
      }
      if (scrollState.pendingSnaps.isEmpty()) {
        scrollState.isSnappedBack = true
      }
      return true
    }
  }

  private fun handleScroll(player: Player, newSlot: Int): Boolean {
    if (!canIntercept(player)) {
      resetState(player)
      return false
    }
    val session = manager.session(player)
    if (!session.isScrollLocked(player)) {
      resetState(player)
      return false
    }

    val serverSlot = player.inventory.heldItemSlot
    val scrollState = scrollStates.computeIfAbsent(player.uniqueId) { ScrollState() }

    val delta: Int
    synchronized(scrollState) {
      if (
          scrollState.pendingSnaps.isEmpty() &&
              (scrollState.isSnappedBack ||
                  scrollState.lockedToolSlot != serverSlot ||
                  scrollState.virtualSlot < 0)
      ) {
        scrollState.virtualSlot = serverSlot
        scrollState.lockedToolSlot = serverSlot
      }
      if (newSlot == scrollState.virtualSlot) return true

      delta = calculateScrollDelta(scrollState.virtualSlot, newSlot)
      scrollState.virtualSlot = newSlot
      scrollState.isSnappedBack = false

      // 連続スクロール中は待って、止まったら 1 回だけ戻す
      cancelSnapTask(scrollState)
      scrollState.snapTask =
          Bukkit.getScheduler()
              .runTaskLater(
                  plugin,
                  Runnable {
                    synchronized(scrollState) {
                      scrollState.snapTask = null
                      if (!scrollState.isSnappedBack && player.isOnline) {
                        sendSnapBackLocked(player, scrollState, player.inventory.heldItemSlot)
                      }
                    }
                  },
                  SNAPBACK_DELAY_TICKS,
              )
    }

    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              if (player.isOnline) session.scroll(player, delta)
            },
        )
    return true
  }

  private fun sendSnapBackLocked(player: Player, scrollState: ScrollState, targetSlot: Int) {
    val craftPlayer = player as? CraftPlayer ?: return
    val pingId = PING_ID_PREFIX or (nextPingSequence.getAndIncrement() and 0xFFFF)
    scrollState.pendingSnaps.addLast(PendingSnap(pingId, targetSlot))
    val connection = craftPlayer.handle.connection
    connection.send(ClientboundSetHeldSlotPacket(targetSlot))
    connection.send(ClientboundPingPacket(pingId))
  }

  private fun resetState(player: Player) {
    val scrollState = scrollStates[player.uniqueId] ?: return
    synchronized(scrollState) {
      cancelSnapTask(scrollState)
      if (scrollState.pendingSnaps.isEmpty()) {
        scrollState.virtualSlot = -1
        scrollState.lockedToolSlot = -1
        scrollState.isSnappedBack = true
      }
    }
  }

  private fun cancelSnapTask(scrollState: ScrollState) {
    scrollState.snapTask?.cancel()
    scrollState.snapTask = null
  }

  private fun handlePickBlock(player: Player, pos: BlockPos, includeData: Boolean): Boolean {
    if (!canIntercept(player)) return false
    val target = BlockVector(pos.x, pos.y, pos.z)
    val sneaking = player.isSneaking
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              if (player.isOnline) {
                flushSnapBack(player)
                manager.session(player).middleClick(player, target, includeData, sneaking)
              }
            },
        )
    return true
  }

  private fun canIntercept(player: Player): Boolean =
      player.gameMode == GameMode.CREATIVE &&
          Permissions.has(player, Permissions.WHISK) &&
          tools.isWhiskTool(player.inventory.itemInMainHand)

  companion object {
    private const val SNAPBACK_DELAY_TICKS = 6L
    private const val PING_ID_PREFIX = 0x5A10_0000
    private val nextPingSequence = AtomicInteger(1)

    // ホットバー 9 枠の最短距離（-4..+4）。上がプラス、下がマイナス
    internal fun calculateScrollDelta(previousSlot: Int, newSlot: Int): Int {
      val clockwiseSteps = (newSlot - previousSlot + 9) % 9 // 0..8
      return if (clockwiseSteps <= 4) -clockwiseSteps else 9 - clockwiseSteps
    }
  }
}
