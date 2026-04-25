package ru.capturegame.commands;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameSession;
import ru.capturegame.game.GameTeam;
import ru.capturegame.utils.MessageUtils;

public class PointsCommand implements CommandExecutor {

    private final CapturePlugin plugin;

    public PointsCommand(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }

        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) {
            MessageUtils.sendSystem(player, "&cВы не находитесь в игре.");
            return true;
        }

        MessageUtils.sendSystem(player, "&6=== Очки команд ===");
        for (GameTeam team : session.getTeams()) {
            MessageUtils.send(player, "  " + team.getFormattedName()
                    + " &f: &e" + team.getPoints() + " &7/ &a" + session.getPointsToWin());
        }
        return true;
    }
}
