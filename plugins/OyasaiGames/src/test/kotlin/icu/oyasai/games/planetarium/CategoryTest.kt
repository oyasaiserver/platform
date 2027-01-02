package icu.oyasai.games.planetarium

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class CategoryTest {
  @Test
  fun `ID と演出から分類し、まだ同梱していない演目にも対応する`() {
    val bundled = TestCourses.library.all.associate { it.id to it.category }
    assertEquals(Category.SKY, bundled["main"])
    assertEquals(Category.SPACE, bundled["gargantua"])
    assertEquals(Category.SOLAR, bundled["comet_tails"])
    for (id in listOf("tonight", "winter", "oyasai_sky")) assertEquals(Category.RELAX, bundled[id])
    val defaults =
        mapOf(
            Category.SOLAR to
                "saturn_shadow jupiter_moons mars_and_moon ice_giants mercury_day venus_clouds pluto_charon inside_rings abyss_to_europa giant_impact solar_heart halley_2000 rocket_orbit voyager_record",
            Category.SPACE to "gravity_waves relativistic_flight trappist_harmony ringworld_sky",
            Category.SKY to "total_eclipse guest_star_1054 cretaceous_sky south_pole_magellan",
        )
    for ((category, ids) in defaults) for (id in ids.split(' ')) {
      assertEquals(category, Category.defaultFor(id, null, false, false), id)
      assertEquals(category, Category.defaultFor("custom", id, false, false), id)
    }
  }

  @Test
  fun `YAML の指定が優先し、未知のカテゴリはその演目だけエラーになる`(@TempDir folder: File) {
    File(folder, "saturn_shadow.yml").writeText("base: main\ncategory: space")
    File(folder, "own.yml").writeText("base: main\nplayers: true")
    File(folder, "bad.yml").writeText("base: main\ncategory: sola")
    val library = TestCourses.library(folder)
    val problem = library.load().single()
    assertTrue("bad.yml" in problem && "category" in problem && "sola" in problem)
    val byId = library.all.associateBy { it.id }
    assertEquals(Category.SPACE, byId.getValue("saturn_shadow").category)
    assertEquals(Category.RELAX, byId.getValue("own").category)
    assertNull(byId["bad"])
  }

  @Test
  fun `絞り込んでも表示と選択が一致し、タブで先頭ページに戻る`() {
    val all =
        List(66) { i ->
          Course.parse(
              "c$i",
              mapOf(
                  "title" to "空$i",
                  "icon" to "CLOCK",
                  "minutes" to 2,
                  "sky" to listOf(mapOf("at" to 0, "hour" to 1, "latitude" to 35)),
                  "category" to if (i % 3 == 0) "solar" else "sky",
              ),
          )
        }
    val size = Panel.size(all.size)
    assertTrue(size <= 54)
    assertEquals(5, Panel.tabs.size)
    assertTrue(Panel.tabs.keys.all { it in 0..8 })
    val menu = Panel.Menu(all)
    for ((slot, category) in Panel.tabs) {
      var current = assertNotNull(menu.navigate(slot))
      val expected = all.filter { category == null || it.category == category }
      val seen = mutableListOf<Course>()
      for (page in 0 until Panel.pages(expected.size)) {
        assertEquals(page, current.page)
        assertEquals(category, current.category)
        val used =
            Panel.tabs.keys +
                current.seriesSlot +
                Panel.tools(all.size) +
                current.items.keys +
                current.arrows.keys
        assertEquals(
            Panel.tabs.size +
                1 +
                Panel.tools(all.size).size +
                current.items.size +
                current.arrows.size,
            used.size,
        )
        assertTrue(used.all { it in 0 until size })
        assertTrue(current.arrows.keys.all { it in size - 9 until size })
        assertEquals(0, current.navigate(0)?.page)
        assertNull(current.navigate(0)?.category)
        assertEquals(0, current.navigate(slot)?.page)
        seen += current.items.toSortedMap().values
        if (page > 0) assertEquals(page - 1, current.navigate(size - 9)?.page)
        if (page + 1 < Panel.pages(expected.size))
            current = assertNotNull(current.navigate(size - 7))
      }
      assertEquals(expected, seen)
      assertNull(current.navigate(size - 7))
    }
  }
}
