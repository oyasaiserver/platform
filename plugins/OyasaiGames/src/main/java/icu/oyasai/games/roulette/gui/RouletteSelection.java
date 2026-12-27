package icu.oyasai.games.roulette.gui;

import icu.oyasai.games.roulette.model.RouletteMode;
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
import static icu.oyasai.games.roulette.gui.RouletteItems.line;
import static icu.oyasai.games.roulette.gui.RouletteItems.setGlow;

final class RouletteSelection {
    private RouletteSelection() {}

    static ItemStack createModeItem(RouletteMode mode, boolean isSelected, boolean hasSpecialAccess) {
        ItemStack item = new ItemStack(mode.getIconMaterial());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            NamedTextColor titleColor = isSelected ? NamedTextColor.GREEN : NamedTextColor.WHITE;
            TextDecoration bold = TextDecoration.BOLD;
            String prefix = isSelected ? "✔ 【選択中】" : "";
            meta.displayName(Component.text(prefix + mode.getDisplayName(), titleColor, bold).decoration(TextDecoration.ITALIC, false));

            List<Component> lore = new ArrayList<>();
            lore.add(line(mode.getDescription(), NamedTextColor.GRAY));
            lore.add(Component.empty());

            // 匠特典 / ロック中の表示
            if (hasSpecialAccess) {
                lore.add(line("✨ 匠特典: コマンドブロック等の特殊アイテム解放中！", NamedTextColor.GOLD));
            } else {
                lore.add(line("🔒 匠限定ブロック（コマブロ等）: ロック中", NamedTextColor.DARK_GRAY));
            }

            if (isSelected) {
                setGlow(meta, true);
            } else {
                lore.add(Component.empty());
                lore.add(line("▶ クリックして選択", NamedTextColor.YELLOW));
                setGlow(meta, false);
            }

            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * 各モードの回数ボタンです。
     * 左クリックで1回増え（上限の次は0に戻る）、右クリックで1回減ります。重なり数は回数と同じです。
     * 1個のアイテムには数字が表示されないため、0回のときだけ紙にして、ウサギの足（1回以上）と見分けられるようにします。
     */
    static ItemStack createCountItem(RouletteMode mode, int count, RouletteSession session) {
        Material icon = count > 0 ? Material.RABBIT_FOOT : Material.PAPER;
        ItemStack item = new ItemStack(icon, Math.max(1, count));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            NamedTextColor color = count > 0 ? NamedTextColor.GREEN : NamedTextColor.GRAY;
            meta.displayName(Component.text(mode.getDisplayName() + "： " + count + " 回", color, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));

            List<Component> lore = new ArrayList<>();
            if (mode != RouletteMode.ALL) {
                lore.add(line("合計: " + session.getTotalCount() + " / " + RouletteSession.MAX_TOTAL_COUNT + " 回", NamedTextColor.GRAY));
                lore.add(line("フルブロックと装飾で合計" + RouletteSession.MAX_TOTAL_COUNT + "個まで", NamedTextColor.GRAY));
                lore.add(Component.empty());
            }
            lore.add(line("▶ 左クリック: 1回増やす", NamedTextColor.YELLOW));
            lore.add(line("▶ 右クリック: 1回減らす", NamedTextColor.YELLOW));

            if (count > 0) {
                setGlow(meta, true);
            } else {
                setGlow(meta, false);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * 今のモードでは使えないボタンの表示です。
     */
    static ItemStack createDisabledItem(String hint) {
        ItemStack item = new ItemStack(Material.GRAY_DYE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(boldLine("今は使えません", NamedTextColor.DARK_GRAY));
            meta.lore(List.of(line(hint, NamedTextColor.GRAY)));
            item.setItemMeta(meta);
        }
        return item;
    }
}
