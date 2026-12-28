package com.github.srain3.sociallikes.command

import net.kyori.adventure.key.Key

internal const val DIALOG_NBSP = '\u00A0'
// 2026-08-17:
// \u53F3\u8EF8\u306E\u4F59\u767D\u306F\u5143\u3005"\u2581\u2581\u2581"(hiddenColor\u3067\u5857\u3063\u3066\u898B\u3048\u306A\u304F\u3059\u308B\u60F3\u5B9A)\u3060\u3063\u305F\u304C\u3001\u5B9F\u6A5F\u3067\u306F
// \u2581\u306E\u898B\u305F\u76EE\u306E\u7DDA\u304ChiddenColor\u3067\u3082\u8584\u304F\u898B\u3048\u3066\u3057\u307E\u3063\u3066\u3044\u305F(\u30E6\u30FC\u30B6\u30FC\u6307\u6458)\u3002NBSP\u306F\u4E2D\u8EAB\u304C\u7A7A\u306E\u30B0\u30EA\u30D5
// \u306A\u306E\u3067\u8272\u306B\u95A2\u4FC2\u306A\u304F\u672C\u5F53\u306B\u4F55\u3082\u63CF\u753B\u3055\u308C\u306A\u3044\u3002
internal const val DIALOG_FULL_SPACE = '\u3000'

internal val DIALOG_FONT = Key.key("minecraft", "uniform")

internal data class DialogGlyphMetric(
    val char: Char,
    val codePoint: Int,
    val sourceWidth: Int,
    val paintedLeft: Int?,
    val paintedRight: Int?,
    val paintedWidth: Int,
    val drawnWidth: Double,
    val advance: Int,
) {
  val repeatGap: Double
    get() = advance - drawnWidth

  val connectsWhenRepeated: Boolean
    get() = repeatGap <= 0.0
}

// 2026-08-17: advanceの値を UnihexFont$UnicodeTextureGlyph.getAdvance() の実式
// ( advance = (right - left + 1) / 2 + 1, int除算 ) で再計算し、
// 従来の一律5px/9pxだったものを修正した。
// left/right/paintedWidth は元々正しかったため変更していない。
internal val dialogMeasuredGlyphMetrics =
    listOf(
        DialogGlyphMetric('█', 0x2588, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('-', 0x002D, 8, 2, 5, 4, 2.0, 3),
        DialogGlyphMetric('▉', 0x2589, 8, 0, 6, 7, 3.5, 4),
        DialogGlyphMetric('▊', 0x258A, 8, 0, 5, 6, 3.0, 4),
        DialogGlyphMetric('▋', 0x258B, 8, 0, 4, 5, 2.5, 3),
        DialogGlyphMetric('▌', 0x258C, 8, 0, 3, 4, 2.0, 3),
        DialogGlyphMetric('▐', 0x2590, 8, 4, 7, 4, 2.0, 3),
        DialogGlyphMetric('▀', 0x2580, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('▄', 0x2584, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('▁', 0x2581, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('▂', 0x2582, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('▃', 0x2583, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('▅', 0x2585, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('▆', 0x2586, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('▇', 0x2587, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('■', 0x25A0, 8, 1, 7, 7, 3.5, 4),
        DialogGlyphMetric('▮', 0x25AE, 8, 2, 5, 4, 2.0, 3),
        DialogGlyphMetric('▯', 0x25AF, 8, 2, 5, 4, 2.0, 3),
        DialogGlyphMetric('▰', 0x25B0, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('▱', 0x25B1, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('⬛', 0x2B1B, 16, 1, 14, 14, 7.0, 8),
        DialogGlyphMetric('⬜', 0x2B1C, 16, 1, 14, 14, 7.0, 8),
        DialogGlyphMetric('◼', 0x25FC, 8, 1, 6, 6, 3.0, 4),
        DialogGlyphMetric('▔', 0x2594, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('─', 0x2500, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('│', 0x2502, 8, 4, 4, 1, 0.5, 1),
        DialogGlyphMetric('▼', 0x25BC, 8, 1, 6, 6, 3.0, 4),
        // 以下3件は前回のテーブルに存在せず uniformUnifontAdvance() のフォールバック(一律5px)に
        // 頼っていたため、`░` だけ実際には1px狭いことが未反映だった（活動ヒートマップの列ズレの原因）。
        DialogGlyphMetric('░', 0x2591, 8, 0, 6, 7, 3.5, 4),
        DialogGlyphMetric('▒', 0x2592, 8, 0, 7, 8, 4.0, 5),
        DialogGlyphMetric('▓', 0x2593, 8, 0, 7, 8, 4.0, 5),
        // 2026-08-17: `…`(U+2026)もフォールバックの一律5px扱いだったが実際は4px。
        // compactDialogText()で文字を切り詰めるときに付与されるため、ランキング・建築タイトル等
        // 名前が切り詰められた行だけ1pxずれる原因になっていた（ユーザー指摘、現在は省略記号自体を
        // 使わない方式に変更したため実際には使われないが、記録として残す）。
        DialogGlyphMetric('…', 0x2026, 8, 1, 7, 7, 3.5, 4),
        // 2026-08-17: 半角`_`(U+005F、名前に含まれうる)もフォールバックの一律5px扱いだったが実際は
        // 4px。プレイヤー名のパディング計算自体は文字数ベースなので影響しないが、幅計算に
        // uniformDialogAdvanceを経由する箇所のために正しい値を登録しておく。
        DialogGlyphMetric('_', 0x005F, 8, 1, 7, 7, 3.5, 4),
    )

private val dialogGlyphMetricByChar = dialogMeasuredGlyphMetrics.associateBy { it.char }

private val dialogFullWidthAdvanceRanges =
    listOf(
        0x3000..0x30FF,
        0x3200..0x9FFF,
        0x1100..0x11FF,
        0x3130..0x318F,
        0xA960..0xA97F,
        0xAC00..0xD7FF,
        0xF900..0xFAFF,
        0xFF01..0xFF5E,
    )

internal val dialogFullWidthMeasuredGlyphMetrics =
    listOf(
        DialogGlyphMetric('　', 0x3000, 16, null, null, 0, 0.0, 9),
        DialogGlyphMetric('＿', 0xFF3F, 16, 0, 15, 16, 8.0, 9),
        DialogGlyphMetric('％', 0xFF05, 16, 2, 13, 12, 6.0, 9),
        DialogGlyphMetric('＃', 0xFF03, 16, 2, 12, 11, 5.5, 9),
        DialogGlyphMetric('＠', 0xFF20, 16, 2, 13, 12, 6.0, 9),
    )

internal fun uniformDialogAdvance(text: String): Int = text.sumOf { uniformDialogAdvance(it) }

internal fun uniformDialogAdvance(char: Char): Int =
    when (char) {
      ' ' -> 4
      else -> dialogGlyphMetricByChar[char]?.advance ?: uniformUnifontAdvance(char)
    }

private fun uniformUnifontAdvance(char: Char): Int {
  val codePoint = char.code
  return if (dialogFullWidthAdvanceRanges.any { codePoint in it }) 9 else 5
}

internal fun nbsp(count: Int): String = DIALOG_NBSP.toString().repeat(count.coerceAtLeast(0))

internal fun fullSpace(count: Int): String =
    DIALOG_FULL_SPACE.toString().repeat(count.coerceAtLeast(0))

private fun String.padStartNbsp(length: Int): String =
    if (this.length >= length) this else nbsp(length - this.length) + this

private fun String.padStartFullWidth(length: Int): String =
    if (this.length >= length) this else fullSpace(length - this.length) + this

internal fun toDialogFullWidth(text: String): String =
    buildString(text.length) {
      text.forEach { char ->
        append(
            when (char) {
              ' ' -> DIALOG_FULL_SPACE
              in '!'..'~' -> (char.code + 0xFEE0).toChar()
              else -> char
            }
        )
      }
    }

/**
 * [toDialogFullWidth]と同じだが、小数点`.`だけ半角のまま残す(2026-08-17ユーザー判断: "３８．５"では
 * なく"３８.５"にする)。ドット自体は幅計算に使われないため(数値の末尾に付く自由テキストとして扱う)、 固定幅グリッドの一部では使わないこと。
 */
internal fun toDialogFullWidthKeepDot(text: String): String =
    buildString(text.length) {
      text.forEach { char ->
        append(
            when (char) {
              '.' -> '.'
              ' ' -> DIALOG_FULL_SPACE
              in '!'..'~' -> (char.code + 0xFEE0).toChar()
              else -> char
            }
        )
      }
    }
