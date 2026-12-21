package io.oyasai.directstate.whisk.preview

// Magic Select の枠線を取り出して、一直線の辺を 1 本につなげる
internal object WireframeExtractor {
  /** axis: 0=X, 1=Y, 2=Z */
  data class WireEdge(val x: Int, val y: Int, val z: Int, val axis: Int, val length: Int)

  private const val MAX_DENSE_VOLUME = 262_144L

  fun extract(
      mask: Set<Long>?,
      minX: Int,
      minY: Int,
      minZ: Int,
      maxX: Int,
      maxY: Int,
      maxZ: Int,
      maxEdges: Int,
  ): List<WireEdge> {
    if (mask.isNullOrEmpty() || maxEdges <= 0) return emptyList()

    val sizeX = maxX - minX + 1
    val sizeY = maxY - minY + 1
    val sizeZ = maxZ - minZ + 1
    val volume = sizeX.toLong() * sizeY * sizeZ

    val edges =
        if (volume in 1L..MAX_DENSE_VOLUME) {
          extractDense(mask, minX, minY, minZ, sizeX, sizeY, sizeZ)
        } else {
          extractSparse(mask, maxOf(maxEdges * 4, 8192))
        }

    if (edges.size <= maxEdges) return edges
    // 多すぎたら長い辺を優先して残す
    return edges
        .sortedWith(
            compareByDescending<WireEdge> { it.length }
                .thenBy { GreedyMesher.spatialHash(it.x, it.y, it.z) },
        )
        .subList(0, maxEdges)
        .toList()
  }

  private fun extractDense(
      mask: Set<Long>,
      minX: Int,
      minY: Int,
      minZ: Int,
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
  ): MutableList<WireEdge> {
    val grid = BooleanArray(sizeX * sizeY * sizeZ)
    for (key in mask) {
      val localX = BlockSnapshot.unpackX(key) - minX
      val localY = BlockSnapshot.unpackY(key) - minY
      val localZ = BlockSnapshot.unpackZ(key) - minZ
      if (localX in 0 until sizeX && localY in 0 until sizeY && localZ in 0 until sizeZ) {
        grid[(localY * sizeZ + localZ) * sizeX + localX] = true
      }
    }

    val edges = ArrayList<WireEdge>()
    extractXEdges(grid, minX, minY, minZ, sizeX, sizeY, sizeZ, edges)
    extractYEdges(grid, minX, minY, minZ, sizeX, sizeY, sizeZ, edges)
    extractZEdges(grid, minX, minY, minZ, sizeX, sizeY, sizeZ, edges)
    return edges
  }

  private fun extractXEdges(
      grid: BooleanArray,
      minX: Int,
      minY: Int,
      minZ: Int,
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
      out: MutableList<WireEdge>,
  ) {
    for (y in 0..sizeY) {
      for (z in 0..sizeZ) {
        var runStart = -1
        for (x in 0..sizeX) {
          val onEdge =
              x < sizeX &&
                  isWireframeEdge(
                      isSelected(grid, x, y - 1, z - 1, sizeX, sizeY, sizeZ),
                      isSelected(grid, x, y, z - 1, sizeX, sizeY, sizeZ),
                      isSelected(grid, x, y - 1, z, sizeX, sizeY, sizeZ),
                      isSelected(grid, x, y, z, sizeX, sizeY, sizeZ),
                  )
          if (onEdge) {
            if (runStart < 0) runStart = x
          } else if (runStart >= 0) {
            out.add(WireEdge(minX + runStart, minY + y, minZ + z, axis = 0, length = x - runStart))
            runStart = -1
          }
        }
      }
    }
  }

  private fun extractYEdges(
      grid: BooleanArray,
      minX: Int,
      minY: Int,
      minZ: Int,
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
      out: MutableList<WireEdge>,
  ) {
    for (x in 0..sizeX) {
      for (z in 0..sizeZ) {
        var runStart = -1
        for (y in 0..sizeY) {
          val onEdge =
              y < sizeY &&
                  isWireframeEdge(
                      isSelected(grid, x - 1, y, z - 1, sizeX, sizeY, sizeZ),
                      isSelected(grid, x, y, z - 1, sizeX, sizeY, sizeZ),
                      isSelected(grid, x - 1, y, z, sizeX, sizeY, sizeZ),
                      isSelected(grid, x, y, z, sizeX, sizeY, sizeZ),
                  )
          if (onEdge) {
            if (runStart < 0) runStart = y
          } else if (runStart >= 0) {
            out.add(WireEdge(minX + x, minY + runStart, minZ + z, axis = 1, length = y - runStart))
            runStart = -1
          }
        }
      }
    }
  }

  private fun extractZEdges(
      grid: BooleanArray,
      minX: Int,
      minY: Int,
      minZ: Int,
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
      out: MutableList<WireEdge>,
  ) {
    for (x in 0..sizeX) {
      for (y in 0..sizeY) {
        var runStart = -1
        for (z in 0..sizeZ) {
          val onEdge =
              z < sizeZ &&
                  isWireframeEdge(
                      isSelected(grid, x - 1, y - 1, z, sizeX, sizeY, sizeZ),
                      isSelected(grid, x, y - 1, z, sizeX, sizeY, sizeZ),
                      isSelected(grid, x - 1, y, z, sizeX, sizeY, sizeZ),
                      isSelected(grid, x, y, z, sizeX, sizeY, sizeZ),
                  )
          if (onEdge) {
            if (runStart < 0) runStart = z
          } else if (runStart >= 0) {
            out.add(WireEdge(minX + x, minY + y, minZ + runStart, axis = 2, length = z - runStart))
            runStart = -1
          }
        }
      }
    }
  }

  private fun extractSparse(mask: Set<Long>, cap: Int): MutableList<WireEdge> {
    val edges = ArrayList<WireEdge>()
    val seenX = HashSet<Long>()
    val seenY = HashSet<Long>()
    val seenZ = HashSet<Long>()

    for (key in mask) {
      val worldX = BlockSnapshot.unpackX(key)
      val worldY = BlockSnapshot.unpackY(key)
      val worldZ = BlockSnapshot.unpackZ(key)
      for (offsetA in 0..1) {
        for (offsetB in 0..1) {
          val edgeY = worldY + offsetA
          val edgeZ = worldZ + offsetB
          if (
              seenX.add(BlockSnapshot.pack(worldX, edgeY, edgeZ)) &&
                  isWireframeEdge(
                      BlockSnapshot.pack(worldX, edgeY - 1, edgeZ - 1) in mask,
                      BlockSnapshot.pack(worldX, edgeY, edgeZ - 1) in mask,
                      BlockSnapshot.pack(worldX, edgeY - 1, edgeZ) in mask,
                      BlockSnapshot.pack(worldX, edgeY, edgeZ) in mask,
                  )
          ) {
            edges.add(WireEdge(worldX, edgeY, edgeZ, axis = 0, length = 1))
          }

          val edgeX = worldX + offsetA
          if (
              seenY.add(BlockSnapshot.pack(edgeX, worldY, edgeZ)) &&
                  isWireframeEdge(
                      BlockSnapshot.pack(edgeX - 1, worldY, edgeZ - 1) in mask,
                      BlockSnapshot.pack(edgeX, worldY, edgeZ - 1) in mask,
                      BlockSnapshot.pack(edgeX - 1, worldY, edgeZ) in mask,
                      BlockSnapshot.pack(edgeX, worldY, edgeZ) in mask,
                  )
          ) {
            edges.add(WireEdge(edgeX, worldY, edgeZ, axis = 1, length = 1))
          }

          val edgeY2 = worldY + offsetB
          if (
              seenZ.add(BlockSnapshot.pack(edgeX, edgeY2, worldZ)) &&
                  isWireframeEdge(
                      BlockSnapshot.pack(edgeX - 1, edgeY2 - 1, worldZ) in mask,
                      BlockSnapshot.pack(edgeX, edgeY2 - 1, worldZ) in mask,
                      BlockSnapshot.pack(edgeX - 1, edgeY2, worldZ) in mask,
                      BlockSnapshot.pack(edgeX, edgeY2, worldZ) in mask,
                  )
          ) {
            edges.add(WireEdge(edgeX, edgeY2, worldZ, axis = 2, length = 1))
          }
        }
      }
      if (edges.size >= cap) break
    }
    return edges
  }

  private fun isSelected(
      grid: BooleanArray,
      x: Int,
      y: Int,
      z: Int,
      sizeX: Int,
      sizeY: Int,
      sizeZ: Int,
  ): Boolean =
      x in 0 until sizeX &&
          y in 0 until sizeY &&
          z in 0 until sizeZ &&
          grid[(y * sizeZ + z) * sizeX + x]

  // 辺を囲む 4 マスのうち 1 個 / 3 個 / 対角 2 個なら枠線として描く
  private fun isWireframeEdge(
      corner00: Boolean,
      corner10: Boolean,
      corner01: Boolean,
      corner11: Boolean,
  ): Boolean {
    val selectedCount =
        (if (corner00) 1 else 0) +
            (if (corner10) 1 else 0) +
            (if (corner01) 1 else 0) +
            (if (corner11) 1 else 0)
    return selectedCount == 1 || selectedCount == 3 || (selectedCount == 2 && corner00 == corner11)
  }
}
