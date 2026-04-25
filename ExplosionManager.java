package ru.capturegame.listeners;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameSession;
import ru.capturegame.lobby.Lobby;
import ru.capturegame.utils.MessageUtils;

import java.util.UUID;

public class PlayerQuitListener implements Listener {

    private final CapturePlugin plugin;

    public PlayerQuitListener(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        // Сообщение о выходе
        ru.capturegame.config.PluginConfig cfg = plugin.getPluginConfig2();
        if (!cfg.isShowJoinMessages()) {
            event.quitMessage(null);
        } else if (cfg.isCustomJoinMessages()) {
            event.quitMessage(MessageUtils.colorize(cfg.getSystemPrefixColor() + "[-] &f" + event.getPlayer().getName()));
        }
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        // 1. Убираем с лобби-платформы (если стоял на какой-то)
        for (Lobby lobby : plugin.getLobbyManager().getAllLobbies()) {
            if (lobby.getPlayersOnPlatform().contains(uuid)) {
                plugin.getLobbyManager().onPlayerLeave(player, lobby);
                break;
            }
        }

        // 2. Если игрок настраивал кастомлобби через GUI — отменяем
        // (ChatInputListener и CustomLobbyConfigGUI обработают через свои события)
        ru.capturegame.gui.ChatInputListener.cancel(player);

        // 3. Если участвовал в активной игре — сохраняем данные для /rejoin
        GameSession session = plugin.getGameManager().getSessionByPlayer(uuid);
        if (session != null) {
            if (session.isPlayer(uuid)) {
                // Очищаем инвентарь немедленно чтобы вещи не сохранились
                player.getInventory().clear();
                player.getInventory().setArmorContents(null);
                // Сбрасываем эффекты
                player.getActivePotionEffects().forEach(e -> player.removePotionEffect(e.getType()));
                // Сбрасываем атрибуты кастомного класса если есть
                ru.capturegame.customclass.CustomClassSession classSession =
                        plugin.getCustomClassListener().getSessionByPlayer(uuid);
                if (classSession != null) {
                    ru.capturegame.customclass.CustomClass.ClassType type = classSession.getPlayerClass(uuid);
                    plugin.getCustomClassListener().cleanupPlayerClassState(player, classSession, type);
                }
                session.onPlayerQuit(player);
                // Помечаем для очистки инвентаря при следующем входе (на всякий случай)
                PlayerJoinListener.pendingClear.add(uuid);
                // Ставим режим приключения — сохранится на диск, не выживание
                player.setGameMode(org.bukkit.GameMode.ADVENTURE);
            } else if (session.isSpectator(uuid)) {
                session.getSpectatorIds().remove(uuid);
                player.getInventory().clear();
            }
        }
    }
}
