package io.oyasai.directstate.whisk.fawe

import com.sk89q.worldedit.math.BlockVector3
import com.sk89q.worldedit.math.transform.AffineTransform
import com.sk89q.worldedit.math.transform.Transform
import com.sk89q.worldedit.regions.Region
import com.sk89q.worldedit.session.ClipboardHolder
import io.oyasai.directstate.whisk.WhiskClipboardHandle
import org.bukkit.Axis

// FAWE のクリップボード（おおきい範囲は元の Region）と回転・反転をまとめて持つ
internal class WhiskClipboardSession(
    val holder: ClipboardHolder? = null,
    val baseOrigin: BlockVector3,
    val sourceMin: BlockVector3 = BlockVector3.ZERO,
    val sourceMax: BlockVector3 = BlockVector3.ZERO,
    val sourceMask: Set<Long>? = null,
    val sourceRegion: Region? = null,
    val isHugeSelection: Boolean = false,
    val isPlayerClipboard: Boolean = false,
) : WhiskClipboardHandle {
  var transform: Transform = holder?.transform ?: AffineTransform()
    private set

  override fun rotateCW() {
    applyTransform(AffineTransform().rotateY(-90.0))
  }

  override fun flip(axis: Axis) {
    val flipStep =
        when (axis) {
          Axis.X -> AffineTransform().scale(-1.0, 1.0, 1.0)
          Axis.Y -> AffineTransform().scale(1.0, -1.0, 1.0)
          Axis.Z -> AffineTransform().scale(1.0, 1.0, -1.0)
        }
    applyTransform(flipStep)
  }

  override fun isIdentityTransform(): Boolean = transform.isIdentity

  private fun applyTransform(step: Transform) {
    transform = transform.combine(step)
    holder?.transform = transform
  }
}
