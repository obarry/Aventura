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

import java.io.Serializable;

/**
 * The version of a file format, {@code major.minor}, as written in a model file ({@code "version": "1.0"}).
 * <ul>
 * <li>A new <b>minor</b> version only adds optional fields: a reader of the same major reads the file and ignores
 *     what it does not know.</li>
 * <li>A new <b>major</b> version changes the meaning of a field or removes one: a reader refuses a file whose major
 *     is higher than its own.</li>
 * </ul>
 * See docs/MODEL_FILE_IO.md, "Versioning policy".
 * <p>
 * A record: the compiler writes the constructor, the accessors {@code major()} and {@code minor()}, {@code equals()}
 * and {@code hashCode()} from the two components. Two versions with the same numbers are equal, whatever object
 * holds them: a version is a value, not an identity.
 *
 * @param major the major version: changes when an existing field changes meaning or disappears
 * @param minor the minor version: changes when optional fields are added
 */
public record FormatVersion(int major, int minor) implements Comparable<FormatVersion>, Serializable {

	/**
	 * Checks the two numbers when a version is created: the compact constructor of a record runs before the fields are
	 * assigned.
	 * @throws IllegalArgumentException if a number is negative
	 */
	public FormatVersion {
		if (major < 0 || minor < 0) {
			throw new IllegalArgumentException("Negative format version: " + major + "." + minor);
		}
	}

	/**
	 * Reads a version as written in a file.
	 * @param text two non negative integers separated by a dot, for example "1.0" or "2.13" (no spaces, no third
	 *             number)
	 * @return the version
	 * @throws IllegalArgumentException if the text is not a version of this form
	 */
	public static FormatVersion parse(String text) {
		if (text == null || !text.matches("\\d+\\.\\d+")) {
			throw new IllegalArgumentException("Not a format version (major.minor expected): " + text);
		}
		int dot = text.indexOf('.');
		try {
			return new FormatVersion(Integer.parseInt(text.substring(0, dot)), Integer.parseInt(text.substring(dot + 1)));
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("Not a format version (number too large): " + text, e);
		}
	}

	/**
	 * Orders the versions by major, then by minor: 1.9 is older than 1.10, which is older than 2.0.
	 */
	@Override
	public int compareTo(FormatVersion other) {
		return major != other.major ? Integer.compare(major, other.major) : Integer.compare(minor, other.minor);
	}

	/**
	 * @param other another version
	 * @return true if this version is more recent than the other one
	 */
	public boolean isNewerThan(FormatVersion other) {
		return compareTo(other) > 0;
	}

	/**
	 * @param other another version
	 * @return true if this version is older than the other one
	 */
	public boolean isOlderThan(FormatVersion other) {
		return compareTo(other) < 0;
	}

	/**
	 * @return the version as written in a file, for example "1.0"
	 */
	@Override
	public String toString() {
		return major + "." + minor;
	}
}
