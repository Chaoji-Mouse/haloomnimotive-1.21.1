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
| **引擎效率** | 底盘 `engine efficiency`（默认 1，≥0） | **传动效率**：只乘在轮上力上，**不再封顶极速**（语义已变更，见 [powertrain.md](powertrain.md) §5.2） |
| **燃料** | 引擎 `fuel` / `max fuel consumption` | 只聚合，不扣油 |
| **极速** | 有变速箱时 = 末挡到红线；否则 = 引擎曲线末段速度 | 见 [powertrain.md](powertrain.md) §2.6 |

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
- `overcoming heights`：`maxUpStep`（原版踏步自动爬的最大高度；>2 格为墙）。

## 5. 悬挂

- `turning radius multiplier`：底盘转向半径 × 该值（1 = 不变）。
- `high-speed steering lock`：`trigger speed ratio`（触发速度百分比）、`max lock ratio`（极速时保留的最大舵比例）。随速度从触发点到极速线性衰减打舵能力（含打舵速度）。

## 6. 可靠度（伤害减免）

`reliability`（比例，可为负）按伤害类型 × 系数：
- 爆炸 ×0.2、近战（直接非投射物）×0.8、远程/未知 ×1。
- 最终减免 = Σreliability × 系数，钳 ≤100%；负值 → 受伤更多。

## 7. 其余（重量 / 抓地力缩放）

刹车、自然减速、倒挡、甩尾转向惯性、G 力倾斜等——现在按**载具重量**（部分还按**轮胎抓地力**）缩放，其余保持原手感（旧常数即 `REF_MASS=3000` 参考值）：

- **刹车** `brakeAccel()`：`BRAKE_REF(11) × (抓地力 maxLateralG / REF_GRIP=1.0) × (REF_MASS/mass)`。
  抓地越差刹车越弱、越重刹车越弱；m12（0.8g / 2865kg）≈ 9.2 m/s²，比旧固定 8.0（→ ~8.4）**略强**。甩尾侧向掉速也用同一刹车。
- **自然减速** `NATURAL_DECEL`(2.5) 按质量缩放（`massScaled`）：越重滑行越远。
- **倒挡**：有变速箱时速度上限 = **倒挡齿比到红线的车速**（由 `reverse ratio` 推导，不再是固定的"极速 1/6"）；无变速箱时仍是极速的 1/6。倒挡**只有"加速"这一支走齿比**，W（刹停）与滑行仍是常量、按质量缩放。详见 [powertrain.md](powertrain.md) §2.6。
- **甩尾转向惯性**：甩尾响应常量（`DRIFT_STEER_INERTIA`/`DRIFT_COUNTER_RESISTANCE`/`DRIFT_LOW_INERTIA_RESPONSE`）按质量缩放——越重惯性越大、甩尾越"钝"。
- **G 力倾斜** `tiltDegPerG()`：参考 6°/g × (REF_MASS/mass)——越重倾斜越小（更稳）；m12 ≈ 6.3°/g 维持原手感。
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
