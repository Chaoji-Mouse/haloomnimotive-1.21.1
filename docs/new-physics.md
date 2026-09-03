# M12 载具物理（数据驱动版）

> 现行物理设计。旧的 [physics.md](physics.md) 已归档（S1-2 早期版）。本版把全部可调物理参数改为**内容包数据驱动**（见 [m12datasample.md](m12datasample.md) 底盘 / [attachmentsdatasample.md](attachmentsdatasample.md) 配件），并把 `updatePhysics` 拆成**模块化子系统**。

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
| **引擎曲线** | 引擎 `acceleration phase` | W 加速按速度段线性插值；末段 0 = 极速 |
| **引擎效率** | 底盘 `engine efficiency`（默认 1，≥0） | 引擎曲线**速度节点** × 效率、油耗 × 效率（加速度不变），决定该底盘极速上限 |
| **燃料** | 引擎 `fuel` / `max fuel consumption` | 只聚合，不扣油 |
| **极速** | 引擎曲线末段速度（km/h） | 替换硬编码 MAX_SPEED |

## 2. 模块化物理（VehicleWheelEntity）

`runPhysicsAndMove` 为编排者（物理 + 重力 + move + 碰撞 + 粒子），`updatePhysics` 拆为 9 个子系统私有方法：

| 子系统 | 职责 |
| --- | --- |
| `updateSteering` | yawRate：抓地线性爬升 + 甩尾混合（指数逼近 driftOmega、惯性、反打阻力）+ 电子稳定（甩尾按 slide 角对正打锁舵）；视觉 steerAngle |
| `updateSlipAndDrift` | slip 累积 + 甩尾状态机（进入阈值 = 抓地极限，恢复 = 抓地极限 ×0.5） |
| `updateLongitudinal` | 前向/刹车/倒挡；**W 用引擎曲线 `getAcceleration(speed)`**（massScaled）；**S 刹车 `brakeAccel()`（抓地力×重量）**；倒挡上限 = 极速/6 |
| `updateTurnDrag` | 转弯掉速 `系数 × speed × \|yawRate\|` |
| `updateLateral` | 侧向衰减（甩尾按 `brakeAccel()`）/ 抓地锁定 |
| `rebuildVelocity` | 速度/方向重建（极速封顶） |
| `updateRecovery` | 甩尾恢复指数缓出对齐车头 |
| `updateWallClamp` | 贴墙速度投影 |
| `updateGForces` | G 力 + 广播动画状态 |

## 3. 引擎加速曲线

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
- **倒挡**：速度上限 = **极速的 1/6**（`reverseMaxSpeed()`）；倒挡加速/刹车按质量缩放。
- **甩尾转向惯性**：甩尾响应常量（`DRIFT_STEER_INERTIA`/`DRIFT_COUNTER_RESISTANCE`/`DRIFT_LOW_INERTIA_RESPONSE`）按质量缩放——越重惯性越大、甩尾越"钝"。
- **G 力倾斜** `tiltDegPerG()`：参考 6°/g × (REF_MASS/mass)——越重倾斜越小（更稳）；m12 ≈ 6.3°/g 维持原手感。
- 仍为固定常量的：转向爬升率、转弯掉速、滑移累积/衰减、抓地恢复、胎烟/碰撞伤害等（数据化收益低，保持原手感）。
- 重力/攀爬/碰撞/客户端预测等见旧 [physics.md](physics.md)（归档）。

## 8. 电子稳定（电子设备配件）

`balanced electronic devices` 配件提供电子稳定（`stabilitySensitivity`）：甩尾时检测**速度方向与车头方向的夹角**（slide 角，度），按 `electronic stability` 曲线对**正打**（with-turn）转向**锁舵**——把打舵目标（omega/driftOmega）× 灵敏度，即甩尾中向滑移方向最多能打的转向角被限制（灵敏度 1 = 不锁，越小锁越狠）；**打舵响应速度不变**（这是锁舵，不是改灵敏度线性）。节点间线性、两端钳制，**首节点必须为 `sensitivity:1`**（小夹角不锁）。反打（counter-steer）与松开不受影响。

- 示例曲线 `[{angle:20,sensitivity:1},{25,0.3},{35,0.3},{40,0.5}]`：slide ≤20° 正打不锁 → 20–25° 打舵目标线性降到 30% → 25–35° 维持 30%（甩尾中最多只能打 30% 舵，防甩过头）→ 35–40° 回升到 50%（可维持大角度甩尾）。
- 只作用于**甩尾时**的正打；抓地状态与反打救车保持原手感。不装该配件 = 无电子辅助（原手感）。
