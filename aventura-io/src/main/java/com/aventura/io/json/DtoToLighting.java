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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.aventura.io.ModelIOException;
import com.aventura.io.json.dto.AmbientDto;
import com.aventura.io.json.dto.AppearanceDto;
import com.aventura.io.json.dto.ElementDto;
import com.aventura.io.json.dto.LightDto;
import com.aventura.io.json.dto.LightingDto;
import com.aventura.io.json.dto.ShadowsDto;
import com.aventura.io.json.dto.WorldDto;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.DirectionalLight;
import com.aventura.model.light.LightAppearance;
import com.aventura.model.light.LightGlowMode;
import com.aventura.model.light.Lighting;
import com.aventura.model.light.PointLight;
import com.aventura.model.light.ShadowFilter;
import com.aventura.model.light.ShadowingLight;
import com.aventura.model.light.SpotLight;
import com.aventura.model.world.Element;
import com.aventura.model.world.World;

/**
 * The mapper of the reader for the lighting: turns the DTOs (Data Transfer Objects) of the lighting into a Lighting.
 * The reverse of {@link LightingToDto}, in the passes of {@link DtoToModel}:
 * <ol>
 * <li><b>Check</b>, by making the lights: their constructors and setters refuse the values out of their range (an
 *     angle of a spot light, the size of a shadow map...), with a message that says why. The path of an Element
 *     covered by a shadow map is checked against the elements of the file.</li>
 * <li><b>Build</b>, once the World is built: each such path designates its Element, and the Lighting is complete.</li>
 * </ol>
 * The lights are added in the order of the file, which is the order the engine combines them.
 */
final class DtoToLighting {

	/** The checks and the messages of the reader */
	private final DtoToModel reader;

	/** The lighting made by the check, null if the file has none */
	private Lighting lighting;

	/** The path of the Element covered by the shadow map of each light that has one, resolved by the build */
	private final Map<ShadowingLight, int[]> elements = new IdentityHashMap<>();

	DtoToLighting(DtoToModel reader) {
		this.reader = reader;
	}

	// ---------------------------------------------------------------------------------------------------------------
	// 1. Check
	// ---------------------------------------------------------------------------------------------------------------

	/**
	 * @param dto   the lighting of the file, or null
	 * @param world the World of the file, already checked, against which the paths of the Elements are checked
	 * @throws ModelIOException if the lighting is not valid
	 */
	void check(LightingDto dto, WorldDto world) throws ModelIOException {
		if (dto == null) return;
		Lighting l = new Lighting();
		if (Boolean.TRUE.equals(dto.specular())) l.setSpecularLight(true);
		if (dto.ambient() != null) l.setAmbientLight(ambient(dto.ambient()));
		if (dto.lights() != null) {
			for (int i = 0; i < dto.lights().size(); i++) {
				String where = "lighting, light " + i;
				LightDto light = dto.lights().get(i);
				if (light == null) throw reader.error(where, "empty (null)");
				ShadowingLight made = light(light, world, where);
				if (made instanceof DirectionalLight d) {
					l.addDirectionalLight(d);
				} else if (made instanceof SpotLight s) {
					l.addSpotLight(s);
				} else {
					l.addPointLight((PointLight) made);
				}
			}
		}
		lighting = l;
	}

	private AmbientLight ambient(AmbientDto dto) throws ModelIOException {
		String where = "lighting, ambient";
		reader.checkFinite(dto.intensity(), where, "intensity");
		reader.checkColor(dto.color(), where, "color");
		AmbientLight a = new AmbientLight(dto.intensity());
		if (dto.color() != null) a.setLightColor(JsonColors.parse(dto.color()));
		if (Boolean.FALSE.equals(dto.enabled())) a.setEnabled(false);
		return a;
	}

	private ShadowingLight light(LightDto dto, WorldDto world, String where) throws ModelIOException {
		if (dto.type() == null) throw reader.error(where, "no \"type\" (\"directional\", \"point\" or \"spot\")");
		float intensity = dto.intensity() == null ? 1 : dto.intensity();
		reader.checkFinite(intensity, where, "intensity");
		reader.checkColor(dto.color(), where, "color");
		ShadowsDto shadows = dto.shadows();
		int box = shadows == null ? ShadowingLight.SHADOWING_BOX_WORLD : box(shadows, where);

		ShadowingLight light;
		switch (dto.type()) {
		case "directional": {
			none(dto.position(), where, "directional", "position");
			none(dto.maxDistance(), where, "directional", "maxDistance");
			none(dto.outerAngle(), where, "directional", "outerAngle");
			none(dto.innerAngle(), where, "directional", "innerAngle");
			Vector3 direction = direction(dto.direction(), where);
			light = new DirectionalLight(direction, intensity, box);
			break;
		}
		case "point": {
			none(dto.direction(), where, "point", "direction");
			none(dto.outerAngle(), where, "point", "outerAngle");
			none(dto.innerAngle(), where, "point", "innerAngle");
			light = new PointLight(box, position(dto.position(), where), maxDistance(dto.maxDistance(), where),
					intensity);
			break;
		}
		case "spot": {
			Vector3 direction = direction(dto.direction(), where);
			SpotLight spot = new SpotLight(box, null, position(dto.position(), where),
					maxDistance(dto.maxDistance(), where));
			spot.setIntensity(intensity);
			if (dto.outerAngle() == null) throw reader.error(where, "a spot light needs its \"outerAngle\"");
			reader.checkFinite(dto.outerAngle(), where, "outerAngle");
			float inner = dto.innerAngle() == null ? dto.outerAngle() * SpotLight.DEFAULT_INNER_RATIO : dto.innerAngle();
			reader.checkFinite(inner, where, "innerAngle");
			try {
				spot.setDirection(direction);
				spot.setAngles(dto.outerAngle(), inner);
			} catch (IllegalArgumentException e) {
				throw reader.error(where, e.getMessage());
			}
			light = spot;
			break;
		}
		default:
			throw reader.error(where, "unknown type of light \"" + dto.type()
					+ "\" (\"directional\", \"point\" or \"spot\" expected)");
		}
		if (dto.color() != null) light.setLightColor(JsonColors.parse(dto.color()));
		if (Boolean.FALSE.equals(dto.enabled())) light.setEnabled(false);
		if (shadows != null) shadows(light, shadows, world, where);
		if (dto.appearance() != null) light.setAppearance(appearance(dto.appearance(), where + ", appearance"));
		return light;
	}

	/** Refuses an entry that does not belong to this kind of light */
	private void none(Object value, String where, String type, String name) throws ModelIOException {
		if (value != null) throw reader.error(where, "a " + type + " light has no \"" + name + "\"");
	}

	private Vector3 direction(float[] d, String where) throws ModelIOException {
		reader.checkNumbers(d, 3, where, "direction");
		if (d[0] == 0 && d[1] == 0 && d[2] == 0) throw reader.error(where, "the direction is the zero vector");
		return new Vector3(d[0], d[1], d[2]);
	}

	private Vector4 position(float[] p, String where) throws ModelIOException {
		reader.checkNumbers(p, 3, where, "position");
		return new Vector4(p[0], p[1], p[2], 1);
	}

	private float maxDistance(Float max, String where) throws ModelIOException {
		if (max == null) throw reader.error(where, "a point or spot light needs its \"maxDistance\"");
		reader.checkFinite(max, where, "maxDistance");
		if (!(max > 0)) throw reader.error(where, "maxDistance must be positive: " + max);
		return max;
	}

	/** @return the value of ShadowingLight.SHADOWING_BOX_* of the box of the shadows */
	private int box(ShadowsDto shadows, String where) throws ModelIOException {
		if (shadows.box() == null) {
			return shadows.element() != null ? ShadowingLight.SHADOWING_BOX_ELEMENT : ShadowingLight.SHADOWING_BOX_WORLD;
		}
		int box = Arrays.asList(LightingToDto.BOXES).indexOf(shadows.box());
		if (box < 1) {
			throw reader.error(where + ", shadows", "unknown box \"" + shadows.box()
					+ "\" (\"world\", \"viewFrustum\", \"element\" or \"specific\" expected)");
		}
		if (shadows.element() != null && box != ShadowingLight.SHADOWING_BOX_ELEMENT) {
			throw reader.error(where + ", shadows", "an \"element\" covered with the box \"" + shadows.box() + "\"");
		}
		return box;
	}

	private void shadows(ShadowingLight light, ShadowsDto dto, WorldDto world, String where) throws ModelIOException {
		where = where + ", shadows";
		if (Boolean.FALSE.equals(dto.cast())) light.setCastShadows(false);
		if (Boolean.FALSE.equals(dto.backFaceCulling())) light.setBackFaceCulling(false);
		try {
			if (dto.mapSize() != null) light.setShadowMapSize(dto.mapSize());
		} catch (IllegalArgumentException e) {
			throw reader.error(where, e.getMessage());
		}
		if (dto.filter() != null) light.setShadowFilter(valueOf(ShadowFilter.class, dto.filter(), where, "filter"));
		if (dto.element() != null) {
			checkPath(dto.element(), world, where);
			elements.put(light, dto.element());
		}
	}

	/** Checks that a path of indices designates an element of the file */
	private void checkPath(int[] path, WorldDto world, String where) throws ModelIOException {
		if (path.length == 0) throw reader.error(where, "the path of the \"element\" is empty");
		List<ElementDto> level = world.elements();
		for (int depth = 0; depth < path.length; depth++) {
			if (level == null || path[depth] < 0 || path[depth] >= level.size()) {
				throw reader.error(where, "the \"element\" " + Arrays.toString(path) + " is not in the world (no index "
						+ path[depth] + " at depth " + depth + ")");
			}
			level = level.get(path[depth]).children();
		}
	}

	private LightAppearance appearance(AppearanceDto dto, String where) throws ModelIOException {
		LightAppearance a = new LightAppearance();
		if (dto.mode() != null) a.setMode(valueOf(LightGlowMode.class, dto.mode(), where, "mode"));
		reader.checkColor(dto.color(), where, "color");
		if (dto.color() != null) a.setColor(JsonColors.parse(dto.color()));
		try {
			if (dto.coreRadius() != null) a.setCoreRadius(finite(dto.coreRadius(), where, "coreRadius"));
			if (dto.glowRadius() != null) a.setGlowRadius(finite(dto.glowRadius(), where, "glowRadius"));
			if (dto.gain() != null) a.setGain(finite(dto.gain(), where, "gain"));
			if (dto.sunDiscAngle() != null) a.setSunDiscAngle(finite(dto.sunDiscAngle(), where, "sunDiscAngle"));
			if (dto.sunGlowAngle() != null) a.setSunGlowAngle(finite(dto.sunGlowAngle(), where, "sunGlowAngle"));
			if (dto.flareGain() != null) a.setFlareGain(finite(dto.flareGain(), where, "flareGain"));
			if (dto.shaftsGain() != null) a.setShaftsGain(finite(dto.shaftsGain(), where, "shaftsGain"));
		} catch (IllegalArgumentException e) {
			throw reader.error(where, e.getMessage());
		}
		return a;
	}

	private float finite(float value, String where, String name) throws ModelIOException {
		reader.checkFinite(value, where, name);
		return value;
	}

	private <E extends Enum<E>> E valueOf(Class<E> type, String name, String where, String entry)
			throws ModelIOException {
		try {
			return Enum.valueOf(type, name);
		} catch (IllegalArgumentException e) {
			throw reader.error(where, "unknown " + entry + " \"" + name + "\" (one of "
					+ Arrays.toString(type.getEnumConstants()) + " expected)");
		}
	}

	// ---------------------------------------------------------------------------------------------------------------
	// 2. Build
	// ---------------------------------------------------------------------------------------------------------------

	/**
	 * @param world the World built from the file
	 * @return the lighting, each Element covered by a shadow map designated; null if the file has none
	 */
	Lighting build(World world) {
		for (Map.Entry<ShadowingLight, int[]> entry : elements.entrySet()) {
			List<Element> level = new ArrayList<>(world.getElements());
			Element e = null;
			for (int index : entry.getValue()) {
				e = level.get(index); // checked against the file, which the World mirrors
				level = e.getSubElements() == null ? List.of() : e.getSubElements();
			}
			entry.getKey().setShadowingElement(e);
		}
		return lighting;
	}
}
