package io.oyasai.directstate.edit.replace

import io.oyasai.directstate.edit.BlockEdit
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Bed
import org.bukkit.block.data.type.Door
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector

/** 素材置換の候補決定とBlockData変換をまとめる。 イベント層と材質ファミリー計算の間に置き、BukkitのBlock操作をTypeReplacementへ漏らさない。 */
internal class BlockReplacement(
    private val types: TypeReplacement,
    private val placementStateProvider:
        ((Player, Block, BlockFace, Vector, Material, ItemStack) -> BlockData?)? =
        null,
    private val itemStateApplier: ((BlockData, ItemStack, Player) -> BlockData)? = null,
    private val copiedStateProvider: ((ItemStack, Player) -> BlockData?)? = null,
    private val copiedBodyPresentProvider: ((ItemStack) -> Boolean?)? = null,
) {
  /** 置換時の通常設置向き・アイテム状態解決に使うコンテキスト。 */
  data class PlacementContext(
      val player: Player,
      val hitFace: BlockFace,
      val hitPosition: Vector,
      val item: ItemStack,
  )

  /** changesは適用するブロック群、targetは画面に表示する最終材質。 */
  data class Plan(val changes: List<BlockEdit>, val target: Material)

  /** 通常Replaceへのフォールバックを含め、実際に適用できる変更一式を作る。 */
  fun plan(
      block: Block,
      sampled: Material,
      mode: TypeReplaceMode,
      placement: PlacementContext? = null,
  ): Plan? {
    val copied = placement?.let { copiedStateProvider?.invoke(it.item, it.player) }
    if (copied != null) {
      val bodyPresent = copiedBodyPresentProvider?.invoke(placement.item)
      if (copied.asString == block.blockData.asString && bodyPresent == null) return null
      return Plan(listOf(BlockEdit(block, copied, bodyPresent)), copied.material)
    }

    // variantNameは、手持ち材質を対象ブロックと同じ形へ変換できた場合だけ値を持つ。
    val variantName =
        when (mode) {
          TypeReplaceMode.OFF -> null
          TypeReplaceMode.STRICT -> types.resolve(block.type.name, sampled.name)
          TypeReplaceMode.COMPATIBLE -> types.resolveCompatible(block.type.name, sampled.name)
        }
    val matchingVariant = variantName?.let(Material::matchMaterial)?.takeIf { it.isBlock }
    if (matchingVariant == null && !sampled.isBlock) return null
    val target = matchingVariant ?: sampled
    val appliedMode = if (matchingVariant == null) TypeReplaceMode.OFF else mode

    val primaryData =
        if (matchingVariant == null && placement != null) {
          convertWithPlacement(block, target, placement)
        } else {
          if (block.type == target) return null
          convert(block.blockData, target, appliedMode)
        }
    if (primaryData.asString == block.blockData.asString) return null

    return Plan(listOf(BlockEdit(block, primaryData)), target)
  }

  /**
   * 通常置換（または Type Replace 非該当時のフォールバック）として、
   * 1) 通常設置時の向き・形状 2) 元ブロックの共通プロパティ 3) アイテム側 BlockState タグ の順に合成する。
   */
  private fun convertWithPlacement(
      block: Block,
      target: Material,
      placement: PlacementContext,
  ): BlockData {
    val base =
        placementStateProvider?.invoke(
            placement.player,
            block,
            placement.hitFace,
            placement.hitPosition,
            target,
            placement.item,
        ) ?: target.createBlockData()
    val mergedString =
        TypeReplacement.merge(block.blockData.asString, base.asString, ::acceptsState)
    var converted = Bukkit.createBlockData(mergedString)
    if (
        target.name in setOf("PUMPKIN_STEM", "MELON_STEM") &&
            converted is org.bukkit.block.data.Ageable
    ) {
      converted.age = converted.maximumAge
    }
    if (itemStateApplier != null) {
      converted = itemStateApplier.invoke(converted, placement.item, placement.player)
    }
    return converted
  }

  private fun acceptsState(state: String): Boolean {
    return try {
      Bukkit.createBlockData(state)
      true
    } catch (_: IllegalArgumentException) {
      false
    }
  }

  /** 元ブロックの受理可能な状態だけを、新しい材質へ引き継ぐ。 */
  fun convert(
      source: BlockData,
      target: Material,
      mode: TypeReplaceMode = TypeReplaceMode.STRICT,
  ): BlockData {
    val state =
        if (mode == TypeReplaceMode.COMPATIBLE) {
          TypeReplacement.transferCompatible(
              source.asString,
              target.key.toString(),
              types.kind(source.material.name),
              types.kind(target.name),
              ::acceptsState,
          )
        } else {
          TypeReplacement.transfer(source.asString, target.key.toString(), ::acceptsState)
        }
    val converted = Bukkit.createBlockData(state)
    if (
        target.name in setOf("PUMPKIN_STEM", "MELON_STEM") &&
            converted is org.bukkit.block.data.Ageable
    ) {
      converted.age = converted.maximumAge
    }
    return converted
  }

  /** ドアやベッドの、同時に変更すべきもう片方。正しい組でなければ返さない。 */
  fun counterpart(block: Block): Block? {
    val data = block.blockData
    val other =
        when (data) {
          is Door ->
              block.getRelative(
                  if (data.half == Bisected.Half.BOTTOM) BlockFace.UP else BlockFace.DOWN
              )
          is Bed ->
              block.getRelative(
                  if (data.part == Bed.Part.FOOT) data.facing else data.facing.oppositeFace
              )
          else -> return null
        }
    val otherData = other.blockData
    val isOtherHalf =
        when {
          data is Door && otherData is Door ->
              otherData.material == data.material &&
                  otherData.half != data.half &&
                  otherData.facing == data.facing &&
                  otherData.hinge == data.hinge
          data is Bed && otherData is Bed -> otherData.part != data.part
          else -> false
        }
    return if (isOtherHalf) other else null
  }
}
