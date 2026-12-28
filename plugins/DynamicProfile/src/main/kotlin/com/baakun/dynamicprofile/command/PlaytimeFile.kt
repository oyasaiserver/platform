package com.baakun.dynamicprofile.command

import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/** 無関係な統計は復元せず、未知のキーが混じっていても有効なプレイ時間を使う。 */
internal fun readPlaytime(path: Path): Int =
    try {
      JsonReader(Files.newBufferedReader(path)).use { json ->
        json.strictness = Strictness.STRICT
        var ticks: Int? = null
        var legacy = 0
        json.fields { key ->
          when (key) {
            "stats" ->
                json.fields { group ->
                  if (group == "minecraft:custom") {
                    json.fields { name ->
                      when (name) {
                        "minecraft:play_time" -> ticks = json.number()
                        "minecraft:play_one_minute" -> legacy = json.number()
                        else -> json.skipValue()
                      }
                    }
                  } else json.skipValue()
                }
            "stat.playOneMinute" -> legacy = json.number()
            else -> json.skipValue()
          }
        }
        if (json.peek() == JsonToken.END_DOCUMENT) ticks ?: legacy else 0
      }
    } catch (_: IOException) {
      0
    }

private inline fun JsonReader.fields(read: (String) -> Unit) {
  if (peek() != JsonToken.BEGIN_OBJECT) {
    skipValue()
    return
  }
  beginObject()
  while (hasNext()) read(nextName())
  endObject()
}

private fun JsonReader.number(): Int {
  if (peek() == JsonToken.NUMBER) return nextString().toIntOrNull() ?: 0
  skipValue()
  return 0
}
