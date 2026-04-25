package ru.capturegame.lobby;

import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameSession;
import ru.capturegame.game.GameTeam;
import ru.capturegame.map.GameMap;
import ru.capturegame.utils.MessageUtils;
import ru.capturegame.utils.PlatformUtils;

import org.joml.Quaternionf;
import java.io.File;
import java.io.IOException;
import java.util.*;

public class LobbyManager {

    private final CapturePlugin plugin;
    private ru.capturegame.listeners.LobbyListener lobbyListener;

    public void setLobbyListener(ru.capturegame.listeners.LobbyListener l) { this.lobbyListener = l; }
    private final Map<String, Lobby> lobbies = new HashMap<>();
    private final Map<String, BukkitTask> countdownTasks = new HashMap<>();
    private final Map<String, Integer> countdownTimers = new HashMap<>();

    // Анимация «Настройка...» для кастомлобби
    private final Map<String, BukkitTask> configuringAnimations = new HashMap<>();

    /** uuid -> System.currentTimeMillis() до которого нельзя снова открывать CustomLobbyConfig */
    private final Map<java.util.UUID, Long> configGuiCooldown = new HashMap<>();

    private File lobbiesFile;

    public LobbyManager(CapturePlugin plugin) {
        this.plugin = plugin;
        lobbiesFile = new File(plugin.getDataFolder(), "lobbies.yml");
    }

    // =================== Загрузка / Сохранение ===================

    public void load() {
        if (!lobbiesFile.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(lobbiesFile);
        ConfigurationSection section = cfg.getConfigurationSection("lobbies");
        if (section == null) return;

        for (String id : section.getKeys(false)) {
            ConfigurationSection ls = section.getConfigurationSection(id);
            if (ls == null) continue;

            String worldName = ls.getString("world");
            if (worldName == null) continue;
            World world = Bukkit.getWorld(worldName);
            if (world == null) continue;

            double x = ls.getDouble("x");
            double y = ls.getDouble("y");
            double z = ls.getDouble("z");
            Location center = new Location(world, x, y, z);

            String displayName = ls.getString("name", id);
            boolean isCustom = ls.getBoolean("custom", false);

            int pps = ls.getInt("pps", plugin.getPluginConfig2().getDefaultPointsPerSecond());
            int ptw = ls.getInt("ptw", plugin.getPluginConfig2().getDefaultPointsToWin());

            Lobby lobby = new Lobby(id, displayName, center, isCustom, pps, ptw);
            int pts = ls.getInt("playersToStart", ls.getInt("minPlayers",
                    plugin.getPluginConfig2().getDefaultWaitingPlayers()));
            lobby.setPlayersToStart(pts);
            lobby.setKitName(ls.getString("kit", ""));
            String rm = ls.getString("respawnMode", "RESPAWN");
            lobby.setRespawnMode(rm.equalsIgnoreCase("KEEP") ? GameSession.RespawnMode.KEEP : GameSession.RespawnMode.RESPAWN);
            lobby.setMapId(ls.getString("mapId", null));
            lobby.setMapGroupName(ls.getString("mapGroupName", null));
            lobby.setMapVariantId(ls.getString("mapVariantId", null));
            // activeSessions после рестарта пустые
            lobby.setMapPool(ls.getStringList("mapPool"));
            lobby.setRandomMap(ls.getBoolean("randomMap", false));
            lobby.setAllowBuilding(ls.getBoolean("allowBuilding", false));
            lobby.setAllowTeamSelect(ls.getBoolean("allowTeamSelect", false));
            lobby.setRatingEnabled(ls.getBoolean("ratingEnabled", false));
            lobby.setCustomClassesEnabled(ls.getBoolean("customClassesEnabled", false));
            lobby.setExplosionParticles(ls.getBoolean("explosionParticles", true));
            try { lobby.setCaptureMode(ru.capturegame.lobby.Lobby.CaptureMode.valueOf(
                ls.getString("captureMode", "HIT"))); } catch (Exception ignored) {}
            lobby.setNameColor(ls.getString("nameColor", "&c"));
            lobby.setNameFont(ls.getString("nameFont", ""));
            if (isCustom) lobby.setDefaultCustomName(ls.getString("defaultCustomName", displayName));
            lobby.setHologramYaw((float) ls.getDouble("hologramYaw", 0.0));

            lobbies.put(id, lobby);
            refreshPlatform(lobby);
            updateHologram(lobby); // восстанавливаем надписи после рестарта
        }
    }

    public void saveAll() {
        FileConfiguration cfg = new YamlConfiguration();
        for (Lobby lobby : lobbies.values()) {
            String path = "lobbies." + lobby.getId();
            cfg.set(path + ".world", lobby.getCenter().getWorld().getName());
            cfg.set(path + ".x", lobby.getCenter().getX());
            cfg.set(path + ".y", lobby.getCenter().getY());
            cfg.set(path + ".z", lobby.getCenter().getZ());
            cfg.set(path + ".name", lobby.getDisplayName());
            cfg.set(path + ".custom", lobby.isCustom());
            cfg.set(path + ".pps", lobby.getPointsPerSecond());
            cfg.set(path + ".ptw", lobby.getPointsToWin());
            cfg.set(path + ".playersToStart", lobby.getPlayersToStart());
            cfg.set(path + ".kit", lobby.getKitName());
            cfg.set(path + ".respawnMode", lobby.getRespawnMode().name());
            cfg.set(path + ".mapId", lobby.getMapId());
            cfg.set(path + ".mapGroupName", lobby.getMapGroupName());
            cfg.set(path + ".mapVariantId", lobby.getMapVariantId());
            // activeSessions не сохраняем — после рестарта игры всё равно потеряны
            cfg.set(path + ".mapPool", lobby.getMapPool());
            cfg.set(path + ".randomMap", lobby.isRandomMap());
            cfg.set(path + ".allowBuilding", lobby.isAllowBuilding());
            cfg.set(path + ".allowTeamSelect", lobby.isAllowTeamSelect());
            cfg.set(path + ".ratingEnabled", lobby.isRatingEnabled());
            cfg.set(path + ".customClassesEnabled", lobby.isCustomClassesEnabled());
            cfg.set(path + ".explosionParticles", lobby.isExplosionParticles());
            cfg.set(path + ".captureMode", lobby.getCaptureMode().name());
            cfg.set(path + ".nameColor", lobby.getNameColor());
            cfg.set(path + ".nameFont", lobby.getNameFont());
            if (lobby.isCustom()) cfg.set(path + ".defaultCustomName", lobby.getDefaultCustomName());
            cfg.set(path + ".hologramYaw", lobby.getHologramYaw());
        }
        try {
            cfg.save(lobbiesFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Не удалось сохранить lobbies.yml: " + e.getMessage());
        }
    }

    // =================== Создание / Удаление ===================

    public Lobby createLobby(String id, String displayName, Location center, boolean isCustom) {
        int pps = plugin.getPluginConfig2().getDefaultPointsPerSecond();
        int ptw = plugin.getPluginConfig2().getDefaultPointsToWin();
        Lobby lobby = new Lobby(id, displayName, center, isCustom, pps, ptw);
        lobby.setPlayersToStart(plugin.getPluginConfig2().getDefaultWaitingPlayers());
        lobbies.put(id, lobby);
        refreshPlatform(lobby);
        saveAll();
        return lobby;
    }

    public boolean removeLobby(String id) {
        Lobby lobby = lobbies.remove(id);
        if (lobby == null) return false;
        cancelCountdown(id);
        cancelConfiguringAnimation(id);
        saveAll();
        return true;
    }

    public Lobby getLobby(String id) {
        return lobbies.get(id);
    }

    public Collection<Lobby> getAllLobbies() {
        return lobbies.values();
    }

    // =================== Вступление на платформу ===================

    /**
     * Вызывается когда игрок встал на платформу лобби.
     */
    public void onPlayerStep(Player player, Lobby lobby) {
        // Если игрок уже в сессии — предложить /spec через GUI
        ru.capturegame.game.GameSession existingSession =
                plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (existingSession != null) return; // уже в игре

        if (lobby.getStatus() == Lobby.LobbyStatus.CONFIGURING) {
            // Кастомлобби настраивается — пускаем только владельца
            if (!player.getUniqueId().equals(lobby.getOwnerUUID())) {
                ejectPlayer(player, lobby);
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
                MessageUtils.sendSystem(player, "&eВладелец настраивает лобби, подождите!");
                return;
            }
        }

        // Обычное лобби или кастомлобби в ожидании
        if (lobby.getStatus() == Lobby.LobbyStatus.SELECTING) {
            // Идёт выбор команды — выталкиваем посторонних
            ejectPlayer(player, lobby);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
            MessageUtils.sendSystem(player, "&cИдёт выбор команды, подождите!");
            return;
        }

        if (lobby.getMaxPlayers() > 0 && lobby.getPlayersOnPlatform().size() >= lobby.getMaxPlayers()) {
            // Лобби полное — откинуть
            ejectPlayer(player, lobby);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
            MessageUtils.sendSystem(player, "&cЛобби &e" + lobby.getFormattedDisplayName() + " &cуже полное!");
            return;
        }

        lobby.addPlayer(player.getUniqueId());
        // Звук присоединения
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.5f, 1.5f);

        if (lobby.isCustom() && lobby.getOwnerUUID() == null && lobby.getStatus() == Lobby.LobbyStatus.WAITING) {
            // Первый игрок на кастомлобби — открываем настройку
            openCustomLobbyConfig(player, lobby);
            return;
        }

        // Проверяем порог для отсчёта
        checkCountdownTrigger(lobby);
        updateHologram(lobby);
    }

    /**
     * Вызывается когда игрок покидает платформу.
     */
    public void onPlayerLeave(Player player, Lobby lobby) {
        lobby.removePlayer(player.getUniqueId());

        if (lobby.isCustom() && lobby.getOwnerUUID() != null
                && lobby.getOwnerUUID().equals(player.getUniqueId())
                && lobby.getStatus() != Lobby.LobbyStatus.IN_GAME) {
            removeOwnerCompass(player);
            disbandCustomLobby(lobby, true);
            return;
        }

        updateHologram(lobby);

        // Если отсчёт идёт и игроков стало меньше минимума — отменяем
        if (lobby.getStatus() == Lobby.LobbyStatus.COUNTDOWN
                && lobby.getPlayersOnPlatform().size() < lobby.getMinPlayers()) {
            cancelCountdown(lobby.getId());
            lobby.setStatus(Lobby.LobbyStatus.WAITING);
            refreshPlatform(lobby);
            updateHologram(lobby);
            broadcastLobby(lobby, "&cНедостаточно игроков — отсчёт остановлен.");
            // Возвращаем компас владельцу — отсчёт отменён
            if (lobby.isCustom() && lobby.getOwnerUUID() != null) {
                Player owner = Bukkit.getPlayer(lobby.getOwnerUUID());
                if (owner != null) giveOwnerCompass(owner);
            }
        }
    }

    // =================== Кастомлобби ===================

    private void openCustomLobbyConfig(Player player, Lobby lobby) {
        // Кулдаун 20 тиков (1 сек) — не открывать GUI сразу после закрытия
        Long cooldownUntil = configGuiCooldown.get(player.getUniqueId());
        if (cooldownUntil != null && System.currentTimeMillis() < cooldownUntil) return;

        lobby.setOwnerUUID(player.getUniqueId());
        lobby.setStatus(Lobby.LobbyStatus.CONFIGURING);
        refreshPlatform(lobby);
        updateHologram(lobby);  // БАГ-ФИX: обновляем голограмму сразу
        startConfiguringAnimation(lobby);

        // Открываем GUI настройки (через один тик — игрок мог только что встать на платформу)
        Bukkit.getScheduler().runTaskLater(plugin, () ->
                ru.capturegame.gui.CustomLobbyConfigGUI.open(player, lobby, plugin), 1L);
    }

    /** Вызывается из CustomLobbyConfigGUI при закрытии — ставит кулдаун 20 тиков (1 сек) */
    public void markConfigGuiClosed(java.util.UUID uuid) {
        // 20 тиков = 1000 мс
        configGuiCooldown.put(uuid, System.currentTimeMillis() + 1000L);
        // Автоочистка через 2 сек чтобы Map не росла бесконечно
        Bukkit.getScheduler().runTaskLater(plugin, () -> configGuiCooldown.remove(uuid), 40L);
    }

    public void onCustomLobbyConfigured(Player player, Lobby lobby) {
        cancelConfiguringAnimation(lobby.getId());
        lobby.setStatus(Lobby.LobbyStatus.WAITING);
        refreshPlatform(lobby);
        updateHologram(lobby);
        checkCountdownTrigger(lobby);
        // Забираем хотбар-предметы у владельца пока он настраивает лобби
        plugin.getHotbarManager().removeItems(player);
        // Выдаём компас владельцу в 5-й слот хотбара (индекс 4)
        giveOwnerCompass(player);
    }

    public void onCustomLobbyConfigCancelled(Player player, Lobby lobby) {
        cancelConfiguringAnimation(lobby.getId());
        disbandCustomLobby(lobby, false);
        ejectPlayer(player, lobby);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
        MessageUtils.sendSystem(player, "&cВы не завершили настройку лобби. Лобби сброшено.");
        // Возвращаем хотбар-предметы
        plugin.getHotbarManager().giveItems(player);
    }

    // =================== Компас владельца ===================

    private static final String COMPASS_NAME = "§6§lБыстрый старт";

    /** Выдаёт компас владельцу кастомлобби в 5-й слот хотбара (индекс 4) */
    public void giveOwnerCompass(Player player) {
        org.bukkit.inventory.ItemStack compass = new org.bukkit.inventory.ItemStack(org.bukkit.Material.COMPASS);
        org.bukkit.inventory.meta.ItemMeta meta = compass.getItemMeta();
        meta.displayName(MessageUtils.colorize("&6&lБыстрый старт"));
        meta.lore(java.util.Arrays.asList(
                MessageUtils.colorize("&7ПКМ — досрочно начать игру"),
                MessageUtils.colorize("&7с теми кто есть на платформе")));
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES);
        compass.setItemMeta(meta);
        // Сохраняем что было в слоте 4
        player.getInventory().setItem(4, compass);
        player.updateInventory();
    }

    /** Убирает компас из 5-го слота хотбара владельца */
    public void removeOwnerCompass(Player player) {
        org.bukkit.inventory.ItemStack item = player.getInventory().getItem(4);
        if (item != null && item.getType() == org.bukkit.Material.COMPASS
                && item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            String name = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                    .plainText().serialize(item.getItemMeta().displayName());
            if (name.contains("Быстрый старт")) {
                player.getInventory().setItem(4, null);
                player.updateInventory();
            }
        }
        // Возвращаем хотбар-предметы после окончания лобби
        if (plugin.getGameManager().getSessionByPlayer(player.getUniqueId()) == null) {
            plugin.getHotbarManager().giveItems(player);
        }
    }

    private void disbandCustomLobby(Lobby lobby, boolean notifyPlayers) {
        cancelCountdown(lobby.getId());
        cancelConfiguringAnimation(lobby.getId());
        // Уведомить и откинуть всех игроков с платформы
        for (UUID uuid : new ArrayList<>(lobby.getPlayersOnPlatform())) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                if (notifyPlayers) {
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f);
                    MessageUtils.sendSystem(p, "&cЛобби было распущено: владелец покинул платформу.");
                }
                ejectPlayer(p, lobby);
            } else {
                // Игрок офлайн — просто убираем из списка
                lobby.removePlayer(uuid);
            }
        }
        // Принудительно очищаем список — на случай если ejectPlayer что-то пропустил
        lobby.getPlayersOnPlatform().clear();
        // Очищаем трекинг в LobbyListener — иначе игроки не смогут снова встать на платформу
        if (lobbyListener != null) lobbyListener.clearLobbyPlayers(lobby.getId());
        lobby.resetCustom(
                plugin.getPluginConfig2().getDefaultPointsPerSecond(),
                plugin.getPluginConfig2().getDefaultPointsToWin(),
                plugin.getPluginConfig2().getDefaultWaitingPlayers()
        );
        refreshPlatform(lobby);
        updateHologram(lobby);
    }

    // =================== Обратный отсчёт ===================

    private void checkCountdownTrigger(Lobby lobby) {
        if (lobby.getStatus() != Lobby.LobbyStatus.WAITING) return;
        if (lobby.getPlayersOnPlatform().size() >= lobby.getMinPlayers()) {
            startCountdown(lobby);
        }
    }

    // Снимок игроков в момент начала отсчёта
    private final Map<String, List<UUID>> countdownPlayerSnapshot = new HashMap<>();

    private void startCountdown(Lobby lobby) {
        if (lobby.getStatus() == Lobby.LobbyStatus.COUNTDOWN) return;
        lobby.setStatus(Lobby.LobbyStatus.COUNTDOWN);
        refreshPlatform(lobby);
        // Забираем компас у владельца на время отсчёта
        if (lobby.isCustom() && lobby.getOwnerUUID() != null) {
            Player owner = Bukkit.getPlayer(lobby.getOwnerUUID());
            if (owner != null) removeOwnerCompass(owner);
        }

        // Сохраняем список игроков прямо сейчас
        countdownPlayerSnapshot.put(lobby.getId(), new ArrayList<>(lobby.getPlayersOnPlatform()));

        int seconds = plugin.getPluginConfig2().getDefaultCountdownSeconds();
        countdownTimers.put(lobby.getId(), seconds);

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            // Сначала уменьшаем, потом показываем — иначе первый тик показывает
            // начальное значение до уменьшения и голограмма спешит
            int remaining = countdownTimers.getOrDefault(lobby.getId(), 0) - 1;
            countdownTimers.put(lobby.getId(), remaining);

            if (remaining <= 0) {
                cancelCountdown(lobby.getId());
                launchGame(lobby);
                return;
            }

            // Звук и actionbar для всех игроков на платформе
            float pitch = 0.8f + (float)(seconds - remaining) / seconds * 0.8f;
            for (UUID uuid : lobby.getPlayersOnPlatform()) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null) {
                    p.sendActionBar(MessageUtils.colorize("&eИгра начнётся через: &a" + remaining + " сек."));
                    if (remaining <= 3) {
                        // Последние 3 секунды — колокол + крупный title
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1f, pitch);
                        p.showTitle(net.kyori.adventure.title.Title.title(
                            MessageUtils.colorize("&e" + remaining),
                            MessageUtils.colorize("&7секунд до начала"),
                            net.kyori.adventure.title.Title.Times.times(
                                java.time.Duration.ofMillis(50),
                                java.time.Duration.ofMillis(900),
                                java.time.Duration.ofMillis(50)
                            )
                        ));
                        // Фейерверк вокруг игрока
                        p.getWorld().spawnParticle(org.bukkit.Particle.FIREWORK,
                            p.getLocation().add(0,1,0), 10, 0.5, 0.5, 0.5, 0.1);
                    } else {
                        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, pitch);
                    }
                }
            }
            // Обновляем голограмму с актуальным значением
            updateHologram(lobby);

        }, 20L, 20L);

        countdownTasks.put(lobby.getId(), task);
    }

    private void cancelCountdown(String lobbyId) {
        BukkitTask task = countdownTasks.remove(lobbyId);
        if (task != null) task.cancel();
        countdownTimers.remove(lobbyId);
        // snapshot убирается в launchGame
    }

    // =================== Запуск игры ===================

    private void launchGame(Lobby lobby) {
        // ── Выбор карты ──
        // Приоритет: группа карт > конкретная карта > пул рандомных
        GameMap map = null;
        GameMap.MapVariant selectedVariant = null;

        if (lobby.getMapGroupName() != null) {
            // Режим группы: ищем свободную карту+вариант с этим именем
            java.util.List<GameMap> group = plugin.getMapManager().getAllMaps().stream()
                    .filter(m -> m.getName().equals(lobby.getMapGroupName()))
                    .collect(java.util.stream.Collectors.toList());

            // Перемешиваем чтобы нагрузка распределялась равномерно
            java.util.Collections.shuffle(group, new Random());

            // Сначала пробуем основной шаблон (variantId=null) каждой карты
            outer:
            for (GameMap candidate : group) {
                // Проверяем основной шаблон
                boolean mainFree = plugin.getGameManager().getAllSessions().stream()
                        .noneMatch(s -> s.getMap().getId().equals(candidate.getId())
                                && s.isActive() && s.getVariantId() == null);
                if (mainFree) {
                    map = candidate;
                    selectedVariant = null;
                    break;
                }
                // Проверяем варианты этой карты
                for (GameMap.MapVariant v : candidate.getVariants()) {
                    boolean varFree = plugin.getGameManager().getAllSessions().stream()
                            .noneMatch(s -> s.getMap().getId().equals(candidate.getId())
                                    && s.isActive()
                                    && v.getVariantId().equals(s.getVariantId()));
                    if (varFree) {
                        map = candidate;
                        selectedVariant = v;
                        break outer;
                    }
                }
            }
            if (map == null) {
                broadcastLobby(lobby, "&cВсе карты группы &e" + lobby.getMapGroupName() + " &cзаняты. Попробуйте позже.");
                lobby.setStatus(Lobby.LobbyStatus.WAITING);
                refreshPlatform(lobby);
                return;
            }
        } else {
            // Обычный режим: конкретная карта или пул
            String mapId = null;
            if (lobby.isRandomMap() && !lobby.getMapPool().isEmpty()) {
                List<String> pool = lobby.getMapPool();
                mapId = pool.get(new Random().nextInt(pool.size()));
            } else {
                mapId = lobby.getMapId();
            }
            if (mapId == null) {
                broadcastLobby(lobby, "&cОшибка: карта не выбрана! Обратитесь к администратору.");
                lobby.setStatus(Lobby.LobbyStatus.WAITING);
                refreshPlatform(lobby);
                return;
            }
            map = plugin.getMapManager().getMap(mapId);
            if (map == null) {
                broadcastLobby(lobby, "&cОшибка: карта &e" + mapId + " &cне найдена!");
                lobby.setStatus(Lobby.LobbyStatus.WAITING);
                refreshPlatform(lobby);
                return;
            }
            // Проверяем конфликт для конкретной карты+варианта
            final String checkVariantId = lobby.getMapVariantId();
            final String finalMapId = mapId;
            boolean conflictFound = plugin.getGameManager().getAllSessions().stream()
                    .anyMatch(s -> s.getMap().getId().equals(finalMapId)
                            && s.isActive()
                            && java.util.Objects.equals(s.getVariantId(), checkVariantId));
            if (conflictFound) {
                broadcastLobby(lobby, "&cЭта карта+вариант уже используется. Выберите другой вариант.");
                lobby.setStatus(Lobby.LobbyStatus.WAITING);
                refreshPlatform(lobby);
                return;
            }
            if (lobby.getMapVariantId() != null) {
                selectedVariant = map.getVariant(lobby.getMapVariantId());
            }
        }

        // Список игроков — используем снимок с момента начала отсчёта
        List<UUID> snapshot = countdownPlayerSnapshot.remove(lobby.getId());
        if (snapshot == null || snapshot.isEmpty()) {
            snapshot = new ArrayList<>(lobby.getPlayersOnPlatform());
        }

        List<Player> players = new ArrayList<>();
        for (UUID uuid : snapshot) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isOnline()) players.add(p);
        }

        plugin.getLogger().info("[CapturePlugin] launchGame: players=" + players.size()
                + " teamSelect=" + lobby.isAllowTeamSelect());

        if (players.isEmpty()) {
            lobby.setStatus(Lobby.LobbyStatus.WAITING);
            refreshPlatform(lobby);
            return;
        }

        // Проверяем и тратим токен у первого игрока (инициатора)
        // Если это не кастомлобби — токены не нужны
        if (lobby.isCustom() && lobby.getOwnerUUID() != null) {
            java.util.UUID ownerUuid = lobby.getOwnerUUID();
            if (!plugin.getTokenManager().spendToken(ownerUuid)) {
                Player owner = org.bukkit.Bukkit.getPlayer(ownerUuid);
                if (owner != null) {
                    ru.capturegame.utils.MessageUtils.sendSystem(owner,
                        "&c&lНедостаточно токенов! &r&cУ вас &e0 &cтокенов. Они обновляются каждые 24 часа.");
                }
                lobby.setStatus(ru.capturegame.lobby.Lobby.LobbyStatus.WAITING);
                refreshPlatform(lobby);
                return;
            }
            Player owner = org.bukkit.Bukkit.getPlayer(ownerUuid);
            if (owner != null) {
                ru.capturegame.utils.MessageUtils.sendSystem(owner,
                    "&6[Токены] &7Потрачен 1 токен. Осталось: &e"
                    + plugin.getTokenManager().getTokens(ownerUuid));
            }
        }

        // Создать и запустить сессию
        String sessionId = lobby.getId() + "_" + System.currentTimeMillis();
        final GameMap.MapVariant finalVariant = selectedVariant;
        List<GameTeam> teams = map.cloneTeams(finalVariant);

        GameSession session = plugin.getGameManager().createSession(
                sessionId, map, teams,
                lobby.getPointsPerSecond(), lobby.getPointsToWin(),
                lobby.getRespawnMode(), lobby.getKitName(), lobby.isAllowBuilding()
        );
        session.setRatingEnabled(lobby.isRatingEnabled());
        session.setCustomClassesEnabled(lobby.isCustomClassesEnabled());
        session.setKitRestoreEnabled(lobby.isKitRestoreEnabled());
        session.setKitRestoreKills(lobby.getKitRestoreKills());
        session.setBlockCaptureMode(lobby.getCaptureMode() == ru.capturegame.lobby.Lobby.CaptureMode.BLOCK);

        // Применяем настройки кастомлобби — respawnSeconds и killPoints
        // (-1 = использовать глобальный дефолт из PluginConfig)
        int respawnSec = lobby.getRespawnSeconds();
        session.setRespawnSeconds(respawnSec >= 0 ? respawnSec : plugin.getPluginConfig2().getDefaultRespawnSeconds());
        int killPts = lobby.getKillPoints();
        session.setKillPoints(killPts >= 0 ? killPts : plugin.getPluginConfig2().getDefaultKillPoints());

        // Громкий старт
        for (Player p : players) {
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }

        session.setVariantId(lobby.getMapVariantId());

        if (lobby.isAllowTeamSelect()) {
            lobby.setStatus(Lobby.LobbyStatus.SELECTING);
            refreshPlatform(lobby);
            updateHologram(lobby);
            plugin.getLogger().info("[TeamSelect] Showing GUI to " + players.size() + " players, session=" + sessionId);
            // Показываем GUI выбора команды перед стартом
            final GameSession finalSession = session;
            final List<Player> finalPlayers = players;
            final List<GameTeam> finalTeams = teams;
            plugin.getTeamSelectGUI().show(sessionId, players, teams, (choices) -> {
                // Сбрасываем автоматическое распределение и применяем выбор игроков
                for (GameTeam team : finalTeams) {
                    team.getMembers().clear();
                }
                java.util.Random rng = new java.util.Random();
                // Распределяем выбравших
                for (java.util.Map.Entry<java.util.UUID, String> e : choices.entrySet()) {
                    GameTeam chosen = finalTeams.stream()
                            .filter(t -> t.getId().equals(e.getValue()))
                            .findFirst().orElse(null);
                    if (chosen != null && !chosen.getMembers().contains(e.getKey())) {
                        chosen.addMember(e.getKey());
                    }
                }
                // Сбрасываем лобби после завершения выбора команды
                if (lobby.isCustom()) {
                    lobby.resetCustom(
                            plugin.getPluginConfig2().getDefaultPointsPerSecond(),
                            plugin.getPluginConfig2().getDefaultPointsToWin(),
                            plugin.getPluginConfig2().getDefaultWaitingPlayers()
                    );
                } else {
                    lobby.setStatus(Lobby.LobbyStatus.WAITING);
                }
                refreshPlatform(lobby);
                updateHologram(lobby);
                refreshPlatform(lobby);
                updateHologram(lobby);
                if (lobby.isCustomClassesEnabled()) {
                    startWithCustomClasses(finalSession, finalPlayers, sessionId);
                } else {
                    finalSession.start(finalPlayers);
                }
            });
        } else if (lobby.isCustomClassesEnabled()) {
            startWithCustomClasses(session, players, sessionId);
        } else {
            session.start(players);
        }
        if (finalVariant != null && finalVariant.getSpectatorSpawn() != null) {
            session.setSpectatorSpawnOverride(finalVariant.getSpectatorSpawn());
        }

        // Регистрируем сессию в лобби
        lobby.addSession(sessionId);

        // Убираем компас у владельца — игра началась
        if (lobby.getOwnerUUID() != null) {
            Player owner = Bukkit.getPlayer(lobby.getOwnerUUID());
            if (owner != null) removeOwnerCompass(owner);
        }

        // Сбрасываем лобби в начальное состояние — готово к новой настройке
        for (UUID uuid : new java.util.ArrayList<>(lobby.getPlayersOnPlatform())) {
            lobby.removePlayer(uuid);
        }
        cancelCountdown(lobby.getId());

        // Если идёт выбор команды — не сбрасываем статус сейчас,
        // это сделает callback после завершения выбора
        if (lobby.getStatus() != Lobby.LobbyStatus.SELECTING) {
            if (lobby.isCustom()) {
                lobby.resetCustom(
                        plugin.getPluginConfig2().getDefaultPointsPerSecond(),
                        plugin.getPluginConfig2().getDefaultPointsToWin(),
                        plugin.getPluginConfig2().getDefaultWaitingPlayers()
                );
            } else {
                lobby.setStatus(Lobby.LobbyStatus.WAITING);
            }
            refreshPlatform(lobby);
            updateHologram(lobby);
        }
    }

    // =================== Завершение игры ===================

    public void onGameEnd(Lobby lobby, String sessionId) {
        lobby.removeSession(sessionId);

        // Останавливаем кастомную классовую сессию если была
        plugin.getCustomClassListener().removeSession(sessionId);

        // Всегда полностью сбрасываем лобби — готово к новой игре
        if (lobby.isCustom()) {
            // Кастомлобби: сброс настроек, ownerUUID = null
            // Следующий игрок встанет и настроит заново
            lobby.resetCustom(
                    plugin.getPluginConfig2().getDefaultPointsPerSecond(),
                    plugin.getPluginConfig2().getDefaultPointsToWin(),
                    plugin.getPluginConfig2().getDefaultWaitingPlayers()
            );
        } else {
            // Обычное лобби: очищаем игроков и сбрасываем статус
            lobby.getPlayersOnPlatform().clear();
            lobby.setStatus(Lobby.LobbyStatus.WAITING);
            cancelCountdown(lobby.getId());
        }

        refreshPlatform(lobby);
        updateHologram(lobby);
    }

    // =================== Визуал платформы ===================

    public void refreshPlatform(Lobby lobby) {
        Material glass;
        switch (lobby.getStatus()) {
            case COUNTDOWN  -> glass = PlatformUtils.getGlassByColor(
                    plugin.getPluginConfig2().getPlatformColorCountdown());
            case CONFIGURING -> glass = PlatformUtils.getGlassByColor(
                    plugin.getPluginConfig2().getPlatformColorConfiguring());
            case SELECTING  -> glass = PlatformUtils.getGlassByColor(plugin.getPluginConfig2().getPlatformColorSelecting());
            default         -> glass = PlatformUtils.getGlassByColor(
                    plugin.getPluginConfig2().getPlatformColorEmpty());
        }
        if (lobby.getCenter() != null && lobby.getCenter().getWorld() != null) {
            PlatformUtils.buildPlatform(lobby.getCenter(), glass);
            spawnLobbyParticles(lobby);
        }
    }

    private int lobbyParticleTick = 0;

    private void spawnLobbyParticles(Lobby lobby) {
        World world = lobby.getCenter().getWorld();
        if (world == null) return;
        lobbyParticleTick++;

        String colorName = switch (lobby.getStatus()) {
            case COUNTDOWN   -> plugin.getPluginConfig2().getPlatformColorCountdown();
            case CONFIGURING -> plugin.getPluginConfig2().getPlatformColorConfiguring();
            case SELECTING   -> plugin.getPluginConfig2().getPlatformColorSelecting();
            case IN_GAME     -> plugin.getPluginConfig2().getPlatformColorEmpty();
            default          -> plugin.getPluginConfig2().getPlatformColorEmpty();
        };
        Color color = glassColorToParticle(colorName);
        Particle.DustOptions dust  = new Particle.DustOptions(color, 1.8f);
        Particle.DustOptions small = new Particle.DustOptions(color, 0.9f);
        Location c = lobby.getCenter();
        double cx = c.getBlockX() + 0.5;
        double cz = c.getBlockZ() + 0.5;
        double time = lobbyParticleTick * 0.12;

        // 3 вращающихся кольца по периметру платформы
        for (int ring = 0; ring < 3; ring++) {
            double radius = 1.6 + ring * 0.5;
            double yOff   = 1.1 + ring * 0.3;
            double dir    = ring % 2 == 0 ? time : -time;
            int pts = 10 + ring * 4;
            for (int i = 0; i < pts; i++) {
                double a = dir + (Math.PI * 2 / pts) * i;
                world.spawnParticle(Particle.DUST,
                    new Location(world, cx + Math.cos(a)*radius, c.getY()+yOff, cz + Math.sin(a)*radius),
                    1, 0, 0, 0, 0, ring == 0 ? dust : small);
            }
        }

        // Вертикальные столбы по углам с волновой анимацией
        int[][] corners = {{-1,-1},{1,-1},{-1,1},{1,1}};
        for (int ci = 0; ci < 4; ci++) {
            double wave = Math.sin(time * 2 + ci * Math.PI / 2);
            for (int h = 0; h < 5; h++) {
                double a = 0.05 * wave;
                world.spawnParticle(Particle.DUST,
                    new Location(world, cx + corners[ci][0] + a, c.getY()+h*0.4+1, cz + corners[ci][1] + a),
                    1, 0, 0, 0, 0, small);
            }
        }

        // Спецэффекты по статусу
        if (lobby.getStatus() == Lobby.LobbyStatus.COUNTDOWN && lobbyParticleTick % 3 == 0) {
            // Пульсирующее свечение END_ROD при отсчёте
            world.spawnParticle(Particle.END_ROD,
                new Location(world, cx, c.getY()+2, cz), 2, 1.2, 0.5, 1.2, 0.02);
        } else if (lobby.getStatus() == Lobby.LobbyStatus.IN_GAME && lobbyParticleTick % 5 == 0) {
            // Зелёные искры для активной игры
            world.spawnParticle(Particle.HAPPY_VILLAGER,
                new Location(world, cx, c.getY()+1.5, cz), 3, 1.0, 0.5, 1.0, 0);
        } else if (lobby.getStatus() == Lobby.LobbyStatus.CONFIGURING && lobbyParticleTick % 4 == 0) {
            // Жёлтые звёздочки при настройке
            world.spawnParticle(Particle.ENCHANT,
                new Location(world, cx, c.getY()+1.5, cz), 5, 1.0, 0.5, 1.0, 0.1);
        }
    }

    private Color glassColorToParticle(String colorName) {
        return switch (colorName.toUpperCase()) {
            case "RED"          -> Color.RED;
            case "GREEN","LIME" -> Color.GREEN;
            case "BLUE"         -> Color.BLUE;
            case "YELLOW"       -> Color.YELLOW;
            case "CYAN","LIGHT_BLUE" -> Color.AQUA;
            case "PURPLE","MAGENTA"  -> Color.PURPLE;
            case "ORANGE"       -> Color.ORANGE;
            case "PINK"         -> Color.FUCHSIA;
            case "BLACK"        -> Color.BLACK;
            case "GRAY","LIGHT_GRAY" -> Color.GRAY;
            default             -> Color.WHITE;
        };
    }

    // =================== Анимация настройки ===================

    private void startConfiguringAnimation(Lobby lobby) {
        int[] state = {0};
        String[] frames = {"&eНастройка...", "&eНастройка..", "&eНастройка."};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            // ActionBar с анимацией для игроков на платформе
            for (UUID uuid : lobby.getPlayersOnPlatform()) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null) p.sendActionBar(MessageUtils.colorize(frames[state[0] % 3]));
            }
            // Каждые ~3 секунды обновляем голограмму с текущим фреймом
            if (state[0] % 12 == 0) {
                updateHologramConfiguringFrame(lobby, frames[state[0] % 3]);
            }
            state[0]++;
        }, 0L, 15L);
        configuringAnimations.put(lobby.getId(), task);
    }

    private void updateHologramConfiguringFrame(Lobby lobby, String frame) {
        World world = lobby.getCenter().getWorld();
        if (world == null) return;
        Location holoLoc = lobby.getCenter().clone().add(0, 3, 0);
        String tag = "capture_holo_" + lobby.getId();
        world.getNearbyEntities(holoLoc, 3, 4, 3).stream()
                .filter(e -> e instanceof org.bukkit.entity.TextDisplay)
                .filter(e -> e.getScoreboardTags().contains(tag))
                .forEach(org.bukkit.entity.Entity::remove);
        // Две строки: название + анимация
        String[] lines = {lobby.getFormattedDisplayName(), frame};
        for (int i = 0; i < lines.length; i++) {
            Location lineLoc = holoLoc.clone().add(0, i * 0.35, 0);
            final String text = lines[i];
            final String finalTag = tag;
            boolean fixedConf = plugin.getPluginConfig2().isHologramFixed();
            float yawConf = lobby.getHologramYaw();
            world.spawn(lineLoc, org.bukkit.entity.TextDisplay.class, td -> {
                td.text(MessageUtils.colorize(text));
                if (fixedConf) {
                    td.setBillboard(org.bukkit.entity.Display.Billboard.FIXED);
                    // Поворачиваем по yaw — голограмма смотрит в сторону взгляда при установке
                    org.bukkit.util.Transformation tr = td.getTransformation();
                    org.joml.Quaternionf rot = new Quaternionf()
                            .rotationY((float) Math.toRadians(-yawConf));
                    td.setTransformation(new org.bukkit.util.Transformation(
                            tr.getTranslation(), rot, tr.getScale(), tr.getRightRotation()));
                } else {
                    td.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                }
                td.setPersistent(true);
                td.setSeeThrough(false);
                td.setShadowRadius(0f);
                td.setShadowStrength(0f);
                td.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
                td.addScoreboardTag(finalTag);
            });
        }
    }

    private void cancelConfiguringAnimation(String lobbyId) {
        BukkitTask t = configuringAnimations.remove(lobbyId);
        if (t != null) t.cancel();
    }

    // =================== Голограммы (текст над платформой) ===================

    public void updateHologram(Lobby lobby) {
        World world = lobby.getCenter().getWorld();
        if (world == null) return;

        Location holoLoc = lobby.getCenter().clone().add(0, 3, 0);

        // Убираем старые TextDisplay по кастомному тегу лобби
        String tag = "capture_holo_" + lobby.getId();
        world.getNearbyEntities(holoLoc, 3, 4, 3).stream()
                .filter(e -> e instanceof org.bukkit.entity.TextDisplay)
                .filter(e -> e.getScoreboardTags().contains(tag))
                .forEach(org.bukkit.entity.Entity::remove);

        // Строки голограммы
        List<String> lines = new ArrayList<>();

        if (lobby.getStatus() == Lobby.LobbyStatus.CONFIGURING) {
            lines.add(lobby.getFormattedDisplayName());
            lines.add("&eНастройка...");
        } else if (lobby.isCustom() && lobby.getOwnerUUID() == null) {
            lines.add(lobby.getFormattedDisplayName());
            lines.add("&eЗайдите, чтобы создать лобби");
        } else if (lobby.getStatus() == Lobby.LobbyStatus.WAITING
                || lobby.getStatus() == Lobby.LobbyStatus.COUNTDOWN) {
            lines.add(lobby.getFormattedDisplayName());
            lines.add("&7ʧ &f" + lobby.getPlayersOnPlatform().size() + "&7/&f" + lobby.getPlayersToStart());
            if (lobby.getStatus() == Lobby.LobbyStatus.COUNTDOWN) {
                int t = countdownTimers.getOrDefault(lobby.getId(), 0);
                lines.add("&aНачало через: &e" + t + " сек.");
            }
        } else {
            lines.add(lobby.getFormattedDisplayName());
        }

        // Строки снизу вверх: первая строка — самая нижняя
        // Шаг 0.35 чтобы не залезали друг на друга
        for (int i = 0; i < lines.size(); i++) {
            Location lineLoc = holoLoc.clone().add(0, i * 0.35, 0);
            final String lineText = lines.get(i);
            final String finalTag = tag;
            boolean fixed = plugin.getPluginConfig2().isHologramFixed();
            float yaw = lobby.getHologramYaw();
            world.spawn(lineLoc, org.bukkit.entity.TextDisplay.class, td -> {
                td.text(MessageUtils.colorize(lineText));
                if (fixed) {
                    td.setBillboard(org.bukkit.entity.Display.Billboard.FIXED);
                    org.bukkit.util.Transformation tr = td.getTransformation();
                    org.joml.Quaternionf rot = new Quaternionf()
                            .rotationY((float) Math.toRadians(-yaw));
                    td.setTransformation(new org.bukkit.util.Transformation(
                            tr.getTranslation(), rot, tr.getScale(), tr.getRightRotation()));
                } else {
                    td.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
                }
                td.setPersistent(true);   // БАГ-ФИX: сохраняется после рестарта
                td.setSeeThrough(false);
                td.setShadowRadius(0f);
                td.setShadowStrength(0f);
                td.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
                td.addScoreboardTag(finalTag); // тег для поиска и удаления
            });
        }
    }

    // =================== Вспомогательные методы ===================

    private void ejectPlayer(Player player, Lobby lobby) {
        lobby.removePlayer(player.getUniqueId());
        // Физически выталкиваем от центра платформы
        Location center = lobby.getCenter();
        Location playerLoc = player.getLocation();
        // Вектор от центра к игроку
        org.bukkit.util.Vector dir = playerLoc.toVector().subtract(center.toVector()).normalize();
        dir.setY(0.4); // небольшой прыжок вверх
        player.setVelocity(dir.multiply(1.5));
    }

    private void broadcastLobby(Lobby lobby, String msg) {
        for (UUID uuid : lobby.getPlayersOnPlatform()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) MessageUtils.sendSystem(p, msg);
        }
    }

    // =================== Принудительный старт / Стоп ===================

    /**
     * Запускает игру с системой кастомных классов:
     * создаёт CustomClassSession, открывает GUI выбора класса всем игрокам,
     * затем стартует GameSession (обычные киты лобби игнорируются — каждый получает кит своего класса).
     */
    private void startWithCustomClasses(ru.capturegame.game.GameSession session, List<Player> players, String sessionId) {
        java.util.Set<java.util.UUID> uuids = new java.util.HashSet<>();
        for (Player p : players) uuids.add(p.getUniqueId());

        ru.capturegame.customclass.CustomClassSession classSession =
                plugin.getCustomClassListener().createSession(sessionId, uuids);

        // Запускаем игровую сессию (кит пустой — классы выдадут свои)
        session.start(players);

        // Запускаем классовую сессию
        classSession.start();

        // Открываем каждому игроку GUI выбора класса
        for (Player p : players) {
            plugin.getClassSelectGUI().open(p, sessionId);
        }
    }

    /**
     * Принудительно запускает лобби (игнорирует минимум игроков).
     * Если идёт отсчёт — ускоряет его, если ожидание — запускает немедленно.
     */
    public void forceStart(Lobby lobby) {
        if (lobby.getPlayersOnPlatform().isEmpty()) {
            plugin.getLogger().warning("[forceStart] Нет игроков на платформе лобби " + lobby.getId());
            return;
        }
        // Отменяем текущий отсчёт если есть
        cancelCountdown(lobby.getId());
        // Делаем снимок игроков прямо сейчас (countdownPlayerSnapshot мог быть пустым)
        countdownPlayerSnapshot.put(lobby.getId(), new ArrayList<>(lobby.getPlayersOnPlatform()));
        launchGame(lobby);
    }

    /**
     * Останавливает все активные игры и сбрасывает все лобби в начальное состояние.
     */
    public void stopAll() {
        // Завершаем все сессии
        plugin.getGameManager().stopAllGames();
        // Сбрасываем все лобби
        for (Lobby lobby : lobbies.values()) {
            cancelCountdown(lobby.getId());
            cancelConfiguringAnimation(lobby.getId());
            lobby.getPlayersOnPlatform().clear();
            if (lobby.isCustom()) {
                lobby.resetCustom(
                        plugin.getPluginConfig2().getDefaultPointsPerSecond(),
                        plugin.getPluginConfig2().getDefaultPointsToWin(),
                        plugin.getPluginConfig2().getDefaultWaitingPlayers()
                );
            } else {
                lobby.setStatus(Lobby.LobbyStatus.WAITING);
                lobby.getActiveSessions().clear();
            }
            refreshPlatform(lobby);
            updateHologram(lobby);
        }
    }

    public Lobby getLobbyAtLocation(Location loc) {
        for (Lobby lobby : lobbies.values()) {
            if (PlatformUtils.isOnPlatform(loc, lobby.getCenter())) return lobby;
        }
        return null;
    }
}
