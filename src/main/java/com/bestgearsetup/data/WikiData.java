package com.bestgearsetup.data;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import java.util.zip.GZIPInputStream;
import lombok.*;

/**
 * Equipment, weapons, spells, prayers and potions from the bundled OSRS Wiki snapshot
 * (tools/wiki_equipment.py), in the plugin's JSON schema. Nothing is downloaded at runtime. Wear
 * requirements are already combined from cache parameters, Wiki text and the reviewed rule table.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class WikiData {
    private static final String RESOURCE = "/com/bestgearsetup/wiki-gamedata.json.gz";
    private static volatile WikiData instance;

    /** The shared bundled equipment catalogue, without monsters; callers must not modify it. */
    @Getter private final Game equipment;
    /** Snapshot date (yyyy-mm-dd). */
    @Getter private final String retrieved;

    /** The snapshot as written by the tool: equipment by slot, weapons, spells, prayers and potions. */
    private static final class Snapshot {
        private String retrievedUtc;
        private Map<String, List<Gear>> equipment;
        private List<Gear> weapons;
        private List<Spell> spells;
        private Map<String, List<Prayer>> prayers;
        private Map<String, List<Potion>> potions;
    }

    /** The catalogue if something has already loaded it, otherwise null; never loads. */
    public static WikiData loaded(){ return instance; }

    public static WikiData get(Gson gson) throws IOException {
        WikiData loaded = instance;
        if(loaded == null){
            synchronized(WikiData.class){
                loaded = instance;
                if(loaded == null){
                    loaded = load(gson);
                    instance = loaded;
                }
            }
        }
        return loaded;
    }

    private static WikiData load(Gson gson) throws IOException {
        return read(gson, RESOURCE, Snapshot.class, "equipment", root -> new WikiData(new Game(
            Collections.emptyList(), root.equipment, root.weapons, root.spells, root.prayers, root.potions),
            date(root.retrievedUtc)));
    }

    /**
     * Builds from a bundled gzipped snapshot read with the client's Gson; {@code what} names the snapshot in errors. A
     * missing snapshot, or one that can't be read or built from, is an IOException.
     */
    static <S, T> T read(Gson gson, String resource, Class<S> type, String what, Function<S, T> build) throws IOException {
        var in = WikiData.class.getResourceAsStream(resource);
        if(in == null) throw new IOException("Bundled Wiki " + what + " data is missing");
        try (Reader reader = new InputStreamReader(new GZIPInputStream(in), StandardCharsets.UTF_8)){
            return build.apply(gson.fromJson(reader, type));
        } catch(RuntimeException e){
            throw new IOException("Bundled Wiki " + what + " data is unreadable", e);
        }
    }

    /** The snapshot date (yyyy-mm-dd) of a retrieval time. */
    static String date(String retrievedUtc){
        return retrievedUtc != null && retrievedUtc.length() >= 10 ? retrievedUtc.substring(0, 10) : "unknown date";
    }

    /** The bundled equipment with the bundled Wiki monster list. */
    public Game gameData(Gson gson) throws IOException {
        return equipment.withMonsters(gson, Monsters.get(gson).getSummaries());
    }
}
