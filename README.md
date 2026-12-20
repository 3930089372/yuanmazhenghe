# 源码整合工具（原生 Kotlin 版）

把手机里的 zip 源码包或文件夹目录整合为一个 AI 易读的 Markdown 文件：目录树 + 文件清单（含跳过原因）+ 每个文本文件的完整源码（代码块带语言标识）。

- App 名：源码整合工具，包名 `com.xiaobai.yuanmazhenghe`，版本 1.0（versionCode 7）
- 输出目录：`/storage/emulated/0/Download/yuanmazhenghe/`（不存在自动新建）
- 输出文件：`<zip名或文件夹名>_整合.md`，重名自动加序号，不覆盖

## v7 整合页修复 + 蓝白企业 UI（当前版）

- 修复「整合页面访问不了」：玻璃导航 LaunchedEffect 闭包捕获了首次组合的
  selected=0，切到历史/说明后再点整合（index 0）时 onSelect 永不回调。
  改用 rememberUpdatedState 读最新 selected/onSelect；另加页面异常兜底
  （中文提示 + 重试，不白屏）。
- UI 改蓝白企业风：深蓝强调 #0A4DA1、浅蓝灰底、白色卡片（圆角 16 +
  浅蓝描边 + 蓝色标题竖条）、企业圆角按钮、深海军蓝日志面板。
  液态玻璃结构/透镜拖动/弹簧不变，仅 tint 与选中色调蓝白；
  横屏/平板右侧竖排玻璃栏保留。

## v6 原生 Kotlin 重写

H5/WebView 版液态玻璃效果不佳，用户要求改原生。当前版为
**Kotlin + Jetpack Compose**（`android/`），液态玻璃用 **Kyant Backdrop 1.0.6**
真折射（源码内置 `com.kyant.*`，Apache-2.0，许可在 assets/licenses），
底部悬浮玻璃胶囊导航按 Kyant 官方 LiquidBottomTabs 三层结构实现
（容器折射/录制层/透镜气泡，拖动跟手、松手吸附、弹簧回弹、按压放大），
视觉按酷安风（浅底光晕、白卡、绿强调），横屏/平板宽屏导航竖排贴右侧
（微信 iPhone Duo 式）、内容双栏。整合引擎仍为纯 Java `MergeEngine`，
功能与旧版一致（zip/文件夹、SAF 选择、检查路径、选项、进度日志、
结果复制、历史、说明、所有文件访问权限引导）。

构建：`./build.sh`（Gradle 打包签名；签名用工程外 `../geshi-huan/signing/`
固定证书，源码包不含 keystore/密码，证书缺失构建直接失败）。
`uniapp/` 为旧版 uni-app 工程，仅保留备查，不再参与打包；
旧 WebView 壳备份在 `legacy-webview/`。

---

以下为旧版（uni-app + WebView 壳，versionCode ≤5）说明，保留备查：


把手机里的 zip 源码包或文件夹目录整合为一个 AI 易读的 Markdown 文件：目录树 + 文件清单（含跳过原因）+ 每个文本文件的完整源码（代码块带语言标识）。

- App 名：源码整合工具，包名 `com.xiaobai.yuanmazhenghe`，版本 1.0
- 输出目录：`/storage/emulated/0/Download/yuanmazhenghe/`（不存在自动新建）
- 输出文件：`<zip名或文件夹名>_整合.md`，重名自动加序号，不覆盖

## 架构（重要说明）

本环境没有 HBuilderX，**不是 DCloud 云打包**。实际做法：

1. `uniapp/`：uni-app Vue 3 工程，UI 组件库为 **Wot Design Uni 1.14.0**（easycom 引入 wd-button / wd-input / wd-card / wd-cell / wd-switch / wd-slider / wd-progress / wd-tag 等）。
2. `npm run build:h5` 把 uni-app 构建为 H5（`base: './'` 相对路径）。
3. `android/`：安卓 WebView 壳工程，H5 产物放入 `app/src/main/assets/www/`，通过 JS Bridge（`window.NativeBridge`）暴露原生能力：所有文件访问权限检查/跳转授权、SAF 选择 zip、路径检查、复制文本、后台线程整合 + 进度回调。
4. 整合引擎 `MergeEngine.java` 为纯 Java（不依赖 Android API），在原生后台线程运行，大 zip 不卡 UI。

## 功能

- 输入 zip 路径（带常用目录提示）或点「选择文件」用系统文件选择器选 zip（能解析真实路径用真实路径，否则复制到缓存处理）
- 选项：排除依赖/构建目录（.git、node_modules、build、.gradle、__pycache__ 等）、清单是否包含跳过文件、单文件大小上限（64KB–4MB，默认 1MB）
- 进度条 + 日志、结果路径一键复制、历史记录（本地存储最近 10 次，可点选回填路径）
- 文本判定：二进制扩展名 + 内容嗅探（NUL/控制字符）；编码 UTF-8 优先、失败回退 GBK；zip 文件名 UTF-8 乱码时回退 GBK
- 源码内含 ``` 时自动加长代码围栏

## 权限

按路径读取 zip、写入 `Download/yuanmazhenghe` 需要「所有文件访问」权限（`MANAGE_EXTERNAL_STORAGE`）。App 内有权限检查和「去授权」跳转按钮；没权限时整合会被拦截并给出中文提示。

## 构建

```bash
./build.sh          # 构建 H5 + 打包 APK
SKIP_H5=1 ./build.sh  # 复用已有 H5 产物只打包
```

前置：Node/npm（uniapp 目录先 `npm install`）、JDK 21、Android SDK、Gradle。
签名使用工程外的固定证书（`../geshi-huan/signing/`），源码包不含 keystore 和密码；证书缺失时构建直接失败，不会生成新证书。

## 验证情况

- 整合引擎已在 JVM 上用自制测试 zip 验证（多层目录、多语言源码、含 ``` 文件、GBK 文件、二进制文件、node_modules/.git、超限文件、伪装成 .txt 的二进制）：统计、目录树、清单跳过原因、源码完整性、重名加序号均正确。
- APK 已核对包名/版本与签名指纹。
- 未真机验证（本环境无 KVM 模拟器）：WebView 渲染、权限跳转、SAF 选择需在真机确认。

## v1.0 (versionCode 2) 白屏修复

首版用 `file:///android_asset/www/index.html` 加载 H5，真机白屏。根因：uni-app H5 产物是
`<script type="module" crossorigin>` + 动态 `import()` chunk，ES module 在 file:// 下
（opaque origin）被 CORS 拦截，主 JS 未执行。修复：WebView 以
`https://appassets.androidplatform.net/assets/www/index.html` 加载，
`shouldInterceptRequest` 从 assets 供资源（正确 MIME + CORS 头，等效 WebViewAssetLoader，
无新增依赖）；JS Bridge 不受影响。另加兜底：主框架加载错误或页面脚本 6 秒未渲染时，
显示中文错误提示 + 重试按钮，不再纯白屏。

## v1.0 (versionCode 3) 文件夹整合 + 企业级响应式 UI

- 输入自动识别：.zip 文件走 zip 整合，文件夹路径递归扫描整合；「选择文件夹」
  用 SAF 文档树选择（主存储解析真实路径，解析不出则复制到缓存遍历处理）。
  「检查路径」显示类型（zip/文件夹）与大致文件数。
- 文件夹扫描防护：排除目录不展开（清单记一条）、符号链接目录不跟随、
  已访问真实目录不重复进入（防循环）、不可读目录标注跳过不崩溃、
  输出目录本身不扫；空文件夹生成说明型 Markdown。
- UI 企业级改版：深蓝/灰白配色、单一强调色、编号卡片分组
  （输入源/整合选项/执行与进度/结果/历史记录）、状态标签、空状态、
  深色等宽日志区。响应式：<768px 手机单列，≥768px 平板双栏
  （左输入+选项，右进度/日志/结果/历史），内容最大宽度 1240px；
  pages.json 设 rpxCalcMaxDeviceWidth=480，避免平板上 Wot 组件被 rpx 放大。
  路径与选项草稿实时存本地，横竖屏切换不丢。
- 验证：JVM 文件夹整合测试（多层目录、GBK、二进制、node_modules/.git、
  超限、空文件夹、符号链接环、不可读目录以 nobody 身份运行）+ zip 回归全过。

## v1.0 (versionCode 4) 底部液态玻璃导航

- 新增底部悬浮液态玻璃胶囊导航：整合 / 历史 / 说明三栏，点击与拖动均可切换，
  选中透镜胶囊滑动 + 弹簧回弹（Q 弹），图标为矢量 SVG。
- 组件来源与移植说明见 `NOTICE-liquid-glass.md`：设计参照 GitHub
  graypxl/liquid-glass-vue（MIT）的 glass-nav 与 lime-liquid-glass 导航栏，
  因克隆内容未通过执行风险检查，本工程内按其设计参数移植实现，未复制上游源码。
- 页面分视图：整合（原全部功能）/ 历史（回填跳回整合）/ 说明（用法、输出目录、
  权限、版本）；v-show 切换不丢输入与整合进度。平板上玻璃栏居中限宽 520px，
  内容底部留白 + 安全区适配。

## v1.0 (versionCode 5) 酷安风 UI + 微信 Duo 式液态玻璃重做

- 推翻深蓝企业风：浅色干净底（#f3f6f3 + subtle 绿/蓝/暖光晕供玻璃折射）、
  白色大圆角卡片（24px、柔和阴影）、绿色单一强调色 #079a55（酷安/微信绿
  一带，Wot 主题色同步）、顶部悬浮玻璃标题胶囊 + 权限状态胶囊。
- 底部液态玻璃栏重做：高 64px 胶囊、左右边距 20/底 12（对齐开源酷安
  客户端 c001apk 的 LiquidNavigationBar 参数）、近乎透明玻璃底
  （白 alpha .46→.2 + backdrop blur 22px saturate 200% brightness 1.07）、
  边缘高光描边+内阴影、选中透镜为浅绿玻璃小胶囊（primaryContainer 式）
  自带 blur 6px saturate 220%；图标线性矢量、选中变绿+填充感；
  点击/拖动切换、透镜跟手、松手吸附、弹簧回弹、按压微放大。
- 大屏/横屏（宽 ≥900 且横向）：导航改竖排玻璃胶囊贴右侧（微信 8.0.81
  iPhone Duo 式，竖排圆角 28 对齐 c001apk vertical 参数），内容双栏并
  让出右侧空间；竖屏手机底部横排。切换不丢状态。
- 参考来源与参数提取见 NOTICE-liquid-glass.md（c001apk 为 AGPL，只读
  参数/结构未复制代码；微信无源码，按爱范儿/新浪报道形态实现）。
