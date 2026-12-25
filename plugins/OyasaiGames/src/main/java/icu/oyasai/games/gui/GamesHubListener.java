package icu.oyasai.games.gui;

import icu.oyasai.games.dice.DiceMode;
import icu.oyasai.games.dice.DiceModule;
import icu.oyasai.games.roulette.gui.RouletteGui;
import icu.oyasai.games.roulette.model.RouletteSession;
import icu.oyasai.games.roulette.service.RouletteManager;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

/**
 * おやさいゲームズ・ハブメニューのクリックイベントリスナーです。
 */
public class GamesHubListener implements Listener {
    private final RouletteManager rouletteManager;
    private final DiceModule diceModule;
    private final boolean timerEnabled;
    private final boolean barEnabled;

    public GamesHubListener(RouletteManager rouletteManager, DiceModule diceModule, boolean timerEnabled, boolean barEnabled) {
        this.rouletteManager = rouletteManager;
        this.diceModule = diceModule;
        this.timerEnabled = timerEnabled;
        this.barEnabled = barEnabled;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof GamesHubHolder)) {
            return;
        }

        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        if (event.getClickedInventory() != event.getView().getTopInventory()) {
            return;
        }

        int slot = event.getSlot();

        switch (slot) {
            case GamesHubGui.SLOT_ROULETTE -> {
                if (rouletteManager == null) {
                    player.sendMessage("ルーレットは無効です。");
                    return;
                }
                if (!player.hasPermission("oyasaigames.roulette.use")) {
                    player.sendMessage("§cYou don't have the required permission to use this command");
                    return;
                }
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
                RouletteSession session = rouletteManager.getOrCreateSession(player);
                RouletteGui.open(player, session);
            }
            case GamesHubGui.SLOT_DICE -> {
                player.closeInventory();
                if (diceModule == null) {
                    player.sendMessage("おやさいサイコロは無効です。");
                    return;
                }
                if (!player.hasPermission("oyasaigames.dice.use")) {
                    player.sendMessage("§cYou don't have the required permission to use this command");
                    return;
                }
                diceModule.getDiceManager().giveDiceSafely(player, DiceMode.ONE_D6);
            }
            case GamesHubGui.SLOT_TIMER -> {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
                player.closeInventory();
                if (!timerEnabled) {
                    player.sendMessage("おやさいタイマーは無効です。");
                    return;
                }
                player.performCommand("timer");
            }
            case GamesHubGui.SLOT_BEDWARS -> {
                player.closeInventory();
                player.performCommand("bw gui");
            }
            case GamesHubGui.SLOT_HEADHUNT -> {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
                player.closeInventory();
                player.performCommand("headhunt");
            }
            case GamesHubGui.SLOT_BAR -> {
                // 無効なときは背景のガラスなので、何もしない
                if (!barEnabled) {
                    return;
                }
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.2f);
                player.closeInventory();
                player.performCommand("bar");
            }
            case GamesHubGui.SLOT_CLOSE -> {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 0.8f);
                player.closeInventory();
            }
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof GamesHubHolder) {
            event.setCancelled(true);
        }
    }
}
