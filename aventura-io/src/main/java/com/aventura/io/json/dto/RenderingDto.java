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
 * A rendering of the scene (Rendering): a named RenderContext, what the scene looks like. Format 1.1. Every entry but
 * the name and the type is optional: an absent entry is the default of a new RenderContext. Not saved: the number of
 * rendering threads (the machine), the landmarks, normals and light vectors and their colors (debug aids).
 * <pre>
 * { "name": "quality", "type": "INTERPOLATE", "shadows": true, "textures": true, "mipmapping": true }
 * </pre>
 *
 * @param name            the name of the rendering, unique among the renderings
 * @param type            the type of rendering, a name of RenderContext.RenderingType ("INTERPOLATE")
 * @param lines           true to draw the lines of the triangles over the other types; off by default
 * @param backFaceCulling false to draw the back faces; on by default
 * @param textures        true to draw the textures; off by default
 * @param shadows         true to draw the shadows; off by default
 * @param reflections     false to draw no reflection; on by default
 * @param fresnel         false for reflections without the Fresnel effect; on by default
 * @param edgeAngle       the angle in degrees above which an edge between two faces is drawn; 0 by default
 * @param edgeColor       the color of the edges, "#RRGGBB"; none by default
 * @param lightGlow       true to draw the glows of the lights; off by default
 * @param lightGlowMode   the mode of the glows forced on every light, a name of LightGlowMode; not forced by default
 * @param atmosphere      true to draw the atmosphere of the World; off by default
 * @param mipmapping      true to filter the textures with mipmaps; off by default
 * @param lightShafts     the light shafts forced on (true) or off (false); not forced by default
 * @param monochromeColor the color of the MONOCHROME rendering, "#RRGGBB"; the default of the engine by default
 */
public record RenderingDto(String name, String type, Boolean lines, Boolean backFaceCulling, Boolean textures,
		Boolean shadows, Boolean reflections, Boolean fresnel, Float edgeAngle, String edgeColor, Boolean lightGlow,
		String lightGlowMode, Boolean atmosphere, Boolean mipmapping, Boolean lightShafts, String monochromeColor) {
}
