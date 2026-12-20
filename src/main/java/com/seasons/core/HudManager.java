package com.seasons.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class HudManager {
    private final SeasonManager seasonManager;
    private final TemperatureManager temperatureManager;
    private final Map<UUID, BossBar> playerBars = new ConcurrentHashMap<>();

    // Optional label for active catastrophic event (set by DisasterManager in Module 4)
    private String activeEventLabel = "";

    public HudManager(SeasonManager seasonManager, TemperatureManager temperatureManager) {
        this.seasonManager = seasonManager;
        this.temperatureManager = temperatureManager;
    }

    public void setActiveEventLabel(String label) {
        this.activeEventLabel = (label == null) ? "" : label;
    }

    /**
     * Call this once per second (20 ticks) alongside TemperatureManager.updatePlayer().
     */
    public void updatePlayer(Player player) {
        double envTemp = temperatureManager.getEnvironmentTemp(player);
        double personalTemp = temperatureManager.getPersonalTemp(player);

        updateBossBar(player, envTemp);
        updateActionBar(player, personalTemp);
    }

    private void updateBossBar(Player player, double envTemp) {
        BossBar bar = playerBars.computeIfAbsent(player.getUniqueId(), id -> {
            BossBar created = Bukkit.createBossBar("", BarColor.GREEN, BarStyle.SEGMENTED_10);
            created.addPlayer(player);
            return created;
        });

        String title = seasonManager.getFormattedDate()
                + "  |  Env: " + formatTemp(envTemp) + "°C";
        if (!activeEventLabel.isEmpty()) {
            title += "  |  ⚠ " + activeEventLabel;
        }

        bar.setTitle(title);
        bar.setColor(getEnvBarColor(envTemp));

        // Map -30°C .. 50°C onto 0.0 .. 1.0
        double progress = (envTemp + 30.0) / 80.0;
        bar.setProgress(Math.max(0.0, Math.min(1.0, progress)));
    }

    private void updateActionBar(Player player, double personalTemp) {
        int totalSegments = 10;
        // Map 30°C .. 44°C onto 0 .. 10 filled segments
        double ratio = (personalTemp - 30.0) / 14.0;
        int filled = (int) Math.round(Math.max(0.0, Math.min(1.0, ratio)) * totalSegments);

        NamedTextColor barColor = getPersonalColor(personalTemp);
        StringBuilder barGlyph = new StringBuilder();
        for (int i = 0; i < totalSegments; i++) {
            barGlyph.append(i < filled ? "■" : "□");
        }

        Component hud = Component.text("Body: ", NamedTextColor.GRAY)
                .append(Component.text("[" + barGlyph + "] ", barColor))
                .append(Component.text(formatTemp(personalTemp) + "°C", barColor));

        if (personalTemp < 35.0) {
            hud = hud.append(Component.text("  ❄ FREEZING", NamedTextColor.AQUA));
        } else if (personalTemp > 40.0) {
            hud = hud.append(Component.text("  🔥 OVERHEATING", NamedTextColor.RED));
        }

        player.sendActionBar(hud);
    }

    private BarColor getEnvBarColor(double envTemp) {
        if (envTemp <= 0.0) return BarColor.BLUE;
        if (envTemp <= 12.0) return BarColor.WHITE;
        if (envTemp <= 26.0) return BarColor.GREEN;
        if (envTemp <= 36.0) return BarColor.YELLOW;
        return BarColor.RED;
    }

    private NamedTextColor getPersonalColor(double personalTemp) {
        if (personalTemp < 35.0) return NamedTextColor.AQUA;
        if (personalTemp < 36.2) return NamedTextColor.BLUE;
        if (personalTemp <= 38.2) return NamedTextColor.GREEN;
        if (personalTemp <= 40.0) return NamedTextColor.YELLOW;
        return NamedTextColor.RED;
    }

    private String formatTemp(double value) {
        return String.format("%.1f", value);
    }

    public void removePlayer(Player player) {
        BossBar bar = playerBars.remove(player.getUniqueId());
        if (bar != null) {
            bar.removePlayer(player);
        }
    }

    public void cleanup() {
        for (BossBar bar : playerBars.values()) {
            bar.removeAll();
        }
        playerBars.clear();
    }
}