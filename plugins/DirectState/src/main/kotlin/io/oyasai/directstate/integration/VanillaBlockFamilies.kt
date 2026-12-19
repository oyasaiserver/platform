package io.oyasai.directstate.integration

import net.minecraft.data.BlockFamilies
import org.bukkit.craftbukkit.block.CraftBlockType

/**
 * バニラ内部の BlockFamilies を Bukkit Material 名へ変換して提供する。
 * ボタン・感圧板・模様入り・ひび割れ・磨き系などのバリアント解決に使う。
 */
internal object VanillaBlockFamilies {
    /** ブロック名 -> (ベースブロック名, バリアント種別名) の対応表を返す。 */
    fun collect(): Map<String, Pair<String, String>> = buildMap {
        BlockFamilies.getAllFamilies().forEach { family ->
            val baseName = CraftBlockType.minecraftToBukkit(family.baseBlock).name
            putIfAbsent(baseName, baseName to "full")
            family.variants.forEach { (variant, block) ->
                val variantName = CraftBlockType.minecraftToBukkit(block).name
                putIfAbsent(variantName, baseName to variant.name.lowercase())
            }
        }
    }
}
