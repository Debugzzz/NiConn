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
  使用手册：<a href="docs/USER_MANUAL.md">图文版</a> · <a href="docs/NiConn_User_Manual_v2.0.1.pdf">PDF</a>
</p>

---

**NiConn** 是一款面向尼康相机的 Android 无线控制应用：手机上实时取景、调整参数、触发拍摄，并在同一应用内完成间隔拍摄、自动包围、实用工具、相册管理与照片水印。

> 当前版本：**v2.2.2**。本项目为独立第三方工具，与 Nikon Corporation 无隶属或授权关系。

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
- 8 项拍摄参数自动同步，不可调项置灰并说明原因
- 优化校准（Picture Control）切换、微调与恢复默认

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
- 使用手册：[图文版](docs/USER_MANUAL.md) · [PDF](docs/NiConn_User_Manual_v2.0.1.pdf)
- 系统要求：Android 8.0+
- 实测机型：尼康 Z50II（固件 V1.04）

## 许可与致谢

- 本项目为独立第三方工具，与 Nikon Corporation 无隶属或授权关系；Nikon 等商标归其权利人所有。
- 采用 [PolyForm Noncommercial License 1.0.0](LICENSE)（附 Anthropic PBC 及其关联方排除条款），完整条款以 [`LICENSE`](LICENSE) 为准。
- 照片水印版式参考 [photix-mark-web](https://github.com/LeoonLiang/photix-mark-web)，感谢作者；机型图片来自尼康官方产品页，仅用于机型识别展示。
