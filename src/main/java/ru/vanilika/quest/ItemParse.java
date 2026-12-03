package ru.vanilika.quest;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Locale;

/** МАТЕРИАЛ:КОЛИЧЕСТВО[:зачарование=уровень;зачарование=уровень[:Название]] */
public final class ItemParse {

    private ItemParse() {
    }

    public static ItemStack parse(String s) {
        try {
            String[] p = s.split(":", 4);
            Material m = Material.matchMaterial(p[0].trim());
            if (m == null || !m.isItem() || m.isAir()) return null;
            int amount = p.length > 1 ? Integer.parseInt(p[1].trim()) : 1;
            ItemStack it = new ItemStack(m, Math.max(1, amount));
            ItemMeta meta = it.getItemMeta();
            if (p.length > 2 && !p[2].isBlank()) {
                for (String e : p[2].split(";")) {
                    String[] kv = e.split("=");
                    if (kv.length < 2) continue;
                    Enchantment en = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(kv[0].trim().toLowerCase(Locale.ROOT)));
                    if (en != null) meta.addEnchant(en, Integer.parseInt(kv[1].trim()), true);
                }
            }
            if (p.length > 3 && !p[3].isBlank()) meta.displayName(Text.i(p[3]));
            it.setItemMeta(meta);
            return it;
        } catch (Exception e) {
            return null;
        }
    }
}
