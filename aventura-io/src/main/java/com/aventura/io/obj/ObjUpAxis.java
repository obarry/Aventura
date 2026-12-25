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
package com.aventura.io.obj;

/**
 * Which axis of an OBJ file points up. The format does not say: most programs (Blender's export default, Maya,
 * 3ds Max with its default settings, the models found on the web) put the up direction on Y, a few (CAD programs,
 * Blender with an option) on Z. The engine has Z up, so a file with Y up is rotated by a quarter turn around X when
 * it is read, and back when it is written: a rotation, never a mirror, so the faces keep their winding.
 *
 * <pre>
 *   Y_UP  (x, y, z) of the file  =  (x, -z, y) in the engine        (the default)
 *   Z_UP  the axes are the engine's own, nothing changes
 * </pre>
 *
 * @since 3.7
 */
public enum ObjUpAxis {

	/** The up direction of the file is Y, its depth axis Z (the usual convention) */
	Y_UP,

	/** The up direction of the file is Z, as in the engine */
	Z_UP;

	/**
	 * A point or a direction of the file, in the axes of the engine.
	 *
	 * @return its x, y and z
	 */
	float[] toAventura(float x, float y, float z) {
		return this == Y_UP ? new float[] { x, -z, y } : new float[] { x, y, z };
	}

	/**
	 * A point or a direction of the engine, in the axes of the file: the reverse of {@link #toAventura}.
	 *
	 * @return its x, y and z
	 */
	float[] fromAventura(float x, float y, float z) {
		return this == Y_UP ? new float[] { x, z, -y } : new float[] { x, y, z };
	}
}
