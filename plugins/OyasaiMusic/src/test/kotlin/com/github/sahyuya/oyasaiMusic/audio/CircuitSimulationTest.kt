package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.audio.CircuitBlock.Note
import com.github.sahyuya.oyasaiMusic.audio.CircuitBlock.Other
import com.github.sahyuya.oyasaiMusic.audio.CircuitBlock.Repeater
import com.github.sahyuya.oyasaiMusic.audio.CircuitBlock.Source
import com.github.sahyuya.oyasaiMusic.audio.CircuitBlock.Wire
import com.github.sahyuya.oyasaiMusic.audio.CircuitDirection.EAST
import com.github.sahyuya.oyasaiMusic.audio.CircuitDirection.NORTH
import com.github.sahyuya.oyasaiMusic.audio.CircuitDirection.SOUTH
import com.github.sahyuya.oyasaiMusic.audio.CircuitDirection.WEST
import com.github.sahyuya.oyasaiMusic.audio.WireConnection.SIDE
import com.github.sahyuya.oyasaiMusic.audio.WireConnection.UP
import com.github.sahyuya.oyasaiMusic.model.NoteEvent
import kotlin.test.Test
import kotlin.test.assertEquals

/** Expected event lists were captured with CircuitRecorder at 49951b8e3, including tie order. */
class CircuitSimulationTest {
  private val eastWest = Wire(mapOf(EAST to SIDE, WEST to SIDE))
  private val stone = Other(isOccluding = true)

  @Test
  fun `straight dust and a fork preserve simultaneous note order`() {
    expect("straight", event(12, instrument = 6)) {
      place(0, Source())
      for (x in 1..5) place(x, eastWest)
      note(6, 12, instrument = 6)
    }
    expect("branch", event(2), event(8, instrument = 4)) {
      place(0, Source())
      place(1, eastWest)
      place(2, Wire(mapOf(WEST to SIDE, NORTH to SIDE, SOUTH to SIDE)))
      for (z in listOf(-1, 1)) place(2, Wire(mapOf(NORTH to SIDE, SOUTH to SIDE)), z = z)
      note(2, 2, z = -2)
      note(2, 8, z = 2, instrument = 4)
    }
  }

  @Test
  fun `the lower wire supplies the upward connection in either direction`() {
    expect("up", event(0), event(16)) {
      place(0, Source())
      note(-1, 0)
      place(1, Wire(mapOf(WEST to SIDE, EAST to UP)))
      place(2, eastWest, y = 1)
      note(3, 16, y = 1)
    }
    fun descending(lower: Wire): Layout.() -> Unit = {
      place(0, Source(), y = 1)
      note(-1, 0, y = 1)
      place(1, Wire(mapOf(WEST to SIDE)), y = 1)
      place(2, lower)
      note(3, 7)
    }
    expect("down", event(0), event(7), build = descending(Wire(mapOf(EAST to SIDE, WEST to UP))))
    expect("down-disconnected", event(0), build = descending(Wire(mapOf(EAST to SIDE))))
  }

  @Test
  fun `repeaters fire front then top then side and dust also reaches them immediately`() {
    fun path(x: Int, delay: Int): Layout.() -> Unit = {
      place(0, Source())
      note(-1, 0)
      if (x == 2) place(1, eastWest)
      place(x, Repeater(EAST, delay))
      note(x + 1, 24)
      note(x, 13, y = 1)
      note(x, 14, z = -1)
    }
    for ((delay, ms) in listOf(1 to 100, 2 to 200, 3 to 300, 4 to 400)) {
      val output = arrayOf(event(24, ms), event(13, ms), event(14, ms))
      expect("direct-$delay", event(0), *output, build = path(1, delay))
      expect(
          "dust-$delay",
          event(0),
          event(24),
          event(13),
          event(14),
          *output,
          build = path(2, delay),
      )
    }
  }

  @Test
  fun `only strong power through stone reaches the next wire`() {
    fun throughStone(input: CircuitBlock): Layout.() -> Unit = {
      place(0, Source())
      note(-1, 1)
      place(1, input)
      place(2, stone)
      note(2, 9, z = 1)
      place(3, eastWest)
      note(4, 19)
    }
    expect(
        "strong",
        event(1),
        event(9, 200),
        event(19, 200),
        build = throughStone(Repeater(EAST, 2)),
    )
    expect("weak", event(1), event(9), build = throughStone(eastWest))
  }

  @Test
  fun `buttons and levers also power their supports`() {
    // The snapshot has already resolved material and attachment into a support position.
    fun wall(support: CircuitPos?): Layout.() -> Unit = {
      place(0, Source(support))
      place(-1, stone)
      place(-2, eastWest)
      note(-3, 20)
      place(1, eastWest)
      note(2, 3)
    }
    expect("wall button", event(3), event(20), build = wall(CircuitPos(-1, 0, 0)))
    expect("wall lever", event(3), event(20), build = wall(CircuitPos(-1, 0, 0)))
    expect("wall torch", event(3), build = wall(null))
    expect("redstone block", event(3), build = wall(null))

    fun mounted(y: Int, support: CircuitPos?): Layout.() -> Unit = {
      place(0, Source(support))
      place(0, stone, y = y)
      note(-1, 10, y = y)
      note(1, 4)
    }
    expect("floor lever", event(4), event(10), build = mounted(-1, CircuitPos(0, -1, 0)))
    expect("ceiling button", event(4), event(10), build = mounted(1, CircuitPos(0, 1, 0)))
    expect("standing torch", event(4), build = mounted(-1, null))
  }

  @Test
  fun `adjacent notes chain horizontally but skip the layer above`() {
    expect("horizontal", event(21), event(5), event(6), event(8)) {
      place(0, Source())
      note(1, 21)
      note(2, 5)
      note(2, 6, z = -1)
      note(2, 8, z = 1)
      note(2, 17, y = 1)
    }
  }

  @Test
  fun `missing connections allow climbing and rescue only below half the notes`() {
    expect("none-normal", event(0), event(11)) {
      place(0, Source())
      note(-1, 0)
      place(1, Wire())
      place(2, Wire(), y = 1)
      note(3, 11, y = 1)
    }
    // Only the structural fallback traverses both stones to reach pitch 22.
    fun bridge(count: Int): Layout.() -> Unit = {
      place(0, Source())
      if (count > 1) note(-1, 0)
      place(1, Wire())
      place(2, stone)
      place(3, stone)
      note(4, 22)
      if (count > 2) note(5, 23)
    }
    expect("zero reached", event(22), build = bridge(1))
    expect("half reached", event(0), build = bridge(2))
    expect("below half reached", event(0), event(22), event(23), build = bridge(3))
  }

  @Test
  fun `fractional sign delays round after normalization and retain sound metadata`() {
    expect(
        "signs",
        NoteEvent(0, 4, 8, 71, -42, "test.bell", 4096L, 800),
        event(1, 63),
        NoteEvent(125, 6, 9, 23, 81, pitchCents = 900),
    ) {
      place(0, Source())
      note(-1, 1)
      place(0, Note(4, 8, -62.5, 71, -42, "test.bell", 4096L), z = 1)
      place(0, Note(6, 9, 62.5, 23, 81), z = -1)
    }
  }

  @Test
  fun `no source means no events`() {
    expect("empty") { note(0, 1) }
  }

  private fun event(pitch: Int, ms: Int = 0, instrument: Int = 0) =
      NoteEvent(ms, instrument, pitch.toByte(), 100, 0, pitchCents = pitch * 100)

  private fun expect(name: String, vararg events: NoteEvent, build: Layout.() -> Unit) {
    val snapshot = Layout().apply(build).snapshot()
    assertEquals(events.toList(), CircuitSimulation.record(snapshot), name)
  }

  private class Layout {
    private val cells = mutableMapOf<CircuitPos, CircuitBlock>()

    fun place(x: Int, block: CircuitBlock, y: Int = 0, z: Int = 0) {
      check(cells.put(CircuitPos(x, y, z), block) == null)
    }

    fun note(x: Int, pitch: Int, y: Int = 0, z: Int = 0, instrument: Int = 0) =
        place(x, Note(instrument, pitch.toByte()), y, z)

    fun snapshot(): CircuitSnapshot {
      val xs = cells.keys.minOf { it.x }..cells.keys.maxOf { it.x }
      val ys = cells.keys.minOf { it.y }..cells.keys.maxOf { it.y }
      val zs = cells.keys.minOf { it.z }..cells.keys.maxOf { it.z }
      val region =
          CircuitRegion(
              CircuitPos(xs.first, ys.first, zs.first),
              CircuitPos(xs.last, ys.last, zs.last),
          )
      val blocks = buildMap {
        for (x in xs) for (y in ys) for (z in zs) {
          val pos = CircuitPos(x, y, z)
          put(pos, cells[pos] ?: Other(isOccluding = false))
        }
      }
      return CircuitSnapshot(region, blocks)
    }
  }
}
