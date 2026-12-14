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
 * A triangle, made of three vertices of its Element given by their index. The order of the three indices is the
 * winding of the triangle, on which its face normal depends: it is kept as written.
 *
 * @param v             the indices of the three vertices in the list of the Element
 * @param color         the color of the triangle; optional
 * @param faceNormal    true to shade the triangle with its face normal instead of the normals of its vertices;
 *                      optional, false by default
 * @param rectoVerso    true for a triangle seen from both sides; optional, false by default
 * @param texture       the texture of the triangle and its texture coordinates; optional
 * @param emissionColor the color the triangle emits by itself, instead of the one of its Element; optional
 * @param emissionMap   the emission map of the triangle, by its identifier in the maps of the World; optional
 */
public record TriangleDto(int[] v, String color, Boolean faceNormal, Boolean rectoVerso, TextureDto texture,
		String emissionColor, String emissionMap) {
}
