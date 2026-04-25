package ru.capturegame.utils;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import ru.capturegame.game.GameSession;
import ru.capturegame.game.GameTeam;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Отправляет team-пакеты напрямую через NMS reflection.
 * TAB не может перехватить пакеты на сетевом уровне.
 */
public class GlowManager {

    private final Plugin plugin;
    private final Map<UUID, List<String>> playerTeamNames = new ConcurrentHashMap<>();

    // NMS классы и методы — инициализируются один раз
    private static boolean nmsReady = false;
    private static Class<?> packetTeamClass;
    private static Class<?> scoreboardClass;
    private static Class<?> playerTeamClass;
    private static Class<?> chatFormattingClass;
    private static Object chatGreen;
    private static Object chatRed;
    private static Object chatBlue;
    private static Object chatYellow;
    private static Object chatGold;
    private static Object chatAqua;
    private static Object chatLightPurple;
    private static Object chatDarkRed;
    private static Object chatDarkGreen;
    private static Object chatDarkBlue;
    private static Object chatDarkAqua;
    private static Object chatDarkPurple;
    private static Object chatGray;
    private static Object chatDarkGray;
    private static Object chatBlack;
    private static Object chatWhite;

    static {
        try {
            packetTeamClass   = Class.forName("net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket");
            scoreboardClass   = Class.forName("net.minecraft.world.scores.Scoreboard");
            playerTeamClass   = Class.forName("net.minecraft.world.scores.PlayerTeam");
            chatFormattingClass = Class.forName("net.minecraft.ChatFormatting");
            for (Object c : chatFormattingClass.getEnumConstants()) {
                switch (((Enum<?>) c).name()) {
                    case "GREEN"        -> chatGreen       = c;
                    case "RED"          -> chatRed         = c;
                    case "BLUE"         -> chatBlue        = c;
                    case "YELLOW"       -> chatYellow      = c;
                    case "GOLD"         -> chatGold        = c;
                    case "AQUA"         -> chatAqua        = c;
                    case "LIGHT_PURPLE" -> chatLightPurple = c;
                    case "DARK_RED"     -> chatDarkRed     = c;
                    case "DARK_GREEN"   -> chatDarkGreen   = c;
                    case "DARK_BLUE"    -> chatDarkBlue    = c;
                    case "DARK_AQUA"    -> chatDarkAqua    = c;
                    case "DARK_PURPLE"  -> chatDarkPurple  = c;
                    case "GRAY"         -> chatGray        = c;
                    case "DARK_GRAY"    -> chatDarkGray    = c;
                    case "BLACK"        -> chatBlack       = c;
                    case "WHITE"        -> chatWhite       = c;
                }
            }
            nmsReady = true;
            Bukkit.getLogger().info("[GlowManager] NMS инициализирован успешно.");
        } catch (Exception e) {
            Bukkit.getLogger().warning("[GlowManager] NMS недоступен: " + e.getMessage());
        }
    }

    public GlowManager(Plugin plugin) {
        this.plugin = plugin;
    }

    public void applyGlow(Player player, GameSession session) {
        sendTeamPackets(player, session);
        player.removePotionEffect(PotionEffectType.GLOWING);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) giveGlowEffect(player);
        }, 5L);
    }

    public void applyGlowAll(GameSession session) {
        for (UUID uid : session.getPlayerIds()) {
            Player p = Bukkit.getPlayer(uid);
            if (p != null) sendTeamPackets(p, session);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (UUID uid : session.getPlayerIds()) {
                Player p = Bukkit.getPlayer(uid);
                if (p != null && p.isOnline()) giveGlowEffect(p);
            }
        }, 5L);
    }

    public void applyScoreboard(Player player, GameSession session) {
        sendTeamPackets(player, session);
    }

    public void removeGlow(Player player) {
        player.removePotionEffect(PotionEffectType.GLOWING);
        sendRemovePackets(player);
        playerTeamNames.remove(player.getUniqueId());
        player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }

    public void giveGlowEffect(Player player) {
        player.addPotionEffect(new PotionEffect(
                PotionEffectType.GLOWING, Integer.MAX_VALUE, 0, false, false, false));
    }

    public void startProtection() {
        // Переотправляем пакеты каждые 20 тиков на случай если клиент потерял
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID uid : playerTeamNames.keySet()) {
                Player p = Bukkit.getPlayer(uid);
                if (p == null || !p.isOnline()) continue;
                if (!p.hasPotionEffect(PotionEffectType.GLOWING)) giveGlowEffect(p);
            }
        }, 20L, 20L);
    }

    public void stopProtection() {
        playerTeamNames.clear();
    }

    // =================== Вредины суммонера — свечение ===================

    /**
     * Отправляет конкретному игроку NMS-пакет создания команды для вредины
     * с цветом команды хозяина. Если NMS недоступен — добавляет в Bukkit scoreboard.
     * Вызывается из CustomClassListener при призыве вредин.
     */
    public void addVexGlow(Player viewer, org.bukkit.entity.Vex vex, org.bukkit.ChatColor ownerColor) {
        String teamName = "vx" + vex.getEntityId();
        if (teamName.length() > 16) teamName = teamName.substring(0, 16);
        String entry = vex.getUniqueId().toString();

        if (nmsReady) {
            try {
                Object connection = getConnection(viewer);
                Method sendMethod = getSendMethod(connection);
                Object dummyScoreboard = scoreboardClass.getDeclaredConstructors()[0].newInstance();

                java.lang.reflect.Constructor<?> ctor = playerTeamClass.getDeclaredConstructors()[0];
                ctor.setAccessible(true);
                Object nmsTeam = ctor.getParameterCount() == 2
                        ? ctor.newInstance(dummyScoreboard, teamName)
                        : ctor.newInstance(new Object[ctor.getParameterCount()]);

                // Цвет команды хозяина
                Object nmsColor = resolveNmsColorByChat(ownerColor);
                if (nmsColor != null) setTeamColor(nmsTeam, nmsColor);

                addTeamMembers(nmsTeam, java.util.List.of(entry));
                Object packet = buildCreatePacket(nmsTeam);
                if (packet != null) sendMethod.invoke(connection, packet);
                return;
            } catch (Exception e) {
                plugin.getLogger().fine("[GlowManager] vex NMS: " + e.getMessage());
            }
        }
        // Fallback — Bukkit scoreboard
        try {
            org.bukkit.scoreboard.Scoreboard sb = viewer.getScoreboard();
            if (sb == null || sb == Bukkit.getScoreboardManager().getMainScoreboard()) {
                sb = Bukkit.getScoreboardManager().getNewScoreboard();
                viewer.setScoreboard(sb);
            }
            org.bukkit.scoreboard.Team t = sb.getTeam(teamName);
            if (t == null) t = sb.registerNewTeam(teamName);
            net.kyori.adventure.text.format.NamedTextColor nc = chatColorToNamed(ownerColor);
            if (nc != null) t.color(nc);
            t.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY,
                        org.bukkit.scoreboard.Team.OptionStatus.NEVER);
            if (!t.getEntries().contains(entry)) t.addEntry(entry);
        } catch (Exception ignored) {}
    }

    /**
     * Удаляет свечение вредины у конкретного игрока.
     */
    public void removeVexGlow(Player viewer, org.bukkit.entity.Vex vex) {
        String teamName = "vx" + vex.getEntityId();
        if (teamName.length() > 16) teamName = teamName.substring(0, 16);

        if (nmsReady) {
            try {
                Object connection = getConnection(viewer);
                Method sendMethod = getSendMethod(connection);
                Object dummyScoreboard = scoreboardClass.getDeclaredConstructors()[0].newInstance();

                java.lang.reflect.Constructor<?> ctor = playerTeamClass.getDeclaredConstructors()[0];
                ctor.setAccessible(true);
                Object nmsTeam = ctor.getParameterCount() == 2
                        ? ctor.newInstance(dummyScoreboard, teamName)
                        : ctor.newInstance(new Object[ctor.getParameterCount()]);

                Object packet = buildRemovePacket(nmsTeam);
                if (packet != null) sendMethod.invoke(connection, packet);
                return;
            } catch (Exception ignored) {}
        }
        // Fallback
        try {
            org.bukkit.scoreboard.Scoreboard sb = viewer.getScoreboard();
            if (sb == null) return;
            org.bukkit.scoreboard.Team t = sb.getTeam(teamName);
            if (t != null) t.unregister();
        } catch (Exception ignored) {}
    }

        private Object resolveNmsColorByChat(org.bukkit.ChatColor c) {
        if (c == null) return chatWhite;
        return switch (c) {
            case RED         -> chatRed;
            case DARK_RED    -> chatDarkRed;
            case BLUE        -> chatBlue;
            case DARK_BLUE   -> chatDarkBlue;
            case GREEN       -> chatGreen;
            case DARK_GREEN  -> chatDarkGreen;
            case YELLOW      -> chatYellow;
            case GOLD        -> chatGold;
            case AQUA        -> chatAqua;
            case DARK_AQUA   -> chatDarkAqua;
            case LIGHT_PURPLE -> chatLightPurple;
            case DARK_PURPLE  -> chatDarkPurple;
            case GRAY        -> chatGray;
            case DARK_GRAY   -> chatDarkGray;
            case BLACK       -> chatBlack;
            default          -> chatWhite;
        };
    }

    private net.kyori.adventure.text.format.NamedTextColor chatColorToNamed(org.bukkit.ChatColor c) {
        if (c == null) return net.kyori.adventure.text.format.NamedTextColor.WHITE;
        return switch (c) {
            case RED         -> net.kyori.adventure.text.format.NamedTextColor.RED;
            case DARK_RED    -> net.kyori.adventure.text.format.NamedTextColor.DARK_RED;
            case BLUE        -> net.kyori.adventure.text.format.NamedTextColor.BLUE;
            case DARK_BLUE   -> net.kyori.adventure.text.format.NamedTextColor.DARK_BLUE;
            case GREEN       -> net.kyori.adventure.text.format.NamedTextColor.GREEN;
            case DARK_GREEN  -> net.kyori.adventure.text.format.NamedTextColor.DARK_GREEN;
            case YELLOW      -> net.kyori.adventure.text.format.NamedTextColor.YELLOW;
            case GOLD        -> net.kyori.adventure.text.format.NamedTextColor.GOLD;
            case AQUA        -> net.kyori.adventure.text.format.NamedTextColor.AQUA;
            case DARK_AQUA   -> net.kyori.adventure.text.format.NamedTextColor.DARK_AQUA;
            case LIGHT_PURPLE -> net.kyori.adventure.text.format.NamedTextColor.LIGHT_PURPLE;
            case DARK_PURPLE  -> net.kyori.adventure.text.format.NamedTextColor.DARK_PURPLE;
            case GRAY        -> net.kyori.adventure.text.format.NamedTextColor.GRAY;
            case DARK_GRAY   -> net.kyori.adventure.text.format.NamedTextColor.DARK_GRAY;
            case BLACK       -> net.kyori.adventure.text.format.NamedTextColor.BLACK;
            default          -> net.kyori.adventure.text.format.NamedTextColor.WHITE;
        };
    }

    // =================== NMS пакеты ===================

    private void sendTeamPackets(Player viewer, GameSession session) {
        if (!nmsReady) {
            sendFallback(viewer, session);
            return;
        }
        try {
            Object connection = getConnection(viewer);
            Method sendMethod = getSendMethod(connection);
            Object dummyScoreboard = scoreboardClass.getDeclaredConstructors()[0].newInstance();

            GameTeam myTeam = session.getTeamByPlayer(viewer.getUniqueId());
            List<String> sentTeams = new ArrayList<>();

            for (GameTeam gameTeam : session.getTeams()) {
                boolean isMine = myTeam != null && myTeam.getId().equals(gameTeam.getId());
                Object chatColor = resolveNmsColor(gameTeam, isMine);

                List<String> members = new ArrayList<>();
                for (UUID uid : gameTeam.getMembers()) {
                    Player m = Bukkit.getPlayer(uid);
                    if (m != null) members.add(m.getName());
                }
                if (members.isEmpty()) continue;

                String teamName = "cg" + gameTeam.getId();
                if (teamName.length() > 16) teamName = teamName.substring(0, 16);
                sentTeams.add(teamName);

                // Создаём PlayerTeam
                java.lang.reflect.Constructor<?> ctor = playerTeamClass.getDeclaredConstructors()[0];
                ctor.setAccessible(true);
                Object nmsTeam;
                if (ctor.getParameterCount() == 2) {
                    nmsTeam = ctor.newInstance(dummyScoreboard, teamName);
                } else {
                    nmsTeam = ctor.newInstance(new Object[ctor.getParameterCount()]);
                    // Устанавливаем имя через поле
                    setTeamName(nmsTeam, teamName);
                }

                // Устанавливаем цвет
                setTeamColor(nmsTeam, chatColor);

                // Добавляем участников
                addTeamMembers(nmsTeam, members);

                // Шлём CREATE пакет (action=0, включая участников)
                Object packet = buildCreatePacket(nmsTeam);
                if (packet != null) sendMethod.invoke(connection, packet);
            }

            playerTeamNames.put(viewer.getUniqueId(), sentTeams);

        } catch (Exception e) {
            plugin.getLogger().warning("[GlowManager] NMS пакет: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            sendFallback(viewer, session);
        }
    }

    private void sendRemovePackets(Player viewer) {
        if (!nmsReady) return;
        List<String> teams = playerTeamNames.get(viewer.getUniqueId());
        if (teams == null) return;
        try {
            Object connection = getConnection(viewer);
            Method sendMethod = getSendMethod(connection);
            Object dummyScoreboard = scoreboardClass.getDeclaredConstructors()[0].newInstance();

            for (String teamName : teams) {
                java.lang.reflect.Constructor<?> ctor = playerTeamClass.getDeclaredConstructors()[0];
                ctor.setAccessible(true);
                Object nmsTeam = ctor.getParameterCount() == 2
                        ? ctor.newInstance(dummyScoreboard, teamName)
                        : ctor.newInstance(new Object[ctor.getParameterCount()]);

                Object packet = buildRemovePacket(nmsTeam);
                if (packet != null) sendMethod.invoke(connection, packet);
            }
        } catch (Exception ignored) {}
    }

    // =================== Reflection helpers ===================

    private Object getConnection(Player player) throws Exception {
        Object handle = player.getClass().getMethod("getHandle").invoke(player);
        for (Field f : getAllFields(handle.getClass())) {
            f.setAccessible(true);
            Object val = f.get(handle);
            if (val != null && val.getClass().getSimpleName().contains("ServerGamePacketListenerImpl")) {
                return val;
            }
        }
        // Попробуем поле "connection"
        for (String name : new String[]{"connection", "playerConnection", "c", "b"}) {
            try {
                Field f = findField(handle.getClass(), name);
                if (f != null) { f.setAccessible(true); return f.get(handle); }
            } catch (Exception ignored) {}
        }
        throw new Exception("connection not found");
    }

    private Method getSendMethod(Object connection) throws Exception {
        for (Method m : connection.getClass().getMethods()) {
            if (m.getParameterCount() == 1) {
                String pType = m.getParameterTypes()[0].getSimpleName();
                if (pType.equals("Packet") || pType.startsWith("Packet")) {
                    if (m.getReturnType() == void.class) return m;
                }
            }
        }
        // Ищем по названию
        for (Method m : connection.getClass().getMethods()) {
            if ((m.getName().equals("send") || m.getName().equals("sendPacket"))
                    && m.getParameterCount() == 1) return m;
        }
        throw new Exception("send method not found");
    }

    private void setTeamColor(Object nmsTeam, Object chatColor) throws Exception {
        for (Method m : nmsTeam.getClass().getMethods()) {
            if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == chatFormattingClass) {
                m.invoke(nmsTeam, chatColor);
                return;
            }
        }
    }

    private void setTeamName(Object nmsTeam, String name) throws Exception {
        for (Field f : getAllFields(nmsTeam.getClass())) {
            if (f.getType() == String.class) {
                f.setAccessible(true);
                if (f.get(nmsTeam) == null || ((String) f.get(nmsTeam)).isEmpty()) {
                    f.set(nmsTeam, name);
                    return;
                }
            }
        }
    }

    private void addTeamMembers(Object nmsTeam, List<String> members) throws Exception {
        for (Method m : nmsTeam.getClass().getMethods()) {
            if (m.getParameterCount() == 0 && Collection.class.isAssignableFrom(m.getReturnType())) {
                try {
                    @SuppressWarnings("unchecked")
                    Collection<String> col = (Collection<String>) m.invoke(nmsTeam);
                    col.addAll(members);
                    return;
                } catch (Exception ignored) {}
            }
        }
    }

    private Object buildCreatePacket(Object nmsTeam) {
        // createAddOrModifyPacket(PlayerTeam, boolean includeEntries)
        for (Method m : packetTeamClass.getMethods()) {
            if (m.getParameterCount() == 2
                    && m.getParameterTypes()[0] == playerTeamClass
                    && m.getParameterTypes()[1] == boolean.class) {
                try { return m.invoke(null, nmsTeam, true); } catch (Exception ignored) {}
            }
        }
        return null;
    }

    private Object buildRemovePacket(Object nmsTeam) {
        for (Method m : packetTeamClass.getMethods()) {
            if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == playerTeamClass
                    && m.getName().toLowerCase().contains("remov")) {
                try { return m.invoke(null, nmsTeam); } catch (Exception ignored) {}
            }
        }
        return null;
    }

    private Object resolveNmsColor(GameTeam team, boolean isMine) {
        // Если нужно по команде — берём цвет команды
        // isMine не влияет — каждая команда имеет свой цвет
        if (team.getColor() == null) return chatWhite;
        return switch (team.getColor().toUpperCase()) {
            case "RED"          -> chatRed;
            case "DARK_RED"     -> chatDarkRed;
            case "BLUE"         -> chatBlue;
            case "DARK_BLUE"    -> chatDarkBlue;
            case "GREEN"        -> chatGreen;
            case "DARK_GREEN"   -> chatDarkGreen;
            case "YELLOW"       -> chatYellow;
            case "GOLD"         -> chatGold;
            case "AQUA"         -> chatAqua;
            case "DARK_AQUA"    -> chatDarkAqua;
            case "LIGHT_PURPLE" -> chatLightPurple;
            case "DARK_PURPLE"  -> chatDarkPurple;
            case "GRAY"         -> chatGray;
            case "DARK_GRAY"    -> chatDarkGray;
            case "BLACK"        -> chatBlack;
            default             -> chatWhite;
        };
    }

    // =================== Fallback ===================

    private void sendFallback(Player viewer, GameSession session) {
        org.bukkit.scoreboard.Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        GameTeam myTeam = session.getTeamByPlayer(viewer.getUniqueId());
        for (GameTeam gameTeam : session.getTeams()) {
            boolean isMine = myTeam != null && myTeam.getId().equals(gameTeam.getId());
            String teamName = "cg_" + gameTeam.getId();
            if (teamName.length() > 16) teamName = teamName.substring(0, 16);
            org.bukkit.scoreboard.Team sbTeam = sb.registerNewTeam(teamName);
            sbTeam.color(isMine
                    ? net.kyori.adventure.text.format.NamedTextColor.GREEN
                    : net.kyori.adventure.text.format.NamedTextColor.RED);
            sbTeam.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY,
                    org.bukkit.scoreboard.Team.OptionStatus.ALWAYS);
            sbTeam.setOption(org.bukkit.scoreboard.Team.Option.COLLISION_RULE,
                    org.bukkit.scoreboard.Team.OptionStatus.NEVER);
            sbTeam.setAllowFriendlyFire(false);
            for (UUID uid : gameTeam.getMembers()) {
                Player m = Bukkit.getPlayer(uid);
                if (m != null) sbTeam.addEntry(m.getName());
            }
        }
        viewer.setScoreboard(sb);
    }

    // =================== Утилиты ===================

    private List<Field> getAllFields(Class<?> cls) {
        List<Field> fields = new ArrayList<>();
        while (cls != null) {
            fields.addAll(Arrays.asList(cls.getDeclaredFields()));
            cls = cls.getSuperclass();
        }
        return fields;
    }

    private Field findField(Class<?> cls, String name) {
        while (cls != null) {
            try { return cls.getDeclaredField(name); } catch (NoSuchFieldException ignored) {}
            cls = cls.getSuperclass();
        }
        return null;
    }

}
