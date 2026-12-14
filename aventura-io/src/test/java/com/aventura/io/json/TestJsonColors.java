/*
 * ------------------------------------------------------------------------------
 * MIT License
 *
 * Copyright (c) 2016-2026 Olivier BARRY
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 * ------------------------------------------------------------------------------
 */
package com.aventura.io.json;

import static org.junit.Assert.*;

import java.awt.Color;

import org.junit.Test;

/**
 * Tests of JsonColors: the colors as text, "#RRGGBB" or "#RRGGBBAA".
 */
public class TestJsonColors {

	@Test
	public void testOpaqueColor() {
		assertEquals("#FF8000", JsonColors.toText(new Color(255, 128, 0)));
		assertEquals(new Color(255, 128, 0), JsonColors.parse("#FF8000"));
		assertEquals(new Color(255, 128, 0), JsonColors.parse("#ff8000"));
	}

	@Test
	public void testTranslucentColor() {
		Color c = new Color(1, 2, 3, 4);
		assertEquals("#01020304", JsonColors.toText(c));
		assertEquals(c, JsonColors.parse("#01020304"));
		assertEquals(4, JsonColors.parse("#01020304").getAlpha());
	}

	@Test
	public void testNull() {
		assertNull(JsonColors.toText(null));
		assertNull(JsonColors.parse(null));
	}

	@Test
	public void testRoundTripOfEveryComponentValue() {
		for (int v = 0; v < 256; v++) {
			Color c = new Color(v, 255 - v, v / 2, 255 - v / 3);
			assertEquals(c, JsonColors.parse(JsonColors.toText(c)));
		}
	}

	@Test
	public void testNotAColor() {
		String[] wrong = { "", "FF8000", "#FF800", "#FF80001", "#GG8000", "red", "#FF 800" };
		for (String text : wrong) {
			try {
				JsonColors.parse(text);
				fail("\"" + text + "\" should be refused");
			} catch (IllegalArgumentException expected) {
				assertTrue(expected.getMessage().contains(text));
			}
		}
	}
}
