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

import com.aventura.math.transform.Rotation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.model.material.Reflectivity;
import com.aventura.model.world.Element;

/**
 * The lower half of the casing, cast iron painted blue: the upper half has been taken off to show the gears. It is split
 * on the plane of the axes of the shafts (the joint plane, z = {@link Gearbox#AXIS_HEIGHT}): the bores of the bearings
 * are cut in half there, and its top is machined flat, to take the upper half.
 * <pre>
 *  seen from above:                                 seen from the side (along Y):
 *   end flange  long wall, bosses outside             boss   rib       flange (joint plane)
 *   +---+===()=======()===========()====+---+       ___(  )__(    )______(      )___
 *   |   |                               |   |          |  |     |          |
 *   |   |  inside: the floor, oil       |   |          |  |     |          |    long wall
 *   |   |                               |   |     _____|__|_____|__________|________
 *   +---+===()=======()===========()====+---+    |_________ base plate ____________|
 * </pre>
 * Everything is made of {@link Slab}s (the walls, with their half circle notches where the bosses go through, the
 * flanges, the ribs, the floor, the base) and of half {@link Tube}s (the bosses around the bearings), placed directly in
 * the frame of the gearbox. The painted faces wear {@link GearboxTextures#paint}, the machined ones (the joint plane,
 * the faces of the bosses) {@link GearboxTextures#machined}.
 *
 * <p>The paint shines where it is worn: its specular map ({@link GearboxTextures#paintSpecular}) scales the highlights,
 * little on the paint, fully on the bare cast iron of the chips. The joint plane
 * on top of the walls is an Element of its own (Slab.splitTop()), machined, shinier, reflecting the studio blurred; the
 * bosses, whose machined faces are in the same Tube as their paint, have the plain specular color of the paint, without
 * the map.
 *
 * @since Nov 2026
 */
public class Casing extends Element {

	public static final Color PAINTED = Color.WHITE; // The paint texture carries its colors
	/** The specular color of the paint, where it has no specular map (the bosses). */
	public static final Color PAINT_SPECULAR = new Color(90, 96, 104);
	/** The specular color of the painted faces with the specular map: the bare metal; the map lowers it on the paint. */
	public static final Color WORN_PAINT_SPECULAR = new Color(232, 234, 236);
	public static final float PAINT_SHININESS = 12;
	public static final Color MACHINED_SPECULAR = new Color(190, 190, 190);
	public static final float MACHINED_SHININESS = 30;
	public static final float MACHINED_REFLECTIVITY = Reflectivity.IRON * 0.25f, MACHINED_BLUR = 3.5f; // 0.15: machined cast iron

	// The sizes of the casing, in meters (see Gearbox for the axes)
	public static final float INNER_HALF_LENGTH = 0.78f, INNER_HALF_WIDTH = 0.23f;
	public static final float WALL = 0.035f;
	public static final float FLANGE_WIDTH = 0.065f, FLANGE_THICKNESS = 0.03f;
	public static final float BASE_HALF_LENGTH = 0.9f, BASE_HALF_WIDTH = 0.42f, BASE_THICKNESS = 0.045f;
	public static final float FLOOR_TOP = 0.1f;
	public static final float RIB_THICKNESS = 0.026f, RIB_SUNK = 0.005f;
	/** The bosses go out of the walls up to here: the outer faces of the bearings. */
	public static final float BOSS_FACE = 0.33f;

	protected final GearboxTextures textures;

	public Casing(GearboxTextures textures) {
		super("casing");
		this.textures = textures;
		float h = Gearbox.AXIS_HEIGHT;
		float outerX = INNER_HALF_LENGTH + WALL, outerY = INNER_HALF_WIDTH + WALL;

		// The base plate and the floor inside
		painted(new Slab("base", -BASE_HALF_LENGTH, -BASE_HALF_WIDTH, 0, BASE_HALF_LENGTH, BASE_HALF_WIDTH, BASE_THICKNESS), false);
		painted(new Slab("floor", -INNER_HALF_LENGTH, -INNER_HALF_WIDTH, BASE_THICKNESS, INNER_HALF_LENGTH, INNER_HALF_WIDTH, FLOOR_TOP), false);

		// The two long walls and their flanges, with the notches of the bosses; the bosses and their ribs
		for (int side : new int[] { -1, 1 }) {
			Slab wall = new Slab("long wall", -outerX, side * INNER_HALF_WIDTH, BASE_THICKNESS, outerX, side * outerY, h);
			Slab flange = new Slab("long flange", -outerX, side * outerY, h - FLANGE_THICKNESS, outerX, side * (outerY + FLANGE_WIDTH), h);
			for (Gearbox.Axis axis : Gearbox.Axis.values()) {
				wall.withNotch(axis.x, axis.bossRadius);
				flange.withNotch(axis.x, axis.bossRadius);
				addBoss(axis, side);
				// Sunk a little into the wall: its face against the wall would be in the plane of the wall, and its edges there
				// would flicker over it, drawn and hidden by turns in the CAD rendering (see GearboxShowcase.setRendering())
				painted(new Slab("rib", axis.x - RIB_THICKNESS / 2, side * (outerY - RIB_SUNK), BASE_THICKNESS, axis.x + RIB_THICKNESS / 2, side * (BOSS_FACE - 0.01f),
						h - axis.bossRadius + 0.01f), false);
			}
			painted(wall, true);
			painted(flange, true);
		}
		// The two end walls and their flanges, which cover the corners
		for (int side : new int[] { -1, 1 }) {
			painted(new Slab("end wall", side * INNER_HALF_LENGTH, -outerY, BASE_THICKNESS, side * outerX, outerY, h), true);
			painted(new Slab("end flange", side * outerX, -(outerY + FLANGE_WIDTH), h - FLANGE_THICKNESS, side * (outerX + FLANGE_WIDTH), outerY + FLANGE_WIDTH, h),
					true);
		}
		addFixings();
		addNamePlate();
	}

	/**
	 * The name plate, riveted on the long wall of the -Y side (the side of the output shaft), between the bosses of the
	 * intermediate and output shafts, with a rivet at each corner.
	 */
	void addNamePlate() {
		float x0 = -0.08f, x1 = 0.16f, z0 = 0.27f, z1 = 0.39f, y = -(INNER_HALF_WIDTH + WALL);
		NamePlate plate = new NamePlate(x0, z0, x1, z1, y, -1, 0.003f, textures.namePlate);
		plate.setColor(Color.WHITE);
		plate.setSpecularColor(new Color(200, 200, 200));
		plate.setSpecularExp(25);
		plate.setReflectionMap(textures.studio, MACHINED_REFLECTIVITY, MACHINED_BLUR - 0.5f); // Brushed aluminium
		addElement(plate);
		for (float x : new float[] { x0 + 0.012f, x1 - 0.012f }) {
			for (float z : new float[] { z0 + 0.012f, z1 - 0.012f }) {
				Tube rivet = new Tube(0, 0.005f, 0.004f, 8);
				rivet.setColor(new Color(170, 170, 170));
				rivet.setTransformation(new Rotation((float) Math.PI / 2, Vector3.xAxis())); // Its axis along -Y
				rivet.combineTransformation(new Translation(new Vector3(x, y - 0.004f, z)));
				addElement(rivet);
			}
		}
	}

	/**
	 * A boss: the half tube that holds a bearing, from the inside of the wall to the face of the bearing, below the
	 * joint plane. Built along Z, then laid along Y like the shafts (a quarter turn around X: the half 0 to pi, on the +Y
	 * side of the tube, goes down, below the axis).
	 */
	void addBoss(Gearbox.Axis axis, int side) {
		float length = BOSS_FACE - INNER_HALF_WIDTH;
		Tube boss = new Tube(axis.boreRadius, axis.bossRadius, length, 0, Math.PI, 40).withTexture(textures.paint, GearboxTextures.PAINT_TILE)
				.withInnerTexture(textures.machined).withEndTexture(textures.machined);
		boss.setColor(PAINTED);
		boss.setSpecularColor(PAINT_SPECULAR);
		boss.setSpecularExp(PAINT_SHININESS);
		boss.setTransformation(new Rotation((float) -Math.PI / 2, Vector3.xAxis()));
		boss.combineTransformation(new Translation(new Vector3(axis.x, side * (INNER_HALF_WIDTH + length / 2), Gearbox.AXIS_HEIGHT)));
		addElement(boss);
	}

	/**
	 * The bolts of the feet (a hexagonal nut on each corner of the base) and the drain plug of the oil, on an end wall,
	 * near the floor.
	 */
	void addFixings() {
		for (int sx : new int[] { -1, 1 }) {
			for (int sy : new int[] { -1, 1 }) {
				Tube nut = new Tube(0, 0.03f, 0.025f, 6);
				nut.setColor(new Color(70, 72, 74));
				nut.setSpecularColor(new Color(120, 120, 120));
				nut.setSpecularExp(20);
				nut.setTransformation(new Translation(new Vector3(sx * (BASE_HALF_LENGTH - 0.06f), sy * (BASE_HALF_WIDTH - 0.06f), BASE_THICKNESS + 0.0125f)));
				addElement(nut);
			}
		}
		Tube plug = new Tube(0, 0.024f, 0.022f, 6);
		plug.setColor(new Color(160, 150, 120));
		plug.setSpecularColor(new Color(200, 190, 150));
		plug.setSpecularExp(30);
		plug.setTransformation(new Rotation((float) Math.PI / 2, Vector3.yAxis())); // Its axis along X
		plug.combineTransformation(new Translation(new Vector3(INNER_HALF_LENGTH + WALL + 0.011f, 0.1f, FLOOR_TOP + 0.03f)));
		addElement(plug);
	}

	/**
	 * Adds a slab: painted faces, and a machined top if asked (the joint plane), split from the slab to have its own
	 * material.
	 */
	void painted(Slab slab, boolean machinedTop) {
		if (machinedTop) {
			slab.withTextures(textures.paint, GearboxTextures.PAINT_TILE, textures.machined, GearboxTextures.MACHINED_TILE);
			Slab joint = slab.splitTop("joint face");
			joint.setColor(Color.WHITE); // The machined texture carries its gray
			joint.setSpecularColor(MACHINED_SPECULAR);
			joint.setSpecularExp(MACHINED_SHININESS);
			joint.setReflectionMap(textures.studio, MACHINED_REFLECTIVITY, MACHINED_BLUR);
			addElement(joint);
		} else {
			slab.withTextures(textures.paint, GearboxTextures.PAINT_TILE, textures.paint, GearboxTextures.PAINT_TILE);
		}
		paint(slab);
		addElement(slab);
	}

	/**
	 * The worn paint: matte, shiny where it is chipped (its specular map). It does not reflect the studio: a faint gloss,
	 * seen only at grazing angles, cost 20 % of the image (the paint covers a large part of it), for little.
	 */
	void paint(Element e) {
		e.setColor(PAINTED);
		e.setSpecularColor(WORN_PAINT_SPECULAR);
		e.setSpecularMap(textures.paintSpecular);
		e.setSpecularExp(PAINT_SHININESS);
	}
}
