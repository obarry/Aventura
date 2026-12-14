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

import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Writes a JSON tree as a text a person can read, and still compact: an object or an array is written on one line when
 * it fits within the width, and spread over several lines, indented, otherwise.
 * <pre>
 * {
 *   "format": "AVENTURA3D",
 *   ...
 *       "vertices": [
 *         { "pos": [0.0, 0.0, 0.0], "normal": [0.0, 0.0, 1.0] },
 *         { "pos": [1.0, 0.0, 0.0], "normal": [0.0, 0.0, 1.0] },
 * </pre>
 * Why not the pretty printing of the JSON library? It puts every value on its own line: a vertex would take ten lines,
 * a matrix eighteen, and a model of a few thousand triangles would become a text of a hundred thousand lines. Here a
 * vertex, a triangle or a matrix stays on one line, and the structure (World, Elements, lists) is spread.
 * <p>
 * This is the classic rule of the pretty printers, kept simple: try the one-line form first, keep it if it fits.
 * The one-line form of a large object is built and dropped, which is fine for model files, whose deepest objects (the
 * vertices and triangles) are small.
 */
final class CompactJsonPrinter {

	/** The width a line should not exceed, indentation included, when it can be avoided */
	static final int WIDTH = 120;

	private static final String INDENT = "  ";

	/** Writes the strings and the numbers, with the escapes of JSON */
	private final Gson gson = new Gson();

	/**
	 * @param tree a JSON tree (objects, arrays, strings, numbers, booleans; no null)
	 * @return the text, ended by a new line
	 */
	String print(JsonElement tree) {
		StringBuilder out = new StringBuilder();
		print(tree, 0, out);
		return out.append('\n').toString();
	}

	private void print(JsonElement e, int depth, StringBuilder out) {
		String line = oneLine(e);
		if (depth * INDENT.length() + line.length() <= WIDTH || !(e.isJsonObject() || e.isJsonArray())) {
			out.append(line);
		} else if (e.isJsonObject()) {
			out.append("{\n");
			boolean first = true;
			for (Map.Entry<String, JsonElement> entry : e.getAsJsonObject().entrySet()) {
				if (!first) out.append(",\n");
				first = false;
				indent(depth + 1, out).append(gson.toJson(entry.getKey())).append(": ");
				print(entry.getValue(), depth + 1, out);
			}
			out.append('\n');
			indent(depth, out).append('}');
		} else {
			out.append("[\n");
			JsonArray array = e.getAsJsonArray();
			for (int i = 0; i < array.size(); i++) {
				if (i > 0) out.append(",\n");
				indent(depth + 1, out);
				print(array.get(i), depth + 1, out);
			}
			out.append('\n');
			indent(depth, out).append(']');
		}
	}

	/** @return the element on one line, with a space after the colons and the commas */
	private String oneLine(JsonElement e) {
		if (e.isJsonObject()) {
			JsonObject object = e.getAsJsonObject();
			if (object.size() == 0) return "{}";
			StringBuilder s = new StringBuilder("{ ");
			boolean first = true;
			for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
				if (!first) s.append(", ");
				first = false;
				s.append(gson.toJson(entry.getKey())).append(": ").append(oneLine(entry.getValue()));
			}
			return s.append(" }").toString();
		}
		if (e.isJsonArray()) {
			StringBuilder s = new StringBuilder("[");
			JsonArray array = e.getAsJsonArray();
			for (int i = 0; i < array.size(); i++) {
				if (i > 0) s.append(", ");
				s.append(oneLine(array.get(i)));
			}
			return s.append(']').toString();
		}
		// A string, a number or a boolean: as the JSON library writes it (a float with Float.toString(), exact)
		return gson.toJson(e);
	}

	private static StringBuilder indent(int depth, StringBuilder out) {
		for (int i = 0; i < depth; i++) out.append(INDENT);
		return out;
	}
}
