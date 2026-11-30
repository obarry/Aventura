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

import com.aventura.math.vector.Vector3;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.Vertex;

/**
 * The name plate of the gearbox, riveted on a wall of the casing: a thin plate whose face carries a texture laid once
 * over it (see {@link GearboxTextures#createNamePlate}), and its four edges. It stands in a plane of constant y,
 * between two corners in x and z, its face seen from -Y (the side of the casing facing -Y) or from +Y.
 *
 * @since Nov 2026
 */
public class NamePlate extends GearboxShape {

	protected final float x0, z0, x1, z1, y, thickness;
	protected final int facing;
	protected final Texture texture;

	/**
	 * @param y         the plane of the wall it is riveted on
	 * @param facing    -1 if its face is seen from -Y, 1 from +Y
	 * @param thickness its thickness, out of the wall
	 * @param texture   the texture of its face, laid once over it
	 */
	public NamePlate(float x0, float z0, float x1, float z1, float y, int facing, float thickness, Texture texture) {
		super("name plate");
		this.x0 = x0;
		this.z0 = z0;
		this.x1 = x1;
		this.z1 = z1;
		this.y = y;
		this.facing = facing;
		this.thickness = thickness;
		this.texture = texture;
	}

	@Override
	protected void generate() {
		float front = y + facing * thickness;
		Vector3 out = new Vector3(0, facing, 0);
		// The face: u from left to right as seen from the front, v from the top (0) to the bottom (1) as in the image
		float left = facing < 0 ? x0 : x1, right = facing < 0 ? x1 : x0;
		Vertex a = vertex(left, front, z1, out), b = vertex(right, front, z1, out), c = vertex(right, front, z0, out), d = vertex(left, front, z0, out);
		addQuad(a, b, c, d, out, texture, new float[][] { { 0, 0 }, { 1, 0 }, { 1, 1 }, { 0, 1 } }, null);
		// The four edges
		edge(x0, z0, x0, z1, new Vector3(-1, 0, 0), front);
		edge(x1, z0, x1, z1, new Vector3(1, 0, 0), front);
		edge(x0, z0, x1, z0, new Vector3(0, 0, -1), front);
		edge(x0, z1, x1, z1, new Vector3(0, 0, 1), front);
	}

	void edge(float xa, float za, float xb, float zb, Vector3 normal, float front) {
		addQuad(vertex(xa, y, za, normal), vertex(xb, y, zb, normal), vertex(xb, front, zb, normal), vertex(xa, front, za, normal), normal);
	}
}
