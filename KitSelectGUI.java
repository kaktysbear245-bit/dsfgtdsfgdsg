package ru.capturegame.game;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.Location;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import ru.capturegame.CapturePlugin;
import ru.capturegame.map.GameMap;
import ru.capturegame.utils.GlowManager;
import ru.capturegame.utils.MessageUtils;

import java.util.*;

public class GameSession {

    public enum RespawnMode { KEEP, RESPAWN }

    private final CapturePlugin plugin;
    private final String sessionId;
    private final GameMap map;

    private final List<GameTeam> teams;
    private final List<CapturePoint> capturePoints = new ArrayList<>();
    private final Set<UUID> playerIds = new HashSet<>();
    private final Set<UUID> spectatorIds = new HashSet<>();
    private final Map<UUID, String> rejoinData = new HashMap<>(); // uuid -> teamId
    private final Map<UUID, String> playerTeamMap = new HashMap<>();

    private int pointsPerSecond;
    private int pointsToWin;
    private RespawnMode respawnMode;
    private String kitName;
    private int respawnSeconds = 3;  // время ожидания в режиме наблюдателя после смерти
    private int killPoints = 0;       // очки команде за каждый килл

    private boolean active = false;
    private Location spectatorSpawnOverride = null;
    private String variantId = null;
    private boolean ratingEnabled = false; // id варианта карты для определения конфликтов
    private boolean allowBuilding = false;
    private boolean customClassesEnabled = false;
    // Восстановление кита: скрытый счётчик убийств подряд для каждого игрока
    private boolean kitRestoreEnabled = false;
    private int kitRestoreKills = 3;
    private boolean blockCaptureMode = false;
    private ru.capturegame.game.BlockCaptureManager blockCaptureManager;
    private final Map<UUID, Integer> kitRestoreCounter = new HashMap<>();
    private BukkitTask bossBarRotationTask;
    private BukkitTask glowEnforcerTask;
    private int bossBarTeamIndex = 0;
    private int bossBarTickCounter = 0;
    private BossBar bossBar;
    private GlowManager glowManager;

    public GameSession(CapturePlugin plugin, String sessionId, GameMap map,
                       List<GameTeam> teams, int pointsPerSecond, int pointsToWin,
                       RespawnMode respawnMode, String kitName, boolean allowBuilding) {
        this.plugin = plugin;
        this.sessionId = sessionId;
        this.map = map;
        this.teams = teams;
        this.pointsPerSecond = pointsPerSecond;
        this.pointsToWin = pointsToWin;
        this.respawnMode = respawnMode;
        this.kitName = kitName;
        this.allowBuilding = allowBuilding;
        this.glowManager = plugin.getGlobalGlowManager();
    }

    public void start(List<Player> players) {
        // Сбрасываем киллстрики с прошлой игры
        plugin.getGameManager().getGameListener().clearAllKillStreaks();
        // Создаём список слотов: [0,0,0,0,1,1,1,1,...] для равного кол-ва в каждой команде
        // Затем перемешиваем — каждый игрок получает случайную команду, но итог равномерный
        // Равномерное случайное распределение по командам
        java.util.Random rng = new java.util.Random(); // новый Random каждый раз

        List<Player> shuffled = new ArrayList<>(players);
        Collections.shuffle(shuffled, rng); // перемешиваем игроков
        int teamCount = teams.size();
        int playerCount = shuffled.size();

        // Строим список слотов команд равномерно: [0,0,0,0,1,1,1,1,...]
        List<Integer> teamSlots = new ArrayList<>();
        for (int t = 0; t < teamCount; t++) {
            int baseCount = playerCount / teamCount;
            int extra = (t < playerCount % teamCount) ? 1 : 0;
            for (int k = 0; k < baseCount + extra; k++) {
                teamSlots.add(t);
            }
        }
        // Перемешиваем слоты независимо от игроков — двойное перемешивание
        Collections.shuffle(teamSlots, rng);

        for (int i = 0; i < shuffled.size(); i++) {
            Player p = shuffled.get(i);
            GameTeam team = teams.get(teamSlots.get(i));
            team.addMember(p.getUniqueId());
            playerIds.add(p.getUniqueId());
            playerTeamMap.put(p.getUniqueId(), team.getId());
        }

        for (GameMap.MapCapturePoint def : map.getCapturePointDefs()) {
            CapturePoint cp = new CapturePoint(plugin, def.getId(), def.getName(), def.getCenter());
            cp.setHitsToCapture(plugin.getPluginConfig2().getDefaultHitsToCapture());
            cp.activate(this);
            capturePoints.add(cp);
        }

        active = true;

        // Запускаем BlockCaptureManager если нужен режим BLOCK
        if (blockCaptureMode) {
            blockCaptureManager = new ru.capturegame.game.BlockCaptureManager(plugin, this);
            blockCaptureManager.start();
        }

        // Запускаем повторяющийся таск который каждые 20 тиков (1 сек) проверяет
        // и восстанавливает персональные скорборды игроков.
        // Это нужно потому что плагины типа TAB постоянно перезаписывают setScoreboard,
        // сбрасывая цвет outline на белый.
        Bukkit.getScheduler().runTaskLater(plugin, () -> startGlowEnforcer(), 10L);

        // Убираем экран смерти на время игры
        if (map.getSpectatorSpawn() != null && map.getSpectatorSpawn().getWorld() != null) {
            map.getSpectatorSpawn().getWorld().setGameRule(org.bukkit.GameRule.DO_IMMEDIATE_RESPAWN, true);
        }
        // Для всех миров где есть спавны команд
        for (GameTeam t : teams) {
            if (t.getSpawn() != null && t.getSpawn().getWorld() != null) {
                t.getSpawn().getWorld().setGameRule(org.bukkit.GameRule.DO_IMMEDIATE_RESPAWN, true);
            }
        }

        // Шаг 1: телепорт, режим, инвентарь, кит
        for (GameTeam team : teams) {
            for (UUID uuid : team.getMembers()) {
                Player p = Bukkit.getPlayer(uuid);
                if (p == null) continue;
                // Забираем хотбар-предметы вне игры
                plugin.getHotbarManager().removeItems(p);
                p.setGameMode(GameMode.SURVIVAL);
                p.getInventory().clear();
                if (team.getSpawn() != null) p.teleport(team.getSpawn());
                giveKit(p);
            }
        }
        // Шаг 2: применяем TAB видимость всем
        for (UUID uuid : playerIds) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null) continue;
            applyTabVisibility(p);
        }
        // Шаг 3: scoreboard назначаем сразу, а GLOWING — через 5 тиков.
        // Задержка нужна потому что:
        //   - teleport() и showPlayer() отправляют клиенту пакеты переинициализации entity
        //   - если scoreboard/glow придут раньше — клиент сбросит цвет на белый
        //   - 5 тиков достаточно чтобы клиент успел обработать teleport+PlayerInfo пакеты
        for (UUID uid : playerIds) {
            Player p = Bukkit.getPlayer(uid);
            if (p != null) glowManager.applyScoreboard(p, this);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (UUID uid : playerIds) {
                Player p = Bukkit.getPlayer(uid);
                if (p != null && p.isOnline()) {
                    // Пересоздаём scoreboard ещё раз после телепорта, потом даём эффект
                    glowManager.applyScoreboard(p, this);
                }
            }
            // Ещё 2 тика — даём GLOWING уже после финального scoreboard
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (UUID uid : playerIds) {
                    Player p = Bukkit.getPlayer(uid);
                    if (p != null && p.isOnline()) glowManager.giveGlowEffect(p);
                }
            }, 2L);
        }, 5L);

        for (UUID uuid : playerIds) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null) continue;
            GameTeam team2 = getTeamByPlayer(uuid);
            String teamName = team2 != null ? team2.getFormattedName() : "Неизвестная";

            // Title "СТАРТ!"
            p.showTitle(net.kyori.adventure.title.Title.title(
                MessageUtils.colorize("&a&lСТАРТ!"),
                MessageUtils.colorize("&7Ваша команда: " + teamName),
                net.kyori.adventure.title.Title.Times.times(
                    java.time.Duration.ofMillis(200),
                    java.time.Duration.ofMillis(2500),
                    java.time.Duration.ofMillis(500)
                )
            ));
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.4f, 1.5f);
            p.playSound(p.getLocation(), Sound.BLOCK_END_PORTAL_SPAWN, 0.3f, 1.8f);
            p.playSound(p.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 0.15f, 1.5f);
            p.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, p.getLocation().add(0,1,0), 1);
            p.getWorld().spawnParticle(Particle.FLASH, p.getLocation().add(0,1,0), 1);

            MessageUtils.sendSystem(p, "&aИгра началась! Ваша команда: " + teamName);
            MessageUtils.sendSystem(p, "&eЧтобы захватить точку, бейте по центральному блоку "
                + plugin.getPluginConfig2().getDefaultHitsToCapture() + " раз!");
        }

        startBossBar();
    }

    public void checkWinCondition() {
        if (!active) return;
        // Проверка победы по очкам
        for (GameTeam team : teams) {
            if (team.getPoints() >= pointsToWin) {
                endGame(team);
                return;
            }
        }
        // Проверка что все игроки вышли:
        // playerIds = те кто ещё онлайн; rejoinData = те кто вышел но могут вернуться
        // Если никого онлайн и есть те кто ушёл — завершаем
        boolean anyOnline = playerIds.stream().anyMatch(uuid -> Bukkit.getPlayer(uuid) != null);
        boolean hasActivePlayers = !playerIds.isEmpty() || !rejoinData.isEmpty();
        if (!anyOnline && hasActivePlayers) {
            endGame(null);
        }
    }

    public void endGame(GameTeam winner) {
        if (!active) return;
        active = false;

        if (blockCaptureManager != null) { blockCaptureManager.stop(); blockCaptureManager = null; }
        for (CapturePoint cp : capturePoints) {
            cp.deactivate();
        }

        // Статистика побед/поражений + рейтинг
        // Все участники: онлайн + вышедшие (rejoinData)
        java.util.Set<UUID> allParticipants = new java.util.HashSet<>(playerIds);
        allParticipants.addAll(rejoinData.keySet());

        int ratingWin  = plugin.getPluginConfig2().getRatingWin();
        int ratingLoss = plugin.getPluginConfig2().getRatingLoss();

        for (UUID uuid : allParticipants) {
            org.bukkit.entity.Player ps = Bukkit.getPlayer(uuid);
            String pName = ps != null ? ps.getName()
                    : plugin.getStatsManager().getNames().getOrDefault(uuid, "Unknown");
            GameTeam pt = getTeamByPlayer(uuid);
            // Вышедшие — берём команду из rejoinData
            if (pt == null && rejoinData.containsKey(uuid)) {
                String teamId = rejoinData.get(uuid);
                pt = teams.stream().filter(t -> t.getId().equals(teamId)).findFirst().orElse(null);
            }
            if (pt == null) continue;

            boolean isWinner = winner != null && pt.getId().equals(winner.getId());
            boolean isLeaver = rejoinData.containsKey(uuid); // вышел — всегда поражение

            if (isWinner && !isLeaver) {
                plugin.getStatsManager().add(uuid, pName, ru.capturegame.stats.StatsManager.StatType.WINS, 1);
                if (ratingEnabled) {
                    int cur = plugin.getStatsManager().get(uuid, ru.capturegame.stats.StatsManager.StatType.RATING);
                    plugin.getStatsManager().set(uuid, pName, ru.capturegame.stats.StatsManager.StatType.RATING, cur + ratingWin);
                    int coins = plugin.getPluginConfig2().getCoinsPerWin();
                    plugin.getStatsManager().add(uuid, pName, ru.capturegame.stats.StatsManager.StatType.COINS, coins);
                    // Личное сообщение о наградах
                    if (ps != null) {
                        ps.sendMessage(ru.capturegame.utils.MessageUtils.colorize(
                            "&a&l✦ Победа! &r&7Получено: &a+&f" + ratingWin + " &7ELO  &e+&f" + coins + " &7⛁ Монет"));
                    }
                } else if (ps != null) {
                    ps.sendMessage(ru.capturegame.utils.MessageUtils.colorize("&a&l✦ Победа!"));
                }
            } else {
                plugin.getStatsManager().add(uuid, pName, ru.capturegame.stats.StatsManager.StatType.LOSSES, 1);
                if (ratingEnabled) {
                    int cur = plugin.getStatsManager().get(uuid, ru.capturegame.stats.StatsManager.StatType.RATING);
                    int lost = Math.min(cur - 1, ratingLoss); // не уйти ниже 1
                    plugin.getStatsManager().set(uuid, pName, ru.capturegame.stats.StatsManager.StatType.RATING, cur - lost);
                    if (ps != null) {
                        ps.sendMessage(ru.capturegame.utils.MessageUtils.colorize(
                            "&c&l✦ Поражение! &r&7Потеряно: &c-&f" + lost + " &7ELO"));
                    }
                } else if (ps != null) {
                    ps.sendMessage(ru.capturegame.utils.MessageUtils.colorize("&c&l✦ Поражение!"));
                }
            }
        }
        plugin.getStatsManager().save();
        plugin.getLeaderboardManager().updateAll();

        if (winner != null) {
            String msg = "&6Команда " + winner.getFormattedName() + " &6победила с " + winner.getPoints() + " очками!";
            broadcastSystem(msg);

            // Title победы + эффекты для всех
            net.kyori.adventure.title.Title winTitle = net.kyori.adventure.title.Title.title(
                MessageUtils.colorize("&6&l" + "ПОБЕДА!"),
                MessageUtils.colorize(winner.getFormattedName() + " &f— &e" + winner.getPoints() + " очков"),
                net.kyori.adventure.title.Title.Times.times(
                    java.time.Duration.ofMillis(300),
                    java.time.Duration.ofMillis(4000),
                    java.time.Duration.ofMillis(1000)
                )
            );
            for (UUID uid : new java.util.HashSet<>(playerIds)) {
                Player p = Bukkit.getPlayer(uid);
                if (p == null) continue;
                p.showTitle(winTitle);
                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
                p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 1.2f);
                p.getWorld().spawnParticle(Particle.FIREWORK, p.getLocation().add(0,2,0),
                    40, 1.0, 1.0, 1.0, 0.2);
                p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0,1,0),
                    20, 0.5, 0.5, 0.5, 0.1);
            }
        } else {
            broadcastSystem("&cИгра досрочно завершена.");
        }

        if (bossBarRotationTask != null) bossBarRotationTask.cancel();
        if (glowEnforcerTask != null) glowEnforcerTask.cancel();
        if (bossBar != null) {
            for (UUID uuid : new HashSet<>(playerIds)) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null) p.hideBossBar(bossBar);
            }
            for (UUID uuid : new HashSet<>(spectatorIds)) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null) p.hideBossBar(bossBar);
            }
        }

        Location globalSpawn = plugin.getPluginConfig2().getGlobalSpawn();

        // Восстанавливаем скорборд/свечение и видимость для всех
        Set<UUID> allInGame = new HashSet<>(playerIds);
        allInGame.addAll(spectatorIds);
        for (UUID uuid : allInGame) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null) continue;
            glowManager.removeGlow(p);
            p.getInventory().clear();
            if (spectatorIds.contains(uuid)) p.setGameMode(GameMode.ADVENTURE);
            // Сбрасываем скрытие игроков — возвращаем видимость всех
            resetTabVisibility(p);
            // Также показываем этого игрока всем остальным онлайн
            for (Player online : Bukkit.getOnlinePlayers()) {
                online.showPlayer(plugin, p);
            }
        }

        // Телепортируем через 3 секунды после объявления победителя
        final java.util.Set<UUID> allToTp = new java.util.HashSet<>(playerIds);
        allToTp.addAll(spectatorIds);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Location spawn = plugin.getPluginConfig2().getGlobalSpawn();
            for (UUID uuid : allToTp) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null && spawn != null) {
                    p.teleport(spawn);
                    // Возвращаем режим приключения в лобби
                    p.setGameMode(GameMode.ADVENTURE);
                    // Возвращаем хотбар-предметы
                    plugin.getHotbarManager().giveItems(p);
                }
            }
        }, 60L); // 3 секунды

        for (GameTeam team : teams) {
            team.getMembers().clear();
            team.resetPoints();
        }
        playerIds.clear();
        playerTeamMap.clear();
        spectatorIds.clear();
        capturePoints.clear();
        rejoinData.clear();


        // Возвращаем экран смерти только если в этом мире больше нет игр
        for (GameTeam t : teams) {
            if (t.getSpawn() != null && t.getSpawn().getWorld() != null) {
                // Проверяем есть ли ещё активные сессии в этом мире
                final org.bukkit.World w = t.getSpawn().getWorld();
                boolean otherActive = plugin.getGameManager().getAllSessions().stream()
                    .anyMatch(s -> s != this && s.isActive() &&
                        s.getTeams().stream().anyMatch(tt -> tt.getSpawn() != null && w.equals(tt.getSpawn().getWorld())));
                if (!otherActive) {
                    w.setGameRule(org.bukkit.GameRule.DO_IMMEDIATE_RESPAWN, false);
                }
            }
        }

        // Очищаем киллстрики
        plugin.getGameManager().getGameListener().clearKillStreaks(playerIds);
        // Очищаем счётчики восстановления кита
        kitRestoreCounter.clear();

        // Восстанавливаем блоки если было строительство
        plugin.getGameManager().getGameListener().restoreBlocks(sessionId);
        // Очищаем лимиты постройки
        if (plugin.getBuildLimitListener() != null)
            plugin.getBuildLimitListener().clearSession(sessionId);
        plugin.getGameManager().onSessionEnd(sessionId);
    }

    // =================== Glow Enforcer ===================

    /**
     * Запускает повторяющийся таск который каждые 20 тиков восстанавливает
     * персональные скорборды игроков.
     *
     * Проблема: плагины TAB, CMI и другие постоянно вызывают player.setScoreboard()
     * на своих объектах, перезаписывая наш персональный скорборд и сбрасывая
     * цвет outline на белый.
     *
     * Решение: каждую секунду проверяем — если скорборд игрока не содержит
     * наши команды (my_/en_), значит его перезаписали, и мы восстанавливаем.
     */
    private void startGlowEnforcer() {
        if (!active) return;
        glowEnforcerTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!active) {
                if (glowEnforcerTask != null) glowEnforcerTask.cancel();
                return;
            }
            for (UUID uid : new HashSet<>(playerIds)) {
                Player p = Bukkit.getPlayer(uid);
                if (p == null || !p.isOnline()) continue;
                // Проверяем: есть ли в скорборде игрока хоть одна наша команда (my_ или en_)
                boolean hasOurTeam = p.getScoreboard().getTeams().stream()
                        .anyMatch(t -> t.getName().startsWith("my_") || t.getName().startsWith("en_"));
                if (!hasOurTeam) {
                    // Скорборд перезаписан — восстанавливаем
                    glowManager.applyScoreboard(p, this);
                    // GLOWING тоже восстанавливаем если пропал
                    if (!p.hasPotionEffect(org.bukkit.potion.PotionEffectType.GLOWING)) {
                        glowManager.giveGlowEffect(p);
                    }
                }
            }
        }, 20L, 20L); // каждую секунду
    }

    // =================== Боссбар ===================

    private void startBossBar() {
        bossBar = BossBar.bossBar(
                Component.text("..."),
                1.0f,
                BossBar.Color.YELLOW,
                BossBar.Overlay.PROGRESS
        );
        updateBossBar();
        for (UUID uuid : playerIds) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) p.showBossBar(bossBar);
        }

        // Каждую секунду обновляем очки текущей команды
        // Каждые 5 секунд переключаем на следующую команду
        bossBarRotationTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            bossBarTickCounter++;
            // Каждые 5 секунд — следующая команда
            // Таймер тикает раз в секунду (20 тиков), поэтому % 5
            if (bossBarTickCounter % 5 == 0) {
                bossBarTeamIndex = (bossBarTeamIndex + 1) % teams.size();
            }
            // Каждую секунду — обновляем очки текущей команды
            updateBossBar();
        }, 20L, 20L);
    }

    private void updateBossBar() {
        if (bossBar == null || teams.isEmpty()) return;
        GameTeam team = teams.get(bossBarTeamIndex);

        // Прогресс-бар показывает прогресс текущей команды
        float progress = Math.min(1.0f, Math.max(0f, (float) team.getPoints() / pointsToWin));
        bossBar.progress(progress);

        // Цвет боссбара = цвет текущей команды
        BossBar.Color barColor = switch (team.getColor().toUpperCase()) {
            case "RED"              -> BossBar.Color.RED;
            case "GREEN", "LIME"    -> BossBar.Color.GREEN;
            case "BLUE"             -> BossBar.Color.BLUE;
            case "YELLOW", "GOLD"   -> BossBar.Color.YELLOW;
            case "PURPLE", "MAGENTA"-> BossBar.Color.PURPLE;
            case "PINK"             -> BossBar.Color.PINK;
            case "WHITE"            -> BossBar.Color.WHITE;
            default                 -> BossBar.Color.YELLOW;
        };
        bossBar.color(barColor);

        // Текст: название команды — очки / цель
        bossBar.name(MessageUtils.colorize(
                team.getFormattedName() + " &f— &e" + team.getPoints() + " &f/ &a" + pointsToWin
        ));
    }

    // =================== Методы игроков ===================

    public void giveKit(Player player) {
        // Если включены кастомные классы — кит выдаётся классом, не здесь
        if (customClassesEnabled) return;
        if (kitName == null || kitName.isEmpty()) return;
        // Поддержка кастомных китов игрока: __custom__:uuid:kitName
        if (kitName.startsWith("__custom__:")) {
            String[] parts = kitName.split(":", 3);
            if (parts.length == 3) {
                try {
                    java.util.UUID ownerUuid = java.util.UUID.fromString(parts[1]);
                    String ckName = parts[2];
                    // Ищем кит у владельца, если нет — ищем у самого игрока
                    ru.capturegame.kit.CustomKitManager ckm = plugin.getCustomKitManager();
                    ru.capturegame.kit.CustomKitManager.PlayerKit pk =
                        ckm.getKit(ownerUuid, ckName) != null ? ckm.getKit(ownerUuid, ckName)
                        : ckm.getKit(player.getUniqueId(), ckName);
                    if (pk != null) ckm.applyKit(player, ckName);
                } catch (IllegalArgumentException ignored) {}
            }
            return;
        }
        ru.capturegame.kit.Kit kit = plugin.getKitManager().getKit(kitName);
        if (kit == null) {
            plugin.getLogger().warning("[CapturePlugin] Кит '" + kitName + "' не найден в KitManager!");
            return;
        }
        kit.apply(player);
        // Применяем сохранённую раскладку если есть
        plugin.getLayoutEditorGUI().applyKitLayout(player, kitName);
    }

    public void onPlayerDeath(Player player) {
        // Режим обрабатывается в GameListener
    }

    public void onPlayerRespawn(Player player) {
        GameTeam team = getTeamByPlayer(player.getUniqueId());
        if (team != null && team.getSpawn() != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                player.teleport(team.getSpawn());
                if (respawnMode == RespawnMode.RESPAWN) {
                    player.getInventory().clear();
                    if (customClassesEnabled) {
                        plugin.getCustomClassListener().onPlayerRespawnWithClass(player);
                    } else {
                        giveKit(player);
                    }
                }
                // Эффект тотема при респавне
                player.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING,
                    player.getLocation().add(0,1,0), 30, 0.5, 0.8, 0.5, 0.1);
                player.getWorld().spawnParticle(Particle.FLASH,
                    player.getLocation().add(0,1,0), 1);
                player.playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, 0.8f, 1.5f);
            }, 1L);
        }
    }

    /**
     * Игрок вышел с сервера — убираем из активных, сохраняем для /rejoin.
     * БАГ-ФИX: теперь правильно убираем из playerIds и проверяем "все вышли".
     */
    public void onPlayerQuit(Player player) {
        UUID uuid = player.getUniqueId();
        if (!playerIds.contains(uuid)) return;

        // Сохраняем команду для rejoin
        String teamId = playerTeamMap.get(uuid);
        if (teamId != null) rejoinData.put(uuid, teamId);

        // Убираем из активных игроков
        playerIds.remove(uuid);

        // Убираем свечение у самого игрока
        glowManager.removeGlow(player);

        // Обновляем скорборды у оставшихся — убираем вышедшего из их команд
        // (иначе его запись остаётся в персональных скорбордах других игроков)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (UUID uid : new HashSet<>(playerIds)) {
                Player p = Bukkit.getPlayer(uid);
                if (p != null) glowManager.applyScoreboard(p, this);
            }
        }, 1L);

        // Обновляем голограмму лобби
        updateLobbyHologram();

        // Проверяем: если все вышли — завершаем игру
        checkWinCondition();
    }

    private void updateLobbyHologram() {
        plugin.getLobbyManager().getAllLobbies().stream()
                .filter(l -> l.getActiveSessions().contains(sessionId))
                .findFirst()
                .ifPresent(l -> plugin.getLobbyManager().updateHologram(l));
    }

    public boolean rejoin(Player player) {
        UUID uuid = player.getUniqueId();
        if (!rejoinData.containsKey(uuid)) return false;
        if (!active) return false;

        String teamId = rejoinData.remove(uuid);
        GameTeam team = null;
        for (GameTeam t : teams) {
            if (t.getId().equals(teamId)) { team = t; break; }
        }
        if (team == null) return false;

        playerIds.add(uuid);
        playerTeamMap.put(uuid, teamId);
        player.setGameMode(GameMode.SURVIVAL);
        player.getInventory().clear();
        if (customClassesEnabled) {
            plugin.getCustomClassListener().onPlayerRespawnWithClass(player);
        } else {
            giveKit(player);
        }
        if (team.getSpawn() != null) player.teleport(team.getSpawn());
        if (bossBar != null) player.showBossBar(bossBar);
        // ФИКС: обновляем скорборд И видимость у ВСЕХ игроков сессии —
        // иначе rejoin-игрок невидим для остальных (они его не получили в showPlayer)
        glowManager.applyGlow(player, this);
        applyTabVisibility(player);
        refreshTabForAll(); // все остальные тоже видят его снова
        MessageUtils.sendSystem(player, "&aВы вернулись в игру! Ваша команда: " + team.getFormattedName());
        updateLobbyHologram();
        return true;
    }

    public boolean canRejoin(UUID uuid) {
        return rejoinData.containsKey(uuid) && active;
    }

    // =================== Скорборд + Свечение ===================

    /** Обновляет таб у всех игроков сессии — вызывать когда состав сервера меняется */
    /** Обновляет скорборд, видимость и свечение у ВСЕХ игроков сессии.
     *  Вызывать при любом изменении состава (rejoin, выход). */
    public void refreshTabForAll() {
        java.util.Set<UUID> snap = new java.util.HashSet<>(playerIds);
        // Шаг 1: видимость в TAB
        for (UUID uid : snap) {
            Player p = Bukkit.getPlayer(uid);
            if (p == null) continue;
            applyTabVisibility(p);
        }
        // Шаг 2: применяем scoreboard + GLOWING через GlowManager
        for (UUID uid : snap) {
            Player p = Bukkit.getPlayer(uid);
            if (p == null) continue;
            glowManager.applyGlow(p, this);
        }
    }

    /** Скрывает из таба всех кто не в этой сессии, показывает кто в сессии */
    public void applyTabVisibility(Player player) {
        // Скрываем всех посторонних
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!playerIds.contains(online.getUniqueId())
                    && !spectatorIds.contains(online.getUniqueId())) {
                player.hidePlayer(plugin, online);
            } else {
                player.showPlayer(plugin, online);
            }
        }
    }

    /** Возвращает нормальную видимость всех игроков */
    public void resetTabVisibility(Player player) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            player.showPlayer(plugin, online);
        }
    }

    /** Публичный доступ для GlowTestCommand и внешних вызовов. */
    public void applyTeamScoreboardPublic(Player player) {
        glowManager.applyGlow(player, this);
    }

    // =================== Спектаторы ===================

    public void addSpectator(Player player) {
        spectatorIds.add(player.getUniqueId());
        player.setGameMode(GameMode.SPECTATOR);
        Location specSpawn = spectatorSpawnOverride != null ? spectatorSpawnOverride : map.getSpectatorSpawn();
        if (specSpawn != null) player.teleport(specSpawn);
        MessageUtils.sendSystem(player, "&7Вы вошли в режим наблюдателя. Покинуть: &f/leave");
        if (bossBar != null) player.showBossBar(bossBar);
    }

    public void removeSpectator(Player player) {
        spectatorIds.remove(player.getUniqueId());
        player.setGameMode(GameMode.ADVENTURE);
        if (bossBar != null) player.hideBossBar(bossBar);
        plugin.getHotbarManager().giveItems(player);
        Location globalSpawn = plugin.getPluginConfig2().getGlobalSpawn();
        if (globalSpawn != null) player.teleport(globalSpawn);
        MessageUtils.sendSystem(player, "&7Вы покинули режим наблюдателя.");
    }

    // =================== Вспомогательные ===================

    public void broadcastSystem(String msg) {
        for (UUID uuid : new HashSet<>(playerIds)) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) MessageUtils.sendSystem(p, msg);
        }
        for (UUID uuid : new HashSet<>(spectatorIds)) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) MessageUtils.sendSystem(p, msg);
        }
    }

    public GameTeam getTeamByPlayer(UUID uuid) {
        // Сначала ищем по быстрой map
        String teamId = playerTeamMap.get(uuid);
        if (teamId != null) {
            for (GameTeam t : teams) {
                if (t.getId().equals(teamId)) return t;
            }
        }
        // Fallback: ищем напрямую в списках участников каждой команды
        // (на случай рассинхронизации playerTeamMap и team.members)
        for (GameTeam t : teams) {
            if (t.hasMember(uuid)) {
                playerTeamMap.put(uuid, t.getId()); // восстанавливаем map
                return t;
            }
        }
        return null;
    }

    /** Ищет точку по стеклянному слою (Y+2 от center, в радиусе 1 блока). */
    public CapturePoint getCapturePointAtBlock(Location loc) {
        for (CapturePoint cp : capturePoints) {
            Location c = cp.getCenter();
            if (!c.getWorld().equals(loc.getWorld())) continue;
            int dx = Math.abs(c.getBlockX() - loc.getBlockX());
            int dy = loc.getBlockY() - c.getBlockY();
            int dz = Math.abs(c.getBlockZ() - loc.getBlockZ());
            if (dx <= 1 && dz <= 1 && dy == 2) return cp;
        }
        return null;
    }

    public String getPointsSummary() {
        StringBuilder sb = new StringBuilder();
        for (GameTeam t : teams) {
            sb.append(t.getFormattedName()).append("&f: &e").append(t.getPoints()).append(" &7| ");
        }
        return sb.toString();
    }

    public String getSessionId() { return sessionId; }
    public GameMap getMap() { return map; }
    public List<GameTeam> getTeams() { return teams; }
    public List<CapturePoint> getCapturePoints() { return capturePoints; }
    public Set<UUID> getPlayerIds() { return playerIds; }
    public Set<UUID> getSpectatorIds() { return spectatorIds; }
    public int getPointsPerSecond() { return pointsPerSecond; }
    public int getPointsToWin() { return pointsToWin; }
    public RespawnMode getRespawnMode() { return respawnMode; }
    public String getKitName() { return kitName; }
    public boolean isActive() { return active; }
    public String getVariantId() { return variantId; }
    public void setVariantId(String variantId) { this.variantId = variantId; }
    public boolean isRatingEnabled() { return ratingEnabled; }
    public void setRatingEnabled(boolean v) { this.ratingEnabled = v; }
    public boolean isAllowBuilding() { return allowBuilding; }
    public boolean isBlockCaptureMode() { return blockCaptureMode; }
    public void setBlockCaptureMode(boolean v) { this.blockCaptureMode = v; }
    public boolean isCustomClassesEnabled() { return customClassesEnabled; }
    public void setCustomClassesEnabled(boolean v) { this.customClassesEnabled = v; }
    public boolean isKitRestoreEnabled() { return kitRestoreEnabled; }
    public void setKitRestoreEnabled(boolean v) { this.kitRestoreEnabled = v; }
    public int getKitRestoreKills() { return kitRestoreKills; }
    public void setKitRestoreKills(int v) { this.kitRestoreKills = v; }

    /** Вызывается из GameListener при убийстве. Возвращает true если нужно восстановить кит. */
    public boolean onKillForKitRestore(UUID killerUuid) {
        if (!kitRestoreEnabled) return false;
        int count = kitRestoreCounter.merge(killerUuid, 1, Integer::sum);
        if (count >= kitRestoreKills) {
            kitRestoreCounter.put(killerUuid, 0);
            return true;
        }
        return false;
    }

    /** Сбросить счётчик восстановления кита для игрока (при смерти/конце игры). */
    public void resetKitRestoreCounter(UUID uuid) {
        kitRestoreCounter.remove(uuid);
    }
    public void setSpectatorSpawnOverride(Location loc) { this.spectatorSpawnOverride = loc; }
    public boolean isPlayer(UUID uuid) { return playerIds.contains(uuid) || rejoinData.containsKey(uuid); }
    public boolean isSpectator(UUID uuid) { return spectatorIds.contains(uuid); }
    public int getRespawnSeconds() { return respawnSeconds; }
    public void setRespawnSeconds(int v) { this.respawnSeconds = v; }
    public int getKillPoints() { return killPoints; }
    public void setKillPoints(int v) { this.killPoints = v; }
}
