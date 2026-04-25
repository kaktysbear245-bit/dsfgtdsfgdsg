package ru.capturegame.commands;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameSession;
import ru.capturegame.utils.MessageUtils;

public class RejoinCommand implements CommandExecutor {

    private final CapturePlugin plugin;

    public RejoinCommand(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }

        GameSession session = plugin.getGameManager().getRejoinSession(player.getUniqueId());
        if (session == null || !session.isActive()) {
            MessageUtils.sendSystem(player, "&cНет активной игры, к которой можно вернуться.");
            return true;
        }

        boolean success = session.rejoin(player);
        if (!success) {
            MessageUtils.sendSystem(player, "&cНе удалось вернуться в игру. Игра, возможно, уже закончилась.");
        }
        return true;
    }
}
