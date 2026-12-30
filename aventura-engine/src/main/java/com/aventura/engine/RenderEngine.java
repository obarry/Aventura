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
package com.aventura.engine;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.aventura.context.PerspectiveContext;
import com.aventura.context.RenderContext;
import com.aventura.context.RenderContext.RenderingType;
import com.aventura.math.transform.NotARotationException;
import com.aventura.math.transform.Rotation;
import com.aventura.math.transform.Translation;
import com.aventura.math.vector.Matrix4;
import com.aventura.math.vector.Vector3;
import com.aventura.math.vector.Vector4;
import com.aventura.model.camera.Camera;
import com.aventura.model.light.Lighting;
import com.aventura.model.light.ShadowingLight;
import com.aventura.model.perspective.PerspectiveType;
import com.aventura.model.material.AbstractMaterial;
import com.aventura.model.material.Material;
import com.aventura.model.material.SolidMaterial;
import com.aventura.model.material.TexturedMaterial;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.Element;
import com.aventura.model.world.Vertex;
import com.aventura.model.world.World;
import com.aventura.model.world.shape.Cone;
import com.aventura.model.world.shape.Cylinder;
import com.aventura.model.world.triangle.Triangle;
import com.aventura.tools.tracing.Tracer;
import com.aventura.view.GUIView;
import com.aventura.view.MapView;

/**
 * This class is the core rendering engine of the Aventura API
 * Once all is initialized it provides the render() method to render the scene
 * The following needs to be initialized properly before rendering :
 * - A world needs to be built, made of Elements possibly hierarchically, with a transformation (rotation, translation, scaling) link together
 *   or simply positioned separately. Each Element is made of Triangles but several pre-built Elements are provided by the API.
 *   Some Texture can be applied on Elements and Color can be set at different levels (Element, Triangle, etc.), once set, the lowest level primes
 *   (e.g. if color is set at Triangle level, it supersedes the color defined at Element level). Colors and Textures will mix together at rendering time.
 * - A camera positioned in the World to capture the scene
 * - The lighting of the scene made of one or several Light of different types (Directional, Spot or Point light)
 * - The shadowing system to eventually 
 * - The ViewPort, with display and graphics capabilities (called GUIView) that can be adapted to different GUIs (so far only Java SWING is supported)
 * - 2 Contexts allowing to define all parameters before calling API methodsand passed to the API before rendering. These contexts can be pre-built and
 *   allow to render the same World differently e.g. with more or less time-consuming capabilities (texture, shading, shaodwing etc.) or different
 *   Geometry (projection, view frustum, etc.) :
 * 		* a Graphic or Geometry Context to provide information on how to show the world in the view (perspective and projection, frustum, etc.)
 * 		* a Render Context to provide information on how to render the world (Rasterization), including activation/deactivation of shading, shadowing,
 *        textures, etc.
 * 
 * 
 *     +---------------------+		   				    	  				          +---------------------+					
 *     |     Perspective     | <------+-----------------------+ - - - - - - - - - - ->|   PerspectiveContext|<------+
 *     +---------------------+        |        		    	  | 			          +---------------------+		|
 *									  |						  |										^				|
 *									  |						  |			+---------------------+		|				|
 *     +---------------------+		  |						  +-------->|    RenderContext    |		|				|
 *     |        World        | <------+						  |			+---------------------+		|				|
 *     +---------------------+        |						  |			 		     |				|				|
 *                					  |						  |			+---------------------+		|				|
 *                   				  |						  +-------->|  TriangleRasterizer |-----+--------+		|
 *     +---------------------+		  |						  |			+---------------------+		         |		|
 *     |      Lighting       | <------+						  |											     v		|
 *     +---------------------+		  |		     +---------------------+								+---------------------+
 *                ^                   |----------|    RenderEngine     |- - - - - - - - - - - - - - - ->|        GUIView      |
 *                |          		  |		     +---------------------+ 								+---------------------+
 *                |                   |               |            |
 *     			  |			          |               v            v
 *     +---------------------+ 		  |     +-----------------+  +-------------------+
 *     |       Camera        | <------+-----|  ViewProjection |->|  ElementTransform |
 *	   +---------------------+		    	+-----------------+  +-------------------+
 *
 *          	 Model								 Engine						Context(s)						 GUIView
 *			com.aventura.model					com.aventura.engine			com.aventura.context			com.aventura.view
 * 
 * @author Olivier BARRY
 * @since May 2016
 */

public class RenderEngine {
	
	// API Contexts
	private RenderContext renderContext;
	private PerspectiveContext perspectiveContext;

	// Statistics
	private int nbt = 0; // Number of triangles processed
	private int nbt_in = 0; // Number of triangles finally displayed
	private int nbt_out = 0; // Number of triangles not displayed
	private int nbt_bf = 0; // Nb of triangles back facing (counted if backface culling is activated)
	private int nbt_small = 0; // Nb of triangles left out of the DrawList for covering no pixel center (counted in nbt_in too)
	private int nbe = 0; // Number of Elements processed
	// Whether the geometry stage leaves out the triangles that cover no pixel center (always, see setEarlyRejection())
	private boolean earlyRejection = true;
	// Model
	private World world;
	private Lighting lighting;
	private Camera camera;
	
	// GUIView
	private GUIView guiView;
	
	// Split from the former single ModelViewProjection class into its two real roles:
	// - viewProjection: pure View*Projection projector, used by ScreenLineRenderer for debug vectors
	// - ElementTransform: mutating per-Element pipeline (clip-space position + world normal), owned by each
	//   GeometryStage, used in the triangle-processing loop
	private ViewProjection viewProjection;
	// The direction towards the eye of an orthographic projection, the same for every point; null for a frustum (see
	// parallelViewer())
	private Vector3 parallelViewer = null;

	// Main pass rasterization pipeline (the former Rasterizer façade has been removed; ShadowingLight
	// builds its own TriangleRasterizer/ZBuffer for shadow maps).
	// mainZBuffer/triangleRasterizer are built once, in the constructor (and again only when the
	// GUIView has been resized, see followViewSize()), and reused every frame --
	// render() only clear()s the ZBuffer at the start of each frame instead of reallocating it.
	private ZBuffer mainZBuffer;
	private TriangleRasterizer triangleRasterizer;
	private RasterizerStats stats = new RasterizerStats();
	// The triangles prepared by the geometry stage, rasterized afterwards by the rasterization stage (see DrawList)
	private final DrawList drawList = new DrawList();
	// The geometry stage of the rendering thread, preparing into drawList (see GeometryStage)
	private GeometryStage mainStage;
	// With several threads: the batches of Elements of the frame, the DrawList of each batch, and the GeometryStage of
	// each thread (see prepareWorld())
	private final ElementBatches<Inherited> batches = new ElementBatches<Inherited>();
	private final ArrayList<VertexRange> worldRanges = new ArrayList<VertexRange>(); // The vertices to put in World coordinates, see worldProject()
	private final ArrayList<int[]> projectionTasks = new ArrayList<int[]>(); // Ranges of vertices of the big Elements: Element index, first, end
	private final ArrayList<DrawList> batchLists = new ArrayList<DrawList>();
	private final ArrayList<GeometryStage> workerStages = new ArrayList<GeometryStage>();
	// The threads of the rasterization stage, created at the first frame rendered with more than one thread (see
	// RenderContext.setRenderThreads()), and again only if that number changes
	private BandRasterizer bandRasterizer = null;
	// Time of each phase of the last frame (see FrameTimer and docs/PERFORMANCE_AUDIT.md)
	private final FrameTimer frameTimer = new FrameTimer();

	// Legacy-parity constants, formerly on the Rasterizer façade -- see their original comments
	// there for why: no separate Ka coefficient existed, and a missing specular color fell back
	// to white rather than propagating null.
	private static final float LEGACY_AMBIENT_REFLECTIVITY = 1f;
	private static final Color DEFAULT_SPECULAR_COLOR = Color.WHITE;

	// Wireframe / debug vector drawing -- constructed once GUIView is known (see setView())
	private ScreenLineRenderer screenLineRenderer;
	
	// Visible lights (glow) -- constructed together with the ScreenLineRenderer, used if RenderContext.isLightGlow()
	private LightGlowRenderer lightGlowRenderer;

	// The atmosphere (haze with the distance) -- same construction, used if RenderContext.isAtmosphere() and the World has an Atmosphere
	private AtmosphereRenderer atmosphereRenderer;
	private BackgroundRenderer backgroundRenderer;
	// The topologies of the edges of the Elements (RenderContext.setEdgeAngle()), computed once per Element (asked for
	// by the GeometryStages, through edgeTopology())
	private final java.util.Map<Element, EdgeTopology> edgeTopologies = new java.util.WeakHashMap<Element, EdgeTopology>(); // Element keeps the identity equals()
	
	/**
	 * Create a Rendering Engine with required dependencies and context
	 * There should be a Rendering Engine for a single World, a single (consolidated) Lighting, a single Camera
	 * The parameters for the rendering and the display are respectively passed into the RenderContext and the PerspectiveContext
	 * 
	 * Rendering a World on different Views e.g. with several Cameras will require multiple RenderEngine instances
	 * 
	 * 
	 * @param world the World to renderContext
	 * @param lighting the lighting system to illuminate this world
	 * @param camera the Camera watching the world, actually the eye of the viewer
	 * @param renderCtx the RenderContext containing parameters to render the scene
	 * @param perspectiveCtx the PerspectiveContext context to contain parameters to display the scene
	 */
	public RenderEngine(World world, Lighting lighting, Camera camera, RenderContext renderCtx, PerspectiveContext perspectiveCtx) {
		this.renderContext = renderCtx;
		this.perspectiveContext = perspectiveCtx;
		this.world = world;
		this.lighting = lighting;
		this.camera = camera;
				
		// Create the pure View*Projection projector (for debug vectors) and the per-Element
		// mutation pipeline (for the main render loop), shared between the two (ElementTransform
		// reuses viewProjection's matrix rather than recomputing it). viewProjection keeps a live
		// link to the Camera and the PerspectiveContext: render() refreshes it every frame, so camera moves,
		// perspective changes (e.g. zoom via getPerspective().setWidth()) AND a change of the type of
		// projection (PerspectiveContext.setPerspectiveType()) are taken into account.
		this.viewProjection = new ViewProjection(camera, perspectiveCtx);
		this.mainStage = new GeometryStage(new ElementTransform(viewProjection), drawList);

		// Built once, here, rather than reallocated every frame (see initFrameZBuffer()) --
		// same width/height/init-value the legacy Rasterizer.initZBuffer() (no-arg) used to compute.
		allocateZBuffer();
	}
		

	public void setView(GUIView v) {
		guiView = v;
		screenLineRenderer = new ScreenLineRenderer(perspectiveContext, viewProjection, v);
		lightGlowRenderer = new LightGlowRenderer(perspectiveContext, viewProjection, v);
		atmosphereRenderer = new AtmosphereRenderer(perspectiveContext, v);
		backgroundRenderer = new BackgroundRenderer(perspectiveContext, v);
	}

	/**
	 * Follows the size of the GUIView ("refresh, don't cache"): if the view has been resized (GUIView.resize()) since
	 * the last frame, resizes the PerspectiveContext (adapting its Perspective according to its ResizeMode) and
	 * reallocates what depends on the number of pixels: the main ZBuffer, hence the TriangleRasterizer writing into it.
	 *
	 * The other renderers (ScreenLineRenderer, LightGlowRenderer) and the projection read the PerspectiveContext at
	 * each frame and need nothing. The shadow maps keep their own resolution (it does not depend on the image size).
	 */
	private void followViewSize() {
		int width = guiView.getViewWidth();
		int height = guiView.getViewHeight();
		if (width == perspectiveContext.getPixelWidth() && height == perspectiveContext.getPixelHeight()) return;
		if (Tracer.info) Tracer.traceInfo(this.getClass(), "GUIView resized to " + width + "x" + height + " (" + perspectiveContext.getResizeMode() + ")");
		perspectiveContext.resize(width, height);
		allocateZBuffer();
	}

	/** (Re)allocates the main ZBuffer and the TriangleRasterizer writing into it, for the current pixel dimensions. */
	private void allocateZBuffer() {
		int halfWidth = perspectiveContext.getPixelHalfWidth();
		int halfHeight = perspectiveContext.getPixelHalfHeight();
		this.mainZBuffer = new ZBuffer(2 * halfWidth + 1, 2 * halfHeight + 1, halfWidth, halfHeight, perspectiveContext.getPerspective().getFar());
		this.triangleRasterizer = new TriangleRasterizer(perspectiveContext, mainZBuffer);
	}
	
	/**
	 * This method will do the computation. No args. But it now returns (new feature) the zBuffer MapView used for rendering / rasterization.
	 * 
	 * It processes all triangles of the World, Element by Element.
	 * For each Element it takes all Triangles one by one and renderContext them.
	 * - Full transformation (via ElementTransform) into homogeneous coordinates
	 * - Rasterization
	 * It uses the parameters of PerspectiveContext and RenderContext:
	 * - GUIView information contained into PerspectiveContext
	 * - Rendering information (e.g. rendering modes etc) contained into RenderContext
	 * 
	 * It assumes initialization is already done through ModelViewProjection object and various contexts
	 * - Projection matrix
	 * - Screen and display area
	 * - etc.
	 * 
	 * But this method will also recalculate each time the full ElementTransform matrix including the Camera so any change
	 * will be taken into account.
	 * 
	 * @return the zBuffer in form of a MapView that can be easily displayed in GUI.
	 */
	public MapView render() {
		
		if (Tracer.function) Tracer.traceFunction(this.getClass(), "Start rendering...");
		frameTimer.startFrame();
		nbt = 0;
		nbt_in = 0;
		nbt_out = 0;
		nbt_bf = 0;
		nbt_small = 0;
		nbe = 0;

		// Follow a resizing of the GUIView, if any -- before refreshing the View*Projection matrix below, since the
		// Perspective (hence the projection) may change
		followViewSize();

		// Recompute the View*Projection matrix from the camera's CURRENT state -- necessary
		// because Camera.updateCamera() mutates the same LookAt/Matrix4 object in place (rather
		// than replacing it), so a cached vp would silently go stale after e.g. a mouse-driven
		// camera move otherwise. Cheap (one matrix multiplication); done once per frame, shared by
		// by the ElementTransforms of the GeometryStages and by screenLineRenderer (debug vectors).
		viewProjection.refresh();
		parallelViewer = parallelViewer();

		// Colors of the lights that are the same at every point: computed once for the frame (Light.prepareFrame())
		if (lighting != null) lighting.prepareFrame();
		
		// Geometry calculation : calculate World coordinates for all vertices of the World
		worldProject(); // To be done before potential Light's cameras calculation (need full world geometry available to calculate bounding boxes etc.)
		
		// Initialize backbuffer in the GUIView
		guiView.setBackgroundColor(world.getBackgroundColor());
		guiView.initView();
		// The background gradient, if any, over the flat background color: the scene is then drawn over it
		if (world.getBackgroundGradient() != null) {
			backgroundRenderer.render(world.getBackgroundGradient(), camera, getBandRasterizer());
		}
		
		// zBuffer clear (if applicable) -- mainZBuffer is built once, in the constructor; only
		// cleared here, every frame, rather than reallocated (as the legacy per-frame
		// rasterizer.initZBuffer() call used to do).
		MapView zBuffer = null;
		if (renderContext.getRenderingType() != RenderingType.LINE) {
			mainZBuffer.clear(perspectiveContext.getPerspective().getFar());
			zBuffer = mainZBuffer.getMapView();
		}
		frameTimer.endPhase(FrameTimer.Phase.SETUP);
		
		// Shadowing initialization and Shadow map(s) calculation -- only for the lit rendering types
		// (LINE, MONOCHROME and UNLIT do not use any light, so shadow maps would be computed for nothing)
		if (renderContext.isShadowing() && isLitRenderingType(renderContext.getRenderingType())) {
			
			// To calculate the projection matrix (or matrices if several light sources) :
			// - Need to define the bounding box in which the elements will be used to calculate the shadow map
			// 		* By default it could be a box containing just the view frustum of the eye camera
			// 		* But there is a risk that elements outside of this box could generate shadows inside the box
			// 		* A costly solution could be to define a box containing all elements of the scene
			// 		* Otherwise some algorithm could be used for later improvement
			// - Then create the matrix
			// 		* LookAt from light source (View matrix)
			//		* Orthographic projection Matrix
			//		* GUIView * Projection matrix
			//
			// Mat4 viewMatrix = LookAt(lighting.mCameraPosition,
			//							lighting.mCameraPosition + glm::normalize(directionalLight.mLightDirection),
			//							Vec3(0.0f, 1.0f, 0.0f));
			//							
			// Mat4 lightVP = CreateOrthographicMatrix(lighting.mCameraPosition.x - 25.0f, lighting.mCameraPosition.x + 25.0f, 
			//											lighting.mCameraPosition.y - 25.0f, lighting.mCameraPosition.y + 25.0f,
			// 											lighting.mCameraPosition.z + 25.0f, lighting.mCameraPosition.z - 25.0f)
			//					* viewMatrix;
			// Goal is to try to rely on ModelViewProjection class for part of the calculation and later use the methods of this class for
			// vertices transformation that will be used before rasterization and generation of the Shadow map


			if (lighting.hasShadowing()) { // If there are Shadowing lights
				if (Tracer.info) Tracer.traceInfo(this.getClass(), "Rendering: lighting has shadowing - Generating Shadow Maps ***");
				
				ArrayList<ShadowingLight> shadowingLights = lighting.getShadowingLights();
				if (Tracer.info) Tracer.traceInfo(this.getClass(), "Rendering: lighting has shadowing. Number of shadowing lights: "+shadowingLights.size());
				
				for (int i = 0; i < shadowingLights.size(); i++) { // Loop on all Shadowing lights
					if (!shadowingLights.get(i).isEnabled()) continue; // Switched off: no shadow map to draw (the last one is kept)
					if (!shadowingLights.get(i).isCastShadows()) continue; // Lights, but casts no shadow (setCastShadows())
					if (Tracer.info) Tracer.traceInfo(this.getClass(), "Shadowing Light #" + i + " : "+shadowingLights.get(i));

					// Initiate the Shadowing by calculating the light(s) camera/projection matrix(ces)
					shadowingLights.get(i).initShadowing(perspectiveContext.getPerspective(), camera, world);
					
					shadowingLights.get(i).setGeometryRangeTriangles(renderContext.getGeometryRangeTriangles());

					// Generate the shadow map, by bands of the map if there are several rasterization threads
					// TODO optimization : build a world2 containing only the Elements that can cast shadows by using bouncing algorithm then generate shadow map for this world2
					shadowingLights.get(i).generateShadowMap(world, getBandRasterizer()); // need to recurse on each Element
				}
				if (Tracer.info) Tracer.traceInfo(this.getClass(), "Rendering: End Generating Shadow Maps ***");
			}
		}

		frameTimer.endPhase(FrameTimer.Phase.SHADOWS);

		// Geometry stage: prepare all the Elements of the world into the DrawList
		prepareWorld();
		frameTimer.endPhase(FrameTimer.Phase.GEOMETRY);

		// Rasterization stage: draw the prepared triangles, in the order they were prepared
		rasterizeDrawList();
		
		if (Tracer.info) Tracer.traceInfo(this.getClass(), "Rendered: "+nbe+" Element(s) and "+nbt+" triangles. Triangles in View Frustum: "+nbt_in+", Out: "+nbt_out+", Back face: "+nbt_bf);

		frameTimer.endPhase(FrameTimer.Phase.MAIN_PASS);

		// The haze of the distance, if enabled (RenderContext) and defined by the World: needs the depth of the pixels, so not
		// available in LINE rendering (no ZBuffer). Before the landmarks and the visible lights, which it must not fade.
		if (renderContext.isAtmosphere() && world.getAtmosphere() != null && world.getAtmosphere().isActive() && renderContext.getRenderingType() != RenderingType.LINE) {
			atmosphereRenderer.render(world.getAtmosphere(), world.getBackgroundColor(), world.getBackgroundGradient(), camera, mainZBuffer, getBandRasterizer());
		}

		// Display the landmarks if enabled (RenderContext)
		if (renderContext.isDisplayLandmark()) {
			if (renderContext.getRenderingType() == RenderingType.INTERPOLATE) {
				displayLandMarkLinesInterpolate();							
			} else { // Default
				displayLandMarkLines();			
			}
		}

		// Display the Light vectors if enabled (RenderContext)
		if (renderContext.isDisplayLight()) {
			displayLight();
		}

		// Make the lights visible if enabled (RenderContext): needs the depth of the objects to hide the lights
		// behind them, so not available in LINE rendering (no ZBuffer)
		if (renderContext.isLightGlow() && renderContext.getRenderingType() != RenderingType.LINE) {
			lightGlowRenderer.render(lighting, camera, renderContext, mainZBuffer, getBandRasterizer());
		}

		frameTimer.endPhase(FrameTimer.Phase.OVERLAYS);

		// Switch back and front buffers and request GUI repaint
		guiView.renderView();
		frameTimer.endPhase(FrameTimer.Phase.PRESENT);

		// Snapshot this frame's diagnostic deltas (RasterizerStats) -- see its Javadoc.
		stats.endFrame();
		
		frameTimer.endFrame();
		if (Tracer.stats) Tracer.traceStats(this.getClass(), frameTimer + ", FPS: " + String.format(Locale.ROOT, "%.1f", 1000 / Math.max(frameTimer.getFrameMillis(), 1e-3f)));

		return zBuffer;
	}
	
	/**
	 * World.worldProject() (the position of each vertex in the World), with the threads of the rasterization if there are
	 * any: the vertices are cut into ranges of BandRasterizer.CHUNK, whatever the Element they belong to, each vertex
	 * being written by one thread only. The same positions as in one thread, as Element.transform() computes them.
	 */
	private void worldProject() {
		BandRasterizer bands = getBandRasterizer();
		if (bands == null) {
			world.worldProject();
			return;
		}
		worldRanges.clear();
		for (int i = 0; i < world.getElements().size(); i++) {
			addWorldRanges(world.getElement(i));
		}
		if (worldRanges.size() < 2) { // One range: nothing to share
			worldRanges.clear();
			world.worldProject();
			return;
		}
		bands.runEach(worldRanges.size(), (worker, r) -> {
			VertexRange range = worldRanges.get(r);
			Matrix4 full = range.element.getTransformation();
			for (int v = range.first; v < range.end; v++) {
				Vertex vertex = range.element.getVertex(v);
				vertex.setWorldPos(full.times(vertex.getPos()));
			}
		});
		worldRanges.clear(); // Releases the Elements
	}

	/** The vertices of e and of its sub-Elements, cut into ranges (see worldProject()) */
	private void addWorldRanges(Element e) {
		for (int first = 0; first < e.getNbVertices(); first += BandRasterizer.CHUNK) {
			worldRanges.add(new VertexRange(e, first, Math.min(e.getNbVertices(), first + BandRasterizer.CHUNK)));
		}
		if (!e.isLeaf()) {
			for (int i = 0; i < e.getSubElements().size(); i++) {
				addWorldRanges(e.getSubElements().get(i));
			}
		}
	}

	/** A range of the vertices of an Element, from first (inclusive) to end (exclusive) */
	private static final class VertexRange {
		final Element element;
		final int first, end;

		VertexRange(Element element, int first, int end) {
			this.element = element;
			this.first = first;
			this.end = end;
		}
	}

	/**
	 * Geometry stage of a single Element and all its sub-elements recursively: transforms its vertices, culls its
	 * triangles and adds the remaining ones to the DrawList (they are drawn later, by rasterizeDrawList()).
	 *
	 * The vertices of a triangle must belong to the Element of the triangle: their projected positions are kept
	 * until the rasterization stage, so a vertex shared by two Elements would keep the position of the last one.
	 *
	 * @param e the Element to prepare
	 * @param c (optional, should be null for shading calculation) the color for the various elements to be rendered
	 */
	protected void prepare(Element e, Color c) {
		prepare(e, c, null, null);
	}

	/**
	 * Geometry stage of the whole World, into the DrawList, in the order of its Elements (each one before its
	 * sub-Elements).
	 *
	 * With several threads (RenderContext.setRenderThreads()), the tree of the Elements is cut into batches (see
	 * ElementBatches). The threads prepare the batches at the same time, each thread with its own GeometryStage, each
	 * batch into its own DrawList, and the lists are moved into the DrawList in the order of the batches: the commands
	 * come in the same order as with one thread, so the image is the same (performance audit MT4).
	 */
	private void prepareWorld() {
		BandRasterizer bands = getBandRasterizer();
		if (bands == null) {
			mainStage.resetStats();
			for (int i = 0; i < world.getElements().size(); i++) {
				mainStage.prepare(world.getElement(i), world.getColor(), SurfaceInheritance.NONE, true);
			}
			addStats(mainStage);
			return;
		}

		// The batches (see ElementBatches), each with the color and the surface it inherits
		int threads = bands.getThreads();
		// A big Element alone is cut into ranges of triangles, except with only the sharp edges drawn (a triangle reads its neighbors)
		int rangeTriangles = sharpEdgesOnly() ? 0 : renderContext.getGeometryRangeTriangles();
		batches.cut(world.getElements(), new Inherited(world.getColor(), SurfaceInheritance.NONE), threads,
				(fromParents, e) -> new Inherited(e.getColor() != null ? e.getColor() : fromParents.color, fromParents.surface.of(e)),
				rangeTriangles);
		while (batchLists.size() < batches.size()) batchLists.add(new DrawList());
		if (workerStages.size() != threads) {
			workerStages.clear();
			for (int i = 0; i < threads; i++) {
				workerStages.add(new GeometryStage(new ElementTransform(viewProjection), null));
			}
		}

		for (GeometryStage stage : workerStages) stage.resetStats();

		// The vertices of the Elements cut into ranges, projected first by ranges of vertices: a range of triangles reads
		// the projected positions of vertices that another range may own
		List<Element> ranged = batches.rangedElements();
		if (!ranged.isEmpty()) {
			projectionTasks.clear();
			for (int i = 0; i < ranged.size(); i++) {
				for (int first = 0; first < ranged.get(i).getNbVertices(); first += rangeTriangles) {
					projectionTasks.add(new int[] { i, first, Math.min(ranged.get(i).getNbVertices(), first + rangeTriangles) });
				}
			}
			bands.runEach(projectionTasks.size(), (worker, t) -> {
				int[] task = projectionTasks.get(t);
				workerStages.get(worker).projectVertices(ranged.get(task[0]), task[1], task[2]);
			});
		}

		// Each thread takes the free batches one by one, with its own GeometryStage
		bands.runEach(batches.size(), (worker, b) -> {
			ElementBatches.Batch<Inherited> batch = batches.get(b);
			GeometryStage stage = workerStages.get(worker);
			stage.drawList = batchLists.get(b);
			if (batch.isRange()) {
				stage.prepareRange(batch.element, batch.inherited.color, batch.inherited.surface, batch.firstTriangle, batch.endTriangle);
			} else {
				stage.prepare(batch.element, batch.inherited.color, batch.inherited.surface, batch.withSubElements);
			}
		});

		// The lists, in the order of the batches
		drawList.moveFrom(batchLists, batches.size(), bands);
		batches.clear(); // Releases the Elements
		projectionTasks.clear();
		for (GeometryStage stage : workerStages) addStats(stage);
	}

	/** What an Element inherits from its parent Elements: a color, and its surface (see SurfaceInheritance) */
	private static final class Inherited {
		final Color color;
		final SurfaceInheritance surface;

		Inherited(Color color, SurfaceInheritance surface) {
			this.color = color;
			this.surface = surface;
		}
	}

	/** Adds the statistics of a GeometryStage to those of the frame */
	private void addStats(GeometryStage stage) {
		nbe += stage.nbe;
		nbt += stage.nbt;
		nbt_in += stage.nbt_in;
		nbt_out += stage.nbt_out;
		nbt_bf += stage.nbt_bf;
		nbt_small += stage.nbSmall;
		stats.recordSkipped(stage.nbSmall, stage.nbSmallWithLines); // Counted as the rasterizer would have counted them
	}

	/**
	 * Geometry stage of a single Element and all its sub-elements recursively, with the emission inherited from the
	 * parent Elements (see Element.setEmissionColor(), setEmissionMap()): like the color, the emission of an Element
	 * overrides the inherited one, and passes down to its sub-elements.
	 *
	 * @param e             the Element to prepare
	 * @param c             the color inherited from the parent Elements (may be null)
	 * @param emissionColor the emission color inherited from the parent Elements (may be null)
	 * @param emissionMap   the emission map inherited from the parent Elements (may be null)
	 * @since Nov 2026
	 */
	protected void prepare(Element e, Color c, Color emissionColor, Texture emissionMap) {
		mainStage.prepare(e, c, SurfaceInheritance.NONE.withEmission(emissionColor, emissionMap), true);
	}

	/**
	 * Geometry stage of a single Triangle: frustum test, normals, back-face culling, then the drawing commands of the
	 * triangle (face, edges, normal vectors) are added to the DrawList, according to the rendering type. They are
	 * executed later by rasterizeDrawList(), in the same order.
	 * Pre-requisite: the vertices of the triangle are already transformed (prepare(Element, Color))
	 * 
	 * @param to the triangle to render
	 * @param c the color of the Element, can be overridden if color defined (not null) at Triangle level
	 * @param se the specular exponent of the Element
	 * @param sc the specular color of the Element
	 * @param isClosedElement a boolean to indicate if the Element to which triangle belongs is closed or not (to activate backface culling or not) 
	 * @return false if triangle is outside the View Frustum, else true
	 */
	protected void prepare(Triangle t, Color c, float se, Color sc, boolean isClosedElement) {
		prepare(t, c, se, sc, isClosedElement, null, null);
	}

	/**
	 * Geometry stage of a single Triangle (see prepare(Triangle, Color, float, Color, boolean)), with the emission of
	 * its Element, overridden by the one of the triangle if set (Triangle.setEmissionColor(), setEmissionMap()).
	 *
	 * @param emissionColor the emission color of the Element (may be null)
	 * @param emissionMap   the emission map of the Element (may be null)
	 * @since Nov 2026
	 */
	protected void prepare(Triangle t, Color c, float se, Color sc, boolean isClosedElement, Color emissionColor, Texture emissionMap) {
		mainStage.prepare(t, c, se, sc, isClosedElement, SurfaceInheritance.NONE.withEmission(emissionColor, emissionMap));
	}

	/**
	 * Returns the face normal flipped if it points against the triangle's vertex normals (FLAT rendering of a
	 * mesh whose triangles are wound the other way, e.g. Sphere: its face normals point inwards while its
	 * vertex normals point outwards, which made a FLAT sphere unlit). Unchanged if the vertices have no normal.
	 */
	private static Vector3 orientLikeVertexNormals(Vector3 faceNormal, Triangle t) {
		Vector3 n1 = t.getV1().getWorldNormal(), n2 = t.getV2().getWorldNormal(), n3 = t.getV3().getWorldNormal();
		if (faceNormal == null || n1 == null || n2 == null || n3 == null) return faceNormal;
		return faceNormal.dot(n1.plus(n2).plus(n3)) < 0 ? faceNormal.times(-1) : faceNormal;
	}

	/**
	 * @return true for the rendering types that use the lights (and shadows): FLAT and INTERPOLATE
	 */
	private static boolean isLitRenderingType(RenderingType type) {
		return type == RenderingType.FLAT || type == RenderingType.INTERPOLATE;
	}

	/**
	 * @return true if the texture of t is to be read with mipmapping (RenderContext.setMipmapping()). Its mipmaps
	 *         are then built here if they are not yet: once for each texture, by the thread of the geometry stage
	 *         that needs them first (buildMipmaps() is synchronized), before the rasterization threads read them.
	 */
	private boolean useMipmaps(Triangle t) {
		if (!renderContext.isMipmapping()) return false;
		t.getTexture().buildMipmaps(); // Returns at once if they are already built
		return true;
	}

	/**
	 * The geometry stage of a set of Elements: transforms their vertices, tests their triangles (view frustum, back
	 * faces) and appends their drawing commands to its DrawList, with its own counters. It owns all the state that
	 * changes while Elements are prepared (the ElementTransform of the current Element, its edge topology, the index of
	 * the current triangle): several GeometryStages can prepare different Elements at the same time, in different
	 * threads (performance audit MT4). What they only read stays in the RenderEngine (the contexts, the camera, the
	 * World).
	 *
	 * The RenderEngine has one, mainStage, which prepares the whole World in the rendering thread, into the DrawList
	 * of the frame; with several threads, each thread has its own GeometryStage, preparing batches of Elements, each
	 * batch into its own DrawList, and the lists are moved into the DrawList of the frame in the order of the batches
	 * (see prepareWorld()).
	 * @since Dec 2026
	 */
	private final class GeometryStage {

		private final ElementTransform elementTransform;
		private DrawList drawList; // Where the commands go: the DrawList of the frame, or the one of the batch being prepared
		// Statistics of the Elements prepared by this stage (see renderStats())
		private int nbt = 0; // Number of triangles processed
		private int nbt_in = 0; // Number of triangles finally displayed
		private int nbt_out = 0; // Number of triangles not displayed
		private int nbt_bf = 0; // Nb of triangles back facing (counted if backface culling is activated)
		private int nbe = 0; // Number of Elements processed
		private int nbSmall = 0; // Number of triangles left out for covering no pixel center (see rejectsSmall())
		private int nbSmallWithLines = 0; // Among them, those with at least one row inside the screen (see RasterizerStats)
		// Whether the Element being prepared may have its triangles left out for covering no pixel center (see canRejectSmall())
		private boolean rejectSmall = false;
		// The neighbors of the edges of the Element being prepared (see addEdges()), and the index of its triangle being prepared
		private EdgeTopology edgeTopology = null;
		private int triangleIndex = 0;

		GeometryStage(ElementTransform elementTransform, DrawList drawList) {
			this.elementTransform = elementTransform;
			this.drawList = drawList;
		}

		/** Resets the counters, for a new frame. The DrawList is emptied by its reader. */
		void resetStats() {
			nbt = nbt_in = nbt_out = nbt_bf = nbe = nbSmall = nbSmallWithLines = 0;
		}

		/**
		 * Early rejection (performance audit R4, moved from the rasterizer): a triangle whose bounding box on the screen holds
		 * no pixel center draws nothing, so it is left out of the DrawList before it pays for its normal, its Material, its
		 * command, its depth key, its place in the sort and in a band. On a model with far more triangles than pixels (a scan,
		 * a subdivided surface) this is most of them. The test is the one of TriangleRasterizer.rasterize(), and the
		 * triangle is counted in the statistics as the rasterizer would have counted it: the images and the counters
		 * are the same.
		 *
		 * @return the number of rows of the triangle inside the screen (see TriangleRasterizer.rowsWithoutPixelCenter()) if
		 *         it covers no pixel center and can be left out, else -1
		 */
		private int rowsIfSmall(Triangle t) {
			Vertex v1 = t.getV1(), v2 = t.getV2(), v3 = t.getV3();
			// A triangle that the near plane cuts has no meaningful projection: it is left to the rasterizer
			if (perspectiveContext.getPerspectiveType() == PerspectiveType.FRUSTUM
					&& !NearPlaneClipper.isInFront(v1, v2, v3, perspectiveContext.getPerspective().getNear())) {
				return -1;
			}
			return TriangleRasterizer.rowsWithoutPixelCenter(v1, v2, v3, perspectiveContext);
		}

		/** The case of rejectSmall with back face culling, after the back face test: true if the triangle was left out */
		private boolean skipsSmall(Triangle t) {
			int rows = rowsIfSmall(t);
			if (rows < 0) return false;
			skipSmall(rows);
			return true;
		}

		/** Counts a triangle left out for covering no pixel center, with its rows inside the screen (see rowsIfSmall()) */
		private void skipSmall(int rows) {
			nbSmall++;
			if (rows > 0) nbSmallWithLines++;
			nbt_in++; // It was in the view frustum, and would have been drawn (as nothing)
		}

		/**
		 * @return true if the triangles of an Element can be left out when they cover no pixel center: the faces only, filled
		 *         by the rasterizer, with no edge and no normal drawn over them (those are drawn by other commands, and
		 *         MONOCHROME always has edges)
		 */
		private boolean canRejectSmall() {
			if (!earlyRejection) return false;
			RenderingType type = renderContext.getRenderingType();
			boolean faces = type == RenderingType.FLAT || type == RenderingType.INTERPOLATE || type == RenderingType.UNLIT;
			return faces && !renderContext.isRenderingLines() && !renderContext.isDisplayNormals();
		}


		/**
		 * Geometry stage of a single Element, and of all its sub-elements recursively if withSubElements, with what its
		 * surface inherits from the parent Elements: its emission, specular map and reflection (see
		 * SurfaceInheritance). Like the color, what an Element sets overrides what it inherits, and passes down to its
		 * sub-elements.
		 *
		 * @param e               the Element to prepare
		 * @param c               the color inherited from the parent Elements (may be null)
		 * @param inherited       what the surface inherits from the parent Elements
		 * @param withSubElements true to prepare the sub-elements too, false for e alone (a batch, see prepareWorld())
		 * @since Dec 2026
		 */
		private void prepare(Element e, Color c, SurfaceInheritance inherited, boolean withSubElements) {
		
			if (Tracer.info) Tracer.traceInfo(this.getClass(), "Rendering Element: "+e.getName());			
			// Count Element stats
			nbe++;
		
			// Take color of the element else take super-element color passed in parameters
			Color col = c;
			if (e.getColor() != null) col = e.getColor();
			// Same for the emission (color and map are inherited apart), the specular map and the reflection
			SurfaceInheritance surface = inherited.of(e);
		
			// Single call replaces the legacy setModel()+calculateNormalMatrix()+calculateMVPMatrix()
			// trio -- see ElementTransform.setModel()'s Javadoc.
			elementTransform.setModel(e.getTransformation(), true);
			// Then transform the vertices of this Element with this MVP matrix, with their normals (the clip-space normals
			// only under an ORTHOGRAPHIC projection: its backface test is the only reader, see isBackFace())
			boolean clipNormals = perspectiveContext.getPerspectiveType() == PerspectiveType.ORTHOGRAPHIC;
			elementTransform.transformElement(e, true, clipNormals);
			rejectSmall = canRejectSmall();
				
			// The neighbors of the edges of its triangles, if only the sharp edges are to be drawn (see addEdges())
			edgeTopology = sharpEdgesOnly() && e.getNbTriangles() > 0 ? edgeTopology(e) : null;

			// Now all vertices of this Element are "transformed" into Clip coordinates, then process each Triangle
			prepareTriangles(e, col, surface, 0, e.getNbTriangles());
	
			// Do this recursively for all SubElements
			if (!withSubElements) return;
			if (!e.isLeaf()) {
				if (Tracer.info) Tracer.traceInfo(this.getClass(), "Element #"+nbe+" has "+e.getSubElements().size()+" sub element(s).");
				for (int i=0; i<e.getSubElements().size(); i++) {
					// Recursive call
					//render(e.getSubElements().get(i), model, col);
					prepare(e.getSubElements().get(i), col, surface, true);
				}
			} else { // Leaf
				if (Tracer.info) Tracer.traceInfo(this.getClass(), "Element #"+e.getName()+" has no sub elements.");			
			}
		}

		/** Prepares the triangles of e from first (inclusive) to end (exclusive), whose vertices are already transformed */
		private void prepareTriangles(Element e, Color col, SurfaceInheritance surface, int first, int end) {
			for (int j = first; j < end; j++) {

				// Render triangle 
				triangleIndex = j;
				prepare(e.getTriangle(j), col, e.getSpecularExp(), e.getSpecularColor(), e.isClosed(), surface);

				// Count Triangles stats (total, all triangles whatever in or out view frustum)
				nbt++;
			}
		}

		/**
		 * Transforms the vertices of e from first (inclusive) to end (exclusive), as prepare(Element...) does for all of
		 * them: the first step of an Element cut into ranges of triangles (see ElementBatches), which has to be done, for all
		 * the vertices of the Element, before any of its ranges is prepared.
		 * @since Dec 2026
		 */
		private void projectVertices(Element e, int first, int end) {
			elementTransform.setModel(e.getTransformation(), true);
			boolean clipNormals = perspectiveContext.getPerspectiveType() == PerspectiveType.ORTHOGRAPHIC;
			for (int i = first; i < end; i++) {
				elementTransform.transformVertex(e.getVertex(i), true, clipNormals);
			}
		}

		/**
		 * Geometry stage of a range of the triangles of an Element alone, whose vertices are already transformed
		 * (projectVertices()); the sub-Elements are other batches. The first range counts the Element in the statistics.
		 * Gives the same commands as prepare(Element...) for these triangles.
		 *
		 * @since Dec 2026
		 */
		private void prepareRange(Element e, Color c, SurfaceInheritance inherited, int first, int end) {
			if (first == 0) nbe++;
			Color col = e.getColor() != null ? e.getColor() : c;
			SurfaceInheritance surface = inherited.of(e);
			elementTransform.setModel(e.getTransformation(), true); // For the normals of the triangles
			rejectSmall = canRejectSmall();
			edgeTopology = null; // No cut with only the sharp edges drawn
			prepareTriangles(e, col, surface, first, end);
		}

		/**
		 * Geometry stage of a single Triangle, with what its surface inherits from its Element (see SurfaceInheritance);
		 * the emission of the triangle, if set, overrides the one of the Element.
		 * @since Dec 2026
		 */
		private void prepare(Triangle t, Color c, float se, Color sc, boolean isClosedElement, SurfaceInheritance inherited) {

			// Same priority for the emission: the triangle, then the Element
			SurfaceInheritance surface = inherited.of(t);

			//if (Tracer.function) Tracer.traceFunction(this.getClass(), "Render triangle");
		
			// Priority to lowest level -> if color defined at triangle level, then this overrides the color of above (Element) level 
			Color color = t.getColor();
			if (color == null) color = c;
		
			// Back Face Culling if defined in RenderContext AND the Element is Closed
			boolean backfaceCulling = renderContext.isBackFaceCulling() && isClosedElement;
		
			// Scissor test for the triangle
			// If triangle is totally or partially in the View Frustum
			// Then renderContext its fragments in the GUIView
			if (t.isInViewFrustum()) { // Render triangle

				// Covers no pixel center: left out now, before its normal, its Material and its command (unless back face
				// culling comes first, to count the back faces as before)
				if (rejectSmall && !backfaceCulling) {
					int rows = rowsIfSmall(t);
					if (rows >= 0) {
						skipSmall(rows);
						return;
					}
				}
			
				// If triangle normal then transform triangle normal
				if (renderContext.getRenderingType() != RenderingType.INTERPOLATE || t.isTriangleNormal() || backfaceCulling) {
					// Calculate normal if not calculated
					if (t.getNormal()==null) t.calculateNormal();
					elementTransform.transformNormal(t);
				}
			
				// If RENDERING_TYPE_LINE then no backface culling
				if (renderContext.getRenderingType() == RenderingType.LINE) {
					drawList.next(DrawList.Kind.EDGES, t).lineColor = color;
					nbt_in++;

				} else {

					// Let's immediately get rid of non visible faces (back faced triangles)
					if (backfaceCulling && isBackFace(t)) {

						// Do not renderContext this triangle
						// Count Triangles stats (out view frustum)
						nbt_bf++;
						nbt_out++;

					} else if (rejectSmall && backfaceCulling && skipsSmall(t)) { // Facing the eye, but covers no pixel center

					} else { // Generic case

						switch (renderContext.getRenderingType()) {
						case MONOCHROME:
							// Hidden-line wireframe: faces filled with a single color (default: the World's background
							// color) only to hide what is behind them, then edges always drawn, depth-tested.
							Color fill = renderContext.getMonochromeColor() != null ? renderContext.getMonochromeColor() : world.getBackgroundColor();
							prepareUnlitTriangle(t, fill, false);
							addEdges(t, color != null ? color : Color.WHITE);
							break;
						case UNLIT:
							// Base color (or texture) without any lighting; edges only if enabled, depth-tested, and
							// darker than the face color (with no shading, edges of the face color would be invisible).
							prepareUnlitTriangle(t, color, renderContext.isTextureProcessing());
							if (renderContext.isRenderingLines()) {
								addEdges(t, (color != null ? color : Color.WHITE).darker());
							}
							break;
						case FLAT:
							// Always uses the triangle's single flat normal (interpolate=false),
							// regardless of isTriangleNormal() -- genuine faceted/angular shading.
							prepareShadedTriangle(t, color, se, sc, false,
									renderContext.isTextureProcessing(),
									renderContext.isShadowing(), surface);
							break;
						case INTERPOLATE:
							// Draw triangles with shading and interpolation on the triangle face -> Gouraud's Shading
							prepareShadedTriangle(t, color, se, sc, true,
									renderContext.isTextureProcessing(),
									renderContext.isShadowing(), surface);
							break;
						default:
							// Invalid rendering type
							break;
						}

						// Superimpose lines when enabled on the lit rendering types: depth-tested, hidden by the faces in front
						if (renderContext.isRenderingLines() && isLitRenderingType(renderContext.getRenderingType())) {
							addEdges(t, color != null ? color : Color.WHITE);
						}

						// If DISPLAY_NORMALS is activated then renderContext normals
						if (renderContext.isDisplayNormals()) {
							drawList.next(DrawList.Kind.NORMALS, t);
						}
						// Count Triangles stats (in view frustum)
						nbt_in++;
					}
				}

			} else {
				// Do not renderContext this triangle
				// Count Triangles stats (out view frustum)
				nbt_out++;
			}
		}

		/**
		 * Prepares t to be rasterized without any lighting (UNLIT and MONOCHROME rendering types): each pixel will get
		 * the base color of the Material (UnlitConsumer). No normal is interpolated.
		 *
		 * @param t       the triangle to prepare
		 * @param color   the surface color, tinting the texture sample if textured; may be null (white)
		 * @param texture whether to sample t's texture (if it has one)
		 */
		private void prepareUnlitTriangle(Triangle t, Color color, boolean texture) {

			boolean useTexture = texture && t.getTexture() != null;
			Material material = useTexture
					? new TexturedMaterial(t.getTexture(), t.getTextureOrientation(), color, DEFAULT_SPECULAR_COLOR, 0, LEGACY_AMBIENT_REFLECTIVITY, useMipmaps(t))
					: new SolidMaterial(color != null ? color : Color.WHITE, DEFAULT_SPECULAR_COLOR, 0, LEGACY_AMBIENT_REFLECTIVITY);

			DrawList.Command command = drawList.next(DrawList.Kind.FILL_UNLIT, t);
			command.material = material;
			command.textured = useTexture;
		}

		/**
		 * Resolves a Material and the right normals from (color, se, sc, interpolate, texture), and prepares t to be
		 * rasterized with lighting (ShadingConsumer) by the rasterization stage.
		 *
		 * @param t           the triangle to prepare
		 * @param color       the surface color (D), tinting the texture sample if textured -- see
		 *                    TexturedMaterial's Javadoc; may be null (SolidMaterial falls back to white)
		 * @param se          specular exponent
		 * @param sc          specular color; falls back to white if null, matching the legacy
		 *                    computeSpecularColor()'s DEFAULT_SPECULAR_COLOR behavior
		 * @param interpolate false forces the triangle's single flat normal regardless of
		 *                    isTriangleNormal(); true interpolates per-vertex normals unless the
		 *                    triangle itself already forces flat via isTriangleNormal()
		 * @param texture     whether to sample t's texture (if it has one) at all
		 * @param shadows     whether shadow-map testing is applied for this triangle's lighting
		 * @param surface     what the surface inherits: its emission (a color, or the tint of its emission map; a map read
		 *                    at the texture coordinates of t, only if it has some and the textures are processed), its
		 *                    specular map (same conditions), its reflection of the environment
		 */
		private void prepareShadedTriangle(Triangle t, Color color, float se, Color sc, boolean interpolate, boolean texture, boolean shadows,
				SurfaceInheritance surface) {
			Color emissionColor = surface.emissionColor;
			Texture emissionMap = surface.emissionMap;

			// Resolve which 3 normals to interpolate -- see this method's Javadoc.
			Vector3 normal1, normal2, normal3;
			if (!interpolate || t.isTriangleNormal()) {
				Vector3 flat = t.getWorldNormal();
				if (!t.isTriangleNormal()) flat = orientLikeVertexNormals(flat, t);
				normal1 = flat;
				normal2 = flat;
				normal3 = flat;
			} else {
				normal1 = t.getV1().getWorldNormal();
				normal2 = t.getV2().getWorldNormal();
				normal3 = t.getV3().getWorldNormal();
			}

			boolean useTexture = texture && t.getTexture() != null;
			Color effectiveSpecCol = sc != null ? sc : DEFAULT_SPECULAR_COLOR;

			// color (D) is ALWAYS used, even in textured mode -- it tints the texture sample (D*T),
			// never replaced by it. Only SolidMaterial needs a non-null fallback (white) since it has
			// no texture to fall back on if color is null.
			AbstractMaterial material = useTexture
					? new TexturedMaterial(t.getTexture(), t.getTextureOrientation(), color, effectiveSpecCol, se, LEGACY_AMBIENT_REFLECTIVITY, useMipmaps(t))
					: new SolidMaterial(color != null ? color : Color.WHITE, effectiveSpecCol, se, LEGACY_AMBIENT_REFLECTIVITY);

			// The emission: a color, and a map read at the same texture coordinates as the texture. The map needs the
			// texture coordinates of the triangle, interpolated even if it has no texture.
			boolean useEmissionMap = emissionMap != null && texture && t.hasTextureCoordinates();
			if (emissionColor != null || useEmissionMap) {
				Texture map = useEmissionMap ? emissionMap : null;
				if (map != null && renderContext.isMipmapping()) map.buildMipmaps();
				material.setEmission(emissionColor, map, t.getTextureOrientation(), map != null && renderContext.isMipmapping());
			}

			// The specular map: read at the same texture coordinates, like the emission map
			boolean useSpecularMap = surface.specularMap != null && texture && t.hasTextureCoordinates() && se > 0;
			if (useSpecularMap) {
				if (renderContext.isMipmapping()) surface.specularMap.buildMipmaps();
				material.setSpecularMap(surface.specularMap, t.getTextureOrientation(), renderContext.isMipmapping());
			}

			// The reflection of the environment: read in the direction of the reflection, it needs no texture coordinates.
			// A blurred reflection reads the mipmaps of the map, built here once, before the rasterization threads read them.
			if (surface.reflectionMap != null && surface.reflectivity > 0 && renderContext.isReflections()) {
				if (surface.reflectionBlur > 0) surface.reflectionMap.buildMipmaps();
				material.setReflection(surface.reflectionMap, surface.reflectivity, surface.reflectionBlur, renderContext.isFresnel());
			}

			DrawList.Command command = drawList.next(DrawList.Kind.FILL_SHADED, t);
			command.normal1 = normal1;
			command.normal2 = normal2;
			command.normal3 = normal3;
			command.material = material;
			command.textured = useTexture || useEmissionMap || useSpecularMap;
			command.shadows = shadows;
		}

		/**
		 * Adds the edges of a triangle to the DrawList, depth-tested, in the color of the RenderContext if it has one (else
		 * the given one). Every edge, or with an edge angle (RenderContext.setEdgeAngle()), only those a draftsman would draw:
		 * <ul>
		 * <li>a border (no triangle on the other side), or an edge of more than two triangles;</li>
		 * <li>a sharp edge (the faces on its sides make an angle above the edge angle), drawn once: by the triangle of
		 *     the smaller index, or by this one if the other is not drawn (turned away, out of the view);</li>
		 * <li>a silhouette: the triangle on the other side is turned away from the eye.</li>
		 * </ul>
		 */
		private void addEdges(Triangle t, Color color) {
			Color lineColor = renderContext.getEdgeColor() != null ? renderContext.getEdgeColor() : color;
			int mask = 7;
			if (edgeTopology != null) {
				mask = 0;
				int i = triangleIndex;
				for (int k = 0; k < 3; k++) {
					int n = edgeTopology.neighbor(i, k);
					boolean draw;
					if (n < 0) {
						draw = edgeTopology.isSharp(i, k); // A border, or more than two faces (but not of a degenerate triangle)
					} else if (edgeTopology.isSharp(i, k)) {
						draw = i < n || !isDrawnFace(edgeTopology.getTriangle(n));
					} else {
						draw = facesAwayFromEye(edgeTopology.getTriangle(n)); // A silhouette
					}
					if (draw) mask |= 1 << k;
				}
				if (mask == 0) return;
			}
			DrawList.Command command = drawList.next(DrawList.Kind.EDGES_DEPTH_TESTED, t);
			command.lineColor = lineColor;
			command.edgeMask = mask;
		}

		/** @return true if the triangle is drawn: in the view, and not turned away from the eye */
		private boolean isDrawnFace(Triangle t) {
			return t.isInViewFrustum() && !facesAwayFromEye(t);
		}

		/**
		 * @return true if the face of the triangle (its geometric normal, from the order of its vertices, turned like the
		 *         normals of its vertices) is turned away from the eye (frustum) or from the direction of the view
		 *         (orthographic)
		 */
		private boolean facesAwayFromEye(Triangle t) {
			if (t.getNormal() == null) t.calculateNormal();
			elementTransform.transformNormal(t);
			// Turned like the normals of its vertices, if they point the other way (the triangles of a Sphere are wound
			// inwards, their vertex normals point outwards): the side of the face is the side it is shaded from
			Vector3 normal = t.isTriangleNormal() ? t.getWorldNormal() : orientLikeVertexNormals(t.getWorldNormal(), t);
			if (perspectiveContext.getPerspectiveType() == PerspectiveType.ORTHOGRAPHIC) {
				Vector4 forward = camera.getForward();
				return normal.getX() * forward.getX() + normal.getY() * forward.getY() + normal.getZ() * forward.getZ() > 0;
			}
			return facesAway(normal, t.getV1().getWorldPos());
		}

		/**
		 * Is true if triangle is "back face" with regards to its normal, else false
		 * 
		 * @param t the triangle
		 * @return true if triangle normal is in opposite direction of viewer
		 */
		protected boolean isBackFace(Triangle t) {
			// In homogeneous coordinates, the camera direction is Z axis		
			try {

				if (t.isTriangleNormal()) {
					switch (perspectiveContext.getPerspectiveType()) {
					case FRUSTUM:
						// Take any vertex of the triangle -> same result as a triangle is a plan
						return facesAway(t.getWorldNormal(), t.getV1().getWorldPos());
					case ORTHOGRAPHIC:
						// Need only to test the normal in homogeneous coordinate has a non-null positive Z component (hence pointing behind camera)
						return elementTransform.projectNormal(t).getZ()>0;
					default:
						// Should never happen
						break;
					}
					// Should never happen
					return elementTransform.projectNormal(t).getZ()>0;
				} else {
					switch (perspectiveContext.getPerspectiveType()) {
					case FRUSTUM:
						// return true if the Z coord all vertex normals are > 0 (more precise than triangle normal in order to not exclude triangles having visible vertices (sides)
						return facesAway(t.getV1().getWorldNormal(), t.getV1().getWorldPos())
								&& facesAway(t.getV2().getWorldNormal(), t.getV2().getWorldPos())
								&& facesAway(t.getV3().getWorldNormal(), t.getV3().getWorldPos());
					case ORTHOGRAPHIC:
						return t.getV1().getProjNormal().getZ() > 0 && t.getV2().getProjNormal().getZ() > 0 && t.getV3().getProjNormal().getZ() > 0;
					default:
						// Should never happen
						break;
					}
					// Should never happen
					return t.getV1().getProjNormal().getZ() > 0 && t.getV2().getProjNormal().getZ() > 0 && t.getV3().getProjNormal().getZ() > 0;				
				}

			} catch (Exception e) { // If no Vertex normals, then use Triangle normal with same test
				//Vector3 ey = t.getV1().getWorldPos().minus(camera.getEye()).V3();
				//return t.getWorldNormal().dot(ey)>0;
				return elementTransform.projectNormal(t).getZ()>0;
			}
		}
	}

	/**
	 * The direction from the scene towards the eye, for the specular highlights and the reflections, when it is the same
	 * for every point: in an orthographic projection, all the rays of the view are parallel to the line of sight, as if
	 * the eye were infinitely far away. Read from the camera at each frame.
	 *
	 * @return the unit vector opposite to the line of sight of the camera, or null for a frustum, where the direction
	 *         goes from each point to the eye
	 * @since Dec 2026
	 */
	private Vector3 parallelViewer() {
		if (perspectiveContext.getPerspectiveType() != PerspectiveType.ORTHOGRAPHIC) return null;
		Vector4 forward = camera.getForward();
		return new Vector3(-forward.getX(), -forward.getY(), -forward.getZ()).normalize();
	}

	/**
	 * Rasterization stage: executes the commands of the DrawList, in the order the geometry stage added them, then
	 * empties it. The faces go through the TriangleRasterizer and a FragmentConsumer (with lighting or not), the
	 * edges and normal vectors through the ScreenLineRenderer.
	 *
	 * With several threads (RenderContext.setRenderThreads()), the faces and the depth-tested edges are shared between
	 * them by bands of the screen (BandRasterizer), giving the same image. A list with the edges of the LINE rendering
	 * type or with normals is executed by the rendering thread alone: they are drawn through the Graphics2D of the
	 * GUIView, which is not thread-safe.
	 */
	private void rasterizeDrawList() {
		BandRasterizer bands = getBandRasterizer();
		if (drawList.hasOnlyFaces()) {
			sortFrontToBack();
		}
		if (bands != null && drawList.canRunInBands()) {
			bands.rasterize(drawList, perspectiveContext, mainZBuffer, this::rasterizeFace, stats);
		} else {
			rasterizeDrawListSequentially();
		}
		drawList.clear();
	}

	/**
	 * Sorts the faces of the DrawList from the nearest to the farthest (performance audit R5), by the depth of their
	 * nearest corner (W, the eye distance, under a frustum projection; Z under an orthographic one). The depth test
	 * then rejects most hidden pixels BEFORE they are shaded, instead of shading them and covering them later with a
	 * nearer face: on UrbanScape, about half of the shaded pixels were hidden afterwards.
	 *
	 * Only the order changes, not the result: each pixel still shows the nearest face. Two faces at exactly the same
	 * depth on a pixel (coplanar faces) may come out the other way round. A list with edges or normals is not sorted:
	 * the lines must be drawn after the faces they are over.
	 */
	private void sortFrontToBack() {
		boolean frustum = perspectiveContext.getPerspectiveType() == PerspectiveType.FRUSTUM;
		BandRasterizer bands = getBandRasterizer();
		// The threads of the rasterization share the depths and the sort (null: the rendering thread alone)
		BandRasterizer.runChunks(bands, drawList.size(), (chunk, from, end) -> {
			for (int i = from; i < end; i++) {
				DrawList.Command command = drawList.get(i);
				Vector4 p1 = command.triangle.getV1().getProjPos();
				Vector4 p2 = command.triangle.getV2().getProjPos();
				Vector4 p3 = command.triangle.getV3().getProjPos();
				command.depth = frustum
						? Math.min(p1.getW(), Math.min(p2.getW(), p3.getW()))
						: Math.min(p1.getZ(), Math.min(p2.getZ(), p3.getZ()));
			}
		});
		drawList.sortByDepth(bands);
	}

	/**
	 * Executes the commands of the DrawList in the rendering thread, on the whole screen.
	 */
	private void rasterizeDrawListSequentially() {
		for (int i = 0; i < drawList.size(); i++) {
			DrawList.Command command = drawList.get(i);
			Triangle t = command.triangle;
			switch (command.kind) {
			case FILL_SHADED:
			case FILL_UNLIT:
				// TriangleRasterizer's pixel counters accumulate until reset: reset them for each triangle so that
				// recordTriangle() below receives THIS triangle's counts (as the former Rasterizer facade did).
				// Without it, every triangle re-added all the pixels of the previous ones (quadratic inflation of
				// the pixel statistics, e.g. 5 billion "rendered pixels" for a single 1280x720 frame).
				triangleRasterizer.resetStats();
				rasterizeFace(command, triangleRasterizer);
				stats.recordTriangle(triangleRasterizer.getRasterizedLines(), triangleRasterizer.getRenderedPixels(), triangleRasterizer.getDiscardedPixels());
				break;
			case EDGES:
				screenLineRenderer.drawTriangleEdges(t, command.lineColor);
				break;
			case EDGES_DEPTH_TESTED:
				screenLineRenderer.drawTriangleEdgesDepthTested(t, command.lineColor, mainZBuffer, command.edgeMask);
				break;
			case NORMALS:
				displayNormalVectors(t);
				break;
			}
		}
	}

	/**
	 * @return the number of threads of the rasterization: RenderContext.getRenderThreads(), or the number of
	 *         processors for RenderContext.RENDER_THREADS_AUTO
	 */
	public int getRenderThreads() {
		int threads = renderContext.getRenderThreads();
		return threads == RenderContext.RENDER_THREADS_AUTO ? Runtime.getRuntime().availableProcessors() : threads;
	}

	/**
	 * @return the threads of the rasterization (main pass and shadow maps), created when first needed and again
	 *         only if their number changes, or null if there is only one (the rendering thread)
	 */
	private BandRasterizer getBandRasterizer() {
		int threads = getRenderThreads();
		if (threads <= 1) {
			close();
			return null;
		}
		if (bandRasterizer == null || bandRasterizer.getThreads() != threads) {
			close();
			bandRasterizer = new BandRasterizer(threads);
		}
		return bandRasterizer;
	}

	/**
	 * Stops the rasterization threads, if any. Optional: they are daemon threads, which do not prevent the program
	 * from ending, and they are idle between two frames. A RenderEngine rendering again after close() creates new
	 * threads.
	 */
	public void close() {
		if (bandRasterizer != null) {
			bandRasterizer.close();
			bandRasterizer = null;
		}
	}

	/**
	 * Rasterizes the face of a FILL command with the given TriangleRasterizer: the one of the rendering thread, or
	 * the one of a thread of the BandRasterizer, restricted to a band of the screen. The statistics of the face are
	 * left in the rasterizer's counters. An EDGES_DEPTH_TESTED command draws its edges in the same band of rows
	 * (ScreenLineRenderer.drawTriangleEdgesDepthTested()). Called by several threads at the same time: it only reads
	 * the command and the fields of this RenderEngine.
	 *
	 * Clips the face against the near plane first when the camera uses a Frustum projection -- see
	 * NearPlaneClipper's class Javadoc for why Orthographic never needs it (w is always 1, no perspective divide to
	 * blow up). Clipping only cuts geometry: color, material and backface culling were resolved by the geometry
	 * stage from the same unclipped triangle.
	 */
	private void rasterizeFace(DrawList.Command command, TriangleRasterizer rasterizer) {
		Triangle t = command.triangle;
		if (command.kind == DrawList.Kind.EDGES_DEPTH_TESTED) {
			// The edges over a face, in the band of the rasterizer (the whole screen with a single thread)
			screenLineRenderer.drawTriangleEdgesDepthTested(t, command.lineColor, mainZBuffer, command.edgeMask,
					rasterizer.getFirstBandRow(), rasterizer.getEndBandRow());
			return;
		}
		boolean clipped = perspectiveContext.getPerspectiveType() == PerspectiveType.FRUSTUM
				&& !NearPlaneClipper.isInFront(t.getV1(), t.getV2(), t.getV3(), perspectiveContext.getPerspective().getNear());

		// A face out of the band of rows of the rasterizer (or out of the screen) draws nothing: skipped before any
		// work, which matters with several threads, since each band goes through all the faces
		if (!clipped && rasterizer.coversNoRow(t.getV1(), t.getV2(), t.getV3())) return;

		FragmentConsumer consumer = command.kind == DrawList.Kind.FILL_SHADED
				? new ShadingConsumer(command.material, lighting, camera, mainZBuffer, guiView, command.shadows, parallelViewer)
				: new UnlitConsumer(command.material, mainZBuffer, guiView);

		// For an unlit face, the 3 normals are null: no normal or world position interpolation (see TriangleRasterizer)
		Vector4 tx1 = command.textured ? t.getTexVec1() : null;
		Vector4 tx2 = command.textured ? t.getTexVec2() : null;
		Vector4 tx3 = command.textured ? t.getTexVec3() : null;

		if (clipped) {
			for (NearPlaneClipper.ClippedTriangle ct : NearPlaneClipper.clip(t.getV1(), t.getV2(), t.getV3(),
					command.normal1, command.normal2, command.normal3, tx1, tx2, tx3, perspectiveContext.getPerspective().getNear())) {
				rasterizer.rasterize(ct.v1, ct.v2, ct.v3, ct.n1, ct.n2, ct.n3, ct.t1, ct.t2, ct.t3, consumer);
			}
		} else {
			rasterizer.rasterize(t, command.normal1, command.normal2, command.normal3, tx1, tx2, tx3, consumer);
		}
	}

	/**
	 * @return true if only the sharp edges, the borders and the silhouettes are to be drawn (RenderContext.setEdgeAngle())
	 */
	private boolean sharpEdgesOnly() {
		return renderContext.getEdgeAngle() > 0;
	}

	/**
	 * The topology of the edges of an Element (see EdgeTopology), computed the first time it is asked for, and again if
	 * the Element has a different number of triangles.
	 */
	private EdgeTopology edgeTopology(Element e) {
		EdgeTopology topology;
		synchronized (edgeTopologies) { // Asked for by the GeometryStages of several threads, each for its own Elements
			topology = edgeTopologies.get(e);
			if (topology == null || !topology.isFor(e)) {
				topology = new EdgeTopology(e);
				edgeTopologies.put(e, topology);
			}
		}
		topology.setSharpAngle(renderContext.getEdgeAngle());
		return topology;
	}

	/**
	 * Is true if a surface of normal n (world space) at the point p (world space) faces away from the eye of the
	 * camera, i.e. if n points the same way as the vector from the eye to p: n . (p - eye) &gt; 0
	 */
	private boolean facesAway(Vector3 n, Vector4 p) {
		return n.dot(new Vector3(camera.getEye(), p)) > 0;
	}
	

	public void displayLandMarkLines() {
		// Entirely in world space -- no Model matrix involved (drawVector uses View*Projection
		// only), so there is no need to reset the Model matrix to identity anymore.
		Vector4 origin = Vector4.zeroPoint();
		screenLineRenderer.drawVector(origin, Vector3.xAxis(), renderContext.getLandmarkXColor());
		screenLineRenderer.drawVector(origin, Vector3.yAxis(), renderContext.getLandmarkYColor());
		screenLineRenderer.drawVector(origin, Vector3.zAxis(), renderContext.getLandmarkZColor());
	}
	
	public void displayLandMarkLinesInterpolate() {
		
		final float arrow_length = 1;
		final float arrow_ray = 0.04f;
		final float spear_ray = 0.08f;
		final float spear_length = 0.2f;
		
		// X axis arrow
		Rotation r1 = new Rotation((float)Math.PI/2, Vector4.yAxis());
		Element e1 = createAxisArrow(arrow_length, arrow_ray, spear_length, spear_ray, r1);
		//render(e1, null, renderContext.getLandmarkXColor());
		e1.transform();
		prepare(e1, renderContext.getLandmarkXColor());
		
		// Y axis arrow
		Rotation r2 = new Rotation((float)-Math.PI/2, Vector4.xAxis());
		Element e2 = createAxisArrow(arrow_length, arrow_ray, spear_length, spear_ray, r2);	
		//render(e2, null, renderContext.getLandmarkYColor());
		e2.transform();
		prepare(e2, renderContext.getLandmarkYColor());
	
		// Z axis arrow
		Rotation r3 = null;
		try {
			r3 = new Rotation(Matrix4.identity());
		} catch (NotARotationException e) {
			// Nothing to do - should never happen
			e.printStackTrace();
		}
		Element e3 = createAxisArrow(arrow_length, arrow_ray, spear_length, spear_ray, r3);		
		//render(e3, null, renderContext.getLandmarkZColor());
		e3.transform();
		prepare(e3, renderContext.getLandmarkZColor());

		rasterizeDrawList(); // Draw the 3 arrows now (geometry stage above, rasterization stage here)

	}
	
	public Element createAxisArrow(float arrow_length, float arrow_ray, float spear_length, float spear_ray, Rotation r) {
		int nb_seg =16; 
		Element e = new Element();
		Element l = new Cylinder(arrow_length, arrow_ray, nb_seg);
		Translation tl = new Translation(new Vector3(0, 0, arrow_length/2));
		l.setTransformation(tl);
		Element c = new Cone(spear_length,spear_ray,nb_seg);
		Translation tc = new Translation(new Vector3(0, 0, arrow_length));
		c.setTransformation(tc);
		e.addElement(l);
		e.addElement(c);
		e.setTransformation(r);
		e.build();
		return e;
}
	
	public void displayNormalVectors(Triangle t) {
		// Entirely in world space now (getCenterWorldPos()/getWorldPos() + getWorldNormal()) --
		// the legacy version mixed model-space position (getPos()/getCenter()) with world-space
		// normal (getWorldNormal()) in BOTH branches below, which only happened to look right
		// when an Element's Model matrix was the identity. See the earlier discussion for details.

		if (Tracer.function) Tracer.traceFunction(this.getClass(), "Display normals for triangle. Normal of triangle (null if normal at Vertex level): "+t.getNormal());
		
		if (t.isTriangleNormal()) { // Normal at Triangle level
			if (Tracer.info) Tracer.traceInfo(this.getClass(), "Normal at Triangle level. Normal: "+t.getNormal());
			screenLineRenderer.drawVector(t.getCenterWorldPos(), t.getWorldNormal(), renderContext.getNormalsColor());

		} else { // Normals at Vertex level

			Vertex p1 = t.getV1();
			Vertex p2 = t.getV2();
			Vertex p3 = t.getV3();
			if (Tracer.info) Tracer.traceInfo(this.getClass(), "Normal at Vertex level. V1 normal: " + p1.getNormal() + " V2 normal: " + p2.getNormal() + " V3 normal: " + p3.getNormal());

			screenLineRenderer.drawVector(p1.getWorldPos(), p1.getWorldNormal(), renderContext.getNormalsColor());
			screenLineRenderer.drawVector(p2.getWorldPos(), p2.getWorldNormal(), renderContext.getNormalsColor());
			screenLineRenderer.drawVector(p3.getWorldPos(), p3.getWorldNormal(), renderContext.getNormalsColor());
		}
	}
		
	public void displayLight() {
		// Entirely in world space now, same simplification as displayLandMarkLines().
		Vector4 origin = Vector4.zeroPoint();
		for (int i=0; i<lighting.getDirectionalLights().size(); i++) {
			if (!lighting.getDirectionalLights().get(i).isEnabled()) continue;
			Vector3 lightDirection = lighting.getDirectionalLights().get(i).getLightVectorAtPoint(null);
			screenLineRenderer.drawVector(origin, lightDirection, renderContext.getLightVectorsColor());
		}
	}
	
	/**
	 * Switches off the early rejection of the triangles that cover no pixel center (on by default: the images and the
	 * statistics are the same either way, only the time changes). For the tests that compare the two.
	 */
	void setEarlyRejection(boolean on) {
		this.earlyRejection = on;
	}

	public String renderStats() {		
		return "Render Engine - Processed: elements: "+nbe+", triangles: "+nbt+". Triangles: displayed: "+nbt_in+" (left out as covering no pixel center: "+nbt_small+"), not displayed: "+nbt_out+", backfacing: "+nbt_bf+"\n"+stats.toString();

	}

	/**
	 * @return the time of each phase of the last frame rendered (see FrameTimer)
	 */
	public FrameTimer getFrameTimer() {
		return frameTimer;
	}

	/** Direct access to the main pass's RasterizerStats for individual counters (lifetime totals, this-frame deltas). */
	public RasterizerStats getRasterizerStats() {
		return stats;
	}

}
