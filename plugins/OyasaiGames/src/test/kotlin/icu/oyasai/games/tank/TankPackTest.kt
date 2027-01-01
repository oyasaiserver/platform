package icu.oyasai.games.tank

import java.nio.file.Files
import java.util.UUID
import kotlin.test.*
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status
import org.joml.Matrix4f
import org.joml.Vector3f

class TankPackTest {
  @Test
  fun `only a saved opt in on a fresh connection sends a pack on battle join`() {
    assertFalse(requestPackOnJoin(false, null))
    assertTrue(requestPackOnJoin(true, null))
    val session = TankPackSession()
    assertFalse(requestPackOnJoin(true, session))
    session.receive(session.request, Status.SUCCESSFULLY_LOADED)
    assertFalse(requestPackOnJoin(true, session))
    session.receive(session.request, Status.DISCARDED)
    assertFalse(requestPackOnJoin(true, session))
    val declined = TankPackSession()
    declined.receive(declined.request, Status.DECLINED)
    assertFalse(requestPackOnJoin(true, declined))
  }

  @Test
  fun `only a successful response for this request selects packed displays`() {
    val request = TankPackSession()
    request.receive(UUID.randomUUID(), Status.SUCCESSFULLY_LOADED)
    request.receive(request.request, Status.ACCEPTED)
    request.receive(request.request, Status.DOWNLOADED)
    assertFalse(request.loaded)
    request.receive(request.request, Status.SUCCESSFULLY_LOADED)
    request.receive(UUID.randomUUID(), Status.DISCARDED)
    assertTrue(request.loaded)
    request.receive(request.request, Status.DISCARDED)
    assertFalse(request.loaded)
    val retry = TankPackSession()
    retry.receive(request.request, Status.SUCCESSFULLY_LOADED)
    assertFalse(retry.loaded)
  }

  @Test
  fun `decline failure and discard prevent late success`() {
    for (status in
        listOf(
            Status.DECLINED,
            Status.FAILED_RELOAD,
            Status.INVALID_URL,
            Status.FAILED_DOWNLOAD,
            Status.DISCARDED,
        )) {
      val state = TankPackSession()
      state.receive(state.request, status)
      state.receive(state.request, Status.SUCCESSFULLY_LOADED)
      assertTrue(state.failed)
      assertFalse(state.loaded)
    }
  }

  @Test
  fun `manifest requires exact zip and source hashes`() {
    val file = Files.createTempFile("pack-index", ".json").toFile()
    try {
      val hash = "a".repeat(40)
      val url = "https://example.org/model.zip"
      file.writeText(
          """{"sha1":"$hash","models":{"sample":{"source":"ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"}}}"""
      )
      assertNull(TankPackIndex.read(file, "file:///model.zip", hash))
      assertNull(TankPackIndex.read(file, url, "b".repeat(40)))
      val index = assertNotNull(TankPackIndex.read(file, url, hash))
      assertNull(index.find("absent", "abc".toByteArray()))
      assertNull(index.find("sample", "def".toByteArray()))
      assertNotNull(index.find("sample", "abc".toByteArray()))
    } finally {
      file.delete()
    }
  }

  @Test
  fun `packed wheels stay centered on the same axle under steering and spin`() {
    val model = TankModels.create(TankRules.SPECS.first())
    val axis = Vector3f(0f, 0.72f, 1.1f)
    val wheel =
        ModelPart(
            Group.HULL,
            Matrix4f().translation(axis).rotateY(Math.PI.toFloat()).scale(8f),
            null,
            null,
            axle = axis,
        )
    val initial = TankPose(model, 45.0, 15.0, 5.0, 0f).transform(wheel)
    val spun = TankPose(model, 45.0, 95.0, -8.0, 1f).transform(wheel)
    assertTrue(initial.getTranslation(Vector3f()).distance(spun.getTranslation(Vector3f())) < 1e-5f)
    assertNotEquals(initial, spun)
  }
}
