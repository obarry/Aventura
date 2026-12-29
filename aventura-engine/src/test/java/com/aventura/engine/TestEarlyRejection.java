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
import java.util.Arrays;

import org.junit.Test;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.context.RenderContext.RenderingType;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.DirectionalLight;
import com.aventura.model.light.Lighting;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Sphere;
import com.aventura.model.world.triangle.Triangle;
import com.aventura.view.ImageView;

/**
 * The early rejection of the triangles that cover no pixel center, in the geometry stage (RenderEngine, performance
 * audit R4 moved before the preparation of the triangle): it must change neither the images nor the statistics, only
 * the time. Each test renders the same scene with the rejection and without it (RenderEngine.setEarlyRejection()) and
 * compares the pixels and the counters of the rasterizer.
 */
public class TestEarlyRejection {

	/**
	 * A scene of 160 x 90 pixels with what the early rejection has to get right: a dense sphere whose triangles are mostly
	 * smaller than a pixel, a large triangle that the near plane cuts, and a large one facing the camera.
	 */
	private static World createWorld() {
		World world = new World();
		world.setBackgroundColor(Color.BLACK);

		Sphere dense = new Sphere(0.55f, 90); // 32,400 triangles over about 28 pixels across: most cover no pixel center
		dense.setColor(new Color(200, 120, 60));
		world.addElement(dense);

		// A triangle from behind the camera to far ahead: the near plane cuts it, so it has no meaningful projection
		Element floor = new Element("floor", false);
		Vertex a = floor.createVertex(new Vector4(-6, -12, -2.5f, 1));
		Vertex b = floor.createVertex(new Vector4(6, -12, -2.5f, 1));
		Vertex c = floor.createVertex(new Vector4(0, 20, -2.5f, 1));
		Triangle cut = new Triangle(a, b, c);
		cut.setRectoVerso(true);
		floor.addTriangle(cut);
		floor.setColor(new Color(70, 140, 200));
		floor.calculateNormals();
		world.addElement(floor);

		// A large triangle in the screen and a tiny one next to it
		Element flat = new Element("flat", false);
		Vertex d = flat.createVertex(new Vector4(-4, 6, 1, 1));
		Vertex e = flat.createVertex(new Vector4(-2, 6, 1, 1));
		Vertex f = flat.createVertex(new Vector4(-3, 6, 2.5f, 1));
		Triangle large = new Triangle(d, e, f);
		large.setRectoVerso(true);
		flat.addTriangle(large);
		Vertex g = flat.createVertex(new Vector4(3, 6, 1, 1));
		Vertex h = flat.createVertex(new Vector4(3.004f, 6, 1, 1));
		Vertex i = flat.createVertex(new Vector4(3, 6, 1.004f, 1));
		Triangle tiny = new Triangle(g, h, i);
		tiny.setRectoVerso(true);
		flat.addTriangle(tiny);
		flat.setColor(new Color(120, 200, 90));
		flat.calculateNormals();
		world.addElement(flat);

		world.build();
		return world;
	}

	/** The pixels and the counters of one image */
	private static final class Result {
		int[] pixels;
		int renderedTriangles, trianglesWithLines, trianglesWithPixels;
		long renderedPixels, discardedPixels;
		String stats;
		int leftOut;
	}

	private static Result render(boolean rejection, RenderContext context, int threads, boolean shadows) {
		System.setProperty("java.awt.headless", "true");
		context.setRenderThreads(threads);
		context.setShadowing(shadows);
		World world = createWorld();
		Camera camera = new Camera(new Vector4(0, -8, 0, 1), new Vector4(0, 0, 0, 1), Vector4.zAxis());
		Lighting lighting = new Lighting(new DirectionalLight(new Vector3(-1, 0.6f, -0.6f), 0.8f), new AmbientLight(0.2f));
		PerspectiveContext perspective = new PerspectiveContext(0.8f, 0.45f, 1, 100, PerspectiveType.FRUSTUM, 200);
		ImageView view = new ImageView(perspective);
		RenderEngine engine = new RenderEngine(world, lighting, camera, context, perspective);
		engine.setView(view);
		engine.setEarlyRejection(rejection);
		engine.render();
		engine.render(); // The second image, with everything allocated, as an application shows it

		Result r = new Result();
		BufferedImage img = view.getImageView();
		r.pixels = img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth());
		RasterizerStats stats = engine.getRasterizerStats();
		r.renderedTriangles = stats.getTrianglesThisFrame();
		r.trianglesWithLines = stats.getTrianglesWithLines();
		r.trianglesWithPixels = stats.getTrianglesWithPixels();
		r.renderedPixels = stats.getTotalRenderedPixels();
		r.discardedPixels = stats.getTotalDiscardedPixels();
		r.stats = engine.renderStats();
		java.util.regex.Matcher m = java.util.regex.Pattern.compile("covering no pixel center: (\\d+)").matcher(r.stats);
		assertTrue(r.stats, m.find());
		r.leftOut = Integer.parseInt(m.group(1));
		engine.close();
		return r;
	}

	private static void assertSame(String message, Result with, Result without) {
		assertTrue(message + ": same pixels", Arrays.equals(without.pixels, with.pixels));
		assertEquals(message + ": triangles recorded by the rasterizer", without.renderedTriangles, with.renderedTriangles);
		assertEquals(message + ": triangles with lines", without.trianglesWithLines, with.trianglesWithLines);
		assertEquals(message + ": triangles with pixels", without.trianglesWithPixels, with.trianglesWithPixels);
		assertEquals(message + ": rendered pixels", without.renderedPixels, with.renderedPixels);
		assertEquals(message + ": discarded pixels", without.discardedPixels, with.discardedPixels);
		// The whole text of the statistics, but the number of triangles left out
		assertEquals(message + ": statistics", without.stats.replaceAll("covering no pixel center: \\d+", "covering no pixel center: N"),
				with.stats.replaceAll("covering no pixel center: \\d+", "covering no pixel center: N"));
	}

	private void check(String name, RenderContext with, RenderContext without, int threads, boolean shadows) {
		Result on = render(true, with, threads, shadows);
		Result off = render(false, without, threads, shadows);
		assertSame(name, on, off);
		assertEquals(name + ": nothing left out without the rejection", 0, off.leftOut);
		assertTrue(name + ": with it, most triangles are left out: " + on.leftOut, on.leftOut > 5000);
		assertTrue(name + ": and the image is not empty", Arrays.stream(on.pixels).anyMatch(p -> (p & 0xffffff) != 0));
	}

	@Test
	public void testRenderingTypes_sameImagesAndStatistics() {
		System.out.println("***** Test RenderEngine : the early rejection changes neither the images nor the statistics (FLAT, INTERPOLATE, UNLIT; 1 and 2 threads) *****");
		RenderingType[] types = { RenderingType.FLAT, RenderingType.INTERPOLATE, RenderingType.UNLIT };
		for (RenderingType type : types) {
			for (int threads : new int[] { 1, 2 }) {
				check(type + ", " + threads + " thread(s)", new RenderContext(type), new RenderContext(type), threads, false);
			}
		}
	}

	@Test
	public void testShadows_sameImagesAndStatistics() {
		System.out.println("***** Test RenderEngine : the early rejection changes neither the images nor the statistics, with shadows *****");
		for (int threads : new int[] { 1, 2 }) {
			check("shadows, " + threads + " thread(s)", new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS),
					new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS), threads, true);
		}
	}

	@Test
	public void testBackFaceCulling_sameImagesAndStatistics() {
		System.out.println("***** Test RenderEngine : the early rejection counts the back faces as before (back face culling) *****");
		RenderContext with = new RenderContext(RenderingType.INTERPOLATE);
		with.setBackFaceCulling(true);
		RenderContext without = new RenderContext(RenderingType.INTERPOLATE);
		without.setBackFaceCulling(true);
		for (int threads : new int[] { 1, 2 }) {
			check("culling, " + threads + " thread(s)", with, without, threads, false);
		}
		without.setBackFaceCulling(false);
		with.setBackFaceCulling(false);
		check("no culling", with, without, 2, false);
	}

	@Test
	public void testEdgesAndNormals_noTriangleLeftOut() {
		System.out.println("***** Test RenderEngine : with edges, normals or in LINE and MONOCHROME renderings, no triangle is left out *****");
		RenderContext lines = new RenderContext(RenderingType.INTERPOLATE);
		lines.setRenderingLines(true);
		RenderContext normals = new RenderContext(RenderingType.FLAT);
		normals.setDisplayNormals(true);
		RenderContext[] contexts = { lines, normals, new RenderContext(RenderingType.LINE), new RenderContext(RenderingType.MONOCHROME) };
		for (int k = 0; k < contexts.length; k++) {
			Result on = render(true, contexts[k], 1, false);
			assertEquals("context " + k + ": no triangle left out", 0, on.leftOut);
		}
		// The faces with their edges: the same image whatever the switch (nothing to compare, nothing is left out)
		Result on = render(true, lines, 2, false);
		Result off = render(false, lines, 2, false);
		assertTrue("edges: same pixels", Arrays.equals(off.pixels, on.pixels));
	}
}
