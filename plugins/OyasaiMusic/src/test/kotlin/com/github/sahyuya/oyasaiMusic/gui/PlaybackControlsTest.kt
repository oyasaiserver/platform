package com.github.sahyuya.oyasaiMusic.gui

import com.github.sahyuya.oyasaiMusic.audio.PlaybackSession
import com.github.sahyuya.oyasaiMusic.audio.playbackTimeLabel
import com.github.sahyuya.oyasaiMusic.model.Song
import java.util.UUID
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PlaybackControlsTest {
  @Test
  fun `manual next advances a nonsequential list that would stop on completion`() {
    val order = ListPlaybackOrder(listOf(7L, 7L, 3L))
    order.select(7L)
    assertNull(order.next(false, false, false, autoAdvance = false))
    assertEquals(7L, order.current)
    assertEquals(3L, order.next(false, false, false, autoAdvance = true))
    assertNull(order.next(false, false, false, autoAdvance = true))
    assertEquals(7L, order.previous())
    assertEquals(3L, order.previous())
  }

  @Test
  fun `single repeat keeps the selection and list repeat wraps at the end`() {
    val order = ListPlaybackOrder(listOf(7L, 3L))
    order.select(3L)
    assertEquals(3L, order.next(false, false, repeatSingle = true, autoAdvance = true))
    assertEquals(7L, order.next(false, true, false, autoAdvance = false))
  }

  @Test
  fun `list shuffle counts the selected track and refills after all distinct tracks`() {
    val order = ListPlaybackOrder(listOf(1L, 2L, 3L, 2L, 4L), Random(42))
    fun draw() = assertNotNull(order.next(true, true, false, autoAdvance = false))
    order.select(2L)
    assertEquals(setOf(1L, 3L, 4L), List(3) { draw() }.toSet())
    assertEquals(setOf(1L, 2L, 3L, 4L), List(4) { draw() }.toSet())
  }

  @Test
  fun `shuffle alone keeps playing and avoids immediate repeats when possible`() {
    val order = ListPlaybackOrder(listOf(1L, 2L, 3L), Random(42))
    order.select(1L)
    repeat(12) {
      val previous = order.current
      val next = assertNotNull(order.next(true, false, false, autoAdvance = false))
      assertNotEquals(previous, next)
    }
    val single = ListPlaybackOrder(listOf(5L))
    single.select(5L)
    assertEquals(5L, single.next(true, false, false, autoAdvance = false))
  }

  @Test
  fun `list repeat allows shuffle while single repeat and shuffle clear one another`() {
    val state = PlayerControllerState()
    state.toggleShuffleMode()
    state.cycleLoopMode()
    assertEquals(LoopMode.LIST, state.loopMode)
    assertTrue(state.shuffle)
    state.cycleLoopMode()
    assertEquals(LoopMode.SINGLE, state.loopMode)
    assertFalse(state.shuffle)
    state.toggleShuffleMode()
    assertEquals(LoopMode.OFF, state.loopMode)
    assertTrue(state.shuffle)
  }

  @Test
  fun `only a new song id replaces forward history and advances the index`() {
    val state = PlayerControllerState()
    state.rememberSong(song(1L))
    state.rememberSong(song(1L).copy(title = "Renamed"))
    assertEquals(listOf(song(1L)), state.listeningHistory)
    assertEquals(0, state.listeningHistoryIndex)

    for (id in 2L..4L) state.rememberSong(song(id))
    state.listeningHistoryIndex = 1
    state.rememberSong(song(2L))
    assertEquals(4, state.listeningHistory.size)
    assertEquals(1, state.listeningHistoryIndex)

    state.rememberSong(song(5L))
    assertEquals(listOf(song(1L), song(2L), song(5L)), state.listeningHistory)
    assertEquals(2, state.listeningHistoryIndex)
  }

  @Test
  fun `timeout only accepts the same session while it remains paused`() {
    val state = PlayerControllerState()
    val id = UUID(0L, 2L)
    val session = PlaybackSession(id, song(1L), initialRecipients = emptyList())
    assertNull(state.pausedSessionForTimeout(id))

    state.activeSession = session
    state.isPlaying = true
    assertNull(state.pausedSessionForTimeout(id))
    session.markPaused()
    assertNull(state.pausedSessionForTimeout(id))
    state.isPlaying = false
    assertNull(state.pausedSessionForTimeout(UUID(0L, 1L)))
    assertSame(session, state.pausedSessionForTimeout(id))

    session.markResumed()
    assertNull(state.pausedSessionForTimeout(id))
    session.markPaused()
    session.cancel()
    assertNull(state.pausedSessionForTimeout(id))
  }

  @Test
  fun `time label clamps position and duration and truncates fractional seconds`() {
    assertEquals("[00:00 / 00:00]", playbackTimeLabel(1000L, -1L))
    assertEquals("[00:00 / 01:00]", playbackTimeLabel(-1L, 60000L))
    assertEquals("[00:59 / 01:00]", playbackTimeLabel(59999L, 60000L))
    assertEquals("[01:00 / 01:00]", playbackTimeLabel(61000L, 60000L))
  }

  private fun song(id: Long) =
      Song(
          id = id,
          authorUuid = UUID(0L, 1L),
          title = "Track $id",
          createdAt = 0L,
          bpm = 120,
          recordMaterial = "MUSIC_DISC_13",
          fileName = "$id.bin",
      )
}
