package icu.oyasai.games.timer.storage

import icu.oyasai.games.timer.group.TimerGroupManager
import icu.oyasai.games.timer.model.BarDirection
import java.io.File
import java.io.IOException
import java.util.UUID
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.plugin.java.JavaPlugin

/**
 * おやさいタイマーのグループ情報（メンバー・表示設定）の永続化を担うクラス。 サーバー再起動やリロードを行っても、グループのメンバーや GUI で変更した設定が失われないようにします。
 * （カウントダウン中の時間そのものは保存しません）
 */
class TimerStorage(
    private val plugin: JavaPlugin,
    private val groupManager: TimerGroupManager,
) {
  private val dataFile = File(plugin.dataFolder, "timer-data.yml")

  /** timer-data.yml からグループを読み込んで復元する */
  fun load() {
    if (!dataFile.exists()) return

    try {
      val yaml = YamlConfiguration.loadConfiguration(dataFile)
      val groupsSection = yaml.getConfigurationSection("groups") ?: return

      for (key in groupsSection.getKeys(false)) {
        val groupId = parseUuid(key) ?: continue
        val section = groupsSection.getConfigurationSection(key) ?: continue

        // すでに別のグループに入っている人は重複させない（1人1グループ）
        val members =
            section
                .getStringList("members")
                .mapNotNull { parseUuid(it) }
                .filter { groupManager.findGroup(it) == null }
                .distinct()
        if (members.isEmpty()) continue

        val timer = groupManager.createGroup(groupId, members)
        section
            .getString("bar-direction")
            ?.let { BarDirection.parse(it) }
            ?.let { timer.barDirection = it }
        if (section.contains("blink-enabled")) {
          timer.blinkEnabled = section.getBoolean("blink-enabled", true)
        }
      }
    } catch (e: Exception) {
      plugin.logger.warning("timer-data.yml の読み込み中にエラーが発生しました: ${e.message}")
    }
  }

  /** 現在のグループ情報を timer-data.yml に保存する */
  fun save() {
    try {
      if (!plugin.dataFolder.exists()) {
        plugin.dataFolder.mkdirs()
      }

      val yaml = YamlConfiguration()
      for (timer in groupManager.groups()) {
        val path = "groups.${timer.groupId}"
        yaml.set("$path.members", timer.members().map { it.toString() })
        yaml.set("$path.bar-direction", timer.barDirection.name)
        yaml.set("$path.blink-enabled", timer.blinkEnabled)
      }

      yaml.save(dataFile)
    } catch (e: IOException) {
      plugin.logger.warning("timer-data.yml の保存中にエラーが発生しました: ${e.message}")
    }
  }

  private fun parseUuid(text: String): UUID? =
      try {
        UUID.fromString(text)
      } catch (_: IllegalArgumentException) {
        null // 不正なUUID形式は無視
      }
}
