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

import com.aventura.io.FormatVersion;

/**
 * The constants of the Aventura format: the signature and the version written at the head of every file, and the
 * file extensions. The format itself is described in docs/MODEL_FILE_IO.md, section 4.
 */
public final class Av3dFormat {

	/** The signature of the format, the value of the first entry of every file: {@code "format": "AVENTURA3D"} */
	public static final String SIGNATURE = "AVENTURA3D";

	/**
	 * The version of the format written by this program, the second entry of every file. 1.0: the World (phase 1). 1.1:
	 * the atmosphere of the World, and the scene around it (phase 3); a file of format 1.0 is read as it is.
	 */
	public static final FormatVersion VERSION = new FormatVersion(1, 1);

	/** The extension of a model file (JSON text inside) */
	public static final String EXTENSION = ".av3d";

	/** The extension of a model file compressed with gzip (the same text, wrapped) */
	public static final String COMPRESSED_EXTENSION = ".av3d.gz";

	/** Constants only: no instance */
	private Av3dFormat() {
	}
}
