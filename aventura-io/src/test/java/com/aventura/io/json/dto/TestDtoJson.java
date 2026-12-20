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
package com.aventura.io.json.dto;

import static org.junit.Assert.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import com.aventura.io.json.Av3dFormat;
import com.google.gson.Gson;

/**
 * Tests of the DTOs with the JSON library: the order of the entries, the optional fields left out, the exact floats,
 * and a file with fields this program does not know. Gson reads and writes records since its version 2.10.
 */
public class TestDtoJson {

	private final Gson gson = new Gson();

	/** A small file: one map, one Element with one triangle and one sub-Element */
	private static ModelFileDto smallFile() {
		Map<String, MapDto> maps = new LinkedHashMap<>();
		maps.put("m0", new MapDto("texture/marble.jpg", null, null, null, null, "REPEAT"));

		List<VertexDto> vertices = List.of(
				new VertexDto(new float[] { 0, 0, 0 }, new float[] { 0, 0, 1 }, null),
				new VertexDto(new float[] { 1, 0, 0 }, new float[] { 0, 0, 1 }, null),
				new VertexDto(new float[] { 0, 0.1f, 0 }, new float[] { 0, 0, 1 }, null));
		TextureDto texture = new TextureDto("m0", new float[][] { { 0, 0 }, { 1, 0 }, { 0, 1 } }, null);
		TriangleDto triangle = new TriangleDto(new int[] { 0, 1, 2 }, "#FF0000", true, null, texture, null, null);
		ElementDto window = new ElementDto("window2", null, null, null, "#FFE0A0", null, null, null, null, null, null,
				null);
		ElementDto building = new ElementDto("building1", true, "#B0B0B0", new SpecularDto("#FFFFFF", 20f), null, null,
				null, null, new float[] { 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 5, 0, 0, 0, 1 }, vertices, List.of(triangle),
				List.of(window));

		WorldDto world = new WorldDto("demo", null, "#000000", null, null, maps, List.of(building));
		return new ModelFileDto(Av3dFormat.SIGNATURE, Av3dFormat.VERSION.toString(), "Aventura 3D test", world, null, null, null, null, null);
	}

	@Test
	public void testHeadComesFirst() {
		String json = gson.toJson(smallFile());
		// The signature, then the version: a program recognizes the file from its first bytes
		assertTrue(json, json.startsWith("{\"format\":\"AVENTURA3D\",\"version\":\"" + Av3dFormat.VERSION + "\","));
	}

	@Test
	public void testOptionalFieldsLeftOut() {
		String json = gson.toJson(smallFile());
		// null components are not written: the file holds only what differs from the defaults
		assertFalse(json, json.contains("null"));
		assertFalse(json, json.contains("rectoVerso"));
		assertFalse(json, json.contains("backgroundGradient"));
		assertTrue(json, json.contains("\"faceNormal\":true"));
	}

	@Test
	public void testRoundTrip() {
		ModelFileDto read = gson.fromJson(gson.toJson(smallFile()), ModelFileDto.class);

		assertEquals(Av3dFormat.SIGNATURE, read.format());
		assertEquals(Av3dFormat.VERSION.toString(), read.version());
		assertEquals("Aventura 3D test", read.generator());
		assertEquals("demo", read.world().name());
		assertNull(read.world().color());
		assertEquals("REPEAT", read.world().maps().get("m0").wrap());

		ElementDto building = read.world().elements().get(0);
		assertEquals("building1", building.name());
		assertEquals(Boolean.TRUE, building.closed());
		assertEquals(20f, building.specular().exponent(), 0f);
		assertArrayEquals(new float[] { 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 5, 0, 0, 0, 1 }, building.matrix(), 0f);
		assertEquals(3, building.vertices().size());

		TriangleDto triangle = building.triangles().get(0);
		assertArrayEquals(new int[] { 0, 1, 2 }, triangle.v());
		assertEquals(Boolean.TRUE, triangle.faceNormal());
		assertNull(triangle.rectoVerso());
		assertEquals("m0", triangle.texture().ref());
		assertArrayEquals(new float[] { 0, 1 }, triangle.texture().uv()[2], 0f);

		ElementDto window = building.children().get(0);
		assertEquals("#FFE0A0", window.emissionColor());
		assertNull(window.vertices());
	}

	@Test
	public void testFloatsAreExact() {
		// A float is written with the precision of Float.toString(), which reads back to the very same float
		float[] values = { 0.1f, 1f / 3f, (float) Math.PI, 1e-7f, 123456.79f, -0.0f, Float.MIN_VALUE, Float.MAX_VALUE };
		VertexDto vertex = new VertexDto(values, null, null);
		VertexDto read = gson.fromJson(gson.toJson(vertex), VertexDto.class);
		for (int i = 0; i < values.length; i++) {
			assertEquals("value " + i, Float.floatToIntBits(values[i]), Float.floatToIntBits(read.pos()[i]));
		}
	}

	@Test
	public void testUnknownFieldsIgnored() {
		// A file of a newer minor version may hold entries this program does not know: they are ignored
		String json = "{\"format\":\"AVENTURA3D\",\"version\":\"1.1\",\"world\":"
				+ "{\"camera\":{\"fov\":60},\"elements\":[{\"name\":\"e\",\"shape\":{\"type\":\"Sphere\"}}]}}";
		ModelFileDto read = gson.fromJson(json, ModelFileDto.class);
		assertEquals("1.1", read.version());
		assertEquals("e", read.world().elements().get(0).name());
		assertNull(read.world().elements().get(0).vertices());
	}
}
