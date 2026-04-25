package ru.capturegame.chat;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import ru.capturegame.CapturePlugin;
import ru.capturegame.utils.MessageUtils;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Управляет автосообщениями — периодическими сообщениями всем игрокам.
 */
public class AutoMessageManager {

    public static class AutoMessage {
        public String id;
        public String text;       // поддерживает & цвета
        public int intervalSeconds;
        public boolean enabled;
        public String sound;      // название звука или "" для без звука
        public float soundVolume;
        public float soundPitch;

        public AutoMessage(String id, String text, int intervalSeconds) {
            this.id = id;
            this.text = text;
            this.intervalSeconds = intervalSeconds;
            this.enabled = true;
            this.sound = "";
            this.soundVolume = 1.0f;
            this.soundPitch = 1.0f;
        }
    }

    private final CapturePlugin plugin;
    private final File file;
    private final List<AutoMessage> messages = new ArrayList<>();
    private final Map<String, BukkitTask> tasks = new HashMap<>();

    public AutoMessageManager(CapturePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "auto_messages.yml");
    }

    public List<AutoMessage> getMessages() { return messages; }

    public void load() {
        if (!file.exists()) { save(); return; }
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        messages.clear();
        ConfigurationSection sec = cfg.getConfigurationSection("messages");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            ConfigurationSection ms = sec.getConfigurationSection(id);
            if (ms == null) continue;
            AutoMessage am = new AutoMessage(id,
                ms.getString("text", "&eАвтосообщение"),
                ms.getInt("interval", 60));
            am.enabled     = ms.getBoolean("enabled", true);
            am.sound       = ms.getString("sound", "");
            am.soundVolume = (float) ms.getDouble("sound-volume", 1.0);
            am.soundPitch  = (float) ms.getDouble("sound-pitch", 1.0);
            messages.add(am);
        }
    }

    public void save() {
        FileConfiguration cfg = new YamlConfiguration();
        for (AutoMessage am : messages) {
            String p = "messages." + am.id;
            cfg.set(p + ".text",         am.text);
            cfg.set(p + ".interval",     am.intervalSeconds);
            cfg.set(p + ".enabled",      am.enabled);
            cfg.set(p + ".sound",        am.sound);
            cfg.set(p + ".sound-volume", am.soundVolume);
            cfg.set(p + ".sound-pitch",  am.soundPitch);
        }
        try { cfg.save(file); }
        catch (IOException e) { plugin.getLogger().warning("auto_messages.yml save: " + e.getMessage()); }
    }

    public void addMessage(String text, int intervalSeconds) {
        String id = "msg_" + System.currentTimeMillis();
        AutoMessage am = new AutoMessage(id, text, intervalSeconds);
        messages.add(am);
        save();
        scheduleTask(am);
    }

    public void removeMessage(int index) {
        if (index < 0 || index >= messages.size()) return;
        AutoMessage am = messages.get(index);
        BukkitTask t = tasks.remove(am.id);
        if (t != null) t.cancel();
        messages.remove(index);
        save();
    }

    public void updateMessage(AutoMessage am) {
        BukkitTask old = tasks.remove(am.id);
        if (old != null) old.cancel();
        save();
        if (am.enabled) scheduleTask(am);
    }

    public void startAll() {
        stopAll();
        for (AutoMessage am : messages) {
            if (am.enabled) scheduleTask(am);
        }
    }

    public void stopAll() {
        for (BukkitTask t : tasks.values()) t.cancel();
        tasks.clear();
    }

    private void scheduleTask(AutoMessage am) {
        long ticks = (long) am.intervalSeconds * 20L;
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                p.sendMessage(MessageUtils.colorize(am.text));
                if (!am.sound.isEmpty()) {
                    try {
                        Sound s = Sound.valueOf(am.sound.toUpperCase());
                        p.playSound(p.getLocation(), s, am.soundVolume, am.soundPitch);
                    } catch (Exception ignored) {}
                }
            }
        }, ticks, ticks);
        tasks.put(am.id, task);
    }
}
