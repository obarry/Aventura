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
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.io.json.dto.AtmosphereDto;
import com.aventura.io.json.dto.BackgroundGradientDto;
import com.aventura.io.json.dto.FogDto;
import com.aventura.io.json.dto.HazeDto;
import com.aventura.io.json.dto.ElementDto;
import com.aventura.io.json.dto.MapDto;
import com.aventura.io.json.dto.ModelFileDto;
import com.aventura.io.json.dto.ReflectionDto;
import com.aventura.io.json.dto.SpecularDto;
import com.aventura.io.json.dto.TextureDto;
import com.aventura.io.json.dto.TriangleDto;
import com.aventura.io.json.dto.VertexDto;
import com.aventura.io.json.dto.WorldDto;
import com.aventura.math.transform.Transformation;
import com.aventura.math.vector.Matrix4;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.atmosphere.Atmosphere;
import com.aventura.model.atmosphere.Haze;
import com.aventura.model.atmosphere.SphericalFog;
import com.aventura.model.texture.SurfaceMap;
import com.aventura.model.texture.Texture;
import com.aventura.model.texture.TextureLoadException;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;

/**
 * The mapper of the reader: turns the DTOs (Data Transfer Objects) of a file into a World. The reverse of
 * {@link ModelToDto}, in three passes, so that a broken file never gives a half-built World:
 * <ol>
 * <li><b>Check</b> the DTOs: every index, color, number, wrap mode and map identifier, before anything is built or
 *     loaded. The checks are cheap, and a file that fails one is refused before its images are read.</li>
 * <li><b>Load the maps</b>: read each image of the table of the maps, its path resolved against the folder of the
 *     model file.</li>
 * <li><b>Build</b> the World: plain Elements (raw geometry needs no shape class), with the public setters of the
 *     engine. The World is not built ({@code build()} and {@code rebuild()} would regenerate, that is erase, the
 *     geometry of plain Elements): it is ready to render as it is.</li>
 * </ol>
 * An error names the file, the Element (its path from the root) and what is wrong.
 */
final class DtoToModel {

	/** The folder the relative paths of the images are resolved against; null if unknown */
	private final Path folder;

	/** The file (or "the stream") at the head of the messages */
	private final String source;

	/** What the reader noticed without refusing the file */
	private final List<String> warnings;

	/** The maps, loaded, by identifier */
	private final Map<String, Texture> maps = new HashMap<>();

	/** The atmosphere of the World, made by the check (its setters check the values), null if none */
	private Atmosphere atmosphere;

	/**
	 * @param folder   the folder the relative paths of the images are resolved against, or null if unknown (a model
	 *                 that refers to an image by a relative path is then refused)
	 * @param source   the file read, as the messages name it
	 * @param warnings the list the warnings are added to
	 */
	DtoToModel(Path folder, String source, List<String> warnings) {
		this.folder = folder == null ? null : folder.toAbsolutePath().normalize();
		this.source = source;
		this.warnings = warnings;
	}

	/**
	 * @param world the World of the file, checked by none of the passes yet
	 * @return the World built
	 * @throws ModelIOException if the World is not valid, or if an image cannot be read
	 */
	World toModel(WorldDto world) throws ModelIOException {
		return toDocument(new ModelFileDto(null, null, null, world, null, null, null, null, null)).build().getWorld();
	}

	/**
	 * @param file the whole file, checked by none of the passes yet
	 * @return the builder of the document: the World and its scene (lighting, cameras, renderings, shots), built; the
	 *         reader adds the source
	 * @throws ModelIOException if the file is not valid, or if an image cannot be read
	 */
	ModelDocument.Builder toDocument(ModelFileDto file) throws ModelIOException {
		DtoToLighting lighting = new DtoToLighting(this);
		DtoToScene scene = new DtoToScene(this);
		check(file.world());
		lighting.check(file.lighting(), file.world());
		scene.check(file);
		loadMaps(file.world().maps());
		World world = build(file.world());
		ModelDocument.Builder document = ModelDocument.builder(world).lighting(lighting.build(world));
		scene.addTo(document);
		return document;
	}

	ModelIOException error(String where, String what) {
		return new ModelIOException(source + ": " + where + ": " + what);
	}

	// ---------------------------------------------------------------------------------------------------------------
	// 1. Check
	// ---------------------------------------------------------------------------------------------------------------

	private void check(WorldDto world) throws ModelIOException {
		if (world == null) throw new ModelIOException(source + ": no \"world\" entry");
		checkColor(world.color(), "world", "color");
		checkColor(world.backgroundColor(), "world", "backgroundColor");
		BackgroundGradientDto g = world.backgroundGradient();
		if (g != null) {
			if (g.zenith() == null || g.horizon() == null || g.nadir() == null) {
				throw error("world", "the background gradient needs its three colors, zenith, horizon and nadir");
			}
			checkColor(g.zenith(), "world, background gradient", "zenith");
			checkColor(g.horizon(), "world, background gradient", "horizon");
			checkColor(g.nadir(), "world, background gradient", "nadir");
		}
		atmosphere = atmosphere(world.atmosphere());
		if (world.maps() != null) {
			for (Map.Entry<String, MapDto> entry : world.maps().entrySet()) {
				checkMap(entry.getKey(), entry.getValue());
			}
		}
		if (world.elements() != null) {
			for (ElementDto e : world.elements()) {
				if (e == null) throw error("world", "an empty element (null) in the list of the elements");
				checkElement(e, world, name(e));
			}
		}
	}

	/**
	 * The atmosphere is checked by making it: the setters of Haze and SphericalFog refuse the values out of their range
	 * (a visibility not greater than the start distance, a radius of 0...), with a message that says why. Making it
	 * is cheap, and it changes nothing outside: the World gets it in the build pass.
	 * @return the atmosphere, null if the file has none
	 */
	private Atmosphere atmosphere(AtmosphereDto dto) throws ModelIOException {
		if (dto == null) return null;
		Atmosphere a = new Atmosphere();
		HazeDto h = dto.haze();
		if (h != null) {
			String where = "world, atmosphere, haze";
			checkFinite(h.visibility(), where, "visibility");
			Haze haze = new Haze();
			try {
				if (h.model() != null) haze.setModel(Haze.Model.valueOf(h.model()));
				haze.setVisibility(h.visibility()); // before the start distance, which must stay below it
				if (h.startDistance() != null) haze.setStartDistance(h.startDistance());
				if (h.maxFactor() != null) haze.setMaxFactor(h.maxFactor());
			} catch (IllegalArgumentException e) {
				throw error(where, h.model() != null && !isHazeModel(h.model())
						? "unknown model \"" + h.model() + "\" (one of " + java.util.Arrays.toString(Haze.Model.values())
								+ " expected)"
						: e.getMessage());
			}
			checkColor(h.color(), where, "color");
			haze.setColor(JsonColors.parse(h.color()));
			if (Boolean.FALSE.equals(h.enabled())) haze.setEnabled(false);
			a.setHaze(haze);
		}
		if (Boolean.FALSE.equals(dto.hazeOn())) a.setHaze(false);
		if (dto.fogs() != null) {
			for (int i = 0; i < dto.fogs().size(); i++) {
				FogDto f = dto.fogs().get(i);
				String where = "world, atmosphere, fog " + i;
				if (f == null) throw error(where, "empty (null)");
				if (!"sphere".equals(f.type())) {
					throw error(where, "unknown kind of fog \"" + f.type() + "\" (the format knows \"sphere\")");
				}
				checkNumbers(f.center(), 3, where, "center");
				if (f.radius() == null) throw error(where, "no \"radius\"");
				checkFinite(f.radius(), where, "radius");
				checkFinite(f.visibility(), where, "visibility");
				SphericalFog fog;
				try {
					fog = new SphericalFog(new Vector4(f.center()[0], f.center()[1], f.center()[2], 1), f.radius(),
							f.visibility());
				} catch (IllegalArgumentException e) {
					throw error(where, e.getMessage());
				}
				checkColor(f.color(), where, "color");
				if (f.color() != null) fog.setColor(JsonColors.parse(f.color()));
				if (Boolean.FALSE.equals(f.enabled())) fog.setEnabled(false);
				a.addFog(fog);
			}
		}
		if (Boolean.FALSE.equals(dto.fogOn())) a.setFog(false);
		return a;
	}

	private static boolean isHazeModel(String name) {
		for (Haze.Model m : Haze.Model.values()) {
			if (m.name().equals(name)) return true;
		}
		return false;
	}

	private void checkMap(String id, MapDto map) throws ModelIOException {
		String where = "map '" + id + "'";
		if (map == null) throw error(where, "empty (null)");
		if (map.path() == null || map.path().isBlank()) throw error(where, "no \"path\" to its image");
		if (map.direction() != null && map.direction() != Texture.TEXTURE_DIRECTION_HORIZONTAL
				&& map.direction() != Texture.TEXTURE_DIRECTION_VERTICAL) {
			throw error(where, "direction " + map.direction() + " (1 horizontal or 2 vertical expected)");
		}
		checkOrientation(map.horizontalOrientation(), where, "horizontalOrientation");
		checkOrientation(map.verticalOrientation(), where, "verticalOrientation");
		if (map.wrap() != null) {
			try {
				SurfaceMap.WrapMode.valueOf(map.wrap());
			} catch (IllegalArgumentException e) {
				throw error(where, "unknown wrap mode \"" + map.wrap() + "\" (one of "
						+ java.util.Arrays.toString(SurfaceMap.WrapMode.values()) + " expected)");
			}
		}
	}

	private void checkOrientation(Integer orientation, String where, String name) throws ModelIOException {
		if (orientation != null && orientation != Texture.TEXTURE_ORIENTATION_NORMAL
				&& orientation != Texture.TEXTURE_ORIENTATION_OPPOSITE) {
			throw error(where, name + " " + orientation + " (1 normal or 2 opposite expected)");
		}
	}

	private void checkElement(ElementDto e, WorldDto world, String path) throws ModelIOException {
		String where = "element " + path;
		checkColor(e.color(), where, "color");
		checkColor(e.emissionColor(), where, "emissionColor");
		checkMapRef(e.emissionMap(), world, where, "emissionMap");
		checkMapRef(e.specularMap(), world, where, "specularMap");
		SpecularDto s = e.specular();
		if (s != null) {
			checkColor(s.color(), where + ", specular", "color");
			if (s.exponent() != null) checkFinite(s.exponent(), where + ", specular", "exponent");
		}
		ReflectionDto r = e.reflection();
		if (r != null) {
			if (r.map() == null) throw error(where + ", reflection", "no \"map\"");
			checkMapRef(r.map(), world, where + ", reflection", "map");
			checkFinite(r.reflectivity(), where + ", reflection", "reflectivity");
			if (r.blur() != null) checkFinite(r.blur(), where + ", reflection", "blur");
		}
		if (e.matrix() != null) checkNumbers(e.matrix(), 16, where, "matrix");

		int nbVertices = e.vertices() == null ? 0 : e.vertices().size();
		for (int i = 0; i < nbVertices; i++) {
			VertexDto v = e.vertices().get(i);
			String vertex = where + ", vertex " + i;
			if (v == null) throw error(vertex, "empty (null)");
			if (v.pos() == null) throw error(vertex, "no \"pos\"");
			checkNumbers(v.pos(), 3, vertex, "pos");
			if (v.normal() != null) checkNumbers(v.normal(), 3, vertex, "normal");
			checkColor(v.color(), vertex, "color");
		}

		if (e.triangles() != null) {
			for (int i = 0; i < e.triangles().size(); i++) {
				checkTriangle(e.triangles().get(i), nbVertices, world, where + ", triangle " + i);
			}
		}

		if (e.children() != null) {
			for (ElementDto child : e.children()) {
				if (child == null) throw error(where, "an empty sub-element (null)");
				checkElement(child, world, path + " > " + name(child));
			}
		}
	}

	private void checkTriangle(TriangleDto t, int nbVertices, WorldDto world, String where) throws ModelIOException {
		if (t == null) throw error(where, "empty (null)");
		if (t.v() == null || t.v().length != 3) {
			throw error(where, "\"v\" must give the indices of 3 vertices");
		}
		for (int index : t.v()) {
			if (index < 0 || index >= nbVertices) {
				throw error(where, "vertex index " + index + " out of range ("
						+ (nbVertices == 0 ? "the element has no vertex" : "0 to " + (nbVertices - 1)) + ")");
			}
		}
		checkColor(t.color(), where, "color");
		checkColor(t.emissionColor(), where, "emissionColor");
		checkMapRef(t.emissionMap(), world, where, "emissionMap");
		TextureDto tex = t.texture();
		if (tex != null) {
			checkMapRef(tex.ref(), world, where + ", texture", "ref");
			if (tex.uv() != null) {
				if (tex.uv().length != 3) {
					throw error(where + ", texture", "\"uv\" must give the coordinates of 3 vertices");
				}
				for (float[] uv : tex.uv()) {
					// (u, v), or (u, v, w) for homogeneous coordinates
					checkNumbers(uv, uv != null && uv.length == 3 ? 3 : 2, where + ", texture", "uv");
				}
			} else if (tex.ref() == null) {
				throw error(where + ", texture", "neither a \"ref\" nor texture coordinates \"uv\"");
			}
			Integer o = tex.orientation();
			if (o != null && o != Triangle.TEXTURE_ISOTROPIC && o != Triangle.TEXTURE_VERTICAL
					&& o != Triangle.TEXTURE_HORIZONTAL) {
				throw error(where + ", texture", "orientation " + o + " (0, 1 or 2 expected)");
			}
		}
	}

	void checkColor(String color, String where, String name) throws ModelIOException {
		try {
			JsonColors.parse(color);
		} catch (IllegalArgumentException e) {
			throw error(where, name + ": " + e.getMessage());
		}
	}

	private void checkMapRef(String id, WorldDto world, String where, String name) throws ModelIOException {
		if (id != null && (world.maps() == null || !world.maps().containsKey(id))) {
			throw error(where, name + " \"" + id + "\" is not in the maps of the world");
		}
	}

	void checkFinite(float value, String where, String name) throws ModelIOException {
		if (!Float.isFinite(value)) throw error(where, name + " is not a finite number: " + value);
	}

	void checkNumbers(float[] numbers, int size, String where, String name) throws ModelIOException {
		if (numbers == null || numbers.length != size) {
			throw error(where, "\"" + name + "\" must have " + size + " numbers, not "
					+ (numbers == null ? "none" : numbers.length));
		}
		for (float f : numbers) checkFinite(f, where, name);
	}

	/** @return the name of an Element of the file, quoted, for the messages */
	private static String name(ElementDto e) {
		return e.name() == null ? "(no name)" : "'" + e.name() + "'";
	}

	// ---------------------------------------------------------------------------------------------------------------
	// 2. Load the maps
	// ---------------------------------------------------------------------------------------------------------------

	private void loadMaps(Map<String, MapDto> table) throws ModelIOException {
		if (table == null) return;
		for (Map.Entry<String, MapDto> entry : table.entrySet()) {
			maps.put(entry.getKey(), loadMap(entry.getKey(), entry.getValue()));
		}
	}

	private Texture loadMap(String id, MapDto map) throws ModelIOException {
		String where = "map '" + id + "'";
		// The path is written with "/" on every platform; Path accepts "/" on Windows too
		Path path = Path.of(map.path());
		if (!path.isAbsolute() && folder == null) {
			throw error(where, "the image " + map.path()
					+ " is given relative to the model file, whose folder is unknown (read from a stream)");
		}
		Path image = folder == null ? path : folder.resolve(path).normalize();
		Texture texture;
		try {
			if (map.direction() == null && map.horizontalOrientation() == null && map.verticalOrientation() == null) {
				texture = new Texture(image.toString());
			} else {
				texture = new Texture(image.toString(),
						map.direction() == null ? Texture.TEXTURE_DIRECTION_VERTICAL : map.direction(),
						map.horizontalOrientation() == null ? Texture.TEXTURE_ORIENTATION_NORMAL
								: map.horizontalOrientation(),
						map.verticalOrientation() == null ? Texture.TEXTURE_ORIENTATION_NORMAL
								: map.verticalOrientation());
			}
		} catch (TextureLoadException e) {
			throw new ModelIOException(source + ": " + where + ": cannot read the image " + map.path()
					+ " (resolved to " + image + "): " + e.getMessage(), e);
		}
		if (map.name() != null) texture.setName(map.name());
		if (map.wrap() != null) texture.setWrapMode(SurfaceMap.WrapMode.valueOf(map.wrap()));
		return texture;
	}

	// ---------------------------------------------------------------------------------------------------------------
	// 3. Build
	// ---------------------------------------------------------------------------------------------------------------

	private World build(WorldDto dto) {
		World world = dto.name() == null ? new World() : new World(dto.name());
		if (dto.color() != null) world.setColor(JsonColors.parse(dto.color()));
		if (dto.backgroundColor() != null) world.setBackgroundColor(JsonColors.parse(dto.backgroundColor()));
		BackgroundGradientDto g = dto.backgroundGradient();
		if (g != null) {
			world.setBackgroundGradient(JsonColors.parse(g.zenith()), JsonColors.parse(g.horizon()),
					JsonColors.parse(g.nadir()));
		}
		if (atmosphere != null) world.setAtmosphere(atmosphere);
		if (dto.elements() != null) {
			for (ElementDto e : dto.elements()) world.addElement(element(e));
		}
		return world;
	}

	private Element element(ElementDto dto) {
		Element e = new Element();
		if (dto.name() != null) e.setName(dto.name()); // the name as it was, the number the constructor added included
		if (dto.closed() != null) e.setClosing(dto.closed());
		e.setColor(JsonColors.parse(dto.color()));
		if (dto.specular() != null) {
			e.setSpecularColor(JsonColors.parse(dto.specular().color()));
			if (dto.specular().exponent() != null) e.setSpecularExp(dto.specular().exponent());
		}
		e.setEmissionColor(JsonColors.parse(dto.emissionColor()));
		e.setEmissionMap(map(dto.emissionMap()));
		e.setSpecularMap(map(dto.specularMap()));
		ReflectionDto r = dto.reflection();
		if (r != null) e.setReflectionMap(map(r.map()), r.reflectivity(), r.blur() == null ? 0 : r.blur());
		if (dto.matrix() != null) e.setTransformation(new Transformation(matrix(dto.matrix())));

		// The vertices, in the order of the file: the triangles refer to them by their index in this list
		List<Vertex> vertices = new ArrayList<>();
		boolean anyNormal = false;
		if (dto.vertices() != null) {
			for (VertexDto v : dto.vertices()) {
				Vertex vertex = new Vertex(new Vector4(v.pos()[0], v.pos()[1], v.pos()[2], 1));
				if (v.normal() != null) {
					vertex.setNormal(new Vector3(v.normal()[0], v.normal()[1], v.normal()[2]));
					anyNormal = true;
				}
				vertex.setColor(JsonColors.parse(v.color()));
				e.addVertex(vertex);
				vertices.add(vertex);
			}
		}

		List<Triangle> faceNormals = new ArrayList<>();
		boolean missingNormal = false; // a triangle shaded with the normals of its vertices, one of which has none
		if (dto.triangles() != null) {
			for (TriangleDto t : dto.triangles()) {
				Triangle triangle = triangle(t, vertices);
				e.addTriangle(triangle);
				if (Boolean.TRUE.equals(t.faceNormal())) {
					faceNormals.add(triangle);
				} else if (triangle.getV1().getNormal() == null || triangle.getV2().getNormal() == null
						|| triangle.getV3().getNormal() == null) {
					missingNormal = true;
				}
			}
		}

		// Normals: those of the file, as they are. They are computed only when the image would need them:
		// - an Element without any normal (a file written by hand or by another tool);
		// - a triangle shaded with the normals of its vertices, one of which has none: computed for some vertices only,
		//   they would no longer be those of the file, so all are computed again, with a warning.
		// A vertex without normal that no such triangle uses is left as it is (ConeFrustum keeps an unused summit).
		if (!vertices.isEmpty() && (!anyNormal || missingNormal)) {
			if (anyNormal) {
				warnings.add("element '" + e.getName() + "': a triangle uses a vertex without normal, the normals of"
						+ " the element were all computed again");
			}
			e.calculateNormals();
		}
		// The triangles shaded with their face normal: the flag of the file, and the normal from the winding
		for (Triangle t : faceNormals) {
			t.setTriangleNormal(true);
			t.calculateNormal();
		}

		if (dto.children() != null) {
			for (ElementDto child : dto.children()) e.addElement(element(child));
		}
		return e;
	}

	private Triangle triangle(TriangleDto dto, List<Vertex> vertices) {
		// The vertices are the Vertex objects of the Element, shared between its triangles as in the original
		Vertex a = vertices.get(dto.v()[0]), b = vertices.get(dto.v()[1]), c = vertices.get(dto.v()[2]);
		TextureDto tex = dto.texture();
		Texture texture = tex == null ? null : map(tex.ref());
		// A texture without texture coordinates goes through the constructor (no setter in the engine for this case)
		Triangle t = tex != null && tex.uv() == null ? new Triangle(a, b, c, texture) : new Triangle(a, b, c);
		if (tex != null && tex.uv() != null) {
			Vector4[] uv = new Vector4[3];
			for (int k = 0; k < 3; k++) {
				float[] q = tex.uv()[k]; // (u, v), or (u, v, w): the homogeneous coordinates of the engine
				uv[k] = new Vector4(q[0], q[1], 0, q.length == 3 ? q[2] : 1);
			}
			if (texture != null) {
				t.setTexture(texture, uv[0], uv[1], uv[2]);
			} else {
				t.setTexture(uv[0], uv[1], uv[2]); // coordinates for the maps of the Element, without a texture
			}
		}
		if (tex != null && tex.orientation() != null) t.setTextureOrientation(tex.orientation());
		t.setColor(JsonColors.parse(dto.color()));
		if (Boolean.TRUE.equals(dto.rectoVerso())) t.setRectoVerso(true);
		t.setEmissionColor(JsonColors.parse(dto.emissionColor()));
		t.setEmissionMap(map(dto.emissionMap()));
		return t;
	}

	private Texture map(String id) {
		return id == null ? null : maps.get(id);
	}

	/** The 16 numbers of the file, row by row, as a matrix */
	private static Matrix4 matrix(float[] m) {
		float[][] a = new float[4][4];
		for (int i = 0; i < 4; i++) {
			for (int j = 0; j < 4; j++) a[i][j] = m[4 * i + j];
		}
		return new Matrix4(a);
	}
}
