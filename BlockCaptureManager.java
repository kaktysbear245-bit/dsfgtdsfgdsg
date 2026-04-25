package ru.capturegame.utils;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;

public class PlatformUtils {

    /**
     * Построить 3х3 платформу из стекла указанного цвета вокруг центра.
     */
    public static void buildPlatform(Location center, Material glassMaterial) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Block b = center.getWorld().getBlockAt(
                        center.getBlockX() + dx,
                        center.getBlockY(),
                        center.getBlockZ() + dz
                );
                b.setType(glassMaterial);
            }
        }
    }

    /**
     * Определить Material стекла по строке цвета.
     */
    public static Material getGlassByColor(String color) {
        return switch (color.toUpperCase()) {
            case "RED"    -> Material.RED_STAINED_GLASS;
            case "GREEN"  -> Material.GREEN_STAINED_GLASS;
            case "LIME"   -> Material.LIME_STAINED_GLASS;
            case "YELLOW" -> Material.YELLOW_STAINED_GLASS;
            case "BLUE"   -> Material.BLUE_STAINED_GLASS;
            case "CYAN"   -> Material.CYAN_STAINED_GLASS;
            case "PURPLE" -> Material.PURPLE_STAINED_GLASS;
            case "PINK"   -> Material.PINK_STAINED_GLASS;
            case "ORANGE" -> Material.ORANGE_STAINED_GLASS;
            case "WHITE"  -> Material.WHITE_STAINED_GLASS;
            case "LIGHT_BLUE" -> Material.LIGHT_BLUE_STAINED_GLASS;
            case "MAGENTA" -> Material.MAGENTA_STAINED_GLASS;
            case "BROWN"  -> Material.BROWN_STAINED_GLASS;
            case "GRAY"   -> Material.GRAY_STAINED_GLASS;
            case "LIGHT_GRAY" -> Material.LIGHT_GRAY_STAINED_GLASS;
            case "BLACK"  -> Material.BLACK_STAINED_GLASS;
            default       -> Material.RED_STAINED_GLASS;
        };
    }

    /**
     * Проверить, стоит ли игрок на платформе (3x3 вокруг центра).
     */
    public static boolean isOnPlatform(Location playerLoc, Location center) {
        if (!playerLoc.getWorld().equals(center.getWorld())) return false;
        int dx = Math.abs(playerLoc.getBlockX() - center.getBlockX());
        int dz = Math.abs(playerLoc.getBlockZ() - center.getBlockZ());
        int dy = playerLoc.getBlockY() - center.getBlockY();
        // dy 0..4 — учитываем прыжки, приседание, разные высоты платформ
        return dx <= 1 && dz <= 1 && dy >= 0 && dy <= 4;
    }
}
