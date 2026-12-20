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
 * How a light shows in the image (LightAppearance): its glow, its sun disc, its flare and its shafts. Format 1.1.
 * Every entry is optional: an absent entry is the default of LightAppearance.
 *
 * @param mode         the mode of the glow, a name of LightGlowMode ("HALO"); by default the one of the rendering,
 *                     then the one of the kind of light
 * @param color        the color of the glow, "#RRGGBB"; by default the color of the light
 * @param coreRadius   the radius of the core of the glow
 * @param glowRadius   the radius of the glow
 * @param gain         the gain of the glow
 * @param sunDiscAngle the angle of the sun disc, in degrees as in the engine
 * @param sunGlowAngle the angle of the glow of the sun, in degrees
 * @param flareGain    the gain of the flare
 * @param shaftsGain   the gain of the light shafts
 */
public record AppearanceDto(String mode, String color, Float coreRadius, Float glowRadius, Float gain,
		Float sunDiscAngle, Float sunGlowAngle, Float flareGain, Float shaftsGain) {
}
