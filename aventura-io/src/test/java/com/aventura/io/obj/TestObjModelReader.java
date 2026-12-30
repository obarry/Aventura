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

import static org.junit.Assert.*;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.GZIPOutputStream;

import javax.imageio.ImageIO;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.aventura.io.UpAxis;
import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.model.texture.SurfaceMap;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;

/**
 * Tests of the OBJ reader on small files written by hand: the forms of a face corner, the axes, the objects, the
 * materials, and the files that are refused.
 */
public class TestObjModelReader {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	private final ObjModelReader reader = new ObjModelReader();

	private static InputStream text(String s) {
		return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
	}

	private ModelDocument read(String obj) throws IOException {
		return reader.read(text(obj), null);
	}

	private Path write(String name, String content) throws IOException {
		Path file = temp.getRoot().toPath().resolve(name);
		Files.createDirectories(file.getParent());
		Files.writeString(file, content, StandardCharsets.UTF_8);
		return file;
	}

	private static final String TRIANGLE = "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n";

	@Test
	public void testATriangle() throws IOException {
		ModelDocument doc = read("# a comment\n" + TRIANGLE);
		World world = doc.getWorld();
		assertEquals(1, world.getElements().size());
		Element e = world.getElement(0);
		assertEquals(1, e.getNbTriangles());
		assertEquals(3, e.getVertices().size());
		assertFalse("OBJ does not say that a mesh is closed", e.isClosed());
		assertTrue("both sides are shown", e.getTriangle(0).isRectoVerso());
		assertTrue("no normals: shaded flat", e.getTriangle(0).isTriangleNormal());
		assertTrue(doc.isRead());
		assertNull(doc.getSourceFile());
	}

	@Test
	public void testYIsUpByDefaultAndConvertedToZUp() throws IOException {
		// The point (1, 2, 3) of a file whose Y is up is at x = 1, y = -3 (the depth axis reversed), z = 2 (up) in the engine
		Vertex v = read("v 1 2 3\nv 0 0 0\nv 1 0 0\nf 1 2 3\n").getWorld().getElement(0).getVertex(0);
		assertEquals(1, v.getPos().getX(), 0);
		assertEquals(-3, v.getPos().getY(), 0);
		assertEquals(2, v.getPos().getZ(), 0);
		assertEquals(1, v.getPos().getW(), 0);
	}

	@Test
	public void testZUpIsLeftAsItIs() throws IOException {
		Vertex v = new ObjModelReader(UpAxis.Z_UP).read(text("v 1 2 3\nv 0 0 0\nv 1 0 0\nf 1 2 3\n"), null).getWorld()
				.getElement(0).getVertex(0);
		assertEquals(1, v.getPos().getX(), 0);
		assertEquals(2, v.getPos().getY(), 0);
		assertEquals(3, v.getPos().getZ(), 0);
	}

	@Test
	public void testNormalsAreConvertedToo() throws IOException {
		// The normal (0, 1, 0), up in the file, is up (0, 0, 1) in the engine
		Element e = read("v 0 0 0\nv 1 0 0\nv 0 0 -1\nvn 0 1 0\nvn 0.01 1 0\nvn 0 1 0.01\nf 1//1 2//2 3//3\n").getWorld().getElement(0);
		Triangle t = e.getTriangle(0);
		assertFalse("the normals of the file are used", t.isTriangleNormal());
		assertEquals(0, e.getVertex(0).getNormal().getX(), 1e-6);
		assertEquals(0, e.getVertex(0).getNormal().getY(), 1e-6);
		assertEquals(1, e.getVertex(0).getNormal().getZ(), 1e-6);
	}

	@Test
	public void testUnnormalizedNormalIsNormalized() throws IOException {
		Element e = new ObjModelReader(UpAxis.Z_UP)
				.read(text("v 0 0 0\nv 1 0 0\nv 0 1 0\nvn 0 0 5\nvn 0.05 0 5\nvn 0 0.05 5\nf 1//1 2//2 3//3\n"), null).getWorld().getElement(0);
		assertEquals(1, e.getVertex(0).getNormal().getZ(), 1e-6);
	}

	@Test
	public void testFacesWithOneNormalAreFlatAndShareTheirVertices() throws IOException {
		// Two triangles of a square, "flat shaded": one normal per face, as Blender writes a model without smoothing
		ModelDocument d = read("v 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0\nvn 0 0 1\nf 1//1 2//1 3//1\nf 1//1 3//1 4//1\n");
		Element e = d.getWorld().getElement(0);
		assertEquals("one Vertex per position, not per corner", 4, e.getNbVertices());
		assertTrue(e.getTriangle(0).isTriangleNormal());
		assertTrue(e.getTriangle(1).isTriangleNormal());
		assertNull(e.getVertex(0).getNormal());
		assertTrue("no warning about smoothing groups: the file gives the normals", d.getWarnings().isEmpty());
	}

	@Test
	public void testEqualNormalsWrittenForEachCornerShareTheVertices() throws IOException {
		// A smooth square, as 3ds Max writes it: one "vn" for each corner of each triangle, the same numbers for a position
		ModelDocument d = read("v 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0\n"
				+ "vn 0 0 1\nvn 0.1 0 0.99\nvn 0 0.1 0.99\n"   // the first triangle: 1 2 3
				+ "vn 0 0 1\nvn 0 0.1 0.99\nvn -0.1 0 0.99\n"  // the second one: 1 3 4
				+ "f 1//1 2//2 3//3\nf 1//4 3//5 4//6\n");
		Element e = d.getWorld().getElement(0);
		assertEquals("4 positions, 4 normals that differ: 4 Vertices, not 6", 4, e.getNbVertices());
		assertSame(e.getTriangle(0).getV1(), e.getTriangle(1).getV1());
		assertSame(e.getTriangle(0).getV3(), e.getTriangle(1).getV2());
		assertFalse(e.getTriangle(0).isTriangleNormal());
	}

	@Test
	public void testAFaceWithOneNormalPointingBackIsKeptSmooth() throws IOException {
		// The normal (0, 0, -1) is on the clockwise side of the corners: the file means it, it is not replaced
		Element e = read("v 0 0 0\nv 1 0 0\nv 0 1 0\nvn 0 0 -1\nf 1//1 2//1 3//1\n").getWorld().getElement(0);
		assertFalse(e.getTriangle(0).isTriangleNormal());
		assertNotNull(e.getVertex(0).getNormal());
	}

	private static final String TETRAHEDRON = "v 0 0 0\nv 1 0 0\nv 0 1 0\nv 0 0 1\n";

	@Test
	public void testAClosedSurfaceSeenFromOutsideIsAClosedElement() throws IOException {
		// Counter-clockwise from outside: the bottom (0 1 0 / 1 0 0 / 0 0 0 seen from -z), and the three others
		Element e = read(TETRAHEDRON + "f 1 3 2\nf 1 2 4\nf 2 3 4\nf 3 1 4\n").getWorld().getElement(0);
		assertTrue(e.isClosed());
		for (int i = 0; i < e.getNbTriangles(); i++) {
			assertFalse("back faces can be left out", e.getTriangle(i).isRectoVerso());
		}
	}

	@Test
	public void testAClosedSurfaceTurnedInsideOutStaysOpen() throws IOException {
		Element e = read(TETRAHEDRON + "f 1 2 3\nf 1 4 2\nf 2 4 3\nf 3 4 1\n").getWorld().getElement(0);
		assertFalse(e.isClosed());
		assertTrue(e.getTriangle(0).isRectoVerso());
	}

	@Test
	public void testAnOpenSurfaceStaysOpen() throws IOException {
		Element e = read(TETRAHEDRON + "f 1 3 2\nf 1 2 4\nf 2 3 4\n").getWorld().getElement(0);
		assertFalse(e.isClosed());
		assertTrue(e.getTriangle(0).isRectoVerso());
	}

	@Test
	public void testEachObjectIsJudgedOnItsOwn() throws IOException {
		// A closed object, then a single triangle
		ModelDocument d = read(TETRAHEDRON + "o box\nf 1 3 2\nf 1 2 4\nf 2 3 4\nf 3 1 4\no sheet\nf 1 2 3\n");
		assertTrue(d.getWorld().getElement(0).isClosed());
		assertFalse(d.getWorld().getElement(1).isClosed());
	}

	@Test
	public void testTheFormsOfAFaceCorner() throws IOException {
		String file = "v 0 0 0\nv 1 0 0\nv 0 1 0\nvt 0 0\nvt 1 0\nvt 0 1\nvn 0 0 1\n";
		for (String face : List.of("f 1 2 3", "f 1/1 2/2 3/3", "f 1//1 2//1 3//1", "f 1/1/1 2/2/1 3/3/1")) {
			Triangle t = read(file + face + "\n").getWorld().getElement(0).getTriangle(0);
			assertNotNull(face, t);
		}
	}

	@Test
	public void testNegativeIndicesCountBackFromTheLastVertex() throws IOException {
		Element e = read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf -3 -2 -1\n").getWorld().getElement(0);
		assertSame(e.getVertex(0), e.getTriangle(0).getV1());
		assertSame(e.getVertex(2), e.getTriangle(0).getV3());
	}

	@Test
	public void testAQuadIsTwoTriangles() throws IOException {
		Element e = read("v 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0\nf 1 2 3 4\n").getWorld().getElement(0);
		assertEquals(2, e.getNbTriangles());
		assertEquals("the vertices are shared", 4, e.getVertices().size());
	}

	@Test
	public void testVerticesAreSharedByTheFacesThatSayTheSameNormal() throws IOException {
		Element e = read("v 0 0 0\nv 1 0 0\nv 0 1 0\nv 1 1 0\nvn 0 0 1\nf 1//1 2//1 3//1\nf 2//1 4//1 3//1\n").getWorld()
				.getElement(0);
		assertEquals(4, e.getVertices().size());
		assertSame(e.getTriangle(0).getV2(), e.getTriangle(1).getV1());
	}

	@Test
	public void testTheSameVertexWithTwoNormalsIsTwoVertices() throws IOException {
		// A cube corner: one position, three normals
		Element e = read("v 0 0 0\nv 1 0 0\nv 0 1 0\nvn 0 0 1\nvn 0 1 0\nf 1//1 2//1 3//1\nf 1//2 2//2 3//2\n").getWorld()
				.getElement(0);
		assertEquals(6, e.getVertices().size());
	}

	@Test
	public void testObjectsAndGroupsAreElements() throws IOException {
		World w = read("v 0 0 0\nv 1 0 0\nv 0 1 0\no Wheel\nf 1 2 3\ng Axle\nf 1 2 3\ng Axle\nf 3 2 1\n").getWorld();
		assertEquals(3, w.getElements().size());
		assertEquals("Wheel", w.getElement(0).getName());
		assertEquals("Axle", w.getElement(1).getName());
		assertEquals("a name is not made unique, nor numbered", "Axle", w.getElement(2).getName());
	}

	@Test
	public void testFacesWithoutAnObjectGoInOneNamedAfterTheFile() throws IOException {
		Path file = write("chair.obj", TRIANGLE);
		World w = reader.read(file).getWorld();
		assertEquals("chair", w.getName());
		assertEquals("chair", w.getElement(0).getName());
		assertEquals(file.toAbsolutePath().normalize(), reader.read(file).getSourceFile());
	}

	@Test
	public void testVertexColors() throws IOException {
		Element e = read("v 0 0 0 1 0 0\nv 1 0 0 0 1 0\nv 0 1 0 0 0 1\nf 1 2 3\n").getWorld().getElement(0);
		assertEquals(Color.RED, e.getVertex(0).getColor());
		assertEquals(Color.BLUE, e.getVertex(2).getColor());
	}

	@Test
	public void testALineThatContinuesOnTheNextOne() throws IOException {
		Element e = read("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 \\\n 2 \\\n 3\n").getWorld().getElement(0);
		assertEquals(1, e.getNbTriangles());
	}

	@Test
	public void testWhatIsLeftOutIsToldInTheWarnings() throws IOException {
		ModelDocument doc = read(TRIANGLE + "l 1 2\nl 2 3\np 1\ns 1\n");
		String warnings = String.join("\n", doc.getWarnings());
		assertTrue(warnings, warnings.contains("2 'l' statements ignored"));
		assertTrue(warnings, warnings.contains("1 'p' statement ignored"));
		assertTrue(warnings, warnings.contains("smoothing groups"));
	}

	@Test
	public void testATriangleWithoutAreaIsLeftOut() throws IOException {
		ModelDocument doc = read("v 0 0 0\nv 1 0 0\nv 2 0 0\nv 0 1 0\nf 1 2 3\nf 1 2 4\n");
		assertEquals(1, doc.getWorld().getElement(0).getNbTriangles());
		assertTrue(String.join("\n", doc.getWarnings()), String.join("\n", doc.getWarnings()).contains("without area"));
	}

	@Test
	public void testGzipIsRecognizedByItsFirstBytes() throws IOException {
		ByteArrayOutputStream packed = new ByteArrayOutputStream();
		try (GZIPOutputStream gzip = new GZIPOutputStream(packed)) {
			gzip.write(TRIANGLE.getBytes(StandardCharsets.UTF_8));
		}
		Path file = temp.getRoot().toPath().resolve("packed.obj");
		Files.write(file, packed.toByteArray());
		assertEquals(1, reader.read(file).getWorld().getElement(0).getNbTriangles());
	}

	// ---------- materials ----------

	private void image(String name) throws IOException {
		File file = new File(temp.getRoot(), name);
		file.getParentFile().mkdirs();
		BufferedImage image = new BufferedImage(4, 2, BufferedImage.TYPE_INT_RGB);
		image.setRGB(0, 0, 0xFF0000); // the top left texel
		ImageIO.write(image, "png", file);
	}

	@Test
	public void testTheMaterialsGiveTheColorsAndTheSpecular() throws IOException {
		write("m.mtl", "newmtl red\nKd 1 0 0\nKs 0.5 0.5 0.5\nNs 32\nKe 0 0.25 0\nnewmtl blue\nKd 0 0 1\n");
		Path file = write("m.obj", "mtllib m.mtl\nv 0 0 0\nv 1 0 0\nv 0 1 0\nusemtl red\nf 1 2 3\nusemtl blue\nf 3 2 1\n");
		ModelDocument doc = reader.read(file);
		Element e = doc.getWorld().getElement(0);
		assertEquals(Color.RED, e.getTriangle(0).getColor());
		assertEquals(Color.BLUE, e.getTriangle(1).getColor());
		assertEquals(new Color(0.5f, 0.5f, 0.5f), e.getSpecularColor());
		assertEquals(32, e.getSpecularExp(), 0);
		assertEquals(new Color(0f, 0.25f, 0f), e.getTriangle(0).getEmissionColor());
		assertNull(e.getTriangle(1).getEmissionColor());
		assertTrue(doc.getWarnings().toString(), doc.getWarnings().isEmpty());
	}

	@Test
	public void testATextureIsReadRepeatedWithTheOriginOfTheCoordinatesAtTheBottom() throws IOException {
		image("textures/wall.png");
		write("m.mtl", "newmtl wall\nKd 1 1 1\nmap_Kd textures/wall.png\n");
		Path file = write("m.obj", "mtllib m.mtl\nv 0 0 0\nv 1 0 0\nv 0 1 0\nvt 0 0\nvt 1 0\nvt 0 1\nusemtl wall\nf 1/1 2/2 3/3\n");
		Triangle t = reader.read(file).getWorld().getElement(0).getTriangle(0);
		Texture texture = t.getTexture();
		assertNotNull(texture);
		assertEquals(SurfaceMap.WrapMode.REPEAT, texture.getWrapMode());
		assertEquals(temp.getRoot().toPath().resolve("textures/wall.png").toAbsolutePath().normalize(),
				texture.getSourceFile().toPath().toAbsolutePath().normalize());
		// v = 0 is the bottom of the image: the engine's t = 1, the bottom row
		assertEquals(0, t.getTexVec1().getX(), 0);
		assertEquals(1, t.getTexVec1().getY(), 0);
		assertEquals("v = 1 is the top of the image: t = 0", 0, t.getTexVec3().getY(), 0);
		assertNull("a textured face has no color of its own", t.getColor());
	}

	@Test
	public void testTheSameImageIsOneTexture() throws IOException {
		image("wall.png");
		write("m.mtl", "newmtl a\nmap_Kd wall.png\nnewmtl b\nmap_Kd -s 2 2 1 wall.png\n");
		Path file = write("m.obj",
				"mtllib m.mtl\nv 0 0 0\nv 1 0 0\nv 0 1 0\nvt 0 0\nvt 1 0\nvt 0 1\nusemtl a\nf 1/1 2/2 3/3\nusemtl b\nf 1/1 2/2 3/3\n");
		Element e = reader.read(file).getWorld().getElement(0);
		assertSame(e.getTriangle(0).getTexture(), e.getTriangle(1).getTexture());
	}

	@Test
	public void testMissingTextureAndLibraryAreWarningsNotErrors() throws IOException {
		write("m.mtl", "newmtl wall\nKd 0 1 0\nmap_Kd gone.png\n");
		Path file = write("m.obj",
				"mtllib m.mtl other.mtl\nv 0 0 0\nv 1 0 0\nv 0 1 0\nvt 0 0\nvt 1 0\nvt 0 1\nusemtl wall\nf 1/1 2/2 3/3\nusemtl nothing\nf 1 2 3\n");
		ModelDocument doc = reader.read(file);
		String warnings = String.join("\n", doc.getWarnings());
		assertTrue(warnings, warnings.contains("gone.png"));
		assertTrue(warnings, warnings.contains("other.mtl"));
		assertTrue(warnings, warnings.contains("'nothing' is not defined"));
		// The geometry is there, with the color of the material: the image only is missing
		Element e = doc.getWorld().getElement(0);
		assertEquals(2, e.getNbTriangles());
		assertNull(e.getTriangle(0).getTexture());
		assertEquals(Color.GREEN, e.getTriangle(0).getColor());
	}

	@Test
	public void testADoubledBackslashInAMapPathIsOneSeparator() throws IOException {
		// "map_Kd Texture\\wall.png" (two backslashes), as Blender 2.82 wrote the library of a model found on the web
		image("Texture/wall.png");
		write("m.mtl", "newmtl wall.png\nKd 0.8 0.8 0.8\nmap_Kd Texture\\\\wall.png\n");
		Path file = write("m.obj", "mtllib m.mtl\no tree\nv 0 0 0\nv 1 0 0\nv 0 1 0\nvt 0 0\nvt 1 0\nvt 0 1\nusemtl wall.png\nf 1/1 2/2 3/3\n");
		ModelDocument doc = reader.read(file);
		assertNotNull(doc.getWorld().getElement(0).getTriangle(0).getTexture());
		assertTrue(doc.getWarnings().toString(), doc.getWarnings().isEmpty());
	}

	@Test
	public void testMaterialLibraryWithWindowsPathsAndAnUnreadableColor() throws IOException {
		image("tex/wall.png");
		write("m.mtl", "newmtl wall\r\nKd xyz 1 1 1 1\r\nKs 0.2\r\nmap_Kd tex\\wall.png\r\n");
		Path file = write("m.obj", "mtllib m.mtl\r\nv 0 0 0\r\nv 1 0 0\r\nv 0 1 0\r\nvt 0 0\r\nvt 1 0\r\nvt 0 1\r\nusemtl wall\r\nf 1/1 2/2 3/3\r\n");
		ModelDocument doc = reader.read(file);
		assertNotNull(doc.getWorld().getElement(0).getTriangle(0).getTexture());
		assertEquals("a single number is a gray", new Color(0.2f, 0.2f, 0.2f), doc.getWorld().getElement(0).getSpecularColor());
		assertTrue(doc.getWarnings().toString(), String.join("\n", doc.getWarnings()).contains("'xyz 1 1 1 1'"));
	}

	@Test
	public void testAStreamWithoutFolderIgnoresTheLibrary() throws IOException {
		ModelDocument doc = read("mtllib m.mtl\n" + TRIANGLE);
		assertTrue(String.join("\n", doc.getWarnings()), String.join("\n", doc.getWarnings()).contains("stream"));
	}

	// ---------- files that are refused ----------

	private void refused(String obj, String... expected) throws IOException {
		try {
			read(obj);
			fail("this file must be refused:\n" + obj);
		} catch (ModelIOException e) {
			for (String s : expected) assertTrue(e.getMessage(), e.getMessage().contains(s));
		}
	}

	@Test
	public void testRefusedFiles() throws IOException {
		refused("this is not a model\njust text\n", "no face found");
		refused("v 0 0 0\nv 1 0 0\n", "no face found");
		refused("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 4\n", "line 4", "vertex index 4 does not exist", "3 defined");
		refused("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 0\n", "line 4", "index 0");
		refused("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 -4\n", "line 4");
		refused("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2\n", "line 4", "at least 3");
		refused("v 0 0 zero\n", "line 1", "'zero' is not a number");
		refused("v 0 0\n", "line 1", "'v' needs 3 numbers");
		refused("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1/x 2 3\n", "line 4", "'x'");
		refused("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1/1 2 3\n", "line 4", "texture coordinate index 1 does not exist");
		refused("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1//1 2 3\n", "line 4", "normal index 1 does not exist");
		refused("v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1/1/1/1 2 3\n", "line 4", "not a face vertex");
		refused("v NaN 0 0\n", "line 1");
	}

	@Test
	public void testTheMessageNamesTheFile() throws IOException {
		Path file = write("broken.obj", "v 0 0 0\nf 1 2 3\n");
		try {
			reader.read(file);
			fail("refused");
		} catch (ModelIOException e) {
			assertTrue(e.getMessage(), e.getMessage().startsWith("broken.obj: line 2: "));
		}
	}
}
