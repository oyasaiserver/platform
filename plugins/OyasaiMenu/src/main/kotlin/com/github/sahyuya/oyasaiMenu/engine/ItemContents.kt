package com.github.sahyuya.oyasaiMenu.engine

import io.papermc.paper.block.TileStateInventoryHolder
import io.papermc.paper.datacomponent.DataComponentTypes
import org.bukkit.block.BlockState
import org.bukkit.block.BrushableBlock
import org.bukkit.block.Campfire
import org.bukkit.block.EntityBlockStorage
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BlockStateMeta
import org.bukkit.inventory.meta.BundleMeta
import org.bukkit.inventory.meta.CrossbowMeta
import org.bukkit.loot.Lootable

/** 売ると一緒に失われる中身 (アイテム、未開封の戦利品、ハチ) を持っているか。 */
internal fun ItemStack.hasContents(): Boolean {
  // 書見台などではコンポーネントの中身がブロック状態に反映されない場合がある。
  if (
      hasItemMeta() &&
          (hasData(DataComponentTypes.CONTAINER_LOOT) ||
              getData(DataComponentTypes.CONTAINER)?.contents()?.any { it.isPresent() } == true)
  )
      return true
  return when (val meta = itemMeta) {
    is BundleMeta -> meta.hasItems()
    is CrossbowMeta -> meta.hasChargedProjectiles()
    is BlockStateMeta -> meta.hasBlockState() && meta.blockState.hasContents()
    else -> false
  }
}

private fun BlockState.hasContents(): Boolean {
  if (this is Lootable && hasLootTable()) return true
  return when (this) {
    is TileStateInventoryHolder -> snapshotInventory.contents.any { it.isPresent() }
    is Campfire -> (0 until size).any { getItem(it).isPresent() }
    is BrushableBlock -> item.isPresent()
    is EntityBlockStorage<*> -> entityCount > 0
    else -> false
  }
}

private fun ItemStack?.isPresent() = this != null && !isEmpty
