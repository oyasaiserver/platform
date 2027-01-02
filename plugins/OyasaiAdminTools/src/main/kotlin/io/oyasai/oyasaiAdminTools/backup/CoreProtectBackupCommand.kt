package io.oyasai.oyasaiAdminTools.backup

import java.sql.Connection
import java.util.UUID
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.ConsoleCommandSender
import org.bukkit.command.RemoteConsoleCommandSender
import org.bukkit.plugin.Plugin

internal class CoreProtectBackupCommand(private val plugin: Plugin) : CommandExecutor {
  // Commands are serialized on the server thread. Only the worker writes the terminal state.
  @Volatile private var status = "IDLE"

  override fun onCommand(
      sender: CommandSender,
      command: Command,
      label: String,
      args: Array<out String>,
  ): Boolean {
    if (sender !is ConsoleCommandSender && sender !is RemoteConsoleCommandSender) {
      sender.sendMessage("Console/RCON only")
      return true
    }
    val reply = runCatching { execute(args) }.getOrElse { "FAILED ${it.javaClass.simpleName}" }
    sender.sendMessage("CPBACKUP $reply")
    return true
  }

  private fun execute(args: Array<out String>): String {
    val current = status
    if (current.startsWith("RUNNING "))
        return if (args.singleOrNull() == "status") current else "BUSY"
    val core = plugin.server.pluginManager.getPlugin("CoreProtect") ?: return "UNSUPPORTED"
    if (!core.isEnabled) return "FAILED disabled"
    val base = core.dataFolder.toPath()
    if (args.size == 2 && args[0] == "release") {
      if (current != "READY ${args[1]}") return "FAILED job_mismatch"
      val id = UUID.fromString(args[1])
      return submit(id, "IDLE") { DuckDbSnapshot.release(base, id) }
    }
    val db = CoreProtectDatabase(core.javaClass.classLoader)
    if (!db.isDuckDb()) return "UNSUPPORTED"
    if (args.singleOrNull() == "status") return current
    if (args.singleOrNull() != "start") return "FAILED usage"
    if (db.busy()) return "FAILED maintenance"
    val id = UUID.randomUUID()
    val version = core.pluginMeta.version
    return submit(id, "READY $id") {
      check(db.isDuckDb() && !db.busy())
      db.open().use { DuckDbSnapshot.create(it, base, id, version) }
    }
  }

  private fun submit(id: UUID, success: String, action: () -> Unit): String {
    status = "RUNNING $id"
    try {
      plugin.server.scheduler.runTaskAsynchronously(
          plugin,
          Runnable {
            status =
                runCatching(action)
                    .fold(
                        { success },
                        { failure ->
                          val reason = (failure.cause ?: failure).javaClass.simpleName
                          plugin.logger.warning("cpbackup $id failed: $reason")
                          "FAILED $reason"
                        },
                    )
          },
      )
    } catch (e: RuntimeException) {
      status = "FAILED scheduling"
      throw e
    }
    return "ACCEPTED $id"
  }
}

// These internals are absent from the published API. Use the running plugin's driver and database.
private class CoreProtectDatabase(private val loader: ClassLoader) {
  private val config = loader.loadClass("net.coreprotect.config.ConfigHandler")

  fun isDuckDb() = (config.getField("databaseType").get(null) as Enum<*>).name == "DUCKDB"

  fun busy(): Boolean {
    val consumer = loader.loadClass("net.coreprotect.consumer.Consumer")
    val purge = loader.loadClass("net.coreprotect.command.PurgeCommand")
    return listOf("purgeRunning", "migrationRunning", "converterRunning").any {
      config.getField(it).getBoolean(null)
    } ||
        purge.getMethod("isPurgeWorkerRunning").invoke(null) == true ||
        listOf("isBackgroundPurgeRunning", "isDatabaseReloadRunning", "isDatabaseReloadBlocked")
            .any {
              consumer.getMethod(it).invoke(null) == true
            }
  }

  fun open(): Connection =
      loader
          .loadClass("net.coreprotect.database.Database")
          .getMethod("getConnection", Boolean::class.javaPrimitiveType)
          .invoke(null, false) as? Connection ?: error("CoreProtect connection unavailable")
}
