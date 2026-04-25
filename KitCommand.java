package ru.capturegame.kit;

import org.bukkit.GameMode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import ru.capturegame.CapturePlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Менеджер своих китов игроков.
 * Каждый игрок может иметь несколько китов (слоты ограничиваются через LuckPerms).
 * Сохраняется в plugins/CapturePlugin/custom_player_kits.yml
 */
public class CustomKitManager {

    private final CapturePlugin plugin;
    private final File file;

    // uuid -> список своих китов
    private final Map<UUID, List<PlayerKit>> kitsMap = new HashMap<>();
    // uuid -> активный режим редактирования (имя кита или null)
    private final Map<UUID, String> editingMode = new HashMap<>();
    // uuid -> место телепорта редактирования
    private final Map<UUID, org.bukkit.Location> editLocations = new HashMap<>();
    // uuid -> предыдущие предметы кита (для /kit leave)
    private final Map<UUID, ItemStack[]> previousItems = new HashMap<>();

    // Слоты по умолчанию (если нет LuckPerms группы)
    private static final int DEFAULT_SLOTS = 3;

    // LuckPerms группа -> кол-во слотов
    private final Map<String, Integer> groupSlots = new LinkedHashMap<>();

    public CustomKitManager(CapturePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "custom_player_kits.yml");
        // Дефолтные настройки групп
        groupSlots.put("vip", 5);
        groupSlots.put("vip+", 7);
        groupSlots.put("premium", 10);
    }

    // ── Загрузка/сохранение ─────────────────────────────────

    public void load() {
        if (!file.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);

        // Загружаем слоты групп
        ConfigurationSection gs = cfg.getConfigurationSection("group-slots");
        if (gs != null) {
            for (String group : gs.getKeys(false)) {
                groupSlots.put(group, gs.getInt(group, DEFAULT_SLOTS));
            }
        }

        // Загружаем глобальную точку редактирования
        if (cfg.contains("global-edit-location.world")) {
            String world = cfg.getString("global-edit-location.world");
            org.bukkit.World w = org.bukkit.Bukkit.getWorld(world);
            if (w != null) {
                globalEditLocation = new org.bukkit.Location(w,
                    cfg.getDouble("global-edit-location.x"),
                    cfg.getDouble("global-edit-location.y"),
                    cfg.getDouble("global-edit-location.z"),
                    (float) cfg.getDouble("global-edit-location.yaw"),
                    (float) cfg.getDouble("global-edit-location.pitch"));
            }
        }
        ConfigurationSection players = cfg.getConfigurationSection("players");
        if (players == null) return;

        for (String uuidStr : players.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(uuidStr);
                List<PlayerKit> kits = new ArrayList<>();
                ConfigurationSection kitsSection = players.getConfigurationSection(uuidStr + ".kits");
                if (kitsSection != null) {
                    for (String kitName : kitsSection.getKeys(false)) {
                        org.bukkit.configuration.ConfigurationSection kitSec =
                            kitsSection.getConfigurationSection(kitName);
                        if (kitSec == null) continue;
                        int count = kitSec.getInt("count", 41);
                        List<ItemStack> items = new ArrayList<>();
                        for (int i = 0; i < count; i++) items.add(null);
                        org.bukkit.configuration.ConfigurationSection slotsSec =
                            kitSec.getConfigurationSection("slots");
                        if (slotsSec != null) {
                            for (String slotStr : slotsSec.getKeys(false)) {
                                try {
                                    int idx = Integer.parseInt(slotStr);
                                    Object obj = slotsSec.get(slotStr);
                                    if (obj instanceof ItemStack is && idx >= 0 && idx < count) {
                                        items.set(idx, is);
                                    }
                                } catch (NumberFormatException ignored) {}
                            }
                        } else {
                            // Обратная совместимость: старый формат списка
                            List<?> rawItems = kitSec.getList("items");
                            if (rawItems != null) {
                                items.clear();
                                for (Object obj : rawItems) {
                                    if (obj instanceof ItemStack is) items.add(is);
                                    else items.add(null);
                                }
                            }
                        }
                        kits.add(new PlayerKit(kitName, items));
                    }
                }
                kitsMap.put(uuid, kits);
            } catch (Exception e) {
                plugin.getLogger().warning("CustomKitManager load error: " + e.getMessage());
            }
        }
    }

    public void save() {
        FileConfiguration cfg = new YamlConfiguration();

        // Сохраняем слоты групп
        for (Map.Entry<String, Integer> e : groupSlots.entrySet()) {
            cfg.set("group-slots." + e.getKey(), e.getValue());
        }

        for (Map.Entry<UUID, List<PlayerKit>> entry : kitsMap.entrySet()) {
            String uuidStr = entry.getKey().toString();
            for (PlayerKit kit : entry.getValue()) {
                // Сохраняем каждый слот явно, чтобы null-слоты не терялись
                String base = "players." + uuidStr + ".kits." + kit.name;
                cfg.set(base + ".count", kit.items.size());
                for (int i = 0; i < kit.items.size(); i++) {
                    org.bukkit.inventory.ItemStack item = kit.items.get(i);
                    if (item != null && item.getType() != org.bukkit.Material.AIR) {
                        cfg.set(base + ".slots." + i, item);
                    }
                }
            }
        }
        // Сохраняем глобальную точку редактирования
        if (globalEditLocation != null && globalEditLocation.getWorld() != null) {
            cfg.set("global-edit-location.world", globalEditLocation.getWorld().getName());
            cfg.set("global-edit-location.x", globalEditLocation.getX());
            cfg.set("global-edit-location.y", globalEditLocation.getY());
            cfg.set("global-edit-location.z", globalEditLocation.getZ());
            cfg.set("global-edit-location.yaw", (double) globalEditLocation.getYaw());
            cfg.set("global-edit-location.pitch", (double) globalEditLocation.getPitch());
        }
        try { cfg.save(file); } catch (IOException e) {
            plugin.getLogger().severe("CustomKitManager save error: " + e.getMessage());
        }
    }

    // ── API ──────────────────────────────────────────────────

    public List<PlayerKit> getKits(UUID uuid) {
        return kitsMap.getOrDefault(uuid, new ArrayList<>());
    }

    public int getMaxSlots(Player player) {
        try {
            net.luckperms.api.LuckPerms lp = net.luckperms.api.LuckPermsProvider.get();
            net.luckperms.api.model.user.User user = lp.getUserManager().getUser(player.getUniqueId());
            if (user != null) {
                // Берём значение из groupSlots для "default" как базу
                int max = groupSlots.getOrDefault("default", DEFAULT_SLOTS);
                // Проверяем primaryGroup
                String primary = user.getPrimaryGroup().toLowerCase();
                if (groupSlots.containsKey(primary))
                    max = Math.max(max, groupSlots.get(primary));
                // Проверяем все группы через InheritanceNode
                for (net.luckperms.api.node.Node node : user.getNodes()) {
                    if (node instanceof net.luckperms.api.node.types.InheritanceNode in) {
                        String group = in.getGroupName().toLowerCase();
                        if (groupSlots.containsKey(group))
                            max = Math.max(max, groupSlots.get(group));
                    }
                }
                return max;
            }
        } catch (Exception e) { /* LuckPerms не установлен */ }
        return groupSlots.getOrDefault("default", DEFAULT_SLOTS);
    }

    public boolean canCreateKit(Player player) {
        return getKits(player.getUniqueId()).size() < getMaxSlots(player);
    }

    public void saveKit(UUID uuid, String name, ItemStack[] items) {
        List<PlayerKit> kits = kitsMap.computeIfAbsent(uuid, k -> new ArrayList<>());
        // Ищем существующий кит с таким именем
        for (PlayerKit kit : kits) {
            if (kit.name.equalsIgnoreCase(name)) {
                kit.items = Arrays.asList(items);
                save();
                return;
            }
        }
        // Создаём новый
        kits.add(new PlayerKit(name, Arrays.asList(items)));
        save();
    }

    /** Применяет кастомный кит игроку (инвентарь + броня + offhand) */
    public void applyKit(org.bukkit.entity.Player player, String name) {
        PlayerKit kit = getKit(player.getUniqueId(), name);
        if (kit == null) return;
        player.getInventory().clear();
        player.getInventory().setHelmet(null);
        player.getInventory().setChestplate(null);
        player.getInventory().setLeggings(null);
        player.getInventory().setBoots(null);
        player.getInventory().setItemInOffHand(null);
        for (int i = 0; i < Math.min(kit.items.size(), 36); i++) {
            player.getInventory().setItem(i, kit.items.get(i));
        }
        if (kit.items.size() > 36) player.getInventory().setBoots(kit.items.get(36));
        if (kit.items.size() > 37) player.getInventory().setLeggings(kit.items.get(37));
        if (kit.items.size() > 38) player.getInventory().setChestplate(kit.items.get(38));
        if (kit.items.size() > 39) player.getInventory().setHelmet(kit.items.get(39));
        if (kit.items.size() > 40 && kit.items.get(40) != null)
            player.getInventory().setItemInOffHand(kit.items.get(40));
    }

    public void deleteKit(UUID uuid, String name) {
        List<PlayerKit> kits = kitsMap.get(uuid);
        if (kits != null) {
            kits.removeIf(k -> k.name.equalsIgnoreCase(name));
            save();
        }
    }

    public PlayerKit getKit(UUID uuid, String name) {
        List<PlayerKit> kits = kitsMap.get(uuid);
        if (kits == null) return null;
        for (PlayerKit kit : kits) {
            if (kit.name.equalsIgnoreCase(name)) return kit;
        }
        return null;
    }

    // ── Режим редактирования ─────────────────────────────────

    public void enterEditMode(Player player, String kitName) {
        // Сохраняем текущий инвентарь
        previousItems.put(player.getUniqueId(), player.getInventory().getContents().clone());
        editingMode.put(player.getUniqueId(), kitName);

        // Телепортируем на место редактирования
        if (globalEditLocation != null) {
            player.teleport(globalEditLocation);
            editLocations.put(player.getUniqueId(), globalEditLocation.clone());
        } else {
            editLocations.put(player.getUniqueId(), player.getLocation().clone());
        }

        // Очищаем инвентарь и загружаем предметы существующего кита (если есть)
        player.getInventory().clear();
        player.getInventory().setHelmet(null);
        player.getInventory().setChestplate(null);
        player.getInventory().setLeggings(null);
        player.getInventory().setBoots(null);
        player.getInventory().setItemInOffHand(null);
        PlayerKit existing = getKit(player.getUniqueId(), kitName);
        if (existing != null) {
            for (int i = 0; i < Math.min(existing.items.size(), 36); i++) {
                player.getInventory().setItem(i, existing.items.get(i));
            }
            // Загружаем броню и offhand (слоты 36-40)
            if (existing.items.size() > 36) player.getInventory().setBoots(existing.items.get(36));
            if (existing.items.size() > 37) player.getInventory().setLeggings(existing.items.get(37));
            if (existing.items.size() > 38) player.getInventory().setChestplate(existing.items.get(38));
            if (existing.items.size() > 39) player.getInventory().setHelmet(existing.items.get(39));
            if (existing.items.size() > 40 && existing.items.get(40) != null)
                player.getInventory().setItemInOffHand(existing.items.get(40));
        }

        // Creative — игрок может брать предметы из инвентаря
        player.setGameMode(org.bukkit.GameMode.CREATIVE);
        // Но инвентарь можно редактировать свободно
        player.sendMessage(ru.capturegame.utils.MessageUtils.colorize(
            "\n&6&l▶ Режим создания кита: &e" + kitName +
            "\n&7Добавьте предметы в инвентарь через Creative меню (/gamemode creative недоступно)." +
            "\n&7Используйте команды:" +
            "\n  &a/kit save &e" + kitName + " &7— сохранить и выйти" +
            "\n  &c/kit leave &7— выйти без сохранения\n"
        ));
    }

    public void exitEditMode(Player player, boolean save) {
        UUID uuid = player.getUniqueId();
        String kitName = editingMode.remove(uuid);
        if (kitName == null) return;

        if (save) {
            // Сохраняем инвентарь (0-35) + броню (36-39) + offhand (40)
            ItemStack[] inv = new ItemStack[41];
            for (int i = 0; i < 36; i++) inv[i] = player.getInventory().getItem(i);
            // Броня: boots=36, leggings=37, chestplate=38, helmet=39
            org.bukkit.inventory.PlayerInventory pi = player.getInventory();
            inv[36] = pi.getBoots();
            inv[37] = pi.getLeggings();
            inv[38] = pi.getChestplate();
            inv[39] = pi.getHelmet();
            inv[40] = pi.getItemInOffHand().getType() == org.bukkit.Material.AIR ? null : pi.getItemInOffHand();
            saveKit(uuid, kitName, inv);
            player.sendMessage(ru.capturegame.utils.MessageUtils.colorize("&aКит &e" + kitName + " &aсохранён!"));
        } else {
            player.sendMessage(ru.capturegame.utils.MessageUtils.colorize("&cВыход без сохранения."));
        }

        // Восстанавливаем инвентарь
        player.getInventory().clear();
        ItemStack[] prev = previousItems.remove(uuid);
        if (prev != null) player.getInventory().setContents(prev);
        player.setGameMode(org.bukkit.GameMode.ADVENTURE);
        // Телепортируем на мировой спавн
        org.bukkit.Location globalSpawn = plugin.getPluginConfig2().getGlobalSpawn();
        if (globalSpawn != null) {
            player.teleport(globalSpawn);
        }
    }

    public boolean isEditing(UUID uuid) {
        return editingMode.containsKey(uuid);
    }

    public String getEditingKitName(UUID uuid) {
        return editingMode.get(uuid);
    }

    public void handlePlayerQuit(Player player) {
        if (isEditing(player.getUniqueId())) {
            exitEditMode(player, false);
        }
    }

    public Map<String, Integer> getGroupSlots() { return groupSlots; }

    // ── Модель кита ──────────────────────────────────────────

    public static class PlayerKit {
        public String name;
        public List<ItemStack> items;

        public PlayerKit(String name, List<ItemStack> items) {
            this.name = name;
            this.items = new ArrayList<>(items);
        }
    }

    // ── Коллбэки для GUI ────────────────────────────────────
    private final Map<UUID, java.util.function.Consumer<String>> callbacks = new HashMap<>();

    public void storeCallback(UUID uuid, java.util.function.Consumer<String> callback) {
        callbacks.put(uuid, callback);
    }

    public java.util.function.Consumer<String> getAndRemoveCallback(UUID uuid) {
        return callbacks.remove(uuid);
    }


    public org.bukkit.Location getEditLocation(UUID uuid) {
        return editLocations.get(uuid);
    }

    public void setEditLocation(UUID uuid, org.bukkit.Location location) {
        editLocations.put(uuid, location);
    }

    private org.bukkit.Location globalEditLocation = null;

    public org.bukkit.Location getGlobalEditLocation() { return globalEditLocation; }
    public void setGlobalEditLocation(org.bukkit.Location loc) { this.globalEditLocation = loc; }

}