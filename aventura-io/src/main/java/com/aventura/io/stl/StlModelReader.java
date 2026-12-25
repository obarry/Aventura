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
package com.aventura.io.stl;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.zip.GZIPInputStream;
import java.io.ByteArrayInputStream;

import com.aventura.io.MeshTopology;
import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.io.ModelReader;
import com.aventura.io.UpAxis;
import com.aventura.math.vector.Vector4;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;

/**
 * Reads an STL file, binary or ASCII, into a World.
 * <pre>
 * ModelDocument document = new StlModelReader().read(Path.of("part.stl"));
 * World world = document.getWorld();
 * </pre>
 * STL is the simplest of the formats: a list of triangles, each with three corners in space, and nothing else (no
 * color, no material, no texture, no unit, no hierarchy). What the reader makes of it:
 * <ul>
 * <li><b>Binary or ASCII</b> is told from the content, not from the name: a file whose size is exactly that of a binary
 * file of the count of triangles it announces (80 bytes of header, the count, 50 bytes per triangle) is binary, even if
 * its header starts with "solid" as some programs write; else a text with {@code facet} and {@code vertex} lines is
 * ASCII. A file compressed with gzip is recognized by its first bytes.</li>
 * <li><b>The corners are welded</b>: the file repeats the position of each corner for every triangle that has it, an
 * Element has one {@link Vertex} for each position and the triangles share it (a model of a million triangles has half a
 * million positions: reading a Vertex per corner would cost four times the memory and the time to project them). The
 * positions are the same if the numbers are the same, exactly.</li>
 * <li><b>The shading is flat</b>: the normals of a file are those of the faces, and many programs write them wrong
 * (zero, or turned inside out); the normal of a triangle is worked out from the order of its corners, counter-clockwise
 * seen from outside, as the format says.</li>
 * <li><b>One Element</b> for a binary file, named after the file; in an ASCII file, one for each {@code solid}, named
 * as it is. Its faces are seen from both sides, unless its triangles form a closed surface seen from the outside (see
 * {@link MeshTopology#closeIfWatertight}): it is then a closed Element, whose faces turned away are not drawn.</li>
 * <li><b>The axes</b>: Z up by default (CAD programs, slicers, Blender), as the engine; {@link UpAxis#Y_UP} for the
 * files of the programs that put it on Y.</li>
 * </ul>
 * What the file holds that is left out is told in the {@link ModelDocument#getWarnings() warnings} of the document: the
 * triangles without area (not kept), the 16 bits attribute of the binary triangles when it is not zero (some programs
 * keep a color there, in several incompatible ways), the bytes after the last triangle. A file that cannot be read at
 * all (cut short, a number that is not one, a coordinate that is not finite) is refused with a
 * {@link ModelIOException}.
 *
 * @since 3.7
 */
public class StlModelReader implements ModelReader {

	private final UpAxis upAxis;

	/** A reader of files whose up direction is Z, the usual convention for STL */
	public StlModelReader() {
		this(UpAxis.Z_UP);
	}

	/**
	 * @param upAxis the up direction of the files this reader reads
	 * @throws NullPointerException if it is null
	 */
	public StlModelReader(UpAxis upAxis) {
		this.upAxis = Objects.requireNonNull(upAxis, "The up axis cannot be null");
	}

	@Override
	public ModelDocument read(Path file) throws IOException {
		Path source = file.toAbsolutePath().normalize();
		String name = source.getFileName().toString();
		byte[] bytes = Files.readAllBytes(source);
		return new Parser(name, source).parse(bytes);
	}

	@Override
	public ModelDocument read(InputStream in, Path folder) throws IOException {
		return new Parser("STL", null).parse(in.readAllBytes());
	}

	/** A table of the distinct positions met in an Element: the index of a position, new or already met */
	private static final class Positions {
		private float[] xyz = new float[3 * 1024];
		private int[] slots = new int[2048]; // index + 1 of a position, 0 for an empty slot
		private int size;

		/** @return the index of the position, which is new if it is the size of the table before the call */
		int indexOf(float x, float y, float z) {
			int mask = slots.length - 1;
			int slot = hash(x, y, z) & mask;
			while (slots[slot] != 0) {
				int i = slots[slot] - 1;
				if (xyz[3 * i] == x && xyz[3 * i + 1] == y && xyz[3 * i + 2] == z) return i;
				slot = (slot + 1) & mask;
			}
			if (3 * size == xyz.length) xyz = Arrays.copyOf(xyz, xyz.length * 2);
			xyz[3 * size] = x;
			xyz[3 * size + 1] = y;
			xyz[3 * size + 2] = z;
			slots[slot] = ++size;
			if (size * 2 > slots.length) grow();
			return size - 1;
		}

		private void grow() {
			slots = new int[slots.length * 2];
			int mask = slots.length - 1;
			for (int i = 0; i < size; i++) {
				int slot = hash(xyz[3 * i], xyz[3 * i + 1], xyz[3 * i + 2]) & mask;
				while (slots[slot] != 0) slot = (slot + 1) & mask;
				slots[slot] = i + 1;
			}
		}

		private static int hash(float x, float y, float z) {
			int h = Float.floatToIntBits(x) * 0x9E3779B1;
			h = (h ^ (h >>> 15)) + Float.floatToIntBits(y) * 0x85EBCA6B;
			h = (h ^ (h >>> 13)) + Float.floatToIntBits(z) * 0xC2B2AE35;
			return h ^ (h >>> 16);
		}
	}

	/** The state of one read */
	private final class Parser {

		private final String name;
		private final Path source;
		private final List<String> warnings = new ArrayList<>();
		private final World world;

		private Element element;
		private String pendingName;
		private Positions positions;
		private final ArrayList<Vertex> vertices = new ArrayList<>();
		private int[] corners = new int[3 * 256];
		private int cornerCount;
		private int nbDegenerate, nbTriangles;
		private boolean attributes;

		Parser(String name, Path source) {
			this.name = name;
			this.source = source;
			this.world = new World(source == null ? "stl" : StlFormat.baseName(name));
		}

		ModelDocument parse(byte[] bytes) throws IOException {
			if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0x1F && (bytes[1] & 0xFF) == 0x8B) {
				try (InputStream gz = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
					bytes = gz.readAllBytes();
				}
			}
			if (isBinary(bytes)) {
				binary(bytes);
			} else if (looksLikeText(bytes)) {
				ascii(bytes);
			} else {
				throw new ModelIOException(name + ": not an STL file (not a binary STL of the size its header announces, nor a text"
						+ " with 'solid' and 'facet' lines)");
			}
			finishElement();
			if (nbTriangles == 0) {
				throw new ModelIOException(name + ": no triangle found, not a model");
			}
			if (nbDegenerate > 0) {
				warnings.add(nbDegenerate + " triangle" + (nbDegenerate > 1 ? "s" : "") + " without area left out");
			}
			if (attributes) {
				warnings.add("the attribute bytes of the triangles are not zero: they may hold colors, which are not read");
			}
			return new ModelDocument(world, source, StlFormat.VERSION, null, warnings);
		}

		// ---------- which one ----------

		/** Binary if the size of the file is that of the binary file of the triangles it announces, or if it is not a text (padded or cut short) */
		private boolean isBinary(byte[] bytes) {
			if (bytes.length < StlFormat.PREAMBLE_SIZE) return false;
			long count = Integer.toUnsignedLong(ByteBuffer.wrap(bytes, StlFormat.HEADER_SIZE, 4).order(ByteOrder.LITTLE_ENDIAN).getInt());
			long expected = StlFormat.PREAMBLE_SIZE + count * StlFormat.TRIANGLE_SIZE;
			if (bytes.length == expected) return true;
			// Another size, and not a text: a binary file that was padded or that is cut short (binary() says which)
			return !looksLikeText(bytes);
		}

		private boolean looksLikeText(byte[] bytes) {
			int n = Math.min(bytes.length, 4096);
			String start = new String(bytes, 0, n, StandardCharsets.ISO_8859_1).toLowerCase(java.util.Locale.ROOT);
			return start.stripLeading().startsWith("solid") && (start.contains("facet") || start.contains("endsolid"));
		}

		// ---------- binary ----------

		private void binary(byte[] bytes) throws ModelIOException {
			ByteBuffer in = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
			long count = Integer.toUnsignedLong(in.getInt(StlFormat.HEADER_SIZE));
			long expected = StlFormat.PREAMBLE_SIZE + count * StlFormat.TRIANGLE_SIZE;
			if (bytes.length < expected) {
				throw new ModelIOException(name + ": the file is cut short, or is not an STL file: its header announces " + count
						+ " triangles (" + expected + " bytes), it has " + bytes.length + " bytes");
			}
			if (bytes.length > expected) {
				warnings.add((bytes.length - expected) + " bytes after the last triangle ignored");
			}
			beginElement(StlFormat.baseName(name));
			float[] p = new float[9];
			int at = StlFormat.PREAMBLE_SIZE;
			for (long i = 0; i < count; i++) {
				at += 12; // the normal of the file is not used
				for (int k = 0; k < 9; k++, at += 4) p[k] = in.getFloat(at);
				if (in.getShort(at) != 0) attributes = true;
				at += 2;
				triangle(p, "triangle " + (i + 1));
			}
		}

		// ---------- ASCII ----------

		private void ascii(byte[] bytes) throws ModelIOException {
			String text = new String(bytes, StandardCharsets.UTF_8);
			float[] p = new float[9];
			int nbVertices = 0;
			int lineNumber = 0;
			int start = 0, n = text.length();
			while (start <= n) {
				int end = text.indexOf('\n', start);
				if (end < 0) end = n;
				lineNumber++;
				String line = text.substring(start, end).trim();
				start = end + 1;
				if (line.isEmpty()) continue;
				String[] t = words(line);
				switch (t[0].toLowerCase(java.util.Locale.ROOT)) {
				case "solid":
					finishElement();
					pendingName = line.length() > 5 ? line.substring(5).trim() : null;
					if (pendingName != null && pendingName.isEmpty()) pendingName = null;
					nbVertices = 0;
					break;
				case "facet":
					nbVertices = 0;
					break;
				case "vertex":
					if (t.length < 4) throw fail(lineNumber, "'vertex' needs 3 numbers");
					if (nbVertices == 3) throw fail(lineNumber, "a facet has more than 3 vertices");
					for (int k = 0; k < 3; k++) p[3 * nbVertices + k] = number(t[k + 1], lineNumber);
					nbVertices++;
					break;
				case "endfacet":
					if (nbVertices != 3) throw fail(lineNumber, "a facet has " + nbVertices + " vertices, not 3");
					if (element == null) beginElement(pendingName != null ? pendingName : StlFormat.baseName(name));
					triangle(p, "line " + lineNumber);
					nbVertices = 0;
					break;
				default: // outer loop, endloop, endsolid, and what a program adds
					break;
				}
			}
		}

		private String[] words(String line) {
			List<String> words = new ArrayList<>(5);
			int n = line.length(), i = 0;
			while (i < n) {
				while (i < n && Character.isWhitespace(line.charAt(i))) i++;
				int s = i;
				while (i < n && !Character.isWhitespace(line.charAt(i))) i++;
				if (i > s) words.add(line.substring(s, i));
			}
			return words.toArray(new String[0]);
		}

		private float number(String s, int lineNumber) throws ModelIOException {
			try {
				return Float.parseFloat(s);
			} catch (NumberFormatException e) {
				throw fail(lineNumber, "'" + s + "' is not a number");
			}
		}

		private ModelIOException fail(int lineNumber, String message) {
			return new ModelIOException(name + ": line " + lineNumber + ": " + message);
		}

		// ---------- the triangles ----------

		private void beginElement(String elementName) {
			element = new Element();
			element.setName(elementName);
			world.addElement(element);
			positions = new Positions();
			vertices.clear();
			cornerCount = 0;
		}

		/** One triangle of the file, nine numbers, in the axes of the file */
		private void triangle(float[] p, String where) throws ModelIOException {
			if (element == null) beginElement(pendingName != null ? pendingName : StlFormat.baseName(name));
			for (int k = 0; k < 9; k++) {
				if (Float.isNaN(p[k]) || Float.isInfinite(p[k])) {
					throw new ModelIOException(name + ": " + where + ": a coordinate is not a finite number");
				}
			}
			float ux = p[3] - p[0], uy = p[4] - p[1], uz = p[5] - p[2];
			float vx = p[6] - p[0], vy = p[7] - p[1], vz = p[8] - p[2];
			float cx = uy * vz - uz * vy, cy = uz * vx - ux * vz, cz = ux * vy - uy * vx;
			if (cx * cx + cy * cy + cz * cz < 1e-30f) {
				nbDegenerate++;
				return;
			}
			int[] index = new int[3];
			Vertex[] v = new Vertex[3];
			for (int k = 0; k < 3; k++) {
				// -0 and 0 are the same position
				float x = p[3 * k] + 0f, y = p[3 * k + 1] + 0f, z = p[3 * k + 2] + 0f;
				int i = positions.indexOf(x, y, z);
				if (i == vertices.size()) {
					float[] a = upAxis.toAventura(x, y, z);
					Vertex vertex = new Vertex(new Vector4(a[0], a[1], a[2], 1));
					element.addVertex(vertex);
					vertices.add(vertex);
				}
				index[k] = i;
				v[k] = vertices.get(i);
			}
			Triangle t = new Triangle(v[0], v[1], v[2]);
			t.setRectoVerso(true); // until finishElement() knows whether the surface is closed
			t.setTriangleNormal(true);
			t.calculateNormal();
			element.addTriangle(t);
			if (cornerCount + 3 > corners.length) corners = Arrays.copyOf(corners, corners.length * 2);
			corners[cornerCount++] = index[0];
			corners[cornerCount++] = index[1];
			corners[cornerCount++] = index[2];
			nbTriangles++;
		}

		private void finishElement() {
			if (element != null) MeshTopology.closeIfWatertight(element, corners, cornerCount);
			element = null;
			cornerCount = 0;
		}
	}
}
