package com.bestgearsetup.ui;

import com.bestgearsetup.data.Names;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.regex.Pattern;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class MessagesTest
{
	@Test
	public void allBundledMessagesAreReferencedAndPresent() throws IOException
	{
		var keys = new HashSet<String>();
		var calls = Pattern.compile("\\bmsg\\(\"([A-Za-z0-9]+)\"\\)");
		try (var files = Files.walk(Path.of("src/main/java")))
		{
			for (var file : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".java"))::iterator)
			{
				var matcher = calls.matcher(Files.readString(file));
				while (matcher.find())
				{
					var key = matcher.group(1);
					keys.add(key);
					assertFalse(key, Messages.msg(key).isBlank());
				}
			}
		}
		assertEquals(Names.load("/com/bestgearsetup/messages.json").keySet(), keys);
	}
}
