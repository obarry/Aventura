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

/**
 * A shot of a scene: a {@link SceneCamera} and a {@link Rendering}, under a name. With the World and the lighting of
 * a document, a shot gives all a RenderEngine needs, but the size of the image, which the application chooses:
 * <pre>
 * Shot shot = document.getDefaultShot();
 * RenderEngine engine = new RenderEngine(document.getWorld(), document.getLighting(), shot.camera().toCamera(),
 *         shot.rendering().getContext(), shot.camera().getLens().toPerspectiveContext(800));
 * </pre>
 * The engine has no such object: the application puts a camera, a perspective and a rendering together as it likes.
 * A shot records one such choice, so that a file opened again shows the scene as it was saved.
 *
 * @param name      the name of the shot, unique among the shots of a document
 * @param camera    the camera
 * @param rendering the rendering
 * @since 3.6
 */
public record Shot(String name, SceneCamera camera, Rendering rendering) {

	/**
	 * @throws IllegalArgumentException if the name is null or blank, or the camera or the rendering is null
	 */
	public Shot {
		SceneCamera.checkName(name, "Shot");
		if (camera == null) throw new IllegalArgumentException("Shot '" + name + "': the camera cannot be null");
		if (rendering == null) throw new IllegalArgumentException("Shot '" + name + "': the rendering cannot be null");
	}
}
