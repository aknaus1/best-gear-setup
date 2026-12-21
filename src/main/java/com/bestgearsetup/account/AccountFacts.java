package com.bestgearsetup.account;

import com.bestgearsetup.Options;
import com.bestgearsetup.data.Names;
import com.google.gson.Gson;
import java.util.*;
import java.util.regex.Pattern;
import lombok.AllArgsConstructor;
import net.runelite.api.*;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.*;
import net.runelite.client.config.ConfigManager;

/** Account facts are read on the client thread and remembered only in the RuneScape profile. */
public final class AccountFacts {
    private static final Map<String, List<String>> TARGETS = loadTargets();
    private AccountFacts(){}

    /** Parsed without Gson: this runs at class load, before the client's Gson can be passed in. */
    private static Map<String, List<String>> loadTargets(){
        Map<String, List<String>> targets = new HashMap<>();
        Names.load("/com/bestgearsetup/slayer-targets.json").entrySet().forEach(entry -> {
            List<String> aliases = new ArrayList<>();
            entry.getValue().getAsJsonArray().forEach(alias -> aliases.add(alias.getAsString()));
            targets.put(entry.getKey(), aliases);
        });
        return targets;
    }

    public static Boolean diary(Client client, ConfigManager manager){
        String key = "detectedKandarinHard";
        String value = ready(client) ? remember(manager, key,
            String.valueOf(client.getVarbitValue(VarbitID.KANDARIN_DIARY_HARD_COMPLETE) == 1))
            : manager.getRSProfileConfiguration(Options.GROUP, key);
        // Boxed on both sides: a bare true or false here would unbox the unknown null and throw.
        return "true".equals(value) ? Boolean.TRUE : "false".equals(value) ? Boolean.FALSE : null;
    }

    /** Saves the value under this profile key unless it is already there, and returns it. */
    private static String remember(ConfigManager manager, String key, String value){
        if(!value.equals(manager.getRSProfileConfiguration(Options.GROUP, key)))
            manager.setRSProfileConfiguration(Options.GROUP, key, value);
        return value;
    }

    /** The first row whose column holds this value, or null. */
    private static Integer row(Client client, int table, int column, int value){
        var rows = client.getDBRowsByValue(table, column, 0, value);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public static boolean ready(Client client){
        return client.getGameState() == GameState.LOGGED_IN && client.getRealSkillLevel(Skill.HITPOINTS) > 0;
    }

    /** @param gson the client's Gson, for the remembered assignment */
    public static TaskRecord task(Client client, ConfigManager manager, Gson gson){
        String key = "detectedSlayerTask";
        if(!ready(client)){
            String value = manager.getRSProfileConfiguration(Options.GROUP, key);
            try { return value == null ? null : gson.fromJson(value, TaskRecord.class); } catch(RuntimeException e){
                return null;
            }
        }
        int remaining = client.getVarpValue(VarPlayerID.SLAYER_COUNT);
        var record = new TaskRecord("", 0, false, null);
        if(remaining != 0){
            try {
                int task = client.getVarpValue(VarPlayerID.SLAYER_TARGET);
                Integer row = task == 98 ? row(client, DBTableID.SlayerTaskSublist.ID,
                    DBTableID.SlayerTaskSublist.COL_TASK_SUBTABLE_ID,
                    client.getVarbitValue(VarbitID.SLAYER_TARGET_BOSSID)) : row(client,
                        DBTableID.SlayerTask.ID, DBTableID.SlayerTask.COL_ID, task);
                if(row == null) return null;
                if(task == 98){ row = (Integer) client.getDBTableField(row, DBTableID.SlayerTaskSublist.COL_TASK, 0)[0]; }
                String name = (String) client.getDBTableField(row, DBTableID.SlayerTask.COL_NAME_UPPERCASE, 0)[0];
                int area = client.getVarpValue(VarPlayerID.SLAYER_AREA);
                Integer areaRow = area > 0 ? row(client, DBTableID.SlayerArea.ID, DBTableID.SlayerArea.COL_AREA_ID, area) : null;
                record = new TaskRecord(name, remaining, area > 0, areaRow == null ? null
                    : (String) client.getDBTableField(areaRow, DBTableID.SlayerArea.COL_AREA_NAME_IN_HELPER, 0)[0]);
            } catch(RuntimeException e){ return null; }
        }
        remember(manager, key, gson.toJson(record));
        return record;
    }

    static String normalize(String value){
        return value.toLowerCase(Locale.ROOT).replace('\u00a0', ' ').replace('\u2019', '\'')
            .replaceFirst("^the ", "").trim();
    }

    public static Boolean matches(TaskRecord record, String target, WorldPoint location){
        if(record == null || record.name == null || record.remaining < 0) return null;
        if(record.remaining == 0) return false;
        String name = normalize(record.name);
        var aliases = TARGETS.get(name);
        if(aliases == null && name.endsWith("s")){ aliases = TARGETS.get(name.substring(0, name.length() - 1)); }
        if(aliases == null) return null;
        String npc = normalize(target);
        boolean matches = aliases.stream().anyMatch(alias -> Pattern.compile("(?:^|\\s)" + Pattern.quote(normalize(alias))
            + "(?:$|\\s|\\(|-)").matcher(npc).find());
        if(!matches || !record.locationRestricted) return matches;
        return atAssignedLocation(record.location, location);
    }

    /**
     * A search without a live target plans the assigned fight, so a location-restricted assignment counts as
     * being at its location; only the assigned name has to match.
     */
    public static Boolean matchesAssignment(TaskRecord record, String target){
        return record == null ? null : matches(new TaskRecord(record.name, record.remaining, false, null), target, null);
    }

    /** Unknown areas remain unknown rather than granting a location-restricted task bonus. */
    static Boolean atAssignedLocation(String assigned, WorldPoint location){
        if(assigned == null || location == null) return null;
        if(normalize(assigned).equals("fremennik slayer dungeon")){
            // RuneLite's Discord area catalog identifies the three regions of this dungeon.
            int region = location.getRegionID();
            return location.getPlane() == 0 && (region == 10907 || region == 10908 || region == 11164);
        }
        if(isKaruulmAssignment(assigned)) return inKaruulm(location);
        return null;
    }

    private static boolean isKaruulmAssignment(String assigned){
        return assigned != null && normalize(assigned).equals("karuulm slayer dungeon");
    }

    /** Dungeon regions from RuneLite's Discord area catalog; all dungeon floors are included. */
    static boolean inKaruulm(WorldPoint location){
        return location != null && Set.of(5280, 5279, 5023, 5535, 5022, 4766, 4510, 4511, 4767, 4768, 4512)
            .contains(location.getRegionID());
    }

    /** A visible target determines its location; otherwise a matching Konar assignment guides planning. */
    public static boolean karuulmSearch(TaskRecord record, String target, WorldPoint liveTarget, WorldPoint player){
        if(liveTarget != null) return inKaruulm(liveTarget);
        if(record != null && record.locationRestricted && isKaruulmAssignment(record.location)
            && Boolean.TRUE.equals(matchesAssignment(record, target))) return true;
        return inKaruulm(player);
    }

    @AllArgsConstructor
    public static final class TaskRecord {
        final String name;
        final int remaining;
        public final boolean locationRestricted;
        final String location;
    }
}
