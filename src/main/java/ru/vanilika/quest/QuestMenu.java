package ru.vanilika.quest;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public class QuestMenu implements InventoryHolder {

    public enum Type {HUB, CATEGORY, QUEST, DAILY, PROFILE, TOP}

    public final Type type;
    /** id категории или квеста */
    public final String key;
    public Inventory inv;

    public QuestMenu(Type type, String key) {
        this.type = type;
        this.key = key;
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
