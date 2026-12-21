package io.oyasai.directstate.edit.replace

import io.oyasai.directstate.edit.shape.ShapeFamilies

/** 既知の単一ブロック形状のみ: ブロックエンティティや複数パーツのブロックは含めない。 */
internal class TypeReplacement(
    private val blockNames: Set<String>,
    private val vanillaFamilies: Map<String, Pair<String, String>> = emptyMap(),
) {
  /** familyは材質の系統、kindはstairsやslabなどの形を表す。 */
  private data class Variant(val family: String, val kind: String)

  private val families = ShapeFamilies(blockNames)

  /** ブロック名からstairsやslabなどの形だけを取り出す。 */
  fun kind(name: String): String? = variant(name)?.kind

  /** ブロック名を、材質系統と形の組へ分解する。置換対象外ならnull。 */
  private fun variant(name: String): Variant? {
    val brushable = brushableVariant(name)
    if (brushable != null) return brushable
    val colour = colourVariant(name)
    if (colour != null) return colour
    val wood = woodVariant(name)
    if (wood != null) return wood
    val kind =
        when {
          name.endsWith("_STAIRS") -> "stairs"
          name.endsWith("_SLAB") -> "slab"
          name.endsWith("_WALL") -> "wall"
          name.endsWith("_FENCE_GATE") -> "gate"
          name.endsWith("_FENCE") -> "fence"
          name == "GLASS_PANE" || name.endsWith("_STAINED_GLASS_PANE") -> "pane"
          name.endsWith("_TRAPDOOR") -> "trapdoor"
          name == "GLASS" || name.endsWith("_STAINED_GLASS") -> "full"
          families.find(name)?.full == name -> "full"
          else -> return vanillaVariant(name)
        }
    return Variant(familyFromShape(name), kind)
  }

  /** バニラ BlockFamilies 経由でボタン・感圧板・模様入り等のバリアントを解決する。 */
  private fun vanillaVariant(name: String): Variant? {
    val (baseName, rawKind) = vanillaFamilies[name] ?: return null
    val kind =
        when (rawKind) {
          "custom_fence" -> "fence"
          "custom_fence_gate" -> "gate"
          else -> rawKind
        }
    val family =
        woodVariant(baseName)?.family
            ?: colourVariant(baseName)?.family
            ?: familyFromShape(baseName)
    return Variant(family, kind)
  }

  /** 二つのブロックが同じ形なら、状態をそのまま引き継げると判定する。 */
  fun compatible(source: String, target: String): Boolean {
    val sourceKind = kind(source)?.let(::baseShapeKind) ?: return false
    return sourceKind == kind(target)?.let(::baseShapeKind)
  }

  private fun baseShapeKind(kind: String): String =
      when (kind) {
        "wool_slab",
        "concrete_slab" -> "slab"
        "wool_stairs",
        "concrete_stairs" -> "stairs"
        else -> kind
      }

  /** 登録済みブロック名（またはクッション）から、置換に使う材質系統を取り出す。 */
  private fun family(name: String): String? {
    if (name !in blockNames && !isCushion(name)) return null
    return variant(name)?.family
  }

  /** 形付きブロック名から、対応するフルブロックの名前を材質系統として探す。 */
  private fun familyFromShape(name: String): String {
    val knownFamily = families.find(name)
    if (knownFamily != null) return knownFamily.full
    // FENCE_GATEはFENCEより長いため、先に判定する。
    val kind = if (name.endsWith("_FENCE_GATE")) "gate" else kindBySuffix(name)
    val stem =
        when (kind) {
          "stairs" -> name.removeSuffix("_STAIRS")
          "slab" -> name.removeSuffix("_SLAB")
          "wall" -> name.removeSuffix("_WALL")
          "fence" -> name.removeSuffix("_FENCE")
          "gate" -> name.removeSuffix("_FENCE_GATE")
          "trapdoor" -> name.removeSuffix("_TRAPDOOR")
          "pane" -> name.removeSuffix("_PANE")
          else -> name
        }
    for (candidate in listOf(stem, "${stem}_PLANKS", "${stem}_BLOCK", "${stem}S", "${stem}_SLAB")) {
      val family = families.find(candidate)
      if (family != null) return family.full
    }
    return stem
  }

  /** 名前の末尾から、一般的なブロック形状を判定する。 */
  private fun kindBySuffix(name: String) =
      when {
        name.endsWith("_STAIRS") -> "stairs"
        name.endsWith("_SLAB") -> "slab"
        name.endsWith("_WALL") -> "wall"
        name.endsWith("_FENCE_GATE") -> "gate"
        name.endsWith("_FENCE") -> "fence"
        name.endsWith("_TRAPDOOR") -> "trapdoor"
        name.endsWith("_PANE") -> "pane"
        else -> "full"
      }

  /** 色違いブロックを、色の系統とglass・wool・concrete・candleなどの形へ分ける。 */
  private fun colourVariant(name: String): Variant? {
    val uncoloured =
        when (name) {
          "GLASS" -> Variant("colour:clear_glass", "glass")
          "GLASS_PANE" -> Variant("colour:clear_glass", "pane")
          "CANDLE" -> Variant("colour:uncolored_candle", "candle")
          "CANDLE_CAKE" -> Variant("colour:uncolored_candle_cake", "candle_cake")
          "TERRACOTTA" -> Variant("colour:uncolored_terracotta", "terracotta")
          "SHULKER_BOX" -> Variant("colour:uncolored_shulker_box", "shulker_box")
          else -> null
        }
    if (uncoloured != null) return uncoloured
    for ((suffix, kind) in colourSuffixes) {
      if (name.endsWith(suffix)) {
        val colour = name.removeSuffix(suffix)
        if (colour in DYE_COLORS) return Variant("colour:$colour", kind)
      }
    }
    return null
  }

  /** 砂・砂利と怪しげな亜種を、同じ材質系統として扱う。 */
  private fun brushableVariant(name: String): Variant? =
      when (name) {
        "SAND",
        "GRAVEL",
        "SUSPICIOUS_SAND",
        "SUSPICIOUS_GRAVEL" -> Variant("brushable:sand_gravel", "full")
        else -> null
      }

  /** 木材名を、樹種とsign・door・logなどの形へ分ける。 */
  private fun woodVariant(name: String): Variant? {
    if (name == "BAMBOO_BLOCK" || name == "STRIPPED_BAMBOO_BLOCK") {
      if ("BAMBOO_PLANKS" !in blockNames) return null
      val kind = if (name.startsWith("STRIPPED_")) "stripped_log" else "log"
      return Variant("wood:BAMBOO_PLANKS", kind)
    }
    val suffixes =
        listOf(
            "_WALL_HANGING_SIGN" to "wall_hanging_sign",
            "_HANGING_SIGN" to "hanging_sign",
            "_WALL_SIGN" to "wall_sign",
            "_SIGN" to "sign",
            "_FENCE_GATE" to "gate",
            "_TRAPDOOR" to "trapdoor",
            "_STAIRS" to "stairs",
            "_FENCE" to "fence",
            "_DOOR" to "door",
            "_SLAB" to "slab",
            "_SHELF" to "shelf",
            "_PLANKS" to "full",
            "_LOG" to "log",
            "_WOOD" to "wood",
            "_STEM" to "log",
            "_HYPHAE" to "wood",
        )
    for ((suffix, kind) in suffixes) {
      if (name.endsWith(suffix)) {
        // STRIPPEDが形の違いになるのは、原木と木だけ。看板などでは樹種名の一部として除く。
        val stripped = name.startsWith("STRIPPED_") && kind in setOf("log", "wood")
        val raw = name.removeSuffix(suffix).removePrefix("STRIPPED_")
        val base = "${raw}_PLANKS"
        if (base !in blockNames) return null
        return Variant("wood:$base", if (stripped) "stripped_$kind" else kind)
      }
    }
    return null
  }

  /** サンプルしたブロックは材質ファミリーだけを提供し、編集対象ブロックが形状を提供する。 */
  fun resolve(source: String, sampled: String): String? {
    val shape = kind(source) ?: return null
    val selectedFamily = family(sampled) ?: return null
    if (kind(sampled) == shape && selectedFamily == family(source)) return sampled
    blockNames
        .firstOrNull { kind(it) == shape && family(it) == selectedFamily }
        ?.let {
          return it
        }
    val fallbackKinds = fallbackShapeKinds(shape, kind(sampled))
    for (fallback in fallbackKinds) {
      blockNames
          .firstOrNull { kind(it) == fallback && family(it) == selectedFamily }
          ?.let {
            return it
          }
    }
    return null
  }

  private fun fallbackShapeKinds(sourceKind: String, sampledKind: String?): List<String> =
      when (baseShapeKind(sourceKind)) {
        "slab" ->
            when (sampledKind) {
              "wool",
              "carpet",
              "bed",
              "wool_slab",
              "wool_stairs" -> listOf("wool_slab", "slab", "concrete_slab")
              "concrete",
              "concrete_powder",
              "concrete_slab",
              "concrete_stairs" -> listOf("concrete_slab", "slab", "wool_slab")
              else -> listOf("slab", "concrete_slab", "wool_slab")
            }
        "stairs" ->
            when (sampledKind) {
              "wool",
              "carpet",
              "bed",
              "wool_slab",
              "wool_stairs" -> listOf("wool_stairs", "stairs", "concrete_stairs")
              "concrete",
              "concrete_powder",
              "concrete_slab",
              "concrete_stairs" -> listOf("concrete_stairs", "stairs", "wool_stairs")
              else -> listOf("stairs", "concrete_stairs", "wool_stairs")
            }
        else -> emptyList()
      }

  /** 壁、フェンス、板ガラスは接続を持つ互換バリアントである。 */
  fun resolveCompatible(source: String, sampled: String): String? {
    val sameShape = resolve(source, sampled)
    if (sameShape != null) return sameShape
    val sourceKind = kind(source) ?: return null
    val selectedFamily = family(sampled) ?: return null
    val compatibleKinds =
        when (sourceKind) {
          "wall" -> setOf("fence", "pane")
          "fence" -> setOf("wall", "pane")
          "pane" -> setOf("wall", "fence")
          else -> return null
        }
    return blockNames.firstOrNull { kind(it) in compatibleKinds && family(it) == selectedFamily }
  }

  companion object {
    val DYE_COLORS: Set<String> =
        setOf(
            "WHITE",
            "ORANGE",
            "MAGENTA",
            "LIGHT_BLUE",
            "YELLOW",
            "LIME",
            "PINK",
            "GRAY",
            "LIGHT_GRAY",
            "CYAN",
            "PURPLE",
            "BLUE",
            "BROWN",
            "GREEN",
            "RED",
            "BLACK",
        )

    /** 判定順は長い接尾辞（_STAINED_GLASS_PANE 等）を先にする。 */
    private val colourSuffixes: List<Pair<String, String>> =
        listOf(
            "_STAINED_GLASS_PANE" to "pane",
            "_STAINED_GLASS" to "glass",
            "_GLAZED_TERRACOTTA" to "glazed_terracotta",
            "_TERRACOTTA" to "terracotta",
            "_CONCRETE_POWDER" to "concrete_powder",
            "_CONCRETE_STAIRS" to "concrete_stairs",
            "_CONCRETE_SLAB" to "concrete_slab",
            "_CONCRETE" to "concrete",
            "_WOOL_STAIRS" to "wool_stairs",
            "_WOOL_SLAB" to "wool_slab",
            "_WOOL" to "wool",
            "_CARPET" to "carpet",
            "_BED" to "bed",
            "_CANDLE_CAKE" to "candle_cake",
            "_CANDLE" to "candle",
            "_SHULKER_BOX" to "shulker_box",
            "_WALL_BANNER" to "wall_banner",
            "_BANNER" to "banner",
            "_CUSHION" to "cushion",
        )

    fun isCushion(materialName: String): Boolean =
        materialName.endsWith("_CUSHION") && materialName.removeSuffix("_CUSHION") in DYE_COLORS

    /** クッション置換に使う染料色名を返す。 [allowAnyColourBlock] が false の場合は `<COLOR>_CUSHION` のみを対象にする。 */
    fun dyeColorName(materialName: String, allowAnyColourBlock: Boolean): String? {
      if (materialName.endsWith("_CUSHION")) {
        return materialName.removeSuffix("_CUSHION").takeIf { it in DYE_COLORS }
      }
      if (!allowAnyColourBlock) return null
      for ((suffix, _) in colourSuffixes) {
        if (materialName.endsWith(suffix)) {
          return materialName.removeSuffix(suffix).takeIf { it in DYE_COLORS }
        }
      }
      return null
    }

    /** 受理したすべてのプロパティを保持し、未対応のプロパティは対象側の既定値に任せる。 */
    fun transfer(source: String, target: String, accepts: (String) -> Boolean): String {
      val retained = mutableListOf<String>()
      for (property in propertiesOf(source)) {
        val candidate = "$target[${(retained + property).joinToString(",")}]"
        if (accepts(candidate)) retained += property
      }
      return if (retained.isEmpty()) target else "$target[${retained.joinToString(",")}]"
    }

    /**
     * base（通常設置時などの初期状態）をベースに、source の受理可能なプロパティだけを上書きする。 source に無いプロパティ（フルブロック→階段時の facing 等）は
     * base の値を維持する。
     */
    fun merge(source: String, base: String, accepts: (String) -> Boolean): String {
      val target = base.substringBefore('[')
      val merged = linkedMapOf<String, String>()
      for (property in propertiesOf(base)) {
        val parts = property.split('=', limit = 2)
        if (parts.size == 2) merged[parts[0]] = parts[1]
      }
      for (property in propertiesOf(source)) {
        val parts = property.split('=', limit = 2)
        if (parts.size != 2) continue
        val trial = LinkedHashMap(merged).apply { put(parts[0], parts[1]) }
        val candidate = "$target[${trial.entries.joinToString(",") { "${it.key}=${it.value}" }}]"
        if (accepts(candidate)) merged[parts[0]] = parts[1]
      }
      return if (merged.isEmpty()) target
      else "$target[${merged.entries.joinToString(",") { "${it.key}=${it.value}" }}]"
    }

    /** 接続状態の表現が違う壁・フェンス・板ガラスのプロパティを変換してから引き継ぐ。 */
    fun transferCompatible(
        source: String,
        target: String,
        sourceKind: String?,
        targetKind: String?,
        accepts: (String) -> Boolean,
    ): String {
      if (sourceKind == targetKind) return transfer(source, target, accepts)
      val converted = mutableListOf<String>()
      val horizontalFaces = setOf("north", "east", "south", "west")
      val booleanConnectionKinds = setOf("fence", "pane")
      for (property in propertiesOf(source)) {
        val parts = property.split('=', limit = 2)
        if (parts.size != 2) continue
        val name = parts[0]
        val value = parts[1]
        val convertedProperty =
            when {
              sourceKind == "wall" &&
                  targetKind in booleanConnectionKinds &&
                  name in horizontalFaces -> "$name=${value != "none"}"
              sourceKind in booleanConnectionKinds &&
                  targetKind == "wall" &&
                  name in horizontalFaces -> "$name=${if (value == "true") "low" else "none"}"
              sourceKind == "wall" && targetKind in booleanConnectionKinds && name == "up" -> null
              else -> property
            }
        if (convertedProperty != null) converted += convertedProperty
      }
      val convertedState =
          if (converted.isEmpty()) "source" else "source[${converted.joinToString(",")}]"
      return transfer(convertedState, target, accepts)
    }

    /** `minecraft:block[property=value]` からproperty部分だけを取り出す。 */
    private fun propertiesOf(blockData: String): List<String> =
        blockData.substringAfter('[', "").substringBefore(']').split(',').filter { it.isNotEmpty() }
  }
}
