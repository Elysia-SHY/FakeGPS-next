# v2.7.2：备份及底栏的回归入口

需要 JDK 17 和 Android SDK Platform 34。Windows 示例：

    gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
    gradlew.bat :app:assembleRelease

正式包的 Gradle 输出未签名；发版签名使用维护者已有的材料与签名轮换记录。签名材料和口令不在源码包中。自动更新清单只指向已发布、已核验的正式包，候选版不改它。

## 数据备份

FGNB v1 使用独立于签名的类型化记录、版本头和 SHA-256 尾校验。导入只读取用户选择的文件，先检查和预览，再由用户确认；不把数据库文件或偏好目录整份拷入应用。合并按内容去重，轨迹与来源路线关联按重新分配的本机 ID 对齐；完整恢复覆盖可迁移项。应用使用单次数据库事务与私有回滚记录处理数据库、壁纸和偏好的跨存储恢复。

运行备份 Android 测试时，只使用空白模拟器及合成数据。隔离好 ADB 目标后安装 `com.mockrun.app.uitest` 和对应测试 APK，使用 `AndroidJUnitRunner` 运行 `com.mockrun.app.core.data.backup.BackupDeviceTest`。不要对用户在用的 `com.mockrun.app` 执行卸载、清理或测试数据注入。

## 底栏

`motionQa` 只打开隔离绘图夹具，带合成背景，复用产品底栏。它没有网络和定位权限，也不会启动正式应用组件。此构建仅供实机反馈和采集本窗口像素，不发布。

    gradlew.bat :app:assembleMotionQa
    gradlew.bat -PfgnMotionQaInstrumentation=true :app:assembleMotionQaAndroidTest

测试包含按压、横向、纵向、斜向拖动、栏外松手、反向、取消与连续重抓。测试覆盖不代表所有屏幕尺寸和系统动画倍率已测。对正式包的跨签名测试仅用模拟器。