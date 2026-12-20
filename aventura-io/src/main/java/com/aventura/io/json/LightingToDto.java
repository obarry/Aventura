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
package com.aventura.io.json;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import com.aventura.io.ModelIOException;
import com.aventura.io.json.dto.AmbientDto;
import com.aventura.io.json.dto.AppearanceDto;
import com.aventura.io.json.dto.LightDto;
import com.aventura.io.json.dto.LightingDto;
import com.aventura.io.json.dto.ShadowsDto;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.DirectionalLight;
import com.aventura.model.light.LightAppearance;
import com.aventura.model.light.Lighting;
import com.aventura.model.light.PointLight;
import com.aventura.model.light.ShadowFilter;
import com.aventura.model.light.ShadowingLight;
import com.aventura.model.light.SpotLight;
import com.aventura.model.world.Element;
import com.aventura.model.world.World;

/**
 * The mapper of the writer for the lighting: turns a Lighting into its DTOs (Data Transfer Objects). The lighting is
 * not part of the World in the engine, so it has its own mapper, next to {@link ModelToDto}; it needs the World only
 * to designate the Element a shadow map covers, by the path of its indices in the tree.
 * <ul>
 * <li>The lights are written in the order the engine combines them, the one of {@code getShadowingLights()}: reading
 *     them back in that order gives the same sums of colors, to the last bit.</li>
 * <li>The kinds of lights the format knows are DirectionalLight, PointLight and SpotLight, exactly: a subclass of
 *     one of them would be read back as its parent, without what it adds, so it is refused.</li>
 * <li>A value equal to its default is not written.</li>
 * </ul>
 */
final class LightingToDto {

	/** The names of the boxes of the shadow maps, by the value of ShadowingLight.SHADOWING_BOX_* (1 to 4) */
	static final String[] BOXES = { null, "world", "viewFrustum", "element", "specific" };

	private LightingToDto() {
	}

	/**
	 * @param lighting the lighting to write, or null
	 * @param world    the World lit, where the Elements covered by a shadow map are looked for
	 * @return the lighting as written, null if there is none
	 * @throws ModelIOException for a kind of light the format does not know, or a shadow map that covers an Element
	 *                          outside the World
	 */
	static LightingDto toDto(Lighting lighting, World world) throws ModelIOException {
		if (lighting == null) return null;
		List<ShadowingLight> all = lighting.getShadowingLights();
		if (all.size() != lighting.getDirectionalLights().size() + lighting.getPointLights().size()) {
			throw new ModelIOException("Lighting: its lists of lights do not agree (a light added to a list returned by"
					+ " a getter rather than with addDirectionalLight(), addPointLight() or addSpotLight())");
		}
		List<LightDto> lights = new ArrayList<>();
		for (int i = 0; i < all.size(); i++) {
			lights.add(light(all.get(i), world, "Lighting, light " + i));
		}
		return new LightingDto(lighting.hasSpecular() ? Boolean.TRUE : null, ambient(lighting.getAmbientLight()),
				lights.isEmpty() ? null : lights);
	}

	private static AmbientDto ambient(AmbientLight a) throws ModelIOException {
		if (a == null) return null;
		if (a.getClass() != AmbientLight.class) {
			throw new ModelIOException("Lighting, ambient light: a light of kind " + a.getClass().getName()
					+ " cannot be saved, the format knows the AmbientLight only");
		}
		return new AmbientDto(a.isEnabled() ? null : Boolean.FALSE, a.getIntensity(), color(a.getLightColor()));
	}

	private static LightDto light(ShadowingLight light, World world, String where) throws ModelIOException {
		String type;
		float[] direction = null, position = null;
		Float maxDistance = null, outer = null, inner = null;
		if (light.getClass() == DirectionalLight.class) {
			type = "directional";
			// The direction as the program gave it, not the unit light vector the engine derives from it: read back, the
			// engine derives the same light vector from the same numbers, to the bit (normalized again, a unit vector
			// may change in its last bit)
			direction = xyz(((DirectionalLight) light).getGivenDirection());
		} else if (light.getClass() == PointLight.class || light.getClass() == SpotLight.class) {
			PointLight p = (PointLight) light;
			Vector4 at = p.getPosition();
			position = new float[] { at.getX(), at.getY(), at.getZ() };
			maxDistance = p.getMaxDistance();
			if (p instanceof SpotLight s) {
				type = "spot";
				direction = xyz(s.getGivenDirection()); // as given, for the same reason
				outer = s.getOuterAngle();
				inner = s.getInnerAngle();
			} else {
				type = "point";
			}
		} else {
			throw new ModelIOException(where + ": a light of kind " + light.getClass().getName()
					+ " cannot be saved, the format knows DirectionalLight, PointLight and SpotLight only");
		}
		return new LightDto(type, light.isEnabled() ? null : Boolean.FALSE, color(light.getLightColor()),
				light.getIntensity() == 1 ? null : light.getIntensity(), position, direction, maxDistance, outer, inner,
				shadows(light, world, where), appearance(light.getAppearance()));
	}

	private static float[] xyz(Vector3 v) {
		return new float[] { v.getX(), v.getY(), v.getZ() };
	}

	/** @return the settings of the shadows that differ from the defaults, null if none does */
	private static ShadowsDto shadows(ShadowingLight light, World world, String where) throws ModelIOException {
		Integer mapSize = light.getShadowMapSize() == light.getDefaultShadowMapSize() ? null : light.getShadowMapSize();
		String filter = light.getShadowFilter() == ShadowFilter.HARD ? null : light.getShadowFilter().name();
		int[] element = null;
		String box = null;
		if (light.getShadowingElement() != null) {
			element = path(light.getShadowingElement(), world);
			if (element == null) {
				throw new ModelIOException(where + ": its shadow map covers the Element '"
						+ light.getShadowingElement().getName() + "', which is not in the World");
			}
		} else {
			int type = light.getShadowingBoxType();
			if (type < 1 || type >= BOXES.length) {
				throw new ModelIOException(where + ": unknown type of shadowing box " + type);
			}
			if (type != ShadowingLight.SHADOWING_BOX_WORLD) box = BOXES[type];
		}
		Boolean cast = light.isCastShadows() ? null : Boolean.FALSE;
		Boolean backFaceCulling = light.isBackFaceCulling() ? null : Boolean.FALSE;
		if (cast == null && mapSize == null && filter == null && backFaceCulling == null && box == null
				&& element == null) {
			return null;
		}
		return new ShadowsDto(cast, mapSize, filter, backFaceCulling, box, element);
	}

	private static AppearanceDto appearance(LightAppearance a) {
		if (a == null) return null;
		return new AppearanceDto(a.getMode() == null ? null : a.getMode().name(), JsonColors.toText(a.getColor()),
				orNull(a.getCoreRadius(), LightAppearance.DEFAULT_CORE_RADIUS),
				orNull(a.getGlowRadius(), LightAppearance.DEFAULT_GLOW_RADIUS),
				orNull(a.getGain(), LightAppearance.DEFAULT_GAIN),
				orNull(a.getSunDiscAngle(), LightAppearance.DEFAULT_SUN_DISC_ANGLE),
				orNull(a.getSunGlowAngle(), LightAppearance.DEFAULT_SUN_GLOW_ANGLE),
				orNull(a.getFlareGain(), LightAppearance.DEFAULT_FLARE_GAIN),
				orNull(a.getShaftsGain(), LightAppearance.DEFAULT_SHAFTS_GAIN));
	}

	private static Float orNull(float value, float defaultValue) {
		return value == defaultValue ? null : value;
	}

	/** @return the color as text, null for white, the default color of a light */
	private static String color(Color c) {
		return Color.WHITE.equals(c) ? null : JsonColors.toText(c);
	}

	/**
	 * @return the path of the indices of an Element in the tree of the World ([0, 2]: the third child of the first
	 *         root element), found by identity; null if it is not in the World
	 */
	static int[] path(Element target, World world) {
		List<Integer> path = new ArrayList<>();
		if (!find(target, world.getElements(), path)) return null;
		return path.stream().mapToInt(Integer::intValue).toArray();
	}

	private static boolean find(Element target, List<Element> elements, List<Integer> path) {
		if (elements == null) return false;
		for (int i = 0; i < elements.size(); i++) {
			path.add(i);
			Element e = elements.get(i);
			if (e == target || find(target, e.getSubElements(), path)) return true;
			path.remove(path.size() - 1);
		}
		return false;
	}
}
