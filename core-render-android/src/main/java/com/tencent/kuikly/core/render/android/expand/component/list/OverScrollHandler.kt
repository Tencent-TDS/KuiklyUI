/*
 * Tencent is pleased to support the open source community by making KuiklyUI
 * available.
 * Copyright (C) 2025 Tencent. All rights reserved.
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

package com.tencent.kuikly.core.render.android.expand.component.list

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.util.SparseArray
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import androidx.recyclerview.widget.RecyclerView
import com.tencent.kuikly.core.render.android.css.ktx.nativeGestureViewHashCodeSet
import com.tencent.kuikly.core.render.android.css.ktx.toPxF
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * List边缘滚动回弹效果处理类
 * @param recyclerView List
 * @param contentView List下的内容View
 * @param isVertical 是否位横向List
 * @param overScrollEventCallback 边缘滚动offset回调
 */
internal class OverScrollHandler(
    private val recyclerView: KRRecyclerView,
    private val contentView: View,
    private val isVertical: Boolean,
    private val overScrollEventCallback: OverScrollEventCallback
) {

    /**
     * 记录多指触控的数据
     */
    private var pointerDataMap = SparseArray<PointerData>()

    /**
     * 最小滚动阈值
     */
    private var touchSlop = ViewConfiguration.get(recyclerView.context).scaledTouchSlop

    /**
     * 是否正在拖拽
     */
    private var dragging = false

    /**
     * 记录收到move事件之前，是否有收到down事件
     */
    private var downing = false
    private var initX = 0f
    private var initY = 0f

    /**
     * 内容边距inset
     */
    var contentInsetWhenEndDrag: KRRecyclerContentViewContentInset? = null
    var forceOverScroll = false

    var overScrolling = false
    var overScrollX: Float = 0f
    var overScrollY: Float = 0f
    private var hadBeginDrag = false

    /**
     * 累加 translation 的浮点真值源。
     *
     * 用户输入的 offset 经过 [getNewOffset] 阻尼缩放后通常为亚像素小数（如 0.3px），
     * 若直接累加到已取整的 translationX/Y 上会被 roundToInt 吞掉，表现为慢速触摸时视图不跟手。
     * 这里在内部用未取整的 Float 维护真值，仅在写入 translationX/Y 时做像素对齐。
     */
    private var accumulatedTranslationX: Float = 0f
    private var accumulatedTranslationY: Float = 0f

    private val maxFlingVelocity = ViewConfiguration.get(recyclerView.context).scaledMaximumFlingVelocity
    private var velocityTracker =  VelocityTracker.obtain()
    private var scrollPointerId = -1
    private var bounceAnimator: ValueAnimator? = null
    private var scrolledIntoList = false
    private var pendingScrollEndOnBounceFinish = false
    private var disposed = false

    fun cancelBounceAnimator(resetState: Boolean = false, resetTranslation: Boolean = false) {
        val animator = bounceAnimator ?: return
        bounceAnimator = null
        animator.removeAllUpdateListeners()
        animator.removeAllListeners()
        animator.cancel()
        if (resetState) {
            hadBeginDrag = false
            overScrolling = false
            pendingScrollEndOnBounceFinish = false
            if (resetTranslation && (getTranslation() != 0f || accumulatedTranslationX != 0f || accumulatedTranslationY != 0f)) {
                applyTranslation(0f)
                fireOverScrollAnimationCallback(0f)
            } else {
                overScrollX = contentView.translationX
                overScrollY = contentView.translationY
            }
            tryFireContentInsertFinish()
        }
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        if (disposed) {
            return false
        }
        val isAtEdge = isInStart() || isInEnd()
        
        // 非边缘且未在拖拽状态时，fast fail
        if (!isAtEdge && !dragging && !forceOverScroll) {
            if (pointerDataMap.size() != 0) {
                // 清空 pointerDataMap，标记从中间滑动
                pointerDataMap.clear()
            }
            return false
        }

        val activeIndex = event.actionIndex
        return when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> processDownEvent(activeIndex, event)
            MotionEvent.ACTION_POINTER_DOWN -> processPointerDownEvent(activeIndex, event)
            MotionEvent.ACTION_MOVE -> processMoveEvent(event)
            MotionEvent.ACTION_POINTER_UP -> processPointerUpEVent(activeIndex, event)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                downing = false
                processBounceBack(event)
            }
            else -> false
        }
    }

    /** Reset transient state for Compose DSL reuse. */
    fun prepareForComposeReuse(notifyOnCancel: Boolean = false) {
        cancelBounceAnimator()
        dragging = false
        scrolledIntoList = false
        pendingScrollEndOnBounceFinish = false
        downing = false
        hadBeginDrag = false
        overScrolling = false
        nativeGestureViewHashCodeSet.remove(overScrollEventCallback.hashCode())
        if (getTranslation() != 0f || accumulatedTranslationX != 0f || accumulatedTranslationY != 0f) {
            applyTranslation(0f)
            if (notifyOnCancel) {
                fireOverScrollAnimationCallback(0f)
            }
        }
        overScrollX = 0f
        overScrollY = 0f
        accumulatedTranslationX = 0f
        accumulatedTranslationY = 0f
        contentInsetWhenEndDrag = null
    }

    fun dispose(notifyOnCancel: Boolean = true) {
        if (disposed) return
        disposed = true
        prepareForComposeReuse(notifyOnCancel)
        velocityTracker.recycle()
    }

    /**
     * 根据内容边距进行OverScroll滚动
     * @param contentInset 内容边距
     */
    fun bounceWithContentInset(contentInset: KRRecyclerContentViewContentInset) {
        if (contentInset.animate) {
            startBounceBack(contentInset)
        } else {
            setFinalTranslation(contentInset)
        }
    }

    private fun processDownEvent(activeIndex: Int, event: MotionEvent): Boolean {
        downing = true
        scrolledIntoList = false
        scrollPointerId = event.getPointerId(activeIndex)
        updatePointerData(activeIndex, event)
        if (forceOverScroll) {
            cancelBounceAnimator()
            dragging = true
            fireBeginOverScrollCallback()
        }
        initX = event.x
        initY = event.y
        velocityTracker.addMovement(event)
        return false
    }

    private fun processPointerDownEvent(activeIndex: Int, event: MotionEvent): Boolean {
        downing = true
        scrollPointerId = event.getPointerId(activeIndex)
        updatePointerData(activeIndex, event)
        return false
    }

    private fun processMoveEvent(event: MotionEvent): Boolean {
        // 从中间滑到边缘时，pointerDataMap 已被清空，需要从当前位置重新初始化
        if (pointerDataMap.size() == 0) {
            for (i in 0 until event.pointerCount) {
                updatePointerData(i, event)
            }
            initX = event.x
            initY = event.y
            dragging = true // 用户已在滑动，跳过 touchSlop 检查
        }
        if (!downing) { // 收到move事件时，没收到down事件的话，补发down事件
            processDownEvent(event.actionIndex, event)
        }
        // 已在拖拽状态时跳过 acceptEvent 检查，让从中间滑到边缘可以立即响应
        if (!dragging && !acceptEvent(event)) {
            velocityTracker.clear()
            return false
        }

        val rawOffset = getRawDelta(event)
        if (rawOffset == 0f) {
            velocityTracker.clear()
            return dragging
        }

        val effectiveOffset = if (!dragging && abs(rawOffset) > touchSlop) {
            rawOffset - touchSlop * rawOffset.sign
        } else {
            rawOffset
        }

        if (scrolledIntoList) {
            cancelBounceAnimator()
            scrollIntoList(effectiveOffset)
            velocityTracker.addMovement(event)
            return true
        }

        val currentTranslation = getAccumulatedTranslation()
        val returning = currentTranslation * effectiveOffset < 0f
        var processEvent = false
        if (returning) {
            cancelBounceAnimator()
            dragging = true
            processEvent = true
            if (!forceOverScroll && !hadBeginDrag) {
                fireBeginOverScrollCallback()
            }
            if (abs(currentTranslation) > abs(effectiveOffset)) {
                applyTranslation(currentTranslation + effectiveOffset)
                fireOverScrollCallback(contentView.translationX, contentView.translationY)
            } else {
                val remainRaw = currentTranslation + effectiveOffset
                applyTranslation(0f)
                fireOverScrollCallback(contentView.translationX, contentView.translationY)
                if (remainRaw != 0f) {
                    if (canScrollList(remainRaw)) {
                        scrolledIntoList = true
                        scrollIntoList(remainRaw)
                    } else if (needTranslate(remainRaw, 0f)) {
                        applyTranslation(getNewOffset(0f, remainRaw))
                        fireOverScrollCallback(contentView.translationX, contentView.translationY)
                    }
                }
            }
        } else if (needTranslate(effectiveOffset, currentTranslation)) {
            cancelBounceAnimator()
            applyTranslation(currentTranslation + getNewOffset(currentTranslation, effectiveOffset))
            dragging = true
            processEvent = true
            if (!forceOverScroll && !hadBeginDrag) {
                fireBeginOverScrollCallback()
            }
            fireOverScrollCallback(contentView.translationX, contentView.translationY)
        }
        if (processEvent) {
            velocityTracker.addMovement(event)
        } else if (!overScrolling && !forceOverScroll) {
            dragging = false
        }
        return processEvent
    }

    private fun acceptEvent(event: MotionEvent): Boolean {
        val dx = event.x - initX
        val dy = event.y - initY
        var startScroll = false
        if (!isVertical && abs(dx) > touchSlop && abs(dx) > abs(dy)) {
            startScroll = true
        }
        if (isVertical && abs(dy) > touchSlop && abs(dy) > abs(dx)) {
            startScroll = true
        }

        return startScroll
    }

    private fun needTranslate(offset: Float, currentTranslation: Float): Boolean =
        needInStartTranslate(offset, currentTranslation) || needInEndTranslate(
            offset,
            currentTranslation
        )

    private fun needInStartTranslate(offset: Float, currentTranslation: Float): Boolean =
        !recyclerView.limitHeaderBounces && isInStart() && (offset > 0 || currentTranslation > 0)

    private fun needInEndTranslate(offset: Float, currentTranslation: Float): Boolean =
        isInEnd() && (offset < 0 || currentTranslation < 0)

    private fun processPointerUpEVent(activeIndex: Int, event: MotionEvent): Boolean {
        pointerDataMap.remove(event.getPointerId(activeIndex))
        return false
    }

    internal fun processBounceBack(event: MotionEvent? = null): Boolean {
        if (disposed) {
            return false
        }
        val wasScrolledIntoList = scrolledIntoList
        val handledOverScroll = wasScrolledIntoList || hadBeginDrag || overScrolling
        scrolledIntoList = false
        pointerDataMap.clear()
        dragging = false
        if (!handledOverScroll) {
            velocityTracker.clear()
            return false
        }
        val wasRecyclerDragging = recyclerView.scrollState == RecyclerView.SCROLL_STATE_DRAGGING
        overScrollX = contentView.translationX
        overScrollY = contentView.translationY
        velocityTracker.computeCurrentVelocity(1000, maxFlingVelocity.toFloat())
        val velocityX = if (isVertical) 0f else -velocityTracker.getXVelocity(scrollPointerId)
        val velocityY = if (isVertical) -velocityTracker.getYVelocity(scrollPointerId) else 0f
        overScrollEventCallback.onEndDragOverScroll(
            overScrollX,
            overScrollY,
            velocityX,
            velocityY,
            isInStart(),
            dragging
        )
        if (event != null) {
            // 静默清理 RecyclerView 内部触摸状态（VelocityTracker / TYPE_TOUCH nested scroll / DRAGGING），
            // 避免透传 ACTION_UP 给 super.onTouchEvent 触发幽灵 fling、掐死跨零 fling 或重发 dragEnd。
            recyclerView.resetRecyclerTouchStateQuietly(event)
        }
        if (wasScrolledIntoList && getTranslation() == 0f && !isInStart() && !isInEnd()) {
            val startedFling = recyclerView.fling(velocityX.toInt(), velocityY.toInt())
            hadBeginDrag = false
            overScrolling = false
            if (!startedFling || recyclerView.scrollState == RecyclerView.SCROLL_STATE_IDLE) {
                recyclerView.fireEndScrollEvent()
            }
        } else {
            pendingScrollEndOnBounceFinish = wasRecyclerDragging
            startBounceBack()
        }
        velocityTracker.clear()
        return event != null
    }

    private fun resetState() {
        pointerDataMap.clear()
        dragging = false
        velocityTracker.clear()
    }

    private fun startBounceBack(contentInset: KRRecyclerContentViewContentInset? = null) {
        cancelBounceAnimator()
        val finalOffset = getFinalOffset(contentInset)
        val startOffset = getTranslation().roundToInt().toFloat()
        if (startOffset == finalOffset) {
            applyTranslation(finalOffset)
            hadBeginDrag = false
            overScrolling = false
            fireOverScrollAnimationCallback(finalOffset)
            tryFireContentInsertFinish()
            if (pendingScrollEndOnBounceFinish) {
                pendingScrollEndOnBounceFinish = false
                recyclerView.fireEndScrollEvent()
            }
            return
        }
        val animator = ValueAnimator.ofFloat(startOffset, finalOffset)
        bounceAnimator = animator
        animator.interpolator = DecelerateInterpolator()
        animator.duration = BOUND_BACK_DURATION
        var lastPixel = Float.NaN
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                super.onAnimationEnd(animation)
                if (bounceAnimator !== animation) return
                bounceAnimator = null
                hadBeginDrag = false
                overScrolling = false
                if (lastPixel != finalOffset) {
                    lastPixel = finalOffset
                    fireOverScrollAnimationCallback(finalOffset)
                }
                tryFireContentInsertFinish()
                if (pendingScrollEndOnBounceFinish) {
                    pendingScrollEndOnBounceFinish = false
                    recyclerView.fireEndScrollEvent()
                }
            }
        })
        animator.addUpdateListener {
            val rawValue = it.animatedValue as Float
            val pixelAlignedValue = rawValue.roundToInt().toFloat()
            if (isVertical) {
                contentView.translationY = pixelAlignedValue
                accumulatedTranslationY = rawValue
            } else {
                contentView.translationX = pixelAlignedValue
                accumulatedTranslationX = rawValue
            }
            if (pixelAlignedValue != lastPixel) {
                lastPixel = pixelAlignedValue
                fireOverScrollAnimationCallback(pixelAlignedValue)
            }
        }
        animator.start()
    }

    private fun fireOverScrollAnimationCallback(offset: Float) {
        val offsetX = if (isVertical) {
            0f
        } else {
            offset
        }
        val offsetY = if (isVertical) {
            offset
        } else {
            0f
        }
        fireOverScrollCallback(offsetX, offsetY)
    }

    private fun tryFireContentInsertFinish() {
        contentInsetWhenEndDrag?.finishCallback?.invoke()
    }

    private fun getFinalOffset(viewContentInset: KRRecyclerContentViewContentInset?): Float {
        val contentInset = viewContentInset ?: contentInsetWhenEndDrag ?: return 0f
        val startOffset = if (isVertical) contentInset.top else contentInset.left
        // 程序化设置 inset/offset 没有松手边缘，保留原固定 top/left 目标。
        if (viewContentInset != null) return startOffset.roundToInt().toFloat()

        // 超过或停在 inset 处时保持 inset；从 inset 轻微往回滑到 (0, startTarget) / (endTarget, 0) 内时松手回到 0。
        val current = getTranslation()
        val inStart = isInStart()
        val inEnd = isInEnd()
        val startTarget = startOffset.roundToInt().toFloat()
        val endTarget = (if (isVertical) -contentInset.bottom else -contentInset.right).roundToInt().toFloat()
        return when {
            inStart && inEnd -> when {
                startTarget > 0f && current >= startTarget -> startTarget
                endTarget < 0f && current <= endTarget -> endTarget
                else -> 0f
            }
            inStart -> if (startTarget > 0f && current >= startTarget) startTarget else 0f
            inEnd -> if (endTarget < 0f && current <= endTarget) endTarget else 0f
            else -> 0f
        }
    }

    private fun setFinalTranslation(viewContentInset: KRRecyclerContentViewContentInset) {
        cancelBounceAnimator()
        // getFinalOffset() 已保证返回像素对齐的 vp 值，无需再次 roundToInt
        val pixelAlignedOffset = getFinalOffset(viewContentInset)
        applyTranslation(pixelAlignedOffset)
        hadBeginDrag = false
        overScrolling = false
        pendingScrollEndOnBounceFinish = false
        fireOverScrollAnimationCallback(pixelAlignedOffset)
    }

    private fun fireBeginOverScrollCallback() {
        overScrolling = true
        overScrollX = contentView.translationX
        overScrollY = contentView.translationY
        if (forceOverScroll || recyclerView.scrollState != RecyclerView.SCROLL_STATE_DRAGGING) {
            overScrollEventCallback.onBeginDragOverScroll(
                overScrollX,
                overScrollY,
                isInStart(),
                dragging
            )
        }
        hadBeginDrag = true
    }

    private fun fireOverScrollCallback(offsetX: Float, offsetY: Float) {
        overScrollX = offsetX
        overScrollY = offsetY
        overScrollEventCallback.onOverScroll(offsetX, offsetY, isInStart(), dragging)
    }

    fun isInStart(): Boolean {
        return if (isVertical) {
            !recyclerView.canScrollContentVertically(DIRECTION_SCROLL_UP)
        } else {
            !recyclerView.canScrollContentHorizontally(DIRECTION_SCROLL_UP)
        }
    }

    private fun isInEnd(): Boolean {
        return if (isVertical) {
            !recyclerView.canScrollContentVertically(DIRECTION_SCROLL_DOWN)
        } else {
            !recyclerView.canScrollContentHorizontally(DIRECTION_SCROLL_DOWN)
        }
    }

    private fun canScrollList(rawOffset: Float): Boolean {
        val direction = if (rawOffset < 0f) DIRECTION_SCROLL_DOWN else DIRECTION_SCROLL_UP
        return if (isVertical) {
            recyclerView.canScrollContentVertically(direction)
        } else {
            recyclerView.canScrollContentHorizontally(direction)
        }
    }

    private fun scrollIntoList(rawOffset: Float) {
        val beforePos = if (isVertical) -contentView.top else -contentView.left
        val desiredScroll = -rawOffset.roundToInt()
        if (desiredScroll != 0) {
            if (isVertical) {
                recyclerView.scrollBy(0, desiredScroll)
            } else {
                recyclerView.scrollBy(desiredScroll, 0)
            }
        }
        val afterPos = if (isVertical) -contentView.top else -contentView.left
        val unconsumedScroll = desiredScroll - (afterPos - beforePos)
        val remainRaw = -unconsumedScroll.toFloat()
        if (remainRaw != 0f && needTranslate(remainRaw, 0f)) {
            scrolledIntoList = false
            applyTranslation(getNewOffset(0f, remainRaw))
            fireOverScrollCallback(contentView.translationX, contentView.translationY)
        }
    }

    private fun getRawDelta(event: MotionEvent): Float {
        var offset = 0f
        for (i in 0 until event.pointerCount) {
            val pointerData = pointerDataMap.get(event.getPointerId(i)) ?: continue
            val currentOffset = getCurrentOffset(i, event)
            val deltaOffset = currentOffset - pointerData.offset
            offset += deltaOffset
            pointerData.offset = currentOffset
        }
        return offset
    }

    /**
     * 处理overScroll的值，随着currentTranslation越来越大, newOffset会越来越小，起到一个阻尼的效果
     */
    private fun getNewOffset(currentTranslation: Float, offset: Float): Float =
        offset / (NEW_OFFSET_ADD_FACTOR + abs(currentTranslation) / recyclerView.kuiklyRenderContext.toPxF(NEW_OFFSET_SCALE_FACTOR))

    private fun getTranslation(): Float {
        return if (isVertical) {
            contentView.translationY
        } else {
            contentView.translationX
        }
    }

    private fun getAccumulatedTranslation(): Float {
        val actual = getTranslation()
        return if (isVertical) {
            if (accumulatedTranslationY.roundToInt().toFloat() != actual) {
                accumulatedTranslationY = actual
            }
            accumulatedTranslationY
        } else {
            if (accumulatedTranslationX.roundToInt().toFloat() != actual) {
                accumulatedTranslationX = actual
            }
            accumulatedTranslationX
        }
    }

    private fun applyTranslation(value: Float) {
        val pixel = value.roundToInt().toFloat()
        if (isVertical) {
            accumulatedTranslationY = value
            contentView.translationY = pixel
        } else {
            accumulatedTranslationX = value
            contentView.translationX = pixel
        }
    }

    private fun setTranslation(offset: Float) {
        applyTranslation(getAccumulatedTranslation() + offset)
    }

    private fun updatePointerData(activeIndex: Int, motionEvent: MotionEvent) {
        val pointerId = motionEvent.getPointerId(activeIndex)
        val currentOffset = getCurrentOffset(activeIndex, motionEvent)
        var pointerData = pointerDataMap.get(pointerId)
        if (pointerData == null) {
            pointerData = PointerData(pointerId, currentOffset)
            pointerDataMap.put(pointerId, pointerData)
        } else {
            pointerData.offset = currentOffset
        }
    }

    private fun getCurrentOffset(activeIndex: Int, motionEvent: MotionEvent): Float {
        return if (isVertical) {
            motionEvent.getY(activeIndex)
        } else {
            motionEvent.getX(activeIndex)
        }
    }

    internal fun setTranslationByNestScrollTouch(parentDy: Float) {
        cancelBounceAnimator()
        val newOffset = getNewOffset(getTranslation(), parentDy)
        setTranslation(-newOffset)
        if (!overScrolling) {
            dragging = true
            fireBeginOverScrollCallback()
        } else {
            fireOverScrollCallback(contentView.translationX, contentView.translationY)
        }
    }

    private data class PointerData(
        val pointerId: Int,
        var offset: Float
    )

    companion object {
        private const val BOUND_BACK_DURATION = 250L
        private const val NEW_OFFSET_ADD_FACTOR = 2
        private const val NEW_OFFSET_SCALE_FACTOR = 500f

        private const val DIRECTION_SCROLL_UP = -1
        private const val DIRECTION_SCROLL_DOWN = 1
    }
}

internal interface OverScrollEventCallback {
    fun onBeginDragOverScroll(
        offsetX: Float,
        offsetY: Float,
        overScrollStart: Boolean,
        isDragging: Boolean
    )

    fun onOverScroll(offsetX: Float, offsetY: Float, overScrollStart: Boolean, isDragging: Boolean)
    fun onEndDragOverScroll(
        offsetX: Float,
        offsetY: Float,
        velocityX: Float,
        velocityY: Float,
        overScrollStart: Boolean,
        isDragging: Boolean
    )
}