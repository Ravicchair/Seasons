package com.seasons.core;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.block.data.Lightable;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class TemperatureManager {
    private final JavaPlugin plugin;
    private final SeasonManager seasonManager;

    private final Map<UUID, Double> personalTemps = new ConcurrentHashMap<>();
    private final Map<UUID, Double> environmentTemps = new ConcurrentHashMap<>();
    // Temporary modifier from custom drinks (Module 5)
    private final Map<UUID, Double> drinkModifiers = new ConcurrentHashMap<>();

    private final double normalTemp;
    private final double freezeThreshold;
    private final double heatThreshold;
    private final int campfireRadius;
    private final double campfireBonus;
    private final double waterCooling;

    public TemperatureManager(JavaPlugin plugin, SeasonManager seasonManager) {
        this.plugin = plugin;
        this.seasonManager = seasonManager;
        FileConfiguration cfg = plugin.getConfig();
        this.normalTemp = cfg.getDouble("temperature.normal-personal-temp", 37.0);
        this.freezeThreshold = cfg.getDouble("temperature.freeze-threshold", 35.0);
        this.heatThreshold = cfg.getDouble("temperature.heat-threshold", 40.0);
        this.campfireRadius = cfg.getInt("temperature.campfire-radius", 6);
        this.campfireBonus = cfg.getDouble("temperature.campfire-bonus-celsius", 12.0);
        this.waterCooling = cfg.getDouble("temperature.water-cooling-celsius", 6.0);
    }

    /**
     * Call this once per second (20 ticks) for each online player.
     */
    public void updatePlayer(Player player) {
        UUID uuid = player.getUniqueId();
        double envTemp = calculateEnvironmentTemp(player.getLocation());
        environmentTemps.put(uuid, envTemp);

        double currentPersonal = personalTemps.getOrDefault(uuid, normalTemp);
        double targetPersonal = calculateTargetPersonalTemp(player, envTemp);

        // Smooth drift toward target temperature (adjust 0.08 to change speed)
        double nextPersonal = currentPersonal + (targetPersonal - currentPersonal) * 0.08;
        nextPersonal = Math.max(28.0, Math.min(45.0, nextPersonal));
        personalTemps.put(uuid, nextPersonal);

        // Slowly decay drink modifier back toward 0
        double drinkMod = drinkModifiers.getOrDefault(uuid, 0.0);
        if (Math.abs(drinkMod) > 0.05) {
            drinkModifiers.put(uuid, drinkMod * 0.94);
        } else {
            drinkModifiers.remove(uuid);
        }

        applyTemperatureEffects(player, nextPersonal);
    }

    public double calculateEnvironmentTemp(Location loc) {
        World world = loc.getWorld();
        if (world == null) return 20.0;

        // 1. Realistic biome annual average
        double temp = getBiomeBaseline(loc.getBlock().getBiome());

        // 2. Seasonal offset
        Season season = seasonManager.getCurrentSeason();
        double seasonOffset = plugin.getConfig().getDouble("temperature.season-offsets." + season.name(), 0.0);

        // Keep deserts hot even in winter (only mild drop)
        String biomeKey = loc.getBlock().getBiome().name();
        if (season == Season.WINTER && (biomeKey.contains("DESERT") || biomeKey.contains("BADLANDS"))) {
            seasonOffset *= 0.4;
        }
        temp += seasonOffset;

        // 3. Time-of-day curve (warmest at tick 6000 / noon, coldest at tick 18000 / midnight)
        long time = world.getTime();
        double timeCurve = Math.sin(((time - 0) / 24000.0) * 2.0 * Math.PI) * 5.0;
        temp += timeCurve;

        // 4. Altitude cooling above sea level (Y=64)
        if (loc.getY() > 64) {
            temp -= ((loc.getY() - 64) / 20.0) * 1.5;
        }

        // 5. Shelter / underground stabilization
        int highestY = world.getHighestBlockYAt(loc);
        boolean isOutdoors = loc.getY() >= highestY - 1;
        if (!isOutdoors) {
            // Pulls indoor/cave temp mildly toward 16°C
            temp = temp + (16.0 - temp) * 0.45;
        }

        // 6. Local heat sources (campfires, lava, lit furnaces)
        temp += getNearbyHeatBonus(loc);

        // 7. Weather modifier
        if (isOutdoors && world.hasStorm()) {
            temp -= (season == Season.WINTER ? 6.0 : 3.0);
        }

        return Math.round(temp * 10.0) / 10.0;
    }

    private double calculateTargetPersonalTemp(Player player, double envTemp) {
        double target = normalTemp;

        // Pull personal temp based on how extreme the environment is
        if (envTemp < 10.0) {
            target -= (10.0 - envTemp) * 0.14;
        } else if (envTemp > 28.0) {
            target += (envTemp - 28.0) * 0.28;
        }

        // Armor insulation: warms you up in the cold, retains heat in summer
        double armorWarmth = getArmorInsulation(player);
        target += armorWarmth;

        // Water cooling
        if (player.isInWater()) {
            target -= waterCooling * 0.35;
        }

        // Custom drink bonus/penalty
        target += drinkModifiers.getOrDefault(player.getUniqueId(), 0.0);

        return Math.max(28.0, Math.min(45.0, target));
    }

    private void applyTemperatureEffects(Player player, double personalTemp) {
        // Below 35°C -> Vanilla freezing vignette + slowness + cold damage
        if (personalTemp < freezeThreshold) {
            int maxFreeze = player.getMaxFreezeTicks();
            int severity = (int) Math.min(maxFreeze + 40, (freezeThreshold - personalTemp) * 45 + 60);
            player.setFreezeTicks(Math.max(player.getFreezeTicks(), severity));
        } else if (player.getFreezeTicks() > 0) {
            player.setFreezeTicks(Math.max(0, player.getFreezeTicks() - 10));
        }

        // Above 40°C -> Slowness & Hunger
        if (personalTemp > heatThreshold) {
            int amp = (personalTemp > 42.5) ? 1 : 0;
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, amp, true, false, true));
            player.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, 40, amp, true, false, true));
        }
    }

    private double getNearbyHeatBonus(Location loc) {
        World world = loc.getWorld();
        if (world == null) return 0.0;

        double bestBonus = 0.0;
        int bx = loc.getBlockX();
        int by = loc.getBlockY();
        int bz = loc.getBlockZ();

        for (int x = -campfireRadius; x <= campfireRadius; x++) {
            for (int y = -2; y <= 2; y++) {
                for (int z = -campfireRadius; z <= campfireRadius; z++) {
                    Block b = world.getBlockAt(bx + x, by + y, bz + z);
                    Material type = b.getType();
                    double sourcePower = 0.0;

                    if (type == Material.CAMPFIRE || type == Material.SOUL_CAMPFIRE) {
                        if (b.getBlockData() instanceof Lightable lightable && lightable.isLit()) {
                            sourcePower = campfireBonus;
                        }
                    } else if (type == Material.LAVA || type == Material.FIRE) {
                        sourcePower = campfireBonus * 1.2;
                    } else if (type == Material.FURNACE || type == Material.BLAST_FURNACE || type == Material.SMOKER) {
                        if (b.getBlockData() instanceof Lightable lightable && lightable.isLit()) {
                            sourcePower = campfireBonus * 0.6;
                        }
                    } else if (type == Material.MAGMA_BLOCK) {
                        sourcePower = campfireBonus * 0.4;
                    }

                    if (sourcePower > 0.0) {
                        double dist = Math.sqrt(x * x + y * y + z * z);
                        double falloff = Math.max(0.0, 1.0 - (dist / (campfireRadius + 1.0)));
                        bestBonus = Math.max(bestBonus, sourcePower * falloff);
                    }
                }
            }
        }
        return bestBonus;
    }

    private double getArmorInsulation(Player player) {
        double warmth = 0.0;
        for (ItemStack item : player.getInventory().getArmorContents()) {
            if (item == null || item.getType() == Material.AIR) continue;
            String name = item.getType().name();
            if (name.startsWith("LEATHER_")) warmth += 0.9;
            else if (name.startsWith("NETHERITE_")) warmth += 0.5;
            else if (name.startsWith("DIAMOND_") || name.startsWith("IRON_")) warmth += 0.35;
            else if (name.startsWith("GOLDEN_") || name.startsWith("CHAINMAIL_")) warmth += 0.25;
        }
        return warmth;
    }

    private double getBiomeBaseline(Biome biome) {
        String key = biome.name();
        FileConfiguration cfg = plugin.getConfig();
        if (key.contains("DESERT")) return cfg.getDouble("temperature.biome-baselines.DESERT", 33.0);
        if (key.contains("BADLANDS")) return cfg.getDouble("temperature.biome-baselines.BADLANDS", 32.0);
        if (key.contains("JUNGLE")) return cfg.getDouble("temperature.biome-baselines.JUNGLE", 27.0);
        if (key.contains("SAVANNA")) return cfg.getDouble("temperature.biome-baselines.SAVANNA", 26.0);
        if (key.contains("ICE_SPIKES") || key.contains("FROZEN")) return cfg.getDouble("temperature.biome-baselines.ICE_SPIKES", -24.0);
        if (key.contains("SNOWY")) return cfg.getDouble("temperature.biome-baselines.SNOWY", -15.0);
        if (key.contains("TAIGA")) return cfg.getDouble("temperature.biome-baselines.TAIGA", 5.0);
        if (key.contains("PEAK") || key.contains("MOUNTAIN") || key.contains("HILLS")) return cfg.getDouble("temperature.biome-baselines.MOUNTAINS", 4.0);
        if (key.contains("OCEAN") || key.contains("RIVER")) return cfg.getDouble("temperature.biome-baselines.OCEAN", 13.0);
        if (key.contains("FOREST") || key.contains("DARK_OAK") || key.contains("BIRCH")) return cfg.getDouble("temperature.biome-baselines.FOREST", 14.0);
        return cfg.getDouble("temperature.biome-baselines.PLAINS", 15.0);
    }

    public void addDrinkModifier(Player player, double celsiusDelta) {
        UUID uuid = player.getUniqueId();
        double current = drinkModifiers.getOrDefault(uuid, 0.0);
        drinkModifiers.put(uuid, Math.max(-6.0, Math.min(6.0, current + celsiusDelta)));
    }

    public double getPersonalTemp(Player player) {
        return Math.round(personalTemps.getOrDefault(player.getUniqueId(), normalTemp) * 10.0) / 10.0;
    }

    public double getEnvironmentTemp(Player player) {
        return environmentTemps.getOrDefault(player.getUniqueId(), 20.0);
    }

    public void removePlayer(Player player) {
        UUID uuid = player.getUniqueId();
        personalTemps.remove(uuid);
        environmentTemps.remove(uuid);
        drinkModifiers.remove(uuid);
    }
}