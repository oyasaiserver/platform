package icu.oyasai.games.roulette.gui;

import icu.oyasai.games.roulette.model.RouletteSession;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

import static icu.oyasai.games.roulette.gui.RouletteItems.boldLine;
import static icu.oyasai.games.roulette.gui.RouletteItems.createBarrierButton;
import static icu.oyasai.games.roulette.gui.RouletteItems.line;
import static icu.oyasai.games.roulette.gui.RouletteItems.setGlow;

final class RouletteControls {
    private RouletteControls() {}

    static ItemStack createInfoItem(RouletteSession session, boolean isReceiveChat) {
        ItemStack item = new ItemStack(Material.BOOK);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(boldLine("現在の設定内容", NamedTextColor.GOLD));

            List<Component> lore = new ArrayList<>();
            if (session.isSplitMode()) {
                lore.add(Component.text("・対象モード：", NamedTextColor.GRAY)
                        .append(Component.text("フルブロック／装飾を分けて抽選", NamedTextColor.YELLOW, TextDecoration.BOLD))
                        .decoration(TextDecoration.ITALIC, false));
                lore.add(Component.text("・フルブロック　：", NamedTextColor.GRAY)
                        .append(Component.text(session.getFullBlockCount() + " 回", NamedTextColor.AQUA, TextDecoration.BOLD))
                        .decoration(TextDecoration.ITALIC, false));
                lore.add(Component.text("・装飾　　　　　：", NamedTextColor.GRAY)
                        .append(Component.text(session.getNonFullBlockCount() + " 回", NamedTextColor.AQUA, TextDecoration.BOLD))
                        .decoration(TextDecoration.ITALIC, false));
                lore.add(Component.text("・合計　　　　　：", NamedTextColor.GRAY)
                        .append(Component.text(session.getTotalCount() + " 回", NamedTextColor.AQUA, TextDecoration.BOLD))
                        .decoration(TextDecoration.ITALIC, false));
            } else {
                lore.add(Component.text("・対象モード：", NamedTextColor.GRAY)
                        .append(Component.text(session.getSelectedMode().getDisplayName(), NamedTextColor.YELLOW, TextDecoration.BOLD))
                        .decoration(TextDecoration.ITALIC, false));
                lore.add(Component.text("・抽選回数　：", NamedTextColor.GRAY)
                        .append(Component.text(session.getTotalCount() + " 回", NamedTextColor.AQUA, TextDecoration.BOLD))
                        .decoration(TextDecoration.ITALIC, false));
            }
            lore.add(Component.text("・公開設定　：", NamedTextColor.GRAY)
                    .append(Component.text(session.isBroadcastToAll() ? "全体公開" : "自分のみ（非公開）", session.isBroadcastToAll() ? NamedTextColor.GREEN : NamedTextColor.AQUA, TextDecoration.BOLD))
                    .decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("・他人の結果受信：", NamedTextColor.GRAY)
                    .append(Component.text(isReceiveChat ? "受信する (ON)" : "非表示 (OFF)", isReceiveChat ? NamedTextColor.GREEN : NamedTextColor.RED, TextDecoration.BOLD))
                    .decoration(TextDecoration.ITALIC, false));

            // 匠特典 / ロック中ステータス
            if (session.hasSpecialAccess()) {
                lore.add(Component.text("・特殊ブロック：", NamedTextColor.GRAY)
                        .append(Component.text("✨ 匠特典: コマンドブロック等の特殊アイテム解放中！", NamedTextColor.YELLOW, TextDecoration.BOLD))
                        .decoration(TextDecoration.ITALIC, false));
            } else {
                lore.add(Component.text("・特殊ブロック：", NamedTextColor.GRAY)
                        .append(Component.text("🔒 匠限定ブロック: ロック中", NamedTextColor.RED))
                        .decoration(TextDecoration.ITALIC, false));
            }

            lore.add(Component.empty());
            lore.add(line("右下のトーチをクリックすると抽選を開始します！", NamedTextColor.YELLOW));

            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    static ItemStack createReceiveChatItem(boolean isReceive) {
        ItemStack item = new ItemStack(Material.BELL);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (isReceive) {
                Component name = boldLine("🔔 他人の結果受信: 【ON】", NamedTextColor.GREEN);
                meta.displayName(name);
                List<Component> lore = new ArrayList<>();
                lore.add(line("他プレイヤーのルーレット結果を", NamedTextColor.GRAY));
                lore.add(line("チャットで受信します。", NamedTextColor.GRAY));
                lore.add(Component.empty());
                lore.add(line("現在の設定: ", NamedTextColor.GRAY)
                        .append(boldLine("受信する (ON)", NamedTextColor.GREEN)));
                lore.add(line("▶ クリックして「受信OFF (非表示)」に切り替え", NamedTextColor.YELLOW));
                lore.add(Component.empty());
                lore.add(line("※自分が回したルーレットの結果は常に表示されます", NamedTextColor.DARK_GRAY));
                meta.lore(lore);
                setGlow(meta, true);
            } else {
                Component name = boldLine("🔕 他人の結果受信: 【OFF】", NamedTextColor.RED);
                meta.displayName(name);
                List<Component> lore = new ArrayList<>();
                lore.add(line("他プレイヤーのルーレット結果を", NamedTextColor.GRAY));
                lore.add(line("チャットに流さないようにミュートします。", NamedTextColor.GRAY));
                lore.add(Component.empty());
                lore.add(line("現在の設定: ", NamedTextColor.GRAY)
                        .append(boldLine("非表示 (OFF)", NamedTextColor.RED)));
                lore.add(line("▶ クリックして「受信ON (表示)」に切り替え", NamedTextColor.YELLOW));
                lore.add(Component.empty());
                lore.add(line("※自分が回したルーレットの結果は常に表示されます", NamedTextColor.DARK_GRAY));
                meta.lore(lore);
                setGlow(meta, false);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            item.setItemMeta(meta);
        }
        return item;
    }

    static ItemStack createCancelButton() {
        return createBarrierButton(
                boldLine("キャンセル / 閉じる", NamedTextColor.RED),
                List.of(line("何も抽選せずにGUIを閉じます。", NamedTextColor.GRAY))
        );
    }

    static ItemStack createVisibilityButton(boolean isBroadcastToAll) {
        Material mat = isBroadcastToAll ? Material.ENDER_EYE : Material.ENDER_PEARL;
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (isBroadcastToAll) {
                meta.displayName(boldLine("公開設定: 【全体公開】", NamedTextColor.GREEN));
                List<Component> lore = new ArrayList<>();
                lore.add(line("抽選結果をサーバー全員のチャットに流します。", NamedTextColor.YELLOW));
                lore.add(Component.empty());
                lore.add(line("▶ クリックで「自分のみ（非公開）」に切り替え", NamedTextColor.AQUA));
                meta.lore(lore);
                setGlow(meta, true);
            } else {
                meta.displayName(boldLine("公開設定: 【自分のみ（非公開）】", NamedTextColor.AQUA));
                List<Component> lore = new ArrayList<>();
                lore.add(line("抽選結果はあなたにだけ表示されます。", NamedTextColor.YELLOW));
                lore.add(Component.empty());
                lore.add(line("▶ クリックで「全体公開」に切り替え", NamedTextColor.GREEN));
                meta.lore(lore);
                setGlow(meta, false);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            item.setItemMeta(meta);
        }
        return item;
    }

    static ItemStack createStartButton() {
        ItemStack item = new ItemStack(Material.REDSTONE_TORCH);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(boldLine("▶ ルーレットを回す！", NamedTextColor.GREEN));

            List<Component> lore = new ArrayList<>();
            lore.add(line("設定した内容で抽選を開始します。", NamedTextColor.GRAY));
            lore.add(Component.empty());
            lore.add(line("※画面を開いたまま当選ブロックが表示されます", NamedTextColor.YELLOW));

            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }
}
