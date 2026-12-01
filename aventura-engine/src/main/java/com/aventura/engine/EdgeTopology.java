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
package com.aventura.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.triangle.Triangle;

/**
 * Which triangles of an Element share an edge, and how sharp that edge is: what the rendering needs to draw only the
 * edges that a draftsman would draw (RenderContext.setEdgeAngle()), and not every edge of every triangle.
 * <pre>
 *   a box: two triangles per face             the edges drawn:
 *   +-------+        +-------+                 +-------+
 *   |\      |        |       |                 |       |   the edges between two faces at an angle (sharp)
 *   |  \    |   ->   |       |   the diagonal  |       |   the borders of an open surface
 *   |    \  |        |       |   of a face is  |       |   the silhouettes: between a face turned to the eye
 *   +-------+        +-------+   not drawn     +-------+   and one turned away (the outline of a cylinder)
 * </pre>
 * Two triangles share an edge if they have its two ends at the same places, whether or not they share the Vertex
 * objects: a sharp edge is usually made of two vertices at the same place, one for each face, each with its own normal.
 * The places are compared in the coordinates of the Element (its vertices before any Transformation), rounded to a
 * grid much finer than the triangles (EPSILON), so that the same point computed twice is found the same.
 *
 * The topology is computed once per Element, the first time its edges are asked for, and kept as long as the Element
 * has the same number of triangles; its sharp edges are found again only if the angle changes. Computing it costs a
 * pass over the triangles with a hash map of their edges: the rendering does not pay it again from one frame to the
 * next. The angle between two faces is the angle between their geometric normals (computed from the positions, not the
 * shading normals of the vertices), in the coordinates of the Element: a rigid Transformation does not change it.
 *
 * @since Dec 2026
 */
public class EdgeTopology {

	/** The grid on which the ends of the edges are compared, relative to the size of the Element. */
	static final float EPSILON = 1e-5f;

	private final List<Triangle> triangles;
	/** For each triangle i and each of its edges k (v1-v2, v2-v3, v3-v1): the index of the other triangle on it, -1 for a border, -2 for an edge of more than two triangles */
	private final int[] neighbors;
	private final Vector3[] faceNormals;
	private boolean[] sharp; // For each edge 3 i + k: its faces make an angle above sharpAngle
	private float sharpAngle = Float.NaN;

	/**
	 * Computes the topology of the triangles of an Element (not of its sub-elements, which have their own).
	 */
	public EdgeTopology(Element element) {
		this.triangles = new ArrayList<Triangle>(element.getTriangles());
		int n = triangles.size();
		neighbors = new int[3 * n];
		faceNormals = new Vector3[n];
		float scale = EPSILON * Math.max(1e-6f, size(triangles));

		// Each edge, by the places of its two ends in any order, with the first triangle found on it
		Map<String, Integer> firstOnEdge = new HashMap<String, Integer>();
		java.util.Arrays.fill(neighbors, -1);
		for (int i = 0; i < n; i++) {
			Triangle t = triangles.get(i);
			Vertex[] v = { t.getV1(), t.getV2(), t.getV3() };
			faceNormals[i] = normal(v[0].getPos(), v[1].getPos(), v[2].getPos());
			if (faceNormals[i] == null) continue; // Degenerate (no area): left out, its edges are those of its neighbors
			for (int k = 0; k < 3; k++) {
				String key = edgeKey(v[k].getPos(), v[(k + 1) % 3].getPos(), scale);
				if (key == null) continue; // An edge of no length: no neighbor to look for
				Integer other = firstOnEdge.get(key);
				if (other == null) {
					firstOnEdge.put(key, 3 * i + k);
				} else if (neighbors[other] == -1) {
					neighbors[other] = i; // The second triangle on this edge
					neighbors[3 * i + k] = other / 3;
				} else {
					neighbors[other] = -2; // A third one: more than two faces on an edge, always drawn
					neighbors[3 * i + k] = -2;
				}
			}
		}
	}

	/** @return true if this topology was computed for the triangles the Element has now */
	public boolean isFor(Element element) {
		return element.getTriangles().size() == triangles.size();
	}

	/**
	 * Finds the sharp edges again if the angle changed.
	 *
	 * @param angleDegrees the angle between two faces above which their common edge is sharp
	 */
	public void setSharpAngle(float angleDegrees) {
		if (angleDegrees == sharpAngle) return;
		sharpAngle = angleDegrees;
		float cosLimit = (float) Math.cos(Math.toRadians(angleDegrees));
		sharp = new boolean[neighbors.length];
		for (int e = 0; e < neighbors.length; e++) {
			int other = neighbors[e];
			Vector3 a = faceNormals[e / 3];
			if (a == null) {
				sharp[e] = false; // A degenerate triangle (no area, as at the poles of a sphere): none of its edges is drawn
			} else if (other < 0) {
				sharp[e] = true; // A border, or more than two faces
			} else {
				Vector3 b = faceNormals[other];
				sharp[e] = b != null && a.dot(b) < cosLimit; // Next to a degenerate triangle: smooth
			}
		}
	}

	/** @return the index of the triangle on the other side of edge k of triangle i, -1 for a border, -2 for more than two faces */
	public int neighbor(int i, int k) {
		return neighbors[3 * i + k];
	}

	/**
	 * @return true if edge k of triangle i is sharp (or a border), for the last angle given to setSharpAngle(); never for
	 *         the edges of a degenerate triangle (no area: no normal, nothing to draw)
	 */
	public boolean isSharp(int i, int k) {
		return sharp[3 * i + k];
	}

	public Triangle getTriangle(int i) {
		return triangles.get(i);
	}

	public int getNbTriangles() {
		return triangles.size();
	}

	/** The unit normal of a face, from the places of its vertices (counter-clockwise), or null for a degenerate one. */
	static Vector3 normal(Vector4 a, Vector4 b, Vector4 c) {
		Vector3 n = new Vector3(a, b).cross(new Vector3(a, c));
		float length = n.length();
		return length > 0 ? n.times(1 / length) : null;
	}

	/** The size of the triangles: the largest extent of their vertices, to scale the grid of the places. */
	static float size(List<Triangle> triangles) {
		float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
		for (Triangle t : triangles) {
			for (Vertex v : new Vertex[] { t.getV1(), t.getV2(), t.getV3() }) {
				Vector4 p = v.getPos();
				min = Math.min(min, Math.min(p.getX(), Math.min(p.getY(), p.getZ())));
				max = Math.max(max, Math.max(p.getX(), Math.max(p.getY(), p.getZ())));
			}
		}
		return max - min;
	}

	/**
	 * The key of an edge: the places of its two ends on the grid, the smaller one first (the edge has no direction); null
	 * if both ends are at the same place.
	 */
	static String edgeKey(Vector4 a, Vector4 b, float grid) {
		String ka = point(a, grid), kb = point(b, grid);
		if (ka.equals(kb)) return null; // Both ends at the same place
		return ka.compareTo(kb) <= 0 ? ka + "|" + kb : kb + "|" + ka;
	}

	static String point(Vector4 p, float grid) {
		return Math.round(p.getX() / grid) + "," + Math.round(p.getY() / grid) + "," + Math.round(p.getZ() / grid);
	}
}
