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
package com.aventura.model.light;

import static org.junit.Assert.*;

import org.junit.Test;

import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.world.Element;

/**
 * Tests of the getters that give back how a light was set, as a model file needs them: its intensity before any
 * attenuation, and the box its shadow map covers.
 */
public class TestLightGetters {

	@Test
	public void testIntensity() {
		assertEquals(Light.DEFAULT_LIGHT_INTENSITY, new DirectionalLight(new Vector3(0, 0, -1)).getIntensity(), 0f);
		assertEquals(0.3f, new AmbientLight(0.3f).getIntensity(), 0f);

		DirectionalLight sun = new DirectionalLight(new Vector3(1, 1, -1), 0.75f);
		assertEquals(0.75f, sun.getIntensity(), 0f);
		sun.setIntensity(0.4f);
		assertEquals(0.4f, sun.getIntensity(), 0f);

		SpotLight spot = new SpotLight(new Vector4(0, 0, 5, 1), new Vector3(0, 0, -1), 20, 0.6f,
				(float) Math.toRadians(30), (float) Math.toRadians(20)); // angles in radians
		assertEquals(0.6f, spot.getIntensity(), 0f);
	}

	@Test
	public void testIntensityBeforeAttenuation() {
		// A point light of intensity 0.8 and range 10 lights a point at 5 with half of it (linear attenuation):
		// getIntensity(point) gives what reaches the point, getIntensity() what the light was given
		PointLight lamp = new PointLight(new Vector4(0, 0, 0, 1), 10, 0.8f);
		assertEquals(0.4f, lamp.getIntensity(new Vector4(5, 0, 0, 1)), 1e-6f);
		assertEquals(0.8f, lamp.getIntensity(), 0f);
	}

	@Test
	public void testShadowingBoxType() {
		DirectionalLight sun = new DirectionalLight(new Vector3(0, 0, -1));
		assertEquals(ShadowingLight.SHADOWING_BOX_WORLD, sun.getShadowingBoxType());
		sun.setShadowingElement(new Element("island"));
		assertEquals(ShadowingLight.SHADOWING_BOX_ELEMENT, sun.getShadowingBoxType());
		sun.setShadowingElement(null);
		assertEquals(ShadowingLight.SHADOWING_BOX_WORLD, sun.getShadowingBoxType());

		DirectionalLight framed = new DirectionalLight(new Vector3(0, 0, -1), ShadowingLight.SHADOWING_BOX_VIEWFRUSTUM);
		assertEquals(ShadowingLight.SHADOWING_BOX_VIEWFRUSTUM, framed.getShadowingBoxType());
	}
}
