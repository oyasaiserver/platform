package com.baakun.dynamicprofile.promotion.discord

import com.baakun.dynamicprofile.data.PromotionRecord
import com.baakun.dynamicprofile.data.PromotionType
import com.baakun.dynamicprofile.promotion.rank.RankManager
import com.baakun.dynamicprofile.util.Tools.plugin
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.UUID

object SendEmbedMessage {
  var url_promotion = plugin.config.getString("webhook-url", "") ?: ""
  private const val MAX_ATTEMPTS = 3
  private val http = HttpClient.newHttpClient()

  private fun sendWithRetry(request: HttpRequest): HttpResponse<String> {
    repeat(MAX_ATTEMPTS - 1) {
      val response = http.send(request, HttpResponse.BodyHandlers.ofString())
      if (response.statusCode() != 429) return response
      val seconds = response.headers().firstValue("Retry-After").orElse(null)?.toDoubleOrNull()
      Thread.sleep(((seconds ?: 1.0) * 1000).toLong().coerceIn(0, 10_000))
    }
    return http.send(request, HttpResponse.BodyHandlers.ofString())
  }

  private fun field(inline: Boolean, name: String, value: String) =
      JsonObject().apply {
        addProperty("name", name)
        addProperty("value", value)
        addProperty("inline", inline)
      }

  fun sendPromotionNotification(
      targetUUID: UUID,
      targetName: String?,
      promoterName: String?,
      record: PromotionRecord,
  ) {
    val prevRank = RankManager.getRankByGroupName(record.previousRank)
    val newRank = RankManager.getRankByGroupName(record.newRank)
    if (prevRank == null || newRank == null) {
      plugin.logger.warning("Invalid rank: ${record.previousRank} or ${record.newRank}")
      return
    }
    if (url_promotion.isEmpty()) {
      plugin.logger.warning("Webhook URL is not set.")
      return
    }
    val color = if (record.type == PromotionType.PROMOTE) 0x00FF00 else 0xFF0000
    val title =
        if (record.type == PromotionType.PROMOTE) if (record.isForced) "**特例**昇格！" else "昇格！"
        else "降格！"
    val rotate = if (record.type == PromotionType.PROMOTE) "" else "y=140"

    val lastBuildID =
        if (record.lastBuildID == Integer.MIN_VALUE) "なし（何故）" else record.lastBuildID.toString()

    val info =
        StringBuilder()
            .append("プレイ時間: ${record.playedSec/3600}時間\n")
            .append("最後の建築: ${lastBuildID}\n")
            .append("建築数: ${record.builds}\n")
            .append("レベル: ${record.lastLv}\n")
            .append("${targetUUID}\n")
            .toString()

    val embed =
        JsonObject().apply {
          addProperty("color", color)
          addProperty("title", title)
          addProperty("description", "対象: ${targetName}")
          add(
              "fields",
              JsonArray().apply {
                add(field(true, "元のランク", prevRank.name))
                add(field(true, "新しいランク", newRank.name))
                add(field(false, "備考", record.note))
                add(field(false, "情報", info))
              },
          )
          add(
              "thumbnail",
              JsonObject().apply { addProperty("url", "https://vzge.me/bust/${targetName}?y=-40") },
          )
          add(
              "footer",
              JsonObject().apply {
                addProperty("text", "Promoted by ${promoterName}・業務ありがとう")
                addProperty("icon_url", "https://vzge.me/bust/${promoterName}?${rotate}")
              },
          )
        }
    val body = JsonObject().apply { add("embeds", JsonArray().apply { add(embed) }) }
    val request =
        HttpRequest.newBuilder(URI.create(url_promotion))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build()
    Thread.ofVirtual().start {
      try {
        val response = sendWithRetry(request)
        if (response.statusCode() !in 200..299) {
          plugin.logger.warning(
              "Promotion webhook returned ${response.statusCode()}: ${response.body()}"
          )
        }
      } catch (e: Exception) {
        plugin.logger.warning("Failed to send promotion webhook: ${e.message}")
      }
    }
  }
}
