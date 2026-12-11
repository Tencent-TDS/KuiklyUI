package com.tencent.kuikly.demo.pages.debug

import com.tencent.kuikly.core.annotations.Page
import com.tencent.kuikly.core.base.Color
import com.tencent.kuikly.core.base.ViewBuilder
import com.tencent.kuikly.core.base.ViewContainer
import com.tencent.kuikly.core.directives.vif
import com.tencent.kuikly.core.log.KLog
import com.tencent.kuikly.core.pager.Pager
import com.tencent.kuikly.core.reactive.handler.observable
import com.tencent.kuikly.core.views.RichText
import com.tencent.kuikly.core.views.Scroller
import com.tencent.kuikly.core.views.Span
import com.tencent.kuikly.core.views.Text
import com.tencent.kuikly.core.views.TextAttr
import com.tencent.kuikly.core.views.View

/**
 * 6.0.0 Text relayout 崩溃复现与全场景矩阵回归页：
 * 0. 原始 6.0.0 崩溃复现（固定宽 117.34615f / 117f，LEFT 免 relayout）
 * 1. 无固定宽度 + 左 / 居中 / 右 / 两端对齐（单行）
 * 2. 无固定宽度 + 左 / 居中 / 右 / 两端对齐（多行）
 * 3. 有固定宽度 + 左 / 居中 / 右 / 两端对齐（单行）
 * 4. 有固定宽度 + 左 / 居中 / 右 / 两端对齐（多行）
 * 5. 宽度变化（动态宽切换 + stretch + flex + 单行截断）
 */
@Page("MinimalTextCrashPage")
class MinimalTextCrashPage : Pager() {
    private var variant by observable(0)
    private var dynamicWidth by observable(260f)
    private var dynamicAlign by observable(0) // 0=LEFT, 1=CENTER, 2=RIGHT, 3=JUSTIFY

    override fun body(): ViewBuilder {
        val page = this
        return {
            attr {
                backgroundColor(Color.WHITE)
                paddingTop(page.pageData.statusBarHeight + 12f)
            }
            Scroller {
                attr {
                    flex(1f)
                    paddingLeft(16f)
                    paddingRight(16f)
                    paddingBottom(36f)
                }

                sectionHeader("0. 原始 6.0.0 崩溃复现（LEFT + 固定宽）")
                for (choice in 1..4) {
                    View {
                        attr {
                            height(42f)
                            marginBottom(6f)
                            backgroundColor(Color(0xFFDCE8F8))
                            allCenter()
                        }
                        Text {
                            attr {
                                text(
                                    when (choice) {
                                        1 -> "复现：117.34615 / 行高16"
                                        2 -> "对照：整数宽度117 / 行高16"
                                        3 -> "对照：117.34615 / 默认行高"
                                        else -> "删减：宽117 / 仅字号12"
                                    }
                                )
                                fontSize(13f)
                                color(Color.BLACK)
                            }
                        }
                        event {
                            click {
                                KLog.i("FPS_DEMO", "minimal_text clicked variant=$choice")
                                page.variant = choice
                            }
                        }
                    }
                }
                for (choice in 1..4) {
                    vif({ page.variant == choice }) {
                        Text {
                            attr {
                                text("多层网布 + 热熔补强，柔软透气")
                                width(if (choice == 2 || choice == 4) 117f else 117.34615f)
                                if (choice != 4) useDpFontSizeDim(true)
                                fontSize(12f)
                                if (choice <= 2) lineHeight(16f)
                                backgroundColor(Color(0xFFFFF3E0))
                                color(Color.BLACK)
                            }
                        }
                    }
                }

                sectionHeader("1. 无固定宽度 + 左/中/右/双端（单行）")
                alignMatrix(fixedWidth = null, multiLine = false)

                sectionHeader("2. 无固定宽度 + 左/中/右/双端（多行）")
                alignMatrix(fixedWidth = null, multiLine = true)

                sectionHeader("3. 有固定宽度(260) + 左/中/右/双端（单行）")
                alignMatrix(fixedWidth = 260f, multiLine = false)

                sectionHeader("4. 有固定宽度(260) + 左/中/右/双端（多行）")
                alignMatrix(fixedWidth = 260f, multiLine = true)

                sectionHeader("5. 宽度变化（动态切换 + stretch/flex + 截断）")
                View {
                    attr {
                        flexDirectionRow()
                        marginBottom(8f)
                    }
                    reactiveBtn(
                        label = {
                            val nextW = nextWidth(page.dynamicWidth)
                            "宽:${formatW(page.dynamicWidth)} -> 点切${formatW(nextW)}"
                        }
                    ) {
                        page.dynamicWidth = nextWidth(page.dynamicWidth)
                    }
                    reactiveBtn(
                        label = {
                            val nextA = (page.dynamicAlign + 1) % 4
                            "${alignName(page.dynamicAlign)} -> 点切${alignName(nextA)}"
                        }
                    ) {
                        page.dynamicAlign = (page.dynamicAlign + 1) % 4
                    }
                }
                Text {
                    attr {
                        width(page.dynamicWidth)
                        backgroundColor(Color(0xFFE3F2FD))
                        marginBottom(8f)
                        fontSize(14f)
                        applyAlign(page.dynamicAlign)
                        text("多层网布 + 热熔补强，动态宽度与对齐切换验证文本")
                    }
                }

                View {
                    attr {
                        backgroundColor(Color(0xFFF5F5F5))
                        padding(6f)
                        marginBottom(8f)
                        flexDirectionColumn()
                    }
                    Text {
                        attr {
                            alignSelfStretch()
                            backgroundColor(Color(0xFFFFB74D))
                            marginBottom(6f)
                            fontSize(14f)
                            textAlignCenter()
                            text("Text alignSelfStretch 居中")
                        }
                    }
                    RichText {
                        attr {
                            alignSelfStretch()
                            backgroundColor(Color(0xFF81C784))
                            fontSize(14f)
                            textAlignRight()
                        }
                        Span { text("RichText ") }
                        Span {
                            color(Color(0xFF1565C0))
                            text("Stretch 右对齐")
                        }
                    }
                }

                View {
                    attr {
                        backgroundColor(Color(0xFFF5F5F5))
                        padding(6f)
                        marginBottom(8f)
                        flexDirectionRow()
                    }
                    Text {
                        attr {
                            width(52f)
                            backgroundColor(Color(0xFFE0E0E0))
                            fontSize(13f)
                            text("左固定")
                        }
                    }
                    Text {
                        attr {
                            flex(1f)
                            backgroundColor(Color(0xFFFFB74D))
                            fontSize(14f)
                            textAlignCenter()
                            text("flex1 居中")
                        }
                    }
                    Text {
                        attr {
                            flex(1f)
                            backgroundColor(Color(0xFF81C784))
                            fontSize(14f)
                            textAlignRight()
                            text("flex1 右对齐")
                        }
                    }
                }

                Text {
                    attr {
                        width(150f)
                        lines(1)
                        textOverFlowTail()
                        backgroundColor(Color(0xFFFFE0B2))
                        marginBottom(6f)
                        fontSize(14f)
                        textAlignCenter()
                        text("居中超长文本需要末尾省略号截断")
                    }
                }
                Text {
                    attr {
                        width(150f)
                        lines(1)
                        textOverFlowTail()
                        backgroundColor(Color(0xFFC8E6C9))
                        fontSize(14f)
                        textAlignRight()
                        text("右对齐超长文本省略号截断")
                    }
                }
            }
        }
    }
}

private fun ViewContainer<*, *>.alignMatrix(fixedWidth: Float?, multiLine: Boolean) {
    val sample = if (multiLine) {
        "软换行多行文本：第一行放满自动换行后，第二行应严格按对齐方式落在背景框内"
    } else {
        "单行短文本对齐测试"
    }
    val items = listOf(
        Triple(0, "LEFT", Color(0xFFF0F0F0)),
        Triple(1, "CENTER", Color(0xFFFFF3E0)),
        Triple(2, "RIGHT", Color(0xFFE8F5E9)),
        Triple(3, "JUSTIFY", Color(0xFFE8EAF6))
    )
    for ((align, name, bg) in items) {
        Text {
            attr {
                if (fixedWidth != null) width(fixedWidth)
                backgroundColor(bg)
                marginBottom(6f)
                fontSize(14f)
                applyAlign(align)
                text("[$name] $sample")
            }
        }
    }
}

private fun nextWidth(current: Float): Float = when (current) {
    260f -> 117.34615f
    117.34615f -> 80f
    else -> 260f
}

private fun formatW(w: Float): String = if (w == 117.34615f) "117.3" else "${w.toInt()}"

private fun alignName(align: Int): String = when (align) {
    0 -> "LEFT"
    1 -> "CENTER"
    2 -> "RIGHT"
    else -> "JUSTIFY"
}

private fun TextAttr.applyAlign(align: Int) {
    when (align) {
        0 -> textAlignLeft()
        1 -> textAlignCenter()
        2 -> textAlignRight()
        else -> textAlignJustify()
    }
}

private fun ViewContainer<*, *>.sectionHeader(title: String) {
    Text {
        attr {
            marginTop(14f)
            marginBottom(6f)
            fontSize(13f)
            fontWeightBold()
            color(Color(0xFF333333))
            text(title)
        }
    }
}

private fun ViewContainer<*, *>.reactiveBtn(label: () -> String, onClick: () -> Unit) {
    View {
        attr {
            flex(1f)
            height(38f)
            marginRight(6f)
            backgroundColor(Color(0xFF1976D2))
            borderRadius(4f)
            allCenter()
        }
        Text {
            attr {
                fontSize(12f)
                color(Color.WHITE)
                text(label())
            }
        }
        event { click { onClick() } }
    }
}
