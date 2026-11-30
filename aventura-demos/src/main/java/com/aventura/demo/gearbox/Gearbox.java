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
import com.aventura.math.vector.Vector4;
import com.aventura.model.world.Element;

/**
 * A two stage helical gear reducer, its upper casing taken off: the whole model of the demo, and its kinematics.
 * <pre>
 *  seen from above (Y towards the top of the page):
 *
 *            input shaft        intermediate shaft             output shaft
 *   +y   ====[ ]=====>stub       [ ]                            [ ]
 *            [#] pinion 1 z19 -- [###] wheel 2 z81                          stage 1 (y = +0.12)
 *             |                  [#]   pinion 3 z20 ----------- [#####] wheel 4 z70   stage 2 (y = -0.07)
 *   -y       [ ]                 [ ]                            [ ]====== stub ====
 *          x = -0.64            x = -0.24                      x = +0.30
 * </pre>
 * The shafts are parallel to Y, on the joint plane of the casing (z = {@link #AXIS_HEIGHT}), Z is up, the unit is the
 * meter. The input shaft comes out on the +Y side, the output shaft on the -Y side.
 *
 * <h2>The gears</h2>
 * Two pairs of helical gears (see {@link HelicalGear}). In each pair the distance between the axes is the sum of the
 * pitch radiuses: m (z1 + z2) / 2, 0.40 m for the first stage (module 8 mm), 0.54 m for the second (module 12 mm). The
 * helixes of a pair have opposite hands; the two gears of the intermediate shaft have the same hand, so that their
 * axial thrusts cancel out, as in real reducers. Ratio: 81/19 x 70/20 = 14.9.
 *
 * <h2>The kinematics</h2>
 * The angle of the input shaft is given ({@link #setInputAngle}); each other shaft follows. Two gears in mesh roll on
 * each other without slipping on their pitch circles: their angles turn in opposite directions, in the inverse ratio of
 * their numbers of teeth, theta2 = -(z1 / z2) theta1. And the teeth must fit: when the first tooth of the driving gear
 * points to the driven gear (at its angle 0, since the second axis is along +X), a gap of the driven gear must point back
 * at it, half a pitch away from its first tooth, at the angle pi + pi / z2. Hence
 * <pre>
 *   theta2 = -(z1 / z2) theta1 + pi - pi / z2
 * </pre>
 * The same for the second stage, from the angle of the intermediate shaft. The test TestGearbox checks it: the teeth of
 * two gears in mesh never overlap.
 *
 * @since Nov 2026
 */
public class Gearbox extends Element {

	/** Height of the axes of the shafts: the joint plane of the casing. */
	public static final float AXIS_HEIGHT = 0.62f;
	/** Position of the two stages of gears, along Y, and the width of their teeth. */
	public static final float STAGE1_Y = 0.12f, STAGE1_WIDTH = 0.10f;
	public static final float STAGE2_Y = -0.07f, STAGE2_WIDTH = 0.16f;
	public static final float MODULE1 = 0.008f, MODULE2 = 0.012f;
	public static final int Z1 = 19, Z2 = 81, Z3 = 20, Z4 = 70;
	public static final float HELIX_ANGLE = (float) Math.toRadians(15);
	/** The bearings: their width, and the position of their center along Y (on both sides). */
	public static final float BEARING_WIDTH = 0.09f;
	public static final float BEARING_Y = Casing.BOSS_FACE - BEARING_WIDTH / 2;

	/**
	 * The three axes, from the input to the output: their position along X, the bore of their bearings in the casing,
	 * the outer radius of the bosses around them, and the radius of the shaft in the bearings.
	 */
	public enum Axis {
		INPUT(-0.64f, 0.075f, 0.11f, 0.035f),
		INTERMEDIATE(-0.24f, 0.1f, 0.135f, 0.05f),
		OUTPUT(0.30f, 0.13f, 0.165f, 0.07f);

		public final float x, boreRadius, bossRadius, seatRadius;

		Axis(float x, float boreRadius, float bossRadius, float seatRadius) {
			this.x = x;
			this.boreRadius = boreRadius;
			this.bossRadius = bossRadius;
			this.seatRadius = seatRadius;
		}

		public Vector4 point() {
			return new Vector4(x, 0, AXIS_HEIGHT, 1);
		}
	}

	protected final GearboxTextures textures;
	protected final Casing casing;
	protected final ShaftAssembly input, intermediate, output;
	protected final HelicalGear pinion1, wheel2, pinion3, wheel4;
	protected float inputAngle = 0;

	public Gearbox(GearboxTextures textures) {
		super("gearbox");
		this.textures = textures;
		casing = new Casing(textures);
		addElement(casing);

		// The gears. The pinions are solid on their shaft; the wheels have a web with holes and a hub.
		pinion1 = new HelicalGear(Z1, MODULE1, STAGE1_WIDTH, HELIX_ANGLE, 0.042f);
		wheel2 = new HelicalGear(Z2, MODULE1, STAGE1_WIDTH, -HELIX_ANGLE, 0.055f).withWeb(0.02f, 0.03f, 0.095f, 0.12f, 6, 0.74f);
		pinion3 = new HelicalGear(Z3, MODULE2, STAGE2_WIDTH, -HELIX_ANGLE, 0.055f);
		wheel4 = new HelicalGear(Z4, MODULE2, STAGE2_WIDTH, HELIX_ANGLE, 0.08f).withWeb(0.03f, 0.045f, 0.135f, 0.2f, 6, 0.72f);

		// The shafts, built along their axis (z here is y in the gearbox): seats, shoulders, gears, stubs, end plates
		float seat = Casing.BOSS_FACE, shoulder = Casing.INNER_HALF_WIDTH + 0.01f;
		Shaft inputShaft = new Shaft("input shaft", textures)
				.section(-seat, seat, Axis.INPUT.seatRadius)
				.section(-shoulder, shoulder, 0.042f)
				.section(seat, 0.62f, 0.032f)
				.gear(pinion1, STAGE1_Y)
				.key(0.4f, 0.58f, 0.032f, 0.012f)
				.endPlate(-seat, -1, 0.045f);
		Shaft intermediateShaft = new Shaft("intermediate shaft", textures)
				.section(-seat, seat, Axis.INTERMEDIATE.seatRadius)
				.section(-shoulder, shoulder, 0.055f)
				.gear(wheel2, STAGE1_Y)
				.gear(pinion3, STAGE2_Y)
				.endPlate(-seat, -1, 0.065f)
				.endPlate(seat, 1, 0.065f);
		Shaft outputShaft = new Shaft("output shaft", textures)
				.section(-seat, seat, Axis.OUTPUT.seatRadius)
				.section(-shoulder, shoulder, 0.08f)
				.section(-0.76f, -seat, 0.065f)
				.gear(wheel4, STAGE2_Y)
				.key(-0.72f, -0.42f, 0.065f, 0.02f)
				.endPlate(seat, 1, 0.085f);

		input = assemble("input", inputShaft, Axis.INPUT);
		intermediate = assemble("intermediate", intermediateShaft, Axis.INTERMEDIATE);
		output = assemble("output", outputShaft, Axis.OUTPUT);
		setInputAngle(0);
	}

	/** A shaft line: the shaft, a bearing on each side, laid on its axis. */
	ShaftAssembly assemble(String name, Shaft shaft, Axis axis) {
		ShaftAssembly assembly = new ShaftAssembly(name + " shaft line", shaft, axis.point());
		for (int side : new int[] { -1, 1 }) {
			assembly.bearing(new Bearing(axis.seatRadius, axis.boreRadius, BEARING_WIDTH, textures), side * BEARING_Y);
		}
		addElement(assembly);
		return assembly;
	}

	// ----- Kinematics -----

	/** The angle of the driven gear, from the angle of the driving gear (see the class comment). */
	public static float drivenAngle(float drivingAngle, int drivingTeeth, int drivenTeeth) {
		return (float) (-(double) drivingTeeth / drivenTeeth * drivingAngle + Math.PI - Math.PI / drivenTeeth);
	}

	/** Turns the input shaft to the given angle (radians), and the other shafts with it. */
	public void setInputAngle(float angle) {
		inputAngle = angle;
		float intermediateAngle = drivenAngle(angle, Z1, Z2);
		float outputAngle = drivenAngle(intermediateAngle, Z3, Z4);
		input.getShaft().setAngle(angle);
		intermediate.getShaft().setAngle(intermediateAngle);
		output.getShaft().setAngle(outputAngle);
	}

	public float getInputAngle() {
		return inputAngle;
	}

	/** The overall ratio: turns of the input shaft for one turn of the output shaft. */
	public static float ratio() {
		return (float) Z2 / Z1 * Z4 / Z3;
	}

	// ----- Exploded view -----

	/**
	 * How far each shaft line goes in the exploded view, at 1: up out of the casing, the intermediate one highest (its two
	 * gears would otherwise stay in the teeth of the others), and away from each other along X.
	 */
	static final Vector3 INPUT_EXPLODED = new Vector3(-0.3f, 0, 0.55f);
	static final Vector3 INTERMEDIATE_EXPLODED = new Vector3(0, 0, 1.05f);
	static final Vector3 OUTPUT_EXPLODED = new Vector3(0.35f, 0, 0.7f);

	/**
	 * Takes the gearbox apart: 0 assembled, 1 the shaft lines lifted out of the casing, away from each other. The
	 * movements are only Translations of the shaft lines (ShaftAssembly.setOffset()).
	 */
	public void setExplosion(float fraction) {
		input.setOffset(INPUT_EXPLODED.times(fraction));
		intermediate.setOffset(INTERMEDIATE_EXPLODED.times(fraction));
		output.setOffset(OUTPUT_EXPLODED.times(fraction));
	}

	// ----- Accessors -----

	public Casing getCasing() {
		return casing;
	}

	public ShaftAssembly getInput() {
		return input;
	}

	public ShaftAssembly getIntermediate() {
		return intermediate;
	}

	public ShaftAssembly getOutput() {
		return output;
	}

	public HelicalGear[] getGears() {
		return new HelicalGear[] { pinion1, wheel2, pinion3, wheel4 };
	}

	/** The center of the gearbox, at mid-height of the casing: the point the cameras turn around. */
	public static Vector4 center() {
		return new Vector4(0, 0, AXIS_HEIGHT * 0.6f, 1);
	}
}
