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

import com.aventura.context.PerspectiveContext;
import com.aventura.model.perspective.Perspective;
import com.aventura.model.perspective.PerspectiveType;

/**
 * The lens of a {@link SceneCamera}: the type of projection and the view volume, in world units, by the six bounds the
 * projection is computed from (the window on the near plane, possibly asymmetric, and the near and far distances).
 * <p>
 * A lens has no pixels: the size of the image, the pixels per unit and the resize mode depend on the window of the
 * application, which makes its {@link PerspectiveContext} from the lens ({@link #toPerspectiveContext(int)} or
 * {@link #toPerspectiveContextWithPPU(int)}). Read from a {@link Perspective} ({@link #of(Perspective)}) and given
 * back, the six bounds give the same projection matrix, to the bit.
 *
 * @param type   the type of projection, FRUSTUM or ORTHOGRAPHIC
 * @param left   the left bound of the window on the near plane
 * @param right  the right bound, greater than left
 * @param bottom the bottom bound
 * @param top    the top bound, greater than bottom
 * @param near   the distance of the near plane, positive for a FRUSTUM
 * @param far    the distance of the far plane, greater than near
 * @since 3.6
 */
public record Lens(PerspectiveType type, float left, float right, float bottom, float top, float near, float far) {

	/**
	 * @throws IllegalArgumentException if the type is null, a bound is not a finite number, or the volume is empty
	 */
	public Lens {
		if (type == null) throw new IllegalArgumentException("Lens: the type of projection cannot be null");
		float[] bounds = { left, right, bottom, top, near, far };
		for (float bound : bounds) {
			if (!Float.isFinite(bound)) throw new IllegalArgumentException("Lens: a bound is not a finite number: " + bound);
		}
		if (!(right > left)) throw new IllegalArgumentException("Lens: right (" + right + ") must be greater than left (" + left + ")");
		if (!(top > bottom)) throw new IllegalArgumentException("Lens: top (" + top + ") must be greater than bottom (" + bottom + ")");
		if (!(far > near)) throw new IllegalArgumentException("Lens: far (" + far + ") must be greater than near (" + near + ")");
		if (type == PerspectiveType.FRUSTUM && !(near > 0)) {
			throw new IllegalArgumentException("Lens: the near distance of a FRUSTUM must be positive: " + near);
		}
	}

	/**
	 * @param perspective the perspective of a PerspectiveContext (getPerspective())
	 * @return its lens: its type and its six bounds
	 */
	public static Lens of(Perspective perspective) {
		return new Lens(perspective.getType(), perspective.getLeft(), perspective.getRight(), perspective.getBottom(),
				perspective.getTop(), perspective.getNear(), perspective.getFar());
	}

	/**
	 * A PerspectiveContext of this lens, for an image of a given width in pixels: its height in pixels follows the
	 * proportions of the lens, as with the constructor PerspectiveContext(int pixel_width, float width, float height,
	 * ...).
	 * @param pixelWidth the width of the image in pixels
	 * @return a new PerspectiveContext, with the six bounds of this lens
	 */
	public PerspectiveContext toPerspectiveContext(int pixelWidth) {
		PerspectiveContext context = new PerspectiveContext(pixelWidth, right - left, top - bottom, near, far - near, type);
		// The constructor makes a symmetric volume from the width, height, near distance and depth: the six bounds are
		// set again exactly (an asymmetric lens, and the last bit of the far distance, that near + (far - near) may lose)
		Perspective p = context.getPerspective();
		p.setLeft(left);
		p.setRight(right);
		p.setBottom(bottom);
		p.setTop(top);
		p.setNear(near);
		p.setFar(far);
		return context;
	}

	/**
	 * A PerspectiveContext of this lens, for a given number of pixels per unit: the size of the image in pixels is the
	 * size of the window on the near plane times the PPU, as with the six-bounds constructor of PerspectiveContext.
	 * @param ppu the number of pixels per unit
	 * @return a new PerspectiveContext, with the six bounds of this lens
	 */
	public PerspectiveContext toPerspectiveContextWithPPU(int ppu) {
		return new PerspectiveContext(top, bottom, right, left, far, near, type, ppu);
	}
}
