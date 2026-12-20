package com.seasons.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Snow;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class DisasterManager {

    public enum DisasterEvent {
        NONE(""),
        ACID_RAIN("Acid Rain"),
        HEATWAVE("Extreme Heatwave"),
        FOG("Heavy Fog"),
        BLIZZARD("Blizzard");

        private final String displayName;

        DisasterEvent(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    private final JavaPlugin plugin;
    private final SeasonManager seasonManager;
    private final HudManager hudManager;
    private final Random random = new Random();

    private final File waterDataFile;
    private final List<String> evaporatedWaterKeys = new ArrayList<>();

    private DisasterEvent currentEvent = DisasterEvent.NONE;
    private int lastEvaluatedDay = -1;
    private Season lastSeason = null;

    public DisasterManager(JavaPlugin plugin, SeasonManager seasonManager, HudManager hudManager) {
        this.plugin = plugin;
        this.seasonManager = seasonManager;
        this.hudManager = hudManager;
        this.waterDataFile = new File(plugin.getDataFolder(), "evaporated-water.yml");
        this.lastSeason = seasonManager.getCurrentSeason();
        loadEvaporatedWater();
    }

    /**
     * Call this once per second (20 ticks) from the main scheduler.
     */
    public void tickDisasters() {
        Season season = seasonManager.getCurrentSeason();
        int dayOfSeason = seasonManager.getDayOfSeason();

        // When entering Autumn, restore water that evaporated during Summer
        if (lastSeason != season) {
            if (season == Season.AUTUMN) {
                restoreEvaporatedWater();
            }
            lastSeason = season;
        }

        // Roll for a daily seasonal disaster once per in-game day
        if (dayOfSeason != lastEvaluatedDay) {
            lastEvaluatedDay = dayOfSeason;
            evaluateDailyEvent(season);
        }

        if (currentEvent == DisasterEvent.NONE) {
            return;
        }

        World world = seasonManager.getMainWorld();
        if (world == null) return;

        switch (currentEvent) {
            case ACID_RAIN -> tickAcidRain(world);
            case HEATWAVE -> tickHeatwave(world);
            case FOG -> tickFog(world);
            case BLIZZARD -> tickBlizzard(world, seasonManager.getCurrentMonthName().equalsIgnoreCase("January"));
            default -> {}
        }
    }

    private void evaluateDailyEvent(Season season) {
        String month = seasonManager.getCurrentMonthName();
        double roll = random.nextDouble();

        DisasterEvent next = DisasterEvent.NONE;
        switch (season) {
            case SPRING -> {
                double chance = plugin.getConfig().getDouble("disasters.acid-rain-april-chance", 0.35);
                if (month.equalsIgnoreCase("April") && roll < chance) {
                    next = DisasterEvent.ACID_RAIN;
                } else if (roll < chance * 0.3) {
                    next = DisasterEvent.ACID_RAIN;
                }
            }
            case SUMMER -> {
                if (roll < 0.25) {
                    next = DisasterEvent.HEATWAVE;
                }
            }
            case AUTUMN -> {
                double chance = plugin.getConfig().getDouble("disasters.autumn-fog-chance", 0.30);
                if (roll < chance) {
                    next = DisasterEvent.FOG;
                }
            }
            case WINTER -> {
                double chance = month.equalsIgnoreCase("January") ? 0.45 : 0.25;
                if (roll < chance) {
                    next = DisasterEvent.BLIZZARD;
                }
            }
        }

        setEvent(next);
    }

    public void setEvent(DisasterEvent event) {
        this.currentEvent = (event == null) ? DisasterEvent.NONE : event;
        hudManager.setActiveEventLabel(this.currentEvent.getDisplayName());

        World world = seasonManager.getMainWorld();
        if (world != null) {
            if (currentEvent == DisasterEvent.ACID_RAIN || currentEvent == DisasterEvent.BLIZZARD) {
                world.setStorm(true);
            } else if (currentEvent == DisasterEvent.HEATWAVE) {
                world.setStorm(false);
            }
        }
    }

    public DisasterEvent getCurrentEvent() {
        return currentEvent;
    }

    private void tickAcidRain(World world) {
        if (!world.hasStorm()) return;

        for (Player player : world.getPlayers()) {
            if (isExposedToSky(player.getLocation())) {
                player.damage(1.0);
                player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation().add(0, 1, 0), 4, 0.3, 0.5, 0.3, 0.02);
                player.playSound(player.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.3f, 1.8f);
            }
        }

        for (LivingEntity entity : world.getLivingEntities()) {
            if (entity instanceof Player) continue;
            if (isExposedToSky(entity.getLocation()) && random.nextDouble() < 0.2) {
                entity.damage(1.0);
            }
        }
    }

    private void tickHeatwave(World world) {
        boolean allowBuildDamage = plugin.getConfig().getBoolean("disasters.allow-build-damage", true);
        double fireChance = plugin.getConfig().getDouble("disasters.heatwave-fire-chance", 0.002);
        double evaporateChance = plugin.getConfig().getDouble("disasters.heatwave-evaporate-chance", 0.005);

        for (Player player : world.getPlayers()) {
            Location center = player.getLocation();
            int px = center.getBlockX();
            int pz = center.getBlockZ();

            // Sample a few random surface columns around each player to stay lag-free
            for (int i = 0; i < 6; i++) {
                int rx = px + random.nextInt(25) - 12;
                int rz = pz + random.nextInt(25) - 12;
                Block surface = world.getHighestBlockAt(rx, rz);
                Material type = surface.getType();

                if (type == Material.WATER && random.nextDouble() < evaporateChance) {
                    surface.setType(Material.AIR);
                    recordEvaporatedWater(surface.getLocation());
                } else if (allowBuildDamage && isFlammableWoodOrLeaves(type) && random.nextDouble() < fireChance) {
                    Block above = surface.getRelative(BlockFace.UP);
                    if (above.getType() == Material.AIR) {
                        above.setType(Material.FIRE);
                    }
                }
            }
        }
    }

    private void tickFog(World world) {
        for (Player player : world.getPlayers()) {
            if (isExposedToSky(player.getLocation())) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 60, 0, true, false, false));
                player.getWorld().spawnParticle(
                        Particle.CAMPFIRE_COSY_SMOKE,
                        player.getLocation().add(0, 1.5, 0),
                        6, 4.0, 1.5, 4.0, 0.005
                );
            }
        }
    }

    private void tickBlizzard(World world, boolean isJanuary) {
        double snowChance = plugin.getConfig().getDouble("disasters.winter-snow-pile-chance", 0.08);
        if (isJanuary) snowChance *= 1.6;

        for (Player player : world.getPlayers()) {
            Location center = player.getLocation();
            int px = center.getBlockX();
            int pz = center.getBlockZ();

            for (int i = 0; i < 8; i++) {
                int rx = px + random.nextInt(25) - 12;
                int rz = pz + random.nextInt(25) - 12;
                Block surface = world.getHighestBlockAt(rx, rz);
                Material type = surface.getType();

                // Freeze surface water in Winter
                if (type == Material.WATER && random.nextDouble() < snowChance) {
                    surface.setType(Material.ICE);
                    continue;
                }

                // Pile up snow layers on terrain and builds
                if (random.nextDouble() < snowChance) {
                    if (type == Material.SNOW && surface.getBlockData() instanceof Snow snow) {
                        if (snow.getLayers() < snow.getMaximumLayers()) {
                            snow.setLayers(snow.getLayers() + 1);
                            surface.setBlockData(snow);
                        }
                    } else if (type.isSolid() && type != Material.ICE) {
                        Block above = surface.getRelative(BlockFace.UP);
                        if (above.getType() == Material.AIR) {
                            above.setType(Material.SNOW);
                        }
                    }
                }
            }
        }
    }

    private boolean isExposedToSky(Location loc) {
        World world = loc.getWorld();
        if (world == null) return false;
        return loc.getBlockY() >= world.getHighestBlockYAt(loc);
    }

    private boolean isFlammableWoodOrLeaves(Material type) {
        String name = type.name();
        return name.contains("PLANKS") || name.contains("LOG") || name.contains("WOOD")
                || name.contains("LEAVES") || name.contains("FENCE");
    }

    private void recordEvaporatedWater(Location loc) {
        String key = loc.getWorld().getName() + "," + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ();
        if (!evaporatedWaterKeys.contains(key)) {
            evaporatedWaterKeys.add(key);
        }
    }

    public void restoreEvaporatedWater() {
        if (evaporatedWaterKeys.isEmpty()) return;

        for (String key : evaporatedWaterKeys) {
            String[] parts = key.split(",");
            if (parts.length != 4) continue;
            World world = Bukkit.getWorld(parts[0]);
            if (world == null) continue;
            try {
                int x = Integer.parseInt(parts[1]);
                int y = Integer.parseInt(parts[2]);
                int z = Integer.parseInt(parts[3]);
                Block b = world.getBlockAt(x, y, z);
                if (b.getType() == Material.AIR) {
                    b.setType(Material.WATER);
                }
            } catch (NumberFormatException ignored) {}
        }

        evaporatedWaterKeys.clear();
        saveEvaporatedWater();
    }

    public void saveEvaporatedWater() {
        YamlConfiguration data = new YamlConfiguration();
        data.set("blocks", evaporatedWaterKeys);
        try {
            data.save(waterDataFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save evaporated-water.yml: " + e.getMessage());
        }
    }

    private void loadEvaporatedWater() {
        if (!waterDataFile.exists()) return;
        YamlConfiguration data = YamlConfiguration.loadConfiguration(waterDataFile);
        evaporatedWaterKeys.clear();
        evaporatedWaterKeys.addAll(data.getStringList("blocks"));
    }
}