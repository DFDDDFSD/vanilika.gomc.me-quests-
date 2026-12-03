package ru.vanilika.quest;

import org.bukkit.Material;

import java.util.HashSet;
import java.util.Set;

public class Objective {

    public ObjType type = ObjType.BREAK;
    /** Названия материалов/мобов в верхнем регистре или ANY */
    public final Set<String> targets = new HashSet<>();
    public long amount = 1;
    public String text = "";
    public Material icon = Material.PAPER;

    public boolean matches(Set<String> names) {
        if (targets.contains("ANY")) return true;
        for (String n : names) if (targets.contains(n)) return true;
        return false;
    }
}
