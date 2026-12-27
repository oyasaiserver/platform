package icu.oyasai.games.roulette.gui;

import icu.oyasai.games.roulette.model.RouletteMode;
import icu.oyasai.games.roulette.model.RouletteSession;
import icu.oyasai.games.roulette.service.RouletteManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;

import static icu.oyasai.games.roulette.gui.RouletteControls.createCancelButton;
import static icu.oyasai.games.roulette.gui.RouletteControls.createInfoItem;
import static icu.oyasai.games.roulette.gui.RouletteControls.createStartButton;
import static icu.oyasai.games.roulette.gui.RouletteControls.createVisibilityButton;
import static icu.oyasai.games.roulette.gui.RouletteSelection.createCountItem;
import static icu.oyasai.games.roulette.gui.RouletteSelection.createDisabledItem;
import static icu.oyasai.games.roulette.gui.RouletteSelection.createModeItem;

/**
 * ルーレット設定GUIの画面構築とアイテム描画を行うクラスです。
 */
public class RouletteGui {
    public static final int INVENTORY_SIZE = 36;

    // スロット配置の定数定義
    public static final int SLOT_MODE_ALL = 10;
    public static final int SLOT_MODE_FULL = 13;
    public static final int SLOT_MODE_NON_FULL = 14;

    // 各モードの回数選択（クリックで増減）。全建築用は単独、フルブロックとそれ以外は分けて引くモード用
    public static final int SLOT_COUNT_ALL = 19;
    public static final int SLOT_COUNT_FULL = 22;
    public static final int SLOT_COUNT_NON_FULL = 23;

    public static final int SLOT_CANCEL = 27;
    public static final int SLOT_VISIBILITY = 29;
    public static final int SLOT_RECEIVE_CHAT = 30;
    public static final int SLOT_STATUS = 31;
    public static final int SLOT_INFO = 34;
    public static final int SLOT_START = 35;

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
        if (inv.getHolder() instanceof RouletteGuiHolder holder) {
            holder.setState(RouletteGuiHolder.State.SELECTING);
        }

        // 1. 背景の装飾（灰色の板ガラス）
        ItemStack filler = createFillerItem();
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            inv.setItem(i, filler);
        }

        boolean hasSpecial = session.hasSpecialAccess();
        boolean split = session.isSplitMode();

        // 2. モード選択ボタン（表示順厳守：全建築用 ➜ フルブロック ➜ それ以外）
        //    フルブロックとそれ以外は「分けて引くモード」の間、両方とも選択中として表示する
        inv.setItem(SLOT_MODE_ALL, createModeItem(RouletteMode.ALL, !split, hasSpecial));
        inv.setItem(SLOT_MODE_FULL, createModeItem(RouletteMode.FULL_BLOCK, split, hasSpecial));
        inv.setItem(SLOT_MODE_NON_FULL, createModeItem(RouletteMode.NON_FULL_BLOCK, split, hasSpecial));

        // 3. 回数ボタン。選んでいないモード側のボタンは押せない
        inv.setItem(SLOT_COUNT_ALL, split
                ? createDisabledItem("全建築用アイテムを選ぶと使えます")
                : createCountItem(RouletteMode.ALL, session.getSelectedCount(), session));
        inv.setItem(SLOT_COUNT_FULL, split
                ? createCountItem(RouletteMode.FULL_BLOCK, session.getFullBlockCount(), session)
                : createDisabledItem("フルブロックを選ぶと使えます"));
        inv.setItem(SLOT_COUNT_NON_FULL, split
                ? createCountItem(RouletteMode.NON_FULL_BLOCK, session.getNonFullBlockCount(), session)
                : createDisabledItem("装飾を選ぶと使えます"));

        // 他人の結果受信設定の取得
        boolean isReceiveChat = true;
        if (player != null && icu.oyasai.games.OyasaiGamesPlugin.getInstance() != null) {
            RouletteManager rm = icu.oyasai.games.OyasaiGamesPlugin.getInstance().getRouletteManager();
            if (rm != null) {
                isReceiveChat = rm.isChatReceiveEnabled(player);
            }
        }

        // 5. 下段操作ボタン
        inv.setItem(SLOT_CANCEL, createCancelButton());
        inv.setItem(SLOT_VISIBILITY, createVisibilityButton(session.isBroadcastToAll()));
        inv.setItem(SLOT_RECEIVE_CHAT, createReceiveChatItem(isReceiveChat));
        inv.setItem(SLOT_INFO, createInfoItem(session, isReceiveChat));
        inv.setItem(SLOT_START, createStartButton());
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
