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
package com.aventura.io;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * Tests of FormatVersion: reading a version as written in a file, writing it back, and ordering the versions.
 */
public class TestFormatVersion {

	@Test
	public void testParseAndToString() {
		FormatVersion v = FormatVersion.parse("2.13");
		assertEquals(2, v.major());
		assertEquals(13, v.minor());
		assertEquals("2.13", v.toString());
		assertEquals("1.0", new FormatVersion(1, 0).toString());
	}

	@Test
	public void testValueEquality() {
		// A record: two versions with the same numbers are equal, and have the same hash code
		assertEquals(new FormatVersion(1, 2), FormatVersion.parse("1.2"));
		assertEquals(new FormatVersion(1, 2).hashCode(), FormatVersion.parse("1.2").hashCode());
		assertNotEquals(new FormatVersion(1, 2), new FormatVersion(2, 1));
	}

	@Test
	public void testOrder() {
		FormatVersion v1_9 = new FormatVersion(1, 9);
		FormatVersion v1_10 = new FormatVersion(1, 10);
		FormatVersion v2_0 = new FormatVersion(2, 0);
		// Numbers, not text: "1.10" comes after "1.9"
		assertTrue(v1_10.isNewerThan(v1_9));
		assertTrue(v1_9.isOlderThan(v1_10));
		assertTrue(v2_0.isNewerThan(v1_10));
		assertFalse(v2_0.isNewerThan(v2_0));
		assertFalse(v2_0.isOlderThan(v2_0));
		assertEquals(0, v2_0.compareTo(new FormatVersion(2, 0)));
	}

	@Test
	public void testParseRejectsWhatIsNotAVersion() {
		String[] wrong = { null, "", "1", "1.", ".1", "1.0.0", "a.b", "-1.0", "1.-1", " 1.0", "1,0", "99999999999.0" };
		for (String text : wrong) {
			try {
				FormatVersion.parse(text);
				fail("\"" + text + "\" should be refused");
			} catch (IllegalArgumentException expected) {
				// the message names the text, for the person who reads it
				assertTrue(expected.getMessage().contains(String.valueOf(text)));
			}
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testNegativeNumbersRefused() {
		new FormatVersion(1, -1);
	}
}
