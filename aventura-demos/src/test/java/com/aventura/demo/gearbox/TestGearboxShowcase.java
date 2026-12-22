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
package com.aventura.demo.gearbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Arrays;

import org.junit.BeforeClass;
import org.junit.Test;

import com.aventura.context.RenderContext.RenderingType;
import com.aventura.model.light.DirectionalLight;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.Element;
import com.aventura.model.world.GeometryStatistics;
import com.aventura.view.ImageView;

/**
 * Tests of the GearboxShowcase demo: its scene (built once for all the tests), the cameras, the animation of the gears
 * and of the exploded view, the shadow maps kept while only the camera moves, the materials of the metals and of the
 * paint, the renderings of the Rendering menu, and renderings without a window, in a small ImageView.
 *
 * @since Nov 2026
 */
public class TestGearboxShowcase {

	private static GearboxShowcase demo;
	private static ImageView view;

	@BeforeClass
	public static void createScene() {
		demo = new GearboxShowcase();
		demo.createScene();
		view = new ImageView(GearboxShowcase.createPerspectiveContext(160));
		demo.setView(view);
	}

	@Test
	public void testScene_withinItsBudget() {
		System.out.println("***** Test GearboxShowcase : the scene *****");
		GeometryStatistics statistics = GeometryStatistics.of(demo.getWorld());
		System.out.println(statistics.getNbTriangles() + " triangles");
		assertTrue("a detailed model", statistics.getNbTriangles() > 15000);
		assertTrue("but light enough to stay interactive", statistics.getNbTriangles() < 50000);
		assertEquals("key and rim lights", 2, demo.getLighting().getDirectionalLights().size());
	}

	@Test
	public void testRendering_theCameras() {
		System.out.println("***** Test GearboxShowcase : rendering without a window *****");
		demo.setGears(0, 0);
		for (float time : new float[] { 0, 18, 36, 54 }) {
			demo.showHelicopterAt(time);
			demo.renderImage();
			assertTrue("an image is drawn at " + time + " s of the flight", meanBrightness(view.getImageView()) > 30);
		}
		demo.showCloseUp(0);
		demo.renderImage();
		assertTrue(meanBrightness(view.getImageView()) > 30);
		assertEquals(GearboxShowcase.CLOSE_UP_FIELD_OF_VIEW, demo.getFieldOfView(), 0);
		demo.setFieldOfView(GearboxShowcase.DEFAULT_FIELD_OF_VIEW);
		demo.showOrbit(-60, 30, 3.4f);
		demo.renderImage();
		assertTrue(meanBrightness(view.getImageView()) > 30);
	}

	@Test
	public void testHelicopter_staysAboveTheFloorAndAroundTheGearbox() {
		System.out.println("***** Test GearboxShowcase : the flight of the helicopter *****");
		for (float time = 0; time < GearboxShowcase.LAP_SECONDS; time += 0.5f) {
			float distance = GearboxShowcase.helicopterEye(time).minus(Gearbox.center()).length();
			assertTrue(distance >= GearboxShowcase.HELICOPTER_DISTANCE - GearboxShowcase.HELICOPTER_DISTANCE_SWING - 1e-4f);
			assertTrue("above the floor and the gearbox", GearboxShowcase.helicopterEye(time).getZ() > Gearbox.AXIS_HEIGHT + 0.5f);
		}
		assertEquals("one lap", 0, GearboxShowcase.helicopterEye(0).minus(GearboxShowcase.helicopterEye(GearboxShowcase.LAP_SECONDS)).length(), 1e-4f);
	}

	@Test
	public void testAdvance_turnsTheGears() {
		System.out.println("***** Test GearboxShowcase : the gears turn with the time *****");
		demo.setGears(0, 0);
		demo.showHelicopterAt(0);
		demo.antiStroboscope = false; // One step of 5 s would be slowed down
		demo.advance(5); // 12 turns per minute: one turn in 5 s
		assertEquals(2 * Math.PI, demo.getGearbox().getInputAngle(), 1e-3);
		assertEquals("the output, 14.9 times slower", 2 * Math.PI / Gearbox.ratio(), demo.getGearbox().getOutput().getShaft().getAngle()
				- Gearbox.drivenAngle(Gearbox.drivenAngle(0, Gearbox.Z1, Gearbox.Z2), Gearbox.Z3, Gearbox.Z4), 1e-3);
		demo.antiStroboscope = true;
		demo.setGears(0, 0);
	}

	@Test
	public void testAntiStroboscope_atMostAQuarterOfToothPerImage() {
		System.out.println("***** Test GearboxShowcase : no stroboscopic effect *****");
		demo.setGears(0, 0);
		demo.showHelicopterAt(0);
		float tooth = 2 * (float) Math.PI / Gearbox.Z1;
		demo.advance(1f / 60); // 12 turns per minute at 60 images per second: 0.067 of a tooth, not slowed
		assertEquals(12, demo.actualSpeed, 1e-3);
		demo.advance(0.5f); // 2 images per second: a whole turn would be 6 teeth: slowed to a quarter of a tooth
		assertEquals(1f / 60 * 12 / 60 * 2 * Math.PI + GearboxShowcase.MAX_TOOTH_PER_IMAGE * tooth, demo.getGearbox().getInputAngle(), 1e-4);
		assertTrue(demo.actualSpeed < 12);
		demo.setGears(0, 0);
	}

	@Test
	public void testShadows_keptWhileOnlyTheCameraMoves() {
		System.out.println("***** Test GearboxShowcase : the shadow maps are kept while the gears do not move *****");
		DirectionalLight key = demo.keyLight;
		demo.setGears(0, 0);
		demo.showHelicopterAt(0);
		demo.renderImage();
		long drawn = key.getDrawnShadowMapFaces();
		demo.showHelicopterAt(10);
		demo.renderImage();
		assertEquals("only the camera moved: the map is kept", drawn, key.getDrawnShadowMapFaces());
		demo.setGears(0.3f, 0);
		demo.renderImage();
		assertTrue("the gears turned: the map is drawn again", key.getDrawnShadowMapFaces() > drawn);
		demo.setGears(0, 0);
	}

	@Test
	public void testExplodedView() {
		System.out.println("***** Test GearboxShowcase : the exploded view *****");
		demo.setGears(0, 1);
		demo.showHelicopterAt(0);
		demo.renderImage();
		assertTrue(meanBrightness(view.getImageView()) > 30);
		assertTrue("the shafts are out", demo.getGearbox().getIntermediate().getOffset().getZ() > 1);
		demo.setGears(0, 0);
		assertEquals(0, demo.getGearbox().getIntermediate().getOffset().length(), 0);
	}

	@Test
	public void testRimLight_castsNoShadow() {
		System.out.println("***** Test GearboxShowcase : the rim light casts no shadow *****");
		assertTrue(demo.keyLight.isCastShadows());
		assertFalse(demo.rimLight.isCastShadows());
		demo.setGears(0.2f, 0);
		demo.renderImage();
		assertTrue(demo.keyLight.getDrawnShadowMapFaces() > 0);
		assertEquals("no map drawn for the rim light", 0, demo.rimLight.getDrawnShadowMapFaces());
		demo.setGears(0, 0);
	}

	@Test
	public void testMaterials_metalsReflectThePaintShinesWhereWorn() {
		System.out.println("***** Test GearboxShowcase : the materials *****");
		Texture studio = demo.textures.studio;
		for (HelicalGear gear : demo.getGearbox().getGears()) {
			assertEquals("the gears reflect the studio", studio, gear.getReflectionMap());
			assertTrue(gear.getReflectivity() > 0.3f);
		}
		int painted = 0, joints = 0;
		for (Element e : demo.getGearbox().getCasing().getSubElements()) {
			if (e.getName().startsWith("joint face")) { // The Elements are named with a number after their name
				joints++;
				assertEquals("the machined joint plane: no specular map of the paint", null, e.getSpecularMap());
				assertEquals(studio, e.getReflectionMap());
			} else if (e.getSpecularMap() != null) {
				painted++;
				assertEquals(demo.textures.paintSpecular, e.getSpecularMap());
			}
		}
		assertEquals("the joint plane on the long walls, the end walls and their flanges", 8, joints);
		assertTrue(painted > 10);
	}

	@Test
	public void testPaintSpecular_followsTheChips() {
		System.out.println("***** Test GearboxShowcase : the specular map of the paint *****");
		Texture paint = demo.textures.paint, specular = demo.textures.paintSpecular;
		int matte = 0, bare = 0;
		for (int y = 0; y < GearboxTextures.PAINT_SIZE; y++) {
			for (int x = 0; x < GearboxTextures.PAINT_SIZE; x++) {
				Color color = paint.getColor(x, y);
				int shine = specular.getColor(x, y).getRed();
				boolean blue = color.getBlue() > color.getRed() + 40; // The blue paint, not chipped
				boolean iron = Math.abs(color.getRed() - color.getBlue()) < 8 && color.getRed() > 90; // The bare cast iron
				if (blue && shine < 0.5f * 255) matte++;
				if (blue && shine > 0.6f * 255) matte -= 1000;
				if (iron && shine > 0.8f * 255) bare++;
			}
		}
		assertTrue("the paint is matte", matte > 40000);
		assertTrue("the bare cast iron of the chips shines", bare > 20);
	}

	@Test
	public void testStudio_agreesWithTheScene() {
		System.out.println("***** Test GearboxShowcase : the environment map of the studio *****");
		Texture studio = demo.textures.studio;
		int w = GearboxTextures.STUDIO_WIDTH, h = GearboxTextures.STUDIO_HEIGHT;
		// The key light comes from its azimuth and elevation: its soft box is there, and bright
		int keyX = Math.round((GearboxShowcase.KEY_AZIMUTH > 180 ? GearboxShowcase.KEY_AZIMUTH - 360 : GearboxShowcase.KEY_AZIMUTH) / 360f * w + w / 2f);
		int keyY = Math.round((90 - GearboxShowcase.KEY_ELEVATION) / 180f * h);
		assertTrue("the soft box of the key light", studio.getColor(keyX, keyY).getRed() > 240);
		// At the horizon, the backdrop; straight up, the top of the gradient; below, the dark floor
		Color horizon = studio.getColor(w / 4, h / 2 - 1);
		assertEquals(GearboxShowcase.BACKGROUND_HORIZON.getRed(), horizon.getRed(), 4);
		assertEquals(GearboxShowcase.BACKGROUND_ZENITH.getRed(), studio.getColor(0, 0).getRed(), 4);
		// Just under the horizon, the lit floor, lighter than the backdrop: a polished face must not take its color
		assertTrue(studio.getColor(w / 4, h / 2 + 10).getRed() > GearboxShowcase.BACKGROUND_HORIZON.getRed() + 30);
		assertTrue(studio.getColor(w / 4, h - 1).getRed() < 60);
	}

	@Test
	public void testRenderings_edgesAndFloor() {
		System.out.println("***** Test GearboxShowcase : the renderings of the Rendering menu *****");
		int elements = demo.getWorld().getElements().size();
		demo.setRendering(GearboxShowcase.Rendering.CAD);
		assertEquals(RenderingType.INTERPOLATE, demo.getRenderContext().getRenderingType());
		assertTrue(demo.getRenderContext().isRenderingLines());
		assertEquals(GearboxShowcase.CAD_EDGE_COLOR, demo.getRenderContext().getEdgeColor());
		assertEquals("the floor around the stage taken out", elements - 4, demo.getWorld().getElements().size());
		demo.showHelicopterAt(0);
		demo.renderImage();
		demo.setRendering(GearboxShowcase.Rendering.DRAWING);
		assertEquals(RenderingType.MONOCHROME, demo.getRenderContext().getRenderingType());
		assertEquals(GearboxShowcase.DRAWING_FACE_COLOR, demo.getRenderContext().getMonochromeColor());
		demo.renderImage();
		assertTrue("light faces", meanBrightness(view.getImageView()) > 100);
		assertEquals(GearboxShowcase.EDGE_ANGLE, demo.getRenderContext().getEdgeAngle(), 0);
		demo.setRendering(GearboxShowcase.Rendering.MONOCHROME);
		assertEquals("every triangle", 0, demo.getRenderContext().getEdgeAngle(), 0);
		assertEquals(null, demo.getRenderContext().getMonochromeColor());
		assertEquals("the whole floor", elements, demo.getWorld().getElements().size());
		demo.setRendering(GearboxShowcase.Rendering.SHADING);
		assertFalse(demo.getRenderContext().isRenderingLines());
		assertEquals(null, demo.getRenderContext().getEdgeColor());
		assertEquals("the floor back", elements, demo.getWorld().getElements().size());
	}

	@Test
	public void testOrthographic_andBack() {
		System.out.println("***** Test GearboxShowcase : the orthographic projection, and back to the perspective *****");
		demo.setGears(0, 0);
		demo.showOrbit(-60, 30, 3.4f);
		demo.renderImage();
		int[] perspective = pixels(view.getImageView());
		demo.setOrthographic(true);
		try {
			demo.renderImage();
			assertEquals(PerspectiveType.ORTHOGRAPHIC, demo.pContext.getPerspectiveType());
			// The window: the width the perspective sees at the distance of the center, 2 x 3.4 x tan(22.5°) = 2.82 m
			float width = 2 * 3.4f * (float) Math.tan(Math.toRadians(GearboxShowcase.DEFAULT_FIELD_OF_VIEW) / 2);
			assertEquals(width, demo.pContext.getPerspective().getWidth(), width * 0.02f);
			assertTrue("an image is drawn", meanBrightness(view.getImageView()) > 30);
			assertFalse("not the perspective image", Arrays.equals(perspective, pixels(view.getImageView())));
			// The wheel comes closer: a smaller window, a larger gearbox
			demo.showOrbit(-60, 30, 1.7f);
			demo.renderImage();
			assertEquals(width / 2, demo.pContext.getPerspective().getWidth(), width * 0.02f);
		} finally {
			demo.setOrthographic(false);
		}
		demo.showOrbit(-60, 30, 3.4f);
		demo.renderImage();
		assertEquals(PerspectiveType.FRUSTUM, demo.pContext.getPerspectiveType());
		assertTrue("back to the same perspective image", Arrays.equals(perspective, pixels(view.getImageView())));
	}

	private static int[] pixels(BufferedImage image) {
		return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
	}

	@Test
	public void testBackdrop() {
		System.out.println("***** Test GearboxShowcase : the backdrop *****");
		assertTrue(demo.getWorld().getBackgroundGradient() != null);
		demo.setBackdrop(false);
		assertEquals(null, demo.getWorld().getBackgroundGradient());
		demo.setBackdrop(true);
		assertTrue(demo.getWorld().getBackgroundGradient() != null);
	}

	@Test
	public void testRimLight_switchedOff() {
		System.out.println("***** Test GearboxShowcase : the rim light *****");
		demo.setRimLight(false);
		assertFalse(demo.rimLight.isEnabled());
		demo.setRimLight(true);
		assertTrue(demo.rimLight.isEnabled());
	}

	private static double meanBrightness(BufferedImage image) {
		long sum = 0;
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				int rgb = image.getRGB(x, y);
				sum += ((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255);
			}
		}
		return sum / 3.0 / (image.getWidth() * image.getHeight());
	}
}
