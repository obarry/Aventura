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
package com.aventura.engine;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import java.awt.Color;
import java.awt.image.BufferedImage;

import org.junit.Test;

import com.aventura.context.PerspectiveContext;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.Lighting;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.math.vector.Vector4;
import com.aventura.tools.tracing.Tracer;
import com.aventura.view.ImageView;

/**
 * Tests of an orthographic view: switching the projection of a view while the application runs
 * (PerspectiveContext.setPerspectiveType(), setPPU()), and the highlights and reflections of an orthographic view, seen
 * along parallel rays. The scene is the one of TestEmission: a plane seen from above, a box on it, an image of 96 x 54
 * pixels.
 *
 * @since Dec 2026
 */
public class TestOrthographicView {

	/** The camera of the scene, 9 above the plane, looking down */
	private static Camera camera() {
		return new Camera(new Vector4(0, -0.01f, 9, 1), new Vector4(0, 0, 0, 1), Vector4.zAxis());
	}

	/** A perspective of the scene: a window of 1.6 x 0.9 at 1 from the eye, 60 pixels per unit (96 x 54 pixels) */
	private static PerspectiveContext frustum() {
		return new PerspectiveContext(1.6f, 0.9f, 1, 100, PerspectiveType.FRUSTUM, 60);
	}

	/** Renders the scene with the given engine and view, then closes the engine */
	private static int[] render(RenderEngine engine, ImageView view) {
		engine.setView(view);
		boolean stats = Tracer.stats;
		Tracer.stats = false;
		try {
			engine.render();
		} finally {
			Tracer.stats = stats;
		}
		BufferedImage image = view.getImageView();
		return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
	}

	@Test
	public void testSetPerspectiveType_keepsTheBounds() {
		System.out.println("***** Test orthographic view : the type of projection changes, not the window *****");
		PerspectiveContext context = frustum();
		context.setPerspectiveType(PerspectiveType.ORTHOGRAPHIC);
		assertEquals(PerspectiveType.ORTHOGRAPHIC, context.getPerspectiveType());
		assertEquals(1.6f, context.getPerspective().getWidth(), 1e-6);
		assertEquals(0.9f, context.getPerspective().getHeight(), 1e-6);
		assertEquals(1f, context.getPerspective().getNear(), 1e-6);
		assertEquals(101f, context.getPerspective().getFar(), 1e-4);
		context.setPerspectiveType(PerspectiveType.FRUSTUM);
		assertEquals(PerspectiveType.FRUSTUM, context.getPerspectiveType());
		assertEquals(1.6f, context.getPerspective().getWidth(), 1e-6);
	}

	@Test
	public void testSetPPU_resizesTheWindow() {
		System.out.println("***** Test orthographic view : the pixels per unit are the scale of the image *****");
		PerspectiveContext context = frustum();
		context.setPPU(6);
		assertEquals(6, context.getPPU());
		assertEquals(96, context.getPixelWidth()); // The image keeps its pixels
		assertEquals(16f, context.getPerspective().getWidth(), 1e-6);
		assertEquals(9f, context.getPerspective().getHeight(), 1e-6);
		assertEquals(-8f, context.getPerspective().getLeft(), 1e-6); // Centered on the line of sight
	}

	@Test
	public void testSwitchWhileRunning_sameImageAsAViewBuiltSo() {
		System.out.println("***** Test orthographic view : a view switched to orthographic and back, the same images as views built so *****");
		TestEmission.Scene scene = new TestEmission.Scene();
		Lighting lighting = TestEmission.sunAndAmbient();
		Camera camera = camera();
		PerspectiveContext context = frustum();
		ImageView view = new ImageView(context);
		RenderEngine engine = new RenderEngine(scene.world, lighting, camera, scene.context, context);
		try {
			int[] frustum = render(engine, view);
			// Orthographic, 16 x 9 seen at every distance
			context.setPerspectiveType(PerspectiveType.ORTHOGRAPHIC);
			context.setPPU(6);
			int[] orthographic = render(engine, view);
			PerspectiveContext built = new PerspectiveContext(16f, 9f, 1, 100, PerspectiveType.ORTHOGRAPHIC, 6);
			RenderEngine other = new RenderEngine(scene.world, lighting, camera, scene.context, built);
			try {
				assertArrayEquals("Orthographic", render(other, new ImageView(built)), orthographic);
			} finally {
				other.close();
			}
			assertNotEquals("Not the perspective image", frustum[96 * 27 + 10], orthographic[96 * 27 + 10]);
			// And back
			context.setPerspectiveType(PerspectiveType.FRUSTUM);
			context.setPPU(60);
			assertArrayEquals("Back to the perspective", frustum, render(engine, view));
		} finally {
			engine.close();
		}
	}

	@Test
	public void testHighlights_sameAtEveryPointOfAFlatSurface() {
		System.out.println("***** Test orthographic view : parallel rays, the same highlight all over a flat surface lit by the sun *****");
		TestEmission.Scene scene = new TestEmission.Scene();
		scene.plane.setSpecularColor(Color.WHITE);
		scene.plane.setSpecularExp(4);
		Lighting lighting = TestMetalMaterials.sunAbove();
		// Perspective: the rays go from the eye, the highlight is brighter under the eye than at the corners
		PerspectiveContext context = frustum();
		int[] frustum = render(new RenderEngine(scene.world, lighting, camera(), scene.context, context), new ImageView(context));
		int corner = 96 * 5 + 12, otherCorner = 96 * 48 + 84; // Near two corners of the image, on the plane in both views
		assertNotEquals("Perspective", frustum[corner], frustum[otherCorner]);
		// Orthographic, 9.6 x 5.4: all the rays are parallel, a flat surface under the sun is the same everywhere
		PerspectiveContext ortho = new PerspectiveContext(9.6f, 5.4f, 1, 100, PerspectiveType.ORTHOGRAPHIC, 10);
		int[] orthographic = render(new RenderEngine(scene.world, lighting, camera(), scene.context, ortho), new ImageView(ortho));
		assertEquals("Orthographic", orthographic[corner], orthographic[otherCorner]);
		assertEquals("Orthographic", orthographic[corner], orthographic[96 * 5 + 84]);
	}
}
