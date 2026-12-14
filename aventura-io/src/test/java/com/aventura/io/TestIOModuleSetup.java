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

import org.junit.Test;

import com.aventura.model.world.Element;
import com.aventura.model.world.World;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

/**
 * The first test of the module: it only proves that the module is wired, that is that the engine and the JSON
 * library are both on its classpath, before any reader or writer is written.
 */
public class TestIOModuleSetup {

	@Test
	public void testEngineIsOnTheClasspath() {
		World world = new World();
		Element element = new Element("box");
		world.addElement(element);
		assertEquals(1, world.getElements().size());
		assertSame(element, world.getElements().get(0));
	}

	@Test
	public void testJsonLibraryIsOnTheClasspath() {
		// The head of an .av3d file: the signature and the format version (docs/MODEL_FILE_IO.md section 4)
		JsonObject head = new JsonObject();
		head.addProperty("format", "AVENTURA3D");
		head.addProperty("version", "1.0");

		Gson gson = new Gson();
		String text = gson.toJson(head);
		JsonObject read = gson.fromJson(text, JsonObject.class);

		assertEquals("AVENTURA3D", read.get("format").getAsString());
		assertEquals("1.0", read.get("version").getAsString());
	}
}
