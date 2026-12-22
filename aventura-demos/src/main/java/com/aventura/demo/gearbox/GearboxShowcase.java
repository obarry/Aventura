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
package com.aventura.demo.gearbox;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.AbstractAction;
import javax.swing.ButtonGroup;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.context.RenderContext.RenderingType;
import com.aventura.demo.DemoIcon;
import com.aventura.demo.FrameTimeStatistics;
import com.aventura.demo.StatisticsWindow;
import com.aventura.engine.RenderEngine;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.atmosphere.Atmosphere;
import com.aventura.model.atmosphere.Haze;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.DirectionalLight;
import com.aventura.model.light.Lighting;
import com.aventura.model.light.ShadowFilter;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.world.BackgroundGradient;
import com.aventura.model.world.Element;
import com.aventura.model.world.World;
import com.aventura.view.GUIView;
import com.aventura.view.SwingView;

/**
 * Demo application of the Aventura rendering engine: a two stage helical gear reducer, its upper casing taken off, its
 * gears turning slowly, seen from a helicopter that flies around it. An object rather than a place: after the open air
 * of TempleRuins and the corridors of StarshipInterior, this demo is a <b>product shot</b>, about the materials (the
 * worn paint of the casing, the machined faces, the polished steel of the gears) and about things that move.
 *
 * <h2>What this demo shows of the Aventura API</h2>
 *
 * The {@link #createScene()} method follows the typical steps of an Aventura application, one method per step, like
 * TempleRuins and StarshipInterior. What this demo shows that they do not:
 * <ul>
 * <li><b>A mechanism</b>: Elements that turn, each around its own axis, inside Elements that are moved
 *     ({@link ShaftAssembly}, {@link Shaft}). Only the Rotation of each shaft changes from one image to the next; the
 *     engine composes the Transformations of the tree, parent first. The kinematics are those of real gears: the shafts
 *     turn in the ratio of their numbers of teeth, and the teeth fit into each other ({@link Gearbox}).</li>
 * <li><b>Exact geometry, written from scratch</b>: involute helical teeth ({@link HelicalGear}), a web pierced with
 *     holes, walls with half bores ({@link Slab}), with normals computed from the ideal surfaces and sharp edges where
 *     the surfaces meet ({@link GearboxShape}).</li>
 * <li><b>Shadows of moving casters</b>: the shadow maps are kept from one image to the next while nothing moves
 *     ({@link com.aventura.model.light.ShadowingLight#setStaticShadowCasters static casters}), and drawn again only when
 *     the gears turn or the gearbox comes apart (invalidateShadowMap()).</li>
 * <li><b>A studio light</b>: a key light that casts the shadows, a rim light from behind that draws the edges of the
 *     teeth and casts none (setCastShadows(false)), an ambient light; a backdrop in a gradient
 *     (World.setBackgroundGradient()), into which the floor fades through a haze.</li>
 * <li><b>Metals</b>: the polished steel of the gears, the turned steel of the shafts, the rings of the bearings reflect
 *     the studio (Element.setReflectionMap(), with the Fresnel term), sharp or blurred according to their finish; the
 *     worn paint shines only where it is chipped, scratched or oily (Element.setSpecularMap()).</li>
 * <li><b>Textures that carry their colors</b> ({@link GearboxTextures}): the paint, its primer and the cast iron under
 *     its chips.</li>
 * <li><b>The edges of a CAD rendering</b> over the shading, and a technical drawing in hidden lines: only the sharp
 *     edges and the silhouettes (RenderContext.setEdgeAngle()).</li>
 * </ul>
 *
 * <h2>Cameras</h2>
 * <ul>
 * <li><b>Helicopter</b> (key H): the camera flies around the gearbox, one lap in {@link #LAP_SECONDS} seconds, going up
 *     and down and coming closer and farther, always looking at the gears. The lights stay where they are: the
 *     highlights slide over the metal as the camera turns.</li>
 * <li><b>Orbit</b> (key O): the camera turns around the gearbox at the will of the mouse: drag to turn, wheel to come
 *     closer. A drag or the wheel during the flight takes the controls from there.</li>
 * <li><b>Close-up</b> (key C): a narrow field of view on the first stage, where the pinion drives its wheel, the camera
 *     swinging slowly from side to side.</li>
 * </ul>
 * Each of them in a perspective or an orthographic projection (key P), as a CAD software shows a part: in the
 * orthographic projection, the parallel edges stay parallel and a length has the same size at every distance (see
 * setOrthographic()).
 *
 * <h2>Menus</h2>
 * <ul>
 * <li>Camera: the camera, the orthographic projection, reset, the field of view, and the statistics (key I), with the
 *     rendering times of the last lap of the helicopter.</li>
 * <li>Gears: turn or stop (Space), the speed of the input shaft, the direction, the protection against the
 *     stroboscopic effect (see advanceGears()), and the exploded view (key X), which lifts the shafts out of the
 *     casing.</li>
 * <li>Rendering: the rendering type; the shading with edges of a CAD software, and the hidden lines of a technical
 *     drawing.</li>
 * <li>Effects: textures, mipmapping, specular highlights, reflections, Fresnel term, shadows, soft shadows, rim light,
 *     backdrop, haze.</li>
 * </ul>
 *
 * <h2>Conventions</h2>
 * Z is the up axis and the unit is the meter. The gearbox stands on the floor (z = 0), centered on the origin, its
 * shafts along Y (see {@link Gearbox}).
 *
 * @since Nov 2026
 */
public class GearboxShowcase {

	// ****************************************************************************************************************
	// ***** Constants
	// ****************************************************************************************************************

	static final String TITLE = "Gearbox";

	/**
	 * The studio: a backdrop in a dark blue gray gradient, lighter at the horizon, behind the gearbox, and the floor
	 * fading into it in the distance. Dark, so that the metals stand out against it, and the shadows on the floor stay
	 * dark: the haze takes the color of the backdrop under the horizon (BACKGROUND_NADIR side). BACKGROUND is the color
	 * of the World where the gradient is not drawn (the backdrop switched off in the Effects menu).
	 */
	static final Color BACKGROUND_ZENITH = new Color(18, 20, 26), BACKGROUND_HORIZON = new Color(56, 60, 70);
	static final Color BACKGROUND_NADIR = new Color(38, 40, 46);
	static final Color BACKGROUND = new Color(46, 50, 58);
	static final Color FLOOR_COLOR = new Color(150, 150, 152);
	static final float FLOOR_HALF_SIZE = 30f;
	static final float HAZE_VISIBILITY = 22f;

	/** The key light: warm, from the front left and above; it casts the shadows (azimuth and elevation in degrees). */
	static final float KEY_AZIMUTH = 235, KEY_ELEVATION = 52, KEY_INTENSITY = 0.9f;
	static final Color KEY_COLOR = new Color(255, 246, 232);
	/** The rim light: cool, from behind, lower, draws the edges of the teeth and of the casing; it casts no shadow. */
	static final float RIM_AZIMUTH = 60, RIM_ELEVATION = 30, RIM_INTENSITY = 0.45f;
	static final Color RIM_COLOR = new Color(200, 216, 255);
	static final float AMBIENT_INTENSITY = 0.32f;
	static final Color AMBIENT_COLOR = new Color(196, 204, 220);
	/**
	 * The size of the shadow map of the key light. It is drawn again at each image while the gears turn: its cost is paid
	 * at every image, unlike in the other demos, where the maps are kept. 1024 pixels over the stage (2.4 m of floor, see
	 * STAGE_FLOOR_HALF_SIZE) give texels of about 2.3 mm, enough for the shadows of the teeth; 2048 pixels over 3.6 m
	 * cost 25 ms more per image (see GEARBOX.md, Performance).
	 */
	static final int KEY_SHADOW_MAP_SIZE = 1024;

	/**
	 * The edges of the CAD rendering and of the technical drawing: those between faces at more than EDGE_ANGLE degrees
	 * (the tips of the teeth, the corners of the casing, not the facets of the round surfaces), and the silhouettes. Thin
	 * and dark gray over the shading, as in a CAD software; black on light gray faces in the drawing.
	 */
	static final float EDGE_ANGLE = 30;
	static final Color CAD_EDGE_COLOR = new Color(28, 30, 34), DRAWING_EDGE_COLOR = new Color(20, 20, 22);
	static final Color DRAWING_FACE_COLOR = new Color(232, 232, 228);
	/**
	 * Half the size of the floor in the stage, the part of the World the shadow maps cover: the gearbox and its shadows on
	 * the floor (they go up to about 1 m from the center, with the key light at 52 degrees). The smaller, the finer the
	 * texels of the maps.
	 */
	static final float STAGE_FLOOR_HALF_SIZE = 1.2f;

	/** The view plane, its width at IMAGE_WIDTH pixels, and the far plane (see StarshipInterior.setFieldOfView()). */
	static final float VIEW_WIDTH = 0.1f;
	static final float FAR_DISTANCE = 80f;
	static final int IMAGE_WIDTH = 1000;
	public static final float DEFAULT_FIELD_OF_VIEW = 45;
	static final float CLOSE_UP_FIELD_OF_VIEW = 28;
	static final float[] FIELD_OF_VIEW_PRESETS = { 28, 35, 45, 60, 75 };
	static final float FIELD_OF_VIEW_STEP = 2;
	static final float MIN_FIELD_OF_VIEW = 15, MAX_FIELD_OF_VIEW = 100;

	/**
	 * The helicopter: one lap in LAP_SECONDS. The distance to the center of the gearbox and the elevation of the camera
	 * change along the lap (see helicopterEye()).
	 */
	static final float LAP_SECONDS = 72;
	static final float HELICOPTER_DISTANCE = 3.4f, HELICOPTER_DISTANCE_SWING = 0.8f;
	static final float HELICOPTER_ELEVATION = 30, HELICOPTER_ELEVATION_SWING = 12;
	static final float HELICOPTER_START_AZIMUTH = -60;
	/** When the gearbox is apart, the helicopter looks higher, from farther (see helicopterEye()). */
	static final float EXPLODED_TARGET_RISE = 0.75f, EXPLODED_DISTANCE_FACTOR = 0.6f;

	/** The orbit: its start, its limits, its steps. */
	static final float ORBIT_AZIMUTH = -60, ORBIT_ELEVATION = 30, ORBIT_DISTANCE = 3.4f;
	static final float MIN_ORBIT_DISTANCE = 1.2f, MAX_ORBIT_DISTANCE = 9f, ORBIT_STEP = 0.25f;
	static final float MIN_ELEVATION = 3, MAX_ELEVATION = 89;
	static final float DRAG_ANGLE_PER_WIDTH = (float) Math.PI;
	static final float DRAG_ANGLE_PER_HEIGHT = (float) Math.PI / 2;

	/**
	 * The close-up: the point where the pinion of the first stage meets its wheel, seen from the input side, swinging by
	 * CLOSE_UP_SWING degrees in CLOSE_UP_SECONDS.
	 */
	static final float CLOSE_UP_DISTANCE = 1.3f, CLOSE_UP_AZIMUTH = 120, CLOSE_UP_ELEVATION = 42;
	static final float CLOSE_UP_SWING = 35, CLOSE_UP_SECONDS = 30;

	/** Speeds of the input shaft offered by the Gears menu, in turns per minute, and the default one. */
	static final float[] SPEEDS = { 3, 6, 12, 24, 48 };
	static final float DEFAULT_SPEED = 12;
	/**
	 * Against the stroboscopic effect: the teeth of the fastest gear (pinion 1) move by at most this fraction of a tooth
	 * per image (see advanceGears()).
	 */
	static final float MAX_TOOTH_PER_IMAGE = 0.25f;

	/** The exploded view comes apart or back together in this time. */
	static final float EXPLOSION_SECONDS = 3f;
	/** The longest step of an animation, in seconds (after a pause of the computer, for instance). */
	static final float MAX_STEP_SECONDS = 0.5f;
	static final int RESIZE_DELAY_MS = 50;

	enum CameraMode {
		HELICOPTER("Helicopter"), ORBIT("Orbit"), CLOSE_UP("Close-up");

		final String label;

		CameraMode(String label) {
			this.label = label;
		}
	}

	/**
	 * The renderings of the Rendering menu: a rendering type of the engine, with or without the edges drawn over it
	 * (see setRendering()).
	 */
	public enum Rendering {
		LINES("Lines (every triangle)", RenderingType.LINE, false),
		MONOCHROME("Monochrome (hidden lines, every triangle)", RenderingType.MONOCHROME, false),
		DRAWING("Technical drawing (hidden lines, sharp edges)", RenderingType.MONOCHROME, true),
		UNLIT("Unlit", RenderingType.UNLIT, false),
		FLAT("Flat", RenderingType.FLAT, false),
		SHADING("Shading", RenderingType.INTERPOLATE, false),
		CAD("Shading with edges (CAD)", RenderingType.INTERPOLATE, true);

		final String label;
		final RenderingType type;
		final boolean edges;

		Rendering(String label, RenderingType type, boolean edges) {
			this.label = label;
			this.type = type;
			this.edges = edges;
		}
	}

	// ****************************************************************************************************************
	// ***** Fields
	// ****************************************************************************************************************

	World world;
	Atmosphere atmosphere;
	GearboxTextures textures;
	Gearbox gearbox;
	Element stage;             // The gearbox and the floor around it: what the shadow maps cover
	java.util.List<Element> outerFloor = new java.util.ArrayList<Element>(); // The floor around the stage
	DirectionalLight keyLight, rimLight;
	Lighting lighting;
	boolean rimLightOn = true;

	Camera camera;
	PerspectiveContext pContext;
	RenderContext rContext;
	RenderEngine renderer;
	GUIView guiView;

	JFrame frame;
	JPanel panel;
	Timer resizeTimer;
	StatisticsWindow statistics;
	Map<CameraMode, JRadioButtonMenuItem> cameraItems = new EnumMap<CameraMode, JRadioButtonMenuItem>(CameraMode.class);
	Map<Float, JRadioButtonMenuItem> fieldOfViewItems = new java.util.LinkedHashMap<Float, JRadioButtonMenuItem>();
	ButtonGroup fieldOfViewGroup = new ButtonGroup();
	JCheckBoxMenuItem turningItem, textureItem, mipmappingItem, specularItem, reflectionsItem, fresnelItem, shadowsItem, softShadowsItem, rimItem,
			backdropItem, hazeItem;
	long lastRenderNanos;

	CameraMode cameraMode = CameraMode.HELICOPTER;
	Rendering rendering = Rendering.SHADING;
	float fieldOfView = DEFAULT_FIELD_OF_VIEW;
	/** The projection: perspective (false) or orthographic (true), and the pixels per unit of the perspective. */
	boolean orthographic = false;
	int perspectivePPU;
	JCheckBoxMenuItem orthographicItem;

	/** The clock of each animation, in seconds: the flight of the helicopter, the swing of the close-up. */
	float helicopterTime = 0, closeUpTime = 0;
	float orbitAzimuth = ORBIT_AZIMUTH, orbitElevation = ORBIT_ELEVATION, orbitDistance = ORBIT_DISTANCE;

	/** The gears: turning or not, their speed (turns per minute of the input shaft) and direction. */
	boolean turning = true;
	float speed = DEFAULT_SPEED;
	int direction = 1;
	/** The gears slowed down to the frame rate, against the stroboscopic effect, and the speed they really had. */
	boolean antiStroboscope = true;
	float actualSpeed = DEFAULT_SPEED;
	/** The exploded view: where it is (0 assembled, 1 apart) and where it goes. */
	float explosion = 0, explosionTarget = 0;

	/** The chain of images of the animations (see startAnimation()). */
	boolean animating = false;
	int animationRun = 0;
	long lastStepNanos;
	FrameTimeStatistics lapTimes = new FrameTimeStatistics();
	int lapCount = 0;
	String lastLapReport = null;
	double lastLapAverage;

	int lastMouseX, lastMouseY;

	// ****************************************************************************************************************
	// ***** Main program
	// ****************************************************************************************************************

	public static void main(String[] args) {
		System.out.println("********* STARTING APPLICATION *********");
		new GearboxShowcase().run();
		System.out.println("********* APPLICATION is RUNNING *********");
	}

	/** Creates the scene, the rendering engine and the window, then starts the helicopter and the gears. */
	public void run() {
		createScene();
		guiView = createView(pContext);
		renderer.setView(guiView);
		frame.setVisible(true);
		render();
		updateAnimation();
	}

	/**
	 * Creates everything the rendering needs, but the view: separated from run() so that the scene can be rendered
	 * without a window (see the tests and DocumentationImages).
	 */
	public void createScene() {
		// 1. The World: the gearbox on the floor of the studio
		System.out.println("********* Creating World");
		world = createWorld();

		// 2. The Lighting: key, rim and ambient lights
		System.out.println("********* Creating Lighting");
		lighting = createLighting();

		// 3. The Camera
		camera = new Camera(new Vector4(3, -3, 2, 1), Gearbox.center(), Vector4.zAxis());

		// 4. The contexts
		pContext = createPerspectiveContext();
		perspectivePPU = pContext.getPPU();
		rContext = createRenderContext();

		// 5. The RenderEngine
		renderer = new RenderEngine(world, lighting, camera, rContext, pContext);
		updateCamera();
	}

	// ****************************************************************************************************************
	// ***** 1. The World
	// ****************************************************************************************************************

	/**
	 * The World: the gearbox standing on a large floor, before a backdrop in a gradient, dark above, lighter at the
	 * horizon, and a haze in which the floor fades: the studio has no visible walls. The haze has no color of its own: it
	 * takes, for each pixel, the color of the backdrop behind it, so that the floor melts into the backdrop without a
	 * line at the horizon. The gearbox and the part of the floor where its shadows fall are gathered in an Element, the
	 * stage, that the shadow map covers (see createLighting()).
	 */
	World createWorld() {
		World world = new World("gearbox");
		world.setBackgroundColor(BACKGROUND);
		world.setBackgroundGradient(new BackgroundGradient(BACKGROUND_ZENITH, BACKGROUND_HORIZON, BACKGROUND_NADIR));
		atmosphere = new Atmosphere(new Haze(HAZE_VISIBILITY).setModel(Haze.Model.EXPONENTIAL));
		world.setAtmosphere(atmosphere);

		textures = new GearboxTextures();
		gearbox = new Gearbox(textures);
		stage = new Element("stage");
		stage.addElement(gearbox);
		// The floor under the gearbox and around it, in the stage, then the rest of the floor around the stage
		float inner = STAGE_FLOOR_HALF_SIZE, outer = FLOOR_HALF_SIZE;
		stage.addElement(floor(-inner, -inner, inner, inner));
		world.addElement(stage);
		outerFloor.add(floor(-outer, -outer, outer, -inner));
		outerFloor.add(floor(-outer, inner, outer, outer));
		outerFloor.add(floor(-outer, -inner, -inner, inner));
		outerFloor.add(floor(inner, -inner, outer, inner));
		for (Element part : outerFloor) world.addElement(part);

		System.out.println("********* Building World");
		world.build();
		return world;
	}

	/** A part of the floor, its texture laid in meters so that the parts join. */
	Slab floor(float x0, float y0, float x1, float y1) {
		Slab floor = new Slab("floor", x0, y0, -0.02f, x1, y1, 0).withTextures(null, 1, textures.floor, GearboxTextures.FLOOR_TILE);
		floor.setColor(FLOOR_COLOR);
		return floor;
	}

	// ****************************************************************************************************************
	// ***** 2. The Lighting
	// ****************************************************************************************************************

	/**
	 * Three lights, as in a photographer's studio:
	 * <ul>
	 * <li>the key light, a DirectionalLight from the front left and above, warm, the main light and the main shadows. Its
	 *     shadow map covers the stage only (setShadowingElement()): the gearbox and the floor around it, not the whole
	 *     floor, which would spread its pixels over 60 m. The tighter the stage, the smaller the map can be for the same
	 *     sharpness: this matters here, where the map is drawn again at each image while the gears turn;</li>
	 * <li>the rim light, from behind and lower, cool and weaker: it lights the edges that the camera sees from the front,
	 *     the tips of the teeth, the top of the casing, and separates the gearbox from the background. It casts no shadow
	 *     (setCastShadows(false)): from behind, its shadows would hardly show, and its map cost as much as the key
	 *     light's, being drawn again at each image while the gears turn (see GEARBOX.md, Performance);</li>
	 * <li>an ambient light, which keeps the shadows from going black.</li>
	 * </ul>
	 * The shadow casters are declared static: the map is kept from one image to the next, and drawn again only when the
	 * gearbox moves (see gearboxMoved()), not when only the camera does.
	 */
	Lighting createLighting() {
		keyLight = new DirectionalLight(lightDirection(KEY_AZIMUTH, KEY_ELEVATION), KEY_INTENSITY);
		keyLight.setLightColor(KEY_COLOR);
		keyLight.setShadowingElement(stage);
		keyLight.setShadowMapSize(KEY_SHADOW_MAP_SIZE);
		keyLight.setShadowFilter(ShadowFilter.PCF_3X3);
		keyLight.setStaticShadowCasters(true);

		rimLight = new DirectionalLight(lightDirection(RIM_AZIMUTH, RIM_ELEVATION), RIM_INTENSITY);
		rimLight.setLightColor(RIM_COLOR);
		rimLight.setCastShadows(false);

		AmbientLight ambient = new AmbientLight(AMBIENT_INTENSITY);
		ambient.setLightColor(AMBIENT_COLOR);
		Lighting lighting = new Lighting(keyLight, ambient, true);
		lighting.addDirectionalLight(rimLight);
		return lighting;
	}

	/**
	 * The direction of a DirectionalLight that comes from the given azimuth (around Z, from the X axis) and elevation
	 * (above the horizon), in degrees: Aventura wants the direction in which the light travels, the opposite.
	 */
	static Vector3 lightDirection(float azimuthDegrees, float elevationDegrees) {
		double azimuth = Math.toRadians(azimuthDegrees), elevation = Math.toRadians(elevationDegrees);
		return new Vector3((float) (-Math.cos(elevation) * Math.cos(azimuth)), (float) (-Math.cos(elevation) * Math.sin(azimuth)),
				(float) -Math.sin(elevation));
	}

	/** Tells the key light that the gearbox has moved: its shadow map must be drawn again. */
	void gearboxMoved() {
		keyLight.invalidateShadowMap();
	}

	// ****************************************************************************************************************
	// ***** 4. The contexts
	// ****************************************************************************************************************

	/** A perspective projection, a horizontal field of view of DEFAULT_FIELD_OF_VIEW, an image IMAGE_WIDTH pixels wide. */
	public static PerspectiveContext createPerspectiveContext() {
		return createPerspectiveContext(IMAGE_WIDTH);
	}

	public static PerspectiveContext createPerspectiveContext(int imageWidth) {
		float viewWidth = VIEW_WIDTH, viewHeight = VIEW_WIDTH * 9 / 16;
		PerspectiveContext pContext = new PerspectiveContext(viewWidth, viewHeight, viewDistance(viewWidth, DEFAULT_FIELD_OF_VIEW), FAR_DISTANCE,
				PerspectiveType.FRUSTUM, Math.round(imageWidth / viewWidth));
		pContext.setResizeMode(PerspectiveContext.ResizeMode.KEEP_SCALE);
		return pContext;
	}

	/**
	 * Smooth shading, textures with mipmapping, shadows, the reflections of the metals with their Fresnel term, the haze;
	 * no halo for the lights, which are not in view. The edges are set by setRendering().
	 */
	public static RenderContext createRenderContext() {
		RenderContext rContext = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE);
		rContext.setTextureProcessing(true);
		rContext.setMipmapping(true);
		rContext.setShadowing(true);
		rContext.setReflections(true);
		rContext.setFresnel(true);
		rContext.setAtmosphere(true);
		rContext.setLightGlow(false);
		return rContext;
	}

	/**
	 * Sets one of the renderings of the Rendering menu: its rendering type, and the edges over it. In the CAD rendering,
	 * thin dark edges over the shading; in the technical drawing, black edges on faces of a single light gray
	 * (RenderingType.MONOCHROME: the faces only hide what is behind them). Elsewhere, no edges but those of every
	 * triangle, as they are made: in the Lines, and in the Monochrome rendering, the hidden lines of the engine as they
	 * are, the faces of the color of the background, the edges of the color of the Elements.
	 *
	 * <p>With the edges, the floor around the stage is taken out of the World: its parts meet in lines that cross the
	 * floor, edges of the parts that a drawing should not show. The floor of the stage stays, a plate under the gearbox.
	 *
	 * <p>The edges are drawn by the rendering thread alone (see RenderEngine.rasterize()): with them the image is shared
	 * between the cores no more, and costs more.
	 */
	public void setRendering(Rendering rendering) {
		this.rendering = rendering;
		world.getElements().removeAll(outerFloor);
		if (!rendering.edges) world.getElements().addAll(outerFloor);
		rContext.setRenderingType(rendering.type);
		rContext.setRenderingLines(rendering.edges && rendering.type != RenderingType.MONOCHROME);
		rContext.setEdgeAngle(rendering.edges ? EDGE_ANGLE : 0); // 0: every edge of every triangle
		rContext.setEdgeColor(rendering == Rendering.DRAWING ? DRAWING_EDGE_COLOR : rendering == Rendering.CAD ? CAD_EDGE_COLOR : null);
		rContext.setMonochromeColor(rendering == Rendering.DRAWING ? DRAWING_FACE_COLOR : null);
	}

	public Rendering getRendering() {
		return rendering;
	}

	/** The distance from the eye at which a view plane of the given width sees the given field of view (see StarshipInterior). */
	static float viewDistance(float viewWidth, float fieldOfViewDegrees) {
		return viewWidth / 2 / (float) Math.tan(Math.toRadians(fieldOfViewDegrees) / 2);
	}

	public void setFieldOfView(float degrees) {
		fieldOfView = clamp(degrees, MIN_FIELD_OF_VIEW, MAX_FIELD_OF_VIEW);
		applyFieldOfView();
	}

	public float getFieldOfView() {
		return fieldOfView;
	}

	/**
	 * Places the view plane for the field of view, for the width of the image (see StarshipInterior.applyFieldOfView()).
	 * In the orthographic projection, sets the scale of the image instead (see setOrthographic()).
	 */
	private void applyFieldOfView() {
		int pixels = guiView != null ? guiView.getViewWidth() : pContext.getPixelWidth();
		if (orthographic) {
			int ppu = Math.max(1, Math.round(pixels / orthographicWidth()));
			if (ppu != pContext.getPPU()) pContext.setPPU(ppu);
			return;
		}
		float viewWidth = (float) pixels / pContext.getPPU();
		float distance = viewDistance(viewWidth, fieldOfView);
		if (distance != pContext.getPerspective().getDist()) pContext.getPerspective().setDist(distance);
	}

	/**
	 * Switches between the perspective projection and the orthographic projection of a CAD software, for all the
	 * cameras (PerspectiveContext.setPerspectiveType(): the RenderEngine follows at its next image).
	 *
	 * In the orthographic projection, all the rays of the view are parallel: the edges that are parallel in the gearbox
	 * stay parallel in the image, and a length has the same size near and far. What the image shows no longer depends
	 * on the distance of the camera, only on the width of its window: the scale of the drawing, in pixels per meter
	 * (PerspectiveContext.setPPU()). To switch without a jump, and to keep the wheel and the flight of the helicopter
	 * coming closer and going farther, that width is the one the perspective sees at the distance of the point looked
	 * at, for the current field of view (see orthographicWidth()): what is at that distance keeps its size, what is
	 * nearer gets smaller, what is farther larger, and the vanishing lines straighten up.
	 *
	 * The engine draws an orthographic view with parallel rays everywhere: the highlights and the reflections of the
	 * metals too; no haze (the floor no longer fades into the backdrop), and a backdrop of the single color of the line
	 * of sight.
	 */
	public void setOrthographic(boolean orthographic) {
		if (orthographic == this.orthographic) return;
		this.orthographic = orthographic;
		if (orthographic) {
			pContext.setPerspectiveType(PerspectiveType.ORTHOGRAPHIC);
		} else {
			pContext.setPerspectiveType(PerspectiveType.FRUSTUM);
			pContext.setPPU(perspectivePPU); // Back to the small window of the perspective, on its near plane
		}
		applyFieldOfView();
		lapTimes.reset();
		if (orthographicItem != null) orthographicItem.setSelected(orthographic);
	}

	public boolean isOrthographic() {
		return orthographic;
	}

	/**
	 * The width of the window of the orthographic projection: the width that the perspective sees, with the current
	 * field of view, at the distance of the point the camera looks at.
	 */
	float orthographicWidth() {
		float distance = camera.getEye().minus(target()).length();
		return 2 * distance * (float) Math.tan(Math.toRadians(fieldOfView) / 2);
	}

	// ****************************************************************************************************************
	// ***** 6. The view, its window and its controls
	// ****************************************************************************************************************

	public GUIView createView(PerspectiveContext context) {
		frame = new JFrame(TITLE);
		frame.setIconImages(DemoIcon.images());
		frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
		frame.addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				stopAnimation();
				resizeTimer.stop();
			}
		});

		statistics = new StatisticsWindow(frame, TITLE, world, renderer);
		statistics.setImageDescription(() -> guiView.getViewWidth() + " x " + guiView.getViewHeight() + " pixels, " + cameraMode.label);
		statistics.setExtraSection(this::extraStatistics);
		statistics.printOnClose();

		JMenuBar menuBar = new JMenuBar();
		menuBar.add(createCameraMenu());
		menuBar.add(createGearsMenu());
		menuBar.add(createRenderingMenu());
		menuBar.add(createEffectsMenu());
		frame.setJMenuBar(menuBar);
		updateEffectsMenu();

		SwingView view = new SwingView(context, frame);
		view.setImageReuse(true);
		panel = new JPanel() {
			@Override
			public void paintComponent(Graphics graphics) {
				super.paintComponent(graphics);
				graphics.drawImage(view.getImageView(), 0, 0, null);
			}
		};
		panel.setBackground(Color.BLACK);
		panel.setPreferredSize(new Dimension(context.getPixelWidth(), context.getPixelHeight()));
		frame.getContentPane().add(panel);
		frame.pack();
		frame.setLocationRelativeTo(null);

		installMouseControls();
		installKeyboardControls();
		installResizeControl();
		return view;
	}

	/** The gears and their speeds, and the rendering times of the last lap of the helicopter. */
	private String extraStatistics() {
		StringBuilder text = new StringBuilder();
		text.append(String.format(Locale.ROOT, "GEARS: ratio %.2f, input %.0f turns per minute, output %.2f%s%n", Gearbox.ratio(), speed,
				speed / Gearbox.ratio(), !turning ? " (stopped)"
						: actualSpeed < speed - 0.05f ? String.format(Locale.ROOT, " (slowed to %.1f against the stroboscopic effect)", actualSpeed) : ""));
		if (lastLapReport != null) text.append("\n").append(lastLapReport);
		return text.toString();
	}

	private void installMouseControls() {
		MouseAdapter mouseControls = new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent e) {
				lastMouseX = e.getX();
				lastMouseY = e.getY();
			}

			@Override
			public void mouseDragged(MouseEvent e) {
				int dx = e.getX() - lastMouseX, dy = e.getY() - lastMouseY;
				lastMouseX = e.getX();
				lastMouseY = e.getY();
				turnCamera(DRAG_ANGLE_PER_WIDTH * dx / panel.getWidth(), DRAG_ANGLE_PER_HEIGHT * dy / panel.getHeight());
			}

			@Override
			public void mouseWheelMoved(MouseWheelEvent e) {
				zoomCamera((float) -e.getPreciseWheelRotation());
			}
		};
		panel.addMouseListener(mouseControls);
		panel.addMouseMotionListener(mouseControls);
		panel.addMouseWheelListener(mouseControls);
	}

	private void installKeyboardControls() {
		JComponent root = frame.getRootPane();
		bindKey(root, KeyEvent.VK_UP, "closer", () -> zoomCamera(1));
		bindKey(root, KeyEvent.VK_DOWN, "farther", () -> zoomCamera(-1));
		bindKey(root, KeyEvent.VK_LEFT, "turnLeft", () -> turnCamera(-0.12f, 0));
		bindKey(root, KeyEvent.VK_RIGHT, "turnRight", () -> turnCamera(0.12f, 0));
		bindKey(root, KeyStroke.getKeyStroke('+'), "wider", () -> changeFieldOfView(fieldOfView + FIELD_OF_VIEW_STEP));
		bindKey(root, KeyStroke.getKeyStroke('-'), "narrower", () -> changeFieldOfView(fieldOfView - FIELD_OF_VIEW_STEP));
		bindKey(root, KeyEvent.VK_ADD, "widerKeypad", () -> changeFieldOfView(fieldOfView + FIELD_OF_VIEW_STEP));
		bindKey(root, KeyEvent.VK_SUBTRACT, "narrowerKeypad", () -> changeFieldOfView(fieldOfView - FIELD_OF_VIEW_STEP));
	}

	private static void bindKey(JComponent component, int keyCode, String name, Runnable action) {
		bindKey(component, KeyStroke.getKeyStroke(keyCode, 0), name, action);
	}

	private static void bindKey(JComponent component, KeyStroke key, String name, Runnable action) {
		component.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, name);
		component.getActionMap().put(name, new AbstractAction() {
			@Override
			public void actionPerformed(ActionEvent e) {
				action.run();
			}
		});
	}

	private void installResizeControl() {
		resizeTimer = new Timer(RESIZE_DELAY_MS, e -> resizeView());
		resizeTimer.setRepeats(false);
		panel.addComponentListener(new ComponentAdapter() {
			@Override
			public void componentResized(ComponentEvent e) {
				resizeTimer.restart();
			}
		});
	}

	private void resizeView() {
		int width = panel.getWidth(), height = panel.getHeight();
		if (width < 1 || height < 1) return;
		if (width == guiView.getViewWidth() && height == guiView.getViewHeight()) return;
		guiView.resize(width, height);
		if (!animating) render();
	}

	/** Renders an image. Every rendering of the application goes through here. */
	void render() {
		applyFieldOfView();
		long start = System.nanoTime();
		renderer.render();
		lastRenderNanos = System.nanoTime() - start;
		if (frame == null) return; // Without a window (tests)
		long millis = Math.round(lastRenderNanos / 1e6);
		String gears = !turning ? "gears stopped"
				: actualSpeed < speed - 0.05f
						? String.format(Locale.ROOT, "%.1f / %.2f turns per minute (%.0f asked: slowed to the image rate)", actualSpeed, actualSpeed / Gearbox.ratio(), speed)
						: String.format(Locale.ROOT, "%.0f / %.2f turns per minute", speed, speed / Gearbox.ratio());
		String title = String.format(Locale.ROOT, "%s - %s, %s%.0f° - %s - %d ms per image (%.1f per second)", TITLE, cameraMode.label,
				orthographic ? "orthographic, " : "", fieldOfView, gears, millis, 1e9 / Math.max(lastRenderNanos, 1));
		if (cameraMode == CameraMode.HELICOPTER && lapCount > 0) {
			title += String.format(Locale.ROOT, " - lap %d: %.1f ms on average", lapCount, lastLapAverage);
		}
		frame.setTitle(title);
	}

	// ****************************************************************************************************************
	// ***** Menus
	// ****************************************************************************************************************

	private JMenu createCameraMenu() {
		JMenu menu = new JMenu("Camera");
		menu.setMnemonic(KeyEvent.VK_C);
		ButtonGroup group = new ButtonGroup();
		addCameraItem(menu, group, CameraMode.HELICOPTER, KeyEvent.VK_H);
		addCameraItem(menu, group, CameraMode.ORBIT, KeyEvent.VK_O);
		addCameraItem(menu, group, CameraMode.CLOSE_UP, KeyEvent.VK_C);
		menu.addSeparator();
		orthographicItem = new JCheckBoxMenuItem("Orthographic projection", orthographic);
		orthographicItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_P, 0));
		orthographicItem.addActionListener(e -> {
			setOrthographic(orthographicItem.isSelected());
			if (!animating) render();
		});
		menu.add(orthographicItem);
		menu.addSeparator();
		addMenuItem(menu, "Reset camera", KeyStroke.getKeyStroke(KeyEvent.VK_R, 0), this::resetCamera);
		menu.addSeparator();
		menu.add(createFieldOfViewMenu());
		menu.addSeparator();
		menu.add(statistics.createMenuItem());
		return menu;
	}

	private JMenu createFieldOfViewMenu() {
		JMenu menu = new JMenu("Field of view");
		for (float preset : FIELD_OF_VIEW_PRESETS) {
			JRadioButtonMenuItem item = new JRadioButtonMenuItem(String.format(Locale.ROOT, "%.0f°%s", preset,
					preset == DEFAULT_FIELD_OF_VIEW ? " (default)" : preset == CLOSE_UP_FIELD_OF_VIEW ? " (close-up)" : ""), preset == fieldOfView);
			item.addActionListener(e -> changeFieldOfView(preset));
			fieldOfViewGroup.add(item);
			menu.add(item);
			fieldOfViewItems.put(preset, item);
		}
		menu.addSeparator();
		addMenuItem(menu, "Wider (+)", null, () -> changeFieldOfView(fieldOfView + FIELD_OF_VIEW_STEP));
		addMenuItem(menu, "Narrower (-)", null, () -> changeFieldOfView(fieldOfView - FIELD_OF_VIEW_STEP));
		return menu;
	}

	/** Sets the field of view, shows it in the menu and renders. */
	private void changeFieldOfView(float degrees) {
		setFieldOfView(degrees);
		JRadioButtonMenuItem item = fieldOfViewItems.get(fieldOfView);
		if (item != null) item.setSelected(true);
		else fieldOfViewGroup.clearSelection();
		if (!animating) render();
	}

	private void addCameraItem(JMenu menu, ButtonGroup group, CameraMode mode, int keyCode) {
		JRadioButtonMenuItem item = new JRadioButtonMenuItem(mode.label, cameraMode == mode);
		item.setAccelerator(KeyStroke.getKeyStroke(keyCode, 0));
		item.addActionListener(e -> setCameraMode(mode));
		group.add(item);
		menu.add(item);
		cameraItems.put(mode, item);
	}

	/** Gears menu: turning or not, the speed of the input shaft (an exclusive choice), the direction, the exploded view. */
	private JMenu createGearsMenu() {
		JMenu menu = new JMenu("Gears");
		menu.setMnemonic(KeyEvent.VK_G);
		turningItem = new JCheckBoxMenuItem("Turning", turning);
		turningItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0));
		turningItem.addActionListener(e -> setTurning(turningItem.isSelected()));
		menu.add(turningItem);
		menu.addSeparator();
		ButtonGroup group = new ButtonGroup();
		for (float s : SPEEDS) {
			JRadioButtonMenuItem item = new JRadioButtonMenuItem(String.format(Locale.ROOT, "Input %.0f turns per minute (output %.2f)", s, s / Gearbox.ratio()),
					s == speed);
			item.addActionListener(e -> speed = s);
			group.add(item);
			menu.add(item);
		}
		addMenuItem(menu, "Reverse", KeyStroke.getKeyStroke(KeyEvent.VK_V, 0), () -> direction = -direction);
		JCheckBoxMenuItem strobeItem = new JCheckBoxMenuItem("No stroboscopic effect (slow down to the image rate)", antiStroboscope);
		strobeItem.addActionListener(e -> antiStroboscope = strobeItem.isSelected());
		menu.add(strobeItem);
		menu.addSeparator();
		addMenuItem(menu, "Exploded view / assembled", KeyStroke.getKeyStroke(KeyEvent.VK_X, 0), this::toggleExplosion);
		return menu;
	}

	private JMenu createRenderingMenu() {
		JMenu menu = new JMenu("Rendering");
		menu.setMnemonic(KeyEvent.VK_R);
		ButtonGroup group = new ButtonGroup();
		for (Rendering r : Rendering.values()) {
			addRenderingItem(menu, group, r);
			if (r == Rendering.DRAWING) menu.addSeparator();
		}
		return menu;
	}

	private void addRenderingItem(JMenu menu, ButtonGroup group, Rendering r) {
		JRadioButtonMenuItem item = new JRadioButtonMenuItem(r.label, rendering == r);
		item.addActionListener(e -> {
			setRendering(r);
			updateEffectsMenu();
			if (!animating) render();
		});
		group.add(item);
		menu.add(item);
	}

	private JMenu createEffectsMenu() {
		JMenu menu = new JMenu("Effects");
		menu.setMnemonic(KeyEvent.VK_E);
		textureItem = addEffectItem(menu, "Textures", rContext.isTextureProcessing(), on -> rContext.setTextureProcessing(on));
		mipmappingItem = addEffectItem(menu, "Mipmapping", rContext.isMipmapping(), on -> rContext.setMipmapping(on));
		specularItem = addEffectItem(menu, "Specular highlights", lighting.hasSpecular(), on -> lighting.setSpecularLight(on));
		reflectionsItem = addEffectItem(menu, "Reflections of the metals", rContext.isReflections(), on -> rContext.setReflections(on));
		fresnelItem = addEffectItem(menu, "Fresnel term", rContext.isFresnel(), on -> rContext.setFresnel(on));
		menu.addSeparator();
		shadowsItem = addEffectItem(menu, "Shadows", rContext.isShadowing(), on -> rContext.setShadowing(on));
		softShadowsItem = addEffectItem(menu, "Soft shadows", true, on -> keyLight.setShadowFilter(on ? ShadowFilter.PCF_3X3 : ShadowFilter.HARD));
		rimItem = addEffectItem(menu, "Rim light", rimLightOn, this::setRimLight);
		menu.addSeparator();
		backdropItem = addEffectItem(menu, "Backdrop (gradient)", world.getBackgroundGradient() != null, this::setBackdrop);
		hazeItem = addEffectItem(menu, "Haze", atmosphere.isHaze(), on -> atmosphere.setHaze(on));
		return menu;
	}

	private JCheckBoxMenuItem addEffectItem(JMenu menu, String label, boolean selected, Consumer<Boolean> apply) {
		JCheckBoxMenuItem item = new JCheckBoxMenuItem(label, selected);
		item.addActionListener(e -> {
			apply.accept(item.isSelected());
			updateEffectsMenu();
			if (!animating) render();
		});
		menu.add(item);
		return item;
	}

	/** Grays out the effects the current rendering type does not use. */
	private void updateEffectsMenu() {
		if (textureItem == null) return;
		RenderingType type = rContext.getRenderingType();
		boolean lit = type == RenderingType.FLAT || type == RenderingType.INTERPOLATE;
		textureItem.setEnabled(lit || type == RenderingType.UNLIT);
		mipmappingItem.setEnabled(textureItem.isEnabled() && textureItem.isSelected());
		specularItem.setEnabled(lit);
		reflectionsItem.setEnabled(lit);
		fresnelItem.setEnabled(lit && reflectionsItem.isSelected());
		shadowsItem.setEnabled(lit);
		softShadowsItem.setEnabled(lit && shadowsItem.isSelected());
		rimItem.setEnabled(lit);
		hazeItem.setEnabled(type != RenderingType.LINE);
	}

	private static void addMenuItem(JMenu menu, String label, KeyStroke accelerator, Runnable action) {
		JMenuItem item = new JMenuItem(label);
		if (accelerator != null) item.setAccelerator(accelerator);
		item.addActionListener(e -> action.run());
		menu.add(item);
	}

	/**
	 * Switches the rim light on or off. Light.setEnabled(): a light switched off stays in the Lighting but costs nothing,
	 * neither in the shading nor in the shadow pass (see StarshipInterior).
	 */
	public void setRimLight(boolean on) {
		rimLightOn = on;
		rimLight.setEnabled(on);
	}

	/** Shows the backdrop in a gradient, or the flat BACKGROUND color behind the gearbox. */
	public void setBackdrop(boolean on) {
		world.setBackgroundGradient(on ? new BackgroundGradient(BACKGROUND_ZENITH, BACKGROUND_HORIZON, BACKGROUND_NADIR) : null);
	}

	// ****************************************************************************************************************
	// ***** The gears
	// ****************************************************************************************************************

	/** Starts or stops the gears (the Space key). */
	void setTurning(boolean on) {
		turning = on;
		if (turningItem != null) turningItem.setSelected(on);
		updateAnimation();
	}

	/** Takes the gearbox apart, or puts it back together, in EXPLOSION_SECONDS. */
	void toggleExplosion() {
		explosionTarget = explosionTarget > 0.5f ? 0 : 1;
		updateAnimation();
	}

	/**
	 * Moves the gears on by the given time: the input shaft turns by its speed times the time (2 pi per turn), the others
	 * follow (Gearbox.setInputAngle()); the exploded view goes towards its target, eased so that it starts and stops
	 * slowly. The shadow maps are drawn again if anything moved.
	 *
	 * <p><b>The stroboscopic effect.</b> An animation shows the gears at instants, a few times per second, as a
	 * stroboscope does. The teeth all look alike: from one image to the next, the eye matches each tooth with the nearest
	 * tooth of the next image, which is not necessarily the same one. If a tooth moves by less than half a tooth between
	 * two images, the nearest is the same tooth and the gear is seen turning the right way; by more than half a tooth, the
	 * nearest is the tooth behind it, and the gear seems to turn backwards; by exactly one tooth, it seems to stand still
	 * (the "wagon wheel" of the westerns, and the theorem of Nyquist and Shannon: a pattern must be sampled at least twice
	 * per period). The fastest pattern is the teeth of pinion 1: at 24 turns per minute and 15 images per second, they
	 * move by half a tooth per image, and the illusion begins. With antiStroboscope on (the Gears menu), the gears are
	 * slowed down when the images come too slowly: at most MAX_TOOTH_PER_IMAGE of a tooth per image, a margin under the
	 * half, as the rate of the images varies. The title shows the speed they really have.
	 */
	void advanceGears(float seconds) {
		boolean moved = false;
		if (turning) {
			float step = direction * speed / 60f * 2 * (float) Math.PI * seconds;
			float maxStep = MAX_TOOTH_PER_IMAGE * 2 * (float) Math.PI / Gearbox.Z1;
			if (antiStroboscope && Math.abs(step) > maxStep) step = Math.signum(step) * maxStep;
			actualSpeed = seconds > 0 ? Math.abs(step) / seconds * 60 / (2 * (float) Math.PI) : speed;
			float angle = gearbox.getInputAngle() + step;
			gearbox.setInputAngle(angle % (2 * (float) Math.PI * Gearbox.Z2 * Gearbox.Z4)); // A whole number of turns of every shaft
			moved = true;
		}
		if (explosion != explosionTarget) {
			float step = seconds / EXPLOSION_SECONDS;
			explosion = explosionTarget > explosion ? Math.min(explosionTarget, explosion + step) : Math.max(explosionTarget, explosion - step);
			gearbox.setExplosion(ease(explosion));
			moved = true;
		}
		if (moved) gearboxMoved();
	}

	/** Eases a fraction from 0 to 1: slow at both ends (smoothstep). */
	static float ease(float t) {
		return t * t * (3 - 2 * t);
	}

	// ****************************************************************************************************************
	// ***** Camera control
	// ****************************************************************************************************************

	/**
	 * The eye of the helicopter at the given time of its flight: it turns around the center of the gearbox, one lap in
	 * LAP_SECONDS, at a distance and an elevation that change twice per lap (sines of twice the azimuth), so that it comes
	 * closer and goes lower in front of each long side, and farther and higher above the ends.
	 */
	static Vector4 helicopterEye(float time) {
		double azimuth = Math.toRadians(HELICOPTER_START_AZIMUTH) + 2 * Math.PI * time / LAP_SECONDS;
		float distance = HELICOPTER_DISTANCE + HELICOPTER_DISTANCE_SWING * (float) Math.cos(2 * azimuth);
		float elevation = HELICOPTER_ELEVATION + HELICOPTER_ELEVATION_SWING * (float) Math.cos(2 * azimuth + 0.6);
		return Gearbox.center().plus(lineOfSight((float) azimuth, (float) Math.toRadians(elevation)).times(distance));
	}

	/**
	 * The eye of the helicopter, moved away and up when the gearbox comes apart, so that its parts stay in view: the same
	 * flight, around a higher target, from farther.
	 */
	Vector4 helicopterEye() {
		float apart = ease(explosion);
		Vector4 eye = helicopterEye(helicopterTime);
		Vector4 fromCenter = eye.minus(Gearbox.center());
		return helicopterTarget().plus(fromCenter.times(1 + EXPLODED_DISTANCE_FACTOR * apart));
	}

	/** The point the helicopter looks at: the center of the gearbox, higher when the gearbox is taken apart. */
	Vector4 helicopterTarget() {
		return Gearbox.center().plus(new Vector4(0, 0, EXPLODED_TARGET_RISE * ease(explosion), 0));
	}

	/** The point of the close-up: where the pinion of the first stage meets its wheel, on the pitch circles. */
	static Vector4 closeUpTarget() {
		float x = Gearbox.Axis.INPUT.x + Gearbox.MODULE1 * Gearbox.Z1 / 2;
		return new Vector4(x, Gearbox.STAGE1_Y, Gearbox.AXIS_HEIGHT + 0.05f, 1);
	}

	/** Turns the camera after a mouse drag (radians): the helicopter and the close-up give the controls to the orbit. */
	private void turnCamera(float horizontalAngle, float verticalAngle) {
		if (cameraMode != CameraMode.ORBIT) takeControls();
		orbitAzimuth -= (float) Math.toDegrees(horizontalAngle);
		orbitElevation = clamp(orbitElevation + (float) Math.toDegrees(verticalAngle), MIN_ELEVATION, MAX_ELEVATION);
		updateCamera();
		if (!animating) render();
	}

	/** Comes closer (positive notches) or goes away. */
	private void zoomCamera(float notches) {
		if (cameraMode != CameraMode.ORBIT) takeControls();
		orbitDistance = clamp(orbitDistance - notches * ORBIT_STEP, MIN_ORBIT_DISTANCE, MAX_ORBIT_DISTANCE);
		updateCamera();
		if (!animating) render();
	}

	/** Switches to the orbit from where the camera is: same eye, looking at the center of the gearbox. */
	private void takeControls() {
		Vector4 fromCenter = camera.getEye().minus(Gearbox.center());
		orbitDistance = clamp(fromCenter.length(), MIN_ORBIT_DISTANCE, MAX_ORBIT_DISTANCE);
		orbitAzimuth = (float) Math.toDegrees(Math.atan2(fromCenter.getY(), fromCenter.getX()));
		orbitElevation = clamp((float) Math.toDegrees(Math.asin(fromCenter.getZ() / fromCenter.length())), MIN_ELEVATION, MAX_ELEVATION);
		setCameraMode(CameraMode.ORBIT);
	}

	/** The point the camera looks at, in the current mode. */
	Vector4 target() {
		switch (cameraMode) {
		case HELICOPTER:
			return helicopterTarget();
		case CLOSE_UP:
			return closeUpTarget();
		default:
			return Gearbox.center();
		}
	}

	/** Places the Camera according to the current mode. Only the Camera moves around the gearbox. */
	void updateCamera() {
		switch (cameraMode) {
		case HELICOPTER:
			camera.updateCamera(helicopterEye(), helicopterTarget(), Vector4.zAxis());
			break;
		case ORBIT:
			Vector4 eye = Gearbox.center().plus(lineOfSight((float) Math.toRadians(orbitAzimuth), (float) Math.toRadians(orbitElevation)).times(orbitDistance));
			camera.updateCamera(eye, Gearbox.center(), Vector4.zAxis());
			break;
		case CLOSE_UP:
			double swing = CLOSE_UP_SWING * Math.sin(2 * Math.PI * closeUpTime / CLOSE_UP_SECONDS);
			Vector4 direction = lineOfSight((float) Math.toRadians(CLOSE_UP_AZIMUTH + swing), (float) Math.toRadians(CLOSE_UP_ELEVATION));
			camera.updateCamera(closeUpTarget().plus(direction.times(CLOSE_UP_DISTANCE)), closeUpTarget(), Vector4.zAxis());
			break;
		}
	}

	/** Changes the camera mode; the close-up narrows the field of view, the others widen it back. */
	void setCameraMode(CameraMode mode) {
		if (mode == cameraMode) return;
		if (mode == CameraMode.CLOSE_UP) changeFieldOfView(CLOSE_UP_FIELD_OF_VIEW);
		else if (cameraMode == CameraMode.CLOSE_UP) changeFieldOfView(DEFAULT_FIELD_OF_VIEW);
		cameraMode = mode;
		lapTimes.reset();
		if (cameraItems.containsKey(mode)) cameraItems.get(mode).setSelected(true);
		updateCamera();
		updateAnimation();
		if (!animating) render();
	}

	/** Back to the start of the flight, of the swing, or of the orbit. */
	private void resetCamera() {
		helicopterTime = 0;
		closeUpTime = 0;
		orbitAzimuth = ORBIT_AZIMUTH;
		orbitElevation = ORBIT_ELEVATION;
		orbitDistance = ORBIT_DISTANCE;
		lapTimes.reset();
		updateCamera();
		if (!animating) render();
	}

	// ****************************************************************************************************************
	// ***** The animation
	// ****************************************************************************************************************

	/** True if something moves by itself: the gears, the exploded view, the helicopter or the close-up. */
	boolean needsAnimation() {
		return turning || explosion != explosionTarget || cameraMode != CameraMode.ORBIT;
	}

	/** Starts or stops the chain of images, depending on what moves. */
	void updateAnimation() {
		if (frame == null) return; // Without a window
		if (needsAnimation()) startAnimation();
		else {
			stopAnimation();
			render();
		}
	}

	/**
	 * Starts the chain of images: each image is rendered on the Swing thread, then the next one is asked for
	 * (invokeLater()), so that the events of the mouse and the keyboard are handled between two images (see
	 * TempleRuins.startTour()). Each step moves everything by the time elapsed since the previous one: the speeds do not
	 * depend on the speed of the computer.
	 */
	private void startAnimation() {
		if (animating) return;
		animating = true;
		lastStepNanos = System.nanoTime();
		scheduleStep(++animationRun);
	}

	private void scheduleStep(int run) {
		SwingUtilities.invokeLater(() -> {
			if (!animating || run != animationRun) return;
			step();
			if (needsAnimation()) scheduleStep(run);
			else animating = false;
		});
	}

	private void stopAnimation() {
		animating = false;
		animationRun++;
	}

	/** One image of the animation. */
	void step() {
		long now = System.nanoTime();
		float elapsed = (now - lastStepNanos) / 1e9f;
		lastStepNanos = now;
		advance(Math.min(elapsed, MAX_STEP_SECONDS));
		render();
		lapTimes.add(lastRenderNanos / 1e6);
		lapTimes.addDuration(elapsed);
	}

	/** Moves everything by the given time: the gears, then the camera. A lap of the helicopter prints its statistics. */
	public void advance(float seconds) {
		advanceGears(seconds);
		if (cameraMode == CameraMode.HELICOPTER) {
			float previous = helicopterTime;
			helicopterTime = (helicopterTime + seconds) % LAP_SECONDS;
			if (helicopterTime < previous) finishLap();
		} else if (cameraMode == CameraMode.CLOSE_UP) {
			closeUpTime = (closeUpTime + seconds) % CLOSE_UP_SECONDS;
		}
		updateCamera();
	}

	/** End of a lap of the helicopter: its rendering times are printed, shown in the title and in the statistics. */
	private void finishLap() {
		if (lapTimes.getCount() > 0) {
			lapCount++;
			lastLapAverage = lapTimes.getAverageMillis();
			lastLapReport = "HELICOPTER, LAP " + lapCount + " (" + guiView.getViewWidth() + " x " + guiView.getViewHeight() + " pixels)\n" + lapTimes;
			System.out.println(lastLapReport + "\n");
		}
		lapTimes.reset();
	}

	// ****************************************************************************************************************
	// ***** Helpers
	// ****************************************************************************************************************

	/** Unit vector of a direction given by its azimuth (around Z, from the X axis) and its elevation, in radians. */
	static Vector4 lineOfSight(float azimuth, float elevation) {
		float horizontal = (float) Math.cos(elevation);
		return new Vector4(horizontal * (float) Math.cos(azimuth), horizontal * (float) Math.sin(azimuth), (float) Math.sin(elevation), 0);
	}

	static float clamp(float value, float min, float max) {
		return Math.max(min, Math.min(max, value));
	}

	// ****************************************************************************************************************
	// ***** For the tests and DocumentationImages
	// ****************************************************************************************************************

	/** The helicopter at the given time of its flight. */
	public void showHelicopterAt(float time) {
		cameraMode = CameraMode.HELICOPTER;
		helicopterTime = time;
		updateCamera();
	}

	/** The orbit, at the given azimuth, elevation (degrees) and distance (meters). */
	public void showOrbit(float azimuthDegrees, float elevationDegrees, float distance) {
		cameraMode = CameraMode.ORBIT;
		orbitAzimuth = azimuthDegrees;
		orbitElevation = elevationDegrees;
		orbitDistance = distance;
		updateCamera();
	}

	/** The close-up at the given time of its swing; the field of view is narrowed. */
	public void showCloseUp(float time) {
		cameraMode = CameraMode.CLOSE_UP;
		closeUpTime = time;
		setFieldOfView(CLOSE_UP_FIELD_OF_VIEW);
		updateCamera();
	}

	/** Turns the gears to the given angle of the input shaft, and takes the gearbox apart by the given fraction, at once. */
	public void setGears(float inputAngle, float explosionFraction) {
		gearbox.setInputAngle(inputAngle);
		explosion = explosionFraction;
		explosionTarget = explosionFraction;
		gearbox.setExplosion(ease(explosionFraction));
		gearboxMoved();
		updateCamera();
	}

	/** Renders into the given view (an ImageView, without a window), of any size. The field of view is kept. */
	public void setView(GUIView view) {
		guiView = view;
		renderer.setView(view);
	}

	/** Renders an image with the current camera, without a window. */
	public void renderImage() {
		render();
	}

	public World getWorld() {
		return world;
	}

	public Lighting getLighting() {
		return lighting;
	}

	public Gearbox getGearbox() {
		return gearbox;
	}

	public RenderEngine getRenderer() {
		return renderer;
	}

	public RenderContext getRenderContext() {
		return rContext;
	}

	public Camera getCamera() {
		return camera;
	}
}
