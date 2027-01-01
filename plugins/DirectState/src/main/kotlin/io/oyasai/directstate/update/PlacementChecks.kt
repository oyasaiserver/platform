package io.oyasai.directstate.update

import org.bukkit.GameMode
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.entity.Vehicle
import org.bukkit.plugin.java.JavaPlugin

/** 高さ・読込チャンク・ワールド境界・スポーン保護の内側か確認する。 */
internal fun withinPlacementBounds(plugin: JavaPlugin, player: Player, block: Block): Boolean {
  val world = block.world
  if (
      block.y !in world.minHeight until world.maxHeight ||
          !world.isChunkLoaded(block.x shr 4, block.z shr 4) ||
          !world.worldBorder.isInside(block.location.add(0.5, 0.5, 0.5))
  )
      return false
  // 合成イベントでサーバー自身のスポーン保護確認を迂回してはならない。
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
    )
        return false
  }
  return true
}

/** 配置後の当たり判定が、観戦者以外の生物・乗り物と重なるか調べる。 */
internal fun collidesWithEntity(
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
