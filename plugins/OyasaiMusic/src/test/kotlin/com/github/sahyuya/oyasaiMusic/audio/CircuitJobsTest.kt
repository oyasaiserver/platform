package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.db.DatabaseManager
import com.github.sahyuya.oyasaiMusic.db.SongRepository
import com.github.sahyuya.oyasaiMusic.gui.PendingRecording
import com.github.sahyuya.oyasaiMusic.model.Song
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

class CircuitJobsTest {
  private val id = UUID(0, 1)
  private val selected =
      Song(
          id = 4L,
          authorUuid = id,
          title = "first",
          createdAt = 0L,
          bpm = 120,
          recordMaterial = "MUSIC_DISC_13",
          fileName = "first.bin",
          recordIdentity = "identity",
      )
  private val target = RecordingReplacementTarget(4L, selected.fileName, selected.recordIdentity)
  private val source = CircuitPos(0, 0, 0)
  private val note = CircuitPos(1, 0, 0)
  private val snapshot =
      CircuitSnapshot(
          CircuitRegion(source, note),
          mapOf(source to CircuitBlock.Source(), note to CircuitBlock.Note(0, 1)),
      )

  /** Run each scheduled step explicitly so cancellation can occur at a precise boundary. */
  private inner class Queue {
    val jobs = CircuitJobs()
    val workers = ArrayDeque<Runnable>()
    val main = ArrayDeque<Runnable>()
    val events = mutableListOf<String>()
    var current: Song? = selected
    var allowed = true
    var rejectWorker = false
    var rejectMain = false
    var onWorker = false

    fun submit(
        name: String = "first",
        capture: () -> CircuitSnapshot = { snapshot },
        beforeWrite: () -> Unit = {},
    ) =
        jobs.submit(
            playerId = id,
            enabled = { true },
            worker = {
              check(!onWorker && !rejectWorker)
              workers.addLast(it)
            },
            main = {
              check(onWorker && !rejectMain)
              main.addLast(it)
            },
            capture = {
              check(!onWorker)
              capture()
            },
            eligible = { !onWorker && allowed },
            targetCurrent = { !onWorker && target.matches(current) },
            onError = { events += "error" },
            onEmpty = { events += "empty" },
            save = { ticket, notes ->
              check(onWorker && notes.size == 1)
              beforeWrite()
              check(ticket.isCurrent())
              events += "write:$name"
              name
            },
            onCommitted = { events += "apply:$it" },
            onSaved = { result, count ->
              check(!onWorker && count == 1)
              events += result.fold({ "notify:$it" }, { "failure" })
            },
        )

    fun work() {
      onWorker = true
      try {
        workers.removeFirst().run()
      } finally {
        onWorker = false
      }
    }

    fun deliver() = main.removeFirst().run()

    fun drain() {
      while (workers.isNotEmpty() || main.isNotEmpty()) {
        if (workers.isNotEmpty()) work()
        if (main.isNotEmpty()) deliver()
      }
    }
  }

  @Test
  fun `quit before calculation delivery or save prevents persistence`() {
    for (step in 0..2) {
      val queue = Queue()
      val ticket = requireNotNull(queue.submit())
      if (step >= 1) queue.work()
      if (step >= 2) queue.deliver()
      queue.jobs.cancel(id)
      queue.drain()
      assertFalse(ticket.isCurrent())
      assertTrue(queue.events.isEmpty())
    }
  }

  @Test
  fun `an older queued result cannot release its successor`() {
    val queue = Queue()
    queue.submit()
    queue.work()
    val successor = requireNotNull(queue.submit("second"))
    queue.deliver()
    assertTrue(successor.isCurrent())
    queue.drain()
    assertEquals(listOf("write:second", "apply:second", "notify:second"), queue.events)
    assertFalse(successor.isCurrent())
  }

  @Test
  fun `a new request during file preparation suppresses the old database write`() {
    val queue = Queue()
    queue.submit(
        beforeWrite = {
          queue.onWorker = false
          queue.submit("second")
          queue.onWorker = true
        }
    )
    queue.drain()
    assertEquals(listOf("write:second", "apply:second", "notify:second"), queue.events)
  }

  @Test
  fun `shutdown invalidates queued work and cannot be undone by re-enabling`() {
    for (step in 0..3) {
      val queue = Queue()
      val ticket = requireNotNull(queue.submit())
      if (step >= 1) queue.work()
      if (step >= 2) queue.deliver()
      if (step >= 3) queue.work()
      queue.jobs.shutdown()
      assertNull(queue.submit("late"))
      queue.drain()
      assertFalse(ticket.isCurrent())
      assertEquals(if (step == 3) listOf("write:first") else emptyList(), queue.events)
    }
  }

  @Test
  fun `lost access deleted song reused id and replaced audio all suppress saving`() {
    for (song in
        listOf(
            null,
            selected.copy(id = 5L),
            selected.copy(recordIdentity = "new"),
            selected.copy(fileName = "new.bin"),
            selected,
        )) {
      val queue = Queue()
      val ticket = requireNotNull(queue.submit())
      queue.work()
      queue.current = song
      queue.allowed = song != selected
      queue.deliver()
      assertTrue(queue.workers.isEmpty())
      assertEquals(if (queue.allowed) listOf("failure") else emptyList(), queue.events)
      assertFalse(ticket.isCurrent())
    }
  }

  @Test
  fun `a committed change is shared after supersession without overwriting newer settings`() {
    val queue = Queue()
    queue.submit()
    queue.work()
    queue.deliver()
    queue.work()
    queue.submit("second")
    queue.deliver()
    assertEquals(listOf("write:first", "apply:first"), queue.events)
    val saved = selected.copy(fileName = "saved.bin", supportsPositional = true)
    queue.current = saved
    queue.drain()
    assertEquals(listOf("write:first", "apply:first", "failure"), queue.events)
    val edited = selected.copy(title = "edited")
    assertEquals(saved.copy(title = "edited"), target.committedUpdate(selected, edited, saved))
    assertNull(target.committedUpdate(selected, selected.copy(fileName = "new.bin"), saved))
    assertNull(target.committedUpdate(selected, selected.copy(recordIdentity = "new"), saved))
  }

  @Test
  fun `updates after leaving the screen never restore deleted or replaced audio`() {
    val pending = PendingRecording(selected)
    val saved = selected.copy(fileName = "saved.bin")
    pending.update(selected.copy(id = 9L), false)
    pending.update(selected.copy(recordIdentity = "other"), true)
    assertEquals(selected, pending.current)
    pending.update(selected.copy(title = "edited"), false)
    assertEquals(
        saved.copy(title = "edited"),
        target.committedUpdate(selected, pending.current, saved),
    )
    pending.update(selected.copy(fileName = "replaced.bin"), false)
    assertNull(target.committedUpdate(selected, pending.current, saved))
    pending.update(selected, true)
    pending.update(selected, false)
    assertNull(pending.current)
    assertNull(target.committedUpdate(selected, pending.current, saved))
  }

  @Test
  fun `empty capture and simulation failures release their tickets`() {
    val queue = Queue()
    val empty = queue.submit(capture = { snapshot.copy(blocks = emptyMap()) })
    queue.drain()
    assertFalse(requireNotNull(empty).isCurrent())
    val failed = queue.submit(capture = { error("capture") })
    assertFalse(requireNotNull(failed).isCurrent())
    val invalid =
        queue.submit(
            capture = {
              snapshot.copy(blocks = snapshot.blocks + (note to CircuitBlock.Note(0, 25)))
            }
        )
    queue.drain()
    assertFalse(requireNotNull(invalid).isCurrent())
    assertEquals(listOf("empty", "error", "error"), queue.events)
  }

  @Test
  fun `scheduler rejection and save errors leave no active ticket`() {
    val queue = Queue()
    queue.rejectWorker = true
    assertFalse(requireNotNull(queue.submit()).isCurrent())
    queue.rejectWorker = false
    queue.rejectMain = true
    val rejected = requireNotNull(queue.submit())
    assertFailsWith<IllegalStateException> { queue.work() }
    assertFalse(rejected.isCurrent())
    queue.rejectMain = false
    val failed = requireNotNull(queue.submit(beforeWrite = { error("cannot write") }))
    queue.drain()
    assertFalse(failed.isCurrent())
    assertEquals(listOf("error", "failure"), queue.events)
  }

  @Test
  fun `invalidation during a write rolls back the nested repository transaction`(
      @TempDir dir: Path
  ) {
    val db = DatabaseManager(dir.resolve("music.db").toFile())
    db.connect()
    try {
      val songs = SongRepository(db)
      val queue = Queue()
      val ticket = requireNotNull(queue.submit())
      var inserted: Long? = null
      assertFailsWith<CancellationException> {
        ticket.persist(db) {
          inserted = songs.insertDraft(id, "pending", 120, "MUSIC_DISC_13", 0, "pending.bin")
          queue.jobs.cancel(id)
        }
      }
      assertNull(songs.findById(requireNotNull(inserted)))
      var called = false
      assertFailsWith<CancellationException> { ticket.persist(db) { called = true } }
      assertFalse(called)
    } finally {
      db.close()
    }
  }
}
