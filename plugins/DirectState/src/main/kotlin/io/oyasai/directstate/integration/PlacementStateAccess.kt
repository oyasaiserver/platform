package io.oyasai.directstate.integration

import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.component.DataComponents
import net.minecraft.world.InteractionHand
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.block.WallHangingSignBlock
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.block.CraftBlock
import org.bukkit.craftbukkit.block.data.CraftBlockData
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BlockDataMeta

/** 置換先ブロックの「通常設置時」の向き・上下状態と、アイテム側 BlockState タグを解決する。 */
internal object PlacementStateAccess {
  private class ReplacingBlockPlaceContext(
      player: net.minecraft.world.entity.player.Player,
      hand: InteractionHand,
      item: net.minecraft.world.item.ItemStack,
      hitResult: BlockHitResult,
  ) : BlockPlaceContext(player, hand, item, hitResult) {
    init {
      replaceClicked = true
    }
  }

  /** プレイヤーの視線・クリック面・クリック位置からバニラ設置時の BlockData を求める。 */
  fun stateForPlacement(
      player: Player,
      block: Block,
      hitFace: BlockFace,
      hitPosition: Vec3,
      target: Material,
      item: ItemStack,
  ): BlockData? {
    val craftPlayer = player as? CraftPlayer ?: return null
    val nmsItem = CraftItemStack.asNMSCopy(item)
    val nmsBlock = (target.createBlockData() as? CraftBlockData)?.state?.block ?: return null
    val hitResult =
        BlockHitResult(
            hitPosition,
            CraftBlock.blockFaceToNotch(hitFace) ?: Direction.UP,
            BlockPos(block.x, block.y, block.z),
            false,
        )
    val context =
        ReplacingBlockPlaceContext(
            craftPlayer.handle,
            InteractionHand.MAIN_HAND,
            nmsItem,
            hitResult,
        )
    val placed = nmsBlock.getStateForPlacement(context) ?: return null
    return CraftBlockData.createData(placed)
  }

  /** アイテムにバニラ BLOCK_STATE コンポーネントまたは BlockDataMeta が付いているか。 */
  fun hasItemBlockState(item: ItemStack): Boolean {
    if (!item.hasItemMeta()) return false
    val nmsItem = CraftItemStack.asNMSCopy(item)
    if (nmsItem.get(DataComponents.BLOCK_STATE) != null) return true
    return (item.itemMeta as? BlockDataMeta)?.hasBlockData() == true
  }

  /** アイテムに付与されたバニラ BLOCK_STATE コンポーネントを BlockData へ上書き適用する。 */
  fun applyItemBlockState(data: BlockData, item: ItemStack): BlockData {
    if (!item.hasItemMeta()) return data
    val nmsItem = CraftItemStack.asNMSCopy(item)
    val blockStateProps = nmsItem.get(DataComponents.BLOCK_STATE)
    if (blockStateProps != null) {
      val craftData = data as? CraftBlockData ?: return data
      val updated = blockStateProps.apply(craftData.state)
      return CraftBlockData.createData(updated)
    }
    val meta = item.itemMeta as? BlockDataMeta
    if (meta != null && meta.hasBlockData()) {
      val itemData = meta.getBlockData(data.material)
      if (itemData.material == data.material) return itemData
    }
    return data
  }

  /**
   * 壁吊り看板のバニラ設置可否を判定する。 WallHangingSignBlockはcanSurviveを上書きしないため、BlockData.isSupportedだけでは
   * フェンスやガラス側面への設置失敗を検知できない。
   */
  fun canPlaceWallHangingSign(data: BlockData, target: Block): Boolean? {
    val craftData = data as? CraftBlockData ?: return null
    val craftWorld = target.world as? CraftWorld ?: return null
    val wallSign = craftData.state.block as? WallHangingSignBlock ?: return null
    val pos = BlockPos(target.x, target.y, target.z)
    return wallSign.canPlace(craftData.state, craftWorld.handle, pos) &&
        craftData.state.canSurvive(craftWorld.handle, pos)
  }
}
