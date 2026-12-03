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
import java.util.Locale;

import com.aventura.math.transform.Rotation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.model.material.Reflectivity;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;

/**
 * A cylindrical roller bearing, around the Z axis, centered on its origin: an outer ring held by the casing, an inner
 * ring on the shaft, and between them the rollers, held apart by a brass cage.
 * <pre>
 *   seen along the axis:            cut along the axis (half):
 *        outer ring                   ##########   outer ring, flush with the face of the bearing
 *     .-------------.                    [o]        the end of a roller, in front of the cage
 *    /  [o] [o] [o]  \  cage           |=====|      the cage, recessed
 *   |  [o]  .---. [o] |               ##########   inner ring, on the shaft
 *   |       |   |     |
 * </pre>
 *
 * <h2>What turns, and how fast</h2>
 * The outer ring is held by the casing. The inner ring turns with the shaft ({@link #setShaftAngle}). Each roller rolls
 * between the two rings without slipping: on the fixed outer ring its point of contact does not move, on the inner ring
 * it moves at the speed of the inner raceway, w Ri. Its center, halfway, moves at half that speed, w Ri / 2, on a
 * circle of radius (Ri + Ro) / 2: the rollers, and the cage that holds them, turn at
 * <pre>
 *   w cage = w shaft Ri / (Ri + Ro)
 * </pre>
 * a little less than half the speed of the shaft (0.40 for the bearings of the input shaft): the classic result of the
 * kinematics of bearings, an epicyclic train whose planets are the rollers. Ri and Ro are the radiuses of the
 * raceways: the outer radius of the inner ring, the inner radius of the outer ring.
 *
 * <h2>Cheap details</h2>
 * Everything that would cost many triangles is in textures, laid around the axis ({@link Tube#withPolarEnds}): the
 * windows of the cage, and the designation engraved on the faces of the rings (on the inner ring, it is what shows that
 * it turns). Only the ends of the rollers are geometry: a small disc each, in front of its window, whose normals lean
 * outwards at its edge, so that it looks slightly domed and catches the light like a steel roller. On each face of the
 * bearing, the depths step back: the rings, flush; the ends of the rollers, a little recessed; the cage, behind them.
 *
 * @since Nov 2026
 */
public class Bearing extends Element {

	/**
	 * The ground steel of the rings and the rollers: darker than a plastic, as most of what a metal shows is what it
	 * reflects, here the studio, a little blurred on the rings, sharp on the polished rollers (see Shaft.STEEL). The cage
	 * does not reflect: its windows, dark in its texture, would reflect as much as its bars.
	 */
	public static final Color RING_COLOR = new Color(132, 136, 142);
	public static final Color RING_SPECULAR = new Color(235, 235, 235);
	public static final float RING_SHININESS = 60;
	public static final float RING_REFLECTIVITY = Reflectivity.STEEL * 0.9f, RING_BLUR = 1f;
	public static final Color ROLLER_COLOR = new Color(124, 128, 136);
	public static final float ROLLER_SHININESS = 80;
	public static final float ROLLER_REFLECTIVITY = Reflectivity.STEEL, ROLLER_BLUR = 0.5f;

	/** The radial thickness of each ring, as a fraction of the space between the bore and the outside. */
	static final float RING_THICKNESS = 0.22f;
	/** The faces of the cage, and the ends of the rollers, as fractions of the width of the bearing. */
	static final float CAGE_WIDTH = 0.8f, ROLLER_LENGTH = 0.83f;
	/** The radius of a roller, as a fraction of the space between the raceways. */
	static final float ROLLER_RADIUS = 0.36f;
	static final int SEGMENTS = 48, ROLLER_SEGMENTS = 10;

	protected final float innerRadius, outerRadius, width;
	protected final float innerRaceway, outerRaceway;
	protected final int rollers;
	protected final Tube outerRing, innerRing;
	protected final Element cage;   // The cage and the ends of the rollers, turning together
	protected float innerRingAngle, cageAngle;

	/**
	 * @param innerRadius the radius of the shaft
	 * @param outerRadius the radius of the bore of the casing
	 * @param width       the width, along the axis
	 * @param textures    the textures of the gearbox (the cage, the markings of the rings)
	 */
	public Bearing(float innerRadius, float outerRadius, float width, GearboxTextures textures) {
		super("bearing");
		this.innerRadius = innerRadius;
		this.outerRadius = outerRadius;
		this.width = width;
		float thickness = (outerRadius - innerRadius) * RING_THICKNESS;
		innerRaceway = innerRadius + thickness;
		outerRaceway = outerRadius - thickness;

		// The rings, engraved with the designation of the bearing (bore x outside diameter x width, in mm)
		String designation = String.format(Locale.ROOT, "AVENTURA  NU %.0f x %.0f x %.0f", 2000 * innerRadius, 2000 * outerRadius, 1000 * width);
		outerRing = new Tube(outerRaceway, outerRadius, width, SEGMENTS);
		innerRing = new Tube(innerRadius, innerRaceway, width, SEGMENTS);
		for (Tube ring : new Tube[] { outerRing, innerRing }) {
			ring.withTexture(textures.turnedSteel, GearboxTextures.STEEL_TILE).withPolarEnds(textures.ringMarking(designation), 2);
			ring.setColor(RING_COLOR);
			ring.setSpecularColor(RING_SPECULAR);
			ring.setSpecularExp(RING_SHININESS);
			ring.setReflectionMap(textures.studio, RING_REFLECTIVITY, RING_BLUR);
			addElement(ring);
		}

		// The cage: as many square windows as the space between the raceways fits on its middle circle
		float middle = (innerRaceway + outerRaceway) / 2, height = outerRaceway - innerRaceway;
		rollers = Math.max(8, Math.round((float) (2 * Math.PI * middle / height)));
		cage = new Element("cage and rollers");
		float gap = height * 0.02f; // The cage does not touch the rings: no surface of the cage at the radius of a raceway
		Tube cageTube = new Tube(innerRaceway + gap, outerRaceway - gap, width * CAGE_WIDTH, rollers * 4).withPolarEnds(textures.cage, rollers);
		cageTube.setColor(Color.WHITE);
		cageTube.setSpecularColor(new Color(150, 130, 90));
		cageTube.setSpecularExp(20);
		cage.addElement(cageTube);
		RollerEnds ends = new RollerEnds(rollers, middle, height * ROLLER_RADIUS, width * ROLLER_LENGTH / 2);
		ends.setColor(ROLLER_COLOR);
		ends.setSpecularColor(RING_SPECULAR);
		ends.setSpecularExp(ROLLER_SHININESS);
		ends.setReflectionMap(textures.studio, ROLLER_REFLECTIVITY, ROLLER_BLUR);
		cage.addElement(ends);
		addElement(cage);
	}

	/** Places the bearing at the given position along its axis (z), in the frame of its parent. */
	public Bearing at(float z) {
		setTransformation(new Translation(new Vector3(0, 0, z)));
		return this;
	}

	/**
	 * Turns the inner ring with the shaft, to the given angle, and the cage and the rollers at their own speed (see the
	 * class comment). The outer ring does not turn.
	 */
	public void setShaftAngle(float angle) {
		innerRingAngle = angle;
		cageAngle = angle * getCageRatio();
		innerRing.setTransformation(new Rotation(innerRingAngle, Vector3.zAxis()));
		cage.setTransformation(new Rotation(cageAngle, Vector3.zAxis()));
	}

	public float getInnerRingAngle() {
		return innerRingAngle;
	}

	public float getCageAngle() {
		return cageAngle;
	}

	/** The speed of the cage for a speed 1 of the shaft: Ri / (Ri + Ro). */
	public float getCageRatio() {
		return innerRaceway / (innerRaceway + outerRaceway);
	}

	public float getInnerRadius() {
		return innerRadius;
	}

	public float getOuterRadius() {
		return outerRadius;
	}

	public float getWidth() {
		return width;
	}

	public int getRollers() {
		return rollers;
	}

	/**
	 * The ends of the rollers, on both faces of the bearing: one small disc per roller and per face, in the middle of a
	 * window of the cage (the windows are centered at the angles (k + 1/2) 2 pi / rollers, where Tube.withPolarEnds()
	 * lays them). A fan of triangles around its center, whose normals lean outwards at the edge: lit, the disc looks
	 * slightly domed, like the chamfered end of a roller, for the price of a flat disc.
	 */
	static class RollerEnds extends GearboxShape {

		/** How much the normals lean at the edge of a disc. */
		static final float DOME = 0.6f;

		final int count;
		final float pitchRadius, radius, z;

		RollerEnds(int count, float pitchRadius, float radius, float z) {
			super("roller ends");
			this.count = count;
			this.pitchRadius = pitchRadius;
			this.radius = radius;
			this.z = z;
		}

		@Override
		protected void generate() {
			for (int k = 0; k < count; k++) {
				double angle = 2 * Math.PI * (k + 0.5) / count;
				float cx = pitchRadius * (float) Math.cos(angle), cy = pitchRadius * (float) Math.sin(angle);
				for (int facing : new int[] { -1, 1 }) {
					Vector3 side = new Vector3(0, 0, facing);
					Vertex center = vertex(cx, cy, facing * z, side);
					Vertex[] rim = new Vertex[ROLLER_SEGMENTS];
					for (int i = 0; i < ROLLER_SEGMENTS; i++) {
						double a = 2 * Math.PI * i / ROLLER_SEGMENTS;
						float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
						rim[i] = vertex(cx + radius * cos, cy + radius * sin, facing * z, DOME * cos, DOME * sin, facing);
					}
					for (int i = 0; i < ROLLER_SEGMENTS; i++) addTriangle(center, rim[i], rim[(i + 1) % ROLLER_SEGMENTS], side);
				}
			}
		}
	}
}
