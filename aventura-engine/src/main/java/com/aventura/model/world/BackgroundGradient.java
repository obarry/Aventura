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
package com.aventura.model.world;

import java.awt.Color;

/**
 * The background of the World as a gradient instead of a flat color: a color at the zenith, one at the horizon, one at
 * the nadir, blended by the elevation of the direction in which each pixel looks. Like a sky, it moves with the
 * direction of the camera, not with the image: looking up shows the zenith, looking down the nadir.
 * <pre>
 *        zenith        s = sin(elevation) = z / |d|, d the direction of the pixel (Z is up)
 *          |
 *   horizon ------     above the horizon: horizon + (zenith - horizon) . s
 *          |           below:             horizon + (nadir - horizon) . (-s)
 *        nadir
 * </pre>
 * The blend is linear in the sine of the elevation: the colors change fast near the horizon and slowly near the zenith,
 * as in a real sky, and the image of the horizon stays where the camera sees it. A studio backdrop is a gradient with a
 * light horizon behind the object and darker zenith and nadir; a clear sky a deep blue zenith over a pale horizon.
 *
 * Drawn by the RenderEngine before the scene, for all the rendering types (see World.setBackgroundGradient()). The
 * haze of the World, when it has no color of its own, takes the color of the gradient behind each object: the objects
 * fade into the background behind them, not into a flat color.
 *
 * @since Dec 2026
 */
public class BackgroundGradient {

	protected final Color zenith, horizon, nadir;

	/**
	 * @param zenith  the color straight up
	 * @param horizon the color at the horizon
	 * @param nadir   the color straight down
	 */
	public BackgroundGradient(Color zenith, Color horizon, Color nadir) {
		if (zenith == null || horizon == null || nadir == null) throw new IllegalArgumentException("The three colors of a gradient are needed");
		this.zenith = zenith;
		this.horizon = horizon;
		this.nadir = nadir;
	}

	/**
	 * The color of the background in a direction (not necessarily of unit length), as a packed RGB int (0xRRGGBB).
	 */
	public int rgbAt(double dx, double dy, double dz) {
		double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
		double s = length > 0 ? dz / length : 0;
		Color to = s >= 0 ? zenith : nadir;
		double t = Math.abs(s);
		int r = (int) Math.round(horizon.getRed() + (to.getRed() - horizon.getRed()) * t);
		int g = (int) Math.round(horizon.getGreen() + (to.getGreen() - horizon.getGreen()) * t);
		int b = (int) Math.round(horizon.getBlue() + (to.getBlue() - horizon.getBlue()) * t);
		return (r << 16) | (g << 8) | b;
	}

	public Color getZenith() {
		return zenith;
	}

	public Color getHorizon() {
		return horizon;
	}

	public Color getNadir() {
		return nadir;
	}

	@Override
	public String toString() {
		return "gradient " + zenith + " / " + horizon + " / " + nadir;
	}
}
