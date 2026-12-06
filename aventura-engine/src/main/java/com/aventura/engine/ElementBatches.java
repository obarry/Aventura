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

import java.util.ArrayList;
import java.util.List;

import com.aventura.model.world.Element;

/**
 * The tree of the Elements of a World, cut into batches for the geometry stage in several threads (performance audit
 * MT4 and MT5): the main pass (RenderEngine) and the shadow maps (ShadowingLight).
 *
 * A batch is a sub-tree small enough (at most a given number of triangles), or else an Element alone, followed by
 * the batches of its sub-Elements. The batches come in the order of a geometry stage in one thread (each Element
 * before its sub-Elements): prepared at the same time by the threads, each batch into its own DrawList, then the
 * lists appended in the order of the batches, they give the same DrawList as one thread. The geometry of an Element
 * writes only into the Element (the positions of its vertices, its triangles): two batches share nothing they write.
 *
 * An Element alone is not cut: the largest Element of the World is the smallest work a thread can be given.
 *
 * Each batch also carries what its first Element inherits from its parent Elements (a color, an emission...), of
 * type T, worked out on the way down the tree by an Inheritance.
 *
 * @param <T> what an Element inherits from its parent Elements (Void if nothing)
 * @author Olivier BARRY
 * @since Dec 2026
 */
public final class ElementBatches<T> {

	/** The smallest batch worth a task, in triangles */
	public static final int MIN_BATCH_TRIANGLES = 256;
	/** The number of batches aimed at for each thread, so that a thread finishing early can take another one */
	public static final int BATCHES_PER_THREAD = 4;

	/**
	 * What an Element passes down to its sub-Elements: what it inherits from its parents, overridden by what it sets.
	 */
	public interface Inheritance<T> {
		T inherit(T fromParents, Element e);
	}

	/** A batch: an Element, with all its sub-Elements or alone, and what it inherits from its parent Elements */
	public static final class Batch<T> {
		public final Element element;
		public final T inherited;
		public final boolean withSubElements;

		private Batch(Element element, T inherited, boolean withSubElements) {
			this.element = element;
			this.inherited = inherited;
			this.withSubElements = withSubElements;
		}
	}

	private final ArrayList<Batch<T>> batches = new ArrayList<Batch<T>>();

	/**
	 * Cuts the Elements into batches, replacing the former ones: the more threads, the smaller the batches, but never
	 * below MIN_BATCH_TRIANGLES.
	 *
	 * @param elements    the Elements of the World (the roots of the tree)
	 * @param inherited   what they inherit (from the World)
	 * @param threads     the number of threads
	 * @param inheritance what an Element passes down to its sub-Elements (may be null if T is Void)
	 */
	public void cut(List<Element> elements, T inherited, int threads, Inheritance<T> inheritance) {
		batches.clear();
		int total = 0;
		for (int i = 0; i < elements.size(); i++) {
			total += countTriangles(elements.get(i));
		}
		int batchSize = Math.max(MIN_BATCH_TRIANGLES, total / (threads * BATCHES_PER_THREAD));
		for (int i = 0; i < elements.size(); i++) {
			add(elements.get(i), inherited, batchSize, inheritance);
		}
	}

	/** Adds the sub-tree of e if it has at most batchSize triangles, else e alone followed by its sub-Elements */
	private void add(Element e, T inherited, int batchSize, Inheritance<T> inheritance) {
		if (countTriangles(e) <= batchSize) {
			batches.add(new Batch<T>(e, inherited, true));
			return;
		}
		batches.add(new Batch<T>(e, inherited, false));
		if (e.isLeaf()) return;
		T passedDown = inheritance != null ? inheritance.inherit(inherited, e) : null;
		for (int i = 0; i < e.getSubElements().size(); i++) {
			add(e.getSubElements().get(i), passedDown, batchSize, inheritance);
		}
	}

	/** @return the number of triangles of e and of its sub-Elements, at every level */
	static int countTriangles(Element e) {
		int nb = e.getNbTriangles();
		if (!e.isLeaf()) {
			for (int i = 0; i < e.getSubElements().size(); i++) {
				nb += countTriangles(e.getSubElements().get(i));
			}
		}
		return nb;
	}

	/** @return the number of batches */
	public int size() {
		return batches.size();
	}

	/** @return the batch of index i, in the order of a geometry stage in one thread */
	public Batch<T> get(int i) {
		return batches.get(i);
	}

	/** Forgets the batches (and their Elements) */
	public void clear() {
		batches.clear();
	}
}
