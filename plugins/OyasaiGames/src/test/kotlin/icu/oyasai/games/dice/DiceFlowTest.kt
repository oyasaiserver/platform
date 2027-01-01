package icu.oyasai.games.dice

import icu.oyasai.games.FakeEntity
import icu.oyasai.games.FakePlayer
import icu.oyasai.games.FakeServer
import icu.oyasai.games.legacyText
import java.util.Locale
import kotlin.math.abs
import kotlin.test.*
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.block.BlockFace
import org.bukkit.entity.Interaction
import org.bukkit.entity.Item
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.TextDisplay
import org.bukkit.inventory.ItemStack
import org.bukkit.util.RayTraceResult
import org.bukkit.util.Transformation
import org.bukkit.util.Vector
import org.joml.Quaternionf
import org.joml.Vector3f
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated

@Isolated
class DiceFlowTest {
  private class Scene(val server: FakeServer) {
    val items = DiceItem(server.plugin)
    val manager = DiceManager(server.plugin, items)
    val alice = server.player("Alice", x = 0.0)
    val near = server.player("Near", x = 29.0)
    val muted = server.player("Muted", x = 2.0)
    val far = server.player("Far", x = 31.0)
    val settled = mutableListOf<DiceInstance>()

    init {
      manager.setChatReceiveEnabled(muted.player, false)
    }

    fun die(
        mode: DiceMode = DiceMode.ONE_D6,
        velocity: Vector = Vector(0.3, 0.2, 0.1),
        at: Location = server.at(0.0, 65.0, 0.0),
    ) =
        DiceInstance(server.plugin, alice.entity.uuid, at, velocity, mode) { settled += it }
            .also { it.spawnAndRoll() }

    fun roll(die: DiceInstance): Long {
      val start = server.now
      while (!die.isSettled) {
        server.tick()
        check(server.now - start < 200) { "never settles" }
      }
      return server.now - start
    }

    fun group(mode: DiceMode, broadcast: Boolean = true) =
        DiceGroup(
                server.plugin,
                manager,
                alice.entity.uuid,
                mode,
                server.at(0.0, 65.0, 0.0),
                Vector(0.2, 0.1, 0.0),
                broadcast,
            )
            .also { it.start() }

    fun finish(group: DiceGroup) {
      repeat(150) { if (!group.dices.all { it.isSettled }) server.tick() }
      assertTrue(group.dices.all { it.isSettled })
    }

    fun heard(who: FakePlayer) = who.messages.filter { "おやさいサイコロ" in it }
  }

  /** A floor at y=64 and, east of x=1, an endless wall. */
  private fun surfaces(from: Location, direction: Vector, distance: Double): RayTraceResult? {
    val floor = if (direction.y < 0) (64 - from.y) / direction.y else Double.POSITIVE_INFINITY
    val wall = if (direction.x > 0) (1 - from.x) / direction.x else Double.POSITIVE_INFINITY
    val nearest = minOf(floor, wall)
    if (nearest < 0 || nearest > distance) return null
    val hit = from.toVector().add(direction.clone().multiply(nearest))
    return RayTraceResult(hit, if (nearest == wall) BlockFace.WEST else BlockFace.UP)
  }

  private fun run(floor: Boolean = true, test: Scene.() -> Unit) {
    FakeServer().use {
      if (floor) rayTrace = ::surfaces
      Scene(this).test()
    }
  }

  private fun FakeEntity.shape() = state["transformation"] as Transformation

  private fun FakeEntity.text() = legacyText.serialize(state["text"] as Component)

  private fun assertAt(x: Double, y: Double, z: Double, actual: Location) {
    val off = maxOf(abs(actual.x - x), abs(actual.y - y), abs(actual.z - z))
    assertTrue(off < 1e-9, "$actual")
  }

  @Test
  fun `a thrown die bounces off the wall and floor and rests at a fixed place and tick`() = run {
    val die = die(velocity = Vector(0.4, 0.2, 0.1))
    val ticks = roll(die)
    val at = die.settledLocation
    val bounces = server.world.called("playSound").size / 2
    val rest = String.format(Locale.ROOT, "%.6f %.6f %.6f", at.x, at.y, at.z)
    assertEquals(
        "24 ticks, 8 bounces, -1.548741 64.000000 0.887185",
        "$ticks ticks, $bounces bounces, $rest",
    )
    assertEquals(listOf(die), settled)
  }

  @Test
  fun `every face can be rolled and none outside the die`() = run {
    for (mode in listOf(DiceMode.D2, DiceMode.D4, DiceMode.ONE_D6)) {
      val seen = mutableSetOf<Int>()
      repeat(200) {
        val die = die(mode, Vector(0.0, -0.1, 0.0), server.at(0.0, 64.0, 0.0))
        assertEquals(0, die.resultEye)
        roll(die)
        seen += die.resultEye
        val display = server.alive<ItemDisplay>().single()
        val upsideDown = mode == DiceMode.D2 && die.resultEye == 2
        val expected = Quaternionf()
        if (upsideDown) expected.rotateX(Math.toRadians(180.0).toFloat())
        assertEquals(expected, display.shape().leftRotation)
        die.remove()
        server.tick()
        server.entities.removeAll { !it.valid }
      }
      assertEquals((1..mode.maxEyes).toSet(), seen)
    }
  }

  @Test
  fun `rolling shows a cube to Java and an item to Bedrock players`() = run {
    val die = die()
    val cube = server.alive<ItemDisplay>().single()
    val item = server.alive<Item>().single()
    assertEquals(Material.LODESTONE, (cube.state["itemStack"] as ItemStack).type)
    assertEquals(Vector3f(.65f, .65f, .65f), cube.shape().scale)
    assertEquals(Vector3f(0f, .325f, 0f), cube.shape().translation)
    assertEquals(32767, item.state["pickupDelay"])
    for (key in
        listOf("canMobPickup", "canPlayerPickup", "persistent", "willAge", "gravity")) assertEquals(
        false,
        item.state[key],
        key,
    )
    for (entity in listOf(cube, item)) assertEquals(
        alice.entity.uuid.toString(),
        entity.pdc[NamespacedKey("oyasaigames", "dice_owner")],
    )
    for (who in listOf(alice, near, muted, far)) assertEquals(
        listOf(item.proxy),
        who.entity.called("hideEntity").map { it[1] },
    )
    server.tick(3)
    assertEquals(cube.location, item.location)
    assertTrue(cube.location != die.startLoc)
    assertTrue(die.matchesEntity(cube.id) && die.matchesEntity(item.id))
    assertFalse(die.matchesEntity(alice.entity.id))
  }

  @Test
  fun `a settled die shows its result above and can be clicked`() = run {
    val die = die(DiceMode.D20)
    roll(die)
    val rest = die.settledLocation
    val (java, bedrock) = server.alive<TextDisplay>()
    assertSame(java.cast<TextDisplay>(), die.textDisplayJava)
    assertSame(bedrock.cast<TextDisplay>(), die.textDisplayBedrock)
    assertEquals(rest.clone().add(0.0, 0.85, 0.0), java.location)
    assertEquals(
        legacyText.serialize(DiceDisplayFormatter.formatSingleDiceJava(die.mode, die.resultEye)),
        java.text(),
    )
    assertEquals(
        legacyText.serialize(DiceDisplayFormatter.formatSingleDiceBedrock(die.mode, die.resultEye)),
        bedrock.text(),
    )
    assertEquals(Vector3f(.85f, .85f, .85f), java.shape().scale)
    assertEquals(10, java.state["interpolationDuration"])
    server.tick()
    for (holo in listOf(java, bedrock)) assertEquals(Vector3f(1f, 1f, 1f), holo.shape().scale)
    assertEquals(bedrock.proxy, alice.entity.called("hideEntity").last()[1])
    assertEquals(java.proxy, alice.entity.called("showEntity").last()[1])
    val click = server.alive<Interaction>().single()
    assertEquals(
        listOf<Any?>(1.4f, 1.3f),
        listOf("Width", "Height").map { click.state["interaction$it"] },
    )
    assertTrue(die.matchesEntity(click.id) && die.matchesEntity(bedrock.id))
  }

  @Test
  fun `the Bedrock item is pulled back while it rests`() = run {
    val die = die()
    roll(die)
    val item = server.alive<Item>().single()
    item.location = die.settledLocation.add(1.0, 0.0, 0.0)
    server.tick(2)
    assertEquals(die.settledLocation, item.location)
    assertEquals(Vector(0, 0, 0), item.state["velocity"])
  }

  @Test
  fun `a die without ground returns to its owner after the time limit`() =
      run(floor = false) {
        val die = die(velocity = Vector(0.0, 5.0, 0.0))
        alice.entity.location = server.at(7.0, 70.0, 7.0)
        server.tick(100)
        assertFalse(die.isSettled)
        server.tick()
        assertTrue(die.isSettled)
        assertAt(7.0, 70.0, 7.0, die.settledLocation)
        assertAt(7.0, 70.0, 7.0, server.alive<ItemDisplay>().single().location)
      }

  @Test
  fun `a die still in the air at the time limit drops to the ground below`() = run {
    val die = die(velocity = Vector(0.0, 5.0, 0.0))
    server.tick(100)
    assertTrue(die.settledLocation.y > 100)
    server.tick()
    assertTrue(die.isSettled)
    assertAt(0.0, 64.0, 0.0, die.settledLocation)
  }

  @Test
  fun `lava and the void settle at once and offline owners keep the starting height`() =
      run(floor = false) {
        val lava = server.block(0, 80, 0).apply { type = Material.LAVA }
        val burnt = die(at = server.at(0.5, 80.5, 0.5))
        server.tick()
        assertTrue(burnt.isSettled)
        assertAt(0.0, 64.0, 0.0, burnt.settledLocation)
        lava.type = Material.AIR
        alice.online = false
        val lost = die(velocity = Vector(0.0, -200.0, 0.0), at = server.at(5.0, 65.0, 5.0))
        server.tick(2)
        assertTrue(lost.isSettled)
        assertAt(5.0, 65.0, 5.0, lost.settledLocation)
      }

  @Test
  fun `removing a die at any stage leaves no entity or task behind`() = run {
    val rolling = die()
    server.tick(3)
    rolling.remove()
    server.tick(5)
    assertFalse(rolling.isSettled)
    val resting = die()
    roll(resting)
    val shown = listOf(resting.textDisplayJava, resting.textDisplayBedrock, resting.bedrockItem)
    assertTrue(shown.all { it != null })
    resting.remove()
    server.tick(5)
    assertTrue(server.entities.none { it.valid && it !in people() })
    assertNull(resting.textDisplayJava)
    assertNull(resting.textDisplayBedrock)
    assertNull(resting.bedrockItem)
    assertEquals(0, server.pendingTasks)
  }

  private fun Scene.people() = server.players.map { it.entity }

  @Test
  fun `a vanished display settles the die in place`() = run {
    val die = die()
    server.tick(2)
    val at = die.settledLocation
    server.alive<ItemDisplay>().single().valid = false
    server.tick()
    assertTrue(die.isSettled)
    assertEquals(at, die.settledLocation)
  }

  @Test
  fun `public results reach the thrower and nearby listeners only`() = run {
    val group = group(DiceMode.ONE_D6)
    finish(group)
    val line = heard(alice).single()
    assertContains(line, "【 ${group.dices.single().resultEye} 】")
    assertEquals(listOf(line), heard(near))
    assertTrue(heard(muted).isEmpty())
    assertTrue(heard(far).isEmpty())
    manager.setChatReceiveEnabled(alice.player, false)
    finish(group(DiceMode.D20))
    assertEquals(2, heard(alice).size, "own results ignore the mute")
  }

  @Test
  fun `private results reach the thrower only`() = run {
    finish(group(DiceMode.D2, broadcast = false))
    assertContains(heard(alice).single(), "(非公開)")
    assertTrue(listOf(near, muted, far).all { heard(it).isEmpty() })
  }

  @Test
  fun `several dice share one total and are all cleared fifteen seconds later`() = run {
    val group = group(DiceMode(DiceType.D6, 3))
    finish(group)
    val eyes = group.dices.map { it.resultEye }
    assertContains(heard(alice).single(), "【 ${eyes.joinToString(" + ")} = ${eyes.sum()} 】")
    assertEquals(8, server.alive<TextDisplay>().size)
    server.tick(299)
    assertEquals(3, group.dices.size)
    server.tick()
    assertTrue(server.entities.none { it.valid && it !in people() })
    assertEquals(0, server.pendingTasks)
    val returned = alice.inventory.items.single()
    assertEquals(DiceMode(DiceType.D6, 3), items.getDiceMode(returned))
  }
}
