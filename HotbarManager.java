package ru.capturegame.listeners;

import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.CapturePoint;
import ru.capturegame.game.GameSession;
import ru.capturegame.game.GameTeam;

public class CapturePointListener implements Listener {

    private final CapturePlugin plugin;

    public CapturePointListener(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Структура точки (от center):
     *   Y+0 = железо 3×3
     *   Y+1 = маяк (центр)
     *   Y+2 = стекло 3×3  ← ударный слой
     */

    /**
     * Захват через УДЕРЖАНИЕ ЛКМ (BlockDamageEvent).
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockDamage(BlockDamageEvent event) {
        Player player = event.getPlayer();
        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) return;

        CapturePoint cp = findCapturePointAtGlass(session, event.getBlock().getLocation());
        if (cp == null) return;

        event.setCancelled(true);
        event.setInstaBreak(false);

        handleCapture(player, session, cp);
    }

    /**
     * Захват через ОДИНОЧНЫЙ клик (PlayerInteractEvent).
     * Игроки часто кликают по блоку один раз — без этого события захват не работает.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        // Только левый клик по блоку, только основная рука (чтобы не дублировать)
        if (event.getAction() != Action.LEFT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getClickedBlock() == null) return;

        Player player = event.getPlayer();
        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) return;

        CapturePoint cp = findCapturePointAtGlass(session, event.getClickedBlock().getLocation());
        if (cp == null) return;

        event.setCancelled(true);
        handleCapture(player, session, cp);
    }

    private void handleCapture(Player player, GameSession session, CapturePoint cp) {
        GameTeam team = session.getTeamByPlayer(player.getUniqueId());
        if (team == null) return; // спектатор или баг

        // Точка уже захвачена своей командой — ничего не делаем
        if (cp.getOwnerTeam() != null && cp.getOwnerTeam().getId().equals(team.getId())) {
            player.sendActionBar(
                ru.capturegame.utils.MessageUtils.colorize("&aТочка &e" + cp.getName() + " &aуже ваша!")
            );
            return;
        }

        cp.onHit(player, team);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) return;

        Location bLoc = event.getBlock().getLocation();
        for (CapturePoint c : session.getCapturePoints()) {
            Location center = c.getCenter();
            if (!center.getWorld().equals(bLoc.getWorld())) continue;
            int dx = Math.abs(center.getBlockX() - bLoc.getBlockX());
            int dy = bLoc.getBlockY() - center.getBlockY();
            int dz = Math.abs(center.getBlockZ() - bLoc.getBlockZ());
            if (dx <= 1 && dz <= 1 && dy >= 0 && dy <= 2) {
                event.setCancelled(true);
                return;
            }
        }
    }

    private CapturePoint findCapturePointAtGlass(GameSession session, Location hitLoc) {
        for (CapturePoint cp : session.getCapturePoints()) {
            Location c = cp.getCenter();
            if (!c.getWorld().equals(hitLoc.getWorld())) continue;
            int dx = Math.abs(c.getBlockX() - hitLoc.getBlockX());
            int dy = hitLoc.getBlockY() - c.getBlockY();
            int dz = Math.abs(c.getBlockZ() - hitLoc.getBlockZ());
            if (dx <= 1 && dz <= 1 && dy == 2) return cp;
        }
        return null;
    }
}
