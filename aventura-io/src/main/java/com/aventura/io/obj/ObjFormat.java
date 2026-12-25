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
package com.aventura.io.obj;

import com.aventura.io.FormatVersion;

/**
 * What the readers and the writer of the OBJ format have in common.
 */
final class ObjFormat {

	/** The extension of the files, in lower case */
	static final String EXTENSION = ".obj";

	/** The extension of the material libraries that go with the files */
	static final String MATERIAL_EXTENSION = ".mtl";

	/**
	 * OBJ has no version of its own that a file declares. The document of a file read says 1.0, so that it can be
	 * told from a document of the Aventura format, whose versions it does not follow.
	 */
	static final FormatVersion VERSION = new FormatVersion(1, 0);

	private ObjFormat() {
	}

	/** @return the name of a file without its extension (".obj" or whatever it is) */
	static String baseName(String fileName) {
		if (fileName.toLowerCase(java.util.Locale.ROOT).endsWith(EXTENSION)) {
			return fileName.substring(0, fileName.length() - EXTENSION.length());
		}
		int dot = fileName.lastIndexOf('.');
		return dot > 0 ? fileName.substring(0, dot) : fileName;
	}
}
