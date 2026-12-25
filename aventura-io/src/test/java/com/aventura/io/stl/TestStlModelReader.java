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

import static org.junit.Assert.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.aventura.io.ModelDocument;
import com.aventura.io.ModelFiles;
import com.aventura.io.ModelIOException;
import com.aventura.io.UpAxis;
import com.aventura.model.world.Element;

/** The STL reader: binary and ASCII, welding, flat shading, closed surfaces, axes, and the files it refuses */
public class TestStlModelReader {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	// A tetrahedron seen from outside (counter-clockwise), corners (0,0,0) (1,0,0) (0,1,0) (0,0,1)
	static final float[][] TETRAHEDRON = {
			{ 0, 0, 0, 0, 1, 0, 1, 0, 0 }, // the bottom
			{ 0, 0, 0, 1, 0, 0, 0, 0, 1 },
			{ 1, 0, 0, 0, 1, 0, 0, 0, 1 },
			{ 0, 1, 0, 0, 0, 0, 0, 0, 1 } };

	/** A binary file of the triangles, each nine floats; the file announces {@code announced} triangles */
	static byte[] binary(float[][] triangles, long announced, short attribute) {
		ByteBuffer b = ByteBuffer.allocate(84 + 50 * triangles.length).order(ByteOrder.LITTLE_ENDIAN);
		b.put("a test file".getBytes(StandardCharsets.US_ASCII));
		b.position(80);
		b.putInt((int) announced);
		for (float[] t : triangles) {
			b.putFloat(0).putFloat(0).putFloat(0); // the normal of the file: not used
			for (float f : t) b.putFloat(f);
			b.putShort(attribute);
		}
		return b.array();
	}

	static byte[] binary(float[][] triangles) {
		return binary(triangles, triangles.length, (short) 0);
	}

	static String ascii(String name, float[][] triangles) {
		StringBuilder sb = new StringBuilder("solid " + name + "\n");
		for (float[] t : triangles) {
			sb.append("  facet normal 0 0 0\n    outer loop\n");
			for (int k = 0; k < 3; k++) sb.append("      vertex ").append(t[3 * k]).append(' ').append(t[3 * k + 1]).append(' ').append(t[3 * k + 2]).append('\n');
			sb.append("    endloop\n  endfacet\n");
		}
		return sb.append("endsolid ").append(name).append('\n').toString();
	}

	private ModelDocument read(byte[] bytes) throws IOException {
		return new StlModelReader().read(new ByteArrayInputStream(bytes), null);
	}

	private ModelDocument read(String text) throws IOException {
		return read(text.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	public void testBinaryTrianglesAreWeldedAndFlat() throws IOException {
		ModelDocument d = read(binary(TETRAHEDRON));
		Element e = d.getWorld().getElement(0);
		assertEquals(4, e.getNbTriangles());
		assertEquals("12 corners in the file, 4 positions", 4, e.getNbVertices());
		assertTrue(e.getTriangle(0).isTriangleNormal());
		assertSame("the triangles share the Vertex of a position", e.getTriangle(0).getV1(), e.getTriangle(1).getV1());
		assertTrue(d.getWarnings().isEmpty());
		assertNull(d.getSourceFile());
	}

	@Test
	public void testTheNormalOfTheFileIsNotUsed() throws IOException {
		// A file whose normals are turned inside out (zero here) is shaded by the winding of its corners
		Element e = read(binary(TETRAHEDRON)).getWorld().getElement(0);
		assertEquals("the bottom faces down", -1, e.getTriangle(0).getNormal().getZ(), 1e-6);
	}

	@Test
	public void testAClosedSurfaceIsAClosedElement() throws IOException {
		Element e = read(binary(TETRAHEDRON)).getWorld().getElement(0);
		assertTrue(e.isClosed());
		assertFalse(e.getTriangle(0).isRectoVerso());
	}

	@Test
	public void testAnOpenSurfaceStaysOpen() throws IOException {
		Element e = read(binary(new float[][] { TETRAHEDRON[0], TETRAHEDRON[1], TETRAHEDRON[2] })).getWorld().getElement(0);
		assertFalse(e.isClosed());
		assertTrue(e.getTriangle(0).isRectoVerso());
	}

	@Test
	public void testASurfaceTurnedInsideOutStaysOpen() throws IOException {
		float[][] inside = new float[4][];
		for (int i = 0; i < 4; i++) {
			float[] t = TETRAHEDRON[i];
			inside[i] = new float[] { t[0], t[1], t[2], t[6], t[7], t[8], t[3], t[4], t[5] };
		}
		assertFalse(read(binary(inside)).getWorld().getElement(0).isClosed());
	}

	@Test
	public void testZIsUpByDefaultAndYCanBeUp() throws IOException {
		float[][] one = { { 0, 0, 1, 1, 0, 1, 0, 1, 1 } };
		Element z = read(binary(one)).getWorld().getElement(0);
		assertEquals(1, z.getVertex(0).getPos().getZ(), 0);
		Element y = new StlModelReader(UpAxis.Y_UP).read(new ByteArrayInputStream(binary(one)), null).getWorld().getElement(0);
		assertEquals("(x, y, z) of the file is (x, -z, y)", -1, y.getVertex(0).getPos().getY(), 0);
		assertEquals(0, y.getVertex(0).getPos().getZ(), 0);
	}

	@Test
	public void testTrianglesWithoutAreaAreLeftOut() throws IOException {
		float[][] t = { TETRAHEDRON[0], { 0, 0, 0, 1, 0, 0, 2, 0, 0 } };
		ModelDocument d = read(binary(t));
		assertEquals(1, d.getWorld().getElement(0).getNbTriangles());
		assertEquals(1, d.getWarnings().size());
		assertTrue(d.getWarnings().get(0).contains("without area"));
	}

	@Test
	public void testAttributeBytesAreAWarning() throws IOException {
		ModelDocument d = read(binary(TETRAHEDRON, 4, (short) 0x7FFF));
		assertTrue(d.getWarnings().get(0).contains("attribute"));
	}

	@Test
	public void testABinaryHeaderStartingWithSolidIsStillBinary() throws IOException {
		byte[] bytes = binary(TETRAHEDRON);
		byte[] solid = "solid exported by a program with a bad habit, facet".getBytes(StandardCharsets.US_ASCII);
		System.arraycopy(solid, 0, bytes, 0, solid.length);
		assertEquals(4, read(bytes).getWorld().getElement(0).getNbTriangles());
	}

	@Test
	public void testAsciiFile() throws IOException {
		ModelDocument d = read(ascii("tetra", TETRAHEDRON));
		Element e = d.getWorld().getElement(0);
		assertEquals("tetra", e.getName());
		assertEquals(4, e.getNbTriangles());
		assertEquals(4, e.getNbVertices());
		assertTrue(e.isClosed());
	}

	@Test
	public void testEachSolidOfAnAsciiFileIsAnElement() throws IOException {
		ModelDocument d = read(ascii("one", new float[][] { TETRAHEDRON[0] }) + ascii("two", new float[][] { TETRAHEDRON[1], TETRAHEDRON[2] }));
		assertEquals(2, d.getWorld().getElements().size());
		assertEquals("one", d.getWorld().getElement(0).getName());
		assertEquals(2, d.getWorld().getElement(1).getNbTriangles());
	}

	@Test
	public void testAsciiWithCapitalsAndExponents() throws IOException {
		String text = "SOLID x\nFACET NORMAL 0 0 1\nOUTER LOOP\nVERTEX 0 0 0\nVERTEX 1.5E0 0 0\nVERTEX 0 1e+0 0\nENDLOOP\nENDFACET\nENDSOLID x\n";
		assertEquals(1, read(text).getWorld().getElement(0).getNbTriangles());
	}

	@Test
	public void testPositiveAndNegativeZeroAreTheSamePosition() throws IOException {
		float[][] t = { { 0, 0, 0, 1, 0, 0, 0, 1, 0 }, { -0f, 0, 0, 0, 1, 0, -1, 0, 0 } };
		assertEquals(4, read(binary(t)).getWorld().getElement(0).getNbVertices());
	}

	@Test
	public void testAGzipFileIsRecognized() throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
			gz.write(binary(TETRAHEDRON));
		}
		assertEquals(4, read(out.toByteArray()).getWorld().getElement(0).getNbTriangles());
	}

	@Test
	public void testBinaryWithExtraBytesIsReadWithAWarning() throws IOException {
		byte[] bytes = binary(TETRAHEDRON);
		byte[] padded = java.util.Arrays.copyOf(bytes, bytes.length + 7);
		ModelDocument d = read(padded);
		assertEquals(4, d.getWorld().getElement(0).getNbTriangles());
		assertTrue(d.getWarnings().get(0).contains("7 bytes"));
	}

	@Test
	public void testACutShortBinaryFileIsRefused() throws IOException {
		byte[] bytes = binary(TETRAHEDRON, 10, (short) 0); // announces 10 triangles, has 4
		try {
			read(bytes);
			fail("cut short");
		} catch (ModelIOException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("cut short") && e.getMessage().contains("10"));
		}
	}

	@Test
	public void testAnythingElseIsRefused() throws IOException {
		try {
			read("this is not a model, v 1 2 3\n");
			fail("not an STL");
		} catch (ModelIOException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("not an STL file"));
		}
		try {
			read(new byte[10]);
			fail("too short");
		} catch (ModelIOException e) {
			assertTrue(e.getMessage().contains("not an STL file"));
		}
	}

	@Test
	public void testAnAsciiFileWithABadNumberNamesTheLine() throws IOException {
		try {
			read("solid x\nfacet normal 0 0 1\nouter loop\nvertex 0 0 zero\n");
			fail("bad number");
		} catch (ModelIOException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("line 4") && e.getMessage().contains("'zero'"));
		}
	}

	@Test
	public void testAFacetWithTwoVerticesIsRefused() throws IOException {
		try {
			read("solid x\nfacet normal 0 0 1\nouter loop\nvertex 0 0 0\nvertex 1 0 0\nendloop\nendfacet\n");
			fail("2 vertices");
		} catch (ModelIOException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("2 vertices"));
		}
	}

	@Test
	public void testANotFiniteCoordinateIsRefused() throws IOException {
		float[][] t = { { 0, 0, 0, Float.NaN, 0, 0, 0, 1, 0 } };
		try {
			read(binary(t));
			fail("NaN");
		} catch (ModelIOException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("not a finite number"));
		}
	}

	@Test
	public void testAFileWithoutTriangleIsRefused() throws IOException {
		try {
			read(binary(new float[0][]));
			fail("empty");
		} catch (ModelIOException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("no triangle"));
		}
	}

	@Test
	public void testReadFromAFileNamesTheElementAfterTheFile() throws IOException {
		Path file = temp.newFile("bracket.stl").toPath();
		Files.write(file, binary(TETRAHEDRON));
		ModelDocument d = new StlModelReader().read(file);
		assertEquals("bracket", d.getWorld().getName());
		assertEquals("bracket", d.getWorld().getElement(0).getName());
		assertEquals(file.toAbsolutePath().normalize(), d.getSourceFile());
	}

	@Test
	public void testTheRegistryKnowsStl() throws IOException {
		Path file = temp.newFile("part.STL").toPath();
		Files.write(file, binary(TETRAHEDRON));
		assertEquals(4, ModelFiles.load(file).getWorld().getElement(0).getNbTriangles());
	}
}
