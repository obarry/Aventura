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

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.GZIPOutputStream;

import com.aventura.io.FormatVersion;
import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.io.ModelUpgradeRefusedException;
import com.aventura.io.ModelWriter;
import com.aventura.io.SaveOptions;
import com.aventura.io.UpgradeConfirmation;
import com.aventura.io.json.dto.ModelFileDto;
import com.aventura.model.world.World;
import com.google.gson.Gson;
import com.google.gson.JsonElement;

/**
 * Writes a World in the Aventura format ({@code .av3d}): a JSON text, compressed with gzip on request.
 * <ol>
 * <li>{@link ModelToDto} turns the World into the DTOs (Data Transfer Objects) of the file, and refuses what cannot
 *     be saved, before anything is written.</li>
 * <li>The JSON library turns the DTOs into a JSON tree, leaving out the null components.</li>
 * <li>{@link CompactJsonPrinter} writes the tree as a readable text: a vertex or a triangle on one line.</li>
 * </ol>
 * A file is never left half written: the text goes to a temporary file in the same folder, which then replaces the
 * file in one move. A failure leaves the old file as it was.
 * <p>
 * Saving a document over its own source file, when that file is in another version of the format, follows the
 * {@link com.aventura.io.UpgradePolicy} of the options.
 */
public class JsonModelWriter implements ModelWriter {

	private final Gson gson = new Gson();
	private final CompactJsonPrinter printer = new CompactJsonPrinter();

	/**
	 * A writer of the Aventura format. It keeps no state between two files: one writer can write them all.
	 */
	public JsonModelWriter() {
	}

	@Override
	public void write(ModelDocument document, Path file, SaveOptions options) throws IOException {
		Path target = file.toAbsolutePath().normalize();
		if (!Files.isDirectory(target.getParent())) {
			// Said plainly: otherwise the error would name the temporary file
			throw new NoSuchFileException(target.getParent().toString(), null,
					"the folder of the model file does not exist");
		}
		boolean rewrite = isRewriteInAnotherVersion(document, target);
		if (rewrite) checkUpgrade(target, document.getSourceVersion(), options);

		// Everything that can be refused is refused here, before the file is touched
		String text = text(document.getWorld(), target.getParent());

		if (rewrite && options.isKeepBackup()) {
			Files.copy(target, target.resolveSibling(target.getFileName() + ".bak"),
					StandardCopyOption.REPLACE_EXISTING);
		}
		boolean compress = options.isCompress() || target.getFileName().toString().endsWith(".gz");
		Path temporary = Files.createTempFile(target.getParent(), target.getFileName().toString(), ".tmp");
		try {
			try (OutputStream out = compress ? new GZIPOutputStream(Files.newOutputStream(temporary))
					: Files.newOutputStream(temporary)) {
				out.write(text.getBytes(StandardCharsets.UTF_8));
			}
			Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temporary); // only if the move did not happen
		}
	}

	@Override
	public void write(World world, OutputStream out, Path folder) throws IOException {
		Writer writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
		writer.write(text(world, folder));
		writer.flush(); // not closed: the caller closes the stream
	}

	/**
	 * @param world  the World to write
	 * @param folder the folder of the model file, which the paths of the images are made relative to
	 * @return the text of the file
	 * @throws ModelIOException if the World cannot be saved in this format
	 */
	String text(World world, Path folder) throws ModelIOException {
		ModelFileDto dto = new ModelToDto(folder).toDto(world, generator());
		JsonElement tree;
		try {
			tree = gson.toJsonTree(dto);
		} catch (IllegalArgumentException e) {
			// JSON has no NaN nor infinity: a coordinate or a color component that is not a number
			throw new ModelIOException("The World holds a value JSON cannot write: " + e.getMessage(), e);
		}
		return printer.print(tree);
	}

	/**
	 * @return true if the file is the source file of the document, which was read in another version of the format
	 */
	private static boolean isRewriteInAnotherVersion(ModelDocument document, Path target) throws IOException {
		if (!document.isRead() || document.getSourceFile() == null) return false;
		if (document.getSourceVersion().equals(Av3dFormat.VERSION)) return false;
		Path source = document.getSourceFile().toAbsolutePath().normalize();
		return source.equals(target) || (Files.exists(source) && Files.exists(target) && Files.isSameFile(source, target));
	}

	/**
	 * Applies the upgrade policy of the options.
	 * @throws ModelUpgradeRefusedException if the rewrite is refused
	 */
	private static void checkUpgrade(Path file, FormatVersion fileVersion, SaveOptions options)
			throws ModelUpgradeRefusedException {
		FormatVersion current = Av3dFormat.VERSION;
		switch (options.getUpgradePolicy()) {
		case UPGRADE:
			return;
		case REFUSE:
			throw new ModelUpgradeRefusedException(file, fileVersion, current);
		case ASK:
		default:
			UpgradeConfirmation confirmation = options.getUpgradeConfirmation();
			// Nobody to ask: refused, so that a program that did not plan for it never rewrites a file by surprise
			if (confirmation == null || !confirmation.confirm(file, fileVersion, current)) {
				throw new ModelUpgradeRefusedException(file, fileVersion, current);
			}
		}
	}

	/**
	 * @return "Aventura 3D" and the version of the jar of this module, when it runs from its jar ("Aventura 3D" alone
	 *         when it runs from its classes, in an IDE)
	 */
	private static String generator() {
		String version = JsonModelWriter.class.getPackage().getImplementationVersion();
		return version == null ? "Aventura 3D" : "Aventura 3D " + version;
	}
}
