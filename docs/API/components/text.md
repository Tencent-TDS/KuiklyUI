# Text(文本)

用于显示文本的组件

[组件使用示例](https://github.com/Tencent-TDS/KuiklyUI/tree/main/demo/src/commonMain/kotlin/com/tencent/kuikly/demo/pages/demo/kit_demo/DeclarativeDemo/TextExamplePage.kt)

::: warning 交叉轴拉伸需显式设置 alignSelfStretch()
为向前兼容，Text 默认包裹文字内容，不响应父容器的 `alignItemsStretch()`。需要在交叉轴上铺满父容器时，在 Text 自身显式设置 `alignSelfStretch()`：

```kotlin
View {
    attr {
        flexDirectionColumn()
        alignItemsStretch() // ❌ 对 Text 无效
    }
    Text {
        attr {
            alignSelfStretch() // ✅ 宽度撑满父容器
            text("撑满宽度")
        }
    }
}
```
:::

## 属性

支持所有[基础属性](basic-attr-event.md#基础属性)

### text方法

设置文本

<div class="table-01">

**text方法**

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| text | 文本  | String |

</div>

:::tabs

@tab:active 示例

```kotlin {10}
@Page("demo_page")
internal class TextViewPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }
            Text { 
                attr { 
                    text("这是一个文本")
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_text.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### color方法

设置字体颜色

<div class="table-01">

**color属性**

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| color | 字体颜色  | Long `|` Color |

</div>

:::tabs

@tab:active 示例

```kotlin {13,20}
@Page("demo_page")
internal class TextColorPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    marginBottom(20f)
                    text("第一个文本")
                    color(Color.BLUE) // 传递Color对象
                }
            }

            Text {
                attr {
                    text("第二个文本")
                    color(0xff0000FFL) // 传递十六进制颜色
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_color.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### fontSize方法

设置字体大小

<div class="table-01">

**fontSize方法**

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| size | 字体大小  | Float |

</div>

::: tabs

@tab:active 示例

```kotlin {14}
@Page("demo_page")
internal class FontSizePage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    marginBottom(20f)
                    text("第一个文本")
                    color(Color.BLUE) // 传递Color对象
                    fontSize(20f)
                }
            }
        }
    }
}
```

@tab 效果
<div align="center">
<img src="./img/text_size.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### fontWeight方法

设置文本字重（字体粗细）

<div class="table-01">

**fontWeight方法列表**

| 字重名 | 字重值 | 说明 |
|:----|:-------|:--|
| `fontWeightExtraLight()` |   | 超细<Badge text="仅iOS、鸿蒙支持" type="warn"/> |
| `fontWeightLight()` |   | 细<Badge text="仅iOS、鸿蒙支持" type="warn"/> |
| `fontWeightNormal()` | `fontWeight400()` | 正常（默认） |
| `fontWeightMedium()` | `fontWeight500()` | 中等 |
| `fontWeightSemiBold()` | `fontWeight600()` | 半粗 |
| `fontWeightBold()` | `fontWeight700()` | 粗体 |
| `fontWeightExtraBold()` | `fontWeight800()` | 超粗<Badge text="2.14.0 及以上支持" type="warn"/> |
| `fontWeightBlack()` | `fontWeight900()` | 极粗<Badge text="2.14.0 及以上支持" type="warn"/> |

</div>

:::warning 兼容性提示
在个别小米机型的 MiSans（系统默认）字体中，设置 `normal` 以外的字重会导致韩文字符中的圆圈显示为实心圆形。
:::

:::tabs

@tab:active 示例

```kotlin
    Text {
        attr {
            text("Hello, 你好, こんにちは, 안녕하세요!")
            fontSize(20f)
            fontWeightNormal()
        }
    }
    Text {
        attr {
            text("Hello, 你好, こんにちは, 안녕하세요!")
            fontSize(20f)
            fontWeightMedium()
        }
    }
    Text {
        attr {
            text("Hello, 你好, こんにちは, 안녕하세요!")
            fontSize(20f)
            fontWeightSemiBold()
        }
    }
    Text {
        attr {
            text("Hello, 你好, こんにちは, 안녕하세요!")
            fontSize(20f)
            fontWeightBold()
        }
    }
```

@tab 效果

<div align="center">
<img src="./img/font_weight.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### fontFamily方法

设置字体

<div class="table-01">

**fontFamily方法**

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| fontFamily | 字体名称  | String |

:::tip 注意
如果需要使用自定义字体，安卓和鸿蒙端需要实现[自定义字体适配器](../../QuickStart/android.md#自定义字体适配器)，iOS端除在系统中[注册字体](https://developer.apple.com/documentation/uikit/adding-a-custom-font-to-your-app?language=objc)外，也可实现[自定义字体适配器（FontModule，仅iOS）](../../QuickStart/iOS.md#实现自定义字体适配器-fontmodule)支持别名映射与动态加载，H5端需要判断字体加载完成后[重新测量](../../DevGuide/h5-custom-font.md)。
:::
示例：
```kotlin
    Text {
        attr {
            fontSize(20f)
            text("123456kmm")
        }
    }
    Text {
        attr {
            fontFamily("Satisfy-Regular")
            fontSize(20f)
            text("123456kmm")
        }
    }
```

<div>
<img src="./img/font_family.jpg" width="50%">
</div>


</div>

### lines方法

设置文本最大行数, 文本超出行数的部分以"..."显示

<div class="table-01">

**lines方法**

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| lines | 文本行数  | Int |

</div>

:::tabs

@tab:active 示例

```kotlin {17}
@Page("demo_page")
internal class FontWeightPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    lines(2)
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_line.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### lineBreakMargin<Badge text="鸿蒙上API18+支持此功能" type="warn"/>

最后一行折叠"..." 距离最右边距离，常用于显示"更多"展开场景使用

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| lineBreakMargin | 最后一行折叠距离text组件frame.right距离 | String |

::::tip 配套事件
`onLineBreakMargin` 事件用于监听文本是否发生了折叠，H5 自 2.17.0 起支持。
::::

:::tabs

@tab:active 示例

```kotlin {28}
@Page("demo_page")
internal class LineBreakMarginPager : BasePager() {

    var lineBreak by observable(false)
    var top by observable(0f)
    var left by observable(0f)

    override fun body(): ViewBuilder {
        val ctx = this
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    fontSize(16f)
                    text("这是一个普通文本这是一个普通文本这是一个普通文本这是一个普通文本这是一个普通文本这是一个普通文本" +
                            "这是一个普通文本这是一个普通文本这是一个普通文本这是一个普通文本这是一个普通文本这是一个普通文本" +
                            "这是一个普通文本这是一个普通文本这是一个普通文本这是一个普通文本这是一个普" +
                            "这是一个普通文本这是一个普通文本这是一个普通文本这是一个普通文本这是一个普" +
                            "这是一个普通文本这是一个普通文本这是一个普通文本这是一个普通文本这是一个普" +
                            "这是一个普通文本这是一个普通文本这是一个普通文本这是一个普通文本这是一个普")
                    color(Color.GRAY)
                    fontStyleItalic()
                    textDecorationLineThrough()
                    lines(2)
                    lineBreakMargin(100f)
                    lineHeight(16f)
                }
                event {
                    onLineBreakMargin {
                        ctx.lineBreak = true
                    }
                    layoutFrameDidChange {
                        ctx.top = it.y + it.height - 16f
                        ctx.left = it.x + it.width - 90f
                    }
                }
            }
            vif({ ctx.lineBreak }) {
                Text {
                    attr {
                        text("更多")
                        fontSize(16f)
                        lineHeight(16f)
                        absolutePosition(top = ctx.top, left = ctx.left)
                    }
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_line_break_margin.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### textOverFlowMiddle方法<Badge text="安卓实现中" type="warn"/>

文本超出最大行数时，"..."显示在中间位置

:::tabs

@tab:active 示例

```kotlin {18}
@Page("demo_page")
internal class TestPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    lines(2)
                    textOverFlowMiddle()
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_overflow_middle.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### textOverFlowTail方法

文本超出最大行数时，"..."显示在尾部位置

:::tip 关于换行符的兼容说明
在 2.11.0 及以下版本中，当文本包含换行符（`\n`）且被行数限制截断时，由于系统差异，iOS 平台可能不显示省略号。

2.11.0 以上版本已修复此问题，各端表现已对齐。
:::

:::tabs

@tab:active 示例

```kotlin {18}
@Page("demo_page")
internal class TestPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    lines(2)
                    textOverFlowTail()
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_overflow_tail.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### textOverFlowWordWrapping方法<Badge text="仅 iOS" type="warn"/>

文本超出最大行数时按单词边界换行，不显示"..."

### textOverFlowClip方法<Badge text="安卓实现中" type="warn"/>

文本超出最大行数时，直接截断，不显示"..."

:::tabs

@tab:active 示例

```kotlin {18}
@Page("demo_page")
internal class TestPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本这是一个很长的文本" +
                            "这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    lines(2)
                    textOverFlowClip()
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_overflow_clip.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### textDecorationUnderLine方法

为文本添加下划线的装饰

:::tabs

@tab:active 示例

```kotlin {13}
@Page("demo_page")
internal class UnderLinePage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    textDecorationUnderLine()
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_underline.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### textDecorationLineThrough方法

为文本添加删除线装饰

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

            Text {
                attr {
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    textDecorationLineThrough()
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_delete.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### textShadow方法

文字阴影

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

            Text {
                attr {
                    text("red text shadow")
                    size(100f, 50f)
                    fontSize(18f)
                    backgroundColor(Color.YELLOW)
                    textShadow(2f, 2f, 2f, Color.RED)
                    boxShadow(BoxShadow(2f,2f,2f, Color.GRAY))
                }
            }
        }
    }
}
```



@tab 效果

<div align="center">
<img src="./img/image-20230512113922629.png" style="width: 30%; border: 1px gray solid">
</div>


:::

### textAlignLeft方法

文字左对齐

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

            Text {
                attr {
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    textAlignLeft()
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_left.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### textAlignCenter方法

文本居中对齐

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

            Text {
                attr {
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    textAlignCenter()
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_center.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### textAlignRight方法

文本右对齐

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

            Text {
                attr {
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    textAlignRight()
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_right.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### textAlignJustify方法

文字两端对齐。文本的左右两侧对齐到容器边缘，最后一行除外。

<div class="table-01">

**平台支持**

| 平台 | 说明 |
|:----|:----|
| iOS、macOS | 支持 |
| 鸿蒙 | 支持*（详见下方说明） |
| H5 | 支持 |
| 小程序 | 支持 |
| Android | API 23 及以上支持。API 22 及以下按左对齐显示 |

</div>

:::warning 鸿蒙平台限制
富文本内嵌图片的两端对齐受鸿蒙文本组件限制，拉伸不均匀。使用时注意验证与规避。
:::

:::tabs

@tab:active 示例

```kotlin{13}
@Page("demo_page")
internal class TestPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                padding(16f)
            }

            Text {
                attr {
                    text("两端对齐需要使用接近满宽的多行段落才能看清效果。软换行的中间行应撑满容器，最后一行保持左对齐。")
                    fontSize(18f)
                    textAlignJustify()
                }
            }
        }
    }
}
```

@tab 效果

软换行且撑满容器的行左右对齐，最后一行保持左对齐。

:::

### lineHeight方法

文字行高

<div class="table-01">

**lineHeight方法**

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| lineHeight | 行高  | Float |

</div>

:::tabs

@tab:active 示例

```kotlin{14}
@Page("demo_page")
internal class TestPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    backgroundColor(Color.GREEN)
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    lineHeight(50f)
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/line_height.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### verticalAlign方法 <Badge text="2.35.0 及以上支持" type="warn"/>

自 `2.35.0` 版本起支持。设置文本在行框内的垂直对齐方式，以及 `RichText` 同行不同字号混排时的对齐基准。仅作用于 `Text` / `RichText` 根属性（`Span` 内设置无效）。

<div class="table-01">

**verticalAlign方法**

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| align | 垂直对齐方式 | VerticalAlign |

**VerticalAlign枚举**

| 枚举值 | 描述 |
|:----|:----|
| `VerticalAlign.BASELINE` | 按字母基线对齐（混排时以基线为准；设置了 `lineHeight` 时整行在行框内居中） |
| `VerticalAlign.TOP` | 顶部对齐（行内贴近行框顶部，混排时小字号对齐大字号顶部） |
| `VerticalAlign.CENTER` | 居中对齐（行内垂直居中，混排时小字号对齐大字号几何中心） |
| `VerticalAlign.BOTTOM` | 底部对齐（行内贴近行框底部，混排时小字号对齐大字号底部） |

</div>

::: tip 平台说明
- **支持版本**：Kuikly **2.35.0 及以上**支持。
- **Android / iOS**：全系统版本支持；`lineHeight` 场景按行框对齐，混排场景按 run 级对齐。
- **HarmonyOS**：需系统 **API 20+** 原生支持（按整行行盒对齐）；API 20 以下忽略该属性，维持原有默认表现。
- **`RichText` 使用注意**：`verticalAlign` 仅在 `RichText.attr {}` 上生效，不支持在单个 `Span {}` 中单独设置；若同一段内需要不同对齐，请拆分为多个 `RichText`。
:::

```kotlin
Text {
    attr {
        text("顶部对齐文本")
        fontSize(16f)
        lineHeight(40f)
        verticalAlign(VerticalAlign.TOP)
    }
}
```

### paragraphSpacing方法 <Badge text="仅 iOS" type="warn"/>

设置段落之间的间距。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| value | 段落间距 | Float |

### lineSpacing方法

设置文本行间距

<div class="table-01">

**lineSpacing方法**

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| value | 行距  | Float |

</div>

:::tabs

@tab:active 示例

```kotlin{14}
@Page("demo_page")
internal class TestPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    backgroundColor(Color.GREEN)
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    lineSpacing(50f)
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/line_spaceing.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### letterSpacing方法

设置文本字间距

<div class="table-01">

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| value | 字间距  | Float |

</div>

:::tabs

@tab:active 示例

```kotlin{14}
@Page("demo_page")
internal class TestPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    backgroundColor(Color.GREEN)
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    letterSpacing(10f)
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_letter_space.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### fontStyleNormal方法

设置字体样式为正常（默认）。

### fontStyleItalic方法

设置文本为斜体

:::tabs

@tab:active 示例

```kotlin{14}
@Page("demo_page")
internal class TestPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    backgroundColor(Color.GREEN)
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    fontStyleItalic()
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_itic.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### firstLineHeadIndent方法 <Badge text="鸿蒙 2.17.0 及以上支持" type="warn"/>

文本首行缩进距离

::::tip 版本说明
该属性在其他端为基线能力，鸿蒙自 2.17.0 起支持。
::::

:::tabs

@tab:active 示例

```kotlin{14}
@Page("demo_page")
internal class TestPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    backgroundColor(Color.GREEN)
                    text("这是一个很长的文本这是一个很长的文本这是一个很长的文本")
                    fontSize(20f)
                    firstLineHeadIndent(10f)
                }
            }
        }
    }
}
```

### useDpFontSizeDim方法
是否使用dp作为字体单位 

android上，字体默认是映射到sp, 如果不想字体跟随系统的字体大小，

可指定文本使用useDpFontSizeDim(true)来表示不跟随系统字体大小

注：如果不希望每个文本使用该属性，可以自行扩展Float方法以抵消安卓相关缩放

```kotlin
@Page(FontSizeDpPager)
internal class FontSizeDpPager : BasePager() {

    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    fontSize(20f)
                    useDpFontSizeDim()
                    text("使用dp作为单位")
                }
            }
            Text {
                attr {
                    fontSize(20f)
                    text("使用sp作为单位")
                }
            }
        }
    }
}
```

@tab 效果

<div align="center">
<img src="./img/text_indent.png" style="width: 30%; border: 1px gray solid">
</div>

:::

### textStroke方法<Badge text="安卓实现中" type="warn"/>

设置文字描边颜色和宽度

<div class="table-01">

**textStroke方法**

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| color | 文字描边颜色  | Color |
| width | 文字描边宽度（默认值为2f）  | Float |

</div>

:::tabs

@tab:active 示例

```kotlin{14}
@Page("demo_page")
internal class TestPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    text("文字描边效果")
                    fontSize(30f)
                    color(Color.WHITE)
                    textStroke(Color.RED, 2f)
                }
            }
        }
    }
}
```

@tab 效果

文字会显示红色的描边效果，描边宽度为2像素。

:::

### textPostProcessor方法 <Badge text="Android/iOS/鸿蒙支持" type="info"/>

声明文本后置处理器名称，用于将文本中的特定标记（如表情短码）替换为富文本样式（如 `ImageSpan` / `NSTextAttachment` / 鸿蒙 image span）。具体处理逻辑需在各端实现对应适配器，详见 [`text-post-processor-guide.md`](../../DevGuide/text-post-processor-guide.md)。

<div class="table-01">

**textPostProcessor方法**

| 参数  | 描述     | 类型 |
|:----|:-------|:--|
| processor | 处理器名称，由业务自定义，并在各端适配器中注册/路由到对应逻辑  | String |

</div>

:::tip 常见处理器名称
- `"emoji"` / `"richtext"` — 将 `[smile]` 等短码替换为表情图片（需在各端适配器中实现映射）
- `"input"` — 可与输入框共用同一套短码映射逻辑
- 其他名称可自由定义，只要 Kotlin DSL 与各端适配器名称一致即可
:::

:::warning 平台说明
- **Android**：通过 `IKRTextPostProcessorAdapter` 返回 `SpannableStringBuilder` / `ImageSpan`。
- **iOS**：通过 `hr_customTextWithAttributedString:textPostProcessor:` 返回 `NSMutableAttributedString` / `NSTextAttachment`。
- **鸿蒙**：通过 `KRRegisterTextPostProcessorAdapter(name, adapter)` 注册具名 adapter；只读 `Text` 会按 DSL 传入的 `processor` 名称调用 adapter，并绘制其返回的 image span。图片 `src` 需是 `file://`、`http(s)://` 或 `data:image/...;base64,...` 等可寻址 URI。
:::

**示例**

```kotlin{14}
@Page("demo_page")
internal class TestPage : BasePager() {
    override fun body(): ViewBuilder {
        return {
            attr {
                allCenter()
            }

            Text {
                attr {
                    text("Hello [smile] World")
                    fontSize(20f)
                    textPostProcessor("emoji")
                }
            }
        }
    }
}
```

> 完整实现请参考 [文本后置处理器实践指南](../../DevGuide/text-post-processor-guide.md)。

## 事件

支持所有[基础事件](basic-attr-event.md#基础事件)