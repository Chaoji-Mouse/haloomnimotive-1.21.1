# Halo OmniMotive 架构设计

本文档说明模组的整体架构：拓展包平台机制、载具物理类型系统、多物理载具，以及载具框架与内容包加载的设计方向。**标注「待设计 / 待决策」的内容尚未定稿。**

## 1. 平台 + 拓展包架构

- **模组本身只用于实现拓展包机制**——是承载拓展包的平台，不负责具体载具内容；
- 具体载具由**拓展包（内容包）**提供，第三方可自由添加新载具，**无需修改模组代码**（对标 TACZ）；
- 模组自带一个**默认包：Halo 系列载具包**，内容从 halovehicle 移植。

## 2. 载具物理类型系统

载具通过**物理类型**定义其运动行为。当前规划 5 种物理类型：

| 物理类型 | 说明 | 默认包载具 |
| --- | --- | --- |
| 轮胎物理 | 陆地轮式行驶 | 疣猪号、猫鼬号 |
| 履带物理 | 陆地履带行驶 | 天蝎号 |
| 直升机物理 | 空中旋翼飞行 | 猎鹰号 |
| 固定翼物理 | 空中固定翼飞行 | 鹈鹕号 |
| 幽灵物理 | 地面悬浮 / 反重力 | 幽灵号 |

> 物理类型的具体细分与建模方式**待设计 / 待决策**。

### 2.1 多物理载具

一个载具可以包含**多种物理**，并在运行中切换：

- 示例：鹈鹕号的**垂直起降（VTOL）模式**可在**直升机物理**与**固定翼物理**之间切换。

## 3. 载具框架设计方向

> 待设计：以下为方向性规划，随开发阶段落地。

- **物理类型抽象**：以物理类型决定行为差异（移动约束、重力处理、转向、抓地等）；
- **载具实体基类**：统一的生成、驾驶/座位、乘客交互、碰撞、销毁生命周期；
- **注册体系**：沿用 NeoForge `DeferredRegister`（实体、物品等）；
- **客户端渲染**：模型加载与绑定、第一/第三人称驾驶摄像机；
  - **待决策**：HUD（速度 / 海拔等）方案。

## 4. 内容包加载机制

> 已落地 S1-2 框架（通用载具实体 `vehicle_wheel` + 包加载）。载具数值属性（质量/速度/可靠度等）与第三方包 `assets/` 资源加载仍**待设计**。

### 4.1 设计目标

- 载具以"内容包"形式提供，玩家/第三方可添加，无需修改模组代码；
- 框架提供加载、注册与资源定位能力，内容包提供定义与资源。

### 4.2 内容包结构（已实现）

包加载由配置 `custom_pack` 登记包名（默认 `["default_vehicle"]`，内置包）。玩家包放在固定目录 `config/haloomnimotive/packs/<包名>/`；`default_vehicle` 内置在模组 jar 的 `packs/default_vehicle/`（同格式，默认已登记）。**后列包覆盖前列**的同 id 定义。

```
<pack>/
├── info                        # 包元信息：{name, version, author, description}
└── data/
    ├── base/<id>.json          # 底盘规格：外观 + 属性(mass/health/reliability/turning radius/
    │                           #   engine efficiency/high-speed steering lock/physics) + 配件目录(attachments)
    │                           #   + 配方(recipe) + 座位(passenger，可选，缺省回退单驾驶座)
    └── attachments/<part>/<id>.json  # 配件：{id, tag, model?, texture?, bones[], mirrorBones[], mass, health,
                                      #   reliability, tank size, 及按类型的物理字段（轮胎/引擎/悬挂）}
```

解析链：实体 NBT `vehicle` + `parts`（`{partType: id}`）→ `PackManager.resolve(vehicleId, parts)` → 底盘 + 已装配配件 → 最终属性（质量/生命/可靠度/转向半径/引擎曲线/抓地极限等）与渲染绑定。完整格式见 [m12datasample.md](m12datasample.md) / [attachmentsdatasample.md](attachmentsdatasample.md)；物理见 [new-physics.md](new-physics.md)。

底盘 `data/base/<id>.json` 决定主模型（GeckoLib GeoModel）与**物理门控**（`physics:"vehicle_wheel"` 才跑轮胎物理）；`attachments` 目录定义各配件标签的骨绑定（含轮子 6 骨转向）、外观覆盖、可见性与不兼容。已装配配件由 `VehiclePartLayer` 按其绑定骨渲染独立 geo 模型；`visibility:false` 不渲染配件模型（底盘骨作外观覆盖）。无底盘的 vehicle_wheel → 静态占位符（占位模型、无物理）。

资源路径用标准 ResourceLocation（如 `default_vehicle:geo/m12.geo.json`）。**内置 default_vehicle 的模型/贴图资产位于 mod 内置 `assets/default_vehicle/` 命名空间**（mod 自带资源包恒定加载，保证可用，与 HUD 贴图同机制）；包文件夹只保留 `info` + `data` 定义。首次启动 `PackManager.ensureBundledPacksOnDisk` 把 `info`+`data` 拷贝到 `config/haloomnimotive/packs/<name>/`（定义可编辑、与玩家包一致）。**第三方玩家包**若自带资产，用 `<pack>/assets/` 文件夹（`HaloOmniMotiveClient.onAddPackFinders` 的 `RepositorySource` + `PathPackResources` 注册为客户端资源包，需 `pack.mcmeta`）。GeckoLib 在资源重载时按命名空间烘焙 `geo/` 资源。

### 4.3 待设计 / 待决策项

- [ ] 载具定义 JSON Schema 的数值属性（质量、速度、可靠度等——S1-3 改装系统）
- [ ] 缺失资源 / 格式错误时的降级与报错策略（当前缺失外观会 warn + 占位）
- [ ] 是否支持运行时热加载（TACZ 相关机制参考）
