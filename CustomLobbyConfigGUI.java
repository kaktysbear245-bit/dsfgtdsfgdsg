package ru.capturegame.commands;

import org.bukkit.command.*;
import org.bukkit.entity.Player;
import ru.capturegame.CapturePlugin;
import ru.capturegame.effects.EffectItem;
import ru.capturegame.utils.MessageUtils;

import java.util.*;

/**
 * /effects          — хранилище эффектов игрока
 * /effects shop     — магазин
 */
public class EffectsCommand implements CommandExecutor, TabCompleter {

    private final CapturePlugin plugin;
    public EffectsCommand(CapturePlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Только для игроков."); return true; }

        if (args.length == 0 || args[0].equalsIgnoreCase("my")) {
            plugin.getEffectsShopGUI().openMain(p);
            return true;
        }

        if (args[0].equalsIgnoreCase("shop")) {
            plugin.getEffectsShopGUI().openMain(p);
            return true;
        }
        if (args[0].equalsIgnoreCase("settings")) {
            if (!p.hasPermission("capturegame.admin")) {
                p.sendMessage("§cНет прав."); return true;
            }
            plugin.getEffectsSettingsGUI().open(p);
            return true;
        }
        p.sendMessage("Использование: /effects [shop|settings]");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        if (args.length == 1) return List.of("shop", "settings");
        return List.of();
    }
}
