package io.oyasai.directstate.whisk.fawe

import com.sk89q.worldedit.extent.clipboard.Clipboard
import com.sk89q.worldedit.math.BlockVector3
import com.sk89q.worldedit.math.transform.AffineTransform
import com.sk89q.worldedit.math.transform.Transform
import com.sk89q.worldedit.regions.Region
import com.sk89q.worldedit.session.ClipboardHolder
import io.oyasai.directstate.whisk.WhiskClipboardHandle
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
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
  private val ownsClipboard: Boolean = !isPlayerClipboard
  private val refCount = AtomicInteger(1)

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

  override fun retain() {
    refCount.incrementAndGet()
  }

  override fun release() {
    if (refCount.get() <= 0) return
    if (refCount.decrementAndGet() == 0 && ownsClipboard) {
      holder?.clipboard?.let(::disposeClipboard)
    }
  }

  private fun applyTransform(step: AffineTransform) {
    transform =
        when (val current = transform) {
          // WorldEdit の AffineTransform.combine は concatenate (current * step) であり、
          // 先に step・後に current が適用されるため、回転後の反転軸や反転後の回転方向がずれる。
          // preConcatenate (step * current) にして現在の表示状態に対して world 軸で適用する。
          is AffineTransform -> current.preConcatenate(step)
          else -> current.combine(step)
        }
    holder?.transform = transform
  }

  companion object {
    fun flushClipboard(clipboard: Clipboard) {
      runCatching {
        clipboard.javaClass.getMethod("flush").invoke(clipboard)
      }
    }

    // FAWE のディスククリップボードは close() だけではファイルを消さないため、所有分のみ削除する
    fun disposeClipboard(clipboard: Clipboard) {
      val backingFile = resolveBackingFile(clipboard)
      runCatching {
        clipboard.javaClass.getMethod("close").invoke(clipboard)
      }
      if (backingFile != null) {
        runCatching {
          if (backingFile.exists()) backingFile.delete()
        }
      }
    }

    private fun resolveBackingFile(clipboard: Clipboard): File? {
      findFile(clipboard)?.let {
        return it
      }
      val parent =
          runCatching {
                clipboard.javaClass.getMethod("getParent").invoke(clipboard)
              }
              .getOrNull() ?: return null
      return findFile(parent)
    }

    private fun findFile(target: Any): File? =
        runCatching {
              target.javaClass.getMethod("getFile").invoke(target) as? File
            }
            .getOrNull()
  }
}
