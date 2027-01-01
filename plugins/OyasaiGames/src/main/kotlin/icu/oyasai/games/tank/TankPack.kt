package icu.oyasai.games.tank

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.UUID
import net.kyori.adventure.resource.ResourcePackInfo
import net.kyori.adventure.resource.ResourcePackRequest
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerResourcePackStatusEvent
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin
import org.joml.Matrix4f
import org.joml.Vector3f

/** 保存する希望と現在の接続での成功は別。過去の要求やほかのパックの応答は無視する。 */
internal class TankPackSession(val request: UUID = UUID.randomUUID()) {
  var loaded = false
    private set

  var failed = false
    private set

  fun receive(id: UUID, status: Status) {
    if (id != request || failed) return
    when (status) {
      Status.ACCEPTED,
      Status.DOWNLOADED -> return
      Status.SUCCESSFULLY_LOADED -> loaded = true
      else -> {
        loaded = false
        failed = true
      }
    }
  }
}

internal class TankPackIndex
private constructor(val url: URI, val hash: String, private val models: JsonObject) {
  companion object {
    fun read(file: File, url: String, hash: String): TankPackIndex? {
      if (!hash.matches(Regex("[0-9a-f]{40}")) || !file.isFile) return null
      val uri = URI(url)
      if (uri.scheme !in listOf("https", "http") || uri.host == null || uri.userInfo != null)
          return null
      val root = JsonParser.parseString(file.readText()).asJsonObject
      if (root.get("sha1").asString != hash) return null
      return TankPackIndex(uri, hash, root.getAsJsonObject("models"))
    }
  }

  fun find(key: String, source: ByteArray): JsonObject? {
    val entry = models.get(key)?.asJsonObject ?: return null
    val digest =
        java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(source))
    return entry.takeIf { it.get("source").asString == digest }
  }

  fun parts(key: String, source: ByteArray, model: TankModel): List<ModelPart>? {
    val entry = find(key, source) ?: return null
    val layers =
        entry.getAsJsonArray("layers").mapIndexed { index, node ->
          val layer = node.asJsonObject
          val item = ItemStack(Material.PAPER)
          item.editMeta { it.itemModel = NamespacedKey("oyasai_tank", "$key/$index") }
          val axis =
              layer.getAsJsonArrayOrNull("axis")?.let {
                Vector3f(it[0].asFloat, it[1].asFloat, it[2].asFloat)
              }
          val scale = layer.get("scale").asFloat
          require(scale.isFinite() && scale > 0 && axis?.isFinite != false)
          // ItemDisplay の描画時に Y 軸で半回転する分を打ち消す。
          val local = Matrix4f()
          if (axis != null) local.translation(axis)
          local.rotateY(Math.PI.toFloat()).scale(scale)
          ModelPart(Group.valueOf(layer.get("group").asString), local, null, item, axle = axis)
        }
    if (layers.isEmpty()) return null
    return layers + entry.getAsJsonArray("extra").map { model.parts[it.asInt] }
  }

  private fun JsonObject.getAsJsonArrayOrNull(name: String) =
      get(name)?.takeUnless { it.isJsonNull }?.asJsonArray
}

/** 接続中は拒否・失敗を含めて自動再送しない。明示的な on でのみ再試行できる。 */
internal fun requestPackOnJoin(saved: Boolean, session: TankPackSession?): Boolean =
    saved && session == null

internal class TankPack(private val plugin: Plugin) : Listener {
  private val choice = NamespacedKey(plugin, "tank_pack")
  private val sessions = mutableMapOf<UUID, TankPackSession>()
  private val displays = mutableMapOf<Display, Boolean>()
  private val prefix = plugin.config.getString("tank.pack.bedrock-prefix", ".").orEmpty()
  private val index =
      runCatching {
            TankPackIndex.read(
                plugin.dataFolder.resolve("tank-pack.json"),
                plugin.config.getString("tank.pack.url").orEmpty().trim(),
                plugin.config.getString("tank.pack.sha1").orEmpty().trim().lowercase(),
            )
          }
          .getOrElse {
            plugin.logger.warning("戦車パックの設定または一覧を読み込めません。")
            null
          }

  fun parts(key: String, source: ByteArray, model: TankModel): List<ModelPart>? =
      runCatching { index?.parts(key, source, model) }
          .getOrElse {
            plugin.logger.warning("戦車パックの $key を読み込めません。通常表示を使います。")
            null
          }

  /** 非選択側は追跡開始前から見せない。新しく接続した人は常に通常表示で始まる。 */
  fun register(display: Display, packed: Boolean) {
    display.isVisibleByDefault = !packed
    displays[display] = packed
    for ((id, state) in sessions) {
      if (!state.loaded) continue
      val player = plugin.server.getPlayer(id) ?: continue
      if (packed) player.showEntity(plugin, display) else player.hideEntity(plugin, display)
    }
  }

  fun unregister(display: Display) {
    displays.remove(display)
  }

  private fun switch(player: Player, packed: Boolean) {
    for ((display, isPack) in displays) if (isPack != packed) player.hideEntity(plugin, display)
    for ((display, isPack) in displays) if (isPack == packed) player.showEntity(plugin, display)
  }

  private fun selected(player: Player) =
      player.persistentDataContainer.get(choice, PersistentDataType.BOOLEAN) == true

  private fun bedrock(player: Player) =
      (prefix.isNotEmpty() && player.name.startsWith(prefix)) ||
          player.uniqueId.mostSignificantBits == 0L

  /** サーバー接続時には呼ばず、試合への参加と移動に成功してから保存済みの希望を反映する。 */
  fun onBattleJoin(player: Player) {
    if (index == null || bedrock(player)) return
    if (requestPackOnJoin(selected(player), sessions[player.uniqueId])) request(player, index)
  }

  private fun request(player: Player, pack: TankPackIndex) {
    val state = TankPackSession()
    sessions[player.uniqueId] = state
    try {
      val info = ResourcePackInfo.resourcePackInfo(state.request, pack.url, pack.hash)
      player.sendResourcePacks(
          ResourcePackRequest.resourcePackRequest()
              .packs(info)
              .required(false)
              .replace(false)
              .build()
      )
    } catch (failure: Exception) {
      sessions.remove(player.uniqueId)
      player.sendMessage("戦車パックを送れませんでした。通常表示を使います。")
    }
  }

  fun command(player: Player, option: String?) {
    val previous = sessions[player.uniqueId]
    when (option?.lowercase()) {
      "off" -> {
        player.persistentDataContainer.remove(choice)
        sessions.remove(player.uniqueId)
        if (previous?.loaded == true) switch(player, false)
        previous?.let { player.removeResourcePack(it.request) }
        player.sendMessage("戦車を通常表示にしました。")
      }
      "on" -> {
        if (bedrock(player)) {
          player.sendMessage("統合版では戦車を通常表示します。")
          return
        }
        if (index == null) {
          player.sendMessage("戦車パックは現在利用できません。通常表示を使います。")
          return
        }
        if (previous != null && !previous.failed) {
          player.sendMessage(if (previous.loaded) "戦車パックは適用済みです。" else "戦車パックを確認中です。")
          return
        }
        previous?.let { player.removeResourcePack(it.request) }
        player.persistentDataContainer.set(choice, PersistentDataType.BOOLEAN, true)
        request(player, index)
      }
      else -> {
        val saved = if (selected(player)) "on" else "off"
        val current = if (previous?.loaded == true) "パック" else "通常"
        player.sendMessage(
            "戦車の表示は$current（前回の選択 $saved）。/tank pack on|off で切替。前回 on なら再接続後の /tank join で受け取れます。"
        )
      }
    }
  }

  @EventHandler
  fun status(event: PlayerResourcePackStatusEvent) {
    val player = event.player
    val state = sessions[player.uniqueId] ?: return
    if (event.id != state.request || state.failed) return
    val previous = state.loaded
    state.receive(event.id, event.status)
    if (previous != state.loaded) switch(player, state.loaded)
    if (state.failed) player.sendMessage("戦車パックを使えないため通常表示に戻しました。")
    else if (state.loaded && !previous) player.sendMessage("対応する戦車に軽量パックを適用しました。")
  }

  @EventHandler
  fun quit(event: PlayerQuitEvent) {
    sessions.remove(event.player.uniqueId)
  }

  fun close() {
    sessions.forEach { (id, state) ->
      plugin.server.getPlayer(id)?.removeResourcePack(state.request)
    }
    sessions.clear()
    displays.clear()
  }
}
