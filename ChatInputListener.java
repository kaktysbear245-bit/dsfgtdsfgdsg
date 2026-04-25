package ru.capturegame.commands;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import ru.capturegame.CapturePlugin;
import ru.capturegame.stats.StatsManager;
import ru.capturegame.utils.MessageUtils;

import java.util.*;

public class PlayerInfoCommand implements CommandExecutor, TabCompleter {

    private final CapturePlugin plugin;
    public PlayerInfoCommand(CapturePlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        UUID target;
        String targetName;

        if (args.length >= 1) {
            // Смотрим чужой профиль
            if (!(sender instanceof Player p) || !p.hasPermission("capturegame.admin")) {
                sender.sendMessage(col("&cНет прав для просмотра чужого профиля."));
                return true;
            }
            Optional<Map.Entry<UUID, String>> found = plugin.getStatsManager().getNames()
                    .entrySet().stream()
                    .filter(e -> e.getValue().equalsIgnoreCase(args[0]))
                    .findFirst();
            if (found.isEmpty()) {
                sender.sendMessage(col("&cИгрок &e" + args[0] + " &cне найден в базе."));
                return true;
            }
            target = found.get().getKey();
            targetName = found.get().getValue();
        } else {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("Только для игроков или укажи ник.");
                return true;
            }
            target = p.getUniqueId();
            targetName = p.getName();
        }

        StatsManager stats = plugin.getStatsManager();
        int wins     = stats.get(target, StatsManager.StatType.WINS);
        int losses   = stats.get(target, StatsManager.StatType.LOSSES);
        int kills    = stats.get(target, StatsManager.StatType.KILLS);
        int deaths   = stats.get(target, StatsManager.StatType.DEATHS);
        int rating   = stats.get(target, StatsManager.StatType.RATING);
        int coins    = stats.get(target, StatsManager.StatType.COINS);
        int seacoins = stats.get(target, StatsManager.StatType.SEACOINS);

        double kd = deaths > 0 ? Math.round((double) kills / deaths * 100) / 100.0 : kills;
        int gamesPlayed = wins + losses;
        String wl = gamesPlayed > 0 ? Math.round((double) wins / gamesPlayed * 100) + "%" : "—";

        sender.sendMessage(col("&8&m                              "));
        sender.sendMessage(col("  &f&l👤 " + targetName));
        sender.sendMessage(col("&8&m                              "));
        sender.sendMessage(col("  &7🏆 Победы:     &a" + wins + "  &8| &7💀 Поражения: &c" + losses));
        sender.sendMessage(col("  &7⚔ Убийства:   &e" + kills + "  &8| &7☠ Смерти:    &c" + deaths));
        sender.sendMessage(col("  &7📊 K/D:        &f" + kd + "  &8| &7🎯 Побед:     &f" + wl));
        sender.sendMessage(col("  &7⭐ Рейтинг:   &6" + rating));
        sender.sendMessage(col("  &7⛁  Монеты:    &e" + coins));
        sender.sendMessage(col("  &7🌊 Си-Коины:  &b" + seacoins));
        sender.sendMessage(col("&8&m                              "));

        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        if (args.length == 1) {
            List<String> names = new ArrayList<>(plugin.getStatsManager().getNames().values());
            return names.stream().filter(n -> n.toLowerCase().startsWith(args[0].toLowerCase())).toList();
        }
        return List.of();
    }

    private Component col(String s) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(s);
    }
}
