package io.oyasai.directstate.edit

import com.destroystokyo.paper.profile.PlayerProfile
import io.oyasai.directstate.integration.BlockEntityAccess
import io.papermc.paper.event.player.PlayerPickBlockEvent
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.NamespacedKey
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.Skull as TileSkull
import org.bukkit.block.data.Ageable
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Bed
import org.bukkit.block.data.type.Skull
import org.bukkit.block.data.type.Slab
import org.bukkit.block.data.type.Stairs
import org.bukkit.block.data.type.TrapDoor
import org.bukkit.block.data.type.WallSkull
import org.bukkit.block.structure.StructureRotation
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockMultiPlaceEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.java.JavaPlugin

/** Ctrl+Pick Blockでブロック状態を丸ごとアイテムへ保存し、設置時に再現する。 */
internal class PickBlockCopy(
    plugin: JavaPlugin,
    private val copyEnabled: (Player) -> Boolean,
    private val relativeDirection: (Player) -> Boolean,
    private val parseBlockData: (String) -> BlockData = Bukkit::createBlockData,
    private val applyPlacedItem: (Player, Block, ItemStack) -> Unit = ::defaultApplyPlacedItem,
) : Listener {
    private val stateKey = NamespacedKey(plugin, "copied_block_state")
    private val facingKey = NamespacedKey(plugin, "copied_player_facing")

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onPickBlock(event: PlayerPickBlockEvent) {
        val player = event.player
        if (!copyEnabled(player)) return
        val item = event.item
        if (item.type.isAir) return
        val blockData = event.block.blockData
        val isSkullBlock = blockData is Skull || blockData is WallSkull

        if (!event.isIncludeData) {
            if (!isSkullBlock) return
            val profile = (event.block.state as? TileSkull)?.playerProfile ?: return
            applySkullProfile(item, profile)
            event.isCancelled = true
            giveOrSelect(player, item, event.targetSlot)
            return
        }

        if (isSkullBlock) {
            val profile = (event.block.state as? TileSkull)?.playerProfile
            if (profile != null) applySkullProfile(item, profile)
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
        }

        event.isCancelled = true
        giveOrSelect(player, item, event.targetSlot)
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onBlockPlace(event: BlockPlaceEvent) {
        if (!event.canBuild()) return
        val copied = resolveCopiedData(event.itemInHand, event.player) ?: return

        applyPlacedData(event, copied)
    }

    /** アイテムに保存された Ctrl+Pick Block の BlockData（相対回転適用済み）を取り出す。 */
    fun resolveCopiedData(item: ItemStack, player: Player): BlockData? {
        val pdc = item.itemMeta?.persistentDataContainer ?: return null
        val stateString = pdc.get(stateKey, PersistentDataType.STRING) ?: return null
        val copied = runCatching { parseBlockData(stateString) }.getOrNull() ?: return null

        if (relativeDirection(player)) {
            val copiedFacing = pdc.get(facingKey, PersistentDataType.STRING)
                ?.let { runCatching { BlockFace.valueOf(it) }.getOrNull() }
            if (copiedFacing != null) {
                val rotation = rotationBetween(copiedFacing, horizontalFacing(player.facing))
                if (rotation != StructureRotation.NONE) copied.rotate(rotation)
            }
        }
        return copied
    }

    private fun giveOrSelect(player: Player, item: ItemStack, targetSlot: Int) {
        val inventory = player.inventory
        val existingSlot = (0..35).firstOrNull { inventory.getItem(it)?.isSimilar(item) == true } ?: -1
        if (existingSlot != -1) {
            if (existingSlot in 0..8) {
                inventory.heldItemSlot = existingSlot
            } else {
                val displaced = inventory.getItem(targetSlot)
                inventory.setItem(targetSlot, inventory.getItem(existingSlot))
                inventory.setItem(existingSlot, displaced)
                inventory.heldItemSlot = targetSlot
            }
            return
        }
        if (player.gameMode == GameMode.CREATIVE) {
            val current = inventory.getItem(targetSlot)
            if (current == null || current.type.isAir) {
                inventory.setItem(targetSlot, item)
                inventory.heldItemSlot = targetSlot
                return
            }
            val emptyHotbar = (0..8).firstOrNull { inventory.getItem(it)?.type?.isAir != false }
            if (emptyHotbar != null) {
                inventory.setItem(emptyHotbar, item)
                inventory.heldItemSlot = emptyHotbar
                return
            }
            val emptyMain = (9..35).firstOrNull { inventory.getItem(it)?.type?.isAir != false }
            if (emptyMain != null) {
                inventory.setItem(emptyMain, current)
                inventory.setItem(targetSlot, item)
                inventory.heldItemSlot = targetSlot
            }
        }
    }

    private fun applyPlacedData(event: BlockPlaceEvent, copied: BlockData) {
        val placed = event.blockPlaced
        if (copied is Slab && (placed.blockData as? Slab)?.type == Slab.Type.DOUBLE && copied.type != Slab.Type.DOUBLE) {
            return
        }
        if (event is BlockMultiPlaceEvent) {
            if (copied is Bed) {
                val otherState = event.replacedBlockStates.firstOrNull { it.block != placed }
                val targetHead = placed.getRelative(copied.facing)
                val foot = (copied.clone() as Bed).apply { part = Bed.Part.FOOT }
                val head = (copied.clone() as Bed).apply { part = Bed.Part.HEAD }
                if (otherState != null && otherState.block == targetHead) {
                    placed.setBlockData(foot, false)
                    targetHead.setBlockData(head, false)
                } else if (otherState != null && targetHead.y in targetHead.world.minHeight until targetHead.world.maxHeight &&
                    targetHead.isReplaceable) {
                    otherState.update(true, false)
                    placed.setBlockData(foot, false)
                    targetHead.setBlockData(head, false)
                }
                return
            }
            if (copied is Bisected && copied !is Stairs && copied !is TrapDoor && copied !is Ageable) {
                val blocks = event.replacedBlockStates.map { it.block }.sortedBy { it.y }
                if (blocks.size == 2) {
                    val bottom = (copied.clone() as Bisected).apply { half = Bisected.Half.BOTTOM }
                    val top = (copied.clone() as Bisected).apply { half = Bisected.Half.TOP }
                    blocks[0].setBlockData(bottom, false)
                    blocks[1].setBlockData(top, false)
                    return
                }
            }
        }
        val itemSnapshot = event.itemInHand.clone()
        placed.setBlockData(copied, false)
        applyPlacedItem(event.player, placed, itemSnapshot)
    }

    private fun applySkullProfile(item: ItemStack, profile: PlayerProfile) {
        item.editMeta(SkullMeta::class.java) { meta ->
            meta.playerProfile = profile
        }
    }

    internal companion object {
        private val clockwise = listOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)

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
