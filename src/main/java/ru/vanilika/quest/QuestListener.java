package ru.vanilika.quest;

import io.papermc.paper.event.player.PlayerTradeEvent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Item;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTameEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** События, по которым растёт прогресс квестов */
public class QuestListener implements Listener {

    private static final Set<Material> CROPS = Set.of(Material.WHEAT, Material.CARROTS, Material.POTATOES,
            Material.BEETROOTS, Material.NETHER_WART);

    private final VanilikaQuest plugin;
    private final QuestManager qm;

    /** Блоки, поставленные игроками: их разрушение не засчитывается (защита от накрутки) */
    private final Map<Long, Boolean> placed = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Boolean> eldest) {
            return size() > 30000;
        }
    };
    private final Map<UUID, Double> walk = new HashMap<>();
    private final Map<UUID, Integer> biomeGrid = new HashMap<>();

    public QuestListener(VanilikaQuest plugin) {
        this.plugin = plugin;
        this.qm = plugin.quests();
    }

    private long key(Block b) {
        long pos = ((long) (b.getX() & 0x3FFFFFF) << 38) | ((long) (b.getZ() & 0x3FFFFFF) << 12) | ((b.getY() + 2048) & 0xFFFL);
        return pos ^ ((long) b.getWorld().getUID().hashCode() << 48);
    }

    // ---------- блоки ----------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        placed.put(key(e.getBlockPlaced()), Boolean.TRUE);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE) return;
        Block b = e.getBlock();
        if (placed.remove(key(b)) != null) return;
        Material m = b.getType();
        if (CROPS.contains(m) && b.getBlockData() instanceof Ageable a && a.getAge() < a.getMaximumAge()) return;
        qm.add(p, ObjType.BREAK, Set.of(m.name()), 1);
    }

    // ---------- мобы и животные ----------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer == null || e.getEntity() instanceof Player) return;
        Set<String> names = new HashSet<>();
        names.add(e.getEntityType().getKey().getKey().toUpperCase(Locale.ROOT));
        if (e.getEntity() instanceof Monster) names.add("HOSTILE");
        qm.add(killer, ObjType.KILL, names, 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent e) {
        if (e.getBreeder() instanceof Player p) {
            qm.add(p, ObjType.BREED, Set.of(e.getEntityType().getKey().getKey().toUpperCase(Locale.ROOT)), 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTame(EntityTameEvent e) {
        if (e.getOwner() instanceof Player p) {
            qm.add(p, ObjType.TAME, Set.of(e.getEntityType().getKey().getKey().toUpperCase(Locale.ROOT)), 1);
        }
    }

    // ---------- крафт, печи, зачарование, торговля, рыбалка ----------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        ItemStack result = e.getRecipe().getResult();
        if (result.getType().isAir()) return;
        int crafts = 1;
        if (e.isShiftClick()) {
            crafts = Integer.MAX_VALUE;
            for (ItemStack it : e.getInventory().getMatrix()) {
                if (it != null && !it.getType().isAir()) crafts = Math.min(crafts, it.getAmount());
            }
            if (crafts == Integer.MAX_VALUE) crafts = 1;
        }
        qm.add(p, ObjType.CRAFT, Set.of(result.getType().name()), (long) crafts * result.getAmount());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSmelt(FurnaceExtractEvent e) {
        qm.add(e.getPlayer(), ObjType.SMELT, Set.of(e.getItemType().name()), e.getItemAmount());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent e) {
        qm.add(e.getEnchanter(), ObjType.ENCHANT, Set.of("ANY"), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent e) {
        qm.add(e.getPlayer(), ObjType.TRADE, Set.of("ANY"), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        if (e.getState() != PlayerFishEvent.State.CAUGHT_FISH) return;
        if (e.getCaught() instanceof Item item) {
            qm.add(e.getPlayer(), ObjType.FISH, Set.of(item.getItemStack().getType().name()), 1);
        }
    }

    // ---------- ходьба и биомы ----------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null || from.getWorld() != to.getWorld()) return;
        if (from.getBlockX() == to.getBlockX() && from.getBlockZ() == to.getBlockZ()) return;
        Player p = e.getPlayer();
        if (p.isInsideVehicle()) return;

        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > 8) return;
        UUID id = p.getUniqueId();
        double acc = walk.merge(id, dist, Double::sum);
        if (acc >= 1) {
            long whole = (long) acc;
            walk.put(id, acc - whole);
            qm.add(p, ObjType.WALK, Set.of("ANY"), whole);
        }

        int grid = ((to.getBlockX() >> 3) * 73856093) ^ ((to.getBlockZ() >> 3) * 19349663);
        Integer last = biomeGrid.get(id);
        if (last == null || last != grid) {
            biomeGrid.put(id, grid);
            if (qm.hasActive(p, ObjType.BIOME)) {
                qm.addBiome(p, to.getBlock().getBiome().getKey().toString());
            }
        }
    }

    // ---------- вход и выход ----------

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        qm.ensureDaily(p);
        qm.sync(p, false);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            plugin.msg(p, "&d✦ Задания выполняются автоматически — просто играйте! Прогресс и награды: &e/quests");
            qm.updateTracker(p);
        }, 60L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        qm.hideTracker(p);
        walk.remove(p.getUniqueId());
        biomeGrid.remove(p.getUniqueId());
        qm.save();
    }
}
