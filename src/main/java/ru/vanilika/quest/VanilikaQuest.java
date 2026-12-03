package ru.vanilika.quest;

import net.kyori.adventure.text.Component;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public class VanilikaQuest extends JavaPlugin {

    public static final String PREFIX = "&d✦ &fVanilika Quest &8» &r";

    private Economy economy;
    private QuestManager quests;
    private Menus menus;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        if (!setupEconomy()) {
            getLogger().warning("Экономика пока не найдена, проверю ещё раз после загрузки всех плагинов...");
            Bukkit.getScheduler().runTask(this, () -> {
                if (!setupEconomy()) {
                    getLogger().severe("Vault есть, но плагина экономики (например EssentialsX) нет!");
                    getServer().getPluginManager().disablePlugin(this);
                }
            });
        }

        quests = new QuestManager(this);
        quests.load();
        menus = new Menus(this);

        getServer().getPluginManager().registerEvents(new QuestListener(this), this);
        getServer().getPluginManager().registerEvents(new GuiListener(this), this);

        QuestCommand cmd = new QuestCommand(this);
        var pc = getCommand("quests");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }

        // каждую минуту: время онлайн для целей PLAYTIME и сохранение
        Bukkit.getScheduler().runTaskTimer(this, () -> quests.tickMinute(), 1200L, 1200L);
        getLogger().info("Vanilika Quest: квестов загружено: " + quests.inCategoryAll().size());
    }

    @Override
    public void onDisable() {
        if (quests != null) {
            for (Player p : Bukkit.getOnlinePlayers()) quests.hideTracker(p);
            quests.save();
        }
    }

    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return false;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        economy = rsp.getProvider();
        return economy != null;
    }

    public Economy economy() {
        return economy;
    }

    public QuestManager quests() {
        return quests;
    }

    public Menus menus() {
        return menus;
    }

    public String money(double v) {
        return economy == null ? String.valueOf((long) v) : economy.format(v);
    }

    public void msg(CommandSender to, String text) {
        to.sendMessage(Text.c(PREFIX + text));
    }

    public void msg(CommandSender to, Component text) {
        to.sendMessage(Component.text().append(Text.c(PREFIX)).append(text).build());
    }
}
