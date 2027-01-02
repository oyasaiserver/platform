package com.github.sahyuya.oyasaiMenu.engine

import com.github.sahyuya.oyasaiMenu.model.PointShopItem
import java.util.UUID

// Parse the permanent grants in existing menus, including the mixed item/permission bundle.
// settemp and false are not purchases of a permanent permission.
private val permanent =
    Regex(
        """^/?(?:luckperms:)?(?:lp|luckperms)\s+user\s+%(?:player|uuid)%\s+(permission\s+set|parent\s+add)\s+(\S+)(?:\s+(.*))?$""",
        RegexOption.IGNORE_CASE,
    )

internal fun permanentGrants(commands: List<String>): Set<String> =
    commands
        .mapNotNull { command ->
          val match = permanent.matchEntire(command.trim()) ?: return@mapNotNull null
          val (_, operation, key, tail) = match.groupValues
          when {
            operation.startsWith("parent", true) -> "group.$key"
            tail.substringBefore(' ').equals("false", true) -> null
            else -> key
          }
        }
        .toSet()

// Detect the single buyer credit in both bundled and previously installed pointshop.yml files.
private val yenGrant = Regex("""(?i:eco\s+give)\s+%player%\s+([1-9][0-9]*)""")

internal class PointOrder(
    private val category: String,
    val item: PointShopItem,
) {
  val grants = permanentGrants(item.commands)
  val needsConfirmation
    get() = grants.isNotEmpty()

  private var consumed = false

  // The bundled products include supporting permissions (e.g. survival) shared by other ranks.
  // Owning the principal permission alone also makes the corresponding product redundant.
  fun owned(has: (String) -> Boolean): Boolean =
      needsConfirmation &&
          (grants.all(has) ||
              grants.any {
                it in
                    setOf("essentials.gamemode.creative", "painttools.command.painttools.canvas") &&
                    has(it)
              })

  fun submit(
      confirmed: Boolean,
      trades: ShopTrades,
      player: UUID,
      valid: () -> Boolean,
      has: (String) -> Boolean,
      close: () -> Unit,
      dispatch: (String) -> Boolean,
      success: (Long) -> Unit,
      refresh: () -> Unit,
  ) {
    if (consumed) return
    consumed = true
    if (needsConfirmation && !confirmed) return

    fun checkOrder() =
        when {
          item.commands.isEmpty() -> "&c商品の処理が設定されていません。"
          !valid() -> "&c購入条件が変わったため取り消しました。"
          owned(has) -> "&cすでに所持しているため購入できません。"
          else -> null
        }
    val yen =
        item.commands
            .singleOrNull()
            ?.takeIf { item.cost > 0 }
            ?.let { yenGrant.matchEntire(it.trim()) }
            ?.groupValues
            ?.get(1)
            ?.toLongOrNull()
    val product = "$category/${item.key}" + (yen?.let { " exchange=yen:+$it" } ?: "")
    trades.purchase(
        player,
        product,
        Currency.POINTS,
        item.cost,
        check = ::checkOrder,
        deliver = {
          if (item.closeOnPurchase) {
            close()
            tick()
          }
          if (checkOrder() != null) return@purchase Delivery.NONE
          if (yen != null) return@purchase creditYen(yen, valid)
          var completed = 0
          val failed =
              dispatchPointShopCommands(item.commands) { command ->
                val ok =
                    try {
                      valid() && dispatch(command)
                    } catch (error: Exception) {
                      record("COMMAND_UNKNOWN command=${completed + 1} completed=$completed")
                      throw error
                    }
                if (ok) {
                  completed++
                  record("DISPATCHED completed=$completed/${item.commands.size}")
                }
                ok
              }
          if (failed != null) {
            record("STOP command=${failed + 1} completed=$failed")
            return@purchase if (failed == 0) Delivery.NONE else Delivery.PARTIAL
          }
          if (needsConfirmation) {
            // A successful dispatch can precede the LuckPerms cache update.
            repeat(20) {
              if (!valid()) return@purchase Delivery.UNKNOWN
              if (grants.all(has)) return@purchase Delivery.DONE
              tick(5)
            }
            return@purchase Delivery.UNKNOWN
          }
          Delivery.DONE
        },
        success = success,
        refresh = refresh,
    )
  }
}
