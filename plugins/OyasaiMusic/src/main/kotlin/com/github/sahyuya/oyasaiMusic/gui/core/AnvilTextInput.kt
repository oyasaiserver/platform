package com.github.sahyuya.oyasaiMusic.gui

import com.github.sahyuya.oyasaiMusic.OyasaiMusic
import com.github.sahyuya.oyasaiMusic.util.BedrockUtil
import com.github.sahyuya.oyasaiMusic.util.MusicText
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.PrepareAnvilEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.MenuType
import org.bukkit.inventory.view.AnvilView
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.Plugin

/**
 * Paper標準の金床画面を使うテキスト入力セッション。 題名検索・楽曲設定・プレイリスト名入力で共通利用する。
 *
 * 結果スロット以外の操作を無効化し、入力用アイテムにはPDCを付与する。これにより、 確定時や画面を閉じた際に入力用アイテムがプレイヤーの所持品へ残らない。
 * 入力値は[AnvilView.renameText]から取得し、経験値や修理コストは要求しない。
 */
object AnvilTextInputSession : Listener {

  private const val OUTPUT_SLOT = 2

  private val legacySerializer = LegacyComponentSerializer.legacySection()
  private val plainTextSerializer = PlainTextComponentSerializer.plainText()

  private var sessionKey: NamespacedKey? = null
  private val sessions = ConcurrentHashMap<UUID, Session>()
  private var listenerInstalledFor: Plugin? = null

  private data class Session(
      val id: String,
      val plugin: Plugin,
      val inventory: Inventory,
      val placeholderItem: ItemStack,
      val formattedName: Boolean,
      val usesPlaceholder: Boolean,
      val onSubmit: (String) -> Unit,
      /** Bedrockクライアントの金床UI解放用に一時付与した1レベル。 */
      val loanedBedrockLevel: Boolean,
  )

  /**
   * @param initialText 金床の1st slotに置くアイテムの初期表示名（プレースホルダー文言）
   * @param itemMaterial 1st slotに置くアイテムの素材（既定: PAPER）
   * @param onSubmit 確定した文字列を受け取るコールバック（メインスレッドで呼ばれる）
   */
  fun open(
      plugin: Plugin,
      player: Player,
      title: Component,
      initialText: String = "",
      itemMaterial: Material = Material.PAPER,
      formattedName: Boolean = false,
      onSubmit: (String) -> Unit,
  ) {
    installListenerOnce(plugin)
    val key = sessionKey ?: NamespacedKey(plugin, "anvil_input_session").also { sessionKey = it }

    // Bedrock版は修理コスト0でもクライアント側UIが1レベルを要求することがある。
    // サーバー側では引き続きコスト0とし、画面を閉じる際に貸与分だけ回収する。
    val bedrockPrefix =
        (plugin as? OyasaiMusic)?.config?.getString("bedrock.name-prefix", ".") ?: "."
    val loanedBedrockLevel =
        player.gameMode == GameMode.SURVIVAL &&
            player.level == 0 &&
            BedrockUtil.isBedrock(player, bedrockPrefix)
    if (loanedBedrockLevel) player.giveExpLevels(1)

    val view = MenuType.ANVIL.builder().title(title).checkReachable(false).build(player)
    configure(view)

    // 初回表示でも入力欄の用途が分かるよう、案内テキストを入れておく。
    val placeholder = ItemStack(itemMaterial)
    val initialDisplayText = initialText.ifEmpty { "ここに入力" }
    placeholder.editMeta { it.displayName(Component.text(initialDisplayText, NamedTextColor.GRAY)) }

    val session =
        Session(
            UUID.randomUUID().toString(),
            plugin,
            view.topInventory,
            placeholder,
            formattedName,
            initialText.isEmpty(),
            onSubmit,
            loanedBedrockLevel,
        )
    sessions[player.uniqueId] = session

    view.topInventory.setItem(0, markSessionItem(placeholder.clone(), session.id, key))
    view.topInventory.setItem(OUTPUT_SLOT, createResultItem(session, initialText, key))
    view.open()
  }

  @EventHandler
  fun onPrepareAnvil(event: PrepareAnvilEvent) {
    val player = event.view.player as? Player ?: return
    val session = sessions[player.uniqueId] ?: return
    if (event.inventory != session.inventory) return
    val key = sessionKey ?: return
    val view = event.view

    configure(view)
    event.result = createResultItem(session, view.renameText, key)
  }

  @EventHandler
  fun onInventoryClick(event: InventoryClickEvent) {
    val player = event.whoClicked as? Player ?: return
    val view = event.view as? AnvilView ?: return
    val session = sessions[player.uniqueId] ?: return
    if (view.topInventory != session.inventory) return

    // このインベントリ内のクリックは常に全てキャンセルする(アイテムを実際に持ち出させない)。
    event.isCancelled = true
    if (event.rawSlot != OUTPUT_SLOT) return

    val key = sessionKey ?: return
    val text = normalize(view.renameText)
    if (
        text.isBlank() ||
            (session.usesPlaceholder && text == "ここに入力") ||
            (session.formattedName && MusicText.plain(text).isBlank())
    ) {
      // まだ何も入力されていない状態でのクリックは無視し、表示だけ更新して待機する。
      view.topInventory.setItem(OUTPUT_SLOT, createResultItem(session, text, key))
      return
    }

    sessions.remove(player.uniqueId)
    reclaimBedrockLevel(player, session)
    session.inventory.clear()
    player.closeInventory()
    Bukkit.getScheduler().runTask(session.plugin, Runnable { session.onSubmit(text) })
  }

  @EventHandler
  fun onInventoryDrag(event: InventoryDragEvent) {
    val player = event.whoClicked as? Player ?: return
    val session = sessions[player.uniqueId] ?: return
    if (event.view.topInventory != session.inventory) return
    event.isCancelled = true
  }

  @EventHandler
  fun onInventoryClose(event: InventoryCloseEvent) {
    val player = event.player as? Player ?: return
    val session = sessions[player.uniqueId] ?: return
    if (event.view.topInventory != session.inventory) return

    sessions.remove(player.uniqueId)
    reclaimBedrockLevel(player, session)
    session.inventory.clear()
    val key = sessionKey ?: return
    // 何らかの理由でアイテムが実インベントリ/カーソルへ漏れ出していた場合の掃除
    // （クローズ処理の1tick後に確認する。session.pluginは登録元プラグインのため常に有効）。
    Bukkit.getScheduler()
        .runTask(session.plugin, Runnable { purgeLeakedSessionItems(player, session.id, key) })
  }

  private fun configure(view: AnvilView) {
    view.setRepairCost(0)
    view.setRepairItemCountCost(0)
    view.setMaximumRepairCost(Int.MAX_VALUE)
    view.bypassEnchantmentLevelRestriction(true)
  }

  private fun reclaimBedrockLevel(player: Player, session: Session) {
    if (session.loanedBedrockLevel && player.level > 0) {
      player.giveExpLevels(-1)
    }
  }

  private fun createResultItem(session: Session, text: String?, key: NamespacedKey): ItemStack {
    val item = session.placeholderItem.clone()
    val normalized = normalize(text)
    if (normalized.isNotBlank()) {
      item.editMeta {
        it.displayName(
            if (session.formattedName) MusicText.display(normalized) else Component.text(normalized)
        )
      }
    }
    return markSessionItem(item, session.id, key)
  }

  private fun normalize(text: String?): String =
      plainTextSerializer.serialize(legacySerializer.deserialize(text ?: "")).trim()

  private fun markSessionItem(item: ItemStack, sessionId: String, key: NamespacedKey): ItemStack {
    item.editMeta { it.persistentDataContainer.set(key, PersistentDataType.STRING, sessionId) }
    return item
  }

  private fun isSessionItem(item: ItemStack?, sessionId: String, key: NamespacedKey): Boolean {
    if (item == null || item.type == Material.AIR) return false
    return item.itemMeta?.persistentDataContainer?.get(key, PersistentDataType.STRING) == sessionId
  }

  private fun purgeLeakedSessionItems(player: Player, sessionId: String, key: NamespacedKey) {
    val inventory = player.inventory
    for (slot in 0 until inventory.size) {
      if (isSessionItem(inventory.getItem(slot), sessionId, key)) {
        inventory.setItem(slot, null)
      }
    }
    if (isSessionItem(player.itemOnCursor, sessionId, key)) {
      player.setItemOnCursor(ItemStack(Material.AIR))
    }
  }

  private fun installListenerOnce(plugin: Plugin) {
    if (listenerInstalledFor === plugin) return
    listenerInstalledFor = plugin
    Bukkit.getPluginManager().registerEvents(this, plugin)
  }
}
