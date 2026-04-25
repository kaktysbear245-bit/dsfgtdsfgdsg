package ru.capturegame.chat;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameSession;
import ru.capturegame.game.GameTeam;
import ru.capturegame.utils.MessageUtils;

import java.util.*;

public class ChatListener implements Listener {

    private final CapturePlugin plugin;
    private final Map<UUID, Long> localCooldowns  = new HashMap<>();
    private final Map<UUID, Long> globalCooldowns = new HashMap<>();
    private final Map<UUID, Long> teamCooldowns   = new HashMap<>();

    public ChatListener(CapturePlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        String world  = player.getWorld().getName();
        ChatConfig cfg = plugin.getChatConfig();

        if (!cfg.isWorldEnabled(world)) return;

        event.setCancelled(true);
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());
        UUID uuid = player.getUniqueId();
        if (!player.hasPermission("capturegame.admin")) {
            // 1. Убираем & цветовые коды
            message = message.replaceAll("&[0-9a-fA-FrRkKlLmMnNoO]", "").replace("&", "");

            // 2. Лимит 150 символов
            if (message.length() > 150) {
                message = message.substring(0, 150);
                ru.capturegame.utils.MessageUtils.sendSystem(player,
                    "&7Сообщение обрезано до 150 символов.");
            }

            // 3. Флуд заглавными: если >10 заглавных — лишние переводим в строчные
            int upperCount = 0;
            for (char ch : message.toCharArray())
                if (Character.isUpperCase(ch)) upperCount++;
            if (upperCount > 10) {
                StringBuilder sb = new StringBuilder();
                int kept = 0;
                for (char ch : message.toCharArray()) {
                    if (Character.isUpperCase(ch)) {
                        if (kept < 10) { sb.append(ch); kept++; }
                        else sb.append(Character.toLowerCase(ch));
                    } else {
                        sb.append(ch);
                    }
                }
                message = sb.toString();
            }
        }

        GameSession session = plugin.getGameManager().getSessionByPlayer(uuid);
        if (session != null) {
            ru.capturegame.utils.MessageUtils.sendSystem(player,
                "&7Вы в игре. &f/team &7— своей команде, &f/lc &7— локальный чат.");
            return;
        }

        if (message.startsWith(cfg.getGlobalTrigger()) && cfg.isGlobalEnabled()) {
            message = message.substring(cfg.getGlobalTrigger().length());
            if (!checkCooldown(player, globalCooldowns, cfg.getGlobalCooldown())) return;
            sendGlobalChat(player, message, cfg);
        } else if (cfg.isLocalEnabled()) {
            if (!checkCooldown(player, localCooldowns, cfg.getLocalCooldown())) return;
            sendLocalChat(player, message, cfg);
        } else {
            if (!checkCooldown(player, globalCooldowns, cfg.getGlobalCooldown())) return;
            sendGlobalChat(player, message, cfg);
        }
    }

    private void sendLocalChat(Player player, String message, ChatConfig cfg) {
        String prefix   = cfg.getLocalPrefix();
        String sysColor = plugin.getPluginConfig2().getSystemPrefixColor();
        net.kyori.adventure.text.Component formatted = MessageUtils.colorize(sysColor + prefix + " &f" + player.getName() + "&7: " + message);
        int radius = cfg.getLocalRadius();

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getWorld().equals(player.getWorld())) continue;
            if (p.getLocation().distance(player.getLocation()) > radius) continue;
            p.sendMessage(formatted);
        }
    }

    private void sendGlobalChat(Player player, String message, ChatConfig cfg) {
        String prefix   = cfg.getGlobalPrefix();
        String sysColor = plugin.getPluginConfig2().getSystemPrefixColor();
        net.kyori.adventure.text.Component formatted = MessageUtils.colorize(sysColor + prefix + " &f" + player.getName() + "&7: " + message);
        int radius = cfg.getGlobalRadius();
        if (radius <= 0) {
            Bukkit.getServer().broadcast(formatted);
        } else {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.getWorld().equals(player.getWorld())) continue;
                if (p.getLocation().distance(player.getLocation()) <= radius) {
                    p.sendMessage(formatted);
                }
            }
        }
    }

    private boolean checkCooldown(Player player, Map<UUID, Long> map, int seconds) {
        if (seconds <= 0) return true;
        long now = System.currentTimeMillis();
        long last = map.getOrDefault(player.getUniqueId(), 0L);
        long diff = now - last;
        if (diff < seconds * 1000L) {
            long remaining = (seconds * 1000L - diff) / 1000 + 1;
            player.sendMessage(MessageUtils.colorize("&cПодождите ещё &e" + remaining + " &cсек."));
            return false;
        }
        map.put(player.getUniqueId(), now);
        return true;
    }

    private String getTeamColorCode(String color) {
        return switch (color.toUpperCase()) {
            case "RED"                  -> "§c";
            case "GREEN", "LIME"        -> "§a";
            case "BLUE"                 -> "§9";
            case "YELLOW", "GOLD"       -> "§e";
            case "CYAN"                 -> "§b";
            case "PURPLE", "MAGENTA"    -> "§d";
            case "PINK"                 -> "§d";
            case "ORANGE"               -> "§6";
            case "WHITE"                -> "§f";
            default                     -> "§7";
        };
    }
}
