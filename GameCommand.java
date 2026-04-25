package ru.capturegame.kit;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import ru.capturegame.CapturePlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class KitManager {

    private final CapturePlugin plugin;
    private final Map<String, Kit> kits = new LinkedHashMap<>();
    private File kitsFile;

    public KitManager(CapturePlugin plugin) {
        this.plugin = plugin;
        kitsFile = new File(plugin.getDataFolder(), "kits.yml");
    }

    public void load() {
        if (!kitsFile.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(kitsFile);
        ConfigurationSection section = cfg.getConfigurationSection("kits");
        if (section == null) return;

        for (String id : section.getKeys(false)) {
            ConfigurationSection ks = section.getConfigurationSection(id);
            if (ks == null) continue;
            String displayName = ks.getString("displayName", id);
            Kit kit = new Kit(id, displayName);
            kit.setIconMaterial(ks.getString("iconMaterial", "CHEST"));

            ConfigurationSection itemsSection = ks.getConfigurationSection("items");
            if (itemsSection != null) {
                for (String slotStr : itemsSection.getKeys(false)) {
                    int slot;
                    try { slot = Integer.parseInt(slotStr); } catch (NumberFormatException e) { continue; }
                    ConfigurationSection is = itemsSection.getConfigurationSection(slotStr);
                    if (is == null) continue;

                    Kit.KitItem ki = new Kit.KitItem();
                    // Use reflection-free deserialization
                    loadKitItem(ki, is);
                    kit.getItems().put(slot, ki);
                }
            }
            kits.put(id, kit);
        }
    }

    private void loadKitItem(Kit.KitItem ki, ConfigurationSection s) {
        try {
            java.lang.reflect.Field matField = Kit.KitItem.class.getDeclaredField("material");
            matField.setAccessible(true);
            matField.set(ki, s.getString("material", "STONE"));

            java.lang.reflect.Field amtField = Kit.KitItem.class.getDeclaredField("amount");
            amtField.setAccessible(true);
            amtField.set(ki, s.getInt("amount", 1));

            java.lang.reflect.Field nameField = Kit.KitItem.class.getDeclaredField("displayName");
            nameField.setAccessible(true);
            nameField.set(ki, s.getString("displayName", null));

            java.lang.reflect.Field loreField = Kit.KitItem.class.getDeclaredField("lore");
            loreField.setAccessible(true);
            loreField.set(ki, s.getStringList("lore"));

            java.lang.reflect.Field enchField = Kit.KitItem.class.getDeclaredField("enchants");
            enchField.setAccessible(true);
            Map<String, Integer> enchants = new LinkedHashMap<>();
            ConfigurationSection es = s.getConfigurationSection("enchants");
            if (es != null) {
                for (String key : es.getKeys(false)) enchants.put(key, es.getInt(key));
            }
            enchField.set(ki, enchants);

            // Загрузка зелий
            java.lang.reflect.Field ptField = Kit.KitItem.class.getDeclaredField("potionType");
            ptField.setAccessible(true);
            ptField.set(ki, s.getString("potionType", null));

            java.lang.reflect.Field peField = Kit.KitItem.class.getDeclaredField("potionEffects");
            peField.setAccessible(true);
            peField.set(ki, s.getStringList("potionEffects"));
        } catch (Exception e) {
            plugin.getLogger().warning("Ошибка загрузки KitItem: " + e.getMessage());
        }
    }

    public void save() {
        FileConfiguration cfg = new YamlConfiguration();
        for (Kit kit : kits.values()) {
            String path = "kits." + kit.getId();
            cfg.set(path + ".displayName", kit.getDisplayName());
            cfg.set(path + ".iconMaterial", kit.getIconMaterial());
            for (Map.Entry<Integer, Kit.KitItem> entry : kit.getItems().entrySet()) {
                String iPath = path + ".items." + entry.getKey();
                Kit.KitItem ki = entry.getValue();
                cfg.set(iPath + ".material", ki.getMaterial());
                cfg.set(iPath + ".amount", ki.getAmount());
                if (ki.getDisplayName() != null) cfg.set(iPath + ".displayName", ki.getDisplayName());
                if (!ki.getLore().isEmpty()) cfg.set(iPath + ".lore", ki.getLore());
                if (!ki.getEnchants().isEmpty()) {
                    for (Map.Entry<String, Integer> e : ki.getEnchants().entrySet()) {
                        cfg.set(iPath + ".enchants." + e.getKey(), e.getValue());
                    }
                }
                // Сохранение зелий
                if (ki.getPotionType() != null) cfg.set(iPath + ".potionType", ki.getPotionType());
                if (ki.getPotionEffects() != null && !ki.getPotionEffects().isEmpty())
                    cfg.set(iPath + ".potionEffects", ki.getPotionEffects());
            }
        }
        try { cfg.save(kitsFile); }
        catch (IOException e) { plugin.getLogger().severe("Не удалось сохранить kits.yml: " + e.getMessage()); }
    }

    public Kit createKit(String id, String displayName) {
        Kit kit = new Kit(id, displayName);
        kits.put(id, kit);
        save();
        return kit;
    }

    public boolean removeKit(String id) {
        if (!kits.containsKey(id)) return false;
        kits.remove(id);
        save();
        return true;
    }

    public Kit getKit(String id) { return kits.get(id); }
    public Collection<Kit> getAllKits() { return kits.values(); }
}
