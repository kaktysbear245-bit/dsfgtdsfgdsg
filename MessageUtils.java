package ru.capturegame.tab;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import ru.capturegame.CapturePlugin;
import ru.capturegame.stats.StatsManager;

/**
 * Интеграция с TAB plugin (NEZNAMY) через PlaceholderAPI.
 *
 * TAB автоматически подхватывает placeholder'ы зарегистрированные в PAPI.
 * Для работы нужны оба плагина: TAB и PlaceholderAPI.
 *
 * Доступные placeholder'ы:
 *   %capturegame_kd%        - K/D рейтинг
 *   %capturegame_kills%     - Убийства
 *   %capturegame_deaths%    - Смерти
 *   %capturegame_wins%      - Победы
 *   %capturegame_losses%    - Поражения
 *   %capturegame_rating%    - Рейтинг (ELO)
 *   %capturegame_coins%     - Монеты
 *   %capturegame_seacoins%  - Си-коины
 *   %capturegame_mspt%       - MSPT сервера (мс, среднее за последние 100 тиков)
 *
 * Пример в TAB config.yml:
 *   header: "%capturegame_rating% ELO | %capturegame_kd% K/D"
 *   footer: "Убийств: %capturegame_kills% | Монет: %capturegame_coins%"
 */
public class TabIntegration {

    private static CapturePlugin plugin;
    private static CaptureGameExpansion expansion;
    private static boolean registered = false;

    public static void init(CapturePlugin pluginInstance) {
        plugin = pluginInstance;

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") == null) {
            plugin.getLogger().info("PlaceholderAPI не найден — интеграция с TAB отключена.");
            return;
        }

        if (Bukkit.getPluginManager().getPlugin("TAB") == null) {
            plugin.getLogger().info("TAB не найден — placeholder'ы всё равно зарегистрированы через PAPI.");
        }

        expansion = new CaptureGameExpansion(plugin);
        if (expansion.register()) {
            registered = true;
            plugin.getLogger().info("TAB/PAPI интеграция включена! Зарегистрировано 9 placeholder'ов (включая %capturegame_rating%, %capturegame_mspt%).");
        } else {
            plugin.getLogger().warning("Не удалось зарегистрировать PAPI placeholder'ы.");
        }
    }

    public static void shutdown() {
        if (expansion != null && registered) {
            expansion.unregister();
            registered = false;
        }
    }

    public static boolean isRegistered() {
        return registered;
    }

    /**
     * Совместимость со старым кодом.
     * В PAPI-подходе TAB сам запрашивает placeholder'ы при рендере —
     * принудительного push-обновления не требуется.
     */
    public static void updatePlayer(Player player) {
        // no-op: PAPI/TAB обновляет значения при следующем рендере автоматически
    }

    // -------------------------------------------------------------------
    // PlaceholderAPI expansion
    // -------------------------------------------------------------------

    public static class CaptureGameExpansion extends PlaceholderExpansion {

        private final CapturePlugin plugin;

        public CaptureGameExpansion(CapturePlugin plugin) {
            this.plugin = plugin;
        }

        @Override
        public @NotNull String getIdentifier() {
            return "capturegame";
        }

        @Override
        public @NotNull String getAuthor() {
            return "CaptureGame";
        }

        @Override
        public @NotNull String getVersion() {
            return plugin.getDescription().getVersion();
        }

        /** Не выгружать при /papi reload */
        @Override
        public boolean persist() {
            return true;
        }

        @Override
        public String onRequest(OfflinePlayer player, @NotNull String params) {
            if (plugin.getStatsManager() == null || player == null) return "0";

            switch (params.toLowerCase()) {
                case "kd":
                    return getKD(player);
                case "kills":
                    return getStat(player, StatsManager.StatType.KILLS);
                case "deaths":
                    return getStat(player, StatsManager.StatType.DEATHS);
                case "wins":
                    return getStat(player, StatsManager.StatType.WINS);
                case "losses":
                    return getStat(player, StatsManager.StatType.LOSSES);
                case "rating":
                    return getStat(player, StatsManager.StatType.RATING);
                case "coins":
                    return getStat(player, StatsManager.StatType.COINS);
                case "seacoins":
                    return getStat(player, StatsManager.StatType.SEACOINS);
                case "ingame":
                    // true если игрок сейчас в активной игровой сессии
                    // Используется в TAB config: disable-condition: '%capturegame_ingame%=true'
                    if (player.getPlayer() == null) return "false";
                    boolean inGame = plugin.getGameManager().getSessionByPlayer(player.getUniqueId()) != null;
                    return inGame ? "true" : "false";
                case "mspt":
                    // Среднее время тика сервера в миллисекундах (MSPT)
                    // Норма <= 50 мс (20 TPS). Чем выше — тем больше лаг.
                    // Использование в TAB: %capturegame_mspt% мс
                    long[] tickTimes = Bukkit.getServer().getTickTimes();
                    long totalNs = 0;
                    for (long t : tickTimes) totalNs += t;
                    double avgMspt = (totalNs / (double) tickTimes.length) / 1_000_000.0;
                    return String.format("%.2f", avgMspt);
                default:
                    return null;
            }
        }

        @Override
        public String onPlaceholderRequest(Player player, @NotNull String params) {
            return onRequest(player, params);
        }

        private String getKD(OfflinePlayer player) {
            int kills  = plugin.getStatsManager().get(player.getUniqueId(), StatsManager.StatType.KILLS);
            int deaths = plugin.getStatsManager().get(player.getUniqueId(), StatsManager.StatType.DEATHS);
            if (deaths == 0) return kills == 0 ? "0.00" : kills + ".00";
            return String.format("%.2f", (double) kills / deaths);
        }

        private String getStat(OfflinePlayer player, StatsManager.StatType type) {
            return String.valueOf(plugin.getStatsManager().get(player.getUniqueId(), type));
        }
    }
}
