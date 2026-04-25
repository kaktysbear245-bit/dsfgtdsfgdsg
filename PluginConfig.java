package ru.capturegame.listeners;

import org.bukkit.*;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameSession;
import ru.capturegame.utils.MessageUtils;

import java.util.*;

/**
 * Ограничения на постройки во время игры:
 * - ТНТ: макс 16 на чанк, макс 64 взрываются одновременно
 * - Редстоун (провод + факел + компаратор + повторитель): макс 30 на чанк, 150 на игру
 * - Поршни (обычные + липкие): макс 18 на игру
 * - Стойки для брони: макс 8 на игру
 */
public class BuildLimitListener implements Listener {

    private static final int TNT_PER_CHUNK     = 16;
    private static final int TNT_EXPLODE_MAX   = 64;
    private static final int REDSTONE_PER_CHUNK = 30;
    private static final int REDSTONE_PER_GAME  = 150;
    private static final int PISTONS_PER_GAME   = 18;
    private static final int ARMOR_STANDS_PER_GAME = 16;

    private final CapturePlugin plugin;

    // sessionId -> счётчики по всей игре
    private final Map<String, Integer> gameRedstone   = new HashMap<>();
    private final Map<String, Integer> gamePistons    = new HashMap<>();
    private final Map<String, Integer> gameArmorStands = new HashMap<>();

    public BuildLimitListener(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    public void clearSession(String sessionId) {
        gameRedstone.remove(sessionId);
        gamePistons.remove(sessionId);
        gameArmorStands.remove(sessionId);
    }

    // =================== Постановка блоков ===================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlock();
        Material mat = block.getType();

        GameSession session = getSessionForBlock(block.getLocation());
        if (session == null) return;
        String sid = session.getSessionId();

        if (isTNT(mat)) {
            int chunkCount = countBlockInChunk(block.getChunk(), mat) + 1;
            if (chunkCount > TNT_PER_CHUNK) {
                event.setCancelled(true);
                event.getPlayer().sendActionBar(MessageUtils.colorize(
                    "&cЛимит ТНТ на чанк: &e" + TNT_PER_CHUNK + " &cблоков!"));
                return;
            }
        }

        if (isRedstone(mat)) {
            int chunkCount = countRedstoneInChunk(block.getChunk()) + 1;
            if (chunkCount > REDSTONE_PER_CHUNK) {
                event.setCancelled(true);
                event.getPlayer().sendActionBar(MessageUtils.colorize(
                    "&cЛимит редстоуна на чанк: &e" + REDSTONE_PER_CHUNK + "!"));
                return;
            }
            int gameCount = gameRedstone.getOrDefault(sid, 0) + 1;
            if (gameCount > REDSTONE_PER_GAME) {
                event.setCancelled(true);
                event.getPlayer().sendActionBar(MessageUtils.colorize(
                    "&cЛимит редстоуна на игру: &e" + REDSTONE_PER_GAME + "!"));
                return;
            }
            gameRedstone.put(sid, gameCount);
        }

        if (isPiston(mat)) {
            int gameCount = gamePistons.getOrDefault(sid, 0) + 1;
            if (gameCount > PISTONS_PER_GAME) {
                event.setCancelled(true);
                event.getPlayer().sendActionBar(MessageUtils.colorize(
                    "&cЛимит поршней на игру: &e" + PISTONS_PER_GAME + "!"));
                return;
            }
            gamePistons.put(sid, gameCount);
        }
    }

    // =================== Снятие блоков — уменьшаем счётчики ===================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        Material mat = block.getType();
        GameSession session = getSessionForBlock(block.getLocation());
        if (session == null) return;
        String sid = session.getSessionId();

        if (isRedstone(mat)) {
            int cur = gameRedstone.getOrDefault(sid, 0);
            if (cur > 0) gameRedstone.put(sid, cur - 1);
        }
        if (isPiston(mat)) {
            int cur = gamePistons.getOrDefault(sid, 0);
            if (cur > 0) gamePistons.put(sid, cur - 1);
        }
    }

    // =================== Стойки для брони ===================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStandPlace(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getItem() == null) return;
        if (event.getItem().getType() != Material.ARMOR_STAND) return;

        Player player = event.getPlayer();
        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) return;
        if (!session.isAllowBuilding()) return;

        // Проверяем радиус защиты спавна
        Location placeLoc = event.getClickedBlock().getLocation().add(0, 1, 0);
        int spawnRadius = plugin.getPluginConfig2().getSpawnProtectRadius();
        if (spawnRadius > 0) {
            for (ru.capturegame.game.GameTeam team : session.getTeams()) {
                Location spawn = team.getSpawn();
                if (spawn == null || spawn.getWorld() == null) continue;
                if (!spawn.getWorld().equals(placeLoc.getWorld())) continue;
                int dx = Math.abs(spawn.getBlockX() - placeLoc.getBlockX());
                int dy = Math.abs(spawn.getBlockY() - placeLoc.getBlockY());
                int dz = Math.abs(spawn.getBlockZ() - placeLoc.getBlockZ());
                if (dx <= spawnRadius && dy <= spawnRadius && dz <= spawnRadius) {
                    event.setCancelled(true);
                    player.sendActionBar(MessageUtils.colorize("&cНельзя ставить стойки рядом со спавном!"));
                    return;
                }
            }
        }

        String sid = session.getSessionId();
        int count = gameArmorStands.getOrDefault(sid, 0) + 1;
        if (count > ARMOR_STANDS_PER_GAME) {
            event.setCancelled(true);
            player.sendActionBar(MessageUtils.colorize(
                "&cЛимит стоек на игру: &e" + ARMOR_STANDS_PER_GAME + "!"));
            return;
        }
        gameArmorStands.put(sid, count);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArmorStandBreak(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof ArmorStand)) return;
        if (!(event.getDamager() instanceof Player player)) return;
        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) return;
        String sid = session.getSessionId();
        int cur = gameArmorStands.getOrDefault(sid, 0);
        if (cur > 0) gameArmorStands.put(sid, cur - 1);
    }

    // =================== Лимит взрывов ТНТ ===================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplodeLimit(EntityExplodeEvent event) {
        // Если взрывается ТНТ — проверяем сколько других ТНТ рядом взрывается одновременно
        if (!(event.getEntity() instanceof TNTPrimed)) return;
        if (!isInActiveSession(event.getLocation())) return;

        // Считаем сколько TNTPrimed в радиусе 20 блоков
        long nearbyTnt = event.getLocation().getWorld()
            .getNearbyEntities(event.getLocation(), 20, 20, 20).stream()
            .filter(e -> e instanceof TNTPrimed)
            .count();

        if (nearbyTnt > TNT_EXPLODE_MAX) {
            // Удаляем лишние ТНТ — оставляем только первые TNT_EXPLODE_MAX
            event.getLocation().getWorld()
                .getNearbyEntities(event.getLocation(), 20, 20, 20).stream()
                .filter(e -> e instanceof TNTPrimed)
                .skip(TNT_EXPLODE_MAX)
                .forEach(Entity::remove);
        }
    }

    // =================== Вспомогательные методы ===================

    private GameSession getSessionForBlock(Location loc) {
        for (GameSession session : plugin.getGameManager().getAllSessions()) {
            if (!session.isActive() || !session.isAllowBuilding()) continue;
            for (ru.capturegame.game.GameTeam team : session.getTeams()) {
                Location spawn = team.getSpawn();
                if (spawn != null && spawn.getWorld() != null
                        && spawn.getWorld().equals(loc.getWorld())) {
                    return session;
                }
            }
        }
        return null;
    }

    private boolean isInActiveSession(Location loc) {
        return getSessionForBlock(loc) != null;
    }

    private int countBlockInChunk(Chunk chunk, Material mat) {
        int count = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = chunk.getWorld().getMinHeight(); y < chunk.getWorld().getMaxHeight(); y++) {
                    if (chunk.getBlock(x, y, z).getType() == mat) count++;
                }
            }
        }
        return count;
    }

    private int countRedstoneInChunk(Chunk chunk) {
        int count = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = chunk.getWorld().getMinHeight(); y < chunk.getWorld().getMaxHeight(); y++) {
                    if (isRedstone(chunk.getBlock(x, y, z).getType())) count++;
                }
            }
        }
        return count;
    }

    private boolean isTNT(Material m) {
        return m == Material.TNT;
    }

    private boolean isRedstone(Material m) {
        return m == Material.REDSTONE_WIRE
            || m == Material.REDSTONE_TORCH
            || m == Material.REDSTONE_WALL_TORCH
            || m == Material.COMPARATOR
            || m == Material.REPEATER;
    }

    private boolean isPiston(Material m) {
        return m == Material.PISTON || m == Material.STICKY_PISTON;
    }
}
