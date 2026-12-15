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

import static org.junit.Assert.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.aventura.math.vector.Vector4;
import com.aventura.model.world.Element;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;

/**
 * Tests of the facade ModelFiles and of the registry ModelFormats.
 */
public class TestModelFiles {

	@Rule
	public TemporaryFolder temp = new TemporaryFolder();

	private static World triangle() {
		World world = new World("facade");
		Element e = new Element("triangle");
		e.addTriangle(new Triangle(e.createVertex(new Vector4(0, 0, 0, 1)), e.createVertex(new Vector4(1, 0, 0, 1)),
				e.createVertex(new Vector4(0, 1, 0, 1))));
		world.addElement(e);
		return world;
	}

	@Test
	public void testFormatByExtension() throws IOException {
		assertSame(ModelFormats.AVENTURA_3D, ModelFormats.forFile(Path.of("a.av3d")));
		assertSame(ModelFormats.AVENTURA_3D, ModelFormats.forFile(Path.of("dir", "A.AV3D")));
		assertSame(ModelFormats.AVENTURA_3D, ModelFormats.forFile(Path.of("a.av3d.gz")));
		assertTrue(ModelFormats.extensions().containsAll(List.of(".av3d", ".av3d.gz")));
		try {
			ModelFormats.forFile(Path.of("model.obj"));
			fail("no OBJ format yet");
		} catch (ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().contains(".av3d"));
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void testExtensionTakenOnce() {
		ModelFormats.register(new ModelFormats.ModelFormat("Another", List.of(".av3d"), null, null));
	}

	@Test
	public void testSaveAndLoad() throws IOException {
		Path file = temp.getRoot().toPath().resolve("facade.av3d");
		ModelFiles.save(triangle(), file);
		ModelDocument document = ModelFiles.load(file);
		assertEquals("facade", document.getWorld().getName());
		assertEquals(1, document.getWorld().getElement(0).getNbTriangles());

		// Saved again over its own file, in the same version: no question asked
		ModelFiles.save(document, file, new SaveOptions().upgradePolicy(UpgradePolicy.REFUSE));

		// Compressed by its name
		Path packed = temp.getRoot().toPath().resolve("facade.av3d.gz");
		ModelFiles.save(document.getWorld(), packed, new SaveOptions());
		assertEquals((byte) 0x1F, Files.readAllBytes(packed)[0]);
		assertEquals("facade", ModelFiles.load(packed).getWorld().getName());
	}

	@Test
	public void testUnknownFormat() throws IOException {
		try {
			ModelFiles.save(triangle(), temp.getRoot().toPath().resolve("facade.txt"));
			fail("unknown extension");
		} catch (ModelIOException expected) {
			assertTrue(expected.getMessage(), expected.getMessage().startsWith("facade.txt"));
		}
	}
}
