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
| **Scene** | About 36,500 triangles, 8 computed textures (about 4.5 MB, with the specular map of the paint and the environment map of the studio), 2 directional lights (a key light with shadows, a rim light without) and an ambient light, a backdrop in a gradient, a haze |
| **Cameras** | Helicopter (one lap around the gearbox in 72 s, going up and down, closer and farther), orbit at the mouse, close-up on the first stage |
| **Animations** | The gears (3 to 48 turns per minute at the input, slowed down to the image rate against the stroboscopic effect), the inner rings and the cages of the bearings, the exploded view (the shafts lifted out of the casing) |
| **Engine changes** | None for the first version, which used the engine as it was. The second step (December 2026) added to the engine the features that metal asks for, and the demo uses them: specular map, reflection of the environment with the Fresnel term, background gradient, edges over the shading, a light without shadows (§9) |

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
| An orthographic projection switched while the demo runs: `PerspectiveContext.setPerspectiveType()`, its scale set by `setPPU()` | Camera menu (key P), `GearboxShowcase.setOrthographic()`, `gearbox_orthographic.jpg` |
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
6. The second step: the engine features for metal (on the `features` branch), then the demo updated to use them: the
   studio reflected in the metals, the specular map of the paint, the backdrop, the CAD rendering and the technical
   drawing, the rim light without shadows (§5, §6).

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
| Bearings | Cylindrical roller bearings, 90 mm wide, two per shaft; 15 to 19 rollers, their cage turning at 0.40 to 0.42 of the speed of the shaft | `Bearing` |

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
| `Bearing` | A roller bearing: the outer ring, fixed; the inner ring, turning with the shaft; the cage and the ends of the rollers, turning at their own speed |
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
  separates the gearbox from the background. It casts no shadow (`setCastShadows(false)`): from behind they would
  hardly show, and they cost as much as the key light's (§11);
- an **ambient light**, bluish, which keeps the shadows from going black;
- a **backdrop** in a gradient (`World.setBackgroundGradient()`), dark above, lighter at the horizon, behind the gearbox;
- a **floor without end**: a large floor in a haze, which swallows it at about 20 m. The haze has no color of its own:
  it takes for each pixel the color of the backdrop behind it, so that the floor melts into the backdrop without a line
  at the horizon. There is no wall: the studio "cyclorama".

The camera moves, the lights do not: as the helicopter turns, the highlights slide over the teeth and the shafts.

### The materials

| Material | Where | How |
|---|---|---|
| Blue paint, worn | The casing | `GearboxTextures.createPaint()`: a blue close to RAL 5010, faded patches and the grain of a sprayed coat; chips gathered in worn areas, showing the red primer at their edge, the cast iron inside, rust at their bottom; scratches; oil stains and runs. Its **specular map**, computed in the same pass: matte on the paint, shiny on the bare metal of the chips and the scratches, and on the oil (exponent 12) |
| Machined cast iron | The joint plane, the faces and the bores of the bosses | `createMachined()`: light gray, the parallel marks of the milling tool, pores, oil. The joint plane is an Element of its own (`Slab.splitTop()`): shinier than the paint under it (exponent 30), reflecting the studio blurred |
| Turned steel | The shafts, the end plates | `createTurnedSteel()`: the circular marks of the lathe (lines of constant v on a `Tube`); reflects the studio a little blurred (reflectivity 0.35, 1.5 levels of mipmaps) |
| Polished steel | The gears | No texture: a steel color, slightly blue, the highest shininess (exponent 70), and the studio reflected nearly sharp (reflectivity 0.35, 1 level of mipmaps) |
| Brass, steel | The bearings | `createCage()`: one window of the cage, laid around the axis; `createRingMarking()`: the designation engraved on the rings (§6). The rings and the ends of the rollers reflect the studio |
| Aluminium | The name plate | `createNamePlate()`: brushed, the text engraved by Java2D; reflects the studio blurred |
| Concrete | The floor | `createFloor()`: low in contrast, so that it does not take the eye |

Unlike the textures of StarshipInterior, which are gray and take the color of their Element, the paint carries its own
colors: a chip shows three layers, which one color could not tint. The Elements that wear it are white.

### The studio in the metal

Phong highlights alone make polished steel look like gray plastic: a metal shows little color of its own, most of what
it shows is what it reflects. The metals of the demo reflect the studio (`Element.setReflectionMap()`), a panorama
computed by `GearboxTextures.createStudio()` (512 x 256 pixels, equirectangular), which must agree with the scene, or the
metal would reflect a room that is not there:

- above the horizon, the backdrop, the colors of the background gradient;
- below, the floor, lit, lighter than the backdrop from just under the horizon, and dark straight down, where the
  gearbox and its shadow are;
- the **soft boxes** of the lights, where the lights come from: a large warm one for the key light, a tall cool strip
  for the rim light, a dim card on the other side. They make the long bright reflections that slide over the teeth and
  the shafts as they turn. The lights of the scene are DirectionalLights, which have no shape: the soft boxes exist only
  in the metal.

Four choices follow. The **colors of the metals are a little darker** than they were (the gears from 150 to 115 of
gray): the reflection adds its light to theirs. **The reflection must not match the backdrop**: a mirror that reflects
the color of what is behind it vanishes into it. In a first version, the reflected floor faded into the color of the
backdrop at the horizon, the backdrop was lighter, and the metals reflected 55 %: seen from behind, along the shafts,
the camera low, the webs of the wheels reflected the horizon and had the color of the backdrop behind them, as if
transparent. Now the backdrop is darker (it also keeps the shadows on the floor dark, the haze taking its color), the
reflected floor is lighter, and the gears reflect 35 % and keep more of their own shading: they stand out from every
side. The **blur follows the finish**: sharp on the polished gears and rollers, a
little blurred on the turned shafts and the ground rings, blurred on the machined faces and the brushed plate (levels of
the mipmaps of the map). And the **Fresnel term** raises the reflection to 1 at grazing angles: the flanks of the teeth
seen edge on light up. The paint does not reflect: a faint gloss, visible only at grazing angles, cost a fifth of the
image, the paint covering much of it (§11).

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

A web pierced with six round holes is a polygon with holes. It is cut into six sectors, one hole each, and the circle
of the hole is joined to the edge of its sector (inner arc, side, outer arc, side) by rays from the center of the hole:
32 rays at equal angles, plus one through each corner of the sector. Each ray gives a point of the circle and the point
where it leaves the sector (the nearest of its crossings with the arcs and the side lines, `HelicalGear.edgePoint()`).
Seen from the center, the edge is walked once around: the quads never overlap. The walls of the holes are short
cylinders seen from inside, their normals towards the center, smooth.

The first version joined the circle point by point to an edge cut in equal parts: the hole got only 18 points, unevenly
spread (steps of up to 40 degrees where the sides of the sector are long), and its machined bore looked faceted. The equal
steps cost 1,300 triangles for the two wheels (+3.7%). They are symmetric around the axis of the sector, so the two
sectors on each side of a side line put their points at the same places on it: no crack in the web. The test
`testWeb_holesRoundAndNoGapNorOverlap()` adds up the areas of the triangles of a face of the web: the area of the ring
less the holes, within the 1% of the polygons.

### The walls and their half bores

A wall with half circle notches is a region under a curve: its top is z1, or the bottom of the circle where a notch cuts
it. `Slab` cuts it in vertical columns, narrow in the notches; in a notch, the top is a part of a cylinder whose normals
point to its axis. The same class makes the walls, the flanges, the ribs, the floor and the base, with textures laid in
meters so that they have the same scale everywhere.

### Bearings: what turns, and how fast

The outer ring of a bearing is held by the casing; its inner ring turns with the shaft. The rollers roll between the
two without slipping: on the fixed outer ring their point of contact does not move, on the inner ring it moves at the
speed of the inner raceway, w Ri. The center of a roller, halfway, moves at half that speed on a circle of radius
(Ri + Ro) / 2, so the rollers and their cage turn at

```
w cage = w shaft Ri / (Ri + Ro)
```

a little less than half the speed of the shaft (0.40 for the bearings of the input shaft): the classic result of the
kinematics of bearings, an epicyclic train whose planets are the rollers. `Bearing.setShaftAngle()` turns the inner ring
by the angle of the shaft and the cage by that angle times the ratio, called by `ShaftAssembly.setAngle()` with the
shaft.

<p align="center">
  <img src="images/gearbox_bearing.jpg" alt="Gearbox: a bearing of the output shaft" width="800"><br/>
  <em>A bearing of the output shaft: the rings, flush, engraved with their designation; the ends of the rollers, round
  and domed, in the windows of the brass cage, recessed behind them.</em>
</p>

### Bearings: details for a few triangles

Six bearings of 15 to 19 rollers each, their rollers modeled as cylinders (some 6,000 triangles) and their cages with
the windows cut out (some 20,000 more, as the web of a wheel), would weigh as much as the gears. The bearing is made of
what shows, at the lowest cost:

- **The windows of the cage are a texture**, laid around the axis (`Tube.withPolarEnds()`: u around, v from the inner
  to the outer radius, a whole number of segments per window). The number of rollers is chosen so that a window is
  square on the bearing (as many as the height of the cage fits on its middle circle), and the texture is square: the
  windows are not stretched.
- **The ends of the rollers are geometry**: one disc of 10 triangles per roller and per face, 2,000 triangles for the six
  bearings. Their normals lean outwards at the edge of the disc: lit, a flat disc looks slightly domed, like the
  chamfered end of a real roller, and catches the light like steel. They turn with the cage, which a texture would do
  too, but they also have their own highlights, which a texture would not.
- **The depths step back**, as on a real bearing: the rings are flush with the face of the bearing, the ends of the
  rollers 8.5% of the width behind (8 mm), the cage 10% behind. The shadows of the key light fall in the steps.
- **The designation is engraved on the faces of the rings** (`createRingMarking()`, drawn by Java2D like the name plate,
  laid twice around): on the inner ring, it is what shows that the ring turns. The face seen from -Z gets its u reversed
  (`Tube.polarAnnulus()`), so that the text reads the same way on both faces instead of being mirrored on one.

### The stroboscopic effect

An animation shows the gears at instants, a few times per second, like a stroboscope. The teeth all look alike: from
one image to the next, the eye matches each tooth with the nearest tooth of the next image, which is not necessarily the
same one. If a tooth moves by less than half a tooth between two images, the gear is seen turning the right way; by
more than half a tooth, it seems to turn backwards; by exactly one tooth, it seems to stand still: the "wagon wheel" of
the westerns, and the theorem of Nyquist and Shannon (a pattern must be sampled at least twice per period).

The fastest pattern is the teeth of pinion 1: at 24 turns per minute and 15 images per second, they move by half a
tooth per image, and the illusion begins (Olivier saw it when testing the demo; the rate of the images, which changes
with the view, made it come and go). `advanceGears()` therefore slows the gears down when the images come too slowly:
at most a quarter of a tooth of pinion 1 per image, a margin under the half since the rate of the images varies. The
title shows the speed the gears really have, and the speed asked. The protection can be switched off in the Gears menu,
to show the effect.

### Shadows that move sometimes

The shadow maps are kept from one image to the next (`setStaticShadowCasters(true)`): when only the camera moves (the
helicopter with the gears stopped, the orbit), they are not drawn again. When the gears turn or the gearbox comes apart,
`gearboxMoved()` tells the key light (`invalidateShadowMap()`), and its map is drawn again at each image. This is
what sets this demo apart from the others, whose maps are kept (TempleRuins, StarshipInterior but for its door): here
the shadow pass is paid at every image, and it weighed as much as the main pass in the first version (§11).

So the map is sized for that. It covers only the stage (`setShadowingElement()`): the gearbox and the 2.4 m of floor
under it where its shadows fall, not the 60 m floor that fades in the haze. 1024 pixels give texels of about 2.3 mm,
enough for the shadows of the teeth, PCF smoothing them. The rim light casts no shadow (`setCastShadows(false)`): from
behind its shadows hardly showed, and its map, of 512 pixels in the first version, cost as much as the key light's.

### Edges of a CAD software, and a technical drawing

Two renderings of the Rendering menu draw edges (`GearboxShowcase.setRendering()`): the CAD one, thin dark gray edges
over the shading (`setRenderingLines(true)` and `setEdgeColor()`), and the technical drawing, black edges on faces of a
single light gray (the `MONOCHROME` rendering type with `setMonochromeColor()`). Both draw only the edges a draftsman
would draw (`setEdgeAngle(30)`): between faces at more than 30 degrees, the tips of the teeth, the corners of the casing,
and the silhouettes; not the facets of the round surfaces, nor the edges where the surfaces meet without a crease.

Two details of the model had to change for the edges:

- **The floor around the stage is taken out** of the World in these renderings: its five parts meet in lines that would
  cross the floor. The floor of the stage stays, a plate under the gearbox.
- **The ribs are sunk 5 mm into the walls**: their face against the wall was in its plane, and the edges of that face
  flickered over the wall, drawn and hidden by turns, as two coplanar faces do in the depth buffer.

### An orthographic projection, as in a CAD software

A CAD software shows a part in perspective or in an orthographic projection, where all the rays of the view are
parallel: the edges that are parallel in the part stay parallel in the image, and a length has the same size near and
far, as on a drawing. The Camera menu switches between them (key P), for all the cameras: `setOrthographic()` changes
the type of the projection of the `PerspectiveContext` (`setPerspectiveType()`), and the engine follows at its next
image.

What an orthographic view shows does not depend on the distance of the camera, only on the width of its window: the
scale of the drawing, in pixels per meter (`setPPU()`). Coming closer changes nothing. So that the gearbox keeps its size
when the projection changes, and so that the wheel and the flight of the helicopter still come closer and go farther, the
window is the width that the perspective sees at the distance of the point looked at, with the current field of view
(`orthographicWidth()`, recomputed at each image): what is at that distance keeps its size, what is nearer gets
smaller, what is farther larger, and the vanishing lines straighten up. The highlights and the
reflections of the metals are computed with parallel rays too. The haze is not drawn in an orthographic view: the floor
no longer fades into the backdrop.

<p align="center">
  <img src="images/gearbox.jpg" alt="Gearbox: perspective" width="400">
  <img src="images/gearbox_orthographic.jpg" alt="Gearbox: orthographic projection" width="400"><br/>
  <em>The same view in perspective (left) and in an orthographic projection (right): the shafts, the walls and the
  bearings stay parallel.</em>
</p>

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
| `P` | Orthographic projection or perspective, for all the cameras (§6) |
| Drag, wheel, arrow keys | Turn around the gearbox, come closer: the orbit takes the controls from where the camera is |
| `R` | Reset the camera |
| `+` / `-` | Field of view (presets in the Camera menu: 45 degrees by default, 28 for the close-up) |
| `Space` | Gears turning or stopped |
| `V` | Reverse |
| `X` | Exploded view / assembled (3 s) |
| Gears menu | The speed of the input shaft: 3 to 48 turns per minute (the output shows its speed); no stroboscopic effect (on by default: the gears are slowed down to the image rate, see §6) |
| Rendering menu | In lines: Lines (every triangle), Monochrome (the hidden lines of the engine, every triangle), technical drawing (hidden lines, sharp edges only, §6); shaded: unlit, flat, shading, shading with the edges of a CAD software |
| Effects menu | Textures, mipmapping, specular highlights, reflections of the metals, Fresnel term, shadows, soft shadows, rim light, backdrop (gradient), haze |
| `I` | Statistics, with the rendering times of the last lap of the helicopter |

The title of the window shows the camera, the projection when it is orthographic, the field of view, the speeds of the input and output shafts (the real ones,
and the speed asked if they are slowed down against the stroboscopic effect), and the rendering time. The animation is a chain of images on the Swing thread, each moved by the time elapsed since the
previous one (see TempleRuins): it stops by itself when nothing moves (orbit, gears stopped).

<p align="center">
  <img src="images/gearbox_cad.jpg" alt="Gearbox: shading with edges" width="400">
  <img src="images/gearbox_hidden_lines.jpg" alt="Gearbox: technical drawing" width="400"><br/>
  <em>Left: the shading with the edges of a CAD software. Right: the technical drawing, hidden lines removed, the sharp
  edges and the silhouettes only.</em>
</p>

---

## 8. Tests and documentation images

| Test | What it checks |
|---|---|
| `TestGearboxGeometry` | The sizes of a gear (pitch, tip, root, base radiuses; half a pitch on the pitch circle); the web of a wheel, its round holes, without gap nor overlap; the profile turns counter-clockwise; the triangles of a gear face the side of their normals; **the teeth of the gears in mesh never overlap, and touch**, on both stages; the axes are the sum of the pitch radiuses; the kinematics (ratio, directions); the exploded view; the inner ring and the cage of a bearing turn, at Ri / (Ri + Ro) for the cage, its windows square; the notches of a slab and their normals; a slab and its top split apart; the tubes |
| `TestGearboxShowcase` | The scene and its budget of triangles; images rendered without a window from each camera; the helicopter stays above the gearbox and closes its lap; the gears turn with the time; the shadow maps kept while only the camera moves, drawn again when the gears turn; the exploded view; the rim light switched off, and casting no shadow; no more than a quarter of a tooth per image against the stroboscopic effect; the materials (the metals reflect the studio, the painted faces have the specular map, the joint planes do not); the specular map follows the chips of the paint; the studio agrees with the scene (the soft box where the key light comes from, the backdrop at the horizon and the zenith, the floor below); the renderings of the Rendering menu (edges, colors, the floor taken out and put back); the backdrop |

`DocumentationImages` renders the images of this document (`gearbox*.jpg`) as the demo does, from its cameras.

---

## 9. Features that could be added

### The second step: engine features for metal

Chosen with Olivier before the demo, in this order (see [BACKLOG §2c](BACKLOG.md#2c-materials-for-metal) and
[§5](BACKLOG.md#5-rendering-options)), then the demo updated to use them. **Done in December 2026**: in the engine, on
the `features` branch, with the `castShadows` switch of the rim light (§11), then in the demo (§5, §6):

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
| The standard views of a CAD software | Front, top, side and isometric, in the orthographic projection (§6): the camera along the axes of the gearbox, or along the diagonal of the isometric view (35.26 degrees above the floor, at 45 degrees of the axes) | Small |
| The haze in an orthographic view | So that the floor fades into the backdrop there too: the distance of a pixel read from the depth (backlog §5b) | Engine, small |

---

## 10. Limitations

### Of the demo

- **The rollers do not spin on themselves**: their ends are discs, symmetric, which would look the same turning.
- **At high speeds the gears are slowed down** to the rate of the images, against the stroboscopic effect: the speed
  asked is reached only when the images come fast enough (60 images per second for 48 turns per minute).
- **No oil, no upper casing**: an open, dry gearbox.
- **The metals reflect the studio, not each other**: the environment map is far, the same for every point; a gear does
  not reflect its neighbor, nor the casing around it.
- **The paint does not reflect**, for the time it would cost (§5), and the bosses have no specular map: their machined
  faces are in the same `Tube` as their paint, and one specular map per Element would put the chips on the machined
  faces too.
- **A few edges flicker** in the CAD rendering and the technical drawing, where two faces touch in the same plane (the
  name plate, 3 mm off its wall, at a distance; the walls standing on the base).
- **The wear of the paint does not follow the edges**: the paint is a repeated texture, its chips are spread by noise.
  Real wear is at the edges and the corners, which would need a texture per face, or a mask from the geometry.
- **The rendering runs on the Swing thread**, as in the other demos.

### Of the engine, as met by the demo

| Limitation of the engine | Effect on the demo | Possible evolution |
|---|---|---|
| One specular map per Element (feature B, done) | The machined top of a painted `Slab` needs an Element of its own (`splitTop()`); the bosses have no map | A specular map per triangle, like the texture |
| An environment far away (features A, C, done) | No reflection of the parts in each other | Out of reach of a rasterizer without more passes (a cube map rendered from each part) |
| The shadow pass is paid at every image when the gears turn, and most of it is a fixed cost per light: all the 36,500 triangles transformed in the space of the light (sequentially), then set up for the rasterization (all of them: the shadow pass does not cull faces) | About 20 ms per light in the workspace, whatever the size of the map: the rim light costs as much as the key light (§11) | **Raised in priority** (November 30), all three done (December): the geometry of the shadow maps in parallel (audit MT5), the culling of the faces of closed Elements in the shadow pass (audit R9), a `castShadows` switch per light (backlog §3) |
| Every directional light cast shadows (the switch is done) | The rim light drew a map it hardly needs: about 40% of the shadow pass | `setCastShadows(false)`, used by the demo |
| The shadow maps are drawn again whole when one Element moves | The static casing and floor are drawn again with the gears | A static and a dynamic map per light, the moving casters drawn over a copy of the static one: little gain here, the gears are most of the triangles |
| The edges were drawn by the rendering thread alone (feature D) | The CAD rendering was the slowest of the demo (§11) | Done: the edges are drawn by bands of the screen with the faces (December 2026, §11) |
| `Box` maps its texture once per face | New shapes were needed for the walls (`Slab`) | Texture repetition per face, in world units |

---

## 11. Performance

Measured in the cloud workspace used to write the demo (2 processors), at 1000 x 562 pixels, over a whole lap of the
helicopter with the gears turning (288 images): **214 ms per image on average, 156 to 308 ms**. TempleRuins and
StarshipInterior take 200 and 267 ms in the same workspace.

### The shadows, drawn at each image

The first version of the demo had maps of 2048 pixels (key light) and 1024 (rim light) over 3.6 m of floor: 261 ms per
image over the lap. On Olivier's laptop the statistics of the demo (Camera menu, Statistics) showed where the time went:

```
Frame 72.7 ms (SETUP 2.4, SHADOWS 31.4, GEOMETRY 6.2, MAIN_PASS 31.2, OVERLAYS 1.4, PRESENT 0.1)
```

The shadow pass weighed as much as the main pass, and the demo was slower than the others for a smaller scene. The
phases, measured in the workspace on six images of the flight with the gears turning:

| Maps | SHADOWS | MAIN_PASS | Frame |
|---|---|---|---|
| Key 2048, rim 1024 (first version) | 74 to 77 ms | 170 ms | 261 ms |
| Key 1024, rim 512, stage of 2.4 m (now) | 49.5 ms | 155 to 175 ms | 220 to 245 ms |
| The same, rim light off | 29 ms | 130 to 140 ms | 175 to 185 ms |
| The same, gears stopped (maps kept) | 1 to 2 ms | 145 to 175 ms | 157 to 196 ms |

Halving the maps saved a third of the shadow pass; what remains does not depend on their size: the rim light with a map
of 512 pixels still costs about 20 ms, as much as the key light minus its larger map. This fixed cost per light is the
**geometry of the shadow pass**: every vertex transformed into the space of the light, in the rendering thread alone,
and every triangle set up for the rasterization, all 36,500 of them (the main pass, which culls the faces turned away
from the camera, takes 6 ms for the same triangles). The main pass is shared between the cores; this is not.

What would remove it, all in the engine, **raised in priority by this demo** (see the
[performance audit §12.4](PERFORMANCE_AUDIT.md#124-update-of-november-30-2026-shadows-drawn-at-each-image) and the
[backlog §3](BACKLOG.md#3-shadows)):

| Proposal | Expected effect on this demo | Effort |
|---|---|---|
| A `castShadows` switch per light (backlog §3) | The rim light without shadows: -20 ms in the workspace, -40% of the shadow pass | Small |
| Culling the faces of closed Elements in the shadow pass (audit R9: only the faces turned towards the light, or away from it, which also reduces the acne) | About half of the triangles of each map | Small to medium |
| The geometry of the shadow maps in parallel (audit MT5) | The fixed cost divided by the number of cores | Medium (after MT4); done, see below |

On Olivier's laptop the demo should now be at about 60 ms per image (16 images per second) with the gears turning, to
be measured with the lap times it reports; with the gears stopped, where the maps are kept, about 40 ms.

### Where the rest of the time goes

On six images of the flight (same workspace, first version, each line adding to the previous one):

| Options | ms per image |
|---|---|
| As the demo started (gears turning, two lights with soft shadows, haze, mipmapping) | 272 |
| Gears stopped (the shadow maps are kept) | 194 |
| + hard shadows | 159 |
| + no rim light | 152 |
| + no haze | 181 |
| + no shadows | 157 |
| + no mipmapping | 141 |

The main pass: two lights per pixel with their shadow lookups (nine with soft shadows), a texture read with
mipmapping. The numbers are noisy, up to 20 % (the workspace is shared: the haze cannot cost time when it is off).

### The second step (December 2026)

Same workspace, 48 images along the lap of the helicopter with the gears turning, the new engine in both cases:

| Version | ms per image |
|---|---|
| The first version of the demo (the rim light with its shadows) | 222 to 235 |
| The second step: the rim light without shadows, the metals reflecting the studio, the specular map, the backdrop | 215 to 217 |
| The same, reflections off (Effects menu) | 205 |
| The same, the paint reflecting too (reflectivity 0.06, tried and dropped) | 248 to 264 |
| CAD rendering (edges over the shading) | 311 |
| Technical drawing | 45 |

The shadows of the rim light saved about 20 ms, the reflections of the metals cost about 10: the image is a little
faster than before, and looks like metal. A reflection is not free: the direction of the reflection, an `atan2` and an
`asin` for the map, and a read in two levels of its mipmaps when it is blurred, at every pixel of a reflective surface.
On the gears and the shafts, a small part of the image, it is cheap; on the paint, which covers much of it, it cost 20 %
for a faint gloss, and was dropped. The CAD rendering was slower because the edges were drawn by the rendering thread
alone: the whole rasterization then ran on one core. They are now drawn by bands with the faces (see below). The
technical drawing is fast: no lighting, no texture, no shadow.

### The edges by bands (December 2026)

Measured with `PerfBench` (modes `gearbox`, `gearboxstill`, `gearboxcad`: the World of the demo at 1280 x 720 along
the lap of the helicopter, median of 30 images), before and after the edges were drawn by bands of the screen:

| Mode | Olivier's laptop (20 threads), before | Laptop, after the edges by bands and the binning | Workspace (2 cores), before | Workspace, after the edges by bands |
|---|---|---|---|---|
| `gearbox` (the gears turning) | 66 to 69 ms | **57 to 59 ms** (shadows 12, main pass 33 to 35) | 254 to 274 ms | unchanged (no edges) |
| `gearboxstill` (the shadow map kept) | 50 to 60 ms | 46 to 62 ms (noisy) | 229 to 259 ms | unchanged (no edges) |
| `gearboxcad` (the CAD rendering) | 175 to 185 ms | **49 to 51 ms** | 343 to 370 ms | 245 to 249 ms |

The image is the same: the checksums of `PerfBench` did not change. The CAD rendering now costs about what the
shading alone costs; the drawing of the edges adds little.

Then the faces were **binned** by band (DESIGN.md §8): each band of the screen used to go through all the 36,500
faces, 80 bands with 20 threads, in the shadow pass and in the main pass. Same images; with 20 threads simulated on 2
cores, `gearbox` from 403 to 274 ms per image (the shadow pass from 96 to 32 ms); with 2 threads, from 274 to 257 ms. On
Olivier's laptop, both steps together: `gearbox` from 67 to 58 ms (-14 %), and the CAD rendering from 177 to 50 ms, now
faster than the shading: the floor around the stage is taken out in the CAD rendering (§6), and with it many textured
pixels and much of the haze.

Then the shadow pass left out the faces turned away from the light (performance audit R9): half of the 36,490
triangles of the map, `SHADOWS` from 27-31 to 22 ms on 2 cores. The images change, once, imperceptibly: 0.05 % of
the pixels, by 5 levels of 255 at most, at the edges of the soft shadows; the checksums of the three modes are new.

Then the geometry stages, of the main pass and of the shadow maps, were shared between the threads by batches of
Elements (performance audit MT4 and MT5, DESIGN.md §8): the same images, the checksums unchanged. The tree of this demo
suits it, a few dozen batches with 2 threads, but its largest Element, the gear of 81 teeth (7,384 triangles, a fifth
of the scene), is the smallest piece of work a thread can be given. In the workspace, 2 threads against 1: `GEOMETRY`
from 10.5 to 7.3 ms; with 20 threads simulated on 2 cores, `GEOMETRY` from 12-14 to 9.5-10 ms and `SHADOWS` from 28-31
to 26-27 ms.

On Olivier's laptop (20 threads), R9, MT4 and MT5 together, three runs of each mode (the new reference checksums, the
same with 1 thread and with 20: `gearbox` 4677640266913349985, `gearboxstill` -5298674645368884520, `gearboxcad`
9139414672438874181):

| Mode | Laptop, after the binning (20 threads) | After R9, MT4 and MT5 (20 threads) | The same, 1 thread |
|---|---|---|---|
| `gearbox` | 57 to 59 ms (shadows 12, main pass 33 to 35) | **48 to 52 ms** (shadows 7.1 to 7.4, geometry 3.0 to 3.1, main pass 31 to 35) | 216 to 221 ms (shadows 11 to 12, geometry 4.4 to 4.9, main pass 172 to 177) |
| `gearboxstill` | 46 to 62 ms | **45 to 48 ms** (geometry 2.4 to 3.0) | 203 to 208 ms |
| `gearboxcad` | 49 to 51 ms | **38 to 45 ms** | 180 to 185 ms |

Most of the gain comes from R9: the geometry costs only about 4.5 ms with one thread, so MT4 saves about 1.5 ms, the
fixed costs (waking the threads, joining the lists, the largest gear) weighing as much as the work shared. Its value
is elsewhere: the geometry no longer stays on one core when cores are added. With 20 threads the main pass is 5.2
times faster than with one, the post-processes 6 times, the whole image 4.4 times; the main pass is now two thirds of
the image, and the next target (with its 124 MB allocated per image, audit D2).
