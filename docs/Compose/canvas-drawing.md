# Canvas 与自定义绘制

Kuikly Compose 支持通过 `Canvas` 组件与绘制类 Modifier 进行自定义绘制，绘制逻辑运行在 **DrawScope** 作用域内。

## Canvas 组件

在指定区域内执行画布绘制。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| modifier <Badge text="必需" type="warn"/> | 尺寸策略，**必须指定尺寸** | Modifier |
| contentDescription <Badge text="非必需" type="warn"/> | 无障碍服务使用的描述文本（仅在带该参数的重载中提供，且为必填） | String |
| onDraw <Badge text="必需" type="warn"/> | 绘制逻辑 | DrawScope.() -> Unit |

:::: warning 使用限制
- `modifier` 必须指定尺寸（`Modifier.size()`、`Modifier.fillMaxSize()`、`ColumnScope.weight()` 等）；父容器为包裹内容时只能使用精确尺寸。
- `onDraw` 在**绘制阶段**执行，其中不能调用 `@Composable` 函数，否则会在运行时抛异常。
::::

**示例**

```kotlin
Canvas(modifier = Modifier.size(200.dp)) {
    drawRect(color = Color.Red)
    drawLine(
        color = Color.Blue,
        start = Offset(0f, 0f),
        end = Offset(size.width, size.height),
        strokeWidth = 4f
    )
}
```

## Canvas 文本绘制

`drawText` 的 `topLeft` 为文本框左上角坐标（单位 px），传 `Offset.Zero` 即从画布左上角开始绘制。需要按字母基线定位（如坐标轴刻度）时，可使用实验接口 `drawTextAtBaseline` 并标注 `@OptIn(ExperimentalTextApi::class)`。

从 Compose Multiplatform 迁移时，将 `androidx.compose.ui.text` 下的 `drawText`、`rememberTextMeasurer`、`TextStyle` 替换为 `com.tencent.kuikly.compose.ui.text` 同名导入即可：

```kotlin
@Composable
fun ChartLabels(labels: List<String>, style: TextStyle) {
    val tm = rememberTextMeasurer()
    val layouts = remember(tm, labels, style) { labels.map { tm.measure(it, style) } }
    Canvas(Modifier.fillMaxWidth().height(48.dp)) {
        layouts.forEachIndexed { i, layout ->
            val centerX = (i + 0.5f) * size.width / layouts.size
            drawText(layout, topLeft = Offset(centerX - layout.size.width / 2f, 0f))
        }
    }
}
```

`measure` 支持在绘制前调用。`TextMeasurer` 默认缓存最近 8 个 `(text, style)` 的测量结果（可通过 `rememberTextMeasurer(cacheSize = …)` 调整），未命中缓存时会发起同步跨端测量。动画或高频重绘场景应在 `remember` 中预先测量，避免在 `Canvas` 绘制回调内逐帧批量调用 `measure`：

```kotlin
// 不推荐：标签数量超过缓存容量时，每帧都会触发同步跨端测量
Canvas(Modifier.fillMaxSize()) {
    labels.forEachIndexed { i, label ->
        val layout = tm.measure(label, style)
        drawText(layout, topLeft = Offset(i * 40.dp.toPx(), 0f))
    }
}
```

| 与 CMP 的差异 | Kuikly 行为 |
| --- | --- |
| 文本与换行 | 仅支持 `String`（无 `AnnotatedString` 重载）。支持 `\n` / `\r\n` 硬换行，不支持按宽度自动折行（`softWrap`）。 |
| 测量结果 | `measure` 返回 `CanvasTextLayoutResult`（显式声明了 `TextLayoutResult` 类型处需同步修改），提供 `size`、`firstBaseline`、`lastBaseline`、`lineCount` 与 `getLine*()` 行级查询。多行文本的行高与基线取自第一个非空行，所有行等高。左对齐时，其余行的宽度在首次读取 `size` 等需要行宽的属性时才同步测量，请在 `remember` 中读取 `size`，不要留到绘制回调里。 |
| 样式 | 支持 `color`、`fontSize`、`fontFamily`、`fontStyle`、`fontWeight`、`textAlign`。字重分档与 `Text` 组件一致（如 `W100` 映射为 `300`，`W800`/`W900` 映射为 `700`）。 |
| 字号 | 默认 `15.dp`；显式 `sp` 仅按 `density` 换算，不乘 `fontScale`。 |
| 对齐 | `drawText` 在多行文本块宽度内按 `textAlign` 对齐各行；`drawTextAtBaseline` 以 `origin.x` 作为左、中、右锚点（`Start`/`End` 按从左到右处理）。`drawTextAtBaseline` 不做测量，多行时每行基线比上一行低一个字号，比 `drawText` 的行距更紧，多行文本请用 `drawText`。 |
| 排版与绘制 | 不支持 RTL、`overflow`、`maxLines`、`size`、`brush`、`blendMode`；描边支持 `width`、`cap`、`dashPathEffect`。 |

下图为四端基线对照的实测效果（左列按 `topLeft` 绘制，右列按 `drawTextAtBaseline` 绘制；蓝框为测量出的行框，红线为基线）：

| Android | iOS |
| --- | --- |
| ![Android 基线对照](./img/canvas-text-android.png) | ![iOS 基线对照](./img/canvas-text-ios.png) |

| HarmonyOS | H5 |
| --- | --- |
| ![HarmonyOS 基线对照](./img/canvas-text-ohos.png) | ![H5 基线对照](./img/canvas-text-h5.png) |

## 绘制 Modifier

:::: warning 生效范围
`Modifier.drawBehind` 仅在 `Canvas` 组件上生效。
::::

### Modifier.drawBehind

在组件内容**背后**绘制。

| 参数 | 描述 | 类型 |
| -- | -- | -- |
| onDraw | 绘制逻辑 | DrawScope.() -> Unit |

## DrawScope

绘制作用域，提供当前绘制环境信息与绘制方法。

**环境信息**

| 属性 | 描述 | 类型 |
| -- | -- | -- |
| `size` | 当前绘制区域尺寸 | Size |
| `center` | 当前绘制区域中心点 | Offset |
| `layoutDirection` | 布局方向 | LayoutDirection |
| `drawContext` | 绘制上下文 | DrawContext |

**变换与裁剪**

| 方法 | 说明 |
| -- | -- |
| `inset` | 收缩绘制区域 |
| `translate` | 平移 |
| `rotate` / `rotateRad` | 旋转（角度 / 弧度） |
| `scale` | 缩放 |
| `clipRect` / `clipPath` | 按矩形 / 路径裁剪 |
| `withTransform` | 组合多个变换 |
| `drawIntoCanvas` | 直接操作底层 `Canvas` |

**绘制方法**

| 方法 | 说明 |
| -- | -- |
| `drawLine` | 绘制线段（支持 `Color` 与 `Brush` 两个重载） |
| `drawRect` | 绘制矩形（支持 `Color` 与 `Brush` 两个重载） |
| `drawRoundRect` | 绘制圆角矩形 |
| `drawCircle` | 绘制圆 |
| `drawOval` | 绘制椭圆 |
| `drawArc` | 绘制圆弧 |
| `drawPath` | 按 `Path` 绘制 |
| `drawPoints` | 绘制点集 |
| `drawOutline` | 按 `Outline` 绘制 |
| `drawText` | 按文本框左上角绘制文本 |

## 径向渐变 Brush <Badge text="2.34.0 及以上支持" type="warn"/>

`Brush.radialGradient` 提供两种重载（`List<Color>` 与 `vararg Pair<Float, Color>`），
可用于 `DrawScope` 图形的填充与 `Stroke` 描边（`drawRect` / `drawCircle` / `drawPath` / `drawLine` 等），2.34.0 起全平台支持：

```kotlin
Canvas(Modifier.size(200.dp)) {
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color.Yellow,
            1f to Color.Red,
            center = center,
            radius = size.minDimension / 2
        ),
        radius = size.minDimension / 2,
        center = center
    )
}
```

`center` 默认取绘制区域中心，`radius` 默认取圆心到绘制区域最远角的距离。

::: warning 生效范围
- 仅 `TileMode.Clamp` 生效；`Repeated` / `Mirror` / `Decal` 暂不映射到渲染层。
- 仅支持 Canvas 图形绘制；`Modifier.background` 与文本样式（`TextStyle` / `SpanStyle`）暂不支持径向渐变，会退化为首个颜色。
:::

:::: warning 与标准 Compose 的差异
- `pathEffect` 仅支持 `PathEffect.dashPathEffect(intervals, phase)`，`cornerPathEffect`、`chainPathEffect`、`stampedPathEffect` 无对应实现。
- `phase` 传入后被忽略，不报错。CMP 中常见的"蚂蚁线"写法在 Kuikly 上编译通过，但虚线静止，也没有等价的替代写法：

```kotlin
// CMP 里常见的蚂蚁线写法，在 Kuikly 上 phase 不生效，虚线不会动
val phase by rememberInfiniteTransition().animateFloat(
    initialValue = 0f,
    targetValue = 20f,
    animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing))
)
Canvas(Modifier.fillMaxWidth().height(2.dp)) {
    drawLine(
        color = Color.Gray,
        start = Offset.Zero,
        end = Offset(size.width, 0f),
        strokeWidth = 2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), phase)
    )
}
```

- `intervals` 必须是偶数个（≥ 2）非负数，且不全为 0，否则抛 `IllegalArgumentException`。
- `Brush.radialGradient` 未传 `radius`（默认 `Float.POSITIVE_INFINITY`）时取圆心到绘制区域最远角的距离（对齐 CSS `farthest-corner`），而非标准 Compose 的 `size.minDimension / 2`。
- `colorFilter`、`blendMode` 仍未开放，依赖它们的绘制逻辑需改用其他方式实现。
::::

:::: warning Path 行为变更（2.34.0 及以上）
升级到 2.34.0 后，以下与 `Path` 相关的页面表现会发生变化：

- **带曲线的自定义 `Shape` 点击区域收紧，`Path.getBounds()` 变小**：此前含贝塞尔曲线的路径，算出的边界比实际画出来的图形大一圈，空白边缘也能点中；升级后边界贴合曲线轮廓，点击区域收紧到图形本身。
- **`Path.translate()` 之后用 `relative*` 继续画，位置会变**：此前平移路径后接着画相对线段/曲线，新画的部分仍出现在平移前的位置；升级后会跟着一起平移。
- **一条 `Path` 画多段独立图形时，`close()` 之后继续画的起点会变**：此前第二段、第三段闭合后接着画，会从第一段的起点连出来；升级后从当前这一段的起点连出来。
- **`addRect` / `addRoundRect` / `addOval` / `addArc` / `addPath` 之后直接连线，起点会变**：此前添加完这些图形后不调 `moveTo` 直接继续画，会从添加前的老位置连出来；升级后不再跳回老位置，而是从刚添加的图形上连出来（这类方法只用于添加独立图形，Compose 未规定其后的起笔点，继续画其它线段前请显式调 `moveTo`）。
::::
