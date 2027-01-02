package io.oyasai.anybuilder.carbuilder2.pack

import com.sun.net.httpserver.HttpServer
import io.oyasai.anybuilder.aircraftbuilder.model.AircraftBuilderEntityList
import io.oyasai.anybuilder.carbuilder2.CarDisplayPreferences
import io.oyasai.anybuilder.carbuilder2.CarDisplaySetting
import io.oyasai.anybuilder.carbuilder2.model.CarBuilder2EntityList
import io.oyasai.toolbox.CustomYaml
import java.io.File
import java.net.InetSocketAddress
import java.net.URI
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import net.kyori.adventure.resource.ResourcePackCallback
import net.kyori.adventure.resource.ResourcePackInfo
import net.kyori.adventure.resource.ResourcePackRequest
import net.kyori.adventure.resource.ResourcePackStatus
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.configuration.file.FileConfiguration
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.Plugin

data class CarPackConfig(
    val enabled: Boolean = false,
    val url: String = "",
    val prompt: String = "車両表示を軽量化するリソースパックを適用しますか？",
    val autoSendOnJoin: Boolean = true,
    val autoPushOnRebuild: Boolean = false,
    val bedrockPrefix: String = ".",
    val includeCars: Set<String> = emptySet(),
    val httpEnabled: Boolean = false,
    val httpBind: String = "0.0.0.0",
    val httpPort: Int = 25580,
    val httpPublicUrl: String = "",
)

/**
 * Manages the CarBuilder2 ItemDisplay resource pack:
 * - Asynchronous incremental baking & ZIP assembly off the server main thread
 * - Optional built-in HTTP server (or external URL hosting)
 * - Adventure non-required resource pack delivery with Bedrock exclusion
 * - Per-player `(carName -> modelHash)` tracking so pack-less players, Bedrock players, and newly
 *   edited cars seamlessly fall back to BlockDisplay rendering
 */
object CarResourcePackManager : Listener {
  private const val PACK_ZIP_FILENAME = "carbuilder-pack.zip"
  private const val PACK_CACHE_DIRNAME = "pack-cache"

  @Volatile private var plugin: Plugin? = null
  @Volatile private var config: CarPackConfig = CarPackConfig()
  @Volatile private var runtimeEnabledOverride: Boolean? = null

  private val snapshotRef = AtomicReference<CarPackSnapshot?>(null)
  private val rebuilding = AtomicBoolean(false)
  private val rebuildQueued = AtomicBoolean(false)
  private val requestSeq = AtomicInteger(0)

  /**
   * Online players who successfully loaded a pack -> map of `carName -> modelHash` in that pack.
   */
  private val loadedCarHashes = ConcurrentHashMap<UUID, Map<String, String>>()
  private val loadedAircraftHashes = ConcurrentHashMap<UUID, Map<String, String>>()
  private val loadedPackSha1 = ConcurrentHashMap<UUID, String>()
  private val pendingSha = mutableMapOf<UUID, String>()
  private val latestRequestToken = ConcurrentHashMap<UUID, Int>()

  private var executor: ExecutorService? = null
  private var httpServer: HttpServer? = null
  private var httpBindKey: String? = null

  val isEnabled: Boolean
    get() = runtimeEnabledOverride ?: config.enabled

  val currentSnapshot: CarPackSnapshot?
    get() = snapshotRef.get()

  private lateinit var writer: PreferenceWriter
  private lateinit var preferences: CarDisplayPreferences

  fun setting(player: Player) = preferences[player.uniqueId]

  fun available(player: Player) =
      isEnabled &&
          !isBedrockPlayer(player) &&
          currentSnapshot?.let { resolveDownloadUrl(it) } != null

  private fun eligible(player: Player) = setting(player).maySend(isEnabled, isBedrockPlayer(player))

  fun select(player: Player, next: CarDisplaySetting) {
    preferences[player.uniqueId] = next
    writer.save(preferences.snapshot())
    if (next == CarDisplaySetting.PACK) sendPackToPlayer(player)
    else {
      pendingSha.remove(player.uniqueId)
      latestRequestToken.remove(player.uniqueId)
    }
    CarBuilder2EntityList.syncViewerPresentation(player)
    AircraftBuilderEntityList.syncViewerPresentation(player)
  }

  fun enable(plugin: Plugin) {
    val name = "CarDisplaySetting.yml"
    preferences = CarDisplayPreferences(CustomYaml(name))
    writer = PreferenceWriter(plugin.dataFolder.toPath().resolve(name), plugin.logger)
    this.plugin = plugin
    this.runtimeEnabledOverride = null
    this.executor = Executors.newSingleThreadExecutor { r ->
      Thread(r, "OyasaiVehicles-CarPackBuilder").apply { isDaemon = true }
    }
    plugin.server.pluginManager.registerEvents(this, plugin)
    reloadFromConfig(plugin.config, triggerRebuild = true)
  }

  fun disable() {
    if (::writer.isInitialized) writer.close()
    stopHttpServer()
    executor?.shutdownNow()
    executor = null
    loadedCarHashes.clear()
    loadedAircraftHashes.clear()
    loadedPackSha1.clear()
    pendingSha.clear()
    latestRequestToken.clear()
    snapshotRef.set(null)
    runtimeEnabledOverride = null
    plugin = null
  }

  internal fun shouldRebuildAfterConfigReload(
      wasEnabled: Boolean,
      nowEnabled: Boolean,
      hasSnapshot: Boolean,
      includeCarsChanged: Boolean,
      forceTrigger: Boolean,
  ): Boolean {
    if (!nowEnabled) return false
    return forceTrigger || !wasEnabled || !hasSnapshot || includeCarsChanged
  }

  fun reloadFromConfig(fileConfig: FileConfiguration, triggerRebuild: Boolean = false) {
    val prev = config
    val wasEnabled = isEnabled
    runtimeEnabledOverride = null
    val section = fileConfig.getConfigurationSection("carResourcePack")
    val next =
        if (section == null) {
          CarPackConfig()
        } else {
          CarPackConfig(
              enabled = section.getBoolean("enabled", false),
              url = section.getString("url", "")?.trim() ?: "",
              prompt =
                  section.getString("prompt", "車両表示を軽量化するリソースパックを適用しますか？")
                      ?: "車両表示を軽量化するリソースパックを適用しますか？",
              autoSendOnJoin = section.getBoolean("autoSendOnJoin", true),
              autoPushOnRebuild = section.getBoolean("autoPushOnRebuild", false),
              bedrockPrefix = section.getString("bedrockPrefix", ".") ?: ".",
              includeCars =
                  section
                      .getStringList("includeCars")
                      .map { it.trim() }
                      .filter { it.isNotEmpty() }
                      .toSet(),
              httpEnabled = section.getBoolean("http.enabled", false),
              httpBind = section.getString("http.bind", "0.0.0.0")?.trim() ?: "0.0.0.0",
              httpPort = section.getInt("http.port", 25580),
              httpPublicUrl = section.getString("http.publicUrl", "")?.trim()?.trimEnd('/') ?: "",
          )
        }
    config = next
    syncHttpServer()
    val shouldBuild =
        shouldRebuildAfterConfigReload(
            wasEnabled = wasEnabled,
            nowEnabled = isEnabled,
            hasSnapshot = snapshotRef.get() != null,
            includeCarsChanged = prev.includeCars != next.includeCars,
            forceTrigger = triggerRebuild,
        )
    if (shouldBuild) {
      scheduleRebuild("config-reload")
    } else if (wasEnabled != isEnabled) {
      syncAllActiveVehicles()
    }
  }

  fun setEnabled(enabled: Boolean): String {
    runtimeEnabledOverride = enabled
    syncHttpServer()
    if (enabled && snapshotRef.get() == null) {
      scheduleRebuild("admin-enable")
    }
    syncAllActiveVehicles()
    return "[CarBuilder2 Pack] リソースパック表示を${if (enabled) "有効" else "無効"}にしました"
  }

  fun isBedrockPlayer(player: Player): Boolean {
    val prefix = config.bedrockPrefix
    return prefix.isNotEmpty() && player.name.startsWith(prefix)
  }

  /**
   * Returns the baked pack spec for [carName] when the pack system is enabled and ready; otherwise
   * `null` (which keeps pure Stage 1+2 BlockDisplay spawning).
   */
  fun getCarSpec(carName: String): BakedCarSpec? {
    if (!isEnabled) return null
    return snapshotRef.get()?.carSpecs?.get(carName)
  }

  fun getAircraftSpec(aircraftName: String): BakedAircraftSpec? {
    if (!isEnabled) return null
    return snapshotRef.get()?.aircraftSpecs?.get(aircraftName)
  }

  /**
   * Returns true ONLY when [player] is a non-Bedrock Java player who has successfully loaded a pack
   * containing [carName] at the exact [modelHash].
   */
  fun canPlayerSeePackCar(player: Player, carName: String, modelHash: String): Boolean {
    if (!eligible(player)) return false
    return loadedCarHashes[player.uniqueId]?.get(carName) == modelHash
  }

  fun canPlayerSeePackAircraft(player: Player, aircraftName: String, modelHash: String): Boolean {
    if (!eligible(player)) return false
    return loadedAircraftHashes[player.uniqueId]?.get(aircraftName) == modelHash
  }

  fun resolveDownloadUrl(snapshot: CarPackSnapshot): String? {
    val cfg = config
    if (cfg.url.isNotEmpty()) {
      return cfg.url.replace("{sha1}", snapshot.sha1Hex)
    }
    if (cfg.httpEnabled && cfg.httpPublicUrl.isNotEmpty()) {
      return "${cfg.httpPublicUrl}/carbuilder-pack-${snapshot.sha1Hex}.zip"
    }
    return null
  }

  fun scheduleRebuild(reason: String, notifySender: CommandSender? = null) {
    val pl = plugin ?: return
    val exec = executor ?: return
    if (!rebuilding.compareAndSet(false, true)) {
      rebuildQueued.set(true)
      notifySender?.sendMessage("[CarBuilder2 Pack] ビルド実行中のため再ビルドを予約しました")
      return
    }
    exec.execute {
      try {
        doBuild(pl, reason, notifySender)
      } finally {
        rebuilding.set(false)
        if (rebuildQueued.compareAndSet(true, false)) {
          scheduleRebuild("queued-after-$reason")
        }
      }
    }
  }

  /** Called after a player saves or edits a CarBuilder2 schematic so new cars enter the pack. */
  fun onCarDataChanged(carName: String) {
    if (!isEnabled) return
    scheduleRebuild("car-saved:$carName")
  }

  /** Called after a player saves or edits an AircraftBuilder schematic. */
  fun onAircraftDataChanged(aircraftName: String) {
    if (!isEnabled) return
    scheduleRebuild("aircraft-saved:$aircraftName")
  }

  private fun doBuild(pl: Plugin, reason: String, notifySender: CommandSender?) {
    val carRoot = File(pl.dataFolder, "CarBuilder2")
    val aircraftRoot = File(pl.dataFolder, "AircraftBuilder")
    val cacheDir = File(pl.dataFolder, PACK_CACHE_DIRNAME)
    val cfg = config

    val snapshot =
        try {
          CarResourcePackBuilder.buildPack(
              carBuilderRoot = carRoot,
              cacheDir = cacheDir,
              includeCars = cfg.includeCars,
              aircraftBuilderRoot = aircraftRoot,
          )
        } catch (e: Exception) {
          pl.logger.warning("[CarBuilder2 Pack] ビルド失敗 ($reason): ${e.message}")
          notifySender?.let { sender ->
            Bukkit.getScheduler()
                .runTask(
                    pl,
                    Runnable {
                      sender.sendMessage("[CarBuilder2 Pack] ビルド失敗: ${e.message}")
                    },
                )
          }
          return
        }

    // Write ZIP atomically to plugin dataFolder so external HTTP/CDN servers can serve it too.
    val zipOut = File(pl.dataFolder, PACK_ZIP_FILENAME)
    val tmpOut = File(pl.dataFolder, "$PACK_ZIP_FILENAME.tmp")
    try {
      tmpOut.writeBytes(snapshot.zipBytes)
      if (!tmpOut.renameTo(zipOut)) {
        tmpOut.copyTo(zipOut, overwrite = true)
        tmpOut.delete()
      }
    } catch (e: Exception) {
      tmpOut.delete()
      pl.logger.warning("[CarBuilder2 Pack] ZIP書き出し失敗: ${e.message}")
    }

    val prevSha1 = snapshotRef.getAndSet(snapshot)?.sha1Hex
    val kb = snapshot.zipBytes.size / 1024.0
    val msg =
        "[CarBuilder2 Pack] ビルド完了 ($reason): 車${snapshot.carSpecs.size}種" +
            "(新規${snapshot.bakedCarCount}/キャッシュ${snapshot.cachedCarCount})・" +
            "航空機${snapshot.aircraftSpecs.size}種" +
            "(新規${snapshot.bakedAircraftCount}/キャッシュ${snapshot.cachedAircraftCount}), " +
            String.format("%.1f KB", kb) +
            ", ${snapshot.buildTimeMs}ms, sha1=${snapshot.sha1Hex.take(10)}"
    pl.logger.info(msg)

    Bukkit.getScheduler()
        .runTask(
            pl,
            Runnable {
              notifySender?.sendMessage(msg)
              syncAllActiveVehicles()
              if (
                  (cfg.autoPushOnRebuild || (prevSha1 == null && cfg.autoSendOnJoin)) &&
                      prevSha1 != snapshot.sha1Hex
              ) {
                sendPackToAllEligible()
              }
            },
        )
  }

  fun sendPackToAllEligible(): Int {
    val snap = snapshotRef.get() ?: return 0
    if (resolveDownloadUrl(snap) == null) return 0
    var sent = 0
    for (player in Bukkit.getOnlinePlayers()) {
      if (sendPackToPlayer(player)) sent++
    }
    return sent
  }

  fun sendPackToPlayer(player: Player): Boolean {
    val pl = plugin ?: return false
    if (!eligible(player)) return false
    val snap = snapshotRef.get() ?: return false
    val urlStr = resolveDownloadUrl(snap) ?: return false
    if (loadedPackSha1[player.uniqueId] == snap.sha1Hex) return false
    if (pendingSha[player.uniqueId] == snap.sha1Hex) return false

    val uri =
        try {
          URI.create(urlStr)
        } catch (e: Exception) {
          pl.logger.warning("[CarBuilder2 Pack] 不正なURL: $urlStr (${e.message})")
          return false
        }

    val token = requestSeq.incrementAndGet()
    val uuid = player.uniqueId
    pendingSha[uuid] = snap.sha1Hex
    latestRequestToken[uuid] = token

    val info =
        ResourcePackInfo.resourcePackInfo().id(snap.packUuid).uri(uri).hash(snap.sha1Hex).build()

    val request =
        ResourcePackRequest.resourcePackRequest()
            .packs(info)
            .required(false)
            .replace(false)
            .prompt(Component.text(config.prompt))
            .callback(
                ResourcePackCallback { packId, status, _ ->
                  if (
                      packId != snap.packUuid ||
                          latestRequestToken[uuid] != token ||
                          status.intermediate()
                  ) {
                    return@ResourcePackCallback
                  }
                  val ok = status == ResourcePackStatus.SUCCESSFULLY_LOADED
                  Bukkit.getScheduler()
                      .runTask(
                          pl,
                          Runnable {
                            if (latestRequestToken[uuid] != token || !player.isOnline)
                                return@Runnable
                            pendingSha.remove(uuid)
                            if (ok) {
                              loadedCarHashes[uuid] = snap.carModelHashes
                              loadedAircraftHashes[uuid] = snap.aircraftModelHashes
                              loadedPackSha1[uuid] = snap.sha1Hex
                            } else {
                              loadedCarHashes.remove(uuid)
                              loadedAircraftHashes.remove(uuid)
                              loadedPackSha1.remove(uuid)
                            }
                            Bukkit.getPlayer(uuid)?.let { online ->
                              CarBuilder2EntityList.syncViewerPresentation(online)
                              AircraftBuilderEntityList.syncViewerPresentation(online)
                            }
                          },
                      )
                }
            )
            .build()

    player.sendResourcePacks(request)
    return true
  }

  fun statusReport(): String {
    val snap = snapshotRef.get()
    val url = snap?.let { resolveDownloadUrl(it) } ?: "(未設定)"
    val loadedPlayers = loadedCarHashes.size
    val totalOnline = Bukkit.getOnlinePlayers().size
    return if (snap == null) {
      "[CarBuilder2 Pack] enabled=$isEnabled, snapshot=未生成, http=${httpServer != null}, loaded=$loadedPlayers/$totalOnline"
    } else {
      val kb = String.format("%.1f KB", snap.zipBytes.size / 1024.0)
      "[CarBuilder2 Pack] enabled=$isEnabled, cars=${snap.carSpecs.size}, aircraft=${snap.aircraftSpecs.size}, size=$kb, " +
          "build=${snap.buildTimeMs}ms, sha1=${snap.sha1Hex.take(10)}, " +
          "loaded=$loadedPlayers/$totalOnline, url=$url"
    }
  }

  @EventHandler
  fun onPlayerJoin(event: PlayerJoinEvent) {
    val player = event.player
    loadedCarHashes.remove(player.uniqueId)
    loadedAircraftHashes.remove(player.uniqueId)
    loadedPackSha1.remove(player.uniqueId)
    if (!config.autoSendOnJoin || !eligible(player)) return
    val pl = plugin ?: return
    // Delay 1s after join so initial chunk/world load settles before prompting.
    Bukkit.getScheduler()
        .runTaskLater(
            pl,
            Runnable {
              if (player.isOnline && player.uniqueId !in latestRequestToken.keys)
                  sendPackToPlayer(player)
            },
            20L,
        )
  }

  @EventHandler
  fun onPlayerQuit(event: PlayerQuitEvent) {
    val uuid = event.player.uniqueId
    loadedCarHashes.remove(uuid)
    loadedAircraftHashes.remove(uuid)
    loadedPackSha1.remove(uuid)
    pendingSha.remove(uuid)
    latestRequestToken.remove(uuid)
  }

  private fun syncAllActiveVehicles() {
    for (player in Bukkit.getOnlinePlayers()) {
      CarBuilder2EntityList.syncViewerPresentation(player)
      AircraftBuilderEntityList.syncViewerPresentation(player)
    }
  }

  private fun syncHttpServer() {
    val cfg = config
    if (!isEnabled || !cfg.httpEnabled) {
      stopHttpServer()
      return
    }
    val key = "${cfg.httpBind}:${cfg.httpPort}"
    if (httpServer != null && httpBindKey == key) return
    stopHttpServer()
    val pl = plugin ?: return
    try {
      val server = HttpServer.create(InetSocketAddress(cfg.httpBind, cfg.httpPort), 0)
      server.createContext("/") { exchange ->
        val snap = snapshotRef.get()
        val path = exchange.requestURI.path ?: "/"
        val matchesPack =
            snap != null &&
                (path == "/carbuilder-pack.zip" || path == "/carbuilder-pack-${snap.sha1Hex}.zip")
        if (!matchesPack) {
          exchange.sendResponseHeaders(404, -1)
          exchange.close()
          return@createContext
        }
        val bytes = snap.zipBytes
        exchange.responseHeaders.set("Content-Type", "application/zip")
        exchange.responseHeaders.set("ETag", "\"${snap.sha1Hex}\"")
        exchange.responseHeaders.set("Cache-Control", "public, max-age=31536000, immutable")
        if (exchange.requestMethod.equals("HEAD", ignoreCase = true)) {
          exchange.sendResponseHeaders(200, -1)
        } else {
          exchange.sendResponseHeaders(200, bytes.size.toLong())
          exchange.responseBody.use { it.write(bytes) }
        }
        exchange.close()
      }
      server.executor = Executors.newCachedThreadPool { r ->
        Thread(r, "OyasaiVehicles-PackHttp").apply { isDaemon = true }
      }
      server.start()
      httpServer = server
      httpBindKey = key
      pl.logger.info("[CarBuilder2 Pack] 内蔵HTTPサーバーを開始しました ($key)")
    } catch (e: Exception) {
      pl.logger.warning("[CarBuilder2 Pack] 内蔵HTTPサーバー起動失敗 ($key): ${e.message}")
    }
  }

  private fun stopHttpServer() {
    httpServer?.stop(0)
    httpServer = null
    httpBindKey = null
  }
}
