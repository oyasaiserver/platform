package icu.oyasai.games.weapons

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.junit.jupiter.api.Test

class WeaponCombatContractTest {
  @Test
  fun `all weapon combat event handlers keep their event contracts`() {
    val actual = WeaponCombat::class.java.declaredMethods.mapNotNull { it.handlerSpec() }

    assertEquals(16, actual.size)
    assertEquals(expectedHandlers, actual.toSet())
  }

  @Test
  fun `firing and reload helpers preserve their exact limit behavior`() {
    assertEquals(4, automaticShotTick(1, 0))
    assertEquals(1, automaticShotTick(1, 17))
    assertEquals(0, reloadTransfer(0, 5, false, false))
    assertEquals(0, reloadTransfer(5, 0, false, false))
    assertEquals(1, reloadTransfer(5, 3, false, true))
    assertEquals(5, reloadTransfer(5, 3, true, true))
    assertEquals(11, firearmShotDelay("pump", 30, 4, 5, 2, false))
    assertEquals(30, firearmShotDelay("pump", 30, 4, 5, 2, true))
  }

  @Test
  fun `energy hit limits include touching targets and exclude targets beyond range`() {
    val direction = org.bukkit.util.Vector(0.0, 0.0, 1.0)
    val half = org.bukkit.util.Vector(.3, .3, .3)

    assertEquals(
        8.0,
        energyIntersection(
            org.bukkit.util.Vector(.6, 0.0, 8.3),
            half,
            direction,
            .3,
            8.0,
        ),
    )
    assertNull(
        energyIntersection(
            org.bukkit.util.Vector(.601, 0.0, 8.3),
            half,
            direction,
            .3,
            8.0,
        ),
    )
    assertNull(
        energyIntersection(
            org.bukkit.util.Vector(0.0, 0.0, 8.301),
            half,
            direction,
            .3,
            8.0,
        ),
    )
  }

  private fun java.lang.reflect.Method.handlerSpec(): HandlerSpec? {
    val handler = getAnnotation(EventHandler::class.java) ?: return null
    return HandlerSpec(
        name = name,
        eventType = parameterTypes.single().simpleName,
        priority = handler.priority,
        ignoreCancelled = handler.ignoreCancelled,
    )
  }

  private data class HandlerSpec(
      val name: String,
      val eventType: String,
      val priority: EventPriority,
      val ignoreCancelled: Boolean,
  )

  private companion object {
    val expectedHandlers =
        setOf(
            HandlerSpec("interact", "PlayerInteractEvent", EventPriority.HIGH, false),
            HandlerSpec("drop", "PlayerDropItemEvent", EventPriority.HIGH, true),
            HandlerSpec("projectileHit", "ProjectileHitEvent", EventPriority.HIGH, true),
            HandlerSpec(
                "projectileDamage",
                "EntityDamageByEntityEvent",
                EventPriority.LOWEST,
                false,
            ),
            HandlerSpec("melee", "EntityDamageByEntityEvent", EventPriority.HIGH, true),
            HandlerSpec(
                "acceptedDamage",
                "EntityDamageByEntityEvent",
                EventPriority.MONITOR,
                false,
            ),
            HandlerSpec("fall", "EntityDamageEvent", EventPriority.HIGH, true),
            HandlerSpec("egg", "PlayerEggThrowEvent", EventPriority.NORMAL, false),
            HandlerSpec("explosion", "EntityExplodeEvent", EventPriority.LOWEST, false),
            HandlerSpec("blockDamage", "BlockDamageEvent", EventPriority.HIGH, true),
            HandlerSpec("blockBreak", "BlockBreakEvent", EventPriority.HIGH, true),
            HandlerSpec("death", "PlayerDeathEvent", EventPriority.HIGH, false),
            HandlerSpec("held", "PlayerItemHeldEvent", EventPriority.NORMAL, false),
            HandlerSpec("swap", "PlayerSwapHandItemsEvent", EventPriority.NORMAL, false),
            HandlerSpec("quit", "PlayerQuitEvent", EventPriority.NORMAL, false),
            HandlerSpec("inventory", "InventoryClickEvent", EventPriority.NORMAL, false),
        )
  }
}
