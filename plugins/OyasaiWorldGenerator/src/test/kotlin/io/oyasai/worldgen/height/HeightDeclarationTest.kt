package io.oyasai.worldgen.height

import java.lang.reflect.Proxy
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertFalse
import org.bukkit.World

class HeightDeclarationTest {
  private fun namedWorld(name: String): World =
      Proxy.newProxyInstance(World::class.java.classLoader, arrayOf(World::class.java)) {
          _,
          method,
          _ ->
        when (method.name) {
          "getName" -> name
          else -> error("Undeclared world $name must not be inspected via ${method.name}")
        }
      } as World

  @Test
  fun anUndeclaredWorldIsRejectedBeforeConsultingTheServer() {
    val provider = NmsHeightProvider(Logger.getAnonymousLogger())
    assertFalse(provider.apply(namedWorld("plain")))
  }

  @Test
  fun declarationsDoNotApplyToOtherWorldsOrOtherProviders() {
    val provider = NmsHeightProvider(Logger.getAnonymousLogger())
    provider.declare("town", HeightSpec(-64, 384, 256), World.Environment.NORMAL)
    provider.declare("town_end", HeightSpec(0, 2032, 256), World.Environment.THE_END)
    for (other in listOf("town_nether", "TOWN", "tow", "town_end_2")) {
      assertFalse(provider.apply(namedWorld(other)), other)
    }
    val replacement = NmsHeightProvider(Logger.getAnonymousLogger())
    assertFalse(replacement.apply(namedWorld("town")))
  }
}
