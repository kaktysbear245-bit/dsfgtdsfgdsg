package ru.capturegame.stats;

import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.*;
import org.bukkit.entity.*;
import org.bukkit.scheduler.BukkitTask;
import ru.capturegame.CapturePlugin;
import ru.capturegame.utils.MessageUtils;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class LeaderboardManager {

    private final CapturePlugin plugin;
    private final File file;
    private final Map<String, Leaderboard> boards = new LinkedHashMap<>();
    private BukkitTask autoTask;

    private int autoUpdateSeconds = 10;

    // Медали для топ-10
    private static final String[] MEDALS = {
        "&#FFD700✦ &e&l1.", // золото
        "&#C0C0C0✦ &7&l2.", // серебро
        "&#CD7F32✦ &6&l3.", // бронза
        "&8✧ &74.",
        "&8✧ &75.",
        "&8✧ &76.",
        "&8✧ &77.",
        "&8✧ &78.",
        "&8✧ &79.",
        "&8✧ &710.",
    };

    // Цвета строк значений (градиент от яркого к тусклому)
    private static final String[] VALUE_COLORS = {
        "&#FFD700", "&#E8C84A", "&#D4B94A", "&#BFAA4A",
        "&#A89A4A", "&#909060", "&#787878", "&#686868",
        "&#585858", "&#484848"
    };

    public static class Leaderboard {
        public String id;
        public StatsManager.StatType type;
        public Location location;
        public String entityTag;
        public String customTitle = "";
        public String titleColor  = "&#FFD700";
        public String separator   = "&#4A4A6A&m                    ";
        public int    topSize     = 10;
        public boolean fixed      = true;
        public int     scrollOffset = 0;

        public Leaderboard(String id, StatsManager.StatType type, Location location) {
            this.id = id; this.type = type; this.location = location;
            this.entityTag = "lb_" + id;
        }

        public String getFormattedTitle() {
            String title = customTitle.isEmpty() ? type.displayName : customTitle;
            return titleColor + "&l" + title;
        }
    }

    public LeaderboardManager(CapturePlugin plugin) {
        this.plugin = plugin;
        this.file   = new File(plugin.getDataFolder(), "leaderboards.yml");
    }

    public void load() {
        if (!file.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        autoUpdateSeconds = cfg.getInt("auto-update-seconds", 10);

        ConfigurationSection sec = cfg.getConfigurationSection("boards");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            try {
                StatsManager.StatType type = StatsManager.StatType.valueOf(
                        sec.getString(id + ".type", "KILLS"));
                World world = Bukkit.getWorld(sec.getString(id + ".world", "world"));
                if (world == null) continue;
                Location loc = new Location(world,
                        sec.getDouble(id + ".x"),
                        sec.getDouble(id + ".y"),
                        sec.getDouble(id + ".z"));
                Leaderboard lb = new Leaderboard(id, type, loc);
                lb.customTitle = sec.getString(id + ".customTitle", "");
                lb.titleColor  = sec.getString(id + ".titleColor", "&#FFD700");
                lb.separator   = sec.getString(id + ".separator", "&#4A4A6A&m                    ");
                lb.topSize     = sec.getInt(id + ".topSize", 10);
                lb.fixed       = sec.getBoolean(id + ".fixed", true);
                boards.put(id, lb);
            } catch (Exception e) {
                plugin.getLogger().warning("lb load " + id + ": " + e.getMessage());
            }
        }
    }

    public void save() {
        FileConfiguration cfg = new YamlConfiguration();
        cfg.set("auto-update-seconds", autoUpdateSeconds);
        for (Leaderboard lb : boards.values()) {
            String p = "boards." + lb.id;
            cfg.set(p + ".type",        lb.type.name());
            cfg.set(p + ".world",       lb.location.getWorld().getName());
            cfg.set(p + ".x",           lb.location.getX());
            cfg.set(p + ".y",           lb.location.getY());
            cfg.set(p + ".z",           lb.location.getZ());
            cfg.set(p + ".customTitle", lb.customTitle);
            cfg.set(p + ".titleColor",  lb.titleColor);
            cfg.set(p + ".separator",   lb.separator);
            cfg.set(p + ".topSize",     lb.topSize);
            cfg.set(p + ".fixed",       lb.fixed);
        }
        try { cfg.save(file); } catch (IOException e) {
            plugin.getLogger().severe("lb save: " + e.getMessage());
        }
    }

    public void startAutoUpdate() {
        if (autoTask != null) autoTask.cancel();
        autoTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Leaderboard lb : boards.values()) refresh(lb, null);
        }, 20L, autoUpdateSeconds * 20L);
    }

    public void stopAutoUpdate() {
        if (autoTask != null) { autoTask.cancel(); autoTask = null; }
    }

    public void addBoard(Leaderboard lb) {
        boards.put(lb.id, lb);
        save();
        refresh(lb, null);
    }

    public void removeBoard(String id) {
        Leaderboard lb = boards.remove(id);
        if (lb != null) { removeEntities(lb); save(); }
    }

    public Map<String, Leaderboard> getBoards() { return boards; }

    public void refreshAll() {
        for (Leaderboard lb : boards.values()) refresh(lb, null);
    }

    public void refreshForPlayer(org.bukkit.entity.Player player) {
        for (Leaderboard lb : boards.values()) refresh(lb, player);
    }

    private void refresh(Leaderboard lb, org.bukkit.entity.Player viewer) {
        if (lb.location.getWorld() == null) return;
        removeEntities(lb);

        List<StatsManager.TopEntry> allTop =
                plugin.getStatsManager().getTopEntries(lb.type, lb.topSize + 20);

        // Скролл
        if (!lb.fixed && allTop.size() > lb.topSize) {
            int maxOffset = allTop.size() - lb.topSize;
            lb.scrollOffset = (lb.scrollOffset + lb.topSize) % (maxOffset + lb.topSize);
            if (lb.scrollOffset > maxOffset) lb.scrollOffset = 0;
        } else {
            lb.scrollOffset = 0;
        }

        int from = Math.min(lb.scrollOffset, Math.max(0, allTop.size() - lb.topSize));
        List<StatsManager.TopEntry> top = allTop.subList(from, Math.min(from + lb.topSize, allTop.size()));

        List<String> lines = new ArrayList<>();

        // Заголовок с декором
        lines.add("&#4A4A8A&m        &r " + lb.getFormattedTitle() + " &#4A4A8A&m        ");
        lines.add("");

        // Строки топа
        for (int i = 0; i < lb.topSize; i++) {
            int globalRank = from + i + 1;
            String medal = globalRank <= MEDALS.length ? MEDALS[globalRank - 1] : "&8✧ &7" + globalRank + ".";
            String valueColor = i < VALUE_COLORS.length ? VALUE_COLORS[i] : "&7";
            if (i < top.size()) {
                StatsManager.TopEntry e = top.get(i);
                lines.add(medal + " &f" + e.name + " &8— " + valueColor + e.value);
            } else {
                lines.add(medal + " &8—");
            }
        }

        lines.add("");

        // Строка «Ваше место»
        if (viewer != null) {
            int rank = plugin.getStatsManager().getRank(viewer.getUniqueId(), lb.type);
            int val  = plugin.getStatsManager().get(viewer.getUniqueId(), lb.type);
            lines.add("&#8888AA&lВаше место: &e#" + rank + " &8(&f" + val + "&8)");
        } else {
            lines.add("&#8888AA&lВаше место: &8—");
        }

        spawnLines(lb, lines);
    }

    private void spawnLines(Leaderboard lb, List<String> lines) {
        Location base = lb.location.clone();
        double step = 0.275;
        int total = lines.size();
        for (int i = 0; i < total; i++) {
            double y = (total - 1 - i) * step;
            final String text = lines.get(i);
            final String tag  = lb.entityTag;
            Location loc = base.clone().add(0, y, 0);
            loc.getWorld().spawn(loc, TextDisplay.class, td -> {
                td.text(MessageUtils.colorize(text));
                td.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                td.setPersistent(true);
                td.setSeeThrough(false);
                td.setShadowRadius(0f);
                td.setShadowStrength(0f);
                td.addScoreboardTag(tag);
                // Выравнивание по центру
                td.setAlignment(org.bukkit.entity.TextDisplay.TextAlignment.CENTER);
                // Без фона
                td.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
            });
        }
    }

    private void removeEntities(Leaderboard lb) {
        if (lb.location.getWorld() == null) return;
        lb.location.getWorld().getNearbyEntities(lb.location, 2, 6, 2).stream()
            .filter(e -> e instanceof TextDisplay)
            .filter(e -> e.getScoreboardTags().contains(lb.entityTag))
            .forEach(org.bukkit.entity.Entity::remove);
    }
}
