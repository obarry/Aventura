# Aventura — Reading and Writing 3D Model Files

Analysis and implementation plan for saving a scene to a file and loading it back.
Status: **proposal, nothing implemented yet**. Tracked in [BACKLOG.md §9](BACKLOG.md#9-reading-and-writing-3d-model-files).
Written in November 2026 against the code of the `Refactoring` branch (Maven layout, `GenerativeElement`,
atmosphere and visible lights already in place).

## Contents

1. [Goals and non-goals](#1-goals-and-non-goals)
2. [What the model looks like today](#2-what-the-model-looks-like-today)
3. [Scope and phases](#3-scope-and-phases)
4. [The Aventura JSON format](#4-the-aventura-json-format)
5. [Architecture of the I/O module](#5-architecture-of-the-io-module)
6. [Maven structure: a separate build target](#6-maven-structure-a-separate-build-target)
7. [Changes required in the engine](#7-changes-required-in-the-engine)
8. [Step-by-step plan](#8-step-by-step-plan)
9. [Testing strategy](#9-testing-strategy)
10. [Errors and validation](#10-errors-and-validation)
11. [Open questions and decisions](#11-open-questions-and-decisions)

---

## 1. Goals and non-goals

**Goals**

- Save a `World` (a tree of `Element`s with their transformations, colors and textures) to a file, and load
  it back with no loss: the reloaded scene renders exactly like the original.
- Use an Aventura-specific JSON format first, because it can describe the whole element tree and the
  model matrices, which flat formats such as OBJ cannot.
- Keep the **rendering engine free of any third-party library** (see `CLAUDE.md`: "no third-party runtime
  dependency"). The file support, and the JSON library it needs, live in a **separate Maven module** that is
  built and released on its own (see [section 6](#6-maven-structure-a-separate-build-target)).

**Non-goals (for the first iterations)**

- Saving what depends on the **machine** or the **screen** rather than on the scene: the number of rendering
  threads (`RenderContext.setRenderThreads()`), the optimizations of the execution
  (`ShadowingLight.setStaticShadowCasters()`), the size of the image in pixels, the pixels per unit and the resize
  mode of a `PerspectiveContext`. These are the choices of the application, which knows its machine and its window.
  (Decided December 2026, for phase 3: the cameras with their lens, and named rendering settings, **are** saved; see
  [section 11](#11-open-questions-and-decisions).)
- Importing arbitrary third-party scenes (FBX, ...). OBJ and glTF 2.0 are the possible later additions, see
  [section 3](#3-scope-and-phases).
- Streaming or very large models: the file is read and written as a whole.

---

## 2. What the model looks like today

The following facts were checked in the source before writing this plan, because they drive the design.

| Fact | Consequence for the file format |
|---|---|
| A scene is one `World`: a list of root `Element`s, a background color, a world color, an optional `Atmosphere`. | The natural root of the file. |
| An `Element` has a name (the constructor appends a unique id to it), `isClosed`, an element color, a specular color and exponent, a **local** model matrix (`transform`), sub-elements, vertices and triangles. | All of these are written; the name is restored exactly with `setName()`. |
| `Element.getTransformation()` returns `full`, the **accumulated** world matrix; the local matrix (`transform`) has no getter. | The writer needs the local matrix: it must not write `full`, which would be applied twice by the parents on reload. A getter is required ([section 7](#7-changes-required-in-the-engine)). |
| A `Vertex` has a position, an optional normal and an optional color (the color is currently ignored by the renderer, see BACKLOG §5). Its world and projected positions are derived at render time. | Write position, normal and color; never the derived data. |
| A `Triangle` references three `Vertex` objects (shared with other triangles), and may carry a color, a `Texture`, three texture coordinates (`t1..t3`) and a texture orientation. | Vertices are written once in a list and triangles refer to them by index. |
| *(Checked again in December 2026.)* Since this plan was written, the model has grown: an `Element` also has an emission color and map, a specular map, a reflection map, a reflectivity and a reflection blur (all with getters), and a `Triangle` can have its own emission color and map. A `Texture` now has a name (the file name **without its directory**) and a wrap mode (`SurfaceMap.WrapMode`), but still not its path. `Texture` is the only `SurfaceMap` for now (no bump map yet). | The "texture" entry of the format becomes a table of **maps** (one entry per distinct `Texture`, with its wrap mode), referenced by the triangle texture and by the element maps. Every map has the same source-file problem as the triangle texture ([section 7](#7-changes-required-in-the-engine)). The new getters mean no engine change for the colors and scalars. |
| `Mesh` classes (`RectangleMesh`, `FanMesh`, ...) only help generating triangles; once built, face colors and textures are stored on the triangles. | Writing raw triangles captures everything the meshes produced. |
| **Materials are not stored in the model.** `SolidMaterial` and `TexturedMaterial` are created by the engine at render time from the element colors and the triangle texture. | No `Material` is serialized. |
| A `Texture` keeps only its decoded texels (`int[]`, width, height), **not the file it came from**, nor the direction and orientation arguments of its constructor. | A file can reference a texture by path only if the engine remembers it ([section 7](#7-changes-required-in-the-engine)). |
| Built-in shapes (`Sphere`, `Box`, `Cylinder`, `Cone`, `ConeFrustum`, `Torus`, `Pyramid`, `Trellis`, `Disc`) keep their constructor parameters in package-private fields. Only `Trellis` has getters. | Describing a shape by "type + parameters" needs new getters; writing the generated geometry does not. |
| `World.build()` generates vertices, triangles and normals recursively; `World.rebuild()` first **clears** each element's triangles, then regenerates them. A plain `Element` has no-op `generateVertices()` / `generateTriangles()`. | A raw-loaded element is a plain `Element`: calling `rebuild()` on it would erase its triangles, and `build()` would only recompute its face normals. Loaded worlds must not be rebuilt (see [section 5](#5-architecture-of-the-io-module)). |
| A `Triangle` has a `triangleNormal` flag (use the face normal instead of the vertex normals) and a face normal that is derived from the vertex positions (`calculateNormal()`); the flag is set by `Element.calculateNormals()`, which smooth shapes such as `Sphere` override. | The flag is stored; the face normal is not (it is recomputed on load when the flag is set). |

---

## 3. Scope and phases

The format is designed in layers, so that each phase is useful on its own.

| Phase | Content | Why this order |
|---|---|---|
| **1. Geometry tree** | `World` colors, `Element` tree, local matrices, element colors and specular data, vertices, normals, triangles, triangle colors, textures. Geometry is written **raw** for every element, including the built-in shapes. | Always correct, whatever the shape; no new getters on the shapes; this is the full round trip. |
| **2. Procedural shapes** | A built-in shape may be written as `type` + constructor parameters instead of raw vertices and triangles; the reader rebuilds it by calling the constructor and `build()`. | Much smaller and hand-editable files, but it needs getters on the shapes and a type registry, so it comes after the raw round trip works. |
| **3. Scene** | The atmosphere of the `World` (`Haze`, `SphericalFog`); the lighting (every kind of light, with its shadow settings and its `LightAppearance`); the **cameras**, each with its lens; named **rendering settings** (`RenderContext`); **shots**, a camera with a rendering setting, and the default shot. Format 1.1. | Everything that makes a complete scene, kept out of phase 1 to keep the first iteration small. |
| **4. Other formats** | **OBJ** (+ `.mtl`) as the simple one, **done (December 2026)**, see [The OBJ format](#the-obj-format-phase-4-done); **STL** (binary and ASCII), the format of 3D printing, **done (December 2026)**, see [The STL format](#the-stl-format-phase-4-done); **glTF 2.0** (`.gltf` / `.glb`) as the interchange format with the rest of the world, next. All registered in the same reader/writer registry. | glTF is the standard that keeps a **node hierarchy with local matrices**, which is exactly the `Element` / `Transformation` model (OBJ is flat geometry only), and a `.glb` is self-contained. OBJ is the cheaper first step (already the roadmap idea "Model import OBJ" of [DESIGN.md §12](DESIGN.md#12-history-limitations-and-roadmap)) and needs no JSON library. glTF needs JSON, so it lives in the I/O module, next to the Aventura format. The `.av3d` format stays first because it alone holds what glTF has no place for (procedural shapes, camera and lights of Aventura, atmosphere). See [section 11](#11-open-questions-and-decisions). |

Raw geometry is the safe baseline (phase 1); the parameters of the shapes are an optimization of file size
and readability (phase 2).

### The OBJ format (phase 4, done)

December 2026, package `com.aventura.io.obj`: `ObjModelReader` and `ObjModelWriter`, registered in `ModelFormats` for
the extension `.obj` (`ModelFormats.OBJ`). The format is flat, so what it keeps is a subset of what `.av3d` keeps, and
every choice below is about what to do with the difference.

| Subject | Decision | Why |
|---|---|---|
| **Up axis** | `UpAxis` (shared with STL): `Y_UP` by default (the usual convention: Blender, Maya, the models of the web), `Z_UP` as the engine. A file with Y up is turned a quarter turn around X, `(x, y, z)` to `(x, -z, y)`, and back when written. A rotation, never a mirror, so the winding of the faces stays. | The format does not say which axis is up; the choice is made by the constructor of the reader and of the writer (the registry has the default ones). |
| **Hierarchy and transformations** | Read: each object (`o`) or group (`g`) is an `Element`, a child of the `World`, named as in the file (not numbered). Written: each `Element` with triangles is an object, its vertices and normals in the World (the accumulated transformation applied; the normals by the inverse transpose). An `Element` without triangle is not written, so the tree is lost. | OBJ has neither. A mirror (negative determinant) reverses the corners of the triangles, so that they stay counter-clockwise. |
| **Polygons** | A face of more than 3 vertices is cut by ear clipping (`Triangulator`), right for a polygon that is not convex; the triangles keep the winding of the polygon. Faces of more than 256 vertices are cut as a fan. | The engine draws triangles only. |
| **Vertices** | An `Element` has one `Vertex` per distinct position and normal of the faces that use them. The texture coordinates are not part of a `Vertex` in the engine: they go on the triangle. Triangles without area are left out, with a warning. | Shares the vertices of smooth surfaces, keeps two normals at a cube corner. |
| **Normals** | A face whose three corners have a normal is shaded with them; any other face is flat (`faceNormal`), and so is a face whose corners all refer to the same normal, on the side the face points to (a model exported flat shaded, one normal per face): its corners then share the Vertex of their position, instead of one Vertex per corner (a model of 500,000 positions had 2,000,000 Vertices, and the projection of them took 290 ms of each image). Smoothing groups (`s`) are not used (a warning says so when it matters). Written: the normal of the vertex, or the normal of the face for the triangles shaded flat. | Same two shadings as in the Aventura format. |
| **Open or closed** | Read: open `Element`s, faces visible from both sides (`rectoVerso`), as the meshes of the engine do for an open Element, unless the triangles of an object form a closed surface: every edge shared by exactly two triangles that go through it in opposite directions, and a positive volume (the counter-clockwise side is outside). It is then a closed `Element`, and the faces turned away are neither drawn nor cast shadows. | A file does not say whether a mesh is closed; both sides is the safe choice, and the engine can drop half of the triangles of a mesh that is known to be closed. A mesh with one hole (the eye sockets of a head) stays open. |
| **Materials** | `Kd` is the color of the triangles, `map_Kd` the texture (read with `REPEAT`, as OBJ viewers do; the origin of `vt` is at the bottom of the image, `v = 1 - t`; a model whose images are saved the other way up from what its file expects shows the parts of an image in the wrong places, the leaves of a tree wearing its bark: `TextureCoordinates.flipV(world)` turns the coordinates upside down, and the SceneViewer does it from *Rendering > Flip the textures upside down*), `Ks` and `Ns` the specular of the `Element` (the first material that has them; a warning if another differs), `Ke` the emission of the triangles. Written: one material per combination, named `color_RRGGBB` or `tex_name`; the color of a triangle is its own, else that of its `Element` or of the closest parent that has one, else the color of the World. | The engine has one specular setting per `Element` and no transparency (`d` and `Tr` are read, not used). |
| **Images** | Referred to by a path relative to the model (and to its `.mtl`, which is next to it), as in `.av3d`. A texture read with another direction or orientation than the default, one with no image file (computed, or read from a jar) are written as PNG in `name.maps/`; the ones with no file only with `SaveOptions.writeComputedMaps(true)`, as in `.av3d`. | OBJ cannot say a direction or an orientation: the texels are written as they are in memory. |
| **Missing texture or library** | A warning in `ModelDocument.getWarnings()`, not an error. A file that cannot be read (an index that does not exist, a number that is not one) is refused with the line number. | Models found on the web often come without their images; the geometry is worth opening. |
| **Not kept** | Lines, points, curves, surfaces; transparency, bump, reflection and other maps; the lights, cameras and atmosphere of the document; the wrap modes, the emission, specular and reflection maps of the `Element`s. Reading counts what it ignores in the warnings. | Nothing in the engine to show them, or nothing in OBJ to hold them. |
| **Streams** | Reading a stream works (the library is ignored if there is no folder); writing to a stream is refused. | An OBJ model is two files. |

The tests (`TestObjModelReader`, `TestObjModelWriter`, `TestObjRoundTrip`, `TestTriangulator`) check the text written,
the axes, the transformations and the mirror, the materials and the images, the files that are refused, and that a World
written and read back has the same triangles where the World puts them, the same normals and colors, and renders the
same picture (to 2 levels of one channel at most). The `SceneViewer` opens `.obj` files like `.av3d` ones. A library that gives a path with a doubled separator (`map_Kd Texture\\wall.png`, as Blender 2.82 wrote one) is read as a single separator.

**What phase 1 keeps, measured on the scenes of the documentation** (December 2026, `DocumentationImages.scenes()`,
each scene saved, read back and rendered again from the same camera, with the same lights): **the 20 scenes are
saved and render the same image, pixel for pixel**, 10 of them once their atmosphere is taken away (the 5 views of
`TempleRuins`, the haze and fog scenes). Since format 1.1, which saves the atmosphere, **19 of the 20 render the same
image with it**; the last one, `ground_mist`, has a kind of fog of its own (`GroundMist`, the example of the
Atmosphere Cookbook), which the writer refuses (see section 4). Saved with their **lighting** too (format 1.1),
**the 19 render the same image under the lighting read back**, pixel for pixel (the direction of a light is written
as the program gave it, see section 11). Saved whole, with a **shot** (the camera of the scene, its lens and its
rendering) and rendered from the shot read back, **18 of the 19 give the same image**; the last one,
`aventura_demo`, draws the landmarks of the world, a debug aid the renderings do not save (section 4): without
them, it gives the same image too.
The 6 scenes with textures computed by the program (`TempleRuins`, the
metals) need the option `SaveOptions.writeComputedMaps()`, which writes these textures as PNG images next to the
model (below). From a few KB to 16.6 MB per file (`TempleRuins`, 57,000 triangles, uncompressed; 1.1 MB with gzip).
What phase 1 does not keep:

| Not kept | Effect | When |
|---|---|---|
| The **atmosphere** of the `World` (haze, fogs) | Written without it in format 1.0. **Kept since format 1.1** (phase 3), but for a kind of fog of the application, other than `SphericalFog`, which is refused | Phase 3: done |
| The **lights** | Not part of the `World`, written without them in format 1.0: a model opened in the `SceneViewer` gets a default lighting (`fileLighting()`: the sun of `UrbanScape`, with its 2000 pixel, filtered shadow map). The settings of the lights matter as much as their direction: with the default map of the engine (1000 pixels, hard), the shadows of a model opened showed steps that the original did not have. **Kept since format 1.1** (the `lighting` entry, with the shadow settings and the appearance of each light): the `SceneViewer` saves the lighting of the scene shown, and lights a model opened with its own lighting | Phase 3: done |
| The **camera** | Not part of the `World`: a model opened in the `SceneViewer` gets a camera that sees it whole. **Kept since format 1.1**, with its lens, the rendering and the shots (`cameras`, `renderings`, `shots`, `defaultShot`): the `SceneViewer` saves the scene shown as the default shot, and opens a model from it (`TempleRuins` with its own camera and its near plane at 0.10) | Phase 3: done |
| The **class** of the shapes | A `Sphere` is read back as a plain `Element` with the same geometry: same image, but it cannot be rebuilt (`rebuild()` would empty it) | Phase 2 |

---

### The STL format (phase 4, done)

December 2026, package `com.aventura.io.stl`: `StlModelReader` and `StlModelWriter`, registered in `ModelFormats` for
the extension `.stl` (`ModelFormats.STL`). STL is a bare list of triangles (three corners each, a normal that many programs
write wrong, and nothing else): no color, no material, no unit, no tree. It is the format of 3D printing and of CAD.

| Subject | Decision | Why |
|---|---|---|
| **Binary or ASCII** | Told from the content, not from the name or the header: a file of exactly 80 + 4 + 50 x count bytes is binary (even if its header starts with "solid", as some programs write); else a text that starts with `solid` and has `facet` lines is ASCII; another size that is not a text is read as binary, with the missing triangles refused (the file is cut short) or the extra bytes ignored with a warning. gzip is recognized by its first bytes. | The two forms exist in the wild, and the two usual tests (the extension, the word "solid") are both wrong for some programs. |
| **Welding** | The corners of the triangles that have the same position (the same numbers, exactly) share one `Vertex` in their Element. | The file repeats each position for each triangle: without it, a model of 1,000,000 triangles has 3,000,000 corners instead of 500,000 positions, and the geometry stage projects each of them. |
| **Shading** | Flat: the normal of a triangle comes from the order of its corners (counter-clockwise from outside), the normal of the file is not used. | The normals of the files are often zero or turned inside out. |
| **Elements** | One for a binary file, named after the file; in an ASCII file one per `solid`, named as it is. Open, both sides shown, unless the triangles close a surface seen from the outside: `MeshTopology.closeIfWatertight()`, shared with OBJ. | Same reasons as OBJ. |
| **Up axis** | `UpAxis.Z_UP` by default, as the engine (CAD, slicers, Blender); `Y_UP` for the others. | The format does not say. |
| **Not kept** | Triangles without area (a warning), the 16 bits attribute of the binary triangles when it is not zero (a warning: some programs keep a color there, in incompatible ways). | |
| **Writer** | Binary by default (an ASCII writer by `new StlModelWriter(upAxis, true)`). Every triangle of every Element, in the World (the transformations of the tree are applied, a mirror reverses the corners), with its normal worked out from the corners. Colors, textures, lights, cameras and the tree are not written. A stream can be written (one file). A World without triangle is refused. | There is no place for them in the format. |

The tests (`TestStlModelReader`, `TestStlModelWriter`) check both forms, the welding, the closed surfaces, the axes, the
files that are refused, the transformations and the mirror, and the round trips in binary, ASCII and with Y up. A
binary and an OBJ export of the same Blender model (1,007,616 triangles) read as the same geometry: the same
vertices, the same bounding box and area, in 1.1 s (the OBJ in 1.7 s).

## 4. The Aventura JSON format

Design rules:

- A top-level **signature** `"format": "AVENTURA3D"` and a **format version** `"version": "1.0"` (a
  `major.minor` string), written first in the file and checked on load. See
  [Versioning policy](#versioning-policy) below.
- **Indices, not object references**: vertices are listed once per element, triangles use indices.
- The **maps** (textures, emission, specular and reflection maps: every `Texture` of the engine) are listed once in
  the `maps` table of the world, each under an identifier (`m0`, `m1`...), and referenced by it.
- A float is written with `Float.toString()` precision, which parses back to the exact same `float`
  (no rounding drift between save and load).
- Optional fields are omitted when they have their default value (the files stay readable).
- Colors are `"#RRGGBB"` or `"#RRGGBBAA"` strings.
- The matrix of an element is its **local** model matrix, 16 numbers, row by row. The decomposition into
  scale, rotation and translation is not stored: it is lossy once rotations have been combined.
- **Texture files are never embedded.** A texture is referenced by a path **relative to the model file**, written
  with `/` separators on every platform (so a model and its textures can move together, and the same file reads
  on Windows, Linux and macOS). The reader resolves it against the folder of the model file, not against the
  working directory.
- **A texture without an image file** to refer to, computed texel by texel by the program (the foliage of
  `TempleRuins`) or read from a jar or the network, is refused by default. With `SaveOptions.writeComputedMaps(true)`
  the writer writes it as a **PNG image** (lossless) in a folder next to the model, named after it
  (`temple.av3d` → `temple.maps/foliage_computed.png`), and refers to it there like to any image; its `name` entry
  keeps the name of the map (`"foliage (computed)"`). Each texel (x, y) is the pixel (x, y) of the image, as a
  `Texture` reads it back with its default direction and orientations: the colors read back are the same. The alpha
  of the texels is not kept, since the engine does not use it. The images are written before the model, which
  refers to them. A texture is still never embedded in the model file itself.
- The file extension is **`.av3d`**; the content is JSON text, with `"format": "AVENTURA3D"`.

Sketch of a file (phase 1, format 1.0). Each JSON object is a record of `com.aventura.io.json.dto`, named after
it (`ModelFileDto`, `WorldDto`, `MapDto`, `ElementDto`, `VertexDto`, `TriangleDto`, `TextureDto`...), whose Javadoc
describes every entry, its default and whether it is optional:

```json
{
  "format": "AVENTURA3D",
  "version": "1.0",
  "generator": "Aventura 3D 3.5.0",
  "world": {
    "name": "demo",
    "color": "#FFFFFF",
    "backgroundColor": "#000000",
    "backgroundGradient": { "zenith": "#3060A0", "horizon": "#C0D0E0", "nadir": "#202020" },
    "maps": {
      "m0": { "path": "../texture/marble.jpg", "wrap": "REPEAT" },
      "m1": { "path": "../texture/studio.jpg", "direction": 1, "horizontalOrientation": 1, "verticalOrientation": 2 }
    },
    "elements": [
      {
        "name": "building1",
        "closed": true,
        "color": "#B0B0B0",
        "specular": { "color": "#FFFFFF", "exponent": 20.0 },
        "emissionColor": "#000000",
        "emissionMap": "m0",
        "specularMap": "m0",
        "reflection": { "map": "m1", "reflectivity": 0.56, "blur": 2.0 },
        "matrix": [1,0,0,0, 0,1,0,0, 0,0,1,5, 0,0,0,1],
        "vertices": [
          { "pos": [0.0, 0.0, 0.0], "normal": [0.0, 0.0, 1.0] },
          { "pos": [1.0, 0.0, 0.0], "normal": [0.0, 0.0, 1.0] },
          { "pos": [0.0, 1.0, 0.0], "normal": [0.0, 0.0, 1.0], "color": "#FF0000" }
        ],
        "triangles": [
          { "v": [0, 1, 2], "color": "#FF0000", "faceNormal": true, "rectoVerso": true,
            "texture": { "ref": "m0", "uv": [[0,0],[1,0],[0,1]], "orientation": 1 },
            "emissionColor": "#FFE0A0", "emissionMap": "m0" }
        ],
        "children": [ { "name": "window2", "...": "..." } ]
      }
    ]
  }
}
```

An optional entry is left out when it has its default value (in the DTOs: a null component, which the JSON library
does not write). The `uv` of a texture are the texture coordinates (u, v) of the three vertices, in their order; a
triangle may have them without a texture of its own (`ref` left out), for its emission map or the maps of its
element. A coordinate is `[u, v]`, or `[u, v, w]` when `w` is not 1: the engine interpolates **homogeneous**
texture coordinates (u, v, w) and reads the texture at (u / w, v / w), and `FanMesh` gives the summit of a cone or a
pyramid a tiny `w`, so that the texture does not shrink towards the summit. (Found by the round trip of the
`AventuraDemo` scene: with (u, v) only, its cones and pyramid were textured differently.)

### Versioning policy

The signature tells a reader quickly whether the file is an Aventura 3D model at all (a JSON file of
another application fails at the first check, with a clear message). The version is `major.minor`, starting
at **1.0**:

- **Minor** (`1.0` → `1.1`): a change that only **adds** optional fields (for example the `shape` entry of
  phase 2, or the `camera`, `lights` and `atmosphere` entries of phase 3). A reader of the same major
  version reads the file and ignores the fields it does not know; a reader older than the file's minor
  version may lose that extra information, which it can report as a warning.
- **Major** (`1.x` → `2.0`): a change that alters the meaning of an existing field or removes one. A reader
  refuses a file whose major is higher than its own. It may keep one reader per old major (`V1Reader`, ...)
  and convert to the current in-memory model, so that old files stay readable; the writer always writes the
  current version.
- The `generator` field (name and version of the program that wrote the file) is informational only and is
  never used to decide how to read.
- The writer puts `format` and `version` as the **first two entries** of the object, so that a program can
  recognize the file by looking at its first bytes without parsing it all (a compressed file is the same
  content wrapped in gzip, see [section 11](#11-open-questions-and-decisions)).
- **Compression** is not part of the format: a gzip file holds the same JSON text, with the same version. The
  reader recognizes it by its first two bytes (`1F 8B`, the gzip signature), whatever the extension, and
  decompresses it on the fly; the writer compresses on request only (`SaveOptions`, or a name ending in
  `.av3d.gz`), so that by default a file stays a readable text.
- **Vertex normals** are always written (when the vertex has one). A reader accepts a vertex without a normal (a
  file written by hand or converted by another tool): an element without any normal gets them computed (`calculateNormals()`), and so does,
  with a warning, an element where a triangle shaded with the normals of its vertices (not `faceNormal`) uses a
  vertex without normal. A vertex without normal that no such triangle uses is kept as it is (`ConeFrustum` keeps
  an unused summit).
- Every released version of the format is described in this document, with its changes:

  | Version | Changes | Since |
  |---|---|---|
  | **1.0** | The World: its tree of Elements, their local matrices, vertices, normals, triangles, colors, specular settings and maps; the table of the maps; the background of the World | Aventura 3.5.0 |
  | **1.1** | The atmosphere of the World (`world.atmosphere`: the haze, the spherical fogs, the switches of the two branches); the lighting (`lighting`: the ambient light, the directional, point and spot lights, their shadow settings and their appearance); the cameras with their lens (`cameras`), the renderings (`renderings`), the shots and the default one (`shots`, `defaultShot`) | Aventura 3.6.0 |

### Reading and rewriting older files

- **Reading accepts every older version, by default.** A file of a lower minor or of an older major (as long
  as the reader still has the reader for that major) loads normally. The result is not a bare `World` but a
  `ModelDocument`: the `World` plus the file it came from, the **version of the file**, the `generator`, and a
  list of warnings (for example "fields of a newer minor version were ignored").
- **Writing always writes the current version.** The writer never writes an older format.
- **Rewriting a file that was read in an older version is an upgrade, and it is never silent.** When a
  `ModelDocument` is saved **over its own source file** and the file's version is lower than the current one,
  the choice belongs to the caller through an *upgrade policy* in the save options:

  | Policy | Behavior |
  |---|---|
  | `ASK` (default) | Calls the registered `UpgradeConfirmation` (`confirm(file, fromVersion, toVersion)`). `true` upgrades, `false` refuses. If no confirmation is registered, it behaves as `REFUSE`, so a program that did not plan for this never rewrites a file by surprise. |
  | `UPGRADE` | Rewrites in the current version without asking (scripts, batch conversion). |
  | `REFUSE` | Throws `ModelUpgradeRefusedException` (a `ModelIOException`); the file on disk is untouched. |

  The library has no user interface: the confirmation is a callback, and the application decides how to ask
  (a dialog in a Swing program, a prompt on the command line). The message should say what changes: "This file
  is in format 1.0; saving will convert it to 1.1 and older programs may no longer read it. Convert / Save as
  a copy / Cancel."
- **Saving to a different file is not an upgrade question**: it writes the current version, like any "Save as".
  Choosing "Save as a copy" in the dialog above is that case, and leaves the original file as it was.
- **Optional backup.** `SaveOptions.keepBackup(true)` copies the old file to `name.av3d.bak` before an upgrade
  in place.
- **A file with a newer minor than the reader** (written by a more recent program) also needs the choice,
  for a different reason: the fields this reader does not know would be **lost** by the rewrite. The same
  policy and the same confirmation apply, with a message that says information will be dropped. A file with
  a newer major cannot be read at all, so it cannot be rewritten.
- A new world that was never read from a file (`ModelFiles.save(world, path)`) has no source version and is
  simply written in the current version.

In phase 2 an element may carry `"shape": { "type": "Sphere", "params": { "ray": 1.0, "halfSeg": 16 } }`
instead of `vertices` / `triangles`.

**Phase 3, format 1.1** (a minor version: only optional entries are added, a reader of format 1.0 still reads the
file and warns about what it does not know). The model of the engine binds nothing together: a `RenderEngine` takes
a `World`, a `Lighting`, a `Camera`, a `RenderContext` and a `PerspectiveContext`, and the application puts them
together as it likes, several cameras on the same scene, a frustum and an orthographic view side by side, a costly
and a cheap rendering of the same camera. The file follows that freedom with **named lists**, independent of each
other, and **shots** that combine them:

```json
{ "format": "AVENTURA3D", "version": "1.1",
  "world": { "...": "...", "atmosphere": { "haze": { "visibility": 400 }, "fogs": [ { "type": "sphere", "center": [0, 0, 2], "radius": 30 } ] } },
  "lighting": { "specular": true, "ambient": { "intensity": 0.3 },
    "lights": [ { "type": "directional", "direction": [0.4, 0.8, -0.7], "intensity": 0.75,
                  "shadows": { "mapSize": 2000, "filter": "PCF_3X3" } } ] },
  "cameras": [
    { "name": "orbit", "eye": [-21, -13.5, 17.9], "poi": [-9, -2, 21.5], "up": [0, 0, 1],
      "lens": { "type": "FRUSTUM", "left": -0.08, "right": 0.08, "bottom": -0.045, "top": 0.045, "near": 0.1, "far": 400 } },
    { "name": "plan", "eye": [0, 0, 200], "poi": [0, 0, 0], "up": [0, 1, 0],
      "lens": { "type": "ORTHOGRAPHIC", "left": -60, "right": 60, "bottom": -33.75, "top": 33.75, "near": 1, "far": 400 } } ],
  "renderings": [
    { "name": "quality", "type": "INTERPOLATE", "shadows": true, "textures": true, "mipmapping": true, "atmosphere": true },
    { "name": "fast", "type": "FLAT", "shadows": false, "textures": true } ],
  "shots": [ { "name": "overview", "camera": "orbit", "rendering": "quality" },
             { "name": "plan", "camera": "plan", "rendering": "fast" } ],
  "defaultShot": "overview" }
```

- The **atmosphere** belongs to the `World` in the engine, so it is an entry of `world`. The lighting, the cameras,
  the renderings and the shots are not part of the `World`: they stand next to it.
- A **camera** has a name, its eye, the point it looks at (`poi`) and its up vector (left out when it is the Z
  axis), and its **lens**: the type of projection and the bounds of the view plane at the near distance, with the
  far distance (the frustum of the camera, asymmetric if need be). One lens per camera, as one `PerspectiveContext`
  per `Camera`. The file holds what the program gave to make the `Camera` (eye, point of interest, up), not the
  `Camera`, which keeps only its LookAt matrix: made again from the same numbers, the matrix is the same, to the bit
  (`SceneCamera.toCamera()`). The lens holds the six bounds the projection is computed from (`Lens.of(Perspective)`),
  so the projection read back is the same, to the bit.
- The size of the image in pixels is not in the file: the application makes the `PerspectiveContext` of a lens for
  its window, from a width in pixels (`Lens.toPerspectiveContext(pixelWidth)`, the height following the proportions
  of the lens, as with `new PerspectiveContext(pixelWidth, width, height, ...)`) or from a number of pixels per unit
  (`Lens.toPerspectiveContextWithPPU(ppu)`, as with the constructors that take a PPU: their height in pixels is
  rounded down, 562 pixels for 1000 × 0.5625, where the other way gives 563). No change in the engine.
- A **rendering** is a named `RenderContext` (`Rendering`): what the scene looks like, the type of rendering, the
  lines, the back-face culling, the textures, the shadows, the reflections and their Fresnel effect, the edges
  (angle, color), the glows of the lights and their mode, the atmosphere, the mipmapping, the light shafts, the
  monochrome color; each left out when it is the default of a new `RenderContext`. Not saved: what depends on the
  machine (the number of rendering threads) and the debug aids (the landmarks, the normals, the light vectors and
  their colors), which are the defaults of the engine when read back.
- A **shot** names a camera and a rendering; the **default shot** is the one an application shows when it opens
  the file and has no reason to choose another. A file may have cameras without shots, or no camera at all. The
  names are unique in each list; the reader refuses a shot that names a camera or a rendering the file does not
  have, and a default shot that is not one of its shots.
- The **lighting** is the `Lighting` of the engine: the switch of the specular light, the ambient light, and the
  lights in the order the engine combines them (`getShadowingLights()`, whatever their kind), so that the sums of
  their colors are the same to the last bit. A light is a `"directional"`, `"point"` or `"spot"` light: its color,
  its intensity without attenuation (`Light.getIntensity()`), its direction of propagation as the program gave it,
  of any length (`getGivenDirection()`: the engine derives the unit light vector from it), its position and its distance of reach, the angles of the cone of a spot light in
  radians, as in the engine. Its `shadows`: cast or not, the size of the map (when it is not the default of its
  kind), the filter, the back-face culling, the box covered (`"world"`, `"viewFrustum"`, `"element"`,
  `"specific"`), or the element covered (`ShadowingLight.setShadowingElement()`). Its `appearance`, the
  `LightAppearance` (the mode and the color of the glow, the sun disc, the flare, the shafts; its angles in degrees,
  as in the engine). Every value equal to its default is left out. The static shadow casters are not saved: an
  optimization of the execution (section 1). A kind of light of the application (a subclass of one of the three) is
  refused, since it would be read back as its parent.
- An **element** of the world is designated by the path of its indices in the tree (`"shadowingElement": [0, 2]`:
  the third sub-element of the first root element), not by its name, which may not be unique in a file written by
  hand.
- The fogs are extensible (`Fog` is abstract): only `SphericalFog` (`"type": "sphere"`) is known; another kind of
  fog is refused by the writer, with a message that names it (the `GroundMist` of the Atmosphere Cookbook). A
  registry of the types may come with the one of the shapes of phase 2.
- The **switches** of the two branches of an atmosphere (`Atmosphere.setHaze(boolean)`, `setFog(boolean)`) are
  private in the engine, which only tells whether a branch is drawn (`isHaze()`, `isFog()`): drawn needs the switch
  on and an effect of the branch enabled. The writer can therefore tell a switch that is off (`"hazeOn": false`,
  `"fogOn": false`) only when its branch has an enabled effect; otherwise it writes the switch as on, its default.
  The image is the same either way, since nothing of that branch is drawn. (Decided December 2026, rather than two
  more getters in the engine.)
- Not written: what depends on the machine or the screen (section 1).

The triangle winding is preserved as written (the face normal depends on it, see BACKLOG §5 about
`Sphere`), and the stored vertex normals are restored as is rather than recomputed.

---

## 5. Architecture of the I/O module

A new package tree, `com.aventura.io`, in the new module only:

```
com.aventura.io
├── ModelReader / ModelWriter            interfaces: read(InputStream | Path) -> ModelDocument, write(ModelDocument | World, ...)
├── ModelDocument                        result of a read: the World, its scene + source file, source version, generator, warnings; its Builder
├── SceneCamera, Lens                    a named camera: eye, point of interest, up, and its lens (type, six bounds) (format 1.1)
├── Rendering, Shot                      a named RenderContext; a shot: a camera and a rendering (format 1.1)
├── FormatVersion                        major.minor, parsed, ordered (a record)
├── SaveOptions / UpgradePolicy          ASK | UPGRADE | REFUSE, keepBackup, compress; UpgradeConfirmation callback
├── ModelFiles                           the facade: load(path), save(document | world, path, options)
├── ModelFormats                         registry by file extension (".av3d" now, ".obj" later)
├── ModelIOException                     checked, extends IOException: a broken file is an I/O failure
│   └── ModelUpgradeRefusedException     a rewrite in another version refused, the file untouched
└── json
    ├── Av3dFormat                       signature, version 1.0, extensions
    ├── JsonModelReader / JsonModelWriter
    ├── ModelToDto                       the mapper of the writer: World -> DTOs, table of the maps, relative paths
    ├── DtoToModel                       the mapper of the reader: check the DTOs, load the maps, build the World
    ├── LightingToDto / DtoToLighting    the mappers of the lighting, which is not part of the World (format 1.1)
    ├── SceneToDto / DtoToScene          the mappers of the cameras, the renderings and the shots (format 1.1)
    ├── UnknownEntries                   the entries the DTOs have no place for, reported as warnings
    ├── CompactJsonPrinter               readable and compact text: a vertex or a triangle per line
    ├── JsonColors                       "#RRGGBB" / "#RRGGBBAA"
    └── dto                              ModelFileDto, WorldDto, MapDto, ElementDto, VertexDto, TriangleDto, TextureDto ... (records)
```

Principles:

- **DTOs (Data Transfer Objects) decouple the file from the engine.** The JSON library maps the file onto small
  plain classes (`ElementDto`, ...) and a mapper converts them to and from `Element` / `Triangle` / `Vertex`. The
  engine classes carry no annotation and know nothing about JSON, and the file format can evolve without touching
  the engine. See [DTOs (Data Transfer Objects)](#dtos-data-transfer-objects-the-file-and-the-engine-kept-apart)
  below.
- **The writer** never leaves a file half written: everything that can be refused (a map without an image file...)
  is refused before the file is touched, the text goes to a temporary file in the same folder, which then replaces
  the file in one move. The text is spread over lines by `CompactJsonPrinter`: an object or an array stays on one
  line when it fits in 120 columns (a vertex, a triangle, a matrix), and is indented otherwise (the pretty printing
  of Gson puts every number on its own line, which would make files of a hundred thousand lines).
- **The writer** walks the tree recursively. For each element it numbers its vertices in list order
  (`Element.getVertices()`), writes the **local** matrix, then the triangles with the index of each vertex
  (an identity map from `Vertex` to index), then the children.
- **The reader** never returns a half-built `World`. `JsonModelReader` recognizes gzip by the first two bytes,
  parses the JSON **strictly** (no comments, no trailing comma: a file that is not valid JSON is refused, not
  guessed; a byte order mark left by a text editor is accepted), checks the head (signature, version), reports the
  entries the DTOs have no place for as warnings (`UnknownEntries`: a field of a newer minor version, or a typo such
  as `colour`), and lets the JSON library fill the DTOs. `DtoToModel` then works in **three passes**: (1) check the
  DTOs, every index, number, color, wrap mode and map identifier, before anything is built or loaded; (2) load the
  images of the table of the maps; (3) build the `World`.
- **The reader** creates a plain `Element` for each entry (raw geometry needs no shape class), restores the
  name, color, specular data and matrix with the public setters, adds the vertices with `addVertex()`
  (or `createVertex()`), the triangles with `addTriangle()` (setting texture, texture vectors and
  orientation), and attaches children with `addElement()`. This exercises the `setParent()` propagation fix
  of November 2026 and the S → R → T composition order, parent first.
- **No `build()` / `rebuild()` on loaded geometry.** A raw-loaded element is a plain `Element` whose
  generation methods do nothing, so `World.rebuild()` would clear its triangles and leave it empty. The
  reader restores the stored vertex normals itself and, for each triangle whose `faceNormal` flag is set,
  calls `Triangle.setTriangleNormal(true)` and `calculateNormal()`; the loaded `World` is then ready for
  `worldProject()`. Scenes that rebuild their geometry (for example an animated `Trellis`) keep working
  from phase 2 on, when such shapes are reloaded through their constructor.

```mermaid
flowchart LR
    F[(model file)] --> R[ModelReader]
    R --> D[DTOs]
    D --> M[mapper]
    M --> W[World / Element tree]
    W --> M2[mapper]
    M2 --> D2[DTOs]
    D2 --> Wr[ModelWriter]
    Wr --> F
```

### DTOs (Data Transfer Objects): the file and the engine kept apart

**What a DTO is.** A DTO, a **Data Transfer Object**, is an object that only *carries data* across a boundary
(between a program and a file, a network or a database), with no behavior of its own: fields, and nothing else. The
name comes from the enterprise Java architectures, where DTOs carried data between the layers of an application or
between servers. In the I/O module, the boundary is the one between the `.av3d` file and the engine, and the DTOs
are the records of `com.aventura.io.json.dto`: `ModelFileDto`, `WorldDto`, `MapDto`, `ElementDto`, `VertexDto`,
`TriangleDto`, `TextureDto`...

**Why not write the engine classes directly?** A JSON library such as Gson can turn almost any object into JSON by
reflection, reading its fields. Giving it the `World` itself would seem the shortest way. But the shape of the engine
is not the shape of the file:

| In the engine (`World`, `Element`, `Triangle`, `Vertex`, `Texture`) | In the file (the DTOs) |
|---|---|
| A `Vertex` object shared by several triangles | Each vertex once, in the list of its element; a triangle gives the indices of its three vertices: `"v": [0, 1, 2]` |
| A `Texture` object shared by triangles and elements, holding its texels | Each map once, in the `maps` table of the world, referred to by its identifier (`"m0"`); the image by its path, never its texels |
| `java.awt.Color` objects | Text: `"#RRGGBB"` |
| The local matrix of an element, and the one accumulated from the world; the world and projected positions and normals, computed again at each image | The local matrix only; no derived data |
| Every field has a value, defaults included | Only what differs from the defaults: an absent entry (a `null` component of the DTO, which Gson does not write) |
| Private fields, renamed or added when the engine needs it | Entries fixed by the version of the format |

Serializing the engine classes would write the derived data, write a shared vertex or texture as many times as it is
used (or loop forever on the parent of an element), and tie every file to the private field names of the engine:
renaming a field would make the files already written unreadable. The DTOs take this out of the engine.

**Three layers, one direction.**

```
 .av3d file (JSON text)
      ▲   │      Gson: reads and writes the records by reflection, no code to write
      │   ▼
 DTOs (Data Transfer Objects): ModelFileDto, WorldDto, ElementDto, VertexDto, TriangleDto, MapDto...
      ▲   │      the mapper: ModelToDto for the writer (step 6), its reverse for the reader (step 7)
      │   ▼
 the model of the engine: World, Element, Triangle, Vertex, Texture (aventura-engine, knows nothing of JSON)
```

- **Gson only sees DTOs.** They are made for it: no annotation, no adapter, the order of the components is the
  order of the entries in the file (`format` and `version` first).
- **The mapper is the only code that knows both shapes.** `ModelToDto` numbers the vertices and the maps by
  identity (an `IdentityHashMap`: the same object, not two equal objects), writes the colors as text, leaves out
  the defaults, and takes the local matrix. The reader will have the reverse mapper.
- **The engine never sees a DTO**: the dependency goes one way, from the I/O module to the engine. It is the same
  principle as the views: the engine does not know Swing (`ImageView`, `GUIView`; `SwingView` is the only view that
  does), and it does not know JSON.

**The DTOs are records.** A record (Java 16 and later) declares data and nothing else; the compiler writes the
constructor, the accessors, `equals()`, `hashCode()` and `toString()`:

```java
public record VertexDto(float[] pos, float[] normal, String color) {
}
// VertexDto v = new VertexDto(new float[] { 0, 0, 1 }, null, null);   v.pos(), v.normal(), v.color()
```

A record is immutable, which suits a DTO: it is a snapshot of the file, or of the World at the moment it is written.
Gson reads and writes records since its version 2.10. The conventions of the DTOs of the format:

- an **optional** entry has an object type (`Boolean`, `Float`, `Integer`, `String`, a DTO), and `null` means
  "absent, the default value"; a required number keeps a primitive type (`float reflectivity`);
- the **order** of the components is the order of the entries in the file;
- a record compares its components with `equals()`, which for an **array** is the identity: two DTOs with equal
  arrays are not equal, so the tests compare the arrays themselves (`assertArrayEquals`).

**What the DTOs (Data Transfer Objects) buy.**

- The **format** can evolve without touching the engine: a new minor version adds optional components to the DTOs,
  and a line to the mapper.
- The **engine** can evolve without breaking the files: renaming or reorganizing its fields changes the mapper
  only.
- The mapper is a **checkpoint**: on read, every index, color and map identifier is checked in the DTOs before a
  single `Element` is built, so that a broken file never gives a half-built `World` (see
  [section 10](#10-errors-and-validation)).
- The **tests** check the content of a file through the DTOs, without parsing text (`TestDtoJson`,
  `TestJsonModelWriter`).

**What they cost.** Every notion exists twice (`Element` and `ElementDto`), and the mapper must keep them in step.
It pays here because the two shapes differ a lot; if they were the same, a DTO would only be a useless copy. When
the engine gains a property that a model file must keep (for example a bump map on `Element`), the change goes
through all the layers:

1. an optional component in the DTO (`ElementDto`), with an object type;
2. the writer: `ModelToDto` fills it, `null` when it has its default value;
3. the reader: its mapper reads it and checks it;
4. a round-trip test (write, read, compare);
5. the format: a new **minor** version (`1.0` → `1.1`), described in [section 4](#4-the-aventura-json-format).

---

## 6. Maven structure: a separate build target

**Requirement.** The file I/O code is a **separate Maven artifact**, so that it can be built and
released separately, and so that `aventura` (the rendering engine) keeps **no dependency other than the JDK**
(JUnit stays in `test` scope). The JSON library is a dependency of the I/O artifact only.

```mermaid
flowchart LR
    subgraph ENGINE["com.aventura:aventura  (unchanged)"]
        E[model, math, engine, view]
    end
    subgraph IO["com.aventura:aventura-io  (new)"]
        I[com.aventura.io]
        J[(JSON library)]
        I --> J
    end
    IO -->|depends on| ENGINE
```

Two ways to organize the repository:

| Option | Layout | For | Against |
|---|---|---|---|
| **A. Sibling project (chosen)** | Keep the root `pom.xml` as the engine. Add `aventura-io/` at the project root, with its own `pom.xml` and `src/main/java`, `src/test/java`. It depends on `com.aventura:aventura:${project.version}`. | The engine build, the Eclipse configuration (`.project`, `.classpath`) and the "run from the project root" convention do not change. Nothing moves. | Two builds: the engine must be installed first (`mvn install` at the root), then `mvn test` in `aventura-io/`. No single `mvn` command builds both. |
| **B. Multi-module reactor** | A parent `pom.xml` (packaging `pom`) with `<modules>`; the engine moves to `aventura-engine/`, the I/O module is `aventura-io/`. | A single `mvn test` at the root builds and tests both in the right order; the cleanest long-term structure. | Every engine file moves, which breaks the Eclipse project and the relative `./resources/texture` paths, and rewrites a large part of the Git history view. A root `pom.xml` cannot be both a `jar` and an aggregator. |

**Decision: option A, a sibling folder** (`aventura-io/` next to the root `pom.xml`). Moving to **B** stays
possible later if more modules appear (for example several formats or tools).

> **Superseded (November 2026): option B.** The project became a multi-module reactor when the demos left the
> engine: a parent `pom.xml` with `aventura-engine` and `aventura-demos`, the textures of the demos read from the
> classpath. `aventura-io` will simply be a third module, depending on `aventura-engine`, and one `mvn test` at the
> root builds and tests the three. The rest of this section still applies.

Whatever the option:

- Do not edit `.project`, `.classpath` or `.settings/` (see `CLAUDE.md`); in Eclipse, `aventura-io` can be
  imported as its own Maven project.
- The I/O module declares its dependencies explicitly (the JSON library, the engine, JUnit in `test` scope).
  Its version is the one of the reactor, inherited from the parent `pom.xml` like the other modules.
- The engine must not reference `com.aventura.io`: the dependency goes one way only. A test of the engine
  that fails to compile without the I/O module would be a sign of a leak.
- The demos that load a file (for example a `SceneViewer` menu "Open...") need the I/O artifact, so they never
  go into the engine. **Decided (December 2026):** they live in `aventura-demos`, which depends on `aventura-io`
  (demos → io → engine); see [section 11](#11-open-questions-and-decisions). For now only the `SceneViewer`, in
  the tests of `aventura-demos`, uses it: the dependency is in `test` scope, and the jar of the demos brings
  neither the I/O module nor Gson.
- Continuous checks: `mvn test` at the root must keep passing with the I/O module absent.

**JSON library.** Gson (a single jar, apart from the small `error_prone_annotations` jar it has declared since
2.11: annotations only, unused at run time) is the simplest fit for DTO classes;
Jackson is richer but pulls several jars. Writing a small JSON codec by hand would avoid any dependency
and would make a separate module less necessary, but it is code to write and maintain for a format that is
not Aventura's purpose; the decision is to accept one library, confined to the module.

---

## 7. Changes required in the engine

Small and backward compatible; they are the only engine edits the I/O module needs.

| Change | Where | Why |
|---|---|---|
| A getter for the **local** model matrix (for example `Element.getLocalTransformation()`), and for `hasTransformation` if useful | `Element` | `getTransformation()` returns the accumulated matrix. |
| Remember where a `Texture` came from: its source (a file path, or the URL of a classpath resource, since `Texture(URL)` now exists) and the direction / orientation arguments; the same for the emission, specular and reflection maps, which are `Texture`s | `Texture` (new getters, filled by the file and URL constructors) | A saved file refers to a texture by path, which the writer makes relative to the model file. A texture created programmatically (`new Texture(w, h)`) has no source file: saving it is an error (see [section 10](#10-errors-and-validation)). |
| `Light.getIntensity()`, the intensity without the attenuation at a point, and `ShadowingLight.getShadowingBoxType()` | `Light`, `ShadowingLight` | Phase 3 (the lighting). |
| `getGivenDirection()`: the direction of a light as it was given, not normalized, kept next to the unit vector the engine derives from it | `DirectionalLight`, `SpotLight` | Phase 3 (the lighting): a unit vector normalized again may change in its last bit, the direction given gives back the same unit vector to the bit (section 11). |
| Getters for the constructor parameters of the built-in shapes | `Sphere`, `Box`, `Cylinder`, `Cone`, `ConeFrustum`, `Torus`, `Pyramid`, `Trellis`, `Disc` | Phase 2 only. |
| Optional: a way to set the vertex normals of a loaded element without `calculateNormals()` | existing `Vertex.setNormal()` is enough | Nothing to add if the reader sets them itself. |

No class of the engine gets a dependency on the I/O module or on JSON.

---

## 8. Step-by-step plan

Each step ends with `mvn test` green (engine, and I/O module once it exists).

1. **Baseline.** Run `mvn test` on the engine and check it is green before starting.
2. **Done (December 2026).** **Freeze the format** for phase 1: review [section 4](#4-the-aventura-json-format) and the remaining open
   questions of [section 11](#11-open-questions-and-decisions) (compression, normals, demo location).
3. **Done (December 2026).** **Engine prerequisites** ([section 7](#7-changes-required-in-the-engine)): the local matrix getter, and the
   texture source information. One small commit each, with unit tests.
4. **Done (December 2026).** **Create the module** (a module of the reactor, see [section 6](#6-maven-structure-a-separate-build-target)):
   `aventura-io/pom.xml` (parent `aventura-parent`, depends on `aventura-engine` and on the JSON library, JUnit 4 in
   `test` scope), listed in the `<modules>` of the parent, the empty `com.aventura.io` packages, a first test that
   proves the engine is on the classpath.
5. **Done (December 2026).** **DTOs and interfaces**: `ModelReader`, `ModelWriter`, `ModelIOException`, the DTO classes.
6. **Done (December 2026).** **Writer for phase 1**: element tree, local matrices, vertices, normals, triangles, colors, textures table.
7. **Done (December 2026).** **Reader for phase 1**: the reverse, including the validation of [section 10](#10-errors-and-validation).
8. **Done (December 2026).** **Round-trip tests** ([section 9](#9-testing-strategy)).
9. **Done (December 2026).** **Facade and demo**: `ModelFiles.load(path)` (returns a `ModelDocument`), `ModelFiles.save(document, path,
   options)` and `ModelFiles.save(world, path)` for a new world, and a small program that loads a saved scene
   and renders it (checked by eye, like the other visual programs): *Open...* and *Save...* in the `SceneViewer`
   of `aventura-demos`, which then depends on `aventura-io`. The demo also shows the upgrade
   confirmation of [Versioning policy](#versioning-policy). Done as a *File* menu in the `SceneViewer`: *Open
   model...* (Ctrl+O) adds the model to the *Scene* menu, with a default lighting and a camera computed from its
   bounding box (`SceneViewer.fileScene()`), and shows the warnings of the reader; *Save model...* (Ctrl+Shift+S)
   saves the `World` of the scene shown, asks before an upgrade (a dialog) and keeps a `.bak`. `TestSceneFiles`
   checks the round trip of scenes of the documentation, pixel for pixel.
10. **Done (December 2026).** **Documentation**: update `README.md` (build, usage), [DESIGN.md](DESIGN.md) (package table, the
    "Assets" line of the limitations, the roadmap item "Model import OBJ"), and mark the BACKLOG item.
11. **Phase 2**: shape getters, the `shape` entry, a type registry, tests that a shape written as parameters
    gives the same geometry as the raw round trip.
12. **Done (December 2026).** **Phase 3**: the scene (format 1.1, section 4), in five steps, each with `mvn test` green:
    1. **Done (December 2026).** **Engine getters**: `Light.getIntensity()` and `ShadowingLight.getShadowingBoxType()`, with unit tests
       (section 7).
    2. **Done (December 2026).** **Atmosphere**: the `atmosphere` entry of `world` (haze, spherical fogs, their switches). Round trip: the 10
       scenes of the documentation with an atmosphere render the same image, pixel for pixel, with it.
    3. **Done (December 2026).** **Lighting**: the four kinds of lights, their colors and intensities, their shadow settings (cast or not, size
       of the map, filter, back-face culling, the box covered, the element covered by its path of indices) and their
       `LightAppearance`. Round trip: the scenes rendered with the lighting read back give the same image (the 19
       scenes of the documentation saved, section 3). The
       `SceneViewer` already saves the lighting of the scene shown and opens a model with its own lighting.
    4. **Done (December 2026).** **Cameras, renderings, shots**: `SceneCamera`, `Lens`, `Rendering` (a named
       `RenderContext`), `Shot`, the default shot, `ModelDocument` with all of them and its `Builder`; the writer
       writes format 1.1, and a file of format 1.0 saved over itself is an upgrade (asked, as section 4 says).
       Round trip: every shot read back renders the image of the shot written (18 of the 19 scenes of the
       documentation saved whole, section 3).
    5. **Done (December 2026).** **The `SceneViewer`**: *Save model* writes the scene shown
       (`SceneViewer.sceneDocument()`): the World, its lighting (since step 3), and the default shot, the camera
       where the mouse left it with its lens, and the rendering options of the menus. Saved again, a file keeps its
       other shots, cameras and renderings: the shot shown takes the names of the default shot of the file and
       replaces it, and a shot that named its camera or its rendering now names the new ones. *Open model* shows the
       default shot of the file (or its first one), 800 pixels wide, with its lighting and its atmosphere
       (`SceneViewer.fileScene(ModelDocument)`), so that a scene opened again is the scene saved, pixel for pixel
       (`TempleRuins` with its camera and its near plane at 0.10); a file without shot is still seen from a camera
       computed from its bounding box. The viewer turns its camera with Z up: the up vector of a camera of the file
       is not used. The documentation (README, DESIGN, this document, the BACKLOG).
13. **Phase 4** (optional): OBJ reader and writer (**done**, December 2026), then glTF 2.0 (`.gltf` / `.glb`), in the same registry (see [section 11](#11-open-questions-and-decisions) for the order).

**Order decided (December 2026):** phase 3 (the camera, its perspective to be discussed first, the lights, the
atmosphere) comes before phase 2. Phase 3 completes what a file keeps, which a scene opened again visibly lacks
(its camera, its near plane, its shadows, its haze); phase 2 only makes the files smaller and more readable, for the
same image.

---

## 9. Testing strategy

Unit tests only (JUnit 4, headless, as everywhere in the project). *Implemented (December 2026)*: the round trips
in `TestJsonRoundTrip` (a world that uses every entry of the format, every built-in shape, the second write
identical to the first, the render identical pixel for pixel, a folder moved with its textures), the reader in
`TestJsonModelReader` (files written by hand, every refusal and warning), the writer in `TestJsonModelWriter`, the
DTOs in `TestDtoJson`. The geometric round trip below is covered by the render comparison, which goes through the
whole pipeline.

- **Round trip, structural**: build a hierarchy with several levels, non-trivial matrices (scale, rotation,
  translation combined), colors and a textured triangle; write, read, and compare names, tree shape,
  local matrices, vertex and triangle counts, colors and texture references.
- **Round trip, geometric**: after `worldProject()` on the original and on the reloaded world, the **world
  positions and world normals of every vertex are equal**. This also checks the S → R → T order and the
  parent-first composition.
- **Every built-in shape**: write and reload a `Sphere`, `Box`, `Cylinder`, `Cone`, `ConeFrustum`, `Torus`,
  `Pyramid`, `Trellis`, `Disc`, and compare.
- **Render comparison**: render the original and the reloaded scene off-screen with `ImageView` and compare
  the pixels, as the rendering-type tests already do.
- **Stability**: write the reloaded world again and check the two files are identical (a stable output is
  also what makes the files diff well in Git).
- **Errors**: one test per case of [section 10](#10-errors-and-validation).
- **Reading and rewriting older versions**: a file of an older version loads (the document reports its version);
  saving it over itself with each policy: `REFUSE` throws and leaves the file byte for byte unchanged, `ASK` with
  a confirmation that answers `false` refuses, `ASK` with no confirmation registered refuses, `ASK` answering
  `true` and `UPGRADE` rewrite in the current version, `keepBackup` leaves the `.bak` copy; saving to another
  path never asks; a file with a newer minor asks before dropping the unknown fields.
- **Signature and version**: a file without the signature, with another one, or with a malformed version is
  refused; a file with a higher major is refused with the supported versions in the message; a file of the same
  major with a higher minor and unknown extra fields is read; the writer's first two entries are `format` and
  `version`.
- **Relative texture paths**: save a model in a temporary folder next to a copy of a small texture, check the
  stored path is relative with `/` separators, then load it with a different working directory and check the
  texture is found; move the whole folder and load again.
- The textures of the demos are resources of `aventura-demos`; the I/O module tests use a tiny generated image
  rather than the large ones.

---

## 10. Errors and validation

The reader throws `ModelIOException` (with the position in the file when the JSON library gives it) for:

- malformed JSON (parsed strictly: no comments, no trailing comma), a value of the wrong type (a text where a
  number is expected), or a missing required field (`format`, `version`, `world`, `pos` of a vertex, `path` of a
  map, `map` of a reflection...);
- a missing or different `format` signature (the file is not an Aventura 3D model), a `version` that is not
  of the form `major.minor`, or a `major` newer than the reader supports (the message names the file's
  version and the versions the reader supports); see [Versioning policy](#versioning-policy);
- a triangle index outside the vertex list, a matrix that does not have 16 numbers, a vertex without three
  coordinates, a number that is not finite, a color that is not `#RRGGBB` or `#RRGGBBAA`, an unknown wrap mode, a
  direction or orientation out of its values;
- a reference to an unknown texture id, or a texture file that cannot be loaded from the path resolved against
  the model file (wrapping the engine's `TextureLoadException`; the message names the model file, the relative
  path and the resolved path);
- an unknown shape `type` (phase 2).

Every message starts with the file (or "the stream") and says where the problem is, the element given by its path
from the root: `model.av3d: element 'building1' > 'window2', triangle 12: vertex index 40 out of range (0 to 35)`.

The reader **warns** (`ModelDocument.getWarnings()`), without refusing the file, for: a file of a newer minor
version; an entry the DTOs have no place for (with its path, `world.elements[0].colour`); an element whose normals
had to be computed again because a triangle uses a vertex without normal.

The **writer** throws `ModelUpgradeRefusedException` when the upgrade of an older (or newer-minor) file over
itself is refused, and `ModelIOException` for a texture that has no source file (created programmatically) or
that was read from a URL that is not a file, unless the option `writeComputedMaps()` writes it next to the model,
for a texture whose path cannot be made relative to the model file (for example another drive on Windows; a
resource of the classpath is accepted when it is a file, as when the application runs from its classes), and for a
value JSON cannot write (NaN, infinity); nothing is
written silently with a path that would not read back, and a refused save leaves the file untouched. A model file
whose folder does not exist is refused with a `NoSuchFileException` that names the folder (the writer does not
create folders, as a "Save" usually does not).

Unknown **extra** fields are ignored (with a warning), so that a newer writer's optional additions do not break an
older reader. A cycle cannot occur since the tree is written as nested objects.

---

## 11. Open questions and decisions

**Decided**

- Textures are **not embedded**: they are referenced by a path **relative to the model file**, written with `/`.
  A texture without a source file is refused, unless `SaveOptions.writeComputedMaps()` writes it as a PNG image next
  to the model (decided December 2026: the demos rely on computed textures).
- Every file carries the signature **`AVENTURA3D`** and a format version **`major.minor`**, starting at `1.0`
  ([versioning policy](#versioning-policy)).
- Older files are **read by default**; **rewriting** one over itself in the current version needs an explicit
  choice from the application (policy `ASK` by default, which refuses when nobody can be asked), never a
  silent conversion.
- The file extension is **`.av3d`** (JSON text inside). An editor needs to be told it is JSON (file
  association) to colorize it; the content, not the extension, tells the reader what to parse.
- The I/O module is a **separate Maven module**, `aventura-io`, third module of the reactor next to `aventura-engine` and `aventura-demos` ([section 6](#6-maven-structure-a-separate-build-target)). It was first planned as a sibling folder with its own build; the reactor replaced that.
- "**Aventura 3D**" is the name of the product (documentation, window titles). The code keeps the name
  Aventura: the Maven coordinates (`com.aventura:aventura`, `com.aventura:aventura-io`) and the packages
  (`com.aventura`, `com.aventura.io`) do not change.
- **Compression (decided December 2026): optional gzip, from phase 1.** `java.util.zip` is in the JDK, so it
  costs no dependency and a few lines, and a JSON full of floats compresses well (a `Trellis` landscape, or the
  36,000 triangles of `GearboxShowcase`, would otherwise make files of several MB). The reader detects gzip by its
  first two bytes (`1F 8B`), not by the extension; the writer compresses only on request (`SaveOptions`, or a name
  ending in `.av3d.gz`), so that a file stays a readable text by default. Gzip is only a wrapper: the format inside
  and its version are the same.
- **Normals (decided December 2026): always written, recomputed only when absent.** The normals cannot always be
  computed back: the shapes of `GearboxShowcase` give exact normals with their vertices, and `calculateNormals()`
  would give averaged ones, which change the image (sharp edges, smooth shading). Storing them makes the round trip
  exact, which is the oracle of the tests ([section 9](#9-testing-strategy)). The `faceNormal` flag of the
  triangles is written too. A file without normals (written by hand, converted by another tool) is still read: an element without any normal gets them computed (`calculateNormals()`), and so does,
  with a warning, an element where a triangle shaded with the normals of its vertices (not `faceNormal`) uses a
  vertex without normal. A vertex without normal that no such triangle uses is kept as it is (`ConeFrustum` keeps
  an unused summit). The extra size (about half of the data of the
  vertices) is mostly absorbed by gzip, and removed for the built-in shapes by phase 2.
- **The demos that open a file (decided December 2026): in `aventura-demos`, which depends on `aventura-io`.**
  The `SceneViewer` (in the tests of `aventura-demos`) gets *Open...* and *Save...*; the scenes of the demos
  whose textures are image files can be saved as `.av3d` files and serve as round-trip cases (deep trees, textures,
  maps; `TestSceneFiles`). The scenes with textures computed texel by texel (`TempleRuins`, the metals) are refused
  for now (see [section 3](#3-scope-and-phases)). `mvn exec:java` works as for the other demos, and the dependencies go one
  way: demos → io → engine. The price: the demos jar would bring Gson with it (for now the dependency is in
  `test` scope, since only the `SceneViewer` uses it); the engine stays free of any dependency, which is the rule
  that matters. (Rejected: a `ModelViewer` in the tests of `aventura-io`, a second
  place for demos with its own `exec` set-up.)

- **Phase 3: cameras, renderings and shots (decided December 2026).** The model of the engine allows several
  cameras on a scene (two displays side by side, from different points of view, one frustum and one orthographic),
  each with its own `PerspectiveContext`, and several `RenderContext` for the same camera (a rich rendering for a
  still image, a cheaper one while the camera moves). The file therefore holds **named lists**, `cameras` (each with
  its lens) and `renderings`, and **shots** that combine a camera and a rendering, with a `defaultShot` (format 1.1,
  section 4). In the API: `SceneCamera` (name, eye, point of interest, up, `Lens`; `toCamera()`,
  `getLens().toPerspectiveContext(pixelWidth)`), `Rendering` (a name and a frozen copy of a `RenderContext`: a
  label, not an object of the engine as the `Lighting` is), `Shot` (name, camera, rendering). A `ModelDocument` is
  made with a builder (`ModelDocument.builder(world).lighting(...).shot(...).defaultShot(...).build()`; a shot
  brings its camera and its rendering; `toBuilder()` starts from a document read, its source kept). The word *view* is kept out of the module, since `com.aventura.view` already has `GUIView`,
  `ImageView`, `SwingView`, `MapView`. The `Lighting` stays single for now (one scene, one lighting); several
  lightings (day and night) would follow the same pattern of a named list, as a minor version.
- **The perspective with the camera (decided December 2026): the lens is saved, not the screen.** The camera of
  phase 3 holds its lens (type of projection, bounds of the view plane, near and far distances); the size of the
  image in pixels, the pixels per unit and the resize mode stay the choice of the application, which knows its
  window. Why the lens belongs to the scene: a camera without its field of view and its near and far planes does not
  give the same view back: a model of `UrbanScape` opened in the `SceneViewer` (December 2026), with a near plane at a
  tenth of the distance of the camera, lost the walls the camera came close to much sooner than the original scene,
  whose near plane is at 1 (fixed since in `SceneViewer.fileScene()`: the near plane is in proportion to the size
  of the model). That fix does not hold for every scene: `TempleRuins` opened from a file has a bounding box of
  9,000 × 9,000 m (the sea goes to the horizon) around an island of some fifty meters, so the camera framed on the
  box starts 32 km away with a near plane at 318 m, against 0.10 m in the original scene, and the island goes behind
  the near plane as soon as the camera comes close to it. No rule drawn from the geometry alone can tell that the
  subject is the island and not the sea: only the camera of the scene knows it. Solved by phase 3: a scene saved
  from the `SceneViewer` holds its camera and its lens, and opens again with its near plane at 0.10 (step 5).
- **The rendering settings in the file (decided December 2026).** Section 1 first left the `RenderContext` out, as
  "how to draw". But a named rendering setting tells how the author wants the scene to be seen, which is part of
  the content: it is saved, without what depends on the machine (the number of rendering threads, the optimizations
  of the execution). See the open question on the `RenderContext` below.
- **Two getters in the engine for phase 3 (decided December 2026)**: `Light.getIntensity()` (the intensity of a
  light without the attenuation at a point: `getIntensity(point)` of a point or spot light attenuates it with the
  distance) and `ShadowingLight.getShadowingBoxType()`. A few lines each, backward compatible, like
  `Element.getLocalTransformation()` for phase 1 (section 7).

- **The direction of a light as it was given (decided December 2026).** The engine normalized the direction of a
  directional or spot light when it was given, and kept only the unit vector. Written to the bit and read back, it
  was normalized again, and a unit vector normalized in float arithmetic may change by one unit in the last place
  (its computed length is not exactly 1): 3 scenes of the documentation differed by a few pixels at the edges of
  the shadows. Two other ways were set aside: a writer that searches near the unit vector for one that the engine
  normalizes back to the same bits (about 1% of the directions have none), and a guard that keeps a vector already
  unit as it is given (a change of the normalization). `DirectionalLight` and `SpotLight` now keep the direction as
  it was given next to the unit vector (`getGivenDirection()`, section 7): the file holds it, the reader gives it
  back to the engine, which derives the same unit vector from the same numbers. The rendering does not change, and
  the file shows the direction of the program (`[0.4, 0.8, -0.7]`).

**Still open**

- **What the `RenderContext` mixes.** It holds options of very different kinds: what the scene looks like (the
  rendering type, the shadows, the textures, the halos of the lights, the atmosphere, the sharp edges), what depends
  on the machine (the number of rendering threads) and debug aids (the landmarks, the normals). Phase 3 saves the
  first kind only. A later design might split it, between the look of the scene and the settings of the machine
  (BACKLOG §5).
- **glTF 2.0 after OBJ (OBJ is done).** The earlier analysis of the geometry module recommended glTF as *the* standard format. The decision taken here is that the Aventura format comes first (it holds everything), and that glTF and OBJ come in phase 4. Proposal: OBJ first (a day of work, a good test of the reader/writer registry with a second format), then glTF (`.glb` first, since it is a single file; `.gltf` with external textures follows the same relative-path rule as `.av3d`). To be confirmed when phase 1 is done.
- **Ids.** `Element` ids are assigned by a static counter and are not stable between runs; they are not
  written, and the names (with the id suffix the constructor adds) are written as plain text.
