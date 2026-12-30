# 地球盲盒 · 安卓版（Earth Roulette Android）

把网页版《地球盲盒》的单文件 HTML 原样套进一个极简安卓壳（WebView），做成可安装、离线可玩的 APK。界面、地球渲染、数据 100% 来自 HTML 本体，壳只负责：全屏加载、深浅色适配、外链跳转、返回键。

- 网页版项目（HTML 来源）：https://github.com/Yao9888/earth-roulette （releases 里有可运行的 `EarthBox.html`）
- 包名：`com.earth.roulette`，应用名「地球盲盒」，minSdk 24 / targetSdk 34
- 当前版本：32.4（versionCode 36），对应网页版 V32。用户已真机实测「移植堪称完美」

> **本仓库不存 `EarthBox.html` 本体**（约 15MB，贴图数据全内嵌，且网页版一直在迭代）。构建前按下面流程从网页版 releases 下载最新版放入 assets 即可，这样安卓版永远跟最新网页版走，不重复塞大文件。

## HTML 更新后转 APK（完整流程，约几分钟）

1. **下载新 HTML**：到 https://github.com/Yao9888/earth-roulette/releases 下载最新版，解压得到 `EarthBox.html`，放到 `app/src/main/assets/EarthBox.html`（覆盖旧的）。缺这个文件时 `build.sh` 会直接报错提示，不会出坏包。
2. **重打分类按钮排版补丁（重要）**：32.4 对 HTML 原生移动端规则改过一处——国家人文知识系统 8 个分类按钮由 4 列折行改 2 列整齐网格。换新版 HTML 后若网页版还没合并这个修法，需要在新 HTML 的移动端媒体查询里把对应规则改成：
   ```css
   #countryCategories{padding:12px 16px;gap:8px;grid-template-columns:repeat(2,minmax(0,1fr))}
   #countryCategories button{display:flex;align-items:center;justify-content:flex-start;height:48px;min-height:48px;padding:0 16px;font-size:14px;line-height:1.25;letter-spacing:0;text-align:left;white-space:nowrap;overflow:hidden;border-radius:14px}
   ```
   （规格：2 列×4 行等宽、48px 高、14px 字、16px 内边距、8px 间距、单行不折、编号名称左对齐。白天模式同规格已写在 `light.css` 里，不用重复改。）
3. **改版本号**：编辑 `build.sh` 里 aapt2 link 的 `--version-code` 和 `--version-name`。规则：versionName 跟网页版走（如网页 V33 → 安卓 `33.0`，壳内小修递增小数位 `33.1`、`33.2`…）；versionCode 每次发布必须 +1 且永不回退（安卓靠它判断覆盖升级），包名永远不变，这样新版能覆盖安装、足迹数据（localStorage）不丢。
4. **构建**：`./build.sh`。手工流水线无 Gradle：aapt2 编译/链接资源 → javac → d8 转 dex → 合并 → zipalign → 签名。产物 `earth-roulette.apk` 在仓库根目录。图标 PNG 由 `build.sh` 自动从 `icons-base64/` 还原（图标以 base64 文本入库，仓库里没有二进制文件）。
   - 工具链：需要 JDK 17 + Android build-tools 34 + android-34 平台。默认找同级目录 `../xiaokou-changkai/tools/`（含 `jdk/` 与 `android-sdk/`）；换机器时设环境变量 `TOOLS=/path/to/tools` 指向含 `jdk/`、`android-sdk/` 的目录即可。
5. **签名与 keystore 保管**：`build.sh` 用仓库根目录 `debug.keystore` 签名（不存在会自动生成一个 debug 签名）。**keystore 不入库**（已在 `.gitignore`）。注意：覆盖安装要求新旧 APK 同签名——换了 keystore 就装不上旧版（须卸载重装，足迹会丢）。所以当前这份 keystore 必须由项目主人自己备份保管（本地在构建机 `~/workspace/earth-roulette-apk/debug.keystore`），不要丢、不要上传公开仓库。
6. **真机测试清单**（小米等真机逐项过）：
   - 地球拖动旋转 / 双指缩放帧率，标点、随机下一站正常
   - 点 B站 Vlog 跳 B站 App 播放/搜索页；点 YouTube 跳 YouTube App；维基等资料链接走浏览器且能返回
   - 系统白天模式：纯白苹果风、无灰边、按钮等大对齐；开着 App 切黑夜/白天实时变色且不跳回初始城市；黑夜与网页原版一致
   - 国家人文弹窗 8 分类按钮深浅色都 2 列整齐单行
   - 返回键先关面板、不误退；标足迹后杀进程重开还在；覆盖安装后足迹还在
   - 桌面图标：深色星空底 + 北极视角地球 + 薄荷绿光圈

## 深浅色适配原理（light.css 注入）

- 壳在 `MainActivity.applyTheme()` 判断系统 `uiMode`：**黑夜完全不注入**，沿用 HTML 原深蓝星空配色；**白天注入 `assets/light.css`** 作为覆盖样式（给 `<html>` 加 `earth-light` 类 + 插入 id 为 `earth-light-css` 的 style 节点），状态栏/导航栏同步纯白。
- Manifest 声明 `configChanges=...|uiMode`，系统切换深浅色时走 `onConfigurationChanged` 直接换主题，不重建 Activity、不丢当前城市和足迹。
- 白天设计标准（用户逐条定的，别改回去）：纯白底无左右灰边、内容居中限宽左右 20px 边距、8pt 间距、控件统一 44px 高、卡片 18px 圆角；柔和立体——卡片大半径柔影浮起、纯白页/极浅灰卡/嵌套白三层、按钮微浮起按下沉降；地球顶部高光+底部内阴影+底部柔影+薄荷绿大气光晕，像实物球悬浮；**地图标点与「随机下一站」保持原薄荷绿 `#72efd6`、点亮足迹金色**，与深色一致，苹果蓝只给文字链接；全屏/点亮足迹/转动方式/回到目的地 2×2 等宽等高网格。
- **新 HTML 有新组件时**：白天模式打开新界面看一遍，漏网的深色块在 `light.css` 里补对应选择器（照现有写法，颜色用文件里已有的变量/色值），深色不用动。

## 外链跳转逻辑（MainActivity.handleUrl / openExternal）

外链绝不进 WebView（否则回不来），`shouldOverrideUrlLoading` 全拦截，只有 `file:///android_asset/`、`about:`、`data:`、`blob:` 放行给页面本身。

- **B站**（bilibili.com / b23.tv）：先包名定向 Intent 唤起 B站 App `tv.danmaku.bili`（最稳，视频/搜索页直达）→ 失败试 `bilibili://video/BV号` 或 `bilibili://search?keyword=` → 再失败回退系统浏览器。
- **YouTube**（youtube.com / youtu.be）：先包名定向 `com.google.android.youtube` → 失败试 `vnd.youtube:视频ID` → 回退浏览器。
- 其他链接（维基、世界银行等）直接走系统浏览器；无可打开的应用时 Toast 提示。
- Manifest 里 `<queries>` 已声明两 App 包名与 scheme（安卓 11+ 包可见性要求，删了定向 Intent 就查不到 App）。

## 壳的其他适配

- JavaScript / DOM Storage 开（足迹存 localStorage，覆盖安装保留；卸载会丢，HTML 自带导入/导出可备份）
- WebGL 硬件加速开；关 WebView 自带缩放、滚动条、下拉过滚，防与地球手势打架（拖动旋转/双指缩放是 HTML 为触摸写的，直接继承）
- 返回键：先问页面钩子 `window.__earthBack()` 关面板 → WebView 后退 → 退出
- 旋转不重建（configChanges），`onSaveInstanceState` 保存 WebView 状态

## 仓库结构

```
build.sh                  构建脚本（改版本号在这里）
app/src/main/
  AndroidManifest.xml     包名/权限/queries/深浅色 configChanges
  java/com/earth/roulette/MainActivity.java   壳全部逻辑（单文件）
  assets/light.css        白天模式覆盖样式（黑夜不注入）
  assets/EarthBox.html    ← 不入库，构建前从网页版 releases 下载放这里
  res/                    图标目录（PNG 构建时由 icons-base64 还原）
icons-base64/             图标各密度 PNG 的 base64 文本
```

## 版本记录

- 32.0：首版 WebView 壳（对应 HTML V32），B站/YouTube 跳转、返回键、足迹保留
- 32.1：系统深浅色适配，白天注入 light.css 苹果简约风，实时跟随不重建
- 32.2：白天重构——纯白无灰边、按钮等宽等高、标点与主按钮恢复薄荷绿
- 32.3：白天柔和立体（卡片浮起、地球悬浮、主按钮渐变投影）+ 新图标（深色底北极地球绿光圈）
- 32.4：国家人文 8 分类按钮深浅色一起修排版（2 列网格，见上文补丁规格）
