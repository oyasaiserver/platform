package icu.oyasai.games.roulette.gui;

import icu.oyasai.games.roulette.model.RouletteMode;
import icu.oyasai.games.roulette.model.RouletteSession;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

import static icu.oyasai.games.roulette.gui.RouletteGui.INVENTORY_SIZE;
import static icu.oyasai.games.roulette.gui.RouletteGui.SLOT_CANCEL;
import static icu.oyasai.games.roulette.gui.RouletteGui.SLOT_START;
import static icu.oyasai.games.roulette.gui.RouletteGui.SLOT_STATUS;
import static icu.oyasai.games.roulette.gui.RouletteItems.boldLine;
import static icu.oyasai.games.roulette.gui.RouletteItems.createBarrierButton;
import static icu.oyasai.games.roulette.gui.RouletteItems.createFillerItem;
import static icu.oyasai.games.roulette.gui.RouletteItems.line;
import static icu.oyasai.games.roulette.gui.RouletteSlots.getResultSlot;

final class RouletteResults {
    private RouletteResults() {}

    static void renderRolling(Inventory inv, RouletteSession session) {
        if (inv.getHolder() instanceof RouletteGuiHolder holder) {
            holder.setState(RouletteGuiHolder.State.ROLLING);
        }

        ItemStack filler = createFillerItem();
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            inv.setItem(i, filler);
        }

        int count = session.getTotalCount();
        for (int i = 0; i < count; i++) {
            int slot = getResultSlot(count, i);
            inv.setItem(slot, createRollingSlotItem(i + 1));
        }

        // 下段中央に「抽選中...」ステータス
        ItemStack statusItem = new ItemStack(Material.CLOCK);
        ItemMeta meta = statusItem.getItemMeta();
        if (meta != null) {
            meta.displayName(boldLine("抽選中...", NamedTextColor.GOLD));
            List<Component> lore = new ArrayList<>();
            lore.add(line("アイテムを1つずつ抽選しています！", NamedTextColor.YELLOW));
            meta.lore(lore);
            statusItem.setItemMeta(meta);
        }
        inv.setItem(SLOT_STATUS, statusItem);

        // 左下に閉じるボタン（バリア）
        inv.setItem(SLOT_CANCEL, createBarrierButton(
                boldLine("閉じる", NamedTextColor.RED),
                List.of(line("画面を閉じても抽選は最後まで継続されます。", NamedTextColor.GRAY))
        ));
    }

    static void revealResult(Inventory inv, int roundIndex, int totalCount, Material material, RouletteMode source) {
        int slot = getResultSlot(totalCount, roundIndex);
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            Component displayName = Component.text((roundIndex + 1) + "回目の結果: ", NamedTextColor.GOLD, TextDecoration.BOLD)
                    .append(Component.translatable(material.translationKey(), NamedTextColor.GREEN, TextDecoration.BOLD))
                    .decoration(TextDecoration.ITALIC, false);
            meta.displayName(displayName);

            List<Component> lore = new ArrayList<>();
            if (source != null && source != RouletteMode.ALL) {
                lore.add(line("抽選元: " + source.getDisplayName(), NamedTextColor.YELLOW));
            }
            String englishName = formatEnglishName(material);
            lore.add(line("英語名: " + englishName, NamedTextColor.AQUA));
            lore.add(line("ID: " + material.getKey().asString(), NamedTextColor.DARK_GRAY));
            meta.lore(lore);

            item.setItemMeta(meta);
        }
        inv.setItem(slot, item);
    }

    static void renderFinished(Inventory inv, List<Material> results, List<RouletteMode> sources) {
        if (inv.getHolder() instanceof RouletteGuiHolder holder) {
            holder.setState(RouletteGuiHolder.State.FINISHED);
        }

        int count = results.size();
        for (int i = 0; i < count; i++) {
            revealResult(inv, i, count, results.get(i), sources.get(i));
        }

        // 下段中央に「抽選完了！」（ネザースター）
        ItemStack doneItem = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = doneItem.getItemMeta();
        if (meta != null) {
            meta.displayName(boldLine("★ 抽選完了！ ★", NamedTextColor.GREEN));
            List<Component> lore = new ArrayList<>();
            lore.add(line("すべてのブロックが決定しました！", NamedTextColor.YELLOW));
            lore.add(line("チャット欄のアイテム名クリックでIDコピーも可能です。", NamedTextColor.GRAY));
            meta.lore(lore);
            doneItem.setItemMeta(meta);
        }
        inv.setItem(SLOT_STATUS, doneItem);

        // 右下に「もう一度設定・抽選する」ボタン（レッドストーントーチ）
        ItemStack retryItem = new ItemStack(Material.REDSTONE_TORCH);
        ItemMeta retryMeta = retryItem.getItemMeta();
        if (retryMeta != null) {
            retryMeta.displayName(boldLine("↺ もう一度回す", NamedTextColor.GOLD));
            List<Component> lore = new ArrayList<>();
            lore.add(line("クリックすると設定画面に戻ります。", NamedTextColor.YELLOW));
            retryMeta.lore(lore);
            retryItem.setItemMeta(retryMeta);
        }
        inv.setItem(SLOT_START, retryItem);

        // 左下に閉じるボタン（バリア）
        inv.setItem(SLOT_CANCEL, createBarrierButton(
                boldLine("閉じる", NamedTextColor.RED),
                List.of(line("GUI画面を閉じます。", NamedTextColor.GRAY))
        ));
    }

    private static ItemStack createRollingSlotItem(int round) {
        ItemStack item = new ItemStack(Material.LIGHT_GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(line(round + "枠目: 抽選待機中...", NamedTextColor.GRAY));
            item.setItemMeta(meta);
        }
        return item;
    }

    static String formatEnglishName(Material material) {
        String[] words = material.name().split("_");
        StringBuilder sb = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) continue;
            sb.append(Character.toUpperCase(word.charAt(0)))
              .append(word.substring(1).toLowerCase())
              .append(" ");
        }
        return sb.toString().trim();
    }
}
