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
import java.util.ArrayList;
import java.util.List;

import com.aventura.math.transform.Rotation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.model.material.Reflectivity;
import com.aventura.model.world.Element;
import com.aventura.model.world.shape.Box;

/**
 * The turning part of a shaft line: the shaft, made of cylinders of different radiuses (the seats of the bearings, the
 * shoulders, the stub that goes out of the casing), the gears mounted on it, the key of its stub, the plates bolted on
 * its ends. Everything is built along the Z axis, the axis of rotation; {@link ShaftAssembly} lays it in the casing.
 * <pre>
 *        end plate   bearing seat     gear     shoulder    stub with its key
 *            |      [====]        |#####|              [====]  ___===___
 *           |=|=====|----|========|#####|=============|----|=========|
 *            |      [====]        |#####|              [====]
 *  z:  -0.33                                                 +0.33       +0.62
 * </pre>
 * {@link #setAngle(float)} turns it: its Rotation around Z, the only thing that changes from one image to the next.
 * The Transformations of the Elements below it (the position of a gear along the shaft) are composed with it by the
 * engine, parent first (see DESIGN.md, Transformations).
 *
 * @since Nov 2026
 */
public class Shaft extends Element {

	/**
	 * The turned steel of the shafts. A metal has little color of its own: most of what it shows is what it reflects
	 * (Element.setReflectionMap()), the studio, a little blurred by the marks of the lathe (SHAFT_BLUR levels of mipmaps).
	 * Its own color is therefore a little darker than a gray plastic's would be, and its specular color white: a metal
	 * reflects the light as it comes. 60 % of the physical reflectivity of steel (Reflectivity.STEEL), not more, keeps the
	 * shading of the parts readable (see GEARBOX.md §5, The studio in the metal).
	 */
	public static final Color STEEL = new Color(120, 124, 130);
	public static final Color STEEL_SPECULAR = new Color(255, 255, 255);
	public static final float STEEL_SHININESS = 45;
	public static final float SHAFT_REFLECTIVITY = Reflectivity.STEEL * 0.6f, SHAFT_BLUR = 1.5f; // 0.34
	/**
	 * The gears: polished steel, slightly bluer and shinier than the shaft (ground teeth), reflecting the studio nearly
	 * sharp. The reflectivity is F0, the part reflected face on: the Fresnel term raises it to 1 at grazing angles, on
	 * the flanks seen edge on.
	 */
	public static final Color GEAR_STEEL = new Color(112, 118, 128);
	public static final float GEAR_SHININESS = 70;
	public static final float GEAR_REFLECTIVITY = Reflectivity.STEEL * 0.6f, GEAR_BLUR = 1f; // 0.34
	static final Color DARK = new Color(30, 30, 32);

	static final int SEGMENTS = 40;

	protected final GearboxTextures textures;
	protected final List<HelicalGear> gears = new ArrayList<HelicalGear>();
	protected float angle = 0;

	public Shaft(String name, GearboxTextures textures) {
		super(name);
		this.textures = textures;
	}

	/** Adds a cylinder of the shaft, from z0 to z1. */
	public Shaft section(float z0, float z1, float radius) {
		Tube section = new Tube(0, radius, z1 - z0, SEGMENTS).withTexture(textures.turnedSteel, GearboxTextures.STEEL_TILE);
		paintSteel(section);
		section.setTransformation(new Translation(new Vector3(0, 0, (z0 + z1) / 2)));
		addElement(section);
		return this;
	}

	/** Mounts a gear centered at z. */
	public Shaft gear(HelicalGear gear, float z) {
		gear.setColor(GEAR_STEEL);
		gear.setSpecularColor(STEEL_SPECULAR);
		gear.setSpecularExp(GEAR_SHININESS);
		gear.setReflectionMap(textures.studio, GEAR_REFLECTIVITY, GEAR_BLUR);
		gear.setTransformation(new Translation(new Vector3(0, 0, z)));
		gears.add(gear);
		addElement(gear);
		return this;
	}

	/**
	 * Adds a key in a keyway of the stub, from z0 to z1: a bar of square section, half sunk in the shaft. It is what
	 * makes the rotation of an output shaft visible from far.
	 */
	public Shaft key(float z0, float z1, float shaftRadius, float size) {
		Box key = new Box(size, size, z1 - z0);
		key.setColor(new Color(150, 152, 156));
		key.setSpecularColor(STEEL_SPECULAR);
		key.setSpecularExp(30);
		key.setReflectionMap(textures.studio, SHAFT_REFLECTIVITY, SHAFT_BLUR + 1);
		key.setTransformation(new Translation(new Vector3(0, shaftRadius, (z0 + z1) / 2)));
		addElement(key);
		return this;
	}

	/**
	 * Bolts a plate on an end of the shaft, at z, facing outwards (along +Z if facing is 1, -Z if -1): it holds the inner
	 * ring of the bearing. Three hexagonal bolt heads (a {@link Tube} of 6 segments is a hexagonal prism), and the dark
	 * hole of the center of the lathe. Seen from outside, the bolts show the shaft turning.
	 */
	public Shaft endPlate(float z, int facing, float radius) {
		float thickness = 0.008f;
		Tube plate = new Tube(0, radius, thickness, SEGMENTS).withTexture(textures.turnedSteel, GearboxTextures.STEEL_TILE);
		paintSteel(plate);
		plate.setTransformation(new Translation(new Vector3(0, 0, z + facing * thickness / 2)));
		addElement(plate);
		float boltRadius = radius * 0.14f, boltHeight = radius * 0.14f;
		for (int i = 0; i < 3; i++) {
			double a = 2 * Math.PI * i / 3 + Math.PI / 6;
			float r = radius * 0.62f;
			Tube bolt = new Tube(0, boltRadius, boltHeight, 6);
			paintSteel(bolt);
			bolt.setTransformation(new Translation(new Vector3(r * (float) Math.cos(a), r * (float) Math.sin(a), z + facing * (thickness + boltHeight / 2))));
			addElement(bolt);
		}
		Tube center = new Tube(0, radius * 0.12f, 0.002f, 12);
		center.setColor(DARK);
		center.setTransformation(new Translation(new Vector3(0, 0, z + facing * (thickness + 0.001f))));
		addElement(center);
		return this;
	}

	void paintSteel(Element e) {
		e.setColor(STEEL);
		e.setSpecularColor(STEEL_SPECULAR);
		e.setSpecularExp(STEEL_SHININESS);
		e.setReflectionMap(textures.studio, SHAFT_REFLECTIVITY, SHAFT_BLUR);
	}

	/** Turns the shaft to the given angle, in radians, counter-clockwise around Z. */
	public void setAngle(float angle) {
		this.angle = angle;
		setTransformation(new Rotation(angle, Vector3.zAxis()));
	}

	public float getAngle() {
		return angle;
	}

	public List<HelicalGear> getGears() {
		return gears;
	}
}
