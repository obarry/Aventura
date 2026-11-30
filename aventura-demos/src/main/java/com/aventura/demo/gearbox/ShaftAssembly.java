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

import com.aventura.math.transform.Rotation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.world.Element;

/**
 * A shaft line in the casing: the turning {@link Shaft} and its two {@link Bearing}s, whose inner rings turn with it. The shaft and
 * the bearings are built along Z; the assembly lays them along Y, the axis of all the shafts of the gearbox, at their
 * place in the casing. Its Transformation is composed of three steps (S then R then T, see DESIGN.md):
 * <ol>
 * <li>a quarter turn around X: Z becomes Y (and Y becomes -Z);</li>
 * <li>the translation to the axis of the shaft, on the joint plane of the casing;</li>
 * <li>plus, for the exploded view, an offset that lifts the assembly out of the casing ({@link #setOffset}).</li>
 * </ol>
 * The Rotation of the Shaft (setAngle()) comes before all that: the engine composes the Transformations from the parent
 * down to the children, so the shaft turns around its own axis wherever the assembly is.
 *
 * @since Nov 2026
 */
public class ShaftAssembly extends Element {

	protected final Shaft shaft;
	protected final List<Bearing> bearings = new ArrayList<Bearing>();
	protected final Vector4 axisPoint;  // Where the axis crosses the plane y = 0, on the joint plane
	protected Vector3 offset = new Vector3(0, 0, 0);

	/**
	 * @param shaft     the turning part, built along Z
	 * @param axisPoint the point of its axis in the plane y = 0 of the gearbox
	 */
	public ShaftAssembly(String name, Shaft shaft, Vector4 axisPoint) {
		super(name);
		this.shaft = shaft;
		this.axisPoint = axisPoint;
		addElement(shaft);
		place();
	}

	/** Adds a bearing centered at z along the shaft (y in the gearbox). */
	public ShaftAssembly bearing(Bearing bearing, float z) {
		bearings.add(bearing.at(z));
		bearing.setShaftAngle(shaft.getAngle());
		addElement(bearing);
		return this;
	}

	/**
	 * Turns the shaft to the given angle, and with it the inner rings and the cages of its bearings, each at its own
	 * speed (see Bearing).
	 */
	public void setAngle(float angle) {
		shaft.setAngle(angle);
		for (Bearing bearing : bearings) bearing.setShaftAngle(angle);
	}

	/** Moves the assembly by the given offset from its place, for the exploded view (0 to put it back). */
	public void setOffset(Vector3 offset) {
		this.offset = new Vector3(offset);
		place();
	}

	void place() {
		setTransformation(new Rotation((float) -Math.PI / 2, Vector3.xAxis())); // Z (the shaft) becomes Y
		combineTransformation(new Translation(new Vector3(axisPoint.getX() + offset.getX(), offset.getY(), axisPoint.getZ() + offset.getZ())));
	}

	public Shaft getShaft() {
		return shaft;
	}

	public List<Bearing> getBearings() {
		return bearings;
	}

	public Vector4 getAxisPoint() {
		return axisPoint;
	}

	public Vector3 getOffset() {
		return offset;
	}
}
