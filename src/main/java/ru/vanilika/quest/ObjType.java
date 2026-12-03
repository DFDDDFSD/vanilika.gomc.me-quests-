package ru.vanilika.quest;

import org.bukkit.Material;

/** Типы целей квестов */
public enum ObjType {
    BREAK("Добыть", Material.IRON_PICKAXE),
    KILL("Убить", Material.IRON_SWORD),
    CRAFT("Создать", Material.CRAFTING_TABLE),
    SMELT("Переплавить", Material.FURNACE),
    FISH("Выловить", Material.FISHING_ROD),
    DELIVER("Сдать", Material.CHEST),
    BIOME("Посетить биомы", Material.MAP),
    WALK("Пройти", Material.LEATHER_BOOTS),
    BREED("Развести", Material.WHEAT),
    TRADE("Обменяться", Material.EMERALD),
    ENCHANT("Зачаровать", Material.ENCHANTING_TABLE),
    TAME("Приручить", Material.BONE),
    PLAYTIME("Наиграть", Material.CLOCK),
    COMPLETE_QUESTS("Выполнить квесты", Material.NETHER_STAR);

    public final String verb;
    public final Material icon;

    ObjType(String verb, Material icon) {
        this.verb = verb;
        this.icon = icon;
    }
}
