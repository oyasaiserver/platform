package icu.oyasai.games.planetarium

import icu.oyasai.games.OyasaiGamesPlugin
import java.io.File
import org.bukkit.Material
import org.bukkit.scheduler.BukkitTask

/** 運営が決めた場所のドームに、実際の星・星座・天の川を映すプラネタリウム。 */
class PlanetariumModule(private val plugin: OyasaiGamesPlugin) {
  private val screenings = LinkedHashMap<String, Screening>()
  private val tasks = ArrayList<BukkitTask>()
  private var finish = {}

  fun enable() {
    val command = plugin.getCommand("planetarium") ?: error("planetarium command is missing")
    val folder = File(plugin.dataFolder, "planetarium").apply { mkdirs() }
    val store = TheaterStore(File(folder, "theaters.yml"), plugin.logger)
    store.load()
    val builder = DomeBuilder(plugin, File(folder, "originals"))
    val courses = File(folder, "courses").apply { mkdirs() }
    val scores = File(folder, "music").apply { mkdirs() }
    val library =
        CourseLibrary(courses, scores, plugin.logger) { Material.getMaterial(it)?.isItem == true }
    library.load()
    val music = MusicBridge(plugin.logger) { plugin.server.servicesManager }
    val visitors = Visitors(File(folder, "visitors.yml"), plugin.logger).also { it.load() }
    val drawings = Drawings(File(folder, "constellations.yml"), plugin.logger).also { it.load() }
    val community =
        Community(visitors, drawings) {
          plugin.server.onlinePlayers.filterNot(Community::isHidden)
        }
    // 星の置き場所を決める計算を、最初の上映の途中でまとめてさせない
    community.gather()
    val drafts = Drafts(plugin, community)
    fun screening(t: Theater) = Screening(plugin, builder, library, music, community, t)
    store.all.forEach { screenings[it.id] = screening(it) }

    val save = { t: Theater ->
      store.put(t)
      screenings.getOrPut(t.id) { screening(t) }.theater = t
    }
    val delete = { t: Theater ->
      screenings.remove(t.id)?.close()
      store.remove(t.id)
    }
    val panel = Panel(screenings, library, drafts, drawings)
    val reload = {
      library.load().also {
        panel.closeAll()
        screenings.values.forEach(Screening::reloaded)
      }
    }
    val controls = Controls(store, screenings, panel, drafts, save)
    plugin.server.pluginManager.registerEvents(panel, plugin)
    plugin.server.pluginManager.registerEvents(controls, plugin)
    plugin.server.pluginManager.registerEvents(drafts, plugin)
    command.setExecutor(
        PlanetariumCommand(
            store,
            screenings,
            builder,
            panel,
            controls,
            drawings,
            save,
            delete,
            reload,
        )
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
    tasks += scheduler.runTaskTimer(plugin, Runnable { drafts.tick() }, 5, Drafts.INTERVAL.toLong())
    tasks += scheduler.runTaskTimer(plugin, Runnable { visitors.save() }, 1200, 1200)
    finish = {
      drafts.close()
      visitors.save()
    }
  }

  fun disable() {
    tasks.forEach(BukkitTask::cancel)
    tasks.clear()
    finish()
    finish = {}
    screenings.values.forEach(Screening::close)
  }
}
