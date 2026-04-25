package ru.capturegame.listeners;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.EquipmentSlot;
import ru.capturegame.CapturePlugin;
import ru.capturegame.lobby.Lobby;
import ru.capturegame.utils.MessageUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class LobbyListener implements Listener {

    private final CapturePlugin plugin;
    private final Map<UUID, String> playerOnLobby = new HashMap<>();
    private final Map<UUID, org.bukkit.scheduler.BukkitTask> pendingLeave = new HashMap<>();

    public LobbyListener(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    // ── Компас быстрого старта ──────────────────────────────
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();

        // Обработка взрывов
        Lobby explosionLobby = getExplosionLobby(player);
        if (explosionLobby != null) {
            if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
                event.setCancelled(true);
                Block clicked = event.getClickedBlock();
                if (clicked != null && clicked.getType() != Material.AIR) {
                    plugin.getExplosionManager().explode(player, clicked, explosionLobby.getId(), explosionLobby.isExplosionParticles());
                }
                return;
            }
        }

        // Быстрый старт (компас)
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getItem() == null || event.getItem().getType() != Material.COMPASS) return;
        if (!event.getItem().hasItemMeta() || !event.getItem().getItemMeta().hasDisplayName()) return;
        String name = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                .plainText().serialize(event.getItem().getItemMeta().displayName());
        if (!name.contains("Быстрый старт")) return;

        event.setCancelled(true);
        for (Lobby lobby : plugin.getLobbyManager().getAllLobbies()) {
            if (player.getUniqueId().equals(lobby.getOwnerUUID())
                    && lobby.getStatus() == Lobby.LobbyStatus.WAITING) {
                if (lobby.getPlayersOnPlatform().isEmpty()) {
                    MessageUtils.sendSystem(player, "&cНет игроков на платформе!");
                    return;
                }
                MessageUtils.sendSystem(player, "&aДосрочный старт!");
                plugin.getLobbyManager().forceStart(lobby);
                return;
            }
        }
        MessageUtils.sendSystem(player, "&cВы не являетесь владельцем активного лобби.");
    }

    // ── Взрывы: регистрация блоков поставленных игроками ──
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        Lobby explosionLobby = getExplosionLobby(player);
        if (explosionLobby != null) {
            plugin.getExplosionManager().registerPlayerPlaced(event.getBlock(), explosionLobby.getId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Lobby explosionLobby = getExplosionLobby(player);
        if (explosionLobby != null) {
            plugin.getExplosionManager().unregisterPlayerPlaced(event.getBlock(), explosionLobby.getId());
        }
    }

    /** Возвращает лобби с включёнными взрывами, в котором находится игрок (и в IN_GAME) */
    private Lobby getExplosionLobby(Player player) {
        ru.capturegame.game.GameSession session = plugin.getGameManager().getSessionByPlayer(player.getUniqueId());
        if (session == null) return null;
        String sessionId = session.getSessionId();
        for (Lobby lobby : plugin.getLobbyManager().getAllLobbies()) {
            if (lobby.isExplosionEnabled() && lobby.getActiveSessions().contains(sessionId)) {
                return lobby;
            }
        }
        return null;
    }

    // ── Движение по платформам ──────────────────────────────
    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (event.getFrom().getBlockX() == event.getTo().getBlockX()
                && event.getFrom().getBlockY() == event.getTo().getBlockY()
                && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) return;

        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        // Режим редактирования кита — движение разрешено
        if (plugin.getCustomKitManager().isEditing(uuid)) {
            return;
        }

        if (plugin.getGameManager().getSessionByPlayer(uuid) != null) return;

        Lobby currentLobby = plugin.getLobbyManager().getLobbyAtLocation(event.getTo());
        String prevLobbyId = playerOnLobby.get(uuid);

        if (currentLobby != null) {
            String currentId = currentLobby.getId();
            org.bukkit.scheduler.BukkitTask pending = pendingLeave.remove(uuid);
            if (pending != null) pending.cancel();

            if (!currentId.equals(prevLobbyId)) {
                if (prevLobbyId != null) {
                    Lobby prevLobby = plugin.getLobbyManager().getLobby(prevLobbyId);
                    if (prevLobby != null) plugin.getLobbyManager().onPlayerLeave(player, prevLobby);
                }
                playerOnLobby.put(uuid, currentId);
                plugin.getLobbyManager().onPlayerStep(player, currentLobby);
            }
        } else {
            if (prevLobbyId != null && !pendingLeave.containsKey(uuid)) {
                org.bukkit.scheduler.BukkitTask task = org.bukkit.Bukkit.getScheduler()
                        .runTaskLater(plugin, () -> {
                    pendingLeave.remove(uuid);
                    if (!player.isOnline()) { playerOnLobby.remove(uuid); return; }
                    Lobby recheck = plugin.getLobbyManager().getLobbyAtLocation(player.getLocation());
                    if (recheck != null) return;
                    String lobbyId = playerOnLobby.remove(uuid);
                    if (lobbyId != null) {
                        Lobby lobby = plugin.getLobbyManager().getLobby(lobbyId);
                        if (lobby != null) plugin.getLobbyManager().onPlayerLeave(player, lobby);
                    }
                }, 3L);
                pendingLeave.put(uuid, task);
            }
        }
    }

    public void clearPlayer(UUID uuid) {
        String lobbyId = playerOnLobby.remove(uuid);
        if (lobbyId != null) {
            Lobby lobby = plugin.getLobbyManager().getLobby(lobbyId);
            if (lobby != null) lobby.removePlayer(uuid);
        }
    }

    public void clearLobbyPlayers(String lobbyId) {
        playerOnLobby.entrySet().removeIf(e -> lobbyId.equals(e.getValue()));
    }
}
