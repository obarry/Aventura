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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;

import org.junit.Test;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.engine.RenderEngine;
import com.aventura.math.transform.Rotation;
import com.aventura.math.transform.Transformation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Box;
import com.aventura.model.world.shape.Sphere;
import com.aventura.model.world.shape.Trellis;
import com.aventura.tools.tracing.Tracer;
import com.aventura.view.ImageView;

/**
 * The faces of the closed Elements turned away from the light are left out of the shadow maps
 * (ShadowingLight.setBackFaceCulling(), performance audit R9): about half of them, and the image does not change,
 * but for a few pixels at the edges of the soft shadows. The scene: a floor (open: never culled), a box turned and a
 * sphere (closed; a Sphere is wound inwards, the test must not depend on the winding), a sun and a point light.
 *
 * @since Dec 2026
 */
public class TestShadowBackFaceCulling {

	static ShadowingLight[] lights;

	/** Renders the scene with or without the culling and returns its pixels; the lights are kept in lights. */
	static int[] render(boolean culling, ShadowFilter filter) {
		World world = new World();
		world.addElement(new Trellis(30, 30, 8, 8, (Texture) null));
		Box box = new Box(2, 2, 4);
		box.setTransformation(new Transformation(new Translation(new Vector3(-2, 0, 2)).times(new Rotation(0.4f, Vector3.zAxis()))));
		world.addElement(box);
		Sphere sphere = new Sphere(1.5f, 16);
		sphere.setTransformation(new Translation(new Vector3(3, 1, 2)));
		world.addElement(sphere);
		world.build();

		DirectionalLight sun = new DirectionalLight(new Vector3(1, 0.5f, -1), 0.6f);
		sun.setShadowMapSize(300);
		sun.setShadowFilter(filter);
		PointLight point = new PointLight(new Vector4(4, -4, 6, 1), 30f, 0.6f);
		point.setShadowMapSize(128);
		sun.setBackFaceCulling(culling);
		point.setBackFaceCulling(culling);
		Lighting lighting = new Lighting();
		lighting.addDirectionalLight(sun);
		lighting.setAmbientLight(new AmbientLight(0.2f));
		lighting.addPointLight(point);
		lights = new ShadowingLight[] { sun, point };

		PerspectiveContext perspective = new PerspectiveContext(1.6f, 0.9f, 1, 100, PerspectiveType.FRUSTUM, 200);
		RenderContext context = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS);
		Camera camera = new Camera(new Vector4(14, -10, 9, 1), new Vector4(0, 0, 1, 1), Vector4.zAxis());
		ImageView view = new ImageView(perspective);
		RenderEngine engine = new RenderEngine(world, lighting, camera, context, perspective);
		engine.setView(view);
		boolean stats = Tracer.stats;
		Tracer.stats = false;
		try {
			engine.render();
			BufferedImage image = view.getImageView();
			return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
		} finally {
			engine.close();
			Tracer.stats = stats;
		}
	}

	@Test
	public void testOnByDefault() {
		System.out.println("***** Test shadow back face culling : on by default *****");
		assertTrue(new DirectionalLight(new Vector3(0, 0, -1), 1f).isBackFaceCulling());
	}

	@Test
	public void testHalfTheFacesLeftOut_theSameShadows() {
		System.out.println("***** Test shadow back face culling : half the faces left out, the same shadows *****");
		for (ShadowFilter filter : new ShadowFilter[] { ShadowFilter.HARD, ShadowFilter.PCF_3X3 }) {
			int[] all = render(false, filter);
			assertEquals("no face left out", 0, lights[0].getCulledShadowTriangles() + lights[1].getCulledShadowTriangles());
			int[] culled = render(true, filter);
			long sunCulled = lights[0].getCulledShadowTriangles(), pointCulled = lights[1].getCulledShadowTriangles();
			// The box (12 triangles) and the sphere: about half of their faces turn away from each light
			assertTrue("the sun leaves out faces: " + sunCulled, sunCulled > 200);
			assertTrue("the point light too, over its 6 faces: " + pointCulled, pointCulled > 200);
			int different = 0;
			for (int i = 0; i < all.length; i++) if (all[i] != culled[i]) different++;
			// At most a few pixels, at the edges of the shadows, where the texels of a silhouette may differ
			assertTrue(filter + ": pixels that differ: " + different, different <= all.length / 1000);
		}
	}
}
