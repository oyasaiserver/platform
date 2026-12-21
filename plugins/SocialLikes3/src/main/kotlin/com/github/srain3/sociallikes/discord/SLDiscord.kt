package com.github.srain3.sociallikes.discord

import com.github.srain3.sociallikes.CustomYaml
import com.github.srain3.sociallikes.Tools
import com.github.srain3.sociallikes.datas.SLData
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.awt.Color
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.format.DateTimeFormatter
import org.bukkit.Bukkit

/** Discord関連 */
object SLDiscord {
  private const val API = "https://discord.com/api/v10"
  private const val MAX_ATTEMPTS = 3
  private val http = HttpClient.newHttpClient()
  @Volatile private var botToken: String? = null

  private lateinit var config: CustomYaml
  private var textChID: Long? = null

  fun enable() {
    config = CustomYaml("DiscordConfig.yml", fromJar = true)
    val token = config.getString("Bot_Token") ?: return
    if (token.isBlank()) {
      Tools.plugin.logger.warning("DiscordConfig.ymlのTokenが空です！")
      return
    }
    val textIDStr = config.getString("TextCH") ?: return
    if (textIDStr.isBlank()) {
      Tools.plugin.logger.warning("DiscordConfig.ymlのTextCHが空です！")
      return
    }
    textChID =
        textIDStr.toLongOrNull()
            ?: kotlin.run {
              Tools.plugin.logger.warning("DiscordConfig.ymlのTextCHのIDが不明です！")
              return
            }

    http
        .sendAsync(request(token, "/users/@me").GET().build(), HttpResponse.BodyHandlers.ofString())
        .whenComplete { response, _ ->
          if (response?.statusCode() == 200) {
            botToken = token
          } else {
            Tools.plugin.logger.warning("Failed to connect to Discord! Disabling plugin!")
          }
        }
  }

  fun disable() {
    botToken = null
  }

  fun sendSLEmbedMsg(slData: SLData): Long {
    val channel = textChannelOrWarn() ?: return 0L
    val message = call(channel, "/messages", "POST", embedPayload(slEmbed(slData)))
    val id = JsonParser.parseString(message).asJsonObject["id"].asString
    val reaction = URLEncoder.encode("👍", Charsets.UTF_8)
    runCatching {
          sendWithRetry(
              request(
                      channel.token,
                      "/channels/${channel.id}/messages/$id/reactions/$reaction/@me",
                  )
                  .PUT(HttpRequest.BodyPublishers.noBody())
                  .build()
          )
        }
        .onFailure { Tools.plugin.logger.warning("[SL3] Discord reaction failed: ${it.message}") }
    return id.toLong()
  }

  private fun blueMapURL(slData: SLData): String {
    val address = config.getString("Server_IP") ?: return "none"
    val loc = slData.loc
    return "http://$address/#${slData.worldName}:${loc.x.toInt()}:${loc.y.toInt()}:${loc.z.toInt()}:40:0:0:0:0:perspective"
  }

  fun deleteSLToMsg(slData: SLData) {
    if (slData.discordTextID == 0L) return
    Thread {
          try {
            val channel = textChannelOrWarn() ?: return@Thread
            val embed =
                embed(
                    "【削除済み】【SocialLikes】" + slData.title,
                    "ID:${slData.id} (この看板は削除されました)",
                    "Author: " +
                        (Bukkit.getOfflinePlayer(slData.owner).name ?: "Unknown") +
                        " | ${slData.time.format(DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"))}",
                    "Status: 削除済み",
                    Color.GRAY,
                )
            call(channel, "/messages/${slData.discordTextID}", "PATCH", embedPayload(embed))
          } catch (e: Exception) {
            Tools.plugin.logger.warning("[SL3] Discord deleteSLToMsg edit failed: ${e.message}")
          }
        }
        .start()
  }

  fun changeSLDataToMsg(slData: SLData) {
    if (slData.discordTextID == 0L) return
    Thread {
          val channel = textChannelOrWarn() ?: return@Thread
          call(channel, "/messages/${slData.discordTextID}", "PATCH", embedPayload(slEmbed(slData)))
        }
        .start()
  }

  private class Channel(val token: String, val id: Long)

  private fun textChannelOrWarn(): Channel? {
    val token = botToken
    val id = textChID
    if (token == null || id == null) {
      Bukkit.getLogger().warning("[SL3] sendSLEmbedMsgのtextChannelがnullです")
      return null
    }
    return Channel(token, id)
  }

  private fun request(token: String, path: String) =
      HttpRequest.newBuilder(URI.create(API + path)).header("Authorization", "Bot $token")

  private fun call(channel: Channel, path: String, method: String, body: JsonObject): String {
    val response =
        sendWithRetry(
            request(channel.token, "/channels/${channel.id}$path")
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body.toString()))
                .build()
        )
    if (response.statusCode() !in 200..299) {
      throw IOException("Discord API returned ${response.statusCode()}: ${response.body()}")
    }
    return response.body()
  }

  private fun sendWithRetry(request: HttpRequest): HttpResponse<String> {
    repeat(MAX_ATTEMPTS - 1) {
      val response = http.send(request, HttpResponse.BodyHandlers.ofString())
      if (response.statusCode() != 429) return response
      val seconds = response.headers().firstValue("Retry-After").orElse(null)?.toDoubleOrNull()
      Thread.sleep(((seconds ?: 1.0) * 1000).toLong().coerceIn(0, 10_000))
    }
    return http.send(request, HttpResponse.BodyHandlers.ofString())
  }

  private fun embedPayload(embed: JsonObject) =
      JsonObject().apply { add("embeds", JsonArray().apply { add(embed) }) }

  private fun embed(
      title: String,
      description: String,
      fieldName: String,
      fieldValue: String,
      color: Color,
  ) =
      JsonObject().apply {
        addProperty("title", title)
        addProperty("description", description)
        add(
            "fields",
            JsonArray().apply {
              add(
                  JsonObject().apply {
                    addProperty("name", fieldName)
                    addProperty("value", fieldValue)
                    addProperty("inline", false)
                  }
              )
            },
        )
        addProperty("color", color.rgb and 0xFFFFFF)
      }

  private fun slEmbed(slData: SLData) =
      embed(
          "【SocialLikes】" + slData.title,
          "ID:${slData.id}",
          "Author: " +
              Bukkit.getPlayer(slData.owner)?.name +
              " | ${slData.time.format(DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"))}",
          "BlueMap: ${blueMapURL(slData)}",
          Color.PINK,
      )
}
