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
package com.aventura.context;

import java.awt.Color;

import com.aventura.model.light.LightGlowMode;

/**
 * The RenderContext describes the information and parameters to be used by the RenderEngine to render the World properly.
 * This is all parameters not directly related to the World, the Lighting or the Camera nor the Display (that is defined
 * in PerspectiveContext). It can be to force the rendering to be plain or lines, to use or not textures, etc...
 * 
 * The RenderContext is passed as a parameter of the RenderEngine before asking him to render the World.
 * The application may create several RenderContext instances to render differently a same World. It is read by the
 * RenderEngine at each frame, so it can also be modified between two frames (e.g. toggling textures from the GUI).
 * 
 * Several pre-built-in default contexts are accessible as constants (RENDER_*) to perform standard rendering.
 * These presets are IMMUTABLE (any setter throws an IllegalStateException): to customize one, duplicate it first:
 * 
 *     RenderContext rContext = new RenderContext(RenderContext.RENDER_STANDARD_INTERPOLATE)
 *                                  .setTextureProcessing(true)
 *                                  .setShadowing(true);
 * 
 * All setters return this RenderContext, so they can be chained as above.
 * 
 * Evolutions :
 * ----------
 * Sep-2026 : int constants replaced by the RenderingType enum and booleans, private fields with accessors,
 * immutable presets, fluent setters, complete copy constructor. DISPLAY_LANDMARK_ENABLED_ARROW / _3D removed
 * (never implemented).
 * Sep-2026 : rendering types reworked (backlog #5): PLAIN removed (use FLAT), UNLIT added, MONOCHROME implemented
 * (hidden-line rendering) with setMonochromeColor(). Texture processing is honored by every filled type.
 * 
 * Future Evolution :
 * - The RenderContext should remain as independent as possible on the display and windowing technology (e.g. Swing or SWT).
 * - The RenderContext could also be used to define a parameter to trigger between using or not HW graphic acceleration
 * 
 * @author Olivier BARRY
 * @since May 2016
 *
 */
public class RenderContext {
	
	/**
	 * How the triangles are drawn. Textures (setTextureProcessing) and shadows (setShadowing) are separate
	 * options: textures apply to UNLIT, FLAT and INTERPOLATE, shadows to FLAT and INTERPOLATE only.
	 */
	public enum RenderingType {
		/** Draw only the triangles' edges (wireframe), no ZBuffer: hidden edges are visible */
		LINE,
		/** Hidden-line wireframe: faces filled with a single color (see setMonochromeColor, default: the World's
		 * background color) only to hide what is behind them, edges always drawn in the triangle/Element color
		 * and depth-tested. No lighting, no texture, no shadow. */
		MONOCHROME,
		/** Fill each triangle with its own base color (triangle or Element color, or texture sample if texture
		 * processing is enabled) without any lighting: no shading, no shadow. Edges only if setRenderingLines(true). */
		UNLIT,
		/** Shading with a single normal for the whole face (faceted look), regardless of whether the triangle/mesh
		 * also has per-vertex normals */
		FLAT,
		/** Shading by interpolating each pixel's normal (Phong-like), unless the triangle forces its own normal
		 * (Triangle.isTriangleNormal()) */
		INTERPOLATE
	}
	
	// ------------------------
	// RenderContext Attributes
	// ------------------------
	
	// Rendering
	private RenderingType renderingType = RenderingType.INTERPOLATE;
	private boolean renderingLines = false; // To show lines even with other types of Rendering
	
	// Display elements in the scene
	private boolean displayLandmark = false;
	private boolean displayNormals = false;
	private boolean displayLight = false; // Light vectors
	
	// Backface Culling
	private boolean backfaceCulling = true;
	
	// Texture processing
	private boolean textureProcessing = false;
	
	// Shadowing
	private boolean shadowing = false;
	
	// Visible lights (glow / halos)
	private boolean lightGlow = false;
	private LightGlowMode lightGlowMode = null; // null = not forced: each Light's own appearance, or its default
	private boolean atmosphere = false;
	private boolean mipmapping = false;
	private Boolean lightShafts = null; // null = not forced: the shafts gain of each Light's appearance
	// Reflections of the environment (Element.setReflectionMap()) and their Fresnel term: on, they change nothing to
	// the scenes without reflection map
	private boolean reflections = true;
	private boolean fresnel = true;
	// The edges drawn by MONOCHROME, UNLIT with lines and the lit types with lines: every edge (angle 0), or only the
	// sharp ones, the borders and the silhouettes (see setEdgeAngle()); their color (null: the default of each type)
	private float edgeAngle = 0;
	private Color edgeColor = null;
	
	// Colors of the debug displays
	private Color landmarkXColor = Color.RED;
	private Color landmarkYColor = Color.GREEN;
	private Color landmarkZColor = Color.BLUE;
	private Color normalsColor = Color.WHITE;
	private Color lightVectorsColor = Color.YELLOW;
	
	// Fill color of the MONOCHROME rendering type, null means "the World's background color"
	private Color monochromeColor = null;
	
	// Number of threads of the rasterization, RENDER_THREADS_AUTO = one per processor (see setRenderThreads())
	private int renderThreads = RENDER_THREADS_AUTO;
	
	// Number of triangles of the ranges a big Element is cut into for the geometry stage, 0 = never cut (see setGeometryRangeTriangles())
	private int geometryRangeTriangles = DEFAULT_GEOMETRY_RANGE_TRIANGLES;

	// Immutable flag, set on the presets below
	private boolean frozen = false;

	
	/** Value of setRenderThreads() meaning one rasterization thread per processor of the computer (the default) */
	public static final int RENDER_THREADS_AUTO = 0;

	/** Default of setGeometryRangeTriangles(): an Element alone with more triangles is cut into ranges of this size */
	public static final int DEFAULT_GEOMETRY_RANGE_TRIANGLES = 10000;
	
	// Default (immutable) RenderContexts to be used for easy display -- duplicate them to customize
	public static final RenderContext RENDER_STANDARD_FLAT = new RenderContext(RenderingType.FLAT).freeze();
	public static final RenderContext RENDER_STANDARD_FLAT_SHADOWS = new RenderContext(RenderingType.FLAT).setShadowing(true).freeze();
	public static final RenderContext RENDER_STANDARD_FLAT_WITH_LANDMARKS = new RenderContext(RenderingType.FLAT).setDisplayLandmark(true).freeze();
	public static final RenderContext RENDER_STANDARD_INTERPOLATE = new RenderContext(RenderingType.INTERPOLATE).freeze();
	public static final RenderContext RENDER_STANDARD_INTERPOLATE_SHADOWS = new RenderContext(RenderingType.INTERPOLATE).setShadowing(true).freeze();
	public static final RenderContext RENDER_STANDARD_INTERPOLATE_WITH_LANDMARKS = new RenderContext(RenderingType.INTERPOLATE).setDisplayLandmark(true).freeze();
	public static final RenderContext RENDER_STANDARD_UNLIT = new RenderContext(RenderingType.UNLIT).freeze();
	public static final RenderContext RENDER_MONOCHROME = new RenderContext(RenderingType.MONOCHROME).freeze();
	public static final RenderContext RENDER_DEFAULT = new RenderContext(RenderingType.LINE).setDisplayLandmark(true).freeze();
	public static final RenderContext RENDER_DEFAULT_ALL_ENABLED = new RenderContext(RenderingType.LINE).setDisplayLandmark(true).setDisplayNormals(true).setDisplayLight(true).freeze();
	
	/**
	 * Default RenderContext: INTERPOLATE rendering, backface culling enabled, everything else disabled.
	 */
	public RenderContext() {
	}
	
	/**
	 * Default RenderContext with the given rendering type.
	 */
	public RenderContext(RenderingType type) {
		setRenderingType(type);
	}
	
	/**
	 * To duplicate a RenderContext (typically a standard, immutable one) before customizing it.
	 * The copy is always mutable.
	 */
	public RenderContext(RenderContext r) {
		this.renderingType = r.renderingType;
		this.renderingLines = r.renderingLines;
		this.displayLandmark = r.displayLandmark;
		this.displayNormals = r.displayNormals;
		this.displayLight = r.displayLight;
		this.backfaceCulling = r.backfaceCulling;
		this.textureProcessing = r.textureProcessing;
		this.shadowing = r.shadowing;
		this.lightGlow = r.lightGlow;
		this.lightGlowMode = r.lightGlowMode;
		this.lightShafts = r.lightShafts;
		this.atmosphere = r.atmosphere;
		this.mipmapping = r.mipmapping;
		this.reflections = r.reflections;
		this.fresnel = r.fresnel;
		this.edgeAngle = r.edgeAngle;
		this.edgeColor = r.edgeColor;
		this.landmarkXColor = r.landmarkXColor;
		this.landmarkYColor = r.landmarkYColor;
		this.landmarkZColor = r.landmarkZColor;
		this.normalsColor = r.normalsColor;
		this.lightVectorsColor = r.lightVectorsColor;
		this.monochromeColor = r.monochromeColor;
		this.renderThreads = r.renderThreads;
		this.geometryRangeTriangles = r.geometryRangeTriangles;
	}
	
	/**
	 * Makes this RenderContext immutable: any further setter call throws an IllegalStateException.
	 * @return this RenderContext
	 */
	public RenderContext freeze() {
		this.frozen = true;
		return this;
	}
	
	/**
	 * @return true if this RenderContext is immutable (e.g. one of the RENDER_* presets)
	 */
	public boolean isFrozen() {
		return frozen;
	}
	
	private void checkNotFrozen() {
		if (frozen) throw new IllegalStateException("This RenderContext is immutable (e.g. a RENDER_* preset): duplicate it first with new RenderContext(preset)");
	}
	
	// -------------------
	// Accessors (fluent)
	// -------------------
		
	public RenderContext setRenderingType(RenderingType type) {
		checkNotFrozen();
		if (type == null) throw new IllegalArgumentException("RenderContext: rendering type must not be null");
		this.renderingType = type;
		return this;
	}
	
	public RenderingType getRenderingType() {
		return renderingType;
	}
	
	/** Superimpose the triangles' edges (lines) on the other rendering types */
	public RenderContext setRenderingLines(boolean renderingLines) {
		checkNotFrozen();
		this.renderingLines = renderingLines;
		return this;
	}

	public boolean isRenderingLines() {
		return renderingLines;
	}

	/** Display the X, Y, Z axis of the World */
	public RenderContext setDisplayLandmark(boolean displayLandmark) {
		checkNotFrozen();
		this.displayLandmark = displayLandmark;
		return this;
	}
	
	public boolean isDisplayLandmark() {
		return displayLandmark;
	}

	/** Display the normal vectors of the triangles (or vertices) */
	public RenderContext setDisplayNormals(boolean displayNormals) {
		checkNotFrozen();
		this.displayNormals = displayNormals;
		return this;
	}
	
	public boolean isDisplayNormals() {
		return displayNormals;
	}

	/** Display the light vectors of the directional lights */
	public RenderContext setDisplayLight(boolean displayLight) {
		checkNotFrozen();
		this.displayLight = displayLight;
		return this;
	}
	
	public boolean isDisplayLight() {
		return displayLight;
	}
	
	/** Back face culling (applies to closed Elements only) */
	public RenderContext setBackFaceCulling(boolean backfaceCulling) {
		checkNotFrozen();
		this.backfaceCulling = backfaceCulling;
		return this;
	}
	
	public boolean isBackFaceCulling() {
		return backfaceCulling;
	}

	public RenderContext setTextureProcessing(boolean textureProcessing) {
		checkNotFrozen();
		this.textureProcessing = textureProcessing;
		return this;
	}
	
	public boolean isTextureProcessing() {
		return textureProcessing;
	}

	public RenderContext setShadowing(boolean shadowing) {
		checkNotFrozen();
		this.shadowing = shadowing;
		return this;
	}
	
	public boolean isShadowing() {
		return shadowing;
	}
	
	/**
	 * Global switch of the reflections of the environment (Element.setReflectionMap()): on by default, which changes
	 * nothing to the Elements without reflection map. Off, the Elements that have one are drawn as without it: to
	 * compare, or to save the time of the reflections.
	 * @since Dec 2026
	 */
	public RenderContext setReflections(boolean reflections) {
		checkNotFrozen();
		this.reflections = reflections;
		return this;
	}

	public boolean isReflections() {
		return reflections;
	}

	/**
	 * The Fresnel term of the reflections (see Element.setReflectionMap()): on by default, a surface reflects more at
	 * grazing angles, up to a mirror at its silhouette. Off, it reflects its reflectivity F0 at every angle: to see what
	 * the Fresnel term brings.
	 * @since Dec 2026
	 */
	public RenderContext setFresnel(boolean fresnel) {
		checkNotFrozen();
		this.fresnel = fresnel;
		return this;
	}

	public boolean isFresnel() {
		return fresnel;
	}

	/**
	 * Which edges are drawn, where edges are drawn (MONOCHROME, UNLIT and the lit types with setRenderingLines(true)):
	 * <ul>
	 * <li>0 (the default): every edge of every triangle, the mesh as it is made;</li>
	 * <li>an angle in degrees: only the edges a draftsman would draw: between two faces that make an angle above it
	 *     (the edges of a box, the tips of the teeth of a gear), the borders of the open surfaces, and the silhouettes
	 *     (between a face turned towards the eye and one turned away: the outline of a cylinder). The diagonals of the
	 *     faces and the edges between the facets of a smooth surface are not drawn. 20 to 30 degrees suit most models.</li>
	 * </ul>
	 * The edges of the lit types are depth-tested, as those of MONOCHROME and UNLIT: hidden by the faces in front of
	 * them. Finding the neighbor triangles of each edge is done once per Element (see EdgeTopology).
	 *
	 * @param angleDegrees 0 for every edge, or the angle between two faces above which their edge is drawn
	 * @since Dec 2026
	 */
	public RenderContext setEdgeAngle(float angleDegrees) {
		checkNotFrozen();
		this.edgeAngle = Math.max(0, angleDegrees);
		return this;
	}

	public float getEdgeAngle() {
		return edgeAngle;
	}

	/**
	 * The color of the edges, where edges are drawn: black for the look of a technical drawing over the shading. Null
	 * (the default): the color of the Element for MONOCHROME and the lit types, a darker one for UNLIT.
	 * @since Dec 2026
	 */
	public RenderContext setEdgeColor(Color color) {
		checkNotFrozen();
		this.edgeColor = color;
		return this;
	}

	public Color getEdgeColor() {
		return edgeColor;
	}

	/**
	 * Master switch of the visible lights: when enabled, the lights are made visible in the image (halo around
	 * a Point or Spot light, see LightGlowMode), hidden by the objects standing in front of them. Disabled by
	 * default: nothing changes for the existing renderings. Only available for the lit and unlit rendering
	 * types under a frustum perspective (nothing is drawn in LINE rendering or under an orthographic perspective).
	 */
	public RenderContext setLightGlow(boolean lightGlow) {
		checkNotFrozen();
		this.lightGlow = lightGlow;
		return this;
	}
	
	public boolean isLightGlow() {
		return lightGlow;
	}
	
	/**
	 * Global switch of the atmosphere (see Atmosphere): when enabled, and if the World has an Atmosphere
	 * (World.setAtmosphere()), its haze (the colors fade towards the color of the air as the objects get farther from
	 * the camera) and its fogs (volumes at places of the World) are drawn. The haze and the fogs have their own
	 * switches in the Atmosphere (setHaze(boolean), setFog(boolean)), to be controlled by the application.
	 * Disabled by default: nothing changes for the existing renderings. Only available for the rendering types that
	 * have a depth (not LINE) under a frustum perspective.
	 */
	public RenderContext setAtmosphere(boolean atmosphere) {
		checkNotFrozen();
		this.atmosphere = atmosphere;
		return this;
	}

	public boolean isAtmosphere() {
		return atmosphere;
	}

	/**
	 * Mipmapping of the textures: when enabled, a texture is read at a level of detail that depends on the size of
	 * each pixel on the surface, in smaller and smaller copies of the texture computed once (its mipmaps, see
	 * Texture.buildMipmaps()), with an interpolation between two levels (trilinear filtering). A textured surface
	 * seen from far away is then smooth instead of noisy and flickering, since each pixel gets the average of the
	 * part of the texture it covers instead of 4 of its texels. Nothing changes where the texture is seen from close
	 * (a texel larger than a pixel).
	 * Disabled by default: nothing changes for the existing renderings. It costs one third more memory for each
	 * texture, and 8 texels read per pixel instead of 4. Only used when the textures are (setTextureProcessing()).
	 */
	public RenderContext setMipmapping(boolean mipmapping) {
		checkNotFrozen();
		this.mipmapping = mipmapping;
		return this;
	}

	public boolean isMipmapping() {
		return mipmapping;
	}

	/**
	 * Forces the same LightGlowMode for all the lights that do not define their own one in their LightAppearance
	 * (which takes precedence). Resolution order: the Light's appearance, then this RenderContext, then the
	 * default mode of the type of the Light (see Light.getDefaultGlowMode()).
	 * 
	 * @param mode the mode to force, null to cancel (see resetLightGlowMode())
	 */
	public RenderContext setLightGlowMode(LightGlowMode mode) {
		checkNotFrozen();
		this.lightGlowMode = mode;
		return this;
	}
	
	/**
	 * Cancels setLightGlowMode(): each Light uses its default mode again.
	 */
	public RenderContext resetLightGlowMode() {
		return setLightGlowMode(null);
	}
	
	/**
	 * @return the forced LightGlowMode, or null if none is forced
	 */
	public LightGlowMode getLightGlowMode() {
		return lightGlowMode;
	}

	/**
	 * Forces the light shafts of the sun (see LightAppearance.setShaftsGain()) on or off for all the lights, whatever
	 * their own appearance says. When forced on, a light that has no shafts gain of its own uses a gain of 1. They are only
	 * drawn if the light glow is enabled (setLightGlow()).
	 * 
	 * @param lightShafts true to force the light shafts, false to remove them, null to cancel (each Light's own gain applies)
	 */
	public RenderContext setLightShafts(Boolean lightShafts) {
		checkNotFrozen();
		this.lightShafts = lightShafts;
		return this;
	}

	/**
	 * @return true if the light shafts are forced on, false if they are forced off, null if each Light's own appearance decides
	 */
	public Boolean getLightShafts() {
		return lightShafts;
	}
	
	public Color getLandmarkXColor() {
		return landmarkXColor;
	}

	public Color getLandmarkYColor() {
		return landmarkYColor;
	}

	public Color getLandmarkZColor() {
		return landmarkZColor;
	}

	/** Colors of the X, Y and Z axis when the landmark is displayed */
	public RenderContext setLandmarkColors(Color x, Color y, Color z) {
		checkNotFrozen();
		this.landmarkXColor = x;
		this.landmarkYColor = y;
		this.landmarkZColor = z;
		return this;
	}

	public Color getNormalsColor() {
		return normalsColor;
	}

	public RenderContext setNormalsColor(Color normalsColor) {
		checkNotFrozen();
		this.normalsColor = normalsColor;
		return this;
	}

	public Color getLightVectorsColor() {
		return lightVectorsColor;
	}

	public RenderContext setLightVectorsColor(Color lightVectorsColor) {
		checkNotFrozen();
		this.lightVectorsColor = lightVectorsColor;
		return this;
	}
	
	/**
	 * @return the fill color of the MONOCHROME rendering type, or null if it is the World's background color
	 */
	public Color getMonochromeColor() {
		return monochromeColor;
	}

	/**
	 * Fill color of the faces in MONOCHROME rendering (edges keep the triangle/Element color).
	 * @param monochromeColor the fill color, or null (default) to use the World's background color, which gives
	 *                        the classic hidden-line look (faces blend into the background)
	 */
	public RenderContext setMonochromeColor(Color monochromeColor) {
		checkNotFrozen();
		this.monochromeColor = monochromeColor;
		return this;
	}
	
	/**
	 * Number of threads sharing the rasterization of the faces (the main pass). The screen is cut into bands of
	 * rows, each thread drawing whole bands, so the image is the same whatever the number of threads (see
	 * BandRasterizer). The threads are created once, by the RenderEngine, and reused from frame to frame.
	 * 
	 * @param renderThreads 1 to rasterize in the rendering thread only (as before), n > 1 for n threads, or
	 *                      RENDER_THREADS_AUTO (0, the default) for one thread per processor of the computer
	 */
	public RenderContext setRenderThreads(int renderThreads) {
		checkNotFrozen();
		if (renderThreads < 0) throw new IllegalArgumentException("Number of render threads must be positive or RENDER_THREADS_AUTO (0), got " + renderThreads);
		this.renderThreads = renderThreads;
		return this;
	}
	
	/**
	 * @return the number of rasterization threads as set by setRenderThreads(): 1, n, or RENDER_THREADS_AUTO (0)
	 */
	public int getRenderThreads() {
		return renderThreads;
	}
	
	/**
	 * Size of the ranges of triangles a big Element is cut into by the geometry stage, when it runs in several threads
	 * (see setRenderThreads()): an Element alone with more triangles than this is prepared by several threads, each one
	 * a range of its triangles, instead of one thread for the whole Element (a model file with a million triangles is
	 * most often a single Element). The image is the same whatever the value. Smaller ranges balance the load better
	 * and cost a little more each; 3,000 to 10,000 are fine. It is a setting of the engine, not of the model: the files
	 * of the models do not save it. Not used with only the sharp edges drawn (setEdgeAngle()), where a triangle reads
	 * its neighbors.
	 *
	 * @param geometryRangeTriangles the number of triangles of a range, or 0 to never cut an Element
	 *                               (default DEFAULT_GEOMETRY_RANGE_TRIANGLES)
	 */
	public RenderContext setGeometryRangeTriangles(int geometryRangeTriangles) {
		checkNotFrozen();
		if (geometryRangeTriangles < 0) throw new IllegalArgumentException("Size of the geometry ranges must be positive, or 0 for no cut, got " + geometryRangeTriangles);
		this.geometryRangeTriangles = geometryRangeTriangles;
		return this;
	}

	/**
	 * @return the number of triangles of the ranges a big Element is cut into (0: never), see setGeometryRangeTriangles()
	 */
	public int getGeometryRangeTriangles() {
		return geometryRangeTriangles;
	}

	private static String onOff(boolean b) {
		return b ? "ENABLED" : "DISABLED";
	}
	
	public String toString() {
		return "Render Context" + (frozen ? " (immutable)" : "") + ":\n"
				+ "* Rendering type:        " + renderingType + "\n"
				+ "* Rendering lines:       " + onOff(renderingLines) + "\n"
				+ "* Display landmark:      " + onOff(displayLandmark) + "\n"
				+ "* Display normals:       " + onOff(displayNormals) + "\n"
				+ "* Display light vectors: " + onOff(displayLight) + "\n"
				+ "* Backface culling:      " + onOff(backfaceCulling) + "\n"
				+ "* Texture processing:    " + onOff(textureProcessing) + "\n"
				+ "* Shadowing:             " + onOff(shadowing) + "\n"
				+ "* Light glow:            " + onOff(lightGlow) + (lightGlowMode == null ? "" : " (forced mode: " + lightGlowMode + ")") + "\n"
				+ "* Atmosphere:           " + onOff(atmosphere) + "\n"
				+ "* Mipmapping:           " + onOff(mipmapping) + "\n"
				+ "* Edges:                 " + (edgeAngle > 0 ? "sharp above " + edgeAngle + " degrees, borders, silhouettes" : "every edge") + (edgeColor != null ? ", " + edgeColor : "") + "\n"
				+ "* Reflections:           " + onOff(reflections) + (reflections ? ", Fresnel " + onOff(fresnel) : "") + "\n"
				+ "* Light shafts:          " + (lightShafts == null ? "per light" : onOff(lightShafts)) + "\n"
				+ "* Monochrome color:      " + (monochromeColor == null ? "World background" : monochromeColor) + "\n"
				+ "* Render threads:        " + (renderThreads == RENDER_THREADS_AUTO ? "one per processor" : renderThreads) + "\n"
				+ "* Geometry ranges:       " + (geometryRangeTriangles == 0 ? "no cut" : geometryRangeTriangles + " triangles") + "\n";
	}

}
