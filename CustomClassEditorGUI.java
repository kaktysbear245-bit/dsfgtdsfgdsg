package ru.capturegame.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.capturegame.CapturePlugin;
import ru.capturegame.stats.LeaderboardManager;
import ru.capturegame.stats.StatsManager;
import ru.capturegame.utils.MessageUtils;

import java.util.*;

/**
 * GUI для управления лидербордами (голограммами статистики)
 * ИСПРАВЛЕНО: улучшена работа с названиями инвентаря и обработкой кликов
 */
public class LeaderboardGUI implements Listener {

    private static final String TITLE = "§6Лидерборды";
    private static final String TITLE_PLAIN = "Лидерборды";
    private static final String LBEDIT_TITLE = "§6Настройка лидерборда";
    private static final String LBEDIT_TITLE_PLAIN = "Настройка лидерборда";
    private static final String SEP_TITLE = "§6Разделитель";
    private static final String SEP_TITLE_PLAIN = "Разделитель";
    
    private final CapturePlugin plugin;
    
    // UUID -> lbId для экрана редактирования
    private final Map<UUID, String> pendingLbEdit = new HashMap<>();
    private final Map<UUID, String> pendingSeparator = new HashMap<>();

    public LeaderboardGUI(CapturePlugin plugin) { 
        this.plugin = plugin; 
    }

    /**
     * Открывает главное меню лидербордов
     */
    public void open(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, TITLE);

        // Фон
        ItemStack bg = createPane(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 54; i++) inv.setItem(i, bg);

        // Кнопки создания лидерборда по типу статистики
        StatsManager.StatType[] types = StatsManager.StatType.values();
        Material[] mats  = {Material.DIAMOND_SWORD, Material.SKELETON_SKULL,
                             Material.GOLDEN_APPLE,  Material.BARRIER, Material.NETHER_STAR};
        int[] slots = {10, 12, 14, 16, 18};
        String[] colors = {"&c", "&7", "&a", "&4", "&e"};

        for (int i = 0; i < types.length && i < mats.length; i++) {
            StatsManager.StatType type = types[i];
            long count = plugin.getLeaderboardManager().getAll().stream()
                    .filter(lb -> lb.type == type).count();
            inv.setItem(slots[i], makeItem(mats[i], colors[i] + type.displayName,
                Arrays.asList(
                    "&7Установлено: &f" + count + " шт.",
                    "&aЛКМ: поставить на вашу позицию",
                    "&cПКМ: удалить ближайший"
                )));
        }

        // Настройка интервала авто-обновления
        int secs = plugin.getLeaderboardManager().getAutoUpdateSeconds();
        inv.setItem(28, makeItem(Material.CLOCK, "&eАвто-обновление: &f" + secs + " сек.",
                Arrays.asList("&7Каждые N секунд голограммы пересчитываются",
                              "&aЛКМ: +1  &cПКМ: -1  &eShift+ЛКМ: +10  Shift+ПКМ: -10")));

        // Обновить все лидерборды сейчас
        inv.setItem(30, makeItem(Material.LIME_DYE, "&aОбновить все сейчас",
                Collections.singletonList("&7Пересчитать все голограммы")));

        // Список установленных лидербордов (инфо)
        inv.setItem(32, makeItem(Material.PAPER, "&fУстановленные лидерборды",
                Collections.singletonList("&7Ниже — список всех")));

        // Сброс статистики
        inv.setItem(34, makeItem(Material.TNT, "&4&lСбросить всю статистику",
                Arrays.asList("&cУдалит ВСЕ очки", "&cВведите ДА для подтверждения")));

        // Список лидербордов (слоты 37-52)
        int slot = 37;
        for (LeaderboardManager.Leaderboard lb : plugin.getLeaderboardManager().getAll()) {
            if (slot > 52) break;
            String displayTitle = lb.customTitle.isEmpty() ? lb.type.displayName : lb.customTitle;
            String modeStr = lb.fixed ? "&aФИКС &7(неподвижная)" : "&bПОДВИЖН &7(к игроку)";
            inv.setItem(slot++, makeItem(Material.ITEM_FRAME,
                lb.titleColor + displayTitle + " &7[" + lb.id + "]",
                Arrays.asList(
                    "&7Тип: &f" + lb.type.displayName,
                    "&7Режим: " + modeStr + " &7лидерборд",
                    "&7Цвет: &f" + lb.titleColor + "██",
                    "&7Позиция: &f" + (int)lb.location.getX() + " "
                        + (int)lb.location.getY() + " " + (int)lb.location.getZ(),
                    "&7Строк в топе: &f" + lb.topSize,
                    "&aЛКМ: изменить название",
                    "&bShift+ЛКМ: изменить цвет",
                    "&eShift+ПКМ: переключить ФИКС/ПОДВИЖН",
                    "&dCtrl+ЛКМ: разделитель",
                    "&cПКМ: удалить"
                )));
        }

        // Кнопка назад
        inv.setItem(49, makeItem(Material.ARROW, "&7Назад", Collections.emptyList()));
        player.openInventory(inv);
    }

    /**
     * Обработка кликов в главном меню лидербордов
     */
    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        
        String title = getPlainTitle(event.getView().title());
        if (!TITLE_PLAIN.equals(title)) return;
        
        event.setCancelled(true);

        int slot = event.getRawSlot();
        boolean right = event.isRightClick();
        boolean shift = event.isShiftClick();
        
        if (slot < 0 || slot >= 54) return;

        // Обработка кнопок типов статистики (слоты 10, 12, 14, 16, 18)
        StatsManager.StatType[] types = StatsManager.StatType.values();
        int[] typeSlots = {10, 12, 14, 16, 18};
        
        for (int i = 0; i < typeSlots.length && i < types.length; i++) {
            if (typeSlots[i] != slot) continue;
            
            final StatsManager.StatType type = types[i];
            
            if (right) {
                // ПКМ - удалить ближайший лидерборд этого типа
                plugin.getLeaderboardManager().getAll().stream()
                    .filter(lb -> lb.type == type)
                    .min(Comparator.comparingDouble(lb -> lb.location.distance(player.getLocation())))
                    .ifPresentOrElse(lb -> {
                        plugin.getLeaderboardManager().remove(lb.id);
                        MessageUtils.sendSystem(player, "&cЛидерборд &f" + lb.id + " &cудалён.");
                    }, () -> MessageUtils.sendSystem(player, "&cНет лидербордов типа &f" + type.displayName));
            } else {
                // ЛКМ - создать новый лидерборд
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите id лидерборда:");
                ChatInputListener.waitForInput(player, id -> {
                    id = id.trim().replace(" ", "_");
                    if (plugin.getLeaderboardManager().get(id) != null) {
                        MessageUtils.sendSystem(player, "&cID уже занят!"); 
                        open(player); 
                        return;
                    }
                    LeaderboardManager.Leaderboard lb =
                            plugin.getLeaderboardManager().create(id, type, player.getLocation().clone());
                    plugin.getLeaderboardManager().update(lb);
                    MessageUtils.sendSystem(player, "&aЛидерборд &f" + id + " &a[" + type.displayName + "] установлен!");
                    open(player);
                });
            }
            return;
        }

        // Интервал обновления (слот 28)
        if (slot == 28) {
            int delta = right ? -1 : 1;
            if (shift) delta *= 10;
            int newSecs = plugin.getLeaderboardManager().getAutoUpdateSeconds() + delta;
            plugin.getLeaderboardManager().setAutoUpdateSeconds(Math.max(1, newSecs));
            open(player);
            return;
        }

        // Обновить все (слот 30)
        if (slot == 30) {
            plugin.getLeaderboardManager().updateAll();
            MessageUtils.sendSystem(player, "&aВсе лидерборды обновлены.");
            open(player);
            return;
        }

        // Сброс статистики (слот 34)
        if (slot == 34) {
            player.closeInventory();
            MessageUtils.sendSystem(player, "&4Введите &cДА &4для сброса всей статистики:");
            ChatInputListener.waitForInput(player, input -> {
                if (input.equalsIgnoreCase("да") || input.equalsIgnoreCase("yes")) {
                    plugin.getStatsManager().resetAll();
                    plugin.getLeaderboardManager().updateAll();
                    MessageUtils.sendSystem(player, "&aСтатистика сброшена.");
                } else {
                    MessageUtils.sendSystem(player, "&7Отменено.");
                }
                open(player);
            });
            return;
        }

        // Назад (слот 49)
        if (slot == 49) { 
            plugin.getMainGameGUI().open(player); 
            return; 
        }

        // Клик по элементу списка лидербордов (слоты 37-52)
        if (slot >= 37 && slot <= 52) {
            List<LeaderboardManager.Leaderboard> list = new ArrayList<>(plugin.getLeaderboardManager().getAll());
            int idx = slot - 37;
            if (idx >= list.size()) return;
            
            LeaderboardManager.Leaderboard lb = list.get(idx);

            if (right && shift) {
                // Shift+ПКМ — переключить фиксированный/подвижный
                lb.fixed = !lb.fixed;
                lb.scrollOffset = 0;
                plugin.getLeaderboardManager().save();
                plugin.getLeaderboardManager().update(lb);
                MessageUtils.sendSystem(player, "&aЛидерборд &f" + lb.id + (lb.fixed ? " &a→ ФИКСИРОВАННЫЙ" : " &b→ ПОДВИЖНЫЙ"));
                open(player);
            } else if (right) {
                // ПКМ - удалить
                plugin.getLeaderboardManager().remove(lb.id);
                MessageUtils.sendSystem(player, "&cЛидерборд &f" + lb.id + " &cудалён.");
                open(player);
            } else if (shift) {
                // Shift+ЛКМ - цвет заголовка
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите код цвета (&6&l, &a, &c, &b...):");
                final String lbId = lb.id;
                ChatInputListener.waitForInput(player, color -> {
                    LeaderboardManager.Leaderboard l = plugin.getLeaderboardManager().get(lbId);
                    if (l != null) { 
                        l.titleColor = color.trim();
                        plugin.getLeaderboardManager().save();
                        plugin.getLeaderboardManager().update(l); 
                    }
                    open(player);
                });
            } else {
                // ЛКМ - открыть подменю редактирования
                openLbEdit(player, lb.id);
            }
        }
    }

    /**
     * Открывает меню редактирования конкретного лидерборда
     */
    private void openLbEdit(Player player, String lbId) {
        pendingLbEdit.put(player.getUniqueId(), lbId);
        LeaderboardManager.Leaderboard lb = plugin.getLeaderboardManager().get(lbId);
        if (lb == null) {
            pendingLbEdit.remove(player.getUniqueId());
            return;
        }

        Inventory inv = Bukkit.createInventory(null, 27, LBEDIT_TITLE);
        ItemStack bg = createPane(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 27; i++) inv.setItem(i, bg);

        String displayTitle = lb.customTitle.isEmpty() ? lb.type.displayName : lb.customTitle;

        // Название (слот 10)
        inv.setItem(10, makeItem(Material.NAME_TAG, "&aНазвание: &f" + displayTitle,
                Collections.singletonList("&eНажмите для изменения")));
        
        // Цвет (слот 12)
        inv.setItem(12, makeItem(Material.PAINTING, "&bЦвет заголовка: " + lb.titleColor + "■",
                Collections.singletonList("&eНажмите для изменения")));
        
        // Размер топа (слот 14)
        inv.setItem(14, makeItem(Material.BOOKSHELF, "&eСтрок в топе: &f" + lb.topSize,
                Arrays.asList("&aЛКМ: +1  &cПКМ: -1",
                              "&aShift+ЛКМ: +5  &cShift+ПКМ: -5",
                              "&7Диапазон: 1-20")));
        
        // Режим ФИКС/ПОДВИЖН (слот 16)
        inv.setItem(16, makeItem(
                lb.fixed ? Material.LODESTONE : Material.COMPASS,
                lb.fixed ? "&aФИКСИРОВАННЫЙ" : "&bПОДВИЖНЫЙ",
                Arrays.asList(
                    lb.fixed
                        ? "&7Голограмма &fнеподвижная &7— смотрит в сторону"
                        + "\n&7взгляда при установке (как стена)"
                        : "&7Голограмма &fповорачивается к игроку &7—"
                        + "\n&7всегда видна с любой стороны",
                    "&eНажмите для переключения"
                )));
        
        // Разделитель (слот 20)
        inv.setItem(20, makeItem(Material.IRON_BARS, "&dРазделитель",
                Arrays.asList(!lb.separator.isEmpty()
                        ? MessageUtils.colorize(lb.separator) + " §r← текущий"
                        : "§8Отключён",
                        "&eНажмите для выбора")));
        
        // Назад (слот 22)
        inv.setItem(22, makeItem(Material.ARROW, "&7Назад", Collections.emptyList()));
        
        player.openInventory(inv);
    }

    /**
     * Обработка кликов в меню редактирования лидерборда
     */
    @EventHandler
    public void onLbEditClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        
        String title = getPlainTitle(event.getView().title());
        if (!LBEDIT_TITLE_PLAIN.equals(title)) return;
        
        event.setCancelled(true);

        int slot = event.getRawSlot();
        if (slot < 0 || slot >= 27) return;
        
        boolean right = event.isRightClick();
        boolean shift = event.isShiftClick();
        
        String lbId = pendingLbEdit.get(player.getUniqueId());
        if (lbId == null) return;
        
        LeaderboardManager.Leaderboard lb = plugin.getLeaderboardManager().get(lbId);
        if (lb == null) {
            pendingLbEdit.remove(player.getUniqueId());
            return;
        }

        switch (slot) {
            case 10 -> {
                pendingLbEdit.remove(player.getUniqueId());
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите название (пусто = стандартное):");
                ChatInputListener.waitForInput(player, rawTitle -> {
                    lb.customTitle = ru.capturegame.gui.ChatInputListener.sanitize(rawTitle, player);
                    plugin.getLeaderboardManager().save();
                    plugin.getLeaderboardManager().update(lb);
                    openLbEdit(player, lbId);
                });
            }
            case 12 -> {
                pendingLbEdit.remove(player.getUniqueId());
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите код цвета (&6&l, &a, &c, &b...):");
                ChatInputListener.waitForInput(player, color -> {
                    lb.titleColor = color.trim();
                    plugin.getLeaderboardManager().save();
                    plugin.getLeaderboardManager().update(lb);
                    openLbEdit(player, lbId);
                });
            }
            case 14 -> {
                int delta = right ? -1 : 1;
                if (shift) delta *= 5;
                lb.topSize = Math.max(1, Math.min(20, lb.topSize + delta));
                plugin.getLeaderboardManager().save();
                plugin.getLeaderboardManager().update(lb);
                openLbEdit(player, lbId);
            }
            case 16 -> {
                // Переключить ФИКС/ПОДВИЖН
                lb.fixed = !lb.fixed;
                lb.scrollOffset = 0;
                plugin.getLeaderboardManager().save();
                plugin.getLeaderboardManager().update(lb);
                openLbEdit(player, lbId);
            }
            case 20 -> {
                openSeparatorSelect(player, lbId);
                pendingLbEdit.remove(player.getUniqueId());
            }
            case 22 -> {
                pendingLbEdit.remove(player.getUniqueId());
                open(player);
            }
        }
    }

    // Варианты разделителей
    private static final String[][] SEPARATORS = {
        {"&8───────────────",  "─────────────── (дефолт)"},
        {"&8━━━━━━━━━━━━━━━",  "━━━━━━━━━━━━━━━ (жирная)"},
        {"&8• • • • • • • •",  "• • • • • (точки)"},
        {"&8▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬",  "▬▬▬▬▬▬▬▬▬ (квадраты)"},
        {"&8★ ─────────── ★",  "★ ─── ★ (со звёздами)"},
        {"&6▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬",  "▬▬▬▬▬▬ (золотая)"},
        {"&a───────────────",  "─────────────── (зелёная)"},
        {"&c───────────────",  "─────────────── (красная)"},
        {"",                   "Без разделителя"},
    };

    /**
     * Открывает меню выбора разделителя
     */
    private void openSeparatorSelect(Player player, String lbId) {
        pendingSeparator.put(player.getUniqueId(), lbId);
        Inventory inv = Bukkit.createInventory(null, 27, SEP_TITLE);

        ItemStack bg = createPane(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 27; i++) inv.setItem(i, bg);

        Material[] mats = {
            Material.IRON_BARS, Material.IRON_BARS, Material.IRON_BARS,
            Material.IRON_BARS, Material.IRON_BARS, Material.GOLD_INGOT,
            Material.LIME_DYE,  Material.RED_DYE,   Material.BARRIER
        };
        int[] slots = {10,11,12,13,14,15,16,3,5};

        LeaderboardManager.Leaderboard lb = plugin.getLeaderboardManager().get(lbId);
        String current = lb != null ? lb.separator : "";

        for (int i = 0; i < SEPARATORS.length; i++) {
            String val = SEPARATORS[i][0];
            String label = SEPARATORS[i][1];
            boolean selected = val.equals(current);
            List<String> lore = new ArrayList<>();
            if (!val.isEmpty()) lore.add(val);
            lore.add(selected ? "&a✔ Выбрано" : "&eНажмите для выбора");
            inv.setItem(slots[i], makeItem(mats[i],
                    (selected ? "&a✔ " : "&f") + label, lore));
        }
        
        // Кастомный разделитель
        inv.setItem(20, makeItem(Material.WRITABLE_BOOK, "&fСвой разделитель",
                Arrays.asList("&7Введите любой текст и цвет", "&eНажмите для ввода")));
        
        // Назад
        inv.setItem(22, makeItem(Material.ARROW, "&7Назад", Collections.emptyList()));
        
        player.openInventory(inv);
    }

    /**
     * Обработка кликов в меню выбора разделителя
     */
    @EventHandler
    public void onSepClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        
        String title = getPlainTitle(event.getView().title());
        if (!SEP_TITLE_PLAIN.equals(title)) return;
        
        event.setCancelled(true);

        int slot = event.getRawSlot();
        if (slot < 0 || slot >= 27) return;
        
        // Назад
        if (slot == 22) { 
            pendingSeparator.remove(player.getUniqueId()); 
            open(player); 
            return; 
        }

        int[] slots = {10,11,12,13,14,15,16,3,5};
        String lbId = pendingSeparator.remove(player.getUniqueId());
        if (lbId == null) return;

        // Кастомный разделитель
        if (slot == 20) {
            player.closeInventory();
            MessageUtils.sendSystem(player, "&eВведите текст разделителя (можно с цветами &7| &8======= | &a▬▬▬):");
            ChatInputListener.waitForInput(player, sep -> {
                LeaderboardManager.Leaderboard lb2 = plugin.getLeaderboardManager().get(lbId);
                if (lb2 != null) {
                    lb2.separator = sep.trim();
                    plugin.getLeaderboardManager().save();
                    plugin.getLeaderboardManager().update(lb2);
                    MessageUtils.sendSystem(player, "&aРазделитель: " + sep.trim());
                }
                open(player);
            });
            return;
        }
        
        // Выбор пресета
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == slot) {
                LeaderboardManager.Leaderboard lb = plugin.getLeaderboardManager().get(lbId);
                if (lb != null) {
                    lb.separator = SEPARATORS[i][0];
                    plugin.getLeaderboardManager().save();
                    plugin.getLeaderboardManager().update(lb);
                    MessageUtils.sendSystem(player, "&aРазделитель обновлён.");
                }
                open(player);
                return;
            }
        }
    }

    /**
     * Преобразует Component в plain string
     */
    private String getPlainTitle(Component titleComponent) {
        try {
            return PlainTextComponentSerializer.plainText().serialize(titleComponent);
        } catch (Exception e) {
            return titleComponent.toString();
        }
    }

    /**
     * Создаёт ItemStack с названием и описанием
     */
    private ItemStack makeItem(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MessageUtils.colorize(name));
        List<Component> loreComponents = new ArrayList<>();
        for (String s : lore) {
            loreComponents.add(MessageUtils.colorize(s));
        }
        meta.lore(loreComponents);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    /**
     * Создаёт панель (glass pane) без названия
     */
    private ItemStack createPane(Material mat) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.empty());
        item.setItemMeta(meta);
        return item;
    }
}
