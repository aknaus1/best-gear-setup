package com.bestgearsetup.ui;

import com.bestgearsetup.data.Summary;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.api.NPCComposition;
import net.runelite.client.callback.ClientThread;

/**
 * Monster pictures drawn from the game's own models, as {@code ItemManager} gives items theirs: the client has no
 * NPC image API, so the lit model is projected and its faces painted back to front, a few monsters per client frame.
 */
@Slf4j
public final class MonsterIcons
{
	public static final int WIDTH = 22;
	public static final int HEIGHT = 20;
	/** Drawn this many times larger, then scaled down, for smooth edges. */
	private static final int SUPER = 3;
	private static final int MARGIN = SUPER;
	private static final double YAW = Math.toRadians(25);
	private static final double PITCH = Math.toRadians(12);
	private static final double BRIGHTNESS = 0.8;
	private static final int PER_FRAME = 2;
	/** Frames a model may take to load before this lookup gives up (the next one asks again). */
	private static final int TRIES = 100;
	private static final int KEPT = 400;
	/** A monster without a model: it has no picture. */
	private static final BufferedImage NONE = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);

	private final Client client;
	private final ClientThread clientThread;
	/** EDT: drawn pictures by NPC id, least recent first. */
	private final Map<Integer, BufferedImage> drawn = new LinkedHashMap<Integer, BufferedImage>(64, 0.75f, true)
	{
		@Override
		protected boolean removeEldestEntry(Map.Entry<Integer, BufferedImage> eldest)
		{
			return size() > KEPT;
		}
	};
	/** EDT: what to run once an id's picture is drawn. */
	private final Map<Integer, Set<Runnable>> waiting = new HashMap<>();
	/** An id, then the tries it has left. */
	private final ConcurrentLinkedDeque<int[]> queue = new ConcurrentLinkedDeque<>();
	private final AtomicBoolean running = new AtomicBoolean();
	private volatile boolean stopped;

	public MonsterIcons(Client client, ClientThread clientThread)
	{
		this.client = client;
		this.clientThread = clientThread;
	}

	/**
	 * EDT: the monster's picture, or null while it isn't drawn; {@code onReady} then runs on the EDT once it is, and
	 * never for a monster without a model.
	 */
	public BufferedImage get(Summary monster, Runnable onReady)
	{
		int id = monster == null ? 0 : monster.getId() > 0 ? monster.getId() : monster.getIds().get(0);
		BufferedImage image = drawn.get(id);
		if (image != null || id <= 0 || stopped)
		{
			return image == NONE ? null : image;
		}
		Set<Runnable> ready = waiting.get(id);
		if (ready == null)
		{
			ready = new LinkedHashSet<>();
			waiting.put(id, ready);
			queue.add(new int[]{id, TRIES});
			if (running.compareAndSet(false, true))
			{
				clientThread.invokeLater(this::step);
			}
		}
		if (onReady != null)
		{
			ready.add(onReady);
		}
		return null;
	}

	/** Stops drawing; pictures already shown stay. */
	public void stop()
	{
		stopped = true;
		queue.clear();
	}

	/** Client thread, once a frame while requests wait: draws a few; true (done) once none are left. */
	private boolean step()
	{
		// Before the login screen the game's cache has no models to give.
		if (!stopped && client.getGameState().getState() < GameState.LOGIN_SCREEN.getState())
		{
			return false;
		}
		for (int i = 0; i < PER_FRAME && !stopped; i++)
		{
			int[] request = queue.poll();
			if (request == null)
			{
				break;
			}
			BufferedImage image;
			try
			{
				image = draw(request[0]);
			}
			catch (RuntimeException e)
			{
				log.debug("Monster picture for {} failed", request[0], e);
				image = NONE;
			}
			if (image == null && --request[1] > 0)
			{
				queue.add(request);
			}
			else
			{
				finish(request[0], image);
			}
		}
		if (!queue.isEmpty() && !stopped)
		{
			return false;
		}
		running.set(false);
		// A request added after the queue was found empty, but before running was cleared, still gets drawn.
		return queue.isEmpty() || stopped || !running.compareAndSet(false, true);
	}

	private void finish(int id, BufferedImage image)
	{
		SwingUtilities.invokeLater(() ->
		{
			Set<Runnable> ready = waiting.remove(id);
			if (image != null)
			{
				drawn.put(id, image);
			}
			if (image != null && image != NONE && ready != null)
			{
				ready.forEach(Runnable::run);
			}
		});
	}

	/** Client thread: the NPC's picture, NONE if it has no model, or null while a model is still loading. */
	private BufferedImage draw(int id)
	{
		NPCComposition npc = withModel(client.getNpcDefinition(id));
		if (npc == null)
		{
			return NONE;
		}
		int[] models = npc.getModels();
		ModelData[] parts = new ModelData[models.length];
		for (int i = 0; i < models.length; i++)
		{
			parts[i] = client.loadModelData(models[i]);
			if (parts[i] == null)
			{
				return null;
			}
		}
		// Copied before recolouring: the loaded parts are the client's cached models.
		ModelData data = (parts.length == 1 ? parts[0] : client.mergeModels(parts)).cloneColors();
		short[] find = npc.getColorToReplace();
		short[] replace = npc.getColorToReplaceWith();
		if (find != null && replace != null)
		{
			for (int i = 0; i < Math.min(find.length, replace.length); i++)
			{
				data = data.recolor(find[i], replace[i]);
			}
		}
		// The light the game gives NPCs.
		Model model = data.light(64, 850, -30, -50, -30);
		BufferedImage image = render(model, npc.getWidthScale(), npc.getHeightScale(), YAW, PITCH);
		return image == null ? NONE : image;
	}

	/** The composition itself, or for an NPC that changes form, its current form or else the first with a model. */
	private NPCComposition withModel(NPCComposition npc)
	{
		if (npc == null || npc.getConfigs() == null)
		{
			return hasModel(npc) ? npc : null;
		}
		NPCComposition now = null;
		try
		{
			now = npc.transform();
		}
		catch (RuntimeException e)
		{
			// Logged out, the varbits that pick the form aren't there.
		}
		if (hasModel(now))
		{
			return now;
		}
		for (int form : npc.getConfigs())
		{
			NPCComposition other = form < 0 ? null : client.getNpcDefinition(form);
			if (hasModel(other))
			{
				return other;
			}
		}
		return hasModel(npc) ? npc : null;
	}

	private static boolean hasModel(NPCComposition npc)
	{
		return npc != null && npc.getModels() != null && npc.getModels().length > 0;
	}

	/**
	 * Paints a lit model, turned to show one side and seen from above by these angles, scaled to fit the icon; null
	 * if it has no visible face.
	 */
	static BufferedImage render(Model model, int widthScale, int heightScale, double yaw, double pitch)
	{
		int count = model.getVerticesCount();
		float[] vx = model.getVerticesX();
		float[] vy = model.getVerticesY();
		float[] vz = model.getVerticesZ();
		double wide = widthScale > 0 ? widthScale / 128.0 : 1;
		double tall = heightScale > 0 ? heightScale / 128.0 : 1;
		double cy = Math.cos(yaw);
		double sy = Math.sin(yaw);
		double cp = Math.cos(pitch);
		double sp = Math.sin(pitch);
		// Scene axes: x east, y down, z north; a model faces south, so the viewer stands south looking north.
		double[] x = new double[count];
		double[] y = new double[count];
		double[] z = new double[count];
		for (int i = 0; i < count; i++)
		{
			double ex = vx[i] * wide;
			double ey = vy[i] * tall;
			double ez = vz[i] * wide;
			double tz = -ex * sy + ez * cy;
			x[i] = ex * cy + ez * sy;
			y[i] = ey * cp - tz * sp;
			z[i] = ey * sp + tz * cp;
		}

		int faces = model.getFaceCount();
		int[] a = model.getFaceIndices1();
		int[] b = model.getFaceIndices2();
		int[] c = model.getFaceIndices3();
		int[] c1 = model.getFaceColors1();
		int[] c2 = model.getFaceColors2();
		int[] c3 = model.getFaceColors3();
		byte[] alpha = model.getFaceTransparencies();
		short[] textures = model.getFaceTextures();
		List<Integer> shown = new ArrayList<>();
		double minX = Double.MAX_VALUE;
		double maxX = -Double.MAX_VALUE;
		double minY = Double.MAX_VALUE;
		double maxY = -Double.MAX_VALUE;
		for (int f = 0; f < faces; f++)
		{
			if (c3[f] == -2 || alpha != null && (alpha[f] & 0xFF) >= 250)
			{
				continue;
			}
			shown.add(f);
			for (int v : new int[]{a[f], b[f], c[f]})
			{
				minX = Math.min(minX, x[v]);
				maxX = Math.max(maxX, x[v]);
				minY = Math.min(minY, y[v]);
				maxY = Math.max(maxY, y[v]);
			}
		}
		if (shown.isEmpty())
		{
			return null;
		}

		int width = WIDTH * SUPER;
		int height = HEIGHT * SUPER;
		double scale = Math.min((width - 2 * MARGIN) / Math.max(1, maxX - minX),
			(height - 2 * MARGIN) / Math.max(1, maxY - minY));
		double left = (width - (maxX - minX) * scale) / 2 - minX * scale;
		double top = (height - (maxY - minY) * scale) / 2 - minY * scale;

		// Far faces first, so nearer ones cover them.
		Integer[] order = shown.toArray(new Integer[0]);
		double[] depth = new double[faces];
		for (int f : order)
		{
			depth[f] = z[a[f]] + z[b[f]] + z[c[f]];
		}
		Arrays.sort(order, (p, q) -> Double.compare(depth[q], depth[p]));

		BufferedImage big = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = big.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		Path2D.Double triangle = new Path2D.Double();
		for (int f : order)
		{
			boolean textured = textures != null && textures[f] != -1;
			// A textured face's lit colour is its lightness alone: drawn as a grey of that lightness.
			int rgb = textured ? rgb(Math.max(0, Math.min(127, c1[f])))
				: c3[f] == -1 ? rgb(c1[f]) : average(rgb(c1[f]), rgb(c2[f]), rgb(c3[f]));
			int opacity = alpha == null ? 255 : 255 - (alpha[f] & 0xFF);
			g.setColor(new Color(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, opacity));
			triangle.reset();
			triangle.moveTo(left + x[a[f]] * scale, top + y[a[f]] * scale);
			triangle.lineTo(left + x[b[f]] * scale, top + y[b[f]] * scale);
			triangle.lineTo(left + x[c[f]] * scale, top + y[c[f]] * scale);
			triangle.closePath();
			g.fill(triangle);
		}
		g.dispose();

		BufferedImage icon = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
		Graphics2D small = icon.createGraphics();
		small.drawImage(big.getScaledInstance(WIDTH, HEIGHT, Image.SCALE_AREA_AVERAGING), 0, 0, null);
		small.dispose();
		return icon;
	}

	/** The game's 16-bit colour (6 bits hue, 3 saturation, 7 lightness) as RGB, as its palette builds it. */
	static int rgb(int hsl)
	{
		double hue = (hsl >> 10 & 63) / 64.0 + 0.0078125;
		double saturation = (hsl >> 7 & 7) / 8.0 + 0.0625;
		double lightness = (hsl & 127) / 128.0;
		double q = lightness < 0.5 ? lightness * (1 + saturation) : lightness + saturation - lightness * saturation;
		double p = 2 * lightness - q;
		return channel(p, q, hue + 1 / 3.0) << 16 | channel(p, q, hue) << 8 | channel(p, q, hue - 1 / 3.0);
	}

	private static int channel(double p, double q, double t)
	{
		t = t < 0 ? t + 1 : t > 1 ? t - 1 : t;
		double v = t < 1 / 6.0 ? p + (q - p) * 6 * t
			: t < 0.5 ? q
			: t < 2 / 3.0 ? p + (q - p) * (2 / 3.0 - t) * 6
			: p;
		return (int) Math.min(255, Math.round(Math.pow(Math.max(0, v), BRIGHTNESS) * 256));
	}

	private static int average(int x, int y, int z)
	{
		int r = ((x >> 16 & 0xFF) + (y >> 16 & 0xFF) + (z >> 16 & 0xFF)) / 3;
		int g = ((x >> 8 & 0xFF) + (y >> 8 & 0xFF) + (z >> 8 & 0xFF)) / 3;
		int b = ((x & 0xFF) + (y & 0xFF) + (z & 0xFF)) / 3;
		return r << 16 | g << 8 | b;
	}
}
