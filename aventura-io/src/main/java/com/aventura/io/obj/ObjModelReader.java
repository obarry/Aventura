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
import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;

import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.io.ModelReader;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.texture.SurfaceMap;
import com.aventura.model.texture.Texture;
import com.aventura.model.texture.TextureLoadException;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;

/**
 * Reads a Wavefront OBJ file (and the material library {@code .mtl} it names) into a World.
 * <pre>
 * ModelDocument document = new ObjModelReader().read(Path.of("chair.obj"));
 * World world = document.getWorld();
 * </pre>
 * <h2>What is read</h2>
 * <ul>
 * <li>the geometry: {@code v} (with the colors some exporters add after the position), {@code vn}, {@code vt} and
 * {@code f}, with the three forms of a face corner ({@code v}, {@code v/vt}, {@code v//vn}, {@code v/vt/vn}) and
 * negative indices; a face of more than three vertices is cut into triangles (ear clipping, so that a face that is not
 * convex is right too);</li>
 * <li>the objects and groups ({@code o}, {@code g}): each is an {@link Element}, a child of the World, named after
 * it. OBJ has no hierarchy and no transformation: the vertices are where the file puts them;</li>
 * <li>the materials ({@code mtllib}, {@code usemtl}): the diffuse color {@code Kd} and image {@code map_Kd} of each
 * face, the specular color {@code Ks} and exponent {@code Ns} (one per object: the first material that has them), the
 * emission {@code Ke}.</li>
 * </ul>
 * <h2>How it is shown</h2>
 * A face that has normals at its three corners is shaded with them; a face without is flat (the engine has no
 * smoothing groups: {@code s} is ignored). So is a face whose corners all refer to the same normal and that points
 * the way the face does (a model exported flat shaded): it is flat, and its corners share the Vertex of their position,
 * where a normal per corner would need four times as many Vertices. The Elements are open and their faces are visible
 * from both sides, since an OBJ file does not say whether a mesh is closed, unless the triangles of an object form a
 * closed surface (every edge shared by two triangles, seen from the outside, with a positive volume): it is then a
 * closed Element, whose faces turned away are not drawn (nor cast shadows). The images are repeated beyond 0 and 1, as OBJ and MTL
 * viewers do; the origin of the texture coordinates is the bottom left corner of the image (the engine's is the top
 * left one, the reader turns them).
 * <h2>What is not</h2>
 * Lines, points, curves and surfaces ({@code l}, {@code p}, {@code curv}, {@code surf}...), transparency, the bump,
 * reflection and other maps, the illumination models. What a file holds that is left out is told in the
 * {@link ModelDocument#getWarnings() warnings} of the document, with its number; a file that cannot be read at all
 * (an index that does not exist, a number that is not one) is refused with a {@link ModelIOException} that names the
 * line.
 * <p>
 * The texture or the library that is missing is a warning, not an error: models found on the web often come without
 * their images, and their geometry is still worth opening. A file compressed with gzip is recognized by its first
 * bytes.
 *
 * @since 3.7
 */
public class ObjModelReader implements ModelReader {

	private final ObjUpAxis upAxis;

	/**
	 * A reader for the files whose up direction is Y, the usual convention.
	 */
	public ObjModelReader() {
		this(ObjUpAxis.Y_UP);
	}

	/**
	 * @param upAxis the up direction of the files this reader reads
	 * @throws NullPointerException if it is null
	 */
	public ObjModelReader(ObjUpAxis upAxis) {
		this.upAxis = Objects.requireNonNull(upAxis, "The up axis cannot be null");
	}

	@Override
	public ModelDocument read(Path file) throws IOException {
		Path path = file.toAbsolutePath().normalize();
		try (InputStream in = Files.newInputStream(path)) {
			return new Parser(path.getFileName().toString(), path.getParent(), path).parse(in);
		}
	}

	@Override
	public ModelDocument read(InputStream in, Path folder) throws IOException {
		return new Parser("OBJ", folder == null ? null : folder.toAbsolutePath().normalize(), null).parse(in);
	}

	/** A growable array of floats, for the thousands of numbers of a file */
	private static final class FloatList {
		private float[] data = new float[96];
		private int size;

		void add(float f) {
			if (size == data.length) data = Arrays.copyOf(data, size * 2);
			data[size++] = f;
		}

		float get(int i) {
			return data[i];
		}

		int size() {
			return size;
		}
	}

	/**
	 * One corner of a face: its Vertex, its position (index in the file), its texture coordinates (index of the pair, or
	 * -1), whether the Vertex has a normal of the file, and whether the face is flat because its corners share one normal
	 */
	private record Corner(Vertex vertex, int position, int uv, boolean normal, boolean flatNormal) {
	}

	/** A growable array of ints */
	private static final class IntList {
		private int[] data = new int[96];
		private int size;

		void add(int i) {
			if (size == data.length) data = Arrays.copyOf(data, size * 2);
			data[size++] = i;
		}

		int get(int i) {
			return data[i];
		}

		int size() {
			return size;
		}
	}

	/** The state of one read */
	private final class Parser {

		private final String name;
		private final Path folder, source;
		private final List<String> warnings = new ArrayList<>();
		private final Set<String> warned = new HashSet<>();
		private final Map<String, Integer> ignored = new TreeMap<>();

		private final FloatList positions = new FloatList(), normals = new FloatList(), uvs = new FloatList();
		private final Map<Integer, Color> vertexColors = new HashMap<>();
		private final Map<String, ObjMaterial> materials = new HashMap<>();
		private final Map<Path, Texture> textures = new HashMap<>();

		private final World world;
		private Element element;
		private String pendingName;
		private Map<Long, Vertex> vertexCache;
		private IntList cornerPositions = new IntList(); // the position (index in the file) of the corners of the triangles of the Element
		private int nbClosed;
		private ObjMaterial material;
		private ObjMaterial specularFrom;

		private int lineNumber, nbFaces, nbDegenerate;
		private boolean smoothingGroups, flatFaces;

		Parser(String name, Path folder, Path source) {
			this.name = name;
			this.folder = folder;
			this.source = source;
			this.world = new World(source == null ? "obj" : ObjFormat.baseName(name));
		}

		ModelDocument parse(InputStream raw) throws IOException {
			BufferedInputStream buffered = new BufferedInputStream(raw);
			buffered.mark(2);
			int first = buffered.read(), second = buffered.read();
			buffered.reset();
			InputStream in = first == 0x1F && second == 0x8B ? new GZIPInputStream(buffered) : buffered;

			try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
				String line;
				while ((line = reader.readLine()) != null) {
					lineNumber++;
					if (lineNumber == 1 && line.startsWith("\uFEFF")) line = line.substring(1);
					// A line ending with a backslash goes on on the next one
					StringBuilder statement = new StringBuilder(line);
					while (endsWithBackslash(statement)) {
						statement.setLength(statement.toString().stripTrailing().length() - 1);
						String next = reader.readLine();
						if (next == null) break;
						lineNumber++;
						statement.append(' ').append(next);
					}
					statement(statement.toString());
				}
			}

			finishElement();
			if (world.getElements().isEmpty()) {
				throw new ModelIOException(name + ": no face found, not a model (an OBJ file has lines starting with 'v' and 'f')");
			}
			ignored.forEach((key, count) -> warnings.add(count + " '" + key + "' statement" + (count > 1 ? "s" : "")
					+ " ignored (the engine draws triangles only)"));
			if (smoothingGroups && flatFaces) {
				warnings.add("smoothing groups ('s') are not used: the faces without normals are shaded flat");
			}
			if (nbDegenerate > 0) {
				warnings.add(nbDegenerate + " triangle" + (nbDegenerate > 1 ? "s" : "") + " without area left out");
			}
			return new ModelDocument(world, source, ObjFormat.VERSION, null, warnings);
		}

		private boolean endsWithBackslash(StringBuilder s) {
			int end = s.length();
			while (end > 0 && Character.isWhitespace(s.charAt(end - 1))) end--;
			return end > 0 && s.charAt(end - 1) == '\\';
		}

		private ModelIOException fail(String message) {
			return new ModelIOException(name + ": line " + lineNumber + ": " + message);
		}

		private void warnOnce(String message) {
			if (warned.add(message)) warnings.add(name + ": line " + lineNumber + ": " + message);
		}

		private void statement(String text) throws IOException {
			int hash = text.indexOf('#');
			if (hash >= 0) text = text.substring(0, hash);
			text = text.trim();
			if (text.isEmpty()) return;
			String[] t = tokens(text);
			switch (t[0]) {
			case "v":
				vertex(t);
				break;
			case "vn":
				numbers(t, 3, normals);
				break;
			case "vt":
				texCoord(t);
				break;
			case "f":
				face(t);
				break;
			case "o":
			case "g":
				pendingName = text.substring(t[0].length()).trim();
				if (pendingName.isEmpty()) pendingName = null;
				finishElement();
				element = null;
				break;
			case "usemtl":
				useMaterial(text.substring(t[0].length()).trim());
				break;
			case "mtllib":
				materialLibrary(text.substring(t[0].length()).trim());
				break;
			case "s":
				smoothingGroups = true;
				break;
			default:
				ignored.merge(t[0], 1, Integer::sum);
				break;
			}
		}

		private float parse(String s) throws ModelIOException {
			try {
				float f = Float.parseFloat(s);
				if (Float.isNaN(f) || Float.isInfinite(f)) throw new NumberFormatException(s);
				return f;
			} catch (NumberFormatException e) {
				throw fail("'" + s + "' is not a number");
			}
		}

		/** Adds the {@code count} numbers that follow the keyword; more are tolerated (a weight), fewer are refused */
		private void numbers(String[] t, int count, FloatList into) throws ModelIOException {
			if (t.length - 1 < count) throw fail("'" + t[0] + "' needs " + count + " numbers");
			for (int i = 1; i <= count; i++) into.add(parse(t[i]));
		}

		private void vertex(String[] t) throws ModelIOException {
			numbers(t, 3, positions);
			// "v x y z r g b": the colors some exporters (MeshLab, Blender with an option) write after the position
			if (t.length >= 7) {
				float r = clamp(parse(t[4])), g = clamp(parse(t[5])), b = clamp(parse(t[6]));
				vertexColors.put(positions.size() / 3 - 1, new Color(r, g, b));
			}
		}

		private void texCoord(String[] t) throws ModelIOException {
			if (t.length < 2) throw fail("'vt' needs at least one number");
			uvs.add(parse(t[1]));
			uvs.add(t.length > 2 ? parse(t[2]) : 0f);
		}

		private float clamp(float v) {
			return Math.max(0f, Math.min(1f, v));
		}

		// ---------- faces ----------

		private void face(String[] t) throws ModelIOException {
			int n = t.length - 1;
			if (n < 3) throw fail("a face needs at least 3 vertices");
			Element e = currentElement();

			// The indices of the corners first: whether the face is flat depends on all of them
			int[] pi = new int[n], ti = new int[n], ni = new int[n];
			for (int i = 0; i < n; i++) {
				indices(t[i + 1], i, pi, ti, ni);
			}
			boolean flatNormal = isFlat(pi, ni, n);

			Corner[] corners = new Corner[n];
			float[] xyz = new float[3 * n];
			for (int i = 0; i < n; i++) {
				corners[i] = corner(e, pi[i], ti[i], flatNormal ? -1 : ni[i], flatNormal);
				Vector4 p = corners[i].vertex().getPos();
				xyz[3 * i] = p.getX();
				xyz[3 * i + 1] = p.getY();
				xyz[3 * i + 2] = p.getZ();
			}
			int[] cut = Triangulator.triangulate(xyz, n);
			for (int i = 0; i < cut.length; i += 3) {
				triangle(e, corners[cut[i]], corners[cut[i + 1]], corners[cut[i + 2]]);
			}
			nbFaces++;
		}

		/**
		 * True if every corner of the face refers to the same normal, and that normal looks out of the face (the side its
		 * corners turn counter-clockwise): the face is flat, its normal is the one of its triangles. A model exported
		 * "flat shaded" (Blender, "Shade Flat") gives one normal to each face; it would otherwise cost a Vertex per
		 * corner, since a Vertex has one normal.
		 */
		private boolean isFlat(int[] pi, int[] ni, int n) {
			if (ni[0] < 0) return false;
			for (int i = 1; i < n; i++) {
				if (ni[i] != ni[0]) return false;
			}
			// The normal of the file against the one of the corners (Newell: right for a polygon that is not a triangle)
			double nx = 0, ny = 0, nz = 0;
			for (int i = 0; i < n; i++) {
				int a = 3 * pi[i], b = 3 * pi[(i + 1) % n];
				double ax = positions.get(a), ay = positions.get(a + 1), az = positions.get(a + 2);
				double bx = positions.get(b), by = positions.get(b + 1), bz = positions.get(b + 2);
				nx += (ay - by) * (az + bz);
				ny += (az - bz) * (ax + bx);
				nz += (ax - bx) * (ay + by);
			}
			double dot = nx * normals.get(3 * ni[0]) + ny * normals.get(3 * ni[0] + 1) + nz * normals.get(3 * ni[0] + 2);
			return dot > 0;
		}

		private Element currentElement() {
			if (element == null) {
				element = new Element();
				// The name as the file gives it, not the one the constructor numbers
				element.setName(pendingName != null ? pendingName : world.getName());
				world.addElement(element);
				vertexCache = new HashMap<>();
				specularFrom = null;
			}
			return element;
		}

		/** The index (0 based) a face corner number refers to; negative ones count back from the last one defined */
		private int index(String s, int defined, String what) throws ModelIOException {
			int i;
			try {
				i = Integer.parseInt(s);
			} catch (NumberFormatException e) {
				throw fail("'" + s + "' is not a " + what + " index");
			}
			int resolved = i < 0 ? defined + i : i - 1;
			if (i == 0 || resolved < 0 || resolved >= defined) {
				throw fail("the " + what + " index " + i + " does not exist (" + defined + " defined before this line)");
			}
			return resolved;
		}

		/** Reads one face corner ("v", "v/vt", "v//vn" or "v/vt/vn") into the indices (0 based, -1 for none) of corner i */
		private void indices(String token, int i, int[] pi, int[] ti, int[] ni) throws ModelIOException {
			int first = token.indexOf('/');
			String vertex = first < 0 ? token : token.substring(0, first);
			String texture = null, normal = null;
			if (first >= 0) {
				int second = token.indexOf('/', first + 1);
				texture = second < 0 ? token.substring(first + 1) : token.substring(first + 1, second);
				if (second >= 0) {
					normal = token.substring(second + 1);
					if (normal.indexOf('/') >= 0) throw fail("'" + token + "' is not a face vertex (v, v/vt, v//vn or v/vt/vn)");
				}
			}
			if (vertex.isEmpty()) throw fail("'" + token + "' is not a face vertex (v, v/vt, v//vn or v/vt/vn)");
			pi[i] = index(vertex, positions.size() / 3, "vertex");
			ti[i] = texture != null && !texture.isEmpty() ? index(texture, uvs.size() / 2, "texture coordinate") : -1;
			ni[i] = normal != null && !normal.isEmpty() ? index(normal, normals.size() / 3, "normal") : -1;
			// A normal of zero length says nothing
			if (ni[i] >= 0 && normals.get(3 * ni[i]) == 0 && normals.get(3 * ni[i] + 1) == 0 && normals.get(3 * ni[i] + 2) == 0) ni[i] = -1;
		}

		/** The corner of a face at position pi (with the normal ni, -1 for none) in the Element, its Vertex created if new */
		private Corner corner(Element e, int pi, int ti, int ni, boolean flatNormal) {
			// One Vertex per position and normal in an Element, shared by the faces that use them. The corners of flat
			// faces have no normal: they share the Vertex of their position.
			long key = ((long) pi << 32) | (ni + 1);
			Vertex v = vertexCache.get(key);
			if (v == null) {
				float[] p = upAxis.toAventura(positions.get(3 * pi), positions.get(3 * pi + 1), positions.get(3 * pi + 2));
				v = new Vertex(new Vector4(p[0], p[1], p[2], 1));
				if (ni >= 0) {
					float[] n = upAxis.toAventura(normals.get(3 * ni), normals.get(3 * ni + 1), normals.get(3 * ni + 2));
					Vector3 normal = new Vector3(n[0], n[1], n[2]);
					normal.normalize();
					v.setNormal(normal);
				}
				Color c = vertexColors.get(pi);
				if (c != null) v.setColor(c);
				e.addVertex(v);
				vertexCache.put(key, v);
			}
			return new Corner(v, pi, ti, ni >= 0, flatNormal);
		}

		private void triangle(Element e, Corner a, Corner b, Corner c) {
			Vector4 p1 = a.vertex().getPos(), p2 = b.vertex().getPos(), p3 = c.vertex().getPos();
			float ux = p2.getX() - p1.getX(), uy = p2.getY() - p1.getY(), uz = p2.getZ() - p1.getZ();
			float vx = p3.getX() - p1.getX(), vy = p3.getY() - p1.getY(), vz = p3.getZ() - p1.getZ();
			float cx = uy * vz - uz * vy, cy = uz * vx - ux * vz, cz = ux * vy - uy * vx;
			if (cx * cx + cy * cy + cz * cz < 1e-30f) {
				nbDegenerate++;
				return;
			}

			Triangle t = new Triangle(a.vertex(), b.vertex(), c.vertex());
			t.setRectoVerso(true); // an OBJ file does not say whether a mesh is closed: both sides are shown, until finishElement() knows
			cornerPositions.add(a.position());
			cornerPositions.add(b.position());
			cornerPositions.add(c.position());

			Texture texture = material == null ? null : texture(material);
			boolean coordinates = a.uv() >= 0 && b.uv() >= 0 && c.uv() >= 0;
			if (texture != null && coordinates) {
				t.setTexture(texture, uv(a), uv(b), uv(c));
			} else if (material != null && material.diffuse != null) {
				t.setColor(material.diffuse);
			}
			if (material != null) {
				if (material.emission != null && !Color.BLACK.equals(material.emission)) t.setEmissionColor(material.emission);
				applySpecular(e, material);
			}

			// Shaded with the normals of the file if the three corners have one, else flat
			if (!(a.normal() && b.normal() && c.normal())) {
				t.setTriangleNormal(true);
				t.calculateNormal();
				if (!a.flatNormal()) flatFaces = true; // a face with a normal of its own is not a lack of normals
			}
			e.addTriangle(t);
		}

		/**
		 * The end of an object: if its triangles form a closed surface seen from the outside (every edge shared by two
		 * triangles that go through it in opposite directions, and a positive volume), it is a closed Element, whose faces
		 * turned away are not drawn nor cast shadows: half of its triangles less to draw. Any other object stays open, and
		 * its faces are seen from both sides.
		 */
		private void finishElement() {
			IntList corners = cornerPositions;
			cornerPositions = new IntList();
			if (element == null || corners.size() == 0) return;
			Element e = element;
			if (!isClosedSurface(corners) || !(volume(e) > 0)) return;
			e.setClosing(true);
			for (Triangle t : e.getTriangles()) {
				t.setRectoVerso(false);
			}
			nbClosed++;
		}

		/** True if every edge of the triangles (positions of their corners) is used by two of them, in opposite directions */
		private boolean isClosedSurface(IntList corners) {
			int n = corners.size();
			long[] edges = new long[n];
			for (int i = 0; i < n; i += 3) {
				for (int k = 0; k < 3; k++) {
					long a = corners.get(i + k), b = corners.get(i + (k + 1) % 3);
					if (a == b) return false;
					// The edge, then its direction in the lowest bit: the two sides of an edge are then neighbors once sorted
					edges[i + k] = (Math.min(a, b) << 33) | (Math.max(a, b) << 1) | (a < b ? 0 : 1);
				}
			}
			Arrays.parallelSort(edges);
			for (int i = 0; i < n; i += 2) {
				if (i + 1 >= n || (edges[i] & 1) != 0 || edges[i + 1] != (edges[i] | 1)) return false;
				if (i + 2 < n && (edges[i + 2] >> 1) == (edges[i] >> 1)) return false; // an edge of three or four triangles
			}
			return true;
		}

		/** The volume inside the triangles of an Element: positive if their counter-clockwise side is the outside */
		private double volume(Element e) {
			double volume = 0;
			for (Triangle t : e.getTriangles()) {
				Vector4 a = t.getV1().getPos(), b = t.getV2().getPos(), c = t.getV3().getPos();
				volume += a.getX() * (b.getY() * c.getZ() - b.getZ() * c.getY())
						- a.getY() * (b.getX() * c.getZ() - b.getZ() * c.getX())
						+ a.getZ() * (b.getX() * c.getY() - b.getY() * c.getX());
			}
			return volume / 6;
		}

		/** The words of a line, separated by blanks (faster than a regular expression for the millions of lines of a big model) */
		private String[] tokens(String text) {
			List<String> words = new ArrayList<>(8);
			int n = text.length(), i = 0;
			while (i < n) {
				while (i < n && Character.isWhitespace(text.charAt(i))) i++;
				int start = i;
				while (i < n && !Character.isWhitespace(text.charAt(i))) i++;
				if (i > start) words.add(text.substring(start, i));
			}
			return words.toArray(new String[0]);
		}

		/** The origin of the texture coordinates of OBJ is the bottom left corner of the image, the engine's the top left */
		private Vector4 uv(Corner c) {
			return new Vector4(uvs.get(2 * c.uv()), 1 - uvs.get(2 * c.uv() + 1), 0, 1);
		}

		/** The specular color and exponent are those of an Element: the first material that has them gives them */
		private void applySpecular(Element e, ObjMaterial m) {
			boolean has = m.specular != null && !Color.BLACK.equals(m.specular) && m.shininess >= 0;
			if (!has) return;
			if (specularFrom == null) {
				specularFrom = m;
				e.setSpecularColor(m.specular);
				if (m.shininess > 0) e.setSpecularExp(m.shininess);
			} else if (specularFrom != m && (!specularFrom.specular.equals(m.specular) || specularFrom.shininess != m.shininess)) {
				warnOnce("the object '" + e.getName() + "' uses materials with different specular settings; the engine keeps one"
						+ " per object, the one of '" + specularFrom.name + "'");
			}
		}

		// ---------- materials ----------

		private void materialLibrary(String names) {
			if (folder == null) {
				warnOnce("the material library '" + names + "' is ignored: the file was read from a stream, with no folder to find it in");
				return;
			}
			Path whole = resolve(names);
			if (whole != null && Files.isRegularFile(whole)) {
				load(whole);
				return;
			}
			// Several libraries on one line, separated by spaces
			for (String one : names.split("\\s+")) {
				Path p = resolve(one);
				if (p != null && Files.isRegularFile(p)) {
					load(p);
				} else {
					warnOnce("the material library '" + one + "' was not found next to the model (its colors and textures are not applied)");
				}
			}
		}

		private Path resolve(String fileName) {
			try {
				return folder.resolve(fileName.replace('\\', '/')).normalize();
			} catch (InvalidPathException e) {
				return null;
			}
		}

		private void load(Path library) {
			try {
				materials.putAll(MtlReader.read(library, warnings));
			} catch (IOException e) {
				warnOnce("the material library '" + library.getFileName() + "' cannot be read: " + e.getMessage());
			}
		}

		private void useMaterial(String materialName) {
			material = materials.get(materialName);
			if (material == null) warnOnce("the material '" + materialName + "' is not defined");
		}

		private Texture texture(ObjMaterial m) {
			if (m.diffuseMap == null) return null;
			if (textures.containsKey(m.diffuseMap)) return textures.get(m.diffuseMap);
			Texture texture = null;
			try {
				texture = new Texture(m.diffuseMap.toString());
				texture.setWrapMode(SurfaceMap.WrapMode.REPEAT);
			} catch (TextureLoadException e) {
				warnings.add("the image '" + m.diffuseMap.getFileName() + "' of the material '" + m.name + "' was not read: "
						+ e.getMessage());
			}
			textures.put(m.diffuseMap, texture); // null too: not tried again
			return texture;
		}
	}

	@Override
	public String toString() {
		return "ObjModelReader[" + upAxis.name().toLowerCase(Locale.ROOT) + "]";
	}
}
