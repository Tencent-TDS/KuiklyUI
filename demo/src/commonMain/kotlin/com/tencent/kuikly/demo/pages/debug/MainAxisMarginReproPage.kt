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
import com.tencent.kuikly.core.base.ViewBuilder
import com.tencent.kuikly.core.base.ViewContainer
import com.tencent.kuikly.core.base.event.layoutFrameDidChange
import com.tencent.kuikly.core.reactive.handler.observable
import com.tencent.kuikly.core.views.Text
import com.tencent.kuikly.core.views.View
import com.tencent.kuikly.demo.pages.base.BasePager
import com.tencent.kuikly.demo.pages.demo.base.NavBar

@Page("MainAxisMarginRepro")
internal class MainAxisMarginReproPage : BasePager() {
    private var reproX by observable<Float?>(null)
    private var controlX by observable<Float?>(null)

    override fun body(): ViewBuilder = {
        attr {
            backgroundColor(Color.WHITE)
        }
        NavBar {
            attr {
                title = "主轴 margin 复现"
            }
        }
        View {
            attr {
                padding(16f)
                // 避免外层 COLUMN 把测试行沿交叉轴拉伸，提前确定复现组的宽度。
                alignItemsFlexStart()
            }
            Text {
                attr {
                    fontSize(14f)
                    color(Color.BLACK)
                    text(
                        "两行均横向居中。蓝块宽 30，左 margin 10、右 margin 20。\n" +
                            "旧版：复现组 x = 50，对照组 x = 30。\n" +
                            "修复后：两块左沿对齐，x 都是 30。"
                    )
                }
            }
            val page = this@MainAxisMarginReproPage
            marginCase("复现：仅 minWidth(100)", true, { page.reproX }) { page.reproX = it }
            marginCase("对照：固定 width(100)", false, { page.controlX }) { page.controlX = it }
        }
    }
}

private fun ViewContainer<*, *>.marginCase(
    label: String,
    useMinWidth: Boolean,
    childX: () -> Float?,
    updateChildX: (Float) -> Unit
) {
    Text {
        attr {
            marginTop(16f)
            marginBottom(6f)
            fontSize(14f)
            color(Color.BLACK)
            text("$label，实际 x = ${childX() ?: "测量中"}")
        }
    }
    View {
        attr {
            if (useMinWidth) minWidth(100f) else width(100f)
            height(32f)
            flexDirectionRow()
            justifyContentCenter()
            backgroundColor(Color(0xFFE2E8F0L))
        }
        View {
            attr {
                width(30f)
                height(32f)
                marginLeft(10f)
                marginRight(20f)
                backgroundColor(Color(0xFF2563EBL))
            }
            event {
                layoutFrameDidChange { updateChildX(it.x) }
            }
        }
    }
}
