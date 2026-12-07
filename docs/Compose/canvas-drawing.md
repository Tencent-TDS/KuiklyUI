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

:::: warning 当前支持范围
Kuikly 的 `DrawScope` 绘制方法当前**未开放** `pathEffect`、`colorFilter`、`blendMode` 参数（源码中对应参数处于注释状态）。依赖描边特效、颜色滤镜或混合模式的绘制逻辑需要改用其他方式实现。
::::

:::: warning Path 行为变更（2.34.0 及以上）
2.34.0 之前，`Path` 在含贝塞尔曲线、平移或多段路径时存在以下计算偏差，升级后行为会变化：

- **曲线包围盒偏大**：此前 `Path.getBounds()` 直接把贝塞尔曲线的**控制点**算进包围盒，而控制点通常在曲线外侧，导致结果比实际图形大一圈。2.34.0 起按曲线真实轮廓计算，返回值会变小；用曲线实现的自定义 `Shape`，其可点击区域也会相应收紧到图形本身。
- **`translate()` 后相对绘制位置不对**：此前 `Path.translate()` 只平移已画好的部分，**当前画笔还留在平移前的位置**，继续调用 `relativeLineTo` 等相对坐标方法会画偏。2.34.0 起画笔随路径一起平移，后续相对绘制的位置会变化。
- **多段路径 `close()` 后起点回错**：一条 `Path` 里多次 `moveTo` 画多段独立图形时，此前 `close()` 会把画笔拉回**第一段**的起点，导致紧接着画的下一段从错误位置出发。2.34.0 起回到**当前这一段**的起点。
::::
