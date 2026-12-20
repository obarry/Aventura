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
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.io.json.dto.AtmosphereDto;
import com.aventura.io.json.dto.BackgroundGradientDto;
import com.aventura.io.json.dto.ElementDto;
import com.aventura.io.json.dto.FogDto;
import com.aventura.io.json.dto.HazeDto;
import com.aventura.io.json.dto.MapDto;
import com.aventura.io.json.dto.ModelFileDto;
import com.aventura.io.json.dto.ReflectionDto;
import com.aventura.io.json.dto.SpecularDto;
import com.aventura.io.json.dto.TextureDto;
import com.aventura.io.json.dto.TriangleDto;
import com.aventura.io.json.dto.VertexDto;
import com.aventura.io.json.dto.WorldDto;
import com.aventura.math.transform.Transformation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.atmosphere.Atmosphere;
import com.aventura.model.atmosphere.Fog;
import com.aventura.model.atmosphere.Haze;
import com.aventura.model.atmosphere.SphericalFog;
import com.aventura.model.texture.SurfaceMap;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.BackgroundGradient;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;

/**
 * The mapper of the writer: turns a World into the DTOs (Data Transfer Objects) of the file. It is the only class of
 * the writer that knows both shapes, the one of the engine (shared objects, Color, matrices) and the one of the file
 * (indices, identifiers, text); the JSON library only sees the DTOs, the engine never sees them. One instance per file
 * written, since it builds the table of the maps as it walks the tree.
 * <ul>
 * <li>Each Element writes its <b>local</b> matrix, its vertices numbered in the order of its list, then its
 *     triangles with the index of each of their vertices, then its sub-Elements.</li>
 * <li>Each distinct Texture (compared by identity: the same object used by several triangles or Elements) gets one
 *     entry in the table of the maps, "m0", "m1"... in the order it is first met, and is referred to by it.</li>
 * <li>A value equal to its default is not written (a null component of the DTO).</li>
 * </ul>
 * An error names the Element (its path from the root) and what is wrong, for the person who reads the message.
 */
final class ModelToDto {

	/** The folder of the model file: the paths of the images are written relative to it; null if unknown */
	private final Path folder;

	/** The identifier of each Texture already met, by identity */
	private final Map<Texture, String> mapIds = new IdentityHashMap<>();

	/** The table of the maps, in the order of their identifiers */
	private final Map<String, MapDto> maps = new LinkedHashMap<>();

	/**
	 * The folder, next to the model file, where the maps without image file are written as PNG images (its name,
	 * relative to the folder of the model: "temple.maps"); null to refuse such maps
	 */
	private final String mapsFolder;

	/** The maps without image file to write as PNG images, with their path relative to the folder of the model file */
	private final Map<Texture, String> exported = new IdentityHashMap<>();

	/** The names of the PNG images already given, in lower case (two names differing only by their case are one file on Windows) */
	private final Set<String> exportedNames = new HashSet<>();

	/**
	 * @param folder the folder the model file is written to, which the paths of the images are made relative to; null
	 *               if unknown (a World with a texture is then refused)
	 */
	ModelToDto(Path folder) {
		this(folder, null);
	}

	/**
	 * @param folder     the folder the model file is written to, which the paths of the images are made relative to;
	 *                   null if unknown (a World with a texture is then refused)
	 * @param mapsFolder the name of the folder next to the model file where the maps without image file are written
	 *                   ("temple.maps"), or null to refuse them
	 */
	ModelToDto(Path folder, String mapsFolder) {
		this.folder = folder == null ? null : folder.toAbsolutePath().normalize();
		this.mapsFolder = mapsFolder;
	}

	/**
	 * @return the maps without image file met by toDto(), to write as PNG images, with their path relative to the folder
	 *         of the model file ("temple.maps/foliage.png"); empty if none
	 */
	Map<Texture, String> exportedMaps() {
		return exported;
	}

	/**
	 * @param world     the World to write
	 * @param generator the program that writes the file
	 * @return the whole file
	 * @throws ModelIOException if the World cannot be written in this format (a texture without an image file...)
	 */
	ModelFileDto toDto(World world, String generator) throws ModelIOException {
		return toDto(ModelDocument.newDocument(world), generator);
	}

	/**
	 * @param document  the document to write: its World, and its scene (the lighting, written by {@link LightingToDto},
	 *                  the cameras, renderings and shots, written by {@link SceneToDto})
	 * @param generator the program that writes the file
	 * @return the whole file
	 * @throws ModelIOException if the World or the lighting cannot be written in this format (a texture without an image
	 *                          file, a kind of light the format does not know...)
	 */
	ModelFileDto toDto(ModelDocument document, String generator) throws ModelIOException {
		World world = document.getWorld();
		List<ElementDto> elements = new ArrayList<>();
		for (Element e : world.getElements()) {
			elements.add(element(e, "'" + e.getName() + "'"));
		}
		WorldDto worldDto = new WorldDto(world.getName(),
				Color.WHITE.equals(world.getColor()) ? null : JsonColors.toText(world.getColor()),
				Color.BLACK.equals(world.getBackgroundColor()) ? null : JsonColors.toText(world.getBackgroundColor()),
				gradient(world.getBackgroundGradient()), atmosphere(world.getAtmosphere()), maps.isEmpty() ? null : maps,
				elements);
		return new ModelFileDto(Av3dFormat.SIGNATURE, Av3dFormat.VERSION.toString(), generator, worldDto,
				LightingToDto.toDto(document.getLighting(), world), SceneToDto.cameras(document),
				SceneToDto.renderings(document), SceneToDto.shots(document), SceneToDto.defaultShot(document));
	}

	/**
	 * @return the atmosphere of the World as written, null if it has none
	 * @throws ModelIOException for a kind of fog the format does not know
	 */
	private static AtmosphereDto atmosphere(Atmosphere a) throws ModelIOException {
		if (a == null) return null;
		Haze h = a.getHaze();
		HazeDto haze = h == null ? null : new HazeDto(h.isEnabled() ? null : Boolean.FALSE,
				h.getModel() == Haze.Model.EXPONENTIAL ? null : h.getModel().name(), h.getVisibility(),
				h.getStartDistance() == 0 ? null : h.getStartDistance(),
				h.getMaxFactor() == Haze.DEFAULT_MAX_FACTOR ? null : h.getMaxFactor(), JsonColors.toText(h.getColor()));
		// The switch of a branch is private in the engine: it shows only through a branch that has an enabled effect
		Boolean hazeOn = h != null && h.isEnabled() && !a.isHaze() ? Boolean.FALSE : null;

		List<FogDto> fogs = new ArrayList<>();
		boolean anyEnabledFog = false;
		for (int i = 0; i < a.getFogs().size(); i++) {
			Fog f = a.getFogs().get(i);
			if (!(f instanceof SphericalFog s)) {
				throw new ModelIOException("World, atmosphere, fog " + i + ": a fog of kind " + f.getClass().getName()
						+ " cannot be saved, the format knows the spherical fogs (SphericalFog) only");
			}
			anyEnabledFog |= f.isEnabled();
			Vector4 c = s.getCenter();
			fogs.add(new FogDto("sphere", f.isEnabled() ? null : Boolean.FALSE, f.getVisibility(),
					Fog.DEFAULT_COLOR.equals(f.getColor()) ? null : JsonColors.toText(f.getColor()),
					new float[] { c.getX(), c.getY(), c.getZ() }, s.getRadius()));
		}
		Boolean fogOn = anyEnabledFog && !a.isFog() ? Boolean.FALSE : null;
		return new AtmosphereDto(haze, hazeOn, fogs.isEmpty() ? null : fogs, fogOn);
	}

	private static BackgroundGradientDto gradient(BackgroundGradient g) {
		if (g == null) return null;
		return new BackgroundGradientDto(JsonColors.toText(g.getZenith()), JsonColors.toText(g.getHorizon()),
				JsonColors.toText(g.getNadir()));
	}

	/**
	 * @param e    an Element
	 * @param path the Element and its ancestors, for the messages ("'building1' > 'window2'")
	 */
	private ElementDto element(Element e, String path) throws ModelIOException {
		// The vertices, numbered in the order of the list of the Element. The index of a Vertex is found by identity: two
		// distinct Vertex objects at the same place stay two vertices, as in the Element.
		List<VertexDto> vertices = new ArrayList<>();
		Map<Vertex, Integer> index = new IdentityHashMap<>();
		for (Vertex v : e.getVertices()) {
			if (!index.containsKey(v)) {
				index.put(v, vertices.size());
				vertices.add(vertex(v, path));
			}
		}

		List<TriangleDto> triangles = new ArrayList<>();
		for (int i = 0; i < e.getNbTriangles(); i++) {
			triangles.add(triangle(e.getTriangle(i), index, vertices, path + ", triangle " + i));
		}

		List<ElementDto> children = new ArrayList<>();
		if (e.getSubElements() != null) {
			for (Element child : e.getSubElements()) {
				children.add(element(child, path + " > '" + child.getName() + "'"));
			}
		}

		SpecularDto specular = e.getSpecularColor() == null && e.getSpecularExp() == 0 ? null
				: new SpecularDto(JsonColors.toText(e.getSpecularColor()),
						e.getSpecularExp() == 0 ? null : e.getSpecularExp());
		ReflectionDto reflection = e.getReflectionMap() == null ? null
				: new ReflectionDto(mapId(e.getReflectionMap(), path + ", reflection map"), e.getReflectivity(),
						e.getReflectionBlur() == 0 ? null : e.getReflectionBlur());

		return new ElementDto(e.getName(), e.isClosed() ? Boolean.TRUE : null, JsonColors.toText(e.getColor()),
				specular, JsonColors.toText(e.getEmissionColor()), mapId(e.getEmissionMap(), path + ", emission map"),
				mapId(e.getSpecularMap(), path + ", specular map"), reflection, matrix(e.getLocalTransformation()),
				vertices.isEmpty() ? null : vertices, triangles.isEmpty() ? null : triangles,
				children.isEmpty() ? null : children);
	}

	private static VertexDto vertex(Vertex v, String path) throws ModelIOException {
		Vector4 p = v.getPos();
		if (p == null) throw new ModelIOException("Element " + path + ": a vertex has no position");
		Vector3 n = v.getNormal();
		return new VertexDto(new float[] { p.getX(), p.getY(), p.getZ() },
				n == null ? null : new float[] { n.getX(), n.getY(), n.getZ() }, JsonColors.toText(v.getColor()));
	}

	/**
	 * @param vertices the vertices of the Element written so far: a vertex of the triangle that is not in the list of
	 *                 its Element (a triangle built with vertices of its own) is added at the end
	 */
	private TriangleDto triangle(Triangle t, Map<Vertex, Integer> index, List<VertexDto> vertices, String where)
			throws ModelIOException {
		int[] v = new int[3];
		Vertex[] tv = { t.getV1(), t.getV2(), t.getV3() };
		for (int k = 0; k < 3; k++) {
			if (tv[k] == null) throw new ModelIOException("Element " + where + ": vertex " + (k + 1) + " is missing");
			Integer i = index.get(tv[k]);
			if (i == null) {
				i = vertices.size();
				index.put(tv[k], i);
				vertices.add(vertex(tv[k], where));
			}
			v[k] = i;
		}

		TextureDto texture = null;
		if (t.getTexture() != null || t.hasTextureCoordinates()) {
			float[][] uv = t.hasTextureCoordinates() ? new float[][] { uv(t.getTexVec1()), uv(t.getTexVec2()),
					uv(t.getTexVec3()) } : null;
			int orientation = t.getTextureOrientation();
			texture = new TextureDto(mapId(t.getTexture(), where + ", texture"), uv,
					orientation == Triangle.TEXTURE_ISOTROPIC ? null : orientation);
		}

		return new TriangleDto(v, JsonColors.toText(t.getColor()), t.isTriangleNormal() ? Boolean.TRUE : null,
				t.isRectoVerso() ? Boolean.TRUE : null, texture, JsonColors.toText(t.getEmissionColor()),
				mapId(t.getEmissionMap(), where + ", emission map"));
	}

	/**
	 * The texture coordinates of a vertex: (u, v), or (u, v, w) when w is not 1. The engine interpolates them as
	 * homogeneous coordinates (u, v, w), and reads the texture at (u / w, v / w); FanMesh gives the summit of a cone or
	 * a pyramid a tiny w, so that the texture does not shrink towards the summit. z is not used.
	 */
	private static float[] uv(Vector4 t) {
		return t.getW() == 1 ? new float[] { t.getX(), t.getY() } : new float[] { t.getX(), t.getY(), t.getW() };
	}

	/**
	 * @return the local matrix, 16 numbers row by row; null if it is exactly the identity (the default)
	 */
	private static float[] matrix(Transformation m) {
		float[] a = new float[16];
		boolean identity = true;
		for (int i = 0; i < 4; i++) {
			for (int j = 0; j < 4; j++) {
				a[4 * i + j] = m.get(i, j);
				// Exactly the identity: Matrix4.isIdentity() tolerates a small difference, which the file would lose
				identity &= a[4 * i + j] == (i == j ? 1f : 0f);
			}
		}
		return identity ? null : a;
	}

	/**
	 * @param map   a map of the World, or null
	 * @param where what refers to it, for the messages
	 * @return its identifier in the table of the maps, added on the first time; null for null
	 */
	private String mapId(Texture map, String where) throws ModelIOException {
		if (map == null) return null;
		String id = mapIds.get(map);
		if (id == null) {
			id = "m" + mapIds.size();
			maps.put(id, map(map, where));
			mapIds.put(map, id);
		}
		return id;
	}

	private MapDto map(Texture map, String where) throws ModelIOException {
		if (mapsFolder != null && !hasImageFile(map)) {
			// No image file to refer to: the texels are written as a PNG image next to the model, read back in the order
			// they are in (direction and orientations by default)
			String path = mapsFolder + "/" + exportName(map.getName());
			exported.put(map, path);
			String fileName = path.substring(path.lastIndexOf('/') + 1);
			String name = map.getName() == null || map.getName().equals(fileName) ? null : map.getName();
			return new MapDto(path, name, null, null, null,
					map.getWrapMode() == SurfaceMap.WrapMode.CLAMP ? null : map.getWrapMode().name());
		}
		Path image = image(map, where);
		String path = relativePath(image, map, where);
		// The name is written only when it is not the one the engine gives: the file name of the image
		String defaultName = image.getFileName() == null ? null : image.getFileName().toString();
		String name = map.getName() == null || map.getName().equals(defaultName) ? null : map.getName();
		return new MapDto(path, name,
				map.getDirection() == Texture.TEXTURE_DIRECTION_VERTICAL ? null : map.getDirection(),
				map.getHorizontalOrientation() == Texture.TEXTURE_ORIENTATION_NORMAL ? null
						: map.getHorizontalOrientation(),
				map.getVerticalOrientation() == Texture.TEXTURE_ORIENTATION_NORMAL ? null : map.getVerticalOrientation(),
				map.getWrapMode() == SurfaceMap.WrapMode.CLAMP ? null : map.getWrapMode().name());
	}

	/**
	 * @return true if the map was read from an image file a model can refer to: a file, or a "file:" URL
	 */
	private static boolean hasImageFile(Texture map) {
		return map.getSourceFile() != null
				|| (map.getSourceUrl() != null && "file".equals(map.getSourceUrl().getProtocol()));
	}

	/**
	 * @param mapName the name of a map, or null
	 * @return a name for its PNG image, made of its name with only letters, digits, '.', '-' and '_' (so that it is a
	 *         valid file name on every system), different from the names already given in this model ("foliage
	 *         (computed)" gives "foliage_computed.png", a second one "foliage_computed-2.png")
	 */
	private String exportName(String mapName) {
		String base = mapName == null ? "" : mapName.replaceAll("[^A-Za-z0-9._-]+", "_");
		base = base.replaceAll("^[._]+|[._]+$", ""); // no name starting or ending with a dot or a _
		if (base.toLowerCase(Locale.ROOT).endsWith(".png")) base = base.substring(0, base.length() - 4);
		if (base.length() > 60) base = base.substring(0, 60);
		if (base.isEmpty()) base = "map";
		String name = base + ".png";
		for (int i = 2; !exportedNames.add(name.toLowerCase(Locale.ROOT)); i++) {
			name = base + "-" + i + ".png";
		}
		return name;
	}

	/**
	 * @return the image file the map was read from: its file, or the file of its URL when it is a "file:" URL (a
	 *         resource of the classpath when the application runs from its classes)
	 * @throws ModelIOException if the map has no image file: created texel by texel, or read from a jar or the network
	 */
	private static Path image(Texture map, String where) throws ModelIOException {
		if (map.getSourceFile() != null) return map.getSourceFile().toPath();
		URL url = map.getSourceUrl();
		if (url != null && "file".equals(url.getProtocol())) {
			try {
				return Path.of(url.toURI());
			} catch (URISyntaxException | IllegalArgumentException e) {
				throw new ModelIOException("Element " + where + ": the URL of the map '" + map.getName()
						+ "' is not a file: " + url, e);
			}
		}
		if (url != null) {
			throw new ModelIOException("Element " + where + ": the map '" + map.getName() + "' was read from " + url
					+ ", which is not a file a model can refer to (a jar or the network); save it as an image file, or"
					+ " save the model with the option that writes such maps next to it (SaveOptions.writeComputedMaps())");
		}
		throw new ModelIOException("Element " + where + ": the map '" + map.getName()
				+ "' was created texel by texel, not read from an image file: it cannot be saved, unless with the option"
				+ " that writes such maps next to the model (SaveOptions.writeComputedMaps())");
	}

	/**
	 * @return the path of the image relative to the folder of the model file, with "/" separators
	 * @throws ModelIOException if the folder is unknown, or if there is no relative path (another drive on Windows):
	 *                          nothing is written with a path that would not read back once the model has moved
	 */
	private String relativePath(Path image, Texture map, String where) throws ModelIOException {
		if (folder == null) {
			throw new ModelIOException("Element " + where + ": the map '" + map.getName()
					+ "' cannot be referred to, the folder of the model file is unknown");
		}
		Path absolute = image.toAbsolutePath().normalize();
		Path path;
		try {
			path = folder.relativize(absolute);
		} catch (IllegalArgumentException e) {
			// Another root (C: and D: on Windows): no relative path exists
			throw new ModelIOException("Element " + where + ": the image of the map '" + map.getName() + "' (" + absolute
					+ ") cannot be referred to relative to the folder of the model file (" + folder
					+ "): save the model on the same drive as its images", e);
		}
		return path.toString().replace('\\', '/');
	}
}
