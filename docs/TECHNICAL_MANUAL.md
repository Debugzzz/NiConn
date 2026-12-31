# NiConn 技术手册（适用 v2.2.2）

本手册面向开发与排障，记录 NiConn 的技术栈、架构、构建发布、核心功能实现、兼容性限制与验证状态。界面操作与常见问题见 [USER_MANUAL.md](USER_MANUAL.md)；PTP/IP 帧格式、命令码与数据集细节见 [PROTOCOL.md](PROTOCOL.md)。

NiConn 是独立实现的第三方兼容工具，与 Nikon Corporation 无隶属或授权关系。

## 1. 技术栈与架构

### 1.1 技术栈

| 项目 | 说明 |
| --- | --- |
| 语言 / UI | Kotlin + Jetpack Compose（Material3） |
| 异步 | Coroutines / Flow，`StateFlow` 驱动 ViewModel 与界面 |
| 通信 | PTP/IP over Wi-Fi：mDNS `_ptp._tcp.local` 发现 + TCP 15740 私有帧协议 |
| 测试 | JUnit4 + Mock 相机服务器（`protocol/MockCameraServer.kt`） |
| Android | `minSdk 26`（Android 8.0+）、`targetSdk 36`、`compileSdk 36` |
| 包名 | `applicationId` / `namespace` 均为 `com.niconn.app` |
| 构建 | Gradle Wrapper + JDK 17 |

### 1.2 分层

- **`protocol`**：PTP/IP 帧编解码、TCP 重组、命令 / 数据集 / 属性组 / 事件解析与 `PtpIpSession` 会话。
- **`service`**：`CameraService` 与相机信息、属性读写、实时取景、相册、电子快门、间隔拍摄控制器；另有已保存相机、会话保活服务、EXIF 与 NEF 预览定位、缩略图缓存。
- **`tools` / `interval` / `watermark` / `update`**：各功能模块的 Model、Controller / ViewModel、界面与存储。
- **`app`**：应用入口、底部导航、连接页、取景页、相册页、水印入口、设置抽屉与全局样式 / 文案切换。
- **进程级状态**：`NiConnApplication` 持有 `CameraService`、设置存储与已保存相机，Activity 重建时连接不丢失。

## 2. 目录结构

```text
app/src/main/java/com/niconn/
├── AppLog.kt          # 应用日志（环形缓冲 + logcat）
├── app/               # 连接、取景、相册、水印入口、设置、主界面与通用 UI
├── discovery/         # mDNS 相机发现（NsdCameraDiscovery）
├── protocol/          # PTP/IP 帧、TCP 重组、命令/数据集/事件编解码与会话
├── service/           # CameraService、Info/Prop/LiveView/Gallery/Interval 控制器、
│                      # 保活服务、已保存相机、EXIF/NEF 定位、缩略图缓存
├── interval/          # 间隔拍摄双模式界面、ViewModel、前台服务与成片预估
├── tools/
│   ├── params/        # 参数设置与优化校准（Picture Control）
│   ├── bracket/       # 自动包围（计划、控制器、ViewModel、界面）
│   ├── bulb/          # B 门 / 长曝光计时
│   ├── level/         # 水平仪
│   ├── nd/ dof/ fov/  # ND 长曝光、景深 / 超焦距、等效焦距 / 视角
│   └── storage/       # 存储 / 续航估算
├── watermark/         # 水印布局、渲染、颜色、EXIF、NEF 内嵌 JPEG 与存储
└── update/            # GitHub Releases 检查更新
app/src/main/res/      # 中英文文案、主题、图标与机型图资源
app/src/test/          # 单元测试与 Mock 相机服务器
docs/                  # 用户/技术/协议文档、发布说明与手册资源
assets/                # 应用图标与素材
release/               # 仓库内预编译 APK
```

## 3. 构建、测试与发布

### 3.1 本地构建与测试

环境：JDK 17、Android SDK（`compileSdk 36`）。常用命令：

```bash
# 全量单元测试 + debug APK
./gradlew :app:testDebugUnitTest :app:assembleDebug

# 仅构建 debug / release
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

- debug 产物位于 `app/build/outputs/apk/debug/app-debug.apk`。
- `assembleRelease` 未配置正式签名时生成 unsigned APK；仓库发布包与 GitHub Release 资产均来自 debug 构建（debug 签名）。
- 截至 **v2.2.2**，单元测试共 **503 个**，全部通过（0 失败 / 0 错误 / 0 跳过）。

### 3.2 CI

`.github/workflows/ci.yml` 在每次 `push` / `pull_request` 触发：

1. 检出代码，JDK 17（Temurin），缓存 Gradle。
2. 运行 `./gradlew :app:testDebugUnitTest --no-daemon`。
3. 运行 `./gradlew :app:assembleDebug --no-daemon`。
4. 上传单元测试报告与 `app-debug.apk` 构建产物。

### 3.3 发布流程

`.github/workflows/release.yml` 在推送 `v*` 标签时触发：

1. 先运行单元测试并构建 debug APK 做校验。
2. 准备发布 APK：若仓库内存在 `release/NiConn-v<ver>.apk`（如 `release/NiConn-v2.2.2.apk`），优先复制该文件；否则回退使用本次 Release 流程构建的 debug APK。
3. 资源名统一为 `NiConn-v<ver>.apk`（如 `NiConn-v2.2.2.apk`）。
4. 使用 `docs/releases/v<ver>.md` 作为 Release 正文创建 GitHub Release。

发布前需保证：

- `docs/releases/v<ver>.md` 已存在且内容完整。
- `CHANGELOG.md` 已追加对应版本记录。
- 如需仓库内预编译包，将 APK 放入 `release/NiConn-v<ver>.apk`。

### 3.4 版本规则

- Git 标签 `vX.Y.Z` 对应 `app/build.gradle.kts` 的 `versionName`。
- `versionCode` 单调递增（v2.2.2 为 31），保证覆盖安装可升级。
- 签名需保持一致；当前发布包为 debug 签名，签名变化会导致覆盖安装失败。
- 升级说明中注明来源版本与兼容范围，历史版本见 `CHANGELOG.md` 与 GitHub Releases。

## 4. 核心实现说明

### 4.1 连接与相机信息

- **发现**：`NsdCameraDiscovery` 通过 Android NSD 发现 `_ptp._tcp.local`，读取实例名（如 `Z50_2_8095684`）、SRV 端口 15740 与 TXT `guid`。
- **会话**：`PtpIpSession` 建立命令通道（type1/2 Init Command）与事件通道（type3/4 Init Event），按序执行 `GetDeviceInfo (0x1001)`、`OpenSession (0x1002, 2)`。
- **配对**：首次连接通过 `GetPtpipPairingCode (0x952B)` 获取验证码并展示，`CompletePairing (0x935A, [0x2001])` 完成配对；配对后相机会自行结束会话，需要重新连接建立正式会话；已配对客户端重连跳过验证码。
- **保存相机**：`SavedCameraStore` 持久化最近成功连接的实例名与主机地址，支持跳过发现快速重连与删除记录。
- **连接管理**：`CameraService` 统一管理会话与子控制器；断开 / 重连时取消旧后台任务，避免旧读取回写。
- **相机信息**：
  - 型号 / 固件 / 序列号来自 `GetDeviceInfo`，型号代码映射为展示名（如 `Z50_2 → Nikon Z50II`）。
  - 电量读取 `GetDevicePropValue 0x5001`。
  - 镜头读取 `LensID 0xD0E0` / `LensSort 0xD0E1`，未知时回退最新照片 EXIF。
  - 存储卡容量取自 `GetStorageInfo 0x1005`，照片数取自 `GetNumObjects 0x1006`。
  - 快门次数读取最新 JPEG / NEF 前 256KB，解析 Nikon MakerNote 标签（0x00A7，缺失回退 0x0037）。
  - 单项失败、未插卡或读取中逐项降级显示，不阻塞连接。
- **机型图**：`CameraProductImages` 内置 9 款 EXPEED 7 机型（Z9 / Z8 / Zf / Z6III / Z5II / Z5IIC / Z50II / Z70 / ZR）官方正面图；未收录机型使用通用占位图。

### 4.2 实时取景与对焦

- **取景**：`StartLiveView (0x9201)` / `EndLiveView (0x9202)` 开关，轮询 `GetLiveViewImageEx (0x9428)` 获取约 640×424 MJPEG；帧率三档对应不同轮询间隔（省电约 5fps / 均衡约 12fps / 流畅最高目标约 60fps，实际受相机与链路限制）。
- **异常处理**：`Device_Busy (0x2019)` 退避重试；`Not_LiveView (0xA00B)` 时重新启动取景。
- **网格线**：按实际可见与裁剪区域计算三分线，横竖屏旋转后不穿过留白。
- **点按对焦**：根据每帧 LiveView 头部（1024 字节）的 whole / image 尺寸把点击坐标换算为整幅坐标，发送 `ChangeAfArea (0x9205)`，再 `AfDrive (0x90C1)` 并轮询 `DeviceReady (0x90C8)`；AF 框使用相机回传坐标绘制，横屏按旋转后位图尺寸换算。
- **参数同步**：取景页参数块与参数设置后台约每 0.8 秒读取当前值、枚举与可写状态，界面显示「自动同步」。
- **对焦模式**：按钮循环读写 `StillFocusMode (0xD061)`：AF-S / AF-C / AF-A / MF。
- **电子快门**：每次单张拍摄前读取 `SilentMode (0x0001D011)`，原值非 1 时临时写 1，拍摄完成 / 失败 / 取消后恢复；原值已为 1 不重复写入；拒绝或通信异常仅记日志，不阻断拍摄。相机处于静音模式期间可能限制闪光等设置。

### 4.3 参数设置与优化校准

- **只读模式**：当前拍摄模式来自 `ExposureProgramMode (0x500E)`，U1/U2/U3 结合 `UserMode (0xD0FC)` 解析实际模式；App 内不能切换模式。
- **8 项参数**：
  - 曝光：光圈 `0x5007`、快门 `0x500D`、ISO `0x500F`、曝光补偿 `0x5010`。
  - 色彩与测光：白平衡 `0x5005`、测光 `0x500B`。
  - 对焦：对焦模式 `0xD061`、对焦区域 `0xD05D`。
- **读写**：通过 `GetDevicePropDesc (0x1014)` 获取枚举、当前值与 GetSet，写入使用 `SetDevicePropValue (0x1016)`（扩展属性使用 `0x943C`）；写入失败提示并回读真实状态。
- **置灰规则**：
  - P 锁光圈 / 快门，A 锁快门，S 锁光圈；AUTO / SCN 锁定光圈、快门、ISO、白平衡与测光。
  - MF 下对焦区域固定单点。
  - 相机只读（GetSet=0）、未连接、M / S 下快门为 Bulb / Time 时置灰。
  - 置灰项仍显示相机实时读数并说明原因。
- **优化校准（Picture Control）**：
  - 打开面板即实时查询：`ActivePicCtrlItem (0xD200)` 属性描述枚举、`GetPicCtrlDataList (0x9443)`、`GetPicCtrlCapabilityList (0x9444)`；按需读取 `GetPicCtrlData (0x90CC)` / `GetPicCtrlCapability (0x90CF)`。
  - 切换当前优化校准写入 `ActivePicCtrlItem (0xD200)`；微调与恢复默认通过 `SetPicCtrlData (0x90CD)`。
  - 可用列表优先采用相机实时返回的枚举 / 列表，不添加静态臆测项，当前项始终保留；查询失败保留旧数据并支持重新查询。
  - 选中风格后重新读取该风格的当前数据、默认数据与能力，使字段、范围、默认值同步更新。
- **本地化规则**：
  - 内置 1–11 与创意 101–120 始终按当前 App 语言本地化显示，不被相机英文注册名覆盖。
  - 自定义 / 云创 / 其它未知编号优先显示相机返回的 `RegistrationName`（trim 后非空，不受语言过滤）；注册名为空时，201–209 中文显示「自定义 N」、英文显示「Custom N」，其余显示「优化校准 N」/「Picture Control N」。
  - 字段标签、取值与枚举同样跟随当前 App 语言。
- **特殊与限制**：
  - 字段按相机能力位动态显示 / 隐藏及决定是否支持自动；能力缺失时使用规范 9.9 的保守回退范围。
  - Scene 场景模式、GetSet=0、HLG 色调不可调、设备不支持相关命令时卡片置灰并说明。
  - RAW 文件不受优化校准影响（仅 JPEG / HEIF 直出与取景预览）。
  - 灵活颜色 / 云创创建的优化校准（`base=0`）在相机未返回能力位时不显示微调字段并提示不可调；`base=0` 且相机明确返回能力位时仍按能力显示。
  - Z50II 固件不通过 PTP 返回云优化校准槽位（301–309）时，面板提示在相机「管理优化校准 → 保存/编辑」保存为自定义槽位（如 C4–C9），保存后点「重新查询」。

### 4.4 间隔拍摄

#### App 控制

- **调度**：start-to-start 节奏，50ms tick 分段等待；每次到点以实际开拍时刻重锚定下一张目标（`now + intervalMs`），避免等待误差累积漂移。
- **超时 / 过载**：若单张拍摄耗时超过间隔，拍完后立即开始下一张并重新锚定，不追帧、不补拍、不堆积欠账。
- **单张执行**：发送 `InitiateCaptureRecInMedia (0x9207, [-1, 0])`（`Device_Busy` 最多重试 5 次），随后每 100ms 轮询 `DeviceReady (0x90C8)`，单张等待上限 10 秒。
- **首张预对焦**：启用后首张前执行一次 `StartLiveView` → `DeviceReady` → `AfDrive` → `DeviceReady`；失败仅记日志，不中断拍摄。
- **运行控制**：支持暂停 / 继续（冻结倒计时与已用时间）、停止、失败后重试本张（保留已拍张数与耗时，从下一张继续）。
- **电子快门**：整段开始前读取 `SilentMode`，必要时置 1 并在整段期间保持，结束 / 停止 / 出错后恢复原值；原值已为 1 不重复写入。
- 照片仅保存在相机存储卡，不自动下载，也不在手机端合成视频；成片时长与 fps 仅作预估。

#### 相机内置

- **读取配置**：`GetOpenCaptureInfo (0x9447, [1])` 获取相机菜单中设置的张数、时长与当前进度；菜单参数只读，App 无法修改。
- **启停**：`InitiateOpenCaptureV (0x9445, [1])` 启动（`Device_Busy` 最多重试 4 次、间隔 800ms），`TerminateOpenCaptureV (0x9446)` 停止（仅发送一次）；发送停止后等待 `OpenCaptureComplete (0xC10F)` 事件，超时为 8 秒。
- **进度**：事件轮询获取 `OpenCaptureComplete` 与帧进度，同时定时读取 `GetOpenCaptureInfo` 更新剩余张数 / 剩余时间，计算已拍比例与预计结束时刻。
- **电子快门**：启动前读取 `SilentMode`，必要时置 1 并整段保持；完成 / 停止 / 超时 / 出错后恢复。读取失败仅记日志、不阻断启动；恢复失败仅记日志。
- **断连行为**：`abortForDisconnect` 不发送恢复命令，保留「相机可能仍在间隔拍摄 / 静音模式可能仍开启」提示，由用户在相机端确认。

### 4.5 自动包围

- **类型与属性**：支持曝光（AE only）/ 白平衡 / 动态 D-Lighting。使用原生属性：
  - 包围开关 `0xD0C0`、类型 `0xD078`。
  - AE 步长 / 张数图案 `0xD0C1 / 0xD0C2`；WB 步长 / 图案 `0xD0C4 / 0xD0C5`；ADL 图案 / 强度 `0xD0C6 / 0xD0C7`。
  - 变化因子 `0xD079`、包围顺序 `0xD07A`、曝光步长 `0xD056`、HDR `0xD130`、UserMode `0xD0FC`。
- **快照 / 写入 / 恢复**：开始时读取原属性快照，做规则归一化并写入包围属性；逐张 `InitiateCaptureRecInMedia` + `DeviceReady` 轮询（忙码重试与 10 秒超时）。完成、停止、取消或异常后按快照恢复原设置；恢复失败保留错误并可重试恢复。
- **规则**：7 / 9 张与 ≥2.0 EV 步长互斥；ADL 强度仅 2 张时可选；M 档变化量仅 M 档（含 U 模式映射为 M）生效；HDR 开启时阻断；白平衡包围需非 RAW 格式，ADL 包围需 SDR 色调。估算时长按 `count * 2` 秒（最少 2 秒）。
- **电子快门**：默认关闭；开始时读取 `SilentMode`，非 1 时临时置 1，结束后恢复。原值已为 1 不重复写入；读 / 写 / 恢复失败仅记日志，与包围原设置恢复及终态隔离，不影响包围恢复状态。模式阻断或未连接时开关不可用。

### 4.6 相册

- **列表与缩略图**：`GetObjectHandles` 一次获取全量并按格式批量筛选 JPEG / NEF 角标；缩略图按「内存 → 磁盘缓存（`cacheDir/camera-thumbs/<相机>`，句柄键）→ `GetThumb`」回源。刷新时用句柄集校验缓存，句柄消失即整册失效，避免删除后句柄重排串图。
- **大图查看**：缩略图 → `GetLargeThumb`（约 640×424 过渡）→ `GetFhdPicture (0x920F)`（最大 1920×1080，磁盘缓存 `camera-fhd-v1`）→ 放大 ≥1.5 倍后按需加载全尺寸预览。NEF 使用 `GetPartialObjectEx` 解析 TIFF IFD 仅读取内嵌 JPEG 范围，失败回退流式临时文件，结果缓存到 `camera-full-v2`。
- **下载**：优先 `GetPartialObjectHighSpeed (0x9400)`：先 `ChangeApplicationMode (0x9435)` 开启，4MB 分块顺序写盘，完成 / 取消发送 Terminate 并关闭 application mode；不支持或失败回退 `GetObject` 流式下载。全程不将大文件放入内存，支持进度与取消；按真实格式命名保存到系统 Download（`MediaStore.Downloads`），并可一键打开下载位置。
- **删除与多选**：`DeleteObject (0x100B)` 删除相机存储卡对象，需二次确认并保持连接；支持筛选、全选、长按多选、单指滑动刷选 / 擦除、双指滚动、边缘自动滚动。
- **临时文件清理**：取消、失败或下载中断时删除不完整临时文件；缩略图与预览缓存按目录 / 句柄校验清理。

### 4.7 照片水印

- **版式**：经典版式（底栏四角排版：品牌 + 型号、镜头、焦距 / 光圈 / 快门 / ISO、拍摄时间，右侧品牌 Logo）与艺术版式（模糊背景铺满 + 圆角阴影主图 + 底部参数文字）；显示项可逐项开关。
- **实现**：原生 Kotlin + Android Canvas 独立重写，布局几何、取整规则与处理顺序对齐 `photix-mark-web`，未引入其源代码、模板文件或运行时依赖（不使用 WebView）；品牌 Logo 取自该仓库 `public/logos/`。
- **输入与 EXIF**：支持 JPG / NEF；NEF 提取内嵌 JPEG 预览渲染。选图通过系统文件选择器（SAF）读取原文件以保留 EXIF；解析型号、镜头、焦距、光圈、快门、ISO 与拍摄时间等字段，型号自带品牌时自动去重，镜头缺失回退 `Unknown Lens`。
- **存储**：成品保存至应用专属外部目录 `Android/data/com.niconn.app/files/Watermark`，无需存储权限；页内可打开保存文件夹，卸载应用会清除成品。

### 4.8 设置与更新

- **设置持久化**：`SharedPreferences` 保存主题（跟随系统 / 浅色 / 深色）、应用内语言、取景帧率、默认横屏、屏幕常亮、相册缩略图列数、后台保活等；语言通过 `AppCompatDelegate.setApplicationLocales` 即时生效。
- **后台保活**：
  - 连接相机且开启保活时，`ConnectionKeepAliveService` 以前台服务（`specialUse`）运行，显示常驻通知。
  - 持有 `PARTIAL_WAKE_LOCK` 与 `WifiLock (WIFI_MODE_FULL_HIGH_PERF)`，减少锁屏 / 后台时 Wi-Fi 休眠断连。
  - `PtpIpSession` 在事件通道每 10 秒发送 PTP/IP type13 Ping，相机回 type14 Pong；事件通道后台消费相机事件。
- **诊断日志**：`AppLog` 维护最多 2000 条的环形缓冲并输出 logcat（tag `NiConn`）；设置抽屉支持导出文本与清空日志，便于排查协议问题。
- **检查更新**：`UpdateChecker` 请求 `https://github.com/Debugzzz/NiConn/releases/latest`，跟随重定向读取标签页作为版本号；失败时回退读取 `/tags.atom` 首条 `<entry>` 的 `/releases/tag/<tag>` 链接或 `<id>`（不优先使用 `<title>`，因为附注标签的标题可能是标签说明）；不调用 GitHub API，避免未认证限流。

## 5. 兼容性、已知限制与注意事项

- **实测范围**：尼康 Z50II（固件 V1.04）+ 小米 15（HyperOS 3）；理论兼容 EXPEED 7 系列但未逐一验证。相机需以 STA 模式加入手机热点，热点 SSID 建议非中文。
- **电子快门**：基于 `SilentMode (0x0001D011)`（静音拍摄），不改变曝光参数；部分拍摄模式 / 闪光同步等可能被相机拒绝，App 仅记录日志并按普通拍摄继续。正常结束会恢复原值，但若 App 被系统强杀、进程异常或连接中断，恢复命令可能未发出，建议在相机端检查静音模式是否仍开启。
- **相机内置间隔拍摄**：App 无法打开相机菜单或修改间隔、张数、曝光平滑、延时视频等参数，只能读取配置并启停；连接相机后部分相机菜单可能被固件禁止操作，建议先在相机菜单配置再连接 App。拍摄中手机断连不影响相机继续执行，但 App 保留可能仍在拍摄的提示。
- **App 控制间隔拍摄**：只逐张触发拍照，不合成视频、不自动下载照片；断开连接会自动停止并提示。
- **自动包围**：原生属性按 Z50II 规范接入，读写、触发与恢复行为仍建议真机确认；UI 时长估算仅为参考；运行页需保持前台与常亮，异常退出且未确认恢复时需检查相机包围 / HDR 设置。
- **参数设置**：当前模式仅只读展示，不支持在 App 内切换 P / A / S / M / AUTO / SCN 或 U1–U3；受模式、GetSet、HLG 等限制会置灰；写入失败会回读真实状态。
- **优化校准**：依赖相机对相关 PTP 命令的支持；Scene 模式、GetSet=0、HLG 色调不可调、设备不支持时置灰；可用项与顺序以实时查询为准；能力位缺失使用保守范围，实际以相机接受为准；RAW 不受影响；灵活颜色 / 云创 `base=0` 无能力位时不可微调；Z50II 云槽位（301–309）可能需先保存为自定义优化校准。
- **相册**：下载与删除需保持相机连接；大文件下载中途断连可能产生不完整临时文件，App 会自动清理；NEF 预览依赖内嵌 JPEG；RAW+JPG 会显示为两张不同格式照片。
- **水印**：依赖原文件 EXIF，经第三方转存或截图可能丢失参数；艺术版式模糊背景为 CPU 渲染，预览与保存可能较慢；成品位于应用专属目录，卸载即清除。
- **后台保活与前台服务**：熄屏守护与后台保活均使用 `specialUse` 类型前台服务并显示常驻通知；如需上架应用商店，需在 Play Console 声明用途。后台存活仍受厂商省电策略影响，建议将 NiConn 设为「无限制」。
- **权限与隐私**：不申请存储 / 位置 / 通讯录权限；相册下载通过 `MediaStore.Downloads`，水印选图走 SAF；导出的日志可能包含相机 IP、实例名、文件名与 EXIF 摘要，分享前请检查。

## 6. 测试与验证

### 6.1 单元测试覆盖

- **协议层**：PTP/IP 帧与 TCP 重组、命令 / 数据集 / 属性组 / DevicePropValue 编解码、事件与 OpenCapture 解析、`PtpIpSession` 与心跳（Mock 相机服务器）。
- **连接与取景**：连接流程与相机信息解析、机型图映射、快门格式、取景几何 / 网格、对焦模式、缩放与相册滑动选择。
- **参数与优化校准**：参数规则与置灰、并发 / 超时回归、优化校准编解码 / 控制器 / 规则（灵活颜色与云创提示）/ 本地化格式。
- **拍摄控制**：间隔拍摄 App 控制与相机内置控制器（调度、暂停重试、启停、断连、电子快门）、自动包围计划 / 控制器 / ViewModel（含 U 模式与电子快门）。
- **其他功能**：相册列表 / 缓存 / 下载 / 性能、NEF 预览定位、EXIF 解析、水印布局 / Logo / 配色 / EXIF / 存储、B 门、水平仪、ND / 景深 / 视角 / 存储估算、更新检查与日志。

### 6.2 Z50II（V1.04）真机验证与边界

- **已实测**：连接与配对、相机信息读取、实时取景与对焦模式胶囊、参数调节、相册缩略图 / 大图 / 下载 / 删除 / NEF 详情 EXIF、照片水印、**相机内置间隔拍摄**（`InitiateOpenCaptureV` / `TerminateOpenCaptureV` / `GetOpenCaptureInfo` / `OpenCaptureComplete`）、短暂提示自动消失与英文取景布局。
- **真机反馈修复**：优化校准名称语言（中文模式误显英文）已按真机反馈修复并补充单测；参数设置「点击调整」无响应问题已修复并补充并发 / 超时回归测试。
- **仍建议真机确认**：优化校准原生属性读写、切换、微调与恢复默认；参数设置 8 项与自动包围原生属性的读写、触发与恢复行为仍以相机当前状态和固件支持为准；电子快门在部分拍摄模式下可能被相机拒绝。
- **模拟验证边界**：后台保活心跳通过模拟会话测试，长时间后台存活受手机省电策略影响；水平仪属性组轮询与 B 门远程控制依赖相机返回，异常时需参考相机端状态；其他 EXPEED 7 机型未逐一验证。
