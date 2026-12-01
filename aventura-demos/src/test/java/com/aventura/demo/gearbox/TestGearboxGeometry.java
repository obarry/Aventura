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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

import com.aventura.math.vector.Vector3;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.triangle.Triangle;

/**
 * Tests of the geometry of the Gearbox demo: the involute teeth, the gears in mesh (their teeth never overlap, and touch),
 * the kinematics of the shafts, and the shapes of the casing.
 *
 * @since Nov 2026
 */
public class TestGearboxGeometry {

	private static GearboxTextures textures;

	/** The textures, computed once for all the tests. */
	static synchronized GearboxTextures textures() {
		if (textures == null) textures = new GearboxTextures();
		return textures;
	}

	@Test
	public void testGear_sizes() {
		System.out.println("***** Test Gearbox : the sizes of a gear *****");
		HelicalGear gear = new HelicalGear(20, 0.01f, 0.05f, 0, 0.03f);
		assertEquals("pitch radius m z / 2", 0.1f, gear.getPitchRadius(), 1e-6f);
		assertEquals("tip radius r + m", 0.11f, gear.getTipRadius(), 1e-6f);
		assertEquals("root radius r - 1.25 m", 0.0875f, gear.getRootRadius(), 1e-6f);
		assertEquals("base radius r cos 20", 0.1f * Math.cos(Math.toRadians(20)), gear.getBaseRadius(), 1e-6f);
		// On the pitch circle a tooth is half a pitch wide: its half-thickness is a quarter of the pitch angle
		assertEquals(gear.getPitchAngle() / 4, gear.halfThickness(gear.getPitchRadius()), 1e-6);
		assertTrue("the teeth get thinner towards the tip", gear.halfThickness(gear.getTipRadius()) < gear.halfThickness(gear.getPitchRadius()));
	}

	@Test
	public void testProfile_anglesIncrease() {
		System.out.println("***** Test Gearbox : the profile turns counter-clockwise *****");
		HelicalGear gear = new HelicalGear(19, 0.008f, 0.1f, 0.26f, 0.04f);
		List<HelicalGear.ProfilePoint> profile = gear.profile();
		assertEquals(19 * 2 * HelicalGear.FLANK_POINTS, profile.size());
		double previous = profile.get(0).angle;
		for (int i = 1; i < profile.size(); i++) {
			assertTrue("point " + i, profile.get(i).angle > previous);
			previous = profile.get(i).angle;
		}
		assertTrue("less than a turn", previous - profile.get(0).angle < 2 * Math.PI);
	}

	@Test
	public void testGear_trianglesTurnOutwards() {
		System.out.println("***** Test Gearbox : the triangles of a gear are seen from outside *****");
		HelicalGear gear = new HelicalGear(19, 0.008f, 0.1f, 0.26f, 0.04f);
		gear.build();
		assertTrue(gear.getNbTriangles() > 1000);
		for (Triangle t : gear.getTriangles()) {
			Vector3 normal = new Vector3(t.getV1().getPos(), t.getV2().getPos()).cross(new Vector3(t.getV1().getPos(), t.getV3().getPos()));
			Vector3 shading = t.getV1().getNormal().plus(t.getV2().getNormal()).plus(t.getV3().getNormal());
			assertTrue("the triangle faces the same side as its vertex normals", normal.dot(shading) > 0);
		}
	}

	@Test
	public void testWeb_holesRoundAndNoGapNorOverlap() {
		System.out.println("***** Test Gearbox : the web of a wheel and its holes *****");
		HelicalGear wheel = new HelicalGear(70, 0.012f, 0.16f, 0.26f, 0.08f).withWeb(0.03f, 0.045f, 0.135f, 0.2f, 6, 0.72f);
		wheel.build();
		float z = 0.045f / 2;
		double area = 0;
		int holeVertices = 0;
		double hubRadius = 0.135, rimRadius = wheel.getRootRadius() - 0.03, holeRadius = 0.72 * (rimRadius - hubRadius) / 2;
		for (Triangle t : wheel.getTriangles()) {
			Vertex[] v = { t.getV1(), t.getV2(), t.getV3() };
			boolean onWeb = true;
			for (Vertex x : v) onWeb &= Math.abs(x.getPos().getZ() - z) < 1e-6 && x.getNormal().getZ() > 0.99f;
			if (!onWeb) continue;
			Vector3 ab = new Vector3(v[0].getPos(), v[1].getPos()), ac = new Vector3(v[0].getPos(), v[2].getPos());
			area += ab.cross(ac).length() / 2;
		}
		// The faces of the web cover the ring between the hub and the rim, but the holes: no gap, no overlap (the circles
		// are polygons: within 1%)
		double expected = Math.PI * (rimRadius * rimRadius - hubRadius * hubRadius) - 6 * Math.PI * holeRadius * holeRadius;
		assertEquals(expected, area, expected * 0.01);
		// The holes are round: their walls have at least HOLE_SEGMENTS points per hole and per face
		for (Vertex x : wheel.getVertices()) {
			if (Math.abs(x.getNormal().getZ()) < 1e-6 && Math.abs(x.getPos().getZ() - z) < 1e-6) holeVertices++;
		}
		assertTrue("round holes: " + holeVertices, holeVertices >= 6 * HelicalGear.HOLE_SEGMENTS);
	}

	@Test
	public void testMesh_teethNeverOverlapAndTouch() {
		System.out.println("***** Test Gearbox : the teeth of the gears in mesh never overlap, and touch *****");
		Gearbox gearbox = new Gearbox(textures());
		HelicalGear[] gears = gearbox.getGears();
		for (int stage = 0; stage < 2; stage++) {
			HelicalGear driving = gears[2 * stage], driven = gears[2 * stage + 1];
			int drivingTeeth = driving.getTeeth(), drivenTeeth = driven.getTeeth();
			float distance = driving.getPitchRadius() + driven.getPitchRadius();
			double minClearance = Double.MAX_VALUE;
			for (int step = 0; step < 40; step++) {
				float drivingAngle = step * driving.getPitchAngle() / 40 * 3.3f; // Over three pitches
				float drivenAngle = Gearbox.drivenAngle(drivingAngle, drivingTeeth, drivenTeeth);
				for (float z : new float[] { -driving.getWidth() / 2, 0, driving.getWidth() / 2 }) {
					minClearance = Math.min(minClearance, clearance(driving, drivingAngle, 0, driven, drivenAngle, distance, z));
					minClearance = Math.min(minClearance, clearance(driven, drivenAngle, distance, driving, drivingAngle, 0, z));
				}
			}
			System.out.println("stage " + (stage + 1) + ": smallest clearance " + minClearance * 1000 + " mm");
			assertTrue("no overlap, stage " + (stage + 1) + ": " + minClearance, minClearance > -1e-4);
			assertTrue("the teeth touch, stage " + (stage + 1) + ": " + minClearance, minClearance < 0.1 * driving.getModule());
		}
		// The two stages are where the axes are
		assertEquals(Gearbox.Axis.INTERMEDIATE.x - Gearbox.Axis.INPUT.x, gears[0].getPitchRadius() + gears[1].getPitchRadius(), 1e-5f);
		assertEquals(Gearbox.Axis.OUTPUT.x - Gearbox.Axis.INTERMEDIATE.x, gears[2].getPitchRadius() + gears[3].getPitchRadius(), 1e-5f);
	}

	/**
	 * The smallest clearance, in meters, between the points of the teeth of gear a (centered at xa, turned by angleA) and
	 * the teeth of gear b (at xb, turned by angleB), in the slice z: negative if a point of a is inside a tooth of b. A
	 * point is inside a tooth of b if it is below the tip of b and closer to the middle of a tooth than half its
	 * thickness at that radius (or below the root: inside the body). The helix turns each gear by twistRate z.
	 */
	static double clearance(HelicalGear a, float angleA, float xa, HelicalGear b, float angleB, float xb, float z) {
		double min = Double.MAX_VALUE;
		double pitch = b.getPitchAngle();
		for (HelicalGear.ProfilePoint p : a.profile()) {
			double angle = p.angle + angleA + a.twistRate() * z;
			double x = xa + p.radius * Math.cos(angle) - xb, y = p.radius * Math.sin(angle);
			double radius = Math.hypot(x, y);
			if (radius > b.getTipRadius()) continue;
			double relative = Math.atan2(y, x) - angleB - b.twistRate() * z;
			double fromTooth = Math.abs(relative - Math.round(relative / pitch) * pitch); // Angle to the middle of the nearest tooth
			double clearance = radius < b.getRootRadius() ? radius - b.getRootRadius() : (fromTooth - b.halfThickness(radius)) * radius;
			min = Math.min(min, clearance);
		}
		return min;
	}

	@Test
	public void testKinematics_ratioAndDirections() {
		System.out.println("***** Test Gearbox : the shafts turn in the ratio of the teeth *****");
		assertEquals(81f / 19 * 70 / 20, Gearbox.ratio(), 1e-5f);
		Gearbox gearbox = new Gearbox(textures());
		gearbox.setInputAngle(0);
		float intermediate0 = gearbox.getIntermediate().getShaft().getAngle(), output0 = gearbox.getOutput().getShaft().getAngle();
		gearbox.setInputAngle(1);
		float intermediate1 = gearbox.getIntermediate().getShaft().getAngle(), output1 = gearbox.getOutput().getShaft().getAngle();
		assertEquals("the intermediate shaft turns the other way", -19f / 81, intermediate1 - intermediate0, 1e-5f);
		assertEquals("the output shaft turns the same way as the input, 14.9 times slower", 1 / Gearbox.ratio(), output1 - output0, 1e-5f);
	}

	@Test
	public void testBearings_innerRingAndCageTurn() {
		System.out.println("***** Test Gearbox : the inner rings and the cages of the bearings turn *****");
		Bearing bearing = new Bearing(0.035f, 0.075f, 0.09f, textures());
		// Raceways at 0.035 + 0.0088 and 0.075 - 0.0088: the cage turns at Ri / (Ri + Ro), a little less than half
		assertEquals(0.0438 / (0.0438 + 0.0662), bearing.getCageRatio(), 1e-4);
		assertTrue(bearing.getCageRatio() < 0.5f);
		// Square windows: about as many rollers as the space between the raceways fits on their middle circle
		assertEquals(Math.round(2 * Math.PI * 0.055 / 0.0224), bearing.getRollers());
		Gearbox gearbox = new Gearbox(textures());
		gearbox.setInputAngle(1);
		Bearing first = gearbox.getInput().getBearings().get(0);
		assertEquals("the inner ring turns with the shaft", 1, first.getInnerRingAngle(), 1e-6);
		assertEquals("the cage at its own speed", first.getCageRatio(), first.getCageAngle(), 1e-6);
		bearing.build();
		assertTrue("the ends of the rollers: a few triangles", bearing.getSubElements().size() == 3);
	}

	@Test
	public void testExplosion_movesTheShaftLinesOnly() {
		System.out.println("***** Test Gearbox : the exploded view *****");
		Gearbox gearbox = new Gearbox(textures());
		gearbox.setExplosion(1);
		assertTrue(gearbox.getIntermediate().getOffset().getZ() > gearbox.getInput().getOffset().getZ());
		assertTrue("the input goes left, the output right", gearbox.getInput().getOffset().getX() < 0 && gearbox.getOutput().getOffset().getX() > 0);
		gearbox.setExplosion(0);
		for (ShaftAssembly line : new ShaftAssembly[] { gearbox.getInput(), gearbox.getIntermediate(), gearbox.getOutput() }) {
			assertEquals(0, line.getOffset().length(), 0);
		}
	}

	@Test
	public void testSlab_notches() {
		System.out.println("***** Test Gearbox : a slab with a notch *****");
		Slab wall = new Slab("wall", -1, 0, 0, 1, 0.1f, 1).withNotch(0, 0.3f);
		assertEquals("the flat top", 1, wall.top(-0.5f), 1e-6f);
		assertEquals("the bottom of the notch", 0.7f, wall.top(0), 1e-6f);
		assertEquals(1 - Math.sqrt(0.09 - 0.01), wall.top(0.1f), 1e-6f);
		wall.build();
		// In the notch, the normals of the top point to the axis of the notch, at (0, z1)
		for (Vertex v : wall.getVertices()) {
			float x = v.getPos().getX(), z = v.getPos().getZ();
			if (Math.abs(x) < 0.29f && z < 0.99f && z > 0.69f && Math.abs(v.getNormal().getY()) < 1e-6f && Math.abs(v.getNormal().getX()) < 0.99f) {
				Vector3 toAxis = new Vector3(-x, 0, 1 - z).normalize();
				assertEquals(1, v.getNormal().dot(toAxis), 1e-4f);
			}
		}
	}

	@Test
	public void testSlab_splitTop() {
		System.out.println("***** Test Gearbox : a slab and its top split apart *****");
		Slab whole = new Slab("wall", -1, 0, 0, 1, 0.1f, 1).withNotch(0, 0.3f);
		whole.build();
		Slab wall = new Slab("wall", -1, 0, 0, 1, 0.1f, 1).withNotch(0, 0.3f);
		Slab top = wall.splitTop("top");
		wall.build();
		top.build();
		assertEquals("the same faces, shared between the two", whole.getNbTriangles(), wall.getNbTriangles() + top.getNbTriangles());
		assertEquals("the notch is in the top too", 0.7f, top.top(0), 1e-6f);
		for (Vertex v : top.getVertices()) {
			assertTrue("the top only: no face seen along Y or from below", v.getNormal().getZ() >= 0 && Math.abs(v.getNormal().getY()) < 1e-6f);
		}
	}

	@Test
	public void testTube_halfAndFull() {
		System.out.println("***** Test Gearbox : tubes *****");
		Tube full = new Tube(0.1f, 0.2f, 0.5f, 16);
		full.build();
		// Outer and inner cylinders (2 x 16 quads), two ends (2 x 16 quads): 64 quads
		assertEquals(128, full.getNbTriangles());
		Tube half = new Tube(0.1f, 0.2f, 0.5f, 0, Math.PI, 16);
		half.build();
		assertEquals("half of it, and the two cut faces", 64 + 4, half.getNbTriangles());
		Tube rod = new Tube(0, 0.2f, 0.5f, 16);
		rod.build();
		assertEquals("a cylinder: no inner surface, its ends are discs", 16 * 2 + 2 * 16, rod.getNbTriangles());
	}
}
