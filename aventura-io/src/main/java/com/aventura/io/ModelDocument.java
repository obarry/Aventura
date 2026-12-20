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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.aventura.model.light.Lighting;
import com.aventura.model.world.World;

/**
 * A World, the scene around it, and what is known of the file it came from: the result of a read, and what a save
 * writes. The scene is what the engine keeps out of the World (format 1.1): the lighting (null when the document has
 * none), the {@link SceneCamera cameras}, the {@link Rendering renderings}, the {@link Shot shots} that combine them,
 * and the default shot, the one an application shows when it opens the file.
 * <p>
 * A document is made with a {@link Builder} ({@link #builder(World)}), or with {@link #newDocument(World)} for a World
 * alone:
 * <pre>
 * SceneCamera orbit = SceneCamera.zUp("orbit", eye, poi, Lens.of(perspectiveContext.getPerspective()));
 * Shot overview = new Shot("overview", orbit, new Rendering("quality", renderContext));
 * ModelDocument document = ModelDocument.builder(world).lighting(lighting).defaultShot(overview).build();
 * </pre>
 * <p>
 * A read does not return a bare World because the saves that follow need to know where it came from: saving a
 * document over its own source file in another version of the format is an upgrade, which is never silent (see
 * {@link UpgradePolicy}). A World that was never read from a file is a new document, without source.
 * <p>
 * Immutable: the World and the lighting themselves can be changed (they are the scene), the cameras, renderings and
 * shots (immutable themselves) and the facts about the file cannot.
 */
public final class ModelDocument {

	private final World world;
	private final Lighting lighting;
	private final List<SceneCamera> cameras;
	private final List<Rendering> renderings;
	private final List<Shot> shots;
	private final Shot defaultShot;
	private final Path sourceFile;
	private final FormatVersion sourceVersion;
	private final String generator;
	private final List<String> warnings;

	/**
	 * A document read from a file.
	 * @param world         the World read
	 * @param sourceFile    the file it was read from, or null if it was read from a stream
	 * @param sourceVersion the version of the format the file is in
	 * @param generator     the program that wrote the file, as it says (informational only), or null if it does not
	 *                      say
	 * @param warnings      what the reader noticed without refusing the file (fields of a newer minor version that
	 *                      were ignored...); copied
	 * @throws NullPointerException if the World, the version or the list of warnings is null
	 */
	public ModelDocument(World world, Path sourceFile, FormatVersion sourceVersion, String generator,
			List<String> warnings) {
		this(builder(world).source(sourceFile, sourceVersion, generator, warnings));
	}

	private ModelDocument(Builder b) {
		this.world = b.world;
		this.lighting = b.lighting;
		this.cameras = List.copyOf(b.cameras.values());
		this.renderings = List.copyOf(b.renderings.values());
		this.shots = List.copyOf(b.shots.values());
		this.defaultShot = b.defaultShot;
		this.sourceFile = b.sourceFile;
		this.sourceVersion = b.sourceVersion;
		this.generator = b.generator;
		this.warnings = List.copyOf(b.warnings);
	}

	/**
	 * @param world a World built by the program, never read from a file
	 * @return a new document for it, without source: saving it is never an upgrade
	 * @throws NullPointerException if the World is null
	 */
	public static ModelDocument newDocument(World world) {
		return builder(world).build();
	}

	/**
	 * @param world    a World built by the program, never read from a file
	 * @param lighting its lighting, or null
	 * @return a new document for them, without source: saving it is never an upgrade
	 * @throws NullPointerException if the World is null
	 * @since 3.6
	 */
	public static ModelDocument newDocument(World world, Lighting lighting) {
		return builder(world).lighting(lighting).build();
	}

	/**
	 * @param world the World of the document
	 * @return a builder of a document for this World, without source until {@link Builder#source} says otherwise
	 * @throws NullPointerException if the World is null
	 * @since 3.6
	 */
	public static Builder builder(World world) {
		return new Builder(world);
	}

	/**
	 * @return a builder that starts from this document: its World, its scene and its source (to save a document read
	 *         from a file with another scene, an upgrade of its source file still asked first)
	 * @since 3.6
	 */
	public Builder toBuilder() {
		Builder b = builder(world).lighting(lighting);
		cameras.forEach(b::camera);
		renderings.forEach(b::rendering);
		shots.forEach(b::shot);
		if (defaultShot != null) b.defaultShot(defaultShot);
		if (sourceVersion != null) b.source(sourceFile, sourceVersion, generator, warnings);
		return b;
	}

	/**
	 * @return the World
	 */
	public World getWorld() {
		return world;
	}

	/**
	 * @return the lighting of the scene, or null if the document has none (a file of format 1.0, or a file written
	 *         without lighting)
	 * @since 3.6
	 */
	public Lighting getLighting() {
		return lighting;
	}

	/**
	 * @return the cameras, in the order they were added (an unmodifiable list, empty if none)
	 * @since 3.6
	 */
	public List<SceneCamera> getCameras() {
		return cameras;
	}

	/**
	 * @return the renderings, in the order they were added (an unmodifiable list, empty if none)
	 * @since 3.6
	 */
	public List<Rendering> getRenderings() {
		return renderings;
	}

	/**
	 * @return the shots, in the order they were added (an unmodifiable list, empty if none)
	 * @since 3.6
	 */
	public List<Shot> getShots() {
		return shots;
	}

	/**
	 * @param name the name of a shot
	 * @return the shot of this name, or null if there is none
	 * @since 3.6
	 */
	public Shot getShot(String name) {
		for (Shot shot : shots) {
			if (shot.name().equals(name)) return shot;
		}
		return null;
	}

	/**
	 * @return the shot an application shows when it opens the document and has no reason to choose another; null if
	 *         the document has none (it may still have shots, or cameras without shots)
	 * @since 3.6
	 */
	public Shot getDefaultShot() {
		return defaultShot;
	}

	/**
	 * @return true if this document was read from a file or a stream, false for a new document
	 */
	public boolean isRead() {
		return sourceVersion != null;
	}

	/**
	 * @return the file this document was read from, or null for a new document or one read from a stream
	 */
	public Path getSourceFile() {
		return sourceFile;
	}

	/**
	 * @return the version of the format the source file is in, or null for a new document
	 */
	public FormatVersion getSourceVersion() {
		return sourceVersion;
	}

	/**
	 * @return the program that wrote the source file, as it says, or null if unknown (informational only, never used to
	 *         decide how to read)
	 */
	public String getGenerator() {
		return generator;
	}

	/**
	 * @return what the reader noticed without refusing the file; empty if nothing (an unmodifiable list)
	 */
	public List<String> getWarnings() {
		return warnings;
	}

	/**
	 * The builder of a {@link ModelDocument}. The names are unique in each list (cameras, renderings, shots): the same
	 * object may be added again (nothing changes), another one of the same name is refused. A shot brings its camera and
	 * its rendering with it, and the default shot is a shot of the document.
	 *
	 * @since 3.6
	 */
	public static final class Builder {

		private final World world;
		private Lighting lighting;
		private final Map<String, SceneCamera> cameras = new LinkedHashMap<>();
		private final Map<String, Rendering> renderings = new LinkedHashMap<>();
		private final Map<String, Shot> shots = new LinkedHashMap<>();
		private Shot defaultShot;
		private Path sourceFile;
		private FormatVersion sourceVersion;
		private String generator;
		private List<String> warnings = List.of();

		private Builder(World world) {
			if (world == null) throw new NullPointerException("The World of a document cannot be null");
			this.world = world;
		}

		/**
		 * @param lighting the lighting of the scene, or null for none
		 * @return this builder
		 */
		public Builder lighting(Lighting lighting) {
			this.lighting = lighting;
			return this;
		}

		/**
		 * @param camera a camera of the scene
		 * @return this builder
		 * @throws IllegalArgumentException if the document has another camera of the same name
		 */
		public Builder camera(SceneCamera camera) {
			add(cameras, camera.getName(), camera, "camera");
			return this;
		}

		/**
		 * @param rendering a rendering of the scene
		 * @return this builder
		 * @throws IllegalArgumentException if the document has another rendering of the same name
		 */
		public Builder rendering(Rendering rendering) {
			add(renderings, rendering.getName(), rendering, "rendering");
			return this;
		}

		/**
		 * @param shot a shot of the scene; its camera and its rendering are added with it
		 * @return this builder
		 * @throws IllegalArgumentException if the document has another shot, camera or rendering of the same name
		 */
		public Builder shot(Shot shot) {
			camera(shot.camera());
			rendering(shot.rendering());
			add(shots, shot.name(), shot, "shot");
			return this;
		}

		/**
		 * @param shot the default shot, added if it is not a shot of the document yet; null for none
		 * @return this builder
		 * @throws IllegalArgumentException if the document has another shot, camera or rendering of the same name
		 */
		public Builder defaultShot(Shot shot) {
			if (shot != null) shot(shot);
			this.defaultShot = shot;
			return this;
		}

		/**
		 * The file the document was read from: for the readers, and for an application that saves a document read
		 * with another scene (see {@link ModelDocument#toBuilder()}).
		 * @param file     the file it was read from, or null if it was read from a stream
		 * @param version  the version of the format the file is in
		 * @param generator the program that wrote the file, as it says, or null
		 * @param warnings what the reader noticed without refusing the file; copied
		 * @return this builder
		 * @throws NullPointerException if the version or the list of warnings is null
		 */
		public Builder source(Path file, FormatVersion version, String generator, List<String> warnings) {
			if (version == null) throw new NullPointerException("A document read from a file has a format version");
			this.sourceFile = file;
			this.sourceVersion = version;
			this.generator = generator;
			this.warnings = List.copyOf(warnings);
			return this;
		}

		/** @return the document */
		public ModelDocument build() {
			return new ModelDocument(this);
		}

		private static <T> void add(Map<String, T> map, String name, T value, String what) {
			if (value == null) throw new IllegalArgumentException("A " + what + " cannot be null");
			T existing = map.get(name);
			if (existing != null && existing != value) {
				throw new IllegalArgumentException("The document already has another " + what + " named '" + name + "'");
			}
			map.put(name, value);
		}
	}
}
