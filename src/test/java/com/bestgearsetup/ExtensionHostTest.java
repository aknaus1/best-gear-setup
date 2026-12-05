package com.bestgearsetup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import com.bestgearsetup.account.AccountInternals;
import com.bestgearsetup.account.OwnedItems;
import com.bestgearsetup.bank.BankButton;
import com.bestgearsetup.bank.BankView;
import com.bestgearsetup.calc.Lock;
import com.bestgearsetup.calc.SearchMode;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.ui.PanelInternals;
import com.bestgearsetup.ui.Sidebar;
import com.bestgearsetup.ui.Theme;
import java.awt.Color;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Test;

/** Another plugin's panel hosted in the sidebar, and the account snapshot it can subscribe to. */
public class ExtensionHostTest
{
	/** What the plugin posted, in order. */
	private final List<PluginMessage> posted = new ArrayList<>();
	private final Map<String, String> settings = new HashMap<>();

	private BestGearSetupPlugin plugin() throws Exception
	{
		BestGearSetupPlugin plugin = new BestGearSetupPlugin()
		{
			@Override public net.runelite.client.config.ConfigDescriptor getConfigDescriptor()
			{ return ConfigItemsForTests.descriptor(); }
			@Override public Map<Slot, Lock> getLocks() { return Collections.emptyMap(); }
			@Override public Set<Integer> getExcluded() { return Collections.singleton(4151); }
		};
		plugin.config = new Options()
		{
			@Override public SearchMode mode() { return SearchMode.valueOf(settings.getOrDefault("mode", "OWNED_ONLY")); }
			@Override public String budget() { return settings.getOrDefault("budget", "50m"); }
			@Override public String locks() { return "WEAPON:4151"; }
		};
		com.bestgearsetup.data.OwnershipRules.init(net.runelite.http.api.RuneLiteAPI.GSON);
		plugin.ownedItems = new OwnedItems(null, null);
		plugin.clientToolbar = mock(ClientToolbar.class);
		plugin.clientThread = new ClientThread()
		{
			@Override public void invoke(Runnable runnable) { runnable.run(); }
			@Override public void invokeLater(Runnable runnable) { runnable.run(); }
		};
		plugin.eventBus = new EventBus()
		{
			@Override public void post(Object event)
			{
				if (event instanceof PluginMessage) { posted.add((PluginMessage) event); }
			}
			@Override public void unregister(Object object) { }
		};
		Sidebar[] panels = new Sidebar[1];
		SwingUtilities.invokeAndWait(() -> panels[0] = new Sidebar(plugin, plugin.config, null, null, null));
		plugin.panel = panels[0];
		return plugin;
	}

	private static void send(BestGearSetupPlugin plugin, String name, Object... keysAndValues) throws Exception
	{
		Map<String, Object> data = new HashMap<>();
		for (int i = 0; i < keysAndValues.length; i += 2)
		{
			data.put((String) keysAndValues[i], keysAndValues[i + 1]);
		}
		plugin.onPluginMessage(new PluginMessage("bestgearsetup", name, data));
		SwingUtilities.invokeAndWait(() -> {});
	}

	private static JButton button(BestGearSetupPlugin plugin)
	{
		return (JButton) PanelInternals.named(plugin.panel, "extensionButton");
	}

	/** The client refuses to start a plugin whose subscriber isn't named after its event. */
	@Test
	public void theEventBusAcceptsThePluginsSubscribers()
	{
		new EventBus().register(new BestGearSetupPlugin());
	}

	@Test
	public void anOfferedPanelGetsAnEditorAndButtonUntilWithdrawn() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		assertFalse(button(plugin).isVisible());
		JPanel fights = new JPanel();
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", fights);
		assertTrue(button(plugin).isVisible());
		assertEquals("Fights", button(plugin).getText());
		assertSame(PanelInternals.named(plugin.panel, "extensionEditor"), SwingUtilities.getAncestorNamed("extensionEditor", fights));
		assertEquals(1, posted.size());
		assertEquals("bestgearsetupfights", posted.get(0).getNamespace());
		assertEquals("hosted", posted.get(0).getName());
		assertEquals(Collections.singletonMap("version", 1), posted.get(0).getData());

		// Offered again (after "ready"): the new component replaces the old one.
		JPanel again = new JPanel();
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", again);
		assertNull(fights.getParent());
		assertTrue(SwingUtilities.isDescendingFrom(again, plugin.panel));
		assertEquals(2, posted.size());

		// Opened, then withdrawn: back on the results, with no button.
		SwingUtilities.invokeAndWait(button(plugin)::doClick);
		assertTrue(PanelInternals.named(plugin.panel, "extensionEditor").isVisible());
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights");
		assertFalse(button(plugin).isVisible());
		assertNull(again.getParent());
		assertTrue(PanelInternals.named(plugin.panel, "resultsScroll").isVisible());
		assertEquals(2, posted.size());
	}

	@Test
	public void hostedIsSaidBeforeThePanelIsShownAndThemed() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		JPanel fights = new JPanel();
		boolean[] shownWhenTold = {true};
		plugin.eventBus = new EventBus()
		{
			@Override public void post(Object event)
			{
				shownWhenTold[0] = SwingUtilities.isDescendingFrom(fights, plugin.panel);
			}
		};
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", fights);
		assertFalse("the extension rebuilds for its new place before the theme is applied", shownWhenTold[0]);
		assertTrue(SwingUtilities.isDescendingFrom(fights, plugin.panel));
	}

	@Test
	public void theHostedPanelIsThemedAgainWhenItAsksSoNestedRebuildsMatch() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		JPanel fights = new JPanel();
		JPanel result = new JPanel();
		fights.add(result);
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", fights);
		Theme.setCustom("{\"well\": \"#654321\"}");
		Theme.use(Theme.CUSTOM);
		try
		{
			// A plan finishing adds to a panel two levels down: no container event reaches the host.
			JPanel row = new JPanel();
			row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			SwingUtilities.invokeAndWait(() -> result.add(row));
			send(plugin, "restyle", "version", 1, "id", "other");
			assertEquals("only the hosted extension may ask", ColorScheme.DARKER_GRAY_COLOR, row.getBackground());
			send(plugin, "restyle", "version", 1, "id", "bestgearsetupfights");
			assertEquals(new Color(0x654321), row.getBackground());

			// Withdrawn: a late request themes nothing.
			send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights");
			JPanel late = new JPanel();
			late.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			SwingUtilities.invokeAndWait(() -> result.add(late));
			send(plugin, "restyle", "version", 1, "id", "bestgearsetupfights");
			assertEquals(ColorScheme.DARKER_GRAY_COLOR, late.getBackground());
		}
		finally
		{
			Theme.use(Theme.CLASSIC);
			Theme.setCustom("");
		}
	}

	@Test
	public void startingPostsReadyAndStoppingHandsThePanelBack() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		plugin.onPluginChanged(new PluginChanged(plugin, true));
		assertTrue(posted.stream().anyMatch(m -> "bestgearsetup".equals(m.getNamespace()) && "ready".equals(m.getName())));
		posted.clear();
		JPanel fights = new JPanel();
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", fights);
		posted.clear();

		set(plugin, "overlayManager", mock(OverlayManager.class));
		set(plugin, "bankView", mock(BankView.class));
		set(plugin, "bankButton", mock(BankButton.class));
		plugin.storedItemsBridge = mock(com.bestgearsetup.account.StoredItemsBridge.class);
		plugin.executor = mock(ExecutorService.class);
		Sidebar panel = plugin.panel;
		SwingUtilities.invokeAndWait(plugin::shutDown);
		assertNull(fights.getParent());
		assertFalse(SwingUtilities.isDescendingFrom(fights, panel));
		assertEquals(1, posted.size());
		assertEquals("bestgearsetupfights", posted.get(0).getNamespace());
		assertEquals("unhosted", posted.get(0).getName());
		assertEquals(Collections.singletonMap("version", 1), posted.get(0).getData());
	}

	@Test
	public void subscribersAreForgottenWhenTheyWithdrawOrThePluginStops() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		send(plugin, "account", "version", 1, "reply", "another");
		// Withdrawing forgets the subscription even when the panel was never hosted.
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights");
		posted.clear();
		plugin.onConfigChanged(changed(Options.BUDGET_KEY));
		assertEquals(1, posted.size());
		assertEquals("another", posted.get(0).getNamespace());

		set(plugin, "overlayManager", mock(OverlayManager.class));
		set(plugin, "bankView", mock(BankView.class));
		set(plugin, "bankButton", mock(BankButton.class));
		plugin.storedItemsBridge = mock(com.bestgearsetup.account.StoredItemsBridge.class);
		plugin.executor = mock(ExecutorService.class);
		SwingUtilities.invokeAndWait(plugin::shutDown);
		Field replies = BestGearSetupPlugin.class.getDeclaredField("accountReplies");
		replies.setAccessible(true);
		assertTrue(((Set<?>) replies.get(plugin)).isEmpty());
	}

	@Test
	public void theAccountSnapshotIsSentOnRequestAndWhenItsSettingsChange() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		Map<Integer, Long> bank = new HashMap<>();
		bank.put(4151, 1L);
		bank.put(995, 2_000_000L);
		AccountInternals.setBank(plugin.ownedItems, bank);
		plugin.ownedItems.rebuild();

		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		assertEquals(1, posted.size());
		PluginMessage answer = posted.get(0);
		assertEquals("bestgearsetupfights", answer.getNamespace());
		assertEquals("account", answer.getName());
		Map<String, Object> data = answer.getData();
		assertEquals(1, data.get("version"));
		assertEquals(bank, data.get("owned"));
		assertEquals("OWNED_ONLY", data.get("mode"));
		assertEquals(50_000_000L, data.get("budget"));
		assertEquals("WEAPON:4151", data.get("locks"));
		assertEquals(Collections.singletonList(4151), new ArrayList<>((Collection<?>) data.get("excluded")));
		// A copy: changing it changes nothing here.
		((Map<Integer, Long>) data.get("owned")).clear();
		assertEquals(bank, plugin.ownedItems.quantitySnapshot());

		// A subscriber hears about the settings it was sent, not others.
		settings.put("budget", "1m");
		plugin.onConfigChanged(changed(Options.BUDGET_KEY));
		plugin.onConfigChanged(changed("killsPerTrip"));
		assertEquals(2, posted.size());
		assertEquals(1_000_000L, posted.get(1).getData().get("budget"));

		// Inventory + equipped only sends what that mode searches: nothing is carried here.
		settings.put("mode", "INVENTORY_ONLY");
		plugin.onConfigChanged(changed(Options.MODE_KEY));
		assertEquals(3, posted.size());
		assertEquals("INVENTORY_ONLY", posted.get(2).getData().get("mode"));
		assertEquals(Collections.emptyMap(), posted.get(2).getData().get("owned"));
	}

	@Test
	public void unknownVersionsAndWrongTypesAreIgnored() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		JPanel fights = new JPanel();
		send(plugin, "extension", "version", 2, "id", "x", "title", "Fights", "component", fights);
		send(plugin, "extension", "id", "x", "title", "Fights", "component", fights);
		send(plugin, "extension", "version", 1L, "id", "x", "title", "Fights", "component", fights);
		send(plugin, "extension", "version", 1, "id", 7, "title", "Fights", "component", fights);
		send(plugin, "extension", "version", 1, "id", "x", "component", fights);
		send(plugin, "extension", "version", 1, "id", "x", "title", "Fights", "component", "not a component");
		send(plugin, "account", "version", 1, "reply", 7);
		send(plugin, "account", "version", 2, "reply", "x");
		// Withdrawing a panel that isn't hosted does nothing.
		send(plugin, "extension", "version", 1, "id", "x", "title", "Fights");
		plugin.onPluginMessage(new PluginMessage("other", "extension",
			Map.of("version", 1, "id", "x", "title", "Fights", "component", fights)));
		SwingUtilities.invokeAndWait(() -> {});
		assertFalse(button(plugin).isVisible());
		assertNull(fights.getParent());
		assertTrue(posted.isEmpty());
	}

	private static ConfigChanged changed(String key)
	{
		ConfigChanged event = new ConfigChanged();
		event.setGroup(Options.GROUP);
		event.setKey(key);
		return event;
	}

	private static void set(Object target, String name, Object value) throws Exception
	{
		Field field = BestGearSetupPlugin.class.getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}
}
