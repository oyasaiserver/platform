package io.oyasai.oyasaiAdminTools.bulletin.survey

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import io.oyasai.oyasaiAdminTools.OyasaiAdminTools.Companion.plugin
import io.oyasai.oyasaiAdminTools.bulletin.survey.models.Survey
import io.oyasai.oyasaiAdminTools.bulletin.survey.models.SurveyResult
import io.oyasai.oyasaiAdminTools.utils.CSVUtils
import io.oyasai.oyasaiAdminTools.utils.DiscordWebhook
import io.oyasai.oyasaiAdminTools.utils.MMUtils.mm
import org.bukkit.Bukkit
import org.bukkit.entity.Player

object SurveyExporter {

  fun exportResultsToDiscord(player: Player, surveyId: String) {
    val survey =
        SurveyManager.surveys.find { it.id == surveyId }
            ?: run {
              player.sendMessage("<red>アンケートが見つかりません。</red>".mm())
              return
            }

    val webhookUrl = survey.discordWebhookUrl
    if (webhookUrl == null || webhookUrl.isBlank()) {
      player.sendMessage("<red>このアンケートにはDiscord Webhookが設定されていません。</red>".mm())
      return
    }

    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              try {
                val results: List<SurveyResult> = plugin.db.results(surveyId)
                if (results.isEmpty()) {
                  player.sendMessage("<red>収集されたデータが空です。</red>".mm())
                  return@Runnable
                }

                // Prepare data for CSV
                val headers = mutableListOf("Timestamp", "UUID", "Name")
                headers.addAll(survey.questions.mapIndexed { i, q -> "Q${i+1}: ${q.text}" })

                val rows = results.map { result ->
                  val row = mutableListOf(result.timestamp.toString(), result.uuid, result.name)
                  row.addAll(
                      survey.questions.indices.map { i -> result.answers.getOrNull(i) ?: "" }
                  )
                  row
                }

                // Generate CSV using utility
                val csvContent = CSVUtils.createCsv(headers, rows)

                DiscordWebhook.sendContent(
                    webhookUrl,
                    "📊 **アンケート結果エクスポート (CSV): ${survey.title}**",
                )
                DiscordWebhook.sendFile(
                    webhookUrl,
                    csvContent.toByteArray(),
                    "results_${surveyId}.csv",
                )
                player.sendMessage("<green>データをCSV形式でDiscordに送信しました。</green>".mm())
              } catch (e: Exception) {
                player.sendMessage("<red>Discordへの送信に失敗しました: ${e.message}</red>".mm())
                plugin.logger.warning(
                    "Failed to export results for survey ${surveyId}: ${e.message}"
                )
                e.printStackTrace()
              }
            },
        )
  }

  fun sendDiscordNotification(survey: Survey, player: Player, answers: List<String>) {
    val webhookUrl = survey.discordWebhookUrl ?: return
    if (webhookUrl.isBlank()) return

    Bukkit.getScheduler()
        .runTaskAsynchronously(
            plugin,
            Runnable {
              try {
                val fields = JsonArray()
                survey.questions.forEachIndexed { i, q ->
                  val answer = answers.getOrNull(i) ?: "未回答"
                  fields.add(DiscordWebhook.field(true, q.text, answer))
                }
                val embed =
                    JsonObject().apply {
                      addProperty("title", survey.title)
                      addProperty("description", "プレイヤー **${player.name}** がアンケートに回答しました。")
                      addProperty("color", 0x00FF00)
                      add("fields", fields)
                    }
                DiscordWebhook.sendEmbed(webhookUrl, embed)
              } catch (e: Exception) {
                plugin.logger.warning(
                    "Failed to send discord notification for survey ${survey.id}: ${e.message}"
                )
              }
            },
        )
  }
}
