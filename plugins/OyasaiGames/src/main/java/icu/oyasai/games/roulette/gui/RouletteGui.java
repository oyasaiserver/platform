package icu.oyasai.games.roulette.gui;

import icu.oyasai.games.roulette.model.RouletteMode;
import icu.oyasai.games.roulette.model.RouletteSession;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * ルーレット設定GUIの画面構築とアイテム描画を行うクラスです。
 */
public class RouletteGui {
    public static final int INVENTORY_SIZE = RouletteSlots.INVENTORY_SIZE;

    // スロット配置の定数定義
    public static final int SLOT_MODE_ALL = RouletteSlots.SLOT_MODE_ALL;
    public static final int SLOT_MODE_FULL = RouletteSlots.SLOT_MODE_FULL;
    public static final int SLOT_MODE_NON_FULL = RouletteSlots.SLOT_MODE_NON_FULL;

    // 各モードの回数選択（クリックで増減）。全建築用は単独、フルブロックとそれ以外は分けて引くモード用
    public static final int SLOT_COUNT_ALL = RouletteSlots.SLOT_COUNT_ALL;
    public static final int SLOT_COUNT_FULL = RouletteSlots.SLOT_COUNT_FULL;
    public static final int SLOT_COUNT_NON_FULL = RouletteSlots.SLOT_COUNT_NON_FULL;

    public static final int SLOT_CANCEL = RouletteSlots.SLOT_CANCEL;
    public static final int SLOT_VISIBILITY = RouletteSlots.SLOT_VISIBILITY;
    public static final int SLOT_RECEIVE_CHAT = RouletteSlots.SLOT_RECEIVE_CHAT;
    public static final int SLOT_STATUS = RouletteSlots.SLOT_STATUS;
    public static final int SLOT_INFO = RouletteSlots.SLOT_INFO;
    public static final int SLOT_START = RouletteSlots.SLOT_START;

    /**
     * プレイヤーにルーレットGUIを開きます。
     */
    public static void open(Player player, RouletteSession session) {
        RouletteGuiHolder holder = new RouletteGuiHolder(session);
        Component title = Component.text("おやさいルーレット", NamedTextColor.DARK_GREEN, TextDecoration.BOLD);
        Inventory inv = Bukkit.createInventory(holder, INVENTORY_SIZE, title);
        holder.setInventory(inv);

        render(inv, player, session);
        player.openInventory(inv);
    }

    /**
     * 現在のセッション状態に合わせてGUI内のアイテムを描画・更新します。
     */
    public static void render(Inventory inv, RouletteSession session) {
        Player player = Bukkit.getPlayer(session.getPlayerUuid());
        render(inv, player, session);
    }

    /**
     * プレイヤーおよび現在のセッション状態に合わせてGUI内のアイテムを描画・更新します。
     */
    public static void render(Inventory inv, Player player, RouletteSession session) {
        RouletteSelection.render(inv, player, session);
    }

    /**
     * 指定された抽選回数と枠番号に対応するインベントリのスロット番号を返します。
     */
    public static int getResultSlot(int totalCount, int roundIndex) {
        return RouletteSlots.getResultSlot(totalCount, roundIndex);
    }

    /**
     * スタートボタンが押された直後の「抽選中画面」を描画します。
     */
    public static void renderRolling(Inventory inv, RouletteSession session) {
        RouletteResults.renderRolling(inv, session);
    }

    /**
     * 各回の抽選結果が出たときに、該当スロットのアイテムを本物のブロックに差し替えます。
     * エンチャントの輝きは付与せず、本来のブロックテクスチャを鮮明に表示します。
     */
    public static void revealResult(Inventory inv, int roundIndex, int totalCount, Material material, RouletteMode source) {
        RouletteResults.revealResult(inv, roundIndex, totalCount, material, source);
    }

    /**
     * 全回の抽選が完了した画面を描画します。
     */
    public static void renderFinished(Inventory inv, List<Material> results, List<RouletteMode> sources) {
        RouletteResults.renderFinished(inv, results, sources);
    }

    public static ItemStack createReceiveChatItem(boolean isReceive) {
        return RouletteControls.createReceiveChatItem(isReceive);
    }

    public static ItemStack createFillerItem() {
        return RouletteItems.createFillerItem();
    }

    public static ItemStack createBarrierButton(Component name, List<Component> lore) {
        return RouletteItems.createBarrierButton(name, lore);
    }

    public static String formatEnglishName(Material material) {
        return RouletteResults.formatEnglishName(material);
    }
}
