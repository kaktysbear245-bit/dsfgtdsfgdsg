package ru.capturegame.map;

import org.bukkit.Location;
import ru.capturegame.game.GameTeam;

import java.util.ArrayList;
import java.util.List;

/**
 * GameMap — шаблон карты. Один шаблон может иметь несколько MapVariant
 * (одинаковое название/команды/точки, но разные координаты спавнов и спеков).
 */
public class GameMap {

    private final String id;       // уникальный id шаблона
    private String name;
    private String size;
    private int declaredTeams;
    private int declaredPoints;
    private Location spectatorSpawn; // спавн спектаторов для варианта по умолчанию

    private final List<GameTeam> teamTemplates = new ArrayList<>();
    private final List<MapCapturePoint> capturePointDefs = new ArrayList<>();

    /** Дополнительные варианты карты (разные координаты) */
    private final List<MapVariant> variants = new ArrayList<>();

    private boolean inUse = false;

    public GameMap(String id, String name) {
        this.id = id;
        this.name = name;
        this.size = "Неизвестно";
        this.declaredTeams = 2;
        this.declaredPoints = 3;
    }

    // =================== Вложенные классы ===================

    public static class MapCapturePoint {
        private String id;
        private String name;
        private Location center;

        public MapCapturePoint(String id, String name, Location center) {
            this.id = id; this.name = name; this.center = center;
        }
        public String getId() { return id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public Location getCenter() { return center; }
        public void setCenter(Location center) { this.center = center; }
    }

    /**
     * Вариант карты — те же метаданные, но свои координаты спавнов команд и спеков.
     * Хранит только переопределённые координаты (остальное берётся из шаблона).
     */
    public static class MapVariant {
        private final String variantId;
        private String label; // краткое описание, напр. "Копия 2"
        private Location spectatorSpawn;
        // teamId -> spawn
        private final java.util.Map<String, Location> teamSpawns = new java.util.LinkedHashMap<>();

        public MapVariant(String variantId, String label) {
            this.variantId = variantId;
            this.label = label;
        }

        public String getVariantId() { return variantId; }
        public String getLabel() { return label; }
        public void setLabel(String label) { this.label = label; }
        public Location getSpectatorSpawn() { return spectatorSpawn; }
        public void setSpectatorSpawn(Location spectatorSpawn) { this.spectatorSpawn = spectatorSpawn; }
        public java.util.Map<String, Location> getTeamSpawns() { return teamSpawns; }
        public void setTeamSpawn(String teamId, Location loc) { teamSpawns.put(teamId, loc); }
        public Location getTeamSpawn(String teamId) { return teamSpawns.get(teamId); }
    }

    // =================== Геттеры / Сеттеры ===================

    public String getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSize() { return size; }
    public void setSize(String size) { this.size = size; }
    public int getDeclaredTeams() { return declaredTeams; }
    public void setDeclaredTeams(int declaredTeams) { this.declaredTeams = declaredTeams; }
    public int getDeclaredPoints() { return declaredPoints; }
    public void setDeclaredPoints(int declaredPoints) { this.declaredPoints = declaredPoints; }
    public Location getSpectatorSpawn() { return spectatorSpawn; }
    public void setSpectatorSpawn(Location spectatorSpawn) { this.spectatorSpawn = spectatorSpawn; }
    public List<GameTeam> getTeamTemplates() { return teamTemplates; }
    public List<MapCapturePoint> getCapturePointDefs() { return capturePointDefs; }
    public List<MapVariant> getVariants() { return variants; }
    public boolean isInUse() { return inUse; }
    public void setInUse(boolean inUse) { this.inUse = inUse; }

    public String getLegend() {
        return "§e" + name + " §7| §bТочек: §f" + declaredPoints
                + " §7| §aКоманд: §f" + declaredTeams
                + " §7| §dРазмер: §f" + size;
    }

    /**
     * Клонирует команды шаблона, применяя координаты из варианта (если задан).
     */
    public List<GameTeam> cloneTeams(MapVariant variant) {
        List<GameTeam> clones = new ArrayList<>();
        for (GameTeam t : teamTemplates) {
            GameTeam clone = new GameTeam(t.getId(), t.getName(), t.getColor());
            clone.setFontFormat(t.getFontFormat());
            // Спавн: сначала из варианта, затем из шаблона
            Location spawn = (variant != null) ? variant.getTeamSpawn(t.getId()) : null;
            if (spawn == null) spawn = t.getSpawn();
            if (spawn != null) clone.setSpawn(spawn.clone());
            clones.add(clone);
        }
        return clones;
    }

    /** Совместимость — клонирование без варианта */
    public List<GameTeam> cloneTeams() {
        return cloneTeams(null);
    }

    public MapVariant getVariant(String variantId) {
        for (MapVariant v : variants) {
            if (v.getVariantId().equals(variantId)) return v;
        }
        return null;
    }

    public MapVariant addVariant(String variantId, String label) {
        MapVariant v = new MapVariant(variantId, label);
        variants.add(v);
        return v;
    }
}
