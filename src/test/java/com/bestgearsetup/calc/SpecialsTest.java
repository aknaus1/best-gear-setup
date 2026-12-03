package com.bestgearsetup.calc;

import static com.bestgearsetup.calc.TestData.monster;
import static org.junit.Assert.assertEquals;
import com.bestgearsetup.data.Monster;
import org.junit.Test;

public class SpecialsTest
{
	private static Monster target(int defence, int magic, String... attributes)
	{
		Monster m = monster(defence, 0, attributes);
		m.setMagicLevel(magic);
		m.setAttackLevel(200);
		m.setStrengthLevel(200);
		return m;
	}

	@Test
	public void warhammerAndMaulAreMultiplicative()
	{
		// 200 -> 140 -> 98
		assertEquals(98, Specials.builder().dragonWarhammer(2).build().apply(target(200, 100)).getDefenceLevel());
		// 200 -> 130
		assertEquals(130, Specials.builder().elderMaul(1).build().apply(target(200, 100)).getDefenceLevel());
		// vulnerability first: 200 -> 180 -> 126
		assertEquals(126, Specials.builder().vulnerability(true).dragonWarhammer(1).build()
			.apply(target(200, 100)).getDefenceLevel());
	}

	@Test
	public void arclightIsAdditiveAndStrongerOnDemons()
	{
		// 5% of 200 + 1 = 11 per hit
		assertEquals(178, Specials.builder().arclight(2).build().apply(target(200, 100)).getDefenceLevel());
		// 10% vs demons
		assertEquals(158, Specials.builder().arclight(2).build().apply(target(200, 100, "demon")).getDefenceLevel());
		// emberlight: 5% + 1
		assertEquals(189, Specials.builder().emberlight(1).build().apply(target(200, 100)).getDefenceLevel());
	}

	@Test
	public void tonalzticsUsesTargetMagic()
	{
		// 1/8 of 160 magic = 20 per hit
		assertEquals(160, Specials.builder().tonalztics(2).build().apply(target(200, 160)).getDefenceLevel());
	}

	@Test
	public void godswordDrainsDefenceThenOtherStats()
	{
		Monster m = target(50, 100);
		Monster drained = Specials.builder().bandosGodswordDamage(460).build().apply(m);
		assertEquals(0, drained.getDefenceLevel());
		assertEquals(0, drained.getStrengthLevel());
		assertEquals(0, drained.getAttackLevel());
		// 460 - 50 def - 200 str - 200 att = 10 left for magic
		assertEquals(90, drained.getMagicLevel());
	}

	@Test
	public void defenceFloorIsRespected()
	{
		Monster m = target(200, 100);
		m.setDefenceFloor(150);
		assertEquals(150, Specials.builder().dragonWarhammer(3).build().apply(m).getDefenceLevel());
	}

	@Test
	public void magicDrains()
	{
		Monster m = target(200, 100);
		m.setDefMagic(50);
		Monster drained = Specials.builder().seercullDamage(30).ayakDamage(20).build().apply(m);
		assertEquals(70, drained.getMagicLevel());
		assertEquals(30, drained.getDefMagic());
		// the cached monster is untouched
		assertEquals(100, m.getMagicLevel());
	}

	@Test
	public void fracturedArchiveBossesCanOnlyBeDrainedToSixtyPercent()
	{
		Monster bork = target(300, 90, "the fractured archive", "boss");
		bork.setName("bork");
		assertEquals(180, Specials.builder().elderMaul(3).build().apply(bork).getDefenceLevel());
		// A second pass (in-fight drains on a target already drained before the fight) keeps the original floor.
		Specials hammer = Specials.builder().dragonWarhammer(1).build();
		Monster drained = hammer.apply(bork);
		assertEquals(210, drained.getDefenceLevel());
		assertEquals(180, Specials.builder().dragonWarhammer(3).build().apply(drained).getDefenceLevel());
		assertEquals(180, Specials.builder().vulnerability(true).arclight(9).build().apply(drained)
			.getDefenceLevel());
		assertEquals(180, Specials.builder().bandosGodswordDamage(200).build().apply(bork).getDefenceLevel());
		Monster ocellus = target(215, 350, "the fractured archive", "boss", "demon");
		ocellus.setName("ocellus (phase 1)");
		assertEquals(129, Specials.builder().dragonWarhammer(4).build().apply(ocellus).getDefenceLevel());
		// The Blade, the Dagon'hai and Dreadnoth have no cap.
		for (String name : new String[]{"ocellus (phase 2)", "dagon'hai elder", "dreadnoth the jellied"})
		{
			Monster uncapped = target(200, 100, "the fractured archive", "boss");
			uncapped.setName(name);
			assertEquals(name, 98, Specials.builder().dragonWarhammer(2).build().apply(uncapped).getDefenceLevel());
		}
		// The cap belongs to the raid's NPCs, not to anything else with the same name.
		Monster other = target(300, 90);
		other.setName("bork");
		assertEquals(147, Specials.builder().dragonWarhammer(2).build().apply(other).getDefenceLevel());
	}
}
