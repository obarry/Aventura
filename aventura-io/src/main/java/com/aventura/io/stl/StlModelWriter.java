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

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;

import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.io.ModelWriter;
import com.aventura.io.SaveOptions;
import com.aventura.io.UpAxis;
import com.aventura.math.transform.Transformation;
import com.aventura.math.vector.Vector4;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.triangle.Triangle;

/**
 * Writes a World to an STL file, binary by default (the compact form the programs of 3D printing expect: 50 bytes per
 * triangle) or ASCII.
 * <pre>
 * new StlModelWriter().write(world, Path.of("part.stl"), new SaveOptions());
 * new StlModelWriter(UpAxis.Z_UP, true).write(world, Path.of("part.stl"), new SaveOptions());   // text
 * </pre>
 * STL is a bare list of triangles, so the World is flattened to it: every triangle of every Element, its corners where
 * the Element puts them in the World (its transformation and those of its parents are applied; a mirror reverses the
 * order of the corners, so that the faces keep their winding), with the normal of the face worked out from them. The
 * colors, textures, materials, lights, cameras, atmosphere and the hierarchy are not written, since the format has no
 * place for them; the vertices are not shared in the file, each triangle repeats its corners (the reader welds them
 * again). The units are the ones of the World: STL does not say any.
 * <p>
 * The compression options do not apply and the upgrade policy does not either, STL has no versions. A stream can be
 * written, since an STL model is a single file. A World with no triangle is refused.
 *
 * @since 3.7
 */
public class StlModelWriter implements ModelWriter {

	private final UpAxis upAxis;
	private final boolean ascii;

	/** A writer of binary files whose up direction is Z, the usual convention for STL */
	public StlModelWriter() {
		this(UpAxis.Z_UP, false);
	}

	/**
	 * @param upAxis the up direction of the files this writer writes
	 * @param ascii  true to write text, false to write binary files
	 * @throws NullPointerException if the up axis is null
	 */
	public StlModelWriter(UpAxis upAxis, boolean ascii) {
		this.upAxis = Objects.requireNonNull(upAxis, "The up axis cannot be null");
		this.ascii = ascii;
	}

	@Override
	public void write(ModelDocument document, Path file, SaveOptions options) throws IOException {
		Path target = file.toAbsolutePath().normalize();
		Path folder = target.getParent();
		if (!Files.isDirectory(folder)) {
			// Said plainly: otherwise the error would name the temporary file
			throw new NoSuchFileException(folder.toString(), null, "the folder of the model file does not exist");
		}
		// Everything that can be refused is refused here, before a file is touched
		Triangles triangles = collect(document);
		Path temporary = Files.createTempFile(folder, target.getFileName().toString(), ".tmp");
		try {
			try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(temporary), 1 << 16)) {
				write(triangles, StlFormat.baseName(target.getFileName().toString()), out);
			}
			Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temporary); // only if the move did not happen
		}
	}

	@Override
	public void write(ModelDocument document, OutputStream out, Path folder) throws IOException {
		write(collect(document), document.getWorld().getName(), out);
	}

	// ---------- the triangles of the World, in the axes of the file ----------

	/** The corners of the triangles, nine floats each */
	private static final class Triangles {
		float[] xyz = new float[9 * 1024];
		int count;

		float[] next() {
			if (9 * (count + 1) > xyz.length) xyz = Arrays.copyOf(xyz, xyz.length * 2);
			return xyz;
		}
	}

	private Triangles collect(ModelDocument document) throws ModelIOException {
		Triangles triangles = new Triangles();
		for (Element e : document.getWorld().getElements()) {
			collect(e, triangles, "'" + e.getName() + "'");
		}
		if (triangles.count == 0) {
			throw new ModelIOException("The World has no triangle: there is nothing to write in an STL file");
		}
		return triangles;
	}

	private void collect(Element e, Triangles into, String path) throws ModelIOException {
		if (e.getNbTriangles() > 0) {
			Transformation full = e.getTransformation();
			boolean mirror = isMirror(full);
			for (int i = 0; i < e.getNbTriangles(); i++) {
				Triangle t = e.getTriangle(i);
				if (t.getV1() == null || t.getV2() == null || t.getV3() == null) {
					throw new ModelIOException("Element " + path + ", triangle " + i + ": a vertex is missing");
				}
				// A mirror (a negative determinant) turns the faces inside out: the order of the corners is reversed so
				// that they stay counter-clockwise
				Vertex[] v = mirror ? new Vertex[] { t.getV1(), t.getV3(), t.getV2() }
						: new Vertex[] { t.getV1(), t.getV2(), t.getV3() };
				float[] xyz = into.next();
				for (int k = 0; k < 3; k++) {
					Vector4 w = full.times(v[k].getPos());
					float[] p = upAxis.fromAventura(w.getX(), w.getY(), w.getZ());
					System.arraycopy(p, 0, xyz, 9 * into.count + 3 * k, 3);
				}
				into.count++;
			}
		}
		if (e.getSubElements() != null) {
			for (Element child : e.getSubElements()) {
				collect(child, into, path + " > '" + child.getName() + "'");
			}
		}
	}

	/** True if the Transformation turns the faces inside out (its upper 3 x 3 part has a negative determinant) */
	private static boolean isMirror(Transformation t) {
		double a = t.get(0, 0), b = t.get(0, 1), c = t.get(0, 2);
		double d = t.get(1, 0), e = t.get(1, 1), f = t.get(1, 2);
		double g = t.get(2, 0), h = t.get(2, 1), i = t.get(2, 2);
		return a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g) < 0;
	}

	// ---------- the file ----------

	private void write(Triangles triangles, String name, OutputStream out) throws IOException {
		if (ascii) {
			writeAscii(triangles, name, out);
		} else {
			writeBinary(triangles, out);
		}
		out.flush();
	}

	private static void normal(float[] xyz, int at, float[] into) {
		float ux = xyz[at + 3] - xyz[at], uy = xyz[at + 4] - xyz[at + 1], uz = xyz[at + 5] - xyz[at + 2];
		float vx = xyz[at + 6] - xyz[at], vy = xyz[at + 7] - xyz[at + 1], vz = xyz[at + 8] - xyz[at + 2];
		float x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
		double length = Math.sqrt((double) x * x + (double) y * y + (double) z * z);
		if (length > 0) {
			into[0] = (float) (x / length);
			into[1] = (float) (y / length);
			into[2] = (float) (z / length);
		} else {
			into[0] = into[1] = into[2] = 0; // a triangle without area has no normal
		}
	}

	private void writeBinary(Triangles triangles, OutputStream out) throws IOException {
		// The header does not start with "solid": some programs would take the file for a text
		byte[] header = new byte[StlFormat.HEADER_SIZE];
		byte[] text = ("Aventura 3D, binary STL, " + generator()).getBytes(StandardCharsets.US_ASCII);
		System.arraycopy(text, 0, header, 0, Math.min(text.length, header.length));
		out.write(header);
		ByteBuffer count = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN);
		count.putInt(triangles.count);
		out.write(count.array());

		int chunk = 4096;
		ByteBuffer buffer = ByteBuffer.allocate(chunk * StlFormat.TRIANGLE_SIZE).order(ByteOrder.LITTLE_ENDIAN);
		float[] n = new float[3];
		for (int i = 0; i < triangles.count; i++) {
			int at = 9 * i;
			normal(triangles.xyz, at, n);
			buffer.putFloat(n[0]).putFloat(n[1]).putFloat(n[2]);
			for (int k = 0; k < 9; k++) buffer.putFloat(triangles.xyz[at + k]);
			buffer.putShort((short) 0);
			if (!buffer.hasRemaining()) {
				out.write(buffer.array(), 0, buffer.position());
				buffer.clear();
			}
		}
		out.write(buffer.array(), 0, buffer.position());
	}

	private void writeAscii(Triangles triangles, String name, OutputStream out) throws IOException {
		StringBuilder sb = new StringBuilder(1 << 16);
		String solid = name == null || name.isBlank() ? "aventura" : name.strip().replace('\n', ' ');
		sb.append("solid ").append(solid).append('\n');
		float[] n = new float[3];
		for (int i = 0; i < triangles.count; i++) {
			int at = 9 * i;
			normal(triangles.xyz, at, n);
			sb.append("  facet normal ").append(num(n[0])).append(' ').append(num(n[1])).append(' ').append(num(n[2])).append('\n');
			sb.append("    outer loop\n");
			for (int k = 0; k < 3; k++) {
				sb.append("      vertex ").append(num(triangles.xyz[at + 3 * k])).append(' ')
						.append(num(triangles.xyz[at + 3 * k + 1])).append(' ').append(num(triangles.xyz[at + 3 * k + 2]))
						.append('\n');
			}
			sb.append("    endloop\n  endfacet\n");
			if (sb.length() > (1 << 16)) {
				out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
				sb.setLength(0);
			}
		}
		sb.append("endsolid ").append(solid).append('\n');
		out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
	}

	/** The shortest text that reads back as the same float: Float.toString, with the exponent of the format ("e") */
	private static String num(float f) {
		return Float.toString(f + 0f).toLowerCase(Locale.ROOT);
	}

	private static String generator() {
		String version = StlModelWriter.class.getPackage().getImplementationVersion();
		return version == null ? "" : version;
	}
}
