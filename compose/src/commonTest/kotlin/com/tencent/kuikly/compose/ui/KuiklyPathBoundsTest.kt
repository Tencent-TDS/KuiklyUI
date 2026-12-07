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

import com.tencent.kuikly.compose.ui.geometry.CornerRadius
import com.tencent.kuikly.compose.ui.geometry.Offset
import com.tencent.kuikly.compose.ui.geometry.Rect
import com.tencent.kuikly.compose.ui.geometry.RoundRect
import com.tencent.kuikly.core.views.PathApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 贝塞尔曲线的包围盒必须由曲线自身的解析极值点决定，而不是控制点：
 * 控制点一般不在曲线上，用它们扩展只会得到偏大的结果。
 */
class KuiklyPathBoundsTest {

    @Test
    fun quadraticBezierBoundsIgnoreControlPointHeight() {
        val path = KuiklyPath()
        path.moveTo(0f, 0f)
        // 控制点 y = 100，曲线最高点只有 50
        path.quadraticBezierTo(50f, 100f, 100f, 0f)

        val bounds = path.getBounds()

        assertEquals(0f, bounds.left)
        assertEquals(100f, bounds.right)
        assertEquals(0f, bounds.top)
        assertEquals(50f, bounds.bottom)
    }

    @Test
    fun cubicBezierBoundsUseCurveExtremum() {
        val path = KuiklyPath()
        path.moveTo(0f, 0f)
        // x 方向单调递增，y 方向在 t = 0.42265 处取到极值 57.735
        path.cubicTo(10f, 100f, 20f, 50f, 30f, 0f)

        val bounds = path.getBounds()

        assertEquals(0f, bounds.left)
        assertEquals(30f, bounds.right)
        assertEquals(0f, bounds.top)
        assertEquals(57.735f, bounds.bottom, 0.01f)
    }

    @Test
    fun boundsContainEverySampledCubicPoint() {
        val path = KuiklyPath()
        path.moveTo(0f, 0f)
        path.cubicTo(30f, 120f, 70f, -60f, 100f, 40f)

        val bounds = path.getBounds()

        for (step in 1 until 100) {
            val t = step / 100f
            val x = cubicAt(0f, 30f, 70f, 100f, t)
            val y = cubicAt(0f, 120f, -60f, 40f, t)
            assertTrue(
                x >= bounds.left - 1e-3f && x <= bounds.right + 1e-3f,
                "sampled x at t=$t escaped bounds: $x not in $bounds"
            )
            assertTrue(
                y >= bounds.top - 1e-3f && y <= bounds.bottom + 1e-3f,
                "sampled y at t=$t escaped bounds: $y not in $bounds"
            )
        }

        // 采样只证明「没有算小」，这里补一条「确实算紧了」：控制点包围盒（y 从 -60 到 120）
        // 明显大于曲线自身范围。
        assertTrue(bounds.bottom < 120f, "control point height must not inflate bounds: $bounds")
        assertTrue(bounds.top > -60f, "control point dip must not inflate bounds: $bounds")
    }

    @Test
    fun boundsContainEverySampledQuadraticPoint() {
        val path = KuiklyPath()
        path.moveTo(0f, 0f)
        path.quadraticBezierTo(120f, -80f, 40f, 90f)

        val bounds = path.getBounds()

        for (step in 1 until 100) {
            val t = step / 100f
            val x = quadraticAt(0f, 120f, 40f, t)
            val y = quadraticAt(0f, -80f, 90f, t)
            assertTrue(
                x >= bounds.left - 1e-3f && x <= bounds.right + 1e-3f,
                "sampled x at t=$t escaped bounds: $x not in $bounds"
            )
            assertTrue(
                y >= bounds.top - 1e-3f && y <= bounds.bottom + 1e-3f,
                "sampled y at t=$t escaped bounds: $y not in $bounds"
            )
        }

        // 控制点包围盒是 x∈[0, 120]、y∈[-80, 90]，曲线自身范围严格更小
        assertTrue(bounds.right < 120f, "control point width must not inflate bounds: $bounds")
        assertTrue(bounds.top > -80f, "control point dip must not inflate bounds: $bounds")
    }

    @Test
    fun collinearCubicFallsBackToEndpoints() {
        val path = KuiklyPath()
        path.moveTo(0f, 0f)
        // 控制点共线，导数的二次项与一次项同时为零，曲线即直线
        path.cubicTo(1f, 1f, 2f, 2f, 3f, 3f)

        val bounds = path.getBounds()

        assertEquals(0f, bounds.left)
        assertEquals(0f, bounds.top)
        assertEquals(3f, bounds.right)
        assertEquals(3f, bounds.bottom)
    }

    @Test
    fun relativeCubicMeasuresFromCurrentPoint() {
        val path = KuiklyPath()
        path.moveTo(10f, 10f)
        path.relativeCubicTo(0f, 100f, 0f, 100f, 100f, 0f)

        val bounds = path.getBounds()

        assertEquals(10f, bounds.left)
        assertEquals(10f, bounds.top)
        assertEquals(110f, bounds.right)
        // y 的极值在 t = 0.5 处取到：(10 + 3 * 110 + 3 * 110 + 10) / 8 = 85
        assertEquals(85f, bounds.bottom, 0.01f)
    }

    @Test
    fun lineSegmentsStillProduceExactBounds() {
        val path = KuiklyPath()
        path.moveTo(10f, 20f)
        path.lineTo(110f, 220f)

        val bounds = path.getBounds()

        assertEquals(10f, bounds.left)
        assertEquals(20f, bounds.top)
        assertEquals(110f, bounds.right)
        assertEquals(220f, bounds.bottom)
    }

    @Test
    fun closeReturnsToCurrentSubpathStart() {
        val path = KuiklyPath()
        path.moveTo(0f, 0f)
        path.lineTo(10f, 0f)
        // 第二个子路径：close() 之后曲线必须从 (100, 100) 开始，而不是第一个子路径的起点 (0, 0)
        path.moveTo(100f, 100f)
        path.lineTo(200f, 100f)
        path.close()
        path.quadraticBezierTo(150f, 200f, 200f, 100f)

        // 曲线 y 峰值 150（t = 0.5）；起点算成 (0, 0) 时只会得到 133.3
        assertEquals(150f, path.getBounds().bottom, 0.01f)
    }

    @Test
    fun translateShiftsCurrentPointUsedAsCurveStart() {
        val path = KuiklyPath()
        path.moveTo(0f, 0f)
        path.translate(Offset(0f, 100f))
        // 画笔已被平移，曲线实际从 (0, 100) 出发，峰值 150
        path.quadraticBezierTo(50f, 200f, 100f, 100f)

        assertEquals(150f, path.getBounds().bottom, 0.01f)
    }

    @Test
    fun degenerateQuadraticFallsBackToEndpoints() {
        val path = KuiklyPath()
        path.moveTo(0f, 0f)
        // 三点共线且等距：p0 - 2p1 + p2 == 0，极值方程退化，曲线即直线
        path.quadraticBezierTo(50f, 50f, 100f, 100f)

        val bounds = path.getBounds()

        assertEquals(0f, bounds.left)
        assertEquals(0f, bounds.top)
        assertEquals(100f, bounds.right)
        assertEquals(100f, bounds.bottom)
    }

    @Test
    fun addRectLeavesPenAtTopCenterAndClosesSubpath() {
        val path = KuiklyPath()
        path.moveTo(0f, 0f)
        path.addRect(Rect(10f, 100f, 30f, 120f))
        // addRect 停在顶边中点 (20, 100)，后续曲线以此为 p0，峰值 150
        path.quadraticBezierTo(60f, 200f, 100f, 100f)

        assertEquals(150f, path.getBounds().bottom, 0.01f)

        val recorder = RecordingPathApi()
        path.draw(recorder, 1f)
        assertTrue("closePath" in recorder.calls, "addRect should close its subpath: ${recorder.calls}")
        assertTrue(
            "moveTo(0.0,0.0)" !in recorder.calls.drop(1),
            "addRect must not move back to original position: ${recorder.calls}"
        )
    }

    @Test
    fun addArcLeavesPenAtArcEndAndStartAtArcBeginning() {
        val path = KuiklyPath()
        path.moveTo(0f, 0f)
        // 圆心 (20, 100)、半径 10：0° -> 90° 起点 (30, 100)，终点 (20, 110)
        path.addArc(Rect(10f, 90f, 30f, 110f), 0f, 90f)
        path.close()
        // close 回到圆弧起点 (30, 100)，后续曲线峰值 150
        path.quadraticBezierTo(65f, 200f, 100f, 100f)

        assertEquals(150f, path.getBounds().bottom, 0.01f)
    }

    @Test
    fun addRoundRectLeavesPenAtStartCornerAndClosesSubpath() {
        val path = KuiklyPath()
        path.moveTo(0f, 0f)
        // 起笔点为 (left, top + topLeftRadius) = (10, 104)
        path.addRoundRect(RoundRect(Rect(10f, 100f, 30f, 120f), CornerRadius(4f)))
        path.quadraticBezierTo(55f, 204f, 100f, 104f)

        assertEquals(154f, path.getBounds().bottom, 0.01f)
    }

    @Test
    fun addPathPropagatesTranslatedPenAndRestoresChildOffset() {
        val child = KuiklyPath().apply {
            moveTo(5f, 10f)
            lineTo(15f, 20f)
        }
        val parent = KuiklyPath()
        parent.moveTo(0f, 0f)
        // 子路径终点 (15, 20) 加上偏移 (10, 80) -> 当前点 (25, 100)
        parent.addPath(child, Offset(10f, 80f))
        parent.quadraticBezierTo(62.5f, 200f, 100f, 100f)

        assertEquals(150f, parent.getBounds().bottom, 0.01f)

        // 先画一次带自身 offset 的 parent，验证 child.offsetY 被正确恢复（旧实现写成了 -= offsetX + offset.y）
        parent.translate(Offset(7f, 13f))
        parent.draw(RecordingPathApi(), 1f)

        val childRecorder = RecordingPathApi()
        child.draw(childRecorder, 1f)
        assertEquals(listOf("moveTo(5.0,10.0)", "lineTo(15.0,20.0)"), childRecorder.calls)
    }

    @Test
    fun addEmptyPathDoesNotPolluteBoundsOrPen() {
        val parent = KuiklyPath()
        parent.moveTo(100f, 100f)
        parent.lineTo(200f, 100f)
        // 空路径 getBounds() 为 Rect.Zero；不应把 (0 + 50, 0 + 50) 扩进 parent.bounds，也不应改画笔位置
        parent.addPath(KuiklyPath(), Offset(50f, 50f))
        parent.quadraticBezierTo(150f, 200f, 100f, 100f)

        val bounds = parent.getBounds()
        assertEquals(100f, bounds.left, 0.01f)
        assertEquals(100f, bounds.top, 0.01f)
        assertEquals(200f, bounds.right, 0.01f)
        assertEquals(150f, bounds.bottom, 0.01f)
    }

    private class RecordingPathApi : PathApi {
        val calls = mutableListOf<String>()
        override fun beginPath() { calls += "beginPath" }
        override fun moveTo(x: Float, y: Float) { calls += "moveTo($x,$y)" }
        override fun lineTo(x: Float, y: Float) { calls += "lineTo($x,$y)" }
        override fun arc(
            centerX: Float,
            centerY: Float,
            radius: Float,
            startAngle: Float,
            endAngle: Float,
            counterclockwise: Boolean
        ) { calls += "arc($centerX,$centerY,$radius)" }
        override fun closePath() { calls += "closePath" }
        override fun quadraticCurveTo(
            controlPointX: Float,
            controlPointY: Float,
            pointX: Float,
            pointY: Float
        ) { calls += "quadTo($pointX,$pointY)" }
        override fun bezierCurveTo(
            controlPoint1X: Float,
            controlPoint1Y: Float,
            controlPoint2X: Float,
            controlPoint2Y: Float,
            pointX: Float,
            pointY: Float
        ) { calls += "cubicTo($pointX,$pointY)" }
    }

    private fun quadraticAt(p0: Float, p1: Float, p2: Float, t: Float): Float {
        val mt = 1f - t
        return mt * mt * p0 + 2f * mt * t * p1 + t * t * p2
    }

    private fun cubicAt(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
        val mt = 1f - t
        return mt * mt * mt * p0 + 3f * mt * mt * t * p1 + 3f * mt * t * t * p2 + t * t * t * p3
    }
}
