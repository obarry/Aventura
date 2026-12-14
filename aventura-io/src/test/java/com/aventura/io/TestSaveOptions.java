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
 * Tests of SaveOptions: the defaults are the safe choices, and the setters can be chained.
 */
public class TestSaveOptions {

	@Test
	public void testDefaults() {
		SaveOptions options = new SaveOptions();
		assertEquals(UpgradePolicy.ASK, options.getUpgradePolicy());
		assertNull(options.getUpgradeConfirmation());
		assertFalse(options.isKeepBackup());
		assertFalse(options.isCompress());
	}

	@Test
	public void testChainedSetters() {
		UpgradeConfirmation always = (file, from, to) -> true;
		SaveOptions options = new SaveOptions().upgradePolicy(UpgradePolicy.UPGRADE).upgradeConfirmation(always)
				.keepBackup(true).compress(true);
		assertEquals(UpgradePolicy.UPGRADE, options.getUpgradePolicy());
		assertSame(always, options.getUpgradeConfirmation());
		assertTrue(options.isKeepBackup());
		assertTrue(options.isCompress());
	}

	@Test(expected = NullPointerException.class)
	public void testNullPolicyRefused() {
		new SaveOptions().upgradePolicy(null);
	}
}
