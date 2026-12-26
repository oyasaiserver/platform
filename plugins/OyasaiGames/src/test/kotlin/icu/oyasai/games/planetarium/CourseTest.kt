package icu.oyasai.games.planetarium

import java.io.File
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.Material
import org.junit.jupiter.api.io.TempDir

/** 同梱のコースだけを読んだもの。 */
object TestCourses {
  val library = library(File("does-not-exist"))

  fun library(folder: File) =
      CourseLibrary(folder, Logger.getAnonymousLogger().apply { useParentHandlers = false }) {
            Material.getMaterial(it) != null
          }
          .also { it.load() }
}

class CourseTest {
  @TempDir lateinit var folder: File

  /** [text] を x.yml に書いて読み、出た問題を返す。 */
  private fun problems(text: String): List<String> {
    File(folder, "x.yml").writeText(text)
    val library = TestCourses.library(folder)
    assertEquals(CourseLibrary.BUNDLED, library.all.map { it.id } - "x", "ほかのコースは残る")
    return library.load()
  }

  @Test
  fun `同梱のコースはすべて読める`() {
    assertEquals(emptyList(), TestCourses.library.load())
    assertEquals(CourseLibrary.BUNDLED, TestCourses.library.all.map { it.id })
  }

  @Test
  fun `ファイルを置けばコースが増え、同じIDなら置き換わる`() {
    File(folder, "cross.yml")
        .writeText(
            """
            title: 南十字星
            icon: COMPASS
            order: 5
            minutes: 1
            sky:
              - { at: 0, hour: 12.6, latitude: -35 }
            """
                .trimIndent()
        )
    File(folder, "short.yml").writeText("base: main\ntitle: 倍速\nspeed: 2")
    File(folder, "winter.yml").writeText("enabled: false")
    val library = TestCourses.library(folder)
    assertEquals(emptyList(), library.load())
    assertEquals(listOf("cross", "main", "short", "summer", "tonight"), library.all.map { it.id })
    val short = library.all[2]
    assertEquals(listOf("倍速", "約5分"), listOf(short.title, short.length))
    assertEquals(11, short.captions.size)
  }

  @Test
  fun `書き間違いは場所を添えて知らせ、ほかのコースは使える`() {
    fun check(expected: String, change: (String) -> String) {
      val found = problems(change(CourseLibrary.bundled("main")))
      assertTrue(found.singleOrNull().orEmpty().contains(expected), "$expected: $found")
    }
    check("figures の1番目: 星座「オリオソ座」はありません") { it.replace("オリオン座], from", "オリオソ座], from") }
    check("guides の1番目: 星「シリウズ」はありません") {
      it.replace("[シリウス, プロキオン, ベテルギウス]", "[シリウズ, プロキオン]")
    }
    check("知らない項目です: minuts") { it.replace("minutes:", "minuts: 1\nminutes:") }
    check("sky の2番目 の hour がありません") { it.replace("hour: 0.9, ", "") }
    check("sky は at の小さい順") { it.replace("at: 1.2,", "at: 2.2,") }
    check("from は to より小さく") { it.replace("from: 2.4, to: 4.3", "from: 4.4, to: 4.3") }
    check("{date} と {time}") { it.replace("text: 北の空}", "text: \"{time}\"}") }
    check("icon「CLOCKK」") { it.replace("CLOCK", "CLOCKK") }
    check("base「none」を読めません") { "base: none" }
    check("も base を使っています") { "base: short" }
    check("x.yml") { "title: [" }
  }

  @Test
  fun `操作パネルは本数に合わせて並べる`() {
    assertEquals(listOf(11, 13, 15), Panel.slots(3))
    assertEquals(listOf(9, 11, 13, 15, 17), Panel.slots(5))
    assertEquals(27, Panel.size(0))
    for (n in 1..CourseLibrary.MAX) {
      val slots = Panel.slots(n)
      assertEquals(n, slots.toSet().size)
      assertTrue(slots.all { it in 9 until Panel.size(n) - 9 }, "$n")
    }
    assertEquals(45, Panel.size(CourseLibrary.MAX))
  }
}
