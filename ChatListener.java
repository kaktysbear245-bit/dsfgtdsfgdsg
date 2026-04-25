package ru.capturegame.lobby;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import ru.capturegame.CapturePlugin;

import java.util.*;

/**
 * Управляет взрывами в кастомлобби.
 * ЛКМ по блоку — взрыв (радиус 3), блоки автоматически восстанавливаются через 10 секунд.
 * Блоки поставленные игроками НЕ восстанавливаются.
 */
public class ExplosionManager {

    private final CapturePlugin plugin;

    // lobbyId -> список взорванных блоков
    private final Map<String, List<ExplodedBlock>> explodedBlocks = new HashMap<>();
    // lobbyId -> блоки поставленные игроками (не восстанавливать)
    private final Map<String, Set<LocationKey>> playerPlacedBlocks = new HashMap<>();

    public ExplosionManager(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    /** ЛКМ по блоку — взрыв. Блоки автовосстанавливаются через 10 секунд. */
    public void explode(Player player, Block targetBlock, String lobbyId, boolean particles) {
        Location center = targetBlock.getLocation();
        int radius = 3;

        List<ExplodedBlock> lobbyExploded = explodedBlocks.computeIfAbsent(lobbyId, k -> new ArrayList<>());
        Set<LocationKey> playerPlaced = playerPlacedBlocks.getOrDefault(lobbyId, new HashSet<>());

        // Собираем блоки в радиусе
        List<ExplodedBlock> thisExplosion = new ArrayList<>();
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    if (x*x + y*y + z*z > radius*radius) continue;
                    Block b = center.getWorld().getBlockAt(
                        center.getBlockX() + x,
                        center.getBlockY() + y,
                        center.getBlockZ() + z
                    );
                    if (b.getType() == Material.AIR) continue;
                    if (b.getType() == Material.BEDROCK) continue;
                    if (playerPlaced.contains(new LocationKey(b.getLocation()))) continue;
                    thisExplosion.add(new ExplodedBlock(b.getLocation(), b.getBlockData().clone()));
                }
            }
        }

        // Взрываем блоки и сохраняем в общий список
        for (ExplodedBlock eb : thisExplosion) {
            eb.location.getBlock().setType(Material.AIR, false);
        }
        lobbyExploded.addAll(thisExplosion);

        // Эффекты
        center.getWorld().createExplosion(center, 0f, false, false);
        center.getWorld().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1f);

        // Анимация разлёта блоков (FallingBlock entities)
        if (particles && !thisExplosion.isEmpty()) {
            java.util.Random rnd = new java.util.Random();
            // Берём до 8 случайных блоков для анимации
            List<ExplodedBlock> sample = new ArrayList<>(thisExplosion);
            java.util.Collections.shuffle(sample, rnd);
            int limit = Math.min(8, sample.size());
            for (int i = 0; i < limit; i++) {
                ExplodedBlock eb = sample.get(i);
                if (eb.data.getMaterial() == Material.AIR) continue;
                org.bukkit.entity.FallingBlock fb = center.getWorld().spawnFallingBlock(
                    eb.location.clone().add(0.5, 0.5, 0.5), eb.data);
                fb.setVelocity(new org.bukkit.util.Vector(
                    (rnd.nextDouble() - 0.5) * 0.6,
                    0.3 + rnd.nextDouble() * 0.4,
                    (rnd.nextDouble() - 0.5) * 0.6));
                fb.setDropItem(false);
                fb.setHurtEntities(false);
                // Удаляем через 2 секунды чтобы не лежали
                final org.bukkit.entity.FallingBlock finalFb = fb;
                new BukkitRunnable() {
                    @Override public void run() {
                        if (!finalFb.isDead()) finalFb.remove();
                    }
                }.runTaskLater(plugin, 40L);
            }
        }

        // Авто-восстановление через 10 секунд
        final List<ExplodedBlock> toRestore = new ArrayList<>(thisExplosion);
        new BukkitRunnable() {
            @Override
            public void run() {
                List<ExplodedBlock> list = explodedBlocks.get(lobbyId);
                if (list != null) list.removeAll(toRestore);

                toRestore.sort(Comparator.comparingInt(b -> b.location.getBlockY()));
                new BukkitRunnable() {
                    int idx = 0;
                    @Override
                    public void run() {
                        int count = 0;
                        while (idx < toRestore.size() && count < 5) {
                            ExplodedBlock eb = toRestore.get(idx++);
                            if (eb.location.getWorld() != null)
                                eb.location.getBlock().setBlockData(eb.data, false);
                            count++;
                        }
                        if (idx >= toRestore.size()) cancel();
                    }
                }.runTaskTimer(plugin, 0L, 1L);
            }
        }.runTaskLater(plugin, 200L);
    }

    /** Регистрирует блок поставленный игроком */
    public void registerPlayerPlaced(Block block, String lobbyId) {
        playerPlacedBlocks.computeIfAbsent(lobbyId, k -> new HashSet<>())
            .add(new LocationKey(block.getLocation()));
    }

    /** Убирает блок из списка поставленных */
    public void unregisterPlayerPlaced(Block block, String lobbyId) {
        Set<LocationKey> set = playerPlacedBlocks.get(lobbyId);
        if (set != null) set.remove(new LocationKey(block.getLocation()));
    }

    /** Очистить данные лобби */
    public void clearLobby(String lobbyId) {
        explodedBlocks.remove(lobbyId);
        playerPlacedBlocks.remove(lobbyId);
    }

    public boolean hasExploded(String lobbyId) {
        List<ExplodedBlock> list = explodedBlocks.get(lobbyId);
        return list != null && !list.isEmpty();
    }

    public static class ExplodedBlock {
        public final Location location;
        public final BlockData data;
        public ExplodedBlock(Location location, BlockData data) {
            this.location = location.clone();
            this.data = data;
        }
    }

    public static class LocationKey {
        final int x, y, z;
        final String world;
        public LocationKey(Location loc) {
            this.x = loc.getBlockX();
            this.y = loc.getBlockY();
            this.z = loc.getBlockZ();
            this.world = loc.getWorld().getName();
        }
        @Override public boolean equals(Object o) {
            if (!(o instanceof LocationKey k)) return false;
            return x == k.x && y == k.y && z == k.z && world.equals(k.world);
        }
        @Override public int hashCode() {
            return Objects.hash(x, y, z, world);
        }
    }
}
