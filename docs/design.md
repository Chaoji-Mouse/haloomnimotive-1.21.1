# Halo OmniMotive 设计规范

本文档约定项目的**命名、代码分层、注册、包格式、配置与翻译键**等开发规范。标注「待设计 / 待决策」的内容尚未定稿。架构与物理类型系统见 [architecture.md](architecture.md)。

## 1. 命名规范

| 场景 | 约定 | 示例 |
| --- | --- | --- |
| Java 包 | 统一位于 `com.cmhh.haloomnimotive` 之下 | `com.cmhh.haloomnimotive` |
| Mod ID | `haloomnimotive`，全小写，符合 `[a-z][a-z0-9_]` | `haloomnimotive` |
| 注册 ID | 资源路径（path）使用 `snake_case` | `m12`、`banshee` |
| 资源命名空间 | 模组自带内容用 `haloomnimotive`；外部包用各自命名空间 | `haloomnimotive:entities/m12` |
| 载具资源 | 实体用载具内部名：模型 `geo/<id>.geo.json`、贴图 `textures/entity/<id>.png`、动画 `animations/<id>.animation.json` | `geo/m12.geo.json`、`textures/entity/m12.png` |
| 语言键 | 以 `modid.` 前缀组织 | `haloomnimotive.configuration.*` |
| 内容包数据键（JSON key） | 全小写、不含大写；多词用空格分隔 | `turning radius`、`engine efficiency`、`idle rpm`、`final drive`、`wheel radius`、`shift time`、`spin up ratio`、`magazine size`、`reload time`、`destroy blocks` |
| 常量类 | 注册常量集中定义，配合 `DeferredRegister` | 主类中 `public static final String MODID` |

## 2. 代码分层建议

> 待设计：包结构随开发阶段落地，以下为建议方向。

```
com.cmhh.haloomnimotive
├── core          # 载具核心框架：实体基类、物理类型抽象、注册体系、渲染接入
├── content       # 自带内容：Halo 载具包（模型/贴图/逻辑资源）
├── pack          # 内容包加载机制：扫描、定义解析、注册
├── client        # 客户端专属逻辑
└── （根包）       # 主类 HaloOmniMotive、客户端类、Config
```

> **现状注记**（实际包结构，与上面"建议方向"有出入，以实际为准）：内容包机制承担了原规划里 `content` 的角色，`core` 尚未单独抽出，载具实体直接放在 `entity/`。当前为：
>
> ```
> com.cmhh.haloomnimotive
> ├── block/ block/entity/ block/entity/client/   # 设计台 / 车床 方块与方块实体、模型渲染
> ├── command/                                     # /haloomi 调试命令
> ├── entity/ entity/client/                      # VehicleWheelEntity（物理主类）、弹丸实体、载具渲染与炮塔动画
> ├── item/ item/client/                          # 车钥匙、蓝图
> ├── menu/ menu/client/                          # 设计台 / 车床 容器菜单与界面
> ├── mixin/                                      # 原版输入与相机 mixin
> ├── network/                                    # 全部自定义网络包
> ├── pack/ pack/model/                           # 内容包加载（PackManager）与全部数据记录
> └── （根包）HaloOmniMotive / HaloOmniMotiveClient / Config / VehicleRiderInputEvents
> ```
>
> **载具物理全部集中在 `entity/VehicleWheelEntity.java`**（编排者 `runPhysicsAndMove` + `updatePhysics` 的 9 个子系统 + 动力总成辅助方法）。

## 3. 注册约定

- 沿用 NeoForge **`DeferredRegister`** 模式注册方块 / 物品 / 实体 / 创造标签等；
- 注册 ID 与命名规范见 §1。

### 3.1 ⚠️ 铁律：`VehicleWheelEntity` **不能新增任何 `SynchedEntityData` 字段**

**实测结论（在游戏里跑出来的，不是推断）：**

| 该类的 accessor 数量 | 结果 |
| --- | --- |
| **19（当前）** | 正常运行：世界能进、设计台能开、无报错 |
| **20（+1 个，加在哪儿都一样）** | `Entity.<init>` → `SynchedEntityData$Builder.build()` 抛 `IllegalStateException: Entity class VehicleWheelEntity has not defined synched data value N` |

**失败点在实体构造函数里**，所以与存档内容无关：载具创建不出来，**并且所有会碰到它的界面一起崩**（设计台的预览在 `VehicleViewport` 里直接 `new VehicleWheelEntity(...)`）。表现就是"车没了 + 打开蓝图站/设计台崩溃"。

**机制（已用字节码确认）：**

```java
// ClassTreeIdRegistry.define(cls)   发号 = getLastIdFor(cls) + 1，而该查询会“向上遍历父类”
//                                   → 原版 Entity 自己以 Entity.class 注册了 8 个（DATA_SHARED_FLAGS_ID .. DATA_TICKS_FROZEN）
//                                   → 所以本类 accessor 的编号从 8 开始（实测 [8, 9, … 26]）
// SynchedEntityData.Builder(entity) itemsById = new DataItem[最高 id + 1]
//                                   → 0..7 这些槽“本类永远填不到”
// SynchedEntityData.Builder.build() 遍历 itemsById，遇到第一个 null 就抛上面那个异常
```

**因此规则是：不要给这个类加同步字段**（不是"要加在末尾"——加在末尾也一样崩，这一点我先判断错了、又被实测推翻）。若确有状态必须让远端客户端看到，走 **`network/` 自定义包**，或从**已经同步的字段**推导。

> **真实事故（2026-10-08）**：给轮胎打滑加 `WHEEL_SPIN` 时先插在 `REVERSING` 之后（第 8 位），导致既有存档里的载具加载失败、设计台崩溃；**随后把它移到末尾仍崩**（`value 27`）。最终修复是**完全去掉该字段**，打滑视觉改为只服务本地驾驶员。两次都记在 devlog 里。

**落地要求**：任何"想加同步字段"的念头，**先停下来**——先确认远端是否真的需要它；需要就走自定义包。改动后要实测进入世界并打开设计台。

## 4. 内容包格式约定

> 结构见 [architecture.md](architecture.md) §4。**完整字段规范**见 [m12datasample.md](m12datasample.md)（底盘）与 [attachmentsdatasample.md](attachmentsdatasample.md)（配件）——下面只是速览。调教系统仍待设计。

- **底盘规格** `data/base/<id>.json`（驱动主模型 + 底盘属性 + 配件目录 + 配方）：
  ```json
  { "id": "m12", "model": "default_vehicle:geo/m12.geo.json",
    "texture": "default_vehicle:textures/entity/m12.png",
    "animation": "default_vehicle:animations/m12.animation.json",
    "mass":3000, "health":100, "reliability":0.5, "physics":"vehicle_wheel",
    "turning radius":8,
    "engine efficiency":1,
    "breaking efficiency":1,
    "high-speed steering lock":{"trigger speed ratio":0.5,"max lock ratio":0.7},
    "attachments":{ "<标签>": {"bone":"骨"或{6轮骨}, "appearance cover":"骨", "visibility":bool, "incompatible":["标签"]} },
    "recipe":["minecraft:iron_block 3"] }
  ```
  - `mass/health/reliability` 是**底盘基础值**，最终 = 底盘 + 已装配配件之和（reliability 钳 ≤100%）。
  - `reliability` 伤害减免率（比例，可为负），按伤害类型 × 系数：远程/未知 ×1、近战 ×0.8、爆炸 ×0.2。
    同时是**随机功能受损**的门槛系数：核心单次受伤 ≥ `受伤前血量 × reliability` 时随机抽一个异常
    （着火 / 燃油泄漏 / 电子设备损坏 / 传动系统损坏），见 [devlog.md](devlog.md) 的"载具随机功能受损系统"
    与 `VehicleWheelEntity.Malfunction`；`reliability` 被钳到 [0,1] 参与该判定，所以 0 或负值 = 挨打就坏。
    门槛用的是**受伤前**的当前血量而不是最大值，所以越残的车越容易再坏。该值还决定殉爆概率
    （`1 - reliability`）与殉爆威力。
  - `attachments` 是此底盘**允许的配件标签目录**：`bone`（字符串=单骨；对象=轮子 6 骨：`left/right front/rear steering wheel` + `left/right wheel`）、`appearance cover`（恒显示的外观覆盖骨，配 `visibility:false` 隐藏配件模型）、`incompatible`（不兼容的**标签**列表）。无 `bone` 的标签默认 `visibility:false`。
  - `passenger` 座位数组（可选）：`[{"position":[x,y,z], "is driver":bool, "incompatible":[标签], "prerequisites":[标签], "turret index":槽位号, "yaw min":度, "yaw max":度, "advanced first-person":bool, "advanced first-person offset":{position:[x,y,z], bone:"骨"}, "advanced third-person":bool, "advanced third-person offset":{anchor:[x,y,z], distance:格, bone:"骨"}}]`——`position` 为座位相对载具原点的本地偏移（格）；`is driver` 驾驶座（须为第一个）；`incompatible` 为装配后使该座失效的配件标签（如炮塔占位）；`prerequisites` 为必须全部装配该座才可用的配件标签（如后保险杠）；`turret index`（可选）为该座可操作的炮塔槽位号，对应炮塔标签的 `index`，缺省 -1 = 非炮手；`yaw min`/`yaw max`（可选）把骑手视线钳到该区间，`yaw max < yaw min` 时为"后半圈"反向弧；`advanced first-person`+`advanced first-person offset` 开启后该座第一人称把镜头绑到车体指定骨偏移处并随车倾斜（旧名 `use advanced first-person` 仍兼容，新数据请用新名）；`advanced third-person`+`advanced third-person offset`（anchor 旋转中心 + distance 退后距离）仅影响第三人称背面视角。载具可载人数 = 可用座位数；缺省 → 单驾驶座。格式详见 [m12datasample.md](m12datasample.md)。
- **配件** `data/attachments/<part>/<id>.json`：
  ```json
  { "id":"offroad", "tag":"medium wheel",
    "model":"default_vehicle:geo/appearance/wheel_offroad.json",
    "texture":"default_vehicle:textures/appearance/wheel_offroad.png",
    "bones":["wheelR0Turn","wheelL0Turn","wheelR1","wheelL1"],
    "mirrorBones":["wheelL0Turn","wheelL1"],
    "mass":120, "health":0, "reliability":0 }
  ```
  `tag` = 底盘 `attachments` 里的标签（决定骨绑定/可见性/不兼容）；`bones`/`mirrorBones` 为**通用回退绑定**（底盘目录无该标签 bone 时用）；`mass/health/reliability/tank size` 累加到最终值。**物理属性**按配件类型（详见 [attachmentsdatasample.md](attachmentsdatasample.md)、物理 [new-physics.md](new-physics.md)、动力总成 [powertrain.md](powertrain.md)）：
  - 轮胎：`lateral friction` / `longitudinal friction`（轮式摩擦椭圆两半轴；旧 `maximum lateral g` 已删除）、`overcoming heights`（爬坡）、`wheel radius`（滚动半径 → 参与齿比）
  - 引擎：`engine`（`idle rpm`/`redline`/`torque` 扭矩曲线）+ `fuel`/`max fuel consumption`；`acceleration phase` 为**无变速箱时的回退曲线**
  - 变速箱：`gearbox`（`gears`/`final drive`/`reverse ratio`/`shift time`）
  - 强制进气：`turbo`（`boost`/`spin up ratio`/`full boost ratio`/`lag`/`dump lag`/`coast`/`shift drop`；两个比例都相对红线，`lag` 0 = 无迟滞即机械增压）
  - 悬挂：`turning radius multiplier`/`high-speed steering lock`
  - 电子设备：`electronic stability`；炮塔底座：模型 + `attachments` 子槽 + 可选 `yawspeed` 等；武器（子槽）：`weapon`/`view`/`muzzle`/`crosshair`/可选 `yawspeed` 等（三层逐字段以最深一层为准）

  `model`/`texture` 可省略（`visibility:false` 的配件靠底盘骨作外观覆盖——引擎、变速箱、涡轮这类内部件就是这样）。
- **解析链**：实体 NBT `vehicle` + `parts`（新蓝图键为槽位 tag；旧 `{partType: id}` 兼容）→ `PackManager.resolve(vehicleId, parts)` → 底盘 + 已装配配件 → 最终属性与渲染绑定。
- **命名空间冲突**：`custom_pack` 后列包覆盖前列（`default_vehicle` 默认在前）。
- **包资产加载**：以**包根目录**为资源根注册客户端资源包（`AddPackFindersEvent`，见 [architecture.md](architecture.md) §4.2）；model/texture 用包命名空间。标准布局是 `<pack>/pack.mcmeta` + `<pack>/assets/<ns>/`；旧布局 `<pack>/assets/pack.mcmeta` 仍兼容。
- **待设计项**：调教系统、错误降级细化。

## 5. 配置与翻译键规范

- 配置：使用 NeoForge `ModConfigSpec`，现有骨架见 `Config.java`；
- 翻译键：配置项键前缀 `haloomnimotive.configuration.*`，与 `en_us.json` 保持一致。当前维护六套主语言文件：`en_us` / `zh_cn` / `ar_sa` / `fr_fr` / `ru_ru` / `es_es`，**键集与 `%s`/`%1$s` 占位符必须逐键一致**；内容包的配件显示名 `lang/part/<id>.json` 同样写这六种语言（缺省回退 `en_us`）。

## 6. 移植约定（Halo 载具包）

- 从 halovehicle 移植时，模型 / 贴图 / 音效资源与代码逻辑拆分为**内容资源**与**框架代码**两部分；
- 内容资源归入内容包，框架代码对接 `core` 包接口；
- **待决策**：各 Halo 载具的移植顺序与对接点清单（见 [roadmap.md](roadmap.md)）。
