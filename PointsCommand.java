package ru.capturegame.chat;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import ru.capturegame.CapturePlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class ChatConfig {

    private final CapturePlugin plugin;
    private final File file;

    // Отключённые миры
    private Set<String> disabledWorlds = new HashSet<>();

    // Локальный чат
    private boolean localEnabled  = true;
    private String  localPrefix   = "&7[L]";
    private int     localRadius   = 200;
    private int     localCooldown = 0; // секунды

    // Глобальный чат
    private boolean globalEnabled  = true;
    private String  globalPrefix   = "&f[G]";
    private int     globalCooldown = 0;
    private int     globalRadius   = 0; // 0 = весь сервер
    private String  globalTrigger  = "!"; // символ перед сообщением

    // Командный чат
    private boolean teamEnabled  = true;
    private int     teamCooldown = 0;

    // /msg настройки
    private String  msgSendFormat    = "&7Вы прошептали &f{target}&7: &f{message}";
    private String  msgReceiveFormat = "&7{sender} &7шепчет вам: &f{message}";
    private String  msgSound         = "ENTITY_EXPERIENCE_ORB_PICKUP";
    private float   msgSoundVolume   = 0.8f;
    private float   msgSoundPitch    = 1.5f;

    public ChatConfig(CapturePlugin plugin) {
        this.plugin = plugin;
        this.file   = new File(plugin.getDataFolder(), "chat.yml");
    }

    public void load() {
        if (!file.exists()) { save(); return; }
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);

        disabledWorlds  = new HashSet<>(cfg.getStringList("disabled-worlds"));

        localEnabled    = cfg.getBoolean("local.enabled",   true);
        localPrefix     = cfg.getString("local.prefix",     "&7[L]");
        localRadius     = cfg.getInt("local.radius",        200);
        globalRadius    = cfg.getInt("global.radius",       0);
        localCooldown   = cfg.getInt("local.cooldown",      0);

        globalEnabled   = cfg.getBoolean("global.enabled",  true);
        globalPrefix    = cfg.getString("global.prefix",    "&f[G]");
        globalCooldown  = cfg.getInt("global.cooldown",     0);
        globalTrigger   = cfg.getString("global.trigger",   "!");

        teamEnabled     = cfg.getBoolean("team.enabled",    true);
        teamCooldown    = cfg.getInt("team.cooldown",        0);

        msgSendFormat    = cfg.getString("msg.send-format",    "&7Вы прошептали &f{target}&7: &f{message}");
        msgReceiveFormat = cfg.getString("msg.receive-format", "&7{sender} &7шепчет вам: &f{message}");
        msgSound         = cfg.getString("msg.sound",          "ENTITY_EXPERIENCE_ORB_PICKUP");
        msgSoundVolume   = (float) cfg.getDouble("msg.sound-volume", 0.8);
        msgSoundPitch    = (float) cfg.getDouble("msg.sound-pitch",  1.5);
    }

    public void save() {
        FileConfiguration cfg = new YamlConfiguration();
        cfg.set("disabled-worlds",    new ArrayList<>(disabledWorlds));
        cfg.set("local.enabled",      localEnabled);
        cfg.set("local.prefix",       localPrefix);
        cfg.set("local.radius",       localRadius);
        cfg.set("global.radius",     globalRadius);
        cfg.set("local.cooldown",     localCooldown);
        cfg.set("global.enabled",     globalEnabled);
        cfg.set("global.prefix",      globalPrefix);
        cfg.set("global.cooldown",    globalCooldown);
        cfg.set("global.trigger",     globalTrigger);
        cfg.set("team.enabled",       teamEnabled);
        cfg.set("team.cooldown",      teamCooldown);
        cfg.set("msg.send-format",    msgSendFormat);
        cfg.set("msg.receive-format", msgReceiveFormat);
        cfg.set("msg.sound",          msgSound);
        cfg.set("msg.sound-volume",   msgSoundVolume);
        cfg.set("msg.sound-pitch",    msgSoundPitch);
        try { cfg.save(file); }
        catch (IOException ex) { plugin.getLogger().warning("chat.yml save: " + ex.getMessage()); }
    }

    // Getters / setters
    public Set<String> getDisabledWorlds() { return disabledWorlds; }
    public boolean isWorldEnabled(String world) { return !disabledWorlds.contains(world); }
    public void disableWorld(String world)  { disabledWorlds.add(world); save(); }
    public void enableWorld(String world)   { disabledWorlds.remove(world); save(); }

    public boolean isLocalEnabled()  { return localEnabled; }
    public void setLocalEnabled(boolean v) { localEnabled = v; }
    public String getLocalPrefix()   { return localPrefix; }
    public void setLocalPrefix(String v) { localPrefix = v; }
    public int getLocalRadius()      { return localRadius; }
    public int getGlobalRadius()     { return globalRadius; }
    public void setGlobalRadius(int v) { globalRadius = v; }
    public void setLocalRadius(int v) { localRadius = v; }
    public int getLocalCooldown()    { return localCooldown; }
    public void setLocalCooldown(int v) { localCooldown = v; }

    public boolean isGlobalEnabled() { return globalEnabled; }
    public void setGlobalEnabled(boolean v) { globalEnabled = v; }
    public String getGlobalPrefix()  { return globalPrefix; }
    public void setGlobalPrefix(String v) { globalPrefix = v; }
    public int getGlobalCooldown()   { return globalCooldown; }
    public void setGlobalCooldown(int v) { globalCooldown = v; }
    public String getGlobalTrigger() { return globalTrigger; }
    public void setGlobalTrigger(String v) { globalTrigger = v; }

    public boolean isTeamEnabled()   { return teamEnabled; }
    public void setTeamEnabled(boolean v) { teamEnabled = v; }
    public int getTeamCooldown()     { return teamCooldown; }
    public void setTeamCooldown(int v) { teamCooldown = v; }

    public String getMsgSendFormat()    { return msgSendFormat; }
    public void setMsgSendFormat(String v) { msgSendFormat = v; }
    public String getMsgReceiveFormat() { return msgReceiveFormat; }
    public void setMsgReceiveFormat(String v) { msgReceiveFormat = v; }
    public String getMsgSound()         { return msgSound; }
    public void setMsgSound(String v)   { msgSound = v; }
    public float getMsgSoundVolume()    { return msgSoundVolume; }
    public void setMsgSoundVolume(float v) { msgSoundVolume = v; }
    public float getMsgSoundPitch()     { return msgSoundPitch; }
    public void setMsgSoundPitch(float v)  { msgSoundPitch = v; }
}
