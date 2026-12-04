package com.bestgearsetup.account;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import com.bestgearsetup.calc.Levels;
import org.junit.Test;

public class RememberedTest
{
	@Test
	public void roundTripsThroughTheProfileValue()
	{
		Remembered levels = new Remembered(new Levels(90, 91, 80, 92, 94, 76, 87, 85), 70);
		assertEquals(levels, Remembered.parse(levels.serialize()));
	}

	@Test
	public void incompleteOrCorruptValuesAreIgnored()
	{
		assertNull(Remembered.parse(null));
		assertNull(Remembered.parse(""));
		assertNull(Remembered.parse("90,91,80"));
		assertNull(Remembered.parse("90,91,80,92,x,76,87,85,70"));
		// Levels read before the client has loaded them are 0 and must never be remembered.
		Remembered loading = new Remembered(new Levels(90, 0, 80, 92, 94, 76, 87, 85), 70);
		assertFalse(loading.complete());
		assertNull(Remembered.parse(loading.serialize()));
	}
}
