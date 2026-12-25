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

import java.awt.Color;
import java.nio.file.Path;

/**
 * A material of a {@code .mtl} library, reduced to what the engine can show: the diffuse color or image, the specular
 * color and exponent, the emission. The fields are filled by {@link MtlReader} as the lines come.
 */
final class ObjMaterial {

	final String name;

	/** Kd: the diffuse color, or null if the material has none */
	Color diffuse;

	/** Ks: the specular color, or null */
	Color specular;

	/** Ke: the emitted color, or null */
	Color emission;

	/** Ns: the specular exponent, 0 if the material has none */
	float shininess;

	/** d (or 1 - Tr): the opacity, 1 if the material has none; the engine has no transparency, it is only reported */
	float alpha = 1;

	/** map_Kd: the image of the diffuse color, as an absolute path, or null */
	Path diffuseMap;

	ObjMaterial(String name) {
		this.name = name;
	}
}
