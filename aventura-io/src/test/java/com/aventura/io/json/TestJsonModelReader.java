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

import static org.junit.Assert.*;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;

import javax.imageio.ImageIO;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.aventura.io.FormatVersion;
import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.model.world.Element;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;

/**
 * Tests of JsonModelReader on files written by hand: what it reads, what it refuses (with a message that says where),
 * and what it reports as warnings.
 */
public class TestJsonModelReader {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	private final JsonModelReader reader = new JsonModelReader();

	/** A file with one element of one triangle; the world entry is given, with ' for " */
	private static String file(String version, String world) {
		return ("{ 'format': 'AVENTURA3D', 'version': '" + version + "', 'generator': 'by hand', 'world': " + world + " }")
				.replace('\'', '"');
	}

	private static final String TRIANGLE = "{ 'name': 'tri', 'color': '#FF0000', 'vertices': ["
			+ " { 'pos': [0, 0, 0], 'normal': [0, 0, 1] }, { 'pos': [1, 0, 0], 'normal': [0, 0, 1] },"
			+ " { 'pos': [0, 1, 0], 'normal': [0, 0, 1] } ], 'triangles': [ { 'v': [0, 1, 2] } ] }";

	private static String world(String element) {
		return "{ 'name': 'hand', 'elements': [ " + element + " ] }";
	}

	private Path write(String name, String text) throws IOException {
		Path p = temp.getRoot().toPath().resolve(name);
		Files.writeString(p, text);
		return p;
	}

	private ModelIOException refused(String text) throws IOException {
		try {
			reader.read(write("refused.av3d", text));
		} catch (ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().startsWith("refused.av3d: "));
			return expected;
		}
		fail("should be refused: " + text);
		return null;
	}

	private static void assertContains(ModelIOException e, String part) {
		assertTrue(e.getMessage(), e.getMessage().contains(part));
	}

	@Test
	public void testReadAFileWrittenByHand() throws IOException {
		Path p = write("hand.av3d", file("1.0", world(TRIANGLE)));
		ModelDocument doc = reader.read(p);
		assertEquals(p.toAbsolutePath().normalize(), doc.getSourceFile());
		assertEquals(new FormatVersion(1, 0), doc.getSourceVersion());
		assertEquals("by hand", doc.getGenerator());
		assertTrue(doc.getWarnings().toString(), doc.getWarnings().isEmpty());

		World world = doc.getWorld();
		assertEquals("hand", world.getName());
		Element tri = world.getElement(0);
		assertEquals("tri", tri.getName()); // as written: the reader adds no number to it
		assertEquals(Color.RED, tri.getColor());
		assertEquals(3, tri.getNbVertices());
		Triangle t = tri.getTriangle(0);
		assertSame(tri.getVertex(1), t.getV2()); // the vertices of the triangle are those of the element
		assertFalse(t.isTriangleNormal());
	}

	@Test
	public void testNotJson() throws IOException {
		assertContains(refused("not json at all"), "not a valid JSON text");
		assertContains(refused("{ \"format\": \"AVENTURA3D\", } "), "not a valid JSON text");
		assertContains(refused("{ // a comment\n \"format\": \"AVENTURA3D\" }"), "not a valid JSON text");
	}

	@Test
	public void testNotAModel() throws IOException {
		assertContains(refused("[1, 2, 3]"), "not an Aventura 3D model");
		assertContains(refused("{ \"name\": \"another application\" }"), "not an Aventura 3D model");
		assertContains(refused("{ \"format\": \"GLTF\", \"version\": \"1.0\" }"), "not an Aventura 3D model");
	}

	@Test
	public void testVersions() throws IOException {
		assertContains(refused(file("2.0", world(TRIANGLE))), "format 2.0");
		assertContains(refused(file("2.0", world(TRIANGLE))), "more recent program");
		assertContains(refused(file("0.9", world(TRIANGLE))), "format 0.9");
		assertContains(refused(file("1", world(TRIANGLE))), "Not a format version");
		assertContains(refused(file("1.0", world(TRIANGLE)).replace("\"version\": \"1.0\", ", "")), "no \"version\"");

		// A newer minor version is read, with a warning
		ModelDocument doc = reader.read(write("newer.av3d", file("1.3", world(TRIANGLE))));
		assertEquals(new FormatVersion(1, 3), doc.getSourceVersion());
		assertEquals(1, doc.getWarnings().size());
		assertTrue(doc.getWarnings().get(0), doc.getWarnings().get(0).contains("format 1.3"));
	}

	@Test
	public void testUnknownEntriesReported() throws IOException {
		String element = TRIANGLE.replace("'color'", "'colour'"); // a typo of a person editing the file
		String world = "{ 'camera': { 'fov': 60 }, 'elements': [ " + element + " ] }";
		ModelDocument doc = reader.read(write("unknown.av3d", file("1.0", world)));
		assertEquals(2, doc.getWarnings().size());
		assertTrue(doc.getWarnings().get(0), doc.getWarnings().get(0).contains("\"world.camera\""));
		assertTrue(doc.getWarnings().get(1), doc.getWarnings().get(1).contains("\"world.elements[0].colour\""));
		assertNull(doc.getWorld().getElement(0).getColor()); // the unknown entry was ignored
	}

	@Test
	public void testGeometryChecked() throws IOException {
		ModelIOException e = refused(file("1.0", world(TRIANGLE.replace("'v': [0, 1, 2]", "'v': [0, 1, 3]"))));
		assertContains(e, "element 'tri', triangle 0: vertex index 3 out of range (0 to 2)");
		assertContains(refused(file("1.0", world(TRIANGLE.replace("'v': [0, 1, 2]", "'v': [0, 1]")))), "indices of 3");
		assertContains(refused(file("1.0", world(TRIANGLE.replace("'pos': [1, 0, 0]", "'pos': [1, 0]")))),
				"vertex 1: \"pos\" must have 3 numbers, not 2");
		assertContains(refused(file("1.0", world(TRIANGLE.replace("'name': 'tri',", "'name': 'tri', 'matrix': [1, 0],")))),
				"\"matrix\" must have 16 numbers");
		assertContains(refused(file("1.0", world(TRIANGLE.replace("'pos': [1, 0, 0]", "'pos': [1, 'x', 0]")))),
				"refused.av3d: ");
	}

	@Test
	public void testColorsAndMapsChecked() throws IOException {
		assertContains(refused(file("1.0", world(TRIANGLE.replace("#FF0000", "#F00")))),
				"element 'tri': color: Not a color");
		assertContains(refused(file("1.0", world(TRIANGLE.replace("'name': 'tri',", "'name': 'tri', 'emissionMap': 'm7',")))),
				"emissionMap \"m7\" is not in the maps of the world");
		String world = "{ 'maps': { 'm0': { 'path': 'texture/none.png' } }, 'elements': [ "
				+ TRIANGLE.replace("'name': 'tri',", "'name': 'tri', 'specularMap': 'm0',") + " ] }";
		ModelIOException e = refused(file("1.0", world));
		assertContains(e, "map 'm0': cannot read the image texture/none.png (resolved to ");
		assertContains(e, "texture" + File.separator + "none.png");
		String wrap = "{ 'maps': { 'm0': { 'path': 'a.png', 'wrap': 'TILE' } }, 'elements': [] }";
		assertContains(refused(file("1.0", wrap)), "unknown wrap mode \"TILE\"");
	}

	@Test
	public void testAtmosphereChecked() throws IOException {
		String fog = "{ 'type': 'sphere', 'visibility': 5, 'center': [0, 0, 0], 'radius': 2 }";
		String ok = "{ 'atmosphere': { 'haze': { 'visibility': 80 }, 'fogs': [ " + fog + " ] }, 'elements': [] }";
		assertNotNull(reader.read(write("air.av3d", file("1.1", ok))).getWorld().getAtmosphere().getHaze());

		assertContains(refused(file("1.1", ok.replace("'visibility': 80", "'visibility': 80, 'model': 'CUBIC'"))),
				"world, atmosphere, haze: unknown model \"CUBIC\"");
		assertContains(refused(file("1.1", ok.replace("'visibility': 80", "'visibility': 80, 'startDistance': 90"))),
				"world, atmosphere, haze: The start distance must be in");
		assertContains(refused(file("1.1", ok.replace("'sphere'", "'cloud'"))),
				"world, atmosphere, fog 0: unknown kind of fog \"cloud\"");
		assertContains(refused(file("1.1", ok.replace("'radius': 2", "'radius': 0"))),
				"world, atmosphere, fog 0: The radius of a fog must be greater than 0");
		assertContains(refused(file("1.1", ok.replace("'center': [0, 0, 0]", "'center': [0, 0]"))),
				"\"center\" must have 3 numbers");
	}

	@Test
	public void testNoNormalsComputed() throws IOException {
		String element = TRIANGLE.replace(", 'normal': [0, 0, 1]", "");
		ModelDocument doc = reader.read(write("flat.av3d", file("1.0", world(element))));
		assertTrue(doc.getWarnings().isEmpty());
		Triangle t = doc.getWorld().getElement(0).getTriangle(0);
		assertTrue(t.isTriangleNormal()); // calculateNormals() of a plain Element: flat shading, the face normal
		assertEquals(1f, t.getNormal().getZ(), 1e-6f);

		// A triangle shaded by its vertices, one of which has no normal: all computed again, with a warning
		String some = TRIANGLE.replaceFirst(", 'normal': \\[0, 0, 1\\]", "");
		doc = reader.read(write("some.av3d", file("1.0", world(some))));
		assertEquals(1, doc.getWarnings().size());
		assertTrue(doc.getWorld().getElement(0).getTriangle(0).isTriangleNormal());

		// A vertex without normal that no triangle uses changes nothing: kept as it is, no warning
		String unused = TRIANGLE.replace("'vertices': [", "'vertices': [ { 'pos': [5, 5, 5] },")
				.replace("'v': [0, 1, 2]", "'v': [1, 2, 3]");
		doc = reader.read(write("unused.av3d", file("1.0", world(unused))));
		assertTrue(doc.getWarnings().toString(), doc.getWarnings().isEmpty());
		assertFalse(doc.getWorld().getElement(0).getTriangle(0).isTriangleNormal());
		assertNull(doc.getWorld().getElement(0).getVertex(0).getNormal());
	}

	@Test
	public void testCompressedAndByteOrderMark() throws IOException {
		Path packed = temp.getRoot().toPath().resolve("packed.av3d"); // compressed, whatever the name
		try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(packed))) {
			out.write(file("1.0", world(TRIANGLE)).getBytes(StandardCharsets.UTF_8));
		}
		assertEquals("tri", reader.read(packed).getWorld().getElement(0).getName());

		// The byte order mark a text editor may put at the head of the file
		Path bom = write("bom.av3d", "﻿" + file("1.0", world(TRIANGLE)));
		assertEquals("tri", reader.read(bom).getWorld().getElement(0).getName());
	}

	@Test
	public void testStream() throws IOException {
		byte[] bytes = file("1.0", world(TRIANGLE)).getBytes(StandardCharsets.UTF_8);
		ModelDocument doc = reader.read(new ByteArrayInputStream(bytes), null);
		assertNull(doc.getSourceFile());
		assertTrue(doc.isRead());

		// A relative image cannot be found from a stream without a folder
		String world = "{ 'maps': { 'm0': { 'path': 'a.png' } }, 'elements': [] }";
		try {
			reader.read(new ByteArrayInputStream(file("1.0", world).getBytes(StandardCharsets.UTF_8)), null);
			fail("relative path without folder");
		} catch (ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().startsWith("the stream: map 'm0'"));
		}
	}

	@Test
	public void testMapRead() throws IOException {
		File image = new File(temp.newFolder("texture"), "marble.png");
		ImageIO.write(new BufferedImage(4, 2, BufferedImage.TYPE_INT_RGB), "png", image);
		String world = "{ 'maps': { 'm0': { 'path': 'texture/marble.png', 'name': 'my marble', 'direction': 1,"
				+ " 'wrap': 'REPEAT' } }, 'elements': [ "
				+ TRIANGLE.replace("'v': [0, 1, 2]", "'v': [0, 1, 2], 'texture': { 'ref': 'm0', 'uv': [[0,0],[1,0],[0,1]] }")
				+ " ] }";
		ModelDocument doc = reader.read(write("textured.av3d", file("1.0", world)));
		Triangle t = doc.getWorld().getElement(0).getTriangle(0);
		assertEquals("my marble", t.getTexture().getName());
		assertEquals(1, t.getTexture().getDirection());
		assertEquals(com.aventura.model.texture.SurfaceMap.WrapMode.REPEAT, t.getTexture().getWrapMode());
		assertEquals(image.getAbsoluteFile(), t.getTexture().getSourceFile().getAbsoluteFile());
		assertEquals(1f, t.getTexVec2().getX(), 0f);
	}
}
