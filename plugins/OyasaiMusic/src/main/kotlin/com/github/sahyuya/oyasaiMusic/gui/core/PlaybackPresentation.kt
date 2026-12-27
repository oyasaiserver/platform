package com.github.sahyuya.oyasaiMusic.gui

import com.github.sahyuya.oyasaiMusic.OyasaiMusic
import com.github.sahyuya.oyasaiMusic.audio.PlaybackSession
import com.github.sahyuya.oyasaiMusic.model.Song
import com.github.sahyuya.oyasaiMusic.util.MusicText
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitTask

internal class PlaybackPresentation(
    private val plugin: OyasaiMusic,
    private val menuManager: MenuManager,
) {
  companion object {
    private const val PAUSE_AUTO_FINISH_TICKS = 400L // 20秒。一時停止のまま放置したら終了扱いにする。
  }

  /** 一時停止の放置終了タイマー。キー=プレイヤー。発火・解除の全経路で除去する。 */
  private val pauseAutoFinishTasks = ConcurrentHashMap<UUID, BukkitTask>()

  private val nowPlayingBars = ConcurrentHashMap<UUID, BossBar>()
  private val bossBarTasks = ConcurrentHashMap<UUID, BukkitTask>()
  /** Kept while a personal playback session survives a disconnect, so its bar can be reattached. */
  private val nowPlayingDurations = ConcurrentHashMap<UUID, Int>()

  /**
   * Minecraft のボスバー色はクライアント仕様により7色の列挙値だけであり、任意の RGB 値には できない。そのため文字色は指定 RGB
   * をそのまま使い、バー本体は最も近い標準色へ対応付ける。
   */
  private data class RecordBossBarStyle(val textColor: TextColor, val barColor: BossBar.Color)

  fun shutdown() {
    nowPlayingBars.forEach { (id, bar) -> Bukkit.getPlayer(id)?.hideBossBar(bar) }
    bossBarTasks.values.forEach { it.cancel() }
    bossBarTasks.clear()
    pauseAutoFinishTasks.values.forEach { it.cancel() }
    pauseAutoFinishTasks.clear()
    nowPlayingBars.clear()
    nowPlayingDurations.clear()
  }

  fun finishNowPlayingBar(viewer: Player) {
    nowPlayingDurations.remove(viewer.uniqueId)
    hideNowPlayingBar(viewer)
  }

  fun cancelPauseAutoFinish(playerId: UUID) {
    pauseAutoFinishTasks.remove(playerId)?.cancel()
  }

  /** 一時停止のまま20秒経過したら、その曲を再生終了扱いにする。ボスバーと再生進捗を 自然終了と同一にリセットする（`nowPlayingSong`/履歴は残し、再再生は可能）。 */
  fun schedulePauseAutoFinish(
      viewer: Player,
      session: PlaybackSession,
  ) {
    cancelPauseAutoFinish(viewer.uniqueId)
    val playerId = viewer.uniqueId
    val sessionId = session.sessionId
    pauseAutoFinishTasks[playerId] =
        Bukkit.getScheduler()
            .runTaskLater(
                plugin,
                Runnable {
                  pauseAutoFinishTasks.remove(playerId)
                  val state = plugin.controllerStateService.stateFor(playerId)
                  val current = state.pausedSessionForTimeout(sessionId) ?: return@Runnable
                  plugin.playbackEngine.stop(current)
                  state.isPlaying = false
                  state.activeSession = null
                  nowPlayingDurations.remove(playerId)
                  Bukkit.getPlayer(playerId)
                      ?.takeIf { it.isOnline }
                      ?.let { online ->
                        hideNowPlayingBar(online)
                        menuManager.refreshCurrent(playerId)
                        GuiFeedback.info(online, "20秒間一時停止のため再生を終了しました。", NamedTextColor.GRAY)
                      }
                      ?: run {
                        bossBarTasks.remove(playerId)?.cancel()
                        nowPlayingBars.remove(playerId)
                      }
                },
                PAUSE_AUTO_FINISH_TICKS,
            )
  }

  /** 設定変更直後に、再生中表示とボスバーを最新の題名・作者・レコード種別へ差し替える。 */
  fun applySongMetadataUpdate(updatedSong: Song) {
    Bukkit.getOnlinePlayers().forEach { player ->
      val state = plugin.controllerStateService.stateFor(player.uniqueId)
      val currentSong = state.nowPlayingSong ?: return@forEach
      if (
          currentSong.id != updatedSong.id ||
              currentSong.recordIdentity != updatedSong.recordIdentity
      )
          return@forEach
      state.nowPlayingSong = updatedSong
      nowPlayingBars[player.uniqueId]?.let { bar ->
        val style = bossBarStyle(updatedSong.recordMaterial)
        val authorName = Bukkit.getOfflinePlayer(updatedSong.authorUuid).name ?: "不明"
        bar.name(
            nowPlayingName(
                updatedSong.title,
                authorName,
                style.textColor,
                state.activeSession?.elapsedPlaybackMs() ?: 0,
                (nowPlayingDurations[player.uniqueId] ?: 0).toLong(),
            )
        )
        bar.color(style.barColor)
      }
    }
  }

  fun showNowPlayingBar(
      viewer: Player,
      song: Song,
      session: PlaybackSession,
      durationMs: Int,
  ) {
    bossBarTasks.remove(viewer.uniqueId)?.cancel()
    nowPlayingBars.remove(viewer.uniqueId)?.let { viewer.hideBossBar(it) }
    nowPlayingDurations[viewer.uniqueId] = durationMs.coerceAtLeast(1)
    val style = bossBarStyle(song.recordMaterial)
    val authorName = Bukkit.getOfflinePlayer(song.authorUuid).name ?: "不明"
    val bar =
        BossBar.bossBar(
            nowPlayingName(
                song.title,
                authorName,
                style.textColor,
                session.elapsedPlaybackMs(),
                durationMs.toLong(),
            ),
            0f,
            style.barColor,
            BossBar.Overlay.PROGRESS,
        )
    nowPlayingBars[viewer.uniqueId] = bar
    viewer.showBossBar(bar)
    val safeDuration = durationMs.coerceAtLeast(1).toLong()
    var lastSecond = -1L
    bossBarTasks[viewer.uniqueId] =
        Bukkit.getScheduler()
            .runTaskTimer(
                plugin,
                Runnable {
                  if (
                      !viewer.isOnline ||
                          session.isCancelled ||
                          plugin.controllerStateService
                              .stateFor(viewer.uniqueId)
                              .activeSession
                              ?.sessionId != session.sessionId
                  ) {
                    if (nowPlayingBars[viewer.uniqueId] === bar) hideNowPlayingBar(viewer)
                    return@Runnable
                  }
                  val elapsed = session.elapsedPlaybackMs().coerceIn(0L, safeDuration)
                  if (elapsed / 1000L != lastSecond) {
                    lastSecond = elapsed / 1000L
                    val currentSong =
                        plugin.controllerStateService.stateFor(viewer.uniqueId).nowPlayingSong
                            ?: song
                    val currentStyle = bossBarStyle(currentSong.recordMaterial)
                    bar.name(
                        nowPlayingName(
                            currentSong.title,
                            authorName,
                            currentStyle.textColor,
                            elapsed,
                            durationMs.toLong(),
                        )
                    )
                  }
                  bar.progress(
                      (session.elapsedPlaybackMs().toDouble() / safeDuration)
                          .coerceIn(0.0, 1.0)
                          .toFloat()
                  )
                },
                0L,
                2L,
            )
  }

  fun hideNowPlayingBar(viewer: Player) {
    bossBarTasks.remove(viewer.uniqueId)?.cancel()
    nowPlayingBars.remove(viewer.uniqueId)?.let { bar ->
      viewer.hideBossBar(bar)
      Bukkit.getPlayer(viewer.uniqueId)?.takeIf { it !== viewer }?.hideBossBar(bar)
    }
  }

  fun restoreOnJoin(viewer: Player) {
    hideNowPlayingBar(viewer)
    Bukkit.getScheduler()
        .runTaskLater(
            plugin,
            Runnable {
              if (!viewer.isOnline) return@Runnable
              val state = plugin.controllerStateService.stateFor(viewer.uniqueId)
              val session = state.activeSession ?: return@Runnable
              val song = state.nowPlayingSong ?: session.song
              val duration = nowPlayingDurations[viewer.uniqueId] ?: return@Runnable
              if (session.isCancelled || session.elapsedPlaybackMs() >= duration) return@Runnable
              showNowPlayingBar(viewer, song, session, duration)
              menuManager.refreshCurrent(viewer.uniqueId)
            },
            1L,
        )
  }

  private fun nowPlayingName(
      title: String,
      authorName: String,
      defaultColor: TextColor,
      elapsedMs: Long,
      durationMs: Long,
  ): Component =
      Component.text("♪ ", defaultColor)
          .append(MusicText.display(title, defaultColor))
          .append(
              Component.text(
                  " - $authorName " +
                      com.github.sahyuya.oyasaiMusic.audio.playbackTimeLabel(elapsedMs, durationMs),
                  defaultColor,
              )
          )

  private fun bossBarStyle(recordMaterial: String): RecordBossBarStyle =
      when (recordMaterial.uppercase()) {
        "MUSIC_DISC_13" -> recordBossBarStyle("FCFCFC", BossBar.Color.YELLOW)
        "MUSIC_DISC_CAT" -> recordBossBarStyle("4BFC00", BossBar.Color.GREEN)
        "MUSIC_DISC_BLOCKS" -> recordBossBarStyle("DF533A", BossBar.Color.RED)
        "MUSIC_DISC_CHIRP" -> recordBossBarStyle("D80003", BossBar.Color.RED)
        "MUSIC_DISC_FAR" -> recordBossBarStyle("71CA32", BossBar.Color.GREEN)
        "MUSIC_DISC_MALL" -> recordBossBarStyle("8268CA", BossBar.Color.PURPLE)
        "MUSIC_DISC_MELLOHI" -> recordBossBarStyle("FCFCFC", BossBar.Color.PURPLE)
        "MUSIC_DISC_STAL" -> recordBossBarStyle("484848", BossBar.Color.PURPLE)
        "MUSIC_DISC_STRAD" -> recordBossBarStyle("FCFCFC", BossBar.Color.WHITE)
        "MUSIC_DISC_WARD" -> recordBossBarStyle("8CC400", BossBar.Color.GREEN)
        "MUSIC_DISC_11" -> recordBossBarStyle("252525", BossBar.Color.PURPLE)
        "MUSIC_DISC_WAIT" -> recordBossBarStyle("6D89B1", BossBar.Color.BLUE)
        "MUSIC_DISC_PIGSTEP" -> recordBossBarStyle("F4D049", BossBar.Color.RED)
        "MUSIC_DISC_OTHERSIDE" -> recordBossBarStyle("3989C2", BossBar.Color.GREEN)
        "MUSIC_DISC_5" -> recordBossBarStyle("0F8484", BossBar.Color.BLUE)
        "MUSIC_DISC_RELIC" -> recordBossBarStyle("42A3E2", BossBar.Color.RED)
        "MUSIC_DISC_CREATOR" -> recordBossBarStyle("F6CC78", BossBar.Color.GREEN)
        "MUSIC_DISC_CREATOR_MUSIC_BOX" -> recordBossBarStyle("F6CC78", BossBar.Color.YELLOW)
        "MUSIC_DISC_PRECIPICE" -> recordBossBarStyle("DE8368", BossBar.Color.GREEN)
        "MUSIC_DISC_TEARS" -> recordBossBarStyle("9DC1C1", BossBar.Color.WHITE)
        "MUSIC_DISC_LAVA_CHICKEN" -> recordBossBarStyle("FCFCF6", BossBar.Color.RED)
        "MUSIC_DISC_BOUNCE" -> recordBossBarStyle("656563", BossBar.Color.WHITE)
        else -> recordBossBarStyle("FCFCFC", BossBar.Color.YELLOW)
      }

  private fun recordBossBarStyle(textHex: String, barColor: BossBar.Color): RecordBossBarStyle =
      RecordBossBarStyle(TextColor.color(textHex.toInt(16)), barColor)
}

internal fun PlayerControllerState.pausedSessionForTimeout(sessionId: UUID): PlaybackSession? {
  val current = activeSession
  if (current == null || current.sessionId != sessionId) return null
  if (current.isCancelled || !current.isPaused || isPlaying) return null
  return current
}
