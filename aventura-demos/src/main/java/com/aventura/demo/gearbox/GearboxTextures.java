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
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import com.aventura.demo.Noise;
import com.aventura.model.texture.Texture;

/**
 * The textures of the gearbox, all <b>computed</b>, at the size of what they show, like those of
 * StarshipInterior: the worn paint of the casing, its machined faces, the turned steel of the shafts, the brass cage of
 * the bearings and the markings of their rings, the name plate, the floor of the workshop.
 *
 * <p>Unlike the textures of StarshipInterior, which are gray and take the color of their Element, the paint carries
 * its own colors: a chip shows three layers (the blue paint, the red oxide primer under it, the bare cast iron, rusty at
 * the bottom of the chip), which a single color could not tint. The Elements that wear it are white.
 *
 * <p>Two of them are not seen as colors. The specular map of the paint ({@link #paintSpecular}) tells where the casing
 * shines: little on the paint, much on the bare metal of the chips and the scratches, and on the oil. The studio
 * ({@link #studio}) is what the polished metal reflects: the backdrop, the floor and the soft boxes of the lights, as a
 * panorama all around the gearbox.
 *
 * <p>All the textures repeat without a seam (REPEAT mode): their noises are periodic over the texture (read on a
 * torus, see {@link #periodicNoise}).
 *
 * @since Nov 2026
 */
public class GearboxTextures {

	/** Size of the tile covered by the paint and the machined faces, in meters, and the size of their textures. */
	public static final float PAINT_TILE = 0.5f;
	static final int PAINT_SIZE = 512;   // 1 mm per pixel
	public static final float MACHINED_TILE = 0.25f;
	static final int MACHINED_SIZE = 256;
	public static final float STEEL_TILE = 0.08f;
	static final int STEEL_SIZE = 128;
	/** The cage of a bearing: one window, repeated around the bearing. */
	static final int CAGE_SIZE = 64;
	/** The marking of the rings of the bearings: a strip, laid twice around a ring. */
	static final int RING_MARKING_WIDTH = 768, RING_MARKING_HEIGHT = 40;
	public static final float FLOOR_TILE = 4f;
	static final int NAME_PLATE_WIDTH = 512, NAME_PLATE_HEIGHT = 256;
	static final int FLOOR_SIZE = 512;
	/** The panorama of the studio: equirectangular, 360 by 180 degrees, about 0.7 degree per pixel. */
	static final int STUDIO_WIDTH = 512, STUDIO_HEIGHT = 256;

	/** An industrial blue, close to RAL 5010 "gentian blue", a little faded. */
	public static final Color PAINT_BLUE = new Color(28, 84, 128);
	static final Color PRIMER = new Color(142, 58, 42);         // Red oxide primer
	static final Color CAST_IRON = new Color(104, 104, 100);
	static final Color RUST = new Color(122, 66, 36);
	static final Color OIL = new Color(26, 22, 16);
	static final Color BRASS = new Color(196, 152, 72);

	/**
	 * How much each layer of the paint shines, in the specular map (1: the full specular color of the casing, see
	 * Casing.PAINTED_SPECULAR): the paint little, the primer a little more, the bare cast iron of the chips and the
	 * scratches fully, the rust hardly, the oil much (it is wet).
	 */
	static final float PAINT_SHINE = 0.36f, PRIMER_SHINE = 0.45f, IRON_SHINE = 1f, RUST_SHINE = 0.2f, OIL_SHINE = 0.75f;

	static final int SEED = 23;

	/** The paint of the casing: blue, chipped, scratched, stained by oil. */
	public final Texture paint;
	/** Where the paint shines: its specular map, computed with it, pixel for pixel. */
	public final Texture paintSpecular;
	/** The machined faces of the casing: the joint plane, the faces of the bosses. */
	public final Texture machined;
	/** The turned steel of the shafts: fine circular marks of the lathe. */
	public final Texture turnedSteel;
	/** The face of the cage of a bearing, between its rings: brass bars and the windows of the rollers. */
	public final Texture cage;
	/** The markings of the rings of the bearings, one per designation (see ringMarking()). */
	protected final java.util.Map<String, Texture> ringMarkings = new java.util.HashMap<String, Texture>();
	/** The floor of the workshop. */
	public final Texture floor;
	/** The name plate of the gearbox: engraved aluminium. */
	public final Texture namePlate;
	/** The studio around the gearbox, as the metal reflects it: an environment map (see createStudio()). */
	public final Texture studio;

	/** Computes the textures, and loads the photograph. */
	public GearboxTextures() {
		paintSpecular = new Texture(PAINT_SIZE, PAINT_SIZE).setName("worn paint, specular map (computed)");
		paint = createPaint(PAINT_SIZE, SEED, paintSpecular).setName("worn paint (computed)");
		machined = createMachined(MACHINED_SIZE, SEED + 1).setName("machined cast iron (computed)");
		turnedSteel = createTurnedSteel(STEEL_SIZE, SEED + 2).setName("turned steel (computed)");
		cage = createCage(CAGE_SIZE).setName("bearing cage (computed)");
		floor = createFloor(FLOOR_SIZE, SEED + 3).setName("floor (computed)");
		namePlate = createNamePlate(NAME_PLATE_WIDTH, NAME_PLATE_HEIGHT, SEED + 4).setName("name plate (computed)");
		studio = createStudio(STUDIO_WIDTH, STUDIO_HEIGHT).setName("studio (computed environment map)");
		for (Texture repeated : new Texture[] { paint, paintSpecular, machined, turnedSteel, cage, floor, studio }) {
			repeated.setWrapMode(Texture.WrapMode.REPEAT);
		}
	}

	/**
	 * The marking of the rings of a bearing of the given designation, computed once and shared by the bearings of the
	 * same size.
	 */
	public Texture ringMarking(String designation) {
		return ringMarkings.computeIfAbsent(designation, text -> {
			Texture marking = createRingMarking(text, SEED + 5).setName("ring marking " + text + " (computed)");
			marking.setWrapMode(Texture.WrapMode.REPEAT);
			return marking;
		});
	}

	// ----- Computed textures -----

	/**
	 * The worn paint, a tile of PAINT_TILE meters:
	 * <ul>
	 * <li>the blue paint, with large faded patches and the fine grain of a sprayed coat;</li>
	 * <li>chips: where a noise passes a threshold the paint is gone. At the edge of a chip the red primer shows, inside
	 *     it the bare cast iron, rusty where the chip is deepest. The threshold is reached in small islands, of all sizes:
	 *     the noise has several octaves;</li>
	 * <li>scratches: thin straight lines of bare metal, in all directions;</li>
	 * <li>oil: dark stains, and runs going down (the texture is laid with v along the height on the walls).</li>
	 * </ul>
	 */
	public static Texture createPaint(int size, int seed) {
		return createPaint(size, seed, null);
	}

	/**
	 * The worn paint, and its specular map computed in the same pass if one is given (a Texture of the same size): each
	 * layer mixed into the color mixes its shine (PAINT_SHINE...) into the map, with the same weight, so that the map
	 * follows the chips pixel for pixel.
	 */
	public static Texture createPaint(int size, int seed, Texture specular) {
		Texture texture = new Texture(size, size);
		float[][] scratch = scratches(size, 60, seed + 5);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				// The paint: faded patches, grain
				float fade = periodicNoise(x, y, size, 3, seed);
				Color color = shade(PAINT_BLUE, 0.86f + 0.28f * fade);
				color = shade(color, 0.97f + 0.06f * Noise.hash(x, y, 0, seed));
				float shine = PAINT_SHINE;

				// Chips: primer at the edge, cast iron inside, rust at the bottom of the chip. A large noise gathers them in
				// worn areas, where the threshold is lower
				float worn = periodicNoise(x, y, size, 2.5f, seed + 8);
				float threshold = 0.72f - 0.1f * Noise.smoothstep(0.45f, 0.7f, worn);
				float chips = periodicNoise(x, y, size, 10, seed + 1) * 0.65f + periodicNoise(x, y, size, 36, seed + 2) * 0.35f;
				if (chips > threshold) {
					float depth = Noise.smoothstep(threshold, threshold + 0.03f, chips);
					float iron = Noise.smoothstep(threshold + 0.02f, threshold + 0.035f, chips);
					float rust = 0.7f * Noise.smoothstep(threshold + 0.05f, threshold + 0.1f, chips);
					Color under = mix(mix(PRIMER, CAST_IRON, iron), RUST, rust);
					color = mix(color, under, depth);
					shine = lerp(shine, lerp(lerp(PRIMER_SHINE, IRON_SHINE, iron), RUST_SHINE, rust), depth);
				}

				// Scratches, through the paint
				if (scratch[y][x] > 0) {
					color = mix(color, mix(PRIMER, CAST_IRON, 0.6f), 0.7f * scratch[y][x]);
					shine = lerp(shine, lerp(PRIMER_SHINE, IRON_SHINE, 0.6f), 0.7f * scratch[y][x]);
				}

				// Oil: stains, and runs down along v
				float stain = periodicNoise(x, y, size, 4, seed + 4);
				float run = periodicNoise(x, 0, size, 30, seed + 6) * (0.55f + 0.45f * periodicNoise(x, y, size, 3, seed + 7));
				float oil = Math.max(Noise.smoothstep(0.58f, 0.72f, stain), 0.9f * Noise.smoothstep(0.56f, 0.7f, run));
				color = mix(color, OIL, 0.5f * oil);
				shine = lerp(shine, OIL_SHINE, 0.5f * oil);

				texture.setColor(x, y, color);
				if (specular != null) specular.setColor(x, y, gray(shine));
			}
		}
		return texture;
	}

	/**
	 * The studio as the polished metal sees it all around: an <b>environment map</b>, equirectangular (u around the
	 * vertical, from -180 to 180 degrees of azimuth, v from the zenith to the nadir, see Element.setReflectionMap()).
	 * What it shows must agree with the rest of the scene, or the metal reflects a room that is not there:
	 * <ul>
	 * <li>above the horizon, the backdrop: the background gradient of the World (GearboxShowcase.BACKGROUND_ZENITH and
	 *     BACKGROUND_HORIZON);</li>
	 * <li>below, the floor, lit: lighter than the backdrop from just under the horizon, so that a polished face that
 *     reflects it stands out against the backdrop behind it (a mirror that reflected the color of the backdrop would
 *     vanish into it: seen from behind, along the shafts, the gears did); straight down, the gearbox and its shadow,
 *     dark;</li>
	 * <li>the <b>soft boxes</b> of the lights, where the lights come from: a large warm one for the key light, a tall
	 *     cool strip for the rim light, and a dim card on the other side, for a gentle fill. They are what makes polished
	 *     steel look like steel: long bright reflections, sharp at their edges, sliding over the teeth as they turn.</li>
	 * </ul>
	 * Seen in the metal only: the lights of the scene themselves are DirectionalLights, which have no shape.
	 */
	public static Texture createStudio(int width, int height) {
		Texture texture = new Texture(width, height);
		Color zenith = GearboxShowcase.BACKGROUND_ZENITH, horizon = GearboxShowcase.BACKGROUND_HORIZON;
		Color floorLit = new Color(112, 110, 106), underneath = new Color(36, 40, 50);
		// The soft boxes: azimuth and elevation of their center, half width and half height (degrees), color
		Object[][] boxes = {
				{ GearboxShowcase.KEY_AZIMUTH, GearboxShowcase.KEY_ELEVATION, 28f, 16f, new Color(255, 246, 230) },
				{ GearboxShowcase.RIM_AZIMUTH, GearboxShowcase.RIM_ELEVATION, 7f, 24f, new Color(205, 220, 255) },
				{ GearboxShowcase.KEY_AZIMUTH - 150, 20f, 22f, 12f, new Color(120, 124, 132) } };
		for (int y = 0; y < height; y++) {
			float elevation = 90 - 180 * (y + 0.5f) / height; // Degrees, from the zenith down
			for (int x = 0; x < width; x++) {
				float azimuth = 360 * (x + 0.5f) / width - 180;
				Color color;
				if (elevation >= 0) {
					color = mix(horizon, zenith, (float) Math.sin(Math.toRadians(elevation)));
				} else {
					// The floor, lit, lighter than the backdrop from just under the horizon; steeper down, the gearbox and
					// its shadow, dark
					float down = (float) Math.sin(Math.toRadians(-elevation));
					color = mix(mix(horizon, floorLit, Noise.smoothstep(0, 0.05f, down)), underneath, Noise.smoothstep(0.45f, 0.8f, down));
				}
				for (Object[] box : boxes) {
					float dx = Math.abs(angleBetween(azimuth, (Float) box[0])) / (Float) box[2];
					float dy = Math.abs(elevation - (Float) box[1]) / (Float) box[3];
					float inside = 1 - Noise.smoothstep(0.85f, 1.05f, Math.max(dx, dy)); // Soft at its edges only
					if (inside > 0) color = mix(color, shade((Color) box[4], 1 - 0.12f * dx * dx), inside);
				}
				texture.setColor(x, y, color);
			}
		}
		return texture;
	}

	/** The difference between two azimuths, in degrees, from -180 to 180. */
	static float angleBetween(float a, float b) {
		return (float) Math.IEEEremainder(a - b, 360);
	}

	/**
	 * Thin straight scratches, randomly placed and oriented, wrapping around the edges of the texture: for each pixel, how
	 * much it is scratched (0 to 1).
	 */
	static float[][] scratches(int size, int count, int seed) {
		float[][] map = new float[size][size];
		for (int i = 0; i < count; i++) {
			float x = size * Noise.hash(i, 0, 1, seed), y = size * Noise.hash(i, 0, 2, seed);
			double angle = Math.PI * Noise.hash(i, 0, 3, seed);
			float length = size * (0.03f + 0.12f * Noise.hash(i, 0, 4, seed));
			for (int s = 0; s < length; s++) {
				int px = Math.floorMod(Math.round(x + s * (float) Math.cos(angle)), size);
				int py = Math.floorMod(Math.round(y + s * (float) Math.sin(angle)), size);
				map[py][px] = Math.max(map[py][px], 1 - Math.abs(2f * s / length - 1) * 0.6f); // Fainter at both ends
			}
		}
		return map;
	}

	/**
	 * The floor of the workshop: a smooth concrete floor, painted gray long ago, with large faded patches, the faint arcs
	 * of the trowel, and fine dust. Low in contrast: it must not take the eye from the gearbox.
	 */
	public static Texture createFloor(int size, int seed) {
		Texture texture = new Texture(size, size);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				float value = 0.5f + 0.08f * periodicNoise(x, y, size, 3, seed) + 0.04f * periodicNoise(x, y, size, 12, seed + 1);
				float trowel = (float) Math.sin(periodicNoise(x, y, size, 2, seed + 2) * 60);
				value += 0.012f * trowel;
				value *= 0.97f + 0.06f * Noise.hash(x, y, 0, seed);
				texture.setColor(x, y, gray(value));
			}
		}
		return texture;
	}

	/**
	 * Machined cast iron: light gray, with the parallel marks of the milling tool (lines along u of varying brightness),
	 * a few dull patches, and the dark specks of the pores of the casting.
	 */
	public static Texture createMachined(int size, int seed) {
		Texture texture = new Texture(size, size);
		for (int y = 0; y < size; y++) {
			float line = 0.94f + 0.08f * Noise.hash(0, y, 0, seed) + 0.04f * (float) Math.sin(2 * Math.PI * y * 24 / size);
			for (int x = 0; x < size; x++) {
				float value = 0.58f * line * (0.92f + 0.1f * periodicNoise(x, y, size, 4, seed + 1));
				if (Noise.hash(x, y, 2, seed) > 0.997f) value *= 0.5f; // Pores
				Color color = gray(value);
				color = mix(color, OIL, 0.25f * Noise.smoothstep(0.62f, 0.8f, periodicNoise(x, y, size, 5, seed + 2)));
				texture.setColor(x, y, color);
			}
		}
		return texture;
	}

	/**
	 * Turned steel: the marks of the lathe go around the shaft. On a {@link Tube} u goes around and v along the axis, so
	 * the marks are lines of constant v.
	 */
	public static Texture createTurnedSteel(int size, int seed) {
		Texture texture = new Texture(size, size);
		for (int y = 0; y < size; y++) {
			float line = 0.92f + 0.1f * Noise.hash(0, y, 0, seed);
			for (int x = 0; x < size; x++) {
				texture.setColor(x, y, gray(line * (0.97f + 0.05f * Noise.hash(x, y, 1, seed))));
			}
		}
		return texture;
	}

	/**
	 * One window of the cage of a bearing, repeated around it (Tube.withPolarEnds()): brass bars around a dark window.
	 * The rollers are not in the texture: their ends are small discs of geometry in front of the windows (see
	 * {@link Bearing}), which catch the light and turn with the cage. u goes around the bearing, v from the inner ring (0)
	 * to the outer one (1). The texture is square, and the bearing has as many windows as its cage is high around its
	 * middle circle: a window is square on the bearing too, not stretched.
	 */
	public static Texture createCage(int size) {
		Texture texture = new Texture(size, size);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				float u = (x + 0.5f) / size - 0.5f, v = (y + 0.5f) / size - 0.5f; // From the center of the window
				Color color = shade(BRASS, 0.88f + 0.15f * Noise.hash(x, y, 0, 7));
				if (Math.abs(u) < 0.42f && Math.abs(v) < 0.44f) color = new Color(20, 18, 15); // The window, in the dark
				else if (Math.abs(u) < 0.46f && Math.abs(v) < 0.48f) color = shade(color, 0.7f); // Its worn edge
				texture.setColor(x, y, color);
			}
		}
		return texture;
	}

	/**
	 * The marking of the face of a ring of a bearing: turned steel (the marks of the lathe go around, along u), and its
	 * designation engraved twice around (the Tube lays the texture twice, withPolarEnds(marking, 2)), drawn by Java2D as
	 * the name plate. On the turning inner ring, it is what shows the ring turning. u goes around the ring, v from its
	 * inner radius (0, the top of the letters) to its outer radius (1).
	 */
	public static Texture createRingMarking(String text, int seed) {
		int width = RING_MARKING_WIDTH, height = RING_MARKING_HEIGHT;
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setColor(Color.BLACK);
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, height * 3 / 5));
		g.drawString(text, height, height * 4 / 5);
		g.dispose();

		Texture texture = new Texture(width, height);
		for (int y = 0; y < height; y++) {
			float line = 0.92f + 0.1f * Noise.hash(0, y, 0, seed);
			for (int x = 0; x < width; x++) {
				Color metal = gray(line * (0.97f + 0.05f * Noise.hash(x, y, 1, seed)));
				float ink = (image.getRGB(x, y) >>> 24) / 255f;
				texture.setColor(x, y, mix(metal, new Color(70, 70, 74), 0.8f * ink));
			}
		}
		return texture;
	}

	/**
	 * The name plate: brushed aluminium, a border, and its text engraved (dark) by Java2D. A texture can be drawn like any
	 * image: here the text is drawn in a BufferedImage, then copied pixel by pixel into the Texture, over the brushed
	 * metal. Its lines give the gearbox its identity: its maker (the engine), its type, its ratio.
	 */
	public static Texture createNamePlate(int width, int height, int seed) {
		BufferedImage text = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = text.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setColor(Color.BLACK);
		g.drawRoundRect(10, 10, width - 21, height - 21, 18, 18);
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, height / 5));
		g.drawString("AVENTURA 3D", width / 2 - g.getFontMetrics().stringWidth("AVENTURA 3D") / 2, height * 30 / 100);
		g.fillRect(30, height * 37 / 100, width - 60, 3);
		g.setFont(new Font(Font.MONOSPACED, Font.BOLD, height / 11));
		String[] lines = { "HELICAL GEAR REDUCER  AV-2H", String.format(java.util.Locale.ROOT, "RATIO i = %.2f   z 19/81 20/70", Gearbox.ratio()),
				"PURE JAVA - CPU ONLY - 2026" };
		for (int i = 0; i < lines.length; i++) g.drawString(lines[i], 36, height * (54 + 16 * i) / 100);
		g.dispose();

		Texture texture = new Texture(width, height);
		for (int y = 0; y < height; y++) {
			float line = 0.95f + 0.06f * Noise.hash(0, y, 0, seed); // Brushed along the width
			for (int x = 0; x < width; x++) {
				Color metal = gray(0.78f * line * (0.98f + 0.04f * Noise.hash(x, y, 1, seed)));
				float ink = (text.getRGB(x, y) >>> 24) / 255f; // The coverage of the text, from its alpha
				texture.setColor(x, y, mix(metal, new Color(40, 40, 44), ink));
			}
		}
		return texture;
	}

	// ----- Helpers -----

	/**
	 * A noise that repeats over the texture: the pixel (x, y) is placed on a torus in a 3D noise, so that the left and
	 * right edges, and the top and bottom edges, meet without a seam (as in StarshipInterior's ShipTextures). The scale is
	 * about the number of features across the texture.
	 */
	static float periodicNoise(int x, int y, int size, float scale, int seed) {
		double ax = 2 * Math.PI * x / size, ay = 2 * Math.PI * y / size;
		float r = scale / (float) (2 * Math.PI);
		return Noise.fbm((float) (r * Math.cos(ax) + r * Math.sin(ay)), (float) (r * Math.sin(ax)), (float) (r * Math.cos(ay)), 4, seed);
	}

	static float lerp(float a, float b, float t) {
		t = Math.max(0, Math.min(1, t));
		return a + (b - a) * t;
	}

	static Color gray(float value) {
		int v = Math.max(0, Math.min(255, Math.round(value * 255)));
		return new Color(v, v, v);
	}

	static Color mix(Color a, Color b, float t) {
		t = Math.max(0, Math.min(1, t));
		return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t), Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
				Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
	}

	static Color shade(Color color, float factor) {
		return new Color(Math.min(255, Math.round(color.getRed() * factor)), Math.min(255, Math.round(color.getGreen() * factor)),
				Math.min(255, Math.round(color.getBlue() * factor)));
	}
}
