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

import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.model.world.Element;

/**
 * A cylindrical roller bearing, around the Z axis, centered on its origin: an outer ring held by the casing, an inner
 * ring on the shaft, and between them the brass cage with the ends of the rollers in its windows.
 * <pre>
 *   seen along the axis:           cut along the axis:
 *       outer ring                   ####   outer ring
 *     .-----------.                  [##]   cage and rollers, a little recessed
 *    /  ::::::::: \  cage            ####   inner ring
 *   |  :  .---.  : |                 ----   shaft
 *   |  :  |   |  : |
 * </pre>
 * Three {@link Tube}s: the rollers are not modeled, they are drawn in the texture of the cage
 * ({@link GearboxTextures#cage}, laid around the axis, one window per roller). A bearing does not turn with its shaft in
 * this demo: only its inner ring and its rollers would, and they are too small to be seen turning.
 *
 * @since Nov 2026
 */
public class Bearing extends Element {

	public static final Color RING_COLOR = new Color(176, 180, 186);
	public static final Color RING_SPECULAR = new Color(235, 235, 235);
	public static final float RING_SHININESS = 60;

	protected final float innerRadius, outerRadius, width;

	/**
	 * @param innerRadius the radius of the shaft
	 * @param outerRadius the radius of the bore of the casing
	 * @param width       the width, along the axis
	 * @param textures    the textures of the gearbox (the cage)
	 */
	public Bearing(float innerRadius, float outerRadius, float width, GearboxTextures textures) {
		super("bearing");
		this.innerRadius = innerRadius;
		this.outerRadius = outerRadius;
		this.width = width;
		float thickness = (outerRadius - innerRadius) * 0.22f; // Of each ring
		int segments = 48;

		Tube outer = new Tube(outerRadius - thickness, outerRadius, width, segments);
		Tube inner = new Tube(innerRadius, innerRadius + thickness, width, segments);
		for (Tube ring : new Tube[] { outer, inner }) {
			ring.setColor(RING_COLOR);
			ring.setSpecularColor(RING_SPECULAR);
			ring.setSpecularExp(RING_SHININESS);
			addElement(ring);
		}
		// The cage, a little narrower than the rings: its face is recessed, in their shadow. One roller per 20 mm of
		// circumference at mid-height.
		float middle = (innerRadius + outerRadius) / 2;
		int rollers = Math.max(10, Math.round((float) (2 * Math.PI * middle / 0.02f)));
		Tube cage = new Tube(innerRadius + thickness, outerRadius - thickness, width * 0.9f, segments).withPolarEnds(textures.cage, rollers);
		cage.setColor(Color.WHITE);
		cage.setSpecularColor(new Color(150, 130, 90));
		cage.setSpecularExp(20);
		addElement(cage);
	}

	/** Places the bearing at the given position along its axis (z), in the frame of its parent. */
	public Bearing at(float z) {
		setTransformation(new Translation(new Vector3(0, 0, z)));
		return this;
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
}
