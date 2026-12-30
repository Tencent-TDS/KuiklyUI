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

package com.tencent.kuikly.core.render.android.css.ktx

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.util.ArrayMap
import android.util.DisplayMetrics
import android.util.Size
import android.view.View
import android.view.View.AccessibilityDelegate
import android.view.ViewGroup
import android.view.ViewParent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.tencent.kuikly.core.render.android.IKuiklyRenderContext
import com.tencent.kuikly.core.render.android.KuiklyRenderView
import com.tencent.kuikly.core.render.android.adapter.KuiklyRenderLog
import com.tencent.kuikly.core.render.android.const.KRCssConst
import com.tencent.kuikly.core.render.android.css.animation.KRCSSAnimation
import com.tencent.kuikly.core.render.android.css.animation.KRCSSTransform
import com.tencent.kuikly.core.render.android.css.decoration.KRViewDecoration
import com.tencent.kuikly.core.render.android.css.gesture.KRCSSGestureDetector
import com.tencent.kuikly.core.render.android.css.gesture.KRCSSGestureListener
import com.tencent.kuikly.core.render.android.expand.component.KRView
import com.tencent.kuikly.core.render.android.export.KuiklyRenderCallback
import org.json.JSONObject

/**
 * 基础属性 key 集合（与下方 [setCommonProp] 的 when 分支一一对应）
 *
 * 注意: 新增基础属性时，必须在KRCssConst新增并同时更新这里和 [setCommonProp] 的 when 分支
 * 否则属性会被白名单拦截而不生效。
 */
internal val BASE_ATTR_KEY_SET: Set<String> = setOf(
    KRCssConst.OPACITY,
    KRCssConst.PREVENT_TOUCH,
    KRCssConst.CONSUME_TOUCH_DOWN,
    KRCssConst.VISIBILITY,
    KRCssConst.OVERFLOW,
    KRCssConst.BACKGROUND_COLOR,
    KRCssConst.TOUCH_ENABLE,
    KRCssConst.TRANSFORM,
    KRCssConst.BACKGROUND_IMAGE,
    KRCssConst.BOX_SHADOW,
    KRCssConst.BORDER_RADIUS,
    KRCssConst.BORDER,
    KRCssConst.CLICK,
    KRCssConst.DOUBLE_CLICK,
    KRCssConst.LONG_PRESS,
    KRCssConst.ANIMATION,
    KRCssConst.FRAME,
    KRCssConst.Z_INDEX,
    KRCssConst.PAN,
    KRCssConst.ANIMATION_COMPLETION_BLOCK,
    KRCssConst.ACCESSIBILITY,
    KRCssConst.ACCESSIBILITY_INFO,
    KRCssConst.DEBUG_NAME,
    KRCssConst.AUTO_DARK_ENABLE,
    KRCssConst.ACCESSIBILITY_ROLE,
    KRCssConst.TEST_TAG,
    KRCssConst.USE_OUTLINE,
    KRCssConst.CLIP_PATH
)

/**
 * 设置通用的css样式，支持的属性列表可以查看[KRCssConst]定义的属性
 * 这里为啥不用使用map<key, handler>来处理?
 * 1.通用属性不会太多, 使用when语句的可读性比map<key，handler>的方式好
 * 2.setCommonProp方法比较稳定，一般只有维护者一人编写
 * 3.降低内存开销
 * 这里的value类型是与kuiklyCore侧约定好的，因此没判断就使用强转
 * @param key css样式key
 * @param value css样式值
 * @return 是否处理
 *
 * 注意: 如果有新增基础属性的话，需要在[BASE_ATTR_KEY_SET]中也加上
 */
@Suppress("UNCHECKED_CAST")
fun View.setCommonProp(key: String, value: Any): Boolean {
    if (tryAddAnimationOperation(key, value)) {
        return true
    }
    if (key !in BASE_ATTR_KEY_SET) {
        return false
    }
    return when (key) {
        KRCssConst.OPACITY -> {
            opacity = (value as Number).toFloat()
            tryPropagatePendingOverBounds()
            true
        }
        KRCssConst.PREVENT_TOUCH -> {
            setPreventTouch(value as Boolean)
            true
        }
        KRCssConst.CONSUME_TOUCH_DOWN -> {
            setTouchDownConsumeOnce(value as Boolean)
            true
        }
        KRCssConst.VISIBILITY -> {
            visibility = if ((value as Int) == 0) View.GONE else View.VISIBLE
            tryPropagatePendingOverBounds()
            true
        }
        KRCssConst.OVERFLOW -> {
            overflow = (value as Int) == 1
            tryPropagatePendingOverBounds()
            true
        }
        KRCssConst.BACKGROUND_COLOR -> {
            hrBackgroundColor = (value as String).toColor()
            true
        }
        KRCssConst.TOUCH_ENABLE -> {
            isEnabled = (value as Int) == 1
            true
        }
        KRCssConst.TRANSFORM -> {
            applyTransform(value)
            true
        }
        KRCssConst.BACKGROUND_IMAGE -> {
            backgroundLinearGradient = value as String
            true
        }
        KRCssConst.BOX_SHADOW -> {
            boxShadow = value as String
            true
        }
        KRCssConst.BORDER_RADIUS -> {
            borderRadius = value as String
            tryPropagatePendingOverBounds()
            true
        }
        KRCssConst.BORDER -> {
            borderStyle = value as String
            true
        }
        KRCssConst.CLICK -> {
            addEventListener(KRCSSGestureListener.TYPE_CLICK, object : KuiklyRenderCallback {
                private val hrClickCallback = value as KuiklyRenderCallback
                override fun invoke(result: Any?) {
                    getViewData<KuiklyRenderCallback>(KRCssConst.PRE_CLICK)?.invoke(result)
                    hrClickCallback.invoke(result)
                }
            })
            true
        }
        KRCssConst.DOUBLE_CLICK -> {
            addEventListener(KRCSSGestureListener.TYPE_DOUBLE_CLICK, value as KuiklyRenderCallback)
            true
        }
        KRCssConst.LONG_PRESS -> {
            addEventListener(KRCSSGestureListener.TYPE_LONG_PRESS, value as KuiklyRenderCallback)
            true
        }
        KRCssConst.ANIMATION -> {
            setHRAnimation(value as String)
            true
        }
        KRCssConst.FRAME -> {
            frame = value as Rect
            hadSetFrame = true
            dispatchOnSetFrame(value)
            if (KuiklyRenderView.lazyClipChildren) {
                updateClipChildrenWithFrameBounds(value)
            }
            true
        }
        KRCssConst.Z_INDEX -> {
            z = value.toNumberFloat()
            true
        }
        KRCssConst.PAN -> {
            addEventListener(KRCSSGestureListener.TYPE_PAN, value as KuiklyRenderCallback)
            true
        }
        KRCssConst.ANIMATION_COMPLETION_BLOCK -> {
            animationCompletionBlock = value as KuiklyRenderCallback
            true
        }
        KRCssConst.ACCESSIBILITY -> {
            val msg = value as String
            putViewData(KRCssConst.ACCESSIBILITY, msg)
            contentDescription = msg
            setAccessibilityImportance(msg, getViewData(KRCssConst.ACCESSIBILITY_ROLE) ?: "")
            initAccessibilityDelegate()
            setFocusable(true)
            true
        }
        KRCssConst.ACCESSIBILITY_INFO -> {
            setAccessibilityInfo(value)
            true
        }
        KRCssConst.DEBUG_NAME -> {
            val name = value as String
            contentDescription = name
            putViewData(KRCssConst.DEBUG_NAME, name)
            // RichTextView may set plain text before debugName; init delegate once both are ready.
            if (!getViewData<String>(KRCssConst.PLAIN_TEXT_FOR_A11Y).isNullOrEmpty()) {
                initAccessibilityDelegateIfNeeded()
            }
            true
        }
        KRCssConst.AUTO_DARK_ENABLE -> {
            // 系统深色主题只有 Android Q 以上支持
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                isForceDarkAllowed = (value as Int) == 1
            }
            true
        }
        KRCssConst.ACCESSIBILITY_ROLE -> {
            setAccessibilityRole(value)
            true
        }
        KRCssConst.TEST_TAG -> {
            setTestTag(value)
            true
        }
        KRCssConst.USE_OUTLINE -> {
            obtainViewDecorator().useOutline = value as Boolean
            true
        }

        KRCssConst.CLIP_PATH -> {
            obtainViewDecorator().clipPathData = value as String
            tryPropagatePendingOverBounds()
            true
        }
        else -> false
    }
}

fun View.drawCommonDecoration(canvas: Canvas) {
    optViewDecorator()?.drawCommonDecoration(frameWidth, frameHeight, canvas)
}

fun View.drawCommonForegroundDecoration(canvas: Canvas) {
    optViewDecorator()?.drawCommonForegroundDecoration(frameWidth, frameHeight, canvas)
}

fun View.hasCustomClipPath(): Boolean {
    return optViewDecorator()?.hasCustomClipPath() == true
}

/**
 * 重置[View]对象的css样式。[com.tencent.kuikly.core.render.android.export.IKuiklyRenderViewExport.reusable]为true时，
 * 可以在[com.tencent.kuikly.core.render.android.export.IKuiklyRenderViewExport.resetProp]中调用该方法重置通用的css样式
 *
 * <p>这里为啥不用使用map<key, handler>来处理?
 *
 * <p>1.通用属性不会太多, 使用when语句的可读性比map<key，handler>的方式好
 *
 * <p>2.setCommonProp方法比较稳定，一般只有维护者一人编写
 *
 * <p>3.降低内存开销
 *
 * @param propKey 重置的key
 * @return 是否处理
 */
fun View.resetCommonProp(propKey: String): Boolean {
    if (propKey !in BASE_ATTR_KEY_SET) {
        return false
    }
    when (propKey) {
        KRCssConst.OPACITY -> {
            opacity = 1f
            return true
        }
        KRCssConst.PREVENT_TOUCH -> {
            setPreventTouch(false)
            return true
        }
        KRCssConst.VISIBILITY -> {
            visibility = View.VISIBLE
            return true
        }
        KRCssConst.OVERFLOW -> {
            resetOverflow()
            return true
        }
        KRCssConst.BACKGROUND_COLOR -> {
            resetHRBackground()
            return true
        }
        KRCssConst.TOUCH_ENABLE -> {
            isEnabled = true
            return true
        }
        KRCssConst.TRANSFORM -> {
            resetTransform()
            return true
        }
        KRCssConst.BACKGROUND_IMAGE -> {
            resetHRBackground()
            return true
        }
        KRCssConst.BOX_SHADOW -> {
            resetHRBackground()
            return true
        }
        KRCssConst.BORDER_RADIUS -> {
            resetHRBackground()
            return true
        }
        KRCssConst.BORDER -> {
            resetBorder()
            return true
        }
        KRCssConst.CLICK -> {
            resetEventListener()
            return true
        }
        KRCssConst.DOUBLE_CLICK -> {
            resetEventListener()
            return true
        }
        KRCssConst.LONG_PRESS -> {
            resetEventListener()
            return true
        }
        KRCssConst.PAN -> {
            resetEventListener()
            return true
        }
        KRCssConst.ANIMATION -> {
            setHRAnimation(null)
            return true
        }
        KRCssConst.ANIMATION_COMPLETION_BLOCK -> {
            animationCompletionBlock = null
            return true
        }
        KRCssConst.FRAME -> {
            resetFrame()
            return true
        }
        KRCssConst.Z_INDEX -> {
            z = 0f
            return true
        }
        KRCssConst.ACCESSIBILITY -> {
            removeViewData<String>(KRCssConst.HAD_INIT_ACCESSIBILITY_DELEGATE)
            removeViewData<String>(KRCssConst.ACCESSIBILITY)
            accessibilityDelegate = null
            contentDescription = null
            resetAccessibilityImportance()
            return true
        }
        KRCssConst.DEBUG_NAME -> {
            removeViewData<String>(KRCssConst.DEBUG_NAME)
            contentDescription = null
            return true
        }
        KRCssConst.USE_OUTLINE -> {
            destroyViewDecorator()
            return true
        }
        KRCssConst.ACCESSIBILITY_ROLE -> {
            removeViewData<Boolean>(KRCssConst.HAD_INIT_ACCESSIBILITY_DELEGATE)
            removeViewData<String>(KRCssConst.ACCESSIBILITY_ROLE)
            accessibilityDelegate = null
            resetAccessibilityImportance()
            return true
        }
        KRCssConst.CLIP_PATH -> {
            destroyViewDecorator()
            return true
        }
    }
    return false
}

/**
 * 为View扩展opacity属性
 */
private var View.opacity: Float
    get() {
        return alpha
    }
    set(value) {
        alpha = value
    }

/**
 * 当前View所在的触摸容器是否已由Kuikly消费手势。
 * 只沿祖先链查找，避免某个容器（如滑动中被移除的Dialog）未复位的状态影响其他容器内的列表。
 */
internal val View.touchConsumeByKuikly: Boolean
    get() {
        var ancestor = parent
        while (ancestor != null) {
            if (ancestor is KRView && ancestor.preventTouch) {
                return true
            }
            ancestor = ancestor.parent
        }
        return false
    }
internal val touchConsumeByNative
    get() = nativeGestureViewHashCodeSet.isNotEmpty()
internal var touchDownConsumeOnce = false

/**
 * 用于记录当前正在消费Native手势的View的集合，如果不为空则表现当前已经被Native消费了手势
 */
internal var nativeGestureViewHashCodeSet = mutableSetOf<Int>()

/**
 * 阻止容器内的原生列表处理Touch事件，状态保存在容器自身，仅对superTouch模式的[KRView]生效
 */
fun View.setPreventTouch(value: Boolean) {
    (this as? KRView)?.preventTouch = value
}

fun View.setTouchDownConsumeOnce(value: Boolean) {
    touchDownConsumeOnce = value
}

/**
 * 为View扩展overflow属性
 */
private var View.overflow: Boolean
    get() = getViewData<Boolean>(KRCssConst.OVERFLOW) ?: false
    set(value) {
        if (this !is ViewGroup) {
            return
        }

        val currentOverFlow = overflow
        if (currentOverFlow == value) {
            return
        }

        putViewData(KRCssConst.OVERFLOW, value)
        if (!value) {
            clipBounds = null
            removeOnSetFrameObserver(KRCssConst.OVERFLOW)
        } else {
            val onSetFrameBlock = observeOnSetFrame(KRCssConst.OVERFLOW) {
                if (Rect(0, 0, it.right, it.bottom) != clipBounds) {
                    clipBounds = Rect().apply {
                        left = 0
                        top = 0
                        right = frame.right
                        bottom = frame.bottom
                    }
                }
            }

            if (hadSetFrame) {
                onSetFrameBlock.invoke(frame)
            }
        }
    }

private fun View.resetOverflow() {
    clipBounds = null
    removeViewData<Boolean>(KRCssConst.OVERFLOW)
}

private fun View.resetFrame() {
    removeOnSetFrameObservers()
    frame = Rect()
    hadSetFrame = false
}

/**
 * 通知触发setFrame
 */
fun View.dispatchOnSetFrame(frame: Rect) {
    getViewData<MutableMap<String, OnSetFrameBlock>>(KRCssConst.ON_SET_FRAME_BLOCK_OBSERVERS)?.forEach {
        it.value(frame)
    }
}

/**
 * 监听frame的设置
 */
fun View.observeOnSetFrame(propKey: String, onSetFrameBlock: OnSetFrameBlock): OnSetFrameBlock {
    val map = getViewData<MutableMap<String, OnSetFrameBlock>>(KRCssConst.ON_SET_FRAME_BLOCK_OBSERVERS)
        ?: mutableMapOf<String, OnSetFrameBlock>().apply {
            putViewData(KRCssConst.ON_SET_FRAME_BLOCK_OBSERVERS, this)
        }
    map[propKey] = onSetFrameBlock
    return onSetFrameBlock
}

/**
 * 移除对setFrame的所有监听
 */
fun View.removeOnSetFrameObservers() {
    removeViewData<MutableMap<String, OnSetFrameBlock>>(KRCssConst.ON_SET_FRAME_BLOCK_OBSERVERS)
}

fun View.removeOnSetFrameObserver(propKey: String) {
    val map = getViewData<MutableMap<String, OnSetFrameBlock>>(KRCssConst.ON_SET_FRAME_BLOCK_OBSERVERS)
    map?.also {
        it.remove(propKey)
        if (it.isEmpty()) {
            removeViewData<MutableMap<String, OnSetFrameBlock>>(KRCssConst.ON_SET_FRAME_BLOCK_OBSERVERS)
        }
    }
}

var View.hadSetFrame: Boolean
    get() = getViewData<Boolean>(KRCssConst.HAD_SET_FRAME) ?: false
    set(value) {
        if (value) {
            putViewData(KRCssConst.HAD_SET_FRAME, true)
        } else {
            removeViewData<Boolean>(KRCssConst.HAD_SET_FRAME)
        }
    }

typealias OnSetFrameBlock = (frame: Rect) -> Unit

/**
 * 为View扩展背景颜色
 */
internal var View.hrBackgroundColor: Int
    get() {
        return optViewDecorator()?.backgroundColor ?: 0
    }
    set(value) {
        obtainViewDecorator().backgroundColor = value
    }

/**
 * 为View扩展渐变属性
 */
private var View.backgroundLinearGradient: String?
    get() = optViewDecorator()?.backgroundImage
    set(value) {
        obtainViewDecorator().backgroundImage = value ?: KRCssConst.EMPTY_STRING
    }

/**
 * 为View扩展阴影属性
 */
private var View.boxShadow: String?
    get() = optViewDecorator()?.boxShadow
    set(value) {
        val viewDecorator = obtainViewDecorator()
        viewDecorator.boxShadow = value ?: KRCssConst.EMPTY_STRING
        if (KuiklyRenderView.lazyClipChildren && viewDecorator.hasBoxShadow) {
            // View 已挂载时，若直接父容器不需要裁剪内容，则立即关闭其 clipChildren。
            (parent as? ViewGroup)?.also { parentView ->
                if (parentView.clipChildren && !parentView.shouldClipContent) {
                    parentView.clipChildren = false
                }
            }
            parent?.setContentOverBounds()
        }
    }

/**
 * 为View扩展borderRadius属性
 */
private var View.borderRadius: String?
    get() = optViewDecorator()?.borderRadius
    set(value) {
        obtainViewDecorator().borderRadius = value ?: KRCssConst.EMPTY_STRING
        invalidate()
    }

/**
 * 为View扩展borderStyle属性
 */
private var View.borderStyle: String?
    get() = optViewDecorator()?.borderStyle
    set(value) {
        obtainViewDecorator().borderStyle = value ?: KRCssConst.EMPTY_STRING
    }

/**
 * 重置View的background
 */
private fun View.resetHRBackground() {
    background = null
    destroyViewDecorator()
}

private fun View.resetBorder() {
    destroyViewDecorator()
    if (!isBeforeM) {
        foreground = null
    }
}

/**
 * 获取或创建View的装饰器（始终返回非空实例）
 */
internal fun View.obtainViewDecorator(): KRViewDecoration {
    return getViewData(KRCssConst.VIEW_DECORATOR) ?: KRViewDecoration(this).also {
        putViewData(KRCssConst.VIEW_DECORATOR, it)
    }
}

/**
 * 获取View的装饰器（可能为空，不会自动创建）
 */
internal fun View.optViewDecorator(): KRViewDecoration? {
    return getViewData(KRCssConst.VIEW_DECORATOR)
}

/**
 * 销毁View的装饰器
 */
internal fun View.destroyViewDecorator() {
    removeViewData<KRViewDecoration>(KRCssConst.VIEW_DECORATOR) ?: return
    if (outlineProvider != null) {
        outlineProvider = null
        clipToOutline = false
    }
}

/**
 * 添加事件监听
 * @param type 事件类型
 * @param callback 事件回调
 */
@SuppressLint("ClickableViewAccessibility")
fun View.addEventListener(type: Int, callback: KuiklyRenderCallback) {
    val gestureDetector = getViewData(KRCSSGestureDetector.GESTURE_TAG) ?: KRCSSGestureDetector(
        context, this@addEventListener, KRCSSGestureListener(context as? IKuiklyRenderContext)).also {
        putViewData(KRCSSGestureDetector.GESTURE_TAG, it)
        setOnTouchListener { _, event -> it.onTouchEvent(event) }
    }
    gestureDetector.addListener(type, callback)
}

/**
 * 获取事件是否注册监听
 * @param type 事件类型
 * @return true 事件已监听，false 事件未监听
 */
fun View.hasEventListener(type: Int): Boolean {
    val gestureDetector = getViewData<KRCSSGestureDetector>(KRCSSGestureDetector.GESTURE_TAG)
    if (gestureDetector != null) {
        return gestureDetector.hasListener(type)
    }
    return false
}

/**
 * 重置事件监听
 */
fun View.resetEventListener() {
    setOnTouchListener(null)
    removeViewData<Any>(KRCSSGestureDetector.GESTURE_TAG)
}

/**
 * 尝试记录动画操作
 * @param key 属性key
 * @param value 属性值
 * @return 返回true代表key属性是支持动画并且记录一个待执行的动画到[KRCSSAnimation]中
 * 返回false代表key属性不支持动画
 */
private fun View.tryAddAnimationOperation(key: String, value: Any): Boolean {
    val animation = hrAnimation
    if (animation != null && animation.supportAnimation(key)) {
        animation.addAnimationOperation(key, value)
        return true
    }
    return false
}

/**
 * 设置动画描述类
 * @param animation 描述animation的字符串
 */
private fun View.setHRAnimation(animation: String?) {
    when {
        animation == null -> { // View复用时，清除掉动画
            getViewData<ArrayMap<Int, KRCSSAnimation>>(KRCssConst.ANIMATION_QUEUE)?.toMap()?.forEach { (_, v) ->
                v.cancelAnimation()
                v.removeFromAnimationQueue()
            }
        }
        animation.isEmpty() -> {
            hrAnimation = null
            getViewData<ArrayMap<Int, KRCSSAnimation>>(KRCssConst.ANIMATION_QUEUE)?.toMap()?.forEach { (_, v) ->
                // 取消所有正在播放中的动画，启动新的动画
                if (v.isPlaying()) {
                    v.cancelAnimation()
                    v.removeFromAnimationQueue()
                } else {
                    v.commitAnimation()
                }
            }
        }
        else -> {
            val newAnimation = KRCSSAnimation(animation, this, context as? IKuiklyRenderContext)
            newAnimation.onAnimationEndBlock = { hrAnimation: KRCSSAnimation, isCancel, propKey, animationKey ->
                animationCompletionBlock?.invoke(mapOf(
                    "finish" to if (isCancel) 0 else 1,
                    "attr" to propKey,
                    "animationKey" to animationKey
                ))
                hrAnimation.removeFromAnimationQueue()
            }
            hrAnimation = newAnimation
            addHRAnimation(newAnimation)
        }
    }
}

/**
 * 为View扩展[KRCSSAnimation]属性
 * 表示当前正在设置的animation
 */
private var View.hrAnimation: KRCSSAnimation?
    get() {
        return getViewData(KRCssConst.ANIMATION)
    }
    set(value) {
        val animation = hrAnimation
        if (value == animation) {
            return
        }

        if (value == null) {
            removeViewData<KRCSSAnimation>(KRCssConst.ANIMATION) ?: return
        } else {
            putViewData(KRCssConst.ANIMATION, value)
        }
    }

/**
 * 将动画添加到动画队列中
 * @param hrAnimation 待添加的动画
 */
private fun View.addHRAnimation(hrAnimation: KRCSSAnimation) {
    val animationQueue = getViewData<ArrayMap<Int, KRCSSAnimation>>(KRCssConst.ANIMATION_QUEUE)
        ?: ArrayMap<Int, KRCSSAnimation>().apply {
            putViewData(KRCssConst.ANIMATION_QUEUE, this)
        }
    animationQueue[hrAnimation.hashCode()] = hrAnimation
}

/**
 * 将动画从动画队列中移除
 * @param hrAnimation 待移除的动画
 */
internal fun View.removeHRAnimation(hrAnimation: KRCSSAnimation) {
    val animationQueue =
        getViewData<ArrayMap<Int, KRCSSAnimation>>(KRCssConst.ANIMATION_QUEUE) ?: return
    animationQueue.remove(hrAnimation.hashCode())
    if (animationQueue.isEmpty()) {
        removeViewData<ArrayMap<Int, KRCSSAnimation>>(KRCssConst.ANIMATION_QUEUE)
    }
}

/**
 * 清除所有正在运行的动画
 */
internal fun View.stopAnimations() {
    getViewData<ArrayMap<Int, KRCSSAnimation>>(KRCssConst.ANIMATION_QUEUE)?.values?.forEach {
        if (it?.isPlaying() == true) {
            it.cancelAnimation()
        }
    }
}

/**
 * 将[String]类型描述的transform应用到View上
 * @param transform transform描述
 */
private fun View.applyTransform(transform: Any) {
    val onSetFrameBlock = observeTransformBlock(transform)
    if (hadSetFrame) {
        onSetFrameBlock.invoke(frame)
    }
}

private fun View.observeTransformBlock(transform: Any): OnSetFrameBlock {
    return observeOnSetFrame(KRCssConst.TRANSFORM) {
        if (transform is String) {
            KRCSSTransform(transform, this).applyTransform()
        } else if (transform is KRCSSTransform) {
            transform.applyTransform()
        }
    }
}

private var View.animationCompletionBlock: KuiklyRenderCallback?
    get() {
        return getViewData(KRCssConst.ANIMATION_COMPLETION_BLOCK)
    }
    set(value) {
        if (value != null) {
            putViewData(KRCssConst.ANIMATION_COMPLETION_BLOCK, value)
        } else {
            removeViewData<KuiklyRenderCallback>(KRCssConst.ANIMATION_COMPLETION_BLOCK)
        }
    }

/**
 * 重置transform
 */
private fun View.resetTransform() {
    KRCSSTransform(null, this).resetTransform()
}

/**
 * 根据key获取View关联的数据
 * @param T key关联的数据类型
 * @param key 关联数据的key
 * @return 被关联的数据
 */
fun <T> View.getViewData(key: String): T? {
    val hippyRenderViewContext = context as? com.tencent.kuikly.core.render.android.IKuiklyRenderContext
        ?: return null
    return hippyRenderViewContext.getViewData<T>(this, key)
}

/**
 * 将key与value关联起来，并保存到View中
 * @param key 关联的key
 * @param value 被关联的数据
 */
fun View.putViewData(key: String, value: Any) {
    val hippyRenderViewContext = context as? com.tencent.kuikly.core.render.android.IKuiklyRenderContext
        ?: return
    hippyRenderViewContext.putViewData(this, key, value)
}

/**
 * 移除key关联的数据
 * @param T 数据类型
 * @param key 关联的key
 * @return 被移除的数据
 */
fun <T> View.removeViewData(key: String): T? {
    val hippyRenderViewContext = context as? com.tencent.kuikly.core.render.android.IKuiklyRenderContext
        ?: return null
    return hippyRenderViewContext.removeViewData(this, key)
}

fun View.clearViewData() {
    (context as? IKuiklyRenderContext)?.clearViewData(this)
}

/**
 * 将字符串安全转换到JSONObject对象
 */
fun String?.toJSONObjectSafely(): JSONObject = JSONObject(this ?: "{}")

private const val ROLE_NONE = "none"
private fun View.setAccessibilityRole(propValue: Any) {
    val value = when (propValue as String) {
        "button" -> Button::class.java.name
        "search" -> EditText::class.java.name
        "text" -> TextView::class.java.name
        "image" -> ImageView::class.java.name
        "checkbox" -> CheckBox::class.java.name
        "none" -> ROLE_NONE
        else -> ""
    }
    putViewData(KRCssConst.ACCESSIBILITY_ROLE, value)
    setAccessibilityImportance(getViewData(KRCssConst.ACCESSIBILITY) ?: "", value)
    initAccessibilityDelegate()
}

private fun View.setTestTag(propValue: Any) {
    val tag = propValue as String
    putViewData(KRCssConst.TEST_TAG, tag)
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    initAccessibilityDelegate()
}

private fun View.setAccessibilityInfo(propValue: Any) {
    putViewData(KRCssConst.ACCESSIBILITY_INFO, propValue)
    initAccessibilityDelegate()
}

private fun View.setAccessibilityImportance(description: String, role: String) {
    importantForAccessibility = if (role == ROLE_NONE) {
        View.IMPORTANT_FOR_ACCESSIBILITY_NO
    } else if (description.isEmpty()) {
        View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
    } else {
        View.IMPORTANT_FOR_ACCESSIBILITY_YES
    }
}

private fun View.resetAccessibilityImportance() {
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
}

internal fun View.hasInitAccessibilityDelegate(): Boolean {
    return getViewData<Boolean>(KRCssConst.HAD_INIT_ACCESSIBILITY_DELEGATE) == true
}

internal fun View.initAccessibilityDelegateIfNeeded() {
    if (!hasInitAccessibilityDelegate()) {
        initAccessibilityDelegate()
    }
}

private fun View.initAccessibilityDelegate() {
    if (getViewData<Boolean>(KRCssConst.HAD_INIT_ACCESSIBILITY_DELEGATE) == true) {
        return
    }
    accessibilityDelegate = object : AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            val name = getViewData<String>(KRCssConst.ACCESSIBILITY_ROLE)
            if (name != null) {
                info.className = name
            }

            getViewData<String>(KRCssConst.ACCESSIBILITY_INFO)?.apply {
                val flags = (this as String).split(" ")
                info.isClickable = flags[0] == "1"
                info.isLongClickable = flags[1] == "1"
            }

            getViewData<String>(KRCssConst.TEST_TAG)?.apply {
                info.viewIdResourceName = this
            }

            // Expose plain text for canvas-drawn views (e.g. KRRichTextView) only when the
            // framework injected debugName (debugUIInspector). Without it, keep legacy a11y.
            val a11yText = getViewData<String>(KRCssConst.PLAIN_TEXT_FOR_A11Y)
            if (!a11yText.isNullOrEmpty() && hasDebugName()) {
                info.text = a11yText
            }

            if (hasEventListener(KRCSSGestureListener.TYPE_CLICK)) {
                info.isClickable = true
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
            }

            if (hasEventListener(KRCSSGestureListener.TYPE_LONG_PRESS)) {
                info.isLongClickable = true
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK)
            }
        }

        override fun sendAccessibilityEventUnchecked(host: View, event: AccessibilityEvent) {
            // 避免因为内容变化对Compose得stateDescription造成重复播报
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
                return
            }
            super.sendAccessibilityEventUnchecked(host, event)
        }

    }
    putViewData(KRCssConst.HAD_INIT_ACCESSIBILITY_DELEGATE, true)
}

internal fun View.hasDebugName(): Boolean {
    return getViewData<String>(KRCssConst.DEBUG_NAME) != null
}

private var innerStatusBarHeight = -1
val Context.statusBarHeight: Int
    @SuppressLint("InternalInsetResource")
    get() {
        if (innerStatusBarHeight == -1) {
            try {
                resources?.getIdentifier("status_bar_height", "dimen", "android")?.also {
                    innerStatusBarHeight = resources.getDimensionPixelSize(it)
                }
            } catch (e: Resources.NotFoundException) {
                KuiklyRenderLog.i("KRCssViewExt", "getStatusBarError: $e")
            }
        }
        return innerStatusBarHeight
    }

private var innerScreenWidth = -1
val Context.screenWidth: Int
    get() {
        if (innerScreenWidth == -1) {
            innerScreenWidth = getDisplaySize(this).width
        }
        return innerScreenWidth
    }

 val Context.activity: Activity?
    get() {
        var context = this
        if (context is Activity) {
            return context
        } else {
            while (context is ContextWrapper) {
                if (context.baseContext is Activity) {
                    return context.baseContext as Activity
                }
                context = context.baseContext
            }
        }
        return null
    }

private var innerScreenHeight = -1
val Context.screenHeight: Int
    get() {
        if (innerScreenHeight == -1) {
            innerScreenHeight = getDisplaySize(this).height
        }
        return innerScreenHeight
    }

internal fun getDisplaySize(context: Context): Size {
    val manager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    val metrics = DisplayMetrics()
    manager.defaultDisplay.getRealMetrics(metrics)
    return Size(metrics.widthPixels, metrics.heightPixels)
}

private var innerVersionName = "-1"
val Context.versionName: String
    get() {
        if (innerVersionName == "-1") {
            try {
                innerVersionName = packageManager.getPackageInfo(packageName, 0).versionName ?: innerVersionName
            } catch (t: Throwable) {
                KuiklyRenderLog.e("KRCSSViewExtension", "versionName error: $t")
            }
        }
        return innerVersionName
    }

@Deprecated("实际是 SDK_INT <= M，包含 Android 6.0。判断 M 之前请直接比较 SDK_INT < VERSION_CODES.M")
val isBeforeM: Boolean
    get() = Build.VERSION.SDK_INT <= Build.VERSION_CODES.M

val isBeforeOreoMr1: Boolean
    get() = Build.VERSION.SDK_INT <= Build.VERSION_CODES.O_MR1

val isAfterAndroid11: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

internal fun View.setFrameForAndroidM(frame: Rect) {
    var lp = layoutParams
    if (lp is ViewGroup.MarginLayoutParams) {
        lp.leftMargin = frame.left
        lp.topMargin = frame.top
    } else {
        lp = FrameLayout.LayoutParams(0, 0).apply {
            leftMargin = frame.left
            topMargin = frame.top
        }
    }
    lp.width = frame.right
    lp.height = frame.bottom
    layoutParams = lp
}

// ====================== 以下 Clip Children 相关 ===================
// should clip content
internal val ViewGroup.shouldClipContent: Boolean get() = opacity == 0f ||
        visibility == View.GONE ||
        overflow ||
        optViewDecorator()?.needClip == true

// handle shouldClipContent change from true to false
private fun View.tryPropagatePendingOverBounds() {
    if (KuiklyRenderView.lazyClipChildren) {
        val viewGroup = this as? ViewGroup ?: return
        val parent = parent as? ViewGroup ?: return
        if (parent.clipChildren && viewGroup.contentOverBounds() && !viewGroup.shouldClipContent) {
            parent.clipChildren = false
            parent.setContentOverBounds()
        }
    }
}

// transform over bounds
internal fun View.setTransformOverBounds() {
    parent?.setContentOverBounds() ?: putViewData(KRCssConst.TRANSFORM_OVER_BOUNDS, true)
}
internal fun View.transformOverBounds(): Boolean {
    return getViewData<Boolean>(KRCssConst.TRANSFORM_OVER_BOUNDS) == true
}

// frame over bounds
/**
 * 判断frame是否超出bounds，Rect内部字段的含义：left/top表示相对位置，right/bottom表示宽高
 */
private fun Rect.overBounds(bounds: Rect): Boolean {
    return left < 0 || top < 0 || left + right > bounds.right || top + bottom > bounds.bottom
}
internal fun View.frameOverBounds(): Boolean {
    val currentFrame = if (hadSetFrame) this.frame else return false
    val parent = parent as? ViewGroup ?: return false
    val parentFrame = if (parent.hadSetFrame) parent.frame else return false
    return currentFrame.overBounds(parentFrame)
}

// content over bounds
internal fun ViewParent.setContentOverBounds() {
    var view = this as? ViewGroup ?: return
    while (view !is KuiklyRenderView) {
        val parent = view.parent
        if (parent is ViewGroup && !parent.clipChildren) {
            // already not clip
            break
        }
        if (parent !is ViewGroup || view.shouldClipContent) {
            view.putViewData(KRCssConst.CONTENT_OVER_BOUNDS, true)
            break
        }
        parent.clipChildren = false
        view = parent
    }
}
internal fun ViewGroup.contentOverBounds(): Boolean {
    return getViewData<Boolean>(KRCssConst.CONTENT_OVER_BOUNDS) == true
}

internal fun View.updateClipChildrenWithFrameBounds(frame: Rect) {
    if (this is ViewGroup) {
        // check children first
        val parentClipChildren = (parent as? ViewGroup)?.clipChildren ?: true
        if (parentClipChildren && !this.contentOverBounds()) {
            for (i in 0 until childCount) {
                val child = getChildAt(i)
                if (child.hadSetFrame && child.frame.overBounds(frame)) {
                    this.setContentOverBounds()
                    return
                }
            }
        }
    }
    val parent = parent as? ViewGroup ?: return
    if ((parent.parent as? ViewGroup)?.clipChildren == false || parent.contentOverBounds()) {
        return
    }
    val parentFrame = if (parent.hadSetFrame) parent.frame else return
    if (frame.overBounds(parentFrame)) {
        parent.setContentOverBounds()
    }
}
// ====================== 以上 Clip Children 相关 ===================
