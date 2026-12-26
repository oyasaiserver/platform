package icu.oyasai.games.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * /games コマンドで開く「おやさいゲームズ」メインハブメニューです。
 */
public class GamesHubGui {
    public static final int INVENTORY_SIZE = 27;

    public static final int SLOT_ABOUT = 4;
    public static final int SLOT_TIMER = 9;
    public static final int SLOT_ROULETTE = 11;
    public static final int SLOT_DICE = 13;
    public static final int SLOT_HEADHUNT = 15;
    public static final int SLOT_BEDWARS = 17;
    public static final int SLOT_BAR = 20;
    public static final int SLOT_CLOSE = 22;

    public static void open(Player player, boolean barEnabled) {
        GamesHubHolder holder = new GamesHubHolder();
        Component title = Component.text("🥬 おやさいゲームズ", NamedTextColor.DARK_GREEN, TextDecoration.BOLD);
        Inventory inv = Bukkit.createInventory(holder, INVENTORY_SIZE, title);
        holder.setInventory(inv);

        render(inv, barEnabled);
        player.openInventory(inv);
    }

    public static void render(Inventory inv, boolean barEnabled) {
        // 背景の装飾ガラス
        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta fillerMeta = filler.getItemMeta();
        if (fillerMeta != null) {
            fillerMeta.displayName(Component.empty());
            filler.setItemMeta(fillerMeta);
        }
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            inv.setItem(i, filler);
        }

        // スロット 4: おやさいゲームズについて
        ItemStack aboutItem = new ItemStack(Material.BOOK);
        ItemMeta aMeta = aboutItem.getItemMeta();
        if (aMeta != null) {
            aMeta.displayName(Component.text("📖 おやさいゲームズとは？", NamedTextColor.AQUA, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            lore.add(Component.text("おやさい鯖のみんなで作るミニゲーム統合ハブです。", NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.empty());
            lore.add(Component.text("「こんなゲームが欲しい！」「一緒に遊びたい！」", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("という声から生まれたミニゲームがここに集まります。", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            aMeta.lore(lore);
            aboutItem.setItemMeta(aMeta);
        }
        inv.setItem(SLOT_ABOUT, aboutItem);

        // スロット 11: ルーレット
        ItemStack rouletteItem = new ItemStack(Material.TARGET);
        ItemMeta rMeta = rouletteItem.getItemMeta();
        if (rMeta != null) {
            rMeta.displayName(Component.text("🎯 建築アイテムルーレット", NamedTextColor.GOLD, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            lore.add(Component.text("建築に使うブロックをランダムに抽選します！", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.empty());
            lore.add(Component.text("・全建築アイテム / フルブロック / 装飾ブロック", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("・1回 / 3回 / 5回 抽選対応", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("・全体公開 / 自分のみ（非公開）切替可能", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.empty());
            lore.add(Component.text("▶ クリックしてルーレットを開く！", NamedTextColor.GREEN, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
            rMeta.lore(lore);
            rMeta.addEnchant(Enchantment.UNBREAKING, 1, true);
            rMeta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);
            rouletteItem.setItemMeta(rMeta);
        }
        inv.setItem(SLOT_ROULETTE, rouletteItem);

        // スロット 13: おやさいサイコロ
        ItemStack diceItem = new ItemStack(Material.LODESTONE);
        ItemMeta dMeta = diceItem.getItemMeta();
        if (dMeta != null) {
            Component name = Component.text("🎲 おやさいサイコロ", NamedTextColor.GOLD, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false);
            dMeta.customName(name);
            dMeta.displayName(name);
            List<Component> lore = new ArrayList<>();
            lore.add(Component.text("投げて遊べる本格サイコロ！", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.empty());
            lore.add(Component.text("・右クリック長押しで投擲パワーをチャージ！", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("・ブロックに当たってリアルにバウンド＆転がる！", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("・D2/D4/D6/D8/D10/D12/D20/D100 多面体対応！", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("・全体公開 / 自分のみ（非公開）切替可能", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.empty());
            lore.add(Component.text("▶ クリックしてサイコロを入手！", NamedTextColor.GREEN, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
            dMeta.lore(lore);
            dMeta.addEnchant(Enchantment.UNBREAKING, 1, true);
            dMeta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);
            diceItem.setItemMeta(dMeta);
        }
        inv.setItem(SLOT_DICE, diceItem);

        // スロット 15: HeadHunt
        ItemStack headHuntItem = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta cMeta = headHuntItem.getItemMeta();
        if (cMeta != null) {
            cMeta.displayName(Component.text("HeadHunt", NamedTextColor.GOLD, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            lore.add(Component.text("頭ブロックの宝探しミニゲーム", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.empty());
            lore.add(Component.text("▶ クリックしてヘルプを表示", NamedTextColor.GREEN).decoration(TextDecoration.ITALIC, false));
            cMeta.lore(lore);
            headHuntItem.setItemMeta(cMeta);
        }
        inv.setItem(SLOT_HEADHUNT, headHuntItem);

        ItemStack bedwarsItem = new ItemStack(Material.RED_BED);
        bedwarsItem.editMeta(meta -> meta.displayName(Component.text("BedWars", NamedTextColor.GOLD)));
        inv.setItem(SLOT_BEDWARS, bedwarsItem);

        // スロット 9: おやさいタイマー
        ItemStack timerItem = new ItemStack(Material.CLOCK);
        ItemMeta tMeta = timerItem.getItemMeta();
        if (tMeta != null) {
            tMeta.displayName(Component.text("⏱ おやさいタイマー", NamedTextColor.GOLD, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            lore.add(Component.text("色で残り時間が分かるタイマー", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.empty());
            lore.add(Component.text("・自分専用、またはグループで共有", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.text("・ポモドーロ、ワールド設置にも対応", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
            lore.add(Component.empty());
            lore.add(Component.text("▶ クリックしてタイマーを開く！", NamedTextColor.GREEN, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
            tMeta.lore(lore);
            timerItem.setItemMeta(tMeta);
        }
        inv.setItem(SLOT_TIMER, timerItem);

        // スロット 20: マジカルドリンク（無効なサーバーでは出さない）
        if (barEnabled) {
            ItemStack barItem = new ItemStack(Material.HONEY_BOTTLE);
            barItem.editMeta(meta -> {
                meta.displayName(Component.text("🍹 マジカルドリンク", NamedTextColor.GOLD, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
                meta.lore(List.of(
                        Component.text("飲むと光ったり、ふらついたりする不思議なお酒", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false),
                        Component.empty(),
                        Component.text("・右クリックで飲む、しゃがみ＋右クリックで投げる", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                        Component.text("・飲む前に /bar on（ログインするたびに off）", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                        Component.empty(),
                        Component.text("▶ クリックしてメニューを開く！", NamedTextColor.GREEN, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false)));
            });
            inv.setItem(SLOT_BAR, barItem);
        }

        // スロット 22: 閉じる
        ItemStack closeItem = new ItemStack(Material.BARRIER);
        ItemMeta closeMeta = closeItem.getItemMeta();
        if (closeMeta != null) {
            closeMeta.displayName(Component.text("閉じる", NamedTextColor.RED, TextDecoration.BOLD).decoration(TextDecoration.ITALIC, false));
            closeItem.setItemMeta(closeMeta);
        }
        inv.setItem(SLOT_CLOSE, closeItem);
    }
}
