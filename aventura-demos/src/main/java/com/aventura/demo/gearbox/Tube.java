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
 * A tube around the Z axis, between two radiuses, centered on the origin: a cylinder (inner radius 0), a ring (a
 * bearing, a collar), or a part of a ring between two angles (the half bosses of the casing, cut at the joint plane).
 * <pre>
 *   full ring, seen along Z:       a part, from startAngle to endAngle:
 *        .-""-.                          .-""-.
 *      /  .--.  \                      /  .--.  \
 *     |  |    |  |                    |__|    |__|   &lt;- the cut faces
 *      \  '--'  /
 *        '-..-'
 * </pre>
 * The surfaces are also offered as static helpers ({@link #cylinder}, {@link #annulus}), which add them to any
 * {@link GearboxShape}: the hub and the rim of a {@link HelicalGear} are made of them.
 *
 * <p>Texture coordinates are in meters divided by the size of a tile, so that a texture keeps its scale on parts of
 * all sizes: along the circumference and along the axis on the cylinders, x and y on the flat ends.
 *
 * @since Nov 2026
 */
public class Tube extends GearboxShape {

	protected final float innerRadius, outerRadius, length;
	protected final double startAngle, endAngle;
	protected final int segments;
	protected boolean caps = true;
	protected Texture texture;
	protected float tile = 1;
	protected Texture innerTexture;  // The texture of the inner surface, if not the same (see withInnerTexture())
	protected Texture endTexture;    // The texture of the two ends, if not the same (see withEndTexture(), withPolarEnds())
	protected int endRepeats = 0;    // Above 0, the texture of the ends is laid around the axis (withPolarEnds())

	/** A full tube (a cylinder if innerRadius is 0), with its two ends. */
	public Tube(float innerRadius, float outerRadius, float length, int segments) {
		this(innerRadius, outerRadius, length, 0, 2 * Math.PI, segments);
	}

	/**
	 * A part of a tube, from startAngle to endAngle (radians, counter-clockwise around Z from the X axis), closed by its
	 * two cut faces, and by its two ends.
	 */
	public Tube(float innerRadius, float outerRadius, float length, double startAngle, double endAngle, int segments) {
		super("tube");
		if (innerRadius < 0 || outerRadius <= innerRadius || length <= 0) {
			throw new IllegalArgumentException("Wrong tube: radiuses " + innerRadius + ", " + outerRadius + ", length " + length);
		}
		this.innerRadius = innerRadius;
		this.outerRadius = outerRadius;
		this.length = length;
		this.startAngle = startAngle;
		this.endAngle = endAngle;
		this.segments = segments;
	}

	/** Leaves the two ends open, when they cannot be seen. To be called before the tube is built. */
	public Tube withoutCaps() {
		caps = false;
		return this;
	}

	/** The texture of all the surfaces, repeated every tile meters. To be called before the tube is built. */
	public Tube withTexture(Texture texture, float tile) {
		this.texture = texture;
		this.tile = tile;
		return this;
	}

	/**
	 * Another texture for the inner surface (the machined bore of a boss, in a painted casting). To be called after
	 * withTexture(), before the tube is built.
	 */
	public Tube withInnerTexture(Texture texture) {
		this.innerTexture = texture;
		return this;
	}

	/**
	 * Another texture for the two ends, laid flat like the texture of the tube (the machined face of a boss, around a
	 * painted cylinder). To be called after withTexture(), before the tube is built.
	 */
	public Tube withEndTexture(Texture texture) {
		this.endTexture = texture;
		this.endRepeats = 0;
		return this;
	}

	/**
	 * A texture laid around the axis on the two ends, repeated the given number of times around: its u goes around,
	 * its v from the inner to the outer radius. The face of a bearing: its cage and its rollers. To be called before the
	 * tube is built.
	 */
	public Tube withPolarEnds(Texture texture, int repeats) {
		this.endTexture = texture;
		this.endRepeats = repeats;
		return this;
	}

	boolean isFull() {
		return endAngle - startAngle >= 2 * Math.PI - 1e-6;
	}

	@Override
	protected void generate() {
		float h = length / 2;
		cylinder(this, outerRadius, -h, h, segments, startAngle, endAngle, true, texture, tile);
		if (innerRadius > 0) cylinder(this, innerRadius, -h, h, segments, startAngle, endAngle, false, innerTexture != null ? innerTexture : texture, tile);
		if (caps && endRepeats > 0) {
			polarAnnulus(this, innerRadius, outerRadius, h, 1, segments, endTexture, endRepeats);
			polarAnnulus(this, innerRadius, outerRadius, -h, -1, segments, endTexture, endRepeats);
		} else if (caps) {
			Texture ends = endTexture != null ? endTexture : texture;
			annulus(this, innerRadius, outerRadius, h, 1, segments, startAngle, endAngle, ends, tile);
			annulus(this, innerRadius, outerRadius, -h, -1, segments, startAngle, endAngle, ends, tile);
		}
		if (!isFull()) {
			cutFace(startAngle, -1);
			cutFace(endAngle, 1);
		}
	}

	/** A flat face where the part of tube is cut, at the given angle, seen from the side of the given sign. */
	void cutFace(double angle, int sign) {
		float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle), h = length / 2;
		// The face turned away from the inside of the part: perpendicular to the radius, towards growing angles at the end
		Vector3 normal = new Vector3(-sin * sign, cos * sign, 0);
		Vertex a = vertex(innerRadius * cos, innerRadius * sin, -h, normal), b = vertex(outerRadius * cos, outerRadius * sin, -h, normal);
		Vertex c = vertex(outerRadius * cos, outerRadius * sin, h, normal), d = vertex(innerRadius * cos, innerRadius * sin, h, normal);
		float[][] uv = texture == null ? null
				: new float[][] { { innerRadius / tile, -h / tile }, { outerRadius / tile, -h / tile }, { outerRadius / tile, h / tile }, { innerRadius / tile, h / tile } };
		addQuad(a, b, c, d, normal, texture, uv, null);
	}

	/**
	 * Adds to a shape a cylindrical surface of the given radius, from z0 to z1, between two angles, its normals
	 * pointing away from the axis (outward) or towards it (seen from inside: the bore of a ring, the rim of a wheel).
	 */
	static void cylinder(GearboxShape shape, float radius, float z0, float z1, int segments, double a0, double a1, boolean outward,
			Texture texture, float tile) {
		int n = arcSegments(segments, a0, a1);
		float sign = outward ? 1 : -1;
		Vertex[] bottom = new Vertex[n + 1], top = new Vertex[n + 1];
		for (int i = 0; i <= n; i++) {
			double angle = a0 + (a1 - a0) * i / n;
			float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
			bottom[i] = shape.vertex(radius * cos, radius * sin, z0, sign * cos, sign * sin, 0);
			top[i] = shape.vertex(radius * cos, radius * sin, z1, sign * cos, sign * sin, 0);
		}
		for (int i = 0; i < n; i++) {
			float[][] uv = null;
			if (texture != null) {
				float u0 = (float) (radius * (a0 + (a1 - a0) * i / n)) / tile, u1 = (float) (radius * (a0 + (a1 - a0) * (i + 1) / n)) / tile;
				uv = new float[][] { { u0, z0 / tile }, { u1, z0 / tile }, { u1, z1 / tile }, { u0, z1 / tile } };
			}
			Vertex a = bottom[i], b = bottom[i + 1], c = top[i + 1], d = top[i];
			shape.addQuad(a, b, c, d, sideOf(a, b, c, d), texture, uv, null);
		}
	}

	/**
	 * Adds to a shape a flat ring at z, between two radiuses (a disc if the inner one is 0) and two angles, seen from
	 * +Z (facing 1) or from -Z (facing -1).
	 */
	static void annulus(GearboxShape shape, float innerRadius, float outerRadius, float z, int facing, int segments, double a0, double a1,
			Texture texture, float tile) {
		int n = arcSegments(segments, a0, a1);
		Vector3 side = new Vector3(0, 0, facing);
		Vertex[] inner = new Vertex[n + 1], outer = new Vertex[n + 1];
		float[][] innerUV = new float[n + 1][], outerUV = new float[n + 1][];
		for (int i = 0; i <= n; i++) {
			double angle = a0 + (a1 - a0) * i / n;
			float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
			outer[i] = shape.vertex(outerRadius * cos, outerRadius * sin, z, side);
			outerUV[i] = new float[] { outerRadius * cos / tile, outerRadius * sin / tile };
			if (innerRadius > 0 || i == 0) inner[i] = shape.vertex(innerRadius * cos, innerRadius * sin, z, side);
			else inner[i] = inner[0]; // A disc: one vertex at the center
			innerUV[i] = new float[] { innerRadius * cos / tile, innerRadius * sin / tile };
		}
		for (int i = 0; i < n; i++) {
			if (innerRadius > 0) {
				shape.addQuad(inner[i], outer[i], outer[i + 1], inner[i + 1], side, texture,
						texture == null ? null : new float[][] { innerUV[i], outerUV[i], outerUV[i + 1], innerUV[i + 1] }, null);
			} else {
				shape.addTriangle(inner[0], outer[i], outer[i + 1], side, texture,
						texture == null ? null : new float[][] { innerUV[0], outerUV[i], outerUV[i + 1] }, null);
			}
		}
	}

	/**
	 * Adds to a shape a full flat ring at z, seen from +Z (facing 1) or -Z (facing -1), its texture laid around the
	 * axis: u from 0 to repeats around, v from 0 at the inner radius to 1 at the outer one. The number of segments is
	 * rounded to a multiple of the repeats, so that each repeat has whole segments. Seen from its side, u always goes
	 * counter-clockwise: on the face seen from -Z it is turned around (u decreases with the angle), so that a text along
	 * u reads the same way on both faces, instead of being mirrored on one of them.
	 */
	static void polarAnnulus(GearboxShape shape, float innerRadius, float outerRadius, float z, int facing, int segments, Texture texture,
			int repeats) {
		int perRepeat = Math.max(1, Math.round((float) segments / repeats));
		int n = perRepeat * repeats;
		Vector3 side = new Vector3(0, 0, facing);
		Vertex[] inner = new Vertex[n + 1], outer = new Vertex[n + 1];
		for (int i = 0; i <= n; i++) {
			double angle = 2 * Math.PI * i / n;
			float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
			outer[i] = shape.vertex(outerRadius * cos, outerRadius * sin, z, side);
			inner[i] = shape.vertex(innerRadius * cos, innerRadius * sin, z, side);
		}
		for (int i = 0; i < n; i++) {
			float u0 = facing * (float) i / perRepeat, u1 = facing * (float) (i + 1) / perRepeat;
			shape.addQuad(inner[i], outer[i], outer[i + 1], inner[i + 1], side, texture,
					new float[][] { { u0, 0 }, { u0, 1 }, { u1, 1 }, { u1, 0 } }, null);
		}
	}

	/** The number of segments of an arc: the segments of the full circle, in proportion of the angle, at least 1. */
	static int arcSegments(int segments, double a0, double a1) {
		return Math.max(1, (int) Math.round(segments * (a1 - a0) / (2 * Math.PI)));
	}

	public float getInnerRadius() {
		return innerRadius;
	}

	public float getOuterRadius() {
		return outerRadius;
	}

	public float getLength() {
		return length;
	}
}
