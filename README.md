# FakeGPS-next

[下载正式版 APK（GitHub Releases）](https://github.com/Elysia-SHY/FakeGPS-next/releases/latest)

FakeGPS-next 是面向 Android 的地图与路线工具，支持手绘路线、GPX 导入与分享、真实轨迹录制，以及授权测试环境中的位置和路线模拟。**需要 Android 10（API 29）或更新版本。**

[使用与排查](docs/guide.md) · [源码构建与测试](docs/development.md) · [更新日志](CHANGELOG.md)

> **版本说明：**本文按 v2.7.0 源码编写。GPX 分段选择、草稿确认与恢复是 v2.7.0 的改动，v2.6.0 APK 不包含这些功能。若 Releases 尚未列出 v2.7.0，请以已下载版本的发布说明为准。
>
> **升级提醒：**正式版从 v2.7.0 起使用新签名。升级请只从官方 GitHub Releases 下载并核对 SHA-256；若 Android 拒绝覆盖安装，不要先卸载或清除数据。见[下载与升级](docs/guide.md#下载与升级)。

## 从路线开始

1. 从上面的 Releases 页面下载 APK。打开应用并阅读首次使用说明。
2. 在 **路线** 页移动地图，把准星对准目标位置，点 **添加起点**。继续放置航点，点 **完成规划**，再从路线面板保存。也可从 **设置 → 路线库** 导入 GPX。
3. 在 **路线库** 查找、载入或重命名已保存的路线。分享时用路线卡片的 **更多 → 导出 GPX / 分享**。

| 想做什么 | 去哪里 |
| --- | --- |
| 搜索地点、输入经纬度、收藏地点 | **定位**。地点收藏与路线库分开。 |
| 手绘航点、按道路规划、导入 GPX | **路线**。多段 GPX 会先让你选段，不会把独立地标拼进路线。 |
| 保留未保存的航点 | 替换前可取消。确认替换后，本次会话内可恢复上一份草稿一次。 |
| 记录实地行程，并转成路线 | **路线 → 轨迹录制**。转路线会新建一条路线，不会修改原始录制。 |
| 调整主色、壁纸、玻璃效果 | **设置 → 外观**。也可使用实色界面，继续使用同样的地图与路线功能。 |

搜索地点、在线底图和沿路规划依赖网络。GPX 文件包含位置数据，分享前请确认文件内容和接收对象。只在有权测试的设备与环境中使用模拟功能。

## 构建与贡献

应用使用 Kotlin、Jetpack Compose、Material 3、Room 和 osmdroid。构建需要 JDK 17 与 Android SDK Platform 34；本地调试和回归步骤见[开发指南](docs/development.md)。

## 署名与许可

由 [Elysia-SHY](https://github.com/Elysia-SHY) 发起并维护。项目使用 [Apache License 2.0](LICENSE)。贡献者与依赖项目见[署名与致谢](AUTHORS.md)；玻璃渲染模块改编自 Kyant 的 AndroidLiquidGlass，版权与来源见[模块声明](backdrop/NOTICE.md)。
