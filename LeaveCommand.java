package ru.capturegame.config;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;
import ru.capturegame.CapturePlugin;
import ru.capturegame.utils.MessageUtils;

import java.util.ArrayList;
import java.util.List;

public class PluginConfig {

    private final CapturePlugin plugin;

    // Глобальный спавн
    private Location globalSpawn;

    // Настройки по умолчанию
    private int defaultHitsToCapture;
    private int defaultPointsPerSecond;
    private int defaultPointsToWin;
    private int defaultCountdownSeconds;
    private int defaultWaitingPlayers;
    private int defaultRespawnSeconds = 3;   // время наблюдателя после смерти
    private int defaultKillPoints = 0;       // очки команде за килл
    private int defaultBlockProtectRadius = 0; // радиус запрета ломания вокруг точки
    private int spawnProtectRadius = 20;     // радиус защиты около спавна команды (блоки + взрывы)
    private int capturePointExplosionRadius = 10; // радиус запрета взрывов около точки захвата

    // Системное сообщение
    private String systemPrefix;
    private int ratingWin  = 25;
    private int coinsPerWin = 10; // монеты за победу в рейтинговой игре  // +рейтинг за победу
    private int ratingLoss = 25;  // -рейтинг за поражение
    private boolean customJoinMessages = true;  // кастомные [+]/[-] сообщения
    private boolean showJoinMessages = true;      // показывать сообщения вообще
    private String deathSound1 = "ENTITY_ILLUSIONER_DEATH";
    private String deathSound2 = "BLOCK_AMETHYST_BLOCK_HIT";
    private float deathSound1Volume = 0.9f;
    private float deathSound2Volume = 1.0f;
    private float deathSound1Pitch  = 0.8f;
    private float deathSound2Pitch  = 0.5f;
    private String systemPrefixColor;

    // Доступные киты и карты для кастомлобби
    private List<String> customLobbyKits;
    private String kitGiveCommand = "kits give {player} {kit}";
    private List<String> customLobbyMaps;

    // Визуальные настройки
    private String platformColorEmpty;
    private String platformColorCountdown;
    private String platformColorConfiguring;
    private String platformColorSelecting = "LIME";
    private String particlesDefaultColor;
    private boolean hologramFixed = false; // true = голограммы фиксированы по взгляду установки

    public PluginConfig(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        FileConfiguration cfg = plugin.getConfig();

        // Глобальный спавн
        String world = cfg.getString("global-spawn.world", "world");
        double x = cfg.getDouble("global-spawn.x", 0.5);
        double y = cfg.getDouble("global-spawn.y", 64.0);
        double z = cfg.getDouble("global-spawn.z", 0.5);
        float yaw = (float) cfg.getDouble("global-spawn.yaw", 0.0);
        float pitch = (float) cfg.getDouble("global-spawn.pitch", 0.0);
        if (Bukkit.getWorld(world) != null) {
            globalSpawn = new Location(Bukkit.getWorld(world), x, y, z, yaw, pitch);
        } else {
            globalSpawn = null;
        }

        // Дефолты
        defaultHitsToCapture = cfg.getInt("defaults.hits-to-capture", 10);
        defaultPointsPerSecond = cfg.getInt("defaults.points-per-second", 1);
        defaultPointsToWin = cfg.getInt("defaults.points-to-win", 100);
        defaultCountdownSeconds = cfg.getInt("defaults.countdown-seconds", 10);
        defaultWaitingPlayers = cfg.getInt("defaults.waiting-players", 2);
        defaultRespawnSeconds = cfg.getInt("defaults.respawn-seconds", 3);
        defaultKillPoints = cfg.getInt("defaults.kill-points", 0);
        defaultBlockProtectRadius = cfg.getInt("defaults.block-protect-radius", 0);
        spawnProtectRadius = cfg.getInt("defaults.spawn-protect-radius", 20);
        capturePointExplosionRadius = cfg.getInt("defaults.capture-point-explosion-radius", 10);

        // Системное сообщение
        systemPrefix = cfg.getString("system-message.prefix", "[Системник]");
        ratingWin  = cfg.getInt("rating.win",  25);
        coinsPerWin = cfg.getInt("rating.coins-per-win", 10);
        ratingLoss = cfg.getInt("rating.loss", 25);
        customJoinMessages = cfg.getBoolean("join-messages.custom", true);
        showJoinMessages = cfg.getBoolean("join-messages.show", true);
        deathSound1 = cfg.getString("death-sounds.sound1", "ENTITY_ILLUSIONER_DEATH");
        deathSound2 = cfg.getString("death-sounds.sound2", "BLOCK_AMETHYST_BLOCK_HIT");
        deathSound1Volume = (float) cfg.getDouble("death-sounds.sound1-volume", 0.9);
        deathSound2Volume = (float) cfg.getDouble("death-sounds.sound2-volume", 1.0);
        deathSound1Pitch  = (float) cfg.getDouble("death-sounds.sound1-pitch", 0.8);
        deathSound2Pitch  = (float) cfg.getDouble("death-sounds.sound2-pitch", 0.5);
        systemPrefixColor = cfg.getString("system-message.prefix-color", "&e");

        // Обновляем MessageUtils
        MessageUtils.setPrefix(systemPrefixColor + systemPrefix + "&r ");

        // Списки
        customLobbyKits = cfg.getStringList("custom-lobby-kits");
        kitGiveCommand = cfg.getString("kit-give-command", "kits give {player} {kit}");
        if (customLobbyKits == null) customLobbyKits = new ArrayList<>();
        customLobbyMaps = cfg.getStringList("custom-lobby-maps");
        if (customLobbyMaps == null) customLobbyMaps = new ArrayList<>();

        // Визуал
        platformColorEmpty = cfg.getString("visuals.platform-color-empty", "RED");
        platformColorCountdown = cfg.getString("visuals.platform-color-countdown", "GREEN");
        platformColorConfiguring = cfg.getString("visuals.platform-color-configuring", "YELLOW");
        platformColorSelecting = cfg.getString("visuals.platform-color-selecting", "LIME");
        particlesDefaultColor = cfg.getString("visuals.particles-default-color", "WHITE");
        hologramFixed = cfg.getBoolean("visuals.hologram-fixed", false);
    }

    public void save() {
        FileConfiguration cfg = plugin.getConfig();

        if (globalSpawn != null) {
            cfg.set("global-spawn.world", globalSpawn.getWorld().getName());
            cfg.set("global-spawn.x", globalSpawn.getX());
            cfg.set("global-spawn.y", globalSpawn.getY());
            cfg.set("global-spawn.z", globalSpawn.getZ());
            cfg.set("global-spawn.yaw", globalSpawn.getYaw());
            cfg.set("global-spawn.pitch", globalSpawn.getPitch());
        }

        cfg.set("defaults.hits-to-capture", defaultHitsToCapture);
        cfg.set("defaults.points-per-second", defaultPointsPerSecond);
        cfg.set("defaults.points-to-win", defaultPointsToWin);
        cfg.set("defaults.countdown-seconds", defaultCountdownSeconds);
        cfg.set("defaults.waiting-players", defaultWaitingPlayers);
        cfg.set("defaults.respawn-seconds", defaultRespawnSeconds);
        cfg.set("defaults.kill-points", defaultKillPoints);
        cfg.set("defaults.block-protect-radius", defaultBlockProtectRadius);
        cfg.set("defaults.spawn-protect-radius", spawnProtectRadius);
        cfg.set("defaults.capture-point-explosion-radius", capturePointExplosionRadius);

        cfg.set("system-message.prefix", systemPrefix);
        cfg.set("rating.win",  ratingWin);
        cfg.set("rating.coins-per-win", coinsPerWin);
        cfg.set("rating.loss", ratingLoss);
        cfg.set("join-messages.custom", customJoinMessages);
        cfg.set("join-messages.show", showJoinMessages);
        cfg.set("death-sounds.sound1", deathSound1);
        cfg.set("death-sounds.sound2", deathSound2);
        cfg.set("death-sounds.sound1-volume", deathSound1Volume);
        cfg.set("death-sounds.sound2-volume", deathSound2Volume);
        cfg.set("death-sounds.sound1-pitch", deathSound1Pitch);
        cfg.set("death-sounds.sound2-pitch", deathSound2Pitch);
        cfg.set("system-message.prefix-color", systemPrefixColor);

        cfg.set("custom-lobby-kits", customLobbyKits);
        cfg.set("kit-give-command", kitGiveCommand);
        cfg.set("custom-lobby-maps", customLobbyMaps);

        cfg.set("visuals.platform-color-empty", platformColorEmpty);
        cfg.set("visuals.platform-color-countdown", platformColorCountdown);
        cfg.set("visuals.platform-color-configuring", platformColorConfiguring);
        cfg.set("visuals.platform-color-selecting", platformColorSelecting);
        cfg.set("visuals.particles-default-color", particlesDefaultColor);
        cfg.set("visuals.hologram-fixed", hologramFixed);

        plugin.saveConfig();
    }

    // =================== Геттеры и сеттеры ===================

    public Location getGlobalSpawn() { return globalSpawn; }
    public void setGlobalSpawn(Location loc) { this.globalSpawn = loc; }

    public int getDefaultHitsToCapture() { return defaultHitsToCapture; }
    public void setDefaultHitsToCapture(int v) { this.defaultHitsToCapture = v; }

    public int getDefaultPointsPerSecond() { return defaultPointsPerSecond; }
    public void setDefaultPointsPerSecond(int v) { this.defaultPointsPerSecond = v; }

    public int getDefaultPointsToWin() { return defaultPointsToWin; }
    public void setDefaultPointsToWin(int v) { this.defaultPointsToWin = v; }

    public int getDefaultCountdownSeconds() { return defaultCountdownSeconds; }
    public void setDefaultCountdownSeconds(int v) { this.defaultCountdownSeconds = v; }

    public int getDefaultWaitingPlayers() { return defaultWaitingPlayers; }
    public void setDefaultWaitingPlayers(int v) { this.defaultWaitingPlayers = v; }

    public int getDefaultRespawnSeconds() { return defaultRespawnSeconds; }
    public void setDefaultRespawnSeconds(int v) { this.defaultRespawnSeconds = v; }

    public int getDefaultKillPoints() { return defaultKillPoints; }
    public void setDefaultKillPoints(int v) { this.defaultKillPoints = v; }

    public int getDefaultBlockProtectRadius() { return defaultBlockProtectRadius; }
    public void setDefaultBlockProtectRadius(int v) { this.defaultBlockProtectRadius = v; }

    public int getSpawnProtectRadius() { return spawnProtectRadius; }
    public void setSpawnProtectRadius(int v) { this.spawnProtectRadius = Math.max(0, v); }

    public int getCapturePointExplosionRadius() { return capturePointExplosionRadius; }
    public void setCapturePointExplosionRadius(int v) { this.capturePointExplosionRadius = Math.max(0, v); }

    public String getSystemPrefix() { return systemPrefix; }

    public int getRatingWin()  { return ratingWin; }
    public int getCoinsPerWin() { return coinsPerWin; }
    public void setCoinsPerWin(int v) { this.coinsPerWin = Math.max(0, v); }
    public void setRatingWin(int v)  { this.ratingWin  = Math.max(0, v); }
    public int getRatingLoss() { return ratingLoss; }
    public void setRatingLoss(int v) { this.ratingLoss = Math.max(0, v); }
    public boolean isCustomJoinMessages() { return customJoinMessages; }
    public void setCustomJoinMessages(boolean v) { this.customJoinMessages = v; }
    public boolean isShowJoinMessages() { return showJoinMessages; }
    public void setShowJoinMessages(boolean v) { this.showJoinMessages = v; }
    public String getDeathSound1() { return deathSound1; }
    public void setDeathSound1(String v) { this.deathSound1 = v; }
    public String getDeathSound2() { return deathSound2; }
    public void setDeathSound2(String v) { this.deathSound2 = v; }
    public float getDeathSound1Volume() { return deathSound1Volume; }
    public void setDeathSound1Volume(float v) { this.deathSound1Volume = v; }
    public float getDeathSound2Volume() { return deathSound2Volume; }
    public void setDeathSound2Volume(float v) { this.deathSound2Volume = v; }
    public float getDeathSound1Pitch() { return deathSound1Pitch; }
    public void setDeathSound1Pitch(float v) { this.deathSound1Pitch = v; }
    public float getDeathSound2Pitch() { return deathSound2Pitch; }
    public void setDeathSound2Pitch(float v) { this.deathSound2Pitch = v; }
    public void setSystemPrefix(String v) { this.systemPrefix = v; MessageUtils.setPrefix(systemPrefixColor + v + "&r "); }

    public String getSystemPrefixColor() { return systemPrefixColor; }
    public void setSystemPrefixColor(String v) { this.systemPrefixColor = v; MessageUtils.setPrefix(v + systemPrefix + "&r "); }

    public List<String> getCustomLobbyKits() { return customLobbyKits; }
    public String getKitGiveCommand() { return kitGiveCommand; }
    public void setKitGiveCommand(String v) { this.kitGiveCommand = v; }
    public void setCustomLobbyKits(List<String> v) { this.customLobbyKits = v; }

    public List<String> getCustomLobbyMaps() { return customLobbyMaps; }
    public void setCustomLobbyMaps(List<String> v) { this.customLobbyMaps = v; }

    public String getPlatformColorEmpty() { return platformColorEmpty; }
    public void setPlatformColorEmpty(String v) { this.platformColorEmpty = v; }

    public String getPlatformColorCountdown() { return platformColorCountdown; }
    public void setPlatformColorCountdown(String v) { this.platformColorCountdown = v; }

    public String getPlatformColorConfiguring() { return platformColorConfiguring; }
    public String getPlatformColorSelecting() { return platformColorSelecting; }
    public void setPlatformColorSelecting(String v) { this.platformColorSelecting = v; }
    public void setPlatformColorConfiguring(String v) { this.platformColorConfiguring = v; }

    public String getParticlesDefaultColor() { return particlesDefaultColor; }
    public void setParticlesDefaultColor(String v) { this.particlesDefaultColor = v; }

    public boolean isHologramFixed() { return hologramFixed; }
    public void setHologramFixed(boolean v) { this.hologramFixed = v; }
}
