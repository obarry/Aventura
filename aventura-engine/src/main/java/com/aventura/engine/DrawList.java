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

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.aventura.math.vector.Vector3;
import com.aventura.model.material.Material;
import com.aventura.model.world.triangle.Triangle;

/**
 * The list of the drawing commands of a frame, filled by the geometry stage of the RenderEngine and executed, in
 * the same order, by its rasterization stage. See docs/PERFORMANCE_AUDIT.md, D9. The shadow maps are generated the
 * same way (ShadowingLight), with DEPTH commands.
 *
 * A GPU works in the same two stages: the vertices are transformed and the triangles assembled, culled and
 * prepared first; the prepared triangles are rasterized and shaded afterwards. Separating them is what allows the
 * rasterization to be shared between several threads (each one drawing its own part of the screen), or the
 * triangles to be sorted before being drawn.
 *
 * Memory: a command holds references only (the Triangle, whose vertices already carry their projected positions,
 * the normals to interpolate, the Material), about 60 bytes, and only for the triangles that passed the culling.
 * The commands are reused from one frame to the next: clear() keeps them, next() recycles them, so after the first
 * frames the list allocates nothing.
 *
 * Not thread-safe: filled by the rendering thread. The rasterization stage reads it once it is complete.
 *
 * @author Olivier BARRY
 * @since November 2026
 */
public class DrawList {

	/** What a Command does */
	public enum Kind {
		/** Rasterize the triangle with lighting (ShadingConsumer): FLAT and INTERPOLATE */
		FILL_SHADED,
		/** Rasterize the triangle without lighting (UnlitConsumer): UNLIT and MONOCHROME */
		FILL_UNLIT,
		/** Draw the 3 edges of the triangle, without depth test (LINE) */
		EDGES,
		/** Draw the edges of the triangle, depth-tested (MONOCHROME, and UNLIT, FLAT, INTERPOLATE with lines) */
		EDGES_DEPTH_TESTED,
		/** Draw the normal vectors of the triangle (RenderContext.isDisplayNormals()) */
		NORMALS,
		/** Rasterize the triangle into a depth buffer only (DepthOnlyConsumer): the shadow maps (ShadowingLight) */
		DEPTH;

		/** @return true for the kinds that fill the face of the triangle (FILL_SHADED, FILL_UNLIT, DEPTH) */
		public boolean isFace() {
			return this == FILL_SHADED || this == FILL_UNLIT || this == DEPTH;
		}
	}

	/**
	 * One drawing command: a triangle and what to do with it. Prepared by the geometry stage, read by the
	 * rasterization stage. The fields that a kind does not use stay null.
	 */
	public static final class Command {
		Kind kind;
		Triangle triangle;
		/** Normals to interpolate (FILL_SHADED): the vertex normals, or 3 times the face normal */
		Vector3 normal1, normal2, normal3;
		/** Material of the triangle (FILL_SHADED, FILL_UNLIT) */
		Material material;
		/** True to interpolate the texture coordinates of the triangle (FILL_SHADED, FILL_UNLIT) */
		boolean textured;
		/** True to look up the shadow maps (FILL_SHADED) */
		boolean shadows;
		/** Color of the lines (EDGES, EDGES_DEPTH_TESTED) */
		Color lineColor;
		/** Which edges of the triangle to draw (EDGES_DEPTH_TESTED): bit k for the edge from vertex k+1 to the next, all by default */
		int edgeMask = 7;
		/** Depth of the triangle (its nearest corner), to sort the list (see sortByDepth()) */
		float depth;

		/** @return the triangle of this command */
		public Triangle getTriangle() {
			return triangle;
		}

		private void clear() {
			kind = null;
			triangle = null;
			normal1 = normal2 = normal3 = null;
			material = null;
			lineColor = null;
			edgeMask = 7;
		}
	}

	private final ArrayList<Command> commands = new ArrayList<Command>();
	private int size = 0;
	private int lineCommands = 0; // Commands that are not faces (edges, normals), see hasOnlyFaces()
	private int graphicsCommands = 0; // Commands drawn through the Graphics2D of the view (EDGES, NORMALS), see canRunInBands()

	/**
	 * @return a command to fill, appended at the end of the list (a recycled one when possible)
	 */
	public Command next(Kind kind, Triangle triangle) {
		if (size == commands.size()) {
			commands.add(new Command());
		}
		Command command = commands.get(size++);
		command.kind = kind;
		command.triangle = triangle;
		if (!kind.isFace()) lineCommands++;
		if (kind == Kind.EDGES || kind == Kind.NORMALS) graphicsCommands++;
		return command;
	}

	/**
	 * @return true if the list contains faces only (no edges, no normals): the faces can then be sorted from the nearest
	 *         to the farthest (RenderEngine.sortFrontToBack()); a line must stay after the face it is drawn over
	 */
	public boolean hasOnlyFaces() {
		return lineCommands == 0;
	}

	/**
	 * @return true if the list can be rasterized by several threads, by bands of the screen (see BandRasterizer): its
	 *         faces and its depth-tested edges (EDGES_DEPTH_TESTED) write their pixels one by one, each thread in its
	 *         own band. The EDGES (wireframe, LINE rendering type) and the NORMALS are drawn through the Graphics2D of
	 *         the GUIView, which is not thread-safe: a list with them is executed by the rendering thread alone.
	 * @since Dec 2026
	 */
	public boolean canRunInBands() {
		return graphicsCommands == 0;
	}

	/**
	 * Sorts the commands by increasing Command.depth, set beforehand (see RenderEngine.sortFrontToBack()). The sort
	 * is stable: commands of equal depth keep their order.
	 */
	public void sortByDepth() {
		sortByDepth(false);
	}

	/**
	 * Same as sortByDepth(), with the sorting itself shared between the processors if asked (Arrays.parallelSort()). The
	 * order is the same in both cases, and the one of a stable sort by Float.compare().
	 *
	 * It sorts primitive keys, not the Command objects: the depth as a sortable int in the high bits of a long, the index
	 * of the command in the low bits, which makes the order stable. Sorting a million commands with a Comparator
	 * (a pointer chased for each comparison) took 340 ms; sorting the keys takes about 90 ms, and less with several threads.
	 *
	 * @param parallel true to use all the processors for the sort
	 * @since Dec 2026
	 */
	public void sortByDepth(boolean parallel) {
		sortByDepth(null, parallel);
	}

	/**
	 * Same as sortByDepth(), with every step of it shared by the threads of a BandRasterizer: the keys, the sort, and the
	 * reordering of the commands. The order is the same.
	 *
	 * @param bands the threads, or null for the calling thread alone
	 * @since Dec 2026
	 */
	public void sortByDepth(BandRasterizer bands) {
		sortByDepth(bands, bands != null);
	}

	private void sortByDepth(BandRasterizer bands, boolean parallel) {
		int n = size;
		if (n < 2) return;
		if (sortKeys.length < n) sortKeys = new long[Math.max(n, sortKeys.length + sortKeys.length / 2)];
		if (sorted.length < n) sorted = new Command[Math.max(n, sorted.length + sorted.length / 2)];
		BandRasterizer.runChunks(bands, n, (chunk, from, end) -> {
			for (int i = from; i < end; i++) {
				// The bits of a float, changed so that the ints compare as Float.compare() compares the floats: the negative
				// floats (sign bit set) come in the reverse order of their bits, -0.0 before 0.0, and NaN last
				int bits = Float.floatToIntBits(commands.get(i).depth);
				bits ^= (bits >> 31) & 0x7fffffff;
				sortKeys[i] = ((long) bits << 32) | i;
			}
		});
		if (parallel) {
			Arrays.parallelSort(sortKeys, 0, n);
		} else {
			Arrays.sort(sortKeys, 0, n);
		}
		BandRasterizer.runChunks(bands, n, (chunk, from, end) -> {
			for (int i = from; i < end; i++) {
				sorted[i] = commands.get((int) sortKeys[i]); // The low 32 bits: the former index
			}
		});
		BandRasterizer.runChunks(bands, n, (chunk, from, end) -> {
			for (int i = from; i < end; i++) {
				commands.set(i, sorted[i]);
				sorted[i] = null; // Do not keep the commands of this frame alive twice
			}
		});
	}

	// The keys of sortByDepth() and the commands in their new order, kept from one frame to the next
	private long[] sortKeys = new long[0];
	private Command[] sorted = new Command[0];

	/** @return the number of commands in the list */
	public int size() {
		return size;
	}

	/** @return the command of index i, in the order they were added */
	public Command get(int i) {
		return commands.get(i);
	}

	/**
	 * Moves the commands of another list to the end of this one, in their order, and empties the other list (the
	 * geometry stage in several threads, see RenderEngine.prepareWorld()). The commands are not copied: the two lists
	 * exchange them, the other list getting the free commands of this one in return, to be recycled.
	 */
	public void moveFrom(DrawList other) {
		for (int i = 0; i < other.size; i++) {
			Command command = other.commands.get(i);
			if (size == commands.size()) {
				commands.add(command);
				other.commands.set(i, new Command());
			} else {
				other.commands.set(i, commands.set(size, command)); // The free command of this list goes to the other
			}
			size++;
		}
		lineCommands += other.lineCommands;
		graphicsCommands += other.graphicsCommands;
		other.size = 0;
		other.lineCommands = 0;
		other.graphicsCommands = 0;
	}

	/**
	 * Moves the commands of several lists to the end of this one, each list after the one before it, and empties them, with the
	 * threads of a BandRasterizer: the place of each list in this one is known from the sizes of those before it, so the lists
	 * are moved at the same time. The result is the same as moveFrom() of each list in turn, only faster for a million
	 * commands (the geometry stage in several threads, see RenderEngine.prepareWorld()).
	 *
	 * @param others the lists to move, the first one first
	 * @param count  the number of lists of others to move (others may be longer)
	 * @param bands  the threads, or null to move them in the calling thread
	 * @since Dec 2026
	 */
	public void moveFrom(List<DrawList> others, int count, BandRasterizer bands) {
		int[] offsets = new int[count + 1];
		offsets[0] = size;
		for (int i = 0; i < count; i++) {
			offsets[i + 1] = offsets[i] + others.get(i).size;
		}
		int total = offsets[count];
		while (commands.size() < total) {
			commands.add(new Command()); // Only while the list grows: the commands are kept from one frame to the next
		}
		if (bands == null || count < 2 || total - size < BandRasterizer.CHUNK) {
			for (int i = 0; i < count; i++) moveInto(others.get(i), offsets[i]);
		} else {
			bands.runEach(count, (worker, i) -> moveInto(others.get(i), offsets[i]));
		}
		for (int i = 0; i < count; i++) {
			DrawList other = others.get(i);
			lineCommands += other.lineCommands;
			graphicsCommands += other.graphicsCommands;
			other.size = 0;
			other.lineCommands = 0;
			other.graphicsCommands = 0;
		}
		size = total;
	}

	/** Exchanges the commands of other with the free commands of this list from index at on (this list holds enough of them) */
	private void moveInto(DrawList other, int at) {
		for (int i = 0; i < other.size; i++) {
			other.commands.set(i, commands.set(at + i, other.commands.get(i))); // The free command of this list goes to the other
		}
	}

	/**
	 * Empties the list. The commands are kept for the next frame, but their references are released, so that the
	 * list does not keep the objects of a former frame alive.
	 */
	public void clear() {
		for (int i = 0; i < size; i++) {
			commands.get(i).clear();
		}
		size = 0;
		lineCommands = 0;
		graphicsCommands = 0;
	}
}
