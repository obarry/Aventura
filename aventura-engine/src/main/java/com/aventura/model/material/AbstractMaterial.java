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
package com.aventura.model.material;

import java.awt.Color;

import com.aventura.engine.Fragment;
import com.aventura.math.vector.Vector3;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.triangle.Triangle;
import com.aventura.tools.color.ColorTools;
import com.aventura.tools.color.RGBAccumulator;

/**
 * What the materials of the engine share: the specular color and exponent, the ambient reflectivity, the emission,
 * and the way a map is read at the texture coordinates of a fragment. A subclass gives the base color of the surface
 * (baseColorAt()): uniform ({@link SolidMaterial}) or read in a texture ({@link TexturedMaterial}).
 *
 * <h2>Emission</h2>
 * A surface emits light by itself, added to the shaded color whatever the lights and the shadows (setEmission()):
 * <pre>
 *   color of the pixel = ambient + sum of the lights (diffuse, specular, shadows) + emission
 *   emission           = emission color x emission map at (u, v)     (either may be missing)
 * </pre>
 * <ul>
 * <li>an <b>emission color</b> alone: the whole surface glows uniformly (a lamp, a neon tube);</li>
 * <li>an <b>emission map</b>: a {@link Texture} read at the texture coordinates of the surface, the same ones as its
 *     texture: only its bright texels glow, black emits nothing (the digits of a dial, the lines of a screen). The
 *     emission color, if any, tints it.</li>
 * </ul>
 * The emission map is a Texture like the base texture: the same class, read the same way ({@link #read}), only its
 * role differs (see SurfaceMap).
 *
 * @author Olivier BARRY
 * @since Nov 2026
 */
public abstract class AbstractMaterial implements Material {

	protected final Color specularColor;
	protected final float specularExponent;
	protected final float ambientReflectivity;

	// The emission (see setEmission()): both null for a surface that emits nothing
	protected Color emissionColor = null;
	protected Texture emissionMap = null;
	// How the texture coordinates are read for the emission map (see read())
	protected int emissionMapOrientation = Triangle.TEXTURE_ISOTROPIC;
	protected boolean emissionMapMipmapping = false;

	// The specular map (see setSpecularMap()): null for a uniform specular color
	protected Texture specularMap = null;
	protected int specularMapOrientation = Triangle.TEXTURE_ISOTROPIC;
	protected boolean specularMapMipmapping = false;

	// The reflection of the environment (see setReflection()): null for none
	protected Texture reflectionMap = null;
	protected float reflectivity = 0;
	protected float reflectionLog2PixelSize = 0; // The level of the mipmaps to read, as Texture.getInterpolatedColor() wants it
	protected boolean reflectionBlurred = false;
	protected boolean fresnel = true;

	protected AbstractMaterial(Color specularColor, float specularExponent, float ambientReflectivity) {
		this.specularColor = specularColor;
		this.specularExponent = specularExponent;
		this.ambientReflectivity = ambientReflectivity;
	}

	/**
	 * The specular color at this fragment: the specular color of the material, multiplied by its specular map if it has
	 * one and the fragment has texture coordinates (see setSpecularMap()).
	 */
	@Override
	public Color specularColorAt(Fragment fragment) {
		if (specularMap == null || specularColor == null || !fragment.hasTexCoord()) {
			return specularColor;
		}
		return ColorTools.multColors(specularColor, read(specularMap, fragment, specularMapOrientation, specularMapMipmapping));
	}

	@Override
	public float specularExponent() {
		return specularExponent;
	}

	@Override
	public float ambientReflectivity() {
		return ambientReflectivity;
	}

	// ------------------------------------------------------------------
	// Emission
	// ------------------------------------------------------------------

	/**
	 * Makes this surface emit light by itself: a color, a map, or both (the color then tints the map).
	 *
	 * @param color       the emitted color, or the tint of the map; null: white for a map, no emission without a map
	 * @param map         the emission map, read at the texture coordinates of the fragment (black emits nothing); null
	 *                    for a uniform emission. It is ignored on a fragment without texture coordinates.
	 * @param orientation how the texture coordinates are interpolated (Triangle.TEXTURE_ISOTROPIC, _VERTICAL or
	 *                    _HORIZONTAL), as for the texture of the triangle
	 * @param mipmapping  true to read the map at the level of detail of the pixel; its mipmaps must be built
	 * @return this material, to chain the call
	 */
	public AbstractMaterial setEmission(Color color, Texture map, int orientation, boolean mipmapping) {
		this.emissionColor = color;
		this.emissionMap = map;
		this.emissionMapOrientation = orientation;
		this.emissionMapMipmapping = mipmapping;
		return this;
	}

	/**
	 * Makes this surface emit a uniform color by itself (see setEmission(Color, Texture, int, boolean)).
	 * @return this material, to chain the call
	 */
	public AbstractMaterial setEmission(Color color) {
		return setEmission(color, null, Triangle.TEXTURE_ISOTROPIC, false);
	}

	public Color getEmissionColor() {
		return emissionColor;
	}

	public Texture getEmissionMap() {
		return emissionMap;
	}

	/** @return true if this surface emits light by itself (an emission color or an emission map) */
	public boolean isEmissive() {
		return emissionColor != null || emissionMap != null;
	}

	@Override
	public Color emissionAt(Fragment fragment) {
		if (emissionMap == null || !fragment.hasTexCoord()) {
			return emissionColor; // Uniform, or nothing (null)
		}
		Color sample = read(emissionMap, fragment, emissionMapOrientation, emissionMapMipmapping);
		return emissionColor != null ? ColorTools.multColors(emissionColor, sample) : sample;
	}

	// ------------------------------------------------------------------
	// Specular map
	// ------------------------------------------------------------------

	/**
	 * Gives this surface a specular map, read at the texture coordinates of the fragment, that multiplies the specular
	 * color texel by texel: black, no highlight; white, the full specular color (see Element.setSpecularMap()).
	 *
	 * @param map         the specular map, or null for a uniform specular color
	 * @param orientation how the texture coordinates are interpolated, as for the texture of the triangle
	 * @param mipmapping  true to read the map at the level of detail of the pixel; its mipmaps must be built
	 * @return this material, to chain the call
	 * @since Dec 2026
	 */
	public AbstractMaterial setSpecularMap(Texture map, int orientation, boolean mipmapping) {
		this.specularMap = map;
		this.specularMapOrientation = orientation;
		this.specularMapMipmapping = mipmapping;
		return this;
	}

	public Texture getSpecularMap() {
		return specularMap;
	}

	// ------------------------------------------------------------------
	// Reflection of the environment
	// ------------------------------------------------------------------

	/**
	 * Makes this surface reflect its surroundings: an equirectangular environment map, read in the direction of the
	 * reflection of the eye, tinted by the specular color (and map), weighted by the Fresnel term (see
	 * Element.setReflectionMap()).
	 *
	 * @param map          the environment map, equirectangular (u around Z, v from the zenith to the nadir), or null
	 * @param reflectivity F0, the part of the environment reflected face on, from 0 to 1
	 * @param blur         the level of the mipmaps to read, 0 for the sharpest, up to log2 of the larger side of the map
	 *                     (fractional values blend two levels, see Element.setReflectionMap(Texture, float, float));
	 *                     above 0 the mipmaps of the map must be built
	 * @param fresnel      true to apply the Fresnel term (Schlick), false to reflect F0 at every angle
	 * @return this material, to chain the call
	 * @since Dec 2026
	 */
	public AbstractMaterial setReflection(Texture map, float reflectivity, float blur, boolean fresnel) {
		this.reflectionMap = map;
		this.reflectivity = reflectivity;
		this.reflectionBlurred = map != null && blur > 0;
		// Texture.getInterpolatedColor() takes the size of a pixel, not a level: level = log2PixelSize + log2(sqrt(w h))
		this.reflectionLog2PixelSize = map != null ? blur - 0.5f * (float) (Math.log((double) map.getWidth() * map.getHeight()) / Math.log(2)) : 0;
		this.fresnel = fresnel;
		return this;
	}

	public Texture getReflectionMap() {
		return reflectionMap;
	}

	public float getReflectivity() {
		return reflectivity;
	}

	@Override
	public boolean hasReflection() {
		return reflectionMap != null && reflectivity > 0;
	}

	/**
	 * The reflection of the environment at this pixel (Blinn and Newell, 1976):
	 * <ol>
	 * <li>the direction of the reflection of the eye on the surface: R = 2 (N.V) N - V, V towards the eye;</li>
	 * <li>the environment seen in that direction: R in the equirectangular map, its longitude around Z giving u and its
	 *     latitude giving v (the zenith at the top of the map);</li>
	 * <li>the Fresnel term (Schlick, 1994): F = F0 + (1 - F0)(1 - N.V)^5, the reflection rising from F0 face on to 1 at
	 *     a grazing angle;</li>
	 * <li>added to the pixel: environment . specular color . F.</li>
	 * </ol>
	 * A normal turned away from the eye (it happens with interpolated normals, at the silhouettes) is taken as grazing:
	 * N.V is clamped to 0.
	 */
	@Override
	public void accumulateReflection(Fragment fragment, Vector3 normal, Vector3 viewer, RGBAccumulator out) {
		if (!hasReflection()) return;
		Color tint = specularColorAt(fragment);
		if (tint == null) return;
		float dotNV = normal.getX() * viewer.getX() + normal.getY() * viewer.getY() + normal.getZ() * viewer.getZ();
		if (dotNV < 0) dotNV = 0;
		// R = 2 (N.V) N - V, component by component: no vector created for each pixel
		float k = 2 * dotNV;
		float rx = normal.getX() * k - viewer.getX(), ry = normal.getY() * k - viewer.getY(), rz = normal.getZ() * k - viewer.getZ();
		Color environment = environment(reflectionMap, rx, ry, rz, reflectionBlurred, reflectionLog2PixelSize);
		float f = reflectivity;
		if (fresnel) {
			float grazing = 1 - dotNV, grazing2 = grazing * grazing;
			f = reflectivity + (1 - reflectivity) * grazing2 * grazing2 * grazing;
		}
		out.addProduct(environment, tint, f);
	}

	/**
	 * Reads an equirectangular environment map in a direction (not necessarily of unit length): u = 0.5 +
	 * atan2(y, x) / 2 pi around the Z axis, v = 0.5 - asin(z) / pi from the zenith (0) to the nadir (1), kept between the
	 * centers of the first and the last rows.
	 *
	 * @param blurred         true to read the mipmaps at the given size of pixel
	 * @param log2PixelSize   the size of pixel, as Texture.getInterpolatedColor(float, float, float) wants it
	 * @since Dec 2026
	 */
	public static Color environment(Texture map, float x, float y, float z, boolean blurred, float log2PixelSize) {
		float length = (float) Math.sqrt(x * x + y * y + z * z);
		float u = 0.5f + (float) (Math.atan2(y, x) / (2 * Math.PI));
		float sin = length > 0 ? Math.max(-1, Math.min(1, z / length)) : 0;
		float v = 0.5f - (float) (Math.asin(sin) / Math.PI);
		// Not beyond the centers of the first and last rows: the zenith and the nadir would be blended with each other
		// by the bilinear filter in REPEAT mode (around, u must repeat; up and down, v must not)
		float half = 0.5f / map.getHeight();
		v = Math.max(half, Math.min(1 - half, v));
		return blurred ? map.getInterpolatedColor(u, v, log2PixelSize) : map.getInterpolatedColor(u, v);
	}

	// ------------------------------------------------------------------
	// Reading a map at the texture coordinates of a fragment
	// ------------------------------------------------------------------

	/**
	 * Reads a map at the texture coordinates of a fragment: the base texture of a TexturedMaterial, the emission map.
	 *
	 * The rasterizer gives the raw, homogeneous texture coordinates (u/w, v/w and 1/w interpolated linearly on the
	 * screen); the orientation says which of them to divide by w: both for a perspective-correct texture
	 * (TEXTURE_ISOTROPIC), only u or only v for the textures that are interpolated linearly along one direction.
	 *
	 * @param map         the map to read
	 * @param fragment    the fragment, with texture coordinates (Fragment.hasTexCoord())
	 * @param orientation Triangle.TEXTURE_ISOTROPIC, TEXTURE_VERTICAL or TEXTURE_HORIZONTAL
	 * @param mipmapping  true to read the level of detail that suits the size of the pixel on the surface
	 * @return the color of the map, never null
	 */
	protected static Color read(Texture map, Fragment fragment, int orientation, boolean mipmapping) {
		float rawU = fragment.getTexU();
		float rawV = fragment.getTexV();
		float w = fragment.getTexW();

		float u, v;
		switch (orientation) {
		case Triangle.TEXTURE_VERTICAL:
			u = rawU / w;
			v = rawV;
			break;
		case Triangle.TEXTURE_HORIZONTAL:
			u = rawU;
			v = rawV / w;
			break;
		case Triangle.TEXTURE_ISOTROPIC:
		default:
			u = rawU / w;
			v = rawV / w;
			break;
		}
		return mipmapping
				? map.getInterpolatedColor(u, v, fragment.getTexLog2PixelSize())
				: map.getInterpolatedColor(u, v);
	}
}
