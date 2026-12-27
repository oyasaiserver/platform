package com.github.sahyuya.oyasaiMusic

import com.github.sahyuya.oyasaiMusic.api.OyasaiMusicApi
import com.github.sahyuya.oyasaiMusic.audio.AmbientPlaybackRegistry
import com.github.sahyuya.oyasaiMusic.audio.EngineGroupPlaybackBackend
import com.github.sahyuya.oyasaiMusic.audio.GroupPlaybackService
import com.github.sahyuya.oyasaiMusic.audio.NotePlayListener
import com.github.sahyuya.oyasaiMusic.audio.PlaybackEngine
import com.github.sahyuya.oyasaiMusic.audio.PlaybackMode
import com.github.sahyuya.oyasaiMusic.audio.PlaybackModeService
import com.github.sahyuya.oyasaiMusic.audio.PlaybackParticleService
import com.github.sahyuya.oyasaiMusic.audio.RecordingSessionManager
import com.github.sahyuya.oyasaiMusic.audio.SoundEffectService
import com.github.sahyuya.oyasaiMusic.audio.VanillaSoundCatalog
import com.github.sahyuya.oyasaiMusic.command.DemoSoundCommand
import com.github.sahyuya.oyasaiMusic.command.GetMusicPlayerCommand
import com.github.sahyuya.oyasaiMusic.command.MusicMenuCommand
import com.github.sahyuya.oyasaiMusic.command.OyasaiMusicCommand
import com.github.sahyuya.oyasaiMusic.command.RecordCommand
import com.github.sahyuya.oyasaiMusic.db.DatabaseManager
import com.github.sahyuya.oyasaiMusic.db.LikeService
import com.github.sahyuya.oyasaiMusic.db.PlaybackPreferenceRepository
import com.github.sahyuya.oyasaiMusic.db.PlaylistRepository
import com.github.sahyuya.oyasaiMusic.db.RankingCacheService
import com.github.sahyuya.oyasaiMusic.db.RankingRepository
import com.github.sahyuya.oyasaiMusic.db.RecordSaleRepository
import com.github.sahyuya.oyasaiMusic.db.ResourcePackPreferenceRepository
import com.github.sahyuya.oyasaiMusic.db.SocialRepository
import com.github.sahyuya.oyasaiMusic.db.SongRepository
import com.github.sahyuya.oyasaiMusic.db.UserRepository
import com.github.sahyuya.oyasaiMusic.db.ViewCountService
import com.github.sahyuya.oyasaiMusic.economy.EconomyService
import com.github.sahyuya.oyasaiMusic.gui.MenuManager
import com.github.sahyuya.oyasaiMusic.gui.PlaybackController
import com.github.sahyuya.oyasaiMusic.gui.PlayerControllerStateService
import com.github.sahyuya.oyasaiMusic.gui.ToastNotificationService
import com.github.sahyuya.oyasaiMusic.importing.OyasaiImportService
import com.github.sahyuya.oyasaiMusic.interop.OmmtPlaybackClientRegistry
import com.github.sahyuya.oyasaiMusic.interop.OmmtUploadService
import com.github.sahyuya.oyasaiMusic.interop.OyasaiPluginMessaging
import com.github.sahyuya.oyasaiMusic.item.PhysicalMusicPlayerItem
import com.github.sahyuya.oyasaiMusic.item.PhysicalRecordListener
import com.github.sahyuya.oyasaiMusic.model.Song
import com.github.sahyuya.oyasaiMusic.resourcepack.BedrockTransferService
import com.github.sahyuya.oyasaiMusic.resourcepack.OyasaiResourcePackService
import java.io.File
import java.util.logging.Level
import org.bukkit.Bukkit
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.server.PluginDisableEvent
import org.bukkit.plugin.ServicePriority
import org.bukkit.plugin.java.JavaPlugin

/**
 * OyasaiMusic プラグインのエントリーポイント。
 *
 * このクラスは設定・永続化・再生・GUI・コマンドを初期化し、依存関係を配線する。 楽曲処理の実装は各サービスへ委譲し、ここにはゲームロジックを置かない。
 */
class OyasaiMusic : JavaPlugin() {

  lateinit var databaseManager: DatabaseManager
    private set

  lateinit var songRepository: SongRepository
    private set

  lateinit var userRepository: UserRepository
    private set

  lateinit var socialRepository: SocialRepository
    private set

  lateinit var playlistRepository: PlaylistRepository
    private set

  lateinit var playbackPreferenceRepository: PlaybackPreferenceRepository
    private set

  lateinit var playbackModeService: PlaybackModeService
    private set

  lateinit var likeService: LikeService
    private set

  lateinit var viewCountService: ViewCountService
    private set

  lateinit var recordingSessionManager: RecordingSessionManager
    private set

  lateinit var playbackEngine: PlaybackEngine
    private set

  lateinit var audioDirectory: File
    private set

  lateinit var rankingRepository: RankingRepository
    private set

  lateinit var recordSaleRepository: RecordSaleRepository
    private set

  lateinit var rankingCacheService: RankingCacheService
    private set

  lateinit var controllerStateService: PlayerControllerStateService
    private set

  lateinit var menuManager: MenuManager
    private set

  lateinit var playbackController: PlaybackController
    private set

  lateinit var ambientPlaybackRegistry: AmbientPlaybackRegistry
    private set

  private lateinit var groupPlaybackService: GroupPlaybackService

  lateinit var musicTransactions: com.github.sahyuya.oyasaiMusic.economy.MusicTransactions
    private set

  lateinit var economyService: EconomyService
    private set

  lateinit var soundEffectService: SoundEffectService
    private set

  lateinit var toastNotificationService: ToastNotificationService
    private set

  lateinit var oyasaiImportService: OyasaiImportService
    private set

  lateinit var ommtUploadService: OmmtUploadService
    private set

  lateinit var ommtPlaybackClientRegistry: OmmtPlaybackClientRegistry
    private set

  lateinit var pluginMessaging: OyasaiPluginMessaging
    private set

  lateinit var resourcePackPreferenceRepository: ResourcePackPreferenceRepository
    private set

  lateinit var resourcePackService: OyasaiResourcePackService
  lateinit var bedrockTransferService: BedrockTransferService
    private set

  val playbackPreparation = com.github.sahyuya.oyasaiMusic.audio.PlaybackPreparation()

  override fun onEnable() {
    saveDefaultConfig()
    reloadConfig()

    audioDirectory =
        File(dataFolder, config.getString("storage.audio-directory", "audio") ?: "audio")
    audioDirectory.mkdirs()
    val soundCatalogCount = VanillaSoundCatalog.initialize(this)
    logger.info("サウンドカタログを読み込みました: $soundCatalogCount SoundEvent")

    // --- DB初期化 ---
    databaseManager =
        DatabaseManager(
            this,
            config.getString("storage.database-file", "database.db") ?: "database.db",
        )
    databaseManager.connect()
    musicTransactions = com.github.sahyuya.oyasaiMusic.economy.MusicTransactions(this)
    musicTransactions.initialize()
    songRepository = SongRepository(databaseManager)
    userRepository = UserRepository(databaseManager)
    socialRepository = SocialRepository(databaseManager)
    playlistRepository = PlaylistRepository(databaseManager)
    playbackPreferenceRepository = PlaybackPreferenceRepository(databaseManager)
    resourcePackPreferenceRepository = ResourcePackPreferenceRepository(databaseManager)
    resourcePackService = OyasaiResourcePackService(this, resourcePackPreferenceRepository)
    bedrockTransferService = BedrockTransferService(this, resourcePackPreferenceRepository)
    playbackModeService = PlaybackModeService(playbackPreferenceRepository)
    rankingRepository = RankingRepository(databaseManager)
    recordSaleRepository = RecordSaleRepository(databaseManager)
    oyasaiImportService = OyasaiImportService(this)
    ommtUploadService = OmmtUploadService(this)
    ommtPlaybackClientRegistry = OmmtPlaybackClientRegistry(this)
    pluginMessaging = OyasaiPluginMessaging(this, ommtUploadService, ommtPlaybackClientRegistry)
    pluginMessaging.enable()
    bedrockTransferService.logConfiguration()
    server.pluginManager.registerEvents(ommtUploadService, this)
    server.pluginManager.registerEvents(ommtPlaybackClientRegistry, this)
    server.pluginManager.registerEvents(resourcePackService, this)
    server.pluginManager.registerEvents(bedrockTransferService, this)
    Bukkit.getScheduler()
        .runTaskTimer(
            this,
            Runnable { ommtUploadService.expire() },
            20L * 15,
            20L * 15,
        )

    // --- サービス層 ---
    configureRuntimeServices()

    // 録音完了時に設定画面を開くため、録音コマンドより先にGUI基盤を初期化する。
    controllerStateService = PlayerControllerStateService()
    rankingCacheService = RankingCacheService(this, rankingRepository)
    rankingCacheService.start()
    menuManager = MenuManager(this)
    server.pluginManager.registerEvents(menuManager, this)
    playbackController = PlaybackController(this, menuManager)
    server.pluginManager.registerEvents(playbackController, this)
    server.pluginManager.registerEvents(PhysicalMusicPlayerItem(this, menuManager), this)
    // ============================================================================

    // --- 録音システム ---
    recordingSessionManager = RecordingSessionManager()
    server.pluginManager.registerEvents(
        NotePlayListener(
            sessionManager = recordingSessionManager,
        ),
        this,
    )

    getCommand("record")?.let { cmd ->
      val executor =
          RecordCommand(
              plugin = this,
              songRepository = songRepository,
              sessionManager = recordingSessionManager,
              audioDirectory = audioDirectory,
              defaultRecordMaterial =
                  config.getString("recording.default-record-material", "MUSIC_DISC_13")
                      ?: "MUSIC_DISC_13",
              defaultPrice = config.getInt("recording.default-price", 1000),
              menuManager = menuManager,
          )
      cmd.setExecutor(executor)
      cmd.tabCompleter = executor
    } ?: logger.warning("recordコマンドの登録に失敗しました（plugin.ymlを確認してください）。")

    playbackEngine = createPlaybackEngine()
    server.pluginManager.registerEvents(PlaybackStopOnDisable(), this)
    ommtPlaybackClientRegistry.bindFailureHandler(playbackEngine::handleClientPlaybackFailure)
    soundEffectService = SoundEffectService(this)
    soundEffectService.initialize()
    toastNotificationService = ToastNotificationService(this)

    getCommand("musicmenu")?.let { cmd ->
      val executor = MusicMenuCommand(this)
      cmd.setExecutor(executor)
      cmd.tabCompleter = executor
    } ?: logger.warning("musicmenuコマンドの登録に失敗しました（plugin.ymlを確認してください）。")

    getCommand("getmusicplayer")?.let { cmd ->
      val executor = GetMusicPlayerCommand()
      cmd.setExecutor(executor)
      cmd.tabCompleter = executor
    } ?: logger.warning("getmusicplayerコマンドの登録に失敗しました（plugin.ymlを確認してください）。")

    getCommand("oyasaimusic")?.let { cmd ->
      val executor = OyasaiMusicCommand(this)
      cmd.setExecutor(executor)
      cmd.tabCompleter = executor
    } ?: logger.warning("oyasaimusicコマンドの登録に失敗しました（plugin.ymlを確認してください）。")

    getCommand("demosound")?.let { cmd ->
      val executor = DemoSoundCommand()
      cmd.setExecutor(executor)
      cmd.tabCompleter = executor
    } ?: logger.warning("demosoundコマンドの登録に失敗しました（plugin.ymlを確認してください）。")

    // 環境BGMレコードのトリガー監視。
    ambientPlaybackRegistry = AmbientPlaybackRegistry(this)
    ambientPlaybackRegistry.initialize()
    server.pluginManager.registerEvents(PhysicalRecordListener(this), this)
    // RSトリガーの短いパルスも取りこぼさないよう、0.1秒ごとに状態を確認する。
    Bukkit.getScheduler().runTaskTimer(this, Runnable { ambientPlaybackRegistry.tick() }, 2L, 2L)
    val playbackParticleService = PlaybackParticleService(this)
    Bukkit.getScheduler().runTaskTimer(this, Runnable { playbackParticleService.tick() }, 20L, 20L)
    com.github.sahyuya.oyasaiMusic.gui.SongAccess.start(this)

    // 他のプラグイン向けの公開API。
    groupPlaybackService = GroupPlaybackService(EngineGroupPlaybackBackend(this))
    server.pluginManager.registerEvents(groupPlaybackService, this)
    Bukkit.getServicesManager()
        .register(
            OyasaiMusicApi::class.java,
            groupPlaybackService,
            this,
            ServicePriority.Normal,
        )
    logger.info("OyasaiMusic を有効化しました。")
  }

  /** `onDisable` ではもう送信できないため、まだ有効なこの時点でクライアントへ STOP を送る。 */
  private inner class PlaybackStopOnDisable : Listener {
    @EventHandler
    fun onPluginDisable(event: PluginDisableEvent) {
      if (event.plugin === this@OyasaiMusic) playbackEngine.shutdown()
    }
  }

  override fun onDisable() {
    Bukkit.getServicesManager().unregisterAll(this)
    disableStep("音源準備") { playbackPreparation.close() }
    disableStep("再生操作") {
      if (::playbackController.isInitialized) playbackController.shutdown()
    }
    // Import jobs that already crossed the persistence boundary must drain before DB close.
    val uploadsDrained =
        disableStep("取り込み") {
          !::ommtUploadService.isInitialized || ommtUploadService.shutdown()
        } ?: false
    disableStep("環境BGM") {
      if (::ambientPlaybackRegistry.isInitialized) ambientPlaybackRegistry.stopAll()
    }
    disableStep("グループ再生") {
      if (::groupPlaybackService.isInitialized) groupPlaybackService.shutdown()
    }
    disableStep("再生") { if (::playbackEngine.isInitialized) playbackEngine.shutdown() }
    disableStep("クライアント情報") {
      if (::ommtPlaybackClientRegistry.isInitialized) {
        ommtPlaybackClientRegistry.bindFailureHandler(null)
        ommtPlaybackClientRegistry.clear()
      }
    }
    disableStep("リソースパック") {
      if (::resourcePackService.isInitialized) resourcePackService.shutdown()
    }
    disableStep("通信") { if (::pluginMessaging.isInitialized) pluginMessaging.disable() }
    val transactionsDrained =
        disableStep("取引") { !::musicTransactions.isInitialized || musicTransactions.close() }
            ?: false
    if (::databaseManager.isInitialized) {
      if (uploadsDrained && transactionsDrained) databaseManager.close()
      else logger.severe("DB close skipped because an import or transaction is still running")
    }
    logger.info("OyasaiMusicを無効化しました。")
  }

  /** 一つの停止処理が失敗しても、後ろの DB 終了まで進める。失敗したときは null を返す。 */
  private fun <T> disableStep(name: String, action: () -> T): T? =
      runCatching(action)
          .onFailure { logger.log(Level.SEVERE, "停止処理に失敗しました: $name", it) }
          .getOrNull()

  /** `/oyasaimusic reload` 用。設定値を参照するサービスを現在のconfigで再構成する。 */
  fun reloadRuntimeConfiguration() {
    // 再生中のエンジンを差し替える前に、そのエンジンで止める。
    if (::groupPlaybackService.isInitialized) groupPlaybackService.stopAll()
    playbackPreparation.invalidate()
    if (::ommtUploadService.isInitialized) ommtUploadService.reloadReset()
    reloadConfig()
    if (::resourcePackService.isInitialized) resourcePackService.reload()
    if (::bedrockTransferService.isInitialized) bedrockTransferService.logConfiguration()
    val soundCatalogCount = VanillaSoundCatalog.reload(this)
    logger.info("サウンドカタログを再読み込みしました: $soundCatalogCount SoundEvent")
    if (::pluginMessaging.isInitialized) pluginMessaging.broadcastServerCapabilities()
    configureRuntimeServices()
    if (::playbackEngine.isInitialized) {
      val previous = playbackEngine
      playbackEngine = createPlaybackEngine()
      ommtPlaybackClientRegistry.bindFailureHandler(playbackEngine::handleClientPlaybackFailure)
      previous.shutdown()
      if (::ommtPlaybackClientRegistry.isInitialized)
          ommtPlaybackClientRegistry.invalidateCapabilities()
    }
  }

  /** Propagates edited song metadata to playback and open menus. */
  fun applySongUpdate(updatedSong: Song) {
    if (!updatedSong.published || updatedSong.limitedPublication)
        rankingCacheService.hideSong(updatedSong.recordIdentity)
    else rankingCacheService.restoreSongVisibility(updatedSong.recordIdentity)
    playbackPreparation.invalidate()
    playbackController.applySongMetadataUpdate(updatedSong)
    menuManager.refreshForSongUpdate(updatedSong)
  }

  private fun configureRuntimeServices() {
    likeService =
        LikeService(
            database = databaseManager,
            socialRepository = socialRepository,
            journal = musicTransactions.journal,
            likeRewardMoney = config.getLong("economy.like-reward-money", 1000),
            likeRewardPoints = config.getLong("economy.like-reward-points", 2),
        )
    viewCountService =
        ViewCountService(
            plugin = this,
            socialRepository = socialRepository,
            hourLimit = config.getInt("playback.view-limit-per-hour", 3),
            dayLimit = config.getInt("playback.view-limit-per-day", 10),
            viewsPerPoint = config.getInt("playback.views-per-point", 10),
        )
    economyService = EconomyService()
  }

  private fun createPlaybackEngine(): PlaybackEngine {
    return PlaybackEngine(
        plugin = this,
        bedrockPrefix = config.getString("bedrock.name-prefix", ".") ?: ".",
        chordLimit = config.getInt("bedrock.chord-limit", 3),
        defaultMode = PlaybackMode.DEFAULT,
    )
  }
}
