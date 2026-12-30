package com.aventura.demo;

import java.awt.image.BufferedImage;
import java.lang.management.ManagementFactory;
import java.util.Arrays;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.demo.gearbox.GearboxShowcase;
import com.aventura.engine.FrameTimer;
import com.aventura.engine.RenderEngine;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.atmosphere.Atmosphere;
import com.aventura.model.atmosphere.Haze;
import com.aventura.model.atmosphere.SphericalFog;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.Lighting;
import com.aventura.model.light.PointLight;
import com.aventura.model.light.ShadowFilter;
import com.aventura.model.light.ShadowingLight;
import com.aventura.model.light.SpotLight;
import com.aventura.model.world.World;
import com.aventura.tools.tracing.Tracer;
import com.aventura.view.ImageView;

/**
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
 *
 * Performance benchmark of the engine (see docs/PERFORMANCE_AUDIT.md). It renders the UrbanScape World off-screen
 * (1280 x 720, about 9,000 triangles, INTERPOLATE shading with specular reflection) along the helicopter flight,
 * in one of these modes:
 *
 *     noshadow   no shadows
 *     hard       the sun with hard shadows (ShadowFilter.HARD)
 *     pcf        the sun with soft shadows (ShadowFilter.PCF_3X3, UrbanScape's default)
 *     kept       the same, the shadow map kept from one frame to the next (setStaticShadowCasters()): same checksum
 *     point      hard sun shadows, plus a PointLight with its cube-map shadows (6 faces)
 *     spot       hard sun shadows, plus a SpotLight with its shadows
 *     sunview    the camera looks towards the sun, no shadows, no visible lights
 *     sunglow    the same view with the visible sun (disc, halo, lens flare, light shafts)
 *     atmosphere no shadows, with the haze of the distance and a spherical fog around the central building
 *
 * and three modes on the World of GearboxShowcase (1280 x 720, about 36,500 triangles, textures, reflections of the
 * metals, a shadow map of 1024 pixels), the camera on the lap of the helicopter:
 *
 *     gearbox      the gears turning: the shadow map drawn again at each frame (the cost the demo pays)
 *     gearboxstill the gears stopped: the shadow map kept, only the camera moves
 *     gearboxcad   the gears turning, in the CAD rendering: the sharp edges drawn over the shading
 *
 * and three modes on a model file (.stl, .obj, .av3d, read as the SceneViewer reads it), for a model with a huge number
 * of triangles: -model <file> is then required, and the camera turns around the model (FLIGHT_STEP at each frame):
 *
 *     model        no shadows
 *     modelshadows the shadows of the lighting of the file (or of the SceneViewer for a mesh file), drawn at each frame
 *     modelkept    the same, the shadow map kept from one frame to the next, as the SceneViewer does
 *
 * Options for them: -range n (RenderContext.setGeometryRangeTriangles(): the size of the ranges a big Element is cut
 * into, 0 for no cut; default: the one of the engine). The line of each mode also gives the garbage collector time per
 * frame, and the collector is named above it (-XX:+UseParallelGC changes it).
 *
 * For each mode it prints the median time of a frame and of each of its phases (FrameTimer), the memory allocated
 * per frame by all the threads, and a checksum of the last image: an optimization that does not change the
 * images must leave every checksum unchanged.
 *
 * Run it from the project root after "mvn test-compile", headless, ideally one mode per JVM (the JIT of one mode
 * influences the next):
 *
 *     java -Djava.awt.headless=true -cp aventura-engine/target/classes:aventura-demos/target/classes:aventura-demos/target/test-classes com.aventura.demo.PerfBench [mode...] [-frames n] [-warmup n] [-threads n]
 *
 * In Windows PowerShell, quote the -D option (PowerShell splits it at the dot) and the class path (';' separator):
 *
 *     java "-Djava.awt.headless=true" -cp "aventura-engine/target/classes;aventura-demos/target/classes;aventura-demos/target/test-classes" com.aventura.demo.PerfBench pcf
 *
 * With no mode, all of them run in sequence. Default: 30 warm-up frames (not measured, the JIT compiles the
 * code meanwhile) then 30 measured frames, rasterized by one thread per processor (-threads 1 for the rendering
 * thread alone, see RenderContext.setRenderThreads()): the checksums must not depend on the number of threads. The times depend on the computer: compare runs on the same computer,
 * and repeat them (a few percent of noise is common).
 *
 * @author Olivier BARRY
 * @since October 2026
 */
public class PerfBench {

	static final String[] MODES = { "noshadow", "hard", "pcf", "kept", "point", "spot", "sunview", "sunglow", "atmosphere", "gearbox",
			"gearboxstill", "gearboxcad" };

	/** The modes on a model file, not run with no mode given (they need -model) */
	static final String[] MODEL_MODES = { "model", "modelshadows", "modelkept" };

	// The model file of the model modes (-model) and the size of the geometry ranges (-range, -1 for the default)
	static java.nio.file.Path modelFile = null;
	static int geometryRange = -1;

	/** GearboxShowcase between two frames: the time of the helicopter (seconds), the angle of the input shaft (radians) */
	static final float GEARBOX_STEP = 0.25f, GEARBOX_INPUT_STEP = 0.05f;

	/** Angle step of the helicopter flight between two frames, in radians */
	static final float FLIGHT_STEP = 0.05f;

	public static void main(String[] args) {
		int frames = 30, warmup = 30, renderThreads = RenderContext.RENDER_THREADS_AUTO;
		java.util.List<String> modes = new java.util.ArrayList<String>();
		for (int i = 0; i < args.length; i++) {
			if (args[i].equals("-frames")) frames = Integer.parseInt(args[++i]);
			else if (args[i].equals("-warmup")) warmup = Integer.parseInt(args[++i]);
			else if (args[i].equals("-threads")) renderThreads = Integer.parseInt(args[++i]);
			else if (args[i].equals("-model")) modelFile = java.nio.file.Path.of(args[++i]);
			else if (args[i].equals("-range")) geometryRange = Integer.parseInt(args[++i]);
			else if (Arrays.asList(MODES).contains(args[i]) || Arrays.asList(MODEL_MODES).contains(args[i])) modes.add(args[i]);
			else throw new IllegalArgumentException("Unknown argument: " + args[i] + ", modes: " + Arrays.toString(MODES) + " " + Arrays.toString(MODEL_MODES));
		}
		if (modes.isEmpty()) modes.addAll(Arrays.asList(MODES));
		for (String mode : modes) {
			if (Arrays.asList(MODEL_MODES).contains(mode) && modelFile == null) throw new IllegalArgumentException("The mode " + mode + " needs a model file: -model <file>");
		}

		Tracer.stats = false; // One line per frame would disturb the measure
		System.out.println("Render threads: " + (renderThreads == RenderContext.RENDER_THREADS_AUTO
				? "one per processor (" + Runtime.getRuntime().availableProcessors() + ")" : renderThreads));
		StringBuilder collectors = new StringBuilder();
		for (java.lang.management.GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
			collectors.append(collectors.length() == 0 ? "" : ", ").append(gc.getName());
		}
		System.out.println("Garbage collector: " + collectors);
		System.out.println("Mode          frame ms  (SETUP  SHADOWS  GEOMETRY  MAIN_PASS  OVERLAYS  PRESENT)  MB/frame  GC ms/frame  checksum");
		for (String mode : modes) {
			System.out.println(run(mode, warmup, frames, renderThreads));
		}
	}

	/** Renders warmup + frames images in this mode, and returns the result line */
	static String run(String mode, int warmup, int frames, int renderThreads) {
		if (mode.startsWith("gearbox")) return runGearbox(mode, warmup, frames, renderThreads);
		if (mode.startsWith("model")) return runModel(mode, warmup, frames, renderThreads);

		World world = UrbanScape.createWorld();
		Lighting lighting = UrbanScape.createLighting();
		UrbanScape.HelicopterFlight flight = UrbanScape.createFlight(world);
		Vector4 center = UrbanScape.getWorldCenter(UrbanScape.findCentralBuilding(world));

		// Shadow filter of the sun: PCF 3x3 is UrbanScape's default, HARD for the other modes
		if (!mode.equals("pcf") && !mode.equals("kept")) {
			for (ShadowingLight light : lighting.getShadowingLights()) light.setShadowFilter(ShadowFilter.HARD);
		}
		if (mode.equals("kept")) {
			for (ShadowingLight light : lighting.getShadowingLights()) light.setStaticShadowCasters(true);
		}
		if (mode.equals("point")) {
			lighting.addPointLight(new PointLight(new Vector4(center.getX() + 3, center.getY() - 3, center.getZ() * 2 + 3, 1), 30f, 1f));
		}
		if (mode.equals("spot")) {
			lighting.addSpotLight(new SpotLight(new Vector4(center.getX(), center.getY() - 8, center.getZ() * 2 + 6, 1),
					new Vector3(0, 0.6f, -1f), 30f, 1f, 0.6f, 0.4f));
		}
		boolean towardsSun = mode.startsWith("sun");

		PerspectiveContext perspective = UrbanScape.createPerspectiveContext();
		RenderContext context = UrbanScape.createRenderContext();
		context.setShadowing(!mode.equals("noshadow") && !mode.equals("atmosphere") && !towardsSun);
		context.setRenderThreads(renderThreads);
		if (mode.equals("sunglow")) {
			context.setLightGlow(true);
			context.setLightShafts(true);
		}
		if (mode.equals("atmosphere")) {
			world.setAtmosphere(new Atmosphere(new Haze(40f)).addFog(new SphericalFog(center, 6f, 3f)));
			context.setAtmosphere(true);
		}

		Camera camera = new Camera(flight.getEye(0), flight.getFocus(), Vector4.zAxis());
		ImageView view = new ImageView(perspective);
		view.setImageReuse(true); // As an animation: no image allocated per frame
		RenderEngine engine = new RenderEngine(world, lighting, camera, context, perspective);
		engine.setView(view);

		return measure(mode, engine, view, warmup, frames, i -> {
			Vector4 eye = flight.getEye(i * FLIGHT_STEP);
			Vector4 focus = flight.getFocus();
			if (towardsSun) {
				// Look 45 degrees up towards the sun (UrbanScape's sun is 45 degrees above the horizon)
				Vector3 toSun = lighting.getDirectionalLights().get(0).getLightVectorAtPoint(null);
				focus = new Vector4(eye.getX() + toSun.getX() * 10, eye.getY() + toSun.getY() * 10, eye.getZ() + toSun.getZ() * 10 - 6, 1);
			}
			camera.updateCamera(eye, focus, Vector4.zAxis());
			engine.render();
		});
	}

	/**
	 * The modes of GearboxShowcase: its World, its lighting and its contexts as in the demo, rendered off-screen, the
	 * camera on the lap of the helicopter, the gears turning (or not) by GEARBOX_INPUT_STEP at each frame.
	 */
	static String runGearbox(String mode, int warmup, int frames, int renderThreads) {
		GearboxShowcase demo = new GearboxShowcase();
		demo.createScene();
		demo.getRenderContext().setRenderThreads(renderThreads);
		ImageView view = new ImageView(GearboxShowcase.createPerspectiveContext(1280));
		view.setImageReuse(true);
		demo.setView(view);
		if (mode.equals("gearboxcad")) demo.setRendering(GearboxShowcase.Rendering.CAD);
		boolean turning = !mode.equals("gearboxstill");
		demo.setGears(0, 0);
		demo.showHelicopterAt(0);
		return measure(mode, demo.getRenderer(), view, warmup, frames, i -> {
			if (turning) demo.setGears(i * GEARBOX_INPUT_STEP, 0); // The gearbox has moved: its shadow map is drawn again
			demo.showHelicopterAt(i * GEARBOX_STEP);
			demo.renderImage();
		});
	}

	/**
	 * The modes on a model file: read as the SceneViewer reads it (a mesh gets its lighting and its camera), the camera
	 * turning around the point of interest by FLIGHT_STEP at each frame, at the distance and the height of the first one.
	 */
	static String runModel(String mode, int warmup, int frames, int renderThreads) {
		DemoScene scene;
		try {
			scene = SceneViewer.fileScene(com.aventura.io.ModelFiles.load(modelFile));
		} catch (java.io.IOException e) {
			throw new IllegalArgumentException("Cannot read " + modelFile + ": " + e.getMessage(), e);
		}
		System.out.println("Model " + modelFile.getFileName() + ": " + scene.getWorld().getStatistics().getNbTriangles() + " triangles");
		RenderContext context = new RenderContext(scene.getRenderContext());
		context.setShadowing(!mode.equals("model"));
		context.setRenderThreads(renderThreads);
		if (geometryRange >= 0) context.setGeometryRangeTriangles(geometryRange);
		if (mode.equals("modelkept") && scene.getLighting().getShadowingLights() != null) {
			for (ShadowingLight light : scene.getLighting().getShadowingLights()) light.setStaticShadowCasters(true);
		}
		PerspectiveContext perspective = scene.getPerspective();
		Vector4 poi = scene.getPoi(), eye0 = scene.getEye();
		Camera camera = new Camera(eye0, poi, Vector4.zAxis());
		ImageView view = new ImageView(perspective);
		view.setImageReuse(true);
		RenderEngine engine = new RenderEngine(scene.getWorld(), scene.getLighting(), camera, context, perspective);
		engine.setView(view);
		float dx = eye0.getX() - poi.getX(), dy = eye0.getY() - poi.getY();
		return measure(mode, engine, view, warmup, frames, i -> {
			double angle = i * FLIGHT_STEP, cos = Math.cos(angle), sin = Math.sin(angle);
			Vector4 eye = new Vector4((float) (poi.getX() + dx * cos - dy * sin), (float) (poi.getY() + dx * sin + dy * cos), eye0.getZ(), 1);
			camera.updateCamera(eye, poi, Vector4.zAxis());
			engine.render();
		});
	}

	/**
	 * Calls the given frame (it moves the scene and renders) warmup + frames times, measures the last frames, and
	 * returns the result line: the medians of the frame and of its phases, the memory allocated per frame, the checksum
	 * of the last image.
	 */
	static String measure(String mode, RenderEngine engine, ImageView view, int warmup, int frames, java.util.function.IntConsumer frame) {
		com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

		int nbPhases = FrameTimer.Phase.values().length;
		float[] frameMillis = new float[frames];
		float[][] phaseMillis = new float[nbPhases][frames];
		long allocated = 0, collectionMillis = 0;

		for (int i = 0; i < warmup + frames; i++) {
			long allocatedBefore = allocatedBytes(threads);
			long collectedBefore = collectionMillis();
			frame.accept(i);
			if (i >= warmup) {
				int k = i - warmup;
				allocated += allocatedBytes(threads) - allocatedBefore;
				collectionMillis += collectionMillis() - collectedBefore;
				FrameTimer timer = engine.getFrameTimer();
				frameMillis[k] = timer.getFrameMillis();
				for (FrameTimer.Phase phase : FrameTimer.Phase.values()) {
					phaseMillis[phase.ordinal()][k] = timer.getMillis(phase);
				}
			}
		}

		StringBuilder line = new StringBuilder(String.format("%-12s %8.1f  (", mode, median(frameMillis)));
		for (int p = 0; p < nbPhases; p++) {
			line.append(String.format(p == 0 ? "%.1f" : " %.1f", median(phaseMillis[p])));
		}
		line.append(String.format(")  %8.1f  %8.1f  %d", allocated / (double) frames / (1024 * 1024), collectionMillis / (double) frames, checksum(view.getImageView())));
		engine.close();
		return line.toString();
	}

	/** Milliseconds the garbage collectors have taken so far (the pauses, and the work done by the collector threads) */
	static long collectionMillis() {
		long total = 0;
		for (java.lang.management.GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
			if (gc.getCollectionTime() > 0) total += gc.getCollectionTime();
		}
		return total;
	}

	/** Bytes allocated so far by all the threads (the rendering thread and the rasterization threads) */
	static long allocatedBytes(com.sun.management.ThreadMXBean threads) {
		long total = 0;
		for (long bytes : threads.getThreadAllocatedBytes(threads.getAllThreadIds())) {
			if (bytes > 0) total += bytes; // -1 for a thread that has ended meanwhile
		}
		return total;
	}

	static float median(float[] values) {
		float[] sorted = values.clone();
		Arrays.sort(sorted);
		int n = sorted.length;
		return n % 2 == 1 ? sorted[n / 2] : (sorted[n / 2 - 1] + sorted[n / 2]) / 2;
	}

	/** Checksum of the pixels of an image: equal checksums mean (in practice) identical images */
	static long checksum(BufferedImage image) {
		long h = 0;
		for (int y = 0; y < image.getHeight(); y++) {
			for (int x = 0; x < image.getWidth(); x++) {
				h = h * 31 + image.getRGB(x, y);
			}
		}
		return h;
	}
}
