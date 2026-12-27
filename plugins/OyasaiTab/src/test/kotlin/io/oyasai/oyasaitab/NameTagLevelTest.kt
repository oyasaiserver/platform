package io.oyasai.oyasaitab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.Style
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration

class NameTagLevelTest {
  private data class StyledSegment(val text: String, val style: Style)

  private fun flatten(component: Component, inherited: Style = Style.empty()): List<StyledSegment> {
    val merged = component.style().merge(inherited, Style.Merge.Strategy.IF_ABSENT_ON_TARGET)
    val own =
        if (component is TextComponent && component.content().isNotEmpty()) {
          listOf(StyledSegment(component.content(), merged))
        } else {
          emptyList()
        }
    return own + component.children().flatMap { flatten(it, merged) }
  }

  @Test
  fun formatsSelectedTitleOrFallsBackToLevel() {
    assertEquals("勇者&r", TablistFormatter.dpLevelLegacy("勇者", 42))
    assertEquals("Lv.42", TablistFormatter.dpLevelLegacy(null, 42))

    val template = "&7[%dp_level%&7]&r&a*%luckperms-suffix%&f"
    assertEquals(
        "&7[勇者&r&7]&r&a*&bSuffix&f",
        TablistFormatter.nameTagPrefixLegacy(
            template = template,
            suffix = "&bSuffix",
            level = TablistFormatter.dpLevelLegacy("勇者", 42),
        ),
    )
    assertEquals(
        "&7[Lv.42&7]&r&a*&bSuffix&f",
        TablistFormatter.nameTagPrefixLegacy(
            template = template,
            suffix = "&bSuffix",
            level = TablistFormatter.dpLevelLegacy(null, 42),
        ),
    )
  }

  @Test
  fun keepsClosingBracketAndPlayerNameColorIntactForLegacyColoredTitle() {
    val prefix =
        TablistFormatter.nameTagPrefixLegacy(
            template = "&7[%dp_level%&7]&r&a*%luckperms-suffix%&f",
            suffix = "&bSuffix",
            level = TablistFormatter.dpLevelLegacy("&c&l赤太字称号", 10),
        )
    val segments = flatten(TablistFormatter.legacySerializer.deserialize("${prefix}Steve"))

    val titleSeg = segments.first { it.text == "赤太字称号" }
    assertEquals(NamedTextColor.RED, titleSeg.style.color())
    assertEquals(TextDecoration.State.TRUE, titleSeg.style.decoration(TextDecoration.BOLD))

    val bracketSeg = segments.first { it.text == "]" }
    assertEquals(NamedTextColor.GRAY, bracketSeg.style.color())
    assertNotEquals(TextDecoration.State.TRUE, bracketSeg.style.decoration(TextDecoration.BOLD))

    val starSeg = segments.first { it.text == "*" }
    assertEquals(NamedTextColor.GREEN, starSeg.style.color())
    assertNotEquals(TextDecoration.State.TRUE, starSeg.style.decoration(TextDecoration.BOLD))

    val nameSeg = segments.first { it.text == "Steve" }
    assertEquals(NamedTextColor.WHITE, nameSeg.style.color())
    assertNotEquals(TextDecoration.State.TRUE, nameSeg.style.decoration(TextDecoration.BOLD))
  }

  @Test
  fun keepsClosingBracketAndPlayerNameColorIntactForHexColoredTitle() {
    val prefix =
        TablistFormatter.nameTagPrefixLegacy(
            template = "&7[%dp_level%&7]&r&x&4&0&8&0&2&0*%luckperms-suffix%&f",
            suffix = "&eTag",
            level = TablistFormatter.dpLevelLegacy("&x&F&1&C&4&0&F&l金称号", 99),
        )
    val segments = flatten(TablistFormatter.legacySerializer.deserialize("${prefix}Alex"))

    val titleSeg = segments.first { it.text == "金称号" }
    assertEquals(TextColor.fromHexString("#F1C40F"), titleSeg.style.color())
    assertEquals(TextDecoration.State.TRUE, titleSeg.style.decoration(TextDecoration.BOLD))

    val bracketSeg = segments.first { it.text == "]" }
    assertEquals(NamedTextColor.GRAY, bracketSeg.style.color())
    assertNotEquals(TextDecoration.State.TRUE, bracketSeg.style.decoration(TextDecoration.BOLD))

    val starSeg = segments.first { it.text == "*" }
    assertEquals(TextColor.fromHexString("#408020"), starSeg.style.color())
    assertNotEquals(TextDecoration.State.TRUE, starSeg.style.decoration(TextDecoration.BOLD))

    val nameSeg = segments.first { it.text == "Alex" }
    assertEquals(NamedTextColor.WHITE, nameSeg.style.color())
    assertNotEquals(TextDecoration.State.TRUE, nameSeg.style.decoration(TextDecoration.BOLD))
  }

  @Test
  fun distinguishesSimilarHexTitlesWhenComparingSerializedPrefixes() {
    val template = "&7[%dp_level%&7]&r&a*%luckperms-suffix%&f"
    val first =
        TablistFormatter.nameTagPrefixLegacy(
            template = template,
            suffix = "",
            level = TablistFormatter.dpLevelLegacy("&x&F&F&0&0&0&1称号", 1),
        )
    val second =
        TablistFormatter.nameTagPrefixLegacy(
            template = template,
            suffix = "",
            level = TablistFormatter.dpLevelLegacy("&x&F&F&0&0&0&2称号", 1),
        )
    val serializer = TablistFormatter.legacySerializer
    assertNotEquals(
        serializer.serialize(serializer.deserialize(first)),
        serializer.serialize(serializer.deserialize(second)),
    )
  }

  @Test
  fun isolatesFailureForOnePlayerWithoutStoppingOthers() {
    val errors = mutableListOf<String>()
    val players = listOf("brokenTitle", "brokenBoth", "healthyTitle", "healthyLevel")
    val results = players.map { name ->
      when (name) {
        "brokenTitle" ->
            TablistFormatter.resolveDpLevel(
                titleLookup = { error("title db error") },
                levelLookup = { 15 },
                onError = { errors.add("$name:${it.message}") },
            )
        "brokenBoth" ->
            TablistFormatter.resolveDpLevel(
                titleLookup = { error("title error") },
                levelLookup = { error("level error") },
                onError = { errors.add("$name:${it.message}") },
            )
        "healthyTitle" ->
            TablistFormatter.resolveDpLevel(
                titleLookup = { "&b建築士" },
                levelLookup = { 20 },
                onError = { errors.add("$name:${it.message}") },
            )
        else ->
            TablistFormatter.resolveDpLevel(
                titleLookup = { null },
                levelLookup = { 30 },
                onError = { errors.add("$name:${it.message}") },
            )
      }
    }

    assertEquals(listOf("Lv.15", "Lv.0", "&b建築士&r", "Lv.30"), results)
    assertEquals(3, errors.size)
  }

  @Test
  fun clearsInvalidTitleOnlyOnceAcrossRepeatedUpdates() {
    var selectedTitleId = 999
    var saveCount = 0
    fun simulatedValidatedTitle(): String? {
      if (selectedTitleId == -1) return null
      selectedTitleId = -1
      saveCount++
      return null
    }

    val results =
        (1..5).map {
          TablistFormatter.resolveDpLevel(
              titleLookup = ::simulatedValidatedTitle,
              levelLookup = { 7 },
          )
        }

    assertEquals(List(5) { "Lv.7" }, results)
    assertEquals(1, saveCount)
  }
}
