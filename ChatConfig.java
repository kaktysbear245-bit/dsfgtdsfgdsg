package ru.capturegame.lobby;

import org.bukkit.configuration.file.YamlConfiguration;
import ru.capturegame.CapturePlugin;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Хранит персональные настройки игрока:
 *  - privacy: "open" | "closed"
 *  - sounds: "on" | "off"
 */
public class PlayerSettingsManager {

    private final CapturePlugin plugin;
    private final File file;
    private YamlConfiguration cfg;

    // Кеш в памяти
    private final Map<UUID, String> privacy = new HashMap<>();
    private final Map<UUID, String> sounds  = new HashMap<>();

    public PlayerSettingsManager(CapturePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "player_settings.yml");
        load();
    }

    public void load() {
        cfg = YamlConfiguration.loadConfiguration(file);
        privacy.clear();
        sounds.clear();
        if (cfg.isConfigurationSection("settings")) {
            for (String key : cfg.getConfigurationSection("settings").getKeys(false)) {
                UUID uuid = UUID.fromString(key);
                privacy.put(uuid, cfg.getString("settings." + key + ".privacy", "open"));
                sounds.put(uuid,   cfg.getString("settings." + key + ".sounds",  "on"));
            }
        }
    }

    public void save() {
        for (Map.Entry<UUID, String> e : privacy.entrySet()) {
            cfg.set("settings." + e.getKey() + ".privacy", e.getValue());
        }
        for (Map.Entry<UUID, String> e : sounds.entrySet()) {
            cfg.set("settings." + e.getKey() + ".sounds", e.getValue());
        }
        try { cfg.save(file); } catch (Exception ignored) {}
    }

    // ─── Privacy ──────────────────────────────────────────────────────────

    public String getPrivacy(UUID uuid) {
        return privacy.getOrDefault(uuid, "open");
    }

    public void setPrivacy(UUID uuid, String value) {
        privacy.put(uuid, value);
        save();
    }

    // ─── Sounds ───────────────────────────────────────────────────────────

    public boolean isSoundsEnabled(UUID uuid) {
        return !"off".equals(sounds.getOrDefault(uuid, "on"));
    }

    public void setSounds(UUID uuid, boolean enabled) {
        sounds.put(uuid, enabled ? "on" : "off");
        save();
    }
}
