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
| 协议 | MIT（本体代码）；默认载具包资源保留所有权利、禁止商用（`LICENSE-ASSETS`） |
| Minecraft 版本 | 1.21.1 |
| NeoForge 版本 | 21.1.248 |
| Java 版本 | 21 |
| 构建工具 | Gradle + ModDevGradle 2.0.144 |
| 包名（组 ID） | `com.cmhh.haloomnimotive` |
| 模组版本 | 1.0.0 |

## 当前状态

> 状态时间：2026-09-16

- **工程初始化已完成**：modid / 包名 / 主类 / 协议配置，NeoForge 构建通过（产物 `build/libs/haloomnimotive-1.0.0.jar`）。
- **内容包框架已完成**：模组本体只实现机制，载具内容全部由包提供。内置 `default_vehicle` 包（首次运行拷贝到 `config/haloomnimotive/packs/`；**启动时会按源文件同步覆盖**，要改内容请改源文件或另建一个包名），载具/配件/本地化/模型贴图都由包的数据驱动（[architecture.md](architecture.md) §4）。
- **通用载具实体 `vehicle_wheel` + 全数据驱动物理已完成**：质量、转向半径、高速锁舵、抓地极限、爬坡高度、电子稳定、可靠度全部由"底盘 + 已装配件"聚合而来。子系统见 [new-physics.md](new-physics.md)。
- **履带物理（`vehicle_track`）已完成**：m808 天蝎号使用的差速转向——两条履带速度的平均 = 车身速度、差 = yaw rate；`dual-flow transmission` 支持原地中心转向（怠速也能慢慢转、给油更快），转向按动力分流与履带刮擦掉速；横向不进入轮胎甩尾模型。见 [new-physics.md](new-physics.md) §11。
- **手刹（按住空格）已完成**：离合器分离、动力切断、引擎回落怠速，同时**全部轮胎抱死**成单一滑动摩擦向量（轮式四轮/履带四点；摩擦力只跟接地点速度、与转向角无关）。所以线性滑停/坡道保持更强，但拉手刹时 A/D 不再能控制方向、也不能反打救车。输入复用原版已同步的 `jumping` 标志，不新增网络包。见 [new-physics.md](new-physics.md) §9。
- **车灯屏幕辉光（light_bloom）已完成**：底盘 JSON 可声明若干灯组（骨骼、纹理、大小、颜色、朝向、角度/距离衰减、驾驶/刹车/倒车/转向条件），在每个灯骨位置以**屏幕空间 additive 贴图**绘制，像火箭/榴弹的 `flash_texture` 一样不经过世界光照与雾；大小随距离与灯朝向夹角从 0 到最大渐变，车头灯/尾灯只在对应一侧可见，墙壁会遮挡。见 [m12datasample.md](m12datasample.md) 的 `light_bloom` 段。
- **动力总成已完成**：引擎**扭矩曲线**（转速 → N·m）× **变速箱齿比**（独立配件，自动换挡、换挡转速由引擎功率峰值推导）× **涡轮增压器**（独立配件，带迟滞/起压/掉压）三者自由组合；轮胎半径参与齿比（换轮胎会改变极速）；倒挡走真实齿比；**腾空时给油会空转**（转速脱离车轮由油门控制）。完整原理与公式见 **[powertrain.md](powertrain.md)**。
- **炮塔/武器系统已完成**：数据驱动的炮塔回转（速度 + 角度限制）、炮手相机与投影准心、弹药消耗、弹匣/装填、单发与全自动、命中爆炸（可破坏地形）。见 [attachmentsdatasample.md](attachmentsdatasample.md) 的 `m41hmg` 段。
- **引擎音效系统已完成**：引擎配件 JSON 的 `sound` 对象给出 `file`（包内 `assets/<ns>/sounds/<目录>/`）、`volume` 总增益，以及 `idle` + `1`…`N` + `redline` 的循环层（层位**以怠速为 0、红线为 1**，不写就自动等分，加/减一个编号文件即自动重铺）；另有可选的 `start.ogg`（打火）与 `shift.ogg`（换挡）。系统按转速把循环层交叉淡入淡出，并叠加载荷、怠速抖动与距离淡出；**引擎只在打火状态（`isIgnitionOn()`）运转**——车默认熄火，坐上驾驶座按 `startup time` 自动打火，无人自动熄火，驾驶员换座不熄火（见 [powertrain.md](powertrain.md) §1.2）。**纯数据驱动、零注册**（重写 `SoundInstance.resolve()` 绕过 `sounds.json`，音频不需要复制到模组命名空间），汽油/柴油 V8 与 V12 已接入。见 [engine-sound.md](engine-sound.md)。
- **两个方块 GUI 已完成**：设计台（选底盘/配件、生成页悬停显示重量/极速/0-100/可靠性/生命值/爬坡、生成蓝图；页签横向、卡片纵向平滑滚动）与车床（手持已写蓝图 + 背包/相邻存储材料，按配件页签显示材料，确认后直接产出车钥匙；页签与材料卡横向平滑滚动）。
- **车钥匙与蓝图物品已完成**：蓝图记录配置；车床按材料（含 1 红石中继器 + 1 铁锭的钥匙配方）直接产出绑定数据的车钥匙，不再需要空白钥匙；右键放出/收回载具。
- **驾驶 HUD**：**静态表盘 + 旋转指针 + 字体**——速度/转速表盘 `hud/speed_dial.png` + 指针 `hud/speed_pointer.png`，增压表盘 `hud/tb_dial.png` + 指针 `hud/tb_pointer.png`（仅强制进气）；中央车速 + `kmh`、字体挡位（R/N/D/数字），文字按转速变红并在换挡前红白闪烁；炮手准心与开火热度着色。血条与侧向 G 指示已移除（详见 [powertrain.md](powertrain.md) §6.1）。
- **物品**：`carkey`、`blue_print`、`primer`（底火）、`large_caliber_bullet`、`ap_bullet_core`（穿甲弹芯）、`ap_bullet`（穿甲弹）、`fuse`（引信）、`rocket`（火箭弹）。
- **待办**：正式模型 / 纹理替换（含 HUD 与物品占位图）、m12 的 `engine efficiency` 调值与极速平衡复核、`docs/new-physics.md` 之外的旧文档同步。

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
├── LICENSE                            # MIT（本体代码 + 模组自有资源）
├── LICENSE-ASSETS                     # 默认载具包资源：保留所有权利、禁止商用
├── NOTICE                             # 第三方声明（MDK 模板 / 依赖 / Halo IP）
├── src/main/
│   ├── java/com/cmhh/haloomnimotive/
│   │   ├── HaloOmniMotive.java        # 主类（@Mod，物品 / 方块 / 方块实体 / 实体 / 菜单 / 创造标签 / 伤害类型注册）
│   │   ├── HaloOmniMotiveClient.java  # 客户端：方块实体渲染器、驾驶 HUD、键位、瞄准/开火发送、相机与 FOV
│   │   ├── Config.java                # ModConfig（含注册内容包的 CUSTOM_PACKS）
│   │   ├── VehicleRiderInputEvents.java # 骑乘时的原版输入拦截
│   │   ├── client/sound/              # 引擎音效：EngineSoundManager（混音）+ EngineSoundInstance（单声道）
│   │   ├── block/                     # 方块：design_desk / lathe / 多格基类 / 填充方块
│   │   ├── block/entity/              # 方块实体（GeckoLib GeoBlockEntity）+ client/ 模型与渲染器
│   │   ├── command/                   # 调试命令：/haloomi test [engine] [transmission] [turbo]、/haloomi fire
│   │   ├── entity/                    # VehicleWheelEntity（载具物理与全部子系统）、弹丸实体
│   │   │   └── client/                # 载具渲染、炮塔动画、炮手准心、弹丸渲染
│   │   ├── item/                      # 车钥匙、蓝图 + client/ 物品渲染
│   │   ├── menu/                      # 设计台 / 车床 容器菜单 + client/ 界面
│   │   ├── mixin/                     # 原版输入与相机相关 mixin
│   │   ├── network/                   # 全部 C2S/S2C 包（开火、瞄准、换座、下车、造车、蓝图…）
│   │   └── pack/                      # 内容包加载与解析（PackManager）+ model/ 全部数据记录
│   ├── resources/assets/haloomnimotive/
│   │   ├── lang/                      # 语言文件 en_us.json / zh_cn.json
│   │   ├── geo/ animations/ blockstates/ models/   # 方块与物品的模型 / 动画 / 状态
│   │   ├── textures/                  # 方块 / 物品 / HUD 贴图（部分占位待替换）
│   │   └── particles/                 # 自定义粒子
│   ├── resources/data/haloomnimotive/ # 配方（recipe/）、伤害类型（damage_type/）
│   └── resources/packs/default_vehicle/   # 内置内容包
│       ├── data/base/<id>.json            # 底盘：属性 + 附件槽位表 + 座位 + 配方
│       ├── data/attachments/<类型>/<id>.json  # 配件：轮胎/引擎/变速箱/涡轮/悬挂/炮塔/电子设备…
│       └── assets/default_vehicle/        # 载具模型 / 贴图 / 动画 / 配件本地化
└── docs/                              # 项目文档（本目录）
```

## 文档导航

完整导航见 [README.md](README.md)，这里只列主干：

| 文档 | 职责 |
| --- | --- |
| [README.md](README.md) | 导航、术语表、按任务查表、给 AI 的导读 |
| [GUIDE.md](GUIDE.md) | 新手全面指南：目录、数据流、各系统、修改速查 |
| [architecture.md](architecture.md) | 架构：平台 + 拓展包、物理类型系统、载具框架 |
| [new-physics.md](new-physics.md) | **现行物理总览**：数据驱动属性、模块化子系统 |
| [powertrain.md](powertrain.md) | **动力总成**：引擎扭矩 / 变速箱 / 涡轮 / 倒挡 / 空转 |
| [engine-sound.md](engine-sound.md) | **引擎音效**：`sound` 对象（`file`/`volume`）、`idle`+`1`…`N`+`redline` 的分层与「怠速为 0、红线为 1、自动平分」的层位语义、`start`/`shift` 一次性音效、驾驶位有人才运转、转速交叉淡入淡出与载荷/抖动/距离处理、零注册原理 | 给引擎配声音时 |
| [attachmentsdatasample.md](attachmentsdatasample.md) | **配件数据规范**（写配件 JSON 必读） |
| [m12datasample.md](m12datasample.md) | **底盘数据规范**（写底盘 JSON 必读） |
| [content.md](content.md) | 内容规划：载具清单、疣猪号系统 |
| [roadmap.md](roadmap.md) | 开发阶段：S0–S7、待办 |
| [design.md](design.md) | 设计规范：命名、分层、注册、包格式 |
| [dev-guide.md](dev-guide.md) | 开发指南：环境、构建、网络问题 |
| [physics.md](physics.md) | 已归档的 S1-2 早期物理（仅历史参考） |
