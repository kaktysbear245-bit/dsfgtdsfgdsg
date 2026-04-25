package ru.capturegame.gui;

import org.bukkit.Bukkit;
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
import ru.capturegame.kit.Kit;
import ru.capturegame.utils.MessageUtils;

import java.util.*;

/**
 * GUI редактора китов.
 *
 * Список китов → создать/удалить.
 * Редактор кита: показывает 4×9 сетку (36 слотов инвентаря + 4 брони + оффхенд).
 * Игрок просто кладёт/берёт предметы — при закрытии сохраняется.
 */
public class KitEditorGUI implements Listener {

    private static final String TITLE_LIST   = "§6Киты";
    private static final String TITLE_EDIT   = "§6Кит: ";

    private final CapturePlugin plugin;
    // uuid -> kitId — кто сейчас редактирует
    private final Map<UUID, String> editing = new HashMap<>();

    public KitEditorGUI(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    // =================== Список китов ===================

    public void openList(Player player) {
        List<Kit> all = new ArrayList<>(plugin.getKitManager().getAllKits());
        int size = Math.max(27, ((all.size() / 9) + 2) * 9);
        Inventory inv = Bukkit.createInventory(null, size, TITLE_LIST);

        for (int i = 0; i < all.size(); i++) {
            Kit kit = all.get(i);
            boolean inCustom = plugin.getPluginConfig2().getCustomLobbyKits().contains(kit.getId());
            List<String> lore = Arrays.asList(
                    "&7Предметов: &f" + kit.getItems().size(),
                    inCustom ? "&aДоступен в CustomLobby ✔" : "&7Недоступен в CustomLobby ✘",
                    "&aЛКМ: редактировать",
                    "&cПКМ: удалить",
                    "&eShift+ПКМ: " + (inCustom ? "&cубрать из" : "&aдобавить в") + " &eCustomLobby"
            );
            inv.setItem(i, makeItem(resolveIcon(kit.getIconMaterial()),
                    "&e" + kit.getDisplayName() + " &7(" + kit.getId() + ")", lore));
        }
        int last = size - 9;
        inv.setItem(last, makeItem(Material.LIME_WOOL, "&aСоздать кит",
                Collections.singletonList("&7Нажмите для создания")));
        inv.setItem(last + 8, makeItem(Material.ARROW, "&7Назад", Collections.emptyList()));
        player.openInventory(inv);
    }

    // =================== Редактор кита ===================

    /**
     * Открывает редактор: 54-слотный инвентарь.
     * Слоты 0-44: предметы инвентаря (0-8 хотбар, 9-35 основной -> mapped to 0-44 display)
     * Слот 45-48: броня (ботинки, штаны, нагрудник, шлем)
     * Слот 49: оффхенд
     * Слоты 50-52: пустые
     * Слот 53: кнопка "Готово"
     */
    public void openEditor(Player player, Kit kit) {
        editing.put(player.getUniqueId(), kit.getId());
        Inventory inv = Bukkit.createInventory(null, 54, TITLE_EDIT + kit.getId());

        // Раскладываем предметы кита по слотам GUI
        for (Map.Entry<Integer, Kit.KitItem> entry : kit.getItems().entrySet()) {
            int kitSlot = entry.getKey(); // 0-35 инвентарь, 36-40 броня/оффхенд
            int guiSlot = kitSlotToGuiSlot(kitSlot);
            if (guiSlot >= 0 && guiSlot < 50) {
                inv.setItem(guiSlot, entry.getValue().toItemStack());
            }
        }

        // Подписи для брони и оффхенда
        inv.setItem(45, inv.getItem(45) != null ? inv.getItem(45) :
                makeItem(Material.LEATHER_BOOTS,    "&8[Ботинки]",    Collections.singletonList("&7Слот брони")));
        inv.setItem(46, inv.getItem(46) != null ? inv.getItem(46) :
                makeItem(Material.LEATHER_LEGGINGS, "&8[Штаны]",      Collections.singletonList("&7Слот брони")));
        inv.setItem(47, inv.getItem(47) != null ? inv.getItem(47) :
                makeItem(Material.LEATHER_CHESTPLATE, "&8[Нагрудник]",Collections.singletonList("&7Слот брони")));
        inv.setItem(48, inv.getItem(48) != null ? inv.getItem(48) :
                makeItem(Material.LEATHER_HELMET,   "&8[Шлем]",       Collections.singletonList("&7Слот брони")));
        inv.setItem(49, inv.getItem(49) != null ? inv.getItem(49) :
                makeItem(Material.SHIELD,           "&8[Оффхенд]",    Collections.singletonList("&7Слот оффхенда")));

        inv.setItem(53, makeItem(Material.LIME_DYE, "&aСохранить и закрыть",
                Collections.singletonList("&7Нажмите чтобы сохранить кит")));

        // Слот 50 — текущая иконка кита (нажать чтобы сменить)
        Material currentIcon = resolveIcon(kit.getIconMaterial());
        inv.setItem(50, makeItem(currentIcon, "&dИконка кита",
                Arrays.asList(
                        "&7Текущая: &f" + kit.getIconMaterial(),
                        "&eНажмите чтобы сменить",
                        "&7Введите название материала в чат"
                )));

        player.openInventory(inv);
    }

    // kitSlot (0-40) -> guiSlot (0-53)
    private int kitSlotToGuiSlot(int kitSlot) {
        if (kitSlot >= 0 && kitSlot <= 35) return kitSlot; // инвентарь напрямую
        if (kitSlot == 36) return 45; // ботинки
        if (kitSlot == 37) return 46; // штаны
        if (kitSlot == 38) return 47; // нагрудник
        if (kitSlot == 39) return 48; // шлем
        if (kitSlot == 40) return 49; // оффхенд
        return -1;
    }

    private int guiSlotToKitSlot(int guiSlot) {
        if (guiSlot >= 0 && guiSlot <= 44) return guiSlot;
        if (guiSlot == 45) return 36;
        if (guiSlot == 46) return 37;
        if (guiSlot == 47) return 38;
        if (guiSlot == 48) return 39;
        if (guiSlot == 49) return 40;
        return -1;
    }

    // =================== Сохранение кита из GUI ===================

    private void saveKitFromInventory(Player player, Inventory inv, Kit kit) {
        kit.getItems().clear();
        for (int guiSlot = 0; guiSlot <= 49; guiSlot++) {
            ItemStack item = inv.getItem(guiSlot);
            if (item == null || item.getType() == Material.AIR
                    || item.getType() == Material.BLACK_STAINED_GLASS_PANE) continue;
            // Пропускаем плейсхолдеры брони (leather items с названием [Слот])
            if (isArmorPlaceholder(item)) continue;
            int kitSlot = guiSlotToKitSlot(guiSlot);
            if (kitSlot >= 0) {
                kit.setItem(kitSlot, item.clone());
            }
        }
        plugin.getKitManager().save();
        MessageUtils.sendSystem(player, "&aКит &e" + kit.getDisplayName() + " &aсохранён! Предметов: &f" + kit.getItems().size());
    }

    private boolean isArmorPlaceholder(ItemStack item) {
        if (item.getItemMeta() == null) return false;
        if (!item.getItemMeta().hasDisplayName()) return false;
        String name = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                .plainText().serialize(item.getItemMeta().displayName());
        return name.startsWith("[") && name.endsWith("]");
    }

    // =================== Обработка событий ===================

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = plain(event);

        if (title.contains("Киты")) {
            event.setCancelled(true);
            List<Kit> all = new ArrayList<>(plugin.getKitManager().getAllKits());
            int slot = event.getRawSlot();
            int size = event.getInventory().getSize();

            if (slot == size - 9) {
                // Создать кит
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите id нового кита (без пробелов):");
                ChatInputListener.waitForInput(player, id -> {
                    if (plugin.getKitManager().getKit(id.trim()) != null) {
                        MessageUtils.sendSystem(player, "&cКит с таким id уже существует!");
                        openList(player);
                        return;
                    }
                    MessageUtils.sendSystem(player, "&eВведите название кита:");
                    ChatInputListener.waitForInput(player, name -> {
                        Kit kit = plugin.getKitManager().createKit(id.trim(), name.trim());
                        MessageUtils.sendSystem(player, "&aКит &e" + name.trim() + " &aсоздан! Откройте редактор чтобы добавить предметы.");
                        openEditor(player, kit);
                    });
                });
                return;
            }
            if (slot == size - 1) {
                plugin.getMainGameGUI().open(player);
                return;
            }
            if (slot < all.size()) {
                Kit kit = all.get(slot);
                if (event.isShiftClick() && event.isRightClick()) {
                    // Shift+ПКМ — переключить доступность кита в CustomLobby
                    List<String> allowed = plugin.getPluginConfig2().getCustomLobbyKits();
                    if (allowed.contains(kit.getId())) {
                        allowed.remove(kit.getId());
                        MessageUtils.sendSystem(player, "&cКит &e" + kit.getDisplayName() + " &cубран из CustomLobby.");
                    } else {
                        allowed.add(kit.getId());
                        MessageUtils.sendSystem(player, "&aКит &e" + kit.getDisplayName() + " &aдобавлен в CustomLobby.");
                    }
                    plugin.getPluginConfig2().save();
                    openList(player);
                } else if (event.isRightClick()) {
                    plugin.getKitManager().removeKit(kit.getId());
                    MessageUtils.sendSystem(player, "&cКит &e" + kit.getDisplayName() + " &cудалён.");
                    openList(player);
                } else {
                    openEditor(player, kit);
                }
            }
            return;
        }

        if (title.contains("Кит: ")) {
            // В редакторе разрешаем свободно класть/брать предметы
            // Только слот 53 (сохранить) и слот 50 (иконка) — обрабатываем отдельно
            if (event.getRawSlot() == 53) {
                event.setCancelled(true);
                String kitId = editing.get(player.getUniqueId());
                if (kitId == null) return;
                Kit kit = plugin.getKitManager().getKit(kitId);
                if (kit == null) return;
                saveKitFromInventory(player, event.getInventory(), kit);
                editing.remove(player.getUniqueId());
                player.closeInventory();
                openList(player);
            } else if (event.getRawSlot() == 50) {
                // Смена иконки
                event.setCancelled(true);
                String kitId = editing.get(player.getUniqueId());
                if (kitId == null) return;
                Kit kit = plugin.getKitManager().getKit(kitId);
                if (kit == null) return;
                // Сначала сохраняем текущее состояние инвентаря
                saveKitFromInventory(player, event.getInventory(), kit);
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите название материала для иконки кита &f" + kit.getDisplayName() + "&e:");
                MessageUtils.sendSystem(player, "&7Например: &fDIAMOND_SWORD&7, &fBOW&7, &fGOLDEN_APPLE");
                ChatInputListener.waitForInput(player, input -> {
                    String matName = input.trim().toUpperCase();
                    Material mat = null;
                    try { mat = Material.valueOf(matName); } catch (IllegalArgumentException ignored) {}
                    if (mat == null || mat == Material.AIR) {
                        MessageUtils.sendSystem(player, "&cМатериал &f" + input.trim() + " &cне найден. Иконка не изменена.");
                    } else {
                        kit.setIconMaterial(matName);
                        plugin.getKitManager().save();
                        MessageUtils.sendSystem(player, "&aИконка кита &e" + kit.getDisplayName() + " &aизменена на &f" + matName + "&a.");
                    }
                    openEditor(player, kit);
                });
            }
            // Остальные клики — не отменяем, игрок свободно редактирует
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        String title = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                .plainText().serialize(event.getView().title());
        if (!title.startsWith("Кит: ")) return;
        if (!editing.containsKey(player.getUniqueId())) return;

        // Автосохранение при закрытии (не через кнопку)
        String kitId = editing.remove(player.getUniqueId());
        Kit kit = plugin.getKitManager().getKit(kitId);
        if (kit == null) return;
        saveKitFromInventory(player, event.getInventory(), kit);
    }

    private Material resolveIcon(String iconMaterial) {
        if (iconMaterial == null) return Material.CHEST;
        try {
            Material m = Material.valueOf(iconMaterial.toUpperCase());
            return m == Material.AIR ? Material.CHEST : m;
        } catch (IllegalArgumentException e) {
            return Material.CHEST;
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
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES,
                org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }
}
