package ru.capturegame.commands;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.*;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameSession;
import ru.capturegame.game.GameTeam;
import ru.capturegame.utils.GlowManager;

/**
 * /glowtest — диагностика и принудительное применение свечения.
 *
 * /glowtest info   — показать текущий скорборд и эффекты
 * /glowtest apply  — применить scoreboard + свечение через GlowManager
 * /glowtest force <red|green|...> — тест конкретного цвета вручную
 */
public class GlowTestCommand implements CommandExecutor {

    private final CapturePlugin plugin;
    private final GlowManager glowManager;

    public GlowTestCommand(CapturePlugin plugin) {
        this.plugin = plugin;
        this.glowManager = plugin.getGlobalGlowManager();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }
        String sub = args.length > 0 ? args[0].toLowerCase() : "info";
        switch (sub) {
            case "info"  -> cmdInfo(player);
            case "apply" -> cmdApply(player);
            case "force" -> cmdForce(player, args);
            default -> {
                player.sendMessage("§e/glowtest info §7— диагностика");
                player.sendMessage("§e/glowtest apply §7— применить свечение");
                player.sendMessage("§e/glowtest force <цвет> §7— тест цвета");
            }
        }
        return true;
    }

    private void cmdInfo(Player player) {
        player.sendMessage("§6=== GLOW DEBUG ===");
        boolean hasGlow = player.hasPotionEffect(PotionEffectType.GLOWING);
        player.sendMessage("§7Эффект GLOWING: " + (hasGlow ? "§aДА" : "§cНЕТ"));
        if (hasGlow) {
            PotionEffect e = player.getPotionEffect(PotionEffectType.GLOWING);
            player.sendMessage("  §7duration=" + e.getDuration() + " amp=" + e.getAmplifier());
        }
        Scoreboard sb = player.getScoreboard();
        boolean isMain = sb.equals(Bukkit.getScoreboardManager().getMainScoreboard());
        player.sendMessage("§7Скорборд: " + (isMain ? "§cГЛАВНЫЙ (плохо!)" : "§aПЕРСОНАЛЬНЫЙ (хорошо)"));

        // Копируем команды чтобы избежать ConcurrentModificationException от TAB
        java.util.List<Team> teams = new java.util.ArrayList<>(sb.getTeams());
        player.sendMessage("§7Команд в скорборде: §f" + teams.size());
        for (Team t : teams) {
            try {
                net.kyori.adventure.text.format.TextColor color = t.color();
                boolean inTeam = t.hasEntry(player.getName());
                java.util.List<String> entries = new java.util.ArrayList<>(t.getEntries());
                player.sendMessage("  §f" + t.getName()
                        + " §7color=§f" + (color != null ? color : "§cNULL")
                        + (inTeam ? " §a[ВЫ]" : "")
                        + " §7entries=" + entries.size());
            } catch (Exception ex) {
                player.sendMessage("  §cОшибка чтения команды: " + ex.getMessage());
            }
        }

        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) {
            player.sendMessage("§7Сессия: §cне найдена");
        } else {
            GameTeam myTeam = session.getTeamByPlayer(player.getUniqueId());
            player.sendMessage("§7Сессия: §aактивна, команда: " +
                    (myTeam != null ? myTeam.getFormattedName() : "§cне найдена"));
            player.sendMessage("§7Команды в сессии:");
            for (GameTeam t : session.getTeams()) {
                ChatColor cc = t.getChatColor();
                player.sendMessage("  §fid=" + t.getId()
                        + " color=" + t.getColor()
                        + " chatColor=" + (cc != null ? cc.name() : "NULL")
                        + " members=" + t.getMembers().size());
            }
        }

        // Проверяем placeholder для TAB
        if (me.clip.placeholderapi.PlaceholderAPI.containsPlaceholders("%capturegame_ingame%")) {
            String val = me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(player, "%capturegame_ingame%");
            player.sendMessage("§7%capturegame_ingame% = §f" + val
                    + (val.equals("true") ? " §a(TAB teams отключён)" : " §c(TAB teams активен — перебивает!)"));
        }

        player.sendMessage("§6==================");
    }

    private void cmdApply(Player player) {
        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) { player.sendMessage("§cВы не в игре."); return; }
        glowManager.applyGlow(player, session);
        Bukkit.getScheduler().runTaskLater(plugin, () ->
            player.sendMessage("§aСвечение применено! Используй §e/glowtest info §aдля проверки."), 3L);
    }

    private void cmdForce(Player player, String[] args) {
        NamedTextColor color = NamedTextColor.GREEN;
        if (args.length > 1) {
            color = switch (args[1].toLowerCase()) {
                case "red"         -> NamedTextColor.RED;
                case "dark_red"    -> NamedTextColor.DARK_RED;
                case "blue"        -> NamedTextColor.BLUE;
                case "dark_blue"   -> NamedTextColor.DARK_BLUE;
                case "green"       -> NamedTextColor.GREEN;
                case "dark_green"  -> NamedTextColor.DARK_GREEN;
                case "yellow"      -> NamedTextColor.YELLOW;
                case "gold"        -> NamedTextColor.GOLD;
                case "aqua"        -> NamedTextColor.AQUA;
                case "dark_aqua"   -> NamedTextColor.DARK_AQUA;
                case "purple", "light_purple" -> NamedTextColor.LIGHT_PURPLE;
                case "dark_purple" -> NamedTextColor.DARK_PURPLE;
                case "gray"        -> NamedTextColor.GRAY;
                case "dark_gray"   -> NamedTextColor.DARK_GRAY;
                case "black"       -> NamedTextColor.BLACK;
                case "white"       -> NamedTextColor.WHITE;
                default -> { player.sendMessage("§cНеизвестный цвет."); yield null; }
            };
            if (color == null) return;
        }
        Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        Team t = sb.registerNewTeam("test_glow");
        t.color(color);
        t.addEntry(player.getName());
        player.setScoreboard(sb);
        player.removePotionEffect(PotionEffectType.GLOWING);
        final NamedTextColor fc = color;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            glowManager.giveGlowEffect(player);
            player.sendMessage("§aТест: outline должен быть " + fc + ". Видишь?");
        }, 2L);
    }
}
