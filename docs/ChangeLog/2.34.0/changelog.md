# 2.34.0 变更说明

## Part 1 总体说明

2.34.0 以稳定性修复为主，修正了文本渲染与测量、列表与滚动方面的一批问题，并修复手势页面销毁导致的崩溃。具体如下：

- **文本渲染与测量**：修复鸿蒙 6.0 上富文本重复排版导致的崩溃、iOS CoreText 测量丢失 kern 与首行缩进的问题，并避免 Compose 自动换行覆盖文本溢出模式。
- **列表与滚动稳定性**：修复无动画调用 setContentOffset 出现空白帧、Android Pager 在末页关闭滚动时跳回第一页，以及 Compose 懒加载列表 item 收缩时滚动偏移错位的问题。
- **手势交互**：修复 Compose 点击手势页面销毁时互斥锁解锁导致的崩溃。

历史提交可见 [2.33.1...2.34.0](https://github.com/Tencent-TDS/KuiklyUI/compare/2.33.1...2.34.0)，完整条目见下方 Part 2。

---

## Part 2 变更汇总

### Android

- fix(android): prevent Pager jump to 0 when disabling scroll on last page with bounce · [#1957](https://github.com/Tencent-TDS/KuiklyUI/pull/1957)

### iOS

- fix(ios): preserve kern and firstLineHeadIndent in coretext measure width · [#1956](https://github.com/Tencent-TDS/KuiklyUI/pull/1956)

### 鸿蒙

- fix(ohos): avoid redundant TypographyLayout re-layout crash on OHOS 6.0 · [#1954](https://github.com/Tencent-TDS/KuiklyUI/pull/1954)

### Compose

- fix(compose): avoid mutex unlock crash when a tap gesture page is destroyed · [#1955](https://github.com/Tencent-TDS/KuiklyUI/pull/1955)
- fix(compose): stop applySoftWrap from overwriting text overflow mode · [#1959](https://github.com/Tencent-TDS/KuiklyUI/pull/1959)
- fix(compose): realign scroll offset when lazy list items shrink · [#1960](https://github.com/Tencent-TDS/KuiklyUI/pull/1960)

### 跨端

- fix: call setContentOffset without animation appears a blank frame · [#1951](https://github.com/Tencent-TDS/KuiklyUI/pull/1951)

### 其他

- docs(compose): clarify that the font scale and host display metrics switches apply to Compose · [#1824](https://github.com/Tencent-TDS/KuiklyUI/pull/1824)

---

## Part 3 破坏性变更

本版无业务可感知的破坏性变更。
