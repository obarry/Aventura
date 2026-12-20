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
import java.nio.file.Path;

import com.aventura.model.world.World;

/**
 * The simplest way to load and save a model: the format is chosen by the extension of the file
 * ({@link ModelFormats}), and the reader or the writer of that format does the work.
 * <pre>
 * ModelFiles.save(world, Path.of("temple.av3d"));                   // a World built by the program
 *
 * ModelDocument document = ModelFiles.load(Path.of("temple.av3d"));  // the World, and where it came from
 * World world = document.getWorld();
 * ...
 * ModelFiles.save(document, document.getSourceFile(), new SaveOptions()
 *         .upgradeConfirmation((file, from, to) -&gt; askTheUser(file, from, to)));
 * </pre>
 * A facade: a few static methods in front of the registry, the readers and the writers, for the common cases. The
 * classes behind it stay available for the others (a stream, a format chosen by the program...).
 */
public final class ModelFiles {

	/** Static methods only: no instance */
	private ModelFiles() {
	}

	/**
	 * Loads a model file.
	 * @param file the model file; its extension gives its format
	 * @return the World read, with the version of the file and the warnings of the reader
	 * @throws ModelIOException if the format is unknown, or the file cannot be read as a model of its format
	 * @throws IOException      if the file or an image cannot be read
	 */
	public static ModelDocument load(Path file) throws IOException {
		return ModelFormats.forFile(file).reader().get().read(file);
	}

	/**
	 * Saves a document. Saving it over its own source file, when that file is in another version of the format,
	 * follows the {@link UpgradePolicy} of the options.
	 * @param document the document to save
	 * @param file     the file to write; its extension gives its format
	 * @param options  the save options
	 * @throws ModelUpgradeRefusedException if an upgrade was refused (the file is untouched)
	 * @throws ModelIOException             if the format is unknown, only read, or cannot hold the World
	 * @throws IOException                  if the file cannot be written
	 */
	public static void save(ModelDocument document, Path file, SaveOptions options) throws IOException {
		writer(file).write(document, file, options);
	}

	/**
	 * Saves a document with the default options.
	 * @param document the document to save: its World and its scene (the lighting)
	 * @param file     the file to write; its extension gives its format
	 * @throws ModelUpgradeRefusedException if the save is an upgrade of the source file that the default policy refuses
	 *                                      (see {@link SaveOptions})
	 * @throws ModelIOException             if the format is unknown, only read, or cannot hold the document
	 * @throws IOException                  if the file cannot be written
	 * @since 3.6
	 */
	public static void save(ModelDocument document, Path file) throws IOException {
		save(document, file, new SaveOptions());
	}

	/**
	 * Saves a World built by the program, with the default options.
	 * @param world the World to save
	 * @param file  the file to write; its extension gives its format
	 * @throws ModelIOException if the format is unknown, only read, or cannot hold the World
	 * @throws IOException      if the file cannot be written
	 */
	public static void save(World world, Path file) throws IOException {
		save(world, file, new SaveOptions());
	}

	/**
	 * Saves a World built by the program.
	 * @param world   the World to save
	 * @param file    the file to write; its extension gives its format
	 * @param options the save options (compression...)
	 * @throws ModelIOException if the format is unknown, only read, or cannot hold the World
	 * @throws IOException      if the file cannot be written
	 */
	public static void save(World world, Path file, SaveOptions options) throws IOException {
		writer(file).write(world, file, options);
	}

	private static ModelWriter writer(Path file) throws ModelIOException {
		ModelFormats.ModelFormat format = ModelFormats.forFile(file);
		if (format.writer() == null) {
			throw new ModelIOException(file.getFileName() + ": the format " + format.name() + " is only read, not written");
		}
		return format.writer().get();
	}
}
