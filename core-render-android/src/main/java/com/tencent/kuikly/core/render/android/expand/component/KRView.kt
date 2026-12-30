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

package com.tencent.kuikly.core.render.android.expand.component

import android.content.Context
import android.graphics.Canvas
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.tencent.kuikly.core.render.android.KuiklyRenderView
import com.tencent.kuikly.core.render.android.adapter.KuiklyRenderLog
import com.tencent.kuikly.core.render.android.const.KRViewConst
import com.tencent.kuikly.core.render.android.css.ktx.touchConsumeByNative
import com.tencent.kuikly.core.render.android.css.ktx.drawCommonDecoration
import com.tencent.kuikly.core.render.android.css.ktx.drawCommonForegroundDecoration
import com.tencent.kuikly.core.render.android.css.ktx.nativeGestureViewHashCodeSet
import com.tencent.kuikly.core.render.android.css.ktx.toDpF
import com.tencent.kuikly.core.render.android.css.ktx.toJSONObjectSafely
import com.tencent.kuikly.core.render.android.css.ktx.touchDownConsumeOnce
import com.tencent.kuikly.core.render.android.export.IKuiklyRenderViewExport
import com.tencent.kuikly.core.render.android.export.KuiklyRenderCallback

open class KRView(context: Context) : FrameLayout(context), IKuiklyRenderViewExport {

    private var touchDownCallback: KuiklyRenderCallback? = null
    private var touchMoveCallback: KuiklyRenderCallback? = null
    private var touchUpCallback: KuiklyRenderCallback? = null
    private var screenFrameCallback: ((Long) ->Unit)? = null
    private var screenFramePause: Boolean = false

    private var touchListenerProxy: View.OnTouchListener? = null
    private var currentActionState: Int = -1

    internal var textSelector: KRTextSelector? = null
        private set

    override val reusable: Boolean
        get() = true

    /**
     * layout日志相关
     */
    private var requestLayoutLogCount = 0
    private var onLayoutLogCount = 0

    /**
     * 嵌套滚动相关
     */
    var nestedScrollDelegate: ViewGroup? = null

    init {
        setWillDraw()
    }

    override fun onStartNestedScroll(child: View, target: View, nestedScrollAxes: Int): Boolean =
        nestedScrollDelegate != null

    override fun onNestedPreScroll(target: View, dx: Int, dy: Int, consumed: IntArray) {
        nestedScrollDelegate?.onNestedPreScroll(target, dx, dy, consumed)
            ?: super.onNestedPreScroll(target, dx, dy, consumed)
    }

    override fun onNestedPreFling(target: View, velocityX: Float, velocityY: Float): Boolean {
        return nestedScrollDelegate?.onNestedPreFling(target, velocityX, velocityY) ?: super.onNestedPreFling(
            target,
            velocityX,
            velocityY
        )
    }

    private fun setScreenFramePause(propValue: Any) {
        val result = propValue == 1
        if (result != screenFramePause) {
            screenFramePause = result
            if (screenFramePause) {
                screenFrameCallback?.also {
                    Choreographer.getInstance().removeFrameCallback(it)
                }
            } else {
                screenFrameCallback?.also {
                    Choreographer.getInstance().postFrameCallback(it)
                }
            }
        }

    }

    private var superTouch: Boolean = false
    private var superTouchCanceled: Boolean = false

    /**
     * 是否禁止容器内的原生列表处理触摸事件，仅superTouch容器生效（与iOS、鸿蒙一致），避免业务在普通View上误设后锁住列表
     */
    internal var preventTouch: Boolean = false
        get() = field && superTouch

    private fun syncComposeRootTag() {
        krRootView()?.setTag(COMPOSE_ROOT_TAG_ID, superTouch)
    }

    override fun setProp(propKey: String, propValue: Any): Boolean {
        return when (propKey) {
            SCREEN_FRAME_PAUSE -> {
                setScreenFramePause(propValue)
                true
            }
            SUPER_TOUCH -> {
                superTouch = propValue as Boolean
                syncComposeRootTag()
                true
            }
            EVENT_TOUCH_DOWN -> {
                touchDownCallback = propValue as KuiklyRenderCallback
                true
            }
            EVENT_TOUCH_MOVE -> {
                touchMoveCallback = propValue as KuiklyRenderCallback
                true
            }
            EVENT_TOUCH_UP -> {
                touchUpCallback = propValue as KuiklyRenderCallback
                true
            }
            EVENT_SCREEN_FRAME -> {
                setScreenFrameCallback(propValue as? KuiklyRenderCallback)
                true
            }
            // selectable begin
            ATTR_SELECTABLE -> {
                val selector = getOrCreateTextSelector()
                selector.setSelectable(propValue as Int)
                true
            }
            ATTR_SELECTION_COLOR -> {
                val selector = getOrCreateTextSelector()
                val json = (propValue as? String).toJSONObjectSafely()
                selector.setSelectionColor(json)
                true
            }
            EVENT_SELECT_START -> {
                val selector = getOrCreateTextSelector()
                selector.setSelectStartCallback(propValue as KuiklyRenderCallback)
                true
            }
            EVENT_SELECT_CHANGE -> {
                val selector = getOrCreateTextSelector()
                selector.setSelectChangeCallback(propValue as KuiklyRenderCallback)
                true
            }
            EVENT_SELECT_END -> {
                val selector = getOrCreateTextSelector()
                selector.setSelectEndCallback(propValue as KuiklyRenderCallback)
                true
            }
            EVENT_SELECT_CANCEL -> {
                val selector = getOrCreateTextSelector()
                selector.setSelectCancelCallback(propValue as KuiklyRenderCallback)
                true
            }
            // selectable end
            else -> super.setProp(propKey, propValue)
        }
    }

    override fun resetProp(propKey: String): Boolean {
        nestedScrollDelegate = null
        touchListenerProxy = null
        currentActionState = -1
        return when (propKey) {
            SUPER_TOUCH -> {
                // 根节点的Compose标记由页面内所有superTouch容器共用，单个容器被回收时不能清除
                superTouch = false
                superTouchCanceled = false
                true
            }
            EVENT_TOUCH_DOWN -> {
                touchDownCallback = null
                true
            }
            EVENT_TOUCH_MOVE -> {
                touchMoveCallback = null
                true
            }
            EVENT_TOUCH_UP -> {
                touchUpCallback = null
                true
            }
            EVENT_SCREEN_FRAME -> {
                setScreenFrameCallback(null)
                true
            }
            SCREEN_FRAME_PAUSE -> {
                screenFramePause = false
                true
            }
            ATTR_SELECTABLE, ATTR_SELECTION_COLOR,
            EVENT_SELECT_START, EVENT_SELECT_CHANGE, EVENT_SELECT_END, EVENT_SELECT_CANCEL -> {
                resetTextSelector()
                true
            }
            else -> super.resetProp(propKey)
        }
    }

    override fun call(
        method: String,
        params: String?,
        callback: KuiklyRenderCallback?
    ): Any? {
        return when (method) {
            METHOD_CREATE_SELECTION -> {
                if (params != null) {
                    textSelector?.createSelection(params.toJSONObjectSafely())
                }
                null
            }
            METHOD_CREATE_SELECTION_ALL -> {
                textSelector?.selectAll()
                null
            }
            METHOD_GET_SELECTION -> {
                if (callback != null) {
                    textSelector?.getSelection(callback)
                }
                null
            }
            METHOD_CLEAR_SELECTION -> {
                textSelector?.clearSelection()
                null
            }
            else -> super.call(method, params, callback)
        }
    }

    override fun setOnTouchListener(l: OnTouchListener?) {
        touchListenerProxy = object : OnTouchListener {
            override fun onTouch(v: View, event: MotionEvent): Boolean {
                currentActionState = event.action
                tryFireTouchEvent(event)
                return l?.onTouch(v, event) ?: false
            }

        }
        super.setOnTouchListener(touchListenerProxy)
    }

    /*
    * 处理触摸事件分发逻辑，优先处理Compose事件，并在子View未消费时进行兜底处理[2,5](@ref)
    * @param event 触摸事件对象
    * @return 是否消费该事件
    */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (!superTouch) {
            return super.dispatchTouchEvent(event)
        }

        // 以下是SuperTouch模式，意味着该View对应Compose的根节点，用于分发Touch事件给Compose
        tryFireTouchEvent(event)
        var handle = super.dispatchTouchEvent(event)
        if (handle) {
            // 子节点已经接接收了，后面的MOVE UP事件都能收到，不用兜底
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                touchDownConsumeOnce = false
            }
        } else {
            // 子节点未接收，需要在确保命中Compose可点击节点后确保消费Touch事件
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                if (touchDownConsumeOnce) {
                    // Compose有节点被点击，消费事件
                    handle = true
                    touchDownConsumeOnce = false
                } else {
                    // 不需要消费，则补一条Cancel取消Compose的点击态
                    tryFireCancelEvent(event)
                }
            } else {
                handle = true
            }
        }
        return handle
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val result = super.onTouchEvent(event)
        currentActionState = event.action
        val touchResult =
            if (superTouch) {
                false
            } else {
                tryFireTouchEvent(event)
            }
        return result || touchResult
    }

    private fun tryFireSuperTouchCanceled(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            superTouchCanceled = false
            nativeGestureViewHashCodeSet.clear()
            return false
        }
        var canceled = false
        if (superTouchCanceled) {
            canceled = true
        } else if (superTouch && touchConsumeByNative) {
            superTouchCanceled = true
            canceled = true
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            superTouchCanceled = false
            nativeGestureViewHashCodeSet.clear()
        }
        return canceled
    }

    private fun tryFireTouchEvent(event: MotionEvent): Boolean {
        tryFireSuperTouchCanceled(event)
        val action = event.actionMasked
        return when (action) {
            MotionEvent.ACTION_DOWN -> tryFireDownEvent(event)
            MotionEvent.ACTION_MOVE -> tryFireMoveEvent(event)
            MotionEvent.ACTION_UP -> tryFireUpEvent(event)
            MotionEvent.ACTION_POINTER_UP -> tryFireUpEvent(event)
            MotionEvent.ACTION_POINTER_DOWN -> tryFireDownEvent(event)
            MotionEvent.ACTION_CANCEL -> tryFireCancelEvent(event)
            else -> false
        }
    }
    override fun draw(canvas: Canvas) {
        val checkpoint: Int = if (hasCustomClipPath()) {
            canvas.save()
        } else {
            -1
        }
        drawCommonDecoration(canvas)
        super.draw(canvas)
        if (checkpoint != -1) {
            canvas.restoreToCount(checkpoint)
        }
        drawCommonForegroundDecoration(canvas)
    }

    private fun setWillDraw() {
        setWillNotDraw(false) // HRView有通用样式, 需要开启绘制
    }

    private fun tryFireDownEvent(motionEvent: MotionEvent): Boolean {
        if (touchDownCallback == null && touchMoveCallback == null &&
            touchUpCallback == null) {
            return false
        }
        touchDownCallback?.invoke(generateBaseParamsWithTouch(motionEvent, EVENT_TOUCH_DOWN))
        return true
    }

    private fun tryFireUpEvent(motionEvent: MotionEvent): Boolean {
        val upCallback = touchUpCallback ?: return false
        upCallback(generateBaseParamsWithTouch(motionEvent, EVENT_TOUCH_UP))
        return true
    }

    private fun tryFireCancelEvent(motionEvent: MotionEvent): Boolean {
        val upCallback = touchUpCallback ?: return false
        upCallback(generateBaseParamsWithTouch(motionEvent, EVENT_TOUCH_CANCEL))
        return true
    }

    private fun tryFireMoveEvent(motionEvent: MotionEvent): Boolean {
        val moveCallback = touchMoveCallback ?: return false
        moveCallback(generateBaseParamsWithTouch(motionEvent, EVENT_TOUCH_MOVE))
        return true
    }

    private fun generateBaseParamsWithTouch(motionEvent: MotionEvent, eventName: String): Map<String, Any> {
        val params = mapOf<String, Any>()
        val krRootView = krRootView() ?: return params
        val rootViewRect = IntArray(2)
        krRootView.getLocationInWindow(rootViewRect)
        val currentViewRect = IntArray(2)
        getLocationInWindow(currentViewRect)
        val touches = arrayListOf<Map<String, Any>>()
        val pressedStates = resolvePressedStates(motionEvent, eventName)
        // 遍历所有触摸点
        for (i in 0 until motionEvent.pointerCount) {
            // 获取触摸点的ID和坐标
            val pointerId = motionEvent.getPointerId(i)
            val x = motionEvent.getX(i)
            val y = motionEvent.getY(i)

            touches.add(mapOf(
                KRViewConst.X to kuiklyRenderContext.toDpF(x),
                KRViewConst.Y to kuiklyRenderContext.toDpF(y),
                PAGE_X to kuiklyRenderContext.toDpF((currentViewRect[0] - rootViewRect[0] + x)),
                PAGE_Y to kuiklyRenderContext.toDpF(currentViewRect[1] - rootViewRect[1] + y),
                POINTER_ID to pointerId,
                POINTER_PRESSED to pressedStates[i]
            ))
        }
        return (touches.first() ?: mapOf()).toMutableMap().apply {
            put(TOUCHES, touches)
            put(EVENT_ACTION, eventName)
            if (superTouch) {
                put(TIMESTAMP, motionEvent.eventTime)
                put(CONSUMED, if (touchConsumeByNative) {
                    1
                } else {
                    0
                })
            }
        }
    }

    /**
     * `ACTION_POINTER_UP` 会在 MotionEvent 中保留刚抬起的手指，并由 `actionIndex` 指明对应触点。
     * 若不单独识别该触点，会把本次事件中的所有触点都标记为已抬起；取消事件则将全部触点标记为未按下。
     */
    private fun resolvePressedStates(motionEvent: MotionEvent, eventName: String): BooleanArray {
        val pointerCount = motionEvent.pointerCount
        if (eventName == EVENT_TOUCH_CANCEL) {
            return BooleanArray(pointerCount)
        }
        return when (motionEvent.actionMasked) {
            MotionEvent.ACTION_POINTER_UP -> BooleanArray(pointerCount) { it != motionEvent.actionIndex }
            MotionEvent.ACTION_UP -> BooleanArray(pointerCount)
            else -> BooleanArray(pointerCount) { true }
        }
    }

    override fun onDetachedFromWindow() {
        resetTextSelector()
        super.onDetachedFromWindow()
    }

    override fun onDestroy() {
        super.onDestroy()
        setScreenFrameCallback(null)
    }

    private fun setScreenFrameCallback(callback: KuiklyRenderCallback?) {
        screenFrameCallback?.also {
            choreographer()?.removeFrameCallback(it)
        }
        if (callback != null) {
            screenFrameCallback = {
                if (!screenFramePause && this.screenFrameCallback != null) {
                    choreographer()?.postFrameCallback(this.screenFrameCallback)
                }
                callback.invoke(null)
            }
            choreographer()?.postFrameCallback(screenFrameCallback)
        } else {
            screenFrameCallback = null
        }
    }

    private fun choreographer(): Choreographer? {
        return try {
            Choreographer.getInstance()
        } catch (e: Throwable) {
            KuiklyRenderLog.e(VIEW_NAME, "get Choreographer.getInstance exception:${e}")
            null
        }
    }

    override fun requestLayout() {
        super.requestLayout()
        logLayoutRequestIfNeeded()
    }


    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        logOnLayoutIfNeeded(changed)
    }


    private fun logLayoutRequestIfNeeded() {
        val parentView = parent as? KuiklyRenderView
        if (parentView != null && parentView.isDebugLogEnable() && requestLayoutLogCount < LAYOUT_MAX_LOG_COUNT && !parentView.requestedLayout) {
            var sb = "$this req=$isLayoutRequested\n"
            var viewParent = parent
            /**
             * flag 取值说明:
             * 0: 默认状态
             * 1: 存在不需要重新布局的View，且该View为根视图
             * 2: 存在不需要重新布局的View，且该View为子视图
             */
            var flag = 0
            while (viewParent != null) {
                val req = viewParent.isLayoutRequested
                if (req) {
                    sb += "${viewParent::class.simpleName} req=true\n"
                } else {
                    sb += "$viewParent req=false\n"
                    flag = if (viewParent.parent == null) 1 else 2
                }
                viewParent = viewParent.parent
            }
            KuiklyRenderLog.d("KuiklyRenderTracer", "root requestLayout $requestLayoutLogCount result=$sb flag=$flag ${Log.getStackTraceString(Throwable())}")
            requestLayoutLogCount++
            if (flag != 2) {
                parentView.requestedLayout = true
            }
        }
    }


    private fun logOnLayoutIfNeeded(changed: Boolean) {
        val parentView = parent as? KuiklyRenderView
        if (parentView != null && parentView.isDebugLogEnable() && onLayoutLogCount < LAYOUT_MAX_LOG_COUNT) {
            KuiklyRenderLog.d("KuiklyRenderTracer", "root onLayout $onLayoutLogCount, changed:$changed, left:$left, top:$top, right:$right, bottom:$bottom")
            onLayoutLogCount++
        }
        parentView?.requestedLayout = false
    }

    private fun getOrCreateTextSelector(): KRTextSelector {
        return textSelector ?: KRTextSelector(this).also { textSelector = it }
    }

    private fun resetTextSelector() {
        textSelector?.destroy()
        textSelector = null
    }

    companion object {
        const val VIEW_NAME = "KRView"
        private const val COMPOSE_ROOT_TAG_ID = -0x7C03905E // random unique negative int
        private const val PAGE_X = "pageX"
        private const val PAGE_Y = "pageY"
        private const val TOUCHES = "touches"
        private const val POINTER_ID = "pointerId"
        private const val POINTER_PRESSED = "pressed"
        private const val SCREEN_FRAME_PAUSE = "screenFramePause"
        private const val TIMESTAMP = "timestamp"
        private const val CONSUMED = "consumed"

        private const val EVENT_ACTION = "action"
        private const val SUPER_TOUCH = "superTouch"
        private const val EVENT_TOUCH_DOWN = "touchDown"
        private const val EVENT_TOUCH_MOVE = "touchMove"
        private const val EVENT_TOUCH_UP = "touchUp"
        private const val EVENT_TOUCH_CANCEL = "touchCancel"
        private const val EVENT_SCREEN_FRAME = "screenFrame"
        private const val LAYOUT_MAX_LOG_COUNT = 10

        private const val ATTR_SELECTABLE = "selectable"
        private const val ATTR_SELECTION_COLOR = "selectionColor"
        private const val METHOD_CREATE_SELECTION = "createSelection"
        private const val METHOD_CREATE_SELECTION_ALL = "createSelectionAll"
        private const val METHOD_GET_SELECTION = "getSelection"
        private const val METHOD_CLEAR_SELECTION = "clearSelection"
        private const val EVENT_SELECT_START = "selectStart"
        private const val EVENT_SELECT_CHANGE = "selectChange"
        private const val EVENT_SELECT_END = "selectEnd"
        private const val EVENT_SELECT_CANCEL = "selectCancel"

        /**
         * Whether the given View is marked as a compose root (SuperTouch enabled).
         */
        internal fun isComposeRoot(view: View?): Boolean =
            view?.getTag(COMPOSE_ROOT_TAG_ID) == true
    }

}
