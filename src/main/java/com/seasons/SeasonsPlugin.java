package com.seasons;

import com.seasons.commands.SeasonCommand;
import com.seasons.core.DisasterManager;
import com.seasons.core.HudManager;
import com.seasons.core.ItemManager;
import com.seasons.core.SeasonManager;
import com.seasons.core.TemperatureManager;
import com.seasons.listeners.SeasonListener;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class SeasonsPlugin extends JavaPlugin {

    private SeasonManager seasonManager;
    private TemperatureManager temperatureManager;
    private HudManager hudManager;
    private DisasterManager disasterManager;
    private ItemManager itemManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.seasonManager = new SeasonManager(this);
        this.temperatureManager = new TemperatureManager(this, seasonManager);
        this.hudManager = new HudManager(seasonManager, temperatureManager);
        this.disasterManager = new DisasterManager(this, seasonManager, hudManager);
        this.itemManager = new ItemManager(this);

        // Register custom crafting recipes
        itemManager.registerRecipes();

        // Register event listeners
        getServer().getPluginManager().registerEvents(
                new SeasonListener(seasonManager, temperatureManager, hudManager, disasterManager, itemManager),
                this
        );

        // Register /season command + tab completer
        PluginCommand seasonCmd = getCommand("season");
        if (seasonCmd != null) {
            SeasonCommand executor = new SeasonCommand(this, seasonManager, temperatureManager, disasterManager, itemManager);
            seasonCmd.setExecutor(executor);
            seasonCmd.setTabCompleter(executor);
        }

        // Main 1-second loop (20 ticks)
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            seasonManager.tickCalendar();
            disasterManager.tickDisasters();

            for (Player player : Bukkit.getOnlinePlayers()) {
                temperatureManager.updatePlayer(player);
                hudManager.updatePlayer(player);
            }
        }, 20L, 20L);

        getLogger().info("SeasonsPlugin enabled! Current date: " + seasonManager.getFormattedDate());
    }

    @Override
    public void onDisable() {
        if (seasonManager != null) {
            seasonManager.save();
        }
        if (disasterManager != null) {
            disasterManager.saveEvaporatedWater();
        }
        if (hudManager != null) {
            hudManager.cleanup();
        }
        getLogger().info("SeasonsPlugin disabled and data saved.");
    }
}