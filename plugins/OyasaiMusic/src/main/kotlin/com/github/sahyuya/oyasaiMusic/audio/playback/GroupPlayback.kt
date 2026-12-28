package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.OyasaiMusic
import com.github.sahyuya.oyasaiMusic.api.GroupPlaybackSession
import com.github.sahyuya.oyasaiMusic.api.OyasaiMusicApi
import com.github.sahyuya.oyasaiMusic.model.Song
import java.io.File
import java.util.UUID
import java.util.concurrent.ExecutionException
import java.util.concurrent.RejectedExecutionException
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent

internal class GroupTrack(val song: Song, val audio: PlaybackPreparation.Audio) {
  /** 左右の定位がある曲は立体音響で流す。通常再生では定位が無視される。 */
  val mode: PlaybackMode
    get() = if (song.supportsPositional) PlaybackMode.POSITIONAL else PlaybackMode.DEFAULT
}

/** グループ再生が使う読込・発音の窓口。 */
internal interface GroupPlaybackBackend {
  /** 非同期で読み込み、結果をメインスレッドで1回だけ [done] に渡す。読み込めなければ null。 */
  fun load(songId: Int, done: (GroupTrack?) -> Unit)

  /** `.oyasai` 形式のバイト列を変換する。結果の渡し方は曲IDの場合と同じ。 */
  fun load(oyasaiBytes: ByteArray, done: (GroupTrack?) -> Unit)

  fun warn(message: String)

  fun start(
      track: GroupTrack,
      listeners: Collection<Player>,
      onCompletion: () -> Unit,
  ): PlaybackSession

  fun addListener(session: PlaybackSession, player: Player)

  fun removeListener(session: PlaybackSession, playerId: UUID)

  fun stop(session: PlaybackSession)
}

/** 全セッションの所有者。プラグインの停止・reload・プレイヤーの退出をまとめて反映する。 */
internal class GroupPlaybackService(
    private val backend: GroupPlaybackBackend,
    private val isMainThread: () -> Boolean = Bukkit::isPrimaryThread,
) : OyasaiMusicApi, Listener {
  private val groups = linkedSetOf<Group>()
  private var closed = false

  internal val activeCount: Int
    get() = groups.size

  override fun startGroupPlayback(
      songId: Int,
      initialListeners: Collection<Player>,
      loop: Boolean,
  ): GroupPlaybackSession? {
    requireMainThread()
    if (closed || songId <= 0) return null
    return open(initialListeners, loop) { backend.load(songId, it) }
  }

  override fun startGroupPlayback(
      oyasaiBytes: ByteArray,
      initialListeners: Collection<Player>,
      loop: Boolean,
  ): GroupPlaybackSession? {
    requireMainThread()
    if (closed) return null
    if (oyasaiBytes.isEmpty()) {
      backend.warn("グループ再生の音源データが空です")
      return null
    }
    // 変換は別スレッドで行うため、呼び出し元が後から書き換えても影響しないよう複製する。
    val bytes = oyasaiBytes.copyOf()
    return open(initialListeners, loop) { backend.load(bytes, it) }
  }

  private fun open(
      initialListeners: Collection<Player>,
      loop: Boolean,
      load: ((GroupTrack?) -> Unit) -> Unit,
  ): GroupPlaybackSession {
    val group = Group(loop)
    initialListeners.forEach(group::addListener)
    groups += group
    load(group::onLoaded)
    return group
  }

  @EventHandler fun onQuit(event: PlayerQuitEvent) = removeEverywhere(event.player)

  internal fun removeEverywhere(player: Player) {
    groups.forEach { it.removeListener(player) }
  }

  /** 全セッションを止める。以後も新しい再生は受け付ける（reload 用）。 */
  fun stopAll() {
    groups.toList().forEach { it.stop() }
  }

  fun shutdown() {
    closed = true
    stopAll()
  }

  private fun requireMainThread() = check(isMainThread()) { "OyasaiMusicApi はメインスレッドから呼び出してください" }

  private inner class Group(private val loop: Boolean) : GroupPlaybackSession {
    private val listeners = linkedMapOf<UUID, Player>()
    private var playback: PlaybackSession? = null

    override var isActive = true
      private set

    override fun addListener(player: Player) {
      requireMainThread()
      if (!isActive || !player.isOnline) return
      listeners[player.uniqueId] = player
      playback?.let { backend.addListener(it, player) }
    }

    override fun removeListener(player: Player) {
      requireMainThread()
      if (listeners.remove(player.uniqueId) == null) return
      playback?.let { backend.removeListener(it, player.uniqueId) }
    }

    override fun stop() {
      requireMainThread()
      if (!isActive) return
      val current = playback
      finish()
      current?.let(backend::stop)
    }

    fun onLoaded(track: GroupTrack?) {
      // 準備中に停止された場合は、遅れて届いた結果を捨てる。
      if (!isActive) return
      if (track == null) finish() else play(track)
    }

    private fun play(track: GroupTrack) {
      playback =
          backend.start(track, listeners.values.toList()) {
            if (isActive) {
              playback = null
              if (loop) play(track) else finish()
            }
          }
    }

    private fun finish() {
      isActive = false
      playback = null
      listeners.clear()
      groups -= this
    }
  }
}

/** [PlaybackEngine] の環境BGM経路を使う実装。視聴数の通知は渡さないため、再生数や報酬には数えない。 */
internal class EngineGroupPlaybackBackend(private val plugin: OyasaiMusic) : GroupPlaybackBackend {
  override fun load(songId: Int, done: (GroupTrack?) -> Unit) =
      load("ID $songId", 1, done) { chordLimit, template ->
        val song = requireNotNull(plugin.songRepository.findById(songId.toLong())) { "曲がありません" }
        val file = File(plugin.audioDirectory, song.fileName)
        require(file.isFile) { "音源ファイルがありません: ${file.name}" }
        GroupTrack(song, plugin.playbackPreparation.audio(file, song, chordLimit, template).get())
      }

  override fun load(oyasaiBytes: ByteArray, done: (GroupTrack?) -> Unit) =
      load(".oyasai ${oyasaiBytes.size} bytes", 1, done) { chordLimit, template ->
        plugin.playbackPreparation.oyasaiTrack(oyasaiBytes, chordLimit, template).get()
      }

  override fun warn(message: String) = plugin.logger.warning(message)

  /** [prepare] は別スレッドで、和音の上限とパックのテンプレートを受け取って動く。 */
  private fun load(
      label: String,
      attempt: Int,
      done: (GroupTrack?) -> Unit,
      prepare: (Int, String?) -> GroupTrack,
  ) {
    val chordLimit = plugin.config.getInt("bedrock.chord-limit", 3)
    val template = plugin.resourcePackService.playbackTemplate()
    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              val result = runCatching {
                prepare(chordLimit, template).also {
                  require(it.audio.notes.isNotEmpty()) { "再生できる音符がありません" }
                }
              }
              if (!plugin.isEnabled) return@Runnable
              val error = result.exceptionOrNull()?.let { (it as? ExecutionException)?.cause ?: it }
              Bukkit.getScheduler()
                  .runTaskLater(
                      plugin,
                      Runnable {
                        if (error is RejectedExecutionException && attempt < MAX_ATTEMPTS) {
                          load(label, attempt + 1, done, prepare)
                        } else {
                          if (error != null)
                              warn("グループ再生の曲を読み込めませんでした ($label): ${error.message ?: error}")
                          done(result.getOrNull())
                        }
                      },
                      // 準備の待ち行列が満杯のときだけ、1秒空けて試し直す。
                      if (error is RejectedExecutionException) 20L else 0L,
                  )
            },
        )
  }

  override fun start(
      track: GroupTrack,
      listeners: Collection<Player>,
      onCompletion: () -> Unit,
  ): PlaybackSession =
      plugin.playbackEngine.play(
          song = track.song,
          notes = track.audio.notes,
          preparedAudio = track.audio,
          recipients = listeners,
          mode = track.mode,
          ambient = true,
          allowNoRecipients = true,
          onCompletion = { onCompletion() },
      )

  override fun addListener(session: PlaybackSession, player: Player) =
      plugin.playbackEngine.addRecipient(session, player)

  override fun removeListener(session: PlaybackSession, playerId: UUID) =
      plugin.playbackEngine.removeRecipient(session, playerId)

  override fun stop(session: PlaybackSession) = plugin.playbackEngine.stop(session)

  private companion object {
    const val MAX_ATTEMPTS = 5
  }
}
