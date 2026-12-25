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
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.aventura.io.ModelDocument;
import com.aventura.io.ModelFiles;
import com.aventura.io.ModelIOException;
import com.aventura.io.SaveOptions;
import com.aventura.io.UpAxis;
import com.aventura.math.transform.Scaling;
import com.aventura.math.transform.Transformation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;

/** The STL writer (binary and ASCII), and the round trips with the reader */
public class TestStlModelWriter {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	private Path file(String name) {
		return temp.getRoot().toPath().resolve(name);
	}

	/** A triangle in the plane z = z0, counter-clockwise seen from +z */
	private static Element triangle(String name, float x, float y, float z) {
		Element e = new Element(name);
		Vertex a = e.createVertex(new Vector4(x, y, z, 1));
		Vertex b = e.createVertex(new Vector4(x + 1, y, z, 1));
		Vertex c = e.createVertex(new Vector4(x, y + 1, z, 1));
		e.addTriangle(new Triangle(a, b, c));
		return e;
	}

	/** The tetrahedron of the reader tests, as an Element with shared vertices */
	private static Element tetrahedron() {
		Element e = new Element("tetra");
		Vertex[] v = { e.createVertex(new Vector4(0, 0, 0, 1)), e.createVertex(new Vector4(1, 0, 0, 1)),
				e.createVertex(new Vector4(0, 1, 0, 1)), e.createVertex(new Vector4(0, 0, 1, 1)) };
		int[][] faces = { { 0, 2, 1 }, { 0, 1, 3 }, { 1, 2, 3 }, { 2, 0, 3 } };
		for (int[] f : faces) e.addTriangle(new Triangle(v[f[0]], v[f[1]], v[f[2]]));
		return e;
	}

	private static World world(Element... elements) {
		World w = new World("w");
		for (Element e : elements) w.addElement(e);
		return w;
	}

	private ByteBuffer binary(Path file) throws IOException {
		return ByteBuffer.wrap(Files.readAllBytes(file)).order(ByteOrder.LITTLE_ENDIAN);
	}

	@Test
	public void testTheBinaryFile() throws IOException {
		Path f = file("tri.stl");
		new StlModelWriter().write(world(triangle("t", 1, 2, 3)), f, new SaveOptions());
		ByteBuffer b = binary(f);
		assertEquals("80 + 4 + 50", 134, b.capacity());
		assertFalse("not mistaken for a text", new String(b.array(), 0, 5, StandardCharsets.US_ASCII).equalsIgnoreCase("solid"));
		assertEquals(1, b.getInt(80));
		assertEquals("the normal: +z", 1, b.getFloat(84 + 8), 0);
		assertEquals(1, b.getFloat(84 + 12), 0); // the first corner x
		assertEquals(2, b.getFloat(84 + 16), 0);
		assertEquals(3, b.getFloat(84 + 20), 0);
		assertEquals("the attribute", 0, b.getShort(84 + 48));
	}

	@Test
	public void testTheAsciiFile() throws IOException {
		Path f = file("tri.stl");
		new StlModelWriter(UpAxis.Z_UP, true).write(world(triangle("t", 1, 2, 3)), f, new SaveOptions());
		String text = Files.readString(f);
		assertTrue(text, text.startsWith("solid tri\n"));
		assertTrue(text, text.contains("facet normal 0.0 0.0 1.0\n"));
		assertTrue(text, text.contains("vertex 1.0 2.0 3.0\n"));
		assertTrue(text, text.trim().endsWith("endsolid tri"));
	}

	@Test
	public void testTransformationsAreAppliedAndSubElementsWritten() throws IOException {
		Element parent = triangle("parent", 0, 0, 0);
		parent.setTransformation(new Transformation(new Translation(new Vector3(10, 0, 0))));
		Element child = triangle("child", 0, 0, 0);
		child.setTransformation(new Transformation(new Scaling(2)));
		parent.addElement(child);
		Path f = file("t.stl");
		new StlModelWriter().write(world(parent), f, new SaveOptions());
		ByteBuffer b = binary(f);
		assertEquals(2, b.getInt(80));
		assertEquals("the parent moved by 10", 10, b.getFloat(84 + 12), 0);
		// The child: scaled by 2 in the frame of its parent, which moves by 10
		assertEquals(10, b.getFloat(84 + 50 + 12), 0);
		assertEquals(12, b.getFloat(84 + 50 + 24), 0);
	}

	@Test
	public void testAMirrorKeepsTheFacesCounterClockwise() throws IOException {
		Element e = triangle("m", 0, 0, 0);
		e.setTransformation(new Transformation(new Scaling(-1, 1, 1)));
		Path f = file("m.stl");
		new StlModelWriter().write(world(e), f, new SaveOptions());
		assertEquals("still +z", 1, binary(f).getFloat(84 + 8), 0);
	}

	@Test
	public void testYUpWritesTheCoordinatesTurned() throws IOException {
		Path f = file("y.stl");
		new StlModelWriter(UpAxis.Y_UP, false).write(world(triangle("t", 1, 2, 3)), f, new SaveOptions());
		ByteBuffer b = binary(f);
		// (x, y, z) of the engine is (x, z, -y) in the file
		assertEquals(1, b.getFloat(84 + 12), 0);
		assertEquals(3, b.getFloat(84 + 16), 0);
		assertEquals(-2, b.getFloat(84 + 20), 0);
	}

	@Test
	public void testAStreamCanBeWritten() throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		new StlModelWriter().write(world(tetrahedron()), out, null);
		assertEquals(84 + 4 * 50, out.size());
		ModelDocument back = new StlModelReader().read(new ByteArrayInputStream(out.toByteArray()), null);
		assertEquals(4, back.getWorld().getElement(0).getNbTriangles());
	}

	@Test
	public void testAWorldWithoutTriangleIsRefused() throws IOException {
		try {
			new StlModelWriter().write(world(new Element("empty")), file("e.stl"), new SaveOptions());
			fail("empty");
		} catch (ModelIOException e) {
			assertTrue(e.getMessage(), e.getMessage().contains("no triangle"));
		}
		assertFalse("nothing written", Files.exists(file("e.stl")));
	}

	@Test(expected = NoSuchFileException.class)
	public void testAMissingFolderIsRefused() throws IOException {
		new StlModelWriter().write(world(tetrahedron()), file("nowhere").resolve("t.stl"), new SaveOptions());
	}

	@Test
	public void testNoTemporaryFileIsLeft() throws IOException {
		new StlModelWriter().write(world(tetrahedron()), file("t.stl"), new SaveOptions());
		assertEquals(1, temp.getRoot().list().length);
	}

	@Test
	public void testBinaryRoundTrip() throws IOException {
		roundTrip(new StlModelWriter(), new StlModelReader());
	}

	@Test
	public void testAsciiRoundTrip() throws IOException {
		roundTrip(new StlModelWriter(UpAxis.Z_UP, true), new StlModelReader());
	}

	@Test
	public void testYUpRoundTrip() throws IOException {
		roundTrip(new StlModelWriter(UpAxis.Y_UP, false), new StlModelReader(UpAxis.Y_UP));
	}

	private void roundTrip(StlModelWriter writer, StlModelReader reader) throws IOException {
		Element moved = tetrahedron();
		moved.setTransformation(new Transformation(new Translation(new Vector3(0.1f, -2.5f, 3.75f))));
		Path f = file("round.stl");
		writer.write(world(moved), f, new SaveOptions());
		Element back = reader.read(f).getWorld().getElement(0);

		assertEquals(4, back.getNbTriangles());
		assertEquals("the vertices are welded again", 4, back.getNbVertices());
		assertTrue("a closed surface comes back closed", back.isClosed());
		for (int i = 0; i < 4; i++) {
			Triangle a = moved.getTriangle(i), b = back.getTriangle(i);
			Vertex[] va = { a.getV1(), a.getV2(), a.getV3() }, vb = { b.getV1(), b.getV2(), b.getV3() };
			for (int k = 0; k < 3; k++) {
				Vector4 p = moved.getTransformation().times(va[k].getPos());
				assertEquals(p.getX(), vb[k].getPos().getX(), 1e-6);
				assertEquals(p.getY(), vb[k].getPos().getY(), 1e-6);
				assertEquals(p.getZ(), vb[k].getPos().getZ(), 1e-6);
			}
		}
	}

	@Test
	public void testTheRegistryWritesAndReadsStl() throws IOException {
		Path f = file("registry.stl");
		ModelFiles.save(world(tetrahedron()), f);
		assertEquals(4, ModelFiles.load(f).getWorld().getElement(0).getNbTriangles());
	}

	@Test
	public void testAnObjFileConvertsToStl() throws IOException {
		Path obj = file("t.obj");
		Files.writeString(obj, "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n");
		ModelFiles.save(ModelFiles.load(obj).getWorld(), file("t.stl"));
		assertEquals(1, ModelFiles.load(file("t.stl")).getWorld().getElement(0).getNbTriangles());
	}
}
