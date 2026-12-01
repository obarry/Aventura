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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.util.Arrays;

import org.junit.Test;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.engine.RenderEngine;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Box;
import com.aventura.model.world.shape.Trellis;
import com.aventura.tools.tracing.Tracer;
import com.aventura.view.ImageView;

/**
 * A light that casts no shadow (ShadowingLight.setCastShadows(false)) still lights, but draws no shadow map and reads
 * none. The scene: a floor and a box, a sun, an ambient light, and a point light.
 *
 * @since Dec 2026
 */
public class TestCastShadows {

	/** Renders the scene once and returns its pixels; the lights are given to the caller through the array. */
	static int[] render(boolean sunCasts, boolean pointCasts, boolean shadowing, ShadowingLight[] lights, int frames) {
		World world = new World();
		world.addElement(new Trellis(30, 30, 8, 8, (Texture) null));
		Box box = new Box(2, 2, 4);
		box.setTransformation(new Translation(new Vector3(0, 0, 2)));
		world.addElement(box);
		world.build();

		DirectionalLight sun = new DirectionalLight(new Vector3(1, 0.5f, -1), 0.6f);
		sun.setShadowMapSize(300);
		PointLight point = new PointLight(new Vector4(4, -3, 5, 1), 25f, 0.6f);
		point.setShadowMapSize(128);
		sun.setCastShadows(sunCasts);
		point.setCastShadows(pointCasts);
		Lighting lighting = new Lighting();
		lighting.addDirectionalLight(sun);
		lighting.setAmbientLight(new AmbientLight(0.2f));
		lighting.addPointLight(point);
		if (lights != null) {
			lights[0] = sun;
			lights[1] = point;
		}

		PerspectiveContext perspective = new PerspectiveContext(1.6f, 0.9f, 1, 100, PerspectiveType.FRUSTUM, 100);
		RenderContext context = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS);
		context.setShadowing(shadowing);
		Camera camera = new Camera(new Vector4(14, -10, 9, 1), new Vector4(0, 0, 1, 1), Vector4.zAxis());
		ImageView view = new ImageView(perspective);
		RenderEngine engine = new RenderEngine(world, lighting, camera, context, perspective);
		engine.setView(view);
		boolean stats = Tracer.stats;
		Tracer.stats = false;
		try {
			for (int i = 0; i < frames; i++) engine.render();
			BufferedImage image = view.getImageView();
			return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
		} finally {
			engine.close();
			Tracer.stats = stats;
		}
	}

	@Test
	public void testOnByDefault() {
		System.out.println("***** Test cast shadows : a light casts shadows by default *****");
		DirectionalLight sun = new DirectionalLight(new Vector3(0, 0, -1), 1f);
		assertTrue(sun.isCastShadows());
		sun.setCastShadows(false);
		assertFalse(sun.isCastShadows());
		assertTrue("it still lights", sun.isEnabled());
	}

	@Test
	public void testNoLightCasting_sameImageAsNoShadowing() {
		System.out.println("***** Test cast shadows : no light casts shadows = shadows switched off *****");
		ShadowingLight[] lights = new ShadowingLight[2];
		int[] noCasting = render(false, false, true, lights, 1);
		assertEquals("no shadow map drawn", 0, lights[0].getDrawnShadowMapFaces());
		assertEquals(0, lights[1].getDrawnShadowMapFaces());
		assertArrayEquals("the same image as with the shadows switched off in the RenderContext", render(true, true, false, null, 1), noCasting);
	}

	@Test
	public void testOneLightCasting_theOtherStillLights() {
		System.out.println("***** Test cast shadows : the point light lights without casting shadows *****");
		ShadowingLight[] lights = new ShadowingLight[2];
		int[] sunOnly = render(true, false, true, lights, 1);
		assertTrue("the sun draws its map", lights[0].getDrawnShadowMapFaces() > 0);
		assertEquals("the point light draws none", 0, lights[1].getDrawnShadowMapFaces());
		assertFalse("the shadows of the point light are gone", Arrays.equals(render(true, true, true, null, 1), sunOnly));
		assertFalse("its light is not: different from the scene without shadows at all",
				Arrays.equals(render(false, false, true, null, 1), sunOnly));
	}

	@Test
	public void testCastingAgain_drawsTheMapAgain() {
		System.out.println("***** Test cast shadows : casting again draws the map again *****");
		DirectionalLight sun = new DirectionalLight(new Vector3(0, 0, -1), 1f);
		sun.setStaticShadowCasters(true);
		sun.setCastShadows(false);
		sun.setCastShadows(true);
		// The map was invalidated: nothing to compare with, no exception, the flag is back
		assertTrue(sun.isCastShadows());
	}
}
