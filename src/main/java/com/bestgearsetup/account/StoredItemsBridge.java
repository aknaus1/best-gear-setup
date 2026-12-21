package com.bestgearsetup.account;

import java.util.*;
import lombok.RequiredArgsConstructor;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.*;
import net.runelite.client.events.PluginMessage;

/** Optional integration with DWMS's documented version 1 storage messages; no plugin dependency. */
@RequiredArgsConstructor
public final class StoredItemsBridge {
    static final String NAMESPACE = "dudewheresmystuff", SOURCE = "Best Gear Setup";
    /**
     * Ticks between unprompted refreshes (about 30 seconds). Storing or retrieving items moves them through the
     * inventory, which requests at once; this only catches changes DWMS learns of without a container change.
     */
    static final int POLL_TICKS = 49;
    private final ConfigManager profiles;
    private final EventBus eventBus;
    private final OwnedItems owned;
    private boolean pending, followUp;
    private String profile;
    private List<StoredLocation> response;
    private int ticks;

    /**
     * Client thread, after DWMS has handled this tick. Transfers request a fresh snapshot at once and again on the
     * next tick: DWMS records some storage a tick after the items leave the inventory (a STASH deposit message
     * arriving late, a death pile), and the second reply corrects the first before ownership settles.
     */
    public boolean request(boolean containersChanged){
        if(pending){
            // Keep a transfer seen while a reply is outstanding for the next request.
            followUp |= containersChanged;
            return false;
        }
        boolean again = followUp;
        followUp = containersChanged;
        if(!containersChanged && !again && ticks-- > 0) return false;
        profile = profiles.getRSProfileKey();
        if(profile == null) return false;
        ticks = POLL_TICKS;
        pending = true;
        response = null;
        eventBus.post(new PluginMessage(NAMESPACE, "storages-request", Map.of("source", SOURCE)));
        return true;
    }

    @Subscribe public void onPluginMessage(PluginMessage message){
        var data = message.getData();
        if(!pending || !Objects.equals(profile, profiles.getRSProfileKey())
            || !NAMESPACE.equals(message.getNamespace()) || !"storages-response".equals(message.getName())
            || data == null || !SOURCE.equals(data.get("target"))
            || !"Dude, Where's My Stuff?".equals(data.get("source"))
            || !Integer.valueOf(1).equals(data.get("version")))
            return;
        var parsed = parse(data.get("storages"));
        if(parsed != null) response = parsed;
    }

    /** Queued after the provider's reply; never compare a half-completed storage transfer. */
    public boolean complete(){
        if(!pending) return false;
        pending = false;
        if(!Objects.equals(profile, profiles.getRSProfileKey())) return false;
        return owned.setStoredLocations(response == null ? List.of() : response, response != null);
    }

    public void reset(){
        pending = false;
        followUp = false;
        response = null;
        profile = null;
        ticks = 0;
        owned.setStoredLocations(List.of(), false);
        owned.rebuild();
    }

    /** Null denotes an unsupported payload; an empty list is an authoritative empty snapshot. */
    static List<StoredLocation> parse(Object payload){
        if(!(payload instanceof List)) return null;
        List<StoredLocation> locations = new ArrayList<>();
        for(Object entry : (List<?>) payload){
            if(!(entry instanceof Map)) return null;
            var storage = (Map<?, ?>) entry;
            if(!(storage.get("category") instanceof String) || !(storage.get("name") instanceof String)
                || !(storage.get("items") instanceof List))
                return null;
            String category = (String) storage.get("category"), name = (String) storage.get("name");
            if(!include(category, name)) continue;
            Map<Integer, Long> items = new HashMap<>();
            for(Object item : (List<?>) storage.get("items")){
                if(!(item instanceof Map)) return null;
                var stack = (Map<?, ?>) item;
                // Version 1 sends Integer ids and Long quantities; any whole number is read the same way.
                if(!(stack.get("id") instanceof Number) || !(stack.get("quantity") instanceof Number)) return null;
                int id = ((Number) stack.get("id")).intValue();
                long quantity = ((Number) stack.get("quantity")).longValue();
                if(id > 0 && quantity > 0) items.merge(id, quantity, OwnedItems::saturatedAdd);
            }
            if(!items.isEmpty()) locations.add(new StoredLocation(category, name, items));
        }
        return Collections.unmodifiableList(locations);
    }

    private static boolean include(String category, String name){
        if("carryable".equals(category)) return !"Inventory".equals(name) && !"Equipment".equals(name);
        if("world".equals(category)) return !"Bank".equals(name) && !"Log Storage".equals(name);
        if("poh".equals(category)){
            // The message also includes pets, mounted displays and capes from potentially someone else's house.
            return name.startsWith("Treasure Chest (") || Set.of("Armour Case", "Magic Wardrobe", "Fancy Dress Box",
                "Cape Rack", "Toy Box", "Spice Rack", "Uncategorised").contains(name);
        }
        // DWMS excludes expired deathpiles and lost deathbanks from this response.
        return Set.of("stash", "death", "sailing").contains(category);
    }
}
