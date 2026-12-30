# Halo OmniMotive 新手指南（全面导读）

> 面向第一次接触本项目的读者（含完全没写过 Minecraft 模组的开发新手）。目标是让你读完能**看懂任意一个文件在干什么、数据从哪来到哪去、改哪里能做出什么效果**。读完本文后，再按需深入各专题文档（见 §12 文档地图）。
>
> 建议边读边对照仓库实际文件路径。所有 `src/...`、`docs/...` 路径均为相对仓库根目录。

> **更新（2026-12-27）**：接地运动已改为刚体 + 逐接地点摩擦（[new-physics.md](new-physics.md) §14）。本文中如仍有“`maximum lateral g` 是抓地/甩尾阈值”“纵向附着上限 = maximum lateral g”“applyTractionLimit”等旧速度状态机口径，均以 §14 为准。现行：**轮式轮胎用摩擦椭圆**（横向半轴=`lateral friction`、纵向半轴=`longitudinal friction`；现有数据横向约大23–25%；归一化半径>1同比例缩；手刹锁死也沿滑移方向取椭圆）；**履带保留独立纵/横上限**（纵>横，供差速原地转）。4WS 前轮满舵=`atan((wheelbase/turning radius)/1.3)`、后轮反向=`atan(0.3×tan前轮)`（m12 前24.0°/后7.6°，保持数据 `turning radius` 8m）。

---

## 1. 这是什么项目

一句话：**一个 NeoForge 1.21.1 的「载具模组平台」**——模组本体只实现拓展包机制，具体载具（Halo 疣猪号 M12 等）由**内容包（content pack）**提供，包定义放在 JSON 里、无需改 Java 代码即可加车。

技术栈速览：

| 项 | 值 |
| --- | --- |
| Minecraft / NeoForge | 1.21.1 / 21.1.248（Mojang 官方映射，无混淆） |
| Java | 21 |
| 构建 | Gradle + ModDevGradle 2.0.144 |
| 动画 | GeckoLib 4.8.1（前置依赖，模型/方块实体/载具都走它） |
| Mod ID / 包名 | `haloomnimotive` / `com.cmhh.haloomnimotive` |

玩法链路（从“设计”到“开上街”）：
**设计台**（选底盘+改装 → 生成**蓝图**）→ **车床**（手持已写蓝图 + 材料 → 直接产出绑定该设计的**车钥匙**）→ **车钥匙右键地面** → 召唤载具实体 → 右键上车驾驶（W/A/S/D、空格手刹、甩尾、X 换座、J 下车）。

---

## 2. 目录逐层讲解

### 2.1 仓库根

| 路径 | 作用 |
| --- | --- |
| `gradle.properties` | 版本 / modid / 包名 / 协议 / GeckoLib 版本等元数据 |
| `build.gradle` | 构建：ModDevGradle、GeckoLib 仓库+依赖、**Mixin 编译依赖**、运行任务、模板展开 |
| `settings.gradle` | Gradle 工程设置 |
| `src/main/` | Java 源码 + 资源 |
| `run/` | **运行时工作目录**：游戏存档、以及 `run/config/haloomnimotive/packs/` 里的包磁盘副本（见 §6.3） |
| `docs/` | 全部文档（本文所属） |
| `build/libs/*.jar` | 构建产物 |

### 2.2 Java 源码：`src/main/java/com/cmhh/haloomnimotive/`

| 路径 | 职责（一句话） |
| --- | --- |
| `HaloOmniMotive.java` | **主类 `@Mod`**：所有 `DeferredRegister`（物品/方块/方块实体/实体/菜单/创造标签）、网络 payload 注册、commonSetup |
| `HaloOmniMotiveClient.java` | **客户端主类**：渲染器注册、按键（J 下车 / X 换座）、司机 HUD、跟随镜头/FOV/受击镜头、第一人称 advanced 锚点、设计台与车床 GUI 注册、把内容包 `assets/` 注册为资源包 |
| `Config.java` | 内容包配置 `custom_pack`（默认 `["default_vehicle"]`） |
| `block/` | 方块：`DesignDeskBlock`（设计台）、`LatheBlock`（车床）、`MultiBlockHorizontalBlock`（多格结构基类）、`CollisionFillerBlock`（隐形填充格） |
| `block/entity/` | `DesignDeskBlockEntity`、`LatheBlockEntity`（GeckoLib 动画方块实体）及其 `client/` 模型/渲染器 |
| `command/` | `VehicleCommands`：`/haloomi test [引擎] [变速箱] [涡轮]` 生成一辆已装配的 m12、`/haloomi track` 生成 m808（履带）、`/haloomi fire` 试射 |
| `entity/` | `VehicleWheelEntity`：**通用轮式载具实体**（外观/物理/座位/乘客全在此） |
| `entity/client/` | `VehicleWheelRenderer`（旋转 yaw+pitch/roll）、`VehicleWheelModel`（选底座模型+动画）、`VehiclePartLayer`（按绑定骨渲染配件外观，含轮胎镜像） |
| `item/` | `CarKeyItem`（车钥匙：收车/召唤）、`BlueprintItem`（蓝图：存设计）及其 `client/` 物品模型等 |
| `menu/` | `DesignDeskMenu`、`LatheMenu`（服务端容器）及其 `client/` GUI |
| `menu/client/` | **设计台 GUI**：`DesignDeskScreen`（720×405 自适应页签式菜单）+ 保留但已不用的 3D 视口 `GuiViewport`/`ModelViewport`/`VehicleViewport`；`LatheScreen` |
| `mixin/` | **Camera Mixin**：第三人称 advanced 追尾相机（配合 `haloomnimotive.mixins.json` 资源） |
| `network/` | 自定义 payload（见 §9）：`DismountVehiclePayload`、`SwitchSeatPayload`、`GenerateBlueprintPayload`、`CreateVehiclePayload`、`LatheRequestPayload`、`LatheCountsPayload`、`DesignDeskHintPayload` |
| `pack/` | `PackManager`：内容包扫描/解析/解析为 `ResolvedVehicle` |
| `pack/model/` | 数据模型：底盘/配件/座位 `BaseVehicleData`、`AttachmentDef`、`PartAppearance`、`ResolvedVehicle`、`SeatDef`、`AttachmentBinding`、`PackInfo`；物理曲线 `AccelPhase`（回退）、`StabilityNode`；**动力总成** `EngineCurve`、`TorqueNode`、`Gearbox`、`TurboSpec`、`Powertrain`；武器 `WeaponDef`、`ExplosionDef`、`TurretView`、`TurretTraverse` |

### 2.3 资源 `src/main/resources/`

| 路径 | 内容 |
| --- | --- |
| `assets/haloomnimotive/` | 模组自带资源：`lang/`（en_us / zh_cn / ar_sa / fr_fr / ru_ru / es_es）、`geo/`、`textures/`（`entity/` 载具、`gui/` 设计台按钮、`hud/` 速度/血条/G 表、`attachment/` 列表图标）、`models/`、`blockstates/`、`animations/` |
| `packs/default_vehicle/assets/default_vehicle/` | **内置内容包命名空间**：m12 的 `geo/m12.geo.json`、`geo/appearance/*.json`（轮/炮塔/额外座位等配件）、贴图、动画、`lang/part/*.json`（配件显示名）。**包的资产随包存放**，不再放在模组自带的 `assets/` 下 |
| `packs/default_vehicle/` | **内置包**：`info` + `pack.mcmeta` + `data/**`（底盘/配件定义）+ `assets/**`（模型贴图动画） |
| `data/haloomnimotive/` | 模组本体数据：`recipe/`（弹药物品配方）、`damage_type/` |
| `haloomnimotive.mixins.json` | Mixin 配置（`client:["CameraMixin"]`） |
| `templates/META-INF/neoforge.mods.toml` | 模组元数据**模板**：`${mod_id}` 等变量由 Gradle 展开，含 `[[mixins]] config=` 与依赖声明 |

> 关键理解：**包名与资源命名空间是两个东西**，虽然内置包里它们恰好同名。`default_vehicle:geo/m12.geo.json` 里的 `default_vehicle` 是**资源命名空间**（对应包内的 `assets/default_vehicle/`）；`default_vehicle` 作为**包名**则指 `packs/default_vehicle/` 这个目录。

---

## 3. NeoForge 基础概念（够用版）

- **`@Mod(modid)`**：模组入口；构造器参数由加载器注入（`IEventBus`、`ModContainer`）。
- **`DeferredRegister`**：惰性注册器。`HaloOmniMotive` 里用 `ITEMS/BLOCKS/BLOCK_ENTITY_TYPES/ENTITY_TYPES/MENUS/CREATIVE_TABS` 注册一切，**构造器里必须 `xxx.register(modEventBus)`**。
- **事件总线**：`modEventBus`（注册/生命周期）与 `NeoForge.EVENT_BUS`（游戏内事件，如 `RegisterCommandsEvent`）。客户端用 `@EventBusSubscriber(modid, dist=CLIENT)` 监听游戏总线（HUD、按键、镜头事件）。
- **数据组件（DataComponents）**：1.21 把物品 NBT 换成组件。蓝图/车钥匙的数据存在 `DataComponents.CUSTOM_DATA` 的 CompoundTag 里（键 `vehicle` / `parts`），见 `BlueprintItem`/`CarKeyItem`。
- **自定义网络（CustomPacketPayload）**：注册于 `registerPayloads`，`playToServer`/`playToClient`。客户端→服务端发操作请求（下车/换座/生成/造车），服务端权威处理；服务端→客户端发提示。
- **GeckoLib**：用 `.geo.json`（Blockbench）+ 动画文件；实体实现 `GeoEntity`，方块实体实现 `GeoBlockEntity`。
- **Mixin**：本工程只有一处（`mixin/CameraMixin`，改 `Camera`）。NeoForge 运行时即 Mojang 映射、无需 refmap，所以**只编译注解、不跑注解处理器**（见 `build.gradle` 注释）。

---

## 4. 一条主数据流：从 JSON 到开上街

### 4.1 内容包加载 → 数据模型

1. `Config.custom_pack` 列出要加载的包名（`default_vehicle`）。
2. `PackManager.init()`（懒加载，首次调用时触发）：读**内置（classpath）包**再读**磁盘包**（`config/haloomnimotive/packs/<包名>`），磁盘覆盖同名定义 → 玩家可改包定义。
3. 每个 `data/base/<id>.json` → `parseBaseFile` → **`BaseVehicleData`**；每个 `data/attachments/<partType>/<id>.json` → `parseAttachmentFile` → **`PartAppearance`**。
4. 实体需要时调 `PackManager.resolve(vehicleId, parts)`（`parts` 的键优先是**槽位 tag**，如 `"heavy weapon": "m808can"`；也兼容旧的 `{partType: id}`，找不到 partType 时按 id 回退）→ 聚合底盘+配件 → **`ResolvedVehicle`**（质量/血量/抓地/座位/**动力总成**等最终值）。解析结果在实体里缓存（`resolveVehicle()`，id/parts 变了才重算）。
   - 动力总成在这里组装：引擎的 `engine` 扭矩曲线 + 变速箱的 `gearbox` 齿比 + 涡轮的 `turbo` + 轮胎的 `wheel radius` + 底盘的 `engine efficiency` → 一个 `Powertrain`；**缺引擎或变速箱就不组装**，回退到 `AccelPhase`。

### 4.2 游戏内物件是怎么“带配置”的

| 物件 | 存的配置 | 生成方式 |
| --- | --- | --- |
| 蓝图 `blue_print` | `{vehicle, parts}` 写入物品 `CUSTOM_DATA` | 设计台点“生成设计”把设计覆写进手持蓝图（服务端 `GenerateBlueprintPayload`） |
| 车钥匙 `carkey` | 同形状 `{vehicle, parts}` | 车床“确认载具”（`CreateVehiclePayload`）：校验手持已写蓝图 + 材料（含钥匙配方 1 红石中继器 + 1 铁锭）→ 直接生成绑定该设计的钥匙；或右键已配置载具“收车” |
| 载具实体 `vehicle_wheel` | 实体同步字段 `VEHICLE`（底盘 id）+ `PARTS`（CompoundTag） | 车钥匙右键地面 / `/haloomi test` / CarKeyItem 召唤 |
| 外观渲染 | 实体拿到 id/parts → `resolveVehicle()` → GeckoLib 底座模型 + 配件层 | `VehicleWheelModel`/`VehiclePartLayer` 每帧烘焙 |

### 4.3 完整一段：“设计 → 钥匙 → 驾驶”

1. **设计台**：手持蓝图右键 `design_desk`（没蓝图会提示“需要蓝图”）。GUI 里选底盘 → 逐个配件标签选配件 → 点“生成设计”把 `{vehicle, parts}` 写进蓝图。
2. **车床**：手持**已写蓝图**右键 `lathe`（车床只认已写蓝图）。页签列出底盘 / 各配件 / 车钥匙的配方；材料统计玩家背包 + 车床相邻存储方块。全部满足后出现“确认载具”页，点击 → 服务端扣材料（含钥匙配方 1 红石中继器 + 1 铁锭）并**直接给玩家一把绑定该设计的车钥匙**（不再需要空白钥匙）→ 关闭 GUI。
3. **召唤**：手持已绑钥匙右键地面 → 生成一辆按 `{vehicle, parts}` 配置的 `vehicle_wheel`（钥匙清空）。
4. **驾驶**：右键上车（首位是司机）；W 加速/S 刹车倒车/A/D 转向；**按住空格手刹**（切断动力、引擎怠速、**全部轮胎抱死成滑动摩擦**——直线滑停、拉手刹时 A/D 不再能控制方向、坡道保持更强）；**按住 Shift 定速辅助**（不碰 W/S 时把油门踩到"刚好维持当前车速"的位置并停住；速度数字两侧显示 `-`）；**侧翻（探测面为前/右/后/左四个侧面之一）时引擎运行并按住 W 油门会自动回正**（车顶倒扣不触发，仍需右键 winch）；第三人称看车、第一人称 advanced 视野；X 换座；长按 J 3 秒下车。
5. **收车**：用空白钥匙右键车 → 记下车+parts 并消失（钥匙变已绑）。

---

## 5. 内容包 JSON 完整字段

> 完整带注释示例见 **[m12datasample.md](m12datasample.md)**（底盘/座位）与 **[attachmentsdatasample.md](attachmentsdatasample.md)**（配件）。以下为速查。

### 5.1 命名铁律

**所有 JSON 键全小写**、多词用空格（`turning radius`、`engine efficiency`、`yaw max`），**不允许出现大写**（见 [design.md](design.md) §1）。

### 5.2 底盘 `data/base/<id>.json`

```jsonc
{
  "id": "m12",
  "model": "default_vehicle:geo/m12.geo.json",   // GeckoLib 底座模型
  "texture": "default_vehicle:textures/entity/m12.png",
  "animation": "default_vehicle:animations/m12.animation.json",
  "icon": "default_vehicle:textures/hud/m12.png",  // 设计台底盘卡片 + 右上角已选图标（约定 118×66、透明背景）
  "mass": 2345,        // 底盘基础质量（最终 = 底盘 + 配件 × number）
  "health": 100,
  "reliability": 0.5,  // 伤害减免率（0..1，可负）
  "physics": "vehicle_wheel",   // 决定用哪套物理：vehicle_wheel（轮式）/ vehicle_track（履带，见 new-physics.md §11）
  "turning radius": 8, // 转向半径（基础）
  "tank size": 1000,
  "engine efficiency": 1,   // 传动效率：只乘在轮上力上（不封顶极速）
  "breaking efficiency": 1, // 制动效率（可选）：乘在自然滑行减速与刹车上（含手刹/倒车刹停）
  "air resistance": 1,      // 空气阻力乘率（可选，默认 1，≥0）：乘在"腾空时速度衰减率"上（1=与地面松油门同速率，2=两倍，0.5=一半）
  "roll": { "angle per g": 6, "locators": [[-1.345,0,2.315],[1.345,0,2.315],[-1.345,0,-2.315],[1.345,0,-2.315]], "height": 2, "mass center": [0,1,0], "center": [0,1,0] }, // 可选：G 力倾斜比例 + 翻滚盒子（4 个定位点 + height = 长方体，见 m12datasample.md）
  "attachments": { ... },   // 配件标签目录（见下）
  "default appearance": ["base","decal"],  // 默认显示的骨
  "recipe": ["minecraft:iron_block 3", ...],   // 底盘制作材料
  "passenger": [ ... ]       // 座位数组（见 5.4）
}
```

`attachments` 里每个键是一个**配件标签**（如 `"medium wheel"`、`"car engine"`、`"transmission"`、`"turbocharger"`、`"vertical turret"`）。可含：
- `bone`：字符串 = 配件外观绑定的骨；或对象 = 轮子 6 骨（`left/right front steering wheel` 前转向轮、`left/right rear steering wheel` 后转向轮、`left/right wheel` 普通轮）。每个槽位的值可以是一个骨骼名，也可以是**骨骼名数组**（履带每条侧绑全部负重轮）。
- `appearance cover`：恒显示的覆盖骨（配合 `visibility:false` 做“配件不渲染但骨显示”）。
- `visibility`：配件外观是否渲染（无 bone 默认 false）。
- `incompatible`: 不兼容的**标签**列表。
- `nonessential`：是否非必需（设计台缺它不标红）。
- `number`：数量（算质量/配方倍数，轮胎=4）。

### 5.3 配件 `data/attachments/<partType>/<id>.json`

```jsonc
{
  "id": "wheel_offroad",
  "tag": "medium wheel",   // 必须能对上底盘 attachments 里的标签
  "model": "default_vehicle:geo/appearance/wheel_offroad.json",  // 可选
  "texture": "...", "animation": "...",
  "mass": 30, "health": 0, "reliability": 0,
  // --- 按配件类型出现的物理字段（一个配件通常只带其中一组）---
  "lateral friction": 1.0,       // 轮胎：摩擦椭圆横向半轴（通常略大于纵向；旧 maximum lateral g 已删除）
  "longitudinal friction": 0.8,  // 轮胎：纵向半轴（默认 0.8×横向）
  "overcoming heights": 2,      // 轮胎：maxUpStep 爬坡高度
  "wheel radius": 0.35,         // 轮胎：滚动半径（米）→ 参与齿比，换轮胎会改变极速
  "engine": { "idle rpm":800, "redline":7000, "torque":[...] },   // 引擎：转速→扭矩(N·m) 曲线
  "acceleration phase": [ {"speed":0,"acceleration":7.5} ],       // 引擎：**无变速箱时的回退曲线**
  "fuel": "gasoline", "max fuel consumption": 0.017,              // 引擎燃料
  "gearbox": { "gears":[...], "final drive":6.19, "reverse ratio":-4.8, "shift time":4 }, // 变速箱
  "turbo": { "boost":0.45, "spin up ratio":0.42, "full boost ratio":0.75, "lag":0.4, "dump lag":0.12, "coast":1.6, "shift drop":0.45 }, // 强制进气（起压/满压是红线比例；lag = 建压、dump lag = 松油门/断扭泄压；lag 0 = 无迟滞，即机械增压）
  "turning radius multiplier": 1.0, "high-speed steering lock": {...}, // 悬挂
  "electronic stability": [...],  // 电子设备：甩尾稳定性曲线；装有它时 TC 会在打滑时轻微削发动机输出（最多15%）
  "weapon": [...], "view": {...}, "muzzle": {...}, "crosshair": "...", // 炮塔
  "tank size": ..., "bones": [...], "mirrorBones": [...], "recipe": [...]
}
```

- 字段语义与物理解释见 [new-physics.md](new-physics.md)（整车物理）与 **[powertrain.md](powertrain.md)**（引擎/变速箱/涡轮）。
- **动力链拆成三个配件**：引擎（扭矩曲线）+ 变速箱（齿比与换挡）+ 涡轮（增压）。**引擎与变速箱必须同时装备**才会走扭矩模型，否则回退到 `acceleration phase` 曲线；换挡转速由引擎的功率峰值自动推导，数据里不填。
- 逐字段注释版见 **[attachmentsdatasample.md](attachmentsdatasample.md)** —— 写配件 JSON 时以它为准。

### 5.4 座位 `passenger[]`（重点，近年新增）

每个元素是一个座位：

```jsonc
{
  "position": [0.5, 1.0, 0.0],   // 相对载具原点的本地偏移（格，+z 车头，+x 渲染后为左侧/驾驶侧）
  "is driver": true,             // 驾驶座（须为第一个可用座；坐它的人 = 操控者）
  "incompatible": ["vertical turret"],     // 装了这些标签的配件 → 该座失效
  "prerequisites": ["rear bumper"],        // 未装齐这些标签 → 该座不可用
  "yaw min": 90, "yaw max": -90,           // 可选：该座骑手视线钳到该弧；max<min = 后半圈
  "advanced first-person": true,           // 可选：第一人称绑到车体（旧名 "use advanced first-person" 仍兼容）
  "advanced first-person offset": { "position": [0.3,2.0,0.3], "bone": "base" },
  "advanced third-person": true,           // 可选：第三人称背面用追尾相机
  "advanced third-person offset": { "anchor": [0,2,0], "distance": 4, "bone": "base" },
  "vision": { "default": "TP", "smooth time": 0.5 }   // 可选：上车自动切视角（"TP"/"FP"），平滑秒数；下车恢复原视角
}
```

运行行为（详见 [VehicleWheelEntity.java](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java) 的 riding 段）：
- 载客上限 = 可用座位数（没被 incompatible 排除且满足 prerequisites）。
- 骑手与座位**按身份绑定**（服务端 `SEATS` 映射：座位序号 → 乘客 UUID，同步给客户端），**不是按列表顺序**——司机下车后乘客不自动接管。
- **X** 换到下一个空闲座位（司机座空闲时乘客可换入=接管驾驶）。
- **按住空格** = 手刹：切断动力、引擎回怠速、**四轮全部抱死**为滑动摩擦（不再是后轮单独抱死）；拉手刹时不能靠转向控制方向（详见 [new-physics.md](new-physics.md) §9）。
- 长按 **J** 3 秒下车（Shift 下车对全员屏蔽）。
- 座位能限制视线（`yaw min/max`），能定义 advanced 第一/第三人称相机。

---

## 6. 载具实体：`VehicleWheelEntity` 内部

> 这是全项目最大的类，读它时按区块读。详细物理见 [new-physics.md](new-physics.md) 与 [powertrain.md](powertrain.md)，动画见 [m12-animation.md](m12-animation.md)。（`physics.md` 是已归档的 S1-2 早期版。）

### 6.1 三类职责

1. **外观来源**：`getModelLocation/getTextureLocation/getAnimationLocation` 由 `resolveVehicle()` 的底座决定；`VehicleWheelModel` 负责底座，`VehiclePartLayer` 负责配件（含轮胎镜像与转向骨）。
2. **同步（SynchedEntityData）**：`VEHICLE`(id 字符串)、`PARTS`(配件 CompoundTag)、`SPEED/STEER/LAT_G/LONG_G/REVERSING/HEALTH`(给远端做车轮/仪表动画)、`SEATS`(座位绑定)。
3. **行为**：骑乘（§6.2）、物理（§6.3）、客户端动画（§6.4）。

### 6.2 骑乘 / 座位 / 相机（本节对应你最近在调的东西）

- **上车**：`interact()`——服务端、车有物理、有空座、不潜行 → `startRiding`。`canAddPassenger` 用 `hasFreeSeat()`。
- **座位绑定**：`addPassenger`（服务端）把新骑手绑到最低空座；`removePassenger` 清绑定；服务端每 tick `reconcileSeatBindings()` 自愈（补绑/清残留）。绑定存同步字段 `SEATS`（key=座位下标、value=乘客 UUID）。
- **落座位置**：`getPassengerAttachmentPoint` 按绑定的座位局部偏移 + 车 yaw 旋转（`new Vec3(...).yRot(-getYRot·π/180)`）。
- **操控者**：`getControllingPassenger()` = **坐在 is-driver 座位上的骑手**（司机座空了就无人驾驶，不自动顶替）。
- **换座**：客户端 **X** → `SwitchSeatPayload` → 服务端 `switchToNextFreeSeat`（当前座向后找下一个空座）。
- **下车**：**J**（3 秒）→ `DismountVehiclePayload` → `stopRiding`。`removePassenger` 屏蔽 Shift 下车（司机防误下）。
- **yaw 限制**：`seatRestrictsYaw`/`clampRiderYaw`；服务端每 tick `clampRiderYaws`，客户端（乘客分支）也钳制——双方一致。
- **advanced 相机**：
  - 第一人称：客户端把本地玩家脚位设到座位 `advanced first-person offset`（让眼落在该点），`onComputeCameraAngles` 事件给第一人称加车体 pitch/roll 倾斜。
  - 第三人称背面：**Camera Mixin** 在 `Camera.setup` TAIL 把相机放到 `anchor`（旋转中心）+ `distance` 处、并随车体 pitch/roll 倾斜（`TP_TILT_PITCH/ROLL`，默认 -1/+1，方向反了可翻）。

### 6.3 物理（服务端权威 + 司机客户端预测）

- 输入读 `getControllingPassenger()` 的 `zza`(W/S)/`xxa`(A/D)/`jumping`(空格手刹；原版跳跃标志，已随玩家输入包同步)。物理常量在类顶（`ACCEL/BRAKE…`），**受质量缩放**（`massScaled`：越重加速/刹车/甩尾转向越弱）。
- `runPhysicsAndMove`（tick）编排：`updatePhysics` 内分块（转向、抓地/甩尾状态机、纵向加减速、横向、重建速度、恢复、贴墙、G 力）→ 重力/移动/碰撞 → 特效（甩尾烟、碰撞火花、受损烟、扬尘）。
- 司机客户端本地跑同一套（prediction），远端跟服务端 sync（`lerpTo`/`tickLerp` 平滑）。
- 转向半径/抓地极限/极速等来自 `ResolvedVehicle`（数据驱动）。

### 6.4 客户端视觉

- 轮胎自转（速度→`wheelAngle`）、前轮转向角、地形+G 力带来的车身 pitch/roll（`updateVisualTilt` 四轮向下射线）。司机 HUD（速度表/血条/G 表/档位）只有司机可见。

---

## 7. 方块 / GUI

### 7.1 多格结构

`design_desk`、`lathe` 是大方块：主格 `DesignDeskBlock`/`LatheBlock` + 若干 `CollisionFillerBlock` 隐形填充格组成（水平朝向 `FACING`）。主块与填充块都继承/配合 `MultiBlockHorizontalBlock`。交互时填充格把右键**转发给主块**（`useMachine` → 主块 `useWithoutItem`），保证任何格子点都走同一套逻辑。

### 7.2 设计台 GUI（menu/client/DesignDeskScreen）

- 画布 **720×405 设计坐标**；除 `smooth_dark_bg.png` 拉伸铺满整个窗口外，其余元素**等比缩放并居中**（不拉伸）。这一版是**纯页签式菜单**：不再渲染 3D 模型，也不再显示极速/重量等数值摘要。
- 顶部：`(0,123)` 的 720×16 `white_line_bg.png` 亮条（页签文字就压在它上面）；`(58,89)` 的 364×26 `design_station_text.png` 标题。
- 页签：`(58,127)` 起，9px 高文字、每个按钮间距 18px。内容 = **底盘** + 当前底盘的全部配件槽位（`cover.attachments` 等树形子槽随配件出现），可生成时在末尾追加 **生成设计**。未选亮灰、当前页白色带阴影、缺必选件/冲突的页签标红。页签行**不压缩字号**；超宽时鼠标滚轮**平滑横向滚动**。
- 卡片网格：`(58,147)` 起，118×66、横纵间距 4px、5 列；可视区高 258px（约 3 行），超过 3 行时鼠标滚轮**平滑纵向滚动**，第 4 行会露出一点提示可滚。底盘页列全部底盘；配件页列该槽位的可选件（按配件 **id 字典序**排列；点已选中的卡片再点一次即取消选择），选中卡背景换成 `designh5_btnsec.png`；生成设计页只留一个卡片（**显示当前底盘 icon**），**悬停显示车辆详细**（底盘 / 引擎 / 极速 / 0-100 / 重量 / 可靠性 / 生命值 / 跨越高度 / 爬坡极限），点击写入蓝图并**自动关闭 GUI**。
- 悬停任意按钮在光标处显示名称。卡片不画文字；**底盘卡片**/写了 `icon` 的配件卡会在卡片背景上叠画图标（118×66 的 1:1；其它尺寸等比缩放并居中，不拉伸），选中卡的黄角/边框从图标透明处透出。
- 右上角 **已选图标条**：已选底盘 + 各已选配件的 `icon` 等比缩到 18px 高、4px 间距，顶部 y=38、整体右边缘 x=662，向左排列；**悬停某个小图标会在光标处显示对应底盘/配件名称**。当前只有 3 个底盘有 icon，所以通常只看到当前底盘一个；给配件 JSON 写 `"icon"` 后会自动加入。状态仍为 `bases / selectedChassis / tags / currentTagIndex / selection(tag→partId)`，缓存与蓝图载入/生成逻辑不变。
- 载入已写蓝图会还原其设计；无蓝图（副手/主手都没有）不打开 GUI，而是服务端发 `DesignDeskHintPayload` → 客户端物品栏上方提示“需要蓝图”。
- 车辆详细摘要由共享的 `VehicleSummary.build(base, resolved)` 生成，设计台的生成卡与车床的确认卡使用同一份数值。旧的 3D 视口类（`GuiViewport` / `ModelViewport` / `VehicleViewport`）仍留在代码里，但设计台已不再使用。

### 7.3 车床 GUI（menu/client/LatheScreen + LatheMenu）

- 与设计台同一套 720×405 画布、亮条和页签样式，标题换成 `lathe_text.png`；**没有物品槽**，也不再需要玩家准备空白车钥匙。
- 只认**手持的已写蓝图**（主手优先，副手其次）。右键时没有已写蓝图只显示“请手持已写好的蓝图”，不打开 GUI；打开后若把蓝图换走，界面会清空。
- 页签 = **底盘** + 已装配件（按 `resolve` 顺序；重名配件加序号）+ **车钥匙** + 全部材料满足时追加的 **确认载具**。9px 文字 / 18px 间距，超宽时鼠标滚轮**平滑横向滚动**。
- 每个材料一张 118×152 大按钮，只用 `latheh5_btn_c.png`（够）和 `latheh5_btn_r.png`（不够）两种状态：
  - `(0,0)–(117,131)`：材料物品图，16×16 放大到 **96×96**，居中、四周留白；
  - `(0,132)–(117,151)`：白色底条上的材料名，左右留白、超长自动缩小；
  - `(89,3)–(111,25)`：需求量（**一个数字**，居中、白色带阴影），右上角绿勾/红色警告仍可见。
  - 卡片行可鼠标滚轮**平滑横向滚动**；第 6 张材料会从右侧露头提示可滚。页签切换时回到行首。
- 绿色/红色按**整台载具的总需求**判定：同一材料跨页签合并（例如引擎和车钥匙都要铁锭），悬停卡片显示“已有 X / 总共需要 Y”。材料统计 = **玩家背包 + 车床 2×2 脚印周围（含上下、斜角）所有 `Container` 方块**；服务端扣材料时玩家背包优先，再扣相邻存储。客户端计数由 `LatheRequestPayload` / `LatheCountsPayload` 每秒同步一次（箱子内容本来不会同步给未打开箱子的客户端）。
- 右上角仍显示**载具详细改装**：底盘 + 各已装配件的 `icon` 条（18px 高、4px 间距、右边缘 662、y=38，悬停显示名称）。确认页卡片悬停显示完整 `VehicleSummary`（与设计台同一份）。
- **确认载具**页与设计台的生成页同构：一张卡片显示底盘 icon + 载具名；点击 `CreateVehiclePayload` → 服务端重新读取手持蓝图、校验并扣材料（含**车钥匙配方：1 红石中继器 + 1 铁锭**，创造模式免扣）→ 直接把一把绑定该设计的 `carkey` 放进玩家背包（满则掉落）→ 关闭 GUI。**车床仍不直接生成实体**，钥匙才是生成器；蓝图不会被消耗。

### 7.4 炮塔 / 武器

炮塔分三层：底盘的炮塔槽位 -> 炮塔底座（tag `vertical turret` / `mini turret`）-> 武器（tag `medium weapon` / `light weapon`）。底座的 `"index"` 对应某个座位的 `"turret index"`——**坐进那个座位的人就是炮手**；武器由底座自己的 `attachments` 子槽挂载（设计台选中底座后会出现武器行）。

- **回转**：`yawspeed`/`pitchspeed`（度/秒）+ `yawlimits`/`pitchlimits`。三层都写时**逐字段以最深的武器为准**，武器没写的字段回退到底座、再回退到槽位。炮塔按速度转向而不是瞬间跟手，打的是"当前炮口指向"而不是"准心方向"。
- **相机**：`view` 定义炮手第一/第三人称机位（坐标单位是格，详见 [turret-view.md](turret-view.md)）；`crosshair` 是投影准心贴图。**按住右键开镜**时相机保持**固定中心准星**（FOV 与鼠标灵敏度在 0.25 秒内平滑过渡，灵敏度按 1.778/有效除数缩放；`screen cover.sound` 的 zoomin/zoomout 在开关镜时播放）（车体倾斜/伤害抖动后的鼠标视角），不再跟随投影准心；投影准心仍画在炮塔当前指向的预测弹着点，开镜时作为偏离指示（炮塔以 `yawspeed`/`pitchspeed` 追固定中心）。`view.stabilizer: true` 时进一步滤掉车体速度方向、俯仰/滚转、伤害抖动和速度 FOV，并让炮塔保持世界朝向（稳定器）。`view.first-person offset` 的 `hide hand` / `hide inventory` 可在第一人称隐藏手与快捷栏/经验条；`screen cover` 可画全屏镜筒遮罩（`default texture`/`zoom texture` 都支持单个或多个贴图，列表索引 0 在最上层；`zoom texture` 在开镜 0.25 秒内淡入；stretch 选项详见 turret-view.md）。
- **武器**：`weapon` 数组按层级**拼接**——炮手按 **V** 循环选择，选中项驱动开火、弹道、热量/过热。底盘-重型炮塔（index 0）-m808 炮塔（继承 0）-轻型炮塔（继承 0）这类结构下，index 0 会同时拥有 m808 的 AP/HE 与轻武器的 1 把，共 3 把；选中哪把就用哪一层的 view/muzzle/crosshair（子层没写的字段从父层继承）。**每条武器站 = 一个挂载 + 它的 `index`**：`index` 就是"谁操作"，座位里 `"turret index"` 相同的人操作这条站；不同挂载要给**不同** `index`，否则两条站抢同一个炮手（会告警）。一条站内的多个 `weapon` 按层级拼接、共用一个选择（V），而**不同站之间互相独立**——各自的瞄准角、转速/限位、热量、OBB、声音、模型。</br>右上角武器 HUD 直接用每把武器 `texture.hud texture` 的图标（标准 128×48）：当前武器按 0.5×（64×24）放在速度表右侧，下一把武器再 0.7×（45×17）右对齐贴在上方（当前图标右上角 = 下一图标右下角）。当前图标下方显示弹药：弹匣供弹为 `当前装弹 / 备弹`，弹链供弹只显示备弹；备弹 >9999 或创造模式显示 `INF`。屏幕中心准心处叠加武器热量条：`assets/haloomnimotive/textures/hud/heat/crosshair_heat0..24.png`，0 = 热量 0，24 = 热量 100%。`magazine index` 相同的两把武器共用一个弹匣井，V 切换时会清空弹匣并按新武器重新装填；不写/-1 则各自保留余弹。V 切换时两张武器 HUD 图会用 0.25 秒交换位置（当前图缩小上移到“下一把”位，下一把图放大下移到“当前”位）。副武器槽可写 `"keep view": true`，让该槽位配件不覆盖父级相机 view（沿用主炮瞄具）。槽位还可写 `"cover": {...}` 强制覆盖所装配件的 view/traverse 参数（如 hide hand、zoom distance、screen cover、yawspeed/limits），优先级最高。字段包括弹药、`rpm`、伤害、初速、散布、射程与伤害衰减，以及可选的 `rpm start` / `rpm per shot` / `rpm cooldown`（连射从 rpm start 开始，每枪加速 rpm per shot 直到 rpm；达到 rpm 后连射期间保持满速不再冷却，直到松扳机/过热/弹空等连射结束才每 tick 回落 rpm cooldown 到 rpm start）。还有：
  - `magazine size` / `reload time` / `reload amount`：写了 `magazine size` 就变成**弹匣供弹**（开火从弹匣扣、不满自动逐发装填），不写就是弹链（每发直接从背包扣）；`"magazine type": "ammo rack"` 是**自装填弹匣架**：无人/未被选中也静默装填、不消耗背包弹药，HUD 备弹显示 `INF`；`magazine index` 相同的武器切换仍会清空并重新装填；
  - `fire mode`：`automatic`（缺省）按住连发；`single`/`semi` 一次扳机一发；`rapid` **点射**——一次扳机按 `rapid number` 发一轮齐射，打完必须松手再按（按下去就承诺打完这一轮）；
  - `explosion`：命中时额外爆炸（`radius`/`damage`/`knockback`/`destroy blocks`）。
- 开火键是**鼠标左键**（硬绑定）；**切换武器是 V**（仅多武器槽位有效），弹药品类见术语表与 [content.md](content.md) §1.1。
- 逐字段注释见 [attachmentsdatasample.md](attachmentsdatasample.md) 的 `m41hmg` 段。

---

## 8. 命令 / 调试

| 命令 | 作用 |
| --- | --- |
| `/haloomi test [引擎] [变速箱] [涡轮]` | 在面前 2 格生成一辆 m12。不带参数 = `wheel_offroad` + `carengine_v8` + `balanced_suspension` + `balanced_electronic_devices` + `vertical_turret` + `m41hmg`（**旧路径基准，无变速箱**）。带参数可指定配件，例如 `/haloomi test carengine_v8 trans_8sp turbo_std` |
| `/haloomi track [引擎] [变速箱] [涡轮]` | 在面前 6 格生成一辆 m808（`vehicle_track`）。不带参数 = `track_std` + `heavy_dieselengine_v12` + `trans_heavy`，用来试履带差速转向/原地转向 |
| `/haloomi fire` | 朝视线方向试射一发大口径子弹（弹道调试） |

> 没有解锁 item 的命令；想解锁直接 `/give @s haloomnimotive:carkey` 等，或用创造标签页“光环全向驱动 / Halo OmniMotive”（图标车钥匙）。

---

## 9. 网络 payload 一览

| Payload | 方向 | 触发 | 作用 |
| --- | --- | --- | --- |
| `DismountVehiclePayload` | →服务端 | 长按 J 满 3s | 服务端 `stopRiding` 下车 |
| `SwitchSeatPayload` | →服务端 | 按 X | 服务端把该骑手换到下一空座 |
| `GenerateBlueprintPayload` | →服务端 | 设计台点“生成设计” | 把当前设计覆写进玩家手持蓝图 |
| `CreateVehiclePayload` | →服务端 | 车床点“确认载具” | 校验手持已写蓝图 + 材料（含钥匙配方）→ 扣材料 → 直接生成绑定该设计的车钥匙 |
| `LatheRequestPayload` | →服务端 | 车床界面打开 / 每秒 | 请求重新统计材料（背包 + 相邻存储） |
| `LatheCountsPayload` | →客户端 | 响应 `LatheRequestPayload` | 把各材料可用数量发给车床界面 |
| `DesignDeskHintPayload` | →客户端 | 空手/无蓝图点设计台 | 物品栏上方提示“需要蓝图” |

注册集中在 `HaloOmniMotive.registerPayloads`。新 payload = 一个实现 `CustomPacketPayload` 的 record（`TYPE`+`STREAM_CODEC`+`handle`），模仿现有一个即可。

---

## 10. 客户端功能与键位

| 键 | 行为 | 谁 |
| --- | --- | --- |
| `J`（长按 3s） | 下车 | 司机与乘客 |
| `X` | 换到下一空闲座位 | 司机与乘客 |
| `Shift`（潜行键，按住） | **油门保持（定速辅助）**：不碰 W/S 时把油门踩到刚好维持当前车速的位置然后**冻结**——上坡掉速、下坡加速都不再自动补回去；速度读数两侧显示 `-`（`-45-`），按住就显示（详见 [new-physics.md](new-physics.md) §12） | 司机 |

- **HUD**：只有司机看到（右下仪表：**静态表盘 + 旋转指针 + 字体**——`hud/speed_dial.png` + `hud/speed_pointer.png`（转速）、`hud/tb_dial.png` + `hud/tb_pointer.png`（增压，仅强制进气）、中央车速 + `kmh`、字体挡位 R/N/D/数字；**挡位数字前的 `↑`/`↓` 是换挡临近标记**（升挡前 5% 显示 `↑`、降挡后 5% 显示 `↓`）；按住 Shift 时车速两侧显示 `-`（`-45-`）；按转速变红并有换挡前红白闪烁）。血条与侧向 G 指示已移除。详见 [powertrain.md](powertrain.md) §6.1。
- **镜头**：司机速度 >15km/h 后相机沿速度方向跟随（可鼠标自由视角，1s 无操作回中）；受击镜头 kick；第一人称随车 pitch/roll 倾斜；第三人称 advanced 追尾相机（Mixin）。
  - **翻车时（探测面不再是底面）与腾空时**：视角倾斜**取消**，第三人称**旋转中心回到载具原点、相机拉远 +2 格**；这些按 **1.0 s** 的缓动**平滑过渡**，落地/回正后再平滑过渡回来（`cameraRolledBlend`，见 `VehicleWheelEntity.getCameraPitch/Roll`、`thirdPersonCameraAnchor/Distance`、`SeatCameraAnchor`）。腾空用的是车壳自己的 `airborne`（所有探测点下方都没地面），所以压路沿/过坑那一两 tick 不会抖。另外**屏幕四周会淡入 `hud/bolderdark_screen.png`**（拉伸铺满、alpha 跟同一根缓动走，和开镜的屏幕盖板同样处理），回正/落地后平滑淡出。
- **FOV / 速度效果**：速度从 0 到极速时 FOV +30°，同时 hud/speed_g_screen.png 暗角按**同一条比率**淡入（静止为 0、极速为 1），减速时一起退掉；只有司机、且不在稳定器炮塔视野里才画。

---

## 11. 常见修改速查（跟着做就能懂）

### 11.1 加一辆新车（复用现有物理/系统）

1. Blockbench 建模型/贴图/动画 → 放 `assets/<你的namespace>/geo|textures|animations`（内置包就用 `default_vehicle`）。
2. `packs/default_vehicle/data/base/<id>.json`：仿 `m12.json` 写 id/model/texture/animation/physics=`vehicle_wheel`/attachments/recipe/passenger。
3. 想让它能造：在对应 `attachments` 标签目录加配件文件（可复用现成配件或改）。
4. 本地化底盘名 `haloomnimotive.base.<id>` 加到六套 `lang/*.json`（en_us / zh_cn / ar_sa / fr_fr / ru_ru / es_es）；配件显示名放 `assets/default_vehicle/lang/part/<id>.json`，同样写六种语言（缺省回退 en_us）。
5. 跑游戏用 `/haloomi test` 前先确保磁盘包副本同步（§6.3 注意）。

### 11.2 调驾驶手感

改 `m12.json`/配件 JSON 的数值，无需改 Java：

- **动力/极速**：引擎 `engine` 扭矩曲线（`idle rpm`/`redline`/`torque`）、变速箱 `gearbox`（`gears`/`final drive`/`reverse ratio`/`shift time`）、涡轮 `turbo`（`boost`/起压/满压/`lag`/`dump lag`/`coast`/`shift drop`）、轮胎 `wheel radius`。**换挡转速不用填**（由引擎功率峰值自动推导）。详见 [powertrain.md](powertrain.md)。
- **抓地/爬坡**：轮胎 `lateral friction` / `longitudinal friction`（轮式摩擦椭圆两半轴，通常横向略大；μ×N）、`overcoming heights`（台阶）；坡度极限还受 `engine efficiency`、齿比与质量（动力上限）影响。旧 `maximum lateral g` 已删除。
- **起步打滑**：不再有单独的旋钮——**轮式纵向摩擦上限 = `longitudinal friction × N`**，而起步推力取**扭矩峰值**。所以"动力太大"是数据自己算出来的：峰值扭矩 × 1 挡 ÷ (半径 × 质量) 超过 `longitudinal friction × 9.81`（近似）就会起步空转。想让它不空转就换抓地更高的胎，或降低 `engine efficiency`（[grade.md](grade.md) §6.2 有旧公式的全部出货组合表）。
- **定速辅助（Shift）**：**没有可调常量**了——它只在接管那一 tick 解一次"维持当前车速的踏板"，之后冻结（公式见 [new-physics.md](new-physics.md) §12.2）。想要更"顶"或更"轻"，改的是 `NATURAL_DECEL`（拖阻）或轮胎/引擎数据。
- **转向**：底盘 `turning radius`、悬挂 `turning radius multiplier`、`high-speed steering lock`。
- **传动效率**：底盘 `engine efficiency`（只影响加速，不封顶极速）。
- **制动效率**：底盘 `breaking efficiency`（可选，默认 1；乘在自然滑行减速与刹车，含手刹与倒车刹停）。
- **空气阻力**：底盘 `air resistance`（可选，默认 1，≥0；乘在**腾空时速度衰减率**上——1 与地面松油门同一速率、2 两倍、0.5 一半、0 不衰减）。
- **质量**：底盘 `mass` + 各配件 `mass`（轮胎按 `number` 计 4 个）。

极限手感常量在 `VehicleWheelEntity` 顶部（换挡推力削减 `SHIFT_TORQUE_SCALE`、腾空空转 `AIRBORNE_SPINUP_SECONDS`、刹车/滑行常量等）。

### 11.3 改座位/乘客/相机

- 座位增删与属性：改 `passenger[]`（`position`/`is driver`/`incompatible`/`prerequisites`/`yaw min|max`）。
- 相机倾斜方向反了：翻 `HaloOmniMotiveClient.FP_TILT_*` 与 `CameraMixin.TP_TILT_*`（两处符号保持一致）。
- 想让某个乘客位也用 advanced 相机：照司机座抄 `advanced first-person/third-person ...` 字段。

### 11.4 数据键命名

新加字段务必**全小写、多词空格**；命名习惯参考 §5。

---

## 12. 文档地图（遇到问题去哪读）

| 文档 | 用途 | 何时读 |
| --- | --- | --- |
| **本文 GUIDE.md** | 新手上路总导读 | 第一次 |
| [README.md](README.md) | 导航 + 术语表 + 给 AI 的导读 | 随时 |
| [overview.md](overview.md) | 项目身份/动机/技术栈/代码结构 | 了解背景 |
| [architecture.md](architecture.md) | 平台+拓展包、物理类型系统、**内容包加载机制 §4** | 想懂“为什么这么分层” |
| [content.md](content.md) | 默认包载具/内容规划 | 做内容时 |
| [design.md](design.md) | 命名/分层/注册/包格式/翻译键规范 | **写代码/数据前必读** |
| [m12datasample.md](m12datasample.md) | 底盘+座位 JSON 逐字段注释示例 | 改底盘/座位/相机时 |
| [attachmentsdatasample.md](attachmentsdatasample.md) | 配件 JSON 逐字段示例 | 加/改配件时 |
| [new-physics.md](new-physics.md) | 当前轮式物理详细模型（数据如何进物理） | 调物理 |
| [powertrain.md](powertrain.md) | **动力总成**：引擎扭矩/变速箱/涡轮/倒挡/空转（现实原理 + 数据 + 代码改法） | 调驾驶手感 / 做引擎变速箱内容 |
| [physics.md](physics.md) | **已归档**的早期 M12 驾驶物理设计 | 仅历史参考 |
| [m12-animation.md](m12-animation.md) | 模型动画/渲染/轮胎转向细节 | 改渲染 |
| [roadmap.md](roadmap.md) | S 阶段进度、待办、待决策 | 规划 |
| [devlog.md](devlog.md) | 按日期记录的开发日志（含大量“为什么这么改”） | 回溯某改动 |
| [dev-guide.md](dev-guide.md) | 环境搭建、构建运行、网络/代理排错 | 环境出问题时 |
| [license.md](license.md) | 协议：MIT 代码 + 默认包资源禁商用的范围与风险 | 发布 / 被问商用 |

> 考古建议：对“某个奇怪设计”，先 `git log`/查 [devlog.md](devlog.md) 里对应日期条目，往往记录了踩过的坑与用户反馈。

---

## 13. 构建 / 运行

```bash
# 在仓库根目录（Windows 用 gradlew.bat）
./gradlew.bat build        # 编译 + 打 jar（含资源、mixin 配置）
./gradlew.bat runClient    # 启动开发客户端（工作目录 run/）
./gradlew.bat runServer    # 启动开发服务端
# 其它任务：gameTestServer / data（Datagen）
```

- 首次启动会把内置包拷到 `run/config/haloomnimotive/packs/default_vehicle/`。
- **运行期磁盘包会覆盖 classpath 包定义**：改了 `src/main/resources/packs/...` 里的 JSON 后，要么删掉/重拷 `run/config/...` 副本再启动，要么把改过的文件也复制过去（可用 `cp`）。
- 改数据/资源一般只需重进存档（F3+T 重载资源）不必重启；改 Java 需重跑 runClient。

---

## 14. 核心术语表（速记）

| 术语 | 含义 |
| --- | --- |
| content pack / 内容包 | 一个提供载具定义的目录/文件夹：`info` + `data`（+可选 `assets`） |
| base / 底盘 | `data/base/<id>.json`：载具外壳 + 属性 + 配件目录 + 座位 |
| attachment / 配件 / part | `data/attachments/<partType>/<id>.json`，带 `tag`，对应底盘某标签 |
| partType | 配件所在文件夹名（`wheel`/`engine`/`suspension`/`other`…）；旧蓝图的 `parts` 键。新蓝图用槽位 tag 作键，避免同 partType 的副武器互相覆盖 |
| tag / 标签 | 底盘 `attachments` 目录的键；决定配件绑骨/不兼容/是否必选 |
| ResolvedVehicle | 底盘+已装配件的“最终解析结果”（物理用聚合值） |
| vehicle_wheel | 通用轮式载具实体类型 |
| SeatDef / 座位 | 一个可乘坐位（含 advanced 相机/视线钳制/前置条件） |
| SEATS 同步字段 | 服务端维护的“座位序号→乘客UUID”，让所有人一致 |
| CUSTOM_DATA | 蓝图/车钥匙存 `{vehicle, parts}` 的数据组件 |
| advanced 相机 | 数据驱动的第一/第三人称车体锚点相机（Mixin/事件实现） |
| 动力总成 / Powertrain | 引擎扭矩曲线 × 变速箱齿比 × 涡轮增压 的组合；由 `resolve` 组装，缺引擎或变速箱则不组装（回退旧曲线） |
| 延迟点火 / 回退曲线 | 引擎的 `acceleration phase`：**没装变速箱时**才用的速度→加速度曲线 |
| `transmission` / 变速箱 | 独立配件类型，提供 `gearbox` 齿比与换挡时间；**自动挡**，换挡转速由引擎功率峰值推导 |
| `turbocharger` / 强制进气 | 独立配件类型（单涡轮 / 双涡轮 / 机械增压三种共用），提供 `turbo` 增压增益与迟滞；是引擎扭矩的倍率，不独立产生动力 |
| `wheel radius` | 轮胎配件字段（米），动力链最后一环；换轮胎会改变极速 |
| 弹匣供弹 / 弹链供弹 | 写了 `magazine size` = 弹匣（自动逐发装填）；不写 = 弹链（每发直接从背包扣） |
| 腾空空转 | 腾空时转速脱离车轮、由油门控制（落地切回）；只喂转速表与涡轮，不参与受力 |
| 增压表 | `tb0`~`tb30` 映射 boost 0~1，仅**有强制进气时**才画；与转速表用同一条平滑规则 |
