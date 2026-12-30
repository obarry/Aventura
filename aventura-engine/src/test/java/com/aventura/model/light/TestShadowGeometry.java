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

package com.aventura.model.light;

import static org.junit.Assert.*;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Arrays;

import org.junit.Test;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.engine.RasterizerStats;
import com.aventura.engine.RenderEngine;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Sphere;
import com.aventura.model.world.shape.Trellis;
import com.aventura.view.ImageView;

/**
 * The geometry stage of the shadow maps: the triangles that cover no texel center left out before they are listed, and the
 * big Elements cut into ranges of triangles, give the same images and the same counters as without (ShadowingLight).
 */
public class TestShadowGeometry {

	private static final class Result {
		int[] pixels;
		final StringBuilder counters = new StringBuilder();
		long skipped;
	}

	/** rejection: TRUE to always leave out the triangles covering no texel center, FALSE never; range: size of the ranges, 0 for none */
	private static Result render(Boolean rejection, int range, int threads) {
		System.setProperty("java.awt.headless", "true");
		World world = new World();
		world.setBackgroundColor(Color.BLACK);
		Trellis floor = new Trellis(40, 40, 120, 120, (com.aventura.model.texture.Texture) null); // 28,800 triangles, a plane z = 0
		floor.setColor(new Color(150, 150, 150));
		world.addElement(floor);
		Sphere ball = new Sphere(1.5f, 80); // 25,600 triangles, closed: the faces away from the light are not drawn into the maps
		ball.setColor(new Color(200, 100, 60));
		ball.setTransformation(new Translation(new Vector3(0, 0, 2)));
		world.addElement(ball);
		world.build();

		DirectionalLight sun = new DirectionalLight(new Vector3(1, 0.5f, -1), 0.6f);
		SpotLight spot = new SpotLight(new Vector4(-6, -6, 8, 1), new Vector3(1, 1, -1.5f), 40f, 0.6f, 0.6f, 0.4f);
		PointLight point = new PointLight(new Vector4(5, -4, 6, 1), 30f, 0.6f);
		Lighting lighting = new Lighting(sun, new AmbientLight(0.2f));
		lighting.addSpotLight(spot);
		lighting.addPointLight(point);
		for (ShadowingLight light : lighting.getShadowingLights()) {
			light.setShadowMapSize(128); // Small maps: most of the triangles are smaller than a texel
			light.setEarlyRejection(rejection);
		}

		PerspectiveContext perspective = new PerspectiveContext(1.6f, 0.9f, 1, 100, PerspectiveType.FRUSTUM, 100);
		RenderContext context = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS);
		context.setRenderThreads(threads);
		context.setGeometryRangeTriangles(range);
		Camera camera = new Camera(new Vector4(0, -10, 5, 1), new Vector4(0, 0, 1, 1), Vector4.zAxis());
		ImageView view = new ImageView(perspective);
		RenderEngine engine = new RenderEngine(world, lighting, camera, context, perspective);
		engine.setView(view);
		engine.render();
		engine.render();

		Result r = new Result();
		BufferedImage image = view.getImageView();
		r.pixels = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
		for (ShadowingLight light : lighting.getShadowingLights()) {
			RasterizerStats s = light.getShadowMapStats();
			r.counters.append(light.getClass().getSimpleName()).append(": ").append(s.getTrianglesThisFrame()).append(" triangles, ")
					.append(s.getTrianglesWithLines()).append(" with lines, ").append(s.getTrianglesWithPixels()).append(" with pixels, ")
					.append(s.getTotalRenderedPixels()).append(" / ").append(s.getTotalDiscardedPixels()).append(" pixels, ")
					.append(light.getCulledShadowTriangles()).append(" culled\n");
			r.skipped += light.skippedSmallTriangles();
		}
		engine.close();
		return r;
	}

	@Test
	public void testRejectionAndRanges_sameImagesAndCounters() {
		System.out.println("***** Test ShadowingLight : the triangles covering no texel center left out, and the Elements cut into ranges, give the same maps *****");
		for (int threads : new int[] { 1, 2, 3 }) {
			Result reference = render(Boolean.FALSE, 0, threads);
			assertTrue("the image is not empty", Arrays.stream(reference.pixels).anyMatch(p -> (p & 0xffffff) != 0));
			assertEquals("nothing left out", 0, reference.skipped);
			for (Boolean rejection : new Boolean[] { Boolean.TRUE, null }) {
				for (int range : new int[] { 0, 700, 10000 }) {
					Result r = render(rejection, range, threads);
					String name = threads + " thread(s), rejection " + rejection + ", ranges of " + range;
					assertTrue(name + ": same pixels", Arrays.equals(reference.pixels, r.pixels));
					assertEquals(name + ": same counters", reference.counters.toString(), r.counters.toString());
					if (rejection != null) {
						assertTrue(name + ": triangles are left out: " + r.skipped, r.skipped > 1000);
					}
				}
			}
		}
	}

	@Test
	public void testRejection_automaticChoice() {
		System.out.println("***** Test ShadowingLight : the triangles covering no texel center are tested only when the map is small for the model *****");
		// 128 x 128 texels against 54,400 triangles: tested
		assertTrue("small maps, many triangles: tested", render(null, 0, 1).skipped > 1000);
	}
}
