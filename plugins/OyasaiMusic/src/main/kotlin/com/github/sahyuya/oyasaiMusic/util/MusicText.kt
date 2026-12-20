package com.github.sahyuya.oyasaiMusic.util

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer

/** 曲名とプレイリスト名専用。保存する原文から表示・検索の両方を生成する。 */
object MusicText {
  private val token = Regex("""&&|&#[0-9a-fA-F]{6}|&[0-9a-fl-or]|§[0-9a-fk-orA-FK-ORxX]?""")

  private fun convert(raw: String, styled: Boolean): String = buildString {
    var start = 0
    var hasFormatting = false
    for (match in token.findAll(raw)) {
      val i = match.range.first
      append(raw, start, i)
      val code = match.value
      // R&B や rock&roll を保護。明示的な装飾開始後は英字の直後でも色を変更できる。
      val insideWord = i > 0 && !hasFormatting && (raw[i - 1] in 'A'..'Z' || raw[i - 1] in 'a'..'z')
      when {
        code.startsWith('§') -> Unit
        code == "&&" -> append('&')
        code.length == 2 && insideWord -> append(code)
        else -> {
          hasFormatting = true
          if (styled) {
            if (code[1] == '#') {
              append("§x")
              code.drop(2).forEach { append('§').append(it) }
            } else append('§').append(code[1])
          }
        }
      }
      start = match.range.last + 1
    }
    append(raw, start, raw.length)
  }

  fun plain(raw: String): String = convert(raw, false)

  /** 旧データに装飾コードだけの名前があっても、名前そのものを消さない。 */
  fun searchable(raw: String): String = plain(raw).ifBlank { raw }

  private fun styled(raw: String): String {
    val result = convert(raw, true)
    return if ('§' in result && plain(raw).isBlank()) raw.replace("§", "") else result
  }

  /** 既存の Bukkit 文字列通知用。後続の文章へ装飾が漏れないよう元の色に戻す。 */
  fun legacy(raw: String, restore: Char = 'a'): String = styled(raw) + "§" + restore

  fun display(raw: String, color: TextColor = NamedTextColor.WHITE): Component =
      Component.empty()
          .color(color)
          .decoration(TextDecoration.ITALIC, false)
          .append(LegacyComponentSerializer.legacySection().deserialize(styled(raw)))
}
