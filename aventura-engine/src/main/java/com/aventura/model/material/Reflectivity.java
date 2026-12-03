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
package com.aventura.model.material;

import java.awt.Color;

/**
 * The reflectivity of common materials, and the tint of the colored metals: named values for
 * Element.setReflectionMap() and Element.setSpecularColor(), so that a scene reads as what it is made of.
 *
 * <pre>
 *   gear.setReflectionMap(studio, Reflectivity.STEEL);          // polished steel
 *   ring.setSpecularColor(Reflectivity.GOLD_TINT);              // a gold ring: reflects in yellow
 *   ring.setReflectionMap(studio, Reflectivity.GOLD);
 *   varnished.setReflectionMap(studio, Reflectivity.VARNISH);   // a varnish: hardly any reflection face on
 *   gear.setReflectionMap(studio, Reflectivity.STEEL * 0.6f);   // tuned from a base, or any float
 * </pre>
 *
 * <b>The reflectivity is F0</b>, the part of the light a surface reflects face on (see Element.setReflectionMap()); the
 * Fresnel term raises it to 1 at grazing angles. The values are the physical ones, measured, in two families:
 * <ul>
 * <li><b>The dielectrics</b> (non metals: water, glass, plastics, paints, varnishes, stone, wood) reflect little face
 *     on, nearly all about 4 %, without tint: the light they do not reflect enters them, and comes out as their diffuse
 *     color. Their reflection is seen at grazing angles, through the Fresnel term. Their specular color is white.</li>
 * <li><b>The metals</b> reflect much face on, from about 50 % (iron) to 95 % (silver), and absorb what they do not
 *     reflect: they have little diffuse color of their own (keep it dark), and their reflection is their color. Gold,
 *     copper, brass and nickel reflect more red than blue: their tint (GOLD_TINT...) is to be given as the specular
 *     color of the Element, which tints the reflection and the highlights. The gray metals take a nearly white tint.</li>
 * </ul>
 * For a metal, F0 is given for its brightest channel and the tint gives the others: the reflection of each channel is
 * reflectivity x tint, as measured.
 * <p>
 * <b>These are starting points.</b> The engine adds the reflection on top of the lighting, the diffuse included,
 * instead of sharing the light between the two as a physically based renderer does: with the physical values, a metal
 * with a diffuse color that is not dark enough looks too bright, a mirror more than a part. Lower the reflectivity
 * (STEEL * 0.6f: the gears of the GearboxShowcase demo) or darken the diffuse color; the reflection can also be blurred,
 * which these values do not give (see Element.setReflectionMap(Texture, float, float)).
 * <p>
 * Values: approximate, from the tables of F0 used in physically based rendering, computed from the measured indices of
 * refraction of the materials; the tints are the ratios of the three channels to the brightest one.
 *
 * @author Olivier BARRY
 * @since Dec 2026
 */
public final class Reflectivity {

	// ------------------------------------------------------------------
	// The dielectrics: little reflection face on, no tint
	// ------------------------------------------------------------------

	/** Water: 2 % face on (a lake seen at one's feet shows its bottom, seen far away it reflects the sky). */
	public static final float WATER = 0.02f;
	/** Nearly all the non metals: about 4 % face on. */
	public static final float DIELECTRIC = 0.04f;
	/** A plastic: as DIELECTRIC. */
	public static final float PLASTIC = DIELECTRIC;
	/** A varnish, a lacquer, a glossy paint: as DIELECTRIC. */
	public static final float VARNISH = DIELECTRIC;
	/** A glass: as DIELECTRIC. */
	public static final float GLASS = DIELECTRIC;
	/** A diamond, a gem: 17 %, the highest of the dielectrics (hence its sparkle). */
	public static final float DIAMOND = 0.17f;

	// ------------------------------------------------------------------
	// The metals: much reflection face on, their color is their reflection
	// ------------------------------------------------------------------

	/** Iron, cast iron. Tint: IRON_TINT. */
	public static final float IRON = 0.58f;
	/** Chrome. Tint: CHROME_TINT. */
	public static final float CHROME = 0.55f;
	/** Steel, stainless steel. Tint: STEEL_TINT. */
	public static final float STEEL = 0.56f;
	/** Nickel. Tint: NICKEL_TINT. */
	public static final float NICKEL = 0.66f;
	/** Brass. Tint: BRASS_TINT. */
	public static final float BRASS = 0.91f;
	/** Copper. Tint: COPPER_TINT. */
	public static final float COPPER = 0.95f;
	/** Gold: its red is reflected nearly entirely. Tint: GOLD_TINT. */
	public static final float GOLD = 1f;
	/** Aluminium. Tint: ALUMINIUM_TINT. */
	public static final float ALUMINIUM = 0.92f;
	/** Silver: the most reflective of the metals. Tint: SILVER_TINT. */
	public static final float SILVER = 0.97f;

	// ------------------------------------------------------------------
	// The tints of the metals: their specular color (Element.setSpecularColor())
	// ------------------------------------------------------------------

	/** The tint of the dielectrics: none, they reflect the light as it comes. */
	public static final Color DIELECTRIC_TINT = Color.WHITE;
	/** Iron: a hardly bluish white. */
	public static final Color IRON_TINT = new Color(248, 249, 255);
	/** Chrome: white. */
	public static final Color CHROME_TINT = new Color(252, 255, 254);
	/** Steel: a hardly bluish white. */
	public static final Color STEEL_TINT = new Color(250, 252, 255);
	/** Nickel: a warm white. */
	public static final Color NICKEL_TINT = new Color(255, 235, 203);
	/** Brass: yellow. */
	public static final Color BRASS_TINT = new Color(255, 219, 118);
	/** Copper: orange pink. */
	public static final Color COPPER_TINT = new Color(255, 170, 144);
	/** Gold: yellow orange. */
	public static final Color GOLD_TINT = new Color(255, 195, 86);
	/** Aluminium: white. */
	public static final Color ALUMINIUM_TINT = new Color(252, 254, 255);
	/** Silver: a hardly warm white. */
	public static final Color SILVER_TINT = new Color(255, 252, 240);

	private Reflectivity() {
		// Only constants
	}
}
