package ru.capturegame.game;

import org.bukkit.ChatColor;
import org.bukkit.Location;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class GameTeam {

    private final String id;
    private String name;
    private String color;       // Строка цвета ChatColor, напр. "RED"
    private String fontFormat;  // Доп. форматирование, напр. "&l" для жирного
    private Location spawn;
    private final List<UUID> members = new ArrayList<>();
    private int points = 0;

    public GameTeam(String id, String name, String color) {
        this.id = id;
        this.name = name;
        this.color = color;
        this.fontFormat = "";
    }

    public String getId() { return id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }

    public String getFontFormat() { return fontFormat; }
    public void setFontFormat(String fontFormat) { this.fontFormat = fontFormat; }

    public Location getSpawn() { return spawn; }
    public void setSpawn(Location spawn) { this.spawn = spawn; }

    public List<UUID> getMembers() { return members; }

    public void addMember(UUID uuid) {
        if (!members.contains(uuid)) members.add(uuid);
    }

    public void removeMember(UUID uuid) {
        members.remove(uuid);
    }

    public boolean hasMember(UUID uuid) {
        return members.contains(uuid);
    }

    public int getPoints() { return points; }
    public void addPoints(int amount) { this.points += amount; }
    public void resetPoints() { this.points = 0; }

    /**
     * Получить форматированное название команды (цвет + шрифт + имя).
     */
    public String getFormattedName() {
        ChatColor chatColor = getChatColor();
        String colorCode = chatColor != null ? chatColor.toString() : "";
        return colorCode + fontFormat.replace('&', '§') + name + "§r";
    }

    public ChatColor getChatColor() {
        try {
            return ChatColor.valueOf(color.toUpperCase());
        } catch (IllegalArgumentException e) {
            return ChatColor.WHITE;
        }
    }
}
