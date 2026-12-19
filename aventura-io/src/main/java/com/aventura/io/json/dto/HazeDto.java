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
 * The haze of an atmosphere (Haze): the air that pales the distance. Format 1.1.
 *
 * @param enabled       false for a haze switched off (AtmosphericEffect.setEnabled(false)); optional, true by default
 * @param model         how the haze grows with the distance, the name of a Haze.Model ("LINEAR"...); optional,
 *                      "EXPONENTIAL" by default
 * @param visibility    the distance, in the units of the scene, at which the contrast falls to 5%
 * @param startDistance the distance below which the air is clear; optional, 0 by default
 * @param maxFactor     the largest share of the color of the haze in a pixel; optional, 0.95 by default
 * @param color         the color of the haze; optional, the background color of the World by default
 */
public record HazeDto(Boolean enabled, String model, float visibility, Float startDistance, Float maxFactor,
		String color) {
}
