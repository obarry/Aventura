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
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.engine.RenderEngine;
import com.aventura.io.UpAxis;
import com.aventura.io.ModelDocument;
import com.aventura.io.ModelFiles;
import com.aventura.io.ModelFormats;
import com.aventura.io.SaveOptions;
import com.aventura.math.transform.Rotation;
import com.aventura.math.transform.Transformation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.DirectionalLight;
import com.aventura.model.light.Lighting;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Box;
import com.aventura.model.world.shape.Sphere;
import com.aventura.model.world.triangle.Triangle;
import com.aventura.view.ImageView;

/**
 * Round trips: a World written to OBJ and read back is the same set of triangles where the World puts them (OBJ keeps no
 * tree), with the same normals, colors and images, and renders the same picture.
 */
public class TestObjRoundTrip {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	private Path folder() {
		return temp.getRoot().toPath();
	}

	/** Every triangle of the World, with the corners in the World (the transformations applied), as nine numbers */
	private static List<float[]> worldTriangles(World world) {
		List<float[]> all = new ArrayList<>();
		for (Element e : world.getElements()) collect(e, all);
		return all;
	}

	private static void collect(Element e, List<float[]> all) {
		for (int i = 0; i < e.getNbTriangles(); i++) {
			Triangle t = e.getTriangle(i);
			float[] c = new float[9];
			Vertex[] v = { t.getV1(), t.getV2(), t.getV3() };
			for (int k = 0; k < 3; k++) {
				Vector4 p = e.getTransformation().times(v[k].getPos());
				c[3 * k] = p.getX();
				c[3 * k + 1] = p.getY();
				c[3 * k + 2] = p.getZ();
			}
			// The triangles without area (the poles of a Sphere) are left out by the reader
			float ux = c[3] - c[0], uy = c[4] - c[1], uz = c[5] - c[2], vx = c[6] - c[0], vy = c[7] - c[1], vz = c[8] - c[2];
			float cx = uy * vz - uz * vy, cy = uz * vx - ux * vz, cz = ux * vy - uy * vx;
			if (cx * cx + cy * cy + cz * cz < 1e-30f) continue;
			all.add(c);
		}
		if (e.getSubElements() != null) for (Element child : e.getSubElements()) collect(child, all);
	}

	private static void assertSameTriangles(List<float[]> expected, List<float[]> actual) {
		assertEquals(expected.size(), actual.size());
		for (int i = 0; i < expected.size(); i++) {
			assertArrayEquals("triangle " + i, expected.get(i), actual.get(i), 1e-5f);
		}
	}

	/** A World with a hierarchy, transformations, smooth and flat shapes, colors */
	private World scene() {
		World world = new World("scene");
		world.setColor(new Color(200, 200, 200));

		Element base = new Element("base", true);
		base.setName("base");
		base.setTransformation(new Transformation(
				new Rotation(0.4f, new Vector3(0, 0, 1)).times(new Translation(new Vector3(1, 2, 3)))));
		base.setColor(new Color(176, 120, 60));
		base.setSpecularColor(Color.WHITE);
		base.setSpecularExp(30);
		Box box = new Box(2, 1, 1);
		box.setName("box");
		box.setColor(new Color(20, 160, 200));
		Sphere sphere = new Sphere(0.7f, 8);
		sphere.setName("ball");
		sphere.setTransformation(new Transformation(new Translation(new Vector3(0, 0, 2))));
		base.addElement(box);
		box.addElement(sphere);
		world.addElement(base);
		world.build();
		return world;
	}

	@Test
	public void testTheTrianglesComeBackWhereTheWorldPutsThem() throws IOException {
		World original = scene();
		for (UpAxis up : UpAxis.values()) {
			Path file = folder().resolve("scene-" + up + ".obj");
			new ObjModelWriter(up).write(original, file, new SaveOptions());
			ModelDocument doc = new ObjModelReader(up).read(file);
			assertSameTriangles(worldTriangles(original), worldTriangles(doc.getWorld()));
			// What the reader says: the triangles without area of the poles of the sphere
			assertEquals(up + ": " + doc.getWarnings(), 1, doc.getWarnings().size());
			assertTrue(doc.getWarnings().get(0), doc.getWarnings().get(0).contains("without area"));
			// OBJ keeps no tree: the objects are children of the World
			assertEquals(2, doc.getWorld().getElements().size());
		}
	}

	@Test
	public void testTheUpAxisIsPartOfTheMeaningOfAFile() throws IOException {
		World original = scene();
		Path file = folder().resolve("scene.obj");
		new ObjModelWriter(UpAxis.Y_UP).write(original, file, new SaveOptions());
		// Read as if Z were up: the model is lying on its side, not the same
		List<float[]> lying = worldTriangles(new ObjModelReader(UpAxis.Z_UP).read(file).getWorld());
		List<float[]> expected = worldTriangles(original);
		assertEquals(expected.size(), lying.size());
		boolean sameEverywhere = true;
		for (int i = 0; i < expected.size(); i++) {
			sameEverywhere &= java.util.Arrays.equals(expected.get(i), lying.get(i));
		}
		assertFalse(sameEverywhere);
	}

	@Test
	public void testNormalsAndColorsComeBack() throws IOException {
		World original = scene();
		Path file = folder().resolve("scene.obj");
		new ObjModelWriter().write(original, file, new SaveOptions());
		World read = new ObjModelReader().read(file).getWorld();

		// The ball: smooth, the normals of its vertices come back, turned by the transformations of its parents
		Element ball = read.getElements().stream().filter(e -> e.getName().startsWith("ball")).findFirst().orElseThrow();
		Element ballOriginal = original.getElement(0).getSubElements().get(0).getSubElements().get(0);
		Triangle original5 = ballOriginal.getTriangle(5);
		Vector3 on = original5.getV1().getNormal();
		Vector4 expected = ballOriginal.getTransformation().times(new Vector4(on.getX(), on.getY(), on.getZ(), 0));
		float length = (float) Math.sqrt(expected.getX() * expected.getX() + expected.getY() * expected.getY()
				+ expected.getZ() * expected.getZ());
		// The triangles without area are left out: find the one that has the same first vertex in the World
		Vector4 first = ballOriginal.getTransformation().times(original5.getV1().getPos());
		Triangle found = null;
		for (int i = 0; i < ball.getNbTriangles() && found == null; i++) {
			Vector4 p = ball.getTriangle(i).getV1().getPos();
			if (Math.abs(p.getX() - first.getX()) < 1e-5 && Math.abs(p.getY() - first.getY()) < 1e-5
					&& Math.abs(p.getZ() - first.getZ()) < 1e-5) {
				found = ball.getTriangle(i);
			}
		}
		assertNotNull("the triangle is there", found);
		Vector3 n = found.getV1().getNormal();
		assertEquals(expected.getX() / length, n.getX(), 1e-4);
		assertEquals(expected.getY() / length, n.getY(), 1e-4);
		assertEquals(expected.getZ() / length, n.getZ(), 1e-4);

		// The colors: the one of an Element is written in its material and read back as the color of its triangles, the
		// one it passes to the sub-elements that have none too
		assertEquals(new Color(20, 160, 200), read.getElement(0).getTriangle(0).getColor());
		assertEquals("inherited from the box", new Color(20, 160, 200), found.getColor());
	}

	@Test
	public void testTheImageAndItsCoordinatesComeBack() throws IOException {
		File png = new File(temp.getRoot(), "tex/wall.png");
		png.getParentFile().mkdirs();
		BufferedImage image = new BufferedImage(8, 4, BufferedImage.TYPE_INT_RGB);
		image.setRGB(2, 1, 0x996633);
		ImageIO.write(image, "png", png);

		World world = new World("w");
		Element e = new Element("wall");
		e.setName("wall");
		Vertex a = e.createVertex(new Vector4(0, 0, 0, 1)), b = e.createVertex(new Vector4(1, 0, 0, 1)),
				c = e.createVertex(new Vector4(0, 1, 0, 1));
		Triangle t = new Triangle(a, b, c);
		Texture wall = new Texture(png.getPath());
		t.setTexture(wall, new Vector4(0.1f, 0.2f, 0, 1), new Vector4(0.9f, 0.2f, 0, 1), new Vector4(0.1f, 0.8f, 0, 1));
		e.addTriangle(t);
		e.calculateNormals();
		world.addElement(e);

		Path file = folder().resolve("models/wall.obj");
		Files.createDirectories(file.getParent());
		new ObjModelWriter().write(world, file, new SaveOptions());
		Triangle back = new ObjModelReader().read(file).getWorld().getElement(0).getTriangle(0);

		assertEquals(png.toPath().toAbsolutePath().normalize(), back.getTexture().getSourceFile().toPath().toAbsolutePath().normalize());
		assertEquals(0.1f, back.getTexVec1().getX(), 1e-6);
		assertEquals(0.2f, back.getTexVec1().getY(), 1e-6);
		assertEquals(0.9f, back.getTexVec2().getX(), 1e-6);
		assertEquals(0.8f, back.getTexVec3().getY(), 1e-6);
		assertEquals(wall.getColor(2, 1), back.getTexture().getColor(2, 1));
	}

	@Test
	public void testTheRegistryOpensAndSavesObjFiles() throws IOException {
		assertSame(ModelFormats.OBJ, ModelFormats.forFile(Path.of("chair.obj")));
		assertSame(ModelFormats.OBJ, ModelFormats.forFile(Path.of("CHAIR.OBJ")));
		assertTrue(ModelFormats.extensions().contains(".obj"));
		World original = scene();
		Path file = folder().resolve("facade.obj");
		ModelFiles.save(original, file);
		assertTrue(Files.exists(folder().resolve("facade.mtl")));
		ModelDocument doc = ModelFiles.load(file);
		assertSameTriangles(worldTriangles(original), worldTriangles(doc.getWorld()));
		// An OBJ file saved as a model of the Aventura format keeps its triangles: the way to convert a model
		Path av3d = folder().resolve("converted.av3d");
		ModelFiles.save(doc, av3d);
		assertSameTriangles(worldTriangles(original), worldTriangles(ModelFiles.load(av3d).getWorld()));
	}

	@Test
	public void testTheRoundTripRendersTheSamePicture() throws IOException {
		// Open Elements with double-sided faces, as an OBJ file reads: the picture of the original and of the model read
		// back are the same, pixel for pixel or nearly (the normals went through a text of floats)
		World original = new World("render");
		original.setColor(new Color(200, 80, 40));
		Element a = new Element("a");
		a.setName("a");
		Vertex v1 = a.createVertex(new Vector4(-1, 0, 0, 1)), v2 = a.createVertex(new Vector4(1, 0, 0, 1)),
				v3 = a.createVertex(new Vector4(0, 0, 2, 1)), v4 = a.createVertex(new Vector4(0, 1.5f, 1, 1));
		Triangle t1 = new Triangle(v1, v2, v3), t2 = new Triangle(v2, v4, v3);
		t1.setRectoVerso(true);
		t2.setRectoVerso(true);
		t2.setColor(new Color(30, 90, 220));
		a.addTriangle(t1);
		a.addTriangle(t2);
		a.calculateNormals();
		original.addElement(a);

		Path file = folder().resolve("render.obj");
		new ObjModelWriter().write(original, file, new SaveOptions());
		World read = new ObjModelReader().read(file).getWorld();

		int[] before = render(original), after = render(read);
		int differing = 0, drawn = 0, worst = 0;
		for (int i = 0; i < before.length; i++) {
			if (before[i] != before[0]) drawn++;
			if (before[i] != after[i]) {
				differing++;
				for (int shift = 0; shift <= 16; shift += 8) {
					worst = Math.max(worst, Math.abs(((before[i] >> shift) & 0xFF) - ((after[i] >> shift) & 0xFF)));
				}
			}
		}
		assertTrue("something is drawn: " + drawn, drawn > 500);
		assertTrue(differing + " pixels differ, by " + worst + " at most", worst <= 2);
	}

	private static int[] render(World world) {
		PerspectiveContext p = new PerspectiveContext(0.8f, 0.45f, 1, 100, PerspectiveType.FRUSTUM, 200);
		Camera camera = new Camera(new Vector4(3, -6, 3, 1), new Vector4(0, 0.5f, 1, 1), Vector4.zAxis());
		Lighting lighting = new Lighting(new DirectionalLight(new Vector3(-1, 1, -2)), new AmbientLight(0.2f), true);
		ImageView view = new ImageView(p);
		RenderEngine engine = new RenderEngine(world, lighting, camera,
				new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS).setAtmosphere(true), p);
		engine.setView(view);
		engine.render();
		BufferedImage image = view.getImageView();
		int[] pixels = new int[image.getWidth() * image.getHeight()];
		image.getRGB(0, 0, image.getWidth(), image.getHeight(), pixels, 0, image.getWidth());
		return pixels;
	}
}
