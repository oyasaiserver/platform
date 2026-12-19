package io.oyasai.directstate.integration

import io.netty.channel.Channel
import io.netty.channel.ChannelDuplexHandler
import io.netty.channel.ChannelHandlerContext
import io.netty.channel.ChannelPromise
import io.oyasai.directstate.fastbuild.FastBuildManager
import io.oyasai.directstate.phase.PhaseManager
import net.minecraft.core.BlockPos
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.PacketType
import net.minecraft.network.protocol.game.ServerGamePacketListener
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket
import net.minecraft.network.protocol.game.ServerboundUseItemPacket
import org.bukkit.Bukkit
import org.bukkit.block.Block
import org.bukkit.craftbukkit.CraftServer
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.plugin.java.JavaPlugin

/**
 * PlayerInteractEvent / BlockBreakEvent のどのリスナー（他プラグインの LOWEST を含む）よりも先に、
 * メインスレッドの PacketProcessor キュー上で対象ブロックの状態を確保する。
 */
internal class PrePacketHook(
    private val plugin: JavaPlugin,
    private val onPreUseItem: (Player, Block) -> Unit,
    private val onPreAction: (Player, Block) -> Unit,
    private val phaseManager: PhaseManager? = null,
    private val fastBuild: FastBuildManager? = null,
) : Listener {
    private val handlerName = "directstate_pre_packet"

    fun injectAll() {
        plugin.server.onlinePlayers.forEach(::inject)
    }

    fun close() {
        plugin.server.onlinePlayers.forEach(::eject)
    }

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        inject(event.player)
    }

    private fun inject(player: Player) {
        val craft = player as? CraftPlayer ?: return
        val channel = craft.handle.connection.connection.channel
        if (!channel.isActive) return
        val pipeline = channel.pipeline()
        if (pipeline.get("packet_handler") == null || pipeline.get(handlerName) != null) return
        pipeline.addBefore("packet_handler", handlerName, PacketInterceptor(player, craft))
    }

    private fun eject(player: Player) {
        val craft = player as? CraftPlayer ?: return
        val channel = craft.handle.connection.connection.channel
        removeHandler(channel)
    }

    private fun removeHandler(channel: Channel) {
        val pipeline = channel.pipeline()
        if (pipeline.get(handlerName) != null) {
            runCatching { pipeline.remove(handlerName) }
        }
    }

    private inner class PacketInterceptor(
        private val player: Player,
        private val craft: CraftPlayer,
    ) : ChannelDuplexHandler() {
        override fun channelRead(ctx: ChannelHandlerContext, msg: Any) {
            val forwardMsg = when (val result = fastBuild?.handleInboundPacket(player, msg)) {
                FastBuildManager.InboundResult.Drop -> return
                is FastBuildManager.InboundResult.Forward -> result.packet
                FastBuildManager.InboundResult.Pass, null -> msg
            }
            val phase = phaseManager
            when (forwardMsg) {
                is ServerboundUseItemOnPacket -> {
                    if (phase != null && phase.isPhaseActiveAsync(player.uniqueId)) {
                        if (scheduleRaw(forwardMsg.type()) {
                                val retargeted = phase.retargetUseItemOn(player, forwardMsg)
                                val listener = craft.handle.connection
                                if (retargeted != null) {
                                    onPreUseItem(player, retargeted.targetBlock)
                                    listener.handleUseItemOn(retargeted.packet)
                                    retargeted.syncOriginalGhost()
                                } else {
                                    val pos = forwardMsg.hitResult.blockPos
                                    val world = player.world
                                    if (world.isChunkLoaded(pos.x shr 4, pos.z shr 4)) {
                                        onPreUseItem(player, world.getBlockAt(pos.x, pos.y, pos.z))
                                    }
                                    listener.handleUseItemOn(forwardMsg)
                                }
                            }
                        ) {
                            return
                        }
                    }
                    schedule(forwardMsg.type(), forwardMsg.hitResult.blockPos, onPreUseItem)
                }
                is ServerboundUseItemPacket -> {
                    if (phase != null && phase.isPhaseActiveAsync(player.uniqueId)) {
                        if (scheduleRaw(forwardMsg.type()) {
                                val retargeted = phase.retargetUseItem(player, forwardMsg)
                                val listener = craft.handle.connection
                                if (retargeted != null) {
                                    onPreUseItem(player, retargeted.targetBlock)
                                    listener.handleUseItemOn(retargeted.packet)
                                } else {
                                    listener.handleUseItem(forwardMsg)
                                }
                            }
                        ) {
                            return
                        }
                    }
                }
                is ServerboundPlayerActionPacket -> {
                    if (forwardMsg.action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK ||
                        forwardMsg.action == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK
                    ) {
                        schedule(forwardMsg.type(), forwardMsg.pos, onPreAction)
                    }
                }
            }
            super.channelRead(ctx, forwardMsg)
        }

        override fun write(ctx: ChannelHandlerContext, msg: Any, promise: ChannelPromise) {
            val outbound = when (val result = fastBuild?.handleOutboundPacket(player, msg)) {
                FastBuildManager.OutboundResult.Drop -> {
                    promise.setSuccess()
                    return
                }
                is FastBuildManager.OutboundResult.Forward -> result.packet
                null -> msg
            }
            super.write(ctx, outbound, promise)
        }

        private fun <T : Packet<ServerGamePacketListener>> scheduleRaw(
            packetType: PacketType<T>,
            task: () -> Unit,
        ): Boolean {
            val server = (Bukkit.getServer() as? CraftServer)?.server ?: return false
            val listener = craft.handle.connection
            server.packetProcessor().scheduleIfPossible(listener, PrePacket(packetType) {
                if (!player.isOnline) return@PrePacket
                task()
            })
            return true
        }

        private fun <T : Packet<ServerGamePacketListener>> schedule(
            packetType: PacketType<T>,
            pos: BlockPos,
            action: (Player, Block) -> Unit,
        ) {
            val server = (Bukkit.getServer() as? CraftServer)?.server ?: return
            val listener = craft.handle.connection
            server.packetProcessor().scheduleIfPossible(listener, PrePacket(packetType) {
                if (!player.isOnline) return@PrePacket
                val world = player.world
                if (!world.isChunkLoaded(pos.x shr 4, pos.z shr 4)) return@PrePacket
                action(player, world.getBlockAt(pos.x, pos.y, pos.z))
            })
        }
    }

    private class PrePacket<T : Packet<ServerGamePacketListener>>(
        private val packetType: PacketType<T>,
        private val task: () -> Unit,
    ) : Packet<ServerGamePacketListener> {
        override fun type(): PacketType<out Packet<ServerGamePacketListener>> = packetType
        override fun handle(listener: ServerGamePacketListener) = task()
    }
}
