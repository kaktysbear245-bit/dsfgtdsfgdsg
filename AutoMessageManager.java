package ru.capturegame.lobby;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.capturegame.CapturePlugin;
import ru.capturegame.utils.MessageUtils;

import java.util.*;

/**
 * Управляет предметами хотбара для игроков вне игры:
 *  Слот 0 — Настройки (профиль, эффекты, звуки)
 *  Слот 4 — Профиль (статистика)
 *  Слот 8 — Редактор китов (раскладки)
 *
 * Компас лобби-владельца (слот 4) управляется LobbyManager отдельно.
 */
public class HotbarManager {

    private final CapturePlugin plugin;

    // Метки предметов для проверки при клике
    public static final String TAG_PROFILE   = "capture_profile";
    public static final String TAG_SETTINGS  = "capture_settings";
    public static final String TAG_LAYOUTS   = "capture_layouts";

    public HotbarManager(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    // ─── Выдать все предметы ───────────────────────────────────────────────

    public void giveItems(Player player) {
        player.getInventory().setItem(0, makeSettings());
        player.getInventory().setItem(4, makeCompass());
        player.getInventory().setItem(8, makeLayouts());
        player.updateInventory();
    }

    // ─── Убрать все предметы ──────────────────────────────────────────────

    public void removeItems(Player player) {
        removeSlotIfOwned(player, 0, TAG_SETTINGS);
        removeSlotIfOwned(player, 4, TAG_PROFILE);
        removeSlotIfOwned(player, 8, TAG_LAYOUTS);
        player.updateInventory();
    }

    private void removeSlotIfOwned(Player player, int slot, String tag) {
        ItemStack item = player.getInventory().getItem(slot);
        if (item != null && hasTag(item, tag)) {
            player.getInventory().setItem(slot, null);
        }
    }

    // ─── Проверка тега ────────────────────────────────────────────────────

    public static boolean hasTag(ItemStack item, String tag) {
        if (item == null || !item.hasItemMeta() || !item.getItemMeta().hasDisplayName()) return false;
        String name = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                .plainText().serialize(item.getItemMeta().displayName());
        return switch (tag) {
            case TAG_PROFILE  -> name.contains("Мой профиль");
            case TAG_SETTINGS -> name.contains("Настройки");
            case TAG_LAYOUTS  -> name.contains("Редактор китов");
            default -> false;
        };
    }

    // ─── Проверить что игрок вне игры ─────────────────────────────────────

    public boolean isOutOfGame(Player player) {
        return plugin.getGameManager().getSessionByPlayer(player.getUniqueId()) == null;
    }

    // ─── Фабрика предметов ────────────────────────────────────────────────

    private ItemStack makeCompass() {
        return make(Material.RECOVERY_COMPASS, "&b&lМой профиль",
                Arrays.asList(
                        "&7Просматривай свою статистику",
                        "&7убийства, победы, рейтинг",
                        "",
                        "&e► ПКМ &7— открыть профиль"
                ), TAG_PROFILE);
    }

    private ItemStack makeSettings() {
        return make(Material.COMPARATOR, "&a&lНастройки",
                Arrays.asList(
                        "&7Приватность профиля,",
                        "&7эффекты, звуки",
                        "",
                        "&e► ПКМ &7— открыть настройки"
                ), TAG_SETTINGS);
    }

    private ItemStack makeLayouts() {
        return make(Material.CHEST, "&d&lРедактор китов",
                Arrays.asList(
                        "&7Настрой расположение вещей",
                        "&7для китов и классов",
                        "",
                        "&e► ПКМ &7— открыть редактор"
                ), TAG_LAYOUTS);
    }

    private ItemStack make(Material mat, String name, List<String> lore, String tag) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MessageUtils.colorize(name));
        List<Component> loreComp = new ArrayList<>();
        for (String line : lore) loreComp.add(MessageUtils.colorize(line));
        meta.lore(loreComp);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }
}
