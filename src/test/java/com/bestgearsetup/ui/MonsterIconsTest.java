package com.bestgearsetup.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.bestgearsetup.data.Summary;
import java.awt.image.BufferedImage;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Model;
import net.runelite.api.ModelData;
import net.runelite.api.NPCComposition;
import net.runelite.client.callback.ClientThread;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

/** Drawing a monster's picture from a lit model. */
public class MonsterIconsTest
{
	private static final int RED = 7 << 7 | 64;
	private static final int BLUE = 42 << 10 | 7 << 7 | 64;

	@Test
	public void gameColoursConvertToRgb()
	{
		assertEquals(0, MonsterIcons.rgb(0));
		int red = MonsterIcons.rgb(RED);
		assertTrue((red >> 16 & 0xFF) > 2 * (red >> 8 & 0xFF) && (red >> 16 & 0xFF) > 2 * (red & 0xFF));
		int blue = MonsterIcons.rgb(BLUE);
		assertTrue((blue & 0xFF) > 2 * (blue >> 16 & 0xFF) && (blue & 0xFF) > 2 * (blue >> 8 & 0xFF));
	}

	@Test
	public void nearerFacesCoverFartherOnesWhateverTheirOrder()
	{
		// The same triangle twice: blue nearer the viewer (south, -z), red behind it, listed first.
		Model model = model(new float[]{100, 100, 100, -100, -100, -100}, new int[]{RED, BLUE}, new int[]{-1, -1});
		BufferedImage image = MonsterIcons.read(model, 128, 128, 0, 0).get();
		assertNotNull(image);
		assertEquals(MonsterIcons.WIDTH, image.getWidth());
		assertEquals(MonsterIcons.HEIGHT, image.getHeight());
		int blue = 0;
		int red = 0;
		for (int x = 0; x < image.getWidth(); x++)
		{
			for (int y = 0; y < image.getHeight(); y++)
			{
				int argb = image.getRGB(x, y);
				if ((argb >>> 24) > 200)
				{
					blue += (argb & 0xFF) > (argb >> 16 & 0xFF) ? 1 : 0;
					red += (argb >> 16 & 0xFF) > (argb & 0xFF) ? 1 : 0;
				}
			}
		}
		assertTrue("the blue face shows", blue > 30);
		assertEquals("the red face is hidden behind it", 0, red);
	}

	@Test
	public void hiddenFacesAreNotDrawn()
	{
		Model model = model(new float[6], new int[]{BLUE, RED}, new int[]{-2, -2});
		assertNull(MonsterIcons.read(model, 128, 128, 0, 0).get());
	}

	/** One model draw serves everyone who asked, each told once on the Swing thread, and the picture is kept. */
	@Test
	public void aPictureIsDrawnOnceOnTheClientThreadAndKept() throws Exception
	{
		Client client = mock(Client.class);
		ClientThread clientThread = mock(ClientThread.class);
		NPCComposition npc = mock(NPCComposition.class);
		ModelData data = mock(ModelData.class);
		Model lit = model(new float[6], new int[]{BLUE, BLUE}, new int[]{-1, -1});
		when(client.getGameState()).thenReturn(GameState.STARTING, GameState.LOGIN_SCREEN);
		when(client.getNpcDefinition(5)).thenReturn(npc);
		when(npc.getModels()).thenReturn(new int[]{9});
		when(client.loadModelData(9)).thenReturn(data);
		when(data.cloneColors()).thenReturn(data);
		when(data.light(64, 850, -30, -50, -30)).thenReturn(lit);
		MonsterIcons icons = new MonsterIcons(client, clientThread, Runnable::run);
		Summary monster = new Summary();
		monster.setId(5);
		int[] told = new int[1];
		Runnable ready = () -> told[0]++;
		SwingUtilities.invokeAndWait(() ->
		{
			assertNull(icons.get(monster, ready));
			assertNull(icons.get(monster, ready));
			assertNull("no monster, no picture", icons.get(null, ready));
		});
		ArgumentCaptor<BooleanSupplier> step = ArgumentCaptor.forClass(BooleanSupplier.class);
		verify(clientThread, times(1)).invokeLater(step.capture());
		assertFalse("waits for the game's cache", step.getValue().getAsBoolean());
		assertTrue(step.getValue().getAsBoolean());
		SwingUtilities.invokeAndWait(() ->
		{
			assertEquals(1, told[0]);
			assertNotNull(icons.get(monster, ready));
		});
		verify(client, times(1)).loadModelData(anyInt());
	}

	/** The client thread only reads the model; painting waits for the painter, and a failing callback stops no other. */
	@Test
	public void paintingLeavesTheClientThreadAndOneFailingCallbackStopsNoOther() throws Exception
	{
		Client client = client(mock(ModelData.class));
		ClientThread clientThread = mock(ClientThread.class);
		java.util.List<Runnable> painting = new java.util.ArrayList<>();
		MonsterIcons icons = new MonsterIcons(client, clientThread, painting::add);
		Summary monster = new Summary();
		monster.setId(5);
		int[] told = new int[1];
		SwingUtilities.invokeAndWait(() ->
		{
			icons.get(monster, () ->
			{
				throw new IllegalStateException("another plugin's");
			});
			icons.get(monster, () -> told[0]++);
		});
		assertTrue(step(clientThread).getAsBoolean());
		assertEquals(1, painting.size());
		SwingUtilities.invokeAndWait(() -> assertEquals("not painted yet", 0, told[0]));
		painting.get(0).run();
		SwingUtilities.invokeAndWait(() ->
		{
			assertEquals(1, told[0]);
			assertNotNull(icons.get(monster, null));
		});
	}

	/** A model that never loads is given up on once, and kept as having no picture rather than asked for again. */
	@Test
	public void aModelThatNeverLoadsIsKeptAsMissing() throws Exception
	{
		Client client = client(null);
		ClientThread clientThread = mock(ClientThread.class);
		MonsterIcons icons = new MonsterIcons(client, clientThread, Runnable::run);
		Summary monster = new Summary();
		monster.setId(5);
		int[] told = new int[1];
		SwingUtilities.invokeAndWait(() -> assertNull(icons.get(monster, () -> told[0]++)));
		BooleanSupplier step = step(clientThread);
		int frames = 1;
		while (!step.getAsBoolean())
		{
			assertTrue("gives up", ++frames <= 200);
		}
		SwingUtilities.invokeAndWait(() ->
		{
			assertNull(icons.get(monster, () -> told[0]++));
			assertEquals("never told", 0, told[0]);
		});
		verify(clientThread, times(1)).invokeLater(org.mockito.ArgumentMatchers.any(BooleanSupplier.class));
		verify(client, times(100)).loadModelData(anyInt());
	}

	/** A client whose NPC 5 has model 9, loading as this (null: never), lit as one visible face. */
	private static Client client(ModelData data)
	{
		Client client = mock(Client.class);
		NPCComposition npc = mock(NPCComposition.class);
		when(client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);
		when(client.getNpcDefinition(5)).thenReturn(npc);
		when(npc.getModels()).thenReturn(new int[]{9});
		when(client.loadModelData(9)).thenReturn(data);
		if (data != null)
		{
			Model lit = model(new float[6], new int[]{BLUE, BLUE}, new int[]{-1, -1});
			when(data.cloneColors()).thenReturn(data);
			when(data.light(64, 850, -30, -50, -30)).thenReturn(lit);
		}
		return client;
	}

	private static BooleanSupplier step(ClientThread clientThread)
	{
		ArgumentCaptor<BooleanSupplier> step = ArgumentCaptor.forClass(BooleanSupplier.class);
		verify(clientThread).invokeLater(step.capture());
		return step.getValue();
	}

	/** Two faces over vertices 0-2 and 3-5 at these depths, each one colour (or hidden, by its third colour). */
	private static Model model(float[] z, int[] colours, int[] third)
	{
		Model model = mock(Model.class);
		when(model.getVerticesCount()).thenReturn(6);
		when(model.getVerticesX()).thenReturn(new float[]{-50, 50, 0, -50, 50, 0});
		when(model.getVerticesY()).thenReturn(new float[]{-50, -50, 50, -50, -50, 50});
		when(model.getVerticesZ()).thenReturn(z);
		when(model.getFaceCount()).thenReturn(2);
		when(model.getFaceIndices1()).thenReturn(new int[]{0, 3});
		when(model.getFaceIndices2()).thenReturn(new int[]{1, 4});
		when(model.getFaceIndices3()).thenReturn(new int[]{2, 5});
		when(model.getFaceColors1()).thenReturn(colours);
		when(model.getFaceColors2()).thenReturn(colours);
		when(model.getFaceColors3()).thenReturn(third);
		return model;
	}
}
