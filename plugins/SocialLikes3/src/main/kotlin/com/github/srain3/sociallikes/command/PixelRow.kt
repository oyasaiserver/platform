package com.github.srain3.sociallikes.command

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.Style
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.`object`.ObjectContents

/** 本文1行の幅。GUI 倍率3・1024x768 の窓でも切れない値。 */
internal const val PIXEL_ROW_WIDTH = 300

/** 太字にすると、見えない 1px になる文字（送り幅0 + 太字の1px）。 */
private const val ZERO_WIDTH = '\u200C'
private val VANILLA_FONT = Key.key("minecraft", "default")
/** 標準フォントの `█`・`▄` の送り幅。 */
private const val BLOCK_ADVANCE = 9

/** `minecraft:uniform` の U+0020〜U+007E の送り幅（26.3 の GNU Unifont から算出）。 */
private const val ASCII_ADVANCES =
    "41344441224423244344444444223434444444444344444444444444444242442444443443343444444434444443134"

/** `minecraft:uniform` での送り幅。画面に出す固定の文言と、プレイヤー名の文字だけを正しく扱う。 */
internal fun pixelAdvance(text: String): Int = text.sumOf { char ->
  when (char) {
    in ' '..'~' -> ASCII_ADVANCES[char - ' '].digitToInt()
    ZERO_WIDTH -> 0
    '▏' -> 1
    '▍' -> 2
    '−',
    '±' -> 4
    '›' -> 2
    else -> uniformDialogAdvance(char)
  }
}

/** 文字を 1px 単位で並べる1行。位置は左端からの px で指定する。右へ送るだけで、左へは戻せない。 */
internal class PixelRow {
  private class Part(val text: String, val style: Style)

  private val parts = mutableListOf<Any>()
  var width = 0
    private set

  private fun add(text: String, style: Style, advance: Int): PixelRow {
    if (text.isEmpty()) return this
    val last = parts.lastOrNull()
    if (last is Part && last.style == style) {
      parts[parts.lastIndex] = Part(last.text + text, style)
    } else {
      parts += Part(text, style)
    }
    width += advance
    return this
  }

  fun text(value: String, color: TextColor, extra: Style = Style.empty()): PixelRow =
      add(value, extra.color(color), pixelAdvance(value))

  fun pad(px: Int, style: Style = Style.empty()): PixelRow {
    if (px <= 0) return this
    add(" ".repeat(px / 4), style, px / 4 * 4)
    return add(
        ZERO_WIDTH.toString().repeat(px % 4),
        style.decorate(TextDecoration.BOLD),
        px % 4,
    )
  }

  /** [x] まで空ける。すでに過ぎていれば何もしない。 */
  fun to(x: Int, style: Style = Style.empty()): PixelRow = pad(x - width, style)

  fun right(x: Int, value: String, color: TextColor, extra: Style = Style.empty()): PixelRow =
      to(x - pixelAdvance(value)).text(value, color, extra)

  fun center(x: Int, value: String, color: TextColor, extra: Style = Style.empty()): PixelRow =
      to(x - pixelAdvance(value) / 2).text(value, color, extra)

  /** 1px 刻みの横棒。1文字ごとの隙間は、同じ色の影で埋める。 */
  fun bar(px: Int, color: TextColor, extra: Style = Style.empty()): PixelRow {
    if (px <= 0) return this
    val tail = listOf("", "▏", "▍", "▋")[px % 4]
    return add("▉".repeat(px / 4) + tail, extra.color(color).shadowColor(solid(color)), px)
  }

  /** 縦棒の1段。影と下線で、右の列と下の行の隙間を埋める。 */
  fun blocks(char: Char, count: Int, color: TextColor, extra: Style = Style.empty()): PixelRow =
      add(
          char.toString().repeat(count),
          extra
              .color(color)
              .font(VANILLA_FONT)
              .shadowColor(solid(color))
              .decorate(TextDecoration.UNDERLINED),
          BLOCK_ADVANCE * count,
      )

  /** 右と下に 1px の隙間が空く、8x8 のマス。 */
  fun cell(color: TextColor, extra: Style = Style.empty()): PixelRow =
      add(
          "█",
          extra.color(color).font(VANILLA_FONT).shadowColor(ShadowColor.none()),
          BLOCK_ADVANCE,
      )

  fun head(uuid: java.util.UUID): PixelRow {
    parts +=
        Component.`object`(ObjectContents.playerHead(uuid))
            .color(PixelColors.TEXT)
            .shadowColor(ShadowColor.none())
    width += 8
    return this
  }

  /** 中央揃えの本文で左端がそろうように、右端まで空白で埋めて返す。 */
  fun build(): List<Component> {
    to(PIXEL_ROW_WIDTH)
    return parts.map { if (it is Part) Component.text(it.text, it.style) else it as Component }
  }

  private fun solid(color: TextColor): ShadowColor = ShadowColor.shadowColor(color, 255)
}

internal object PixelColors {
  val TEXT: TextColor = TextColor.color(0xffffff)
  val SUB: TextColor = TextColor.color(0xe6ebf1)
  val FAINT: TextColor = TextColor.color(0xc3ccd7)
  val ACCENT: TextColor = TextColor.color(0x86ee93)
  val ACCENT_DIM: TextColor = TextColor.color(0x3f8a57)
  val GIVEN: TextColor = TextColor.color(0x7fd4ff)
  val OTHER: TextColor = TextColor.color(0x6d9fd6)
  val GLOBAL: TextColor = TextColor.color(0x9aa5b5)
  val TRACK: TextColor = TextColor.color(0x39424f)
  val GRID: TextColor = TextColor.color(0x8b96a5)
  val RANKS: List<TextColor> = listOf(0xffc94d, 0xd5dbe3, 0xd99a6c).map { TextColor.color(it) }
  val HEAT: List<TextColor> =
      listOf(0x2b323d, 0x2f5c40, 0x418f57, 0x66c877, 0xb6ffbd).map { TextColor.color(it) }
}

internal fun hoverStyle(text: String): Style =
    Style.style().hoverEvent(HoverEvent.showText(Component.text(text))).build()

internal fun linkStyle(key: Key, tooltip: String): Style =
    hoverStyle(tooltip).clickEvent(ClickEvent.custom(key))

internal fun joinPixelRows(rows: List<List<Component>>): Component {
  val builder = Component.text().style(Style.style().font(DIALOG_FONT).build())
  rows.forEachIndexed { index, parts ->
    if (index > 0) builder.append(Component.newline())
    builder.append(parts)
  }
  return builder.build()
}
