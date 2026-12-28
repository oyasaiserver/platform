package io.oyasai.anybuilder.network

import io.netty.buffer.Unpooled
import java.util.ArrayDeque
import kotlin.math.max
import kotlin.math.min
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientGamePacketListener
import net.minecraft.network.protocol.game.ClientboundBundlePacket
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player

object NmsMountBridge {
  const val MAX_PASSENGERS_PER_NODE = 12

  fun buildPassengerTree(
      rootEntityId: Int,
      passengerEntityIds: IntArray,
      maxChildrenPerNode: Int = MAX_PASSENGERS_PER_NODE,
  ): List<Pair<Int, IntArray>> {
    require(maxChildrenPerNode >= 1) { "maxChildrenPerNode must be >= 1" }
    val seen = HashSet<Int>(passengerEntityIds.size + 1)
    seen.add(rootEntityId)
    val filtered = IntArray(passengerEntityIds.size)
    var count = 0
    for (id in passengerEntityIds) {
      if (seen.add(id)) {
        filtered[count++] = id
      }
    }
    if (count == 0) return listOf(rootEntityId to IntArray(0))

    val edges = ArrayList<Pair<Int, IntArray>>((count / maxChildrenPerNode) + 2)
    val queue = ArrayDeque<Int>(count + 1)
    queue.add(rootEntityId)

    var cursor = 0
    while (cursor < count && queue.isNotEmpty()) {
      val parentId = queue.removeFirst()
      val batchSize = min(maxChildrenPerNode, count - cursor)
      val children = IntArray(batchSize)
      for (i in 0 until batchSize) {
        val childId = filtered[cursor++]
        children[i] = childId
        queue.addLast(childId)
      }
      edges.add(parentId to children)
    }
    return edges
  }

  fun sendMountPacket(player: Player, vehicleEntityId: Int, passengerEntityIds: IntArray) {
    val edges = buildPassengerTree(vehicleEntityId, passengerEntityIds)
    sendMountTreePacket(player, edges)
  }

  fun sendMountTreePacket(player: Player, edges: List<Pair<Int, IntArray>>) {
    if (edges.isEmpty()) return
    val connection = (player as CraftPlayer).handle.connection
    if (edges.size == 1) {
      val (parentId, children) = edges[0]
      connection.send(createSetPassengersPacket(parentId, children))
      return
    }
    val packets = ArrayList<Packet<in ClientGamePacketListener>>(edges.size)
    for ((parentId, children) in edges) {
      packets.add(createSetPassengersPacket(parentId, children))
    }
    connection.send(ClientboundBundlePacket(packets))
  }

  private fun createSetPassengersPacket(
      vehicleEntityId: Int,
      passengerEntityIds: IntArray,
  ): ClientboundSetPassengersPacket {
    val buf = FriendlyByteBuf(Unpooled.buffer(max(32, 8 + passengerEntityIds.size * 5)))
    return try {
      buf.writeVarInt(vehicleEntityId)
      buf.writeVarIntArray(passengerEntityIds)
      ClientboundSetPassengersPacket.STREAM_CODEC.decode(buf)
    } finally {
      buf.release()
    }
  }
}
