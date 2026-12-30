<p align="center">
  <img src="assets/icon.png" width="128" alt="NiConn" />
</p>

<h1 align="center">NiConn</h1>

<p align="center"><strong>尼康 Z50II 无线控制 · 连接 / 取景 / 工具 / 相册 / 水印</strong></p>

<p align="center">
  <a href="https://github.com/Debugzzz/NiConn/releases"><img src="https://img.shields.io/github/v/release/Debugzzz/NiConn?display_name=tag&sort=semver" alt="Release" /></a>
  <a href="https://github.com/Debugzzz/NiConn/actions/workflows/ci.yml"><img src="https://github.com/Debugzzz/NiConn/actions/workflows/ci.yml/badge.svg" alt="CI" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin + Jetpack Compose" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-PolyForm%20NC%201.0.0%20%2B%20Anthropic%20Exclusion-blue" alt="License" /></a>
</p>

<p align="center"><strong>中文</strong> | <a href="README.en.md">English</a></p>

<p align="center">
  📖 <strong><a href="docs/USER_MANUAL.md">NiConn 使用手册（图文版）</a></strong> · <a href="docs/NiConn_User_Manual_v2.0.1.pdf">下载 PDF</a> · 浅色模拟界面图 / 手势速查 / 常见问题排查
</p>

---

**NiConn** 是一款面向尼康相机的 Android 无线控制应用（基于 Z50II 的 PTP/IP 与 MTP 协议实现）。

手机开启热点，相机通过「连接至智能设备」的 STA 模式加入热点后，NiConn 可以完成相机发现、配对、实时取景、参数调节、间隔拍摄、相册管理与照片水印等完整工作流。

> 当前正式版本：**v2.1.0**。本项目为独立实现的第三方兼容工具，与 Nikon Corporation 无隶属或授权关系。

## 🎬 介绍视频

https://github.com/user-attachments/assets/8110dad5-f92c-421a-b0f5-d8227ceef2a6

<p align="center">
  <a href="https://github.com/Debugzzz/NiConn/releases/download/v2.0.1/NiConn_intro_v2_16x9_1080p.mp4"><strong>▶ 在 Releases 下载 1080p 完整版（MP4 · 110 MB）</strong></a>
</p>

## 功能

### 连接与相机信息

- 三步连接引导：手机热点 → 相机 STA 配对 → 发现并连接；自动处理配对码确认
- 保存最近连接的相机，支持跳过发现快速重连
- 连接后自动读取真实相机型号、固件版本、镜头型号、快门次数、电量、SD 卡照片数量与已用 / 总容量
- 内置 EXPEED 7 系列 9 款机型官方正面图，未收录机型使用通用占位图
- 未插卡、读取失败或部分字段不可用时逐项降级显示，不阻塞连接

### 实时取景

- 无线实时取景，支持横竖屏切换；三档帧率（省电约 5fps / 均衡约 12fps / 流畅最高约 60fps，实际受相机响应与 Wi-Fi 链路限制）
- 三分构图网格线按实际显示画面计算（竖屏 Fit 与横屏旋转裁剪后均贴合画面），采用白色半透明分割线并裁剪到可见图片区域，不穿过留白
- 点按对焦：单点 AF 区域模式 + 相机回传 AF 框显示；基于每帧 LiveView 头部的 whole / image 尺寸精确换算坐标
- 曝光补偿 / 白平衡 / ISO / 快门速度 / 光圈五枚参数块，点击后在参数块上方内联展开滚轮选择器（不遮挡取景画面，横屏可用）
- 当前参数值、可选枚举与可写状态约每 0.8 秒与相机同步；拍摄模式导致 AUTO / 只读时参数块自动变灰
- 快门速度按相机标准档位显示
- 快门按钮旁提供「**使用电子快门**」开关：
  - 开启后每次单张拍摄会先读取相机 `SilentMode (0x0001D011)` 原值，临时写为 `1`（静音模式，即电子快门），拍摄完成 / 失败 / 取消后恢复原设置
  - 原值本就开启时不重复写入；相机拒绝或通信异常只记录日志，不阻断正常拍摄
- 快门左侧提供「**对焦**」模式按钮：读取并写入相机 `StillFocusMode (0xD061)`，点击循环切换 `AF-S / AF-C / AF-A / MF`
- 未合焦、未连接相机等短暂提示约 3 秒后自动消失

### 间隔拍摄（工具 → 实用功能 → 间隔拍摄）

提供 **App 控制** 与 **相机内置** 两种模式：

#### 1. App 控制（默认）

App 内完成拍摄策划，按计划逐张触发相机拍照：

- **拍摄计划**：间隔 1 秒 / 2 秒 / 3 秒 / 5 秒 / 10 秒 / 15 秒 / 30 秒 / 1 分钟 / 2 分钟 / 5 分钟 / 10 分钟
- **张数 / 拍摄时长联动**：点击任一半展开横向吸附滚轮；修改时长按当前间隔反推张数
- **成片时长与帧率**：支持 24 / 30 / 60 fps，成片时长自动计算（`张数 ÷ fps`），随张数或 fps 实时更新（仅作成片预估，App 只逐张拍照，不合成视频）
- **三栏统计**：拍摄张数 / 拍摄时长 / 预计结束时刻
- **拍摄选项**：
  - 首张自动对焦：开拍前执行一次 AF（失败只记日志，不中断拍摄）
  - 熄屏守护：前台服务 + 常驻通知 + `PARTIAL_WAKE_LOCK`，锁屏后继续拍摄
  - 拍摄提示音：每张完成后轻提示
  - 使用电子快门：开始前通过相机静音模式启用电子快门，拍摄完成 / 停止 / 出错后恢复原设置
- **拍摄执行**：`InitiateCaptureRecInMedia (0x9207)` 触发单张拍摄，轮询 `DeviceReady (0x90C8)` 等待相机完成，按 start-to-start 节奏调度下一张
- **运行控制**：实时进度、下一张倒计时圆环、已用 / 剩余时间；暂停 / 继续、重试本张、结束二次确认、完成后「再拍一次 / 完成」
- 连接断开时自动停止计划并回到设置页提示；照片仅保存在相机存储卡，不自动下载

#### 2. 相机内置

先在相机菜单设置好「间隔拍摄」，再由 App 直接调用相机内置间隔拍摄：

- **读取相机当前配置**：自动调用 `GetOpenCaptureInfo (0x9447, [1])`，显示菜单里配置的总张数、总时长与估算间隔（实测 Z50II：300 张 / 04:59:03 / 约每 1 分钟 1 张）；支持手动「重新读取」
- **直接启停**：`InitiateOpenCaptureV (0x9445, [1])` 启动，`TerminateOpenCaptureV (0x9446)` 停止，并监听 `OpenCaptureComplete (0xC10F)` 事件
- **实时进度**：拍摄中读取相机返回的剩余张数与剩余秒数，显示已拍 / 总张数、百分比、已用 / 预计剩余与预计结束时刻
- **断连保护**：相机本身独立拍摄，手机断连不影响拍摄；App 连接断开时会保留提示「相机可能仍在间隔拍摄」，不误报已停止
- **协议限制**：App 无法打开相机菜单或修改间隔 / 张数 / 曝光平滑 / 延时视频等菜单参数，这些参数需先在相机菜单设好；连接相机后相机菜单可能不可操作，建议先在相机菜单配置再回到 App

### 参数设置（工具 → 参数设置）

- **工具页实时摘要卡**：显示当前模式、光圈、快门、ISO、曝光补偿、白平衡、对焦与测光，随相机状态约每 0.8 秒更新，点击进入完整参数面板
- **完整参数面板**：
  - 只读展示当前拍摄模式（P / A / S / M / AUTO / SCN；相机处于 U1 / U2 / U3 时按 `UserMode` 解析实际模式），不支持在 App 内手动切换；当前模式仍决定各参数是否可调
  - 曝光（光圈 / 快门 / ISO / 曝光补偿）、色彩与测光（白平衡 / 测光）、对焦（对焦模式 / 对焦区域）三组 8 项参数后台约每 0.8 秒轮询与相机同步；界面仅显示「自动同步」状态框，页面不提供手动刷新按钮
  - 当前模式下不可调项自动置灰并说明原因：P 锁光圈 / 快门，A 锁快门，S 锁光圈，AUTO / SCN 锁定光圈、快门、ISO、白平衡与测光；MF 下对焦区域固定单点；相机只读（GetSet=0）、未连接、M / S 下快门为 Bulb / Time 时同样置灰；置灰项仍显示相机实时读数
  - 对焦区域选项随对焦模式（AF-S / AF-C / AF-A）变化
  - 点击可调参数块（显示「点击调整」）正常弹出底部选择面板，支持左右滑动 / 轻扫与点选；拖动中仅在选择面板内实时预览，松手吸附提交，点选后直接提交；点击「完成」关闭
  - 写入失败时提示（约 3 秒自动消失）并尽量回读相机真实状态，仍可继续写入；支持中文 / English 与浅色 / 深色主题
- **优化校准（Picture Control，位于「色彩与测光」之后）**：
  - 整宽卡片显示当前优化校准名称（标准、自然、鲜艳、自动、单色、人像、风景、平面、平面单色、深色调单色、丰盈人像等内置风格，以及 20 种创意优化校准与自定义 1–9）与「效果级别 · 点击调整」；读取中显示「正在读取…」，相机未连接 / 场景模式不可调 / 相机只读 / 相机不支持 / HLG 色调不可调时置灰并显示原因
  - 后台轮询 `ActivePicCtrlItem (0xD200)` 与当前优化校准实时数据集；首次连接读取可用优化校准列表与能力信息，支持内置 1–11、创意优化校准 101–120（Dream / Morning / Pop / Sunday / Somber / Drama / Silence / Bleach / Melancholic / Pure / Denim / Toy / Sepia / Blue / Red / Pink / Charcoal / Graphite / Binary / Carbon 等）与自定义 1–9（201–209），切换通过写入 `ActivePicCtrlItem (0xD200)` 完成，字段微调与恢复默认通过 `SetPicCtrlData (0x90CD)` 写入
  - 点击卡片打开优化校准底部面板（约占屏幕 92% 高）：横向风格 chips 切换当前优化校准；完整微调包括效果级别（0–100，步进 10）、快速锐化开关与等级（-2..+2）、锐化 / 中等范围锐化 / 清晰度 / 对比度 / 亮度 / 饱和度 / 色相（按 1/4 档显示，如 `+1.0` / `+0.25`，支持自动的字段可一键切自动）、单色系滤镜效果（关闭 / 黄 / 橙 / 红 / 绿）、色调（黑白 / 棕褐 / 蓝晒 / 红 / 黄 / 绿 / 蓝绿 / 蓝 / 蓝紫 / 红紫）与色调浓度
  - 字段按相机 `PictureControlCapability` 的 selectable / auto 位动态显示或隐藏，能力缺失时使用静态回退范围；快速锐化开启时相机忽略锐化 / 中等范围锐化 / 清晰度（界面置灰说明）；黑白色调下色调浓度置灰忽略
  - 滑块实时本地拖动、松手写入；自动 chip、开关、枚举 chips 即时写入；写入失败回读相机真实值并 Toast 提示（约 3 秒自动消失）；「恢复默认」将当前优化校准默认数据集写回相机，底部「完成」关闭面板

### 自动包围（工具 → 实用功能 → 自动包围）

- 支持相机原生 **曝光（AE only）/ 白平衡 / 动态 D-Lighting** 三类包围，入口摘要板块实时显示当前模式、原包围状态、HDR 与曝光步长
- **支持 U1 / U2 / U3 用户模式**：读取 `ExposureProgramMode (0x500E)` 与 `UserMode (0xD0FC)` 解析实际拍摄模式，映射为 P / A / S / M 时可用，AUTO / SCN 或无法读取时阻断并提示；模式卡显示「用户模式 U1 · 光圈优先 A」等实际模式名称与描述
- 可调张数（曝光 / 白平衡 3 / 5 / 7 / 9 张；ADL 2–5 张）、步长、拍摄顺序与 M 档变化量；7 / 9 张与 ≥2.0 EV 步长互斥、ADL 强度仅 2 张时可选、M 档变化量仅 M 档（含 U 模式映射为 M）生效等规则在界面中直接置灰说明
- 开始前快照相机原包围设置，通过 PTP 写入相机原生包围属性并逐张触发拍摄；运行页显示进度环、曝光序列胶片条、原设置快照与实际相机型号（未取到型号时回退 `Z50II`）；完成、停止、取消或异常后恢复原设置
- 运行页保持屏幕常亮，需保持应用在前台；白平衡包围需非 RAW 格式、动态 D-Lighting 包围需 SDR 色调
- 原生包围属性按 Z50II 规范接入，仍建议在真机上确认读写、触发与恢复行为

### 实用工具

| 工具 | 说明 |
| --- | --- |
| ND 长曝光 | 减光镜档位下的快门换算 |
| 景深 / 超焦距 | 景深范围、超焦距与前景深 / 后景深计算 |
| 等效焦距 / 视角 | DX ↔ FX 等效焦距与水平 / 垂直 / 对角线视场角 |
| 存储 / 续航估算 | 按格式与容量估算可拍张数、可拍时长与续航参考 |
| 参数设置 | 工具页实时摘要卡 + 完整参数面板：当前模式只读展示、8 项拍摄参数约每 0.8 秒同步（仅显示「自动同步」，无手动刷新按钮），并支持优化校准（Picture Control）完整微调（内置 / 创意 / 自定义列表、效果级别 / 快速锐化 / 锐化 / 对比度 / 亮度 / 饱和度 / 色相 / 单色系滤镜与色调、恢复默认）；可调项滑动 / 点选，不可调项置灰说明 |
| 自动包围 | 相机原生曝光（AE only）/ 白平衡 / 动态 D-Lighting 包围，支持 U1–U3 用户模式解析；设置张数、步长与顺序，一键逐张拍摄并显示进度，完成 / 停止 / 异常后自动恢复原设置 |
| B 门 / 长曝光计时 | 读取相机模式、快门与剩余曝光；预设 / 自定义倒计时、曝光记录；可选相机远程 B 门控制并自动恢复原设置 |
| 水平仪 | 读取相机横滚 / 俯仰 / 竖拍角度属性，实时水平仪与俯仰参考 |

### 相册

- 缩略图网格（JPEG / NEF 角标、滚动预取），工具栏提供 **ALL / JPG / NEF** 格式筛选
- 大图查看：打开即显缩略图 / 磁盘缓存，快速预览使用 `GetFhdPicture` 1080p 小数据量，放大后按需读取 NEF 内嵌全尺寸预览
- EXIF 自动旋转、双指缩放（围绕手指中心）、边界内拖动、双击复位、缩放后按需加载全分辨率预览
- 照片详细信息：文件名、格式、大小、全尺寸分辨率、ISO、快门、光圈、焦距、镜头、机型、拍摄日期（可滚动弹窗）
- **多选与滑动选择**：
  - 长按照片进入选择模式并触发震动反馈
  - 选择模式下**单指滑动**批量刷选 / 擦除：起点照片未选中时滑过的照片全部选中，起点照片已选中时滑过的照片全部取消选中
  - **双指滑动**让整个相册界面正常滚动
  - 点按单张切换选中；顶部「全选 / 取消全选」按当前筛选选择全部；拖到上下边缘自动滚动方便跨屏连续选 / 取消
- 批量**下载**与**删除**：下载显示文件数与百分比进度，支持取消；大文件走 `GetPartialObjectHighSpeed` 流式落盘并在不支持时回退 `GetObject`，不占内存；按 JPG / NEF / HEIC 正确命名保存到系统 Download 目录，并可一键打开下载位置

### 照片水印

两个版式，设计上借鉴开源项目 [photix-mark-web](https://github.com/LeoonLiang/photix-mark-web)（详见[致谢](#致谢)）：

- **经典版式**：底部水印条四角排版——左上「品牌 + 型号」（型号自带品牌时自动去重）、左下镜头（缺失时回落 `Unknown Lens`）、右上焦距 / 光圈 / 快门 / ISO、右下拍摄时间，最右为品牌 Logo 图片
- **艺术版式**：模糊背景铺满 + 圆角阴影主图（居中略偏上）+ 底部相机与拍摄参数文字
- 显示项（型号 / 镜头 / 焦距 / 光圈 / 快门 / ISO / 时间）逐项开关，两种版式共用
- 选图按 JPG / NEF 过滤，NEF 取内嵌 JPEG 预览渲染；成品保存至应用私有目录，页内可一键打开保存文件夹

### 设置与更新

点击连接页「NiConn」标题或齿轮图标从左侧滑出设置抽屉：

- 主题：跟随系统 / 浅色 / 深色（全应用即时切换）
- 取景帧率：省电 / 均衡 / 流畅
- 默认横屏、屏幕常亮、相册缩略图列数
- 连接：后台保活（默认开启）——连接相机时通过前台服务、唤醒锁 / Wi-Fi 锁与 PTP/IP type13/14 心跳保持后台连接；进程级持有会话，Activity 重建不丢连接
- 应用内语言：跟随系统 / 中文 / English
- 诊断：导出 / 清空应用日志，便于排查协议问题
- 关于：版本信息与「检查更新」（读取 `https://github.com/Debugzzz/NiConn` 的 Releases 网页端点，避免 GitHub API 限流）

## 界面结构

底部导航共 5 个 Tab：

```
连接  /  取景  /  工具  /  相册  /  水印
```

- 「连接」：连接引导、已保存相机、相机信息与镜头信息
- 「取景」：实时取景、参数滚轮、对焦、快门与「使用电子快门」
- 「工具」：实用功能首页 → 参数设置（当前模式只读展示 + 8 项参数 + 优化校准）/ 间隔拍摄（双模式）/ 自动包围 / ND 长曝光 / 景深 / 等效焦距 / 存储续航 / B 门·长曝光计时 / 水平仪
- 「相册」：照片网格、筛选、大图、多选下载与删除
- 「水印」：经典版式与艺术版式

## 下载安装

- 安装包：[release/NiConn-v2.1.0.apk](release/NiConn-v2.1.0.apk)
- 版本：**v2.1.0**（versionCode 23，debug 签名）
- 构建日期：2026-12-30
- 单元测试：462 个单元测试全部通过
- 更新说明：[docs/releases/v2.1.0.md](docs/releases/v2.1.0.md)
- 文件大小：22,340,411 bytes（约 21.3 MiB）
- SHA-256：`094ecca957af2c970ed6b451eca0d8cdd0621b35d5661a485e8aa32430cd6f3b`
- 安装：允许「安装未知来源应用」，或执行：

```bash
adb install -r release/NiConn-v2.1.0.apk
```

历史版本见 [Releases](https://github.com/Debugzzz/NiConn/releases)。

## 使用步骤

### 连接相机

1. 手机开启移动热点（SSID 建议不要使用中文）。
2. 相机：网络菜单 → 连接至智能设备 → Wi-Fi 连接（STA 模式）→ 创建配置文件并连接手机热点，停留在配对界面。
3. 打开 NiConn：点击「开始发现」→ 选择相机 → 配对成功后在相机上按 OK → 点击「重新连接」。
4. 连接完成后可进入「取景」「工具」「相册」「水印」。

### 间隔拍摄

- **App 控制**：工具 → 间隔拍摄 → 在 App 内设置间隔、张数 / 时长、fps 与拍摄选项 → 开始间隔拍摄。
- **相机内置**：先在相机菜单打开「间隔拍摄」并设置间隔、张数 / 次数、曝光平滑等 → 回到 App 工具 → 间隔拍摄 → 切换到「相机内置」→ 读取配置后点击开始；拍摄中可随时停止。

### 参数设置

- 工具 → 参数设置（或点击工具页顶部的参数摘要卡）→ 查看当前模式（只读展示，切换拍摄模式需在相机端操作）与 8 项参数 → 点击可调参数块，在底部选择面板中左右滑动 / 点选新值（松手或点选后提交）→ 点击「完成」返回；不可调项会自动置灰并显示原因。参数由后台约每 0.8 秒自动同步，界面显示「自动同步」状态；写入失败会提示并回读相机真实值。
- **优化校准（Picture Control）**：在参数设置页「色彩与测光」下方点击「优化校准」卡片打开底部面板 → 在顶部横向风格 chips 中切换当前优化校准 → 拖动滑块微调效果级别 / 锐化 / 清晰度 / 对比度 / 亮度 / 饱和度 / 色相 / 单色系滤镜与色调等（松手写入），或点选自动 / 开关 / 枚举立即生效 → 需要还原时点击「恢复默认」→ 点击「完成」关闭面板。场景模式、相机只读、HLG 色调或设备不支持相关命令时卡片会置灰并说明原因。

### 自动包围

- 工具 → 自动包围 → 选择曝光（AE only）/ 白平衡 / 动态 D-Lighting，调整张数、步长与拍摄顺序 → 开始包围拍摄；运行中可停止，完成或停止后自动恢复相机原设置。

## 编译与测试

环境要求：JDK 17+、Android SDK（compileSdk 36）、Android Studio 或命令行 Gradle。

```bash
# 构建 debug APK
./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

# 运行全量单元测试
./gradlew :app:testDebugUnitTest

# 构建 release（未配置签名时使用 debug 签名）
./gradlew :app:assembleRelease
```

每次 push / pull_request 会由 GitHub Actions CI 运行单元测试与 debug 构建；推送 `v*` 标签时，GitHub Actions 会先运行单元测试并构建校验，优先上传仓库内已构建的 `release/NiConn-<tag>.apk`（缺失时回退使用 CI 构建产物），Release 资源命名为 `NiConn-v<tag>.apk`。

## 技术栈

- Kotlin + Jetpack Compose（Material3）
- 协程（Coroutines / Flow）
- PTP/IP over Wi-Fi：mDNS（`_ptp._tcp`）发现 + TCP 15740 私有帧协议
- 协议细节（帧格式、配对码、LiveView、相册、间隔拍摄命令等）见 [docs/PROTOCOL.md](docs/PROTOCOL.md)
- 单元测试：JUnit4 + Mock 相机服务器
- minSdk 26（Android 8.0+）/ targetSdk 36

## 兼容性

- 实测：尼康 **Z50II**（固件 V1.04）、小米 15（HyperOS 3）
- 理论上兼容 EXPEED 7 系列机型，未逐一验证；连接页已内置 Z9 / Z8 / Zf / Z6III / Z5II / Z5IIC / Z50II / Z70 / ZR 官方正面图，其它机型使用通用占位图
- 间隔拍摄相机内置模式已通过 Z50II 真机验证：`InitiateOpenCaptureV` / `TerminateOpenCaptureV` / `GetOpenCaptureInfo` / `OpenCaptureComplete` 事件
- 电子快门通过相机静音模式（`SilentMode 0x0001D011`）实现；部分拍摄模式下相机可能拒绝切换，此时会记录日志并按普通拍摄继续

## 目录结构

```
app/src/main/java/com/niconn/
├── app/          # 连接、取景、相册、水印、设置与主界面
├── discovery/    # mDNS 相机发现
├── protocol/     # PTP/IP 帧、命令、数据集与事件解析
├── service/      # 相机控制、LiveView、相册、间隔拍摄控制器
├── interval/     # 间隔拍摄双模式界面、ViewModel、前台服务
├── tools/        # 参数设置 / 优化校准 / ND 长曝光 / 景深 / 等效焦距 / 存储续航 / B 门 / 水平仪 / 自动包围
├── watermark/    # 照片水印渲染与 EXIF
└── update/       # GitHub Releases 检查更新
app/src/main/res/ # 中英文文案与资源
docs/             # 协议文档、路线图与工具规划
assets/           # 应用图标与机型产品图
release/          # 预编译 APK
```

## 已知限制与注意事项

- App 无法直接打开或修改相机间隔拍摄菜单里的参数，相机内置模式只能读取配置并直接启停；参数请先在相机菜单设好。
- App 控制模式只逐张触发相机拍照；成片时长与 fps 仅作成片预估，不在手机端合成视频，也不自动下载照片。
- 取景页与间隔拍摄的「使用电子快门」通过相机 `SilentMode` 实现，开启期间可能影响闪光等设置；拍摄结束会自动恢复原值，但若 App 被系统强杀或相机断连，建议检查相机静音模式是否仍处于开启状态。
- 相册下载与删除需要保持相机连接；大文件下载中途断连会产生不完整临时文件，App 会自动清理。
- 相机内置间隔拍摄进行中，部分相机菜单与参数设置会被相机禁止，这是相机固件行为。
- 参数设置页仅只读展示当前拍摄模式，不支持在 App 内切换 P / A / S / M / AUTO / SCN 或 U1–U3，需在相机机身上切换模式。
- 参数设置与自动包围通过相机原生属性读写：拍摄模式、HDR、RAW 格式等限制可能导致相机拒绝，界面会置灰说明或给出提示；参数写入失败会提示并回读相机真实状态。
- 优化校准（Picture Control）依赖相机对相关 PTP 命令的支持：Scene 场景模式下相机拒绝 `ActivePicCtrlItem`，卡片置灰；相机只读（GetSet=0）、HLG 色调不可调、设备不支持相关命令时同样置灰并说明；字段是否可调及是否支持自动以相机返回的能力位为准，数值范围按规范 9.9 给出保守实现（实际以相机接受为准）；RAW 文件不受优化校准影响（仅 JPEG / HEIF 直出与取景预览）；原生属性仍待 Z50II 真机验证。
- 使用 `specialUse` 类型前台服务（熄屏守护）；如需上架应用商店，需在 Play Console 声明用途。

## 素材来源

- **机型图片**：`app/src/main/res/drawable-nodpi/camera_nikon_*_front.webp`（Z9 / Z8 / Zf / Z6III / Z5II / Z5IIC / Z50II / Z70 / ZR）及合图 `docs/expeed7-camera-lineup.jpg` 来自 Nikon 官网各机型产品页 `product_01_01.jpg`，经去白底、裁切和透明 WebP 压缩处理；图片版权归 Nikon Corporation 所有，仅用于对应相机型号的识别展示，不代表 Nikon 的授权或认可。
- **照片水印**：经典版式与艺术版式参考 [photix-mark-web](https://github.com/LeoonLiang/photix-mark-web)（作者 [@LeoonLiang](https://github.com/LeoonLiang)，MIT License）；水印使用的品牌 Logo 取自该仓库 `public/logos/`（如 `nikon.png`），相关版权与商标归各自权利人所有，仅用于根据照片 EXIF 品牌信息添加品牌标识。

## 致谢

本项目的**照片水印**功能在设计上借鉴了开源项目 [**photix-mark-web**](https://github.com/LeoonLiang/photix-mark-web)（作者 [@LeoonLiang](https://github.com/LeoonLiang)，MIT License）：

| 本应用 | photix-mark-web 对应实现 |
| --- | --- |
| 经典版式 | `app/lib/templates/standard1.ts` + `app/lib/processors/watermark.ts` |
| 艺术版式 | `app/lib/templates/blurBackground.ts` 的 10 步处理器管线 |

本应用的水印渲染为**原生 Kotlin + Android Canvas 独立重写**，未引入其源代码、模板文件或运行时依赖（不依赖 WebView）；版式几何公式、取整规则与处理顺序逐项对齐上游实现。品牌 Logo 取自该仓库 `public/logos/`。

## 贡献者

- [@Debugzzz](https://github.com/Debugzzz) — 项目发起与维护、PTP/IP 协议逆向与抓包分析、真机验证
- [@deepseek-ai](https://github.com/deepseek-ai) — 开发协作：功能实现、代码审查与重构

## 法律与合规声明

- 本项目为独立实现的第三方兼容工具，与 Nikon Corporation 无隶属、合作、授权或认可关系，不包含尼康官方软件（SnapBridge / WTU 等）的任何源代码或二进制文件。
- 「Nikon」「SnapBridge」等名称及商标归其权利人所有，本项目仅在说明设备兼容性与识别相机型号的必要范围内使用，不表示任何官方认可或授权。
- 连接页 9 款机型正面图、九机型合图及文档中展示的机型图片均来自 Nikon 官方产品页（详见[素材来源](#素材来源)），版权归 Nikon Corporation 所有，仅用于对应相机型号的识别展示；如权利人提出异议，将及时移除相关内容。
- 照片水印的品牌 Logo 取自 photix-mark-web 仓库 `public/logos/`，仅用于根据照片 EXIF 品牌信息添加对应品牌标识，相关版权与商标归各自权利人所有（详见[素材来源](#素材来源)）。

## 许可条款（非商用源码许可）

本项目采用 [PolyForm Noncommercial License 1.0.0](LICENSE)（source-available，非 OSI 认证的开源许可证），并附加 [**Anthropic PBC 及其关联方排除条款**](LICENSE)（见 `LICENSE` 末尾），最终以 `LICENSE` 原文为准。

- ✅ 允许：任何非商业目的的使用、学习、研究、修改与分发；个人使用，以及慈善、教育、公共研究、公共安全 / 健康、环保和政府机构的使用亦在许可范围内。
- ❌ 禁止：商业目的的使用、修改、分发或集成（包括收费分发、商业产品 / 服务集成等）。
- ❌ 排除：**Anthropic PBC 及其关联方不获得本项目任何许可**（无论商业或非商业目的）。其中“关联方”包括其母公司、子公司、继承方、受让方，以及控制、被控制或与其共同受控的实体。排除对象包括 Anthropic PBC 及其关联方，代表其行事的董事、高管、员工、承包商、代理，以及由其拥有、运营、控制或为其运行的 Claude、Claude Code、ClaudeBot 等产品、服务、爬虫、训练 / 评测流水线和自动化系统（含后续版本与内部研究系统）。上述主体不得访问、复制、抓取、索引、摄入、存储、训练、预训练、后训练、微调、强化学习、蒸馏、评测、基准测试、生成合成数据、修改、分发或以其他方式使用本项目及其任何部分、副本、衍生作品、数据集、合成数据、基准或模型权重；被许可人亦不得向其转授、出售或提供上述材料，或允许其访问、处理。所有文本与数据挖掘权均明确保留。仅在公开仓库或网站托管本项目本身不构成违反本条款。违反者不获得任何许可，已授予的许可自动终止（非排除方被许可人在收到书面通知后 30 天内改正的除外）；下游善意接收方不受影响。以上为摘要，最终以 [`LICENSE`](LICENSE) 原文为准。
- 分发时必须向接收者提供本许可证全文或官方链接（https://polyformproject.org/licenses/noncommercial/1.0.0/），并保留 `LICENSE` 中的 Required Notice 版权声明。
- 本许可仅覆盖项目作者拥有版权的代码；上述 Nikon 机型图、水印品牌 Logo、商标及第三方依赖不包含在本许可范围内，适用其各自权利与许可条款。
