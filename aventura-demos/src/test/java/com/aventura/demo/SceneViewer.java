package com.aventura.demo;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.GraphicsEnvironment;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import javax.swing.ButtonGroup;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.filechooser.FileNameExtensionFilter;

import com.aventura.context.RenderContext.RenderingType;
import com.aventura.context.RenderContext;
import com.aventura.context.PerspectiveContext;
import com.aventura.engine.RenderEngine;
import com.aventura.io.FormatVersion;
import com.aventura.io.Lens;
import com.aventura.io.ModelDocument;
import com.aventura.io.ModelFiles;
import com.aventura.io.ModelUpgradeRefusedException;
import com.aventura.io.Rendering;
import com.aventura.io.SaveOptions;
import com.aventura.io.SceneCamera;
import com.aventura.io.Shot;
import com.aventura.io.json.Av3dFormat;
import com.aventura.math.vector.Matrix4;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.atmosphere.Atmosphere;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.DirectionalLight;
import com.aventura.model.light.Lighting;
import com.aventura.model.light.ShadowFilter;
import com.aventura.model.light.ShadowingLight;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.view.SwingView;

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
 * Shows any DemoScene in a Swing window, with the camera moved by the mouse. The scenes are the ones of
 * DocumentationImages.scenes() (the images of the documentation), so a scene added there is also available here,
 * with no code to write.
 *
 *     mvn test-compile exec:java -Dexec.mainClass=com.aventura.demo.SceneViewer [-Dexec.args=scene]
 *
 * The textures are read from the classpath (see DemoTextures). The scene is given by its name
 * (urbanscape_street, fractal_landscape... the image file name without its extension); without argument, the
 * first one is shown, and the Scene menu switches between them.
 *
 * - Mouse drag: turns the camera around the point it looks at (left/right: around the vertical axis, up/down:
 *   higher or lower, up to 89 degrees). Mouse wheel: closer or farther.
 * - Rendering menu: the rendering types, and the shadows, soft shadows, textures and landmarks options (initially as
 *   the scene defines them). Soft shadows sets the filter of the shadow map of every light that casts shadows
 *   (ShadowFilter.PCF_3X3, or HARD when unchecked); it only shows when Shadows is on. Light glow makes the lights visible
 *   (a halo around the Point and Spot lights, hidden by the objects in front of them, a disc and a halo for the sun). Light shafts adds
 *   the light shafts of the sun (checked at the start if the scene's sun has some; it only shows when Light glow is on and the sun is in the field of view).
 *   Atmosphere fades the colors with the distance to the camera, towards the color of the air (haze) and in the fogs of the World (the volumes where the air is thick), for the scenes whose World has an Atmosphere; Haze and Fog switch each of these
 *   two branches (Atmosphere.setHaze(), setFog()) when the scene has one. View menu: back to the scene's camera (Ctrl+R), save the image shown (Ctrl+S), and the Statistics of the scene (key I): the size of its geometry
 *   (Elements, triangles, vertices, textures) and the time of each phase of the last image (StatisticsWindow, shared by the demos).
 * - File menu: open a model file (Ctrl+O), save the scene shown as a model file (Ctrl+Shift+S), in the Aventura format
 *   (.av3d, or .av3d.gz compressed), through the aventura-io module (ModelFiles); Open reads Wavefront OBJ files (.obj) too. A model opened is added to the Scene
 *   menu, under the name of its file. The file holds the World (its geometry, colors and maps, and since format 1.1 its
 *   atmosphere) and, since format 1.1, the scene as it is shown (docs/MODEL_FILE_IO.md): its lighting (with the soft
 *   shadows as the Rendering menu had them), and its default shot, the camera where the mouse left it, with its lens
 *   (the near plane of TempleRuins at 0.10), and the rendering options of the menus (sceneDocument()). A model opened
 *   is shown from its default shot (or its first shot), with its lighting, or from a camera that sees it whole with a
 *   default lighting for what the file does not have (fileScene()). The other shots of a file are kept when it is
 *   saved again. The textures computed by the program (the foliage of TempleRuins) are
 *   written as PNG images in a folder next to the model (temple.av3d: temple.maps/). Saving a model over its own file in
 *   another version of the format asks first (the UpgradeConfirmation of the I/O module, as a dialog), and keeps a copy
 *   of the old file (.bak).
 *
 * Threads: the Swing thread (EDT) only records what the user asks for, in an immutable ViewState, and requests a
 * rendering. The rendering (and the loading of a scene, which may take a moment) is done by a single background
 * thread, which owns the scene, the camera and the RenderEngine, and always renders the LATEST state: requests
 * made while an image is being rendered collapse into one more rendering. The window stays responsive, and a
 * slow scene just shows fewer images while the mouse moves. The SwingView repaints the window after each image,
 * as in the other applications.
 *
 * @author Olivier BARRY
 * @since 2026
 */
public class SceneViewer {

	// ***** Camera movement *****

	/** Mouse drag sensitivity, as in FractalLandscape: the whole width turns by PI, the whole height by PI/2 */
	static final float YAW_PER_WIDTH = (float) Math.PI;
	static final float PITCH_PER_HEIGHT = (float) Math.PI / 2;
	/** The camera never goes exactly above or below the point it looks at (the "up" vector would be undefined) */
	static final float MAX_ELEVATION = (float) Math.toRadians(89);
	/** Each notch of the mouse wheel multiplies the distance to the point looked at by this factor (or divides it) */
	static final float ZOOM_STEP = 1.1f;

	/**
	 * Position of the camera turned around the point it looks at: the vector poi -> eye is expressed in spherical
	 * coordinates (distance, azimuth around Z, elevation above the horizontal plane), then the azimuth is increased
	 * by yaw, the elevation by pitch (limited to +/- MAX_ELEVATION) and the distance multiplied by zoom.
	 *
	 * @param eye   the initial position of the camera
	 * @param poi   the point it looks at
	 * @param yaw   rotation around the vertical axis passing through poi, in radians
	 * @param pitch change of elevation, in radians (positive: higher)
	 * @param zoom  factor applied to the distance between the camera and poi
	 * @return the new position of the camera (a point: w = 1)
	 */
	static Vector4 orbitEye(Vector4 eye, Vector4 poi, float yaw, float pitch, float zoom) {
		double dx = eye.getX() - poi.getX(), dy = eye.getY() - poi.getY(), dz = eye.getZ() - poi.getZ();
		double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
		double azimuth = Math.atan2(dy, dx) + yaw;
		double elevation = Math.asin(dz / distance) + pitch;
		elevation = Math.max(-MAX_ELEVATION, Math.min(MAX_ELEVATION, elevation));
		distance *= zoom;
		return new Vector4(
				(float) (poi.getX() + distance * Math.cos(elevation) * Math.cos(azimuth)),
				(float) (poi.getY() + distance * Math.cos(elevation) * Math.sin(azimuth)),
				(float) (poi.getZ() + distance * Math.sin(elevation)),
				1);
	}

	/**
	 * The accumulated pitch, limited so that the elevation stays within +/- MAX_ELEVATION (orbitEye() limits the
	 * elevation anyway, but without this, dragging far beyond the limit would have to be undone before the camera
	 * comes back).
	 *
	 * @param pitch      accumulated pitch requested, in radians
	 * @param elevation0 elevation of the scene's own camera, in radians
	 */
	static float clampPitch(float pitch, double elevation0) {
		return (float) Math.max(-MAX_ELEVATION - elevation0, Math.min(MAX_ELEVATION - elevation0, pitch));
	}

	/** Elevation of eye above the horizontal plane of poi, in radians */
	static double elevation(Vector4 eye, Vector4 poi) {
		return Math.asin((eye.getZ() - poi.getZ()) / new Vector3(poi, eye).length());
	}

	/** Distance factor for a number of wheel notches (positive: farther, negative: closer) */
	static float zoomFactor(int notches) {
		return (float) Math.pow(ZOOM_STEP, notches);
	}

	/** Name of a scene for its image file name: the name without its extension */
	static String sceneName(String imageFileName) {
		int dot = imageFileName.lastIndexOf('.');
		return dot < 0 ? imageFileName : imageFileName.substring(0, dot);
	}

	/**
	 * What the user asked for: the scene, the camera movement and the rendering options. Immutable: the EDT replaces
	 * it, the rendering thread reads the latest one. A null option means "as the scene defines it" (not loaded yet).
	 */
	static final class ViewState {
		final String scene;
		final float yaw, pitch;
		final int zoomNotches;
		final RenderingType type;
		final Boolean shadows, textures, landmarks;
		/** Soft shadows (ShadowFilter.PCF_3X3 on every shadowing light), null = as the scene's lights define them */
		final Boolean softShadows;
		/** Visible lights (RenderContext.setLightGlow()), null = as the scene defines it */
		final Boolean lightGlow;
		/** Light shafts of the sun (RenderContext.setLightShafts()), null = as the scene's lights define them */
		final Boolean lightShafts;
		/** The atmosphere, the haze of the distance (RenderContext.setAtmosphere()), null = as the scene defines it */
		final Boolean atmosphere;
		/** The haze and the fogs of the atmosphere (Atmosphere.setHaze(), setFog()), null = as the scene's Atmosphere defines them */
		final Boolean haze, fog;

		ViewState(String scene, float yaw, float pitch, int zoomNotches, RenderingType type, Boolean shadows, Boolean textures, Boolean landmarks) {
			this(scene, yaw, pitch, zoomNotches, type, shadows, textures, landmarks, null);
		}

		ViewState(String scene, float yaw, float pitch, int zoomNotches, RenderingType type, Boolean shadows, Boolean textures, Boolean landmarks,
				Boolean softShadows) {
			this(scene, yaw, pitch, zoomNotches, type, shadows, textures, landmarks, softShadows, null);
		}

		ViewState(String scene, float yaw, float pitch, int zoomNotches, RenderingType type, Boolean shadows, Boolean textures, Boolean landmarks,
				Boolean softShadows, Boolean lightGlow) {
			this(scene, yaw, pitch, zoomNotches, type, shadows, textures, landmarks, softShadows, lightGlow, null);
		}

		ViewState(String scene, float yaw, float pitch, int zoomNotches, RenderingType type, Boolean shadows, Boolean textures, Boolean landmarks,
				Boolean softShadows, Boolean lightGlow, Boolean lightShafts) {
			this(scene, yaw, pitch, zoomNotches, type, shadows, textures, landmarks, softShadows, lightGlow, lightShafts, null);
		}

		ViewState(String scene, float yaw, float pitch, int zoomNotches, RenderingType type, Boolean shadows, Boolean textures, Boolean landmarks,
				Boolean softShadows, Boolean lightGlow, Boolean lightShafts, Boolean atmosphere) {
			this(scene, yaw, pitch, zoomNotches, type, shadows, textures, landmarks, softShadows, lightGlow, lightShafts, atmosphere, null, null);
		}

		ViewState(String scene, float yaw, float pitch, int zoomNotches, RenderingType type, Boolean shadows, Boolean textures, Boolean landmarks,
				Boolean softShadows, Boolean lightGlow, Boolean lightShafts, Boolean atmosphere, Boolean haze, Boolean fog) {
			this.scene = scene;
			this.yaw = yaw;
			this.pitch = pitch;
			this.zoomNotches = zoomNotches;
			this.type = type;
			this.shadows = shadows;
			this.textures = textures;
			this.landmarks = landmarks;
			this.softShadows = softShadows;
			this.lightGlow = lightGlow;
			this.lightShafts = lightShafts;
			this.atmosphere = atmosphere;
			this.haze = haze;
			this.fog = fog;
		}

		/** A scene seen from its own camera, with its own options */
		static ViewState of(String scene) {
			return new ViewState(scene, 0, 0, 0, null, null, null, null);
		}

		ViewState withCamera(float yaw, float pitch, int zoomNotches) {
			return new ViewState(scene, yaw, pitch, zoomNotches, type, shadows, textures, landmarks, softShadows, lightGlow, lightShafts, atmosphere, haze, fog);
		}

		ViewState withOptions(RenderingType type, Boolean shadows, Boolean textures, Boolean landmarks) {
			return new ViewState(scene, yaw, pitch, zoomNotches, type, shadows, textures, landmarks, softShadows, lightGlow, lightShafts, atmosphere, haze, fog);
		}

		ViewState withSoftShadows(Boolean softShadows) {
			return new ViewState(scene, yaw, pitch, zoomNotches, type, shadows, textures, landmarks, softShadows, lightGlow, lightShafts, atmosphere, haze, fog);
		}

		/** The soft shadows option, if still undefined, takes the given (scene's) value */
		ViewState withSoftShadowsDefault(boolean softShadows) {
			return this.softShadows != null ? this : withSoftShadows(softShadows);
		}

		ViewState withLightGlow(Boolean lightGlow) {
			return new ViewState(scene, yaw, pitch, zoomNotches, type, shadows, textures, landmarks, softShadows, lightGlow, lightShafts, atmosphere, haze, fog);
		}

		/** The light glow option, if still undefined, takes the given (scene's) value */
		ViewState withLightGlowDefault(boolean lightGlow) {
			return this.lightGlow != null ? this : withLightGlow(lightGlow);
		}

		ViewState withLightShafts(Boolean lightShafts) {
			return new ViewState(scene, yaw, pitch, zoomNotches, type, shadows, textures, landmarks, softShadows, lightGlow, lightShafts, atmosphere, haze, fog);
		}

		/** The light shafts option, if still undefined, takes the given (scene's) value */
		ViewState withLightShaftsDefault(boolean lightShafts) {
			return this.lightShafts != null ? this : withLightShafts(lightShafts);
		}

		ViewState withAtmosphere(Boolean atmosphere) {
			return new ViewState(scene, yaw, pitch, zoomNotches, type, shadows, textures, landmarks, softShadows, lightGlow, lightShafts, atmosphere, haze, fog);
		}

		/** The atmosphere option, if still undefined, takes the given (scene's) value */
		ViewState withAtmosphereDefault(boolean atmosphere) {
			return this.atmosphere != null ? this : withAtmosphere(atmosphere);
		}

		ViewState withHaze(Boolean haze) {
			return new ViewState(scene, yaw, pitch, zoomNotches, type, shadows, textures, landmarks, softShadows, lightGlow, lightShafts, atmosphere, haze, fog);
		}

		/** The haze option, if still undefined, takes the given (scene's) value */
		ViewState withHazeDefault(boolean haze) {
			return this.haze != null ? this : withHaze(haze);
		}

		ViewState withFog(Boolean fog) {
			return new ViewState(scene, yaw, pitch, zoomNotches, type, shadows, textures, landmarks, softShadows, lightGlow, lightShafts, atmosphere, haze, fog);
		}

		/** The fog option, if still undefined, takes the given (scene's) value */
		ViewState withFogDefault(boolean fog) {
			return this.fog != null ? this : withFog(fog);
		}

		/** The options still undefined take the given (scene's) values */
		ViewState withDefaults(RenderingType type, boolean shadows, boolean textures, boolean landmarks) {
			return withOptions(this.type != null ? this.type : type, this.shadows != null ? this.shadows : shadows,
					this.textures != null ? this.textures : textures, this.landmarks != null ? this.landmarks : landmarks);
		}
	}

	// ***** The viewer *****

	private static final String TITLE = "Aventura scenes";
	private static final String[] TYPE_LABELS = { "Lines", "Monochrome", "Unlit", "Flat", "Shading" };

	// By scene name. Synchronized: the EDT adds the models opened while the rendering thread reads it.
	private final Map<String, Supplier<DemoScene>> scenes;
	// The scenes opened from a model file, by scene name: what a save needs to know (source file, version)
	private final Map<String, ModelDocument> documents = new ConcurrentHashMap<>();
	private final AtomicReference<ViewState> state;

	// Rendering thread: one daemon thread, and a flag collapsing the requests made while it renders
	private final ExecutorService renderThread = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SceneViewer rendering");
		t.setDaemon(true);
		return t;
	});
	private final AtomicBoolean renderRequested = new AtomicBoolean(false);

	// Owned by the rendering thread
	private String loadedScene = null;
	private DemoScene scene;
	private RenderContext sceneDefaults; // copy of the scene's own options, before any change
	private boolean sceneLightShafts; // whether the scene's own sun has light shafts
	private boolean sceneHaze, sceneFog; // whether the scene's Atmosphere has a haze, fogs (switched on)
	private volatile boolean sceneHasHaze, sceneHasFog; // whether it has one at all (the items are disabled if not)
	private boolean sceneSoftShadows; // whether the scene's own lights filter their shadows (all of them, at least one)
	private Camera camera;
	private Vector4 shownEye; // where the camera of the image shown is: what a save writes
	private RenderEngine engine;
	private StatisticsWindow statistics; // The statistics window of the scene shown, and the scene it is for (rendering thread)
	private DemoScene statisticsOf;
	// Written by the rendering thread, read by the EDT (paint, save, pitch limit)
	private volatile SwingView view;
	private volatile double sceneElevation = 0;

	// Swing components (EDT)
	private JFrame frame;
	private JPanel panel;
	private final Map<String, JRadioButtonMenuItem> sceneItems = new LinkedHashMap<>();
	private JMenu sceneMenu;
	private ButtonGroup sceneGroup;
	private final Map<RenderingType, JRadioButtonMenuItem> typeItems = new LinkedHashMap<>();
	private JCheckBoxMenuItem shadowsItem, softShadowsItem, texturesItem, landmarksItem, lightGlowItem, lightShaftsItem, atmosphereItem, hazeItem, fogItem;
	private int lastX, lastY;

	public SceneViewer(Map<String, Supplier<DemoScene>> scenesByImageName, String firstScene) {
		this.scenes = Collections.synchronizedMap(new LinkedHashMap<>());
		scenesByImageName.forEach((image, scene) -> scenes.put(sceneName(image), scene));
		if (!scenes.containsKey(firstScene)) {
			throw new IllegalArgumentException("Unknown scene: " + firstScene + ", known scenes: " + scenes.keySet());
		}
		this.state = new AtomicReference<>(ViewState.of(firstScene));
	}

	public Map<String, Supplier<DemoScene>> getScenes() {
		return scenes;
	}

	/** Creates and shows the window, then renders the first scene. Must be called on the EDT. */
	public void show() {
		frame = new JFrame(TITLE);
		frame.setIconImages(DemoIcon.images());
		frame.setJMenuBar(createMenus());

		panel = new JPanel() {
			@Override
			protected void paintComponent(Graphics g) {
				super.paintComponent(g);
				SwingView v = view;
				if (v != null && v.getImageView() != null) {
					g.drawImage(v.getImageView(), 0, 0, null);
				}
			}
		};
		panel.setPreferredSize(new Dimension(800, 450));
		MouseAdapter mouse = new MouseAdapter() {
			@Override
			public void mousePressed(MouseEvent e) {
				lastX = e.getX();
				lastY = e.getY();
			}

			@Override
			public void mouseDragged(MouseEvent e) {
				// Displacement since the previous event (not since the click), as in FractalLandscape
				float yaw = -FractalLandscape.dragAngle(e.getX() - lastX, panel.getWidth(), YAW_PER_WIDTH);
				float pitch = FractalLandscape.dragAngle(e.getY() - lastY, panel.getHeight(), PITCH_PER_HEIGHT);
				lastX = e.getX();
				lastY = e.getY();
				double elevation0 = sceneElevation;
				update(s -> s.withCamera(s.yaw + yaw, clampPitch(s.pitch + pitch, elevation0), s.zoomNotches));
			}

			@Override
			public void mouseWheelMoved(MouseWheelEvent e) {
				update(s -> s.withCamera(s.yaw, s.pitch, s.zoomNotches + e.getWheelRotation()));
			}
		};
		panel.addMouseListener(mouse);
		panel.addMouseMotionListener(mouse);
		panel.addMouseWheelListener(mouse);

		frame.getContentPane().add(panel);
		frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
		frame.addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosed(WindowEvent e) {
				renderThread.shutdownNow();
			}
		});
		frame.pack();
		frame.setLocationRelativeTo(null);
		frame.setVisible(true);

		syncMenus();
		requestRender();
	}

	private JMenuBar createMenus() {
		JMenuBar bar = new JMenuBar();

		JMenu fileMenu = new JMenu("File");
		JMenuItem open = new JMenuItem("Open model...");
		open.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_O, KeyEvent.CTRL_DOWN_MASK));
		open.addActionListener(e -> openModel());
		JMenuItem saveModel = new JMenuItem("Save model...");
		saveModel.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_S, KeyEvent.CTRL_DOWN_MASK | KeyEvent.SHIFT_DOWN_MASK));
		saveModel.addActionListener(e -> saveModel());
		fileMenu.add(open);
		fileMenu.add(saveModel);
		bar.add(fileMenu);

		sceneMenu = new JMenu("Scene");
		sceneGroup = new ButtonGroup();
		synchronized (scenes) {
			for (String name : scenes.keySet()) {
				addSceneItem(name);
			}
		}
		bar.add(sceneMenu);

		JMenu renderingMenu = new JMenu("Rendering");
		ButtonGroup typeGroup = new ButtonGroup();
		RenderingType[] types = RenderingType.values();
		for (int i = 0; i < types.length; i++) {
			RenderingType type = types[i];
			JRadioButtonMenuItem item = new JRadioButtonMenuItem(i < TYPE_LABELS.length ? TYPE_LABELS[i] : type.name());
			item.addActionListener(e -> update(s -> s.withOptions(type, s.shadows, s.textures, s.landmarks)));
			typeGroup.add(item);
			renderingMenu.add(item);
			typeItems.put(type, item);
		}
		renderingMenu.addSeparator();
		shadowsItem = new JCheckBoxMenuItem("Shadows");
		shadowsItem.addActionListener(e -> update(s -> s.withOptions(s.type, shadowsItem.isSelected(), s.textures, s.landmarks)));
		softShadowsItem = new JCheckBoxMenuItem("Soft shadows");
		softShadowsItem.addActionListener(e -> update(s -> s.withSoftShadows(softShadowsItem.isSelected())));
		texturesItem = new JCheckBoxMenuItem("Textures");
		texturesItem.addActionListener(e -> update(s -> s.withOptions(s.type, s.shadows, texturesItem.isSelected(), s.landmarks)));
		landmarksItem = new JCheckBoxMenuItem("Landmarks");
		landmarksItem.addActionListener(e -> update(s -> s.withOptions(s.type, s.shadows, s.textures, landmarksItem.isSelected())));
		renderingMenu.add(shadowsItem);
		renderingMenu.add(softShadowsItem);
		renderingMenu.add(texturesItem);
		lightGlowItem = new JCheckBoxMenuItem("Light glow");
		lightGlowItem.addActionListener(e -> update(s -> s.withLightGlow(lightGlowItem.isSelected())));
		renderingMenu.add(landmarksItem);
		renderingMenu.add(lightGlowItem);
		lightShaftsItem = new JCheckBoxMenuItem("Light shafts");
		lightShaftsItem.addActionListener(e -> update(s -> s.withLightShafts(lightShaftsItem.isSelected())));
		renderingMenu.add(lightShaftsItem);
		atmosphereItem = new JCheckBoxMenuItem("Atmosphere");
		atmosphereItem.addActionListener(e -> update(s -> s.withAtmosphere(atmosphereItem.isSelected())));
		renderingMenu.add(atmosphereItem);
		hazeItem = new JCheckBoxMenuItem("Haze");
		hazeItem.addActionListener(e -> update(s -> s.withHaze(hazeItem.isSelected())));
		renderingMenu.add(hazeItem);
		fogItem = new JCheckBoxMenuItem("Fog");
		fogItem.addActionListener(e -> update(s -> s.withFog(fogItem.isSelected())));
		renderingMenu.add(fogItem);
		bar.add(renderingMenu);

		JMenu viewMenu = new JMenu("View");
		JMenuItem reset = new JMenuItem("Reset camera");
		reset.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_R, KeyEvent.CTRL_DOWN_MASK));
		reset.addActionListener(e -> update(s -> s.withCamera(0, 0, 0)));
		JMenuItem save = new JMenuItem("Save image...");
		save.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_S, KeyEvent.CTRL_DOWN_MASK));
		save.addActionListener(e -> saveImage());
		JMenuItem statistics = new JMenuItem("Statistics");
		statistics.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_I, 0));
		statistics.addActionListener(e -> showStatistics());
		viewMenu.add(reset);
		viewMenu.add(save);
		viewMenu.addSeparator();
		viewMenu.add(statistics);
		bar.add(viewMenu);

		return bar;
	}

	/**
	 * Displays the statistics of the scene shown (EDT): its geometry (Elements, triangles, vertices, textures) and the
	 * time of each phase of the last image (StatisticsWindow, as in the other demos). The rendering thread owns the scene
	 * and the engine: it computes the report between two images, the window shows it.
	 */
	private void showStatistics() {
		renderThread.execute(() -> {
			if (scene == null || engine == null) return; // nothing loaded yet
			// One window per scene: asked again for the same scene, it is the same window, updated
			if (statistics == null || statisticsOf != scene) {
				DemoScene shown = scene;
				RenderEngine shownEngine = engine;
				RenderContext context = shown.getRenderContext();
				statisticsOf = shown;
				statistics = new StatisticsWindow(frame, TITLE + " - " + loadedScene, shown.getWorld(), shownEngine)
						.setImageDescription(() -> shown.getPerspective().getPixelWidth() + " x "
								+ shown.getPerspective().getPixelHeight() + " pixels, " + context.getRenderingType()
								+ (context.isShadowing() ? ", shadows" : "") + ", " + shownEngine.getRenderThreads() + " thread(s)");
			}
			StatisticsWindow window = statistics;
			String report = window.report();
			SwingUtilities.invokeLater(() -> window.show(report));
		});
	}

	/** Adds a scene to the Scene menu (EDT) */
	private void addSceneItem(String name) {
		JRadioButtonMenuItem item = new JRadioButtonMenuItem(name);
		// Also for the scene shown: back to its own camera and options
		item.addActionListener(e -> update(s -> ViewState.of(name)));
		sceneGroup.add(item);
		sceneMenu.add(item);
		sceneItems.put(name, item);
	}

	/** Updates the menus from the current state (EDT) */
	private void syncMenus() {
		ViewState s = state.get();
		JRadioButtonMenuItem sceneItem = sceneItems.get(s.scene);
		if (sceneItem != null) sceneItem.setSelected(true);
		if (s.type != null) typeItems.get(s.type).setSelected(true);
		if (s.shadows != null) shadowsItem.setSelected(s.shadows);
		if (s.softShadows != null) softShadowsItem.setSelected(s.softShadows);
		if (s.textures != null) texturesItem.setSelected(s.textures);
		if (s.landmarks != null) landmarksItem.setSelected(s.landmarks);
		if (s.lightGlow != null) lightGlowItem.setSelected(s.lightGlow);
		if (s.lightShafts != null) lightShaftsItem.setSelected(s.lightShafts);
		if (s.atmosphere != null) atmosphereItem.setSelected(s.atmosphere);
		if (s.haze != null) hazeItem.setSelected(s.haze);
		if (s.fog != null) fogItem.setSelected(s.fog);
		hazeItem.setEnabled(sceneHasHaze); // Nothing to switch if the Atmosphere of the scene has no haze, no fog
		fogItem.setEnabled(sceneHasFog);
	}

	/** Changes the state (EDT) and requests a rendering */
	private void update(UnaryOperator<ViewState> change) {
		state.updateAndGet(change);
		requestRender();
	}

	/** Schedules a rendering of the latest state, unless one is already scheduled and not started yet */
	private void requestRender() {
		if (renderRequested.compareAndSet(false, true)) {
			renderThread.execute(() -> {
				renderRequested.set(false); // requests made from now on schedule one more rendering
				renderLatest();
			});
		}
	}

	/** Rendering thread: loads the scene if it changed, applies the latest state and renders */
	private void renderLatest() {
		try {
			String name = state.get().scene;
			if (!name.equals(loadedScene)) {
				load(name);
			}
			// The options not chosen by the user are the scene's own ones
			ViewState s = state.updateAndGet(st -> st.scene.equals(loadedScene)
					? st.withDefaults(sceneDefaults.getRenderingType(), sceneDefaults.isShadowing(), sceneDefaults.isTextureProcessing(), sceneDefaults.isDisplayLandmark())
							.withSoftShadowsDefault(sceneSoftShadows)
							.withLightGlowDefault(sceneDefaults.isLightGlow())
							.withLightShaftsDefault(sceneLightShafts)
							.withAtmosphereDefault(sceneDefaults.isAtmosphere())
							.withHazeDefault(sceneHaze)
							.withFogDefault(sceneFog)
					: st);
			if (!s.scene.equals(loadedScene)) {
				return; // another scene was chosen meanwhile: it has already been requested
			}
			SwingUtilities.invokeLater(this::syncMenus);
			RenderContext options = scene.getRenderContext();
			options.setRenderingType(s.type);
			options.setShadowing(s.shadows);
			options.setTextureProcessing(s.textures);
			options.setDisplayLandmark(s.landmarks);
			options.setLightGlow(s.lightGlow);
			options.setLightShafts(s.lightShafts);
			options.setAtmosphere(s.atmosphere);
			Atmosphere air = scene.getWorld().getAtmosphere();
			if (air != null) {
				air.setHaze(s.haze);
				air.setFog(s.fog);
			}
			applySoftShadows(scene.getLighting(), s.softShadows);
			Vector4 poi = scene.getPoi();
			// The camera of the scene itself until the mouse moves it: exactly its eye (orbitEye() computes it again
			// through angles, which may change its last bits), so that a scene saved and opened again is the same
			Vector4 eye = s.yaw == 0 && s.pitch == 0 && s.zoomNotches == 0 ? scene.getEye()
					: orbitEye(scene.getEye(), poi, s.yaw, s.pitch, zoomFactor(s.zoomNotches));
			camera.updateCamera(eye, poi, Vector4.zAxis());
			shownEye = eye;

			long start = System.currentTimeMillis();
			engine.render(); // the SwingView repaints the panel
			long duration = System.currentTimeMillis() - start;
			SwingUtilities.invokeLater(() -> frame.setTitle(TITLE + " - " + name + " - " + duration + " ms per image"));
		} catch (RuntimeException e) {
			e.printStackTrace();
			SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, e.toString(), "Rendering failed", JOptionPane.ERROR_MESSAGE));
		}
	}

	/** True if the lighting has at least one light casting shadows, and every one of them filters its shadow map (PCF_3X3 or more) */
	static boolean hasSoftShadows(Lighting lighting) {
		List<ShadowingLight> lights = lighting == null ? null : lighting.getShadowingLights();
		if (lights == null || lights.isEmpty()) {
			return false;
		}
		for (ShadowingLight light : lights) {
			if (light.getShadowFilter() == ShadowFilter.HARD) {
				return false;
			}
		}
		return true;
	}

	/** True if at least one directional light of the scene asks for light shafts in its appearance (LightAppearance.setShaftsGain()) */
	static boolean hasLightShafts(Lighting lighting) {
		if (lighting == null) {
			return false;
		}
		for (DirectionalLight light : lighting.getDirectionalLights()) {
			if (light.getAppearance() != null && light.getAppearance().getShaftsGain() > 0f) {
				return true;
			}
		}
		return false;
	}

	/** Sets the shadow filter of every light casting shadows: soft (PCF_3X3) or hard. Does nothing for a null option. */
	static void applySoftShadows(Lighting lighting, Boolean soft) {
		if (soft == null || lighting == null || lighting.getShadowingLights() == null) {
			return;
		}
		for (ShadowingLight light : lighting.getShadowingLights()) {
			light.setShadowFilter(soft ? ShadowFilter.PCF_3X3 : ShadowFilter.HARD);
		}
	}

	/** Rendering thread: creates the scene, its camera, a SwingView of its size and the engine */
	private void load(String name) {
		SwingUtilities.invokeLater(() -> frame.setTitle(TITLE + " - loading " + name + "..."));
		DemoScene newScene = scenes.get(name).get();
		SwingView newView = new SwingView(newScene.getPerspective(), panel);
		scene = newScene;
		camera = newScene.createCamera();
		engine = newScene.createEngine(camera, newView);
		sceneDefaults = new RenderContext(newScene.getRenderContext());
		Atmosphere air = newScene.getWorld().getAtmosphere();
		sceneHaze = air != null && air.isHaze();
		sceneFog = air != null && air.isFog();
		sceneHasHaze = air != null && air.getHaze() != null;
		sceneHasFog = air != null && !air.getFogs().isEmpty();
		sceneSoftShadows = hasSoftShadows(newScene.getLighting());
		sceneLightShafts = hasLightShafts(newScene.getLighting());
		loadedScene = name;
		sceneElevation = elevation(newScene.getEye(), newScene.getPoi());
		view = newView;
		int width = newScene.getPerspective().getPixelWidth(), height = newScene.getPerspective().getPixelHeight();
		SwingUtilities.invokeLater(() -> {
			// The window takes the size of the new scene's image (the layout must be invalidated for pack() to see it)
			panel.setPreferredSize(new Dimension(width, height));
			panel.invalidate();
			frame.pack();
			frame.setLocationRelativeTo(null); // centered again, so that a larger window stays on the screen
		});
	}

	// ***** Model files (the aventura-io module) *****

	/** A file chooser of the model files, in the working directory */
	private static JFileChooser modelChooser() {
		JFileChooser chooser = new JFileChooser(new File("."));
		chooser.setFileFilter(new FileNameExtensionFilter("Models (*.av3d, *.av3d.gz, *.obj)", "av3d", "gz", "obj"));
		return chooser;
	}

	/** Opens a model file (EDT): chosen here, read by the rendering thread, then added to the Scene menu and shown */
	private void openModel() {
		JFileChooser chooser = modelChooser();
		if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) return;
		Path file = chooser.getSelectedFile().toPath();
		frame.setTitle(TITLE + " - opening " + file.getFileName() + "...");
		renderThread.execute(() -> {
			try {
				ModelDocument document = ModelFiles.load(file);
				SwingUtilities.invokeLater(() -> addModel(file, document));
			} catch (IOException e) {
				SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, e.getMessage(), "Open failed",
						JOptionPane.ERROR_MESSAGE));
			}
		});
	}

	/** Adds a model read from a file to the Scene menu, and shows it (EDT) */
	private void addModel(Path file, ModelDocument document) {
		String name = file.getFileName().toString();
		for (int i = 2; scenes.containsKey(name); i++) {
			name = file.getFileName() + " (" + i + ")";
		}
		String sceneName = name;
		documents.put(sceneName, document);
		scenes.put(sceneName, () -> fileScene(document));
		addSceneItem(sceneName);
		update(s -> ViewState.of(sceneName));
		if (!document.getWarnings().isEmpty()) {
			List<String> warnings = document.getWarnings();
			String text = String.join("\n", warnings.subList(0, Math.min(20, warnings.size())))
					+ (warnings.size() > 20 ? "\n... and " + (warnings.size() - 20) + " more" : "");
			JOptionPane.showMessageDialog(frame, text, file.getFileName() + ": read with warnings",
					JOptionPane.WARNING_MESSAGE);
		}
	}

	/** Saves the scene shown as a model file (EDT): chosen here, written by the rendering thread */
	private void saveModel() {
		JFileChooser chooser = modelChooser();
		String shown = state.get().scene;
		chooser.setSelectedFile(new File(shown.endsWith(Av3dFormat.EXTENSION) || shown.endsWith(Av3dFormat.COMPRESSED_EXTENSION)
				? shown : shown + Av3dFormat.EXTENSION));
		if (chooser.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) return;
		File chosen = chooser.getSelectedFile();
		String lower = chosen.getName().toLowerCase();
		Path file = (lower.endsWith(Av3dFormat.EXTENSION) || lower.endsWith(Av3dFormat.COMPRESSED_EXTENSION) ? chosen
				: new File(chosen.getPath() + Av3dFormat.EXTENSION)).toPath();
		// The rendering thread owns the scene: it writes it between two images
		renderThread.execute(() -> saveModel(file));
	}

	/** Rendering thread: writes the scene loaded as it is shown: its World, its lighting, its camera and rendering */
	private void saveModel(Path file) {
		String name = loadedScene;
		ModelDocument document = sceneDocument(documents.get(name), sceneName(name), scene.getWorld(), scene.getLighting(),
				shownEye != null ? shownEye : scene.getEye(), scene.getPoi(), scene.getPerspective(), scene.getRenderContext());
		// The textures computed by the demos (the foliage of TempleRuins...) are written as PNG images next to the model
		SaveOptions options = new SaveOptions().upgradeConfirmation(this::confirmUpgrade).keepBackup(true)
				.writeComputedMaps(true);
		try {
			ModelFiles.save(document, file, options); // over its own file in another version: asks first
			// From now on the scene comes from this file, in the current version of the format
			documents.put(name, document.toBuilder()
					.source(file.toAbsolutePath().normalize(), Av3dFormat.VERSION, null, List.of()).build());
			SwingUtilities.invokeLater(() -> frame.setTitle(TITLE + " - " + name + " - saved to " + file.getFileName()));
		} catch (ModelUpgradeRefusedException e) {
			SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame,
					"Not saved: " + file.getFileName() + " is unchanged.", "Save", JOptionPane.INFORMATION_MESSAGE));
		} catch (IOException | RuntimeException e) {
			SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, e.getMessage(), "Save failed",
					JOptionPane.ERROR_MESSAGE));
		}
	}

	/**
	 * The document a save writes: the World, its lighting, and the scene shown as the default shot (its camera, its lens,
	 * its rendering options). A scene opened from a file keeps what is known of its file (an upgrade asks first) and the
	 * rest of its scene: the shown shot takes the names of the default shot of the file (shot, camera, rendering), and
	 * replaces it; the other shots are kept, the ones that named the camera or the rendering of the default shot now
	 * name the new ones (a name designates a camera or a rendering of the file); the other cameras and renderings are
	 * kept.
	 *
	 * @param read      the document the scene was opened from, or null (a scene of the demos)
	 * @param name      the name of the scene, the name of its shot when it does not come from a file
	 * @param world     the World
	 * @param lighting  its lighting, as it is lit now
	 * @param eye       where the camera is
	 * @param poi       the point it looks at (Z is up)
	 * @param perspective the perspective of the image shown: its lens is saved, not its pixels
	 * @param rendering the rendering options shown
	 * @return the document to save
	 */
	static ModelDocument sceneDocument(ModelDocument read, String name, World world, Lighting lighting, Vector4 eye,
			Vector4 poi, PerspectiveContext perspective, RenderContext rendering) {
		Shot old = read == null ? null : read.getDefaultShot();
		String shotName = old != null ? old.name() : name;
		String cameraName = old != null ? old.camera().getName() : "camera";
		String renderingName = old != null ? old.rendering().getName() : "rendering";
		SceneCamera shownCamera = SceneCamera.zUp(cameraName, eye, poi, Lens.of(perspective.getPerspective()));
		Rendering shownRendering = new Rendering(renderingName, rendering);
		ModelDocument.Builder document = ModelDocument.builder(world).lighting(lighting)
				.defaultShot(new Shot(shotName, shownCamera, shownRendering));
		if (read != null) {
			for (SceneCamera c : read.getCameras()) {
				if (!c.getName().equals(cameraName)) document.camera(c);
			}
			for (Rendering r : read.getRenderings()) {
				if (!r.getName().equals(renderingName)) document.rendering(r);
			}
			for (Shot s : read.getShots()) {
				if (s.name().equals(shotName)) continue;
				document.shot(new Shot(s.name(), s.camera().getName().equals(cameraName) ? shownCamera : s.camera(),
						s.rendering().getName().equals(renderingName) ? shownRendering : s.rendering()));
			}
			if (read.isRead()) {
				document.source(read.getSourceFile(), read.getSourceVersion(), read.getGenerator(), read.getWarnings());
			}
		}
		return document.build();
	}

	/**
	 * The UpgradeConfirmation of the saves: asked on the rendering thread, which writes the file, so the dialog is shown
	 * on the EDT and the rendering thread waits for the answer.
	 */
	private boolean confirmUpgrade(Path file, FormatVersion fileVersion, FormatVersion currentVersion) {
		String message = fileVersion.isOlderThan(currentVersion)
				? file.getFileName() + " is in format " + fileVersion + ". Saving will convert it to " + currentVersion
						+ ", and older programs may no longer read it.\nA copy of the old file is kept (.bak). Convert?"
				: file.getFileName() + " is in format " + fileVersion + ", more recent than this program ("
						+ currentVersion + "). Saving will drop what this program does not know.\n"
						+ "A copy of the old file is kept (.bak). Save anyway?";
		int[] answer = { JOptionPane.NO_OPTION };
		try {
			SwingUtilities.invokeAndWait(() -> answer[0] = JOptionPane.showConfirmDialog(frame, message,
					"Rewrite in format " + currentVersion, JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE));
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return false;
		} catch (InvocationTargetException e) {
			return false;
		}
		return answer[0] == JOptionPane.YES_OPTION;
	}

	/** The width of the image of a scene opened from a model file, in pixels: the file has a lens, not pixels */
	static final int FILE_IMAGE_WIDTH = 800;

	/**
	 * The scene of a model file: its World and its lighting, seen from its default shot (or its first shot, if none is
	 * the default), FILE_IMAGE_WIDTH pixels wide; a file without shot is seen from a camera that sees it whole (see
	 * fileScene(World, Lighting)), a file without lighting gets a default one. The viewer turns its camera around the
	 * point it looks at with Z up: the up vector of the camera of the file is not used.
	 *
	 * @param document the document read
	 * @return the scene
	 */
	static DemoScene fileScene(ModelDocument document) {
		Shot shot = document.getDefaultShot();
		if (shot == null && !document.getShots().isEmpty()) shot = document.getShots().get(0);
		if (shot == null) return fileScene(document.getWorld(), document.getLighting());
		Lighting lighting = document.getLighting() != null ? document.getLighting() : fileLighting();
		return new DemoScene(document.getWorld(), lighting, shot.camera().getEye(), shot.camera().getPoi(),
				shot.rendering().getContext(), shot.camera().getLens().toPerspectiveContext(FILE_IMAGE_WIDTH));
	}

	/**
	 * A scene for a World read from a model file, with a default lighting: see fileScene(World, Lighting).
	 *
	 * @param world a World, not built (the geometry of a World read from a file is ready as it is)
	 * @return the scene, 800 x 450 pixels
	 */
	static DemoScene fileScene(World world) {
		return fileScene(world, null);
	}

	/**
	 * A scene for a World read from a model file without shot: the lighting of the file, or a default lighting
	 * (fileLighting()) if it has none (format 1.0), the shading rendering with shadows, and a camera that sees the whole
	 * World, at a distance in proportion to its size, looking at its center from the front left, above.
	 *
	 * @param world    a World, not built (the geometry of a World read from a file is ready as it is)
	 * @param lighting the lighting read from the file, or null
	 * @return the scene, 800 x 450 pixels
	 */
	static DemoScene fileScene(World world, Lighting lighting) {
		float[] box = boundingBox(world);
		float cx = (box[0] + box[3]) / 2, cy = (box[1] + box[4]) / 2, cz = (box[2] + box[5]) / 2;
		float dx = box[3] - box[0], dy = box[4] - box[1], dz = box[5] - box[2];
		float radius = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) / 2;
		if (!(radius > 0)) radius = 1; // an empty World, or a single point
		// The view plane is 0.8 x 0.45 at a distance of 1 (12.7 degrees above and below the axis): at 5 radiuses, the
		// sphere around the World fits in the height
		float distance = 5 * radius;
		Vector3 direction = new Vector3(-0.6f, -1f, 0.6f).normalize();
		Vector4 poi = new Vector4(cx, cy, cz, 1);
		Vector4 eye = new Vector4(cx + direction.getX() * distance, cy + direction.getY() * distance,
				cz + direction.getZ() * distance, 1);
		// The near plane in proportion to the size of the World, not to the distance of the camera: the camera can come
		// close to a wall (mouse wheel) before the wall goes behind the near plane (a twentieth of the radius: 0.75 for
		// the street of UrbanScape, whose own scene puts it at 1). The view plane is in proportion to the near distance,
		// so that the field of view is the same at any scale. The far plane leaves room to move the camera back
		// (4 times the distance), without stretching the depths too much (the precision of the Z-buffer).
		float near = radius / 20;
		PerspectiveContext perspective = new PerspectiveContext(800, 0.8f * near, 0.45f * near, near, 4 * distance,
				PerspectiveType.FRUSTUM);
		// The atmosphere of the World is drawn only when the rendering allows it: on when the model has one
		RenderContext rendering = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE_SHADOWS)
				.setAtmosphere(world.getAtmosphere() != null);
		return new DemoScene(world, lighting != null ? lighting : fileLighting(), eye, poi, rendering, perspective);
	}

	/**
	 * The lighting of a model opened from a file that holds no light (format 1.0, or saved without lighting): the sun of UrbanScape, at
	 * mid-height (45 degrees) from the front left, with an ambient light. Its shadow map is 2000 pixels wide and filtered
	 * (PCF 3 x 3), as in UrbanScape: with the default map of the engine (1000 pixels, hard), the map covers the whole
	 * World with texels twice as large, and the edges of the shadows show steps (the cornices of the buildings).
	 */
	static Lighting fileLighting() {
		return new Lighting(UrbanScape.createSun(UrbanScape.SUN_HEADING, UrbanScape.SUN_ELEVATION, 0.75f),
				new AmbientLight(0.3f), true);
	}

	/**
	 * @return the box around every vertex of the World, in World coordinates: min x, y, z, then max x, y, z (NaN if the
	 *         World has no vertex)
	 */
	static float[] boundingBox(World world) {
		float[] box = { Float.NaN, Float.NaN, Float.NaN, Float.NaN, Float.NaN, Float.NaN };
		for (Element e : world.getElements()) {
			boundingBox(e, Matrix4.identity(), box);
		}
		return box;
	}

	private static void boundingBox(Element e, Matrix4 parent, float[] box) {
		// The matrix from this Element to the World: the one of its parent, times its own (parent first)
		Matrix4 matrix = parent.times(e.getLocalTransformation());
		for (Vertex v : e.getVertices()) {
			Vector4 p = matrix.times(v.getPos());
			float[] c = { p.getX(), p.getY(), p.getZ() };
			for (int i = 0; i < 3; i++) {
				if (!(box[i] <= c[i])) box[i] = c[i]; // also replaces NaN, the box of nothing
				if (!(box[i + 3] >= c[i])) box[i + 3] = c[i];
			}
		}
		if (e.getSubElements() != null) {
			for (Element child : e.getSubElements()) boundingBox(child, matrix, box);
		}
	}

	/** Saves the image shown (EDT) */
	private void saveImage() {
		SwingView v = view;
		BufferedImage image = v != null ? v.getImageView() : null;
		if (image == null) return;
		JFileChooser chooser = new JFileChooser(new File("."));
		chooser.setSelectedFile(new File(state.get().scene + ".png"));
		if (chooser.showSaveDialog(frame) == JFileChooser.APPROVE_OPTION) {
			try {
				DocumentationImages.save(image, chooser.getSelectedFile());
			} catch (Exception e) {
				JOptionPane.showMessageDialog(frame, e.toString(), "Save failed", JOptionPane.ERROR_MESSAGE);
			}
		}
	}

	/**
	 * @param args [scene]: the name of the first scene shown (default: the first one)
	 */
	public static void main(String[] args) {
		if (GraphicsEnvironment.isHeadless()) {
			System.err.println("SceneViewer needs a display (run it without -Djava.awt.headless=true).");
			return;
		}
		Map<String, Supplier<DemoScene>> scenes = DocumentationImages.scenes();
		String first = args.length > 0 ? args[0] : sceneName(scenes.keySet().iterator().next());
		SceneViewer viewer = new SceneViewer(scenes, first);
		SwingUtilities.invokeLater(viewer::show);
	}
}
