package ru.capturegame.token;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import ru.capturegame.CapturePlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Токены для запуска игр.
 * Каждый игрок имеет дневной лимит (по группе LuckPerms).
 * Токен тратится при старте игры. Обновляются каждые 24ч.
 */
public class TokenManager {

    /** Значение "бесконечные токены" (хранится как -1, отображается как ∞) */
    public static final int INF = -1;


    private static final int DEFAULT_DAILY = 1;
    private final CapturePlugin plugin;
    private final File file;

    private final Map<UUID, Integer> tokens    = new HashMap<>();
    private final Map<UUID, Long>    lastReset = new HashMap<>();
    // группа -> дневной лимит
    private final Map<String, Integer> groupDaily = new LinkedHashMap<>();

    private BukkitTask resetTask;

    public TokenManager(CapturePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "tokens.yml");
        groupDaily.put("default", 1);
        groupDaily.put("vip",     3);
        groupDaily.put("vip+",    5);
        groupDaily.put("premium", 10);
    }

    public void load() {
        if (!file.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection gs = cfg.getConfigurationSection("group-daily-tokens");
        if (gs != null) {
            groupDaily.clear();
            for (String g : gs.getKeys(false))
                groupDaily.put(g.toLowerCase(), gs.getInt(g, DEFAULT_DAILY));
        }
        ConfigurationSection ps = cfg.getConfigurationSection("players");
        if (ps == null) return;
        for (String uuidStr : ps.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(uuidStr);
                tokens.put(uuid, ps.getInt(uuidStr + ".tokens", DEFAULT_DAILY));
                lastReset.put(uuid, ps.getLong(uuidStr + ".last-reset", System.currentTimeMillis()));
            } catch (Exception ignored) {}
        }
    }

    public void save() {
        FileConfiguration cfg = new YamlConfiguration();
        for (var e : groupDaily.entrySet())
            cfg.set("group-daily-tokens." + e.getKey(), e.getValue());
        for (UUID uuid : tokens.keySet()) {
            String p = "players." + uuid;
            cfg.set(p + ".tokens",     tokens.get(uuid));
            cfg.set(p + ".last-reset", lastReset.getOrDefault(uuid, System.currentTimeMillis()));
        }
        try { cfg.save(file); } catch (IOException e) {
            plugin.getLogger().severe("TokenManager save: " + e.getMessage());
        }
    }

    public void startDailyReset() {
        long ticks24h = 20L * 60 * 60 * 24;
        resetTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            for (UUID uuid : new HashSet<>(tokens.keySet())) {
                tokens.put(uuid, getDailyLimit(uuid));
                lastReset.put(uuid, now);
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                ensureLoaded(p.getUniqueId());
                p.sendMessage(ru.capturegame.utils.MessageUtils.colorize(
                    "&a&l[Токены] &r&aОбновление! Теперь у вас &e"
                    + getTokens(p.getUniqueId()) + " &aтокенов."));
            }
            save();
        }, ticks24h, ticks24h);
    }

    public void stop() {
        if (resetTask != null) resetTask.cancel();
        save();
    }

    // Инициализирует игрока если его ещё нет, и сбрасывает если прошло 24ч
    private void ensureLoaded(UUID uuid) {
        long now = System.currentTimeMillis();
        long last = lastReset.getOrDefault(uuid, 0L);
        if (!tokens.containsKey(uuid) || now - last >= 86_400_000L) {
            tokens.put(uuid, getDailyLimit(uuid));
            lastReset.put(uuid, now);
            save();
        }
    }

    public int getTokens(UUID uuid) {
        ensureLoaded(uuid);
        return tokens.getOrDefault(uuid, getDailyLimit(uuid));
    }

    /** Тратит 1 токен. false — токенов нет. INF не тратится. */
    public boolean spendToken(UUID uuid) {
        ensureLoaded(uuid);
        int cur = tokens.getOrDefault(uuid, getDailyLimit(uuid));
        if (cur == INF) return true; // бесконечные — не тратим
        if (cur <= 0) return false;
        tokens.put(uuid, cur - 1);
        save();
        return true;
    }

    public void giveTokens(UUID uuid, int amount) {
        ensureLoaded(uuid);
        if (amount == INF) { tokens.put(uuid, INF); save(); return; }
        int cur = tokens.getOrDefault(uuid, 0);
        if (cur == INF) return; // уже INF — не меняем
        tokens.put(uuid, Math.max(0, cur + Math.max(0, amount)));
        save();
    }

    public void takeTokens(UUID uuid, int amount) {
        ensureLoaded(uuid);
        int cur = tokens.getOrDefault(uuid, 0);
        if (cur == INF) return; // бесконечные — нельзя забрать
        tokens.put(uuid, Math.max(0, cur - Math.max(0, amount)));
        save();
    }

    public int getDailyLimit(UUID uuid) {
        try {
            net.luckperms.api.LuckPerms lp = net.luckperms.api.LuckPermsProvider.get();
            net.luckperms.api.model.user.User user = lp.getUserManager().getUser(uuid);
            if (user != null) {
                int max = groupDaily.getOrDefault("default", DEFAULT_DAILY);
                // primaryGroup
                String primary = user.getPrimaryGroup().toLowerCase();
                if (groupDaily.containsKey(primary)) {
                    int v = groupDaily.get(primary);
                    // INF (-1) всегда побеждает
                    if (v == INF) return INF;
                    max = Math.max(max, v);
                }
                for (net.luckperms.api.node.Node node : user.getNodes()) {
                    if (node instanceof net.luckperms.api.node.types.InheritanceNode in) {
                        String g = in.getGroupName().toLowerCase();
                        if (groupDaily.containsKey(g)) {
                            int v = groupDaily.get(g);
                            if (v == INF) return INF;
                            max = Math.max(max, v);
                        }
                    }
                }
                return max;
            }
        } catch (Exception ignored) {}
        return groupDaily.getOrDefault("default", DEFAULT_DAILY);
    }

    /** Секунды до следующего сброса токенов */
    public long getSecondsUntilReset(UUID uuid) {
        long last = lastReset.getOrDefault(uuid, 0L);
        long ms = Math.max(0, last + 86_400_000L - System.currentTimeMillis());
        return ms / 1000;
    }

    /** Обнуляет токены игрока */
    public void takeAllTokens(UUID uuid) {
        tokens.put(uuid, 0);
        lastReset.put(uuid, System.currentTimeMillis());
        save();
    }

    public Map<String, Integer> getGroupDaily() { return groupDaily; }

    /** Форматирует число токенов: INF → "∞", иначе обычное число */
    public static String format(int amount) {
        return (amount == INF || amount < 0) ? "∞" : String.valueOf(amount);
    }

    public void setGroupDaily(String group, int amount) {
        groupDaily.put(group.toLowerCase(), Math.max(0, amount));
        save();
    }

    public void removeGroupDaily(String group) {
        groupDaily.remove(group.toLowerCase());
        save();
    }
}
