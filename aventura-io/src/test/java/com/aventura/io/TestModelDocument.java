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

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import com.aventura.model.world.World;

/**
 * Tests of ModelDocument: a new document has no source, a document read from a file keeps what is known of it.
 */
public class TestModelDocument {

	@Test
	public void testNewDocument() {
		World world = new World();
		ModelDocument document = ModelDocument.newDocument(world);
		assertSame(world, document.getWorld());
		assertFalse(document.isRead());
		assertNull(document.getSourceFile());
		assertNull(document.getSourceVersion());
		assertNull(document.getGenerator());
		assertTrue(document.getWarnings().isEmpty());
	}

	@Test
	public void testReadDocument() {
		World world = new World();
		Path file = Path.of("models", "temple.av3d");
		List<String> warnings = new ArrayList<>(List.of("unknown field 'camera' ignored"));
		ModelDocument document = new ModelDocument(world, file, new FormatVersion(1, 0), "Aventura 3D 3.5.0", warnings);
		assertTrue(document.isRead());
		assertEquals(file, document.getSourceFile());
		assertEquals(new FormatVersion(1, 0), document.getSourceVersion());
		assertEquals("Aventura 3D 3.5.0", document.getGenerator());
		assertEquals(List.of("unknown field 'camera' ignored"), document.getWarnings());

		// The warnings were copied: changing the list given does not change the document
		warnings.add("another one");
		assertEquals(1, document.getWarnings().size());
	}

	@Test(expected = UnsupportedOperationException.class)
	public void testWarningsCannotBeChanged() {
		ModelDocument document = new ModelDocument(new World(), null, new FormatVersion(1, 0), null, List.of());
		document.getWarnings().add("no");
	}

	@Test(expected = NullPointerException.class)
	public void testWorldRequired() {
		ModelDocument.newDocument(null);
	}

	@Test(expected = NullPointerException.class)
	public void testVersionRequiredForAReadDocument() {
		new ModelDocument(new World(), null, null, null, List.of());
	}
}
