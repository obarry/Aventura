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
package com.aventura.io.stl;

import com.aventura.io.FormatVersion;

/**
 * What the reader and the writer of the STL format have in common.
 */
final class StlFormat {

	/** The extension of the files, in lower case */
	static final String EXTENSION = ".stl";

	/** The size of the header of a binary file, in bytes */
	static final int HEADER_SIZE = 80;

	/** The size of the header and of the count of triangles of a binary file, in bytes */
	static final int PREAMBLE_SIZE = HEADER_SIZE + 4;

	/** The size of a triangle of a binary file: 12 floats and a 16 bits attribute */
	static final int TRIANGLE_SIZE = 50;

	/** STL has no version a file declares. The document of a file read says 1.0, as the OBJ ones do. */
	static final FormatVersion VERSION = new FormatVersion(1, 0);

	private StlFormat() {
	}

	/** @return the name of a file without its extension (".stl" or whatever it is) */
	static String baseName(String fileName) {
		if (fileName.toLowerCase(java.util.Locale.ROOT).endsWith(EXTENSION)) {
			return fileName.substring(0, fileName.length() - EXTENSION.length());
		}
		int dot = fileName.lastIndexOf('.');
		return dot > 0 ? fileName.substring(0, dot) : fileName;
	}
}
