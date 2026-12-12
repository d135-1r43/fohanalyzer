package com.fohanalyzer.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The piano keyboard's keys and where they sit on the frequency axis. */
class PianoTest
{
	static final double plotW = 1000;

	@Test
	void anOctaveHasFiveBlackKeys()
	{
		int black = 0;
		for (int m = 60; m < 72; m++)
			if (Draw.isBlackKey(m)) black++;

		assertEquals(5, black);
		assertFalse(Draw.isBlackKey(60), "C");
		assertTrue(Draw.isBlackKey(61), "C#");
		assertFalse(Draw.isBlackKey(64), "E");
		assertFalse(Draw.isBlackKey(65), "F");
		assertTrue(Draw.isBlackKey(70), "A#");
	}

	@Test
	void a4SitsAt440Hz()
	{
		assertEquals(Draw.fX(440, plotW), Draw.midiX(69, plotW), 1e-9);
		assertEquals(Draw.fX(880, plotW), Draw.midiX(81, plotW), 1e-9);
	}

	@Test
	void aSemitoneIsATwelfthOfAnOctave()
	{
		double octave = Draw.midiX(72, plotW) - Draw.midiX(60, plotW);
		double semitone = Draw.midiX(61, plotW) - Draw.midiX(60, plotW);

		assertEquals(octave / 12, semitone, 1e-9);
	}

	@Test
	void freqMidiInvertsMidiX()
	{
		assertEquals(69, Draw.freqMidi(440), 1e-9);
		assertEquals(60, Draw.freqMidi(261.6255653), 1e-6);
	}

	@Test
	void aGrandRunsFromA0ToC8()
	{
		assertFalse(Draw.onGrand(20), "G#0");
		assertTrue(Draw.onGrand(21), "A0");
		assertTrue(Draw.onGrand(108), "C8");
		assertFalse(Draw.onGrand(109), "C#8");
	}
}
