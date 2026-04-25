package ru.capturegame;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import ru.capturegame.commands.*;
import ru.capturegame.config.PluginConfig;
import ru.capturegame.game.GameManager;
import ru.capturegame.listeners.*;
import ru.capturegame.lobby.LobbyManager;
import ru.capturegame.map.MapManager;

public class CapturePlugin extends JavaPlugin {

    private static CapturePlugin instance;

    private PluginConfig pluginConfig;
    private LobbyManager lobbyManager;
    private GameManager gameManager;
    private MapManager mapManager;

    private ru.capturegame.gui.MainGameGUI mainGameGUI;
    private ru.capturegame.gui.LobbyManageGUI lobbyManageGUI;
    private ru.capturegame.gui.MapManageGUI mapManageGUI;
    private ru.capturegame.gui.GlobalSettingsGUI globalSettingsGUI;
    private ru.capturegame.gui.MapSelectGUI mapSelectGUI;
    private ru.capturegame.gui.KitSelectGUI kitSelectGUI;
    private ru.capturegame.gui.KitEditorGUI kitEditorGUI;
    private ru.capturegame.gui.TeamSelectGUI teamSelectGUI;
    private ru.capturegame.stats.StatsManager statsManager;
    private ru.capturegame.stats.LeaderboardManager leaderboardManager;
    private ru.capturegame.gui.LeaderboardGUI leaderboardGUI;
    private ru.capturegame.effects.EffectsManager effectsManager;
    private ru.capturegame.gui.EffectsShopGUI effectsShopGUI;
    private ru.capturegame.gui.EconomyManageGUI economyManageGUI;
    private ru.capturegame.gui.EffectsSettingsGUI effectsSettingsGUI;
    private ru.capturegame.chat.ChatConfig chatConfig;
    private ru.capturegame.gui.ChatSettingsGUI chatSettingsGUI;
    private ru.capturegame.chat.AutoMessageManager autoMessageManager;
    private ru.capturegame.gui.AutoMessageGUI autoMessageGUI;
    private ru.capturegame.kit.KitManager kitManager;
    private ru.capturegame.chat.MsgCommand msgCommand;
    private ru.capturegame.utils.GlowManager globalGlowManager;
    private ru.capturegame.utils.NameTagManager nameTagManager;
    private ru.capturegame.listeners.BuildLimitListener buildLimitListener;
    private ru.capturegame.token.TokenManager tokenManager;
    private ru.capturegame.gui.GroupSettingsGUI groupSettingsGUI;
    private ru.capturegame.customclass.CustomClassManager customClassManager;
    private ru.capturegame.customclass.CustomClassListener customClassListener;
    private ru.capturegame.customclass.CustomClassEditorGUI customClassEditorGUI;
    private ru.capturegame.customclass.ClassSelectGUI classSelectGUI;
    private ru.capturegame.lobby.HotbarManager hotbarManager;
    private ru.capturegame.lobby.PlayerSettingsManager playerSettingsManager;
    private ru.capturegame.gui.ProfileGUI profileGUI;
    private ru.capturegame.gui.PlayerSettingsGUI playerSettingsGUI;
    private ru.capturegame.gui.LayoutEditorGUI layoutEditorGUI;

    // === НОВЫЕ КОМПОНЕНТЫ ===
    private ru.capturegame.lobby.ExplosionManager explosionManager;
    private ru.capturegame.kit.CustomKitManager customKitManager;
    private ru.capturegame.gui.CustomKitGUI customKitGUI;

    public ru.capturegame.utils.GlowManager getGlobalGlowManager() { return globalGlowManager; }
    public ru.capturegame.utils.NameTagManager getNameTagManager() { return nameTagManager; }
    public ru.capturegame.listeners.BuildLimitListener getBuildLimitListener() { return buildLimitListener; }
    public ru.capturegame.token.TokenManager getTokenManager() { return tokenManager; }
    public ru.capturegame.gui.GroupSettingsGUI getGroupSettingsGUI() { return groupSettingsGUI; }
    public ru.capturegame.lobby.HotbarManager getHotbarManager() { return hotbarManager; }
    public ru.capturegame.lobby.PlayerSettingsManager getPlayerSettingsManager() { return playerSettingsManager; }
    public ru.capturegame.gui.ProfileGUI getProfileGUI() { return profileGUI; }
    public ru.capturegame.gui.PlayerSettingsGUI getPlayerSettingsGUI() { return playerSettingsGUI; }
    public ru.capturegame.gui.LayoutEditorGUI getLayoutEditorGUI() { return layoutEditorGUI; }
    public ru.capturegame.lobby.ExplosionManager getExplosionManager() { return explosionManager; }
    public ru.capturegame.kit.CustomKitManager getCustomKitManager() { return customKitManager; }
    public ru.capturegame.gui.CustomKitGUI getCustomKitGUI() { return customKitGUI; }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        this.pluginConfig = new PluginConfig(this);
        this.kitManager = new ru.capturegame.kit.KitManager(this);
        this.customClassManager = new ru.capturegame.customclass.CustomClassManager(this);
        this.mapManager = new MapManager(this);
        this.gameManager = new GameManager(this);
        this.lobbyManager = new LobbyManager(this);

        // === НОВЫЕ МЕНЕДЖЕРЫ ===
        this.explosionManager = new ru.capturegame.lobby.ExplosionManager(this);
        this.customKitManager = new ru.capturegame.kit.CustomKitManager(this);
        this.customKitManager.load();

        pluginConfig.load();
        mapManager.load();
        kitManager.load();
        customClassManager.load();
        this.chatConfig = new ru.capturegame.chat.ChatConfig(this);
        chatConfig.load();
        this.chatSettingsGUI = new ru.capturegame.gui.ChatSettingsGUI(this);
        this.autoMessageManager = new ru.capturegame.chat.AutoMessageManager(this);
        autoMessageManager.load();
        autoMessageManager.startAll();
        this.autoMessageGUI = new ru.capturegame.gui.AutoMessageGUI(this);
        this.statsManager = new ru.capturegame.stats.StatsManager(this);
        statsManager.load();
        this.playerSettingsManager = new ru.capturegame.lobby.PlayerSettingsManager(this);
        this.hotbarManager = new ru.capturegame.lobby.HotbarManager(this);
        this.effectsManager = new ru.capturegame.effects.EffectsManager(this);
        effectsManager.load();
        this.leaderboardManager = new ru.capturegame.stats.LeaderboardManager(this);
        leaderboardManager.load();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            leaderboardManager.updateAll();
            leaderboardManager.startAutoUpdate();
        }, 40L);
        lobbyManager.load();

        ru.capturegame.gui.ChatInputListener.init(this);

        this.mainGameGUI = new ru.capturegame.gui.MainGameGUI(this);
        this.lobbyManageGUI = new ru.capturegame.gui.LobbyManageGUI(this);
        this.mapManageGUI = new ru.capturegame.gui.MapManageGUI(this);
        this.globalSettingsGUI = new ru.capturegame.gui.GlobalSettingsGUI(this);
        getServer().getPluginManager().registerEvents(mainGameGUI, this);
        getServer().getPluginManager().registerEvents(chatSettingsGUI, this);
        getServer().getPluginManager().registerEvents(lobbyManageGUI, this);
        getServer().getPluginManager().registerEvents(mapManageGUI, this);
        getServer().getPluginManager().registerEvents(globalSettingsGUI, this);
        ru.capturegame.gui.CustomLobbyConfigGUI.init(this);
        this.mapSelectGUI = new ru.capturegame.gui.MapSelectGUI(this);
        this.kitSelectGUI = new ru.capturegame.gui.KitSelectGUI(this);
        this.kitEditorGUI = new ru.capturegame.gui.KitEditorGUI(this);
        this.teamSelectGUI = new ru.capturegame.gui.TeamSelectGUI(this);
        this.leaderboardGUI = new ru.capturegame.gui.LeaderboardGUI(this);
        this.effectsShopGUI = new ru.capturegame.gui.EffectsShopGUI(this);
        this.economyManageGUI = new ru.capturegame.gui.EconomyManageGUI(this);
        this.effectsSettingsGUI = new ru.capturegame.gui.EffectsSettingsGUI(this);

        // === НОВЫЕ GUI ===
        this.customKitGUI = new ru.capturegame.gui.CustomKitGUI(this);

        getServer().getPluginManager().registerEvents(mapSelectGUI, this);
        getServer().getPluginManager().registerEvents(kitSelectGUI, this);
        getServer().getPluginManager().registerEvents(kitEditorGUI, this);
        getServer().getPluginManager().registerEvents(teamSelectGUI, this);
        getServer().getPluginManager().registerEvents(leaderboardGUI, this);
        getServer().getPluginManager().registerEvents(effectsShopGUI, this);
        getServer().getPluginManager().registerEvents(economyManageGUI, this);
        getServer().getPluginManager().registerEvents(effectsSettingsGUI, this);
        getServer().getPluginManager().registerEvents(autoMessageGUI, this);
        getServer().getPluginManager().registerEvents(customKitGUI, this);

        this.profileGUI = new ru.capturegame.gui.ProfileGUI(this);
        this.playerSettingsGUI = new ru.capturegame.gui.PlayerSettingsGUI(this);
        this.layoutEditorGUI = new ru.capturegame.gui.LayoutEditorGUI(this);
        getServer().getPluginManager().registerEvents(profileGUI, this);
        getServer().getPluginManager().registerEvents(playerSettingsGUI, this);
        getServer().getPluginManager().registerEvents(layoutEditorGUI, this);

        getCommand("game").setExecutor(new GameCommand(this));
        this.msgCommand = new ru.capturegame.chat.MsgCommand(this);
        getCommand("msg").setExecutor(msgCommand);
        getCommand("r").setExecutor(msgCommand);
        getCommand("ignore").setExecutor(msgCommand);
        getCommand("unignore").setExecutor(msgCommand);
        getCommand("game").setTabCompleter(new GameCommand(this));
        getCommand("rejoin").setExecutor(new RejoinCommand(this));
        getCommand("team").setExecutor(new ru.capturegame.commands.TeamChatCommand(this));
        getCommand("lc").setExecutor(new ru.capturegame.commands.LocalChatCommand(this));
        getCommand("pinfo").setExecutor(new ru.capturegame.commands.PlayerInfoCommand(this));
        getCommand("pinfo").setTabCompleter(new ru.capturegame.commands.PlayerInfoCommand(this));
        ru.capturegame.commands.EffectsCommand ec = new ru.capturegame.commands.EffectsCommand(this);
        getCommand("effects").setExecutor(ec);
        getCommand("effects").setTabCompleter(ec);
        getCommand("leave").setExecutor(new LeaveCommand(this));
        getCommand("points").setExecutor(new PointsCommand(this));
        SpecCommand specCmd = new SpecCommand(this);
        getCommand("spec").setExecutor(specCmd);
        getServer().getPluginManager().registerEvents(specCmd, this);

        // Команды для своих китов
        KitCommand kitCmd = new KitCommand(this);
        if (getCommand("kit") != null) {
            getCommand("kit").setExecutor(kitCmd);
        } else {
            getLogger().warning("Команда /kit не найдена в plugin.yml! Добавьте её.");
        }

        ru.capturegame.commands.GlowTestCommand glowTestCmd = new ru.capturegame.commands.GlowTestCommand(this);
        if (getCommand("glowtest") != null) getCommand("glowtest").setExecutor(glowTestCmd);

        ru.capturegame.listeners.LobbyListener lobbyListener = new LobbyListener(this);
        getServer().getPluginManager().registerEvents(lobbyListener, this);
        lobbyManager.setLobbyListener(lobbyListener);
        ru.capturegame.listeners.GameListener gameListener = new ru.capturegame.listeners.GameListener(this);
        getServer().getPluginManager().registerEvents(gameListener, this);
        gameManager.setGameListener(gameListener);
        getServer().getPluginManager().registerEvents(new CapturePointListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerQuitListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerJoinListener(this), this);
        getServer().getPluginManager().registerEvents(new ru.capturegame.listeners.HotbarListener(this), this);
        getServer().getPluginManager().registerEvents(new ru.capturegame.chat.ChatListener(this), this);
        this.customClassListener = new ru.capturegame.customclass.CustomClassListener(this);
        this.customClassEditorGUI = new ru.capturegame.customclass.CustomClassEditorGUI(this);
        this.classSelectGUI = new ru.capturegame.customclass.ClassSelectGUI(this);
        getServer().getPluginManager().registerEvents(customClassListener, this);
        getServer().getPluginManager().registerEvents(customClassEditorGUI, this);
        getServer().getPluginManager().registerEvents(classSelectGUI, this);
        getServer().getPluginManager().registerEvents(new ru.capturegame.customclass.WardenAuraTickListener(this), this);

        ru.capturegame.tab.TabIntegration.init(this);
        this.globalGlowManager = new ru.capturegame.utils.GlowManager(this);
        globalGlowManager.startProtection();

        this.nameTagManager = new ru.capturegame.utils.NameTagManager(this);
        getServer().getPluginManager().registerEvents(nameTagManager, this);
        nameTagManager.start();

        this.buildLimitListener = new ru.capturegame.listeners.BuildLimitListener(this);
        getServer().getPluginManager().registerEvents(buildLimitListener, this);

        this.tokenManager = new ru.capturegame.token.TokenManager(this);
        tokenManager.load();
        tokenManager.startDailyReset();

        this.groupSettingsGUI = new ru.capturegame.gui.GroupSettingsGUI(this);
        getServer().getPluginManager().registerEvents(groupSettingsGUI, this);

        // Регистрируем команду /tokens
        ru.capturegame.commands.TokensCommand tokensCmd = new ru.capturegame.commands.TokensCommand(this);
        if (getCommand("tokens") != null) {
            getCommand("tokens").setExecutor(tokensCmd);
            getCommand("tokens").setTabCompleter(tokensCmd);
        }

        getLogger().info("CapturePlugin успешно загружен!");
    }

    @Override
    public void onDisable() {
        if (msgCommand != null) msgCommand.saveIgnores();
        if (gameManager != null) gameManager.stopAllGames();
        if (lobbyManager != null) lobbyManager.saveAll();
        if (mapManager != null) mapManager.save();
        if (pluginConfig != null) pluginConfig.save();
        if (statsManager != null) statsManager.save();
        if (chatConfig != null) chatConfig.save();
        if (customKitManager != null) customKitManager.save();
        if (nameTagManager != null) nameTagManager.stop();
        if (tokenManager != null) tokenManager.stop();
        ru.capturegame.tab.TabIntegration.shutdown();
        if (globalGlowManager != null) globalGlowManager.stopProtection();
        getLogger().info("CapturePlugin выгружен.");
    }

    public static CapturePlugin getInstance() { return instance; }
    public PluginConfig getPluginConfig2() { return pluginConfig; }
    public LobbyManager getLobbyManager() { return lobbyManager; }
    public GameManager getGameManager() { return gameManager; }
    public MapManager getMapManager() { return mapManager; }
    public ru.capturegame.gui.MainGameGUI getMainGameGUI() { return mainGameGUI; }
    public ru.capturegame.gui.LobbyManageGUI getLobbyManageGUI() { return lobbyManageGUI; }
    public ru.capturegame.gui.MapManageGUI getMapManageGUI() { return mapManageGUI; }
    public ru.capturegame.gui.GlobalSettingsGUI getGlobalSettingsGUI() { return globalSettingsGUI; }
    public ru.capturegame.gui.MapSelectGUI getMapSelectGUI() { return mapSelectGUI; }
    public ru.capturegame.gui.KitSelectGUI getKitSelectGUI() { return kitSelectGUI; }
    public ru.capturegame.gui.KitEditorGUI getKitEditorGUI() { return kitEditorGUI; }
    public ru.capturegame.gui.TeamSelectGUI getTeamSelectGUI() { return teamSelectGUI; }
    public ru.capturegame.stats.StatsManager getStatsManager() { return statsManager; }
    public ru.capturegame.stats.LeaderboardManager getLeaderboardManager() { return leaderboardManager; }
    public ru.capturegame.gui.LeaderboardGUI getLeaderboardGUI() { return leaderboardGUI; }
    public ru.capturegame.effects.EffectsManager getEffectsManager() { return effectsManager; }
    public ru.capturegame.gui.EffectsShopGUI getEffectsShopGUI() { return effectsShopGUI; }
    public ru.capturegame.gui.EconomyManageGUI getEconomyManageGUI() { return economyManageGUI; }
    public ru.capturegame.gui.EffectsSettingsGUI getEffectsSettingsGUI() { return effectsSettingsGUI; }
    public ru.capturegame.chat.ChatConfig getChatConfig() { return chatConfig; }
    public ru.capturegame.gui.ChatSettingsGUI getChatSettingsGUI() { return chatSettingsGUI; }
    public ru.capturegame.chat.AutoMessageManager getAutoMessageManager() { return autoMessageManager; }
    public ru.capturegame.gui.AutoMessageGUI getAutoMessageGUI() { return autoMessageGUI; }
    public ru.capturegame.kit.KitManager getKitManager() { return kitManager; }
    public ru.capturegame.chat.MsgCommand getMsgCommand() { return msgCommand; }
    public ru.capturegame.customclass.CustomClassManager getCustomClassManager() { return customClassManager; }
    public ru.capturegame.customclass.CustomClassListener getCustomClassListener() { return customClassListener; }
    public ru.capturegame.customclass.CustomClassEditorGUI getCustomClassEditorGUI() { return customClassEditorGUI; }
    public ru.capturegame.customclass.ClassSelectGUI getClassSelectGUI() { return classSelectGUI; }
}
