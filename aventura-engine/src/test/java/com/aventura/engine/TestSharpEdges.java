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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;

import org.junit.Test;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.context.RenderContext.RenderingType;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.Lighting;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Box;
import com.aventura.model.world.shape.Cylinder;
import com.aventura.tools.tracing.Tracer;
import com.aventura.view.ImageView;

/**
 * Tests of the edges a draftsman would draw (RenderContext.setEdgeAngle(), EdgeTopology): the sharp edges, the
 * borders and the silhouettes, and not the diagonals of the faces nor the facets of a smooth surface.
 *
 * @since Dec 2026
 */
public class TestSharpEdges {

	@Test
	public void testTopology_box() {
		System.out.println("***** Test sharp edges : the topology of a box *****");
		Box box = new Box(2, 2, 2);
		box.build();
		EdgeTopology topology = new EdgeTopology(box);
		assertEquals(12, topology.getNbTriangles());
		topology.setSharpAngle(30);
		int sharp = 0, smooth = 0;
		for (int i = 0; i < 12; i++) {
			for (int k = 0; k < 3; k++) {
				assertTrue("a closed box has no border", topology.neighbor(i, k) >= 0);
				if (topology.isSharp(i, k)) sharp++;
				else smooth++;
			}
		}
		assertEquals("its 12 edges, seen from the 2 faces on their sides", 24, sharp);
		assertEquals("the diagonal of each of its 6 faces, seen from its 2 triangles", 12, smooth);
		// With an angle above 90 degrees, no edge of a box is sharp
		topology.setSharpAngle(100);
		for (int i = 0; i < 12; i++) for (int k = 0; k < 3; k++) assertTrue(!topology.isSharp(i, k));
		assertTrue(topology.isFor(box));
	}

	@Test
	public void testImage_fewerLinesNoDiagonals() {
		System.out.println("***** Test sharp edges : a box in hidden lines, without the diagonals of its faces *****");
		Box box = new Box(2, 2, 2);
		int all = linePixels(box, RenderingType.MONOCHROME, 0);
		int sharp = linePixels(new Box(2, 2, 2), RenderingType.MONOCHROME, 30);
		assertTrue("the edges, fewer: " + sharp + " of " + all, sharp > 0 && sharp < all * 0.85);
	}

	@Test
	public void testImage_cylinderSilhouette() {
		System.out.println("***** Test sharp edges : a cylinder, its outline and not its facets *****");
		int all = linePixels(new Cylinder(3, 1, 32), RenderingType.MONOCHROME, 0);
		int outline = linePixels(new Cylinder(3, 1, 32), RenderingType.MONOCHROME, 30);
		assertTrue("the silhouettes and the circles are still drawn: " + outline, outline > 100);
		assertTrue("not the 32 facets along it: " + outline + " of " + all, outline < all * 0.6);
	}

	@Test
	public void testImage_litWithEdges_depthTested() {
		System.out.println("***** Test sharp edges : black edges over the shading, hidden behind the faces *****");
		// Seen from a corner, a box shows 3 faces: their 9 visible edges are drawn, the 3 hidden ones are not
		int lit = linePixels(new Box(2, 2, 2), RenderingType.INTERPOLATE, 30);
		int mono = linePixels(new Box(2, 2, 2), RenderingType.MONOCHROME, 30);
		assertEquals("the same edges as the hidden lines", mono, lit, mono * 0.1);
	}

	@Test
	public void testImage_sameWithSeveralThreads() {
		System.out.println("***** Test sharp edges : the edges drawn by bands of the screen, the same image as one thread *****");
		for (RenderingType type : new RenderingType[] { RenderingType.INTERPOLATE, RenderingType.MONOCHROME }) {
			for (float angle : new float[] { 0, 30 }) {
				BufferedImage one = render(new Cylinder(3, 1, 32), type, angle, 1);
				BufferedImage four = render(new Cylinder(3, 1, 32), type, angle, 4);
				int different = 0;
				for (int y = 0; y < one.getHeight(); y++) for (int x = 0; x < one.getWidth(); x++) if (one.getRGB(x, y) != four.getRGB(x, y)) different++;
				assertEquals(type + ", edge angle " + angle + ": pixels that differ", 0, different);
			}
		}
	}

	/** Renders an Element in white edges (or black over a white shading) and counts the pixels of the edges. */
	static int linePixels(com.aventura.model.world.Element element, RenderingType type, float edgeAngle) {
		BufferedImage image = render(element, type, edgeAngle, RenderContext.RENDER_THREADS_AUTO);
		Color edge = edgeColor(type);
		int n = 0;
		for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) if ((image.getRGB(x, y) & 0xFFFFFF) == (edge.getRGB() & 0xFFFFFF)) n++;
		return n;
	}

	static Color edgeColor(RenderingType type) {
		return type == RenderingType.MONOCHROME ? Color.WHITE : Color.RED;
	}

	/** Renders an Element with its edges, with the given number of threads (RenderContext.setRenderThreads()). */
	static BufferedImage render(com.aventura.model.world.Element element, RenderingType type, float edgeAngle, int threads) {
		World world = new World();
		world.setBackgroundColor(Color.BLACK);
		element.setColor(Color.WHITE);
		world.addElement(element);
		world.build();
		PerspectiveContext perspective = new PerspectiveContext(1.6f, 0.9f, 1, 100, PerspectiveType.FRUSTUM, 200);
		Camera camera = new Camera(new Vector4(6, -5, 4, 1), new Vector4(0, 0, 0, 1), Vector4.zAxis());
		ImageView view = new ImageView(perspective);
		RenderContext context = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE);
		context.setRenderingType(type);
		context.setEdgeAngle(edgeAngle);
		context.setRenderThreads(threads);
		Color edge = edgeColor(type);
		if (type != RenderingType.MONOCHROME) {
			context.setRenderingLines(true);
			context.setEdgeColor(edge);
		}
		RenderEngine engine = new RenderEngine(world, new Lighting(new AmbientLight(1f)), camera, context, perspective);
		engine.setView(view);
		boolean stats = Tracer.stats;
		Tracer.stats = false;
		try {
			engine.render();
		} finally {
			engine.close();
			Tracer.stats = stats;
		}
		return view.getImageView();
	}
}
