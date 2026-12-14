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
 * A map laid on a surface (a Texture of the engine): the image it is read from, and how it was read. The image is
 * never embedded: it is referred to by its path.
 *
 * @param path                  the image, by a path relative to the model file, with "/" separators on every
 *                              platform
 * @param name                  the name of the map, when it is not the file name of the image (the default);
 *                              optional
 * @param direction             the direction the image was read with (Texture.TEXTURE_DIRECTION_HORIZONTAL 1 or
 *                              TEXTURE_DIRECTION_VERTICAL 2); optional, vertical by default
 * @param horizontalOrientation the horizontal orientation the image was read with (Texture.TEXTURE_ORIENTATION_NORMAL
 *                              1 or TEXTURE_ORIENTATION_OPPOSITE 2); optional, normal by default
 * @param verticalOrientation   the vertical orientation the image was read with; optional, normal by default
 * @param wrap                  the wrap mode, the name of a SurfaceMap.WrapMode ("REPEAT"...); optional, "CLAMP" by
 *                              default
 */
public record MapDto(String path, String name, Integer direction, Integer horizontalOrientation,
		Integer verticalOrientation, String wrap) {
}
