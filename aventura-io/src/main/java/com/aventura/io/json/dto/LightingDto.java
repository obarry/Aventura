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

import java.util.List;

/**
 * The lighting of the scene (Lighting): the global switch of the specular light, the ambient light and the other
 * lights. Format 1.1. The lighting is not part of the World in the engine: it is an entry of the file next to "world".
 * <pre>
 * "lighting": { "specular": true, "ambient": { "intensity": 0.3 },
 *   "lights": [ { "type": "directional", "direction": [0.4, 0.8, -0.7], "intensity": 0.75 } ] }
 * </pre>
 *
 * @param specular true when the specular light is on (Lighting.setSpecularLight(true)); optional, off by default
 * @param ambient  the ambient light; optional, none by default
 * @param lights   the directional, point and spot lights, in the order the engine combines them
 *                 (Lighting.getShadowingLights()); optional
 */
public record LightingDto(Boolean specular, AmbientDto ambient, List<LightDto> lights) {
}
