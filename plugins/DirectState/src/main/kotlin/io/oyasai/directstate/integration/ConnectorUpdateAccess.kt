package io.oyasai.directstate.integration

import net.minecraft.core.BlockPos
import net.minecraft.world.level.ScheduledTickAccess
import net.minecraft.world.level.block.FenceBlock
import net.minecraft.world.level.block.IronBarsBlock
import net.minecraft.world.level.block.WallBlock
import net.minecraft.world.level.material.Fluid
import net.minecraft.world.ticks.BlackholeTickAccess
import net.minecraft.world.ticks.LevelTickAccess
import net.minecraft.world.ticks.ScheduledTick
import net.minecraft.world.ticks.TickPriority
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Fence
import org.bukkit.block.data.type.GlassPane
import org.bukkit.block.data.type.Wall
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.block.CraftBlock
import org.bukkit.craftbukkit.block.data.CraftBlockData

/** 更新抑制中に設置された壁・フェンス・板ガラス (鉄格子/銅格子含む) について、 直接隣接する接続対象ブロックだけをバニラの updateShape で1段階だけ再計算する。 */
internal object ConnectorUpdateAccess {
  /** 壁・フェンス・板ガラス/格子か判定する。 */
  fun isConnector(data: BlockData): Boolean {
    if (
        data.javaClass.name.contains("CraftBlockData") ||
            data.javaClass.name.startsWith("org.bukkit.craftbukkit.")
    ) {
      return NmsBridge.isConnector(data)
    }
    return data is Wall || data is Fence || data is GlassPane
  }

  /** 設置ブロックから見た隣接ブロックの updateShape を、tick を予約せずに計算する。 */
  fun updateNeighbor(
      neighbor: Block,
      neighborBase: BlockData,
      directionToPlaced: BlockFace,
      placed: Block,
  ): BlockData? {
    if (!neighbor.world.javaClass.name.contains("CraftWorld")) return null
    return NmsBridge.updateNeighbor(neighbor, neighborBase, directionToPlaced, placed)
  }

  /** NMS参照を遅延ロードし、MockBukkit等の非NMSテスト環境でもConnectorUpdateAccessを読み込めるようにする。 */
  private object NmsBridge {
    private val noOpTicks =
        object : ScheduledTickAccess {
          override fun <T : Any> createTick(
              pos: BlockPos,
              type: T,
              delay: Int,
              priority: TickPriority,
          ): ScheduledTick<T> = ScheduledTick.probe(type, pos)

          override fun <T : Any> createTick(pos: BlockPos, type: T, delay: Int): ScheduledTick<T> =
              ScheduledTick.probe(type, pos)

          override fun getBlockTicks(): LevelTickAccess<net.minecraft.world.level.block.Block> =
              BlackholeTickAccess.emptyLevelList()

          override fun getFluidTicks(): LevelTickAccess<Fluid> =
              BlackholeTickAccess.emptyLevelList()
        }

    fun isConnector(data: BlockData): Boolean {
      val craftData = data as? CraftBlockData ?: return false
      val block = craftData.state.block
      return block is WallBlock || block is FenceBlock || block is IronBarsBlock
    }

    fun updateNeighbor(
        neighbor: Block,
        neighborBase: BlockData,
        directionToPlaced: BlockFace,
        placed: Block,
    ): BlockData? {
      val craftWorld = neighbor.world as? CraftWorld ?: return null
      val neighborData = neighborBase as? CraftBlockData ?: return null
      val placedData = placed.blockData as? CraftBlockData ?: return null
      val neighborState = neighborData.state
      val placedState = placedData.state
      val neighborBlock = neighborState.block
      val placedBlock = placedState.block
      if (!canAffect(placedBlock, neighborBlock)) return null
      if (directionToPlaced == BlockFace.DOWN) return null
      if (directionToPlaced == BlockFace.UP && neighborBlock !is WallBlock) return null
      val direction = CraftBlock.blockFaceToNotch(directionToPlaced) ?: return null
      val level = craftWorld.handle
      val neighborPos = BlockPos(neighbor.x, neighbor.y, neighbor.z)
      val placedPos = BlockPos(placed.x, placed.y, placed.z)
      val updated =
          neighborState.updateShape(
              level,
              noOpTicks,
              neighborPos,
              direction,
              placedPos,
              placedState,
              level.random,
          )
      return CraftBlockData.createData(updated)
    }

    /** バニラで相互に接続し得るペアだけを更新対象にし、無関係な壁の高さ等を崩さない。 */
    private fun canAffect(
        placed: net.minecraft.world.level.block.Block,
        neighbor: net.minecraft.world.level.block.Block,
    ): Boolean =
        when (placed) {
          is WallBlock -> neighbor is WallBlock || neighbor is IronBarsBlock
          is IronBarsBlock -> neighbor is IronBarsBlock || neighbor is WallBlock
          is FenceBlock -> neighbor is FenceBlock
          else -> false
        }
  }
}
