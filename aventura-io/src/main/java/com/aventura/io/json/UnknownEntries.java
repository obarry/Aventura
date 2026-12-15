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

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Finds the entries of a JSON tree that the DTOs (Data Transfer Objects) have no place for: the JSON library ignores
 * them silently, the reader reports them as warnings. They come from a file of a newer minor version of the format
 * (for example the "camera" of phase 3), or from a file edited by hand ("colour" instead of "color").
 * <p>
 * The walk follows the types of the DTOs by reflection: for a record, the names of its components (as the JSON
 * library maps them); for a {@code List<X>} or a {@code Map<String, X>}, the type X of its values, read from the
 * generic type of the component (Java keeps the type arguments of a field or a record component in the class file,
 * though not those of an object).
 */
final class UnknownEntries {

	/** Static methods only: no instance */
	private UnknownEntries() {
	}

	/**
	 * @param json    a JSON element
	 * @param type    the type of the DTO it is read into (a record, a List or Map of DTOs, an array, a String...)
	 * @param path    where the element is in the file, for the messages ("world.elements[0]")
	 * @param unknown the paths of the unknown entries found, added to
	 */
	static void find(JsonElement json, Type type, String path, List<String> unknown) {
		if (json == null || json.isJsonNull()) return;
		Class<?> raw = rawClass(type);
		if (raw.isRecord() && json.isJsonObject()) {
			Set<String> names = new HashSet<>();
			Map<String, Type> types = new java.util.HashMap<>();
			for (RecordComponent c : raw.getRecordComponents()) {
				names.add(c.getName());
				types.put(c.getName(), c.getGenericType());
			}
			for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject().entrySet()) {
				String child = path.isEmpty() ? entry.getKey() : path + "." + entry.getKey();
				if (names.contains(entry.getKey())) {
					find(entry.getValue(), types.get(entry.getKey()), child, unknown);
				} else {
					unknown.add(child);
				}
			}
		} else if (List.class.isAssignableFrom(raw) && json.isJsonArray()) {
			Type element = typeArgument(type, 0);
			JsonArray array = json.getAsJsonArray();
			for (int i = 0; i < array.size(); i++) {
				find(array.get(i), element, path + "[" + i + "]", unknown);
			}
		} else if (Map.class.isAssignableFrom(raw) && json.isJsonObject()) {
			Type value = typeArgument(type, 1);
			JsonObject object = json.getAsJsonObject();
			for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
				find(entry.getValue(), value, path + "." + entry.getKey(), unknown);
			}
		}
		// A string, a number, a boolean or an array of numbers: nothing inside to check
	}

	private static Class<?> rawClass(Type type) {
		if (type instanceof Class<?> c) return c;
		if (type instanceof ParameterizedType p) return (Class<?>) p.getRawType();
		return Object.class;
	}

	private static Type typeArgument(Type type, int i) {
		return type instanceof ParameterizedType p ? p.getActualTypeArguments()[i] : Object.class;
	}
}
