# Halo OmniMotive 架构设计

本文档说明模组的整体架构：拓展包平台机制、载具物理类型系统、多物理载具，以及载具框架与内容包加载的设计方向。**标注「待设计 / 待决策」的内容尚未定稿。**

## 1. 平台 + 拓展包架构

- **模组本身只用于实现拓展包机制**——是承载拓展包的平台，不负责具体载具内容；
- 具体载具由**拓展包（内容包）**提供，第三方可自由添加新载具，**无需修改模组代码**（对标 TACZ）；
- 模组自带一个**默认包：Halo 系列载具包**，内容从 halovehicle 移植。

## 2. 载具物理类型系统

载具通过**物理类型**定义其运动行为。当前规划 5 种物理类型：

| 物理类型 | 说明 | 默认包载具 | 状态 |
| --- | --- | --- | --- |
| 轮胎物理 `vehicle_wheel` | 陆地轮式行驶 | 疣猪号、猫鼬号 | **已实现**（[new-physics.md](new-physics.md) / [powertrain.md](powertrain.md)） |
| 履带物理 `vehicle_track` | 陆地履带行驶（差速转向） | 天蝎号（`m808`） | **已实现**（[new-physics.md](new-physics.md) §11） |
| 直升机物理 | 空中旋翼飞行 | 猎鹰号 | 未实现 |
| 固定翼物理 | 空中固定翼飞行 | 鹈鹕号 | 未实现 |
| 幽灵物理 | 地面悬浮 / 反重力 | 幽灵号 | 未实现 |

> 底盘用 `"physics": "<类型>"` 做**物理门控**（当前认 `"vehicle_wheel"` 与 `"vehicle_track"`，其它值会走静态占位符）。两种物理都在同一个 `VehicleWheelEntity` 里，按类型分支驱动模型；其余物理类型的建模方式**待设计**。

### 2.1 多物理载具

一个载具可以包含**多种物理**，并在运行中切换：

- 示例：鹈鹕号的**垂直起降（VTOL）模式**可在**直升机物理**与**固定翼物理**之间切换。

## 3. 载具框架（已实现）

- **物理类型抽象**：底盘 `physics` 字段决定行为差异，已落地 `vehicle_wheel`（轮式）与 `vehicle_track`（履带，差速转向）；
- **载具实体**：`VehicleWheelEntity` —— 生成 / 座位与乘客 / 碰撞与破坏 / 载具血量与可靠度 / 客户端预测；
- **注册体系**：NeoForge `DeferredRegister`（物品 / 方块 / 方块实体 / 实体 / 菜单 / 创造标签 / 伤害类型 / 网络包）；
- **客户端渲染**：底盘 GeoModel + 按配件绑定骨渲染独立 geo 模型（`VehiclePartLayer`）、炮塔动画、第一/第三人称驾驶摄像机（含座位锚点与炮手视角）；
- **HUD**：驾驶 HUD（速度/转速表盘、生命值、侧向 G、挡位）与炮手准心（含开火热度着色）。实现见 [HaloOmniMotiveClient.java](../src/main/java/com/cmhh/haloomnimotive/HaloOmniMotiveClient.java) 的 `onRenderGui`。
- **引擎音效（已实现）**：引擎配件 `sound` 对象（`file` 声音目录 + `volume` 总增益 + `idle` + `1`…`N` + `redline` 的循环层，层位**以怠速为 0、红线为 1 并自动平分**，另有可选的 `start`/`shift` 一次性音效；**引擎只在驾驶位有玩家时运转**）→ 包内 `assets/<ns>/sounds/<目录>/` 的循环层，按转速交叉淡入淡出 + 载荷/怠速抖动/距离淡出。**零注册**（重写 `SoundInstance.resolve()` 绕过 `sounds.json`），因此第三方包与内置包同一套机制。见 [engine-sound.md](engine-sound.md)。

## 4. 内容包加载机制（已实现）

> 通用载具实体 `vehicle_wheel` + 包加载、载具数值属性（质量/速度/可靠度/动力总成等）、第三方包 `assets/` 资源加载**均已落地**。

### 4.1 设计目标

- 载具以"内容包"形式提供，玩家/第三方可添加，无需修改模组代码；
- 框架提供加载、注册与资源定位能力，内容包提供定义与资源。

### 4.2 内容包结构（已实现）

包加载由配置 `CUSTOM_PACKS` 登记包名（默认 `["default_vehicle"]`，内置包）。玩家包放在固定目录 `config/haloomnimotive/packs/<包名>/`；`default_vehicle` 内置在模组 jar 的 `packs/default_vehicle/`（同格式，默认已登记）。**后列包覆盖前列**的同 id 定义。

```
<pack>/
├── info                        # 包元信息：{name, version, author, description}
├── pack.mcmeta                 # 资源包元数据（标准位置：包根目录；旧包放在 assets/pack.mcmeta 仍兼容）
├── data/
│   ├── base/<id>.json          # 底盘规格：外观 + 属性(mass/health/reliability/turning radius/
│   │                           #   tank size/engine efficiency/high-speed steering lock/physics)
│   │                           #   + 履带几何(track locators / dual-flow transmission，可选)
│   │                           #   + 配件目录(attachments) + 配方(recipe) + 座位(passenger，可选)
│   │                           #   + 车灯屏幕辉光(light_bloom，可选；见 m12datasample.md)
│   └── attachments/<part>/<id>.json  # 配件：{id, tag, model?, texture?, bones[], mirrorBones[], mass, health,
│                                     #   reliability, tank size, 及按类型的物理字段}
│                                     #   类型目录现有：wheel / track / engine / transmission / turbocharger /
│                                     #   suspension / front bumper / rear bumper / fuel tank /
│                                     #   other(电子设备/座位) / turret / weapon
└── assets/<ns>/                # 本包的模型 / 贴图 / 动画 / 配件本地化
    ├── geo/…  textures/…  animations/…
    └── lang/part/<id>.json     # 配件显示名 {zh_cn, en_us}
```

解析链：实体 NBT `vehicle` + `parts`（新键为槽位 tag，旧 `{partType: id}` 仍按 id 回退，避免同 partType 武器互相覆盖）→ `PackManager.resolve(vehicleId, parts)` → 底盘 + 已装配配件树（底盘槽位 -> 炮塔底座 -> 武器）→ 最终属性（质量/生命/可靠度/转向半径/抓地极限/**动力总成**等）、渲染绑定与 `WeaponMount`。完整格式见 [m12datasample.md](m12datasample.md) / [attachmentsdatasample.md](attachmentsdatasample.md)；物理见 [new-physics.md](new-physics.md)，动力总成见 [powertrain.md](powertrain.md)。

**动力总成的聚合规则**：引擎配件提供扭矩曲线、变速箱配件提供齿比、涡轮配件提供增压；**必须同时装到引擎与变速箱**，`resolve` 才会组装出一个 `Powertrain`，否则回退到引擎的 `acceleration phase` 曲线。轮胎的 `wheel radius` 也参与其中。

底盘 `data/base/<id>.json` 决定主模型（GeckoLib GeoModel）与**物理门控**（`physics:"vehicle_wheel"` 才跑轮胎物理）；`attachments` 目录定义一级配件标签的骨绑定（含轮子 6 骨转向）、外观覆盖、可见性与不兼容。配件自身还可以带 `attachments` 子目录（炮塔底座的 "medium weapon"），所以目录是一棵树：**设计台的槽位跟着树展开**，选中底座后才出现武器子槽。已装配配件由 `VehiclePartLayer` 按其绑定骨渲染独立 geo 模型；子配件渲染在**父配件模型的骨**上（武器画在底座的 barrel 骨上，继承底座的 yaw 后再加 pitch）。`visibility:false` 不渲染配件模型（底盘骨作外观覆盖，引擎/变速箱/涡轮这类内部件就是这样）。无底盘的 vehicle_wheel → 静态占位符（占位模型、无物理）。

资源路径用标准 ResourceLocation（如 `default_vehicle:geo/m12.geo.json`）。**内置包的模型/贴图资产随包放在 `<pack>/assets/<ns>/`**，由 `HaloOmniMotiveClient.onAddPackFinders` 以**包根目录**为资源根注册为客户端资源包（标准位置 `<pack>/pack.mcmeta`；旧包的 `<pack>/assets/pack.mcmeta` 仍兼容）——所以内置包与第三方玩家包的资产机制是同一套。首次启动 `PackManager.ensureBundledPacksOnDisk` 把内置包的 `info` + `pack.mcmeta` + `data` + `assets` 同步到 `config/haloomnimotive/packs/<name>/`（**内容有差异就覆盖**，所以改了源文件重启即生效；定义因此可以直接在磁盘上改）。GeckoLib 在资源重载时按命名空间烘焙 `geo/` 资源。

### 4.3 待设计 / 待决策项

- [x] 载具定义格式与数值属性 —— 已落地（[m12datasample.md](m12datasample.md) / [attachmentsdatasample.md](attachmentsdatasample.md)）
- [x] 第三方包自带资产的加载 —— 与内置包同一套（`<pack>/assets/` + 包根 `pack.mcmeta`；旧布局兼容）
- [ ] 缺失资源 / 格式错误时的降级与报错策略（当前缺失外观会 warn + 占位；坏数据会记错误并回退）
- [ ] 是否支持运行时热加载（TACZ 相关机制参考）—— 目前需重启
