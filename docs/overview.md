# Halo OmniMotive 项目总览

## 项目简介

**Halo OmniMotive** 是一个基于 **NeoForge 1.21.1** 的**载具模组平台**：模组本体只实现**拓展包机制**，具体载具由拓展包提供；自带 **Halo 系列载具包**（从 halovehicle 移植）。首个开发目标是以**疣猪号**落地半拟真轮式物理与自定义系统。

## 开发动机

- 原作者不满原载具模组 **halovehicle** 的前置模组 **SBW** 的局限性；
- 因此决定开发一个**完全从 0 开发**的载具模组平台，并以**拓展包**形式添加内容。

## 基础信息

| 项目 | 值 |
| --- | --- |
| 模组名（显示名） | Halo OmniMotive |
| Mod ID | `haloomnimotive` |
| 作者 | CMHH |
| 协议 | All Rights Reserved（保留所有权利） |
| Minecraft 版本 | 1.21.1 |
| NeoForge 版本 | 21.1.248 |
| Java 版本 | 21 |
| 构建工具 | Gradle + ModDevGradle 2.0.144 |
| 包名（组 ID） | `com.cmhh.haloomnimotive` |
| 模组版本 | 1.0.0 |

## 当前状态

> 状态时间：2026-08

- **工程初始化已完成**：modid / 包名 / 主类 / 协议配置，NeoForge 构建通过（产物 `build/libs/haloomnimotive-1.0.0.jar`）；
- **开发处于 S0 大纲规划阶段**：尚无实际载具内容，载具框架 / 内容包机制 / 载具系统均待开发。

开发阶段进度见 [roadmap.md](roadmap.md)。

## 技术栈

| 层 | 说明 |
| --- | --- |
| 模组加载 | NeoForge（ModDevGradle） |
| 注册 | `DeferredRegister`（方块 / 物品 / 实体 / 创造标签等） |
| 配置 | `ModConfigSpec`（见 `Config.java`） |
| 客户端 | `@EventBusSubscriber` + NeoForge 客户端配置界面 |
| 数据生成 | NeoForge Datagen（`data` 任务） |

## 现有代码结构

```
haloomnimotive-1.21.1/
├── gradle.properties                  # 模组元数据（modid / 名称 / 协议 / 组 ID）
├── build.gradle                       # 构建配置（ModDevGradle、运行配置、模板展开）
├── settings.gradle
├── LICENSE                            # ARR 协议
├── src/main/
│   ├── java/com/cmhh/haloomnimotive/
│   │   ├── HaloOmniMotive.java        # 主类（@Mod，含 commonSetup / 服务器启动事件）
│   │   ├── HaloOmniMotiveClient.java  # 客户端类（配置界面注册）
│   │   └── Config.java                # ModConfig 配置骨架
│   ├── resources/assets/haloomnimotive/
│   │   └── lang/en_us.json            # 语言文件（含配置翻译键）
│   └── templates/META-INF/
│       └── neoforge.mods.toml         # 模组元数据模板（${} 变量由 Gradle 展开）
└── docs/                              # 项目文档（本目录）
```

## 文档导航

| 文档 | 职责 |
| --- | --- |
| [README.md](README.md) | 导航、术语表、给 AI 的导读 |
| [architecture.md](architecture.md) | 架构：平台 + 拓展包、物理类型系统、载具框架 |
| [content.md](content.md) | 内容规划：载具清单、疣猪号系统 |
| [roadmap.md](roadmap.md) | 开发阶段：S0–S7、待办 |
| [design.md](design.md) | 设计规范：命名、分层、注册、包格式 |
| [dev-guide.md](dev-guide.md) | 开发指南：环境、构建、网络问题 |
