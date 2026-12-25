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

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import com.aventura.io.json.JsonModelReader;
import com.aventura.io.json.JsonModelWriter;
import com.aventura.io.obj.ObjModelReader;
import com.aventura.io.obj.ObjModelWriter;
import com.aventura.io.stl.StlModelReader;
import com.aventura.io.stl.StlModelWriter;

/**
 * The registry of the model file formats: which reader and which writer for a file, chosen by the extension of its
 * name. The Aventura format ({@code .av3d}, {@code .av3d.gz}), the Wavefront OBJ format ({@code .obj}) and the STL
 * format ({@code .stl}) are registered from the start; glTF will be registered the same way (docs/MODEL_FILE_IO.md, phase 4), and an application can
 * register its own.
 * <pre>
 * ModelFormat format = ModelFormats.forFile(Path.of("temple.av3d"));   // the Aventura format
 * ModelDocument document = format.reader().get().read(file);
 * </pre>
 * The extension chooses the format; inside a format, the content decides the rest (a {@code .av3d} file compressed with
 * gzip is recognized by its first bytes, whatever its name).
 * <p>
 * Static and thread safe: the list is a CopyOnWriteArrayList, read often and written rarely.
 */
public final class ModelFormats {

	/**
	 * A model file format.
	 *
	 * @param name       its name, for the person who chooses a file ("Aventura 3D")
	 * @param extensions the extensions of its files, in lower case, with their dot (".av3d", ".av3d.gz")
	 * @param reader     makes a reader of the format
	 * @param writer     makes a writer of the format, or null for a format that is only read
	 */
	public record ModelFormat(String name, List<String> extensions, Supplier<ModelReader> reader,
			Supplier<ModelWriter> writer) {

		/**
		 * @param name the name of a file
		 * @return the length of the longest extension of this format the name ends with, 0 if none
		 */
		int match(String name) {
			String lower = name.toLowerCase(Locale.ROOT);
			int best = 0;
			for (String e : extensions) {
				if (lower.endsWith(e)) best = Math.max(best, e.length());
			}
			return best;
		}
	}

	/** The Aventura format: JSON text, compressed with gzip or not */
	public static final ModelFormat AVENTURA_3D = new ModelFormat("Aventura 3D", List.of(".av3d", ".av3d.gz"),
			JsonModelReader::new, JsonModelWriter::new);

	/** The Wavefront OBJ format: the model in {@code .obj}, its materials in a {@code .mtl} library next to it */
	public static final ModelFormat OBJ = new ModelFormat("Wavefront OBJ", List.of(".obj"), ObjModelReader::new,
			ObjModelWriter::new);

	/** The STL format, binary or ASCII: the triangles of a model, as 3D printing exchanges them (one file, no color) */
	public static final ModelFormat STL = new ModelFormat("STL", List.of(".stl"), StlModelReader::new,
			StlModelWriter::new);

	private static final List<ModelFormat> FORMATS = new CopyOnWriteArrayList<>(List.of(AVENTURA_3D, OBJ, STL));

	/** Static methods only: no instance */
	private ModelFormats() {
	}

	/**
	 * Adds a format.
	 * @param format the format
	 * @throws IllegalArgumentException if one of its extensions belongs to a format already registered
	 */
	public static synchronized void register(ModelFormat format) {
		for (String e : format.extensions()) {
			for (ModelFormat f : FORMATS) {
				if (f.extensions().contains(e)) {
					throw new IllegalArgumentException("The extension " + e + " is already the one of " + f.name());
				}
			}
		}
		FORMATS.add(format);
	}

	/**
	 * @return the formats registered, in the order of their registration (an unmodifiable copy)
	 */
	public static List<ModelFormat> all() {
		return List.copyOf(FORMATS);
	}

	/**
	 * @return every extension of every format, for a file chooser or a message (".av3d", ".av3d.gz"...)
	 */
	public static List<String> extensions() {
		List<String> all = new ArrayList<>();
		for (ModelFormat f : FORMATS) all.addAll(f.extensions());
		return all;
	}

	/**
	 * @param file a model file
	 * @return its format, by the extension of its name (the longest that matches: ".av3d.gz" before ".gz"); case is
	 *         ignored
	 * @throws ModelIOException if no format has this extension
	 */
	public static ModelFormat forFile(Path file) throws ModelIOException {
		String name = file.getFileName() == null ? "" : file.getFileName().toString();
		ModelFormat best = null;
		int bestLength = 0;
		for (ModelFormat f : FORMATS) {
			int length = f.match(name);
			if (length > bestLength) {
				best = f;
				bestLength = length;
			}
		}
		if (best == null) {
			throw new ModelIOException(name + ": not a model file of a known format (extensions: " + extensions() + ")");
		}
		return best;
	}
}
