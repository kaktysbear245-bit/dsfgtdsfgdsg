package ru.capturegame.utils;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;

public class MessageUtils {

    private static String prefix = "&e[Системник]&r ";

    public static void setPrefix(String p) {
        prefix = p;
    }

    public static String getPrefix() {
        return prefix;
    }

    /**
     * Отправить системное сообщение игроку (с префиксом).
     */
    public static void sendSystem(Player player, String message) {
        player.sendMessage(colorize(prefix + message));
    }

    /**
     * Отправить обычное сообщение игроку.
     */
    public static void send(Player player, String message) {
        player.sendMessage(colorize(message));
    }

    /**
     * Преобразовать &-коды в Adventure Component.
     * Italic сброшен по умолчанию — Minecraft применяет курсив ко всем
     * именам предметов, если явно не указано обратное.
     */
    public static Component colorize(String text) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(text)
                .decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false);
    }


    /**
     * Преобразовать &-коды в §-строку (для API требующих String).
     */
    public static String colorizeStr(String text) {
        return text.replace('&', '§');
    }
}
