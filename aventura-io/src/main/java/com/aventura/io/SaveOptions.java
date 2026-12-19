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
 * How a model is saved. The defaults are the safe choices: never rewrite a file in another version without asking,
 * no backup, no compression (the file stays a readable text).
 * <pre>
 * SaveOptions options = new SaveOptions()
 *         .upgradeConfirmation((file, from, to) -&gt; confirmDialog(file, from, to))
 *         .keepBackup(true);
 * </pre>
 * The setters return the options themselves, so that they can be chained (a "fluent" API). The options are mutable and
 * not shared between threads: make a new one per save when in doubt.
 */
public final class SaveOptions {

	private UpgradePolicy upgradePolicy = UpgradePolicy.ASK;
	private UpgradeConfirmation upgradeConfirmation;
	private boolean keepBackup;
	private boolean compress;
	private boolean writeComputedMaps;

	/**
	 * Options with the defaults: {@link UpgradePolicy#ASK} without confirmation (so a rewrite in another version is
	 * refused), no backup, no compression, no map written next to the model.
	 */
	public SaveOptions() {
	}

	/**
	 * @param policy what a save does when it would rewrite a file in another version of its format (default
	 *               {@link UpgradePolicy#ASK})
	 * @return these options
	 * @throws NullPointerException if the policy is null
	 */
	public SaveOptions upgradePolicy(UpgradePolicy policy) {
		if (policy == null) throw new NullPointerException("The upgrade policy cannot be null");
		this.upgradePolicy = policy;
		return this;
	}

	/**
	 * @param confirmation the question asked to the application under the {@link UpgradePolicy#ASK} policy; null for
	 *                     none (the default): the save is then refused
	 * @return these options
	 */
	public SaveOptions upgradeConfirmation(UpgradeConfirmation confirmation) {
		this.upgradeConfirmation = confirmation;
		return this;
	}

	/**
	 * @param keep true to copy the old file to {@code <name>.bak} before rewriting it in another version (default
	 *             false)
	 * @return these options
	 */
	public SaveOptions keepBackup(boolean keep) {
		this.keepBackup = keep;
		return this;
	}

	/**
	 * Compression is not part of the format: a compressed file holds the same text, wrapped in gzip, and every reader
	 * recognizes it by its first bytes. A file whose name ends in ".gz" is compressed whatever this option.
	 * @param compress true to write the file compressed with gzip (default false: a readable text)
	 * @return these options
	 */
	public SaveOptions compress(boolean compress) {
		this.compress = compress;
		return this;
	}

	/**
	 * A model file refers to its maps (textures, emission, specular and reflection maps) by the path of their image. A
	 * map that has no image file a model can refer to, because it was computed texel by texel by the program (the
	 * foliage of TempleRuins) or read from a jar or the network, cannot be saved: by default the save is refused,
	 * with a message that names it. With this option, each such map is written as a PNG image (lossless) in a folder
	 * next to the model file, named after it ({@code temple.av3d} gives {@code temple.maps/foliage.png}), and the model
	 * refers to it there, as to any image. The texels read back are the very same colors (the alpha of the texels,
	 * which the engine does not use, is not kept).
	 * @param write true to write the maps without image file next to the model (default false: refused)
	 * @return these options
	 */
	public SaveOptions writeComputedMaps(boolean write) {
		this.writeComputedMaps = write;
		return this;
	}

	/**
	 * @return what a save does when it would rewrite a file in another version of its format
	 */
	public UpgradePolicy getUpgradePolicy() {
		return upgradePolicy;
	}

	/**
	 * @return the question asked to the application under the {@link UpgradePolicy#ASK} policy, or null if none
	 */
	public UpgradeConfirmation getUpgradeConfirmation() {
		return upgradeConfirmation;
	}

	/**
	 * @return true if the old file is copied to {@code <name>.bak} before being rewritten in another version
	 */
	public boolean isKeepBackup() {
		return keepBackup;
	}

	/**
	 * @return true if the file is written compressed with gzip (a name ending in ".gz" is compressed anyway)
	 */
	public boolean isCompress() {
		return compress;
	}

	/**
	 * @return true if the maps without image file are written as PNG images next to the model file
	 */
	public boolean isWriteComputedMaps() {
		return writeComputedMaps;
	}
}
