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
package com.aventura.io;

import java.util.Objects;

import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;

/**
 * A named camera of a scene: its eye, the point it looks at, its up vector, and its {@link Lens}.
 * <p>
 * It keeps what makes a Camera rather than the Camera itself: the engine keeps only the eye and the LookAt matrix, and a
 * matrix made again from the vectors it gives back (forward, up) may differ in its last bits. Built again from the same
 * eye, point of interest and up vector ({@link #toCamera()}), the Camera is the same, to the bit. The application gives
 * the values it built its own Camera with.
 * <p>
 * Immutable: the vectors are copied when given and when given back. The eye and the point of interest are points (their
 * w is taken as 1), the up vector is a vector (its w is taken as 0).
 *
 * @since 3.6
 */
public final class SceneCamera {

	private final String name;
	private final Vector4 eye;
	private final Vector4 poi;
	private final Vector4 up;
	private final Lens lens;

	/**
	 * @param name the name of the camera, unique among the cameras of a document
	 * @param eye  the position of the camera
	 * @param poi  the point it looks at
	 * @param up   the up vector (Vector4.zAxis() in the demos: Z is up), not along the line of sight
	 * @param lens its lens
	 * @throws IllegalArgumentException if the name is null or blank, a value is null or not finite, the eye is the point
	 *                                  of interest, or the up vector is along the line of sight
	 */
	public SceneCamera(String name, Vector4 eye, Vector4 poi, Vector4 up, Lens lens) {
		this.name = checkName(name, "SceneCamera");
		this.eye = point(eye, "eye");
		this.poi = point(poi, "point of interest");
		if (up == null) throw new IllegalArgumentException("SceneCamera '" + name + "': the up vector cannot be null");
		this.up = new Vector4(up.getX(), up.getY(), up.getZ(), 0);
		finite(this.up, "up vector");
		if (lens == null) throw new IllegalArgumentException("SceneCamera '" + name + "': the lens cannot be null");
		this.lens = lens;
		Vector4 forward = this.poi.minus(this.eye);
		if (forward.getX() == 0 && forward.getY() == 0 && forward.getZ() == 0) {
			throw new IllegalArgumentException("SceneCamera '" + name + "': the eye is the point of interest: " + eye);
		}
		Vector4 side = forward.cross(this.up);
		if (side.getX() == 0 && side.getY() == 0 && side.getZ() == 0) {
			throw new IllegalArgumentException("SceneCamera '" + name + "': the up vector " + up
					+ " is along the line of sight (or null)");
		}
	}

	/**
	 * @param name the name of the camera, unique among the cameras of a document
	 * @param eye  the position of the camera
	 * @param poi  the point it looks at
	 * @param lens its lens
	 * @return a camera whose up vector is the Z axis (Z is up)
	 */
	public static SceneCamera zUp(String name, Vector4 eye, Vector4 poi, Lens lens) {
		return new SceneCamera(name, eye, poi, Vector4.zAxis(), lens);
	}

	private Vector4 point(Vector4 p, String what) {
		if (p == null) throw new IllegalArgumentException("SceneCamera '" + name + "': the " + what + " cannot be null");
		Vector4 copy = new Vector4(p.getX(), p.getY(), p.getZ(), 1);
		finite(copy, what);
		return copy;
	}

	private void finite(Vector4 v, String what) {
		if (!Float.isFinite(v.getX()) || !Float.isFinite(v.getY()) || !Float.isFinite(v.getZ())) {
			throw new IllegalArgumentException("SceneCamera '" + name + "': the " + what + " is not finite: " + v);
		}
	}

	static String checkName(String name, String what) {
		if (name == null || name.isBlank()) throw new IllegalArgumentException(what + ": the name cannot be null or blank");
		return name;
	}

	/** @return the name of the camera */
	public String getName() {
		return name;
	}

	/** @return a copy of the position of the camera (w = 1) */
	public Vector4 getEye() {
		return new Vector4(eye);
	}

	/** @return a copy of the point the camera looks at (w = 1) */
	public Vector4 getPoi() {
		return new Vector4(poi);
	}

	/** @return a copy of the up vector (w = 0) */
	public Vector4 getUp() {
		return new Vector4(up);
	}

	/** @return the lens */
	public Lens getLens() {
		return lens;
	}

	/** @return a new Camera, built from the eye, the point of interest and the up vector */
	public Camera toCamera() {
		return new Camera(getEye(), getPoi(), getUp());
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) return true;
		if (!(o instanceof SceneCamera c)) return false;
		return name.equals(c.name) && same(eye, c.eye) && same(poi, c.poi) && same(up, c.up) && lens.equals(c.lens);
	}

	/** The same coordinates to the bit (Vector4.equals() has a tolerance) */
	private static boolean same(Vector4 a, Vector4 b) {
		return Float.compare(a.getX(), b.getX()) == 0 && Float.compare(a.getY(), b.getY()) == 0
				&& Float.compare(a.getZ(), b.getZ()) == 0;
	}

	@Override
	public int hashCode() {
		return Objects.hash(name, eye.getX(), eye.getY(), eye.getZ(), poi.getX(), poi.getY(), poi.getZ(), lens);
	}

	@Override
	public String toString() {
		return "SceneCamera '" + name + "', eye " + eye + ", poi " + poi + ", up " + up + ", " + lens;
	}
}
