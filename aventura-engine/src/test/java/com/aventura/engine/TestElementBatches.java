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
package com.aventura.engine;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

import com.aventura.model.world.Element;
import com.aventura.model.world.triangle.Triangle;

/**
 * Tests of ElementBatches: the tree of the Elements cut into batches for the geometry stage in several threads. The
 * batches must cover every Element once, in the order of a geometry stage in one thread, each with what it inherits
 * from its parents.
 */
public class TestElementBatches {

	/** An Element of n triangles (the batches only count them) */
	private static Element element(String name, int n) {
		Element e = new Element(name);
		Triangle t = new Triangle();
		for (int i = 0; i < n; i++) e.addTriangle(t);
		return e;
	}

	/** @return the name given to the Element, without the number it adds */
	private static String name(Element e) {
		return e.getName().replaceAll("[0-9]+$", "");
	}

	/** The names of the Elements in the order of a geometry stage in one thread: each Element before its sub-Elements */
	private static void preOrder(Element e, List<String> names) {
		names.add(e.getName());
		if (!e.isLeaf()) {
			for (Element sub : e.getSubElements()) preOrder(sub, names);
		}
	}

	/** The names of the Elements of the batches, in their order, as a geometry stage of each batch would prepare them */
	private static List<String> batchOrder(ElementBatches<?> batches) {
		List<String> names = new ArrayList<String>();
		for (int i = 0; i < batches.size(); i++) {
			ElementBatches.Batch<?> batch = batches.get(i);
			if (batch.withSubElements) preOrder(batch.element, names);
			else names.add(batch.element.getName());
		}
		return names;
	}

	/**
	 * A tree: root (0 triangles) with a big Element (3000, with two sub-Elements of 400 and 50), then three small ones
	 * (100 each), then a medium one (600, alone).
	 */
	private static List<Element> tree() {
		Element root = element("root", 0);
		Element big = element("big", 3000);
		big.addElement(element("big.a", 400));
		big.addElement(element("big.b", 50));
		root.addElement(big);
		for (int i = 0; i < 3; i++) root.addElement(element("small" + i, 100));
		Element medium = element("medium", 600);
		return new ArrayList<Element>(Arrays.asList(root, medium));
	}

	@Test
	public void testSameOrderAsOneThread() {
		System.out.println("***** Test ElementBatches : every Element once, in the order of the geometry stage in one thread *****");
		List<Element> elements = tree();
		List<String> expected = new ArrayList<String>();
		for (Element e : elements) preOrder(e, expected);
		for (int threads : new int[] { 1, 2, 4, 20 }) {
			ElementBatches<Void> batches = new ElementBatches<Void>();
			batches.cut(elements, null, threads, null);
			assertEquals(threads + " threads", expected, batchOrder(batches));
		}
	}

	@Test
	public void testBatchSize() {
		System.out.println("***** Test ElementBatches : the more threads, the smaller the batches, never below MIN_BATCH_TRIANGLES *****");
		List<Element> elements = tree(); // 4,550 triangles
		ElementBatches<Void> batches = new ElementBatches<Void>();
		batches.cut(elements, null, 1, null);
		assertEquals("One thread: 4 batches aimed at, of at most 1,137 triangles: root and big alone, the 6 others whole", 8, batches.size());
		assertFalse("root alone", batches.get(0).withSubElements);
		assertTrue("big", batches.get(1).element.getName().startsWith("big"));
		assertFalse("big alone (3,000 triangles)", batches.get(1).withSubElements);
		assertTrue("big.a whole", batches.get(2).withSubElements);
		batches.cut(elements, null, 20, null);
		for (int i = 0; i < batches.size(); i++) {
			ElementBatches.Batch<Void> batch = batches.get(i);
			if (batch.withSubElements) {
				assertTrue(batch.element.getName() + ": a whole sub-tree has at most MIN_BATCH_TRIANGLES triangles",
						ElementBatches.countTriangles(batch.element) <= ElementBatches.MIN_BATCH_TRIANGLES);
			}
		}
		batches.clear();
		assertEquals(0, batches.size());
	}

	@Test
	public void testInheritance() {
		System.out.println("***** Test ElementBatches : each batch carries what it inherits from its parents *****");
		List<Element> elements = tree();
		ElementBatches<String> batches = new ElementBatches<String>();
		// What an Element passes down: the path of its parents (the names without the number an Element adds to them)
		batches.cut(elements, "world", 20, (fromParents, e) -> fromParents + "/" + name(e));
		for (int i = 0; i < batches.size(); i++) {
			ElementBatches.Batch<String> batch = batches.get(i);
			String name = name(batch.element);
			String expected = name.equals("root") || name.equals("medium") ? "world"
					: name.startsWith("big.") ? "world/root/big" : "world/root";
			assertEquals(name, expected, batch.inherited);
		}
	}
}
