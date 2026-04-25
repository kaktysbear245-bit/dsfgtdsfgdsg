package ru.capturegame.gui;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.capturegame.CapturePlugin;
import ru.capturegame.lobby.Lobby;
import ru.capturegame.map.GameMap;
import ru.capturegame.utils.MessageUtils;

import java.util.*;
import java.util.function.BiConsumer;

/**
 * GUI выбора карты и варианта.
 * Callback: (mapId, variantId) — variantId может быть null (основной шаблон).
 */
public class MapSelectGUI implements Listener {

    private static final String TITLE_MAPS   = "§6Выбор карты";
    private static final String TITLE_VARS   = "§6Варианты: ";

    private final CapturePlugin plugin;

    // Контекст выбора: игрок -> callback
    private final Map<UUID, BiConsumer<String, String>> pendingCallbacks = new HashMap<>();
    // Для экрана вариантов: игрок -> mapId
    private final Map<UUID, String> variantContext = new HashMap<>();
    // Лобби из которого открыли GUI — для возврата при ESC
    private final Map<UUID, Lobby> pendingLobbies = new HashMap<>();

    public MapSelectGUI(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, BiConsumer<String, String> callback) {
        open(player, callback, null);
    }

    public void open(Player player, BiConsumer<String, String> callback, Lobby lobby) {
        pendingCallbacks.put(player.getUniqueId(), callback);
        if (lobby != null) pendingLobbies.put(player.getUniqueId(), lobby);
        openMapList(player);
    }

    /**
     * Группирует карты по имени+размер+точки+команды.
     * Ключ группы — "name|size|points|teams"
     */
    /**
     * Открывает GUI с возможностью выбрать группу карт или конкретную карту.
     * Если mapId начинается с "__group__:" — выбрана группа.
     */
    public void openWithGroup(Player player, BiConsumer<String, String> callback) {
        pendingCallbacks.put(player.getUniqueId(), callback);
        openGroupOrMap(player);
    }

    private void openGroupOrMap(Player player) {
        java.util.Map<String, List<GameMap>> groups = groupMaps();
        List<String> groupNames = new ArrayList<>(groups.keySet());
        // Получаем уникальные имена карт (это и есть "группы")
        java.util.Set<String> uniqueNames = new java.util.LinkedHashSet<>();
        for (GameMap m : plugin.getMapManager().getAllMaps()) uniqueNames.add(m.getName());

        int size = Math.max(27, (((uniqueNames.size() + 9) / 9) + 1) * 9);
        size = Math.min(size, 54);
        Inventory inv = Bukkit.createInventory(null, size, "Выбор карты / группы");

        int slot = 0;
        for (String name : uniqueNames) {
            // Все карты с этим именем
            List<GameMap> byName = plugin.getMapManager().getAllMaps().stream()
                    .filter(m -> m.getName().equals(name))
                    .collect(java.util.stream.Collectors.toList());

            long total = byName.size() + byName.stream().mapToLong(m -> m.getVariants().size()).sum();
            long occupied = plugin.getGameManager().getAllSessions().stream()
                    .filter(s -> s.isActive() && byName.stream().anyMatch(m -> m.getId().equals(s.getMap().getId())))
                    .count();

            List<String> lore = new ArrayList<>();
            lore.add("&7Карт в группе: &f" + byName.size() + " &7(+варианты: &f" + total + "&7)");
            if (occupied > 0) {
                lore.add("&e" + occupied + "/" + total + " &7занято");
            } else {
                lore.add("&aВсе свободны");
            }
            lore.add("&aЛКМ: выбрать группу &7(авто-выбор свободной)");
            lore.add("&bПКМ: выбрать конкретную карту");

            Material mat = occupied >= total ? Material.BLACK_STAINED_GLASS_PANE
                    : occupied > 0 ? Material.ORANGE_STAINED_GLASS_PANE : Material.FILLED_MAP;
            inv.setItem(slot++, makeItem(mat, "&6[Группа] &f" + name, lore));
        }
        inv.setItem(size - 1, makeItem(Material.BARRIER, "&cОтмена", java.util.Collections.emptyList()));
        player.openInventory(inv);
    }

    private java.util.Map<String, List<GameMap>> groupMaps() {
        java.util.Map<String, List<GameMap>> groups = new java.util.LinkedHashMap<>();
        for (GameMap map : plugin.getMapManager().getAllMaps()) {
            String key = map.getName() + "|" + map.getSize() + "|" + map.getDeclaredPoints() + "|" + map.getDeclaredTeams();
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(map);
        }
        return groups;
    }

    private void openMapList(Player player) {
        java.util.Map<String, List<GameMap>> groups = groupMaps();
        List<List<GameMap>> groupList = new ArrayList<>(groups.values());
        int size = Math.max(27, ((groupList.size() / 9) + 2) * 9);
        Inventory inv = Bukkit.createInventory(null, size, TITLE_MAPS);

        for (int i = 0; i < groupList.size(); i++) {
            List<GameMap> group = groupList.get(i);
            GameMap sample = group.get(0);
            long occupied = group.stream().filter(m -> plugin.getGameManager().getAllSessions().stream().anyMatch(s -> s.isActive() && s.getMap().getId().equals(m.getId()))).count();
            boolean allFree = occupied == 0;
            boolean allBusy = occupied == group.size();

            List<String> lore = new ArrayList<>();
            lore.add("&7Точек: &f" + sample.getDeclaredPoints() + "  &7Команд: &f" + sample.getDeclaredTeams());
            lore.add("&7Размер: &f" + sample.getSize());
            if (group.size() > 1) {
                String statusColor = allFree ? "&a" : (allBusy ? "&c" : "&e");
                lore.add(statusColor + occupied + "/" + group.size() + " карт занято");
            } else {
                lore.add(allBusy ? "&c⚔ Сейчас используется" : "&aСвободна");
            }
            // Показываем варианты если есть хотя бы у одной
            boolean hasVariants = group.stream().anyMatch(m -> !m.getVariants().isEmpty());
            if (group.size() > 1 || hasVariants) {
                lore.add("&eЛКМ: выбрать  &bПКМ: варианты/копии");
            } else {
                lore.add("&aНажмите для выбора");
            }
            Material mat = allBusy ? Material.BLACK_STAINED_GLASS_PANE
                    : (occupied > 0 ? Material.ORANGE_STAINED_GLASS_PANE : Material.FILLED_MAP);
            inv.setItem(i, makeItem(mat, "&b" + sample.getName(), lore));
        }
        inv.setItem(size - 1, makeItem(Material.BARRIER, "&cОтмена", Collections.emptyList()));
        player.openInventory(inv);
    }

    private void openGroupDetail(Player player, List<GameMap> group) {
        GameMap sample = group.get(0);
        int size = Math.max(27, ((group.size() / 9) + 2) * 9);
        Inventory inv = Bukkit.createInventory(null, size, "§6Копии: " + sample.getName());
        for (int i = 0; i < group.size(); i++) {
            GameMap map = group.get(i);
            boolean inUse = plugin.getGameManager().getAllSessions().stream().anyMatch(s -> s.isActive() && s.getMap().getId().equals(map.getId()));
            List<String> lore = new ArrayList<>();
            lore.add(inUse ? "&c⚔ Занята" : "&aСвободна");
            if (!map.getVariants().isEmpty()) {
                lore.add("&7Вариантов: &b" + map.getVariants().size());
                lore.add("&eЛКМ: выбрать  &bПКМ: варианты");
            } else {
                lore.add("&aНажмите для выбора");
            }
            Material mat = inUse ? Material.BLACK_STAINED_GLASS_PANE : Material.FILLED_MAP;
            inv.setItem(i, makeItem(mat, "&b" + map.getName() + " &7#" + (i + 1), lore));
        }
        inv.setItem(size - 1, makeItem(Material.ARROW, "&7Назад", Collections.emptyList()));
        player.openInventory(inv);
    }

        private void openVariantList(Player player, GameMap map) {
        variantContext.put(player.getUniqueId(), map.getId());
        List<GameMap.MapVariant> variants = map.getVariants();
        int size = Math.max(27, ((variants.size() / 9) + 2) * 9);
        Inventory inv = Bukkit.createInventory(null, size, TITLE_VARS + map.getName());

        // Первый слот — основной шаблон
        inv.setItem(0, makeItem(Material.FILLED_MAP, "&bОсновной спавн",
                Arrays.asList("&7Координаты по умолчанию", "&aНажмите для выбора")));

        for (int i = 0; i < variants.size(); i++) {
            GameMap.MapVariant v = variants.get(i);
            List<String> lore = new ArrayList<>();
            lore.add("&7" + v.getLabel());
            lore.add("&7Спеков спавн: " + (v.getSpectatorSpawn() != null ? "&aЗадан" : "&cНет"));
            for (ru.capturegame.game.GameTeam t : map.getTeamTemplates()) {
                Location loc = v.getTeamSpawn(t.getId());
                lore.add("  " + t.getFormattedName() + " &7спавн: " + (loc != null ? "&aЗадан" : "&cОт шаблона"));
            }
            lore.add("&aНажмите для выбора");
            inv.setItem(i + 1, makeItem(Material.MAP, "&e" + v.getLabel(), lore));
        }
        inv.setItem(size - 1, makeItem(Material.ARROW, "&7Назад", Collections.emptyList()));
        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        UUID uuid = player.getUniqueId();
        String title = plain(event);

        // ── Экран выбора группы (openWithGroup) ──
        if (title.equals("Выбор карты / группы")) {
            event.setCancelled(true);
            if (!pendingCallbacks.containsKey(uuid)) return;
            int slot = event.getRawSlot();
            int invSize = event.getInventory().getSize();
            if (slot < 0 || slot >= invSize) return;
            if (slot == invSize - 1) { pendingCallbacks.remove(uuid); player.closeInventory(); return; }

            java.util.Set<String> uniqueNames = new java.util.LinkedHashSet<>();
            for (GameMap m : plugin.getMapManager().getAllMaps()) uniqueNames.add(m.getName());
            List<String> nameList = new ArrayList<>(uniqueNames);
            if (slot >= nameList.size()) return;
            String groupName = nameList.get(slot);

            if (event.isRightClick()) {
                // ПКМ — перейти к выбору конкретной карты из группы
                openMapList(player);
            } else {
                // ЛКМ — выбрать всю группу: при старте авто-выбор свободной карты
                BiConsumer<String, String> cb = pendingCallbacks.remove(uuid);
                player.closeInventory();
                cb.accept("__group__:" + groupName, null);
            }
            return;
        }

        // ── Экран выбора конкретной карты (open / openMapList) ──
        if (title.equals("Выбор карты")) {
            event.setCancelled(true);
            if (!pendingCallbacks.containsKey(uuid)) return;

            int slot = event.getRawSlot();
            int invSize = event.getInventory().getSize();
            if (slot < 0 || slot >= invSize) return;

            if (slot == invSize - 1) {
                pendingCallbacks.remove(uuid);
                player.closeInventory();
                return;
            }

            java.util.Map<String, List<GameMap>> groups = groupMaps();
            List<List<GameMap>> groupList = new ArrayList<>(groups.values());
            if (slot >= groupList.size()) return;

            List<GameMap> group = groupList.get(slot);
            boolean hasVariants = group.stream().anyMatch(m -> !m.getVariants().isEmpty());

            if ((group.size() > 1 || hasVariants) && event.isRightClick()) {
                openGroupDetail(player, group);
            } else {
                GameMap chosen = group.stream()
                        .filter(m -> plugin.getGameManager().getAllSessions().stream()
                                .noneMatch(s -> s.isActive() && s.getMap().getId().equals(m.getId())))
                        .findFirst().orElse(group.get(0));
                BiConsumer<String, String> cb = pendingCallbacks.remove(uuid);
                player.closeInventory();
                cb.accept(chosen.getId(), null);
            }
            return;
        }

        if (title.contains("Копии: ")) {
            event.setCancelled(true);
            if (!pendingCallbacks.containsKey(uuid)) return;
            int slot = event.getRawSlot();
            int invSize = event.getInventory().getSize();
            if (slot < 0 || slot >= invSize) return;
            if (slot == invSize - 1) { openMapList(player); return; } // назад
            // Восстанавливаем группу из названия
            String groupName = title.substring(title.indexOf("Копии: ") + "Копии: ".length());
            List<GameMap> group = groupMaps().values().stream()
                    .filter(g -> g.get(0).getName().equals(groupName))
                    .findFirst().orElse(null);
            if (group == null) return;
            // Слоты: 0..group.size()-1 = копии; дальше = варианты первой
            if (slot < group.size()) {
                GameMap map = group.get(slot);
                if (event.isRightClick() && !map.getVariants().isEmpty()) {
                    openVariantList(player, map);
                } else {
                    BiConsumer<String, String> cb = pendingCallbacks.remove(uuid);
                    player.closeInventory();
                    cb.accept(map.getId(), null);
                }
            }
            return;
        }

        if (title.contains("Варианты: ")) {
            event.setCancelled(true);
            String variantMapContext = variantContext.get(uuid);
            if (variantMapContext == null) return;
            GameMap map = plugin.getMapManager().getMap(variantMapContext);
            if (map == null) return;

            int slot = event.getRawSlot();
            int size = event.getInventory().getSize();

            // Кнопка назад
            if (slot == size - 1) {
                variantContext.remove(uuid);
                openMapList(player);
                return;
            }

            if (slot == 0) {
                // Основной
                BiConsumer<String, String> cb = pendingCallbacks.remove(uuid);
                variantContext.remove(uuid);
                player.closeInventory();
                if (cb != null) cb.accept(map.getId(), null);
                return;
            }

            int variantIdx = slot - 1;
            if (variantIdx >= map.getVariants().size()) return;
            GameMap.MapVariant variant = map.getVariants().get(variantIdx);
            BiConsumer<String, String> cb = pendingCallbacks.remove(uuid);
            variantContext.remove(uuid);
            player.closeInventory();
            if (cb != null) cb.accept(map.getId(), variant.getVariantId());
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        UUID uuid = player.getUniqueId();
        if (!pendingCallbacks.containsKey(uuid)) return;
        String title = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                .plainText().serialize(event.getView().title());
        // Наши GUI — Выбор карты, Копии, Варианты
        if (!title.contains("Выбор карты") && !title.contains("Копии:") && !title.contains("Варианты:")) return;
        // Игрок закрыл без выбора
        pendingCallbacks.remove(uuid);
        variantContext.remove(uuid);
        Lobby lobby = pendingLobbies.remove(uuid);
        if (lobby != null) {
            boolean onPlatform = lobby.getPlayersOnPlatform().contains(uuid);
            if (onPlatform) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) CustomLobbyConfigGUI.open(player, lobby, plugin);
                }, 3L);
            } else {
                plugin.getLobbyManager().onPlayerLeave(player, lobby);
            }
        }
    }

    private String plain(InventoryClickEvent e) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                .plainText().serialize(e.getView().title());
    }

    private ItemStack makeItem(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MessageUtils.colorize(name));
        List<net.kyori.adventure.text.Component> lc = new ArrayList<>();
        for (String s : lore) lc.add(MessageUtils.colorize(s));
        meta.lore(lc);
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }
}
