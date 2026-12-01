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

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Toolkit;

import javax.swing.JFrame;
import javax.swing.JPanel;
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
 * The scene: on a floor of tiles, four balls in a row, from left to right, all of the same gray, lit the same:
 * <ol>
 * <li>a plastic: no reflection, a white highlight;</li>
 * <li>a polished steel: it reflects the studio, sharp (reflectivity 0.6);</li>
 * <li>a rough steel: the same, blurred (level 3 of the mipmaps of the environment);</li>
 * <li>a gold: tinted reflections (its specular color is yellow);</li>
 * </ol>
 * and a box of brushed metal beside them, a gold ring. The floor has a specular map: one tile in two is varnished
 * (shiny), the others matte. The studio: a key light with shadows, a rim light from behind without shadows, a gradient
 * from a dark zenith to a light horizon. The camera turns around the scene; at each turn, the next state:
 * <ol>
 * <li>everything;</li>
 * <li>without the Fresnel term: the edges of the balls no longer brighten;</li>
 * <li>without the reflections: the balls are all plastics, only their highlights differ;</li>
 * <li>with the sharp edges over the shading, in black;</li>
 * <li>in hidden lines (MONOCHROME) with the sharp edges only: the outlines of the balls, no facets.</li>
 * </ol>
 * The state is printed in the console when it changes.
 *
 * What to check by eye:
 * - the polished ball shows the studio in mirror: the light soft boxes, the horizon, the dark floor below; it turns
 *   with the camera (the reflection depends on the eye), not with the ball;
 * - the rough ball shows the same, blurred; the gold one in yellow;
 * - with the Fresnel term, the outline of each metal ball is brighter than its middle; without, it is even;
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

	public GUIView createView(PerspectiveContext context) {
		JFrame frame = new JFrame("Test Metals and Edges");
		frame.setSize(1000, 600);
		view = new SwingView(context, frame);
		JPanel panel = new JPanel() {
			public void paintComponent(Graphics graph) {
				graph.drawImage(view.getImageView(), 0, 0, null);
			}
		};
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
	public static Texture studio() {
		int width = 512, height = 256;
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

	public static void main(String[] args) {
		System.out.println("********* STARTING APPLICATION *********");
		TestMetalsAndEdges test = new TestMetalsAndEdges();

		Texture studio = studio();
		World world = new World();
		world.setBackgroundColor(new Color(120, 124, 132));
		world.setBackgroundGradient(new Color(40, 44, 52), new Color(150, 154, 162), new Color(60, 62, 66));

		Trellis floor = new Trellis(12, 12, 6, 6, tiles());
		floor.setColor(new Color(120, 110, 100));
		floor.setSpecularColor(Color.WHITE);
		floor.setSpecularExp(20);
		floor.setSpecularMap(checker());
		world.addElement(floor);

		world.addElement(ball(-2.1f, Color.WHITE, null, 0, 0));
		world.addElement(ball(-0.7f, new Color(235, 238, 242), studio, 0.6f, 0));
		world.addElement(ball(0.7f, new Color(235, 238, 242), studio, 0.6f, 3));
		world.addElement(ball(2.1f, new Color(255, 205, 90), studio, 0.7f, 0));

		Box box = new Box(1.2f, 1.2f, 0.8f);
		box.setColor(STEEL);
		box.setSpecularColor(new Color(220, 220, 225));
		box.setSpecularExp(20);
		box.setReflectionMap(studio, 0.4f, 2);
		box.setTransformation(new Translation(new Vector3(-0.6f, 2f, 0.4f)));
		world.addElement(box);

		Torus ring = new Torus(0.5f, 0.15f, 24, 12);
		ring.setColor(new Color(100, 80, 40));
		ring.setSpecularColor(new Color(255, 205, 90));
		ring.setSpecularExp(60);
		ring.setReflectionMap(studio, 0.7f);
		ring.setTransformation(new Translation(new Vector3(1.2f, 2f, 0.15f)));
		world.addElement(ring);
		world.build();

		DirectionalLight key = new DirectionalLight(new Vector3(0.5f, 0.7f, -0.8f), 0.8f);
		key.setShadowFilter(ShadowFilter.PCF_3X3);
		key.setStaticShadowCasters(true);
		DirectionalLight rim = new DirectionalLight(new Vector3(-0.6f, -0.8f, -0.4f), 0.4f);
		rim.setCastShadows(false); // It lights from behind, it casts no shadow
		Lighting lighting = new Lighting(key, new AmbientLight(0.25f), true);
		lighting.addDirectionalLight(rim);

		PerspectiveContext pContext = new PerspectiveContext(1.6f, 0.9f, 1.4f, 100, PerspectiveType.FRUSTUM, 600);
		GUIView guiView = test.createView(pContext);
		RenderContext rContext = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE);
		rContext.setShadowing(true);
		rContext.setTextureProcessing(true);
		rContext.setMipmapping(true);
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
		System.out.println("********* ENDING APPLICATION *********");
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
