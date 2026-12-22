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

import java.awt.Color;
import java.util.List;

import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.LightSample;
import com.aventura.model.light.Lighting;
import com.aventura.model.light.ShadowingLight;
import com.aventura.model.material.Material;
import com.aventura.tools.color.RGBAccumulator;
import com.aventura.view.GUIView;

/**
 * The "normal rendering" FragmentConsumer: for each fragment, combines the
 * ambient contribution with each ShadowingLight's diffuse + specular
 * contribution (optionally weighted by that light's shadow factor), adds the
 * reflection of the environment (Material.accumulateReflection()) and the
 * light the surface emits by itself (Material.emissionAt()), draws the
 * resulting pixel, and updates the ZBuffer.
 *
 * This replaces the per-pixel color-combination block that used to live
 * directly inside Rasterizer.rasterizeScanLine() (the "DTA + SUM(CiDT) +
 * SUM(CiSi)" formula) — the formula itself hasn't changed, it has just moved
 * to Lighting.ambientContributionAt()/contributionOf(), with this class only
 * orchestrating the loop over lights and the shadow weighting.
 *
 * @author Olivier BARRY
 * @since 2026
 *
 */
public class ShadingConsumer implements FragmentConsumer {

	private final Material material;
	private final Lighting lighting;
	private final Camera camera;
	private final ZBuffer zBuffer;
	private final GUIView view;
	private final boolean shadowsEnabled;
	// The direction towards the eye when it is the same for every point (an orthographic projection), else null
	private final Vector3 parallelViewer;

	// Reused across every pixel this consumer processes -- see its own class Javadoc, same
	// lifecycle pattern as Fragment.
	private final RGBAccumulator accumulator = new RGBAccumulator();

	// What each light gives to the pixel (direction, distance, intensity), computed at once by Light.sample(): reused
	// across every pixel and every light, like the accumulator (performance audit N3)
	private final LightSample sample = new LightSample();

	public ShadingConsumer(Material material, Lighting lighting, Camera camera, ZBuffer zBuffer, GUIView view, boolean shadowsEnabled) {
		this(material, lighting, camera, zBuffer, view, shadowsEnabled, null);
	}

	/**
	 * @param parallelViewer the unit direction from the scene towards the eye when it is the same for every point, as in
	 *                       an orthographic projection, where all the rays of the view are parallel (the eye is at an
	 *                       infinite distance); null for a perspective projection, where it goes from each point to
	 *                       the eye of the camera. Only read: it may be shared between consumers and threads.
	 * @since Dec 2026
	 */
	public ShadingConsumer(Material material, Lighting lighting, Camera camera, ZBuffer zBuffer, GUIView view, boolean shadowsEnabled,
			Vector3 parallelViewer) {
		this.material = material;
		this.lighting = lighting;
		this.camera = camera;
		this.zBuffer = zBuffer;
		this.view = view;
		this.shadowsEnabled = shadowsEnabled;
		this.parallelViewer = parallelViewer;
	}

	@Override
	public void consume(Fragment fragment) {

		accumulator.reset();
		Vector4 position = fragment.getWorldPosition();

		// What does not depend on the light is computed once for the pixel, not once per light
		// (performance audit A2): the base color of the material (a texture lookup for a TexturedMaterial),
		// the unit normal, and the viewer direction (only needed by the specular term and the reflection): towards the
		// eye of the camera, or the same for every point in an orthographic projection (see the constructor).
		Color baseColor = material.baseColorAt(fragment);
		Vector3 normal = fragment.getNormal().normalize();
		boolean specular = lighting.hasSpecular() && material.specularExponent() > 0;
		boolean reflection = material.hasReflection();
		Vector3 viewerDirection = null;
		if (specular || reflection) {
			if (parallelViewer != null) {
				viewerDirection = parallelViewer;
			} else {
				Vector4 eye = camera.getEye();
				viewerDirection = new Vector3(eye.getX() - position.getX(), eye.getY() - position.getY(), eye.getZ() - position.getZ()).normalize();
			}
		}

		// Ambient term: D.T.A — independent of any light or shadow.
		lighting.accumulateAmbient(position, baseColor, accumulator);

		List<ShadowingLight> lights = lighting.getShadowingLights();
		if (lights != null) {
			// Indexed loop rather than for-each: an Iterator would be created for each pixel (performance audit A1)
			for (int i = 0; i < lights.size(); i++) {
				ShadowingLight light = lights.get(i);
				if (!light.isEnabled()) {
					continue; // Switched off (Light.setEnabled()): it lights nothing
				}

				// Direction, distance and intensity of the light at this point, in a single computation
				light.sample(position, sample);

				// From the cheapest test to the most expensive one (performance audit N2): a light that
				// cannot light this point is skipped before its shadow map is read.
				Vector3 lightVector = sample.getDirection();
				float dotNL = lightVector.dot(normal);
				if (dotNL <= 0) {
					continue; // The surface faces away from this light
				}
				float intensity = sample.getIntensity();
				if (intensity <= 0) {
					continue; // Out of the range of a point light, or out of the cone of a spot light
				}

				float lightFactor = 1f;
				if (shadowsEnabled && light.isCastShadows()) { // A light that casts no shadow has no map to read
					lightFactor = light.shadowFactorAt(position, normal, dotNL);
					if (lightFactor <= 0) {
						continue; // Fully in shadow for this light -- nothing to add
					}
				}

				// lightFactor is 1 for a lit point, and between 0 and 1 at the edge of a soft shadow (see ShadowFilter)
				Color lightColor = light.getLightColorAtPoint(position, intensity);
				lighting.accumulateContribution(lightColor, baseColor, normal, lightVector, dotNL, viewerDirection,
						material, fragment, accumulator, lightFactor);
			}
		}

		// The reflection of the surroundings (Material.accumulateReflection()): an environment far away, not shadowed
		if (reflection) {
			material.accumulateReflection(fragment, normal, viewerDirection, accumulator);
		}

		// The light the surface emits by itself (Material.emissionAt()): added whatever the lights and the shadows
		Color emission = material.emissionAt(fragment);
		if (emission != null) {
			accumulator.add(emission, 1f);
		}

		view.drawPixel(fragment.getScreenX(), fragment.getScreenY(), accumulator.toRGB());
		zBuffer.update(fragment.getScreenX(), fragment.getScreenY(), fragment.getZ());
	}
}
