package com.github.sahyuya.oyasaiMusic.audio

/** [blocks] は空気も含め、読み取れたブロックを x, y, z の走査順で保持する。 */
internal data class CircuitSnapshot(
    val region: CircuitRegion,
    val blocks: Map<CircuitPos, CircuitBlock>,
)

/**
 * 通常の伝播は選択範囲内なら読取失敗の座標も通る。救済経路で使うブロックの有無とは区別する。 直方体以外の選択範囲では、外接直方体の中で選択されていない座標を [excluded] に保持する。
 */
internal data class CircuitRegion(
    val min: CircuitPos,
    val max: CircuitPos,
    val excluded: Set<CircuitPos> = emptySet(),
) {
  operator fun contains(pos: CircuitPos): Boolean =
      pos.x in min.x..max.x && pos.y in min.y..max.y && pos.z in min.z..max.z && pos !in excluded
}

internal data class CircuitPos(val x: Int, val y: Int, val z: Int) {
  // 広い範囲では標準のハッシュ（乗数31）が衝突しやすいので、軸ごとにビットをずらす。
  override fun hashCode(): Int = x xor (z shl 12) xor (y shl 24)

  fun add(dx: Int, dy: Int, dz: Int) = CircuitPos(x + dx, y + dy, z + dz)

  fun offset(face: CircuitDirection) = add(face.dx, face.dy, face.dz)
}

internal enum class CircuitDirection(val dx: Int, val dy: Int, val dz: Int) {
  NORTH(0, 0, -1),
  EAST(1, 0, 0),
  SOUTH(0, 0, 1),
  WEST(-1, 0, 0),
  UP(0, 1, 0),
  DOWN(0, -1, 0);

  val opposite: CircuitDirection
    get() =
        when (this) {
          NORTH -> SOUTH
          EAST -> WEST
          SOUTH -> NORTH
          WEST -> EAST
          UP -> DOWN
          DOWN -> UP
        }

  companion object {
    val HORIZONTAL_FACES = listOf(NORTH, EAST, SOUTH, WEST)
  }
}

internal enum class WireConnection {
  NONE,
  SIDE,
  UP,
}

internal sealed interface CircuitBlock {
  val isOccluding: Boolean

  /** 種別だけがダストと判明していて、接続面の取得自体ができない場合も含む。 */
  val isWire: Boolean
    get() = this is Wire

  data class Source(
      val support: CircuitPos? = null,
      override val isOccluding: Boolean = false,
  ) : CircuitBlock

  data class Wire(
      val connections: Map<CircuitDirection, WireConnection> = emptyMap(),
      override val isOccluding: Boolean = false,
  ) : CircuitBlock {
    fun getFace(face: CircuitDirection): WireConnection = connections[face] ?: WireConnection.NONE

    val hasConnectionInfo =
        CircuitDirection.HORIZONTAL_FACES.any { getFace(it) != WireConnection.NONE }
  }

  data class Repeater(
      val facing: CircuitDirection,
      val delay: Int,
      override val isOccluding: Boolean = false,
  ) : CircuitBlock

  data class Note(
      val instrument: Int,
      val pitch: Byte,
      val delayMs: Double = 0.0,
      val volume: Int = 100,
      val pan: Int = 0,
      val customSound: String? = null,
      val customSoundSeed: Long? = null,
      override val isOccluding: Boolean = true,
  ) : CircuitBlock

  data class Other(
      override val isOccluding: Boolean,
      override val isWire: Boolean = false,
  ) : CircuitBlock
}
