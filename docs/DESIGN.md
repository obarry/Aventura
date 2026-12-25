# Aventura — Design Overview

> A synthesis of how Aventura is built, for contributors and curious readers.
> For installation and usage, see the [README](../README.md). For an application built on the engine, described
> from its first image to its performance, see [TempleRuins — The Making of a Demo](TEMPLE_RUINS.md).

| | |
|---|---|
| **What** | A software 3D rendering engine: scene API → CPU rasterizer → pixels |
| **Language** | Java 21, JDK only (`java.desktop`), no native code, no GPU |
| **Size** | ~30 k lines of main sources (~130 classes, engine and demos), ~150 test classes (~60 JUnit classes, ~80 visual test programs), ~640 JUnit tests |
| **License** | MIT |
| **Status** | `3.6.0` — stable core, lighting & shadows actively evolving |

## Contents

1. [Design goals](#1-design-goals)
2. [Architecture at a glance](#2-architecture-at-a-glance)
3. [Domain model](#3-domain-model)
4. [The rendering pipeline](#4-the-rendering-pipeline)
5. [Rasterization and fragments](#5-rasterization-and-fragments)
6. [Lighting model](#6-lighting-model)
7. [Shadow mapping](#7-shadow-mapping)
8. [Multithreading](#8-multithreading)
9. [Configuration: the two contexts](#9-configuration-the-two-contexts)
10. [Extension points](#10-extension-points)
11. [Quality and testing](#11-quality-and-testing)
12. [History, limitations and roadmap](#12-history-limitations-and-roadmap)
13. [Contributor conventions](#13-contributor-conventions)

---

## 1. Design goals

```mermaid
mindmap
  root((Aventura))
    Portability
      Pure Java, JDK only
      Runs headless
      Any JVM, any OS
    Clarity
      Readable pipeline, one class per stage
      Math written out, not hidden in a driver
      GPU-like vocabulary: fragment, consumer, clip space
    Reusability
      Standalone math library
      Display-agnostic GUIView
      Same scene, many render settings
    Experimentation
      80 visual test programs
      Debug overlays: axes, normals, light vectors
      Diagnostic statistics per frame
```

Aventura favours **clarity and portability over raw speed**. Every stage a GPU would hide
(transform, clipping test, rasterization, depth test, shading, shadow lookup) is plain Java code
that you can read, step through in a debugger and change.

---

## 2. Architecture at a glance

The code is organised in four layers. Dependencies flow downwards only: the model never knows
about the engine, and the engine only talks to the display through the abstract `GUIView`.

```mermaid
flowchart TB
    subgraph APP["Application layer"]
        DEMO["com.aventura.demo<br/>EarthAndMoon · AventuraDemo · UrbanScape<br/>FractalLandscape · MovingCamera · temple.TempleRuins"]
    end
    subgraph ENGINE["Engine layer"]
        CTX["context<br/>RenderContext · PerspectiveContext"]
        ENG["engine<br/>RenderEngine · TriangleRasterizer · BandRasterizer · ZBuffer<br/>ShadingConsumer · UnlitConsumer · DepthOnlyConsumer"]
    end
    subgraph MODEL["Model layer"]
        WORLD["model.world (+ shape, triangle)<br/>World · Element · Triangle · Vertex"]
        LIGHT["model.light<br/>Lighting · Ambient/Directional/Point/SpotLight"]
        ATMO["model.atmosphere<br/>Atmosphere · Haze · Fog (SphericalFog)"]
        MAT["model.material · model.texture"]
        CAM["model.camera · model.perspective"]
    end
    subgraph FOUND["Foundation layer"]
        MATH["math.vector · math.transform · math.projection<br/>Vector2/3/4 · Matrix2/3/4 · Quaternion"]
        TOOLS["tools<br/>ColorTools · RGBAccumulator · Tracer"]
    end
    VIEW["view<br/>GUIView (abstract) → ImageView → SwingView"]
    subgraph IO["I/O layer (module aventura-io)"]
        FILES["io · io.json<br/>ModelFiles · JsonModelReader/Writer · DTOs"]
    end

    APP --> ENGINE
    APP --> IO
    IO --> MODEL
    APP --> MODEL
    ENGINE --> MODEL
    ENGINE --> VIEW
    MODEL --> FOUND
    ENGINE --> FOUND
```

### Where the code lives

```mermaid
pie showData
    title Lines of code per package (main sources; demo is the aventura-demos module)
    "model" : 10908
    "demo" : 6848
    "math" : 5509
    "engine" : 4394
    "view" : 876
    "context" : 866
    "tools" : 593
```

The code is split into three Maven modules under a parent `pom.xml`: **`aventura-engine`**, every package below
but `demo` and `io`, with no dependency but the JDK; **`aventura-demos`**, the `demo` package (the demo
applications, with their textures as resources of the module), whose tests also hold the visual test programs, the
examples of the cookbooks, `SceneViewer`, `PerfBench` and `DocumentationImages`; and **`aventura-io`**, the `io`
packages (model files), which depend on the engine and on the Gson JSON library. The engine depends on neither of
the two others: the dependencies go one way, demos → io → engine (the demos use the I/O module in their tests only,
for the *File* menu of `SceneViewer`).

| Package | Responsibility |
|---|---|
| `math.vector` | `Vector2/3/4`, `Matrix2/3/4`, `Quaternion` (+ `slerp`), Gauss-Jordan solver, geometry tools |
| `math.transform` | `Translation`, `Rotation`, `Scaling`, composable `Transformation` |
| `math.projection` | Frustum and orthographic projection matrices |
| `model.world` | `World`, hierarchical `Element`, `Triangle`, `Vertex`; built-in shapes and meshes |
| `model.light` | Light types and the `Lighting` system that gathers them |
| `model.atmosphere` | The `Atmosphere` of a world and its phenomena: `Haze`, `Fog` / `SphericalFog` (see §6) |
| `model.material`, `model.texture` | `Material` (`AbstractMaterial`, `SolidMaterial`, `TexturedMaterial`); the maps laid on the surfaces (`SurfaceMap`, image `Texture`) |
| `model.camera`, `model.perspective` | `Camera` / `LookAt`, `FrustumPerspective`, `OrthographicPerspective` |
| `context` | `RenderContext` (how to rasterize) and `PerspectiveContext` (how to project) |
| `engine` | The pipeline itself |
| `view` | `GUIView` abstraction, `ImageView` (GUI-independent double buffer) and `SwingView`; `MapView` (maps of values, displayable in a view) |
| `io`, `io.json`, `io.obj`, `io.stl` (module `aventura-io`) | Model files: `ModelFiles`, `ModelFormats`, the reader and the writer of the Aventura format (`.av3d`) with its DTOs, of the Wavefront OBJ format (`.obj`, `.mtl`) and of the STL format (`.stl`); see [MODEL_FILE_IO.md](MODEL_FILE_IO.md) |

The three `math` packages depend only on the JDK: no tracing, no other package of Aventura. They can be lifted
as they are into another project.

---

## 3. Domain model

A scene is **one `World`** (a tree of `Element`s), seen by **one `Camera`**, lit by **one
`Lighting`** system. A `RenderEngine` ties the four together.

```mermaid
classDiagram
    direction LR
    class World {
      +addElement(Element)
      +build()
      +worldProject()
      backgroundColor
    }
    class Element {
      +addVertex() / addTriangle()
      +addElement(Element)
      +setTransformation(Transformation)
      color, specularExp, isClosed
    }
    class GenerativeElement {
      <<abstract>>
      +generateVertices()*
      +generateTriangles()*
    }
    class Triangle {
      v1, v2, v3
      normal, texture, texVec1..3
    }
    class Vertex {
      pos · worldPos · projPos
      normal · worldNormal
    }
    class Transformation
    class Texture
    World "1" o-- "*" Element : roots
    Element "1" o-- "*" Element : sub-elements
    Element "1" *-- "*" Triangle
    Element "1" *-- "*" Vertex
    Triangle --> "3" Vertex
    Triangle --> "0..1" Texture
    Element --> Transformation : model matrix
    GenerativeElement --|> Element
    Sphere --|> GenerativeElement
    Box --|> GenerativeElement
    Cylinder --|> GenerativeElement
    Cone --|> GenerativeElement
    Torus --|> GenerativeElement
    Trellis --|> GenerativeElement
    Pyramid --|> GenerativeElement
    Disc --|> GenerativeElement
```

### The scene graph

Elements nest. Each one carries a **model matrix** (scale → rotate → translate) relative to its
parent, and the world position of a vertex is the product of the matrices down its branch:

```
worldPos = M(L0) · M(L1) · … · M(Ln) · localPos        with  M = T · R · S
```

```mermaid
flowchart LR
    W((World)) --> B1[Building 1]
    W --> B2[Building 2]
    W --> F[Floor · Trellis]
    B1 --> L1[Level 1]
    B1 --> L2[Level 2]
    L1 --> W1[Window]
    L1 --> W2[Window]
    L2 --> W3[Window]
    classDef leaf fill:#e8f1fb,stroke:#4a7ab8;
    class W1,W2,W3,F leaf;
```

*Example taken from the `UrbanScape` demo: building → floors → windows, three levels deep.*

**Colour resolution** follows the same tree, lowest level wins: `Triangle` colour ›
`Element` colour › parent `Element` colour › `World` colour.

### Lights

```mermaid
classDiagram
    direction TB
    class Light {
      <<abstract>>
      color, intensity, enabled
      +setEnabled(boolean)
      +getLightVectorAtPoint(p)*
      +getIntensity(p)*
      +sample(p, LightSample)
      +getLightColorAtPoint(p)
    }
    class ShadowingLight {
      <<abstract>>
      camera_light, shadow map
      +initShadowing(...)
      +generateShadowMap(World)
      +shadowFactorAt(pos, normal)
    }
    class Lighting {
      0..1 ambient
      * directional
      * point / spot
      +accumulateAmbient()
      +accumulateContribution()
    }
    Light <|-- AmbientLight
    Light <|-- ShadowingLight
    ShadowingLight <|-- DirectionalLight
    ShadowingLight <|-- PointLight
    PointLight <|-- SpotLight
    Lighting o-- Light
```

---

## 4. The rendering pipeline

### Coordinate spaces

Every vertex travels through the classic chain of spaces. Aventura uses **homogeneous `Vector4`**
throughout (`w = 1` for points, `w = 0` for directions) and a **Z-up** world convention.

```mermaid
flowchart LR
    A["Local / Element<br/>space"] -- "Model matrix<br/>(T·R·S, per Element)" --> B["World<br/>space"]
    B -- "View matrix<br/>(Camera LookAt)" --> C["Camera<br/>space"]
    C -- "Projection<br/>(frustum / ortho)" --> D["Clip<br/>space"]
    D -- "÷ w" --> E["NDC<br/>[-1, 1]"]
    E -- "× pixels per unit" --> F["Screen<br/>pixels"]
    style B fill:#fff4d6,stroke:#c9a227
    style F fill:#e3f4e1,stroke:#4a9a45
```

Two engine classes own this maths:

| Class | Role |
|---|---|
| `ViewProjection` | Pure `P · V` projector, refreshed once per frame from the **current** camera matrix and perspective projection (so camera moves and perspective changes such as a zoom are both picked up). Also reused by shadow lookup and debug-vector drawing. |
| `ElementTransform` | Per-element `P · V · M` plus the **normal matrix**: a `Matrix3`, the inverse transpose `(M₃ᵀ)⁻¹` of the 3x3 part of `M` (the rotation itself for a rotation; correct normals under non-uniform scaling; no translation, since a normal is a direction), computed as `cofactors(M₃) / det(M₃)`. `setModel()` computes everything atomically. |

### One frame, step by step

```mermaid
sequenceDiagram
    autonumber
    participant App
    participant RE as RenderEngine
    participant W as World
    participant SL as ShadowingLight(s)
    participant ET as ElementTransform
    participant TR as TriangleRasterizer
    participant SC as ShadingConsumer / UnlitConsumer
    participant V as GUIView

    App->>RE: render()
    RE->>RE: viewProjection.refresh()
    RE->>W: worldProject()
    RE->>V: initView() · background gradient · clear Z-buffer
    opt shadows enabled (FLAT, INTERPOLATE)
        loop each shadowing light
            RE->>SL: initShadowing(perspective, camera, world)
            RE->>SL: generateShadowMap(world)
        end
    end
    loop each Element (recursive)
        RE->>ET: setModel(M) · transformElement(e)
        loop each Triangle
            RE->>RE: frustum test · back-face culling
            RE->>TR: rasterize(t, normals, texCoords, consumer)
            loop each covered pixel passing Z-test
                TR->>SC: consume(fragment)
                SC->>V: drawPixel(x, y, color)
            end
        end
    end
    opt atmosphere enabled and defined by the World
        RE->>V: haze, then fogs (AtmosphereRenderer)
    end
    RE->>V: overlays (axes, normals, light vectors)
    RE->>V: renderView()  (swap buffers)
    RE-->>App: Z-buffer as MapView
```

### Triangle triage

Before any pixel is produced, each triangle goes through cheap rejection tests:

```mermaid
flowchart TD
    T[Triangle] --> Q1{In view<br/>frustum?}
    Q1 -- no --> OUT[Skip · count nbt_out]
    Q1 -- yes --> Q2{Rendering type<br/>= LINE?}
    Q2 -- yes --> WF[Draw 3 edges<br/>ScreenLineRenderer]
    Q2 -- no --> Q3{Back-face culling on<br/>AND element closed<br/>AND facing away?}
    Q3 -- yes --> BF[Skip · count nbt_bf]
    Q3 -- no --> Q4{Rendering type}
    Q4 -- MONOCHROME / UNLIT --> U1[No normal<br/>UnlitConsumer]
    Q4 -- FLAT --> N1[Face normal ×3]
    Q4 -- INTERPOLATE --> N2[Vertex normals<br/>unless triangle-level normal]
    N1 --> MAT[Resolve Material<br/>Solid or Textured]
    N2 --> MAT
    U1 --> RAST
    MAT --> RAST[TriangleRasterizer.rasterize]
    RAST --> EDG[MONOCHROME, or lines on:<br/>depth-tested edges<br/>all, or sharp + silhouettes]
```

---

## 5. Rasterization and fragments

The 2026 refactoring split the old monolithic `Rasterizer` into a **pure geometric core** and
**pluggable per-pixel logic**, the same separation a GPU makes between the fixed-function
rasterizer and a fragment shader.

```mermaid
classDiagram
    direction LR
    class TriangleRasterizer {
      -Fragment fragment  (reused)
      +rasterize(t, consumer)
      +rasterize(t, n1,n2,n3, consumer)
      +rasterize(t, n1,n2,n3, uv1,uv2,uv3, consumer)
    }
    class ZBuffer {
      +test(x, y, z) bool
      +update(x, y, z)
      +clear(far)
    }
    class Fragment {
      screenX, screenY, z
      worldPosition, normal
      texU, texV, texW
    }
    class FragmentConsumer {
      <<interface>>
      +consume(Fragment)
    }
    class ShadingConsumer {
      Material, Lighting, Camera
    }
    class UnlitConsumer {
      Material
    }
    class DepthOnlyConsumer
    class Material {
      <<interface>>
      +baseColorAt(Fragment)
      +specularColorAt(Fragment)
      +specularExponent()
      +ambientReflectivity()
      +emissionAt(Fragment)
      +hasReflection()
      +accumulateReflection(Fragment, N, V, out)
    }
    class AbstractMaterial {
      <<abstract>>
      specular, specular map, ambient, emission, reflection
      #read(Texture, Fragment)
      +environment(map, direction)$
    }
    TriangleRasterizer --> ZBuffer : depth test
    TriangleRasterizer --> Fragment : fills
    TriangleRasterizer --> FragmentConsumer : one call per pixel
    FragmentConsumer <|.. ShadingConsumer
    FragmentConsumer <|.. UnlitConsumer
    FragmentConsumer <|.. DepthOnlyConsumer
    ShadingConsumer --> Material
    UnlitConsumer --> Material
    Material <|.. AbstractMaterial
    AbstractMaterial <|-- SolidMaterial
    AbstractMaterial <|-- TexturedMaterial
```

**How a triangle is walked.** Vertices are sorted by screen Y, then the triangle is filled
**scan line by scan line** between its two active edges. Along each line, world position,
normal and texture coordinates are interpolated **with perspective correction**. Each pixel
is depth-tested (`ZBuffer.test`) *before* the consumer runs, so no shading work is spent on
hidden pixels.

**Pixel-center convention.** Screen pixel `(x, y)` is the unit square centered on the integer
point `(x, y)`, and it is drawn when its center lies inside the triangle; depth and attributes are
sampled exactly at that center. Bounds are half-open (`left ≤ x < right`, `bottom ≤ y < top`), so
a pixel on an edge shared by two triangles is drawn once. Every pixel has the same size, including
column and row 0, and the `2·half + 1` pixels per axis cover `[-half - ½, half + ½]` symmetrically.
Lines (`ScreenLineRenderer`) round to the nearest pixel center, following the same convention.

**One rasterizer, several passes.** The same `TriangleRasterizer` serves both passes; only the
consumer changes:

| Pass | Consumer | Interpolates | Writes |
|---|---|---|---|
| Main camera, lit (`FLAT`, `INTERPOLATE`) | `ShadingConsumer` | position, normal, UV | colour + depth |
| Main camera, unlit (`UNLIT`, `MONOCHROME`) | `UnlitConsumer` | UV only | base colour + depth |
| Shadow map (per light) | `DepthOnlyConsumer` | depth only | depth |

**Zero allocation per pixel.** A single `Fragment` instance is mutated in place for every pixel,
and `ShadingConsumer` accumulates colour in a reused `RGBAccumulator`. The contract for
implementers: **never keep a reference to a `Fragment` after `consume()` returns**.

**Textures.** The rasterizer passes raw, undivided `(u, v, w)`; the material performs the
projective divide according to the triangle's texture orientation (isotropic, vertical or
horizontal: `AbstractMaterial.read()`), and `TexturedMaterial` multiplies the sample by the surface
colour (`D × T`), so one texture can be tinted differently per element.

**Maps and their roles.** A map is a grid of values laid on a surface and read at its texture
coordinates. `SurfaceMap`, abstract, holds what all the maps share: the size, the name, the wrap
mode and the folding of the indices (`wrap()`), the sizes of the mipmap levels and the choice of the
level (`buildMipmaps()`, `mipmapLevel()`). A subclass holds the values: how they are stored, averaged
into the next level (`buildLevels()`) and interpolated. `Texture` is the map of colours (an ARGB int
per texel); a map of floats (bump, height) will be the next one (see BACKLOG §2).

```mermaid
classDiagram
    class SurfaceMap {
      <<abstract>>
      width, height, name, wrapMode
      #wrap(index, size)
      +buildMipmaps()
      #buildLevels(widths, heights)*
      +mipmapLevel(log2PixelSize)
    }
    class Texture {
      ARGB int per texel
      +getInterpolatedColor(s, t)
      +getInterpolatedColor(s, t, log2PixelSize)
    }
    SurfaceMap <|-- Texture
    SurfaceMap <|-- FloatMap : later (bump, height)
```

The role of a map is not its class but the place where it is put, as in glTF or OpenGL: the same
`Texture` gives the colour of a surface (`Triangle.setTexture()`, read by `TexturedMaterial`), the
light it emits (`Element.setEmissionMap()`, read by `AbstractMaterial.emissionAt()`), the strength of
its highlights (`Element.setSpecularMap()`, read by `AbstractMaterial.specularColorAt()`), or what it
reflects (`Element.setReflectionMap()`, read by `AbstractMaterial.accumulateReflection()`). The first
three are read by the same `AbstractMaterial.read()`, at the same texture coordinates; the reflection
map is read in a direction (§6, Metals).

**Emission.** A surface may emit light by itself (`Element.setEmissionColor()`,
`setEmissionMap()`, overridden per `Triangle`, inherited by the sub-elements like the colour). The
`RenderEngine` resolves it with the material of each triangle (`AbstractMaterial.setEmission()`), and
interpolates the texture coordinates of a triangle that has an emission map even without a texture.
`ShadingConsumer` adds `Material.emissionAt()` after the lights (`E` in §6): a screen glows in the
dark and in the shadows. The emission lights nothing else, and is not drawn by the `UNLIT` and
`MONOCHROME` types, whose base colour is already shown at full brightness.

**Specular map** (December 2026). `Element.setSpecularMap()` multiplies the specular colour of a surface
texel by texel: black, no highlight, white, the full specular colour. A worn painted casing is matte
where it is painted and shiny where it is chipped, the joints of a wall do not shine like its stones.
The `RenderEngine` gives it to the material (`AbstractMaterial.setSpecularMap()`), which reads it in
`specularColorAt()`, the hook that `Lighting` already called for each light: nothing else changed in the
shading. Like the emission it is inherited by the sub-elements, it needs texture coordinates and the
textures on, and it also scales the reflection (§6): what does not shine does not reflect either.

**What a surface inherits** (`SurfaceInheritance`, package `engine`). The emission, the specular map and the
reflection are passed down the tree of Elements by the geometry stage in one immutable object, like the
colour: each is given by the nearest Element that sets it. A new object is made only where an Element sets
something; the other Elements share the one of their parent.

**Wrap mode** (`Texture.setWrapMode()`). Texture coordinates are not limited to [0, 1]: what a
texture shows beyond is its wrap mode. `CLAMP` (the default): its border texels go on. `REPEAT`:
it starts again, like tiles. `MIRROR`: it starts again, every other tile flipped, so that two
neighbouring tiles share the same border and no seam shows, whatever the image. This is how a small
texture stays sharp over a large surface: the surface gives coordinates that go up to the number
of tiles (`Trellis.setTextureRepeat(nx, ny)`, `RectangleMesh.setTextureRepeat()`, or any
`Triangle.setTexture()`), and the texture folds them back. The folding is done on the indices of
the texels, at each read (`Texture.wrap()`), not on the coordinates of the vertices: the bilinear
interpolation is right across the border of a tile, the tiles need not match the triangles, and
the mipmap levels follow the same rule.

**Mipmapping** (`RenderContext.setMipmapping(true)`, off by default). `Texture.getInterpolatedColor(u, v)`
reads the 4 texels around the point (bilinear filtering): right as long as a texel is larger than a
pixel. On a surface seen from far away, a pixel covers many texels, of which 4 are read almost at
random: the texture turns into noise and flickers when the camera moves. With mipmapping:

1. **A pyramid of levels** (`Texture.buildMipmaps()`): copies of the texture, each half the size of
   the previous one down to 1 × 1, a texel being the average of the 2 × 2 texels it covers below.
   One third more memory. The `RenderEngine` builds it in the geometry stage, once per texture, so
   the rasterization threads only read it; `Texture.setColor()` discards it.
2. **The size of a pixel on the surface**, in texture coordinates. A triangle covers an area
   `Ascreen` in pixels and `Atexture` in the texture, and a pixel at depth `w` covers exactly
   `Atexture / Ascreen × w³ / (w1·w2·w3)` of the texture (`w1..w3`: depths of the corners; the
   ratio alone under an orthographic projection). `TriangleRasterizer.texLog2PixelSize()` computes
   the constant part once per triangle, and `Fragment.getTexLog2PixelSize()` adds `1.5 × log2(w)`
   for each pixel: no derivative between neighbouring pixels is needed. A share of the stretching
   of the texture (a ground at a low angle is squeezed in one direction only) is added, a
   compromise between noise and blur in the absence of anisotropic filtering.
3. **Trilinear filtering** (`Texture.getInterpolatedColor(u, v, log2PixelSize)`): the level whose
   texels have the size of the pixel is `log2(pixel size / texel size)`, usually between two levels
   of the pyramid; both are read (bilinear) and blended, so no line shows where the level changes.
   Level 0 or below (texture magnified) gives exactly the image without mipmapping.

The cost is 8 texels per pixel instead of 4 and one logarithm, at most a few percent of the frame on
`TempleRuins`, where it is enabled.

---

## 6. Lighting model

For each fragment, `ShadingConsumer` evaluates a Phong-style sum:

```
K  =  D·T·A                                  ambient
    + Σᵢ  Cᵢ · D·T · max(0, N·Lᵢ)            diffuse, per light i
    + Σᵢ  Cᵢ · S  · max(0, Rᵢ·V)ⁿ            specular, per light i
                                             with Rᵢ = 2(N·Lᵢ)N − Lᵢ
    + Env(R) · S · F                         reflection of the environment (metals)
                                             with R = 2(N·V)N − V, F = F0 + (1 − F0)(1 − N·V)⁵
    + E                                      emission, whatever the lights and the shadows
```

| Symbol | Meaning | Source |
|---|---|---|
| `D`, `T` | Surface colour, texture sample | `Material.baseColorAt()` |
| `A` | Ambient light colour | `AmbientLight` |
| `Cᵢ` | Light colour × intensity at that point | `Light.getLightColorAtPoint()` |
| `N`, `Lᵢ`, `V` | Normal, direction to light, direction to eye | `Fragment`, `Light`, `Camera` |
| `S`, `n` | Specular colour (× specular map) and exponent | `Material.specularColorAt()` |
| `Env`, `F0` | Environment map (equirectangular) and reflectivity face on | `Element.setReflectionMap()` |
| `F` | Fresnel term (Schlick), `F0` without it (`RenderContext.setFresnel(false)`) | `AbstractMaterial.accumulateReflection()` |
| `E` | Light emitted by the surface: emission colour × emission map | `Material.emissionAt()` |

```mermaid
flowchart LR
    F[Fragment] --> AMB["+ ambient<br/>D·T·A"]
    AMB --> LOOP{{for each light}}
    LOOP --> SH{"shadows on and<br/>shadowFactor = 0?"}
    SH -- yes --> NEXT[skip light]
    SH -- no --> NL{"N·L > 0?"}
    NL -- no --> NEXT
    NL -- yes --> DIF["+ diffuse"]
    DIF --> SP{"specular enabled<br/>and n > 0?"}
    SP -- yes --> SPE["+ specular"]
    SP -- no --> NEXT
    SPE --> NEXT
    NEXT --> LOOP
    LOOP -- done --> PIX["drawPixel + Z update"]
```

Specular has two switches: a global one on `Lighting` (a "fast mode") and a per-surface one
(`specularExponent > 0`). Both must be on.

### Metals: reflection of the environment and Fresnel term

Phong describes a plastic: a material coloured in its mass, which diffuses the light in its own colour and
reflects a little of it, in white, at its surface: a highlight where a light is mirrored, a diffuse colour
everywhere else. A metal does the opposite: almost nothing is diffused, everything is reflected at the surface,
tinted by the metal. What is seen on a polished steel is its surroundings, in mirror. Lit by a few lights only, a
"metal" has its highlights and a gray diffuse colour everywhere else: it looks like a gray plastic.

`Element.setReflectionMap(map, reflectivity [, blur])` (December 2026) adds what the surface reflects, after the
lights (Blinn and Newell, 1976):

1. **The direction of the reflection** of the eye on the surface: `R = 2(N·V)N − V`, with `V` towards the eye.
2. **The environment seen in that direction**, in an **equirectangular** map, a panorama: its longitude around Z
   gives `u = 0.5 + atan2(Ry, Rx) / 2π`, its latitude `v = 0.5 − asin(Rz/|R|) / π`, the zenith at the top of the
   map (`AbstractMaterial.environment()`). `v` is kept between the centres of the first and the last rows: in
   `REPEAT` mode, the bilinear filter would otherwise blend the zenith with the nadir.
3. **The Fresnel term** (Schlick, 1994): `F = F0 + (1 − F0)(1 − N·V)⁵`. Every surface reflects more at grazing
   angles: `F0`, the reflectivity given, is the reflection seen face on (steel 0.56, a varnish 0.04: see
   `Reflectivity` below); it rises to 1 at the silhouettes. Switched off (`RenderContext.setFresnel(false)`), `F = F0`.
4. **Tinted by the specular colour**, and its map: a gold reflects in yellow, a chip of bare metal where the paint
   does not.
5. **Blurred for a rough metal**: `blur` is a level of the mipmaps of the map, read with
   `Texture.getInterpolatedColor(u, v, log2PixelSize)` (the size of pixel that gives that level, §5): 0 for a
   mirror, 1 for a ground steel, 2 to 3 for a machined or brushed metal, up to log2 of the larger side of the map
   (its average colour); a fractional level blends the two levels around it (1.3: 70 % of level 1, 30 % of level 2).
   The mipmaps are built by the geometry stage, once.

The environment is supposed to be far away: the same for every point, not shadowed, and the Elements do not reflect
each other (no ray tracing). It costs one texture read per pixel, an `atan2` and an `asin`, only on the reflective
surfaces; `RenderContext.setReflections(false)` switches all of them off. Drawn by `FLAT` (a normal per face, a flat
mirror) and `INTERPOLATE` (per pixel). Tested by `TestMetalMaterials` (unit tests) and shown by the visual test program `TestMetalsAndEdges`.

What a metal needs then is in its material: a dark diffuse colour (it diffuses little), a light specular colour
(its tint), a reflectivity.

**Named values** (`com.aventura.model.material.Reflectivity`): the `F0` of the common materials, as `float`
constants, and the tints of the metals, as `Color` constants, so that a scene reads as what it is made of, and can
still be tuned with any number:

```java
ring.setSpecularColor(Reflectivity.GOLD_TINT);
ring.setReflectionMap(studio, Reflectivity.GOLD);
gear.setReflectionMap(studio, Reflectivity.STEEL * 0.6f);   // tuned down from the physical value
```

Two families. The dielectrics (`WATER` 0.02, `DIELECTRIC` 0.04 and its aliases `PLASTIC`, `VARNISH`, `GLASS`,
`DIAMOND` 0.17) reflect little face on and without tint, and show their reflection at grazing angles, through the
Fresnel term. The metals (`IRON`, `CHROME`, `STEEL`, `NICKEL`, `BRASS`, `COPPER`, `GOLD`, `ALUMINIUM`, `SILVER`,
from 0.55 to 1) reflect much face on; their `F0` is that of their brightest channel and their tint (`GOLD_TINT`...)
gives the others, as the specular colour. These are physical values, and starting points: the engine adds the
reflection on top of the lighting instead of sharing the light between the two, so that a metal whose diffuse colour
is not dark enough looks too bright with them; the gears of `GearboxShowcase` reflect 60 % of `STEEL`.

The next steps (backlog): bump and normal maps, anisotropic highlights for the turned
and brushed metals, and a physically based model (Cook-Torrance), which needs colours beyond white (HDR).

### Light types

| Light | Direction `L` | Intensity at a point | Shadows |
|---|---|---|---|
| `AmbientLight` | none | constant | n/a |
| `DirectionalLight` | constant (sun) | constant | ✅ orthographic shadow map |
| `PointLight` | towards its position | linear fall-off to 0 at `maxDistance` | ✅ cube map: six perspective shadow maps |
| `SpotLight` | towards its position | point fall-off × **cone factor** | ✅ one perspective shadow map |

**Switching a light off.** `Light.setEnabled(false)` keeps a light in its `Lighting` but takes it out of the
rendering: `ShadingConsumer` skips it (an `AmbientLight` switched off adds no ambient term), `RenderEngine` does
not draw its shadow map and `LightGlowRenderer` does not draw it. A scene with many lights (the ceiling lights of
a building, the lamps of a street) then pays only for those it keeps on, typically the ones near the camera: the
cost of a frame grows with the lights switched on, not with the lights of the scene. The shadow map of a light
switched off is not freed: with static shadow casters (`setStaticShadowCasters()`), a light switched on again
reuses it if neither the light nor its shadowing box moved. Tested by `TestLightEnabled`. The `StarshipInterior` demo
keeps 3 of its 42 lights on, chosen before each image by the `LightBudget` of the demos (see
[STARSHIP_INTERIOR.md](STARSHIP_INTERIOR.md#the-light-budget)).

**A light without shadows** (December 2026). `ShadowingLight.setCastShadows(false)` keeps a light lighting but
takes it out of the shadows: `RenderEngine` draws no shadow map for it and `ShadingConsumer` reads none. The fill and
rim lights of a studio, whose shadows would hardly show, or many small lights, cost then only their shading. The
`GearboxShowcase` demo, whose casters move at every image, saves this way the second shadow pass of its rim light
(performance audit, N8). Tested by `TestCastShadows`: no light casting is the same image as no shadows at all.

The two attenuation laws, for a light with `maxDistance = 10` and a spot with inner half-angle
10° and outer half-angle 30°:

```mermaid
%%{init: {"theme": "base", "themeVariables": {"xyChart": {"plotColorPalette": "#1f4e8c", "backgroundColor": "#ffffff", "titleColor": "#1a1a1a", "xAxisLabelColor": "#1a1a1a", "yAxisLabelColor": "#1a1a1a", "xAxisLineColor": "#333333", "yAxisLineColor": "#333333"}}}}%%
xychart-beta
    title "PointLight: distance attenuation"
    x-axis "distance to light" [0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12]
    y-axis "intensity factor" 0 --> 1
    line [1.0, 0.9, 0.8, 0.7, 0.6, 0.5, 0.4, 0.3, 0.2, 0.1, 0.0, 0.0, 0.0]
```

```mermaid
%%{init: {"theme": "base", "themeVariables": {"xyChart": {"plotColorPalette": "#1f4e8c", "backgroundColor": "#ffffff", "titleColor": "#1a1a1a", "xAxisLabelColor": "#1a1a1a", "yAxisLabelColor": "#1a1a1a", "xAxisLineColor": "#333333", "yAxisLineColor": "#333333"}}}}%%
xychart-beta
    title "SpotLight: cone factor (smoothstep between cos outer and cos inner)"
    x-axis "angle from spot axis (degrees)" [0, 5, 10, 12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 35]
    y-axis "cone factor" 0 --> 1
    line [1.0, 1.0, 1.0, 0.99, 0.96, 0.90, 0.80, 0.68, 0.52, 0.35, 0.19, 0.06, 0.0, 0.0]
```

<p align="center">
  <img src="images/spotlights.jpg" alt="Two spot lights, soft and sharp edge" width="560"><br/>
  <em>Soft-edged (white) and sharp-edged (warm) spot lights — <code>TestLightingSpot1</code>.</em>
</p>

### Visible lights

A light only illuminates by default: nothing in the picture shows where it is. With
`RenderContext.setLightGlow(true)` (off by default, so existing renderings are untouched), a post-process
draws the lights on the finished frame: `RenderEngine` calls `LightGlowRenderer` after the landmarks and
the light vectors and just before `renderView()`, with the main Z-buffer still holding the depth of the
frame. The pass is skipped in `LINE` rendering (no Z-buffer) and under an orthographic perspective.

```mermaid
flowchart LR
    A["Light<br/>getAppearance()"] --> M{"LightGlowMode?"}
    B["RenderContext<br/>getLightGlowMode()"] --> M
    C["Light<br/>getDefaultGlowMode()"] --> M
    M -->|HALO / EMISSIVE| P["Project the position<br/>(View·Projection)"]
    P --> V["Visibility:<br/>32 depth samples<br/>on the core disc"]
    V --> D["Core (depth-tested)<br/>+ additive halo"]
    D --> G["GUIView.addPixel()"]
```

- **Which mode.** `LightGlowMode` is `NONE`, `EMISSIVE` (core only), `HALO` (core and halo) or `SUN`
  (directional lights, at infinity). The first defined of: the mode of the light's `LightAppearance`, the
  one forced by the `RenderContext`, then `Light.getDefaultGlowMode()` (`HALO` for point and spot lights,
  `SUN` for directional ones, `NONE` for the ambient light). `LightGlowRenderer.resolveMode()` applies
  that order.
- **Size in world units.** `LightAppearance` (color, core radius, glow radius, gain) is given in world
  units, so the halo shrinks with the distance like any object: a length `L` at eye distance `w` measures
  `L · f / w` pixels, with `f = pixelHalfWidth · 2 · near / viewWidth`. The core never gets smaller than
  1.5 pixels, so that a far light stays a dot.
- **Visibility is an occlusion query.** The depth of the light (its `w`) is compared with the Z-buffer
  (which stores linear eye depth) on 32 samples spread over the disc of the core (golden-angle spiral). A
  sample is visible if the buffer is at least `w − 0.03` there, or if it is outside of the screen (a light
  just out of the image keeps its glow in it). The visible share scales the halo, so the light fades while
  an edge goes over it instead of popping. The core pixels are also tested one by one.
- **Additive, on the finished image.** `GUIView.addPixel(x, y, r, g, b)` adds a contribution to a pixel and
  saturates (generic version through `getPixel`/`drawPixel`; `ImageView` overrides it on the back buffer).
  The halo is `0.55·exp(−(d/R)²) + 0.25/(1 + (d/0.7R)²)`, a soft peak with a longer tail, tinted by the
  color of the light and brought to zero at 3.5 R; a spot light's halo is also scaled by its cone factor
  seen from the camera.
- **Cost.** One projection and 32 depth reads per light, plus one write per pixel of the halo: about 5–10 ms
  for a big halo on a 1000×560 image, up to ~18 ms when it fills the screen.

**The sun (`SUN`).** A `DirectionalLight` has no position, only a direction: the unit vector towards the light
`l` is projected as the homogeneous vector `(l, 0)` by the View·Projection of the camera, which applies the
rotation of the camera and the projection but not its translation. The sun therefore turns with the camera
and does not move when the camera moves. Behind the camera (`w ≤ 0`) it is not drawn. Its size is an angle
(`LightAppearance.setSunDiscAngle()` 1.6° and `setSunGlowAngle()` 9° by default), converted in pixels with
the focal length (`tan(angle) · f`). The visibility is the share of 48 samples, spread on a disc 2.2 times
larger than the sun, where nothing was drawn (the Z-buffer still holds the far distance): the sun is seen
through the sky only, hidden by anything in front of it, and fades progressively behind an edge. The halo
(`0.75·exp(−(d/R)²) + 0.18/(1 + (d/0.5R)²)`, brought to zero at 2.6 R) is added over the whole image, objects
included, like a glow in the air, and the white disc is only drawn on the sky.

**The lens flare.** After the disc and the halo, the sun draws four ghosts (two discs, two rings, bluish,
orange, green and violet) on the line from the sun through the center of the image: at `s·(1 − k)` for the
sun at screen position `s` and `k` = 0.55, 1.0, 1.45 and 2.0 (so a ghost sits in the center for `k = 1`, and
the last one is the mirror image of the sun), with radii of 5, 11, 4.5 and 7.5 % of the width of the image.
They are an effect of the lens, so they are drawn whatever stands in front of them, but their strength is the
visibility of the sun (hidden sun, no flare), times a fade that goes from 1 when the sun is in the center to 0
at 90 % of the half diagonal, times `LightAppearance.getFlareGain()` (1 by default, 0 for none). Cost: four
additive blits, about 3 ms on a 1000×562 image (the disc and the halo of the sun cost about 10 ms there, since
the glow of 9° spreads over a large part of the image).

**The light shafts.** Off by default (`LightAppearance.setShaftsGain()`, 0; `RenderContext.setLightShafts()` forces them on or off
for every sun, which the SceneViewer uses), because they cost about 15 ms on a 1000×562 image. They are a radial blur of the visible sky towards the sun (the technique of GPU Gems 3,
chapter 13): a **mask** holds 1 where the Z-buffer still has the far distance (the sky), brighter near the sun
(a Gaussian of radius 55 % of the width of the image), 0 on the objects; each point of the image then
gathers the mask along the line to the sun, 64 steps over 95 % of the way, each one weaker than the previous
one (decay 0.97), with a jitter of the start to hide the steps. A point seen through a gap between buildings
gathers sky and is lit, a point behind a building gathers the building, so the beams spread behind the gaps
and the buildings cast dark rays. To keep the cost down, the mask and the blur are computed on a grid with a
point every 4 pixels (16 times fewer points, 4 pixels of the Z-buffer averaged for each), and the result is
spread over the image by bilinear interpolation and added, tinted by the color of the sun and scaled by its
visibility. Like the halo, the beams are added over the objects too.

Not done yet (see [BACKLOG.md](BACKLOG.md)): emissive geometry beyond the core of the light.

### Atmosphere (the haze of the distance, the fogs)

The air of the scene is a tree, like the `Lighting` (one ambient light, several lights):

```mermaid
classDiagram
    class Atmosphere {
        setHaze(boolean), setFog(boolean)
        addFog(Fog)
    }
    class AtmosphericEffect {
        <<abstract>>
        setEnabled(boolean)
    }
    class Haze
    class Fog {
        <<abstract>>
        color, visibility
        opticalDepth(ray)
    }
    class SphericalFog
    Atmosphere o-- "0..1" Haze
    Atmosphere o-- "*" Fog
    AtmosphericEffect <|-- Haze
    AtmosphericEffect <|-- Fog
    Fog <|-- SphericalFog
```

`Atmosphere` holds a `Haze` and a list of `Fog`; each has its own on/off flag (`AtmosphericEffect`), each branch a
switch (`setHaze(boolean)`, `setFog(boolean)`, for a menu of an application) and the `RenderContext` the global one.
An effect is drawn when all the switches above it are on (`Atmosphere.isHaze()`, `getActiveFogs()`).

**Adding a phenomenon** (clouds, rain, a mist that hugs the ground...): a class extending `AtmosphericEffect` (or `Fog`
for another shape of fog: a box, a layer, a cylinder, which only implement `opticalDepth()` and a bounding sphere), a
branch in `Atmosphere` (a field with its switch, or a list), a pass in `AtmosphereRenderer` in the physical order (from
the farthest layer to the nearest), a checkbox in the `SceneViewer` and a test. A new `Fog` needs none of that: the
[Atmosphere Cookbook](ATMOSPHERE_COOKBOOK.md) writes one (recipe 5, a mist that hugs the ground) with the contracts it
must fulfill (a bounding sphere that contains it, an exact optical depth, never `NaN`, no state: it is called from
several threads).

The impression of distance of a landscape, where the colors fade towards the color of the air and the contrasts
weaken as the objects get farther, is a post-process, like the visible lights: `World.setAtmosphere(Atmosphere)`
holds the air of the scene (a property of the scene, like the background color), and
`RenderContext.setAtmosphere(true)` (off by default, so the existing renderings are untouched) switches it on.
`RenderEngine` calls `AtmosphereRenderer` right after the main pass, **before** the landmarks, the light vectors
and `LightGlowRenderer`, so that the sun, the halos and their effects, which are added to the image, are not faded
by the haze.

For each pixel where something was drawn (the main Z-buffer holds the linear view depth W; far where nothing was
drawn, which is the sky, never changed), the renderer computes the distance to the camera and blends the color
with the haze color, `c = c + (haze - c) · f(distance)`. Three points of the design:

- **The distance is the real one**, `W · √(1 + (x/focal)² + (y/focal)²)`, and not W alone: with W the edges of the
  image would look nearer than the center, and the haze would change when the camera turns. The `1/cos` factor
  costs a square root per pixel, which is negligible.
- **The factor is a function of the visibility**, like in meteorology: the distance at which the contrast of an
  object with its background falls to 5 %. `EXPONENTIAL` is `f = 1 - exp(-3 d / V)` (the extinction of light in a
  homogeneous medium, Beer-Lambert), `EXPONENTIAL_SQUARED` is `f = 1 - exp(-(√3 d / V)²)` (clear air near the camera),
  and `LINEAR` goes from 0 at the start distance to 1 at V. `d` is counted from the start distance, and `f` never
  exceeds the maximum factor (0.95 by default). The factor is computed once per frame in a table of 4096 entries from 0
  to far, so there is no `exp()` per pixel.
- **The haze color** is by default the background color of the `World`, so that the far objects melt into the sky
  without a visible edge; a background that is not a sky (black) needs `Haze.setColor()`.
- **With a background gradient** (`World.setBackgroundGradient()`, December 2026) and no color of its own, the haze
  takes for each pixel the color of the gradient behind it, in its direction (`BackgroundGradient.rgbAt()`): the far
  objects melt into the part of the background they stand against, the light horizon or the darker floor of a studio.

The pixels are read and written directly in the back buffer (`GUIView.getBackPixels()`, implemented by `ImageView`;
a view that does not give access to its pixels is skipped), by rows that are independent of each other, so they are
computed by the raster threads of the engine (`BandRasterizer.runRows()`, §8) when the `RenderContext` allows more
than one, with exactly the same image. It costs about 2 ms for an image of 1000×562 pixels. Doing it in the fragment
consumers instead would have changed the hot loops of the rasterization, paid for fragments that are covered later,
and left the edge lines and the overlays out; the post-process is one pass for every rendering type but `LINE` (no
Z-buffer), and, like the visible lights, it is not drawn under an orthographic perspective.

**The fogs** are drawn after the haze, one pass each, from the farthest to the nearest (by the distance of the center
to the eye). A fog is a volume in the coordinates of the `World`, held by the `Atmosphere`, not by the tree of the
geometry: it does not move with the elements. For each pixel the renderer rebuilds the ray of the eye,
`eye + s · (forward + x/focal · side + y/focal · up)`, which meets the drawn surface at `s = W` (the direction is not
normalized, its component along `forward` is 1, which is why the depth of the Z-buffer is the parameter of the ray) and
at infinity for the sky. A fog gives the optical depth `t` of the ray between the eye and that point, and the color
becomes `c · exp(-t) + fog · (1 - exp(-t))` (Beer-Lambert, with a table of `exp` of 4096 entries). The sky is hidden by a
fog like the objects, which the haze cannot do; a surface in front of the fog has a ray that never meets it, and one
inside it only sees the part of the fog in front of it.

`SphericalFog` has a parabolic density, `ρ(r) = σ0 (1 - r² / R²)` with `σ0 = 3 / visibility`: highest at the center,
zero at the surface, so the fog has no visible edge from any side (a constant density would show the sphere as a disc).
Its optical depth is computed exactly: for a ray at distance `b` of the center, with `u0` and `u1` the real distances,
along the ray from its closest point to the center, to the entry (or the eye) and to the exit (or the surface),
`t = σ0 [ (1 - b²/R²) (u1 - u0) - (u1³ - u0³) / (3 R²) ]`, and through the center `t = 4R / visibility`. There is no
ray marching, so the image does not depend on any sampling, a camera inside the fog sees the same formula, and the
cost is a few multiplications and a square root per pixel. A fog is only looked for in the rectangle where its
bounding cube projects when the cube is entirely in front of the eye (the whole image otherwise), so a small distant
bank costs almost nothing. The rows are independent and computed by several threads, with the same image.

**The background gradient** (`World.setBackgroundGradient(zenith, horizon, nadir)`, December 2026). Instead of a flat
color, the background is a sky: each pixel looks in the direction `forward + x/focal · side + y/focal · up` (the rays
of the fogs), and gets a color blended by the sine of the elevation of that direction, from the horizon to the zenith
above, to the nadir below (`BackgroundGradient`). It moves with the direction of the camera, like a sky, not with the
image. `BackgroundRenderer` paints it into the back buffer right after `initView()`, before the scene, so it works
for every rendering type; the rows are shared between the threads. A product shot gets its studio backdrop, an outdoor
scene a sky. Tested by `TestBackgroundGradient`.

Not done yet (see [BACKLOG.md](BACKLOG.md)): a haze tinted towards the sun, a mist that depends on the altitude (a
fog with a different shape would do), a different extinction for each color channel, the attenuation of the sun and of
the halos by the haze and the fogs, and fogs with a uniform density.

---

## 7. Shadow mapping

Shadows use classic **two-pass shadow mapping**. Every kind of light casts shadows: directional lights through an orthographic map, spot lights through one perspective map and point lights through a cube of six perspective maps.

```mermaid
flowchart LR
    subgraph P1["Pass 1 · from each light"]
        direction TB
        A1["initShadowing()<br/>fit an orthographic box<br/>around the scene"] --> A2["light Camera +<br/>ViewProjection_light"]
        A2 --> A3["rasterize every triangle<br/>with DepthOnlyConsumer"]
        A3 --> A4[("shadow map<br/>size × (≤ size) depths")]
    end
    subgraph P2["Pass 2 · from the camera"]
        direction TB
        B1["fragment world position"] --> B2["project into light clip space"]
        B2 --> B3["sample map depth<br/>(bilinear)"]
        B3 --> B4{"z_light > depth + bias ?"}
        B4 -- yes --> B5["in shadow:<br/>skip this light"]
        B4 -- no --> B6["lit: add diffuse + specular"]
    end
    A4 -.-> B3
```

**Fitting the light box.** `DirectionalLight.initShadowing()` builds an orthonormal basis from the
light direction (Z-up hint, falling back to Y when the light is vertical), projects the eight
corners of the chosen bounding box onto it, and derives a tight orthographic volume. The box can be
the whole world (default), the view frustum or one element (`SHADOWING_BOX_*`; a user-defined box is
not implemented yet). `setShadowingElement(Element)` limits the map to the bounding box of an Element
and its sub-Elements, for a scene much larger than what casts shadows in it (the island of the
[`TempleRuins`](TEMPLE_RUINS.md#shadows-limited-to-the-island) demo, in a sea that goes to the horizon): the whole resolution of the map is spent
there, and a point outside of the box (on its sides, in front of it or beyond it) is lit.

**Map resolution.** Each light has its own shadow map size (`setShadowMapSize()`, default given by
`getDefaultShadowMapSize()`: `DEFAULT_SHADOW_MAP_SIZE` = 1000 for a directional light). It is the
number of pixels of the **longest** side; the other side follows the proportions of the light box
(rounded up, the box being padded by less than one texel), so the map is rectangular for an
elongated scene, with square texels and no wasted pixels. The depth buffer is stored centered, with
`2·half + 1` cells per axis like the main pass. Since cell `x + half` holds the depth sampled at the
pixel center `x` (see §5), `shadowFactorAt()` bilinearly samples the map exactly at the projected
position, for positive and negative coordinates alike.

**Fighting shadow acne.** The depth bias is expressed as a **world-space distance** (0.02 units, or
half a texel if the map is coarser than that), converted to NDC for the current box, and
**slope-scaled** by `1 / max(N·L, floor)` so grazing surfaces (such as a floor under a low sun) get
more tolerance than surfaces facing the light.

**Leaving out the faces turned away from the light** (December 2026, `ShadowingLight.setBackFaceCulling()`, on by
default). A closed Element (`Element.isClosed()`) hides its faces turned away from the light behind those that face
it, which are nearer to the light: the map keeps their depth anyway. They are left out, about half of the triangles of
the map. The test is made in the coordinates of the model, with no normal to transform: a normal n of the model becomes
M^-T n in the world, and (M^-T n) · d = n · (M^-1 d), so the light (its direction, or its position) is brought once per
Element into the model, by the inverse of the 3x3 part of its Model matrix. The normal is the geometric one of the
triangle (the cross product of two edges), turned to the side of its vertex normals: the winding of the triangles is
not reliable in this engine (a `Sphere` is wound inwards). The maps are the same but for a few texels on the
silhouettes, where the faces meet: on the gearbox, 0.05 % of the pixels differ, by 5 levels of 255 at most, at the
edges of the soft shadows. An Element declared closed that is not (a hole, an open side) would lose the shadow of its
inside: declare it open, or switch the culling off.

**Keeping the map.** A map is drawn again at each frame by default. When the application declares that the
casters of a light are static (`ShadowingLight.setStaticShadowCasters(true)`), each map (each face of a point
light) remembers the inputs it was drawn from: the 16 coefficients of its View·Projection matrix (position or
direction of the light, box, projection), its size and its far value. At the next frame they are computed as
usual and compared: equal, the depth buffer of the previous frame is used again and the whole pass (geometry and
rasterization) is skipped; different, the map is drawn again. So moving the light, changing its box or the size of
its map needs nothing more, and the camera can move freely (except with `SHADOWING_BOX_VIEWFRUSTUM`, whose box follows
it). What the engine cannot see is a change of the casters themselves: the application calls
`invalidateShadowMap()` then. The filter (§ below) is applied when the map is read, so it can change without
redrawing. `getDrawnShadowMapFaces()` and `getKeptShadowMapFaces()` count both cases. This is the first step of the
version counters of the performance audit (D8): the light side is compared, the casters side is declared.

### Spot and point lights

A spot or point light looks at the scene through a **perspective** (`Frustum`) map instead of an
orthographic box. Such a map stores the **linear view-space depth** (world units) rather than a
[0, 1] normalized depth, because a perspective depth is far too non-linear to compare with a
constant bias. Triangles crossing the near plane of the light are clipped before rasterization
(`NearPlaneClipper`), and a point outside the frustum of the map reads as lit.

- **`SpotLight`** has one square map. Its field of view follows the outer angle of the cone
  (`halfExtent = near · tan(outerAngle)`), its far plane is `maxDistance` and its near plane is
  `max(0.01, 0.01 · far)`. Default size: 1000 pixels (`DEFAULT_SHADOW_MAP_SIZE`).
- **`PointLight`** has a **cube map** of six square faces (+X, −X, +Y, −Y, +Z, −Z), each with an exact
  90° field of view, so the six pyramids tile the whole sphere with no gap and no overlap. Default
  size: 512 pixels **per face** (`PointLight.DEFAULT_SHADOW_MAP_SIZE`). To shade a point, the face is
  chosen from the largest absolute component of the light-to-point vector (ties go to X, then Y, then
  Z, `selectFace()`), and its map is sampled like any other perspective map.
- **Empty faces are skipped.** Each frame, `PointLight.facesNeeded(World)` tests the bounding box of
  the world against the pyramid of each face; a face no object can reach is not rendered, its map
  stays `null` and its points read as lit. It relies on the world bounds computed by
  `World.worldProject()`, which `RenderEngine` calls at every frame.
- **Moving lights** need no special case: the engine calls `initShadowing()` then `generateShadowMap()`
  for each shadowing light at every frame, so `setPosition()`, `setLightVector()` and `setAngles()`
  take effect on the next render.

`ShadowingLight` factors what the three kinds of light share: a nested `ShadowMapFace` (a map and the
base bias that goes with it), and parameterized `generateShadowMapFace()` / `shadowFactorAt()` helpers
working on **one** map. The public `generateShadowMap(World)` and `shadowFactorAt(...)` delegate to
`final` single-map versions for the directional and spot lights, while `PointLight` overrides them to
loop over its six faces. A trap of the hierarchy: `SpotLight extends PointLight` (to reuse its
position and attenuation), so it re-asserts the single-map behavior explicitly; tests lock it in.

**Bias for perspective maps.** The same slope-scaled bias is used, with a base of
`max(0.02, 0.5 · texel)` in world units, the texel being measured at the near plane. It does not grow
with the distance to the light, so acne may show on very distant surfaces (see the
[backlog](BACKLOG.md#3-shadows)).

<p align="center">
  <img src="images/spot_shadows.jpg" alt="A spot light and a dim moonlight casting shadows" width="560"><br/>
  <em>One perspective shadow map for a spot light — <code>TestLightingSpot3Shadows</code>.</em>
</p>

<p align="center">
  <img src="images/point_shadows.jpg" alt="A point light in an open-top room casting shadows on the floor and walls" width="560"><br/>
  <em>A cube map of six faces for a point light, shadows climbing the walls — <code>TestLightingPoint1Shadows</code>.</em>
</p>

### Soft shadows (percentage-closer filtering)

`ShadowingLight.setShadowFilter()` chooses how the map is read (`ShadowFilter`, per light, valid for
every kind of light, `HARD` by default). `HARD` is the single comparison above: the shadow factor is 0
or 1. `PCF_3X3` computes the **fraction of the 3×3 texels around the sampled position that see the point
lit**: each texel is compared on its own stored depth, and the comparison results (never the depths, nor
the final image) are weighted bilinearly like a depth would be, so the factor changes continuously when
the point moves across the map. In practice this is a weight on each texel of a 4×4 block (the first and
last rows and columns weighted by the fractional part of the position, the middle ones by 1), divided by 9.
The edge of a shadow becomes a penumbra two or three texels wide, without stair steps.

- **Receiver plane depth bias.** Texels of the block are up to two texels away from the point, where a
  tilted surface is deeper (or less deep) than at the point: compared as is, the surface would shadow
  itself (acne). Multiplying the bias to hide it detaches the shadows of the small reliefs (window sills,
  cornices) from their casters, as soon as the bias exceeds their thickness: that was the first version,
  and what UrbanScape showed. The depth expected at each texel is now that of the **plane of the
  receiving surface**: the depth of the point plus the depth gradient of the plane per texel of the
  map, times the offset to that texel. The gradient is measured by projecting the point moved by about
  one texel along the two tangents of the surface (from its normal), which works the same way for an
  orthographic and a perspective map. The correction of a texel is limited to twice the bias (past the
  edge of a small surface, the plane no longer exists), and a surface seen edge-on from the light, whose
  gradient cannot be measured, falls back on a bias `2 · (r + 1)` times larger.
- **Cube seams.** A texel beyond the edge of a face reads the edge texel of that face (clamped), which is
  the depth of the same surface: no light leaks through the seam between two faces of a point light.
- **From the factor to the pixel.** `ShadingConsumer` no longer skips a light or not: it passes the factor
  to `Lighting.accumulateContribution(…, lightFactor)`, which scales the diffuse and specular terms of
  that light (ambient light is not shadowed). A factor of 0 still skips the light.
- **Cost.** Sixteen texel reads per lookup instead of one bilinear read (four texels), and two more
  projections to measure the gradient of the surface.

<p align="center">
  <img src="images/soft_shadows.png" alt="Hard shadows on the left, soft shadows on the right" width="560"><br/>
  <em>Hard (left) and <code>PCF_3X3</code> (right) shadows of a spot light with a coarse map — <code>TestLightingSoftShadows</code>.</em>
</p>

**Current trade-offs:** the penumbra has a fixed width of a few texels (no wider penumbra far from the
object, which would need a search of the occluder, as in PCSS), the soft filter is off by default, and the
tuning constants of the bias are fixed. A point light costs up to six shadow passes per frame, fewer when
some faces are empty.

<p align="center">
  <img src="images/urbanscape_flight.jpg" alt="UrbanScape overview with building shadows" width="560"><br/>
  <em>Directional-light shadows in the <code>UrbanScape</code> demo.</em>
</p>

---

## 8. Multithreading

Aventura renders with all the cores of the processor, while keeping the pipeline readable and the images
**identical to the bit** whatever the number of threads. This chapter describes how the work of a frame is shared,
why it was designed this way, what it requires from the code around it, how it compares with a GPU, and how a Swing
application, which has threading rules of its own, drives the engine. The measurements and the history of the work
are in the [performance audit](PERFORMANCE_AUDIT.md#6-multithreading) (§6, and items D9, MT1 to MT3 of §10.5).

### The threads of a frame

`RenderEngine.render()` is a **synchronous** call: it runs in the thread of the caller, called here the *rendering
thread*, and returns when the image is complete. Inside, the stages that weigh the most are handed to a pool of
*raster threads*, and the rendering thread waits for them at the end of each stage.

| Thread | Created by | What it does |
|---|---|---|
| Rendering thread (the caller of `render()`) | The application | Cutting the tree of the Elements into batches and joining their draw lists, binning the faces by band, front-to-back sort, lines drawn through `Graphics2D` (the `LINE` rendering, normals, axes, light vectors), swap of the buffers, notification of the view; with one thread, all the rest |
| `aventura-raster-1` … `aventura-raster-N` | `RenderEngine`, at the first frame with more than one thread (`BandRasterizer`) | Geometry stage of the main pass and of the shadow maps (transforms, frustum and back-face culling, building of the mipmaps), by batches of Elements; rasterization of the faces (and of the depth-tested edges) of the main pass and of the shadow maps, post-processes (haze and fogs, visible lights), by bands of rows |
| GUI thread (e.g. the Swing EDT) | The toolkit | Displays the front buffer, never touches the engine (see [Integration into a Swing application](#integration-into-a-swing-application)) |

```mermaid
sequenceDiagram
    participant App as Rendering thread
    participant BR as BandRasterizer
    participant W as Raster threads (N)
    opt shadows
        loop each shadowing light / face
            App->>BR: runEach(batches): geometry in the space of the light
            BR->>W: invokeAll
            W-->>App: one DrawList per batch, joined in their order
            App->>BR: rasterize(map)
            BR->>W: invokeAll(workers)
            W-->>BR: all the bands of the map are drawn
        end
    end
    App->>BR: runEach(batches): geometry stage (+ mipmaps)
    BR->>W: invokeAll
    W-->>App: one DrawList per batch, joined in their order (+ sort)
    App->>BR: rasterize(main DrawList)
    BR->>W: invokeAll(workers)
    Note over W: each thread takes a free band,<br/>draws ALL the faces in it, takes the next one
    W-->>BR: all the bands drawn (barrier)
    BR-->>App: statistics merged face by face
    App->>BR: runRows(haze, fogs, visible lights)
    BR->>W: invokeAll
    W-->>App: done
    App->>App: lines, overlays, renderView() (swap)
```

The number of threads is an option of the `RenderContext`: `setRenderThreads(RENDER_THREADS_AUTO)` (0, the
default) for one per processor, `setRenderThreads(1)` to stay in the rendering thread alone (exactly the behavior of
the versions before 3.0), or any `n`. The pool is created once and reused from frame to frame (again only if the
number changes); its threads are daemons, so they never keep a program alive, and `RenderEngine.close()` stops them
earlier.

### Why bands of rows

On a CPU, the obvious split, "one triangle per thread", does not work: two threads drawing two overlapping triangles
write the same pixels of the image and of the Z-buffer. It would need a lock or an atomic operation per pixel (far
too expensive), and the image would depend on which thread wins a tie of depth, which breaks the tests.

Aventura uses the classic **sort-middle** organization instead: each thread **owns a part of the screen**, and draws
there **every face that touches it, in the order of the list**. With a scanline rasterizer, the simplest part is a
band of rows: `TriangleRasterizer.setRows()` limits a triangle to `[firstRow, endRow)`, which it already did for the
edges of the screen. The consequences are the reasons of the choice:

- **No synchronization per pixel**: a pixel of the image or of the Z-buffer is only ever written by the thread of its
  band.
- **A deterministic image**: each pixel sees the faces in the same order as with one thread, so the image, the shadow
  maps and even the statistics are the same for 1, 2, 8 or 16 threads (`TestRenderThreads` checks it in every
  rendering mode). A bug can always be reproduced, and stepped through in a debugger, with `setRenderThreads(1)`.
  This guarantee is absolute. Another one is not to be confused with it: the identity of the images with the previous
  version of the engine, which every pure optimization keeps, and a change of the algorithm may break on purpose, once,
  in a commit of its own (see "Two guarantees" in §8 of the performance audit).
- **Little code, nothing hidden**: the rasterizer and the consumers are unchanged; `BandRasterizer` (≈ 300 lines,
  comments included) holds all the parallelism of the engine.

**Balancing the load.** The bands do not cost the same: a band of sky costs nothing, a band of foreground costs a
lot. So the screen is cut into **more bands than threads** (`BANDS_PER_THREAD` = 4), handed out **dynamically**
(an `AtomicInteger` gives the next free band): a thread whose bands were cheap takes more of them, and all the threads
finish at about the same time. With 2 threads and 2 bands, the prototype gained nothing (the top band was mostly
sky); with 8 bands, ×1.8.

**Binning (December 2026).** Each band used to go through every face of the list and skip those out of its rows
(`TriangleRasterizer.coversNoRow()`). With 20 threads, that is 80 bands, and 80 tests of each of the 36,500 faces of
`GearboxShowcase`, in the main pass and in the shadow map: a cost that grew with the number of threads. Now, before
the threads start, the rendering thread sorts the faces into **bins**, one per band, as the GPUs that draw by tiles
do (`BandRasterizer.bin()`): from the rows of its lowest and highest corners (with a row of margin), each face is
appended to the bins of the bands it may cross, in the order of the list. A band then goes through its own bin only.
A face cut by the near plane has no meaningful projection: it goes into every bin. The image does not change (the
order in each band is kept, the checksums of `PerfBench` are the same); with 20 threads simulated on 2 cores, the
shadow pass of the gearbox went from 96 to about 31 ms and the main pass from 263 to about 195.

**The geometry by batches (December 2026).** The geometry stage cannot be cut by bands: a triangle is not yet on the
screen, it is being put there. It is cut by **Elements** instead, which share nothing they write: the geometry of an
Element writes only into the Element (the projected positions of its vertices, the flags of its triangles), and a
vertex belongs to a single Element (the rule of `prepare()`). `ElementBatches` cuts the tree into **batches**: a
sub-tree of at most a given number of triangles, or else an Element alone followed by the batches of its
sub-Elements, each batch with what it inherits from its parents (the color, the emission, the reflection...). The
size aims at 4 batches per thread, never below 256 triangles. The threads take the free batches one by one
(`BandRasterizer.runEach()`, the same pool); each thread has its own `GeometryStage` (its `ElementTransform`, the edge
topology of its current Element, its counters), each batch its own `DrawList`. The rendering thread then moves the
lists into the list of the frame **in the order of the batches**, which is the order of one thread: same list, same
sort, same image, same statistics (`TestRenderThreads`, `TestElementBatches`). The shadow maps do the same in
`ShadowingLight` (`prepareShadowMapElements()`). The limit: an Element is not cut, so the largest one is the smallest
piece of work (a gear of 7,384 of the 36,500 triangles in `GearboxShowcase`).

**The tools of the JDK, and why these ones.**

| Choice | Reason |
|---|---|
| A fixed pool (`Executors.newFixedThreadPool`) created once | Creating threads at each frame would cost more than it saves |
| A `ThreadFactory` naming the threads `aventura-raster-N`, daemons | Readable in a profiler or a thread dump; never prevents the JVM from ending |
| One `Worker` object per thread, with its own `TriangleRasterizer`, `Fragment` and counters | Nothing mutable is shared between threads; the counters are merged at the end (the Factory idea of the audit: an execution context per thread) |
| `ExecutorService.invokeAll()` as the barrier at the end of a stage | Simple and readable; the exceptions of a worker are passed on to the caller of `render()` |
| One thread per processor by default, not one less | The rendering thread does not compute during `invokeAll()`: it waits |
| No `parallelStream()`, no `ForkJoinPool` | Less control (the common pool is shared with the whole application) and less didactic; the atmosphere used a parallel stream before MT3 and now shares the raster threads |
| No virtual threads | They are made for blocking I/O, not for computation |

**Each band goes through all the faces.** This is the price of the bands: with 4 bands per thread, a face is looked
at by every band, and drawn by the few it touches. `TriangleRasterizer.coversNoRow()` rejects the others before any
work, so the cost stays small, but it grows with the number of threads and of faces. The next level is the **tiles
with binning** of the GPUs of mobile phones (a list of the faces of each tile, built once), listed in the roadmap.

### What makes it correct: the shared state and the Java memory model

Making the engine parallel was mostly **removing hidden shared state**, which the performance audit had listed
(§6, "Prerequisites"): static counters in the constructors of the vectors (D1), the last position cached in the
`ZBuffer` (A3), the accumulator inside `Texture` (A6), the statistics of the `RenderEngine`. The rules that hold
now:

1. **Prepare, then read.** Everything the raster threads read (the `DrawList`, the triangles and their projected
   vertices, the lights, the materials, the textures and their mipmaps, the shadow maps) is prepared by the
   rendering thread **before** the stage starts, and only read during it. This is why the pipeline has two stages
   (D9): geometry into a `DrawList`, then rasterization of the list.
2. **Write only your own rows.** A `FragmentConsumer`, a `BandTask` of a post-process or a shadow consumer writes
   only the pixels of its band. A consumer that keeps nothing between two calls (`DepthOnlyConsumer`) can be shared;
   the others are created per face and per band.
3. **Hand over through the executor.** In Java, a write made by one thread is not guaranteed to be seen by another
   without a *happens-before* relation. Here it is given by the `ExecutorService`: what the rendering thread wrote
   before `invokeAll()` is visible to the tasks, and what the tasks wrote is visible to the rendering thread when
   `Future.get()` returns. No field needs to be `volatile` for that, and there is no lock in the hot loops.
4. **Publish last.** The few objects built lazily are published once complete: `SurfaceMap.buildMipmaps()` is
   `synchronized` and makes the levels visible only when they are all built, the front buffer of `ImageView` is a
   `volatile` reference to an image never modified after the swap.
5. **Create in the thread that uses it.** The `TriangleRasterizer` of a worker is created in its own thread, so that
   the objects of two workers do not sit side by side in memory (*false sharing*: two cores writing the same cache
   line slow each other down), and counters are local variables added to the total at the end.

### What it brings, and its limits

On a laptop with 2 cores (audit §10.5), the main pass goes ×1.8 to ×1.9 faster (PCF shadows ≈ 200 → 110 ms, without
shadows ≈ 48 → 30 ms), the shadow maps ×1.5 to ×1.9, the visible lights 51 → 32 ms, the atmosphere 16 → 9.5 ms;
single-threaded, nothing changed. With 95% of the time parallel, Amdahl's law bounds the gain at about ×6 to ×8 on
8 to 12 logical cores; the bandwidth of the memory, hyper-threading (two logical cores share one core) and the turbo
of a single busy core bring it down to about ×3 to ×5 in practice. Measure in the same power mode (audit §11.1): on a
laptop, the "Balanced" mode of Windows alone costs a factor 1.7.

### Constraints and limitations

For the **application**:

- **One `render()` at a time per `RenderEngine`.** It is not reentrant; call it from one thread (or serialize the
  calls).
- **Do not change the scene during `render()`.** The `World` and its `Element`s, the `Lighting`, the `Camera`, the
  `RenderContext`, the `Texture`s are read by all the threads during the frame, without locks. Change them between
  two frames, in the thread that calls `render()` (or hand the changes over to it, as `SceneViewer` does). A change
  is taken into account by the next `render()` ("Refresh, don't cache", §13).
- **Two engines must not render the same `World` at the same time.** Part of the state of the pipeline is still
  stored in the model (`Vertex.prj_position` and the projected vertices, audit D4): two `RenderEngine`s, or a
  `RenderEngine` and another computation, would overwrite each other. Two engines on two different worlds are fine.
- **The frame listener of an `ImageView` is called in the rendering thread**, not in the thread of the GUI.

What **stays sequential** today:

- the geometry stage (≈ 1 to 2% of a frame) and the geometry of each shadow map in the space of the light;
- the shadow maps of several lights, and the 6 faces of the cube map of a `PointLight`, one after the other (each
  one is rasterized in parallel; running them side by side needs D4 first);
- the lines drawn through the `Graphics2D` of the view, which is not thread-safe: the `LINE` type, the normals, the
  overlays. A `DrawList` that holds them is executed by the rendering thread alone. The depth-tested edges (`MONOCHROME`,
  `UNLIT` and the lit types with `setRenderingLines(true)`) write their pixels one by one: they are drawn by bands with
  the faces, each line cut at the rows of the band (`ScreenLineRenderer.drawTriangleEdgesDepthTested(..., firstRow,
  endRow)`, December 2026), giving the image of one thread;
- the copy of the image into the window, done by the GUI toolkit.

For **extensions** (§10): a `FragmentConsumer`, a `Material`, a `Fog` or a `BandTask` is **called by several threads
at the same time**. It must keep no state between calls (or only state created per face and per band), write only its
own pixel or rows, and never keep a `Fragment` after `consume()` (§13).

### Compared with a GPU

The design borrows the vocabulary and the stages of a GPU on purpose (§1), and its parallelism follows the same
principle, ownership of the pixels, with very different means.

| | GPU | Aventura (CPU) |
|---|---|---|
| Unit of parallelism | Thousands of lanes, in groups of 32 or 64 running the same instruction (SIMT) | A few to a few tens of threads, each running ordinary scalar Java |
| Who writes a pixel | Any shader core; order and atomicity of the writes guaranteed by fixed-function units (ROPs) | Only the thread of its band: the guarantee comes from the organization, not from hardware |
| Order of the primitives | Guaranteed per pixel by the APIs (OpenGL, Direct3D, Vulkan): the result is as if drawn in order | The same guarantee, by construction: each band draws the faces in the order of the list |
| Rasterization | Fixed-function hardware, often by tiles (binning on mobile GPUs) | `TriangleRasterizer`, plain Java, by bands of rows, the faces binned by band (tiles in the roadmap) |
| Vertex / fragment stages | Programmable shaders, compiled for the GPU | Geometry stage and `FragmentConsumer`s, plain Java objects |
| Post-processes | Full-screen passes or compute shaders | `BandTask`s over rows, on the same threads |
| Hidden surfaces | Early-Z, Hi-Z, in hardware | Front-to-back sort, then the depth test before the shading (audit R5) |
| CPU and GPU | Asynchronous: the CPU fills command buffers, 2 or 3 frames in flight | Synchronous: `render()` returns with a complete image; the double buffer only separates drawing and display |
| Memory | Separate (VRAM), textures uploaded once, very high bandwidth | The Java heap, shared by all; the bandwidth of the memory is the first limit of the scaling |
| Vector instructions | Native | Few: what the JIT vectorizes by itself; the incubating Vector API is not used, to keep the code readable |
| Cost of a frame | A few ms for millions of triangles | Tens of ms for about 50,000 triangles |
| Debugging | Specialized tools, results that may vary between drivers | A debugger, a breakpoint in any stage, bit-identical images with 1 thread |

What Aventura gives up is speed: its order of magnitude stays that of the software renderers of the 1990s, now
spread over several cores. What it keeps is what a GPU hides: every stage, and its parallelism, can be read and
changed in plain Java, and runs wherever a JVM runs, without a driver, OpenGL or a native library.

### Integration into a Swing application

Swing has its own rule: it is **single-threaded**. Its components are created, read and changed only on the *Event
Dispatch Thread* (EDT), which also runs the listeners of the mouse and the keyboard, the `javax.swing.Timer`s and the
painting. Whatever runs long on the EDT freezes the window: the events pile up and nothing is repainted. The engine
and Swing meet at two points only:

- **`SwingView`** (an `ImageView`, so double buffered): the engine draws into the back buffer; at the end of the
  frame, `renderView()` swaps it to the front buffer and `frameRendered()` calls `component.repaint()`. `repaint()`
  is one of the few Swing methods that may be called from any thread: it only puts a request into the queue of the
  EDT (several requests merge into one).
- **The `paintComponent()` of the application**, on the EDT, draws `view.getImageView()`: the front buffer, a
  `volatile` reference to an image that the engine never modifies after the swap, so it is read without tearing and
  without a lock.

Two models of application then work, both used by the demos.

**A. Rendering on the EDT** (`TempleRuins`, `StarshipInterior`, `FractalLandscape`, `MovingCamera`). The
listeners and the animations change the camera and call `render()` directly, on the EDT.

- *For it*: the simplest code. The scene is only ever touched by one thread, the EDT, so there is nothing to
  synchronize: the application code stays single-threaded and only the engine is parallel inside `render()`. The
  raster threads do the heavy work while the EDT waits, so no core is lost.
- *Against it*: the window does not respond during a frame. This is acceptable while a frame takes a few tens of
  ms (≈ 37 ms for `TempleRuins` on a 20-thread laptop); beyond 100 ms or so, the application feels slow, and a long
  loading freezes it.
- *The pace of an animation*: rather than a `Timer`, whose ticks make the EDT wait up to one period (and the clock of
  Windows is coarse even with a 1 ms delay), `TempleRuins` chains its images with `SwingUtilities.invokeLater()`:
  each step puts the next one at the end of the queue, after the repaint it requested and after the events that came
  meanwhile. The window stays usable between two images, and 14% more images are displayed (audit §11.2). The camera
  moves by the time elapsed, not by the number of images.

**B. A dedicated rendering thread** (`SceneViewer`). The EDT renders nothing.

```mermaid
sequenceDiagram
    participant EDT as Swing EDT
    participant S as ViewState (AtomicReference)
    participant R as Rendering thread
    participant RE as RenderEngine (+ raster threads)
    EDT->>S: new immutable state (mouse, menu)
    EDT->>R: requestRender() (at most one pending)
    R->>S: read the LATEST state
    R->>R: apply it to the scene, camera, RenderContext
    R->>RE: render()
    RE->>EDT: repaint() (via SwingView)
    EDT->>EDT: paintComponent(): draw the front buffer
    R->>EDT: invokeLater(title, menus, errors)
```

- The EDT only records what the user asks for, in an **immutable** `ViewState` held by an `AtomicReference`, and
  requests a rendering. Requests made during a frame **collapse into one** more frame, of the latest state.
- One single background thread **owns** the scene, the camera and the `RenderEngine`: it is the only one to change
  them, between two frames, so the rule "do not change the scene during `render()`" holds by construction.
- What goes back to Swing (title, menus, error dialogs) goes through `SwingUtilities.invokeLater()`.
- *For it*: the window always responds, even for a slow scene or the loading of a new one; a slow scene just shows
  fewer images. *Against it*: two threads, an explicit hand-over of the state, and more care.

**The rules, whatever the model:**

| Do | Do not |
|---|---|
| Call `render()` from one thread: the EDT (model A) or a thread that owns the scene (model B) | Call `render()` from `paintComponent()`: painting must stay short, and Swing paints when it decides |
| Change the scene in the thread that renders, between two frames | Change the camera or the elements from the EDT while another thread renders (model B) |
| Touch the Swing components on the EDT only, through `invokeLater()` from the rendering thread | Update a label or a menu from the rendering thread or from a frame listener |
| Draw `getImageView()` in `paintComponent()` | Read the back buffer, or keep an image obtained from the view across frames with image reuse on (below) |
| Stop the animations (`Timer`, chain of `invokeLater()`) and the rendering thread when the window closes | Rely on `close()` to end the program: the raster threads are daemons anyway |

**Image reuse.** `ImageView.setImageReuse(true)` recycles three images instead of allocating one per frame (a
1280 × 720 image is 3.7 MB). An image handed to the GUI is drawn into again **two frames later**, so it must be
painted by then. In model A, this holds by construction: rendering and painting both run on the EDT, one after the
other, and the demos turn it on. In model B, the EDT may be late (a slow paint, a scaled screen); `SceneViewer` keeps
the default, a new image per frame.

**The number of threads.** The default, one raster thread per processor, suits both models: in model A the EDT
waits during the rasterization; in model B it is mostly idle. An application whose own interface is busy (a large
table, an editor beside the 3D view) can leave it a core with `setRenderThreads(availableProcessors() - 1)`.

**Other toolkits.** The same principles apply to JavaFX or SWT, which also have a single GUI thread: render in a
thread of the application, register `ImageView.setFrameListener()`, and hand the image over with
`Platform.runLater()` (JavaFX) or `Display.asyncExec()` (SWT), converting it if needed.

---

## 9. Configuration: the two contexts

All render parameters live in two objects passed to the `RenderEngine`. Swapping a context
re-renders the **same scene** differently, from a cheap wireframe preview to full shading with
textures and shadows.

```mermaid
flowchart TB
    subgraph PC["PerspectiveContext — how to project"]
        direction LR
        p1["PerspectiveType: FRUSTUM | ORTHOGRAPHIC"]
        p2["view-plane width × height"]
        p3["near · far"]
        p4["pixels per unit → image size"]
    end
    subgraph RC["RenderContext — how to rasterize"]
        direction LR
        r1["RenderingType: LINE | MONOCHROME | UNLIT | FLAT | INTERPOLATE"]
        r2["textures on/off"]
        r3["shadows on/off"]
        r4["back-face culling on/off"]
        r5["overlays: lines, axes,<br/>normals, light vectors"]
    end
    PC --> RE[RenderEngine]
    RC --> RE
```

| Rendering type | Normals used | Look | Relative cost |
|---|---|---|---|
| `RenderingType.LINE` | none | wireframe, hidden edges visible | ● |
| `RenderingType.MONOCHROME` | none | hidden-line wireframe: single fill colour, depth-tested edges (all, or the sharp ones) | ●● |
| `RenderingType.UNLIT` | none | element colours or textures, no lighting | ●● |
| `RenderingType.FLAT` | one per face | shaded, faceted | ●●● |
| `RenderingType.INTERPOLATE` | per vertex, per pixel | shaded, smooth | ●●●● |

Textures (`setTextureProcessing`) and shadows (`setShadowing`) are options, not rendering types:
textures apply to `UNLIT`, `FLAT` and `INTERPOLATE`, shadows to `FLAT` and `INTERPOLATE` (no shadow
map is computed for the other types). `MONOCHROME` fills the faces with `setMonochromeColor()`
(default `null`: the `World` background colour, the classic hidden-line look) and always draws the
edges in the element colour. Its edges, and those of `UNLIT`, `FLAT` and `INTERPOLATE` with
`setRenderingLines(true)`, are **depth-tested** (`ScreenLineRenderer.drawTriangleEdgesDepthTested`, with a small
depth tolerance against z-fighting): hidden by the faces in front of them. Those of the lit types were not before
December 2026.

**Sharp edges** (December 2026). By default every edge of every triangle is drawn: the mesh as it is made, the
diagonals of the faces, the facets of a cylinder. `setEdgeAngle(degrees)` draws only what a draftsman would draw:
the edges between two faces that make an angle above it, the borders of the open surfaces, and the **silhouettes**,
between a face turned towards the eye and one turned away (the outline of a sphere, of a cylinder). The neighbour
of each edge is found once per Element (`EdgeTopology`: the edges are matched by the places of their ends, rounded to
a fine grid, so that two vertices at the same place, one per face, make one edge); its silhouettes are found at each
frame, from the facing of the triangle on the other side. A sharp edge seen from two faces is drawn once.
`setEdgeColor()` gives the edges a colour of their own (black over the shading, for the look of a CAD rendering).
Tested by `TestSharpEdges`. The edges are drawn by bands of the screen with the faces, by all the threads (§8): the same
image as one thread, checked by `TestSharpEdges`.
The former `PLAIN` type (interpolated normals, texture always forced) was removed in September 2026:
use `FLAT` for a faceted look, or `INTERPOLATE` with `setTextureProcessing(true)`.

The on/off options are booleans with chainable setters (`setShadowing(true).setTextureProcessing(true)`).
Presets cover common cases, for example `RENDER_STANDARD_INTERPOLATE`,
`RENDER_STANDARD_INTERPOLATE_SHADOWS`, `RENDER_STANDARD_FLAT` and `RENDER_MONOCHROME`. They are **immutable**
(setters throw `IllegalStateException`): copy one with `new RenderContext(preset)` to customize it.

`PerspectiveContext` currently holds both the lens (the `Perspective`: view volume and projection,
in world units) and the raster size (pixels, derived through a pixels-per-unit ratio). Changing the
`Perspective` afterwards (e.g. `setWidth()` to zoom) maps the new volume onto the same image. To
change the image size (e.g. to follow a window), resize the view with `GUIView.resize(w, h)`: like
any change around the engine (camera, elements, lights), it is taken into account by the next
`render()`, which resizes the `PerspectiveContext`, adapting the `Perspective` according to its
`ResizeMode` (`setResizeMode()`; `KEEP_HEIGHT`, the default: same vertical field of view;
`KEEP_SCALE`: same pixels per unit, a larger image shows more of the scene), and reallocates the
main ZBuffer. Splitting it into a `Perspective` and a `Viewport` is
planned (see the roadmap).

**Switching the projection while the application runs** (December 2026). `setPerspectiveType(type)` replaces the
`Perspective` by one of the other type, with the same bounds; the `RenderEngine` reads the `Perspective` of its
context at each frame (`ViewProjection`, built from the camera and the context), so the next `render()` draws the
other projection, as a CAD software switches a view between perspective and orthographic. The same window does not
show the same thing in both: a frustum widens from the eye and its window, on the near plane, is small, while an
orthographic projection shows the size of its window at every distance. So the window is usually resized at the same
time, to keep the subject at the same size on the screen: `setPPU(ppu)` sets the pixels per unit and resizes the
window for the current number of pixels (pixels / ppu). Under an orthographic projection, it is the zoom, the scale of
the drawing: moving the camera closer changes nothing to the size of what it sees. The highlights and the reflections
of an orthographic view are computed with parallel rays (the direction towards the eye is the same for every point,
opposite to the line of sight), as if the eye were infinitely far away; the haze, the fogs and the visible lights are
not drawn, and the background gradient takes the color of the line of sight (see §6). Tested by
`TestOrthographicView`; used by `GearboxShowcase` (Camera menu).

---

## 10. Extension points

```mermaid
flowchart LR
    subgraph EXT["You implement / extend"]
        E1["GenerativeElement<br/>new shape"]
        E2["Material<br/>new surface model"]
        E3["FragmentConsumer<br/>new per-pixel pass"]
        E4["GUIView<br/>new display backend"]
        E5["Light / ShadowingLight<br/>new light type"]
        E6["Fog<br/>new kind of fog"]
    end
    subgraph CORE["Aventura core"]
        C1[Element / World]
        C2[ShadingConsumer]
        C3[TriangleRasterizer]
        C4[RenderEngine]
        C5[Lighting]
        C6[AtmosphereRenderer]
    end
    E1 --> C1
    E2 --> C2
    E3 --> C3
    E4 --> C4
    E5 --> C5
    E6 --> C6
```

| To add… | Extend / implement | What you write | Example |
|---|---|---|---|
| A shape | `GenerativeElement` | `generateVertices()`, `generateTriangles()` (compiler-enforced); override `calculateNormals()` for smooth shapes | `Sphere`, `Torus`, `Trellis` |
| A material | `AbstractMaterial` (or `Material`) | `baseColorAt(Fragment)`; the fragment gives position and normal for triplanar, Fresnel…; specular, ambient and emission come with `AbstractMaterial` | `TexturedMaterial` |
| A pass | `FragmentConsumer` | `consume(Fragment)` — e.g. a normal buffer, an ID buffer for picking | `DepthOnlyConsumer` |
| A display | `ImageView` (or `GUIView`) | `frameRendered` (or `initView`, `drawPixel`, `drawLine`, `renderView`) | `SwingView` |
| A light | `Light` or `ShadowingLight` | `getLightVectorAtPoint`, `getIntensity` (+ shadow map); override `sample` when direction and intensity come from one computation | `SpotLight` |
| A map | `SurfaceMap` | storage of the values, `buildLevels()` (mipmaps), `getMemorySize()`, an interpolated read | `Texture` |
| A fog | `Fog` | `getBoundingCenter`, `getBoundingRadius`, `opticalDepth` (exact integral of the density along a ray) | `SphericalFog`, `GroundMist` (cookbook) |

Custom geometry without subclassing is also possible: feed `Element.addVertex()` and
`Element.addTriangle()` directly. The [Geometry Cookbook](GEOMETRY_COOKBOOK.md) details the
contracts of a new shape, inheritance and assembly, with tested examples; the
[Atmosphere Cookbook](ATMOSPHERE_COOKBOOK.md) does the same for the haze, the fogs, their switches and a new kind
of fog (a ground mist).

---

## 11. Quality and testing

Two complementary test families run from Maven:

- **Unit tests (JUnit 4, headless)** — about 830 (about 590 in the engine, 170 in the demos, 70 in the I/O
  module), run by `mvn test`, no display needed.
- **Visual test programs** — ~80 `main()` classes in `com.aventura.test`, checked by eye
  (shapes, meshes, textures, lighting, shadow maps, rasterizer experiments).

```mermaid
pie showData
    title JUnit test methods by area
    "Math: vectors, matrices, quaternions" : 244
    "Lighting (point, spot, shadow maps, visible lights, smoke renders)" : 96
    "Demo logic (camera, flight path, scene geometry, documentation images…)" : 96
    "Rendering (context, rendering types, rasterizer, mipmapping, threads, views)" : 66
    "Atmosphere (haze, fogs)" : 39
    "Camera, perspective, elements, statistics, textures" : 33
    "Transforms (T, R, S)" : 13
    "Geometry Cookbook examples" : 13
    "Atmosphere Cookbook examples" : 10
    "Z-buffer" : 8
```

The math library is the most heavily tested part because every other stage depends on it.
Lighting has both analytical tests (attenuation curves, cone factor, cube-face selection and skipping,
Spot/Point hierarchy) and **smoke renders** of each light type with and without shadows. The rendering types are checked on **off-screen renders**,
pixel by pixel (for example: `UNLIT` gives exactly the base colour, `MONOCHROME` hides the edges
that `LINE` shows, `FLAT` follows the texture option); `TestRenderingModes` shows them all by eye.
Diagnostic counters (`RasterizerStats`, triangle
in/out/back-face counts, shadow-map stats) and the `Tracer` utility help investigate regressions.

The size of a scene is measured by `GeometryStatistics` (`World.getStatistics()`, `Element.getStatistics()`):
Elements, triangles and vertices of a whole tree, its depth, the textures used, their triangles and their memory.
`GeometryReport` formats it as a table, one line per kind of Element of each level, and the `StatisticsWindow` of
the demos adds the timing and the triangle counts of the last image (see the
[statistics of TempleRuins](TEMPLE_RUINS.md#statistics)).

---

## 12. History, limitations and roadmap

```mermaid
timeline
    title Aventura milestones
    2014 : Project created
    2016 : New 3D engine for fractal landscapes
         : Frustum, Matrix4, Z-buffer, normals, first lighting
    2017 : Specular reflection
         : Textures and texture orientation
    2018 : CircularMesh, Disc, demo package
    2020 : KeyFrame and MovingCamera
    2021-2023 : Shadow-map groundwork
              : Orthographic projection, World rebuild
    2024 : Point lights prepared, shadowing branch merged
    2025 : Pipeline refactoring (ModelViewProjection)
         : Shadow-map depth fixes
    2026 : Fragment/Consumer rasterizer, Material
         : Quaternion + slerp, Matrix2, Maven layout
         : SpotLight, UrbanScape, 370+ unit tests
         : Spot and point light shadows (perspective and cube maps), soft shadows (PCF), 430+ unit tests
         : Visible lights: halos, sun with lens flare and light shafts, 470+ unit tests
         : Atmosphere: the haze of the distance, spherical fogs, 540+ unit tests
         : Rendering types: MONOCHROME (hidden-line), UNLIT
         : Multithreading by bands of rows (v3.0.0), TempleRuins, scene statistics, texture mipmapping, 610+ unit tests
         : StarshipInterior, emission maps; GearboxShowcase; metals: specular maps, reflection maps and Fresnel; background gradient; sharp edges and silhouettes; lights without shadows, 720+ unit tests
         : Model files (module aventura-io): the .av3d format, its reader and writer, 830+ unit tests
```

Commit activity reflects this: two intense phases (2016–2017 and 2024–2026) around a quieter period.

```mermaid
%%{init: {"theme": "base", "themeVariables": {"xyChart": {"plotColorPalette": "#1f4e8c", "backgroundColor": "#ffffff", "titleColor": "#1a1a1a", "xAxisLabelColor": "#1a1a1a", "yAxisLabelColor": "#1a1a1a", "xAxisLineColor": "#333333", "yAxisLineColor": "#333333"}}}}%%
xychart-beta
    title "Commits per year"
    x-axis [2014, 2016, 2017, 2018, 2019, 2020, 2021, 2022, 2023, 2024, 2025, 2026]
    y-axis "commits" 0 --> 150
    bar [14, 123, 140, 94, 17, 6, 13, 13, 22, 54, 66, 91]
```

### Known limitations

| Area | Current state |
|---|---|
| Performance | CPU rasterizer, multithreaded by bands of rows (§8); built for clarity, not large scenes (tens of ms for ~50,000 triangles) |
| Shadows | All lights (orthographic, perspective and cube maps); hard edges by default, optional PCF 3×3 with a fixed-width penumbra |
| Materials | Phong (diffuse and specular, a specular map) plus the reflection of a distant environment with a Fresnel term; no bump nor normal maps, no anisotropic highlights, no physically based model, colours clipped at white (no HDR) |
| Lights | Invisible by default; optional halo of point and spot lights, and disc, halo, lens flare and optional light shafts of the sun (`setLightGlow`), hidden by the objects |
| Atmosphere | A haze that depends on the distance only and spherical fogs with a soft edge (one color each, same extinction for each channel, no scattering of the light of the sun), as a post-process (`World.setAtmosphere`, `RenderContext.setAtmosphere`); not in `LINE` rendering nor orthographic |
| Display | Swing is the only toolkit with a dedicated view; others go through `ImageView` and its frame listener. The image is copied into the window by Java's software routines: on a screen scaled by the system (HiDPI, e.g. 200%), it is enlarged at each frame, a few ms per image (BACKLOG §6) |
| Assets | Textures loaded from an image file or a URL (e.g. a classpath resource, `new Texture(URL)`, as the demos do). Model files (`aventura-io`, format 1.1): the World, its atmosphere, its lighting, its cameras, renderings and shots, the shapes read back as plain Elements; the Aventura format only ([MODEL_FILE_IO.md](MODEL_FILE_IO.md)) |
| API | `PerspectiveContext` mixes lens and pixel size (see §9) |

### Roadmap (candidate items)

The detailed list of identified but not yet handled items is kept in [BACKLOG.md](BACKLOG.md).

```mermaid
flowchart LR
    subgraph NOW["Near term"]
        n1[Variable penumbra<br/>PCSS-like]
        n2[Bias growing with distance<br/>for perspective maps]
        n4[Perspective / Viewport<br/>split]
    end
    subgraph NEXT["Mid term"]
        m1[Distance culling of<br/>cube map faces]
        m2[Runnable demo jars,<br/>published engine artifact]
        m4[Bump and normal mapping]
        m5[Texture layers:<br/>decals over a material]
        m3[Rasterization by screen tiles<br/>with binning, shadow maps in parallel]
        m6[Model files: camera, lights,<br/>atmosphere; shapes as parameters]
    end
    subgraph LATER["Ideas"]
        l1[Other GUIView backends<br/>JavaFX, image sequence]
        l2[Haze tinted by the sun,<br/>other phenomena: clouds, rain]
        l3[Model files<br/>glTF]
        l4[Depth of field<br/>as a post-process]
        l5[Curves and animation:<br/>Bézier, B-splines, tracks]
        l6[Collision detection,<br/>bounding volumes]
    end
    NOW --> NEXT --> LATER
```

---

## 13. Contributor conventions

- **Z is up.** Cameras are built with `Vector4.zAxis()` as the up vector.
- **Directional lights are defined by their propagation direction** (from the light towards the scene).
- **New shapes extend `GenerativeElement`**, not `Element`, so missing geometry methods fail at compile time.
- **Never retain a `Fragment`** (or its vectors) after `consume()` returns; copy values out.
- **Transform order is S → R → T** (`M = T · R · S`), composed parent-first down the tree.
- **Refresh, don't cache:** `Camera.updateCamera()` mutates its matrix in place and
  `Perspective` setters replace its projection, so derived matrices go through
  `ViewProjection.refresh()` once per frame. A result kept from one frame to the next must be checked against
  its inputs at each frame, as the shadow map kept by `setStaticShadowCasters()` is (§7), never kept on trust.
- **Textures of the demos are resources** of `aventura-demos`, read from the classpath (`DemoTextures`): a demo runs
  from any directory, and from a jar. The icon of their windows is one too (`DemoIcon`): a new demo calls
  `frame.setIconImages(DemoIcon.images())` (drawing, colors and rules: [BRAND.md](BRAND.md)).
- **Tests must run headless**: Surefire sets `-Djava.awt.headless=true`.

---

*Aventura is © 2014–2026 Olivier Barry, released under the [MIT License](../LICENSE.md).*
