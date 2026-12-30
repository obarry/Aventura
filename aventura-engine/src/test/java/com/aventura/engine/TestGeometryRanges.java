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

import static org.junit.Assert.*;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.context.RenderContext.RenderingType;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.DirectionalLight;
import com.aventura.model.light.Lighting;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.world.Element;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Sphere;
import com.aventura.view.ImageView;

/**
 * The geometry stage of a big Element cut into ranges of triangles (ElementBatches, RenderContext.setGeometryRangeTriangles()):
 * it must change neither the images nor the statistics, whatever the size of the ranges and the number of threads.
 */
public class TestGeometryRanges {

	/** A scene with a big Element with a sub-Element of another color, a dense one, and a small one, all the same on every render */
	private static World createWorld() {
		World world = new World();
		world.setBackgroundColor(Color.BLACK);

		Sphere big = new Sphere(1.1f, 60); // 14,400 triangles, large on the screen
		big.setColor(new Color(60, 150, 220));
		Sphere moon = new Sphere(0.35f, 40); // 6,400 triangles, a sub-Element: another color, its own placement
		moon.setColor(new Color(230, 180, 60));
		moon.setTransformation(new Translation(new Vector3(1.3f, -0.3f, 0.5f)));
		big.addElement(moon);
		world.addElement(big);

		Sphere dense = new Sphere(0.4f, 90); // 32,400 triangles, most of them smaller than a pixel
		dense.setColor(new Color(200, 120, 60));
		dense.setTransformation(new Translation(new Vector3(-2f, 0, -0.5f)));
		world.addElement(dense);

		world.build();
		return world;
	}

	private static final class Result {
		int[] pixels;
		String stats;
	}

	private static Result render(RenderContext context, int threads, int range, boolean shadows, boolean earlyRejection) {
		System.setProperty("java.awt.headless", "true");
		context.setRenderThreads(threads);
		context.setShadowing(shadows);
		context.setGeometryRangeTriangles(range);
		World world = createWorld();
		Camera camera = new Camera(new Vector4(0, -7, 1, 1), new Vector4(-0.3f, 0, 0, 1), Vector4.zAxis());
		Lighting lighting = new Lighting(new DirectionalLight(new Vector3(-1, 0.6f, -0.6f), 0.8f), new AmbientLight(0.2f));
		PerspectiveContext perspective = new PerspectiveContext(0.8f, 0.45f, 1, 100, PerspectiveType.FRUSTUM, 240);
		ImageView view = new ImageView(perspective);
		RenderEngine engine = new RenderEngine(world, lighting, camera, context, perspective);
		engine.setView(view);
		engine.setEarlyRejection(earlyRejection);
		engine.render();
		engine.render(); // The second image, with everything allocated, as an application shows it

		Result r = new Result();
		BufferedImage img = view.getImageView();
		r.pixels = img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth());
		r.stats = engine.renderStats();
		engine.close();
		return r;
	}

	private static void assertSameResult(String message, Result expected, Result actual) {
		assertTrue(message + ": same pixels", Arrays.equals(expected.pixels, actual.pixels));
		assertEquals(message + ": same statistics", expected.stats, actual.stats);
	}

	private static void check(String name, RenderContext reference, RenderContext cut, int threads, boolean shadows, boolean earlyRejection) {
		Result whole = render(reference, threads, 0, shadows, earlyRejection);
		assertTrue(name + ": the image is not empty", Arrays.stream(whole.pixels).anyMatch(p -> (p & 0xffffff) != 0));
		for (int range : new int[] { 500, 3000, 10000 }) {
			assertSameResult(name + ", ranges of " + range, whole, render(cut, threads, range, shadows, earlyRejection));
		}
	}

	@Test
	public void testRenderingTypes_sameImagesAndStatistics() {
		System.out.println("***** Test RenderEngine : the Element cut into ranges of triangles gives the same images and statistics (FLAT, INTERPOLATE, UNLIT; 2 and 3 threads) *****");
		for (RenderingType type : new RenderingType[] { RenderingType.FLAT, RenderingType.INTERPOLATE, RenderingType.UNLIT }) {
			for (int threads : new int[] { 2, 3 }) {
				check(type + ", " + threads + " thread(s)", new RenderContext(type), new RenderContext(type), threads, false, true);
			}
		}
	}

	@Test
	public void testNoEarlyRejection_sameImagesAndStatistics() {
		System.out.println("***** Test RenderEngine : the cut into ranges, without the early rejection *****");
		check("no rejection", new RenderContext(RenderingType.INTERPOLATE), new RenderContext(RenderingType.INTERPOLATE), 2, false, false);
	}

	@Test
	public void testShadows_sameImagesAndStatistics() {
		System.out.println("***** Test RenderEngine : the cut into ranges, with shadows *****");
		check("shadows", new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS), new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS), 2, true, true);
	}

	@Test
	public void testBackFaceCulling_sameImagesAndStatistics() {
		System.out.println("***** Test RenderEngine : the cut into ranges, with back face culling *****");
		RenderContext reference = new RenderContext(RenderingType.INTERPOLATE);
		reference.setBackFaceCulling(true);
		RenderContext cut = new RenderContext(RenderingType.INTERPOLATE);
		cut.setBackFaceCulling(true);
		check("culling", reference, cut, 2, false, true);
	}

	@Test
	public void testEdgesAndNormals_sameImagesAndStatistics() {
		System.out.println("***** Test RenderEngine : the cut into ranges, with the edges drawn (every edge, then only the sharp ones) *****");
		RenderContext reference = new RenderContext(RenderingType.UNLIT);
		reference.setRenderingLines(true);
		RenderContext cut = new RenderContext(RenderingType.UNLIT);
		cut.setRenderingLines(true);
		check("edges", reference, cut, 2, false, true);
		reference.setEdgeAngle(30);
		cut.setEdgeAngle(30);
		check("sharp edges (no cut)", reference, cut, 2, false, true);
	}

	@Test
	public void testThreads_sameAsOneThread() {
		System.out.println("***** Test RenderEngine : the bands, the sort and the statistics shared by the threads give what one thread gives *****");
		for (RenderingType type : new RenderingType[] { RenderingType.FLAT, RenderingType.INTERPOLATE, RenderingType.UNLIT }) {
			for (boolean lines : new boolean[] { false, true }) {
				RenderContext one = new RenderContext(type).setRenderingLines(lines);
				Result alone = render(one, 1, 0, false, true);
				for (int threads : new int[] { 2, 3, 4 }) {
					RenderContext several = new RenderContext(type).setRenderingLines(lines);
					assertSameResult(type + (lines ? " with edges" : "") + ", " + threads + " threads against one", alone,
							render(several, threads, RenderContext.DEFAULT_GEOMETRY_RANGE_TRIANGLES, false, true));
				}
			}
		}
	}

	@Test
	public void testWorldProject_sameWorldPositionsWithThreads() {
		System.out.println("***** Test RenderEngine : the World positions of the vertices put by several threads are those of World.worldProject() *****");
		System.setProperty("java.awt.headless", "true");
		World world = createWorld();
		RenderContext context = new RenderContext(RenderingType.FLAT);
		context.setRenderThreads(3);
		Camera camera = new Camera(new Vector4(0, -7, 1, 1), new Vector4(-0.3f, 0, 0, 1), Vector4.zAxis());
		Lighting lighting = new Lighting(new DirectionalLight(new Vector3(-1, 0.6f, -0.6f), 0.8f), new AmbientLight(0.2f));
		PerspectiveContext perspective = new PerspectiveContext(0.8f, 0.45f, 1, 100, PerspectiveType.FRUSTUM, 240);
		RenderEngine engine = new RenderEngine(world, lighting, camera, context, perspective);
		engine.setView(new ImageView(perspective));
		engine.render();
		engine.close();

		int checked = 0;
		List<Element> elements = new ArrayList<Element>(world.getElements());
		for (int i = 0; i < elements.size(); i++) {
			Element e = elements.get(i);
			if (!e.isLeaf()) elements.addAll(e.getSubElements());
			for (int v = 0; v < e.getNbVertices(); v++) {
				Vector4 expected = e.getTransformation().times(e.getVertex(v).getPos());
				Vector4 actual = e.getVertex(v).getWorldPos();
				assertNotNull(actual);
				assertEquals(expected.getX(), actual.getX(), 0f);
				assertEquals(expected.getY(), actual.getY(), 0f);
				assertEquals(expected.getZ(), actual.getZ(), 0f);
				assertEquals(expected.getW(), actual.getW(), 0f);
				checked++;
			}
		}
		assertTrue("more vertices than a chunk: " + checked, checked > 2 * BandRasterizer.CHUNK);
	}

	@Test
	public void testRenderContext_setting() {
		System.out.println("***** Test RenderContext : the size of the geometry ranges *****");
		RenderContext context = new RenderContext(RenderingType.FLAT);
		assertEquals(RenderContext.DEFAULT_GEOMETRY_RANGE_TRIANGLES, context.getGeometryRangeTriangles());
		context.setGeometryRangeTriangles(0);
		assertEquals(0, context.getGeometryRangeTriangles());
		assertEquals("copied", 4000, new RenderContext(context.setGeometryRangeTriangles(4000)).getGeometryRangeTriangles());
		try {
			context.setGeometryRangeTriangles(-1);
			fail("a negative size is refused");
		} catch (IllegalArgumentException expected) {
			// ok
		}
		try {
			RenderContext.RENDER_STANDARD_FLAT.setGeometryRangeTriangles(100);
			fail("a preset is immutable");
		} catch (IllegalStateException expected) {
			// ok
		}
	}

	@Test
	public void testElementBatches_rangesInTheOrderOfTheTriangles() {
		System.out.println("***** Test ElementBatches : an Element alone is cut into ranges, followed by its sub-Elements *****");
		Sphere big = new Sphere(1f, 30); // 3,600 triangles
		Sphere sub = new Sphere(0.2f, 10); // 400 triangles
		big.addElement(sub);
		Sphere small = new Sphere(0.2f, 10);
		World world = new World();
		world.addElement(big);
		world.addElement(small);
		world.build();

		ElementBatches<Void> batches = new ElementBatches<Void>();
		batches.cut(world.getElements(), null, 2, null, 1000);
		// 4,400 triangles in all, 2 threads: batches of 550: the big Element alone, then its sub-Element (a sub-tree alone), then the small one
		List<Integer> ends = new ArrayList<Integer>();
		int expectedFirst = 0;
		for (int b = 0; b < batches.size(); b++) {
			ElementBatches.Batch<Void> batch = batches.get(b);
			if (batch.isRange()) {
				assertSame(big, batch.element);
				assertFalse(batch.withSubElements);
				assertEquals("contiguous ranges", expectedFirst, batch.firstTriangle);
				assertTrue(batch.endTriangle - batch.firstTriangle <= 1000);
				assertEquals(batch.firstTriangle == 0, batch.isFirstRange());
				expectedFirst = batch.endTriangle;
				ends.add(batch.endTriangle);
			} else {
				assertFalse(batch.isFirstRange());
			}
		}
		assertEquals("all the triangles, in 4 ranges", Arrays.asList(1000, 2000, 3000, 3600), ends);
		assertEquals(List.of(big), batches.rangedElements());
		assertSame("the sub-Element comes after the ranges of its parent", sub, batches.get(4).element);
		assertSame(small, batches.get(5).element);
		assertEquals(6, batches.size());

		batches.cut(world.getElements(), null, 2, null);
		assertTrue("no ranges unless asked", batches.rangedElements().isEmpty());
		for (int b = 0; b < batches.size(); b++) assertFalse(batches.get(b).isRange());
		batches.cut(world.getElements(), null, 2, null, 5000);
		assertTrue("an Element smaller than a range is not cut", batches.rangedElements().isEmpty());
	}
}
