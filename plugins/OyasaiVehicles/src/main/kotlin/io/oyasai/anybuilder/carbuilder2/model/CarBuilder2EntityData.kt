package io.oyasai.anybuilder.carbuilder2.model

import io.oyasai.anybuilder.carbuilder2.CarBuilder2Spawn
import io.oyasai.anybuilder.carbuilder2.controller.startImpl
import io.oyasai.anybuilder.carbuilder2.layout.reOffsetDisplayImpl
import io.oyasai.anybuilder.carbuilder2.layout.reOffsetDisplayMapImpl
import io.oyasai.anybuilder.carbuilder2.layout.saveDefImpl
import io.oyasai.anybuilder.carbuilder2.layout.wheelZImpl
import io.oyasai.anybuilder.carbuilder2.lifecycle.autoSitStartImpl
import io.oyasai.anybuilder.carbuilder2.lifecycle.exitTaskImpl
import io.oyasai.anybuilder.carbuilder2.pack.BakedCarSpec
import io.oyasai.anybuilder.carbuilder2.pack.CarPackLayer
import io.oyasai.anybuilder.carbuilder2.pack.CarResourcePackManager
import io.oyasai.anybuilder.carbuilder2.pack.VanillaBlockTextures
import io.oyasai.anybuilder.carbuilder2.presentation.CarRenderState
import io.oyasai.anybuilder.carbuilder2.presentation.bodyLightTaskImpl
import io.oyasai.anybuilder.carbuilder2.presentation.headLightTaskImpl
import io.oyasai.anybuilder.carbuilder2.presentation.isLightBlockToListImpl
import io.oyasai.anybuilder.carbuilder2.presentation.retractableTaskImpl
import io.oyasai.anybuilder.carbuilder2.presentation.setBodyRotateImpl
import io.oyasai.anybuilder.carbuilder2.presentation.smokeParticleImpl
import io.oyasai.anybuilder.carbuilder2.presentation.soundTaskImpl
import io.oyasai.anybuilder.carbuilder2.presentation.updateBarImpl
import io.oyasai.anybuilder.carbuilder2.presentation.wheelTaskImpl
import io.oyasai.anybuilder.carbuilder2.spawnAutoFlip
import io.oyasai.anybuilder.carbuilder2.spawnPackItemDisplays
import io.oyasai.anybuilder.common.event.detachPassengers
import io.oyasai.anybuilder.common.spawn.BuilderSpawnSupport
import io.oyasai.anybuilder.network.NmsMountBridge
import io.oyasai.anybuilder.runtime.BaseVehicleEntityDataCore
import io.oyasai.anybuilder.runtime.EntityRuntime
import io.oyasai.toolbox.ControlKey
import io.oyasai.toolbox.Tools
import io.oyasai.vehicle.car.CarVehicle
import java.util.ArrayList
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.Location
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

class CarBuilder2EntityData(
    val seatArmorStandOffsets: MutableMap<Pair<Int, Entity>, Vector>,
    val vehicleBodyArmorStands: MutableList<ArmorStand>,
    val display:
        MutableMap<CarBuilder2EntityType, MutableMap<Pair<Int, Vector>, MutableSet<Display>>>,
    val vehicle: CarVehicle,
    override var owner: UUID?,
    val summonerData: Player?,
    val baseData: CarBuilder2BaseData,
    val realMode: Boolean,
    var setYaw: Float,
    val item: ItemStack? = null,
    private val pluginRef: Plugin = requireNotNull(Tools.pl) { "Plugin is not initialized" },
    private val displayAnchorRef: BlockDisplay? = null,
    private val seatHitboxesRef: Map<UUID, Interaction> = emptyMap(),
    private val seatMountByHitboxRef: Map<UUID, Entity> = emptyMap(),
    var packSpec: BakedCarSpec? = null,
    val packItemDisplays: MutableSet<ItemDisplay> = LinkedHashSet(),
    val packItemLayers: MutableMap<ItemDisplay, CarPackLayer> = LinkedHashMap(),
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
            "| 1速 0km/h |",
            BarColor.WHITE,
            BarStyle.SEGMENTED_10,
        ),
        displayAnchorRef,
        seatHitboxesRef,
        seatMountByHitboxRef,
    ) {
  internal val renderState = CarRenderState()
  val fallbackBlockDisplays: MutableSet<BlockDisplay> = LinkedHashSet(initialFallbackBlockDisplays)
  private var fallbackSpawned: Boolean = packSpec == null
  private var fallbackIdleChecks: Int = 0
  private val viewerPackMode: MutableMap<UUID, Boolean> = LinkedHashMap()
  var pitch: Float = 0f
  override var exit: Boolean = false
  var driveStartSwitch: Boolean = false

  val displayTypeList: MutableMap<CarBuilder2DisplayType, MutableSet<Display>> = LinkedHashMap()
  val displayDef: MutableMap<CarBuilder2EntityType, MutableMap<Display, Transformation>> =
      LinkedHashMap()
  var newPlayerSlot: Boolean = true
  var oldSlotInt: Int = 4
  var lightSwitch: Boolean = true
  var wheelRPM: Double = 0.0
  var bodyPitch: Float = 0f
  var headlightAngle: Float = 0f
  var winkerSwitch: Pair<Boolean, Boolean> = false to false
  var winkerCount: Int = 0

  var turboDouble: Double = 0.0
  var turboSwitch: Boolean = false
  var turboSlotChange: Int = 1
  val lightBlockList: MutableList<Location> = ArrayList()
  val bodyReOffset: Vector = Vector(0.0, 0.0, 0.0)
  var wheelZ: Float = 0f
  var handleAddYawFix: Float = 0f

  init {
    this.autoSitStart()

    for (type in CarBuilder2EntityType.entries) {
      this.saveDef(type)
    }

    this.setYaw = -this.setYaw
    this.reOffsetDisplay(
        CarBuilder2EntityType.Body,
        mutableMapOf(0 to this.baseData.config.getOffsetBody()),
    )
    this.reOffsetDisplayMap(
        CarBuilder2EntityType.Wheel,
        this.baseData.config.getOffset(CarBuilder2BaseDataType.Wheel),
    )
    this.reOffsetDisplayMap(
        CarBuilder2EntityType.Wheel2,
        this.baseData.config.getOffset(CarBuilder2BaseDataType.Wheel2),
    )
    this.reOffsetDisplayMap(
        CarBuilder2EntityType.HeadLight,
        this.baseData.config.getOffset(CarBuilder2BaseDataType.HeadLight),
    )
    this.wheelTask(0.001, 0.0f)
    this.isLightBlockToList()
    this.bodyLightTask(0, null)
    this.refreshDisplayList()
    this.refreshDisplayEntityID()
    if (packSpec == null) {
      mountIsolatedFallbackSubtrees()
      this.joinBody()
    } else {
      mountIsolatedPackSubtrees()
      this.joinBody()
    }
  }

  override fun displayGroups(): Iterable<Iterable<Display>> =
      this.display.values.flatMap { it.values }

  override fun removeTrackedPlayer(uuid: UUID) {
    super.removeTrackedPlayer(uuid)
    viewerPackMode.remove(uuid)
  }

  override fun joinBody() {
    val latestSpec = CarResourcePackManager.getCarSpec(baseData.name)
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

  private fun maybeDespawnIdleFallback(latestSpec: BakedCarSpec?, immediate: Boolean = false) {
    val hasNonPackViewer = viewerPackMode.values.any { !it }
    if (hasNonPackViewer) {
      fallbackIdleChecks = 0
      return
    }
    if (!immediate) {
      fallbackIdleChecks++
    }
    if (
        shouldDespawnFallback(
            fallbackSpawned = fallbackSpawned,
            hasPackItems = packItemDisplays.isNotEmpty(),
            packEnabledForCar = latestSpec != null,
            hasNonPackViewer = false,
            idleChecks = if (immediate) FALLBACK_DESPAWN_IDLE_CHECKS else fallbackIdleChecks,
        )
    ) {
      despawnFallbackDisplays()
    }
  }

  fun syncViewerPresentationIfNearby(player: Player) {
    if (exit) return
    val latestSpec = CarResourcePackManager.getCarSpec(baseData.name)
    if (latestSpec == null && packSpec == null) return
    val stand = bodyArmorStands.firstOrNull() ?: return
    if (stand.world != player.world) return
    if (stand.location.distanceSquared(player.location) <= 64.0 * 64.0) {
      syncViewerPresentation(player, latestSpec)
      maybeDespawnIdleFallback(latestSpec, immediate = true)
    }
  }

  private fun syncViewerPresentation(player: Player, latestSpec: BakedCarSpec?) {
    val activeSpec = latestSpec ?: packSpec
    val usePack =
        activeSpec != null &&
            CarResourcePackManager.canPlayerSeePackCar(player, baseData.name, activeSpec.modelHash)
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

    // Send mount tree 1 tick later so Paper's end-of-tick entity tracker delivers AddEntity for
    // newly shown displays before SetPassengers arrives on the client.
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
    // Keep pack ItemDisplays and unbaked BlockDisplays in separate subtrees so hiding one group
    // never orphans passengers in another group.
    BuilderSpawnSupport.mountPassengerTree(root, packItemDisplays)
    if (unbakedBlockDisplays.isNotEmpty()) {
      BuilderSpawnSupport.mountPassengerTree(root, unbakedBlockDisplays)
    }
  }

  private fun removeStalePackItemDisplays() {
    if (packItemDisplays.isEmpty()) return
    for (typeMap in display.values) {
      for (set in typeMap.values) set.removeAll(packItemDisplays)
    }
    for (defMap in displayDef.values) {
      for (id in packItemDisplays) defMap.remove(id)
    }
    for (id in packItemDisplays) {
      EntityRuntime.displayEntityIds.remove(id.entityId)
      detachPassengers(id)
      id.remove()
    }
    packItemDisplays.clear()
    packItemLayers.clear()
  }

  private fun despawnFallbackDisplays() {
    if (!fallbackSpawned) return
    fallbackSpawned = false
    fallbackIdleChecks = 0
    if (fallbackBlockDisplays.isEmpty()) return
    for (typeMap in display.values) {
      for (set in typeMap.values) set.removeAll(fallbackBlockDisplays)
    }
    for (defMap in displayDef.values) {
      for (bd in fallbackBlockDisplays) defMap.remove(bd)
    }
    for (bd in fallbackBlockDisplays) {
      EntityRuntime.displayEntityIds.remove(bd.entityId)
      detachPassengers(bd)
      bd.remove()
    }
    fallbackBlockDisplays.clear()
    refreshDisplayList()
    refreshDisplayEntityID()
    isLightBlockToList()
  }

  private fun ensurePackItemDisplaysSpawned(spec: BakedCarSpec) {
    if (packSpec?.modelHash == spec.modelHash && packItemDisplays.isNotEmpty()) return
    removeStalePackItemDisplays()
    packSpec = spec
    val loc = bodyArmorStands[0].location

    spec.partSpec(CarBuilder2BaseDataType.Body, flipped = false)?.let { partSpec ->
      val items =
          CarBuilder2Spawn.spawnPackItemDisplays(
              loc,
              partSpec,
              baseData.config.getSize(CarBuilder2BaseDataType.Body),
              baseData.boxSize[CarBuilder2BaseDataType.Body],
              cullingWidth,
              cullingHeight,
              packItemLayers,
          )
      val bodyMap = display.getOrPut(CarBuilder2EntityType.Body) { LinkedHashMap() }
      val targetSet =
          bodyMap.entries.firstOrNull()?.value
              ?: LinkedHashSet<Display>().also { bodyMap[0 to bodyReOffset.clone()] = it }
      val defMap = displayDef.getOrPut(CarBuilder2EntityType.Body) { LinkedHashMap() }
      for (id in items) {
        defMap[id] = id.transformation
        targetSet.add(id)
        packItemDisplays.add(id)
      }
    }

    for ((entityType, baseType) in
        listOf(
            CarBuilder2EntityType.Wheel to CarBuilder2BaseDataType.Wheel,
            CarBuilder2EntityType.Wheel2 to CarBuilder2BaseDataType.Wheel2,
            CarBuilder2EntityType.HeadLight to CarBuilder2BaseDataType.HeadLight,
        )) {
      val currentTypeMap = display.getOrPut(entityType) { LinkedHashMap() }
      val offsets = LinkedHashMap<Int, Vector>()
      for (key in currentTypeMap.keys) offsets[key.first] = key.second
      if (offsets.isEmpty()) offsets.putAll(baseData.config.getOffset(baseType))
      val partSize = baseData.config.getSize(baseType)
      val partBox = baseData.boxSize[baseType]
      val defMap = displayDef.getOrPut(entityType) { LinkedHashMap() }
      for ((idx, vec) in offsets) {
        val partSpec = spec.partSpec(baseType, flipped = vec.x < 0.0) ?: continue
        val items =
            CarBuilder2Spawn.spawnPackItemDisplays(
                loc,
                partSpec,
                partSize,
                partBox,
                cullingWidth,
                cullingHeight,
                packItemLayers,
            )
        val targetSet = currentTypeMap.getOrPut(idx to vec) { LinkedHashSet() }
        for (id in items) {
          defMap[id] = id.transformation
          targetSet.add(id)
          packItemDisplays.add(id)
        }
      }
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
      for ((type, groups) in display) {
        val currentAmbient = renderState.ambient[type]?.firstOrNull()?.brightness ?: continue
        for (set in groups.values) {
          for (d in set) {
            if (d in packItemDisplays) d.brightness = currentAmbient
          }
        }
      }
      val root: Entity = this.displayAnchor ?: this.bodyArmorStands.firstOrNull() ?: return
      BuilderSpawnSupport.mountPassengerTree(root, packItemDisplays)
      refreshDisplayList()
      refreshDisplayEntityID()
      isLightBlockToList()
      renderState.invalidate()
      setBodyRotate(vehicle.speed.z)
      wheelTask(0.0, 0.0f)
      retractableTask(lightSwitch)
      bodyLightTask(0, null)
    }
  }

  private fun ensureFallbackDisplaysSpawned() {
    if (fallbackSpawned) return
    fallbackSpawned = true
    val loc = bodyArmorStands[0].location

    fun filterBaked(
        src: Map<Vector, Pair<BlockData, Vector>>
    ): MutableMap<Vector, Pair<BlockData, Vector>> {
      val out = LinkedHashMap<Vector, Pair<BlockData, Vector>>()
      for ((k, v) in src) {
        if (VanillaBlockTextures.isSupported(v.first.asString)) out[k] = v
      }
      return out
    }

    val bodyBlocks = filterBaked(baseData.body)
    if (bodyBlocks.isNotEmpty()) {
      val spawned =
          BuilderSpawnSupport.spawnBlockDisplay(
              loc,
              bodyArmorStands,
              bodyBlocks,
              baseData.config.getSize(CarBuilder2BaseDataType.Body),
              baseData.boxSize[CarBuilder2BaseDataType.Body],
              cullingWidth = cullingWidth,
              cullingHeight = cullingHeight,
              useDetailViewRange = true,
              visibleByDefault = false,
          )
      val bodyMap = display.getOrPut(CarBuilder2EntityType.Body) { LinkedHashMap() }
      val bodyEntry = bodyMap.entries.firstOrNull()
      val targetSet =
          bodyEntry?.value
              ?: LinkedHashSet<Display>().also { bodyMap[0 to bodyReOffset.clone()] = it }
      val defMap = displayDef.getOrPut(CarBuilder2EntityType.Body) { LinkedHashMap() }
      for (bd in spawned) {
        defMap[bd] = bd.transformation
        targetSet.add(bd)
        fallbackBlockDisplays.add(bd)
      }
    }

    for ((entityType, baseType, blocks) in
        listOf(
            Triple(CarBuilder2EntityType.Wheel, CarBuilder2BaseDataType.Wheel, baseData.wheel),
            Triple(CarBuilder2EntityType.Wheel2, CarBuilder2BaseDataType.Wheel2, baseData.wheel2),
            Triple(
                CarBuilder2EntityType.HeadLight,
                CarBuilder2BaseDataType.HeadLight,
                baseData.headLight,
            ),
        )) {
      val bakedBlocks = filterBaked(blocks)
      if (bakedBlocks.isEmpty()) continue
      val currentTypeMap = display.getOrPut(entityType) { LinkedHashMap() }
      val offsets = LinkedHashMap<Int, Vector>()
      for (key in currentTypeMap.keys) offsets[key.first] = key.second
      if (offsets.isEmpty()) offsets.putAll(baseData.config.getOffset(baseType))
      val spawnedMap =
          CarBuilder2Spawn.spawnAutoFlip(
              loc,
              bodyArmorStands,
              bakedBlocks,
              offsets,
              baseData.config.getSize(baseType),
              baseData.boxSize[baseType],
              cullingWidth = cullingWidth,
              cullingHeight = cullingHeight,
              useDetailViewRange = true,
              visibleByDefault = false,
          )
      val defMap = displayDef.getOrPut(entityType) { LinkedHashMap() }
      for ((key, spawnedSet) in spawnedMap) {
        val targetSet = currentTypeMap.getOrPut(key) { LinkedHashSet() }
        for (bd in spawnedSet) {
          defMap[bd] = bd.transformation
          targetSet.add(bd)
          fallbackBlockDisplays.add(bd)
        }
      }
    }

    if (fallbackBlockDisplays.isNotEmpty()) {
      // Sync initial ambient brightness so newly spawned fallback displays don't wait for a light
      // level change in bodyLightTask.
      for ((type, groups) in display) {
        val currentAmbient = renderState.ambient[type]?.firstOrNull()?.brightness ?: continue
        for (set in groups.values) {
          for (d in set) {
            if (d in fallbackBlockDisplays) d.brightness = currentAmbient
          }
        }
      }
      val root: Entity = this.displayAnchor ?: this.bodyArmorStands.firstOrNull() ?: return
      BuilderSpawnSupport.mountPassengerTree(root, fallbackBlockDisplays)
      refreshDisplayList()
      refreshDisplayEntityID()
      isLightBlockToList()
      renderState.invalidate()
      setBodyRotate(vehicle.speed.z)
      wheelTask(0.0, 0.0f)
      retractableTask(lightSwitch)
      bodyLightTask(0, null)
    }
  }

  fun reOffsetDisplayMap(type: CarBuilder2EntityType, newOffset: Map<Int, Vector>) =
      reOffsetDisplayMapImpl(type, newOffset)

  fun saveDef(type: CarBuilder2EntityType) = saveDefImpl(type)

  fun reOffsetDisplay(type: CarBuilder2EntityType, newOffset: MutableMap<Int, Vector>) =
      reOffsetDisplayImpl(type, newOffset)

  fun wheelZ() = wheelZImpl()

  fun autoSitStart() = autoSitStartImpl()

  fun start() = startImpl()

  override fun exitTask() = exitTaskImpl()

  fun wheelTask(speed: Double, handleAngle: Float?) = wheelTaskImpl(speed, handleAngle)

  fun setBodyRotate(oldSpeed: Double) = setBodyRotateImpl(oldSpeed)

  fun soundTask(wasd: ControlKey?) = soundTaskImpl(wasd)

  fun updateBar(slipstream: Boolean) = updateBarImpl(slipstream)

  fun bodyLightTask(slot: Int, wasd: ControlKey?) = bodyLightTaskImpl(slot, wasd)

  fun retractableTask(switch: Boolean) = retractableTaskImpl(switch)

  fun headLightTask(yaw: Float) = headLightTaskImpl(yaw)

  fun smokeParticle(speed: Double, slipAngle: Float, yaw: Float, player: Player?) =
      smokeParticleImpl(speed, slipAngle, yaw, player)

  fun isLightBlockToList() = isLightBlockToListImpl()

  companion object {
    const val FALLBACK_DESPAWN_IDLE_CHECKS = 3

    internal fun shouldDespawnFallback(
        fallbackSpawned: Boolean,
        hasPackItems: Boolean,
        packEnabledForCar: Boolean,
        hasNonPackViewer: Boolean,
        idleChecks: Int,
        threshold: Int = FALLBACK_DESPAWN_IDLE_CHECKS,
    ): Boolean =
        fallbackSpawned &&
            hasPackItems &&
            packEnabledForCar &&
            !hasNonPackViewer &&
            idleChecks >= threshold
  }
}
