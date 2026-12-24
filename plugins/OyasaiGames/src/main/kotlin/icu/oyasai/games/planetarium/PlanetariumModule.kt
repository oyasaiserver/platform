package icu.oyasai.games.planetarium

import icu.oyasai.games.OyasaiGamesPlugin
import java.io.File
import org.bukkit.scheduler.BukkitTask

/** 運営が決めた場所のドームに、実際の星・星座・天の川を映すプラネタリウム。 */
class PlanetariumModule(private val plugin: OyasaiGamesPlugin) {
  private val screenings = LinkedHashMap<String, Screening>()
  private val tasks = ArrayList<BukkitTask>()

  fun enable() {
    val command = plugin.getCommand("planetarium") ?: error("planetarium command is missing")
    val folder = File(plugin.dataFolder, "planetarium").apply { mkdirs() }
    val store = TheaterStore(File(folder, "theaters.yml"), plugin.logger)
    store.load()
    val builder = DomeBuilder(plugin, File(folder, "originals"))
    store.all.forEach { screenings[it.id] = Screening(plugin, builder, it) }

    val save = { t: Theater ->
      store.put(t)
      screenings.getOrPut(t.id) { Screening(plugin, builder, t) }.theater = t
    }
    val delete = { t: Theater ->
      screenings.remove(t.id)?.close()
      store.remove(t.id)
    }
    val panel = Panel(screenings)
    val controls = Controls(store, screenings, panel, save)
    plugin.server.pluginManager.registerEvents(panel, plugin)
    plugin.server.pluginManager.registerEvents(controls, plugin)
    command.setExecutor(
        PlanetariumCommand(store, screenings, builder, panel, controls, save, delete)
    )

    val scheduler = plugin.server.scheduler
    tasks +=
        scheduler.runTaskTimer(
            plugin,
            Runnable { screenings.values.forEach(Screening::tick) },
            1,
            1,
        )
    tasks += scheduler.runTaskTimer(plugin, Runnable { panel.refresh() }, 20, 20)
  }

  fun disable() {
    tasks.forEach(BukkitTask::cancel)
    tasks.clear()
    screenings.values.forEach(Screening::close)
  }
}
