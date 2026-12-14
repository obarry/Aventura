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
 * A save that would have rewritten a file in another version of its format, and that was refused: by the
 * {@link UpgradePolicy#REFUSE} policy, by the {@link UpgradeConfirmation} of the application, or because the policy
 * was {@link UpgradePolicy#ASK} and no confirmation was registered. The file on disk is untouched.
 * <p>
 * The application can then offer to save a copy under another name, which is never an upgrade.
 */
public class ModelUpgradeRefusedException extends ModelIOException {

	private static final long serialVersionUID = 1L;

	private final transient Path file;
	private final FormatVersion fileVersion;
	private final FormatVersion currentVersion;

	/**
	 * @param file           the file that was not rewritten
	 * @param fileVersion    the version of the format the file is in
	 * @param currentVersion the version the save would have written
	 */
	public ModelUpgradeRefusedException(Path file, FormatVersion fileVersion, FormatVersion currentVersion) {
		super(file + " is in format " + fileVersion + ": rewriting it in format " + currentVersion
				+ " was refused, the file is unchanged");
		this.file = file;
		this.fileVersion = fileVersion;
		this.currentVersion = currentVersion;
	}

	/**
	 * @return the file that was not rewritten
	 */
	public Path getFile() {
		return file;
	}

	/**
	 * @return the version of the format the file is in
	 */
	public FormatVersion getFileVersion() {
		return fileVersion;
	}

	/**
	 * @return the version the save would have written
	 */
	public FormatVersion getCurrentVersion() {
		return currentVersion;
	}
}
