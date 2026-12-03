package ru.vanilika.quest;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class QuestDef {

    public static class Rewards {
        public double money = 0;
        public int levels = 0;
        public final List<ItemStack> items = new ArrayList<>();
        public final List<String> commands = new ArrayList<>();
    }

    public String id;
    public String name = "";
    public String category = "";
    public Material icon = Material.BOOK;
    public int minutes = 60;
    public int rankXp = 50;
    public String requires = "";
    public final List<String> description = new ArrayList<>();
    public final List<Objective> objectives = new ArrayList<>();
    public final Rewards rewards = new Rewards();
}
