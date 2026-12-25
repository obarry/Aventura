<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/brand/logo-dark.png">
    <img src="docs/brand/logo-light.png" alt="Aventura 3D" width="480">
  </picture>
</h1>

**Aventura 3D is a lightweight software 3D rendering engine, 100% pure Java: no GPU, no native code, no third-party library.**

![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)
![Java 21+](https://img.shields.io/badge/Java-21%2B-orange.svg)
![Build: Maven](https://img.shields.io/badge/build-Maven-c71a36.svg)

Aventura lets you build a 3D scene through a plain Java API (shapes, textures, lights, shadows, camera), then rasterizes it on the CPU and hands you the pixels: in a Swing window, or straight into a `BufferedImage` you can save, stream or post-process. Because nothing depends on graphics hardware or OpenGL drivers, it runs anywhere a JVM runs, headless servers included.

<p align="center">
  <img src="docs/images/temple_ruins.jpg" alt="The TempleRuins demo: the ruins of a Greek temple on an island, rendered by Aventura" width="800">
</p>

*The `TempleRuins` demo: 56,676 triangles, textures, soft shadows, a visible sun and the haze of the distance, rendered on the CPU at 12 to 107 images per second on a laptop, 27 on average over its helicopter tour (1000 x 562 pixels), with an orbit camera, a fly camera and a helicopter tour. [How it was made](docs/TEMPLE_RUINS.md).*

## Highlights

- **Pure Java, zero runtime dependency.** Only the JDK is needed (`java.desktop` for Swing and image loading).
- **Complete software pipeline.** Model, world and camera transforms, frustum or orthographic projection, triangle rasterization with a Z-buffer and perspective-correct interpolation.
- **Lighting and shadows.** Ambient, directional, point and spot lights (a spot has an aimable cone with a soft or sharp edge), specular highlights, and shadow mapping for every kind of light: orthographic maps for directional lights, perspective maps for spot lights, and a six-face cube map for point lights, with optional soft edges (see [Lights and shadows](#lights-and-shadows)).
- **Atmosphere.** A haze that pales the distance, banks of fog (spherical ones, and your own kinds) that dim what is seen through them, each branch with its own switch, with an exact formula for the fog and a step-by-step tutorial (see [Atmosphere](#atmosphere)).
- **Textures.** Any image format supported by `ImageIO` (JPEG, PNG, GIF...), with per-face textures on boxes and pyramids and control over mapping direction and orientation, wrap modes to repeat a texture like tiles over a large surface (`CLAMP`, `REPEAT`, `MIRROR`), and optional mipmapping (trilinear filtering) so that textures stay smooth, without noise nor flicker, when seen from far away. Surfaces can glow by themselves: a uniform emission color, or an emission map whose bright texels only glow (the lines of a screen, the digits of a dial).
- **Metals and materials.** Specular maps (matte here, shiny there), the reflection of the surroundings from an environment map, sharp or blurred, tinted by the metal, with a Fresnel term that brightens the silhouettes: polished steel, gold or chrome rather than gray plastic.
- **Ready-made shapes.** Box, cube, sphere, cone, cone frustum, cylinder, disc, pyramid, torus and height-field grids (`Trellis`), plus your own geometry from triangles and meshes.
- **Hierarchical scene graph.** Elements can contain sub-elements; translations, rotations and scalings compose down the tree.
- **A math library you can reuse.** `Vector2/3/4`, `Matrix2/3/4`, `Quaternion` (with `slerp`), a Gauss-Jordan solver and geometry helpers, all unit-tested.
- **Several rendering modes on the same scene.** Wireframe (with or without hidden lines, every edge or only the sharp ones and the silhouettes, as a draftsman would draw them), unlit colors or textures, flat (faceted) and smooth (per-pixel) shading, with or without textures and shadows, plus debug overlays (axes, normals, light vectors).
- **Model files.** A separate module, `aventura-io`, saves a `World` to a file and loads it back: the Aventura format (`.av3d`, a readable JSON text, optionally compressed), which keeps the whole tree of Elements with their local matrices, colors and maps, and gives back the same image, pixel for pixel; the Wavefront OBJ format (`.obj` + `.mtl`), to open the models of other programs or give them one; and the STL format (`.stl`, binary or ASCII), the triangles of the models of 3D printing. The engine itself still depends on nothing but the JDK (see [Model files](#model-files)).
- **Display-agnostic.** The engine renders to an abstract `GUIView`. `ImageView` renders into double-buffered `BufferedImage`s with no GUI dependency (image files, headless servers, or any GUI toolkit through a frame listener); `SwingView` adds the repaint of a Swing component.

## Gallery

<p align="center">
  <img src="docs/images/starship_corridor.jpg" alt="StarshipInterior: a corridor of the ship, its pipes and its lamps" width="400">
  <img src="docs/images/starship_screens.jpg" alt="StarshipInterior: the glowing screens of the control room" width="400">
</p>
<p align="center">
  <img src="docs/images/gearbox_bearing.jpg" alt="GearboxShowcase: a roller bearing and the turned steel of its shaft" width="400">
  <img src="docs/images/gearbox_cad.jpg" alt="GearboxShowcase: shading with the edges of a CAD software" width="400">
</p>
<p align="center">
  <img src="docs/images/metals.jpg" alt="TestMetalsAndEdges: a plastic ball, the same varnished, polished steel, rough steel and gold" width="400">
  <img src="docs/images/hello_aventura.png" alt="Hello Aventura: sphere, cone and shadows" width="400">
</p>
<p align="center">
  <img src="docs/images/urbanscape_flight.jpg" alt="UrbanScape: overview with shadows" width="264">
  <img src="docs/images/aventura_demo.jpg" alt="AventuraDemo: textured shapes" width="264">
  <img src="docs/images/aventura_moon_and_earth.jpg" alt="Earth and Moon rendered by Aventura" width="264">
</p>

*Left to right, top to bottom: the `StarshipInterior` demo, lit by its own lamps (a corridor, the screens of the control room, which glow by themselves; see [The Making of a Demo](docs/STARSHIP_INTERIOR.md)); the `GearboxShowcase` demo (a roller bearing, its rollers and its engraved rings, and the whole gearbox shaded with the edges of a CAD software; see [The Making of a Demo](docs/GEARBOX.md)); the materials of `TestMetalsAndEdges` (a plastic, the same plastic varnished, polished steel, rough steel and gold, reflecting a computed studio, see [Metals](#metals-specular-maps-and-reflections)) and the "Hello, Aventura" example below (shadows and specular highlight); then, smaller, the first scenes of the engine: the `UrbanScape` helicopter flight, the `AventuraDemo` textured shapes and the `EarthAndMoon` textured spheres.*

The images of the documentation are rendered off-screen from the scenes of these programs by `com.aventura.demo.DocumentationImages` (in the test sources of `aventura-demos`). Run it from the project root to regenerate them, for instance after a change of the engine:

```bash
mvn test-compile exec:java -Dexec.mainClass=com.aventura.demo.DocumentationImages -Djava.awt.headless=true
```

It writes all the images to `docs/images`; a directory and image names can be given to regenerate only some of them, or to write them elsewhere for a comparison (see its Javadoc).

The same scenes can be explored in a Swing window with `com.aventura.demo.SceneViewer` (with a display, so without the `headless` option):

```bash
mvn test-compile exec:java -Dexec.mainClass=com.aventura.demo.SceneViewer -Dexec.args=urbanscape_flight
```

Drag the mouse to turn the camera around the point it looks at, use the wheel to come closer or move away. The menus switch between the scenes, the rendering types and the shadows, soft shadows, textures, landmarks, light glow, light shafts, atmosphere, haze and fog options, reset the camera (Ctrl+R) and save the image shown (Ctrl+S). The *File* menu saves the scene shown as a model file (Ctrl+Shift+S: the World, its lighting, and the camera where the mouse left it with its lens and the rendering options, as the default shot) and opens a model file (Ctrl+O), shown from its default shot with its own lighting (or from a camera that sees it whole, and a default lighting, for what it does not have), which is added to the scenes (see [Model files](#model-files)). Rendering runs in a background thread, so the window stays responsive with slow scenes. A scene added to `DocumentationImages.scenes()` (a `DemoScene`: world, lights, camera position, rendering and perspective contexts) is available in the viewer without any other code.

## Quick start

### Requirements

- JDK 21 or later
- [Apache Maven](https://maven.apache.org/) 3.9 or later
- A display to run the interactive demos (rendering to an image works headless)

### Build

```bash
git clone https://github.com/obarry/Aventura.git
cd Aventura
mvn clean package
```

This builds the three modules of the project, runs their unit tests and produces three jars:

| Module | Jar | Content |
|---|---|---|
| `aventura-engine` | `aventura-engine/target/aventura-engine-3.6.0.jar` | The rendering engine alone, without any dependency: what an application depends on |
| `aventura-demos` | `aventura-demos/target/aventura-demos-3.6.0.jar` | The demo applications and their textures (in its test sources: the visual test programs, the examples of the cookbooks, the scene viewer and the generator of the documentation images) |
| `aventura-io` | `aventura-io/target/aventura-io-3.6.0.jar` | Reading and writing 3D model files, the `.av3d` format (see [Model files](#model-files)); depends on the engine and on the Gson JSON library, which the engine does not need |

### Run a demo

From the project root: Maven builds the engine, then the demos, and runs the program in `aventura-demos`.

In Windows PowerShell, put each `-D` option in quotes, as PowerShell splits it at the dot: `mvn test-compile exec:java "-Dexec.mainClass=com.aventura.demo.temple.TempleRuins"`.

```bash
# Default demo (Earth and Moon)
mvn test-compile exec:java

# Any other demo or visual test program
mvn test-compile exec:java -Dexec.mainClass=com.aventura.demo.AventuraDemo
mvn test-compile exec:java -Dexec.mainClass=com.aventura.demo.FractalLandscape
mvn test-compile exec:java -Dexec.mainClass=com.aventura.demo.UrbanScape
mvn test-compile exec:java -Dexec.mainClass=com.aventura.demo.temple.TempleRuins
mvn test-compile exec:java -Dexec.mainClass=com.aventura.test.TestSphereTexture

# Or straight from the jars built above (use ';' instead of ':' on Windows)
java -cp aventura-engine/target/aventura-engine-3.6.0.jar:aventura-demos/target/aventura-demos-3.6.0.jar com.aventura.demo.temple.TempleRuins
```

The textures of the demos are resources of `aventura-demos` (`src/main/resources/texture`), read from the classpath: the demos run from any directory, and from the jar as well.

### Import in an IDE

Eclipse, IntelliJ IDEA and VS Code all open the project as an existing Maven project: import the root folder, and the IDE finds the parent `pom.xml` and its two modules, `aventura-engine` and `aventura-demos` (in Eclipse: *File > Import > Maven > Existing Maven Projects*). Each module has its sources in `src/main/java` and its tests in `src/test/java`.

### Pinch to zoom on a Windows touch screen

The demos with a camera you drive (`FractalLandscape`, `TempleRuins`, `StarshipInterior`, `GearboxShowcase`) zoom with the mouse wheel. On a touchpad the pinch works out of the box, because the driver sends it as `Ctrl` + mouse wheel. On a **touch screen under Windows**, it does nothing by default: one finger drags the camera, but two fingers are ignored. To get the pinch, run the demo with this JVM option:

```
-Dawt.touchKeyboardAutoShowIsEnabled=false
```

- In Eclipse: *Run > Run Configurations...*, the configuration of the demo, *Arguments* tab, *VM arguments*.
- With Maven: `mvn test-compile exec:java -Dawt.touchKeyboardAutoShowIsEnabled=false -Dexec.mainClass=com.aventura.demo.gearbox.GearboxShowcase` (in PowerShell, put each `-D` option in quotes).
- From the jars: `java -Dawt.touchKeyboardAutoShowIsEnabled=false -cp ... com.aventura.demo.gearbox.GearboxShowcase`.

**The problem it solves.** Since JDK 10 (JDK-8166772), AWT can show the Windows touch keyboard when a text component is touched. To know that a mouse event comes from a finger, it registers every native window for raw touch input (`RegisterTouchWindow`, on Windows 8 and later). Windows then sends that window raw contacts (`WM_TOUCH`) **instead of** gestures (`WM_GESTURE`). AWT only uses the contacts to mark the mouse events that Windows still makes from a single finger, and drops the rest: the pinch, which needs two contacts, never reaches the application. With the property set to `false`, AWT does not register the window, Windows sends gestures again, and its default handler turns the pinch into `Ctrl` + mouse wheel (`WM_MOUSEWHEEL` with `MK_CONTROL`), exactly as a touchpad does. The demos then zoom with no code of their own: spreading the fingers zooms in, pinching them zooms out.

**What it costs.** The touch keyboard no longer opens by itself when a text component is touched; the demos have no field to type in. The option has no effect outside Windows. Setting it in the code of the demos, so that no run configuration is needed, is in the [backlog](docs/BACKLOG.md#10-embedding-aventura-in-an-application).

## Hello, Aventura

The following program builds a small scene, renders it **off-screen** with shadows and writes a PNG (no window, no texture files needed). It produces the first image of the gallery above.

```java
import java.awt.Color;
import java.io.File;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.engine.RenderEngine;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.DirectionalLight;
import com.aventura.model.light.Lighting;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Cone;
import com.aventura.model.world.shape.Sphere;
import com.aventura.model.world.shape.Trellis;
import com.aventura.view.ImageView;

public class HelloAventura {

	public static void main(String[] args) throws Exception {

		// 1. The world: a floor, a sphere and a cone
		World world = new World();
		world.setBackgroundColor(Color.BLACK);

		Trellis floor = new Trellis(8, 8, 16, 16);
		floor.setColor(new Color(120, 120, 130));
		world.addElement(floor);

		Sphere ball = new Sphere(0.8f, 32);
		ball.setColor(new Color(220, 60, 60));
		ball.setSpecularExp(8);
		ball.setSpecularColor(new Color(180, 180, 180));
		ball.setTransformation(new Translation(new Vector4(0, 0, 0.8f, 0)));
		world.addElement(ball);

		Cone cone = new Cone(1.6f, 0.6f, 32);
		cone.setColor(new Color(60, 120, 220));
		cone.setTransformation(new Translation(new Vector4(2, 1, 0, 0)));
		world.addElement(cone);

		world.build();

		// 2. Light: one directional light (casts shadows) + a bit of ambient light
		Lighting lighting = new Lighting(new DirectionalLight(new Vector3(-1, 0.6f, -0.6f), 1.0f), new AmbientLight(0.15f), true);

		// 3. Camera: eye position, point of interest, "up" vector
		Camera camera = new Camera(new Vector4(6, -7, 4, 1), new Vector4(0, 0, 0.5f, 1), Vector4.zAxis());

		// 4. Display geometry: 0.8 x 0.45 view plane at distance 1, 1000 pixels per unit => 800x450 image
		PerspectiveContext perspective = new PerspectiveContext(0.8f, 0.45f, 1, 100, PerspectiveType.FRUSTUM, 1000);
		ImageView view = new ImageView(perspective); // off-screen: no GUI needed

		// 5. Render (smooth shading + shadows) and save
		RenderEngine engine = new RenderEngine(world, lighting, camera, RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS, perspective);
		engine.setView(view);
		engine.render();

		view.saveImage(new File("hello.png"), "png");
	}
}
```

This program is also in the test sources of `aventura-demos` (`com.aventura.demo.HelloAventura`, where the output file can be given as argument). Compile and run it against the engine built by Maven (use `;` instead of `:` on Windows):

```bash
javac -cp aventura-engine/target/classes HelloAventura.java
java -Djava.awt.headless=true -cp aventura-engine/target/classes:. HelloAventura
```

To show the result in a Swing window instead, use a `SwingView` created with a Swing component (`new SwingView(perspective, frame)`) and draw `view.getImageView()` in its `paintComponent()`, as `EarthAndMoon` does. With another GUI toolkit, keep the `ImageView` and register a listener called with each new frame: `view.setFrameListener(image -> ...)`. To use textures, pass a `Texture` to the shape constructor, either from a file, e.g. `new Sphere(1f, 48, new Texture("images/moon.jpg"))`, or, for an image packaged with your application (in its resources, hence in its jar), from the classpath: `new Texture(MyApp.class.getResource("/texture/moon.jpg"))`, as the demos do.

In the demos and in this example, the **Z axis points up** (it is used as the camera's "up" vector).

## Lights and shadows

A `Lighting` system gathers the lights of a scene. Every light has a color and an intensity factor.

| Light | Model | Shadows |
| --- | --- | --- |
| `AmbientLight` | Uniform light, without direction | Not applicable |
| `DirectionalLight` | Parallel rays, like the sun. Built from the direction in which the light **propagates** (from the light towards the scene) | Yes: one orthographic shadow map per light |
| `PointLight` | Omnidirectional source at a position; the intensity decreases linearly to zero at its maximum distance | Yes: a cube map of six perspective shadow maps (one per face), 512 pixels per face by default; faces that no object can reach are skipped |
| `SpotLight` | A point light aimed along a direction and limited to a cone: full intensity up to the inner half-angle, smooth fade down to zero at the outer half-angle (a sharp edge if both angles are equal) | Yes: one perspective shadow map, built from its position, direction and outer angle (1000 pixels by default) |

A spot light is created from its position, the direction it points to (again the direction of propagation), its maximum distance and its two angles (in radians), and can be re-aimed or reshaped between two renderings:

```java
Lighting lighting = new Lighting(new AmbientLight(0.05f));

Vector4 position = new Vector4(-4, -4, 4, 1);
Vector3 direction = new Vector3(position, new Vector4(-1.5f, 0, 0.3f, 1)); // from the spot towards its target
SpotLight spot = new SpotLight(position, direction, 14, (float) Math.toRadians(30), (float) Math.toRadians(10)); // max distance, outer and inner angles
lighting.addSpotLight(spot);

spot.setLightVector(newDirection);      // re-aim it...
spot.setAngles(outerAngle, innerAngle); // ...and open or close the cone
```

<p align="center">
  <img src="docs/images/spotlights.jpg" alt="Two spot lights: soft edge and sharp edge" width="600">
</p>

*Two spot lights (`TestLightingSpot1`): a white one with a soft edge aimed at the sphere and a warm one with a sharp edge aimed at the cube, over a dim ambient light.*

Shadow maps are only computed when shadowing is enabled in the `RenderContext`. Every kind of light then casts shadows, and each one keeps its own shadow map: the shadows of a sun, of a spot light and of a point light add up in the same scene.

<p align="center">
  <img src="docs/images/spot_shadows.jpg" alt="A spot light casting the shadows of a column and a cone" width="600">
</p>

*A moving spot light with a dim directional moonlight (`TestLightingSpot3Shadows`): the spot lights only part of the floor, and the column and the cone cast their own shadow across it.*

A spot light looks at the scene through one perspective shadow map, whose field of view follows its outer angle. A point light shines in every direction, so it renders six maps, one for each face of a cube centered on it (+X, -X, +Y, -Y, +Z, -Z), and every point of the scene reads the map of the face it lies in. A light can be moved between two renderings (`setPosition`, `setLightVector`, `setAngles`) and its shadows follow:

<p align="center">
  <img src="docs/images/point_shadows.jpg" alt="A point light in an open-top room casting shadows on the floor and the walls" width="600">
</p>

*A point light orbiting in an open-top room (`TestLightingPoint1Shadows`): the shadows of the column, the sphere, the cone and the cube spread on the floor and climb the walls.*

By default the edges of a shadow are hard: a point is either lit or in shadow, which shows as stair steps when the shadow map is coarse. A light can filter its map (percentage-closer filtering, `ShadowFilter.PCF_3X3`): the depths of the 3×3 texels around the point are compared with the depth of the point and the shadow factor is their weighted average, so the edge becomes a penumbra two or three texels wide. It works for every kind of light and costs a few more map lookups per pixel, and it lets a light keep a smaller map without stair steps:

```java
spot.setShadowFilter(ShadowFilter.PCF_3X3); // soft edges (default: ShadowFilter.HARD)
```

<p align="center">
  <img src="docs/images/soft_shadows.png" alt="Hard shadows on the left, soft shadows on the right" width="720">
</p>

*The same spot light with a coarse shadow map (200 pixels), with hard shadows on the left and `PCF_3X3` on the right (`TestLightingSoftShadows`). The moonlight, whose filter is left to its default, keeps its hard edge.*

The resolution of a light's shadow map can be set per light. The size is the number of pixels of the **longest** side of the map; the other side follows the proportions of the area the light covers, so an elongated scene gets a rectangular map with no wasted pixels:

```java
DirectionalLight sun = new DirectionalLight(new Vector3(-1, 0.6f, -0.6f), 1.0f);
sun.setShadowMapSize(2048);  // sharper shadows (default: 1000)
sun.resetShadowMapSize();    // back to the default of this type of light
int size = sun.getShadowMapSize(); // size in use (set or default)
```

The default size depends on the type of light: `getDefaultShadowMapSize()` returns it, and each light class documents its own. It is `ShadowingLight.DEFAULT_SHADOW_MAP_SIZE` (1000 pixels) for directional and spot lights, and `PointLight.DEFAULT_SHADOW_MAP_SIZE` (512 pixels **per face**, six maps in all) for point lights.

A shadow map is drawn again at each frame, which is always right but often the longest phase of a frame. When the objects that cast the shadows do not move, the application can say so, and the map is then kept from one frame to the next:

```java
sun.setStaticShadowCasters(true); // nothing moves in the scene: keep the shadow map
sun.invalidateShadowMap();        // to call after moving an Element, if it ever happens
```

The light still draws its map again by itself when it changes it: a new direction or position, another box (`setShadowingElement()`), another size. Moving the camera does not. The images are exactly the same as without it; only the time changes (the `TempleRuins` demo, whose island never moves, saves its whole shadow pass at each image of its helicopter tour).

### Visible lights

By default a light is only a source of illumination: a point or spot light in the field of view is invisible, you only see what it lights. `RenderContext.setLightGlow(true)` makes the lights visible: a bright core and a soft halo are drawn around each point and spot light, and the objects in front of a light hide it, progressively when only part of it is covered (the share of the core still visible is measured in the depth buffer). The halos are drawn on the finished image, so nothing else in the picture changes, and the option is off by default.

```java
RenderContext rc = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE).setLightGlow(true);

PointLight lamp = new PointLight(new Vector4(0, 0, 2, 1), 10);
lamp.setAppearance(new LightAppearance()   // everything is optional
        .setColor(new Color(255, 200, 120)) // default: the color of the light
        .setGlowRadius(0.7f));              // in world units: the halo shrinks with the distance
```

What is drawn is set by a `LightGlowMode`: `HALO` (core and halo, the default of point and spot lights), `EMISSIVE` (the core only), `NONE`, and `SUN` (the default of directional lights: see below). The mode is the one of the light's `LightAppearance` if it has one, else the one forced for all the lights by `RenderContext.setLightGlowMode()`, else the default of the type of light. The halo of a spot light is dimmer when it is seen from outside its cone. Only lit and unlit rendering types are concerned (not `LINE`), under a frustum perspective, and a light behind the camera is not drawn. A big halo costs a few milliseconds per light on a 1000×560 image.

The sun, a `DirectionalLight`, has no position: it is drawn as a disc and a halo at the point of the sky where its direction points, so it follows the turns of the camera but not its moves. Its size is an angle (`LightAppearance.setSunDiscAngle()` and `setSunGlowAngle()`, in degrees, 1.6 and 9 by default), and it is seen only where the sky is visible: the buildings and the hills in front of it hide it, progressively when an edge goes over the disc. The halo is added over the objects too, like a glow in the air, but the disc is never drawn over an object.

```java
DirectionalLight sun = new DirectionalLight(new Vector3(0.3f, -1, -0.16f), 1f);
sun.setAppearance(new LightAppearance().setColor(new Color(255, 235, 180))); // warm halo
```

The sun also makes a lens flare, the ghosts that a camera lens makes of a bright light in the field of view: four discs and rings of different colors on the line from the sun through the center of the image, so they move opposite to the sun when the camera turns. They are brighter when more of the sun is visible, fade when the sun gets near the edge of the image, and disappear when it is hidden. `setFlareGain()` adjusts them (1 by default, 0 for none).

```java
sun.setAppearance(new LightAppearance().setFlareGain(0.5f)); // fainter ghosts; 0 = no lens flare
```

The sun can also make light shafts (crepuscular rays): beams that seem to spread from the sun through the gaps between the buildings. They are a radial blur of the visible sky towards the sun, computed on a mask four times smaller than the image and spread over it, and they cost more than the other effects (about 15 ms on a 1000×562 image), so they are **off by default**: `setShaftsGain(1f)` turns them on, and `RenderContext.setLightShafts(true)` forces them on every sun (`false` removes them, `null` leaves each light's own gain).

```java
sun.setAppearance(new LightAppearance().setShaftsGain(1f)); // 0 (default) = no light shafts
```

<p align="center">
  <img src="docs/images/sun_street.jpg" alt="TestLightingSun: the sun behind a building, with its halo, lens flare and light shafts" width="600">
</p>

### Metals: specular maps and reflections

Phong highlights alone make a metal look like gray plastic: a metal reflects its surroundings. Give it an environment map, an equirectangular panorama (a photograph, or a studio computed with soft boxes), and a reflectivity: the map is read in the direction of the reflection of the eye, tinted by the specular color, and stronger at grazing angles (the Fresnel term).

```java
Texture studio = new Texture(MyApp.class.getResource("/texture/studio_panorama.png"));
studio.setWrapMode(Texture.WrapMode.REPEAT);        // around, the two edges of the panorama meet

gear.setColor(new Color(70, 74, 80));               // a metal diffuses little: a dark color
gear.setSpecularColor(Reflectivity.STEEL_TINT);     // and tints what it reflects
gear.setReflectionMap(studio, Reflectivity.STEEL);  // 56 % reflected face on, up to 100 % at the silhouettes
ring.setSpecularColor(Reflectivity.GOLD_TINT);      // a gold reflects in yellow
ring.setReflectionMap(studio, Reflectivity.GOLD);
cast.setReflectionMap(studio, 0.4f, 3);             // any value; a rough metal: the map read blurred (mipmap level 3)

casing.setSpecularMap(wearMask);                    // white where the paint is chipped: shiny; black: matte
```

`Reflectivity` names the reflectivity of the common materials (`WATER`, `PLASTIC`, `VARNISH`, `GLASS`, `DIAMOND`, `IRON`, `STEEL`, `CHROME`, `COPPER`, `GOLD`, `ALUMINIUM`, `SILVER`...) and the tints of the metals (`GOLD_TINT`, `COPPER_TINT`...): physical values, to start from and tune (`Reflectivity.STEEL * 0.6f`). The blur is a level of the mipmaps of the map, from 0 (a mirror) up to log2 of its larger side; a fractional level blends two levels.

The specular map is read like the emission map, at the texture coordinates of the surface; it also scales the reflection. `RenderContext.setReflections(false)` and `setFresnel(false)` switch the reflections, or their Fresnel term, off for comparison. The Fresnel term matters most for the surfaces that reflect little face on: a varnish, a lacquer or a glass reflects about 4 % of the light face on (`setReflectionMap(studio, Reflectivity.VARNISH)`), and becomes a mirror at its silhouettes.

`TestMetalsAndEdges` (the third row of the [gallery](#gallery)) turns around a plastic ball, the same plastic varnished, a polished steel, a rough steel and a gold ball on a floor of varnished and matte tiles, then switches the effects off one after the other; Enter shows the environment map they reflect, unrolled.

### A studio: background gradient, lights without shadows, sharp edges

```java
world.setBackgroundGradient(new Color(40, 44, 52), new Color(150, 154, 162), new Color(60, 62, 66)); // zenith, horizon, nadir
rimLight.setCastShadows(false);                     // it lights the edges from behind, and costs no shadow map
context.setRenderingLines(true).setEdgeAngle(25).setEdgeColor(Color.BLACK); // sharp edges and silhouettes, over the shading
```

The gradient moves with the camera like a sky, and the haze fades into the part of it behind each object. A light that casts no shadow draws no shadow map. With an edge angle, only the edges between faces at an angle above it, the borders and the silhouettes are drawn, hidden by the faces in front of them: the look of a technical drawing, in any rendering type that draws edges.

### Surfaces that glow by themselves

A light is not a surface: to make a screen, a dial, an indicator lamp or a neon tube glow in the dark, give the surface an emission. It is added to the shaded color, whatever the lights and the shadows (`color = ambient + lights + emission`), in the `FLAT` and `INTERPOLATE` rendering types. It lights nothing around it: add a light for that.

```java
lamp.setEmissionColor(new Color(120, 255, 170));   // the whole surface glows evenly

screen.setEmissionMap(new Texture(MyApp.class.getResource("/texture/screen_glow.png")));
                                                   // only the bright texels glow, black emits nothing
```

The emission map is an ordinary `Texture`, read at the same texture coordinates as the texture of the surface, with the same wrap mode and mipmapping: it is often the texture of the surface with its dark parts painted black. The emission color, if set too, tints it. Like the color, the emission of an `Element` is inherited by its sub-elements, and a `Triangle` can override it (`Triangle.setEmissionColor()`, `setEmissionMap()`).

`TestEmissionMap` adds a screen and a glowing ball to the spot light scene, with the emission switched on and off in turn.

`TestLightingGlow` shows a lamp circling around the objects of the spot light scene, passing behind them, with the visible lights switched on and off in turn; `TestLightingSun` is a street where the camera turns to bring the sun behind the buildings (with its lens flare and its light shafts); the same scene is `sun_street` in the SceneViewer, where the camera can be moved with the mouse.

## Atmosphere

In a landscape, the far objects look paler and less contrasted than the near ones: the air between them and the eye veils their colors with its own. And in a valley, a bank of fog hides what is in it. Aventura gives both impressions with the `Atmosphere` of the `World` (the air of the scene), which `RenderContext.setAtmosphere(true)` draws (off by default). It is organized like the `Lighting` (one ambient light, several lights): a tree with two branches.

- the **`Haze`**, one per atmosphere: each pixel is blended with the color of the haze by a share that grows with its distance to the camera, read in the depth buffer. The sky is not changed, so the far buildings and hills melt into it;
- the **`Fog`**, as many as you want: a volume at a place of the World, in which the air is thick. `SphericalFog` is a sphere (a center and a radius of action) whose density is the highest at the center and falls to nothing at the surface, so it has no visible edge. It dims what is seen through it, and hides the sky too, which the haze cannot do; a camera that enters it sees it all around.

### Step by step

The scene of this tutorial is [`AtmosphereCookbook`](aventura-demos/src/test/java/com/aventura/cookbook/AtmosphereCookbook.java): a lawn and two rows of pillars, one every 8 units, seen from the start of the row at the height of a walker's eye, under a blue sky. Every step is a few lines on top of the previous one; the picture shows the four atmospheres of the tutorial.

<p align="center">
  <img src="docs/images/atmosphere_steps.jpg" alt="The same avenue of pillars: clear air, with the haze, with a bank of fog, with both" width="800">
</p>

*Clear air (step 1, top left), the haze (step 2, top right), a bank of fog (step 3, bottom left), both (step 4, bottom right).*

**Step 1: clear air.** A `World` has no atmosphere until you give it one, and the sky is its background color: the color the haze will melt the far objects into.

```java
World world = new World();
world.setBackgroundColor(new Color(130, 175, 225));   // the sky
// ... the lawn and the pillars (Box elements), world.build()

RenderContext rc = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE);
```

**Step 2: a haze.** The air itself, everywhere: the farther an object, the paler. `Haze(80f)` is a visibility of 80 units (the contrast of an object falls to 5% there), and `setStartDistance(5f)` keeps the first 5 units clear. Two lines: the atmosphere goes to the `World`, and the `RenderContext` is told to draw it.

```java
world.setAtmosphere(new Atmosphere(new Haze(80f).setStartDistance(5f)));
rc.setAtmosphere(true);   // off by default
```

The pillars at the end of the row melt into the sky, the sky itself is not changed.

**Step 3: a bank of fog.** A volume at a place of the World: its center (here on the lawn, at the height of the eye), its radius of action and the visibility through its densest part, the center. It dims what is seen through it, the sky too, and fades into the clear air with no visible edge.

```java
SphericalFog bank = new SphericalFog(new Vector4(0f, 30f, 2.2f, 1f), 12f, 20f);
world.setAtmosphere(new Atmosphere().addFog(bank));   // the fog alone: addFog() returns the atmosphere
```

**Step 4: both, and switches.** An atmosphere holds one haze and any number of fogs, and each branch has its switch, to wire to a menu of the application:

```java
Atmosphere atmosphere = new Atmosphere(new Haze(80f).setStartDistance(5f)).addFog(bank);
world.setAtmosphere(atmosphere);

atmosphere.setFog(false);    // the fogs are out, the haze stays
atmosphere.setFog(true);     // and back
atmosphere.setHaze(false);   // the haze is out, the fogs stay
bank.setCenter(new Vector4(10f, 30f, 2.2f, 1f));   // a fog is a plain object: move it, render again
```

**Step 5: your own fog.** A `Fog` only gives the optical depth of a ray and a sphere that contains it, so a new kind is one class, and the renderer does the rest. The cookbook writes a `GroundMist`, a layer of mist that hugs the ground, in about 40 lines:

<p align="center">
  <img src="docs/images/ground_mist.jpg" alt="The avenue of pillars in a mist that hugs the ground" width="600">
</p>

The [Atmosphere Cookbook](docs/ATMOSPHERE_COOKBOOK.md) goes further: the contracts of an effect, the toolbox, the five recipes of this tutorial in depth (the haze, the bank of fog, the switches, a fog that moves, a new kind of fog), and how to test an atmosphere; its examples are compiled and tested. A [Geometry Cookbook](docs/GEOMETRY_COOKBOOK.md) does the same for the shapes of the `World`.

### Haze and fog in detail

Everything can be switched, from the largest to the smallest scope: `RenderContext.setAtmosphere()` for all of it, `Atmosphere.setHaze(boolean)` and `Atmosphere.setFog(boolean)` for each branch (all the fogs at once), and `setEnabled(boolean)` on a `Haze` or a `Fog` for just that one. A fog is in the coordinates of the World: it is not attached to the tree of the geometry and does not move with it.

The strength of a haze or of a fog is a **visibility**, like in meteorology: the distance, in the units of the scene, at which the contrast of an object with its background falls to 5% (for a fog, in the densest part of it). Three models give the share of haze `f(d)`: `EXPONENTIAL` (the default, the law of the extinction of light in a homogeneous medium), `EXPONENTIAL_SQUARED` (clear air near the camera, then a faster fading) and `LINEAR` (from the start distance to the visibility). `setStartDistance()` keeps the first units clear, `setMaxFactor()` (0.95 by default) leaves a trace of their color to the farthest objects, and `setColor()` gives the haze a color of its own, which is needed when the background is not a sky (a black background would darken the objects). The distance is the real distance to the camera, so the haze does not change when the camera turns. A fog has a `setColor()` too (a light grey by default). For each pixel, the renderer follows the ray of the eye through the fog up to the surface that was drawn there (up to infinity for the sky) and integrates the density along it: the formula is exact, so the image does not depend on any sampling. A pixel gets `color * exp(-t) + fog color * (1 - exp(-t))`, with `t` the optical depth of the ray in the fog. Several fogs are drawn from the farthest to the nearest, after the haze.

<p align="center">
  <img src="docs/images/haze_compare.jpg" alt="TestAtmosphere: an avenue without and with the haze" width="800">
</p>

*An avenue seen from its start (`TestAtmosphere`), without the atmosphere on the left and with the haze on the right: without it, the last buildings have the same colors as the first ones.*

<p align="center">
  <img src="docs/images/haze_landscape.jpg" alt="The fractal landscape with the haze of the distance" width="800">
</p>

<p align="center">
  <img src="docs/images/fog_compare.jpg" alt="TestFog: the avenue without and with a bank of fog, soft at its edges" width="800">
</p>

*The same avenue with a bank of fog (`TestFog`), without it on the left and with it on the right: a sphere whose density falls to nothing at its surface; the buildings behind it are dimmed, the sky too, the ones in front of it are not.*

<p align="center">
  <img src="docs/images/fog_landscape.jpg" alt="The fractal landscape with two random banks of fog on its hills" width="800">
</p>

*The `FractalLandscape` demo with two banks of fog on its hills (Landscape / Generate fog), and its haze.*

It costs a pass over the image after the rendering, about 2 ms for 1000×562 pixels for the haze, and the same order for each fog that covers the image (a fog only costs where it can be seen: the rectangle where its bounding sphere projects), computed by several threads like the rendering. The sun and its effects are drawn after the atmosphere, so they keep all their brightness. `TestAtmosphere` is an avenue where the camera travels from the first buildings to the last ones, and `TestFog` the same with banks of fog that the camera crosses (one trip with both, one with the fogs only, one with the haze only); the scenes `haze_avenue`, `haze_landscape`, `fog_avenue`, `fog_landscape` and `ground_mist` of the SceneViewer, with its Atmosphere, Haze and Fog options, and the `Haze` and `Fog` items of the `Effects` menu of the `FractalLandscape` demo let you switch them on and off to compare. In `FractalLandscape` there is no fog at first: `Landscape` / `Generate fog` draws one to three banks of fog at random places and sizes on the hills (as many times as you like, until the result pleases you), and the `Fog` item shows or hides them, apart from the `Haze` one.

The model is meant to grow: `Haze` and `Fog` are both an `AtmosphericEffect`, and a new phenomenon (clouds, rain, a mist that hugs the ground...) is a new class, a branch of the `Atmosphere`, and a pass in `AtmosphereRenderer` (see [docs/DESIGN.md](docs/DESIGN.md)).

## How it works

### The scene and the engine

A `RenderEngine` renders one `World` seen through one `Camera`, lit by one `Lighting` system. Two context objects carry every parameter, so the same scene can be rendered cheaply or richly just by swapping contexts:

- `PerspectiveContext`: how the world is projected on screen (frustum or orthographic, view plane size, near and far distances, pixels per unit);
- `RenderContext`: how it is rasterized (wireframe, hidden-line, unlit, flat or smooth shading; textures and their mipmapping; shadows; back-face culling; debug overlays).

```mermaid
flowchart LR
    W["World<br/>(Elements → Triangles)"] --> RE
    L[Lighting] --> RE
    C[Camera] --> RE
    PC[PerspectiveContext] --> RE
    RC[RenderContext] --> RE
    RE["RenderEngine<br/>ElementTransform · ViewProjection"] --> R["TriangleRasterizer<br/>+ ZBuffer"]
    R --> F["Fragment consumers<br/>(shading, textures, shadow lookup)"]
    F --> V["GUIView<br/>(ImageView, SwingView)"]
```

For each frame, every element's vertices are moved through its transformation chain into camera space and then projected. Triangles that are visible are rasterized pixel by pixel: attributes (position, normal, texture coordinates) are interpolated with perspective correction, depth-tested against the Z-buffer, and each surviving fragment is passed to a consumer that computes its color from the material, texture and lights. Shadow maps are produced with the same rasterizer, using a depth-only consumer from the light's point of view.

### Packages

| Package | Role |
| --- | --- |
| `com.aventura.math.vector` | `Vector2/3/4`, `Matrix2/3/4`, `Quaternion` (with `slerp`), Gauss-Jordan solver, geometry helpers |
| `com.aventura.math.transform` | `Translation`, `Rotation` (from axis/angle or quaternion), `Scaling`, composable `Transformation` |
| `com.aventura.math.projection` | Frustum and orthographic projection matrices |
| `com.aventura.model.world` | `World`, hierarchical `Element`, `Triangle`, `Vertex` |
| `com.aventura.model.world.shape` | Built-in shapes: `Box`, `Cube`, `Sphere`, `Cone`, `ClosedCone`, `ConeFrustum`, `Cylinder`, `ClosedCylinder`, `Disc`, `Pyramid`, `Torus`, `Trellis` |
| `com.aventura.model.world.triangle` | Triangle meshes used to generate shapes (`FanMesh`, `FullMesh`, `CircularMesh`, `RectangleMesh`) |
| `com.aventura.model.camera` | `Camera` and its look-at matrix |
| `com.aventura.model.light` | `AmbientLight`, `DirectionalLight`, `PointLight`, `SpotLight`, and the `Lighting` system that gathers them |
| `com.aventura.model.atmosphere` | `Atmosphere` (the air of a `World`) with its `Haze` and its fogs (`Fog`, `SphericalFog`), all `AtmosphericEffect` |
| `com.aventura.model.material`, `com.aventura.model.texture` | Solid and textured materials, image textures |
| `com.aventura.context` | `RenderContext` and `PerspectiveContext` |
| `com.aventura.engine` | `RenderEngine`, `TriangleRasterizer`, `ZBuffer`, fragment consumers |
| `com.aventura.view` | `GUIView` (abstract display), `ImageView` (GUI-independent images), `SwingView`, `MapView` (maps of values) |
| `com.aventura.demo` | Demo applications (module `aventura-demos`) |
| `com.aventura.io` | Model files (module `aventura-io`): `ModelFiles` (load, save), `ModelFormats`, `ModelReader` / `ModelWriter`, `ModelDocument` (the World and its scene, its `Builder`), `SceneCamera`, `Lens`, `Rendering`, `Shot`, `SaveOptions` |
| `com.aventura.io.json` | The Aventura format `.av3d`: `JsonModelReader`, `JsonModelWriter`, and its DTOs (`dto`) |
| `com.aventura.io.obj` | The Wavefront OBJ format `.obj` and its `.mtl` library: `ObjModelReader`, `ObjModelWriter` |
| `com.aventura.io.stl` | The STL format `.stl`, binary or ASCII: `StlModelReader`, `StlModelWriter` |

### Rendering options

| Option (`RenderContext`) | Setter | Values |
| --- | --- | --- |
| Rendering type | `setRenderingType(RenderingType)` | `LINE` (wireframe, hidden edges visible), `MONOCHROME` (hidden-line wireframe: faces filled with a single color, edges in the element color), `UNLIT` (element colors or textures, no lighting), `FLAT` (shaded, faceted), `INTERPOLATE` (shaded, smooth per-pixel, default) |
| Textures | `setTextureProcessing(boolean)` | disabled by default; used by `UNLIT`, `FLAT` and `INTERPOLATE` |
| Shadows | `setShadowing(boolean)` | disabled by default; used by `FLAT` and `INTERPOLATE` |
| Atmosphere | `setAtmosphere(boolean)` | disabled by default; draws the `Atmosphere` of the `World` (its haze and its fogs, see above), not in `LINE` rendering nor under an orthographic perspective |
| Back-face culling | `setBackFaceCulling(boolean)` | enabled by default (applies to closed elements) |
| Wireframe overlay | `setRenderingLines(boolean)` | disabled by default (always on in `MONOCHROME`) |
| Monochrome fill color | `setMonochromeColor(Color)` | `null` by default: the `World` background color |
| Debug overlays | `setDisplayLandmark(boolean)` (axes), `setDisplayNormals(boolean)`, `setDisplayLight(boolean)` | disabled by default |

Common combinations are available as presets such as `RenderContext.RENDER_STANDARD_INTERPOLATE`, `RENDER_STANDARD_INTERPOLATE_SHADOWS`, `RENDER_STANDARD_FLAT`, `RENDER_STANDARD_UNLIT` or `RENDER_MONOCHROME`. Presets are immutable: copy one, then chain the setters to customize it:

```java
RenderContext rContext = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE)
        .setTextureProcessing(true)
        .setShadowing(true);
```

The projection type of a `PerspectiveContext` is given by the `PerspectiveType` enum (`FRUSTUM` or `ORTHOGRAPHIC`).

### Building your own geometry

A shape is a set of triangles. To add a new one, extend `GenerativeElement` and implement `generateVertices()` and `generateTriangles()` (the compiler will remind you if you forget); `build()` and `rebuild()` take care of the rest, including normals. Or skip subclassing and feed `Element.addVertex()` / `Element.addTriangle()` directly. `Trellis` shows how to drive a grid from a height array (see `FractalLandscape`).

The [Geometry Cookbook](docs/GEOMETRY_COOKBOOK.md) covers it in depth: the contracts a new element must fulfill, a new primitive written from scratch, an existing shape enriched by inheritance, and complex objects assembled from sub-elements, with tested examples.

### Measuring a scene

How large is a scene? `World.getStatistics()` (or `Element.getStatistics()` for one branch of the tree) returns its `GeometryStatistics`: number of Elements, triangles and vertices at every level, depth of the tree, textures used with the triangles that use them and their memory. `GeometryReport` makes a text of it, one line per kind of Element of each level:

```java
System.out.println(world.getStatistics());    // 753 elements (72 groups), 56,676 triangles, 36,397 vertices, depth 7, 7 textures (10.7 MB)
System.out.println(GeometryReport.of(world)); // The composition of the geometry, then the textures
```

A demo with a Swing window gets a `Statistics` menu item, a window for the report (with the timing and the triangle counts of the last image) and a print in the console at closing from `com.aventura.demo.StatisticsWindow`, in three lines; see it in `TempleRuins`, and its output in [The Making of a Demo](docs/TEMPLE_RUINS.md#statistics). `FrameTimeStatistics` gives the average, fastest and slowest rendering times of a series of images: `TempleRuins` reports them at each lap of its helicopter tour, to compare rendering options on the same views.

The engine can also print the timing of each image in the console (`Tracer.stats = true`); it is off by default, so that an application that embeds Aventura gets no output it did not ask for.

### Model files

A scene built in Java can be saved to a file and loaded back, with the module `aventura-io` (it depends on the engine and on the Gson JSON library; the engine depends on neither):

```java
ModelFiles.save(world, Path.of("temple.av3d"));                    // a World built by the program

ModelDocument document = ModelFiles.load(Path.of("temple.av3d"));   // the World, and where it came from
World world = document.getWorld();                                  // ready to render: no build() needed

ModelFiles.save(ModelDocument.newDocument(world, lighting), Path.of("temple.av3d"));  // with its lighting
Lighting lit = document.getLighting();                              // the lighting read, null if the file has none

// The whole scene: a shot is a camera (eye, point of interest, lens) with a rendering
SceneCamera camera = SceneCamera.zUp("orbit", eye, poi, Lens.of(perspectiveContext.getPerspective()));
Shot overview = new Shot("overview", camera, new Rendering("quality", renderContext));
ModelFiles.save(ModelDocument.builder(world).lighting(lighting).defaultShot(overview).build(), Path.of("temple.av3d"));

Shot shot = ModelFiles.load(Path.of("temple.av3d")).getDefaultShot();  // null if the file has none
Camera again = shot.camera().toCamera();                                // the same Camera, to the bit
PerspectiveContext lens = shot.camera().getLens().toPerspectiveContext(1000);  // for an image 1000 pixels wide
```

The Aventura format (`.av3d`) is a JSON text, one vertex or triangle per line, that keeps the whole tree of Elements with their **local** matrices, their vertices and normals, their triangles, colors and specular settings, and the table of their maps (textures, emission, specular and reflection maps), referred to by the path of their image relative to the model file, so that a model and its images can move together. Read back, a World gives the same image, pixel for pixel: the 20 scenes of the documentation are checked this way. Options (`SaveOptions`): gzip compression (`.av3d.gz`, or `compress(true)`; the reader recognizes it whatever the name), the textures computed by the program written as PNG images next to the model (`writeComputedMaps(true)`), and the rewriting of a file in a newer version of the format, which is never silent (an `UpgradeConfirmation` asks first). The reader refuses a broken file with a message that says where (`temple.av3d: element 'island20' > 'trees460', triangle 12: vertex index 40 out of range (0 to 35)`), and warns about what it does not know.

The file holds the World, with its atmosphere and, next to it, the scene since format 1.1: the lighting (every kind of light with its shadow settings and its appearance), the cameras with their lens (no pixels: the application chooses the size of its image), the renderings (named `RenderContext`, without the number of threads nor the debug aids) and the shots that combine them, with the default one. The built-in shapes written as their parameters with phase 2, glTF with phase 4.

The OBJ format (`.obj`, with its materials in a `.mtl` next to it) is the one of the models found on the web: `ModelFiles.load(Path.of("chair.obj"))` reads it, `ModelFiles.save(world, Path.of("chair.obj"))` writes it. It is flat (no tree, no transformation, no lights, no camera): each Element with triangles becomes an object whose vertices are where the World puts them, the faces of more than three vertices are cut into triangles, the colors, the specular settings and the diffuse images of the materials are kept. Most programs have Y up, the engine Z up: `new ObjModelReader(UpAxis.Z_UP)` and `new ObjModelWriter(UpAxis.Z_UP)` for the files that have it too. What a file holds that the engine cannot show (lines, transparency, bump maps...) is told in the `getWarnings()` of the document.

The STL format (`.stl`) is the one of 3D printing and CAD: a bare list of triangles, no color, no tree. `ModelFiles.load(Path.of("bracket.stl"))` reads it, binary or ASCII (told from the content), welds the corners that share a position into one `Vertex`, and shades it flat; an object whose triangles close a surface is a closed `Element`, whose back faces are not drawn. `ModelFiles.save(world, Path.of("part.stl"))` writes every triangle of the World, in its place, as a binary file (`new StlModelWriter(UpAxis.Z_UP, true)` for the text). Z is up by default, as in the engine. The design (the format, its versions, the DTOs that keep the file and the engine apart, the tests) is described in [MODEL_FILE_IO.md](docs/MODEL_FILE_IO.md).

## Demos

All demos live in `com.aventura.demo` (`TempleRuins`, `StarshipInterior` and `GearboxShowcase`, made of several classes, in their own packages `com.aventura.demo.temple`, `com.aventura.demo.ship` and `com.aventura.demo.gearbox`). The classes shared by the demos are in `com.aventura.demo` too: `StatisticsWindow`, `FrameTimeStatistics`, `LightBudget`, `Noise`, `FlightPath`, `DemoTextures`, `DemoIcon` (the icon of the windows).

| Demo | What it shows | Interaction |
| --- | --- | --- |
| `EarthAndMoon` | Two textured spheres, a directional light and specular highlights (the last picture of the gallery), the first scene of the engine | None: renders a still frame |
| `AventuraDemo` | Textured cone, cylinder, sphere, cube, box, trellis and pyramid, spinning in 3D, with the coordinate axes displayed | None: animated |
| `FractalLandscape` | A procedural fractal terrain built on a `Trellis`, with a sea and a low sun (seen in the haze and in the fog in [Atmosphere](#haze-and-fog-in-detail)) | Orbit camera: drag the mouse to orbit, mouse wheel (or touchpad scroll / pinch, or `Up` / `Down` keys) to zoom; fly camera: drag the mouse to look around, mouse wheel (or touchpad scroll / pinch, or `Up` / `Down` keys) to fly forward / backward along the line of sight; `Ctrl` + `U` / `D` (or `Page Up` / `Page Down`) to raise / lower the sea; the image follows the window size; `Landscape` menu: generate, generate fog, reset camera, orbit / fly camera; `Rendering` menu: lines, monochrome, unlit, flat, shading; `Effects` menu: texture, specular highlights, shadows (hard / soft), sun (halo, lens flare, light shafts), haze, fog (none by default) |
| `MovingCamera` | The same scene as `AventuraDemo`, with a keyboard-driven camera (smooth rotation using quaternion `slerp`) | Numeric keys: `8`/`2` look up/down, `4`/`6` look left/right, `5` move forward, `0` move back |
| `UrbanScape` | Three apartment buildings along a street, each one a three-level tree of `Element`s (building > floors > windows), lit by a mid-height sun with shadows, no texture | None: the camera flies three laps around the scene like a helicopter (off-center, tilted orbit, always looking at the middle building) |
| `TempleRuins` | The ruins of a Greek temple on an island, with olive trees, boulders and the sea up to the horizon. A scene of about 57,000 triangles that uses most of the API: a three-level tree of `Element`s built from a plan, two new shapes (`TaperedDrum`, `Boulder`), textures from files and computed ones, repeated like tiles over the ground and the sea, Scaling / Rotation / Translation, a warm sun with soft shadows limited to the island (`setShadowingElement()`), a bluish ambient light, haze and sea mist | Orbit camera (`O`), fly camera (`F`) and helicopter tour (`H`, a Catmull-Rom spline flown at constant speed, banking in the turns; `Space` pauses it, dragging the mouse takes the controls); mouse and wheel as in `FractalLandscape`; `Sun` menu (`Page Up` / `Page Down`, `Left` / `Right`): move the sun; `Rendering` and `Effects` menus as in `FractalLandscape`; `Camera` / `Statistics` (`I`): the size of the scene and the work of the engine for the last image, also printed in the console when the window is closed |

<p align="center">
  <img src="docs/images/temple_ruins_debris.jpg" alt="TempleRuins: the ruined south side of the temple" width="400">
  <img src="docs/images/temple_ruins_sun.jpg" alt="TempleRuins: against the light, the sun and its lens flare" width="400">
</p>

*The `TempleRuins` demo: the ruined side of the temple, and the sun seen from behind it. [TempleRuins — The Making of a Demo](docs/TEMPLE_RUINS.md) tells how it was built: its architecture, its graphic design, the tricks and the design choices, its controls and menus, its limitations and its performance.*

| Demo | What it shows | Interaction |
| --- | --- | --- |
| `StarshipInterior` | The inside of a spaceship, as in the science fiction films of the late seventies: a loop of metal corridors, straight and curved, a shortcut through a control room full of consoles, junctions, airlock doors open and closed, pipes everywhere. A scene lit by its own lights only: 42 point and spot lights with their shadows, of which only the 3 nearest to the camera are switched on (`Light.setEnabled()`, `LightBudget`), faded so that none pops in or out; one new shape swept along straight and curved paths (`SweptSection`) for the walls, the pipes and the cable trays; computed textures (plates, grating, stripes, screens); codes painted on the walls with a stencil font (decals) and wall cabinets; screens and lamps that glow by themselves (emission maps: `Element.setEmissionMap()`); a door that opens (`D`) | Walk (`W`: drag to look around, wheel or `Up` / `Down` to walk, kept in the corridors), guided visit (`V`: looks ahead in the turns and at the points of interest, banks like an FPV drone, stops in front of the north door, which opens on a store; `Space` pauses it) and plan view (`P`: the whole ship from above, through its ceilings, all its lights on); field of view of 72 degrees, presets in the `Camera` menu, `+` / `-` to change it; `Lights` menu: the size of the light budget (1 to 6) or all the lights on, the halo of the lights (off by default: the lenses of the fixtures glow), the north door; `Rendering` and `Effects` menus; `Camera` / `Statistics` (`I`), with the lights switched on and the times of the last lap of the visit |

<p align="center">
  <img src="docs/images/starship_bend.jpg" alt="StarshipInterior: the east bend of the corridors" width="400">
  <img src="docs/images/starship_control_room.jpg" alt="StarshipInterior: the consoles of the control room" width="400">
</p>

*The `StarshipInterior` demo: a curved corridor, and the consoles of the control room. [StarshipInterior — The Making of a Demo](docs/STARSHIP_INTERIOR.md) tells how it was built: the plan, the shape swept along the corridors, the light budget, the visit, its limitations and its performance.*

| Demo | What it shows | Interaction |
| --- | --- | --- |
| `GearboxShowcase` | A two stage helical gear reducer, its upper casing taken off, its gears turning slowly: a product shot about materials and movement. New shapes written from scratch with exact normals: involute helical gears (`HelicalGear`, whose teeth fit into each other at every moment, checked by a test), wheels with a web pierced with holes, walls with half bores (`Slab`), tubes; three shafts turning in the ratio of their teeth (14.92), each a Rotation inside the Transformations of its shaft line; computed textures that carry their colors (worn blue paint with its primer and cast iron under the chips, machined faces, turned steel, the cages of the bearings and the markings of their rings, a name plate drawn with Java2D); bearings whose inner rings turn with their shafts and whose cages and rollers turn at their own speed, Ri / (Ri + Ro), the details in textures and the ends of the rollers in a few triangles; the gears slowed down to the rate of the images against the stroboscopic effect; a studio light (a key light with its shadows, kept while only the camera moves, a rim light without shadows); metals that reflect the studio (an environment map, with the Fresnel term), a worn paint that shines only where it is chipped (a specular map); a backdrop in a gradient into which the floor fades through the haze; a CAD rendering (edges over the shading) and a technical drawing; an exploded view | Helicopter (`H`: one lap in 72 s, going up and down, closer and farther), orbit (`O`, or drag the mouse and the wheel at any time) and close-up on the first stage (`C`); `Space` turns or stops the gears, `V` reverses them, `X` takes the gearbox apart and puts it back together; `Gears` menu: the speed of the input shaft (3 to 48 turns per minute); field of view presets in the `Camera` menu, `+` / `-`; `Rendering` menu (CAD rendering, technical drawing...) and `Effects` menu (reflections, rim light, shadows, backdrop, haze...); `Camera` / `Statistics` (`I`), with the times of the last lap of the helicopter |

<p align="center">
  <img src="docs/images/gearbox.jpg" alt="GearboxShowcase: the reducer seen from the helicopter" width="400">
  <img src="docs/images/gearbox_close_up.jpg" alt="GearboxShowcase: the pinion driving its wheel" width="400">
</p>

*The `GearboxShowcase` demo: the reducer seen from the helicopter, and the pinion of the first stage driving its wheel. [Gearbox — The Making of a Demo](docs/GEARBOX.md) tells how it was built: the involute and the helix, how the teeth fit, the shapes and their normals, the materials and the studio reflected in the metal, the exploded view, its limitations and its performance.*

The `aventura-demos/src/test/java/com/aventura/test` folder holds about eighty additional visual test programs (textured shapes, meshes, lighting, shadow maps, rasterizer experiments...). Each has a `main()` and can be launched with `-Dexec.mainClass=com.aventura.test.<Name>` as shown above. The lighting ones are meant to be checked by eye: `TestLighting1` and `TestLighting2` (point lights), `TestLightingSpot1` (soft and sharp spot cones), `TestLightingSpot2` (a moving spot with a changing cone), `TestLightingSpot2Shadows` and `TestLightingSpot3Shadows` (a moving spot light with its shadows), `TestLightingPoint1Shadows` (a point light orbiting in a room, with its cube-map shadows) `TestLightingSoftShadows` (hard then soft shadows of a moving spot light with a coarse map) and `TestLightingMixedShadows` (every kind of light with shadows enabled, to spot regressions in the shadows), `TestLightingGlow` (a lamp with a visible halo, hidden behind the objects) and `TestLightingSun` (a street where the camera turns to bring the sun behind the buildings), `TestAtmosphere` (an avenue whose buildings fade into the sky with the distance) and `TestFog` (the same avenue with banks of fog that the camera crosses), `TestMetalsAndEdges` (reflections, Fresnel term, specular map, background gradient and sharp edges, state after state, and the environment map with Enter). `TestRenderingModes` shows the same scene in every rendering mode, one image per press on Return in the console (the mode is printed there).

## Tests

```bash
mvn test
```

The unit tests (JUnit 4, about 830 of them, in the three modules) cover the math library (vectors, matrices, quaternions, translations, rotations, scalings, geometry tools, bounding boxes), the Z-buffer, elements, the lighting model (point and spot light attenuation and cone, the shadow maps of the spot and point lights, including the choice of the cube face, the soft shadow filter, the visible lights, the atmosphere with its haze and its fogs), the textures and their mipmaps, the statistics of a scene, the perspective bounds, a smoke render of every light type with and without shadows, off-screen renders of the rendering types checked pixel by pixel, the render context, the pure logic of the interactive demos, the examples of the [Geometry Cookbook](docs/GEOMETRY_COOKBOOK.md) and of the [Atmosphere Cookbook](docs/ATMOSPHERE_COOKBOOK.md), the generation of the images of the documentation, and the model files (written, read back, written again to the same text and rendered again to the same image, pixel for pixel; every broken file refused with its message). They run without a display. A few placeholder tests that were never written are marked `@Ignore` so they show up as skipped rather than failing.

## Use cases

Aventura is first a teaching engine: the algorithms of a 3D pipeline, readable, measured and tested. The same constraints (pure Java, CPU only, no native code) make it useful beyond that:

- **A small 3D view inside a pure Java application.** The 3D preview of a part, a terrain, a building or a molecule, next to the rest of a Swing application, without OpenGL bindings (JOGL, LWJGL), JavaFX 3D or Java 3D, and without the native libraries and graphics drivers they depend on: one jar and the JDK, wherever a JVM runs. A scene of a few thousand to a few tens of thousands of triangles renders at interactive rates on a recent laptop (see `TempleRuins`), and the number of rendering threads can be limited (`RenderContext.setRenderThreads()`) so that the 3D view does not compete with the host application.
- **3D images on a server.** Rendered headless into a `BufferedImage`: thumbnails, images for a report or a web page, batch renderings.
- **Tests of an application that displays 3D.** The same scene gives the same image from one run to the next, whatever the number of threads (the documentation images and the checksums of `PerfBench` rely on it), so a rendering can be compared with a reference image.
- **Learning and experimenting.** Every stage of the pipeline is plain Java that can be read, stepped through in a debugger and changed: a place to try a shading model, a shadow technique or an optimization and measure its effect.

What would make Aventura easier to embed in an application (a ready-made Swing component with its camera, rendering on demand, model import, picking, a published artifact) is listed in the [backlog](docs/BACKLOG.md#10-embedding-aventura-in-an-application).

## Use Aventura in your own project

Install it in your local Maven repository:

```bash
mvn install
```

then declare the engine as a dependency (the demos are not needed):

```xml
<dependency>
  <groupId>com.aventura</groupId>
  <artifactId>aventura-engine</artifactId>
  <version>3.6.0</version>
</dependency>
```

Or simply put `aventura-engine-3.6.0.jar` on the classpath of your application: it has no dependency of its own.

To save and load model files too, add the I/O module (it brings Gson with it):

```xml
<dependency>
  <groupId>com.aventura</groupId>
  <artifactId>aventura-io</artifactId>
  <version>3.6.0</version>
</dependency>
```

## Project layout

```
Aventura/
├── pom.xml                        parent: builds the three modules, holds their shared settings
├── aventura-engine/               the rendering engine (no dependency but the JDK)
│   ├── src/main/java/com/aventura/   context, engine, math, model, tools, view
│   └── src/test/java/com/aventura/   JUnit tests
├── aventura-demos/                the demos (depends on the engine)
│   ├── src/main/java/com/aventura/demo/      demo applications (temple/: TempleRuins, ship/: StarshipInterior,
│   │                                         gearbox/: GearboxShowcase)
│   ├── src/main/resources/texture/           the textures of the demos (icon/: the icon of their windows)
│   └── src/test/java/com/aventura/           tests of the demos, cookbook examples (cookbook/),
│                                             visual test programs (test/), SceneViewer, PerfBench,
│                                             DocumentationImages (demo/)
├── aventura-io/                   reading and writing 3D model files (depends on the engine and on Gson)
│   ├── src/main/java/com/aventura/io/    the readers and writers (json/: the .av3d format)
│   └── src/test/java/com/aventura/io/    JUnit tests
└── docs/                          documentation; images/: its images; brand/: the logo and the icon; LightsAndShadowsDesign.pptx
```

## Current scope and limitations

- Aventura is a CPU rasterizer: it is built for clarity, portability and experimentation, not to compete with GPU performance on large scenes.
- Only Swing has a dedicated view so far (`SwingView`); other GUI toolkits can use `ImageView` with a frame listener, or extend `ImageView` or `GUIView`.
- A `Lighting` system holds at most one ambient light, plus any number of directional, point and spot lights.
- Soft shadows have a penumbra of a fixed width of a few texels (no wider penumbra far from the object that casts the shadow), they are off by default, and the tuning constants of the bias that prevents shadow acne are fixed. For spot and point lights the bias is sized from a texel at the near plane and does not grow with the distance to the light, so a few acne artifacts may appear on surfaces very far from the light.
- Lights are invisible by default. `RenderContext.setLightGlow(true)` draws a halo around point and spot lights (hidden by the objects in front of them); the sun (directional lights) is drawn as a disc and a halo in the sky, with a lens flare, and optionally light shafts; and the halos are not drawn in `LINE` rendering nor under an orthographic perspective.
- The atmosphere has a haze that depends on the distance only (a single color for the whole sky, no warmer haze towards the sun, no mist in the valleys) and spherical fogs with a soft parabolic profile; the extinction is the same for the three color channels, nothing is lit by the sun through a fog (no light scattering, the fog has its own color) and the fogs do not fade the sun or the halos of the point lights. It is not drawn in `LINE` rendering nor under an orthographic perspective.
- Textures are loaded from an image file or from a URL, such as a resource of the classpath (`new Texture(MyApp.class.getResource("/texture/moon.jpg"))`), as the demos do.
- Model files (`aventura-io`) hold the World, its atmosphere, its lighting, its cameras, renderings and shots (format 1.1, but for a kind of fog or of light of the application; the debug aids of a rendering, such as the landmarks, are not saved); the `SceneViewer` opens the default shot of a file with Z up, whatever the up vector of its camera, the built-in shapes are read back as plain Elements with the same geometry (phase 2), and the only format is the Aventura one (OBJ and glTF: phase 4). See [MODEL_FILE_IO.md](docs/MODEL_FILE_IO.md).

## License

Aventura is released under the [MIT License](LICENSE.md). The license covers the source code; the sample images in `aventura-demos/src/main/resources/texture` are provided to run the demos and come from various sources. The font `aventura-demos/src/main/resources/font/BlackOpsOne-Regular.ttf` (Black Ops One, copyright The Black-Ops Project Authors) is under the [SIL Open Font License](aventura-demos/src/main/resources/font/OFL.txt). The name "Aventura 3D", the logo and the icon are not covered by the MIT License: see the [brand guidelines](docs/BRAND.md#use-of-the-name-and-the-logo) for what you may do with them.

## Author

Created by [Olivier Barry](https://github.com/obarry), 2014-2026.
