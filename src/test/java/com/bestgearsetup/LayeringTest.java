package com.bestgearsetup;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.Test;

/**
 * Keeps the package dependencies pointing one way (see docs/architecture.md). Each package may use only the packages
 * and classes listed for it in {@link #ALLOWED}; "root" means the top-level package and "root.Options" one class in it.
 * The root package itself may use everything. A new package, or a new arrow, fails here until the table says so.
 */
public class LayeringTest
{
	private static final String BASE = "com.bestgearsetup";
	private static final Path SOURCES = Paths.get("src/main/java/com/bestgearsetup");
	private static final Map<String, Set<String>> ALLOWED = new HashMap<>();

	static
	{
		allow("data");
		allow("calc", "data");
		allow("account", "calc", "data", "root.Options");
		allow("live", "calc", "data", "root.Options");
		allow("supplies", "account", "calc", "data", "root.SearchResults");
		allow("bank", "account", "supplies", "calc", "data");
		allow("search", "account", "live", "supplies", "calc", "data", "ui.Sidebar", "ui.Messages",
			"root.Options", "root.Assumptions", "root.ConfigSettings", "root.SearchResults");
		allow("ui", "account", "supplies", "calc", "data", "root");
	}

	private static void allow(String pkg, String... targets)
	{
		ALLOWED.put(pkg, new HashSet<>(Arrays.asList(targets)));
	}

	/**
	 * An import, static import or fully-qualified name: optional sub-package (nested ones count as their first
	 * segment), then a class or {@code *}.
	 */
	private static final Pattern REFERENCE =
		Pattern.compile("com\\.bestgearsetup\\.(?:([a-z]\\w*)\\.(?:[a-z]\\w*\\.)*)?([A-Z]\\w*|\\*)");

	@Test
	public void packagesOnlyDependOnTheLayersBelowThem() throws IOException
	{
		List<String> offending = new ArrayList<>();
		List<Path> files;
		try (Stream<Path> walk = Files.walk(SOURCES))
		{
			files = walk.filter(p -> p.toString().endsWith(".java")).sorted().collect(Collectors.toList());
		}
		assertFalse("No sources under " + SOURCES.toAbsolutePath(), files.isEmpty());
		for (Path file : files)
		{
			Path dir = SOURCES.relativize(file).getParent();
			String pkg = dir == null ? "root" : dir.toString().replace('\\', '/').replace('/', '.');
			if (pkg.equals("root"))
			{
				continue;
			}
			Set<String> allowed = ALLOWED.get(pkg);
			if (allowed == null)
			{
				offending.add(SOURCES.relativize(file).toString().replace('\\', '/') + ": package " + pkg + " has no entry in LayeringTest.ALLOWED");
				continue;
			}
			for (String line : Files.readAllLines(file, StandardCharsets.UTF_8))
			{
				if (line.startsWith("package "))
				{
					continue;
				}
				Matcher m = REFERENCE.matcher(line);
				while (m.find())
				{
					String target = m.group(1) == null ? "root" : m.group(1);
					String type = m.group(2);
					if (!target.equals(pkg) && !allowed.contains(target) && !allowed.contains(target + "." + type))
					{
						String where = SOURCES.relativize(file).toString().replace('\\', '/');
						offending.add(where + " -> " + BASE + "." + (target.equals("root") ? "" : target + ".") + type);
					}
				}
			}
		}
		Collections.sort(offending);
		assertTrue("Dependencies outside the allowed layering (update LayeringTest.ALLOWED and docs/architecture.md only for "
			+ "a deliberate new arrow):\n" + String.join("\n", offending), offending.isEmpty());
	}
}
