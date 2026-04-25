package ru.capturegame.commands;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameSession;
import ru.capturegame.utils.MessageUtils;

public class LeaveCommand implements CommandExecutor {

    private final CapturePlugin plugin;

    public LeaveCommand(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }

        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null || !session.isSpectator(player.getUniqueId())) {
            MessageUtils.sendSystem(player, "&cВы не находитесь в режиме наблюдателя.");
            return true;
        }

        session.removeSpectator(player);
        return true;
    }
}
