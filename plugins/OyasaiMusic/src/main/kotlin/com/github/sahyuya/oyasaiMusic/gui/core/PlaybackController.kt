package com.github.sahyuya.oyasaiMusic.gui

import com.github.sahyuya.oyasaiMusic.OyasaiMusic
import com.github.sahyuya.oyasaiMusic.interop.PlaybackBuffer
import com.github.sahyuya.oyasaiMusic.model.Song
import java.io.File
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

/**
 * 再生・一時停止・ループ・シャッフル等、下段メディアコントローラーに関する状態変更を 一箇所に集約するコントローラー。
 *
 * 再生に関する操作は必ずこのクラスを経由し、状態変更後は [MenuManager.refreshCurrent]で開いている画面を更新する。再生状態とGUI表示を同じ
 * データ源に揃えることで、曲名・再生中表示・ボスバーの不整合を防ぐ。
 */
class PlaybackController(private val plugin: OyasaiMusic, private val menuManager: MenuManager) :
    Listener {

  companion object {}

  private val presentation = PlaybackPresentation(plugin, menuManager)

  private val navigation =
      PlaybackNavigation(plugin) { viewer, song, onCompletion, rememberInHistory ->
        play(viewer, song, onCompletion, rememberInHistory)
      }

  /** Load the complete originating list once per selection, off the game thread. */
  fun playList(
      viewer: Player,
      selected: Song,
      key: Any,
      sequential: Boolean = false,
      loader: () -> List<Long>,
  ) {
    navigation.playList(viewer, selected, key, sequential, loader)
  }

  /** Reset the shuffle bag after an explicit sort/edit, without restarting the current song. */
  fun updateList(viewer: Player, oldKey: Any, newKey: Any, loader: () -> List<Long>) {
    navigation.updateList(viewer, oldKey, newKey, loader)
  }

  fun shutdown() {
    navigation.shutdown()
    presentation.nowPlayingBars.forEach { (id, bar) -> Bukkit.getPlayer(id)?.hideBossBar(bar) }
    presentation.bossBarTasks.values.forEach { it.cancel() }
    presentation.bossBarTasks.clear()
    presentation.pauseAutoFinishTasks.values.forEach { it.cancel() }
    presentation.pauseAutoFinishTasks.clear()
    presentation.nowPlayingBars.clear()
    presentation.nowPlayingDurations.clear()
  }

  /**
   * 楽曲を再生する。既に何か再生中であればまず停止してから開始する（多重再生防止）。
   *
   * @param onCompletion 再生完了時に追加で呼びたい処理（プレイリストの連続再生等）。 状態のリセット・GUI再描画は本メソッドが自動的に行うため、ここには含めなくてよい。
   */
  fun play(
      viewer: Player,
      song: Song,
      onCompletion: (() -> Unit)? = null,
      rememberInHistory: Boolean = true,
      reviewPreview: Boolean = false,
  ) {
    val playerId = viewer.uniqueId
    val request = navigation.beginRequest(playerId)
    val preparationGeneration = plugin.playbackPreparation.currentGeneration()
    val chordLimit = plugin.config.getInt("bedrock.chord-limit", 3)
    val packTemplate = plugin.resourcePackService.playbackTemplate()
    fun isCurrent(): Boolean =
        viewer.isOnline &&
            navigation.isCurrent(playerId, request) &&
            plugin.playbackPreparation.currentGeneration() == preparationGeneration
    navigation.detachUnlessCurrent(playerId, onCompletion)
    val songId = song.id
    if (songId == null) {
      viewer.sendMessage("§c保存前の楽曲は再生できません。")
      return
    }
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val latestSong = plugin.songRepository.findById(songId)
              if (latestSong == null || latestSong.recordIdentity != song.recordIdentity) {
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        Runnable {
                          if (isCurrent()) viewer.sendMessage("§c楽曲が変更されました。画面を開き直してください。")
                        },
                    )
                return@Runnable
              }
              val song = latestSong
              val file = File(plugin.audioDirectory, song.fileName)
              if (!file.exists()) {
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        Runnable { if (isCurrent()) viewer.sendMessage("§c音源ファイルが見つかりません。") },
                    )
                return@Runnable
              }
              val audio =
                  try {
                    plugin.playbackPreparation.audio(file, song, chordLimit, packTemplate).get()
                  } catch (e: Exception) {
                    plugin.logger.warning("音源ファイルの読み込みに失敗しました (${file.name}): ${e.message}")
                    Bukkit.getScheduler()
                        .runTask(
                            plugin,
                            Runnable {
                              if (isCurrent()) viewer.sendMessage("§c音源ファイルが壊れているか、未対応の形式です。")
                            },
                        )
                    return@Runnable
                  }
              if (audio.notes.isEmpty()) {
                Bukkit.getScheduler()
                    .runTask(
                        plugin,
                        Runnable { if (isCurrent()) viewer.sendMessage("§7この楽曲には再生できる音符がありません。") },
                    )
                return@Runnable
              }
              val mode = plugin.playbackModeService.resolve(viewer.uniqueId, song)
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        if (!isCurrent()) return@Runnable
                        val startPlayback: (PlaybackBuffer.PreparedV2?) -> Unit =
                            startPlayback@{ prepared ->
                              if (!isCurrent()) return@startPlayback
                              if (
                                  !(reviewPreview && viewer.hasPermission("oyasaimusic.admin")) &&
                                      !SongAccess.canListen(plugin, viewer, song)
                              ) {
                                viewer.sendMessage("§cこの楽曲を再生する権限がありません。限定品はレコードの所持が必要です。")
                                return@startPlayback
                              }
                              // Persisted ALLOW is not the same as a loaded pack. Resolve the
                              // current
                              // connection first and defer until either OMMT's matching bank or the
                              // external resource pack has actually been confirmed.
                              if (plugin.resourcePackService.requestIfNeeded(viewer)) {
                                plugin.resourcePackService.deferPlayback(
                                    viewer.uniqueId,
                                    song,
                                    onCompletion,
                                    rememberInHistory,
                                    reviewPreview,
                                )
                                viewer.sendMessage("§e拡張音域を準備しています。完了後に再生を開始します。")
                                return@startPlayback
                              }
                              // A manual play supersedes any deferred download playback.
                              plugin.resourcePackService.discardPendingPlayback(viewer.uniqueId)
                              val state = plugin.controllerStateService.stateFor(viewer.uniqueId)
                              // 既に再生中のセッションがあれば止める（多重再生防止）。
                              presentation.cancelPauseAutoFinish(viewer.uniqueId)
                              state.activeSession?.let { plugin.playbackEngine.stop(it) }
                              presentation.hideNowPlayingBar(viewer)
                              val session =
                                  plugin.playbackEngine.play(
                                      song = song,
                                      notes = audio.notes,
                                      preparedAudio = audio,
                                      recipients = listOf(viewer),
                                      mode = mode,
                                      prepared = prepared,
                                      onListenThresholdReached = listen@{ player, s ->
                                            if (reviewPreview) return@listen
                                            plugin.viewCountService.registerView(
                                                player,
                                                s,
                                                isAmbientPlayback = false,
                                            ) {
                                              // 視聴回数がDBへ実際に記録できた時点でGUIを再描画し、
                                              // 一覧等の「再生数」表示が最新化されるようにする。
                                              menuManager.refreshCurrent(player.uniqueId)
                                            }
                                          },
                                      onCompletion = { finishedSession ->
                                        val s2 =
                                            plugin.controllerStateService.stateFor(viewer.uniqueId)
                                        if (
                                            s2.activeSession?.sessionId == finishedSession.sessionId
                                        ) {
                                          presentation.cancelPauseAutoFinish(viewer.uniqueId)
                                          s2.isPlaying = false
                                          s2.activeSession = null
                                          presentation.nowPlayingDurations.remove(viewer.uniqueId)
                                          presentation.hideNowPlayingBar(viewer)
                                          menuManager.refreshCurrent(viewer.uniqueId)
                                          if (navigation.isCurrent(playerId, request))
                                              onCompletion?.invoke()
                                        }
                                      },
                                  )
                              state.isPlaying = true
                              state.nowPlayingSong = song
                              state.activeSession = session
                              presentation.showNowPlayingBar(viewer, song, session, audio.duration)
                              if (rememberInHistory) state.rememberSong(song)
                              menuManager.refreshCurrent(viewer.uniqueId)
                            }
                        // POSITIONAL also supports buffered OMMT playback with spatialMode=1 and
                        // bank manifest.
                        // Previously POSITIONAL was forced to Paper (startPlayback(false)), which
                        // prevented
                        // OMMT client-side bank rendering and manifested as "allow downloads but
                        // not audible".
                        plugin.ommtPlaybackClientRegistry.resolveForPlayback(viewer) negotiation@{
                            buffered ->
                          if (!isCurrent()) return@negotiation
                          val useBuffer =
                              buffered &&
                                  plugin.ommtPlaybackClientRegistry.supportsV2(viewer.uniqueId)
                          if (useBuffer) plugin.resourcePackService.confirmBundledBank(viewer)
                          val manifest =
                              if (
                                  plugin.ommtPlaybackClientRegistry.supportsBankManifest(
                                      viewer.uniqueId
                                  )
                              )
                                  plugin.resourcePackService.manifestHashFor(viewer.uniqueId)
                              else null
                          // Negotiation may take seconds. Re-read policy after it, before any
                          // buffer is sent.
                          Bukkit.getScheduler()
                              .runTaskAsynchronously(
                                  plugin,
                                  Runnable {
                                    val prepared =
                                        if (useBuffer)
                                            runCatching {
                                                  plugin.playbackPreparation
                                                      .payload(audio, mode, manifest)
                                                      .get()
                                                      .payload
                                                }
                                                .getOrNull()
                                        else null
                                    val latest = plugin.songRepository.findById(songId)
                                    if (!plugin.isEnabled) return@Runnable
                                    Bukkit.getScheduler()
                                        .runTask(
                                            plugin,
                                            Runnable {
                                              if (!isCurrent()) return@Runnable
                                              if (
                                                  latest == null ||
                                                      latest.recordIdentity !=
                                                          song.recordIdentity ||
                                                      latest.fileName != song.fileName
                                              ) {
                                                viewer.sendMessage("§c楽曲が変更されました。画面を開き直してください。")
                                                return@Runnable
                                              }
                                              if (
                                                  (!(reviewPreview &&
                                                      viewer.hasPermission("oyasaimusic.admin")) &&
                                                      !SongAccess.canListen(
                                                          plugin,
                                                          viewer,
                                                          latest,
                                                      ))
                                              ) {
                                                viewer.sendMessage("§cこの楽曲を再生する権限がありません。")
                                                return@Runnable
                                              }
                                              startPlayback(prepared)
                                            },
                                        )
                                  },
                              )
                        }
                      },
                  )
            },
        )
  }

  /**
   * 下段「再生/一時停止」ボタン。 再生中のセッションが無くても、直前に再生していた曲([PlayerControllerState.nowPlayingSong])が
   * 残っていればそれを再生し直す（サヒュヤ氏の指示: 「再生が終了した後、もう一度下段の再生ボタンを 押したら再生できるように」。次の曲を再生するまでは最後に再生した曲を覚えておく）。
   */
  fun togglePlayPause(viewer: Player) {
    val state = plugin.controllerStateService.stateFor(viewer.uniqueId)
    if (state.activeSession?.isCancelled == true) {
      state.activeSession = null
      state.isPlaying = false
    }
    val session = state.activeSession
    if (session == null) {
      val lastSong = state.nowPlayingSong
      if (lastSong != null) {
        navigation.replay(viewer, lastSong)
      } else {
        viewer.sendMessage("§7再生中の曲がありません。曲を選んで再生してください。")
      }
      return
    }
    if (state.isPlaying) {
      plugin.playbackEngine.pause(session)
      state.isPlaying = false
      GuiFeedback.info(viewer, "一時停止しました。", NamedTextColor.YELLOW)
      presentation.schedulePauseAutoFinish(viewer, session)
    } else {
      presentation.cancelPauseAutoFinish(viewer.uniqueId)
      plugin.playbackEngine.resume(session)
      state.isPlaying = true
      GuiFeedback.info(viewer, "再生を再開しました。", NamedTextColor.GREEN)
    }
    menuManager.refreshCurrent(viewer.uniqueId)
  }

  /** 下段「再生中の曲」ボタン。再生中の曲の楽曲詳細画面を開く。 */
  fun openNowPlayingDetail(viewer: Player) {
    val song = plugin.controllerStateService.stateFor(viewer.uniqueId).nowPlayingSong
    if (song == null) {
      viewer.sendMessage("§7現在再生中の曲はありません。")
      return
    }
    menuManager.open(viewer, SongDetailScreen(plugin, menuManager, viewer, song))
  }

  fun toggleLoop(viewer: Player) {
    val state = plugin.controllerStateService.stateFor(viewer.uniqueId)
    state.cycleLoopMode()
    menuManager.refreshCurrent(viewer.uniqueId)
  }

  fun toggleShuffle(viewer: Player) {
    val state = plugin.controllerStateService.stateFor(viewer.uniqueId)
    state.toggleShuffleMode()
    menuManager.refreshCurrent(viewer.uniqueId)
  }

  /** 曲間の統一クールタイム（0.75秒）後に、ループ/シャッフル状態を再評価して遷移する。 */
  fun scheduleTrackTransition(viewer: Player, action: () -> Unit) {
    navigation.scheduleTrackTransition(viewer, action)
  }

  /** 設定変更直後に、再生中表示とボスバーを最新の題名・作者・レコード種別へ差し替える。 */
  fun applySongMetadataUpdate(updatedSong: Song) {
    presentation.applySongMetadataUpdate(updatedSong)
  }

  /** List context wins; standalone playback retains history navigation. */
  fun playPrevious(viewer: Player) {
    navigation.playPrevious(viewer)
  }

  /** Advance within the originating list, using its current shuffle mode. */
  fun playNext(viewer: Player) {
    navigation.playNext(viewer)
  }

  /**
   * 下段メディアコントローラーの共通クリック処理。各画面のonClickから呼び出す。 PREV_SONG/NEXT_SONG
   * はプレイヤーごとの試聴履歴を利用するため、一覧・詳細・コマンド試聴の いずれからでも前後の曲に移動できる。
   *
   * @return true = ここで処理した（呼び出し元は追加のswitch分岐が不要）
   */
  fun handleControllerClick(slot: Int, viewer: Player): Boolean {
    when (slot) {
      ControllerSlots.PLAY_PAUSE -> togglePlayPause(viewer)
      ControllerSlots.NOW_PLAYING -> openNowPlayingDetail(viewer)
      ControllerSlots.LOOP -> toggleLoop(viewer)
      ControllerSlots.SHUFFLE -> toggleShuffle(viewer)
      ControllerSlots.PREV_SONG -> playPrevious(viewer)
      ControllerSlots.NEXT_SONG -> playNext(viewer)
      else -> return false
    }
    return true
  }

  /**
   * Personal playback state intentionally survives a short disconnect. Adventure boss bars do not,
   * so a returning player must receive a fresh bar bound to the still-current session.
   */
  @EventHandler
  fun onPlayerJoin(event: PlayerJoinEvent) {
    val viewer = event.player
    presentation.restoreOnJoin(viewer)
  }

  @EventHandler
  fun onPlayerQuit(event: PlayerQuitEvent) {
    navigation.quit(event.player.uniqueId)
    presentation.hideNowPlayingBar(event.player)
    // 切断時は放置終了タイマーを破棄する（再接続 semantics は維持し、壁時計での終了は行わない）。
    presentation.cancelPauseAutoFinish(event.player.uniqueId)
    val session =
        plugin.controllerStateService.stateFor(event.player.uniqueId).activeSession ?: return
    // A reconnect creates a new client process/network generation with no buffered payload. Route
    // the remainder through vanilla if the player returns before this server session finishes.
    session.bufferedRecipients.remove(event.player.uniqueId)
    session.bufferCandidates.remove(event.player.uniqueId)
    session.ackPendingRecipients.remove(event.player.uniqueId)
    session.paperFallbackRecipients.remove(event.player.uniqueId)
    session.ackDeadlinesMillis.remove(event.player.uniqueId)
    plugin.ommtPlaybackClientRegistry.removeExpected(event.player.uniqueId, session.sessionId)
    presentation.hideNowPlayingBar(event.player)
  }
}
