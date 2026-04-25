package ru.capturegame.commands;

import org.bukkit.command.*;
import org.bukkit.entity.Player;
import ru.capturegame.CapturePlugin;
import ru.capturegame.utils.MessageUtils;

public class KitCommand implements CommandExecutor {

    private final CapturePlugin plugin;

    public KitCommand(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }

        if (!plugin.getCustomKitManager().isEditing(player.getUniqueId())) {
            MessageUtils.sendSystem(player, "&cВы не в режиме создания кита.");
            return true;
        }

        if (args.length == 0) {
            MessageUtils.sendSystem(player, "&7Использование: &e/kit save <название> &7или &e/kit leave");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "save" -> {
                String kitName = plugin.getCustomKitManager().getEditingKitName(player.getUniqueId());
                plugin.getCustomKitManager().exitEditMode(player, true);

                // Вызываем коллбэк если он есть (для выбора кита в лобби)
                java.util.function.Consumer<String> callback =
                    plugin.getCustomKitManager().getAndRemoveCallback(player.getUniqueId());
                if (callback != null) callback.accept("custom:" + kitName);
            }
            case "leave" -> plugin.getCustomKitManager().exitEditMode(player, false);
            default -> MessageUtils.sendSystem(player, "&7Использование: &e/kit save <название> &7или &e/kit leave");
        }
        return true;
    }
}
