<p align="center">
  <img src="assets/icon.png" width="128" alt="NiConn" />
</p>

<h1 align="center">NiConn</h1>

<p align="center"><strong>尼康相机无线控制 · 连接 / 取景 / 拍摄 / 工具 / 相册 / 水印</strong></p>

<p align="center">
  <a href="https://github.com/Debugzzz/NiConn/releases"><img src="https://img.shields.io/github/v/release/Debugzzz/NiConn?display_name=tag&sort=semver" alt="Release" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-PolyForm%20NC%201.0.0%20%2B%20Anthropic%20Exclusion-blue" alt="License" /></a>
</p>

<p align="center"><strong>中文</strong> | <a href="README.en.md">English</a></p>

<p align="center">
  使用手册：<a href="docs/USER_MANUAL.md">图文版</a> · <a href="docs/NiConn_User_Manual_v2.2.6.pdf">PDF</a>
</p>

---

**NiConn** 是一款面向尼康相机的 Android 无线控制应用：手机上实时取景、调整参数、触发拍摄，并在同一应用内完成间隔拍摄、自动包围、实用工具、相册管理与照片水印。

> 当前版本：**v2.2.6**。本项目为独立第三方工具，与 Nikon Corporation 无隶属或授权关系。

## 🎬 介绍视频

https://github.com/user-attachments/assets/1205307a-0a52-43c4-bb64-d446d7152490

## 功能

### 连接与相机信息

- 发现并连接相机，保存最近设备以便快速重连
- 读取相机型号、固件、镜头、快门次数、电量与存储卡信息
- 内置 9 款 EXPEED 7 机型官方外观图，未收录机型使用通用占位图

### 实时取景

- 横竖屏无线取景，支持三档帧率与构图网格线
- 点按对焦，支持 AF-S / AF-C / AF-A / MF 对焦模式
- 调节光圈、快门、ISO、曝光补偿与白平衡，并与相机实时同步
- 支持电子快门

### 间隔拍摄

- **App 控制**：设置间隔、张数、时长、帧率与成片时长预估；支持暂停继续、首张自动对焦与电子快门
- **相机内置**：读取当前配置、一键启停、实时进度、断连保护与电子快门

### 参数设置

- 只读展示当前拍摄模式
- 41 项相机参数（曝光、自动 ISO、白平衡、测光、对焦、HDR、色调模式、色彩空间、画质、镜头校正、曝光辅助、闪光灯等）自动同步，选项由相机描述符实时返回，不可调项置灰并说明原因
- 优化校准（Picture Control）切换、微调与恢复默认
- 拍摄选项 → 使用电子快门（直接切换相机静音模式，拒绝时提示）

### 自动包围

- 曝光 / 白平衡 / 动态 D-Lighting 原生包围
- 可调张数、步长、拍摄顺序与 M 档变化量
- 展示拍摄进度，结束后自动恢复原设置；支持电子快门

### 实用工具

- ND 长曝光与 B 门 / 长曝光计时
- 景深 / 超焦距与等效焦距 / 视角计算
- 存储 / 续航估算
- 水平仪

### 相册

- 缩略图网格与 JPG / NEF 筛选
- 大图查看、缩放与 EXIF 信息
- 多选滑动、批量下载与删除

### 照片水印

- 经典版式与艺术版式
- 显示项（型号、镜头、曝光参数、拍摄时间等）可逐项开关
- 支持 JPG / NEF

### 设置与更新

- 主题与取景帧率
- 应用内中英文切换
- 后台保活、诊断日志与检查更新

## 下载与文档

- 最新 APK：[Releases](https://github.com/Debugzzz/NiConn/releases)
- 更新日志：[CHANGELOG.md](CHANGELOG.md)
- 使用手册：[图文版](docs/USER_MANUAL.md) · [PDF](docs/NiConn_User_Manual_v2.2.6.pdf)
- 技术手册：[使用指南 + 实现与构建附录](docs/TECHNICAL_MANUAL.md)
- 系统要求：Android 8.0+
- 实测机型：尼康 Z50II（固件 V1.04）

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
