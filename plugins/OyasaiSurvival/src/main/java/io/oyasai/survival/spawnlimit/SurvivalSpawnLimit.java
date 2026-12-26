package io.oyasai.survival.spawnlimit;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.SpawnCategory;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import io.oyasai.survival.SurvivalFeature;
import org.bukkit.plugin.java.JavaPlugin;

public final class SurvivalSpawnLimit extends SurvivalFeature implements Listener {
    public SurvivalSpawnLimit(JavaPlugin owner) { super(owner, "spawnlimit", "SurvivalSpawnLimit", "spawnlimit", "distance"); }

    private static final List<SpawnCategory> CATEGORIES = Arrays.stream(SpawnCategory.values())
            .filter(category -> category != SpawnCategory.MISC).toList();

    private static final List<String> DISTANCES = List.of("view", "simulation");

    private static boolean validDistance(int distance) {
        return distance >= 2 && distance <= 32;
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        registerEvents(this);
        getServer().getWorlds().forEach(this::applySettings);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        applySettings(event.getWorld());
    }

    private void applySettings(World world) {
        for (SpawnCategory category : CATEGORIES) {
            String key = category.name().toLowerCase(Locale.ROOT);
            if (!getConfig().contains(key)) {
                continue;
            }
            if (!getConfig().isInt(key) || getConfig().getInt(key) < 0) {
                getLogger().warning("Ignoring invalid spawn limit: " + key);
                continue;
            }
            world.setSpawnLimit(category, getConfig().getInt(key));
        }
        for (String type : DISTANCES) {
            String key = "distance." + type;
            if (!getConfig().contains(key)) {
                continue;
            }
            int distance = getConfig().getInt(key);
            if (!getConfig().isInt(key) || !validDistance(distance)) {
                getLogger().warning("Ignoring invalid distance: " + key);
                continue;
            }
            applyDistance(world, type, distance);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("survivalspawnlimit.admin")) {
            sender.sendMessage("権限がありません。");
            return true;
        }
        boolean distance = "distance".equals(command.getName());
        if (args.length == 0) {
            displaySettings(sender, distance);
            return true;
        }
        if (args.length != 2) {
            return false;
        }
        int value;
        try {
            value = Integer.parseInt(args[1]);
        } catch (NumberFormatException exception) {
            return false;
        }

        String name = distance && args[0].equals("sim") ? "simulation" : args[0];
        if (distance) {
            if (!DISTANCES.contains(name) || !validDistance(value)) {
                return false;
            }
            for (World world : getServer().getWorlds()) {
                applyDistance(world, name, value);
            }
        } else {
            SpawnCategory category = CATEGORIES.stream()
                    .filter(candidate -> candidate.name().toLowerCase(Locale.ROOT).equals(name))
                    .findFirst().orElse(null);
            if (category == null || value < 0) {
                return false;
            }
            for (World world : getServer().getWorlds()) {
                world.setSpawnLimit(category, value);
            }
        }
        getConfig().set(distance ? "distance." + name : name, value);
        saveConfig();
        sender.sendMessage(name + ": " + value + "（全ワールドに適用・保存）");
        return true;
    }

    private void displaySettings(CommandSender sender, boolean distance) {
        for (World world : getServer().getWorlds()) {
            if (distance) {
                sender.sendMessage("[" + world.getName() + "] view: " + world.getViewDistance()
                        + ", simulation: " + world.getSimulationDistance());
            } else {
                sender.sendMessage("[" + world.getName() + "]");
                for (SpawnCategory category : CATEGORIES) {
                    sender.sendMessage(category.name().toLowerCase(Locale.ROOT)
                            + ": " + world.getSpawnLimit(category));
                }
            }
        }
    }

    private void applyDistance(World world, String type, int distance) {
        if (type.equals("view")) {
            world.setViewDistance(distance);
        } else {
            world.setSimulationDistance(distance);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("survivalspawnlimit.admin") || args.length != 1) {
            return List.of();
        }
        if ("distance".equals(command.getName())) {
            return DISTANCES.stream()
                    .filter(name -> name.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        return CATEGORIES.stream().map(category -> category.name().toLowerCase(Locale.ROOT))
                .filter(name -> name.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
    }
}
