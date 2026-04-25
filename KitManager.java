package ru.capturegame.lobby;

import org.bukkit.Location;
import ru.capturegame.game.GameSession;

import java.util.*;

public class Lobby {

    public enum LobbyStatus {
        WAITING, COUNTDOWN, SELECTING, IN_GAME, CONFIGURING
    }

    private final String id;
    private String displayName;
    private String nameColor = "&c";
    private String nameFont = "";

    private int maxPlayers = 8;
    private int minPlayers = 2;
    private int pointsPerSecond;
    private int pointsToWin;
    private String mapId;
    private String mapVariantId = null;
    private String mapGroupName = null;
    private List<String> mapPool = new ArrayList<>();
    private String kitName = "";
    private GameSession.RespawnMode respawnMode = GameSession.RespawnMode.RESPAWN;
    private boolean randomMap = false;
    private boolean allowBuilding = false;
    private boolean allowTeamSelect = false;
    private boolean ratingEnabled = false;
    private boolean customClassesEnabled = false;
    private int respawnSeconds = -1;
    private int killPoints = -1;

    private boolean kitRestoreEnabled = false;
    private int kitRestoreKills = 3;

    // === ВЗРЫВЫ ===
    private boolean explosionEnabled = false;
    private boolean explosionParticles = true;  // эффект разлёта блоков при взрыве
    // Режим захвата точек: HIT (удары) или BLOCK (стояние — блок за блоком)
    public enum CaptureMode { HIT, BLOCK }
    private CaptureMode captureMode = CaptureMode.HIT;

    private Location center;
    private float hologramYaw = 0f;

    private LobbyStatus status = LobbyStatus.WAITING;
    private final List<UUID> playersOnPlatform = new ArrayList<>();
    private UUID ownerUUID = null;
    private boolean isCustom = false;
    private final java.util.List<String> activeSessions = new java.util.ArrayList<>();
    private String defaultCustomName = "Кастомное лобби";

    public Lobby(String id, String displayName, Location center, boolean isCustom,
                 int defaultPointsPerSecond, int defaultPointsToWin) {
        this.id = id;
        this.displayName = displayName;
        this.center = center;
        this.isCustom = isCustom;
        this.pointsPerSecond = defaultPointsPerSecond;
        this.pointsToWin = defaultPointsToWin;
        if (isCustom) this.defaultCustomName = displayName;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getNameColor() { return nameColor; }
    public void setNameColor(String nameColor) { this.nameColor = nameColor; }
    public String getNameFont() { return nameFont; }
    public void setNameFont(String nameFont) { this.nameFont = nameFont; }
    public String getFormattedDisplayName() {
        return nameColor.replace('&', '§') + nameFont.replace('&', '§') + displayName + "§r";
    }
    public int getMaxPlayers() { return minPlayers; }
    public void setMaxPlayers(int v) { this.minPlayers = v; this.maxPlayers = v; }
    public int getMinPlayers() { return minPlayers; }
    public void setMinPlayers(int v) { this.minPlayers = v; this.maxPlayers = v; }
    public int getPlayersToStart() { return minPlayers; }
    public void setPlayersToStart(int v) { setMinPlayers(v); }
    public int getPointsPerSecond() { return pointsPerSecond; }
    public void setPointsPerSecond(int v) { this.pointsPerSecond = v; }
    public int getPointsToWin() { return pointsToWin; }
    public void setPointsToWin(int v) { this.pointsToWin = v; }
    public String getMapId() { return mapId; }
    public void setMapId(String mapId) { this.mapId = mapId; }
    public String getMapGroupName() { return mapGroupName; }
    public void setMapGroupName(String mapGroupName) { this.mapGroupName = mapGroupName; }
    public String getMapVariantId() { return mapVariantId; }
    public void setMapVariantId(String mapVariantId) { this.mapVariantId = mapVariantId; }
    public List<String> getMapPool() { return mapPool; }
    public void setMapPool(List<String> mapPool) { this.mapPool = mapPool; }
    public boolean isRandomMap() { return randomMap; }
    public void setRandomMap(boolean randomMap) { this.randomMap = randomMap; }
    public boolean isAllowBuilding() { return allowBuilding; }
    public boolean isAllowTeamSelect() { return allowTeamSelect; }
    public void setAllowTeamSelect(boolean v) { this.allowTeamSelect = v; }
    public boolean isRatingEnabled() { return ratingEnabled && !isCustom; }
    public void setRatingEnabled(boolean v) { this.ratingEnabled = v; }
    public void setAllowBuilding(boolean allowBuilding) { this.allowBuilding = allowBuilding; }
    public boolean isCustomClassesEnabled() { return customClassesEnabled; }
    public void setCustomClassesEnabled(boolean v) { this.customClassesEnabled = v; }
    public String getKitName() { return kitName; }
    public void setKitName(String kitName) { this.kitName = kitName; }
    public GameSession.RespawnMode getRespawnMode() { return respawnMode; }
    public void setRespawnMode(GameSession.RespawnMode respawnMode) { this.respawnMode = respawnMode; }
    public int getRespawnSeconds() { return respawnSeconds; }
    public void setRespawnSeconds(int v) { this.respawnSeconds = v; }
    public int getKillPoints() { return killPoints; }
    public void setKillPoints(int v) { this.killPoints = v; }
    public boolean isKitRestoreEnabled() { return kitRestoreEnabled; }
    public void setKitRestoreEnabled(boolean v) { this.kitRestoreEnabled = v; }
    public int getKitRestoreKills() { return kitRestoreKills; }
    public void setKitRestoreKills(int v) { this.kitRestoreKills = v; }

    // === ВЗРЫВЫ ===
    public boolean isExplosionParticles() { return explosionParticles; }
    public void setExplosionParticles(boolean v) { this.explosionParticles = v; }
    public CaptureMode getCaptureMode() { return captureMode; }
    public void setCaptureMode(CaptureMode v) { this.captureMode = v; }
    public boolean isExplosionEnabled() { return explosionEnabled; }
    public void setExplosionEnabled(boolean v) { this.explosionEnabled = v; }

    public Location getCenter() { return center; }
    public void setCenter(Location center) { this.center = center; }
    public float getHologramYaw() { return hologramYaw; }
    public void setHologramYaw(float hologramYaw) { this.hologramYaw = hologramYaw; }
    public LobbyStatus getStatus() { return status; }
    public void setStatus(LobbyStatus status) { this.status = status; }
    public List<UUID> getPlayersOnPlatform() { return playersOnPlatform; }
    public void addPlayer(UUID uuid) { if (!playersOnPlatform.contains(uuid)) playersOnPlatform.add(uuid); }
    public void removePlayer(UUID uuid) { playersOnPlatform.remove(uuid); }
    public UUID getOwnerUUID() { return ownerUUID; }
    public void setOwnerUUID(UUID ownerUUID) { this.ownerUUID = ownerUUID; }
    public boolean isCustom() { return isCustom; }
    public java.util.List<String> getActiveSessions() { return activeSessions; }
    public void addSession(String id) { if (!activeSessions.contains(id)) activeSessions.add(id); }
    public void removeSession(String id) { activeSessions.remove(id); }
    public boolean hasActiveSessions() { return !activeSessions.isEmpty(); }
    public String getActiveSessionId() { return activeSessions.isEmpty() ? null : activeSessions.get(0); }
    public String getDefaultCustomName() { return defaultCustomName; }
    public void setDefaultCustomName(String defaultCustomName) { this.defaultCustomName = defaultCustomName; }

    public void resetCustom(int defaultPointsPerSecond, int defaultPointsToWin, int defaultMinPlayers) {
        this.displayName = defaultCustomName;
        this.ownerUUID = null;
        this.status = LobbyStatus.WAITING;
        this.playersOnPlatform.clear();
        this.pointsPerSecond = defaultPointsPerSecond;
        this.pointsToWin = defaultPointsToWin;
        setPlayersToStart(defaultMinPlayers);
        this.kitName = "";
        this.mapId = null;
        this.mapVariantId = null;
        this.mapGroupName = null;
        this.allowBuilding = false;
        this.allowTeamSelect = false;
        this.respawnMode = GameSession.RespawnMode.RESPAWN;
        this.respawnSeconds = -1;
        this.killPoints = -1;
        this.customClassesEnabled = false;
        this.kitRestoreEnabled = false;
        this.kitRestoreKills = 3;
        this.explosionEnabled = false;
    }
}
