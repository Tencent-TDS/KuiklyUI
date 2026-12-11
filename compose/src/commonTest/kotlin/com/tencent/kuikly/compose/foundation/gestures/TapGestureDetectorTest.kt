/*
 * Tencent is pleased to support the open source community by making KuiklyUI
 * available.
 * Copyright (C) 2026 Tencent. All rights reserved.
 * Licensed under the License of KuiklyUI;
 * you may not use this file except in compliance with the License.
 */

package com.tencent.kuikly.compose.foundation.gestures

import androidx.compose.runtime.BroadcastFrameClock
import com.tencent.kuikly.compose.ui.geometry.Offset
import com.tencent.kuikly.compose.ui.input.pointer.AwaitPointerEventScope
import com.tencent.kuikly.compose.ui.input.pointer.PointerEvent
import com.tencent.kuikly.compose.ui.input.pointer.PointerEventPass
import com.tencent.kuikly.compose.ui.input.pointer.PointerId
import com.tencent.kuikly.compose.ui.input.pointer.PointerInputChange
import com.tencent.kuikly.compose.ui.input.pointer.PointerInputScope
import com.tencent.kuikly.compose.ui.input.pointer.PointerType
import com.tencent.kuikly.compose.ui.node.LayoutNode
import com.tencent.kuikly.compose.ui.platform.ViewConfiguration
import com.tencent.kuikly.compose.ui.scene.ComposeSceneRecomposer
import com.tencent.kuikly.compose.ui.unit.IntSize
import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.createCoroutine
import kotlin.coroutines.resume
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

class TapGestureDetectorTest {

    private class ManualFifoDispatcher : CoroutineDispatcher() {
        val queue = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            queue.addLast(block)
        }

        fun runNext(): Boolean {
            val next = queue.removeFirstOrNull() ?: return false
            next.run()
            return true
        }

        fun drainAll() {
            while (runNext()) {
                // drain fifo
            }
        }
    }

    private class TestPointerScope(
        override val layoutNode: LayoutNode = LayoutNode(),
    ) : PointerInputScope {
        override val density: Float = 2f
        override val fontScale: Float = 1f
        override val size: IntSize = IntSize(200, 200)
        override val viewConfiguration: ViewConfiguration = object : ViewConfiguration {
            override val longPressTimeoutMillis: Long = 500L
            override val doubleTapTimeoutMillis: Long = 300L
            override val doubleTapMinTimeMillis: Long = 40L
            override val touchSlop: Float = 16f
        }

        private var awaiter: CancellableContinuation<PointerEvent>? = null
        private var awaitPass: PointerEventPass = PointerEventPass.Main
        private var currentEventImpl: PointerEvent = PointerEvent(emptyList())

        private inner class HandlerScope<R>(
            private val completion: Continuation<R>,
        ) : AwaitPointerEventScope,
            com.tencent.kuikly.compose.ui.unit.Density by this@TestPointerScope,
            Continuation<R> {
            override val context: CoroutineContext = EmptyCoroutineContext
            override val currentEvent: PointerEvent get() = currentEventImpl
            override val size: IntSize get() = this@TestPointerScope.size
            override val viewConfiguration: ViewConfiguration get() = this@TestPointerScope.viewConfiguration
            override val layoutNode: LayoutNode get() = this@TestPointerScope.layoutNode

            override suspend fun awaitPointerEvent(pass: PointerEventPass): PointerEvent =
                suspendCancellableCoroutine { cont ->
                    awaitPass = pass
                    awaiter = cont
                }

            override suspend fun <T> withTimeoutOrNull(
                timeMillis: Long,
                block: suspend AwaitPointerEventScope.() -> T,
            ): T? = block()

            override suspend fun <T> withTimeout(
                timeMillis: Long,
                block: suspend AwaitPointerEventScope.() -> T,
            ): T = block()

            override fun resumeWith(result: Result<R>) {
                completion.resumeWith(result)
            }
        }

        override suspend fun <R> awaitPointerEventScope(
            block: suspend AwaitPointerEventScope.() -> R,
        ): R = suspendCancellableCoroutine { cont ->
            val handler = HandlerScope(cont)
            block.createCoroutine(handler, handler).resume(Unit)
        }

        fun sendDown(timeMillis: Long, pointerId: Long = 1L, pos: Offset = Offset(50f, 50f)) {
            val change = PointerInputChange(
                id = PointerId(pointerId),
                uptimeMillis = timeMillis,
                position = pos,
                pressed = true,
                previousUptimeMillis = timeMillis,
                previousPosition = pos,
                previousPressed = false,
                isInitiallyConsumed = false,
                type = PointerType.Touch,
            )
            dispatchAllPasses(PointerEvent(listOf(change)))
        }

        fun sendUp(timeMillis: Long, pointerId: Long = 1L, pos: Offset = Offset(50f, 50f)) {
            val change = PointerInputChange(
                id = PointerId(pointerId),
                uptimeMillis = timeMillis,
                position = pos,
                pressed = false,
                previousUptimeMillis = timeMillis - 10,
                previousPosition = pos,
                previousPressed = true,
                isInitiallyConsumed = false,
                type = PointerType.Touch,
            )
            dispatchAllPasses(PointerEvent(listOf(change)))
        }

        fun sendCancel(timeMillis: Long, pointerId: Long = 1L, pos: Offset = Offset(50f, 50f)) {
            val change = PointerInputChange(
                id = PointerId(pointerId),
                uptimeMillis = timeMillis,
                position = pos,
                pressed = false,
                previousUptimeMillis = timeMillis - 10,
                previousPosition = pos,
                previousPressed = true,
                isInitiallyConsumed = true,
                type = PointerType.Touch,
            )
            dispatchAllPasses(PointerEvent(listOf(change)))
        }

        private fun dispatchAllPasses(event: PointerEvent) {
            currentEventImpl = event
            for (pass in listOf(PointerEventPass.Initial, PointerEventPass.Main, PointerEventPass.Final)) {
                val cur = awaiter
                if (cur != null && awaitPass == pass) {
                    awaiter = null
                    cur.resume(event)
                }
            }
        }
    }

    @Test
    fun rapidDoubleTapThenCloseDoesNotThrow() {
        var caughtException: Throwable? = null
        val handler = CoroutineExceptionHandler { _, throwable ->
            caughtException = throwable
        }
        val fifo = ManualFifoDispatcher()
        val sceneRecomposer = ComposeSceneRecomposer(fifo + handler, BroadcastFrameClock())
        val pointerScope = TestPointerScope()

        CoroutineScope(sceneRecomposer.compositionContext.effectCoroutineContext).launch(
            start = CoroutineStart.UNDISPATCHED
        ) {
            with(pointerScope) {
                detectTapAndPress(onTap = {})
            }
        }

        pointerScope.sendDown(100L)
        pointerScope.sendUp(110L)
        pointerScope.sendDown(120L)
        pointerScope.sendCancel(130L)

        fifo.runNext()
        fifo.runNext()

        sceneRecomposer.cancel()

        assertNull(caughtException)
    }

    @Test
    fun clickableWithTryAwaitReleaseThenRapidTapAndCloseDoesNotThrow() {
        var caughtException: Throwable? = null
        val handler = CoroutineExceptionHandler { _, throwable ->
            caughtException = throwable
        }
        val fifo = ManualFifoDispatcher()
        val sceneRecomposer = ComposeSceneRecomposer(fifo + handler, BroadcastFrameClock())
        val pointerScope = TestPointerScope()
        val releaseResults = mutableListOf<Boolean>()

        CoroutineScope(sceneRecomposer.compositionContext.effectCoroutineContext).launch(
            start = CoroutineStart.UNDISPATCHED
        ) {
            with(pointerScope) {
                detectTapAndPress(
                    onPress = { releaseResults += tryAwaitRelease() },
                    onTap = {},
                )
            }
        }

        pointerScope.sendDown(100L)
        sceneRecomposer.performScheduledEffects()
        fifo.queue.clear()

        pointerScope.sendUp(110L)
        pointerScope.sendDown(120L)
        pointerScope.sendUp(130L)

        // 先消费第 1 个恢复任务，保留第 2 个点击的 onPress 任务在队列中由 cancel()->drainSafely() 清理
        fifo.runNext()

        sceneRecomposer.cancel()

        assertNull(caughtException)
        assertEquals(listOf(true), releaseResults)
    }

    @Test
    fun detectTapGesturesDoubleTapThenCloseDoesNotThrow() {
        var caughtException: Throwable? = null
        val handler = CoroutineExceptionHandler { _, throwable ->
            caughtException = throwable
        }
        val fifo = ManualFifoDispatcher()
        val sceneRecomposer = ComposeSceneRecomposer(fifo + handler, BroadcastFrameClock())
        val pointerScope = TestPointerScope()
        var doubleTapCount = 0

        CoroutineScope(sceneRecomposer.compositionContext.effectCoroutineContext).launch(
            start = CoroutineStart.UNDISPATCHED
        ) {
            with(pointerScope) {
                detectTapGestures(
                    onDoubleTap = { doubleTapCount++ },
                    onTap = {},
                )
            }
        }

        pointerScope.sendDown(100L)
        pointerScope.sendUp(110L)
        pointerScope.sendDown(160L)
        pointerScope.sendUp(170L)

        fifo.runNext()
        fifo.runNext()

        sceneRecomposer.cancel()

        assertNull(caughtException)
        assertEquals(1, doubleTapCount)
    }

    @Test
    fun consecutiveTapsDoNotLeakReleaseStateAcrossGestures() {
        val fifo = ManualFifoDispatcher()
        val sceneRecomposer = ComposeSceneRecomposer(fifo, BroadcastFrameClock())
        val pointerScope = TestPointerScope()
        val releaseResults = mutableListOf<Boolean>()
        var tapCount = 0

        CoroutineScope(sceneRecomposer.compositionContext.effectCoroutineContext).launch(
            start = CoroutineStart.UNDISPATCHED
        ) {
            with(pointerScope) {
                detectTapAndPress(
                    onPress = { releaseResults += tryAwaitRelease() },
                    onTap = { tapCount++ },
                )
            }
        }

        // 第 1 次点击：按下 -> 抬起
        pointerScope.sendDown(100L)
        fifo.drainAll()
        assertTrue(releaseResults.isEmpty(), "Press 1 should suspend until UP")
        pointerScope.sendUp(110L)
        fifo.drainAll()
        assertEquals(listOf(true), releaseResults)

        // 第 2 次按下（不抬起）：tryAwaitRelease 必须保持挂起，不能误返回第 1 次的 true
        pointerScope.sendDown(120L)
        fifo.drainAll()
        assertEquals(listOf(true), releaseResults, "Press 2 must suspend until UP/Cancel")

        // 第 2 次被取消：tryAwaitRelease 应返回 false
        pointerScope.sendCancel(130L)
        fifo.drainAll()
        assertEquals(listOf(true, false), releaseResults)
        assertEquals(1, tapCount)

        sceneRecomposer.cancel()
    }

    @Test
    fun awaitReleaseThrowsGestureCancellationExceptionOnCancelAndIsIdempotent() {
        val fifo = ManualFifoDispatcher()
        val sceneRecomposer = ComposeSceneRecomposer(fifo, BroadcastFrameClock())
        val pointerScope = TestPointerScope()
        var thrown: Throwable? = null
        var repeatReleaseResult: Boolean? = null

        CoroutineScope(sceneRecomposer.compositionContext.effectCoroutineContext).launch(
            start = CoroutineStart.UNDISPATCHED
        ) {
            with(pointerScope) {
                detectTapAndPress(
                    onPress = {
                        if (tryAwaitRelease()) {
                            repeatReleaseResult = tryAwaitRelease()
                        } else {
                            try {
                                awaitRelease()
                            } catch (e: Throwable) {
                                thrown = e
                            }
                        }
                    },
                )
            }
        }

        pointerScope.sendDown(100L)
        fifo.drainAll()
        pointerScope.sendCancel(110L)
        fifo.drainAll()

        assertIs<GestureCancellationException>(thrown)
        assertNull(repeatReleaseResult)

        pointerScope.sendDown(200L)
        fifo.drainAll()
        pointerScope.sendUp(210L)
        fifo.drainAll()

        assertEquals(true, repeatReleaseResult)
        assertFalse(thrown == null)

        sceneRecomposer.cancel()
    }
}
