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
package com.aventura.engine;

import java.awt.Color;

import com.aventura.model.texture.Texture;
import com.aventura.model.world.Element;
import com.aventura.model.world.triangle.Triangle;

/**
 * What a surface inherits from the Elements above it, besides its color: its emission (color and map), its specular
 * map and its reflection of the environment. Like the color, each of them is given by the nearest Element that sets it
 * (the Element itself, else its parent, and so on up to the World), and the emission can be overridden by a Triangle.
 *
 * The geometry stage passes one of these down the tree of Elements (RenderEngine.prepare()): immutable, a new one is
 * made only where an Element sets something, and most Elements share the one of their parent.
 *
 * @since Dec 2026
 */
final class SurfaceInheritance {

	/** Nothing inherited: no emission, no specular map, no reflection. */
	static final SurfaceInheritance NONE = new SurfaceInheritance(null, null, null, null, 0, 0);

	final Color emissionColor;
	final Texture emissionMap;
	final Texture specularMap;
	final Texture reflectionMap;
	final float reflectivity, reflectionBlur;

	SurfaceInheritance(Color emissionColor, Texture emissionMap, Texture specularMap, Texture reflectionMap, float reflectivity, float reflectionBlur) {
		this.emissionColor = emissionColor;
		this.emissionMap = emissionMap;
		this.specularMap = specularMap;
		this.reflectionMap = reflectionMap;
		this.reflectivity = reflectivity;
		this.reflectionBlur = reflectionBlur;
	}

	/** What the Element passes down to its triangles and its sub-elements: what it sets itself, else what it inherited. */
	SurfaceInheritance of(Element e) {
		if (e.getEmissionColor() == null && e.getEmissionMap() == null && e.getSpecularMap() == null && e.getReflectionMap() == null) {
			return this; // The most frequent case: nothing new
		}
		boolean reflection = e.getReflectionMap() != null;
		return new SurfaceInheritance(
				e.getEmissionColor() != null ? e.getEmissionColor() : emissionColor,
				e.getEmissionMap() != null ? e.getEmissionMap() : emissionMap,
				e.getSpecularMap() != null ? e.getSpecularMap() : specularMap,
				reflection ? e.getReflectionMap() : reflectionMap,
				reflection ? e.getReflectivity() : reflectivity,
				reflection ? e.getReflectionBlur() : reflectionBlur);
	}

	/** The same, with the emission of the Triangle where it sets one (Triangle.setEmissionColor(), setEmissionMap()). */
	SurfaceInheritance of(Triangle t) {
		if (t.getEmissionColor() == null && t.getEmissionMap() == null) return this;
		return withEmission(t.getEmissionColor() != null ? t.getEmissionColor() : emissionColor, t.getEmissionMap() != null ? t.getEmissionMap() : emissionMap);
	}

	/** The same, with another emission. */
	SurfaceInheritance withEmission(Color color, Texture map) {
		return new SurfaceInheritance(color, map, specularMap, reflectionMap, reflectivity, reflectionBlur);
	}
}
