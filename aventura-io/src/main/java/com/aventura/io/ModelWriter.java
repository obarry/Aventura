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
import java.io.OutputStream;
import java.nio.file.Path;

import com.aventura.model.world.World;

/**
 * Writes a World to a model file. One implementation per format, like {@link ModelReader}.
 * <p>
 * A writer always writes the current version of its format. Saving a document over its own source file when that
 * file is in another version is decided by the {@link UpgradePolicy} of the {@link SaveOptions}; saving to any other
 * file is a plain "Save as".
 * <p>
 * A texture is written as a path relative to the model file, so that the model and its textures can move together. A
 * texture that was not read from a file (created texel by texel) cannot be saved: the writer refuses the World with a
 * {@link ModelIOException} that names it.
 */
public interface ModelWriter {

	/**
	 * Saves a document to a file. If the file is the source file of the document and the document was read in
	 * another version of the format, the save is an upgrade and follows the policy of the options.
	 * @param document the document to save
	 * @param file     the file to write (replaced if it exists)
	 * @param options  the save options
	 * @throws ModelUpgradeRefusedException if an upgrade was refused (the file is untouched)
	 * @throws ModelIOException             if the World cannot be saved in this format (a texture without source
	 *                                      file...)
	 * @throws IOException                  if the file cannot be written
	 */
	void write(ModelDocument document, Path file, SaveOptions options) throws IOException;

	/**
	 * Saves a World built by the program, never read from a file: never an upgrade.
	 * @param world   the World to save
	 * @param file    the file to write (replaced if it exists)
	 * @param options the save options
	 * @throws ModelIOException if the World cannot be saved in this format
	 * @throws IOException      if the file cannot be written
	 */
	default void write(World world, Path file, SaveOptions options) throws IOException {
		write(ModelDocument.newDocument(world), file, options);
	}

	/**
	 * Writes a document to a stream, uncompressed: its World and the scene it carries (the lighting). The stream is
	 * not closed: the caller opened it, the caller closes it.
	 * @param document the document to write
	 * @param out      the stream to write to
	 * @param folder   the folder the paths of the textures are made relative to (where the model will live)
	 * @throws ModelIOException if the document cannot be saved in this format
	 * @throws IOException      if the stream cannot be written
	 * @since 3.6
	 */
	void write(ModelDocument document, OutputStream out, Path folder) throws IOException;

	/**
	 * Writes a World to a stream, uncompressed. The stream is not closed: the caller opened it, the caller closes it.
	 * @param world  the World to write
	 * @param out    the stream to write to
	 * @param folder the folder the paths of the textures are made relative to (where the model will live)
	 * @throws ModelIOException if the World cannot be saved in this format
	 * @throws IOException      if the stream cannot be written
	 */
	default void write(World world, OutputStream out, Path folder) throws IOException {
		write(ModelDocument.newDocument(world), out, folder);
	}
}
