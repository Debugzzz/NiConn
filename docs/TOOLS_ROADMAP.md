# NiConn 实用功能规划（工具 Tab）

更新：2026-12-30

底部导航已调整为 **连接 / 取景 / 工具 / 相册 / 水印**，新增居中「工具」Tab，页面大标题为「实用功能」。
本文件记录「工具」页里**已经实现的间隔拍摄与首批 4 个计算工具**，以及**其余可落地工具**的方案、优先级和工程注意点。

---

## 一、已实现：间隔拍摄（双模式，2026-12-29）

### 入口与页面

```
底部「工具」Tab → 实用功能页 → 间隔拍摄卡片 → 间隔拍摄设置页（App 控制 / 相机内置）→ 对应运行页
```

工具页中间隔拍摄、首批 4 个计算工具，以及 v1.1.1 新增的「B 门 / 长曝光计时」和「水平仪」均可点击进入（后两者已接入相机数据）。

### 双模式

1. **App 控制（默认）**：设置页沿用旧延时摄影策划页样式与字号，可选拍摄间隔（1 秒–10 分钟等）、张数/拍摄时长联动、输出帧率 24/30/60 fps 与成片时长自动计算（张数 ÷ fps）、首张自动对焦、熄屏守护、拍摄提示音；App 通过 `InitiateCaptureRecInMedia (0x9207)` + `DeviceReady (0x90C8)` 按计划逐张触发相机拍照，支持暂停/继续、重试本张、结束二次确认、提示音和前台进度通知。
2. **相机内置**：参数在相机菜单设置，App 读取当前配置（总张数/总时长/估算间隔）并通过 `InitiateOpenCaptureV/TerminateOpenCaptureV` 直接启停相机内置间隔拍摄，显示相机返回的剩余张数/剩余时间；App 无法修改相机菜单参数，也不自动下载照片。

### 真机协议实测（Z50II，固件 V1.04）

- 支持 `InitiateOpenCaptureV (0x9445, [1])` 直接启动相机菜单中已设好的间隔拍摄，返回 `Parameter1=总张数`、`Parameter2=总时长秒数`（实测 300 张 / 17943 秒）。
- `TerminateOpenCaptureV (0x9446)` 停止成功；约 1 秒后收到 `OpenCaptureComplete (0xC10F)` 事件，事务号与启动命令一致，结束原因为 `0xFFFFFFFF`（中途停止）。
- 拍摄中 `GetOpenCaptureInfo (0x9447, [1])` 返回 `condition=1`、**剩余张数**和**剩余秒数**（实测启动后约 299 张 / 17940 秒并持续递减）；停止后恢复显示原配置（300 张 / 17943 秒，`condition=0`）。
- `SpecialShootingMode (0x0001D002)` 拍摄中为 1，空闲为 0。
- 协议**没有**打开/修改相机间隔拍摄菜单参数的接口（间隔、张数、曝光平滑、延时视频等），厂商 4 字节属性探测也未发现可写参数。因此 App 只读取菜单配置并直接启停拍摄，参数必须在相机菜单设好。

### 设置页

- **相机菜单引导**：先在相机菜单打开「间隔拍摄」并设置间隔、张数/次数、曝光平滑等。
- **读取相机当前配置**：连接后自动调用 `GetOpenCaptureInfo(1)`，显示总张数、总时长与估算间隔（如 300 张 / 约每 60 秒一张）；支持手动「重新读取」；拍摄中显示剩余张数/时间。
- **开始间隔拍摄**：连接后直接发送 `InitiateOpenCaptureV(1)` 启动，不使用 App 侧虚拟间隔参数，也没有帧率/成片时长等无效配置。

### 拍摄进行中页

- 根据相机返回的剩余张数与剩余时间显示 `已拍摄 / 总张数`、百分比进度条、已用时间、预计剩余与预计结束时刻。
- 停止拍摄需二次确认；停止中显示等待状态，直到收到 `OpenCaptureComplete` 或超时。
- 完成后提示照片保存在相机存储卡（可在相册查看）；支持「再拍一次 / 完成」；中途停止保留已拍张数。
- 连接断开时保留页面提示「相机可能仍在间隔拍摄」，不误报已停止。
- 前台监控服务 + `PARTIAL_WAKE_LOCK` + 常驻通知，锁屏/切后台仍可接收进度与完成事件；相机本身独立运行，手机断连不影响拍摄。

### 代码位置

| 模块 | 文件 |
| --- | --- |
| 底部 Tab / 导航 | `app/src/main/java/com/niconn/app/MainScreen.kt` |
| 工具页 + 间隔拍摄路由 | `app/src/main/java/com/niconn/tools/ToolsScreen.kt` |
| 设置页 | `app/src/main/java/com/niconn/interval/IntervalShootingSetupScreen.kt` |
| 拍摄进行中页 | `app/src/main/java/com/niconn/interval/IntervalShootingRunningScreen.kt` |
| 主视觉与格式化 | `app/src/main/java/com/niconn/interval/IntervalShootingArt.kt` |
| ViewModel | `app/src/main/java/com/niconn/interval/IntervalShootingViewModel.kt` |
| 前台监控服务 | `app/src/main/java/com/niconn/interval/IntervalShootingService.kt` |
| 协议控制器 | `app/src/main/java/com/niconn/service/IntervalShootingController.kt` |
| 协议解析 | `app/src/main/java/com/niconn/protocol/OpenCaptureCodec.kt` |
| 单元测试 | `IntervalShootingControllerTest`、`IntervalShootingFormatTest` |

### 已知限制

- App 无法直接打开相机菜单或修改间隔拍摄设置，只能读取并启停；相机菜单在连接手机时可能不可操作，请先设好再连接。
- 相机内置间隔拍摄的进度以 `GetOpenCaptureInfo` 为准；若固件不支持该命令则回退到事件计数/时间估算。
- 若相机处于 HDR、包围曝光、Bulb、镜头回缩等不允许间隔拍摄的状态，启动会被拒绝（`Access_Denied`），界面会显示对应提示。
- 使用 `specialUse` 类型前台服务；如需上架应用商店，需在 Play Console 声明用途。

## 二、已实现：首批工具（P0，2026-12-29）

工具页「计算与参考」4 张卡片现已可点击，统一走 `ToolsScreen` 子路由（隐藏底部导航、不透明推入/推出转场、按路由保存滚动位置）。

| 工具 | 核心逻辑 | 页面 | 单测 |
| --- | --- | --- | --- |
| ND 长曝光 | `tools/nd/NdCalculator.kt` | `NdLongExposureScreen.kt` | `NdCalculatorTest`（17） |
| 景深 / 超焦距 | `tools/dof/DofCalculator.kt` | `DepthOfFieldScreen.kt` | `DofCalculatorTest`（8） |
| 等效焦距 / 视角 | `tools/fov/FovCalculator.kt` | `FieldOfViewScreen.kt` | `FovCalculatorTest`（10） |
| 存储 / 续航估算 | `tools/storage/StorageEstimator.kt` | `StorageEstimatorScreen.kt` | `StorageEstimatorTest`（15） |

- 新增 50 个纯 JVM 单测；全量单测 166 → 216 个通过。
- 每个工具使用独立字符串资源文件（`strings_tools_*.xml`，中英文各一份），不污染主 `strings.xml`。
- 计算类逻辑零 Android 依赖，可脱离相机离线使用；存储估算在连接相机时自动读取 `CameraDetails` 的 SD 可用空间与电量，未连接时可手动输入推演。
- 存储/续航中的电量张数为粗略估算（常量 `SHOTS_PER_BATTERY_PERCENT = 3`，满电约 300 张，界面明确标注「估算」）。

---

## 三、规划中的工具（可落地清单）

| 状态 | 优先级 | 工具 | 类型 | 依赖 | 复杂度 |
| --- | --- | --- | --- | --- | --- |
| 已实现 | P0 | ND 长曝光计算 | 离线计算 | 无 | 低 |
| 已实现 | P0 | 景深 / 超焦距 | 离线计算 | 无 | 低 |
| 已实现 | P0 | 等效焦距 / 视角 | 离线计算 | 无 | 低 |
| 已实现 | P0 | 存储 / 续航估算 | 离线 + 相机信息 | `CameraDetails`（已有） | 低 |
| 已实现 | P1 | B 门 / 长曝光计时 | 计时器 + PTP 相机数据 / 远程 B 门 | `0x500E` / `0x500D` / `0xD0BE` / `0x920C` | 中 |
| 已实现 | P1 | 水平仪 | 相机水平传感器 | `0xD067` / `0xD07D` / `0xD07E` | 低-中 |
| 已实现 | P1 | 自动包围（曝光 / 白平衡 / ADL） | 相机原生包围属性 + 逐张触发 | 已接入 U1–U3 模式解析并单测；待 Z50II 真机验证 | 中 |
| 规划中 | P2 | 对焦包围 | PTP 对焦步进 | 需确认 Z50II 对焦步进属性 | 中-高 |
| 规划中 | P2 | 黄金时刻 / 蓝调时刻 | 离线天文计算 | 定位权限 | 中 |
| 规划中 | P2 | 拍摄参数速查 | 静态内容 | 无 | 低 |

### 1. ND 长曝光计算（P0）

- **场景**：装 ND8 / ND64 / ND1000 后，按未加镜时的测光快门换算加镜后的快门。
- **输入**：ND 档位（ND2 / 4 / 8 / 16 / 32 / 64 / 128 / 256 / 512 / 1000 或手动档数）、原始快门（1/8000s ~ 30s）、可选取景页当前快门。
- **公式**：`新快门 = 原快门 × 2^ND档数 = 原快门 × ND 倍率`。
- **输出**：加镜后快门（按标准快门档展示，如 1/125s、2s、30s、1m30s）；超过 30s 提示需要 B 门。
- **实现**：纯 Kotlin `NdCalculator`，标准快门档复用 `formatShutterValue` 的分母表（需要反向换算成倍率）。
- **验收**：ND1000、1/125s → 8s；ND64、1/60s → 约 1s。

### 2. 景深 / 超焦距（P0）

- **输入**：画幅（FX / DX，Nikon DX 系数 1.5）、焦距 mm、光圈 f/N、对焦距离 m。
- **常量**：允许弥散圆 FX 取 0.030 mm、DX 取 0.020 mm（可放高级选项）。
- **公式**：
  - 超焦距 `H = f² / (N × c) + f`；
  - 近界 `Dn = s × (H - f) / (H + s - 2f)`；
  - 远界 `Df = s × (H - f) / (H - s)`（`s >= H` 时为无穷远）；
  - 总景深 `Df - Dn`。
- **输出**：近界 / 远界 / 总景深 / 超焦距（m），并对焦距离小于焦距等非法输入做校验。
- **验收**：50mm f/8 对焦 3m（FX）结果与主流景深计算器一致（容差 1 cm）。

### 3. 等效焦距 / 视角（P0）

- **输入**：物理焦距 mm、画幅（DX / FX）。
- **输出**：
  - 等效 35mm 焦距：DX `f × 1.5`，FX 不变；
  - 水平 / 垂直 / 对角线视场角：`FOV = 2 × atan(画幅尺寸 / (2f))`，FX 36×24mm，DX 23.5×15.7mm（Z50II）。
- **实现**：纯计算 `FovCalculator`；结果保留 0.1°。
- **验收**：DX 16mm → 等效 24mm；水平视角约 72.6°。

### 4. 存储 / 续航估算（P0）

- **输入**：格式（RAW+JPG / RAW / JPG）、单张大小（可改默认值）、可用容量、电池百分比与预计拍摄时长。
- **数据来源**：
  - 已连接相机：复用 `ConnectionState.Session.details` 的 `storageCards.freeSpaceBytes` 与 `batteryPercent`（v0.2.2 已有）；
  - 未连接：手动输入容量。
- **默认参考**（Z50II 24MP）：RAW+JPG 约 30 MB / 张，RAW 约 24 MB / 张，JPG Fine 约 9 MB / 张。
- **输出**：可拍张数、可拍时长（按当前间隔）、存储是否足够；续航按电池百分比给出粗略可拍张数，并明确标注「估算」。
- **实现**：纯 Kotlin `StorageEstimator`。
- **验收**：剩余 32 GB、RAW+JPG 30 MB → 约 1092 张。

### 5. B 门 / 长曝光计时（P1）

- **第一阶段（推荐先做）**：手机端倒计时器
  - 预设 8s / 15s / 30s / 60s / 2min / 5min / 自定义；
  - 开始 / 取消，结束提示音 + 震动；
  - 可选倒计时常驻通知（复用 `IntervalShootingService` 的通知渠道思路）。
- **第二阶段（需真机验证）**：通过 PTP 切换 M 模式 + Bulb 快门（`0xFFFFFFFF`）触发 `InitiateCaptureRecInMedia`，到点再结束拍摄并恢复原参数。当前协议文档未记录可靠的 B 门结束命令，先不承诺自动触发相机。
- **验收**：计时误差 < 50ms；屏幕熄灭后能按时提醒（通知权限）。

### 6. 水平仪（P1）

- **输入**：`SensorManager` 的加速度计 / 重力传感器（`TYPE_GRAVITY` 优先，回退 `TYPE_ACCELEROMETER`）。
- **输出**：俯仰角（pitch）与横滚角（roll），圆形气泡 + 刻度；接近水平时变琥珀色并轻震动。
- **实现**：Compose Canvas 绘制，页面不可见时注销监听；支持「校准零点」（把当前姿态记为 0°）。
- **注意**：水平仪反映的是**手机姿态**；只有手机与相机同向固定（如冷靴 / 三脚架手机夹）时才能代表相机水平，界面需注明。

### 7. 自动包围（曝光 / 白平衡 / 动态 D-Lighting，已实现，待真机验证）

- **场景**：一次触发一组不同曝光 / 色温 / 动态 D-Lighting 强度的照片，用于 HDR、白平衡挑选或 ADL 合成。
- **入口**：工具页「间隔拍摄」之后的独立摘要板块（实时显示当前模式 / 原包围 / HDR / 曝光步长），点击进入设置页。
- **输入**：类型（曝光 AE only / 白平衡 / 动态 D-Lighting）、张数（曝光 / 白平衡 3 / 5 / 7 / 9，ADL 2–5）、步长（按 `ExposureEVStep 1/3、1/2、1 档`过滤）、拍摄顺序、M 档变化量；7/9 张与 ≥2.0 EV 步长互斥、ADL 强度仅 2 张可选、M 档变化量仅 M 档（含 U 模式映射为 M）生效。
- **模式判定**：读取 `ExposureProgramMode (0x500E)`；处于 U1/U2/U3 时追加读取 `UserMode (0xD0FC)` 解析实际模式（0–18 → 场景 SCN、19 → P、20 → S、21 → A、22 → M、23 → AUTO）。映射为 P/A/S/M 才允许自动包围，映射为 M 时解禁 M 档变化量；AUTO/SCENE 或无法读取时阻断并提示；模式卡显示实际模式名称与描述（如「用户模式 U1 · 光圈优先 A」）。运行页 Hero 显示实际相机型号（`shortCameraName`，缺失回退 `Z50II`）。
- **实现路径**：
  1. 开始前读取并快照相机原包围设置（`EnableBracketing 0xD0C0`、`BracketingType 0xD078`、`AEBracketingPattern/Step`、`WBBracketing*`、`ADLBracketing*`、`BracketingOrder 0xD07A`、`SelectBracketChangeFactor 0xD079` 等）；
  2. 写入本次包围配置（先关 `EnableBracketing`，再写类型 / 步长 / 张数 / 顺序 / 变化量，最后开启）并回读校验；
  3. 逐张 `InitiateCaptureRecInMedia (0x9207)` + `DeviceReady (0x90C8)` 轮询，`AEBracketingCount (0xD0C3)` 仅作日志辅助校验，进度以 App 触发张数为准；
  4. 完成 / 停止 / 取消 / 异常后按类型分组恢复原设置（先按原类型切组再写对应 Pattern/Step，最后恢复原类型与开关）；恢复失败支持「重试恢复 / 仍然退出」。
- **风险**：原生包围属性为规范声明，仍待 Z50II 真机验证读写、触发与计数复位语义；WB 包围需非 RAW 格式、ADL 需 SDR 色调；U1/U2/U3 已支持：读取 `UserMode (0xD0FC)` 解析实际模式，映射为 P/A/S/M 可用，AUTO/SCENE 或无法读取时阻断并提示；运行页保持屏幕常亮、需前台。

### 8. 对焦包围（P2，需协议验证）

- 适合景深合成（微距 / 风光前景）。
- **前置条件**：Nikon PTP 是否暴露可用的对焦步进属性（如 `LiveViewSelector` / 对焦驱动步进等）尚未在 Z50II 上验证。
- **降级方案**：若协议不支持精确步进，只提供「张数 + 间隔提示 + 每张手动/半按对焦」的引导式拍摄。
- **实现前先抓包 / 查规范**，不先做半成品 UI。

### 9. 黄金时刻 / 蓝调时刻（P2）

- 根据定位与日期离线计算太阳高度角（NOAA 简化公式），展示日出 / 日落 / 黄金时刻 / 蓝调时刻时间段。
- 需要定位权限；拒绝授权时允许手动输入城市 / 经纬度。
- 可与间隔拍摄联动：在设置页显示「今天黄金时刻 17:42」并提示到相机菜单对齐结束时间（后续迭代）。

### 10. 拍摄参数速查（P2）

- 纯文字卡片：阳光十六法则、ND 档位表、互易律失效参考、常用光圈/景深直觉表。
- 无计算逻辑、无权限，适合作为工具页底部「参考」入口；优先级低于计算类工具。

---

## 四、工程约定

1. **纯计算模块放 `com.niconn.tools` / `com.niconn.interval` 下**，不依赖 Android，全部补 JUnit 单测。
2. **UI 复用 Matte Graphite 设计系统**（`Graphite.bg / surface / accent / accentText` 等），同时适配浅色 / 深色主题和 zh / en 两套字符串。
3. **能利用相机的工具优先用已有数据**：`CameraDetails` 已提供电量、SD 容量、镜头、快门次数，无需新增 PTP 查询。
4. **会修改相机状态的工具**（曝光包围、B 门触发、对焦包围）必须：开始前记录原值、结束时恢复、取消 / 异常也恢复，并在真机验收前标记为实验性。
5. **通知 / 后台能力**：长计时、间隔任务可复用间隔拍摄的 `foregroundServiceType="specialUse"` 服务与通知渠道，避免另起一套常驻通知。
6. **工具页入口**：实现一个新工具时，把对应卡片从「规划中」改为可点击，并新增独立页面（沿用 `ToolsScreen` 的子路由模式）。

---

## 五、建议实施顺序

1. ~~**ND 长曝光 + 景深/超焦距 + 等效焦距/视角**~~（已完成）；
2. ~~**存储 / 续航估算**~~（已完成，复用相机信息）；
3. **B 门 / 长曝光计时**（手机端版本）+ **水平仪**；
4. ~~**自动包围（曝光 / 白平衡 / 动态 D-Lighting）**~~（已实现并单测，待真机验证）；
5. 根据需求再评估对焦包围、黄金时刻、参数速查。
