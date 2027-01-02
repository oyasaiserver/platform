package io.oyasai.directstate.edit

import io.oyasai.directstate.Permissions
import io.oyasai.directstate.api.event.DirectStateAction
import io.oyasai.directstate.fireDirectStateAction
import io.oyasai.directstate.integration.BlockEntityAccess
import io.oyasai.directstate.integration.PlacementStateAccess
import io.oyasai.directstate.settings.PlayerSettingsStore
import java.util.UUID
import kotlin.math.floor
import net.minecraft.world.phys.Vec3
import org.bukkit.Axis
import org.bukkit.Bukkit
import org.bukkit.FluidCollisionMode
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.SoundCategory
import org.bukkit.attribute.Attribute
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockState
import org.bukkit.block.data.Ageable
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Directional
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.data.Orientable
import org.bukkit.block.data.Rotatable
import org.bukkit.block.data.Waterlogged
import org.bukkit.block.data.type.Bed
import org.bukkit.block.data.type.Lantern
import org.bukkit.block.data.type.Slab
import org.bukkit.block.data.type.Stairs
import org.bukkit.block.data.type.Switch
import org.bukkit.block.data.type.TrapDoor
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Vehicle
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockCanBuildEvent
import org.bukkit.event.block.BlockMultiPlaceEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.util.RayTraceResult
import org.bukkit.util.Vector

/**
 * Axiom の Angel Placement 風に、ブロックへフォーカスしていない空中視線先へブロックを設置する。
 * DSU（更新抑制・強制設置）、PickBlockCopy、PhaseBuild、FastPlace 等と連携して動作する。
 */
internal class AirPlace(
    private val plugin: JavaPlugin,
    private val playerSettings: PlayerSettingsStore,
    private val tools: ToolItems,
    private val pickBlockCopy: PickBlockCopy,
    private val rayTraceBlock: (Player, Location, Vector, Double) -> RayTraceResult? =
        { _, origin, direction, maxDistance ->
          origin.world?.rayTraceBlocks(
              origin,
              direction,
              maxDistance,
              FluidCollisionMode.NEVER,
              false,
          )
        },
    private val isUpdateSuppressed: (Player) -> Boolean = { false },
    private val isForcePlacementEnabled: (Player) -> Boolean = { false },
    private val canIgnoreSelf: (Player, Block, BlockData) -> Boolean = { _, _, _ -> false },
    private val protectPlacement: (Player, Map<Block, BlockData>) -> Unit = { _, _ -> },
    private val onHiddenBodyPlaced: (Player, Block, BlockData) -> Unit = { _, _, _ -> },
    private val applyPlacedItem: (Player, Block, ItemStack) -> Unit = ::defaultApplyPlacedItem,
    private val setBlockBody: (Block, BlockData, Boolean) -> Unit = ::defaultSetBlockBody,
    private val placementStateProvider:
        (Player, Block, BlockFace, Vector, Material, ItemStack) -> BlockData? =
        { player, block, hitFace, hitPos, target, item ->
          PlacementStateAccess.stateForPlacement(
              player,
              block,
              hitFace,
              Vec3(hitPos.x, hitPos.y, hitPos.z),
              target,
              item,
          )
        },
    private val itemStateApplier: (BlockData, ItemStack) -> BlockData =
        ::defaultApplyItemBlockState,
    private val createBlockData: (Material) -> BlockData = { it.createBlockData() },
    private val isSupportedCheck: (Block, BlockData) -> Boolean = { block, data ->
      runCatching { data.isSupported(block) }.getOrDefault(true)
    },
) : Listener {
  data class Part(val block: Block, val data: BlockData)

  data class Plan(
      val hand: EquipmentSlot,
      val item: ItemStack,
      val parts: List<Part>,
      val copiedBodyPresent: Boolean?,
      val useUpdateSuppression: Boolean,
  )

  private data class HandledClick(val tick: Int, val hand: EquipmentSlot)

  private val handled = mutableMapOf<UUID, HandledClick>()

  /** 現在の視線先が「ブロックにフォーカスしていない空中」であれば設置計画を返す。 フォーカス中のブロックがある場合や設置不能な場合は null を返す（プレビューも消える）。 */
  fun resolvePlan(player: Player, preferredHand: EquipmentSlot? = null): Plan? {
    if (!player.isOnline || player.isDead) return null
    if (!isAllowedGameMode(player)) return null
    val settings = playerSettings.get(player.uniqueId)
    if (!settings.airPlaceEnabled || settings.itemlessModesDisabled) return null
    if (!Permissions.has(player, Permissions.AIR_PLACE)) return null

    val resolved = resolveHandItem(player, preferredHand) ?: return null
    val (hand, item) = resolved

    val copied = pickBlockCopy.resolveCopiedData(item, player)
    val material = if (copied != null) copied.material else placementMaterial(item) ?: return null

    val reach = blockReach(player)
    val distance = settings.airPlaceDistance.toDouble().coerceIn(MIN_DISTANCE, MAX_DISTANCE)
    val eye = player.eyeLocation
    val rawDir = eye.direction
    if (rawDir.lengthSquared() < 1e-8) return null
    val dir = rawDir.clone().normalize()

    // 視線先にフォーカス中のブロックがある場合は空中設置もプレビューも無効化する
    val rayRange = maxOf(reach, distance)
    val focused = rayTraceBlock(player, eye, dir, rayRange)
    if (focused?.hitBlock != null) return null

    val world = player.world
    val point = eye.toVector().add(dir.clone().multiply(distance))
    val tx = floor(point.x).toInt()
    val ty = floor(point.y).toInt()
    val tz = floor(point.z).toInt()
    if (ty !in world.minHeight until world.maxHeight) return null
    val target = world.getBlockAt(tx, ty, tz)
    if (!withinBounds(player, target) || !target.isReplaceable) return null

    val state =
        if (copied != null) {
          copied
        } else {
          val base =
              placementStateProvider(
                  player,
                  target,
                  BlockFace.UP,
                  Vector(target.x + 0.5, target.y + 0.5, target.z + 0.5),
                  material,
                  item,
              ) ?: fallbackPlacementState(player, material, target)
          val withItem = itemStateApplier(base, item)
          if (withItem is Waterlogged) {
            withItem.isWaterlogged = target.type == Material.WATER
          }
          withItem
        }

    val suppressed = isUpdateSuppressed(player)
    val forcePlace = isForcePlacementEnabled(player)
    if (copied == null && !forcePlace && !isSupportedCheck(target, state)) {
      return null
    }

    val parts = if (copied != null) listOf(Part(target, state)) else expandParts(target, state)
    if (
        parts.any {
          !withinBounds(player, it.block) ||
              !it.block.isReplaceable ||
              collides(it.block, it.data, player, canIgnoreSelf(player, it.block, it.data))
        }
    ) {
      return null
    }

    val copiedBodyPresent =
        if (copied != null) pickBlockCopy.resolveCopiedBodyPresent(item) else null
    return Plan(hand, item, parts, copiedBodyPresent, suppressed)
  }

  /** 空中設置を実行し、成功すれば設置した起点ブロックを返す。 */
  fun tryPlace(
      player: Player,
      preferredHand: EquipmentSlot? = null,
      playSound: Boolean = true,
  ): Block? {
    val plan = resolvePlan(player, preferredHand) ?: return null
    val hand = plan.hand
    val originalItem = player.inventory.getItem(hand).clone()
    if (!originalItem.isSimilar(plan.item) || originalItem.amount < 1) return null

    val target = plan.parts.first().block
    val primaryData = plan.parts.first().data
    val previousStates = plan.parts.map { it.block.state }

    val canBuild = BlockCanBuildEvent(target, player, primaryData, true, hand)
    plugin.server.pluginManager.callEvent(canBuild)
    if (!canBuild.isBuildable) return null

    if (previousStates.any { it.block.blockData.asString != it.blockData.asString }) return null
    val checkedItem = player.inventory.getItem(hand)
    if (!checkedItem.isSimilar(originalItem) || checkedItem.amount != originalItem.amount)
        return null

    if (plan.useUpdateSuppression) {
      protectPlacement(player, plan.parts.associate { it.block to it.data })
    }

    val applyPhysics = !plan.useUpdateSuppression
    try {
      if (plan.copiedBodyPresent == false && plan.parts.size == 1) {
        setBlockBody(target, primaryData, false)
      } else {
        plan.parts.forEach { it.block.setBlockData(it.data, applyPhysics) }
        applyPlacedItem(player, target, originalItem)
      }
    } catch (error: Exception) {
      restore(player, previousStates, plan.useUpdateSuppression)
      plugin.logger.log(
          java.util.logging.Level.WARNING,
          "Air placement reverted because item data could not be applied.",
          error,
      )
      return null
    }

    val placeEvent =
        if (plan.parts.size == 1) {
          BlockPlaceEvent(
              target,
              previousStates.single(),
              target,
              originalItem.clone(),
              player,
              true,
              hand,
          )
        } else {
          BlockMultiPlaceEvent(previousStates, target, originalItem.clone(), player, true, hand)
        }
    plugin.server.pluginManager.callEvent(placeEvent)
    if (placeEvent.isCancelled || !placeEvent.canBuild()) {
      restore(player, previousStates, plan.useUpdateSuppression)
      return null
    }

    if (plan.useUpdateSuppression) {
      protectPlacement(player, plan.parts.associate { it.block to it.block.blockData })
      if (plan.copiedBodyPresent == false && plan.parts.size == 1) {
        onHiddenBodyPlaced(player, target, target.blockData)
      }
    }

    if (player.gameMode != GameMode.CREATIVE) {
      val current = player.inventory.getItem(hand)
      if (!current.isSimilar(originalItem) || current.amount != originalItem.amount) {
        restore(player, previousStates, plan.useUpdateSuppression)
        return null
      }
      player.inventory.setItem(
          hand,
          if (current.amount == 1) ItemStack(Material.AIR) else current.clone().apply { amount-- },
      )
    }

    player.swingHand(hand)
    if (playSound) {
      val sg = primaryData.soundGroup
      target.world.playSound(
          target.location.add(0.5, 0.5, 0.5),
          sg.placeSound,
          SoundCategory.BLOCKS,
          (sg.volume + 1.0f) / 2.0f,
          sg.pitch * 0.8f,
      )
    }
    fireDirectStateAction(
        player = player,
        action = DirectStateAction.AIR_PLACE,
        location = target.location,
        blocksAffected = plan.parts.size,
        primaryMaterial = primaryData.material,
        detail = if (plan.copiedBodyPresent == false) mapOf("hidden_body" to true) else emptyMap(),
    )
    return target
  }

  /**
   * RIGHT_CLICK_AIR は Bukkit 既定で isCancelled == true（useInteractedBlock == DENY）のため、
   * ignoreCancelled を付けず useItemInHand() で他リスナーによる拒否を確認する。
   */
  @EventHandler(priority = EventPriority.HIGH)
  fun onInteract(event: PlayerInteractEvent) {
    if (event.action != Action.RIGHT_CLICK_AIR) return
    if (event.useItemInHand() == Event.Result.DENY) return
    val player = event.player
    val hand = event.hand ?: return
    val previous = handled[player.uniqueId]
    if (previous != null && previous.tick == Bukkit.getCurrentTick() && previous.hand != hand) {
      event.setUseItemInHand(Event.Result.DENY)
      return
    }
    if (hand == EquipmentSlot.OFF_HAND) {
      val main = player.inventory.itemInMainHand
      if (
          !main.type.isAir &&
              !tools.isTool(main) &&
              (placementMaterial(main) != null ||
                  pickBlockCopy.resolveCopiedData(main, player) != null)
      ) {
        return
      }
    }
    if (tryPlace(player, preferredHand = hand) != null) {
      handled[player.uniqueId] = HandledClick(Bukkit.getCurrentTick(), hand)
      event.setUseItemInHand(Event.Result.DENY)
    }
  }

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    handled.remove(event.player.uniqueId)
  }

  private fun resolveHandItem(
      player: Player,
      preferredHand: EquipmentSlot?,
  ): Pair<EquipmentSlot, ItemStack>? {
    if (preferredHand != null) {
      val item = player.inventory.getItem(preferredHand)
      if (item.type.isAir || item.amount <= 0 || tools.isTool(item)) return null
      return preferredHand to item
    }
    val main = player.inventory.itemInMainHand
    if (!main.type.isAir && main.amount > 0) {
      return if (tools.isTool(main)) null else EquipmentSlot.HAND to main
    }
    val off = player.inventory.itemInOffHand
    if (!off.type.isAir && off.amount > 0 && !tools.isTool(off)) {
      return EquipmentSlot.OFF_HAND to off
    }
    return null
  }

  private fun fallbackPlacementState(player: Player, material: Material, target: Block): BlockData {
    val data = createBlockData(material)
    val facing = PickBlockCopy.horizontalFacing(player.facing)
    if (data is Directional) {
      val chosen =
          when (data) {
            is Switch,
            is Stairs,
            is org.bukkit.block.data.type.Door,
            is Bed -> facing
            else -> facing.oppositeFace
          }
      if (chosen in data.faces) data.facing = chosen
      else if (BlockFace.UP in data.faces) data.facing = BlockFace.UP
    }
    if (data is FaceAttachable) {
      data.attachedFace = FaceAttachable.AttachedFace.FLOOR
    }
    if (data is Lantern) data.isHanging = false
    if (data is Bisected && (data is Stairs || data is TrapDoor)) {
      data.half = Bisected.Half.BOTTOM
    }
    if (data is Slab) data.type = Slab.Type.BOTTOM
    if (data is Orientable && Axis.Y in data.axes) data.axis = Axis.Y
    if (data is Rotatable) data.rotation = facing.oppositeFace
    if (data is Waterlogged) data.isWaterlogged = target.type == Material.WATER
    return data
  }

  private fun expandParts(target: Block, data: BlockData): List<Part> {
    if (data is Bed) {
      data.part = Bed.Part.FOOT
      val head = data.clone() as Bed
      head.part = Bed.Part.HEAD
      return listOf(Part(target, data), Part(target.getRelative(data.facing), head))
    }
    if (data is Bisected && data !is Stairs && data !is TrapDoor && data !is Ageable) {
      data.half = Bisected.Half.BOTTOM
      val top = data.clone() as Bisected
      top.half = Bisected.Half.TOP
      return listOf(Part(target, data), Part(target.getRelative(BlockFace.UP), top))
    }
    return listOf(Part(target, data))
  }

  private fun restore(player: Player, previous: List<BlockState>, suppressed: Boolean) {
    if (suppressed) {
      protectPlacement(player, previous.associate { it.block to it.blockData })
    }
    previous.forEach { it.update(true, false) }
  }

  private fun isAllowedGameMode(player: Player): Boolean =
      player.gameMode == GameMode.SURVIVAL || player.gameMode == GameMode.CREATIVE

  private fun withinBounds(player: Player, block: Block): Boolean {
    val world = block.world
    if (
        block.y !in world.minHeight until world.maxHeight ||
            !world.isChunkLoaded(block.x shr 4, block.z shr 4) ||
            !world.worldBorder.isInside(block.location.add(0.5, 0.5, 0.5))
    ) {
      return false
    }
    if (
        !player.isOp &&
            plugin.server.operators.isNotEmpty() &&
            world == plugin.server.worlds.firstOrNull()
    ) {
      val spawn = world.spawnLocation
      val radius = plugin.server.spawnRadius
      if (
          radius > 0 &&
              maxOf(
                  kotlin.math.abs(block.x - spawn.blockX),
                  kotlin.math.abs(block.z - spawn.blockZ),
              ) <= radius
      ) {
        return false
      }
    }
    return true
  }

  private fun collides(
      target: Block,
      data: BlockData,
      placer: Player,
      ignoreSelf: Boolean,
  ): Boolean {
    val boxes =
        data.getCollisionShape(target.location).boundingBoxes.map {
          it.clone().shift(target.x.toDouble(), target.y.toDouble(), target.z.toDouble())
        }
    return boxes.any { box ->
      target.world.getNearbyEntities(box).any {
        (!ignoreSelf || it.uniqueId != placer.uniqueId) &&
            (it is LivingEntity || it is Vehicle) &&
            (it !is Player || it.gameMode != GameMode.SPECTATOR) &&
            it.boundingBox.overlaps(box)
      }
    }
  }

  private fun blockReach(player: Player): Double =
      (player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE)?.value ?: 4.5) +
          if (player.gameMode == GameMode.CREATIVE) 0.5 else 0.0

  internal companion object {
    const val MIN_DISTANCE = 2.0
    const val MAX_DISTANCE = 10.0

    fun placementMaterial(item: ItemStack): Material? =
        when (item.type) {
          Material.POWDER_SNOW_BUCKET -> null
          Material.REDSTONE -> Material.REDSTONE_WIRE
          Material.STRING -> Material.TRIPWIRE
          else ->
              item.type
                  .asItemType()
                  ?.takeIf { it.hasBlockType() }
                  ?.blockType
                  ?.key
                  ?.asString()
                  ?.let(Material::matchMaterial)
        }

    private fun defaultApplyItemBlockState(data: BlockData, item: ItemStack): BlockData =
        if (data.javaClass.name.contains("CraftBlockData")) {
          PlacementStateAccess.applyItemBlockState(data, item)
        } else {
          data
        }

    private fun defaultApplyPlacedItem(player: Player, block: Block, item: ItemStack) {
      if (block.world.javaClass.name.contains("CraftWorld")) {
        BlockEntityAccess.applyItem(player, block, item)
      }
    }

    private fun defaultSetBlockBody(block: Block, data: BlockData, present: Boolean) {
      if (block.world.javaClass.name.contains("CraftWorld")) {
        BlockEntityAccess.setBody(block, data, present)
        return
      }
      block.setBlockData(data, false)
    }
  }
}
