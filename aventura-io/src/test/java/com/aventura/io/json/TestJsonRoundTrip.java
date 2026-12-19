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
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;


import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.engine.RenderEngine;
import com.aventura.io.ModelDocument;
import com.aventura.io.SaveOptions;
import com.aventura.math.transform.Rotation;
import com.aventura.math.transform.Transformation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.atmosphere.Atmosphere;
import com.aventura.model.atmosphere.Fog;
import com.aventura.model.atmosphere.Haze;
import com.aventura.model.atmosphere.SphericalFog;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.DirectionalLight;
import com.aventura.model.light.Lighting;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.texture.SurfaceMap;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Box;
import com.aventura.model.world.shape.Cone;
import com.aventura.model.world.shape.ConeFrustum;
import com.aventura.model.world.shape.Cylinder;
import com.aventura.model.world.shape.Disc;
import com.aventura.model.world.shape.Pyramid;
import com.aventura.model.world.shape.Torus;
import com.aventura.model.world.shape.Trellis;
import com.aventura.model.world.shape.Sphere;
import com.aventura.model.world.triangle.Triangle;
import com.aventura.view.ImageView;

/**
 * Round trips: a World written, read back and compared with the original, then written again: the second file must
 * be the very same text as the first (names, matrices, floats to the bit, maps and their order). That is the oracle
 * of the format: whatever the writer writes, the reader reads back without loss.
 */
public class TestJsonRoundTrip {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	private final JsonModelWriter writer = new JsonModelWriter();
	private final JsonModelReader reader = new JsonModelReader();

	private Texture image(String relativePath) throws IOException {
		File file = new File(temp.getRoot(), relativePath);
		file.getParentFile().mkdirs();
		BufferedImage image = new BufferedImage(8, 4, BufferedImage.TYPE_INT_RGB);
		image.setRGB(3, 1, 0x996633);
		ImageIO.write(image, "png", file);
		return new Texture(file.getPath());
	}

	/** A World that uses every entry of the format */
	private World everything() throws IOException {
		Texture marble = image("texture/marble.png").setWrapMode(SurfaceMap.WrapMode.REPEAT);
		Texture studio = new Texture(new File(temp.getRoot(), "texture/marble.png").getPath(),
				Texture.TEXTURE_DIRECTION_HORIZONTAL, Texture.TEXTURE_ORIENTATION_OPPOSITE,
				Texture.TEXTURE_ORIENTATION_NORMAL).setName("studio");

		World world = new World("everything");
		world.setColor(new Color(10, 20, 30));
		world.setBackgroundColor(new Color(40, 50, 60, 128));
		world.setBackgroundGradient(Color.BLUE, Color.WHITE, Color.DARK_GRAY);

		Element base = new Element("base", true);
		// A rotation then a translation: a matrix whose numbers are not round, written to the bit
		base.setTransformation(new Transformation(
				new Rotation(0.3f, new Vector3(0, 0, 1)).times(new Translation(new Vector3(1, 2, 3)))));
		base.setColor(new Color(176, 176, 176));
		base.setSpecularColor(Color.WHITE);
		base.setSpecularExp(20.5f);
		base.setEmissionColor(new Color(1, 2, 3));
		base.setEmissionMap(marble);
		base.setSpecularMap(marble);
		base.setReflectionMap(studio, 0.56f, 1.3f);

		Vertex a = base.createVertex(new Vector4(0, 0, 0, 1));
		Vertex b = base.createVertex(new Vector4(1, 0, 0.1f, 1));
		Vertex c = base.createVertex(new Vector4(1, 1, (float) Math.PI, 1));
		Vertex d = base.createVertex(new Vector4(0, 1, 1f / 3f, 1));
		for (Vertex v : List.of(a, b, c, d)) v.setNormal(new Vector3(0.6f, 0, 0.8f));
		d.setColor(new Color(5, 6, 7, 8));
		Triangle t1 = new Triangle(a, b, c);
		t1.setTexture(marble, new Vector4(0, 0, 0, 1), new Vector4(2.5f, 0, 0, 1), new Vector4(2.5f, 1, 0, 1));
		t1.setTextureOrientation(Triangle.TEXTURE_HORIZONTAL);
		t1.setTriangleNormal(true);
		t1.calculateNormal();
		Triangle t2 = new Triangle(a, c, d);
		t2.setTexture(new Vector4(0, 0, 0, 1), new Vector4(1, 1, 0, 1), new Vector4(0, 1, 0, 1)); // coordinates only
		t2.setColor(Color.ORANGE);
		t2.setRectoVerso(true);
		t2.setEmissionColor(Color.YELLOW);
		t2.setEmissionMap(studio);
		base.addTriangle(t1);
		base.addTriangle(t2);

		// Built-in shapes, written as raw geometry, under the base
		Sphere sphere = new Sphere(0.5f, 6);
		sphere.setTransformation(new Transformation(new Translation(new Vector3(0, 0, 2))));
		Box box = new Box(1, 2, 3);
		base.addElement(sphere);
		sphere.addElement(box);
		world.addElement(base);
		world.addElement(new Element("empty"));

		// An atmosphere with every entry: a linear haze of its own color, a fog in front of the base, a fog switched off
		Atmosphere air = new Atmosphere(new Haze(30).setModel(Haze.Model.LINEAR).setStartDistance(2).setMaxFactor(0.8f)
				.setColor(new Color(180, 190, 200)));
		air.addFog(new SphericalFog(new Vector4(2, -1, 3, 1), 1.5f, 2).setColor(new Color(230, 230, 240)));
		SphericalFog off = new SphericalFog(new Vector4(0, 0, 0, 1), 4);
		off.setEnabled(false);
		air.addFog(off);
		world.setAtmosphere(air);
		world.build(); // generates the shapes (a plain Element keeps its triangles when built)
		return world;
	}

	@Test
	public void testSecondWriteIsTheSameText() throws IOException {
		Path folder = temp.newFolder("models").toPath();
		Path first = folder.resolve("first.av3d"), second = folder.resolve("second.av3d");
		writer.write(everything(), first, new SaveOptions());
		ModelDocument read = reader.read(first);
		assertTrue(read.getWarnings().toString(), read.getWarnings().isEmpty());
		writer.write(read, second, new SaveOptions());
		assertEquals(Files.readString(first), Files.readString(second));
	}

	@Test
	public void testCompressedSecondWriteIsTheSameText() throws IOException {
		Path folder = temp.newFolder("models").toPath();
		Path first = folder.resolve("first.av3d.gz"), second = folder.resolve("second.av3d");
		writer.write(everything(), first, new SaveOptions());
		writer.write(reader.read(first), second, new SaveOptions());
		assertEquals(writer.text(everything(), folder).replaceAll("\"(base|sphere|box|empty)[0-9]+\"", "\"$1\""),
				Files.readString(second).replaceAll("\"(base|sphere|box|empty)[0-9]+\"", "\"$1\""));
	}

	@Test
	public void testTheWorldReadIsTheWorldWritten() throws IOException {
		World original = everything();
		Path file = temp.getRoot().toPath().resolve("models/everything.av3d");
		Files.createDirectories(file.getParent());
		writer.write(original, file, new SaveOptions());
		World read = reader.read(file).getWorld();

		assertEquals(original.getName(), read.getName());
		assertEquals(original.getColor(), read.getColor());
		assertEquals(original.getBackgroundColor(), read.getBackgroundColor());
		assertEquals(original.getBackgroundGradient().getHorizon(), read.getBackgroundGradient().getHorizon());
		assertSameAtmosphere(original.getAtmosphere(), read.getAtmosphere());
		assertEquals(original.getElements().size(), read.getElements().size());
		for (int i = 0; i < original.getElements().size(); i++) {
			assertSameElement(original.getElement(i), read.getElement(i));
		}
	}

	@Test
	public void testEveryBuiltInShape() throws IOException {
		// Written as raw geometry (phase 1): what the shapes generated, their own normals included
		Texture marble = image("texture/marble.png");
		Element[] shapes = { new Sphere(0.5f, 8, marble), new Box(1, 0.6f, 0.4f, marble), new Cylinder(1, 0.4f, 8, marble),
				new Cone(1, 0.4f, 8, marble), new ConeFrustum(1.5f, 1, 0.4f, 8, marble), new Torus(0.5f, 0.15f, 8, 6, marble),
				new Pyramid(1, 1, 1, marble), new Trellis(2, 2, 4, 4, marble), new Disc(0.5f, 8, marble) };
		World world = new World("shapes");
		for (int i = 0; i < shapes.length; i++) {
			shapes[i].setTransformation(new Transformation(new Translation(new Vector3(1.5f * (i % 3) - 1.5f, 0,
					1.5f * (i / 3) - 1.5f))));
			world.addElement(shapes[i]);
		}
		world.build();

		Path folder = temp.newFolder("models").toPath();
		Path first = folder.resolve("shapes.av3d"), second = folder.resolve("again.av3d");
		writer.write(world, first, new SaveOptions());
		ModelDocument read = reader.read(first);
		writer.write(read, second, new SaveOptions());
		assertEquals(Files.readString(first), Files.readString(second));
		for (int i = 0; i < shapes.length; i++) assertSameElement(world.getElement(i), read.getWorld().getElement(i));
		assertArrayEquals(render(world), render(read.getWorld()));
	}

	@Test
	public void testFolderMoved() throws IOException {
		// A model and its textures move together: the paths are relative to the model file
		Path project = temp.newFolder("project").toPath();
		Texture marble = new Texture(image("project/texture/marble.png").getSourceFile().getPath());
		World world = new World();
		Element square = new Element("square");
		Vertex a = square.createVertex(new Vector4(0, 0, 0, 1)), b = square.createVertex(new Vector4(1, 0, 0, 1)),
				c = square.createVertex(new Vector4(0, 1, 0, 1));
		Triangle t = new Triangle(a, b, c);
		t.setTexture(marble, new Vector4(0, 0, 0, 1), new Vector4(1, 0, 0, 1), new Vector4(0, 1, 0, 1));
		square.addTriangle(t);
		world.addElement(square);
		Files.createDirectories(project.resolve("models"));
		writer.write(world, project.resolve("models/square.av3d"), new SaveOptions().compress(true));

		Path moved = temp.getRoot().toPath().resolve("elsewhere/renamed");
		Files.createDirectories(moved.getParent());
		Files.move(project, moved);
		Texture read = reader.read(moved.resolve("models/square.av3d")).getWorld().getElement(0).getTriangle(0)
				.getTexture();
		assertEquals(moved.resolve("texture/marble.png").toAbsolutePath(), read.getSourceFile().toPath());
	}

	/** Compares two atmospheres: the switches, the haze and the fogs, field by field */
	static void assertSameAtmosphere(Atmosphere o, Atmosphere r) {
		if (o == null) {
			assertNull(r);
			return;
		}
		assertEquals(o.isHaze(), r.isHaze());
		assertEquals(o.isFog(), r.isFog());
		Haze oh = o.getHaze(), rh = r.getHaze();
		assertEquals(oh == null, rh == null);
		if (oh != null) {
			assertEquals(oh.isEnabled(), rh.isEnabled());
			assertEquals(oh.getModel(), rh.getModel());
			assertEquals(oh.getVisibility(), rh.getVisibility(), 0f);
			assertEquals(oh.getStartDistance(), rh.getStartDistance(), 0f);
			assertEquals(oh.getMaxFactor(), rh.getMaxFactor(), 0f);
			assertEquals(oh.getColor(), rh.getColor());
		}
		assertEquals(o.getFogs().size(), r.getFogs().size());
		for (int i = 0; i < o.getFogs().size(); i++) {
			SphericalFog of = (SphericalFog) o.getFogs().get(i), rf = (SphericalFog) r.getFogs().get(i);
			assertEquals(of.isEnabled(), rf.isEnabled());
			assertEquals(of.getVisibility(), rf.getVisibility(), 0f);
			assertEquals(of.getColor(), rf.getColor());
			assertEquals(of.getRadius(), rf.getRadius(), 0f);
			assertEquals(of.getCenter().getX(), rf.getCenter().getX(), 0f);
			assertEquals(of.getCenter().getZ(), rf.getCenter().getZ(), 0f);
		}
	}

	@Test
	public void testAtmosphereSwitches() throws IOException {
		// The switches of the branches, off while their effects are enabled: read back off, and on again when asked
		World world = new World("switches");
		Atmosphere air = new Atmosphere(new Haze(50));
		air.addFog(new SphericalFog(new Vector4(0, 0, 0, 1), 3));
		air.setHaze(false).setFog(false);
		world.setAtmosphere(air);
		Path file = temp.getRoot().toPath().resolve("switches.av3d");
		writer.write(world, file, new SaveOptions());
		Atmosphere read = reader.read(file).getWorld().getAtmosphere();
		assertFalse(read.isHaze());
		assertFalse(read.isFog());
		read.setHaze(true).setFog(true);
		assertTrue(read.isHaze());
		assertTrue(read.isFog());
	}

	@Test
	public void testUnknownFogRefused() throws IOException {
		World world = new World();
		world.setAtmosphere(new Atmosphere().addFog(new Fog() { // a kind of fog of the application
			@Override
			public Vector4 getBoundingCenter() {
				return new Vector4(0, 0, 0, 1);
			}

			@Override
			public float getBoundingRadius() {
				return 1;
			}

			@Override
			public double opticalDepth(double ox, double oy, double oz, double dx, double dy, double dz, double sMax) {
				return 0;
			}
		}));
		try {
			writer.write(world, temp.getRoot().toPath().resolve("fog.av3d"), new SaveOptions());
			fail("a kind of fog the format does not know");
		} catch (com.aventura.io.ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("fog 0"));
			assertTrue(expected.getMessage(), expected.getMessage().contains("SphericalFog"));
		}
	}

	/** Renders a World off screen: lit with shadows, shaded per pixel, textured, with its reflections */
	private static int[] render(World world) {
		PerspectiveContext p = new PerspectiveContext(0.8f, 0.45f, 1, 100, PerspectiveType.FRUSTUM, 200);
		Camera camera = new Camera(new Vector4(4, -6, 5, 1), new Vector4(1, 2, 3, 1), Vector4.zAxis());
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

	@Test
	public void testTheWorldReadRendersLikeTheWorldWritten() throws IOException {
		// The goal of the format (MODEL_FILE_IO.md section 1): the reloaded scene renders exactly like the original
		World original = everything();
		Path file = temp.newFolder("models").toPath().resolve("everything.av3d");
		writer.write(original, file, new SaveOptions());
		int[] before = render(original);
		int[] after = render(reader.read(file).getWorld());
		int background = before[0], drawn = 0;
		for (int i = 0; i < before.length; i++) {
			assertEquals("pixel " + i, before[i], after[i]);
			if (before[i] != background) drawn++;
		}
		assertTrue("the scene is in view (" + drawn + " pixels drawn)", drawn > before.length / 20);
	}

	/** Compares two Elements and their sub-Elements, field by field */
	private static void assertSameElement(Element o, Element r) {
		String name = o.getName();
		assertEquals(name, r.getName());
		assertEquals(name, o.isClosed(), r.isClosed());
		assertEquals(name, o.getColor(), r.getColor());
		assertEquals(name, o.getSpecularColor(), r.getSpecularColor());
		assertEquals(name, o.getSpecularExp(), r.getSpecularExp(), 0f);
		assertEquals(name, o.getEmissionColor(), r.getEmissionColor());
		assertSameMap(o.getEmissionMap(), r.getEmissionMap());
		assertSameMap(o.getSpecularMap(), r.getSpecularMap());
		assertSameMap(o.getReflectionMap(), r.getReflectionMap());
		assertEquals(name, o.getReflectivity(), r.getReflectivity(), 0f);
		assertEquals(name, o.getReflectionBlur(), r.getReflectionBlur(), 0f);
		for (int i = 0; i < 4; i++) {
			for (int j = 0; j < 4; j++) {
				assertEquals(name, o.getLocalTransformation().get(i, j), r.getLocalTransformation().get(i, j), 0f);
			}
		}
		assertEquals(name, o.getNbVertices(), r.getNbVertices());
		for (int i = 0; i < o.getNbVertices(); i++) {
			Vertex ov = o.getVertex(i), rv = r.getVertex(i);
			assertEquals(name, ov.getPos(), rv.getPos());
			assertEquals(name, ov.getNormal(), rv.getNormal());
			assertEquals(name, ov.getColor(), rv.getColor());
		}
		assertEquals(name, o.getNbTriangles(), r.getNbTriangles());
		for (int i = 0; i < o.getNbTriangles(); i++) {
			Triangle ot = o.getTriangle(i), rt = r.getTriangle(i);
			String where = name + ", triangle " + i;
			// The same vertices, by their place in the list of the Element (shared, as in the original)
			assertEquals(where, o.getVertices().indexOf(ot.getV1()), r.getVertices().indexOf(rt.getV1()));
			assertEquals(where, o.getVertices().indexOf(ot.getV2()), r.getVertices().indexOf(rt.getV2()));
			assertEquals(where, o.getVertices().indexOf(ot.getV3()), r.getVertices().indexOf(rt.getV3()));
			assertEquals(where, ot.isTriangleNormal(), rt.isTriangleNormal());
			if (ot.isTriangleNormal()) assertEquals(where, ot.getNormal(), rt.getNormal());
			assertEquals(where, ot.isRectoVerso(), rt.isRectoVerso());
			assertEquals(where, ot.getColor(), rt.getColor());
			assertEquals(where, ot.getEmissionColor(), rt.getEmissionColor());
			assertSameMap(ot.getEmissionMap(), rt.getEmissionMap());
			assertSameMap(ot.getTexture(), rt.getTexture());
			assertEquals(where, ot.hasTextureCoordinates(), rt.hasTextureCoordinates());
			if (ot.hasTextureCoordinates()) {
				// The three homogeneous texture coordinates (u, v, w), to the bit
				Vector4[] o3 = { ot.getTexVec1(), ot.getTexVec2(), ot.getTexVec3() };
				Vector4[] r3 = { rt.getTexVec1(), rt.getTexVec2(), rt.getTexVec3() };
				for (int k = 0; k < 3; k++) {
					assertEquals(where, o3[k].getX(), r3[k].getX(), 0f);
					assertEquals(where, o3[k].getY(), r3[k].getY(), 0f);
					assertEquals(where, o3[k].getW(), r3[k].getW(), 0f);
				}
			}
			assertEquals(where, ot.getTextureOrientation(), rt.getTextureOrientation());
		}
		int nbSub = o.getSubElements() == null ? 0 : o.getSubElements().size();
		assertEquals(name, nbSub, r.getSubElements() == null ? 0 : r.getSubElements().size());
		for (int i = 0; i < nbSub; i++) {
			assertSameElement(o.getSubElements().get(i), r.getSubElements().get(i));
		}
	}

	private static void assertSameMap(Texture o, Texture r) {
		if (o == null) {
			assertNull(r);
			return;
		}
		assertNotNull(r);
		assertEquals(o.getName(), r.getName());
		assertEquals(o.getSourceFile().getAbsoluteFile().toPath().normalize(),
				r.getSourceFile().getAbsoluteFile().toPath().normalize());
		assertEquals(o.getWrapMode(), r.getWrapMode());
		assertEquals(o.getDirection(), r.getDirection());
		assertEquals(o.getHorizontalOrientation(), r.getHorizontalOrientation());
		assertEquals(o.getVerticalOrientation(), r.getVerticalOrientation());
		assertEquals(o.getWidth(), r.getWidth());
		assertEquals(o.getColor(3, 1), r.getColor(3, 1));
	}
}
