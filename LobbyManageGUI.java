package ru.capturegame.game;

import org.bukkit.entity.Player;
import ru.capturegame.CapturePlugin;

import java.util.*;

public class GameManager {

    private final CapturePlugin plugin;
    private final Map<String, GameSession> sessions = new HashMap<>();
    private ru.capturegame.listeners.GameListener gameListener;

    public GameManager(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    public void setGameListener(ru.capturegame.listeners.GameListener gl) { this.gameListener = gl; }
    public ru.capturegame.listeners.GameListener getGameListener() { return gameListener; }

    public GameSession createSession(String sessionId, ru.capturegame.map.GameMap map,
                                     List<GameTeam> teams,
                                     int pointsPerSecond, int pointsToWin,
                                     GameSession.RespawnMode respawnMode, String kitName, boolean allowBuilding) {
        GameSession session = new GameSession(plugin, sessionId, map, teams,
                pointsPerSecond, pointsToWin, respawnMode, kitName, allowBuilding);
        sessions.put(sessionId, session);
        return session;
    }

    public void startSession(String sessionId, List<Player> players) {
        GameSession session = sessions.get(sessionId);
        if (session != null) session.start(players);
    }

    public void onSessionEnd(String sessionId) {
        sessions.remove(sessionId);
        // Найти лобби с этой сессией и уведомить
        plugin.getLobbyManager().getAllLobbies().stream()
                .filter(l -> l.getActiveSessions().contains(sessionId))
                .findFirst()
                .ifPresent(lobby -> plugin.getLobbyManager().onGameEnd(lobby, sessionId));
    }

    public GameSession getSession(String sessionId) {
        return sessions.get(sessionId);
    }

    /**
     * Найти сессию, в которой участвует игрок (как игрок или спектатор).
     */
    public GameSession getSessionByPlayer(UUID uuid) {
        for (GameSession s : sessions.values()) {
            if (s.isPlayer(uuid) || s.isSpectator(uuid)) return s;
        }
        return null;
    }

    /**
     * Найти сессию, в которой игрок был до выхода (для /rejoin).
     */
    public GameSession getRejoinSession(UUID uuid) {
        for (GameSession s : sessions.values()) {
            if (s.canRejoin(uuid)) return s;
        }
        return null;
    }

    public void stopAllGames() {
        for (GameSession s : new ArrayList<>(sessions.values())) {
            s.endGame(null);
        }
        sessions.clear();
    }

    public Collection<GameSession> getAllSessions() {
        return sessions.values();
    }
}
