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
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.engine.RenderEngine;
import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.math.transform.Transformation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.DirectionalLight;
import com.aventura.model.light.Light;
import com.aventura.model.light.LightAppearance;
import com.aventura.model.light.LightGlowMode;
import com.aventura.model.light.Lighting;
import com.aventura.model.light.PointLight;
import com.aventura.model.light.ShadowFilter;
import com.aventura.model.light.ShadowingLight;
import com.aventura.model.light.SpotLight;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.world.Element;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Box;
import com.aventura.model.world.shape.Sphere;
import com.aventura.model.world.shape.Trellis;
import com.aventura.view.ImageView;

/**
 * The lighting in the model files (format 1.1): written, read back and compared with the original, field by field and
 * pixel by pixel, written again to the same text; the defaults left out; what the format cannot hold refused on write,
 * and a broken lighting refused on read with a message that says where.
 */
public class TestJsonLighting {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	private final JsonModelWriter writer = new JsonModelWriter();
	private final JsonModelReader reader = new JsonModelReader();

	/** A ground, a box on it and a ball above the box */
	private static World scene() {
		World world = new World("lit");
		Trellis ground = new Trellis(12, 12, 4, 4);
		ground.setName("ground");
		ground.setTransformation(new Transformation(new Translation(new Vector3(-6, -6, 0))));
		Box box = new Box(2, 2, 2, "box");
		box.setTransformation(new Transformation(new Translation(new Vector3(0, 0, 1))));
		Sphere ball = new Sphere(0.6f, 8);
		ball.setTransformation(new Transformation(new Translation(new Vector3(0, 0, 2))));
		ground.addElement(box);
		box.addElement(ball);
		world.addElement(ground);
		world.build();
		return world;
	}

	/** A lighting that uses every entry of the format */
	private static Lighting everyLight(World world) {
		Lighting lighting = new Lighting();
		lighting.setSpecularLight(true);
		AmbientLight ambient = new AmbientLight(0.15f);
		ambient.setLightColor(new Color(200, 210, 255));
		lighting.setAmbientLight(ambient);

		// The sun: its shadow map follows the view, large and filtered, with a disc of its own
		DirectionalLight sun = new DirectionalLight(new Vector3(0.4f, 0.8f, -0.7f), 0.75f,
				ShadowingLight.SHADOWING_BOX_VIEWFRUSTUM);
		sun.setShadowMapSize(1500);
		sun.setShadowFilter(ShadowFilter.PCF_3X3);
		sun.setAppearance(new LightAppearance().setMode(LightGlowMode.SUN).setSunDiscAngle(2.5f).setSunGlowAngle(12)
				.setFlareGain(0.5f).setShaftsGain(0.3f));
		lighting.addDirectionalLight(sun);

		// A colored point light, its map over the box only, keeping the back faces
		PointLight lamp = new PointLight(new Vector4(3, -2, 4, 1), 15, 1.6f);
		lamp.setLightColor(new Color(255, 200, 120));
		lamp.setShadowingElement(world.getElements().get(0).getSubElements().get(0));
		lamp.setBackFaceCulling(false);
		lamp.setAppearance(new LightAppearance().setMode(LightGlowMode.HALO).setColor(Color.ORANGE)
				.setCoreRadius(0.1f).setGlowRadius(0.8f).setGain(1.4f));
		lighting.addPointLight(lamp);

		// A spot light without shadows, and a point light switched off
		SpotLight spot = new SpotLight(new Vector4(-3, 2, 5, 1), new Vector3(0.5f, -0.3f, -1), 12, 2, 0.5f, 0.3f);
		spot.setCastShadows(false);
		lighting.addSpotLight(spot);
		PointLight off = new PointLight(new Vector4(0, 0, 8, 1), 10);
		off.setEnabled(false);
		lighting.addPointLight(off);
		return lighting;
	}

	private String text(World world, Lighting lighting) throws IOException {
		return writer.text(ModelDocument.newDocument(world, lighting), temp.getRoot().toPath());
	}

	private ModelDocument read(String text) throws IOException {
		return reader.read(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), temp.getRoot().toPath());
	}

	@Test
	public void testSecondWriteIsTheSameText() throws IOException {
		World world = scene();
		String first = text(world, everyLight(world));
		ModelDocument read = read(first);
		assertTrue(read.getWarnings().toString(), read.getWarnings().isEmpty());
		assertEquals(first, writer.text(read, temp.getRoot().toPath()));
	}

	@Test
	public void testTheLightingReadIsTheLightingWritten() throws IOException {
		World world = scene();
		Lighting original = everyLight(world);
		ModelDocument read = read(text(world, original));
		Lighting l = read.getLighting();
		assertTrue(l.hasSpecular());
		assertSameLight(original.getAmbientLight(), l.getAmbientLight());
		assertEquals(1, l.getDirectionalLights().size());
		assertEquals(3, l.getPointLights().size());
		assertEquals(4, l.getShadowingLights().size());
		for (int i = 0; i < 4; i++) {
			ShadowingLight o = original.getShadowingLights().get(i), r = l.getShadowingLights().get(i);
			assertSame(o.getClass(), r.getClass());
			assertSameLight(o, r);
			assertEquals(o.getShadowMapSize(), r.getShadowMapSize());
			assertEquals(o.getShadowFilter(), r.getShadowFilter());
			assertEquals(o.getShadowingBoxType(), r.getShadowingBoxType());
			assertEquals(o.isCastShadows(), r.isCastShadows());
			assertEquals(o.isBackFaceCulling(), r.isBackFaceCulling());
			assertEquals(o.getLightVectorAtPoint(new Vector4(1, 1, 1, 1)), r.getLightVectorAtPoint(new Vector4(1, 1, 1, 1)));
			assertEquals(o.getIntensity(new Vector4(1, 1, 1, 1)), r.getIntensity(new Vector4(1, 1, 1, 1)), 0);
			assertSameAppearance(o.getAppearance(), r.getAppearance());
		}
		// The element covered is the box of the World read, found by its path [0, 0]
		assertSame(read.getWorld().getElements().get(0).getSubElements().get(0),
				l.getShadowingLights().get(1).getShadowingElement());
		SpotLight o = (SpotLight) original.getShadowingLights().get(2), r = (SpotLight) l.getShadowingLights().get(2);
		assertEquals(o.getOuterAngle(), r.getOuterAngle(), 0);
		assertEquals(o.getInnerAngle(), r.getInnerAngle(), 0);
		assertEquals(o.getDirection(), r.getDirection());
		assertEquals(o.getMaxDistance(), r.getMaxDistance(), 0);
	}

	private static void assertSameLight(Light o, Light r) {
		assertEquals(o.getLightColor(), r.getLightColor());
		assertEquals(o.getIntensity(), r.getIntensity(), 0);
		assertEquals(o.isEnabled(), r.isEnabled());
	}

	private static void assertSameAppearance(LightAppearance o, LightAppearance r) {
		if (o == null) {
			assertNull(r);
			return;
		}
		assertEquals(o.getMode(), r.getMode());
		assertEquals(o.getColor(), r.getColor());
		assertEquals(o.getCoreRadius(), r.getCoreRadius(), 0);
		assertEquals(o.getGlowRadius(), r.getGlowRadius(), 0);
		assertEquals(o.getGain(), r.getGain(), 0);
		assertEquals(o.getSunDiscAngle(), r.getSunDiscAngle(), 0);
		assertEquals(o.getSunGlowAngle(), r.getSunGlowAngle(), 0);
		assertEquals(o.getFlareGain(), r.getFlareGain(), 0);
		assertEquals(o.getShaftsGain(), r.getShaftsGain(), 0);
	}

	@Test
	public void testDefaultsAreNotWritten() throws IOException {
		Lighting lighting = new Lighting(new DirectionalLight(new Vector3(0, 0, -1)));
		String text = text(scene(), lighting);
		assertTrue(text, text.contains("\"lighting\": { \"lights\": [ { \"type\": \"directional\", \"direction\": [0.0, 0.0, -1.0] } ] }")
				|| text.replaceAll("\\s", "").contains("\"lighting\":{\"lights\":[{\"type\":\"directional\",\"direction\":[0.0,0.0,-1.0]}]}"));
	}

	@Test
	public void testNoLighting() throws IOException {
		String text = text(scene(), null);
		assertFalse(text, text.contains("lighting"));
		assertNull(read(text).getLighting());
	}

	@Test
	public void testUnknownKindOfLightRefused() throws IOException {
		Lighting lighting = new Lighting();
		lighting.addPointLight(new PointLight(new Vector4(0, 0, 1, 1), 5) { // a kind of light of the application
		});
		try {
			text(scene(), lighting);
			fail("a kind of light the format does not know");
		} catch (ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("light 0"));
			assertTrue(expected.getMessage(), expected.getMessage().contains("PointLight"));
		}
	}

	@Test
	public void testElementOutsideTheWorldRefused() throws IOException {
		Lighting lighting = new Lighting();
		DirectionalLight sun = new DirectionalLight(new Vector3(0, 0, -1));
		sun.setShadowingElement(new Element("elsewhere"));
		lighting.addDirectionalLight(sun);
		try {
			text(scene(), lighting);
			fail("an Element that is not in the World");
		} catch (ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("'elsewhere"));
		}
	}

	@Test
	public void testLightingChecked() throws IOException {
		String world = text(scene(), null);
		String[][] cases = {
				{ "{ \"lights\": [ { \"type\": \"neon\" } ] }", "unknown type of light \"neon\"" },
				{ "{ \"lights\": [ { \"direction\": [0, 0, -1] } ] }", "no \"type\"" },
				{ "{ \"lights\": [ { \"type\": \"directional\", \"direction\": [0, 0] } ] }", "3 numbers" },
				{ "{ \"lights\": [ { \"type\": \"directional\", \"direction\": [0, 0, 0] } ] }", "zero vector" },
				{ "{ \"lights\": [ { \"type\": \"directional\", \"direction\": [0, 0, -1], \"position\": [0, 0, 1] } ] }",
						"has no \"position\"" },
				{ "{ \"lights\": [ { \"type\": \"point\", \"position\": [0, 0, 1] } ] }", "maxDistance" },
				{ "{ \"lights\": [ { \"type\": \"point\", \"position\": [0, 0, 1], \"maxDistance\": 0 } ] }", "positive" },
				{ "{ \"lights\": [ { \"type\": \"spot\", \"position\": [0, 0, 1], \"direction\": [0, 0, -1], \"maxDistance\": 5 } ] }",
						"outerAngle" },
				{ "{ \"lights\": [ { \"type\": \"spot\", \"position\": [0, 0, 1], \"direction\": [0, 0, -1], \"maxDistance\": 5, \"outerAngle\": 2 } ] }",
						"outer angle" },
				{ "{ \"lights\": [ { \"type\": \"directional\", \"direction\": [0, 0, -1], \"shadows\": { \"filter\": \"SOFT\" } } ] }",
						"unknown filter \"SOFT\"" },
				{ "{ \"lights\": [ { \"type\": \"directional\", \"direction\": [0, 0, -1], \"shadows\": { \"mapSize\": 1 } } ] }",
						"at least" },
				{ "{ \"lights\": [ { \"type\": \"directional\", \"direction\": [0, 0, -1], \"shadows\": { \"box\": \"room\" } } ] }",
						"unknown box \"room\"" },
				{ "{ \"lights\": [ { \"type\": \"directional\", \"direction\": [0, 0, -1], \"shadows\": { \"box\": \"world\", \"element\": [0] } } ] }",
						"with the box \"world\"" },
				{ "{ \"lights\": [ { \"type\": \"directional\", \"direction\": [0, 0, -1], \"shadows\": { \"element\": [0, 0, 0, 0] } } ] }",
						"is not in the world" },
				{ "{ \"lights\": [ { \"type\": \"directional\", \"direction\": [0, 0, -1], \"appearance\": { \"mode\": \"GLOW\" } } ] }",
						"unknown mode \"GLOW\"" },
				{ "{ \"lights\": [ { \"type\": \"directional\", \"direction\": [0, 0, -1], \"appearance\": { \"glowRadius\": 0 } } ] }",
						"Glow radius" },
				{ "{ \"ambient\": { \"intensity\": 0.2, \"color\": \"grey\" } }", "Not a color" } };
		for (String[] c : cases) {
			String file = world.substring(0, world.lastIndexOf('}')) + ", \"lighting\": " + c[0] + " }";
			try {
				read(file);
				fail("refused: " + c[0]);
			} catch (ModelIOException expected) {
				assertTrue(c[0] + " -> " + expected.getMessage(), expected.getMessage().contains(c[1]));
				assertTrue(expected.getMessage(), expected.getMessage().contains("lighting"));
			}
		}
	}

	@Test
	public void testOrderOfTheLightsKept() throws IOException {
		// The engine combines the lights in the order they were added, whatever their kind
		Lighting lighting = new Lighting();
		lighting.addPointLight(new PointLight(new Vector4(0, 0, 3, 1), 9));
		lighting.addDirectionalLight(new DirectionalLight(new Vector3(0, 0, -1)));
		lighting.addSpotLight(new SpotLight(new Vector4(0, 0, 3, 1), new Vector3(0, 0, -1), 9, 0.4f));
		List<ShadowingLight> read = read(text(scene(), lighting)).getLighting().getShadowingLights();
		assertTrue(read.get(0).getClass() == PointLight.class);
		assertTrue(read.get(1) instanceof DirectionalLight);
		assertTrue(read.get(2) instanceof SpotLight);
	}

	@Test
	public void testStream() throws IOException {
		World world = scene();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		writer.write(ModelDocument.newDocument(world, everyLight(world)), out, temp.getRoot().toPath());
		assertEquals(4, read(out.toString(StandardCharsets.UTF_8)).getLighting().getShadowingLights().size());
	}

	/** Renders a scene off screen with its lighting: shadows, specular, glows of the lights */
	private static int[] render(World world, Lighting lighting) {
		PerspectiveContext p = new PerspectiveContext(0.8f, 0.45f, 1, 100, PerspectiveType.FRUSTUM, 200);
		Camera camera = new Camera(new Vector4(9, -11, 8, 1), new Vector4(0, 0, 1, 1), Vector4.zAxis());
		ImageView view = new ImageView(p);
		RenderEngine engine = new RenderEngine(world, lighting, camera,
				new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS).setLightGlow(true), p);
		engine.setView(view);
		engine.render();
		BufferedImage image = view.getImageView();
		int[] pixels = new int[image.getWidth() * image.getHeight()];
		image.getRGB(0, 0, image.getWidth(), image.getHeight(), pixels, 0, image.getWidth());
		return pixels;
	}

	@Test
	public void testTheSceneReadRendersLikeTheSceneWritten() throws IOException {
		World world = scene();
		Lighting lighting = everyLight(world);
		Path folder = temp.getRoot().toPath();
		ModelDocument read = read(writer.text(ModelDocument.newDocument(world, lighting), folder));
		int[] before = render(world, lighting);
		int[] after = render(read.getWorld(), read.getLighting());
		int background = before[0], drawn = 0;
		for (int i = 0; i < before.length; i++) {
			assertEquals("pixel " + i, before[i], after[i]);
			if (before[i] != background) drawn++;
		}
		assertTrue("the scene is in view (" + drawn + " pixels drawn)", drawn > before.length / 20);
	}
}
