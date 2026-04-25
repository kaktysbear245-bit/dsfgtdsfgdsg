package ru.capturegame.commands;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameSession;
import ru.capturegame.game.GameTeam;
import ru.capturegame.lobby.Lobby;
import ru.capturegame.utils.MessageUtils;

import java.util.*;

/**
 * /spec — GUI выбора игры для наблюдения.
 *
 * Макет (6 рядов = 54 слота):
 *   Слоты  0-44  — карточки игр (5 рядов × 9)
 *   Слоты 45-53  — нижняя панель: фильтры + украшения
 *
 * Фильтры:
 *   Слот 45 — рейтинговые
 *   Слот 46 — кастомлобби
 *   Слот 49 — сбросить
 */
public class SpecCommand implements CommandExecutor, Listener {

    private static final String GUI_TITLE_RAW = "Выбор игры для наблюдения";
    private static final String GUI_TITLE     = "§6✦ §lВыбор игры §6✦";

    // Слоты нижней панели
    private static final int SLOT_FILTER_RATING = 45;
    private static final int SLOT_FILTER_CUSTOM  = 46;
    private static final int SLOT_RESET          = 49;

    private final CapturePlugin plugin;
    private final Map<UUID, boolean[]> playerFilters = new HashMap<>();
    // Cooldown кликов: uuid -> время последнего клика (мс). Защита от двойного срабатывания.
    private final Map<UUID, Long> clickCooldown = new HashMap<>();
    private static final long CLICK_COOLDOWN_MS = 250;

    public SpecCommand(CapturePlugin plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    // ──────────────────────── команда ────────────────────────

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }
        if (plugin.getGameManager().getSessionByPlayer(player.getUniqueId()) != null) {
            MessageUtils.sendSystem(player, "&cВы уже в игре. Используйте &f/leave &cдля выхода.");
            return true;
        }
        List<GameSession> active = getActiveSessions();
        if (active.isEmpty()) {
            MessageUtils.sendSystem(player, "&cСейчас нет активных игр.");
            return true;
        }
        openGui(player, active);
        return true;
    }

    // ──────────────────────── GUI ────────────────────────

    private void openGui(Player player, List<GameSession> allActive) {
        boolean[] filters    = playerFilters.computeIfAbsent(player.getUniqueId(), k -> new boolean[2]);
        boolean ratingOnly   = filters[0];
        boolean customOnly   = filters[1];

        List<GameSession> filtered = applyFilters(allActive, filters);

        // Всегда 6 рядов (54 слота): 5 рядов под игры + 1 панель снизу
        Inventory inv = Bukkit.createInventory(null, 54, MessageUtils.colorize("&6✦ &l" + GUI_TITLE_RAW + " &6✦"));

        // ── Стеклянное дно панели (серые стёкла) ──
        ItemStack pane = makeItem(Material.BLACK_STAINED_GLASS_PANE, " ", Collections.emptyList());
        for (int i = 45; i < 54; i++) inv.setItem(i, pane);

        // ── Фильтр: рейтинговые (слот 45) ──
        inv.setItem(SLOT_FILTER_RATING, buildFilterItem(
            ratingOnly ? Material.COMPASS : Material.CLOCK,
            ratingOnly ? "&6&l⭐ Рейтинговые &a[ВКЛ]" : "&7⭐ Рейтинговые &8[выкл]",
            List.of(
                "&8▸ Показывать только рейтинговые игры",
                "",
                ratingOnly ? "&c▸ Нажми чтобы выключить" : "&a▸ Нажми чтобы включить"
            ),
            ratingOnly
        ));

        // ── Фильтр: кастом-лобби (слот 46) ──
        inv.setItem(SLOT_FILTER_CUSTOM, buildFilterItem(
            customOnly ? Material.WRITTEN_BOOK : Material.BOOK,
            customOnly ? "&e&l✎ Кастом-лобби &a[ВКЛ]" : "&7✎ Кастом-лобби &8[выкл]",
            List.of(
                "&8▸ Показывать только кастомные лобби",
                "",
                customOnly ? "&c▸ Нажми чтобы выключить" : "&a▸ Нажми чтобы включить"
            ),
            customOnly
        ));

        // ── Сброс фильтров (слот 49, центр) ──
        inv.setItem(SLOT_RESET, makeItem(Material.BARRIER, "&c&l✖ Сбросить фильтры",
            List.of("&8▸ Убрать все активные фильтры", "", "&a▸ Нажми чтобы сбросить")
        ));

        // ── Счётчик найденных игр (слот 53, правый угол) ──
        inv.setItem(53, makeItem(Material.ENDER_EYE,
            "&b&lИгр найдено: &f" + filtered.size(),
            List.of("&8▸ Из &7" + allActive.size() + " &8активных")
        ));

        // ── Карточки игр (слоты 0-44) ──
        if (filtered.isEmpty()) {
            // Ничего не найдено — сообщение по центру верхней части
            inv.setItem(22, makeItem(Material.BARRIER,
                "&c&lНет игр по заданному фильтру",
                List.of("&8▸ Попробуй изменить или сбросить фильтры")
            ));
        } else {
            for (int i = 0; i < filtered.size() && i < 45; i++) {
                inv.setItem(i, buildGameCard(filtered.get(i)));
            }
        }

        player.openInventory(inv);
    }

    /** Красивая карточка одной игры */
    private ItemStack buildGameCard(GameSession s) {
        Lobby lobby      = findLobby(s);
        String lobbyName = lobby != null ? lobby.getDisplayName() : "Неизвестное лобби";

        // Иконка — Глаз Края для рейтинга, Голова зомби для обычной, Книга для кастома
        Material icon;
        if (lobby != null && lobby.isCustom()) {
            icon = Material.WRITTEN_BOOK;
        } else if (s.isRatingEnabled()) {
            icon = Material.ENDER_EYE;
        } else {
            icon = Material.COMPASS;
        }

        // Название карточки
        String badge = s.isRatingEnabled()
            ? "§6⭐ §l"
            : (lobby != null && lobby.isCustom() ? "§e✎ §l" : "§b▶ §l");
        String title = badge + lobbyName;

        // Строим lore
        List<String> lore = new ArrayList<>();
        lore.add("&8▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");

        // Карта и режим
        lore.add("  &7Карта:          &f" + s.getMap().getName());
        lore.add("  &7Режим:          " + (s.isRatingEnabled() ? "&6&l★ РЕЙТИНГ" : "&7Обычный"));

        lore.add("&8▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");

        // Игроки / команды / точки
        lore.add("  &7Игроков:        &e" + s.getPlayerIds().size());
        lore.add("  &7Команд:         &e" + s.getTeams().size());
        lore.add("  &7Точек захвата:  &e" + s.getCapturePoints().size());

        lore.add("&8▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");

        // Команды с очками
        lore.add("  &7Счёт команд:");
        for (GameTeam t : s.getTeams()) {
            // Полоска прогресса (до pointsToWin)
            int pts     = t.getPoints();
            int toWin   = s.getPointsToWin();
            int filled  = toWin > 0 ? (int) Math.round((double) pts / toWin * 8) : 0;
            filled = Math.min(8, filled);
            StringBuilder bar = new StringBuilder();
            for (int j = 0; j < 8; j++) bar.append(j < filled ? "█" : "░");

            lore.add("  " + t.getFormattedName()
                + " &f" + pts + "/" + toWin
                + " &8[&a" + bar + "&8]");
        }

        lore.add("&8▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
        lore.add("  &a▶ Нажмите для наблюдения");

        return makeItem(icon, title, lore);
    }

    // ──────────────────────── клик ────────────────────────

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        // Сравниваем plain-текст заголовка
        String title = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
            .plainText().serialize(event.getView().title());
        if (!title.contains(GUI_TITLE_RAW)) return;
        event.setCancelled(true);

        // Защита от двойного срабатывания (off-hand дублирует события)
        long now = System.currentTimeMillis();
        long last = clickCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < CLICK_COOLDOWN_MS) return;
        clickCooldown.put(player.getUniqueId(), now);

        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getInventory().getSize()) return;

        if (slot == SLOT_FILTER_RATING) {
            toggle(player, 0, "рейтинговых");
            return;
        }
        if (slot == SLOT_FILTER_CUSTOM) {
            toggle(player, 1, "кастом-лобби");
            return;
        }
        if (slot == SLOT_RESET) {
            playerFilters.put(player.getUniqueId(), new boolean[2]);
            org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> openGui(player, getActiveSessions()));
            return;
        }
        if (slot >= 45) return; // остальные слоты панели — декор

        // Карточка игры
        List<GameSession> allActive = getActiveSessions();
        boolean[] filters = playerFilters.getOrDefault(player.getUniqueId(), new boolean[2]);
        List<GameSession> filtered = applyFilters(allActive, filters);
        if (slot >= filtered.size()) return;

        player.closeInventory();
        joinSpectator(player, filtered.get(slot));
    }

    // ──────────────────────── утилиты ────────────────────────

    private void toggle(Player player, int idx, String label) {
        boolean[] f = playerFilters.computeIfAbsent(player.getUniqueId(), k -> new boolean[2]);
        f[idx] = !f[idx];
        // Открываем GUI на следующий тик — предотвращает повторный InventoryClickEvent
        // от смены инвентаря в том же тике
        org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> openGui(player, getActiveSessions()));
    }

    private List<GameSession> getActiveSessions() {
        List<GameSession> list = new ArrayList<>(plugin.getGameManager().getAllSessions());
        list.removeIf(s -> !s.isActive());
        return list;
    }

    private List<GameSession> applyFilters(List<GameSession> sessions, boolean[] f) {
        List<GameSession> out = new ArrayList<>(sessions);
        if (f[0]) out.removeIf(s -> !s.isRatingEnabled());
        if (f[1]) out.removeIf(s -> { Lobby l = findLobby(s); return l == null || !l.isCustom(); });
        return out;
    }

    private Lobby findLobby(GameSession s) {
        return plugin.getLobbyManager().getAllLobbies().stream()
            .filter(l -> l.getActiveSessions().contains(s.getSessionId()))
            .findFirst().orElse(null);
    }

    private void joinSpectator(Player player, GameSession session) {
        session.addSpectator(player);
        MessageUtils.sendSystem(player,
            "&7Вы наблюдаете за игрой на карте &f" + session.getMap().getName() + "&7. Выйти: &f/leave");
    }

    // ──────────────────────── items ────────────────────────

    private ItemStack buildFilterItem(Material mat, String name, List<String> lore, boolean active) {
        ItemStack item = makeItem(mat, name, lore);
        if (active) {
            item.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.UNBREAKING, 1);
            ItemMeta meta = item.getItemMeta();
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack makeItem(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta  = item.getItemMeta();
        meta.displayName(MessageUtils.colorize(name));
        List<net.kyori.adventure.text.Component> lc = new ArrayList<>();
        for (String s : lore) lc.add(MessageUtils.colorize(s));
        meta.lore(lc);
        meta.addItemFlags(
            org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES,
            org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS
        );
        item.setItemMeta(meta);
        return item;
    }
}
