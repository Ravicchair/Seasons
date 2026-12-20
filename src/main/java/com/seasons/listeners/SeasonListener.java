package com.seasons.listeners;

import com.seasons.core.DisasterManager;
import com.seasons.core.HudManager;
import com.seasons.core.ItemManager;
import com.seasons.core.SeasonManager;
import com.seasons.core.TemperatureManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Random;

public class SeasonListener implements Listener {

    private final SeasonManager seasonManager;
    private final TemperatureManager temperatureManager;
    private final HudManager hudManager;
    private final DisasterManager disasterManager;
    private final ItemManager itemManager;
    private final Random random = new Random();

    public SeasonListener(
            SeasonManager seasonManager,
            TemperatureManager temperatureManager,
            HudManager hudManager,
            DisasterManager disasterManager,
            ItemManager itemManager
    ) {
        this.seasonManager = seasonManager;
        this.temperatureManager = temperatureManager;
        this.hudManager = hudManager;
        this.disasterManager = disasterManager;
        this.itemManager = itemManager;
    }

    /**
     * Adjusts crop growth speed based on the current season.
     * Summer (~1.5x faster), Spring/Autumn (1.0x), Winter (~0.25x slower).
     */
    @EventHandler
    public void onCropGrow(BlockGrowEvent event) {
        BlockData newState = event.getNewState().getBlockData();
        if (!(newState instanceof Ageable ageable)) return;

        double multiplier = seasonManager.getCurrentSeason().getCropGrowthMultiplier();

        if (multiplier < 1.0) {
            if (random.nextDouble() > multiplier) {
                event.setCancelled(true);
            }
        } else if (multiplier > 1.0) {
            double bonusChance = multiplier - 1.0;
            if (random.nextDouble() < bonusChance && ageable.getAge() < ageable.getMaximumAge()) {
                ageable.setAge(ageable.getAge() + 1);
                event.getNewState().setBlockData(ageable);
            }
        }
    }

    /**
     * Right-click Thermometer to read exact date, event, and both temperatures.
     */
    @EventHandler
    public void onThermometerUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack item = event.getItem();
        if (!ItemManager.TYPE_THERMOMETER.equals(itemManager.getCustomItemType(item))) {
            return;
        }

        event.setCancelled(true);
        Player player = event.getPlayer();
        double env = temperatureManager.getEnvironmentTemp(player);
        double body = temperatureManager.getPersonalTemp(player);
        DisasterManager.DisasterEvent active = disasterManager.getCurrentEvent();

        player.sendMessage(Component.text("── Thermometer Reading ──", NamedTextColor.GOLD));
        player.sendMessage(Component.text("Date: " + seasonManager.getFormattedDate(), NamedTextColor.YELLOW));
        player.sendMessage(Component.text(String.format("Environment: %.1f°C", env), NamedTextColor.AQUA));
        player.sendMessage(Component.text(String.format("Personal Body: %.1f°C", body), NamedTextColor.GREEN));
        if (active != DisasterManager.DisasterEvent.NONE) {
            player.sendMessage(Component.text("Active Disaster: " + active.getDisplayName(), NamedTextColor.RED));
        }
    }

    /**
     * Handles Hot Cocoa (+3.5°C) and Iced Berry Cooler (-3.5°C).
     */
    @EventHandler
    public void onDrinkConsume(PlayerItemConsumeEvent event) {
        String type = itemManager.getCustomItemType(event.getItem());
        if (type == null) return;

        Player player = event.getPlayer();
        if (ItemManager.TYPE_HOT_COCOA.equals(type)) {
            temperatureManager.addDrinkModifier(player, 3.5);
            player.sendMessage(Component.text("The Hot Cocoa warms you up! (+3.5°C)", NamedTextColor.GOLD));
        } else if (ItemManager.TYPE_ICED_COOLER.equals(type)) {
            temperatureManager.addDrinkModifier(player, -3.5);
            player.sendMessage(Component.text("The Iced Berry Cooler refreshes you! (-3.5°C)", NamedTextColor.AQUA));
        }
    }

    /**
     * Clean up player data and BossBars on disconnect.
     */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        temperatureManager.removePlayer(player);
        hudManager.removePlayer(player);
    }
}