package icu.oyasai.games.dice

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder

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

  /** 1段目の多面体ダイスと、2段目のコイントス */
  private val MODE_SLOTS =
      listOf(
          SLOT_D4 to DiceMode.D4,
          SLOT_1D6 to DiceMode.ONE_D6,
          SLOT_D8 to DiceMode.D8,
          SLOT_D10 to DiceMode.D10,
          SLOT_D12 to DiceMode.D12,
          SLOT_D20 to DiceMode.D20,
          SLOT_D100 to DiceMode.D100,
          SLOT_D2 to DiceMode.D2,
      )

  /** 投げる個数の1個から10個まで、順番どおり */
  private val COUNT_SLOTS =
      listOf(
          SLOT_COUNT_1,
          SLOT_COUNT_2,
          SLOT_COUNT_3,
          SLOT_COUNT_4,
          SLOT_COUNT_5,
          SLOT_COUNT_6,
          SLOT_COUNT_7,
          SLOT_COUNT_8,
          SLOT_COUNT_9,
          SLOT_COUNT_10,
      )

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
    val filler = createFiller()
    for (i in 0 until INVENTORY_SIZE) {
      inv.setItem(i, filler)
    }

    for ((slot, mode) in MODE_SLOTS) {
      inv.setItem(slot, createOptionItem(mode, currentMode.maxEyes == mode.maxEyes))
    }
    COUNT_SLOTS.forEachIndexed { index, slot ->
      inv.setItem(slot, createCountItem(index + 1, currentMode.diceCount == index + 1))
    }

    // 5段目 (一番下の段): キャンセル, 投擲時公開設定, 他人結果受信設定, 現在の設定情報
    val isReceiveChat = diceManager.isChatReceiveEnabled(player)
    inv.setItem(SLOT_CLOSE, createCancelButton())
    inv.setItem(SLOT_BROADCAST, createBroadcastItem(isBroadcast))
    inv.setItem(SLOT_RECEIVE_CHAT, createReceiveChatItem(isReceiveChat))
    inv.setItem(SLOT_STATUS, createStatusItem(player, currentMode, isBroadcast, isReceiveChat))

    player.openInventory(inv)
  }
}
