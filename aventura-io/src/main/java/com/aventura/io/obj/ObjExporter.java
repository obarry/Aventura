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
import java.math.BigDecimal;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.aventura.io.UpAxis;
import com.aventura.io.ModelIOException;
import com.aventura.math.transform.Transformation;
import com.aventura.math.vector.Vector4;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;

/**
 * Builds the text of an OBJ file and of its material library from a World: the work of {@link ObjModelWriter}, apart
 * from the files themselves. Everything that can be refused is refused here, before a file is touched.
 * <p>
 * OBJ has no hierarchy and no transformation, so each Element that has triangles becomes an object ({@code o}) whose
 * vertices are written where the Element puts them in the World: its accumulated transformation is applied, to the
 * positions and (inverse transposed) to the normals.
 */
final class ObjExporter {

	private final UpAxis up;
	private final World world;
	private final Path folder;
	private final String base;
	private final boolean writeComputedMaps;

	private final StringBuilder obj = new StringBuilder();
	private final StringBuilder mtl = new StringBuilder();

	/** The images that have to be written next to the model: the texture, and the path (relative to the model) to give it */
	private final Map<Texture, String> exportedMaps = new IdentityHashMap<>();
	private final Map<Texture, String> texturePaths = new IdentityHashMap<>();
	private final Set<String> exportedNames = new HashSet<>();

	private final Map<String, String> materialNames = new LinkedHashMap<>();
	private final Set<String> usedMaterialNames = new HashSet<>();

	private int vertexOffset, uvOffset, normalOffset;

	/**
	 * @param up                the up axis of the file
	 * @param world             the World to write
	 * @param folder            the folder of the model: the paths of the images are relative to it
	 * @param base              the name of the model without its extension: the maps written next to it go in
	 *                          {@code base.maps/}
	 * @param writeComputedMaps true to write the textures that have no image file as PNG images
	 */
	ObjExporter(UpAxis up, World world, Path folder, String base, boolean writeComputedMaps) {
		this.up = up;
		this.world = world;
		this.folder = folder.toAbsolutePath().normalize();
		this.base = base;
		this.writeComputedMaps = writeComputedMaps;
	}

	String obj() {
		return obj.toString();
	}

	String mtl() {
		return mtl.toString();
	}

	Map<Texture, String> exportedMaps() {
		return exportedMaps;
	}

	void build(String generator) throws ModelIOException {
		obj.append("# ").append(generator).append(" - Wavefront OBJ, ").append(up == UpAxis.Y_UP ? "Y up" : "Z up")
				.append('\n');
		obj.append("mtllib ").append(base).append(ObjFormat.MATERIAL_EXTENSION).append('\n');
		mtl.append("# ").append(generator).append(" - materials of ").append(base).append(ObjFormat.EXTENSION).append('\n');
		Color color = world.getColor() != null ? world.getColor() : Color.WHITE;
		for (Element e : world.getElements()) {
			element(e, color, null, "'" + e.getName() + "'");
		}
		if (materialNames.isEmpty()) {
			throw new ModelIOException("The World has no triangle: there is nothing to write in an OBJ file");
		}
	}

	private void element(Element e, Color inheritedColor, Color inheritedEmission, String path) throws ModelIOException {
		Color color = e.getColor() != null ? e.getColor() : inheritedColor;
		Color emission = e.getEmissionColor() != null ? e.getEmissionColor() : inheritedEmission;
		if (e.getNbTriangles() > 0) object(e, color, emission, path);
		if (e.getSubElements() != null) {
			for (Element child : e.getSubElements()) {
				element(child, color, emission, path + " > '" + child.getName() + "'");
			}
		}
	}

	// ---------- one object ----------

	private void object(Element e, Color color, Color emission, String path) throws ModelIOException {
		Transformation full = e.getTransformation();
		float[][] normalMatrix = new float[3][3];
		boolean mirror = normalMatrix(full, normalMatrix);

		// The triangles by material, in the order each material is first met
		Map<String, List<Triangle>> groups = new LinkedHashMap<>();
		for (int i = 0; i < e.getNbTriangles(); i++) {
			Triangle t = e.getTriangle(i);
			String where = path + ", triangle " + i;
			if (t.getV1() == null || t.getV2() == null || t.getV3() == null) {
				throw new ModelIOException("Element " + where + ": a vertex is missing");
			}
			groups.computeIfAbsent(material(e, t, color, emission, where), k -> new ArrayList<>()).add(t);
		}

		Map<Vertex, Integer> vertexIndex = new IdentityHashMap<>();
		Map<Object, Integer> normalIndex = new IdentityHashMap<>(); // by Vertex (smooth) or by Triangle (flat)
		Map<String, Integer> uvIndex = new HashMap<>();
		StringBuilder vs = new StringBuilder(), vts = new StringBuilder(), vns = new StringBuilder(), faces = new StringBuilder();

		for (Map.Entry<String, List<Triangle>> group : groups.entrySet()) {
			faces.append("usemtl ").append(group.getKey()).append('\n');
			for (Triangle t : group.getValue()) {
				// A mirror (a negative determinant) turns the faces inside out: the order of the corners is reversed
				// so that they stay counter-clockwise
				Vertex[] v = mirror ? new Vertex[] { t.getV1(), t.getV3(), t.getV2() }
						: new Vertex[] { t.getV1(), t.getV2(), t.getV3() };
				Vector4[] uv = null;
				if (t.hasTextureCoordinates() && t.getTexture() != null) {
					uv = mirror ? new Vector4[] { t.getTexVec1(), t.getTexVec3(), t.getTexVec2() }
							: new Vector4[] { t.getTexVec1(), t.getTexVec2(), t.getTexVec3() };
				}

				float[][] p = new float[3][];
				for (int k = 0; k < 3; k++) p[k] = position(full, v[k]);

				// The face normal, in the axes of the file, for the triangles shaded flat
				float[] face = faceNormal(p);
				boolean flat = t.isTriangleNormal();

				faces.append('f');
				for (int k = 0; k < 3; k++) {
					Integer vi = vertexIndex.get(v[k]);
					if (vi == null) {
						vi = vertexIndex.size() + 1;
						vertexIndex.put(v[k], vi);
						vs.append("v ").append(fmt(p[k][0])).append(' ').append(fmt(p[k][1])).append(' ').append(fmt(p[k][2]))
								.append('\n');
					}

					String vt = "";
					if (uv != null) {
						String key = fmt(uv[k].getX()) + " " + fmt(1 - uv[k].getY());
						Integer ti = uvIndex.get(key);
						if (ti == null) {
							ti = uvIndex.size() + 1;
							uvIndex.put(key, ti);
							vts.append("vt ").append(key).append('\n');
						}
						vt = Integer.toString(uvOffset + ti);
					}

					String vn = "";
					Object normalKey = flat || v[k].getNormal() == null ? t : v[k];
					float[] n = normalKey == t ? face : transformNormal(normalMatrix, v[k]);
					if (n != null) {
						Integer ni = normalIndex.get(normalKey);
						if (ni == null) {
							ni = normalIndex.size() + 1;
							normalIndex.put(normalKey, ni);
							vns.append("vn ").append(fmt(n[0])).append(' ').append(fmt(n[1])).append(' ').append(fmt(n[2]))
									.append('\n');
						}
						vn = Integer.toString(normalOffset + ni);
					}

					faces.append(' ').append(vertexOffset + vi);
					if (!vt.isEmpty() || !vn.isEmpty()) faces.append('/').append(vt);
					if (!vn.isEmpty()) faces.append('/').append(vn);
				}
				faces.append('\n');
			}
		}

		obj.append("o ").append(name(e)).append('\n').append(vs).append(vts).append(vns).append(faces);
		vertexOffset += vertexIndex.size();
		uvOffset += uvIndex.size();
		normalOffset += normalIndex.size();
	}

	private static String name(Element e) {
		String name = e.getName() == null ? "" : e.getName().trim().replaceAll("\\s+", "_");
		return name.isEmpty() ? "element" : name;
	}

	/** The position of a vertex in the World, in the axes of the file */
	private float[] position(Transformation full, Vertex v) {
		Vector4 w = full.times(v.getPos());
		return up.fromAventura(w.getX(), w.getY(), w.getZ());
	}

	/** The unit normal of the triangle abc (counter-clockwise), or null if it has no area */
	private static float[] faceNormal(float[][] p) {
		float ux = p[1][0] - p[0][0], uy = p[1][1] - p[0][1], uz = p[1][2] - p[0][2];
		float vx = p[2][0] - p[0][0], vy = p[2][1] - p[0][1], vz = p[2][2] - p[0][2];
		float x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
		return unit(x, y, z);
	}

	private static float[] unit(float x, float y, float z) {
		double length = Math.sqrt((double) x * x + (double) y * y + (double) z * z);
		if (length < 1e-20 || Double.isNaN(length)) return null;
		return new float[] { (float) (x / length), (float) (y / length), (float) (z / length) };
	}

	private float[] transformNormal(float[][] m, Vertex v) {
		com.aventura.math.vector.Vector3 n = v.getNormal();
		float x = m[0][0] * n.getX() + m[0][1] * n.getY() + m[0][2] * n.getZ();
		float y = m[1][0] * n.getX() + m[1][1] * n.getY() + m[1][2] * n.getZ();
		float z = m[2][0] * n.getX() + m[2][1] * n.getY() + m[2][2] * n.getZ();
		float[] u = unit(x, y, z);
		return u == null ? null : up.fromAventura(u[0], u[1], u[2]);
	}

	/**
	 * Fills {@code out} with the matrix that carries the normals along with the Transformation: the inverse transpose of
	 * its upper 3 x 3 part, which is the matrix of its cofactors divided by the determinant (the division matters
	 * only by its sign here, the normals are normalized).
	 *
	 * @return true if the Transformation is a mirror (a negative determinant)
	 */
	private static boolean normalMatrix(Transformation t, float[][] out) {
		double a = t.get(0, 0), b = t.get(0, 1), c = t.get(0, 2);
		double d = t.get(1, 0), e = t.get(1, 1), f = t.get(1, 2);
		double g = t.get(2, 0), h = t.get(2, 1), i = t.get(2, 2);
		double[][] cof = { { e * i - f * h, f * g - d * i, d * h - e * g }, { c * h - b * i, a * i - c * g, b * g - a * h },
				{ b * f - c * e, c * d - a * f, a * e - b * d } };
		double det = a * cof[0][0] + b * cof[0][1] + c * cof[0][2];
		double s = det < 0 ? -1 : 1;
		for (int r = 0; r < 3; r++) {
			for (int k = 0; k < 3; k++) out[r][k] = (float) (s * cof[r][k]);
		}
		return det < 0;
	}

	// ---------- materials ----------

	/**
	 * The name of the material of a triangle, defined in the library the first time it is met: its color (the one of the
	 * triangle, else the one it inherits), the image if it has texture coordinates, the specular color and exponent of its
	 * Element, its emission.
	 */
	private String material(Element e, Triangle t, Color color, Color emission, String where) throws ModelIOException {
		Color kd = t.getColor() != null ? t.getColor() : color;
		Color ke = t.getEmissionColor() != null ? t.getEmissionColor() : emission;
		Color ks = e.getSpecularColor();
		float ns = e.getSpecularExp();
		Texture texture = t.hasTextureCoordinates() ? t.getTexture() : null;
		String image = texture == null ? null : texturePath(texture, where);

		String key = image + "|" + rgb(kd) + "|" + rgb(ks) + "|" + ns + "|" + rgb(ke);
		String name = materialNames.get(key);
		if (name != null) return name;

		String wanted = image != null ? "tex_" + safe(fileName(image)) : "color_" + hex(kd);
		name = wanted;
		for (int n = 2; !usedMaterialNames.add(name); n++) name = wanted + "_" + n;
		materialNames.put(key, name);

		mtl.append("\nnewmtl ").append(name).append('\n');
		mtl.append("Kd ").append(components(kd)).append('\n');
		if (ks != null) {
			mtl.append("Ks ").append(components(ks)).append('\n');
			if (ns > 0) mtl.append("Ns ").append(fmt(ns)).append('\n');
		}
		if (ke != null && !Color.BLACK.equals(ke)) mtl.append("Ke ").append(components(ke)).append('\n');
		if (image != null) mtl.append("map_Kd ").append(image).append('\n');
		mtl.append("illum ").append(ks != null ? 2 : 1).append('\n');
		return name;
	}

	private static String rgb(Color c) {
		return c == null ? "-" : Integer.toHexString(c.getRGB());
	}

	private static String hex(Color c) {
		return String.format(Locale.ROOT, "%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
	}

	private static String components(Color c) {
		return fmt(c.getRed() / 255f) + " " + fmt(c.getGreen() / 255f) + " " + fmt(c.getBlue() / 255f);
	}

	private static String fileName(String path) {
		String name = path.substring(path.lastIndexOf('/') + 1);
		int dot = name.lastIndexOf('.');
		return dot > 0 ? name.substring(0, dot) : name;
	}

	private static String safe(String s) {
		String r = s.replaceAll("[^A-Za-z0-9._-]+", "_");
		return r.isEmpty() ? "map" : r;
	}

	// ---------- images ----------

	/**
	 * The path of the image of a texture, relative to the model (and to its library, which is next to it). An image the
	 * format cannot say as it is - a texture read with another direction or orientation than the default, or one with no
	 * image file - is written as a PNG in {@code base.maps/}, with its texels as they are in memory.
	 */
	private String texturePath(Texture texture, String where) throws ModelIOException {
		String known = texturePaths.get(texture);
		if (known != null) return known;

		boolean file = texture.getSourceFile() != null
				|| (texture.getSourceUrl() != null && "file".equals(texture.getSourceUrl().getProtocol()));
		boolean asRead = texture.getDirection() == Texture.TEXTURE_DIRECTION_VERTICAL
				&& texture.getHorizontalOrientation() == Texture.TEXTURE_ORIENTATION_NORMAL
				&& texture.getVerticalOrientation() == Texture.TEXTURE_ORIENTATION_NORMAL;

		String path;
		if (file && asRead) {
			path = relativePath(imageFile(texture, where), texture, where);
		} else if (file || writeComputedMaps) {
			path = base + ".maps/" + exportName(texture.getName());
			exportedMaps.put(texture, path);
		} else {
			URL url = texture.getSourceUrl();
			throw new ModelIOException("Element " + where + ": the texture '" + texture.getName() + "' "
					+ (url != null ? "was read from " + url + ", which is not a file a model can refer to"
							: "was created texel by texel, not read from an image file")
					+ ": it cannot be saved, unless with the option that writes such images next to the model"
					+ " (SaveOptions.writeComputedMaps())");
		}
		texturePaths.put(texture, path);
		return path;
	}

	private static Path imageFile(Texture texture, String where) throws ModelIOException {
		if (texture.getSourceFile() != null) return texture.getSourceFile().toPath();
		try {
			return Path.of(texture.getSourceUrl().toURI());
		} catch (URISyntaxException | IllegalArgumentException e) {
			throw new ModelIOException("Element " + where + ": the URL of the texture '" + texture.getName()
					+ "' is not a file: " + texture.getSourceUrl(), e);
		}
	}

	private String relativePath(Path image, Texture texture, String where) throws ModelIOException {
		Path absolute = image.toAbsolutePath().normalize();
		try {
			return folder.relativize(absolute).toString().replace('\\', '/');
		} catch (IllegalArgumentException e) {
			// Another root (C: and D: on Windows): no relative path exists
			throw new ModelIOException("Element " + where + ": the image of the texture '" + texture.getName() + "' ("
					+ absolute + ") cannot be referred to relative to the folder of the model file (" + folder
					+ "): save the model on the same drive as its images", e);
		}
	}

	private String exportName(String textureName) {
		String name = textureName == null ? "" : textureName.replaceAll("[^A-Za-z0-9._-]+", "_");
		name = name.replaceAll("^[._]+|[._]+$", "");
		if (name.toLowerCase(Locale.ROOT).endsWith(".png")) name = name.substring(0, name.length() - 4);
		if (name.length() > 60) name = name.substring(0, 60);
		if (name.isEmpty()) name = "map";
		String candidate = name + ".png";
		for (int i = 2; !exportedNames.add(candidate.toLowerCase(Locale.ROOT)); i++) candidate = name + "-" + i + ".png";
		return candidate;
	}

	// ---------- numbers ----------

	/** A float as the shortest text that reads back as the same float, without an exponent (OBJ readers differ on it) */
	static String fmt(float f) {
		if (f == 0) return "0"; // also -0
		String s = Float.toString(f);
		if (s.indexOf('E') >= 0) return new BigDecimal(s).stripTrailingZeros().toPlainString();
		if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
		return s;
	}
}
