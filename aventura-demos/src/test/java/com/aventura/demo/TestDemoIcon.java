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
package com.aventura.demo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Image;
import java.awt.image.BufferedImage;
import java.util.List;

import org.junit.Test;

/**
 * Unit tests of DemoIcon: its files are in the resources, with the sizes announced by their names.
 */
public class TestDemoIcon {

	@Test
	public void testSizes() {
		int[] expected = { 16, 24, 32, 48, 64, 128, 256 };
		List<Image> images = DemoIcon.images();
		assertEquals(expected.length, images.size());
		for (int i = 0; i < expected.length; i++) {
			assertEquals("Width of icon " + i, expected[i], images.get(i).getWidth(null));
			assertEquals("Height of icon " + i, expected[i], images.get(i).getHeight(null));
		}
	}

	@Test
	public void testRoundedCornersAreTransparent() {
		for (Image image : DemoIcon.images()) {
			BufferedImage icon = (BufferedImage) image;
			int size = icon.getWidth();
			assertTrue("Corner of the icon of " + size + " pixels", alpha(icon, 0, 0) < 128);
			assertEquals("Center of the icon of " + size + " pixels", 255, alpha(icon, size / 2, size / 2));
		}
	}

	private static int alpha(BufferedImage image, int x, int y) {
		return image.getRGB(x, y) >>> 24;
	}
}
