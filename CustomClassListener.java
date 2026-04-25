package ru.capturegame.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import ru.capturegame.CapturePlugin;
import ru.capturegame.customclass.CustomClass;
import ru.capturegame.kit.Kit;
import ru.capturegame.utils.MessageUtils;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Редактор раскладок.
 *
 * Раскладка = порядок предметов в слотах 0-35 (хотбар 0-8 + инвентарь 9-35).
 * Броня (36-39) и оффхенд (40) раскладкой НЕ затрагиваются — выдаются через kit.apply().
 *
 * Редактор показывает РЕАЛЬНЫЙ инвентарь-сетку:
 *   Строка 1 GUI (слоты 10-18) = kit слоты 0-8   (хотбар)
 *   Строка 2 GUI (слоты 19-27) = kit слоты 9-17  (инвентарь, ряд 1)
 *   Строка 3 GUI (слоты 28-36) = kit слоты 18-26 (инвентарь, ряд 2)
 *   Строка 4 GUI (слоты 37-45) = kit слоты 27-35 (инвентарь, ряд 3)
 * Итого 4 ряда × 9 = 36 слотов — полный хотбар + инвентарь.
 *
 * GUI размер = 54 слота:
 *   Строка 0 (0-8)   — заголовок
 *   Строки 1-4 (9-44) — зона редактирования (9 слотов в ряд, без рамок)
 *   Строка 5 (45-53) — кнопки
 */
public class LayoutEditorGUI implements Listener {

    private static final String T_SELECT  = "§5§l✦ Редактор раскладок";
    private static final String T_KITS    = "§5§l✦ Обычные киты — раскладки";
    private static final String T_CLASSES = "§5§l✦ Классовые — раскладки";
    private static final String T_EDITOR  = "§5§l✦ Редактор раскладки";

    private static final String P_SELECT  = "✦ Редактор раскладок";
    private static final String P_KITS    = "✦ Обычные киты — раскладки";
    private static final String P_CLASSES = "✦ Классовые — раскладки";
    private static final String P_EDITOR  = "✦ Редактор раскладки";

    private static final Material BG     = Material.BLACK_STAINED_GLASS_PANE;
    private static final Material BORDER = Material.PURPLE_STAINED_GLASS_PANE;

    private final CapturePlugin plugin;
    private final File           layoutsFile;

    private final Map<UUID, String>  playerTab     = new HashMap<>();
    private final Map<UUID, String>  playerEditing = new HashMap<>();
    private final Set<UUID>          justReset     = new HashSet<>();

    // "kitId" или "class:ClassName" -> ItemStack[36]  (слоты 0-35)
    private final Map<String, ItemStack[]> layouts = new HashMap<>();

    public LayoutEditorGUI(CapturePlugin plugin) {
        this.plugin = plugin;
        this.layoutsFile = new File(plugin.getDataFolder(), "layouts.yml");
        loadFromFile();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // ПЕРСИСТЕНТНОСТЬ
    // ═══════════════════════════════════════════════════════════════════════

    public void loadFromFile() {
        if (!layoutsFile.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(layoutsFile);
        var sec = cfg.getConfigurationSection("layouts");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            var slotSec = sec.getConfigurationSection(key);
            if (slotSec == null) continue;
            ItemStack[] arr = new ItemStack[36];
            for (String slotStr : slotSec.getKeys(false)) {
                try {
                    int slot = Integer.parseInt(slotStr);
                    if (slot < 0 || slot >= 36) continue;
                    Object raw = slotSec.get(slotStr);
                    if (raw instanceof ItemStack is) arr[slot] = is;
                } catch (Exception ignored) {}
            }
            layouts.put(key, arr);
        }
        plugin.getLogger().info("[LayoutEditor] Загружено раскладок: " + layouts.size());
    }

    public void saveToFile() {
        FileConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<String, ItemStack[]> e : layouts.entrySet()) {
            // Безопасный ключ для YAML (заменяем ':' на '_')
            String yamlKey = "layouts." + e.getKey().replace(":", "__");
            ItemStack[] arr = e.getValue();
            for (int i = 0; i < arr.length; i++) {
                if (arr[i] != null && arr[i].getType() != Material.AIR)
                    cfg.set(yamlKey + "." + i, arr[i]);
            }
        }
        try {
            cfg.save(layoutsFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("[LayoutEditor] Ошибка сохранения: " + ex.getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // УРОВЕНЬ 0 — Выбор типа
    // ═══════════════════════════════════════════════════════════════════════

    public void open(Player p) { openTypeSelect(p); }

    private void openTypeSelect(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, T_SELECT);
        fill(inv, 27, BG);
        for (int i : new int[]{0,1,2,3,4,5,6,7,8,18,19,20,21,22,23,24,25,26,9,17})
            inv.setItem(i, pane(BORDER));

        inv.setItem(4, btn(Material.NETHER_STAR, "&d&l✦ Редактор раскладок",
                "&7Выбери тип набора"));
        inv.setItem(11, btn(Material.DIAMOND_SWORD, "&f&l⚔ Обычные киты",
                "&7Всего: &e" + plugin.getKitManager().getAllKits().size() + "\n&a▶ ЛКМ — открыть"));
        inv.setItem(15, btn(Material.LIGHTNING_ROD, "&d&l⚡ Классовые",
                "&7Всего: &e" + CustomClass.ClassType.values().length + "\n&a▶ ЛКМ — открыть"));
        inv.setItem(22, btn(Material.BARRIER, "&c&l✖ Закрыть", ""));
        p.openInventory(inv);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // УРОВЕНЬ 1 — Список китов/классов
    // ═══════════════════════════════════════════════════════════════════════

    private void openList(Player p) {
        String tab = playerTab.getOrDefault(p.getUniqueId(), "kits");
        boolean isKits = tab.equals("kits");
        Inventory inv = Bukkit.createInventory(null, 54, isKits ? T_KITS : T_CLASSES);

        fill(inv, 54, BG);
        for (int i = 0; i < 9; i++)  inv.setItem(i, pane(BORDER));
        for (int i = 45; i < 54; i++) inv.setItem(i, pane(BORDER));
        for (int r = 1; r <= 4; r++) {
            inv.setItem(r*9,     pane(BORDER));
            inv.setItem(r*9 + 8, pane(BORDER));
        }

        inv.setItem(4, btn(Material.NETHER_STAR,
                isKits ? "&f&l⚔ Обычные киты" : "&d&l⚡ Классовые", "&7Кликни по кнопке"));
        inv.setItem(45, btn(Material.ARROW, "&7◄ Назад", "&7К выбору типа"));
        inv.setItem(49, btn(Material.BARRIER, "&c&l✖ Закрыть", ""));

        if (isKits) {
            int slot = 10;
            for (Kit kit : plugin.getKitManager().getAllKits()) {
                slot = nextContentSlot(slot, 44);
                if (slot < 0) break;
                boolean has = layouts.containsKey(kit.getId());
                inv.setItem(slot, makeKitIcon(getKitIconMaterial(kit),
                        kit.getDisplayName(), kit.getId(), has ? "&a● Своя раскладка" : "&7○ Стандартная"));
                slot++;
            }
        } else {
            int slot = 10;
            for (CustomClass.ClassType type : CustomClass.ClassType.values()) {
                slot = nextContentSlot(slot, 44);
                if (slot < 0) break;
                CustomClass cls = plugin.getCustomClassManager().getClass(type);
                boolean has = layouts.containsKey("class:" + type.name());
                inv.setItem(slot, makeKitIcon(getClassIcon(type),
                        cls.getDisplayName(), type.name(), has ? "&a● Своя раскладка" : "&7○ Стандартная"));
                slot++;
            }
        }
        p.openInventory(inv);
    }

    private int nextContentSlot(int from, int max) {
        int s = from;
        while (s <= max) {
            int col = s % 9, row = s / 9;
            if (row >= 1 && row <= 4 && col >= 1 && col <= 7) return s;
            s++;
        }
        return -1;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // УРОВЕНЬ 2 — Редактор (9 слотов в ряд, без боковых рамок в зоне)
    // ═══════════════════════════════════════════════════════════════════════

    private void openEditor(Player p, String entityId, boolean isClass) {
        playerEditing.put(p.getUniqueId(), isClass ? "class:" + entityId : entityId);

        Inventory inv = Bukkit.createInventory(null, 54, T_EDITOR);

        // Заголовок (строка 0)
        fill(inv, 9, BG);
        for (int i = 0; i < 9; i++) inv.setItem(i, pane(BORDER));
        String label = getLabel(entityId, isClass);
        inv.setItem(4, btn(Material.NETHER_STAR, "&d&l✦ " + label,
                "&7Строки 1-4 = полный инвентарь (9×4)\n&8Ряд 1 = хотбар 0-8, ряды 2-4 = инвентарь\n&8Броня выдаётся автоматически"));

        // Зона редактирования: строки 1-4 (слоты 9-44) — все 36 слотов открыты
        for (int i = 9; i <= 44; i++) inv.setItem(i, null);

        // Нижняя панель (строка 5)
        for (int i = 45; i < 54; i++) inv.setItem(i, pane(BORDER));
        inv.setItem(46, btn(Material.ORANGE_DYE, "&6&l↺ Сбросить",
                "&7Вернуть стандартную раскладку\n&cСохранённая удалится"));
        inv.setItem(49, btn(Material.ARROW, "&7◄ Назад", "&7Вернуться к списку"));
        inv.setItem(52, btn(Material.LIME_DYE, "&a&l✔ Сохранить",
                "&7Сохранить расположение предметов\n&eShift+ЛКМ = сохранить и выйти"));

        // Загружаем предметы
        String key = isClass ? "class:" + entityId : entityId;
        ItemStack[] saved = layouts.get(key);
        if (saved != null) {
            // kit slot i → gui slot 9+i
            for (int i = 0; i < Math.min(saved.length, 36); i++) {
                if (saved[i] != null) inv.setItem(9 + i, saved[i].clone());
            }
        } else {
            if (isClass) {
                CustomClass cls = plugin.getCustomClassManager()
                        .getClass(CustomClass.ClassType.valueOf(entityId));
                if (cls != null && cls.getClassKit() != null)
                    loadKitItemsToEditor(inv, cls.getClassKit());
            } else {
                Kit kit = plugin.getKitManager().getKit(entityId);
                if (kit != null) loadKitItemsToEditor(inv, kit);
            }
        }
        p.openInventory(inv);
    }

    /** kit slot → GUI slot: просто +9 */
    private void loadKitItemsToEditor(Inventory inv, Kit kit) {
        for (Map.Entry<Integer, Kit.KitItem> e : kit.getItems().entrySet()) {
            int kitSlot = e.getKey();
            if (kitSlot < 0 || kitSlot >= 36) continue; // броню не показываем
            ItemStack is = e.getValue().toItemStack();
            if (is != null && is.getType() != Material.AIR)
                inv.setItem(9 + kitSlot, is);
        }
    }

    // ── Сохранение из редактора ────────────────────────────────────────────

    private boolean saveFromEditor(Player p, Inventory inv, String entityId, boolean isClass) {
        ItemStack[] content = new ItemStack[36];
        boolean hasItems = false;
        for (int i = 0; i < 36; i++) {
            ItemStack item = inv.getItem(9 + i); // gui slot 9-44 → kit slot 0-35
            if (item != null && item.getType() != Material.AIR
                    && item.getType() != BG && item.getType() != BORDER) {
                content[i] = item.clone();
                hasItems = true;
            }
        }
        if (!hasItems) return false;
        String key = isClass ? "class:" + entityId : entityId;
        layouts.put(key, content);
        saveToFile();
        return true;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // ОБРАБОТКА КЛИКОВ
    // ═══════════════════════════════════════════════════════════════════════

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = false)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        UUID uuid = p.getUniqueId();
        String title = plain(event.getView().title());

        // ── ВЫБОР ТИПА ───────────────────────────────────────────────────
        if (title.equals(P_SELECT)) {
            event.setCancelled(true);
            if (event.getRawSlot() >= 27) return;
            switch (event.getRawSlot()) {
                case 11 -> { playerTab.put(uuid, "kits");    p.closeInventory(); openList(p); }
                case 15 -> { playerTab.put(uuid, "classes"); p.closeInventory(); openList(p); }
                case 22 -> p.closeInventory();
            }
            return;
        }

        // ── СПИСОК ───────────────────────────────────────────────────────
        if (title.equals(P_KITS) || title.equals(P_CLASSES)) {
            event.setCancelled(true);
            if (event.getRawSlot() >= 54) return;
            boolean isKits = title.equals(P_KITS);
            int slot = event.getRawSlot();
            if (slot == 45) { playerTab.remove(uuid); p.closeInventory(); openTypeSelect(p); return; }
            if (slot == 49) { p.closeInventory(); return; }
            int col = slot % 9, row = slot / 9;
            if (row < 1 || row > 4 || col < 1 || col > 7) return;
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType() == Material.AIR
                    || clicked.getType() == BG || clicked.getType() == BORDER) return;
            String entityId = findEntityIdBySlot(slot, isKits);
            if (entityId == null) return;
            if (event.isRightClick()) {
                layouts.remove(isKits ? entityId : "class:" + entityId);
                saveToFile();
                MessageUtils.sendSystem(p, "&aРаскладка &f" + entityId + " &aсброшена.");
                p.closeInventory(); openList(p);
            } else {
                p.closeInventory(); openEditor(p, entityId, !isKits);
            }
            return;
        }

        // ── РЕДАКТОР ─────────────────────────────────────────────────────
        if (title.equals(P_EDITOR)) {
            int slot = event.getRawSlot();

            // Заголовок (0-8) — блок
            if (slot < 9) { event.setCancelled(true); return; }

            // Зона редактирования (9-44) — разрешаем перемещать внутри GUI,
            // но запрещаем Q (дроп на землю) и шифт-клик (перенос в инвентарь игрока)
            if (slot >= 9 && slot < 45) {
                InventoryAction action = event.getAction();
                if (action == InventoryAction.DROP_ONE_SLOT
                        || action == InventoryAction.DROP_ALL_SLOT
                        || action == InventoryAction.MOVE_TO_OTHER_INVENTORY
                        || action == InventoryAction.COLLECT_TO_CURSOR) {
                    event.setCancelled(true);
                }
                return;
            }

            // Инвентарь игрока (54+) — полный блок любых действий
            if (slot >= 54) {
                event.setCancelled(true);
                return;
            }

            // Нижняя панель (45-53) — блок + кнопки
            event.setCancelled(true);
            String editing = playerEditing.get(uuid);
            if (editing == null) return;
            boolean isClass = editing.startsWith("class:");
            String entityId = isClass ? editing.substring(6) : editing;

            switch (slot) {
                case 46 -> {
                    layouts.remove(isClass ? "class:" + entityId : entityId);
                    saveToFile();
                    justReset.add(uuid);
                    MessageUtils.sendSystem(p, "&aРаскладка сброшена до стандартной.");
                    p.closeInventory();
                    openEditor(p, entityId, isClass);
                }
                case 49 -> {
                    saveFromEditor(p, event.getView().getTopInventory(), entityId, isClass);
                    playerEditing.remove(uuid);
                    p.closeInventory();
                    openList(p);
                }
                case 52 -> {
                    boolean saved = saveFromEditor(p, event.getView().getTopInventory(), entityId, isClass);
                    MessageUtils.sendSystem(p, saved ? "&a✔ Раскладка сохранена!" : "&cНет предметов — не сохранено.");
                    if (event.isShiftClick()) {
                        playerEditing.remove(uuid);
                        p.closeInventory();
                        openList(p);
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player p)) return;
        if (!plain(event.getView().title()).equals(P_EDITOR)) return;

        // Если игрок закрыл GUI с предметом на курсоре — вернуть его в GUI-слоты,
        // чтобы он не осел в инвентаре игрока.
        ItemStack cursor = p.getItemOnCursor();
        if (cursor != null && cursor.getType() != org.bukkit.Material.AIR) {
            p.setItemOnCursor(null);
            Inventory top = event.getInventory();
            // Ищем первый свободный слот в зоне редактирования (GUI слоты 9-44)
            boolean placed = false;
            for (int i = 9; i < 45; i++) {
                ItemStack existing = top.getItem(i);
                if (existing == null || existing.getType() == org.bukkit.Material.AIR) {
                    top.setItem(i, cursor);
                    placed = true;
                    break;
                }
            }
            // Если места нет — предмет просто исчезает (не дропаем на землю)
            if (!placed) {
                // предмет уничтожается: курсор уже очищен выше
            }
        }

        String editing = playerEditing.remove(p.getUniqueId());
        if (editing == null) return;
        if (justReset.remove(p.getUniqueId())) return;
        boolean isClass = editing.startsWith("class:");
        String entityId = isClass ? editing.substring(6) : editing;
        saveFromEditor(p, event.getInventory(), entityId, isClass);
    }

    /**
     * Запрещаем выбрасывать предметы пока открыт редактор раскладки.
     * Предмет остаётся на своём месте — возвращаем через runTaskLater.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onDropInEditor(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!playerEditing.containsKey(p.getUniqueId())) return;
        // Открыт редактор — запрещаем выбросить
        event.setCancelled(true);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // ПРИМЕНЕНИЕ РАСКЛАДКИ
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Вызывается ПОСЛЕ kit.apply(player).
     * Броня (36-39) и оффхенд (40) — НЕ трогаем.
     * Переставляем только слоты 0-35.
     */
    public void applyKitLayout(Player p, String kitId) {
        ItemStack[] layout = layouts.get(kitId);
        if (layout != null) applyLayout(p, layout);
    }

    public void applyClassLayout(Player p, CustomClass.ClassType type) {
        ItemStack[] layout = layouts.get("class:" + type.name());
        if (layout != null) applyLayout(p, layout);
    }

    private void applyLayout(Player p, ItemStack[] layout) {
        // Собираем пул предметов из слотов 0-35 по материалу
        Map<Material, Deque<ItemStack>> pool = new LinkedHashMap<>();
        for (int i = 0; i < 36; i++) {
            ItemStack it = p.getInventory().getItem(i);
            if (it != null && it.getType() != Material.AIR)
                pool.computeIfAbsent(it.getType(), k -> new ArrayDeque<>()).add(it.clone());
        }
        // Очищаем только слоты 0-35
        for (int i = 0; i < 36; i++) p.getInventory().setItem(i, null);
        // Расставляем по раскладке
        for (int i = 0; i < Math.min(layout.length, 36); i++) {
            if (layout[i] == null) continue;
            Deque<ItemStack> avail = pool.get(layout[i].getType());
            if (avail != null && !avail.isEmpty())
                p.getInventory().setItem(i, avail.poll());
        }
        // Остатки в свободные слоты
        for (Deque<ItemStack> deque : pool.values())
            for (ItemStack left : deque)
                p.getInventory().addItem(left);
        p.updateInventory();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // УТИЛИТЫ
    // ═══════════════════════════════════════════════════════════════════════

    private String findEntityIdBySlot(int invSlot, boolean isKits) {
        int row = invSlot / 9, col = invSlot % 9;
        if (row < 1 || row > 4 || col < 1 || col > 7) return null;
        int idx = (row - 1) * 7 + (col - 1);
        if (isKits) {
            List<Kit> kits = new ArrayList<>(plugin.getKitManager().getAllKits());
            return idx < kits.size() ? kits.get(idx).getId() : null;
        } else {
            CustomClass.ClassType[] types = CustomClass.ClassType.values();
            return idx < types.length ? types[idx].name() : null;
        }
    }

    private String getLabel(String entityId, boolean isClass) {
        if (isClass) {
            try { return plugin.getCustomClassManager()
                    .getClass(CustomClass.ClassType.valueOf(entityId)).getDisplayName(); }
            catch (Exception e) { return entityId; }
        }
        Kit kit = plugin.getKitManager().getKit(entityId);
        return kit != null ? kit.getDisplayName() : entityId;
    }

    private Material getKitIconMaterial(Kit kit) {
        try {
            Material m = Material.valueOf(kit.getIconMaterial());
            if (m != Material.AIR) return m;
        } catch (Exception ignored) {}
        for (Kit.KitItem ki : kit.getItems().values()) {
            try {
                ItemStack is = ki.toItemStack();
                if (is != null && is.getType() != Material.AIR) return is.getType();
            } catch (Exception ignored) {}
        }
        return Material.CHEST;
    }

    private Material getClassIcon(CustomClass.ClassType type) {
        try { return Material.valueOf(plugin.getCustomClassManager().getClass(type).getIconMaterial()); }
        catch (Exception e) { return Material.NETHER_STAR; }
    }

    private ItemStack makeKitIcon(Material mat, String displayName, String id, String status) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MessageUtils.colorize("&f&l" + displayName));
        meta.lore(List.of(
                MessageUtils.colorize("&8ID: &7" + id),
                MessageUtils.colorize(status),
                Component.empty(),
                MessageUtils.colorize("&a▶ ЛКМ &7— редактировать"),
                MessageUtils.colorize("&c▶ ПКМ &7— сбросить")
        ));
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }

    private void fill(Inventory inv, int size, Material mat) {
        ItemStack filler = pane(mat);
        for (int i = 0; i < size; i++) inv.setItem(i, filler);
    }

    private String plain(Component c) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                .plainText().serialize(c);
    }

    private ItemStack btn(Material mat, String name, String lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MessageUtils.colorize(name));
        if (lore != null && !lore.isEmpty()) {
            List<Component> lines = new ArrayList<>();
            for (String l : lore.split("\n")) lines.add(MessageUtils.colorize(l));
            meta.lore(lines);
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack pane(Material mat) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.empty());
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }
}
