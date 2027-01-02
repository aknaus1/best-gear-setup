package com.bestgearsetup.parity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Monsters;
import com.bestgearsetup.data.Summary;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.function.Function;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Each NPC id rule moved into monster-ids.json must answer exactly as its hand-written original did, for every id
 * and for every Wiki monster and name variant the rules test.
 */
public class MonsterIdsParityTest
{
	private static final int LAST_ID = 40_000;
	private static final List<String> NAMES = Arrays.asList("", "dusk", "verzik vitur", "verzik vitur (phase 1)",
		"verzik vitur (phase 2)", "nightmare totem", "phosani's nightmare totem", "aviansie", "reanimated aviansie",
		"abyssal portal", "deathly ranger", "vespula", "vespine soldier", "great olm", "great olm (mage hand)",
		"great olm (head)", "tekton", "ice demon", "fragment of seren", "kree'arra", "entry", "story", "normal", "hard");
	private static List<Monster> monsters;

	@BeforeClass
	public static void load() throws Exception
	{
		Monsters wiki = Monsters.get(RuneLiteAPI.GSON);
		monsters = new ArrayList<>();
		for (Summary summary : wiki.getSummaries())
		{
			Monster m = wiki.monster(summary.getName());
			if (m != null)
			{
				monsters.add(m);
			}
		}
		assertTrue("Wiki monsters loaded", monsters.size() > 1_000);
	}

	private static void sameIds(String key, IntPredicate was)
	{
		int[] ids = CalcInternals.ids(key);
		Monster m = new Monster();
		for (int id = -1; id <= LAST_ID; id++)
		{
			m.setId(id);
			assertEquals(key + ": " + id, was.test(id), CalcInternals.in(ids, m));
		}
	}

	/** The rule on every Wiki monster, then on every id under each name the rules match. */
	private static void same(String rule, Function<Monster, Object> was, Function<Monster, Object> now)
	{
		for (Monster m : monsters)
		{
			assertEquals(rule + ": " + m.getName() + " " + m.getId(), was.apply(m), now.apply(m));
		}
		for (String name : NAMES)
		{
			Monster m = new Monster();
			m.setName(name);
			for (int id = -1; id <= LAST_ID; id++)
			{
				m.setId(id);
				assertEquals(rule + ": " + name + " " + id, was.apply(m), now.apply(m));
			}
		}
	}

	@Test
	public void idListsMatchTheOriginalExpressions()
	{
		sameIds("tekton", id -> id == 7540 || id == 7543 || id == 7544 || id == 7545);
		sameIds("glowing crystal", id -> id == 7568);
		sameIds("cox guardian", id -> id >= 7569 && id <= 7572);
		sameIds("zulrah", id -> id >= 2042 && id <= 2044);
		sameIds("fragment of seren", id -> id >= 8917 && id <= 8920);
		sameIds("ice demon", id -> id >= 7584 && id <= 7585);
		sameIds("corporeal beast", id -> id == 319);
		sameIds("gemstone crab", id -> id == 14779);
		sameIds("tormented demon", id -> id >= 13599 && id <= 13606);
		sameIds("olm", id -> id >= 7550 && id <= 7555);
		sameIds("olm mage hand", id -> id == 7550 || id == 7553);
		sameIds("olm melee hand", id -> id == 7552 || id == 7555);
		sameIds("olm head", id -> id == 7551 || id == 7554);
		sameIds("tzkal-zuk", id -> id == 7706);
		sameIds("vespula", id -> id >= 7530 && id <= 7532);
		sameIds("abyssal portal", id -> id == 7533);
		sameIds("enormous tentacle", id -> id == 5535);
		sameIds("kraken", id -> id == 492 || id == 494);
		sameIds("zebak", id -> id == 11730);
		sameIds("huey pillar", id -> id == 14009 || id == 14010 || id == 14013 || id == 14014);
		sameIds("royal titans", id -> id == 12596 || id == 14147);
		sameIds("sire transition", id -> id == 5886 || id == 5889 || id == 5891);
		sameIds("doom of mokhaiotl", id -> id == 14707);
		sameIds("titan elementals", id -> id >= 14150 && id <= 14151);
		sameIds("void flare", id -> id == 14179);
		sameIds("cox solo", id -> id == 7538 || id == 7539 || id == 7548 || id == 7549);
		sameIds("the leviathan", id -> id == 12214 || id == 12215 || id == 12219);
		sameIds("toa", id -> id >= 11789 && id <= 11799 || id >= 11778 && id <= 11780
			|| id == 11719 || id == 11721 || id >= 11724 && id <= 11726
			|| id == 11730 || id == 11732 || id == 11733 || id >= 11750 && id <= 11758
			|| id >= 11761 && id <= 11764);
		sameIds("dusk and cyclopes", id -> id == 7851 || id == 7854 || id == 7855 || id == 7882 || id == 7883
			|| id >= 7886 && id <= 7889 || id >= 2463 && id <= 2468 || id >= 2137 && id <= 2142);
		sameIds("defence-based magic", id -> id >= 8369 && id <= 8374 || id >= 10830 && id <= 10835
			|| id >= 10847 && id <= 10852 || id == 11709 || id == 11712 || id == 9118 || id == 16684);
		sameIds("verzik phase 1", id -> id >= 8369 && id <= 8371 || id >= 10830 && id <= 10832
			|| id >= 10847 && id <= 10849);
		sameIds("nightmare totems", id -> id == 9434 || id == 9435 || id == 9437 || id == 9438
			|| id == 9440 || id == 9441 || id == 9443 || id == 9444);
		sameIds("aviansies", LegacyMonsterIds::aviansieId);
		sameIds("flying", id -> id >= 3162 && id <= 3165 || LegacyMonsterIds.aviansieId(id)
			|| id == 7850 || id == 7852 || id == 7853 || id == 7884 || id == 7885 || id == 15623 || id == 15635);
		List<Integer> tobEntry = Arrays.asList(
			10814, 10815, 10816, 10817, 10818, 10819, 10820, 10821, 10812, 10774, 10775, 10776, 10777, 10778, 10779,
			10780, 10781, 10782, 10783, 10784, 10785, 10787, 10788, 10789, 10864, 10865, 10767, 10768, 10833, 10834,
			10835, 10837, 10841, 10842, 10843, 10844, 10845);
		sameIds("tob entry", tobEntry::contains);
		sameIds("cox magic defence", id -> id == 7533 || id == 7559 || id >= 7530 && id <= 7532
			|| id == 7538 || id == 7539);
		sameIds("warden core", id -> id == 11755 || id == 11758);
		sameIds("warden p2", id -> id == 11753 || id == 11754 || id == 11756 || id == 11757);
		sameIds("one hit", id -> id == 7223 || id == 8584 || id == 11193);
		sameIds("always max melee", id -> id == 11710 || id == 11713 || id == 12814 || id == 14180 || id == 16678);
		sameIds("always max ranged", id -> id == 11711 || id == 11714 || id == 12815 || id == 11717 || id == 11715
			|| id == 14180 || id == 16678 || id == 16679);
		sameIds("always max magic", id -> id == 11709 || id == 11712 || id == 12816 || id == 14150 || id == 14151
			|| id == 14180 || id == 16678);
	}

	@Test
	public void rulesMatchTheOriginals() throws Exception
	{
		same("toa", LegacyMonsterIds::toa, CalcInternals::toa);
		same("burn immune", LegacyMonsterIds::burnImmune, CalcInternals::burnImmune);
		same("defence-based magic", m -> m.getId() == 16684 || LegacyMonsterIds.defenceBasedMagic(m), CalcInternals::defenceBasedMagic);
		same("verzik p1", LegacyMonsterIds::verzikP1, CalcInternals::verzikP1);
		same("raid", m -> LegacyMonsterIds.raid(m), m -> Scaling.raid(m));
		for (com.bestgearsetup.data.Combat cls : com.bestgearsetup.data.Combat.values())
		{
			same("class allowed " + cls, m -> LegacyMonsterIds.classAllowed(m, cls),
				m -> CalcInternals.classAllowed(m, cls));
		}
		same("flying", LegacyMonsterIds::flying, m -> invoke(AttackReach.class, "flying", m));
		same("cox magic defence", LegacyMonsterIds::coxMagicIsDefensive,
			m -> invoke(Scaling.class, "coxMagicIsDefensive", m));
	}

	private static boolean invoke(Class<?> owner, String name, Monster m)
	{
		try
		{
			return (Boolean) NameRulesParityTest.call(owner, name, new Class<?>[]{Monster.class}, m);
		}
		catch (Exception e)
		{
			throw new IllegalStateException(e);
		}
	}
}
