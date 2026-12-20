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
package com.aventura.io.json;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import com.aventura.context.RenderContext;
import com.aventura.io.Lens;
import com.aventura.io.ModelDocument;
import com.aventura.io.Rendering;
import com.aventura.io.SceneCamera;
import com.aventura.io.Shot;
import com.aventura.io.json.dto.CameraDto;
import com.aventura.io.json.dto.LensDto;
import com.aventura.io.json.dto.RenderingDto;
import com.aventura.io.json.dto.ShotDto;
import com.aventura.math.vector.Vector4;

/**
 * The mapper of the writer for the cameras, the renderings and the shots of a document: turns them into their DTOs
 * (Data Transfer Objects). A shot designates its camera and its rendering by their names, unique in a document (its
 * builder sees to it). A value equal to its default is not written.
 */
final class SceneToDto {

	/** The defaults of the options of a rendering: those of a new RenderContext */
	private static final RenderContext DEFAULTS = new RenderContext();

	private SceneToDto() {
	}

	/** @return the cameras of the document, null if none */
	static List<CameraDto> cameras(ModelDocument document) {
		if (document.getCameras().isEmpty()) return null;
		List<CameraDto> cameras = new ArrayList<>();
		for (SceneCamera c : document.getCameras()) {
			Vector4 up = c.getUp();
			boolean zUp = up.getX() == 0 && up.getY() == 0 && up.getZ() == 1;
			cameras.add(new CameraDto(c.getName(), xyz(c.getEye()), xyz(c.getPoi()), zUp ? null : xyz(up), lens(c.getLens())));
		}
		return cameras;
	}

	private static float[] xyz(Vector4 v) {
		return new float[] { v.getX(), v.getY(), v.getZ() };
	}

	private static LensDto lens(Lens l) {
		return new LensDto(l.type().name(), l.left(), l.right(), l.bottom(), l.top(), l.near(), l.far());
	}

	/** @return the renderings of the document, null if none */
	static List<RenderingDto> renderings(ModelDocument document) {
		if (document.getRenderings().isEmpty()) return null;
		List<RenderingDto> renderings = new ArrayList<>();
		for (Rendering r : document.getRenderings()) {
			RenderContext c = r.getContext();
			renderings.add(new RenderingDto(r.getName(), c.getRenderingType().name(),
					differs(c.isRenderingLines(), DEFAULTS.isRenderingLines()),
					differs(c.isBackFaceCulling(), DEFAULTS.isBackFaceCulling()),
					differs(c.isTextureProcessing(), DEFAULTS.isTextureProcessing()),
					differs(c.isShadowing(), DEFAULTS.isShadowing()),
					differs(c.isReflections(), DEFAULTS.isReflections()),
					differs(c.isFresnel(), DEFAULTS.isFresnel()),
					c.getEdgeAngle() == DEFAULTS.getEdgeAngle() ? null : c.getEdgeAngle(),
					color(c.getEdgeColor(), DEFAULTS.getEdgeColor()),
					differs(c.isLightGlow(), DEFAULTS.isLightGlow()),
					c.getLightGlowMode() == null ? null : c.getLightGlowMode().name(),
					differs(c.isAtmosphere(), DEFAULTS.isAtmosphere()),
					differs(c.isMipmapping(), DEFAULTS.isMipmapping()),
					c.getLightShafts(), // null: not forced
					color(c.getMonochromeColor(), DEFAULTS.getMonochromeColor())));
		}
		return renderings;
	}

	private static Boolean differs(boolean value, boolean defaultValue) {
		return value == defaultValue ? null : value;
	}

	private static String color(Color value, Color defaultValue) {
		return value == null || value.equals(defaultValue) ? null : JsonColors.toText(value);
	}

	/** @return the shots of the document, null if none */
	static List<ShotDto> shots(ModelDocument document) {
		if (document.getShots().isEmpty()) return null;
		List<ShotDto> shots = new ArrayList<>();
		for (Shot s : document.getShots()) {
			shots.add(new ShotDto(s.name(), s.camera().getName(), s.rendering().getName()));
		}
		return shots;
	}

	/** @return the name of the default shot, null if none */
	static String defaultShot(ModelDocument document) {
		return document.getDefaultShot() == null ? null : document.getDefaultShot().name();
	}
}
