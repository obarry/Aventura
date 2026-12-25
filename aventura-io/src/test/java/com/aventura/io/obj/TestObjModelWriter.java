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
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.io.SaveOptions;
import com.aventura.math.transform.Rotation;
import com.aventura.math.transform.Scaling;
import com.aventura.math.transform.Transformation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;

/**
 * Tests of the OBJ writer: the text it writes, the transformations it applies, the materials and the images, and what it
 * refuses. The round trips with the reader are in {@link TestObjRoundTrip}.
 */
public class TestObjModelWriter {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	private final ObjModelWriter writer = new ObjModelWriter();

	private Path folder() {
		return temp.getRoot().toPath();
	}

	/** A triangle in the plane z = 0, flat, of the given Element */
	private static Element triangle(String name, float x, float y, float z) {
		Element e = new Element(name);
		e.setName(name);
		Vertex a = e.createVertex(new Vector4(x, y, z, 1));
		Vertex b = e.createVertex(new Vector4(x + 1, y, z, 1));
		Vertex c = e.createVertex(new Vector4(x, y + 1, z, 1));
		e.addTriangle(new Triangle(a, b, c));
		e.calculateNormals();
		return e;
	}

	private String text(Path file) throws IOException {
		return Files.readString(file, StandardCharsets.UTF_8);
	}

	private Path save(World world, String name, ObjUpAxis up) throws IOException {
		Path file = folder().resolve(name);
		new ObjModelWriter(up).write(world, file, new SaveOptions());
		return file;
	}

	private Path image(String relative) throws IOException {
		File file = new File(temp.getRoot(), relative);
		file.getParentFile().mkdirs();
		BufferedImage image = new BufferedImage(8, 4, BufferedImage.TYPE_INT_RGB);
		image.setRGB(1, 1, 0x996633);
		ImageIO.write(image, "png", file);
		return file.toPath();
	}

	@Test
	public void testTheTextOfAFile() throws IOException {
		World world = new World("w");
		world.addElement(triangle("plate", 1, 2, 3));
		String obj = text(save(world, "plate.obj", ObjUpAxis.Y_UP));
		// Y up in the file: the engine's (x, y, z) is written (x, z, -y)
		assertTrue(obj, obj.contains("mtllib plate.mtl\n"));
		assertTrue(obj, obj.contains("o plate\n"));
		assertTrue(obj, obj.contains("v 1 3 -2\nv 2 3 -2\nv 1 3 -3\n"));
		// The normal of the face (the engine's +z, the file's +y), once for the three corners
		assertTrue(obj, obj.contains("vn 0 1 0\n"));
		assertTrue(obj, obj.contains("f 1//1 2//1 3//1\n"));
		assertEquals("only one normal", obj.indexOf("vn "), obj.lastIndexOf("vn "));
	}

	@Test
	public void testZUpWritesTheCoordinatesAsTheyAre() throws IOException {
		World world = new World("w");
		world.addElement(triangle("plate", 1, 2, 3));
		String obj = text(save(world, "plate.obj", ObjUpAxis.Z_UP));
		assertTrue(obj, obj.contains("v 1 2 3\nv 2 2 3\nv 1 3 3\n"));
		assertTrue(obj, obj.contains("vn 0 0 1\n"));
	}

	@Test
	public void testNumbersAreWrittenWithoutAnExponent() throws IOException {
		assertEquals("0", ObjExporter.fmt(0f));
		assertEquals("0", ObjExporter.fmt(-0f));
		assertEquals("1", ObjExporter.fmt(1f));
		assertEquals("-2.5", ObjExporter.fmt(-2.5f));
		assertEquals("0.00001", ObjExporter.fmt(1e-5f));
		assertEquals("12000000", ObjExporter.fmt(1.2e7f));
		assertEquals("0.1", ObjExporter.fmt(0.1f));
		assertEquals("a float reads back as itself", 1f / 3f, Float.parseFloat(ObjExporter.fmt(1f / 3f)), 0);
	}

	@Test
	public void testTheMaterialLibrary() throws IOException {
		World world = new World("w");
		Element e = triangle("plate", 0, 0, 0);
		e.setColor(new Color(176, 176, 176));
		e.setSpecularColor(Color.WHITE);
		e.setSpecularExp(20);
		e.setEmissionColor(new Color(0, 255, 0));
		world.addElement(e);
		Path file = save(world, "plate.obj", ObjUpAxis.Y_UP);
		String mtl = text(folder().resolve("plate.mtl"));
		assertTrue(mtl, mtl.contains("newmtl color_b0b0b0\n"));
		assertTrue(mtl, mtl.contains("Kd " + 176 / 255f + " " + 176 / 255f + " " + 176 / 255f + "\n"));
		assertTrue(mtl, mtl.contains("Ks 1 1 1\nNs 20\n"));
		assertTrue(mtl, mtl.contains("Ke 0 1 0\n"));
		assertTrue(mtl, mtl.contains("illum 2\n"));
		assertTrue(text(file), text(file).contains("usemtl color_b0b0b0\n"));
	}

	@Test
	public void testTheColorOfATriangleBeatsTheOneOfItsElementWhichBeatsTheOneOfItsParent() throws IOException {
		World world = new World("w");
		world.setColor(Color.WHITE);
		Element parent = new Element("parent");
		parent.setName("parent");
		parent.setColor(Color.RED);
		Element child = triangle("child", 0, 0, 0);
		Element grandChild = triangle("grandchild", 5, 0, 0);
		grandChild.setColor(Color.BLUE);
		Element special = triangle("special", 9, 0, 0);
		special.getTriangle(0).setColor(Color.GREEN);
		parent.addElement(child);
		child.addElement(grandChild);
		parent.addElement(special);
		world.addElement(parent);
		Path file = save(world, "tree.obj", ObjUpAxis.Y_UP);
		String obj = text(file);
		// The parent has no triangle: it is not an object. The child inherits the red of the parent
		assertFalse(obj, obj.contains("o parent"));
		assertTrue(obj, obj.indexOf("o child") < obj.indexOf("usemtl color_ff0000"));
		assertTrue(obj, obj.contains("usemtl color_0000ff"));
		assertTrue(obj, obj.contains("usemtl color_00ff00"));
		String mtl = text(folder().resolve("tree.mtl"));
		assertEquals("three materials", 3, mtl.split("newmtl", -1).length - 1);
	}

	@Test
	public void testTheTrianglesOfAnElementAreGroupedByMaterial() throws IOException {
		World world = new World("w");
		Element e = new Element("two");
		e.setName("two");
		Vertex a = e.createVertex(new Vector4(0, 0, 0, 1)), b = e.createVertex(new Vector4(1, 0, 0, 1)),
				c = e.createVertex(new Vector4(0, 1, 0, 1)), d = e.createVertex(new Vector4(1, 1, 0, 1));
		Triangle red = new Triangle(a, b, c), blue = new Triangle(b, d, c), red2 = new Triangle(a, d, c);
		red.setColor(Color.RED);
		blue.setColor(Color.BLUE);
		red2.setColor(Color.RED);
		e.addTriangle(red);
		e.addTriangle(blue);
		e.addTriangle(red2);
		e.calculateNormals();
		world.addElement(e);
		String obj = text(save(world, "two.obj", ObjUpAxis.Y_UP));
		assertEquals("one usemtl per color, not per triangle", 2, obj.split("usemtl", -1).length - 1);
	}

	@Test
	public void testTheTransformationsOfTheTreeAreApplied() throws IOException {
		World world = new World("w");
		Element parent = new Element("parent");
		parent.setName("parent");
		parent.setTransformation(new Transformation(new Translation(new Vector3(10, 0, 0))));
		Element child = triangle("child", 0, 0, 0);
		child.setTransformation(new Transformation(new Scaling(2)));
		parent.addElement(child);
		world.addElement(parent);
		String obj = text(save(world, "t.obj", ObjUpAxis.Z_UP));
		// The scaling, then the translation of the parent: (0, 0, 0), (2, 0, 0), (0, 2, 0) become x + 10
		assertTrue(obj, obj.contains("v 10 0 0\nv 12 0 0\nv 10 2 0\n"));
	}

	@Test
	public void testNormalsFollowTheRotationOfTheirElement() throws IOException {
		World world = new World("w");
		Element e = new Element("round");
		e.setName("round");
		Vertex a = e.createVertex(new Vector4(0, 0, 0, 1)), b = e.createVertex(new Vector4(1, 0, 0, 1)),
				c = e.createVertex(new Vector4(0, 1, 0, 1));
		for (Vertex v : List.of(a, b, c)) v.setNormal(new Vector3(0, 0, 1)); // smooth: the normal of the vertices
		e.addTriangle(new Triangle(a, b, c));
		// A quarter turn around x: the normal +z of the engine becomes -y
		e.setTransformation(new Transformation(new Rotation((float) (Math.PI / 2), new Vector3(1, 0, 0))));
		world.addElement(e);
		String obj = text(save(world, "r.obj", ObjUpAxis.Z_UP));
		String normal = obj.lines().filter(l -> l.startsWith("vn ")).findFirst().orElseThrow();
		String[] n = normal.split(" ");
		assertEquals(0, Float.parseFloat(n[1]), 1e-6);
		assertEquals(-1, Float.parseFloat(n[2]), 1e-6);
		assertEquals(0, Float.parseFloat(n[3]), 1e-6);
	}

	@Test
	public void testTheIndicesGoOnFromObjectToObject() throws IOException {
		World world = new World("w");
		world.addElement(triangle("first", 0, 0, 0));
		world.addElement(triangle("second", 5, 0, 0));
		String obj = text(save(world, "two.obj", ObjUpAxis.Z_UP));
		assertTrue(obj, obj.contains("f 1//1 2//1 3//1\n"));
		assertTrue(obj, obj.contains("f 4//2 5//2 6//2\n"));
	}

	@Test
	public void testAMirrorKeepsTheFacesCounterClockwise() throws IOException {
		World world = new World("w");
		Element e = triangle("mirrored", 0, 0, 0);
		e.setTransformation(new Transformation(new Scaling(-1, 1, 1)));
		world.addElement(e);
		String obj = text(save(world, "m.obj", ObjUpAxis.Z_UP));
		// The vertices (0,0,0), (1,0,0), (0,1,0) are at x = 0, -1, 0: written as 1, 3, 2 so that the face goes on facing +z
		assertTrue(obj, obj.contains("f 1//1 2//1 3//1\n"));
		assertTrue(obj, obj.contains("v 0 0 0\nv 0 1 0\nv -1 0 0\n"));
		assertTrue(obj, obj.contains("vn 0 0 1\n"));
	}

	// ---------- images ----------

	@Test
	public void testAnImageIsReferredToByAPathRelativeToTheModel() throws IOException {
		image("textures/wall.png");
		Texture wall = new Texture(folder().resolve("textures/wall.png").toString());
		World world = new World("w");
		Element e = triangle("wall", 0, 0, 0);
		e.getTriangle(0).setTexture(wall, new Vector4(0, 0, 0, 1), new Vector4(1, 0, 0, 1), new Vector4(0, 1, 0, 1));
		world.addElement(e);
		Path file = folder().resolve("models").resolve("wall.obj");
		Files.createDirectories(file.getParent());
		writer.write(world, file, new SaveOptions());
		String mtl = text(folder().resolve("models").resolve("wall.mtl"));
		assertTrue(mtl, mtl.contains("map_Kd ../textures/wall.png\n"));
		assertTrue(mtl, mtl.contains("newmtl tex_wall\n"));
		// The origin of the texture coordinates is the bottom left corner of the image: v = 1 - t
		String obj = text(file);
		assertTrue(obj, obj.contains("vt 0 1\nvt 1 1\nvt 0 0\n"));
		assertTrue(obj, obj.contains("f 1/1/1 2/2/1 3/3/1\n"));
	}

	@Test
	public void testATextureReadWithAnotherDirectionIsWrittenAsAnImage() throws IOException {
		Path source = image("wall.png");
		Texture turned = new Texture(source.toString(), Texture.TEXTURE_DIRECTION_HORIZONTAL, Texture.TEXTURE_ORIENTATION_NORMAL,
				Texture.TEXTURE_ORIENTATION_NORMAL);
		World world = new World("w");
		Element e = triangle("wall", 0, 0, 0);
		e.getTriangle(0).setTexture(turned, new Vector4(0, 0, 0, 1), new Vector4(1, 0, 0, 1), new Vector4(0, 1, 0, 1));
		world.addElement(e);
		save(world, "turned.obj", ObjUpAxis.Y_UP);
		String mtl = text(folder().resolve("turned.mtl"));
		assertTrue(mtl, mtl.contains("map_Kd turned.maps/wall.png\n"));
		BufferedImage written = ImageIO.read(folder().resolve("turned.maps/wall.png").toFile());
		assertEquals("the texels as they are in memory: width and height exchanged", 4, written.getWidth());
		assertEquals(8, written.getHeight());
	}

	@Test
	public void testATextureWithoutFileIsRefusedUnlessMapsAreWritten() throws IOException {
		Texture computed = new Texture(4, 4).setName("noise");
		computed.setColor(1, 1, Color.RED);
		World world = new World("w");
		Element e = triangle("wall", 0, 0, 0);
		e.getTriangle(0).setTexture(computed, new Vector4(0, 0, 0, 1), new Vector4(1, 0, 0, 1), new Vector4(0, 1, 0, 1));
		world.addElement(e);

		Path file = folder().resolve("noise.obj");
		try {
			writer.write(world, file, new SaveOptions());
			fail("a texture with no image file");
		} catch (ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("'noise'"));
			assertTrue(expected.getMessage(), expected.getMessage().contains("writeComputedMaps"));
		}
		assertFalse("nothing is written when the World is refused", Files.exists(file));
		assertFalse(Files.exists(folder().resolve("noise.mtl")));

		writer.write(world, file, new SaveOptions().writeComputedMaps(true));
		assertTrue(text(folder().resolve("noise.mtl")).contains("map_Kd noise.maps/noise.png\n"));
		BufferedImage png = ImageIO.read(folder().resolve("noise.maps/noise.png").toFile());
		assertEquals(Color.RED.getRGB(), png.getRGB(1, 1));
	}

	// ---------- what is refused ----------

	@Test
	public void testAWorldWithoutTriangleIsRefused() throws IOException {
		World world = new World("w");
		world.addElement(new Element("empty"));
		try {
			writer.write(world, folder().resolve("empty.obj"), new SaveOptions());
			fail("nothing to write");
		} catch (ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("no triangle"));
		}
		assertFalse(Files.exists(folder().resolve("empty.obj")));
	}

	@Test
	public void testAStreamIsRefused() throws IOException {
		try {
			writer.write(ModelDocument.newDocument(new World("w")), new ByteArrayOutputStream(), folder());
			fail("an OBJ model is two files");
		} catch (ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains(".mtl"));
		}
	}

	@Test(expected = NoSuchFileException.class)
	public void testMissingFolder() throws IOException {
		World world = new World("w");
		world.addElement(triangle("plate", 0, 0, 0));
		writer.write(world, folder().resolve("missing/plate.obj"), new SaveOptions());
	}

	@Test
	public void testAnExistingModelIsReplaced() throws IOException {
		World world = new World("w");
		world.addElement(triangle("plate", 0, 0, 0));
		Path file = save(world, "plate.obj", ObjUpAxis.Y_UP);
		Files.writeString(file, "old");
		writer.write(world, file, new SaveOptions());
		assertTrue(text(file).startsWith("# Aventura 3D"));
		try (var files = Files.list(folder())) {
			assertEquals("no temporary file is left", 2, files.count()); // plate.obj, plate.mtl
		}
	}
}
