package io.oyasai.directstate.edit

import io.oyasai.directstate.api.event.DirectStateAction
import io.oyasai.directstate.fireDirectStateAction
import io.oyasai.directstate.integration.BlockEntityAccess
import io.oyasai.directstate.update.VanillaInteraction
import io.papermc.paper.event.player.PlayerPickBlockEvent
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockState
import org.bukkit.block.BrushableBlock
import org.bukkit.block.Campfire
import org.bukkit.block.ChiseledBookshelf
import org.bukkit.block.CommandBlock
import org.bukkit.block.Container
import org.bukkit.block.CreatureSpawner
import org.bukkit.block.DecoratedPot
import org.bukkit.block.Jigsaw
import org.bukkit.block.Jukebox
import org.bukkit.block.Lectern
import org.bukkit.block.Skull as TileSkull
import org.bukkit.block.Structure
import org.bukkit.block.TileState
import org.bukkit.block.TrialSpawner
import org.bukkit.block.Vault
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Bed
import org.bukkit.block.data.type.Stairs
import org.bukkit.block.data.type.TrapDoor
import org.bukkit.block.structure.StructureRotation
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
import org.bukkit.inventory.PlayerInventory
import org.bukkit.inventory.meta.BlockStateMeta
import org.bukkit.inventory.meta.SkullMeta
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.java.JavaPlugin

/** Ctrl+Pick Blockでブロック状態を丸ごとアイテムへ保存し、設置時に再現する。 */
internal class PickBlockCopy(
    private val plugin: JavaPlugin,
    private val copyEnabled: (Player) -> Boolean,
    private val relativeDirection: (Player) -> Boolean,
    private val parseBlockData: (String) -> BlockData = Bukkit::createBlockData,
    private val applyPlacedItem: (Player, Block, ItemStack) -> Unit = ::defaultApplyPlacedItem,
    private val copyBlockEntityToItem: (Block, ItemStack) -> ItemStack? =
        ::defaultCopyBlockEntityToItem,
    private val hasBlockBody: (Block) -> Boolean = ::defaultHasBlockBody,
    private val setBlockBody: (Block, BlockData, Boolean) -> Unit = ::defaultSetBlockBody,
    private val placeThroughSelf: (Player) -> Boolean = { false },
) : Listener {
  private data class HandledClick(val tick: Int, val hand: EquipmentSlot)

  private data class HiddenBodyPick(
      val worldId: UUID,
      val x: Int,
      val y: Int,
      val z: Int,
      val tick: Int,
  )

  private val stateKey = NamespacedKey(plugin, "copied_block_state")
  private val facingKey = NamespacedKey(plugin, "copied_player_facing")
  private val bodyKey = NamespacedKey(plugin, "copied_block_entity_present")
  private val handledClicks = mutableMapOf<UUID, HandledClick>()
  private val pendingHiddenBodyPicks = mutableMapOf<UUID, HiddenBodyPick>()
  private val directPlacing = mutableSetOf<UUID>()

  /**
   * Paper の handlePickItemFromBlock が addBlockDataToItem -> level.getBlockEntity(IMMEDIATE) で
   * 本体非表示ブロックの BlockEntity を再生成してしまう前に、本体無し状態を記録する。
   */
  fun preparePickBlock(player: Player, block: Block) {
    if (block.type in bodyManagedMaterials && !hasBlockBody(block)) {
      pendingHiddenBodyPicks[player.uniqueId] =
          HiddenBodyPick(block.world.uid, block.x, block.y, block.z, Bukkit.getCurrentTick())
    } else {
      pendingHiddenBodyPicks.remove(player.uniqueId)
    }
  }

  private fun consumeHiddenBodyPick(player: Player, block: Block): Boolean {
    val pending = pendingHiddenBodyPicks.remove(player.uniqueId) ?: return false
    return pending.worldId == block.world.uid &&
        pending.x == block.x &&
        pending.y == block.y &&
        pending.z == block.z &&
        Bukkit.getCurrentTick() - pending.tick <= 2
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onPickBlock(event: PlayerPickBlockEvent) {
    val player = event.player
    val block = event.block
    val blockData = block.blockData
    // PrePacketHook 時点で本体無しだった場合、バニラが addBlockDataToItem で復活させた本体を即座に再除去する。
    val preHiddenBody = consumeHiddenBodyPick(player, block)
    if (preHiddenBody && blockData.material in bodyManagedMaterials) {
      setBlockBody(block, blockData.clone(), false)
    }
    if (!copyEnabled(player)) return
    val rawItem = event.item
    if (rawItem.type.isAir) return
    // 本体非表示ブロックは block.state を呼ぶと本体が再生成されるため、先に hasBlockBody で判定する。
    val hiddenBody =
        preHiddenBody || (blockData.material in bodyManagedMaterials && !hasBlockBody(block))

    if (!event.isIncludeData) {
      if (hiddenBody) return
      val state = block.state
      if (state !is TileState) return
      if (!canCopyBlockEntityData(player, state)) return
      val copiedItem = copyBlockEntityToItem(block, rawItem.clone()) ?: return
      event.isCancelled = true
      giveOrSelect(player, copiedItem)
      return
    }

    val baseItem = normalizePickedItem(rawItem, blockData.material)
    val item =
        if (hiddenBody) {
          // バニラが復活させた BlockEntity 由来の BLOCK_ENTITY_DATA を持ち込まないよう新品アイテムから作る。
          ItemStack(baseItem.type)
        } else {
          val state = block.state
          if (state is TileState && canCopyBlockEntityData(player, state)) {
            copyBlockEntityToItem(block, baseItem.clone()) ?: baseItem
          } else {
            baseItem
          }
        }

    val stateString = blockData.asString
    val storeFacing = relativeDirection(player)
    val facing = if (storeFacing) horizontalFacing(player.facing) else null
    item.editMeta { meta ->
      meta.setEnchantmentGlintOverride(true)
      meta.persistentDataContainer.set(stateKey, PersistentDataType.STRING, stateString)
      if (facing != null) {
        meta.persistentDataContainer.set(facingKey, PersistentDataType.STRING, facing.name)
      }
      if (hiddenBody) {
        meta.persistentDataContainer.set(bodyKey, PersistentDataType.BYTE, 0.toByte())
      }
    }

    event.isCancelled = true
    giveOrSelect(player, item)
  }

  /** 状態付きブロックピックのアイテムは、バニラ設置による2ブロック展開・自動接続・ 合体・隣接書き換え・状態リセットを避けるため、常に単体ブロックとして直接設置する。 */
  @EventHandler(priority = EventPriority.HIGHEST)
  fun onInteract(event: PlayerInteractEvent) {
    if (event.action != Action.RIGHT_CLICK_BLOCK) return
    val player = event.player
    val hand = event.hand ?: return
    val clicked = event.clickedBlock ?: return
    val previousClick = handledClicks[player.uniqueId]
    if (
        previousClick != null &&
            previousClick.tick == Bukkit.getCurrentTick() &&
            previousClick.hand != hand
    ) {
      event.isCancelled = true
      return
    }
    if (event.useItemInHand() == Event.Result.DENY) return
    if (player.gameMode != GameMode.SURVIVAL && player.gameMode != GameMode.CREATIVE) return
    val item = event.item ?: return
    if (item.amount <= 0) return
    val copied = resolveCopiedData(item, player) ?: return
    if (VanillaInteraction.consumesClick(event)) return

    val target = if (clicked.isReplaceable) clicked else clicked.getRelative(event.blockFace)
    if (!withinBounds(player, target) || !target.isReplaceable) return
    if (collides(target, copied, player, placeThroughSelf(player))) return

    event.isCancelled = true
    handledClicks[player.uniqueId] = HandledClick(Bukkit.getCurrentTick(), hand)
    val originalItem = player.inventory.getItem(hand).clone()
    if (!originalItem.isSimilar(item) || originalItem.amount < 1) return
    val previousState = target.state
    val canBuild = BlockCanBuildEvent(target, player, copied, true, hand)
    plugin.server.pluginManager.callEvent(canBuild)
    if (!canBuild.isBuildable) return

    if (previousState.block.blockData.asString != previousState.blockData.asString) return
    val checkedItem = player.inventory.getItem(hand)
    if (!checkedItem.isSimilar(originalItem) || checkedItem.amount != originalItem.amount) return

    val bodyPresent = resolveCopiedBodyPresent(originalItem)
    try {
      if (bodyPresent == false) {
        setBlockBody(target, copied, false)
      } else {
        target.setBlockData(copied, false)
        applyPlacedItem(player, target, originalItem)
      }
    } catch (error: Exception) {
      previousState.update(true, false)
      plugin.logger.log(
          java.util.logging.Level.WARNING,
          "Single-block copied placement reverted because item data could not be applied.",
          error,
      )
      return
    }

    val placeEvent =
        BlockPlaceEvent(target, previousState, clicked, originalItem.clone(), player, true, hand)
    directPlacing += player.uniqueId
    try {
      plugin.server.pluginManager.callEvent(placeEvent)
    } finally {
      directPlacing -= player.uniqueId
    }
    if (placeEvent.isCancelled || !placeEvent.canBuild()) {
      previousState.update(true, false)
      return
    }

    if (player.gameMode != GameMode.CREATIVE) {
      val current = player.inventory.getItem(hand)
      if (!current.isSimilar(originalItem) || current.amount != originalItem.amount) {
        previousState.update(true, false)
        return
      }
      player.inventory.setItem(
          hand,
          if (current.amount == 1) ItemStack(Material.AIR) else current.clone().apply { amount-- },
      )
    }
    player.swingHand(hand)
    target.world.playSound(target.location, copied.soundGroup.placeSound, 1f, 0.8f)
    fireDirectStateAction(
        player = player,
        action = DirectStateAction.PICK_COPY_PLACE,
        location = target.location,
        blocksAffected = 1,
        primaryMaterial = copied.material,
        detail = if (bodyPresent == false) mapOf("hidden_body" to true) else emptyMap(),
    )
  }

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    handledClicks.remove(event.player.uniqueId)
    pendingHiddenBodyPicks.remove(event.player.uniqueId)
    directPlacing.remove(event.player.uniqueId)
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  fun onBlockPlace(event: BlockPlaceEvent) {
    if (!event.canBuild()) return
    if (event.player.uniqueId in directPlacing) return
    val copied = resolveCopiedData(event.itemInHand, event.player) ?: return

    applyPlacedData(event, copied)
    val detail =
        buildMap<String, Any> {
          put("source", "block_place")
          if (resolveCopiedBodyPresent(event.itemInHand) == false) put("hidden_body", true)
        }
    fireDirectStateAction(
        player = event.player,
        action = DirectStateAction.PICK_COPY_PLACE,
        location = event.blockPlaced.location,
        blocksAffected = 1,
        primaryMaterial = copied.material,
        detail = detail,
    )
  }

  /** アイテムに保存された本体非表示フラグ（false のとき本体無し、それ以外は null）を取り出す。 */
  fun resolveCopiedBodyPresent(item: ItemStack): Boolean? {
    val pdc = item.itemMeta?.persistentDataContainer ?: return null
    return if (pdc.get(bodyKey, PersistentDataType.BYTE) == 0.toByte()) false else null
  }

  /** アイテムに保存された Ctrl+Pick Block の BlockData（相対回転適用済み）を取り出す。 */
  fun resolveCopiedData(item: ItemStack, player: Player): BlockData? {
    val pdc = item.itemMeta?.persistentDataContainer ?: return null
    val stateString = pdc.get(stateKey, PersistentDataType.STRING) ?: return null
    val copied = runCatching { parseBlockData(stateString) }.getOrNull() ?: return null

    if (relativeDirection(player)) {
      val copiedFacing =
          pdc.get(facingKey, PersistentDataType.STRING)?.let {
            runCatching { BlockFace.valueOf(it) }.getOrNull()
          }
      if (copiedFacing != null) {
        val rotation = rotationBetween(copiedFacing, horizontalFacing(player.facing))
        if (rotation != StructureRotation.NONE) copied.rotate(rotation)
      }
    }
    return copied
  }

  private fun giveOrSelect(player: Player, item: ItemStack) {
    val inventory = player.inventory
    val sourceSlot = (0..35).firstOrNull { inventory.getItem(it)?.isSimilar(item) == true } ?: -1
    val targetSlot = if (sourceSlot in 0..8) sourceSlot else suitableHotbarSlot(inventory)
    if (sourceSlot != -1) {
      if (sourceSlot in 0..8) {
        inventory.heldItemSlot = targetSlot
      } else {
        val displaced = inventory.getItem(targetSlot)
        inventory.setItem(targetSlot, inventory.getItem(sourceSlot))
        inventory.setItem(sourceSlot, displaced)
        inventory.heldItemSlot = targetSlot
      }
      return
    }
    if (player.gameMode == GameMode.CREATIVE) {
      inventory.heldItemSlot = targetSlot
      val current = inventory.getItem(targetSlot)
      if (current != null && !current.type.isAir) {
        val freeSlot = (0..35).firstOrNull { inventory.getItem(it)?.type?.isAir != false }
        if (freeSlot != null) {
          inventory.setItem(freeSlot, current)
        }
      }
      inventory.setItem(targetSlot, item)
    }
  }

  private fun suitableHotbarSlot(inventory: PlayerInventory): Int {
    val selected = inventory.heldItemSlot
    for (offset in 0..8) {
      val slot = (selected + offset) % 9
      if (inventory.getItem(slot)?.type?.isAir != false) return slot
    }
    for (offset in 0..8) {
      val slot = (selected + offset) % 9
      if (inventory.getItem(slot)?.enchantments.isNullOrEmpty()) return slot
    }
    return selected
  }

  private fun applyPlacedData(event: BlockPlaceEvent, copied: BlockData) {
    val placed = event.blockPlaced
    val itemSnapshot = event.itemInHand.clone()
    val bodyPresent = resolveCopiedBodyPresent(itemSnapshot)
    fun writeBlock(target: Block) {
      if (bodyPresent == false) {
        setBlockBody(target, copied, false)
      } else {
        target.setBlockData(copied, false)
        applyPlacedItem(event.player, target, itemSnapshot)
      }
    }
    if (event is BlockMultiPlaceEvent) {
      if (isTwoBlockStructure(copied)) {
        val target =
            if (copied is Bisected) {
              event.replacedBlockStates.minByOrNull { it.y }?.block ?: placed
            } else {
              placed
            }
        event.replacedBlockStates.filter { it.block != target }.forEach { it.update(true, false) }
        writeBlock(target)
        return
      }
      val target =
          event.replacedBlockStates
              .firstOrNull { it.type != copied.material && it.block.type == copied.material }
              ?.block ?: placed
      writeBlock(target)
      return
    }
    writeBlock(placed)
  }

  private fun withinBounds(player: Player, block: Block): Boolean {
    val world = block.world
    if (
        block.y !in world.minHeight until world.maxHeight ||
            !world.isChunkLoaded(block.x shr 4, block.z shr 4) ||
            !world.worldBorder.isInside(block.location.add(0.5, 0.5, 0.5))
    )
        return false
    if (
        !player.isOp &&
            plugin.server.operators.isNotEmpty() &&
            world == plugin.server.worlds.firstOrNull()
    ) {
      val spawn = world.spawnLocation
      val radius = plugin.server.spawnRadius
      if (
          radius > 0 &&
              kotlin.math.max(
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

  internal companion object {
    private val clockwise = listOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)
    private val bodyManagedMaterials =
        setOf(
            Material.BELL,
            Material.ENCHANTING_TABLE,
            Material.BREWING_STAND,
            Material.CREAKING_HEART,
        )

    /** 2ブロック構造（ドア・小ドリップリーフ・ベッド・2段植物・ウツボカズラ等）か。 */
    fun isTwoBlockStructure(data: BlockData): Boolean =
        data is Bed || (data is Bisected && data !is Stairs && data !is TrapDoor)

    /** プレイヤーがこのBlockEntityのデータをアイテムへコピーしてよいか。サバイバルではコンテナ系とOP系を拒否する。 */
    fun canCopyBlockEntityData(player: Player, state: BlockState): Boolean {
      if (isOpOnlyBlockEntity(state)) {
        return player.gameMode == GameMode.CREATIVE && player.isOp
      }
      if (player.gameMode != GameMode.CREATIVE && isContainerLike(state)) {
        return false
      }
      return true
    }

    private fun isContainerLike(state: BlockState): Boolean =
        state is Container ||
            state is ChiseledBookshelf ||
            state is DecoratedPot ||
            state is Jukebox ||
            state is Lectern ||
            state is BrushableBlock ||
            state is Campfire ||
            state is Vault

    private fun isOpOnlyBlockEntity(state: BlockState): Boolean =
        state is CommandBlock ||
            state is Structure ||
            state is Jigsaw ||
            state is CreatureSpawner ||
            state is TrialSpawner

    /** 植木鉢入りの花やロウソク付きケーキをCtrl+Pickした際、アイテム種別を対応する設置アイテムへ正規化する。 */
    fun normalizePickedItem(item: ItemStack, blockMaterial: Material): ItemStack =
        when {
          blockMaterial.name.startsWith("POTTED_") -> ItemStack(Material.FLOWER_POT)
          blockMaterial == Material.CANDLE_CAKE || blockMaterial.name.endsWith("_CANDLE_CAKE") ->
              ItemStack(Material.CAKE)
          else -> item
        }

    /** 同じアイテムから設置されるバリアント（床/壁、茎/葉、大釜、植木鉢等）を同一系統とみなす。 */
    fun samePlacementFamily(a: Material, b: Material): Boolean =
        a == b || normalizePlacementFamily(a) == normalizePlacementFamily(b)

    private fun normalizePlacementFamily(material: Material): String {
      val name = material.name
      return when {
        name.startsWith("POTTED_") -> "FLOWER_POT"
        name == "CANDLE_CAKE" || name.endsWith("_CANDLE_CAKE") -> "CAKE"
        name == "BIG_DRIPLEAF_STEM" -> "BIG_DRIPLEAF"
        name == "KELP_PLANT" -> "KELP"
        name == "WEEPING_VINES_PLANT" -> "WEEPING_VINES"
        name == "TWISTING_VINES_PLANT" -> "TWISTING_VINES"
        name == "CAVE_VINES_PLANT" -> "CAVE_VINES"
        name == "BAMBOO_SAPLING" -> "BAMBOO"
        name == "ATTACHED_PUMPKIN_STEM" -> "PUMPKIN_STEM"
        name == "ATTACHED_MELON_STEM" -> "MELON_STEM"
        name.endsWith("_CAULDRON") -> "CAULDRON"
        else -> name.replace("_WALL_", "_").removePrefix("WALL_")
      }
    }

    private fun defaultCopyBlockEntityToItem(block: Block, item: ItemStack): ItemStack? {
      if (block.world.javaClass.name.contains("CraftWorld")) {
        return BlockEntityAccess.copyToItem(block, item)
      }
      val state = block.state
      if (state is TileSkull) {
        val profile = state.playerProfile ?: return null
        item.editMeta(SkullMeta::class.java) { meta ->
          meta.playerProfile = profile
        }
        return item
      }
      if (state is TileState && item.itemMeta is BlockStateMeta) {
        item.editMeta(BlockStateMeta::class.java) { meta ->
          meta.blockState = state
        }
        return item
      }
      return null
    }

    private fun defaultHasBlockBody(block: Block): Boolean {
      if (block.world.javaClass.name.contains("CraftWorld")) {
        return BlockEntityAccess.hasBody(block)
      }
      return true
    }

    private fun defaultSetBlockBody(block: Block, data: BlockData, present: Boolean) {
      if (block.world.javaClass.name.contains("CraftWorld")) {
        BlockEntityAccess.setBody(block, data, present)
        return
      }
      block.setBlockData(data, false)
    }

    private fun defaultApplyPlacedItem(player: Player, block: Block, item: ItemStack) {
      if (block.world.javaClass.name.contains("CraftWorld")) {
        BlockEntityAccess.applyItem(player, block, item)
        return
      }
      val handProfile = (item.itemMeta as? SkullMeta)?.playerProfile ?: return
      val skullState = block.state as? TileSkull ?: return
      skullState.setPlayerProfile(handProfile)
      skullState.update(true, false)
    }

    fun horizontalFacing(face: BlockFace): BlockFace =
        if (face in clockwise) face else BlockFace.NORTH

    fun rotationBetween(from: BlockFace, to: BlockFace): StructureRotation {
      val fromIndex = clockwise.indexOf(from)
      val toIndex = clockwise.indexOf(to)
      if (fromIndex == -1 || toIndex == -1) return StructureRotation.NONE
      return when ((toIndex - fromIndex).mod(4)) {
        1 -> StructureRotation.CLOCKWISE_90
        2 -> StructureRotation.CLOCKWISE_180
        3 -> StructureRotation.COUNTERCLOCKWISE_90
        else -> StructureRotation.NONE
      }
    }
  }
}
