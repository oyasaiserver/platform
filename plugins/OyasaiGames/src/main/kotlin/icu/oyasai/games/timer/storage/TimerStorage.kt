package icu.oyasai.games.timer.storage

import icu.oyasai.games.timer.config.TimerConfig
import icu.oyasai.games.timer.group.TimerGroupManager
import icu.oyasai.games.timer.model.BarDirection
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.plugin.java.JavaPlugin

/**
 * おやさいタイマーのグループ情報（メンバー・表示設定）の永続化を担うクラス。サーバー再起動やリロードを行っても、グループのメンバーや GUI
 * で変更した設定が失われないようにします。（カウントダウン中の時間そのものは保存しません）
 *
 * - 書き込みは一時ファイルに書いてから置き換えるので、途中で止まっても保存ファイルが壊れません。
 * - 読み込めない保存ファイルは、別名で残してから無視します（次の保存で上書きして失わないため）。
 * - 自分1人で初期設定のままのグループは保存しません（ファイルが使った人の数だけ増えるのを防ぎます）。
 */
class TimerStorage(
    private val plugin: JavaPlugin,
    private val groupManager: TimerGroupManager,
    private val config: TimerConfig,
) {
  private val dataFile = File(plugin.dataFolder, DATA_FILE_NAME)

  /** timer-data.yml からグループを読み込んで復元する */
  fun load() {
    if (!dataFile.exists()) return

    val yaml = YamlConfiguration()
    try {
      yaml.load(dataFile)
    } catch (e: Exception) {
      quarantineBrokenFile(e)
      return
    }

    val groups = yaml.getConfigurationSection("groups") ?: return
    for (key in groups.getKeys(false)) {
      try {
        restoreGroup(key, groups.getConfigurationSection(key))
      } catch (e: Exception) {
        // 1つのグループが読めなくても、ほかのグループは復元する
        plugin.logger.warning("タイマーのグループ $key を復元できませんでした: ${e.message}")
      }
    }
  }

  /** 現在のグループ情報を timer-data.yml に保存する */
  fun save() {
    val yaml = YamlConfiguration()
    for (timer in groupManager.groups()) {
      if (
          !shouldPersist(
              memberCount = timer.members().size,
              barDirection = timer.barDirection,
              blinkEnabled = timer.blinkEnabled,
              defaultBarDirection = config.defaultBarDirection,
              defaultBlinkEnabled = config.defaultBlinkEnabled,
              hasName = timer.name != null,
          )
      ) {
        continue
      }
      val path = "groups.${timer.groupId}"
      yaml.set("$path.members", timer.members().map { it.toString() })
      yaml.set("$path.bar-direction", timer.barDirection.name)
      yaml.set("$path.blink-enabled", timer.blinkEnabled)
      timer.name?.let { yaml.set("$path.name", it) }
    }

    try {
      writeAtomically(yaml.saveToString())
    } catch (e: IOException) {
      plugin.logger.warning("$DATA_FILE_NAME の保存中にエラーが発生しました: ${e.message}")
    }
  }

  private fun restoreGroup(key: String, section: ConfigurationSection?) {
    val groupId = parseUuid(key) ?: return
    section ?: return

    // すでに別のグループに入っている人は重複させない（1人1グループ）
    val members =
        section
            .getStringList("members")
            .mapNotNull { parseUuid(it) }
            .filter { groupManager.findGroup(it) == null }
            .distinct()
    if (members.isEmpty()) return

    val timer = groupManager.createGroup(groupId, members)
    section
        .getString("bar-direction")
        ?.let { BarDirection.parse(it) }
        ?.let {
          timer.barDirection = it
        }
    if (section.contains("blink-enabled")) {
      timer.blinkEnabled = section.getBoolean("blink-enabled", true)
    }
    timer.restoreName(section.getString("name"))
  }

  /** 読めない保存ファイルを、日時付きの別名で残す。 */
  private fun quarantineBrokenFile(cause: Exception) {
    val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
    val backup = File(dataFile.parentFile, "$DATA_FILE_NAME.broken-$stamp")
    try {
      Files.move(dataFile.toPath(), backup.toPath())
      plugin.logger.warning("$DATA_FILE_NAME を読み込めなかったため、${backup.name} に退避しました: ${cause.message}")
    } catch (e: IOException) {
      plugin.logger.warning("$DATA_FILE_NAME を読み込めず、退避にも失敗しました: ${e.message}")
    }
  }

  /** 一時ファイルに書いてから置き換える。途中で止まっても、元のファイルは残る。 */
  private fun writeAtomically(text: String) {
    plugin.dataFolder.mkdirs()
    val temp = File(plugin.dataFolder, "$DATA_FILE_NAME.tmp").toPath()
    Files.writeString(temp, text, StandardCharsets.UTF_8)
    try {
      Files.move(
          temp,
          dataFile.toPath(),
          StandardCopyOption.REPLACE_EXISTING,
          StandardCopyOption.ATOMIC_MOVE,
      )
    } catch (_: AtomicMoveNotSupportedException) {
      Files.move(temp, dataFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
  }

  private fun parseUuid(text: String): UUID? =
      try {
        UUID.fromString(text)
      } catch (_: IllegalArgumentException) {
        null // 不正なUUID形式は無視
      }

  companion object {
    private const val DATA_FILE_NAME = "timer-data.yml"

    /** そのグループを保存する価値があるか。メンバーが2人以上いるか、設定が初期値から変わっているときだけ保存する。 （自分1人で初期設定のままなら、必要になったときに作り直せる） */
    fun shouldPersist(
        memberCount: Int,
        barDirection: BarDirection,
        blinkEnabled: Boolean,
        defaultBarDirection: BarDirection,
        defaultBlinkEnabled: Boolean,
        hasName: Boolean = false,
    ): Boolean =
        memberCount > 1 ||
            barDirection != defaultBarDirection ||
            blinkEnabled != defaultBlinkEnabled ||
            hasName
  }
}
