package io.oyasai.directstate.whisk

// 操作モード
internal enum class WhiskToolType(val displayName: String) {
  MOVE("移動"),
  CLONE("複製"),
  STACK("スタック");

  fun next(): WhiskToolType = entries[(ordinal + 1) % entries.size]

  companion object {
    fun parse(raw: String?): WhiskToolType? = raw?.let { value ->
      entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }
  }
}
