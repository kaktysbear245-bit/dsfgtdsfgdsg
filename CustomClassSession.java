package ru.capturegame.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.capturegame.CapturePlugin;
import ru.capturegame.config.PluginConfig;
import ru.capturegame.utils.MessageUtils;

import java.util.*;
import java.util.function.Consumer;

public class GlobalSettingsGUI implements Listener {

    private static final String TITLE = "§6Глобальные настройки";
    private final CapturePlugin plugin;

    public GlobalSettingsGUI(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        PluginConfig cfg = plugin.getPluginConfig2();
        Inventory inv = Bukkit.createInventory(null, 54, TITLE);

        inv.setItem(10, makeItem(Material.CLOCK, "&eУдаров для захвата: &f" + cfg.getDefaultHitsToCapture(),
                Arrays.asList("&aЛКМ: +1", "&cПКМ: -1")));
        inv.setItem(11, makeItem(Material.GOLD_NUGGET, "&bОчков/сек по умолчанию: &f" + cfg.getDefaultPointsPerSecond(),
                Arrays.asList("&aЛКМ: +1", "&cПКМ: -1")));
        inv.setItem(12, makeItem(Material.GOLD_INGOT, "&6Очков для победы: &f" + cfg.getDefaultPointsToWin(),
                Arrays.asList("&aЛКМ: +10", "&cПКМ: -10")));
        inv.setItem(13, makeItem(Material.DAYLIGHT_DETECTOR, "&dСекунд до старта: &f" + cfg.getDefaultCountdownSeconds(),
                Arrays.asList("&aЛКМ: +1", "&cПКМ: -1")));
        inv.setItem(14, makeItem(Material.PLAYER_HEAD, "&aМин. игроков для отсчёта: &f" + cfg.getDefaultWaitingPlayers(),
                Arrays.asList("&aЛКМ: +1", "&cПКМ: -1")));
        inv.setItem(15, makeItem(Material.SKELETON_SKULL, "&cВремя наблюдателя (сек): &f" + cfg.getDefaultRespawnSeconds(),
                Arrays.asList("&7Сколько секунд игрок ждёт после смерти", "&aЛКМ: +1", "&cПКМ: -1")));
        inv.setItem(16, makeItem(Material.DIAMOND_SWORD, "&6Очков за килл: &f" + cfg.getDefaultKillPoints(),
                Arrays.asList("&7Очки команде за каждое убийство", "&7(0 = не давать)", "&aЛКМ: +1", "&cПКМ: -1")));
        inv.setItem(17, makeItem(Material.BARRIER, "&cРадиус защиты точки (блоки): &f" + cfg.getDefaultBlockProtectRadius(),
                Arrays.asList("&7Нельзя ломать/ставить блоки в этом", "&7радиусе вокруг точки захвата", "&7(0 = выключено)", "&aЛКМ: +1", "&cПКМ: -1")));
        inv.setItem(32, makeItem(Material.SHIELD, "&eРадиус защиты спавна: &f" + cfg.getSpawnProtectRadius(),
                Arrays.asList("&7Нельзя ломать блоки и взрывать", "&7в этом радиусе вокруг спавна команды", "&7(0 = выключено)", "&aЛКМ: +1  &cПКМ: -1  &aShift: ±5")));
        inv.setItem(33, makeItem(Material.TNT, "&cРадиус защиты точки (взрывы): &f" + cfg.getCapturePointExplosionRadius(),
                Arrays.asList("&7Взрывы не работают в этом радиусе", "&7вокруг точки захвата", "&7(0 = выключено)", "&aЛКМ: +1  &cПКМ: -1  &aShift: ±5")));
        inv.setItem(19, makeItem(Material.COMPASS, "&aГлобальный спавн",
                Collections.singletonList("&aНажмите, чтобы установить на вашей позиции")));
        inv.setItem(20, makeItem(Material.PAPER, "&eПрефикс системных сообщений: &f" + cfg.getSystemPrefix(),
                Collections.singletonList("&aНажмите для изменения")));
        inv.setItem(21, makeItem(Material.PAINTING, "&bЦвет префикса: &f" + cfg.getSystemPrefixColor(),
                Collections.singletonList("&aНажмите для изменения")));

        // Киты для кастомлобби
        List<String> kitsLore = new ArrayList<>();
        kitsLore.add("&7Текущие:");
        cfg.getCustomLobbyKits().forEach(k -> kitsLore.add("  &f- " + k));
        kitsLore.add("&aНажмите для редактирования");
        inv.setItem(22, makeItem(Material.COMMAND_BLOCK, "&6Команда выдачи кита: &f" + cfg.getKitGiveCommand(),
                Arrays.asList("&7{player} = имя игрока, {kit} = кит",
                        "&7Пример: kits give {player} {kit}",
                        "&aНажмите для изменения")));
        inv.setItem(28, makeItem(Material.DIAMOND_SWORD, "&dДоступные киты (кастомлобби)", kitsLore));

        // Карты для кастомлобби
        List<String> mapsLore = new ArrayList<>();
        mapsLore.add("&7Текущие:");
        cfg.getCustomLobbyMaps().forEach(m -> mapsLore.add("  &f- " + m));
        mapsLore.add("&aНажмите для редактирования");
        inv.setItem(30, makeItem(Material.FILLED_MAP, "&bДоступные карты (кастомлобби)", mapsLore));

        // Цвета платформ
        inv.setItem(37, makeItem(Material.RED_STAINED_GLASS, "&cЦвет пустого лобби: &f" + cfg.getPlatformColorEmpty(),
                Collections.singletonList("&aНажмите для изменения")));
        inv.setItem(38, makeItem(Material.GREEN_STAINED_GLASS, "&aЦвет при отсчёте: &f" + cfg.getPlatformColorCountdown(),
                Collections.singletonList("&aНажмите для изменения")));
        inv.setItem(39, makeItem(Material.YELLOW_STAINED_GLASS, "&eЦвет при настройке: &f" + cfg.getPlatformColorConfiguring(),
                Collections.singletonList("&aНажмите для изменения")));
        inv.setItem(41, makeItem(Material.LIME_STAINED_GLASS, "&aЦвет при выборе команды: &f" + cfg.getPlatformColorSelecting(),
                Collections.singletonList("&aНажмите для изменения")));
        inv.setItem(29, makeItem(
                cfg.isHologramFixed() ? Material.LODESTONE : Material.ENDER_EYE,
                (cfg.isHologramFixed() ? "&aФИКС" : "&bВРАЩЕНИЕ") + " &fГолограммы лобби",
                Arrays.asList(
                        "&7Режим отображения голограмм над лобби:",
                        cfg.isHologramFixed()
                                ? "&a● Фиксированы &7— смотрят в сторону взгляда при установке"
                                : "&b● Вращаются &7— всегда повёрнуты к игроку",
                        "&aНажмите для переключения")));
        // Рейтинг ELO
        inv.setItem(42, makeItem(Material.GOLD_INGOT, "&6Рейтинг за победу: &a+" + cfg.getRatingWin(),
                Arrays.asList("&7Сколько ELO прибавляется за победу", "&aЛКМ: +1  &cПКМ: -1", "&aShift: ±5")));
        inv.setItem(44, makeItem(Material.EMERALD, "&aМонет за победу: &f" + cfg.getCoinsPerWin(),
                Arrays.asList("&7Монеты выдаются за победу", "&7только в рейтинговой игре", "&aЛКМ: +1  &cПКМ: -1", "&aShift: ±10")));
        inv.setItem(43, makeItem(Material.IRON_INGOT, "&6Рейтинг за поражение: &c-" + cfg.getRatingLoss(),
                Arrays.asList("&7Сколько ELO снимается за поражение", "&aЛКМ: +1  &cПКМ: -1", "&aShift: ±5")));
        inv.setItem(40, makeItem(Material.WHITE_STAINED_GLASS, "&fЦвет частиц по умолчанию: &f" + cfg.getParticlesDefaultColor(),
                Collections.singletonList("&aНажмите для изменения")));

        // Сообщения входа/выхода
        inv.setItem(48, makeItem(
                cfg.isShowJoinMessages() ? Material.LIME_DYE : Material.GRAY_DYE,
                (cfg.isShowJoinMessages() ? "&aВКЛ" : "&7ВЫКЛ") + " &fСообщения входа/выхода",
                Arrays.asList("&7Показывать сообщения когда игрок",
                        "&7заходит или выходит с сервера",
                        "&aНажмите для переключения")));
        inv.setItem(50, makeItem(
                cfg.isCustomJoinMessages() ? Material.LIME_DYE : Material.GRAY_DYE,
                (cfg.isCustomJoinMessages() ? "&aВКЛ" : "&7ВЫКЛ") + " &fКастомные [+]/[-] сообщения",
                Arrays.asList("&7Заменяет стандартные сообщения Minecraft",
                        "&7на: " + cfg.getSystemPrefixColor() + "[+] &fНик",
                        "&aНажмите для переключения")));

        // Звуки смерти
        inv.setItem(46, makeItem(Material.NOTE_BLOCK, "&cЗвук смерти 1: &f" + cfg.getDeathSound1(),
                Arrays.asList("&7Громкость: &f" + cfg.getDeathSound1Volume() + "  Тон: &f" + cfg.getDeathSound1Pitch(),
                        "&aНажмите для изменения")));
        inv.setItem(47, makeItem(Material.NOTE_BLOCK, "&cЗвук смерти 2: &f" + cfg.getDeathSound2(),
                Arrays.asList("&7Громкость: &f" + cfg.getDeathSound2Volume() + "  Тон: &f" + cfg.getDeathSound2Pitch(),
                        "&aНажмите для изменения")));

        inv.setItem(49, makeItem(Material.LIME_WOOL, "&aСохранить", Collections.singletonList("&7Сохранить все настройки")));
        inv.setItem(45, makeItem(Material.ARROW, "&7Назад", Collections.emptyList()));

        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                .plainText().serialize(event.getView().title());
        if (!title.contains("Глобальные настройки")) return;
        event.setCancelled(true);
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getView().getTopInventory().getSize()) return;

        PluginConfig cfg = plugin.getPluginConfig2();
        boolean right = event.isRightClick();

        switch (event.getRawSlot()) {
            case 10 -> { cfg.setDefaultHitsToCapture(Math.max(1, cfg.getDefaultHitsToCapture() + (right ? -1 : 1))); open(player); }
            case 11 -> { cfg.setDefaultPointsPerSecond(Math.max(1, cfg.getDefaultPointsPerSecond() + (right ? -1 : 1))); open(player); }
            case 12 -> { cfg.setDefaultPointsToWin(Math.max(10, cfg.getDefaultPointsToWin() + (right ? -10 : 10))); open(player); }
            case 13 -> { cfg.setDefaultCountdownSeconds(Math.max(3, cfg.getDefaultCountdownSeconds() + (right ? -1 : 1))); open(player); }
            case 14 -> { cfg.setDefaultWaitingPlayers(Math.max(1, cfg.getDefaultWaitingPlayers() + (right ? -1 : 1))); open(player); }
            case 15 -> { cfg.setDefaultRespawnSeconds(Math.max(0, cfg.getDefaultRespawnSeconds() + (right ? -1 : 1))); open(player); }
            case 16 -> { cfg.setDefaultKillPoints(Math.max(0, cfg.getDefaultKillPoints() + (right ? -1 : 1))); open(player); }
            case 17 -> { cfg.setDefaultBlockProtectRadius(Math.max(0, cfg.getDefaultBlockProtectRadius() + (right ? -1 : 1))); open(player); }
            case 32 -> {
                int d32 = right ? -1 : 1;
                if (event.isShiftClick()) d32 *= 5;
                cfg.setSpawnProtectRadius(Math.max(0, cfg.getSpawnProtectRadius() + d32));
                cfg.save(); open(player);
            }
            case 33 -> {
                int d33 = right ? -1 : 1;
                if (event.isShiftClick()) d33 *= 5;
                cfg.setCapturePointExplosionRadius(Math.max(0, cfg.getCapturePointExplosionRadius() + d33));
                cfg.save(); open(player);
            }
            case 19 -> {
                cfg.setGlobalSpawn(player.getLocation().clone());
                MessageUtils.sendSystem(player, "&aГлобальный спавн установлен на вашей позиции.");
                cfg.save(); open(player);
            }
            case 20 -> {
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите новый префикс системных сообщений:");
                ChatInputListener.waitForInput(player, input -> { cfg.setSystemPrefix(input); cfg.save(); open(player); });
            }
            case 21 -> {
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите код цвета префикса (например &e, &a, &c):");
                ChatInputListener.waitForInput(player, input -> { cfg.setSystemPrefixColor(input); cfg.save(); open(player); });
            }
            case 22 -> {
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите команду выдачи кита (&f{player}&e = игрок, &f{kit}&e = кит):");
                MessageUtils.sendSystem(player, "&7Пример для PlayerKits 2: &fkits give {player} {kit}");
                ChatInputListener.waitForInput(player, input -> {
                    cfg.setKitGiveCommand(input.trim());
                    cfg.save();
                    open(player);
                });
            }
            case 28 -> {
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите название кита для добавления в список (или 'убрать <название>' для удаления):");
                ChatInputListener.waitForInput(player, input -> {
                    if (input.startsWith("убрать ")) {
                        cfg.getCustomLobbyKits().remove(input.substring(7).trim());
                    } else {
                        if (!cfg.getCustomLobbyKits().contains(input.trim()))
                            cfg.getCustomLobbyKits().add(input.trim());
                    }
                    cfg.save(); open(player);
                });
            }
            case 30 -> {
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите id карты для добавления (или 'убрать <id>' для удаления):");
                ChatInputListener.waitForInput(player, input -> {
                    if (input.startsWith("убрать ")) {
                        cfg.getCustomLobbyMaps().remove(input.substring(7).trim());
                    } else {
                        if (!cfg.getCustomLobbyMaps().contains(input.trim()))
                            cfg.getCustomLobbyMaps().add(input.trim());
                    }
                    cfg.save(); open(player);
                });
            }
            case 37 -> promptColor(player, "пустого лобби", input -> { cfg.setPlatformColorEmpty(input.toUpperCase()); cfg.save(); open(player); });
            case 38 -> promptColor(player, "отсчёта", input -> { cfg.setPlatformColorCountdown(input.toUpperCase()); cfg.save(); open(player); });
            case 39 -> promptColor(player, "настройки кастомлобби", input -> { cfg.setPlatformColorConfiguring(input.toUpperCase()); cfg.save(); open(player); });
            case 40 -> promptColor(player, "частиц по умолчанию", input -> { cfg.setParticlesDefaultColor(input.toUpperCase()); cfg.save(); open(player); });
            case 29 -> {
                cfg.setHologramFixed(!cfg.isHologramFixed());
                cfg.save();
                // Перестроить все голограммы
                plugin.getLobbyManager().getAllLobbies().forEach(plugin.getLobbyManager()::updateHologram);
                open(player);
            }
            case 42 -> {
                int delta42 = right ? -1 : 1;
                if (event.isShiftClick()) delta42 *= 5;
                cfg.setRatingWin(Math.max(0, cfg.getRatingWin() + delta42));
                cfg.save(); open(player);
            }
            case 44 -> {
                int delta44 = right ? -1 : 1;
                if (event.isShiftClick()) delta44 *= 10;
                cfg.setCoinsPerWin(Math.max(0, cfg.getCoinsPerWin() + delta44));
                cfg.save(); open(player);
            }
            case 43 -> {
                int delta43 = right ? -1 : 1;
                if (event.isShiftClick()) delta43 *= 5;
                cfg.setRatingLoss(Math.max(0, cfg.getRatingLoss() + delta43));
                cfg.save(); open(player);
            }
            case 48 -> {
                cfg.setShowJoinMessages(!cfg.isShowJoinMessages());
                cfg.save(); open(player);
            }
            case 50 -> {
                cfg.setCustomJoinMessages(!cfg.isCustomJoinMessages());
                cfg.save(); open(player);
            }
            case 46 -> {
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите звук смерти 1 (напр. ENTITY_ILLUSIONER_DEATH):");
                MessageUtils.sendSystem(player, "&7Все звуки: &fhttps://minecraft.wiki/w/Sounds.json");
                ChatInputListener.waitForInput(player, input -> {
                    String[] parts = input.trim().split(" ");
                    cfg.setDeathSound1(parts[0].toUpperCase());
                    if (parts.length > 1) try { cfg.setDeathSound1Volume(Float.parseFloat(parts[1])); } catch (Exception ignored) {}
                    if (parts.length > 2) try { cfg.setDeathSound1Pitch(Float.parseFloat(parts[2])); } catch (Exception ignored) {}
                    // Предпрослушать звук
                    try { player.playSound(player.getLocation(), org.bukkit.Sound.valueOf(parts[0].toUpperCase()), cfg.getDeathSound1Volume(), cfg.getDeathSound1Pitch()); } catch (Exception ignored) {}
                    cfg.save(); open(player);
                });
            }
            case 47 -> {
                player.closeInventory();
                MessageUtils.sendSystem(player, "&eВведите звук смерти 2 (напр. BLOCK_AMETHYST_BLOCK_HIT):");
                MessageUtils.sendSystem(player, "&7Формат: &fНАЗВАНИЕ [громкость] [тон] &7(напр. BLOCK_AMETHYST_BLOCK_HIT 1.0 0.5)");
                ChatInputListener.waitForInput(player, input -> {
                    String[] parts = input.trim().split(" ");
                    cfg.setDeathSound2(parts[0].toUpperCase());
                    if (parts.length > 1) try { cfg.setDeathSound2Volume(Float.parseFloat(parts[1])); } catch (Exception ignored) {}
                    if (parts.length > 2) try { cfg.setDeathSound2Pitch(Float.parseFloat(parts[2])); } catch (Exception ignored) {}
                    try { player.playSound(player.getLocation(), org.bukkit.Sound.valueOf(parts[0].toUpperCase()), cfg.getDeathSound2Volume(), cfg.getDeathSound2Pitch()); } catch (Exception ignored) {}
                    cfg.save(); open(player);
                });
            }
            case 49 -> { cfg.save(); MessageUtils.sendSystem(player, "&aНастройки сохранены!"); }
            case 45 -> plugin.getMainGameGUI().open(player);
        }
    }

    private void promptColor(Player player, String what, java.util.function.Consumer<String> callback) {
        player.closeInventory();
        MessageUtils.sendSystem(player, "&eВведите цвет для " + what + " (RED, GREEN, YELLOW, BLUE, CYAN и т.д.):");
        ChatInputListener.waitForInput(player, callback);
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
}
