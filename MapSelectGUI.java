package ru.capturegame.commands;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import ru.capturegame.CapturePlugin;
import ru.capturegame.token.TokenManager;
import ru.capturegame.utils.MessageUtils;

import java.util.*;

/**
 * /tokens                          — посмотреть свои токены
 * /tokens give <игрок> <кол-во>    — выдать токены (нужна perm capturegame.admin)
 * /tokens take <игрок> <кол-во>    — забрать токены (нужна perm capturegame.admin)
 * /tokens check <игрок>            — посмотреть токены другого (admin)
 * /tokens reload                   — перезагрузить (admin)
 */
public class TokensCommand implements CommandExecutor, TabCompleter {

    private final CapturePlugin plugin;

    public TokensCommand(CapturePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        TokenManager tm = plugin.getTokenManager();

        // /tokens — свои токены
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Только для игроков.");
                return true;
            }
            int cur   = tm.getTokens(player.getUniqueId());
            int daily = tm.getDailyLimit(player.getUniqueId());
            long sec  = tm.getSecondsUntilReset(player.getUniqueId());
            String time = formatTime(sec);

            player.sendMessage(MessageUtils.colorize("&8&m                              "));
            player.sendMessage(MessageUtils.colorize("  &6&l⬡ Токены"));
            player.sendMessage(MessageUtils.colorize("  &7Текущий баланс: &e" + ru.capturegame.token.TokenManager.format(cur) + " &7/ &e" + ru.capturegame.token.TokenManager.format(daily)));
            player.sendMessage(MessageUtils.colorize("  &7Обновление через: &f" + time));
            player.sendMessage(MessageUtils.colorize("  &7Токены тратятся при &fзапуске игры&7."));
            player.sendMessage(MessageUtils.colorize("&8&m                              "));
            return true;
        }

        String sub = args[0].toLowerCase();

        // /tokens give <игрок> <кол-во>
        if (sub.equals("give") || sub.equals("take")) {
            if (!sender.hasPermission("capturegame.admin")) {
                sender.sendMessage(MessageUtils.colorize("&cНедостаточно прав."));
                return true;
            }
            if (args.length < 3) {
                sender.sendMessage(MessageUtils.colorize("&cИспользование: /tokens " + sub + " <игрок> <кол-во>"));
                return true;
            }
            Player target = Bukkit.getPlayer(args[1]);
            if (target == null) {
                sender.sendMessage(MessageUtils.colorize("&cИгрок &f" + args[1] + " &cне найден."));
                return true;
            }
            int amount;
            String amtStr = args[2];
            if (amtStr.equalsIgnoreCase("inf") || amtStr.equals("∞")) {
                amount = ru.capturegame.token.TokenManager.INF;
            } else {
                try { amount = Integer.parseInt(amtStr); }
                catch (NumberFormatException e) {
                    sender.sendMessage(MessageUtils.colorize("&cНеверное число: &f" + amtStr + " &7(или inf для бесконечных)"));
                    return true;
                }
                if (amount <= 0) {
                    sender.sendMessage(MessageUtils.colorize("&cЧисло должно быть больше 0."));
                    return true;
                }
            }

            // Поддержка "all" в take
            if (sub.equals("take") && args[2].equalsIgnoreCase("all")) {
                plugin.getTokenManager().takeAllTokens(target.getUniqueId());
                sender.sendMessage(MessageUtils.colorize("&cВсе токены у &f" + target.getName() + " &cзабраны."));
                target.sendMessage(MessageUtils.colorize("&c&l[Токены] &r&cВсе ваши токены забраны. Баланс: &e0"));
                return true;
            }

            if (sub.equals("give")) {
                tm.giveTokens(target.getUniqueId(), amount);
                String amountFmt = ru.capturegame.token.TokenManager.format(amount);
                sender.sendMessage(MessageUtils.colorize("&aВыдано &e" + amountFmt + " &aтокенов игроку &f" + target.getName() + "&a. Теперь у него: &e" + ru.capturegame.token.TokenManager.format(tm.getTokens(target.getUniqueId()))));
                target.sendMessage(MessageUtils.colorize("&a&l[Токены] &r&aВам выдали &e" + amountFmt + " &aтокенов. Баланс: &e" + ru.capturegame.token.TokenManager.format(tm.getTokens(target.getUniqueId()))));
            } else {
                tm.takeTokens(target.getUniqueId(), amount);
                sender.sendMessage(MessageUtils.colorize("&cЗабрано &e" + amount + " &cтокенов у игрока &f" + target.getName() + "&c. Теперь у него: &e" + tm.getTokens(target.getUniqueId())));
                target.sendMessage(MessageUtils.colorize("&c&l[Токены] &r&cУ вас забрали &e" + amount + " &cтокенов. Баланс: &e" + tm.getTokens(target.getUniqueId())));
            }
            return true;
        }

        // /tokens check <игрок>
        if (sub.equals("check")) {
            if (!sender.hasPermission("capturegame.admin")) {
                sender.sendMessage(MessageUtils.colorize("&cНедостаточно прав."));
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage(MessageUtils.colorize("&cИспользование: /tokens check <игрок>"));
                return true;
            }
            Player target = Bukkit.getPlayer(args[1]);
            if (target == null) {
                sender.sendMessage(MessageUtils.colorize("&cИгрок &f" + args[1] + " &cне найден."));
                return true;
            }
            int cur   = tm.getTokens(target.getUniqueId());
            int daily = tm.getDailyLimit(target.getUniqueId());
            long sec  = tm.getSecondsUntilReset(target.getUniqueId());
            sender.sendMessage(MessageUtils.colorize("&6[Токены] &f" + target.getName() + ": &e" + cur + "&7/&e" + daily + " &7(обновление через &f" + formatTime(sec) + "&7)"));
            return true;
        }

        // /tokens reload
        if (sub.equals("reload")) {
            if (!sender.hasPermission("capturegame.admin")) {
                sender.sendMessage(MessageUtils.colorize("&cНедостаточно прав."));
                return true;
            }
            plugin.getTokenManager().save();
            plugin.getTokenManager().load();
            sender.sendMessage(MessageUtils.colorize("&aТокены перезагружены."));
            return true;
        }

        sender.sendMessage(MessageUtils.colorize("&cНеизвестная подкоманда. Используйте: /tokens [give|take|check|reload]"));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(Arrays.asList("give", "take", "check", "reload"));
            subs.removeIf(s -> !s.startsWith(args[0].toLowerCase()));
            return subs;
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("take") || args[0].equalsIgnoreCase("check"))) {
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
            names.removeIf(n -> !n.toLowerCase().startsWith(args[1].toLowerCase()));
            return names;
        }
        return Collections.emptyList();
    }

    private String formatTime(long seconds) {
        if (seconds <= 0) return "скоро";
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        long s = seconds % 60;
        if (h > 0) return h + "ч " + m + "м";
        if (m > 0) return m + "м " + s + "с";
        return s + "с";
    }
}
