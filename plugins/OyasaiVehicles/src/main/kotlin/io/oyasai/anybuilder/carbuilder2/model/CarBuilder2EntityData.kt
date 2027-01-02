package io.oyasai.anybuilder.carbuilder2.model

import io.oyasai.anybuilder.carbuilder2.CarBuilder2Spawn
import io.oyasai.anybuilder.carbuilder2.CarView
import io.oyasai.anybuilder.carbuilder2.CarViewOrigins
import io.oyasai.anybuilder.carbuilder2.CarViewers
import io.oyasai.anybuilder.carbuilder2.controller.startImpl
import io.oyasai.anybuilder.carbuilder2.fallback.CarFallbackSimplifier
import io.oyasai.anybuilder.carbuilder2.fallback.FallbackDisplayMode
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
import io.oyasai.anybuilder.carbuilder2.presentation.applyBodyPose
import io.oyasai.anybuilder.carbuilder2.presentation.applyLampPose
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
import io.oyasai.anybuilder.carbuilder2.spawnSimplifiedWheelDisplays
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
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.NamespacedKey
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
  private val viewers = CarViewers()
  private val origins = CarViewOrigins<Entity>(bodyArmorStands[0], displayAnchor)
  private var packHash: String? = null
  private val groups = mutableMapOf<CarView, Set<Display>>()
  internal val packItemDisplays = linkedSetOf<ItemDisplay>()
  internal val packItemLayers = linkedMapOf<ItemDisplay, CarPackLayer>()
  internal var lastSteering: Float? = null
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
    joinBody()
  }

  override fun displayGroups(): Iterable<Iterable<Display>> =
      this.display.values.flatMap { it.values }

  override fun removeTrackedPlayer(uuid: UUID) {
    val visible = viewers.remove(uuid)
    Bukkit.getPlayer(uuid)?.let { player ->
      for (old in visible) for (part in groups[old].orEmpty()) player.hideEntity(plugin, part)
    }
  }

  private fun viewerDistanceSquared(player: Player) = origins.nearbyDistanceSquared { body ->
    val loc = body.location
    if (player.world == loc.world) loc.distanceSquared(player.location)
    else Double.POSITIVE_INFINITY
  }

  override fun joinBody() {
    if (exit) return
    val loc = origins.center.location
    val nearby = loc.world.getNearbyPlayers(loc, CarViewOrigins.RADIUS)
    val seen = hashSetOf<UUID>()
    val spec = CarResourcePackManager.getCarSpec(baseData.name)
    for (player in nearby) {
      val distance = viewerDistanceSquared(player) ?: continue
      seen.add(player.uniqueId)
      syncViewer(player, distance, spec)
    }
    for (id in viewers.departed(seen)) removeTrackedPlayer(id)
    releaseUnused()
  }

  fun syncViewerPresentationIfNearby(player: Player) {
    if (exit) return
    val distance = viewerDistanceSquared(player)
    if (distance != null) {
      val spec = CarResourcePackManager.getCarSpec(baseData.name)
      if (CarView.PACK in groups && packHash != spec?.modelHash) return joinBody()
      syncViewer(player, distance, spec)
    } else if (viewers[player.uniqueId] != null) {
      joinBody()
      return
    } else return
    releaseUnused()
  }

  private fun syncViewer(player: Player, distanceSquared: Double, spec: BakedCarSpec?) {
    val id = player.uniqueId
    val previous = viewers[id]
    val vehicleId = player.vehicle?.uniqueId
    val next =
        CarFallbackSimplifier.policy.choose(
            CarResourcePackManager.setting(player),
            previous,
            distanceSquared,
            vehicleId != null && seatArmorStands.keys.any { it.second.uniqueId == vehicleId },
            spec != null &&
                (CarView.PACK !in groups || packHash == spec.modelHash) &&
                CarResourcePackManager.canPlayerSeePackCar(player, baseData.name, spec.modelHash),
            CarView.valueOf(CarFallbackSimplifier.mode.name),
        )
    if (previous == next) return
    val parts = groups.getOrPut(next) { spawnView(next, spec) }
    val root = origins.mount
    val tree =
        NmsMountBridge.buildPassengerTree(root.entityId, parts.map { it.entityId }.toIntArray())
    viewers.change(
        id,
        next,
        show = { for (part in parts) player.showEntity(plugin, part) },
        mount = { visible ->
          // A root passenger packet replaces the list. Keep the previous branches attached
          // while the new tree is arriving, even when the vehicle is moving.
          val oldRoots =
              (visible - next).flatMap { view ->
                groups[view].orEmpty().take(NmsMountBridge.MAX_PASSENGERS_PER_NODE).map {
                  it.entityId
                }
              }
          val edges =
              if (oldRoots.isEmpty()) tree
              else listOf(root.entityId to (tree.first().second + oldRoots)) + tree.drop(1)
          NmsMountBridge.sendMountTreePacket(player, edges)
        },
        later = { delay, action ->
          Bukkit.getScheduler()
              .runTaskLater(
                  plugin,
                  Runnable {
                    if (
                        !exit &&
                            viewers[id] == next &&
                            groups[next] === parts &&
                            Bukkit.getPlayer(id) === player
                    ) {
                      if (viewerDistanceSquared(player) != null) action()
                      else {
                        removeTrackedPlayer(id)
                        releaseUnused()
                      }
                    }
                  },
                  delay,
              )
        },
        hide = { old -> for (part in groups[old].orEmpty()) player.hideEntity(plugin, part) },
        release = ::releaseUnused,
    )
  }

  private fun releaseUnused() {
    for (view in viewers.obsolete(groups.keys)) {
      val parts = groups.remove(view) ?: continue
      for (map in display.values) for (set in map.values) set.removeAll(parts)
      for (map in displayDef.values) map.keys.removeAll(parts)
      for (part in parts) {
        if (part is ItemDisplay) {
          packItemDisplays.remove(part)
          packItemLayers.remove(part)
        }
        EntityRuntime.displayEntityIds.remove(part.entityId)
        detachPassengers(part)
        part.remove()
      }
      refreshParts(false)
    }
  }

  private fun spawnView(view: CarView, spec: BakedCarSpec?): Set<Display> {
    val loc = bodyArmorStands[0].location
    val pack = if (view == CarView.PACK) requireNotNull(spec) else null
    if (pack != null) packHash = pack.modelHash
    val mode =
        if (pack == null) FallbackDisplayMode.valueOf(view.name) else FallbackDisplayMode.FULL
    val parts = linkedSetOf<Display>()
    for ((type, offsetGroups) in display) {
      if (offsetGroups.isEmpty()) continue
      val base = CarBuilder2BaseDataType.valueOf(type.name)
      val size = baseData.config.getSize(base)
      val box = baseData.boxSize[base]
      val wheel = type == CarBuilder2EntityType.Wheel || type == CarBuilder2EntityType.Wheel2
      val offsets = offsetGroups.keys.associateTo(linkedMapOf()) { it.first to it.second }
      val original = baseData.simplifiedPartData(base, FallbackDisplayMode.FULL)
      val blocks =
          if (
              wheel &&
                  mode != FallbackDisplayMode.FULL &&
                  (if (mode == FallbackDisplayMode.MEDIUM)
                      original.size > 10 &&
                          CarFallbackSimplifier.canRoundWheel(
                              box,
                              size,
                              baseData.config.getSize(CarBuilder2BaseDataType.Body),
                          )
                  else original.size > 4)
          ) {
            CarBuilder2Spawn.spawnSimplifiedWheelDisplays(
                loc,
                baseData.simplifiedWheelEntries(base, mode == FallbackDisplayMode.MEDIUM),
                offsets,
                cullingWidth,
                cullingHeight,
                false,
            )
          } else {
            val raw =
                if (wheel && mode != FallbackDisplayMode.MEDIUM) original
                else baseData.simplifiedPartData(base, mode)
            val source =
                if (pack == null) raw
                else
                    raw.filterValues { !VanillaBlockTextures.isSupported(it.first.asString) }
                        .toMutableMap()
            if (type == CarBuilder2EntityType.Body) {
              mapOf(
                  offsetGroups.keys.first() to
                      BuilderSpawnSupport.spawnBlockDisplay(
                          loc,
                          bodyArmorStands,
                          source,
                          size,
                          box,
                          cullingWidth,
                          cullingHeight,
                          useDetailViewRange = mode == FallbackDisplayMode.FULL,
                          visibleByDefault = false,
                      )
              )
            } else
                CarBuilder2Spawn.spawnAutoFlip(
                    loc,
                    bodyArmorStands,
                    source,
                    offsets,
                    size,
                    box,
                    cullingWidth,
                    cullingHeight,
                    useDetailViewRange = mode == FallbackDisplayMode.FULL,
                    visibleByDefault = false,
                )
          }
      for ((key, target) in offsetGroups) {
        val added = linkedSetOf<Display>()
        added.addAll(blocks[key].orEmpty())
        pack
            ?.partSpec(base, flipped = type != CarBuilder2EntityType.Body && key.second.x < 0.0)
            ?.let { part ->
              val items =
                  CarBuilder2Spawn.spawnPackItemDisplays(
                      loc,
                      part,
                      size,
                      box,
                      cullingWidth,
                      cullingHeight,
                      packItemLayers,
                  )
              packItemDisplays.addAll(items)
              added.addAll(items)
            }
        for (part in added) {
          displayDef.getValue(type)[part] = part.transformation
          EntityRuntime.displayEntityIds.add(part.entityId)
        }
        target.addAll(added)
        parts.addAll(added)
      }
    }
    BuilderSpawnSupport.mountPassengerTree(origins.mount, parts)
    refreshParts(true)
    return parts
  }

  private fun refreshParts(added: Boolean) {
    val lights = renderState.brightness.toMap()
    refreshDisplayList()
    refreshDisplayEntityID()
    isLightBlockToList()
    renderState.brightness.putAll(lights)
    if (!added) return
    // 表示だけを現在の姿勢へ合わせ、ばね・点滅・格納角の時間を進めない。
    renderState.invalidate()
    applyBodyPose()
    wheelTask(0.0, lastSteering)
    applyLampPose()
    val block = bodyArmorStands[0].eyeLocation.block
    val ambient =
        Display.Brightness(minOf(8, block.lightFromBlocks.toInt()), block.lightFromSky.toInt())
    for (parts in renderState.ambient.values) for (part in parts) part.brightness = ambient
    for ((type, value) in lights) displayTypeList[type]?.forEach { it.brightness = value }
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
