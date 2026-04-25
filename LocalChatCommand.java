package ru.capturegame.chat;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import ru.capturegame.CapturePlugin;
import ru.capturegame.utils.MessageUtils;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class MsgCommand implements CommandExecutor {

    private final CapturePlugin plugin;
    private final File ignoresFile;
    // uuid -> последний собеседник
    public static final Map<UUID, UUID> lastMsg = new HashMap<>();
    // uuid -> список заигноренных
    public static final Map<UUID, Set<UUID>> ignored = new HashMap<>();

    public MsgCommand(CapturePlugin plugin) { 
        this.plugin = plugin;
        this.ignoresFile = new File(plugin.getDataFolder(), "ignores.yml");
        loadIgnores();
    }

    /** Загрузка игноров из файла */
    public void loadIgnores() {
        if (!ignoresFile.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(ignoresFile);
        for (String uuidStr : cfg.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(uuidStr);
                Set<UUID> set = new HashSet<>();
                for (String ignoredUuid : cfg.getStringList(uuidStr)) {
                    set.add(UUID.fromString(ignoredUuid));
                }
                ignored.put(uuid, set);
            } catch (Exception ignored2) {}
        }
    }

    /** Сохранение игноров в файл */
    public void saveIgnores() {
        FileConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, Set<UUID>> e : ignored.entrySet()) {
            List<String> list = new ArrayList<>();
            for (UUID u : e.getValue()) list.add(u.toString());
            cfg.set(e.getKey().toString(), list);
        }
        try { cfg.save(ignoresFile); }
        catch (IOException ex) { plugin.getLogger().warning("ignores save: " + ex.getMessage()); }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Только для игроков."); return true;
        }

        if (label.equalsIgnoreCase("ignore")) {
            handleIgnore(player, args, false); return true;
        }
        if (label.equalsIgnoreCase("unignore")) {
            handleIgnore(player, args, true); return true;
        }
        if (label.equalsIgnoreCase("r") || label.equalsIgnoreCase("reply")) {
            UUID targetUUID = lastMsg.get(player.getUniqueId());
            if (targetUUID == null) {
                MessageUtils.sendSystem(player, "&cНет активного диалога.");
                return true;
            }
            Player target = Bukkit.getPlayer(targetUUID);
            if (target == null) {
                MessageUtils.sendSystem(player, "&cИгрок не онлайн.");
                return true;
            }
            sendMsg(player, target, String.join(" ", args));
            return true;
        }

        // /msg <player> <message>
        if (args.length < 2) {
            player.sendMessage(MessageUtils.colorize("&cИспользование: /msg <игрок> <сообщение>"));
            return true;
        }
        Player target = Bukkit.getPlayer(args[0]);
        if (target == null) {
            MessageUtils.sendSystem(player, "&cИгрок &f" + args[0] + " &cне найден.");
            return true;
        }
        if (target.equals(player)) {
            MessageUtils.sendSystem(player, "&cВы не можете написать себе.");
            return true;
        }
        String message = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        sendMsg(player, target, message);
        return true;
    }

    private void sendMsg(Player sender, Player target, String message) {
        // Проверка игнора
        Set<UUID> targetIgnored = ignored.getOrDefault(target.getUniqueId(), Collections.emptySet());
        if (targetIgnored.contains(sender.getUniqueId())) {
            MessageUtils.sendSystem(sender, "&cЭтот игрок вас заигнорировал.");
            return;
        }

        ChatConfig cfg = plugin.getChatConfig();

        // Сообщение отправителю
        String sendFmt = cfg.getMsgSendFormat()
                .replace("{target}", target.getName())
                .replace("{message}", message);
        sender.sendMessage(MessageUtils.colorize(sendFmt));

        // Сообщение получателю
        String recvFmt = cfg.getMsgReceiveFormat()
                .replace("{sender}", sender.getName())
                .replace("{message}", message);
        target.sendMessage(MessageUtils.colorize(recvFmt));

        // Звук получателю
        try {
            Sound sound = Sound.valueOf(cfg.getMsgSound());
            target.playSound(target.getLocation(), sound, cfg.getMsgSoundVolume(), cfg.getMsgSoundPitch());
        } catch (Exception ignored2) {}

        // Запоминаем диалог
        lastMsg.put(sender.getUniqueId(), target.getUniqueId());
        lastMsg.put(target.getUniqueId(), sender.getUniqueId());
    }

    private void handleIgnore(Player player, String[] args, boolean unignore) {
        if (args.length == 0) {
            MessageUtils.sendSystem(player, "&cИспользование: /" + (unignore ? "unignore" : "ignore") + " <игрок>");
            return;
        }
        Player target = Bukkit.getPlayer(args[0]);
        if (target == null) {
            MessageUtils.sendSystem(player, "&cИгрок &f" + args[0] + " &cне найден.");
            return;
        }
        Set<UUID> list = ignored.computeIfAbsent(player.getUniqueId(), k -> new HashSet<>());
        if (unignore) {
            list.remove(target.getUniqueId());
            MessageUtils.sendSystem(player, "&aВы сняли игнор с &f" + target.getName());
        } else {
            list.add(target.getUniqueId());
            MessageUtils.sendSystem(player, "&7Вы заигнорировали &f" + target.getName());
        }
        // Сохраняем игноры
        saveIgnores();
    }
}
