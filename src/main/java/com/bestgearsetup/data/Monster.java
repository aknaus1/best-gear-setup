package com.bestgearsetup.data;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import lombok.Data;

/**
 * Full monster stats from the bundled Wiki snapshot.
 */
@Data
public class Monster implements Cloneable {
    private int id;
    private String name;
    private int combatLevel;
    /** Zero when the Wiki gives no fixed HP. Use sustained DPS and omit per-kill estimates. */
    private int hitpoints, attackLevel, strengthLevel, defenceLevel;
    /** Specials cannot drain Defence below this level. */
    private int defenceFloor;
    private boolean immuneThrall, immunePoison, immuneVenom;
    /** "poison" or "venom" when the monster's attacks poison or envenom the player (Wiki infobox); null otherwise. */
    private String poisons;
    private int magicLevel, rangedLevel, magicAttackBonus;

    private int defStab, defSlash, defCrush, defMagic;
    /** Standard ranged defence (arrows). */
    private int defRanged;
    /** Light ranged defence (darts, knives, thrown). Null when the API has no split value. */
    private Integer defLight;
    /** Heavy ranged defence (bolts). Null when the API has no split value. */
    private Integer defHeavy;
    private String weaknessType;
    private int weakness;
    private Integer flatArmour, demonbaneVulnerability;

    private int size = 1;
    private boolean task, boss;
    private List<Attribute> attributes;
    /** The monster's own attacks, keyed by name ("slash", "magic", "dragonfire"...). */
    private Map<String, MonsterAttack> attackStyles;

    /**
     * Lower-case attribute names mapped to true, then earlier answers by the queried string: damage rules ask about the
     * same literals for every setup a search scores. Built on first use; volatile so other threads see the whole map.
     */
    private transient volatile Map<String, Boolean> attributeAnswers;
    /** Derived from the name; cleared by {@link #setName}. */
    private transient String lowerName;
    /** Selected temporary boss state; set by the search, never by the API. */
    private transient Phase phase = Phase.STANDARD;
    /** Tombs of Amascut raid level applied to this target's defence roll; zero when unscaled. */
    private transient int toaRaidLevel;

    @Data
    public static class Attribute {
        private String name;
    }

    @Data
    public static class MonsterAttack {
        private int maxHit;
        private double weighting;
        private boolean typeless;
    }

    /** Shallow copy, used to apply stat drains without touching the cached monster. */
    public Monster copy(){
        try {
            return (Monster) clone();
        } catch(CloneNotSupportedException e){
            throw new IllegalStateException(e);
        }
    }

    public String getName(){ return name == null ? "" : name; }

    public void setName(String name){
        this.name = name;
        lowerName = null;
    }

    /** {@link #getName()} in lower case; encounter rules match it for every setup the search scores. */
    public String getLowerName(){
        String lower = lowerName;
        if(lower == null){
            lower = getName().toLowerCase(Locale.ROOT);
            lowerName = lower;
        }
        return lower;
    }

    public Phase getPhase(){ return phase == null ? Phase.STANDARD : phase; }

    public String getDisplayName(){ return Game.titleCase(getName()); }

    public boolean hasAttribute(String attribute){
        Map<String, Boolean> answers = attributeAnswers;
        if(answers == null){
            answers = new ConcurrentHashMap<>();
            for(Attribute a : attributes == null ? Collections.<Attribute>emptyList() : attributes){
                if(a != null && a.getName() != null)
                    answers.put(a.getName().toLowerCase(Locale.ROOT), Boolean.TRUE);
            }
            attributeAnswers = answers;
        }
        Boolean known = answers.get(attribute);
        if(known == null){
            // Every name is in the map, so a lower-case query that is missing is not an attribute.
            known = Boolean.TRUE.equals(answers.get(attribute.toLowerCase(Locale.ROOT)));
            answers.put(attribute, known);
        }
        return known;
    }

    /** Invalidate the derived tag cache when reference data is replaced. */
    public void setAttributes(List<Attribute> attributes){
        this.attributes = attributes;
        attributeAnswers = null;
    }

    public int getDefLightOrStandard(){ return defLight == null ? defRanged : defLight; }

    public int getDefHeavyOrStandard(){ return defHeavy == null ? defRanged : defHeavy; }
}
