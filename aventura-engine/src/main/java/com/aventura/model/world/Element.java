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
package com.aventura.model.world;

import java.awt.Color;
import java.util.ArrayList;

import com.aventura.math.transform.Transformable;
import com.aventura.math.transform.Transformation;
import com.aventura.math.vector.Matrix4;
import com.aventura.math.vector.Vector4;
import com.aventura.model.texture.Texture;
import com.aventura.model.world.shape.Generable;
import com.aventura.model.world.shape.Shape;
import com.aventura.model.world.triangle.Triangle;

/**
 * This class is the class representing a base element of the world. An element can be a Sphere, a Box, a Cube or a much complex thing.
 * This element is made of multiple Triangles all made of Vertices.
 * 
 * An element is then positioned in the World through a Transformation applied to all vertices / triangles (see below). This transformation
 * is an attribute of the Element.
 * 
 * An element can be recursively made of sub-elements, this can be useful to build complex elements made of more basic forms. This then
 *  builds a tree of elements.
 * 
 * This class is derived to provide the basic geometries (cubes, sphere, cylinder, etc.) or can be derived by the application to create
 * more specialized objects.
 * 
 * 
 * Each Element is positioned within the World by a specific Transformation :
 * 
 *     +-----------------------+
 *     |  Element Coordinates  |
 *     +-----------------------+
 *                 |
 *                 |   [Model Matrix] 4x4 Transformation Matrix
 *                 v
 *      +---------------------+
 *      |  World Coordinates  |
 *      +---------------------+
 *
 * The Model Matrix will transform the Model into the World through the following operations: 
 * 		1) scaling
 * 		2) Rotation
 * 		3) Translation

 *  * This can be modeled as follows :
 * 
 *  	TransformedVector = [TranslationMatrix * RotationMatrix * ScaleMatrix] * OriginalVector
 *  	TransformedVector = [4x4 Transformation Matrix] * OriginalVector
 *

 * In case of sub-elements, the matrix will transform the SubElement coordinates into its father Element coordinates.
 * Hence the transformation to the world is done recursively:
 * 
 *     +--------------------------+
 *     |  SubElement Coordinates  |
 *     +--------------------------+
 *                  |
 *                  |   [SubElement Matrix] 4x4 Transformation Matrix
 *                  v
 *      +-----------------------+
 *      |  Element Coordinates  |
 *      +-----------------------+
 *                  |
 *                  |   [Element Matrix] 4x4 Transformation Matrix
 *                  v
 *       +---------------------+
 *       |  World Coordinates  |
 *       +---------------------+
 * 
 * Leading to :
 *  	TransformedVector = [Element Matrix] * [SubElement Matrix] * OriginalVector
 *  And recursively (L0, L1, ...Ln figuring the level of depth of the sub-element in the hierachy) :
 *  	TransformedVector = [Element Matrix (L0)] * [SubElement Matrix (L1)] * ... * [SubElement Matrix (Ln)] * OriginalVector
 *  
 *  Note that although the Transformation matrix is owned by the Element, the transformation of the vectors (Vertices) is performed
 *  by the Render Engine when necessary and the way it is configured for.
 *  
 *     +---------------+
 *     |    Element    |    Color attribute (and emission: color, map), inherited by the sub-elements
 *     +---------------+
 *             ^ 0
 *             |     1 Element contains [0..n] Triangles
 *             | n
 *     +---------------+    Color attribute -> overrides Element's color if set (emission too)
 *     |    Triangle   |    Normal attribute -> to be used if specifically indicated (flag triangleNormal set to true) or if FLAT rendering
 *     +---------------+
 *             ^ 1
 *             |     1 Triangle contains exactly 3 Vertices
 *             | 3
 *      +-------------+     Color attribute -> overrides Triangle and Element's color if set
 *      |   Vertex    |     Normal attribute -> this is default behavior
 *      +-------------+
 *  
 *
 * @author Olivier BARRY
 * @since March 2016
 *
 */
public class Element implements Transformable, Shape, Generable {
	
	private static int ID = 1; // Single ID to identify any Element. Is incremented.
	
	protected static final String ELEMENT_DEFAULT_NAME = "element";
	protected String name;
	protected int id;
	
	protected Element parent = null; // parent of this Element in hierarchy, null if this is World (first level Element)
	protected ArrayList<Element> subelements; // To create a hierarchy of elements - not necessarily used
	protected ArrayList<Triangle> triangles;  // Triangles related to this element
	protected ArrayList<Vertex> vertices;     // Vertices of this element (also referenced by the triangles)
	
	protected Transformation transform;  // Element to World Transformation Matrix (Model Matrix)
	protected Transformation full; // Full combined transformation for this Element from World (Model Matrix)
	boolean hasTransformation = false; // To know if the Element is genuine (default) or transformed
	
	// Colors and specular reflection characteristics
	protected Color elementColor = null; // Color of the element unless specified at Triangle or Vertex level (lowest level priority)
	protected Color specularColor = null; // Specular reflection color for this Element
	protected float specularExponent = 0; // Specular exponent
	// Light emitted by the surface itself (see setEmissionColor(), setEmissionMap()), unless specified at Triangle level
	protected Color emissionColor = null;
	protected Texture emissionMap = null;
	protected Texture specularMap = null;       // See setSpecularMap()
	protected Texture reflectionMap = null;     // See setReflectionMap()
	protected float reflectivity = 0, reflectionBlur = 0;
	
	// Topology
	protected boolean isClosed = false; // Defines if the Element is a closed element or not in order to eliminate or not its back faces (internal to the closed element thus not visible)
		
	/**
	 * Create an open Element (not closed)
	 * 
	 * @param isClosed a boolean indicated if Element is closed (true) or not (false)
	 */
	public Element() {
		id = ID++;
		this.name = ELEMENT_DEFAULT_NAME + id;
		this.triangles = new ArrayList<Triangle>();
		this.vertices = new ArrayList<Vertex>();
		this.transform = new Transformation(Matrix4.identity()); // By default
		this.full = new Transformation(Matrix4.identity()); // By default
	}

	/**
	 * Create an open Element (not closed)
	 * 
	 * @param isClosed a boolean indicated if Element is closed (true) or not (false)
	 */
	public Element(String name) {
		id = ID++;
		this.name = name + id;
		this.triangles = new ArrayList<Triangle>();
		this.vertices = new ArrayList<Vertex>();
		this.transform = new Transformation(Matrix4.identity()); // By default
		this.full = new Transformation(Matrix4.identity()); // By default
	}

	/**
	 * Create an Element defining its "closeness" that is wether it is closed or open
	 * 
	 * @param isClosed a boolean indicated if Element is closed (true) or not (false)
	 */
	public Element(boolean isClosed) {
		id = ID++;
		this.name = ELEMENT_DEFAULT_NAME + id;
		this.triangles = new ArrayList<Triangle>();
		this.vertices = new ArrayList<Vertex>();
		this.transform = new Transformation(Matrix4.identity()); // By default
		this.full = new Transformation(Matrix4.identity()); // By default
		this.isClosed = isClosed;
	}
	
	/**
	 * Create an Element defining its "closeness" that is wether it is closed or open
	 * 
	 * @param isClosed a boolean indicated if Element is closed (true) or not (false)
	 */
	public Element(String name, boolean isClosed) {
		id = ID++;
		this.name = name + id;
		this.triangles = new ArrayList<Triangle>();
		this.vertices = new ArrayList<Vertex>();
		this.transform = new Transformation(Matrix4.identity()); // By default
		this.full = new Transformation(Matrix4.identity()); // By default
		this.isClosed = isClosed;
	}

	public boolean isLeaf() {
		if (subelements == null) {
			return true;
		} else {
			return false;
		}
	}
	
	public ArrayList<Element> getSubElements() {
		return subelements;
	}
	
	public void setParent(Element e) {
		parent = e;
		// Recompute "full" for this Element AND recursively for its whole existing subtree (not just
		// this single level): if this Element already had sub-Elements attached before being (re)parented
		// (e.g. a standalone sub-group built first, then attached via addElement()), their "full" was
		// computed relative to the OLD parent chain (or no parent at all) and would otherwise stay stale,
		// silently producing wrong world positions for grandchildren until some later, unrelated call to
		// setTransformation()/combineTransformation() happened to refresh the whole subtree as a side
		// effect. propagateTransformation() already does exactly this recursively -- see its own Javadoc.
		propagateTransformation();
	}
	
	public Element getParent() {
		return parent;
	}
	
	public void addElement(Element e) {
		e.setParent(this);
		// If never initialized then create the Array
		if (subelements == null) subelements = new ArrayList<Element>();
		this.subelements.add(e);
	}
	
	// ********************
	// ***** Geometry *****
	// ********************

	public void addVertex(Vertex v) {
		this.vertices.add(v);
	}
	
	/**
	 * Create and return Vertex
	 * This method should necessary be used to create any Vertex' Element since it does the needful to put it in the list of vertices of this Element
	 * 
	 * @return the newly created Vertex
	 */
	public Vertex createVertex() {
		Vertex v = new Vertex();
		addVertex(v);
		return v;
	}
	
	/**
	 * Create and return Vertex
	 * This method should necessary be used to create any Vertex' Element since it does the needful to put it in the list of vertices of this Element
	 * 
	 * @param v4 the position of the Vertex
	 * @return the newly created Vertex
	 */
	public Vertex createVertex(Vector4 v4) {
		Vertex v = new Vertex(v4);
		addVertex(v);
		return v;
	}
	
	/**
	 * Create and return a Mesh of vertices
	 * This method should necessary be used to create a Mesh of vertices since it does the needful to put it in the list of vertices of this Element
	 * 
	 * @param n nb of vertices on width of the Mesh
	 * @param p nb of vertices on height of the Mesh
	 * @return an array of vertices
	 */
	public Vertex[][] createVertexMesh(int n, int p) {
		Vertex[][] mesh = new Vertex[n][p];
		
		for (int i=0; i<n; i++) {
			for (int j=0; j<p; j++) {
				Vertex v = new Vertex();
				addVertex(v);
				mesh[i][j] = v;
			}
		}
		return mesh;
	}
	
	/**
	 * Create and return a line of vertices
	 * This method should necessary be used to create a Mesh of a single line of vertices since it does the needful to put it in the list of vertices of this Element
	 * 
	 * @param n nb of vertices on width of the Mesh
	 * @return an array of vertices
	 */
	public Vertex[] createVertexMesh(int n) {
		Vertex[] mesh = new Vertex[n];

		for (int i=0; i<n; i++) {
			Vertex v = new Vertex();
			addVertex(v);
			mesh[i] = v;
		}
		return mesh;
	}

	public void addTriangle(Triangle t) {
		this.triangles.add(t);
	}
	
	/**
	 * @param triangles
	 */
	public void addTriangles(Triangle [] tri) {
		
		for (int i=0; i<tri.length; i++) {
			addTriangle(tri[i]);
		}
	}
	
	public ArrayList<Triangle> getTriangles() {
		return triangles;
	}
	
	public Triangle getTriangle(int i) {
		return triangles.get(i);
	}
	
	public int getNbTriangles() {
		return triangles.size();
	}

	public ArrayList<Vertex> getVertices() {
		return vertices;
	}
	
	public Vertex getVertex(int i) {
		return vertices.get(i);
	}
	
	/**
	 * The size of this Element and of all its sub-Elements, at every level: number of Elements, triangles and vertices,
	 * depth of the tree, textures used. getNbTriangles() and getNbVertices() only count what this Element owns itself.
	 * The statistics are computed at each call, from the current geometry.
	 */
	public GeometryStatistics getStatistics() {
		return GeometryStatistics.of(this);
	}

	public int getNbVertices() {
		return vertices.size();
	}

	// **************************
	// ***** Transformation *****
	// **************************

	@Override
	public void setTransformation(Transformation transformation) {
		this.transform = transformation;
		this.hasTransformation = true;
		propagateTransformation();
		// TODO implement case this Element has sub-Elements : the new transformation of this Element should be propagated to the "full" transformation of sub-Elements
	}

	@Override
	public void combineTransformation(Transformation transformation) {
		this.transform = new Transformation(transformation.times(this.transform));
		this.hasTransformation = true;
		propagateTransformation();
	}

	@Override
	public Transformation getTransformation() {
		// TODO Auto-generated method stub
		return full;
	}

	/**
	 * The LOCAL transformation of this Element: the one given by setTransformation() and combineTransformation(), from
	 * the Element to its parent (to the World for a root Element), identity by default. It is what a model file has
	 * to store for each Element, since the parents give back the rest when the tree is rebuilt.
	 * <p>
	 * Not to be mistaken with getTransformation(), which returns the accumulated Transformation from the Element to the
	 * World (the local ones of all its ancestors and its own, composed).
	 *
	 * @return the local Transformation of this Element, never null
	 * @since 3.3
	 */
	public Transformation getLocalTransformation() {
		return transform;
	}

	// Transform the World position of the Vertices only
	// Do NOT transform the projected position NOR the normals of the Vertex
	// It is supposed to be used before calculating normals and projecting Elements through RenderEngine
	@Override
	public void transform() {

		for (int i=0; i<vertices.size(); i++) {
			Vertex v = vertices.get(i);
			v.setWorldPos(full.times(v.getPos()));
		}
		// Transform all children's Elements (and recursively)
		subTransform();
	}
	
	protected void propagateTransformation() {
		if (parent!=null) {
			this.full = new Transformation(parent.getTransformation().times(transform));
		} else {
			this.full = new Transformation(transform);
		}
		if (subelements != null) {
			for (int i=0; i<subelements.size(); i++) {
				subelements.get(i).propagateTransformation();
			}
		}		

	}
	
	// ********************************
	// ***** Ligthing and Shading *****
	// ********************************

	public void setColor(Color c) {
		this.elementColor = c;
	}
	
	public Color getColor() {
		return elementColor;
	}

	public void setSpecularColor(Color c) {
		this.specularColor = c;
	}
	
	public Color getSpecularColor() {
		return specularColor;
	}
	
	public void setSpecularExp(float e) {
		this.specularExponent = e;
	}
	
	public float getSpecularExp() {
		return specularExponent;
	}

	/**
	 * Makes this Element emit light by itself: a color added to the shaded color of its surface, whatever the lights
	 * and the shadows. A lamp, a neon tube, an indicator lamp glows in the dark, even with no light near it.
	 * <pre>
	 *   color of the pixel = ambient + sum of the lights (diffuse, specular, shadows) + emission
	 * </pre>
	 * Like the color, the emission is inherited by the sub-elements of this Element, and a Triangle can override it
	 * (Triangle.setEmissionColor()). With an emission map (setEmissionMap()), this color tints the map.
	 * The emission is drawn in the FLAT and INTERPOLATE rendering types; it does not light the other surfaces (it is
	 * not a light: add a PointLight for that).
	 *
	 * @param c the emitted color, null for none (the default)
	 * @since Nov 2026
	 */
	public void setEmissionColor(Color c) {
		this.emissionColor = c;
	}

	public Color getEmissionColor() {
		return emissionColor;
	}

	/**
	 * Gives this Element an emission map: a Texture read at the texture coordinates of its triangles, the same ones as
	 * their texture, whose texels are added to the shaded color, whatever the lights and the shadows. Black texels emit
	 * nothing: only the digits of a dial, the lines of a screen glow. The emission color, if any, tints the map.
	 * <p>
	 * The map is a Texture like any other (see SurfaceMap): its wrap mode, its mipmaps apply. It is often a variant of
	 * the texture of the surface, with its dark parts made black. Inherited by the sub-elements, overridden by a
	 * Triangle (Triangle.setEmissionMap()); ignored on the triangles without texture coordinates, and when the
	 * textures are off (RenderContext.setTextureProcessing()).
	 *
	 * @param map the emission map, null for none (the default)
	 * @since Nov 2026
	 */
	public void setEmissionMap(Texture map) {
		this.emissionMap = map;
	}

	public Texture getEmissionMap() {
		return emissionMap;
	}

	/**
	 * Gives this Element a specular map: a Texture read at the texture coordinates of its triangles, the same ones as
	 * their texture, that multiplies its specular color (setSpecularColor()) texel by texel. Black: no highlight, white:
	 * the full specular color. A worn painted casing is matte where it is painted and shiny where the paint is chipped;
	 * the joints of a stone wall do not shine like the stones; a metal plate shines less where it is dirty.
	 * <p>
	 * A gray map scales the highlights; a colored one tints them. It also scales the reflection of the environment
	 * (setReflectionMap()): what does not shine does not reflect either. Inherited by the sub-elements; ignored on the
	 * triangles without texture coordinates, and when the textures are off (RenderContext.setTextureProcessing()). The
	 * exponent stays the one of the Element.
	 *
	 * @param map the specular map, null for none (the default)
	 * @since Dec 2026
	 */
	public void setSpecularMap(Texture map) {
		this.specularMap = map;
	}

	public Texture getSpecularMap() {
		return specularMap;
	}

	/**
	 * Makes this Element reflect its surroundings, like a polished metal: an environment map, a picture of what is all
	 * around the World, is read in the direction of the reflection of the eye on the surface, and added to its color
	 * (Blinn and Newell, 1976). It is what makes a metal look like a metal: without it, a surface shines only where it
	 * reflects a light, and looks like a plastic everywhere else.
	 * <pre>
	 *   color of the pixel = ambient + sum of the lights (diffuse, specular) + reflection + emission
	 *   reflection = environment(R) . specular color . F,   R = 2 (N.V) N - V
	 * </pre>
	 * <ul>
	 * <li>The map is <b>equirectangular</b>: u goes around the vertical axis Z (u = 0.5 + atan2(y, x) / 2 pi), v from
	 *     the zenith at the top (0) to the nadir at the bottom (1), like a panorama. Its wrap mode should be REPEAT
	 *     (around, the two edges of the panorama meet).</li>
	 * <li>The reflection is tinted by the specular color of the Element and its specular map: a gold reflects in yellow
	 *     (Reflectivity.GOLD_TINT), and a chip of bare metal reflects where the paint does not.</li>
	 * <li>F, the <b>Fresnel term</b> (Schlick's approximation): F = F0 + (1 - F0)(1 - N.V)^5. A surface reflects more at
	 *     grazing angles than facing the eye: F0, the reflectivity given here, is the reflection seen face on; it rises
	 *     to 1 at the silhouettes. It can be switched off (RenderContext.setFresnel()): F is then F0 everywhere.</li>
	 * </ul>
	 * The environment is supposed to be far: it is the same for every point, it is not shadowed, and the Elements do not
	 * reflect each other. Drawn in the FLAT and INTERPOLATE rendering types (with a normal per pixel in INTERPOLATE),
	 * when the reflections are on (RenderContext.setReflections()). Inherited by the sub-elements.
	 *
	 * @param map          the environment map, equirectangular; null for no reflection (the default)
	 * @param reflectivity F0: the part of the environment reflected face on, from 0 to 1: Reflectivity gives the values
	 *                     of the common materials (Reflectivity.STEEL 0.56, Reflectivity.VARNISH 0.04...), and the
	 *                     tints of the colored metals, for setSpecularColor()
	 * @since Dec 2026
	 */
	public void setReflectionMap(Texture map, float reflectivity) {
		setReflectionMap(map, reflectivity, 0);
	}

	/**
	 * Same as setReflectionMap(Texture, float), for a rough metal that reflects blurred: the map is read at a coarser
	 * level of its mipmaps. The mipmaps of the map are built when it is first read.
	 * <p>
	 * <b>The blur is a level of mipmaps.</b> Level 0 is the map itself; each level is half as wide and half as high as
	 * the previous one, each of its texels the average of 2 x 2 texels of the level below, down to a single texel, the
	 * average color of the map. A level is therefore a blur whose width doubles at each step. For an environment map
	 * 512 texels wide (360 degrees, 0.7 degree per texel):
	 * <table>
	 * <caption>The blur and what it looks like</caption>
	 * <tr><th>blur</th><th>a texel covers</th><th>looks like</th></tr>
	 * <tr><td>0</td><td>0.7 degree</td><td>chrome, polished steel: a sharp mirror</td></tr>
	 * <tr><td>1</td><td>1.4 degree</td><td>ground or turned steel: slightly soft</td></tr>
	 * <tr><td>2</td><td>2.8 degrees</td><td>machined: the shapes of the surroundings, blurred</td></tr>
	 * <tr><td>3</td><td>5.6 degrees</td><td>brushed: the soft boxes, still recognizable</td></tr>
	 * <tr><td>4 to 5</td><td>11 to 22 degrees</td><td>satin, cast: light above, dark below, little more</td></tr>
	 * <tr><td>6 and more</td><td>45 degrees and more</td><td>hardly more than the average color of the map</td></tr>
	 * </table>
	 * <ul>
	 * <li><b>Range</b>: from 0 to log2 of the larger side of the map (9 for 512 x 256), the last level. Below 0, the
	 *     reflection is sharp (as 0); beyond the last level, the last level: a uniform tint, the average color.</li>
	 * <li><b>Fractional values</b> blend the two levels around them, linearly (trilinear filtering): 1.3 reads 70 % of
	 *     level 1 and 30 % of level 2. The blur can so be tuned smoothly, at the cost of reading both levels; an integer
	 *     reads one level only.</li>
	 * <li>The blur is the same over the whole Element: it is the finish of the surface, not the distance to it.</li>
	 * </ul>
	 *
	 * @param map          the environment map, equirectangular; null for no reflection (see setReflectionMap(Texture,
	 *                     float))
	 * @param reflectivity F0: the part of the environment reflected face on, from 0 to 1 (see Reflectivity)
	 * @param blur         the level of the mipmaps of the map to read: 0 for the sharpest, up to log2 of its larger side
	 *                     (fractional values blend two levels)
	 * @since Dec 2026
	 */
	public void setReflectionMap(Texture map, float reflectivity, float blur) {
		this.reflectionMap = map;
		this.reflectivity = reflectivity;
		this.reflectionBlur = blur;
	}

	public Texture getReflectionMap() {
		return reflectionMap;
	}

	public float getReflectivity() {
		return reflectivity;
	}

	public float getReflectionBlur() {
		return reflectionBlur;
	}

	public boolean isClosed() {
		return isClosed;
	}
	
	public void setClosing(boolean isClosed) {
		this.isClosed = isClosed;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public int getId() {
		return id;
	}

	public String toString() {
		String element = "Element\n";
		element += "* Name:               " + name + "\n";
		element += "* Id:                 " + id + "\n";
		element += "* Triangles:          " + getNbTriangles() + "\n";
		element += "* Vertices:           " + getNbVertices() + "\n";
		element += "* Element color:      " + getColor() + "\n";
		element += "* Specular color:     " + getSpecularColor() + "\n";
		element += "* Specular exponent:  " + getSpecularExp() + "\n";
		if (emissionColor != null) element += "* Emission color:     " + emissionColor + "\n";
		if (emissionMap != null) element += "* Emission map:       " + emissionMap.getName() + "\n";
		element += "* Is closed:          " + (isClosed ? "yes" : "no") + "\n";
		element += "* Has transformation: " + (hasTransformation ? "yes" : "no");
		if (hasTransformation) element += "\n* Transformation matrix: \n" + transform;
		return element;
	}
	
	// ******************************
	// ***** Normal calculation *****
	// ******************************

	/* (non-Javadoc)
	 * @see com.aventura.model.world.NormalGeneration#calculateNormals()
	 * This method calculate normals of each Triangle.
	 * It is not expected to be used in itself as the calculation of Normals for an Element is Element specific but this can be
	 * used for quick development and test.
	 * This method should be overridden by sub classes and implement calculation specific mechanism. 
	 */
	public void calculateNormals() {
		
		// Compute normals of this Element
		for (int i=0; i<triangles.size(); i++) {
			triangles.get(i).setTriangleNormal(true);
			triangles.get(i).calculateNormal();
		}
		
		// Recursion into sub-Elements is NOT this method's job: it is handled exclusively by
		// build()/rebuild() via subBuild()/subRebuild(), which call the sub-Element's own build()/
		// rebuild() (and therefore its own calculateNormals()) for every sub-Element already. A
		// calculateNormals() override must never call calculateSubNormals() itself -- see Generable's
		// Javadoc for the single rule this codebase follows, and calculateSubNormals()'s own Javadoc
		// below for why it still exists despite that.
	}

	/**
	 * NOT part of the normal build()/rebuild() pipeline, and NOT called by Element.calculateNormals()
	 * or by any shape class in this codebase (recursion into sub-Elements is build()/rebuild()'s job
	 * only, via subBuild()/subRebuild() -- see the single rule documented on Generable.calculateNormals()).
	 * Kept, rather than removed, only for the narrow case of recomputing sub-Element normals in place
	 * without regenerating their geometry (i.e. outside of build()/rebuild() entirely); most callers
	 * should call rebuild() instead.
	 */
	protected void calculateSubNormals() {
		if (subelements != null) {
			for (int i=0; i<subelements.size(); i++) {
				subelements.get(i).calculateNormals();
			}
		}
	}
	// ******************************
	// ***** Normal calculation *****
	// ******************************
	
	public void build() {

		//this.createGeometry();
		this.generateVertices();
		this.generateTriangles();
		this.calculateNormals();
		this.subBuild();
	}
	
	public void rebuild() {
		// Clear the previously created triangles before generating the new set.
		triangles.clear();
		// Do same than generate except Vertices generation as they are assumed to be already existing (and likely modified)
		this.generateTriangles();
		this.calculateNormals();
		this.subRebuild();
		
	}
		
	@Override
	public void generateVertices() {
		// This method should be implemented in specific Element classes
		// Nothing to do for a generic Element that could be used as group of Elements
		
	}

	@Override
	public void generateTriangles() {
		// This method should be implemented in specific Element classes
		// Nothing to do for a generic Element that could be used as group of Elements
		
	}

	protected void subTransform() {
		if (subelements != null) {
			for (int i=0; i<subelements.size(); i++) {
				subelements.get(i).transform();
			}
		}		
	}
	
	protected void subBuild() {
		if (subelements != null) {
			for (int i=0; i<subelements.size(); i++) {
				subelements.get(i).build();
			}
		}		
	}

	protected void subRebuild() {
		if (subelements != null) {
			for (int i=0; i<subelements.size(); i++) {
				subelements.get(i).rebuild();
			}
		}		
	}

//	public void createGeometry() {
//		// This method should be implemented in specific Element classes
//		// Nothing to do for a generic Element that could be used as group of Elements
//	}

	
	// *****************
	// ***** Shape *****
	// *****************

	@Override
	public Element setTopTexture(Texture tex) {
		// TODO Auto-generated method stub
		return null;
	} 

	@Override
	public Element setBottomTexture(Texture tex) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Element setLeftTexture(Texture tex) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Element setRightTexture(Texture tex) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Element setFrontTexture(Texture tex) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Element setBackTexture(Texture tex) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Element setTopColor(Color c) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Element setBottomColor(Color c) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Element setLeftColor(Color c) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Element setRightColor(Color c) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Element setFrontColor(Color c) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Element setBackColor(Color c) {
		// TODO Auto-generated method stub
		return null;
	}

	public float getMaxX() {
		float max = vertices.get(0).getPos().getX();
		for (int i=1; i<vertices.size(); i++) {
			float newmax = vertices.get(i).getPos().getX();
			if (newmax > max) max = newmax;
		}
		return max;
	}

	public float getMaxY() {
		float max = vertices.get(0).getPos().getY();
		for (int i=1; i<vertices.size(); i++) {
			float newmax = vertices.get(i).getPos().getY();
			if (newmax > max) max = newmax;
		}
		return max;
	}

	public float getMaxZ() {
		float max = vertices.get(0).getPos().getZ();
		for (int i=1; i<vertices.size(); i++) {
			float newmax = vertices.get(i).getPos().getZ();
			if (newmax > max) max = newmax;
		}
		return max;
	}

	public float getMinX() {
		float min = vertices.get(0).getPos().getX();
		for (int i=1; i<vertices.size(); i++) {
			float newmin = vertices.get(i).getPos().getX();
			if (newmin < min) min = newmin;
		}
		return min;
	}

	public float getMinY() {
		float min = vertices.get(0).getPos().getY();
		for (int i=1; i<vertices.size(); i++) {
			float newmin = vertices.get(i).getPos().getY();
			if (newmin < min) min = newmin;
		}
		return min;
	}

	public float getMinZ() {
		float min = vertices.get(0).getPos().getZ();
		for (int i=1; i<vertices.size(); i++) {
			float newmin = vertices.get(i).getPos().getZ();
			if (newmin < min) min = newmin;
		}
		return min;
	}

	// ***************************************************
	// ***** World-space bounds (recursive, post-transformation) *****
	// ***************************************************
	// NOTE: unlike getMaxX()/getMaxY()/getMaxZ()/getMinX()/getMinY()/getMinZ() above (which report
	// this Element's own LOCAL extent from getPos(), and do NOT recurse into sub-Elements), the two
	// methods below work in WORLD space (post full transformation, via Vertex.getWorldPos()) and DO
	// recurse -- added for World.getWorldBounds()/getMaxDistance(), which need a genuine scene-wide
	// bound (e.g. for sizing a directional light's shadow box). Left as new methods rather than
	// changing the existing ones' behavior, since other callers may rely on the current
	// local/non-recursive semantics.

	/**
	 * Accumulates this Element's (and recursively its sub-Elements') world-space vertex position
	 * bounds into the given running min/max arrays (each length 3: x, y, z).
	 *
	 * @param min running [minX, minY, minZ], updated in place
	 * @param max running [maxX, maxY, maxZ], updated in place
	 */
	public void accumulateWorldBounds(float[] min, float[] max) {
		for (int i=0; i<vertices.size(); i++) {
			Vector4 p = vertices.get(i).getWorldPos();
			if (p == null) {
				// Not yet transformed (World.worldProject() not called yet) -- skip rather than NPE.
				continue;
			}
			if (p.getX() < min[0]) min[0] = p.getX();
			if (p.getY() < min[1]) min[1] = p.getY();
			if (p.getZ() < min[2]) min[2] = p.getZ();
			if (p.getX() > max[0]) max[0] = p.getX();
			if (p.getY() > max[1]) max[1] = p.getY();
			if (p.getZ() > max[2]) max[2] = p.getZ();
		}
		if (subelements != null) {
			for (int i=0; i<subelements.size(); i++) {
				subelements.get(i).accumulateWorldBounds(min, max);
			}
		}
	}

	/**
	 * Accumulates the max world-space distance from point from across this Element's (and
	 * recursively its sub-Elements') vertices into runningMax[0].
	 *
	 * @param from       the reference point, in world space
	 * @param runningMax running [maxDistance], updated in place
	 */
	public void accumulateMaxDistance(Vector4 from, float[] runningMax) {
		for (int i=0; i<vertices.size(); i++) {
			Vector4 p = vertices.get(i).getWorldPos();
			if (p == null) {
				continue;
			}
			float d = p.distance(from);
			if (d > runningMax[0]) runningMax[0] = d;
		}
		if (subelements != null) {
			for (int i=0; i<subelements.size(); i++) {
				subelements.get(i).accumulateMaxDistance(from, runningMax);
			}
		}
	}

}
