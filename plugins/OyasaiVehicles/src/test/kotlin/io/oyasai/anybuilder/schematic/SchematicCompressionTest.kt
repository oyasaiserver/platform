package io.oyasai.anybuilder.schematic

import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import org.bukkit.block.data.BlockData
import org.bukkit.util.Vector

class SchematicCompressionTest {
  private val block =
      Proxy.newProxyInstance(
          BlockData::class.java.classLoader,
          arrayOf(BlockData::class.java),
      ) { self, method, args ->
        when (method.name) {
          "equals" -> self === args!![0]
          "clone" -> self
          else -> error(method.name)
        }
      } as BlockData

  private fun compress(vararg positions: Vector): List<Pair<Vector, Vector>> {
    val raw = positions.associateWithTo(linkedMapOf()) { block }
    return SchematicToData.compressBlockData(raw).map { (pos, data) -> pos to data.second }
  }

  @Test
  fun tiesKeepYFirstAndLeavePartialLayersUnclaimed() {
    assertEquals(
        listOf(
            Vector(-0.5, -1.0, -1.0) to Vector(1, 2, 1),
            Vector(-0.5, -1.0, 0.0) to Vector(1, 1, 1),
        ),
        compress(Vector(0, 0, 0), Vector(0, 0, 1), Vector(0, 1, 0)),
    )
  }

  @Test
  fun xFirstWinsWhenItNeedsFewerCuboids() {
    assertEquals(
        listOf(
            Vector(-1, -1, -1) to Vector(1, 1, 2),
            Vector(-1, 0, -1) to Vector(2, 1, 1),
        ),
        compress(Vector(3, 4, 5), Vector(3, 4, 6), Vector(3, 5, 5), Vector(4, 5, 5)),
    )
  }
}
