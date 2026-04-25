package ru.capturegame.listeners;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import ru.capturegame.CapturePlugin;
import ru.capturegame.lobby.HotbarManager;

/**
 * Обрабатывает клики по хотбар-предметам вне игры.
 * Запрещает выбрасывать эти предметы.
 */
public class HotbarListener implements Listener {

    private final CapturePlugin plugin;

    public HotbarListener(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        if (event.getAction() != Action.RIGHT_CLICK_AIR
                && event.getAction() != Action.RIGHT_CLICK_BLOCK
                && event.getAction() != Action.LEFT_CLICK_AIR
                && event.getAction() != Action.LEFT_CLICK_BLOCK) return;

        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand == null) return;

        // Только для игроков вне игры
        if (plugin.getGameManager().getSessionByPlayer(p.getUniqueId()) != null) return;

        boolean isRight = event.getAction() == Action.RIGHT_CLICK_AIR
                || event.getAction() == Action.RIGHT_CLICK_BLOCK;
        if (!isRight) { event.setCancelled(true); return; } // ЛКМ — просто отменяем
        if (HotbarManager.hasTag(hand, HotbarManager.TAG_PROFILE)) {
            event.setCancelled(true);
            plugin.getProfileGUI().open(p);
        } else if (HotbarManager.hasTag(hand, HotbarManager.TAG_SETTINGS)) {
            event.setCancelled(true);
            plugin.getPlayerSettingsGUI().open(p);
        } else if (HotbarManager.hasTag(hand, HotbarManager.TAG_LAYOUTS)) {
            event.setCancelled(true);
            plugin.getLayoutEditorGUI().open(p);
        }
    }

    // Запрещаем выбрасывать наши предметы
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onDrop(PlayerDropItemEvent event) {
        ItemStack item = event.getItemDrop().getItemStack();
        if (HotbarManager.hasTag(item, HotbarManager.TAG_PROFILE)
                || HotbarManager.hasTag(item, HotbarManager.TAG_SETTINGS)
                || HotbarManager.hasTag(item, HotbarManager.TAG_LAYOUTS)) {
            event.setCancelled(true);
        }
    }

    // Запрещаем перемещать наши предметы через инвентарь
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;
        ItemStack cur = event.getCurrentItem();
        ItemStack cursor = event.getCursor();
        if ((cur != null && isOurItem(cur)) || (cursor != null && isOurItem(cursor))) {
            // Разрешаем клик только если это не перемещение в другой инвентарь
            if (event.getView().getTopInventory() != event.getView().getBottomInventory()) {
                // Клик в верхнем инвентаре (GUI) — разрешаем
                if (event.getRawSlot() < event.getView().getTopInventory().getSize()) return;
            }
            // Сдвиг-клик по нашему предмету запрещаем
            if (event.isShiftClick() && isOurItem(cur)) {
                event.setCancelled(true);
            }
        }
    }

    private boolean isOurItem(ItemStack item) {
        return HotbarManager.hasTag(item, HotbarManager.TAG_PROFILE)
                || HotbarManager.hasTag(item, HotbarManager.TAG_SETTINGS)
                || HotbarManager.hasTag(item, HotbarManager.TAG_LAYOUTS);
    }
}
