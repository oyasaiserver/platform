package io.oyasai.directstate.integration

import net.minecraft.core.BlockPos
import net.minecraft.util.ProblemReporter
import net.minecraft.world.item.BlockItem
import net.minecraft.world.level.chunk.LevelChunk
import net.minecraft.world.level.levelgen.structure.BoundingBox
import net.minecraft.world.level.storage.TagValueOutput
import net.minecraft.world.ticks.LevelChunkTicks
import net.minecraft.world.ticks.SavedTick
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.TileState
import org.bukkit.block.data.BlockData
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.block.data.CraftBlockData
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin
import org.slf4j.LoggerFactory

/** ブロック本体を描画するBlockEntityを切り替える。 */
internal object BlockEntityAccess {
  private val logger = LoggerFactory.getLogger(BlockEntityAccess::class.java)

  private data class Pending(val data: BlockData, val present: Boolean)

  private val pending = linkedMapOf<Block, Pending>()

  /** バニラの Ctrl+Pick Block と同じ経路で BlockEntity データとコンポーネントをアイテムへコピーする。 */
  fun copyToItem(block: Block, item: ItemStack): ItemStack? {
    val level = (block.world as CraftWorld).handle
    val position = BlockPos(block.x, block.y, block.z)
    val state = level.getBlockState(position)
    if (!state.hasBlockEntity()) return null
    val entity =
        level.getChunkAt(position).getBlockEntity(position, LevelChunk.EntityCreationType.CHECK)
            ?: return null
    val stack = CraftItemStack.asNMSCopy(item)
    ProblemReporter.ScopedCollector(entity.problemPath(), logger).use { reporter ->
      val output = TagValueOutput.createWithContext(reporter, level.registryAccess())
      entity.saveCustomOnly(output)
      entity.removeComponentsFromTag(output)
      BlockItem.setBlockEntityData(stack, entity.type, output)
      stack.applyComponents(entity.collectComponents())
    }
    return CraftItemStack.asBukkitCopy(stack)
  }

  /** 配置アイテムの保存データとコンポーネントを、バニラと同じ権限確認で引き継ぐ。 */
  fun applyItem(player: Player, block: Block, item: ItemStack) {
    if (!item.hasItemMeta() || block.state !is TileState) return
    val level = (block.world as CraftWorld).handle
    val position = BlockPos(block.x, block.y, block.z)
    val stack = CraftItemStack.asNMSCopy(item)
    BlockItem.updateCustomBlockEntityTag(level, (player as CraftPlayer).handle, position, stack)
    val entity =
        level.getBlockEntity(position)
            ?: error("Placed block entity is missing at ${block.location}")
    entity.applyComponentsFromItemStack(stack)
    entity.setChanged()
    // クライアント予測と異なるブロック種別へ切り替わった場合、ACK処理でBlockEntityが再生成されるため、
    // ACK送信後(2tick後)にBlockEntityデータを再送する。
    val plugin = JavaPlugin.getProvidingPlugin(BlockEntityAccess::class.java)
    if (plugin.isEnabled) {
      val expectedState = entity.blockState
      plugin.server.scheduler.runTaskLater(
          plugin,
          Runnable {
            if (
                !player.isOnline ||
                    player.world != block.world ||
                    !block.world.isChunkLoaded(block.x shr 4, block.z shr 4)
            )
                return@Runnable
            val current = level.getBlockEntity(position) ?: return@Runnable
            if (current.blockState != expectedState) return@Runnable
            current.updatePacket?.let { player.handle.connection.send(it) }
          },
          2L,
      )
    }
  }

  fun hasBody(block: Block): Boolean {
    pending[block]
        ?.takeIf { it.data.asString == block.blockData.asString }
        ?.let {
          return it.present
        }
    return block.chunk.getTileEntities(false).any {
      it.x == block.x && it.y == block.y && it.z == block.z
    }
  }

  fun setBody(block: Block, data: BlockData, present: Boolean) {
    writeBody(block, data, present)
    val plugin = JavaPlugin.getProvidingPlugin(BlockEntityAccess::class.java)
    if (!plugin.isEnabled) {
      pending.remove(block)
      block.world.refreshChunk(block.x shr 4, block.z shr 4)
      return
    }
    val schedule = pending.isEmpty()
    pending[block] = Pending(data.clone(), present)
    // 後続の（どのプラグインかは不明）イベントリスナーや差分送信が本体を再生成することがあるっぽい。次tickに確定することで逃がす
    if (schedule) plugin.server.scheduler.runTaskLater(plugin, Runnable { flush() }, 1L)
  }

  fun flush() {
    val changes = pending.toMap()
    pending.clear()
    val chunks = linkedSetOf<org.bukkit.Chunk>()
    for ((block, change) in changes) {
      if (
          !block.world.isChunkLoaded(block.x shr 4, block.z shr 4) ||
              block.blockData.asString != change.data.asString
      )
          continue
      writeBody(block, change.data, change.present)
      chunks += block.chunk
    }
    // 同じチャンクの変更をすべて確定してから再送
    chunks.forEach { it.world.refreshChunk(it.x, it.z) }
  }

  /** この座標に予約されたブロックtick（特有の定期実行処理とか）を、実行待ち分も含めて除去する。 */
  fun clearScheduledTicks(block: Block) {
    val level = (block.world as CraftWorld).handle
    level.blockTicks.clearArea(BoundingBox(BlockPos(block.x, block.y, block.z)))
  }

  fun clearFluidTicks(block: Block) {
    val level = (block.world as CraftWorld).handle
    level.fluidTicks.clearArea(BoundingBox(BlockPos(block.x, block.y, block.z)))
  }

  /** 固定操作が消す予約tickも、残り時間を含めて保存する。 */
  fun scheduledTicks(block: Block): List<SavedTick<net.minecraft.world.level.block.Block>> {
    val level = (block.world as CraftWorld).handle
    val position = BlockPos(block.x, block.y, block.z)
    val ticks =
        level.getChunk(block.x shr 4, block.z shr 4).blockTicks
            as LevelChunkTicks<net.minecraft.world.level.block.Block>
    return ticks.all.filter { it.pos() == position }.map { it.toSavedTick(level.gameTime) }.toList()
  }

  fun restoreScheduledTicks(
      block: Block,
      ticks: List<SavedTick<net.minecraft.world.level.block.Block>>,
  ) {
    val level = (block.world as CraftWorld).handle
    clearScheduledTicks(block)
    ticks.forEach { level.blockTicks.schedule(it.unpack(level.gameTime, level.nextSubTickCount())) }
  }

  private fun writeBody(block: Block, data: BlockData, present: Boolean) {
    val level = (block.world as CraftWorld).handle
    val chunk = level.getChunk(block.x shr 4, block.z shr 4)
    val position = BlockPos(block.x, block.y, block.z)
    // BukkitのsetBlockData/physics=falseでは本体が再生成されてしまう。
    // FAWEはチャンクを書き換えて、完成したチャンクを送るっぽい。
    chunk.setBlockState(position, (data as CraftBlockData).state, 0)
    if (present) {
      level.getBlockEntity(position)
    } else {
      chunk.removeBlockEntity(position)
      if (block.type == Material.CREAKING_HEART) {
        clearScheduledTicks(block)
      }
    }
    chunk.markUnsaved()
  }
}
