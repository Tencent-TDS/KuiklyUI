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
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Paint.FontMetricsInt
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.LeadingMarginSpan
import android.text.style.MetricAffectingSpan
import android.text.style.ReplacementSpan
import android.util.SizeF
import android.view.ViewGroup
import androidx.annotation.RequiresApi
import com.tencent.kuikly.core.render.android.IKuiklyRenderContext
import com.tencent.kuikly.core.render.android.IKuiklyRenderContextWrapper
import com.tencent.kuikly.core.render.android.adapter.KuiklyRenderAdapterManager
import com.tencent.kuikly.core.render.android.adapter.TextPostProcessorInput
import com.tencent.kuikly.core.render.android.const.KRCssConst
import com.tencent.kuikly.core.render.android.const.KRExtConst
import com.tencent.kuikly.core.render.android.const.KRViewConst
import com.tencent.kuikly.core.render.android.css.decoration.BoxShadow
import com.tencent.kuikly.core.render.android.css.gesture.KRCSSGestureListener
import com.tencent.kuikly.core.render.android.css.ktx.*
import com.tencent.kuikly.core.render.android.expand.component.text.*
import com.tencent.kuikly.core.render.android.export.IKuiklyRenderShadowExport
import com.tencent.kuikly.core.render.android.export.KuiklyRenderCallback
import org.json.JSONArray
import java.text.Bidi
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * KTV 富文本组件，支持简单文本和富文本两种模式
 */
class KRRichTextView(context: Context) : KRView(context), KRRichTextViewDrawer.Callback {

    private var richTextShadow: KRRichTextShadow? = null
    private var textDrawer: KRRichTextViewDrawer? = null
    private var isRichTextMode = false
    private var parentTextSelector: KRTextSelector? = null
    private var activeLongPressSpanIndex: Int = -1

    override fun onDetachedFromWindow() {
        if (hasSelection()) {
            parentTextSelector?.postInvalidate()
        }
        parentTextSelector = null
        clearActiveLongPressSpanIndex()
        super.onDetachedFromWindow()
    }

    override val reusable: Boolean
        get() = true

    override fun setShadow(shadow: IKuiklyRenderShadowExport) {
        super.setShadow(shadow)
        richTextShadow = (shadow as KRRichTextShadow).also {
            isRichTextMode = it.isRichTextMode
        }
        initTextLayout(richTextShadow)
        invalidate()
    }

    override fun setLayoutParams(params: ViewGroup.LayoutParams?) {
        super.setLayoutParams(params)
        initTextLayout(richTextShadow)
    }

    override fun resetShadow() {
        super.resetShadow()
        richTextShadow = null
        textDrawer = null
        isRichTextMode = false
        clearActiveLongPressSpanIndex()
        putViewData(KRCssConst.PLAIN_TEXT_FOR_A11Y, "")
    }

    override fun setProp(propKey: String, propValue: Any): Boolean {
        return when (propKey) {
            KRCssConst.CLICK -> {
                super.setProp(propKey, createRichTextClickProxy(propValue))
            }
            KRCssConst.LONG_PRESS -> {
                super.setProp(propKey, createRichTextLongPressProxy(propValue))
            }
            KRCssConst.BACKGROUND_IMAGE -> { // 文字渐变在textShadow实现
                true
            }
            else -> {
                super.setProp(propKey, propValue)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawText(canvas)
    }

    private fun drawText(canvas: Canvas) {
        textDrawer?.also {
            canvas.save()
            canvas.translate(paddingLeft.toFloat(), paddingTop.toFloat())
            // 选区高亮先绘制，文字再覆盖在其上方：否则半透明高亮会与已完成抗锯齿的文字笔画二次混合，
            // 导致选中文字发灰、对比度下降。绘制顺序与 iOS（KRLabel）和鸿蒙保持一致。
            parentTextSelector?.drawSelection(this, canvas)
            it.draw(canvas)
            canvas.restore()
        }
    }

    private fun createRichTextClickProxy(propValue: Any): KuiklyRenderCallback {
        return object : KuiklyRenderCallback {
            val originClickCallback = propValue as KuiklyRenderCallback

            override fun invoke(result: Any?) {
                if (!isRichTextMode) {
                    originClickCallback.invoke(result)
                } else {
                    originClickCallback.invoke(createRichTextClickCallbackParams(result))
                }
            }
        }
    }

    private fun createRichTextLongPressProxy(propValue: Any): KuiklyRenderCallback {
        return object : KuiklyRenderCallback {
            val originLongPressCallback = propValue as KuiklyRenderCallback

            override fun invoke(result: Any?) {
                if (!isRichTextMode) {
                    originLongPressCallback.invoke(result)
                } else {
                    originLongPressCallback.invoke(createRichTextLongPressCallbackParams(result))
                }
            }
        }
    }

    private fun createRichTextClickCallbackParams(result: Any?): Map<String, Any> {
        val map = result as MutableMap<String, Any>
        map["index"] = findSpanIndex(map)
        return map
    }

    private fun createRichTextLongPressCallbackParams(result: Any?): Map<String, Any> {
        val map = result as MutableMap<String, Any>
        val state = map[KRCSSGestureListener.EVENT_STATE] as? String
        val spanIndex = if (state == KRCSSGestureListener.EVENT_STATE_START) {
            resolveLongPressSpanIndex(map)
        } else {
            activeLongPressSpanIndex
        }
        map["index"] = spanIndex
        if (state == KRCSSGestureListener.EVENT_STATE_END) {
            clearActiveLongPressSpanIndex()
        }
        return map
    }

    private fun resolveLongPressSpanIndex(map: Map<String, Any>): Int {
        val spanIndex = findSpanIndex(map)
        activeLongPressSpanIndex = spanIndex
        return spanIndex
    }

    private fun findSpanIndex(map: Map<String, Any>): Int {
        val x = kuiklyRenderContext.toPxF((map[KRViewConst.X] as? Float) ?: 0f)
        val y = kuiklyRenderContext.toPxF((map[KRViewConst.Y] as? Float) ?: 0f).toInt()

        val textLayout = textDrawer?.textLayout ?: return -1
        val line = textLayout.getLineForVertical(y)
        val lineLeft = textLayout.getLineLeft(line)
        val lineRight = textLayout.getLineRight(line)
        if (x < lineLeft || x > lineRight) {
            return -1
        }
        val spanned = textLayout.text as? Spanned ?: return -1
        // getOffsetForHorizontal 返回光标。点在字形左半边时落在该字起点，与上一个 span 的结束位置重合，
        // 因此用 [off, off + 1) 取覆盖该字符的 span。点在右半边时落在下一个光标，需要回退一个字符。
        val lineStart = textLayout.getLineStart(line)
        var off = textLayout.getOffsetForHorizontal(line, x)
        if (off > lineStart && x < textLayout.getPrimaryHorizontal(off)) {
            off--
        }
        if (off < 0 || off >= spanned.length) {
            return -1
        }
        val spans = spanned.getSpans(off, off + 1, FontWeightSpan::class.java)
        return if (spans.isNotEmpty()) spans[0].index else -1
    }

    private fun initTextLayout(richTextShadow: KRRichTextShadow?) {
        val textShadow = richTextShadow ?: return
        val newTextDrawer = tryReMeasureTextLayout(textShadow, layoutParams)
        if (newTextDrawer != textDrawer) {
            textDrawer?.setCallback(null)
            if (hasSelection()) {
                parentTextSelector?.postInvalidate()
            }
            newTextDrawer?.setCallback(this)
            textDrawer = newTextDrawer
            // Store plain text so the shared accessibilityDelegate can expose it as info.text,
            // without overriding contentDescription (which carries debugName for view-tree class resolution)
            val plainText = newTextDrawer?.textLayout?.text?.toString() ?: ""
            putViewData(KRCssConst.PLAIN_TEXT_FOR_A11Y, plainText)
            if (hasDebugName()) {
                initAccessibilityDelegateIfNeeded()
            }
        }
    }

    private fun tryReMeasureTextLayout(textShadow: KRRichTextShadow, layoutParams: ViewGroup.LayoutParams?): KRRichTextViewDrawer? {
        val lp = layoutParams ?: return textShadow.textDrawer

        if (needReMeasureTextLayout(lp, textShadow)) {
            textShadow.measureLayoutExactly(SizeF(lp.width.toFloat(), lp.height.toFloat()))
        }
        return textShadow.textDrawer
    }

    /**
     * 是否需要重新计算文本布局
     * @param layoutParams HRRichTextView的布局参数
     * @param textShadow 文本测量类
     * @return 是否需要重新计算文本。只有当layoutParams.width != textLayout.width才会重新计算
     */
    private fun needReMeasureTextLayout(
        layoutParams: ViewGroup.LayoutParams,
        textShadow: KRRichTextShadow
    ): Boolean {
        val textLayout = textShadow.textDrawer?.textLayout
        if (textLayout == null || layoutParamsNotHasSize(layoutParams)) {
            return false
        }
        return layoutParams.width != textLayout.width
    }

    /**
     * In Android LayoutParams, MATCH_PARENT (-1) and WRAP_CONTENT (-2) are both <= 0.
     * A value of 0 also indicates that a fixed size has not yet been determined.
     */
    private fun layoutParamsNotHasSize(params: ViewGroup.LayoutParams): Boolean =
        params.width <= 0

    private fun clearActiveLongPressSpanIndex() {
        activeLongPressSpanIndex = -1
    }

    /**
     * Returns the length, in characters
     */
    fun length(): Int {
        return textDrawer?.textLayout?.text?.length ?: 0
    }

    /**
     * set selection by one point coordinate
     */
    internal fun setSelectionByCoordinate(
        textSelector: KRTextSelector,
        x: Float,
        y: Float,
        type: SelectionType,
        force: Boolean = false
    ): Boolean {
        val hasSelection = textDrawer?.setSelectionByCoordinate(x, y, type, force) ?: false
        parentTextSelector = if (hasSelection) textSelector else null
        return hasSelection
    }

    /**
     * set selection by two point coordinates
     */
    internal fun setSelectionByCoordinates(
        textSelector: KRTextSelector,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        force: Boolean = false
    ): Boolean {
        val hasSelection = textDrawer?.setSelectionByCoordinates(x1, y1, x2, y2, force) ?: false
        parentTextSelector = if (hasSelection) textSelector else null
        return hasSelection
    }

    internal fun setSelectAll(textSelector: KRTextSelector): Boolean {
        val hasSelection = textDrawer?.setSelectAll() ?: false
        parentTextSelector = if (hasSelection) textSelector else null
        return hasSelection
    }

    internal fun hasSelection(): Boolean = textDrawer?.hasSelection ?: false

    internal fun clearSelection() {
        textDrawer?.clearSelection()
        parentTextSelector = null
    }

    internal fun getStartSelectionEdge(): SelectionEdge = textDrawer!!.getStartSelectionEdge()

    internal fun getEndSelectionEdge(): SelectionEdge = textDrawer!!.getEndSelectionEdge()

    internal fun getSelectionRect(dest: RectF): Boolean =
        textDrawer?.getSelectionRect(dest) ?: false

    /**
     * get selection path
     *
     * @return weather has selection
     */
    internal fun getSelectionPath(dest: Path): Boolean =
        textDrawer?.getSelectionPath(dest) ?: false

    internal fun getSelectionText(): String = textDrawer?.getSelectionText() ?: ""

    internal fun getPreSelectionText(): String = textDrawer?.getPreSelectionText() ?: ""

    internal fun getPostSelectionText(): String = textDrawer?.getPostSelectionText() ?: ""

    internal fun getText(): String = textDrawer?.textLayout?.text?.toString() ?: ""

    companion object {
        const val VIEW_NAME = "KRRichTextView"
        const val GRADIENT_RICH_TEXT_VIEW = "KRGradientRichTextView"
    }
}

/**
 * 文本相关属性
 */
open class KRTextProps(private val kuiklyContext: IKuiklyRenderContext?) {

    companion object {
        const val PROP_KEY_NUMBER_OF_LINES = "numberOfLines"
        const val PROP_KEY_LINE_BREAK_MODE = "lineBreakMode"
        const val PROP_KEY_LINE_BREAK_MARGIN = "lineBreakMargin"
        const val PROP_KEY_VALUES = "values"
        const val PROP_KEY_TEXT = "text"
        const val PROP_KEY_VALUE = "value"
        const val PROP_KEY_TEXT_ALIGN = "textAlign"
        const val PROP_KEY_LINE_SPACING = "lineSpacing"
        const val PROP_KEY_LETTER_SPACING = "letterSpacing"
        const val PROP_KEY_COLOR = "color"
        const val PROP_KEY_FONT_SIZE = "fontSize"
        const val PROP_KEY_TEXT_DECORATION = "textDecoration"
        const val PROP_KEY_FONT_WEIGHT = "fontWeight"
        const val PROP_KEY_FONT_STYLE = "fontStyle"
        const val PROP_KEY_FONT_FAMILY = "fontFamily"
        const val PROP_KEY_FONT_VARIANT = "fontVariant"
        const val PROP_KEY_HEAD_INDENT = "headIndent"
        const val PROP_KEY_LINE_HEIGHT = "lineHeight"
        const val PROP_KEY_VERTICAL_ALIGN = "verticalAlign"
        const val PROP_KEY_BACKGROUND_IMAGE = KRCssConst.BACKGROUND_IMAGE
        const val PROP_KEY_TEXT_SHADOW = "textShadow"
        const val PROP_KEY_TEXT_POST_PROCESSOR = "textPostProcessor"
        const val PROP_KEY_TEXT_USE_DP_FONT_SIZE_DIM = "useDpFontSizeDim"

        const val FONT_STYLE_ITALIC = "italic"

        const val TEXT_DECORATION_UNDERLINE = "underline"
        const val TEXT_DECORATION_LINE_THROUGH = "line-through"

        const val TEXT_ALIGN_CENTER = "center"
        const val TEXT_ALIGN_RIGHT = "right"
        const val TEXT_ALIGN_JUSTIFY = "justify"

        const val DEFAULT_FONT_SIZE = 13f
        const val UNSET_LINE_HEIGHT = -1f
    }

    /**
     * 文本行数限制
     */
    var numberOfLines = 0

    /**
     * 文本换行策略
     */
    var lineBreakMode = KRCssConst.EMPTY_STRING

    /**
     * 富文本JSON描述数据
     */
    var values: JSONArray? = null

    /**
     * 简单文本
     */
    var text = KRCssConst.EMPTY_STRING

    /**
     * 行间距
     */
    var lineSpacing = 1f

    /**
     * 字体装饰。如字体下划线
     */
    var textDecoration = KRCssConst.EMPTY_STRING

    /**
     * 字体对齐。包括: 左对齐、居中对齐、右对齐、两端对齐
     */
    var textAlign = KRCssConst.EMPTY_STRING

    /**
     * 换行前空出的间距
     */
    var lineBreakMargin = 0f

    /**
     * 字号
     */
    var fontWeight = KRCssConst.EMPTY_STRING

    /**
     * 字体样式，例如斜体
     */
    var fontStyle = Typeface.NORMAL

    /**
     * 字体名字
     */
    var fontFamily = KRCssConst.EMPTY_STRING

    /**
     * 字符间距
     */
    var letterSpacing = 0f

    /**
     * 字体颜色
     */
    var color = Color.BLACK

    /**
     * 字体大小
     */
    var fontSize = DEFAULT_FONT_SIZE

    /**
     * 字体行高
     */
    var lineHeight = UNSET_LINE_HEIGHT

    /**
     * 行内垂直对齐方式
     */
    internal var verticalAlign: KRVerticalAlign? = null

    /**
     * 首行缩进
     */
    var richTextHeadIndent = 0

    var backgroundImage = ""

    /**
     * 字体阴影
     */
    var textShadow: BoxShadow? = null

    /**
     * 文本自定义后置处理器标识
     */
    var textPostProcessor = ""

    /**
     * 是否使用dp来作为字体单位
     */
    var useDpFontSizeDim = false

    /**
     * LineBreakMargin属性是否触发
     */
    var isLineBreakMargin = false

    /**
     * 设置文本属性
     */
    fun setProp(propKey: String, propValue: Any) {
        when (propKey) {
            PROP_KEY_NUMBER_OF_LINES -> numberOfLines = propValue as Int
            PROP_KEY_LINE_BREAK_MARGIN -> lineBreakMargin = kuiklyContext.toPxF(propValue.toNumberFloat())
            PROP_KEY_LINE_BREAK_MODE -> lineBreakMode = propValue as String
            PROP_KEY_VALUES -> values = JSONArray(propValue as String)
            PROP_KEY_TEXT -> text = propValue as String
            PROP_KEY_COLOR -> color = (propValue as String).toColor()
            PROP_KEY_LETTER_SPACING -> letterSpacing = propValue.toNumberFloat()
            PROP_KEY_TEXT_DECORATION -> textDecoration = propValue as String
            PROP_KEY_TEXT_ALIGN -> textAlign = propValue as String
            PROP_KEY_LINE_SPACING -> lineSpacing = kuiklyContext.toPxI(propValue.toNumberFloat()).toFloat()
            PROP_KEY_FONT_WEIGHT -> fontWeight = propValue as String
            PROP_KEY_FONT_STYLE -> {
                fontStyle = if (propValue as String == FONT_STYLE_ITALIC) {
                    Typeface.ITALIC
                } else {
                    Typeface.NORMAL
                }
            }
            PROP_KEY_FONT_FAMILY -> fontFamily = propValue as String
            PROP_KEY_FONT_SIZE -> fontSize = propValue.toNumberFloat()
            PROP_KEY_LINE_HEIGHT -> lineHeight = kuiklyContext.toPxF(propValue.toNumberFloat())
            PROP_KEY_VERTICAL_ALIGN -> verticalAlign = KRVerticalAlign.from(propValue as? String)
            PROP_KEY_BACKGROUND_IMAGE -> backgroundImage = propValue as String
            PROP_KEY_HEAD_INDENT -> richTextHeadIndent = kuiklyContext.toPxI(propValue.toNumberFloat())
            PROP_KEY_TEXT_SHADOW -> {
                if (propValue is String) {
                    textShadow = BoxShadow(propValue, kuiklyContext)
                }
            }
            PROP_KEY_TEXT_POST_PROCESSOR -> textPostProcessor = propValue as String
            PROP_KEY_TEXT_USE_DP_FONT_SIZE_DIM -> useDpFontSizeDim = (propValue as Int) == 1
        }
    }

    /**
     * 是否为富文本
     */
    fun isRichText(): Boolean {
        return (values?.length() ?: 0) > 0
    }

}

/**
 * 富文本shadow对象，用于在子线程提前测量文本
 */
class KRRichTextShadow : IKuiklyRenderShadowExport, IKuiklyRenderContextWrapper {

    /**
     * 文本属性
     */
    private var textProps = KRTextProps(null)

    /**
     * 文本绘制器，封装了文本的 Layout（StaticLayout，两端对齐为 JustifiedLayout）
     */
    internal var textDrawer: KRRichTextViewDrawer? = null

    /**
     * 是否是富文本形式
     */
    var isRichTextMode = false

    private val textPaint by lazy {
        // kuiklyRenderContext是在KRRichTextShadow创建后才赋值的，因此这里需要 lazy，保证获取textPaint
        // 时，kuiklyRenderContext已经初始化
        TextPaint().apply {
            isAntiAlias = true
            isDither = true
            color = Color.BLACK
            textSize = kuiklyRenderContext.spToPxI(textProps.fontSize).toFloat()
        }
    }

    /**
     * 用于记录富文本中 DSL Span 对应的文本区间
     */
    private var spanTextRanges: MutableList<SpanTextRange> = mutableListOf()

    /**
     * 上下文对象[IKuiklyRenderContext]
     */
    override var kuiklyRenderContext: IKuiklyRenderContext? = null

    /**
     *
     * <p>这里为啥不用使用map<key, handler>来处理?
     *
     * <p>1.属性不会太多, 使用when语句的可读性比map<key，handler>的方式好
     *
     * <p>2.一般只有维护者一人编写
     *
     * <p>3.降低内存开销
     *
     * <p>这里的value类型是与kuiklyCore侧约定好的，因此没判断就使用强转
     *
     * @param propKey 属性key
     * @param propValue 属性值
     * @return 是否处理
     */
    override fun setProp(propKey: String, propValue: Any) {
        textProps.setProp(propKey, propValue)
    }

    override fun call(methodName: String, params: String): Any? {
        when(methodName) {
            METHOD_GET_PLACEHOLDER_SPAN_RECT -> {
                val index = params.toInt()
                val spanRect = getPlaceholderSpanRect(index)
                return "${spanRect.left} ${spanRect.top} ${spanRect.width()} ${spanRect.height()}"
            }
            METHOD_IS_LINE_BREAK_MARGIN -> {
                return if (textProps.isLineBreakMargin) "1" else "0"
            }
        }
        return null
    }

    /**
     * 根据 index 获取 PlaceholderSpan 的绘制区域
     */
    private fun getPlaceholderSpanRect(index: Int) : Rect {
        var rect = Rect(0, 0, 0, 0)
        textDrawer?.textLayout?.let { layout ->
            var phSpanTextRange: SpanTextRange? = spanTextRanges.find { it.index == index }

            if (phSpanTextRange != null) {

                // layout可能会因为行高等因素导致文本截断
                // 检查PlaceholderSpan的索引是否在文本布局范围内
                val maxIndex = layout.getLineEnd(layout.lineCount - 1)
                // 需要考虑以...结尾等截断的情况，避免PlaceholderSpan和截断字符串重叠显示
                val ellipsisCount = layout.getEllipsisCount(layout.lineCount - 1)
                if (phSpanTextRange.start >= (maxIndex - ellipsisCount)) {
                    return rect
                }

                val text = layout.text
                if (text is Spanned) {
                    val textStartIndex = phSpanTextRange.start
                    val textEndIndex = phSpanTextRange.end
                    val phSpans = text.getSpans<KRPlaceholderSpan>(textStartIndex, textEndIndex,  KRPlaceholderSpan::class.java)
                    if (phSpans.size == 1) {
                        val phWidth = phSpans[0].width()
                        val phHeight = phSpans[0].height()
                        // 水平方向坐标
                        val x = layout.getPrimaryHorizontal(textStartIndex)
                        // 垂直方向坐标
                        val lineNum = layout.getLineForOffset(textStartIndex)
                        val top = layout.getLineTop(lineNum)
                        val bottom = layout.getLineBottom(lineNum)
                        // 获取行间距
                        val fm = FontMetricsInt()
                        layout.paint.getFontMetricsInt(fm)
                        var lineSpace = 0
                        if (lineNum < layout.lineCount - 1){//默认最后一行没有行间距，无需减去行间距。注意：后续如果text支持了多倍行距或setAddLastLineLineSpacing，这里需要适配
                            lineSpace = layout.spacingAdd.toInt()
                        }
                        // 行垂直中点
                        val lineMid = top + (bottom - lineSpace - top) / 2
                        // placeholder 矩形
                        rect.left = kuiklyRenderContext.toDpI(x)
                        rect.right = kuiklyRenderContext.toDpI(x + phWidth)
                        rect.top = kuiklyRenderContext.toDpI((lineMid - phHeight / 2).toFloat())
                        rect.bottom = kuiklyRenderContext.toDpI((lineMid + phHeight / 2).toFloat())

                    }
                }
            }
        }
        return rect
    }

    override fun calculateRenderViewSize(constraintSize: SizeF): SizeF {
        val layout = buildLayout(constraintSize, TextMeasureMode.AT_MOST)
        textDrawer = layout?.let { KRRichTextViewDrawer(it) }
        return if (layout == null) {
            SizeF(0f, 0f)
        } else {
            SizeF(layout.width.toFloat(), layout.height.toFloat())
        }
    }

    /**
     * 使用[TextMeasureMode.EXACTLY]测量文本, 文本宽度为[constraintSize.width]
     * @param constraintSize 指定的文本大小
     */
    fun measureLayoutExactly(constraintSize: SizeF) {
        textDrawer = buildLayout(constraintSize, TextMeasureMode.EXACTLY)?.let { KRRichTextViewDrawer(it) }
    }

    private fun buildLayout(constraintSize: SizeF, measureMode: TextMeasureMode): Layout? {
        val text = when {
            textProps.isRichText() -> {
                isRichTextMode = true
                buildRichText()
            }
            textProps.text.isNotEmpty() -> {
                isRichTextMode = false
                buildSimpleText()
            }
            else -> {
                null
            }
        }
        text?.also {
            return createLayout(it, constraintSize, measureMode)
        }
        return null
    }

    private fun buildSimpleText(): SpannableStringBuilder {
        when (textProps.textDecoration) {
            KRTextProps.TEXT_DECORATION_UNDERLINE -> textPaint.isUnderlineText = true
            KRTextProps.TEXT_DECORATION_LINE_THROUGH -> textPaint.isStrikeThruText = true
        }
        val fontSize = if (textProps.useDpFontSizeDim) {
            kuiklyRenderContext.toPxI(textProps.fontSize).toFloat()
        } else {
            kuiklyRenderContext.spToPxI(textProps.fontSize).toFloat()
        }
        if (textProps.fontWeight.isNotEmpty()) {
            val strokeWidth = FontWeightSpan.getFontWeight(textProps.fontWeight) * fontSize
            textPaint.style = if (strokeWidth > 0) Paint.Style.FILL_AND_STROKE else Paint.Style.FILL
            textPaint.strokeWidth = strokeWidth
        }
        textPaint.typeface = kuiklyRenderContext?.getTypeFaceLoader()?.getTypeface(textProps.fontFamily,
            textProps.fontStyle == Typeface.ITALIC)
        textPaint.textSize = fontSize
        textPaint.color = textProps.color
        textPaint.letterSpacing = kuiklyRenderContext.toPxF(textProps.letterSpacing) / max(textPaint.textSize, 1f)
        val simpleText = SpannableStringBuilder(textProps.text)
        if (textProps.lineHeight != KRTextProps.UNSET_LINE_HEIGHT) {
            simpleText.setSpan(
                HRLineHeightSpan(textProps.lineHeight.toInt(), textProps.verticalAlign),
                0,
                simpleText.length,
                Spannable.SPAN_INCLUSIVE_EXCLUSIVE
            )
        }
        if (textProps.backgroundImage.isNotEmpty()) {
            simpleText.setSpan(
                createLinearGradientForegroundSpan(textProps.backgroundImage),
                0,
                simpleText.length,
                Spannable.SPAN_INCLUSIVE_EXCLUSIVE
            )
        }
        if (textProps.richTextHeadIndent != 0) {
            simpleText.setSpan(
                LeadingMarginSpan.Standard(textProps.richTextHeadIndent, 0),
                0,
                simpleText.length,
                Spannable.SPAN_INCLUSIVE_EXCLUSIVE
            )
        }

        textProps.textShadow?.let {
            if (!it.isEmpty()) {
                simpleText.setSpan(
                    TextShadowSpan(
                        it.shadowOffsetX,
                        it.shadowOffsetY,
                        it.shadowRadius,
                        it.shadowColor
                    ),
                    0, simpleText.length, Spannable.SPAN_INCLUSIVE_EXCLUSIVE
                )
            }
        }
        return simpleText
    }

    private fun buildRichText(): SpannableStringBuilder? {
        updateTextPaintTextSize()

        val newSpanTextRanges = mutableListOf<SpanTextRange>()
        val richTextBuilder = KRRichTextBuilder(kuiklyRenderContext)
        val result = richTextBuilder.build(textProps, newSpanTextRanges) {
            val layout = textDrawer?.textLayout
            if (layout == null) {
                SizeF(0f, 0f)
            } else {
                SizeF(layout.width.toFloat(), layout.height.toFloat())
            }
        }
        spanTextRanges = newSpanTextRanges
        return result
    }

    private fun updateTextPaintTextSize() {
        textPaint.textSize = if (textProps.useDpFontSizeDim) {
            kuiklyRenderContext.toPxI(textProps.fontSize).toFloat()
        } else {
            kuiklyRenderContext.spToPxI(textProps.fontSize).toFloat()
        }
    }

    private fun getTextAlign(): Layout.Alignment {
        return when (textProps.textAlign) {
            KRTextProps.TEXT_ALIGN_CENTER -> Layout.Alignment.ALIGN_CENTER
            KRTextProps.TEXT_ALIGN_RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_NORMAL
        }
    }

    private fun createLayout(
        text: SpannableStringBuilder,
        constraintSize: SizeF,
        measureMode: TextMeasureMode
    ): Layout {
        val textSource = postProcessText(text)
        val desiredWidth = getDesiredWith(textSource, constraintSize, measureMode)
        val layout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            // JustifiedLayout 只支持从左到右，含双向文本时按左对齐排版
            if (textProps.textAlign == KRTextProps.TEXT_ALIGN_JUSTIFY &&
                !Bidi.requiresBidi(textSource.toString().toCharArray(), 0, textSource.length)
            ) {
                return createJustifiedLayout(textSource, desiredWidth)
            }
            if (!shouldAvoidSetIndents()) {
                createLineLimitedStaticLayout(textSource, desiredWidth)
            } else {
                createLegacyStaticLayout(textSource, desiredWidth)
            }
        } else {
            createLegacyStaticLayout(textSource, desiredWidth)
        }
        if (isRichTextMode) {
            applyPerLineVerticalAlign(layout, textSource)
        }
        return layout
    }

    private fun postProcessText(text: SpannableStringBuilder): CharSequence {
        if (textProps.textPostProcessor.isEmpty()) {
            return text
        }
        val adapter = KuiklyRenderAdapterManager.krTextPostProcessorAdapter ?: return text
        return adapter.onTextPostProcess(
            kuiklyRenderContext,
            TextPostProcessorInput(textProps.textPostProcessor, text, textProps)
        )?.text ?: text
    }

    /** API 24/25 上 [StaticLayout.Builder.setIndents] 结果不正确，且当前设置了 lineBreakMargin。 */
    private fun shouldAvoidSetIndents(): Boolean {
        if (textProps.lineBreakMargin == 0f) {
            return false
        }
        val sdk = Build.VERSION.SDK_INT
        return sdk == Build.VERSION_CODES.N || sdk == Build.VERSION_CODES.N_MR1
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun createJustifiedLayout(textSource: CharSequence, desiredWidth: Int): Layout {
        val staticLayout = if (shouldAvoidSetIndents()) {
            val probe = createStaticLayout(textSource, desiredWidth, Int.MAX_VALUE, null, null)
            if (textProps.numberOfLines == 0 || probe.lineCount <= textProps.numberOfLines) {
                probe
            } else {
                textProps.isLineBreakMargin = true
                val truncated = ellipsizeToLineLimit(textSource, probe, desiredWidth, textProps.lineBreakMargin)
                createStaticLayout(truncated, desiredWidth, Int.MAX_VALUE, null, null)
            }
        } else {
            // 末行缩进只作用于被截断的最后一行，该行不拉伸，JustifiedLayout 无需知道缩进
            createLineLimitedStaticLayout(textSource, desiredWidth)
        }
        if (isRichTextMode) {
            applyPerLineVerticalAlign(staticLayout, textSource)
        }
        return JustifiedLayout(staticLayout)
    }

    /**
     * 未限制行数或没有 lineBreakMargin 时直接排版。
     * 两者都有且超出行数时，才再排一次并带上末行缩进；未超出则返回第一次的结果。
     */
    @RequiresApi(Build.VERSION_CODES.M)
    private fun createLineLimitedStaticLayout(
        textSource: CharSequence,
        desiredWidth: Int
    ): StaticLayout {
        if (textProps.lineBreakMargin == 0f || textProps.numberOfLines == 0) {
            val limitLines = textProps.numberOfLines > 0
            return createStaticLayout(
                textSource,
                desiredWidth,
                if (limitLines) textProps.numberOfLines else Int.MAX_VALUE,
                if (limitLines) TextUtils.TruncateAt.END else null,
                null
            )
        }
        val probe = createStaticLayout(textSource, desiredWidth, Int.MAX_VALUE, null, null)
        if (probe.lineCount <= textProps.numberOfLines) {
            return probe
        }
        textProps.isLineBreakMargin = true
        val rightIndents = IntArray(textProps.numberOfLines)
        if (rightIndents.isNotEmpty()) {
            rightIndents[rightIndents.lastIndex] = textProps.lineBreakMargin.toInt()
        }
        return createStaticLayout(
            textSource,
            desiredWidth,
            textProps.numberOfLines,
            TextUtils.TruncateAt.END,
            rightIndents
        )
    }

    private fun createLegacyStaticLayout(textSource: CharSequence, desiredWidth: Int): Layout {
        val layout = buildLegacyStaticLayout(textSource, desiredWidth)
        if (textProps.numberOfLines == 0 || layout.lineCount <= textProps.numberOfLines) {
            return layout
        }
        val extraMargin = if (textProps.lineBreakMargin != 0f) {
            textProps.isLineBreakMargin = true
            textProps.lineBreakMargin
        } else {
            0f
        }
        val truncated = ellipsizeToLineLimit(textSource, layout, desiredWidth, extraMargin)
        return buildLegacyStaticLayout(truncated, desiredWidth)
    }

    private fun ellipsizeToLineLimit(
        textSource: CharSequence,
        layout: Layout,
        desiredWidth: Int,
        extraMargin: Float
    ): CharSequence {
        val end = layout.getLineEnd(layout.lineCount - 1)
        return TextUtils.ellipsize(
            textSource.subSequence(0, end),
            textPaint,
            desiredWidth * textProps.numberOfLines - extraMargin,
            TextUtils.TruncateAt.END
        )
    }

    private fun buildLegacyStaticLayout(text: CharSequence, desiredWidth: Int): StaticLayout {
        return StaticLayout(
            text,
            0,
            text.length,
            textPaint,
            desiredWidth,
            getTextAlign(),
            1.0f,
            textProps.lineSpacing,
            false
        )
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun createStaticLayout(
        textSource: CharSequence,
        desiredWidth: Int,
        maxLines: Int,
        ellipsize: TextUtils.TruncateAt?,
        rightIndents: IntArray?
    ): StaticLayout {
        val builder = StaticLayout.Builder.obtain(
            textSource,
            0,
            textSource.length,
            textPaint,
            desiredWidth
        )
            .setAlignment(getTextAlign())
            .setTextDirection(TextDirectionHeuristics.LTR)
            .setLineSpacing(textProps.lineSpacing, 1.0f)
            .setIncludePad(false)
        if (maxLines != Int.MAX_VALUE) {
            builder.setMaxLines(maxLines)
        }
        if (ellipsize != null) {
            builder.setEllipsize(ellipsize)
        }
        if (rightIndents != null) {
            builder.setIndents(null, rightIndents)
        }
        return builder.build()
    }

    private fun getDesiredWith(
        text: CharSequence,
        constraintSize: SizeF,
        measureMode: TextMeasureMode
    ): Int {
        return when (measureMode) {
            TextMeasureMode.EXACTLY -> constraintSize.width.toInt() // 准确模式, 返回父亲给的宽度
            TextMeasureMode.AT_MOST -> getTextWidthAtMost(text, constraintSize) // 适应文本模式, 返回文本宽度
        }
    }

    private fun getTextWidthAtMost(text: CharSequence, constraintSize: SizeF): Int {
        val w = Layout.getDesiredWidth(text, textPaint)
        return if (w < constraintSize.width || constraintSize.width == 0f) {
            (w + KRExtConst.ROUND_SCALE_VALUE).roundToInt()
        } else {
            constraintSize.width.toInt()
        }
    }

    private fun createLinearGradientForegroundSpan(backgroundImage: String): LinearGradientForegroundSpan {
        return LinearGradientForegroundSpan(backgroundImage) {
            val layout = textDrawer?.textLayout
            if (layout == null) {
                SizeF(0f, 0f)
            } else {
                SizeF(layout.width.toFloat(), layout.height.toFloat())
            }
        }
    }

    /**
     * 排版完成后按真实行（覆盖硬换行与软折行）计算每行参考字体度量，
     * 并仅通过只影响绘制的 [LineVerticalAlignSpan] 施加 baselineShift，避免跨行互相拉偏或破坏断行。
     */
    private fun applyPerLineVerticalAlign(layout: Layout, textSource: CharSequence) {
        val align = textProps.verticalAlign
        if (align == null || align == KRVerticalAlign.BASELINE) {
            return
        }
        val spanned = (layout.text as? Spanned) ?: (textSource as? Spanned) ?: return
        val target = (layout.text as? Spannable) ?: (textSource as? Spannable) ?: return
        if (target.length < layout.text.length) {
            return
        }
        // 防御 textPostProcessor 复用 Spannable 导致二次调用时 baselineShift 翻倍叠加
        target.getSpans(0, target.length, LineVerticalAlignSpan::class.java).forEach {
            target.removeSpan(it)
        }
        val workPaint = TextPaint()
        val runs = mutableListOf<IntArray>()
        for (line in 0 until layout.lineCount) {
            val lineStart = layout.getLineStart(line)
            var lineEnd = layout.getLineEnd(line)
            while (lineEnd > lineStart && (spanned[lineEnd - 1] == '\n' || spanned[lineEnd - 1] == '\r')) {
                lineEnd--
            }
            if (lineEnd <= lineStart) {
                continue
            }
            runs.clear()
            var pos = lineStart
            var refAscent = 0
            var refDescent = 0
            var refHeight = -1
            while (pos < lineEnd) {
                val next = spanned.nextSpanTransition(pos, lineEnd, MetricAffectingSpan::class.java)
                val spanList = spanned.getSpans(pos, next, MetricAffectingSpan::class.java)
                if (spanList.none { it is ReplacementSpan }) {
                    workPaint.set(textPaint)
                    // 避免复用 Shadow 的 textPaint 残留 simpleText 的描边/粗体/装饰状态
                    workPaint.style = Paint.Style.FILL
                    workPaint.strokeWidth = 0f
                    workPaint.isFakeBoldText = false
                    workPaint.isUnderlineText = false
                    workPaint.isStrikeThruText = false
                    spanList.forEach { it.updateMeasureState(workPaint) }
                    val fm = workPaint.fontMetricsInt
                    val runHeight = -fm.ascent + fm.descent
                    runs.add(intArrayOf(pos, next, fm.ascent, fm.descent))
                    if (runHeight > refHeight || (runHeight == refHeight && fm.ascent < refAscent)) {
                        refHeight = runHeight
                        refAscent = fm.ascent
                        refDescent = fm.descent
                    }
                }
                pos = next
            }
            if (runs.size <= 1) {
                continue
            }
            for ((start, end, ascent, descent) in runs) {
                val shift = when (align) {
                    KRVerticalAlign.TOP -> refAscent - ascent
                    KRVerticalAlign.BOTTOM -> refDescent - descent
                    KRVerticalAlign.CENTER -> (((refAscent + refDescent) - (ascent + descent)) / 2f).roundToInt()
                    KRVerticalAlign.BASELINE -> 0
                }
                if (shift != 0 && end <= target.length) {
                    target.setSpan(
                        LineVerticalAlignSpan(shift),
                        start,
                        end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }
        }
    }

    /**
     * 文本测量模式
     */
    private enum class TextMeasureMode {
        EXACTLY, // 准确测量模式
        AT_MOST, // 适应文本的真正宽度
    }

    companion object {
        private const val METHOD_GET_PLACEHOLDER_SPAN_RECT = "spanRect"
        private const val METHOD_IS_LINE_BREAK_MARGIN = "isLineBreakMargin"
    }
}

enum class SelectionType {
    CHARACTER,
    WORD,
    PARAGRAPH,
    SENTENCE,
    SPAN
}

data class SelectionEdge(
    val x: Float,
    val top: Float,
    val bottom: Float
)