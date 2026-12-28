package io.oyasai.anybuilder.network

import io.netty.channel.ChannelDuplexHandler
import io.netty.channel.ChannelHandlerContext
import io.netty.channel.ChannelPromise
import io.oyasai.VehicleMenuCommand
import io.oyasai.anybuilder.runtime.EntityRuntime
import io.oyasai.toolbox.NetworkModeSetting
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import net.minecraft.network.VarInt
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundBundlePacket
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import org.bukkit.Bukkit
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin
import org.joml.Quaternionfc
import org.joml.Vector3fc

object NmsMetadataFilterService : Listener {
  private const val HANDLER_PREFIX = "oyasaivehicles_metadata_filter_"
  private val injectedPlayers: MutableSet<UUID> = ConcurrentHashMap.newKeySet()
  private val moveEntityIdField by lazy {
    runCatching {
          ClientboundMoveEntityPacket::class.java.getDeclaredField("entityId").apply {
            isAccessible = true
          }
        }
        .getOrNull()
  }

  fun enable(plugin: Plugin) {
    plugin.server.pluginManager.registerEvents(this, plugin)
    Bukkit.getOnlinePlayers().forEach { inject(it) }
  }

  fun disable() {
    Bukkit.getOnlinePlayers().forEach { uninject(it) }
    injectedPlayers.clear()
  }

  @EventHandler
  fun onPlayerJoin(event: PlayerJoinEvent) {
    inject(event.player)
  }

  @EventHandler
  fun onPlayerQuit(event: PlayerQuitEvent) {
    uninject(event.player)
  }

  private fun inject(player: Player) {
    val uuid = player.uniqueId
    val channel = (player as CraftPlayer).handle.connection.connection.channel
    val handlerName = HANDLER_PREFIX + uuid

    val setting = VehicleMenuCommand.net(uuid)
    channel.eventLoop().execute {
      if (channel.pipeline().get(handlerName) == null) {
        channel.pipeline().addBefore("packet_handler", handlerName, MetadataFilterHandler(setting))
      }
      injectedPlayers.add(uuid)
    }
  }

  private fun uninject(player: Player) {
    val uuid = player.uniqueId
    val channel = (player as CraftPlayer).handle.connection.connection.channel
    val handlerName = HANDLER_PREFIX + uuid

    channel.eventLoop().execute {
      if (channel.pipeline().get(handlerName) != null) {
        channel.pipeline().remove(handlerName)
      }
      injectedPlayers.remove(uuid)
    }
  }

  private class MetadataFilterHandler(private val setting: NetworkModeSetting) :
      ChannelDuplexHandler() {
    override fun write(ctx: ChannelHandlerContext, msg: Any, promise: ChannelPromise) {
      if (msg is Packet<*>) {
        when (msg) {
          is ClientboundSetEntityDataPacket -> {
            if (shouldCancelMetadataPacket(setting, msg)) {
              promise.setSuccess()
              return
            }
          }
          is ClientboundMoveEntityPacket.Rot -> {
            countRotation(msg)
          }
          is ClientboundBundlePacket -> {
            // 表示切替で新たに追跡する部品は、初期姿勢・ブロック情報を必ず送る。
            if (msg.subPackets().firstOrNull() is ClientboundAddEntityPacket) {
              super.write(ctx, msg, promise)
              return
            }
            val kept = filterBundle(msg.subPackets()) { shouldCancelPacket(setting, it) }
            if (kept != null) {
              when (kept.size) {
                0 -> promise.setSuccess()
                1 -> ctx.write(kept.single(), promise)
                else -> ctx.write(ClientboundBundlePacket(kept), promise)
              }
              return
            }
          }
        }
      }

      super.write(ctx, msg, promise)
    }
  }

  private fun shouldCancelPacket(setting: NetworkModeSetting, packet: Packet<*>): Boolean {
    return when (packet) {
      is ClientboundSetEntityDataPacket -> shouldCancelMetadataPacket(setting, packet)
      is ClientboundMoveEntityPacket.Rot -> {
        countRotation(packet)
        false
      }
      else -> false
    }
  }

  // 車体側の送信周期と packetTick はともに4。再度間引くと同じ位相の旋回を全て失う。
  private fun countRotation(packet: ClientboundMoveEntityPacket.Rot) {
    val entityId =
        moveEntityIdField?.let { runCatching { it.getInt(packet) }.getOrNull() } ?: return
    if (!EntityRuntime.displayEntityIds.contains(entityId)) return
    EntityRuntime.Stats.sentPackets.increment()
    EntityRuntime.Stats.sentBytes.add((5 + VarInt.getByteSize(entityId)).toLong())
  }

  private fun shouldCancelMetadataPacket(
      setting: NetworkModeSetting,
      packet: ClientboundSetEntityDataPacket,
  ): Boolean {
    if (!EntityRuntime.displayEntityIds.contains(packet.id())) return false
    val cancel = shouldThinOut(setting, packet)
    if (cancel) EntityRuntime.Stats.droppedPackets.increment()
    else {
      EntityRuntime.Stats.sentPackets.increment()
      // 圧縮前の長さ・パケットID・終端を各1バイト、項目のIDと型を各1バイトとする。
      var bytes = 3 + VarInt.getByteSize(packet.id())
      for (item in packet.packedItems()) {
        bytes +=
            2 +
                when (val value = item.value()) {
                  is Vector3fc -> 12
                  is Quaternionfc -> 16
                  is Int -> VarInt.getByteSize(value)
                  is Float -> 4
                  else -> 1
                }
      }
      EntityRuntime.Stats.sentBytes.add(bytes.toLong())
    }
    return cancel
  }

  private fun shouldThinOut(
      setting: NetworkModeSetting,
      packet: ClientboundSetEntityDataPacket,
  ): Boolean {
    return shouldDropMetadata(setting.currentModeIndex(), EntityRuntime.packetTick) {
      packet.packedItems().firstOrNull()?.id()
    }
  }
}

internal inline fun shouldDropMetadata(mode: Int, tick: Int, firstId: () -> Int?): Boolean {
  when (mode) {
    0 -> return false
    1 -> if (tick != 3) return false
    2 -> if (tick % 2 != 0) return false
    3 -> if (tick == 0) return false
  }
  // 先頭がカスタム名 (id 2) の初期化パケットと空のリストは従来通り通す。
  return (firstId() ?: return false) != 2
}

// 除外がなければ元の bundle をそのまま通す。先頭からの再走査は初回除外時だけ。
internal inline fun <T> filterBundle(packets: Iterable<T>, drop: (T) -> Boolean): List<T>? {
  var kept: MutableList<T>? = null
  var count = 0
  for (packet in packets) {
    if (drop(packet)) {
      if (kept == null) {
        kept = ArrayList(count)
        val prefix = packets.iterator()
        repeat(count) { kept.add(prefix.next()) }
      }
    } else kept?.add(packet)
    count++
  }
  return if (count == 0) emptyList() else kept
}
