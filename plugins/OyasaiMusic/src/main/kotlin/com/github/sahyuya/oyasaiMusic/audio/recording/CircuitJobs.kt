package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.db.DatabaseManager
import com.github.sahyuya.oyasaiMusic.model.NoteEvent
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** プレイヤーごとに、新規下書きと各差し替え先でそれぞれ最新の回路録音だけを有効にする。 */
internal class CircuitJobs {
  // ファイル名は同じ曲でも変わるので、保存時の照合にだけ使う。
  data class Key(val playerId: UUID, val songId: Long?, val recordIdentity: String?) {
    constructor(
        playerId: UUID,
        target: RecordingReplacementTarget?,
    ) : this(playerId, target?.songId, target?.recordIdentity)
  }

  private val active = ConcurrentHashMap<Key, Ticket>()
  @Volatile private var closed = false

  inner class Ticket(private val key: Key, private val enabled: () -> Boolean) {
    /** ファイル書き込み中にも失効するため、DBへの保存直前にもう一度確認する。 */
    fun isCurrent(): Boolean = enabled() && !closed && active[key] === this

    /** DB の空き待ちや SQL 実行中に失効したら、外側のトランザクションを確定しない。 */
    fun <T> persist(db: DatabaseManager, write: () -> T): T = db.transaction {
      if (!isCurrent()) throw java.util.concurrent.CancellationException()
      val saved = write()
      if (!isCurrent()) throw java.util.concurrent.CancellationException()
      saved
    }

    fun release() {
      active.remove(key, this)
    }
  }

  fun cancelReplacement(playerId: UUID, target: RecordingReplacementTarget) {
    active.remove(Key(playerId, target))
  }

  fun cancel(playerId: UUID) {
    active.keys.removeIf { it.playerId == playerId }
  }

  fun shutdown() {
    closed = true
    active.clear()
  }

  /** 開始・中止はメインスレッドで行う。ワーカーが触れるのは取得済みの値と保存処理だけ。 */
  fun <T> submit(
      playerId: UUID,
      target: RecordingReplacementTarget? = null,
      enabled: () -> Boolean,
      worker: (Runnable) -> Unit,
      main: (Runnable) -> Unit,
      capture: () -> CircuitSnapshot,
      eligible: () -> Boolean,
      targetCurrent: () -> Boolean = { true },
      onError: (Throwable) -> Unit,
      onEmpty: () -> Unit,
      save: (Ticket, List<NoteEvent>) -> T,
      onCommitted: (T) -> Unit = {},
      onSaved: (Result<T>, Int) -> Unit,
  ): Ticket? {
    if (closed || !enabled()) return null
    val key = Key(playerId, target)
    val ticket = Ticket(key, enabled)
    active[key] = ticket

    fun <R> dispatch(work: () -> R, done: (Result<R>) -> Unit) {
      val task = Runnable {
        if (!ticket.isCurrent()) {
          ticket.release()
          return@Runnable
        }
        val result = runCatching(work)
        if (closed || !enabled()) {
          ticket.release()
          return@Runnable
        }
        try {
          main(Runnable { done(result) })
        } catch (error: Exception) {
          ticket.release()
          throw error
        }
      }
      try {
        worker(task)
      } catch (error: Exception) {
        done(Result.failure(error))
      }
    }

    fun analyzed(result: Result<List<NoteEvent>>) {
      var saving = false
      try {
        if (!ticket.isCurrent() || !eligible()) return
        val notes = result.getOrElse {
          onError(it)
          return
        }
        if (notes.isEmpty()) {
          onEmpty()
          return
        }
        if (!targetCurrent()) {
          onSaved(Result.failure(IllegalStateException("置換先の楽曲または音源が変更されました。")), notes.size)
          return
        }
        // 権限は保存を依頼する時点でメインスレッドから確認。ワーカーでは Bukkit に問い合わせない。
        dispatch({ save(ticket, notes) }) { saved ->
          try {
            if (closed || !enabled()) return@dispatch
            // 確定済みの差し替えは次の録音開始後も共有する。本人への通知は最新の依頼だけ。
            val notify = ticket.isCurrent() && eligible()
            saved.onSuccess(onCommitted)
            if (notify) onSaved(saved, notes.size)
          } finally {
            ticket.release()
          }
        }
        saving = true
      } finally {
        if (!saving) ticket.release()
      }
    }

    val snapshot =
        try {
          capture()
        } catch (error: Exception) {
          analyzed(Result.failure(error))
          return ticket
        }
    dispatch({ CircuitSimulation.record(snapshot) }, ::analyzed)
    return ticket
  }
}
