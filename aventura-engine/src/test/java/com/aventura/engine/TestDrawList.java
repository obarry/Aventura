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
import java.util.List;
import java.util.Random;

import org.junit.Test;

/**
 * The sort of the commands of a DrawList by depth (DrawList.sortByDepth()): on primitive keys, it must give the order
 * of a stable sort by Float.compare(), alone or with the help of all the processors, so that the images do not change.
 */
public class TestDrawList {

	private static final float[] SPECIAL = { 0f, -0f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.MIN_VALUE,
			-Float.MIN_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, 1f, -1f };

	/** A list of n commands with the given depths, and the commands in a list in their order of creation */
	private static DrawList create(float[] depths, List<DrawList.Command> created) {
		DrawList list = new DrawList();
		for (float depth : depths) {
			DrawList.Command command = list.next(DrawList.Kind.FILL_SHADED, null);
			command.depth = depth;
			created.add(command);
		}
		return list;
	}

	private static void checkSorted(String name, float[] depths, boolean parallel) {
		List<DrawList.Command> created = new ArrayList<>();
		DrawList list = create(depths, created);

		List<DrawList.Command> expected = new ArrayList<>(created);
		expected.sort((a, b) -> Float.compare(a.depth, b.depth)); // Stable, as the sort of the list always was

		list.sortByDepth(parallel);

		assertEquals(name, expected.size(), list.size());
		for (int i = 0; i < expected.size(); i++) {
			assertSame(name + ": command " + i + " (depth " + list.get(i).depth + ", expected " + expected.get(i).depth + ")", expected.get(i), list.get(i));
		}
	}

	@Test
	public void testSortByDepth_sameOrderAsAStableSort() {
		System.out.println("***** Test DrawList : sortByDepth() gives the order of a stable sort by Float.compare() *****");
		Random random = new Random(1229);
		for (boolean parallel : new boolean[] { false, true }) {
			for (int n : new int[] { 0, 1, 2, 3, 17, 1000, 20000, 100000 }) {
				float[] depths = new float[n];
				for (int i = 0; i < n; i++) {
					depths[i] = random.nextFloat() * 100f; // Distinct, mostly
				}
				checkSorted("random, n = " + n + ", parallel = " + parallel, depths, parallel);
			}
		}
	}

	@Test
	public void testSortByDepth_equalDepthsKeepTheirOrder() {
		System.out.println("***** Test DrawList : commands of equal depth keep their order *****");
		Random random = new Random(7);
		for (boolean parallel : new boolean[] { false, true }) {
			for (int n : new int[] { 50, 30000 }) {
				float[] depths = new float[n];
				for (int i = 0; i < n; i++) {
					depths[i] = random.nextInt(5); // Only 5 different depths: long runs of ties
				}
				checkSorted("ties, n = " + n + ", parallel = " + parallel, depths, parallel);
			}
		}
	}

	@Test
	public void testSortByDepth_negativeZeroInfiniteAndNaNDepths() {
		System.out.println("***** Test DrawList : negative depths, -0.0, infinities and NaN come where Float.compare() puts them *****");
		Random random = new Random(3);
		for (boolean parallel : new boolean[] { false, true }) {
			for (int n : new int[] { 40, 20000 }) {
				float[] depths = new float[n];
				for (int i = 0; i < n; i++) {
					depths[i] = i % 3 == 0 ? SPECIAL[random.nextInt(SPECIAL.length)] : (random.nextFloat() - 0.5f) * 20f;
				}
				checkSorted("special, n = " + n + ", parallel = " + parallel, depths, parallel);
			}
		}
	}

	@Test
	public void testSortByDepth_listStaysUsable() {
		System.out.println("***** Test DrawList : after a sort, the list can be cleared, filled and sorted again, with more commands *****");
		DrawList list = new DrawList();
		Random random = new Random(11);
		for (int round = 0; round < 3; round++) {
			int n = 100 + round * 5000;
			list.clear();
			List<DrawList.Command> created = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				DrawList.Command command = list.next(DrawList.Kind.FILL_SHADED, null);
				command.depth = random.nextFloat();
				created.add(command);
			}
			list.sortByDepth(round % 2 == 0);
			for (int i = 1; i < n; i++) {
				assertTrue("round " + round + ", command " + i, list.get(i - 1).depth <= list.get(i).depth);
			}
			assertEquals(n, list.size());
		}
	}
}
