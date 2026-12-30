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
package com.aventura.model.light;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.engine.BandRasterizer;
import com.aventura.engine.DepthOnlyConsumer;
import com.aventura.engine.DrawList;
import com.aventura.engine.ElementBatches;
import com.aventura.engine.ElementTransform;
import com.aventura.engine.NearPlaneClipper;
import com.aventura.engine.RasterizerStats;
import com.aventura.engine.TriangleRasterizer;
import com.aventura.engine.ViewProjection;
import com.aventura.engine.ZBuffer;
import com.aventura.math.vector.Matrix3;
import com.aventura.math.vector.Matrix4;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.perspective.Perspective;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.world.Element;
import com.aventura.model.world.World;
import com.aventura.model.world.triangle.Triangle;
import com.aventura.tools.tracing.Tracer;
import com.aventura.view.MapView;


/**
 * ShadowingLight is a type of light that can generate Shadows by opposite of other type of Lights e.g. Ambientlight
 * It is also this type of light that can generate "Shaded" light on the surface of World's Elements.
 * The method used for Light calculation is Shadow Mapping hence we will need to have a "Camera Light" that means a Camera corresponding to the Light direction and source
 * For a Directional Light : only a direction, no source (all light rays are parallel in space), the projection should be an Orthographic projection
 * For a Point Light or a Spot Light, a source and a direction is defined. The Camera is located at the source and pointing to the direction of light. A frustum projection
 * is used for the projection.
 * 
 * In this abstract class will be found all the necessary attributes and tools for Shadow generation as the Camera corresponding to the Light
 * the ModelViewProjection projection for this Light (should be Orthographic for a DirectionalLight), the view frustum and the Shadow Map itself.
 *
 * @author Olivier BARRY
 * @since April 2022
 * 
 */
public abstract class ShadowingLight extends Light {
	
	/**
	 * Default shadow map size, in pixels, of the LONGEST side of the map (see setShadowMapSize()).
	 * This is the default of the ShadowingLight types that do not declare their own: a subclass
	 * needing another default declares its own DEFAULT_SHADOW_MAP_SIZE constant and overrides
	 * getDefaultShadowMapSize() (e.g. planned for PointLight, whose cube map will need 6 maps).
	 * The resolution is a fixed number of pixels, independent of the light box's world-space
	 * extent (a fixed ppu would give huge maps for big scenes and tiny ones for small scenes).
	 */
	public static final int DEFAULT_SHADOW_MAP_SIZE = 1000;
	
	/** Smallest accepted shadow map size (pixels). */
	public static final int MIN_SHADOW_MAP_SIZE = 2;
	
	// Parameter for Shadow Mapping "box" definition (used for Light's camera and perspective calculation)
	public static final int SHADOWING_BOX_WORLD = 1; // Use the World's max dimensions to calculate the Light's view box
	public static final int SHADOWING_BOX_VIEWFRUSTUM = 2; // Use the View Frustum to calculate the "box" for this Light's view - Is DEFAULT
	public static final int SHADOWING_BOX_ELEMENT = 3; // Use any Element's max dimensions to calculate the Light's view box
	public static final int SHADOWING_BOX_SPECIFIC = 4; // Use a specific box to calculate the Light's view box

	//protected int shadowingBox_type = SHADOWING_BOX_VIEWFRUSTUM; // Is Default
	protected int shadowingBox_type = SHADOWING_BOX_WORLD; // Is Default
	
	// Fields related to Shadow generation
	protected Camera camera_light; // The corresponding "camera" from Light View's perspective
	protected PerspectiveContext perspectiveCtx_light; // The perspective from the light to generate the shadow map
	// No persistent rasterizer: a TriangleRasterizer is created fresh inside generateShadowMap(),
	// together with a fresh ZBuffer for that pass -- see the comment there for why.

	// Split from the former single ModelViewProjection into its two real roles (see their own
	// Javadoc): viewProjection_light for the per-fragment shadowFactorAt() test, elementTransform_light
	// for building each shadow-map triangle's screen position per Element, just like the main camera.
	// Both are constructed once (in initShadowing(), by each ShadowingLight subclass) since
	// view/projection for a light are fixed for its lifetime -- same immutability the legacy
	// ModelViewProjection already had, just made explicit.
	protected ViewProjection viewProjection_light;
	protected ElementTransform elementTransform_light;

	// View Frustum
	//protected Vector4[][] frustum;
	//protected Vector4 frustumCenter;
	
	// World that can cast shadows with that Light, only needed starting ShadowingLight in the class hierarchy
	World world = null;

	// Element whose bounding box is the area covered by the shadow map, for SHADOWING_BOX_ELEMENT (see setShadowingElement())
	protected Element shadowingElement = null;
	
	// Shadow map size requested through setShadowMapSize(), 0 = use getDefaultShadowMapSize()
	private int shadowMapSize = 0;
	// Filtering of the shadow map lookup, HARD (0 or 1) unless set through setShadowFilter()
	private ShadowFilter shadowFilter = ShadowFilter.HARD;
	protected MapView map; // As an attribute of the (Shadowing)Light, there will be multiple maps if multiple lights

	// Diagnostics for shadow map generation: reuses RasterizerStats (see its Javadoc) to give
	// both lifetime totals and "last generation" deltas -- e.g. getShadowMapStats().getTrianglesThisFrame()
	// tells you how many triangles went into the most recent generateShadowMap(World) call, which is a
	// quick way to spot an empty/all-far shadow map (a very common shadow-mapping bug) while the
	// shadow-calculation rework mentioned in the backlog is still pending.
	protected RasterizerStats shadowMapStats = new RasterizerStats();

	// Keeping the shadow map from one frame to the next (see setStaticShadowCasters()). For each face, the inputs its
	// depth buffer was drawn from (see shadowMapKey()), or null when the buffer must be drawn again.
	private boolean staticShadowCasters = false;
	// Whether this light casts shadows at all (see setCastShadows()): on by default
	protected boolean castShadows = true;
	private final float[][] shadowMapKeys = new float[MAX_SHADOW_MAP_FACES][];
	// Number of shadow map faces drawn and kept since this light was created (diagnostics and tests)
	private long drawnShadowMapFaces = 0;
	private long keptShadowMapFaces = 0;

	// The faces of the closed Elements turned away from the light are not drawn into the map (see setBackFaceCulling())
	private boolean backFaceCulling = true;
	private long culledShadowTriangles = 0;
	// Set by generateShadowMapFace() for the geometry of the face (see prepareShadowMapElement()): the light camera of
	// the face, its direction of propagation (ORTHOGRAPHIC) or its eye (FRUSTUM), in world coordinates
	private boolean faceFrustum;
	private float faceX, faceY, faceZ;
	// The screen of the face and the near plane of its projection (0 if ORTHOGRAPHIC), to leave out the triangles that
	// cover no texel center (see prepareShadowMapTriangles())
	private PerspectiveContext facePerspective;
	private float faceNear;
	// Leaving them out: null to decide for each face (see rejectsSmallTriangles()), TRUE or FALSE to force it (tests)
	private Boolean earlyRejection = null;
	private boolean faceRejects; // The decision for the face being prepared
	// Triangles left out for covering no texel center, and among them those with a row inside the map, for the face being
	// prepared: counted as the rasterizer would have counted them (see RasterizerStats.recordSkipped())
	private final long[] skippedSmall = new long[2];
	private long[] skippedByThread = new long[0];
	// Size of the ranges a big Element is cut into when the geometry stage runs in several threads (see
	// setGeometryRangeTriangles())
	private int geometryRangeTriangles = RenderContext.DEFAULT_GEOMETRY_RANGE_TRIANGLES;

	/**
	 * Size of the ranges of triangles a big Element is cut into for the geometry stage of the shadow maps, when it runs in
	 * several threads: the same as RenderContext.setGeometryRangeTriangles(), which the RenderEngine passes on to its
	 * lights. 0 to never cut an Element.
	 * @since Dec 2026
	 */
	public void setGeometryRangeTriangles(int geometryRangeTriangles) {
		this.geometryRangeTriangles = Math.max(0, geometryRangeTriangles);
	}

	/**
	 * To compare the images and the statistics with and without the early rejection of the triangles covering no texel center
	 * (tests): TRUE to always leave them out, FALSE never, null (the default) to leave them out when it pays.
	 */
	void setEarlyRejection(Boolean earlyRejection) {
		this.earlyRejection = earlyRejection;
	}

	/** @return the triangles left out for covering no texel center when the last face was prepared (tests) */
	long skippedSmallTriangles() {
		return skippedSmall[0];
	}

	/**
	 * Does the early rejection pay for this face? Testing a triangle costs about as much as the rasterizer's own test, which
	 * it makes useless for the triangles it leaves out and a loss for the others: it pays when many of them cover no
	 * texel center, that is when the triangles are not larger than the texels. With fewer than one triangle for two texels
	 * of the map, nearly all of them are larger (a 2,048 x 2,048 map shows a million triangles of a model one by one), and
	 * nothing is tested.
	 */
	private boolean rejectsSmallTriangles(World world, int halfWidth, int halfHeight) {
		if (earlyRejection != null) return earlyRejection;
		long texels = (2L * halfWidth + 1) * (2L * halfHeight + 1);
		long triangles = 0;
		for (int i = 0; i < world.getElements().size(); i++) {
			triangles += countTriangles(world.getElement(i));
		}
		return 2 * triangles >= texels;
	}

	private static long countTriangles(Element e) {
		long n = e.getNbTriangles();
		if (!e.isLeaf()) {
			for (int i = 0; i < e.getSubElements().size(); i++) {
				n += countTriangles(e.getSubElements().get(i));
			}
		}
		return n;
	}

	// Anti-acne depth bias, expressed as a WORLD-space distance (a physically meaningful depth
	// tolerance, independent of how tight or loose this light's box happens to be) rather than a
	// fixed slice of the [0,1] NDC depth range. A fixed NDC epsilon (the legacy "10*EPSILON")
	// implicitly means a much SMALLER world-space bias for a tight-fit box than for a loose one
	// (world bias = ndcEpsilon * (far-near)) -- which is exactly what turned invisible once the
	// box calculation in DirectionalLight.initShadowing() started producing a tight-fit depth
	// range instead of the old, much deeper, arbitrary one: the same "10*EPSILON" that used to be
	// enough stopped being enough, producing self-shadowing acne on grazing-angle surfaces (e.g.
	// this class's flat Trellis floor under a near-horizontal DirectionalLight).
	protected static final float SHADOW_BIAS_WORLD = 0.02f;

	// Slope scaling: the depth-quantization error a fixed world bias needs to absorb grows
	// roughly as 1/dotNL as the surface tilts away from facing the light (dotNL -> 0 at a
	// grazing angle) -- a bias tuned for a well-lit surface (dotNL close to 1) can still be too
	// small for a much more grazing one, even one that doesn't look extreme (e.g. dotNL ~ 0.4,
	// ~66 degrees off the normal, already needed noticeably more bias than dotNL ~ 0.67 in
	// testing). shadowFactorAt() now divides the base bias by max(dotNL, DOT_NL_FLOOR) instead of
	// using one fixed value for every angle. DOT_NL_FLOOR caps this scaling at near-grazing
	// incidence (dotNL -> 0 would otherwise blow the bias up to infinity); hardcoded for now, see
	// backlog note about grouping this with SHADOW_BIAS_WORLD and other hardcoded tuning
	// constants once we revisit making them configurable.
	protected static final float DOT_NL_FLOOR = 0.1f;

	// Soft shadows: below this determinant (in texels), the receiving surface is seen too edge-on from the
	// light to measure its depth gradient (see shadowFactorAt()), and a wider bias is used instead
	protected static final float MIN_PLANE_DETERMINANT = 0.05f;

	// Soft shadows: the correction of the depth of a texel by the plane of the receiving surface is limited to this multiple
	// of the bias. Beyond the edge of a small surface (sill, ledge), the plane no longer exists: its extension would make
	// the neighbor texels look like occluders and the lit surface speckled.
	protected static final float PCF_MAX_PLANE_OFFSET = 2f;

	// Minimum base bias as a fraction of the world size of one shadow map texel (see generateShadowMap())
	protected static final float SHADOW_BIAS_TEXEL_FACTOR = 0.5f;

	// Base bias, BEFORE the per-fragment slope scaling above is applied, in whichever unit this
	// light's shadow map stores its depth in: for an orthographic light (DirectionalLight), the
	// map stores a [0,1]-normalized depth, so this is SHADOW_BIAS_WORLD converted using this
	// light's CURRENT (far-near) depth range; for a frustum light (Spot/Point, once their shadow
	// maps exist), the map stores the LINEAR view-space depth W directly (world units already),
	// so this stays a plain world-space distance -- see generateShadowMap()'s frustum branch.
	// (Re)computed once per generateShadowMap(World) call (perspectiveCtx_light is only valid
	// after initShadowing() has run), then reused -- with a different slope factor each time --
	// by every shadowFactorAt() call for that frame.
	protected float shadowBiasBase = 0f;
	
	// Default constructor
	public ShadowingLight() {
		if (Tracer.function) Tracer.traceFunction(this.getClass(), "creating ShadowingLight without any parameters.");
		// Nothing else to do here, most of the initialization is done by initShadowing, triggered when needed by RenderEngine (only when shadowing is activated)
	}
		
	/**
	 * Default constructor with intensity
	 * @param intensity
	 */
	public ShadowingLight(float intensity) {
		if (Tracer.function) Tracer.traceFunction(this.getClass(), "creating ShadowingLight. Intensity : " + intensity);
		this.intensity = intensity;
	}

	/**
	 * Constructor with specification of the ShodowingBox type (see constants)
	 * @param shadowingBox_type
	 */
	public ShadowingLight(int shadowingBox_type) {
		if (Tracer.function) Tracer.traceFunction(this.getClass(), "creating ShadowingLight. ShadowingBox type : "+toStringShadowingBoxType(shadowingBox_type));
		this.shadowingBox_type = shadowingBox_type;
	}

	/**
	 * Default constructor with intensity
	 * @param intensity
	 */
	public ShadowingLight(float intensity, int shadowingBox_type) {
		if (Tracer.function) Tracer.traceFunction(this.getClass(), "creating ShadowingLight. Intensity : " + intensity + ", ShadowingBox type : "+toStringShadowingBoxType(shadowingBox_type));
		this.intensity = intensity;
		this.shadowingBox_type = shadowingBox_type;
	}


	/**
	 * Constructor + Link to the World : to be used when ShadowingBox is of type SHADOWING_BOX_WORLD
	 * @param shadowingBox_type
	 * @param world the World to be used as shadowing box to calculate the shadow map and its perspective
	 */
	public ShadowingLight(int shadowingBox_type, World world) {
		if (Tracer.function) Tracer.traceFunction(this.getClass(), "creating ShadowingLight. ShadowingBox type : "+toStringShadowingBoxType(shadowingBox_type) + " + World");
		this.shadowingBox_type = shadowingBox_type;
		this.world = world;
	}

	/**
	 * Generic constructor with specification of the ShodowingBox type (see constants) and intensity of the Light
	 * @param shadowingBox_type
	 * @param intensity
	 */
	public ShadowingLight(int shadowingBox_type, float intensity) {
		if (Tracer.function) Tracer.traceFunction(this.getClass(), "creating ShadowingLight. ShadowingBox type : "+toStringShadowingBoxType(shadowingBox_type) + " Intensity : " + intensity);
		this.shadowingBox_type = shadowingBox_type;
		this.intensity = intensity;
	}
	
	/**
	 * Generic Constructor + Link to the World : to be used when ShadowingBox is of type SHADOWING_BOX_WORLD
	 * @param shadowingBox_type
	 * @param intensity
	 * @param world the World to be used as shadowing box to calculate the shadow map and its perspective
	 */
	public ShadowingLight(int shadowingBox_type, float intensity, World world) {
		if (Tracer.function) Tracer.traceFunction(this.getClass(), "creating ShadowingLight. ShadowingBox type : " + toStringShadowingBoxType(shadowingBox_type)+" Intensity : " + intensity + " + World");
		this.shadowingBox_type = shadowingBox_type;
		this.intensity = intensity;
		this.world = world;
	}
	
	public ShadowingLight(float intensity, World world) {
		this.intensity = intensity;
		this.world = world;
	}
	
	public abstract void initShadowing(Perspective perspective, Camera camera_view);
	
	public abstract void initShadowing(Perspective perspective, Camera camera_view, World world);
	
	//public abstract void calculateCameraLight(Perspective perspective, Camera camera_view); 
	
	/**
	 * Generates the shadow map(s) for this light against the given world. For a light with a
	 * single shadow camera (DirectionalLight, SpotLight) this fills in the single
	 * camera_light/perspectiveCtx_light/viewProjection_light/elementTransform_light/map/
	 * shadowBiasBase fields below, via generateShadowMapFace() -- the parameterized core this
	 * method and PointLight's six-face override both call (see that method's Javadoc; the
	 * extraction is phase 5's refactor, with no behavior change for Directional/Spot).
	 * Rasterized by the calling thread alone: see generateShadowMap(World, BandRasterizer).
	 * @param world
	 */
	public final void generateShadowMap(World world) {
		generateShadowMap(world, null);
	}

	/**
	 * Same as generateShadowMap(World), the rasterization of the map being shared between the threads of bands (by
	 * bands of rows of the map, see BandRasterizer), which gives exactly the same map. This is the method the
	 * subclasses override.
	 *
	 * @param world the world casting the shadows
	 * @param bands the threads of the rasterization (the ones of the RenderEngine), or null to rasterize in the
	 *              calling thread alone
	 */
	public void generateShadowMap(World world, BandRasterizer bands) {
		generateSingleShadowMap(world, bands);
	}

	/**
	 * The actual single-map generation body (DirectionalLight, SpotLight): package-visible via
	 * "final" rather than inlined directly into generateShadowMap(World) above, so that a
	 * ShadowingLight subclass whose OWN superclass is not ShadowingLight directly -- namely
	 * SpotLight, whose superclass PointLight overrides generateShadowMap(World, BandRasterizer) for its own
	 * six-face cube map -- can still reach this exact, unmodified single-map behavior by calling
	 * this method from its own override, instead of inheriting PointLight's cube-map one (see
	 * SpotLight.generateShadowMap(World, BandRasterizer) for why that override is necessary). "final" because no
	 * subclass has a reason to further customize the single-map algorithm itself -- only whether to
	 * use it at all (PointLight does not).
	 */
	protected final void generateSingleShadowMap(World world, BandRasterizer bands) {

		// A light whose initShadowing() does not (yet) set up its light camera/perspective/projection
		// has no shadow map to generate: leave the map null, which shadowFactorAt() reads as "fully lit".
		// (This is the case of PointLight and SpotLight until their shadow maps are implemented; before
		// this guard, asking for shadows with such a light raised a NullPointerException below.)
		if (perspectiveCtx_light == null || viewProjection_light == null || elementTransform_light == null) {
			if (Tracer.info) Tracer.traceInfo(this.getClass(), "No shadow map generated: this light does not support shadowing yet.");
			this.map = null;
			return;
		}

		ShadowMapFace face = generateShadowMapFace(world, camera_light, perspectiveCtx_light, viewProjection_light, elementTransform_light, 0, bands);
		this.map = face.map;
		this.shadowBiasBase = face.shadowBiasBase;

		// Diagnostics: each triangle was recorded by generateShadowMapFace(); snapshot this
		// generation's deltas.
		shadowMapStats.endFrame();
	}

	public RasterizerStats getShadowMapStats() {
		return shadowMapStats;
	}

	/**
	 * Result of generating one shadow map "face": the filled-in depth map and the base anti-acne
	 * bias to use when sampling it (see shadowBiasBase's Javadoc). Introduced in phase 5
	 * (PointLight's six-face cube map) so that generateShadowMapFace() can hand back a fresh
	 * map+bias pair without writing into this class's single camera_light/.../shadowBiasBase
	 * fields -- those stay exactly as before for DirectionalLight/SpotLight (see
	 * generateShadowMap(World) above), while PointLight keeps its own six-element arrays instead.
	 */
	protected static final class ShadowMapFace {
		protected final MapView map;
		protected final float shadowBiasBase;
		protected ShadowMapFace(MapView map, float shadowBiasBase) {
			this.map = map;
			this.shadowBiasBase = shadowBiasBase;
		}
	}

	/**
	 * Generates ONE shadow map by rasterizing world's elements, depth-only, from the given
	 * camera/perspective/view-projection/element-transform -- the parameterized core extracted
	 * from the former (single-map) generateShadowMap(World) body, so that:
	 * - generateShadowMap(World) above calls it once, with this light's own single
	 *   camera_light/perspectiveCtx_light/viewProjection_light/elementTransform_light (Directional, Spot);
	 * - PointLight.generateShadowMap(World, BandRasterizer) calls it up to six times, once per cube face, with
	 *   that face's own camera/perspective/view-projection/element-transform.
	 * Behavior, bias formula and diagnostics (shadowMapStats) are exactly the ones already proven
	 * in phases 2-4 -- only the source of the camera/perspective/etc. moved from "this light's
	 * fields" to explicit parameters. Does NOT call shadowMapStats.endFrame(): the caller does
	 * that once, after every face it needs has been generated (so a six-face PointLight reports
	 * one frame's totals across all of its faces, not six separate "frames").
	 */
	protected ShadowMapFace generateShadowMapFace(World world, Camera camera, PerspectiveContext perspectiveCtx,
			ViewProjection viewProjection, ElementTransform elementTransform) {
		return generateShadowMapFace(world, camera, perspectiveCtx, viewProjection, elementTransform, 0, null);
	}

	/**
	 * Same as generateShadowMapFace(World, Camera, PerspectiveContext, ViewProjection, ElementTransform), for the
	 * face of index faceIndex (0 for a single map, 0 to 5 for the faces of a PointLight's cube map): the depth buffer
	 * of each face is kept from one frame to the next (see reusableShadowBuffer()).
	 *
	 * Two stages, like the main pass of the RenderEngine (performance audit D9): the geometry stage transforms all
	 * the Elements and lists the triangles of the light's frustum (depthList), then the rasterization stage draws
	 * them, in the same order, by the threads of bands if any (BandRasterizer), or by the calling thread.
	 *
	 * @param bands the threads of the rasterization, or null to rasterize in the calling thread alone
	 */
	protected ShadowMapFace generateShadowMapFace(World world, Camera camera, PerspectiveContext perspectiveCtx,
			ViewProjection viewProjection, ElementTransform elementTransform, int faceIndex, BandRasterizer bands) {

		// The ZBuffer of this face is reused from the previous frame and cleared (performance audit N4), so the
		// shadow map never carries over stale depth from a previous frame; a new one is allocated only for the
		// first frame or when the size of the map changes. The TriangleRasterizer is cheap and rebuilt.
		// Map size from this face's perspective context: width x height pixels, possibly
		// rectangular (see setShadowMapSize()). The ZBuffer covers the centered screen space
		// [-half, half] on each axis, hence 2*half+1 cells (same convention as the main pass in
		// RenderEngine) -- the former width = 2*half allocation made the last column and row
		// (x = +half, y = +half, accepted by TriangleRasterizer) fall out of the buffer.
		int halfWidth = perspectiveCtx.getPixelHalfWidth();
		int halfHeight = perspectiveCtx.getPixelHalfHeight();
		Perspective lightPerspective = perspectiveCtx.getPerspective();
		boolean frustum = perspectiveCtx.getPerspectiveType() == PerspectiveType.FRUSTUM;
		// Orthographic projections in this engine always normalize NDC depth to [0, 1] (see
		// OrthographicProjection's matrix -- z_ndc = 0 at near, 1 at far, regardless of the actual
		// near/far world-space values chosen). A small margin above 1.0 guards against a fragment
		// exactly at the box's far corner (z_ndc mathematically == 1.0) failing the depth test
		// (z <= stored) purely from floating-point rounding.
		// Frustum projections (Spot, Point) store the LINEAR view-space depth W instead of a
		// normalized NDC z (see shadowFactorAt() below, and the pipeline-generalization table in
		// the audit doc): "far" is then simply this face's far plane distance, with the same
		// small relative margin.
		final float SHADOW_MAP_FAR_VALUE = frustum ? lightPerspective.getFar() * (1.0f + 1e-4f) : 1.0f + 1e-4f;
		// See SHADOW_BIAS_WORLD's Javadoc: converts the fixed world-space bias into this frame's
		// depth units. Orthographic stores a [0,1]-normalized depth, so dividing by the (far-near)
		// depth range turns the world-space bias into that same normalized unit. Frustum stores the
		// linear W directly (already world units), so the bias is used as-is -- see
		// shadowBiasBase's Javadoc. This is the BASE bias only -- shadowFactorAt() further scales it
		// per-fragment by the surface's slope relative to this light (see DOT_NL_FLOOR's Javadoc).
		// The base world bias also grows with the size of a texel (world size covered by one shadow
		// map pixel): with a coarse map the depth of a tilted surface varies within one texel by
		// more than a fixed bias, which produces acne. lightPerspective.getWidth()/getHeight() are
		// the NEAR-plane extent for a frustum, so this measures the texel at its smallest (nearest
		// the light); a texel covers proportionally more world space further away, which
		// shadowFactorAt() does not compensate for.
		float texelWorldSize = Math.max(lightPerspective.getWidth() / perspectiveCtx.getPixelWidth(),
				lightPerspective.getHeight() / perspectiveCtx.getPixelHeight());
		float worldBias = Math.max(SHADOW_BIAS_WORLD, SHADOW_BIAS_TEXEL_FACTOR * texelWorldSize);
		float faceBiasBase;
		if (frustum) {
			faceBiasBase = worldBias;
		} else {
			float depthRange = lightPerspective.getDepth();
			faceBiasBase = depthRange > 0 ? worldBias / depthRange : worldBias;
		}

		// Recompute this face's View*Projection from its camera's CURRENT state, in case the light
		// itself moved since the last generation (same reasoning as RenderEngine.render()'s
		// viewProjection.refresh() call -- see ViewProjection's Javadoc). Cheap; done once per
		// generation regardless of whether this light actually moved.
		viewProjection.refresh();

		// The map of the previous frame is kept when nothing it was drawn from has changed (performance audit R9): the
		// shadow casters, that the application declares static (setStaticShadowCasters()), and the projection and the
		// size of this face, compared here. A moving camera changes neither.
		float[] key = shadowMapKey(viewProjection, halfWidth, halfHeight, SHADOW_MAP_FAR_VALUE);
		if (staticShadowCasters && shadowBuffers[faceIndex] != null && Arrays.equals(key, shadowMapKeys[faceIndex])) {
			keptShadowMapFaces++;
			return new ShadowMapFace(shadowBuffers[faceIndex].getMapView(), faceBiasBase);
		}

		ZBuffer shadowZBuffer = reusableShadowBuffer(faceIndex, halfWidth, halfHeight, SHADOW_MAP_FAR_VALUE);
		MapView faceMap = shadowZBuffer.getMapView(); // getMap()/getMap(x,y) keep working exactly as before
		// Only writes the depth of its pixel: one consumer can be shared by all the threads
		DepthOnlyConsumer consumer = new DepthOnlyConsumer(shadowZBuffer);

		// Geometry stage: for each element of the world, list the triangles to rasterize. The faces turned away from the
		// light are told by the direction the light propagates in (ORTHOGRAPHIC) or by the position of the light (FRUSTUM)
		faceFrustum = frustum;
		facePerspective = perspectiveCtx;
		faceNear = frustum ? lightPerspective.getNear() : 0f;
		faceRejects = rejectsSmallTriangles(world, halfWidth, halfHeight);
		skippedSmall[0] = skippedSmall[1] = 0;
		Vector4 lightVector = frustum ? camera.getEye() : camera.getForward();
		faceX = lightVector.getX();
		faceY = lightVector.getY();
		faceZ = lightVector.getZ();
		if (bands != null && bands.getThreads() > 1) {
			prepareShadowMapElements(world, viewProjection, bands);
		} else {
			for (int i=0; i<world.getElements().size(); i++) {
				Element e = world.getElement(i);
				prepareShadowMapElement(e, elementTransform); // First model Matrix is the IDENTITY Matrix (to allow recursive calls)
			}
		}

		shadowMapStats.recordSkipped((int) skippedSmall[0], (int) skippedSmall[1]); // Counted as the rasterizer would have counted them

		// Rasterization stage
		float near = frustum ? perspectiveCtx.getPerspective().getNear() : 0f;
		if (bands != null && bands.getThreads() > 1) {
			bands.rasterize(depthList, perspectiveCtx, shadowZBuffer,
					(command, rasterizer) -> rasterizeDepth(command.getTriangle(), rasterizer, consumer, frustum, near), shadowMapStats);
		} else {
			TriangleRasterizer rasterizer = new TriangleRasterizer(perspectiveCtx, shadowZBuffer);
			for (int i = 0; i < depthList.size(); i++) {
				// Counters reset per triangle so that recordTriangle() gets THIS triangle's counts
				// (same pattern as the main render pass in RenderEngine).
				rasterizer.resetStats();
				rasterizeDepth(depthList.get(i).getTriangle(), rasterizer, consumer, frustum, near);
				shadowMapStats.recordTriangle(rasterizer.getRasterizedLines(), rasterizer.getRenderedPixels(), rasterizer.getDiscardedPixels());
			}
		}
		depthList.clear();

		shadowMapKeys[faceIndex] = key; // The inputs of the map now in the buffer of this face
		drawnShadowMapFaces++;
		return new ShadowMapFace(faceMap, faceBiasBase);
	}

	/**
	 * The inputs of the shadow map of a face, the shadow casters apart: the 16 coefficients of its View * Projection
	 * matrix, which hold the position or the direction of the light, the box it covers and the projection, then the
	 * size of the map and its far value. Two maps drawn from equal keys and the same casters are the same.
	 */
	private static float[] shadowMapKey(ViewProjection viewProjection, int halfWidth, int halfHeight, float farValue) {
		Matrix4 matrix = viewProjection.getMatrix();
		float[] key = new float[19];
		for (int i = 0; i < 4; i++) {
			for (int j = 0; j < 4; j++) {
				key[4 * i + j] = matrix.get(i, j);
			}
		}
		key[16] = halfWidth;
		key[17] = halfHeight;
		key[18] = farValue;
		return key;
	}

	/** Maximum number of shadow maps of one light (the 6 faces of a PointLight's cube map) */
	protected static final int MAX_SHADOW_MAP_FACES = 6;

	// The depth buffer of each face, kept from one frame to the next (see reusableShadowBuffer())
	private final ZBuffer[] shadowBuffers = new ZBuffer[MAX_SHADOW_MAP_FACES];

	/**
	 * The depth buffer of the face of index faceIndex, cleared to farValue: the one of the previous frame when it has
	 * the same size, otherwise a new one (performance audit N4: a 2000 x 2000 shadow map is a 16 MB array, it used to
	 * be allocated at every frame, and 6 of them for a PointLight).
	 *
	 * Consequence: the MapView returned by getMap() (and PointLight.getFaceMap()) is the same object from one frame
	 * to the next, overwritten by each new generation. Copy it (new MapView(map)) to keep the map of a given frame.
	 */
	private ZBuffer reusableShadowBuffer(int faceIndex, int halfWidth, int halfHeight, float farValue) {
		int width = 2 * halfWidth + 1, height = 2 * halfHeight + 1;
		ZBuffer buffer = shadowBuffers[faceIndex];
		if (buffer == null || buffer.getWidth() != width || buffer.getHeight() != height) {
			buffer = new ZBuffer(width, height, halfWidth, halfHeight, farValue); // The constructor clears it
			shadowBuffers[faceIndex] = buffer;
		} else {
			buffer.clear(farValue);
		}
		return buffer;
	}

	// The triangles of the shadow map being generated, from the geometry stage to the rasterization stage of
	// generateShadowMapFace() (reused from one face and one frame to the next, see DrawList)
	private final DrawList depthList = new DrawList();
	// The geometry stage in several threads (see prepareShadowMapElements()): the batches of Elements, the list of each
	// batch, and the number of triangles culled by each thread
	private final ElementBatches<Void> batches = new ElementBatches<Void>();
	private final ArrayList<DrawList> batchLists = new ArrayList<DrawList>();
	private long[] culledByThread = new long[0];

	/**
	 * Geometry stage of one shadow map face, shared between the threads (performance audit MT5): the tree of the
	 * Elements is cut into batches (see ElementBatches), each prepared by a thread into its own list, with an
	 * ElementTransform of its own; the lists are then moved into depthList in the order of the batches, which gives the
	 * same list as in one thread. The fields of the face (faceFrustum, faceX...) are only read.
	 */
	private void prepareShadowMapElements(World world, ViewProjection viewProjection, BandRasterizer bands) {
		int threads = bands.getThreads();
		batches.cut(world.getElements(), null, threads, null, geometryRangeTriangles);
		while (batchLists.size() < batches.size()) batchLists.add(new DrawList());
		ElementTransform[] transforms = new ElementTransform[threads];
		for (int i = 0; i < threads; i++) {
			transforms[i] = new ElementTransform(viewProjection);
		}
		if (culledByThread.length != threads) culledByThread = new long[threads];
		Arrays.fill(culledByThread, 0);
		if (skippedByThread.length != 2 * threads) skippedByThread = new long[2 * threads];
		Arrays.fill(skippedByThread, 0);

		// The vertices of the Elements cut into ranges of triangles, projected first by ranges of vertices: a range of
		// triangles reads the projected positions of vertices that another range may own (see RenderEngine.prepareWorld())
		List<Element> ranged = batches.rangedElements();
		if (!ranged.isEmpty()) {
			int range = geometryRangeTriangles;
			ArrayList<int[]> tasks = new ArrayList<int[]>();
			for (int i = 0; i < ranged.size(); i++) {
				for (int first = 0; first < ranged.get(i).getNbVertices(); first += range) {
					tasks.add(new int[] { i, first, Math.min(ranged.get(i).getNbVertices(), first + range) });
				}
			}
			bands.runEach(tasks.size(), (worker, t) -> {
				int[] task = tasks.get(t);
				Element e = ranged.get(task[0]);
				transforms[worker].setModel(e.getTransformation(), false);
				for (int v = task[1]; v < task[2]; v++) {
					transforms[worker].transformVertex(e.getVertex(v), false);
				}
			});
		}

		bands.runEach(batches.size(), (worker, b) -> {
			ElementBatches.Batch<Void> batch = batches.get(b);
			long[] skipped = new long[2];
			if (batch.isRange()) {
				culledByThread[worker] += prepareShadowMapTriangles(batch.element, batchLists.get(b), batch.firstTriangle, batch.endTriangle, skipped);
			} else {
				culledByThread[worker] += prepareShadowMapElement(batch.element, transforms[worker], batchLists.get(b), batch.withSubElements, skipped);
			}
			skippedByThread[2 * worker] += skipped[0];
			skippedByThread[2 * worker + 1] += skipped[1];
		});

		depthList.moveFrom(batchLists, batches.size(), bands);
		batches.clear(); // Releases the Elements
		for (long culled : culledByThread) culledShadowTriangles += culled;
		for (int i = 0; i < threads; i++) {
			skippedSmall[0] += skippedByThread[2 * i];
			skippedSmall[1] += skippedByThread[2 * i + 1];
		}
	}

	/**
	 * Geometry stage of ONE shadow map face, for an Element and its sub-Elements recursively: transforms them
	 * through elementTransform and adds each Triangle in the light's frustum to depthList. Extracted (phase 5) so
	 * that the single-map path and PointLight's six-face path share it, each with their own elementTransform -- see
	 * generateShadowMapFace().
	 *
	 * The projected positions are kept in the vertices until the rasterization stage, so a vertex must belong to the
	 * Element of its triangle (same rule as the main pass, see RenderEngine.prepare()).
	 */
	protected void prepareShadowMapElement(Element e, ElementTransform elementTransform) {
		culledShadowTriangles += prepareShadowMapElement(e, elementTransform, depthList, true, skippedSmall);
	}

	/**
	 * Same as prepareShadowMapElement(Element, ElementTransform), into the given list, with the sub-Elements or not (a
	 * batch, see prepareShadowMapElements()).
	 *
	 * @return the number of triangles left out as turned away from the light (see setBackFaceCulling())
	 */
	private long prepareShadowMapElement(Element e, ElementTransform elementTransform, DrawList list, boolean withSubElements, long[] skipped) {

		// Single call replaces the legacy setModel()+calculateMVPMatrix() pair -- withNormals=false
		// since shadow map generation never needs normals (matches the legacy behavior, which
		// never called calculateNormalMatrix() for mvp_light either).
		elementTransform.setModel(e.getTransformation(), false);

		// Calculate projection for all vertices of this Element
		elementTransform.transformElement(e, false); // Calculate prj_pos of each vertex of this Element

		long culled = prepareShadowMapTriangles(e, list, 0, e.getNbTriangles(), skipped);

		// Do a recursive call for SubElements
		if (withSubElements && !e.isLeaf()) {
			for (int i=0; i<e.getSubElements().size(); i++) {
				culled += prepareShadowMapElement(e.getSubElements().get(i), elementTransform, list, true, skipped);
			}
		}
		return culled;
	}

	/**
	 * Lists the triangles of e from first (inclusive) to end (exclusive), whose vertices are already projected, that the
	 * map has to draw: those in the view frustum of the light, but the faces turned away from it (see setBackFaceCulling())
	 * and the triangles that cover no texel center. Those draw nothing, so they are left out of the list before they pay for
	 * a command and a place in a band; they are counted as the rasterizer would have counted them (see
	 * RasterizerStats.recordSkipped(): the images and the counters do not change).
	 *
	 * @param skipped receives the number of triangles left out for covering no texel center, and among them how many have a
	 *                row inside the map
	 * @return the number of triangles left out as turned away from the light
	 */
	private long prepareShadowMapTriangles(Element e, DrawList list, int first, int end, long[] skipped) {
		long culled = 0;

		// The light in the coordinates of the Element, to tell its faces turned away from it (see facesAwayFromLight())
		float[] light = backFaceCulling && e.isClosed() ? lightInModel(e.getTransformation()) : null;

		// List each Triangle to rasterize
		for (int j = first; j < end; j++) {
			Triangle t = e.getTriangle(j);
			// Scissor test: only shadow-map triangles at least partially in the View Frustum
			if (t.isInViewFrustum()) {
				if (light != null && facesAwayFromLight(t, light)) {
					culled++;
				} else if (faceRejects && coversNoTexelCenter(t, skipped)) {
					// Counted, not listed
				} else {
					list.next(DrawList.Kind.DEPTH, t);
				}
			}
		}
		return culled;
	}

	/**
	 * The test of TriangleRasterizer.rowsWithoutPixelCenter() on the map of the face (a triangle that the near plane cuts
	 * has no meaningful projection: it is left to the rasterizer).
	 *
	 * @return true if the triangle covers no texel center, and was counted in skipped
	 */
	private boolean coversNoTexelCenter(Triangle t, long[] skipped) {
		if (faceFrustum && !NearPlaneClipper.isInFront(t.getV1(), t.getV2(), t.getV3(), faceNear)) return false;
		int rows = TriangleRasterizer.rowsWithoutPixelCenter(t.getV1(), t.getV2(), t.getV3(), facePerspective);
		if (rows < 0) return false;
		skipped[0]++;
		if (rows > 0) skipped[1]++;
		return true;
	}

	/**
	 * The light of the current face (faceX, faceY, faceZ) in the coordinates of an Element whose Model matrix is given:
	 * its direction of propagation for an ORTHOGRAPHIC light, its position for a FRUSTUM one, plus a flag (1 for a
	 * position) in the 4th cell. Testing the faces in the coordinates of the Element needs no normal to transform: a
	 * normal n of the model becomes M^-T n in the world, and (M^-T n) . d = n . (M^-1 d). The inverse of the 3x3 part of
	 * M is cofactors^T / det; the translation of M only applies to a position.
	 *
	 * @return the light in the coordinates of the model, or null if M has no inverse (a flattening: no culling)
	 */
	private float[] lightInModel(Matrix4 model) {
		Matrix3 m3 = model.getMatrix3();
		float det = m3.determinant();
		if (det == 0) return null;
		Matrix3 inverse = m3.cofactors().transpose().times(1 / det);
		Vector3 v = faceFrustum
				? new Vector3(faceX - model.get(0, 3), faceY - model.get(1, 3), faceZ - model.get(2, 3)) // The light, from the origin of the model
				: new Vector3(faceX, faceY, faceZ);
		Vector3 m = inverse.times(v);
		return new float[] { m.getX(), m.getY(), m.getZ(), faceFrustum ? 1 : 0 };
	}

	/**
	 * Is this face of a closed Element turned away from the light? Then a face of the same Element that faces the light
	 * is in front of it, nearer to the light, and the map keeps that one's depth anyway: it can be left out (performance
	 * audit R9), the map does not change. The test is geometric: the normal of the plane of the triangle (the cross
	 * product of two edges), turned to the side of its vertex normals, as the main pass does for its edges (the winding
	 * of the triangles is not reliable in this engine: a Sphere is wound inwards). A face with a normal at triangle level
	 * uses that normal. A face seen exactly edge on is kept.
	 *
	 * @param light the light in the coordinates of the model, see lightInModel()
	 */
	private static boolean facesAwayFromLight(Triangle t, float[] light) {
		Vector4 p1 = t.getV1().getPos(), p2 = t.getV2().getPos(), p3 = t.getV3().getPos();
		float nx, ny, nz;
		if (t.isTriangleNormal() && t.getNormal() != null) {
			nx = t.getNormal().getX();
			ny = t.getNormal().getY();
			nz = t.getNormal().getZ();
		} else {
			float ax = p2.getX() - p1.getX(), ay = p2.getY() - p1.getY(), az = p2.getZ() - p1.getZ();
			float bx = p3.getX() - p1.getX(), by = p3.getY() - p1.getY(), bz = p3.getZ() - p1.getZ();
			nx = ay * bz - az * by;
			ny = az * bx - ax * bz;
			nz = ax * by - ay * bx;
			Vector3 n1 = t.getV1().getNormal(), n2 = t.getV2().getNormal(), n3 = t.getV3().getNormal();
			if (n1 == null || n2 == null || n3 == null) return false; // No side to turn it to: kept
			float side = nx * (n1.getX() + n2.getX() + n3.getX()) + ny * (n1.getY() + n2.getY() + n3.getY()) + nz * (n1.getZ() + n2.getZ() + n3.getZ());
			if (side < 0) {
				nx = -nx;
				ny = -ny;
				nz = -nz;
			}
		}
		// The direction from the light to the face: the propagation of the light, or the face seen from the light
		float dx = light[0], dy = light[1], dz = light[2];
		if (light[3] != 0) {
			dx = p1.getX() - light[0];
			dy = p1.getY() - light[1];
			dz = p1.getZ() - light[2];
		}
		return nx * dx + ny * dy + nz * dz > 0;
	}

	/**
	 * Rasterization of one triangle of a shadow map, depth-only, with the given rasterizer (the one of the calling
	 * thread, possibly restricted to a band of the map). Called by several threads at the same time: it only reads
	 * the triangle, and the consumer only writes the depth of its own pixels.
	 *
	 * Depth-only pass: no normal/world-position interpolation is done at all (see TriangleRasterizer's depth-only
	 * rasterize() overload) -- convenient, since normals aren't even computed for this triangle during shadow map
	 * generation (transformElement(e, false) deliberately skips that).
	 *
	 * Near-plane clipping (phase 3): only meaningful for a Frustum projection -- see NearPlaneClipper's class Javadoc
	 * for why Orthographic (w always 1) never needs it. No-op for DirectionalLight today (always Orthographic),
	 * exercised for Spot (phase 4) and PointLight's six Frustum faces (phase 5).
	 */
	private static void rasterizeDepth(Triangle t, TriangleRasterizer rasterizer, DepthOnlyConsumer consumer, boolean frustum, float near) {
		if (frustum && !NearPlaneClipper.isInFront(t.getV1(), t.getV2(), t.getV3(), near)) {
			for (NearPlaneClipper.ClippedTriangle ct : NearPlaneClipper.clip(
					t.getV1(), t.getV2(), t.getV3(), null, null, null, null, null, null, near)) {
				rasterizer.rasterize(ct.v1, ct.v2, ct.v3, null, null, null, null, null, null, consumer);
			}
		} else if (!rasterizer.coversNoRow(t.getV1(), t.getV2(), t.getV3())) { // Out of the band (or of the map): nothing to do
			rasterizer.rasterize(t, consumer);
		}
	}

	/**
	 * Returns how lit (1) or shadowed (0) a world-space point is according to this light's shadow
	 * map. This is what replaces the old, buggy vertex-level shadow projection/interpolation dance
	 * (VertexLightParam.vl, interpolated per scan line): TriangleRasterizer already interpolates
	 * Fragment.getWorldPosition() correctly in true world space (Model matrix included), so this
	 * method only needs to apply this light's own View*Projection to it -- no separate Model
	 * matrix handling is needed here, which is what the legacy code was missing.
	 *
	 * @param worldPosition world-space position to test (e.g. Fragment.getWorldPosition())
	 * @param normal        world-space surface normal at worldPosition (e.g. Fragment.getNormal()),
	 *                      used to slope-scale the anti-acne bias -- see DOT_NL_FLOOR's Javadoc.
	 * @return 1.0 if fully lit, 0.0 if in shadow, and, with a soft shadow filter (see
	 *         setShadowFilter()), any value in between at the edge of a shadow
	 */
	public float shadowFactorAt(Vector4 worldPosition, Vector3 normal) {
		return shadowFactorAt(worldPosition, normal, getLightVectorAtPoint(worldPosition).dot(normal.normalize()));
	}

	/**
	 * Same as shadowFactorAt(Vector4, Vector3), for a caller that already has the unit normal and its dot product
	 * with the light vector (ShadingConsumer computes them once per pixel): they are not computed again here.
	 * This is the method the subclasses override.
	 *
	 * @param worldPosition world-space position to test
	 * @param unitNormal    world-space surface normal at worldPosition, of length 1
	 * @param dotNL         unitNormal . getLightVectorAtPoint(worldPosition)
	 * @return 1.0 if fully lit, 0.0 if in shadow, and with a soft shadow filter any value in between
	 */
	public float shadowFactorAt(Vector4 worldPosition, Vector3 unitNormal, float dotNL) {
		return singleShadowFactorAt(worldPosition, unitNormal, dotNL);
	}

	/**
	 * The actual single-map sampling body (DirectionalLight, SpotLight) -- see
	 * generateSingleShadowMap()'s Javadoc for why this needs to be its own, non-overridden ("final")
	 * method rather than inlined into shadowFactorAt(Vector4, Vector3) above: SpotLight's own
	 * override calls this directly, to use ShadowingLight's single-map behavior instead of
	 * inheriting PointLight's six-face one.
	 */
	protected final float singleShadowFactorAt(Vector4 worldPosition, Vector3 unitNormal, float dotNL) {

		if (map == null) {
			// No shadow map generated (yet) for this light -- treat as fully lit rather than
			// silently discarding all lighting for every fragment.
			return 1f;
		}

		return shadowFactorAt(map, viewProjection_light, perspectiveCtx_light, shadowBiasBase, worldPosition, unitNormal, dotNL);
	}

	/**
	 * Parameterized core of shadowFactorAt(Vector4, Vector3): samples the given map (as generated
	 * by generateShadowMapFace() from the given viewProjection/perspectiveCtx/shadowBiasBase) at
	 * worldPosition. Extracted (phase 5) so PointLight.shadowFactorAt() can reuse it once it has
	 * picked, via its own face-selection logic, which of its six faces to sample -- see
	 * PointLight.selectFace(). map is assumed non-null: callers check that first (see the
	 * single-map overload above, and PointLight.shadowFactorAt()).
	 */
	protected float shadowFactorAt(MapView map, ViewProjection viewProjection, PerspectiveContext perspectiveCtx,
			float shadowBiasBase, Vector4 worldPosition, Vector3 unitNormal, float dotNL) {

		Vector4 posInLightSpace = viewProjection.project(worldPosition);

		// Orthographic: w is always 1, so x/y/z are already the final coordinates -- no divide
		// needed, and z is the stored (normalized) depth. Frustum: x and y need the perspective
		// divide to land in [-1, 1]; the depth compared against the map is w itself (linear
		// view-space depth), NOT z/w (which would be the non-linear NDC depth) -- see the
		// pipeline-generalization table in the audit doc.
		boolean frustum = perspectiveCtx.getPerspectiveType() == PerspectiveType.FRUSTUM;
		float w = posInLightSpace.getW();
		float xNdc = frustum ? posInLightSpace.getX() / w : posInLightSpace.getX();
		float yNdc = frustum ? posInLightSpace.getY() / w : posInLightSpace.getY();
		float depthValue = frustum ? w : posInLightSpace.getZ();

		// Bounds test: a point projecting outside this light's box/frustum is not something this
		// light (or, for PointLight, this face) can shadow -- treat it as unshadowed by THIS light
		// rather than sampling a repeated edge texel (MapView.getInterpolation() clamps s/t, which
		// would silently borrow whatever depth happens to sit on the map's border). Harmless for
		// DirectionalLight (its orthographic box already encloses the whole scene it was built
		// from). Load-bearing for Spot (its frustum is tighter than the scene) and for PointLight:
		// selectFace() already guarantees worldPosition falls within the chosen face's 90-degree
		// frustum (modulo floating-point at the exact seam -- see selectFace()'s Javadoc), so this
		// branch is not expected to trigger there either, but stays as the same safety net.
		if (xNdc < -1f || xNdc > 1f || yNdc < -1f || yNdc > 1f) {
			return 1f;
		}
		// Same rule along the depth of an orthographic box (normalized depth out of [0, 1]): a point in front of or
		// beyond the box is outside of what this light shadows. It matters when the box does not contain the whole
		// World (see setShadowingElement()): beyond the far plane, the depth of the point would otherwise be compared
		// with the far value of an empty texel, and the point would read as shadowed.
		if (!frustum && (depthValue < 0f || depthValue > 1f)) {
			return 1f;
		}

		// Sample the map where the rasterizer wrote this position. TriangleRasterizer follows the
		// pixel-center convention: centered pixel x holds the depth sampled exactly at the
		// continuous position x = x_ndc * halfWidth, and is stored in buffer cell k = x + halfWidth
		// (see ZBuffer). So continuous position p = x_ndc * halfWidth + halfWidth falls exactly on
		// cell index p, for any sign of x. getInterpolation() takes normalized coordinates s with
		// index = s * width - 0.5, hence s = (p + 0.5) / width. Written per axis since the map may
		// be rectangular (see generateShadowMapFace()).
		int halfWidth = perspectiveCtx.getPixelHalfWidth();
		int halfHeight = perspectiveCtx.getPixelHalfHeight();
		float s = (xNdc * halfWidth + halfWidth + 0.5f) / map.getViewWidth();
		float t = (yNdc * halfHeight + halfHeight + 0.5f) / map.getViewHeight();
		float depth = map.getInterpolation(s, t);

		// Slope-scaled epsilon bias to avoid "shadow acne" (self-shadowing) -- see
		// DOT_NL_FLOOR's Javadoc for why a single fixed bias (shadowBiasBase alone) isn't
		// enough across every incidence angle.
		// (dotNL is given by the caller: unitNormal . light vector)
		float shadowBias = shadowBiasBase / Math.max(dotNL, DOT_NL_FLOOR);

		int radius = shadowFilter.getRadius();
		if (radius == 0) {
			if (depthValue > depth + shadowBias) {
				return 0f;
			}
			return 1f;
		}

		// Percentage-closer filtering (PCF): the fraction of the texels around the sampled position that
		// see the point lit. Only the RESULTS of the depth comparisons are averaged: each texel is
		// compared on its own stored depth (no interpolation of depths), and a comparison result is
		// weighted bilinearly like a depth would be, so that the factor changes smoothly, not by steps
		// of one texel, when the point moves across the map.
		//
		// Written as the sum, over the (2r+1)^2 taps at whole-texel offsets from the sampled position,
		// of one bilinear lookup of comparison results (the 4 texels around the tap); grouped by texel,
		// this is a weight wx(cx) * wy(cy) on each texel of a (2r+2)^2 block, with wx = 1 - fu on the
		// first column, fu on the last, and 1 on the others (fu: fractional part of the position), the
		// total weight being (2r+1)^2.
		//
		// A texel of the block is up to r + 1 texels away from the point, where a tilted surface is
		// deeper (or less deep) than at the point. Comparing the depth of the point with those texels
		// would then make a tilted surface shadow itself (acne). Multiplying the bias to hide it would
		// detach the shadows of the small reliefs (window sills, cornices) from their casters, since
		// the bias would exceed their thickness. Instead, the depth expected at each texel is that of
		// the plane of the receiving surface (receiver plane depth bias): the depth of the point plus
		// the depth gradient of the plane, per texel of the map, times the offset to that texel. The
		// bias of the single test (shadowBias) is then enough, as for hard shadows.
		float u = s * map.getViewWidth() - 0.5f;
		float v = t * map.getViewHeight() - 0.5f;
		float gradX = 0f, gradY = 0f; // depth change per texel along the map axes
		float pcfBias = shadowBias;
		Vector3 n = unitNormal;
		Vector3 helper = Math.abs(n.getZ()) < 0.9f ? Z_AXIS : X_AXIS;
		Vector3 t1 = n.cross(helper).normalize();
		Vector3 t2 = n.cross(t1).normalize();
		// A step of about one texel along each tangent of the plane, in world units at the depth of the point
		Perspective lightPerspective = perspectiveCtx.getPerspective();
		float texelWorld = Math.max(lightPerspective.getWidth() / perspectiveCtx.getPixelWidth(),
				lightPerspective.getHeight() / perspectiveCtx.getPixelHeight());
		float step = frustum ? texelWorld * w / lightPerspective.getNear() : texelWorld;
		Vector4 p1 = posInLightSpace1(viewProjection, worldPosition, t1, step);
		Vector4 p2 = posInLightSpace1(viewProjection, worldPosition, t2, step);
		if (!frustum || (p1.getW() > 0f && p2.getW() > 0f)) {
			float tx1 = ((frustum ? p1.getX() / p1.getW() : p1.getX()) - xNdc) * halfWidth;
			float ty1 = ((frustum ? p1.getY() / p1.getW() : p1.getY()) - yNdc) * halfHeight;
			float tx2 = ((frustum ? p2.getX() / p2.getW() : p2.getX()) - xNdc) * halfWidth;
			float ty2 = ((frustum ? p2.getY() / p2.getW() : p2.getY()) - yNdc) * halfHeight;
			float dd1 = (frustum ? p1.getW() : p1.getZ()) - depthValue;
			float dd2 = (frustum ? p2.getW() : p2.getZ()) - depthValue;
			float det = tx1 * ty2 - ty1 * tx2;
			if (Math.abs(det) > MIN_PLANE_DETERMINANT) {
				gradX = (dd1 * ty2 - ty1 * dd2) / det;
				gradY = (tx1 * dd2 - dd1 * tx2) / det;
			} else {
				// A surface seen edge-on from the light: its depth gradient cannot be measured, the
				// wide bias of the previous version is the fallback
				pcfBias = shadowBias * 2 * (radius + 1);
			}
		}
		float fu = u - (float) Math.floor(u);
		float fv = v - (float) Math.floor(v);
		int x0 = (int) Math.floor(u);
		int y0 = (int) Math.floor(v);
		int maxX = map.getViewWidth() - 1;
		int maxY = map.getViewHeight() - 1;
		float litWeight = 0f;
		for (int j = -radius; j <= radius + 1; j++) {
			float wy = (j == -radius) ? 1f - fv : (j == radius + 1 ? fv : 1f);
			int cy = Math.min(Math.max(y0 + j, 0), maxY);
			for (int i = -radius; i <= radius + 1; i++) {
				float wx = (i == -radius) ? 1f - fu : (i == radius + 1 ? fu : 1f);
				int cx = Math.min(Math.max(x0 + i, 0), maxX);
				// Depth expected at this texel if the surface continues as a plane (receiver plane depth bias)
				float offset = gradX * (x0 + i - u) + gradY * (y0 + j - v);
				float maxOffset = PCF_MAX_PLANE_OFFSET * shadowBias;
				float expected = depthValue + (offset > maxOffset ? maxOffset : (offset < -maxOffset ? -maxOffset : offset));
				if (expected <= map.get(cx, cy) + pcfBias) {
					litWeight += wx * wy;
				}
			}
		}
		int taps = (2 * radius + 1) * (2 * radius + 1);
		return Math.min(litWeight / taps, 1f);
	}

	// Axes used (read only) to build the tangents of the receiving plane in shadowFactorAt(): constants rather than
	// Vector3.zAxis()/xAxis(), which create a new vector at each call, here for each pixel (performance audit A1)
	private static final Vector3 X_AXIS = Vector3.xAxis();
	private static final Vector3 Z_AXIS = Vector3.zAxis();

	/** Light-space position (see ViewProjection.project()) of the world point moved by step along the direction */
	private static Vector4 posInLightSpace1(ViewProjection viewProjection, Vector4 worldPosition, Vector3 direction, float step) {
		return viewProjection.project(new Vector4(worldPosition.getX() + direction.getX() * step, worldPosition.getY() + direction.getY() * step,
				worldPosition.getZ() + direction.getZ() * step, 1f));
	}

	// ------------------------------------------------------------------
	// Shadowing box
	// ------------------------------------------------------------------

	/**
	 * Limits the area covered by the shadow map of this light to the bounding box of an Element (and of its
	 * sub-Elements): the box type of this light becomes SHADOWING_BOX_ELEMENT. The whole resolution of the map is then
	 * spent on that part of the World, e.g. a group of buildings in a landscape that extends to the horizon, instead of
	 * being diluted over the whole World (SHADOWING_BOX_WORLD, the default).
	 *
	 * Only what is inside the box, seen from the light, casts and receives shadows: a point outside of it is lit. The
	 * box is computed again at each frame, in World coordinates, so it follows the Element when it is transformed.
	 * Used by the DirectionalLight (a PointLight and a SpotLight size their maps from their own position and range).
	 * Taken into account from the next rendered frame.
	 *
	 * @param element the Element to cover, which must belong to the rendered World, or null to go back to the whole World
	 *                (SHADOWING_BOX_WORLD)
	 */
	public void setShadowingElement(Element element) {
		this.shadowingElement = element;
		this.shadowingBox_type = element != null ? SHADOWING_BOX_ELEMENT : SHADOWING_BOX_WORLD;
	}

	/**
	 * @return the Element whose bounding box limits the shadow map (see setShadowingElement()), null if none
	 */
	public Element getShadowingElement() {
		return shadowingElement;
	}

	/**
	 * @return the kind of box the shadow map of this light covers: SHADOWING_BOX_WORLD (the default),
	 *         SHADOWING_BOX_ELEMENT (set by setShadowingElement()), or SHADOWING_BOX_VIEWFRUSTUM or
	 *         SHADOWING_BOX_SPECIFIC (given to a constructor; see toStringShadowingBoxType())
	 * @since 3.6
	 */
	public int getShadowingBoxType() {
		return shadowingBox_type;
	}

	// ------------------------------------------------------------------
	// Casting shadows or not
	// ------------------------------------------------------------------

	/**
	 * Makes this light cast shadows, or not. A light that casts no shadow still lights the World, but draws no shadow
	 * map and reads none: it costs only its shading. Useful for the lights that are there to light, not to shadow: the
	 * fill and rim lights of a studio, whose shadows would hardly show, or many small lights. This is how the
	 * GearboxShowcase demo lights the edges of its gears from behind without paying a second shadow pass at each image
	 * (see PERFORMANCE_AUDIT.md, N8).
	 *
	 * Unlike Light.setEnabled(false), the light still lights. On by default: every ShadowingLight casts shadows. Its
	 * shadow map is kept when it is turned off, and drawn again when it is turned back on, the World may have changed.
	 *
	 * @param castShadows false for a light that casts no shadow
	 * @since Dec 2026
	 */
	public void setCastShadows(boolean castShadows) {
		if (castShadows && !this.castShadows) invalidateShadowMap();
		this.castShadows = castShadows;
	}

	/**
	 * @return true if this light casts shadows (see setCastShadows()), the default
	 * @since Dec 2026
	 */
	public boolean isCastShadows() {
		return castShadows;
	}

	/**
	 * Leaves out of the shadow maps the faces of the closed Elements (Element.isClosed()) that are turned away from the
	 * light (performance audit R9). On by default. A closed Element hides its back faces from the light behind its front
	 * faces, which the map keeps anyway, so the map does not change; about half of the faces are not rasterized. An
	 * Element declared closed that is not (a hole, an open side) would lose the shadow of its inside: switch it off to
	 * compare, or declare the Element open.
	 *
	 * @param backFaceCulling false to draw all the faces into the maps, as before December 2026
	 * @since Dec 2026
	 */
	public void setBackFaceCulling(boolean backFaceCulling) {
		if (backFaceCulling != this.backFaceCulling) invalidateShadowMap();
		this.backFaceCulling = backFaceCulling;
	}

	/** @return true if the faces turned away from the light are left out of the maps (see setBackFaceCulling()) */
	public boolean isBackFaceCulling() {
		return backFaceCulling;
	}

	/** @return the number of triangles left out of the maps as turned away from the light, since this light was created */
	public long getCulledShadowTriangles() {
		return culledShadowTriangles;
	}

	// ------------------------------------------------------------------
	// Keeping the shadow map from one frame to the next
	// ------------------------------------------------------------------

	/**
	 * Declares that the shadow casters of this light are static: from one frame to the next, no Element of the World
	 * moves or changes (transformation, vertices, Elements added or removed). The shadow map is then kept from one
	 * frame to the next, and drawn again only when the light changes it: the direction or the position of the light,
	 * the box it covers (setShadowingElement(), or the view frustum with SHADOWING_BOX_VIEWFRUSTUM), the size of the
	 * map. These are compared at each frame, so moving the light needs nothing more; moving the camera does not
	 * redraw the map (except with SHADOWING_BOX_VIEWFRUSTUM, where the box follows the camera).
	 *
	 * The engine cannot see by itself that the casters changed: when the World changes while this is on, call
	 * invalidateShadowMap(), or turn this off while the casters move. Off by default: the map is then drawn at each
	 * frame, which is always right. The rendered images are exactly the same either way; only the time of the
	 * shadow phase changes. The filter of the map (setShadowFilter()) can change freely: it is applied when the map
	 * is read.
	 *
	 * @param staticCasters true if the shadow casters do not change from one frame to the next
	 */
	public void setStaticShadowCasters(boolean staticCasters) {
		this.staticShadowCasters = staticCasters;
		invalidateShadowMap(); // The World may have changed since the last map was drawn
	}

	/**
	 * @return true if the shadow casters of this light are declared static (see setStaticShadowCasters())
	 */
	public boolean isStaticShadowCasters() {
		return staticShadowCasters;
	}

	/**
	 * Draws the shadow map again at the next frame, for a light whose casters are declared static (see
	 * setStaticShadowCasters()): to call after changing the World, e.g. after moving an Element or rebuilding a
	 * landscape. Without effect otherwise.
	 */
	public void invalidateShadowMap() {
		Arrays.fill(shadowMapKeys, null);
	}

	/**
	 * @return the number of shadow map faces drawn since this light was created (one per frame for a single map, up to
	 *         six for the cube map of a PointLight)
	 */
	public long getDrawnShadowMapFaces() {
		return drawnShadowMapFaces;
	}

	/**
	 * @return the number of shadow map faces kept from the previous frame instead of being drawn again, since this
	 *         light was created (see setStaticShadowCasters())
	 */
	public long getKeptShadowMapFaces() {
		return keptShadowMapFaces;
	}

	// ------------------------------------------------------------------
	// Shadow filtering
	// ------------------------------------------------------------------

	/**
	 * Sets how the shadow map of this light is filtered (see ShadowFilter): HARD (the default) gives
	 * sharp shadow edges, PCF_3X3 a penumbra two or three texels wide, at the cost of sixteen texel reads per lookup instead of one bilinear one.
	 * Taken into account from the next rendered frame, and valid for every kind of light, including
	 * the six faces of a PointLight.
	 *
	 * @param filter the filter, not null
	 * @throws IllegalArgumentException if filter is null
	 */
	public void setShadowFilter(ShadowFilter filter) {
		if (filter == null) {
			throw new IllegalArgumentException("Shadow filter must not be null");
		}
		this.shadowFilter = filter;
	}

	/**
	 * @return the filter of this light's shadow map, ShadowFilter.HARD unless set otherwise
	 */
	public ShadowFilter getShadowFilter() {
		return shadowFilter;
	}

	// ------------------------------------------------------------------
	// Shadow map size
	// ------------------------------------------------------------------

	/**
	 * Default shadow map size of this type of light: DEFAULT_SHADOW_MAP_SIZE (1000 pixels) unless
	 * the light class declares its own default (check this method or the class Javadoc).
	 * @return the default size, in pixels, of the longest side of the shadow map
	 */
	public int getDefaultShadowMapSize() {
		return DEFAULT_SHADOW_MAP_SIZE;
	}

	/**
	 * Sets the resolution of this light's shadow map: size is the number of pixels of its LONGEST
	 * side. The other side is derived from the proportions of the area the light has to cover
	 * (recomputed at each frame), so the map is rectangular when that area is: no pixel is wasted
	 * and the texel density is the same on both axes. Higher values give sharper shadows at the cost
	 * of memory (width x height floats) and shadow map generation time.
	 * Taken into account from the next rendered frame.
	 *
	 * @param size number of pixels of the longest side, at least MIN_SHADOW_MAP_SIZE
	 * @throws IllegalArgumentException if size < MIN_SHADOW_MAP_SIZE
	 */
	public void setShadowMapSize(int size) {
		if (size < MIN_SHADOW_MAP_SIZE) {
			throw new IllegalArgumentException("Shadow map size must be at least " + MIN_SHADOW_MAP_SIZE + " pixels: " + size);
		}
		this.shadowMapSize = size;
	}

	/**
	 * Goes back to the default shadow map size of this type of light (see getDefaultShadowMapSize()).
	 */
	public void resetShadowMapSize() {
		this.shadowMapSize = 0;
	}

	/**
	 * @return the shadow map size in use: the one set by setShadowMapSize(), or the default of this
	 *         type of light (getDefaultShadowMapSize()) if none was set
	 */
	public int getShadowMapSize() {
		return shadowMapSize > 0 ? shadowMapSize : getDefaultShadowMapSize();
	}

	/**
	 * @return the pixel width of the current shadow map (as computed by the last initShadowing()), 0 if none yet
	 */
	public int getShadowMapWidth() {
		return perspectiveCtx_light != null ? perspectiveCtx_light.getPixelWidth() : 0;
	}

	/**
	 * @return the pixel height of the current shadow map (as computed by the last initShadowing()), 0 if none yet
	 */
	public int getShadowMapHeight() {
		return perspectiveCtx_light != null ? perspectiveCtx_light.getPixelHeight() : 0;
	}

	public float getMap(int x, int y) {
		return map.get(x, y);
	}
	
	public MapView getMap() {
		return map;
	}
	
	public String toStringShadowingBoxType(int shadowingBoxType) {

		String shadowingBoxType_string;

		switch (shadowingBoxType) {
		case SHADOWING_BOX_VIEWFRUSTUM:
			shadowingBoxType_string = "SHADOWING_BOX_VIEWFRUSTUM";
			break;
		case SHADOWING_BOX_WORLD:
			shadowingBoxType_string = "SHADOWING_BOX_WORLD";
			break;
		case SHADOWING_BOX_ELEMENT:
			shadowingBoxType_string = "SHADOWING_BOX_ELEMENT";
			break;
		case SHADOWING_BOX_SPECIFIC:
			shadowingBoxType_string = "SHADOWING_BOX_SPECIFIC";
			break;
		default:
			shadowingBoxType_string = "UNKNOWON SHADOWING BOX TYPE";
		}

		return shadowingBoxType_string;
	}

}