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
/**
 * Reading and writing 3D model files: a {@link com.aventura.model.world.World} saved to a file and loaded back.
 * <p>
 * The Aventura format ({@code .av3d}, JSON text) comes first, since it alone holds the whole tree of the
 * {@link com.aventura.model.world.Element}s with their local matrices, colors and textures; the Wavefront OBJ format
 * ({@code com.aventura.io.obj}) and the STL format ({@code com.aventura.io.stl}) come next, for the models of other
 * programs, and glTF 2.0 will follow, through the same reader and writer interfaces.
 * <p>
 * Since format 1.1 a file holds the scene around the World too, in a {@link com.aventura.io.ModelDocument}: the
 * lighting, the cameras ({@link com.aventura.io.SceneCamera}, with their {@link com.aventura.io.Lens}), the renderings
 * ({@link com.aventura.io.Rendering}) and the shots that combine them ({@link com.aventura.io.Shot}).
 * <p>
 * This package lives in its own module, {@code aventura-io}: it depends on the engine and on a JSON library, the
 * engine depends on neither. The design, the file format and the plan are in {@code docs/MODEL_FILE_IO.md}.
 */
package com.aventura.io;
