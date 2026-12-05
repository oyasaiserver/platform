package icu.oyasai.games.pvp

import java.io.File
import java.math.BigDecimal
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.logging.Logger
import org.bukkit.configuration.file.YamlConfiguration

internal fun migrateEconomy(y: YamlConfiguration): List<String>? {
  val mods = y.getStringList("mods")
  fun retired(mod: String) = mod.equals("Vault", true) || mod.equals("Vaultre", true)
  if (mods.none(::retired) && !y.contains("modules.vault")) return null
  require(!y.contains("modules.economy") || !y.contains("modules.vault")) {
    "modules.vault と modules.economy が混在しています。経済設定を確認してください"
  }
  if (mods.any(::retired)) y.set("mods", mods.map { if (retired(it)) "Economy" else it }.distinct())
  val old = y.getConfigurationSection("modules.vault")
  require(!y.contains("modules.vault") || old != null) { "modules.vault はセクションで指定してください" }
  val dropped = mutableListOf<String>()
  if (old != null) {
    val aliases =
        mapOf(
            "entryfee" to "conditions.entryFee",
            "winreward" to "reward.win",
            "killreward" to "reward.kill",
            "minbet" to "bet.minAmount",
            "maxbet" to "bet.maxAmount",
            "bettime" to "bet.time",
            "betWinFactor" to "bet.winFactor",
            "vminplayers" to "conditions.minPlayers",
            "minplaytime" to "conditions.minPlayTime",
            "winFactor" to "reward.winFactor",
        )
    val amounts =
        listOf("conditions.entryFee", "bet.minAmount", "bet.maxAmount") +
            (old.getConfigurationSection("reward")?.getKeys(false) ?: emptySet())
                .filter {
                  it !in setOf("playerDeath", "playerKill", "playerScore", "trigger", "playerWin")
                }
                .map { "reward.$it" } +
            aliases
                .filterValues {
                  it.startsWith("reward.") ||
                      it in setOf("conditions.entryFee", "bet.minAmount", "bet.maxAmount")
                }
                .keys
    amounts.forEach { key ->
      val path = "modules.vault.$key"
      val value = y.get(path) ?: return@forEach
      val amount =
          try {
            require(value is Number)
            BigDecimal(value.toString()).longValueExact()
          } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("$path は整数の金額で指定してください: $value", e)
          } catch (e: ArithmeticException) {
            throw IllegalArgumentException("$path はLong範囲の整数の金額で指定してください: $value", e)
          }
      require(amount >= 0) { "$path は0以上で指定してください" }
      y.set(path, amount)
    }
    for (section in listOf("bet", "conditions", "reward")) {
      old.getConfigurationSection(section)?.getValues(true)?.forEach { (key, value) ->
        if (!old.isConfigurationSection("$section.$key"))
            y.set("modules.economy.$section.$key", value)
      }
    }
    aliases.forEach { (key, target) ->
      if (old.contains(key) && !old.contains(target)) y.set("modules.economy.$target", old.get(key))
    }
    dropped +=
        old.getKeys(false).filter { it !in aliases && it !in setOf("bet", "conditions", "reward") }
    // These old event multipliers have no equivalent in the current reward API.
    for (key in listOf("playerDeath", "playerKill", "playerScore", "trigger", "playerWin")) {
      if (old.contains("reward.$key")) {
        dropped += "reward.$key"
        y.set("modules.economy.reward.$key", null)
      }
    }
    y.set("modules.vault", null)
  }
  return dropped
}

internal fun saveEconomyMigration(
    file: File,
    y: YamlConfiguration,
    dropped: List<String>,
    logger: Logger,
) {
  val backup = File(file.parentFile, "${file.name}.bak-pre-economy")
  try {
    Files.copy(file.toPath(), backup.toPath())
  } catch (_: FileAlreadyExistsException) {
    require(backup.isFile) { "経済設定のバックアップがファイルではありません: ${backup.name}" }
  }
  val temporary = Files.createTempFile(file.absoluteFile.parentFile.toPath(), "economy-", ".tmp")
  try {
    y.save(temporary.toFile())
    Files.move(
        temporary,
        file.toPath(),
        StandardCopyOption.ATOMIC_MOVE,
        StandardCopyOption.REPLACE_EXISTING,
    )
  } finally {
    Files.deleteIfExists(temporary)
  }
  if (dropped.isNotEmpty())
      logger.warning("PvP ${file.name}: 経済設定の未対応項目を破棄: ${dropped.joinToString()}")
  logger.info("PvP ${file.name}: 経済設定を移行した (modules.vault → modules.economy)")
}
