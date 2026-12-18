package icu.oyasai.utilities.redbull

import icu.oyasai.utilities.OyasaiUtilities.plugin
import io.oyasai.economy.api.OyasaiEconomyApi
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.Consumable
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation
import java.net.URI
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemConsumeEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta
import org.bukkit.permissions.PermissionAttachment
import org.bukkit.persistence.PersistentDataType
import org.bukkit.scheduler.BukkitTask

/** Red Bull の購入、飲用、一日 Fly 権限を扱う。 */
object RedBullFeature : Listener {
  private const val TOKEN_COST = 20L
  private const val SINGLE_PRICE = 213L
  private const val SET_PRICE = 2480L
  private const val FLY_PERMISSION = "essentials.fly"
  private val ticketExpiryKey = NamespacedKey(plugin, "redbull-fly-expiry")
  private val redBullKey = NamespacedKey(plugin, "redbull-item")
  // 同一プロフィールにして、単品・12本セットを含む全 Red Bull をスタック可能にする。
  private val redBullProfileId = UUID.fromString("cbdca8f6-4fa0-4d74-8950-45cf4adf4313")
  private val activeTickets = mutableMapOf<UUID, PermissionAttachment>()
  private val expiryFormatter =
      DateTimeFormatter.ofPattern("MM/dd HH:mm").withZone(ZoneId.of("Asia/Tokyo"))
  private var expiryTask: BukkitTask? = null

  fun onEnable() {
    Bukkit.getOnlinePlayers().forEach { player ->
      restoreTicket(player)
      refreshItems(player)
    }
    expiryTask =
        Bukkit.getScheduler()
            .runTaskTimer(
                plugin,
                Runnable { Bukkit.getOnlinePlayers().forEach(::expireIfNeeded) },
                20L,
                20L * 30,
            )
  }

  fun onDisable() {
    expiryTask?.cancel()
    activeTickets.values.forEach { it.remove() }
    activeTickets.clear()
  }

  fun buy(senderName: String, target: Player, amount: Int): Boolean {
    val price = if (amount == 1) SINGLE_PRICE else SET_PRICE
    val economy =
        economy()
            ?: run {
              Bukkit.getConsoleSender().sendMessage("§c[RedBull] OyasaiEconomy の経済プロバイダーが見つかりません。")
              return false
            }
    if ((economy.balance("yen", target.uniqueId) ?: 0L) < price) {
      target.sendMessage("§cRed Bull の購入には ${price.toInt()}円必要です。")
      return false
    }
    val result = economy.withdraw("yen", target.uniqueId, price)
    if (!result.accepted) {
      target.sendMessage("§c料金の支払いに失敗しました。")
      return false
    }

    val leftovers =
        target.inventory.addItem(
            createItem(
                amount,
                activeExpiry(target),
                hasActiveTicket(target) || hasPermanentFly(target),
            )
        )
    leftovers.values.forEach { target.world.dropItemNaturally(target.location, it) }
    target.sendMessage("§6§lRed Bull §r§bを入手しました！")
    Bukkit.getConsoleSender().sendMessage("§a$senderName が ${target.name} に Red Bull を渡しました。")
    return true
  }

  /** メニューの /redbull 用。アイテムを使わず、必要な場合だけポイントで一日券を購入する。 */
  fun activateFromCommand(player: Player) {
    if (isFlightRestrictedWorld(player)) {
      player.sendMessage("§cこのワールドでは fly を使用できません。")
      return
    }
    when (activateTicket(player)) {
      ActivationResult.ACTIVATED -> {
        refreshItems(player)
        player.sendMessage("§bfly を有効にしました！")
      }
      ActivationResult.INSUFFICIENT_TOKENS -> Unit
      ActivationResult.TOKEN_MANAGER_UNAVAILABLE -> Unit
      ActivationResult.PERMISSIONS_UNAVAILABLE -> Unit
    }
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  fun onInteract(event: PlayerInteractEvent) {
    if (event.action != Action.RIGHT_CLICK_BLOCK || !isRedBull(event.item)) return
    if (event.player.isSneaking) {
      // しゃがみ右クリックはプレイヤーヘッドとして通常どおり設置できる。
      return
    }
    // ブロックアイテムとしての右クリックを完全に止めてから、消費だけを明示的に開始する。
    // useItemInHand を ALLOW にすると配置と消費の判定が競合するため使用しない。
    event.isCancelled = true
    val hand = event.hand ?: return
    val player = event.player
    Bukkit.getScheduler()
        .runTask(
            plugin,
            Runnable {
              if (isRedBull(player.inventory.getItem(hand))) {
                player.startUsingItem(hand)
              }
            },
        )
  }

  @EventHandler
  fun onJoin(event: PlayerJoinEvent) {
    restoreTicket(event.player)
    refreshItems(event.player)
  }

  @EventHandler
  fun onQuit(event: PlayerQuitEvent) {
    // 再ログイン時に新しい Player へ付け直す。期限付き LuckPerms 権限は保持する。
    activeTickets.remove(event.player.uniqueId)?.remove()
  }

  @EventHandler
  fun onWorldChange(event: PlayerChangedWorldEvent) {
    val player = event.player
    if (isFlightRestrictedWorld(player)) {
      Bukkit.getScheduler()
          .runTask(
              plugin,
              Runnable {
                if (
                    isFlightRestrictedWorld(player) &&
                        player.gameMode != GameMode.CREATIVE &&
                        player.gameMode != GameMode.SPECTATOR
                ) {
                  player.isFlying = false
                  player.allowFlight = false
                }
              },
          )
      return
    }
    if (hasActiveTicket(player)) {
      Bukkit.getScheduler().runTask(plugin, Runnable { enableFlight(player) })
    }
  }

  @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
  fun onConsume(event: PlayerItemConsumeEvent) {
    if (!isRedBull(event.item)) return
    val player = event.player
    if (isFlightRestrictedWorld(player)) {
      event.isCancelled = true
      player.sendMessage("§cこのワールドでは Red Bull を使用できません。")
      return
    }
    if (hasActiveTicket(player) || hasPermanentFly(player)) {
      event.isCancelled = true
      if (hasActiveTicket(player) && !attachTicket(player)) return
      enableFlight(player)
      refreshItems(player)
      player.sendMessage("§bfly を有効にしました。Red Bull は消費されません。")
      return
    }

    when (activateTicket(player)) {
      ActivationResult.ACTIVATED -> {
        // ItemConsumeEvent の完了後に、残った Red Bull の期限表示だけを更新する。
        Bukkit.getScheduler().runTask(plugin, Runnable { refreshItems(player) })
        player.sendMessage("§6Red Bull を飲み、24時間の fly 権限を取得しました！")
      }
      ActivationResult.INSUFFICIENT_TOKENS,
      ActivationResult.PERMISSIONS_UNAVAILABLE,
      ActivationResult.TOKEN_MANAGER_UNAVAILABLE -> {
        // 権限を取得できなかった場合は、飲み終えたアイテムを失わせない。
        event.isCancelled = true
      }
    }
  }

  private fun activateTicket(player: Player): ActivationResult {
    if (hasActiveTicket(player) || hasPermanentFly(player)) {
      if (hasActiveTicket(player) && !attachTicket(player)) {
        return ActivationResult.PERMISSIONS_UNAVAILABLE
      }
      enableFlight(player)
      return ActivationResult.ACTIVATED
    }
    // 課金する前に LuckPerms とオンラインユーザーのロード状態を確認する。
    if (!permissionsAvailable(player)) return ActivationResult.PERMISSIONS_UNAVAILABLE
    val tokenManager =
        tokenManager()
            ?: run {
              player.sendMessage("§cOyasaiEconomy が見つからないため、Red Bull を使用できません。")
              return ActivationResult.TOKEN_MANAGER_UNAVAILABLE
            }
    val balance = (tokenManager.balance("token", player.uniqueId) ?: 0L)
    if (balance < TOKEN_COST) {
      player.sendMessage("§cポイントが不足しています。必要: ${TOKEN_COST}P / 所持: ${balance}P")
      return ActivationResult.INSUFFICIENT_TOKENS
    }
    if (!tokenManager.withdraw("token", player.uniqueId, TOKEN_COST).accepted) {
      player.sendMessage("§cポイントの消費に失敗しました。残高は変更されていません。")
      return ActivationResult.INSUFFICIENT_TOKENS
    }

    val expiry = Instant.ofEpochSecond(Instant.now().plus(Duration.ofDays(1)).epochSecond)
    player.persistentDataContainer.set(
        ticketExpiryKey,
        PersistentDataType.LONG,
        expiry.toEpochMilli(),
    )
    attachTicket(player)
    enableFlight(player)
    return ActivationResult.ACTIVATED
  }

  private fun restoreTicket(player: Player) {
    if (hasActiveTicket(player)) {
      if (attachTicket(player)) enableFlight(player)
    } else {
      expireIfNeeded(player)
    }
  }

  private fun permissionsAvailable(player: Player): Boolean {
    if (
        Bukkit.getPluginManager().isPluginEnabled("LuckPerms") &&
            RedBullPermissions.isAvailable(player.uniqueId)
    )
        return true
    player.sendMessage("§cLuckPerms の権限データを取得できません。時間をおいて再度お試しください。")
    return false
  }

  private fun attachTicket(player: Player): Boolean {
    val expiry = activeExpiry(player) ?: return false
    if (!permissionsAvailable(player)) return false
    RedBullPermissions.grant(player.uniqueId, FLY_PERMISSION, expiry)
    if (!activeTickets.containsKey(player.uniqueId)) {
      activeTickets[player.uniqueId] = player.addAttachment(plugin, FLY_PERMISSION, true)
    }
    return true
  }

  private fun expireIfNeeded(player: Player) {
    val expiry = activeExpiry(player) ?: return
    if (expiry.isAfter(Instant.now())) return
    player.persistentDataContainer.remove(ticketExpiryKey)
    activeTickets.remove(player.uniqueId)?.remove()
    if (!hasPermanentFly(player) && player.gameMode != GameMode.CREATIVE) {
      player.isFlying = false
      player.allowFlight = false
    }
    refreshItems(player)
    player.sendMessage("§eRed Bull の fly 権限が期限切れになりました。")
  }

  private fun hasActiveTicket(player: Player): Boolean {
    val expiry = activeExpiry(player) ?: return false
    if (!expiry.isAfter(Instant.now())) {
      expireIfNeeded(player)
      return false
    }
    return true
  }

  private fun activeExpiry(player: Player): Instant? {
    val epochMillis =
        player.persistentDataContainer.get(ticketExpiryKey, PersistentDataType.LONG) ?: return null
    return Instant.ofEpochMilli(epochMillis)
  }

  private fun hasPermanentFly(player: Player): Boolean {
    return player.hasPermission("group.jokyu") ||
        (!activeTickets.containsKey(player.uniqueId) && player.hasPermission(FLY_PERMISSION))
  }

  private fun isFlightRestrictedWorld(player: Player): Boolean =
      player.world.name.equals("pvp", ignoreCase = true)

  private fun enableFlight(player: Player) {
    if (player.gameMode == GameMode.SPECTATOR) return
    if (isFlightRestrictedWorld(player)) {
      if (player.gameMode != GameMode.CREATIVE) {
        player.isFlying = false
        player.allowFlight = false
      }
      return
    }
    player.allowFlight = true
    player.isFlying = true
  }

  private fun createItem(amount: Int, expiry: Instant?, fastConsume: Boolean): ItemStack {
    val item = ItemStack(Material.PLAYER_HEAD, amount)
    // このプロジェクトの Paper API では SkullMeta が旧 Paper PlayerProfile 型を要求する。
    val profile = Bukkit.createProfile(redBullProfileId)
    val textures = profile.textures
    textures.skin =
        URI.create(
                "https://textures.minecraft.net/texture/766844d5e84f649451a87dacca7a73beaa04eea847d438de26c2d44d1e949de"
            )
            .toURL()
    profile.setTextures(textures)
    item.editMeta(SkullMeta::class.java) { meta ->
      meta.playerProfile = profile
      meta.displayName(
          line("Red Bull", NamedTextColor.GOLD)
              .decoration(TextDecoration.BOLD, true)
              .decoration(TextDecoration.UNDERLINED, true)
      )
      meta.lore(
          listOf(
              line("🪽翼を授ける🪽", NamedTextColor.AQUA),
              line("一日フライ券を購入していない場合、", NamedTextColor.WHITE),
              line("20Pを消費して24時間 fly が使えます", NamedTextColor.WHITE),
              line("※有効時間は上書きされません", NamedTextColor.RED),
              line("(上級者以上はポイントを消費しません)", NamedTextColor.GRAY),
              line("shift右クリックで置けます", NamedTextColor.GRAY),
              Component.empty().decoration(TextDecoration.ITALIC, false),
              expiryLine(expiry),
          )
      )
      meta.persistentDataContainer.set(redBullKey, PersistentDataType.BYTE, 1)
    }
    item.setData(
        DataComponentTypes.CONSUMABLE,
        Consumable.consumable()
            .consumeSeconds(if (fastConsume) 0.8f else 2.0f)
            .animation(ItemUseAnimation.DRINK)
            .sound(Key.key("entity.generic.drink"))
            .hasConsumeParticles(true),
    )
    return item
  }

  private fun expiryLine(expiry: Instant?): Component {
    return if (expiry == null) {
      line("fly消費期限: 使用後24時間", NamedTextColor.GRAY)
    } else {
      line("fly消費期限: ${expiryFormatter.format(expiry)}", NamedTextColor.LIGHT_PURPLE)
    }
  }

  private fun line(text: String, color: NamedTextColor): Component =
      Component.text(text, color).decoration(TextDecoration.ITALIC, false)

  private fun refreshItems(player: Player) {
    val expiry = activeExpiry(player)?.takeIf { it.isAfter(Instant.now()) }
    val fastConsume = expiry != null || hasPermanentFly(player)
    for (slot in 0 until player.inventory.size) {
      val item = player.inventory.getItem(slot) ?: continue
      if (!isRedBull(item)) continue
      player.inventory.setItem(slot, createItem(item.amount, expiry, fastConsume))
    }
  }

  private fun isRedBull(item: ItemStack?): Boolean {
    return item?.itemMeta?.persistentDataContainer?.has(redBullKey, PersistentDataType.BYTE) == true
  }

  private fun tokenManager(): OyasaiEconomyApi? =
      Bukkit.getServicesManager().load(OyasaiEconomyApi::class.java)

  private fun economy(): OyasaiEconomyApi? =
      Bukkit.getServicesManager().getRegistration(OyasaiEconomyApi::class.java)?.provider

  private enum class ActivationResult {
    ACTIVATED,
    INSUFFICIENT_TOKENS,
    TOKEN_MANAGER_UNAVAILABLE,
    PERMISSIONS_UNAVAILABLE,
  }
}
