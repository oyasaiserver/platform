package icu.oyasai.citiesskymine.tree

internal enum class Habit(
    val height: IntRange,
    val spreadFrom: Double,
    val spreadTo: Double,
) {
  SPREADING(20..28, .53, .635),
  TIERS(23..29, .45, .53),
  SPIRE(24..30, .29, .36),
}

/** 候補を繰り返し並べることで、よく使うブロックの重みを表す。 */
internal enum class TreeSpecies(
    val id: String,
    val label: String,
    val habit: Habit,
    val bark: List<String>,
    val wood: String,
    val leaves: List<String>,
    val scatter: List<String>,
) {
  BROADLEAF(
      "broadleaf",
      "広葉樹",
      Habit.SPREADING,
      Palette.WARM,
      "spruce",
      listOf("oak", "oak", "birch"),
      Palette.GREEN,
  ),
  PINE(
      "pine",
      "針葉樹",
      Habit.TIERS,
      Palette.COOL,
      "dark_oak",
      listOf("spruce"),
      listOf("spruce_sapling", "spruce_sapling", "fern", "fern", "short_grass"),
  ),
  WHITE(
      "white",
      "白花の木",
      Habit.SPREADING,
      Palette.WARM,
      "spruce",
      listOf("birch"),
      Palette.weighted(
          "azure_bluet" to 30,
          "oxeye_daisy" to 25,
          "lily_of_the_valley" to 25,
          "white_tulip" to 12,
      ),
  ),
  PINK(
      "pink",
      "ピンク花の木",
      Habit.SPREADING,
      Palette.WARM,
      "spruce",
      listOf("cherry", "cherry", "flowering_azalea"),
      Palette.weighted(
          "pink_tulip" to 5,
          "allium" to 6,
          "cactus_flower" to 8,
          "cherry_sapling" to 1,
      ),
  ),
  AUTUMN(
      "autumn",
      "紅葉",
      Habit.SPREADING,
      Palette.WARM,
      "spruce",
      listOf("red_poplar", "orange_poplar", "yellow_poplar"),
      Palette.weighted("short_dry_grass" to 4, "poppy" to 1, "dandelion" to 1),
  ),
  POPLAR(
      "poplar",
      "ポプラ",
      Habit.SPIRE,
      Palette.COOL,
      "spruce",
      listOf("birch", "birch", "oak"),
      Palette.GREEN,
  );

  companion object {
    fun find(raw: String): TreeSpecies? = entries.find { it.id.equals(raw, ignoreCase = true) }
  }
}

private object Palette {
  val WARM = listOf("granite", "mud_brick")
  val COOL = listOf("andesite", "tuff", "mud_brick")
  val GREEN = listOf("fern", "fern", "short_grass", "big_dripleaf", "oak_sapling")

  fun weighted(vararg entries: Pair<String, Int>): List<String> =
      entries.flatMap { (block, weight) ->
        List(weight) { block }
      }
}
