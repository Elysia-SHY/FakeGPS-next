# 源码构建与测试

[返回 README](../README.md) · [使用与排查](guide.md)

以下命令构建当前检出的源码，产物不一定与 Releases 当前的 APK 版本相同。

## 环境

- JDK 17。
- Android SDK Platform 34。可用 Android Studio 的 SDK Manager 安装并同步工程。
- 项目自带 Gradle Wrapper，使用仓库中的版本。首次构建需要访问项目配置的依赖仓库。

可以在 Android Studio 中打开仓库根目录，也可以在根目录运行命令。Android Studio 的 Gradle JDK 和终端选用的 Java 建议保持一致。

## 构建与回归

Windows PowerShell：

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest :backdrop:testDebugUnitTest
```

macOS / Linux：

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest :backdrop:testDebugUnitTest
```

调试 APK 产物在 `app/build/outputs/apk/debug/`，单元测试报告分别在两个模块的 `build/reports/tests/testDebugUnitTest/`。调试 APK 使用独立应用 ID，与正式安装包的数据分开，适合做本地测试。发布版本以仓库 [Releases](https://github.com/Elysia-SHY/FakeGPS-next/releases) 为准。

想试用接近正式版的构建，运行 `:app:assemblePreview`。Preview 使用独立应用 ID，可与正式版并存，不读取正式版的数据。

按 v2.7.0 发布流程，`:app:assembleRelease` 生成**未签名 APK**。GitHub Actions 只构建和检查未签名候选，不保存发布私钥；正式签名独立进行。不要把 CI 候选当作可安装的正式版。

## 从哪里改起

| 目录 | 职责 |
| --- | --- |
| [app/src/main/java/com/mockrun/app/feature](../app/src/main/java/com/mockrun/app/feature) | 地图、路线库、轨迹录制、设置页面 |
| [app/src/main/java/com/mockrun/app/ui](../app/src/main/java/com/mockrun/app/ui) | 导航、共享组件和 ViewModel |
| [app/src/main/java/com/mockrun/app/core/data](../app/src/main/java/com/mockrun/app/core/data) | GPX 解析和写入、数据库与仓储 |
| [app/src/test](../app/src/test) | JVM 与 Robolectric 测试 |
| [backdrop](../backdrop) | 共享背景与玻璃材质模块，见[上游署名](../backdrop/NOTICE.md) |
| [gradle/libs.versions.toml](../gradle/libs.versions.toml) | 构建插件和依赖版本 |

## 修改后的验收重点

- **GPX**：用合成坐标覆盖单段、多段、独立地标、无效坐标与导入取消。检查只有选中的段入库；同名路线分享不覆盖早先生成的文件。
- **路线草稿**：先创建未保存航点，再尝试载入、导入和清空。检查取消、替换、单次恢复，以及编辑后再次恢复的确认。
- **轨迹**：检查读取和转换失败不会删除原始记录；离开录制页后完成的转换不会覆盖另一个草稿。
- **界面**：切换深浅色，试大字体和横屏；检查底栏取消、方向反转、键盘操作和抽屉拖拽。对航点图标的调整须保留锚点、编号和首尾颜色。

自动化测试覆盖数据和多种布局，不替代实体机上的触感、定位权限和长时间录制检查。新增测试夹具请用合成数据。报告构建问题时可提供任务名和最短相关错误；不要附上签名材料、账号信息或机器配置文件。
