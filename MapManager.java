package ru.capturegame.listeners;

import org.bukkit.*;
import org.bukkit.World;
import ru.capturegame.utils.MessageUtils;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.*;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameSession;
import ru.capturegame.game.GameTeam;
import ru.capturegame.game.CapturePoint;

import java.util.*;

public class GameListener implements Listener {

    private final CapturePlugin plugin;

    // sessionId -> список изменённых блоков для восстановления
    // Храним: Location -> оригинальный BlockData (до изменения)
    private final Map<String, Map<Location, BlockData>> blockSnapshots = new HashMap<>();

    // sessionId -> блоки ПОСТАВЛЕННЫЕ игроками (не восстанавливаются после взрыва)
    private final Map<String, Set<Location>> playerPlacedBlocks = new HashMap<>();

    public GameListener(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    // =================== Урон между союзниками ===================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;

        // Определяем атакующего — может быть прямой игрок или стрела
        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof org.bukkit.entity.Arrow arrow
                && arrow.getShooter() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof org.bukkit.entity.Projectile proj
                && proj.getShooter() instanceof Player p) {
            attacker = p;
        }
        if (attacker == null) return;

        GameSession session = plugin.getGameManager().getSessionByPlayer(victim.getUniqueId());
        if (session == null) return;
        GameTeam vt = session.getTeamByPlayer(victim.getUniqueId());
        GameTeam at = session.getTeamByPlayer(attacker.getUniqueId());
        // Отменяем урон тиммейтам (мечом, луком, любым снарядом)
        if (vt != null && at != null && vt.getId().equals(at.getId())) event.setCancelled(true);
    }

    // Локации смерти для режима наблюдателя
    private final java.util.Map<java.util.UUID, Location> deathLocations = new java.util.HashMap<>();
    // Killstreak: uuid -> текущая серия убийств в этой игре
    private final java.util.Map<java.util.UUID, Integer> killStreaks = new java.util.HashMap<>();

    // =================== Смерть ===================

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) return;

        // Сохраняем точку смерти
        deathLocations.put(player.getUniqueId(), player.getLocation().clone());

        // Убираем экран смерти и дроп
        event.setKeepInventory(true);
        event.getDrops().clear();
        event.setKeepLevel(true);
        event.setDroppedExp(0);
        event.deathMessage(null);

        // Анимация и звук смерти
        Location loc = player.getLocation().clone().add(0, 1, 0);
        World w = loc.getWorld();
        if (w != null) {
            w.spawnParticle(Particle.EXPLOSION, loc, 1);
            w.spawnParticle(Particle.CLOUD, loc, 12, 0.3, 0.3, 0.3, 0.04);
            w.spawnParticle(Particle.TOTEM_OF_UNDYING, loc, 20, 0.3, 0.4, 0.3, 0.18);
            // Звуки смерти из конфига
            try {
                Sound s1 = Sound.valueOf(plugin.getPluginConfig2().getDeathSound1());
                w.playSound(loc, s1, plugin.getPluginConfig2().getDeathSound1Volume(),
                                     plugin.getPluginConfig2().getDeathSound1Pitch());
            } catch (Exception ignored) {}
            try {
                Sound s2 = Sound.valueOf(plugin.getPluginConfig2().getDeathSound2());
                w.playSound(loc, s2, plugin.getPluginConfig2().getDeathSound2Volume(),
                                     plugin.getPluginConfig2().getDeathSound2Pitch());
            } catch (Exception ignored) {}
        }

        // Ищем убийцу: сначала ванильный killer, затем fallback на ability_last_damager
        org.bukkit.entity.Entity killer = player.getKiller();
        Player killerPlayer = null;
        if (killer instanceof Player kp) {
            killerPlayer = kp;
        } else if (player.hasMetadata("ability_last_damager")) {
            try {
                String ownerUuidStr = player.getMetadata("ability_last_damager").get(0).asString();
                Player abilityOwner = Bukkit.getPlayer(java.util.UUID.fromString(ownerUuidStr));
                if (abilityOwner != null && abilityOwner.isOnline()) {
                    killerPlayer = abilityOwner;
                }
            } catch (Exception ignored) {}
        }
        player.removeMetadata("ability_last_damager", plugin);

        String deathMsg;
        if (killerPlayer != null) {
            GameTeam killerTeam = session.getTeamByPlayer(killerPlayer.getUniqueId());
            String killerName = killerTeam != null
                    ? killerTeam.getFormattedName() + " &f" + killerPlayer.getName()
                    : "&f" + killerPlayer.getName();
            GameTeam victimTeam = session.getTeamByPlayer(player.getUniqueId());
            String victimName = victimTeam != null
                    ? victimTeam.getFormattedName() + " &f" + player.getName()
                    : "&f" + player.getName();
            deathMsg = "&c☠ " + victimName + " &7убит(а) игроком " + killerName;
        } else {
            GameTeam victimTeam = session.getTeamByPlayer(player.getUniqueId());
            String victimName = victimTeam != null
                    ? victimTeam.getFormattedName() + " &f" + player.getName()
                    : "&f" + player.getName();
            deathMsg = "&c☠ " + victimName + " &7погиб(ла)";
        }
        session.broadcastSystem(deathMsg);

        // Статистика смертей
        plugin.getStatsManager().add(player.getUniqueId(), player.getName(),
                ru.capturegame.stats.StatsManager.StatType.DEATHS, 1);
        // Статистика убийств для убийцы
        final Player finalKillerPlayer = killerPlayer;
        if (finalKillerPlayer != null) {
            plugin.getStatsManager().add(finalKillerPlayer.getUniqueId(), finalKillerPlayer.getName(),
                    ru.capturegame.stats.StatsManager.StatType.KILLS, 1);

            // Очки команде за килл
            int killPts = session.getKillPoints();
            if (killPts > 0) {
                GameTeam killerTeam = session.getTeamByPlayer(finalKillerPlayer.getUniqueId());
                if (killerTeam != null) {
                    killerTeam.addPoints(killPts);
                    finalKillerPlayer.sendActionBar(MessageUtils.colorize(
                            "&a+" + killPts + " &7очков команде за килл!"));
                    session.checkWinCondition();
                }
            }

            // Звук убийства — каждый килл
            plugin.getEffectsManager().applyKillSound(finalKillerPlayer);

            // Восстановление кита (скрытое от игрока)
            if (session.onKillForKitRestore(finalKillerPlayer.getUniqueId())) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!finalKillerPlayer.isOnline() || !session.isActive()) return;
                    if (session.isCustomClassesEnabled()) {
                        plugin.getCustomClassListener().onPlayerRespawnWithClass(finalKillerPlayer);
                    } else {
                        session.giveKit(finalKillerPlayer);
                    }
                    // Применяем раскладку если есть
                    String kn = session.getKitName();
                    if (kn != null && !kn.isEmpty()) {
                        plugin.getLayoutEditorGUI().applyKitLayout(finalKillerPlayer, kn);
                    }
                }, 1L);
            }

            // Killstreak
            int streak = killStreaks.merge(finalKillerPlayer.getUniqueId(), 1, Integer::sum);
            handleKillstreak(finalKillerPlayer, session, streak);
            if (streak == 3 || streak == 5 || streak == 10 || (streak > 10 && (streak - 10) % 5 == 0)) {
                plugin.getEffectsManager().applyKillstreakEffect(finalKillerPlayer, streak);
            }
        }
        plugin.getStatsManager().save();

        // Сбрасываем серию убийств погибшего
        killStreaks.remove(player.getUniqueId());
        // Сбрасываем счётчик восстановления кита погибшего
        session.resetKitRestoreCounter(player.getUniqueId());

        // Эффект смерти
        plugin.getEffectsManager().applyDeathEffect(player);
        session.onPlayerDeath(player);
    }

    // =================== Респавн ===================

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) return;

        GameTeam team = session.getTeamByPlayer(player.getUniqueId());

        // Респавним на точку смерти чтобы наблюдать оттуда
        Location deathLoc = deathLocations.getOrDefault(player.getUniqueId(),
                team != null && team.getSpawn() != null ? team.getSpawn() : player.getLocation());
        event.setRespawnLocation(deathLoc);

        // Через 1 тик переводим в режим наблюдателя и запускаем таймер
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            player.setGameMode(GameMode.SPECTATOR);
            deathLocations.remove(player.getUniqueId());

            int[] countdown = {session.getRespawnSeconds()};
            org.bukkit.scheduler.BukkitTask[] holder = {null};
            holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!player.isOnline() || !session.isActive()) {
                    holder[0].cancel();
                    return;
                }
                if (countdown[0] <= 0) {
                    holder[0].cancel();
                    doRespawn(player, session, team);
                    return;
                }
                player.sendActionBar(MessageUtils.colorize("&cВозрождение через: &e" + countdown[0] + " сек."));
                countdown[0]--;
            }, 0L, 20L);
        }, 1L);
    }

    private void doRespawn(Player player, GameSession session, GameTeam team) {
        player.setGameMode(GameMode.SURVIVAL);

        if (team != null && team.getSpawn() != null) {
            player.teleport(team.getSpawn());
        }

        if (session.getRespawnMode() == GameSession.RespawnMode.RESPAWN) {
            player.getInventory().clear();
            if (session.isCustomClassesEnabled()) {
                // При кастомных классах — выдаём кит нужного класса (включая суммонера и всех остальных)
                plugin.getCustomClassListener().onPlayerRespawnWithClass(player);
            } else {
                session.giveKit(player);
            }
        }
        // Scoreboard назначаем сразу, GLOWING — через 5 тиков после телепорта
        // (teleport() сбрасывает entity на клиенте, нужно подождать)
        session.applyTeamScoreboardPublic(player);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || !session.isActive()) return;
            session.applyTeamScoreboardPublic(player); // ещё раз после телепорта
        }, 5L);

        // Анимация появления
        Location loc = player.getLocation();
        World w = loc.getWorld();
        if (w != null) {
            w.spawnParticle(Particle.TOTEM_OF_UNDYING, loc.clone().add(0,1,0), 25, 0.3, 0.5, 0.3, 0.12);
            w.spawnParticle(Particle.END_ROD, loc.clone().add(0,1,0), 10, 0.2, 0.7, 0.2, 0.08);
            // Кольцо цвета команды
            Color teamColor = getTeamParticleColor(team);
            Particle.DustOptions dust = new Particle.DustOptions(teamColor, 1.5f);
            for (int i = 0; i < 12; i++) {
                double a = Math.toRadians(30 * i);
                w.spawnParticle(Particle.DUST,
                        loc.clone().add(Math.cos(a)*1.5, 0.1, Math.sin(a)*1.5),
                        2, 0, 0, 0, 0, dust);
            }
            w.playSound(loc, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.2f);
            w.playSound(loc, Sound.BLOCK_BEACON_POWER_SELECT, 0.5f, 1.5f);
        }
        player.sendActionBar(MessageUtils.colorize("&aВы возродились!"));
    }

    private void handleKillstreak(Player killer, ru.capturegame.game.GameSession session, int streak) {
        Location loc = killer.getLocation();
        World w = loc.getWorld();

        if (streak == 3) {
            // Тройное убийство — DRAGON_BREATH
            session.broadcastSystem("&4☠ &f" + killer.getName() + " &cнабирает тройной киллстрик!");
            if (w != null) {
                w.spawnParticle(Particle.DRAGON_BREATH, loc.clone().add(0,1,0), 80, 0.5, 0.5, 0.5, 0.05);
                w.playSound(loc, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1.2f);
            }

        } else if (streak == 5) {
            // 5 убийств — FIREWORK + звук дракона
            session.broadcastSystem("&6✦ &f" + killer.getName() + " &6на волне убийств! &e✦5");
            if (w != null) {
                w.spawnParticle(Particle.FIREWORK, loc.clone().add(0,1,0), 60, 0.5, 0.8, 0.5, 0.2);
                w.spawnParticle(Particle.TOTEM_OF_UNDYING, loc.clone().add(0,1,0), 40, 0.3, 0.5, 0.3, 0.15);
                w.playSound(loc, Sound.ENTITY_ENDER_DRAGON_FLAP, 0.8f, 0.8f);
                w.playSound(loc, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 1f);
            }

        } else if (streak == 10) {
            // 10 убийств — EXPLOSION + молния
            session.broadcastSystem("&c&l☠ &f" + killer.getName() + " &c&lНЕУДЕРЖИМ! &4✦10");
            if (w != null) {
                w.spawnParticle(Particle.EXPLOSION, loc.clone().add(0,1,0), 3, 0.5, 0.5, 0.5, 0);
                w.spawnParticle(Particle.FIREWORK, loc.clone().add(0,1,0), 100, 1.0, 1.0, 1.0, 0.3);
                w.strikeLightningEffect(loc);
                w.playSound(loc, Sound.ENTITY_ENDER_DRAGON_DEATH, 0.5f, 1.0f);
                w.playSound(loc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1f, 0.8f);
            }

        } else if (streak > 10 && (streak - 10) % 5 == 0) {
            // Каждые 5 убийств после 10 — тот же стиль что и 10
            session.broadcastSystem("&c&l☠ &f" + killer.getName() + " &cпродолжает доминировать! &4✦" + streak);
            if (w != null) {
                w.spawnParticle(Particle.EXPLOSION, loc.clone().add(0,1,0), 2, 0.5, 0.5, 0.5, 0);
                w.spawnParticle(Particle.FIREWORK, loc.clone().add(0,1,0), 80, 1.0, 1.0, 1.0, 0.25);
                w.strikeLightningEffect(loc);
                w.playSound(loc, Sound.ENTITY_ENDER_DRAGON_DEATH, 0.5f, 1.0f);
                w.playSound(loc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1f, 0.8f);
            }
        }
    }

    private Color getTeamParticleColor(GameTeam team) {
        if (team == null) return Color.WHITE;
        return switch (team.getColor().toUpperCase()) {
            case "RED"              -> Color.RED;
            case "GREEN", "LIME"    -> Color.GREEN;
            case "BLUE"             -> Color.BLUE;
            case "YELLOW", "GOLD"   -> Color.YELLOW;
            case "CYAN"             -> Color.AQUA;
            case "PURPLE","MAGENTA" -> Color.PURPLE;
            case "PINK"             -> Color.FUCHSIA;
            case "ORANGE"           -> Color.ORANGE;
            default                 -> Color.WHITE;
        };
    }

    // =================== Блоки ===================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) return;

        if (!session.isAllowBuilding()) {
            event.setCancelled(true);
            player.sendActionBar(MessageUtils.colorize("&cСтроительство запрещено в этой игре!"));
            return;
        }

        Block block = event.getBlock();

        // Радиус защиты точек захвата (блоки)
        int radius = plugin.getPluginConfig2().getDefaultBlockProtectRadius();
        if (radius > 0) {
            for (CapturePoint cp : session.getCapturePoints()) {
                if (isInRadius(block.getLocation(), cp.getCenter(), radius)) {
                    event.setCancelled(true);
                    player.sendActionBar(MessageUtils.colorize("&cНельзя ломать блоки рядом с точкой захвата!"));
                    return;
                }
            }
        }

        // Радиус защиты спавнов команд (блоки)
        int spawnRadius = plugin.getPluginConfig2().getSpawnProtectRadius();
        if (spawnRadius > 0) {
            for (GameTeam team : session.getTeams()) {
                Location spawn = team.getSpawn();
                if (spawn == null || spawn.getWorld() == null) continue;
                if (!spawn.getWorld().equals(block.getWorld())) continue;
                if (isInRadius(block.getLocation(), spawn, spawnRadius)) {
                    event.setCancelled(true);
                    player.sendActionBar(MessageUtils.colorize("&cНельзя ломать блоки рядом со спавном!"));
                    return;
                }
            }
        }

        // Запоминаем оригинальный блок для восстановления
        Location loc = block.getLocation();
        blockSnapshots
            .computeIfAbsent(session.getSessionId(), k -> new LinkedHashMap<>())
            .putIfAbsent(loc, block.getBlockData().clone());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) return;

        if (!session.isAllowBuilding()) {
            event.setCancelled(true);
            player.sendActionBar(MessageUtils.colorize("&cСтроительство запрещено в этой игре!"));
            return;
        }

        Block block = event.getBlock();

        // Радиус защиты точек захвата (блоки)
        int radius = plugin.getPluginConfig2().getDefaultBlockProtectRadius();
        if (radius > 0) {
            for (CapturePoint cp : session.getCapturePoints()) {
                if (isInRadius(block.getLocation(), cp.getCenter(), radius)) {
                    event.setCancelled(true);
                    player.sendActionBar(MessageUtils.colorize("&cНельзя ставить блоки рядом с точкой захвата!"));
                    return;
                }
            }
        }

        // Радиус защиты спавнов команд (блоки)
        int spawnRadius = plugin.getPluginConfig2().getSpawnProtectRadius();
        if (spawnRadius > 0) {
            for (GameTeam team : session.getTeams()) {
                Location spawn = team.getSpawn();
                if (spawn == null || spawn.getWorld() == null) continue;
                if (!spawn.getWorld().equals(block.getWorld())) continue;
                if (isInRadius(block.getLocation(), spawn, spawnRadius)) {
                    event.setCancelled(true);
                    player.sendActionBar(MessageUtils.colorize("&cНельзя ставить блоки рядом со спавном!"));
                    return;
                }
            }
        }

        // Запоминаем что на этом месте было до постановки (воздух) — для восстановления
        Location loc = block.getLocation();
        blockSnapshots
            .computeIfAbsent(session.getSessionId(), k -> new LinkedHashMap<>())
            .putIfAbsent(loc, Bukkit.createBlockData(Material.AIR));

        // Помечаем как поставленный игроком
        playerPlacedBlocks
            .computeIfAbsent(session.getSessionId(), k -> new HashSet<>())
            .add(loc);
    }

    // =================== Взаимодействие с блоками ===================

    /** Список типов блоков, взаимодействие с которыми может изменить мир */
    private static final Set<Material> WORLD_INTERACT_BLOCKS = new HashSet<>(Arrays.asList(
        // Двери, люки, калитки
        Material.OAK_DOOR, Material.SPRUCE_DOOR, Material.BIRCH_DOOR,
        Material.JUNGLE_DOOR, Material.ACACIA_DOOR, Material.DARK_OAK_DOOR,
        Material.MANGROVE_DOOR, Material.CHERRY_DOOR, Material.BAMBOO_DOOR,
        Material.IRON_DOOR,
        Material.OAK_TRAPDOOR, Material.SPRUCE_TRAPDOOR, Material.BIRCH_TRAPDOOR,
        Material.JUNGLE_TRAPDOOR, Material.ACACIA_TRAPDOOR, Material.DARK_OAK_TRAPDOOR,
        Material.MANGROVE_TRAPDOOR, Material.CHERRY_TRAPDOOR, Material.BAMBOO_TRAPDOOR,
        Material.IRON_TRAPDOOR,
        Material.OAK_FENCE_GATE, Material.SPRUCE_FENCE_GATE, Material.BIRCH_FENCE_GATE,
        Material.JUNGLE_FENCE_GATE, Material.ACACIA_FENCE_GATE, Material.DARK_OAK_FENCE_GATE,
        Material.MANGROVE_FENCE_GATE, Material.CHERRY_FENCE_GATE, Material.BAMBOO_FENCE_GATE,
        // Рычаги и кнопки
        Material.LEVER,
        Material.STONE_BUTTON, Material.OAK_BUTTON, Material.SPRUCE_BUTTON,
        Material.BIRCH_BUTTON, Material.JUNGLE_BUTTON, Material.ACACIA_BUTTON,
        Material.DARK_OAK_BUTTON, Material.MANGROVE_BUTTON, Material.CHERRY_BUTTON,
        Material.BAMBOO_BUTTON, Material.POLISHED_BLACKSTONE_BUTTON,
        // Другие блоки влияющие на мир
        Material.DISPENSER, Material.DROPPER, Material.HOPPER,
        Material.PISTON, Material.STICKY_PISTON,
        Material.POWERED_RAIL, Material.DETECTOR_RAIL, Material.ACTIVATOR_RAIL,
        Material.TNT, Material.RESPAWN_ANCHOR,
        Material.DAYLIGHT_DETECTOR, Material.COMPARATOR, Material.REPEATER,
        Material.CAULDRON, Material.WATER_CAULDRON, Material.LAVA_CAULDRON,
        Material.POWDER_SNOW_CAULDRON,
        Material.FARMLAND, Material.DIRT_PATH,
        Material.COMPOSTER,
        Material.NOTE_BLOCK, Material.JUKEBOX,
        Material.TARGET, Material.SCULK_SENSOR, Material.CALIBRATED_SCULK_SENSOR
    ));

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        // Только основная рука
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) return;
        if (session.isAllowBuilding()) return; // если стройка разрешена — всё можно

        Block block = event.getClickedBlock();
        if (block == null) return;
        if (!WORLD_INTERACT_BLOCKS.contains(block.getType())) return;

        // Сохраняем текущее состояние блока до взаимодействия (для восстановления)
        Location loc = block.getLocation();
        Map<Location, BlockData> snap = blockSnapshots.computeIfAbsent(session.getSessionId(), k -> new LinkedHashMap<>());
        snap.putIfAbsent(loc, block.getBlockData().clone());

        event.setCancelled(true);
        player.sendActionBar(MessageUtils.colorize("&cВзаимодействие с блоками запрещено!"));
    }

    // =================== Взрывы ===================

    /** Определяет источник взрыва и проверяет, нужно ли его отменить */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        Entity entity = event.getEntity();
        Location explodeLoc = event.getLocation();

        // Все активные сессии
        for (GameSession session : plugin.getGameManager().getAllSessions()) {
            if (!session.isActive()) continue;

            // Проверяем запрет взрыва около спавнов
            int spawnRadius = plugin.getPluginConfig2().getSpawnProtectRadius();
            if (spawnRadius > 0) {
                for (GameTeam team : session.getTeams()) {
                    Location spawn = team.getSpawn();
                    if (spawn == null || spawn.getWorld() == null) continue;
                    if (!spawn.getWorld().equals(explodeLoc.getWorld())) continue;
                    if (isInRadius(explodeLoc, spawn, spawnRadius)) {
                        // Отменяем взрывные сущности (кристалл, вагонетка, ТНТ, якорь)
                        if (isExplosiveMob(entity)) entity.remove();
                        event.blockList().clear();
                        event.setCancelled(true);
                        return;
                    }
                }
            }

            // Проверяем запрет взрыва около точек захвата
            int cpRadius = plugin.getPluginConfig2().getCapturePointExplosionRadius();
            if (cpRadius > 0) {
                for (CapturePoint cp : session.getCapturePoints()) {
                    if (isInRadius(explodeLoc, cp.getCenter(), cpRadius)) {
                        if (isExplosiveMob(entity)) entity.remove();
                        event.blockList().clear();
                        event.setCancelled(true);
                        return;
                    }
                }
            }

            // Взрыв разрешён — снапшотируем блоки и разрешаем их восстановление
            handleExplosionBlocks(session, event.blockList());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        Location explodeLoc = event.getBlock().getLocation();

        for (GameSession session : plugin.getGameManager().getAllSessions()) {
            if (!session.isActive()) continue;

            int spawnRadius = plugin.getPluginConfig2().getSpawnProtectRadius();
            if (spawnRadius > 0) {
                for (GameTeam team : session.getTeams()) {
                    Location spawn = team.getSpawn();
                    if (spawn == null || spawn.getWorld() == null) continue;
                    if (!spawn.getWorld().equals(explodeLoc.getWorld())) continue;
                    if (isInRadius(explodeLoc, spawn, spawnRadius)) {
                        event.blockList().clear();
                        event.setCancelled(true);
                        return;
                    }
                }
            }

            int cpRadius = plugin.getPluginConfig2().getCapturePointExplosionRadius();
            if (cpRadius > 0) {
                for (CapturePoint cp : session.getCapturePoints()) {
                    if (isInRadius(explodeLoc, cp.getCenter(), cpRadius)) {
                        event.blockList().clear();
                        event.setCancelled(true);
                        return;
                    }
                }
            }

            handleExplosionBlocks(session, event.blockList());
        }
    }

    /** Запрещаем поджигание блоков (кремень + огниво и т.п.) если стройка запрещена */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockIgnite(BlockIgniteEvent event) {
        if (event.getPlayer() == null) return;
        Player player = event.getPlayer();
        GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) return;
        if (!session.isAllowBuilding()) {
            event.setCancelled(true);
        }
    }

    /** Запрещаем спавн взрывных сущностей (кристаллы, якоря) если игра активна в защищённой зоне */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntitySpawn(EntitySpawnEvent event) {
        Entity entity = event.getEntity();
        if (!isExplosiveMob(entity)) return;

        Location loc = entity.getLocation();
        for (GameSession session : plugin.getGameManager().getAllSessions()) {
            if (!session.isActive()) continue;

            int spawnRadius = plugin.getPluginConfig2().getSpawnProtectRadius();
            if (spawnRadius > 0) {
                for (GameTeam team : session.getTeams()) {
                    Location spawn = team.getSpawn();
                    if (spawn == null || spawn.getWorld() == null) continue;
                    if (!spawn.getWorld().equals(loc.getWorld())) continue;
                    if (isInRadius(loc, spawn, spawnRadius)) {
                        event.setCancelled(true);
                        return;
                    }
                }
            }

            int cpRadius = plugin.getPluginConfig2().getCapturePointExplosionRadius();
            if (cpRadius > 0) {
                for (CapturePoint cp : session.getCapturePoints()) {
                    if (isInRadius(loc, cp.getCenter(), cpRadius)) {
                        event.setCancelled(true);
                        return;
                    }
                }
            }
        }
    }

    /** Возвращает true если сущность взрывная (ТНТ, кристалл, якорь, вагонетка ТНТ) */
    private boolean isExplosiveMob(Entity entity) {
        return entity instanceof TNTPrimed
            || entity instanceof ExplosiveMinecart
            || entity instanceof EnderCrystal
            || entity instanceof Creeper
            || entity instanceof WitherSkull
            || entity instanceof Wither
            || entity instanceof Fireball;
    }

    /**
     * Обрабатывает список блоков от взрыва в рамках сессии:
     * — блоки поставленные игроками взрываются (убираем из снапшота)
     * — остальные снапшотируем для восстановления
     */
    private void handleExplosionBlocks(GameSession session, List<Block> exploded) {
        if (exploded.isEmpty()) return;
        Set<Location> placed = playerPlacedBlocks.getOrDefault(session.getSessionId(), new HashSet<>());
        Map<Location, BlockData> snap = blockSnapshots.computeIfAbsent(session.getSessionId(), k -> new LinkedHashMap<>());

        List<Map.Entry<Location, BlockData>> thisExplosionSnap = new ArrayList<>();

        for (Block block : exploded) {
            Location loc = block.getLocation();
            if (placed.contains(loc)) {
                snap.remove(loc);
                placed.remove(loc);
            } else {
                BlockData original = block.getBlockData().clone();
                snap.putIfAbsent(loc, original);
                thisExplosionSnap.add(Map.entry(loc, snap.get(loc)));
            }
        }

        if (thisExplosionSnap.isEmpty()) return;

        // Авто-восстановление через 10 секунд (200 тиков)
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!session.isActive()) return;
            List<Map.Entry<Location, BlockData>> sorted = new ArrayList<>(thisExplosionSnap);
            sorted.sort(Comparator.comparingInt(e -> e.getKey().getBlockY()));
            int[] idx = {0};
            plugin.getServer().getScheduler().runTaskTimer(plugin, task -> {
                int count = 0;
                while (idx[0] < sorted.size() && count < 5) {
                    Map.Entry<Location, BlockData> entry = sorted.get(idx[0]++);
                    Location loc = entry.getKey();
                    if (loc.getWorld() != null) {
                        loc.getBlock().setBlockData(entry.getValue(), false);
                        snap.remove(loc);
                    }
                    count++;
                }
                if (idx[0] >= sorted.size()) task.cancel();
            }, 0L, 1L);
        }, 200L);
    }

    // =================== Вспомогательное ===================

    private boolean isInRadius(Location a, Location b, int radius) {
        if (a.getWorld() == null || b.getWorld() == null) return false;
        if (!a.getWorld().equals(b.getWorld())) return false;
        int dx = Math.abs(a.getBlockX() - b.getBlockX());
        int dy = Math.abs(a.getBlockY() - b.getBlockY());
        int dz = Math.abs(a.getBlockZ() - b.getBlockZ());
        return dx <= radius && dy <= radius && dz <= radius;
    }

    // =================== Восстановление блоков ===================

    /** Вызывается из GameSession.endGame — очищает киллстрики всех участников сессии */
    public void clearKillStreaks(java.util.Collection<java.util.UUID> playerIds) {
        for (java.util.UUID uid : playerIds) killStreaks.remove(uid);
        killStreaks.entrySet().removeIf(e -> playerIds.contains(e.getKey()));
    }

    /** Принудительно сбрасывает ВСЕ киллстрики */
    public void clearAllKillStreaks() {
        killStreaks.clear();
    }

    /**
     * Восстанавливает блоки после игры — пошагово (5 блоков за тик),
     * не останавливается даже если игра уже завершена.
     */
    public void restoreBlocks(String sessionId) {
        playerPlacedBlocks.remove(sessionId);

        Map<Location, BlockData> snapshot = blockSnapshots.remove(sessionId);
        if (snapshot == null || snapshot.isEmpty()) return;

        // Восстанавливаем в обратном порядке (сначала то что изменили последним)
        List<Map.Entry<Location, BlockData>> entries = new ArrayList<>(snapshot.entrySet());
        Collections.reverse(entries);

        // Пошаговое восстановление — не блокирует сервер
        int[] index = {0};
        plugin.getServer().getScheduler().runTaskTimer(plugin, task -> {
            int count = 0;
            while (index[0] < entries.size() && count < 5) {
                Map.Entry<Location, BlockData> entry = entries.get(index[0]++);
                Location loc = entry.getKey();
                if (loc.getWorld() != null) {
                    loc.getBlock().setBlockData(entry.getValue(), false);
                }
                count++;
            }
            if (index[0] >= entries.size()) {
                task.cancel();
            }
        }, 0L, 1L);
    }
}
