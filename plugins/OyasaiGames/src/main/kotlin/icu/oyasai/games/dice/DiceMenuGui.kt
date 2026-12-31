package icu.oyasai.games.dice

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack

class DiceMenuHolder : InventoryHolder {
  private var inv: Inventory? = null

  override fun getInventory(): Inventory {
    return inv ?: error("Inventory is not set")
  }

  fun setInventory(inventory: Inventory) {
    this.inv = inventory
  }
}

object DiceMenuGui {
  const val INVENTORY_SIZE = 45

  // 1段目: 多面体ダイス 7種 (D4, D6, D8, D10, D12, D20, D100)
  const val SLOT_D4 = 1
  const val SLOT_1D6 = 2
  const val SLOT_D8 = 3
  const val SLOT_D10 = 4
  const val SLOT_D12 = 5
  const val SLOT_D20 = 6
  const val SLOT_D100 = 7

  // 2段目: コイントス (中央配置)
  const val SLOT_D2 = 13

  // 3段目: 投げる個数 (1〜5個)
  const val SLOT_COUNT_1 = 20
  const val SLOT_COUNT_2 = 21
  const val SLOT_COUNT_3 = 22
  const val SLOT_COUNT_4 = 23
  const val SLOT_COUNT_5 = 24

  // 4段目: 投げる個数 (6〜10個)
  const val SLOT_COUNT_6 = 29
  const val SLOT_COUNT_7 = 30
  const val SLOT_COUNT_8 = 31
  const val SLOT_COUNT_9 = 32
  const val SLOT_COUNT_10 = 33

  // 5段目 (一番下の段): キャンセル (一番左下), チャット通知, 他人結果受信設定(ベル), 現在の設定情報(本)
  const val SLOT_CLOSE = 36
  const val SLOT_BROADCAST = 38
  const val SLOT_RECEIVE_CHAT = 39
  const val SLOT_STATUS = 43

  fun open(
      player: Player,
      currentMode: DiceMode,
      isBroadcast: Boolean,
      diceItem: DiceItem,
      diceManager: DiceManager,
  ) {
    val holder = DiceMenuHolder()
    val title = Component.text("🎲 ダイス設定・モード変更", NamedTextColor.DARK_AQUA, TextDecoration.BOLD)
    val inv = Bukkit.createInventory(holder, INVENTORY_SIZE, title)
    holder.setInventory(inv)

    // 背景ガラス
    val filler = ItemStack(Material.GRAY_STAINED_GLASS_PANE)
    val fillerMeta = filler.itemMeta
    if (fillerMeta != null) {
      fillerMeta.displayName(Component.empty())
      filler.setItemMeta(fillerMeta)
    }
    for (i in 0 until INVENTORY_SIZE) {
      inv.setItem(i, filler)
    }

    // 1段目: 7種の多面体ダイス (D4, D6, D8, D10, D12, D20, D100)
    inv.setItem(
        SLOT_D4,
        createOptionItem(DiceMode.D4, currentMode.maxEyes == 4, DiceMode.D4.material),
    )
    inv.setItem(
        SLOT_1D6,
        createOptionItem(
            DiceMode.ONE_D6,
            currentMode.maxEyes == 6,
            DiceMode.ONE_D6.material,
        ),
    )
    inv.setItem(
        SLOT_D8,
        createOptionItem(DiceMode.D8, currentMode.maxEyes == 8, DiceMode.D8.material),
    )
    inv.setItem(
        SLOT_D10,
        createOptionItem(DiceMode.D10, currentMode.maxEyes == 10, DiceMode.D10.material),
    )
    inv.setItem(
        SLOT_D12,
        createOptionItem(DiceMode.D12, currentMode.maxEyes == 12, DiceMode.D12.material),
    )
    inv.setItem(
        SLOT_D20,
        createOptionItem(DiceMode.D20, currentMode.maxEyes == 20, DiceMode.D20.material),
    )
    inv.setItem(
        SLOT_D100,
        createOptionItem(DiceMode.D100, currentMode.maxEyes == 100, DiceMode.D100.material),
    )

    // 2段目: コイントス (中央配置)
    inv.setItem(
        SLOT_D2,
        createOptionItem(DiceMode.D2, currentMode.maxEyes == 2, DiceMode.D2.material),
    )

    // 3段目: 投げる個数選択 (1〜5個)
    inv.setItem(SLOT_COUNT_1, createCountItem(1, currentMode.diceCount == 1))
    inv.setItem(SLOT_COUNT_2, createCountItem(2, currentMode.diceCount == 2))
    inv.setItem(SLOT_COUNT_3, createCountItem(3, currentMode.diceCount == 3))
    inv.setItem(SLOT_COUNT_4, createCountItem(4, currentMode.diceCount == 4))
    inv.setItem(SLOT_COUNT_5, createCountItem(5, currentMode.diceCount == 5))

    // 4段目: 投げる個数選択 (6〜10個)
    inv.setItem(SLOT_COUNT_6, createCountItem(6, currentMode.diceCount == 6))
    inv.setItem(SLOT_COUNT_7, createCountItem(7, currentMode.diceCount == 7))
    inv.setItem(SLOT_COUNT_8, createCountItem(8, currentMode.diceCount == 8))
    inv.setItem(SLOT_COUNT_9, createCountItem(9, currentMode.diceCount == 9))
    inv.setItem(SLOT_COUNT_10, createCountItem(10, currentMode.diceCount == 10))

    // 5段目 (一番下の段): キャンセル, 投擲時公開設定, 他人結果受信設定, 現在の設定情報
    val isReceiveChat = diceManager.isChatReceiveEnabled(player)
    inv.setItem(SLOT_CLOSE, createCancelButton())
    inv.setItem(SLOT_BROADCAST, createBroadcastItem(isBroadcast))
    inv.setItem(SLOT_RECEIVE_CHAT, createReceiveChatItem(isReceiveChat))
    inv.setItem(SLOT_STATUS, createStatusItem(player, currentMode, isBroadcast, isReceiveChat))

    player.openInventory(inv)
  }
}
