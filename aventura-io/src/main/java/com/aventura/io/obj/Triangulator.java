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

/**
 * Cuts a polygon of an OBJ face into triangles. A face of a model has often four vertices, sometimes more, and the
 * engine draws triangles only.
 * <p>
 * The polygon is cut by <em>ear clipping</em>: a vertex whose two neighbors make a triangle that is turned the right
 * way and holds no other vertex of the polygon is an "ear"; it is cut off, and the same goes on with what is left. It is
 * right for a polygon that is not convex too, where the simple fan from the first vertex would cover the outside. The
 * polygon is flat (or nearly): it is looked at along its main axis, as the 2D polygon it projects to.
 */
final class Triangulator {

	/** Above this size ear clipping (which grows with the cube of it) is too slow: the polygon is cut as a fan */
	private static final int MAX_EAR_CLIPPING = 256;

	private Triangulator() {
	}

	/**
	 * @param xyz the points of the polygon, in order, three numbers each
	 * @param n   their number, at least 3
	 * @return the triangles, as indices of the points, three per triangle ({@code n - 2} triangles) in the order of the
	 *         polygon, so that a triangle has the winding of the polygon
	 */
	static int[] triangulate(float[] xyz, int n) {
		int[] out = new int[3 * (n - 2)];
		if (n == 3) {
			out[0] = 0;
			out[1] = 1;
			out[2] = 2;
			return out;
		}
		if (n > MAX_EAR_CLIPPING) return fan(n);

		// The normal of the polygon (Newell's method, right for a polygon that is not exactly flat), and the 2D polygon
		// seen along its main axis
		double nx = 0, ny = 0, nz = 0;
		for (int i = 0; i < n; i++) {
			int j = (i + 1) % n;
			double xi = xyz[3 * i], yi = xyz[3 * i + 1], zi = xyz[3 * i + 2];
			double xj = xyz[3 * j], yj = xyz[3 * j + 1], zj = xyz[3 * j + 2];
			nx += (yi - yj) * (zi + zj);
			ny += (zi - zj) * (xi + xj);
			nz += (xi - xj) * (yi + yj);
		}
		double ax = Math.abs(nx), ay = Math.abs(ny), az = Math.abs(nz);
		int drop = az >= ax && az >= ay ? 2 : (ax >= ay ? 0 : 1);
		double sign = (drop == 2 ? nz : drop == 0 ? nx : ny) >= 0 ? 1 : -1;
		if (ax == 0 && ay == 0 && az == 0) return fan(n); // no area: nothing to look at
		double[] u = new double[n], v = new double[n];
		for (int i = 0; i < n; i++) {
			double x = xyz[3 * i], y = xyz[3 * i + 1], z = xyz[3 * i + 2];
			// The two other axes, in the cyclic order, so that the turn is the same way as the normal along the dropped one
			if (drop == 2) {
				u[i] = x;
				v[i] = y;
			} else if (drop == 0) {
				u[i] = y;
				v[i] = z;
			} else {
				u[i] = z;
				v[i] = x;
			}
		}

		int[] left = new int[n];
		for (int i = 0; i < n; i++) left[i] = i;
		int count = n, written = 0;
		while (count > 3) {
			int ear = -1;
			for (int i = 0; i < count && ear < 0; i++) {
				int a = left[(i + count - 1) % count], b = left[i], c = left[(i + 1) % count];
				if (turn(u, v, a, b, c) * sign <= 0) continue; // a reflex corner, or flat: not an ear
				boolean empty = true;
				for (int k = 0; k < count && empty; k++) {
					int p = left[k];
					if (p == a || p == b || p == c) continue;
					if (inside(u, v, a, b, c, p, sign)) empty = false;
				}
				if (empty) ear = i;
			}
			if (ear < 0) ear = 0; // a degenerate polygon (a self-crossing one...): cut something anyway
			int a = left[(ear + count - 1) % count], b = left[ear], c = left[(ear + 1) % count];
			out[written++] = a;
			out[written++] = b;
			out[written++] = c;
			System.arraycopy(left, ear + 1, left, ear, count - ear - 1);
			count--;
		}
		out[written++] = left[0];
		out[written++] = left[1];
		out[written] = left[2];
		return out;
	}

	private static int[] fan(int n) {
		int[] out = new int[3 * (n - 2)];
		for (int i = 0; i < n - 2; i++) {
			out[3 * i] = 0;
			out[3 * i + 1] = i + 1;
			out[3 * i + 2] = i + 2;
		}
		return out;
	}

	/** The cross product of ab and ac: positive for a left turn */
	private static double turn(double[] u, double[] v, int a, int b, int c) {
		return (u[b] - u[a]) * (v[c] - v[a]) - (v[b] - v[a]) * (u[c] - u[a]);
	}

	/** True if the point p is inside the triangle abc, its border included */
	private static boolean inside(double[] u, double[] v, int a, int b, int c, int p, double sign) {
		return turn(u, v, a, b, p) * sign >= 0 && turn(u, v, b, c, p) * sign >= 0 && turn(u, v, c, a, p) * sign >= 0;
	}
}
