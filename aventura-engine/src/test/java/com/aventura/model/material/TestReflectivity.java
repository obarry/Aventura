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
package com.aventura.model.material;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;

import org.junit.Test;

/**
 * Tests the named values of Reflectivity: in range, the two families apart (the dielectrics reflect little face on,
 * the metals much), the aliases of the dielectrics equal, and the tints of the metals normalized to their brightest
 * channel, warm for the colored metals, nearly white for the gray ones.
 */
public class TestReflectivity {

	static final float[] DIELECTRICS = { Reflectivity.WATER, Reflectivity.DIELECTRIC, Reflectivity.DIAMOND };
	static final float[] METALS = { Reflectivity.IRON, Reflectivity.CHROME, Reflectivity.STEEL, Reflectivity.NICKEL,
			Reflectivity.BRASS, Reflectivity.COPPER, Reflectivity.GOLD, Reflectivity.ALUMINIUM, Reflectivity.SILVER };
	static final Color[] GRAY_TINTS = { Reflectivity.IRON_TINT, Reflectivity.CHROME_TINT, Reflectivity.STEEL_TINT,
			Reflectivity.ALUMINIUM_TINT, Reflectivity.SILVER_TINT };
	static final Color[] WARM_TINTS = { Reflectivity.NICKEL_TINT, Reflectivity.BRASS_TINT, Reflectivity.COPPER_TINT,
			Reflectivity.GOLD_TINT };

	@Test
	public void testFamilies() {
		System.out.println("***** Test Reflectivity : the dielectrics reflect little, the metals much *****");
		for (float f : DIELECTRICS) {
			assertTrue(f > 0 && f < 0.2f);
		}
		for (float f : METALS) {
			assertTrue("a metal reflects at least half of the light face on", f >= 0.5f && f <= 1);
		}
		assertTrue(Reflectivity.WATER < Reflectivity.DIELECTRIC && Reflectivity.DIELECTRIC < Reflectivity.DIAMOND);
		assertTrue("silver, the most reflective gray metal", Reflectivity.SILVER > Reflectivity.ALUMINIUM
				&& Reflectivity.ALUMINIUM > Reflectivity.STEEL);
	}

	@Test
	public void testAliasesOfTheDielectrics() {
		System.out.println("***** Test Reflectivity : plastic, varnish and glass are dielectrics *****");
		assertEquals(Reflectivity.DIELECTRIC, Reflectivity.PLASTIC, 0);
		assertEquals(Reflectivity.DIELECTRIC, Reflectivity.VARNISH, 0);
		assertEquals(Reflectivity.DIELECTRIC, Reflectivity.GLASS, 0);
		assertEquals(Color.WHITE, Reflectivity.DIELECTRIC_TINT);
	}

	@Test
	public void testTints() {
		System.out.println("***** Test Reflectivity : the tints of the metals *****");
		for (Color tint : GRAY_TINTS) {
			assertEquals("normalized to the brightest channel", 255, max(tint));
			assertTrue("a gray metal: nearly white", min(tint) >= 240);
		}
		for (Color tint : WARM_TINTS) {
			assertEquals("normalized to the brightest channel", 255, max(tint));
			assertTrue("a warm metal: more red than blue", tint.getRed() > tint.getBlue() + 40);
		}
		assertTrue("gold: yellow, more green than copper", Reflectivity.GOLD_TINT.getGreen() > Reflectivity.COPPER_TINT.getGreen());
	}

	static int max(Color c) {
		return Math.max(c.getRed(), Math.max(c.getGreen(), c.getBlue()));
	}

	static int min(Color c) {
		return Math.min(c.getRed(), Math.min(c.getGreen(), c.getBlue()));
	}
}
