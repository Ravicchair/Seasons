package com.seasons.core;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;

public class SeasonManager {
    private final JavaPlugin plugin;
    private final File dataFile;
    private final int daysPerMonth;
    private final int monthsPerSeason;
    private final String worldName;

    private Season currentSeason = Season.SPRING;
    private int monthIndex = 0; // 0, 1, or 2
    private int dayOfMonth = 1; // 1 to daysPerMonth
    private long lastDayTick = -1;

    public SeasonManager(JavaPlugin plugin) {
        this.plugin = plugin;
        FileConfiguration config = plugin.getConfig();
        this.worldName = config.getString("calendar.world-name", "world");
        this.daysPerMonth = config.getInt("calendar.days-per-month", 10);
        this.monthsPerSeason = config.getInt("calendar.months-per-season", 3);
        this.dataFile = new File(plugin.getDataFolder(), "season-data.yml");
        load();
    }

    public void tickCalendar() {
        World world = Bukkit.getWorld(worldName);
        if (world == null) return;

        long currentDay = world.getFullTime() / 24000L;
        if (lastDayTick == -1) {
            lastDayTick = currentDay;
            return;
        }

        if (currentDay > lastDayTick) {
            long daysPassed = currentDay - lastDayTick;
            lastDayTick = currentDay;
            for (long i = 0; i < daysPassed; i++) {
                advanceDay();
            }
            save();
        }
    }

    public void advanceDay() {
        dayOfMonth++;
        if (dayOfMonth > daysPerMonth) {
            dayOfMonth = 1;
            monthIndex++;
            if (monthIndex >= monthsPerSeason) {
                monthIndex = 0;
                currentSeason = currentSeason.next();
            }
        }
    }

    public void setDate(Season season, int monthIndex, int day) {
        this.currentSeason = season;
        this.monthIndex = Math.max(0, Math.min(monthsPerSeason - 1, monthIndex));
        this.dayOfMonth = Math.max(1, Math.min(daysPerMonth, day));
        save();
    }

    public Season getCurrentSeason() {
        return currentSeason;
    }

    public int getMonthIndex() {
        return monthIndex;
    }

    public String getCurrentMonthName() {
        return currentSeason.getMonthName(monthIndex);
    }

    public int getDayOfMonth() {
        return dayOfMonth;
    }

    public int getDayOfSeason() {
        return (monthIndex * daysPerMonth) + dayOfMonth;
    }

    public String getFormattedDate() {
        return currentSeason.getDisplayName() + " - " + getCurrentMonthName() + " " + dayOfMonth;
    }

    public World getMainWorld() {
        return Bukkit.getWorld(worldName);
    }

    public void save() {
        YamlConfiguration data = new YamlConfiguration();
        data.set("season", currentSeason.name());
        data.set("monthIndex", monthIndex);
        data.set("dayOfMonth", dayOfMonth);
        data.set("lastDayTick", lastDayTick);
        try {
            data.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save season-data.yml: " + e.getMessage());
        }
    }

    private void load() {
        if (!dataFile.exists()) return;
        YamlConfiguration data = YamlConfiguration.loadConfiguration(dataFile);
        try {
            currentSeason = Season.valueOf(data.getString("season", "SPRING"));
        } catch (IllegalArgumentException ignored) {
            currentSeason = Season.SPRING;
        }
        monthIndex = data.getInt("monthIndex", 0);
        dayOfMonth = data.getInt("dayOfMonth", 1);
        lastDayTick = data.getLong("lastDayTick", -1);
    }
}