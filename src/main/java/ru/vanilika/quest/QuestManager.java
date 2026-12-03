package ru.vanilika.quest;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.*;

/** Квесты: определения, прогресс игроков, награды, ранги, ежедневные задания, трекер */
public class QuestManager {

    public enum Status {LOCKED, AVAILABLE, ACTIVE, COMPLETE, DONE}

    public static class Progress {
        public boolean started, completed, claimed;
        public long[] prog = new long[0];
        public final Set<String> biomes = new HashSet<>();
    }

    public static class DailyState {
        public String id;
        public long progress;
        public boolean done;
    }

    public static class PlayerData {
        public String name = "";
        public int rankXp;
        public int claimed;
        public double earned;
        public String tracked = "";
        public int streak;
        public long lastAllDone = -1;
        public long dailyDay = -1;
        public boolean dailyBonus;
        public final Map<String, Progress> quests = new LinkedHashMap<>();
        public final List<DailyState> dailies = new ArrayList<>();
    }

    public record Rank(int xp, String name) {
    }

    public record DailyDef(String id, Objective obj, double money) {
    }

    public record Category(String id, String name, Material icon) {
    }

    private final VanilikaQuest plugin;
    private final Map<String, QuestDef> quests = new LinkedHashMap<>();
    private final Map<String, Category> categories = new LinkedHashMap<>();
    private final List<DailyDef> dailyPool = new ArrayList<>();
    private final List<Rank> ranks = new ArrayList<>();
    private final Map<UUID, PlayerData> players = new HashMap<>();
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private boolean dirty = false;

    public QuestManager(VanilikaQuest plugin) {
        this.plugin = plugin;
    }

    // ====================== загрузка ======================

    public void load() {
        quests.clear();
        categories.clear();
        dailyPool.clear();
        ranks.clear();

        File f = new File(plugin.getDataFolder(), "quests.yml");
        if (!f.exists()) plugin.saveResource("quests.yml", false);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        double mult = Math.max(0.05, plugin.getConfig().getDouble("difficulty-multiplier", 1.0));

        ConfigurationSection cats = y.getConfigurationSection("categories");
        if (cats != null) {
            for (String id : cats.getKeys(false)) {
                ConfigurationSection c = cats.getConfigurationSection(id);
                if (c == null) continue;
                Material icon = Material.matchMaterial(c.getString("icon", "BOOK"));
                categories.put(id, new Category(id, c.getString("name", id), icon == null ? Material.BOOK : icon));
            }
        }

        ConfigurationSection qs = y.getConfigurationSection("quests");
        if (qs != null) {
            for (String id : qs.getKeys(false)) {
                ConfigurationSection c = qs.getConfigurationSection(id);
                if (c == null) continue;
                try {
                    QuestDef q = new QuestDef();
                    q.id = id;
                    q.name = c.getString("name", id);
                    q.category = c.getString("category", "");
                    Material icon = Material.matchMaterial(c.getString("icon", "BOOK"));
                    q.icon = icon == null ? Material.BOOK : icon;
                    q.minutes = c.getInt("minutes", 60);
                    q.rankXp = c.getInt("rank-xp", 50);
                    q.requires = c.getString("requires", "");
                    q.description.addAll(c.getStringList("description"));
                    for (Map<?, ?> m : c.getMapList("objectives")) {
                        Objective o = parseObjective(m, mult);
                        if (o != null) q.objectives.add(o);
                    }
                    ConfigurationSection r = c.getConfigurationSection("rewards");
                    if (r != null) {
                        q.rewards.money = r.getDouble("money", 0);
                        q.rewards.levels = r.getInt("xp-levels", 0);
                        for (String s : r.getStringList("items")) {
                            ItemStack it = ItemParse.parse(s);
                            if (it != null) q.rewards.items.add(it);
                            else plugin.getLogger().warning("Неверный предмет в награде " + id + ": " + s);
                        }
                        q.rewards.commands.addAll(r.getStringList("commands"));
                    }
                    if (!q.objectives.isEmpty()) quests.put(id, q);
                } catch (Exception e) {
                    plugin.getLogger().warning("Не удалось загрузить квест " + id + ": " + e.getMessage());
                }
            }
        }

        for (Map<?, ?> m : y.getMapList("daily-pool")) {
            Objective o = parseObjective(m, 1.0);
            Object id = m.get("id");
            Object money = m.get("money");
            if (o != null && id != null) {
                dailyPool.add(new DailyDef(String.valueOf(id), o, money instanceof Number n ? n.doubleValue() : 3000));
            }
        }

        for (String s : plugin.getConfig().getStringList("ranks.list")) {
            try {
                String[] p = s.split(":", 2);
                ranks.add(new Rank(Integer.parseInt(p[0].trim()), p[1].trim()));
            } catch (Exception ignored) {
            }
        }
        if (ranks.isEmpty()) ranks.add(new Rank(0, "Новичок"));
        ranks.sort(Comparator.comparingInt(Rank::xp));

        loadPlayers();
    }

    private Objective parseObjective(Map<?, ?> m, double mult) {
        try {
            Objective o = new Objective();
            o.type = ObjType.valueOf(String.valueOf(m.get("type")).toUpperCase(Locale.ROOT));
            for (String t : String.valueOf(m.get("target")).split(",")) {
                if (!t.isBlank()) o.targets.add(t.trim().toUpperCase(Locale.ROOT));
            }
            if (o.targets.isEmpty()) o.targets.add("ANY");
            long amount = ((Number) m.get("amount")).longValue();
            o.amount = Math.max(1, Math.round(amount * mult));
            Object text = m.get("text");
            o.text = text == null ? o.type.verb : String.valueOf(text);
            o.icon = o.type.icon;
            for (String t : o.targets) {
                Material mat = Material.matchMaterial(t);
                if (mat != null && mat.isItem() && !mat.isAir()) {
                    o.icon = mat;
                    break;
                }
                Material egg = Material.matchMaterial(t + "_SPAWN_EGG");
                if (egg != null) {
                    o.icon = egg;
                    break;
                }
            }
            return o;
        } catch (Exception e) {
            plugin.getLogger().warning("Неверная цель в quests.yml: " + m);
            return null;
        }
    }

    // ====================== доступ к определениям ======================

    public Collection<Category> categories() {
        return categories.values();
    }

    public Category category(String id) {
        return categories.get(id);
    }

    public QuestDef def(String id) {
        return quests.get(id);
    }

    public Collection<QuestDef> inCategoryAll() {
        return quests.values();
    }

    public List<QuestDef> inCategory(String cat) {
        List<QuestDef> out = new ArrayList<>();
        for (QuestDef q : quests.values()) if (q.category.equals(cat)) out.add(q);
        return out;
    }

    public DailyDef dailyDef(String id) {
        for (DailyDef d : dailyPool) if (d.id().equals(id)) return d;
        return null;
    }

    // ====================== данные игроков ======================

    public PlayerData data(Player p) {
        PlayerData d = players.computeIfAbsent(p.getUniqueId(), k -> new PlayerData());
        d.name = p.getName();
        return d;
    }

    public Progress progress(Player p, QuestDef q) {
        Progress pr = data(p).quests.computeIfAbsent(q.id, k -> new Progress());
        if (pr.prog.length != q.objectives.size()) pr.prog = Arrays.copyOf(pr.prog, q.objectives.size());
        return pr;
    }

    private void loadPlayers() {
        players.clear();
        File f = new File(plugin.getDataFolder(), "players.yml");
        if (!f.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        ConfigurationSection root = y.getConfigurationSection("players");
        if (root == null) return;
        for (String k : root.getKeys(false)) {
            try {
                ConfigurationSection c = root.getConfigurationSection(k);
                if (c == null) continue;
                PlayerData d = new PlayerData();
                d.name = c.getString("name", "");
                d.rankXp = c.getInt("rank-xp");
                d.claimed = c.getInt("claimed");
                d.earned = c.getDouble("earned");
                d.tracked = c.getString("tracked", "");
                d.streak = c.getInt("streak");
                d.lastAllDone = c.getLong("last-all-done", -1);
                d.dailyDay = c.getLong("daily-day", -1);
                d.dailyBonus = c.getBoolean("daily-bonus");
                for (Map<?, ?> m : c.getMapList("dailies")) {
                    DailyState ds = new DailyState();
                    ds.id = String.valueOf(m.get("id"));
                    Object pg = m.get("progress");
                    ds.progress = pg instanceof Number n ? n.longValue() : 0;
                    ds.done = m.get("done") instanceof Boolean b && b;
                    d.dailies.add(ds);
                }
                ConfigurationSection qs = c.getConfigurationSection("quests");
                if (qs != null) {
                    for (String qid : qs.getKeys(false)) {
                        ConfigurationSection qc = qs.getConfigurationSection(qid);
                        if (qc == null) continue;
                        Progress pr = new Progress();
                        pr.started = qc.getBoolean("started");
                        pr.completed = qc.getBoolean("completed");
                        pr.claimed = qc.getBoolean("claimed");
                        List<Long> pl = qc.getLongList("progress");
                        pr.prog = new long[pl.size()];
                        for (int i = 0; i < pl.size(); i++) pr.prog[i] = pl.get(i);
                        pr.biomes.addAll(qc.getStringList("biomes"));
                        d.quests.put(qid, pr);
                    }
                }
                players.put(UUID.fromString(k), d);
            } catch (Exception e) {
                plugin.getLogger().warning("Не удалось загрузить данные игрока " + k);
            }
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, PlayerData> e : players.entrySet()) {
            String p = "players." + e.getKey() + ".";
            PlayerData d = e.getValue();
            y.set(p + "name", d.name);
            y.set(p + "rank-xp", d.rankXp);
            y.set(p + "claimed", d.claimed);
            y.set(p + "earned", d.earned);
            y.set(p + "tracked", d.tracked);
            y.set(p + "streak", d.streak);
            y.set(p + "last-all-done", d.lastAllDone);
            y.set(p + "daily-day", d.dailyDay);
            y.set(p + "daily-bonus", d.dailyBonus);
            List<Map<String, Object>> dl = new ArrayList<>();
            for (DailyState ds : d.dailies) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", ds.id);
                m.put("progress", ds.progress);
                m.put("done", ds.done);
                dl.add(m);
            }
            y.set(p + "dailies", dl);
            for (Map.Entry<String, Progress> qe : d.quests.entrySet()) {
                Progress pr = qe.getValue();
                if (!pr.started && !pr.completed && !pr.claimed) continue;
                String qp = p + "quests." + qe.getKey() + ".";
                y.set(qp + "started", pr.started);
                y.set(qp + "completed", pr.completed);
                y.set(qp + "claimed", pr.claimed);
                List<Long> pl = new ArrayList<>();
                for (long v : pr.prog) pl.add(v);
                y.set(qp + "progress", pl);
                y.set(qp + "biomes", new ArrayList<>(pr.biomes));
            }
        }
        try {
            y.save(new File(plugin.getDataFolder(), "players.yml"));
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Не удалось сохранить players.yml: " + ex.getMessage());
        }
    }

    public void saveIfDirty() {
        if (dirty) save();
    }

    // ====================== статус и прогресс ======================

    public Status status(Player p, QuestDef q) {
        PlayerData d = data(p);
        if (!q.requires.isEmpty()) {
            Progress req = d.quests.get(q.requires);
            if (req == null || !req.claimed) return Status.LOCKED;
        }
        Progress pr = d.quests.get(q.id);
        if (pr == null || !pr.started) return Status.ACTIVE;   // открытые квесты выполняются автоматически
        if (pr.claimed) return Status.DONE;
        if (pr.completed) return Status.COMPLETE;
        return Status.ACTIVE;
    }

    public double ratio(QuestDef q, Progress pr) {
        if (q.objectives.isEmpty()) return 0;
        double sum = 0;
        for (int i = 0; i < q.objectives.size() && i < pr.prog.length; i++) {
            sum += Math.min(1.0, (double) pr.prog[i] / q.objectives.get(i).amount);
        }
        return sum / q.objectives.size();
    }

    private boolean allDone(QuestDef q, Progress pr) {
        for (int i = 0; i < q.objectives.size(); i++) {
            if (pr.prog[i] < q.objectives.get(i).amount) return false;
        }
        return true;
    }

    public int activeCount(Player p) {
        int n = 0;
        for (Progress pr : data(p).quests.values()) if (pr.started && !pr.completed) n++;
        return n;
    }

    // ====================== действия игрока ======================

    /**
     * Автозапуск: все открытые квесты начинаются сами, ничего нажимать не нужно.
     * announce — сообщить о новых открывшихся квестах.
     */
    public void sync(Player p, boolean announce) {
        PlayerData d = data(p);
        for (QuestDef q : quests.values()) {
            Progress pr = d.quests.get(q.id);
            if (pr != null && (pr.started || pr.claimed || pr.completed)) continue;
            if (!q.requires.isEmpty()) {
                Progress req = d.quests.get(q.requires);
                if (req == null || !req.claimed) continue;
            }
            if (pr == null) {
                pr = new Progress();
                d.quests.put(q.id, pr);
            }
            pr.started = true;
            pr.prog = new long[q.objectives.size()];
            dirty = true;
            if (announce) {
                p.sendMessage(Text.c(VanilikaQuest.PREFIX + "&d✦ Открыт новый квест: ").append(Text.c(q.name))
                        .append(Text.c(" &7— выполняется автоматически")));
                p.playSound(p.getLocation(), "minecraft:block.note_block.chime", 1f, 1.5f);
            }
        }
    }

    public void track(Player p, QuestDef q) {
        PlayerData d = data(p);
        if (d.tracked.equals(q.id)) {
            d.tracked = "-";
            plugin.msg(p, "&7Полоска-трекер выключена.");
        } else {
            d.tracked = q.id;
            plugin.msg(p, "&aНа полоске отображается: &r" + q.name);
        }
        dirty = true;
        updateTracker(p);
    }

    /** Сдача предметов для цели DELIVER */
    public void deliver(Player p, QuestDef q, int idx) {
        Progress pr = progress(p, q);
        if (!pr.started || pr.completed) return;
        Objective o = q.objectives.get(idx);
        if (o.type != ObjType.DELIVER) return;
        long need = o.amount - pr.prog[idx];
        if (need <= 0) return;
        ItemStack[] contents = p.getInventory().getStorageContents();
        long taken = 0;
        for (int i = 0; i < contents.length && taken < need; i++) {
            ItemStack st = contents[i];
            if (st == null || st.hasItemMeta()) continue;
            if (!o.targets.contains("ANY") && !o.targets.contains(st.getType().name())) continue;
            int take = (int) Math.min(st.getAmount(), need - taken);
            taken += take;
            if (take == st.getAmount()) contents[i] = null;
            else st.setAmount(st.getAmount() - take);
        }
        if (taken == 0) {
            plugin.msg(p, "&cУ вас нет нужных предметов (предметы с названием или чарами не принимаются).");
            return;
        }
        p.getInventory().setStorageContents(contents);
        plugin.msg(p, "&aСдано: &f" + taken);
        bump(p, q, pr, idx, taken);
        updateTracker(p);
    }

    // ====================== прогресс ======================

    private void bump(Player p, QuestDef q, Progress pr, int i, long amount) {
        Objective o = q.objectives.get(i);
        if (pr.prog[i] >= o.amount) return;
        pr.prog[i] = Math.min(o.amount, pr.prog[i] + amount);
        dirty = true;
        if (pr.prog[i] >= o.amount) {
            plugin.msg(p, "&a✔ Цель выполнена: &f" + o.text);
            p.playSound(p.getLocation(), "minecraft:entity.experience_orb.pickup", 1f, 1.2f);
            if (allDone(q, pr)) complete(p, q, pr);
        }
    }

    private void complete(Player p, QuestDef q, Progress pr) {
        pr.completed = true;
        dirty = true;
        String line = "&8&m                                          ";
        p.sendMessage(Text.c(line));
        p.sendMessage(Text.c("   &6&l★ КВЕСТ ВЫПОЛНЕН ★"));
        p.sendMessage(Component.text("   ").append(Text.c(q.name)));
        if (plugin.getConfig().getBoolean("auto-claim", false)) {
            p.sendMessage(Text.c("   &7Награда выдана автоматически."));
        } else {
            Component btn = Text.c("&a&l[ЗАБРАТЬ В /quests]")
                    .clickEvent(ClickEvent.runCommand("/quests"))
                    .hoverEvent(HoverEvent.showText(Text.c("&7Нажмите, чтобы открыть меню заданий")));
            p.sendMessage(Text.c("   &7Вы выполнили квест! ").append(btn));
        }
        p.sendMessage(Text.c(line));
        p.sendActionBar(Text.c("&6★ Квест выполнен! &7Откройте &e/quests"));
        p.playSound(p.getLocation(), "minecraft:ui.toast.challenge_complete", 1f, 1f);
        celebrate(p);
        updateTracker(p);
        if (plugin.getConfig().getBoolean("auto-claim", false)) claim(p, q);
    }

    public void celebrate(Player p) {
        Firework fw = p.getWorld().spawn(p.getLocation().add(0, 1, 0), Firework.class);
        FireworkMeta m = fw.getFireworkMeta();
        m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE)
                .withColor(Color.FUCHSIA, Color.PURPLE).withFade(Color.WHITE).flicker(true).trail(true).build());
        fw.setFireworkMeta(m);
        fw.detonate();
    }

    /** Основная точка: игрок что-то сделал */
    public void add(Player p, ObjType type, Set<String> names, long amount) {
        if (amount <= 0) return;
        ensureDaily(p);
        sync(p, false);
        PlayerData d = data(p);
        boolean touched = false;

        for (Map.Entry<String, Progress> e : d.quests.entrySet()) {
            Progress pr = e.getValue();
            if (!pr.started || pr.completed) continue;
            QuestDef q = quests.get(e.getKey());
            if (q == null) continue;
            if (pr.prog.length != q.objectives.size()) pr.prog = Arrays.copyOf(pr.prog, q.objectives.size());
            for (int i = 0; i < q.objectives.size(); i++) {
                Objective o = q.objectives.get(i);
                if (o.type != type || !o.matches(names) || pr.prog[i] >= o.amount) continue;
                bump(p, q, pr, i, amount);
                touched = true;
            }
        }

        for (DailyState ds : d.dailies) {
            if (ds.done) continue;
            DailyDef dd = dailyDef(ds.id);
            if (dd == null || dd.obj().type != type || !dd.obj().matches(names)) continue;
            ds.progress += amount;
            dirty = true;
            if (ds.progress >= dd.obj().amount) {
                ds.progress = dd.obj().amount;
                ds.done = true;
                dailyDone(p, d, dd);
            }
        }
        if (touched) updateTracker(p);
    }

    public void addBiome(Player p, String biomeKey) {
        sync(p, false);
        PlayerData d = data(p);
        boolean touched = false;
        for (Map.Entry<String, Progress> e : d.quests.entrySet()) {
            Progress pr = e.getValue();
            if (!pr.started || pr.completed) continue;
            QuestDef q = quests.get(e.getKey());
            if (q == null) continue;
            if (pr.prog.length != q.objectives.size()) pr.prog = Arrays.copyOf(pr.prog, q.objectives.size());
            for (int i = 0; i < q.objectives.size(); i++) {
                Objective o = q.objectives.get(i);
                if (o.type != ObjType.BIOME || pr.prog[i] >= o.amount) continue;
                if (pr.biomes.add(biomeKey)) {
                    long now = Math.min(o.amount, pr.biomes.size());
                    long diff = now - pr.prog[i];
                    if (diff > 0) {
                        plugin.msg(p, "&dНовый биом: &f" + biomeKey.replace("minecraft:", "") + " &7(" + now + "/" + o.amount + ")");
                        bump(p, q, pr, i, diff);
                        touched = true;
                    }
                }
            }
        }
        if (touched) updateTracker(p);
    }

    public boolean hasActive(Player p, ObjType type) {
        sync(p, false);
        for (Map.Entry<String, Progress> e : data(p).quests.entrySet()) {
            Progress pr = e.getValue();
            if (!pr.started || pr.completed) continue;
            QuestDef q = quests.get(e.getKey());
            if (q == null) continue;
            for (Objective o : q.objectives) if (o.type == type) return true;
        }
        return false;
    }

    /** Раз в минуту: время онлайн */
    public void tickMinute() {
        for (Player p : Bukkit.getOnlinePlayers()) add(p, ObjType.PLAYTIME, Set.of("ANY"), 1);
        saveIfDirty();
    }

    // ====================== награды ======================

    public int rankIndex(PlayerData d) {
        int idx = 0;
        for (int i = 0; i < ranks.size(); i++) if (d.rankXp >= ranks.get(i).xp()) idx = i;
        return idx;
    }

    public List<Rank> ranks() {
        return ranks;
    }

    public double rankBonus(PlayerData d) {
        return rankIndex(d) * plugin.getConfig().getDouble("ranks.bonus-per-rank", 0.03);
    }

    public double money(double base, PlayerData d) {
        return Math.round(base * (1.0 + rankBonus(d)) * plugin.getConfig().getDouble("rewards.multiplier", 1.0));
    }

    private void give(Player p, ItemStack it) {
        Map<Integer, ItemStack> rest = p.getInventory().addItem(it);
        for (ItemStack r : rest.values()) p.getWorld().dropItemNaturally(p.getLocation(), r);
    }

    public void claim(Player p, QuestDef q) {
        PlayerData d = data(p);
        Progress pr = progress(p, q);
        if (!pr.completed || pr.claimed) return;

        double money = money(q.rewards.money, d);
        if (money > 0) {
            plugin.economy().depositPlayer(p, money);
            d.earned += money;
        }
        for (ItemStack it : q.rewards.items) give(p, it.clone());
        if (q.rewards.levels > 0) p.giveExpLevels(q.rewards.levels);
        for (String cmd : q.rewards.commands) runCommand(p, cmd);

        pr.claimed = true;
        d.claimed++;
        if (d.tracked.equals(q.id)) d.tracked = "";
        int oldRank = rankIndex(d);
        d.rankXp += q.rankXp;
        dirty = true;

        p.sendMessage(Text.c(VanilikaQuest.PREFIX + "&aНаграда за ").append(Text.c(q.name))
                .append(Text.c(" &aполучена: &6" + plugin.money(money) + "&a и предметы!")));
        p.playSound(p.getLocation(), "minecraft:entity.player.levelup", 1f, 1f);
        rankUpCheck(p, d, oldRank);
        sync(p, true);
        add(p, ObjType.COMPLETE_QUESTS, Set.of("ANY"), 1);
        updateTracker(p);
        save();
    }

    private void runCommand(Player p, String cmd) {
        String c = cmd.startsWith("/") ? cmd.substring(1) : cmd;
        if (c.startsWith("crates ") && Bukkit.getPluginManager().getPlugin("VanilikaCrates") == null) return;
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.replace("%player%", p.getName()));
    }

    private void rankUpCheck(Player p, PlayerData d, int oldRank) {
        int now = rankIndex(d);
        if (now <= oldRank) return;
        String name = ranks.get(now).name();
        plugin.msg(p, "&d★ Новый ранг: &f" + name + "&d! Бонус к наградам: &a+" + Math.round(rankBonus(d) * 100) + "%");
        if (plugin.getConfig().getBoolean("broadcast-rankup", true)) {
            Bukkit.broadcast(Text.c(VanilikaQuest.PREFIX + "&e" + p.getName() + " &7получил ранг &d" + name + "&7!"));
        }
    }

    // ====================== ежедневные ======================

    public long today() {
        return LocalDate.now().toEpochDay();
    }

    public int effectiveStreak(PlayerData d) {
        return d.lastAllDone >= today() - 1 ? d.streak : 0;
    }

    public double streakBonus(PlayerData d) {
        int days = Math.min(effectiveStreak(d), plugin.getConfig().getInt("daily.streak-max-days", 5));
        return days * plugin.getConfig().getDouble("daily.streak-bonus-percent", 10) / 100.0;
    }

    public void ensureDaily(Player p) {
        PlayerData d = data(p);
        long today = today();
        if (d.dailyDay == today && !d.dailies.isEmpty()) return;
        d.dailyDay = today;
        d.dailyBonus = false;
        d.dailies.clear();
        List<DailyDef> pool = new ArrayList<>(dailyPool);
        Collections.shuffle(pool, new Random(today * 31L + p.getUniqueId().hashCode()));
        int count = Math.min(pool.size(), plugin.getConfig().getInt("daily.count", 3));
        for (int i = 0; i < count; i++) {
            DailyState ds = new DailyState();
            ds.id = pool.get(i).id();
            d.dailies.add(ds);
        }
        dirty = true;
    }

    private void dailyDone(Player p, PlayerData d, DailyDef dd) {
        double reward = Math.round(money(dd.money(), d) * (1.0 + streakBonus(d)));
        plugin.economy().depositPlayer(p, reward);
        d.earned += reward;
        d.rankXp += 5;
        plugin.msg(p, "&a✔ Ежедневное выполнено: &f" + dd.obj().text + " &7— &6+" + plugin.money(reward));
        p.playSound(p.getLocation(), "minecraft:entity.experience_orb.pickup", 1f, 1.4f);

        boolean all = true;
        for (DailyState ds : d.dailies) if (!ds.done) all = false;
        if (all && !d.dailyBonus) {
            d.dailyBonus = true;
            d.streak = d.lastAllDone == today() - 1 ? d.streak + 1 : 1;
            d.lastAllDone = today();
            double bonus = Math.round(money(plugin.getConfig().getDouble("daily.all-bonus", 8000), d));
            plugin.economy().depositPlayer(p, bonus);
            d.earned += bonus;
            plugin.msg(p, "&6★ Все ежедневные выполнены! Бонус &6+" + plugin.money(bonus) + "&6, серия дней: &f" + d.streak);
            celebrate(p);
        }
        dirty = true;
    }

    // ====================== трекер ======================

    public void updateTracker(Player p) {
        UUID id = p.getUniqueId();
        BossBar bar = bars.get(id);
        PlayerData d = data(p);
        QuestDef q = d.tracked.isEmpty() || d.tracked.equals("-") ? null : quests.get(d.tracked);
        Progress pr = q == null ? null : d.quests.get(q.id);
        if (!d.tracked.equals("-") && (q == null || pr == null || !pr.started || pr.completed)) {
            // автоматически показываем ближайший незавершённый квест
            q = null;
            pr = null;
            for (QuestDef cand : quests.values()) {
                Progress cp = d.quests.get(cand.id);
                if (cp != null && cp.started && !cp.completed && !cp.claimed) {
                    q = cand;
                    pr = cp;
                    d.tracked = cand.id;
                    break;
                }
            }
        }
        if (!plugin.getConfig().getBoolean("tracker", true) || q == null || pr == null || !pr.started || pr.completed) {
            if (bar != null) {
                p.hideBossBar(bar);
                bars.remove(id);
            }
            return;
        }
        if (pr.prog.length != q.objectives.size()) pr.prog = Arrays.copyOf(pr.prog, q.objectives.size());
        int idx = 0;
        for (int i = 0; i < q.objectives.size(); i++) {
            if (pr.prog[i] < q.objectives.get(i).amount) {
                idx = i;
                break;
            }
        }
        Objective o = q.objectives.get(idx);
        Component name = Text.c("&d✦ ").append(Text.c(q.name)).append(Text.c(" &8| &7" + o.text + ": &f" + pr.prog[idx] + "/" + o.amount));
        float ratio = (float) Math.max(0, Math.min(1, ratio(q, pr)));
        if (bar == null) {
            bar = BossBar.bossBar(name, ratio, BossBar.Color.PURPLE, BossBar.Overlay.NOTCHED_10);
            bars.put(id, bar);
            p.showBossBar(bar);
        } else {
            bar.name(name);
            bar.progress(ratio);
        }
    }

    public void hideTracker(Player p) {
        BossBar bar = bars.remove(p.getUniqueId());
        if (bar != null) p.hideBossBar(bar);
    }

    // ====================== админ и топ ======================

    public void reset(OfflinePlayer op) {
        players.remove(op.getUniqueId());
        dirty = true;
        Player online = op.getPlayer();
        if (online != null) hideTracker(online);
    }

    public record TopEntry(String name, int xp, int claimed) {
    }

    public List<TopEntry> top(int n) {
        List<TopEntry> list = new ArrayList<>();
        for (PlayerData d : players.values()) list.add(new TopEntry(d.name, d.rankXp, d.claimed));
        list.sort((a, b) -> Integer.compare(b.xp(), a.xp()));
        return list.size() > n ? list.subList(0, n) : list;
    }
}
