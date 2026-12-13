# `animation info`（动画规范）

> 相关：[attachmentsdatasample.md](attachmentsdatasample.md)（配件字段总表）、[m12datasample.md](m12datasample.md)（底盘槽位）、
> [m12-animation.md](m12-animation.md)（骨骼/旋转约定与车轮程序化动画）、[turret-view.md](turret-view.md)（炮手视角）。

## 0. 一句话

**炮塔转不转、炮管俯不俯仰、放哪个 clip，都由 `animation info` 决定，不再写死在代码里。**

## 1. 为什么要这个字段

在它出现之前，旋转是硬编码的：

| 位置 | 旧行为（硬编码） |
| --- | --- |
| `VehiclePartLayer.renderPart` | 凡是"这站台的挂载件"，一律把顶层骨按站台 yaw 转 |
| `TurretPartAnimation.applyAim` | 一律把 `barrel*` 直接子骨按 pitch 转 |
| `TurretPartAnimation` | clip 名写死 `idle` / `fire`，`reload` 根本没实现 |
| `VehicleWheelModel` | 只有车轮会动，底盘上任何骨骼都不会随瞄准转 |

于是出现两类问题：

1. **想做"固定炮座"或"固定仰角发射架"就做不到** —— 代码总会把它转起来；
2. **没有模型的挂载件（m808 的座位架、m274 的迷你炮塔）带不动底盘几何** —— 座圈/炮塔壳画在底盘模型里，
   代码只转"配件模型"，所以瞄准时炮塔底座和炮管脱节。

`animation info` 就是这两件事的数据开关。

## 2. 字段速查

```json
"animation info": {
  "idle":   "idle",
  "fire":   "fire",
  "reload": "reload",
  "roll yaw":   true,
  "roll pitch": true
}
```

| 键 | 类型 | 缺省 | 含义 |
| --- | --- | --- | --- |
| `idle` | string | `"idle"` | 不射击时的**循环** clip 名（动画文件里的名字） |
| `fire` | string | `"fire"` | 扣扳机时播放的 clip 名 |
| `reload` | string | `"reload"` | 装填时播放的 clip 名 |
| `roll yaw` | bool | `true` | 该模型**顶层骨**是否跟随站台的炮塔水平回转（yaw） |
| `roll pitch` | bool | `true` | 该模型**名字以 `barrel` 开头的直接子骨**是否跟随炮管俯仰（pitch） |

三个 clip 键写的都是**动画文件里的 clip 名**，不是固定关键字 —— 想叫 `cannon_fire` / `mg_fire` 都行。
`roll` 两个键是**授权**（permission），不是开关量：`true`/不写 = 跟随；`false` = 锁死在该轴。

## 3. 写在哪（三层 + cover）

`animation info` 可以写在四个位置，**逐字段合并、最深一层优先**（和 `yawspeed`/`view` 完全同一套规则）：

| 层 | 位置 | 作用对象 |
| --- | --- | --- |
| 底盘槽位 | `data/base/<id>.json` → `attachments.<标签>.animation info` | **该槽位绑定的底盘骨**（见 §4）+ 该槽装配件的默认值 |
| 炮塔底座配件 | `data/attachments/turret/<id>.json` 顶层 | 底座自己的模型 |
| 武器配件 | `data/attachments/weapon/<id>.json` 顶层 | 武器自己的模型 |
| 槽位 `cover` | `... "cover": { "animation info": {...} }` | 该槽位**强制覆盖**所装配件（比配件自己的优先级更高） |

合并示例（m12 的三层炮塔）：

```
底盘槽位 "vertical turret"   （没写）
  → vertical_turret 底座      "roll yaw": true
    → m41hmg 武器             "roll pitch": true
```

最终：底座吃 yaw、武器吃 pitch —— 各转各的，互不叠加。

⚠️ **`cover` 层也能覆盖 `roll yaw` / `roll pitch`，但那只管"配件自己的模型"**。它**不会**让底盘骨转：
底盘骨转向只认**槽位自己的** `animation info`（§4），因为 cover 的语义是"槽位强制配件"，不是"槽位自己动"。

## 4. 底盘骨跟随炮塔（无模型挂载件）

这是本字段最特别的一条：**槽位**写 `"roll yaw": true` 时，该槽位绑定的**底盘骨**会跟着该槽位的
`index` 那一条武器站的 yaw 转。

生效条件（三条同时满足）：

1. `animation info` 写在**槽位**上（`attachments.<标签>.animation info`），不是配件文件里；
2. `"roll yaw": true`（必须显式写，缺省/不写**不会**让底盘骨动）；
3. 该槽位装的东西**没有可见模型**（`"visibility": false`，或配件根本没有 `model`）——
   否则就是"配件自己已经转了，底盘骨再转一次"的双重旋转。

典型用途：m808 的 `extra seats` 槽位。

```json
"extra seats":{
  "bone":"turret2",
  "appearance cover":"turret2_base",
  "animation info":{ "roll yaw": true },
  "visibility":false,
  "index":1,
  ...
}
```

座架本身没有模型（靠 `appearance cover` 显示底盘的 `turret2_base` 座圈），炮装在 `turret2_weapon` 上。
加了这行之后：**座圈（底盘几何）+ 炮**一起跟着 1 号站转，不再是"炮转、座圈不动"。

## 5. clip 播放规则

| 状态 | 播放 | 时间轴 |
| --- | --- | --- |
| 装填中 | `reload` | 由同步的**装填进度 0..1** 直接驱动（`t = progress × clip 长度`），装填完 clip 刚好走完 |
| 扣扳机 | `fire` | clip 自己写了 `"loop": true` → 按住扳机循环；**没写 loop** → 每发重放一次 |
| 其它 | `idle` | 循环（按实体 tick 取模） |

几点必须知道：

- **`reload` 会盖过 `fire`**：一边装填一边扣扳机时先播装填（真实枪械也是如此，装填没完打不出下一发）。
- **一次性 `fire` clip 不会在扳机按住期间反复甩**：0.27 s 的后坐 clip 配 600 rpm 的枪，
  以前是每 0.27 s 重放一次（看起来像卡住），现在只在每发后的窗口内播放。
- 三个 clip 都可以缺：文件里没有该 clip 名时**安全降级**为"只转不播"，不会报错。
- 支持的关键帧通道：`rotation`（度）、`position`（模型单位）、`scale`。**不支持** `effects`/音效关键帧。

## 6. 常见坑

1. **clip 名写错不会有任何报错**，只是那一段动画不播。查的时候先看动画文件里的 `animations` 键名。
2. **`roll pitch` 认的是"名字以 `barrel` 开头的直接子骨"**，不是任意后代骨。
   武器模型如果根骨就叫 `barrel`（`turret_gau` 等）而俯仰轴是更深的骨，需要改模型或改用 `roll yaw` 方案。
3. **同一个轴不要两层都授权**。底座 `roll pitch: true` + 武器 `roll pitch: true` 时，只有底座那层真正转
   （武器是画在底座的 pose 里的，跟随即可）；但如果两层都想"自己转"，就会叠加。
4. **底盘骨转向（§4）需要 `index`**：没有 `index` 的槽位视为 0 号站，会和主炮一起转。
5. **老数据完全兼容**：不写 `animation info` = 旧行为（clip 名 `idle`/`fire`/`reload`，两轴都允许）。

## 7. 代码位置

| 职责 | 文件 |
| --- | --- |
| 数据记录 + 逐字段合并 | `pack/model/AnimationInfo.java` |
| JSON 解析（配件/槽位/cover 三处） | `PackManager.parseAnimationInfo` / `parseCoverAnimationInfo` / `effectiveAnimationInfo` |
| 解析结果载体 | `AttachmentBinding.animationInfo` / `WeaponMount.animationInfo` / `WeaponEntry.animationInfo` |
| 底盘骨跟随站台 yaw | `PackManager` 收集 `ResolvedVehicle.stationBones` → `VehicleWheelModel.applyStationBones` |
| 部件旋转授权 | `VehiclePartLayer.renderPart` / `renderChild` |
| clip 播放器 | `TurretPartAnimation` |
| 装填进度 / 射击时钟同步 | `VehicleWheelEntity`（`WEAPON_AMMO` 内的 `rp` / `sl`） |
