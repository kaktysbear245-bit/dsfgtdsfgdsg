package ru.capturegame.utils;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import ru.capturegame.CapturePlugin;

/**
 * Скрывает ванильные теги ников над головами игроков через scoreboard.
 * Лёгкий метод — никаких Entity, никаких тиков, нулевая нагрузка.
 * Ники отображаются через TAB плагин (если настроен) или через team prefix/suffix.
 */
public class NameTagManager implements Listener {

    private static final String TEAM_NAME = "cg_notag";
    private final CapturePlugin plugin;

    public NameTagManager(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        ensureTeam();
        // Применяем ко всем уже онлайн игрокам
        for (Player p : Bukkit.getOnlinePlayers()) {
            addToTeam(p);
        }
    }

    public void stop() {
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = main.getTeam(TEAM_NAME);
        if (team != null) team.unregister();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        // Небольшая задержка чтобы игрок успел получить скорборд от других плагинов
        Bukkit.getScheduler().runTaskLater(plugin, () -> addToTeam(event.getPlayer()), 10L);
    }

    private void addToTeam(Player player) {
        ensureTeam();
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = main.getTeam(TEAM_NAME);
        if (team != null && !team.hasEntry(player.getName())) {
            team.addEntry(player.getName());
        }
    }

    private void ensureTeam() {
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = main.getTeam(TEAM_NAME);
        if (team == null) {
            team = main.registerNewTeam(TEAM_NAME);
            team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
            team.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
        }
    }
}
