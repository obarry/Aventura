# Gearbox — The Making of a Demo

> How the `GearboxShowcase` demo was built: the model, its gears and their kinematics, its architecture, its graphic
> design, the tricks and the design choices behind it, its user interface, what could be added, its limitations and its
> performance. It is the third "making of", after [TempleRuins](TEMPLE_RUINS.md) and
> [StarshipInterior](STARSHIP_INTERIOR.md): this one is about an object rather than a place, about the materials, and
> about things that move.
> For the engine itself, see the [Design Overview](DESIGN.md).

<p align="center">
  <img src="images/gearbox.jpg" alt="Gearbox: the reducer seen from the helicopter" width="800"><br/>
  <em>The reducer as the demo starts, seen from the helicopter: its upper casing taken off, its gears turning.</em>
</p>

| | |
|---|---|
| **What** | A two stage helical gear reducer, as found in a factory: a cast iron casing painted blue and worn, its upper half taken off to show the gears; three shafts on roller bearings, two pairs of helical gears, a name plate. The gears turn slowly, in the ratio of their teeth |
| **Where** | `com.aventura.demo.gearbox` (12 classes), tests in the same package of the test sources, in the `aventura-demos` module |
| **Run** | `mvn test-compile exec:java -Dexec.mainClass=com.aventura.demo.gearbox.GearboxShowcase` (from the project root, or the class `GearboxShowcase` run from the IDE) |
| **Scene** | About 32,000 triangles, 6 computed textures (about 3 MB), 2 directional lights with shadows (key and rim) and an ambient light, a haze |
| **Cameras** | Helicopter (one lap around the gearbox in 72 s, going up and down, closer and farther), orbit at the mouse, close-up on the first stage |
| **Animations** | The gears (3 to 48 turns per minute at the input), the exploded view (the shafts lifted out of the casing) |
| **Engine changes** | None: this first version uses the engine as it is. The second step adds the engine features that metal asks for (§9) |

## Contents

1. [Goals](#1-goals)
2. [How it was created](#2-how-it-was-created)
3. [The model](#3-the-model)
4. [Architecture](#4-architecture)
5. [Graphic design](#5-graphic-design)
6. [Subtleties, tricks and design choices](#6-subtleties-tricks-and-design-choices)
7. [User interface](#7-user-interface)
8. [Tests and documentation images](#8-tests-and-documentation-images)
9. [Features that could be added](#9-features-that-could-be-added)
10. [Limitations](#10-limitations)
11. [Performance](#11-performance)

---

## 1. Goals

The same four goals as the other demos: look good, teach, use the API as it is, stay interactive. And what this one
adds:

- **A mechanism.** Elements that turn, each around its own axis, inside Elements that move: the kinematics of real
  gears, whose teeth fit into each other at every moment.
- **Exact geometry written from scratch.** Involute teeth on a helix, a web pierced with holes, walls with half bores:
  shapes whose normals come from the mathematics of the surface, not from averaging triangles.
- **Materials.** Worn paint, machined cast iron, turned and polished steel, brass: the demo that shows what the engine
  can do with a light on metal, and what it cannot do yet (§10), which is the brief of its second step.

What the demo shows of the API, beyond the other demos:

| API feature | Where in the demo |
|---|---|
| A tree of Transformations: a Rotation inside a Rotation and a Translation, composed parent first | `Shaft.setAngle()` inside `ShaftAssembly.place()` |
| New shapes with normals given with their vertices, sharp and smooth edges in the same shape | `GearboxShape`, `HelicalGear`, `Tube`, `Slab` |
| Static shadow casters that move sometimes: `setStaticShadowCasters()` and `invalidateShadowMap()` | `GearboxShowcase.gearboxMoved()` |
| A shadow map fitted to a part of the World: `setShadowingElement()` | The stage: the gearbox and the floor around it, not the 60 m floor |
| Two directional lights, one of them switched off on demand (`Light.setEnabled()`) | The key and the rim lights, Effects menu |
| A texture drawn with Java2D: text on a computed texture | The name plate (`GearboxTextures.createNamePlate()`) |
| Textures laid around an axis (polar coordinates) | The cage of the bearings (`Tube.withPolarEnds()`) |
| Hidden lines: the `MONOCHROME` rendering type | Rendering menu, `gearbox_hidden_lines.jpg` |
| A haze as a studio background: the floor fades into the color of the World | `GearboxShowcase.createWorld()` |

---

## 2. How it was created

The demo was written with Claude, from a brief by Olivier with photographs of a gearbox of this kind:

> For the next striking demo of the Aventura engine I would like to make a model of a gearbox similar to this one,
> animated in slow rotation. Show off the textures of the casing and the shine of the metal, with the specular light. A
> casing with signs of wear (its lower part: the upper casing is taken off to show the gears). A helicopter view turning
> around the box would be perfect. Give me further proposals for images that make the most of Aventura while staying
> lean in performance.

The proposals were discussed before any code: the model, the cameras (helicopter, orbit, exploded view, close-up), the
hidden lines of a technical drawing, and the **engine features that metal asks for**: a reflection (environment) map, a
specular map, the Fresnel term, a background gradient, edges over a shaded rendering (§9). Olivier chose to build the
demo first with the engine as it is, then the engine features, then to finish the demo with them; and a realistic
casing with an industrial paint (blue, close to RAL 5010).

The demo was then built in this order, each step checked on images rendered without a window:

1. `HelicalGear` alone, then a pair in mesh: the involute, the helix, and the phase that makes the teeth fit, checked in
   close-up then by the test of the clearances (§6, [The teeth fit](#the-teeth-fit)).
2. `Tube`, `Slab`, the bearings, the shafts, the casing: the whole `Gearbox`, and its kinematics.
3. The textures: the worn paint, the machined faces, the turned steel, the cage, the floor.
4. The application, `GearboxShowcase`, on the model of StarshipInterior: the lights, the cameras, the exploded view.
5. The name plate, the tests, the documentation images, this document.

---

## 3. The model

```
  seen from above (Y towards the top of the page):

            input shaft        intermediate shaft             output shaft
   +y   ====[ ]=====> stub     [ ]                            [ ]
            [#] pinion 1 z19 - [###] wheel 2 z81                              stage 1 (y = +0.12)
             |                 [#]   pinion 3 z20 ----------- [#####] wheel 4 z70   stage 2 (y = -0.07)
   -y       [ ]                [ ]                            [ ]====== stub ====>
          x = -0.64           x = -0.24                      x = +0.30
```

The whole model is in a few constants of `Gearbox` (the axes, the stages, the teeth) and of `Casing` (its sizes). The
shafts are parallel to Y, on the joint plane of the casing (z = 0.62 m), where the casing is split in two: the bores of
the bearings are cut in half there.

| Part | Size | |
|---|---|---|
| Casing | 1.63 x 0.53 x 0.62 m (walls 35 mm), on a base of 1.8 x 0.84 m | `Casing` |
| Stage 1 | Module 8 mm, 19 and 81 teeth, 100 mm wide, axes 0.40 m apart | `Gearbox` |
| Stage 2 | Module 12 mm, 20 and 70 teeth, 160 mm wide, axes 0.54 m apart | `Gearbox` |
| Helix | 15 degrees; opposite hands in a pair, the same hand on the intermediate shaft | `HelicalGear` |
| Ratio | 81/19 x 70/20 = **14.92**: at 12 turns per minute at the input, the output makes 0.8 | `Gearbox.ratio()` |
| Bearings | Cylindrical roller bearings, 90 mm wide, two per shaft | `Bearing` |

<p align="center">
  <img src="images/gearbox_exploded.jpg" alt="Gearbox: the exploded view" width="800"><br/>
  <em>The exploded view: the three shaft lines lifted out of the casing, with their bearings; the half bores of the
  casing, their machined faces.</em>
</p>

---

## 4. Architecture

### Classes

| Class | Role |
|---|---|
| `GearboxShowcase` | The application: the steps of an Aventura program (one method each), the window, the menus, the cameras, the animation |
| `Gearbox` | The model: the casing, the three shaft lines; the kinematics (`setInputAngle()`), the exploded view (`setExplosion()`) |
| `GearboxShape` | Base of the shapes: vertices created with their normal, a triangle turned towards the side it is seen from |
| `HelicalGear` | **New shape**: involute teeth on a helix; a solid pinion, or a wheel with its rim, web, holes and hub |
| `Tube` | **New shape**: a tube between two radiuses, full or a part of it (a cylinder, a ring, the half bosses) |
| `Slab` | **New shape**: a block given by its corners, its top cut by half circle notches (walls, flanges, ribs, floor, base) |
| `NamePlate` | **New shape**: a thin plate whose face carries a texture laid once |
| `Casing` | The lower half of the casing: slabs, half bosses, ribs, nuts, drain plug, name plate |
| `Bearing` | A roller bearing: two rings and the cage, whose texture shows the rollers |
| `Shaft` | The turning part of a shaft line: its cylinders, its gears, its key, its end plates |
| `ShaftAssembly` | A shaft line laid in the casing: the shaft and its two bearings, moved for the exploded view |
| `GearboxTextures` | The textures, all computed |

### The tree of Elements

```
World
├── stage                      what the shadow maps cover
│   ├── gearbox
│   │   ├── casing             slabs, half tubes, nuts, plug, name plate: placed directly, no Transformation
│   │   ├── input shaft line   ShaftAssembly: quarter turn around X (Z becomes Y), then to its axis (+ explosion)
│   │   │   ├── input shaft    Shaft: Rotation around its axis, the angle of the shaft
│   │   │   │   ├── cylinders, pinion 1, key, end plate     Translations along the shaft
│   │   │   ├── bearing        a Translation along the shaft: does not turn
│   │   │   └── bearing
│   │   ├── intermediate shaft line   ...
│   │   └── output shaft line         ...
│   └── floor under the gearbox
└── floor around               four slabs, out of the shadow maps
```

From one image to the next only three Rotations change (the angles of the shafts), and three Translations during the
exploded view. The engine composes the Transformations of the tree, parent first, at each image (see DESIGN.md).

### The steps

`GearboxShowcase.createScene()` follows the steps of the other demos:

1. `createWorld()`: the World, its background and its haze, the `Gearbox`, the floor.
2. `createLighting()`: the key, rim and ambient lights.
3. The Camera.
4. `createPerspectiveContext()`, `createRenderContext()`.
5. The `RenderEngine`.

---

## 5. Graphic design

### A product shot

The other demos are places; this one is an object, lit as in a photographer's studio:

- a **key light**, warm, from the front left and above (azimuth 235 degrees, elevation 52): the main light, the main
  shadows;
- a **rim light**, cool and weaker, from behind and lower: it draws the edges of the teeth and the top of the casing, and
  separates the gearbox from the background;
- an **ambient light**, bluish, which keeps the shadows from going black;
- a **floor without end**: a large floor in a haze of the color of the background, which swallows it at about 20 m.
  There is no wall, no horizon: the studio "cyclorama", without its curved backdrop.

The camera moves, the lights do not: as the helicopter turns, the highlights slide over the teeth and the shafts.

### The materials

| Material | Where | How |
|---|---|---|
| Blue paint, worn | The casing | `GearboxTextures.createPaint()`: a blue close to RAL 5010, faded patches and the grain of a sprayed coat; chips gathered in worn areas, showing the red primer at their edge, the cast iron inside, rust at their bottom; scratches; oil stains and runs. Little shine (exponent 12) |
| Machined cast iron | The joint plane, the faces and the bores of the bosses | `createMachined()`: light gray, the parallel marks of the milling tool, pores, oil. More shine |
| Turned steel | The shafts, the end plates | `createTurnedSteel()`: the circular marks of the lathe (lines of constant v on a `Tube`) |
| Polished steel | The gears | No texture: a steel color, slightly blue, and the highest shininess (exponent 70) |
| Brass and rollers | The bearings | `createCage()`: one window of the cage and the end of its roller, laid around the axis (§6) |
| Aluminium | The name plate | `createNamePlate()`: brushed, the text engraved by Java2D |
| Concrete | The floor | `createFloor()`: low in contrast, so that it does not take the eye |

Unlike the textures of StarshipInterior, which are gray and take the color of their Element, the paint carries its own
colors: a chip shows three layers, which one color could not tint. The Elements that wear it are white.

<p align="center">
  <img src="images/gearbox_side.jpg" alt="Gearbox: the long side" width="400">
  <img src="images/gearbox_name_plate.jpg" alt="Gearbox: the name plate" width="400"><br/>
  <em>Left: the helicopter low along the long side, the bearings in their half bosses. Right: the name plate, the worn
  paint, the key of the output shaft.</em>
</p>

---

## 6. Subtleties, tricks and design choices

### The involute

A tooth flank is an involute of a circle: the curve drawn by the end of a string unwound from the base circle. Two
involute gears touch along a straight line and turn at a constant ratio whatever the point of contact: the reason all
the gears of the world are cut this way. `HelicalGear` follows the standard sizes from the module m: pitch radius
m z / 2, base radius r cos 20°, tip radius r + m, root radius r - 1.25 m. At a radius R the half-thickness of a tooth, as
an angle, is

```
psi(R) = pi / (2 z) + inv(20°) - inv(acos(rb / R)),      inv(a) = tan(a) - a
```

Each flank has four points from the root to the tip; below the base circle (on the small pinions) the flank goes
straight down. The profile of all the teeth turns counter-clockwise with an angle that always increases, which is what
the next two tricks need.

### The helix, and its normals

The profile turns by tan(15°) / r radians per meter along the axis. The flanks are cut into slices along the axis,
enough for the twist of a slice to stay under 0.035 radian: 3 slices for the large wheels, 11 for the pinions, whose
teeth turn faster. Each vertex gets the **normal of the ideal surface**: perpendicular to the profile in its plane,
then tilted along the axis so that it is also perpendicular to the direction of the tooth. A point P of the flank moves
along the helix by (twistRate (Z × P) + Z) per meter, so the normal n must have n.z = -twistRate n.(Z × P). The flanks
are smooth; the tip and the root are sharp edges (two vertices, one per face).

### The teeth fit

Two gears in mesh roll on their pitch circles: their angles turn in opposite directions, in the inverse ratio of their
teeth. But the ratio is not enough: the teeth must fit. When the first tooth of the driving gear points at the driven
gear, a gap of the driven gear must point back at it, half a pitch from its first tooth:

```
theta2 = -(z1 / z2) theta1 + pi - pi / z2
```

`TestGearboxGeometry.testMesh_teethNeverOverlapAndTouch()` checks it as a machinist would: for 40 positions over three
pitches and three slices along the axis, every point of the teeth of one gear is tested against the teeth of the
other (inside a tooth if below its tip and nearer to its middle than half its thickness at that radius). The smallest
clearance is -0.00008 mm on both stages: the teeth touch, and overlap only by the rounding of the floats.

<p align="center">
  <img src="images/gearbox_close_up.jpg" alt="Gearbox: the pinion driving its wheel" width="800"><br/>
  <em>The close-up: pinion 1 (19 teeth) driving wheel 2 (81 teeth), their helixes of opposite hands, the shadows of the
  teeth on the machined joint plane.</em>
</p>

### Normals given with the vertices

A machine part mixes sharp edges and smooth curves. In Aventura a vertex has one normal: a sharp edge needs two vertices
at the same place. Rather than computing normals after the triangles, each surface of the gearbox creates its own
vertices with their exact normal (`GearboxShape.vertex()`), and `calculateNormals()` has nothing to do. The side a
triangle is seen from is told, not worked out by hand: `addTriangle(a, b, c, seenFrom)` puts the vertices in the
counter-clockwise order that turns it that way (as `ShipShape` in StarshipInterior).

### The zipper

The flat faces of a gear lie between the profile of the teeth (hundreds of points) and a circle (two points per tooth).
Both turn around the axis with an increasing angle, so they are joined like the two sides of a zipper: at each step,
the curve whose next point comes first advances by one triangle (`HelicalGear.zip()`). No triangulation library, no
polygon with holes.

### The web and its holes

A web pierced with six round holes is a polygon with holes. It is cut into six sectors, one hole each; the edge of a
sector (inner arc, side, outer arc, side) is joined to the circle of its hole, each point to the point of the circle in
the same direction from the center of the hole. Seen from that center, the edge is walked once around: the quads never
overlap. The walls of the holes are short cylinders seen from inside.

### The walls and their half bores

A wall with half circle notches is a region under a curve: its top is z1, or the bottom of the circle where a notch cuts
it. `Slab` cuts it in vertical columns, narrow in the notches; in a notch, the top is a part of a cylinder whose normals
point to its axis. The same class makes the walls, the flanges, the ribs, the floor and the base, with textures laid in
meters so that they have the same scale everywhere.

### Bearings and their rollers

The rollers are not modeled: 6 bearings with 17 to 31 rollers would be thousands of triangles. Their ends are drawn in
the texture of the cage, one window and its roller, repeated around the axis: `Tube.withPolarEnds()` lays u around
the axis and v from the inner to the outer radius, with a whole number of segments per window.

### Shadows that move sometimes

The shadow maps are kept from one image to the next (`setStaticShadowCasters(true)`): when only the camera moves (the
helicopter with the gears stopped, the orbit), they are not drawn again. When the gears turn or the gearbox comes apart,
`gearboxMoved()` tells the two lights (`invalidateShadowMap()`). The maps cover only the stage (`setShadowingElement()`):
the gearbox and the 3.6 m of floor under it, not the 60 m floor that fades in the haze, which would spread their pixels.

### An exploded view made of three Translations

`Gearbox.setExplosion()` lifts each shaft line out of the casing by a fraction of its own offset, the intermediate one
highest so that its two gears clear the others. The helicopter looks higher, from farther, at the same time, so that the
parts stay in view. The gears go on turning while they float.

### The name plate

A texture can be drawn like any image: the text of the plate is drawn with Java2D in a `BufferedImage` (antialiased),
then copied pixel by pixel into a `Texture`, its alpha mixing a dark ink over the brushed aluminium.

---

## 7. User interface

| Control | Action |
|---|---|
| `H`, `O`, `C` | Helicopter, orbit, close-up (Camera menu) |
| Drag, wheel, arrow keys | Turn around the gearbox, come closer: the orbit takes the controls from where the camera is |
| `R` | Reset the camera |
| `+` / `-` | Field of view (presets in the Camera menu: 45 degrees by default, 28 for the close-up) |
| `Space` | Gears turning or stopped |
| `V` | Reverse |
| `X` | Exploded view / assembled (3 s) |
| Gears menu | The speed of the input shaft: 3 to 48 turns per minute (the output shows its speed) |
| Rendering menu | Lines, hidden lines (Monochrome), unlit, flat, shading |
| Effects menu | Textures, mipmapping, specular highlights, shadows, soft shadows, rim light, haze |
| `I` | Statistics, with the rendering times of the last lap of the helicopter |

The title of the window shows the camera, the field of view, the speeds of the input and output shafts, and the
rendering time. The animation is a chain of images on the Swing thread, each moved by the time elapsed since the
previous one (see TempleRuins): it stops by itself when nothing moves (orbit, gears stopped).

<p align="center">
  <img src="images/gearbox_hidden_lines.jpg" alt="Gearbox: hidden lines" width="800"><br/>
  <em>The Monochrome rendering type: the hidden lines of a technical drawing, and the triangles of the model.</em>
</p>

---

## 8. Tests and documentation images

| Test | What it checks |
|---|---|
| `TestGearboxGeometry` | The sizes of a gear (pitch, tip, root, base radiuses; half a pitch on the pitch circle); the profile turns counter-clockwise; the triangles of a gear face the side of their normals; **the teeth of the gears in mesh never overlap, and touch**, on both stages; the axes are the sum of the pitch radiuses; the kinematics (ratio, directions); the exploded view; the notches of a slab and their normals; the tubes |
| `TestGearboxShowcase` | The scene and its budget of triangles; images rendered without a window from each camera; the helicopter stays above the gearbox and closes its lap; the gears turn with the time; the shadow maps kept while only the camera moves, drawn again when the gears turn; the exploded view; the rim light switched off |

`DocumentationImages` renders the images of this document (`gearbox*.jpg`) as the demo does, from its cameras.

---

## 9. Features that could be added

### The second step: engine features for metal

Chosen with Olivier before the demo, in this order (see [BACKLOG §2c](BACKLOG.md#2c-materials-for-metal) and
[§5](BACKLOG.md#5-rendering-options)), then the demo updated to use them:

| Feature | What it brings to the demo | Cost per pixel |
|---|---|---|
| **B. Specular map** | Matte paint and shiny chips on the same casing; the machined joint plane shinier than the painted walls of the same `Slab` (today one shininess per Element) | One texture read, only where a map is set |
| **A. Reflection map** (environment mapping) | What makes polished steel look like metal: the studio reflected in the teeth and the shafts (today, Phong alone looks like gray plastic) | One texture read along the reflected vector, only on reflective Elements |
| **C. Fresnel term** (Schlick) | Reflections stronger at grazing angles: the edges of the wheels stand out | A few multiplications |
| **E. Background gradient** | The studio backdrop, lighter behind the gearbox, instead of a flat color | Only the empty pixels |
| **D. Edges over the shading** | The depth-tested edges of `MONOCHROME` over `FLAT` and `INTERPOLATE`: the look of a CAD rendering | One line pass |

### And then

| Feature | How | Effort |
|---|---|---|
| Oil in the casing | A dark surface at the bottom, the large wheel dipping in it; with the reflection map, the gears reflected in it | Small |
| The upper casing | Coming down onto the joint plane in the exploded view, or transparent... the engine has no transparency | Medium |
| A motor and a coupling | An electric motor on the input shaft, a coupling with its rubber elements | Medium |
| Bump mapping | The sand of the casting, the marks of the tools in relief (backlog §2) | Engine |
| Depth of field | The close-up, sharp on the mesh, the rest blurred (backlog §5c) | Engine |
| Curves for the camera | The helicopter and the close-up written with the curves of backlog §12 | Engine |

---

## 10. Limitations

### Of the demo

- **The bearings do not turn**: only their inner ring and their rollers would, too small to be seen turning.
- **No oil, no upper casing**: an open, dry gearbox.
- **The wear of the paint does not follow the edges**: the paint is a repeated texture, its chips are spread by noise.
  Real wear is at the edges and the corners, which would need a texture per face, or a mask from the geometry.
- **The rendering runs on the Swing thread**, as in the other demos.

### Of the engine, as met by the demo

| Limitation of the engine | Effect on the demo | Possible evolution |
|---|---|---|
| One shininess per Element | The machined joint plane shines like the painted wall of the same `Slab`; the chips are as dull as the paint | Specular map (feature B) |
| Phong highlights only, no reflection | Polished steel looks like gray plastic away from the highlights | Reflection map and Fresnel (A, C) |
| Every directional light casts shadows | The rim light draws its own shadow map, which it hardly needs | A `castShadows` switch per light (backlog §3) |
| The shadow maps are drawn again whole when one Element moves | With the gears turning, the two maps (2048 and 1024 pixels, 32,000 triangles) are drawn at each image: about a third of the time | A static and a dynamic map per light, the moving casters drawn over a copy of the static one |
| A flat background | The studio has no backdrop | Background gradient (E) |
| `Box` maps its texture once per face | New shapes were needed for the walls (`Slab`) | Texture repetition per face, in world units |

---

## 11. Performance

Measured in the cloud workspace used to write the demo (2 processors), at 1000 x 562 pixels, over a whole lap of the
helicopter with the gears turning (288 images): **261 ms per image on average, 180 to 437 ms**, of the same order as
TempleRuins and StarshipInterior in the same workspace (200 and 267 ms). On Olivier's laptop, where TempleRuins takes
36.5 ms, the gearbox would be of the order of 45 to 50 ms per image, to be measured with the lap times the demo reports
(Camera menu, Statistics).

Where the time goes, on six images of the flight (same workspace, each line adding to the previous one):

| Options | ms per image |
|---|---|
| As the demo starts (gears turning, two lights with soft shadows, haze, mipmapping) | 272 |
| Gears stopped (the shadow maps are kept) | 194 |
| + hard shadows | 159 |
| + no rim light | 152 |
| + no haze | 181 |
| + no shadows | 157 |
| + no mipmapping | 141 |

The shadow maps drawn again at each image cost about 80 ms when the gears turn: two maps of the 32,000 triangles. The
rest is the main pass: two lights per pixel with their shadow lookups (nine with soft shadows), a texture read with
mipmapping. The numbers are noisy, up to 20 % (the workspace is shared: the haze cannot cost time when it is off).
