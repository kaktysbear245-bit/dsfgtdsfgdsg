package ru.capturegame.game;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import ru.capturegame.CapturePlugin;
import ru.capturegame.utils.MessageUtils;
import ru.capturegame.utils.PlatformUtils;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class CapturePoint {

    private final CapturePlugin plugin;
    private final String id;
    private String name;
    private final Location center;
    private GameTeam ownerTeam = null;
    // Прогресс захвата по командам — суммарный (все игроки команды вместе)
    private final Map<String, Integer> teamCaptureProgress = new HashMap<>(); // teamId -> hits
    private GameTeam capturingTeam = null; // какая команда сейчас захватывает
    // Время последнего удара каждого игрока (для антиаутокликера)
    private final Map<UUID, Long> lastHitTime = new HashMap<>();
    // Игроки которые участвовали в текущем захвате (кликали по точке)
    private final Set<UUID> captureParticipants = new HashSet<>();
    // Таск сброса прогресса — если никто не бьёт 3 секунды
    private BukkitTask resetTask = null;
    // Антиаутокликер: минимальный интервал между ударами в мс
    private static final long MIN_HIT_INTERVAL_MS = 80;
    private BukkitTask particleTask;
    private BukkitTask pointTask;
    private int hitsToCapture;
    private GameSession session;
    private int particleTick = 0;

    public CapturePoint(CapturePlugin plugin, String id, String name, Location center) {
        this.plugin = plugin;
        this.id = id;
        this.name = name;
        this.center = center.clone();
        this.hitsToCapture = plugin.getPluginConfig2().getDefaultHitsToCapture();
    }

    public void activate(GameSession session) {
        this.session = session;
        this.ownerTeam = null;
        this.capturingTeam = null;
        teamCaptureProgress.clear();
        lastHitTime.clear();
        captureParticipants.clear();
        if (resetTask != null) { resetTask.cancel(); resetTask = null; }
        buildStructure();
        startParticleTask();
    }

    public void deactivate() {
        if (particleTask != null) { particleTask.cancel(); particleTask = null; }
        if (pointTask != null)    { pointTask.cancel();    pointTask = null; }
        if (resetTask != null)    { resetTask.cancel();    resetTask = null; }
        teamCaptureProgress.clear();
        lastHitTime.clear();
        captureParticipants.clear();
        capturingTeam = null;
        ownerTeam = null;
        session = null;
        removeStructure();
    }

    // =================== Удар ===================

    private void scheduleProgressReset() {
        if (resetTask != null) { resetTask.cancel(); resetTask = null; }
        // Через 3 секунды без ударов — сбрасываем прогресс захватывающей команды
        resetTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            resetTask = null;
            if (capturingTeam != null) {
                String tid = capturingTeam.getId();
                int prev = teamCaptureProgress.getOrDefault(tid, 0);
                teamCaptureProgress.remove(tid);
                capturingTeam = null;
                // Уведомляем всех кто был на точке
                if (session != null) {
                    for (UUID uid : new HashSet<>(captureParticipants)) {
                        Player p = Bukkit.getPlayer(uid);
                        if (p != null && session.getPlayerIds().contains(uid)) {
                            p.sendActionBar(MessageUtils.colorize("&cПрогресс захвата сброшен! (" + prev + "/" + hitsToCapture + ")"));
                            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.5f);
                        }
                    }
                    captureParticipants.clear();
                }
            }
        }, 60L); // 3 секунды
    }

    public void onHit(Player player, GameTeam playerTeam) {
        if (session == null) return;
        // Нельзя бить по своей захваченной точке
        if (ownerTeam != null && ownerTeam.getId().equals(playerTeam.getId())) return;

        UUID uuid = player.getUniqueId();
        String teamId = playerTeam.getId();

        // ── Антиаутокликер ──
        long now = System.currentTimeMillis();
        long last = lastHitTime.getOrDefault(uuid, 0L);
        if (now - last < MIN_HIT_INTERVAL_MS) return;
        lastHitTime.put(uuid, now);

        // Регистрируем игрока как участника текущего захвата
        captureParticipants.add(uuid);

        // Если точку захватывает другая команда — текущий удар добавляет прогресс СВОЕЙ команде
        // Логика: общий счётчик ударов, любая команда добивает до нужного числа
        // Когда бьёт команда A — capturingTeam = A, прогресс растёт
        // Когда бьёт команда B — capturingTeam меняется на B, прогресс продолжается с того же места
        // (т.е. A набила 5, B добивает ещё 5 — итого 10 = захват)
        if (capturingTeam != null && !capturingTeam.getId().equals(teamId)) {
            // Другая команда подхватывает захват — сбрасываем список участников
            captureParticipants.clear();
            captureParticipants.add(uuid);
            int accumulated = teamCaptureProgress.getOrDefault(capturingTeam.getId(), 0);
            teamCaptureProgress.remove(capturingTeam.getId());
            teamCaptureProgress.put(teamId, accumulated); // прогресс переходит новой команде
            capturingTeam = playerTeam;
        } else {
            capturingTeam = playerTeam;
        }

        // Добавляем удар
        int current = teamCaptureProgress.getOrDefault(teamId, 0) + 1;
        teamCaptureProgress.put(teamId, current);

        // Перезапускаем таймер сброса
        scheduleProgressReset();

        int remaining = hitsToCapture - current;
        float pct = (float) current / hitsToCapture;

        // Полоска захвата — только тому кто бьёт (не всем!)
        String barStr = buildBar(current, "&a");
        player.sendActionBar(MessageUtils.colorize(
                "&7Захват &e" + name + "&7: " + barStr + " &e" + remaining + " уд."));

        // Звук с повышением тона
        float pitch = 0.8f + (pct * 0.8f);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, pitch);

        spawnHitParticles(player, playerTeam);

        if (remaining <= 0) {
            teamCaptureProgress.remove(teamId);
            capturingTeam = null;
            captureParticipants.clear();
            if (resetTask != null) { resetTask.cancel(); resetTask = null; }
            capture(playerTeam, player);
        }
        restoreGlassCenter();
    }

    private String buildBar(int current, String fillColor) {
        float pct = Math.min(1f, (float) current / hitsToCapture);
        int filled = (int)(pct * 20);
        StringBuilder bar = new StringBuilder("&7[");
        for (int i = 0; i < 20; i++) bar.append(i < filled ? fillColor + "█" : "&8░");
        bar.append("&7]");
        return bar.toString();
    }

    private void spawnHitParticles(Player player, GameTeam team) {
        Color hitColor = getColorForTeam(team);
        Particle.DustOptions hitDust = new Particle.DustOptions(hitColor, 1.2f);
        player.getWorld().spawnParticle(Particle.DUST, center.clone().add(0, 3, 0), 12, 0.3, 0.3, 0.3, 0, hitDust);
        player.getWorld().spawnParticle(Particle.CRIT, center.clone().add(0, 2.5, 0), 5, 0.2, 0.2, 0.2, 0.1);
    }

    // =================== Захват ===================

    private void capture(GameTeam team, Player capturer) {
        ownerTeam = team;
        paintGlass(PlatformUtils.getGlassByColor(team.getColor()));
        restoreGlassCenter();

        // Сообщение
        session.broadcastSystem("&a" + team.getFormattedName() + " &aзахватила точку &e" + name + "&a!");

        // Только звук — title убран по запросу (захват показывается только в чате)
        for (UUID uid : session.getPlayerIds()) {
            Player p = Bukkit.getPlayer(uid);
            if (p != null) {
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.2f);
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.5f);
            }
        }

        // Взрыв частиц на точке
        Color c = getColorForTeam(team);
        Particle.DustOptions big = new Particle.DustOptions(c, 2.5f);
        Particle.DustOptions med = new Particle.DustOptions(c, 1.5f);
        World w = center.getWorld();
        Location top = center.clone().add(0, 3, 0);

        w.spawnParticle(Particle.DUST, top, 120, 1.5, 1.5, 1.5, 0, big);
        w.spawnParticle(Particle.FIREWORK, top, 30, 1.0, 1.0, 1.0, 0.15);
        w.spawnParticle(Particle.END_ROD, top, 50, 0.8, 0.8, 0.8, 0.1);
        w.spawnParticle(Particle.TOTEM_OF_UNDYING, top, 20, 0.5, 0.5, 0.5, 0.1);

        // Расширяющееся кольцо через 5 тиков
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (center.getWorld() == null) return;
            for (int i = 0; i < 36; i++) {
                double a = Math.toRadians(i * 10);
                double r = 4.0;
                Location ring = center.clone().add(Math.cos(a)*r, 2, Math.sin(a)*r);
                center.getWorld().spawnParticle(Particle.DUST, ring, 3, 0, 0, 0, 0, big);
                center.getWorld().spawnParticle(Particle.END_ROD, ring, 1, 0, 0, 0, 0.05);
            }
        }, 5L);

        startPointTask();
        spawnCaptureSpiral(team);
        // Персональный эффект захватчика
        if (capturer != null) {
            plugin.getEffectsManager().applyCaptureEffect(capturer, center);
        }
    }

    private void spawnCaptureSpiral(GameTeam team) {
        World w = center.getWorld();
        if (w == null) return;

        Color c = getColorForTeam(team);
        Particle.DustOptions dust      = new Particle.DustOptions(c, 1.4f);
        Particle.DustOptions dustSmall = new Particle.DustOptions(c, 0.8f);

        // Спираль поднимается 20 блоков за 40 тиков (2 сек)
        // Каждый тик = +0.5 блока по Y, 2 оборота по спирали
        final int TOTAL_TICKS = 120;  // 6 сек подъёма
        final int STAY_TICKS  = 100;  // 5 сек стоит после подъёма
        final double SPEED    = 60.0 / TOTAL_TICKS; // блоков/тик
        final double RADIUS   = 0.5;

        final int[] tick = {0};
        final org.bukkit.scheduler.BukkitTask[] taskHolder = {null};

        // Фаза 1: анимированный подъём
        taskHolder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (session == null || !session.isActive() || w != center.getWorld()) {
                taskHolder[0].cancel();
                return;
            }

            double currentY = tick[0] * SPEED;

            // На каждом тике рисуем несколько точек спирали вокруг текущей высоты
            for (int i = 0; i < 8; i++) {
                double progress = currentY + i * 0.15;
                if (progress > 60) break;
                double angle = progress * Math.PI * 2.5; // 2.5 оборота на 60 блоков
                double x = Math.cos(angle) * RADIUS;
                double z = Math.sin(angle) * RADIUS;
                Location loc = center.clone().add(x, progress, z);
                w.spawnParticle(Particle.DUST, loc, 2, 0.05, 0.05, 0.05, 0, dust);

                // Обратная спираль (симметричная)
                double angle2 = progress * Math.PI * 2.5 + Math.PI;
                double x2 = Math.cos(angle2) * RADIUS;
                double z2 = Math.sin(angle2) * RADIUS;
                Location loc2 = center.clone().add(x2, progress, z2);
                w.spawnParticle(Particle.DUST, loc2, 2, 0.05, 0.05, 0.05, 0, dustSmall);
            }

            tick[0]++;
            if (tick[0] >= TOTAL_TICKS) {
                taskHolder[0].cancel();

                // Фаза 2: спираль стоит 5 сек — рисуем статично каждые 2 тика
                final int[] stayTick = {0};
                final org.bukkit.scheduler.BukkitTask[] stayHolder = {null};
                stayHolder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                    if (session == null || !session.isActive()) { stayHolder[0].cancel(); return; }
                    for (int j = 0; j <= 180; j++) {
                        double progress = j * (60.0 / 180);
                        double angle = progress * Math.PI * 2.5;
                        double x = Math.cos(angle) * RADIUS;
                        double z = Math.sin(angle) * RADIUS;
                        w.spawnParticle(Particle.DUST,
                            center.clone().add(x, progress, z), 1, 0, 0, 0, 0, dust);

                        double angle2 = angle + Math.PI;
                        w.spawnParticle(Particle.DUST,
                            center.clone().add(Math.cos(angle2)*RADIUS, progress, Math.sin(angle2)*RADIUS),
                            1, 0, 0, 0, 0, dustSmall);
                    }
                    stayTick[0] += 2;
                    if (stayTick[0] >= STAY_TICKS) stayHolder[0].cancel();
                }, 0L, 2L);
            }
        }, 0L, 1L);
    }

    private void startPointTask() {
        if (pointTask != null) pointTask.cancel();
        pointTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (session != null && ownerTeam != null && session.isActive()) {
                ownerTeam.addPoints(session.getPointsPerSecond());
                session.checkWinCondition();
            }
        }, 20L, 20L);
    }

    // =================== Частицы ===================

    private void startParticleTask() {
        if (particleTask != null) particleTask.cancel();
        particleTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            particleTick++;
            spawnParticles();
        }, 0L, 10L);  // каждые 10 тиков = 2 раза в секунду
    }

    private void spawnParticles() {
        World w = center.getWorld();
        if (w == null) return;

        Color color = ownerTeam != null ? getColorForTeam(ownerTeam) : Color.WHITE;
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.2f);

        double baseY = center.getY() + 2;
        double time  = particleTick * 0.2;
        double cx    = center.getBlockX() + 0.5;
        double cz    = center.getBlockZ() + 0.5;

        // Одно медленно вращающееся кольцо по периметру стекла
        for (int i = 0; i < 8; i++) {
            double a = time + (Math.PI * 2 / 8) * i;
            double r = 1.6;
            w.spawnParticle(Particle.DUST,
                new Location(w, cx + Math.cos(a)*r, baseY + 0.8, cz + Math.sin(a)*r),
                1, 0, 0, 0, 0, dust);
        }

    }

    // =================== Структура ===================

    private void buildStructure() {
        World w = center.getWorld();
        if (w == null) return;
        int x = center.getBlockX(), y = center.getBlockY(), z = center.getBlockZ();
        // Слой 0: железные блоки
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                w.getBlockAt(x+dx, y, z+dz).setType(Material.IRON_BLOCK);
        // Слой 1: маяк по центру
        w.getBlockAt(x, y+1, z).setType(Material.BEACON);
        // Слой 2: стекло только там где НЕ воздух (не ломаем существующие блоки вокруг)
        // Центральный блок — всегда стекло
        w.getBlockAt(x, y+2, z).setType(Material.WHITE_STAINED_GLASS);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue; // центр уже поставили
                org.bukkit.block.Block b = w.getBlockAt(x+dx, y+2, z+dz);
                if (b.getType() == Material.AIR || b.getType() == Material.CAVE_AIR) {
                    b.setType(Material.WHITE_STAINED_GLASS);
                }
            }
        }
    }

    private void removeStructure() {
        World w = center.getWorld();
        if (w == null) return;
        int x = center.getBlockX(), y = center.getBlockY(), z = center.getBlockZ();
        for (int dy = 0; dy <= 2; dy++)
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    w.getBlockAt(x+dx, y+dy, z+dz).setType(Material.AIR);
    }

    private void paintGlass(Material glass) {
        World w = center.getWorld();
        if (w == null) return;
        int x = center.getBlockX(), y = center.getBlockY(), z = center.getBlockZ();
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                w.getBlockAt(x+dx, y+2, z+dz).setType(glass);
    }

    private void restoreGlassCenter() {
        World w = center.getWorld();
        if (w == null) return;
        Material glass = ownerTeam != null
                ? PlatformUtils.getGlassByColor(ownerTeam.getColor())
                : Material.WHITE_STAINED_GLASS;
        Block top = w.getBlockAt(center.getBlockX(), center.getBlockY()+2, center.getBlockZ());
        if (top.getType() != glass) top.setType(glass);
    }

    /** Принудительно делает точку нейтральной (для BLOCK режима) */
    public void forceNeutral() {
        ownerTeam = null;
        capturingTeam = null;
        teamCaptureProgress.clear();
        captureParticipants.clear();
        paintGlass(org.bukkit.Material.WHITE_STAINED_GLASS);
        session.broadcastSystem("&7Точка &e" + name + " &7стала &fнейтральной&7!");
    }

    /** Принудительно захватывает точку командой (для BLOCK режима) */
    public void forceCapture(GameTeam team, org.bukkit.entity.Player capturer) {
        capture(team, capturer);
    }

    public GameTeam getOwnerTeam() { return ownerTeam; }

    // =================== Утилиты ===================

    private Color getColorForTeam(GameTeam team) {
        return switch (team.getColor().toUpperCase()) {
            case "RED"              -> Color.RED;
            case "GREEN", "LIME"    -> Color.GREEN;
            case "BLUE"             -> Color.BLUE;
            case "YELLOW"           -> Color.YELLOW;
            case "CYAN"             -> Color.AQUA;
            case "PURPLE"           -> Color.PURPLE;
            case "PINK", "MAGENTA"  -> Color.FUCHSIA;
            case "ORANGE"           -> Color.ORANGE;
            default                 -> Color.WHITE;
        };
    }

    // Поиск точки по стеклянному слою Y+2
    public Location getCenter() { return center; }
    public String getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public GameTeam getOwnerTeam() { return ownerTeam; }
    public int getHitsToCapture() { return hitsToCapture; }
    public void setHitsToCapture(int v) { this.hitsToCapture = v; }
}
