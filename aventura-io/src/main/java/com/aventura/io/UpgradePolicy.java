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

/**
 * What a save does when it would rewrite a file in another version of its format than the one the file is in: a file
 * read in an older version and saved over itself (an upgrade: older programs may no longer read it), or a file
 * written by a more recent program (the fields this program does not know would be lost).
 * <p>
 * Saving to another file is never concerned: it always writes the current version, like any "Save as".
 */
public enum UpgradePolicy {

	/**
	 * Asks the {@link UpgradeConfirmation} of the {@link SaveOptions}: rewrites if it answers true, refuses otherwise.
	 * Without a registered confirmation, refuses, so that a program that did not plan for this never rewrites a file by
	 * surprise. The default.
	 */
	ASK,

	/**
	 * Rewrites in the current version without asking (scripts, batch conversion).
	 */
	UPGRADE,

	/**
	 * Refuses: the save throws a {@link ModelUpgradeRefusedException} and the file is untouched.
	 */
	REFUSE
}
