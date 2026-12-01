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
import com.aventura.math.vector.Vector4;
import com.aventura.model.atmosphere.Atmosphere;
import com.aventura.model.atmosphere.Haze;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.Lighting;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.BackgroundGradient;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Trellis;
import com.aventura.tools.tracing.Tracer;
import com.aventura.view.ImageView;

/**
 * Tests of the background gradient (World.setBackgroundGradient(), BackgroundGradient, BackgroundRenderer), and of the
 * haze that fades into it.
 *
 * @since Dec 2026
 */
public class TestBackgroundGradient {

	static final Color ZENITH = new Color(20, 40, 120), HORIZON = new Color(220, 200, 180), NADIR = new Color(40, 30, 20);

	@Test
	public void testGradient_byElevation() {
		System.out.println("***** Test background gradient : the color by the elevation *****");
		BackgroundGradient gradient = new BackgroundGradient(ZENITH, HORIZON, NADIR);
		assertEquals(ZENITH.getRGB() & 0xFFFFFF, gradient.rgbAt(0, 0, 3));
		assertEquals(NADIR.getRGB() & 0xFFFFFF, gradient.rgbAt(0, 0, -1));
		assertEquals(HORIZON.getRGB() & 0xFFFFFF, gradient.rgbAt(1, 1, 0));
		// 30 degrees up: sin = 0.5, half way from the horizon to the zenith
		int half = gradient.rgbAt(Math.cos(Math.toRadians(30)), 0, 0.5);
		assertEquals((HORIZON.getRed() + ZENITH.getRed()) / 2.0, (half >> 16) & 255, 1);
		assertEquals((HORIZON.getBlue() + ZENITH.getBlue()) / 2.0, half & 255, 1);
	}

	@Test
	public void testImage_fromTheZenithToTheNadir() {
		System.out.println("***** Test background gradient : an empty World, looking at the horizon *****");
		World world = new World();
		world.setBackgroundColor(HORIZON);
		world.setBackgroundGradient(ZENITH, HORIZON, NADIR);
		world.build();
		BufferedImage image = render(world, false, PerspectiveType.FRUSTUM);
		int x = image.getWidth() / 2, h = image.getHeight();
		Color top = new Color(image.getRGB(x, 0)), middle = new Color(image.getRGB(x, h / 2)), bottom = new Color(image.getRGB(x, h - 1));
		assertEquals("the horizon in the middle", HORIZON.getRed(), middle.getRed(), 2);
		assertTrue("towards the zenith at the top", top.getBlue() < HORIZON.getBlue() && top.getRed() < HORIZON.getRed());
		assertTrue("towards the nadir at the bottom", bottom.getRed() < HORIZON.getRed() && bottom.getRed() > NADIR.getRed());
		// The same row has the same color across (the camera does not roll), almost: the edges look a little higher
		assertEquals(new Color(image.getRGB(0, h / 2)).getRed(), middle.getRed(), 2);
		// Orthographic: all the rays are parallel, one color, the horizon's
		BufferedImage flat = render(world, false, PerspectiveType.ORTHOGRAPHIC);
		assertEquals(flat.getRGB(0, 0), flat.getRGB(flat.getWidth() - 1, flat.getHeight() - 1));
		// Without the gradient: the flat background color
		world.setBackgroundGradient(null);
		BufferedImage plain = render(world, false, PerspectiveType.FRUSTUM);
		assertEquals(HORIZON.getRGB(), plain.getRGB(0, 0));
	}

	@Test
	public void testHaze_fadesIntoTheGradientBehind() {
		System.out.println("***** Test background gradient : a thick haze, the floor melts into the gradient *****");
		World world = new World();
		world.setBackgroundColor(Color.MAGENTA); // Never seen: the haze takes the gradient
		world.setBackgroundGradient(ZENITH, HORIZON, NADIR);
		Trellis floor = new Trellis(400, 400, 4, 4, (Texture) null);
		floor.setColor(Color.GREEN);
		world.addElement(floor);
		world.setAtmosphere(new Atmosphere(new Haze(0.05f).setMaxFactor(1f))); // Thick, and up to the full color of the air
		world.build();
		BufferedImage hazy = render(world, true, PerspectiveType.FRUSTUM);
		World empty = new World();
		empty.setBackgroundGradient(ZENITH, HORIZON, NADIR);
		empty.build();
		BufferedImage background = render(empty, false, PerspectiveType.FRUSTUM);
		int worst = 0;
		for (int y = 0; y < hazy.getHeight(); y++) {
			for (int x = 0; x < hazy.getWidth(); x++) {
				Color a = new Color(hazy.getRGB(x, y)), b = new Color(background.getRGB(x, y));
				worst = Math.max(worst, Math.max(Math.abs(a.getRed() - b.getRed()), Math.max(Math.abs(a.getGreen() - b.getGreen()), Math.abs(a.getBlue() - b.getBlue()))));
			}
		}
		assertTrue("the floor is lost in the gradient behind it: " + worst, worst <= 3);
	}

	static BufferedImage render(World world, boolean atmosphere, PerspectiveType type) {
		PerspectiveContext perspective = new PerspectiveContext(1.6f, 0.9f, 1, 1000, type, 60);
		Camera camera = new Camera(new Vector4(0, -10, 2, 1), new Vector4(0, 0, 2, 1), Vector4.zAxis()); // Looking at the horizon
		ImageView view = new ImageView(perspective);
		RenderContext context = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE);
		context.setAtmosphere(atmosphere);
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
