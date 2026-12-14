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

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

/**
 * Reads a model file into a {@link ModelDocument}. One implementation per format: the Aventura format
 * ({@code com.aventura.io.json}) first, OBJ and glTF later.
 * <p>
 * A reader never returns a partly built World: a file it cannot read whole is refused with a
 * {@link ModelIOException} that says what is wrong and where. A file that was compressed with gzip is recognized by
 * its first bytes, whatever its name, and read the same way.
 */
public interface ModelReader {

	/**
	 * Reads a model file. The relative paths of the textures it refers to are resolved against the folder of the
	 * file, not against the working directory.
	 * @param file the model file
	 * @return the World read, with the version of the file and the warnings of the reader
	 * @throws ModelIOException if the file is not a model of this format, is malformed, or is of a format version this
	 *                          reader cannot read
	 * @throws IOException      if the file or a texture cannot be read
	 */
	ModelDocument read(Path file) throws IOException;

	/**
	 * Reads a model from a stream (a resource of the classpath, a network connection...). The stream is read to its
	 * end and not closed: the caller opened it, the caller closes it.
	 * @param in     the stream to read
	 * @param folder the folder the relative paths of the textures are resolved against, or null if the model refers to
	 *               no texture by a relative path (one that does is then refused)
	 * @return the World read; the document has no source file
	 * @throws ModelIOException if the content is not a model of this format, is malformed, or is of a format version
	 *                          this reader cannot read
	 * @throws IOException      if the stream or a texture cannot be read
	 */
	ModelDocument read(InputStream in, Path folder) throws IOException;
}
