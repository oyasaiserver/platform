package io.oyasai.directstate.whisk.preview

import kotlin.math.ceil

// ボックスが多すぎたら、角や輪郭を優先して上限まで間引く（3=角 2=辺 1=面 0=中）
internal object MeshDecimator {
  fun decimate(boxes: List<GreedyMesher.MergedBox>, limit: Int): List<GreedyMesher.MergedBox> {
    if (limit <= 0 || boxes.isEmpty()) return emptyList()
    if (boxes.size <= limit) return boxes

    val vertices = ArrayList<GreedyMesher.MergedBox>()
    val ridges = ArrayList<GreedyMesher.MergedBox>()
    val faces = ArrayList<GreedyMesher.MergedBox>()
    val inner = ArrayList<GreedyMesher.MergedBox>()
    for (box in boxes) {
      when (box.prominence.toInt()) {
        3 -> vertices.add(box)
        2 -> ridges.add(box)
        1 -> faces.add(box)
        else -> inner.add(box)
      }
    }

    val selected = ArrayList<GreedyMesher.MergedBox>(limit)
    val vertexQuota = minOf(vertices.size, maxOf(1, ceil(limit * 0.35).toInt()))
    pickFromPool(vertices, vertexQuota, selected)

    var remaining = limit - selected.size
    val ridgeQuota =
        if (remaining > 0 && ridges.isNotEmpty()) {
          minOf(ridges.size, maxOf(1, ceil(remaining * 0.45).toInt()))
        } else {
          0
        }
    if (ridgeQuota > 0) pickFromPool(ridges, ridgeQuota, selected)

    remaining = limit - selected.size
    if (remaining > 0 && faces.isNotEmpty()) pickFromPool(faces, remaining, selected)
    remaining = limit - selected.size
    if (remaining > 0 && vertices.size > vertexQuota)
        pickRemainder(vertices, vertexQuota, remaining, selected)
    remaining = limit - selected.size
    if (remaining > 0 && ridges.size > ridgeQuota)
        pickRemainder(ridges, ridgeQuota, remaining, selected)
    remaining = limit - selected.size
    if (remaining > 0 && inner.isNotEmpty()) pickFromPool(inner, remaining, selected)

    return selected
  }

  private fun pickFromPool(
      pool: MutableList<GreedyMesher.MergedBox>,
      quota: Int,
      out: MutableList<GreedyMesher.MergedBox>,
  ) {
    if (quota <= 0 || pool.isEmpty()) return
    if (pool.size <= quota) {
      out.addAll(pool)
      return
    }

    val largeBoxes = ArrayList<GreedyMesher.MergedBox>()
    val smallOrRest = ArrayList<GreedyMesher.MergedBox>()
    for (box in pool) {
      if (box.volume >= 2) largeBoxes.add(box) else smallOrRest.add(box)
    }

    // 大きいボックスを優先して 65% 取る
    largeBoxes.sortWith(
        compareByDescending<GreedyMesher.MergedBox> { it.volume }
            .thenBy { spatialHash(it.x, it.y, it.z) },
    )
    val largeBudget = minOf(largeBoxes.size, ceil(quota * 0.65).toInt())
    out.addAll(largeBoxes.subList(0, largeBudget))
    smallOrRest.addAll(largeBoxes.subList(largeBudget, largeBoxes.size))

    // 残りは場所が偏らないようにハッシュ順で取る
    val restBudget = quota - largeBudget
    if (restBudget > 0 && smallOrRest.isNotEmpty()) {
      smallOrRest.sortBy { spatialHash(it.x, it.y, it.z) }
      out.addAll(smallOrRest.subList(0, minOf(restBudget, smallOrRest.size)))
    }
  }

  private fun pickRemainder(
      pool: MutableList<GreedyMesher.MergedBox>,
      skip: Int,
      quota: Int,
      out: MutableList<GreedyMesher.MergedBox>,
  ) {
    if (quota <= 0 || skip >= pool.size) return
    pool.sortWith(
        compareByDescending<GreedyMesher.MergedBox> { it.volume }
            .thenBy { spatialHash(it.x, it.y, it.z) },
    )
    out.addAll(pool.subList(skip, minOf(pool.size, skip + quota)))
  }

  // 座標をバラすための簡易ハッシュ
  fun spatialHash(x: Int, y: Int, z: Int): Int {
    var h = (x * 0x9E3779B1.toInt()) xor (y * 0x85EBCA77.toInt()) xor (z * 0xC2B2AE3D.toInt())
    h = h xor (h ushr 16)
    h *= 0x7FEB352D
    h = h xor (h ushr 15)
    h *= 0x846CA68B.toInt()
    return h xor (h ushr 16)
  }
}
