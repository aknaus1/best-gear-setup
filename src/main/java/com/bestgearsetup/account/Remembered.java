package com.bestgearsetup.account;

import com.bestgearsetup.calc.Levels;
import java.util.Arrays;
import java.util.stream.*;
import lombok.Value;
import net.runelite.api.Skill;

/**
 * The account's base combat levels (and Mining, for raid scaling), remembered per RuneScape profile so
 * logged-out searches match the logged-in ones instead of assuming 99s.
 */
@Value
public class Remembered {
    /** RuneScape-profile key. */
    public static final String CONFIG_KEY = "levels";

    /** The remembered skills, in the saved order. */
    public static final Skill[] SKILLS = {Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE, Skill.RANGED, Skill.MAGIC,
        Skill.PRAYER, Skill.HITPOINTS, Skill.SLAYER, Skill.MINING};

    Levels levels;
    int mining;

    /** From one level per entry of {@link #SKILLS}. */
    public static Remembered of(int[] v){
        return new Remembered(new Levels(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7]), v[8]);
    }

    /** Whether every level is loaded; real levels read as 0 until the client has received them. */
    public boolean complete(){ return all().allMatch(level -> level > 0); }

    public String serialize(){ return all().mapToObj(String::valueOf).collect(Collectors.joining(",")); }

    /** Every level, in the saved order. */
    private IntStream all(){
        return IntStream.of(levels.getAttack(), levels.getStrength(), levels.getDefence(), levels.getRanged(),
            levels.getMagic(), levels.getPrayer(), levels.getHitpoints(), levels.getSlayer(), mining);
    }

    /** Parsed profile value, or null when nothing complete was recorded. */
    public static Remembered parse(String value){
        if(value == null) return null;
        var parts = value.split(",");
        if(parts.length != 9) return null;
        Remembered remembered;
        try {
            remembered = of(Arrays.stream(parts).mapToInt(part -> Integer.parseInt(part.trim())).toArray());
        } catch(NumberFormatException e){
            return null;
        }
        return remembered.complete() ? remembered : null;
    }
}
