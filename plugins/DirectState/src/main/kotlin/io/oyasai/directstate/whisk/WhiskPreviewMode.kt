package io.oyasai.directstate.whisk

// プレビューの描き方
internal enum class WhiskPreviewMode(val displayName: String) {
  GREEDY("メッシュ"),
  OUTLINE("枠線");

  fun toggle(): WhiskPreviewMode = if (this == GREEDY) OUTLINE else GREEDY

  companion object {
    fun parse(raw: String?): WhiskPreviewMode? = raw?.let { value ->
      entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }
  }
}
