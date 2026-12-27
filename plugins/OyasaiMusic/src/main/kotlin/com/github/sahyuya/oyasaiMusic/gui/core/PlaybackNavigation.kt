package com.github.sahyuya.oyasaiMusic.gui

import com.github.sahyuya.oyasaiMusic.OyasaiMusic
import com.github.sahyuya.oyasaiMusic.model.Song
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.scheduler.BukkitTask

internal class PlaybackNavigation(
    private val plugin: OyasaiMusic,
    private val play:
        (
            viewer: Player,
            song: Song,
            onCompletion: (() -> Unit)?,
            rememberInHistory: Boolean,
        ) -> Unit,
) {
  companion object {
    private const val TRACK_TRANSITION_TICKS = 15L // 0.75秒
  }

  private class ListContext(var key: Any, var order: ListPlaybackOrder, val sequential: Boolean) {
    lateinit var completion: () -> Unit
    var updateGeneration = 0L
  }

  private val lists = mutableMapOf<UUID, ListContext>()
  private val requests = mutableMapOf<UUID, Long>()
  private var requestSerial = 0L
  private val transitions = mutableMapOf<UUID, BukkitTask>()

  fun beginRequest(id: UUID): Long {
    transitions.remove(id)?.cancel()
    plugin.resourcePackService.discardPendingPlayback(id)
    return (++requestSerial).also { requests[id] = it }
  }

  fun isCurrent(id: UUID, request: Long): Boolean = requests[id] == request

  fun detachUnlessCurrent(id: UUID, onCompletion: (() -> Unit)?) {
    if (onCompletion !== lists[id]?.completion) lists.remove(id)
  }

  fun quit(id: UUID) {
    transitions.remove(id)?.cancel()
    lists.remove(id)
    requests.remove(id)
  }

  fun shutdown() {
    transitions.values.forEach { it.cancel() }
    transitions.clear()
    lists.clear()
    requests.clear()
  }

  fun replay(viewer: Player, lastSong: Song) {
    val context = lists[viewer.uniqueId]
    if (context != null && lastSong.id in context.order.ids) {
      playListSong(
          viewer,
          context,
          requireNotNull(lastSong.id),
          lastSong.recordIdentity,
      )
    } else play(viewer, lastSong, null, true)
  }

  /** Load the complete originating list once per selection, off the game thread. */
  fun playList(
      viewer: Player,
      selected: Song,
      key: Any,
      sequential: Boolean = false,
      loader: () -> List<Long>,
  ) {
    val id = viewer.uniqueId
    val existing = lists[id]
    if (existing?.key == key && selected.id in existing.order.ids) {
      existing.order.select(requireNotNull(selected.id))
      playListSong(viewer, existing, requireNotNull(selected.id), selected.recordIdentity)
      return
    }
    val generation = beginRequest(id)
    lists.remove(id)
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val order =
                  try {
                    ListPlaybackOrder(loader())
                  } catch (e: Exception) {
                    plugin.logger.warning("楽曲一覧の読み込みに失敗しました: " + e.javaClass.simpleName)
                    ListPlaybackOrder(emptyList())
                  }
              if (!plugin.isEnabled) return@Runnable
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        if (!viewer.isOnline || requests[id] != generation) return@Runnable
                        val selectedId = selected.id
                        if (selectedId == null || selectedId !in order.ids) {
                          viewer.sendMessage("§cこの楽曲は現在の一覧から再生できません。")
                          return@Runnable
                        }
                        val context = ListContext(key, order, sequential)
                        lists[id] = context
                        context.completion = {
                          if (lists[id] === context)
                              scheduleTrackTransition(viewer) {
                                if (lists[id] === context) advanceList(viewer, context)
                              }
                        }
                        context.order.select(selectedId)
                        playListSong(viewer, context, selectedId, selected.recordIdentity)
                      },
                  )
            },
        )
  }

  /** Reset the shuffle bag after an explicit sort/edit, without restarting the current song. */
  fun updateList(viewer: Player, oldKey: Any, newKey: Any, loader: () -> List<Long>) {
    val id = viewer.uniqueId
    val context = lists[id]?.takeIf { it.key == oldKey } ?: return
    context.key = newKey
    val updateGeneration = ++context.updateGeneration
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val replacement =
                  try {
                    ListPlaybackOrder(loader())
                  } catch (e: Exception) {
                    plugin.logger.warning("再生リストの更新に失敗しました: " + e.javaClass.simpleName)
                    return@Runnable
                  }
              if (!plugin.isEnabled) return@Runnable
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        if (
                            !viewer.isOnline ||
                                lists[id] !== context ||
                                context.key != newKey ||
                                context.updateGeneration != updateGeneration
                        )
                            return@Runnable
                        context.order.current
                            ?.takeIf { it in replacement.ids }
                            ?.let(replacement::select)
                        context.order = replacement
                      },
                  )
            },
        )
  }

  private fun advanceList(viewer: Player, context: ListContext, manual: Boolean = false) {
    val state = plugin.controllerStateService.stateFor(viewer.uniqueId)
    val next =
        context.order.next(
            state.shuffle,
            state.loopMode == LoopMode.LIST,
            !manual && state.loopMode == LoopMode.SINGLE,
            manual || context.sequential,
        ) ?: return
    playListSong(viewer, context, next)
  }

  private fun playListSong(
      viewer: Player,
      context: ListContext,
      songId: Long,
      expectedIdentity: String? = null,
  ) {
    val id = viewer.uniqueId
    val generation = beginRequest(id)
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val song = plugin.songRepository.findById(songId)
              if (!plugin.isEnabled) return@Runnable
              Bukkit.getScheduler()
                  .runTask(
                      plugin,
                      Runnable {
                        if (!viewer.isOnline || requests[id] != generation || lists[id] !== context)
                            return@Runnable
                        if (
                            song == null ||
                                (expectedIdentity != null &&
                                    song.recordIdentity != expectedIdentity) ||
                                !SongAccess.canListen(plugin, viewer, song)
                        ) {
                          lists.remove(id)
                          viewer.sendMessage("§7楽曲が削除・変更されたか、再生できなくなったため、リスト再生を終了しました。")
                          return@Runnable
                        }
                        play(viewer, song, context.completion, true)
                      },
                  )
            },
        )
  }

  /** 曲間の統一クールタイム（0.75秒）後に、ループ/シャッフル状態を再評価して遷移する。 */
  fun scheduleTrackTransition(viewer: Player, action: () -> Unit) {
    val id = viewer.uniqueId
    val generation = requests[id]
    transitions.remove(id)?.cancel()
    transitions[id] =
        Bukkit.getScheduler()
            .runTaskLater(
                plugin,
                Runnable {
                  transitions.remove(id)
                  if (viewer.isOnline && requests[id] == generation) action()
                },
                TRACK_TRANSITION_TICKS,
            )
  }

  /** List context wins; standalone playback retains history navigation. */
  fun playPrevious(viewer: Player) {
    val context = lists[viewer.uniqueId]
    if (context != null) {
      context.order.previous()?.let { playListSong(viewer, context, it) }
    } else moveInHistory(viewer, -1, "前の曲はありません")
  }

  /** Advance within the originating list, using its current shuffle mode. */
  fun playNext(viewer: Player) {
    val context = lists[viewer.uniqueId]
    if (context != null) advanceList(viewer, context, manual = true)
    else moveInHistory(viewer, 1, "次の曲はありません")
  }

  private fun moveInHistory(viewer: Player, direction: Int, noSongMessage: String) {
    val state = plugin.controllerStateService.stateFor(viewer.uniqueId)
    val targetIndex = state.listeningHistoryIndex + direction
    val target = state.listeningHistory.getOrNull(targetIndex)
    if (target == null) {
      GuiFeedback.invalid(viewer, noSongMessage)
      return
    }
    state.listeningHistoryIndex = targetIndex
    play(viewer, target, null, false)
  }
}

internal fun PlayerControllerState.rememberSong(song: Song) {
  // 同じ曲を再生/再開しただけなら履歴を重複させない。
  if (listeningHistory.getOrNull(listeningHistoryIndex)?.id == song.id) return
  if (listeningHistoryIndex < listeningHistory.lastIndex) {
    listeningHistory.subList(listeningHistoryIndex + 1, listeningHistory.size).clear()
  }
  listeningHistory += song
  listeningHistoryIndex = listeningHistory.lastIndex
}
