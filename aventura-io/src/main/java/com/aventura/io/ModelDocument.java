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
import java.util.List;

import com.aventura.model.light.Lighting;
import com.aventura.model.world.World;

/**
 * A World, the scene around it, and what is known of the file it came from: the result of a read, and what a save
 * writes. The scene is what the engine keeps out of the World (format 1.1): the lighting, null when the document has
 * none.
 * <p>
 * A read does not return a bare World because the saves that follow need to know where it came from: saving a
 * document over its own source file in another version of the format is an upgrade, which is never silent (see
 * {@link UpgradePolicy}). A World that was never read from a file is a new document, without source.
 * <p>
 * Immutable: the World and the lighting themselves can be changed (they are the scene), the facts about the file
 * cannot.
 */
public final class ModelDocument {

	private final World world;
	private final Lighting lighting;
	private final Path sourceFile;
	private final FormatVersion sourceVersion;
	private final String generator;
	private final List<String> warnings;

	/**
	 * A document read from a file.
	 * @param world         the World read
	 * @param sourceFile    the file it was read from, or null if it was read from a stream
	 * @param sourceVersion the version of the format the file is in
	 * @param generator     the program that wrote the file, as it says (informational only), or null if it does not
	 *                      say
	 * @param warnings      what the reader noticed without refusing the file (fields of a newer minor version that
	 *                      were ignored...); copied
	 * @throws NullPointerException if the World, the version or the list of warnings is null
	 */
	public ModelDocument(World world, Path sourceFile, FormatVersion sourceVersion, String generator,
			List<String> warnings) {
		this(world, null, sourceFile, sourceVersion, generator, warnings);
	}

	/**
	 * A document read from a file, with its lighting.
	 * @param world         the World read
	 * @param lighting      the lighting read, or null if the file has none
	 * @param sourceFile    the file it was read from, or null if it was read from a stream
	 * @param sourceVersion the version of the format the file is in
	 * @param generator     the program that wrote the file, as it says (informational only), or null if it does not
	 *                      say
	 * @param warnings      what the reader noticed without refusing the file; copied
	 * @throws NullPointerException if the World, the version or the list of warnings is null
	 * @since 3.6
	 */
	public ModelDocument(World world, Lighting lighting, Path sourceFile, FormatVersion sourceVersion,
			String generator, List<String> warnings) {
		if (world == null) throw new NullPointerException("The World of a document cannot be null");
		if (sourceVersion == null) throw new NullPointerException("A document read from a file has a format version");
		this.world = world;
		this.lighting = lighting;
		this.sourceFile = sourceFile;
		this.sourceVersion = sourceVersion;
		this.generator = generator;
		this.warnings = List.copyOf(warnings);
	}

	private ModelDocument(World world, Lighting lighting) {
		if (world == null) throw new NullPointerException("The World of a document cannot be null");
		this.world = world;
		this.lighting = lighting;
		this.sourceFile = null;
		this.sourceVersion = null;
		this.generator = null;
		this.warnings = List.of();
	}

	/**
	 * @param world a World built by the program, never read from a file
	 * @return a new document for it, without source: saving it is never an upgrade
	 * @throws NullPointerException if the World is null
	 */
	public static ModelDocument newDocument(World world) {
		return new ModelDocument(world, null);
	}

	/**
	 * @param world    a World built by the program, never read from a file
	 * @param lighting its lighting, or null
	 * @return a new document for them, without source: saving it is never an upgrade
	 * @throws NullPointerException if the World is null
	 * @since 3.6
	 */
	public static ModelDocument newDocument(World world, Lighting lighting) {
		return new ModelDocument(world, lighting);
	}

	/**
	 * @return the World
	 */
	public World getWorld() {
		return world;
	}

	/**
	 * @return the lighting of the scene, or null if the document has none (a file of format 1.0, or a file written
	 *         without lighting)
	 * @since 3.6
	 */
	public Lighting getLighting() {
		return lighting;
	}

	/**
	 * @return true if this document was read from a file or a stream, false for a new document
	 */
	public boolean isRead() {
		return sourceVersion != null;
	}

	/**
	 * @return the file this document was read from, or null for a new document or one read from a stream
	 */
	public Path getSourceFile() {
		return sourceFile;
	}

	/**
	 * @return the version of the format the source file is in, or null for a new document
	 */
	public FormatVersion getSourceVersion() {
		return sourceVersion;
	}

	/**
	 * @return the program that wrote the source file, as it says, or null if unknown (informational only, never used to
	 *         decide how to read)
	 */
	public String getGenerator() {
		return generator;
	}

	/**
	 * @return what the reader noticed without refusing the file; empty if nothing (an unmodifiable list)
	 */
	public List<String> getWarnings() {
		return warnings;
	}
}
