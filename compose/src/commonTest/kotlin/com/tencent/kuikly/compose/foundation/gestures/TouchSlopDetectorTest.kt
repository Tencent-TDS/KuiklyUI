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

package com.tencent.kuikly.compose.foundation.gestures

import com.tencent.kuikly.compose.ui.geometry.Offset
import com.tencent.kuikly.compose.ui.input.pointer.PointerId
import com.tencent.kuikly.compose.ui.input.pointer.PointerInputChange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TouchSlopDetectorTest {

    private val touchSlop = 18f

    @Test
    fun horizontalDetectorAcceptsHorizontalDrag() {
        val detector = TouchSlopDetector(Orientation.Horizontal)

        assertEquals(
            Offset(2f, 0f),
            detector.addPointerInputChange(change(20f, 0f), touchSlop),
        )
    }

    @Test
    fun horizontalDetectorRejectsVerticalScrollWithHorizontalDrift() {
        val detector = TouchSlopDetector(Orientation.Horizontal)

        // |dx| already exceeds the slop, but the gesture is clearly vertical.
        assertNull(detector.addPointerInputChange(change(25f, 40f), touchSlop))
    }

    @Test
    fun horizontalDetectorStartsFromDominanceTransition() {
        val detector = TouchSlopDetector(Orientation.Horizontal)

        assertNull(
            detector.addPointerInputChange(
                change(10f, 30f, previousX = 0f, previousY = 0f),
                touchSlop,
            )
        )
        assertNull(
            detector.addPointerInputChange(
                change(30f, 40f, previousX = 10f, previousY = 30f),
                touchSlop,
            )
        )
        assertEquals(
            Offset(7f, 0f),
            detector.addPointerInputChange(
                change(55f, 40f, previousX = 30f, previousY = 40f),
                touchSlop,
            ),
        )
    }

    @Test
    fun horizontalDetectorDropsPreDominanceMovement() {
        val detector = TouchSlopDetector(Orientation.Horizontal)

        assertNull(detector.addPointerInputChange(change(80f, 100f), touchSlop))
        assertEquals(
            Offset(22f, 0f),
            detector.addPointerInputChange(
                change(120f, 100f, previousX = 80f, previousY = 100f),
                touchSlop,
            ),
        )
    }

    @Test
    fun horizontalDetectorKeepsDominanceAcrossReversalFrame() {
        val detector = TouchSlopDetector(Orientation.Horizontal)

        assertNull(detector.addPointerInputChange(change(25f, 40f), touchSlop))
        assertNull(
            detector.addPointerInputChange(
                change(35f, 5f, previousX = 25f, previousY = 40f),
                touchSlop,
            )
        )
        assertEquals(
            Offset(22f, -35f),
            detector.addPointerInputChange(
                change(65f, 5f, previousX = 35f, previousY = 5f),
                touchSlop,
            ),
        )
    }

    @Test
    fun horizontalDetectorDominanceCanFlipAndReturn() {
        val detector = TouchSlopDetector(Orientation.Horizontal)

        assertNull(detector.addPointerInputChange(change(10f, 0f), touchSlop))
        assertNull(
            detector.addPointerInputChange(
                change(15f, 20f, previousX = 10f, previousY = 0f),
                touchSlop,
            )
        )
        assertEquals(
            Offset(7f, 0f),
            detector.addPointerInputChange(
                change(40f, 20f, previousX = 15f, previousY = 20f),
                touchSlop,
            ),
        )
    }

    @Test
    fun horizontalDetectorAcceptsHorizontalDragWhenCrossAxisAlsoCrossesSlop() {
        val detector = TouchSlopDetector(Orientation.Horizontal)

        assertEquals(
            Offset(22f, 30f),
            detector.addPointerInputChange(change(40f, 30f), touchSlop),
        )
    }

    @Test
    fun verticalDetectorUsesVerticalAsMainAxis() {
        val detector = TouchSlopDetector(Orientation.Vertical)

        assertNull(detector.addPointerInputChange(change(40f, 25f), touchSlop))
    }

    @Test
    fun verticalDetectorStartsFromDominanceTransition() {
        val detector = TouchSlopDetector(Orientation.Vertical)

        assertNull(detector.addPointerInputChange(change(0f, 10f), touchSlop))
        assertNull(
            detector.addPointerInputChange(
                change(20f, 15f, previousX = 0f, previousY = 10f),
                touchSlop,
            )
        )
        assertEquals(
            Offset(0f, 12f),
            detector.addPointerInputChange(
                change(20f, 45f, previousX = 20f, previousY = 15f),
                touchSlop,
            ),
        )
    }

    @Test
    fun verticalDetectorAcceptsVerticalDrag() {
        val detector = TouchSlopDetector(Orientation.Vertical)

        assertEquals(
            Offset(25f, 22f),
            detector.addPointerInputChange(change(25f, 40f), touchSlop),
        )
    }

    @Test
    fun orientationlessDetectorStillUsesTotalDistance() {
        val detector = TouchSlopDetector()

        assertNull(detector.addPointerInputChange(change(10f, 10f), touchSlop))
        assertNotNull(
            detector.addPointerInputChange(
                change(15f, 15f, previousX = 10f, previousY = 10f),
                touchSlop,
            )
        )
    }

    @Test
    fun resetClearsAccumulatedMovement() {
        val detector = TouchSlopDetector(Orientation.Horizontal)

        assertNotNull(detector.addPointerInputChange(change(20f, 0f), touchSlop))
        detector.reset()

        assertNull(
            detector.addPointerInputChange(
                change(30f, 0f, previousX = 20f, previousY = 0f),
                touchSlop,
            )
        )
    }

    private fun change(
        x: Float,
        y: Float,
        previousX: Float = 0f,
        previousY: Float = 0f,
    ) = PointerInputChange(
        id = PointerId(1),
        uptimeMillis = 0L,
        position = Offset(x, y),
        pressed = true,
        previousUptimeMillis = 0L,
        previousPosition = Offset(previousX, previousY),
        previousPressed = true,
        isInitiallyConsumed = false,
    )
}
