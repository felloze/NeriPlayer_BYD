# NeriPlayer BYD 版

面向 **比亚迪海豹08 EV（DiLink 150）** 车机适配的 NeriPlayer 分支版本，基于上游 [cwuom/NeriPlayer](https://github.com/cwuom/NeriPlayer) 定制，遵循 GPLv3 许可。

- 原版仓库：https://github.com/cwuom/NeriPlayer
- 原版 README：https://github.com/cwuom/NeriPlayer/blob/master/README.md
- 本分支下载：[Releases](https://github.com/felloze/NeriPlayer_BYD/releases)
- 问题反馈：[Issues](https://github.com/felloze/NeriPlayer_BYD/issues)

## 与原版的区别

### 1. 车机语音协议桥接
- 接入 BYD AUTOVOICE 广播（`com.byd.autovoice`），支持通过车机语音控制播放与点播歌单。
- 支持语音点播每日推荐、私人漫游、私人雷达、我的歌单、我的收藏等网易云内容。
- 支持语音点播歌手时播放完整网易云歌手歌曲列表。
- 语音单曲点播时将目标单曲置顶，其余相关歌曲加入播放队列，不再只保留单曲队列。
- 支持语音歌单队列播放。

### 2. 车机界面适配
- 横屏车机使用左侧导航导轨：宽度由 96dp 调整为 120dp，按键间距由 8dp 调整为 24dp，图标放大至 28dp、文字放大至 14sp（平板与手机保持原样）。
- 保持比亚迪车机底部 Dock（系统导航栏）可见，车机横屏内容避让 Dock 安全区。
- 非车机横屏不再主动隐藏系统导航栏，避免与小白条显示状态冲突。
- 支持隐藏全局顶部标题栏（首页、探索、媒体库、设置首页），减少顶部空白；设置首页与分栏详情保留紧凑标题栏及主题切换、返回等快捷操作，首页改为下拉刷新。
- 新增「显示首页问候与日期」开关（设置 → 个性化 → 首页栏目）；「显示顶部标题栏」开关位于设置 → 主题与显示。
- 关闭顶部标题栏后，首页与探索页上由模组放置的顶栏快捷按钮会随大标题栏隐藏，仍可从「设置 → 模组」进入管理；媒体库紧凑操作栏保留模组按钮。

### 3. 应用标识适配
- 应用包名使用汽水音乐的 `com.luna.music.car`，用于车机媒体识别与语音白名单适配。
- 由于与汽水音乐包名相同，安装本应用前需要先卸载车机上的汽水音乐，否则会因签名不同而无法安装。

### 4. 项目与更新指向本仓库
- 设置页「项目」中的源代码、发布页、问题反馈、开源许可链接均指向本仓库。
- 软件更新检查指向本仓库 Releases。
- 提供独立的 Nightly 发布通道：保留最新一个 Nightly，同时继续提供 Release 通道。

## 下载与安装

前往 [本仓库 Releases](https://github.com/felloze/NeriPlayer_BYD/releases) 下载最新 APK。当前发布提供 arm64-v8a 与 armeabi-v7a 两个 APK；原版的多架构 APK、Nightly、CI 构建请前往 [原版 Releases](https://github.com/cwuom/NeriPlayer/releases)。

## 其他说明

- 播放器功能、构建方式、研究文档、模型下载与完整使用说明均与原版一致，请参阅[原版 README](https://github.com/cwuom/NeriPlayer/blob/master/README.md)。
- 已同步上游模组系统；模组通过 `ui.home` 接管首页时使用上游统一标题栏，BYD 的顶部标题栏与问候语开关仅作用于原生首页。
- 本项目仅针对 BYD 车机做适配，原项目版权与 GPLv3 许可保持不变。
