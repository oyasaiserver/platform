package io.oyasai.oyasaiAdminTools.utils

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.UUID

object DiscordWebhook {
  private const val MAX_ATTEMPTS = 3
  private val http = HttpClient.newHttpClient()

  fun field(inline: Boolean, name: String, value: String): JsonObject =
      JsonObject().apply {
        addProperty("name", name)
        addProperty("value", value)
        addProperty("inline", inline)
      }

  fun sendContent(url: String, content: String) {
    sendJson(url, JsonObject().apply { addProperty("content", content) })
  }

  fun sendEmbed(url: String, embed: JsonObject) {
    sendJson(url, JsonObject().apply { add("embeds", JsonArray().apply { add(embed) }) })
  }

  fun sendFile(url: String, data: ByteArray, fileName: String) {
    val boundary = UUID.randomUUID().toString()
    val body =
        ByteArrayOutputStream().apply {
          write(
              ("--$boundary\r\n" +
                      "Content-Disposition: form-data; name=\"files[0]\"; filename=\"$fileName\"\r\n" +
                      "Content-Type: application/octet-stream\r\n\r\n")
                  .toByteArray()
          )
          write(data)
          write("\r\n--$boundary--\r\n".toByteArray())
        }
    send(
        HttpRequest.newBuilder(URI.create(url))
            .header("Content-Type", "multipart/form-data; boundary=$boundary")
            .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
            .build()
    )
  }

  private fun sendJson(url: String, payload: JsonObject) {
    send(
        HttpRequest.newBuilder(URI.create(url))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
            .build()
    )
  }

  private fun send(request: HttpRequest) {
    val response = sendWithRetry(request)
    if (response.statusCode() !in 200..299) {
      throw IOException("Discord webhook returned ${response.statusCode()}: ${response.body()}")
    }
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
}
