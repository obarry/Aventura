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
 * A camera of the scene (SceneCamera). Format 1.1.
 * <pre>
 * { "name": "orbit", "eye": [-21, -13.5, 17.9], "poi": [-9, -2, 21.5],
 *   "lens": { "type": "FRUSTUM", "left": -0.08, "right": 0.08, "bottom": -0.045, "top": 0.045, "near": 0.1, "far": 400 } }
 * </pre>
 *
 * @param name the name of the camera, unique among the cameras
 * @param eye  the position of the camera (x, y, z)
 * @param poi  the point it looks at (x, y, z)
 * @param up   the up vector (x, y, z); optional, the Z axis by default
 * @param lens its lens
 */
public record CameraDto(String name, float[] eye, float[] poi, float[] up, LensDto lens) {
}
