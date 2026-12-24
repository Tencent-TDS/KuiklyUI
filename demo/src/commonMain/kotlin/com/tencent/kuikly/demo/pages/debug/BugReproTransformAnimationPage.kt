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
import com.tencent.kuikly.core.base.Animation
import com.tencent.kuikly.core.base.Color
import com.tencent.kuikly.core.base.Rotate
import com.tencent.kuikly.core.base.Translate
import com.tencent.kuikly.core.base.ViewBuilder
import com.tencent.kuikly.core.base.ViewRef
import com.tencent.kuikly.core.log.KLog
import com.tencent.kuikly.core.reactive.handler.observable
import com.tencent.kuikly.core.timer.setTimeout
import com.tencent.kuikly.core.views.DivView
import com.tencent.kuikly.core.views.Text
import com.tencent.kuikly.core.views.View
import com.tencent.kuikly.demo.pages.base.BasePager
import com.tencent.kuikly.demo.pages.demo.base.NavBar

private const val TAG = "TRANSFORM_REPRO"
private const val BUBBLE_COUNT = 3
private const val LEAK_ROUNDS = 40

/**
 * Transform 动画 RunLoop 卡顿 / Watchdog 复现与验证页（模拟 PopBubbleTailBannerView）
 *
 * 验证目标：
 * 1. Phase 1（单视图 Transform 写入行为）：
 *    - 2D 非零 -> 2D 非零（offsetY -20 -> +20）
 *    - 重复等值 Transform（offsetY +20 -> +20，新构造字符串）
 *    - 2D -> 3D（rotateX=30）及 3D -> 2D（Translate(0)）
 * 2. Phase 2（Attr.setPropByFrameTask 泄漏 + 布局变更集中引爆）：
 *    - 3 个泡泡 View 执行 LEAK_ROUNDS 轮 animateToAttr 往返 Translate（共 LEAK_ROUNDS * 2 * 3 次）
 *    - 完成后记录基线，仅触发一次 size 变化（模拟冷却态 bubbleScale 切换）
 *    - 修复前：历史失效的 animationAttrTask_* 会集中重放，attrBlockReplayCount ≈ LEAK_ROUNDS * 2 * 3
 *    - 修复后：attrBlockReplayCount == 0
 * 3. Phase 3（视觉回归）：
 *    - 正常启动一轮可见的 easeInOut(0.8s) 浮动动画，确认未禁用 UIView 动画
 *
 * 日志过滤：grep "TRANSFORM_REPRO" ./logs/kuikly_console.log
 */
@Page("BugReproTransformAnimationPage")
internal class BugReproTransformAnimationPage : BasePager() {

    private val bubbleRefs = arrayOfNulls<ViewRef<DivView>>(BUBBLE_COUNT)
    private var probeRef: ViewRef<DivView>? = null

    private var bubbleExpanded by observable(false)
    private var statusText by observable("准备中...")
    private var phase1Text by observable("Phase 1: 待执行")
    private var phase2Text by observable("Phase 2: 待执行")

    private var started = false
    private var attrBlockExecCount = 0
    private var baselineExecCount = 0
    private var completionReplayCount = 0
    private var inBurstWindow = false

    override fun pageDidAppear() {
        super.pageDidAppear()
        if (!started) {
            started = true
            setTimeout(300) {
                runPhase1()
            }
        }
    }

    private fun log(msg: String) {
        println("[$TAG] $msg")
        KLog.i(TAG, msg)
    }

    private fun runPhase1() {
        val view = probeRef?.view
        if (view == null) {
            log("Phase1 skipped: probeRef is null")
            return
        }
        statusText = "Phase 1 执行中..."
        log("=== PHASE1_START ===")

        log("PHASE1_STEP 1A: identity -> Translate(offsetY=-20)")
        view.animateToAttr(Animation.easeInOut(0.15f), completion = { finished ->
            log("PHASE1_STEP 1A done finished=$finished")
        }) {
            transform(Translate(0f, offsetY = -20f))
        }

        setTimeout(300) {
            log("PHASE1_STEP 1B: Translate(offsetY=-20) -> Translate(offsetY=20)")
            view.animateToAttr(Animation.easeInOut(0.15f), completion = { finished ->
                log("PHASE1_STEP 1B done finished=$finished")
            }) {
                transform(Translate(0f, offsetY = 20f))
            }
        }

        setTimeout(600) {
            log("PHASE1_STEP 1C: duplicate Translate(offsetY=20) -> Translate(offsetY=20)")
            view.animateToAttr(Animation.easeInOut(0.15f), completion = { finished ->
                log("PHASE1_STEP 1C done finished=$finished")
            }) {
                transform(Translate(0f, offsetY = 20f))
            }
        }

        setTimeout(900) {
            log("PHASE1_STEP 1D: 2D -> 3D Rotate(xAngle=30)")
            view.animateToAttr(Animation.easeInOut(0.15f), completion = { finished ->
                log("PHASE1_STEP 1D done finished=$finished")
            }) {
                transform(Rotate(angle = 0f, xAngle = 30f, yAngle = 0f))
            }
        }

        setTimeout(1200) {
            log("PHASE1_STEP 1E: 3D -> 2D Translate(0)")
            view.animateToAttr(Animation.easeInOut(0.15f), completion = { finished ->
                log("PHASE1_STEP 1E done finished=$finished")
            }) {
                transform(Translate(0f))
            }
        }

        setTimeout(1500) {
            log("PHASE1_STEP 1F: complex rotation Rotate(angle=270) with unchanged anchor")
            view.animateToAttr(Animation.easeInOut(0.25f), completion = { finished ->
                log("PHASE1_STEP 1F done finished=$finished")
            }) {
                transform(Rotate(angle = 270f))
            }
        }

        setTimeout(1900) {
            log("PHASE1_STEP 1G: reset Rotate(angle=0)")
            view.animateToAttr(Animation.easeInOut(0.15f), completion = { finished ->
                log("PHASE1_STEP 1G done finished=$finished")
            }) {
                transform(Rotate(angle = 0f))
            }
        }

        setTimeout(2250) {
            phase1Text = "Phase 1: 完成（见日志）"
            log("=== PHASE1_END ===")
            runPhase2()
        }
    }

    private fun runPhase2() {
        statusText = "Phase 2 执行中 ($LEAK_ROUNDS 轮)..."
        attrBlockExecCount = 0
        baselineExecCount = 0
        completionReplayCount = 0
        inBurstWindow = false
        bubbleExpanded = false
        log("=== PHASE2_START rounds=$LEAK_ROUNDS bubbles=$BUBBLE_COUNT ===")
        runLeakRound(0)
    }

    private fun runLeakRound(round: Int) {
        if (round >= LEAK_ROUNDS) {
            triggerBurstAndMeasure()
            return
        }
        val views = bubbleRefs.mapIndexedNotNull { idx, ref -> ref?.view?.let { idx to it } }
        if (views.isEmpty()) {
            log("PHASE2 aborted: bubbles empty")
            return
        }
        var remaining = views.size
        views.forEach { (idx, view) ->
            val ctx = this
            view.animateToAttr(
                Animation.easeInOut(0.02f),
                completion = outward@{ _ ->
                    if (ctx.inBurstWindow) {
                        ctx.completionReplayCount++
                        return@outward
                    }
                    view.animateToAttr(
                        Animation.easeInOut(0.02f),
                        completion = returning@{ _ ->
                            if (ctx.inBurstWindow) {
                                ctx.completionReplayCount++
                                return@returning
                            }
                            remaining--
                            if (remaining == 0) {
                                ctx.setTimeout(0) {
                                    ctx.runLeakRound(round + 1)
                                }
                            }
                        },
                    ) {
                        ctx.attrBlockExecCount++
                        transform(Translate(0f))
                    }
                },
            ) {
                ctx.attrBlockExecCount++
                transform(
                    Translate(
                        0f,
                        offsetY = when (idx) {
                            0 -> -7.5f
                            1 -> 7.5f
                            else -> -5f
                        },
                    ),
                )
            }
        }
    }

    private fun triggerBurstAndMeasure() {
        baselineExecCount = attrBlockExecCount
        completionReplayCount = 0
        inBurstWindow = true
        log("=== PHASE2_BURST_TRIGGER baselineAttrBlockExecCount=$baselineExecCount ===")
        // 触发一次 size 变化（模拟 PopBubbleTailBannerView 冷却态 bubbleScale 切换）
        bubbleExpanded = true
        setTimeout(600) {
            val replayed = attrBlockExecCount - baselineExecCount
            val msg = "replayedAttrBlocks=$replayed, replayedCompletions=$completionReplayCount, expectedAttrBlocks=0"
            log("=== PHASE2_BURST_RESULT $msg ===")
            phase2Text = "Phase 2: 重放 $replayed 次 / 回调重入 $completionReplayCount 次"
            statusText = if (replayed == 0) "验证通过：无任务泄漏重放" else "复现泄漏：重放 $replayed 次"
            inBurstWindow = false
            runPhase3VisualCheck()
        }
    }

    private fun runPhase3VisualCheck() {
        log("=== PHASE3_VISUAL_START ===")
        bubbleRefs.forEachIndexed { idx, ref ->
            val view = ref?.view ?: return@forEachIndexed
            val offset = when (idx) {
                0 -> -14f
                1 -> 14f
                else -> -10f
            }
            view.animateToAttr(Animation.easeInOut(0.8f), completion = { finished ->
                log("PHASE3 bubble[$idx] outward finished=$finished")
                view.animateToAttr(Animation.easeInOut(0.8f), completion = { returned ->
                    log("PHASE3 bubble[$idx] return finished=$returned")
                    if (idx == 0) {
                        log("=== ALL_DONE ===")
                    }
                }) {
                    transform(Translate(0f))
                }
            }) {
                transform(Translate(0f, offsetY = offset))
            }
        }
    }

    override fun body(): ViewBuilder {
        val ctx = this
        return {
            attr {
                flexDirectionColumn()
                backgroundColor(Color(0xFFF5F6FA))
            }
            NavBar {
                attr {
                    title = "Transform 动画性能验证"
                }
            }
            View {
                attr {
                    padding(all = 16f)
                    flexDirectionColumn()
                }
                Text {
                    attr {
                        text(ctx.statusText)
                        fontSize(16f)
                        fontWeightBold()
                        color(Color(0xFF1F2329))
                    }
                }
                Text {
                    attr {
                        marginTop(8f)
                        text(ctx.phase1Text)
                        fontSize(14f)
                        color(Color(0xFF4E5969))
                    }
                }
                Text {
                    attr {
                        marginTop(4f)
                        text(ctx.phase2Text)
                        fontSize(14f)
                        color(Color(0xFF4E5969))
                    }
                }
            }

            // Phase 1 单视图探针
            View {
                attr {
                    margin(left = 16f, right = 16f)
                    height(100f)
                    backgroundColor(Color.WHITE)
                    borderRadius(12f)
                    allCenter()
                }
                View {
                    ref { ctx.probeRef = it }
                    attr {
                        size(140f, 44f)
                        backgroundColor(Color(0xFF3370FF))
                        borderRadius(22f)
                        allCenter()
                    }
                    Text {
                        attr {
                            text("Phase 1 探针")
                            color(Color.WHITE)
                            fontSize(14f)
                        }
                    }
                }
            }

            // Phase 2 模拟三泡泡 Banner
            View {
                attr {
                    margin(top = 16f, left = 16f, right = 16f)
                    height(140f)
                    backgroundColor(Color(0xFFFFEAB7))
                    borderRadius(12f)
                    flexDirectionRow()
                    justifyContentSpaceAround()
                    alignItemsCenter()
                }
                for (i in 0 until BUBBLE_COUNT) {
                    View {
                        ref { ctx.bubbleRefs[i] = it }
                        attr {
                            val sz = if (ctx.bubbleExpanded) 72f else 64f
                            size(sz, sz)
                            borderRadius(sz / 2f)
                            backgroundColor(Color(0xFFFFA940))
                            allCenter()
                        }
                        Text {
                            attr {
                                text("B$i")
                                color(Color.WHITE)
                                fontSize(16f)
                                fontWeightBold()
                            }
                        }
                    }
                }
            }

            View {
                attr {
                    margin(top = 20f, left = 16f, right = 16f)
                    height(44f)
                    backgroundColor(Color(0xFF3370FF))
                    borderRadius(8f)
                    allCenter()
                }
                event {
                    click {
                        ctx.runPhase1()
                    }
                }
                Text {
                    attr {
                        text("重新执行验证")
                        color(Color.WHITE)
                        fontSize(15f)
                        fontWeight500()
                    }
                }
            }
        }
    }
}
