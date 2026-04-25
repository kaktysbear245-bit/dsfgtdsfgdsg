package ru.capturegame.velocity;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameSession;
import ru.capturegame.game.GameTeam;
import ru.capturegame.map.GameMap;
import ru.capturegame.utils.MessageUtils;

import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Мост между CapturePlugin (Paper) и CaptureVelocity (Velocity).
 *
 * Режим LOBBY (mode=lobby в velocity.yml):
 *   - Отправляет SEND_TO_ARENA когда собрался матч
 *   - Получает NO_ARENA_AVAILABLE если нет свободных арен
 *
 * Режим ARENA (mode=arena в velocity.yml):
 *   - Получает PREPARE_SESSION — сохраняет параметры игры
 *   - Когда все игроки пришли — стартует GameSession
 *   - Отправляет GAME_END когда игра закончилась
 */
public class VelocityBridge implements PluginMessageListener {

    public static final String CHANNEL = "capturegame:velocity";
    private static final String BUNGEECORD = "BungeeCord";

    private final CapturePlugin plugin;
    private final boolean isArena;

    // sessionId -> данные сессии (для арена-режима)
    private final Map<String, PendingSession> pendingSessions = new ConcurrentHashMap<>();
    // sessionId -> сколько игроков уже пришло
    private final Map<String, Set<UUID>> arrivedPlayers = new ConcurrentHashMap<>();

    public VelocityBridge(CapturePlugin plugin, boolean isArena) {
        this.plugin = plugin;
        this.isArena = isArena;
    }

    public void register() {
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, CHANNEL);
        plugin.getServer().getMessenger().registerIncomingPluginChannel(plugin, CHANNEL, this);
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, BUNGEECORD);
        plugin.getLogger().info("[VelocityBridge] Режим: " + (isArena ? "АРЕНА" : "ЛОББИ"));
    }

    public void unregister() {
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin, CHANNEL);
        plugin.getServer().getMessenger().unregisterIncomingPluginChannel(plugin, CHANNEL);
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin, BUNGEECORD);
    }

    // ── ЛОББИ: запросить арену с полными параметрами сессии ─────────────
    public void requestArenaFull(String sessionId, List<Player> players,
                                  String mapId, String variantId,
                                  int pointsPerSec, int pointsToWin) {
        try {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(buf);
            out.writeUTF("SEND_TO_ARENA");
            out.writeUTF(sessionId);
            out.writeInt(players.size());
            for (Player p : players) {
                out.writeUTF(p.getUniqueId().toString());
                out.writeUTF(p.getName());
            }
            out.writeUTF(mapId != null ? mapId : "");
            out.writeUTF(variantId != null ? variantId : "");
            out.writeInt(pointsPerSec);
            out.writeInt(pointsToWin);
            sendViaPlayer(players.get(0), buf.toByteArray());
            plugin.getLogger().info("[VelocityBridge] requestArena: " + sessionId
                    + " map=" + mapId + " (" + players.size() + " players)");
        } catch (IOException e) {
            plugin.getLogger().severe("[VelocityBridge] requestArenaFull error: " + e.getMessage());
        }
    }

    // ── ЛОББИ: запросить арену для сессии ────────────────────────────────
    public void requestArena(String sessionId, List<Player> players) {
        try {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(buf);
            out.writeUTF("SEND_TO_ARENA");
            out.writeUTF(sessionId);
            out.writeInt(players.size());
            for (Player p : players) {
                out.writeUTF(p.getUniqueId().toString());
                out.writeUTF(p.getName());
            }
            sendViaPlayer(players.get(0), buf.toByteArray());
            plugin.getLogger().info("[VelocityBridge] Запрос арены: " + sessionId
                    + " (" + players.size() + " игроков)");
        } catch (IOException e) {
            plugin.getLogger().severe("[VelocityBridge] requestArena error: " + e.getMessage());
        }
    }

    // ── АРЕНА: уведомить что игра закончилась ────────────────────────────
    public void notifyGameEnd(String sessionId) {
        try {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(buf);
            out.writeUTF("GAME_END");
            out.writeUTF(sessionId);
            Player any = Bukkit.getOnlinePlayers().stream().findFirst().orElse(null);
            if (any != null) sendViaPlayer(any, buf.toByteArray());
        } catch (IOException e) {
            plugin.getLogger().severe("[VelocityBridge] notifyGameEnd error: " + e.getMessage());
        }
    }

    // ── Телепорт игрока на другой сервер ─────────────────────────────────
    public void sendToServer(Player player, String serverName) {
        try {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(buf);
            out.writeUTF("Connect");
            out.writeUTF(serverName);
            player.sendPluginMessage(plugin, BUNGEECORD, buf.toByteArray());
        } catch (IOException e) {
            plugin.getLogger().severe("[VelocityBridge] sendToServer error: " + e.getMessage());
        }
    }

    // ── Входящие сообщения от Velocity ───────────────────────────────────
    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!channel.equals(CHANNEL)) return;
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(message));
            String action = in.readUTF();
            handleAction(action, in, player);
        } catch (IOException e) {
            plugin.getLogger().severe("[VelocityBridge] incoming error: " + e.getMessage());
        }
    }

    private void handleAction(String action, DataInputStream in, Player player) throws IOException {
        switch (action) {

            case "PREPARE_SESSION" -> {
                // Арена получила задание подготовить сессию
                if (!isArena) return;
                String sessionId = in.readUTF();
                String mapId = in.readUTF();
                String variantId = in.readUTF(); // "" = нет варианта
                int pointsPerSec = in.readInt();
                int pointsToWin = in.readInt();
                int playerCount = in.readInt();
                List<UUID> expectedPlayers = new ArrayList<>();
                for (int i = 0; i < playerCount; i++)
                    expectedPlayers.add(UUID.fromString(in.readUTF()));

                PendingSession ps = new PendingSession(sessionId, mapId,
                        variantId.isEmpty() ? null : variantId,
                        pointsPerSec, pointsToWin, expectedPlayers);
                pendingSessions.put(sessionId, ps);
                arrivedPlayers.put(sessionId, ConcurrentHashMap.newKeySet());

                plugin.getLogger().info("[VelocityBridge] Подготовка сессии " + sessionId
                        + " карта=" + mapId + " игроков=" + playerCount);

                // Отвечаем что готовы принимать
                sendArenaReady(sessionId);
            }

            case "NO_ARENA_AVAILABLE" -> {
                if (isArena) return;
                String sessionId = in.readUTF();
                plugin.getLogger().warning("[VelocityBridge] Нет арен для " + sessionId);
                Bukkit.getScheduler().runTask(plugin, () ->
                    Bukkit.getOnlinePlayers().forEach(p ->
                        MessageUtils.sendSystem(p, "&cВсе серверы заняты! Попробуйте позже.")));
            }

            case "PLAYER_ARRIVING" -> {
                // Velocity сообщает что игрок идёт на эту арену
                if (!isArena) return;
                String sessionId = in.readUTF();
                UUID uuid = UUID.fromString(in.readUTF());
                // Отмечаем — когда он появится в onJoin, запустим игру
                PendingSession ps = pendingSessions.get(sessionId);
                if (ps != null) ps.arrivingPlayers.add(uuid);
            }
        }
    }

    /**
     * Вызывается из PlayerJoinListener на арена-сервере.
     * Когда все ожидаемые игроки пришли — стартует сессию.
     */
    public void onPlayerArrive(Player player) {
        if (!isArena) return;
        for (Map.Entry<String, PendingSession> entry : pendingSessions.entrySet()) {
            String sessionId = entry.getKey();
            PendingSession ps = entry.getValue();
            if (!ps.expectedUuids.contains(player.getUniqueId())) continue;

            Set<UUID> arrived = arrivedPlayers.computeIfAbsent(sessionId,
                    k -> ConcurrentHashMap.newKeySet());
            arrived.add(player.getUniqueId());

            plugin.getLogger().info("[VelocityBridge] Пришёл " + player.getName()
                    + " для сессии " + sessionId
                    + " (" + arrived.size() + "/" + ps.expectedUuids.size() + ")");

            // Если все пришли — стартуем через 2 секунды
            if (arrived.size() >= ps.expectedUuids.size()) {
                pendingSessions.remove(sessionId);
                arrivedPlayers.remove(sessionId);
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    startArenaSession(ps);
                }, 40L);
            } else {
                // Показываем прогресс ожидания
                int remaining = ps.expectedUuids.size() - arrived.size();
                player.sendMessage(MessageUtils.colorize(
                    "&eОжидаем ещё &f" + remaining + " &eигроков..."));
            }
            break;
        }
    }

    private void startArenaSession(PendingSession ps) {
        GameMap map = plugin.getMapManager().getMap(ps.mapId);
        if (map == null) {
            plugin.getLogger().severe("[VelocityBridge] Карта не найдена: " + ps.mapId);
            return;
        }

        GameMap.MapVariant variant = ps.variantId != null
                ? map.getVariant(ps.variantId) : null;
        List<GameTeam> teams = map.cloneTeams(variant);

        List<Player> players = new ArrayList<>();
        for (UUID uuid : ps.expectedUuids) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) players.add(p);
        }

        if (players.isEmpty()) {
            plugin.getLogger().warning("[VelocityBridge] Нет игроков для сессии " + ps.sessionId);
            return;
        }

        plugin.getLogger().info("[VelocityBridge] Стартуем сессию " + ps.sessionId
                + " на арене с " + players.size() + " игроками");

        GameSession session = plugin.getGameManager().createSession(
                ps.sessionId, map, teams, ps.pointsPerSec, ps.pointsToWin,
                ru.capturegame.game.GameSession.RespawnMode.RESPAWN, "", false);

        if (variant != null && variant.getSpectatorSpawn() != null)
            session.setSpectatorSpawnOverride(variant.getSpectatorSpawn());

        session.start(players);
    }

    private void sendArenaReady(String sessionId) {
        try {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(buf);
            out.writeUTF("ARENA_READY");
            out.writeUTF(sessionId);
            Player any = Bukkit.getOnlinePlayers().stream().findFirst().orElse(null);
            if (any != null) sendViaPlayer(any, buf.toByteArray());
        } catch (IOException e) {
            plugin.getLogger().severe("[VelocityBridge] sendArenaReady error: " + e.getMessage());
        }
    }

    private void sendViaPlayer(Player player, byte[] data) {
        player.sendPluginMessage(plugin, CHANNEL, data);
    }

    public boolean isArena() { return isArena; }

    // ── Вспомогательный класс ─────────────────────────────────────────────
    public static class PendingSession {
        public final String sessionId;
        public final String mapId;
        public final String variantId;
        public final int pointsPerSec;
        public final int pointsToWin;
        public final Set<UUID> expectedUuids;
        public final Set<UUID> arrivingPlayers = ConcurrentHashMap.newKeySet();

        public PendingSession(String sessionId, String mapId, String variantId,
                              int pointsPerSec, int pointsToWin, List<UUID> players) {
            this.sessionId = sessionId;
            this.mapId = mapId;
            this.variantId = variantId;
            this.pointsPerSec = pointsPerSec;
            this.pointsToWin = pointsToWin;
            this.expectedUuids = new java.util.LinkedHashSet<>(players);
        }
    }
}
