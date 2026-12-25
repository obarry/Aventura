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

import java.awt.Color;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Reads a material library ({@code .mtl}): the {@code newmtl} lines and the few statements of each material the
 * engine can use. What a line says that the engine cannot show (transparency, illumination models, bump maps...) is
 * left out without refusing the file: the library of a model found on the web is rarely clean, and the geometry is
 * worth more than the exactness of its materials.
 */
final class MtlReader {

	/** The options of a map statement, with how many numbers follow each (-clamp on, -s 1 1 1...) */
	private static final Map<String, Integer> NUMERIC_OPTIONS = Map.of("-s", 3, "-o", 3, "-t", 3, "-mm", 2, "-bm", 1,
			"-boost", 1, "-texres", 1);
	private static final Set<String> WORD_OPTIONS = Set.of("-clamp", "-blendu", "-blendv", "-cc", "-imfchan", "-type");

	private MtlReader() {
	}

	/**
	 * @param file     the library
	 * @param warnings where to say what is left out
	 * @return its materials by name, in the order of the file; the images are absolute paths, resolved against the
	 *         folder of the library
	 * @throws IOException if the library cannot be read
	 */
	static Map<String, ObjMaterial> read(Path file, List<String> warnings) throws IOException {
		Map<String, ObjMaterial> materials = new LinkedHashMap<>();
		Path folder = file.toAbsolutePath().normalize().getParent();
		String fileName = file.getFileName().toString();
		ObjMaterial current = null;
		int lineNumber = 0;
		try (BufferedReader in = new BufferedReader(
				new InputStreamReader(Files.newInputStream(file), StandardCharsets.UTF_8))) {
			String line;
			while ((line = in.readLine()) != null) {
				lineNumber++;
				if (lineNumber == 1 && line.startsWith("\uFEFF")) line = line.substring(1);
				int hash = line.indexOf('#');
				if (hash >= 0) line = line.substring(0, hash);
				line = line.trim();
				if (line.isEmpty()) continue;
				int space = indexOfWhitespace(line);
				String key = (space < 0 ? line : line.substring(0, space)).toLowerCase(Locale.ROOT);
				String rest = space < 0 ? "" : line.substring(space).trim();
				String where = fileName + ": line " + lineNumber + ": ";
				switch (key) {
				case "newmtl":
					current = new ObjMaterial(rest);
					materials.put(rest, current);
					break;
				case "kd":
					if (current != null) current.diffuse = color(rest, where, warnings);
					break;
				case "ks":
					if (current != null) current.specular = color(rest, where, warnings);
					break;
				case "ke":
					if (current != null) current.emission = color(rest, where, warnings);
					break;
				case "ns":
					if (current != null) current.shininess = Math.max(0, number(rest, 0, where, warnings));
					break;
				case "d":
					if (current != null) current.alpha = number(rest, 1, where, warnings);
					break;
				case "tr":
					if (current != null) current.alpha = 1 - number(rest, 0, where, warnings);
					break;
				case "map_kd":
					if (current != null) current.diffuseMap = mapPath(rest, folder, where, warnings);
					break;
				default:
					// Ka, illum, map_Ks, map_Bump, ...: nothing the engine can use
					break;
				}
			}
		}
		return materials;
	}

	private static int indexOfWhitespace(String s) {
		for (int i = 0; i < s.length(); i++) {
			if (Character.isWhitespace(s.charAt(i))) return i;
		}
		return -1;
	}

	/** "r g b", or "r" alone for a gray; null (with a warning) for a value the engine cannot read (xyz, spectral...) */
	private static Color color(String text, String where, List<String> warnings) {
		String[] t = text.split("\\s+");
		try {
			if (text.isEmpty() || t.length > 3) throw new NumberFormatException(text); // "xyz x y z", "spectral file"...
			float r = clamp(Float.parseFloat(t[0]));
			float g = t.length > 1 ? clamp(Float.parseFloat(t[1])) : r;
			float b = t.length > 2 ? clamp(Float.parseFloat(t[2])) : g;
			return new Color(r, g, b);
		} catch (NumberFormatException e) {
			warnings.add(where + "the color '" + text + "' is not three numbers, ignored");
			return null;
		}
	}

	private static float number(String text, float otherwise, String where, List<String> warnings) {
		try {
			return Float.parseFloat(text.trim());
		} catch (NumberFormatException e) {
			warnings.add(where + "'" + text + "' is not a number, ignored");
			return otherwise;
		}
	}

	private static float clamp(float v) {
		return Math.max(0f, Math.min(1f, v));
	}

	/**
	 * The file of a map statement, after its options ({@code map_Kd -s 2 2 1 wood.png}): the rest of the line, which may
	 * hold spaces, with the separators of any system.
	 */
	private static Path mapPath(String text, Path folder, String where, List<String> warnings) {
		String[] t = text.split("\\s+");
		int i = 0;
		while (i < t.length && t[i].startsWith("-") && t[i].length() > 1 && !Character.isDigit(t[i].charAt(1))) {
			String option = t[i].toLowerCase(Locale.ROOT);
			i++;
			if (WORD_OPTIONS.contains(option)) {
				i++;
			} else if (NUMERIC_OPTIONS.containsKey(option)) {
				int max = NUMERIC_OPTIONS.get(option);
				for (int n = 0; n < max && i < t.length && isNumber(t[i]); n++) i++;
			}
		}
		List<String> name = new ArrayList<>();
		for (; i < t.length; i++) name.add(t[i]);
		if (name.isEmpty()) {
			warnings.add(where + "a map without a file name, ignored");
			return null;
		}
		try {
			return folder.resolve(String.join(" ", name).replace('\\', '/')).normalize();
		} catch (InvalidPathException e) {
			warnings.add(where + "'" + String.join(" ", name) + "' is not a valid file name, ignored");
			return null;
		}
	}

	private static boolean isNumber(String s) {
		try {
			Float.parseFloat(s);
			return true;
		} catch (NumberFormatException e) {
			return false;
		}
	}
}
