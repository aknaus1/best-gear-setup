package com.bestgearsetup.data;

import com.google.common.base.Suppliers;
import com.google.gson.*;
import java.util.*;
import java.util.function.*;
import java.util.regex.Pattern;
import lombok.Getter;
import net.runelite.api.*;

/**
 * Cache wear parameters plus a curated, source-linked table for legacy equipment. Missing parameters
 * do not establish that an item has no requirements. Neither input models quest or diary access.
 */
public final class EquipmentRequirements {
    private static final String RESOURCE = "/com/bestgearsetup/equipment-requirements.json";
    private static final int[][] PAIRS = {{434, 436}, {435, 437}, {191, 613}, {579, 614}, {610, 615}, {611, 616}, {612, 617}};
    private static final Map<Integer, String> SKILLS = Map.of(0, "attack", 1, "defence", 2, "strength", 3, "hitpoints",
        4, "ranged", 5, "prayer", 6, "magic", 18, "slayer");
    private static final Supplier<EquipmentRequirements> INSTANCE = Suppliers.memoize(EquipmentRequirements::load);

    private final List<Rule> rules;

    private EquipmentRequirements(List<Rule> rules){ this.rules = Collections.unmodifiableList(rules); }

    /** Load the bundled rules, without any network or client access. */
    public static EquipmentRequirements get(){ return INSTANCE.get(); }

    private static EquipmentRequirements load(){
        List<Rule> rules = new ArrayList<>();
        try {
            var root = Names.load(RESOURCE);
            if(root.get("schema").getAsInt() != 1)
                throw new IllegalStateException("Unsupported equipment requirements schema");
            for(var element : root.getAsJsonArray("rules")){
                var row = element.getAsJsonObject();
                Rule rule = new Rule();
                rule.label = row.get("label").getAsString();
                rule.pattern = Pattern.compile(row.get("pattern").getAsString());
                rule.combat = row.get("combat").getAsInt();
                rule.reviewRequired = row.get("reviewRequired").getAsBoolean();
                for(var slot : row.getAsJsonArray("slots")){
                    Slot value = Slot.fromApiKey(slot.getAsString());
                    if(value == null) throw new IllegalStateException("Unknown requirement slot");
                    rule.slots.add(value);
                }
                for(var id : row.getAsJsonArray("ids")) rule.ids.add(id.getAsInt());
                for(var e : row.getAsJsonObject("requirements").entrySet()){
                    int level = e.getValue().getAsInt();
                    if(!SKILLS.containsValue(e.getKey()) || level < 1 || level > 99)
                        throw new IllegalStateException("Invalid requirement for " + rule.label);
                    rule.requirements.put(e.getKey(), level);
                }
                rules.add(rule);
            }
        } catch(RuntimeException e){
            throw new IllegalStateException("Bundled equipment requirements are unreadable", e);
        }
        return new EquipmentRequirements(rules);
    }

    /**
     * Read an item's actual parameter table on the client thread. Testing presence is necessary:
     * getIntValue returns a param's default for an absent key, which can look like an Attack skill ID.
     */
    public Resolution resolve(Gear item, ItemComposition composition){
        var params = composition.getParams();
        return resolve(item, composition::getIntValue, id -> params != null && params.get(id) != null);
    }

    /** Resolve against a parameter reader; no client objects escape into the result. */
    public Resolution resolve(Gear item, IntUnaryOperator value, IntPredicate present){
        Map<String, Integer> requirements = new HashMap<>();
        Map<Integer, Integer> unmodelled = new HashMap<>();
        boolean invalid = false;
        for(var pair : PAIRS){
            boolean skillPresent = present.test(pair[0]), levelPresent = present.test(pair[1]);
            if(!skillPresent && !levelPresent) continue;
            if(!skillPresent || !levelPresent){
                invalid = true;
                continue;
            }
            int skill = value.applyAsInt(pair[0]), level = value.applyAsInt(pair[1]);
            if(skill < 0 || level < 1 || level > 99){
                invalid = true;
                continue;
            }
            String key = SKILLS.get(skill);
            if(key == null) unmodelled.merge(skill, level, Math::max);
            else requirements.merge(key, level, Math::max);
        }
        boolean cache = !requirements.isEmpty();
        Rule rule = match(item);
        if(rule != null){
            for(var e : rule.requirements.entrySet())
                requirements.merge(e.getKey(), e.getValue(), Math::max);
        }
        // Do not silently bless the offline pegasian parameter anomaly before an equip check.
        boolean review = rule != null && rule.reviewRequired;
        if(item.getId() == 13237) requirements.remove("attack");
        Source source = invalid || !unmodelled.isEmpty() || review ? Source.REVIEW_REQUIRED
            : rule != null ? cache ? Source.RULE_AND_CACHE : Source.RULE : cache ? Source.CACHE : Source.UNRESOLVED;
        return new Resolution(requirements, unmodelled, source, rule == null ? 0 : rule.combat);
    }

    private Rule match(Gear item){
        Rule matched = null;
        String name = item.getName().toLowerCase(Locale.ROOT).trim();
        for(Rule rule : rules){
            if(rule.slots.contains(item.getSlot()) && (rule.ids.isEmpty()
                ? rule.pattern.matcher(name).matches() : rule.ids.contains(item.getId()))){
                if(matched != null)
                    throw new IllegalStateException("Overlapping wear rules for " + item.getName());
                matched = rule;
            }
        }
        return matched;
    }

    /** Input provenance, not a certificate of quest access or server-side requirement completeness. */
    public enum Source {
        RULE, CACHE, RULE_AND_CACHE, REVIEW_REQUIRED, UNRESOLVED
    }

    @Getter public static final class Resolution {
        private final Map<String, Integer> requirements;
        private final Map<Integer, Integer> unmodelledSkills;
        private final Source source;
        private final int combat;

        private Resolution(Map<String, Integer> requirements, Map<Integer, Integer> unmodelledSkills,
            Source source, int combat){
            this.requirements = Collections.unmodifiableMap(new HashMap<>(requirements));
            this.unmodelledSkills = Collections.unmodifiableMap(new HashMap<>(unmodelledSkills));
            this.source = source;
            this.combat = combat;
        }

        /**
         * Raise the item's levels to any stricter level this resolution states, never lowering one. Used for
         * the live cache over the bundled snapshot, whose levels already include the reviewed rules.
         */
        public boolean raise(Gear item){
            var before = levels(item);
            item.setAttackReq(raised(item.getAttackReq(), "attack"));
            item.setDefenceReq(raised(item.getDefenceReq(), "defence"));
            item.setStrengthReq(raised(item.getStrengthReq(), "strength"));
            item.setHitpointsReq(raised(item.getHitpointsReq(), "hitpoints"));
            item.setRangedReq(raised(item.getRangedReq(), "ranged"));
            item.setPrayerReq(raised(item.getPrayerReq(), "prayer"));
            item.setMagicReq(raised(item.getMagicReq(), "magic"));
            item.setSlayerReq(raised(item.getSlayerReq(), "slayer"));
            item.setCombatReq(Math.max(item.getCombatReq(), combat));
            return !Arrays.equals(before, levels(item));
        }

        private int raised(int level, String skill){ return Math.max(level, requirements.getOrDefault(skill, 1)); }

        private static int[] levels(Gear item){
            return new int[]{item.getAttackReq(), item.getDefenceReq(), item.getStrengthReq(), item.getHitpointsReq(),
                item.getRangedReq(), item.getPrayerReq(), item.getMagicReq(), item.getSlayerReq(), item.getCombatReq()};
        }
    }

    private static final class Rule {
        private String label;
        private Pattern pattern;
        private int combat;
        private boolean reviewRequired;
        private final List<Slot> slots = new ArrayList<>();
        private final List<Integer> ids = new ArrayList<>();
        private final Map<String, Integer> requirements = new HashMap<>();
    }
}
