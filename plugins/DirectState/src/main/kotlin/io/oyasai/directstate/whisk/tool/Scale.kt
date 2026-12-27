package io.oyasai.directstate.whisk.tool

import io.oyasai.directstate.whisk.preview.BlockSnapshot
import io.oyasai.directstate.whisk.selection.BlockOffset
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.block.data.BlockData
import org.bukkit.util.BlockVector

// スケール時の固定基準点
internal enum class ScaleAnchor(val displayName: String) {
  BOTTOM_CENTER("底面"),
  CENTER("中心"),
  MIN_CORNER("角");

  fun next(): ScaleAnchor = entries[(ordinal + 1) % entries.size]
}

// 各軸の拡大縮小倍率
internal data class ScaleFactors(
    val x: Double,
    val y: Double,
    val z: Double,
) {
  val isIdentity: Boolean
    get() = abs(x - 1.0) < 1e-6 && abs(y - 1.0) < 1e-6 && abs(z - 1.0) < 1e-6

  val isUniform: Boolean
    get() = abs(x - y) < 1e-6 && abs(y - z) < 1e-6

  fun adjusted(delta: Double, axisMode: Boolean, lookDirection: BlockOffset): ScaleFactors =
      if (!axisMode) {
        ScaleFactors(clamp(x + delta), clamp(y + delta), clamp(z + delta))
      } else {
        when {
          lookDirection.x != 0 -> copy(x = clamp(x + delta))
          lookDirection.y != 0 -> copy(y = clamp(y + delta))
          else -> copy(z = clamp(z + delta))
        }
      }

  companion object {
    const val MIN_SCALE = 0.25
    const val MAX_SCALE = 8.0
    const val SMALL_STEP = 0.25
    const val BIG_STEP = 1.0
    val ONE = ScaleFactors(1.0, 1.0, 1.0)

    fun clamp(value: Double): Double {
      val quantized = (value * 4.0).roundToInt() / 4.0
      return quantized.coerceIn(MIN_SCALE, MAX_SCALE)
    }
  }
}

// スケール後の原点とサイズ
internal data class ScaleBounds(
    val originX: Int,
    val originY: Int,
    val originZ: Int,
    val sizeX: Int,
    val sizeY: Int,
    val sizeZ: Int,
) {
  val volume: Long
    get() = sizeX.toLong() * sizeY.toLong() * sizeZ.toLong()
}

// スケール（範囲内の建築を拡大・縮小する）の計算
internal object Scale {
  fun computeBounds(
      originX: Int,
      originY: Int,
      originZ: Int,
      sourceSizeX: Int,
      sourceSizeY: Int,
      sourceSizeZ: Int,
      scale: ScaleFactors,
      anchor: ScaleAnchor,
  ): ScaleBounds {
    val targetSizeX = maxOf(1, (sourceSizeX * scale.x).roundToInt())
    val targetSizeY = maxOf(1, (sourceSizeY * scale.y).roundToInt())
    val targetSizeZ = maxOf(1, (sourceSizeZ * scale.z).roundToInt())

    val targetOriginX: Int
    val targetOriginY: Int
    val targetOriginZ: Int
    when (anchor) {
      ScaleAnchor.BOTTOM_CENTER -> {
        targetOriginX = originX + Math.floorDiv(sourceSizeX - targetSizeX, 2)
        targetOriginY = originY
        targetOriginZ = originZ + Math.floorDiv(sourceSizeZ - targetSizeZ, 2)
      }
      ScaleAnchor.CENTER -> {
        targetOriginX = originX + Math.floorDiv(sourceSizeX - targetSizeX, 2)
        targetOriginY = originY + Math.floorDiv(sourceSizeY - targetSizeY, 2)
        targetOriginZ = originZ + Math.floorDiv(sourceSizeZ - targetSizeZ, 2)
      }
      ScaleAnchor.MIN_CORNER -> {
        targetOriginX = originX
        targetOriginY = originY
        targetOriginZ = originZ
      }
    }
    return ScaleBounds(
        targetOriginX,
        targetOriginY,
        targetOriginZ,
        targetSizeX,
        targetSizeY,
        targetSizeZ,
    )
  }

  // クリックしたブロックの位置に届く倍率を計算する
  fun computeSnapFactors(
      snapshot: BlockSnapshot,
      target: BlockVector,
      anchor: ScaleAnchor,
      axisMode: Boolean,
      lookDirection: BlockOffset,
      current: ScaleFactors,
  ): ScaleFactors {
    val centeredX = anchor != ScaleAnchor.MIN_CORNER
    val centeredY = anchor == ScaleAnchor.CENTER
    val centeredZ = anchor != ScaleAnchor.MIN_CORNER

    val selectedAxisScale =
        when {
          lookDirection.x != 0 ->
              computeAxisRatio(target.blockX, snapshot.originX, snapshot.sizeX, centeredX)
          lookDirection.y != 0 ->
              computeAxisRatio(target.blockY, snapshot.originY, snapshot.sizeY, centeredY)
          else -> computeAxisRatio(target.blockZ, snapshot.originZ, snapshot.sizeZ, centeredZ)
        }
    if (!axisMode) {
      return ScaleFactors(selectedAxisScale, selectedAxisScale, selectedAxisScale)
    }
    return when {
      lookDirection.x != 0 -> current.copy(x = selectedAxisScale)
      lookDirection.y != 0 -> current.copy(y = selectedAxisScale)
      else -> current.copy(z = selectedAxisScale)
    }
  }

  private fun computeAxisRatio(
      targetCoord: Int,
      origin: Int,
      size: Int,
      centered: Boolean,
  ): Double {
    val desiredSize =
        if (centered) {
          val center = origin + size * 0.5
          maxOf(1.0, abs(targetCoord + 0.5 - center) * 2.0)
        } else {
          maxOf(1.0, (targetCoord - origin + 1).toDouble())
        }
    return ScaleFactors.clamp(desiredSize / maxOf(1, size))
  }

  // 縮小時の 1 ボクセルの代表ブロックを決定する（プレビューと FAWE 適用で一致させるため共通化）
  inline fun <T> sampleDownscaledVoxel(
      targetX: Int,
      targetY: Int,
      targetZ: Int,
      targetSizeX: Int,
      targetSizeY: Int,
      targetSizeZ: Int,
      sourceSizeX: Int,
      sourceSizeY: Int,
      sourceSizeZ: Int,
      getSource: (sourceX: Int, sourceY: Int, sourceZ: Int) -> T,
      isAir: (T) -> Boolean,
      airValue: T,
  ): T {
    val startX =
        floor(targetX.toDouble() * sourceSizeX / targetSizeX).toInt().coerceIn(0, sourceSizeX - 1)
    val endX =
        maxOf(
            startX + 1,
            ceil((targetX + 1).toDouble() * sourceSizeX / targetSizeX)
                .toInt()
                .coerceAtMost(sourceSizeX),
        )
    val startY =
        floor(targetY.toDouble() * sourceSizeY / targetSizeY).toInt().coerceIn(0, sourceSizeY - 1)
    val endY =
        maxOf(
            startY + 1,
            ceil((targetY + 1).toDouble() * sourceSizeY / targetSizeY)
                .toInt()
                .coerceAtMost(sourceSizeY),
        )
    val startZ =
        floor(targetZ.toDouble() * sourceSizeZ / targetSizeZ).toInt().coerceIn(0, sourceSizeZ - 1)
    val endZ =
        maxOf(
            startZ + 1,
            ceil((targetZ + 1).toDouble() * sourceSizeZ / targetSizeZ)
                .toInt()
                .coerceAtMost(sourceSizeZ),
        )

    val totalCells = (endX - startX) * (endY - startY) * (endZ - startZ)
    if (totalCells <= 1) {
      return getSource(startX, startY, startZ)
    }

    var nonAirCount = 0
    var bestValue: T = airValue
    var bestCount = 0
    val counts = HashMap<T, Int>(minOf(totalCells, 16))
    for (sourceY in startY until endY) {
      for (sourceZ in startZ until endZ) {
        for (sourceX in startX until endX) {
          val value = getSource(sourceX, sourceY, sourceZ)
          if (isAir(value)) continue
          nonAirCount++
          val nextCount = (counts[value] ?: 0) + 1
          counts[value] = nextCount
          if (nextCount > bestCount) {
            bestCount = nextCount
            bestValue = value
          }
        }
      }
    }
    // 1 ブロック厚の壁・柱を縮小しても穴が開かないよう、25% 以上が非空気なら最頻ブロックを残す
    return if (nonAirCount > 0 && nonAirCount * 4 >= totalCells) bestValue else airValue
  }

  // プレビュー用の拡大縮小後スナップショットを組み立てる
  fun buildPreviewSnapshot(
      snapshot: BlockSnapshot,
      scale: ScaleFactors,
      anchor: ScaleAnchor,
      maxVolume: Long,
  ): BlockSnapshot? {
    if (snapshot.isHugeSampled) return null
    val bounds =
        computeBounds(
            snapshot.originX,
            snapshot.originY,
            snapshot.originZ,
            snapshot.sizeX,
            snapshot.sizeY,
            snapshot.sizeZ,
            scale,
            anchor,
        )
    if (bounds.volume <= 0 || bounds.volume > maxVolume) return null

    val totalVoxels = bounds.volume.toInt()
    val airData = Bukkit.createBlockData(Material.AIR)
    val blocks = Array<BlockData>(totalVoxels) { airData }
    val blockEntities = arrayOfNulls<Any>(totalVoxels)
    val isUpscaleOnly =
        bounds.sizeX >= snapshot.sizeX &&
            bounds.sizeY >= snapshot.sizeY &&
            bounds.sizeZ >= snapshot.sizeZ

    for (targetY in 0 until bounds.sizeY) {
      for (targetZ in 0 until bounds.sizeZ) {
        for (targetX in 0 until bounds.sizeX) {
          val index = (targetY * bounds.sizeZ + targetZ) * bounds.sizeX + targetX
          if (isUpscaleOnly) {
            val sourceX =
                floor((targetX + 0.5) * snapshot.sizeX / bounds.sizeX)
                    .toInt()
                    .coerceIn(0, snapshot.sizeX - 1)
            val sourceY =
                floor((targetY + 0.5) * snapshot.sizeY / bounds.sizeY)
                    .toInt()
                    .coerceIn(0, snapshot.sizeY - 1)
            val sourceZ =
                floor((targetZ + 0.5) * snapshot.sizeZ / bounds.sizeZ)
                    .toInt()
                    .coerceIn(0, snapshot.sizeZ - 1)
            blocks[index] = snapshot.get(sourceX, sourceY, sourceZ)
            blockEntities[index] = snapshot.getBlockEntity(sourceX, sourceY, sourceZ)
          } else {
            blocks[index] =
                sampleDownscaledVoxel(
                    targetX,
                    targetY,
                    targetZ,
                    bounds.sizeX,
                    bounds.sizeY,
                    bounds.sizeZ,
                    snapshot.sizeX,
                    snapshot.sizeY,
                    snapshot.sizeZ,
                    getSource = { sourceX, sourceY, sourceZ ->
                      snapshot.get(sourceX, sourceY, sourceZ)
                    },
                    isAir = { it.material.isAir },
                    airValue = airData,
                )
          }
        }
      }
    }

    return BlockSnapshot.fromRaw(
        bounds.originX,
        bounds.originY,
        bounds.originZ,
        bounds.sizeX,
        bounds.sizeY,
        bounds.sizeZ,
        blocks,
        blockEntities,
        0,
    )
  }
}
