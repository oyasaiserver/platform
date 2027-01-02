package icu.oyasai.games.planetarium

import java.io.File
import java.nio.ByteBuffer
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.bukkit.Material
import org.junit.jupiter.api.io.TempDir

/** 同梱のコースだけを読んだもの。 */
object TestCourses {
  val library = library(File("does-not-exist"))

  fun library(folder: File) =
      CourseLibrary(
              folder,
              File(folder, "music"),
              Logger.getAnonymousLogger().apply { useParentHandlers = false },
          ) {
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
    File(folder, "fast.yml").writeText("base: main\ntitle: 倍速\nspeed: 2")
    File(folder, "winter.yml").writeText("enabled: false")
    val library = TestCourses.library(folder)
    assertEquals(emptyList(), library.load())
    // order を書かなければ、base の並び順を引き継ぐ
    assertEquals(
        listOf("cross", "fast") + (CourseLibrary.BUNDLED - "winter" - "fast"),
        library.all.map { it.id },
    )
    val fast = library.all[1]
    assertEquals(listOf("倍速", "約1分36秒"), listOf(fast.title, fast.length))
    assertEquals(library.all[2].captions.size, fast.captions.size)
  }

  @Test
  fun `base に自分のIDを書けば、同梱のコースに曲だけを足せる`() {
    File(folder, "main.yml").writeText("base: main\nmusic: 12")
    val library = TestCourses.library(folder)
    assertEquals(emptyList(), library.load())
    assertEquals(CourseLibrary.BUNDLED, library.all.map { it.id })
    val (main, fast) = listOf("main", "fast").map { id -> library.all.first { it.id == id } }
    assertEquals("冬の空と星座の奥行き", main.title)
    assertEquals(
        listOf(Music.Song(12), Music.Score("winter_depth_fast")),
        listOf(main.music, fast.music),
        "速さの違う fast は、自分の曲のまま",
    )
    // 土台のないコースが自分を指すのは書き間違い
    File(folder, "x.yml").writeText("base: x")
    assertTrue("base も" in library.load().single() || "base を" in library.load().single())
  }

  @Test
  fun `書き間違いは場所を添えて知らせ、ほかのコースは使える`() {
    fun check(expected: String, change: (String) -> String) {
      val found = problems(change(CourseLibrary.bundled("main")))
      assertTrue(found.singleOrNull().orEmpty().contains(expected), "$expected: $found")
    }
    check("figures の1番目: 星座「オリオソ座」はありません") { it.replace("[オリオン座]", "[オリオソ座]") }
    check("guides の1番目: 星「シリウズ」はありません") {
      it.replace("[シリウス, プロキオン, ベテルギウス]", "[シリウズ, プロキオン]")
    }
    check("知らない項目です: minuts") { it.replace("minutes:", "minuts: 1\nminutes:") }
    check("sky の2番目 の hour がありません") { it.replace("hour: 4.7, ", "") }
    check("sky は時刻の小さい順") { it.replace("at: 0.4, hour", "at: 2.4, hour") }
    check("from は to より小さく") { it.replace("from: 0.36, to: 2.92", "from: 3, to: 2.92") }
    check("{date} と {time}") { it.replace("text: 冬の大三角}", "text: \"{time}\"}") }
    check("icon「CLOCKK」") { it.replace("CLOCK", "CLOCKK") }
    check("base「none」を読めません") { "base: none" }
    check("も base を使っています") { "base: fast" }
    check("x.yml") { "title: [" }
  }

  @Test
  fun `見せ場の書き間違いも場所を添えて知らせる`() {
    fun check(id: String, expected: String, from: String, to: String) {
      val text = CourseLibrary.bundled(id)
      assertTrue(from in text, "$id: $from")
      val found = problems(text.replaceFirst(from, to))
      assertTrue(found.singleOrNull().orEmpty().contains(expected), "$expected: $found")
    }
    check("main", "travel は時刻の小さい順", "at: 1.24, place", "at: 1.01, place")
    check("main", "travel の1番目 の place は [赤経, 赤緯]", "place: [98, 0]", "place: [98]")
    check(
        "main",
        "travel の1番目: toward か place のどちらか",
        "place: [98, 0]",
        "toward: シリウス, place: [98, 0]",
    )
    check("winter", "meteors の1番目 の per-minute", "per-minute: 3", "per-minute: 0")
    check("lost_and_light", "horizon-distance は時刻の小さい順", "at: 0.93, limit", "at: 0.3, limit")
    check("lost_and_light", "horizon-distance の5番目 の limit", "limit: 9}", "limit: -1}")
    check("lost_and_light", "city-light の1番目 の level", "at: 0, level: 1", "at: 0, level: 2")
    check("trails_and_time", "trails: from は", "from: 0.05, to: 1.09", "from: 1.09, to: 0.05")
    check("trails_and_time", "知らない項目です: too（trails）", "to: 1.09", "to: 1.09, too: 1")
    check("trails_and_time", "の year は", "year: 1000000", "year: 3000000")
    for (wrong in listOf("1.5", "0", "../main", "[calm_sky]")) {
      check("winter", "music は1以上の整数", "music: calm_sky", "music: $wrong")
    }
    check("meteor_storm", "count", "count: 6000", "count: 20000")
    check("meteor_storm", "meteors の1番目 の per-minute は時刻の小さい順", "at: 0.5, count", "at: 0.98, count")
    check("meteor_storm", "streaks の1番目 の to", "to: [28, 24]", "to: [28]")
    check("aurora", "aurora の3番目 の light", "light: 0.34", "light: 3")
    check("aurora", "aurora は時刻の小さい順", "at: 0.45, light", "at: 0.1, light")
    check("star_cluster", "stars", "stars: 2600", "stars: 20000")
    check("star_cluster", "marks の1番目", "text: 球状星団 M13, ", "")
    check("oyasai_sky", "players は true か false", "players: true", "players: 1")
    check("spring_autumn", "galaxies の2番目 の level", "at: 0.82, level: 1", "at: 0.82, level: 2")
  }

  @Test
  fun `曲は ID でも名前でも書け、base からも引き継ぐ`() {
    File(folder, "a.yml")
        .writeText(CourseLibrary.bundled("winter").replace("music: calm_sky", "music: 12"))
    File(folder, "b.yml").writeText("base: a\ntitle: b\nmusic: aurora")
    val library = TestCourses.library(folder)
    assertEquals(emptyList(), library.load())
    val courses = library.all.associateBy { it.id }
    assertEquals(Music.Song(12) to true, courses.getValue("a").let { it.music to it.musicLoop })
    assertEquals(
        Music.Score("aurora") to true,
        courses.getValue("b").let { it.music to it.musicLoop },
    )
  }

  @Test
  fun `同梱のコースにはすべて専用の曲があり、サーバーに置いた同じ名前の曲が優先される`() {
    val bundled = TestCourses.library
    for (c in bundled.all) {
      val name = (c.music as Music.Score).name
      assertEquals("OYMI", assertNotNull(bundled.score(name), name).decodeToString(0, 4))
    }
    val scores = File(folder, "music").apply { mkdirs() }
    File(scores, "aurora.oyasai").writeText("OYMI own")
    File(scores, "new.oyasai").writeText("OYMI new")
    File(scores, "broken.oyasai").writeText("ID3")
    File(folder, "a.yml").writeText("base: winter\nmusic: new")
    val library = TestCourses.library(folder)
    assertEquals(emptyList(), library.load())
    assertEquals("OYMI own", library.score("aurora")?.decodeToString())
    assertEquals("OYMI new", library.score("new")?.decodeToString())
    // 置き直して読み直せば入れ替わり、消せば同梱の曲に戻る
    File(scores, "new.oyasai").writeText("OYMI again")
    File(scores, "aurora.oyasai").delete()
    library.load()
    assertEquals("OYMI again", library.score("new")?.decodeToString())
    assertContentEquals(bundled.score("aurora"), library.score("aurora"))
    // 曲だけが読めなくても、コースは無音で使える
    for ((name, reason) in listOf("none" to "曲がありません", "broken" to "ではありません")) {
      File(folder, "a.yml").writeText("base: winter\nmusic: $name")
      val problem = library.load().single()
      assertTrue(problem.startsWith("$name.oyasai") && reason in problem, problem)
      assertTrue(library.all.any { it.id == "a" })
      assertEquals(null, library.score(name))
    }
  }

  /** 曲の終わりは最後の音符で決まるので、上映より長い曲は途中で切れ、短い輪は拍がずれる。 */
  @Test
  fun `同梱の曲は音域と上映の長さに収まり、無音の場面では鳴らない`() {
    val library = TestCourses.library
    for (c in library.all) {
      val name = (c.music as Music.Score).name
      val data = ByteBuffer.wrap(assertNotNull(library.score(name)))
      data.getInt()
      assertEquals(4, data.getShort().toInt(), name)
      data.getShort()
      val (meta, count, millis) = List(3) { data.getInt() }
      data.position(data.position() + meta)
      assertEquals(9 * count, data.remaining(), name)
      val heard = ArrayList<Int>()
      var last = 0
      repeat(count) {
        val at = data.getInt()
        data.get()
        val (cents, volume, pan) =
            Triple(data.getShort().toInt(), data.get().toInt(), data.get().toInt())
        assertTrue(at >= last && cents in 0..2400 && volume in 0..100 && pan in -100..100, name)
        last = at
        if (volume > 0) heard += at
      }
      if (c.musicLoop) assertTrue(last in millis - 50..millis, "$name $last/$millis")
      else assertTrue(millis == c.seconds * 1000 && last < millis, "$name $last/$millis")
      val silence =
          when (name) {
            "lost_and_light" -> 54_000 until 59_950
            "trails_and_time" -> 62_500 until 65_950
            "meteor_storm" -> 122_000 until 127_700
            else -> continue
          }
      assertTrue(heard.none { it in silence }, name)
    }
  }

  @Test
  fun `1ページに収まらない本数を足しても、コースは外れず並び順どおりに残る`() {
    val added = List(30) { "own%02d".format(it) }
    for (id in added) File(folder, "$id.yml").writeText("base: winter\ntitle: $id\norder: 95")
    val library = TestCourses.library(folder)
    assertEquals(emptyList(), library.load())
    // order が同じなら ID の順。ring_occultation（94）と saturn_shadow（96）の間に入る
    val (before, after) =
        CourseLibrary.BUNDLED.partition {
          it !in setOf("saturn_shadow", "jupiter_moons", "relativistic_flight", "trappist_harmony")
        }
    assertEquals(before + added + after, library.all.map { it.id })
    assertEquals(3, Panel.pages(library.all.size))
  }

  /** ページ分けをする前の、コースを置く場所の求め方。21本までは、ここから変えない。 */
  private fun single(courses: Int) =
      (0 until courses).chunked(7).flatMapIndexed { row, line ->
        val gap = if (line.size <= 5) 2 else 1
        line.indices.map { 9 * (row + 1) + 4 - (line.size - 1) * gap / 2 + it * gap }
      }

  @Test
  fun `21本までは1ページのままで、並びも大きさも変わらない`() {
    assertEquals(listOf(11, 13, 15), Panel.slots(3))
    assertEquals(listOf(9, 11, 13, 15, 17), Panel.slots(5))
    assertEquals(27, Panel.size(0))
    for (n in 0..21) {
      assertEquals(1, Panel.pages(n), "$n")
      assertEquals(single(n).zip(0 until n).toMap(), Panel.choices(n, 0), "$n")
      assertEquals(9 * (2 + maxOf(1, (n + 6) / 7)), Panel.size(n), "$n")
      assertEquals(emptyMap(), Panel.turns(n, 0), "$n 切り替えボタンは出さない")
    }
    assertEquals(45, Panel.size(21))
  }

  @Test
  fun `22本からはページが分かれ、どのスロットも1本ずつのコースに対応する`() {
    for ((n, pages) in listOf(21 to 1, 22 to 2, 42 to 2, 43 to 3)) {
      assertEquals(pages, Panel.pages(n), "$n")
      assertEquals(45, Panel.size(n), "$n")
      val all = (0 until pages).map { Panel.choices(n, it) }
      // 全ページを続けて読むと、抜けも重なりもなく、一覧と同じ順に並ぶ
      assertEquals((0 until n).toList(), all.flatMap { it.toSortedMap().values }, "$n")
      for ((page, choices) in all.withIndex()) {
        val expected = if (page < pages - 1) 21 else n - 21 * (pages - 1)
        assertEquals(single(expected), choices.keys.toList(), "$n $page")
        assertTrue(choices.keys.all { it in 9 until 36 }, "$n $page")
      }
    }
    // 2ページ目の先頭は22本目、3ページ目の先頭は43本目
    assertEquals(mapOf(13 to 21), Panel.choices(22, 1))
    assertEquals(21, Panel.choices(42, 1).getValue(10))
    assertEquals(mapOf(13 to 42), Panel.choices(43, 2))
  }

  @Test
  fun `切り替えボタンは行ける向きにだけ出て、ほかのボタンと重ならない`() {
    for (n in listOf(21, 22, 42, 43)) {
      val last = Panel.pages(n) - 1
      for (page in 0..last) {
        val turns = Panel.turns(n, page)
        val expected = listOf(page - 1, page + 1).filter { it in 0..last }
        assertEquals(expected, turns.values.toList(), "$n $page")
        val used = turns.keys + Panel.tools(n) + Panel.choices(n, page).keys
        assertEquals(
            turns.size + Panel.tools(n).size + Panel.choices(n, page).size,
            used.size,
            "$n $page",
        )
        assertTrue((turns.keys + Panel.tools(n)).all { it in 36 until 45 }, "$n $page")
      }
    }
    // 前と次は、ページをめくってもいつも同じ場所にある
    assertEquals(mapOf(36 to 0, 38 to 2), Panel.turns(43, 1))
    assertEquals(setOf(40, 42, 44), Panel.tools(43))
  }

  @Test
  fun `同梱の24本は2ページに分かれ、最後のページから最後の1本を始められる`() {
    val all = TestCourses.library.all
    assertEquals(24, all.size)
    assertEquals(
        listOf("saturn_shadow", "jupiter_moons", "relativistic_flight", "trappist_harmony"),
        all.takeLast(4).map { it.id },
    )
    assertEquals("saturn_shadow", all[Panel.choices(all.size, 0).getValue(34)].id)
    val last = Panel.choices(all.size, 1)
    assertEquals(
        listOf("jupiter_moons", "relativistic_flight", "trappist_harmony"),
        listOf(11, 13, 15).map { all[last.getValue(it)].id },
    )
  }
}
