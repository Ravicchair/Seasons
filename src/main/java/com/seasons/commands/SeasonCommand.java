package com.seasons.commands;

import com.seasons.core.DisasterManager;
import com.seasons.core.DisasterManager.DisasterEvent;
import com.seasons.core.ItemManager;
import com.seasons.core.Season;
import com.seasons.core.SeasonManager;
import com.seasons.core.TemperatureManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class SeasonCommand implements CommandExecutor, TabCompleter {

    private final JavaPlugin plugin;
    private final SeasonManager seasonManager;
    private final TemperatureManager temperatureManager;
    private final DisasterManager disasterManager;
    private final ItemManager itemManager;

    public SeasonCommand(
            JavaPlugin plugin,
            SeasonManager seasonManager,
            TemperatureManager temperatureManager,
            DisasterManager disasterManager,
            ItemManager itemManager
    ) {
        this.plugin = plugin;
        this.seasonManager = seasonManager;
        this.temperatureManager = temperatureManager;
        this.disasterManager = disasterManager;
        this.itemManager = itemManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // Base /season command: show current season, event, and player temps
        if (args.length == 0) {
            sender.sendMessage(Component.text("=== Seasons Status ===", NamedTextColor.GOLD));
            sender.sendMessage(Component.text("Date: " + seasonManager.getFormattedDate(), NamedTextColor.YELLOW));
            DisasterEvent active = disasterManager.getCurrentEvent();
            sender.sendMessage(Component.text(
                    "Active Event: " + (active == DisasterEvent.NONE ? "None" : active.getDisplayName()),
                    NamedTextColor.AQUA
            ));
            if (sender instanceof Player player) {
                sender.sendMessage(Component.text(
                        String.format("Environment: %.1f°C | Body: %.1f°C",
                                temperatureManager.getEnvironmentTemp(player),
                                temperatureManager.getPersonalTemp(player)),
                        NamedTextColor.GREEN
                ));
            }
            return true;
        }

        // Everything below requires admin permission
        if (!sender.hasPermission("seasons.admin")) {
            sender.sendMessage(Component.text("You don't have permission to use admin season commands.", NamedTextColor.RED));
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "set" -> handleSet(sender, args);
            case "event" -> handleEvent(sender, args);
            case "give" -> handleGive(sender, args);
            case "reload" -> {
                plugin.reloadConfig();
                sender.sendMessage(Component.text("SeasonsPlugin config.yml reloaded.", NamedTextColor.GREEN));
            }
            default -> sender.sendMessage(Component.text(
                    "Usage: /season [set <season> [month 0-2] [day] | event <type> | give <item> | reload]",
                    NamedTextColor.YELLOW
            ));
        }
        return true;
    }

    private void handleSet(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /season set <spring|summer|autumn|winter> [month 0-2] [day]", NamedTextColor.RED));
            return;
        }
        Season season;
        try {
            season = Season.valueOf(args[1].toUpperCase());
        } catch (IllegalArgumentException e) {
            sender.sendMessage(Component.text("Invalid season. Use: spring, summer, autumn, or winter.", NamedTextColor.RED));
            return;
        }
        int monthIndex = 0;
        int day = 1;
        try {
            if (args.length >= 3) monthIndex = Integer.parseInt(args[2]);
            if (args.length >= 4) day = Integer.parseInt(args[3]);
        } catch (NumberFormatException e) {
            sender.sendMessage(Component.text("Month and day must be numbers.", NamedTextColor.RED));
            return;
        }
        seasonManager.setDate(season, monthIndex, day);
        sender.sendMessage(Component.text("Date set to: " + seasonManager.getFormattedDate(), NamedTextColor.GREEN));
    }

    private void handleEvent(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /season event <acid_rain|heatwave|fog|blizzard|none>", NamedTextColor.RED));
            return;
        }
        DisasterEvent event;
        try {
            event = DisasterEvent.valueOf(args[1].toUpperCase());
        } catch (IllegalArgumentException e) {
            sender.sendMessage(Component.text("Invalid event. Use: acid_rain, heatwave, fog, blizzard, or none.", NamedTextColor.RED));
            return;
        }
        disasterManager.setEvent(event);
        sender.sendMessage(Component.text("Active event set to: " + (event == DisasterEvent.NONE ? "None" : event.getDisplayName()), NamedTextColor.GREEN));
    }

    private void handleGive(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only players can receive custom items.", NamedTextColor.RED));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /season give <thermometer|cocoa|cooler>", NamedTextColor.RED));
            return;
        }
        switch (args[1].toLowerCase()) {
            case "thermometer" -> player.getInventory().addItem(itemManager.createThermometer());
            case "cocoa" -> player.getInventory().addItem(itemManager.createHotCocoa());
            case "cooler" -> player.getInventory().addItem(itemManager.createIcedCooler());
            default -> {
                sender.sendMessage(Component.text("Unknown item. Use: thermometer, cocoa, or cooler.", NamedTextColor.RED));
                return;
            }
        }
        sender.sendMessage(Component.text("Given custom item: " + args[1].toLowerCase(), NamedTextColor.GREEN));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("seasons.admin")) return List.of();

        if (args.length == 1) {
            return List.of("set", "event", "give", "reload");
        }
        if (args.length == 2) {
            return switch (args[0].toLowerCase()) {
                case "set" -> List.of("spring", "summer", "autumn", "winter");
                case "event" -> Arrays.stream(DisasterEvent.values()).map(e -> e.name().toLowerCase()).toList();
                case "give" -> List.of("thermometer", "cocoa", "cooler");
                default -> new ArrayList<>();
            };
        }
        return List.of();
    }
}