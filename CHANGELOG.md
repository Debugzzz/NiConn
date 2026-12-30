# NiConn 更新日志

> 项目：NiConn（尼康 Z50II 无线控制 Android 应用）  
> 记录范围：v0.1.0（2026-08-06）— v2.2.1（2026-12-30），共 21 个版本  
> 版本规则：Git 标签 `vX.Y.Z` 对应 Android `versionName`，括号内为 `versionCode`  
> 仓库：<https://github.com/Debugzzz/NiConn>

## 版本总览

| 版本 | versionCode | 发布日期 | 更新主题 | 单元测试 | 发布说明 |
| --- | ---: | --- | --- | ---: | --- |
| [v2.2.1](#v221) | 27 | 2026-12-30 | 修复「尼康云创」优化校准（真机反馈）：优化校准目录合并 `ActivePicCtrlItem` 枚举与 `GetPicCtrlDataList (0x9443)` 返回的云创 / 自定义 / 其它相机项，云创 / 自定义项优先显示相机 `RegistrationName` 实际名称，实时查询成功时持久化并在轮询期间保留已探测项 | 481 | [v2.2.1.md](docs/releases/v2.2.1.md) |
| [v2.2.0](#v220) | 26 | 2026-12-30 | 版本号升级：包含 v2.1.2 及之前的全部功能与修复（参数设置与优化校准、自动包围、参数实时同步、B 门 / 水平仪 / 间隔拍摄等），无新增功能改动 | 473 | [v2.2.0.md](docs/releases/v2.2.0.md) |
| [v2.1.2](#v212) | 25 | 2026-12-30 | 修复优化校准名称语言（真机反馈）：内置 1–11 与创意 101–120 始终按当前 App 语言显示，自定义 201–209 仅注册名与当前语言匹配时采用，否则显示「自定义 N」/「Custom N」 | 473 | [v2.1.2.md](docs/releases/v2.1.2.md) |
| [v2.1.1](#v211) | 24 | 2026-12-30 | 修复优化校准列表与名称（真机反馈）：点开面板即向相机实时查询实际支持的优化校准项与顺序，自定义名称取相机 `RegistrationName` 注册名，选中风格后刷新该风格数据 / 能力 | 471 | [v2.1.1.md](docs/releases/v2.1.1.md) |
| [v2.1.0](#v210) | 23 | 2026-12-30 | 参数设置新增「优化校准（Picture Control）」：内置 / 创意 / 自定义列表读取与同步、按相机能力动态显示效果级别 / 快速锐化 / 锐化 / 对比度 / 亮度 / 饱和度 / 色相与单色系滤镜 / 色调微调、底部面板切换与恢复默认 | 462 | [v2.1.0.md](docs/releases/v2.1.0.md) |
| [v2.0.1](#v201) | 22 | 2026-12-30 | 工具页视觉统一：间隔拍摄卡片新增浅色版本并对齐参数设置 / 自动包围卡片尺寸与设计语言，进入按钮移至右上角；清理卡片外标题与同步状态文字 | 419 | [v2.0.1.md](docs/releases/v2.0.1.md) |
| [v2.0.0](#v200) | 21 | 2026-12-30 | 工具箱大版本：新增参数设置（实时摘要卡、8 项参数面板、当前模式只读展示与置灰联动、滑动选择）与自动包围（曝光 / 白平衡 / ADL、U1–U3 用户模式解析、运行页）；修复「点击调整」无响应，简化同步状态并移除刷新按钮 | 419 | [v2.0.0.md](docs/releases/v2.0.0.md) |
| [v1.2.2](#v122) | 18 | 2026-12-30 | 修复取景三分网格线：按实际显示画面计算、白色分割线 | 345 | [v1.2.2.md](docs/releases/v1.2.2.md) |
| [v1.2.1](#v121) | 17 | 2026-12-29 | 修复 NEF 照片详情 EXIF 读取（头部 TIFF 解析） | 335 | [v1.2.1.md](docs/releases/v1.2.1.md) |
| [v1.2.0](#v120) | 16 | 2026-12-29 | 对焦模式按钮、后台保活、提示自动消失、英文布局修复 | 330 | [v1.2.0.md](docs/releases/v1.2.0.md) |
| [v1.1.1](#v111) | 15 | 2026-12-29 | B 门 / 长曝光计时、水平仪、水平仪加速、取景帧率优化 | 327 | [v1.1.1.md](docs/releases/v1.1.1.md) |
| [v1.0.0](#v100) | 13 | 2026-12-29 | 首个正式版：实用工具、间隔拍摄双模式、滑动多选、电子快门 | 282 | — |
| [v0.2.2](#v022) | 9 | 2026-12-28 | 连接后相机信息、EXPEED 7 官方图、SD 真实张数与已用容量 | 151 | [v0.2.2.md](docs/releases/v0.2.2.md) |
| [v0.2.1](#v021) | 8 | 2026-12-27 | 相册预览 / 下载性能重构、全选批量下载删除、进度与取消 | 124 | — |
| [v0.2.0](#v020) | 7 | 2026-12-27 | Matte Graphite 改版、浅色模式、参数滚轮、相册筛选与 EXIF | 107 | — |
| [v0.1.5](#v015) | 6 | 2026-10-26 | 应用内中英文切换、全量界面本地化 | 103 | — |
| [v0.1.4](#v014) | 5 | 2026-10-25 | 相册体验重构、看图清晰度与性能优化（预发布） | 103 | — |
| [v0.1.3](#v013) | 4 | 2026-10-15 | 设置内「检查更新」 | 91 | — |
| [v0.1.2](#v012) | 3 | 2026-10-15 | 照片水印、设置抽屉、参数与相册改进、安全清理 | 81 | — |
| [v0.1.1](#v011) | 2 | 2026-08-16 | iOS 风格界面改版（纯 UI） | — | — |
| [v0.1.0](#v010) | 1 | 2026-08-06 | 初版：连接、实时取景、拍摄参数、相册 | — | — |

> 说明：v0.2.2（9）→ v1.0.0（13）与 v1.0.0（13）→ v1.1.1（15）的 `versionCode` 存在跳号，仓库内没有对应的中间版本标签或 Release。v1.3.0（19）与 v1.4.0（20）为本地未对外发布的迭代，已合并发布为 v2.0.0（21）。

---

<a id="v221"></a>
## v2.2.1 — 2026-12-30

**versionCode**：27 · **类型**：问题修复（真机反馈） · **单元测试**：481 个全部通过 · **发布说明**：[docs/releases/v2.2.1.md](docs/releases/v2.2.1.md)

> 「尼康云创」优化校准修复（真机反馈）：部分云创优化校准（Nikon Imaging Cloud / Imaging Recipe / Cloud Picture Control）未被探测 / 展示的问题已修复。优化校准目录不再只依赖 `ActivePicCtrlItem (0xD200)` 描述枚举 `values`，而是合并 `GetPicCtrlDataList (0x9443)` 返回的额外项（含云创 / 自定义 / 其它相机编号如 301、302 等任意编号）以及当前项，不添加静态臆测项；实时查询成功时更新并持久化额外项，轮询期间保留已探测到的云创项，再次实时查询可反映新增 / 删除，`0x9443` 失败时保留上次已探测项。命名方面：内置 1–11 与创意 101–120 仍严格按当前 App 语言显示（忽略相机注册名），云创 / 自定义及其它非内置 / 创意项优先显示相机 `RegistrationName` 实际名称（不再被语言过滤隐藏），名称为空时 201–209 显示「自定义 N」/「Custom N」、其它未知编号显示「优化校准 N」/「Picture Control N」。云创项同样可选择并沿用既有微调 / 恢复默认流程，其余功能与 v2.2.0 保持一致。

### 问题修复

- **部分「尼康云创」优化校准未被探测 / 展示**（本轮真机反馈修复）
  - 现象：部分「尼康云创」优化校准（Nikon Imaging Cloud / Imaging Recipe / Cloud Picture Control）在优化校准卡片与面板中未被探测或展示，无法在列表中选择并使用
  - 原因：优化校准目录仅采用 `ActivePicCtrlItem (0xD200)` 属性描述枚举 `values`，丢弃了 `GetPicCtrlDataList (0x9443)` 返回但未出现在枚举中的项目；名称格式化对自定义 / 云创项做了语言过滤，可能隐藏云创项的实际名称
  - 修复：点开面板实时查询与后续轮询合并 `ActivePicCtrlItem` 枚举 `values` + `GetPicCtrlDataList (0x9443)` 返回的额外项（含云创 / 自定义 / 其它相机编号，如 301、302 等任意编号）+ 当前项；实时查询成功时更新并持久化这些额外项，轮询期间保留已探测到的云创项，再次实时查询可反映新增 / 删除，`0x9443` 失败时保留上次已探测项；云创项同样支持在面板中选择（写入 `ActivePicCtrlItem (0xD200)`）并读取当前 / 默认数据与能力（`GetPicCtrlData` / `GetPicCtrlCapability` 等），使用既有完整微调 / 恢复默认流程
  - 验证范围：本轮修复来自真机反馈；目录合并、名称规则、额外项持久化与保留由相关纯逻辑与单元测试覆盖；云创项选择与读写沿用既有优化校准流程，原生属性与命令仍待 Z50II 真机验证；不声明额外的手机机型实测结论

### 优化校准列表与命名规则

- 可用列表：合并 `ActivePicCtrlItem` 描述枚举 `values`、`GetPicCtrlDataList (0x9443)` 返回的额外项与当前项，不添加静态臆测项；实时查询成功时持久化额外项，轮询期间保留已探测到的云创项；`0x9443` 失败时保留上次已探测项
- 内置 1–11 与创意 101–120：始终严格按当前 App 语言显示（中文模式中文名称、English 模式英文名称），忽略相机注册名
- 云创 / 自定义及其它非内置 / 创意项：优先显示相机返回的 `RegistrationName` 实际名称，不再被语言过滤隐藏；名称为空时 201–209 显示「自定义 N」/「Custom N」，其它未知编号显示「优化校准 N」/「Picture Control N」

### 兼容性与注意事项

- 优化校准：Scene 场景模式、相机只读（`GetSet=0`）、HLG 色调不可调或设备不支持相关 PTP 命令时卡片置灰并说明；可用项、顺序与注册名以相机实时返回为准，查询失败保留已有数据并可重新查询；RAW 文件不受优化校准影响（仅 JPEG / HEIF 直出与取景预览）；能力位与数值范围以相机返回与规范 9.9 保守实现为准；原生属性与命令仍待 Z50II 真机验证
- 自动包围：原生包围属性按 Z50II 规范接入，仍建议真机确认读写、触发与恢复行为；白平衡包围需非 RAW 格式，动态 D-Lighting 包围需 SDR 色调；运行页需保持应用在前台
- 参数设置：当前模式仅只读展示，不支持在 App 内切换拍摄模式；受当前模式 / 相机只读 / Bulb / Time 等限制的项置灰并说明；写入失败提示并回读相机真实状态
- 兼容性：Android 8.0+（minSdk 26 / targetSdk 36）

### 测试与构建

- 单元测试：**481 个全部通过**
- 构建：`./gradlew :app:testDebugUnitTest :app:assembleDebug`（发布前以实际构建结果确认）

### 升级与发布

- 支持从 v2.2.0（versionCode 26）直接覆盖安装，同时兼容更早版本（如 v2.1.2 / v2.1.1 / v2.1.0 / v2.0.1 / v2.0.0 等）覆盖升级；覆盖安装保留已保存的相机、曝光记录、应用设置与相册缓存
- 安装包为 debug 签名；若签名不一致导致覆盖失败，请先卸载旧版本再安装（卸载会清除应用本地数据）
- 发布包：`release/NiConn-v2.2.1.apk`（versionName 2.2.1 / versionCode 27，debug 签名，`applicationId com.niconn.app`，大小 21,889,968 bytes，约 20.9 MiB）
- SHA-256：`6eb9f2a4d174ec973d4ed29e7c1f6b43e148f343e38112f5834b32c01d91f96a`
- 安装：`adb install -r NiConn-v2.2.1.apk`
- 完整发布说明：[docs/releases/v2.2.1.md](docs/releases/v2.2.1.md)
- 改动对比：https://github.com/Debugzzz/NiConn/compare/v2.2.0...v2.2.1

---

<a id="v220"></a>
## v2.2.0 — 2026-12-30

**versionCode**：26 · **类型**：版本号升级 · **单元测试**：473 个全部通过 · **发布说明**：[docs/releases/v2.2.0.md](docs/releases/v2.2.0.md)

> 版本号升级发布：版本号升级至 2.2.0；包含 v2.1.2 及之前的全部功能与修复，未引入新的功能改动。v2.1.2 的优化校准中英文名称规则（内置 1–11 与创意 101–120 始终本地化，自定义 201–209 仅注册名与当前语言匹配时采用，否则「自定义 N」/「Custom N」）与 v2.1.1 的优化校准实时查询、相机注册名读取、选中风格刷新数据 / 能力等能力均完整保留。

### 包含功能与修复

- **版本号升级**：versionName 2.2.0 / versionCode 26，包含 v2.1.2 及之前全部功能与修复
- **参数设置与优化校准**：8 项参数约每 0.8 秒自动同步；优化校准完整微调（效果级别、快速锐化、锐化、中等范围锐化、清晰度、对比度、亮度、饱和度、色相、单色系滤镜效果、色调、色调浓度与恢复默认）；点开即实时查询相机支持的优化校准项与顺序，读取 `RegistrationName` 注册名，选中风格刷新当前数据 / 默认数据 / 能力
- **优化校准名称语言规则**：内置 1–11 与创意 101–120 始终按当前 App 语言显示（中文模式中文名称、English 模式英文名称），不再被相机返回的英文 `RegistrationName` 覆盖；自定义 201–209 仅当注册名与当前语言匹配时显示注册名（中文模式要求含中文字符，English 模式要求不含中文字符），否则显示「自定义 N」/「Custom N」；字段标签与取值继续跟随当前 App 语言
- **自动包围**：相机原生曝光（AE only）/ 白平衡 / 动态 D-Lighting 包围，支持 U1–U3 用户模式解析、张数 / 步长 / 顺序调整与完成后恢复原设置
- **参数实时同步与既有功能**：白平衡 / 测光 / 对焦 / 曝光参数约每 0.8 秒与相机同步；B 门 / 长曝光计时、水平仪、间隔拍摄（App 控制 / 相机内置）、实时取景与电子快门、相册、照片水印、实用工具等既有功能保持不变

### 兼容性与注意事项

- 优化校准：Scene 场景模式、相机只读（`GetSet=0`）、HLG 色调不可调或设备不支持相关 PTP 命令时卡片置灰并说明；RAW 文件不受优化校准影响（仅 JPEG / HEIF 直出与取景预览）；能力位与数值范围以相机返回与规范 9.9 保守实现为准；自定义曲线原样保留；原生属性与命令仍待 Z50II 真机验证
- 自动包围：原生包围属性按 Z50II 规范接入，仍建议真机确认读写、触发与恢复行为；白平衡包围需非 RAW 格式，动态 D-Lighting 包围需 SDR 色调；运行页需保持应用在前台
- 参数设置：当前模式仅只读展示，不支持在 App 内切换拍摄模式；受当前模式 / 相机只读 / Bulb / Time 等限制的项置灰并说明；写入失败提示并回读相机真实状态
- 兼容性：Android 8.0+（minSdk 26 / targetSdk 36）

### 测试与构建

- 单元测试：**473 个全部通过**
- 构建：`./gradlew :app:testDebugUnitTest :app:assembleDebug`（发布前以实际构建结果确认）

### 升级与发布

- 支持从 v2.1.2（versionCode 25）直接覆盖安装，同时兼容更早版本（如 v2.1.1 / v2.1.0 / v2.0.1 / v2.0.0 等）覆盖升级；覆盖安装保留已保存的相机、曝光记录、应用设置与相册缓存
- 安装包为 debug 签名；若签名不一致导致覆盖失败，请先卸载旧版本再安装（卸载会清除应用本地数据）
- 发布包：`release/NiConn-v2.2.0.apk`（versionName 2.2.0 / versionCode 26，debug 签名，`applicationId com.niconn.app`，大小 21,889,964 bytes，约 20.9 MiB）
- SHA-256：`ffbe901ac4a4d5d42837ff9ca3735c8a47a64cf445ac522d5f3bb0cced79960e`
- 安装：`adb install -r NiConn-v2.2.0.apk`
- 完整发布说明：[docs/releases/v2.2.0.md](docs/releases/v2.2.0.md)
- 改动对比：https://github.com/Debugzzz/NiConn/compare/v2.1.2...v2.2.0

---

<a id="v212"></a>
## v2.1.2 — 2026-12-30

**versionCode**：25 · **类型**：问题修复 · **单元测试**：473 个全部通过 · **发布说明**：[docs/releases/v2.1.2.md](docs/releases/v2.1.2.md)

> 优化校准名称语言修复（真机反馈）：中文模式下优化校准名称显示英文的问题已修复——内置 1–11 与创意 101–120 优化校准始终按当前 App 语言显示（中文模式中文名称、English 模式英文名称），不再被相机返回的英文 `RegistrationName` 覆盖；自定义 201–209 仅当相机注册名与当前语言匹配时显示注册名，否则显示「自定义 N」/「Custom N」；字段标签与取值继续跟随当前 App 语言。v2.1.1 的实时查询、注册名读取与选中风格刷新数据 / 能力等功能保持不变，其余功能不变。

### 问题修复

- **优化校准名称按当前 App 语言显示**（本轮真机反馈修复）
  - 现象：真机中文模式下，优化校准卡片 / 面板中的内置与创意优化校准名称显示为英文（例如 Standard / Vivid），英文自定义名在中文模式下也未按规则回退；名称未跟随 App 语言
  - 原因：`PictureControlFormat.itemName` 对所有非空相机 `RegistrationName` 优先展示，覆盖了内置 / 创意优化校准的本地化中文名称
  - 修复：内置 1–11 与创意 101–120 始终按当前 App 语言显示本地化名称，忽略相机返回的 `RegistrationName`；自定义 201–209 仅在注册名与当前语言匹配时采用相机注册名，否则回退「自定义 N」/「Custom N」；未知项回退「优化校准 N」/「Picture Control N」；`fieldLabel` / `valueLabel` 的字段标签与取值（效果级别、快速锐化、锐化、中等范围锐化、清晰度、对比度、亮度、饱和度、色相、滤镜效果、色调、色调浓度、自动 / 开启 / 关闭 / 枚举值等）核对后继续跟随当前 App 语言
  - 验证范围：本轮修复来自真机反馈，界面按当前 App 语言展示名称与字段；相关纯逻辑与单元测试覆盖名称本地化与注册名语言匹配；原生属性与命令仍待 Z50II 真机验证；不声明额外的手机机型实测结论
- **自定义优化校准注册名语言匹配规则**
  - 内置 1–11（标准、自然、鲜艳、单色、人像、风景、平面、自动、平面单色、深色调单色、丰盈人像）与创意 101–120（梦幻、清晨、流行、星期日、忧郁、戏剧、寂静、漂白、怀旧、纯净、牛仔、玩具、棕褐、蓝调、红调、粉调、炭笔、石墨、黑白、碳素）始终本地化，不采用相机注册名
  - 中文模式：自定义 201–209 的注册名去除首尾空白后非空且含中文字符时显示注册名，否则「自定义 N」
  - English 模式：注册名去除首尾空白后非空且不含中文字符时显示注册名，否则「Custom N」
  - 中英混排含中文字符：中文模式显示注册名，English 模式回退「Custom N」；注册名为空 / 缺失时回退本地化名称

### 兼容性与注意事项

- 既有 v2.1.1 优化校准实时查询（点开即向相机查询目录 / 列表 / 能力、`querying` 独立状态、失败保留数据与重新查询）、相机注册名读取与选中风格刷新数据 / 能力保持不变；仅修正名称语言呈现
- 参数设置既有 8 项参数、自动包围、白平衡、间隔拍摄、取景、相册、水印等其余功能保持不变
- Scene 场景模式、相机只读（`GetSet=0`）、HLG 色调不可调、设备不支持相关 PTP 命令时优化校准卡片置灰并说明；RAW 文件不受优化校准影响（仅 JPEG / HEIF 直出与取景预览）；能力位与数值范围以相机返回与规范 9.9 保守实现为准；自定义曲线原样保留
- 原生属性仍需 Z50II 真机验证；字段标签与取值继续跟随当前 App 语言

### 测试与构建

- 单元测试：**473 个全部通过**（含新增名称本地化与自定义注册名语言匹配测试）
- 构建：`./gradlew :app:testDebugUnitTest :app:assembleDebug`（发布前以实际构建结果确认）
- 兼容性：Android 8.0+（minSdk 26 / targetSdk 36）

### 升级与发布

- 支持从 v2.1.1（versionCode 24）直接覆盖安装，同时兼容更早版本（如 v2.1.0 / v2.0.1 / v2.0.0 等）覆盖升级；覆盖安装保留已保存的相机、曝光记录、应用设置与相册缓存
- 安装包为 debug 签名；若签名不一致导致覆盖失败，请先卸载旧版本再安装（卸载会清除应用本地数据）
- 发布包：`release/NiConn-v2.1.2.apk`（versionName 2.1.2 / versionCode 25，debug 签名，`applicationId com.niconn.app`，大小 21,889,968 bytes，约 20.9 MiB）
- SHA-256：`e81d554f8c438e7992c7d38b5ecb38629cf2dd9d928f0fcc9ca8fdc440217ef5`
- 安装：`adb install -r NiConn-v2.1.2.apk`
- 完整发布说明：[docs/releases/v2.1.2.md](docs/releases/v2.1.2.md)
- 改动对比：https://github.com/Debugzzz/NiConn/compare/v2.1.1...v2.1.2

---

<a id="v211"></a>
## v2.1.1 — 2026-12-30

**versionCode**：24 · **类型**：问题修复 / 体验改进 · **单元测试**：471 个全部通过 · **发布说明**：[docs/releases/v2.1.1.md](docs/releases/v2.1.1.md)

> 优化校准修复与体验改进（真机反馈）：点开优化校准卡片 / 面板时立即向相机实时查询实际支持的优化校准项与顺序，可用风格列表优先取相机返回数据（不添加静态臆测项）；自定义优化校准显示相机数据集 `RegistrationName` 的真实注册名；选中风格后重新读取该风格的当前数据、默认数据与能力，微调字段 / 范围 / 默认值立即刷新；查询使用独立状态，不占用写入 `busy`、不阻塞普通参数刷新，失败保留已有数据并支持「重新查询」。参数设置 8 项参数、自动包围、白平衡与取景等既有功能保持不变。

### 问题修复与改进

- **优化校准点开即实时查询相机**（本轮真机反馈修复）
  - 现象：优化校准面板的可用风格与当前名称可能与相机内实际状态不一致，自定义优化校准显示固定的“自定义 N”而非相机内设定名称；切换风格后微调字段 / 范围可能仍对应旧数据或本地缓存
  - 原因：v2.1.0 仅在首次连接时读取并缓存可用列表与能力信息，打开面板 / 切换风格时未重新向相机查询；名称主要依赖本地编号映射，未读取相机数据集的 `RegistrationName`
  - 修复：新增 `refreshPictureControlCatalog()`，用户点开优化校准卡片 / 面板时立即向相机查询（设置查询中 `querying` 状态），重新读取 `ActivePicCtrlItem (0xD200)` 属性描述枚举（相机实际支持的优化校准项与顺序）、`GetPicCtrlDataList (0x9443)`、`GetPicCtrlCapabilityList (0x9444)`，并按需读取当前项 `GetPicCtrlData (0x90CC)` / `GetPicCtrlCapability (0x90CF)`（失败时回退到列表 / 旧数据）
  - 可用风格列表以相机返回为准：优先使用 `ActivePicCtrlItem` 描述枚举 `values`（相机实际支持的优化校准项与顺序），否则使用 `GetPicCtrlDataList` 返回项；两者都失败 / 为空时只显示当前优化校准项；不添加静态臆测的优化校准项，当前项始终包含在列表中
  - 名称以相机数据为准：从相机数据集 `RegistrationName` 读取自定义优化校准的真实注册名（自定义 1–9 显示相机内设定名称，而不是固定“自定义 N”）；内置 / 创意项沿用本地化名称
  - 选中某个风格后重新实时查询该风格的当前数据、默认数据与能力信息，使微调字段、范围与默认值立即对应新风格
  - 查询过程使用独立查询状态（不占用写入 `busy`，不阻塞普通参数刷新；查询失败保留已有数据并允许重试；沿用参数设置 ViewModel 的互斥锁与超时机制）
- **优化校准面板交互**
  - 打开 / 查询期间风格区显示「正在查询相机…」轻量状态并禁用风格切换，查询完成后自动展示相机返回列表；查询时暂无数据面板显示加载占位而非空白；提供「重新查询」入口
  - 既有优化校准完整微调项、恢复默认、滑块与开关交互保持不变；参数设置 8 项参数、自动包围、白平衡、取景等既有功能保持不变
- **验证范围**：本轮修复来自真机反馈，界面按相机实际返回的优化校准项与注册名展示；相关纯逻辑与单元测试覆盖查询 / 名称 / 列表处理（数量见占位）；原生属性与命令仍待 Z50II 真机验证；不声明额外的手机机型实测结论

### 协议与底层

- 优化校准查询继续使用 `ActivePicCtrlItem (0xD200)`、`GetPicCtrlDataList (0x9443)`、`GetPicCtrlData (0x90CC)`、`SetPicCtrlData (0x90CD)`、`GetPicCtrlCapability (0x90CF)`、`GetPicCtrlCapabilityList (0x9444)`，并新增 `refreshPictureControlCatalog()` 路径重新读取属性描述枚举 / 列表 / 能力
- 从相机数据集解析并缓存 `RegistrationName` 作为自定义优化校准显示名；实时查询结果更新优化校准目录、名称与能力缓存，后续轮询继续使用更新后的缓存并与当前优化校准实时数据同步，同时继续读取 `ActivePicCtrlItem` 描述枚举保持目录更新
- 查询使用独立 `querying` 状态与 `mutex` 串行化，沿用 3 秒命令超时等超时机制，不改变既有参数写入与轮询语义；切换会话 / 断连时按原逻辑清空优化校准缓存

### 兼容性与注意事项

- Scene 场景模式下相机拒绝 `ActivePicCtrlItem`，界面置灰并说明；相机 `GetSet=0` 时置灰；HLG 色调不可调时置灰
- RAW 文件不受优化校准影响（仅 JPEG / HEIF 直出与取景预览）；设备不支持相关 PTP 命令时显示「相机不支持」；能力位与范围以相机返回为准
- 可用优化校准项、顺序与自定义注册名以相机实时返回数据为准；查询失败保留已有数据并可重试
- 原生属性仍需 Z50II 真机验证；参数设置既有功能维持既有行为

### 测试与构建

- 单元测试：**471 个全部通过**
- 构建：`./gradlew :app:testDebugUnitTest :app:assembleDebug`（发布前以实际构建结果确认）
- 兼容性：Android 8.0+（minSdk 26 / targetSdk 36）

### 升级与发布

- 支持从 v2.1.0（versionCode 23）直接覆盖安装，同时兼容更早版本（如 v2.0.1 / v2.0.0 等）覆盖升级；覆盖安装保留已保存的相机、曝光记录、应用设置与相册缓存
- 安装包为 debug 签名；若签名不一致导致覆盖失败，请先卸载旧版本再安装（卸载会清除应用本地数据）
- 发布包：`release/NiConn-v2.1.1.apk`（versionName 2.1.1 / versionCode 24，debug 签名，`applicationId com.niconn.app`，21,889,968 bytes，约 20.9 MiB）
- SHA-256：`b6626b2b9bbc35fc491deeab922f158440fb326256a6484c39c75d9917cc30f8`
- 安装：`adb install -r NiConn-v2.1.1.apk`
- 完整发布说明：[docs/releases/v2.1.1.md](docs/releases/v2.1.1.md)
- 改动对比：https://github.com/Debugzzz/NiConn/compare/v2.1.0...v2.1.1

---

<a id="v210"></a>
## v2.1.0 — 2026-12-30

**versionCode**：23 · **类型**：功能更新 · **单元测试**：462 个全部通过 · **发布说明**：[docs/releases/v2.1.0.md](docs/releases/v2.1.0.md)

> 参数设置新增「优化校准（Picture Control）」完整微调：在「色彩与测光」之后新增优化校准卡片与底部面板，支持读取 / 同步当前优化校准、浏览内置 1–11 / 创意 101–120 / 自定义 201–209 列表，并按相机能力动态调整效果级别、快速锐化、锐化 / 中等范围锐化 / 清晰度、对比度 / 亮度 / 饱和度 / 色相与单色系滤镜 / 色调 / 色调浓度；白平衡、测光、曝光、对焦等既有功能保持不变。

### 新增功能

- **优化校准入口（工具 → 参数设置）**
  - 参数设置页「色彩与测光」之后新增「优化校准」分组与整宽卡片，显示当前优化校准名称（标准、自然、鲜艳、自动、单色、人像、风景、平面、平面单色、深色调单色、丰盈人像等内置风格，以及 20 种创意优化校准与自定义 1–9）与「效果级别 · 点击调整」
  - 相机不可调或未连接时卡片置灰并显示原因：相机未连接、场景模式不可调、相机只读、相机不支持、HLG 色调不可调；读取中显示「正在读取…」
- **读取与同步**
  - 后台轮询 `ActivePicCtrlItem (0xD200)` 与当前优化校准实时数据集；首次连接通过 `GetPicCtrlDataList (0x9443)` 读取可用列表与默认 / 当前数据、`GetPicCtrlCapabilityList (0x9444)` 读取能力信息，按需回退 `GetPicCtrlData (0x90CC)` / `GetPicCtrlCapability (0x90CF)`
  - 列表按 1..11 内置、101..120 创意优化校准（Dream / Morning / Pop / Sunday / Somber / Drama / Silence / Bleach / Melancholic / Pure / Denim / Toy / Sepia / Blue / Red / Pink / Charcoal / Graphite / Binary / Carbon 等）、201..209 自定义 1–9 展示
  - 切换当前优化校准通过写入 `ActivePicCtrlItem (0xD200)` 完成；字段微调与恢复默认通过 `SetPicCtrlData (0x90CD)` 写入
- **完整微调项（按相机能力动态显示 / 隐藏）**
  - 效果级别 ApplyLevel（0–100，步进 10，支持自动时显示自动）
  - 快速锐化开关 QuickSharpFlag（开启时相机忽略锐化 / 中等范围锐化 / 清晰度，界面置灰说明）与快速锐化等级 QuickSharp（-2..+2，支持自动时为自动）
  - 锐化 Sharpening、中等范围锐化 MiddleRangeSharpening、清晰度 Clarity、对比度 Contrast、亮度 Brightness、饱和度 Saturation、色相 Hue（原始值 1/4 档显示为 `+1.0` / `+0.25` 等，支持自动的字段可一键切换自动 `-128`）
  - 单色系：滤镜效果 FilterEffects（关闭 / 黄 / 橙 / 红 / 绿）、色调 Toning（黑白 / 棕褐 / 蓝晒 / 红 / 黄 / 绿 / 蓝绿 / 蓝 / 蓝紫 / 红紫）、色调浓度 ToningDensity（黑白色调下置灰忽略）
  - 每个字段按 `PictureControlCapability` 的 selectable / auto 位过滤；能力缺失时提供静态回退范围
- **底部优化校准面板与交互**
  - 点击卡片打开底部面板（约占屏幕 92% 高）：顶部当前名称、「恢复默认」与关闭；横向风格选择 chips 切换当前优化校准；字段滑块实时本地拖动、松手写入；自动 chip、开关、枚举 chips 即时写入；写入失败回读相机真实值并 Toast 提示（约 3 秒自动消失）；底部「完成」关闭面板
  - 「恢复默认」将当前优化校准默认数据集写回相机；写入沿用参数设置 ViewModel 的排队、互斥、3 秒命令 / 6 秒写入超时与 `busy` 复位机制
- **界面与本地化**：支持中文 / English 双语文案，适配浅色 / 深色主题

### 协议与底层

- 新增 `ActivePicCtrlItem (0xD200)` Get / Set，以及 `GetPicCtrlDataList (0x9443)`、`GetPicCtrlData (0x90CC)`、`SetPicCtrlData (0x90CD)`、`GetPicCtrlCapability (0x90CF)`、`GetPicCtrlCapabilityList (0x9444)`
- PictureControl DataSet 支持 36 字节标准结构与带自定义曲线的 614 字节结构；`CustomCurveFlag` 与 578 字节曲线数据原样保留，不修改相机内曲线
- 新增 / 扩展代码模块：`PictureControlModels.kt`（数据契约，`PictureControlData` 等）、`PictureControlCodec.kt`（编解码与列表 / 能力解析）、`PictureControlController.kt`、`PictureControlRules.kt`（锁定 / 字段规格 / 能力过滤 / 联动忽略）、`PictureControlFormat.kt`（中英文名称 / 字段 / 取值）、`CameraParamsViewModel.kt`（轮询与写入扩展）、`CameraParamsScreen.kt` + `PictureControlSheet.kt`（UI）、`strings_tools_params.xml` 中英文资源与相关单元测试

### 兼容性与注意事项

- Scene 场景模式下相机拒绝 `ActivePicCtrlItem`，界面置灰并说明；相机 `GetSet=0` 时置灰；HLG 色调不可调时置灰
- RAW 文件不受优化校准影响（仅 JPEG / HEIF 直出与取景预览）
- 设备不支持相关 PTP 命令时显示「相机不支持」；能力位与范围以相机返回为准
- 原生属性仍需 Z50II 真机验证；白平衡等功能维持 v2.0.x 行为

### 测试与构建

- 单元测试：**462 个全部通过**（历史 v2.0.1 为 419 个；本次新增优化校准编解码、列表 / 能力解析、格式与规则过滤等测试）
- 构建：`./gradlew :app:testDebugUnitTest :app:assembleDebug` 通过
- 兼容性：Android 8.0+（minSdk 26 / targetSdk 36）

### 升级与发布

- 支持从 v2.0.1（versionCode 22）覆盖安装，同时兼容 v2.0.0（versionCode 21）覆盖升级；覆盖安装保留已保存的相机、曝光记录、应用设置与相册缓存
- 安装包为 debug 签名；若签名不一致导致覆盖失败，请先卸载旧版本再安装（卸载会清除应用本地数据）
- 发布包：`release/NiConn-v2.1.0.apk`（versionName 2.1.0 / versionCode 23，debug 签名，`applicationId com.niconn.app`，22,340,411 bytes，约 21.3 MiB）
- SHA-256：`094ecca957af2c970ed6b451eca0d8cdd0621b35d5661a485e8aa32430cd6f3b`
- 安装：`adb install -r NiConn-v2.1.0.apk`
- 完整发布说明：[docs/releases/v2.1.0.md](docs/releases/v2.1.0.md)
- 改动对比：https://github.com/Debugzzz/NiConn/compare/v2.0.1...v2.1.0

---

<a id="v201"></a>
## v2.0.1 — 2026-12-30

**versionCode**：22 · **类型**：界面优化与问题修复 · **单元测试**：419 个全部通过 · **发布说明**：[docs/releases/v2.0.1.md](docs/releases/v2.0.1.md)

> 工具页视觉统一与细节清理：间隔拍摄卡片新增浅色模式版本，并与参数设置 / 自动包围摘要卡统一设计语言与卡片尺寸；进入按钮移至右上角；移除卡片外的分组标题与同步状态文字。

### 界面改进

- **间隔拍摄卡片浅色版本**：`IntervalShootingHeroArt` 新增 `light` 参数，浅色模式下使用暖白渐变 + 琥珀光晕 + 浅色时间线点阵背景；深色模式保留原深蓝主视觉背景，设置页与运行页头图不受影响
- **统一工具页卡片设计语言**：间隔拍摄卡片改用 44dp 琥珀圆角图标块、小标题 / 标题 / 副标题、右上角 32dp 圆形进入按钮（`accentSoft` 底 + 细描边 + `accentText` 箭头）、分隔线、36dp 摘要行与底部三枚胶囊（App 控制 / 相机内置 / 双模式）
- **卡片尺寸对齐**：间隔拍摄卡片结构与参数设置 / 自动包围摘要卡一致，卡片高度保持一致
- **清理工具页卡片外文字**：移除「参数设置」「自动包围」分组标题，以及右侧「自动同步」「实时同步 · 刚刚同步」状态文字；同步清理不再使用的中英文字符串资源
- 参数设置子页与自动包围设置页内的同步状态显示保持不变
- 调整工具页卡片间距，使三张摘要卡排列更紧凑一致

### 测试与构建

- 单元测试：**419 个全部通过**（本次为 UI 布局与文案调整，无新增或删除测试）
- 构建：`./gradlew :app:testDebugUnitTest :app:assembleDebug` 通过
- 兼容性：Android 8.0+（minSdk 26 / targetSdk 36）

### 升级与发布

- 支持从 v2.0.0（versionCode 21）覆盖安装；覆盖安装保留已保存的相机、曝光记录、应用设置与相册缓存
- 安装包为 debug 签名；若签名不一致导致覆盖失败，请先卸载旧版本再安装（卸载会清除应用本地数据）
- 发布包：`release/NiConn-v2.0.1.apk`（versionName 2.0.1 / versionCode 22，debug 签名，`applicationId com.niconn.app`，21,749,580 bytes，约 20.7 MiB）
- SHA-256：`ac102721e7d8a0c74a62c8b68a8e26d544e4172f0e8442b3381a05611f97dfbe`
- 安装：`adb install -r NiConn-v2.0.1.apk`
- 完整发布说明：[docs/releases/v2.0.1.md](docs/releases/v2.0.1.md)
- 改动对比：https://github.com/Debugzzz/NiConn/compare/v2.0.0...v2.0.1

---

<a id="v200"></a>
## v2.0.0 — 2026-12-30

**versionCode**：21 · **类型**：大版本功能更新 · **单元测试**：419 个全部通过 · **发布说明**：[docs/releases/v2.0.0.md](docs/releases/v2.0.0.md)

> 工具箱大版本更新：新增「工具 → 参数设置」（实时参数摘要卡、8 项拍摄参数面板、当前模式只读展示与置灰联动、滑动选择）与「工具 → 自动包围」（相机原生曝光 / 白平衡 / 动态 D-Lighting 包围）；自动包围支持 U1 / U2 / U3 用户模式解析并在运行页显示实际相机型号；补齐 GitHub Actions CI 与发布前单测校验。

### 新增与改进

- **参数设置（工具 → 参数设置）**
  - 工具页实时摘要卡：当前模式、光圈、快门、ISO、曝光补偿、白平衡、对焦、测光，点击进入完整参数面板
  - 当前模式只读展示（P / A / S / M / AUTO / SCN；U1 / U2 / U3 按 `UserMode (0xD0FC)` 解析实际模式），不支持在 App 内手动切换；曝光（光圈 / 快门 / ISO / 曝光补偿）、色彩与测光（白平衡 / 测光）、对焦（对焦模式 / 对焦区域）三组 8 项参数后台约每 0.8 秒轮询同步
  - 同步状态简化：移除「刚刚同步 / X.Xs 前」秒数计时与倒计时刷新逻辑，当前模式卡与工具页摘要卡统一只显示绿点 +「自动同步」状态框
  - 移除参数设置页右上角刷新圆钮及其旋转动画 / 无限动画逻辑，顶栏只保留返回、面包屑与标题
  - P 锁光圈 / 快门、A 锁快门、S 锁光圈；AUTO / SCN 锁定光圈 / 快门 / ISO / 白平衡 / 测光；MF 对焦区域固定单点；相机只读、未连接、M / S 下 Bulb / Time 等自动置灰并显示原因，置灰项保留实时读数
  - 点击可调参数块（「点击调整」）正常弹出底部选择面板，支持触控左右滑动 / 轻扫与点选，拖动中实时预览，松手吸附提交、点选后直接提交，点击「完成」关闭；支持中文 / English 与浅色 / 深色主题
  - 写入失败提示约 3 秒自动消失，并尽量回读相机真实状态，仍可继续写入
- **自动包围（工具 → 自动包围）**
  - 工具页摘要卡显示当前模式、原包围状态、HDR 与曝光步长；支持相机原生曝光（AE only）/ 白平衡 / 动态 D-Lighting 三类包围
  - 可调张数、步长、拍摄顺序、M 模式变化量、白平衡步长与 ADL 强度；P / A / S / M 之外模式、HDR 开启等阻断并提示，不合法组合置灰说明
  - 开始前快照相机原设置，逐张触发拍摄并在运行页显示进度环、序列胶片条与原设置恢复状态；完成 / 停止 / 取消 / 异常后恢复原设置
  - **自动包围支持 U1 / U2 / U3 用户模式**：工具页摘要卡与设置页读取 `ExposureProgramMode (0x500E)`，U1–U3 时追加读取 `UserMode (0xD0FC)`：0–18 → 场景 SCN、19 → P、20 → S、21 → A、22 → M、23 → AUTO；解析为 P / A / S / M 时允许自动包围，映射为 M 时解禁「M 模式变化量」；AUTO / SCN 或无法读取时阻断并提示
  - 模式卡显示「用户模式 U1 · 光圈优先 A」等实际模式名称与描述，警示条使用如「当前 U1 · AUTO 模式不支持自动包围」的模式标签
  - **自动包围运行页显示实际相机型号**：Hero 副文不再固定 `Z50II`，由工具页传入 `shortCameraName(details?.model)`，未取到型号时回退 `Z50II`；`BracketScreen` / `BracketRunningScreen` 新增可选 `cameraName` 参数
- **GitHub Actions CI 与发布流程**
  - 新增 `.github/workflows/ci.yml`：push / pull_request 触发，JDK 17 运行 `:app:testDebugUnitTest` 与 `:app:assembleDebug`，上传测试报告与 debug APK artifact
  - `.github/workflows/release.yml` 在 `v*` tag 时先执行单元测试与构建校验，优先上传仓库内已构建的 `release/NiConn-<tag>.apk`（缺失时回退使用 CI 构建产物），确保 GitHub Release 资源与文档 SHA-256 一致
- **开源发布整理**
  - 移除 `PtpIpSession.kt` 注释中的示例客户端 UUID，`.gitignore` 补充忽略 `.kotlin/`、`*.aab`、`*.hprof`
  - 补充英文 Parameter Settings 文档章节与 CI 徽章，修复 README 重复标题

### 问题修复

- **修复「点击调整」无响应**（本轮真机反馈）
  - 现象：参数设置中可调项显示「点击调整」，但点击不弹出底部选择面板，页面右上角刷新图标持续旋转
  - 根因：`CameraParamsViewModel` 轮询刷新在写入持有互斥锁期间等待，写入结束释放锁后轮询以旧快照 `prev.busy=true` 提交状态，把 `busy` 重新覆盖为 `true` 并永久传播；`busy=true` 又使 `ParamTile` 的 `clickable(enabled=... && !state.busy)` 全部失效，同时刷新按钮持续旋转；原 `launchWrite` 在 `busy` 时直接丢弃后续写入，相机命令也无超时兜底
  - 修复：状态提交改为原子 `_state.update`，轮询只保留当前 `busy/error` 而非旧快照；写入改用 `pendingWrites` 计数管理 `busy`，在 `finally` 中无条件复位；连续写入经 `mutex` 串行排队不再静默丢弃；单条相机命令 3 秒、刷新 5 秒、写入 6 秒超时，超时提示「设置超时：相机未响应」并恢复可操作；UI 侧打开选择面板与 `busy` 解耦（可调即可弹出面板）
  - 新增 4 个回归测试：轮询与写入并发不残留 `busy`；写入超时复位 `busy` 并允许下一次写入；写入异常 / 取消后复位 `busy`；`busy` 期间连续 `setValue` 排队落盘
- **相机模式改为只读展示**：按真机反馈移除 P / A / S / M / AUTO / SCN 模式切换条与 App 内模式写入；仅只读展示相机当前模式（U1–U3 仍按 `UserMode` 解析），置灰规则继续按当前模式生效，切换模式需在相机端操作
- **同步状态简化**：移除「刚刚同步 / X.Xs 前」秒数计时与倒计时刷新逻辑，当前模式卡与工具页摘要卡统一只显示绿点 +「自动同步」状态框；后台仍约每 0.8 秒轮询同步
- **移除刷新按钮**：删除参数设置页右上角刷新圆钮及其旋转动画 / 无限动画逻辑，顶栏只保留返回、面包屑与标题

### 协议与底层

- 参数设置新增 `ExposureMeteringMode (0x500B, UINT16)`，使用 `GetDevicePropDesc (0x1014)` / `SetDevicePropValue (0x1016)` 读写 8 项参数，并支持 `UserMode (0xD0FC)` 解析 U1–U3
- `PropSpecs` 新增 `USER_MODE (0xD0FC, UINT8)`；自动包围在 `ExposureProgramMode` 为 U1 / U2 / U3 时追加读取 `UserMode (0xD0FC)`
- `PtpDataCodec.parsePropDesc` 扩展支持 UINT8 / INT8 与 Range 形式
- 自动包围新增相机原生包围属性（包围开关 / 类型、AE / WB / ADL 图案与步长、顺序、变化量、EV 步长、HDR）；模式解析集中到 `BracketPlan.resolveEffectiveMode` 等纯函数，供阻断判断、M 档变化量联动与界面文案复用

### 测试与构建

- 单元测试：**419 个全部通过**（较 v1.2.2 新增参数设置、自动包围与 U 模式相关测试，以及参数设置 `busy` 并发 / 超时 / 异常 / 排队回归的 4 个测试）
- 构建：`./gradlew :app:testDebugUnitTest :app:assembleDebug` 通过
- 兼容性：Android 8.0+（minSdk 26 / targetSdk 36）；参数写入依赖相机当前状态与固件支持；参数页与摘要卡当前模式仅只读展示（需在相机端切换）；原生包围属性仍待 Z50II 真机验证；WB 包围需非 RAW 格式、ADL 需 SDR 色调；运行页保持屏幕常亮、需前台
- 验证范围：本轮参数设置修复来自真机反馈并通过并发 / 超时 / 异常路径单测覆盖；不声明额外的手机机型实测结论

### 升级说明

- 支持从 v1.2.2（18）或本地 v1.3.0（19）/ v1.4.0（20）覆盖安装 v2.0.0（21）；覆盖安装保留已保存的相机、曝光记录、应用设置与相册缓存
- 安装包为 debug 签名；若签名不一致导致覆盖失败，请先卸载旧版本再安装（卸载会清除应用本地数据）

### 发布与验证

- 发布包：`release/NiConn-v2.0.0.apk`（versionName 2.0.0 / versionCode 21，debug 签名，`applicationId com.niconn.app`，22,802,892 bytes，约 21.7 MiB）
- SHA-256：`85938f483b2a1984ed22b549c09c62eab4e51ff4e5d06a1fc08616450378b736`
- 安装：`adb install -r NiConn-v2.0.0.apk`
- 完整发布说明：[docs/releases/v2.0.0.md](docs/releases/v2.0.0.md)
- 改动对比：https://github.com/Debugzzz/NiConn/compare/v1.2.2...v2.0.0

---

<a id="v122"></a>
## v1.2.2 — 2026-12-30

**versionCode**：18 · **类型**：问题修复 · **单元测试**：345 个通过 · **发布说明**：[docs/releases/v1.2.2.md](docs/releases/v1.2.2.md)

> 重构实时取景页的三分构图网格线：不再直接套用竖屏容器尺寸，改为按实际显示的相机画面帧（竖屏 Fit / 横屏旋转 90° 后 Crop）计算并裁剪到可见图片区域；网格线统一改为白色半透明分割线。

### 问题修复

- **横屏取景网格线错误**：旧实现 `ViewfinderFrame` 对容器直接按 `w/3、h/3` 画线，`landscape` 对网格无影响
  - 横屏自绘（旋转 90° + `ContentScale.Crop`）下未按旋转后的完整 424×640 画面计算，Crop 裁边后网格相对完整画面三分点偏移（如 1200×1930 容器下竖线偏差约 13 px），且容器高度随底栏隐藏 / 滚轮开合变化时偏差继续变化
  - 系统原生横屏窗口（未锁定方向、自动旋转）下，Fit 图片居中显示，旧容器三等分竖线落到图片左右边缘附近、横线横贯整块宽屏空白
- **竖屏取景网格线错位**：640×424 预览帧 Fit 到 1200×1742 容器后实际只占中间 1200×795，旧横线落在图片高度的 13.5% / 86.5%（应为 33.3% / 66.7%），竖线贯穿上下各约 474 px 的留白区域
- **网格线样式**：颜色由主题灰 `Graphite.muted` @ 22% 改为固定白色半透明 `Color.White.copy(alpha = 0.35f)`；线宽由 1 物理像素改为 `1.dp.toPx()`，高密度屏与深浅主题下均清晰可见
- **空帧兜底**：`displayFrame == null`（尚未出帧）时回退为旧的容器三等分 4 条线，保持界面稳定

### 代码改动

- 新增 `app/src/main/java/com/niconn/app/ViewfinderGeometry.kt`
  - `ViewfinderRect` / `ViewfinderLine` 几何模型
  - `viewfinderImageRect(...)`：按 `ContentScale` 规则计算完整显示矩形（`landscape=true` 为 Crop，`false` 为 Fit；尺寸无效返回 `null`）
  - `viewfinderGridLines(...)`：按完整显示图片帧 1/3、2/3 计算两条竖线 + 两条横线，裁剪到“容器 ∩ 显示图片矩形”的可见区域，超出可见范围的线不返回；容器无效返回空列表，位图无效回退容器三等分
- 修改 `app/src/main/java/com/niconn/app/LiveViewScreen.kt`
  - `ViewfinderFrame(displayFrame, landscape)` 接收当前显示帧（横屏时为顺时针旋转 90° 后的 424×640 位图）
  - Canvas 内改为调用 `viewfinderGridLines(...)` 绘制白色 `1.dp` 网格线，删除 `w/3、2w/3、h/3、2h/3` 硬编码
  - 四角取景框、底部读数、对焦框、状态胶囊、旋转按钮及控件区保持原行为不变
- 新增 `app/src/test/java/com/niconn/app/ViewfinderGeometryTest.kt`：10 个纯 JVM 单测，覆盖竖屏 Fit、横屏 Crop（1200×1930 / 1200×1762）、系统原生横屏 Fit（2670×650）、极端裁剪、无效位图尺寸回退、等比例无留白、零容器与端点边界校验

### 测试与构建

- 单元测试：**345 个全部通过**（50 个测试类，较 v1.2.1 的 335 个新增 10 个）
- 构建：`./gradlew testDebugUnitTest :app:assembleDebug` 通过
- 真机验证（小米 15 / HyperOS 3）：`versionName 1.2.2` / `versionCode 18`；竖屏与横屏自绘下网格线均贴合实际画面三分点、呈白色半透明；横屏旋转后竖线随 Crop 正确内移；恢复竖屏后横线回到图片 1/3、2/3，竖线不再穿过留白
- 发布包：`release/NiConn-v1.2.2.apk`（versionName 1.2.2 / versionCode 18，debug 签名，21,183,233 字节）
- SHA-256：`d183a63cc078efc7b0bb5ee97ed5cbd220deabcee4e9b37b85f0c0d0a7b649f7`

---

<a id="v121"></a>
## v1.2.1 — 2026-12-29

**versionCode**：17 · **类型**：问题修复 · **单元测试**：335 个通过 · **发布说明**：[docs/releases/v1.2.1.md](docs/releases/v1.2.1.md)

> 修复 NEF 照片详情无法显示 ISO / 快门 / 光圈 / 焦距 / 机型 / 镜头 / 拍摄时间的问题。

### 问题修复

- **NEF 照片详情 EXIF**：NEF 的 EXIF 位于 TIFF 头部 IFD0 / ExifIFD，此前只解析相机预览及内嵌 JPEG，导致详情页字段为空
  - 打开大图后从照片头部读取前 256KB（优先 `GetPartialObjectEx`，回退 `GetPartialObject`），不下载整张 RAW
  - `NikonExifReader` 新增完整拍摄参数解析：厂商 / 机型 / ISO / 快门 / 光圈 / 焦距 / 镜头 / 拍摄时间
  - 解析结果按句柄缓存；放大后的高清预览路径与完整下载兜底同样从 NEF 头部读取 EXIF
  - 详情弹窗仅在 EXIF 加载期间显示“加载中”，读取失败显示 `—` 而非一直转圈

### 测试与构建

- 单元测试：**335 个全部通过**（新增 5 个：NEF 完整 EXIF 解析、头部映射、头部范围读取与 `GetPartialObject` 回退）
- 发布包：`release/NiConn-v1.2.1.apk`（versionName 1.2.1 / versionCode 17，debug 签名，21 MB）
- SHA-256：`f2cad094fa412054455205fe1f3b48f264dadf33f17ef3f0268075277d4e2728`

---

<a id="v120"></a>
## v1.2.0 — 2026-12-29

**versionCode**：16 · **类型**：正式发布 · **单元测试**：330 个通过 · **发布说明**：[docs/releases/v1.2.0.md](docs/releases/v1.2.0.md)

> 聚焦取景操控与连接稳定性：对焦模式快捷按钮、后台保活、英文取景布局修复，并统一清理中英文短暂提示。

### 新增功能

- **取景页对焦模式按钮**
  - 位于快门按钮左侧，样式与「使用电子快门」胶囊一致（圆角、描边、图标 + 文案）
  - 数据源为相机 `StillFocusMode (0xD061)`（UINT8，支持 Get / Set）
  - 模式值：`0 = AF-S`、`1 = AF-C`、`5 = AF-A`、`4 = MF`
  - 点击循环切换：`AF-S → AF-C → AF-A → MF → AF-S`；写入成功后即时更新，并随 0.8 秒属性轮询与相机端同步
  - 未连接相机或相机拒绝写入时给出提示；横屏时按钮随界面旋转并参与快门行高度计算
- **后台保活**
  - 设置抽屉新增「连接 → 后台保活」，默认开启；关闭后不启动保活服务，断开连接或关闭开关时自动停止并释放资源
  - 新增 `ConnectionKeepAliveService` 前台服务（`foregroundServiceType="specialUse"`），显示低优先级常驻通知「NiConn 正在后台保持连接」
  - 持有 `PARTIAL_WAKE_LOCK` 保持 CPU 运行，持有 `WifiLock`（`WIFI_MODE_FULL_HIGH_PERF`）避免锁屏 / 后台时 Wi-Fi 休眠断连
  - `PtpIpSession` 增加 PTP/IP 心跳：事件通道后台持续读取并消费相机事件，每 10 秒发送 `type 13` Ping、接收 `type 14` Pong
  - 心跳或事件通道异常时主动判定连接丢失，状态更新为「与相机的连接已断开，请重新连接」；修复旧会话关闭回调误覆盖重连状态的竞态
  - 新增 `NiConnApplication` 在进程级持有 `CameraService`、设置与已保存相机；Activity 因后台回收或配置变化重建后仍保持已连接状态
  - Manifest 新增 `ACCESS_WIFI_STATE` / `CHANGE_WIFI_STATE` 权限
- **短暂提示自动消失**
  - 取景页「未合焦（对焦点缺少对比度，请换个位置）」「请先在连接页连接相机」改为约 3 秒后自动消失
  - 相册页、间隔拍摄设置页、B 门 / 长曝光计时页的「请先连接相机」等提示同步统一为约 3 秒自动清除
  - 3 秒内重复触发会重新计时，旧自动清除任务不会误清新出现的不同提示

### 修复与布局优化

- **英文取景布局修复**：英文版「Electronic shutter」胶囊较中文更长，原先会与中间快门重叠并逼近屏幕边缘
  - 快门行改用 `BoxWithConstraints` 测量可用宽度，左右按钮各限制在自己的半区宽度内
  - 微调对焦 / 电子快门胶囊的内边距、图标尺寸与字号，保留单行省略兜底
  - 横屏 90° 旋转后的动态行高逻辑继续生效，中英文均不越界

### 协议与底层

- 新增属性 `StillFocusMode (0xD061, UINT8)`
- `PtpIpSession` 新增事件通道读取协程、`type 13 / type 14` 心跳（默认 10 秒间隔，可注入测试间隔）与 `onConnectionLost` 回调
- `CameraService` 新增 `handleSessionLost`，仅当仍为当前会话时更新状态，避免重连竞态
- 新增 `NiConnApplication`、`ConnectionKeepAliveService`

### 测试与兼容

- 单元测试：**330 个全部通过**（较 v1.1.1 新增 3 个）
  - `FocusModeTest`：对焦模式循环顺序与标签映射
  - `PtpIpSessionTest`：事件通道 type13 心跳不破坏命令通道
- 构建：`./gradlew :app:assembleDebug` 通过
- 真机验证（小米 15 / HyperOS 3）：中英文「请先在连接页连接相机」提示约 3 秒后自动消失；英文取景页「Electronic shutter」完整显示且不与快门重叠
- 兼容性说明：后台保活已通过模拟会话心跳测试，Z50II 长时间后台保持效果建议将省电策略设为「无限制」并允许自启动；对焦模式依赖相机 `StillFocusMode` 支持；Android 8.0+（minSdk 26 / targetSdk 36）
- 发布包：`release/NiConn-v1.2.0.apk`（versionName 1.2.0 / versionCode 16，debug 签名）

---

<a id="v111"></a>
## v1.1.1 — 2026-12-29

**versionCode**：15 · **类型**：功能更新 · **单元测试**：327 个通过 · **发布说明**：[docs/releases/v1.1.1.md](docs/releases/v1.1.1.md)

> 新增 B 门 / 长曝光计时与水平仪两个相机工具，并带来水平仪响应加速、实时取景帧率优化与横屏按钮越界修复。

### 新增功能

#### 1. B 门 / 长曝光计时

入口：**工具 → 实用功能 → B 门 / 长曝光计时**

- **相机数据读取**：连接后轮询 `ExposureProgramMode (0x500E)`、`ExposureTime (0x500D)`、`RemainingExposureTime (0xD0BE)`；显示当前曝光模式（M / P / A / S / AUTO / SCENE / U1–U3）、当前快门（Bulb / Time / 30s / 1/250s 等）及相机端剩余曝光秒数；未连接、读取失败、属性不支持均有独立提示，不阻塞离线计时
- **同步相机**：相机正在长曝光且返回剩余曝光秒数时可一键同步为目标时长；否则若 `ExposureTime` 为 ≥1 秒的数值快门（非 Bulb / Time），同步为对应秒数；普通高速快门时提示「相机当前快门不是长曝光」
- **倒计时与记录**：预设 5 / 10 / 15 / 30 / 60 / 120 / 300 秒，支持 ±1 秒 / ±5 秒微调，范围 1–3600 秒；单调时钟计时，约 50ms 刷新圆环与剩余 / 已用时间；完成播放提示音（ToneGenerator），运行期间保持屏幕常亮；每次完成或手动结束生成一条曝光记录（时间、实际曝光时长、当次相机模式 / 快门快照、是否远程 B 门），最多保留最近 30 条并本地持久化，支持清空
- **相机 B 门远程控制（可选，默认关闭）**
  1. 保存相机原始 `EXPOSURE_MODE`、`SHUTTER`、`SHUTTER_SPEED`
  2. 写入 `EXPOSURE_MODE=M (1)`、`SHUTTER=0xFFFFFFFF`、`SHUTTER_SPEED=0xFFFFFFFF`
  3. `InitiateCaptureRecInMedia (0x9207)` 触发拍摄
  4. 轮询 `DeviceReady (0x90C8)`，收到 `Bulb_Release_Busy (0xA200)` 确认 B 门开始曝光
  5. 到时或手动结束后发送 `TerminateCapture (0x920C)` 并等待相机空闲
  6. 按「快门 → 快门速度 → 曝光模式」顺序恢复原始设置
  - 任何一步失败都会中止并尽力恢复；停止、退出页面、ViewModel 清理均触发安全收尾；断线时提示「连接已断开，请在相机上结束曝光」

#### 2. 水平仪

入口：**工具 → 实用功能 → 水平仪**

- 读取 `AngleLevel (0xD067)` 横滚 Roll（0–360°）、`AngleLevelPitching (0xD07D)` 俯仰 Pitch、`AngleLevelYawing (0xD07E)` 竖拍 Yaw，采用轮询获取
- 角度按 16.16 有符号定点格式解码（`raw / 65536.0`）；`0xFFFFFFFF` 视为无效显示 `--`；Roll 归一化为 `(-180, 180]`，Pitch / Yaw 按 180° 对折归一化；按规范判定绿色对齐（角度 `+0.5` 后截断，结果为 0 / 90 / 180 倍数即对齐）
- 界面：顶部连接状态胶囊；圆形横滚水平仪随 Roll 旋转地平线，对齐变绿否则琥珀色，支持横拍 / 竖拍方向提示；俯仰与竖拍刻度条（显示范围 ±30° 夹紧，数值显示真实角度）；传感器读数汇总卡；未连接或相机未提供水平数据时展示空状态

### 性能优化

- **水平仪响应加速**
  - 单次数据获取由逐项读取 3 个属性（3 次往返）改为 `RegisterDevicePropGroup (0x943D)` 注册属性组 + `GetDevicePropValueList (0x943F)` 单命令取回 3 项；不支持时自动回退逐项读取
  - 轮询由「3 次读取后固定等待 120ms」改为 16ms 固定周期调度（目标约 60Hz），通信耗时计入周期；属性组仅在当前会话对象变化时注册一次
  - 界面补间动画由 160ms 缩短为 40ms，减少拖影延迟
- **实时取景帧率优化**
  - 帧周期改为按本轮起始时间对齐：`等待时间 = 目标周期 - 取帧耗时`，不再在收帧后固定叠加延迟
  - 流畅档目标周期由 33ms 调整为 16ms（最高约 60fps）；省电约 5fps（200ms）、均衡约 12fps（80ms）
  - JPEG 解码从主线程移至 `Dispatchers.Default`，避免逐帧解码阻塞 Compose 渲染与手势
  - 每 2 秒输出实际帧率日志（`LV` 标签：`measured fps=... interval=...ms`）

### 问题修复

- **横屏取景电子快门按钮越界**：横屏时按钮旋转 90°，视觉高度等于未旋转宽度，原先 66dp 快门行无法容纳导致按钮下半部分超出屏幕底部。现测量按钮实际宽度并动态撑开快门行高度，竖屏保持原布局，中英文文案自适应

### 协议与底层

- `DevicePropValueCodec` 新增 `INT32 (0x0005)` 编解码支持
- 新增属性：`SHUTTER_SPEED (0xD100)`、`REMAINING_EXPOSURE_TIME (0xD0BE)`、`ANGLE_LEVEL (0xD067)`、`ANGLE_PITCH (0xD07D)`、`ANGLE_YAW (0xD07E)`
- 新增操作码：`TerminateCapture (0x920C)`、`RegisterDevicePropGroup (0x943D)`、`GetDevicePropValueList (0x943F)`
- 新增响应码：`Bulb_Release_Busy (0xA200)`、`Silent_Release_Busy (0xA201)`
- 新增 `PtpDataCodec.parsePropValueList`（支持整数类型 `0x0001–0x0008`）；`DevicePropController` 新增 `registerPropGroup` 与 `readPropGroupValues`
- `ToolsScreen` 接入两个新工具，入口从「规划中」改为可用卡片

### 文档、素材与许可（v1.0.0 之后同步更新）

- 完善中英文 README 的合规声明与素材来源说明：Nikon 官网机型图版权归 Nikon Corporation，仅用于对应相机型号识别展示；水印品牌 Logo 取自 photix-mark-web 仓库 `public/logos/`
- `LICENSE` 增加 Anthropic PBC 及其关联方许可排除条款，并在 README 中补充许可摘要说明
- 新增 `docs/USER_MANUAL.md` 图文使用手册（浅色模拟界面图）及 PDF 版 `docs/NiConn_User_Manual_v1.0.0.pdf`
- 新增 NiConn 介绍视频（全模拟界面、横屏 16:9、1080p，README 内嵌播放 + Releases 下载），并多次精简 README 视频区
- 更新 `docs/TOOLS_ROADMAP.md`：B 门 / 长曝光计时与水平仪标记为已实现

### 测试与兼容

- 单元测试：**327 个全部通过**（较 v1.0.0 的 282 个新增 45 个）
  - `LevelAnglesTest` 14 个、`BulbCameraControllerTest` 14 个、`BulbFormatTest` 8 个、`BulbRecordCodecTest` 4 个、`DevicePropValueCodecTest` 2 个、`PropGroupCodecTest` 3 个
- 构建：`./gradlew :app:assembleDebug` 通过
- 兼容性：Android 8.0+（minSdk 26 / targetSdk 36），实测机型尼康 Z50II
- 说明：B 门远程控制按 Z50II MTP 规范实现并通过模拟会话测试，真机行为可能因固件或拍摄模式而异，建议避开 HDR / 包围曝光等冲突状态；水平仪属性组命令不支持时自动回退逐项读取；60fps 为软件侧上限目标，实际帧率受相机响应与无线链路限制
- 发布包：`release/NiConn-v1.1.1.apk`（versionName 1.1.1 / versionCode 15，debug 签名，21.1 MB）

---

<a id="v100"></a>
## v1.0.0 — 2026-12-29

**versionCode**：13 · **类型**：首个正式版 · **单元测试**：282 个通过

> 新增「工具」Tab 与间隔拍摄双模式，补齐实用计算工具、相册滑动多选与电子快门，并重写 README。

### 新增与重构

- **底部导航调整为 5 个 Tab**：连接 / 取景 / 工具 / 相册 / 水印；新增居中「工具」Tab，页面大标题为「实用功能」
- **实用工具（首批 4 个计算工具）**
  - **ND 长曝光**：按 ND 档位（ND2–ND1000 或手动档数）与原始快门换算 `新快门 = 原快门 × 2^ND档数`，按标准快门档展示，超过 30s 提示需要 B 门
  - **景深 / 超焦距**：支持 FX（弥散圆 0.030mm）/ DX（0.020mm），计算超焦距、近界、远界与总景深，校验非法输入
  - **等效焦距 / 视角**：DX ↔ FX 等效焦距（DX 系数 1.5），计算水平 / 垂直 / 对角线视场角（FX 36×24mm、DX 23.5×15.7mm）
  - **存储 / 续航估算**：支持 RAW+JPG / RAW / JPG（默认约 30 / 24 / 9 MB 每张），估算可拍张数与拍摄时长；已连接相机时自动带入 SD 可用空间与电量，未连接可手动输入；电量张数按每 1% 约 3 张粗估并明确标注「估算」
  - 工具统一走 `ToolsScreen` 子路由（隐藏底部导航、不透明推入 / 推出转场、按路由保存滚动位置）；每个工具使用独立中英文字符串资源；新增 50 个纯 JVM 单测（全量由 166 增至 216）
  - B 门 / 长曝光计时、水平仪此时标记为「规划中」（后由 v1.1.1 实现）
- **间隔拍摄（工具 → 实用功能 → 间隔拍摄）双模式**

  **1. App 控制（默认）**
  - 拍摄计划：间隔 1 / 2 / 3 / 5 / 10 / 15 / 30 秒、1 / 2 / 5 / 10 分钟
  - 张数 / 拍摄时长联动：点击任一半展开横向吸附滚轮，修改时长按当前间隔反推张数
  - 成片时长与帧率：支持 24 / 30 / 60 fps，成片时长 = 张数 ÷ fps 并实时更新（仅作成片预估，App 只逐张拍照，不合成视频）
  - 三栏统计：拍摄张数 / 拍摄时长 / 预计结束时刻
  - 拍摄选项：首张自动对焦（失败仅记日志不中断）、熄屏守护（前台服务 + 常驻通知 + `PARTIAL_WAKE_LOCK`，锁屏后继续拍摄）、拍摄提示音、使用电子快门（开始前通过相机静音模式启用，完成 / 停止 / 出错后恢复原设置）
  - 拍摄执行：`InitiateCaptureRecInMedia (0x9207)` 触发单张，轮询 `DeviceReady (0x90C8)` 等待完成，按 start-to-start 节奏调度下一张
  - 运行控制：实时进度、下一张倒计时圆环、已用 / 剩余时间；暂停 / 继续、重试本张、结束二次确认、完成后「再拍一次 / 完成」
  - 连接断开时自动停止计划并回到设置页提示；照片仅保存在相机存储卡，不自动下载

  **2. 相机内置**
  - 读取相机当前配置：调用 `GetOpenCaptureInfo (0x9447, [1])`，显示菜单中配置的总张数、总时长与估算间隔（Z50II 实测 300 张 / 04:59:03 / 约每 1 分钟 1 张）；支持手动重新读取
  - 直接启停：`InitiateOpenCaptureV (0x9445, [1])` 启动，`TerminateOpenCaptureV (0x9446)` 停止，并监听 `OpenCaptureComplete (0xC10F)` 事件
  - 实时进度：读取相机返回的剩余张数与剩余秒数，显示已拍 / 总张数、百分比、已用 / 预计剩余与预计结束时刻
  - 断连保护：相机独立拍摄，手机断连不影响拍摄；App 断连时保留提示「相机可能仍在间隔拍摄」，不误报已停止
  - 协议限制：App 无法打开相机菜单或修改间隔 / 张数 / 曝光平滑 / 延时视频等菜单参数，需先在相机菜单配置；连接相机后相机菜单可能不可操作
  - 前台监控服务 + `PARTIAL_WAKE_LOCK` + 常驻通知，锁屏 / 切后台仍可接收进度与完成事件
  - Z50II（固件 V1.04）真机实测：`InitiateOpenCaptureV` / `TerminateOpenCaptureV` / `GetOpenCaptureInfo` / `OpenCaptureComplete` 可用；拍摄中 `SpecialShootingMode (0x0001D002)` 为 1、空闲为 0
- **实时取景：电子快门开关**
  - 快门按钮旁新增「使用电子快门」开关
  - 开启后每次单张拍摄先读取 `SilentMode (0x0001D011)` 原值，临时写为 `1`（静音模式，即电子快门），拍摄完成 / 失败 / 取消后恢复原设置
  - 原值本就开启时不重复写入；相机拒绝或通信异常仅记录日志，不阻断正常拍摄；部分拍摄模式下相机可能拒绝切换
- **相册：多选与滑动选择**
  - 长按照片进入选择模式并触发震动反馈
  - 选择模式下单指滑动批量刷选 / 擦除：起点照片未选中时滑过的照片全部选中，起点已选中时滑过的照片全部取消选中
  - 双指滑动让整个相册界面正常滚动；点按单张切换选中；顶部「全选 / 取消全选」按当前筛选选择全部；拖到上下边缘自动滚动方便跨屏连续选 / 取消
  - 批量下载 / 删除沿用已有的进度、取消与 HighSpeed 流式落盘能力

### 文档与工程

- 中英文 README 重写：补充新功能、界面结构、使用步骤、已知限制、致谢、贡献者与目录结构
- 新增 `docs/TOOLS_ROADMAP.md`：记录已实现的间隔拍摄与 4 个计算工具，以及后续工具规划
- 发布工作流调整：标签推送自动构建并发布 `NiConn-v<tag>.apk`

### 测试与发布

- 单元测试：**282 个全部通过**，覆盖工具计算（ND / 景深 / 视角 / 存储续航）、间隔拍摄计划 / 格式化 / 双模式协议控制器、相册滑动选择等
- 版本：versionName 1.0.0 / versionCode 13（debug 签名），发布包 `release/NiConn-v1.0.0.apk`（约 20.9 MB）
- GitHub Release 额外提供 `NiConn_intro_sim_16x9_1080p.mp4` 与封面图

---

<a id="v022"></a>
## v0.2.2 — 2026-12-28

**versionCode**：9 · **类型**：功能更新 · **单元测试**：151 个通过 · **发布说明**：[docs/releases/v0.2.2.md](docs/releases/v0.2.2.md)

> 连接后相机信息主视觉 + EXPEED 7 全系列官方正面图 + SD 卡真实照片张数与已用容量。

### 新增功能

- **连接后相机信息（全新）**
  - 连接成功后后台自动从相机实时读取，不使用写死的演示数据：相机型号、固件版本、镜头型号、快门次数、电量、SD 卡当前照片张数与已用 / 总容量
  - 界面采用极简主视觉布局：居中真实相机正面图 → 大号型号 → 固件 → Wi-Fi 与连接状态 → 快门次数与电量 → SD 当前照片张数与容量 → 底部镜头型号
  - 读取中逐项显示「读取中…」；读取失败、未插卡或读取中逐项降级，不影响已建立的连接；断开 / 重连自动取消旧的读取任务
- **数据来源**
  - **相机型号**：`GetDeviceInfo`，将固件型号代码转为展示名（如 `Z50_2` → `Nikon Z50II`、`Z6_3` → `Nikon Z6III`、`Z_9` → `Nikon Z9`、`Z5_2C` → `Nikon Z5IIC`）
  - **固件版本**：`GetDeviceInfo` 的 `DeviceVersion`，显示为 `Ver. x.xx`
  - **镜头型号**：读取 `LensID 0xD0E0` / `LensSort 0xD0E1` 并映射为尼康 Z 卡口镜头名称；无法识别时回退最新照片 EXIF 的 `LensModel`
  - **快门次数**：读取最新 JPEG/NEF 前 256KB（`GetPartialObjectEx`，回退 `GetPartialObject`），解析 Nikon MakerNote 标签 `0x00A7`（`ShutterCount`），缺失回退 `0x0037`（机械快门计数）；不下载整张照片，卡内无照片时显示 `—`
  - **电量**：`0x5001`（UINT8），显示百分比与电池图标填充
  - **SD 卡**：`GetStorageInfo 0x1005` 读取总容量与剩余空间；`GetNumObjects 0x1006` 读取卡内当前照片张数（失败回退统计 JPEG / NEF / HEIF 对象句柄去重并集）；`GetVendorStorageIDs` 不可用时回退 `GetStorageIDs`
  - **SD 卡界面**：显示当前照片张数而非剩余可拍张数；「已用 x / y」与按已用 / 总容量填充的进度条；≥75% 琥珀色、≥90% 红色；卡被锁定显示只读提示；未插卡、读取失败、查询中均有对应文案
- **EXPEED 7 系列官方正面图**
  - 内置 9 款机型 Nikon 官方正面产品图（透明 WebP，合计约 1.5 MB）：Z9、Z8、Zf、Z6III、Z5II、Z5IIC、Z50II、Z70、ZR
  - 来源为 Nikon 官网各机型产品页 `product_01_01.jpg`，去除纯白背景、裁切透明边距并压缩；型号匹配兼容展示名与固件内部代码（`Z6_3`、`Z5_2C`、`Z_9`、`Z_f`、`Z_R` 等）
  - 未收录机型显示通用相机占位图（圆底 + 相机线框图标），不会错误显示成其它机型；合图预览见 `docs/expeed7-camera-lineup.jpg`

### 协议与解析

- 新增 `DeviceInfo` 数据集解析（规范 9.1）：厂商、型号、固件版本、序列号及操作 / 属性支持列表
- 新增 `StorageInfo` 数据集解析（规范 9.2）：容量、剩余空间、访问能力、卷标
- 新增 `NkOps` 操作码：`GetStorageIDs`、`GetStorageInfo`、`GetNumObjects`
- 新增 Nikon EXIF 轻量解析器：JPEG APP1 / NEF TIFF → Exif IFD → Nikon MakerNote（Type 3 内嵌 TIFF），提取快门次数与 `LensModel`
- `DevicePropValueCodec` 新增 UINT8 读写支持（电量等属性）
- 重连时刷新设备信息，`SessionInfo` 携带 `GetDeviceInfo` 解析结果

### 改进与稳定性

- 修复测试用 `MockCameraServer` 在 macOS 上偶发连接超时：显式绑定 IPv4 回环地址并等待 accept 线程就绪
- 同步更新中英文 README、协议文档与路线图，补充 v0.2.2 详细发布说明

### 测试与发布

- 单元测试：**151 个全部通过**，新增 DeviceInfo / StorageInfo 解析、Nikon EXIF 解析、镜头映射、机型映射、存储查询回退与 `CameraService` 集成用例
- 小米 15 真机验证安装启动、待机界面与连接后信息页布局（使用预览状态校对，正式包不含预览数据）
- 相机信息命令已在 Mock 中覆盖，仍待连接 Z50II 实机最终验收；除 Z50II 外其它 EXPEED 7 机型连接尚未逐一验证
- 版本：versionName 0.2.2 / versionCode 9（debug 签名），发布包 `NiConn_Demo-v0.2.2.apk`

---

<a id="v021"></a>
## v0.2.1 — 2026-12-27

**versionCode**：8 · **类型**：功能与性能更新 · **单元测试**：124 个通过

> 相册预览与下载性能重构：FHD 预览、NEF 内嵌预览分段读取、HighSpeed 流式下载；新增全选批量下载 / 删除、下载进度与取消、打开下载位置。

### 相册预览与协议性能

- 新增 `GetFhdPicture (0x920F)`：大图清晰档优先返回最大 1920×1080 JPEG（单命令、小数据量），替代打开大图即下载整张 NEF
- 新增 `GetPartialObjectEx (0x9431)` 分段读取与 `NefPreviewLocator`：解析 NEF TIFF IFD（含 SubIFD / Nikon MakerNote 嵌套 TIFF），只拉取内嵌 JPEG 预览范围；放大到 1.5 倍以上才按需加载全分辨率预览
- 新增 `GetPartialObjectHighSpeed (0x9400)` + `ChangeApplicationMode (0x9435)`：大文件分块流式写入临时文件（4MB / 块，支持完成 / 取消 / 终止），失败或相机不支持时自动回退 `GetObject` 流式写入
- `PtpIpSession` 新增流式数据通道：type 10/12 数据帧边收边写 `OutputStream`，不再把整文件累积到 `ByteArray`；修正 type 7 响应为 4 字节事务号 + 32 位响应参数列表
- 缓存图片直接按文件降采样解码 / 读 EXIF；FHD 预览与全分辨率预览分目录缓存；下载期间暂停缩略图预取

### 相册交互

- 顶部工具栏新增 **全选 / 取消全选**：按当前 ALL / JPG / NEF 筛选范围选中当前列表，再由底部选择操作条统一执行 **下载** 或 **删除**
- 下载时显示进度条（当前文件序号 / 总数、百分比、当前文件字节进度）并提供 **取消** 按钮；取消时 HighSpeed 通知相机终止并关闭 application mode，GetObject 回退路径排空数据后保持会话可用
- 新增 **打开下载位置** 按钮：定位系统文件管理器 Download 目录，无可用应用时提示路径
- 下载文件名按真实格式使用 `.jpg` / `.nef` / `.heic` 扩展名与对应 MIME，不再全部写成 `.jpg`

### 测试与发布

- 新增 NEF 预览定位（IFD / SubIFD / MakerNote）、分段读取、FHD 预览、HighSpeed 分块与取消、GetObject 流式与取消、文件缓存等单测；**124 个用例全部通过**
- 小米 15 真机验证全选 / 进度 / 取消 / 打开下载位置界面；相机新增协议命令待 Z50II 实机验收
- 版本：versionName 0.2.1 / versionCode 8（debug 签名）

---

<a id="v020"></a>
## v0.2.0 — 2026-12-27

**versionCode**：7 · **类型**：界面改版与功能更新 · **单元测试**：107 个通过

> Matte Graphite 全量改版、浅色 / 深色主题、新图标、参数滚轮与相机实时同步、对焦坐标修复、相册筛选与完整 EXIF 详情。

### 界面与主题

- 全应用重写为 **Matte Graphite** 炭灰设计系统：24dp 圆角卡片、琥珀强调、弹簧按压反馈
- 页面转场、状态切换、底部导航指示块、弹窗与对焦框均加入动效
- 新增「跟随系统 / 浅色 / 深色」主题设置，全应用即时生效；删除 / 信息弹窗与大图查看器跟随主题
- 新应用图标：基于 Gemini 生成母图制作传统图标与自适应图标（前景 / 背景分层、安全区居中）

### 实时取景

- 参数选择器重做为内联滚轮，展开在五个参数块上方（不遮画面、无遮罩变暗、横屏可用）
- 参数与相机实时同步：每 800ms 轮询曝光模式与五项参数的属性描述（当前值 / 可选枚举 / 可写状态）
- 拍摄模式导致参数 AUTO / 只读时对应参数块变灰（P/A/S/M、AUTO/SCENE、Bulb 等按规范 6.5.1 / 11.3 判断）
- 快门速度按相机标准 1/3 档显示（修正 31 → 1/322s 之类整除误差，现为 1/320s）
- 修复点按对焦偏移：移除会把系数带偏的反馈 EMA 校准；系数严格由 LiveView 头部 whole / image 尺寸推导；修复 AF 框绘制的整数除法缩放错误与横屏坐标轴换算

### 相册

- 顶部新增 ALL / JPG / NEF 格式筛选；修复真机格式过滤查询 Parameter3 需为 0 的问题，JPG / NEF 角标恢复显示，可过滤 RAW+JPG 重复照片
- 照片详情弹窗加宽可滚动，完整显示文件名 / 格式 / 大小 / 全尺寸分辨率 / ISO / 快门 / 光圈 / 焦距 / 镜头 / 机型 / 拍摄时间；EXIF 改用 androidx ExifInterface 读取
- 修复 JPEG 原图被误做「内嵌预览提取」导致 EXIF 丢失与分辨率异常的 bug；全图缓存目录升级为 `camera-full-v2` 自动失效旧缓存

### 测试与发布

- 新增属性描述解析、快门格式化等单测；**107 个用例全部通过**
- 真机（Z50II + 小米 15）验证
- 版本：versionName 0.2.0 / versionCode 7（debug 签名）

---

<a id="v015"></a>
## v0.1.5 — 2026-10-26

**versionCode**：6 · **类型**：功能更新 · **单元测试**：103 个通过

> 应用内中英文切换，全部界面文案本地化；同时包含 v0.1.4 未经完全验证的性能与操作逻辑优化。

### 新增与改进

- 设置抽屉新增「语言」选项：跟随系统 / 中文 / English，经 `AppCompatDelegate.setApplicationLocales` 持久化，切换即时生效
- Android 13+ 同时注册系统「应用语言」入口（`locales_config`）
- 全部界面文案迁入资源：中文默认 `strings.xml` + `values-en` 英文（约 130 条），覆盖连接 / 取景 / 相册 / 水印四页、设置抽屉、弹窗与信息面板；语言名称「中文 / English」按惯例以自身语言显示
- 取景参数胶囊键由中文文案改为 `PropKey` 枚举（文案不作逻辑键）；白平衡改存原始码、显示名走资源映射；帧率 / 水印版式枚举标签改 `@StringRes`
- ViewModel 错误提示经 `AppLanguage` 双语取值（切换重建时刷新）
- 主题换为 AppCompat 系、`MainActivity` 改 `AppCompatActivity`，支撑 minSdk 26 上的应用内语言切换

### 测试与说明

- 单元测试：**103 个全部通过**
- 本版本包含未经完全验证的性能与操作逻辑优化（来自 v0.1.4 相册重构），README 提示保留旧版安装包以备回退
- 版本：versionName 0.1.5 / versionCode 6（debug 签名）

---

<a id="v014"></a>
## v0.1.4 — 2026-10-25

**versionCode**：5 · **类型**：预发布（性能与操作逻辑优化，未经完全验证）

> 相册加载提速、看图两阶段取图、全分辨率解码与零拷贝旋转、缩放手势重构；新增英文 README 与协议文档。

### 相册加载性能

- **格式角标批量查询**：原流程每个可见格子串行走 `GetObjectInfo` + `GetThumb` 两次往返（全局互斥，N 张 = 2N 次）且无持久化缓存；改用 3 次按格式过滤的 `GetObjectHandles`（JPEG / NEF×2）得到全册格式表，网格在句柄列表返回后立即渲染，角标随后补上
- **ThumbCache 磁盘缓存**：`cacheDir/camera-thumbs/<相机>` 按句柄持久化，回源顺序改为 内存 → 磁盘 → `GetThumb`，跨会话 / 重启直接命中；刷新时用句柄集校验，句柄消失（卡内删除、可能重排）整册失效，删除照片同步清缓存条目，会话换代（重连）不落盘
- `MockCameraServer` 支持格式过滤的 `GetObjectHandles` 与按句柄 `GetObjectInfo`；`PROTOCOL.md` 相册一节同步更新；测试 98 个（ThumbCache 6 个 + 过滤标注 1 个）

### 看图体验与手势

- **加载架构**：列表与缩略图分离（items 只有句柄 + 角标，缩略图走独立 map 增量发布）；预取队列由单工作协程顺序回源，滚动时「可见优先 + 预取下一屏」按视口距离排序，取代逐格 `LaunchedEffect`
- **打开即显**：打开大图先显示网格缩略图放大铺屏，无黑屏转圈，预览到达交叉淡入；取图链路为磁盘大图缓存（`camera-full`）→ `GetLargeThumb (0x90C4)` → `GetObject` 回退（NEF 取内嵌 JPEG）；预览字节落盘，二次打开零网络；`ObjectInfo` 不再挡在打开路径上，信息面板大小改用 `ObjectInfo`
- **两级取图修正**：`GetLargeThumb` 按规范 6.2.3.6 的优先级（MPF class1 → VIEW → class2）实际返回约 640×424 而非 1620×1080，放大发虚；改为快速档（磁盘缓存命中即最终画质 → `GetLargeThumb` 640px 过渡图）+ 原图档（磁盘缓存 → `GetObject` / NEF 内嵌 JPEG，到达后无缝替换并落盘），640 过渡图不落盘，EXIF 优先取自原图档
- **手势**：新增 `Zoomable` 组件——双指缩放围绕手指中心；1x 不可拖，放大后拖动钳制在图片范围内；双击 1x↔2.5x（以点击点为中心）；松手惯性滑动 + 越界回弹；旋转时复位缩放；手势数学抽为 `ZoomMath` 纯函数并单测
- **性能修复**：打开大图暂停缩略图预取队列（原图请求与预取共用串行会话会导致一直转圈）；原图档全分辨率解码（≤8192，OOM 自动降档 4096），放大 2.5–5x 保持原生像素清晰，解码均在 IO 线程；缓存命中直接最终画质并跳过原图档；`GetLargeThumb` 返回不支持（`0x2005`）后本会话不再探测；旋转改为 `graphicsLayer` 零拷贝实现（原复制整张位图导致主线程卡顿），手势边界按 90° 交换宽高；取图异常全部兜底给文字提示而非无限转圈

### 文档

- 新增 `README.en.md` 与 `docs/PROTOCOL.en.md` 完整英译，内容与中文版逐节对应；中英版本顶部互加语言切换入口，默认中文

### 测试与发布

- 单元测试：**103 个全部通过**
- 预发布版本：versionName 0.1.4 / versionCode 5，README 标注包含未经完全验证的性能与操作逻辑优化，建议保留旧版安装包

---

<a id="v013"></a>
## v0.1.3 — 2026-10-15

**versionCode**：4 · **类型**：功能更新 · **单元测试**：91 个通过

> 设置抽屉「关于」内新增「检查更新」，改用不触发 GitHub API 限流的网页端点实现。

### 新增

- 设置抽屉「关于」内新增 **检查更新**：比对 GitHub Releases 最新版本，有新版时弹窗提示并可跳转发布页；无网络、仓库无发布记录或解析失败时给出明确提示
- 不使用 GitHub API（未鉴权 API 按出口 IP 限流 60 次 / 小时，移动网络共享出口实测已被耗尽并返回 403），改为读取两个不受该限额约束的网页端点：
  1. 主路径 `/releases/latest` 的 302 重定向最终地址中取版本标签
  2. 兜底 `/tags.atom`（Atom 订阅源）条目中的标签
- 不引入网络依赖，使用 JDK 自带 `HttpURLConnection`
- 版本比较抽成纯函数（容忍 `v` 前缀、`-rc` 后缀、段数不等），网页端点解析同样抽成纯函数并以线上真实数据做用例

### 修复

- 修复附注标签的标签解析：`git tag -a` 创建的附注标签在 `tags.atom` 中 `<title>` 为说明文字（如 `v0.1.3 — 检查更新`）而非标签名；改为优先取条目内链接 / id，标题仅作最后回退；版本号解析改为正则只抓数字段；刷新 v0.1.3 APK

### 测试与发布

- 单元测试：**91 个全部通过**（新增附注标签场景等）
- README 与 ROADMAP 更新至 v0.1.3
- 版本：versionName 0.1.3 / versionCode 4（debug 签名）

---

<a id="v012"></a>
## v0.1.2 — 2026-10-15

**versionCode**：3 · **类型**：功能更新与安全修复 · **单元测试**：81 个通过

> 新增照片水印（经典 / 艺术两个版式）、设置抽屉、曝光补偿与白平衡、相册懒加载与对焦校准，并清理泄露的配对凭据。

### 新增功能

- **照片水印**：底部 Tab 新增「水印」入口，选图后立即渲染预览，成品保存至应用私有目录并支持页内打开文件夹
  - **经典版式**（对齐 upstream `standard1` + `watermark` 处理器）：底部水印条四角排版——左上「品牌 + 型号」（型号自带品牌时去重，如 `NIKON Z50_2`）、左下镜头（缺失回落 `Unknown Lens`）、右上焦距 / 光圈 / 快门 / ISO、右下时间；最右为品牌 Logo 图片（内置尼康方块标，高 = 条高 × 0.8，右距 = 宽 × 4%）；右侧两行左边缘对齐，较宽一行右边缘落在 Logo 预留位；单侧仅一行时放大 1.15 倍并垂直居中；非粗体走 300 Light 字重
  - **艺术版式**（对齐 upstream `blurBackground` 的 10 步管线）：二次贝塞尔圆角 → 阴影画布（`Canvas shadowBlur = sr`，即 σ = sr/2，换算为 `setShadowLayer` 半径）→ 两个文字层（宽 = `ceil(measureText)`、高 = `trunc(height)`、字号 = 层高 × 0.8）→ 纵向合并（间距 = 0.02 × 首层高）→ decal 语义模糊（自研滑动窗口 Box Blur，越界按透明计入，复现参考图边缘渐暗）→ 背景放大 1.15 → 主图缩到 (1−margin) → 主图居中偏上 → 文字块贴底；输出尺寸 = `round(1.15·trunc(W+0.04H)) × round(1.15·trunc(1.04H))`
  - 显示内容（型号 / 镜头 / 焦距 / 光圈 / 快门 / ISO / 时间）逐项开关，两个版式共用
  - 选图使用 SAF（`ACTION_OPEN_DOCUMENT`），按 MIME 只放行 JPG / NEF（小米 HyperOS 相册选择器会复制到 cache 并剥离大部分 EXIF；SAF 打开文档本体保留元数据）；NEF 提取内嵌全尺寸 JPEG 预览后渲染
  - 渲染为原生 Kotlin + Android Canvas 重写（无 WebView 依赖），版式设计与几何规则对齐开源项目 photix-mark-web（MIT），未引入其代码或运行时依赖；品牌 Logo 取自其 `public/logos/`；保存目录 `getExternalFilesDir/Watermark`
  - 修复：EXIF 始终为空（`fromUri` 以语句调用 data class `copy()` 返回值被丢弃）、选图后预览不显示、镜头读不到（改用 `androidx.exifinterface` 并清理尾部 NUL）、型号重复品牌、EXIF 读取改为 fd → 流 → 临时文件三条路径取字段最全者
- **设置抽屉**：点击连接页「NiConn」标题从左侧滑出（75% 宽 iOS 风格，遮罩 / 返回关闭）；新增 `AppSettingsStore`（SharedPreferences + StateFlow）：取景帧率（省电 / 均衡 / 流畅，运行中生效）、默认横屏、屏幕常亮、相册缩略图列数；关于区显示版本（BuildConfig）/ GitHub / 许可证
- **实时取景：曝光补偿与白平衡**
  - 曝光补偿 `0x5010`（INT16）与白平衡 `0x5005`（UINT16）接入；档位 / 枚举启动时向相机查询 `GetDevicePropDesc`，失败才用规范兜底表；10 个白平衡枚举值中文名映射；曝光显示 `+0.3` / `-1.0` 格式
  - 竖屏第二行排列 EV / WB，横屏保持六项控件；横屏控件保持竖屏两行布局、每个控件原地旋转，控件区纯黑不显画面，横屏隐藏底部导航栏
  - 选项菜单改为 iOS 相机风格横向选项条（当前值白底蓝字高亮，横屏整条旋转 90° 并撑满长边，点空白取消）
  - 修复 GetDevicePropDesc 的 INT16 / INT32 枚举符号扩展：此前 `-0.3EV (-333)` 被按无符号读成 65203 显示为 `+65.2`
- **对焦系统重做**
  - 对焦框改为按相机反馈的 AF 中心 / 尺寸绘制（不再画在点击像素位置）；点按层、画面、对焦框三层严格同一坐标系（修复画布留白导致框跑出屏幕 / 偏离点击处）
  - 坐标换算由 liveview 头部 whole / image 尺寸比初始化，并按相机反馈对焦点 EMA 自动校准、持久化到设置（后续 v0.2.0 移除了 EMA 反馈校准）
  - 修复横屏对焦框宽高轴互换问题
- **相册：懒加载与交互改进**
  - 进入相册只拉取对象句柄列表，网格立即出现；每个格子进入屏幕时按需加载缩略图与格式；会话内缓存（句柄 → 缩略图）、进行中请求去重、失败黑名单（手动刷新清空）；缩略图解码尺寸 512 → 320
  - 删除不再整册刷新，直接本地移除；右侧可拖动快速滚动条，滚动时淡入；刷新缓存缩略图 / 标签并只拉取新增项，每项只查一次 `ObjectInfo`
- **诊断与协议**
  - `AppLog` 环形缓冲（2000 条，毫秒时间戳），记录会话生命周期、取景帧调试、相机参数枚举查询、相册刷新统计；设置 → 诊断支持导出日志（系统分享面板，FileProvider 分享 txt）/ 清空
  - `AppLog` 增加 logcat 镜像（标签 `NiConn`，`adb logcat -s NiConn`），并补充 `WatermarkExif` 诊断日志；单测开启 `unitTests.isReturnDefaultValues`
  - 修复 `ObjectInfo` 字符串解析：按 PTP 规范解析 1 字节字符数（含结尾 NUL）+ UTF-16LE，保留裸空终止扫描回退（Mock 兼容），修复文件名乱码 / 缺字符与 `IMG_编号` 兜底

### 安全修复

- 删除 `CompatIdentity.kt`：该文件硬编码了从自有抓包提取的真实客户端身份（SnapBridge 16 字节 UUID / `BonjourConnectGuid`、WTU UUID 含模式码与 token 片段、客户端名 `WTU-<主机名>` 含开发机主机名）；自 v0.1.0 起存在于公开仓库，生产代码零引用；客户端身份仍走 `ClientIdentityStore` 的随机 UUID 持久化路径
- 将 `PtpIpSessionTest` 两个 init payload 用例中的真实客户端 UUID / 主机名替换为结构等价的合成值，断言强度不变
- 从 `release/` 移除 v0.1.0 APK（经检查 v0.1.2 包不含上述凭据）；旧版本仍可从 Git 历史与 GitHub Releases 取得，处置建议是在相机上执行「删除已配对设备」使旧配对记录失效
- 新增水印几何、品牌去重、NEF 预览提取、存储路径等用例；README 增加水印说明、致谢（photix-mark-web）与贡献者；ROADMAP 补充版本历史

### 测试与发布

- 单元测试：**81 个全部通过**
- 版本：versionName 0.1.2 / versionCode 3（debug 签名），发布包 `release/NiConn_Demo-v0.1.2.apk`（约 17.1 MB）

---

<a id="v011"></a>
## v0.1.1 — 2026-08-16

**versionCode**：2 · **类型**：界面改版（纯 UI，无功能 / 协议变更）

> iOS 风格界面改版：统一设计系统与「设置 / 照片 / 相机」式界面，协议与逻辑与 v0.1.0 完全一致。

### 界面改版

- 新增 Apple 风格设计系统：iOS 系统色板、34pt 大标题、内嵌分组卡片、填充 / 灰色按钮、iOS 风格弹窗
- 底部标签栏改为 iOS Tab Bar 样式：白色底、顶部发丝分隔线、选中仅变蓝（去除 Material 胶囊背景），图标更换为 Wi-Fi / 相机 / 照片
- 状态栏适配：浅色分组背景 + 深色状态栏图标
- **连接页（iOS「设置」风格）**：分组白卡片布局、配对验证码放大为 40pt 居中、已连接状态绿色圆点 + 发丝线分隔信息行、相机列表行增加雪佛龙箭头、断开按钮改为红色填充、主按钮统一 iOS 蓝
- **相册页（iOS「照片」风格）**：「照片」大标题 + 蓝色文字按钮（删除为红色）；选择态改为 iOS 蓝底白勾圆圈；NEF / JPEG 角标移至左下角；删除确认与照片信息弹窗改为 iOS 风格弹窗；大图查看器右上角操作按钮由文字 emoji 改为正式图标
- **取景页（iOS「相机」风格）**：画面控件改为半透明胶囊、错误提示改 toast 样式、旋转按钮改用图标
- 主题适配：分组背景上使用浅色状态栏图标

### 发布

- 版本：versionName 0.1.1 / versionCode 2（debug 签名）

---

<a id="v010"></a>
## v0.1.0 — 2026-08-06

**versionCode**：1 · **类型**：初始发布

> 初版实现连接、实时取景、拍摄参数调节与相册管理。构建日期 2026-08-06（git 提交 / tag 为 2026-08-07 凌晨）。

### 初始功能

- **连接**：三步引导（手机热点 → 相机 STA 配对 → 发现连接）、自动配对码确认、最近连接保存与快速重连
- **实时取景**：约 10fps MJPEG 无线取景；点按对焦（单点 AF 区域模式 + 绿色对焦框）；快门拍摄；ISO / 快门速度 / 光圈按相机实际支持值调节；横屏模式
- **相册**：缩略图网格（JPEG / NEF 角标）、大图查看（EXIF 自动旋转、双指缩放）、照片详细信息（文件名、大小、分辨率、ISO、快门、光圈、焦距、拍摄日期）、删除、长按多选批量下载
- **工程与协议**：Kotlin + Jetpack Compose（Material3）、协程 / Flow；PTP/IP over Wi-Fi：mDNS（`_ptp._tcp`）发现 + TCP 15740 私有帧协议；JUnit4 + Mock 相机服务器单测；minSdk 26（Android 8.0+）/ targetSdk 36
- **发布**：GitHub Actions 在推送 `v*` 标签时自动构建并发布 APK 到 GitHub Releases；初始发布包 `release/NiConn_Demo-v0.1.0.apk`（versionName 0.1.0 / versionCode 1，debug 签名）

---

## 相关文档

- [README.md](README.md) / [README.en.md](README.en.md)
- 发布说明：[v2.0.1](docs/releases/v2.0.1.md)、[v2.0.0](docs/releases/v2.0.0.md)、[v0.2.2](docs/releases/v0.2.2.md)、[v1.1.1](docs/releases/v1.1.1.md)、[v1.2.0](docs/releases/v1.2.0.md)
- 路线图：[docs/ROADMAP.md](docs/ROADMAP.md)、[docs/TOOLS_ROADMAP.md](docs/TOOLS_ROADMAP.md)
- 协议文档：[docs/PROTOCOL.md](docs/PROTOCOL.md) / [docs/PROTOCOL.en.md](docs/PROTOCOL.en.md)
- 使用手册：[docs/USER_MANUAL.md](docs/USER_MANUAL.md)（[PDF 版](docs/NiConn_User_Manual_v1.0.0.pdf)）
- 许可：[LICENSE](LICENSE)
- GitHub Releases：<https://github.com/Debugzzz/NiConn/releases>

---

*本更新日志依据仓库 git 历史与标签说明、`docs/ROADMAP.md`、`docs/TOOLS_ROADMAP.md`、`docs/releases/*.md` 及中英文 README 整理，统计截至 2026-12-30。*
