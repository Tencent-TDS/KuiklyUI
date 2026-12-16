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

package com.tencent.kuikly.demo.pages.demo

import com.tencent.kuikly.core.annotations.Page
import com.tencent.kuikly.core.base.Color
import com.tencent.kuikly.core.base.ViewBuilder
import com.tencent.kuikly.core.views.Canvas
import com.tencent.kuikly.demo.pages.base.BasePager
import com.tencent.kuikly.demo.pages.demo.base.NavBar
import kotlin.math.PI

/**
 * 自研 DSL 的 CanvasView 径向渐变示例：填充、描边、两圆（焦点偏移）渐变。
 */
@Page("CanvasRadialGradientPage")
internal class CanvasRadialGradientPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            NavBar {
                attr { title = "Canvas 径向渐变" }
            }
            // 1. 基础填充：起始圆退化为点，渐变裁剪到路径内
            Canvas({
                attr {
                    height(160f)
                    margin(all = 16f)
                    backgroundColor(Color.WHITE)
                }
            }) { context, width, height ->
                val gradient = context.createRadialGradient(
                    width / 2, height / 2, 0f,
                    width / 2, height / 2, height / 2
                )
                gradient.addColorStop(0f, Color(0xFFFFFF00L))
                gradient.addColorStop(1f, Color(0xFFFF0000L))
                context.fillStyle(gradient)
                context.beginPath()
                context.arc(width / 2, height / 2, height / 2, 0f, (2 * PI).toFloat(), false)
                context.fill()
            }
            // 2. 描边：径向渐变同样可作用于 strokeStyle
            Canvas({
                attr {
                    height(160f)
                    margin(all = 16f)
                    backgroundColor(Color.WHITE)
                }
            }) { context, width, height ->
                val gradient = context.createRadialGradient(
                    width / 2, height / 2, 0f,
                    width / 2, height / 2, width / 2
                )
                gradient.addColorStop(0f, Color(0xFF0000FFL))
                gradient.addColorStop(1f, Color(0xFF00FF00L))
                context.strokeStyle(gradient)
                context.lineWidth(12f)
                context.beginPath()
                context.arc(width / 2, height / 2, height / 2 - 10f, 0f, (2 * PI).toFloat(), false)
                context.stroke()
            }
            // 3. 两圆渐变：起始圆半径 > 0 且圆心偏移（Android 会以结束圆近似）
            Canvas({
                attr {
                    height(160f)
                    margin(all = 16f)
                    backgroundColor(Color.WHITE)
                }
            }) { context, width, height ->
                val gradient = context.createRadialGradient(
                    width / 3, height / 2, 10f,
                    width * 2 / 3, height / 2, height / 2
                )
                gradient.addColorStop(0f, Color(0xFFFFFFFFL))
                gradient.addColorStop(1f, Color(0xFF3300FFL))
                context.fillStyle(gradient)
                context.beginPath()
                context.moveTo(0f, 0f)
                context.lineTo(width, 0f)
                context.lineTo(width, height)
                context.lineTo(0f, height)
                context.closePath()
                context.fill()
            }
        }
    }
}
