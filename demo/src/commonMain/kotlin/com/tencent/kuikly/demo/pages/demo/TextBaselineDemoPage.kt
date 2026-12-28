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

package com.tencent.kuikly.demo.pages.demo

import com.tencent.kuikly.core.annotations.Page
import com.tencent.kuikly.core.base.Color
import com.tencent.kuikly.core.base.ViewBuilder
import com.tencent.kuikly.core.base.ViewContainer
import com.tencent.kuikly.core.directives.velse
import com.tencent.kuikly.core.directives.vif
import com.tencent.kuikly.core.reactive.handler.observable
import com.tencent.kuikly.core.views.ImageSpan
import com.tencent.kuikly.core.views.RichText
import com.tencent.kuikly.core.views.Scroller
import com.tencent.kuikly.core.views.Span
import com.tencent.kuikly.core.views.Text
import com.tencent.kuikly.core.views.TextConst
import com.tencent.kuikly.core.views.VerticalAlign
import com.tencent.kuikly.core.views.View
import com.tencent.kuikly.demo.pages.base.BasePager
import com.tencent.kuikly.demo.pages.demo.base.NavBar

/**
 * verticalAlign 三端对照页。路由输入 TextBaselineDemo。
 *
 * 仅 Text / RichText 根属性生效，Span 上的 verticalAlign 会被忽略。
 * 1. 交互：根对齐 + lineHeight（含 ImageSpan，始终行盒居中）
 * 2. 单个 Text 对照（默认 + 四种对齐）
 * 3. 未设根属性：Android/iOS 原排版 vs 鸿蒙默认 CENTER
 * 4. ImageSpan 默认居中 vs verticalAlignOffset
 * 5. 多行不同字号（验证按行计算参考字体，不跨行拉偏）
 */
@Page("TextBaselineDemo")
internal class TextBaselineDemoPage : BasePager() {

    private var rootMode by observable(3) // 0=默认, 1=BASELINE, 2=TOP, 3=CENTER, 4=BOTTOM
    private var enableLineHeight by observable(false)

    private fun modeToAlign(mode: Int): VerticalAlign? = when (mode) {
        1 -> VerticalAlign.BASELINE
        2 -> VerticalAlign.TOP
        3 -> VerticalAlign.CENTER
        4 -> VerticalAlign.BOTTOM
        else -> null
    }

    private fun modeLabel(mode: Int): String = when (mode) {
        1 -> "BASELINE"
        2 -> "TOP"
        3 -> "CENTER"
        4 -> "BOTTOM"
        else -> "默认"
    }

    override fun body(): ViewBuilder {
        val ctx = this
        return {
            NavBar {
                attr {
                    title = "verticalAlign 对照"
                }
            }

            Scroller {
                attr {
                    flex(1f)
                    backgroundColor(Color(0xFFF5F6F8))
                    padding(top = 10f, left = 14f, bottom = 32f, right = 14f)
                }

                // ==================== 1. 交互对照 ====================
                sectionTitle("1. 交互：RichText 根对齐 + lineHeight")
                demoCard {
                    Text {
                        attr {
                            text(
                                "根=${ctx.modeLabel(ctx.rootMode)} · " +
                                    "lineHeight=${if (ctx.enableLineHeight) "64" else "关"}"
                            )
                            fontSize(12f)
                            fontWeight500()
                            color(0xFF1D1D1D)
                            marginBottom(4f)
                        }
                    }
                    Text {
                        attr {
                            text("Span 不支持单独 verticalAlign，整段跟根属性走。看字形不要看底色。")
                            fontSize(11f)
                            color(0x991D1D1D)
                            marginBottom(8f)
                        }
                    }

                    val buildPreview: ViewContainer<*, *>.(Boolean) -> Unit = { withLineHeight ->
                        View {
                            attr {
                                backgroundColor(Color(0xFFEEF5FF))
                                borderRadius(8f)
                                padding(left = 10f, right = 10f)
                                height(if (withLineHeight) DEMO_LINE_HEIGHT else 40f)
                                justifyContentCenter()
                                marginBottom(10f)
                            }
                            RichText {
                                attr {
                                    val rAlign = ctx.modeToAlign(ctx.rootMode)
                                    if (rAlign != null) {
                                        verticalAlign(rAlign)
                                    } else {
                                        TextConst.VERTICAL_ALIGN with ""
                                    }
                                    if (withLineHeight) {
                                        lineHeight(DEMO_LINE_HEIGHT)
                                    }
                                }
                                Span {
                                    text("继承")
                                    fontSize(12f)
                                    color(0xFF1B5E20)
                                    backgroundColor(0xFFE8F5E9)
                                }
                                ImageSpan {
                                    size(16f, 16f)
                                    src(DEMO_IMAGE_SPAN_SRC)
                                    borderRadius(3f)
                                }
                                Span {
                                    text(" 32pt Ag ")
                                    fontSize(32f)
                                    fontWeight700()
                                    color(0xFF1D1D1D)
                                }
                                Span {
                                    text("12pt")
                                    fontSize(12f)
                                    fontWeight700()
                                    color(0xFFBF360C)
                                    backgroundColor(0xFFFFE0CC)
                                }
                                ImageSpan {
                                    size(32f, 32f)
                                    src(DEMO_IMAGE_SPAN_SRC)
                                    borderRadius(4f)
                                }
                                Span {
                                    text(" 尾")
                                    fontSize(13f)
                                    color(0xFF0052CC)
                                    backgroundColor(0xFFDCEBFF)
                                }
                            }
                        }
                    }
                    vif({ ctx.enableLineHeight }) {
                        buildPreview(true)
                    }
                    velse {
                        buildPreview(false)
                    }

                    caseLabel("根 verticalAlign：")
                    View {
                        attr {
                            flexDirectionRow()
                            flexWrapWrap()
                            marginBottom(6f)
                        }
                        chip("默认", { ctx.rootMode == 0 }) { ctx.rootMode = 0 }
                        chip("BASELINE", { ctx.rootMode == 1 }) { ctx.rootMode = 1 }
                        chip("TOP", { ctx.rootMode == 2 }) { ctx.rootMode = 2 }
                        chip("CENTER", { ctx.rootMode == 3 }) { ctx.rootMode = 3 }
                        chip("BOTTOM", { ctx.rootMode == 4 }) { ctx.rootMode = 4 }
                    }

                    View {
                        attr {
                            padding(top = 6f, left = 12f, bottom = 6f, right = 12f)
                            borderRadius(6f)
                            backgroundColor(if (ctx.enableLineHeight) Color(0xFF007DFF) else Color(0xFFEFEFEF))
                            alignSelfFlexStart()
                        }
                        event {
                            click {
                                ctx.enableLineHeight = !ctx.enableLineHeight
                            }
                        }
                        Text {
                            attr {
                                text(if (ctx.enableLineHeight) "lineHeight(64f): 开" else "lineHeight(64f): 关")
                                fontSize(12f)
                                fontWeight500()
                                color(if (ctx.enableLineHeight) Color.WHITE else Color(0xFF333333))
                            }
                        }
                    }
                }

                // ==================== 2. 单个 Text ====================
                sectionTitle("2. 单个 Text（默认 + 四种对齐）")
                demoCard {
                    Text {
                        attr {
                            text("五个独立 Text，字号 20、lineHeight 64。Android/iOS 下 BASELINE 与 CENTER 均在行高内居中；鸿蒙以原生为准。")
                            fontSize(11f)
                            color(0x991D1D1D)
                            marginBottom(8f)
                        }
                    }
                    alignRow("默认(不传)", null)
                    View { attr { height(8f) } }
                    alignRow("TOP", VerticalAlign.TOP)
                    View { attr { height(8f) } }
                    alignRow("CENTER", VerticalAlign.CENTER)
                    View { attr { height(8f) } }
                    alignRow("BASELINE", VerticalAlign.BASELINE)
                    View { attr { height(8f) } }
                    alignRow("BOTTOM", VerticalAlign.BOTTOM)
                }

                // ==================== 3. 平台默认 ====================
                sectionTitle("3. 未设根 verticalAlign（三端默认会分叉）")
                demoCard {
                    Text {
                        attr {
                            text("左：不传属性。右：显式 BASELINE。鸿蒙 API 20+ 左侧应偏 CENTER，Android/iOS 左侧偏基线；右侧三端应对齐。")
                            fontSize(11f)
                            color(0x991D1D1D)
                            marginBottom(8f)
                        }
                    }
                    View {
                        attr { flexDirectionRow() }
                        View {
                            attr {
                                flex(1f)
                                backgroundColor(Color(0xFFEEF5FF))
                                borderRadius(6f)
                                padding(top = 6f, left = 8f, bottom = 6f, right = 8f)
                                marginRight(6f)
                            }
                            Text {
                                attr {
                                    text("不传")
                                    fontSize(10f)
                                    color(0x991D1D1D)
                                    marginBottom(4f)
                                }
                            }
                            RichText {
                                Span { text("12 "); fontSize(12f); color(0xFFC62828); backgroundColor(0xFFFFEBEE) }
                                Span { text("28Ag"); fontSize(28f); fontWeight700(); color(0xFF1D1D1D) }
                                Span { text(" 14"); fontSize(14f); color(0xFF1565C0); backgroundColor(0xFFE3F2FD) }
                            }
                        }
                        View {
                            attr {
                                flex(1f)
                                backgroundColor(Color(0xFFFFF4E5))
                                borderRadius(6f)
                                padding(top = 6f, left = 8f, bottom = 6f, right = 8f)
                            }
                            Text {
                                attr {
                                    text("显式 BASELINE")
                                    fontSize(10f)
                                    color(0x991D1D1D)
                                    marginBottom(4f)
                                }
                            }
                            RichText {
                                attr {
                                    verticalAlign(VerticalAlign.BASELINE)
                                }
                                Span { text("12 "); fontSize(12f); color(0xFFC62828); backgroundColor(0xFFFFEBEE) }
                                Span { text("28Ag"); fontSize(28f); fontWeight700(); color(0xFF1D1D1D) }
                                Span { text(" 14"); fontSize(14f); color(0xFF1565C0); backgroundColor(0xFFE3F2FD) }
                            }
                        }
                    }
                }

                // ==================== 4. ImageSpan ====================
                sectionTitle("4. ImageSpan（无 verticalAlign，默认行盒居中）")
                demoCard {
                    caseLabel("同尺寸图：offset -8 / 0 / +8，中间应对齐 28pt 中线")
                    sampleBox {
                        RichText {
                            attr {
                                verticalAlign(VerticalAlign.CENTER)
                            }
                            Span { text("上"); fontSize(12f); color(0xFFC62828); backgroundColor(0xFFFFEBEE) }
                            ImageSpan {
                                size(18f, 18f)
                                src(DEMO_IMAGE_SPAN_SRC)
                                borderRadius(3f)
                                verticalAlignOffset(-8f)
                            }
                            Span { text(" 28pt "); fontSize(28f); fontWeight700(); color(0xFF1D1D1D) }
                            ImageSpan {
                                size(18f, 18f)
                                src(DEMO_IMAGE_SPAN_SRC)
                                borderRadius(3f)
                            }
                            Span { text(" 下"); fontSize(12f); color(0xFF1565C0); backgroundColor(0xFFE3F2FD) }
                            ImageSpan {
                                size(18f, 18f)
                                src(DEMO_IMAGE_SPAN_SRC)
                                borderRadius(3f)
                                verticalAlignOffset(8f)
                            }
                        }
                    }
                }

                // ==================== 5. 多行不同字号 ====================
                sectionTitle("5. 多行不同字号（按行对齐，不跨行拉偏）")
                demoCard {
                    caseLabel("根=TOP，第 1 行 28pt + 12pt；手动换行后第 2 行全 12pt，不应被第 1 行拉偏")
                    sampleBox {
                        RichText {
                            attr {
                                verticalAlign(VerticalAlign.TOP)
                            }
                            Span { text("顶"); fontSize(12f); color(0xFFC62828); backgroundColor(0xFFFFEBEE) }
                            Span { text(" 28pt 大字\n"); fontSize(28f); fontWeight700(); color(0xFF1D1D1D) }
                            Span { text("第2行纯12pt，应稳稳贴在自己行盒内，不飞偏"); fontSize(12f); color(0xFF1565C0); backgroundColor(0xFFE3F2FD) }
                        }
                    }
                    caseLabel("根=BOTTOM，窄宽软折行（第 1 行 28pt，第 2 行纯 12pt）", marginTop = 10f)
                    View {
                        attr {
                            width(200f)
                            backgroundColor(Color(0xFFF7F8FA))
                            borderRadius(6f)
                            padding(top = 6f, left = 8f, bottom = 6f, right = 8f)
                        }
                        RichText {
                            attr {
                                verticalAlign(VerticalAlign.BOTTOM)
                            }
                            Span { text("底"); fontSize(12f); color(0xFFC62828); backgroundColor(0xFFFFEBEE) }
                            Span { text(" 28pt大字标题 "); fontSize(28f); fontWeight700(); color(0xFF1D1D1D) }
                            Span { text("软折行到第二行的纯12pt小字内容用于验证不跨行拉偏"); fontSize(12f); color(0xFF2E7D32); backgroundColor(0xFFE8F5E9) }
                        }
                    }
                }
            }
        }
    }
}

private const val DEMO_LINE_HEIGHT = 64f
private const val DEMO_IMAGE_SPAN_SRC =
    "https://vfiles.gtimg.cn/wuji_dashboard/xy/starter/59ef6918.gif"

private fun ViewContainer<*, *>.sectionTitle(title: String) {
    Text {
        attr {
            text(title)
            fontSize(13f)
            fontWeight500()
            color(0x991D1D1D)
            marginTop(14f)
            marginBottom(8f)
        }
    }
}

private fun ViewContainer<*, *>.demoCard(init: ViewContainer<*, *>.() -> Unit) {
    View {
        attr {
            backgroundColor(Color.WHITE)
            borderRadius(12f)
            padding(top = 12f, left = 12f, bottom = 12f, right = 12f)
        }
        init()
    }
}

private fun ViewContainer<*, *>.alignRow(label: String, align: VerticalAlign?) {
    View {
        attr {
            flexDirectionRow()
            alignItemsStretch()
        }
        Text {
            attr {
                text(label)
                fontSize(11f)
                fontWeight500()
                color(0x991D1D1D)
                width(78f)
                alignSelfCenter()
            }
        }
        View {
            attr {
                flex(1f)
                backgroundColor(Color(0xFFEEF5FF))
                borderRadius(6f)
                height(DEMO_LINE_HEIGHT)
                justifyContentCenter()
                padding(left = 8f, right = 8f)
            }
            Text {
                attr {
                    text("Ag 对齐")
                    fontSize(20f)
                    lineHeight(DEMO_LINE_HEIGHT)
                    if (align != null) {
                        verticalAlign(align)
                    }
                }
            }
        }
    }
}

private fun ViewContainer<*, *>.sampleBox(init: ViewContainer<*, *>.() -> Unit) {
    View {
        attr {
            backgroundColor(Color(0xFFF7F8FA))
            borderRadius(6f)
            padding(top = 6f, left = 8f, bottom = 6f, right = 8f)
        }
        init()
    }
}

private fun ViewContainer<*, *>.caseLabel(text: String, marginTop: Float = 0f) {
    Text {
        attr {
            text(text)
            fontSize(11f)
            color(0x991D1D1D)
            if (marginTop > 0f) {
                marginTop(marginTop)
            }
            marginBottom(5f)
        }
    }
}

private fun ViewContainer<*, *>.chip(
    title: String,
    isSelected: () -> Boolean,
    onClick: () -> Unit
) {
    View {
        attr {
            marginRight(6f)
            marginBottom(6f)
            padding(top = 5f, left = 9f, bottom = 5f, right = 9f)
            borderRadius(6f)
            backgroundColor(if (isSelected()) Color(0xFF1D1D1D) else Color(0xFFEFEFEF))
        }
        event {
            click {
                onClick()
            }
        }
        Text {
            attr {
                text(title)
                fontSize(11f)
                fontWeight500()
                color(if (isSelected()) Color.WHITE else Color(0xFF333333))
            }
        }
    }
}
