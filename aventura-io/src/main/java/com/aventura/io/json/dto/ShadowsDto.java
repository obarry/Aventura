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
 * The settings of the shadows of a light (ShadowingLight). Format 1.1. Every entry is optional: an absent entry is
 * the default of the engine, and a light with only defaults has no "shadows" entry.
 * <p>
 * What depends on the machine rather than on the scene is not saved: the static shadow casters
 * (ShadowingLight.setStaticShadowCasters()), an optimization of the execution.
 *
 * @param cast            false when the light casts no shadow (ShadowingLight.setCastShadows(false)); on by default
 * @param mapSize         the size of the shadow map in pixels; by default the size of the kind of light
 * @param filter          the filter of the shadows, a name of ShadowFilter ("PCF_3X3"); "HARD" by default
 * @param backFaceCulling false when the shadow map keeps the back faces; on by default
 * @param box             the box the shadow map covers: "world" (the default), "viewFrustum", "element" or
 *                        "specific"; "element" is implied by an element
 * @param element         the Element the shadow map covers (ShadowingLight.setShadowingElement()), by the path of
 *                        its indices in the tree of the World ([0, 2]: the third child of the first root element)
 */
public record ShadowsDto(Boolean cast, Integer mapSize, String filter, Boolean backFaceCulling, String box,
		int[] element) {
}
