# 2.33.0 变更说明

## Part 1 总体说明

2.33.0 在鸿蒙布局与交互、iOS 文本与滚动、跨端渲染稳定性以及 Compose 与构建治理四个方面做了修复与增强：让鸿蒙视图布局与刷新更稳定、iOS 文本测量与滚动行为更贴近原生，并新增 Compose 画布文本能力。具体如下：

- **鸿蒙布局与交互**：修复插入子视图时的直接子节点计数、dialog 列布局与 modal 内容尺寸、渲染视图帧宽像素边界与文本选择资源释放等问题，并让下拉刷新从释放位置开始动画、修复 Compose scroller 复用时回弹状态丢失。
- **iOS 文本与滚动**：字体解析先命中自定义字体处理器、coretext 测量宽度与 textkit 渲染语义对齐；停止滚动 overscroll 时不再误扩 contentInset、wrapper 未挂载时不再重置滚动视图原点，并暴露 `deferredPropKeys` 支持自定义副作用属性。
- **跨端文本与内存**：text-area 占位符行高与输入文本对齐（Android/iOS/Web），H5 单行文本首次测量后换行修复并优先使用 system-ui 字体栈；修复图片占位属性误添加与 Android setTimeout 长时内存泄漏。
- **Compose 与构建治理**：Compose 新增 canvas 文本绘制；gradle 依赖从腾讯镜像解析 Maven Central 与插件门户、兼容 Gradle 6.8 以下跳过 dependencyResolutionManagement，并对齐鸿蒙 target 矩阵与 Android 发布配置。

历史提交可见 [2.32.0...2.33.0](https://github.com/Tencent-TDS/KuiklyUI/compare/2.32.0...2.33.0)，完整条目见下方 Part 2。

---

## Part 2 变更汇总

### Android

- fix(android): long duration setTimeout memory leak · [#1944](https://github.com/Tencent-TDS/KuiklyUI/pull/1944)

### iOS

- fix(ios): avoid resetting scroll view origin when wrapper is not attached · [#1904](https://github.com/Tencent-TDS/KuiklyUI/pull/1904)
- fix(iOS): 为 p_configureAppearance: 补充 iOS 13 可用性注解消除 · [#1894](https://github.com/Tencent-TDS/KuiklyUI/pull/1894)
- fix(ios): resolve custom font handler before font name lookup · [#1907](https://github.com/Tencent-TDS/KuiklyUI/pull/1907)
- fix(ios): align coretext measure width with textkit rendering semantics · [#1918](https://github.com/Tencent-TDS/KuiklyUI/pull/1918)
- feat(ios): expose deferredPropKeys on TurboDisplayConfig for custom side-effect props · [#1921](https://github.com/Tencent-TDS/KuiklyUI/pull/1921)
- fix(ios): stop expanding contentInset on scroll overscroll · [#1908](https://github.com/Tencent-TDS/KuiklyUI/pull/1908)

### 鸿蒙

- fix(ohos): count direct children when inserting a subview · [#1903](https://github.com/Tencent-TDS/KuiklyUI/pull/1903)
- Revert: fix(ohos): commit avoid draw-time typography relayout corruption (#1835) · [#1906](https://github.com/Tencent-TDS/KuiklyUI/pull/1906)
- fix(ohos): clean up text selection resources in OnDestroy · [#1916](https://github.com/Tencent-TDS/KuiklyUI/pull/1916)
- fix(ohos): set NODE_ID for V1 forward ArkTS custom view wrapper · [#1914](https://github.com/Tencent-TDS/KuiklyUI/pull/1914)
- fix(ohos): preserve bounce state during Compose scroller reuse · [#1919](https://github.com/Tencent-TDS/KuiklyUI/pull/1919)
- fix(ohos): animate pull-to-refresh from release position · [#1922](https://github.com/Tencent-TDS/KuiklyUI/pull/1922)
- fix(ohos): keep render view frame width at exact pixel boundary · [#1928](https://github.com/Tencent-TDS/KuiklyUI/pull/1928)
- fix(ohos): keep modal content in dialog wrapper layout · [#1934](https://github.com/Tencent-TDS/KuiklyUI/pull/1934)
- fix(ohos): keep dialog column layout size aligned with the dialog · [#1943](https://github.com/Tencent-TDS/KuiklyUI/pull/1943)

### Compose

- fix(compose): smart sticky header position cache with auto-invalidation · [#1909](https://github.com/Tencent-TDS/KuiklyUI/pull/1909)
- feat: compose canvas text · [#1938](https://github.com/Tencent-TDS/KuiklyUI/pull/1938)

### H5

- fix(h5): single-line Text wraps after first canvas measurement; prefer system-ui in host font stack · [#1926](https://github.com/Tencent-TDS/KuiklyUI/pull/1926)

### 跨端

- fix(core): stop clearPlaceholder from adding a placeholder prop to images without one · [#1912](https://github.com/Tencent-TDS/KuiklyUI/pull/1912)

### 多端

- fix(text-area): align placeholder with input text line height · [#1913](https://github.com/Tencent-TDS/KuiklyUI/pull/1913)

### 其他

- Chore: update buildsrc repositories · [#1905](https://github.com/Tencent-TDS/KuiklyUI/pull/1905)
- fix(gradle): resolve Maven Central and the plugin portal from Tencent mirrors · [#1910](https://github.com/Tencent-TDS/KuiklyUI/pull/1910)
- fix(gradle): skip dependencyResolutionManagement on Gradle older than 6.8 · [#1911](https://github.com/Tencent-TDS/KuiklyUI/pull/1911)
- fix(build): align OHOS target matrix and Android release publication · [#1902](https://github.com/Tencent-TDS/KuiklyUI/pull/1902)
- chore(docs): add kuikly&Rhino-Bird docs · [#1929](https://github.com/Tencent-TDS/KuiklyUI/pull/1929)
- docs(perf): 补充 iOS framework 包体积构成与评估口径 · [#1932](https://github.com/Tencent-TDS/KuiklyUI/pull/1932)

---

## Part 3 破坏性变更

本版无业务可感知的破坏性变更。
