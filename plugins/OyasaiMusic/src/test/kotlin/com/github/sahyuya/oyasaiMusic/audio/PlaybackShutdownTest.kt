package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.interop.PlaybackBuffer
import com.github.sahyuya.oyasaiMusic.model.NoteEvent
import com.github.sahyuya.oyasaiMusic.model.Song
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitScheduler
import org.bukkit.scheduler.BukkitTask
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.`when`

class PlaybackShutdownTest {
  @Test
  fun `無効化後の停止は送信せずに全セッションを止める`() {
    val result = disableWhilePlaying(stopOnEvent = false)

    assertEquals(0, result.sent)
    assertTrue(result.sessions.all { it.isCancelled })
  }

  @Test
  fun `無効化イベントで止めると再生中のクライアントへ一度ずつ通知する`() {
    val result = disableWhilePlaying(stopOnEvent = true)

    assertEquals(result.sessions.size, result.sent)
    assertTrue(result.sessions.all { it.isCancelled })
  }

  private class Result(val sent: Int, val sessions: List<PlaybackSession>)

  /** サーバーと同じく「無効化イベント → 無効化 → onDisable」の順に止める。 */
  private fun disableWhilePlaying(stopOnEvent: Boolean): Result {
    val plugin = mock(Plugin::class.java)
    var enabled = true
    `when`(plugin.isEnabled).thenAnswer { enabled }
    val task = mock(BukkitTask::class.java)
    val scheduler = mock(BukkitScheduler::class.java)
    `when`(
            scheduler.runTaskTimer(
                any(Plugin::class.java),
                any(Runnable::class.java),
                anyLong(),
                anyLong(),
            )
        )
        .thenReturn(task)

    var sent = 0
    val players =
        List(2) {
          val player = mock(Player::class.java)
          `when`(player.uniqueId).thenReturn(UUID.randomUUID())
          `when`(player.isOnline).thenReturn(true)
          // サーバー本体と同じく、無効なプラグインからの送信は例外にする。
          `when`(player.sendPluginMessage(any(), anyString(), any())).thenAnswer {
            require(enabled) { "Plugin must be enabled to send messages" }
            assertEquals(PlaybackBuffer.CHANNEL, it.getArgument<String>(1))
            sent++
            null
          }
          player
        }

    return mockStatic(Bukkit::class.java).use { bukkit ->
      bukkit.`when`<BukkitScheduler> { Bukkit.getScheduler() }.thenReturn(scheduler)
      players.forEach { player ->
        bukkit.`when`<Player> { Bukkit.getPlayer(player.uniqueId) }.thenReturn(player)
      }
      val engine = PlaybackEngine(plugin, ".", 3)
      val sessions = players.map { player ->
        engine.play(song, listOf(NoteEvent(0, 0, 12, 100, 0)), listOf(player)).also {
          it.bufferedRecipients += player.uniqueId
          it.wireIds[player.uniqueId] = UUID.randomUUID()
        }
      }

      if (stopOnEvent) engine.shutdown()
      enabled = false
      // onDisable では、環境BGMなどが個別に止めた後にエンジン全体を止める。
      sessions.forEach(engine::stop)
      engine.shutdown()
      Result(sent, sessions)
    }
  }

  private val song =
      Song(
          authorUuid = UUID.randomUUID(),
          title = "test",
          createdAt = 0,
          bpm = 120,
          recordMaterial = "MUSIC_DISC_13",
          fileName = "test.oyasai",
      )
}
