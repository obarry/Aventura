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
package com.aventura.io.obj;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * Tests of the cut of a polygon into triangles: the number of triangles, their winding, and that a polygon that is not
 * convex is covered exactly (the simple fan from the first vertex would cover its outside).
 */
public class TestTriangulator {

	/** The points as the x, y, z the triangulator reads, in the plane z = 0 */
	private static float[] flat(float... xy) {
		float[] xyz = new float[xy.length / 2 * 3];
		for (int i = 0; i < xy.length / 2; i++) {
			xyz[3 * i] = xy[2 * i];
			xyz[3 * i + 1] = xy[2 * i + 1];
		}
		return xyz;
	}

	/** The area of a triangle of the polygon, positive when it turns counter-clockwise like the polygon */
	private static double area(float[] xyz, int[] cut, int triangle) {
		int a = cut[3 * triangle], b = cut[3 * triangle + 1], c = cut[3 * triangle + 2];
		double ux = xyz[3 * b] - xyz[3 * a], uy = xyz[3 * b + 1] - xyz[3 * a + 1];
		double vx = xyz[3 * c] - xyz[3 * a], vy = xyz[3 * c + 1] - xyz[3 * a + 1];
		return (ux * vy - uy * vx) / 2;
	}

	private static double total(float[] xyz, int[] cut) {
		double sum = 0;
		for (int t = 0; t < cut.length / 3; t++) sum += area(xyz, cut, t);
		return sum;
	}

	@Test
	public void testTriangleStaysAsItIs() {
		assertArrayEquals(new int[] { 0, 1, 2 }, Triangulator.triangulate(flat(0, 0, 1, 0, 0, 1), 3));
	}

	@Test
	public void testConvexQuad() {
		float[] quad = flat(0, 0, 2, 0, 2, 1, 0, 1);
		int[] cut = Triangulator.triangulate(quad, 4);
		assertEquals(6, cut.length);
		for (int t = 0; t < 2; t++) assertTrue("counter-clockwise", area(quad, cut, t) > 0);
		assertEquals(2.0, total(quad, cut), 1e-9);
	}

	@Test
	public void testPolygonThatIsNotConvexIsCoveredExactly() {
		// An L: its area is 3, and the fan from vertex 0 would cover the notch (the triangle 0, 2, 3 is outside)
		float[] l = flat(0, 0, 2, 0, 2, 1, 1, 1, 1, 2, 0, 2);
		int[] cut = Triangulator.triangulate(l, 6);
		assertEquals(4 * 3, cut.length);
		for (int t = 0; t < 4; t++) assertTrue("triangle " + t + " counter-clockwise", area(l, cut, t) > 0);
		assertEquals(3.0, total(l, cut), 1e-9);
	}

	@Test
	public void testClockwisePolygonKeepsItsWinding() {
		// The same L, listed clockwise: the triangles are clockwise too (the winding is the polygon's)
		float[] l = flat(0, 2, 1, 2, 1, 1, 2, 1, 2, 0, 0, 0);
		int[] cut = Triangulator.triangulate(l, 6);
		for (int t = 0; t < 4; t++) assertTrue("clockwise", area(l, cut, t) < 0);
		assertEquals(-3.0, total(l, cut), 1e-9);
	}

	@Test
	public void testPolygonInAVerticalPlane() {
		// A quad in the plane x = 0, looked at along its main axis (x), not along z
		float[] xyz = { 0, 0, 0, 0, 2, 0, 0, 2, 1, 0, 0, 1 };
		int[] cut = Triangulator.triangulate(xyz, 4);
		assertEquals(6, cut.length);
		// Every vertex is used, and the two triangles share an edge: 4 distinct indices
		java.util.Set<Integer> used = new java.util.HashSet<>();
		for (int i : cut) used.add(i);
		assertEquals(4, used.size());
	}

	@Test
	public void testDegeneratePolygonStillGivesTriangles() {
		// Four points on a line: no area, but the number of triangles is right and nothing loops
		float[] line = flat(0, 0, 1, 0, 2, 0, 3, 0);
		assertEquals(6, Triangulator.triangulate(line, 4).length);
	}

	@Test
	public void testLargePolygonIsCutAsAFan() {
		int n = 400;
		float[] circle = new float[3 * n];
		for (int i = 0; i < n; i++) {
			circle[3 * i] = (float) Math.cos(2 * Math.PI * i / n);
			circle[3 * i + 1] = (float) Math.sin(2 * Math.PI * i / n);
		}
		int[] cut = Triangulator.triangulate(circle, n);
		assertEquals(3 * (n - 2), cut.length);
		assertEquals(Math.PI, total(circle, cut), 0.01);
	}
}
