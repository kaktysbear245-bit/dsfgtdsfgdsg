package ru.capturegame.listeners;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameSession;
import ru.capturegame.utils.MessageUtils;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerJoinListener implements Listener {

    private final CapturePlugin plugin;

    // UUID игроков которым нужно очистить инвентарь — заполняется при ливе из игры
    public static final Set<UUID> pendingClear = Collections.newSetFromMap(new ConcurrentHashMap<>());

    public PlayerJoinListener(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        // Сообщение о входе
        ru.capturegame.config.PluginConfig cfg = plugin.getPluginConfig2();
        if (!cfg.isShowJoinMessages()) {
            event.joinMessage(null);
        } else if (cfg.isCustomJoinMessages()) {
            event.joinMessage(MessageUtils.colorize(cfg.getSystemPrefixColor() + "[+] &f" + event.getPlayer().getName()));
        }
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        // ФИКС: при первом входе устанавливаем рейтинг 1000 по умолчанию
        int currentRating = plugin.getStatsManager().get(uuid, ru.capturegame.stats.StatsManager.StatType.RATING);
        if (currentRating == 0) {
            // Игрок первый раз — устанавливаем 1000
            plugin.getStatsManager().set(uuid, player.getName(), ru.capturegame.stats.StatsManager.StatType.RATING, 1000);
            MessageUtils.sendSystem(player, "&aВаш начальный рейтинг: &f1000 ELO");
        }

        // Убираем остаточное свечение (будет восстановлено через GlowManager если игрок в сессии)
        player.removePotionEffect(org.bukkit.potion.PotionEffectType.GLOWING);
        player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        // Обновляем лидерборды с местом игрока
        plugin.getLeaderboardManager().refreshForPlayer(player);
        // Убираем тень у ника игрока через Scoreboard
        removeNametagShadow(player);
        // Обновляем таб у всех кто сейчас в игре — новый игрок должен быть скрыт
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (ru.capturegame.game.GameSession s : plugin.getGameManager().getAllSessions()) {
                if (s.isActive()) s.refreshTabForAll();
            }
        }, 10L);

        org.bukkit.Location globalSpawn = plugin.getPluginConfig2().getGlobalSpawn();
        GameSession rejoinSession = plugin.getGameManager().getRejoinSession(uuid);
        boolean needsClear = pendingClear.remove(uuid) || (rejoinSession != null && rejoinSession.isActive());

        if (needsClear) {
            // Minecraft восстанавливает инвентарь с диска ПОСЛЕ PlayerJoinEvent.
            // Поэтому ждём 20 тиков (1 секунда) — после этого наш clear() не перезапишется.
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline()) return;
                player.getInventory().clear();
                player.updateInventory();
                if (globalSpawn != null) player.teleport(globalSpawn);
                // Режим приключения в лобби
                if (player.getGameMode() != org.bukkit.GameMode.ADVENTURE
                        && player.getGameMode() != org.bukkit.GameMode.CREATIVE) {
                    player.setGameMode(org.bukkit.GameMode.ADVENTURE);
                }
            }, 20L);

            if (rejoinSession != null && rejoinSession.isActive()) {
                Component prefix = MessageUtils.colorize(MessageUtils.getPrefix());
                Component text = MessageUtils.colorize("&eВы покинули игру во время сессии! ");
                Component button = Component.text("[ВЕРНУТЬСЯ В ИГРУ]", NamedTextColor.GREEN)
                        .clickEvent(ClickEvent.runCommand("/rejoin"));
                player.sendMessage(prefix.append(text).append(button));
            }
        } else {
            // Обычный вход — телепортируем на глобальный спавн
            if (globalSpawn != null) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) player.teleport(globalSpawn);
                }, 2L);
            }
        }

        // Выдаём хотбар-предметы через 25 тиков (после восстановления инвентаря)
        // Устанавливаем режим приключения если игрок не в активной игре
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            if (plugin.getGameManager().getSessionByPlayer(uuid) == null) {
                plugin.getHotbarManager().giveItems(player);
                // Режим приключения в лобби — нельзя ломать/ставить блоки
                if (player.getGameMode() != org.bukkit.GameMode.ADVENTURE
                        && player.getGameMode() != org.bukkit.GameMode.CREATIVE) {
                    player.setGameMode(org.bukkit.GameMode.ADVENTURE);
                }
            }
        }, 25L);
    }

    /** Убирает тень у ника игрока через невидимый Scoreboard Team */
    private void removeNametagShadow(Player player) {
        try {
            org.bukkit.scoreboard.Scoreboard sb = player.getScoreboard();
            if (sb == null) sb = org.bukkit.Bukkit.getScoreboardManager().getMainScoreboard();
            String teamName = "noshadow_" + player.getName().substring(0, Math.min(8, player.getName().length()));
            org.bukkit.scoreboard.Team team = sb.getTeam(teamName);
            if (team == null) team = sb.registerNewTeam(teamName);
            // nameTagVisibility = ALWAYS, но без тени через display name override
            team.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY,
                org.bukkit.scoreboard.Team.OptionStatus.FOR_OTHER_TEAMS);
            team.addEntry(player.getName());
        } catch (Exception e) {
            // Игнорируем ошибки scoreboard
        }
    }

}