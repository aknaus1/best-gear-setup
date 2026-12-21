package com.bestgearsetup.ui;

import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.SwingUtilities;
import lombok.RequiredArgsConstructor;
import net.runelite.client.game.SpriteManager;

/**
 * Loads game sprites (slot tiles, empty-slot icons, prayer icons) once and notifies waiting
 * components on the Swing thread. Swing thread only.
 */
@RequiredArgsConstructor
class SpriteCache {
    private final SpriteManager spriteManager;
    private final Map<Integer, BufferedImage> images = new HashMap<>();
    private final Map<Integer, List<Runnable>> waiting = new HashMap<>();

    /** The sprite if loaded; otherwise starts loading it and runs {@code onReady} when done. */
    BufferedImage get(int spriteId, Runnable onReady){
        var img = images.get(spriteId);
        if(img != null) return img;
        boolean loading = waiting.containsKey(spriteId);
        waiting.computeIfAbsent(spriteId, id -> new ArrayList<>()).add(onReady);
        if(!loading){
            spriteManager.getSpriteAsync(spriteId, 0, loaded -> SwingUtilities.invokeLater(() -> {
                if(loaded != null) images.put(spriteId, loaded);
                var callbacks = waiting.remove(spriteId);
                if(callbacks != null && loaded != null) callbacks.forEach(Runnable::run);
            }));
        }
        return null;
    }
}
