package ru.capturegame.stats;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import ru.capturegame.CapturePlugin;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

public class StatsManager {

    public enum StatType {
        KILLS("kills",   "Лидеры убийств"),
        DEATHS("deaths", "Лидеры смертей"),
        WINS("wins",     "Лидеры побед"),
        LOSSES("losses", "Лидеры поражений"),
        RATING("rating",  "Лидеры по рейтингу"),
        COINS("coins",    "Лидеры по монетам"),
        SEACOINS("seacoins", "Лидеры по си-коинам");

        public final String key;
        public final String displayName;
        StatType(String key, String displayName) { this.key = key; this.displayName = displayName; }
    }

    public static class TopEntry {
        public final UUID uuid;
        public final String name;
        public final int value;
        public TopEntry(UUID uuid, String name, int value) {
            this.uuid = uuid; this.name = name; this.value = value;
        }
    }

    private final CapturePlugin plugin;
    private final File file;
    private final Map<UUID, Map<String, Integer>> data  = new HashMap<>();
    private final Map<UUID, String>               names = new HashMap<>();

    public StatsManager(CapturePlugin plugin) {
        this.plugin = plugin;
        this.file   = new File(plugin.getDataFolder(), "stats.yml");
    }

    public void load() {
        if (!file.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        var sec = cfg.getConfigurationSection("players");
        if (sec == null) return;
        for (String uuidStr : sec.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(uuidStr);
                Map<String, Integer> stats = new HashMap<>();
                for (StatType t : StatType.values())
                    stats.put(t.key, sec.getInt(uuidStr + "." + t.key, 0));
                data.put(uuid, stats);
                names.put(uuid, sec.getString(uuidStr + ".name", uuidStr));
            } catch (Exception ignored) {}
        }
    }

    public void save() {
        FileConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, Map<String, Integer>> e : data.entrySet()) {
            String path = "players." + e.getKey();
            cfg.set(path + ".name", names.getOrDefault(e.getKey(), "Unknown"));
            for (Map.Entry<String, Integer> s : e.getValue().entrySet())
                cfg.set(path + "." + s.getKey(), s.getValue());
        }
        try { cfg.save(file); }
        catch (IOException ex) { plugin.getLogger().warning("stats save: " + ex.getMessage()); }
    }

    public void add(UUID uuid, String playerName, StatType type, int amount) {
        names.put(uuid, playerName);
        Map<String, Integer> playerData = data.computeIfAbsent(uuid, k -> new HashMap<>());
        if (type == StatType.RATING) {
            // Рейтинг начинается с 1000, не с 0
            int current = playerData.getOrDefault(type.key, 1000);
            playerData.put(type.key, Math.max(1, current + amount));
        } else {
            playerData.merge(type.key, amount, Integer::sum);
        }
        // Обновляем TAB placeholder'ы для игрока
        updateTabPlaceholders(uuid);
    }

    public int get(UUID uuid, StatType type) {
        int defaultVal = type == StatType.RATING ? 1000 : 0;
        return data.getOrDefault(uuid, Collections.emptyMap()).getOrDefault(type.key, defaultVal);
    }

    /** Устанавливает значение напрямую (для рейтинга) */
    public void set(UUID uuid, String playerName, StatType type, int value) {
        names.put(uuid, playerName);
        data.computeIfAbsent(uuid, k -> new java.util.HashMap<>()).put(type.key, value);
        // Обновляем TAB placeholder'ы для игрока
        updateTabPlaceholders(uuid);
    }

    public List<TopEntry> getTopEntries(StatType type, int limit) {
        int defaultVal = type == StatType.RATING ? 1000 : 0;
        return data.entrySet().stream()
            .sorted((a, b) -> b.getValue().getOrDefault(type.key, defaultVal)
                            - a.getValue().getOrDefault(type.key, defaultVal))
            .limit(limit)
            .map(e -> new TopEntry(e.getKey(),
                    names.getOrDefault(e.getKey(), "?"),
                    e.getValue().getOrDefault(type.key, defaultVal)))
            .collect(Collectors.toList());
    }

    public int getRank(UUID uuid, StatType type) {
        int defaultVal = type == StatType.RATING ? 1000 : 0;
        int val = get(uuid, type);
        return (int) data.values().stream()
                .filter(m -> m.getOrDefault(type.key, defaultVal) > val)
                .count() + 1;
    }

    /**
     * Сброс всей статистики.
     * При сбросе рейтинг устанавливается в 1000 для всех игроков.
     */
    public void resetAll() {
        // При сбросе сохраняем только рейтинг = 1000 для всех
        Map<UUID, String> oldNames = new HashMap<>(names);
        data.clear();
        names.clear();
        // Устанавливаем рейтинг 1000 для всех кто был
        for (Map.Entry<UUID, String> e : oldNames.entrySet()) {
            names.put(e.getKey(), e.getValue());
            data.computeIfAbsent(e.getKey(), k -> new HashMap<>()).put(StatType.RATING.key, 1000);
        }
        save();
    }
    public Map<UUID, String> getNames() { return names; }
    
    /**
     * Обновляет TAB placeholder'ы для игрока
     * Вызывается после изменения статистики
     */
    private void updateTabPlaceholders(UUID uuid) {
        try {
            // Получаем онлайн игрока по UUID
            org.bukkit.entity.Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                // Обновляем TAB placeholder'ы
                ru.capturegame.tab.TabIntegration.updatePlayer(player);
            }
        } catch (Exception ignored) {
            // Игнорируем ошибки обновления TAB
        }
    }
}
