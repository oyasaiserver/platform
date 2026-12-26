package icu.oyasai.games.planetarium

import com.github.sahyuya.oyasaiMusic.api.GroupPlaybackSession
import com.github.sahyuya.oyasaiMusic.api.OyasaiMusicApi
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.bukkit.entity.Player
import org.bukkit.plugin.ServicesManager

class MusicBridgeTest {
  private val log = ArrayList<String>()
  private val client = FakeClient()
  private val a = client.Viewer("a").player
  private val b = client.Viewer("b").player

  private inner class Session : GroupPlaybackSession {
    override var isActive = true

    override fun addListener(player: Player) {
      log += "+${player.name}"
    }

    override fun removeListener(player: Player) {
      log += "-${player.name}"
    }

    override fun stop() {
      log += "stop"
    }
  }

  private val session = Session()

  // 日本語名のテストの中に書くとクラスのファイル名も日本語になり、ASCII しか使えない環境でビルドできない
  private val broken =
      object : GroupPlaybackSession {
        override val isActive
          get() = error("壊れた")

        override fun addListener(player: Player) = error("壊れた")

        override fun removeListener(player: Player) = error("壊れた")

        override fun stop() = error("壊れた")
      }

  /** 同じ人の、入り直したあとの [Player]。 */
  private fun rejoined(viewer: FakeClient.Viewer) =
      proxy<Player> { m, _ ->
        when (m.name) {
          "getUniqueId" -> viewer.id
          "getName" -> "a2"
          else -> null
        }
      }

  private fun bridge(
      provider: ((Int) -> GroupPlaybackSession?)?,
      known: Set<Class<*>> = setOf(String::class.java, OyasaiMusicApi::class.java),
  ): MusicBridge {
    val api = provider?.let {
      object : OyasaiMusicApi {
        override fun startGroupPlayback(
            songId: Int,
            initialListeners: Collection<Player>,
            loop: Boolean,
        ): GroupPlaybackSession? {
          log += "$songId ${initialListeners.joinToString { p -> p.name }} $loop"
          return it(songId)
        }

        override fun startGroupPlayback(
            oyasaiBytes: ByteArray,
            initialListeners: Collection<Player>,
            loop: Boolean,
        ): GroupPlaybackSession? {
          log += "${oyasaiBytes.decodeToString()} $loop"
          return it(oyasaiBytes.size)
        }
      }
    }
    val services =
        proxy<ServicesManager> { method, args ->
          when (method.name) {
            "getKnownServices" -> known
            "load" -> api.takeIf { args[0] == OyasaiMusicApi::class.java }
            else -> null
          }
        }
    return MusicBridge(Logger.getAnonymousLogger().apply { useParentHandlers = false }) { services }
  }

  @Test
  fun `観客の出入りに合わせ、終わったら止める`() {
    val playback = assertNotNull(bridge({ session }).start(7, listOf(a), true))
    playback.sync(listOf(a))
    playback.sync(listOf(a, b))
    playback.sync(listOf(b))
    playback.sync(listOf(a, b))
    playback.stop()
    assertEquals(listOf("7 a true", "+b", "-a", "+a", "stop"), log)
  }

  @Test
  fun `曲の中身を渡しても、同じように流して止める`() {
    val playback = assertNotNull(bridge({ session }).start("OYMI".toByteArray(), listOf(a), true))
    playback.sync(listOf(b))
    playback.stop()
    assertEquals(listOf("OYMI true", "-a", "+b", "stop"), log)
    assertNull(bridge({ null }).start(ByteArray(0), listOf(a), false))
  }

  @Test
  fun `入り直した人は、同じ人でも加え直す`() {
    val viewer = client.Viewer("a")
    val again = rejoined(viewer)
    val playback = assertNotNull(bridge({ session }).start(7, listOf(viewer.player), false))
    playback.sync(listOf(again))
    assertEquals(listOf("7 a false", "-a", "+a2"), log)
  }

  @Test
  fun `曲が終わったあとは、出入りを伝えない`() {
    val playback = assertNotNull(bridge({ session }).start(7, listOf(a), false))
    session.isActive = false
    playback.sync(listOf(a, b))
    assertEquals(listOf("7 a false"), log)
  }

  @Test
  fun `流せないときは無音で続ける`() {
    assertNull(bridge({ session }, emptySet()).start(7, listOf(a), false), "OyasaiMusic がない")
    assertNull(bridge(null).start(7, listOf(a), false), "サービスが外れた")
    assertNull(bridge({ null }).start(7, listOf(a), false), "曲がない")
    assertNull(bridge({ error("壊れた") }).start(7, listOf(a), false), "例外")
    val playback = assertNotNull(bridge({ broken }).start(7, listOf(a), false))
    playback.sync(listOf(b))
    playback.stop()
  }
}
