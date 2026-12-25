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

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Objects;

import javax.imageio.ImageIO;

import com.aventura.io.UpAxis;
import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.io.ModelWriter;
import com.aventura.io.SaveOptions;
import com.aventura.model.texture.Texture;

/**
 * Writes a World to a Wavefront OBJ file, and its materials to a {@code .mtl} library next to it.
 * <pre>
 * new ObjModelWriter().write(world, Path.of("chair.obj"), new SaveOptions());   // chair.obj and chair.mtl
 * </pre>
 * OBJ is a flat format, so what the Aventura format keeps in a tree is flattened:
 * <ul>
 * <li>each Element that has triangles becomes an object ({@code o}, named after it); its vertices are written where the
 * Element puts them in the World (its transformation and those of its parents are applied; a mirror reverses the order
 * of the corners, so that the faces keep their winding). An Element with no triangle, and so the tree itself, is not
 * written;</li>
 * <li>a vertex normal is written for each face corner: the normal of the vertex, or the normal of the face for the
 * triangles shaded flat;</li>
 * <li>a material is written for each combination of color, image, specular and emission: {@code Kd}, {@code Ks} and
 * {@code Ns} (those of the Element), {@code Ke}, {@code map_Kd}. The color a triangle has is the one of the triangle,
 * else the one of its Element or of the closest parent that has one, else the color of the World;</li>
 * <li>the images are referred to by a path relative to the model, as in the Aventura format. A texture that was read
 * with another direction or orientation than the default, one that was created texel by texel and one read from a jar
 * have no image file that says what they show: with {@link SaveOptions#writeComputedMaps(boolean)
 * writeComputedMaps(true)} they are written as PNG images in {@code name.maps/}; without it the World is refused for
 * the ones with no file, and the ones with another direction are written there anyway, since they could not be read
 * back as they are.</li>
 * </ul>
 * What OBJ cannot hold is not written: the lights, the cameras, the atmosphere, the colors of the World and of its
 * background, the emission, specular and reflection maps, the wrap modes of the textures, the sub-elements without
 * triangle. Written back by {@link ObjModelReader} the model looks the same from where it is seen (its geometry, normals,
 * colors and images), as a flat set of objects.
 * <p>
 * The compression options do not apply: an OBJ file is a text. The upgrade policy does not either, OBJ has no versions.
 * Writing to a stream is refused: the model needs its library file next to it.
 *
 * @since 3.7
 */
public class ObjModelWriter implements ModelWriter {

	private final UpAxis upAxis;

	/**
	 * A writer of files whose up direction is Y, the usual convention.
	 */
	public ObjModelWriter() {
		this(UpAxis.Y_UP);
	}

	/**
	 * @param upAxis the up direction of the files this writer writes
	 * @throws NullPointerException if it is null
	 */
	public ObjModelWriter(UpAxis upAxis) {
		this.upAxis = Objects.requireNonNull(upAxis, "The up axis cannot be null");
	}

	@Override
	public void write(ModelDocument document, Path file, SaveOptions options) throws IOException {
		Path target = file.toAbsolutePath().normalize();
		Path folder = target.getParent();
		if (!Files.isDirectory(folder)) {
			// Said plainly: otherwise the error would name the temporary file
			throw new NoSuchFileException(folder.toString(), null, "the folder of the model file does not exist");
		}
		String base = ObjFormat.baseName(target.getFileName().toString());

		// Everything that can be refused is refused here, before a file is touched
		ObjExporter exporter = new ObjExporter(upAxis, document.getWorld(), folder, base, options.isWriteComputedMaps());
		exporter.build(generator());

		// The images without file first: the library refers to them, and the library comes before the model
		writeMaps(exporter.exportedMaps(), folder);
		Files.writeString(folder.resolve(base + ObjFormat.MATERIAL_EXTENSION), exporter.mtl(), StandardCharsets.UTF_8);

		Path temporary = Files.createTempFile(folder, target.getFileName().toString(), ".tmp");
		try {
			Files.writeString(temporary, exporter.obj(), StandardCharsets.UTF_8);
			Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temporary); // only if the move did not happen
		}
	}

	/**
	 * Not supported: an OBJ model is two files (the model and its material library), a stream is one.
	 *
	 * @throws ModelIOException always
	 */
	@Override
	public void write(ModelDocument document, OutputStream out, Path folder) throws IOException {
		throw new ModelIOException("An OBJ model cannot be written to a stream: it needs its material library (.mtl) next to"
				+ " it; write it to a file");
	}

	private static void writeMaps(Map<Texture, String> maps, Path folder) throws IOException {
		for (Map.Entry<Texture, String> entry : maps.entrySet()) {
			Texture map = entry.getKey();
			Path png = folder.resolve(entry.getValue());
			Files.createDirectories(png.getParent());
			int width = map.getWidth(), height = map.getHeight();
			int[] rgb = new int[width * height];
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) rgb[y * width + x] = map.getColor(x, y).getRGB();
			}
			BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
			image.setRGB(0, 0, width, height, rgb, 0, width);
			if (!ImageIO.write(image, "png", png.toFile())) {
				throw new IOException("No PNG writer to write the texture '" + map.getName() + "' to " + png);
			}
		}
	}

	private static String generator() {
		String version = ObjModelWriter.class.getPackage().getImplementationVersion();
		return version == null ? "Aventura 3D" : "Aventura 3D " + version;
	}
}
