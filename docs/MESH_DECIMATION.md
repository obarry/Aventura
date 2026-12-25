# Aventura — Decimating a Mesh

Study of the reduction of the number of triangles of a model: why, with which algorithm, and where the feature
should live so that the engine and its API stay generic.
Status: **study, nothing implemented**. Tracked in [BACKLOG.md §9](BACKLOG.md#9-reading-and-writing-3d-model-files).
Written in December 2026 against the code of the `feature/model-file-io` branch (OBJ and STL readers in place),
after opening a one-million-triangle OBJ in the `SceneViewer`. The measures come from a throwaway prototype
(vertex clustering, about 200 lines, not in the repository), run in a cloud sandbox with two cores: the figures
show the orders of magnitude and the shape of the curves, not the times of a laptop.

## Contents

1. [The problem](#1-the-problem)
2. [What the prototype measured](#2-what-the-prototype-measured)
3. [The algorithms](#3-the-algorithms)
4. [What is specific to the Aventura model](#4-what-is-specific-to-the-aventura-model)
5. [Where the feature can live](#5-where-the-feature-can-live)
6. [Proposed design](#6-proposed-design)
7. [Step-by-step plan](#7-step-by-step-plan)
8. [Testing strategy](#8-testing-strategy)
9. [Risks and limits](#9-risks-and-limits)
10. [Open questions](#10-open-questions)

---

## 1. The problem

`monkey.obj` is the Blender monkey (Suzanne) subdivided five times: **1,007,616 triangles** in a single `Element`,
504,482 vertices. At 800 × 450 pixels it shows **34,198 pixels**: about **97% of its triangles cover no pixel at all**,
and each of them still pays for the projection, the sort and the binning into bands before the rasterizer finds out
(the early rejection of the triangles without a pixel center, audit R4, is done, but it comes after those stages).

| Scene | Triangles | Elements |
|---|---|---|
| `UrbanScape` | 8,912 | |
| `GearboxShowcase` | about 36,500 | the largest 7,384 |
| `TempleRuins` | 56,676 | 753 |
| a 30,000 triangle textured figure (Renderpeople, see §2) | 30,004 | 1 |
| **`monkey.obj`** | **1,007,616** | **1** |

The monkey is 18 times the largest demo. The cost of an image is linear in the number of triangles, about
**1.1 to 1.4 µs per triangle with shadows and about 0.9 µs without** in the measures below (plus a fixed part of 10 to 20 ms):

| Triangles | Image, with shadows | Rate |
|---|---|---|
| 1,000,000 | 1.3 to 1.5 s | 0.7 image per second |
| 160,000 | about 0.2 s | 5 per second |
| 45,000 | about 0.06 s | 17 per second |
| 12,000 | about 0.03 s | 30 per second |

The image is slow because of the *triangles* more than of the pixels (the profile of the monkey shows the time in the projection, the sort and the binning; a smaller window would help little).
Two ways to act: make a triangle cheaper (engine work: parallel sort and binning, see the performance audit), or
**send fewer triangles**, which is this study. The two add up. The second is the only one that also helps the
memory, the shadow pass and the loading.

## 2. What the prototype measured

The prototype is a **vertex clustering**: a uniform grid is laid over the bounding box; every vertex falls in a cell;
each cell becomes one vertex, placed where a *quadric* (the sum of the squared distances to the planes of the
triangles around) is smallest, and kept near the mean if the cell is flat; triangles whose corners fall in less than
three cells disappear; the normals are recomputed from the simplified surface. The grid is given as the number of cells
along the longest side of the box.

| Grid | Triangles | Vertices | Time to simplify | Displacement, max / rms | Image with shadows | Image without |
|---|---|---|---|---|---|---|
| original | 1,007,616 | 504,482 | | | 1.3 to 1.5 s | 0.9 to 1.3 s |
| 400 | 422,065 (42%) | 210,250 | 0.7 to 0.8 s | 0.41% / 0.09% | 0.46 s | 0.41 s |
| 200 | 159,927 (16%) | 79,726 | 0.7 s | 0.97% / 0.20% | 0.21 s | 0.15 s |
| 100 | 45,411 (4.5%) | 22,622 | 0.3 s | 2.0% / 0.43% | 0.06 s | 0.03 s |
| 50 | 11,873 (1.2%) | 5,899 | 0.5 s | 3.9% / 0.94% | 0.03 s | 0.01 s |

The displacement is the distance from an original vertex to the vertex that replaced it, as a percentage of the
longest side of the box: an indicator, not the Hausdorff distance between the surfaces (§8). The head is about 280
pixels wide in the image, so 1% is about 3 pixels. The times of one run vary by 20% from one run to the next.

<p align="center">
  <img src="images/decimation_monkey.jpg" alt="The monkey at 100%, 42%, 16%, 4.5% and 1.2% of its triangles" width="800"><br/>
  <em>The monkey with all its triangles, then simplified by clustering. At 16% (160,000 triangles, 0.2 s per image)
  the two images cannot be told apart at this size; at 4.5% the eyes start to break; at 1.2% the surface is blotchy.</em>
</p>

What this shows:

- **A model like this one carries ten times more triangles than the image can show.** 16% of the triangles are enough
  for an image at this size, at one seventh of the time. The rule of thumb that comes out: for a uniform reduction,
  a few triangles per visible pixel (160,000 triangles for 34,000 pixels, about 5, is invisible; 45,000, about 1.3,
  shows defects). An adaptive algorithm (§3) needs fewer.
- **Clustering is fast and simple, and its quality falls abruptly** under a limit (the sizes of the details against
  the size of a cell), the details smaller than a cell disappearing or fusing. It is a good first tool, not the last.
- **The result must be a new mesh**, not a flag on the old one: the benefit is in memory, geometry, sort, shadows,
  and everything downstream.

The second test is a model that is already light. The 30,000 triangle figure of the Renderpeople scan (UV mapped,
one 2k texture):

<p align="center">
  <img src="images/decimation_textured.jpg" alt="A textured figure at 100%, 61%, 30% and 9% of its triangles" width="800"><br/>
  <em>The textured figure, simplified by clustering: 61% is correct, 30% damages the face and the folder, 9% is
  unusable. The details are in the texture, which the simplified triangles stretch.</em>
</p>

- It is not worth simplifying: the image takes 30 to 90 ms. The point of the test is the **texture**: an asset made to
  be seen with its texture over few triangles loses its face as soon as triangles are merged without regard for
  the UV coordinates. **Textured models need a UV-aware algorithm, or are left alone** (§4).

## 3. The algorithms

| Algorithm | Principle | Quality | Speed | What it asks of the model |
|---|---|---|---|---|
| **Vertex clustering** (Rossignac and Borrel, 1993; with a quadric: Lindstrom, 2000) | A grid; the vertices of a cell are merged | Medium; falls abruptly; may change the topology (thin parts vanish, edges become non-manifold) | **Linear, under a second per million triangles** (measured), easy to run by Elements in parallel, can be done **in one pass over the file** | Nothing: positions and triangles |
| **Edge collapse with quadrics** (Garland and Heckbert, 1997; with attributes: 1998, Hoppe 1999) | Repeatedly merge the two ends of the cheapest edge, the cost being the quadric error of the new position, in a priority queue | **Good**: spends the triangles where the surface bends; keeps the borders and the seams with penalties | `n log n`, several seconds to a minute per million triangles in Java (**not measured**), sequential by nature | Connectivity (edges and their two faces) |
| **Progressive meshes** (Hoppe, 1996) | The same collapses, recorded, to rebuild any level by splitting | As edge collapse, any level from one file | As edge collapse, plus the storage | Same; worth it only for a continuous LOD, which a CPU renderer of this size does not need |
| **Meshoptimizer-like simplifier** (Zeux) | Edge collapse on a compact structure, with an error limit and a "sloppy" grid mode | Good | Fast (C++) | An existing library, not available as a dependency (the engine has no runtime dependencies) |

The choice is **two algorithms, for two jobs**: the vertex clustering first (§7 step 1, a working prototype exists, no
connectivity to build), the edge collapse with quadrics second, for the models that must go below 10% or have
textures. The first is a **tolerance** (the size of the cell is an error in world units), the second a
**count** (a target of triangles); the API offers both (§6).

## 4. What is specific to the Aventura model

The model has features that decide the algorithms, found by reading the engine and by the two tests above.

- **The texture coordinates belong to the triangle, not to the vertex.** `Triangle.setTexture(texture, t1, t2, t3)`
  keeps one coordinate per corner. The seams of a UV map therefore cost nothing in the data (a vertex shared by two
  triangles may have different coordinates in each). For **clustering** this is helpful: every surviving triangle keeps
  its own corners' coordinates. It is also what stretched the face of the figure above: nothing tells the simplifier
  that the texture must stay mapped. For the **edge collapse**, the cost of a collapse must include the texture
  distance, and the collapses across a seam (two triangles with different coordinates at the same vertex) must be
  forbidden or priced high.
- **The material belongs to the `Element`** (color, specular data, maps), and a triangle may carry a texture of its
  own. Merging must never join triangles of two Elements, nor of two textures: the **Element is the unit** of
  simplification, as it is for the batches of the geometry stage (`ElementBatches`).
- **The `closed` flag of an `Element`** (`setClosing(true)`) turns on the culling of back faces in the main pass and in
  the shadow pass. A clustering can open a closed mesh (a hole where a thin part vanished). After simplifying, the
  result is tested again (`MeshTopology.closeIfWatertight()`, written for the readers) and the flag is set from
  the result, never inherited.
- **The vertices belong to the `Element`** (`addVertex()`), the normals to the vertices, and the flat shading is
  obtained with `Triangle.setTriangleNormal(true)`. A mesh read from a file with flat faces (STL, a flat shaded
  OBJ) has no smooth normals: the simplified surface gets **smooth normals computed from its own geometry**
  (area weighted, as in the prototype), which is what makes it look like the original; a sharp edge would need an
  angle threshold (to decide in step 1, see §10).
- **One `Element` is one batch, so one thread, in the geometry stage.** The 16-Element split of the monkey cut that
  stage from 472 to 178 ms with two threads. A decimation that returns a mesh in **several Elements by region**
  (a by-product of clustering, whose cells are regions) helps the threads and the future frustum culling (R1).
- **The writers already exist.** A simplified mesh is saved with `ModelFiles.save()` as `.av3d`, `.obj` or `.stl`:
  an offline tool needs no new format.
- **The readers stay faithful.** What `ModelFiles.load()` returns is what the file holds; the round trip tests
  depend on it. Simplification is never implicit.

## 5. Where the feature can live

Four places, which are not exclusive, from the least to the most intrusive for the engine.

| | A. A library operation | B. An option of loading | C. An offline tool | D. A level of detail at run time |
|---|---|---|---|---|
| What | `Element` in, simplified `Element` out | `ModelFiles.load(path, options)` simplifies after reading | A command: `in.stl` to `out.av3d`, simplified | An Element that holds several versions and shows one, from its size on the screen |
| Touches the engine | No (a new package, nothing in the render path) | No | No | **Yes**: a node of the tree, and a choice at each image |
| Cost at use | Paid by the caller | Paid at each load (0.3 to 1 s per million triangles, then the full model sits in memory for a moment) | **Paid once**, with a slow, good algorithm | Free (the levels exist) |
| Quality | Whatever the algorithm gives | Fast algorithm only (a user waits) | **The best** (edge collapse, UV aware, checked by eye) | That of the levels |
| Reproducible, versioned | n/a | No (depends on the options of the caller) | **Yes**, the result is a file | The levels are files or are built at the start |
| One model, several uses | Yes | One setting per load | One file per setting | **Yes**, all the settings at once |
| Good for | The three others, and the tests | A viewer that opens what it is given (`SceneViewer`) | The assets of a scene, scans, CAD | Large scenes: far trees and columns (`TempleRuins`) |

**The recommendation is the combination, built bottom-up**: A is the heart (one tested operation, nothing else knows
the algorithms); B and C are two thin ways to call it (a parameter of the load, a command line), both **outside the
engine**; D is the only engine feature, comes last, and does not know how a level was made. This is the answer to
the generic API: **the engine learns nothing about decimation**. `RenderEngine` and `RenderContext` get no
`setDecimation()`. At most they learn one thing, in D: *an element may stand for one of several others*.

Two ideas that do not help here, for the record: **a smaller image while the mouse moves** (the cost is mostly in the
triangles, and 97% of the triangles of the monkey have no pixel), and **simplifying only the shadow
pass** (a coarse proxy for the shadow casters: a possible later gain of the shadow stage, but with the risks of
self-shadowing seen in the audit, R9).

## 6. Proposed design

Sketches to discuss, not code that exists. The package name is to be chosen (`com.aventura.model.simplify`, next to
`model.world`).

### The operation

```java
/** A simplification of an Element: pure (the Element given is not changed) and deterministic. */
public interface MeshSimplifier {
    /** @return a new Element with the geometry reduced, the material of the original, and a report */
    SimplifiedElement simplify(Element element, SimplifyOptions options);
}

public record SimplifyOptions(
    float maxError,          // world units: the size of a cell; 0 = not used
    int maxTriangles,        // target count; 0 = not used (the algorithm decides how it gets there)
    boolean keepBorders,     // do not move the boundary of an open mesh (default true)
    boolean keepTextureSeams,
    float creaseAngle) { }   // radians: the edges sharper than this stay sharp when the normals are recomputed

public record SimplifiedElement(Element element, int trianglesBefore, int trianglesAfter, float maxDisplacement) { }
```

Two implementations: `VertexClustering` (tolerance, step 1) and `QuadricEdgeCollapse` (count, step 4). The
caller picks one (`SimplifyOptions.maxError` selects the first, `maxTriangles` the second), or asks for `auto`.
`World` and tree versions (`simplify(World, options)`) walk the tree and simplify every leaf Element, one by one, in
parallel (the Elements are independent).

### The load

```java
ModelDocument doc = ModelFiles.load(path);                                  // as the file is: unchanged
ModelDocument doc = ModelFiles.load(path, LoadOptions.simplified(150_000)); // then simplified, with a warning in the document
```

`LoadOptions` holds data only; `ModelFiles` calls the operation after the reader. The result's warnings say
what was done ("1,007,616 triangles reduced to 159,927; displacement at most 0.9% of the size"). The readers are
not changed.

In the `SceneViewer` the first use is a message after a load of more than about 300,000 triangles, offering the
choice (keep / reduce), and an item in the menu to do it later. The Statistics window already shows the count.

### The tool

A `main` class in `aventura-io` (`com.aventura.io.tool`), no new module:

```
java -cp aventura-io.jar;aventura-engine.jar;gson.jar com.aventura.io.tool.ModelTool monkey.stl monkey_160k.av3d --max-triangles 160000
```

It reads any format, simplifies, writes any format (so it also converts), prints the report, and refuses to overwrite
its input. The same code as the load option; the tool adds the slower algorithm and the output names.

### The level of detail (the engine part, later)

```java
Element tree = new LevelOfDetail("monkey")
    .addLevel(full,   200f)      // shown while the radius of its sphere on the screen is at least 200 pixels
    .addLevel(medium,  60f)      // from 60 pixels
    .addLevel(coarse,   0f);     // below
```

A node that holds alternative children and, at each image, **shows exactly one**, chosen by the **radius of its
bounding sphere on the screen, in pixels** (the same sphere as the frustum culling R1, so R1 comes first). The others
are skipped entirely: not projected, not sorted. The rule that chooses is a small interface (`LodSelector`),
with a threshold table by default and a hysteresis (a margin on the switching sizes, so that an Element at the
limit does not flicker between two levels). The levels are made by the operation above, at the start of the application
or by the tool. Two cautions: the shadow pass must use a **fixed** level (a shadow that follows the level of the camera
would jump), and an animated Element (a rotating gear) must switch all its parts together.

## 7. Step-by-step plan

| Step | Content | Effort | Why this order |
|---|---|---|---|
| 1 | `MeshSimplifier`, `SimplifyOptions`, `VertexClustering` (the prototype, cleaned up: arrays instead of boxed maps, one pass counting the cells for `maxTriangles`, flags set from the result, a region split optional); the tests of §8 | M | The core, with no connectivity to build; shared by everything after |
| 2 | `ModelTool` (command line) in `aventura-io`, documented in `MODEL_FILE_IO.md` | S | Gives the first real use: prepare an asset once |
| 3 | `LoadOptions` and the `SceneViewer` message / menu item | S | The case that triggered this study |
| 4 | `QuadricEdgeCollapse`: connectivity (half-edges, boundary), priority queue, borders, texture seams in the cost | L | The quality below 10%, and the textured models |
| 5 | `LevelOfDetail` in the engine, with the bounding spheres of R1; the `TempleRuins` trees as the first case | L | The only change to the engine, and it pays only with many Elements; after R1 |

Steps 1 to 3 can be done in a few small commits and are useful on their own. Step 4 is independent of 5.

## 8. Testing strategy

The oracle is **the geometry itself**, not an image:

- **Identity**: a target equal to the size of the mesh (or a cell smaller than any edge) returns the same triangles.
- **Bounds**: the vertices of the result are within `maxError` (clustering: the diagonal of a cell) of the original
  surface, tested by sampling points of the original and measuring the distance to the result (a two-sided
  Hausdorff distance by brute force on small meshes, `Cube`, `Sphere`, `Torus`).
- **Conservation**: the area and the volume of a closed mesh change by less than a given percentage; the
  orientation of the faces is kept (no flipped triangle: the normals of the result agree with those of the
  original, dot product positive).
- **Topology**: a watertight sphere or torus stays watertight (`MeshTopology.closeIfWatertight()`), or the flag is
  cleared; no triangle with two equal vertices, no duplicated triangle.
- **Attributes**: the color, the specular data and the texture of the Element are those of the original; every
  texture coordinate of the result is one that the original holds for the triangle it comes from.
- **Determinism**: the same input gives the same output, whatever the number of threads (Elements in parallel).
- **A budget test**: 1,000,000 triangles simplified in less than a given time on the build machine (a loose limit,
  to catch a quadratic implementation, not to measure).
- The images of the study (§2) are kept as a **visual check** in `Claude outputs/`, not as a test.

## 9. Risks and limits

- **The quality of the clustering falls quickly** under 5%: the study recommends it as a first tool for 10 to 50%,
  and the edge collapse for the rest.
- **Textures**: see §2. Until step 4, a textured model is not simplified, or only lightly (a warning if the
  reduction is more than 50% on a textured Element).
- **Open meshes**: the borders of an open mesh (the monkey has 1,344 boundary edges) are the first thing a
  clustering eats. `keepBorders` is a cost in step 4; in step 1, a border vertex is not moved.
- **Memory**: a model is read in full before being reduced (the STL of the monkey is 50 MB; the Elements of a million
  triangles take hundreds of MB, **not measured**). Beyond about ten million triangles the clustering must be
  done **while reading** (a `TriangleSink` that the reader fills, as Lindstrom's out-of-core method). The design
  leaves the door open; it is not built now.
- **The result is not the file.** A simplified mesh must never be saved over the original by default; the tool
  refuses, the load option never writes.
- **Animated geometry** (a rebuilt `Trellis`) is not a candidate: a simplified copy would be rebuilt by the
  generator. Only raw meshes (read from a file) are concerned.

## 10. Open questions

1. **Where does the operation live?** In `aventura-engine` (next to `model.world`, usable by the demos and by every
   tool, no render class imports it), or in `aventura-io` (only the file side needs it), or in a new module
   `aventura-mesh`. *Proposal: the engine, in its own package, so that it can be moved out later without
   changing the callers.*
2. **Smooth or crease normals** on the simplified surface: smooth everywhere (the prototype; a cube would look like
   a ball), or smooth under a crease angle (a CAD part). *Proposal: smooth, with `creaseAngle` in the options,
   default 60°.*
3. **A default budget in the `SceneViewer`**: a message above 300,000 triangles, and a target of 150,000 (about
   4 triangles per visible pixel at 800 × 450, which looked identical). To validate on your machine.
4. **How much to invest in step 4?** If the models you will open are scans and CAD parts without textures,
   clustering plus a good tool may be enough for a long time; if they are textured assets, step 4 comes sooner.
5. **The tool as a command line only**, or also a window of the `SceneViewer` ("Save simplified copy...").
6. **Should `ModelDocument.getWarnings()` say it** when a model has more than about 500,000 triangles ("about
   0.7 s per image; see MESH_DECIMATION.md")? It costs a line in each reader and helps whoever opens a scan.
