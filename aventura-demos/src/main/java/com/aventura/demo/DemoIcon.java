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
package com.aventura.demo;

import java.awt.Image;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * The icon of Aventura, shown by the windows of the demos in place of the default icon of Java. Its files are in the
 * resources of the aventura-demos module ({@code src/main/resources/icon}), read from the classpath like the textures
 * (see DemoTextures).
 * <pre>
 *   JFrame frame = new JFrame("My demo");
 *   frame.setIconImages(DemoIcon.images());
 * </pre>
 * The icon is given in several sizes, not in a single one: the system takes the closest to what it needs (about 16
 * pixels in the title bar, 32 or more in the task bar) rather than shrinking a large image, which would blur it. The
 * sizes below 48 pixels are a simplified drawing, made to stay readable when small (see docs/BRAND.md).
 * <p>
 * The dialogs of a window (e.g. StatisticsWindow) take the icon of their owner: nothing to do for them.
 *
 * @since 3.7
 */
public final class DemoIcon {

	/** The folder of the icon, in the resources of the demos */
	public static final String FOLDER = "/icon/";

	/** The sizes of the icon, in pixels (its width and its height), in ascending order */
	private static final int[] SIZES = { 16, 24, 32, 48, 64, 128, 256 };

	private DemoIcon() {
	}

	/**
	 * @return the icon in all its sizes, in ascending order, to give to Window.setIconImages()
	 */
	public static List<Image> images() {
		List<Image> images = new ArrayList<>();
		for (int size : SIZES) {
			images.add(load("icon_" + size + ".png"));
		}
		return images;
	}

	private static Image load(String fileName) {
		URL url = DemoIcon.class.getResource(FOLDER + fileName);
		if (url == null) {
			throw new IllegalStateException("No icon " + fileName + " in the resources of the demos (" + FOLDER + ")");
		}
		try {
			return ImageIO.read(url);
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot read the icon " + fileName, e);
		}
	}
}
