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
package com.aventura.test;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.WindowConstants;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.context.RenderContext.RenderingType;
import com.aventura.engine.RenderEngine;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.AmbientLight;
import com.aventura.model.light.DirectionalLight;
import com.aventura.model.light.Lighting;
import com.aventura.model.light.ShadowFilter;
import com.aventura.model.material.Reflectivity;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.Element;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Box;
import com.aventura.model.world.shape.Sphere;
import com.aventura.model.world.shape.Torus;
import com.aventura.model.world.shape.Trellis;
import com.aventura.view.GUIView;
import com.aventura.view.SwingView;

/**
 * Visual test of the materials for metal and of the studio of December 2026: the reflection of the environment
 * (Element.setReflectionMap()) and its Fresnel term, the specular map (Element.setSpecularMap()), the background
 * gradient (World.setBackgroundGradient()), a light that casts no shadow (ShadowingLight.setCastShadows()) and the
 * sharp edges over the shading (RenderContext.setEdgeAngle()).
 *
 * The scene: on a floor of tiles, five balls in a row, from left to right, all of the same gray, lit the same:
 * <ol>
 * <li>a plastic: no reflection, a white highlight; the reference;</li>
 * <li>the same plastic, varnished: it reflects 4 % of the studio face on (Reflectivity.VARNISH, the F0 of a varnish,
 *     a lacquer, a glass), hardly seen, but up to all of it at grazing angles, through the Fresnel term: its outline
 *     becomes a mirror. Metals reflect much face on, and the Fresnel term changes them little: this ball shows it;</li>
 * <li>a polished steel: it reflects the studio, sharp (Reflectivity.STEEL, 56 %);</li>
 * <li>a rough steel: the same, blurred (level 3 of the mipmaps of the environment);</li>
 * <li>a gold: tinted reflections (Reflectivity.GOLD, and Reflectivity.GOLD_TINT as specular color);</li>
 * </ol>
 * and a box of brushed aluminium beside them, a gold ring. The values of the materials are the named ones of
 * Reflectivity. The floor has a specular map: one tile in two is varnished
 * (shiny), the others matte. The studio: a key light with shadows, a rim light from behind without shadows, a gradient
 * from a dark zenith to a light horizon. The camera turns around the scene; at each turn, the next state:
 * <ol>
 * <li>everything;</li>
 * <li>without the Fresnel term: the outline of the varnished ball is as dull as its middle, and as the plastic; the
 *     outlines of the metal balls darken a little;</li>
 * <li>without the reflections: the balls are all plastics, only their highlights differ;</li>
 * <li>with the sharp edges over the shading, in black;</li>
 * <li>in hidden lines (MONOCHROME) with the sharp edges only: the outlines of the balls, no facets.</li>
 * </ol>
 * The state is printed in the console when it changes.
 *
 * <p><b>The environment map itself</b>, what the metals reflect, is shown by the key Enter, at any time, and at the end
 * of the animation: the whole panorama unrolled (equirectangular, see studio()), the azimuths of the axes along its
 * width, the zenith at the top, the horizon in the middle, the nadir at the bottom. Enter again goes back to the scene.
 *
 * What to check by eye:
 * - the polished ball shows the studio in mirror: the light soft boxes, the horizon, the dark floor below; it turns
 *   with the camera (the reflection depends on the eye), not with the ball;
 * - the rough ball shows the same, blurred; the gold one in yellow;
 * - with the Fresnel term, the outline of the varnished ball reflects the studio (the horizon, the soft boxes), its
 *   middle hardly; without, it looks like the plastic; the outlines of the metal balls change a little only;
 * - the varnished tiles of the floor shine, the matte ones do not;
 * - the rim light draws the edges of the balls from behind, but casts no shadow: one shadow per object only;
 * - the background is a gradient, lighter at the horizon, which moves with the camera like a sky;
 * - the edges: those of the box and of the tiles, the outlines of the balls and of the ring, and not their facets nor
 *   the diagonals of the faces; hidden behind the objects in front of them.
 *
 * Run with: mvn test-compile exec:java -Dexec.mainClass=com.aventura.test.TestMetalsAndEdges
 */
public class TestMetalsAndEdges {

	/** Images per turn of the camera, and the number of states */
	public static final int NB_IMAGES = 180;
	public static final int NB_STATES = 5;

	private static final Color STEEL = new Color(90, 94, 100);

	private SwingView view;
	private JPanel panel;
	/** The environment map as an image, and whether it is shown in place of the scene (key Enter) */
	private BufferedImage environment;
	private volatile boolean showEnvironment = false;

	public GUIView createView(PerspectiveContext context) {
		JFrame frame = new JFrame("Test Metals and Edges   (Enter: the environment map)");
		frame.setSize(1000, 600);
		view = new SwingView(context, frame);
		panel = new JPanel() {
			public void paintComponent(Graphics graph) {
				if (showEnvironment && environment != null) {
					drawEnvironment((Graphics2D) graph, getWidth(), getHeight());
				} else {
					graph.drawImage(view.getImageView(), 0, 0, null);
				}
			}
		};
		panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "environment");
		panel.getActionMap().put("environment", new AbstractAction() {
			public void actionPerformed(ActionEvent e) {
				showEnvironment(!showEnvironment);
			}
		});
		frame.getContentPane().add(panel);
		frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
		Dimension dim = Toolkit.getDefaultToolkit().getScreenSize();
		frame.setLocation(dim.width / 2 - frame.getWidth() / 2, dim.height / 2 - frame.getHeight() / 2);
		frame.setVisible(true);
		return view;
	}

	/**
	 * The environment of the studio, computed: an equirectangular image (u around Z, v from the zenith to the nadir) of
	 * a dark room with a light horizon, three soft boxes and a light strip. What the metals reflect.
	 */
	public static final int STUDIO_WIDTH = 512, STUDIO_HEIGHT = 256;

	public static Texture studio() {
		int width = STUDIO_WIDTH, height = STUDIO_HEIGHT;
		Texture texture = new Texture(width, height);
		double[][] boxes = { { -2.2, 0.6, 0.5, 0.25 }, { 0.9, 0.35, 0.35, 0.3 }, { 2.6, 0.9, 0.9, 0.08 } }; // longitude, latitude, half sizes
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				double latitude = Math.PI / 2 - Math.PI * (y + 0.5) / height, longitude = 2 * Math.PI * (x + 0.5) / width - Math.PI;
				float value = latitude > 0 ? 0.55f - 0.35f * (float) Math.sin(latitude) : 0.2f + 0.25f * (float) Math.cos(latitude);
				for (double[] box : boxes) {
					double dl = Math.abs(Math.IEEEremainder(longitude - box[0], 2 * Math.PI)), da = Math.abs(latitude - box[1]);
					if (dl < box[2] && da < box[3]) value = Math.max(value, 1f - 0.15f * (float) (dl / box[2]));
				}
				int c = Math.min(255, Math.round(value * 255));
				texture.setColor(x, y, new Color(c, c, Math.min(255, c + 6)));
			}
		}
		texture.setWrapMode(Texture.WrapMode.REPEAT);
		return texture;
	}

	/** Shows the environment map in place of the scene, or the scene again. */
	public void showEnvironment(boolean show) {
		showEnvironment = show;
		panel.repaint();
	}

	/** Keeps the environment map as an image, to show it (see drawEnvironment()). */
	public void setEnvironment(Texture texture, int width, int height) {
		environment = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				environment.setRGB(x, y, texture.getColor(x, y).getRGB());
			}
		}
	}

	/**
	 * Draws the environment map unrolled, as wide as the panel (it is twice as wide as high: 360 by 180 degrees), and
	 * over it what tells how to read it: the azimuths of the axes (u = 0.5 + atan2(y, x) / 2 pi: +X in the middle, +Y a
	 * quarter to the right, -X at both edges), the horizon, the zenith and the nadir. A direction of reflection R reads
	 * the map at the azimuth and the elevation of R.
	 */
	void drawEnvironment(Graphics2D g, int width, int height) {
		g.setColor(Color.BLACK);
		g.fillRect(0, 0, width, height);
		int w = Math.min(width - 80, 2 * (height - 70)), h = w / 2;
		int x0 = (width - w) / 2, y0 = 25;
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(environment, x0, y0, w, h, null);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));

		// The horizon, dashed
		g.setColor(new Color(255, 200, 0));
		g.setStroke(new BasicStroke(1, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] { 6, 6 }, 0));
		g.drawLine(x0, y0 + h / 2, x0 + w, y0 + h / 2);
		g.setStroke(new BasicStroke(1));

		// The azimuths of the axes, below the map
		String[] axes = { "-X (180\u00b0)", "-Y (-90\u00b0)", "+X (0\u00b0)", "+Y (90\u00b0)", "-X (180\u00b0)" };
		for (int i = 0; i <= 4; i++) {
			int x = x0 + i * w / 4;
			g.drawLine(x, y0 + h, x, y0 + h + 6);
			String label = axes[i];
			int lw = g.getFontMetrics().stringWidth(label);
			g.drawString(label, Math.max(x0, Math.min(x0 + w - lw, x - lw / 2)), y0 + h + 20);
		}

		// The elevations, on the left
		String[] elevations = { "zenith (+90\u00b0)", "horizon (0\u00b0)", "nadir (-90\u00b0)" };
		for (int i = 0; i <= 2; i++) {
			int y = y0 + i * h / 2;
			g.drawLine(x0 - 6, y, x0, y);
			g.drawString(elevations[i], x0 + 6, i == 0 ? y + 14 : i == 2 ? y - 6 : y - 6);
		}

		g.setColor(Color.WHITE);
		g.drawString("The environment map (equirectangular, 512 x 256): what the metals reflect. Enter: back to the scene.", x0, y0 + h + 42);
	}

	/** One tile in two white (varnished, shiny), the others black (matte): the specular map of the floor, 6 x 6 tiles. */
	public static Texture checker() {
		int size = 96, tile = 16;
		Texture texture = new Texture(size, size);
		for (int x = 0; x < size; x++) for (int y = 0; y < size; y++) texture.setColor(x, y, (x / tile + y / tile) % 2 == 0 ? Color.WHITE : Color.BLACK);
		return texture;
	}

	/** A plain light texture with thin joints between the tiles: the color of the floor, the same everywhere. */
	public static Texture tiles() {
		int size = 96, tile = 16;
		Texture texture = new Texture(size, size);
		for (int x = 0; x < size; x++) for (int y = 0; y < size; y++) texture.setColor(x, y, x % tile == 0 || y % tile == 0 ? Color.GRAY : Color.WHITE);
		return texture;
	}

	static Sphere ball(float x, Color specular, Texture environment, float reflectivity, float blur) {
		Sphere ball = new Sphere(0.6f, 32);
		ball.setColor(STEEL);
		ball.setSpecularColor(specular);
		ball.setSpecularExp(40);
		if (environment != null) ball.setReflectionMap(environment, reflectivity, blur);
		ball.setTransformation(new Translation(new Vector3(x, 0, 0.6f)));
		return ball;
	}

	/**
	 * The scene (see the class comment): the floor of tiles, the five balls, the box and the ring, before the background
	 * gradient. The metals reflect the given environment map. Also rendered for the README by DocumentationImages
	 * (metals.jpg).
	 */
	public static World createWorld(Texture studio) {
		World world = new World();
		world.setBackgroundColor(new Color(120, 124, 132));
		world.setBackgroundGradient(new Color(40, 44, 52), new Color(150, 154, 162), new Color(60, 62, 66));

		Trellis floor = new Trellis(12, 12, 6, 6, tiles());
		floor.setColor(new Color(120, 110, 100));
		floor.setSpecularColor(Color.WHITE);
		floor.setSpecularExp(20);
		floor.setSpecularMap(checker());
		world.addElement(floor);

		world.addElement(ball(-2.8f, Color.WHITE, null, 0, 0));
		world.addElement(ball(-1.4f, Reflectivity.DIELECTRIC_TINT, studio, Reflectivity.VARNISH, 0.5f));
		world.addElement(ball(0, Reflectivity.STEEL_TINT, studio, Reflectivity.STEEL, 0));
		world.addElement(ball(1.4f, Reflectivity.STEEL_TINT, studio, Reflectivity.STEEL, 3));
		world.addElement(ball(2.8f, Reflectivity.GOLD_TINT, studio, Reflectivity.GOLD, 0));

		Box box = new Box(1.2f, 1.2f, 0.8f);
		box.setColor(STEEL);
		box.setSpecularColor(Reflectivity.ALUMINIUM_TINT);
		box.setSpecularExp(20);
		box.setReflectionMap(studio, Reflectivity.ALUMINIUM * 0.5f, 2); // Brushed: half the reflection, blurred
		box.setTransformation(new Translation(new Vector3(-0.6f, 2f, 0.4f)));
		world.addElement(box);

		Torus ring = new Torus(0.5f, 0.15f, 24, 12);
		ring.setColor(new Color(100, 80, 40));
		ring.setSpecularColor(Reflectivity.GOLD_TINT);
		ring.setSpecularExp(60);
		ring.setReflectionMap(studio, Reflectivity.GOLD);
		ring.setTransformation(new Translation(new Vector3(1.2f, 2f, 0.15f)));
		world.addElement(ring);
		world.build();
		return world;
	}

	/** The studio light: a key light with soft shadows, a rim light from behind without, an ambient light. */
	public static Lighting createLighting() {
		DirectionalLight key = new DirectionalLight(new Vector3(0.5f, 0.7f, -0.8f), 0.8f);
		key.setShadowFilter(ShadowFilter.PCF_3X3);
		key.setStaticShadowCasters(true);
		DirectionalLight rim = new DirectionalLight(new Vector3(-0.6f, -0.8f, -0.4f), 0.4f);
		rim.setCastShadows(false); // It lights from behind, it casts no shadow
		Lighting lighting = new Lighting(key, new AmbientLight(0.25f), true);
		lighting.addDirectionalLight(rim);
		return lighting;

	}

	/** Smooth shading, shadows, textures with mipmapping; the reflections and their Fresnel term are on by default. */
	public static RenderContext createRenderContext() {
		RenderContext rContext = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE);
		rContext.setShadowing(true);
		rContext.setTextureProcessing(true);
		rContext.setMipmapping(true);
		return rContext;
	}

	public static void main(String[] args) {
		System.out.println("********* STARTING APPLICATION *********");
		TestMetalsAndEdges test = new TestMetalsAndEdges();

		Texture studio = studio();
		World world = createWorld(studio);
		Lighting lighting = createLighting();

		PerspectiveContext pContext = new PerspectiveContext(1.6f, 0.9f, 1.4f, 100, PerspectiveType.FRUSTUM, 600);
		GUIView guiView = test.createView(pContext);
		test.setEnvironment(studio, STUDIO_WIDTH, STUDIO_HEIGHT);
		System.out.println("Enter, in the window: shows the environment map, or the scene again");
		RenderContext rContext = createRenderContext();
		Camera camera = new Camera(new Vector4(0, -7, 3, 1), new Vector4(0, 0.5f, 0.5f, 1), Vector4.zAxis());
		RenderEngine renderer = new RenderEngine(world, lighting, camera, rContext, pContext);
		renderer.setView(guiView);

		int state = -1;
		for (int i = 0; i <= NB_STATES * NB_IMAGES; i++) {
			int s = Math.min(NB_STATES - 1, i / NB_IMAGES);
			if (s != state) {
				state = s;
				setState(rContext, state);
			}
			double angle = -Math.PI / 2 + 2 * Math.PI * i / NB_IMAGES;
			camera.updateCamera(new Vector4(7 * (float) Math.cos(angle), 7 * (float) Math.sin(angle), 3, 1), new Vector4(0, 0.5f, 0.5f, 1), Vector4.zAxis());
			renderer.render();
		}
		test.showEnvironment(true); // At the end, the environment map; Enter shows the last image of the scene
		System.out.println("********* ENDING APPLICATION: the environment map (Enter: the scene) *********");
	}

	/** Sets the RenderContext for a state of the test (see the class comment), and prints it. */
	static void setState(RenderContext context, int state) {
		context.setFresnel(state != 1);
		context.setReflections(state != 2);
		context.setRenderingType(state == 4 ? RenderingType.MONOCHROME : RenderingType.INTERPOLATE);
		context.setRenderingLines(state == 3);
		context.setEdgeAngle(state >= 3 ? 25 : 0);
		context.setEdgeColor(state == 3 ? new Color(20, 20, 24) : null);
		String[] names = { "everything", "without the Fresnel term", "without the reflections", "sharp edges over the shading",
				"hidden lines, sharp edges only" };
		System.out.println("********* State: " + names[state]);
	}
}
