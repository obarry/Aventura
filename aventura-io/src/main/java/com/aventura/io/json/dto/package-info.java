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
 * The DTOs of the Aventura format. A DTO, a <b>Data Transfer Object</b>, is an object that only carries data across a
 * boundary (here between the {@code .av3d} file and the engine), with no behavior of its own.
 * <p>
 * One small record per object of the JSON file, which the JSON library fills on read and turns into text on write.
 * The DTOs hold the file as it is written, with indices, identifiers and colors as text; a mapper converts them to and
 * from the classes of the engine:
 * <pre>
 *   .av3d file (JSON text)  &lt;-- Gson --&gt;  DTOs (these records)  &lt;-- mapper --&gt;  World, Element, Triangle...
 * </pre>
 * The mapper of the writer is {@code ModelToDto}; the one of the reader is its reverse. The principle, what it buys
 * and what it costs: docs/MODEL_FILE_IO.md, section 5, "DTOs (Data Transfer Objects)".
 * <p>
 * Why DTOs, rather than let the JSON library write the engine classes directly? Their fields are not the file: an Element holds
 * derived data (the accumulated matrix, the projected vertices), references shared between objects (a Vertex used by
 * several triangles, a Texture by several elements), and its fields change with the engine. The DTOs keep the file
 * independent of the engine: the engine knows nothing of JSON, and the format changes only when the DTOs do.
 * <p>
 * Conventions of the records:
 * <ul>
 * <li>An optional field has an object type ({@code Boolean}, {@code Float}, {@code String}...): null means "absent,
 *     the default value", and the JSON library omits null fields on write, so that a file holds only what differs
 *     from the defaults.</li>
 * <li>A color is a text {@code "#RRGGBB"}, or {@code "#RRGGBBAA"} when it is not opaque.</li>
 * <li>A map (texture, emission map, specular map, reflection map) is referred to by its identifier in the table of
 *     the maps of the World ({@link com.aventura.io.json.dto.WorldDto#maps()}).</li>
 * <li>The order of the components is the order of the entries in the file.</li>
 * </ul>
 * Arrays in records: a record compares its components with {@code equals()}, which for an array is the identity, not
 * the content. Two DTOs with equal arrays are therefore not equal: the tests compare the arrays themselves.
 */
package com.aventura.io.json.dto;
