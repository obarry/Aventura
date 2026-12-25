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

import java.util.Arrays;

import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.triangle.Triangle;
import com.aventura.math.vector.Vector4;

/**
 * What the readers of the formats that say nothing of the topology of a mesh (OBJ, STL) share: telling whether the
 * triangles of an object close a surface. A closed Element is drawn without its faces turned away from the camera
 * (and they cast no shadow): half of the triangles of a closed mesh less to draw. An open one shows both sides of its
 * faces, which is what a sheet needs.
 *
 * @since 3.7
 */
public final class MeshTopology {

	private MeshTopology() {
	}

	/**
	 * Makes an Element closed if its triangles form a closed surface seen from the outside: every edge is shared by
	 * two triangles that go through it in opposite directions, and the volume they enclose is positive (the
	 * counter-clockwise side of the faces is the outside). The faces of the triangles are then shown from one side
	 * only. Any other Element is left as it is (open, its triangles with both sides shown, as the reader made them).
	 * <p>
	 * The triangles share their corners by <i>position</i>: the corners of two triangles are the same if they have the
	 * same index in {@code corners}, whether or not they are the same {@link Vertex} (an OBJ model with one normal per
	 * face has several Vertices at a position). A mesh whose positions are duplicated at the same place, but with
	 * different indices, is not seen as closed.
	 *
	 * @param element the Element, whose triangles have just been made
	 * @param corners the position index of the three corners of each triangle of the Element, in the order of the
	 *                triangles: 3 * {@link Element#getNbTriangles()} values from the start of the array
	 * @param count   the number of values of {@code corners} to use
	 * @return true if the Element is now closed
	 */
	public static boolean closeIfWatertight(Element element, int[] corners, int count) {
		if (count == 0 || count != 3 * element.getNbTriangles() || !isClosedSurface(corners, count)
				|| !(volume(element) > 0)) {
			return false;
		}
		element.setClosing(true);
		for (Triangle t : element.getTriangles()) {
			t.setRectoVerso(false);
		}
		return true;
	}

	/** True if every edge of the triangles is used by two of them, in opposite directions */
	private static boolean isClosedSurface(int[] corners, int n) {
		long[] edges = new long[n];
		for (int i = 0; i < n; i += 3) {
			for (int k = 0; k < 3; k++) {
				long a = corners[i + k], b = corners[i + (k + 1) % 3];
				if (a == b) return false;
				// The edge, then its direction in the lowest bit: the two sides of an edge are then neighbors once sorted
				edges[i + k] = (Math.min(a, b) << 33) | (Math.max(a, b) << 1) | (a < b ? 0 : 1);
			}
		}
		Arrays.parallelSort(edges);
		for (int i = 0; i < n; i += 2) {
			if (i + 1 >= n || (edges[i] & 1) != 0 || edges[i + 1] != (edges[i] | 1)) return false;
			if (i + 2 < n && (edges[i + 2] >> 1) == (edges[i] >> 1)) return false; // an edge of three or four triangles
		}
		return true;
	}

	/** The volume inside the triangles of an Element: positive if their counter-clockwise side is the outside */
	private static double volume(Element e) {
		double volume = 0;
		for (Triangle t : e.getTriangles()) {
			Vector4 a = t.getV1().getPos(), b = t.getV2().getPos(), c = t.getV3().getPos();
			volume += a.getX() * (b.getY() * c.getZ() - b.getZ() * c.getY())
					- a.getY() * (b.getX() * c.getZ() - b.getZ() * c.getX())
					+ a.getZ() * (b.getX() * c.getY() - b.getY() * c.getX());
		}
		return volume / 6;
	}
}
