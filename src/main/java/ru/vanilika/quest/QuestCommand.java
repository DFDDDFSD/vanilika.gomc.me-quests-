package ru.vanilika.quest;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class QuestCommand implements TabExecutor {

    private final VanilikaQuest plugin;

    public QuestCommand(VanilikaQuest plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);

        if (sub.equals("reload")) {
            if (!sender.hasPermission("vanilikaquest.admin")) {
                plugin.msg(sender, "&cНет прав.");
                return true;
            }
            plugin.quests().save();
            plugin.reloadConfig();
            plugin.quests().load();
            plugin.msg(sender, "&aНастройки и квесты перезагружены.");
            return true;
        }
        if (sub.equals("reset")) {
            if (!sender.hasPermission("vanilikaquest.admin")) {
                plugin.msg(sender, "&cНет прав.");
                return true;
            }
            if (args.length < 2) {
                plugin.msg(sender, "&cИспользование: /" + label + " reset <игрок>");
                return true;
            }
            OfflinePlayer op = Bukkit.getOfflinePlayer(args[1]);
            plugin.quests().reset(op);
            plugin.msg(sender, "&aПрогресс игрока &f" + args[1] + " &aсброшен.");
            return true;
        }

        if (!(sender instanceof Player p)) {
            plugin.msg(sender, "&cТолько для игроков.");
            return true;
        }
        switch (sub) {
            case "daily" -> plugin.menus().openDaily(p);
            case "profile" -> plugin.menus().openProfile(p);
            case "top" -> plugin.menus().openTop(p);
            case "track" -> {
                if (args.length < 2) {
                    plugin.msg(p, "&cИспользование: /" + label + " track <id квеста>");
                    return true;
                }
                QuestDef q = plugin.quests().def(args[1]);
                if (q == null) {
                    plugin.msg(p, "&cКвест не найден.");
                    return true;
                }
                if (plugin.quests().status(p, q) != QuestManager.Status.ACTIVE) {
                    plugin.msg(p, "&cОтслеживать можно только начатый квест.");
                    return true;
                }
                plugin.quests().track(p, q);
            }
            default -> plugin.menus().openHub(p);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("daily", "profile", "top", "track"));
            if (sender.hasPermission("vanilikaquest.admin")) subs.addAll(List.of("reload", "reset"));
            for (String s : subs) if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("track")) {
            for (QuestDef q : plugin.quests().inCategoryAll()) out.add(q.id);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("reset")) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        }
        return out;
    }
}
