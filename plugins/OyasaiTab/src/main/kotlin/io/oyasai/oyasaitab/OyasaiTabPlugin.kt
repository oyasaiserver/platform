package io.oyasai.oyasaitab

import com.baakun.dynamicprofile.model.Calculator
import com.baakun.dynamicprofile.util.Tools
import com.github.srain3.sociallikes.datas.Data
import io.oyasai.economy.api.OyasaiEconomyApi
import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import java.util.UUID
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.luckperms.api.LuckPerms
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.plugin.messaging.PluginMessageListener
import org.bukkit.scheduler.BukkitTask
import org.bukkit.scoreboard.Criteria
import org.bukkit.scoreboard.DisplaySlot
import org.bukkit.scoreboard.RenderType
import org.bukkit.scoreboard.Scoreboard
import org.bukkit.scoreboard.Team

class OyasaiTabPlugin : JavaPlugin() {
  private var runtime: OyasaiTabRuntime? = null

  override fun onEnable() {
    saveDefaultConfig()
    runtime = OyasaiTabRuntime.create(this).start()
  }

  override fun onDisable() {
    runtime?.stop()
    runtime = null
  }
}

private interface OyasaiTabRuntime {
  fun start(): OyasaiTabRuntime

  fun stop()

  companion object {
    fun create(plugin: JavaPlugin): OyasaiTabRuntime {
      val config = OyasaiTabConfig.load(plugin)
      val missingPlugins =
          listOfNotNull(
              "SocialLikes3".takeIf { Bukkit.getPluginManager().getPlugin(it) == null },
              "DynamicProfile".takeIf { Bukkit.getPluginManager().getPlugin(it) == null },
              "LuckPerms".takeIf { Bukkit.getPluginManager().getPlugin(it) == null },
              "OyasaiEconomy".takeIf { Bukkit.getPluginManager().getPlugin(it) == null },
          )
      if (missingPlugins.isNotEmpty()) {
        plugin.logger.info(
            "OyasaiTab display disabled: missing plugins ${missingPlugins.joinToString()}; cross-server snapshots stay enabled."
        )
        return SnapshotOnlyOyasaiTabRuntime(plugin, config)
      }

      val scoreboard = Bukkit.getScoreboardManager().mainScoreboard
      val economy =
          Bukkit.getServicesManager().getRegistration(OyasaiEconomyApi::class.java)?.provider
      val luckPerms = Bukkit.getServicesManager().getRegistration(LuckPerms::class.java)?.provider
      val missingServices =
          listOfNotNull(
              "OyasaiEconomy".takeIf { economy == null },
              "LuckPerms API".takeIf { luckPerms == null },
          )
      if (economy == null || luckPerms == null) {
        plugin.logger.info(
            "OyasaiTab display disabled: missing services ${missingServices.joinToString()}; cross-server snapshots stay enabled."
        )
        return SnapshotOnlyOyasaiTabRuntime(plugin, config)
      }

      return FullOyasaiTabRuntime(
          plugin = plugin,
          scoreboard = scoreboard,
          economy = economy,
          luckPerms = luckPerms,
          config = config,
          isAfk = OyasaiUtilitiesAfkLookup::isAfk,
      )
    }
  }
}

private class FullOyasaiTabRuntime(
    private val plugin: JavaPlugin,
    private val scoreboard: Scoreboard,
    private val economy: OyasaiEconomyApi,
    private val luckPerms: LuckPerms,
    private val config: OyasaiTabConfig,
    private val isAfk: (Player) -> Boolean,
) : OyasaiTabRuntime, Listener, PluginMessageListener {
  private val legacy = TablistFormatter.legacySerializer
  private val network = PaperTabSnapshotBridge(plugin, config)
  private val lastPlayerListNames = mutableMapOf<UUID, String>()
  private val teamNameOwners = mutableMapOf<String, String>()
  private var task: BukkitTask? = null
  private var networkPlayerCount: Int? = null
  private var networkPlayerCountReceivedAt = 0L
  private var lastDpErrorLoggedAt = 0L

  override fun start(): OyasaiTabRuntime {
    network.start()
    Bukkit.getMessenger().registerIncomingPluginChannel(plugin, OYASAI_TAB_CHANNEL, this)
    ensurePingObjective()
    cleanupEmptyOwnTeams()
    Bukkit.getPluginManager().registerEvents(this, plugin)
    task = Bukkit.getScheduler().runTaskTimer(plugin, Runnable { updateAll() }, 20L, 20L)
    updateAll()
    plugin.logger.info("OyasaiTab enabled.")
    return this
  }

  override fun stop() {
    task?.cancel()
    task = null
    network.stop()
    Bukkit.getMessenger().unregisterIncomingPluginChannel(plugin, OYASAI_TAB_CHANNEL, this)
    HandlerList.unregisterAll(this)
    lastPlayerListNames.clear()
    teamNameOwners.clear()
    scoreboard.getObjective(PING_OBJECTIVE)?.let {
      if (it.displaySlot == DisplaySlot.PLAYER_LIST) scoreboard.clearSlot(DisplaySlot.PLAYER_LIST)
      it.unregister()
    }
    scoreboard.teams.filter { ownsTeam(it.name) }.forEach { it.unregister() }
  }

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    lastPlayerListNames.remove(event.player.uniqueId)
    removeOwnTeamEntry(event.player.name)
    scoreboard.getObjective(PING_OBJECTIVE)?.getScore(event.player.name)?.resetScore()
  }

  override fun onPluginMessageReceived(channel: String, player: Player, message: ByteArray) {
    if (channel != OYASAI_TAB_CHANNEL) return
    if (!player.isOnline) return
    val count = runCatching { OyasaiTabNetworkCountCodec.decode(message) }.getOrNull() ?: return
    networkPlayerCount = count.coerceAtLeast(Bukkit.getOnlinePlayers().size)
    networkPlayerCountReceivedAt = System.nanoTime()
  }

  private fun updateAll() {
    val players = Bukkit.getOnlinePlayers().toList()
    val profiles = players.associateWith { profile(it) }
    val orders =
        TabOrder.calculate(
            profiles.map { (player, profile) ->
              TabOrder.Entry(player.uniqueId, player.name, profile.group, profile.afk)
            },
            config.sortGroups,
        )
    val allLikes = Data.userLikesInt.values.sum()
    val buildings = Data.getBuildingInt()
    val online =
        networkPlayerCount.takeIf {
          System.nanoTime() - networkPlayerCountReceivedAt <= 5_000_000_000L
        } ?: players.size
    val tps = TablistFormatter.formatTps(Bukkit.getTPS().firstOrNull() ?: 0.0)
    val version = Bukkit.getMinecraftVersion()

    players.forEach { player ->
      val profile = profiles.getValue(player)
      if (!player.hasMetadata("oyasaigames.tab_override"))
          player.sendPlayerListHeaderAndFooter(
              legacy.deserialize(TablistFormatter.headerLegacy(version, profile.likes)),
              legacy.deserialize(
                  TablistFormatter.footerLegacy(
                      money = profile.money,
                      tokens = profile.tokens,
                      online = online,
                      tps = tps,
                      allLikes = allLikes,
                      buildings = buildings,
                  )
              ),
          )
      val playerListNameLegacy =
          TablistFormatter.playerNameLegacy(
              groupColor = profile.groupColor,
              suffix = profile.suffix,
              likes = profile.likes,
              playerName = TablistFormatter.playerDisplayNameLegacy(player.name, profile.afk),
          )
      if (lastPlayerListNames[player.uniqueId] != playerListNameLegacy) {
        player.playerListName(legacy.deserialize(playerListNameLegacy))
        lastPlayerListNames[player.uniqueId] = playerListNameLegacy
      }
      player.setPlayerListOrder(orders[player.uniqueId] ?: 1)
      updateNameTag(player, profile)
      updatePing(player)
    }
    network.send(players) { player ->
      val profile = profiles.getValue(player)
      legacy.deserialize(
          TablistFormatter.playerNameNoBadgeLegacy(
              groupColor = profile.groupColor,
              suffix = profile.suffix,
              playerName = TablistFormatter.playerDisplayNameLegacy(player.name, profile.afk),
          )
      )
    }
  }

  private fun profile(player: Player): PlayerProfile {
    val user = luckPerms.userManager.getUser(player.uniqueId)
    val group = user?.primaryGroup?.lowercase(Locale.US).orEmpty()
    return PlayerProfile(
        group = group,
        groupColor = config.groupColors[group].orEmpty(),
        suffix = TablistFormatter.normalizeSuffix(user?.cachedData?.metaData?.suffix.orEmpty()),
        likes = Data.userLikesInt[player.uniqueId] ?: 0,
        money = (economy.balance("yen", player.uniqueId) ?: 0L),
        tokens = (economy.balance("token", player.uniqueId) ?: 0L),
        afk = isAfk(player),
        level =
            TablistFormatter.resolveDpLevel(
                titleLookup = { Tools.validatedTitle(player.uniqueId)?.title },
                levelLookup = { Calculator.getLevel(player) },
                onError = { logDpLookupFailure(player, it) },
            ),
    )
  }

  private fun logDpLookupFailure(player: Player, error: Throwable) {
    val now = System.nanoTime()
    if (lastDpErrorLoggedAt != 0L && now - lastDpErrorLoggedAt < DP_ERROR_LOG_INTERVAL_NANOS) return
    lastDpErrorLoggedAt = now
    plugin.logger.warning(
        "Failed to resolve DynamicProfile title/level for ${player.name}: ${error.message}"
    )
  }

  private fun updateNameTag(player: Player, profile: PlayerProfile) {
    val prefix =
        TablistFormatter.nameTagPrefixLegacy(
            template = config.tagPrefixes[profile.group] ?: config.tagPrefixes["default"].orEmpty(),
            suffix = profile.suffix,
            level = profile.level,
        )
    val suffix = config.tagSuffixes[profile.group].orEmpty()
    val teamName = ownTeamName(profile.group, prefix, suffix)
    val currentTeam = scoreboard.getEntryTeam(player.name)

    if (currentTeam != null && !ownsTeam(currentTeam.name)) return

    // 値が変わったときだけ設定する（毎回設定すると、そのたびにチームの UPDATE が全員に飛ぶ）。
    // Paper に保存すると部品の構造が変わるので、比較は legacy 文字列に戻してから行う
    val team = scoreboard.getTeam(teamName) ?: scoreboard.registerNewTeam(teamName)
    if (legacy.serialize(team.prefix()) != legacy.serialize(legacy.deserialize(prefix))) {
      team.prefix(legacy.deserialize(prefix))
    }
    if (legacy.serialize(team.suffix()) != legacy.serialize(legacy.deserialize(suffix))) {
      team.suffix(legacy.deserialize(suffix))
    }
    if (currentTeam != null && currentTeam.name != teamName) {
      currentTeam.removeEntry(player.name)
      unregisterIfEmptyOwnTeam(currentTeam)
    }
    if (!team.hasEntry(player.name)) team.addEntry(player.name)
  }

  private fun updatePing(player: Player) {
    val score = ensurePingObjective().getScore(player.name)
    if (!score.isScoreSet || score.score != player.ping) score.score = player.ping
  }

  // 値が変わったときだけ設定する。毎回設定すると、objective の UPDATE が毎秒・人数分、全員に飛ぶ
  private fun ensurePingObjective() =
      (scoreboard.getObjective(PING_OBJECTIVE)
              ?: scoreboard.registerNewObjective(
                  PING_OBJECTIVE,
                  Criteria.DUMMY,
                  Component.text("TAB"),
                  RenderType.INTEGER,
              ))
          .also {
            if (legacy.serialize(it.displayName()) != PING_TITLE) {
              it.displayName(Component.text(PING_TITLE))
            }
            if (it.renderType != RenderType.INTEGER) it.setRenderType(RenderType.INTEGER)
            if (it.displaySlot != DisplaySlot.PLAYER_LIST) it.displaySlot = DisplaySlot.PLAYER_LIST
          }

  private fun removeOwnTeamEntry(entry: String) {
    val team = scoreboard.getEntryTeam(entry)?.takeIf { ownsTeam(it.name) } ?: return
    team.removeEntry(entry)
    unregisterIfEmptyOwnTeam(team)
  }

  private fun cleanupEmptyOwnTeams() {
    scoreboard.teams
        .filter { ownsTeam(it.name) && it.entries.isEmpty() }
        .forEach {
          teamNameOwners.remove(it.name)
          it.unregister()
        }
  }

  private fun unregisterIfEmptyOwnTeam(team: Team) {
    if (ownsTeam(team.name) && team.entries.isEmpty()) {
      teamNameOwners.remove(team.name)
      team.unregister()
    }
  }

  // チーム名は旧クライアント互換のため 16 文字以内（既定の接頭辞 10 文字 + ハッシュ 6 文字）に収める。
  // 短いハッシュは衝突し得るので、別内容と同名になった場合はソルトを変えて重複しない名前を割り当てる。
  private fun ownTeamName(group: String, prefix: String, suffix: String): String {
    val key = "${group.length}:$group|${prefix.length}:$prefix|${suffix.length}:$suffix"
    val hashLength = (TEAM_NAME_MAX_LENGTH - config.teamPrefix.length).coerceIn(6, 13)
    var salt = 0
    while (true) {
      val digest =
          MessageDigest.getInstance("SHA-256")
              .digest("$salt#$key".toByteArray(StandardCharsets.UTF_8))
      val hash = BigInteger(1, digest.copyOf(8)).toString(36).padStart(13, '0').takeLast(hashLength)
      val name = "${config.teamPrefix}$hash"
      val owner = teamNameOwners.getOrPut(name) { key }
      if (owner == key) return name
      salt++
    }
  }

  private fun ownsTeam(name: String): Boolean = name.startsWith(config.teamPrefix)

  companion object {
    private const val PING_OBJECTIVE = "oyasaitab_ping"
    private const val PING_TITLE = "TAB"
    private const val TEAM_NAME_MAX_LENGTH = 16
    private const val DP_ERROR_LOG_INTERVAL_NANOS = 60_000_000_000L
  }
}

private class SnapshotOnlyOyasaiTabRuntime(
    private val plugin: JavaPlugin,
    config: OyasaiTabConfig,
) : OyasaiTabRuntime {
  private val network = PaperTabSnapshotBridge(plugin, config)
  private var task: BukkitTask? = null

  override fun start(): OyasaiTabRuntime {
    network.start()
    task =
        Bukkit.getScheduler()
            .runTaskTimer(
                plugin,
                Runnable { sendSnapshot() },
                20L,
                20L,
            )
    sendSnapshot()
    plugin.logger.info("OyasaiTab cross-server snapshots enabled.")
    return this
  }

  /** 表示側が無効なので名前は素のまま送る。プロキシが所属サーバー名を前に付ける。 */
  private fun sendSnapshot() {
    network.send(Bukkit.getOnlinePlayers().toList()) { it.playerListName() }
  }

  override fun stop() {
    task?.cancel()
    task = null
    network.stop()
  }
}

private class PaperTabSnapshotBridge(
    private val plugin: JavaPlugin,
    private val config: OyasaiTabConfig,
) {
  // hex を落とさずに送る。既定の legacySection() は hex を近い既定色へ丸める
  private val legacy = TAB_SECTION_SERIALIZER

  fun start() {
    Bukkit.getMessenger().registerOutgoingPluginChannel(plugin, OYASAI_TAB_CHANNEL)
  }

  fun stop() {
    Bukkit.getMessenger().unregisterOutgoingPluginChannel(plugin, OYASAI_TAB_CHANNEL)
  }

  /** [nameOf] は `<1234>` バッジを含まない名前を返す。プロキシが所属サーバー名を代わりに前へ付ける。 */
  fun send(players: List<Player>, nameOf: (Player) -> Component) {
    val carrier = players.firstOrNull() ?: return
    val snapshot =
        OyasaiTabSnapshot(
            config.backendId,
            players.map { player ->
              OyasaiTabPlayerSnapshot(
                  uuid = player.uniqueId,
                  nameLegacy = legacy.serialize(nameOf(player)),
                  serverName = config.backendId,
                  ping = player.ping,
              )
            },
        )
    carrier.sendPluginMessage(plugin, OYASAI_TAB_CHANNEL, OyasaiTabSnapshotCodec.encode(snapshot))
  }
}

private data class PlayerProfile(
    val group: String,
    val groupColor: String,
    val suffix: String,
    val likes: Int,
    val money: Long,
    val tokens: Long,
    val afk: Boolean,
    val level: String,
)

private data class OyasaiTabConfig(
    val backendId: String,
    val groupColors: Map<String, String>,
    val sortGroups: List<String>,
    val tagPrefixes: Map<String, String>,
    val tagSuffixes: Map<String, String>,
    val teamPrefix: String,
) {
  companion object {
    fun load(plugin: JavaPlugin): OyasaiTabConfig =
        OyasaiTabConfig(
            backendId =
                System.getenv("OYASAI_SERVER_ID")?.trim()?.takeIf(String::isNotEmpty)
                    ?: plugin.config.getString("network.backend-id", "main")
                    ?: "main",
            groupColors = plugin.config.lowercaseStringMap("tablist.group-colors"),
            sortGroups =
                plugin.config.getStringList("tablist.sort-groups").map { it.lowercase(Locale.US) },
            tagPrefixes = plugin.config.lowercaseStringMap("nametag.group-prefixes"),
            tagSuffixes = plugin.config.lowercaseStringMap("nametag.group-suffixes"),
            teamPrefix =
                plugin.config.getString("nametag.team-prefix", "oyasaitab_") ?: "oyasaitab_",
        )
  }
}

private fun org.bukkit.configuration.file.FileConfiguration.lowercaseStringMap(
    path: String
): Map<String, String> {
  val section = getConfigurationSection(path) ?: return emptyMap()
  return section.getKeys(false).associate {
    it.lowercase(Locale.US) to section.getString(it, "").orEmpty()
  }
}

object TablistFormatter {
  private val symbols = DecimalFormatSymbols(Locale.US)
  private val moneyFormat = DecimalFormat("#,##0", symbols)
  private val tpsFormat = DecimalFormat("#.##", symbols)
  private val tokenFormat = DecimalFormat("#,##0", symbols)
  private val miniMessage = MiniMessage.miniMessage()
  // hex を &x&F&1&C&4&0&F 形式で書き出す。既定の legacyAmpersand() は hex を近い既定色へ丸める
  internal val legacySerializer: LegacyComponentSerializer =
      LegacyComponentSerializer.builder()
          .character('&')
          .hexColors()
          .useUnusualXRepeatedCharacterHexFormat()
          .build()

  fun headerLegacy(version: String, receivedLikes: Int): String =
      listOf(
              "&8&m=============================",
              "&7&l&o&nOYASAI&f&l&oSERVER &7&l&o$version",
              "&bあなたのLikes&7：&6$receivedLikes",
          )
          .joinToString("\n")

  fun playerDisplayNameLegacy(playerName: String, afk: Boolean): String =
      if (afk) "&7$playerName &o[AFK]" else playerName

  fun footerLegacy(
      money: Long,
      tokens: Long,
      online: Int,
      tps: String,
      allLikes: Int,
      buildings: Int,
  ): String =
      listOf(
              "",
              "&7&o¥&r&2${moneyFormat.format(money)} &f|&r &3${tokenFormat.format(tokens)}&7&oP",
              "",
              "&a$online&f &7players online &f| &f$tps &7TPS",
              "&7Total &6$allLikes &7Likes &f| &2$buildings &7SLIDs",
              "&8&m==============================",
          )
          .joinToString("\n")

  fun playerNameLegacy(groupColor: String, suffix: String, likes: Int, playerName: String): String {
    val groupMark = if (groupColor.isBlank()) "" else "$groupColor*"
    return "&r$groupMark$suffix&f&7<&6$likes&7>&f $playerName"
  }

  /** クロスサーバー送信用。`<1234>` のバッジは付けない（プロキシが所属サーバー名を代わりに付ける）。 */
  fun playerNameNoBadgeLegacy(groupColor: String, suffix: String, playerName: String): String {
    val groupMark = if (groupColor.isBlank()) "" else "$groupColor*"
    return "&r$groupMark$suffix&f $playerName"
  }

  fun nameTagPrefixLegacy(template: String, suffix: String, level: String): String =
      template.replace("%dp_level%", level).replace("%luckperms-suffix%", suffix)

  fun normalizeSuffix(suffix: String): String =
      if (miniMessage.stripTags(suffix) == suffix) suffix
      else legacySerializer.serialize(miniMessage.deserialize(suffix))

  fun dpLevelLegacy(title: String?, level: Int): String =
      if (title != null) "$title&r" else "Lv.$level"

  fun resolveDpLevel(
      titleLookup: () -> String?,
      levelLookup: () -> Int,
      onError: (Throwable) -> Unit = {},
  ): String {
    val title = runCatching(titleLookup).onFailure(onError).getOrNull()
    if (title != null) return dpLevelLegacy(title, 0)
    val level = runCatching(levelLookup).onFailure(onError).getOrNull() ?: 0
    return dpLevelLegacy(null, level)
  }

  fun formatTps(tps: Double): String = tpsFormat.format(tps.coerceAtMost(20.0))
}

object TabOrder {
  data class Entry(val uuid: UUID, val name: String, val group: String, val afk: Boolean)

  fun calculate(
      entries: Collection<Entry>,
      sortGroups: List<String>,
      baseOrder: Int = LOCAL_TAB_ORDER_BASE,
  ): Map<UUID, Int> {
    val groupRanks =
        sortGroups.mapIndexed { index, group -> group.lowercase(Locale.US) to index }.toMap()
    return entries
        .sortedWith(
            compareBy<Entry> { if (it.afk) 1 else 0 }
                .thenBy { groupRanks[it.group.lowercase(Locale.US)] ?: Int.MAX_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
                .thenBy { it.name }
        )
        .mapIndexed { index, entry -> entry.uuid to baseOrder + entries.size - index - 1 }
        .toMap()
  }
}

private object OyasaiUtilitiesAfkLookup {
  fun isAfk(player: Player): Boolean =
      player.getMetadata("oyasaiutilities-afk").any {
        val owner = it.owningPlugin
        owner?.name == "OyasaiUtilities" && owner.isEnabled && it.asBoolean()
      }
}
