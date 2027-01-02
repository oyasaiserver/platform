package icu.oyasai.games.planetarium

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f

/**
 * 四角い板を、斜めに伸ばした形。角の見えない細い光や、にじんだ楕円を作る。
 *
 * 表示エンティティは「回す・伸ばす・回す」の順でしか変形できないので、欲しい変形をこの3つに分けておく（特異値分解）。
 */
class Cut
private constructor(
    private val first: Quaternionf,
    private val scale: Vector3f,
    private val last: Quaternionf,
) {
  /** 中心を [middle] に置き、表と右の向きを [facing] にそろえる。 */
  fun at(middle: Vector3f, facing: Quaternionf): Transformation {
    val left = Quaternionf(facing).mul(last)
    val offset = first.transform(Vector3f(Projector.PLATE_CENTER)).mul(scale)
    return Transformation(Vector3f(middle).sub(left.transform(offset)), left, scale, first)
  }

  companion object {
    /** 隣り合う2辺が ([ux], [uy]) と ([vx], [vy]) の平行四辺形。 */
    private fun of(ux: Double, uy: Double, vx: Double, vy: Double): Cut {
      // 空白1文字の板は幅1/8・高さ1/4
      val (a, c) = 8 * ux to 8 * uy
      val (b, d) = 4 * vx to 4 * vy
      val (e, f) = (a + d) / 2 to (a - d) / 2
      val (g, h) = (c + b) / 2 to (c - b) / 2
      val (q, r) = sqrt(e * e + h * h) to sqrt(f * f + g * g)
      val (one, two) = atan2(g, f) to atan2(h, e)
      return Cut(
          Quaternionf().rotateZ(((two - one) / 2).toFloat()),
          Vector3f((q + r).toFloat(), (q - r).toFloat(), 1f),
          Quaternionf().rotateZ(((two + one) / 2).toFloat()),
      )
    }

    /** 右向きに長さ [length]、いちばん太い中央が [width] のひし形。両端へ向かって細くなる。 */
    fun needle(length: Double, width: Double) = of(length / 2, -width / 2, length / 2, width / 2)

    /** 右へ [length] の辺と、そこから右へ [lean]・上へ [height] の辺で囲んだ平行四辺形。 */
    fun slant(length: Double, lean: Double, height: Double) = of(length, .0, lean, height)

    /** 長径 [length]・短径 [width] の楕円に内接する平行四辺形。[turn] を変えて重ねると、角のない楕円に近づく。 */
    fun ellipse(length: Double, width: Double, turn: Double): Cut {
      val (a, b) = length / sqrt(2.0) to width / sqrt(2.0)
      return of(a * cos(turn), b * sin(turn), -a * sin(turn), b * cos(turn))
    }

    /** [a] から [b] へ向かって伸びる、両端の細い光。 */
    fun needleAt(a: Vector3f, b: Vector3f, width: Float): Transformation {
      val along = Vector3f(b).sub(a)
      val middle = Vector3f(a).add(b).div(2f)
      // 短すぎると回し方が急に変わるので、太さより十分長くしておく
      val length = max(along.length(), 2.5f * width)
      return needle(length.toDouble(), width.toDouble()).at(middle, Sky.facing(middle, along))
    }
  }
}
