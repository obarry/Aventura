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
package com.aventura.io;

import com.aventura.math.vector.Vector4;
import com.aventura.model.world.Element;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;

/**
 * Changes made to the texture coordinates of a model after it was read.
 * <p>
 * The origin of the texture coordinates of an OBJ file is the bottom left corner of the image (the readers follow
 * that rule), the engine's is the top left one. A model whose textures were saved the other way up, or exported from
 * a tool that puts the origin at the top, shows the parts of its image in the wrong places: on a tree whose image
 * holds the leaves above the bark, the leaves wear the bark and the trunk is green. {@link #flipV(World)} turns every
 * coordinate upside down, which puts the parts back; calling it again undoes it.
 *
 * @since 3.7
 */
public final class TextureCoordinates {

	private TextureCoordinates() {
	}

	/**
	 * Turns the texture coordinates of every triangle of the World upside down: the vertical coordinate t of the
	 * engine (0 at the top of the image, 1 at the bottom) becomes 1 - t. The triangles without texture coordinates are
	 * left alone.
	 *
	 * @param world the World, with its Elements and their sub-Elements
	 * @return the number of triangles changed
	 */
	public static int flipV(World world) {
		int changed = 0;
		for (Element element : world.getElements()) {
			changed += flipV(element);
		}
		return changed;
	}

	/**
	 * Turns the texture coordinates of the triangles of an Element, and of its sub-Elements, upside down (see
	 * {@link #flipV(World)}).
	 *
	 * @param element the Element
	 * @return the number of triangles changed
	 */
	public static int flipV(Element element) {
		int changed = 0;
		for (Triangle triangle : element.getTriangles()) {
			if (!triangle.hasTextureCoordinates()) continue;
			// New vectors: a coordinate shared by several triangles must not be turned several times
			triangle.setTexture(flipped(triangle.getTexVec1()), flipped(triangle.getTexVec2()), flipped(triangle.getTexVec3()));
			changed++;
		}
		if (element.getSubElements() != null) { // null for an Element that has none
			for (Element sub : element.getSubElements()) {
				changed += flipV(sub);
			}
		}
		return changed;
	}

	private static Vector4 flipped(Vector4 t) {
		return new Vector4(t.getX(), 1 - t.getY(), t.getZ(), t.getW());
	}
}
