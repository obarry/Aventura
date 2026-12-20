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

import java.util.List;

/**
 * The whole file: its head (signature, version, generator), then the World and the scene around it (format 1.1: its
 * lighting, its cameras, its renderings, its shots and the default one). The root of the DTOs (Data Transfer
 * Objects) of the format: the JSON library reads a file into a ModelFileDto, and writes a ModelFileDto as a file.
 * <pre>
 * { "format": "AVENTURA3D", "version": "1.0", "generator": "Aventura 3D 3.5.0", "world": { ... } }
 * </pre>
 *
 * @param format    the signature of the format, always "AVENTURA3D": the first entry, so that a program recognizes the
 *                  file from its first bytes
 * @param version   the version of the format, "major.minor": the second entry
 * @param generator the program that wrote the file, informational only; optional
 * @param world     the World
 * @param lighting    the lighting of the scene, not part of the World in the engine; optional (format 1.1)
 * @param cameras     the cameras of the scene; optional (format 1.1)
 * @param renderings  the renderings of the scene; optional (format 1.1)
 * @param shots       the shots, each a camera and a rendering by their names; optional (format 1.1)
 * @param defaultShot the name of the shot an application shows when it opens the file; optional (format 1.1)
 */
public record ModelFileDto(String format, String version, String generator, WorldDto world, LightingDto lighting,
		List<CameraDto> cameras, List<RenderingDto> renderings, List<ShotDto> shots, String defaultShot) {
}
