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

package com.tencent.kuikly.demo.pages.debug

import com.tencent.kuikly.core.annotations.Page
import com.tencent.kuikly.core.base.Color
import com.tencent.kuikly.core.base.PagerScope
import com.tencent.kuikly.core.base.ViewBuilder
import com.tencent.kuikly.core.base.ViewContainer
import com.tencent.kuikly.core.base.event.layoutFrameDidChange
import com.tencent.kuikly.core.layout.FlexJustifyContent
import com.tencent.kuikly.core.reactive.handler.observable
import com.tencent.kuikly.core.views.Scroller
import com.tencent.kuikly.core.views.Text
import com.tencent.kuikly.core.views.View
import com.tencent.kuikly.demo.pages.base.BasePager
import com.tencent.kuikly.demo.pages.demo.base.NavBar
import kotlin.math.abs

@Page("MainAxisRealignmentRepro")
internal class MainAxisRealignmentReproPage : BasePager() {
    private val marginAuto = Probe(this, "蓝块", 30)
    private val marginFixed = Probe(this, "蓝块", 30)
    private val content = Probe(this, "蓝块", 31)
    private val offset = Probe(this, "蓝块", 37)
    private val flowStart = Probe(this, "蓝块", 0)
    private val flowEnd = Probe(this, "紫块", 100)
    private val overlay = Probe(this, "橙块", 70)
    private val overflowStart = Probe(this, "蓝块", 0)
    private val overflowEnd = Probe(this, "紫块", 40)

    override fun body(): ViewBuilder = {
        val page = this@MainAxisRealignmentReproPage
        attr { backgroundColor(Color.WHITE) }
        NavBar {
            attr { title = "主轴二次对齐验证" }
        }
        Scroller {
            attr { flex(1f) }
            View {
                attr {
                    padding(16f)
                    // 让各行按内容测宽，避免外层 Column 把它们提前拉伸为确定宽度。
                    alignItemsFlexStart()
                }
                section("1. 起始侧 margin", "子项宽 30，左 margin 10、右 margin 20。旧版复现组 x = 50；修复后应与固定宽度对照组一致。")
                sample("复现：minWidth(100)", page.marginAuto) {
                    track(100f) { block(page.marginAuto, 30f, marginLeft = 10f, marginRight = 20f) }
                }
                sample("对照：width(100)", page.marginFixed) {
                    track(100f, fixed = true) { block(page.marginFixed, 30f, marginLeft = 10f, marginRight = 20f) }
                }

                section("2. 内容区居中与相对偏移", "minWidth(100)，左右 padding 为 8 / 16。可用内容宽 76，宽 30 的子项居中后 x = 31。")
                sample("内容区居中", page.content) {
                    track(100f, inset = true) { block(page.content, 30f) }
                }
                sample("同样布局，子项相对 left(6)", page.offset) {
                    track(100f, inset = true) { block(page.offset, 30f, left = 6f) }
                }

                section("3. 绝对定位不占主轴空间", "minWidth(120) + spaceBetween。两个宽 20 的普通子项贴两端，绝对定位的橙块保持 left = 70。")
                sample("普通子项与绝对定位子项混排", page.flowStart, page.flowEnd, page.overlay) {
                    track(120f, justify = FlexJustifyContent.SPACE_BETWEEN) {
                        block(page.flowStart, 20f)
                        block(page.overlay, 12f, color = orange, left = 70f, absolute = true)
                        block(page.flowEnd, 20f, color = violet)
                    }
                }

                section("4. 空间不足时不产生负间隔", "maxWidth(60) + spaceBetween，两个子项各宽 40。紫块允许溢出 20，但不会向左压住蓝块。")
                sample("第二个子项应从 x = 40 起排", page.overflowStart, page.overflowEnd) {
                    track(60f, capped = true, justify = FlexJustifyContent.SPACE_BETWEEN) {
                        block(page.overflowStart, 40f)
                        block(page.overflowEnd, 40f, color = violet)
                    }
                }
            }
        }
    }
}

private val blue = Color(0xFF2563EBL)
private val violet = Color(0xFF7C3AEDL)
private val orange = Color(0xFFB45309L)

private class Probe(scope: PagerScope, private val label: String, private val expectedX: Int) {
    var actualX by scope.observable<Float?>(null)

    fun result(): String {
        val x = actualX ?: return "$label：测量中（预期 x = $expectedX）"
        val status = if (abs(x - expectedX) < 0.1f) "通过" else "不符"
        return "$label：x = $x，预期 $expectedX · $status"
    }
}

private fun ViewContainer<*, *>.section(title: String, description: String) {
    Text {
        attr {
            marginTop(16f)
            fontSize(16f)
            color(Color(0xFF0F172AL))
            text(title)
        }
    }
    Text {
        attr {
            marginTop(4f)
            fontSize(13f)
            color(Color(0xFF475569L))
            text(description)
        }
    }
}

private fun ViewContainer<*, *>.sample(label: String, vararg probes: Probe, drawTrack: ViewBuilder) {
    Text {
        attr {
            marginTop(10f)
            marginBottom(4f)
            fontSize(13f)
            color(Color.BLACK)
            text(label)
        }
    }
    drawTrack(this)
    for (probe in probes) {
        Text {
            attr {
                marginTop(2f)
                fontSize(12f)
                color(Color(0xFF334155L))
                text(probe.result())
            }
        }
    }
}

private fun ViewContainer<*, *>.track(
    size: Float,
    fixed: Boolean = false,
    capped: Boolean = false,
    inset: Boolean = false,
    justify: FlexJustifyContent = FlexJustifyContent.CENTER,
    children: ViewBuilder
) {
    View {
        attr {
            when {
                fixed -> width(size)
                capped -> maxWidth(size)
                else -> minWidth(size)
            }
            height(30f)
            flexDirectionRow()
            justifyContent(justify)
            alignItemsCenter()
            backgroundColor(Color(0xFFE2E8F0L))
            if (inset) {
                paddingLeft(8f)
                paddingRight(16f)
            }
        }
        children(this)
    }
}

private fun ViewContainer<*, *>.block(
    probe: Probe,
    width: Float,
    color: Color = blue,
    marginLeft: Float = 0f,
    marginRight: Float = 0f,
    left: Float = 0f,
    absolute: Boolean = false
) {
    View {
        attr {
            width(width)
            height(18f)
            marginLeft(marginLeft)
            marginRight(marginRight)
            backgroundColor(color)
            if (absolute) absolutePosition(left = left, top = 6f) else if (left != 0f) left(left)
        }
        event {
            layoutFrameDidChange { probe.actualX = it.x }
        }
    }
}
