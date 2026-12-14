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
 * An Element: its own data, its geometry (vertices, then triangles that refer to them by index) and its sub-Elements.
 * <p>
 * The matrix is the <b>local</b> model matrix of the Element (its own Transformation), not the matrix accumulated from
 * the World, which the parents give back when the tree is rebuilt.
 *
 * @param name            the name of the Element, as the engine has it (with the number the constructor appended)
 * @param closed          true for a closed Element (its faces turned away from the eye are hidden); optional, false
 *                        by default
 * @param color           the color of the Element, inherited by its sub-Elements; optional
 * @param specular        the specular color and exponent; optional
 * @param emissionColor   the color the Element emits by itself, whatever the lights; optional
 * @param emissionMap     the emission map, by its identifier in the maps of the World; optional
 * @param specularMap     the specular map, by its identifier in the maps of the World; optional
 * @param reflection      the environment reflection; optional
 * @param matrix          the local model matrix, 16 numbers row by row; optional, the identity by default
 * @param vertices        the vertices of the Element, numbered from 0 in this order; optional
 * @param triangles       the triangles of the Element; optional
 * @param children        the sub-Elements; optional
 */
public record ElementDto(String name, Boolean closed, String color, SpecularDto specular, String emissionColor,
		String emissionMap, String specularMap, ReflectionDto reflection, float[] matrix, List<VertexDto> vertices,
		List<TriangleDto> triangles, List<ElementDto> children) {
}
