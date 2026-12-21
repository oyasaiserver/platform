package io.oyasai.directstate.whisk.preview

// ボックスが多すぎたら、LOD 粗視化＋Greedy Merge で上限内にまとめる
internal object MeshDecimator {
  fun decimate(boxes: List<GreedyMesher.MergedBox>, limit: Int): List<GreedyMesher.MergedBox> =
      VoxelLodMesher.meshBoxesLod(boxes, limit)

  // 座標をバラすための簡易ハッシュ（WireframeExtractor 等で使用）
  fun spatialHash(x: Int, y: Int, z: Int): Int {
    var h = (x * 0x9E3779B1.toInt()) xor (y * 0x85EBCA77.toInt()) xor (z * 0xC2B2AE3D.toInt())
    h = h xor (h ushr 16)
    h *= 0x7FEB352D
    h = h xor (h ushr 15)
    h *= 0x846CA68B.toInt()
    return h xor (h ushr 16)
  }
}
