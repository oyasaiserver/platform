package io.oyasai.directstate.phase

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import net.minecraft.core.BlockPos
import net.minecraft.world.phys.Vec3

/** プレイヤーごとのPhaseBuild実行時セッション状態。永続設定はPlayerSettingsが保持する。 */
internal class PhaseSession(
    val playerId: UUID,
) {
  var enabled: Boolean = false
  var savedBaseScale: Double = 1.0
  var lookahead: Double = DEFAULT_LOOKAHEAD
  var lastPosition: Vec3? = null
  var stationaryTicks: Int = 0
  val phasedBlocks: MutableMap<BlockPos, GhostEntry> = HashMap()
  val phasedPositions: MutableSet<BlockPos> = ConcurrentHashMap.newKeySet()

  class GhostEntry(
      var displayEntityId: Int, // -1 if currently hidden (e.g. eye block or ghost off)
      var stateHash: Int = 0,
  ) {
    val hasDisplay: Boolean
      get() = displayEntityId != -1
  }

  companion object {
    const val DEFAULT_SCALE = 1.0
    const val MIN_SCALE = 0.1
    const val MAX_SCALE = 1.0

    const val DEFAULT_MARGIN = 0.25
    const val MIN_MARGIN = 0.0
    const val MAX_MARGIN = 1.5

    const val DEFAULT_LOOKAHEAD = 1.5
  }
}
