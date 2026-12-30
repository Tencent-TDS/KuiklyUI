/*
 * Tencent is pleased to support the open source community by making KuiklyUI
 * available.
 * Copyright (C) 2026 Tencent. All rights reserved.
 * Licensed under the License of KuiklyUI;
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * https://github.com/Tencent-TDS/KuiklyUI/blob/main/LICENSE
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.tencent.kuikly.compose.ui

import com.tencent.kuikly.compose.ui.geometry.Offset
import com.tencent.kuikly.compose.ui.geometry.Size
import com.tencent.kuikly.compose.ui.graphics.Brush
import com.tencent.kuikly.compose.ui.graphics.Color
import com.tencent.kuikly.compose.ui.graphics.drawscope.Stroke
import com.tencent.kuikly.compose.ui.graphics.toKuiklyColor
import com.tencent.kuikly.core.nvi.serialization.json.JSONObject
import com.tencent.kuikly.core.views.CanvasRadialGradient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val RADIAL_PREFIX = "radial-gradient"

/** Gradient JSON payload carried by a fillStyle / strokeStyle command. */
private fun RecordedCommand.gradientParams(prefix: String = RADIAL_PREFIX): JSONObject {
    val style = json().optString("style")
    assertTrue(style.startsWith(prefix), "expected $prefix style, got: $style")
    return JSONObject(style.substring(prefix.length))
}

/**
 * Pins the wire format between the Compose brush / core canvas gradient objects and the
 * `fillStyle` / `strokeStyle` commands consumed by every platform renderer.
 */
class KuiklyCanvasGradientLoweringTest {

    @Test
    fun coreRadialGradientSerializesTwoCirclesAndColorStops() {
        val gradient = CanvasRadialGradient(10f, 20f, 0f, 30f, 40f, 50f)
        gradient.addColorStop(0f, com.tencent.kuikly.core.base.Color.RED)
        gradient.addColorStop(1f, com.tencent.kuikly.core.base.Color.BLUE)
        val params = JSONObject(gradient.toString().substring(RADIAL_PREFIX.length))
        assertEquals(10.0, params.optDouble("x0"))
        assertEquals(20.0, params.optDouble("y0"))
        assertEquals(0.0, params.optDouble("r0"))
        assertEquals(30.0, params.optDouble("x1"))
        assertEquals(40.0, params.optDouble("y1"))
        assertEquals(50.0, params.optDouble("r1"))
        assertEquals(
            "${com.tencent.kuikly.core.base.Color.RED} 0.0,${com.tencent.kuikly.core.base.Color.BLUE} 1.0",
            params.optString("colorStops")
        )
    }

    @Test
    fun radialBrushFillLowersToRadialGradientStyleInDensityIndependentUnits() {
        withCanvasFixture { fixture ->
            fixture.draw {
                drawRect(
                    brush = Brush.radialGradient(
                        listOf(Color.Red, Color.Blue),
                        center = Offset(100f, 100f),
                        radius = 80f
                    ),
                    size = Size(200f, 200f)
                )
            }
            val fillStyles = fixture.commandsNamed("fillStyle")
            assertEquals(1, fillStyles.size)
            val params = fillStyles.single().gradientParams()
            // density = 2 in the fixture: pixels are divided back to dp
            assertEquals(50.0, params.optDouble("x0"))
            assertEquals(50.0, params.optDouble("y0"))
            assertEquals(0.0, params.optDouble("r0"))
            assertEquals(50.0, params.optDouble("x1"))
            assertEquals(50.0, params.optDouble("y1"))
            assertEquals(40.0, params.optDouble("r1"))
            assertEquals(
                "${Color.Red.toKuiklyColor()} 0.0,${Color.Blue.toKuiklyColor()} 1.0",
                params.optString("colorStops")
            )
            assertEquals("fill", fixture.commandNames().last())
        }
    }

    @Test
    fun radialBrushStrokeLowersToStrokeStyleAndKeepsStops() {
        withCanvasFixture { fixture ->
            fixture.draw {
                drawRect(
                    brush = Brush.radialGradient(
                        0.2f to Color.Red,
                        0.8f to Color.Green,
                        center = Offset.Zero,
                        radius = 100f
                    ),
                    size = Size(200f, 200f),
                    style = Stroke(width = 4f)
                )
            }
            val strokeStyles = fixture.commandsNamed("strokeStyle")
            assertEquals(1, strokeStyles.size)
            val params = strokeStyles.single().gradientParams()
            assertEquals(50.0, params.optDouble("r1"))
            assertEquals(
                "${Color.Red.toKuiklyColor()} 0.2,${Color.Green.toKuiklyColor()} 0.8",
                params.optString("colorStops")
            )
            assertTrue(fixture.commandsNamed("fillStyle").isEmpty())
        }
    }

    @Test
    fun drawLineWithRadialBrushUsesGradientStrokeStyle() {
        withCanvasFixture { fixture ->
            fixture.draw {
                drawLine(
                    brush = Brush.radialGradient(listOf(Color.Red, Color.Blue), radius = 40f),
                    start = Offset.Zero,
                    end = Offset(100f, 0f),
                    strokeWidth = 2f
                )
            }
            val params = fixture.commandsNamed("strokeStyle").single().gradientParams()
            // center defaults to the center of the 200x200 drawing area => 100px / density 2
            assertEquals(50.0, params.optDouble("x1"))
            assertEquals(50.0, params.optDouble("y1"))
            assertEquals(20.0, params.optDouble("r1"))
        }
    }

    @Test
    fun linearBrushStillLowersToLinearGradientStyle() {
        withCanvasFixture { fixture ->
            fixture.draw {
                drawRect(
                    brush = Brush.linearGradient(
                        listOf(Color.Red, Color.Blue),
                        start = Offset.Zero,
                        end = Offset(100f, 0f)
                    ),
                    size = Size(200f, 200f)
                )
            }
            val params = fixture.commandsNamed("fillStyle").single().gradientParams("linear-gradient")
            assertEquals(0.0, params.optDouble("x0"))
            assertEquals(50.0, params.optDouble("x1"))
            assertTrue(fixture.commandsNamed("strokeStyle").isEmpty())
        }
    }

    @Test
    fun radialGradientWithoutStopsSerializesEmptyColorStops() {
        // The object-style API is a value object: no bridge command is emitted until a style is applied.
        val gradient = CanvasRadialGradient(0f, 0f, 0f, 0f, 0f, 10f)
        val params = JSONObject(gradient.toString().substring(RADIAL_PREFIX.length))
        assertEquals("", params.optString("colorStops"))
        assertEquals(10.0, params.optDouble("r1"))
    }

    @Test
    fun radialBrushWithNonFiniteCenterFallsBackToDrawingCenter() {
        withCanvasFixture { fixture ->
            fixture.draw {
                drawRect(
                    brush = Brush.radialGradient(
                        listOf(Color.Red, Color.Blue),
                        center = Offset.Infinite,
                        radius = 40f
                    ),
                    size = Size(200f, 100f)
                )
            }
            val params = fixture.commandsNamed("fillStyle").single().gradientParams()
            // CanvasFixture defaults to 200x200px at density = 2 -> center falls back to (50dp, 50dp)
            assertEquals(50.0, params.optDouble("x0"))
            assertEquals(50.0, params.optDouble("y0"))
            assertEquals(50.0, params.optDouble("x1"))
            assertEquals(50.0, params.optDouble("y1"))
            assertEquals(20.0, params.optDouble("r1"))
        }
    }
}
