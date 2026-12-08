package io.oyasai.directstate.edit

import io.papermc.paper.event.player.PlayerPickBlockEvent
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.NamespacedKey
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Ageable
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Bed
import org.bukkit.block.data.type.Skull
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
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.java.JavaPlugin

/** Ctrl+Pick Blockでブロック状態を丸ごとアイテムへ保存し、設置時に再現する。 */
internal class PickBlockCopy(
    plugin: JavaPlugin,
    private val copyEnabled: (Player) -> Boolean,
    private val relativeDirection: (Player) -> Boolean,
    private val parseBlockData: (String) -> BlockData = Bukkit::createBlockData,
) : Listener {
    private val stateKey = NamespacedKey(plugin, "copied_block_state")
    private val facingKey = NamespacedKey(plugin, "copied_player_facing")

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onPickBlock(event: PlayerPickBlockEvent) {
        if (!event.isIncludeData) return
        val player = event.player
        if (!copyEnabled(player)) return
        val item = event.item
        if (item.type.isAir) return
        val blockData = event.block.blockData
        if (blockData is Skull || blockData is WallSkull) return

        val stateString = blockData.asString
        val facing = horizontalFacing(player.facing)
        item.editMeta { meta ->
            meta.setEnchantmentGlintOverride(true)
            meta.persistentDataContainer.set(stateKey, PersistentDataType.STRING, stateString)
            meta.persistentDataContainer.set(facingKey, PersistentDataType.STRING, facing.name)
        }

        event.isCancelled = true
        giveOrSelect(player, item, event.targetSlot)
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onBlockPlace(event: BlockPlaceEvent) {
        if (!event.canBuild()) return
        val pdc = event.itemInHand.itemMeta?.persistentDataContainer ?: return
        val stateString = pdc.get(stateKey, PersistentDataType.STRING) ?: return
        val copied = runCatching { parseBlockData(stateString) }.getOrNull() ?: return

        val player = event.player
        if (relativeDirection(player)) {
            val copiedFacing = pdc.get(facingKey, PersistentDataType.STRING)
                ?.let { runCatching { BlockFace.valueOf(it) }.getOrNull() }
            if (copiedFacing != null) {
                val rotation = rotationBetween(copiedFacing, horizontalFacing(player.facing))
                if (rotation != StructureRotation.NONE) copied.rotate(rotation)
            }
        }

        applyPlacedData(event, copied)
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
            inventory.setItem(targetSlot, item)
            inventory.heldItemSlot = targetSlot
        }
    }

    private fun applyPlacedData(event: BlockPlaceEvent, copied: BlockData) {
        val placed = event.blockPlaced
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
        placed.setBlockData(copied, false)
    }

    internal companion object {
        private val clockwise = listOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)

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
