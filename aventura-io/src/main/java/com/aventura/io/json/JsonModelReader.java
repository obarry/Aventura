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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

import com.aventura.io.FormatVersion;
import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.io.ModelReader;
import com.aventura.io.json.dto.ModelFileDto;
import com.aventura.model.world.World;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;

/**
 * Reads a model file of the Aventura format ({@code .av3d}), compressed with gzip or not, into a
 * {@link ModelDocument}.
 * <ol>
 * <li>The bytes: a file compressed with gzip is recognized by its first two bytes ({@code 1F 8B}), whatever its
 *     name, and decompressed. The file is read whole (the format is not made for streaming).</li>
 * <li>The JSON tree, parsed strictly (no comments, no quotes left out: a file must be valid JSON).</li>
 * <li>The head: the signature {@code "AVENTURA3D"} and the version. A file of a newer <b>major</b> version is
 *     refused; a file of a newer <b>minor</b> version is read, with a warning.</li>
 * <li>The entries the DTOs (Data Transfer Objects) have no place for are reported as warnings
 *     ({@link UnknownEntries}), then the JSON library fills the DTOs.</li>
 * <li>{@link DtoToModel} checks the DTOs, loads the images and builds the World.</li>
 * </ol>
 * Any failure is a {@link ModelIOException} that names the file and what is wrong; no partly built World is ever
 * returned.
 */
public class JsonModelReader implements ModelReader {

	/** Strict: the files are written by programs, and a file that is not valid JSON is refused, not guessed */
	private final Gson gson = new GsonBuilder().setStrictness(Strictness.STRICT).create();

	/**
	 * A reader of the Aventura format. It keeps no state between two files: one reader can read them all.
	 */
	public JsonModelReader() {
	}

	@Override
	public ModelDocument read(Path file) throws IOException {
		byte[] bytes = Files.readAllBytes(file);
		Path absolute = file.toAbsolutePath().normalize();
		return read(bytes, absolute.getParent(), absolute, file.getFileName().toString());
	}

	@Override
	public ModelDocument read(InputStream in, Path folder) throws IOException {
		return read(in.readAllBytes(), folder, null, "the stream");
	}

	/**
	 * @param bytes  the content of the file, compressed or not
	 * @param folder the folder the relative paths of the images are resolved against, or null
	 * @param file   the file read, or null for a stream
	 * @param source the file as the messages name it
	 */
	private ModelDocument read(byte[] bytes, Path folder, Path file, String source) throws IOException {
		String text = text(bytes);
		JsonElement tree;
		try {
			tree = gson.fromJson(text, JsonElement.class);
		} catch (JsonParseException e) {
			throw new ModelIOException(source + ": not a valid JSON text: " + e.getMessage(), e);
		}
		if (tree == null || !tree.isJsonObject()) {
			throw new ModelIOException(source + ": not an Aventura 3D model (the file is not a JSON object)");
		}

		List<String> warnings = new ArrayList<>();
		FormatVersion version = checkHead(tree.getAsJsonObject(), source, warnings);

		List<String> unknown = new ArrayList<>();
		UnknownEntries.find(tree, ModelFileDto.class, "", unknown);
		for (String entry : unknown) {
			warnings.add("entry \"" + entry + "\" unknown to the format " + Av3dFormat.VERSION + ", ignored");
		}

		ModelFileDto dto;
		try {
			dto = gson.fromJson(tree, ModelFileDto.class);
		} catch (JsonParseException | IllegalStateException | NumberFormatException e) {
			// A value of the wrong type: a text where a number is expected, an object where a list is...
			throw new ModelIOException(source + ": " + e.getMessage(), e);
		}

		World world = new DtoToModel(folder, source, warnings).toModel(dto.world());
		return new ModelDocument(world, file, version, dto.generator(), warnings);
	}

	/**
	 * @return the text of the file, decompressed if it was compressed with gzip, without the byte order mark an editor
	 *         may have put at its head
	 */
	private static String text(byte[] bytes) throws IOException {
		if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0x1F && (bytes[1] & 0xFF) == 0x8B) {
			try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
				bytes = in.readAllBytes();
			}
		}
		String text = new String(bytes, StandardCharsets.UTF_8);
		return text.startsWith("﻿") ? text.substring(1) : text;
	}

	/**
	 * Checks the signature and the version of the file.
	 * @return the version of the file
	 * @throws ModelIOException if it is not a model of this format, or of a version this reader cannot read
	 */
	private static FormatVersion checkHead(JsonObject head, String source, List<String> warnings)
			throws ModelIOException {
		JsonElement format = head.get("format");
		if (format == null || !format.isJsonPrimitive() || !Av3dFormat.SIGNATURE.equals(format.getAsString())) {
			throw new ModelIOException(source + ": not an Aventura 3D model (no \"format\": \"" + Av3dFormat.SIGNATURE
					+ "\" entry)");
		}
		JsonElement text = head.get("version");
		if (text == null || !text.isJsonPrimitive()) {
			throw new ModelIOException(source + ": no \"version\" entry");
		}
		FormatVersion version;
		try {
			version = FormatVersion.parse(text.getAsString());
		} catch (IllegalArgumentException e) {
			throw new ModelIOException(source + ": " + e.getMessage(), e);
		}
		FormatVersion current = Av3dFormat.VERSION;
		if (version.major() != current.major()) {
			throw new ModelIOException(source + ": the file is in format " + version + ", this program reads the format "
					+ current.major() + ".x (up to " + current + ")"
					+ (version.isNewerThan(current) ? ": it was written by a more recent program" : ""));
		}
		if (version.isNewerThan(current)) {
			warnings.add("the file is in format " + version + ", more recent than the format " + current
					+ " of this program: what it does not know was ignored, and would be lost if the file were saved"
					+ " again");
		}
		return version;
	}
}
