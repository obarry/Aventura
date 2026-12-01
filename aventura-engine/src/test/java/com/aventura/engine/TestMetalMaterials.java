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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Color;

import org.junit.Test;

import com.aventura.math.vector.Vector3;
import com.aventura.model.light.Lighting;
import com.aventura.model.material.AbstractMaterial;
import com.aventura.model.material.SolidMaterial;
import com.aventura.model.material.TexturedMaterial;
import com.aventura.model.texture.SurfaceMap;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.triangle.Triangle;
import com.aventura.tools.color.RGBAccumulator;

/**
 * Tests of the materials for metal: the specular map (Element.setSpecularMap()), the reflection of the environment
 * (Element.setReflectionMap()) and its Fresnel term. The scene of the images is the one of TestEmission: a plane seen
 * from above, a box on it.
 *
 * @since Dec 2026
 */
public class TestMetalMaterials {

	// ***** The specular map *****

	@Test
	public void testSpecularMap_multipliesTheSpecularColor() {
		System.out.println("***** Test metal : the specular map multiplies the specular color *****");
		Color specular = new Color(200, 180, 160);
		AbstractMaterial material = new TexturedMaterial(TestEmission.white(), Triangle.TEXTURE_ISOTROPIC, null, specular, 20, 1)
				.setSpecularMap(TestEmission.halves(), Triangle.TEXTURE_ISOTROPIC, false);
		Fragment fragment = new Fragment();
		fragment.setTexCoord(0.125f, 0.5f, 1); // The black half: no highlight
		assertEquals(Color.BLACK, material.specularColorAt(fragment));
		fragment.setTexCoord(0.875f, 0.5f, 1); // The white half: the full specular color
		assertEquals(specular, material.specularColorAt(fragment));
		fragment.clearTexCoord(); // No texture coordinates: the specular color alone
		assertEquals(specular, material.specularColorAt(fragment));
	}

	@Test
	public void testSpecularMap_image_matteWhereBlack() {
		System.out.println("***** Test metal : a specular map, the highlights only where it is white *****");
		TestEmission.Scene scene = new TestEmission.Scene();
		scene.plane.setSpecularColor(Color.WHITE);
		scene.plane.setSpecularExp(4);
		int[] shiny = scene.render(sunAbove());
		scene.plane.setSpecularColor(Color.BLACK);
		int[] matte = scene.render(sunAbove());
		scene.plane.setSpecularColor(Color.WHITE);
		scene.plane.setSpecularMap(TestEmission.halves());
		int[] mapped = scene.render(sunAbove());
		int likeShiny = 0, likeMatte = 0;
		for (int i = 0; i < mapped.length; i++) {
			if (shiny[i] == matte[i]) continue; // No highlight there anyway
			if (mapped[i] == shiny[i]) likeShiny++;
			else if (mapped[i] == matte[i]) likeMatte++;
		}
		assertTrue("shiny on the white half: " + likeShiny, likeShiny > mapped.length / 6);
		assertTrue("matte on the black half: " + likeMatte, likeMatte > mapped.length / 6);
		// The textures off: the map is not read, shiny everywhere
		scene.context.setTextureProcessing(false);
		int[] untextured = scene.render(sunAbove());
		scene.plane.setSpecularMap(null);
		assertEquals(java.util.Arrays.toString(scene.render(sunAbove())).hashCode(), java.util.Arrays.toString(untextured).hashCode());
	}

	// ***** The environment map *****

	@Test
	public void testEnvironment_equirectangular() {
		System.out.println("***** Test metal : the environment map is read like a panorama *****");
		// Four blocks of colors around (u), the sky above and the ground below (v)
		Color[] around = { Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW };
		Texture map = new Texture(16, 16);
		for (int x = 0; x < 16; x++) {
			for (int y = 0; y < 16; y++) map.setColor(x, y, y < 2 ? Color.WHITE : y >= 14 ? Color.BLACK : around[x / 4]);
		}
		map.setWrapMode(SurfaceMap.WrapMode.REPEAT);
		assertEquals("the zenith at the top", Color.WHITE, AbstractMaterial.environment(map, 0, 0, 1, false, 0));
		assertEquals("the nadir at the bottom", Color.BLACK, AbstractMaterial.environment(map, 0, 0, -5, false, 0));
		// u = 0.5 + atan2(y, x) / 2 pi: the four blocks are centered at -135, -45, 45 and 135 degrees around Z
		assertEquals(Color.RED, AbstractMaterial.environment(map, -1, -1, 0, false, 0));
		assertEquals(Color.GREEN, AbstractMaterial.environment(map, 1, -1, 0, false, 0));
		assertEquals(Color.BLUE, AbstractMaterial.environment(map, 1, 1, 0, false, 0));
		assertEquals(Color.YELLOW, AbstractMaterial.environment(map, -1, 1, 0, false, 0));
	}

	@Test
	public void testReflection_mirrorDirectionAndFresnel() {
		System.out.println("***** Test metal : the reflection, its direction and its Fresnel term *****");
		Texture sky = new Texture(16, 16);
		// White from the zenith down to below the horizon (v = 0.5), black near the nadir
		for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) sky.setColor(x, y, y < 12 ? Color.WHITE : Color.BLACK);
		sky.setWrapMode(SurfaceMap.WrapMode.REPEAT);
		AbstractMaterial material = new SolidMaterial(Color.GRAY, Color.WHITE, 20, 1).setReflection(sky, 0.5f, 0, true);
		assertTrue(material.hasReflection());
		Vector3 up = new Vector3(0, 0, 1);

		// A floor seen from right above: the reflection goes back up, to the zenith, white, weighted by F0 = 0.5
		assertEquals(128, reflected(material, up, new Vector3(0, 0, 1)), 1);
		// The same floor seen at a grazing angle: the reflection goes to the horizon, white, weighted by F = 1
		Vector3 grazing = new Vector3(1, 0, 0.0001f).normalize();
		assertEquals("grazing: F rises to 1", 255, reflected(material, up, grazing), 2);
		// Without the Fresnel term, F0 at every angle
		material.setReflection(sky, 0.5f, 0, false);
		assertEquals(128, reflected(material, up, grazing), 2);
		// Tinted by the specular color
		AbstractMaterial gold = new SolidMaterial(Color.GRAY, new Color(255, 200, 80), 20, 1).setReflection(sky, 1, 0, false);
		RGBAccumulator out = new RGBAccumulator();
		gold.accumulateReflection(new Fragment(), up, up, out);
		assertEquals(new Color(255, 200, 80), out.toColor());
	}

	@Test
	public void testReflection_blurReadsTheMipmaps() {
		System.out.println("***** Test metal : a blurred reflection reads the mipmaps *****");
		Texture checker = new Texture(64, 32);
		for (int x = 0; x < 64; x++) for (int y = 0; y < 32; y++) checker.setColor(x, y, (x + y) % 2 == 0 ? Color.WHITE : Color.BLACK);
		checker.setWrapMode(SurfaceMap.WrapMode.REPEAT);
		checker.buildMipmaps();
		AbstractMaterial rough = new SolidMaterial(Color.GRAY, Color.WHITE, 20, 1).setReflection(checker, 1, 6, false);
		int value = reflected(rough, new Vector3(0, 0, 1), new Vector3(0.3f, 0.2f, 1).normalize());
		assertEquals("the average of the checker: mid gray", 128, value, 12);
	}

	@Test
	public void testReflection_image_offAndInherited() {
		System.out.println("***** Test metal : a reflection in the dark, inherited, switched off *****");
		TestEmission.Scene scene = new TestEmission.Scene();
		Texture sky = new Texture(4, 4);
		for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) sky.setColor(x, y, new Color(80, 120, 200));
		scene.group.setReflectionMap(sky, 0.5f); // Inherited by the plane and the box
		scene.plane.setSpecularColor(Color.WHITE);
		int[] reflecting = scene.render(new Lighting()); // No light at all: only the reflection shows
		int lit = 0;
		for (int pixel : reflecting) if ((pixel & 0xFFFFFF) != 0) lit++;
		assertTrue("the plane and the box reflect the sky: " + lit, lit > reflecting.length / 2);
		scene.context.setReflections(false);
		int[] off = scene.render(new Lighting());
		assertEquals("no reflection: all black", reflecting.length, TestEmission.count(off, Color.BLACK.getRGB()));
		assertFalse(scene.context.toString().isEmpty());
	}

	// ***** Helpers *****

	/** The blue of the color reflected, for a normal and a direction to the eye. */
	static int reflected(AbstractMaterial material, Vector3 normal, Vector3 viewer) {
		RGBAccumulator out = new RGBAccumulator();
		material.accumulateReflection(new Fragment(), normal, viewer, out);
		return out.toColor().getBlue();
	}

	/** A sun right above the plane, and an ambient light: its highlight faces the camera, above too. */
	static Lighting sunAbove() {
		com.aventura.model.light.DirectionalLight sun = new com.aventura.model.light.DirectionalLight(new Vector3(0.1f, 0.05f, -1), 0.7f);
		sun.setShadowMapSize(256);
		return new Lighting(sun, new com.aventura.model.light.AmbientLight(0.2f), true); // With the specular highlights
	}
}
