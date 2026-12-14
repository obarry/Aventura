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

import org.junit.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Tests of CompactJsonPrinter: what fits stays on one line, the rest is spread and indented, and the text reads back
 * to the same tree.
 */
public class TestCompactJsonPrinter {

	private final CompactJsonPrinter printer = new CompactJsonPrinter();

	@Test
	public void testSmallObjectOnOneLine() {
		JsonElement tree = JsonParser.parseString("{\"pos\":[0.0,1.5,-2.0],\"normal\":[0.0,0.0,1.0]}");
		assertEquals("{ \"pos\": [0.0, 1.5, -2.0], \"normal\": [0.0, 0.0, 1.0] }\n", printer.print(tree));
	}

	@Test
	public void testLargeObjectSpread() {
		JsonObject root = new JsonObject();
		root.addProperty("format", "AVENTURA3D");
		JsonArray vertices = new JsonArray();
		for (int i = 0; i < 20; i++) {
			vertices.add(JsonParser.parseString("{\"pos\":[" + i + ".0,0.0,0.0]}"));
		}
		root.add("vertices", vertices);
		String text = printer.print(root);
		String[] lines = text.split("\n");

		assertEquals("{", lines[0]);
		assertEquals("  \"format\": \"AVENTURA3D\",", lines[1]);
		assertEquals("  \"vertices\": [", lines[2]);
		assertEquals("    { \"pos\": [0.0, 0.0, 0.0] },", lines[3]); // one vertex per line, indented
		assertEquals("}", lines[lines.length - 1]);
		for (String line : lines) {
			assertTrue(line, line.length() <= CompactJsonPrinter.WIDTH);
		}
		// The same tree, read back
		assertEquals(root, JsonParser.parseString(text));
	}

	@Test
	public void testEscapes() {
		JsonObject o = new JsonObject();
		o.addProperty("name", "a \"quoted\" \\ name\n");
		assertEquals(o, JsonParser.parseString(printer.print(o)));
	}

	@Test
	public void testEmptyObjectAndArray() {
		assertEquals("{ \"a\": {}, \"b\": [] }\n", printer.print(JsonParser.parseString("{\"a\":{},\"b\":[]}")));
	}
}
