package io.oyasai.anybuilder.aircraftbuilder.model

import io.oyasai.anybuilder.aircraftbuilder.controller.startImpl
import io.oyasai.anybuilder.aircraftbuilder.layout.reOffsetDisplayImpl
import io.oyasai.anybuilder.aircraftbuilder.layout.saveDefImpl
import io.oyasai.anybuilder.aircraftbuilder.lifecycle.autoSitStartImpl
import io.oyasai.anybuilder.aircraftbuilder.lifecycle.exitTaskImpl
import io.oyasai.anybuilder.aircraftbuilder.presentation.bodyLightTaskImpl
import io.oyasai.anybuilder.aircraftbuilder.presentation.setDisplayRotateImpl
import io.oyasai.anybuilder.aircraftbuilder.presentation.soundTaskImpl
import io.oyasai.anybuilder.aircraftbuilder.presentation.updateBarImpl
import io.oyasai.anybuilder.carbuilder2.CarBuilder2Spawn
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityData
import io.oyasai.anybuilder.carbuilder2.pack.BakedAircraftSpec
import io.oyasai.anybuilder.carbuilder2.pack.CarResourcePackManager
import io.oyasai.anybuilder.carbuilder2.pack.VanillaBlockTextures
import io.oyasai.anybuilder.carbuilder2.spawnPackItemDisplays
import io.oyasai.anybuilder.common.event.detachPassengers
import io.oyasai.anybuilder.common.spawn.BuilderSpawnSupport
import io.oyasai.anybuilder.network.NmsMountBridge
import io.oyasai.anybuilder.runtime.BaseVehicleEntityDataCore
import io.oyasai.anybuilder.runtime.EntityRuntime
import io.oyasai.toolbox.ControlKey
import io.oyasai.toolbox.Tools
import io.oyasai.vehicle.air.AircraftVehicle
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.block.data.BlockData
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarStyle
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.Entity
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.Plugin
import org.bukkit.util.Transformation
import org.bukkit.util.Vector

class AircraftBuilderEntityData(
    val seatArmorStandOffsets: MutableMap<Pair<Int, Entity>, Vector>,
    val vehicleBodyArmorStands: MutableList<ArmorStand>,
    val display: MutableMap<Pair<Int, Vector>, MutableSet<Display>>,
    val vehicle: AircraftVehicle,
    override var owner: UUID?,
    val summonerData: Player?,
    val baseData: AircraftBuilderBaseData,
    var setYaw: Float,
    val item: ItemStack? = null,
    private val pluginRef: Plugin = requireNotNull(Tools.pl) { "Plugin is not initialized" },
    private val displayAnchorRef: BlockDisplay? = null,
    private val seatHitboxesRef: Map<UUID, Interaction> = emptyMap(),
    private val seatMountByHitboxRef: Map<UUID, Entity> = emptyMap(),
    var packSpec: BakedAircraftSpec? = null,
    val packItemDisplays: MutableSet<ItemDisplay> = LinkedHashSet(),
    val unbakedBlockDisplays: MutableSet<BlockDisplay> = LinkedHashSet(),
    initialFallbackBlockDisplays: Set<BlockDisplay> = emptySet(),
    private val cullingWidth: Float = 0.0f,
    private val cullingHeight: Float = 0.0f,
) :
    BaseVehicleEntityDataCore(
        seatArmorStandOffsets,
        vehicleBodyArmorStands,
        summonerData,
        pluginRef,
        NamespacedKey(pluginRef, vehicleBodyArmorStands[0].uniqueId.toString()),
        Bukkit.createBossBar(
            NamespacedKey(pluginRef, vehicleBodyArmorStands[0].uniqueId.toString()),
            "| 0km/h |",
            BarColor.WHITE,
            BarStyle.SOLID,
        ),
        displayAnchorRef,
        seatHitboxesRef,
        seatMountByHitboxRef,
    ) {
  val fallbackBlockDisplays: MutableSet<BlockDisplay> = LinkedHashSet(initialFallbackBlockDisplays)
  private var fallbackSpawned: Boolean = packSpec == null
  private var fallbackIdleChecks: Int = 0
  private val viewerPackMode: MutableMap<UUID, Boolean> = LinkedHashMap()

  var pitch: Float = 0f

  override var exit: Boolean = false
  var driveStartSwitch: Boolean = false

  val displayDef: MutableMap<Display, Transformation> = LinkedHashMap()

  var gasDouble: Double = 0.0

  val bodyReOffset: Vector = Vector(0.0, 0.0, 0.0)

  init {
    this.autoSitStart()
    this.saveDef()
    this.setYaw = -this.setYaw
    this.reOffsetDisplay(mutableMapOf(0 to this.baseData.config.getOffsetBody()))
    this.bodyLightTask()
    this.refreshDisplayList()
    this.refreshDisplayEntityID()
    if (packSpec == null) {
      mountIsolatedFallbackSubtrees()
      this.joinBody()
    } else {
      mountIsolatedPackSubtrees()
      this.joinBody()
    }
    this.setDisplayRotate()
  }

  override fun displayGroups(): Iterable<Iterable<Display>> = this.display.values

  override fun removeTrackedPlayer(uuid: UUID) {
    super.removeTrackedPlayer(uuid)
    viewerPackMode.remove(uuid)
  }

  override fun joinBody() {
    val latestSpec = CarResourcePackManager.getAircraftSpec(baseData.name)
    if (latestSpec == null && packSpec == null) {
      super.joinBody()
      return
    }
    val loc = this.bodyArmorStands[0].location
    val nearby = Tools.getNearbyPlayers(loc, 64.0, 64.0, 64.0)
    val nearbyIds = nearby.mapTo(HashSet(nearby.size)) { it.uniqueId }
    viewerPackMode.keys.removeIf { it !in nearbyIds }
    pLibPlayerList.removeIf { !it.isOnline || it.uniqueId !in nearbyIds }
    for (player in nearby) {
      syncViewerPresentation(player, latestSpec)
    }
    maybeDespawnIdleFallback(latestSpec)
  }

  fun syncViewerPresentationIfNearby(player: Player) {
    if (exit) return
    val latestSpec = CarResourcePackManager.getAircraftSpec(baseData.name)
    if (latestSpec == null && packSpec == null) return
    val stand = bodyArmorStands.firstOrNull() ?: return
    if (stand.world != player.world) return
    if (stand.location.distanceSquared(player.location) <= 64.0 * 64.0) {
      syncViewerPresentation(player, latestSpec)
      maybeDespawnIdleFallback(latestSpec, immediate = true)
    }
  }

  private fun maybeDespawnIdleFallback(latestSpec: BakedAircraftSpec?, immediate: Boolean = false) {
    if (viewerPackMode.values.any { !it }) {
      fallbackIdleChecks = 0
      return
    }
    if (!immediate) fallbackIdleChecks++
    if (
        CarBuilder2EntityData.shouldDespawnFallback(
            fallbackSpawned = fallbackSpawned,
            hasPackItems = packItemDisplays.isNotEmpty(),
            packEnabledForCar = latestSpec != null,
            hasNonPackViewer = false,
            idleChecks =
                if (immediate) CarBuilder2EntityData.FALLBACK_DESPAWN_IDLE_CHECKS
                else fallbackIdleChecks,
        )
    ) {
      despawnFallbackDisplays()
    }
  }

  private fun syncViewerPresentation(player: Player, latestSpec: BakedAircraftSpec?) {
    val activeSpec = latestSpec ?: packSpec
    val usePack =
        activeSpec != null &&
            CarResourcePackManager.canPlayerSeePackAircraft(
                player,
                baseData.name,
                activeSpec.modelHash,
            )
    val prev = viewerPackMode[player.uniqueId]
    if (prev == usePack && (!usePack || packSpec?.modelHash == activeSpec.modelHash)) return

    if (usePack) {
      ensurePackItemDisplaysSpawned(activeSpec)
    } else if (!fallbackSpawned) {
      ensureFallbackDisplaysSpawned()
    }

    viewerPackMode[player.uniqueId] = usePack
    pLibPlayerList.add(player)

    val rootEntityId = this.displayAnchor?.entityId ?: this.bodyArmorStands[0].entityId
    val visibleIds: IntArray
    if (usePack) {
      for (bd in fallbackBlockDisplays) player.hideEntity(plugin, bd)
      for (id in packItemDisplays) player.showEntity(plugin, id)
      visibleIds = IntArray(packItemDisplays.size + unbakedBlockDisplays.size)
      var i = 0
      for (d in packItemDisplays) visibleIds[i++] = d.entityId
      for (d in unbakedBlockDisplays) visibleIds[i++] = d.entityId
    } else {
      for (id in packItemDisplays) player.hideEntity(plugin, id)
      for (bd in fallbackBlockDisplays) player.showEntity(plugin, bd)
      visibleIds = IntArray(fallbackBlockDisplays.size + unbakedBlockDisplays.size)
      var i = 0
      for (d in fallbackBlockDisplays) visibleIds[i++] = d.entityId
      for (d in unbakedBlockDisplays) visibleIds[i++] = d.entityId
    }

    Bukkit.getScheduler()
        .runTaskLater(
            plugin,
            Runnable {
              if (!exit && player.isOnline && viewerPackMode[player.uniqueId] == usePack) {
                NmsMountBridge.sendMountPacket(player, rootEntityId, visibleIds)
              }
            },
            1L,
        )
  }

  private fun mountIsolatedFallbackSubtrees() {
    val root: Entity = this.displayAnchor ?: this.bodyArmorStands.firstOrNull() ?: return
    if (fallbackBlockDisplays.isNotEmpty()) {
      BuilderSpawnSupport.mountPassengerTree(root, fallbackBlockDisplays)
    }
    if (unbakedBlockDisplays.isNotEmpty()) {
      BuilderSpawnSupport.mountPassengerTree(root, unbakedBlockDisplays)
    }
  }

  private fun mountIsolatedPackSubtrees() {
    val root: Entity = this.displayAnchor ?: this.bodyArmorStands.firstOrNull() ?: return
    BuilderSpawnSupport.mountPassengerTree(root, packItemDisplays)
    if (unbakedBlockDisplays.isNotEmpty()) {
      BuilderSpawnSupport.mountPassengerTree(root, unbakedBlockDisplays)
    }
  }

  private fun ensurePackItemDisplaysSpawned(spec: BakedAircraftSpec) {
    if (packSpec?.modelHash == spec.modelHash && packItemDisplays.isNotEmpty()) return
    for (set in display.values) set.removeAll(packItemDisplays)
    for (id in packItemDisplays) {
      displayDef.remove(id)
      EntityRuntime.displayEntityIds.remove(id.entityId)
      detachPassengers(id)
      id.remove()
    }
    packItemDisplays.clear()

    packSpec = spec
    val loc = bodyArmorStands[0].location
    val items =
        CarBuilder2Spawn.spawnPackItemDisplays(
            loc,
            spec.body,
            baseData.config.getBodySize(),
            baseData.boxSize,
            cullingWidth,
            cullingHeight,
            LinkedHashMap(),
        )
    val targetSet =
        display.entries.firstOrNull()?.value
            ?: LinkedHashSet<Display>().also { display[0 to bodyReOffset.clone()] = it }
    for (id in items) {
      displayDef[id] = id.transformation
      targetSet.add(id)
      packItemDisplays.add(id)
    }
    if (packItemDisplays.isNotEmpty()) {
      for (bd in fallbackBlockDisplays) {
        if (bd.isVisibleByDefault) {
          bd.isVisibleByDefault = false
          for ((uuid, isPack) in viewerPackMode) {
            if (!isPack) Bukkit.getPlayer(uuid)?.showEntity(plugin, bd)
          }
        }
      }
      val root: Entity = this.displayAnchor ?: this.bodyArmorStands.firstOrNull() ?: return
      BuilderSpawnSupport.mountPassengerTree(root, packItemDisplays)
      refreshDisplayList()
      refreshDisplayEntityID()
      bodyLightTask()
      setDisplayRotate()
    }
  }

  private fun ensureFallbackDisplaysSpawned() {
    if (fallbackSpawned) return
    fallbackSpawned = true
    val loc = bodyArmorStands[0].location
    val bakedBlocks = LinkedHashMap<Vector, Pair<BlockData, Vector>>()
    for ((k, v) in baseData.body) {
      if (VanillaBlockTextures.isSupported(v.first.asString)) bakedBlocks[k] = v
    }
    if (bakedBlocks.isEmpty()) return

    val spawned =
        BuilderSpawnSupport.spawnBlockDisplay(
            loc,
            bodyArmorStands,
            bakedBlocks,
            baseData.config.getBodySize(),
            baseData.boxSize,
            cullingWidth = cullingWidth,
            cullingHeight = cullingHeight,
            visibleByDefault = false,
        )
    val targetSet =
        display.entries.firstOrNull()?.value
            ?: LinkedHashSet<Display>().also { display[0 to bodyReOffset.clone()] = it }
    for (bd in spawned) {
      displayDef[bd] = bd.transformation
      targetSet.add(bd)
      fallbackBlockDisplays.add(bd)
    }
    val root: Entity = this.displayAnchor ?: this.bodyArmorStands.firstOrNull() ?: return
    BuilderSpawnSupport.mountPassengerTree(root, fallbackBlockDisplays)
    refreshDisplayList()
    refreshDisplayEntityID()
    bodyLightTask()
    setDisplayRotate()
  }

  private fun despawnFallbackDisplays() {
    if (!fallbackSpawned) return
    fallbackSpawned = false
    fallbackIdleChecks = 0
    if (fallbackBlockDisplays.isEmpty()) return
    for (set in display.values) set.removeAll(fallbackBlockDisplays)
    for (bd in fallbackBlockDisplays) {
      displayDef.remove(bd)
      EntityRuntime.displayEntityIds.remove(bd.entityId)
      detachPassengers(bd)
      bd.remove()
    }
    fallbackBlockDisplays.clear()
    refreshDisplayList()
    refreshDisplayEntityID()
  }

  fun saveDef() = saveDefImpl()

  fun reOffsetDisplay(newOffset: MutableMap<Int, Vector>) = reOffsetDisplayImpl(newOffset)

  fun autoSitStart() = autoSitStartImpl()

  fun start() = startImpl()

  override fun exitTask() = exitTaskImpl()

  fun soundTask(wasd: ControlKey?) = soundTaskImpl(wasd)

  fun updateBar() = updateBarImpl()

  fun bodyLightTask() = bodyLightTaskImpl()

  fun setDisplayRotate() = setDisplayRotateImpl()
}
