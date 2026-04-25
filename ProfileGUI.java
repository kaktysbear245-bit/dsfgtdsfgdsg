package ru.capturegame.game;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import ru.capturegame.CapturePlugin;
import ru.capturegame.utils.MessageUtils;
import ru.capturegame.utils.PlatformUtils;

import java.util.*;

/**
 * Новая система захвата точек BLOCK.
 * Игрок стоит на платформе → блоки окрашиваются в цвет его команды один за одним.
 * Захват идёт 10 секунд (9 блоков платформы 3×3).
 * Если рядом (4 блока) стоит враг — захват останавливается.
 * Если точка чужая → сначала нейтральная (белая), потом своя.
 * Захват не сбрасывается сам по себе.
 */
public class BlockCaptureManager {

    private static final int CAPTURE_TICKS = 200;  // 10 секунд = 200 тиков
    private static final int BLOCKS_COUNT  = 9;    // 3×3 платформа
    private static final int ENEMY_RADIUS  = 4;    // радиус блокировки врагом

    private final CapturePlugin plugin;
    private final GameSession session;

    // capturePointId -> текущее состояние захвата
    private final Map<String, CaptureState> states = new HashMap<>();
    private BukkitTask tickTask;

    public BlockCaptureManager(CapturePlugin plugin, GameSession session) {
        this.plugin  = plugin;
        this.session = session;
    }

    public void start() {
        tickTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 0L, 20L); // раз в секунду
    }

    public void stop() {
        if (tickTask != null) { tickTask.cancel(); tickTask = null; }
        states.clear();
    }

    private void tick() {
        for (CapturePoint cp : session.getCapturePoints()) {
            tickPoint(cp);
        }
    }

    private void tickPoint(CapturePoint cp) {
        Location center = cp.getCenter();
        World world = center.getWorld();
        if (world == null) return;

        // Собираем игроков на платформе (радиус 2 блока)
        List<Player> playersOnPoint = new ArrayList<>();
        for (UUID uid : session.getPlayerIds()) {
            Player p = Bukkit.getPlayer(uid);
            if (p == null) continue;
            Location pl = p.getLocation();
            if (!pl.getWorld().equals(world)) continue;
            double dx = Math.abs(pl.getX() - center.getX());
            double dz = Math.abs(pl.getZ() - center.getZ());
            double dy = pl.getY() - center.getY();
            if (dx <= 2 && dz <= 2 && dy >= 0 && dy <= 3) {
                playersOnPoint.add(p);
            }
        }

        if (playersOnPoint.isEmpty()) return;

        // Определяем команду захватчиков
        GameTeam capturingTeam = null;
        for (Player p : playersOnPoint) {
            GameTeam t = session.getTeamByPlayer(p.getUniqueId());
            if (t == null) continue;
            if (capturingTeam == null) { capturingTeam = t; }
            else if (!capturingTeam.getId().equals(t.getId())) {
                // Разные команды на точке — захват стопорится
                return;
            }
        }
        if (capturingTeam == null) return;

        // Проверяем врагов в радиусе ENEMY_RADIUS
        final GameTeam finalCapturing = capturingTeam;
        boolean enemyNear = session.getPlayerIds().stream().anyMatch(uid -> {
            GameTeam t = session.getTeamByPlayer(uid);
            if (t == null || t.getId().equals(finalCapturing.getId())) return false;
            Player p = Bukkit.getPlayer(uid);
            if (p == null) return false;
            return p.getLocation().getWorld().equals(world)
                && p.getLocation().distance(center) <= ENEMY_RADIUS;
        });

        if (enemyNear) {
            // Уведомляем захватчиков
            for (Player p : playersOnPoint) {
                p.sendActionBar(MessageUtils.colorize("&c⚔ Захват заблокирован — враг рядом!"));
            }
            return;
        }

        // Получаем или создаём состояние
        CaptureState state = states.computeIfAbsent(cp.getId(), k -> new CaptureState());

        // Если точка уже этой команды — ничего не делаем
        if (cp.getOwnerTeam() != null && cp.getOwnerTeam().getId().equals(capturingTeam.getId())) return;

        // Если захватывает та же команда — продвигаем прогресс
        if (!capturingTeam.getId().equals(state.capturingTeamId)) {
            // Новая команда начинает захват
            state.capturingTeamId = capturingTeam.getId();
            state.progress = 0;
            state.isNeutralizing = cp.getOwnerTeam() != null;
        }

        state.progress++;

        // Определяем сколько блоков нужно закрасить
        int stepsNeeded = state.isNeutralizing ? BLOCKS_COUNT : BLOCKS_COUNT;
        int blocksToColor = Math.min(BLOCKS_COUNT, (state.progress * BLOCKS_COUNT) / stepsNeeded);

        // Красим платформу
        Material targetMaterial;
        if (state.isNeutralizing) {
            // Сначала нейтрализуем — красим в белый
            targetMaterial = Material.WHITE_STAINED_GLASS;
            paintPartial(center, world, Material.WHITE_STAINED_GLASS, blocksToColor);
            for (Player p : playersOnPoint)
                p.sendActionBar(MessageUtils.colorize("&7⬜ Нейтрализация: " + buildBar(state.progress, stepsNeeded)));

            if (state.progress >= stepsNeeded) {
                // Нейтрализовали — теперь захватываем свою
                cp.forceNeutral();
                state.isNeutralizing = false;
                state.progress = 0;
                paintAll(center, world, Material.WHITE_STAINED_GLASS);
            }
        } else {
            // Захватываем в цвет команды
            Material glass = PlatformUtils.getGlassByColor(finalCapturing.getColor());
            paintPartial(center, world, glass, blocksToColor);
            for (Player p : playersOnPoint)
                p.sendActionBar(MessageUtils.colorize(
                    finalCapturing.getFormattedName() + " &f" + buildBar(state.progress, stepsNeeded)));

            if (state.progress >= stepsNeeded) {
                // Захвачено!
                paintAll(center, world, glass);
                cp.forceCapture(finalCapturing, playersOnPoint.get(0));
                states.remove(cp.getId());
            }
        }
    }

    /** Закрашивает первые N блоков платформы (слева направо, сверху вниз) */
    private void paintPartial(Location center, World world, Material mat, int count) {
        int x = center.getBlockX(), y = center.getBlockY() + 2, z = center.getBlockZ();
        int painted = 0;
        for (int dz = -1; dz <= 1 && painted < count; dz++) {
            for (int dx = -1; dx <= 1 && painted < count; dx++) {
                world.getBlockAt(x + dx, y, z + dz).setType(mat, false);
                painted++;
            }
        }
    }

    /** Закрашивает всю платформу */
    private void paintAll(Location center, World world, Material mat) {
        int x = center.getBlockX(), y = center.getBlockY() + 2, z = center.getBlockZ();
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                world.getBlockAt(x + dx, y, z + dz).setType(mat, false);
    }

    private String buildBar(int current, int total) {
        int filled = Math.min(10, (current * 10) / total);
        return "&a" + "█".repeat(filled) + "&8" + "█".repeat(10 - filled);
    }

    private static class CaptureState {
        String capturingTeamId = null;
        int    progress        = 0;
        boolean isNeutralizing = false;
    }
}
