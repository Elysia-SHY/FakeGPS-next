# 独立预览版真机回归

仅测 com.mockrun.app.uitest；不使用正式包，不修改手机刷新率、亮度、网络、权限、方向或开发者选项。脚本不会安装 APK 或清除应用数据。

## 条件与运行

- Node.js 18+，一台已授权并解锁的中文 Android 手机，1080×2400 竖屏，四个底栏标签位置与测试机一致。ADB 在 PATH 或由 FG_ADB 指向。默认的 120 Hz 设备也可能动态降频，显示模式不等于应用提交帧率。
- 启动独立 preview 包（非 debug），确认没有待保存工作、权限弹窗或运行中的服务，回到「定位」页，在测试完成前不要操作手机。脚本先核验前台 Activity 与四个标签的位置；不匹配就中止。冷启动测试会停止且只会停止测试包进程，然后重新启动测试版并短暂返回桌面。
- 在项目根目录运行（PowerShell；每批使用新的输出目录）：

```powershell
$env:FG_ADB = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
node tools/qa/measure-preview.cjs "$env:TEMP\preview-before-ui" 3
node tools/qa/measure-preview.cjs "$env:TEMP\preview-before-start" 3 cold
# 安装下一版 preview，在相同位置、屏幕方向、主题、热状态和权限下复跑
node tools/qa/measure-preview.cjs "$env:TEMP\preview-after-ui" 3
node tools/qa/measure-preview.cjs "$env:TEMP\preview-after-start" 3 cold
```

可在轮数后单独指定 mixed、map、tools、swipe、reverse 或其不重复组合。默认没有 reverse。reverse 在同一区域以最短间隔交替做 12 条独立横向划动（每条 125 ms，ADB 检查还有设备端开销），用于压力复测，不代表单根手指在同一手势中反向。cold 只能单独指定。脚本只读取导航布局和包级性能指标，输出目录包含每轮筛选后的帧记录、每次采样 JSON，以及完整跑完后生成的 report.json；不要将真机运行文件提交到源码仓库。

## 口径

1. 四页预热后，各场景先回到起始标签并等待 750 ms，重置测试包 gfxinfo 计数，再开始采样。mixed 依次切换「路线、功能、设置、功能、路线、定位」两次；map 为定位和路线来回切换 6 次；tools 为功能和设置来回切换 6 次。每次点击后等待 365 ms。swipe 为定位与设置两端 8 次来回滑动，每次持续 170 ms 并等待 110 ms。最后等待 640 ms。以上不含 ADB 往返及前台检查耗时。
2. 用系统 gfxinfo 非 legacy 的 Janky frames 除以 Total frames rendered；跨轮按帧汇总。P50/P90/P95/P99 和 GPU P95 取各轮进程级系统分位数的中位数，不能当作对原始帧取的整体分位。meanHistogramMs 按系统直方图桶标签加权估算，不等同于精确均值；rawRecentMeanMs 仅统计 framestats 最近缓存内 Flags=0 的有效帧，不代表整轮。GPU 末桶可能是溢出值，不从其估算 GPU 均值。
3. cpuPctOneCore 为应用进程 user+system CPU 时间差 / 设备 uptime 时间差，单核满负荷为 100%，多线程可以超过 100%。pssMiB、rssMiB、nativeMiB 来自场景结束后的 dumpsys meminfo 瞬时值。上述指标不直接等于耗电或 GPU 使用率，缺失值不用 0 代替。
4. 启动指标为 am start -W 的 TotalTime，分别记录实际 LaunchState。冷启动通过 force-stop 测试包实现，不清除数据，也不会清空 OS 缓存；热启动为回桌面后重新打开。仅对相同启动状态做对比。
5. 对比时注意 thermal、系统刷新模式、应用页面状态和活动窗口。单设备差异不代表 60/90/120 Hz 全部机型表现；出现锁屏、前台变更、异常重启或未生成完整报告，保留该轮记录并排查，再用新输出路径重测。

### 对比两个报告

```powershell
node tools/qa/compare-preview.cjs BEFORE-UI/report.json AFTER-UI/report.json BEFORE-START/report.json AFTER-START/report.json
```

读取报告生成 Markdown，不改动原始样本。只有 2 个参数时只比较 UI 样本。帧时间百分位与资源占用按每轮的中位数列出，没有把 gfxinfo 的最近帧缓冲误当成全量原始帧。启动记录须具备相同轮次和 Android 原生 COLD/HOT 标签。

