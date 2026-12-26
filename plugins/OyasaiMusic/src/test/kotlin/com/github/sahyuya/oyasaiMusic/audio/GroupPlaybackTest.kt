package com.github.sahyuya.oyasaiMusic.audio

import com.github.sahyuya.oyasaiMusic.api.OyasaiMusicApi
import com.github.sahyuya.oyasaiMusic.model.NoteEvent
import com.github.sahyuya.oyasaiMusic.model.Song
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.lang.reflect.Proxy
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.bukkit.Bukkit
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import org.bukkit.scheduler.BukkitScheduler
import org.bukkit.scheduler.BukkitTask
import org.junit.jupiter.api.io.TempDir

class GroupPlaybackTest {
  @TempDir lateinit var directory: Path

  private val song =
      Song(
          id = 7,
          authorUuid = UUID.randomUUID(),
          title = "Group",
          createdAt = 0,
          bpm = 120,
          recordMaterial = "MUSIC_DISC_13",
          fileName = "group.bin",
      )
  private val note = NoteEvent(0, 0, 12, 80, 0)
  private val track =
      GroupTrack(
          song,
          PlaybackPreparation.Audio(
              "key",
              listOf(note),
              listOf(0 to note),
              setOf(0),
              0,
              0,
              emptyMap(),
          ),
      )

  private inner class FakeBackend : GroupPlaybackBackend {
    val loads = mutableListOf<(GroupTrack?) -> Unit>()
    val byteLoads = mutableListOf<ByteArray>()
    val warnings = mutableListOf<String>()
    val started = mutableListOf<PlaybackSession>()
    val completions = mutableListOf<() -> Unit>()
    val stopped = mutableListOf<PlaybackSession>()

    override fun load(songId: Int, done: (GroupTrack?) -> Unit) {
      loads += done
    }

    override fun load(oyasaiBytes: ByteArray, done: (GroupTrack?) -> Unit) {
      byteLoads += oyasaiBytes
      loads += done
    }

    override fun warn(message: String) {
      warnings += message
    }

    override fun start(
        track: GroupTrack,
        listeners: Collection<Player>,
        onCompletion: () -> Unit,
    ): PlaybackSession {
      completions += onCompletion
      return PlaybackSession(song = track.song, initialRecipients = listeners).also {
        started += it
      }
    }

    override fun addListener(session: PlaybackSession, player: Player) {
      session.recipients += player.uniqueId
    }

    override fun removeListener(session: PlaybackSession, playerId: UUID) {
      session.recipients -= playerId
    }

    override fun stop(session: PlaybackSession) {
      stopped += session
    }
  }

  private val backend = FakeBackend()
  private val service = GroupPlaybackService(backend) { true }

  private inline fun <reified T> proxy(crossinline answer: (String, Array<Any?>) -> Any?): T =
      Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { self, method, args
        ->
        when (method.name) {
          "equals" -> self === args[0]
          "hashCode" -> System.identityHashCode(self)
          "toString" -> T::class.java.simpleName
          else -> answer(method.name, args ?: emptyArray())
        }
      } as T

  private fun player(online: Boolean = true): Player {
    val id = UUID.randomUUID()
    return proxy { name, _ ->
      when (name) {
        "getUniqueId" -> id
        "isOnline" -> online
        else -> error("Unexpected Player.$name")
      }
    }
  }

  @Test
  fun `listeners changed while preparing are used when playback starts`() {
    val early = player()
    val leaver = player()
    val late = player()
    val session =
        assertNotNull(service.startGroupPlayback(7, listOf(early, leaver, player(online = false))))
    session.removeListener(leaver)
    session.addListener(late)
    assertTrue(session.isActive)
    assertTrue(backend.started.isEmpty())
    backend.loads.single()(track)
    assertEquals(setOf(early.uniqueId, late.uniqueId), backend.started.single().recipients)
  }

  @Test
  fun `late and leaving listeners join and leave the running playback`() {
    val first = player()
    val late = player()
    val session = assertNotNull(service.startGroupPlayback(7, listOf(first)))
    backend.loads.single()(track)
    session.addListener(late)
    assertEquals(setOf(first.uniqueId, late.uniqueId), backend.started.single().recipients)
    session.removeListener(first)
    assertEquals(setOf(late.uniqueId), backend.started.single().recipients)
  }

  @Test
  fun `stopping while preparing discards the late result`() {
    val session = assertNotNull(service.startGroupPlayback(7, listOf(player())))
    session.stop()
    session.stop()
    backend.loads.single()(track)
    session.addListener(player())
    assertFalse(session.isActive)
    assertTrue(backend.started.isEmpty())
    assertTrue(backend.stopped.isEmpty())
    assertEquals(0, service.activeCount)
  }

  @Test
  fun `missing song ends the session and invalid id returns null`() {
    assertNull(service.startGroupPlayback(0, emptyList()))
    val session = assertNotNull(service.startGroupPlayback(404, listOf(player())))
    backend.loads.single()(null)
    assertFalse(session.isActive)
    assertEquals(0, service.activeCount)
  }

  @Test
  fun `completion ends a single playback`() {
    val session = assertNotNull(service.startGroupPlayback(7, listOf(player())))
    backend.loads.single()(track)
    backend.completions.single()()
    assertFalse(session.isActive)
    assertEquals(0, service.activeCount)
  }

  @Test
  fun `loop restarts for the current listeners until stopped`() {
    val first = player()
    val late = player()
    val session = assertNotNull(service.startGroupPlayback(7, listOf(first), loop = true))
    backend.loads.single()(track)
    session.addListener(late)
    session.removeListener(first)
    backend.completions[0]()
    assertTrue(session.isActive)
    assertEquals(1, backend.loads.size)
    assertEquals(setOf(late.uniqueId), backend.started[1].recipients)
    session.stop()
    assertEquals(listOf(backend.started[1]), backend.stopped)
    backend.completions[1]()
    assertEquals(2, backend.started.size)
  }

  @Test
  fun `quitting player leaves every session and is not used by a pending one`() {
    val quitter = player()
    val stayer = player()
    service.startGroupPlayback(7, listOf(quitter, stayer))
    service.startGroupPlayback(7, listOf(quitter, stayer))
    backend.loads[0](track)
    service.removeEverywhere(quitter)
    backend.loads[1](track)
    backend.started.forEach { assertEquals(setOf(stayer.uniqueId), it.recipients) }
  }

  @Test
  fun `reload stops everything but only shutdown refuses new playback`() {
    val playing = assertNotNull(service.startGroupPlayback(7, listOf(player()), loop = true))
    val preparing = assertNotNull(service.startGroupPlayback(7, listOf(player())))
    backend.loads[0](track)
    service.stopAll()
    backend.loads[1](track)
    assertFalse(playing.isActive)
    assertFalse(preparing.isActive)
    assertEquals(backend.started.toList(), backend.stopped.toList())
    assertEquals(0, service.activeCount)
    assertNotNull(service.startGroupPlayback(7, emptyList()))
    service.shutdown()
    assertEquals(0, service.activeCount)
    assertNull(service.startGroupPlayback(7, emptyList()))
  }

  @Test
  fun `calls from another thread are rejected`() {
    assertFailsWith<IllegalStateException> {
      GroupPlaybackService(backend) { false }.startGroupPlayback(7, emptyList())
    }
  }

  /** OYMI の1ファイル分。[notes] は通常の音符だけを受け付ける。 */
  private fun oymi(version: Int, notes: List<NoteEvent>, bpm: Int = 90): ByteArray {
    val sounds =
        when (version) {
          2 -> ""","customSounds":{"0":"minecraft:block.note_block.harp"}"""
          3 -> ""","customSounds":{"0":{"event":"minecraft:block.note_block.harp","pattern":1}}"""
          else -> ""
        }
    val metadata =
        """{"format":"oyasai-midi-import","version":$version,"song":{"title":"上映曲","displayBpm":$bpm}$sounds}"""
            .toByteArray()
    return ByteArrayOutputStream()
        .also { bytes ->
          DataOutputStream(bytes).run {
            writeInt(0x4F594D49)
            writeShort(version)
            writeShort(0)
            writeInt(metadata.size)
            writeInt(notes.size)
            writeInt(notes.maxOfOrNull { it.timeMs } ?: 0)
            write(metadata)
            notes.forEach {
              writeInt(it.timeMs)
              writeByte(it.instrument)
              if (version == 4) writeShort(it.pitchCents) else writeByte(it.pitch.toInt())
              writeByte(it.volume)
              writeByte(it.pan)
            }
          }
        }
        .toByteArray()
  }

  private val chord =
      listOf(
          NoteEvent(500, 0, 12, 80, -40),
          NoteEvent(0, 0, 5, 70, 0),
          NoteEvent(500, 0, 14, 80, 0),
          NoteEvent(500, 0, 19, 80, 40),
      )

  private fun PlaybackPreparation.convert(bytes: ByteArray) =
      oyasaiTrack(bytes, 3, null).get(10, TimeUnit.SECONDS)

  @Test
  fun `oyasai bytes play like a saved song without a database id`() {
    PlaybackPreparation().use { preparation ->
      val file = directory.resolve("saved.bin").toFile()
      for (version in listOf(1, 4)) {
        val notes =
            if (version == 4) chord + NoteEvent(900, 5, 7, 60, 0, pitchCents = -455) else chord
        val converted = preparation.convert(oymi(version, notes))
        SongAudioFile.write(file, notes)
        val saved =
            preparation
                .audio(file, song.copy(recordIdentity = "v$version"), 3, null)
                .get(10, TimeUnit.SECONDS)
        assertEquals(saved.copy(key = converted.audio.key), converted.audio)
        assertNotEquals(saved.key, converted.audio.key)
        assertTrue(assertNotNull(converted.song.id) < 0)
        assertEquals("上映曲", converted.song.title)
        assertEquals(90, converted.song.bpm)
        val payloads =
            listOf(saved, converted.audio).map {
              assertNotNull(
                  preparation
                      .payload(it, PlaybackMode.DEFAULT, null)
                      .get(10, TimeUnit.SECONDS)
                      .payload
              )
            }
        assertContentEquals(payloads[0].compressed, payloads[1].compressed)
      }
    }
  }

  @Test
  fun `panned tracks use positional playback and keep pan in the local payload`() {
    PlaybackPreparation().use { preparation ->
      val panned = preparation.convert(oymi(1, chord))
      assertTrue(panned.song.supportsPositional)
      assertEquals(PlaybackMode.POSITIONAL, panned.mode)
      assertEquals(listOf(0, -40, 0, 40), panned.audio.notes.map { it.pan })
      val centered = preparation.convert(oymi(1, chord.map { it.copy(pan = 0) }))
      assertFalse(centered.song.supportsPositional)
      assertEquals(PlaybackMode.DEFAULT, centered.mode)
      assertEquals(
          listOf(1, 0),
          listOf(panned, centered).map {
            assertNotNull(
                    preparation.payload(it.audio, it.mode, null).get(10, TimeUnit.SECONDS).payload
                )
                .spatialMode
          },
      )
    }
  }

  @Test
  fun `custom sounds in v2 and v3 keep the catalog sound and pattern`() {
    val catalog = assertNotNull(javaClass.classLoader.getResource("sound-catalog.json")).readBytes()
    val file = directory.resolve("sound-catalog.json").toFile().apply { writeBytes(catalog) }
    VanillaSoundCatalog.reload(file)
    PlaybackPreparation().use { preparation ->
      for (version in 2..3) {
        val first = preparation.convert(oymi(version, listOf(note))).audio
        assertEquals("minecraft:block.note_block.harp", first.notes.single().customSound)
        assertNotNull(
            preparation.payload(first, PlaybackMode.DEFAULT, null).get(10, TimeUnit.SECONDS).payload
        )
      }
    }
  }

  @Test
  fun `oyasai conversion is shared by content and never between different data`() {
    PlaybackPreparation().use { preparation ->
      val first = preparation.convert(oymi(1, chord))
      assertSame(first, preparation.convert(oymi(1, chord)))
      val other = preparation.convert(oymi(1, listOf(note)))
      assertNotEquals(first.song.id, other.song.id)
      assertNotEquals(first.audio.key, other.audio.key)
      assertNotEquals(
          first.audio.key,
          preparation.oyasaiTrack(oymi(1, chord), 2, null).get(10, TimeUnit.SECONDS).audio.key,
      )
      preparation.invalidate()
      assertNotSame(first, preparation.convert(oymi(1, chord)))
    }
  }

  @Test
  fun `broken oyasai bytes fail in the worker and leave preparation usable`() {
    val valid = oymi(1, chord)
    PlaybackPreparation().use { preparation ->
      listOf(
              ByteArray(0),
              ByteArray(64) { it.toByte() },
              valid.copyOf(valid.size - 1),
              valid + 0,
              valid.copyOf().also { it[5] = 5 },
          )
          .forEach { broken ->
            assertFailsWith<ExecutionException> { preparation.convert(broken) }
          }
      assertEquals(4, preparation.convert(valid).audio.notes.size)
    }
  }

  @Test
  fun `empty bytes warn and return null while broken bytes end the session`() {
    assertNull(service.startGroupPlayback(ByteArray(0), listOf(player())))
    assertEquals(1, backend.warnings.size)
    assertTrue(backend.loads.isEmpty())
    val session = assertNotNull(service.startGroupPlayback(byteArrayOf(1), listOf(player())))
    assertTrue(session.isActive)
    backend.loads.single()(null)
    assertFalse(session.isActive)
    assertTrue(backend.started.isEmpty())
    assertEquals(0, service.activeCount)
  }

  @Test
  fun `bytes are copied before the caller can change them`() {
    val bytes = byteArrayOf(1, 2, 3)
    service.startGroupPlayback(bytes, emptyList())
    bytes.fill(0)
    assertContentEquals(byteArrayOf(1, 2, 3), backend.byteLoads.single())
  }

  @Test
  fun `byte sessions follow stop quit and loop`() {
    val bytes = byteArrayOf(1)
    val quitter = player()
    val stayer = player()
    val stopped = assertNotNull(service.startGroupPlayback(bytes, listOf(stayer)))
    val looping =
        assertNotNull(service.startGroupPlayback(bytes, listOf(quitter, stayer), loop = true))
    stopped.stop()
    backend.loads[0](track)
    assertFalse(stopped.isActive)
    assertTrue(backend.started.isEmpty())
    backend.loads[1](track)
    service.removeEverywhere(quitter)
    backend.completions[0]()
    assertEquals(setOf(stayer.uniqueId), backend.started[1].recipients)
    assertEquals(2, backend.byteLoads.size)
    looping.stop()
    assertEquals(listOf(backend.started[1]), backend.stopped)
    assertEquals(0, service.activeCount)
  }

  @Test
  fun `byte sessions stop on reload and are refused after shutdown or off thread`() {
    val bytes = byteArrayOf(1)
    val playing = assertNotNull(service.startGroupPlayback(bytes, listOf(player()), loop = true))
    val preparing = assertNotNull(service.startGroupPlayback(bytes, listOf(player())))
    backend.loads[0](track)
    service.stopAll()
    backend.loads[1](track)
    assertFalse(playing.isActive)
    assertFalse(preparing.isActive)
    assertEquals(1, backend.started.size)
    assertNotNull(service.startGroupPlayback(bytes, emptyList()))
    service.shutdown()
    assertNull(service.startGroupPlayback(bytes, emptyList()))
    assertFailsWith<IllegalStateException> {
      GroupPlaybackService(backend) { false }.startGroupPlayback(bytes, emptyList())
    }
  }

  /** 相手側の jar は kotlin.* を別の名前へ再配置しているため、公開シグネチャに含めてはならない。 */
  @Test
  fun `public api exposes no kotlin types`() {
    val types =
        listOf(
                OyasaiMusicApi::class.java,
                com.github.sahyuya.oyasaiMusic.api.GroupPlaybackSession::class.java,
            )
            .flatMap { it.methods.toList() }
            .flatMap { it.parameterTypes.toList() + it.returnType }
    assertTrue(types.none { it.name.startsWith("kotlin.") }, types.toString())
  }

  @Test
  fun `engine advances and completes without recipients only when allowed`() {
    val tasks = mutableListOf<Runnable>()
    val scheduler =
        proxy<BukkitScheduler> { name, args ->
          check(name == "runTaskTimer") { "Unexpected BukkitScheduler.$name" }
          tasks += args[1] as Runnable
          proxy<BukkitTask> { _, _ -> null }
        }
    val field = Bukkit::class.java.getDeclaredField("server").apply { isAccessible = true }
    val previous = field.get(null)
    field.set(null, proxy<Server> { _, _ -> scheduler })
    try {
      val engine = PlaybackEngine(proxy<Plugin> { _, _ -> null }, ".", 3)
      var completed = 0
      engine.play(song, listOf(note), emptyList(), onCompletion = { completed++ })
      assertTrue(tasks.isEmpty())
      engine.play(
          song,
          listOf(note),
          emptyList(),
          onCompletion = { completed++ },
          ambient = true,
          allowNoRecipients = true,
      )
      Thread.sleep(60)
      tasks.single().run()
      assertEquals(1, completed)
    } finally {
      field.set(null, previous)
    }
  }
}
