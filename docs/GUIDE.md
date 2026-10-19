# Halo OmniMotive 新手指南（全面导读）

> 面向第一次接触本项目的读者（含完全没写过 Minecraft 模组的开发新手）。目标是让你读完能**看懂任意一个文件在干什么、数据从哪来到哪去、改哪里能做出什么效果**。读完本文后，再按需深入各专题文档（见 §12 文档地图）。
>
> 建议边读边对照仓库实际文件路径。所有 `src/...`、`docs/...` 路径均为相对仓库根目录。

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
**设计台**（选底盘+改装 → 生成**蓝图**）→ **车床**（蓝图 + 车钥匙 + 材料 → 钥匙绑定该设计）→ **车钥匙右键地面** → 召唤载具实体 → 右键上车驾驶（W/A/S/D、空格手刹、甩尾、X 换座、J 下车）。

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
| `command/` | `VehicleCommands`：`/haloomi test [引擎] [变速箱] [涡轮]` 生成一辆已装配的 m12、`/haloomi fire` 试射 |
| `entity/` | `VehicleWheelEntity`：**通用轮式载具实体**（外观/物理/座位/乘客全在此） |
| `entity/client/` | `VehicleWheelRenderer`（旋转 yaw+pitch/roll）、`VehicleWheelModel`（选底座模型+动画）、`VehiclePartLayer`（按绑定骨渲染配件外观，含轮胎镜像） |
| `item/` | `CarKeyItem`（车钥匙：收车/召唤）、`BlueprintItem`（蓝图：存设计）及其 `client/` 物品模型等 |
| `menu/` | `DesignDeskMenu`、`LatheMenu`（服务端容器）及其 `client/` GUI |
| `menu/client/` | **设计台 GUI 全家**：`DesignDeskScreen`（重做后的 UI）+ 3D 视口 `GuiViewport`/`ModelViewport`/`VehicleViewport`；`LatheScreen` |
| `mixin/` | **Camera Mixin**：第三人称 advanced 追尾相机（配合 `haloomnimotive.mixins.json` 资源） |
| `network/` | 自定义 payload（见 §9）：`DismountVehiclePayload`、`SwitchSeatPayload`、`GenerateBlueprintPayload`、`CreateVehiclePayload`、`DesignDeskHintPayload` |
| `pack/` | `PackManager`：内容包扫描/解析/解析为 `ResolvedVehicle` |
| `pack/model/` | 数据模型：底盘/配件/座位 `BaseVehicleData`、`AttachmentDef`、`PartAppearance`、`ResolvedVehicle`、`SeatDef`、`AttachmentBinding`、`PackInfo`；物理曲线 `AccelPhase`（回退）、`StabilityNode`；**动力总成** `EngineCurve`、`TorqueNode`、`Gearbox`、`TurboSpec`、`Powertrain`；武器 `WeaponDef`、`ExplosionDef`、`TurretView`、`TurretTraverse` |

### 2.3 资源 `src/main/resources/`

| 路径 | 内容 |
| --- | --- |
| `assets/haloomnimotive/` | 模组自带资源：`lang/`（en_us/zh_cn）、`geo/`、`textures/`（`entity/` 载具、`gui/` 设计台按钮、`hud/` 速度/血条/G 表、`attachment/` 列表图标）、`models/`、`blockstates/`、`animations/` |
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
4. 实体需要时调 `PackManager.resolve(vehicleId, parts)`（`parts = {partType: id}`）→ 聚合底盘+配件 → **`ResolvedVehicle`**（质量/血量/抓地/座位/**动力总成**等最终值）。解析结果在实体里缓存（`resolveVehicle()`，id/parts 变了才重算）。
   - 动力总成在这里组装：引擎的 `engine` 扭矩曲线 + 变速箱的 `gearbox` 齿比 + 涡轮的 `turbo` + 轮胎的 `wheel radius` + 底盘的 `engine efficiency` → 一个 `Powertrain`；**缺引擎或变速箱就不组装**，回退到 `AccelPhase`。

### 4.2 游戏内物件是怎么“带配置”的

| 物件 | 存的配置 | 生成方式 |
| --- | --- | --- |
| 蓝图 `blue_print` | `{vehicle, parts}` 写入物品 `CUSTOM_DATA` | 设计台点“生成设计”把设计覆写进手持蓝图（服务端 `GenerateBlueprintPayload`） |
| 车钥匙 `carkey` | 同形状 `{vehicle, parts}` | 车床“创造载具”（`CreateVehiclePayload`）用蓝图+材料把设计绑进钥匙；或右键已配置载具“收车” |
| 载具实体 `vehicle_wheel` | 实体同步字段 `VEHICLE`（底盘 id）+ `PARTS`（CompoundTag） | 车钥匙右键地面 / `/haloomi test` / CarKeyItem 召唤 |
| 外观渲染 | 实体拿到 id/parts → `resolveVehicle()` → GeckoLib 底座模型 + 配件层 | `VehicleWheelModel`/`VehiclePartLayer` 每帧烘焙 |

### 4.3 完整一段：“设计 → 钥匙 → 驾驶”

1. **设计台**：手持蓝图右键 `design_desk`（没蓝图会提示“需要蓝图”）。GUI 里选底盘 → 逐个配件标签选配件 → 3D 预览跟随 → 点“生成设计”把 `{vehicle, parts}` 写进蓝图。
2. **车床**：把**已写蓝图 + 空白车钥匙**放进车床两个格子，“创造载具”→ 服务端校验材料、扣材料、把蓝图设计绑进钥匙（钥匙变“已绑”发亮）。
3. **召唤**：手持已绑钥匙右键地面 → 生成一辆按 `{vehicle, parts}` 配置的 `vehicle_wheel`（钥匙清空）。
4. **驾驶**：右键上车（首位是司机）；W 加速/S 刹车倒车/A/D 转向；**按住空格手刹**（切断动力、引擎怠速、后轮抱死强制打滑）；第三人称看车、第一人称 advanced 视野；X 换座；长按 J 3 秒下车。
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
  "icon": "haloomnimotive:textures/attachment/m12.png",  // 设计台列表图标
  "mass": 2345,        // 底盘基础质量（最终 = 底盘 + 配件 × number）
  "health": 100,
  "reliability": 0.5,  // 伤害减免率（0..1，可负）
  "physics": "vehicle_wheel",   // 决定用哪套物理；本模组现只有 vehicle_wheel
  "turning radius": 8, // 转向半径（基础）
  "tank size": 1000,
  "engine efficiency": 1,   // 传动效率：只乘在轮上力上（影响加速），【不再封顶极速】
  "attachments": { ... },   // 配件标签目录（见下）
  "default appearance": ["base","decal"],  // 默认显示的骨
  "recipe": ["minecraft:iron_block 3", ...],   // 底盘制作材料
  "passenger": [ ... ]       // 座位数组（见 5.4）
}
```

`attachments` 里每个键是一个**配件标签**（如 `"medium wheel"`、`"car engine"`、`"transmission"`、`"turbocharger"`、`"vertical turret"`）。可含：
- `bone`：字符串 = 配件外观绑定的骨；或对象 = 轮子 6 骨（`left/right front steering wheel` 前转向轮、`left/right rear steering wheel` 后转向轮、`left/right wheel` 普通轮）。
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
  "maximum lateral g": 0.8,     // 轮胎：甩尾进入阈值
  "overcoming heights": 2,      // 轮胎：maxUpStep 爬坡高度
  "wheel radius": 0.35,         // 轮胎：滚动半径（米）→ 参与齿比，换轮胎会改变极速
  "engine": { "idle rpm":800, "redline":7000, "torque":[...] },   // 引擎：转速→扭矩(N·m) 曲线
  "acceleration phase": [ {"speed":0,"acceleration":7.5} ],       // 引擎：**无变速箱时的回退曲线**
  "fuel": "gasoline", "max fuel consumption": 0.017,              // 引擎燃料
  "gearbox": { "gears":[...], "final drive":6.19, "reverse ratio":-4.8, "shift time":4 }, // 变速箱
  "turbo": { "boost":0.45, "spin up ratio":0.42, "full boost ratio":0.75, "lag":0.4 }, // 强制进气（起压/满压是红线比例；lag 0 = 无迟滞，即机械增压）
  "turning radius multiplier": 1.0, "high-speed steering lock": {...}, // 悬挂
  "electronic stability": [...],  // 电子设备：甩尾稳定性曲线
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
  "advanced third-person offset": { "anchor": [0,2,0], "distance": 4, "bone": "base" }
}
```

运行行为（详见 [VehicleWheelEntity.java](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java) 的 riding 段）：
- 载客上限 = 可用座位数（没被 incompatible 排除且满足 prerequisites）。
- 骑手与座位**按身份绑定**（服务端 `SEATS` 映射：座位序号 → 乘客 UUID，同步给客户端），**不是按列表顺序**——司机下车后乘客不自动接管。
- **X** 换到下一个空闲座位（司机座空闲时乘客可换入=接管驾驶）。
- **按住空格** = 手刹：切断动力、引擎回怠速、后轮抱死并强制进入打滑（详见 [new-physics.md](new-physics.md) §9）。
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

### 7.2 设计台 GUI（menu/client/DesignDeskScreen + GuiViewport 系）

- 画布 170×128 逻辑坐标 ×2 缩放；不画背景，**3D 载具模型作全屏背景**。区域：左文字信息区、右下底盘区（类型/名称 ↑↓ 循环）、底部配件区（《→》切标签/切配件）、生成按钮在配件区上方（可生成才显示）。
- 状态：`bases / typeBases / currentChassisIndex / currentTagIndex / selection(tag→partId)`；`cachedResolved` 缓存解析结果；变更会脏化缓存与 3D 视口。
- 载入已写蓝图会还原其设计；无蓝图（副手/主手都没有）不打开 GUI，而是服务端发 `DesignDeskHintPayload` → 客户端物品栏上方提示“需要蓝图”。
- 3D 预览：`VehicleViewport`（真车渲染，轨道相机，切标签镜头聚焦对应骨）、`ModelViewport`（通用 GeoModel 视口基类）共享 `GuiViewport`（相机/拖拽/缩放）。
- 信息区 8 行摘要（底盘/引擎/极速/0-100/重量/可靠性/生命值/跨越高度），缺失必选配件黄字提示，可自动换行。
  其中**极速与 0-100 来自动力总成**（有引擎+变速箱时用 `Powertrain` 算：极速 = 末挡到红线，0-100 是无头仿真且计入整车质量），所以**换轮胎/变速箱/涡轮都会让这两个数字变化**；没装变速箱时回退到旧曲线算法。

### 7.3 车床 GUI（menu/client/LatheScreen + LatheMenu）

两个格子：**已写蓝图 + 空白车钥匙**；按钮“创造载具”→ `CreateVehiclePayload` 服务端验证蓝图已写、钥匙空白、材料足够 → 扣材料（创造模式免扣）→ 把蓝图设计绑进钥匙。**注意：车床不直接生成实体**，钥匙才是生成器。

### 7.4 炮塔 / 武器

炮塔就是普通配件（tag `vertical turret`），占用底盘的炮塔槽位，其 `"index"` 对应某个座位的 `"turret index"`——**坐进那个座位的人就是炮手**。

- **回转**：`yawspeed`/`pitchspeed`（度/秒）+ `yawlimits`/`pitchlimits`。炮塔按速度转向而不是瞬间跟手，打的是"当前炮口指向"而不是"准心方向"。
- **相机**：`view` 定义炮手第一/第三人称机位；`crosshair` 是投影准心贴图。**按住右键开镜**时相机中心绑定到投影准心（实际弹着点），视角跟随炮塔的当前落点；原本固定在屏幕中心的准心变成跟随鼠标请求的游走标记（用于观察炮塔还在往哪转）。
- **武器**：`weapon` 数组（目前只取第一项驱动开火）——弹药、`rpm`、热量/过热、伤害、初速、散布、射程与伤害衰减，以及：
  - `magazine size` / `reload time` / `reload amount`：写了 `magazine size` 就变成**弹匣供弹**（开火从弹匣扣、不满自动逐发装填），不写就是弹链（每发直接从背包扣）；
  - `fire mode`：`automatic`（缺省）按住连发；`single`/`semi` 一次扳机一发；`rapid` **点射**——一次扳机按 `rapid number` 发一轮齐射，打完必须松手再按（按下去就承诺打完这一轮）；
  - `explosion`：命中时额外爆炸（`radius`/`damage`/`knockback`/`destroy blocks`）。
- 开火键是**鼠标左键**（硬绑定），弹药品类见术语表与 [content.md](content.md) §1.1。
- 逐字段注释见 [attachmentsdatasample.md](attachmentsdatasample.md) 的 `m41hmg` 段。

---

## 8. 命令 / 调试

| 命令 | 作用 |
| --- | --- |
| `/haloomi test [引擎] [变速箱] [涡轮]` | 在面前 2 格生成一辆 m12。不带参数 = `wheel_offroad` + `carengine_v8` + `balanced_suspension` + `balanced_electronic_devices` + `m41hmg`（**旧路径基准，无变速箱**）。带参数可指定配件，例如 `/haloomi test carengine_v8 trans_8sp turbo_std` |
| `/haloomi fire` | 朝视线方向试射一发大口径子弹（弹道调试） |

> 没有解锁 item 的命令；想解锁直接 `/give @s haloomnimotive:carkey` 等，或用创造标签页“光环全向驱动 / Halo OmniMotive”（图标车钥匙）。

---

## 9. 网络 payload 一览

| Payload | 方向 | 触发 | 作用 |
| --- | --- | --- | --- |
| `DismountVehiclePayload` | →服务端 | 长按 J 满 3s | 服务端 `stopRiding` 下车 |
| `SwitchSeatPayload` | →服务端 | 按 X | 服务端把该骑手换到下一空座 |
| `GenerateBlueprintPayload` | →服务端 | 设计台点“生成设计” | 把当前设计覆写进玩家手持蓝图 |
| `CreateVehiclePayload` | →服务端 | 车床点“创造载具” | 校验蓝图+材料 → 钥匙绑定设计 |
| `DesignDeskHintPayload` | →客户端 | 空手/无蓝图点设计台 | 物品栏上方提示“需要蓝图” |

注册集中在 `HaloOmniMotive.registerPayloads`。新 payload = 一个实现 `CustomPacketPayload` 的 record（`TYPE`+`STREAM_CODEC`+`handle`），模仿现有一个即可。

---

## 10. 客户端功能与键位

| 键 | 行为 | 谁 |
| --- | --- | --- |
| `J`（长按 3s） | 下车 | 司机与乘客 |
| `X` | 换到下一空闲座位 | 司机与乘客 |

- **HUD**：只有司机看到（右下仪表：速度表 `hud/0..56.png`、血条 `hp0..28`、侧向 G `g-6..6`、档位 r/d/n）。帧图在 `textures/hud/`。
- **镜头**：司机速度 >15km/h 后相机沿速度方向跟随（可鼠标自由视角，1s 无操作回中）；受击镜头 kick；第一人称随车 pitch/roll 倾斜；第三人称 advanced 追尾相机（Mixin）。
- **FOV**：速度到极速 +30°。

---

## 11. 常见修改速查（跟着做就能懂）

### 11.1 加一辆新车（复用现有物理/系统）

1. Blockbench 建模型/贴图/动画 → 放 `assets/<你的namespace>/geo|textures|animations`（内置包就用 `default_vehicle`）。
2. `packs/default_vehicle/data/base/<id>.json`：仿 `m12.json` 写 id/model/texture/animation/physics=`vehicle_wheel`/attachments/recipe/passenger。
3. 想让它能造：在对应 `attachments` 标签目录加配件文件（可复用现成配件或改）。
4. 本地化底盘名 `haloomnimotive.base.<id>` 加到两个 `lang/*.json`；配件显示名放 `assets/default_vehicle/lang/part/<id>.json`。
5. 跑游戏用 `/haloomi test` 前先确保磁盘包副本同步（§6.3 注意）。

### 11.2 调驾驶手感

改 `m12.json`/配件 JSON 的数值，无需改 Java：

- **动力/极速**：引擎 `engine` 扭矩曲线（`idle rpm`/`redline`/`torque`）、变速箱 `gearbox`（`gears`/`final drive`/`reverse ratio`/`shift time`）、涡轮 `turbo`（`boost`/起压/满压/`lag`）、轮胎 `wheel radius`。**换挡转速不用填**（由引擎功率峰值自动推导）。详见 [powertrain.md](powertrain.md)。
- **抓地/爬坡**：轮胎 `maximum lateral g`、`overcoming heights`。
- **转向**：底盘 `turning radius`、悬挂 `turning radius multiplier`、`high-speed steering lock`。
- **传动效率**：底盘 `engine efficiency`（只影响加速，不封顶极速）。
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
| partType | 配件所在文件夹名（`wheel`/`engine`/`suspension`/`other`…），也是实体 `parts` map 的键 |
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
