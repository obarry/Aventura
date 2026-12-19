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

import static org.junit.Assert.*;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.zip.GZIPInputStream;

import javax.imageio.ImageIO;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.aventura.io.FormatVersion;
import com.aventura.io.ModelDocument;
import com.aventura.io.ModelIOException;
import com.aventura.io.ModelUpgradeRefusedException;
import com.aventura.io.SaveOptions;
import com.aventura.io.UpgradePolicy;
import com.aventura.io.json.dto.ElementDto;
import com.aventura.io.json.dto.MapDto;
import com.aventura.io.json.dto.ModelFileDto;
import com.aventura.io.json.dto.TriangleDto;
import com.aventura.math.transform.Transformation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.texture.SurfaceMap;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;
import com.google.gson.Gson;

/**
 * Tests of JsonModelWriter: what it writes (read back as DTOs), what it refuses, and how it writes a file (atomic,
 * compressed, upgrade policy).
 */
public class TestJsonModelWriter {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	private final JsonModelWriter writer = new JsonModelWriter();
	private final Gson gson = new Gson();

	/** A square of two triangles that share two vertices, with normals, under a translated parent */
	private static World square() {
		World world = new World("square");
		Element parent = new Element("parent");
		parent.setTransformation(new Transformation(new Translation(new Vector3(0, 0, 5))));
		Element square = new Element("square", true);
		square.setColor(Color.RED);
		Vertex a = square.createVertex(new Vector4(0, 0, 0, 1));
		Vertex b = square.createVertex(new Vector4(1, 0, 0, 1));
		Vertex c = square.createVertex(new Vector4(1, 1, 0, 1));
		Vertex d = square.createVertex(new Vector4(0, 1, 0, 1));
		for (Vertex v : List.of(a, b, c, d)) v.setNormal(new Vector3(0, 0, 1));
		Triangle t1 = new Triangle(a, b, c);
		t1.setTriangleNormal(true);
		Triangle t2 = new Triangle(a, c, d);
		t2.setRectoVerso(true);
		square.addTriangle(t1);
		square.addTriangle(t2);
		parent.addElement(square);
		world.addElement(parent);
		return world;
	}

	private ModelFileDto writeAndRead(World world, Path folder) throws IOException {
		return gson.fromJson(writer.text(world, folder), ModelFileDto.class);
	}

	/** A small image file, and a Texture read from it */
	private Texture texture(String relativePath) throws IOException {
		File file = new File(temp.getRoot(), relativePath);
		file.getParentFile().mkdirs();
		BufferedImage image = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
		image.setRGB(1, 2, 0x336699);
		ImageIO.write(image, "png", file);
		return new Texture(file.getPath());
	}

	@Test
	public void testTreeAndGeometry() throws IOException {
		ModelFileDto file = writeAndRead(square(), temp.getRoot().toPath());
		assertEquals("AVENTURA3D", file.format());
		assertEquals(Av3dFormat.VERSION.toString(), file.version());
		assertTrue(file.generator().startsWith("Aventura 3D"));
		assertEquals("square", file.world().name());
		assertNull(file.world().color()); // white, the default
		assertNull(file.world().maps());

		ElementDto parent = file.world().elements().get(0);
		assertTrue(parent.name().startsWith("parent"));
		// The local matrix of the parent: a translation of 5 along Z, row by row
		assertArrayEquals(new float[] { 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 5, 0, 0, 0, 1 }, parent.matrix(), 0f);
		assertNull(parent.vertices());

		ElementDto square = parent.children().get(0);
		assertNull(square.matrix()); // the identity, the default
		assertEquals(Boolean.TRUE, square.closed());
		assertEquals("#FF0000", square.color());
		// Four vertices, written once each though the two triangles share two of them
		assertEquals(4, square.vertices().size());
		assertArrayEquals(new float[] { 1, 1, 0 }, square.vertices().get(2).pos(), 0f);
		assertArrayEquals(new float[] { 0, 0, 1 }, square.vertices().get(2).normal(), 0f);

		TriangleDto t1 = square.triangles().get(0), t2 = square.triangles().get(1);
		assertArrayEquals(new int[] { 0, 1, 2 }, t1.v());
		assertArrayEquals(new int[] { 0, 2, 3 }, t2.v());
		assertEquals(Boolean.TRUE, t1.faceNormal());
		assertNull(t1.rectoVerso());
		assertNull(t2.faceNormal());
		assertEquals(Boolean.TRUE, t2.rectoVerso());
	}

	@Test
	public void testVertexOutsideTheListOfItsElement() throws IOException {
		// A triangle built with vertices that were never added to its Element: they are written all the same
		World world = new World();
		Element e = new Element("loose");
		e.addTriangle(new Triangle(new Vertex(0, 0, 0), new Vertex(1, 0, 0), new Vertex(0, 1, 0)));
		world.addElement(e);
		ElementDto dto = writeAndRead(world, null).world().elements().get(0);
		assertEquals(3, dto.vertices().size());
		assertArrayEquals(new int[] { 0, 1, 2 }, dto.triangles().get(0).v());
	}

	@Test
	public void testMapsWrittenOnceWithRelativePaths() throws IOException {
		Texture marble = texture("texture/marble.png");
		marble.setWrapMode(SurfaceMap.WrapMode.REPEAT);
		Texture studio = texture("texture/studio.png");

		World world = square();
		Element square = world.getElement(0).getSubElements().get(0);
		for (Triangle t : square.getTriangles()) {
			t.setTexture(marble, new Vector4(0, 0, 0, 1), new Vector4(1, 0, 0, 1), new Vector4(1, 1, 0, 1));
		}
		square.setSpecularMap(marble); // the same map again
		square.setReflectionMap(studio, 0.56f, 2.5f);
		square.setSpecularColor(Color.WHITE);
		square.setSpecularExp(20);
		square.setEmissionColor(new Color(255, 224, 160));

		// The model is written in a folder next to the one of the textures
		Path models = temp.newFolder("models").toPath();
		ModelFileDto file = writeAndRead(world, models);

		assertEquals(List.of("m0", "m1"), List.copyOf(file.world().maps().keySet()));
		MapDto m0 = file.world().maps().get("m0");
		assertEquals("../texture/marble.png", m0.path());
		assertEquals("REPEAT", m0.wrap());
		assertNull(m0.name()); // the file name, the default
		assertNull(m0.direction());
		assertEquals("../texture/studio.png", file.world().maps().get("m1").path());
		assertNull(file.world().maps().get("m1").wrap()); // CLAMP, the default

		ElementDto dto = file.world().elements().get(0).children().get(0);
		assertEquals("m0", dto.triangles().get(0).texture().ref());
		assertEquals("m0", dto.triangles().get(1).texture().ref());
		assertArrayEquals(new float[] { 1, 1 }, dto.triangles().get(0).texture().uv()[2], 0f);
		assertNull(dto.triangles().get(0).texture().orientation());
		assertEquals("m0", dto.specularMap());
		assertEquals("m1", dto.reflection().map());
		assertEquals(0.56f, dto.reflection().reflectivity(), 0f);
		assertEquals(2.5f, dto.reflection().blur(), 0f);
		assertEquals("#FFFFFF", dto.specular().color());
		assertEquals(20f, dto.specular().exponent(), 0f);
		assertEquals("#FFE0A0", dto.emissionColor());
	}

	@Test
	public void testMapWithoutImageFileRefused() throws IOException {
		World world = square();
		Element square = world.getElement(0).getSubElements().get(0);
		square.setEmissionMap(new Texture(8, 8)); // created texel by texel
		try {
			writer.text(world, temp.getRoot().toPath());
			fail("A map without image file cannot be saved");
		} catch (ModelIOException expected) {
			// The message names the Element, from the root
			assertTrue(expected.getMessage(), expected.getMessage().contains("'" + square.getName() + "'"));
			assertTrue(expected.getMessage(), expected.getMessage().contains("emission map"));
		}
	}

	@Test
	public void testNotANumberRefused() throws IOException {
		World world = new World();
		Element e = new Element("nan");
		e.createVertex(new Vector4(Float.NaN, 0, 0, 1));
		world.addElement(e);
		try {
			writer.text(world, null);
			fail("JSON has no NaN");
		} catch (ModelIOException expected) {
			// refused before anything is written
		}
	}

	@Test
	public void testWriteToFile() throws IOException {
		Path file = temp.getRoot().toPath().resolve("square.av3d");
		writer.write(square(), file, new SaveOptions());
		String text = Files.readString(file);
		assertTrue(text.startsWith("{\n  \"format\": \"AVENTURA3D\",\n  \"version\": \"" + Av3dFormat.VERSION + "\","));
		// One vertex per line
		assertTrue(text, text.contains("{ \"pos\": [1.0, 1.0, 0.0], \"normal\": [0.0, 0.0, 1.0] }"));
		// No temporary file left
		try (var files = Files.list(temp.getRoot().toPath())) {
			assertEquals(List.of(file), files.toList());
		}
	}

	@Test
	public void testCompressed() throws IOException {
		Path folder = temp.getRoot().toPath();
		Path plain = folder.resolve("plain.av3d"), packed = folder.resolve("packed.av3d"),
				byName = folder.resolve("byname.av3d.gz");
		World world = square();
		writer.write(world, plain, new SaveOptions());
		writer.write(world, packed, new SaveOptions().compress(true));
		writer.write(world, byName, new SaveOptions());

		for (Path p : List.of(packed, byName)) {
			byte[] bytes = Files.readAllBytes(p);
			// The signature of gzip: the reader recognizes it whatever the name
			assertEquals((byte) 0x1F, bytes[0]);
			assertEquals((byte) 0x8B, bytes[1]);
			try (InputStream in = new GZIPInputStream(Files.newInputStream(p))) {
				assertEquals(Files.readString(plain), new String(in.readAllBytes(), StandardCharsets.UTF_8));
			}
		}
	}

	@Test
	public void testWriteToStream() throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		writer.write(square(), out, null);
		assertEquals(writer.text(square(), null).replaceAll("(parent|square)[0-9]+", "$1"),
				out.toString(StandardCharsets.UTF_8).replaceAll("(parent|square)[0-9]+", "$1"));
	}

	@Test
	public void testFolderMissing() throws IOException {
		Path file = temp.getRoot().toPath().resolve("missing/square.av3d");
		try {
			writer.write(square(), file, new SaveOptions());
			fail("the folder does not exist");
		} catch (java.nio.file.NoSuchFileException expected) {
			// The message names the folder, not a temporary file
			assertEquals(file.getParent().toString(), expected.getFile());
		}
	}

	// --- Maps without image file, written next to the model (SaveOptions.writeComputedMaps()) ---

	/** A small texture computed texel by texel, every texel of another color */
	private static Texture computed(String name, int seed) {
		Texture t = new Texture(5, 3);
		for (int y = 0; y < 3; y++) {
			for (int x = 0; x < 5; x++) t.setColor(x, y, new Color((x * 50 + seed) % 256, (y * 80 + seed) % 256, seed));
		}
		return t.setName(name);
	}

	/** A Texture read from a jar, which a model cannot refer to by a path */
	private Texture fromJar() throws IOException {
		Path jar = temp.getRoot().toPath().resolve("textures.jar");
		BufferedImage image = new BufferedImage(4, 2, BufferedImage.TYPE_INT_RGB);
		image.setRGB(3, 1, 0x123456);
		try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
			out.putNextEntry(new JarEntry("texture/marble.png"));
			ImageIO.write(image, "png", out);
			out.closeEntry();
		}
		return new Texture(new java.net.URL("jar:" + jar.toUri() + "!/texture/marble.png"));
	}

	private static void assertSameTexels(Texture expected, Texture actual) {
		assertEquals(expected.getWidth(), actual.getWidth());
		assertEquals(expected.getHeight(), actual.getHeight());
		for (int y = 0; y < expected.getHeight(); y++) {
			for (int x = 0; x < expected.getWidth(); x++) {
				assertEquals("texel " + x + ", " + y, expected.getColor(x, y), actual.getColor(x, y));
			}
		}
	}

	@Test
	public void testMapsFolderName() {
		assertEquals("temple.maps", JsonModelWriter.mapsFolderName(Path.of("models", "temple.av3d")));
		assertEquals("temple.maps", JsonModelWriter.mapsFolderName(Path.of("temple.AV3D.gz")));
		assertEquals("scene.v2.maps", JsonModelWriter.mapsFolderName(Path.of("scene.v2.json")));
	}

	@Test
	public void testComputedMapsWrittenNextToTheModel() throws IOException {
		World world = square();
		Element square = world.getElement(0).getSubElements().get(0);
		Texture foliage = computed("foliage (computed)", 7);
		Texture other = computed("foliage (computed)", 99); // the same name: another file
		Texture marble = fromJar();
		marble.setWrapMode(SurfaceMap.WrapMode.REPEAT);
		square.setEmissionMap(foliage);
		square.setSpecularMap(other);
		square.getTriangle(0).setTexture(marble, new Vector4(0, 0, 0, 1), new Vector4(1, 0, 0, 1), new Vector4(1, 1, 0, 1));

		// Refused by default, with a message that names the option
		Path file = temp.getRoot().toPath().resolve("square.av3d");
		try {
			writer.write(world, file, new SaveOptions());
			fail("refused without the option");
		} catch (ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("writeComputedMaps"));
			assertFalse(Files.exists(file));
		}

		writer.write(world, file, new SaveOptions().writeComputedMaps(true));
		ModelFileDto dto = gson.fromJson(Files.readString(file), ModelFileDto.class);
		// In the order the writer meets them: the texture of the triangle, then the maps of the element
		Map<String, MapDto> maps = dto.world().maps();
		assertEquals("square.maps/marble.png", maps.get("m0").path());
		assertEquals("REPEAT", maps.get("m0").wrap());
		assertEquals("square.maps/foliage_computed.png", maps.get("m1").path());
		assertEquals("foliage (computed)", maps.get("m1").name()); // the name of the map, not of its file
		assertEquals("square.maps/foliage_computed-2.png", maps.get("m2").path());
		assertTrue(Files.exists(temp.getRoot().toPath().resolve("square.maps/foliage_computed.png")));

		// Read back: the same texels, the same names
		Element read = new JsonModelReader().read(file).getWorld().getElement(0).getSubElements().get(0);
		assertSameTexels(foliage, read.getEmissionMap());
		assertEquals("foliage (computed)", read.getEmissionMap().getName());
		assertSameTexels(other, read.getSpecularMap());
		assertSameTexels(marble, read.getTriangle(0).getTexture());
		assertEquals(SurfaceMap.WrapMode.REPEAT, read.getTriangle(0).getTexture().getWrapMode());
	}

	@Test
	public void testComputedMapsNotWrittenToAStream() throws IOException {
		World world = square();
		world.getElement(0).getSubElements().get(0).setEmissionMap(computed("glow", 1));
		try {
			writer.write(world, new ByteArrayOutputStream(), temp.getRoot().toPath());
			fail("a stream has no file next to which the maps could be written");
		} catch (ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains("texel by texel"));
		}
	}

	// --- Upgrade policy: a document read in format 0.9, saved over its own file ---

	private Path oldFile() throws IOException {
		Path file = temp.getRoot().toPath().resolve("old.av3d");
		Files.writeString(file, "old content");
		return file;
	}

	private static ModelDocument readIn09(Path file) {
		return new ModelDocument(square(), file, new FormatVersion(0, 9), "an old program", List.of());
	}

	@Test
	public void testUpgradeRefusedByDefault() throws IOException {
		Path file = oldFile();
		try {
			writer.write(readIn09(file), file, new SaveOptions());
			fail("ASK without confirmation refuses");
		} catch (ModelUpgradeRefusedException expected) {
			assertEquals(new FormatVersion(0, 9), expected.getFileVersion());
			assertEquals(Av3dFormat.VERSION, expected.getCurrentVersion());
		}
		assertEquals("old content", Files.readString(file));
	}

	@Test
	public void testUpgradeAsked() throws IOException {
		Path file = oldFile();
		FormatVersion[] asked = new FormatVersion[2];
		try {
			writer.write(readIn09(file), file, new SaveOptions().upgradeConfirmation((f, from, to) -> {
				asked[0] = from;
				asked[1] = to;
				return false;
			}));
			fail("refused by the confirmation");
		} catch (ModelUpgradeRefusedException expected) {
			assertEquals("old content", Files.readString(file));
		}
		assertEquals(new FormatVersion(0, 9), asked[0]);
		assertEquals(Av3dFormat.VERSION, asked[1]);

		writer.write(readIn09(file), file,
				new SaveOptions().upgradeConfirmation((f, from, to) -> true).keepBackup(true));
		assertTrue(Files.readString(file).startsWith("{"));
		assertEquals("old content", Files.readString(file.resolveSibling("old.av3d.bak")));
	}

	@Test
	public void testUpgradePolicies() throws IOException {
		Path file = oldFile();
		try {
			writer.write(readIn09(file), file,
					new SaveOptions().upgradePolicy(UpgradePolicy.REFUSE).upgradeConfirmation((f, from, to) -> true));
			fail("REFUSE refuses, whatever the confirmation");
		} catch (ModelUpgradeRefusedException expected) {
			assertEquals("old content", Files.readString(file));
		}
		writer.write(readIn09(file), file, new SaveOptions().upgradePolicy(UpgradePolicy.UPGRADE));
		assertTrue(Files.readString(file).startsWith("{"));
		assertFalse(Files.exists(file.resolveSibling("old.av3d.bak")));
	}

	@Test
	public void testSaveAsIsNoUpgrade() throws IOException {
		Path file = oldFile();
		Path copy = file.resolveSibling("copy.av3d");
		writer.write(readIn09(file), copy, new SaveOptions().upgradePolicy(UpgradePolicy.REFUSE));
		assertTrue(Files.readString(copy).startsWith("{"));
		assertEquals("old content", Files.readString(file));
	}

	@Test
	public void testSameVersionIsNoUpgrade() throws IOException {
		Path file = oldFile();
		ModelDocument current = new ModelDocument(square(), file, Av3dFormat.VERSION, null, List.of());
		writer.write(current, file, new SaveOptions().upgradePolicy(UpgradePolicy.REFUSE));
		assertTrue(Files.readString(file).startsWith("{"));
	}
}
