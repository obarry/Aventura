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

import com.aventura.math.vector.Vector3;
import com.aventura.model.world.Vertex;

/**
 * A helical spur gear, written from scratch: involute teeth twisted along a helix, around the Z axis, centered on the
 * origin (its faces at z = -width / 2 and z = +width / 2). A small gear (a pinion) is solid down to its bore; a large
 * one (a wheel) is a rim carrying the teeth, a thin web pierced with round holes to make it lighter, and a hub on the
 * shaft.
 * <pre>
 *   wheel, cut along its axis:              one tooth, seen along the axis:
 *
 *    teeth  ##          ##                         tip  ___
 *    rim    ##          ##   rim radius               /   \   involute flanks
 *    web     |  O    O  |    (holes O)               |     |
 *    hub    [=]        [=]   hub radius          ___/       \___  root
 *    bore  ----- axis -----                          pitch circle: the teeth roll on it
 * </pre>
 *
 * <h2>The teeth: an involute profile</h2>
 * The flank of a tooth is an <b>involute of a circle</b>: the curve drawn by the end of a string unwound from a circle,
 * the base circle. Two involute gears in mesh touch along a straight line, and turn at a constant ratio whatever the
 * point of contact: the reason all the gears of the world are cut this way. The sizes come from the module m (the
 * pitch circle has a diameter of m times the number of teeth), as in the standards:
 * <ul>
 * <li>pitch radius r = m z / 2, where two gears in mesh roll on each other: the distance between their axes is the sum
 *     of their pitch radiuses;</li>
 * <li>base radius rb = r cos(20 degrees), the pressure angle of the standard;</li>
 * <li>tip radius r + m, root radius r - 1.25 m;</li>
 * <li>on the pitch circle, a tooth and a gap have the same width, half of the pitch 2 pi r / z.</li>
 * </ul>
 * At a radius R above the base circle, the half-thickness of a tooth, as an angle, is
 * psi(R) = pi / (2 z) + inv(alpha) - inv(alpha_R), where inv(a) = tan(a) - a is the involute function, alpha the pressure
 * angle and alpha_R = acos(rb / R). Below the base circle (on the small gears) the flank goes straight down to the root.
 *
 * <h2>The helix</h2>
 * The teeth of a helical gear are not parallel to the axis: the profile turns as it goes along the axis, by
 * tan(helix angle) / r radians per meter. Two helical gears in mesh have helixes of opposite hands. The teeth enter the
 * mesh progressively, which makes them quieter than straight teeth; here it makes the highlights run along the teeth.
 * The surface is cut into slices along the axis, enough for the twist of a slice to stay small.
 *
 * <h2>Normals</h2>
 * Each vertex of a flank gets the normal of the ideal surface (see {@link GearboxShape}): in the plane of the profile,
 * perpendicular to the curve, then tilted along the axis by the helix (the normal must also be perpendicular to the
 * direction of the tooth, which leans by the helix). The flanks are smooth; the edges at the tip and at the root are
 * sharp (two vertices, one for each face).
 *
 * @since Nov 2026
 */
public class HelicalGear extends GearboxShape {

	/** Pressure angle of the standard, 20 degrees. */
	public static final double PRESSURE_ANGLE = Math.toRadians(20);
	/** Number of points on each flank of a tooth, from the root to the tip. */
	static final int FLANK_POINTS = 4;
	/** The largest twist of a slice of the helix, in radians: more slices on the small gears, whose teeth turn faster. */
	static final double MAX_SLICE_TWIST = 0.035;
	/** The number of equal steps around a hole of the web (plus the four corners of its sector, see generateWebSector()). */
	static final int HOLE_SEGMENTS = 32;

	protected final int teeth;
	protected final float module, width, helixAngle, boreRadius;
	protected final float pitchRadius, baseRadius, tipRadius, rootRadius;

	// The wheel: a rim, a web with holes and a hub (none for a solid gear, see withWeb())
	protected boolean webbed = false;
	protected float rimRadius, webThickness, hubRadius, hubLength;
	protected int holes;
	protected float holeRadius;

	/**
	 * A solid gear, down to its bore.
	 *
	 * @param teeth      number of teeth
	 * @param module     the module, in meters (the pitch diameter is module x teeth)
	 * @param width      the width of the teeth, along the axis
	 * @param helixAngle the helix angle, in radians: positive for a right hand helix, negative for a left hand one
	 * @param boreRadius the radius of the shaft it is mounted on
	 */
	public HelicalGear(int teeth, float module, float width, float helixAngle, float boreRadius) {
		super("gear z" + teeth);
		if (teeth < 8) throw new IllegalArgumentException("A gear needs at least 8 teeth: " + teeth);
		this.teeth = teeth;
		this.module = module;
		this.width = width;
		this.helixAngle = helixAngle;
		this.boreRadius = boreRadius;
		pitchRadius = module * teeth / 2;
		baseRadius = (float) (pitchRadius * Math.cos(PRESSURE_ANGLE));
		tipRadius = pitchRadius + module;
		rootRadius = pitchRadius - 1.25f * module;
		if (boreRadius >= rootRadius) throw new IllegalArgumentException("The bore is larger than the root of the teeth: " + boreRadius);
	}

	/**
	 * Makes this gear a wheel: a rim under the teeth, a thin web pierced with holes, a hub. To be called before the
	 * gear is built.
	 *
	 * @param rimDepth     depth of the rim under the root of the teeth
	 * @param webThickness thickness of the web, along the axis, less than the width
	 * @param hubRadius    outer radius of the hub
	 * @param hubLength    length of the hub along the axis (it may be longer than the width)
	 * @param holes        number of holes in the web (0 for none)
	 * @param holeRatio    diameter of the holes, as a fraction of the height of the web (rim radius - hub radius)
	 * @return this gear
	 */
	public HelicalGear withWeb(float rimDepth, float webThickness, float hubRadius, float hubLength, int holes, float holeRatio) {
		this.webbed = true;
		this.rimRadius = rootRadius - rimDepth;
		this.webThickness = webThickness;
		this.hubRadius = hubRadius;
		this.hubLength = hubLength;
		this.holes = holes;
		this.holeRadius = holeRatio * (rimRadius - hubRadius) / 2;
		if (hubRadius <= boreRadius || rimRadius <= hubRadius || webThickness >= width) {
			throw new IllegalArgumentException("Inconsistent web: bore " + boreRadius + ", hub " + hubRadius + ", rim " + rimRadius);
		}
		return this;
	}

	// ----- The profile of the teeth -----

	/** The involute function inv(a) = tan(a) - a. */
	static double involute(double angle) {
		return Math.tan(angle) - angle;
	}

	/** Half the angular thickness of a tooth at the given radius (see the class comment). */
	double halfThickness(double radius) {
		double r = Math.max(radius, baseRadius); // Below the base circle the flank is radial
		double alphaR = Math.acos(baseRadius / r);
		return Math.PI / (2 * teeth) + involute(PRESSURE_ANGLE) - involute(alphaR);
	}

	/**
	 * A point of the profile, in the plane of a face (polar coordinates), and whether it is a sharp corner (the tip
	 * and the root of the flanks).
	 */
	static class ProfilePoint {
		final double angle, radius;
		final boolean corner;

		ProfilePoint(double angle, double radius, boolean corner) {
			this.angle = angle;
			this.radius = radius;
			this.corner = corner;
		}

		float x() {
			return (float) (radius * Math.cos(angle));
		}

		float y() {
			return (float) (radius * Math.sin(angle));
		}
	}

	/**
	 * The profile of all the teeth, counter-clockwise from the root of the first flank of the first tooth: for each
	 * tooth, its rising flank (from the root to the tip), then its falling flank. The tip and the gap between two
	 * teeth are the straight lines that join them. The angle increases all along: the profile can be zipped with a
	 * circle (see faceRing()).
	 */
	List<ProfilePoint> profile() {
		List<ProfilePoint> points = new ArrayList<ProfilePoint>();
		for (int k = 0; k < teeth; k++) {
			double center = 2 * Math.PI * k / teeth;
			for (int i = 0; i < FLANK_POINTS; i++) { // Rising flank: the angle grows as the tooth gets thinner
				double radius = rootRadius + (tipRadius - rootRadius) * i / (FLANK_POINTS - 1);
				points.add(new ProfilePoint(center - halfThickness(radius), radius, i == 0 || i == FLANK_POINTS - 1));
			}
			for (int i = FLANK_POINTS - 1; i >= 0; i--) { // Falling flank
				double radius = rootRadius + (tipRadius - rootRadius) * i / (FLANK_POINTS - 1);
				points.add(new ProfilePoint(center + halfThickness(radius), radius, i == 0 || i == FLANK_POINTS - 1));
			}
		}
		return points;
	}

	/** Twist of the helix, in radians per meter along the axis. */
	float twistRate() {
		return (float) Math.tan(helixAngle) / pitchRadius;
	}

	// ----- Generation -----

	@Override
	protected void generate() {
		List<ProfilePoint> profile = profile();
		generateFlanks(profile);
		float innerRadius = webbed ? rimRadius : boreRadius;
		generateFace(profile, width / 2, innerRadius);
		generateFace(profile, -width / 2, innerRadius);
		if (webbed) generateWheelBody();
	}

	/**
	 * The surface of the teeth, slice by slice along the axis. Each point of the profile gives one vertex per slice
	 * (two at a corner: one for the segment before it, one for the segment after it, each with its own normal), and each
	 * segment of the profile a band of quads from one slice to the next.
	 */
	void generateFlanks(List<ProfilePoint> profile) {
		int n = profile.size();
		float rate = twistRate();
		int slices = Math.max(2, (int) Math.ceil(Math.abs(rate * width) / MAX_SLICE_TWIST));

		// The outward normal of each segment, in the plane of the profile: the profile turns counter-clockwise, so the
		// outside is on the right of the segment
		double[][] segmentNormal = new double[n][];
		for (int i = 0; i < n; i++) {
			ProfilePoint p = profile.get(i), q = profile.get((i + 1) % n);
			double dx = q.x() - p.x(), dy = q.y() - p.y(), length = Math.hypot(dx, dy);
			segmentNormal[i] = new double[] { dy / length, -dx / length };
		}

		// before[s][i]: vertex of point i for the segment that ends there; after[s][i]: for the segment that starts there
		Vertex[][] before = new Vertex[slices + 1][n], after = new Vertex[slices + 1][n];
		for (int s = 0; s <= slices; s++) {
			float z = -width / 2 + width * s / slices;
			double twist = rate * z;
			for (int i = 0; i < n; i++) {
				ProfilePoint p = profile.get(i);
				double[] in = segmentNormal[(i + n - 1) % n], out = segmentNormal[i];
				if (p.corner) {
					before[s][i] = flankVertex(p, z, twist, in);
					after[s][i] = flankVertex(p, z, twist, out);
				} else {
					Vertex v = flankVertex(p, z, twist, new double[] { in[0] + out[0], in[1] + out[1] });
					before[s][i] = v;
					after[s][i] = v;
				}
			}
		}
		for (int s = 0; s < slices; s++) {
			for (int i = 0; i < n; i++) {
				int j = (i + 1) % n;
				Vertex a = after[s][i], b = before[s][j], c = before[s + 1][j], d = after[s + 1][i];
				addQuad(a, b, c, d, sideOf(a, b, c, d));
			}
		}
	}

	/**
	 * A vertex of the flank: the point of the profile turned by the twist of the helix at this z, and its normal. The
	 * normal n of the profile, turned by the twist, must be tilted along the axis so that it is also perpendicular to
	 * the helix: the point P moves along the helix by (twistRate (Z x P) + Z) per meter, so n.z = -twistRate n.(Z x P).
	 */
	Vertex flankVertex(ProfilePoint p, float z, double twist, double[] normal) {
		double angle = p.angle + twist, cos = Math.cos(twist), sin = Math.sin(twist);
		float x = (float) (p.radius * Math.cos(angle)), y = (float) (p.radius * Math.sin(angle));
		double nx = normal[0] * cos - normal[1] * sin, ny = normal[0] * sin + normal[1] * cos;
		double nz = -twistRate() * (nx * -y + ny * x); // Z x P = (-y, x, 0)
		return vertex(x, y, z, (float) nx, (float) ny, (float) nz);
	}

	/**
	 * A flat face of the gear, at z, between the profile of the teeth (turned by the helix at this z) and a circle of
	 * the given radius: the rim of a wheel, the bore of a solid gear.
	 */
	void generateFace(List<ProfilePoint> profile, float z, float innerRadius) {
		double twist = twistRate() * z;
		Vector3 side = new Vector3(0, 0, Math.signum(z));
		List<Vertex> outer = new ArrayList<Vertex>();
		List<Double> outerAngles = new ArrayList<Double>();
		for (ProfilePoint p : profile) {
			double angle = p.angle + twist;
			outer.add(vertex((float) (p.radius * Math.cos(angle)), (float) (p.radius * Math.sin(angle)), z, side));
			outerAngles.add(angle);
		}
		// The inner circle: two points per tooth, starting at the angle of the first point of the profile
		int m = 2 * teeth;
		List<Vertex> inner = new ArrayList<Vertex>();
		List<Double> innerAngles = new ArrayList<Double>();
		double start = outerAngles.get(0);
		for (int j = 0; j < m; j++) {
			double angle = start + 2 * Math.PI * j / m;
			inner.add(vertex((float) (innerRadius * Math.cos(angle)), (float) (innerRadius * Math.sin(angle)), z, side));
			innerAngles.add(angle);
		}
		zip(outer, outerAngles, inner, innerAngles, side);
	}

	/**
	 * Joins two closed curves around the axis, an outer one and an inner one, by triangles: both are walked by
	 * increasing angle, and at each step the curve whose next point comes first advances (the classic "zipper"). Both
	 * lists start at about the same angle.
	 */
	void zip(List<Vertex> outer, List<Double> outerAngles, List<Vertex> inner, List<Double> innerAngles, Vector3 side) {
		int n = outer.size(), m = inner.size();
		double origin = outerAngles.get(0);
		int i = 0, j = 0;
		while (i < n || j < m) {
			double nextOuter = i < n ? unwrap(outerAngles.get((i + 1) % n), origin, i + 1 == n) : Double.MAX_VALUE;
			double nextInner = j < m ? unwrap(innerAngles.get((j + 1) % m), origin, j + 1 == m) : Double.MAX_VALUE;
			if (nextOuter <= nextInner) {
				addTriangle(outer.get(i % n), outer.get((i + 1) % n), inner.get(j % m), side);
				i++;
			} else {
				addTriangle(outer.get(i % n), inner.get((j + 1) % m), inner.get(j % m), side);
				j++;
			}
		}
	}

	/** An angle counted from the origin, in [0, 2 pi[, or 2 pi for the point that closes the curve. */
	static double unwrap(double angle, double origin, boolean closing) {
		if (closing) return 2 * Math.PI;
		double a = (angle - origin) % (2 * Math.PI);
		return a < 0 ? a + 2 * Math.PI : a;
	}

	/**
	 * The body of a wheel, under the teeth: the inside of the rim, the two faces of the web with their holes, the walls
	 * of the holes, the hub.
	 */
	void generateWheelBody() {
		int segments = Math.max(48, teeth);
		float w = webThickness / 2;
		// The inside of the rim, from the faces of the gear to the web, seen from the axis
		Tube.cylinder(this, rimRadius, -width / 2, -w, segments, 0, 2 * Math.PI, false, null, 0);
		Tube.cylinder(this, rimRadius, w, width / 2, segments, 0, 2 * Math.PI, false, null, 0);
		// The hub, outside, from the web to its ends, and its ends
		Tube.cylinder(this, hubRadius, -hubLength / 2, -w, 32, 0, 2 * Math.PI, true, null, 0);
		Tube.cylinder(this, hubRadius, w, hubLength / 2, 32, 0, 2 * Math.PI, true, null, 0);
		Tube.annulus(this, boreRadius, hubRadius, hubLength / 2, 1, 32, 0, 2 * Math.PI, null, 0);
		Tube.annulus(this, boreRadius, hubRadius, -hubLength / 2, -1, 32, 0, 2 * Math.PI, null, 0);
		// The web, sector by sector
		if (holes == 0) {
			Tube.annulus(this, hubRadius, rimRadius, w, 1, segments, 0, 2 * Math.PI, null, 0);
			Tube.annulus(this, hubRadius, rimRadius, -w, -1, segments, 0, 2 * Math.PI, null, 0);
		} else {
			for (int k = 0; k < holes; k++) {
				double a = 2 * Math.PI * k / holes, b = 2 * Math.PI * (k + 1) / holes;
				generateWebSector(a, b);
			}
		}
	}

	/**
	 * One sector of the web, between two angles, with a hole in its middle. The circle of the hole is joined to the edge
	 * of the sector (inner arc, side, outer arc, side): around the center c of the hole, in HOLE_SEGMENTS equal steps, a
	 * point of the circle and the point of the edge in the same direction from c (where a ray from c leaves the sector),
	 * plus the four corners of the sector, each with the point of the circle in its direction. Seen from c, the edge is
	 * walked once around, so the quads do not overlap.
	 * <pre>
	 *      outer arc
	 *    +-----------+
	 *    |  .-----.  |     a ray from c, every 360 / HOLE_SEGMENTS degrees:
	 *    |  |  c ---------> a point of the hole, a point of the edge
	 *    |  '-----'  |
	 *    +-----------+
	 *      inner arc
	 * </pre>
	 * The equal steps make the hole round: it was first joined point by point to an edge cut in equal parts, which left
	 * steps of up to 40 degrees around the hole where the sides of the sector are long. The steps are symmetric around the
	 * axis of the sector (the first ray points away from the axis of the gear), so that the two sectors on each side of a
	 * side line put their points at the same places on it: the faces of the web have no crack there. Then the wall of the
	 * hole, a short cylinder seen from inside, its normals towards the center, smooth.
	 */
	void generateWebSector(double a, double b) {
		double[] center = polar((hubRadius + rimRadius) / 2, (a + b) / 2);
		double axis = (a + b) / 2; // The direction of the center of the hole from the axis of the gear
		// The directions from the center: the equal steps, and the four corners of the sector, in increasing order
		List<Double> directions = new ArrayList<Double>();
		for (int i = 0; i < HOLE_SEGMENTS; i++) directions.add(axis + 2 * Math.PI * i / HOLE_SEGMENTS);
		double[][] corners = { polar(hubRadius, a), polar(rimRadius, a), polar(rimRadius, b), polar(hubRadius, b) };
		for (double[] corner : corners) {
			double direction = Math.atan2(corner[1] - center[1], corner[0] - center[0]);
			while (direction < axis) direction += 2 * Math.PI;
			directions.add(direction);
		}
		java.util.Collections.sort(directions);
		int k = directions.size();
		List<double[]> edge = new ArrayList<double[]>();
		double[][] hole = new double[k][];
		for (int i = 0; i < k; i++) {
			double direction = directions.get(i);
			edge.add(edgePoint(center, direction, a, b));
			hole[i] = new double[] { center[0] + holeRadius * Math.cos(direction), center[1] + holeRadius * Math.sin(direction) };
		}
		for (float z : new float[] { webThickness / 2, -webThickness / 2 }) {
			Vector3 side = new Vector3(0, 0, Math.signum(z));
			Vertex[] e = new Vertex[k], h = new Vertex[k];
			for (int i = 0; i < k; i++) {
				e[i] = vertex((float) edge.get(i)[0], (float) edge.get(i)[1], z, side);
				h[i] = vertex((float) hole[i][0], (float) hole[i][1], z, side);
			}
			for (int i = 0; i < k; i++) {
				int j = (i + 1) % k;
				addQuad(e[i], e[j], h[j], h[i], side);
			}
		}
		// The wall of the hole, its normals towards its center
		Vertex[] bottom = new Vertex[k], top = new Vertex[k];
		for (int i = 0; i < k; i++) {
			float nx = (float) (center[0] - hole[i][0]), ny = (float) (center[1] - hole[i][1]);
			bottom[i] = vertex((float) hole[i][0], (float) hole[i][1], -webThickness / 2, nx, ny, 0);
			top[i] = vertex((float) hole[i][0], (float) hole[i][1], webThickness / 2, nx, ny, 0);
		}
		for (int i = 0; i < k; i++) {
			int j = (i + 1) % k;
			addQuad(bottom[i], bottom[j], top[j], top[i], sideOf(bottom[i], bottom[j], top[j], top[i]));
		}
	}

	/**
	 * Where a ray from the center of a hole, in the given direction, leaves the sector of the web between the angles a
	 * and b: the nearest of its crossings with the outer arc (always, the center is inside it), the inner arc (when the
	 * ray goes towards the hub) and the two side lines (when the crossing is between the hub and the rim).
	 */
	double[] edgePoint(double[] c, double direction, double a, double b) {
		double dx = Math.cos(direction), dy = Math.sin(direction);
		double along = c[0] * dx + c[1] * dy, c2 = c[0] * c[0] + c[1] * c[1];
		// Outer circle: |c + t d|^2 = rim^2, c inside: the positive root
		double t = -along + Math.sqrt(along * along - (c2 - rimRadius * rimRadius));
		// Inner circle, c outside: the nearer root, if the ray meets it ahead
		double discriminant = along * along - (c2 - hubRadius * hubRadius);
		if (discriminant >= 0) {
			double ti = -along - Math.sqrt(discriminant);
			if (ti > 0) t = Math.min(t, ti);
		}
		// The side lines, from the axis at the angles a and b: c + t d = s u, so t = -(u x c) / (u x d)
		for (double angle : new double[] { a, b }) {
			double ux = Math.cos(angle), uy = Math.sin(angle);
			double cross = ux * dy - uy * dx;
			if (Math.abs(cross) < 1e-12) continue;
			double ts = -(ux * c[1] - uy * c[0]) / cross;
			double s = (c[0] + ts * dx) * ux + (c[1] + ts * dy) * uy;
			if (ts > 0 && s >= hubRadius - 1e-9 && s <= rimRadius + 1e-9) t = Math.min(t, ts);
		}
		return new double[] { c[0] + t * dx, c[1] + t * dy };
	}

	static double[] polar(double radius, double angle) {
		return new double[] { radius * Math.cos(angle), radius * Math.sin(angle) };
	}

	// ----- Accessors -----

	public int getTeeth() {
		return teeth;
	}

	public float getModule() {
		return module;
	}

	public float getWidth() {
		return width;
	}

	public float getHelixAngle() {
		return helixAngle;
	}

	public float getPitchRadius() {
		return pitchRadius;
	}

	public float getBaseRadius() {
		return baseRadius;
	}

	public float getTipRadius() {
		return tipRadius;
	}

	public float getRootRadius() {
		return rootRadius;
	}

	/** The angle between two teeth, in radians. */
	public float getPitchAngle() {
		return (float) (2 * Math.PI / teeth);
	}
}
