package ru.capturegame.gui;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameTeam;
import ru.capturegame.map.GameMap;
import ru.capturegame.utils.MessageUtils;

import java.util.*;
import java.util.function.Consumer;

public class MapManageGUI implements Listener {

    private static final String TITLE_LIST = "§6Управление картами";
    private static final String TITLE_MAP_PREFIX = "§6Карта: ";
    private static final String TITLE_TEAM_PREFIX = "§6Команда: ";
    private final CapturePlugin plugin;

    public MapManageGUI(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    private java.util.Map<String, List<GameMap>> groupMaps() {
        java.util.Map<String, List<GameMap>> groups = new java.util.LinkedHashMap<>();
        for (GameMap map : plugin.getMapManager().getAllMaps()) {
            String key = map.getName() + "|" + map.getSize() + "|" + map.getDeclaredPoints() + "|" + map.getDeclaredTeams();
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(map);
        }
        return groups;
    }

    public void open(Player player) {
        java.util.Map<String, List<GameMap>> groups = groupMaps();
        List<List<GameMap>> groupList = new ArrayList<>(groups.values());
        int size = Math.max(27, ((groupList.size() / 9) + 2) * 9);
        Inventory inv = Bukkit.createInventory(null, size, TITLE_LIST);
        for (int i = 0; i < groupList.size(); i++) {
            List<GameMap> group = groupList.get(i);
            GameMap sample = group.get(0);
            long occupied = group.stream().filter(m -> plugin.getGameManager().getAllSessions().stream().anyMatch(s -> s.isActive() && s.getMap().getId().equals(m.getId()))).count();
            boolean allBusy = occupied == group.size();
            List<String> lore = new ArrayList<>();
            lore.add("&7" + sample.getLegend());
            if (group.size() > 1) {
                String col = occupied == 0 ? "&a" : (allBusy ? "&c" : "&e");
                lore.add(col + occupied + "/" + group.size() + " карт занято");
                lore.add("&eЛКМ: открыть  &7(показывает все копии)");
            } else {
                lore.add(allBusy ? "&c⚔ Используется прямо сейчас" : "&aСвободна");
                if (!sample.getVariants().isEmpty()) lore.add("&7Вариантов: &b" + sample.getVariants().size());
                lore.add("&eНажмите для настройки");
            }
            Material mat = allBusy ? Material.RED_CONCRETE
                    : (occupied > 0 ? Material.ORANGE_STAINED_GLASS_PANE : Material.FILLED_MAP);
            inv.setItem(i, makeItem(mat, "&b" + sample.getName(), lore));
        }
        int last = size - 9;
        inv.setItem(last, makeItem(Material.LIME_WOOL, "&aСоздать карту",
                Collections.singletonList("&7Введите id и название через команду")));
        inv.setItem(last + 8, makeItem(Material.ARROW, "&7Назад", Collections.emptyList()));
        player.openInventory(inv);
    }

    private void openGroupCopies(Player player, List<GameMap> group) {
        GameMap sample = group.get(0);
        int size = Math.max(27, ((group.size() / 9) + 2) * 9);
        Inventory inv = Bukkit.createInventory(null, size, "§6Копии карты: " + sample.getName());
        for (int i = 0; i < group.size(); i++) {
            GameMap map = group.get(i);
            boolean inUse = plugin.getGameManager().getAllSessions().stream().anyMatch(s -> s.isActive() && s.getMap().getId().equals(map.getId()));
            List<String> lore = new ArrayList<>();
            lore.add("&7ID: &f" + map.getId());
            lore.add(inUse ? "&c⚔ Используется" : "&aСвободна");
            if (!map.getVariants().isEmpty()) lore.add("&7Вариантов: &b" + map.getVariants().size());
            lore.add("&eНажмите для настройки");
            Material mat = inUse ? Material.BLACK_STAINED_GLASS_PANE : Material.FILLED_MAP;
            inv.setItem(i, makeItem(mat, "&b" + map.getName() + " &7#" + (i + 1), lore));
        }
        inv.setItem(size - 1, makeItem(Material.ARROW, "&7Назад", Collections.emptyList()));
        player.openInventory(inv);
    }

    public void openMapEdit(Player player, GameMap map) {
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_MAP_PREFIX + map.getId());

        inv.setItem(10, makeItem(Material.NAME_TAG, "&eНазвание: &f" + map.getName(),
                Collections.singletonList("&aНажмите для изменения")));
        inv.setItem(11, makeItem(Material.STICK, "&bРазмер: &f" + map.getSize(),
                Collections.singletonList("&aНажмите для изменения")));
        inv.setItem(12, makeItem(Material.COMPARATOR, "&7Команд (легенда): &f" + map.getDeclaredTeams(),
                Arrays.asList("&aЛКМ: +1", "&cПКМ: -1")));
        inv.setItem(13, makeItem(Material.BEACON, "&aТочек (легенда): &f" + map.getDeclaredPoints(),
                Arrays.asList("&aЛКМ: +1", "&cПКМ: -1")));
        inv.setItem(14, makeItem(Material.ENDER_EYE, "&dСпавн спектаторов",
                Collections.singletonList("&aНажмите, чтобы установить на вашей позиции")));

        // Список команд
        int teamSlot = 27;
        for (GameTeam team : map.getTeamTemplates()) {
            inv.setItem(teamSlot++, makeItem(Material.LEATHER_CHESTPLATE,
                    team.getFormattedName(),
                    Arrays.asList("&7Цвет: &f" + team.getColor(),
                            "&7Спавн: &f" + (team.getSpawn() != null ? "Задан" : "Не задан"),
                            "&aНажмите для настройки")));
        }
        if (teamSlot < 36)
            inv.setItem(teamSlot, makeItem(Material.LIME_WOOL, "&aДобавить команду",
                    Collections.singletonList("&7Нажмите для создания новой команды")));

        // Список точек
        int pointSlot = 37;
        for (GameMap.MapCapturePoint cp : map.getCapturePointDefs()) {
            String locStr = cp.getCenter() != null
                    ? "&a" + cp.getCenter().getBlockX() + " " + cp.getCenter().getBlockY() + " " + cp.getCenter().getBlockZ()
                    : "&cНе задана";
            inv.setItem(pointSlot++, makeItem(Material.WHITE_STAINED_GLASS,
                    "&f" + cp.getName(),
                    Arrays.asList(
                            "&7Координаты: " + locStr,
                            "&aЛКМ: переместить на вашу позицию",
                            "&cПКМ: удалить")));
        }
        if (pointSlot < 45)
            inv.setItem(pointSlot, makeItem(Material.CYAN_WOOL, "&bДобавить точку захвата",
                    Arrays.asList("&7Встаньте на нужное место", "&aНажмите — точка создастся здесь")));

        // Варианты карты
        int varSlot = 19;
        inv.setItem(varSlot, makeItem(Material.BOOKSHELF, "&dВарианты карты &7(" + map.getVariants().size() + ")",
                Arrays.asList("&7Одинаковые карты, разные координаты спавнов",
                        "&aЛКМ: добавить вариант  &bПКМ: управление")));

        inv.setItem(49, makeItem(Material.RED_WOOL, "&cУдалить карту",
                Collections.singletonList("&4Нельзя удалить карту в использовании")));
        inv.setItem(45, makeItem(Material.ARROW, "&7Назад", Collections.emptyList()));

        player.openInventory(inv);
    }

    public void openTeamEdit(Player player, GameMap map, GameTeam team) {
        Inventory inv = Bukkit.createInventory(null, 27, TITLE_TEAM_PREFIX + map.getId() + ":" + team.getId());

        inv.setItem(10, makeItem(Material.NAME_TAG, "&eНазвание: &f" + team.getName(),
                Collections.singletonList("&aНажмите для изменения")));
        inv.setItem(11, makeItem(Material.LEATHER_CHESTPLATE, "&bЦвет: &f" + team.getColor(),
                Arrays.asList("&7Примеры: RED, BLUE, GREEN, YELLOW, CYAN, PURPLE, PINK, ORANGE",
                        "&aНажмите для изменения")));
        inv.setItem(12, makeItem(Material.BOOKSHELF, "&dШрифт: &f" + (team.getFontFormat().isEmpty() ? "Обычный" : team.getFontFormat()),
                Collections.singletonList("&aНажмите для изменения")));
        inv.setItem(13, makeItem(Material.COMPASS, "&aСпавн команды",
                Collections.singletonList("&aНажмите, чтобы установить на вашей позиции")));
        inv.setItem(22, makeItem(Material.RED_WOOL, "&cУдалить команду",
                Collections.emptyList()));
        inv.setItem(18, makeItem(Material.ARROW, "&7Назад", Collections.emptyList()));

        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = plainTitle(event);

        if (title.contains("Управление картами")) {
            event.setCancelled(true);
            handleListClick(player, event.getRawSlot());
            return;
        }
        if (title.contains("Карта: ")) {
            event.setCancelled(true);
            String mapId = title.substring(title.indexOf("Карта: ") + "Карта: ".length());
            GameMap map = plugin.getMapManager().getMap(mapId);
            if (map != null) handleMapEditClick(player, map, event.getRawSlot(), event.isRightClick());
            return;
        }
        if (title.contains("Копии карты: ")) {
            event.setCancelled(true);
            String copiesMapName = title.substring(title.indexOf("Копии карты: ") + "Копии карты: ".length());
            int slot = event.getRawSlot();
            int sz = event.getInventory().getSize();
            if (slot == sz - 1) { open(player); return; }
            // Найти группу по имени
            List<GameMap> group = groupMaps().values().stream()
                    .filter(g -> g.get(0).getName().equals(copiesMapName))
                    .findFirst().orElse(null);
            if (group == null || slot >= group.size()) return;
            openMapEdit(player, group.get(slot));
            return;
        }

        if (title.contains("Варианты: ")) {
            event.setCancelled(true);
            String varMapId = title.substring(title.indexOf("Варианты: ") + "Варианты: ".length());
            GameMap map = plugin.getMapManager().getMap(varMapId);
            if (map == null) return;
            int slot = event.getRawSlot();
            int size = event.getInventory().getSize();
            if (slot == size - 1) { openMapEdit(player, map); return; }
            if (slot < map.getVariants().size()) {
                GameMap.MapVariant variant = map.getVariants().get(slot);
                if (event.isRightClick()) {
                    // Удалить вариант
                    map.getVariants().remove(variant);
                    plugin.getMapManager().save();
                    openVariantList(player, map);
                } else {
                    openVariantEdit(player, map, variant);
                }
            }
            return;
        }

        if (title.contains("Вариант: ")) {
            event.setCancelled(true);
            String[] parts = title.substring(title.indexOf("Вариант: ") + "Вариант: ".length()).split(":", 2);
            if (parts.length != 2) return;
            GameMap map = plugin.getMapManager().getMap(parts[0]);
            if (map == null) return;
            GameMap.MapVariant variant = map.getVariant(parts[1]);
            if (variant == null) return;
            int slot = event.getRawSlot();
            switch (slot) {
                case 10 -> {
                    player.closeInventory();
                    MessageUtils.sendSystem(player, "&eВведите новое название варианта:");
                    ChatInputListener.waitForInput(player, input -> {
                        variant.setLabel(input.trim());
                        plugin.getMapManager().save();
                        openVariantEdit(player, map, variant);
                    });
                }
                case 11 -> {
                    variant.setSpectatorSpawn(player.getLocation().clone());
                    plugin.getMapManager().save();
                    MessageUtils.sendSystem(player, "&aСпавн спектаторов варианта установлен.");
                    openVariantEdit(player, map, variant);
                }
                case 18 -> openVariantList(player, map);
                default -> {
                    // Слоты команд: 13, 14, 15...
                    if (slot >= 13) {
                        int idx = slot - 13;
                        List<ru.capturegame.game.GameTeam> teams = map.getTeamTemplates();
                        if (idx < teams.size()) {
                            ru.capturegame.game.GameTeam team = teams.get(idx);
                            variant.setTeamSpawn(team.getId(), player.getLocation().clone());
                            plugin.getMapManager().save();
                            MessageUtils.sendSystem(player, "&aСпавн команды " + team.getFormattedName() + " &aустановлен.");
                            openVariantEdit(player, map, variant);
                        }
                    }
                }
            }
            return;
        }

        if (title.contains("Команда: ")) {
            String[] cparts = title.substring(title.indexOf("Команда: ") + "Команда: ".length()).split(":", 2);
            if (cparts.length == 2) {
                GameMap map = plugin.getMapManager().getMap(cparts[0]);
                if (map != null) {
                    GameTeam team = map.getTeamTemplates().stream()
                            .filter(t -> t.getId().equals(cparts[1])).findFirst().orElse(null);
                    if (team != null) handleTeamEditClick(player, map, team, event.getRawSlot());
                }
            }
        }
    }

    private void handleListClick(Player player, int slot) {
        java.util.Map<String, List<GameMap>> groups = groupMaps();
        List<List<GameMap>> groupList = new ArrayList<>(groups.values());
        Inventory inv = player.getOpenInventory().getTopInventory();
        int last = inv.getSize() - 9;
        if (slot == last) {
            player.closeInventory();
            MessageUtils.sendSystem(player, "&eВведите: &f/game map create <id> <название>");
            return;
        }
        if (slot == last + 8) { plugin.getMainGameGUI().open(player); return; }
        if (slot >= groupList.size()) return;
        List<GameMap> group = groupList.get(slot);
        if (group.size() == 1) {
            openMapEdit(player, group.get(0));
        } else {
            openGroupCopies(player, group);
        }
    }

    private void handleMapEditClick(Player player, GameMap map, int slot, boolean right) {
        switch (slot) {
            case 10 -> promptRename(player, map, null, "название карты", input -> {
                map.setName(input); plugin.getMapManager().save(); openMapEdit(player, map);
            });
            case 11 -> promptRename(player, map, null, "размер карты (пример: 200x200)", input -> {
                map.setSize(input); plugin.getMapManager().save(); openMapEdit(player, map);
            });
            case 12 -> {
                map.setDeclaredTeams(Math.max(1, map.getDeclaredTeams() + (right ? -1 : 1)));
                plugin.getMapManager().save(); openMapEdit(player, map);
            }
            case 13 -> {
                map.setDeclaredPoints(Math.max(0, map.getDeclaredPoints() + (right ? -1 : 1)));
                plugin.getMapManager().save(); openMapEdit(player, map);
            }
            case 14 -> {
                map.setSpectatorSpawn(player.getLocation().clone());
                plugin.getMapManager().save();
                MessageUtils.sendSystem(player, "&aСпавн спектаторов установлен на вашей позиции.");
                openMapEdit(player, map);
            }
            case 49 -> {
                boolean mapCurrentlyInUse = plugin.getGameManager().getAllSessions().stream().anyMatch(s -> s.isActive() && s.getMap().getId().equals(map.getId()));
                if (mapCurrentlyInUse) {
                    MessageUtils.sendSystem(player, "&cКарта используется — нельзя удалить!"); return;
                }
                plugin.getMapManager().removeMap(map.getId());
                MessageUtils.sendSystem(player, "&cКарта удалена.");
                open(player);
            }
            case 45 -> open(player);
            case 19 -> {
                if (right) {
                    // ПКМ — управление вариантами
                    openVariantList(player, map);
                } else {
                    // ЛКМ — добавить новый вариант
                    player.closeInventory();
                    MessageUtils.sendSystem(player, "&eВведите id нового варианта (напр. variant2):");
                    ChatInputListener.waitForInput(player, vid -> {
                        MessageUtils.sendSystem(player, "&eВведите описание варианта (напр. Копия 2):");
                        ChatInputListener.waitForInput(player, label -> {
                            map.addVariant(vid.trim(), label.trim());
                            plugin.getMapManager().save();
                            openMapEdit(player, map);
                        });
                    });
                }
            }
            default -> {
                // Команды: слоты 27-35
                if (slot >= 27 && slot < 36) {
                    List<GameTeam> teams = map.getTeamTemplates();
                    int idx = slot - 27;
                    if (idx < teams.size()) {
                        openTeamEdit(player, map, teams.get(idx));
                    } else if (idx == teams.size()) {
                        // Добавить команду
                        player.closeInventory();
                        MessageUtils.sendSystem(player, "&eВведите id новой команды:");
                        ChatInputListener.waitForInput(player, id -> {
                            MessageUtils.sendSystem(player, "&eВведите название команды:");
                            ChatInputListener.waitForInput(player, name -> {
                                GameTeam team = new GameTeam(id, name, "WHITE");
                                map.getTeamTemplates().add(team);
                                plugin.getMapManager().save();
                                openMapEdit(player, map);
                            });
                        });
                    }
                }
                // Точки захвата: слоты 37-44
                if (slot >= 37 && slot < 45) {
                    List<GameMap.MapCapturePoint> points = map.getCapturePointDefs();
                    int idx = slot - 37;
                    if (idx < points.size()) {
                        GameMap.MapCapturePoint cp = points.get(idx);
                        if (right) {
                            // ПКМ — удалить точку
                            points.remove(idx);
                            plugin.getMapManager().save();
                            MessageUtils.sendSystem(player, "&cТочка &e" + cp.getName() + " &cудалена.");
                            openMapEdit(player, map);
                        } else {
                            // ЛКМ — переместить на текущую позицию
                            cp.setCenter(player.getLocation().clone());
                            plugin.getMapManager().save();
                            MessageUtils.sendSystem(player, "&aТочка &e" + cp.getName() + " &aперемещена на вашу позицию.");
                            openMapEdit(player, map);
                        }
                    } else if (idx == points.size()) {
                        // Создать новую точку прямо на текущей позиции
                        player.closeInventory();
                        MessageUtils.sendSystem(player, "&eВведите название для новой точки захвата:");
                        ChatInputListener.waitForInput(player, name -> {
                            String autoId = "point" + (map.getCapturePointDefs().size() + 1);
                            GameMap.MapCapturePoint cp = new GameMap.MapCapturePoint(autoId, name.trim(), player.getLocation().clone());
                            map.getCapturePointDefs().add(cp);
                            plugin.getMapManager().save();
                            MessageUtils.sendSystem(player, "&aТочка &e" + name.trim() + " &aсоздана на вашей позиции.");
                            openMapEdit(player, map);
                        });
                    }
                }
            }
        }
    }

    private void handleTeamEditClick(Player player, GameMap map, GameTeam team, int slot) {
        switch (slot) {
            case 10 -> promptRename(player, map, team, "название команды", input -> {
                team.setName(input); plugin.getMapManager().save(); openTeamEdit(player, map, team);
            });
            case 11 -> {
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите цвет (RED, BLUE, GREEN, YELLOW, CYAN, PURPLE, PINK, ORANGE, WHITE и т.д.):");
                ChatInputListener.waitForInput(player, input -> {
                    team.setColor(input.toUpperCase()); plugin.getMapManager().save(); openTeamEdit(player, map, team);
                });
            }
            case 12 -> {
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите код шрифта (&l, &o и т.д.) или оставьте пустым:");
                ChatInputListener.waitForInput(player, input -> {
                    team.setFontFormat(input.trim()); plugin.getMapManager().save(); openTeamEdit(player, map, team);
                });
            }
            case 13 -> {
                team.setSpawn(player.getLocation().clone());
                plugin.getMapManager().save();
                MessageUtils.sendSystem(player, "&aСпавн команды &f" + team.getName() + " &aустановлен.");
                openTeamEdit(player, map, team);
            }
            case 22 -> {
                map.getTeamTemplates().remove(team);
                plugin.getMapManager().save();
                MessageUtils.sendSystem(player, "&cКоманда удалена.");
                openMapEdit(player, map);
            }
            case 18 -> openMapEdit(player, map);
        }
    }

    private void promptRename(Player player, GameMap map, GameTeam team, String what, java.util.function.Consumer<String> callback) {
        player.closeInventory();
        MessageUtils.sendSystem(player, "&eВведите " + what + ":");
        ChatInputListener.waitForInput(player, raw -> {
            String sanitized = ChatInputListener.sanitize(raw, player);
            callback.accept(sanitized);
        });
    }


    public void openVariantList(Player player, GameMap map) {
        List<GameMap.MapVariant> variants = map.getVariants();
        int size = Math.max(27, ((variants.size() / 9) + 2) * 9);
        Inventory inv = Bukkit.createInventory(null, size, "§6Варианты: " + map.getId());
        for (int i = 0; i < variants.size(); i++) {
            GameMap.MapVariant v = variants.get(i);
            List<String> lore = new ArrayList<>();
            lore.add("&7" + v.getLabel());
            lore.add("&7Спеков спавн: " + (v.getSpectatorSpawn() != null ? "&aЗадан" : "&cНет"));
            for (ru.capturegame.game.GameTeam t : map.getTeamTemplates()) {
                Location loc = v.getTeamSpawn(t.getId());
                lore.add("  " + t.getFormattedName() + ": " + (loc != null ? "&aЗадан" : "&7От шаблона"));
            }
            lore.add("&aЛКМ: настроить  &cПКМ: удалить");
            inv.setItem(i, makeItem(Material.MAP, "&e" + v.getLabel(), lore));
        }
        int last = size - 9;
        inv.setItem(last + 8, makeItem(Material.ARROW, "&7Назад", Collections.emptyList()));
        player.openInventory(inv);
    }

    public void openVariantEdit(Player player, GameMap map, GameMap.MapVariant variant) {
        Inventory inv = Bukkit.createInventory(null, 27, "§6Вариант: " + map.getId() + ":" + variant.getVariantId());
        inv.setItem(10, makeItem(Material.NAME_TAG, "&eНазвание: &f" + variant.getLabel(),
                Collections.singletonList("&aНажмите для изменения")));
        inv.setItem(11, makeItem(Material.ENDER_EYE, "&dСпавн спектаторов",
                Collections.singletonList("&aНажмите, чтобы установить на вашей позиции")));
        int tSlot = 13;
        for (ru.capturegame.game.GameTeam t : map.getTeamTemplates()) {
            Location loc = variant.getTeamSpawn(t.getId());
            inv.setItem(tSlot++, makeItem(Material.LEATHER_CHESTPLATE,
                    t.getFormattedName() + " &7спавн",
                    Arrays.asList(loc != null ? "&aЗадан" : "&7Нет — от шаблона",
                            "&aНажмите, чтобы установить на вашей позиции")));
        }
        inv.setItem(18, makeItem(Material.ARROW, "&7Назад", Collections.emptyList()));
        player.openInventory(inv);
    }

    private String plainTitle(InventoryClickEvent e) {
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
