package icu.oyasai.games.planetarium

import java.io.File
import java.time.ZonedDateTime
import java.util.UUID
import java.util.logging.Logger
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.Location
import org.bukkit.entity.Player
import org.junit.jupiter.api.io.TempDir

/** 『おやさいの空』の上映中に、プレイヤーの星と星座が出て、入れ替わり、片付くか。 */
class GatheringTest {
  @TempDir lateinit var folder: File
  private val logger = Logger.getAnonymousLogger().apply { useParentHandlers = false }
  private val client = FakeClient()
  private val a = client.Viewer("Aoi")
  private val b = client.Viewer("Ren")
  private val c = client.Viewer("Sora")
  private var online: List<Player> = listOf(a.player, b.player)
  private var audience: List<Player> = listOf(a.player, b.player)
  private val introduced = ArrayList<Pair<Player, Star>>()
  private val visitors by lazy { Visitors(File(folder, "visitors.yml"), logger) }
  private val drawings by lazy { Drawings(File(folder, "constellations.yml"), logger) }
  private val community by lazy { Community(visitors, drawings) { online } }
  private val gathering by lazy {
    Gathering(client.plugin, Location(client.world, .0, .0, .0), community) { p, s ->
      introduced += p to s
    }
  }
  private val show =
      Show(
          TestCourses.library.all.first { it.id == "oyasai_sky" },
          ZonedDateTime.parse("2026-12-26T21:00+09:00"),
      )
  private var tick = 0

  private fun run(ticks: Int, each: () -> Unit = {}) =
      repeat(ticks) {
        tick++
        val memo = HashMap<Int, Show.Scene>()
        gathering.tick(
            { memo.getOrPut(it) { show.Scene(show.course.timeAt(max(0, tick + it))) } },
            audience,
        )
        client.shown.forEach { it.receive(tick) }
        each()
      }

  private fun star(name: String) = Catalog.named.getValue(name)

  private fun draw(author: UUID, name: String, vararg stars: String) =
      Drawing(
              author,
              name,
              name,
              stars.toList().zipWithNext { x, y -> star(x).id to star(y).id },
              1,
          )
          .also(drawings::put)

  /** 今読める文字。 */
  private fun texts() =
      client.shown
          .filter { !it.removed && it.viewRange > 0 && (it.opacity.toInt() and 255) > 100 }
          .map { it.text }
          .filter { it.isNotBlank() }

  @Test
  fun `来たことのある人とオンラインの人の星が出て、自分の星の場所を1度だけ伝える`() {
    repeat(300) { visitors.visit(UUID.randomUUID(), "p$it", it.toLong()) }
    run(show.course.ticks)
    assertEquals(Community.MOST, gathering.stars.size)
    for (v in listOf(a, b)) {
      assertEquals(1, v.messages.count { "で光っています" in it }, "${v.messages}")
      assertEquals(1, introduced.count { it.first === v.player })
    }
    assertTrue(introduced.all { (p, s) -> (s as Resident).who == p.uniqueId })
    gathering.clear()
    assertEquals(0 to 0, client.alive to gathering.size)
  }

  @Test
  fun `これから昇る星を、もう沈んだとは伝えない`() {
    val viewers = List(16) { client.Viewer("v$it") }
    online = viewers.map { it.player }
    audience = online
    run(show.course.ticks)
    assertTrue(viewers.any { v -> v.messages.any { "昇ってきます" in it } })
    for (v in viewers) {
      val told = v.messages.filter { it.startsWith("あなたの星は") }
      assertEquals(1, told.count { "で光っています" in it }, "$told")
      assertTrue(told.none { "沈みました" in it }, "$told")
    }
  }

  @Test
  fun `上映中に誰かがログインすると、星が灯って観客に知らせる`() {
    visitors.visit(c.id, "Sora", 1)
    run(200)
    assertTrue(a.messages.none { "灯りました" in it }, "始めからいる人は知らせない")
    val sounds = a.pitches.size
    online = online + c.player
    run(20)
    assertEquals(1, a.messages.count { it.endsWith("Sora さんの星が灯りました") })
    assertEquals(sounds + 1, a.pitches.size)
    assertTrue(gathering.stars.filterIsInstance<Resident>().first { it.who == c.id }.online)
    // 出入りを繰り返しても、何度も知らせない
    online = online - c.player
    run(20)
    online = online + c.player
    run(20)
    assertEquals(1, a.messages.count { "灯りました" in it })
    // 初めて来た人の星も増える
    online = online + client.Viewer("Hina").player
    run(20)
    assertTrue(a.messages.last().endsWith("Hina さんの星が灯りました"))
  }

  @Test
  fun `みんなの星座は数個ずつ、中にいる人のものから順に全部浮かぶ`() {
    draw(UUID.randomUUID(), "うさぎ座", "リゲル", "サイフ")
    draw(UUID.randomUUID(), "ねこ座", "カストル", "ポルックス")
    draw(UUID.randomUUID(), "いぬ座", "レグルス", "アルギエバ")
    draw(UUID.randomUUID(), "とり座", "ドゥベー", "メラク")
    draw(UUID.randomUUID(), "かに座", "ミザール", "アルカイド")
    draw(a.id, "あおい座", "カペラ", "メンカリナン")
    val order = ArrayList<String>()
    run(3000) {
      val now = texts().filterNot { it.startsWith("作") }
      assertTrue(now.size <= Exhibit.MOST, "$now")
      order += now - order.toSet()
    }
    assertEquals("あおい座", order.first())
    assertEquals(6, order.size, "$order")
  }

  @Test
  fun `できた星座は名前と作者が全員に浮かび、消せば空からも消える`() {
    run(200)
    val d = draw(a.id, "かぶ座", "ベテルギウス", "ベラトリックス", "リゲル")
    val sounds = b.pitches.size
    val before = b.visible.size
    gathering.reveal(d, show.Scene(show.course.timeAt(tick)))
    run(60)
    assertTrue(texts().containsAll(listOf("かぶ座", "作　かぶ座")), "${texts()}")
    // 線2本・端の光3つ・文字2つ
    assertEquals(before + 7, b.visible.size)
    assertEquals(sounds + 4, b.pitches.size)
    drawings.remove(a.id)
    run(60)
    assertEquals(emptyList(), texts())
  }

  @Test
  fun `描いている途中の線は、本人だけに見える`() {
    run(200)
    val (mine, others) = a.visible.size to b.visible.size
    val draft = Draft()
    gathering.sketch(a.player, draft)
    draft.connect(star("ベテルギウス"))
    run(20)
    assertEquals(mine + 4, a.visible.size, "次の線の始まりを囲む枠")
    draft.connect(star("リゲル"))
    run(20)
    assertEquals(mine + 3, a.visible.count { it.isValid } - 4)
    assertEquals(others, b.visible.size)
    draft.connect(star("ベテルギウス"))
    run(20)
    assertEquals(mine + 4, a.visible.count { it.isValid })
    // 描き終わると、その場で薄れて消える
    gathering.stopSketch(a.id)
    run(2)
    assertEquals(mine + 4, a.visible.count { it.isValid })
    run(20)
    assertEquals(mine, a.visible.count { it.isValid })
  }
}
