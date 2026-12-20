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
package com.aventura.io.json.dto;

/**
 * A light of a lighting: a DirectionalLight, a PointLight or a SpotLight, told by its type. Format 1.1.
 * <pre>
 * { "type": "spot", "position": [0, 0, 6], "direction": [0, 0, -1], "maxDistance": 20, "intensity": 2,
 *   "outerAngle": 0.6, "innerAngle": 0.45, "shadows": { "mapSize": 1024, "filter": "PCF_3X3" } }
 * </pre>
 *
 * @param type        "directional", "point" or "spot"
 * @param enabled     false when the light is switched off (Light.setEnabled(false)); optional, on by default
 * @param color       the color, "#RRGGBB"; optional, white by default
 * @param intensity   the intensity, without the attenuation of a point or spot light (Light.getIntensity());
 *                    optional, 1 by default
 * @param position    the position of the light (x, y, z): point and spot lights only
 * @param direction   the direction of propagation of the light, from the light towards the scene (x, y, z), as the
 *                    program gave it, of any length (getGivenDirection()): directional and spot lights only
 * @param maxDistance the distance beyond which the light no longer lights: point and spot lights only
 * @param outerAngle  the half-angle of the cone, in radians as in the engine: spot lights only
 * @param innerAngle  the half-angle of the fully lit core, in radians: spot lights only
 * @param shadows     the settings of the shadows of the light; optional, the defaults of the engine
 * @param appearance  how the light itself shows in the image (LightAppearance); optional, none by default
 */
public record LightDto(String type, Boolean enabled, String color, Float intensity, float[] position,
		float[] direction, Float maxDistance, Float outerAngle, Float innerAngle, ShadowsDto shadows,
		AppearanceDto appearance) {
}
