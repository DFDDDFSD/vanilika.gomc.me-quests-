package ru.vanilika.quest;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Все меню Vanilika Quest. У каждого меню свой единый цвет фона. */
public class Menus {

    private static final Material BG_HUB = Material.PURPLE_STAINED_GLASS_PANE;
    private static final Material BG_CAT = Material.PINK_STAINED_GLASS_PANE;
    private static final Material BG_QUEST = Material.CYAN_STAINED_GLASS_PANE;
    private static final Material BG_DAILY = Material.LIME_STAINED_GLASS_PANE;
    private static final Material BG_PROFILE = Material.LIGHT_BLUE_STAINED_GLASS_PANE;
    private static final Material BG_TOP = Material.ORANGE_STAINED_GLASS_PANE;

    private static final Pattern CRATE_CMD = Pattern.compile("^/?crates give %player% (\\S+)(?: (\\d+))?$");

    // слоты главного меню
    private static final int H_DAILY = 29, H_PROFILE = 31, H_TOP = 33, H_CLOSE = 40;
    // слоты окна квеста (54)
    private static final int Q_TRACK = 47, Q_ACTION = 49;

    private final VanilikaQuest plugin;
    private final QuestManager qm;

    public Menus(VanilikaQuest plugin) {
        this.plugin = plugin;
        this.qm = plugin.quests();
    }

    // ====================== помощники ======================

    private static void fill(Inventory inv, Material bg) {
        ItemStack pane = new ItemStack(bg);
        ItemMeta meta = pane.getItemMeta();
        meta.displayName(Component.space());
        pane.setItemMeta(meta);
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, pane);
    }

    private static ItemStack item(Material m, String name, List<Component> lore, boolean glow) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Text.i(name));
        if (lore != null && !lore.isEmpty()) meta.lore(lore);
        if (glow) meta.setEnchantmentGlintOverride(true);
        it.setItemMeta(meta);
        return it;
    }

    private static int backSlot(Inventory inv) {
        return (inv.getSize() / 9 - 1) * 9;
    }

    private static ItemStack backItem() {
        return item(Material.ARROW, "&e&l← НАЗАД", null, false);
    }

    private static String bar(double ratio) {
        int filled = (int) Math.round(Math.max(0, Math.min(1, ratio)) * 10);
        return "&a" + "█".repeat(filled) + "&7" + "█".repeat(10 - filled);
    }

    private static String timeText(int minutes) {
        int h = minutes / 60;
        int m = minutes % 60;
        if (h > 0 && m > 0) return h + " ч " + m + " мин";
        if (h > 0) return h + " ч";
        return m + " мин";
    }

    private String plainName(QuestDef q) {
        return Text.plain(Text.c(q.name));
    }

    private ItemStack head(Player p, String name, List<Component> lore) {
        ItemStack it = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) it.getItemMeta();
        meta.setOwningPlayer(p);
        meta.displayName(Text.i(name));
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    private String money(double v) {
        return plugin.money(v);
    }

    // ====================== главное меню ======================

    public void openHub(Player p) {
        qm.ensureDaily(p);
        qm.sync(p, false);
        QuestMenu h = new QuestMenu(QuestMenu.Type.HUB, "");
        Inventory inv = Bukkit.createInventory(h, 45, Text.title());
        h.inv = inv;
        renderHub(inv, p);
        p.openInventory(inv);
    }

    private void renderHub(Inventory inv, Player p) {
        fill(inv, BG_HUB);
        QuestManager.PlayerData d = qm.data(p);
        int ri = qm.rankIndex(d);
        List<QuestManager.Rank> ranks = qm.ranks();

        inv.setItem(4, head(p, "&d✦ &f&l" + p.getName(), Text.lore(
                "&7Ранг: &d" + ranks.get(ri).name(),
                "&7Очки ранга: &f" + d.rankXp,
                "&7Бонус к наградам: &a+" + Math.round(qm.rankBonus(d) * 100) + "%",
                "&7Выполнено квестов: &f" + d.claimed,
                "&7Квесты выполняются автоматически",
                "&7В процессе: &f" + qm.activeCount(p))));

        List<QuestManager.Category> cats = new ArrayList<>(qm.categories());
        int[] slots = Layout.centered(cats.size());
        for (int i = 0; i < slots.length; i++) {
            QuestManager.Category c = cats.get(i);
            int total = 0, done = 0, ready = 0;
            for (QuestDef q : qm.inCategory(c.id())) {
                total++;
                QuestManager.Status st = qm.status(p, q);
                if (st == QuestManager.Status.DONE) done++;
                if (st == QuestManager.Status.COMPLETE) ready++;
            }
            List<Component> lore = new ArrayList<>();
            lore.add(Text.i("&7Квестов: &f" + done + "&7/&f" + total));
            lore.add(Text.i(bar(total == 0 ? 0 : (double) done / total)));
            if (ready > 0) lore.add(Text.i("&a★ Наград готово: &f" + ready));
            lore.add(Text.i(""));
            lore.add(Text.i("&aНажмите, чтобы открыть"));
            inv.setItem(slots[i], item(c.icon(), c.name(), lore, ready > 0));
        }

        int dailyDone = 0;
        for (QuestManager.DailyState ds : d.dailies) if (ds.done) dailyDone++;
        inv.setItem(H_DAILY, item(Material.CLOCK, "&a&lЕЖЕДНЕВНЫЕ", Text.lore(
                "&7Выполнено сегодня: &f" + dailyDone + "&7/&f" + d.dailies.size(),
                "&7Серия дней: &f" + qm.effectiveStreak(d),
                "&aНажмите, чтобы открыть"), dailyDone < d.dailies.size()));
        inv.setItem(H_PROFILE, item(Material.BOOK, "&b&lПРОФИЛЬ И РАНГ", Text.lore(
                "&7Ваш ранг, очки и бонусы", "&aНажмите, чтобы открыть"), false));
        inv.setItem(H_TOP, item(Material.TOTEM_OF_UNDYING, "&6&lТОП ИГРОКОВ", Text.lore(
                "&7Лучшие по очкам ранга", "&aНажмите, чтобы открыть"), false));
        inv.setItem(H_CLOSE, item(Material.BARRIER, "&c&lЗАКРЫТЬ", null, false));
    }

    // ====================== категория ======================

    public void openCategory(Player p, String catId) {
        QuestManager.Category c = qm.category(catId);
        if (c == null) return;
        QuestMenu h = new QuestMenu(QuestMenu.Type.CATEGORY, catId);
        Inventory inv = Bukkit.createInventory(h, 45, Text.title(Text.plain(Text.c(c.name()))));
        h.inv = inv;
        renderCategory(inv, p, c);
        p.openInventory(inv);
    }

    private void renderCategory(Inventory inv, Player p, QuestManager.Category c) {
        fill(inv, BG_CAT);
        inv.setItem(4, item(c.icon(), c.name(), Text.lore("&7Выберите квест"), false));
        List<QuestDef> list = qm.inCategory(c.id());
        int[] slots = Layout.centered(list.size());
        for (int i = 0; i < slots.length; i++) inv.setItem(slots[i], questItem(p, list.get(i)));
        inv.setItem(backSlot(inv), backItem());
    }

    private ItemStack questItem(Player p, QuestDef q) {
        QuestManager.Status st = qm.status(p, q);
        List<Component> lore = new ArrayList<>();
        for (String line : q.description) lore.add(Text.i("&7" + line));
        lore.add(Text.i(""));
        lore.add(Text.i("&7Время: &f~" + timeText(q.minutes)));
        lore.add(Text.i("&7Награда: &6" + money(qm.money(q.rewards.money, qm.data(p)))));

        switch (st) {
            case LOCKED -> {
                QuestDef req = qm.def(q.requires);
                lore.add(Text.i(""));
                lore.add(Text.i("&c🔒 Сначала выполните: &f" + (req == null ? q.requires : plainName(req))));
                return item(Material.BARRIER, "&8" + plainName(q), lore, false);
            }
            case ACTIVE -> {
                double r = qm.ratio(q, qm.progress(p, q));
                lore.add(Text.i(""));
                lore.add(Text.i("&eВыполняется: " + Math.round(r * 100) + "%"));
                lore.add(Text.i(bar(r)));
                lore.add(Text.i("&aНажмите, чтобы открыть"));
                return item(q.icon, q.name, lore, false);
            }
            case COMPLETE -> {
                lore.add(Text.i(""));
                lore.add(Text.i("&a★ Выполнено! Заберите награду"));
                return item(q.icon, q.name, lore, true);
            }
            case DONE -> {
                lore.add(Text.i(""));
                lore.add(Text.i("&a✔ Выполнено"));
                return item(Material.LIME_DYE, "&a✔ " + plainName(q), lore, false);
            }
            default -> {
                lore.add(Text.i(""));
                lore.add(Text.i("&aНажмите, чтобы открыть"));
                return item(q.icon, q.name, lore, false);
            }
        }
    }

    // ====================== окно квеста ======================

    public void openQuest(Player p, QuestDef q) {
        qm.sync(p, false);
        QuestMenu h = new QuestMenu(QuestMenu.Type.QUEST, q.id);
        Inventory inv = Bukkit.createInventory(h, 54, Text.title(plainName(q)));
        h.inv = inv;
        renderQuest(inv, p, q);
        p.openInventory(inv);
    }

    private List<ItemStack> rewardIcons(QuestDef q, QuestManager.PlayerData d) {
        List<ItemStack> out = new ArrayList<>();
        QuestDef.Rewards r = q.rewards;
        if (r.money > 0) {
            out.add(item(Material.GOLD_INGOT, "&6Монеты: &f" + money(qm.money(r.money, d)),
                    Text.lore("&7С учётом вашего ранга: &a+" + Math.round(qm.rankBonus(d) * 100) + "%"), false));
        }
        for (ItemStack it : r.items) {
            ItemStack c = it.clone();
            ItemMeta meta = c.getItemMeta();
            List<Component> lore = new ArrayList<>(meta.lore() == null ? List.<Component>of() : meta.lore());
            lore.add(Text.i("&8Награда за квест"));
            meta.lore(lore);
            c.setItemMeta(meta);
            out.add(c);
        }
        if (r.levels > 0) out.add(item(Material.EXPERIENCE_BOTTLE, "&aОпыт: &f" + r.levels + " уровней", null, false));
        for (String cmd : r.commands) {
            Matcher m = CRATE_CMD.matcher(cmd.trim());
            if (m.matches()) {
                String n = m.group(2) == null ? "1" : m.group(2);
                out.add(item(Material.CHEST, "&dКейс: &f" + m.group(1) + " ×" + n, Text.lore("&7Vanilika Crates"), true));
            } else {
                out.add(item(Material.COMMAND_BLOCK, "&bОсобая награда", null, false));
            }
        }
        out.add(item(Material.NETHER_STAR, "&dОчки ранга: &f+" + q.rankXp, null, false));
        return out;
    }

    private void renderQuest(Inventory inv, Player p, QuestDef q) {
        fill(inv, BG_QUEST);
        QuestManager.PlayerData d = qm.data(p);
        QuestManager.Status st = qm.status(p, q);
        QuestManager.Progress pr = qm.progress(p, q);
        boolean active = st == QuestManager.Status.ACTIVE;

        List<Component> head = new ArrayList<>();
        for (String line : q.description) head.add(Text.i("&7" + line));
        head.add(Text.i(""));
        head.add(Text.i("&7Время: &f~" + timeText(q.minutes)));
        if (st == QuestManager.Status.ACTIVE || st == QuestManager.Status.COMPLETE) {
            double r = qm.ratio(q, pr);
            head.add(Text.i("&7Прогресс: &f" + Math.round(r * 100) + "%"));
            head.add(Text.i(bar(r)));
        }
        inv.setItem(4, item(q.icon, q.name, head, st == QuestManager.Status.COMPLETE));

        int n = Math.min(7, q.objectives.size());
        int[] cols = Layout.cols(n);
        for (int i = 0; i < n; i++) {
            Objective o = q.objectives.get(i);
            long cur = st == QuestManager.Status.DONE || st == QuestManager.Status.COMPLETE ? o.amount
                    : Math.min(o.amount, i < pr.prog.length ? pr.prog[i] : 0);
            boolean done = cur >= o.amount;
            List<Component> lore = new ArrayList<>();
            lore.add(Text.i("&7Прогресс: &f" + cur + "&7/&f" + o.amount));
            lore.add(Text.i(bar((double) cur / o.amount)));
            if (st == QuestManager.Status.AVAILABLE) lore.add(Text.i("&8Начните квест, чтобы выполнять"));
            if (active && !done && o.type == ObjType.DELIVER) lore.add(Text.i("&eНажмите — сдать предметы"));
            if (done) lore.add(Text.i("&a✔ Выполнено"));
            inv.setItem(18 + cols[i], item(o.icon, (done ? "&a✔ " : "&f") + o.text, lore, done));
        }

        List<ItemStack> rewards = rewardIcons(q, d);
        int rn = Math.min(7, rewards.size());
        int[] rcols = Layout.cols(rn);
        for (int i = 0; i < rn; i++) inv.setItem(27 + rcols[i], rewards.get(i));

        inv.setItem(backSlot(inv), backItem());
        switch (st) {
            case LOCKED -> inv.setItem(Q_ACTION, item(Material.BARRIER, "&c&lЗАБЛОКИРОВАНО",
                    Text.lore("&7Сначала выполните предыдущий квест"), false));
            case ACTIVE, AVAILABLE -> {
                inv.setItem(Q_ACTION, item(Material.ENDER_EYE, "&e&lВЫПОЛНЯЕТСЯ АВТОМАТИЧЕСКИ",
                        Text.lore("&7Просто играйте — прогресс считается сам", "&7Когда всё будет готово, придёт сообщение"), false));
                boolean tr = d.tracked.equals(q.id);
                inv.setItem(Q_TRACK, item(Material.COMPASS, "&b&lНА ПОЛОСКЕ: " + (tr ? "&aДА" : "&cНЕТ"),
                        Text.lore("&7Показывать этот квест вверху экрана", "&aНажмите, чтобы переключить"), tr));
            }
            case COMPLETE -> inv.setItem(Q_ACTION, item(Material.EMERALD_BLOCK, "&a&l★ ЗАБРАТЬ НАГРАДУ",
                    Text.lore("&7Нажмите, чтобы получить"), true));
            case DONE -> inv.setItem(Q_ACTION, item(Material.DIAMOND, "&a&lВЫПОЛНЕНО", Text.lore("&7Награда получена"), false));
        }
    }

    // ====================== ежедневные ======================

    public void openDaily(Player p) {
        qm.ensureDaily(p);
        QuestMenu h = new QuestMenu(QuestMenu.Type.DAILY, "");
        Inventory inv = Bukkit.createInventory(h, 45, Text.title("Ежедневные"));
        h.inv = inv;
        fill(inv, BG_DAILY);
        QuestManager.PlayerData d = qm.data(p);
        int streak = qm.effectiveStreak(d);
        inv.setItem(4, item(Material.CLOCK, "&a&lЕЖЕДНЕВНЫЕ ЗАДАНИЯ", Text.lore(
                "&7Новые задания каждый день",
                "&7Серия дней: &f" + streak,
                "&7Бонус серии: &a+" + Math.round(qm.streakBonus(d) * 100) + "% &7к наградам",
                "&7Награда выдаётся сразу"), true));

        int n = d.dailies.size();
        int[] cols = Layout.cols(n);
        for (int i = 0; i < n; i++) {
            QuestManager.DailyState ds = d.dailies.get(i);
            QuestManager.DailyDef dd = qm.dailyDef(ds.id);
            if (dd == null) continue;
            Objective o = dd.obj();
            long cur = Math.min(ds.progress, o.amount);
            List<Component> lore = new ArrayList<>();
            lore.add(Text.i("&7Прогресс: &f" + cur + "&7/&f" + o.amount));
            lore.add(Text.i(bar((double) cur / o.amount)));
            lore.add(Text.i("&7Награда: &6" + money(Math.round(qm.money(dd.money(), d) * (1.0 + qm.streakBonus(d))))));
            if (ds.done) lore.add(Text.i("&a✔ Выполнено"));
            inv.setItem(18 + cols[i], item(o.icon, (ds.done ? "&a✔ " : "&f") + o.text, lore, ds.done));
        }
        inv.setItem(40, item(Material.GOLD_BLOCK, "&6&lБОНУС ЗА ВСЕ", Text.lore(
                "&7Выполните все задания за день:",
                "&6+" + money(qm.money(plugin.getConfig().getDouble("daily.all-bonus", 8000), d)),
                "&7и увеличьте серию дней",
                d.dailyBonus ? "&a✔ Бонус получен" : "&8Ещё не получен"), d.dailyBonus));
        inv.setItem(backSlot(inv), backItem());
        p.openInventory(inv);
    }

    // ====================== профиль ======================

    public void openProfile(Player p) {
        QuestMenu h = new QuestMenu(QuestMenu.Type.PROFILE, "");
        Inventory inv = Bukkit.createInventory(h, 36, Text.title("Профиль"));
        h.inv = inv;
        fill(inv, BG_PROFILE);
        QuestManager.PlayerData d = qm.data(p);
        List<QuestManager.Rank> ranks = qm.ranks();
        int ri = qm.rankIndex(d);

        List<Component> rl = new ArrayList<>();
        rl.add(Text.i("&7Очки ранга: &f" + d.rankXp));
        rl.add(Text.i("&7Бонус к монетам: &a+" + Math.round(qm.rankBonus(d) * 100) + "%"));
        rl.add(Text.i(""));
        for (int i = 0; i < ranks.size(); i++) {
            QuestManager.Rank r = ranks.get(i);
            String mark = i <= ri ? "&a✔ " : "&8✘ ";
            rl.add(Text.i(mark + (i == ri ? "&d&l" : "&7") + r.name() + " &8(" + r.xp() + ")"));
        }
        inv.setItem(13, head(p, "&d&lРАНГ: " + ranks.get(ri).name(), rl));

        String next;
        double ratio;
        if (ri + 1 < ranks.size()) {
            int from = ranks.get(ri).xp();
            int to = ranks.get(ri + 1).xp();
            ratio = (double) (d.rankXp - from) / Math.max(1, to - from);
            next = "&7До ранга &d" + ranks.get(ri + 1).name() + "&7: &f" + (to - d.rankXp) + " очков";
        } else {
            ratio = 1;
            next = "&aМаксимальный ранг!";
        }
        inv.setItem(15, item(Material.EXPERIENCE_BOTTLE, "&e&lПРОГРЕСС РАНГА", Text.lore(next, bar(ratio)), false));
        inv.setItem(11, item(Material.GOLD_BLOCK, "&6&lСТАТИСТИКА", Text.lore(
                "&7Квестов выполнено: &f" + d.claimed,
                "&7Заработано на квестах: &6" + money(d.earned),
                "&7Серия ежедневных: &f" + qm.effectiveStreak(d)), false));
        inv.setItem(backSlot(inv), backItem());
        p.openInventory(inv);
    }

    // ====================== топ ======================

    public void openTop(Player p) {
        QuestMenu h = new QuestMenu(QuestMenu.Type.TOP, "");
        Inventory inv = Bukkit.createInventory(h, 45, Text.title("Топ игроков"));
        h.inv = inv;
        fill(inv, BG_TOP);
        List<QuestManager.TopEntry> top = qm.top(10);
        int[] slots = Layout.centered(top.size());
        List<QuestManager.Rank> ranks = qm.ranks();
        for (int i = 0; i < top.size(); i++) {
            QuestManager.TopEntry t = top.get(i);
            int ri = 0;
            for (int k = 0; k < ranks.size(); k++) if (t.xp() >= ranks.get(k).xp()) ri = k;
            Material m = i == 0 ? Material.GOLD_BLOCK : i == 1 ? Material.IRON_BLOCK : i == 2 ? Material.COPPER_BLOCK : Material.PAPER;
            boolean me = t.name().equals(p.getName());
            inv.setItem(slots[i], item(m, (me ? "&d" : "&e") + "&l#" + (i + 1) + " &f" + t.name(), Text.lore(
                    "&7Ранг: &d" + ranks.get(ri).name(),
                    "&7Очки: &f" + t.xp(),
                    "&7Квестов: &f" + t.claimed()), me));
        }
        if (top.isEmpty()) inv.setItem(22, item(Material.BARRIER, "&7Пока никого нет", null, false));
        inv.setItem(backSlot(inv), backItem());
        p.openInventory(inv);
    }

    // ====================== клики ======================

    public void handle(Player p, QuestMenu m, int slot) {
        switch (m.type) {
            case HUB -> {
                if (slot == H_DAILY) openDaily(p);
                else if (slot == H_PROFILE) openProfile(p);
                else if (slot == H_TOP) openTop(p);
                else if (slot == H_CLOSE) p.closeInventory();
                else {
                    List<QuestManager.Category> cats = new ArrayList<>(qm.categories());
                    int[] slots = Layout.centered(cats.size());
                    for (int i = 0; i < slots.length; i++) {
                        if (slots[i] == slot) {
                            openCategory(p, cats.get(i).id());
                            return;
                        }
                    }
                }
            }
            case CATEGORY -> {
                if (slot == backSlot(m.inv)) {
                    openHub(p);
                    return;
                }
                List<QuestDef> list = qm.inCategory(m.key);
                int[] slots = Layout.centered(list.size());
                for (int i = 0; i < slots.length; i++) {
                    if (slots[i] == slot) {
                        openQuest(p, list.get(i));
                        return;
                    }
                }
            }
            case QUEST -> questClick(p, m, slot);
            case DAILY, PROFILE, TOP -> {
                if (slot == backSlot(m.inv)) openHub(p);
            }
        }
    }

    private void questClick(Player p, QuestMenu m, int slot) {
        QuestDef q = qm.def(m.key);
        if (q == null) {
            p.closeInventory();
            return;
        }
        if (slot == backSlot(m.inv)) {
            openCategory(p, q.category);
            return;
        }
        QuestManager.Status st = qm.status(p, q);
        if (slot == Q_ACTION) {
            if (st == QuestManager.Status.COMPLETE) qm.claim(p, q);
            renderQuest(m.inv, p, q);
        } else if (slot == Q_TRACK && st == QuestManager.Status.ACTIVE) {
            qm.track(p, q);
            renderQuest(m.inv, p, q);
        } else if (st == QuestManager.Status.ACTIVE) {
            int n = Math.min(7, q.objectives.size());
            int[] cols = Layout.cols(n);
            for (int i = 0; i < n; i++) {
                if (18 + cols[i] == slot && q.objectives.get(i).type == ObjType.DELIVER) {
                    qm.deliver(p, q, i);
                    renderQuest(m.inv, p, q);
                    return;
                }
            }
        }
    }
}
