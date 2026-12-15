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
 * The texture of a triangle and where its three vertices are on it. A triangle may have texture coordinates without a
 * texture of its own: its emission map, or the maps of its Element, are read at these coordinates.
 *
 * @param ref         the texture, by its identifier in the maps of the World; optional
 * @param uv          the texture coordinates of the three vertices, in the order of the vertices: (u, v), or
 *                    (u, v, w) when w is not 1. The engine interpolates homogeneous coordinates and reads the
 *                    texture at (u / w, v / w): a tiny w at the summit of a cone (FanMesh) keeps its texture from
 *                    shrinking there
 * @param orientation the texture orientation of the triangle (Triangle.getTextureOrientation()); optional, 0 by
 *                    default
 */
public record TextureDto(String ref, float[][] uv, Integer orientation) {
}
