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
package com.aventura.engine;

import com.aventura.context.PerspectiveContext;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.world.BackgroundGradient;
import com.aventura.view.GUIView;

/**
 * Draws the background gradient of the World (see BackgroundGradient), into the back buffer, at the start of the
 * frame: everything is then drawn over it, whatever the rendering type.
 *
 * Each pixel looks in the direction d = forward + x / focal . side + y / focal . up (centered coordinates, Y up; the
 * same rays as AtmosphereRenderer), and gets the color of the gradient in that direction. Under an orthographic
 * perspective all the rays are parallel: the background is the color in the direction of the camera. Each row is
 * independent: the rows are shared between the threads of the rasterization. When the view gives no access to its
 * pixels (GUIView.getBackPixels()), the background stays the flat background color.
 *
 * @since Dec 2026
 */
public class BackgroundRenderer {

	private final PerspectiveContext perspectiveCtx;
	private final GUIView view;

	public BackgroundRenderer(PerspectiveContext perspectiveCtx, GUIView view) {
		this.perspectiveCtx = perspectiveCtx;
		this.view = view;
	}

	/**
	 * @param gradient the gradient to draw
	 * @param camera   the camera of the view
	 * @param bands    the threads to share the rows with (see BandRasterizer.runRows()), or null for the calling thread
	 * @return true if the gradient was drawn
	 */
	public boolean render(BackgroundGradient gradient, Camera camera, BandRasterizer bands) {
		int[] pixels = view.getBackPixels();
		if (pixels == null || gradient == null || camera == null || camera.getEye() == null) return false;
		final int width = view.getViewWidth(), height = view.getViewHeight();
		final int halfWidth = width / 2, halfHeight = height / 2;
		Vector4 f = camera.getForward(), s = camera.getSide(), u = camera.getUp();
		final double fx = f.getX(), fy = f.getY(), fz = f.getZ();
		if (perspectiveCtx.getPerspectiveType() != PerspectiveType.FRUSTUM) {
			java.util.Arrays.fill(pixels, 0, width * height, gradient.rgbAt(fx, fy, fz));
			return true;
		}
		final double sx = s.getX(), sy = s.getY(), sz = s.getZ(), ux = u.getX(), uy = u.getY(), uz = u.getZ();
		final double focal = focal(perspectiveCtx);
		BandRasterizer.runRows(bands, 0, height, r -> {
			double ny = (halfHeight - r) / focal;
			int base = r * width;
			for (int c = 0; c < width; c++) {
				double nx = (c - halfWidth) / focal;
				pixels[base + c] = gradient.rgbAt(fx + nx * sx + ny * ux, fy + nx * sy + ny * uy, fz + nx * sz + ny * uz);
			}
		});
		return true;
	}

	/** The distance of the image plane, in pixels: a pixel at x pixels from the center looks at x / focal (same as AtmosphereRenderer). */
	static double focal(PerspectiveContext perspectiveCtx) {
		return perspectiveCtx.getPixelHalfWidth() * 2.0 * perspectiveCtx.getPerspective().getNear()
				/ (perspectiveCtx.getPerspective().getRight() - perspectiveCtx.getPerspective().getLeft());
	}
}
