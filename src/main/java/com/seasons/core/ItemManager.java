package com.seasons.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public class ItemManager {
    private final JavaPlugin plugin;
    private final NamespacedKey itemTypeKey;

    public static final String TYPE_THERMOMETER = "thermometer";
    public static final String TYPE_HOT_COCOA = "hot_cocoa";
    public static final String TYPE_ICED_COOLER = "iced_cooler";

    public ItemManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.itemTypeKey = new NamespacedKey(plugin, "season_item_type");
    }

    public void registerRecipes() {
        // 1. Thermometer: Iron + Redstone + Glass
        ItemStack thermometer = createThermometer();
        ShapedRecipe thermoRecipe = new ShapedRecipe(new NamespacedKey(plugin, "thermometer_recipe"), thermometer);
        thermoRecipe.shape(
                " G ",
                "IRI",
                " I "
        );
        thermoRecipe.setIngredient('G', Material.GLASS);
        thermoRecipe.setIngredient('I', Material.IRON_INGOT);
        thermoRecipe.setIngredient('R', Material.REDSTONE);
        Bukkit.addRecipe(thermoRecipe);

        // 2. Hot Cocoa (Warming Drink): Glass Bottle + Cocoa Beans + Sugar
        ItemStack hotCocoa = createHotCocoa();
        ShapelessRecipe cocoaRecipe = new ShapelessRecipe(new NamespacedKey(plugin, "hot_cocoa_recipe"), hotCocoa);
        cocoaRecipe.addIngredient(Material.GLASS_BOTTLE);
        cocoaRecipe.addIngredient(Material.COCOA_BEANS);
        cocoaRecipe.addIngredient(Material.SUGAR);
        Bukkit.addRecipe(cocoaRecipe);

        // 3. Iced Berry Cooler (Cooling Drink): Glass Bottle + Sweet Berries + Snowball
        ItemStack icedCooler = createIcedCooler();
        ShapelessRecipe coolerRecipe = new ShapelessRecipe(new NamespacedKey(plugin, "iced_cooler_recipe"), icedCooler);
        coolerRecipe.addIngredient(Material.GLASS_BOTTLE);
        coolerRecipe.addIngredient(Material.SWEET_BERRIES);
        coolerRecipe.addIngredient(Material.SNOWBALL);
        Bukkit.addRecipe(coolerRecipe);
    }

    public ItemStack createThermometer() {
        ItemStack item = new ItemStack(Material.CLOCK);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("Thermometer", NamedTextColor.GOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("Right-click to read your exact", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false),
                    Component.text("Environment & Body temperatures.", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false)
            ));
            meta.getPersistentDataContainer().set(itemTypeKey, PersistentDataType.STRING, TYPE_THERMOMETER);
            item.setItemMeta(meta);
        }
        return item;
    }

    public ItemStack createHotCocoa() {
        ItemStack item = new ItemStack(Material.POTION);
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        if (meta != null) {
            meta.setColor(Color.fromRGB(139, 69, 19));
            meta.displayName(Component.text("Hot Cocoa", NamedTextColor.RED)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("Warms your body by +3.5°C", NamedTextColor.YELLOW)
                            .decoration(TextDecoration.ITALIC, false),
                    Component.text("Great for Winter blizzards!", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false)
            ));
            meta.getPersistentDataContainer().set(itemTypeKey, PersistentDataType.STRING, TYPE_HOT_COCOA);
            item.setItemMeta(meta);
        }
        return item;
    }

    public ItemStack createIcedCooler() {
        ItemStack item = new ItemStack(Material.POTION);
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        if (meta != null) {
            meta.setColor(Color.fromRGB(100, 220, 255));
            meta.displayName(Component.text("Iced Berry Cooler", NamedTextColor.AQUA)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("Cools your body by -3.5°C", NamedTextColor.BLUE)
                            .decoration(TextDecoration.ITALIC, false),
                    Component.text("Great for Summer heatwaves!", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false)
            ));
            meta.getPersistentDataContainer().set(itemTypeKey, PersistentDataType.STRING, TYPE_ICED_COOLER);
            item.setItemMeta(meta);
        }
        return item;
    }

    public String getCustomItemType(ItemStack item) {
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        return meta.getPersistentDataContainer().get(itemTypeKey, PersistentDataType.STRING);
    }
}