package com.bestgearsetup.ui;

import com.bestgearsetup.data.Names;
import com.google.gson.JsonObject;

/** Fixed sidebar text and search notes, loaded once and independent of the selected theme. */
public final class Messages {
private static final JsonObject TEXT=Names.load("/com/bestgearsetup/messages.json");

private Messages(){}

public static String msg(String key){return TEXT.get(key).getAsString();}
}
