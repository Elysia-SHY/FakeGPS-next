# Issue #17：为什么「一体化位置信息」可能无法单独勾选

**候选修复的范围：** 更新界面提示，说明推荐项、管理器保存的作用域、应用观察到的模块信号是三件事。应用不读取或写入 LSPosed 的管理数据库；本次没有新增作用域、移除原有推荐包、修改既有勾选、修改任何定位 Hook 或更换系统定位组件。

## 已核对

- [本项目发布基线](https://github.com/Elysia-SHY/FakeGPS-next/tree/99cf3f107954a3eb666c3875cf5dca38973345b4) 的主 manifest 将 `xposedscope` 指向静态字符串数组。数组包含 Android 系统框架及三个定位候选包。它不是手机上实际安装、正在运行或已勾选的包清单。功能页此前用心跳/模块信号显示“未勾选”，但信号缺失时程序并不知道管理器里的勾选状态。候选版只报告“已检测到 / 未检测到”，避免误导。
- [AOSP FusedLocation manifest](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/FusedLocation/AndroidManifest.xml) 的包名是 `com.android.location.fused`，使用系统共享 UID，默认进程为 `system`。安装了这个包，不一定有可单独选择的应用进程。设备显示名称不足以识别具体包。
- [LSPosed 1.9.2 配置管理器](https://github.com/LSPosed/LSPosed/blob/f8927757e8704d96611e1f3d75f702e3f0ce061f/daemon/src/main/java/org/lsposed/lspd/service/ConfigManager.java#L426-L441) 在普通包进程列表里跳过系统 UID 的 `system`；[缓存刷新](https://github.com/LSPosed/LSPosed/blob/f8927757e8704d96611e1f3d75f702e3f0ce061f/daemon/src/main/java/org/lsposed/lspd/service/ConfigManager.java#L682-L719) 会清理没有可用作用进程的条目。[Vector 维护者的同现象分析](https://github.com/JingMatrix/Vector/discussions/199) 来自另一台小米 14 Pro、Android 15、HyperOS 2，不是 Issue #17 的 HyperOS 4 实机证据。不同框架分支的实际行为需分别确认。
- [LSPosed 的模块作用域说明](https://github.com/LSPosed/LSPosed/wiki/Module-Scope) 将推荐列表定义为模块元数据；持久选择由框架管理。若设备和框架确实有独立进程，应允许原有配置继续使用，因此此修复不移除通用或 OEM 推荐包。
- BLE 环境采集由 FakeGPS-next 自己的 `FingerprintCoordinator → FingerprintCollector → BluetoothLeScanner` 发起，不需要勾选融合定位包。两个现象应分别排查。没有完整系统 bugreport 也能使用应用内脱敏摘要。

## 尚需 HyperOS 4 验证

只需核对：管理器里该条目的**包名**、框架分支及版本、是否在当前 Android 用户中安装并启用了对应组件；重新打开管理器后是否消失。若方便，查看框架日志是否明确记载该条目被移除，仅反馈该条目的原因；不必分享完整日志、账号、坐标、设备标识、周边蓝牙地址或安装应用列表。不要为了排查改变作用域、尝试强制保留包、关闭安全机制或重装应用。

即使管理器已移除该项，也不能仅凭此推断手机的实际融合定位服务、其他作用域状态，或解释宿主 BLE 扫描失败。
