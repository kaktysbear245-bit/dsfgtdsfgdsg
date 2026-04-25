package ru.capturegame.map;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import ru.capturegame.CapturePlugin;
import ru.capturegame.game.GameTeam;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

public class MapManager {

    private final CapturePlugin plugin;
    private final Map<String, GameMap> maps = new LinkedHashMap<>();
    private File mapsFile;

    public MapManager(CapturePlugin plugin) {
        this.plugin = plugin;
        mapsFile = new File(plugin.getDataFolder(), "maps.yml");
    }

    public void load() {
        if (!mapsFile.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(mapsFile);
        ConfigurationSection section = cfg.getConfigurationSection("maps");
        if (section == null) return;

        for (String id : section.getKeys(false)) {
            ConfigurationSection ms = section.getConfigurationSection(id);
            if (ms == null) continue;

            String name = ms.getString("name", id);
            GameMap map = new GameMap(id, name);
            map.setSize(ms.getString("size", "Неизвестно"));
            map.setDeclaredTeams(ms.getInt("declaredTeams", 2));
            map.setDeclaredPoints(ms.getInt("declaredPoints", 3));

            if (ms.contains("spectatorSpawn")) {
                Location sl = loadLocation(ms.getConfigurationSection("spectatorSpawn"));
                if (sl != null) map.setSpectatorSpawn(sl);
            }

            ConfigurationSection teamsSection = ms.getConfigurationSection("teams");
            if (teamsSection != null) {
                for (String tid : teamsSection.getKeys(false)) {
                    ConfigurationSection ts = teamsSection.getConfigurationSection(tid);
                    if (ts == null) continue;
                    GameTeam team = new GameTeam(tid, ts.getString("name", tid), ts.getString("color", "WHITE"));
                    team.setFontFormat(ts.getString("font", ""));
                    if (ts.contains("spawn")) team.setSpawn(loadLocation(ts.getConfigurationSection("spawn")));
                    map.getTeamTemplates().add(team);
                }
            }

            ConfigurationSection pointsSection = ms.getConfigurationSection("capturePoints");
            if (pointsSection != null) {
                for (String pid : pointsSection.getKeys(false)) {
                    ConfigurationSection ps = pointsSection.getConfigurationSection(pid);
                    if (ps == null) continue;
                    Location ploc = loadLocation(ps.getConfigurationSection("location"));
                    if (ploc != null)
                        map.getCapturePointDefs().add(new GameMap.MapCapturePoint(pid, ps.getString("name", pid), ploc));
                }
            }

            // Загрузка вариантов
            ConfigurationSection variantsSection = ms.getConfigurationSection("variants");
            if (variantsSection != null) {
                for (String vid : variantsSection.getKeys(false)) {
                    ConfigurationSection vs = variantsSection.getConfigurationSection(vid);
                    if (vs == null) continue;
                    GameMap.MapVariant variant = map.addVariant(vid, vs.getString("label", vid));
                    if (vs.contains("spectatorSpawn"))
                        variant.setSpectatorSpawn(loadLocation(vs.getConfigurationSection("spectatorSpawn")));
                    ConfigurationSection vteams = vs.getConfigurationSection("teamSpawns");
                    if (vteams != null) {
                        for (String teamId : vteams.getKeys(false)) {
                            Location tl = loadLocation(vteams.getConfigurationSection(teamId));
                            if (tl != null) variant.setTeamSpawn(teamId, tl);
                        }
                    }
                }
            }

            maps.put(id, map);
        }
    }

    public void save() {
        FileConfiguration cfg = new YamlConfiguration();
        for (GameMap map : maps.values()) {
            String path = "maps." + map.getId();
            cfg.set(path + ".name", map.getName());
            cfg.set(path + ".size", map.getSize());
            cfg.set(path + ".declaredTeams", map.getDeclaredTeams());
            cfg.set(path + ".declaredPoints", map.getDeclaredPoints());

            if (map.getSpectatorSpawn() != null)
                saveLocation(cfg, path + ".spectatorSpawn", map.getSpectatorSpawn());

            for (GameTeam team : map.getTeamTemplates()) {
                String tp = path + ".teams." + team.getId();
                cfg.set(tp + ".name", team.getName());
                cfg.set(tp + ".color", team.getColor());
                cfg.set(tp + ".font", team.getFontFormat());
                if (team.getSpawn() != null) saveLocation(cfg, tp + ".spawn", team.getSpawn());
            }

            for (GameMap.MapCapturePoint cp : map.getCapturePointDefs()) {
                String cp2 = path + ".capturePoints." + cp.getId();
                cfg.set(cp2 + ".name", cp.getName());
                if (cp.getCenter() != null) saveLocation(cfg, cp2 + ".location", cp.getCenter());
            }

            // Сохранение вариантов
            for (GameMap.MapVariant variant : map.getVariants()) {
                String vp = path + ".variants." + variant.getVariantId();
                cfg.set(vp + ".label", variant.getLabel());
                if (variant.getSpectatorSpawn() != null)
                    saveLocation(cfg, vp + ".spectatorSpawn", variant.getSpectatorSpawn());
                for (Map.Entry<String, Location> entry : variant.getTeamSpawns().entrySet()) {
                    saveLocation(cfg, vp + ".teamSpawns." + entry.getKey(), entry.getValue());
                }
            }
        }
        try {
            cfg.save(mapsFile);
        } catch (IOException e) {
            plugin.getLogger().severe("Не удалось сохранить maps.yml: " + e.getMessage());
        }
    }

    public GameMap createMap(String id, String name) {
        GameMap map = new GameMap(id, name);
        maps.put(id, map);
        save();
        return map;
    }

    public boolean removeMap(String id) {
        GameMap m = maps.get(id);
        if (m == null || m.isInUse()) return false;
        maps.remove(id);
        save();
        return true;
    }

    public GameMap getMap(String id) { return maps.get(id); }
    public Collection<GameMap> getAllMaps() { return maps.values(); }

    private Location loadLocation(ConfigurationSection s) {
        if (s == null) return null;
        String worldName = s.getString("world");
        if (worldName == null) return null;
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        return new Location(world, s.getDouble("x"), s.getDouble("y"), s.getDouble("z"),
                (float) s.getDouble("yaw", 0), (float) s.getDouble("pitch", 0));
    }

    private void saveLocation(FileConfiguration cfg, String path, Location loc) {
        cfg.set(path + ".world", loc.getWorld().getName());
        cfg.set(path + ".x", loc.getX());
        cfg.set(path + ".y", loc.getY());
        cfg.set(path + ".z", loc.getZ());
        cfg.set(path + ".yaw", loc.getYaw());
        cfg.set(path + ".pitch", loc.getPitch());
    }
}
