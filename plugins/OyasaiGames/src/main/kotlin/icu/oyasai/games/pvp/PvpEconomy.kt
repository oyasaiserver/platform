package icu.oyasai.games.pvp

import icu.oyasai.games.wholeMoney
import io.oyasai.economy.api.EconomyResult
import io.oyasai.economy.api.OyasaiEconomyApi
import java.io.File
import java.util.UUID
import java.util.concurrent.Executor
import java.util.logging.Level
import java.util.logging.Logger
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin

private const val RETRYABLE = "retryable"
private const val UNCERTAIN = "uncertain"
private const val PAID = "paid"

internal class PvpEconomy(
    private val folder: File,
    private val provider: OyasaiEconomyApi,
    private val mainThread: Executor,
) {
  constructor(
      folder: File,
      provider: OyasaiEconomyApi,
      plugin: Plugin,
  ) : this(folder, provider, Executor { task -> plugin.server.scheduler.runTask(plugin, task) })

  private val file = File(folder, "payments.yml")
  private val logger = Logger.getLogger("OyasaiGames")
  private var busy = false

  private inline fun <T> serialized(action: () -> T): T {
    check(!busy) { "OyasaiEconomyApi transaction is already in progress" }
    busy = true
    try {
      return action()
    } finally {
      busy = false
    }
  }

  private fun ledger() = YamlConfiguration().also { if (file.exists()) it.load(file) }

  fun requireProvider() = Unit

  fun charge(player: Player, amount: Long, key: String = UUID.randomUUID().toString()): String? {
    return serialized {
      require(amount >= 0)
      if (amount == 0L) return null
      val economy = provider
      val y = ledger()
      check(!y.contains("debits.$key") && !y.contains("credits.$key")) {
        "Payment key already exists"
      }
      y.set("debits.$key.player", player.uniqueId.toString())
      y.set("debits.$key.amount", amount)
      y.set("debits.$key.state", UNCERTAIN)
      saveYaml(file, y)
      val response = economy.withdraw("yen", player.uniqueId, amount)
      if (!response.accepted) {
        y.set("debits.$key", null)
        saveYaml(file, y)
        error("OyasaiEconomyApi withdrawal failed")
      }
      val debitResult =
          runCatching { response.completion.get(5, java.util.concurrent.TimeUnit.SECONDS) }
              .getOrNull()
      check(debitResult is EconomyResult.Success) { "引き落としを保存できません" }
      y.set("debits.$key.state", "charged")
      saveYaml(file, y)
      return key
    }
  }

  fun debitState(key: String): String? = ledger().getString("debits.$key.state")

  fun hasUncertain(id: UUID): Boolean {
    val y = ledger()
    return listOf("debits", "credits").any { section ->
      y.getConfigurationSection(section)?.getKeys(false)?.any {
        y.getString("$section.$it.player") == id.toString() &&
            (y.getString("$section.$it.state") == UNCERTAIN ||
                (section == "credits" && y.getString("$section.$it.state") == "pending"))
      } == true
    }
  }

  fun consume(key: String?) {
    return serialized {
      if (key == null) return
      val y = ledger()
      y.set("debits.$key.state", "consumed")
      saveYaml(file, y)
    }
  }

  fun settle(key: String?, amount: Long) {
    return serialized {
      if (key == null) return
      val y = ledger()
      if (y.getString("debits.$key.state") != "charged") return
      recordSettlement(y, key, amount)
      deliver(y, key)
    }
  }

  private fun recordSettlement(y: YamlConfiguration, key: String, amount: Long) {
    check(!y.contains("credits.$key")) { "Settlement credit already exists" }
    y.set("debits.$key.state", "settled")
    y.set("credits.$key.player", y.getString("debits.$key.player"))
    y.set("credits.$key.amount", amount)
    y.set("credits.$key.state", RETRYABLE)
    // Publish the end of the debit and the outstanding credit in one replacement.
    saveYaml(file, y)
  }

  fun refund(key: String?) {
    if (key == null) return
    settle(key, ledger().wholeMoney("debits.$key.amount"))
  }

  fun pay(id: UUID, amount: Long, key: String = UUID.randomUUID().toString()) {
    return serialized {
      require(amount >= 0)
      if (amount == 0L) return
      val y = ledger()
      if (y.contains("credits.$key")) return
      y.set("credits.$key.player", id.toString())
      y.set("credits.$key.amount", amount)
      y.set("credits.$key.state", RETRYABLE)
      saveYaml(file, y)
      deliver(y, key)
    }
  }

  // A durable event key also prevents a caller retry from creating another credit.
  // Uncertain 経済API responses deliberately remain blocked for reconciliation.
  fun payOnce(event: String, id: UUID, amount: Long) {
    serialized {
      require(event.isNotBlank() && amount >= 0)
      if (amount == 0L) return
      val key =
          "event-" +
              java.security.MessageDigest.getInstance("SHA-256")
                  .digest(event.toByteArray(Charsets.UTF_8))
                  .joinToString("") { "%02x".format(it) }
      val y = ledger()
      val path = "credits.$key"
      if (y.contains(path)) {
        check(
            y.getString("$path.player") == id.toString() && y.wholeMoney("$path.amount") == amount
        ) {
          "Payment event does not match the existing ledger"
        }
      } else {
        y.set("$path.player", id.toString())
        y.set("$path.amount", amount)
        y.set("$path.state", RETRYABLE)
        saveYaml(file, y)
      }
      deliver(y, key)
    }
  }

  private fun deliver(y: YamlConfiguration, key: String) {
    val path = "credits.$key"
    if (y.getString("$path.state") != RETRYABLE) return
    val amount = y.wholeMoney("$path.amount")
    if (amount == 0L) {
      y.set("$path.state", PAID)
      saveYaml(file, y)
      return
    }
    val player = UUID.fromString(y.getString("$path.player")!!)
    val attempt = UUID.randomUUID().toString()
    // The API has no idempotency key. A crash from here on requires reconciliation.
    y.set("$path.state", UNCERTAIN)
    y.set("$path.attempt", attempt)
    saveYaml(file, y)
    val response = provider.deposit("yen", player, amount)
    if (!response.accepted) {
      finish(y, path, RETRYABLE)
      return
    }
    val completion = response.completion
    if (completion.isDone) {
      val result = if (completion.isCompletedExceptionally) null else completion.getNow(null)
      finish(y, path, outcome(result, amount))
    } else {
      // Do not block the game or write Bukkit YAML on the economy worker.
      completion.whenComplete { result, failure ->
        val state = outcome(if (failure == null) result else null, amount)
        try {
          mainThread.execute { finishLater(path, attempt, state) }
        } catch (e: Exception) {
          logger.log(Level.WARNING, "${folder.name}/payments.yml $path remains uncertain", e)
        }
      }
    }
  }

  // After acceptance even Failed can mean that the worker lost the result of a commit.
  private fun outcome(result: EconomyResult?, amount: Long) =
      if (result is EconomyResult.Success && result.delta == amount) PAID else UNCERTAIN

  private fun finishLater(path: String, attempt: String, state: String) {
    try {
      serialized {
        // Other credits, a reload or manual reconciliation may have intervened.
        val current = ledger()
        if (
            current.getString("$path.state") == UNCERTAIN &&
                current.getString("$path.attempt") == attempt
        ) {
          finish(current, path, state)
        }
      }
    } catch (e: Exception) {
      logger.log(Level.WARNING, "Check ${folder.name}/payments.yml $path before retrying", e)
    }
  }

  private fun finish(y: YamlConfiguration, path: String, state: String) {
    if (state == UNCERTAIN) {
      logger.warning("${folder.name}/payments.yml $path requires reconciliation")
      return
    }
    y.set("$path.state", state)
    y.set("$path.attempt", null)
    saveYaml(file, y)
  }

  fun retry() {
    return serialized {
      val y = ledger()
      // Old pending rows include both unpaid credits and timed-out deposits that succeeded.
      val legacy =
          y.getConfigurationSection("credits")?.getKeys(false).orEmpty().filter {
            y.getString("credits.$it.state") == "pending"
          }
      if (legacy.isNotEmpty()) {
        legacy.forEach { y.set("credits.$it.state", UNCERTAIN) }
        saveYaml(file, y)
      }
      y.getConfigurationSection("debits")?.getKeys(false)?.toList()?.forEach { key ->
        if (y.getString("debits.$key.state") == "charged") {
          recordSettlement(y, key, y.wholeMoney("debits.$key.amount"))
        }
      }
      if (
          listOf("debits", "credits").any { section ->
            y.getConfigurationSection(section)?.getKeys(false)?.any {
              y.getString("$section.$it.state") == UNCERTAIN
            } == true
          }
      ) {
        logger.warning(
            "${folder.name}/payments.yml has uncertain transactions requiring reconciliation"
        )
      }
      y.getConfigurationSection("credits")?.getKeys(false)?.toList()?.forEach { deliver(y, it) }
    }
  }
}
