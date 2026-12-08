package id.my.javrock.fish;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class ConfigManager {

    private final JavaPlugin plugin;
    private final Map<Integer, FishModels.RodTier> rods = new LinkedHashMap<>();
    private final Map<String, FishModels.RareFish> fishes = new LinkedHashMap<>();

    private Location pos1;
    private Location pos2;

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void loadAll() {
        plugin.reloadConfig();
        rods.clear();
        fishes.clear();

        ConfigurationSection rodSec = plugin.getConfig().getConfigurationSection("rods");
        if (rodSec != null) {
            for (String key : rodSec.getKeys(false)) {
                int tier;
                try {
                    tier = Integer.parseInt(key);
                } catch (NumberFormatException e) {
                    continue;
                }
                ConfigurationSection s = rodSec.getConfigurationSection(key);
                if (s == null) continue;
                rods.put(tier, new FishModels.RodTier(
                        tier,
                        s.getString("name", "Pancingan Tier " + tier),
                        s.getString("gradient-start", "#00D2FF"),
                        s.getString("gradient-end", "#0A2472"),
                        s.getDouble("price", 500.0 * tier),
                        s.getInt("luck-level", tier),
                        s.getInt("lure-level", tier),
                        s.getDouble("rare-bonus-chance", 0.05 * tier),
                        s.getStringList("lore")
                ));
            }
        }

        ConfigurationSection fishSec = plugin.getConfig().getConfigurationSection("fishes");
        if (fishSec != null) {
            for (String id : fishSec.getKeys(false)) {
                ConfigurationSection s = fishSec.getConfigurationSection(id);
                if (s == null) continue;
                Material mat = Material.matchMaterial(s.getString("material", "COD").toUpperCase());
                if (mat == null) mat = Material.COD;

                fishes.put(id, new FishModels.RareFish(
                        id,
                        s.getString("name", id),
                        s.getString("tier", "T1"),
                        mat,
                        s.getString("gradient-start", "#00D2FF"),
                        s.getString("gradient-end", "#0A2472"),
                        s.getDouble("price", 25.0),
                        s.getDouble("weight", 10.0),
                        s.getInt("min-rod-tier", 1),
                        s.getBoolean("broadcast", false)
                ));
            }
        }

        loadZone();
    }

    private void loadZone() {
        pos1 = null;
        pos2 = null;
        if (!plugin.getConfig().getBoolean("fishing-zone.enabled", false)) return;
        String worldName = plugin.getConfig().getString("fishing-zone.world", "world");
        World w = Bukkit.getWorld(worldName);
        if (w == null) return;

        double x1 = plugin.getConfig().getDouble("fishing-zone.pos1.x");
        double y1 = plugin.getConfig().getDouble("fishing-zone.pos1.y");
        double z1 = plugin.getConfig().getDouble("fishing-zone.pos1.z");
        double x2 = plugin.getConfig().getDouble("fishing-zone.pos2.x");
        double y2 = plugin.getConfig().getDouble("fishing-zone.pos2.y");
        double z2 = plugin.getConfig().getDouble("fishing-zone.pos2.z");

        pos1 = new Location(w, x1, y1, z1);
        pos2 = new Location(w, x2, y2, z2);
    }

    public void setPos1(Location loc) {
        this.pos1 = loc.clone();
        saveZoneIfReady();
    }

    public void setPos2(Location loc) {
        this.pos2 = loc.clone();
        saveZoneIfReady();
    }

    public void clearZone() {
        this.pos1 = null;
        this.pos2 = null;
        plugin.getConfig().set("fishing-zone.enabled", false);
        plugin.saveConfig();
    }

    private void saveZoneIfReady() {
        if (pos1 != null && pos2 != null && pos1.getWorld() != null && pos1.getWorld().equals(pos2.getWorld())) {
            plugin.getConfig().set("fishing-zone.enabled", true);
            plugin.getConfig().set("fishing-zone.world", pos1.getWorld().getName());
            plugin.getConfig().set("fishing-zone.pos1.x", pos1.getBlockX());
            plugin.getConfig().set("fishing-zone.pos1.y", pos1.getBlockY());
            plugin.getConfig().set("fishing-zone.pos1.z", pos1.getBlockZ());
            plugin.getConfig().set("fishing-zone.pos2.x", pos2.getBlockX());
            plugin.getConfig().set("fishing-zone.pos2.y", pos2.getBlockY());
            plugin.getConfig().set("fishing-zone.pos2.z", pos2.getBlockZ());
            plugin.saveConfig();
        }
    }

    public boolean isInsideZone(Location loc) {
        if (!plugin.getConfig().getBoolean("settings.require-zone", true)) return true;
        if (!plugin.getConfig().getBoolean("fishing-zone.enabled", false)) return true;
        if (pos1 == null || pos2 == null || loc == null || loc.getWorld() == null) return false;
        if (!loc.getWorld().equals(pos1.getWorld())) return false;

        int minX = Math.min(pos1.getBlockX(), pos2.getBlockX());
        int maxX = Math.max(pos1.getBlockX(), pos2.getBlockX());
        int minY = Math.min(pos1.getBlockY(), pos2.getBlockY());
        int maxY = Math.max(pos1.getBlockY(), pos2.getBlockY());
        int minZ = Math.min(pos1.getBlockZ(), pos2.getBlockZ());
        int maxZ = Math.max(pos1.getBlockZ(), pos2.getBlockZ());

        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();

        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public FishModels.RareFish rollFish(int rodTier) {
        FishModels.RodTier rod = rods.get(rodTier);
        double bonus = rod != null ? rod.rareBonusChance() : 0.0;

        List<FishModels.RareFish> eligible = new ArrayList<>();
        double totalWeight = 0.0;

        for (FishModels.RareFish fish : fishes.values()) {
            if (rodTier >= fish.minRodTier()) {
                double effectiveWeight = fish.weight();
                if (!fish.tier().equalsIgnoreCase("T1")) {
                    effectiveWeight *= (1.0 + bonus);
                }
                eligible.add(fish);
                totalWeight += effectiveWeight;
            }
        }

        if (eligible.isEmpty() || totalWeight <= 0) return null;

        double r = ThreadLocalRandom.current().nextDouble(totalWeight);
        double cumulative = 0.0;
        for (FishModels.RareFish fish : eligible) {
            double effectiveWeight = fish.weight();
            if (!fish.tier().equalsIgnoreCase("T1")) {
                effectiveWeight *= (1.0 + bonus);
            }
            cumulative += effectiveWeight;
            if (r <= cumulative) {
                return fish;
            }
        }
        return eligible.get(eligible.size() - 1);
    }

    public Map<Integer, FishModels.RodTier> getRods() {
        return Collections.unmodifiableMap(rods);
    }

    public Map<String, FishModels.RareFish> getFishes() {
        return Collections.unmodifiableMap(fishes);
    }

    public double getBaitUnitPrice() {
        return plugin.getConfig().getDouble("settings.bait-price-per-unit", 15.0);
    }

    public boolean isConsumeBaitOnCast() {
        return plugin.getConfig().getBoolean("settings.consume-bait-on-cast", true);
    }

    public String getMainGuiTitle() {
        return plugin.getConfig().getString("settings.gui-title-main", "<gradient:#0A2472:#00D2FF>ᴊᴀᴠʀᴏᴄᴋ ꜰɪꜱʜɪɴɢ</gradient>");
    }

    public String getFishGuiTitle() {
        return plugin.getConfig().getString("settings.gui-title-fish", "<gradient:#FF8008:#FFC837>ᴅᴀꜰᴛᴀʀ ɪᴋᴀɴ ʟᴀɴɢᴋᴀ</gradient>");
    }
}
