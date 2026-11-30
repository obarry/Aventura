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

import java.awt.image.BufferedImage;

import org.junit.BeforeClass;
import org.junit.Test;

import com.aventura.model.light.DirectionalLight;
import com.aventura.model.world.GeometryStatistics;
import com.aventura.view.ImageView;

/**
 * Tests of the GearboxShowcase demo: its scene (built once for all the tests), the cameras, the animation of the gears
 * and of the exploded view, the shadow maps kept while only the camera moves, and renderings without a window, in a
 * small ImageView.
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
