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

> 状态时间：2026-08-19

- **工程初始化已完成**：modid / 包名 / 主类 / 协议配置，NeoForge 构建通过（产物 `build/libs/haloomnimotive-1.0.0.jar`）；
- **开发处于 S1-1 基础开发阶段，主体已完成**：
  - `carkey` 车钥匙物品（物品模型、占位贴图、双语翻译）；
  - **GeckoLib 4.8.1** 动画库前置依赖；
  - `design_desk`（设计台）与 `lathe`（车床）方块实体（GeckoLib 动画，模型 / 纹理为占位待替换）；
  - 两个方块支持**水平 4 朝向**（FACING）；
  - **多格碰撞结构**：lathe 2×2×1、design_desk 主格 + 左格上下两层，隐形填充方块覆盖非主格；
  - 物品栏图标采用**扁平物品贴图**（`item/generated`）；
- **待办**：正式模型 / 纹理替换、创造标签统一处理；
- **S1-2 主体已完成**：疣猪号（M12）实体 + 早期驾驶物理**已实现并持续调参**（加减速 / 转向 / 甩尾惯性 / 侧向损耗 / 攀爬贴地 / 客户端预测，见 [physics.md](physics.md)），待游戏内整体验证；**已泛化为通用载具实体 `vehicle_wheel` + 内容包框架**——m12 内容移入内置 `default_vehicle` 包，`custom_pack` 配置加载，`/haloomi test` 生成测试车（见 [architecture.md](architecture.md) §4）；
- **S1-3**：两个方块 GUI 与疣猪号 3 项改装、车钥匙系统（GUI 需渲染疣猪号模型）。

开发阶段进度见 [roadmap.md](roadmap.md)。

## 技术栈

| 层 | 说明 |
| --- | --- |
| 模组加载 | NeoForge（ModDevGradle） |
| 注册 | `DeferredRegister`（方块 / 物品 / 实体 / 创造标签等） |
| 配置 | `ModConfigSpec`（见 `Config.java`） |
| 动画库 | GeckoLib 4.8.1（方块实体 / 载具动画，前置依赖） |
| 客户端 | `@EventBusSubscriber` + NeoForge 客户端配置界面 |
| 数据生成 | NeoForge Datagen（`data` 任务） |

## 现有代码结构

```
haloomnimotive-1.21.1/
├── gradle.properties                  # 模组元数据（modid / 名称 / 协议 / 组 ID / GeckoLib 版本）
├── build.gradle                       # 构建配置（ModDevGradle、GeckoLib 仓库与依赖、运行配置、模板展开）
├── settings.gradle
├── LICENSE                            # ARR 协议
├── src/main/
│   ├── java/com/cmhh/haloomnimotive/
│   │   ├── HaloOmniMotive.java        # 主类（@Mod，物品 / 方块 / 方块实体注册）
│   │   ├── HaloOmniMotiveClient.java  # 客户端类（方块实体渲染器、配置界面）
│   │   ├── Config.java                # ModConfig 配置骨架
│   │   ├── block/                     # 方块：design_desk / lathe / 多格基类 / 填充方块
│   │   ├── block/entity/              # 方块实体（GeckoLib GeoBlockEntity）
│   │   └── block/entity/client/       # 客户端模型与渲染器（GeoModel / GeoBlockRenderer）
│   ├── resources/assets/haloomnimotive/
│   │   ├── lang/                      # 语言文件 en_us.json / zh_cn.json
│   │   ├── geo/                       # Blockbench 模型（design_desk / lathe，用户提供）
│   │   ├── textures/                  # 方块 / 物品贴图（部分占位待替换）
│   │   ├── animations/                # GeckoLib 动画（空占位）
│   │   ├── models/                    # 物品栏图标 / 方块模型
│   │   └── blockstates/               # 方块状态
│   └── templates/META-INF/
│       └── neoforge.mods.toml         # 模组元数据模板（${} 变量由 Gradle 展开，含 geckolib 前置）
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
