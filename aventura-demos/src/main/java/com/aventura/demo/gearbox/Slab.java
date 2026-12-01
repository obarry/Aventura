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

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import com.aventura.math.vector.Vector3;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.Vertex;

/**
 * A block with its faces along the axes, given by two opposite corners in the coordinates of its parent, whose top may
 * be cut by round notches: the walls of the casing, with the half bores where the shafts go through, its flanges, its
 * ribs, its floor and its base.
 * <pre>
 *   a wall seen from the side (along Y), with two notches:
 *
 *   z1 ____        _____________         ____
 *          \      /             \       /
 *           '.__.'               '.___.'        a notch: a half circle of radius R
 *                                               centered on the top edge, at (xc, zc)
 *   z0 ________________________________________
 *      x0                                     x1
 * </pre>
 * The top is a function of x: z1, or lower where a notch cuts it. The block is therefore cut in vertical columns,
 * narrow in the notches to follow their curve, each column a quad on the two faces seen along Y and one on the top.
 * In a notch the top is a part of a cylinder: its vertices get the normal of the cylinder, towards its axis, and the
 * curve is smooth; its edges with the flat top and with the faces are sharp (each surface has its own vertices).
 *
 * <p>Like the plates of StarshipInterior, the block is placed by its corners rather than moved by a Transformation, and
 * its textures are laid in meters divided by the size of a tile (x and z on the faces seen along Y, y and z on the
 * faces seen along X, x and y on the top), so that a texture has the same scale on all the blocks.
 *
 * @since Nov 2026
 */
public class Slab extends GearboxShape {

	/** A half circle cut in the top: its center on the top edge, at x, and its radius. */
	public static class Notch {
		final float x, radius;

		public Notch(float x, float radius) {
			this.x = x;
			this.radius = radius;
		}
	}

	/** Number of segments of the half circle of a notch. */
	static final int NOTCH_SEGMENTS = 24;

	protected final float x0, y0, z0, x1, y1, z1;
	protected final List<Notch> notches = new ArrayList<Notch>();
	protected Texture sideTexture, topTexture;
	protected float sideTile = 1, topTile = 1;
	protected boolean bottom = false;
	/** Which faces this slab makes: all of them by default; the top, or all but the top, once split (see splitTop()). */
	protected boolean sides = true, top = true;

	public Slab(String name, float x0, float y0, float z0, float x1, float y1, float z1) {
		super(name);
		this.x0 = Math.min(x0, x1);
		this.x1 = Math.max(x0, x1);
		this.y0 = Math.min(y0, y1);
		this.y1 = Math.max(y0, y1);
		this.z0 = Math.min(z0, z1);
		this.z1 = Math.max(z0, z1);
	}

	/** Cuts a half circle of the given radius in the top, centered at x. To be called before the slab is built. */
	public Slab withNotch(float x, float radius) {
		notches.add(new Notch(x, radius));
		return this;
	}

	/**
	 * The textures of the faces and of the top (either may be null), each repeated every tile meters. To be called before
	 * the slab is built.
	 */
	public Slab withTextures(Texture sides, float sideTile, Texture top, float topTile) {
		this.sideTexture = sides;
		this.sideTile = sideTile;
		this.topTexture = top;
		this.topTile = topTile;
		return this;
	}

	/** Adds the bottom face, which is left out by default: the blocks of the casing stand on another one. */
	public Slab withBottom() {
		bottom = true;
		return this;
	}

	/**
	 * Splits the top from the slab: this slab keeps its other faces, and the returned one, of the same size, with the
	 * same notches and the texture of the top, makes the top only. The top is then an Element of its own, which can have
	 * its own material: the machined joint plane of the casing shines more than the painted wall under it, and has no
	 * specular map of the paint. To be called once the notches are cut, before the slab is built.
	 *
	 * @param name the name of the new Element, the top
	 * @return the top, to be added to the same parent
	 */
	public Slab splitTop(String name) {
		Slab top = new Slab(name, x0, y0, z0, x1, y1, z1);
		top.notches.addAll(notches);
		top.topTexture = topTexture;
		top.topTile = topTile;
		top.sides = false;
		this.top = false;
		return top;
	}

	/** The height of the top at x: z1, or the bottom of the notch that cuts it there. */
	float top(float x) {
		float top = z1;
		for (Notch notch : notches) {
			float dx = x - notch.x;
			if (Math.abs(dx) < notch.radius) top = Math.min(top, z1 - (float) Math.sqrt(notch.radius * notch.radius - dx * dx));
		}
		return Math.max(top, z0);
	}

	/** The notch that contains x, or null on the flat top. */
	Notch notchAt(float x) {
		for (Notch notch : notches) {
			if (Math.abs(x - notch.x) < notch.radius) return notch;
		}
		return null;
	}

	/** The x of the columns: the ends, and the points of the half circles of the notches (equal angles). */
	float[] columns() {
		TreeSet<Float> xs = new TreeSet<Float>();
		xs.add(x0);
		xs.add(x1);
		for (Notch notch : notches) {
			for (int i = 0; i <= NOTCH_SEGMENTS; i++) {
				float x = notch.x - notch.radius * (float) Math.cos(Math.PI * i / NOTCH_SEGMENTS);
				if (x > x0 && x < x1) xs.add(x);
			}
		}
		float[] result = new float[xs.size()];
		int i = 0;
		for (float x : xs) result[i++] = x;
		return result;
	}

	@Override
	protected void generate() {
		float[] xs = columns();
		Vector3 front = new Vector3(0, -1, 0), back = new Vector3(0, 1, 0);
		for (int i = 0; i + 1 < xs.length; i++) {
			float xa = xs[i], xb = xs[i + 1];
			float ta = top(xa), tb = top(xb);
			if (ta <= z0 && tb <= z0) continue; // A notch down to the bottom: nothing left
			// The two faces seen along Y
			for (float y : sides ? new float[] { y0, y1 } : new float[0]) {
				Vector3 side = y == y0 ? front : back;
				Vertex a = vertex(xa, y, z0, side), b = vertex(xb, y, z0, side), c = vertex(xb, y, tb, side), d = vertex(xa, y, ta, side);
				addQuad(a, b, c, d, side, sideTexture, uv(sideTile, xa, z0, xb, z0, xb, tb, xa, ta), null);
			}
			// The top: flat, or in a notch the inside of a cylinder whose axis is along Y
			if (!top) continue;
			Notch notch = notchAt((xa + xb) / 2);
			Vector3 na = topNormal(notch, xa, ta), nb = topNormal(notch, xb, tb);
			Vertex a = vertex(xa, y0, ta, na), b = vertex(xb, y0, tb, nb), c = vertex(xb, y1, tb, nb), d = vertex(xa, y1, ta, na);
			addQuad(a, b, c, d, sideOf(a, b, c, d), topTexture, uv(topTile, xa, y0, xb, y0, xb, y1, xa, y1), null);
		}
		// The two ends, seen along X, and the bottom
		if (!sides) return;
		endFace(x0, new Vector3(-1, 0, 0));
		endFace(x1, new Vector3(1, 0, 0));
		if (bottom) {
			Vector3 down = new Vector3(0, 0, -1);
			addQuad(vertex(x0, y0, z0, down), vertex(x1, y0, z0, down), vertex(x1, y1, z0, down), vertex(x0, y1, z0, down), down, sideTexture,
					uv(sideTile, x0, y0, x1, y0, x1, y1, x0, y1), null);
		}
	}

	void endFace(float x, Vector3 side) {
		float top = top(x);
		if (top <= z0) return;
		addQuad(vertex(x, y0, z0, side), vertex(x, y1, z0, side), vertex(x, y1, top, side), vertex(x, y0, top, side), side, sideTexture,
				uv(sideTile, y0, z0, y1, z0, y1, top, y0, top), null);
	}

	/** The normal of the top at x: up, or in a notch towards the axis of its cylinder (at the height z1). */
	Vector3 topNormal(Notch notch, float x, float z) {
		if (notch == null) return new Vector3(0, 0, 1);
		return new Vector3(notch.x - x, 0, z1 - z);
	}

	/** Texture coordinates of four points given in meters (pairs of coordinates of their plane), for a tile of this size. */
	static float[][] uv(float tile, float... meters) {
		float[][] uv = new float[4][];
		for (int i = 0; i < 4; i++) uv[i] = new float[] { meters[2 * i] / tile, meters[2 * i + 1] / tile };
		return uv;
	}

	public float getTop() {
		return z1;
	}
}
