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
package com.aventura.demo.gearbox;

import java.awt.Color;

import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.shape.GenerativeElement;
import com.aventura.model.world.triangle.Triangle;

/**
 * The common base of the shapes of the gearbox ({@link HelicalGear}, {@link Tube}, {@link NotchedWall}): a
 * {@link GenerativeElement} whose vertices are created with their normal, and a helper that adds a triangle turned
 * towards the side it is seen from.
 *
 * <p><b>Normals given with the vertices.</b> A machine part mixes sharp edges and smooth curves: the flat end of a gear
 * meets its teeth at a sharp edge, but the flank of a tooth is a smooth curve. In Aventura a vertex has one normal: a
 * sharp edge needs two vertices at the same place, one for each face, each with the normal of its face; a smooth curve
 * shares its vertices between its faces, with the normal of the ideal surface. Rather than computing the normals after
 * the triangles (calculateNormals()), each surface creates its own vertices with their normal ({@link #vertex}): the
 * shapes know their exact normals (the axis of a cylinder, the involute of a tooth), which is better than averaging
 * the faces around a vertex. calculateNormals() then has nothing to do.
 *
 * <p><b>Which side a triangle is seen from.</b> As in StarshipInterior (ShipShape), {@link #addTriangle} is told the side
 * a face is seen from, and puts the vertices in the counter-clockwise order that turns the triangle towards it. The
 * shapes are closed: the triangles turned away from the camera are skipped (back-face culling).
 *
 * @since Nov 2026
 */
public abstract class GearboxShape extends GenerativeElement {

	protected GearboxShape(String name) {
		super(name, true);
	}

	/** A new vertex of this Element, at (x, y, z), with its normal (normalized here). */
	protected Vertex vertex(float x, float y, float z, Vector3 normal) {
		Vertex v = createVertex(new Vector4(x, y, z, 1));
		v.setNormal(new Vector3(normal).normalize());
		return v;
	}

	/** A new vertex of this Element, at (x, y, z), with the normal (nx, ny, nz) (normalized here). */
	protected Vertex vertex(float x, float y, float z, float nx, float ny, float nz) {
		return vertex(x, y, z, new Vector3(nx, ny, nz));
	}

	/**
	 * Adds the triangle (a, b, c), turned towards the given side.
	 *
	 * @param seenFrom a vector pointing to the side the face is seen from (its normal, roughly)
	 * @param texture  the texture, or null
	 * @param uv       the texture coordinates of a, b and c ({u, v} pairs), or null without texture
	 * @param color    a color of its own, or null to keep the color of the Element
	 */
	protected void addTriangle(Vertex a, Vertex b, Vertex c, Vector3 seenFrom, Texture texture, float[][] uv, Color color) {
		Vector3 ab = new Vector3(a.getPos(), b.getPos()), ac = new Vector3(a.getPos(), c.getPos());
		boolean reverse = ab.cross(ac).dot(seenFrom) < 0;
		Triangle t = reverse ? new Triangle(a, c, b) : new Triangle(a, b, c);
		if (texture != null && uv != null) {
			Vector4 ta = new Vector4(uv[0][0], uv[0][1], 0, 1), tb = new Vector4(uv[1][0], uv[1][1], 0, 1), tc = new Vector4(uv[2][0], uv[2][1], 0, 1);
			if (reverse) t.setTexture(texture, ta, tc, tb);
			else t.setTexture(texture, ta, tb, tc);
		}
		if (color != null) t.setColor(color);
		addTriangle(t);
	}

	/** Adds the triangle (a, b, c) turned towards the given side, without texture nor color of its own. */
	protected void addTriangle(Vertex a, Vertex b, Vertex c, Vector3 seenFrom) {
		addTriangle(a, b, c, seenFrom, null, null, null);
	}

	/**
	 * Adds the quadrilateral (a, b, c, d), its vertices given in order around it, as the two triangles (a, b, c) and
	 * (a, c, d), turned towards the given side.
	 *
	 * @param uv the texture coordinates of a, b, c and d, or null
	 */
	protected void addQuad(Vertex a, Vertex b, Vertex c, Vertex d, Vector3 seenFrom, Texture texture, float[][] uv, Color color) {
		addTriangle(a, b, c, seenFrom, texture, uv == null ? null : new float[][] { uv[0], uv[1], uv[2] }, color);
		addTriangle(a, c, d, seenFrom, texture, uv == null ? null : new float[][] { uv[0], uv[2], uv[3] }, color);
	}

	/** Adds the quadrilateral (a, b, c, d) turned towards the given side, without texture nor color of its own. */
	protected void addQuad(Vertex a, Vertex b, Vertex c, Vertex d, Vector3 seenFrom) {
		addQuad(a, b, c, d, seenFrom, null, null, null);
	}

	/** The normal seen from a quadrilateral: the sum of the normals of its vertices, a good guess of its side. */
	protected static Vector3 sideOf(Vertex... vertices) {
		Vector3 sum = new Vector3(0, 0, 0);
		for (Vertex v : vertices) sum.plusEquals(v.getNormal());
		return sum;
	}

	/**
	 * Generates the vertices and the triangles in one go: each surface creates its own vertices, so the two steps are
	 * not separated. generateVertices() is where Element.build() starts.
	 */
	@Override
	public void generateVertices() {
		generate();
	}

	@Override
	public void generateTriangles() {
		// Already done by generate()
	}

	/** The normals were given with the vertices (see the class comment): nothing to compute. */
	@Override
	public void calculateNormals() {
	}

	/** Creates the vertices, with their normals, and the triangles of the shape. */
	protected abstract void generate();
}
