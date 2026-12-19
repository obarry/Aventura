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
import java.util.Map;

/**
 * The World: its colors, the table of its maps and its tree of Elements.
 *
 * @param name               the name of the World; optional
 * @param color              the color of the World, used by the Elements that have none; optional
 * @param backgroundColor    the color behind the scene; optional
 * @param backgroundGradient the gradient painted behind the scene instead of the background color; optional
 * @param atmosphere         the air of the World: its haze and its fogs; optional (format 1.1)
 * @param maps               the maps (textures, emission, specular and reflection maps), each listed once under an
 *                           identifier ("m0", "m1"...) by which the Elements and the triangles refer to it; in the
 *                           order of the file (the reader fills a LinkedHashMap); optional
 * @param elements           the root Elements of the World, each with its sub-Elements
 */
public record WorldDto(String name, String color, String backgroundColor, BackgroundGradientDto backgroundGradient,
		AtmosphereDto atmosphere, Map<String, MapDto> maps, List<ElementDto> elements) {
}
