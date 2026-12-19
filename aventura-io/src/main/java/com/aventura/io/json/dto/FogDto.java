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
 * A fog of an atmosphere (Fog): a volume of thick air. Format 1.1.
 * <p>
 * Fog is extensible in the engine; the format knows one kind of fog, the sphere (SphericalFog), and gives the kind in
 * its type, so that other kinds can be added as optional entries.
 *
 * @param type       the kind of fog: "sphere"
 * @param enabled    false for a fog switched off; optional, true by default
 * @param visibility the distance, in the units of the scene, at which the contrast falls to 5% inside the fog
 * @param color      the color of the fog; optional, the default color of the fogs (Fog.DEFAULT_COLOR)
 * @param center     the center of the sphere, x, y, z
 * @param radius     the radius of the sphere
 */
public record FogDto(String type, Boolean enabled, float visibility, String color, float[] center, Float radius) {
}
