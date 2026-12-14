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

/**
 * The question asked to the application before a file is rewritten in another version of its format (see
 * {@link UpgradePolicy#ASK}). The library has no user interface: a Swing program shows a dialog, a command line tool
 * asks on the console, a test answers directly.
 * <p>
 * A functional interface (a single abstract method), so that a lambda can be given:
 * <pre>
 * options.upgradeConfirmation((file, from, to) -&gt; askTheUser(file, from, to));
 * </pre>
 * The message should say what changes. When {@code fileVersion} is older than {@code currentVersion}: the file will be
 * converted and older programs may no longer read it. When it is newer: the information this program does not know
 * will be lost.
 */
@FunctionalInterface
public interface UpgradeConfirmation {

	/**
	 * @param file           the file about to be rewritten
	 * @param fileVersion    the version of the format the file is in
	 * @param currentVersion the version the save would write
	 * @return true to rewrite the file in the current version, false to leave it untouched (the save then throws a
	 *         {@link ModelUpgradeRefusedException})
	 */
	boolean confirm(Path file, FormatVersion fileVersion, FormatVersion currentVersion);
}
