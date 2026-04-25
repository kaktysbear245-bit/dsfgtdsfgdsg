package ru.capturegame.stats;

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

    // Цвета номеров (1 — жёлтый, 2 — белый, 3 — золотой, остальные — серые)
    private static final String[] RANK_COLORS = {
        "&e", "&f", "&6", "&7", "&7", "&7", "&7", "&7", "&7", "&7"
    };
    // Иконки для каждого типа стата
    private static String getIcon(StatsManager.StatType type) {
        return switch (type) {
            case KILLS   -> "⚔";
            case DEATHS  -> "💀";
            case WINS    -> "🏆";
            case LOSSES  -> "💔";
            case RATING  -> "⭐";
            case COINS   -> "⛁";
            case SEACOINS -> "🌊";
        };
    }
    private static final String VALUE_COLOR = "&f";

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
            if (!customTitle.isEmpty()) return titleColor + customTitle;
            // displayName уже содержит "Лидеры убийств" и т.п. — используем как есть
            return titleColor + type.displayName;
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
                StatsManager.StatType type = StatsManager.StatType.valueOf(sec.getString(id + ".type", "KILLS"));
                World world = Bukkit.getWorld(sec.getString(id + ".world", "world"));
                if (world == null) continue;
                Location loc = new Location(world, sec.getDouble(id + ".x"), sec.getDouble(id + ".y"), sec.getDouble(id + ".z"));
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
        try { cfg.save(file); } catch (IOException e) { plugin.getLogger().severe("lb save: " + e.getMessage()); }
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

    public void addBoard(Leaderboard lb) { boards.put(lb.id, lb); save(); refresh(lb, null); }
    public void removeBoard(String id) { Leaderboard lb = boards.remove(id); if (lb != null) { removeEntities(lb); save(); } }
    public Map<String, Leaderboard> getBoards() { return boards; }
    public void updateAll() { for (Leaderboard lb : boards.values()) refresh(lb, null); }
    public void refreshForPlayer(org.bukkit.entity.Player player) { for (Leaderboard lb : boards.values()) refresh(lb, player); }

    // Удобные методы, используемые в LeaderboardGUI
    public java.util.Collection<Leaderboard> getAll() { return boards.values(); }
    public Leaderboard get(String id) { return boards.get(id); }
    public Leaderboard create(String id, StatsManager.StatType type, org.bukkit.Location location) {
        Leaderboard lb = new Leaderboard(id, type, location);
        boards.put(id, lb);
        save();
        return lb;
    }
    public void update(Leaderboard lb) { refresh(lb, null); }
    public void remove(String id) { removeBoard(id); }
    public int getAutoUpdateSeconds() { return autoUpdateSeconds; }
    public void setAutoUpdateSeconds(int seconds) {
        autoUpdateSeconds = Math.max(1, seconds);
        save();
        startAutoUpdate();
    }

    private void refresh(Leaderboard lb, org.bukkit.entity.Player viewer) {
        if (lb.location.getWorld() == null) return;
        removeEntities(lb);

        List<StatsManager.TopEntry> allTop = plugin.getStatsManager().getTopEntries(lb.type, 100);

        int from;
        if (lb.fixed) {
            // ФИКС: всегда показываем с 1-го места (смотрят топ-N начиная с 1)
            from = 0;
            lb.scrollOffset = 0;
        } else {
            // ПОДВИЖН: листаем — каждое обновление сдвигаемся на topSize вперёд
            if (allTop.size() > lb.topSize) {
                int maxOffset = allTop.size() - lb.topSize;
                lb.scrollOffset = (lb.scrollOffset + lb.topSize) % (maxOffset + lb.topSize);
                if (lb.scrollOffset > maxOffset) lb.scrollOffset = 0;
            } else {
                lb.scrollOffset = 0;
            }
            from = Math.min(lb.scrollOffset, Math.max(0, allTop.size() - lb.topSize));
        }

        List<StatsManager.TopEntry> top = allTop.subList(from, Math.min(from + lb.topSize, allTop.size()));

        List<String> lines = new ArrayList<>();
        String icon = getIcon(lb.type);

        // Заголовок — короткий разделитель + название
        lines.add("  " + lb.getFormattedTitle());
        lines.add("&#00BFFF&m──────────────");
        lines.add("");

        // Строки топа — формат: "N. Ник — значение [иконка]"
        for (int i = 0; i < lb.topSize; i++) {
            int globalRank = from + i + 1;
            String rankColor = globalRank <= RANK_COLORS.length ? RANK_COLORS[globalRank - 1] : "&7";
            if (i < top.size()) {
                StatsManager.TopEntry e = top.get(i);
                String valStr = formatNumber(e.value);
                lines.add(rankColor + globalRank + ". &f" + e.name + " &8— " + rankColor + valStr + " " + icon);
            } else {
                lines.add("&8" + globalRank + ". &7—");
            }
        }

        spawnLines(lb, lines);
    }

    /** Форматирует число: 4858 → 4,858 */
    private String formatNumber(int n) {
        return String.format("%,d", n).replace(',', ',');
    }

    private void spawnLines(Leaderboard lb, List<String> lines) {
        Location base = lb.location.clone();
        double step = 0.275;
        int total = lines.size();
        // ФИКС: голограмма неподвижная — смотрит в направлении установки (yaw)
        // ПОДВИЖН: голограмма всегда повёрнута к игроку (CENTER)
        boolean isFixed = lb.fixed;
        float yaw = lb.location.getYaw();
        for (int i = 0; i < total; i++) {
            double y = (total - 1 - i) * step;
            final String text = lines.get(i);
            final String tag  = lb.entityTag;
            Location loc = base.clone().add(0, y, 0);
            loc.getWorld().spawn(loc, TextDisplay.class, td -> {
                td.text(MessageUtils.colorize(text));
                if (isFixed) {
                    td.setBillboard(org.bukkit.entity.Display.Billboard.FIXED);
                    // Поворачиваем по yaw места установки
                    org.bukkit.util.Transformation tr = td.getTransformation();
                    org.joml.Quaternionf rot = new org.joml.Quaternionf()
                            .rotationY((float) Math.toRadians(-yaw));
                    td.setTransformation(new org.bukkit.util.Transformation(
                            tr.getTranslation(), rot, tr.getScale(), tr.getRightRotation()));
                } else {
                    td.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                }
                td.setPersistent(true);
                td.setSeeThrough(false);
                td.setShadowRadius(0f);
                td.setShadowStrength(0f);
                td.addScoreboardTag(tag);
                td.setAlignment(org.bukkit.entity.TextDisplay.TextAlignment.CENTER);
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
