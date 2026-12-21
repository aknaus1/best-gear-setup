package com.bestgearsetup.account;

import java.util.*;
import lombok.Value;

/** Other storage: a snapshot from Dude, Where's My Stuff?, or the looting bag or costume room as last seen. */
@Value
public class StoredLocation {
    String category, name;
    Map<Integer, Long> items;

    StoredLocation(String category, String name, Map<Integer, Long> items){
        this.category = category;
        this.name = name;
        this.items = Collections.unmodifiableMap(new HashMap<>(items));
    }

    public String displayName(){
        return ("poh".equals(category) ? "POH: " : "stash".equals(category) ? "STASH: " : "") + name;
    }
}
