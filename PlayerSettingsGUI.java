package ru.capturegame.commands;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameSession;
import ru.capturegame.game.GameTeam;
import ru.capturegame.utils.MessageUtils;

import java.util.UUID;

/**
 * /team <сообщение> — чат внутри игровой сессии.
 * Работает только во время игры.
 */
public class TeamChatCommand implements CommandExecutor {

    private final CapturePlugin plugin;

    public TeamChatCommand(CapturePlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }

        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) {
            MessageUtils.sendSystem(player, "&cВы не в игре. Команда /team доступна только во время игры.");
            return true;
        }

        if (args.length == 0) {
            MessageUtils.sendSystem(player, "&7Использование: &f/team <сообщение>");
            return true;
        }

        String message = String.join(" ", args);
        GameTeam team = session.getTeamByPlayer(player.getUniqueId());

        // Формат: [ЦветКоманды][НазваниеКоманды] Ник: сообщение
        String prefix = team != null
                ? getColorCode(team.getColor()) + "[" + team.getName() + "] "
                : "&7[Игрок] ";
        String formatted = prefix + "&f" + player.getName() + "&7: &f" + message;

        // Рассылаем только членам своей команды
        if (team != null) {
            for (UUID uid : team.getMembers()) {
                Player p = Bukkit.getPlayer(uid);
                if (p != null) p.sendMessage(MessageUtils.colorize(formatted));
            }
        } else {
            player.sendMessage(MessageUtils.colorize(formatted));
        }

        return true;
    }

    private String getColorCode(String color) {
        return switch (color.toUpperCase()) {
            case "RED"    -> "&c";
            case "BLUE"   -> "&9";
            case "GREEN"  -> "&a";
            case "YELLOW" -> "&e";
            case "GOLD"   -> "&6";
            case "PURPLE" -> "&5";
            case "CYAN"   -> "&b";
            case "WHITE"  -> "&f";
            default       -> "&7";
        };
    }
}
