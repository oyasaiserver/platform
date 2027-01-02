package icu.oyasai.games.planetarium

import com.github.sahyuya.oyasaiMusic.api.GroupPlaybackSession
import com.github.sahyuya.oyasaiMusic.api.OyasaiMusicApi
import java.io.File
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.bukkit.Server
import org.bukkit.plugin.Plugin
import org.bukkit.plugin.ServicesManager
import org.junit.jupiter.api.io.TempDir

/** 実際の上映処理を進め、表示と曲の後片付けまで調べる。 */
class ScreeningTest {
  @TempDir lateinit var folder: File
  private val client = FakeClient()
  private val owner = client.Viewer("owner")
  private val guest = client.Viewer("guest")
  private val logger = Logger.getAnonymousLogger()
  private val music = mutableListOf<String>()
  private val api =
      proxy<OyasaiMusicApi> { _, _ ->
        music += "start"
        proxy<GroupPlaybackSession> { m, _ ->
          if (m.name == "stop") music += "stop"
          m.name == "isActive"
        }
      }

  private lateinit var library: CourseLibrary

  private fun start(ids: List<String> = listOf("first", "second")): Screening {
    for (id in CourseLibrary.BUNDLED) File(folder, "$id.yml").writeText("enabled: false")
    for (id in ids) File(folder, "$id.yml")
        .writeText(
            "title: $id\nicon: CLOCK\nminutes: 2\nmusic: 1\nsky: [{ at: 0, hour: 1, latitude: 35 }]"
        )
    library = TestCourses.library(folder)
    val server = proxy<Server> { m, _ -> if (m.name == "getWorld") client.world else null }
    val plugin = proxy<Plugin> { m, _ -> if (m.name == "getServer") server else null }
    val services =
        proxy<ServicesManager> { m, _ ->
          when (m.name) {
            "getKnownServices" -> setOf(OyasaiMusicApi::class.java)
            "load" -> api
            else -> null
          }
        }
    val community =
        Community(
            Visitors(File(folder, "visitors"), logger),
            Drawings(File(folder, "drawings"), logger),
        ) {
          client.players
        }
    val s =
        Screening(
            plugin,
            DomeBuilder(plugin, folder),
            library,
            MusicBridge(logger) { services },
            community,
            Theater("a", "a", "world", 0, 0, 0, Entrance.NORTH),
        )
    client.players += listOf(owner.player, guest.player)
    repeat(40) { s.tick() }
    assertFalse(s.startSeries(owner.player, Category.RELAX))
    assertTrue(s.startSeries(owner.player, Category.SKY))
    repeat(Stage.FADE_OUT + Stage.DARK) { s.tick() }
    assertEquals(ids.size > 1, s.continuous)
    assertTrue(client.alive > 0)
    assertEquals(listOf("start"), music)
    return s
  }

  private fun intermission(s: Screening) {
    val first = assertNotNull(s.course)
    repeat(first.ticks) { s.tick() }
    assertNull(s.course)
    assertTrue(s.active)
    val next = assertNotNull(s.upcoming)
    assertTrue(first !== next)
    assertTrue(owner.messages.last().contains(next.title))
    assertFalse(s.start(guest.player, first))
    assertFalse(s.startSeries(guest.player, null))
    assertTrue(s.canStop(owner.player))
    assertFalse(s.canStop(guest.player))
    guest.admin = true
    assertTrue(s.canStop(guest.player))
    guest.admin = false
    assertEquals(listOf("start", "stop"), music)
  }

  private fun stopped(s: Screening) {
    assertFalse(s.active)
    assertNull(s.course)
    assertNull(s.upcoming)
    assertEquals(0, s.entities)
    assertEquals(0, client.alive)
    owner.location.x = .0
    guest.location.x = .0
    repeat(240) { s.tick() }
    assertFalse(s.active)
    assertEquals(listOf("start", "stop"), music)
  }

  @Test
  fun `自然終了だけが暗転と幕間を経て予告した次の演目に進む`() {
    val s = start()
    intermission(s)
    val next = s.upcoming
    owner.location.x = 40.0
    repeat(Stage.FADE_OUT + Stage.DARK + 80 - 1) { s.tick() }
    assertTrue(s.canStop(guest.player))
    assertNull(s.course)
    s.tick()
    assertEquals(next, s.course)
    assertEquals(120, s.remainingSeconds)
    assertEquals(listOf("start", "stop", "start"), music)
    owner.location.x = .0
    repeat(10) { s.tick() }
    assertFalse(s.canStop(guest.player))
  }

  @Test
  fun `上映中に停止すると曲と表示を片付け、再開しない`() {
    val s = start()
    s.stop(null)
    stopped(s)
  }

  @Test
  fun `幕間に停止すると予約を取り消し、再開しない`() {
    val s = start()
    intermission(s)
    repeat(60) { s.tick() }
    s.stop("停止")
    stopped(s)
  }

  private fun leave(s: Screening) {
    owner.location.x = 40.0
    guest.location.x = 40.0
    repeat(10) { if (s.audience.isNotEmpty()) s.tick() }
    assertTrue(s.audience.isEmpty())
    repeat(198) { s.tick() }
    assertTrue(s.active)
    s.tick()
    stopped(s)
  }

  @Test
  fun `上映中の無人10秒で曲と表示を片付け、戻っても再開しない`() {
    leave(start())
  }

  @Test
  fun `幕間に全員退場したら無人で次を始めず、10秒で片付ける`() {
    val s = start()
    intermission(s)
    leave(s)
  }

  @Test
  fun `対象が1本なら1回だけ上映して待機に戻る`() {
    val s = start(listOf("only"))
    repeat(assertNotNull(s.course).ticks + 240) { s.tick() }
    assertFalse(s.active)
    assertEquals(listOf("start", "stop"), music)
  }

  @Test
  fun `幕間に対象がなくなれば予告した演目を開始しない`() {
    val s = start()
    intermission(s)
    for (c in library.all) File(folder, "${c.id}.yml").writeText("enabled: false")
    assertTrue(library.load().isEmpty())
    s.reloaded()
    stopped(s)
  }

  @Test
  fun `10秒より前に戻れば無人時間をリセットする`() {
    val s = start()
    owner.location.x = 40.0
    guest.location.x = 40.0
    repeat(180) { s.tick() }
    guest.location.x = .0
    repeat(20) { s.tick() }
    assertTrue(s.active)
    leave(s)
  }
}
