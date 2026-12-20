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
package com.aventura.io;

import static org.junit.Assert.*;

import java.nio.file.Path;
import java.util.List;

import org.junit.Test;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.Lighting;
import com.aventura.model.perspective.Perspective;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.world.World;

/**
 * Tests of the scene of a document: the Lens, the SceneCamera, the Rendering, the Shot, and the builder of the
 * ModelDocument that holds them.
 */
public class TestScene {

	private static final Lens LENS = new Lens(PerspectiveType.FRUSTUM, -0.8f, 0.8f, -0.45f, 0.45f, 1, 100);

	private static void assertSameBits(float[] expected, float[] actual) {
		assertEquals(expected.length, actual.length);
		for (int i = 0; i < expected.length; i++) {
			assertEquals("index " + i, Float.floatToIntBits(expected[i]), Float.floatToIntBits(actual[i]));
		}
	}

	private static float[] bounds(Perspective p) {
		return new float[] { p.getLeft(), p.getRight(), p.getBottom(), p.getTop(), p.getNear(), p.getFar() };
	}

	private static void assertSameProjection(Perspective expected, Perspective actual) {
		assertEquals(expected.getType(), actual.getType());
		assertSameBits(bounds(expected), bounds(actual));
		for (int row = 0; row < 4; row++) {
			for (int col = 0; col < 4; col++) {
				assertEquals(Float.floatToIntBits(expected.getProjection().get(row, col)),
						Float.floatToIntBits(actual.getProjection().get(row, col)));
			}
		}
	}

	@Test
	public void testLensGivesBackThePerspective() {
		// Built from its width, height, near distance and depth, as the demos do: far = dist + depth
		PerspectiveContext original = new PerspectiveContext(800, 1.5f, 0.9f, 0.1f, 4000, PerspectiveType.FRUSTUM);
		Lens lens = Lens.of(original.getPerspective());
		PerspectiveContext again = lens.toPerspectiveContext(800);
		assertSameProjection(original.getPerspective(), again.getPerspective());
		assertEquals(original.getPixelWidth(), again.getPixelWidth());
		assertEquals(original.getPixelHeight(), again.getPixelHeight());

		PerspectiveContext withPPU = new PerspectiveContext(0.8f, 0.45f, 1, 100, PerspectiveType.FRUSTUM, 1000);
		PerspectiveContext againWithPPU = Lens.of(withPPU.getPerspective()).toPerspectiveContextWithPPU(1000);
		assertSameProjection(withPPU.getPerspective(), againWithPPU.getPerspective());
		assertEquals(800, againWithPPU.getPixelWidth());
		assertEquals(450, againWithPPU.getPixelHeight());
	}

	@Test
	public void testAsymmetricLens() {
		Lens lens = new Lens(PerspectiveType.ORTHOGRAPHIC, -10, 30, -5, 15, 1, 400);
		PerspectiveContext context = lens.toPerspectiveContext(400);
		assertEquals(lens, Lens.of(context.getPerspective()));
		assertEquals(PerspectiveType.ORTHOGRAPHIC, context.getPerspectiveType());
		assertEquals(400, context.getPixelWidth());
		assertEquals(200, context.getPixelHeight());
	}

	@Test
	public void testLensChecked() {
		assertRefused(() -> new Lens(null, -1, 1, -1, 1, 1, 10), "type");
		assertRefused(() -> new Lens(PerspectiveType.FRUSTUM, 1, -1, -1, 1, 1, 10), "right");
		assertRefused(() -> new Lens(PerspectiveType.FRUSTUM, -1, 1, 1, 1, 1, 10), "top");
		assertRefused(() -> new Lens(PerspectiveType.FRUSTUM, -1, 1, -1, 1, 10, 10), "far");
		assertRefused(() -> new Lens(PerspectiveType.FRUSTUM, -1, 1, -1, 1, 0, 10), "near");
		assertRefused(() -> new Lens(PerspectiveType.FRUSTUM, Float.NaN, 1, -1, 1, 1, 10), "finite");
		new Lens(PerspectiveType.ORTHOGRAPHIC, -1, 1, -1, 1, 0, 10); // an orthographic lens may start at the eye
	}

	private static void assertRefused(Runnable r, String message) {
		try {
			r.run();
			fail("refused: " + message);
		} catch (IllegalArgumentException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains(message));
		}
	}

	@Test
	public void testSceneCameraGivesBackTheCamera() {
		Vector4 eye = new Vector4(-21, -13.5f, 17.9f, 1), poi = new Vector4(-9, -2, 21.5f, 1);
		Camera original = new Camera(eye, poi, Vector4.zAxis());
		SceneCamera camera = SceneCamera.zUp("orbit", eye, poi, LENS);
		Camera again = camera.toCamera();
		for (int row = 0; row < 4; row++) {
			for (int col = 0; col < 4; col++) {
				assertEquals(Float.floatToIntBits(original.getMatrix().get(row, col)),
						Float.floatToIntBits(again.getMatrix().get(row, col)));
			}
		}
		// Copies: the camera cannot change behind the document
		eye.setX(100);
		camera.getPoi().setX(100);
		assertEquals(-21, camera.getEye().getX(), 0);
		assertEquals(-9, camera.getPoi().getX(), 0);
		assertEquals(new Vector4(0, 0, 1, 0), camera.getUp());
	}

	@Test
	public void testSceneCameraChecked() {
		Vector4 p = new Vector4(1, 2, 3, 1);
		assertRefused(() -> SceneCamera.zUp(" ", p, new Vector4(0, 0, 0, 1), LENS), "name");
		assertRefused(() -> SceneCamera.zUp("c", p, new Vector4(1, 2, 3, 1), LENS), "the eye is the point of interest");
		assertRefused(() -> SceneCamera.zUp("c", p, new Vector4(1, 2, 0, 1), LENS), "along the line of sight");
		assertRefused(() -> SceneCamera.zUp("c", p, null, LENS), "point of interest");
		assertRefused(() -> SceneCamera.zUp("c", p, new Vector4(0, 0, 0, 1), null), "lens");
	}

	@Test
	public void testRenderingIsAFrozenCopy() {
		RenderContext context = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS).setMipmapping(true);
		Rendering rendering = new Rendering("quality", context);
		context.setShadowing(false);
		assertTrue(rendering.getContext().isShadowing());
		assertTrue(rendering.getContext().isMipmapping());
		assertTrue(rendering.getContext().isFrozen());
		assertRefused(() -> new Rendering("", context), "name");
		assertRefused(() -> new Rendering("r", null), "RenderContext");
	}

	@Test
	public void testBuilder() {
		World world = new World();
		Lighting lighting = new Lighting();
		SceneCamera orbit = SceneCamera.zUp("orbit", new Vector4(5, 5, 5, 1), new Vector4(0, 0, 0, 1), LENS);
		SceneCamera spare = SceneCamera.zUp("spare", new Vector4(5, 0, 5, 1), new Vector4(0, 0, 0, 1), LENS);
		Rendering quality = new Rendering("quality", RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS);
		Rendering fast = new Rendering("fast", RenderContext.RENDER_STANDARD_FLAT);
		Shot overview = new Shot("overview", orbit, quality);
		Shot draft = new Shot("draft", orbit, fast);

		ModelDocument document = ModelDocument.builder(world).lighting(lighting).shot(draft).camera(spare)
				.defaultShot(overview).build();
		assertSame(world, document.getWorld());
		assertSame(lighting, document.getLighting());
		// A shot brings its camera and its rendering; the default shot is a shot of the document
		assertEquals(List.of(orbit, spare), document.getCameras());
		assertEquals(List.of(fast, quality), document.getRenderings());
		assertEquals(List.of(draft, overview), document.getShots());
		assertSame(overview, document.getDefaultShot());
		assertSame(draft, document.getShot("draft"));
		assertNull(document.getShot("nothing"));
		assertFalse(document.isRead());

		// Unique names: the same object again changes nothing, another of the same name is refused
		ModelDocument.Builder b = ModelDocument.builder(world).shot(overview).shot(overview);
		assertRefused(() -> b.camera(SceneCamera.zUp("orbit", new Vector4(1, 1, 1, 1), new Vector4(0, 0, 0, 1), LENS)),
				"another camera named 'orbit'");
		assertRefused(() -> b.rendering(new Rendering("quality", RenderContext.RENDER_STANDARD_FLAT)),
				"another rendering named 'quality'");
		assertRefused(() -> b.shot(new Shot("overview", orbit, fast)), "another shot named 'overview'");
		assertEquals(1, b.build().getShots().size());

		try {
			document.getShots().add(draft);
			fail("an unmodifiable list");
		} catch (UnsupportedOperationException expected) {
		}
	}

	@Test
	public void testToBuilderKeepsTheSource() {
		Path file = Path.of("scene.av3d");
		World world = new World();
		Shot shot = new Shot("s", SceneCamera.zUp("c", new Vector4(5, 5, 5, 1), new Vector4(0, 0, 0, 1), LENS),
				new Rendering("r", RenderContext.RENDER_STANDARD_FLAT));
		ModelDocument read = ModelDocument.builder(world).defaultShot(shot)
				.source(file, new FormatVersion(1, 0), "Aventura 3D 3.5.0", List.of("a warning")).build();
		Lighting lighting = new Lighting();
		ModelDocument changed = read.toBuilder().lighting(lighting).build();
		assertSame(lighting, changed.getLighting());
		assertSame(shot, changed.getDefaultShot());
		assertEquals(file, changed.getSourceFile());
		assertEquals(new FormatVersion(1, 0), changed.getSourceVersion());
		assertEquals("Aventura 3D 3.5.0", changed.getGenerator());
		assertEquals(List.of("a warning"), changed.getWarnings());
		assertTrue(changed.isRead());
	}
}
