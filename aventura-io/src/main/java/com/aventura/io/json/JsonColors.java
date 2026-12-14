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
package com.aventura.io.json;

import java.awt.Color;

/**
 * The colors of the Aventura format, as text: {@code "#RRGGBB"} for an opaque color, {@code "#RRGGBBAA"} otherwise,
 * each component in two hexadecimal digits.
 */
final class JsonColors {

	/** Static methods only: no instance */
	private JsonColors() {
	}

	/**
	 * @param color a color, or null
	 * @return the color as text, "#RRGGBB" if it is opaque, "#RRGGBBAA" otherwise; null for null
	 */
	static String toText(Color color) {
		if (color == null) return null;
		String rgb = String.format("#%02X%02X%02X", color.getRed(), color.getGreen(), color.getBlue());
		return color.getAlpha() == 255 ? rgb : rgb + String.format("%02X", color.getAlpha());
	}

	/**
	 * @param text a color as text, "#RRGGBB" or "#RRGGBBAA" (upper or lower case), or null
	 * @return the color, or null for null
	 * @throws IllegalArgumentException if the text is not a color of this form
	 */
	static Color parse(String text) {
		if (text == null) return null;
		if (!text.matches("#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})")) {
			throw new IllegalArgumentException("Not a color (#RRGGBB or #RRGGBBAA expected): " + text);
		}
		int r = Integer.parseInt(text.substring(1, 3), 16);
		int g = Integer.parseInt(text.substring(3, 5), 16);
		int b = Integer.parseInt(text.substring(5, 7), 16);
		int a = text.length() == 9 ? Integer.parseInt(text.substring(7, 9), 16) : 255;
		return new Color(r, g, b, a);
	}
}
