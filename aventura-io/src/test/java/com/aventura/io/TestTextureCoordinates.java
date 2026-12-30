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

import com.aventura.math.vector.Vector4;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;

/**
 * Tests of the flip of the texture coordinates of a World.
 */
public class TestTextureCoordinates {

	private static Triangle textured(Element e, float t1, float t2, float t3) {
		Vertex a = new Vertex(new Vector4(0, 0, 0, 1)), b = new Vertex(new Vector4(1, 0, 0, 1)),
				c = new Vertex(new Vector4(0, 1, 0, 1));
		e.addVertex(a);
		e.addVertex(b);
		e.addVertex(c);
		Triangle t = new Triangle(a, b, c);
		t.setTexture(new Vector4(0.1f, t1, 0, 1), new Vector4(0.2f, t2, 0, 1), new Vector4(0.3f, t3, 0, 1));
		e.addTriangle(t);
		return t;
	}

	@Test
	public void testTheVerticalCoordinateIsTurnedUpsideDownAndTheHorizontalOneKept() {
		World world = new World("w");
		Element e = new Element();
		Triangle t = textured(e, 0f, 0.25f, 1f);
		world.addElement(e);
		assertEquals(1, TextureCoordinates.flipV(world));
		assertEquals(1f, t.getTexVec1().getY(), 0);
		assertEquals(0.75f, t.getTexVec2().getY(), 0);
		assertEquals(0f, t.getTexVec3().getY(), 0);
		assertEquals(0.1f, t.getTexVec1().getX(), 0);
		assertEquals(0.3f, t.getTexVec3().getX(), 0);
	}

	@Test
	public void testFlippingTwiceGivesTheCoordinatesBack() {
		World world = new World("w");
		Element e = new Element();
		Triangle t = textured(e, 0.2f, 0.5f, 0.9f);
		world.addElement(e);
		TextureCoordinates.flipV(world);
		TextureCoordinates.flipV(world);
		assertEquals(0.2f, t.getTexVec1().getY(), 1e-6f);
		assertEquals(0.5f, t.getTexVec2().getY(), 1e-6f);
		assertEquals(0.9f, t.getTexVec3().getY(), 1e-6f);
	}

	@Test
	public void testSubElementsAreFlippedAndTrianglesWithoutCoordinatesAreLeftAlone() {
		World world = new World("w");
		Element parent = new Element();
		Element child = new Element();
		Triangle inChild = textured(child, 0f, 0f, 0.5f);
		parent.addElement(child);
		Triangle plain = new Triangle(new Vertex(new Vector4(0, 0, 0, 1)), new Vertex(new Vector4(1, 0, 0, 1)),
				new Vertex(new Vector4(0, 1, 0, 1)));
		parent.addTriangle(plain);
		world.addElement(parent);
		assertEquals("only the triangle with coordinates", 1, TextureCoordinates.flipV(world));
		assertEquals(1f, inChild.getTexVec1().getY(), 0);
		assertEquals(0.5f, inChild.getTexVec3().getY(), 0);
		assertFalse(plain.hasTextureCoordinates());
	}

	@Test
	public void testACoordinateSharedByTwoTrianglesIsFlippedOnce() {
		World world = new World("w");
		Element e = new Element();
		Triangle a = textured(e, 0f, 0f, 0f);
		Triangle b = textured(e, 0f, 0f, 0f);
		Vector4 shared = new Vector4(0.5f, 0.25f, 0, 1);
		a.setTexture(shared, shared, shared);
		b.setTexture(shared, shared, shared);
		world.addElement(e);
		TextureCoordinates.flipV(world);
		assertEquals(0.75f, a.getTexVec1().getY(), 1e-6f);
		assertEquals(0.75f, b.getTexVec2().getY(), 1e-6f);
	}
}
