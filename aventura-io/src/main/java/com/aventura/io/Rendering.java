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

import com.aventura.context.RenderContext;

/**
 * A named rendering of a scene: a {@link RenderContext} with a name, so that a {@link Shot} can designate it. It is not
 * an object of its own in the engine (as the Lighting is): only a label on a RenderContext, so that a document can hold
 * several of them (a costly one and a cheap one).
 * <p>
 * The RenderContext is copied and frozen: the rendering cannot change behind the document. To change it, copy it
 * (new RenderContext(rendering.getContext())). A model file holds what the scene looks like (the type of rendering, the
 * shadows, the textures, the glows of the lights, the atmosphere...), not what depends on the machine (the number of
 * rendering threads) nor the debug aids (the landmarks, the normals, the light vectors, and their colors): read back,
 * these are the defaults of the engine.
 *
 * @since 3.6
 */
public final class Rendering {

	private final String name;
	private final RenderContext context;

	/**
	 * @param name    the name of the rendering, unique among the renderings of a document
	 * @param context the rendering options; copied and frozen
	 * @throws IllegalArgumentException if the name is null or blank, or the context is null
	 */
	public Rendering(String name, RenderContext context) {
		this.name = SceneCamera.checkName(name, "Rendering");
		if (context == null) throw new IllegalArgumentException("Rendering '" + name + "': the RenderContext cannot be null");
		this.context = new RenderContext(context).freeze();
	}

	/** @return the name of the rendering */
	public String getName() {
		return name;
	}

	/** @return the rendering options, frozen (copy it to change it) */
	public RenderContext getContext() {
		return context;
	}

	@Override
	public String toString() {
		return "Rendering '" + name + "'";
	}
}
