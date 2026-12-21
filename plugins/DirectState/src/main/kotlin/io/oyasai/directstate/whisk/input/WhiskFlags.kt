package io.oyasai.directstate.whisk.input

import io.oyasai.directstate.settings.PlayerSettings

// -a / -e / -b / -s / -k フラグの読み取りと上書き設定（- 単体で全OFF）
internal object WhiskFlags {
  val SUPPORTED = listOf('a', 'e', 'b', 's', 'k')

  sealed interface ParseResult {
    data class Valid(val flags: List<Char>) : ParseResult

    data class Invalid(val badChar: Char) : ParseResult
  }

  fun isFlagToken(token: String): Boolean = token.startsWith('-')

  fun parseFlags(args: List<String>): ParseResult {
    val result = LinkedHashSet<Char>()
    for (token in args) {
      if (!isFlagToken(token)) return ParseResult.Invalid(token.firstOrNull() ?: '-')
      for (ch in token.substring(1).lowercase()) {
        if (ch !in SUPPORTED) return ParseResult.Invalid(ch)
        result.add(ch)
      }
    }
    return ParseResult.Valid(result.toList())
  }

  fun label(flag: Char): String =
      when (flag) {
        'a' -> "空気無視"
        'e' -> "エンティティ"
        'b' -> "バイオーム"
        's' -> "選択追従"
        'k' -> "既存ブロック保護"
        else -> flag.toString()
      }

  fun value(settings: PlayerSettings, flag: Char): Boolean =
      when (flag) {
        'a' -> settings.whiskIgnoreAir
        'e' -> settings.whiskCopyEntities
        'b' -> settings.whiskCopyBiomes
        's' -> settings.whiskShowSelectionBox
        'k' -> settings.whiskKeepExisting
        else -> false
      }

  fun applyFlags(settings: PlayerSettings, flags: Collection<Char>) {
    val active = flags.toSet()
    settings.whiskIgnoreAir = 'a' in active
    settings.whiskCopyEntities = 'e' in active
    settings.whiskCopyBiomes = 'b' in active
    settings.whiskShowSelectionBox = 's' in active
    settings.whiskKeepExisting = 'k' in active
  }

  fun activeFlags(settings: PlayerSettings): List<Char> = SUPPORTED.filter { value(settings, it) }

  fun summary(settings: PlayerSettings): String =
      SUPPORTED.joinToString(" ") { f ->
        val mark = if (value(settings, f)) "ON" else "OFF"
        "-$f:$mark"
      }
}
