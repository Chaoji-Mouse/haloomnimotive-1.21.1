# M12 载具物理（数据驱动版）

> 现行物理设计。旧的 [physics.md](physics.md) 已归档（S1-2 早期版）。本版把全部可调物理参数改为**内容包数据驱动**（见 [m12datasample.md](m12datasample.md) 底盘 / [attachmentsdatasample.md](attachmentsdatasample.md) 配件），并把 `updatePhysics` 拆成**模块化子系统**。
>
> **动力总成（引擎 / 变速箱 / 涡轮）已单独成篇 → [powertrain.md](powertrain.md)。** 本文 §1、§3、§7 只保留与整体物理的衔接关系，细节一律以那篇为准。

## 1. 数据驱动物理属性

载具的物理由**底盘（`data/base/<id>.json`）+ 已装配配件（`data/attachments/<part>/<id>.json`）**聚合而成（`PackManager.resolve` → `VehicleWheelEntity.applyResolvedAttributes`）：

| 属性 | 来源 | 说明 |
| --- | --- | --- |
| 质量 mass | 底盘 + Σ(配件 mass × 目录 number) | 轮胎按 `number`（如 4 个）× 单轮质量 |
| 最大生命 | 底盘 + Σ 配件 | `getMaxHealth()` 实例 |
| 可靠度 | 底盘 + Σ 配件（钳 ≤100%） | 伤害减免，按伤害类型 ×系数 |
| 油箱 tank size | 底盘 + Σ 配件 | 只聚合，燃料扣油 S2 再做 |
| **转向半径** | 底盘 turning radius × 悬挂 multiplier | 影响 ω、轮子视觉转向角 |
| **高速锁舵** | 悬挂（有则用）→ 底盘 → 默认 0.5/0.7 | `steerSpeedDamp`：触发速度比 + 极速保留比 |
| **电子稳定** | 电子设备 `electronic stability` | 甩尾时按速度-方向夹角（slide 角，度）对**正打**（with-turn）转向**锁舵**（打舵目标 × 灵敏度）；节点间线性、两端钳制，首节点必须 `sensitivity:1`；反打不受影响 |
| **抓地极限** | 轮胎 `maximum lateral g`（默认 1.0） | 甩尾进入阈值；恢复 = ×0.5 |
| **爬坡高度** | 轮胎 `overcoming heights`（默认 2） | `maxUpStep` |
| **轮胎半径** | 轮胎 `wheel radius`（默认 0.35） | 动力链最后一环：车轮转速 × 半径 = 车速。换轮胎会改变极速（[powertrain.md](powertrain.md) §2.7） |
| **引擎扭矩** | 引擎 `engine`（`idle rpm` / `redline` / `torque`） | 转速 → 扭矩（N·m）曲线，是**新**动力模型的本体 |
| **变速箱齿比** | 变速箱 `gearbox`（`gears` / `final drive` / `reverse ratio` / `shift time`） | 换挡转速由引擎功率峰值自动推导，不填 |
| **强制进气** | `turbo`（`boost` / `spin up ratio` / `full boost ratio` / `lag`） | 引擎扭矩的倍率；单涡轮 / 双涡轮 / 机械增压共用该槽位。两个转速是**红线的比例**，所以同一件适配任何引擎；`lag 0` = 机械增压（无迟滞） |
| **引擎曲线（回退）** | 引擎 `acceleration phase` | **只有没装变速箱时才用**：W 加速按速度段线性插值；末段 0 = 极速 |
| **引擎效率** | 底盘 `engine efficiency`（默认 1，≥0） | **传动效率**：只乘在轮上力上，**不再封顶极速**；并通过推力决定**坡度爬坡极限的动力腿**（语义见 [powertrain.md](powertrain.md) §4.2，爬坡见 §4） |
| **制动效率** | 底盘 `breaking efficiency`（默认 1，≥0；也接受 `braking efficiency`） | 乘在**自然滑行减速与刹车**上（含手刹、倒车踩 W 刹停、甩尾侧向刮擦）：>1 刹得更狠、滑行更短，<1 反之。与引擎效率**分开** |
| **燃料** | 引擎 `fuel` / `max fuel consumption` + 底盘/配件 `tank size` | 已生效：油箱按 `tankSize`（mB，`electric` 为 FE），每 tick 按 `maxFuelConsumption × 车速/极速` 扣油，见下 |
| **极速** | 有变速箱时 = 末挡到红线；否则 = 引擎曲线末段速度 | 见 [powertrain.md](powertrain.md) §2.6 |

**燃料系统（2026-10-30 落地）**：

- **容量**：`tankSize`（底盘 `tank size` + 配件之和）。`tankSize <= 0`、`max fuel consumption <= 0` 或引擎没写 `fuel` → 该车**没有燃料系统**，永不耗油（旧包行为）。
- **新车的油箱是满的**；之后按存档的 `fuel` 标签续存。
- **消耗**：每 tick `maxFuelConsumption × min(1, |speed| / maxSpeed)`，即"静止不耗、极速时达到数据里的最大值"（`max fuel consumption` 的注释本来就是这么写的）。只在该车 `isEngineRunning()` 时消耗。
- **见底**：油箱为 0 → `isEngineRunning()` 为 false（引擎熄火、没有推力），司机收到一次"燃油耗尽"提示。
- **加油**：贴在 `studio_base` 地板上的**加油站**每 20 tick 给自己那层地板上的**所有**载具加 400（mB 或 FE）；只加与该载具引擎 `fuel` 匹配的油种（柴油/汽油/电力），且只从站里抽走油箱还装得下的量。加油站自己会 tick，所以没有工作室控制台也能加油。
- **创造模式**：司机是创造模式时不扣油（油箱不变）。
- **同步**：油量存在既有 `WEAPON_SELECTION` 复合标签的 `fuel` 键里（向上取整），所以司机的客户端能在**同一 tick** 和服务器一起判定熄火，无需新增 `SynchedEntityData`。

## 2. 模块化物理（VehicleWheelEntity）

`runPhysicsAndMove` 为编排者（物理 + 重力 + move + 碰撞 + 粒子），`updatePhysics` 拆为 9 个子系统私有方法：

| 子系统 | 职责 |
| --- | --- |
| `updateSteering` | yawRate：抓地线性爬升 + 甩尾混合（指数逼近 driftOmega、惯性、反打阻力）+ 电子稳定（甩尾按 slide 角对正打锁舵）；视觉 steerAngle |
| `updateSlipAndDrift` | slip 累积 + 甩尾状态机（进入阈值 = 抓地极限，恢复 = 抓地极限 ×0.5；**手刹可无条件强制进入并保持**） |
| `updateLongitudinal` | 前向/刹车/倒挡；**W 用动力总成 `driveAccel()`（有变速箱）或引擎曲线 `getAcceleration(speed)`（回退）**；**S 刹车 `brakeAccel()`（抓地力×重量）**；换挡状态机也在这里（`updateGear`）；**手刹分支先于驱动分支**（切断动力 + 后轮抱死减速） |
| `updateTurnDrag` | 转弯掉速 `系数 × speed × \|yawRate\|` |
| `updateLateral` | 侧向衰减（甩尾按 `brakeAccel()`，手刹时再 ×`HANDBRAKE_LATERAL_GRIP`）/ 抓地锁定 |
| `rebuildVelocity` | 速度/方向重建（极速封顶） |
| `updateRecovery` | 甩尾恢复指数缓出对齐车头 |
| `updateWallClamp` | 贴墙速度投影 |
| `updateGForces` | G 力 + 广播动画状态 |

## 3. 引擎加速曲线（已降级为回退路径）

> **现行动力模型是"扭矩曲线 × 齿比"，见 [powertrain.md](powertrain.md)。** 本节描述的曲线只在**没有变速箱**（或引擎没写 `engine` 块）时生效，保留它是为了让旧存档与第三方包逐 tick 行为不变。

`acceleration phase`：速度节点（km/h）→ 加速度（m/s²，参考质量 3000kg）。节点间线性插值，末段加速度 0 = 极速。

```json
"acceleration phase": [
  {"speed":0,"acceleration":2.5},
  {"speed":99,"acceleration":2.5},
  {"speed":100,"acceleration":0}
]
```
- `getAcceleration(speedMs)`：插值（速度 km/h 换算）；`getMaxSpeed()` = 末段速度。
- 无引擎时用默认平坦曲线 `[{0,2.5},{100,0}]`（手感≈早期 ACCEL 2.5 / 100km/h）。
- 装了变速箱之后这套曲线被**完全绕过**（`Powertrain` 取代它作为推力来源），但它仍然留在引擎数据里作为兜底。

## 4. 轮胎抓地与爬坡

- `maximum lateral g`：甩尾**进入**阈值（满舵意图 G 超过它 → 打滑）；**恢复**阈值 = ×0.5（侧滑角对应 G 低于它且未转向 → 抓地）。
- `overcoming heights`：`maxUpStep`（原版踏步自动爬的最大高度；>2 格为墙）。这是**台阶**能力，不参与坡度极限。
- **坡度爬坡极限** = `min(抓地上限 atan(mu), 动力上限 atan(a_drive/g − Crr))`（`GradePhysics.maxClimbGradeDeg`）：
  - 抓地这条腿只看 `maximum lateral g`；
  - 动力这条腿的 `a_drive` 是**峰值扭矩 × 1 挡齿比 × engine efficiency / (轮胎半径 × 质量)**（`Powertrain.maxDriveAccel`），所以**发动机效率、齿比、质量**都会压低爬坡极限；
  - 设计台"爬坡极限"显示这个 min；实际物理里两条极限本来就分别由 `applyTractionLimit`（抓地）与坡度阻力/推力（动力）自然生效。详见 [grade.md](grade.md) §5.1。

## 5. 悬挂

- `turning radius multiplier`：底盘转向半径 × 该值（1 = 不变）。
- `high-speed steering lock`：`trigger speed ratio`（触发速度百分比）、`max lock ratio`（极速时保留的最大舵比例）。随速度从触发点到极速线性衰减打舵能力（含打舵速度）。

## 6. 可靠度（伤害减免）

`reliability`（比例，可为负）按伤害类型 × 系数：
- 爆炸 ×0.2、近战（直接非投射物）×0.8、远程/未知 ×1。
- 最终减免 = Σreliability × 系数，钳 ≤100%；负值 → 受伤更多。

## 7. 其余（重量 / 抓地力 / 制动效率缩放）

刹车、自然减速、倒挡、甩尾转向惯性、G 力倾斜等——现在按**载具重量**（部分还按**轮胎抓地力**与**底盘制动效率**）缩放，其余保持原手感（旧常数即 `REF_MASS=3000` 参考值）：

- **刹车** `brakeAccel()`：`BRAKE_REF(11) × (抓地力 maxLateralG / REF_GRIP=1.0) × (REF_MASS/mass) × breaking efficiency`。
  抓地越差、越重、制动效率越低，刹车越弱；m12（0.8g / 2865kg / 制动效率 1）≈ 9.2 m/s²，比旧固定 8.0（→ ~8.4）**略强**。甩尾侧向掉速、手刹（×0.55）也用同一刹车，所以一起跟随制动效率。
- **自然减速** `NATURAL_DECEL`(2.5) 按质量缩放（`massScaled`）**再乘 breaking efficiency**：越重、制动效率越低滑行越远。
- **不跟随制动效率的阻力**：坡道/平地滚阻（`GradePhysics`，轮胎变形的物理）与转弯掉速（`TURN_DRAG_COEFF`）属于地形/几何阻力，仍按重量/抓地/车速计算。
- **倒挡**：有变速箱时速度上限 = **倒挡齿比到红线的车速**（由 `reverse ratio` 推导，不再是固定的"极速 1/6"）；无变速箱时仍是极速的 1/6。倒挡**只有"加速"这一支走齿比**，W（刹停）与滑行仍是常量，按质量 **与 breaking efficiency** 缩放。详见 [powertrain.md](powertrain.md) §2.6。
- **两个效率是分开的**：`engine efficiency` 只乘驱动推力（动力总成内部/回退曲线的速度节点），`breaking efficiency` 只乘滑行与刹车；互不影响。
- **甩尾转向惯性**：甩尾响应常量（`DRIFT_STEER_INERTIA`/`DRIFT_COUNTER_RESISTANCE`/`DRIFT_LOW_INERTIA_RESPONSE`）按质量缩放——越重惯性越大、甩尾越"钝"。
- **G 力倾斜** `tiltDegPerG()`：参考 6°/g × (REF_MASS/mass)——越重倾斜越小（更稳）；m12 ≈ 6.3°/g 维持原手感。
  - `motorcycle center of gravity: true`（高重心两轮车）只把 **G 力侧倾**反向（压弯）；地形侧倾仍按地面，不做反向。
- 仍为固定常量的：转向爬升率、转弯掉速、滑移累积/衰减、抓地恢复、胎烟/碰撞伤害等（数据化收益低，保持原手感）。
- 重力/攀爬/碰撞/客户端预测等见旧 [physics.md](physics.md)（归档）。

## 8. 电子稳定（电子设备配件）

`balanced electronic devices` 配件提供电子稳定（`stabilitySensitivity`）：甩尾时检测**速度方向与车头方向的夹角**（slide 角，度），按 `electronic stability` 曲线对**正打**（with-turn）转向**锁舵**——把打舵目标（omega/driftOmega）× 灵敏度，即甩尾中向滑移方向最多能打的转向角被限制（灵敏度 1 = 不锁，越小锁越狠）；**打舵响应速度不变**（这是锁舵，不是改灵敏度线性）。节点间线性、两端钳制，**首节点必须为 `sensitivity:1`**（小夹角不锁）。反打（counter-steer）与松开不受影响。

- 示例曲线 `[{angle:20,sensitivity:1},{25,0.3},{35,0.3},{40,0.5}]`：slide ≤20° 正打不锁 → 20–25° 打舵目标线性降到 30% → 25–35° 维持 30%（甩尾中最多只能打 30% 舵，防甩过头）→ 35–40° 回升到 50%（可维持大角度甩尾）。
- 只作用于**甩尾时**的正打；抓地状态与反打救车保持原手感。不装该配件 = 无电子辅助（原手感）。

## 9. 手刹（驾驶中按住空格）

按住**空格**（原版跳跃键）即拉手刹，松开恢复。它同时做三件事：

| 效果 | 实现 | 说明 |
| --- | --- | --- |
| **切断动力** | `updateLongitudinal` 的手刹分支先于 W/S/倒挡分支返回 | 驱动推力一律为 0，W 不能前进、S 不会挂倒挡；`throttleLevel` 为 0，引擎音效进入松油门状态 |
| **引擎怠速** | `updateEngineSpeed(..., handbrake)` 的目标转速改为 `idleRpm()` | 离合器分离，转速不再随齿比/车速；松手后按显示缓动回到 `rpmAt(速度, 当前挡)`。这是动力总成的第三种转速状态，见 [powertrain.md](powertrain.md) §1.3 |
| **强制打滑** | `updateSlipAndDrift` 的 `handbrakeHolding` | 车速 > `STOP_DRIFT_SPEED`（0.5 m/s）且非倒挡时**直接**进入 `drifting`，不需要先积累 slip；按住期间禁止正常甩尾退出；侧向抓地按 `HANDBRAKE_LATERAL_GRIP`（0.35 × `brakeAccel`）衰减，所以打方向时车尾持续外甩 |

- **减速**：后轮抱死，按 `HANDBRAKE_BRAKE_RATIO`（0.55 × `brakeAccel`）减速。它比脚刹弱（只锁后轴），坡道上重力仍可能压过它；速度低于 0.5 m/s 后不再维持打滑状态，只按抱死减速。
- **烟**：打滑状态服务端本就在四轮撒胎烟；直线抱死时 slide 角≈0，所以手刹状态把每轮烟量下限抬到 `HANDBRAKE_SMOKE_COUNT`（2），保证“抱死也在冒烟”。打滑声仍按 `drifting` 的上升沿触发（只有本地驾驶者能听到，见 [engine-sound.md](engine-sound.md)）。
- **输入来源**：读取驾驶者的原版 `jumping` 标志（默认空格；若玩家改了跳跃键，手刹跟随该键）。`LocalPlayer` 每 tick 把 `input.jumping` 写进该字段，服务端通过 `ServerboundPlayerInputPacket` → `ServerPlayer.setPlayerInput` 收到同一位；因此驾驶端预测与服务端权威读的是**同一个已同步输入**，不需要新增网络包。`LivingEntityJumpingAccessor` 只负责读 `LivingEntity` 的 protected `jumping` 字段。
- **远端旁观**：手刹状态本身不同步，也没有必要——引擎转速/油门/车速都已同步，胎烟由服务端生成；`isDrifting()` 与既有甩尾一样只服务本地驾驶者的打滑声。不要为它新增 `SynchedEntityData`（本类字段数已到上限，见类内警告）。

## 10. 转向轴（`turning wheel locators`）

底盘 JSON 的可选字段：

```json
"turning wheel locators": [[-1.345, 0, 2.315], [1.345, 0, 2.315]]
```

- 这些是**会转向的轮子**的车体局部坐标；数量 >= 1，不要求是 4 个。
- 它们的**平均 x/z** 是车体转向的 **yaw 轴**（`steeringAxisLocal`）。
- 车身绕该轴旋转，而不是绕实体原点：旧 yaw → 新 yaw 时，实体原点需要平移
  `R(−oldYaw)·P − R(−newYaw)·P`，其中 `P` 是转向轴局部坐标。该平移在
  `updateSteering` 里算好、由 `runPhysicsAndMove` 加进本 tick 的水平位移，所以仍然经过
  正常 `move()` 碰撞，不会瞬移穿墙。
- 由此得到一个干净的性质：**转向轴点本身按 `speed × DT` 沿速度方向前进**，车身只是绕它转。
  （原点位移 = 速度位移 + 轴补偿；轴点位移 = 原点位移 + R(new)P − R(old)P = 速度位移。）
- 不写 / 写空 / 全坏 → 回退到全部 `wheel locators`；对称四轮布局的中心就是原点，因此旧包行为不变。
- m12 的 `turning wheel locators` 写了全部 4 个（四轮转向），中心在原点；m274 只写前 2 个，
  中心在**前轴中点**，车身会绕前轴转。
- 视觉车轮的转向骨仍各自绕自己的 Y 轴转（`VehicleWheelModel`）；本字段只决定**车身/物理的 yaw 轴**。

## 11. 履带物理（`vehicle_track`）

> 适用底盘：`"physics": "vehicle_track"`（默认包的 m808 天蝎号）。载具仍是同一个 `vehicle_wheel` 实体，
> `physics` 只选择**驱动模型**；动力总成、坡度、牵引力上限、碰撞/破坏、座位、炮塔与音效全部共用。
> 轮式物理见 §1–§10，本节只写履带不同的部分。

### 11.1 数据字段

```json
"physics": "vehicle_track",
"track locators": [[-3.86, 0, 6.5], [3.86, 0, 6.5], [-3.86, 0, -6.5], [3.86, 0, -6.5]],
"dual-flow transmission": true,
"visual wheel radius": 0.45
```

| 字段 | 说明 |
| --- | --- |
| `track locators` | 履带接地点（车体局部 `[x,y,z]`），数量 >= 1。左右两侧的**平均 x 之差** = 履带中心距（gauge），所有接地点的**平均 x/z** = 车身 yaw 轴；地形俯仰/侧倾、履带烟尘也用它。不写/写空 → 回退 `wheel locators`（旧包行为不变） |
| `dual-flow transmission` | `true` = 双流转向（转向泵与行走驱动共用引擎，两履带可反向，**能原地中心转向**）；`false`/不写 = 离合-制动转向（需要车速，转向时掉速） |
| `visual wheel radius` | 负重轮动画半径（格），决定履带视觉转速 |

履带配件（tag 一般写 `track`）与轮胎一样提供 `maximum lateral g`（纵向附着基准）、`overcoming heights`、`wheel radius`（齿比用）。
它在底盘目录里的 `bone` 对象**每个槽位可以写骨骼数组**：m808 的 `"left wheel"` 绑 11 个负重轮、`"right wheel"` 绑另外 11 个，
`number` 用于质量按条数计数（m808 是 4）。

### 11.2 运动模型

- 车身速度 = 两条履带速度的**平均**；yaw rate = (vL − vR) / gauge。
- 转向目标 ω 按传动形式：
  - **双流**：`TRACK_STEER_OMEGA × (TRACK_STEER_IDLE + (1 − TRACK_STEER_IDLE) × 油门)`。默认 1.1 rad/s（≈63°/s）为满舵上限：怠速保留 50%（0.55 rad/s ≈ 31.5°/s），全油门给满。所以怠速也能原地慢慢转，给油转得更快。
  - **离合-制动**：`min(|v| / turning radius, OMEGA_CAP × 高速锁舵)`，停车不能转。
- yaw 复用轮式的积分器（`STEER_RAMP_RATE` 斜坡 + 转向轴补偿），车身绕 `track locators` 的中心旋转。
- 转向的代价（三条同时生效）：
  - **动力分流**：轮上推力 × `1 − TRACK_STEER_POWER_SPLIT × |ω| / ω_max`（默认 0.35，满舵时掉 35% 推力）；
  - **履带刮擦**：`TRACK_SCRUB × |ω|`（默认 1.0 m/s² 每 rad/s）；离合-制动再额外 `TRACK_BRAKE_STEER_DECEL`（3.5 m/s²）；
  - 原有转弯阻力 `TURN_DRAG_COEFF × v × |ω|` 不变。
- 纵向复用 `updateLongitudinal`（W/S/倒挡/手刹/坡度/换挡/牵引力）。履带的纵向附着上限 = `TRACK_LONGITUDINAL_GRIP_SCALE`（1.30）
  × `maximum lateral g` × g（轮胎是 1.15）。
- 横向**不进入轮胎甩尾状态机**（`drifting` 恒为 false）：履带几乎不侧滑，侧向速度按 `maximum lateral g` 衰减。
- **原地转向**：车速 < `TRACK_PIVOT_SPEED` 且打舵并给油时 `wheelSpin = true` → 引擎按油门空转、履带冒烟。
- **空中**：保留起跳速度，只按 0.5 × 转向权限缓慢 yaw（近似履带反作用力矩），不产生前进推力。
- **倒车**：履带车 A 始终表示“车头向左”（坦克的转向是车体相对的），与轮式在倒车时镜像转向不同。

### 11.3 差速与动画

- `VehicleWheelModel` 对履带绑定按左右**分别**取角度（一个 `wheelAngle` 表示不了差速）：
  每侧角度增量 = `(v ∓ ω × gauge/2) × DT / visualWheelRadius`。
- 模型左/右骨骼组在世界里是**镜像**的（渲染时整体绕 Y 转 180°），所以左转（A，ω<0）时模型“左”组是**外侧**、转得更快：
  代码里 `left = v − ω × gauge/2`。若以后改了渲染朝向，这个符号要跟着改。
- 远端客户端不跑物理：用同步的 `LAT_G` 反推 `ω = LAT_G × g / |v|` 来驱动差速。**停车原地转向时远端看不到履带转**
  （车身仍按服务端位置/yaw 同步；本地驾驶者能看到）。
- 履带板（tread）本身不做滚动：GeckoLib 没有 UV 偏移动画，目前只有负重轮在转。

### 11.4 可调常量（`VehicleWheelEntity` 类顶）

| 常量 | 默认 | 含义 |
| --- | --- | --- |
| `TRACK_STEER_OMEGA` | 1.1 rad/s | 双流满舵转向角速度 |
| `TRACK_STEER_IDLE` | 0.5 | 怠速时保留的转向权限比例 |
| `TRACK_PIVOT_SPEED` | 1.0 m/s | 低于此速视为原地转向（触发空转/冒烟） |
| `TRACK_SCRUB` | 1.0 m/s²/(rad/s) | 履带横向刮擦掉速 |
| `TRACK_BRAKE_STEER_DECEL` | 3.5 m/s² | 离合-制动转向的额外掉速 |
| `TRACK_STEER_POWER_SPLIT` | 0.35 | 满舵转向泵分走的推力比例 |
| `TRACK_LONGITUDINAL_GRIP_SCALE` | 1.30 | 履带纵向附着（相对 `maximum lateral g`） |
| `TRACK_DEFAULT_GAUGE` | 2.7 格 | 没有 `track locators` 时的履带中心距 |

### 11.5 调试与已知限制

- 调试：`/haloomi track [引擎] [变速箱] [涡轮]` 生成一台 m808（默认重型柴油 V12 `heavy_dieselengine_v12` + 占位 `track_std` + 重载 `trans_heavy`；汽车齿比装 65 t 车会爬不动，见 [grade.md](grade.md) §5.1）。
- 原地转向的角速度不经过地面附着上限（模型直接给 yaw rate），只通过动力分流与刮擦代价体现；
- 没有独立的左右牵引力模型：差速只体现在 yaw 和动画上，前进速度仍取平均值；
- 原地转向不产生平移（真实履带车原地转向也不应平移）；
- 只支持两条履带，铰接/多履带未建模。
