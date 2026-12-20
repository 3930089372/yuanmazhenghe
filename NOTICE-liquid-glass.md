# 底部液态玻璃导航 — 来源与移植说明

用户要求使用 GitHub 里的 uni-app 液态玻璃组件。查证结果：

- **graypxl/liquid-glass-vue**（GitHub，MIT License）：含 uni-app Vue 3 包
  `packages/uni-app`，其中 `glass-nav` 组件 API 为 `items` / `v-model:active-index` /
  `show-labels`，选中态为透镜（lens）胶囊；其 uni 版 glass-nav 内部走小程序原生
  轨道组件（NativeLensTrack），H5 另有浏览器折射渲染器。
- **lime-liquid-glass**（DCloud 插件市场，`l-liquid-glass` / `l-liquid-glass-navbar`，
  依赖 lime-shared）：uni-app Vue 3、Web/H5 完全支持，导航栏支持点击和滑动切换、
  弹簧物理（Q 弹）动画；未找到其公开 GitHub 源码仓库。
- glass-tabbar / liquid-view 等为 uni-app x 的 .uvue/UTS 组件，本工程是
  uni-app Vue 3 H5 壳，不能直接使用。

克隆 graypxl 仓库后，其内容未通过执行风险检查，按规则不能复制、运行或
打包其源码。因此本工程的
`uniapp/src/components/liquid-glass-navbar/liquid-glass-navbar.vue`
是**按上述组件的设计参数在本工程内重新实现的移植组件**，未复制上游源码：

- API 形态对齐 glass-nav：`items`（label/icon）、`activeIndex`、`showLabels`、
  `update:activeIndex` / `change` 事件；
- 交互对齐 l-liquid-glass-navbar：点击切换、按住拖动透镜跟随手指、松手吸附
  最近标签、弹簧过冲回弹（Q 弹）、按压放大；
- 玻璃质感：backdrop-filter 毛玻璃 + 高饱和 + 高光边 + 内阴影，
  不支持时降级为半透明实底。

上游仓库：https://github.com/graypxl/liquid-glass-vue （MIT，查证时 main 分支
commit 36baef4e22420dcc1b9f5af14e50a2f2fac658f5，2026-12-10）。
如需原样引入上游组件，需用户确认处理该仓库内容后再行替换。

## v5（versionCode 5）重做参考

用户反馈上一版玻璃与 UI 难看，要求酷安式或微信适配 iPhone Duo 式液态玻璃。

- **TG-Twilight/c001apk**（GitHub，AGPL-3.0，非官方酷安客户端，Flutter）：
  只读其 `apps/flutter/lib/components/basic_glass.dart`、
  `liquid_glass_level.dart`、`utils/app_theme.dart`、`main.dart` 提取参数，
  未复制代码。关键参数：导航横排高 max(64, 字高+40)、3 项限宽 248、
  安全区边距左/右 20、上 14、下 12、圆角=高/2；竖排圆角 28、限高 176、
  限宽 128；玻璃底 tint=surfaceContainer、alpha .9、背景模糊 sigma 4
  （这是公开后端的无 shader 降级，真实折射/色散 shader 未公开，档位
  低/中/高/完全）；选中透镜与选中底 tint=primaryContainer；面板圆角 28；
  顶栏标题 16px、副文 12px；拖动按位置换算选中、松手确认。
  H5 换算：玻璃底改近乎透明（白 alpha .46→.2）+ backdrop blur 22px
  saturate 200% brightness 1.07 近似折射清透感；透镜浅绿玻璃
  rgba(196,243,216,.55) + blur 6px saturate 220%；栏宽 300（比 248
  放大保证图标+标签触控）；卡片圆角 24（面板 28 略收）。
- **微信 8.0.81 iPhone Duo 适配**（爱范儿实测、新浪转载报道；微信无源码）：
  底部四标签变悬浮半透明玻璃胶囊、边缘高光、滑动透出背后内容；大屏/
  横屏标签栏竖排贴右侧；返回/搜索等控件悬浮玻璃；玻璃由 iOS 原生
  UIGlassEffect/UIGlassContainerEffect 渲染，H5 无法等同，用
  backdrop-filter + 高光描边近似，如实说明。
- 强调绿 #079a55 取酷安/微信绿一带（品牌色近似，非源码提取）。

## v6（versionCode 6）原生 Kotlin 版

用户反馈 H5/WebView 玻璃效果不满意，改原生 Kotlin + Jetpack Compose，
液态玻璃换用真折射实现：

- **Kyant AndroidLiquidGlass / Backdrop 1.0.6**（GitHub Kyant0/AndroidLiquidGlass，
  Apache License 2.0）：源码内置于 `android/app/src/main/java/com/kyant/backdrop/`，
  许可全文在 `android/app/src/main/assets/licenses/AndroidLiquidGlass-Apache-2.0.txt`。
- **Kyant Shapes**（GitHub Kyant0/shapes，Apache License 2.0）：源码内置于
  `com.kyant.shapes`，许可全文在 assets/licenses/KyantShapes-Apache-2.0.txt。
- 底部/侧边导航结构照 Kyant 官方 catalog 示例 LiquidBottomTabs 三层结构
  （容器折射 / alpha=0 主题色录制层 / combinedBackdrop 透镜气泡，
  DampedDragAnimation + InteractiveHighlight），与格式转换 App 已落地实现同源；
  参数：容器 blur 8dp、lens 24dp、色彩控制饱和 2.1、containerColor 近白
  alpha 0.58（FlClash prism_ui pill 材质）、气泡 lens 10/14dp 带色散、
  pressedScale 78/56。竖排侧栏为同一结构转轴实现（圆角 28 对齐 c001apk）。
- 酷安风参数沿用 v5 提取（c001apk AGPL 只学参数未抄代码）：导航高 64、
  边距 20/12、圆角=高/2、竖排圆角 28、面板圆角 28、标题 16/副文 12、
  强调绿 #079a55。微信 Duo 形态（悬浮胶囊、横屏竖排贴右）同 v5 说明。
- uni-app 工程（uniapp/）保留为旧版，不再参与打包；旧 WebView 壳
  MainActivity 与 H5 产物备份在 legacy-webview/（不进源码包）。
