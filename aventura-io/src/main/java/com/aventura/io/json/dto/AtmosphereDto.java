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
package com.aventura.io.json.dto;

import java.util.List;

/**
 * The atmosphere of a World (Atmosphere): its haze and its fogs, and the switches of the two branches. Format 1.1.
 * <p>
 * The engine keeps the switches of the branches private: it only tells whether a branch is drawn (isHaze(), isFog()),
 * which also needs an effect of the branch that is enabled. The writer can therefore tell a switch that is off only
 * when the branch has such an effect; with none, the switch is written as on, its default. Nothing is drawn either way.
 *
 * @param haze   the haze; optional
 * @param hazeOn false when the switch of the branch of the haze is off (Atmosphere.setHaze(false)); optional, on by
 *               default
 * @param fogs   the fogs; optional
 * @param fogOn  false when the switch of the branch of the fogs is off (Atmosphere.setFog(false)); optional, on by
 *               default
 */
public record AtmosphereDto(HazeDto haze, Boolean hazeOn, List<FogDto> fogs, Boolean fogOn) {
}
