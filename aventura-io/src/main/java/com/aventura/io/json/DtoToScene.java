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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.aventura.context.RenderContext;
import com.aventura.context.RenderContext.RenderingType;
import com.aventura.io.Lens;
import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.io.Rendering;
import com.aventura.io.SceneCamera;
import com.aventura.io.Shot;
import com.aventura.io.json.dto.CameraDto;
import com.aventura.io.json.dto.LensDto;
import com.aventura.io.json.dto.ModelFileDto;
import com.aventura.io.json.dto.RenderingDto;
import com.aventura.io.json.dto.ShotDto;
import com.aventura.math.vector.Vector4;
import com.aventura.model.light.LightGlowMode;
import com.aventura.model.perspective.PerspectiveType;

/**
 * The mapper of the reader for the cameras, the renderings and the shots: turns their DTOs (Data Transfer Objects)
 * into {@link SceneCamera}s, {@link Rendering}s and {@link Shot}s. The reverse of {@link SceneToDto}, in the check pass
 * of {@link DtoToModel}: the classes of the API refuse the values out of their range (a lens with an empty volume, a
 * camera whose eye is its point of interest...), and the names are checked (unique in each list, a shot designates a
 * camera and a rendering of the file, the default shot is a shot of the file). Nothing depends on the World: the
 * result is added to the document once the World is built.
 */
final class DtoToScene {

	/** The checks and the messages of the reader */
	private final DtoToModel reader;

	private final Map<String, SceneCamera> cameras = new LinkedHashMap<>();
	private final Map<String, Rendering> renderings = new LinkedHashMap<>();
	private final List<Shot> shots = new ArrayList<>();
	private Shot defaultShot;

	DtoToScene(DtoToModel reader) {
		this.reader = reader;
	}

	/**
	 * @param file the whole file
	 * @throws ModelIOException if a camera, a rendering or a shot is not valid
	 */
	void check(ModelFileDto file) throws ModelIOException {
		if (file.cameras() != null) {
			for (int i = 0; i < file.cameras().size(); i++) {
				CameraDto dto = file.cameras().get(i);
				String where = "cameras, camera " + i;
				if (dto == null) throw reader.error(where, "empty (null)");
				SceneCamera camera = camera(dto, where);
				if (cameras.put(camera.getName(), camera) != null) {
					throw reader.error(where, "another camera is named '" + camera.getName() + "'");
				}
			}
		}
		if (file.renderings() != null) {
			for (int i = 0; i < file.renderings().size(); i++) {
				RenderingDto dto = file.renderings().get(i);
				String where = "renderings, rendering " + i;
				if (dto == null) throw reader.error(where, "empty (null)");
				Rendering rendering = rendering(dto, where);
				if (renderings.put(rendering.getName(), rendering) != null) {
					throw reader.error(where, "another rendering is named '" + rendering.getName() + "'");
				}
			}
		}
		if (file.shots() != null) {
			List<String> names = new ArrayList<>();
			for (int i = 0; i < file.shots().size(); i++) {
				ShotDto dto = file.shots().get(i);
				String where = "shots, shot " + i;
				if (dto == null) throw reader.error(where, "empty (null)");
				Shot shot = shot(dto, where);
				if (names.contains(shot.name())) throw reader.error(where, "another shot is named '" + shot.name() + "'");
				names.add(shot.name());
				shots.add(shot);
			}
		}
		if (file.defaultShot() != null) {
			for (Shot shot : shots) {
				if (shot.name().equals(file.defaultShot())) defaultShot = shot;
			}
			if (defaultShot == null) {
				throw reader.error("defaultShot", "no shot is named '" + file.defaultShot() + "'");
			}
		}
	}

	private SceneCamera camera(CameraDto dto, String where) throws ModelIOException {
		if (dto.name() != null) where = where + " '" + dto.name() + "'";
		reader.checkNumbers(dto.eye(), 3, where, "eye");
		reader.checkNumbers(dto.poi(), 3, where, "poi");
		Vector4 up = Vector4.zAxis();
		if (dto.up() != null) {
			reader.checkNumbers(dto.up(), 3, where, "up");
			up = new Vector4(dto.up()[0], dto.up()[1], dto.up()[2], 0);
		}
		if (dto.lens() == null) throw reader.error(where, "a camera needs its \"lens\"");
		Lens lens = lens(dto.lens(), where + ", lens");
		try {
			return new SceneCamera(dto.name(), point(dto.eye()), point(dto.poi()), up, lens);
		} catch (IllegalArgumentException e) {
			throw reader.error(where, e.getMessage());
		}
	}

	private static Vector4 point(float[] p) {
		return new Vector4(p[0], p[1], p[2], 1);
	}

	private Lens lens(LensDto dto, String where) throws ModelIOException {
		if (dto.type() == null) throw reader.error(where, "no \"type\" (\"FRUSTUM\" or \"ORTHOGRAPHIC\")");
		PerspectiveType type = valueOf(PerspectiveType.class, dto.type(), where, "type");
		Float[] bounds = { dto.left(), dto.right(), dto.bottom(), dto.top(), dto.near(), dto.far() };
		String[] names = { "left", "right", "bottom", "top", "near", "far" };
		for (int i = 0; i < bounds.length; i++) {
			if (bounds[i] == null) throw reader.error(where, "a lens needs its \"" + names[i] + "\"");
		}
		try {
			return new Lens(type, dto.left(), dto.right(), dto.bottom(), dto.top(), dto.near(), dto.far());
		} catch (IllegalArgumentException e) {
			throw reader.error(where, e.getMessage());
		}
	}

	private Rendering rendering(RenderingDto dto, String where) throws ModelIOException {
		if (dto.name() != null) where = where + " '" + dto.name() + "'";
		if (dto.type() == null) throw reader.error(where, "no \"type\" (one of " + Arrays.toString(RenderingType.values()) + ")");
		RenderContext c = new RenderContext(valueOf(RenderingType.class, dto.type(), where, "type"));
		if (dto.lines() != null) c.setRenderingLines(dto.lines());
		if (dto.backFaceCulling() != null) c.setBackFaceCulling(dto.backFaceCulling());
		if (dto.textures() != null) c.setTextureProcessing(dto.textures());
		if (dto.shadows() != null) c.setShadowing(dto.shadows());
		if (dto.reflections() != null) c.setReflections(dto.reflections());
		if (dto.fresnel() != null) c.setFresnel(dto.fresnel());
		if (dto.edgeAngle() != null) {
			reader.checkFinite(dto.edgeAngle(), where, "edgeAngle");
			if (dto.edgeAngle() < 0) throw reader.error(where, "edgeAngle cannot be negative: " + dto.edgeAngle());
			c.setEdgeAngle(dto.edgeAngle());
		}
		reader.checkColor(dto.edgeColor(), where, "edgeColor");
		if (dto.edgeColor() != null) c.setEdgeColor(JsonColors.parse(dto.edgeColor()));
		if (dto.lightGlow() != null) c.setLightGlow(dto.lightGlow());
		if (dto.lightGlowMode() != null) c.setLightGlowMode(valueOf(LightGlowMode.class, dto.lightGlowMode(), where, "lightGlowMode"));
		if (dto.atmosphere() != null) c.setAtmosphere(dto.atmosphere());
		if (dto.mipmapping() != null) c.setMipmapping(dto.mipmapping());
		if (dto.lightShafts() != null) c.setLightShafts(dto.lightShafts());
		reader.checkColor(dto.monochromeColor(), where, "monochromeColor");
		if (dto.monochromeColor() != null) c.setMonochromeColor(JsonColors.parse(dto.monochromeColor()));
		try {
			return new Rendering(dto.name(), c);
		} catch (IllegalArgumentException e) {
			throw reader.error(where, e.getMessage());
		}
	}

	private Shot shot(ShotDto dto, String where) throws ModelIOException {
		if (dto.name() != null) where = where + " '" + dto.name() + "'";
		SceneCamera camera = cameras.get(dto.camera());
		if (camera == null) throw reader.error(where, "no camera is named '" + dto.camera() + "'");
		Rendering rendering = renderings.get(dto.rendering());
		if (rendering == null) throw reader.error(where, "no rendering is named '" + dto.rendering() + "'");
		try {
			return new Shot(dto.name(), camera, rendering);
		} catch (IllegalArgumentException e) {
			throw reader.error(where, e.getMessage());
		}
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

	/**
	 * Adds the cameras, the renderings and the shots to the document, in the order of the file.
	 * @param document the builder of the document read
	 */
	void addTo(ModelDocument.Builder document) {
		cameras.values().forEach(document::camera);
		renderings.values().forEach(document::rendering);
		shots.forEach(document::shot);
		document.defaultShot(defaultShot);
	}
}
