package com.bestgearsetup.ui;

import com.bestgearsetup.data.Summary;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.*;
import net.runelite.client.callback.ClientThread;
import static java.lang.Math.*;

/**
 * Monster pictures drawn from the game's own models, as {@code ItemManager} gives items theirs: the client has no
 * NPC image API, so the lit model is read a few monsters per client frame, then projected and its faces painted back
 * to front on a pool thread, away from the game's frames.
 */
@Slf4j
public final class MonsterIcons {
    public static final int WIDTH = 22, HEIGHT = 20;
    /** Drawn this many times larger, then scaled down, for smooth edges. */
    private static final int SUPER = 3, MARGIN = SUPER;
    private static final double YAW = toRadians(25), PITCH = toRadians(12), BRIGHTNESS = 0.8;
    private static final int PER_FRAME = 2;
    /** Frames a model may take to load before it counts as having none. */
    private static final int TRIES = 100, KEPT = 400;
    /** A monster without a model: it has no picture. */
    private static final BufferedImage NONE = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
    private static final Supplier<BufferedImage> MISSING = () -> NONE;

    private final Client client;
    private final ClientThread clientThread;
    /** Where read models are painted: the shared pool, which starts and owns no thread of ours. */
    private final Executor painter;
    /** EDT: drawn pictures by NPC id, least recent first. */
    private final Map<Integer, BufferedImage> drawn = new LinkedHashMap<>(64, 0.75f, true);
    /** EDT: what to run once an id's picture is drawn. */
    private final Map<Integer, Set<Runnable>> waiting = new HashMap<>();
    /** An id, then the tries it has left. */
    private final ConcurrentLinkedDeque<int[]> queue = new ConcurrentLinkedDeque<>();
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile boolean stopped;

    public MonsterIcons(Client client, ClientThread clientThread){ this(client, clientThread, ForkJoinPool.commonPool()); }

    MonsterIcons(Client client, ClientThread clientThread, Executor painter){
        this.client = client;
        this.clientThread = clientThread;
        this.painter = painter;
    }

    /**
     * EDT: the monster's picture, or null while it isn't drawn; {@code onReady} then runs on the EDT once it is, and
     * never for a monster without a model.
     */
    public BufferedImage get(Summary monster, Runnable onReady){
        int id = monster == null ? 0 : monster.getId() > 0 ? monster.getId() : monster.getIds().get(0);
        var image = drawn.get(id);
        if(image != null || id <= 0 || stopped) return image == NONE ? null : image;
        var ready = waiting.get(id);
        if(ready == null){
            ready = new LinkedHashSet<>();
            waiting.put(id, ready);
            queue.add(new int[]{id, TRIES});
            if(running.compareAndSet(false, true)) clientThread.invokeLater(this::step);
        }
        if(onReady != null) ready.add(onReady);
        return null;
    }

    /** Stops drawing; pictures already shown stay. */
    public void stop(){
        stopped = true;
        queue.clear();
        if(SwingUtilities.isEventDispatchThread()) waiting.clear();
        else SwingUtilities.invokeLater(waiting::clear);
    }

    /** Client thread, once a frame while requests wait: reads a few models; true (done) once none are left. */
    private boolean step(){
        // Before the login screen the game's cache has no models to give.
        if(!stopped && client.getGameState().getState() < GameState.LOGIN_SCREEN.getState()) return false;
        for(int i = 0; i < PER_FRAME && !stopped; i++){
            var request = queue.poll();
            if(request == null) break;
            Supplier<BufferedImage> picture;
            try {
                picture = draw(request[0]);
            } catch(RuntimeException e){
                log.debug("Monster picture for {} failed", request[0], e);
                picture = MISSING;
            }
            if(picture == null && --request[1] > 0){
                queue.add(request);
                continue;
            }
            // One that never loaded is kept as having none, so painting its row doesn't ask again.
            Supplier<BufferedImage> paint = picture == null ? MISSING : picture;
            int id = request[0];
            painter.execute(() -> {
                BufferedImage image;
                try {
                    image = paint.get();
                } catch(RuntimeException e){
                    log.debug("Monster picture for {} failed", id, e);
                    image = null;
                }
                finish(id, image == null ? NONE : image);
            });
        }
        if(!queue.isEmpty() && !stopped) return false;
        running.set(false);
        // A request added after the queue was found empty, but before running was cleared, still gets drawn.
        return queue.isEmpty() || stopped || !running.compareAndSet(false, true);
    }

    private void finish(int id, BufferedImage image){
        SwingUtilities.invokeLater(() -> {
            if(stopped) return;
            var ready = waiting.remove(id);
            drawn.put(id, image);
            if(drawn.size() > KEPT) drawn.remove(drawn.keySet().iterator().next());
            for(Runnable run : image == NONE || ready == null ? Set.<Runnable>of() : ready){
                // One failing (another plugin's, through the icon message) still leaves the others their picture.
                try {
                    run.run();
                } catch(RuntimeException e){
                    log.warn("Monster picture callback for {} failed", id, e);
                }
            }
        });
    }

    /** Client thread: what paints the NPC's picture, MISSING if it has no model, or null while a model is still loading. */
    private Supplier<BufferedImage> draw(int id){
        var npc = withModel(client.getNpcDefinition(id));
        if(npc == null) return MISSING;
        var models = npc.getModels();
        var parts = new ModelData[models.length];
        for(int i = 0; i < models.length; i++){
            parts[i] = client.loadModelData(models[i]);
            if(parts[i] == null) return null;
        }
        // Copied before recolouring: the loaded parts are the client's cached models.
        var data = (parts.length == 1 ? parts[0] : client.mergeModels(parts)).cloneColors();
        var find = npc.getColorToReplace();
        var replace = npc.getColorToReplaceWith();
        if(find != null && replace != null){
            for(int i = 0; i < min(find.length, replace.length); i++)
                data = data.recolor(find[i], replace[i]);
        }
        // The light the game gives NPCs.
        Model model = data.light(64, 850, -30, -50, -30);
        return read(model, npc.getWidthScale(), npc.getHeightScale(), YAW, PITCH);
    }

    /** The composition itself, or for an NPC that changes form, its current form or else the first with a model. */
    private NPCComposition withModel(NPCComposition npc){
        if(npc == null || npc.getConfigs() == null) return hasModel(npc) ? npc : null;
        NPCComposition now = null;
        try {
            now = npc.transform();
        } catch(RuntimeException e){
            // Logged out, the varbits that pick the form aren't there.
        }
        if(hasModel(now)) return now;
        for(int form : npc.getConfigs()){
            NPCComposition other = form < 0 ? null : client.getNpcDefinition(form);
            if(hasModel(other)) return other;
        }
        return hasModel(npc) ? npc : null;
    }

    private static boolean hasModel(NPCComposition npc){
        return npc != null && npc.getModels() != null && npc.getModels().length > 0;
    }

    /**
     * Paints a lit model, turned to show one side and seen from above by these angles, scaled to fit the icon; null
     * if it has no visible face.
     */
    static BufferedImage render(Model model, int widthScale, int heightScale, double yaw, double pitch){
        return read(model, widthScale, heightScale, yaw, pitch).get();
    }

    /** Client thread: copies what {@link #render} needs from the model, to paint it on any thread. */
    private static Supplier<BufferedImage> read(Model model, int widthScale, int heightScale, double yaw, double pitch){
        int count = model.getVerticesCount(), faces = model.getFaceCount();
        var vx = Arrays.copyOf(model.getVerticesX(), count);
        var vy = Arrays.copyOf(model.getVerticesY(), count);
        var vz = Arrays.copyOf(model.getVerticesZ(), count);
        var a = Arrays.copyOf(model.getFaceIndices1(), faces);
        var b = Arrays.copyOf(model.getFaceIndices2(), faces);
        var c = Arrays.copyOf(model.getFaceIndices3(), faces);
        var c1 = Arrays.copyOf(model.getFaceColors1(), faces);
        var c2 = Arrays.copyOf(model.getFaceColors2(), faces);
        var c3 = Arrays.copyOf(model.getFaceColors3(), faces);
        byte[] alpha = model.getFaceTransparencies() == null ? null : Arrays.copyOf(model.getFaceTransparencies(), faces);
        short[] textures = model.getFaceTextures() == null ? null : Arrays.copyOf(model.getFaceTextures(), faces);
        return () -> {
            double wide = widthScale > 0 ? widthScale / 128.0 : 1;
            double tall = heightScale > 0 ? heightScale / 128.0 : 1;
            double cy = cos(yaw), sy = sin(yaw), cp = cos(pitch), sp = sin(pitch);
            // Scene axes: x east, y down, z north; a model faces south, so the viewer stands south looking north.
            var x = new double[count];
            var y = new double[count];
            var z = new double[count];
            for(int i = 0; i < count; i++){
                double ex = vx[i] * wide, ey = vy[i] * tall, ez = vz[i] * wide, tz = -ex * sy + ez * cy;
                x[i] = ex * cy + ez * sy;
                y[i] = ey * cp - tz * sp;
                z[i] = ey * sp + tz * cp;
            }

            // Each shown face as its nearness (sortable float bits) over its index: sorted, far faces come first.
            var order = new long[faces];
            int shown = 0;
            double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
            for(int f = 0; f < faces; f++){
                if(c3[f] == -2 || alpha != null && (alpha[f] & 0xFF) >= 250) continue;
                int bits = Float.floatToIntBits((float) -(z[a[f]] + z[b[f]] + z[c[f]]));
                order[shown++] = (long) (bits ^ bits >> 31 & 0x7FFFFFFF) << 32 | f;
                for(int v : new int[]{a[f], b[f], c[f]}){
                    minX = min(minX, x[v]);
                    maxX = max(maxX, x[v]);
                    minY = min(minY, y[v]);
                    maxY = max(maxY, y[v]);
                }
            }
            if(shown == 0) return null;
            Arrays.sort(order, 0, shown);

            int width = WIDTH * SUPER, height = HEIGHT * SUPER;
            double scale = min((width - 2 * MARGIN) / max(1, maxX - minX),
                (height - 2 * MARGIN) / max(1, maxY - minY));
            double left = (width - (maxX - minX) * scale) / 2 - minX * scale;
            double top = (height - (maxY - minY) * scale) / 2 - minY * scale;

            var big = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            var g = big.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            var triangle = new Path2D.Double();
            for(int i = 0; i < shown; i++){
                int f = (int) order[i];
                boolean textured = textures != null && textures[f] != -1;
                // A textured face's lit colour is its lightness alone: drawn as a grey of that lightness.
                int rgb = textured ? rgb(max(0, min(127, c1[f])))
                    : c3[f] == -1 ? rgb(c1[f]) : average(rgb(c1[f]), rgb(c2[f]), rgb(c3[f]));
                int opacity = alpha == null ? 255 : 255 - (alpha[f] & 0xFF);
                g.setColor(new Color(opacity << 24 | rgb, true));
                triangle.reset();
                triangle.moveTo(left + x[a[f]] * scale, top + y[a[f]] * scale);
                triangle.lineTo(left + x[b[f]] * scale, top + y[b[f]] * scale);
                triangle.lineTo(left + x[c[f]] * scale, top + y[c[f]] * scale);
                triangle.closePath();
                g.fill(triangle);
            }
            g.dispose();

            // Each icon pixel the alpha-weighted mean of its SUPER x SUPER block, so edges don't darken.
            var px = big.getRGB(0, 0, width, height, null, 0, width);
            var icon = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
            for(int iy = 0; iy < HEIGHT; iy++){
                for(int ix = 0; ix < WIDTH; ix++){
                    int sa = 0, sr = 0, sg = 0, sb = 0;
                    for(int d = 0; d < SUPER * SUPER; d++){
                        int p = px[(iy * SUPER + d / SUPER) * width + ix * SUPER + d % SUPER], o = p >>> 24;
                        sa += o;
                        sr += (p >> 16 & 0xFF) * o;
                        sg += (p >> 8 & 0xFF) * o;
                        sb += (p & 0xFF) * o;
                    }
                    icon.setRGB(ix, iy, sa == 0 ? 0 : sa / (SUPER * SUPER) << 24 | sr / sa << 16 | sg / sa << 8 | sb / sa);
                }
            }
            return icon;
        };
    }

    /** The game's 16-bit colour (6 bits hue, 3 saturation, 7 lightness) as RGB, as its palette builds it. */
    static int rgb(int hsl){
        double hue = (hsl >> 10 & 63) / 64.0 + 0.0078125, saturation = (hsl >> 7 & 7) / 8.0 + 0.0625;
        double lightness = (hsl & 127) / 128.0;
        double q = lightness < 0.5 ? lightness * (1 + saturation) : lightness + saturation - lightness * saturation;
        double p = 2 * lightness - q;
        return channel(p, q, hue + 1 / 3.0) << 16 | channel(p, q, hue) << 8 | channel(p, q, hue - 1 / 3.0);
    }

    private static int channel(double p, double q, double t){
        t = t < 0 ? t + 1 : t > 1 ? t - 1 : t;
        double v = t < 1 / 6.0 ? p + (q - p) * 6 * t : t < 0.5 ? q : t < 2 / 3.0 ? p + (q - p) * (2 / 3.0 - t) * 6
            : p;
        return (int) min(255, round(pow(max(0, v), BRIGHTNESS) * 256));
    }

    private static int average(int x, int y, int z){
        int mean = 0;
        for(int shift = 0; shift < 24; shift += 8)
            mean |= ((x >> shift & 0xFF) + (y >> shift & 0xFF) + (z >> shift & 0xFF)) / 3 << shift;
        return mean;
    }
}
