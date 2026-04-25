package ru.capturegame.gui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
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
import ru.capturegame.stats.StatsManager;
import ru.capturegame.utils.MessageUtils;

import java.util.*;

public class EconomyManageGUI implements Listener {

    private static final String TITLE = "§6Управление Экономикой";
    private final CapturePlugin plugin;

    public EconomyManageGUI(CapturePlugin plugin) { this.plugin = plugin; }

    public void open(Player p) {
        Inventory inv = Bukkit.createInventory(null, 54, TITLE);
        ItemStack bg = pane(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 54; i++) inv.setItem(i, bg);

        // Заголовки секций
        inv.setItem(4, make(Material.GOLD_INGOT, "§e§l⛁ Монеты"));
        inv.setItem(31, make(Material.PRISMARINE_SHARD, "§b§l🌊 Си-Коины"));

        // Монеты — действия
        inv.setItem(10, make(Material.LIME_DYE,   "§a⛁ Выдать монеты игроку",   "§7/eco give coins <ник> <кол-во>", "§eНажмите — ввод в чат"));
        inv.setItem(12, make(Material.RED_DYE,    "§c⛁ Забрать монеты у игрока", "§7/eco take coins <ник> <кол-во>", "§eНажмите — ввод в чат"));
        inv.setItem(14, make(Material.ORANGE_DYE, "§6⛁ Установить монеты",       "§7/eco set coins <ник> <кол-во>",  "§eНажмите — ввод в чат"));
        inv.setItem(16, make(Material.TNT,        "§4⛁ Сбросить монеты ВСЕМ",    "§cОбнулит монеты у всех!",         "§cНажмите для подтверждения"));

        // Си-Коины — действия
        inv.setItem(37, make(Material.LIME_DYE,   "§a🌊 Выдать Си-Коины",         "§7/eco give sea <ник> <кол-во>", "§eНажмите — ввод в чат"));
        inv.setItem(39, make(Material.RED_DYE,    "§c🌊 Забрать Си-Коины",        "§7/eco take sea <ник> <кол-во>", "§eНажмите — ввод в чат"));
        inv.setItem(41, make(Material.ORANGE_DYE, "§6🌊 Установить Си-Коины",     "§7/eco set sea <ник> <кол-во>",  "§eНажмите — ввод в чат"));
        inv.setItem(43, make(Material.TNT,        "§4🌊 Сбросить Си-Коины ВСЕМ",  "§cОбнулит Си-Коины у всех!",    "§cНажмите для подтверждения"));

        // Эффекты
        inv.setItem(22, make(Material.ENCHANTED_BOOK, "§d§l✦ Управление Эффектами",
            "§7Очистить купленные эффекты",
            "§7у конкретного игрока или всех",
            "§eНажмите для открытия"));

        inv.setItem(49, make(Material.ARROW, "§7◀ Назад"));
        p.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        String title = plain(event.getView().title());
        if (!title.equals("Управление Экономикой") && !title.contains("Экономик")) return;
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getView().getTopInventory().getSize()) return;
        if (slot >= 54) return;

        switch (slot) {
            // Монеты
            case 10 -> promptEco(p, "coins", "give");
            case 12 -> promptEco(p, "coins", "take");
            case 14 -> promptEco(p, "coins", "set");
            case 16 -> confirmReset(p, StatsManager.StatType.COINS);
            // Си-Коины
            case 37 -> promptEco(p, "sea", "give");
            case 39 -> promptEco(p, "sea", "take");
            case 41 -> promptEco(p, "sea", "set");
            case 43 -> confirmReset(p, StatsManager.StatType.SEACOINS);
            // Эффекты
            case 22 -> openEffectManage(p);
            case 49 -> plugin.getMainGameGUI().open(p);
        }
    }

    private void promptEco(Player p, String type, String action) {
        p.closeInventory();
        String icon = type.equals("sea") ? "🌊" : "⛁";
        String actionName = switch (action) {
            case "give" -> "выдать";
            case "take" -> "забрать";
            default     -> "установить";
        };
        MessageUtils.sendSystem(p, "&eВведите: &fник количество &7(" + actionName + " " + icon + "):");
        ChatInputListener.waitForInput(p, input -> {
            String[] parts = input.trim().split("\\s+");
            if (parts.length < 2) { 
                MessageUtils.sendSystem(p, "&cФормат: ник количество"); 
                open(p); 
                return; 
            }
            String nick = parts[0];
            int amount;
            try { 
                amount = Integer.parseInt(parts[1]); 
            } catch (Exception e) { 
                MessageUtils.sendSystem(p, "&cНеверное число"); 
                open(p); 
                return; 
            }

            // Ищем игрока: сначала среди онлайн-игроков, потом в stats
            UUID target = null;
            String actualName = null;

            // 1. Онлайн-игроки (работает даже если у игрока нет записи в stats)
            Player onlineTarget = Bukkit.getPlayerExact(nick);
            if (onlineTarget == null) {
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (online.getName().equalsIgnoreCase(nick)) {
                        onlineTarget = online;
                        break;
                    }
                }
            }
            if (onlineTarget != null) {
                target = onlineTarget.getUniqueId();
                actualName = onlineTarget.getName();
            }

            // 2. Офлайн — ищем в stats.yml
            if (target == null) {
                for (Map.Entry<UUID, String> e : plugin.getStatsManager().getNames().entrySet()) {
                    if (e.getValue().equalsIgnoreCase(nick)) {
                        target = e.getKey();
                        actualName = e.getValue();
                        break;
                    }
                }
            }

            // 3. Последний шанс — OfflinePlayer по нику (если игрок хоть раз заходил)
            if (target == null) {
                @SuppressWarnings("deprecation")
                org.bukkit.OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(nick);
                if (offlinePlayer.hasPlayedBefore() || offlinePlayer.isOnline()) {
                    target = offlinePlayer.getUniqueId();
                    actualName = offlinePlayer.getName() != null ? offlinePlayer.getName() : nick;
                }
            }

            if (target == null) {
                MessageUtils.sendSystem(p, "&cИгрок &e" + nick + " &cне найден. Убедитесь что ник написан правильно и игрок хоть раз заходил на сервер.");
                open(p);
                return;
            }

            StatsManager.StatType statType = type.equals("sea") ? StatsManager.StatType.SEACOINS : StatsManager.StatType.COINS;
            String icon2 = type.equals("sea") ? "🌊" : "⛁";

            int oldValue = plugin.getStatsManager().get(target, statType);
            int newValue;
            switch (action) {
                case "give" -> {
                    newValue = oldValue + amount;
                    plugin.getStatsManager().add(target, actualName, statType, amount);
                }
                case "take" -> {
                    newValue = Math.max(0, oldValue - amount);
                    plugin.getStatsManager().set(target, actualName, statType, newValue);
                }
                case "set"  -> {
                    newValue = Math.max(0, amount);
                    plugin.getStatsManager().set(target, actualName, statType, newValue);
                }
                default -> newValue = oldValue;
            }
            
            // Сохраняем статистику
            plugin.getStatsManager().save();
            
            MessageUtils.sendSystem(p, "&aГотово! " + icon2 + " " + actualName + ": " + newValue + " (было: " + oldValue + ")");
            open(p);
        });
    }

    private void confirmReset(Player p, StatsManager.StatType type) {
        p.closeInventory();
        String icon = type == StatsManager.StatType.SEACOINS ? "🌊 Си-Коины" : "⛁ Монеты";
        MessageUtils.sendSystem(p, "&4Сбросить &c" + icon + " &4у ВСЕХ? Введите &cДА &4для подтверждения:");
        ChatInputListener.waitForInput(p, input -> {
            if (input.equalsIgnoreCase("да") || input.equalsIgnoreCase("yes")) {
                int count = 0;
                for (UUID uid : new HashSet<>(plugin.getStatsManager().getNames().keySet())) {
                    String name = plugin.getStatsManager().getNames().get(uid);
                    plugin.getStatsManager().set(uid, name, type, 0);
                    count++;
                }
                plugin.getStatsManager().save();
                MessageUtils.sendSystem(p, "&a" + icon + " сброшены у " + count + " игроков.");
            } else {
                MessageUtils.sendSystem(p, "&7Отменено.");
            }
            open(p);
        });
    }

    private void openEffectManage(Player p) {
        p.closeInventory();
        MessageUtils.sendSystem(p, "&eВведите ник игрока (или &fall &eдля очистки у всех):");
        ChatInputListener.waitForInput(p, input -> {
            if (input.equalsIgnoreCase("all")) {
                plugin.getEffectsManager().clearAll();
                MessageUtils.sendSystem(p, "&aЭффекты очищены у всех игроков.");
                open(p); 
                return;
            }
            String nick2 = input.trim();
            UUID target = null;
            String name = null;

            Player onlineTarget2 = Bukkit.getPlayerExact(nick2);
            if (onlineTarget2 == null) {
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (online.getName().equalsIgnoreCase(nick2)) { onlineTarget2 = online; break; }
                }
            }
            if (onlineTarget2 != null) { target = onlineTarget2.getUniqueId(); name = onlineTarget2.getName(); }

            if (target == null) {
                for (Map.Entry<UUID, String> e : plugin.getStatsManager().getNames().entrySet()) {
                    if (e.getValue().equalsIgnoreCase(nick2)) { target = e.getKey(); name = e.getValue(); break; }
                }
            }

            if (target == null) {
                @SuppressWarnings("deprecation")
                org.bukkit.OfflinePlayer op2 = Bukkit.getOfflinePlayer(nick2);
                if (op2.hasPlayedBefore() || op2.isOnline()) { target = op2.getUniqueId(); name = op2.getName() != null ? op2.getName() : nick2; }
            }

            if (target == null) {
                MessageUtils.sendSystem(p, "&cИгрок &e" + nick2 + " &cне найден.");
                open(p);
                return;
            }
            // Очищаем все купленные эффекты
            int count = 0;
            for (String id : new HashSet<>(plugin.getEffectsManager().getOwnedIds(target))) {
                plugin.getEffectsManager().take(target, id);
                count++;
            }
            MessageUtils.sendSystem(p, "&aЭффекты игрока &e" + name + " &aочищены (" + count + " шт.).");
            open(p);
        });
    }

    private ItemStack make(Material mat, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(col(name));
        List<Component> lc = new ArrayList<>();
        for (String s : lore) lc.add(col(s));
        meta.lore(lc);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack pane(Material mat) {
        ItemStack i = new ItemStack(mat);
        ItemMeta m = i.getItemMeta(); 
        m.displayName(Component.empty()); 
        i.setItemMeta(m); 
        return i;
    }

    private Component col(String s) { 
        return LegacyComponentSerializer.legacySection().deserialize(s.replace("&","§")); 
    }
    
    private String plain(Component c) { 
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(c); 
    }
}
