package io.oyasai.anybuilder.runtime

import io.oyasai.anybuilder.common.EntityLifecycleCommon
import io.oyasai.anybuilder.common.spawn.BuilderSpawnSupport
import io.oyasai.anybuilder.network.NmsMountBridge
import io.oyasai.toolbox.Tools
import java.util.LinkedHashSet
import java.util.UUID
import org.bukkit.NamespacedKey
import org.bukkit.boss.KeyedBossBar
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.Entity
import org.bukkit.entity.Interaction
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.util.Vector

abstract class BaseVehicleEntityDataCore(
    final override val seatArmorStands: MutableMap<Pair<Int, Entity>, Vector>,
    final override val bodyArmorStands: MutableList<ArmorStand>,
    final override val summoner: Player?,
    val plugin: Plugin,
    val bossBarKey: NamespacedKey,
    val bossBar: KeyedBossBar,
    final override val displayAnchor: BlockDisplay? = null,
    final override val seatHitboxes: Map<UUID, Interaction> = emptyMap(),
    final override val seatMountByHitbox: Map<UUID, Entity> = emptyMap(),
) : VehicleEntityData {
  abstract override var owner: UUID?
  override val displayList: MutableSet<Display> = LinkedHashSet()
  protected val pLibPlayerList: MutableSet<Player> = LinkedHashSet()
  protected val arrayEID: MutableSet<Int> = LinkedHashSet()
  var arrayEntityID: List<Int> = emptyList()
    protected set

  protected abstract fun displayGroups(): Iterable<Iterable<Display>>

  fun refreshDisplayList() {
    EntityLifecycleCommon.refreshDisplayList(this.displayList, this.displayGroups())
  }

  fun refreshDisplayEntityID() {
    this.arrayEntityID =
        EntityLifecycleCommon.refreshDisplayEntityIds(this.arrayEID, this.displayGroups())
  }

  fun mountDisplayTree() {
    val root: Entity = this.displayAnchor ?: this.bodyArmorStands.firstOrNull() ?: return
    BuilderSpawnSupport.mountPassengerTree(root, this.displayList)
  }

  open fun removeTrackedPlayer(uuid: UUID) {
    this.pLibPlayerList.removeAll { it.uniqueId == uuid }
  }

  open fun joinBody() {
    val loc = this.bodyArmorStands[0].location
    val players = Tools.getNearbyPlayers(loc, 64.0, 64.0, 64.0)
    val rootEntityId = this.displayAnchor?.entityId ?: this.bodyArmorStands[0].entityId

    EntityLifecycleCommon.syncMountTracking(
        this.pLibPlayerList,
        players,
        rootEntityId,
        {
          this.refreshDisplayEntityID()
          this.arrayEntityID.toIntArray()
        },
        NmsMountBridge::sendMountPacket,
    )
  }
}
