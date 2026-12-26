package icu.oyasai.games.planetarium

import icu.oyasai.games.planetarium.Draft.Step
import java.io.File
import java.util.UUID
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** 星を結ぶ操作・名前の入力・保存。 */
class DrawingTest {
  @TempDir lateinit var folder: File
  private val logger = Logger.getAnonymousLogger().apply { useParentHandlers = false }
  private val client = FakeClient()

  private fun star(name: String) = Catalog.named.getValue(name)

  @Test
  fun `名前は1〜12文字で、末尾の座を補う`() {
    val good =
        mapOf(
            "にんじん" to "にんじん座",
            "にんじん座" to "にんじん座",
            "  おおきな　かぶ 座 " to "おおきな かぶ座",
            "ﾄﾏﾄ" to "トマト座",
            "あ" to "あ座",
            "あ".repeat(12) to "あ".repeat(12) + "座",
            "あ".repeat(12) + "座" to "あ".repeat(12) + "座",
            "🥕" to "🥕座",
            "ぱぴぷぺぽ" to "ぱぴぷぺぽ座",
        )
    for ((text, name) in good) assertEquals(name, Drawing.nameOf(text), text)
    val bad =
        listOf(
            "",
            "   ",
            "　",
            "座",
            " 座",
            "あ".repeat(13),
            "a\u0007b",
            "a\nb",
            "§c赤",
            "\u200b",
            "あ\u0301\u0302",
            "\u202eabc",
        )
    for (text in bad) assertNull(Drawing.nameOf(text), text)
  }

  @Test
  fun `選んだ順に結び、たどって戻れば枝分かれ、同じ星で始点が外れる`() {
    val d = Draft()
    val (a, b, c) = listOf("ベテルギウス", "ベラトリックス", "リゲル").map(::star)
    assertEquals(
        listOf(Step.STARTED, Step.DRAWN, Step.DRAWN, Step.DRAWN),
        listOf(a, b, c, a).map(d::connect),
    )
    assertEquals(Step.MOVED, d.connect(b), "前に引いた線をたどっても増えない")
    assertEquals(listOf(a to b, b to c, c to a), d.lines)
    assertEquals(Step.LIFTED, d.connect(b))
    assertNull(d.cursor)
    assertEquals(Step.STARTED, d.connect(star("サイフ")))
    assertEquals(Step.DRAWN, d.connect(c))
    assertEquals(4, d.lines.size)
  }

  @Test
  fun `引いたばかりの線を戻ると、1本ずつ消える`() {
    val d = Draft()
    val (a, b, c) = listOf("ベテルギウス", "ベラトリックス", "リゲル").map(::star)
    listOf(a, b, c).forEach(d::connect)
    assertEquals(Step.UNDONE, d.connect(b))
    assertEquals(listOf(a to b), d.lines)
    assertSame(b, d.cursor)
    assertEquals(Step.DRAWN, d.connect(c), "続けて引き直せる")
    assertEquals(listOf(Step.UNDONE, Step.UNDONE), listOf(b, a).map(d::connect))
    assertEquals(emptyList(), d.lines)
    assertSame(a, d.cursor)
    assertEquals(Step.LIFTED, d.connect(a))
  }

  @Test
  fun `線は48本まで、離れすぎた星は結ばない`() {
    val d = Draft()
    assertEquals(Step.STARTED, d.connect(star("ベテルギウス")))
    assertEquals(Step.TOO_FAR, d.connect(star("アルクトゥルス")))
    assertSame(star("ベテルギウス"), d.cursor)
    val center = star("ベテルギウス").direction
    val near = Catalog.stars.filter { it.direction.dot(center) > .93f }
    val hand = Draft()
    val steps = near.take(50).map(hand::connect)
    assertEquals(listOf(Step.STARTED) + List(48) { Step.DRAWN } + Step.FULL, steps)
    assertEquals(48, hand.lines.size)
    val store = Drawings(File(folder, "constellations.yml"), logger)
    store.put(hand.finish(client.Viewer("Aoi").player, "あみ座", 1))
    val again = Drawings(File(folder, "constellations.yml"), logger).also { it.load() }
    assertEquals(48, again.all.single().segments.size)
  }

  private fun drawing(author: UUID, name: String, vararg stars: Star) =
      Drawing(author, "Aoi", name, stars.toList().zipWithNext { a, b -> a.id to b.id }, 100)

  @Test
  fun `1人1つで、描き直すと置き換わり、読み直しても同じ`() {
    val file = File(folder, "constellations.yml")
    val store = Drawings(file, logger).also { it.load() }
    val (a, b) = List(2) { UUID.randomUUID() }
    val friend = Resident(b, "Ren")
    store.put(drawing(a, "にんじん座", star("リゲル"), star("サイフ")))
    store.put(drawing(b, "🥕座", star("ベガ"), star("デネブ")))
    store.put(drawing(a, "かぶ座", star("リゲル"), friend, star("シリウス")))
    val again = Drawings(file, logger).also { it.load() }
    assertEquals(2, again.all.size)
    val mine = again[a]!!
    assertEquals(listOf("かぶ座", "Aoi", 100L), listOf(mine.name, mine.owner, mine.at))
    assertEquals(2, mine.segments.size)
    // プレイヤーの星は、その人がいなくても同じ所に出る
    assertEquals(friend.direction, mine.segments[0].second.direction)
    assertSame(star("リゲル").body, mine.segments[0].first)
    assertEquals("🥕座", again.remove(b)?.name)
    assertNull(again.remove(b))
    assertEquals(setOf(a), Drawings(file, logger).also { it.load() }.all.map { it.author }.toSet())
    assertEquals(listOf("constellations.yml"), folder.list()!!.toList(), "一時ファイルを残さない")
  }

  @Test
  fun `読めない星座があれば控えを残し、読めたものだけ使う`() {
    val file = File(folder, "constellations.yml")
    Drawings(file, logger).put(drawing(UUID.randomUUID(), "かぶ座", star("リゲル"), star("サイフ")))
    file.appendText("broken:\n  name: x\n")
    val store = Drawings(file, logger).also { it.load() }
    assertEquals(listOf("かぶ座"), store.all.map { it.name })
    assertTrue("broken" in File(folder, "constellations.yml.broken").readText())
    file.writeText("a: [")
    assertEquals(0, Drawings(file, logger).also { it.load() }.all.size)
    val unknown = Drawing(UUID.randomUUID(), "a", "b座", listOf("hip:1" to "hip:2"), 1)
    assertEquals(emptyList(), unknown.segments)
  }

  @Test
  fun `訪れた人は、新しい順に決まった数まで覚える`() {
    val file = File(folder, "visitors.yml")
    val visitors = Visitors(file, logger).also { it.load() }
    val people = List(Visitors.MOST + 20) { UUID.randomUUID() }
    people.forEachIndexed { i, who -> visitors.visit(who, "p$i", 1000L + i) }
    assertEquals(Visitors.MOST, visitors.recent.size)
    assertEquals(people.last() to "p${people.lastIndex}", visitors.recent.first())
    assertTrue(visitors.recent.none { it.first == people[0] })
    visitors.save()
    // 名前が変わったらすぐ、時刻だけならしばらくしてから書き直す
    val again = Visitors(file, logger).also { it.load() }
    assertEquals(visitors.recent, again.recent)
    val old = people[30]
    again.visit(old, "new", 1031)
    assertEquals("new", again.recent.first { it.first == old }.second)
    again.visit(old, "new", 9999)
    assertEquals(old, again.recent.first().first)
  }

  @Test
  fun `オンラインの人は全員、残りの枠に最近来た人の星が出る`() {
    val visitors = Visitors(File(folder, "visitors.yml"), logger)
    val (a, b) = listOf(client.Viewer("Aoi"), client.Viewer("Ren"))
    repeat(Visitors.MOST) { visitors.visit(UUID.randomUUID(), "p$it", 1000L + it) }
    visitors.visit(a.id, "Aoi", 5000)
    var online = listOf(a.player, b.player)
    val drawings = Drawings(File(folder, "constellations.yml"), logger)
    drawings.put(drawing(a.id, "かぶ座", star("リゲル"), star("サイフ")))
    val community = Community(visitors, drawings) { online }
    val first = community.gather()
    assertEquals(Community.MOST, first.size)
    assertEquals(listOf("Aoi", "Ren"), first.filter { it.online }.map { it.owner })
    assertEquals("かぶ座", first[0].figure)
    online = listOf(b.player)
    val second = community.gather()
    assertSame(first[0], second.first { it.who == a.id }, "同じ人の星は作り直さない")
    assertFalse(first[0].online)
  }
}
