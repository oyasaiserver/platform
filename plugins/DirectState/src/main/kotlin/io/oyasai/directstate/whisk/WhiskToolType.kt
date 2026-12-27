package io.oyasai.directstate.whisk

import org.bukkit.Material

// 操作モード
internal enum class WhiskToolType(
    val displayName: String,
    val description: String,
    val icon: Material,
) {
  MOVE("移動", "選択範囲を移動", Material.PISTON),
  CLONE("複製", "選択範囲を連続複製", Material.SLIME_BLOCK),
  STACK("スタック", "選択範囲を連続配置", Material.BRICKS),
  SMEAR("スメア", "選択範囲を方向へ引き伸ばし", Material.HONEY_BLOCK),
  EXTRUDE("押し出し", "クリック面を押し出し・削り取り", Material.STICKY_PISTON),
  SCALE("スケール", "選択範囲の建築を拡大・縮小", Material.SPYGLASS);

  fun next(): WhiskToolType = entries[(ordinal + 1) % entries.size]

  fun nextQuick(quickTools: Set<WhiskToolType>): WhiskToolType? {
    val ordered = entries.filter { it in quickTools }
    if (ordered.isEmpty()) return null
    val index = ordered.indexOf(this)
    if (index >= 0) {
      return ordered[(index + 1) % ordered.size]
    }
    return ordered.firstOrNull { it.ordinal > ordinal } ?: ordered.first()
  }

  companion object {
    val DEFAULT_QUICK_TOOLS: Set<WhiskToolType> = setOf(MOVE, CLONE, STACK)
    const val DEFAULT_QUICK_TOOLS_SERIALIZED: String = "MOVE,CLONE,STACK"

    fun parse(raw: String?): WhiskToolType? = raw?.let { value ->
      entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }

    fun parseQuickTools(raw: String?): Set<WhiskToolType> {
      if (raw == null) return DEFAULT_QUICK_TOOLS
      if (raw.isBlank()) return emptySet()
      return raw.split(',').mapNotNull { parse(it.trim()) }.toSet()
    }

    fun serializeQuickTools(tools: Set<WhiskToolType>): String =
        entries.filter { it in tools }.joinToString(",") { it.name }
  }
}
