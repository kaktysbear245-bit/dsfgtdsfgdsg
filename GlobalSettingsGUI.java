package ru.capturegame.commands;

import org.bukkit.Location;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameTeam;
import ru.capturegame.gui.MainGameGUI;
import ru.capturegame.lobby.Lobby;
import ru.capturegame.map.GameMap;
import ru.capturegame.utils.MessageUtils;

import java.util.*;

public class GameCommand implements CommandExecutor, TabCompleter {

    private final CapturePlugin plugin;

    public GameCommand(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }

        if (!player.hasPermission("capturegame.admin")) {
            MessageUtils.sendSystem(player, "&cНедостаточно прав.");
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("menu")) {
            plugin.getMainGameGUI().open(player);
            return true;
        }

        String sub = args[0].toLowerCase();

        switch (sub) {
            case "info" -> showInfo(player);
            case "lobby" -> handleLobby(player, args);
            case "map" -> handleMap(player, args);
            case "setkiteditloc" -> {
                plugin.getCustomKitManager().setGlobalEditLocation(player.getLocation());
                ru.capturegame.utils.MessageUtils.sendSystem(player, "&aМесто редактирования китов установлено!");
                return true;
            }
            case "setspawn" -> {
                plugin.getPluginConfig2().setGlobalSpawn(player.getLocation().clone());
                plugin.getPluginConfig2().save();
                MessageUtils.sendSystem(player, "&aГлобальный спавн установлен на вашей позиции.");
            }
            case "reload" -> {
                plugin.reloadConfig();
                plugin.getPluginConfig2().load();
                MessageUtils.sendSystem(player, "&aКонфиг перезагружен.");
            }
            case "stopall" -> {
                plugin.getLobbyManager().stopAll();
                MessageUtils.sendSystem(player, "&aВсе игры остановлены, все лобби сброшены.");
            }
            case "forcestart" -> {
                if (args.length < 2) { MessageUtils.sendSystem(player, "&cУкажите id лобби: /game forcestart <id>"); break; }
                Lobby fl = plugin.getLobbyManager().getLobby(args[1]);
                if (fl == null) { MessageUtils.sendSystem(player, "&cЛобби не найдено."); break; }
                plugin.getLobbyManager().forceStart(fl);
                MessageUtils.sendSystem(player, "&aПринудительный старт лобби &e" + args[1] + " &aвыполнен.");
            }
            default -> MessageUtils.sendSystem(player, "&cНеизвестная подкоманда. Введите &f/game info &cдля справки.");
        }
        return true;
    }

    // =================== INFO ===================

    private void showInfo(Player player) {
        MessageUtils.send(player, "&6&l========== CapturePlugin ==========");
        MessageUtils.send(player, "&e/game menu &7— открыть GUI управления");
        MessageUtils.send(player, "&e/game info &7— показать эту справку");
        MessageUtils.send(player, "&e/game setspawn &7— установить глобальный спавн");
        MessageUtils.send(player, "&e/game reload &7— перезагрузить конфиг");
        MessageUtils.send(player, "");
        MessageUtils.send(player, "&b/game lobby &7— управление лобби:");
        MessageUtils.send(player, "  &f/game lobby create <id> <название> &7— создать обычное лобби на вашей позиции");
        MessageUtils.send(player, "  &f/game lobby createcustom <id> <название> &7— создать кастомлобби");
        MessageUtils.send(player, "  &f/game lobby delete <id> &7— удалить лобби");
        MessageUtils.send(player, "  &f/game lobby setmap <id> <mapId> &7— задать карту лобби");
        MessageUtils.send(player, "  &f/game lobby setkit <id> <kit> &7— задать кит");
        MessageUtils.send(player, "  &f/game setkiteditloc &7— установить место редактирования китов");
        MessageUtils.send(player, "  &f/game lobby setmode <id> <keep|respawn> &7— задать режим смерти");
        MessageUtils.send(player, "  &f/game lobby setname <id> <название> &7— изменить название");
        MessageUtils.send(player, "  &f/game lobby setcolor <id> <цвет> &7— цвет названия");
        MessageUtils.send(player, "  &f/game lobby setfont <id> <шрифт> &7— шрифт названия");
        MessageUtils.send(player, "  &f/game lobby setpps <id> <число> &7— очков/сек");
        MessageUtils.send(player, "  &f/game lobby setptw <id> <число> &7— очков для победы");
        MessageUtils.send(player, "  &f/game lobby setmin <id> <число> &7— мин. игроков");
        MessageUtils.send(player, "  &f/game lobby setmax <id> <число> &7— макс. игроков");
        MessageUtils.send(player, "  &f/game lobby list &7— список всех лобби");
        MessageUtils.send(player, "");
        MessageUtils.send(player, "&d/game map &7— управление картами:");
        MessageUtils.send(player, "  &f/game map create <id> <название> &7— создать карту");
        MessageUtils.send(player, "  &f/game map delete <id> &7— удалить карту");
        MessageUtils.send(player, "  &f/game map setspectator <id> &7— установить спавн спектатора");
        MessageUtils.send(player, "  &f/game map setsize <id> <размер> &7— размер карты (для легенды)");
        MessageUtils.send(player, "  &f/game map addteam <mapId> <teamId> <название> <цвет> &7— добавить команду");
        MessageUtils.send(player, "  &f/game map setteamspawn <mapId> <teamId> &7— спавн команды на вашей позиции");
        MessageUtils.send(player, "  &f/game map addpoint <mapId> <pointId> <название> &7— добавить точку захвата на вашей позиции");
        MessageUtils.send(player, "  &f/game map setpoint <mapId> <pointId> &7— переставить точку захвата");
        MessageUtils.send(player, "  &f/game map list &7— список карт");
        MessageUtils.send(player, "&6&l====================================");
    }

    // =================== LOBBY ===================

    private void handleLobby(Player player, String[] args) {
        if (args.length < 2) {
            MessageUtils.sendSystem(player, "&eИспользование: &f/game lobby <подкоманда>. Введите &f/game info &eдля справки.");
            return;
        }

        String sub = args[1].toLowerCase();

        switch (sub) {
            case "create" -> {
                if (args.length < 4) { usage(player, "/game lobby create <id> <название>"); return; }
                String id = args[2];
                String name = String.join(" ", Arrays.copyOfRange(args, 3, args.length));
                if (plugin.getLobbyManager().getLobby(id) != null) {
                    MessageUtils.sendSystem(player, "&cЛобби с id &e" + id + " &cуже существует."); return;
                }
                Lobby newLobby = plugin.getLobbyManager().createLobby(id, name, player.getLocation().clone(), false);
                newLobby.setHologramYaw(player.getLocation().getYaw());
                plugin.getLobbyManager().saveAll();
                MessageUtils.sendSystem(player, "&aЛобби &e" + id + " &aсоздано на вашей позиции.");
            }
            case "createcustom" -> {
                if (args.length < 4) { usage(player, "/game lobby createcustom <id> <название>"); return; }
                String id = args[2];
                String name = String.join(" ", Arrays.copyOfRange(args, 3, args.length));
                if (plugin.getLobbyManager().getLobby(id) != null) {
                    MessageUtils.sendSystem(player, "&cЛобби с id &e" + id + " &cуже существует."); return;
                }
                Lobby newCustomLobby = plugin.getLobbyManager().createLobby(id, name, player.getLocation().clone(), true);
                newCustomLobby.setHologramYaw(player.getLocation().getYaw());
                plugin.getLobbyManager().saveAll();
                MessageUtils.sendSystem(player, "&aКастомлобби &e" + id + " &aсоздано.");
            }
            case "delete" -> {
                if (args.length < 3) { usage(player, "/game lobby delete <id>"); return; }
                if (plugin.getLobbyManager().removeLobby(args[2])) {
                    MessageUtils.sendSystem(player, "&cЛобби &e" + args[2] + " &cудалено.");
                } else {
                    MessageUtils.sendSystem(player, "&cЛобби не найдено.");
                }
            }
            case "list" -> {
                MessageUtils.send(player, "&6Лобби:");
                for (Lobby lobby : plugin.getLobbyManager().getAllLobbies()) {
                    MessageUtils.send(player, "  &e" + lobby.getId() + " &7— " + lobby.getFormattedDisplayName()
                            + " &7[" + (lobby.isCustom() ? "Кастом" : "Обычное") + "] "
                            + "&7Карта: &f" + (lobby.getMapId() != null ? lobby.getMapId() : "Нет"));
                }
            }
            case "setmap" -> {
                if (args.length < 4) { usage(player, "/game lobby setmap <id> <mapId>"); return; }
                Lobby l = requireLobby(player, args[2]); if (l == null) return;
                l.setMapId(args[3]); plugin.getLobbyManager().saveAll();
                MessageUtils.sendSystem(player, "&aКарта лобби обновлена.");
            }
            case "setkit" -> {
                if (args.length < 4) { usage(player, "/game lobby setkit <id> <kit>"); return; }
                Lobby l = requireLobby(player, args[2]); if (l == null) return;
                l.setKitName(args[3]); plugin.getLobbyManager().saveAll();
                MessageUtils.sendSystem(player, "&aКит лобби обновлён.");
            }
            case "setmode" -> {
                if (args.length < 4) { usage(player, "/game lobby setmode <id> <keep|respawn>"); return; }
                Lobby l = requireLobby(player, args[2]); if (l == null) return;
                l.setRespawnMode(args[3].equalsIgnoreCase("keep")
                        ? ru.capturegame.game.GameSession.RespawnMode.KEEP
                        : ru.capturegame.game.GameSession.RespawnMode.RESPAWN);
                plugin.getLobbyManager().saveAll();
                MessageUtils.sendSystem(player, "&aРежим смерти обновлён: &f" + args[3].toUpperCase());
            }
            case "setname" -> {
                if (args.length < 4) { usage(player, "/game lobby setname <id> <название>"); return; }
                Lobby l = requireLobby(player, args[2]); if (l == null) return;
                l.setDisplayName(String.join(" ", Arrays.copyOfRange(args, 3, args.length)));
                plugin.getLobbyManager().saveAll(); plugin.getLobbyManager().updateHologram(l);
                MessageUtils.sendSystem(player, "&aНазвание обновлено.");
            }
            case "setcolor" -> {
                if (args.length < 4) { usage(player, "/game lobby setcolor <id> <цвет>"); return; }
                Lobby l = requireLobby(player, args[2]); if (l == null) return;
                l.setNameColor(args[3]); plugin.getLobbyManager().saveAll();
                MessageUtils.sendSystem(player, "&aЦвет названия обновлён.");
            }
            case "setfont" -> {
                if (args.length < 4) { usage(player, "/game lobby setfont <id> <шрифт>"); return; }
                Lobby l = requireLobby(player, args[2]); if (l == null) return;
                l.setNameFont(args[3]); plugin.getLobbyManager().saveAll();
                MessageUtils.sendSystem(player, "&aШрифт названия обновлён.");
            }
            case "setpps" -> {
                if (args.length < 4) { usage(player, "/game lobby setpps <id> <число>"); return; }
                Lobby l = requireLobby(player, args[2]); if (l == null) return;
                try { l.setPointsPerSecond(Integer.parseInt(args[3])); plugin.getLobbyManager().saveAll();
                    MessageUtils.sendSystem(player, "&aОчков/сек обновлено."); }
                catch (NumberFormatException e) { MessageUtils.sendSystem(player, "&cНекорректное число."); }
            }
            case "setptw" -> {
                if (args.length < 4) { usage(player, "/game lobby setptw <id> <число>"); return; }
                Lobby l = requireLobby(player, args[2]); if (l == null) return;
                try { l.setPointsToWin(Integer.parseInt(args[3])); plugin.getLobbyManager().saveAll();
                    MessageUtils.sendSystem(player, "&aОчков для победы обновлено."); }
                catch (NumberFormatException e) { MessageUtils.sendSystem(player, "&cНекорректное число."); }
            }
            case "setmin" -> {
                if (args.length < 4) { usage(player, "/game lobby setmin <id> <число>"); return; }
                Lobby l = requireLobby(player, args[2]); if (l == null) return;
                try { l.setMinPlayers(Integer.parseInt(args[3])); plugin.getLobbyManager().saveAll();
                    MessageUtils.sendSystem(player, "&aМин. игроков обновлено."); }
                catch (NumberFormatException e) { MessageUtils.sendSystem(player, "&cНекорректное число."); }
            }
            case "setmax" -> {
                if (args.length < 4) { usage(player, "/game lobby setmax <id> <число>"); return; }
                Lobby l = requireLobby(player, args[2]); if (l == null) return;
                try { l.setMaxPlayers(Integer.parseInt(args[3])); plugin.getLobbyManager().saveAll();
                    MessageUtils.sendSystem(player, "&aМакс. игроков обновлено."); }
                catch (NumberFormatException e) { MessageUtils.sendSystem(player, "&cНекорректное число."); }
            }
            default -> MessageUtils.sendSystem(player, "&cНеизвестная подкоманда лобби. Введите &f/game info");
        }
    }

    // =================== MAP ===================

    private void handleMap(Player player, String[] args) {
        if (args.length < 2) {
            MessageUtils.sendSystem(player, "&eИспользование: &f/game map <подкоманда>. Введите &f/game info");
            return;
        }

        String sub = args[1].toLowerCase();

        switch (sub) {
            case "create" -> {
                if (args.length < 4) { usage(player, "/game map create <id> <название>"); return; }
                String id = args[2];
                String name = String.join(" ", Arrays.copyOfRange(args, 3, args.length));
                if (plugin.getMapManager().getMap(id) != null) {
                    MessageUtils.sendSystem(player, "&cКарта с id &e" + id + " &cуже существует."); return;
                }
                plugin.getMapManager().createMap(id, name);
                MessageUtils.sendSystem(player, "&aКарта &e" + id + " &aсоздана.");
            }
            case "delete" -> {
                if (args.length < 3) { usage(player, "/game map delete <id>"); return; }
                if (plugin.getMapManager().removeMap(args[2])) {
                    MessageUtils.sendSystem(player, "&cКарта &e" + args[2] + " &cудалена.");
                } else {
                    MessageUtils.sendSystem(player, "&cКарта не найдена или используется в игре.");
                }
            }
            case "list" -> {
                MessageUtils.send(player, "&6Карты:");
                for (GameMap map : plugin.getMapManager().getAllMaps()) {
                    MessageUtils.send(player, "  &b" + map.getId() + " &7— " + map.getLegend()
                            + " &7[" + (map.isInUse() ? "&cИспользуется" : "&aСвободна") + "&7]");
                }
            }
            case "setspectator" -> {
                if (args.length < 3) { usage(player, "/game map setspectator <id>"); return; }
                GameMap map = requireMap(player, args[2]); if (map == null) return;
                map.setSpectatorSpawn(player.getLocation().clone()); plugin.getMapManager().save();
                MessageUtils.sendSystem(player, "&aСпавн спектаторов для карты &e" + args[2] + " &aустановлен.");
            }
            case "setsize" -> {
                if (args.length < 4) { usage(player, "/game map setsize <id> <размер>"); return; }
                GameMap map = requireMap(player, args[2]); if (map == null) return;
                map.setSize(args[3]); plugin.getMapManager().save();
                MessageUtils.sendSystem(player, "&aРазмер карты обновлён.");
            }
            case "addteam" -> {
                if (args.length < 6) { usage(player, "/game map addteam <mapId> <teamId> <название> <цвет>"); return; }
                GameMap map = requireMap(player, args[2]); if (map == null) return;
                String teamId = args[3];
                String teamName = args[4];
                String teamColor = args[5].toUpperCase();
                GameTeam team = new GameTeam(teamId, teamName, teamColor);
                map.getTeamTemplates().add(team);
                plugin.getMapManager().save();
                MessageUtils.sendSystem(player, "&aКоманда &e" + teamName + " &aдобавлена в карту &e" + args[2]);
            }
            case "setteamspawn" -> {
                if (args.length < 4) { usage(player, "/game map setteamspawn <mapId> <teamId>"); return; }
                GameMap map = requireMap(player, args[2]); if (map == null) return;
                GameTeam team = findTeam(map, args[3]);
                if (team == null) { MessageUtils.sendSystem(player, "&cКоманда &e" + args[3] + " &cне найдена."); return; }
                team.setSpawn(player.getLocation().clone()); plugin.getMapManager().save();
                MessageUtils.sendSystem(player, "&aСпавн команды &e" + team.getName() + " &aустановлен.");
            }
            case "addpoint" -> {
                if (args.length < 5) { usage(player, "/game map addpoint <mapId> <pointId> <название>"); return; }
                GameMap map = requireMap(player, args[2]); if (map == null) return;
                String pid = args[3];
                String pname = String.join(" ", Arrays.copyOfRange(args, 4, args.length));
                map.getCapturePointDefs().add(new GameMap.MapCapturePoint(pid, pname, player.getLocation().clone()));
                plugin.getMapManager().save();
                MessageUtils.sendSystem(player, "&aТочка захвата &e" + pname + " &aдобавлена.");
            }
            case "setpoint" -> {
                if (args.length < 4) { usage(player, "/game map setpoint <mapId> <pointId>"); return; }
                GameMap map = requireMap(player, args[2]); if (map == null) return;
                GameMap.MapCapturePoint cp = map.getCapturePointDefs().stream()
                        .filter(p -> p.getId().equals(args[3])).findFirst().orElse(null);
                if (cp == null) { MessageUtils.sendSystem(player, "&cТочка &e" + args[3] + " &cне найдена."); return; }
                cp.setCenter(player.getLocation().clone()); plugin.getMapManager().save();
                MessageUtils.sendSystem(player, "&aТочка захвата перемещена на вашу позицию.");
            }
            default -> MessageUtils.sendSystem(player, "&cНеизвестная подкоманда карты. Введите &f/game info");
        }
    }

    // =================== Вспомогательные ===================

    private Lobby requireLobby(Player player, String id) {
        Lobby l = plugin.getLobbyManager().getLobby(id);
        if (l == null) MessageUtils.sendSystem(player, "&cЛобби &e" + id + " &cне найдено.");
        return l;
    }

    private GameMap requireMap(Player player, String id) {
        GameMap m = plugin.getMapManager().getMap(id);
        if (m == null) MessageUtils.sendSystem(player, "&cКарта &e" + id + " &cне найдена.");
        return m;
    }

    private GameTeam findTeam(GameMap map, String teamId) {
        return map.getTeamTemplates().stream().filter(t -> t.getId().equals(teamId)).findFirst().orElse(null);
    }

    private void usage(Player player, String usage) {
        MessageUtils.sendSystem(player, "&eИспользование: &f" + usage);
    }

    // =================== Tab Completer ===================

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return filterStart(args[0], Arrays.asList("menu", "info", "lobby", "map", "setspawn", "reload"));
        if (args.length == 2) {
            if (args[0].equalsIgnoreCase("lobby"))
                return filterStart(args[1], Arrays.asList("create", "createcustom", "delete", "list",
                        "setmap", "setkit", "setmode", "setname", "setcolor", "setfont",
                        "setpps", "setptw", "setmin", "setmax"));
            if (args[0].equalsIgnoreCase("map"))
                return filterStart(args[1], Arrays.asList("create", "delete", "list",
                        "setspectator", "setsize", "addteam", "setteamspawn", "addpoint", "setpoint"));
        }
        if (args.length == 3) {
            if (args[0].equalsIgnoreCase("lobby") && !args[1].equalsIgnoreCase("create") && !args[1].equalsIgnoreCase("createcustom")) {
                return filterStart(args[2], new ArrayList<>(plugin.getLobbyManager().getAllLobbies().stream()
                        .map(Lobby::getId).toList()));
            }
            if (args[0].equalsIgnoreCase("map") && !args[1].equalsIgnoreCase("create")) {
                return filterStart(args[2], new ArrayList<>(plugin.getMapManager().getAllMaps().stream()
                        .map(GameMap::getId).toList()));
            }
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("lobby") && args[1].equalsIgnoreCase("setmap")) {
            return filterStart(args[3], new ArrayList<>(plugin.getMapManager().getAllMaps().stream()
                    .map(GameMap::getId).toList()));
        }
        if (args.length == 4 && args[0].equalsIgnoreCase("lobby") && args[1].equalsIgnoreCase("setmode")) {
            return filterStart(args[3], Arrays.asList("keep", "respawn"));
        }
        return Collections.emptyList();
    }

    private List<String> filterStart(String input, List<String> options) {
        List<String> result = new ArrayList<>();
        for (String opt : options) {
            if (opt.toLowerCase().startsWith(input.toLowerCase())) result.add(opt);
        }
        return result;
    }
}
