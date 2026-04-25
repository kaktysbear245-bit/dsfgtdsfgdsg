package ru.capturegame.commands;

import org.bukkit.command.*;
import org.bukkit.entity.Player;
import ru.capturegame.CapturePlugin;
import ru.capturegame.chat.ChatConfig;
import ru.capturegame.utils.MessageUtils;


/**
 * /lc <сообщение> — чат только для своей команды во время игры.
 */
public class LocalChatCommand implements CommandExecutor {

    private final CapturePlugin plugin;

    public LocalChatCommand(CapturePlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }

        if (args.length == 0) {
            MessageUtils.sendSystem(player, "&7Использование: &f/lc <сообщение>");
            return true;
        }

        String message = String.join(" ", args);
        ChatConfig cfg = plugin.getChatConfig();
        int radius = cfg.getLocalRadius();

        String prefix = cfg.getLocalPrefix();
        String sysColor = plugin.getPluginConfig2().getSystemPrefixColor();
        String formatted = sysColor + prefix + " &f" + player.getName() + "&7: &f" + message;

        // Рассылаем в радиусе
        int sent = 0;
        for (Player p : org.bukkit.Bukkit.getOnlinePlayers()) {
            if (!p.getWorld().equals(player.getWorld())) continue;
            if (p.getLocation().distance(player.getLocation()) <= radius) {
                p.sendMessage(MessageUtils.colorize(formatted));
                sent++;
            }
        }
        if (sent == 0) player.sendMessage(MessageUtils.colorize(formatted));

        return true;
    }

}
