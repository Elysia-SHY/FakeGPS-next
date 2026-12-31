# 更新日志 (Changelog)

## [v2.7.8] - 2026-12-31

### 操场识别
- 在「路线 → 识别操场」切换到卫星图，让跑道完整显示，点击场地内部即可预览。可切换方向、向内外微调，确认后默认环形巡航，也可在参数中改为单程。
- 识别在本机处理，加载卫星底图需要联网。首版适用于轮廓清楚的红色、蓝色椭圆跑道，单圈长度为估算值。缩放较小、影像缺失或场地遮挡时可能识别失败。请调整缩放，或用「三点辅助」依次标出同一直道的两端和对面平行直道上的一点。

### 路线与步频
- 优化步行起步、入弯减速和出弯加速，带海拔数据的路线可根据坡度调整配速。
- 修复摇杆、路线页步频开关和延迟获得 Root 授权后的状态同步。补充逐步检测事件，改进计步与加速度更新。
- 步频仿真需 Root 授权，并在 LSPosed 单独勾选接收数据的目标应用后重启该应用。只勾选系统框架不够，实际效果取决于目标应用使用的传感器接口。

## [v2.7.7] - 2026-12-28

### 地点收藏
- 新收藏先保存坐标，再按该点查询地名。快速切换选点时不会沿用上一处的地址。
- 打开「定位 → 地点收藏」时，自动为名称与自身经纬度匹配的单点收藏补全地名。仅更新名称，保留原始坐标和路线。查询期间手动改名或删除的记录不会被自动写回。
- 点击收藏右侧的铅笔可自定义名称。地址服务暂不可用时保留坐标，下次打开列表会重试。
- 地名查询优先使用系统地址服务。系统无有效结果时，会将待查询点的坐标发送至 OpenStreetMap Nominatim。新增诊断事件仅记录操作和结果，不含坐标或地名。

## [v2.7.6] - 2026-12-28

### 环境采集
- 按需申请权限。拒绝部分权限后，仍可采集其他已授权来源。
- 蓝牙采集分别提示权限不足、系统限制、蓝牙或定位关闭、扫描失败及未收到广播。
- 修正 LSPosed 模块状态提示，未检测到信号时不再推断用户未勾选作用域。

### 诊断与日志
- 在「设置 → 诊断与日志」查看、复制或导出报告，排查定位、路线、环境采集、备份和更新问题。
- 默认保护隐私，最近 320 条脱敏事件仅保存在本机。关闭保护后的原始细节可能含敏感信息，请勿公开分享。重新开启保护或重启应用即可清除原始细节。

### 升级说明
- v2.7.6（84）包含 rc.2 的改动。使用 v2.7.5 正式版或 rc.2 的用户可覆盖升级。若系统拒绝安装，请先备份数据，勿直接卸载。
- HyperOS 4 真机的蓝牙广播接收和融合定位作用域仍待验证。

## [v2.7.6-rc.2] - 通用诊断测试版

- 新增跨功能的通用日志：权限、定位/路线/摇杆、环境采集、备份、更新、错误类型、调用点及滚动历史。
- 默认开启隐私保护；脱敏事件保存在本应用 no-backup 私有目录。主动关闭保护后才允许在当前会话记录可选原始细节，重新开启保护或重启自动清除；凭据仍过滤。
- 继续保留报告预览、复制、文件导出。rc.1 已撤回；稳定版更新清单不改。

## [v2.7.6-rc.1] - Issue #17 候选（已撤回）

- 环境采集开始前按需申请 Android 运行时权限，拒绝后可继续采集已授权来源。
- BLE 采集区分缺权、系统限制、蓝牙/定位关闭、扫描器不可用、回调失败和未收到广播。保留蓝牙明确开启的保护。
- 设置新增「诊断与日志」；预览、复制和保存受限字段的脱敏摘要。LSPosed 信号默认不导出。
- 更正 LSPosed 作用域状态文案；保留原推荐范围和实现，特定 HyperOS 4 行为仍待该设备确认。

## [v2.7.5] - 2026-12-17

- 路线模拟增加平滑起步、弯道减速和到站制动，巡航目标为 1–120 km/h。
- 统一预计耗时和实际速度模型；恢复时从保存位置开始。
- 修复系统拒绝启动定位服务时的闪退，提示检查权限后再试。

本项目遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.0.0/) 规范，版本命名采用 [语义化版本 2.0.0](https://semver.org/lang/zh-CN/)。

> **AI 辅助构建声明**：本项目由 ChatGPT（OpenAI）、Claude（Anthropic）、Gemini（Google DeepMind）与 DeepSeek 4.1 Flash（DeepSeek）辅助构建，产出均经项目所有者审阅并在真机验证后合并。完整署名见 [AUTHORS.md](AUTHORS.md)。
>
> **版本真源**：`app/build.gradle.kts` 中的 `versionCode` / `versionName` 是唯一权威来源，`version.json` 与 `package.json` 须与其同步。尚未发布的候选维持在线更新清单为已发布且校验过的正式版。

---

## [2.7.2] - 2026-12-16

### 新增
- 设置新增「备份与恢复」。可在系统文件选择器中选定保存位置，在恢复前查看内容与条目数量。
- 基于同一份构建准备新签名正式版及单列的旧签名过渡版。过渡版仅用于尚未完成签名迁移的用户。

### 改善
- 悬浮底栏整条跟随横向、纵向及斜向手势，不在向上越过触摸阈值时突然失去跟手。收小横向幅度，调轻回弹。
- 松手点在栏外时不误切页。精细模式维持背景模糊及有条件的折射，流畅模式不打开折射。

## [2.7.1] - 2026-12-15

- 收小整条悬浮底栏的按压、横拖和回弹幅度，保留跟手、选中反馈及两档玻璃规则。

## [2.7.0] - 2026-12-15

> 本次更新重点是更安全地处理路线与轨迹，以及改善地图操作的流畅度。

- 悬浮底栏外壳和四个按钮一起跟随手势弹性位移，松手回弹；精细模式按压时保留整条背景模糊并增加镜片折射。

### 新增 (Added)

- **按段导入 GPX。** 一个文件包含多条路线或多个轨迹段时，可以明确选取其中一段，不会跨段连线。独立地标不会混入路线，名称、航点名称和海拔会保留。
- **未保存草稿保护。** 载入其他路线、导入、应用规划结果或清空航点前，若有未保存内容，会先询问是否替换。替换成功后，可在本次会话内恢复上一份草稿一次。
- **航点编辑与路线库。** 可逐点查看坐标与距离、删除指定航点或反转顺序；地点收藏与路线收藏分开显示。路线库支持导出 GPX 并打开系统分享面板。

### 修复 (Fixed)

- 导入无效或过大的 GPX 会说明原因，保留原草稿。同名路线导出到独立文件，后一次导出不会覆盖前一次待分享的内容。
- 手动编辑、换路线或发起新请求后，迟到的规划或轨迹转换结果不会替换新版草稿。保存时保留提交当下的航点，不会把继续编辑的内容改回去；改名与切换运行方式不回写其他字段。
- 轨迹转路线按连续距离重采样，在点数上限内保留原始首尾与闭合边。长轨迹按段读取，读取失败时保留原记录并说明原因；重复停止或上一次录制延迟保存不会中断正在进行的新录制。
- 搜索区分“无结果”和网络或服务失败。搜索、规划响应超过大小上限时会提示缩小范围，不会把不完整结果当作成功。
- 改善底栏取消、连续反向拖动与键盘切换时的状态；抽屉中途反向拖动更贴合手指。提高部分深浅色控件的对比度，避免大字体下操作按钮被截断。
- 修复精细模式下按压悬浮底栏时的背景折射。Android 13 及以上在有可用背景源且允许渲染时显示实时折射；流畅模式的按压效果不采样背景，旧系统、省电限制生效或没有背景源时回退为普通按压效果。

### 性能 (Performance)

- 地图航点的图标绘制与缓存更轻，保留原有尺寸、编号和位置，不减少显示的航点。减少切页时后台界面、地图覆盖物和玻璃图层的重复工作。
- 同一条合成密集路线的真机对照中，定位页与路线页切换的内存使用和帧耗均下降。这个结果仅适用于该测试场景，不代表所有设备、刷新率或启动场景都会加快。

### 已知限制 (Known limitations)

- GPX 每次导入一段。独立地标不会作为路线导入，只有一个航点的段不能作为路线保存。
- 草稿恢复只在本次会话有效，不会恢复界面运行模式或抽屉档位。如果录制时应用被系统强制结束，尚未保存的轨迹可能丢失。
- 旧版本已有的超大路线可能受系统数据库读取限制。本次未在测试环境复现这一情形，未改写已有路线的存储格式。

### 验证 (Verified)

- 候选的自动化测试与代码压缩构建通过；一项旧版超大路线诊断因测试环境未复现而跳过。
- 独立测试版真机验证了保留既有路线的覆盖安装、GPX 选段与导出入口、取消替换和恢复草稿。未进行正式版覆盖安装，也未在真机验证实际录制、系统强制结束恢复或所有屏幕规格。

## [2.6.0] - 2026-12-15

> 设置中心与功能页焕新；液态玻璃提供「流畅 / 精细」两档，默认兼顾实时质感与日常流畅度。

### 新增 (Added)

- **全新设置中心与外观页。** 新增设置首页、外观、版本更新、设备与诊断四个页面，保留路线库、关于与致谢入口；外观可切换液态玻璃、流畅 / 精细档、跟随系统省电、6 种预设或自定义 HEX 强调色，并可选取或恢复默认壁纸。
- **功能页重构为功能面板。** 首页集中展示当前坐标与来源、启停主按钮、地图选点 / 回到真机快捷操作，以及悬浮摇杆、多应用分流、环境指纹、权限与后台、定位帮助入口；子页支持顶部返回与系统返回手势。
- **跟随系统省电模式。** 省电期间临时切换为实色并保留材质开关，退出省电后自动恢复玻璃；手动关闭液态玻璃时保持实色。

### 变更 (Changed)

- **液态玻璃分「流畅 / 精细」两档，默认流畅。** 流畅档在地图抽屉与底栏保留实时玻璃，卡片、设置页和地图悬浮控件采用实色或着色表面；精细档为卡片与悬浮控件增加实时背景采样。Android 12+ 支持实时模糊，Android 13+ 支持边缘折射。
- **统一浅色 / 深色主题与控件语言。** 调整海蓝强调色、背景层次与底栏选中态；位置面板、路线面板、地图按钮、弹窗与底部抽屉统一圆角、间距、输入框、按钮和禁用态，并重排位置 / 路线抽屉的折叠态与展开态信息层级。
- **渲染与缓存整理。** backdrop 图层录制、装饰阴影 / 高光对象与边框绘制路径调整；默认背景在未设置自定义壁纸时不再绘制环境光层。

### 验证 (Verified)

- 33 个 JVM / Robolectric 测试套件、210 项测试全部通过（含新增的地图面板与功能页交互测试），签名 Release 与 Debug 构建通过，签名证书与上游固定证书一致。
- 本轮未进行真机安装、GPU 帧耗或功耗实测；真机交互、模糊 / 折射效果与流畅档的实际性能收益以设备实测为准。

## [2.5.3] - 2026-12-13

### 新增 (Added)

- **收藏地点可选随机偏移。** 地点收藏夹新增持久化开关及 `1–100 米` 最小/最大距离设置，默认关闭、范围 `1–10 米`。开启后，每次通过收藏夹或底部收藏列表选择地点都会在原点附近重新生成坐标；最小与最大距离相同即固定距离、随机方向。原收藏坐标与航线收藏均不受影响。(#13)

### 修复 (Fixed)

- **收藏跳转不再被地图动画回读覆盖。** 忽略程序化跳转结束时的中心点量化回读，确保关闭偏移时精确返回原坐标、开启偏移时结果不会被意外改到配置范围之外；用户手动拖动地图仍正常更新目标点。

### 验证 (Verified)

- 27 个 JVM 测试套件、202 项测试全部通过，签名 Release 构建通过。
- LineageOS / Android 17 真机验证开关与距离持久化、两个收藏入口、连续选择产生不同坐标、关闭时原坐标逐位一致，以及默认设置和原收藏不变。

## [2.5.2] - 2026-12-09

> 首屏定位到真机真实位置，路线页第一档可直接启动模拟，模拟参数跨会话保留。

### 新增 (Added)

- **地图初始视角定位到真实位置。** 进入主界面、地图初始化完成且尚未手动选点 / 未开启模拟时，自动向硬件（GPS / 网络 / fused）取真实物理位置，定位页与路线页的相机中心与初始目标定位点都落在真实位置上，不再写死北京坐标。未授权定位或暂时拿不到 fix 时先停留在兜底坐标，权限授予或定位返回后立刻补上。
- **完成规划后第一档直接可启动模拟。** 抽屉保持折叠态即可看到并点击「开始模拟」主按钮，同时保留紧凑「参数」入口与上拉展开入口，需要微调时再拉出完整配置面板。
- **模拟参数配置页全量持久化。** 「巡航参数配置」页的运动模式、配速、运行方式、步频模式、自定义步频与步频仿真开关每次调整实时落盘，冷启动自动恢复上次保存的参数。
- **选点阶段紧凑「撤回」。** 第一档（折叠态）与第二档（半展开态）都直接露出「撤回」按钮，有航点可点、无航点置灰，不必把抽屉拉到第三档。

### 变更 (Changed)

- **数据边界收敛为「只记参数」。** 路线航点、起终点与已规划路线每次冷启动一律清空，不再恢复上次的轨迹数据；上次的目标点位同样不再在启动时回填，保证首屏一定落在真实位置上。
- **实时定位补齐 fused 链路。** 主动定位在 GPS / 网络之外增加 `fused` provider，并对未注册 provider 的探测异常做兜底，室内无 GNSS fix 时也能拿到真实位置。

### 修复 (Fixed)

- 修复手绘新路线会用默认「单程」覆盖参数页恢复出来的运行方式，导致重启后「折返」变回「单程」的问题。
- 修复选点阶段只有一个航点时摘要仍显示「起点与终点已选」的文案问题。

### 验证 (Verified)

- JVM 单元测试全部通过；签名 Release 构建通过。
- 真机（LineageOS / Android 17，1080×2400）完成冷启动真实定位、第一档撤回、第二档撤回、完成规划后第一档直接启动、参数持久化与 `am force-stop` 强杀重启恢复的闭环验收，路线数据确认清空。

## [2.5.1] - 2026-11-25

> 定位页与路线页覆盖物、模拟状态彻底解耦；三段式 Liquid Glass 抽屉、地图准星、缩放控件与浅色选中态完成针对性精修。

### 新增 (Added)

- **明确的模拟注入模式。** 新增 `NONE / SINGLE_POINT / ROUTE / JOYSTICK` 状态并补齐互斥转移；启动单点会同步清理运行中或暂停的路线状态，路线启动也会清理单点与摇杆状态。
- **平台与短屏抽屉验证。** 新增内容高度锚点、48% 换档阈值、相邻档吸附、橡皮筋越界和准星淡出测试；真机覆盖 `1080×2400` 与 `1080×1920` 两种比例。

### 变更 (Changed)

- **定位/路线地图覆盖物按页面独占渲染。** 定位页仅绘制真实位置蓝点、目标虚拟定位点、分流点与单点摇杆；路线页独立绘制规划折线、编号航点、沿路起终点和实时巡航位置。切换页面时先清理旧 Polyline / Marker，再按当前页面重建。
- **定位页三段式抽屉重排。** 首屏完整显示搜索框与开启/停止虚拟定位按钮；半展开完整显示详细地址、WGS-84 坐标及复制、复位、收藏三联按钮；全展开展示收藏地点与收藏路线并自然收口。
- **路线页三段式抽屉重排。** 默认首屏提供状态摘要、航点搜索入口以及“添加第 N 点 / 完成规划”双主按钮；半展开完整展示搜索、步骤条、起终点卡片和核心操作；全展开保留撤销、清空与完整规划控制。
- **地图准星与缩放控件重新约束。** 准星固定在屏幕几何中心，抽屉覆盖中心时仅平滑淡出，不再随抽屉高度移动；右侧缩放条固定 `176dp`，剩余空间不足时整组淡出而不是压缩轨道。
- **抽屉拖拽与动画精调。** 换档阈值提升至档位间距的 `48%`，速度阈值提升至 `720dp/s`，单次手势只切换相邻档位；吸附弹簧改为 `dampingRatio = 0.68f / stiffness = 320f`，上下边界加入橡皮筋阻尼，收藏列表与内容滚动接入 `nestedScroll`。

### 修复 (Fixed)

- 修复路线规划完成后切换到定位页仍残留路线折线、航点 Marker 与巡航位置的问题。
- 修复定位页三段抽屉只能拉出两段、全展开接近全屏且底部留下大片空背景的问题。
- 修复路线页折叠态缩进 Dock、半展开提示条重叠以及一拉直达全屏的问题。
- 修复地图缩放条随抽屉展开被压扁、地址卡与操作卡在半展开态被裁切的问题。
- 修复浅色普通模式与液态玻璃模式下，巡航/循环/步频等模式选项选中态对比度过低的问题。

### 验证 (Verified)

- 26 个 JVM 测试套件、196 项测试全部通过，`0` failure / `0` error。
- `testDebugUnitTest assembleRelease` 本地验证通过；签名 Release APK 由 GitHub Actions 构建、验签并发布。
- LineageOS / Android 17 真机完成定位/路线切换、三档抽屉、短屏适配、覆盖物隔离、冷启动恢复与底栏手势回归。

## [2.5.0] - 2026-11-24

> 全新 Liquid Glass 界面与绝对坐标 Dock 手势，补齐材质切换稳定性、性能及自定义强调色。

### 新增 (Added)

- **液态玻璃视觉与触感重构。** 四个主页面、地图浮层、路线库及系统弹窗统一为 Material 3 组件与双模式配色；悬浮 Dock 使用手指绝对坐标吸附、跨 Tab 触觉反馈及弹簧落槽，单击与拖动共用同一套交互。
- **自定义强调色。** 关于页提供原生、海蓝、松绿、珊瑚、鸢尾、石墨六种预设，支持 `#RRGGBB` 自定义颜色、输入校验、即时应用与冷启动持久化。

### 变更 (Changed)

- **降低玻璃渲染与交互开销。** 共享页面 Backdrop，背景采样降采样至 0.5，Dock 仅捕获底部区域；胶囊位置和缩放下沉至绘制阶段，纯净模式彻底停用实时采样。
- **主页面原地微景深叠化。** 定位、路线、功能、关于之间使用 GPU alpha/scale 过渡，不再横向移出页面，消除右侧弹跳留白。

### 修复 (Fixed)

- 修复反复切换纯净模式时 Backdrop 退出组合引发的空指针崩溃，以及功能、关于页底栏模糊丢失。
- 修复地图搜索旧请求晚返回覆盖新关键词结果的竞态；加入 250ms 输入防抖、任务取消及请求失效保护。
- 保留上次分流应用、模拟点位、路线、壁纸和外观设置；启动仅恢复编辑状态，不自动开启模拟。

### 验证 (Verified)

- 178 项 JVM 单元测试全部通过，签名 Release 构建通过。
- LineageOS / Android 17 真机完成四 Tab 点击与拖动、返回键、路线库、地图搜索、弹窗、材质反复切换、强调色持久化、路线恢复和明暗模式回归；未发现崩溃或 ANR。

## [2.4.9] - 2026-11-18

> 重启应用后自动回到上次的分流应用、模拟点位与路线，不再每次复位到全局默认。

### 新增 (Added)

- **记住上次模拟的分流应用、单点位置与路线。** 重启应用后恢复当前聚焦的分流规则（`null` 全局状态也会保留）和最后点位；规则仍存在时以其持久化坐标为准，规则被删除则回退全局。路线保存完整快照，包含未收藏的手绘路线、GPX/沿路规划、航点、海拔与运行方式；停止模拟不会清除记忆，只有主动清空路线才移除。启动仅恢复编辑状态，不会自动开启模拟。 ([#11](https://github.com/Elysia-SHY/FakeGPS-next/issues/11))

## [2.4.8] - 2026-11-17

> 修复 `SyntheticSensorListener` 累积导致系统进程崩溃的问题。**测试范围：仅在 AOSP 环境完成测试；MIUI / 澎湃 OS 尚待真机验证。**

### 修复 (Fixed)

- **阻止 `SyntheticSensorListener` 在系统进程中累积并拖垮 `system_server`。** 用户日志确认自动亮度注册光线传感器时达到 128 个代理，抛出 `IllegalStateException: Too many sensor listeners (128)` 并导致 `PowerManagerService` 致命崩溃。现禁止 system 进程及系统 UID 安装客户端 Hook，忽略 MIUI `com.miui.contentcatcher` 的重复加载；`SensorManager` 与 `SystemSensorManager` 的注册/注销对称替换，单传感器注销不再误删整套映射，代理表改为弱键弱值以切断强引用环。

## [2.4.7] - 2026-11-17

> 兼容 GhostLock + ReSukiSU 临时 Root 的就绪时序，返回应用即可重新检测，无需结束进程重开。

### 修复 (Fixed)

- **兼容 GhostLock + ReSukiSU 临时 Root 的就绪时序。** 虚拟定位页与地图页在 `ON_RESUME` 时重新探测 Root，并同步更新共享状态；首次探测失败不再把用户的 Root 模式偏好永久改写为免 Root。应用先启动、随后通过 GhostLock 完成提权时，返回应用即可刷新为已授权，无需结束进程重开。 ([#10](https://github.com/Elysia-SHY/FakeGPS-next/issues/10))

## [2.4.6] - 2026-11-02

> 地图选点更轻、LSPosed 在无 GPS fix / OEM fused 场景更稳。Keep 受 SecNeo 加固限制，暂不支持。

### 变更 (Changed)

- 地图中心选点 Pin 缩小：46×56 → 32×40，提示胶囊/落地阴影同步收紧；定位页与路线页共用，尖端瞄准几何常量同步从 109dp 调整到 83dp。
- 借鉴 Portal（Apache-2.0）的适配思路：`Location.makeComplete()` + `maxCn0/meanCn0` extras、`SystemSensorManager.registerListenerImpl` 传感器注册兜底。
- 新增系统定位 provider 进程适配：默认 scope 加入 `com.android.location.fused`、`com.xiaomi.location.fused`、`com.oplus.location`；在 fused/OEM 进程内 hook `LocationResult` 与 `FusedLocationProvider.chooseBestLocation`，补上只 hook system_server 看不到的 OEM 链路。旧安装不会自动改 scope，需要用户手动勾选这些系统定位服务。
- LSPosed 无真实 GPS fix 时自动回退 Provider；用真实、非 mock 的 `hardware_time` 租约判断，避免上一轮假点造成误判。
- 单点/路线运行中从最近任务划掉 App 时不再主动停模拟，继续保留前台服务；OPPO 等 OEM 仍可能强杀，建议加电池白名单。
- 不引入 Portal 的 LSPosed-only 架构；步频/计步仍由本项目的 Root + 目标应用 scope 链路负责。

### 说明

- 高德/微信走系统定位链路，已验证可用。
- Keep 9.1.100 使用 SecNeo/DexHelper 壳与腾讯定位 SDK native 反调试，当前版本不保证 Keep 生效。

---

## [2.4.5] - 2026-10-28

> 修复 LSPosed 注入默认值/作用域文案：不再自动优先，默认 Provider；只勾系统框架不够，目标应用必须加入 scope。

### 变更 (Changed)

- **注入通道默认 Provider**：旧 `AUTO` 配置自动迁移到 Provider；LSPosed 改为手动高级选项，不再因为“框架层存活”自动优先。
- **作用域文案统一**：App 设置页、安装指南、FAQ、关于页、troubleshooting 弹窗中所有“只勾系统框架 / 目标应用无需勾选 / 目标应用 0 注入”表述已删除或改写。
- 现在统一说明：系统框架负责系统层改写；需要分流、Mock 隐藏或步频/计步的目标应用，还必须在 LSPosed scope 中单独勾选。

### 说明

- LSPosed 没有被删除：仍有用户需要系统层改写；只是从“默认自动”改为“明确手动选择”。
- 未勾选目标应用时，客户端 fallback 与传感器注入不会加载，目标应用可能仍读真实值。

---

## [2.4.4] - 2026-10-27

> 跳过已撤回的 2.4.2 / 2.4.3，发布 2.4.4；签名不变，可直接覆盖 2.4.1。

### 新增 (Added)

- **步频/计步真实注入**：Root 侧发布 `sensor_active/steps/cadence/accel/time`，LSPosed 在**显式加入作用域的目标应用**内包装 `SensorEventListener`；`TYPE_STEP_COUNTER` 无硬件事件时由 1 Hz ticker 合成，加速度/线性加速度/重力同步替换。目标应用需在 LSPosed scope 中勾选，未勾选仍读硬件。
- **5 秒租约**：传感器状态超过 5 秒未刷新自动失效，避免 App 崩溃后残留旧步数。

### 变更 (Changed)

- 默认 LSPosed scope 只保留 `android`，不再默认注入微信/QQ/钉钉/地图等 7 个第三方应用。
- 步频/计步 UI 从“仅界面估算”恢复为“目标应用仿真”，并明确提示需要在 LSPosed 中勾选目标应用。
- 停止模拟时不再把坐标写入 `Settings.Global` / 私有 prefs。
- Root hook 数据目录权限从 `755` 收紧为 `711/771`。

### 修复 (Fixed)

- **GPX 导入崩溃**：调用方提前关闭流导致 `XmlPullParserException: Stream Closed`。
- **分流规则 Provider 越权**：`getMultiTargetRules` 对任意应用返回全量包名与坐标；现在按调用方 UID/用户裁剪。
- **Android 17 Binder 异常**：system_server 同步回调 App Provider 触发 `Outgoing transactions ... FLAG_ONEWAY`；system_server 改走文件/属性通道。
- **指纹 id 注入/路径穿越**：UI 输入现在经过白名单与长度限制。
- **相对 keystore 路径**：本地 `FAKEGPS_KEYSTORE` 相对路径现在从仓库根目录解析。

---

## [2.4.1] - 2026-10-26

> 修复转屏退出录制页；轨迹录制入口收敛为唯一入口；全仓版本号与文案统一。

### 变更 (Changed)

- **轨迹录制只剩一个入口**：地图页「路线」标签右上角的红色圆点按钮。已删除「完成规划」就绪面板里的第二条入口，以及「更多路线工具」菜单里的重复项——录制真实路线不需要先规划航点。
- **版本号统一**：README、`package.json`、`version.json`、本文件与 `app/build.gradle.kts` 全部对齐 `v2.4.1` / `57`。README 里的 Gradle 与 AGP 版本改正为 **8.9 / 8.5.1**（原文写的 8.4 / 8.2.2 与 `gradle/libs.versions.toml` 不符）。

### 修复 (Fixed)

- **横竖屏切换会退出录制页**：录制页的显示状态原来用 `remember` 存，转屏重建 Activity 后归零。改为 `rememberSaveable`。录制本身在前台服务里，转屏不会中断采集。

---

## [2.4.0] - 2026-10-26

> 三条用户需求落地：路线运行方式、自定义步频、轨迹录制。签名密钥未变更，可从 2.2.0 直接覆盖升级。
> 版本号由 2.2.0 跨到 2.4.0：原计划的步频模块（2.3.0）与路线模块合并进本版发布。

### 新增 (Added)

- **路线运行方式**：`RouteMode` 三态——单程（到终点自动停）/ 折返（原路返回，循环往复）/ 环形（首尾相连绕圈）。
  入口：地图页「路线」标签 →「参数设置」→「运行方式」；路线库卡片「更多」→「运行方式改为…」。切换后随路线保存。环形要求首尾缺口 ≤ 300 m，超限会置灰并提示缺口距离。
- **自定义步频**：`CadencePrefs` 落盘（模式 / SPM / 开关），杀进程后保留。入口：「参数设置」→「步频模式」，支持健步 110 / 慢跑 160 / 跑马 180 三档与 40–300 SPM 自定义。
- **轨迹录制（真实路线采集）**：前台服务采集真实 GPS（1 Hz）与计步传感器，Room `tracks` 表存储；轨迹可收藏、可一键转为巡航路线（闭合轨迹默认环形，按 8 m 重采样、封顶 2000 点）。
  入口：地图页「路线」标签右上角红色圆点按钮。

### 变更 (Changed)

- `RouteSimulator` 改为按**绝对距离**续跑：改速 / 暂停 / seek / 进程复活都不再跳回起始或圈首。
- 路线快照从 Java 序列化改为 Gson（`v2:` 前缀），`Route` 加字段不再导致复活丢路线。
- 循环模式通知按 5 s / 1% 节流，文案改为「第 N 轮 · 累计 x km · y km/h」。
- 步频卡的加速度相位改为随 SPM 推进（原来固定 0.08 Hz）；步幅不再静默 `coerceIn(0.25, 2.5)`，越界改为提示。
- 步频卡不再只在 Root 下渲染：非 Root 也展示，控件灰度并标注「仅预览」。

### 修复 (Fixed)

- **掉头瞬移**：端点改为 2 tick 停顿 + 显式减速 ramp。原来依赖三点外接圆，端点处三点共线会退化返回 10000 m，等于不减速。
- **每轮速度阶跃**：去掉每轮 `resetSpeedDynamics()`，避免以圈长为周期的确定性速度台阶。
- **服务挂死**：`simulateRoute` 正常结束却没发 `isCompleted`（路线不足两点、路线被删、ADB 推空路线）时主动收尾，不再留下前台服务与 24h WakeLock。
- **数据库升级**：1→2→3 增量迁移（`routes` 新列 + `tracks` 建表），不再使用破坏性迁移，旧路线与收藏完整保留。
- `VersionSyncManifestParseTest` 不再硬编码旧版本号：此前从 v2.2.0 起该用例一直是假红。

---

## [2.2.0] - 2026-10-17

> 补记（此前发版漏写本文件）：LSPosed 通道迁移至 JingMatrix Vector v2.2，修复 HyperOS / Android 17 上模块零派发；坐标系收敛为唯一实现 `GeoTransform`（WGS-84 / GCJ-02 / BD-09）；新增注入通道维度 AUTO / LSPOSED / PROVIDER 与 `HookChannelStatus` 判定；构建支持 Android 16+ 16 KB 页对齐。

---

## [2.1.2] - 2026-10-13

> 定位页 / 路线页毛玻璃全面失效修复 + 环境指纹实地采集改取真机真实定位 + **在线更新来源收敛为 GitHub 单源**。签名密钥未变更，可从 v2.1 / v2.1.1 直接覆盖升级。

### 移除 (Removed)

- **「自有服务器（`aqvtc.icu`）」与「蓝奏云（南咒云）」两套更新机制的全部代码路径删除。** 不是降级保留，是删除：分享页元数据解析（`ajaxfile.php` / `ajaxm.php` 的 `url` / `sign`、`action=downprocess&sign=…&kd=1&p=…`、`iframe /fn?` 的 `wp_sign` / `ajaxdata`）、`acw_sc__v2` 二阶直链提取（40 位十六进制置换表 + 固定掩码）及其消费点、分享页 `#pwd=` 解析、`resolveLanzouDirectUrl` 的 302→acw→302 链路、下载队列中的蓝奏云首位，全部移除。
  - 更新编排现在只剩两段：多 CDN 静态清单 `version.json`（jsDelivr Global / Fastly / Gcore + gh-proxy + `raw.githubusercontent.com`）→ GitHub Releases API 多镜像兜底；两段都不通才返回错误。
  - 清单字段 `lanzouUrl` / `lanzouPassword` 删除，`downloadUrl` 与 `homepage` 改为 GitHub 侧地址；旧缓存清单里残留的蓝奏云字段被直接忽略，不再进入下载队列。
  - 保留 `isClosedLegacyDomain` 过滤：它挡的是旧缓存清单里残留的 `aqvtc.icu` 地址，删掉反而会让过期清单生效。
  - 仓库根 `version.json` 同步删字段改地址；`SHA256.txt` 更新为 v2.1.2 产物；README 删除官网与官网 APK 入口两行。

### 变更 (Changed)

- **`RemoteReleaseInfo` 精简。** 去掉 `lanzouShareUrl` / `lanzouPassword` 两个字段，`downloadUrl` 直接回落到 `cdnDownloadUrl`；来源标签默认值由「蓝奏云极速源」改为「GitHub Releases」。
- **`HOMEPAGE_URL` 改为 GitHub 仓库主页**（原指向蓝奏云分享页）；更新对话框的「浏览器下载」按钮改为打开 GitHub Release 页。

### 修复 (Fixed)

- **多 ABI / split 资产并存时会下错包。** `parseReleaseJson` 原先只按「第一个 `.apk` 且名字不含 `debug`」挑资产，Release 里一旦多出 `-arm64-v8a` 一类的资产就会选错，表现为「能检测到新版本却下错包」。现优先精确匹配 CI 产出名 `FakeGPS-next-<tag>-release.apk`（见 [`.github/workflows/release.yml`](.github/workflows/release.yml)），匹配不到才回落到原有规则。

### 仓库与发布 (Repo & Release)

- **仓库不再携带二进制产物。** 发行版安装包只作为 GitHub Release 资产上传，不再提交进仓库树、不产生携带二进制的提交；`.github/workflows/release.yml` 与 `.gitignore` 的对应说明同步改写。
- **`version.json` 下载地址改为 Release 资产地址**（`releases/download/{tag}/{file}.apk`）并保留多镜像代理，移除依赖「仓库树内的 APK」的 jsDelivr `/gh/` 路径。应用内更新的多源容灾链路保持不变（静态清单 → Releases API）。
- **`version-tracker.md` 与 `SHA256.txt` 移出仓库**（构建记录与产物哈希仍可从 git 历史取回），README 中指向 `version.json` / `package.json` / 安装包 / 签名密钥的链接一并删除。

## [2.1] - 2026-10-12

> 环境指纹采集可用性修复 + 全应用界面统一 + 首次启动免责声明门禁。签名密钥未变更，可从 v2.0.0 直接覆盖升级。

### 新增 (Added)

- **首次启动免责声明门禁。** 应用启动时先展示全屏使用条款，必须**滚动阅读到最底部**才会解锁输入框，随后由用户**手动键入确认短语**（`我已完整阅读并同意`）才能进入主界面；选择「不同意」则直接退出应用。设计上刻意不用「点一下复选框」的形式：本软件会修改系统定位行为，必须留下用户确实读过条款并主动确认的记录。

  - 确认短语是唯一真源常量（`DisclaimerPrefs.requiredPhrase`），UI 展示、校验、文案共用一份，避免多处硬编码走样。
  - 门禁版本号为 `DisclaimerPrefs.currentVersion`。条款内容有实质修改时递增该值，会让所有用户重新确认一次。
  - 滚动判定含 24 px 容差（避免像素取整导致永远差一点），并对「内容不足一屏」的情况直接视为已读完，防止大屏或小字号下卡死。
  - 权限申请移到接受条款**之后**触发，先让用户理解为何需要这些权限，而不是一启动就弹系统授权框。
  - 官网同步发布网页版条款：<https://aqvtc.icu/disclaimer.html>，并在首页导航、首屏下载区、页脚三处加入口。

### 修复 (Fixed)

- **环境指纹在 release 包中静默失效（严重）。** `EnvironmentFingerprint` 及其内嵌模型（`WifiAp` / `CellTower` / `BleBeacon` / `BondedDevice`）的字段名是 JSON 键的同一份契约：写端由 Gson 按字段名序列化，读端 `FingerprintReplayer` 按硬编码字符串键（`optString("originLat")`、`optJSONArray("wifi")` 等 30 余个）解析。R8 默认把这些字段重命名成单字母，实测 `originLat -> h`、`wifi -> l`、`wifiState -> v`，于是 release 包里写出的键与读取端期望的键完全对不上——回放读到的坐标恒为 0.0、列表恒为空，且不抛任何异常。已发布的 v2.0.0 APK 经 `dexdump` 反查确认同样存在（该类混淆为 `i4/d`），即该缺陷自指纹功能引入起一直存在。修复：`proguard-rules.pro` 增加 `com.mockrun.app.core.location.fingerprint.**` 与 `SourceState` 枚举常量的 keep 规则，并已用 `dexdump` 复核修复后 release APK 的字段名与 32 个读取键逐一对应。
- **环境指纹采集把失败伪装成 0。** 原实现中「蓝牙关闭」「权限被拒」「扫描失败」「确实没有设备」四者都被压成同一个空列表，界面上无法区分。现每类数据源返回 `SourceState`（正常 / 无结果 / 缓存数据 / 权限被拒 / 开关关闭 / 超时 / 失败 / 不支持），未知状态名解析为 null 而非回落成「正常」。
- **Wi-Fi 结果可能来自系统缓存而非本次扫描。** 原实现发起 `startScan()` 后固定等待 3 秒直接读 `scanResults`，不检查返回值、不等结果通知、不校验时间戳。现改为注册扫描结果广播 + 超时兜底，校验 `startScan()` 返回值与结果新鲜度，按 BSSID 去重；保留「最强 20 条」设计，但把截断前的原始发现数一并保存，界面上显示为 `Wi-Fi 20/45`，让「被截断」与「只有 20 个」可区分。
- **5G NR 基站被静默丢弃。** 原 `mapCell()` 只处理 LTE / GSM / WCDMA，其余制式 `else -> null` 直接丢弃，5G 机型上基站计数恒为 0。现补齐 `CellInfoNr` 采集、36-bit NCI（`Long`，`Int` 装不下）、以及回放侧的 `CellIdentityNr` / `CellSignalStrengthNr` / `CellInfoNr` 构造，并统计被丢弃的未支持制式条数。注：`CellInfoNr` 在 API 29/30 无公开构造器，该区间的 NR 回放受平台限制不可实现（不影响 Android 11+ 主流机型）。
- **基站只读系统缓存。** 按 AOSP 契约，target Q+ 调用 `getAllCellInfo()` 只返回缓存，需 `requestCellInfoUpdate()` 主动请求。现改为异步请求 + 超时，失败时才回落缓存并明确标注为「缓存数据」。
- **保存失败仍提示「已采集」。** 原 `FingerprintStore.save()` 吞掉写入异常只记日志，调用方照常返回成功。现 `save()` 返回 `Boolean` 并改为原子写（临时文件 + `renameTo`），采集返回 `CaptureOutcome(saved, saveError)`，界面据此区分「已保存」「部分采集」「采集失败」。
- **同名重采后列表不刷新。** 原实现只在文件名列表变化时重载摘要，而同名覆盖后列表完全相同，导致旧摘要继续显示。现采集成功后强制重载，并把默认名称精度从分钟提升到秒，降低撞名概率。
- **采集可能被自身模拟污染。** 原实现只清理一次 hook 状态并等待 1.5 秒，未停止仍在注入的定位服务。现检测采集窗口内是否仍被注入，污染风险作为 `mockNotStopped` 暴露给界面，并在采集对话框中对「虚拟定位运行中」给出明确警告。
- **采集对话框在小屏/大字号下按钮不可达。** 原表单无滚动、无 IME 避让，键盘弹出会顶掉确认按钮。现支持滚动与键盘避让，窄屏下经纬度输入自动改为纵向堆叠，并逐字段显示范围错误原因。
- **摇杆尺寸上限不一致。** 界面滑块上限为 220 dp，而服务端读写均按 80–240 dp 收敛，存过 240 的用户在界面上会被卡在 220 且拖不回原值。现统一为 80–240 dp。
- **「常驻前台通知」把权限状态说成服务状态。** 该项只检查通知权限，却显示「运行中」。现改为「已允许」，不再把权限等同于服务运行。
- **系统防护分组头误用加号图标。** 「使用指南」不是新增动作，现不再挂加号图标。

### 变更 (Changed)

- **全应用界面统一（精致玻璃风）。** 沿用既有 Aurora 背景、Liquid Glass 与 iOS 风格设计系统，不改变品牌与导航架构，四个主 Tab（定位 / 路线 / 功能 / 关于）及全部现有功能入口保持不变。
  - 新增 `ScreenInsets`：底部留白改由底栏真实几何与系统导航栏实时推导，替换各页写死的 140 / 160 / 100 / 48 dp 与 `navBar + 94 dp`（后者与底栏实际实现相差 16 dp）。
  - 新增 `Modifier.minTouchTarget()`：把小于 48 dp 的可点击元素（启用 / 删除 / 清除等）抬到可命中尺寸。
  - `Theme.kt` 将 `IosTypography` 映射进 `MaterialTheme.typography`，消除两套字号并存的根因；`IosPrimaryButton` 增加 `enabled` / `loading`，`IosStatusBadge` 增加 `tone`，`IosSearchField` 支持标准与紧凑两种规格，`IosGroupHeader` 支持自定义链接图标。以上均为向后兼容扩展。
  - 语义色统一：新增 `IosSemanticColors`（danger / warning / success / info 的深浅档），替换页面中硬编码的 `#FF3B30` 与自定义橙色。
  - 功能区：常显的反检测警告条改为可折叠入口，不再压过主控操作；分组头统一；指纹列表补充采集时间、实地坐标与空态；「启用 / 已启用」拆分为状态徽章与动作按钮，删除改为二次确认。
  - 定位 / 路线：统一搜索框与顶部信息层级，搜索结果补充空态与错误态承载，路线流程补充阶段标识与完成 / 异常摘要，运行中数字改用等宽样式。
  - 路线库：内容宽度约束与其他页对齐，管理操作收进更多菜单，两种空态文案修正（原文案提到并不存在的「地图」标签）并各自给出 CTA，补充显式返回按钮。
  - 关于：视觉设置、壁纸、数据管理与版本更新提前，品牌介绍与架构说明下移或折叠，内容全部保留可达；卡片与弹窗规格统一。
  - 弹窗规范：短确认 / 输入用 24 dp 圆角，长表单 / 列表用 32 dp 圆角 sheet；长内容支持滚动与 IME 避让。保留更新对话框「下载中不可关闭」与错误重试的既有行为。

### 测试 (Tests)

- 单元测试从 70 个增至 101 个，全部通过。新增覆盖：指纹存储的旧 JSON 兼容（缺字段必须为「未知」而非 0）、`null` 集合容错、未知状态名归一、NR NCI 超过 `Int.MAX_VALUE` 的 36-bit 值往返不截断、缺 `nci` 键必须解析为 null、混合 LTE+NR 列表构造。

## [2.0.0] - 2026-10-09

> 系统层 Hook 的全链路修复版：逐一核对 Android 11–14 AOSP 定位框架源码，修掉长期静默失效的 hook 与坐标系错配；新增「环境指纹」实地采集与回放；把 Wi-Fi / 基站伪造从「清空」改为「自洽」。

### 新增 (Added)

- **环境指纹（实地采集 + 回放）。** 在真实地点采集周边 Wi-Fi、基站、蓝牙与已配对设备快照，之后在这些地点启用虚拟定位时按距离重放。回放覆盖 `WifiManager.getScanResults` / `getConnectionInfo`、`TelephonyManager.getAllCellInfo` / `requestCellInfoUpdate`、`BluetoothLeScanner.startScan` 与 `ScanCallback.onScanResult` / `onBatchScanResults`、`BluetoothAdapter.getBondedDevices`。
  - 采集入口位于「定位」页新增的「环境指纹」区块，可命名、可指定采集点坐标、可启用 / 停用 / 删除。
  - 指纹落盘于 `filesDir/fingerprints/<id>.json`，经 root 导出至 `/data/local/tmp/fakegps_fp_<id>.json` 供 hook 侧读取；id 通过 `setprop debug.fakegps.fingerprint_id` 发布，并以 `Settings.Global.fake_gps_fingerprint_id` 作为无 root 回退。
  - RSSI 按自由空间路径损耗重标定（`RSSI_B = RSSI_A − 20·log10(d_B/d_A)`，衰减上限 35 dB），时间戳一律重写为当前时刻（`ScanResult.timestamp` 为微秒、`CellInfo.setTimeStamp` 为纳秒）。
- **新增 70 个单元测试（5 个测试类，全部通过）。** 覆盖坐标系转换（含 5 个城市的独立参考值往返）、运动学引擎（哈弗辛距离、外接圆半径退化、曲率限速、OU 高程）、指纹 RSSI 重标定（边界、上限、已连接 AP 底噪）、路线模型（分段距离累加、跨换日线、重复点、多应用分流 key 唯一性）、语义化版本比较（数值序而非字典序、`v` 前缀、缺段补零、预发布与构建元数据）。
- **内置更新（OTA）改为自有服务器分发。** 原先依赖 GitHub Release API（未认证仅 60 次/小时、国内常被墙），为绕过限制还接入了 4 个第三方加速镜像（`ghproxy.net` / `gh-proxy.com` / `gh.llkk.cc`）—— 任何一个镜像被劫持都会污染整条更新链路。现改为：优先读取自有服务器的更新清单，GitHub 仅作兜底。

  - 清单地址：`https://aqvtc.icu/downloads/latest.json`（与仓库 `version.json` 同源）。
  - 下载源顺序：自有服务器版本化文件 → `latest.apk` → jsDelivr → 加速镜像 → GitHub。
  - 下载完成后**先校验清单声明的 SHA-256，再校验签名**：签名只能证明「是谁签的」，哈希能证明「就是这一个文件」，两者叠加把「信任第三方镜像」降级为「信任签名 + 哈希」。
  - 更新来源会在界面上标明（官方服务器 / jsDelivr CDN / 加速镜像 / GitHub），便于判断当前走的是哪条链路。

- **新增联系方式。** 支持在 App 内直接反馈问题：

  - 「官方主页 / 联系与反馈」分区显示邮箱 `2224958076@qq.com`，提供**复制邮箱**与**一键发送邮件**（自动带上版本号的反馈主题）。
  - 原「GitHub 源码仓库」分区改为「官方网站」—— 更新与下载的主入口已迁移到官网。
  - 「查看 GitHub Releases」按钮改为「查看更新日志」，指向官网更新日志。
  - 官网页脚与下载区同步展示联系邮箱。
  - OTA 清单新增 `contact` 字段，便于后续扩展。

- **新增 `/data/local/tmp` 配置通道。** 见下方「修复」中对 SELinux 的说明。

### 修复 (Fixed)

- **坐标系错配，导致虚拟位置整体偏移数百米至 1.3 公里。** `AMapLocation` 对外契约是 GCJ-02、`BDLocation` 是 BD-09、`TencentLocation` 是 GCJ-02，而原实现一律注入 WGS-84，被各 SDK 再转换一次后偏差翻倍。实测设置点 `39.9042, 116.4074`（WGS-84）经百度 SDK 上报为 `39.91187, 116.420032`，即「设置点转 BD-09」的结果，与设置点相距约 1.37 km。
  - 修复方式：在 hook 侧内联 WGS-84 → GCJ-02 / BD-09 转换，按各 SDK 契约注入；`AMapLocation.getCoordType()` 一并返回 `GCJ02`。
  - 修复后：各 SDK 拿到的坐标与虚拟点一致，不再二次偏移。
- **mock 标记清除代码在全部受支持机型上从未生效。** 原实现反射写 `Location.mIsFromMockProvider` 字段，而该字段在 Android 10（API 29）已被 `mFieldsMask` 的 `HAS_MOCK_PROVIDER_MASK` 位取代，Android 12 起公开 API 更名 `setMock()`。项目 `minSdk = 29`，因此该反射在所有目标机型上都抛 `NoSuchFieldException` 并被 `runCatching` 吞掉。
  - 修复方式：按 API 分级调用 —— API 31+ 用 `setMock(false)`，API 29/30 用 `setIsFromMockProvider(false)`，更早版本才回退到字段赋值；失败日志级别由 `DEBUG` 提升为 `WARN`。
  - 同时删除 App 侧 `MockLocationEngine` 中同样失效的字段反射（死代码）。
- **Android 11 上定位服务与 GNSS 的 hook 全部未命中。**
  - `LocationProviderManager` 在 Android 11 是 `LocationManagerService` 的**内部类**（`com.android.server.location.LocationManagerService$LocationProviderManager`），原候选类名 `com.android.server.location.LocationProviderManager` 与 `...provider.LocationProviderManager` 均不匹配。已补齐该内部类名。
  - GNSS 合成所用的 `onReportGnssStatus` 方法名在 Android 11 / 12 / 13 / 14 的 AOSP 源码中**均不存在**（已逐版本 grep 核对）。已按实际方法名重写：Android 12+ 走 `GnssStatusProvider.onReportSvStatus(GnssStatus)`，Android 11 走 `GnssStatusListenerHelper.onSvStatusChanged(int, int[], float[], float[], float[], float[], float[])`，并按 AOSP 位编码手写 PRN 标志位。
  - 修复前表现：室内场景读到真实 0 星，或合成逻辑静默不执行。
- **配置通道在 Android 11+ 被 SELinux 拒绝，导致 hook 读到过期数据。** `XSharedPreferences` 读取 `/data/data/<pkg>/shared_prefs/hook_config.xml` 时，`system_server`（`u:r:system_server:s0`）访问 `app_data_file` 被拒，logcat 可见 `avc: denied { open } ... tclass=file`。
  - 修复方式：新增 `/data/local/tmp/fake_gps_hook.json` 通道（`shell_data_file`，`system_server` 可读），并在 `HookConfigProvider` 的 root 同步命令中一并写入。
- **「有 GPS 星数却零 Wi-Fi、零基站」的物理矛盾。** 原实现把 `WifiManager.getScanResults` / `WifiServiceImpl.getScanResults` / `TelephonyManager.getAllCellInfo` / `getNeighboringCellInfo` 一律置空。真实设备在有 GPS 定位的同时不可能扫不到任何 Wi-Fi 与基站，这一矛盾本身就是最强的伪造特征。
  - 修复方式：移除全部置空逻辑，改为指纹回放；**读不到指纹时不做任何修改**，让真实值透出（返回空列表比返回真实值更可疑）。
- **BSSID 遮蔽使用了 AOSP 的「权限不足」哨兵值。** 原实现把 BSSID / MAC 统一写成 `02:00:00:00:00:00`，而 AOSP 明确将该值定义为「调用者权限不足」的指示（`WifiInfo.DEFAULT_MAC_ADDRESS`）。调用方看到它即可推断出有 hook 介入。
  - 修复方式：保留真实 OUI 前三字节、仅随机化后三字节，表现为「切换到同厂商的另一台 AP」；无真实值时生成合法的本地管理地址。
- **写入了 AOSP 中不存在的 extras 键。** 原实现写入 `mockLocation`、`beidou_satellites`、`gps_satellites`。经 grep 核对，AOSP 全版本只有 `GnssLocationProvider` 写入的 `satellites` 一个键；主动写入未知键等于留下明确标记。
  - 修复方式：只保留 `satellites`。
- **`AMapLocationQualityReport.isInstalledHighDangerMockApp()` 未覆盖。** 该方法会扫描本机包名，而本模块的 `AndroidManifest.xml` 中声明了 `ACCESS_MOCK_LOCATION` 与 `xposedmodule` meta-data，属静态可扫特征。已补充 hook 返回 `false`，并一并覆盖 `getGPSSatellites` / `getGPSStatus` / `getAdviseMessage`。
- **`getSystemProperty` 在目标应用进程中不可用。** 原实现用 `Class.forName("android.os.SystemProperties")` 反射读取，该 API 属 hidden API，在 `targetSdk >= 28` 的目标应用进程中会被拦截（`system_server` 内不受影响），导致最快的配置通道静默失效。
  - 修复方式：三级回退 —— 引导类加载器 → `XposedHelpers.callStaticMethod`（LSPosed 提供 hidden-API 豁免）→ 放弃并记录日志。
- **重复的配置通道读取代码。** `/data/local/tmp/fake_gps_hook.json` 的读取块在 `getGlobalActiveLocation` 中出现两次，第二段为不可达的冗余分支。已合并为一段。
- **`cachedLocation` 的检查与使用之间存在竞态（可致 `system_server` 崩溃）。** 该字段被 binder 线程、`fakeloc-push` 与 `fakegps-ble-push` 两个守护线程并发读写，却没有 `@Volatile`；在 `!= null` 判断与随后的 `!!` 之间，另一线程可把它置空（所有 expired / inactive / stale 分支都会写），从而在 `system_server` 或被 hook 的应用进程内抛 `NullPointerException`。ARM64 上非 volatile 字段的重复读取本身也不保证稳定。现加 `@Volatile` 并改为先取一次快照再判断。
- **GNSS 星历 hook 未按参数个数做保护。** `hookAllMethods(helperClass, "onSvStatusChanged", …)` 会挂上该名字的**全部重载**；厂商分支常同时提供 1 参 `onSvStatusChanged(GnssStatus)` 与 7 参版本，对 1 参版本写 `args[1..6]` 会抛 `ArrayIndexOutOfBoundsException` 并抛进框架的 GNSS 分发链。现于写参数前判 `param.args.size < 7`。
- **四个 hook 去重表不是线程安全的。** `hookedBleCallbackClasses` / `hookedListenerClasses` / `hookedGnssCallbackClasses` / `hookedTencentListenerClasses` 原为普通 `mutableSetOf`，而它们的写入来自被 hook 的应用线程（`BluetoothLeScanner.startScan`、`requestLocationUpdates`、`registerGnssStatusCallback`）。`contains` + `add` 非原子且 `HashSet` 非线程安全，可能重复安装 hook（双重伪造、回调重复）或损坏表结构（在被 hook 方法内抛 `ConcurrentModificationException`）。现改用 `ConcurrentHashMap.newKeySet()` 并把 `contains`+`add` 合并为单次原子 `add`。
- **`activeProviders` 在锁外被迭代。** 该集合为 `Collections.synchronizedSet`，而 `inject()` 未加 `@Synchronized` 却执行 `toList()`（即迭代），`register()` / `unregister()` 则由 `inject()` 自身递归调用、也被前台服务从其它线程调用 → `ConcurrentModificationException`（被 `logFailure` 吞掉，症状是该 tick 静默不注入）。现改用并发集合，可安全迭代。
- **环境指纹缓存的三个 `@Volatile` 字段构成非原子守卫。** `cachedForId` 在 `cached` 之后写、`lastReadAt` 在解析之前写，分发线程与 BLE 推送线程竞争时可观察到「新 id + 旧指纹」，于是把**上一个坐标**的 Wi-Fi / 基站列表回放给新坐标 —— 正是该模块要消除的物理矛盾。现改为单个不可变快照对象，id / 时间 / 指纹一起原子替换。
- **Android 13+ 上 9 参 `CellIdentityGsm` / `CellIdentityWcdma` 构造器已不存在。** AOSP T 给这两个隐藏构造器追加了 `Set<ClosedSubscriberGroupInfo>` 参数（9 参 → 10 参），在 API 33/34 上按 9 参调用会抛 `NoSuchMethodError` 并被外层 `runCatching` 吞掉，该基站被静默丢弃 —— 回放出的指纹又变成「有 GPS 星数却没有 GSM / WCDMA 基站」。现按类实际声明的构造器参数个数择优，并保留历史签名的回退。
- **`XposedStatusHelper` 使用了错误的 ContentProvider authority。** 原值 `com.mockrun.app.provider` 从未在 manifest 注册（实际为 `com.mockrun.app.hook.provider`），每次调用抛 `IllegalArgumentException` 并被 catch 吞掉，导致该回退分支永远返回 false —— 模块其实已生效、只是心跳尚未写入时，UI 会误报「LSPosed 未激活」，把用户引向重复启用一个正常工作的模块。
- **`PermissionHelper` 把任何异常都当作「已设为模拟位置应用」。** 探针 `addTestProvider` / `removeTestProvider` 未放在 `finally` 中：若上次探测在两步之间进程被杀，provider 会残留，此时 `addTestProvider` 抛的是 `IllegalArgumentException`（"already exists"）而非 `SecurityException`，落入 `catch (e: Exception) { true }` 返回 true。于是 `checkPrimaryPermissions` 返回 `NONE`、跳过配置引导，之后注入失败时报的是不相干错误，而界面一直声称配置就绪。现在先 `remove` 清理、清理放入 `finally`、且只把「add 成功」视为通过。
- **路线模拟在极低速下永久空转。** `nextDynamicSpeed` 对 `baseSpeedMs <= 0.1`（≤ 0.36 km/h）返回 `0.0`，导致 `distThisTick = 0`、`covered` 永不推进、`while (covered < totalDistance)` 永不退出：每秒发射一个完全相同的点，`isCompleted` 永不触发，前台服务永不结束，24 小时 `PARTIAL_WAKE_LOCK` 持续持有。触发路径为文档中写明的 `am broadcast -a com.mockrun.app.ACTION_SET_SPEED --ef extra_speed 0`。现给每 tick 距离设 0.3 m 下限。
- **GPX 导入泄漏文件描述符。** `RouteSimulationScreen` 取到 `InputStream` 后从不关闭（同项目的 `MapScreen` 用的是正确的 `?.use{}`）。累积后 `EMFILE`，随后连路线库与地图瓦片都无法打开。现改为 `?.use { … }`。
- **摇杆服务的复活闹钟永不取消。** 从最近任务划掉应用后，500 ms 后闹钟会把摇杆服务拉回来，悬浮窗与伪造定位一起恢复 —— 与 `MockLocationService.onTaskRemoved` 注释中声明已修复的症状完全一致（后者当时只改了自己，漏了这个服务）。此外 API 31+ 上由闹钟在后台启动 `location` 型前台服务会在 `onCreate` 抛 `ForegroundServiceStartNotAllowedException`。现改为与 `MockLocationService` 对齐：划掉即真正停止，不调度复活。
- **点击回调中对 `collectAsState()` 委托值使用 `!!`。** `RouteSimulationScreen` 的「开始模拟路线」与 `MapDialogs` 的「定位」按钮在组合期判定非空，却在稍后的点击 lambda 中重新读取该委托；`clearWaypoints()` / `deleteRoute()` / 「清除」按钮可在这两次读取之间把状态置空，导致点击时抛 `KotlinNullPointerException`。现改为组合期取局部快照。
- **删除正在使用的路线后点「开启模拟」会崩进程。** `MapScreen` 的 `LaunchedEffect` 只在航点数 ≥ 2 时把 `routeStage` 置为 `READY`，却没有在航点数回落时退出 `READY`。触发路径：路线页 → 2 个以上航点 → 完成规划 → 点书签 → 删除当前路线（内部调用 `clearWaypoints()`）→ `selectedRoute` 变 null、`drawnWaypoints` 变空，但按钮仍可用 → 点击后用空航点构造 `Route` → `RouteSimulator.simulateRoute` 的 `require(size >= 2)` 抛 `IllegalArgumentException`，而该异常发生在 `MockLocationService.serviceScope.launch` 内、无 `CoroutineExceptionHandler` 兜底，直接崩进程。三层同时修复：`LaunchedEffect` 补 `else if (size < 2)` 退回 `SELECTING`；`RouteSimulator` 改为返回空 flow 并记 WARN，不再 `require`；`RouteBottomPanel` 的「开启模拟」按钮加 `enabled = waypoints.size >= 2`。
- **导出 GPX 会抛 `TransactionTooLargeException`。** `RouteLibraryScreen` 把整份 GPX 文本放进 `Intent.EXTRA_TEXT`，而 `exportRouteToGpx` 每点约 82 字节且无上限 —— 1 万点的轨迹约 820 KB，经 Binder 打包成 UTF-16 后约 1.6 MB，超过事务上限。现改为写入 `cacheDir/gpx/` 并通过 `FileProvider`（`EXTRA_STREAM` + `FLAG_GRANT_READ_URI_PERMISSION`）分享，外层包 `runCatching` 并在失败时提示。
- **自定义壁纸在主线程解码与复制（ANR 风险）。** `BackgroundThemeManager.setCustomWallpaper` 由 `rememberLauncherForActivityResult` 回调调用，该回调跑在主线程，复制一张 3–25 MB 的照片会卡住 UI；`AppBackground` 的 `produceState` 同样在 Main 上执行 `BitmapFactory.decodeFile`，全尺寸解码在 4000×3000 的照片上约占 48 MB 堆内存。现 `setCustomWallpaper` 改为 `suspend` 且内部切 `Dispatchers.IO`（调用方 `AboutScreen` 用已有的 `scope` 启动），解码改到 IO 并按 1080×2400 目标做 2 的幂次下采样。
- **`downloadState` 的 `when` + `as` 双重读取存在 `ClassCastException` 风险。** `AboutScreen` 的 `when (downloadState)` 与分支内的 `downloadState as DownloadStatus.X` 是两次独立读取，而该状态由 `VersionSyncManager` 在 `CoroutineScope(Dispatchers.IO)` 上写入；若期间状态被改写，强转会抛 `ClassCastException` 并崩在组合阶段。现改为在 `when` 前取一次局部快照，三个分支全部改用该快照。
- **「打开关于页闪退」：更新状态的判定与强转是两次独立读取。** `AppNavigation` 里写的是 `if (showUpdatePrompt && updateStatus is HasUpdate) { ... (updateStatus as HasUpdate).info }` —— `updateStatus` 是 `by` 委托的 Compose `State`，由 `VersionSyncManager.checkForUpdates()` 写入，`is` 判定与 `as` 强转是两次独立读取：判定通过后、强转之前若状态被改写（例如用户同时点了「检查更新」，状态回到 `Checking`），强转即抛 `ClassCastException`，且发生在导航层的组合期，整个界面挂掉。
  <ul class="cl-ul cl-ul--sub">
  <li>该缺陷长期存在，但原先更新检查走 GitHub API，国内 10 秒超时后状态停在 `Error` 分支，很难命中 `HasUpdate` 分支；改为自有服务器后响应降到毫秒级，`Idle → Checking → HasUpdate` 快速连续翻转，才稳定触发。</li>
  <li>修复方式：先取一次快照，判定与取值同源 —— `val statusSnapshot = updateStatus`，随后只使用该快照。</li>
  <li>同时统一 `AboutScreen` 内的读取：原先 4 处判定读 `syncState`、取值读另一份快照，虽同一重组内一致，但混用会掩盖同类问题，现全部走同一份快照。</li>
  <li>顺带修正：「联系与反馈」卡片补上 `hazeState = pageHaze`，与页面其它 10 张卡片一致（此前漏传会走不透明兜底分支）。</li>
  <li>新增 8 个回归用例，其中 `two independent reads can throw ClassCastException when state flips` 复现了缺陷本身，证明两次独立读取确实抛异常。</li>
  </ul>
- **地图单击添加路点的分支不可达。** `MapScreen` 用恒为 `false` 的 `isContinuousDrawMode` 控制 `MapEventsReceiver.singleTapConfirmedHelper` 里的 `addWaypoint` 分支，导致点地图没有任何反应 —— 路点只能靠「添加第 N 点」按钮取当前中心点逐个加，而界面也没有任何文案提示可以点地图。现改为直接由「路线页 + `SELECTING` 阶段」推导，与该阶段显示的「添加第 N 点」语义一致。
- **摇杆尺寸在两处 UI 显示不一致。** `LocationMockScreen` 的滑块初值写死 `140f`，而 `FloatingJoystickService` 的默认值与持久化值为 `130`（`coerceIn(80, 240)`），于是应用内显示「140 dp」而悬浮窗实际渲染 130 dp，只有用户拖动滑块后才会同步。现改为读取该服务使用的同一份 `SharedPreferences`（复用 `FloatingJoystickService.PREFS_NAME` / `KEY_JOYSTICK_SIZE` 常量，不再另写一份字面量）。
- **不可达页面 `RouteSimulationScreen` 携带的三处缺陷。** 该 composable 全仓库无调用点（`AppNavigation` 的 `Screen.RouteSimulation` 别名从未被用作调用点），以下问题在其被接线前属潜在缺陷，一并修掉：(1) GPX 解析在 `ActivityResult` 回调（Main.immediate）中执行，大型文件会卡住 UI，且成功 Toast 无条件弹出 —— 少于 2 点的 GPX 不会入库却提示「导入成功」；现解析改到 IO，并让 `MapViewModel.importGpx` 回调解析点数，UI 据此区分成功与「点数不足」。(2) 进度条 `onValueChange` 直接接 `seekTo`，每次指针移动都触发 `startForegroundService(ACTION_SEEK)` → 服务端 `currentSessionId++` → 取消并重启整条模拟 flow，拖动一次重启几十次；现加本地拖动状态，`onValueChangeFinished` 才真正 seek。(3) 速度输入框在 `onValueChange` 中被格式化回写，输入 "12.5" 时打到 "12." 会被前一次的 "12" 覆盖，最终可能变成 "125"；现 `applySpeed` 增加 `syncInputField` 参数，输入框路径传 `false`，仅预设档位与滑块回写。

### 修复（第二轮审查，共 9 项）

- **地图页「复位到真机位置」会静默掐断悬浮摇杆的定位注入。** `MapFloatingActions` 的复位按钮无条件调用 `MockLocationEngine.forceCleanAllTestProviders`，而该函数会移除 GPS / NETWORK / PASSIVE / fused 四个 test provider。悬浮摇杆持有另一个 `MockLocationEngine` 实例、其 `isRegistered` 仍为 `true`，而 `inject()` 只在 `!isRegistered || activeProviders.isEmpty()` 时才重新注册 —— 条件恒为 false，于是此后每次 `setTestProviderLocation` 都抛 `IllegalArgumentException` 并被内部 `runCatching` 吞掉：界面显示摇杆开启、浮窗仍在移动，但不再注入任何位置，直到服务重启。项目另外三处调用点都带 `if (!stateRepo.isJoystickActive.value)` 守卫，此处漏了。现补上同样的守卫。
- **一次「复位」触发两路查询，迟到的回调会把准星拽回。** `requestFreshLocation` 本身会同步回调一次，并在 provider 回调里再回调一次（取消信号挂 15 秒），而复位按钮又独立查询 `getRealDeviceLocation` 并第二次调用 `onResetToRealLocation`。用户在复位后重新瞄准时，迟到的回调会覆盖其操作。现改为单路回调。
- **应用选择器的搜索会静默覆盖分类筛选。** 在「系统应用」分类下搜索一个用户应用时，原实现在本分类无匹配后回落到全量搜索，于是列表显示用户应用、分段控件仍高亮「系统应用」，而「已筛选 N 个应用」与各分类计数都与可见列表矛盾。现只在本分类内搜索（空态已提供「以包名添加」入口）。
- **`RouteConfigDialog` 的 `remember` 缺键，root 探测结果被锁死。** `isRootAvailable` 由 ViewModel 异步探测，首帧为 `false`；无键的 `remember` 会把步频开关永久锁在关闭态，探测晚于首帧落地时开关显示关闭而步频实际已开启；调用方改速时滑块也会回弹。现改为 `remember(currentSpeed)` / `remember(isCadenceEnabled, isRootAvailable)`。
- **排查弹窗向外来作用域投递协程。** `WeChatTroubleshootDialog` 接收调用方的 `CoroutineScope`，在其中运行 root 探测与 `disableWifiBluetoothScan`。关闭弹窗不会取消任务（su 命令照跑、Toast 照弹），而调用方销毁时又会在 `settings put` 序列中途取消它。现改为弹窗自持 `rememberCoroutineScope()`，并用 `NonCancellable` 保护已授权的 su 序列，避免「设置写了一半」。
- **下载更新后连弹两次系统安装界面。** `VersionSyncManager.startDownload` 在成功后自动调用 `installApk`，而 `AppUpdateDialog` 的 Success 分支同时提供「立即安装」按钮再调一次；状态长期停留在 Success，按钮永不消失。现移除管理器内的自动安装，统一由用户点按钮触发。
- **Android 12+ 选「大致位置」会导致应用永久卡在待机。** `PermissionHelper.hasLocationPermission` 只检查 `ACCESS_FINE_LOCATION`，而 Android 12+ 的位置权限弹窗允许用户选「大致位置」，此时只授予 `ACCESS_COARSE_LOCATION`。于是 `checkPrimaryPermissions` 返回 `LOCATION_PERMISSION_MISSING`，`PermissionCoordinator` 与 `SimulationViewModel` 全部提前返回，模拟与单点伪装永远无法启动；而 `MainActivity` 是一次性同时请求 FINE + COARSE、只在一个缺失时才重弹，所以选过「大致位置」的用户不会再被提示，只能自己去系统设置里改。现改为 `FINE || COARSE` 任一授予即通过，并新增 `hasOnlyCoarseLocation` 供 UI 给出针对性提示。虚拟定位本身不依赖高精度：注入坐标由用户指定，与设备实际精度无关。
- **底栏毛玻璃「穿模」。** 底栏位于 `LocalHazeState provides null` 块之外，因此解析到外层 `hazeState`，而外层的 `hazeSource` 挂在包含 `MapScreen` 原生 `AndroidView` 地图的区域上。Haze 只能捕获 Compose 自身绘制的内容，遇到 `AndroidView` 会录到空图层 —— 模糊结果为空、半透明底板下真实地图直接透出。底栏容器色 `GlassBgBar` 的 alpha 为 0.722，低于「不透明兜底」的 0.90 阈值，因此拿不到那条兜底路径。现将底栏也用 `CompositionLocalProvider(LocalHazeState provides null)` 包裹，与 `MapScreen` 的处理方式一致。

### 优化 (Changed & Performance)

- **静止抖动由白噪声改为 Ornstein-Uhlenbeck 过程。** 原实现每个 tick 独立重摇 ±0.000002°（约 ±0.22 m），散点构成半径 0.22 m 的圆，比真实 GPS 稳定得多。现改为带惯性的均值回归过程（保留系数 0.92），稳态半径约 4 m，符合真实 GNSS 静止误差分布（开阔地典型水平误差 3–8 m）。
- **root 同步节流窗口由 1200 ms 收紧至 250 ms。** 摇杆与路线模拟下位置每秒变化多次，1.2 s 窗口会让 `system_server` 读到明显滞后的坐标。250 ms 为 `su` 进程创建开销下的实用下限。
- **默认值不再伪造为「更可信」的固定值。**
  - 海拔：不再在缺失时补 `200.0` m。上海、广州、天津等平原城市真实海拔均在 10 m 以内，上报 200 m 是明显异常；现改为移除该字段。
  - 方位角 / 速度：不再在 0 值时补 `1.2f`。静止时 0 是合法值，补成非零恒定值反而意味着「持续移动却无位移」；`bearing` 改为按包名派生稳定但非恒定的值。
  - 星数：由固定 `20` 改为 18–22 区间随机。

### 安全 (Security)

- **减少可被静态扫描的指纹面。** 移除对 AOSP 哨兵值的使用、移除未知 extras 键、移除空列表伪造；`AMapLocationQualityReport` 的危险应用检测返回值已覆盖。

### 文档 (Documentation)

- 新增官网入口与官方 APK 下载地址说明（见 [README](README.md)）。
- 修正 README 中过时的工具链版本（Kotlin 1.9.22 → 2.0.21，Compose BOM 2024.02.00 → 2024.10.01）。
- 版本号统一为 `2.0.0`（`versionCode = 40`）。

### 兼容性说明 (Compatibility)

- **无破坏性变更。** 应用 ID 保持 `com.mockrun.app`，`minSdk = 29`、`targetSdk = 34` 不变，签名密钥与历代版本一致，可直接覆盖安装，用户数据（路线、多应用分流规则、设置）全部保留。
- 环境指纹为**可选功能**：未采集指纹时，Wi-Fi / 基站 / 蓝牙相关 hook 不介入，行为与 1.x 一致（除不再清空扫描结果）。
- 指纹需要 root 才能导出到 `/data/local/tmp`；无 root 时启用会提示失败并保持停用状态。

### 已知限制 (Known Limitations)

- **传感器伪造未实现。** `SensorMockEngine` 仍为内存状态机，不写入 `SensorManager`。原因：只读传感器在 Android 上无法 hook 出可信数据 —— `SensorEvent` 由 HAL 直接投递，Java 层只能修改已投递的值，而加速度计的噪声分布本身是硬件特征，人工噪声比真实噪声更规律，反而成为更强的指纹。做对需要写入 HAL，超出模块范围。
- **`development_settings_enabled` 仍会被写入**（仅 `RootSuBridge` 在需要 appops 授权时）。该值在开过开发者选项的设备上本就为 1，删除会导致部分 ROM 上 appops 授权失败，故保留。

---
## [1.6.1] - 2026-10-07

> 基于设计规范 v1.7.0 的全量 UI 重构与真毛玻璃落地，并修复浅色主题下部分组件不跟随系统明暗的问题。

### 新增 (Added)

- **真毛玻璃（Liquid Glass）落地。** 接入 Haze 1.0.0，对底部 Tab 栏、地图浮层与滚动页卡片做 GPU 高斯模糊（blur 30 / saturate 180%），玻璃具备真实背景折射、1px 8% 白描边与顶部内高光。API 31 以下由 Haze 自动降级为磨砂 tint 板，不会崩溃。
- **设计系统 v1.7.0。** 新增 `AppShapes`（66 / 36 / 32 / 24 / 22 / 16 / 13 / 9 圆角阶梯）与 `AppSpacing`（8pt 网格 + 页面 / 地图 / 滚动页三档底部预留）；新增一批语义化组件：`IosPageHead`、`IosAlertBanner`、`IosGlassDock`、`IosChip`、`IosStatusBadge`、`IosKvRow`、`IosSearchField`、`IosCenterPin` 等。

### 变更 (Changed)

- **品牌色重标定。** `#007AFF` → `#2F7BFF`，并同步扩展背景层级（`bg1` / `surface2` / `surface3`）、描边（`line` / `lineSoft`）与玻璃三件套（`glassBg` / `glassLine` / `glassHighlight`）；明暗两套语义调色板并行演进。
- **排版与圆角收敛。** 全工程 146 处零散圆角归一到设计系统阶梯（刻意的大圆角不动）；页面头部统一 `IosPageHead`；分组标题统一 `IosSectionHeader`；底部 Tab 栏改为 72dp 高、r36 浮空玻璃药丸。
- **地图页布局重排。** 顶栏改玻璃面板（34dp 圆角图标 + 双行标题），缩放与动作按钮合并为右侧单列控件组，底部抽屉整体玻璃化。
- **工具链升级。** Kotlin 1.9.22 → 2.0.21，KSP → 2.0.21-1.0.28，Compose BOM 2024.02.00 → 2024.10.01，Hilt 2.50 → 2.52，新增 Haze 1.0.0。AGP 8.2.2 / Gradle 8.4 / compileSdk 34 / minSdk 29 保持不变。

### 修复 (Fixed)

- **浅色主题下底栏与地图图钉提示条仍为深色。** 该两处写死了深色常量（`DesignTokens.GlassBgBar` 与 `Color(0xDB0A0D16)`），绕过了语义调色板，导致系统切到浅色后不跟随。现改为主题化 token（新增 `glassBgBar` / `pinTipBg`），并给提示条补 7dp 投影以保证浅色胶囊在浅色地图上的边界感。
- **浅色主题下底栏前景对比度不足。** 未选中项原用 `--t3`（`#8894A8` @50%），在白色玻璃上合成仅 `#C3C9D3`；选中项原用**固定**浅蓝 `#6BA5FF` —— 两者在白底上均难以辨认。现按明暗分别取 `.text2` 与 `--brand`，深色主题取值不变。
- **地图浮层穿模。** 地图由 `AndroidView` 承载原生 `MapView`，不在 Compose 绘制树内，Haze 录到的是空图层：模糊结果为空，半透明底板下真实地图与右侧按钮列直接透出。现将「无可用模糊源」时的兜底由半透明改为**不透明磨砂板**，并移除地图页那套无效的模糊源接线（避免为永远捕获不到的空图层白烧 GPU）。

## [1.6.0] - 2026-09-21

> P0 架构重构与性能深度优化：彻底消除 UI 线程阻塞与 1Hz 高频序列化风暴，建立会话管理与生命周期解耦机制。

### 优化与重构 (Refactored & Optimized)

- **消除 UI 线程阻塞。** `SimulationViewModel` 中彻底移除 `runBlocking(Dispatchers.IO)`，改用全异步 `viewModelScope.launch` 与 `withContext(Dispatchers.IO)` 校验并授权权限；引入 Job 追踪取消旧请求，杜绝快速点击时 UI 掉帧卡死及 ANR 风险。
- **消除每秒序列化风暴。** 重构 `MockLocationService` 模拟状态持久化机制。全量 `Route` 仅在启动模拟时序列化一次，在 1Hz 模拟主循环 tick 中仅写入轻量进度与速度（`saveSimulationProgress`），彻底消除 `ObjectOutputStream` + Base64 + `SharedPreferences` 在主循环中的持续 GC 与 I/O 抖动。
- **引入会话管理机制。** 在 `MockLocationService` 中引入 `currentSessionId`，在启动模拟、单点模拟、变速、进度跳转、停止时自增更新。模拟轮询与单点轮询严格校验会话 ID，避免快速点击或网络延迟导致旧协程残余点继续注入与坐标竞态跳变。
- **Provider 生命周期与变速/Seek 解耦。** `mockEngine.register()` 改为仅在未注册时调用，变速与进度拖动不再反注册/重新注册系统测试提供商，避免频繁触发系统位置提供商广播与位置闪烁。
- **区分用户主动停止与系统异常回收。** 引入 `userStopped` 状态标记，仅在用户主动点击停止或最近任务划掉时清除持久化状态；系统因 LMK 杀掉服务时完整保留恢复点，支持 `START_STICKY` 完美无感自愈续跑。

## [1.5.1] - 2026-09-20

### 优化 (Improved)

- **真实拟真速度动态波动。** 路线模拟引入运动学动态速度微波动算法，根据巡航基准速度自动平滑浮动，模拟真实步行、骑行与车速行为。
- **Root 模式与权限边界严谨隔离。** 严密隔离 Root 注入模式开关与步频模拟开关，无 Root 权限时严格限制开启并给出明确指引。

## [1.5.0] - 2026-09-19

> 修复 Root 模式下「点开启仍弹需设置模拟位置应用」的真凶（v1.4.9 仍未解决）：授权命令写入的是外部进程的 app-op，而 App 进程内读取带缓存。

### 修复 (Fixed)

- **app-op 读取缓存导致误判弹窗。** `mock_location` app-op 由 root（su）在外部进程写入，App 进程内 `AppOpsManager` 的读取结果在写入后一段时间内可能仍是旧值。授权完成后立刻校验会误判「未设置模拟位置应用」并弹窗，稍后缓存刷新设置页又显示「已勾选」——即「设置页已勾选、一点开启就弹窗」。`resolveInjectionPermission` 现改为 Root 模式下**以 root 授权命令的退出码为准**直接放行；真正的兜底交给注入时 `MockLocationService.register()`（`addTestProvider`），底层确实不可用时给出明确报错。
- **授权命令不再短路。** `grantMockLocation` 不再用 `&&` 串联 `settings put global development_settings_enabled 1` 与 `appops set`（前者被 ROM 拒绝会导致后者永不执行）。现改为分开执行：`appops` 依次尝试 `appops set` / `cmd appops set` / `appops set --uid` 三种写法，任一成功即算授予；`settings put` 仅作尽力而为，失败不影响 app-op。

### 变更 (Changed)

- 设置页「开发者选项模拟位置」一行在 Root 模式下的文案由「Root 已自动授权」改为「Root 已代为设置 · 无需你手动打开开发者选项」，明确是 App 代设、用户无需操作。

### 说明 (Notes)

- **机制澄清**：本应用走标准 `addTestProvider` 通道，Android 将该通道锁在 `android:mock_location` app-op（即开发者选项的「模拟位置应用」）上，Root 的职责就是替你点好这个标记；LSPosed 是其后叠加的抗检测层，不替代注入通道。想完全不设该标记，需要自研 `system_server` 层注入引擎（相当于自带一个 LSP 框架），属另一量级工程。
- 防卡死逻辑不变：停止 / 销毁 / 任务划掉仍无条件 `forceCleanAllTestProviders` + `flushRealLocation`。
- 已通过编译验证；**未做真机验证**（本机无 Android 设备）。

## [1.4.9] - 2026-09-18

> 本版彻底修复 Root 模式仍弹「需设置模拟位置应用」引导的问题：v1.4.8 只改了 ViewModel 的校验前授权，但两处 UI 预检在调用 ViewModel 之前就自行弹窗，导致自动授权从未执行。

### 修复 (Fixed)

- **统一权限校验入口。** `SimulationViewModel` 新增公开 `resolveInjectionPermission(context)`：Root 模式先 `grantMockLocation`（`android:mock_location` app-op + 全局开发者选项开关）再返回校验结果，免 Root 模式直接返回校验结果、不调用 su。`MapScreen` 的 `ensurePermissionAndStart` 与 `LocationMockScreen` 主控按钮的预检改为在协程中调用它，不再各自 `checkPrimaryPermissions` 后直接弹窗。
- **Root 检测加固。** `RootSuBridge.isRootAvailable()` 改为始终直接尝试 `su -c id` 判定，不再"固定路径下找不到 su 二进制就直接判无 root"；且只缓存确认有 root 的结论，一次失败不再被永久缓存。修复 KernelSU 等 su 不在固定路径的机型被误判为无 root、导致 Root 模式从不自动授权的问题。

### 说明 (Notes)

- 免 Root 模式行为不变：完全不调用 su，仍由用户在【开发者选项】手动勾选。防卡死逻辑不变：停止 / 销毁 / 任务划掉仍无条件 `forceCleanAllTestProviders` + `flushRealLocation`。
- 已通过编译验证；**未做真机验证**（本机无 Android 设备）。

## [1.4.8] - 2026-09-18

> 本版修复 Root 模式下仍被要求打开【开发者选项】手动勾选「模拟位置信息应用」的问题，使 Root 模式真正自服务、无需手动操作开发者选项。

### 修复 (Fixed)

- **Root 模式不再强弹开发者选项勾选引导。** `RootSuBridge.grantMockLocation` 现除 `appops set <pkg> android:mock_location allow` 外，追加 `settings put global development_settings_enabled 1`：ColorOS / MIUI 等 OEM 在 `LocationManager.addTestProvider` 时除校验 app-op 外还要求全局开发者选项开关为开启，否则即使 app-op 已允许仍拒绝注入；Root 模式下一并置位，用户无需手动打开开发者选项。
- **注入前自动授权覆盖所有入口。** `SimulationViewModel.startPointMock` / `startSimulation` 在权限校验门前，若处于 Root 模式且检测到 Root 权限，会同步调用 `grantMockLocation` 自动授权后再放行。无论用户在设置页中途切换 Root 开关、还是服务自愈重启（地图页、路线页、摇杆服务等入口），都不会被「请前往开发者选项勾选模拟位置应用」挡住。
- **设置页交互优化。** 「Root 注入模式」开关切到开启时立即自动授权；「开发者选项模拟位置」一行在 Root 模式下文案改为「Root 已自动授权 / Root 模式将自动授权，无需手动勾选」，其点击改为触发 Root 自动授权而非跳转开发者选项。

### 说明 (Notes)

- 防卡死逻辑不变：停止 / 销毁 / 任务划掉仍无条件 `forceCleanAllTestProviders` + `flushRealLocation`。免 Root 模式不调用任何 su，依旧只依赖用户在开发者选项手动勾选。
- 已通过编译验证；**未做真机验证**（本机无 Android 设备）。

## [1.4.7] - 2026-09-18

> 本版新增「Root 注入模式」总开关，将 Root 模式与免 Root 模式彻底分离。

### 新增 (Added)

- **「Root 注入模式」总开关（设置页）。** 开启（默认）= Root 模式：应用通过 su 自动授予 `android:mock_location` 应用 op、调用 `restoreScanningHardware()` 恢复硬件高精度定位；若 LSPosed 已激活，自动叠加 `system_server` 框架层抗检测增强。关闭 = 免 Root 模式：应用完全不调用 su，仅依赖用户在【开发者选项】中手动把本应用勾选为「模拟位置信息应用」，随后用应用进程 `LocationManager.addTestProvider` 注入（`PermissionHelper` 的开发者选项勾选校验保持不变，即"只有那个开发者选项里面的那个"）。
- **新增 `InjectionMode` / `InjectionModePrefs`**（`fake_gps_injection_mode_prefs`，默认 `ROOT`），供界面与 ViewModel 统一读取模式。

### 变更 (Changed)

- 免 Root 模式下下列行为一律不触发 Root 命令：进入页面不再自动 `grantMockLocation`；`SimulationViewModel.stop*` 停止模拟时不再调用 `restoreScanningHardware()`；微信排查板块的「一键关闭蓝牙 / Wi-Fi 与背景扫描」改为跳转系统设置手动关闭；Root 权限状态行与「恢复系统高精度定位」入口均提示「免 Root 模式」。
- 路线模拟页的 Root 专属高阶仿真入口（步频/计步、GPS 底层仿真与抗检测）随模式开关联动显隐。

### 修复 (Fixed) / 安全

- **防系统定位卡死（沿用 v1.4.5 修复并加固）。** 无论何种模式，停止模拟 / 服务销毁 / 任务划掉均无条件执行 `MockLocationEngine.forceCleanAllTestProviders` 与 `CoordinateConverter.flushRealLocation`，清掉全部测试 Provider 并冲刷真实硬件定位，杜绝系统定位停留在伪造坐标。切到免 Root 模式时若此前 Root 曾关闭硬件扫描，会立即 `restoreScanningHardware()` 把硬件复原。

### 说明 (Notes)

- LSPosed 开关与「Root 注入模式」开关正交：前者控制框架层抗检测增强，后者控制是否使用 Root 注入，两者独立。
- 已通过编译验证；**未做真机验证**。

## [1.4.6] - 2026-09-18

> 本版重做「微信/打卡软件仍显示真实位置」排查板块（虚拟定位页顶部横幅与弹窗），职责收敛为只做 Root 功能。

### 变更 (Changed)

- **板块只保留 Root 功能「一键关闭蓝牙 / Wi-Fi 与背景扫描」。** 通过 root 命令关闭 WLAN 始终扫描、蓝牙始终扫描、Wi-Fi 唤醒，并直接关闭 Wi-Fi 与蓝牙射频，从系统层面阻止微信/打卡软件通过周边路由器 MAC 或蓝牙信标反查真实经纬度。相关实现见 `RootSuBridge.disableWifiBluetoothScan()`（替换原仅空转的 `disableScanningHardware()`）。
- **移除「微信强停/权限」入口。** 原绿色按钮（打开微信应用详情 `com.tencent.mm`）已删除，板块不再涉及打开微信应用详情或修改微信权限。
- **移除「免 Root 4 步」说明。** 板块文案收敛为只讲关闭扫描/蓝牙Wi-Fi这一件事。
- **未获取 Root 时改为引导。** 按钮文案变为「未 Root：去系统设置关闭扫描开关」，点击跳转系统定位设置（`Settings.ACTION_LOCATION_SOURCE_SETTINGS`），引导用户手动关闭「WLAN 扫描」与「蓝牙扫描」开关，而非静默无效。
- **顶部横幅副文案同步更新**为「Root 一键关闭蓝牙 / Wi-Fi 与背景扫描，阻止定位反查」。

### 说明 (Notes)

- 关闭扫描/蓝牙Wi-Fi 为 Root 独占能力；非 Root 设备无此权限，按设计仅作跳转引导。
- 已通过 `./gradlew :app:compileDebugKotlin` 编译验证；**未做真机验证**。

## [1.4.5] - 2026-09-18

> 本版修一个 root 模式下的残留问题：**停止模拟后位置仍停在伪造点，重启也不恢复，只有卸载才回来**。

### 修复 (Fixed)

- **关闭应用不再被当成"进程被杀"而自愈复活。** 此前 `MockLocationService.onTaskRemoved` 在检测到模拟仍在进行时会调度复活闹钟，服务复活后又从 SharedPreferences 恢复出上一次的定点模拟，持续刷新 hook 的租约。于是从最近任务划掉卡片看上去"关掉了应用"，伪造坐标却一直在续期。现在划掉卡片会停掉注入协程、把停止状态写回全部持久通道，再结束前台服务。
- **伪造配置改用单调时钟租约判断有效性。** 原先只依赖系统时间（`timestamp`）判断配置是否过期；一旦开机后时间尚未同步、或设备时间被改到过去，`now - timestamp` 会算成负数，陈旧配置就被当成有效继续伪造，重启也一样。现在应用侧额外写入 `SystemClock.elapsedRealtime()`，钩子据此判定：跨开机残留的值，或超过 30 秒未续租的值，一律判为无效。真实定位随即恢复。

### 说明 (Notes)

- 停止模拟时仍然会清理全部持久通道：系统属性 `debug.fakegps.*`、`/data/system/fake_gps_hook.json`、`/data/local/tmp/fake_gps_hook.json`、`Settings.Global` 与 `hook_config` 共享偏好，并恢复定位模式与 WiFi、蓝牙、AGPS 扫描开关。
- 旧版本应用写入的、不含 `elapsed` 字段的配置不会被这条新规则拦截，仍走原有的系统时间判断，不会出现误停。
- 已通过 `./gradlew :app:compileDebugKotlin` 编译验证；**未做真机验证**。

---

## [1.4.4] - 2026-09-18

> 本版只改系统层 Hook（`XposedLocationHook`），不动界面，解决「坐标是对的但目标应用不动」的三类情况。

### 修复 (Fixed)

- **Provider 状态查询原先不参与伪造**：`isProviderEnabled` / `isProviderEnabledForUser` / `getBestProvider` / `getProviders` 四个查询此前没有被 Hook，返回值与伪造状态互相矛盾。相当一部分应用先做这些查询再决定是否请求定位，查到「GPS 不可用」就直接不发请求，伪造点因此完全没有投递机会。现在伪造生效时这四个查询返回一致结果。
- **分发对象只有硬件上报过才能拿到**：此前只在分发钩子里收集 `Receiver` / `LocationRegistration`，硬件从不上报时一个对象都收集不到。现在 `requestLocationUpdatesLocked` 注册阶段也登记。
- **硬件静默时没有主动喂点**：分发钩子是「来一个换一个」，GPS 关闭、室内无信号或 ROM 不上报时一次都不触发，应用会一直停在旧的真实坐标上。新增守护线程按 1 秒间隔主动向已注册的各个分发对象推送伪造点；用 2 秒空闲门控，硬件正常上报时不重复推送，不改变原有刷新率。
- **伪造点字段留 0 会被判为无效**：海拔、方位角、速度、精度为 0 时填入合理默认值，时间戳与 `elapsedRealtimeNanos` 补齐，并写入 `extras` 卫星数。真实卫星定位结果不会各项全为 0，全 0 会被部分应用判为无效定位直接丢弃。

### 说明 (Notes)

- 分发对象用弱引用集合保存，应用注销定位监听后自动停止推送，不需要额外的注销处理。
- 全部新增路径都包在 `runCatching + Diag` 中；ROM 差异导致方法签名不匹配时退化为一条日志，不影响系统进程。反射调用走的是本文件已 Hook 的分发方法，因此推送是幂等的，并且仍然遵守按应用规则（`REAL_PASSTHROUGH` 正常放行真实定位）。
- 本版签名与 v1.4.2 相同（CI 固定密钥 `keystore/fakegps-signing.jks`），可直接覆盖安装。
- 已通过 `./gradlew :app:compileDebugKotlin` 编译验证；**未做真机验证**。

---

## [1.4.3] - 2026-09-16

> 本版在 v1.4.2 的基础上新增右上角收藏夹入口，把地点收藏与航线收藏分开呈现。

### 新增 (Added)

- **右上角收藏夹入口**（`MapScreen` / `BookmarkBottomSheet`）：定位标签与路线标签的右上角工具胶囊里新增收藏夹按钮，紧邻底图切换按钮。此前收藏只能从底部面板的展开态里翻到，现在点按即达。
  - **定位标签 → 地点收藏**：列出以单点入库的收藏地点，条目显示名称与 WGS-84 坐标。点按即把地图与十字准星移到该点并写回当前目标坐标；**不写入** `_selectedRoute` / `_drawnWaypoints`，因此不会把单点收藏误当成航线、污染路线模拟的既有状态。
  - **路线标签 → 航线收藏**：列出手绘、GPX 导入与沿路规划的航线，条目显示折点数与总里程；点按即 `selectRoute()` 载入为当前路线，行为与路线库一致，并标注当前已载入的那条。
  - **数据分流**：两类收藏同源，`MapViewModel` 新增两个派生 `StateFlow` —— `bookmarkedLocations`（`waypoints.size <= 1`）与 `savedTracks`（`waypoints.size >= 2`）。收藏地点由 `saveLocationPoint()` 恒以单点入库，而所有航线保存入口都要求至少 2 个航点，因此按航点数即可稳定区分，**无需给 `RouteEntity` 增加类型列与数据库迁移**，升级不丢既有数据。
  - **弹层交互**：新建 `app/src/main/java/com/mockrun/app/ui/components/BookmarkBottomSheet.kt`，沿用 `AppPickerBottomSheet` 的 `ModalBottomSheet` 风格；支持空态引导、当前载入标记，以及带二次确认的删除。

### 说明 (Notes)

- 底部面板原有的「⭐ 常用与收藏轨迹」抽屉未改动，仍作为面板展开态下的快捷入口；右上角入口是同一份数据的另一处视图。
- 本版签名与 v1.4.2 相同（CI 固定密钥 `keystore/fakegps-signing.jks`），可直接覆盖安装。

---

## [1.4.2] - 2026-09-15

> 本版对 v1.4.1 之后 `main` 上累积的改动做一次发版：一处首页收藏功能缺陷的修复，加上此前已合入但未随任何 tag 发布的 UI 回滚。

### 修复 (Fixed)

- **首页「收藏此点」失效**（`MapViewModel` / `MapScreen`）：定位标签底部面板的收藏按钮此前调用 `MapViewModel.saveCurrentRoute()`，而该方法读取的是手绘航点 `_drawnWaypoints`，并要求 `size >= 2` 才继续。定位标签下用户从不绘制航线，该列表恒为空，函数在 `if (points.size < 2) return` 处直接返回——收藏既不落库也不报错；而调用方仍无条件弹出「已收藏当前位置」，形成"提示成功、列表为空"的假成功。
  - **修复**：新增 `MapViewModel.saveLocationPoint(latitude, longitude, name, onResult)`，以单点构造 `Route` 直接入库，并在主线程回传真实结果。`MapScreen` 的 `onSaveLocation` 改为传入十字准星坐标 `activeCoord`，Toast 依据入库结果区分「已收藏当前位置」与「收藏失败，请重试」。
  - **命名回退**：反向地理编码尚未返回或解析失败（占位文案 / `无效坐标`）时，改用「纬度, 经度」命名，不再产生「收藏地点: 正在获取当前地址...」这类条目；名称按 50 字符截断。
  - **坐标校验**：`NaN` 或超出经纬度范围时拒绝入库并写入 `Diag` 日志，不再静默丢弃。
  - **未改动**：路线标签的「保存路线」链路未动。该入口仅在 `READY` 阶段可达，此时航点必然 `>= 2`，不存在同类静默失败。
  - **影响面**：首页收藏为纯本地入库，不触碰 `_selectedRoute` / `_drawnWaypoints`，因此不改变路线模拟的既有状态。收藏点以单点 `Route` 存入同一张表，在路线库显示为「1 航点 · 0.00 km」，可载入定位但不可用于路线模拟——相关入口原本就有 `>= 2` 校验，不会触发 `RouteSimulator` 的 `require(waypoints.size >= 2)`。

- **release 构建下「收藏路线」必闪退**（`RouteRepository` / `MultiTargetRepository`）
  - **现场**：真机崩溃栈为 `java.lang.IllegalStateException: TypeToken must be created with a type argument: new TypeToken<...>() {}; When using code shrinkers (ProGuard, R8, ...) make sure that generic signatures are preserved.`，栈顶落在 `RouteRepository.toDomain()` 使用的 `object : TypeToken<List<WayPoint>>() {}` 上。
  - **原因**：该匿名子类在 R8 处理后丢失泛型父类签名，Gson 无法从 `TypeToken` 反推 `List<WayPoint>`，构造时直接抛异常。而这句写在 `runCatching` **之外**（`val type = ...` 在 `runCatching { ... }` 之前），异常沿 Flow 收集链上行到主线程并终止进程。触发条件是「保存出第一条路线后数据库 Flow 重新发射」，因此表现为**点一次收藏就闪退**。
  - **同类点**：`MultiTargetRepository.loadRules()` 有相同写法，因其位于 `runCatching` 之内不会崩溃，代价是多目标分流规则整批读不出来（静默失效，界面显示为空列表）。
  - **修复**：两处均改为 `TypeToken.getParameterized(List::class.java, X::class.java).type`，在运行时显式组装参数化类型，彻底不依赖泛型签名是否被保留。
  - **加固**：`app/proguard-rules.pro` 补入 Gson 官方的 `TypeToken` 保留规则（`-keep,allowobfuscation,allowshrinking class * extends com.google.gson.reflect.TypeToken`）作为第二道防线，并为 `sun.misc.Unsafe` 补 `-dontwarn`。
  - **两处缺陷的关联**：这同时是首页收藏的「下一跳」。首页收藏此前因 `size < 2` 守卫从未真正入库，所以掩盖了这个崩溃；一旦首页收藏修好、真正写入数据库，同一崩溃路径立刻会被触发。二者必须同版修复，否则首页收藏会从「点了没反应」变成「点了闪退」。

- **收藏路线链路其余复查结论（未改动）**：路线标签的「收藏/保存路线」入口只在 `READY` 阶段可达（`RouteBottomPanel` 的「完成规划」按钮 `enabled = waypoints.size >= 2`），此时航点必然 >= 2，不存在首页那种静默失败；`RouteSimulationScreen` 以 `hasValidRoute = (selectedRoute?.waypoints?.size ?: 0) >= 2` 拦截单点路线，`Route` 与 `WayPoint` 均为 `Serializable`，Intent 传递无隐患。

### 变更 (Changed)

- **发布流程改为 GitHub Actions 自动构建**（新增 `.github/workflows/release.yml`）：一次触发即完成「构建 release APK → 校验签名 → 把 APK 提交进仓库树 → 将 tag 指向该提交 → 创建/更新 GitHub Release」，并输出 APK 的 SHA-256 与签名证书指纹。
  - APK 之所以必须提交进仓库而非只作为 Release 资产：应用内更新的主下载路径是 jsDelivr 的 `/gh/{owner}/{repo}@{tag}/{file}.apk`，而 jsDelivr 只服务仓库文件、不服务 Release 资产。因此流程顺序被固定为「先提交、后打 tag」。
- **发布签名改为 CI 固定密钥**（`keystore/fakegps-signing.jks`，或 workflow 中从 Secrets 读取的密钥）：`app/build.gradle.kts` 在检测到 `FAKEGPS_KEYSTORE` 环境变量时启用 `ci` 签名配置，否则回退 debug 签名，本地构建行为不变。
  - **升级注意**：该密钥与 v1.4.1 及更早版本的 debug 签名（证书 SHA-256 `f4d59c6d…`）**不同**，因此本版**无法覆盖安装**，需先卸载旧版——这会清除本机收藏与分流配置。若要保持签名连续，可把原 `~/.android/debug.keystore` 以 base64 填入仓库 Secret `ANDROID_KEYSTORE_BASE64`（连同 `ANDROID_KEYSTORE_PASSWORD` / `ANDROID_KEY_ALIAS` / `ANDROID_KEY_PASSWORD`），再重新触发一次 workflow，产物即恢复为原签名。

### 回滚 (Reverted)

- **恢复 v1.3.7 的「稳定晶体玻璃」UI 基线**（`3b7463e`）：回滚 `c9ca650` 至 `8c7bc10` 这一组液态玻璃改动。
  - `LiquidGlassModifier.kt` 与 `RouteLibraryScreen.kt` 恢复至 `0a1eeb0` 的状态：`LocalHazeState` 退回 `compositionLocalOf<Any?> { null }`，移除 `hazeChild` 调用、`LiquidGlassBackdrop` 包装器与 `sharedLiquidGlassPaint` 单例。
  - `LiquidGlassShader.kt`（AGSL 着色器）已于 `8c7bc10` 删除。
  - **原因**：几轮 iOS 26 风格的玻璃效果迭代后，真机上的背景模糊表现仍未达预期，项目所有者要求停止迭代。
  - **结果**：`main` 的 UI 代码等同于 v1.3.7 发布基线。回滚当时未改版本号（仍为 `v1.4.1` / versionCode 18），该回滚现随本版一并发布。

### 说明 (Notes)

- Haze 依赖仍保留在 `app/build.gradle.kts`，但当前没有代码引用它。
- 本版为重新打包产物，仓库内 Release APK 同步更新为 `FakeGPS-next-v1.4.2-release.apk`。

---

## [1.4.1] - 2026-09-12

> 本版是在 v1.4.0 之上做安全加固，不新增功能，不改动业务逻辑分支。

### 安全 (Security)

- **跨进程配置接口收闸**（`HookConfigProvider`）：该 Provider 需要服务 `system_server`，因此必须保持 `exported`（改用 signature 级权限会把系统框架挡在外面）。但这也意味着任何第三方应用都能调用 `getLocation` 读到当前伪造坐标，并通过 `isHookActive` 探测本应用是否安装与激活。现改为在 `call()` 内按调用方 uid 校验，只放行本应用自身、system、root 与 shell，其余拒绝并记录。
  - **已知取舍**：hook 运行在第三方应用进程时，其 ContentProvider 兜底通道会失效。该通道本就是末位兜底（SystemProperties、`/data/system` 与 `/data/local/tmp` 文件、`Settings.Global`、XSharedPreferences 都优先尝试），且现在失败会留痕。若真机验证确认有必要恢复，正确做法是由应用侧单向推送 XSharedPreferences，而不是放宽这层校验。
- **配置文件去除全局可写**：`hook_config.xml` 与两个钩子配置 JSON 的权限由 `0666` 收紧为 `0644`。
  - 说明：**世界可读是设计必需**（hook 要在任意进程读到配置），不能简单去掉权限位；但**世界可写没有必要**。在 `0666` 下，设备上任何应用都能改写本 hook 所服务的伪造坐标，这才是真正的风险面。`0644` 保留了跨进程只读，去掉了篡改通道。
- **ADB 控制广播加权限**（`AdbCommandReceiver`）：增加 `android:permission="android.permission.WRITE_SECURE_SETTINGS"`。
  - adb shell 默认持有该权限，普通第三方应用没有，因此既保留了原有 adb 调试用法，也阻止了任意应用发送广播驱动模拟。已确认应用自身不发送这些广播（`SimulationViewModel` 直接 `startService`），不会误伤。

### 修复 (Fixed)

- 修复 `HookConfigProvider` 中 `android.os.Process` 与 `java.lang.Process`（用于执行 `su`）的导入冲突。

### 说明 (Notes)

- **本版未经真机验证**。三项改动均为结构性收敛，编译与产物权限已通过 `aapt2` 反查确认，但实际行为需在设备上确认。
- **仍未处理**：`AdbCommandReceiver` 的 `exported=true` 本身保留（`am broadcast` 需要它，权限由 `WRITE_SECURE_SETTINGS` 兜住）；hook 外部文件约 58 处静默失败点未收口。

---

## [1.4.0] - 2026-09-12

> 本版为可观测性专项：不改动业务逻辑分支，不新增特权能力，只让原本静默失败的路径留下记录。

### 新增 (Added)

- **统一诊断出口 `Diag`**（`com.mockrun.app.util`）：
  - 同时适配两种运行形态。App 进程用 `android.util.Log`，被注入进程（`system_server` 与各被 Hook 应用）额外镜像到 `XposedBridge` 日志；
  - 因 Xposed API 声明为 `compileOnly`，`XposedBridge` 在 App 进程不在 classpath，故通过**反射惰性解析**，缺失时静默降级；
  - **内置按标签限流**（10 秒窗口 5 条）。这些站点大多位于「每次位置分发」的高频路径且运行在 `system_server`，不限流会刷爆日志并实际消耗 CPU；
  - 全程异常包裹，诊断失败不会向宿主进程传播。
- **`Result<T>.logFailure(tag, what, level)` 扩展**：以纯增量方式接入既有 `runCatching` 调用链，不改变控制流。

### 修复 (Fixed)

- **在线更新误报「有新版本」**：`VersionSyncManager.extractVersionCode` 原先在 Release 说明中找不到 `versionCode:` 时，会退化成「把版本标签按十进制拼接」，`v1.3.9` 被算成 `139`，再与 `versionCode`(15) 比较，`139 > 15` 始终成立，导致**每次启动都弹出更新提示**。现改为返回未知哨兵，交由语义化版本比较兜底。
- **更新包完整性缺失**：下载的 APK 此前仅校验「文件大于 1MB」就交给系统安装器，而下载源包含第三方镜像。现新增签名证书比对，与已安装应用签名不一致即拒绝安装（fail-closed）。

### 优化 (Changed)

- **静默失败路径收口**：`XposedLocationHook` 中 94 个 `runCatching` 站点已有 63 个携带失败记录，其余 31 处为刻意保留的静默（有合理默认值，或属可选能力的探测），逐条理由见提交说明。重点覆盖：
  - `createLocationResult`：坐标包装失败会让伪造坐标静默不生效，现在会打出具体类名；
  - `getGlobalActiveLocation`：6 个配置通道全部失败时此前没有任何输出，设备只是安静地继续上报真实位置，现已在终点告警；
  - Hook 安装路径：新增「静默零」守卫，当全部候选类名都未命中时显式告警，不再让「ROM 改了类名」与「无事可做」无法区分。
- **仓库整理**：取消跟踪根目录 `FakeGPS-next-v1.3.7-release.apk`（本地文件保留），并将 `.workbuddy/` 加入忽略列表。

### 说明 (Notes)

- **本版未经真机验证**。改动均为纯增量的日志与异常记录，编译验证通过，但效果需在真机上确认。
- 已知未处理项：`HookConfigProvider` 与 `AdbCommandReceiver` 仍为 `exported=true` 且无权限保护；`HookStateBridge` 中的 `chmod 666` 未收敛。这两项需先做 IPC 设计确认，未纳入本版。

---

## [1.3.9] - 2026-09-12

> 该版本未打 git tag，未发 Release，仅存在于提交历史（`1ac36a2`，`versionCode = 15`）。

### 修复 (Fixed)

- **滑动时卡片模糊画面偏移**：修复拖拽、滑动过程中毛玻璃卡片内的背景与底层内容错位脱节的问题。
- **地图模糊残影**：移除在 osmdroid 原生 `MapView` 上出现的圆形模糊斑。
- **右侧浮动按钮与底栏碰撞**：上移按钮位置以避让底部操作栏。

### 优化 (Changed)

- 精简自定义壁纸的处理逻辑与生效路径。

---

## [1.3.8] - 2026-09-12

> 该版本未打 git tag，未发 Release，仅存在于提交历史（`96e4004`，`versionCode = 14`）。

### 新增 (Added)

- **卡片毛玻璃改为全局通用**：引入双 `HazeState`，使各页面卡片具备一致的背景模糊质感。
- **关于页背景自定义**：支持在关于页更换全应用底衬背景。

### 优化 (Changed)

- **底栏拖动跟随**：拖动底部导航栏时页面内容实时联动过渡。

---

## [1.3.7] - 2026-09-12

> **版本时序说明**：本版本的 `versionCode = 16`，高于 v1.3.8（14）与 v1.3.9（15），且提交（`0a1eeb0`）晚于两者。也就是说，v1.3.7 是在 v1.3.9 之后回退 Haze 实时模糊、重新发布的稳定基线，并不是 v1.3.6 之后的线性延续。

### 优化与突破 (Highlights)

- **毛玻璃材质改为静态晶体微光方案**：
  - 不再使用扁平的单层半透明遮罩，改为多层渐变半透明底衬（透光率 32% 至 72%），让底层地图道路、地标与图钉可穿透显示；
  - 边框改为 135° 双光描边，含高光与轻微色彩折射边缘；
  - 沿圆角内壁绘制 1.2dp 倒角高光内沿，用于表现厚度感；
  - 顶部与底部分别加入镜面掠射高光与漫反射环境反光。
- **前景渲染保护**：
  - 将高光与描边绘制下沉到 `drawBehind` 专用底层管道，保持前景文字、图标与交互控件的对比度，避免出现白屏或文字不可见的情况。
- **更新弹窗容器适配**：
  - 修正更新弹窗背景色覆盖问题，使弹窗在开启毛玻璃时呈现通透质感。

---

## [1.3.6] - 2026-09-12

### 新增 (Added)

- **GitHub Release 与 jsDelivr CDN 在线更新机制**：官方 Release API 判定版本，jsDelivr 加速分发与多节点容灾，内置流式下载面板，并在 Android 8 至 15 上自动唤起系统安装器。
- **开源生态致谢专栏**：关于页新增致谢专栏，列出 Chris Banes Haze、OSMDroid、LSPosed、Jetpack Compose 等开源项目与 GitHub 链接。

---

## [1.3.5] - 2026-09-12

### 新增 (Added)

- **应用内 APK 下载与安装**：内置下载进度与速度面板、断点容灾轮询，并在 Android 8 至 15 上自动唤起系统安装器。

### 修复 (Fixed)

- **代理或加速网络下拉取不到最新版**：版本同步改为多源并发竞速，解决挂加速器或 VPN 时更新检测失败的问题。
- **搜索框文字上下截断**：修复路线模拟与定位搜索框中文字被裁切的问题。

---

## [1.3.4] - 2026-09-12

### 新增 (Added)

- **路线模拟支持 POI 与地名搜索**：选点阶段新增搜索栏与联想下拉卡片，可一键对齐与定点。

### 优化 (Changed)

- **路线模式 UI 精简**：移除顶部横幅与冗余按钮，右侧浮动按钮上移以解耦避让。
- **分流控制面板纵向结构优化**。

---

## [1.3.3] - 2026-09-12

### 优化 (Changed)

- **独立应用分流选点交互重构**：新增准心指示、底部面板专属保存确认与按需落盘。
- **路线巡航与分流模式解耦**：通过广播 `is_route` 属性，使两者可同时运作、互不冲突，并精简分流模式交互。

---

## [1.3.2] - 2026-09-12

### 新增 (Added)

- **云端版本自动同步服务 (VersionSyncManager)**：引入三级容灾架构（jsDelivr CDN、`raw.githubusercontent` 与 GitHub Releases API），实现版本检测与一键热同步。
- **介绍页重构 (AboutScreen Revamp)**：
  - 引入版本对比矩阵与状态胶囊，显示本地版本、云端最新版本与最后同步时间；
  - 核心功能技术标签矩阵（无注入特征、AOSP 8 至 15 兼容、向心减速、动态信噪比等）；
  - 新增设备环境与运行诊断卡片，展示设备型号、Android 版本与 API 级别、CPU 架构与构建模式。
- **新版本说明速览弹窗**：可在应用内直接查看云端发布的更新日志，并提供前往 GitHub Release 或下载 APK 的入口。

### 优化 (Changed)

- **清理清单冗余**：去重 `AndroidManifest.xml` 中重复声明的 `HookConfigProvider`。
- **补充版本元数据**：在项目根目录新增 `version.json`，降低版本同步对被限流的依赖。

---

## [1.3.1] - 2026-09-12

### 修复 (Fixed)

- **系统框架级独立分流闭环**：在清单中注册并导出 `HookConfigProvider`，动态拦截 `LocationProviderManager$Registration` 的全量派生类，并提取真实 `CallerIdentity`，解决派发 UID 被假冒的问题。
- **防位移丢包**：定点驻留模式下抑制 AOSP 的 `minUpdateDistanceMeters` 阈值，并注入递增单调时钟，避免坐标因无位移被底层过滤。
- **文案与排版修复**：清除首页排查指南中的历史遗留乱码符号，统一使用指引表述。

---

## [1.3.0] - 2026-09-11

### 新增 (Added)

- **多应用独立分流 (Multi-Instance Routing)**：突破单一全局坐标，按调用方应用 UID 与 User ID（支持应用双开、多开空间）分流。不同应用可驻留不同坐标，未配置的应用与系统地图继续使用真实定位。
- **地图多目标选择与多色图钉**：地图顶部新增横向应用胶囊选择器，便于切换当前操作目标；底图为各分流应用绘制独立颜色的定位标点，支持点击图钉直接聚焦。
- **离线物理运动动力学引擎 (Kinematics Engine)**：
  - 基于三点外接圆几何算法实时估算道路曲率，据此提供弯道减速约束（`v ≤ √(a_max · R)`），减少直角弯或掉头时的突兀位移。
  - 基于 Ornstein-Uhlenbeck 均值回归随机过程生成道路微起伏高程，避免出现恒定 20.0m 海拔这一特征。
- **动态 GNSS 卫星星座仿真 (Synthetic GNSS)**：合成北斗 (BDS)、GPS 与 GLONASS 多星座卫星数据，动态模拟天顶角、方位角与载噪比 (`C/N0`)。
- **分流规则管理**：首页新增分流规则卡片列表与已安装应用选择抽屉，可随时在定点驻留、路线巡航与真实透传之间切换。

### 优化 (Changed)

- **系统设置解耦**：非 Root 环境下不再修改系统全局持久化定位开关，保持系统设置原状。
- **跨进程路由缓存**：在系统进程维护并发规则映射表，降低分流判定开销。

---

## [1.2.2] - 2026-09-11

### 修复 (Fixed)

- **MapView 内存泄漏**：在 Compose `AndroidView` 中补齐 `onRelease` 回调，并在离开组合与前后台切换时正确绑定 `onResume` / `onPause` / `onDetach`，清理地图图层与渲染监听器。
- **大路线跨进程传输异常**：改由单例状态仓库维护路由对象，避免长航点路线经 `Intent` 序列化触发 `TransactionTooLargeException` 崩溃。
- **硬件定位监听器超时清理**：为单次真实位置请求引入 15 秒超时清理，避免弱信号或无定位环境下监听器长期残留。
- **悬浮摇杆与传感器状态同步**：摇杆归中静止时同步发送速度为 0 的传感器心跳，并在服务销毁时重置计步仿真引擎。

### 优化 (Changed)

- **构建体积精简**：在 Release 构建中启用 R8 代码混淆与资源缩减（`isMinifyEnabled` 与 `isShrinkResources`），安装包体积由 56.2 MB 降至 **3.53 MB**（缩减约 93.7%）。
- **反射调用开销优化**：为 `XposedLocationHook` 中的 `LocationResult` 构造方法引入方法缓存，降低系统进程内的高频反射开销。

---

## [1.2.1] - 2026-09-10

### 修复 (Fixed)

- **退出后定位残留**：停止模拟后主动向系统请求一次网络与 GPS 真实位置更新，加速刷新 `system_server` 的 `mLastLocation` 缓存；调整硬件扫描设置逻辑，不再篡改系统级辅助扫描开关。
- **Android 12+ 缓存清理适配**：在 `LocationProviderManager.getLastLocation` 中兼容 `LocationResult` 包装对象，停止模拟时置空底层分发的假坐标缓存。

### 优化 (Changed)

- **界面文本规范化**：统一应用内各模块的提示与排查指南文案，去掉夸大表述，提高表述准确度。

---

## [1.2.0] - 2026-09-10

### 重点突破 (Highlights)

解决开启单点模拟时主界面卡死停滞，以及未停止或异常退出后必须重启手机才能恢复 GPS 的问题。

### 修复 (Fixed)

- **UI 主线程阻塞假死**：将 HookStateBridge 中所有 su 提权命令执行与跨进程文件写入移入 `Dispatchers.IO` 后台线程，避免主线程与 su 守护进程建立 IPC 握手时阻塞造成 ANR。
- **启动交互阻断**：移除 startPointMock 中每次开启都无条件触发的系统电池优化弹窗，点击即可响应。
- **物理真机位置误保存**：在 saveRealLocation 中增加 isHookActive 守卫，模拟生效时不把虚假坐标存为真机物理位置；增加 clearSavedRealLocation 清理历史脏数据。

### 新增 (Added)

- **20 秒动态心跳超时 (TTL)**：在 SystemProperties (`debug.fakegps.time`)、`/data/system/fake_gps_hook.json`、`Settings.Global` 及 XSharedPreferences 中引入时间戳检测；超过 20 秒无心跳即判定模拟失效，交还真实硬件控制权，不再需要重启手机。
- **注销测试 Provider**：新增 `MockLocationEngine.forceCleanAllTestProviders`，调用 removeTestProvider 清理 gps、network、passive、fused，避免残留禁用标志。

---

## [1.1.0] - 2026-09-09

### 新增 (Added)

- **Apple HIG 动态色彩体系与暗黑模式 (OLED Dark Mode)**：构建全局 IosColorPalette、LightIosColorPalette 与 DarkIosColorPalette，支持浅色纯白与深色纯黑自适应切换。
- **高德地图深色夜间滤镜 (Apple Maps Night Matrix)**：基于 ColorMatrix 色阶矩阵，将纯白路网转换为深色底图 `#141416`，保持道路与地标的对比度。
- **平板横屏适配**：新增响应式横屏布局，宽屏下操作控制板与地图左右分屏并列，解决侧边栏与地图的遮挡冲突。
- **弹窗深色磨砂化**：地点检索弹窗、道路规划弹窗、路线保存库与微信检测向导统一为深色毛玻璃材质。

### 优化 (Changed)

- 地图顶部悬浮地址胶囊适配暗黑模式下的高反差文本；
- 优化分段选择器 IosSegmentedControl 与开关 IosSwitch 的动效与暗黑底色。

---

## [1.0.0] - 2026-09-09

### 新增 (Added)

- **正式版首发 (Initial Release)**：
  - 支持免 Root、Root 与 LSPosed 系统框架级 Hook 三种工作模式；
  - 道路拓扑路线巡航引擎（驾车、骑行、步行三种速度拓扑与 GPX 轨迹导入）；
  - 桌面触控悬浮摇杆（80dp 至 220dp 动态阻尼缩放与方向锁定）；
  - 步频与计步传感器仿真引擎（按配速换算步频并模拟加速度抖动）；
  - 权限引导弹窗，自动检测精确定位权限与开发者选项配置。
