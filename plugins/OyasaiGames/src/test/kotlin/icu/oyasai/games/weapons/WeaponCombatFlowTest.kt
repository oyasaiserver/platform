package icu.oyasai.games.weapons

import icu.oyasai.games.FakePlayer
import icu.oyasai.games.FakeServer
import kotlin.test.*
import org.bukkit.Material
import org.bukkit.entity.Snowball
import org.bukkit.event.block.Action
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated

@Isolated
class WeaponCombatFlowTest {
  private class Scene(val server: FakeServer, val fixture: WeaponFixture, val w: WeaponDefinition) {
    val combat = WeaponCombat(server.plugin, fixture.catalog, fixture.effects, fixture.schedule)
    val alice: FakePlayer =
        server.player("Alice").also { it.entity.state["velocity"] = Vector(0, 0, 0) }
    val item: ItemStack = fixture.item(w)

    fun click() = combat.interact(fixture.click(alice, Action.RIGHT_CLICK_AIR, item))

    /** `tick:shots/rounds` for every tick on which either changed. */
    fun timeline(ticks: Int, clicks: Set<Int>): String {
      val seen = mutableListOf<String>()
      var last = ""
      for (tick in 0 until ticks) {
        if (tick > 0) server.tick()
        if (tick in clicks) click()
        val held = alice.player.inventory.itemInMainHand
        val now = "${server.spawned<Snowball>().size}/${combat.rounds(held, w)}"
        if (now != last) seen += "$tick:$now"
        last = now
      }
      return seen.joinToString(" ")
    }
  }

  private fun run(vararg extra: Pair<String, Any>, test: Scene.() -> Unit) {
    val w =
        weapon(
            "Gun",
            Material.IRON_HOE,
            "Item_Information.Item_Name" to "&eGun",
            "Shooting.Right_Click_To_Shoot" to true,
            "Shooting.Projectile_Amount" to 1,
            "Shooting.Projectile_Speed" to 30,
            "Shooting.Delay_Between_Shots" to 3,
            "Reload.Enable" to true,
            "Reload.Reload_Amount" to 4,
            "Reload.Reload_Duration" to 10,
            *extra,
        )
    FakeServer().use { Scene(this, WeaponFixture(this, w), w).test() }
  }

  @Test
  fun `holding an automatic weapon fires at its rate then reloads itself`() =
      run("Fully_Automatic.Enable" to true, "Fully_Automatic.Fire_Rate" to 1) {
        assertEquals("0:1/3 4:2/2 8:3/1 12:4/0 26:4/4", timeline(40, (0..20 step 4).toSet()))
      }

  @Test
  fun `clicks during the delay are ignored and bursts keep their spacing`() =
      run(
          "Burstfire.Enable" to true,
          "Burstfire.Shots_Per_Burst" to 2,
          "Burstfire.Delay_Between_Shots_In_Burst" to 2,
      ) {
        assertEquals("0:1/3 2:2/2 5:3/1 7:4/0", timeline(20, setOf(0, 1, 2, 5)))
      }

  @Test
  fun `closing during a reload leaves no half finished reload`() = run {
    click()
    assertEquals(3, combat.rounds(item, w))
    combat.reload(alice.player)
    server.tick(9)
    combat.close()
    server.tick(1300)
    assertEquals(3, combat.rounds(alice.player.inventory.itemInMainHand, w))
    assertTrue(server.alive<Snowball>().isEmpty())
  }
}
