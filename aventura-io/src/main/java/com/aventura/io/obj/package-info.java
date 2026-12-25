/**
 * The Wavefront OBJ format: {@link com.aventura.io.obj.ObjModelReader} and {@link com.aventura.io.obj.ObjModelWriter}.
 * <p>
 * OBJ is the simplest format the models of the world come in: vertices, normals, texture coordinates and faces in a
 * text, the materials in a second file ({@code .mtl}). It has no hierarchy and no transformation, no light and no
 * camera, so it holds less than the Aventura format ({@code com.aventura.io.json}) and is the way to open the model
 * of someone else, or to give one to another program. The formats are registered in
 * {@link com.aventura.io.ModelFormats}: {@code ModelFiles.load(Path.of("chair.obj"))} reads it.
 * <p>
 * The up direction is the one thing the format does not say: Y for most programs, Z for the engine. See
 * {@link com.aventura.io.obj.ObjUpAxis}.
 */
package com.aventura.io.obj;
