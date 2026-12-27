package com.baakun.dynamicprofile.profile.playerTitle

import com.baakun.dynamicprofile.util.JsonUtils
import com.google.gson.JsonSyntaxException
import com.google.gson.reflect.TypeToken
import java.nio.file.Path
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class TitleCatalogTest {
  private val catalog = object : TypeToken<MutableMap<Int, Title>>() {}.type
  private val first = UUID.fromString("4483385c-fe9a-47ec-ac05-3f88380cc9d5")
  private val second = UUID.fromString("a3f479ce-fb75-4d2c-943d-08509ad2e07a")

  @Test
  fun saveAndReopenPreservesSparseIdsOrderedOwnersAndMultilineDescriptions(@TempDir dir: Path) {
    val file = dir.resolve("profile/Titles.json").toFile()
    val titles =
        mutableMapOf(
            0 to Title(0, "新入り", createdAt = 0L, description = mutableListOf()),
            57 to
                Title(
                    57,
                    "森🌲の守り手",
                    mutableListOf(second, first),
                    10,
                    1_800_000_000_000L,
                    mutableListOf("一行目\n二行目", "引用符\"と <装飾>"),
                ),
        )
    JsonUtils.toJsonFile(file, titles, catalog)
    val loaded = JsonUtils.fromJsonFile<MutableMap<Int, Title>>(file, catalog)
    assertEquals(titles, loaded)
    loaded.getValue(57).owners.remove(first)
    loaded.getValue(57).description.clear()
    assertEquals(titles, JsonUtils.fromJsonFile<MutableMap<Int, Title>>(file, catalog))
  }

  @Test
  fun loadingAnExistingCatalogKeepsNumericKeysAndIgnoresUnknownMetadata(@TempDir dir: Path) {
    val file = dir.resolve("Titles.json").toFile()
    file.writeText(
        """{"7":{"id":7,"title":"青","owners":["$first"],"rarity":3,"createdAt":5,"description":["水"],"future":true}}"""
    )
    val loaded = JsonUtils.fromJsonFile<MutableMap<Int, Title>>(file, catalog)
    assertEquals(Title(7, "青", mutableListOf(first), 3, 5, mutableListOf("水")), loaded.getValue(7))
  }

  @Test
  fun replacingACatalogDoesNotRetainDeletedTitles(@TempDir dir: Path) {
    val file = dir.resolve("Titles.json").toFile()
    JsonUtils.toJsonFile(file, mapOf(42 to Title(42, "廃止", mutableListOf(first))), catalog)
    JsonUtils.toJsonFile(file, emptyMap<Int, Title>(), catalog)
    assertTrue(JsonUtils.fromJsonFile<MutableMap<Int, Title>>(file, catalog).isEmpty())
  }

  @Test
  fun invalidOwnerAndTruncatedCatalogDoNotRewriteTheSource(@TempDir dir: Path) {
    val file = dir.resolve("Titles.json").toFile()
    for (input in
        listOf("""{"5":{"id":5,"owners":["not-a-uuid"]}}""", """{"2":{"id":2,"owners":[""")) {
      file.writeText(input)
      assertFailsWith<JsonSyntaxException> {
        JsonUtils.fromJsonFile<MutableMap<Int, Title>>(file, catalog)
      }
      assertEquals(input, file.readText())
    }
  }

  @Test
  fun ownerAndTitleListsAlwaysHaveOnePageAndReserveTheNavigationRows() {
    assertEquals(1, TitleGui.calculateTotalPages(0))
    for (page in 1..10) {
      val lastSlot = page * 36
      assertEquals(page, TitleGui.calculateTotalPages(lastSlot - 1))
      assertEquals(page, TitleGui.calculateTotalPages(lastSlot))
      assertEquals(page + 1, TitleGui.calculateTotalPages(lastSlot + 1))
    }
  }
}
