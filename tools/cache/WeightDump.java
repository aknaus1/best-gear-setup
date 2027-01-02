import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;
import net.runelite.cache.ConfigType;
import net.runelite.cache.IndexType;
import net.runelite.cache.ItemManager;
import net.runelite.cache.fs.Store;

/**
 * From the project root, with RuneLite's cache jar and its runtime dependencies on the classpath:
 * java -cp <classpath> tools/cache/WeightDump.java <copy-of-game-cache>
 * Run after regenerating wiki-gamedata.json.gz to include newly catalogued items and variants.
 */
public class WeightDump
{
	private static final Path DATA = Path.of("src/main/resources/com/bestgearsetup");
	// The snapshot includes both the carried and worn ids for the two Agility capes.
	private static final Map<Integer, Integer> WORN = Map.of(9771, 13340, 9772, 13341);

	public static void main(String[] args) throws Exception
	{
		Gson gson = new GsonBuilder().setPrettyPrinting().create();
		JsonObject data;
		try (var stream = new GZIPInputStream(Files.newInputStream(DATA.resolve("wiki-gamedata.json.gz")));
			var reader = new InputStreamReader(stream, StandardCharsets.UTF_8))
		{
			data = gson.fromJson(reader, JsonObject.class);
		}
		Map<Integer, Integer> grams = new TreeMap<>();
		try (Store store = new Store(new File(args[0])))
		{
			store.load();
			ItemManager items = new ItemManager(store);
			items.load();
			var archive = store.getIndex(IndexType.CONFIGS).getArchive(ConfigType.ITEM.getId());
			System.out.printf("Item archive revision %d, CRC %08x%n", archive.getRevision(), archive.getCrc());
			add(grams, items, data.getAsJsonArray("weapons"));
			for (var group : data.getAsJsonObject("equipment").entrySet())
			{
				add(grams, items, group.getValue().getAsJsonArray());
			}
		}
		Files.writeString(DATA.resolve("weights.json"), gson.toJson(grams) + "\n");
		System.out.println("Equipment ids: " + grams.size());
	}

	private static void add(Map<Integer, Integer> grams, ItemManager items, JsonArray gear)
	{
		for (JsonElement entry : gear)
		{
			JsonObject item = entry.getAsJsonObject();
			add(grams, items, item.get("id").getAsInt());
			for (JsonElement variant : item.getAsJsonArray("variants"))
			{
				add(grams, items, variant.getAsInt());
			}
		}
	}

	private static void add(Map<Integer, Integer> grams, ItemManager items, int id)
	{
		// RuneLite's ItemLoader zeros stackables and preserves signed grams for weight-reducing gear.
		var definition = items.getItem(WORN.getOrDefault(id, id));
		if (definition == null)
		{
			throw new IllegalArgumentException("Missing cache definition for equipment id " + id);
		}
		grams.put(id, definition.weight);
	}
}
