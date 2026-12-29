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
 * An Element alone is cut only if asked (cut() with a number of triangles per range): a big Element, a scan, a model
 * file with a million triangles, is then given to the threads as a succession of ranges of its triangles, each one a
 * batch (a range batch). The vertices of such an Element must be projected before its ranges are prepared (they
 * read the projected positions of vertices of other ranges): the RenderEngine does it first, by ranges of vertices
 * (rangedElements()). Without that cut, the largest Element of the World is the smallest work a thread can be given.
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
		/** The triangles of the Element prepared by this batch: from firstTriangle (inclusive) to endTriangle (exclusive), if isRange() */
		public final int firstTriangle, endTriangle;
		private final boolean range;

		private Batch(Element element, T inherited, boolean withSubElements) {
			this(element, inherited, withSubElements, false, 0, 0);
		}

		private Batch(Element element, T inherited, boolean withSubElements, boolean range, int firstTriangle, int endTriangle) {
			this.element = element;
			this.inherited = inherited;
			this.withSubElements = withSubElements;
			this.range = range;
			this.firstTriangle = firstTriangle;
			this.endTriangle = endTriangle;
		}

		/**
		 * @return true if this batch is a range of the triangles of its Element (an Element cut by cut(), alone, without its
		 *         sub-Elements) and not the whole Element; the vertices of the Element are then projected beforehand
		 */
		public boolean isRange() {
			return range;
		}

		/** @return true for the first range of an Element: the one that counts the Element in the statistics */
		public boolean isFirstRange() {
			return range && firstTriangle == 0;
		}
	}

	private final ArrayList<Batch<T>> batches = new ArrayList<Batch<T>>();
	// The Elements cut into ranges of triangles, in the order of the batches
	private final ArrayList<Element> rangedElements = new ArrayList<Element>();
	private int rangeTriangles = 0;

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
		cut(elements, inherited, threads, inheritance, 0);
	}

	/**
	 * Same as cut(), and an Element that stays alone with more than rangeTriangles triangles is cut into ranges of
	 * rangeTriangles triangles, one batch each (see isRange()), in the order of its triangles. The ranges of an Element
	 * are followed by the batches of its sub-Elements, so the order of the batches is still the one of a geometry stage
	 * in one thread.
	 *
	 * @param rangeTriangles the number of triangles of a range, or 0 (or less) to never cut an Element alone
	 */
	public void cut(List<Element> elements, T inherited, int threads, Inheritance<T> inheritance, int rangeTriangles) {
		batches.clear();
		rangedElements.clear();
		this.rangeTriangles = Math.max(0, rangeTriangles);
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
		int nbTriangles = e.getNbTriangles();
		if (rangeTriangles > 0 && nbTriangles > rangeTriangles) {
			rangedElements.add(e);
			for (int first = 0; first < nbTriangles; first += rangeTriangles) {
				batches.add(new Batch<T>(e, inherited, false, true, first, Math.min(nbTriangles, first + rangeTriangles)));
			}
		} else {
			batches.add(new Batch<T>(e, inherited, false));
		}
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

	/** @return the Elements cut into ranges of triangles by the last cut() (see Batch.isRange()), in the order of the batches */
	public List<Element> rangedElements() {
		return rangedElements;
	}

	/** Forgets the batches (and their Elements) */
	public void clear() {
		batches.clear();
		rangedElements.clear();
	}
}
