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
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.context.RenderContext.RenderingType;
import com.aventura.engine.RenderEngine;
import com.aventura.io.Lens;
import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.io.Rendering;
import com.aventura.io.SceneCamera;
import com.aventura.io.Shot;
import com.aventura.math.transform.Transformation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.DirectionalLight;
import com.aventura.model.light.LightGlowMode;
import com.aventura.model.light.Lighting;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Box;
import com.aventura.model.world.shape.Trellis;
import com.aventura.view.ImageView;

/**
 * The cameras, the renderings and the shots in the model files (format 1.1): written, read back and compared with the
 * originals, field by field and pixel by pixel, written again to the same text; the defaults left out; a broken scene
 * refused on read with a message that says where.
 */
public class TestJsonScene {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	private final JsonModelWriter writer = new JsonModelWriter();
	private final JsonModelReader reader = new JsonModelReader();

	private static World world() {
		World world = new World("set");
		Trellis ground = new Trellis(12, 12, 4, 4);
		ground.setTransformation(new Transformation(new Translation(new Vector3(-6, -6, 0))));
		Box box = new Box(2, 2, 2, "box");
		box.setTransformation(new Transformation(new Translation(new Vector3(0, 0, 1))));
		ground.addElement(box);
		world.addElement(ground);
		world.build();
		return world;
	}

	private static Lighting lighting() {
		return new Lighting(new DirectionalLight(new Vector3(0.4f, 0.8f, -0.7f), 0.8f), new AmbientLight(0.2f), true);
	}

	/** Two cameras (a frustum, and an asymmetric orthographic plan), two renderings, three shots */
	private static ModelDocument document(World world) {
		SceneCamera orbit = SceneCamera.zUp("orbit", new Vector4(9, -11, 8, 1), new Vector4(0, 0, 1, 1),
				Lens.of(new PerspectiveContext(800, 0.8f, 0.45f, 1, 100, PerspectiveType.FRUSTUM).getPerspective()));
		SceneCamera plan = new SceneCamera("plan", new Vector4(0, 0, 30, 1), new Vector4(0, 0, 0, 1),
				new Vector4(0, 1, 0, 0), new Lens(PerspectiveType.ORTHOGRAPHIC, -9, 7, -4.5f, 4.5f, 1, 60));
		Rendering quality = new Rendering("quality", new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS)
				.setLightGlow(true).setLightGlowMode(LightGlowMode.HALO).setEdgeAngle(30).setEdgeColor(Color.DARK_GRAY)
				.setLightShafts(false).setReflections(false).setFresnel(false).setTextureProcessing(true)
				.setMipmapping(true).setAtmosphere(true).setBackFaceCulling(false).setRenderingLines(true)
				.setMonochromeColor(Color.ORANGE));
		Rendering fast = new Rendering("fast", RenderContext.RENDER_STANDARD_FLAT);
		Shot overview = new Shot("overview", orbit, quality);
		return ModelDocument.builder(world).lighting(lighting()).shot(new Shot("draft", orbit, fast))
				.shot(new Shot("plan", plan, fast)).defaultShot(overview).build();
	}

	private String text(ModelDocument document) throws IOException {
		return writer.text(document, temp.getRoot().toPath());
	}

	private ModelDocument read(String text) throws IOException {
		return reader.read(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), temp.getRoot().toPath());
	}

	@Test
	public void testSecondWriteIsTheSameText() throws IOException {
		String first = text(document(world()));
		ModelDocument read = read(first);
		assertTrue(read.getWarnings().toString(), read.getWarnings().isEmpty());
		assertEquals(first, text(read));
	}

	@Test
	public void testTheSceneReadIsTheSceneWritten() throws IOException {
		ModelDocument original = document(world());
		ModelDocument read = read(text(original));
		assertEquals(original.getCameras(), read.getCameras()); // SceneCamera.equals(): to the bit
		assertEquals(2, read.getRenderings().size());
		for (int i = 0; i < 2; i++) {
			RenderContext o = original.getRenderings().get(i).getContext(), r = read.getRenderings().get(i).getContext();
			assertEquals(original.getRenderings().get(i).getName(), read.getRenderings().get(i).getName());
			assertEquals(o.getRenderingType(), r.getRenderingType());
			assertEquals(o.isRenderingLines(), r.isRenderingLines());
			assertEquals(o.isBackFaceCulling(), r.isBackFaceCulling());
			assertEquals(o.isTextureProcessing(), r.isTextureProcessing());
			assertEquals(o.isShadowing(), r.isShadowing());
			assertEquals(o.isReflections(), r.isReflections());
			assertEquals(o.isFresnel(), r.isFresnel());
			assertEquals(o.getEdgeAngle(), r.getEdgeAngle(), 0);
			assertEquals(o.getEdgeColor(), r.getEdgeColor());
			assertEquals(o.isLightGlow(), r.isLightGlow());
			assertEquals(o.getLightGlowMode(), r.getLightGlowMode());
			assertEquals(o.isAtmosphere(), r.isAtmosphere());
			assertEquals(o.isMipmapping(), r.isMipmapping());
			assertEquals(o.getLightShafts(), r.getLightShafts());
			assertEquals(o.getMonochromeColor(), r.getMonochromeColor());
		}
		assertEquals(3, read.getShots().size());
		for (int i = 0; i < 3; i++) {
			Shot o = original.getShots().get(i), r = read.getShots().get(i);
			assertEquals(o.name(), r.name());
			assertEquals(o.camera().getName(), r.camera().getName());
			assertEquals(o.rendering().getName(), r.rendering().getName());
		}
		// The shots of the document read share its cameras and renderings
		assertSame(read.getCameras().get(0), read.getShot("overview").camera());
		assertSame(read.getShot("overview"), read.getDefaultShot());
	}

	@Test
	public void testDefaultsAreNotWritten() throws IOException {
		SceneCamera camera = SceneCamera.zUp("c", new Vector4(5, 5, 5, 1), new Vector4(0, 0, 0, 1),
				new Lens(PerspectiveType.FRUSTUM, -1, 1, -0.5f, 0.5f, 1, 10));
		String text = text(ModelDocument.builder(world()).shot(new Shot("s", camera, new Rendering("r",
				new RenderContext()))).build()).replaceAll("\\s", "");
		assertTrue(text, text.contains("\"cameras\":[{\"name\":\"c\",\"eye\":[5.0,5.0,5.0],\"poi\":[0.0,0.0,0.0],"
				+ "\"lens\":{\"type\":\"FRUSTUM\",\"left\":-1.0,\"right\":1.0,\"bottom\":-0.5,\"top\":0.5,\"near\":1.0,\"far\":10.0}}]"));
		assertTrue(text, text.contains("\"renderings\":[{\"name\":\"r\",\"type\":\"INTERPOLATE\"}]"));
		assertTrue(text, text.contains("\"shots\":[{\"name\":\"s\",\"camera\":\"c\",\"rendering\":\"r\"}]"));
		assertFalse(text, text.contains("defaultShot"));
	}

	@Test
	public void testNoScene() throws IOException {
		String text = text(ModelDocument.newDocument(world()));
		assertFalse(text, text.contains("cameras"));
		ModelDocument read = read(text);
		assertTrue(read.getCameras().isEmpty());
		assertTrue(read.getRenderings().isEmpty());
		assertTrue(read.getShots().isEmpty());
		assertNull(read.getDefaultShot());
	}

	@Test
	public void testSceneChecked() throws IOException {
		String file = text(ModelDocument.newDocument(world()));
		String lens = "\"lens\": { \"type\": \"FRUSTUM\", \"left\": -1, \"right\": 1, \"bottom\": -1, \"top\": 1, \"near\": 1, \"far\": 9 }";
		String camera = "{ \"name\": \"c\", \"eye\": [5, 5, 5], \"poi\": [0, 0, 0], " + lens + " }";
		String rendering = "{ \"name\": \"r\", \"type\": \"FLAT\" }";
		String[][] cases = {
				{ "\"cameras\": [ { \"name\": \"c\", \"eye\": [5, 5], \"poi\": [0, 0, 0], " + lens + " } ]", "3 numbers" },
				{ "\"cameras\": [ { \"name\": \"c\", \"eye\": [5, 5, 5], \"poi\": [0, 0, 0] } ]", "needs its \"lens\"" },
				{ "\"cameras\": [ { \"name\": \"c\", \"eye\": [0, 0, 0], \"poi\": [0, 0, 0], " + lens + " } ]",
						"the eye is the point of interest" },
				{ "\"cameras\": [ { \"eye\": [5, 5, 5], \"poi\": [0, 0, 0], " + lens + " } ]", "name" },
				{ "\"cameras\": [ " + camera + ", " + camera + " ]", "another camera is named 'c'" },
				{ "\"cameras\": [ { \"name\": \"c\", \"eye\": [5, 5, 5], \"poi\": [0, 0, 0], \"lens\": { \"type\": \"FISHEYE\" } } ]",
						"unknown type \"FISHEYE\"" },
				{ "\"cameras\": [ { \"name\": \"c\", \"eye\": [5, 5, 5], \"poi\": [0, 0, 0], \"lens\": { \"type\": \"FRUSTUM\", \"left\": -1 } } ]",
						"needs its \"right\"" },
				{ "\"cameras\": [ { \"name\": \"c\", \"eye\": [5, 5, 5], \"poi\": [0, 0, 0], \"lens\": { \"type\": \"FRUSTUM\", \"left\": 1, \"right\": -1, \"bottom\": -1, \"top\": 1, \"near\": 1, \"far\": 9 } } ]",
						"must be greater than left" },
				{ "\"renderings\": [ { \"name\": \"r\" } ]", "no \"type\"" },
				{ "\"renderings\": [ { \"name\": \"r\", \"type\": \"RAYTRACING\" } ]", "unknown type \"RAYTRACING\"" },
				{ "\"renderings\": [ { \"name\": \"r\", \"type\": \"FLAT\", \"edgeAngle\": -5 } ]", "negative" },
				{ "\"renderings\": [ { \"name\": \"r\", \"type\": \"FLAT\", \"lightGlowMode\": \"BLOOM\" } ]",
						"unknown lightGlowMode \"BLOOM\"" },
				{ "\"renderings\": [ " + rendering + ", " + rendering + " ]", "another rendering is named 'r'" },
				{ "\"cameras\": [ " + camera + " ], \"renderings\": [ " + rendering
						+ " ], \"shots\": [ { \"name\": \"s\", \"camera\": \"x\", \"rendering\": \"r\" } ]", "no camera is named 'x'" },
				{ "\"cameras\": [ " + camera + " ], \"renderings\": [ " + rendering
						+ " ], \"shots\": [ { \"name\": \"s\", \"camera\": \"c\", \"rendering\": \"y\" } ]", "no rendering is named 'y'" },
				{ "\"cameras\": [ " + camera + " ], \"renderings\": [ " + rendering
						+ " ], \"shots\": [ { \"name\": \"s\", \"camera\": \"c\", \"rendering\": \"r\" }, { \"name\": \"s\", \"camera\": \"c\", \"rendering\": \"r\" } ]",
						"another shot is named 's'" },
				{ "\"defaultShot\": \"overview\"", "no shot is named 'overview'" } };
		for (String[] c : cases) {
			String broken = file.substring(0, file.lastIndexOf('}')) + ", " + c[0] + " }";
			try {
				read(broken);
				fail("refused: " + c[0]);
			} catch (ModelIOException expected) {
				assertTrue(c[0] + " -> " + expected.getMessage(), expected.getMessage().contains(c[1]));
			}
		}
	}

	private static int[] render(World world, Lighting lighting, Shot shot) {
		PerspectiveContext p = shot.camera().getLens().toPerspectiveContext(320);
		ImageView view = new ImageView(p);
		RenderEngine engine = new RenderEngine(world, lighting, shot.camera().toCamera(), shot.rendering().getContext(), p);
		engine.setView(view);
		engine.render();
		BufferedImage image = view.getImageView();
		int[] pixels = new int[image.getWidth() * image.getHeight()];
		image.getRGB(0, 0, image.getWidth(), image.getHeight(), pixels, 0, image.getWidth());
		return pixels;
	}

	@Test
	public void testEveryShotReadRendersLikeTheShotWritten() throws IOException {
		ModelDocument original = document(world());
		ModelDocument read = read(text(original));
		for (Shot shot : original.getShots()) {
			int[] before = render(original.getWorld(), original.getLighting(), shot);
			int[] after = render(read.getWorld(), read.getLighting(), read.getShot(shot.name()));
			int drawn = 0;
			for (int i = 0; i < before.length; i++) {
				assertEquals(shot.name() + ", pixel " + i, before[i], after[i]);
				if (before[i] != before[0]) drawn++;
			}
			assertTrue(shot.name() + ": the scene is in view (" + drawn + " pixels drawn)", drawn > before.length / 20);
		}
	}

	@Test
	public void testRenderingTypes() throws IOException {
		// Every type of rendering, with the shafts forced on
		for (RenderingType type : RenderingType.values()) {
			SceneCamera camera = SceneCamera.zUp("c", new Vector4(5, 5, 5, 1), new Vector4(0, 0, 0, 1),
					new Lens(PerspectiveType.FRUSTUM, -1, 1, -0.5f, 0.5f, 1, 10));
			Shot shot = new Shot("s", camera, new Rendering("r", new RenderContext(type).setLightShafts(true)));
			ModelDocument read = read(text(ModelDocument.builder(world()).defaultShot(shot).build()));
			assertEquals(type, read.getDefaultShot().rendering().getContext().getRenderingType());
			assertEquals(Boolean.TRUE, read.getDefaultShot().rendering().getContext().getLightShafts());
		}
	}
}
