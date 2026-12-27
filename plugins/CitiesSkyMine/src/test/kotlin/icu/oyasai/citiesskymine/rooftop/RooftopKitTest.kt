package icu.oyasai.citiesskymine.rooftop

import java.lang.reflect.ParameterizedType
import org.bukkit.Material
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.Directional
import org.bukkit.block.data.MultipleFacing
import org.bukkit.block.data.Openable
import org.bukkit.block.data.type.Slab
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RooftopKitTest {
  @Test
  fun equipmentFitsItsFootprintAndConnectorsMeetThePipeLayer() {
    assertEquals(Kind.entries.toSet(), Kit.parts.keys)
    for ((kind, part) in Kit.parts) {
      val positions = part.blocks.map { Triple(it.x, it.y, it.z) }
      assertEquals(positions.size, positions.toSet().size, kind.name)
      assertTrue(positions.any { it.second == 1 }, kind.name)
      for ((x, y, z) in positions) {
        assertTrue(x in 0 until part.width && z in 0 until part.depth && y in 1..10, kind.name)
      }
      part.port?.let {
        assertEquals(0, it.z, kind.name)
        assertTrue(Triple(it.x, 3, it.z) in positions, kind.name)
      }
    }
    for (kind in
        listOf(
            Kind.PENTHOUSE,
            Kind.HATCH,
            Kind.TANK,
            Kind.TOWER_TANK,
            Kind.CUBICLE,
            Kind.CHILLER,
            Kind.AC_BANK,
        )) {
      assertTrue(Kit.parts.getValue(kind).port != null, kind.name)
    }
  }

  @Test
  fun presetsStartAtTheRiserAndNeverRepeatItAsFiller() {
    val available = mutableSetOf(Kind.HATCH)
    for (preset in Preset.entries) {
      val major = Kit.priority(preset)
      val filler = Kit.pool(preset)
      assertEquals(Kind.PENTHOUSE, major.first())
      assertEquals(major.size, major.distinct().size)
      assertTrue(filler.isNotEmpty())
      assertFalse(filler.any { it == Kind.PENTHOUSE || it == Kind.HATCH })
      available.addAll(major + filler)
    }
    assertEquals(Kind.entries.toSet(), available)
    assertEquals(
        Preset.entries.size,
        Preset.entries.map { Kit.pool(it).groupingBy { kind -> kind }.eachCount() }.distinct().size,
    )
  }

  @Test
  fun everyStateUsesABlockAndPropertiesSupportedByThePaperApi() {
    val states = Kit.parts.values.flatMap { it.blocks }.map { it.state }.toSet() + Kit.PIPE
    for (state in states) {
      assertTrue(state.matches(Regex("minecraft:[a-z0-9_]+(\\[[a-z_=,]+])?")), state)
      val name = state.substringBefore('[').removePrefix("minecraft:").uppercase()
      assertTrue(Material::class.java.getField(name).isEnumConstant, state)
      // Reading the generated BlockType.Typed<T> declaration avoids initializing the server
      // registry.
      val declaration = BlockType::class.java.getField(name).genericType as ParameterizedType
      val data = declaration.actualTypeArguments.single() as Class<*>
      if ('[' !in state) continue
      val keys = mutableSetOf<String>()
      for (pair in state.substringAfter('[').dropLast(1).split(',')) {
        val key = pair.substringBefore('=')
        val value = pair.substringAfter('=')
        assertTrue(keys.add(key), state)
        when (key) {
          "type" -> {
            assertTrue(Slab::class.java.isAssignableFrom(data), state)
            Slab.Type.valueOf(value.uppercase())
          }
          "half" -> {
            assertTrue(Bisected::class.java.isAssignableFrom(data), state)
            Bisected.Half.valueOf(value.uppercase())
          }
          "facing" -> {
            assertTrue(Directional::class.java.isAssignableFrom(data), state)
            val valid =
                if (name == "END_ROD" || name == "WAXED_LIGHTNING_ROD") {
                  setOf("north", "east", "south", "west", "up", "down")
                } else setOf("north", "east", "south", "west")
            assertTrue(value in valid, state)
            BlockFace.valueOf(value.uppercase())
          }
          "open" -> {
            assertTrue(Openable::class.java.isAssignableFrom(data), state)
            assertTrue(value == "true" || value == "false", state)
          }
          "east",
          "west" -> {
            assertTrue(MultipleFacing::class.java.isAssignableFrom(data), state)
            assertTrue(value == "true" || value == "false", state)
          }
          else -> error("Unexpected block state: $state")
        }
      }
    }
  }
}
