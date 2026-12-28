package icu.oyasai.games.roulette.gui;

import icu.oyasai.games.roulette.gui.RouletteGuiHolder.State;
import icu.oyasai.games.roulette.model.RouletteMode;
import icu.oyasai.games.roulette.model.RouletteSession;
import icu.oyasai.games.roulette.service.RouletteManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class RouletteGuiTest {
    @Test
    void everyAllowedDrawCountKeepsItsResultOrderAndSpacing() {
        int[][] layouts = {
                {13},
                {12, 13},
                {11, 13, 15},
                {11, 12, 13, 14},
                {11, 12, 13, 14, 15},
                {10, 11, 12, 13, 14, 15},
                {10, 11, 12, 13, 14, 15, 16},
                {9, 10, 11, 12, 13, 14, 15, 16},
                {9, 10, 11, 12, 13, 14, 15, 16, 17},
                {0, 1, 2, 3, 4, 5, 6, 7, 8, 9}
        };
        assertEquals(RouletteSession.MAX_TOTAL_COUNT, layouts.length);
        for (int[] layout : layouts) {
            int[] actual = IntStream.range(0, layout.length)
                    .map(index -> RouletteGui.getResultSlot(layout.length, index)).toArray();
            assertArrayEquals(layout, actual, "draw count " + layout.length);
        }
    }

    @Test
    void specialLayoutsFallBackToTheCenterForOutOfRangeRounds() {
        for (int count : new int[]{1, 3, 5}) {
            assertEquals(13, RouletteGui.getResultSlot(count, -1));
            assertEquals(13, RouletteGui.getResultSlot(count, count));
        }
    }

    @Test
    void materialNamesUseSpacesAndTitleCase() {
        assertEquals("Stone", RouletteGui.formatEnglishName(Material.STONE));
        assertEquals("Dark Oak Pressure Plate", RouletteGui.formatEnglishName(Material.DARK_OAK_PRESSURE_PLATE));
        assertEquals("Redstone Torch", RouletteGui.formatEnglishName(Material.REDSTONE_TORCH));
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private static Inventory inventory(RouletteGuiHolder holder) {
        return proxy(Inventory.class, (proxy, method, args) -> {
            if (method.getName().equals("getHolder")) return holder;
            throw new AssertionError(method);
        });
    }

    // サーバーのレジストリが必要なアイテム生成の直前まで、本物の描画入口を通す。
    private static final class StateChanged extends RuntimeException {}

    @Test
    void renderingChangesTheHolderBeforePopulatingEachScreen() {
        RouletteSession session = new RouletteSession(new UUID(0, 1));
        RouletteGuiHolder holder = new RouletteGuiHolder(session) {
            @Override
            public void setState(State state) {
                super.setState(state);
                throw new StateChanged();
            }
        };
        Inventory inv = inventory(holder);
        assertEquals(State.SELECTING, holder.getState());
        assertThrows(StateChanged.class, () -> RouletteGui.renderRolling(inv, session));
        assertEquals(State.ROLLING, holder.getState());
        assertThrows(StateChanged.class, () ->
                RouletteGui.renderFinished(inv, List.of(Material.STONE), List.of(RouletteMode.ALL)));
        assertEquals(State.FINISHED, holder.getState());
        assertThrows(StateChanged.class, () -> RouletteGui.render(inv, null, session));
        assertEquals(State.SELECTING, holder.getState());
    }

    @Test
    void controlsStayInTheirOriginalSlots() {
        assertEquals(36, RouletteGui.INVENTORY_SIZE);
        assertEquals(List.of(10, 13, 14, 19, 22, 23, 27, 29, 30, 31, 34, 35), List.of(
                RouletteGui.SLOT_MODE_ALL, RouletteGui.SLOT_MODE_FULL, RouletteGui.SLOT_MODE_NON_FULL,
                RouletteGui.SLOT_COUNT_ALL, RouletteGui.SLOT_COUNT_FULL, RouletteGui.SLOT_COUNT_NON_FULL,
                RouletteGui.SLOT_CANCEL, RouletteGui.SLOT_VISIBILITY, RouletteGui.SLOT_RECEIVE_CHAT,
                RouletteGui.SLOT_STATUS, RouletteGui.SLOT_INFO, RouletteGui.SLOT_START));
    }

    @Nested
    class Interactions {
        // プレイヤーの位置を使って効果音を鳴らす手前で操作後の状態を観測する。
        private static final class BeforeSound extends RuntimeException {}

        private final UUID id = new UUID(0, 2);
        private final List<Component> messages = new ArrayList<>();
        private Player player(UUID id) {
            return proxy(Player.class, (proxy, method, args) -> switch (method.getName()) {
                case "getUniqueId" -> id;
                case "hasPermission", "isOp" -> false;
                case "getLocation" -> throw new BeforeSound();
                case "sendMessage" -> {
                    messages.add((Component) args[0]);
                    yield null;
                }
                default -> throw new AssertionError(method);
            });
        }

        private final Player player = player(id);
        private final Plugin plugin = proxy(Plugin.class, (proxy, method, args) -> switch (method.getName()) {
            case "namespace" -> "oyasaigames";
            case "getLogger" -> Logger.getAnonymousLogger();
            default -> throw new AssertionError(method);
        });
        private final RouletteManager manager = new RouletteManager(plugin, null, null);
        private final RouletteGuiListener listener = new RouletteGuiListener(manager);
        private final RouletteSession session = manager.getOrCreateSession(player);
        private final RouletteGuiHolder holder = new RouletteGuiHolder(session);

        private InventoryView view(RouletteGuiHolder owner) {
            Inventory top = inventory(owner);
            Inventory bottom = inventory(null);
            return proxy(InventoryView.class, (proxy, method, args) -> switch (method.getName()) {
                case "getTopInventory" -> top;
                case "getInventory" -> (int) args[0] < 36 ? top : bottom;
                case "convertSlot" -> (int) args[0] % 36;
                case "getPlayer" -> player;
                default -> throw new AssertionError(method);
            });
        }

        private InventoryClickEvent click(int slot, ClickType type) {
            return new InventoryClickEvent(view(holder), InventoryType.SlotType.CONTAINER,
                    slot, type, InventoryAction.PICKUP_ALL);
        }

        private void clickUntilSound(int slot, ClickType type) {
            InventoryClickEvent event = click(slot, type);
            assertThrows(BeforeSound.class, () -> listener.onInventoryClick(event));
            assertTrue(event.isCancelled());
        }

        @Test
        void selectingRoutesCountsOnlyToTheActiveModeAndRejectsAnEmptyDraw() {
            clickUntilSound(19, ClickType.RIGHT);
            assertEquals(0, session.getTotalCount());
            clickUntilSound(35, ClickType.LEFT);
            assertEquals(List.of(Component.text("抽選回数を1回以上選んでください。", NamedTextColor.RED)), messages);
            assertEquals(State.SELECTING, holder.getState());
            assertFalse(manager.isRunning(id));
            clickUntilSound(14, ClickType.LEFT);
            assertTrue(session.isSplitMode());
            clickUntilSound(19, ClickType.LEFT);
            assertEquals(0, session.getSelectedCount());
            clickUntilSound(22, ClickType.LEFT);
            clickUntilSound(23, ClickType.LEFT);
            assertEquals(1, session.getFullBlockCount());
            assertEquals(1, session.getNonFullBlockCount());
            clickUntilSound(23, ClickType.RIGHT);
            assertEquals(0, session.getNonFullBlockCount());
        }

        @Test
        void rollingIgnoresSettingsAndRetryWhileFinishedCanReturnToSelection() {
            holder.setState(State.ROLLING);
            for (int slot : new int[]{14, 19, 29, 35}) {
                InventoryClickEvent event = click(slot, ClickType.LEFT);
                listener.onInventoryClick(event);
                assertTrue(event.isCancelled());
            }
            assertEquals(State.ROLLING, holder.getState());
            assertFalse(session.isSplitMode());
            assertEquals(1, session.getTotalCount());
            assertTrue(session.isBroadcastToAll());
            holder.setState(State.FINISHED);
            clickUntilSound(35, ClickType.LEFT);
            assertEquals(State.SELECTING, holder.getState());
        }

        @Test
        void bottomInventoryClicksAndDragsAreCancelledOnlyForRouletteViews() {
            for (RouletteGuiHolder owner : new RouletteGuiHolder[]{holder, null}) {
                InventoryView view = view(owner);
                InventoryClickEvent shift = new InventoryClickEvent(view, InventoryType.SlotType.CONTAINER,
                        36 + 19, ClickType.SHIFT_LEFT, InventoryAction.MOVE_TO_OTHER_INVENTORY);
                listener.onInventoryClick(shift);
                assertEquals(owner != null, shift.isCancelled());
                assertEquals(1, session.getTotalCount());
                ItemStack cursor = new ItemStack() {};
                InventoryDragEvent drag = new InventoryDragEvent(view, null, cursor, false, Map.of(19, cursor));
                listener.onInventoryDrag(drag);
                assertEquals(owner != null, drag.isCancelled());
            }
        }

        @Test
        void quitResetsOnlyOnePlayerAndShutdownDiscardsAllRemainingSelections() {
            Player other = player(new UUID(0, 3));
            RouletteSession remaining = manager.getOrCreateSession(other);
            remaining.setSelectedCount(4);
            session.setSelectedCount(7);
            assertSame(session, manager.getOrCreateSession(player));
            listener.onPlayerQuit(new PlayerQuitEvent(player, Component.empty(), PlayerQuitEvent.QuitReason.DISCONNECTED));
            RouletteSession fresh = manager.getOrCreateSession(player);
            assertNotSame(session, fresh);
            assertEquals(1, fresh.getTotalCount());
            assertSame(remaining, manager.getOrCreateSession(other));
            assertEquals(4, remaining.getTotalCount());

            manager.shutdown();
            assertNotSame(fresh, manager.getOrCreateSession(player));
            assertNotSame(remaining, manager.getOrCreateSession(other));
            assertEquals(1, manager.getOrCreateSession(other).getTotalCount());
        }
    }
}
