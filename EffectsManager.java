package ru.capturegame.gui;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameTeam;
import ru.capturegame.utils.MessageUtils;

import java.util.*;
import java.util.function.Consumer;

public class TeamSelectGUI implements Listener {

    private final CapturePlugin plugin;

    private final Map<String, Map<UUID, String>>   selections    = new HashMap<>();
    private final Map<String, List<UUID>>           sessionPlayers = new HashMap<>();
    private final Map<String, List<GameTeam>>       sessionTeams   = new HashMap<>();
    private final Map<String, int[]>                remaining      = new HashMap<>();
    private final Map<UUID, String>                 playerSession  = new HashMap<>();
    private final Map<String, Consumer<Map<UUID,String>>> callbacks = new HashMap<>();
    private final Map<String, org.bukkit.scheduler.BukkitTask> timers = new HashMap<>();

    // Инвентари которые сейчас открыты — обновляем содержимое без переоткрытия
    private final Map<UUID, Inventory> openInventories = new HashMap<>();

    private static final int TIMEOUT = 15;

    public TeamSelectGUI(CapturePlugin plugin) { this.plugin = plugin; }

    // ── Запуск ──────────────────────────────────────────────────────
    public void show(String sessionId, List<Player> players, List<GameTeam> teams,
                     Consumer<Map<UUID,String>> onDone) {

        plugin.getLogger().info("[TeamSelect] show() players=" + players.size() + " teams=" + teams.size());

        Map<UUID,String> sel = new HashMap<>();
        List<UUID> uuids = new ArrayList<>();
        for (Player p : players) uuids.add(p.getUniqueId());

        selections.put(sessionId, sel);
        sessionPlayers.put(sessionId, uuids);
        sessionTeams.put(sessionId, teams);
        callbacks.put(sessionId, onDone);
        remaining.put(sessionId, new int[]{TIMEOUT});

        for (UUID uid : uuids) playerSession.put(uid, sessionId);

        // Открываем GUI через 5 тиков
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Player p : players) {
                if (p.isOnline()) {
                    Inventory inv = buildInv(sessionId, p);
                    openInventories.put(p.getUniqueId(), inv);
                    p.openInventory(inv);
                }
            }
        }, 5L);

        // Таймер: обновляет заголовок actionbar, проверяет завершение
        org.bukkit.scheduler.BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int[] rem = remaining.get(sessionId);
            if (rem == null) return;
            rem[0]--;

            // Показываем оставшееся время через actionbar
            for (UUID uid : uuids) {
                Player p = Bukkit.getPlayer(uid);
                if (p != null && p.isOnline()) {
                    p.sendActionBar(MessageUtils.colorize("&eВыбор команды: &c" + rem[0] + " &eсек."));
                }
            }

            boolean allChose = uuids.stream().allMatch(uid ->
                    sel.containsKey(uid) || Bukkit.getPlayer(uid) == null);

            if (rem[0] <= 0 || allChose) finish(sessionId);

        }, 20L, 20L);
        timers.put(sessionId, task);
    }

    // ── Построить инвентарь ──────────────────────────────────────────
    private Inventory buildInv(String sessionId, Player viewer) {
        List<GameTeam> teams  = sessionTeams.get(sessionId);
        List<UUID>     uuids  = sessionPlayers.get(sessionId);
        Map<UUID,String> sel  = selections.get(sessionId);
        int[] rem             = remaining.get(sessionId);
        if (teams == null || uuids == null || sel == null) return Bukkit.createInventory(null, 27, "Выбор команды");

        int totalPlayers = uuids.size();
        int secs = rem != null ? rem[0] : 0;

        Inventory inv = Bukkit.createInventory(null, 27, "§6Выбор команды §e" + secs + " §6сек.");

        // Чёрный фон
        ItemStack bg = pane(Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < 27; i++) inv.setItem(i, bg);

        int[] slots = teamSlots(teams.size());
        for (int i = 0; i < teams.size(); i++) {
            GameTeam team = teams.get(i);
            int max = totalPlayers / teams.size() + (i < totalPlayers % teams.size() ? 1 : 0);

            List<String> members = new ArrayList<>();
            for (Map.Entry<UUID,String> e : sel.entrySet()) {
                if (e.getValue().equals(team.getId())) {
                    Player p = Bukkit.getPlayer(e.getKey());
                    members.add("&7" + (p != null ? p.getName() : "?"));
                }
            }

            boolean isFull   = members.size() >= max;
            boolean isMyTeam = team.getId().equals(sel.get(viewer.getUniqueId()));

            List<String> lore = new ArrayList<>();
            lore.add("&7Мест: &f" + members.size() + "&7/&f" + max);
            if (!members.isEmpty()) {
                lore.add("&8──────────────");
                lore.addAll(members);
            }
            lore.add("&8──────────────");
            if      (isMyTeam) lore.add("&a✔ Вы выбрали");
            else if (isFull)   lore.add("&cЗаполнено");
            else               lore.add("&eНажмите для выбора");

            String name = (isMyTeam ? "&a✔ " : "") + team.getFormattedName();
            inv.setItem(slots[i], makeGlass(team.getColor(), isFull, name, lore));
        }
        return inv;
    }

    // ── Обновить содержимое без переоткрытия ─────────────────────────
    private void refreshAll(String sessionId) {
        List<UUID> uuids = sessionPlayers.get(sessionId);
        if (uuids == null) return;
        for (UUID uid : uuids) {
            Player p = Bukkit.getPlayer(uid);
            Inventory existing = openInventories.get(uid);
            if (p == null || !p.isOnline() || existing == null) continue;
            // Обновляем слоты прямо в открытом инвентаре
            Inventory fresh = buildInv(sessionId, p);
            for (int s = 0; s < 27; s++) existing.setItem(s, fresh.getItem(s));
        }
    }

    // ── Завершение ───────────────────────────────────────────────────
    private void finish(String sessionId) {
        org.bukkit.scheduler.BukkitTask t = timers.remove(sessionId);
        if (t != null) t.cancel();

        Map<UUID,String>          sel    = selections.remove(sessionId);
        List<UUID>                uuids  = sessionPlayers.remove(sessionId);
        List<GameTeam>            teams  = sessionTeams.remove(sessionId);
        Consumer<Map<UUID,String>> cb    = callbacks.remove(sessionId);
        remaining.remove(sessionId);

        if (sel == null || uuids == null || cb == null) return;

        for (UUID uid : uuids) {
            playerSession.remove(uid);
            openInventories.remove(uid);
            Player p = Bukkit.getPlayer(uid);
            if (p != null) p.closeInventory();
        }

        if (teams != null) assignRemaining(sel, uuids, teams);
        cb.accept(sel);
    }

    private void assignRemaining(Map<UUID,String> sel, List<UUID> uuids, List<GameTeam> teams) {
        Map<String,Integer> counts = new HashMap<>();
        for (GameTeam t : teams) counts.put(t.getId(), 0);
        for (String tid : sel.values()) counts.merge(tid, 1, Integer::sum);

        List<UUID> unassigned = new ArrayList<>();
        for (UUID uid : uuids) if (!sel.containsKey(uid)) unassigned.add(uid);
        Collections.shuffle(unassigned, new Random());

        for (UUID uid : unassigned) {
            GameTeam least = teams.stream()
                    .min(Comparator.comparingInt(t -> counts.getOrDefault(t.getId(), 0)))
                    .orElse(teams.get(0));
            sel.put(uid, least.getId());
            counts.merge(least.getId(), 1, Integer::sum);
        }
    }

    // ── Клики ────────────────────────────────────────────────────────
    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = plain(event.getView().title());
        if (!title.startsWith("Выбор команды")) return;
        event.setCancelled(true);

        UUID uuid = player.getUniqueId();
        String sessionId = playerSession.get(uuid);
        if (sessionId == null) return;

        Map<UUID,String>  sel   = selections.get(sessionId);
        List<GameTeam>    teams = sessionTeams.get(sessionId);
        List<UUID>        uuids = sessionPlayers.get(sessionId);
        if (sel == null || teams == null || uuids == null) return;

        int slot = event.getRawSlot();
        if (slot < 0 || slot >= 27) return;

        int[] slots = teamSlots(teams.size());
        int totalPlayers = uuids.size();

        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != slot) continue;
            GameTeam team = teams.get(i);
            int max = totalPlayers / teams.size() + (i < totalPlayers % teams.size() ? 1 : 0);
            long occupied = sel.values().stream().filter(tid -> tid.equals(team.getId())).count();

            // Уже выбрал — нельзя менять
            if (sel.containsKey(uuid)) {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.5f);
                player.sendActionBar(ru.capturegame.utils.MessageUtils.colorize("&cВы уже выбрали команду!"));
                return;
            }

            if (occupied >= max) {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.5f);
                return;
            }
            sel.put(uuid, team.getId());
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.3f);
            refreshAll(sessionId);
            return;
        }
    }

    // ── Нельзя закрыть ───────────────────────────────────────────────
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        UUID uuid = player.getUniqueId();
        String sessionId = playerSession.get(uuid);
        if (sessionId == null) return;
        if (!title(event.getView().title()).startsWith("Выбор команды")) return;

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || !playerSession.containsKey(uuid)) return;
            Inventory inv = openInventories.get(uuid);
            if (inv != null) player.openInventory(inv);
        }, 1L);
    }

    public void cancel(String sessionId) {
        org.bukkit.scheduler.BukkitTask t = timers.remove(sessionId);
        if (t != null) t.cancel();
        List<UUID> uuids = sessionPlayers.remove(sessionId);
        selections.remove(sessionId);
        sessionTeams.remove(sessionId);
        remaining.remove(sessionId);
        callbacks.remove(sessionId);
        if (uuids != null) {
            for (UUID uid : uuids) {
                playerSession.remove(uid);
                openInventories.remove(uid);
                Player p = Bukkit.getPlayer(uid);
                if (p != null) p.closeInventory();
            }
        }
    }

    // ── Утилиты ──────────────────────────────────────────────────────
    private int[] teamSlots(int count) {
        return switch (count) {
            case 2 -> new int[]{11, 15};
            case 3 -> new int[]{10, 13, 16};
            case 4 -> new int[]{10, 12, 14, 16};
            case 5 -> new int[]{9, 11, 13, 15, 17};
            case 6 -> new int[]{9, 11, 13, 10, 12, 14};
            case 7 -> new int[]{9, 10, 11, 12, 13, 14, 15};
            case 8 -> new int[]{9, 10, 11, 12, 13, 14, 15, 16};
            default -> { int[] s = new int[count]; for (int i=0;i<count;i++) s[i]=i+9; yield s; }
        };
    }

    private ItemStack makeGlass(String color, boolean full, String name, List<String> lore) {
        Material mat = full ? Material.GRAY_STAINED_GLASS : switch (color.toUpperCase()) {
            case "RED"               -> Material.RED_STAINED_GLASS;
            case "GREEN"             -> Material.GREEN_STAINED_GLASS;
            case "LIME"              -> Material.LIME_STAINED_GLASS;
            case "BLUE"              -> Material.BLUE_STAINED_GLASS;
            case "YELLOW", "GOLD"    -> Material.YELLOW_STAINED_GLASS;
            case "CYAN"              -> Material.CYAN_STAINED_GLASS;
            case "PURPLE","MAGENTA"  -> Material.PURPLE_STAINED_GLASS;
            case "PINK"              -> Material.PINK_STAINED_GLASS;
            case "ORANGE"            -> Material.ORANGE_STAINED_GLASS;
            case "WHITE"             -> Material.WHITE_STAINED_GLASS;
            case "LIGHT_BLUE"        -> Material.LIGHT_BLUE_STAINED_GLASS;
            case "BROWN"             -> Material.BROWN_STAINED_GLASS;
            default                  -> Material.BLUE_STAINED_GLASS;
        };
        return makeItem(mat, name, lore);
    }

    private ItemStack pane(Material mat) {
        ItemStack i = new ItemStack(mat);
        ItemMeta m = i.getItemMeta();
        m.displayName(net.kyori.adventure.text.Component.empty());
        i.setItemMeta(m);
        return i;
    }

    private ItemStack makeItem(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MessageUtils.colorize(name));
        List<net.kyori.adventure.text.Component> lc = new ArrayList<>();
        for (String s : lore) lc.add(MessageUtils.colorize(s));
        meta.lore(lc);
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    private String plain(net.kyori.adventure.text.Component c) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(c);
    }
    private String title(net.kyori.adventure.text.Component c) { return plain(c); }
}
