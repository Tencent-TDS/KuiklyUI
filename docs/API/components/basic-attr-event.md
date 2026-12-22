# 基础属性、事件和方法

基础属性、事件和方法，是每一个``Kuikly``组件都包含的属性、事件和方法。

## 基础属性

``Kuikly``组件的基础属性按照功能可划分为**样式属性**和**布局属性**

1. **样式属性**: 描述组件样式的属性
2. **布局属性**: 描述组件如何布局的属性

下面我们来看**样式属性**

### backgroundColor方法

背景颜色

<div class="table-01">

| 参数           | 描述 | 类型  |
|:-------------|:-------------------------|:------| 
| color        | 背景颜色值 | Color |

</div>

::: tabs

@tab:active 示例

```kotlin {12}
internal class TestPage : BasePager() {

    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            View {
                attr {
                    size(50f, 50f)
                    backgroundColor(Color.GREEN)
                }
            }
        }
    }
}
```

@tab 效果
<div align="center">
<img src="./img/bg.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### backgroundLinearGradient方法

设置组件的背景颜色为线性渐变颜色

<div class="table-01">

| 参数           | 描述 | 类型  |
|:-------------|:-------------------------|:------| 
| direction        | 渐变方向 | Direction |
| colorStops | 渐变颜色配置对象,为可变参数，可指定多个颜色进行渐变。ColorStop.color为渐变颜色，ColorStop.stopIn01颜色终止位置 | vararg ColorStop |

</div>

Direction可选值:
```kotlin
enum class Direction(value: Int) {
    TO_TOP(0),
    TO_BOTTOM(1),
    TO_LEFT(2),
    TO_RIGHT(3),
    TO_TOP_LEFT(4),
    TO_TOP_RIGHT(5),
    TO_BOTTOM_LEFT(6),
    TO_BOTTOM_RIGHT(7),
}
```

:::tip 注意
- **渐变颜色终止位置，在Android平台，只有API >= 29才生效**
- iOS 端若**同时设置** background 与 backgroundLinearGradient，将**只显示渐变背景**。如需显示纯色背景，需清除backgroundLinearGradient的值。
- 透明色标归一化：全透明（`alpha == 0`）的 hex 色标（如 `Color.TRANSPARENT` / Compose `Color.Transparent`）会在 Core 层自动继承紧邻可见色标的 RGB；若夹在两个不同 RGB 的可见色标之间，会在同一 `stop` 拆分为两个透明色标，从而使 Android、iOS、鸿蒙、Web 四端线性渐变表现对齐。**边界**：区间两端为可见色标（`alpha > 0`）、RGB 不同且 `alpha` 不相同（例如一端半透明、另一端不透明）的组合仍受平台插值策略影响，宿主扩展颜色字符串（如 token）不做改写。
:::

::: tabs

@tab:active 示例

```kotlin {14,15,23,24,25,26}
internal class TestPage : BasePager() {

    override fun body(): ViewBuilder {
        return {
            attr {
                backgroundColor(Color.WHITE)
                allCenter()
            }

            View {
                attr {
                    size(100f, 100f)
                    // 从上到下平均渐变
                    backgroundLinearGradient(Direction.TO_BOTTOM,
                        ColorStop(Color.RED, 0f), ColorStop(Color.GREEN, 1f))
                }
            }

            View {
                attr {
                    size(100f, 100f)
                    marginTop(20f)
                    backgroundLinearGradient(Direction.TO_RIGHT,
                        ColorStop(Color.RED, 0f),
                        ColorStop(Color.GREEN, 0.3f), // 绿色渐变到30%后停止
                        ColorStop(Color.BLACK, 1f) // 30% ~ 100%是绿色到黑色渐变
                    )
                }
            }
        }
    }
}
```

@tab 效果
<div align="center">
<img src="./img/bg-gradient.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### boxShadow方法

为组件设置阴影效果。该方法接收**BoxShadow**对象作为参数

<div class="table-01">

| 参数        | 描述 | 类型 |
|:----------|:-------------------------|:------| 
| offsetX | 阴影效果相对于组件的X坐标偏移量 | Float |
| offsetY | 阴影效果相对于组件的Y坐标偏移量 | Float |
| shadowRadius | 阴影效果扩散半径 | Float |
| shadowColor | 阴影颜色 | Color |
| fill<Badge text="仅Android、鸿蒙支持" type="warn"/> <Badge text="2.14.0 及以上支持" type="warn"/> | 是否填充阴影区域，默认值true | Boolean |

</div>

:::tabs

@tab:active 示例

```kotlin{13}
@Page("demo_page")
internal class TestPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            View {
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.YELLOW)
                    boxShadow(BoxShadow(0f, 0f, 10f, Color.GREEN))
                }
            }
        }
    }
}
```

@tab 效果
<div align="center">
<img src="./img/box_shadow.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### borderRadius方法

为组件设置圆角。该方法接收**BorderRectRadius**对象作为参数

<div class="table-01">

| 参数        | 描述      | 类型    
|:----------|:--------|:------| 
| topLeftCornerRadius | 左上角圆角半径 | Float |
| topRightCornerRadius | 右上角圆角半径 | Float |
| bottomLeftCornerRadius | 左下角圆角半径 | Float |
| bottomRightCornerRadius | 右下角圆角半径 | Float |

</div>

****

:::tip 注意
- 设置圆角后，将对子组件进行裁剪，子组件超出父组件圆角范围的部分将不可见，此行为无法通过overflow属性调整
- **跨平台一致性提示**：Android平台2.15.x及以下版本设置`borderRadius(0f)`仍然会裁剪子组件，最新版本已修复该问题，与iOS平台保持一致（设置`borderRadius(0f)`将不再裁剪子组件）
:::

::: tabs

@tab:active 示例

```kotlin{13}
@Page("demo_page")
internal class BorderRadiusPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            View {
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                    borderRadius(BorderRectRadius(20f, 20f, 5f, 20f))
                }
            }
        }
    }
}
```

@tab 效果
<div align="center">
<img src="./img/border_radius.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### border方法

为组件设置边框样式。该方法接收**Border**对象作为参数

<div class="table-01">

| 参数        | 描述                                            | 类型              
|:----------|:----------------------------------------------|:----------------| 
| lineWidth | 边框线宽                                          | Float           |
| lineStyle | 边框线样式。SOLID: 实线样式; DOTTED: 点线样式; DASHED: 虚线样式 | BorderStyle(枚举) |
| color | 边框样色                                          | Color           |

</div>

### borderTop / borderBottom / borderLeft / borderRight方法

为组件单独设置某一条边的边框，参数与 `border` 一致（均为 `Border` 对象），对所有 `View` 系列容器可用。

| 方法 | 说明 |
| -- | -- |
| `borderTop(border: Border)` | 设置上边框 |
| `borderBottom(border: Border)` | 设置下边框 |
| `borderLeft(border: Border)` | 设置左边框 |
| `borderRight(border: Border)` | 设置右边框 |

::: tabs

@tab:active 示例

```kotlin{14}
@Page("demo_page")
internal class BorderPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            View {
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                    borderRadius(20f)
                    border(Border(2f, BorderStyle.SOLID, Color.BLACK))
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/border.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### visibility方法

设置组件是否可见, 所有组件默认可见

:::tabs

@tab:active 示例

```kotlin{21}
@Page("demo_page")
internal class VisibilityPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            View { // 默认可见
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                    marginBottom(20f)
                }
            }
            
            View { 
                attr { 
                    size(100f, 100f)
                    backgroundColor(Color.RED)
                    visibility(false) // 不可见
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/visibility.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### opacity方法

设置组件的alpha值

::: tabs

@tab:active 示例

```kotlin{14}
@Page("demo_page")
internal class AlphaPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            View { // 默认可见
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                    marginBottom(20f)
                    opacity(0.5f)
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/alpha.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### touchEnable方法

是否允许组件可触摸交互

### transform方法

设置组件的缩放scale，旋转rotate，位移translate，倾斜skew和transform动作的中心点anchor。transform方法参数对象为:

* Rotate

设置组件的旋转角度

<div class="table-01">

| 参数     | 描述                                              | 类型  |
|:-------|:------------------------------------------------|:----|
| angle  | 围绕z轴旋转角度，属于2D平面旋转，取值范围[-360, 360]                | Float |
| xAngle | 围绕x轴旋转角度，属于3D旋转，取值范围[-360, 360]                  | Float |
| yAngle | 围绕y轴旋转角度，属于3D旋转，取值范围[-360, 360]                  | Float |

</div>

::: tabs

@tab:active 示例

```kotlin{13}
@Page("demo_page")
internal class RotatePage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            View {
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                    transform(rotate = Rotate(45f))
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/rotate.png" style="width: 30%; border: 1px gray solid">
</div>

:::

* Scale

设置组件的缩放系数

<div class="table-01">

| 参数 | 描述                   | 类型    |
|:---|:---------------------|:------|
| x  | x轴缩放系数，取值范围[0, max]  | Float |
| y  | y轴缩放系数，取值范围[0, max]  | Float |

</div>

:::tabs

@tab:active 示例

```kotlin{13}
@Page("demo_page")
internal class ScalePage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            View {
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                    transform(scale = Scale(1.5f, 1.5f))
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/scale.png" style="width: 30%; border: 1px gray solid">
</div>

:::

* Translate

设置组件的位移

<div class="table-01">

| 参数         | 描述                                                                   | 类型    |
|:-----------|:---------------------------------------------------------------------|:------|
| percentageX | 在X轴上，相对自身宽度位移的百分比（例如-0.5f表示向左偏移50%，2表示向右偏移200%）        | Float |
| percentageY | 在Y轴上，相对自身高度位移的百分比（例如-0.5f表示向上偏移50%，2表示向下偏移200%）        | Float |
| offsetX | （可选）在percentageX的结果上增加的偏移量，单位dp                           | Float |
| offsetY | （可选）在percentageY的结果上增加的偏移量，单位dp                           | Float |

</div>

:::tabs

@tab:active 示例

```kotlin{13-14}
@Page("demo_page")
internal class TransformPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            View {
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                    // 往右移动自身宽度的100%, 往下移动自身高度的100%
                    transform(translate = Translate(1f, 1f))
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/translate.png" style="width: 30%; border: 1px gray solid">
</div>

:::

* Skew

设置组件的倾斜变换

:::warning 注意
- 正数表示逆时针倾斜，负数表示顺时针倾斜
- 当倾斜角度达到90度时，元素将变得无法看见，因为其宽度或高度将变为0
:::

<div class="table-01">

| 参数                  | 描述                              | 类型    |
|:--------------------|:--------------------------------|:------|
| horizontalSkewAngle | 水平方向倾斜角度，取值范围(-90, 90)，单位为角度 | Float |
| verticalSkewAngle   | 垂直方向倾斜角度，取值范围(-90, 90)，单位为角度 | Float |

</div>

:::tabs

@tab:active 示例

```kotlin{13}
@Page("demo_page")
internal class SkewPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            View {
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                    transform(skew = Skew(15f, 0f)) // 水平方向倾斜15度
                }
            }
        }
    }
}
```

:::

* Anchor

设置组件做Transform时的中心点位置，默认值为(0.5f, 0.5f)，即组件中心

<div class="table-01">

| 参数 | 描述                                    | 类型    |
|:---|:--------------------------------------|:------|
| x  | 在X轴上的中心位置，相对自身组件宽度的百分比位置，取值范围[0, 1]  | Float |
| y  | 在Y轴上的中心位置，相对自身组件高度的百分比位置，取值范围[0, 1]  | Float |

</div>

* 组合使用

transform方法支持同时设置多个变换属性：

```kotlin
transform(
    scale = Scale(1.5f, 1.5f),     // 放大1.5倍
    translate = Translate(0.5f, 0.5f)  // 位移
)
```

### zIndex方法

设置组件的层级位置。组件的层级是按照书写顺序来叠放的，使用zIndex方法可更改组件的叠放顺序

<div class="table-01">

| 参数        | 描述                                               | 类型      |
|:----------|:-------------------------------------------------|---------|
| zIndex    | 层叠顺序值，值越大层级越高                                    | Int     |
| useOutline | 默认为true，设为false可以解决Android同时设置zIndex和圆角出现非预期阴影问题 | Boolean |

</div>

:::tip 注意
**useOutline参数仅在Android平台生效**，用于控制是否使用OutlineViewProvider。当遇到同时设置zIndex和圆角出现非预期阴影问题时，可以将此参数设为false来解决。
:::

:::tabs

@tab:active 示例

```kotlin{10}
@Page("demo_page")
internal class ZIndexPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            View { // View1
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                    absolutePosition(100f, 20f)
                    zIndex(1) // 将层级太高, 位置View2之上
                }
            }
            View { // View2
                attr {
                    size(100f, 100f)
                    absolutePosition(120f, 40f)
                    backgroundColor(Color.RED)
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/z_index.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### overflow方法

当组件的孩子超出组件的大小时，是否要对子组件超出的区域进行裁剪。在Kuikly中默认子组件大小超出父组件时, 父组件默认不会裁剪,
子组件超出父组件部分能让能够显示。

:::tip 注意
overflow的默认表现在iOS开发者看来是很正常的，因为iOS默认对子View超出父View的区域是不会裁剪的，
但是对于Android开发者来说会有不同，因为Android系统默认会不显示子View超出父View的区域。
:::

:::tip Input 与 TextArea
部分 Android 设备上，[`Input`](input.md#属性) 和 [`TextArea`](text-area.md#基础属性) 会出现渲染残留。在 `attr` 中调用 `overflow(true)` 打开裁剪即可避开。
:::

:::tabs

@tab:active 示例

```kotlin{16,27,32}
@Page("demo_page")
internal class OverflowPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }
            View { // View1
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                }

                View {
                    attr {
                        size(120f, 50f) // 宽度超出父亲能够显示, 因为overflow默认是false
                        backgroundColor(Color.RED)
                    }
                }
            }

            View {
                attr {
                    marginTop(40f)
                    backgroundColor(Color.BLUE)
                    size(100f, 100f)
                    overflow(true)
                }

                View {
                    attr {
                        size(200f, 50f) // 不能超出父View, 因为父View将overflow设为true
                        backgroundColor(Color.GRAY)
                    }
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/overflow.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### clipPath方法<Badge text="安卓2.8.0以上" type="warn"/><Badge text="鸿蒙2.8.0以上" type="warn"/><Badge text="iOS 2.16.0 以上" type="warn"/>

设置组件的裁剪路径，可以使用路径绑定的方式裁剪组件的显示区域为任意形状。

<div class="table-01">

| 参数        | 描述                                                          | 类型              |
|:----------|:------------------------------------------------------------|:----------------|
| builder   | 裁剪路径构建器函数，接收路径API、组件宽度和高度作为参数。传入 null 可清除裁剪路径 | ClipPathBuilder? |

</div>

**ClipPathBuilder** 是一个函数类型，定义为：`PathApi.(width: Float, height: Float) -> Unit`

在构建器函数中，可以使用以下 **PathApi** 方法来构建裁剪路径（详细参数说明请参考 [Canvas 路径操作](canvas.md#路径操作)）：

| 方法                | 描述                                    |
|:------------------|:--------------------------------------|
| beginPath()       | 新建一条路径                                |
| moveTo(x, y)      | 将路径起点移动到指定坐标                          |
| lineTo(x, y)      | 从当前点绘制直线到指定坐标                          |
| arc(centerX, centerY, radius, startAngle, endAngle, counterclockwise) | 绘制圆弧 |
| quadraticCurveTo(cpx, cpy, x, y) | 绘制二次贝塞尔曲线                             |
| bezierCurveTo(cp1x, cp1y, cp2x, cp2y, x, y) | 绘制三次贝塞尔曲线                             |
| closePath()       | 闭合路径                                    |

[组件使用示例](https://github.com/Tencent-TDS/KuiklyUI/blob/main/demo/src/commonMain/kotlin/com/tencent/kuikly/demo/pages/demo/ClipPathExamplePage.kt)

:::tip 注意
- 裁剪路径会根据组件的布局尺寸动态计算
- 裁剪路径支持响应式更新，当依赖的响应式变量变化时会自动重新计算
- 传入 `null` 可以清除已设置的裁剪路径
:::

### keepAlive方法

设置组件是否常驻。常用于**有状态的组件**。如果一个组件被设置为true，并且这个组件是可滚动的容器的直接孩子的话(例如List, PageList, SlidePage), 当
组件被滑出屏幕外, 组件**不会被可滚动容器移除**。

### animate方法

设置组件的动画参数, 具体效果和写法可以参看[动画文档](../../DevGuide/animation-basic.md)

### accessibility方法

无障碍化属性, 当应用处于 TalkBack / VoiceOver / 屏幕朗读 模式时, 元素获取焦点后, 元素会语音读出该值。

<div class="table-01">

| 参数 | 描述 | 类型 |
|:---|:---|:---|
| text | 朗读文本内容 | String |

</div>

**跨端映射：**

| 端 | 底层 API |
|:---|:---|
| Android | `View.contentDescription` |
| iOS | `UIView.accessibilityLabel` |
| HarmonyOS | ArkUI `.accessibilityText(...)` / CAPI `NODE_ACCESSIBILITY_TEXT` |

> HarmonyOS 端接入自定义 ArkTS 组件时，业务方需在自己的 `@Component` 里应用 `.accessibilityText(this.renderView.cssAccessibilityText ?? '')`。详见 [鸿蒙自定义组件无障碍接入指南](../../DevGuide/ohos-custom-accessibility.md)。

### accessibilityRole方法

声明组件的无障碍角色（button / text / image / checkbox / search / none）。屏幕朗读器聚焦到该组件时会同时播报角色（如"按钮"）。

<div class="table-01">

| 参数 | 描述 | 类型 |
|:---|:---|:---|
| role | 无障碍角色，取值见下 | AccessibilityRole |

</div>

**AccessibilityRole 枚举与三端映射：**

| kotlin role | Android | iOS | HarmonyOS |
|:---|:---|:---|:---|
| `BUTTON` | `Button::class.java.name` | `.button` trait | `ARKUI_NODE_BUTTON` |
| `TEXT` | `TextView::class.java.name` | `.staticText` trait | `ARKUI_NODE_TEXT` |
| `IMAGE` | `ImageView::class.java.name` | `.image` trait | `ARKUI_NODE_IMAGE` |
| `CHECKBOX` | `CheckBox::class.java.name` | `.button` + `.selected` | `ARKUI_NODE_CHECKBOX` |
| `SEARCH` | `EditText::class.java.name` | `.searchField` trait | `ARKUI_NODE_TEXT_INPUT`（降级）|
| `NONE` | `IMPORTANT_FOR_ACCESSIBILITY_NO` | `.accessibilityElement = false` | `ARKUI_ACCESSIBILITY_MODE_DISABLED` |

> **鸿蒙 ArkTS 转发组件限制**：ArkTS 转发组件不支持此属性，无法读出具体角色词（"按钮"/"复选框"等），可在 kotlin 侧把角色词直接嵌入 `accessibility` 文案（如 `accessibility("提交按钮")`）作为语义补偿。详见 [鸿蒙自定义 ArkTS 组件无障碍接入指南](../../DevGuide/ohos-custom-accessibility.md)。
>
> **`NONE` 的作用范围（三端一致）**：`NONE` 仅将本节点从无障碍树中剔除，**不会递归到子节点**——子节点仍会独立参与朗读焦点判定。若需要让"整棵子树"都不被朗读，需对可能被聚焦的子节点也显式设置 `accessibilityRole(NONE)`。

### accessibilityInfo方法

声明组件的无障碍可交互动作。屏幕朗读器聚焦后会播报对应操作提示（如"双击激活"）。

<div class="table-01">

| 参数 | 描述 | 类型 |
|:---|:---|:---|
| clickable | 是否可点击 | Boolean |
| longClickable | 是否可长按 | Boolean |

</div>

**跨端映射：**

| 端 | 底层 API |
|:---|:---|
| Android | `AccessibilityNodeInfo.isClickable / isLongClickable` |
| iOS | `UIAccessibilityTraits.button` 组合 |
| HarmonyOS | `NODE_ACCESSIBILITY_ACTIONS` = `ARKUI_ACCESSIBILITY_ACTION_CLICK \| ARKUI_ACCESSIBILITY_ACTION_LONG_CLICK` |

### accessibilityAnnounce方法

`DeclarativeBaseView` 上的实例方法，触发屏幕朗读器主动播报指定文本，无论目标 view 是否处于焦点。适合"提交成功""加载完成"这种即时反馈。

**签名：** `fun accessibilityAnnounce(message: String)`

**跨端映射：**

| 端 | 底层 API |
|:---|:---|
| Android | `View.announceForAccessibility(message)` |
| iOS | `UIAccessibility.post(notification: .announcement, argument: message)` |
| HarmonyOS | `@ohos.accessibility.sendAccessibilityEvent({ type: 'announceForAccessibility', textAnnouncedForAccessibility: message, ... })` |

### accessibilityFocus方法

`DeclarativeBaseView` 上的实例方法，请求将屏幕朗读器的焦点跳转到调用该方法的 view 上。适合"提交出错，跳到错误字段"这种场景。

**签名：** `fun accessibilityFocus()`

**跨端映射：**

| 端 | 底层 API |
|:---|:---|
| Android | `sendAccessibilityEvent(TYPE_VIEW_ACCESSIBILITY_FOCUSED)` |
| iOS | `UIAccessibility.post(notification: .screenChanged, argument: view)` |
| HarmonyOS | `@ohos.accessibility.sendAccessibilityEvent({ type: 'requestFocusForAccessibility', customId: nodeId, ... })` |

> **鸿蒙注意**：业务方 ArkTS 自定义组件必须在最外层容器应用 `.id(this.renderView.getNodeId())`，`customId` 才能命中目标节点。详见 [鸿蒙自定义组件无障碍接入指南](../../DevGuide/ohos-custom-accessibility.md)。

### debugName方法

设置组件的调试名称，用于在 UI-Inspector 中显示视图名称，方便开发调试时快速识别和定位组件。

:::warning 注意
- 与 [debugUIInspector](./pager.md#debuguiinspector) 方法互斥，二者只能选其一开启
- 该功能仅建议在开发阶段启用，**请勿在生产环境中使用**
- 启用后会关闭组件层级优化，可能影响性能
  :::

<div class="table-01">

| 参数        | 描述                           | 类型     |
|:----------|:-----------------------------|--------|
| debugName | 调试名称，将在 UI-Inspector 中显示 | String |

</div>

### capture方法<Badge text="实验性API，仅鸿蒙支持" type="warn"/>

设置容器组件的事件捕获规则。当父容器设置了capture规则后，可以在特定区域内拦截特定类型的手势事件，阻止这些事件传递给子组件。该方法接收**CaptureRule**可变参数。

> 注：该属性为容器组件特有，实验性API，仅鸿蒙支持

<div class="table-01">

**CaptureRule**

| 参数        | 描述                     | 类型      |
|:----------|:-----------------------|---------|
| type    | 要捕获的事件类型               | CaptureRuleType |
| area | 捕获区域，为null表示整个容器区域     | Frame? |
| direction | 捕获方向（仅对pan事件有效），默认为ALL | Int |

</div>

**CaptureRuleType:**

<div class="table-01">

| 参数     | 描述                   |
|:-------|:---------------------|
| CLICK    | 单击事件 |
| DOUBLE_CLICK   | 双击事件 |
| LONG_PRESS | 长按事件 |
| PAN  | 拖拽事件 |

</div>

**CaptureRuleDirection:**

<div class="table-01">

| 参数     | 描述                   |
|:-------|:---------------------|
| TO_LEFT    | 向左方向 |
| TO_TOP   | 向上方向 |
| TO_RIGHT | 向右方向 |
| TO_BOTTOM  | 向下方向 |
| HORIZONTAL | 水平方向（左+右） |
| VERTICAL | 垂直方向（上+下） |
| ALL | 所有方向（默认值） |

</div>

**CaptureRule快捷创建方法:**

```kotlin
// 创建点击捕获规则
CaptureRule.click(area: Frame? = null)

// 创建双击捕获规则
CaptureRule.doubleClick(area: Frame? = null)

// 创建长按捕获规则
CaptureRule.longPress(area: Frame? = null)

// 创建拖拽捕获规则
CaptureRule.pan(direction: Int = CaptureRuleDirection.ALL, area: Frame? = null)
```

**示例代码:** [EventCapturePage.kt](https://github.com/Tencent-TDS/KuiklyUI/blob/main/demo/src/commonMain/kotlin/com/tencent/kuikly/demo/pages/demo/EventCapturePage.kt)

:::tip 使用场景
capture属性常用于以下场景：
1. **侧滑返回**: 在页面左侧边缘区域拦截向右的拖拽事件，实现侧滑返回功能
2. **手势冲突处理**: 当父容器和子组件都监听同一手势时，通过capture控制事件的分发
3. **区域性交互**: 只在特定区域内响应特定手势
:::

### autoDarkEnable方法
是否自动暗黑模式

**true(默认值):**
- iOS: 对应overrideUserInterfaceStyle设置为UIUserInterfaceStyleUnspecified
- Android: 对应setForceDarkAllowed设置为ture

**false:**
- iOS: 对应overrideUserInterfaceStyle设置为UIUserInterfaceStyleLight
- Android: 对应setForceDarkAllowed设置为false

### cursor方法 <Badge text="仅 macOS" type="warn"/>

设置鼠标光标样式。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| type | 光标类型，使用 `CursorType` 常量，如 `CursorType.POINTER`、`CursorType.TEXT` | String |

### interfaceStyle方法 <Badge text="仅 iOS / macOS" type="warn"/>

设置视图的界面样式，用于自动颜色适配。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| style | 界面样式，可选 AUTO / LIGHT / DARK | InterfaceStyle |

### preventTouch方法 <Badge text="仅 Android、iOS、鸿蒙" type="warn"/>

禁用该组件上的原生手势及父级滚动对触摸事件的处理，主要用于 Compose 触摸分发场景。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| enable | 是否禁用原生手势处理 | Boolean |

### consumeTouchDown方法 <Badge text="仅 Android" type="warn"/>

在 superTouch 模式下，当子节点未接收按下事件时，由该组件兜底消费本次按下事件。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| enable | 是否兜底消费按下事件 | Boolean |

### superTouch方法

将该组件标记为 Compose 根节点，由其统一接收并分发触摸事件给 Compose。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| enable | 是否启用 superTouch 模式 | Boolean |

### testTag方法 <Badge text="仅 iOS、Android" type="warn"/> <Badge text="2.18.1 及以上支持" type="warn"/>

为组件设置测试标识，供自动化测试定位使用。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| tag | 测试标识 | String |

### screenFramePause方法 <Badge text="仅 View 组件" type="warn"/> <Badge text="仅 Android、iOS、Web" type="warn"/>

暂停该组件自身的 `screenFrame` 帧回调（端侧暂停对应的 VSYNC 监听），用于在不需要逐帧回调时降低开销。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| pause | 是否暂停 | Boolean |

### highlightBackgroundColor方法 <Badge text="仅 View 组件" type="warn"/>

设置按下态的高亮背景色：手指按下时以该颜色高亮，抬起后恢复。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| color | 高亮背景色 | Color |

::::warning 使用注意
若按下区域内同时存在其他手势（如 `click`），高亮不会触发。
::::

### backgroundImage方法 <Badge text="仅 View 组件" type="warn"/>

为容器设置背景图片，默认按 `cover` 方式缩放。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| src | 图片源，能力与 `Image` 的 `src` 一致 | String |
| imageAttr | 自定义该背景图的属性 | (ImageAttr.() -> Unit)? |

### boxShadow 的 useShadowPath 参数 <Badge text="仅 iOS" type="warn"/>

`boxShadow(boxShadow, useShadowPath)` 重载提供显式阴影路径优化，用于提升 iOS 上的阴影渲染性能。

| 参数 | 描述 | 类型 | 默认值 |
| -- | -- | -- | -- |
| boxShadow | 阴影对象 | BoxShadow | - |
| useShadowPath | 是否使用显式阴影路径 | Boolean | false |

---

## 布局属性

下面只描述布局相关属性方法的定义, 更详细的描述, 可查看[Kuikly的布局教程](../../DevGuide/layout.md)

### width方法

指定组件的宽度

<div class="table-01">

| 参数    | 描述    | 类型    |
|:------|:------|-------|
| width | 设置组件的宽度 | Float |

</div>

### height方法

设置组件的高度

<div class="table-01">

| 参数     | 描述      | 类型    |
|:-------|:--------|-------|
| height | 设置组件的高度 | Float |

</div>

### maxWidth方法

设置组件的最大宽度, 如果组件的宽度未达到最大宽度, 会优先尊重组件的宽度

<div class="table-01">

| 参数       | 描述        | 类型    |
|:---------|:----------|-------|
| maxWidth | 设置组件的最大宽度 | Float |

</div>

### maxHeight方法

设置组件的最大高度, 如果组件的高度未达到最大高度, 会优先尊重组件的高度

<div class="table-01">

| 参数        | 描述        | 类型    |
|:----------|:----------|-------|
| maxHeight | 设置组件的最大高度 | Float |

</div>

### minWidth

设置组件的最小宽度, 如果组件的宽度未小于最小宽度, 会优先尊重组件的宽度

<div class="table-01">

| 参数       | 描述        | 类型    |
|:---------|:----------|-------|
| minWidth | 设置组件的最小宽度 | Float |

</div>

### minHeight

设置组件的最小高度, 如果组件的高度未小于最小高度, 会优先尊重组件的高度

<div class="table-01">

| 参数        | 描述        | 类型    |
|:----------|:----------|-------|
| minHeight | 设置组件的最小高度 | Float |

</div>

### margin方法

设置组件相对于父组件的margin值

<div class="table-01">

| 参数     | 描述  | 类型    |
|:-------|:----|-------|
| top    | 上边距 | Float |
| left   | 左边距 | Float |
| bottom | 下边距 | Float |
| right  | 右边距 | Float |

</div>

### padding方法

设置组件自身的padding值

<div class="table-01">

| 参数     | 描述  | 类型    |
|:-------|:----|-------|
| top    | 上边距 | Float |
| left   | 左边距 | Float |
| bottom | 下边距 | Float |
| right  | 右边距 | Float |

</div>

:::tip 注意
叶子组件不支持padding方法, 可使用margin方法达到相同的效果
:::

### flexDirection方法

设置组件的孩子布局的方向, 排列方向即为主轴方法。此方法接收类型FlexDirection枚举

<div class="table-01">

| 参数     | 描述         | 类型    |
|:-------|:-----------|-------|
| COLUMN    | 孩子从上往下排列布局 | FlexDirection |
| COLUMN_REVERSE   | 孩子从下往上排列布局 | FlexDirection |
| ROW | 孩子从左往右排列布局 | FlexDirection |
| ROW_REVERSE  | 孩子从右往左排列布局 | Float |

</div>

### flexWrap方法

设置组件的孩子超出组件时，是否换行

<div class="table-01">

| 参数          | 描述          | 类型    |
|:------------|:------------|-------|
| NOWRAP      | 孩子超出组件时，不换行 | FlexWrap |
| WRAP        | 孩子超出组件时，换行  | FlexWrap |

</div>

### justifyContent方法

指定组件孩子做主轴上布局时的对齐方式。此方法接收类型FlexJustifyContent的枚举

<div class="table-01">

| 参数     | 描述                                                                            | 类型    |
|:-------|:------------------------------------------------------------------------------|-------|
| FLEX_START    | 子组件在父容器的起始位置往主轴方向排列                                                           | FlexJustifyContent |
| CENTER   | 子组件在容器的主轴方向居中排列                                                               | FlexJustifyContent |
| FLEX_END | 子组件在容器的终止位置往主轴方向排列                                                            | FlexJustifyContent |
| SPACE_BETWEEN  | 孩子在主轴方向均匀排列, 子组件之间的间距相同, 第一个子组件从父组件起始位置开始布局, 最后一个子组件布局在父组件结束位置                | FlexJustifyContent |
| SPACE_AROUND | 孩子在主轴方向均匀排列, 子组件之间的间距相同, 第一个子组件与父组件的起始位置的间距，最后一个子组件与父组件的终止位置之间的间距为子组件之间的间距的一半 | FlexJustifyContent |
| SPACE_EVENLY  | 孩子在主轴方向均匀排列, 子组件之间的间距, 第一个子组件与父组件起始位置的间距, 最后一个子组件布局与父组件结束位置的间距都一样             | FlexJustifyContent |

</div>

### alignItems方法

指定子组件在交叉轴方向的排列方式。例如若子组件本来是沿着竖直方向排列的（即主轴竖直，那么交叉轴方向为水平方向）。
则alignItems决定了它们在水平方向的排列方式。此方法接收类型FlexAlign的枚举, 默认值为**FlexAlign.STRETCH**

<div class="table-01">

| 参数     | 描述                   | 类型    |
|:-------|:---------------------|-------|
| FLEX_START    | 子组件在父容器中沿着交叉轴的起始位置对齐 | FlexAlign |
| CENTER   | 子组件在父容器中沿着交叉轴的中间位置对齐 | FlexAlign |
| FLEX_END | 子组件在父容器中沿着交叉轴的终止位置对齐 | FlexAlign |
| STRETCH  | 子组件在交叉轴上撑满父容器        | FlexAlign |

</div>

### alignSelf方法

**justifyContent方法**和**alignItems方法**都是用于父组件指定子组件的布局方式。而alignSelf方法则是用于子组件自己指定在父组件
的交叉轴方向的排列方式（此样式设置在子元素上），其值会覆盖父元素的alignItems的值。该方法接收类型FlexAlign的枚举

<div class="table-01">

| 参数     | 描述                   | 类型    |
|:-------|:---------------------|-------|
| FLEX_START    | 子组件在父容器中沿着交叉轴的起始位置对齐 | FlexAlign |
| CENTER   | 子组件在父容器中沿着交叉轴的中间位置对齐 | FlexAlign |
| FLEX_END | 子组件在父容器中沿着交叉轴的终止位置对齐 | FlexAlign |
| STRETCH  | 子组件在交叉轴上撑满父容器        | FlexAlign |

</div>

### positionType方法

指定组件在父容器中的排列方式, 该方法接收类型FlexPositionType的枚举。默认值为**FlexPositionType.RELATIVE**, 即使组件默认在父容器为相对布局

<div class="table-01">

| 参数     | 描述                   | 类型    |
|:-------|:---------------------|-------|
| RELATIVE    | 子组件在父容器中的朴烈方式为相对排列布局 | FlexPositionType |
| ABSOLUTE   | 子组件在父容器中的排列方式为绝对布局   | FlexPositionType |

</div>

### left方法

left方法是指将本组件的定位到距离**左边**的多少距离，而左边的定义取决于**positionType**方法设置的值。如果设置了**FlexPositionType.RELATIVE**,
那么left的作用相当于设置了marginLeft; 如果设置了**FlexPositionType.ABSOLUTE**, 那么left的作用是将元素的左边定位到距离父元素左边的left值。

### top方法

top方法是指将本组件的定位到距离**上边**的多少距离，而上边的定义取决于**positionType**方法设置的值。如果设置了**FlexPositionType.RELATIVE**,
那么top的作用相当于设置了marginTop; 如果设置了**FlexPositionType.ABSOLUTE**, 那么top的作用是将元素的上边定位到距离父元素上边的top值。

### right方法

right方法是指将本组件的定位到距离**右边**的多少距离，而右边的定义取决于**positionType**方法设置的值。如果设置了**FlexPositionType.RELATIVE**,
那么right的作用相当于设置了marginRight; 如果设置了**FlexPositionType.ABSOLUTE**, 那么right的作用是将元素的上边定位到距离父元素右边的right值。

### bottom方法

bottom方法是指将本组件的定位到距离**下边**的多少距离，而下边的定义取决于**positionType**方法设置的值。如果设置了**FlexPositionType.RELATIVE**,
那么bottom的作用相当于设置了marginBottom; 如果设置了**FlexPositionType.ABSOLUTE**, 那么bottom的作用是将元素的上边定位到距离父元素下边的bottom值。


### alignContent方法

设置多行（换行后）内容在交叉轴上的对齐方式，仅在 `flexWrapWrap()` 生效时才有意义。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| flexAlign | 对齐方式 | FlexAlign |

### 百分比定位：top / left / right / bottom 重载

除像素值外，`top`、`left`、`right`、`bottom` 还支持传入 `Percentage`（相对父容器尺寸的比例），框架会在布局完成后按父容器实际尺寸换算为像素值。

| 方法 | 基准 |
| -- | -- |
| `top(percentage)` / `bottom(percentage)` | 父容器高度 |
| `left(percentage)` / `right(percentage)` | 父容器宽度 |

```kotlin
View {
    attr {
        size(100f, 100f)
        top(Percentage(50f))    // 距离父容器顶部为其高度的 50%
    }
}
```

### 定位与对齐的便捷方法

| 方法 | 等价写法 | 说明 |
| -- | -- | -- |
| `positionAbsolute()` | `positionType(FlexPositionType.ABSOLUTE)` | 绝对定位 |
| `positionRelative()` | `positionType(FlexPositionType.RELATIVE)` | 相对定位 |
| `absolutePosition(top, left, bottom, right)` | 绝对定位 + 四边偏移 | 未传的边不设置 |
| `absolutePositionAllZero()` | `absolutePosition(0, 0, 0, 0)` | 四边归零，铺满父容器 |
| `alignSelfCenter()` | `alignSelf(FlexAlign.CENTER)` | 自身在交叉轴居中 |
| `alignSelfFlexStart()` | `alignSelf(FlexAlign.FLEX_START)` | 自身在交叉轴起始对齐 |
| `alignSelfFlexEnd()` | `alignSelf(FlexAlign.FLEX_END)` | 自身在交叉轴末尾对齐 |
| `alignSelfStretch()` | `alignSelf(FlexAlign.STRETCH)` | 自身拉伸填满交叉轴 |

### 容器属性的便捷方法

以下方法为容器组件（`ContainerAttr`）上的快捷入口，等价于传入对应的枚举值：

| 分类 | 方法 |
| -- | -- |
| 主轴方向 | `flexDirectionColumn()`、`flexDirectionRow()` |
| 换行 | `flexWrapNoWrap()`、`flexWrapWrap()` |
| 主轴对齐 | `justifyContentCenter()`、`justifyContentFlexStart()`、`justifyContentFlexEnd()`、`justifyContentSpaceAround()`、`justifyContentSpaceEvenly()`、`justifyContentSpaceBetween()` |
| 交叉轴对齐 | `alignItemsCenter()`、`alignItemsFlexStart()`、`alignItemsFlexEnd()`、`alignItemsStretch()` |
| 组合 | `allCenter()`（主轴居中 + 交叉轴居中） |
| 单边内边距 | `paddingTop()`、`paddingBottom()`、`paddingLeft()`、`paddingRight()` |

:::tip 常用简写
`allCenter()` 等价于 `alignItemsCenter()` 与 `justifyContentCenter()` 的组合，是让子元素水平垂直居中最常用的写法。
:::

---

## 基础事件

每个``Kuikly``组件除了包含基础样式外，还包含一些通用的基础事件。这些事件是原生端的UI组件触发通知到``Kuikly``组件。

### click事件

``click``事件意为单击事件，如果组件有设置单击事件，当``Kuikly``组件被点击时，会触发``click``闭包回调。``click``闭包中含有
``ClickParams``类型参数，以此来描述单击事件的信息

<div class="table-01">

**ClickParams**

| 参数  | 类型     | 说明 |
|:----|:-------|:--|
| x   | Float  | 相对于被点击组件的坐标x |
| y   | Float  | 相对于被点击组件的坐标y |

</div>

**示例**

```kotlin {13,14,15,16,17,18}
internal class ClickEventPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            View {
                attr {
                    size(100f, 100f)
                }

                event {
                    click { clickParams ->
                        val x = clickParams.x
                        val y = clickParams.y
                    }
                }
            }
        }
    }
}
```

### doubleClick事件

``doubleClick``事件为双击事件，当``Kuikly``组件有设置双击事件，并且``Kuikly``组件被双击时，会触发``doubleClick``闭包回调。
``doubleClick``回调闭包中含有``ClickParams``类型参数，以此来描述双击事件的信息

**示例**

```kotlin {13,14,15,16,17,18}
internal class DoubleClickEventPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            View {
                attr {
                    size(100f, 100f)
                }

                event {
                    doubleClick { clickParams ->
                        val x = clickParams.x
                        val y = clickParams.y
                    }
                }
            }
        }
    }
}
```

### longPress事件

``longPress``事件为长按事件，当``Kuikly``组件有设置长按事件，并且``Kuikly``组件被长按时，会触发``longPress``闭包回调。
``longPress``回调闭包中含有``LongPressParams``类型参数，以此来描述长按事件的信息
``longPress``有三种state: start move end，当长按过程中有手势变化，则``longPress``会多次触发回调。如果不关心state，只关心长按是否进入事件，只需监听对应的start状态即可。

<div class="table-01">

**LongPressParams**

| 参数  | 类型     | 说明 |
|:----|:-------|:--|
| x   | Float  | 相对于被长按组件的坐标x |
| y   | Float  | 相对于被长按组件的坐标y |
| state | String | 长按状态："start", "move", "end" |

</div>

**示例**

```kotlin {13,14,15,16,17,18}
internal class LongPresskEventPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            View {
                attr {
                    size(100f, 100f)
                }

                event {
                    longPress { longPressParams ->
                        val x = longPressParams.x
                        val y = longPressParams.y
                        val state = longPressParams.state // start | move | end
                    }
                }
            }
        }
    }
}
```

### pan事件

``pan``事件为拖拽事件, 常用于实现跟手拖拽的效果。当``Kuikly``组件有设置``pan``事件，并且``Kuikly``组件被拖拽时，会触发``pan``闭包回调。
``pan``回调闭包中含有``PanGestureParams``类型参数，以此来描述拖拽事件的信息。

<div class="table-01">

**PanGestureParams**

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| x   | 相对于被拖拽的组件的坐标x  | Float |
| y   | 相对于被拖拽的组件的坐标y  | Float |
| state | String | 拖拽状态："start", "move", "end" |
| pageX   | 拖拽点相对于页面的坐标x  | Float |
| pageY   | 拖拽点相对于页面的坐标y  | Float |

</div>

**示例**

```kotlin {14-23}
@Page("demo_page")
internal class PanEventPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }
            View { // View1
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                }
                
                event { 
                    pan { panGestureParams -> 
                        val x = panGestureParams.x
                        val y = panGestureParams.y
                        val state = panGestureParams.state
                        val pageX = panGestureParams.pageX
                        val pageY = panGestureParams.pageY
                    }
                }
            }
        }
    }
}
```

### animationCompletion事件

``animationCompletion``事件为动画结束事件。当``Kuikly``组件有设置``animationCompletion``事件，并且``Kuikly``组件动画结束时，会触发``animationCompletion``闭包回调。
``animationCompletion``回调闭包中含有``AnimationCompletionParams``类型参数，以此来描述动画结束事件的信息。

<div class="table-01">

**animationCompletion**

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| finish   | 动画是否正常结束。1表示动画正常结束；0表示动画被取消  | Int |
| attr   | 标识哪个属性动画结束  | String |

</div>

**示例**

```kotlin {14-19}
@Page("demo_page")
internal class AnimationEventPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }
            View { // View1
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                }

                event {
                    animationCompletion { animationCompletionParams -> 
                        val finish = animationCompletionParams.finish == 1
                        val animationAttrKey = animationCompletionParams.attr
                    }
                }
            }
        }
    }
}
```

### layoutFrameDidChange事件

``layoutFrameDidChange``事件为组件布局信息发生变化。当``Kuikly``组件有设置``layoutFrameDidChange``事件，并且``Kuikly``组件布局结束后，会触发``layoutFrameDidChange``闭包回调。
``layoutFrameDidChange``回调闭包中含有``Frame``类型参数，以此来描述组件布局信息发生事件的信息。

<div class="table-01">

**Frame**

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| x   | 组件在父容器的x值  | Float |
| y   | 组件在父容器的y值  | Float |
| width   | 组件宽度  | Float |
| height   | 组件高度  | Float |

</div>

**示例**

```kotlin {14-21}
@Page("demo_page")
internal class LayoutEventPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }
            View { // View1
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                }

                event {
                    layoutFrameDidChange { frame ->
                        val x = frame.x
                        val y = frame.y
                        val width = frame.width
                        val height = frame.height
                    }
                }
            }
        }
    }
}
```

### willAppear事件

``willAppear``会在组件将要可见时触发(还未完全可见)。当``Kuikly``组件有设置``willAppear``事件，并且``Kuikly``组件将要可见时，会触发``willAppear``闭包回调。

**示例**

```kotlin {14-18}
@Page("demo_page")
internal class WillAppearEventtPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }
            View { // View1
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                }

                event {
                    willAppear { 
                        // 组件将要可见
                    }
                }
            }
        }
    }
}
```

### didAppear事件

``didAppear``会在组件完全可见时触发。当``Kuikly``组件有设置``didAppear``事件，并且``Kuikly``组件完全可见时，会触发``didAppear``闭包回调。

**注:** 根节点请使用页面事件 pageDidAppear

:::tip 注意
如果是Scroller、List这类滚动容器，节点的didAppear是相对于**列表位置**可见，并非**屏幕**位置的可见。

若需要**屏幕**位置上可见，可以使用滚动容器的scroll事件回调，使用列表偏移计算节点的真实位置。
:::

**示例**

```kotlin {14-18}
@Page("demo_page")
internal class DidAppearEventPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }
            View { // View1
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                }

                event {
                    didAppear {
                        // 组件完全可见
                    }
                }
            }
        }
    }
}
```

### willDisappear事件

``willDisappear``会在组件将要不可见时触发(还没完全不可见)。当``Kuikly``组件有设置``willDisappear``事件，并且``Kuikly``组件将要不可见时，会触发``willDisappear``闭包回调。

**示例**

```kotlin {14-18}
@Page("demo_page")
internal class WillDisappearEventPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }
            View { // View1
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                }

                event {
                    willDisappear {
                        // 组件将要不可见
                    }
                }
            }
        }
    }
}
```

### didDisappear事件

``didDisappear``会在组件完全不可见时触发。当``Kuikly``组件有设置``didDisappear``事件，并且``Kuikly``组件完全不可见时，会触发``didDisappear``闭包回调。

**示例**

```kotlin {14-18}
@Page("demo_page")
internal class DidDisappearEventPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }
            View { // View1
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                }

                event {
                    didDisappear {
                        // 组件完全不可见
                    }
                }
            }
        }
    }
}
```

### appearPercentage事件

``appearPercentage``事件为组件可见的百分比。当``Kuikly``组件有设置``appearPercentage``事件，并且``Kuikly``组件开始出现时, ``appearPercentage``事件会
根据出现的百分比，会触发``appearPercentage``闭包回调。

**示例**

```kotlin {14-18}
@Page("demo_page")
internal class AppearPercentageEventPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }
            View { // View1
                attr {
                    size(100f, 100f)
                    backgroundColor(Color.GREEN)
                }

                event {
                    appearPercentage { percentage01 -> 
                        // percentage01为[0,1]的露出百分比，1为100%，0为0%]
                    }
                }
            }
        }
    }
}
```

### pinch事件 <Badge text="仅鸿蒙" type="warn"/>

捏合手势事件（双指缩放）。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| handler | 回调参数 `PinchGestureParams` 含缩放倍数等字段 | (PinchGestureParams) -> Unit |

### mouseEnter事件 <Badge text="仅 macOS" type="warn"/>

鼠标进入组件区域时触发。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| handler | 无参数回调 | () -> Unit |

### mouseExit事件 <Badge text="仅 macOS" type="warn"/>

鼠标离开组件区域时触发。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| handler | 无参数回调 | () -> Unit |

### 自定义事件注册

除内置事件外，`Event` 还提供了事件注册与查询的底层入口，供扩展组件或框架内部使用。

| 方法 | 说明 |
| -- | -- |
| `register(eventName, eventHandlerFn, isSync)` | 注册自定义事件，`isSync` 表示是否需要实时同步（如拖拽手势），默认 `false` |
| `handlerWithEventName(eventName)` | 查询某个事件名对应的处理函数 |
| `putPluginEvent(pluginName, event)` | 注册扩展事件中心 |
| `getPluginEvent(pluginName)` | 获取扩展事件中心 |

### screenFrame事件 <Badge text="仅 View 组件" type="warn"/> <Badge text="仅 Android、iOS、Web" type="warn"/>

屏幕刷新帧（VSYNC 信号）回调。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| handler | 无参数回调 | () -> Unit |

::::warning 性能注意
该回调在平台 UI 线程**同步**执行，内部不宜做耗时操作。可通过 `attr.screenFramePause(true)` 暂停监听以提升性能。
::::

### 触摸事件的追加与移除

`touchDown`、`touchUp` 除直接注册外，还支持注册多个监听并通过以下 `GroupEvent` 方法追加或移除（`touchMove`、`touchCancel` 不支持）。`touchDown`、`touchUp`、`touchMove`、`touchCancel` 四个 `touch*` 方法均带 `isSync` 参数，表示是否需要实时同步（拖拽等场景），默认 `false`。

| 方法 | 说明 |
| -- | -- |
| `addTouchDown(handler)` | 追加一个按下事件监听 |
| `removeTouchDown(handler)` | 移除指定的按下事件监听 |
| `addTouchUp(handler)` | 追加一个抬起事件监听 |
| `removeTouchUp(handler)` | 移除指定的抬起事件监听 |

---

## 基础方法

### toImage方法<Badge text="2.17.0 版本及以上 支持鸿蒙/iOS/Android/H5" type="warn"/>

获取View截图。该方法用于将当前View转换为图片，支持多种输出格式。

<div class="table-01">

| 参数        | 描述 | 类型    |
|:----------|:-------------------------|:------| 
| type        | 截图类型 | ImageType |
| sampleSize | 采样率，取值大于或等于1，默认1 | Int |
| callback | 回调函数，格式：{ code: Int, data: String?, message: String? } | CallbackFn |

</div>

**ImageType枚举值:**

<div class="table-01">

| 枚举值        | 描述 | 返回值 |
|:----------|:-------------------------|:------| 
| CACHE_KEY        | 返回缓存Key，可用于Image的src | String |
| DATA_URI | 返回base64字符串 | String |
| FILE | 返回文件path（H5暂不支持） | String |

</div>

**回调参数说明:**

<div class="table-01">

| 参数        | 描述 | 类型    |
|:----------|:-------------------------|:------| 
| code        | 0表示成功，非0表示失败 | Int |
| data | 缓存key（可用于Image的src）或base64串或文件path，仅成功时有该字段 | String? |
| message | 错误信息，仅失败时有该字段 | String? |

</div>

:::warning 重要提醒
**CACHE_KEY模式缓存管理：**
- 当使用 `CACHE_KEY` 模式时，缓存的生命周期跟随页面
- 多次调用 `toImage` 会产生多个缓存，建议在不再需要时清理以避免内存泄漏 
:::

::: tabs

@tab:active 示例

```kotlin {50,76-85}
@Page("ToImageExamplePage")
internal class ToImageExamplePage : BasePager() {
    
    private var viewRef : ViewRef<DivView>? = null
    private var src by observable("")
    private var alternating by observable(false)

    override fun body(): ViewBuilder {
        val ctx = this
        return {
            View {
                ref {
                    ctx.viewRef = it
                }
                attr {
                    padding(5.0f)
                    margin(10.0f)
                    borderRadius(12.0f)
                    border(Border(lineWidth = 0.5f, lineStyle = BorderStyle.SOLID, color = Color(0xFFFB8C00)))
                    allCenter()
                    height(150.0f)
                    backgroundColor(if(ctx.alternating) Color.BLUE else Color.YELLOW)
                }
                Text {
                    attr {
                        fontSize(18.0f)
                        color(Color(0xFFFB8C00))
                        text("Some Text")
                    }
                }
                Image {
                    attr {
                        size(100f, 100f)
                        src(ctx.src)
                    }
                }
                event {
                    click {
                        ctx.alternating = !ctx.alternating
                        // 将View转换为图片，返回缓存Key
                        ctx.viewRef?.view?.toImage(DeclarativeBaseView.ImageType.CACHE_KEY, 1) {
                            val success = it?.optInt("code") == 0
                            val imageSrc = it?.optString("data")
                            if (success && imageSrc != null) {
                                ctx.src = imageSrc
                            }
                        }
                    }
                }
            }
        }
    }
}
```

@tab 说明

- 使用 `ref` 获取View引用，然后调用 `toImage` 方法
- `sampleSize` 参数用于控制图片质量，值越大图片越小但处理更快
- 回调函数中需要检查 `code` 字段判断是否成功
- 成功时，`data` 字段包含图片数据（根据 `type` 参数不同，可能是缓存key、base64字符串或文件路径）
- **重要：** 使用 `CACHE_KEY` 模式时，缓存生命周期跟随页面，多次调用 `toImage` 会产生多个缓存，建议在不再需要时清理以避免内存泄漏 

:::

### toImageScaled方法<Badge text="仅 H5" type="warn"/>

获取View截图，与 [toImage](#toimage方法) 相似，但使用**输出放大倍数**代替采样率。适用于业务需要得到更高分辨率截图的场景。

> 目前仅 H5 平台实现；其它平台调用会回调失败。

<div class="table-01">

| 参数        | 描述 | 类型    |
|:----------|:-------------------------|:------| 
| type        | 截图类型，同 [toImage](#toimage方法) | ImageType |
| scale | 输出放大倍数，默认 1.0，取值建议 (0, 3.0]。值越大输出图片越大、越清晰；实际输出边长会被浏览器 Canvas 上限（4096px）兜底 | Float |
| callback | 回调函数，格式：{ code: Int, data: String?, message: String? } | CallbackFn |

</div>

**示例：**

```kotlin
ctx.viewRef?.view?.toImageScaled(DeclarativeBaseView.ImageType.DATA_URI, 2.0f) {
    val success = it?.optInt("code") == 0
    val imageSrc = it?.optString("data")
    if (success && imageSrc != null) {
        ctx.src = imageSrc
    }
}
```

**说明：**

- `scale` 参数在当前屏幕 DPR 基础上额外放大，例如 `scale=2.0` 会得到 2× 于屏幕密度的位图；像素数会随 `scale²` 增长，请按需使用
- 当 `scale` 过大导致输出边长超过 4096px 时，H5 内部会自动等比例收敛，不会抛错
- `CACHE_KEY` 模式的缓存管理规则与 [toImage](#toimage方法) 一致

### setPropByFrameTask方法

设置一个依赖布局结果的属性任务：当节点的布局结果产生或发生变化时回调该任务。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| taskKey | 属性任务的唯一 key，一般取属性名（如 `"transform"`） | String |
| frameTask | 布局结果回调，参数为当前节点的布局结果 | (Frame) -> Unit |

::::tip 回调时机
若调用时该节点**已经有布局结果**，回调会立即执行一次；此后布局结果变化时再次回调。常用于 `transform`、`clipPath` 这类需要按 frame 计算的属性。
::::

### removePropFrameTask方法

移除指定 key 的属性任务。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| taskKey | 属性任务的唯一 key | String |

```kotlin
attr {
    setPropByFrameTask("transform") { frame ->
        // 拿到布局结果后计算并设置属性
    }
}

// 不再需要时移除
attr {
    removePropFrameTask("transform")
}
```
