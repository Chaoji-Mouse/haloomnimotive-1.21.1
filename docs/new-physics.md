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
| **转向半径** | 底盘 turning radius × 悬挂 multiplier | 单轴满舵轮角 `atan(wheelbase / turnRadius)`；**4WS 时后轮=atan(0.3·tan前轮)、前轮=atan(base/1.3)**（保持总 tan，m12 前24.0°/后7.6°；§10/§14）；履带/空中权限仍用它 |
| **高速锁舵** | 悬挂（有则用）→ 底盘 → 默认 0.5/0.7 | `steerSpeedDamp`：触发速度比 + 极速保留比 |
| **电子稳定** | 电子设备 `electronic stability` | 甩尾时按速度-方向夹角（slide 角，度）对**正打**（目标转角与当前 yawRate 同号）的轮转角目标 × 灵敏度；线性节点、两端钳制，首节点必须 `sensitivity:1`；反打不受影响（§8）。装有电子设备且检测到纵向打滑/drifting 时，TC 进一步把前进/倒车驱动输出最多削15%（12/s attack、4/s release） |
| **摩擦系数** | 轮胎/履带 `longitudinal friction` / `lateral friction` | **轮式轮胎 = 摩擦椭圆**：横向半轴 `μ_lat × gripMultiplier × N`、纵向半轴 `μ_lon × gripMultiplier × N`，需求满足 `(fLon/capLon)² + (fLat/capLat)² ≤ 1`，超限按归一化半径同比例缩。**现有轮胎数据横向略大**（越野 .80 对 .65 ≈1.23×；street 1.0 对 .8；sport 1.5/1.2；race 2.0/1.6）。**履带例外**：保留 `capLon=longitudinal×…`、`capLat=lateral×…` 两个独立上限（纵>横，给差速原地转），不套椭圆。未写时：横向默认 1.0，纵向 = 轮胎 0.8×横向 / 履带 1.6×横向 |
| `maximum lateral g` | — | **2026-12-28 已删除**。改由 `longitudinal friction` / `lateral friction` 完全取代；刹车需求/`gripLimit()` 的参考抓地改用 `max(lateralFriction, longitudinalFriction)`（乘 gripMultiplier），缺省 lateral = 1.0 |
| **驱动扭矩重心** | 底盘 `drive torque bias`（可选，0=最前驱动轮、1=最后，缺省0.5） | 轮式 AWD 引擎力按驱动轮纵向位置 t 的权重 `w=1−|t−bias|` 归一分配；两轴时前=1−bias、后=bias。m12 写 0.7 → 前30%/后70%。履带不用（§14.4） |
| **爬坡高度** | 轮胎 `overcoming heights`（默认 2） | `maxUpStep` |
| **轮胎半径** | 轮胎 `wheel radius`（默认 0.35） | 动力链最后一环：车轮转速 × 半径 = 车速。换轮胎会改变极速（[powertrain.md](powertrain.md) §2.7） |
| **引擎扭矩** | 引擎 `engine`（`idle rpm` / `redline` / `torque`） | 转速 → 扭矩（N·m）曲线，是**新**动力模型的本体 |
| **变速箱齿比** | 变速箱 `gearbox`（`gears` / `final drive` / `reverse ratio` / `shift time`） | 换挡转速由引擎功率峰值自动推导，不填 |
| **强制进气** | `turbo`（`boost` / `spin up ratio` / `full boost ratio` / `lag` / `dump lag` / `coast` / `shift drop`） | 引擎扭矩的倍率；单涡轮 / 双涡轮 / 机械增压共用该槽位。两个转速是**红线的比例**，所以同一件适配任何引擎；`lag 0` = 机械增压（无迟滞） |
| **引擎曲线（回退）** | 引擎 `acceleration phase` | **只有没装变速箱时才用**：W 加速按速度段线性插值；末段 0 = 极速 |
| **引擎效率** | 底盘 `engine efficiency`（默认 1，≥0） | **传动效率**：只乘在轮上力上，**不再封顶极速**；并通过推力决定**坡度爬坡极限的动力腿**（语义见 [powertrain.md](powertrain.md) §4.2，爬坡见 §4） |
| **制动效率** | 底盘 `breaking efficiency`（默认 1，≥0；也接受 `braking efficiency`） | 乘在**自然滑行减速与刹车需求**上：>1 刹得更狠、滑行更短，<1 反之。实际减速度仍被接地点摩擦上限钳制（轮式椭圆纵向半轴 / 履带纵向 cap）；手刹锁死轮改由滑动摩擦向量求力（轮式按同一椭圆沿滑移方向，直滑用纵向 μ），不再乘 0.55。与引擎效率**分开** |
| **燃料** | 引擎 `fuel` / `max fuel consumption` + 底盘/配件 `tank size` | 已生效：油箱按 `tankSize`（mB，`electric` 为 FE），每 tick 按 `maxFuelConsumption × 车速/极速` 扣油，见下 |
| **极速** | 有变速箱时 = 末挡到红线；否则 = 引擎曲线末段速度 | 见 [powertrain.md](powertrain.md) §2.6 |

**燃料系统（2026-10-30 落地）**：

- **容量**：`tankSize`（底盘 `tank size` + 配件之和）。`tankSize <= 0`、`max fuel consumption <= 0` 或引擎没写 `fuel` → 该车**没有燃料系统**，永不耗油（旧包行为）。
- **新车的油箱是满的**；之后按存档的 `fuel` 标签续存。
- **消耗**：每 tick `maxFuelConsumption × min(1, |speed| / maxSpeed)`，即"静止不耗、极速时达到数据里的最大值"（`max fuel consumption` 的注释本来就是这么写的）。只在该车 `isEngineRunning()` 时消耗。
- **见底**：油箱为 0 → `isEngineRunning()` 为 false（引擎熄火、没有推力），司机收到一次"燃油耗尽"提示。
- **加油**：位于某个**工作室 footprint**（cmd 自动生成/编辑的工作室区域 + cmd 所在前沿行）内的**加油站**每 20 tick 给该工作室工作区内的**所有**载具加 400（mB 或 FE）；只加与该载具引擎 `fuel` 匹配的油种（柴油/汽油/电力），且只从站里抽走油箱还装得下的量。加油站自己会 tick；工作室必须有 `studio_cmd`（不再有 `studio_base` 地板）。
- **燃料的来源**：`diesel_bucket` / `gasoline_bucket`（1 桶 = 1000 mB），对着加油站右键倒进去、Shift 右键用空桶接回来。**牧师（Cleric）第 2 级**也卖：8 绿宝石换 1 桶柴油或汽油，每轮补货每种最多 4 次（见 `VillagerTradeEvents`；按原版规则，牧师升级时从该级交易里随机抽 2 条，所以同一只牧师不一定两条都有）。
- **创造模式**：司机是创造模式时不扣油（油箱不变）。
- **同步**：油量存在既有 `WEAPON_SELECTION` 复合标签的 `fuel` 键里（向上取整），所以司机的客户端能在**同一 tick** 和服务器一起判定熄火，无需新增 `SynchedEntityData`。

## 2. 模块化物理（VehicleWheelEntity）

`runPhysicsAndMove` 为编排者（物理 + 重力 + move + 碰撞 + 粒子）；`updatePhysics` 收集输入/巡航/刹车灯后，把**接地且正常姿态**的全部运动交给 §14 的一个刚体 + 逐接地点摩擦求解器：

| 子系统 | 职责 |
| --- | --- |
| `updateFrictionPhysics` | §14 全部：接触点速度、转向目标角、驱动/制动/手刹/滑行阻力、纵横向库仑摩擦、坡度、刚体积分、`drifting`/`wheelSpin` 状态 |
| `updateSteering` | **只剩空中分支**：没有地面接触时仍用原 yawRate 斜坡 / 视角 P-D 转向，并由 `applyYawRotation` 做转向轴补偿 |
| `trackSteerOmega` / `trackDriveEfficiency` | 履带差速目标角速度（双流 vs 离合-制动）与转向泵分走的推力比例 |
| `updateGear` / `updateEngineSpeed` / `updateGForces` | 换挡（含负载感知）、转速/增压、G 力与实体数据广播 |
| `updateWallClamp` / `updateDriveIntegrity` | 贴墙速度投影 / 由装甲单元损伤刷新抓地、转向、左右履带系数（每 tick 双端） |
| `holdPedal` | Shift 油门保持：用 `NATURAL_DECEL` 与纯坡度解 pedal（§12） |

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

> **2026-12-27：接地抓地已改为逐接地点库仑摩擦（§14）。** 本节下面只保留仍在用的字段口径；旧文档 `grade.md`/`GUIDE.md` 中 "`maximum lateral g` 即纵向附着上限 / applyTractionLimit" 的描述属于旧速度状态机，已被 §14 取代。

- **轮式轮胎 = 摩擦椭圆**：`capLat = lateral friction × gripMultiplier × N`（横向半轴）、`capLon = longitudinal friction × gripMultiplier × N`（纵向半轴），`N = m g cosθ / n`。横向归零需求与纵向驱动/刹车/拖阻需求先各除以对应半轴，归一化半径 `eNorm = hypot(fLon/capLon, fLat/capLat)`；`eNorm>1` 时两需求**同乘 1/eNorm**（沿径向缩到椭圆上）。**数据里横向略大于纵向**（越野 .80 vs .65 → 横向约大 23%，street/sport/race 约大 25%）。静止无需求时两方向各可用自己的半轴（横>纵）。轮子转起来产生纵向摩擦会占用椭圆预算，使剩余横向能力变小。驱动侧椭圆饱和时置 `wheelSpin`（→ 引擎 RPM 虚高/轮胎空转，见 §14.4/§14.7）。
- **履带**：保留独立 `capLon = longitudinal friction × gripMultiplier × N` 与 `capLat = lateral friction × gripMultiplier × N`（**不套轮式椭圆**；纵>横让差速能原地转）。见 §11。
- **`maximum lateral g` 已删除（2026-12-28）**：现在摩擦/抓地全部由 `lateral friction` / `longitudinal friction` 决定；`gripLimit()`（受损缩放、`brakeAccel()` 的刹车需求参考）改用 `max(lateralFriction, longitudinalFriction) × gripMultiplier`。`drifting` 由接地点横向滑移需求是否超过 cap 直接得出。
- `overcoming heights`：`maxUpStep`（原版踏步自动爬的最大高度；>2 格为墙）。这是**台阶**能力，不参与坡度极限。**翻车状态下一律为 0**（见 [m12-animation.md](m12-animation.md) §4.2，没有轮子就不能爬）。
- **坡度**：求解器把重力沿坡分量 `g·tanθ`（正=上坡）在半隐式步进里先加到速度，再用接地点摩擦（含静止/手刹锁定/低速粘住）抵消；法向载荷用 `m g cosθ`。上坡起步/熄火静止不再偷偷倒溜，手刹能在附着力足够时真正停住（见 §14.8）。
- **设计台爬坡极限**（`VehicleSummary` → `GradePhysics.maxClimbGradeDeg`）的抓地腿：轮式与履带都用 `resolved.longitudinalFriction()`（直线爬坡受纵向半轴/纵向 cap 限制，不是横向）；动力腿仍用 `Powertrain.maxDriveAccel`。换挡负荷判断 `gradeResistance()` 也用 `longitudinalFriction × gripMultiplier`。它是近似读数：真实物理按逐接地点/横向需求/手刹等求解。
- 旧的 `applyTractionLimit` / `tractionLimitAccel` / `LONGITUDINAL_GRIP_SCALE` / `SLIP_GRIP_FRACTION` 已删除；`grade.md` 的 §6 不再代表现行实现。

### 3.1 `spring force rate`（G 力倾斜的除倍率，m274 = 2）

底盘字段 `"spring force rate"`（缺省 1，解析下限 0.05）**除**在 G 力倾斜上：
`实际倾角 = angle per g × REF_MASS/车重 ÷ spring force rate`。
只影响视觉弹簧（`visualPitch`/`visualRoll` 里的 G 力分量），地形拟合与翻车判定不受影响。
m274 写 2 → 它的 G 力倾斜是一半。

### 3.2 翻车不再踢人 + 前后翻转落地不再"拧车头"

- **踢人已移除**（2026-11-16，用户要求）：`ROLL_EJECT_TICKS` / `ROLL_EJECT_UNDER_KMH` / `rollGroundTicks` /
  `hullSupported` 全部删除，`updateRollTimers()` 现在只负责把翻车状态发布给远程客户端。翻车后乘员一直留在车里，
  直到右键回正或载具被摧毁（`ejectPassengers()` 仍保留给摧毁用）。
- **前后翻转落地**：姿态 `(180, 180)` 是 `X(180)Z(180)` = 绕竖直轴转 180°，底面仍朝下所以判定为"已回正"，
  但朝向是反的（"前后颠倒"）。折叠成朝前的代表时**同时把车头朝向（`yRot`）与动量（`velocityYaw` / `speed`）
  一起翻 180°**：`Y(180-yaw)·X(p∓180)Z(r∓180)` 与折叠前**完全等价**，所以屏幕上一帧都不变，
  但车头不再"落地后突然被拧到反方向"。

### 3.3 扶正力矩 —— 2026-12-23 移除；**2026-12-27 起仅“司机油门 + 四个侧面”恢复**

> **2026-12-27 晚更新（姿态惯性系统 §3.6）**：下面“3°/tick 接管 stepP/stepR”的旧油门回正公式已被替换——现在油门只是把**弹簧目标角设为 0**，经同一个临界阻尼角弹簧+角速度积分（含惯量）回正，且回正力按速度线性 f=clamp(1−speed/(16km/h)) 缩放、0速为正常弹簧力矩的2.25%（wn8下，仍对应约0.6s到窗口）。旧公式与旧“替换 step”描述仅作历史保留。

> **2026-12-23：无条件的“魔法回正力”已按用户要求移除。** `updateVisualTilt` 的摩擦翻滚分支里只剩翻滚本身：
>
> ```java
> stepP = (float) (-along * rate * DT);   // w = v / r * ROLL_TUMBLE_GAIN, cap ROLL_TUMBLE_MAX_RATE
> stepR = (float) ( side * rate * DT);
> ```
>
> 无油门时车壳仍**只按行进速度翻滚**（`ω = min(60, deg(v/r) × 0.5)`，≤3°/tick）；速度掉到 `ROLL_TUMBLE_MIN_SPEED`(1 m/s) 以下后
> 停下的姿态不会自己站起来。右键扶正（`ROLL_RIGHTING` 1.5 s 绞盘，`ROLL_RIGHT_TICKS = 30`）对任意翻面仍可用，
> 或下坡继续滚到轮子朝下。
>
> **2026-12-27 新增（本次用户需求）**：载具**侧翻且探测面是原本的四个侧面**时，司机按住油门会让它自己回正。
> 触发条件（全部满足才执行）：
> - `rollMode == ROLL_OVER` 且 `hullAuthoritative()`（服务端 / 本地驾驶预测；远程副本只跟同步 tag）；
> - `rollFace ∈ {2,3,4,5}`：按 `ROLL_FACES` 顺序是 **前 / 右 / 后 / 左** 四个侧面；**底面0（正常）与顶面1（四轮朝天/倒扣）不触发**——车顶面仍只能右键 winch 或靠坡滚下；
> - 非空中、`isEngineRunning()`、`throttleLevel > 0`（司机踩油门；手刹/熄火时 `rolledPedal` 为0，不触发）。
>
> 满足时在 `updateVisualTilt` 的 `stepP/stepR` 已由 fit/翻滚/悬挂算完之后、写回 `visualPitch/Roll` 之前，
> **用回正步长接管（替换，不是叠加）本 tick 的 stepP/stepR**，因此被动项不会把它抵消，也不会把它加速成 8°/tick：
>
> ```java
> double wp = Mth.wrapDegrees(pitch0);
> double wr = Mth.wrapDegrees(roll0);
> stepP = clamp(-wp * TILT_RATE(4/s) * DT, ±ROLL_THROTTLE_RIGHT_MAX_STEP(3.0°/tick));
> stepR = clamp(-wr * TILT_RATE(4/s) * DT, ±ROLL_THROTTLE_RIGHT_MAX_STEP(3.0°/tick));
> ```
>
> 姿态照常走后面的 `pinHullCorner()` + `restHullOnGround()`（绕接触棱贴地，无位置冲量、无瞬移、不直接改速度/模式）。
> 持续按住油门 → 姿态过重心平衡角后底面重新成为探测面 → 按既有 `updateRollMode` 规则（底面且速度 < `ROLL_TUMBLE_MIN_SPEED` 连续 3 tick）
> 切回 `ROLL_NORMAL`，随后恢复正常驾驶。松开油门/拉手刹/熄火立即不再给力，已转过的角度由普通 fit 接着处理。
> 这是姿态上的“油门回正力矩”，**不是位置力/加速度**；侧翻时的轮/履带驱动仍被切断，直到回正。
>
> 量级（纯数学按上式，非游戏实测）：每 tick 上限 3°、比例增益 4/s；从 ±90° 侧面到约69.6°（m12 的底面探测窗口）约 **0.35 s**，
> 到 <15° 约 **1.3 s**；真正切回 `ROLL_NORMAL` 还要等 3 tick 探测滞回，以及残余速度降到 <1 m/s（侧翻残骸有 6 m/s² 刮地减速）。
>
> **被移除前它是什么（历史，2026-11-22 → 2026-12-23）**：一股只在翻滚中存在的“扶正力矩”，大小 = 车速 × 增益
> （`min(240, speed × 20)` °/s，上限 5°/tick），按轴分别给：翻跟头全程给、侧滚只在接近底面朝下时给全量，其余相位给 0.40。
> 它先后以“额外推力 → 预期角速度”两种语义存在过，最终被认为不是物理量、而是“魔法”，于 2026-12-23 整条删除。
> 完整历史与各版本探针数据见 `docs/devlog.md`（搜索 `扶正` / `回正`）。
> 本次恢复的是**受油门控制且仅限侧面**的新版本，不是旧的无条件力；常量 `ROLL_THROTTLE_RIGHT_MAX_STEP=3.0f`、`isSideRollFace(face)`。

### 3.4 斜坡上的残骸会一路滚到山脚 + 悬空那侧会被压下去（2026-11-24）

**需求**：①"斜坡翻车后载具应该继续向山脚滚下去，而不是翻到一半不动了"；②"载具处于地面时若探测面非水平且被抬起的一边两个探测点没接触地面时，载具应该有将被抬起边向下压的趋势（不是去吸附地面）"。

#### 3.4.1 为什么以前会停在半路

翻滚是由**速度**驱动的（`ω = min(60, deg(v / r) × 0.5)`），而翻滚分支里只有摩擦：

```java
speed = max(0, speed - ROLL_SLIDE_FRICTION * DT);   // 6 m/s²，纯粹减速
```

**没有任何重力沿坡分量**，所以速度只会衰减到 0 → 翻滚停止 → 卡在半坡。而且 `terrainPitch / terrainRoll` 只在
`face == FACE_BOTTOM` 时更新，**车躺着时根本没有"坡"的信息**可用。

#### 3.4.2 现在的做法：坡度从"当前探测面"的探测点拟合

`updateRollSlope()` 每 tick 用**当前探测面那 4 个探测点**里打到地面的点拟合一个平面（每个面本身是平行四边形，
所以直接用两对中点的连线当作该面自己的"前/右"方向，对任意面都成立）：

```
gradient  = (前方向高差 / 前方向长度) × 前方向单位向量
          + (右方向高差 / 右方向长度) × 右方向单位向量
下坡方向   = -normalize(gradient)        坡角 θ = atan(|gradient|)
```

- 有效探测点 < 3 → 视为无支撑（坠落/悬空），不做坡道处理；
- 躺在崖边时剩下的支撑点会拟合出朝空侧的坡 → 正好让它滚下去。

#### 3.4.3 重力 → 速度 → 翻滚（双向耦合，一个状态；2026-12-27 其他面摩擦 μ=0.2）

> **2026-12-27 更新（现行）**：翻车后**非轮面**（侧面/车顶/前/后，即 `rollFace != FACE_BOTTOM`）着地的滑动摩擦统一 **μ=0.2**。旧的“≥6° 用 `ROLL_ROLL_FRICTION=0.5`、其余用 `ROLL_SLIDE_FRICTION=6`”分支与 `ROLL_ROLL_FRICTION` 已删除；§3.4.1 的 6 m/s² 公式和下面的旧表是历史。轮面/底面朝下（`rollFace==FACE_BOTTOM`，翻回轮子后等待回正的短暂状态）仍用 6 m/s² 快速停稳，避免久滑。

```java
boolean onWheels = rollFace == FACE_BOTTOM;
double slopeCos = rollSlopeValid ? Math.cos(Math.toRadians(rollSlopeDeg)) : 1.0;
double friction = onWheels ? ROLL_SLIDE_FRICTION(6.0)
                           : ROLL_OTHER_FACE_MU(0.2) * GRAVITY * slopeCos;   // μ·g·cosθ
speed = max(0, speed - friction * DT);
// rollMode==ROLL_OVER && rollFace!=FACE_BOTTOM && rollSlopeValid && θ>=ROLL_SLOPE_STOP_DEG(6°):
speed += g * sin(θ) * ROLL_ROLL_ACCEL_FACTOR(0.6) * DT;   // downhill pull, unchanged
velocityYaw 朝下坡方向缓慢转（ROLL_DOWNHILL_TURN_SECONDS=1.2s, unchanged）
```

- **μ=0.2 的含义**：非轮面接地时法向 N=mg cosθ、滑动摩擦=μN，所以减速度 `μ g cosθ`；平地 = **1.962 m/s²**。残留速度会继续溜（8 m/s 的 m12 平地从旧 6 m/s² 的 ~5.3 格变成 **16.1 格**才停）；贴在墙上/被碰撞仍按原逻辑处理。
- **不再是两种摩擦按6°切换**：非轮面无论平地/斜坡都用 μ.2；`ROLL_ROLL_ACCEL_FACTOR=0.6` 的下坡重力项照旧（只在 `rollMode==OVER && rollFace!=BOTTOM && !airborne` 调 `updateRollGravity`）。因此静止时净加速度为正的阈值约为 **atan(μ/0.6)≈18.4°**，6°~15° 只会很慢地蠕动（数值上重力在每 tick 的摩擦夹 0 后加进来）。**带符号化（2026-12-29 六十三，用户："载具翻车之后不应该能滚上坡"）**：重力项改为沿行进方向的下坡分量 `g·sin·0.6·cos(行进与下坡夹角)`——朝上坡滚的残骸被**减速**到 0、在最高点停 ~1-2s（舵向以 1.2s 时间常数转向下坡）、再加速滚回；旧实现无条件 `+=` 在缓坡上恰好抵消摩擦（μ·g·cos ≈ g·sin20°·0.6），上坡残骸全速爬坡不减速。
- **轮面例外**：`rollFace==FACE_BOTTOM` 的翻回过程属 recovery（速度<1 且底面连续3 tick才交还控制），继续用6 m/s²，约0.3s内降到阈值以下；不让它在轮子上继续溜。
- **停留门**：θ<6° 且速度<`ROLL_SLIDE_STOP_SPEED(0.25)` → 速度清零（平地/极缓坡真正停住，继续等回正：右键或四个侧面时按住油门，§3.3）。
- **不朝墙发力**：`wallSliding` 且下坡方向指向被挡那一侧时，这一 tick 不加推力。
- **不是两个反馈环**：重力只喂 `speed`，翻滚由 `ω = v/r` 从速度得到；速度仍驱动翻滚。

**离线探针 `tools/RollSlopeProbe.java`**（已同步 μ=.2，20Hz，40格坡，20s预算；**以下为2026-12-27现行结果**）：

| 坡度 | 静止起步 | 以 8 m/s 翻倒后 |
| --- | --- | --- |
| 0° | 停住 | **16.1格后停**（旧约5.3格） |
| 3°/4°/5° | 停住 | 5°：16.2格后停 |
| 6° / 8° / 10° / 15° | 20s只蠕动0.6/0.8/1.0/1.5格（末速0.03~0.08） | 10°：35.5格后停 |
| 20° | 20s到35.8格仍未到底（末速3.48） | 4.8s到底，末速8.81 |
| 30° | 7.9s到底，末速9.97 | 3.8s到底，末速12.79 |
| 45° | 5.3s到底，末速14.91 | — |

（20°以下从静止的极慢蠕动来自旧模型“先摩擦夹0、再加重力”的离散顺序；μ=.2 下它只剩每20s<1.6格，明显溜车是 ≥20°/有初速度时。旧 §3.4 的6/0.5表不再适用，已在上面替换。）

#### 3.4.4 悬空那侧被压下去（趋势，不是吸附）

拟合之前先看**同一侧的两个人探测点**是否都没有地面（判据与 `allProbesSupported` 相同：射线没打到，或只打到
2 格以下的低处）：

```
前/后 一对都悬空 → stepP ± ROLL_HANG_PUSH_DEG(3.5°/tick)   （前悬空→压车头，后悬空→压车尾）
左/右 一对都悬空 → stepR ± ROLL_HANG_PUSH_DEG              （左悬空→压低左侧，右悬空→压低右侧）
```

- 方向就是"把悬空那侧压下去"，与拟合自己的目标方向一致，所以是**加力**而不是改目标；
- **只加在姿态步进上**：不是 `setPos`、也不做地面吸附，所以不会出现"贴地抬升"，只是车壳往那边倒；
- **只在正立（`rollMode == NORMAL`）时生效**：已经翻过去的情况交给 3.4.3 的重力力矩，两者叠加会把翻滚速度翻倍；
- 只有**一个**探测点悬空（过棱、跨沟）时，仍走原来的慢速路径（`ROLL_HANG_STEP = 2°/tick`）。

#### 3.4.4a 三点支撑：三个探测点着地时，悬空的第四个不再被往下拉（2026-12-23）

**需求**："载具翻车后惯性不足以支撑继续旋转的情况下若载具停在不平整的地面上时载具会抖动 …… 这种情况下如果有 3 个探测点接触地面时就不让悬空的探测点往下落了直到情况发生变化。"

**根因**：停下来之后（`speed < ROLL_TUMBLE_MIN_SPEED`）姿态完全由"探测点拟合"接管。这时若检测面的四个探测点里有 **3 个已经压在地面上**、第 4 个悬在坑/崖边，那个悬空点的 `want` 仍是 `w.y - ROLL_DEEP_DROP`（24 格），
最小二乘每 tick 都把它往深渊里拽，车壳就被拽着往那一角歪；`restHullOnGround` / `pinHullCorner` 又把着地角钉回去 —— 两个作用一拉一推，姿态以 20 Hz 来回跳（每次只走 `TILT_RATE` 限幅内的一步）。
这正是"对角线两点着地、被悬空两点往下拉而摇晃"的机制。

**修法**（`updateVisualTilt`，只有一处判定）：

```java
int touching = 0;
for (int k = 0; k < 4; k++)
    if (!Double.isNaN(ground[active[k]]) && world[active[k]].y - ground[active[k]] <= ROLL_CONTACT_GAP) touching++;
boolean threePointHold = touching >= 3;
if (threePointHold) {
    for (int k = 0; k < 4; k++)
        if (!contact) want[k] = world[active[k]].y;   // 悬空点目标冻结在当前高度 → 残差为 0 → 拟合里不再拉它
}
...
boolean hangRelevant = this.rollMode != ROLL_RIGHTING && !threePointHold;   // 同时停掉悬空那侧的 ±3.5°/tick 下压
```

- **判据**：`ROLL_CONTACT_GAP = 0.06` 格（与 `ROLL_PIN_BAND` 同值）—— 探测点角点离它的地面 ≤ 6 cm 才算"接触"；射线没打到或只打到很低的都属于悬空；
- **冻结 `want` 而不是删掉这个探测点**：把它留在最小二乘里但目标值 = 当前高度，残差为 0，对法方程没有贡献 —— 等价于"不让它往下落"，又不用改拟合的 4 个点的结构；
- **"直到情况发生变化"**：`threePointHold` 每 tick 重算。只要有一个接触点抬起来（touching 掉到 2 以下）或悬空点重新着地，`want` 与悬空下压立刻恢复原样；这个三点支撑本身不设计时器/锁存（低接触角的单独锁存见 §3.4.4b）；
- **只影响驻停姿态**：翻滚还在进行时（`speed >= ROLL_TUMBLE_MIN_SPEED`）姿态走的是摩擦翻滚 + 回正那一支（`stepP/stepR` 被整体替换），这次改动碰不到它；`air resistance`、下坡重力、回正判据（§3.5）也都未动。


#### 3.4.4b 低接触角停驻锁存：1–2 个角/一条棱支撑时不再 20 Hz 来回（2026-12-27）

**复发反馈**："之前关于翻车后抖动的问题又出现了"（16:23:32–39、16:24:30–33 的 `[hull]` 日志）。

**日志/几何证据**：
- 同一辆翻倒车 `mode=1, speed=0.00, hullGrounded=true, rollSlopeValid=false` 持续数秒；Render 与 Server 的 20 tick 采样长期差约 3.9°（如 pitch≈48.6 时 roll **−128.2 ↔ −124.3**；另一段 pitch≈−131.4 时 roll **55.7 ↔ 51.8**）。双方日志相差约 3 tick，20 tick 采样把每 tick 交替的两个拟合解采成两个固定值。
- 按 m12 的 `roll locators ±1.345 / ±2.315`、`roll height 2`、`mass center (0,.2,0)` 复算：这些姿态都是 **face5**（一个侧面）；`server face=2` 是镜像期间不更新 `rollFace` 的旧值（见下）。
- 平地上这些姿态的最低角只有 **1 个**（探针场景的接触角数 1–2），所以 §3.4.4a 的 `threePointHold`（`touching>=3`）**不触发**。四个探测点里 2–3 个悬空，`want` 拉向地面、`pinHullCorner/restHullOnGround` 又抬回来；每个 tick 在两个支撑解间换（y 一次跳约 0.5 格），这就是原来的 20 Hz 抖动，只是这次落在旧的 ≥3 门槛之外。

**修法（`VehicleWheelEntity.updateVisualTilt`，不改变翻滚/重力/摩擦/油门回正）**：

- 新常量：`ROLL_LOW_CONTACT_LIMIT=2`、`ROLL_LOW_CONTACT_RELEASE_TICKS=3`、`ROLL_REST_REVERSE_STEP=0.25f`（deg，低于它算拟合噪声）。
- 新字段（仅姿态状态）：`lowContactLatchMask=-1`、`lowContactLatchFace=-1`、`lowContactLatchReleaseTicks`、`restPrevStepP/R`。
- 在 fit + 悬空下压之后、写回 `visualPitch/Roll` 之前（与油门回正同一位置）：
  - 只对 **`rollMode==ROLL_OVER && !airborne && speed<ROLL_TUMBLE_MIN_SPEED && touching<=2 && !throttleRight`** 生效（正立、翻滚中、右键 winch、顶面/侧面油门回正都不受这条 latch 影响）。
  - 本 tick 的 `stepP/stepR` 与上 tick 的 `restPrevStepP/R` **都 >0.25° 且反号** → 锁存当前 `face + contactMask`，本 tick step=0。
  - 锁存期间：face 与 contactMask 仍等于锁存值时保持 step=0；只有两者**连续3 tick 都不同**才释放并清 latch（真换支撑），每 tick 只是来回换的 1–2 角支撑永远不会连续3次不同 → 不再摇。
  - 没有锁存且不是低速低接触时，每 tick 清 latch 并把 prev step 归0；`startRighting()` 也清 latch。
- **为什么不直接把 `threePointHold` 改成 touching≥1**：RockProbe 中那样确实停住，但会在任意单角接触时冻结，阻止正常倾倒/滚坡。当前实现只处理**已经出现方向反转**的极限环；单调翻倒（step 同号持续）照常进行，所以 RockProbe 当前 H/J 是慢速倒到 face1 后稳定，不是被冻在半空。
- **镜像 `rollFace` 修正**：`acceptDriverHullState` 收到客户端的 pitch/roll 后，用 `rollCornersLocal/bodyToWorld` 按同一 m12 几何重算 `rollDetectionFace` → server 的 `rollFace` 与镜像姿态一致，不再停在 face2。无网络格式改动。它只是诊断/状态记账的一致化，不是 20 Hz 抖动的根因。

**验证**：`tools/RockProbe.java` 默认改为当前规则（`nofix` 可做基线），新增场景 H（半平面台阶 z<0.5 为66高、其余低2格）与 J（小块顶64，其余63），起始均为日志姿态 `(pitch=48.6, roll=-128.2, mode=OVER)`。
- `nofix`：H `sign-changes=278`、pitch 跨度4.414°；J `sign-changes=278`、pitch 3.844°/roll 3.735°，与原日志的 ~3.9° 同量级；原11场景全部 settle。
- 当前规则（默认）：**13/13 `=> settles`，0 个 `=> OSCILLATES (20Hz limit cycle)`**；H 240 tick 后 pitch−21.58/roll−176.73，J pitch−8.81/roll−188.97（face1），无来回。方向翻转 278→0。（§3.6 惯性接入后 H/J 稳定到 pitch−23.12/roll−176.01 与 pitch−9.38/roll−189.58；2026-12-27 恢复8/360并加 missing g5后为 pitch−21.00/roll−179.44 与 pitch−5.25/roll−187.13，仍 13/13 settle。）
- `FrictionProbe.py` ALL CHECKS OK；`gradlew build -x test` 退出0；**未进游戏实测**。


#### 3.4.5 为什么第一版"看起来没实现"（2026-11-24 修正）

第一版实现有三处**结构性失效**，都只靠读代码发现：

1. **悬空下压被翻滚覆盖**：偏置加在拟合步进之后、但**在翻滚分支之前**——而翻滚分支是
   `stepP = -along * rate * DT`（**替换**而不是相加），所以车一旦翻过去（正是需要它的场景）偏置就被丢掉了。
   → 现在加在**翻滚/扶正都算完之后**、写回 `visualPitch/Roll` 之前；并且**不再限定正立**（只排除右键扶正的 1.5 s）。
2. **下压方向写死**：靠"正 pitch = 抬头 / 正 roll = 向右倾"的约定推符号，容易反。
   → 现在**方向取自拟合自己的目标**（`sign(targetPitch - pitch0)` / `sign(targetRoll - roll0)`）：那是地面几何给出的答案，
   不会反；只有拟合目标本身接近 0 时才退回按"哪一侧悬空"给方向。
3. **坡度拟合用错探测点**：第一版用**当前探测面**的 4 个探测点，但车躺下后那个面常常有一半是竖直的、射线打不到地面，
   于是 `live < 3` 直接 `return`，**整条溜坡逻辑静默失效**。
   → 现在固定用**四个轮位定位点**（`world[0..3]` / `ground[0..3]`）：它们是同一组物理点，与姿态无关，躺着也总有地面。

另外补一条与"翻回来被断动力一会儿"有关的修正：车翻着的时候姿态是被 `restHullOnGround` **摆放**上去的（`setPos`），
这个操作**不会**更新原版的 `onGround`；所以刚正回来那几 tick 会走**腾空分支**（无推力），读起来就是"断一下动力"。
→ `updateRollMode` 翻回 `ROLL_NORMAL` 时立刻做一次 5 cm 的向下 `move()`，把 `onGround` 建立起来（不会把车挪到别处）。

**腾空也要减速（2026-11-24，"载具腾空时应该被减速而不是维持腾空前速度，减速率使用松开油门的自然减速率"）**：
腾空分支过去把 `speed` **整个冻结**，一次跳跃就能把起跳速度原封不动带到落点。现在每 tick 按
`brakingEfficiencyScaled(massScaled(NATURAL_DECEL)) * 空阻乘率 * DT` 减速——**与地面松油门滑行同一个式子**
（`NATURAL_DECEL = 2.5 m/s²`，受质量与制动效率缩放，所以重车/烂刹车在空中掉速更慢），再乘底盘自己的
**`air resistance`（2026-11-26，"应用 air resistance 字段作为载具腾空时速度减少的乘率"）**：
该字段本来就写在每台车的数据里、之前**没有被任何代码读取**；现在它是"空中掉速倍率"——
1 = 与地面松油门同速率、2 = 两倍、0.5 = 一半、0 = 完全不衰减（m274 数据里是 **0.1**，所以它几乎不掉速）。
飞行**方向**（`velocityYaw`）仍然保持不变，只是速度会掉。

同时加了一行**临时诊断日志**（`HULL_DEBUG`，每秒最多一条，只在"状态机/着地/引擎"不正常时打）：
`[hull] mode face air onGround hullGrounded fall speed slope(valid) down pitch roll ign crank running hb gear`，
复现一次就能从 `logs/latest.log` 直接读出是哪一步没按预期走。签收后删掉。


### 3.5 回正判定：底面朝下 **且不再翻滚** 才交还控制权（2026-11-24，两次修正后的最终形态）

翻滚→正常的判定历史上在两种错误之间来回过一次，现在是两者**配对**的结果：

```java
boolean stillRolling = this.speed >= ROLL_TUMBLE_MIN_SPEED;   // 还在翻滚（或还在滑）
this.rollFaceTicks = (over || stillRolling) ? 0 : this.rollFaceTicks + 1;
```

#### 错误 A：只看速度 → 永久"断动力"

v1 只有"探测面是底面 + `speed < 1 m/s`"。车壳**已经回到轮子上、只是还在滑**时 `speed` 一直 ≥ 1 →
状态**永远 `ROLL_OVER`**：驱动被切断、翻车镜头一直挂着、转速表被怠速钳住。这就是
"翻正之后还是断我动力，而且断的时候翻车视角还在"。

**根因不在判定，而在摩擦选择**：翻滚分支只要"坡度 ≥ 6°"就给**滚动摩擦 0.5 m/s²**，于是一个趴在轮子上、
根本不在滚的车壳在坡上几乎不掉速。→ 现在**底面朝下时改用刮擦摩擦 6 m/s²**：0.3 s 内掉到 1 m/s 以下，
判定自然放行，不需要把速度条件删掉。

#### 错误 B：只看探测面 → 半山腰停住并抖动

v2 为了让上面那个"断动力"尽快结束，把速度条件删了，只留"底面朝下 3 tick"。但**底面窗口非常宽**
（m12：横滚 ±69.6°、俯仰 ±77.8°），也就是说一个正在下坡翻滚的残骸**每一圈里大部分时间都是底面朝下** →
翻滚刚开始 3 tick 就被判定"回正"，翻滚被打断：**"翻到一半停在半山腰并且抖动"**（状态在
`ROLL_OVER` 与 `NORMAL` 之间反复横跳）。

#### 现在的配对

| 车壳状态 | 摩擦 | 下坡拉动 | 结果 |
| --- | --- | --- | --- |
| 侧面/顶面朝下（真的在滚） | 0.5（滚动） | **有** | 一路滚到山脚 |
| 底面朝下（压在轮子上） | **6（刮擦）** | **无** | 0.3 s 内减速 → 判定放行 → 交还控制权 |

两者合起来：坡上不会"滚一半停住"，回正后也不会"再断动力一会儿"，状态机不再横跳。

配套：`resyncDrivetrain()`（§powertrain）—— 变速箱在翻滚期间冻结，回正那一 tick 按当前车速重选挡位并清掉
降挡保持 / 反向冷却 / 换挡断油，否则会先等 1 s 降挡，看起来像"再断一次动力"。

> 仍然保留：车壳在**侧面**朝下且 `speed < 1 m/s` 时不会自动交还（翻滚分支停了，它就停在那）——
> 这是最初"只有慢到一定程度才被接住"的设计，要起来得右键扶正（1.5 s）或**2026-12-27 起：四个侧面时按住油门**（§3.3）。


### 3.6 姿态惯性系统（2026-12-27）：角位移 + 角速度，删掉旧空中按角度自转/落地 blend

**用户需求/确认**：给载具翻滚（pitch/roll）姿态写惯性；**抛弃“空中根据角度旋转”的旧系统**；地形适配与转向 G 力倾斜都写入惯性。问过并确认：①**全部姿态**（NORMAL、AIRBORNE、ROLL_OVER、ROLL_RIGHTING）统一用；②**临界阻尼角弹簧**（无人工回弹）；③**角惯量按质量 + roll 几何算**，统一目标自然频率/阻尼比。

**状态/惯量**：
- `visualPitch/visualRoll`（deg）与 `pitchRate/rollRate`（deg/s）成为真实积分状态；`prevVisual*` 只供渲染插值。
- `updateAttitudeInertia()`（解析属性后调用）用 roll 棱柱包围盒 + `mass` 算盒体惯量：
  `I_pitch = m/12·(height² + length²)`、`I_roll = m/12·(width² + height²)`（`rollCornersLocal()` 的 x/z 范围 + `roll.height`）。与旧的 `TILT_RATE` 一阶跟随不同，速度是状态、不会被每 tick 的目标差直接覆盖。
- 常量（**2026-12-27 修正后现行**）：`ATTITUDE_SPRING_OMEGA=8.0 rad/s`、`ATTITUDE_DAMPING_RATIO=1.0`（临界）、`ATTITUDE_MAX_RATE=360°/s`（普通/翻车角速度帽，右键 winch 同用）、**NORMAL 上抬瞬时对齐**（`anyRaiseTarget` 时该 tick 直接设姿态=拟合+G目标、角速度清0；不做弹簧等待；向下/其他仍ωn8临界弹簧）、`ROLL_TUMBLE_RATE_GRIP=20/s`、`ROLL_THROTTLE_RIGHT_SPEED=16.0/3.6 m/s`（HUD 16km/h）、`ROLL_THROTTLE_RIGHT_STRENGTH=0.0021`（wn8下0速最大=正常弹簧力矩0.21%，有效ωn=8√.0021≈0.367；日志姿态回正≈4.95s，旧.014为2.0s、旧.0225为1.6s）、`ROLL_TUMBLE_TIP_MU=0.8`（仅翻面强度力矩用，滑行仍.2）、**`ROLL_PROBE_FALL_G=10.0 blocks/s²`**（探针悬空的匀加速下落：ground=NaN **或**当前角点比自己的地面高 > `TILT_SUPPORT_DROP=0.45` 的低地面；2026-12-28 由0.7调为10）与 **`ROLL_PROBE_FALL_MIN_LEVER=0.02 blocks/deg`**（雅可比力臂下限 → α≤500°/s²；m12 前对缺失 pitch0≈247.5°/s²，每tick≤+25°/s）。**落地悬挂惯性**：`LANDING_SUSPENSION_TICKS=36`（1.8s）、`LANDING_SUSPENSION_DAMPING_RATIO=0.35`、`LANDING_SUSPENSION_MIN_IMPACT=1.0 m/s`（仅真实airborne落地、ROLL_NORMAL；期间暂停瞬时上抬，之后恢复）；**g-fall 只许在没有任何抬高目标（onGround 且 want>当前角点）时接管；地形抬高/爬坡仍走 ωn8/360 地形弹簧**（2026-12-28 用户：地形适配不能被 g-fall 拖慢）。上一轮曾把 ωn 8→6、cap 360→120，导致用户不想改的“地形适配上升”也变慢；本轮已恢复。

**积分器** `integrateAttitudeSpring(targetPitch,targetRoll,extraAlphaP,extraAlphaR)`：
```
K = I * ωn²          C = 2 * ζ * I * ωn
torque = K*(target-angle) − C*omega + I*extraAlpha    // angle/omega 用弧度算
omega += torque/I * DT      (clamp ±360°/s)
angle += omega * DT
```
ζ=1、ωn=8：20Hz 半隐式无超调；360°/s 帽下 90°阶跃约0.8s到2%，与旧 `TILT_RATE=4/s` 的 ~0.75 s 接近（地形上升/跟随恢复原速度）。惯量 I 进入真实弹簧/阻尼系数；所有车用同一 ωn/ζ 作归一化目标频率（等权重车响应一致），未来若给固定角冲量/外力矩则重车角加速度更小。**G 倾角公式不变**：`angle per g × REF_MASS/mass / spring force rate`，只是作为目标角而不是直接加在渲染上。

> **2026-12-27 修正（用户澄清）**：上一轮把**全局** ωn 8→6、cap360→120 是误伤——用户只希望“探测点没探到方块时下落”变匀加速，地形适配上升速度不应改。已恢复 ωn8/360、去掉单独 winch 帽。**仅当 active 探测点中有悬空点（ground=NaN 或角点高于自身地面 > TILT_SUPPORT_DROP=0.45）且不处于 threePointHold/lowContact latch/throttleRight/tumble，并且没有任何地形抬高目标（anyRaiseTarget=false）时**，走 `integrateProbeFall`：对悬空点的同一雅可比 `jp/jr`（blocks/deg）求平均，方向统一取 `u = −normalize(avgJp,avgJr)`（这些点竖直下降最快的角方向），`coeff = |(avgJp,avgJr)|`、`coeffEff = max(coeff, ROLL_PROBE_FALL_MIN_LEVER=0.02)`、`alphaDeg = g / coeffEff`，`omega += alpha·DT`、`angle += omega·DT`。无弹簧/阻尼/速度帽，远离奇异姿态时匀加速；接近 pitch/roll 90° 时雅可比→0，力臂取下限 → **alpha 上限500°/s²**（m12 前对缺失 pitch0≈247.5°/s²；旧g0.7≈17.3、g3≈74、g5≈124）。非NaN低地面的 `want` 仍是当前角点高度（只抬不吸）；g-fall 是重力，不是弹簧向下吸。一旦探针重新接触（gap≤0.45/无NaN），同一 ω 接回正常地形弹簧。任何探针需抬高（onGround true 且 wantK>w.y+1e-3）→ `anyRaiseTarget=true` → 不让 g-fall 接管，仍走 ωn8/360 地形弹簧（保持上升速度）。油门强度随ωn8重算为0.0225以保持0.6s表不变。RockProbe仍13/13 settle。

> **2026-12-27 晚复核（用户质疑后修正）**：上一轮把日志的160°/s/250°/s归因为“g5/g3异常堆叠”不成立——g=3、alpha上限150°/s²从静止1s也只有150°/s（平均角度变化约75°/s），短时间内叠不出250°/s。复核17:48:10.437→11.436同一Render：`air=false,onGround=false,fall=4.91,speed15.49,pitch17.6/roll35.4` → `air=true,fall7.36,speed14.93,pitch−191.7/roll173.8`，1s角度矢量变化约250°。在 air=false 的 supported 阶段若前探针**看到的是低处地面（有命中、非NaN）**，走的是恢复后的 ωn8/360地形弹簧：`alpha=ωn²·Δθ`，目标差30°→1920°/s²（一 tick +96°/s）、60°→3840（+192°/s）、90°→+288°/s；这才是快速来源。离地后 AIR 只保ω，且 `updateRollMode` 不在 AIR 调用→仍 mode0/face0，没有ROLL_OVER的tumble 60°/s帽。g5/g3奇异修复与力臂下限0.02仍保留（只针对缺失点；g 2026-12-28 再由3调到0.7，随后又扩展到低地面）。
>
> **2026-12-28 用户：g取10；地形适配怎么变慢**：上一轮把任何 gap>0.06 的非接触探针都送进 g0.7 g-fall，并把 g-fall 放在 spring 前——正常上坡/地形抬高只要有微小缝隙就被 g0.7 接管，所以慢得不像地形适配。修：g 0.7→10（α≤500°/s²，m12 pitch0≈247.5）；低地面阈值改回 TILT_SUPPORT_DROP=0.45；增加 `anyRaiseTarget`（onGround && 任一 wantK>w.y+1e-3）→ **有抬高目标时绝不走 g-fall，仍走地形弹簧**（2026-12-28 用户：上抬再快 → raise 分支 scale2.25 → 等效ωn12/ζ1/cap360；普通非raise仍ωn8）；gfall 仅在 `anyFalling && !threePointHold && !anyRaiseTarget` 时执行。
>
> **2026-12-28 用户：地形适配上抬的速度太慢了，再快一些**：raise 分支 `TERRAIN_RAISE_SPRING_SCALE=2.25` 只对 `anyRaiseTarget` 生效——K/C 同乘2.25 → 等效 ωn=8√2.25=**12 rad/s**，仍 ζ=1，cap仍360°/s；普通 G 倾斜/转向、翻车、油门/winch、g-fall 完全不变。`integrateAttitudeSpring` 的 springScale clamp 由 [0,1] 放为 [0,4]（原来传入2.25会被截成1；throttle scale≤0.0225不受影响）。
>
> **2026-12-28 用户：载具异常抖动 → 驻车/低速不再跑 g-fall，raise 增益加条件**：日志 09:04 试驾证明车辆停在陡雪坡（周围 snow 高度66→69）上；09:05:18 驾驶员下车后 `ign=false hb=true speed→0`，Server 的 pitch/roll 仍从 −30/−43° 摆到 −16/−31° 再回 −25.6/−22.3° 共约11s才停。原因：`restingParked` 之前不存在 → g=10 的低地面 g-fall 与任何 raise 目标交替把车体往下压再被弹簧拉回。修复：`restingParked = rollMode==NORMAL && speed<1 && (handbrakeApplied(driver) || !isEngineRunning())`，此状态不执行 `integrateProbeFall`（仍走 ωn8 临界地形弹簧，want 只抬不吸=零下拉）；`anyRaiseTarget` 仍用于阻止 g-fall 抢占，但ωn12上抬增益还要求 `rollMode==NORMAL && speed>0.05 && maxRaiseDemand>TERRAIN_RAISE_BOOST_MIN_LIFT=0.05 blocks`（wantK−当前角点高度的最大值，真正台阶/上坡才加速；普通倾斜行驶的微小残差回 ωn8，避免陡坡噪声被放大）。ROLL_OVER 的 g-fall/latch/ωn8 完全不变（RockProbe 13/13仍然）。

>
> **2026-12-28（后续）用户：探测点上抬要几乎瞬间，穿模明显；滑行应面贴地；翻面阻力随角度/重心变化**：①NORMAL 的 `anyRaiseTarget` 不再走 ωn12 弹簧——该 tick 直接把 `visualPitch/Roll` 设为拟合+倾角目标并清 pitchRate/rollRate（`else if (anyRaiseTarget)` 分支）；非上抬（向下、G松开、静止残差）仍走 ωn8 临界弹簧。去掉 `TERRAIN_RAISE_SPRING_SCALE/BOOST_MIN_LIFT` 死常量。②ROLL_OVER 权重改为 **`contactMix=mix×rollingStrengthAlongVelocity`**：`springWeight=1−contactMix`、`grip=5+15·contactMix`。长边 strength .114 时即使 speed 高 springWeight≈.89，拟合弹簧把当前检测面贴平地面再滑（不再“哪个角度着地就那个角度滑”）；短边 strength1 才主要走滚动伺服。③翻面所需力现在随角度变化：拟合弹簧力矩 ∝ 当前面偏离量；随重心变化：`rollDetectionFace` 用 `rollMassCenter` 决定重心垂线何时越过支撑棱→换面→目标切换；两者都还在。④恢复 gfall（ROLL_OVER）与统一律/阻尼承接；PROBE 13/13 settle。


**各地面/空中分支**：
- **NORMAL**：地形 fit（4 点最小二乘）+ `tiltDegPerG`×signedLatG/longG 得到目标 → 弹簧积分。转弯 G 力与地形变化因此都有角惯性/滞后，不再瞬间贴合。
- **AIRBORNE**：无地面弹簧/无额外扭矩；只 `angle += omega·DT`，**保留离地时已有的角速度**。删除 `applyTakeoffSpin()/TAKEOFF_SPIN_*`、`detectionFaceTilt()`：不再按离地角度生成翻转角速度。落地时同一 `omega` 进入地面弹簧；若落地冲击≥1.0 m/s且为 ROLL_NORMAL，接下来 1.8 s 内地面弹簧用欠阻尼 ζ=0.35（自然俯仰/侧倾过冲），并叠加一个**纯视觉垂直悬挂振荡**（ω=10rad/s、ζ=.28；落地给向下速度 `clamp(0.10·impact,0.15,2.5)` blocks/s——2026-12-29 五十八改："从高处摔落到底面时悬挂应该因惯性上下弹"：旧上限 1.0 把所有 ≥10 m/s 落地压平成同一次 ~10cm 下蹲，高坠与小跳手感一样；2.5 后压缩随坠落高度比例增长，15-25 m/s 落地≈14-25cm 下砸+2-3 次振铃）。窗口期间暂缓 NORMAL 的瞬时上抬对齐；窗口结束回 ζ=1.0/瞬时对齐并清零垂直偏移。垂直偏移只加到模型渲染、第一/三人称相机锚点与灯光原点，不动物理/OBB。**扣血的落地在落点喷岩浆火花**（2026-12-29 用户：“载具受到摔落伤害也应该在落地点生成火花”；`spawnLandingSparks` 与撞车火花同粒子同数量曲线 `min(2+impact·0.5,10)`，服务端 only；`hurts` 判据=撞伤同一条：`impactSpeed ≥ FALL_DAMAGE_THRESHOLD && fallDistance > 3 格`——软着陆无火花。**六十四改（用户：“滑行，撞击，落地产生的火花应该在接触位置密集产生，而不是在实体位置产生”）**：三类火花全部改用 `hullCornersWorld()`（roll 棱柱 8 角世界坐标）按真实接触角拆分爆发、紧凑扩散 0.12-0.15——**撞墙**=沿墙法向投影最远的角对（前导面竖直棱，上下角覆盖撞击高度带）、**磨地滑行**=当前检测面贴地环最低角带内沿滑向最前的 2 角（前导棱）、**落地**=全棱柱最低角带（0.25）内所有角（平摔 4 角均分、斜摔先着地角全量）；数量曲线不变）。
- **ROLL_OVER（2026-12-28 统一翻滚律，不再按速度切换两套物理；2026-12-29 补“长方体感”两项）**：原先进度分支的 `tumbleNow = speed ≥ ROLL_TUMBLE_MIN_SPEED` 已删除。现在**所有速度**都用同一个连续混合：
  - **支点棱重力矩（2026-12-29 用户：“滚起来像个球，而不是一个长方体”）**：旧律只把 ω 伺服向纯滚动率 v/r——轮/球物理。现补：面贴住期间绕**前导棱**的重力恢复矩 `α = −g·lever/d²`（lever=CG 到支点棱的水平距离=翻面强度同源的原始杠杆，d=hypot(hCG,lever) 下限 0.25）——翻滚逼近每个顶点时减速“犹豫”、lever 随重心垂线接近棱边缩到 0，随后换面；`ROLL_PIVOT_TORQUE=1.0`（0=关，恢复球感）。**六十五改：油门回正（throttleRight）期间力矩让位**——力矩 ≈280°/s² 会压死回正弹簧（有效 ≈10°/s²），残骸按 W 也翻不过平衡棱、±25° 永荡（用户报的“闪烁+下车后翻着”）；回正是驾驶员指令独占姿态，力矩只管被动翻滚与静置。
  - **拍面损失（同上）**：检测面翻转沿（=落上新面的瞬间）真旋转中（角速合计 >15°/s 或 speed≥1）角速度 ×`0.60`、平移速度 ×`0.85`——一面一面“哐哐”翻的节奏；慢速沉降/绞盘换面不扣（`ROLL_FACE_SLAP_*`）。
  - `mix = clamp(speed / ROLL_TUMBLE_MIN_SPEED(1.0), 0, 1)`；**`contactMix = mix × rollingStrengthAlongVelocity`**；`springWeight = 1 − contactMix`。
  - 角运动先加地面拟合弹簧（`ωn8, ζ1`，权重 springWeight），再用接触伺服把角速度拉向滚动目标：
    `ω_tumble = (−along·rate·sPitch, side·rate·sRoll)`（rate = min(60°/s, deg(speed/r)·0.5)），伺服率 `grip = 5 + (20−5)·contactMix`（s⁻¹）：**静止时 5/s 粘性朝 ω=0，强滚动方向 moving 时最高 20/s**。
  - **滑行面贴地（2026-12-28后续）**：长边方向 strength .114，即使 speed≥1 仍有 springWeight≈.89——拟合弹簧把当前检测面压平贴地再滑，不会保留翻滚停止时的任意倾角滑行；短边 strength1 时 springWeight→0，仍为纯滚动伺服。贴面目标/换面门槛由 `rollDetectionFace` 的 `rollMassCenter` 决定，所以翻面所需力随角度（拟合弹簧力矩 ∝ 偏离量）与重心（重心垂线何时越过棱）变化。
  - speed=0 时：若 `anyFallingProbe && !threePointHold && !anyRaiseTarget`，**仍执行探测点 g-fall**（g=10、力臂≥0.02，权重 `springWeight=1−contactMix`）；否则走 ωn8 临界拟合弹簧。无论哪种都再加 5/s 粘性阻尼朝 ω=0。speed≥1 且 strength1 → springWeight0（旧20/s纯滚动伺服）；中间连续渐变。**没有阈值跳变、也没有禁用 g-fall**：探测点正常的上抬/下落物理仍保留。粘性阻尼抑制停下后的“不倒翁”来回弹；`restLatched` 仍可冻结。
  - **磨地火花（2026-12-29 用户：“载具翻滚时如果不是轮胎面触地的话应该在地上磨出火花，和撞车一样”）**：翻滚滑行段中 `!onWheels`（检测面非底面）且未腾空且滑速 > `ROLL_SCRAPE_SPARK_MIN_SPEED(1.0 m/s)` 时，服务端每 2 tick（10Hz）在滑行方向前缘（`velocityYaw × boxWidth/2`，y+0.3）喷岩浆火花 `spawnScrapeSparks()`，数量 `clamp(1+speed·0.4,1,4)` 随滑速——与撞车火花同粒子同路子但**持续**；轮面着地的打滑/滑行不触发（轮胎磨出来的是烟不是火花）。
  - **上抬 boost 不作用于 ROLL_OVER**（只 NORMAL）；翻车时无 G 倾斜。
  - **接触面摩擦 × 支点 × 重心杠杆（2026-12-28 最新，替代 aspect^4 经验指数）**：对当前贴地面 `face`，`hCG`=重心 `rollMassCenter` 到该面平面的高度；对 pitch/roll 各自的真实世界旋转轴 `a`（`R=Ry(yaw)Rx(-pitch)Rz(-roll)`：pitch 轴=`Ry(yaw)e_x`，roll 轴=`Ry(yaw)Rx(-pitch)e_z`），取水平 `n=up×a_horizontal`，在支撑面四角的水平投影中：
    `lever(+rate)=max(n·corner)−n·CG`，`lever(-rate)=n·CG−min(n·corner)`（正 rate 时 n·r 大的一侧被压向地，所以那条就是支点棱）。`strength(sign)=clamp(μ·hCG/lever(sign),0,1)`，**μ=`ROLL_TUMBLE_TIP_MU=0.8`**（2026-12-28 用户：翻面还是偏难，翻面计算摩擦改为0.8；非轮面滑行减速仍用 `ROLL_OTHER_FACE_MU=0.2`）。即**摩擦翻倒力矩 μmg·hCG 对重力回正力矩 mg·lever**之比；随当前姿态角度、贴地哪一面、重心坐标（face z/x 偏移也改变 lever）变化；`a`近竖直（pitch≈90° 的 roll 轴）→该 DOF 是自旋，strength0。`tumbleStrengths(face)` 返回 `{pitchPos,pitchNeg,rollPos,rollNeg}`。
    m12 例子（平放，yaw0；μ=.8）：roof 面 pitch .624、roll 1.0；front(+z)down：pitch+（向轮子）1.0、pitch−（向车顶）1.0（.257×4>1）；right(+x)down：pitch± .464、roll+（向车顶）.596、roll−（向轮子）1.0；bottom .068/.120。m274：roof .720/.984、front pitch+1/pitch−.888、right roll+.652/roll−1；m808 roof .240/.400/pitch−.400、front pitch+1/pitch−1（.667×4>1）、right roll+1/roll−1。整体比μ=.2时容易4倍（到1封顶）：车头/侧立时都较易翻回轮子，同时向车顶方向也不再被过低固定强度卡死。
  - **方向投影不再是底朝天假设**：旧 `along→pitch, side→roll` 只适用于底面朝下；现在统一用纯滚动 `ω_dir=up×v`（v 水平速度方向）投影到上述真实 pitch/roll 旋转轴：`tumbleRateP=rate·projPitch·strengthPitch`、`tumbleRateR=rate·projRoll·strengthRoll`（proj 符号也选定对应 signed strength）；只有落在面内切向的分量才翻面，过面法线的分量不驱动翻滚（滑行时贴面）。`rollingStrengthAlongVelocity` 用同一投影+signed strength 的 hypot（0..1），喂给 contactMix（贴面滑行）与滚阻。
  - **滚动阻力（有速度时）**：非轮面且 direction/strength>0 时，速度额外减 `ROLL_TUMBLE_ROLLING_RESISTANCE=1.2 m/s² × rollingStrengthAlongVelocity`（与 μ=.2 的 1.96 叠加）。用 μ=.8 的强度：m12 roof→side 1.0→+1.2；right→roof .596→+.715；right→wheels1→+1.2；front→roof1→+1.2；bottom .068/.120→+.082/.144。强度越低，接触 servo/速度阻力也被 signed strength 连续衰减。
  - 悬空侧旧 3.5°/tick 的 `stepP/R` 只用于低接触 latch 反向检测；动态 extraAlpha 仍0。三点支撑≥3接触 /低接触latch /油门回正 / winch 优先级不变。RockProbe 仍 13/13（speed=0 的统一律特例，包含 gfall+5/s阻尼）。
- **低接触停驻 latch（§3.4.4b）**：仍用旧 `TILT_RATE` “wanted step” 反向来检测极限环；latch 时把 **omega 清零并保持角度**。在统一律下即使未 latch，5/s 的静止粘性也抑制残余抖动。RockProbe H/J 新终值 pitch48.09/roll−130.25（face1）不在原地来回。
- **THROTTLE RIGHTING**：触发条件不变（ROLL_OVER+侧面2..5+非空+引擎+throttle+authoritative），但把同一个弹簧的 **target 设为 0**，经惯量积分回正；旧 `3°/tick` 直线 step/`ROLL_THROTTLE_RIGHT_MAX_STEP` 删除。松开油门立即回到 fit 目标。
  - **2026-12-27 力随速度衰减（用户）**：`f = clamp(1 − speed / (16.0/3.6), 0, 1)`（HUD 16km/h = 内部4.444m/s；速度0时最大，16km/h降为0）。油门回正的弹簧/阻尼力矩整体乘 `ROLL_THROTTLE_RIGHT_STRENGTH(0.0021) × f`，f=0时 `throttleRight=false`。
  - **2026-12-28 用户：油门回转先约2秒、随后改为约5秒**：strength 0.0225→0.014→**0.0021**（有效ωn=1.2→0.947→0.367，仍临界）。用日志实际侧翻姿态(−179°,63°) + 真实`rollDetectionFace`20Hz模拟：旧0.0225约**1.6s**回到底面判定可恢复，0.014约**2.00s**，0.0021约**4.95s≈5s**；纯侧90°→底面相应更短。速度因子f仍按比例变慢，≥16km/h无油门回正。
- **ROLL_RIGHTING（右键 winch）**：进入时清零角速度/latch；`stepRighting()` 用同一临界弹簧目标 0并按 `ROLL_RIGHT_TICKS=30` 结束（结束后残余角/角速度归0、模式 NORMAL、resyncDrivetrain）。旧的 `rollRightPitch0/Roll0` 与直接 smoothstep 删除。
- **删除**：`TAKEOFF_SPIN_GAIN/MAX/MIN`、`applyTakeoffSpin`、`detectionFaceTilt`（`hullCornersAt` 仍供 `hullFlipped` 用）、`justLanded`、`LANDING_TICKS`、`landingTicks/landingFrom*`、`BOUNCE_*`、`bounceAmp*/bounceTicks/bouncePitch/bounceRoll/prevBounce*`、`startLandingBounce/stepLandingBounce`、`getPitch/getRoll` 的 bounce 项；`ROLL_THROTTLE_RIGHT_MAX_STEP`。旧的落地4 tick blend/人工阻尼正弦回弹由惯性弹簧自然响应替代。
- **保留**：fit 的 4 点最小二乘/线搜索、三点支撑、低接触 latch、`pinHullCorner/restHullOnGround`（积分后仍贴地）、`rollDetectionFace/updateRollMode` 3 tick 滞回、翻滚摩擦、下坡重力、`normaliseAttitude`（**已删 landingFrom 折叠**）、OBB/相机都读 `getPitch/getRoll` 的插值状态。

**网络/handover**：`VehicleHullStatePayload` 字段现为 `(entityId, pitch, roll, pitchRate, rollRate, speed, velocityYaw, mode)`；`syncHullToServer` 在 over/handover 时把角速度**和 client 的 speed/velocityYaw** 一起发给服务器；`acceptDriverHullState` 校验有限值、钳制写入 rates 并采纳 speed/velocityYaw（以前只有 pose，09:24 日志出现 Server mode1 speed0 / Render18 的分叉）。仍按 pitch/roll 重算 `rollFace`；`syncRollState` 进入 RIGHTING 时清 rates/latch。这样驾驶者下车→服务端接手时保留同一速度和角惯性，不再各自跑一套物理。

- **RAISE GATE + NO DOWNWARD PULL（2026-12-27 user，最终口径）**：探针地形适配现在**只在“向上抬”时有非零目标**。
  - 对每个非 NaN 探针：先算 `wantK`，然后 **`wantK = Math.max(wantK, w.y)`**（w=当前 active 角点世界坐标）。低处地面（`g<base−TILT_SUPPORT_DROP` 的深坑，或普通低洼）不再产生向下的弹簧目标——这是“地形弹簧把探针向下吸”的根因（冲崖时前轮先悬空但前探针仍探测到低地面 → fit target 大幅向下 → ωn8 弹簧一 tick 可加96–288°/s → 离地后 AIR 原样保留）。
  - **RAISE GATE**：随后若 `onGround()==false`（载具原版碰撞箱悬空），再 `wantK = Math.min(wantK, w.y)` → 所有非 NaN 目标正好等于当前角点高度（零残差，不可抬也不下拉）。`onGround()==true` 且有高于角点的地面时才允许向上抬（上台阶/爬坡）。
  - `updateVisualTilt` 在 tick 末 `move()` 后运行，所以 `onGround()` 是本 tick 原版碰撞箱结果。`raw[] / terrainPitch / terrainRoll` 仍取真实地面高度：坡度物理、滚车 μ=.2/下坡重力不受这条只影响姿态 target 的 clamp 影响。
  - **NaN/low 点不受 want clamp**：NaN 缺失点仍 `want=w.y−24`；非NaN want 仍只抬不吸（=当前高度）。但任何悬空点（NaN 或 gap>0.45）在 **anyRaiseTarget=false** 时按 g=10（力臂≥0.02→α≤500°/s²、下降梯度方向）匀加速下落；只要 onGround且某 wantK>w.y+1e-3（`anyRaiseTarget=true`）就不让 g-fall 接管；NORMAL 且 anyRaiseTarget 当 tick 直接把姿态对齐到拟合+G目标并清角速度（瞬时上抬，见上）。G 倾斜（fit 后加到 targetPitch/Roll）、三点支撑/低接触 latch、翻车 `restHullOnGround` 摆放不动。RockProbe不模拟onGround/raise gate，只同步只抬不吸+gfall阈值。

**探针/验证**：
- `tools/RockProbe.java` 同步新积分（默认 `FIX=true`：角弹簧+惯性；`nofix` 仍做旧直接-step 对照）。当前默认 **13/13 `=> settles`、0 limit cycle**；2026-12-28统一翻滚律（speed=0: 探测点gfall或ωn8弹簧 + 5/s粘性）后13/13 settle、0 OSCILLATES、0 slowly；H/J 新终值 pitch39.62/roll−137.16（face1）。`nofix` H/J 仍各278次翻转。
- `FrictionProbe.py` ALL CHECKS OK；`gradlew build -x test` 退出0。**未进游戏实测**（见 devlog 九）。


**F3+B 调试叠加（2026-12-29 用户需求）**：开 F3+B（显示碰撞箱）时，除既有 OBB 黄框外，`HaloOmniMotiveClient.onRenderLevelStage` 还画翻滚求解器**自己的几何**（`debugRollCornersWorld/debugRollMassCenterWorld`，插值跟随模型而非 20Hz 跳动）：**8 个探测点**=轮定位四边形抬高 `roll.height` 的棱柱角（白色小十字）、**6 个探测面全部框出**=棱柱 12 条棱（淡蓝），**当前探测面红色高亮**（`rollFace`，即重心垂线穿出的面）、**重心**（绿色小方块）与**重心垂线**（绿色竖线，上 +1.2 下 −3.0）——调教配重移动 `rollMassCenter` 时可直接看到重心与垂线变化。**十一改（2026-12-29）**：这些调试线不再一律透视置顶——**非玩家乘坐**的载具改用**深度测试**批（`OBB_LINES_DEPTH`：LEQUAL 测试、不写深度、VIEW_OFFSET_Z 防与模型面 z-fight），被地形/墙/其他车体正确遮挡（与地面线框同规则）；仅玩家**正在乘坐**的那辆车保持透视置顶（`OBB_LINES` 无深度测试），驾驶时自己的探测点/重心仍穿透车身可见。

### 4.1 高速移动是**分步**的（爬坡与隧穿）

`runPhysicsAndMove` 把一 tick 的位移切成每段 ≤ `MOVE_SUBSTEP = 0.5` 格，逐段 `move()`。

原版 `Entity.collide` 的自动踏步只搜 `maxUpStep` 一次，而一 tick 的位移随速度增长（140 km/h = **1.95 格/tick**）：
一段 1.9 格的位移爬一个陡坡需要一次抬升 1.9 格，低速（0.3 格/tick）明明爬得上去的坡在高速就会"撞墙"
（火花 + 掉血 + 被挡停）。分步之后每一段的抬升需求 ≤ `0.5 × tan(坡度)`，远小于 `overcoming heights`，
所以**爬坡能力与速度无关**；顺带消掉了高速隧穿。

### 4.2 踏步：一条路径同时管"爬坡 / 出坑 / 撞墙"（2026-11-24）

**症状**：① 高速**沿方块斜对角爬坡**误报撞击；② **1 格深的坑**——车掉进去后在对面 1 格坎上"撞墙"（火花 + 伤害 +
速度清零），明明能爬上去。

**根因**：原版 `Entity.collide` 的踏步条件是 `maxUpStep > 0 && (onGround() || 下落被挡) && (x 轴被挡 || z 轴被挡)`。
- 斜对角：踏步会尝试，但"抬整车 + 重试 dx/lift/dz"的搜索在**方块棱角**上失败 → 子步被削短 → 判"被挡" → 速度被钳制 + `hardHit`。
- 1 格深坑：车越过坑沿时**腾空**（`onGround()` false、下落也没被挡）→ 原版踏步**根本不尝试**；而空中专用的
  `airborneClimbLift`（旧）触发条件狭窄、还要求抬起来后完全不碰任何方块，坑沿处正好卡在极限 → 不抬 → 判"被挡"。

**修法：只保留一条路径 `moveWithStepAssist(piece)`**

- 每个子步先正常 `move()`；水平位移 < 90%（`STEP_ASSIST_TRIGGER`）才重试；
- 用 `0.08 / 0.2 / 0.45 / 0.9 / 1.6 / 2.0` 格（`STEP_ASSIST_LIFTS`，由小到大、上限 `maxUpStep`）抬起来重试这一小步；
- **两条安全规则**：抬升前 `level().noCollision(box.move(0, lift, 0))`（绝不把车壳抬进方块）；**只有把水平位移
  找回来（≥97%）才保留**，否则还原精确位置并补一次原来的 `move()`（碰撞标志描述最终位置）；
- **地面和空中都走这条路**（删掉了 `airborneClimbLift`）：树/高墙抬起来也换不回水平位移 → 全部失败 → 撞；
  1 格坎、楼梯、路沿、坑沿能换回 → 平稳上去。能力上限始终是 `maxUpStep`。
- **抬升后立刻落面**：保留抬升后再 `move(0, -lift, 0)`（碰到地面就停，不会穿下去），让 `onGround()` 同一 tick 成立。
  否则车壳会悬浮 2~3 tick，而"腾空"分支是**切断推力**的——那样每上一级台阶都会丢几 tick 动力，陡坡就爬不动了。
- **没有参与的东西**：`wallSliding`、`clampVelocityToWall()`、`COLLISION_HARD_BLOCK = 0.5`、火花/伤害的上升沿
  全部保持原样；这套改动只决定"这一步抬不抬得起来"。

**几何范围**（m12，`hitbox` 2.5 → 半长 1.25 格）：踏步需要的抬升 ≈ `1.25 × tanθ`，越野胎 `maxUpStep = 2`
格 → 约 **58°** 以内的坡都在能爬范围内（街道/运动胎 1 格 → 38.6°，竞速胎 0.5 格 → 21.8°）；更陡的照样是墙。

## 5. 悬挂

- `turning radius multiplier`：底盘转向半径 × 该值（1 = 不变）。
- `high-speed steering lock`：`trigger speed ratio`（触发速度百分比）、`max lock ratio`（极速时保留的最大舵比例）。随速度从触发点到极速线性衰减打舵能力（含打舵速度）。

## 6. 可靠度（伤害减免）

`reliability`（比例，可为负）按伤害类型 × 系数：
- 爆炸 ×0.2、近战（直接非投射物）×0.8、远程/未知 ×1。
- 最终减免 = Σreliability × 系数，钳 ≤100%；负值 → 受伤更多。

## 7. 其余（重量 / 抓地力 / 制动效率缩放）

- **刹车需求** `brakeAccel()`：`BRAKE_REF(11) × (gripLimit()/REF_GRIP=1.0) × (REF_MASS/mass)^1.5 × breaking efficiency`。**这只是需求加速度**：§14 求解器用接地点摩擦上限钳制实际制动力——轮式是摩擦椭圆，纯纵向需求被纵向半轴 `capLon = longitudinalFriction × gripMultiplier × N` 钳制；履带是 `capLon = longitudinalFriction × …`。m12 + 越野胎（μ_lon=.65 / μ_lat=.80）的刹车需求 ≈9.85 m/s²，实际被纵向钳到 **0.65g≈6.38 m/s²**（探针 8 m/s 到停 **1.25 s**）。手刹不乘这个需求：锁死轮由滑动摩擦向量直接求力（轮式按同一椭圆沿滑移方向，直滑用 μ_lon；§9/§14.4）。
  **2026-12-29 起脚刹抱死（“将刹车改为抱死轮胎”）**：无电子设备的轮式底盘，当 `mass·brakeDecel/n > capLon`（刹车力矩超过轮胎纵向上限——真实车轮抱死的同一判据）时，本 tick 全部接地点改走 `locked` 滑动路径（§14.4）：一个反向于接地点速度的力、失去滚动横向抓地（制动中 A/D 没有正常转向权）、`drifting=true` → 胎烟/打滑声；直线刹停距离与旧滚动钳制相同（同一上限）但**特性完全不同**（抱死、不可转向、冒烟尖啸）。需求不足上限的重车/弱刹车底盘（`massScaled`/制动效率缩水后 < capLon）仍按滚动需求刹、**不锁**——制动效率字段继续有效。倒车刹 `REVERSE_BRAKE=6` 缩放后通常低于上限 → 不锁（物理一致；要锁可调高它）。装电子设备的底盘见 §8 的 ABS。
- **自然减速** `NATURAL_DECEL`(2.5) 按质量缩放（`massScaled`）**再乘 breaking efficiency**，在 §14 中作为每个未锁死接触点的纵向阻力施加；驱动时按 `(1 − pedal)` 线性衰减（踩满 = 0，松油门 = 完整滑行减速）。越重、制动效率越低滑行越远。m12（2780 kg）探针实测滑行 −2.80 m/s²、2 s 后松油门 1 s 从 8.00 → 5.20 m/s。
- **坡度**：重力沿坡分量 `g·tanθ` 在求解前加入速度（半隐式），法向载荷 `m g cosθ` 决定各点摩擦上限（§14.5）。`GradePhysics.resistance` 仍用于 `updateGear` 的负载感知换挡提示（含 `Crr/cosθ` 滚阻项）。
- **倒挡**：有变速箱时速度上限 = **倒挡齿比到红线的车速**（由 `reverse ratio` 推导，不再是固定的"极速 1/6"）；无变速箱时仍是极速的 1/6。倒挡**只有"加速"这一支走齿比**，W（刹停）与滑行仍是常量，按质量 **与 breaking efficiency** 缩放。详见 [powertrain.md](powertrain.md) §2.6。
- **两个效率是分开的**：`engine efficiency` 只乘驱动推力（动力总成内部/回退曲线的速度节点），`breaking efficiency` 只乘滑行与刹车需求；互不影响。
- **甩尾转向惯性**：旧 `DRIFT_*` / `SLIP_*` / `TURN_DRAG_COEFF` / `SPIN_TURN_OMEGA` / `updateSlipAndDrift` / `updateTurnDrag` 已随速度状态机删除。转弯快慢现在来自逐接地点横向摩擦、驱动力与车身惯性 `I = m(W²+L²)/12`（§14）；`steeringMultiplier` 仍按损坏的转向轮缩小目标转角。
- **G 力倾斜** `tiltDegPerG()`：底盘数据字段 `roll.angle per g`（缺省 6）× (REF_MASS/mass)——越重倾斜越小（更稳）；m12 写 6，实际 ≈ 6.3°/g 维持原手感。
  - **没有角度钳制，超过平衡角就会翻车**：车壳是 `roll.locators`（4 个定位点）+ `roll.height` 构成的
    长方体，重心垂线穿出底面 = 正的；穿出别的面 = **翻车**（切断操作、落地 1 秒踢人、右键 1.5 秒回正）。
    详见 [m12-animation.md](m12-animation.md) §4.2。
  - **地形只往上抬**：探测点地面低于车底基准时按基准算（不往浅坑里折下去）；地面低超过 0.45 格或下方
    **没有方块**时那个角才向下掉，且不限角度。物理用的坡度仍是原始值。
    **2026-12-29 起悬空探针在 NORMAL 拟合里冻结**（用户：“现在我有g-fall了还需要 NaN 拟合需求 −24 格吗”）：探针
    下方无方块（冰洞通水）时不再给拟合塞 `−ROLL_DEEP_DROP(24格)` 的深潜需求——那条需求曾把拟合目标瞬间推到
    ≈87°，再被瞬时上抬分支单帧贴上去（冰湖小坑“突然诡异旋转立起”的主因）。现在 NORMAL 下悬空探针冻结于当前
    高度（同三点支撑的零残差规则），下潜只由 g-fall 物理驱动；**ROLL_OVER 保留 −24**（残骸翻下悬崖的拟合弹簧
    靠它，悬崖轮调过的行为）。瞬时上抬分支保留——那是 2026-12-28“上坡瞬时贴地防穿模”，毒目标没了它只会干正事。
  - **翻滚有位移**：姿态转完后车壳被钉在它踩着的那个角上，所以滚过去会真的走（不是原地转）。
  - `motorcycle center of gravity: true`（高重心两轮车）只把 **G 力侧倾**反向（压弯）；地形侧倾仍按地面，不做反向。
- 仍为固定常量的：转向爬升率、转弯掉速、滑移累积/衰减、抓地恢复、胎烟/碰撞伤害等（数据化收益低，保持原手感）。
- 重力/攀爬/碰撞/客户端预测等见旧 [physics.md](physics.md)（归档）。

## 8. 电子稳定（电子设备配件）

`balanced electronic devices` 配件提供电子稳定（`stabilitySensitivity`）：甩尾时（上一 tick `drifting = true`）检测**速度方向与车头方向的夹角**（slide 角，度），按 `electronic stability` 曲线对**正打**（轮转角目标与当前 yawRate 同号）**锁舵**——把 §14 的**目标轮转角 × 灵敏度**（灵敏度 1 = 不锁，越小锁越狠；轮转角随后仍按 `STEER_SMOOTH_RATE` 平滑靠近）。这只作用于**轮式**底盘；履带没有目标轮转角，暂不应用该曲线。节点间线性、两端钳制，**首节点必须为 `sensitivity:1`**（小夹角不锁）。反打（目标转角与 yawRate 反号）与松开不受影响。

- 示例曲线 `[{angle:20,sensitivity:1},{25,0.3},{35,0.3},{40,0.5}]`：slide ≤20° 正打不锁 → 20–25° 打舵目标线性降到 30% → 25–35° 维持 30%（甩尾中最多只能打 30% 舵，防甩过头）→ 35–40° 回升到 50%（可维持大角度甩尾）。
- 只作用于**甩尾时**的正打；抓地状态与反打救车保持原手感。不装该配件 = 无电子辅助（原手感）。

**牵引力控制（TC，2026-12-28 用户需求：装了电子设备的载具在检测到打滑时略微限制发动机输出以恢复抓地）**：
- **安装门**：`!electronicStability.isEmpty()`（装了带 `electronic stability` 曲线的电子设备；4 个出货电子设备都有；空=无电子设备→不触发）。
- **打滑信号**（上一 tick 的摩擦解）：`tractionSlip = anyDrive && anyLongSlip` —— 轮式驱动时纵向摩擦椭圆已饱和（`driving` 且 `fd` 超过 cap，`wheelSpin` 的纵向来源；**不含** 履带原地转向强制置的 `wheelSpin`）；**或** `drifting`（横向滑动/手刹滑移）。任一成立且本 tick 有驱动时触发。
- **削减**：TC 削减上限**默认 15%**（2026-12-29 起为逐车可调的"打滑功率限制"滑块，0..50%，见 §16）；`tractionControlCut` 以 12/s 指数 attack、4/s 指数 release 平滑（20Hz：attack 1tick≈6.8%、2tick≈10.5%、3tick≈12.5%；松开打滑后≈0.25s恢复63%）。`forwardDriveAccel()`/`reverseDriveAccel()` 的返回值乘 `1 − tractionControlCut`（在换挡 cut/trackDriveEfficiency/driveThrustFactor 之后）。
- **只削驱动需求**：不改摩擦 cap/法向载荷/横向力、不碰刹车、手刹、换挡逻辑、引擎 RPM 显示（`wheelSpin` 仍让转速表 free-rev；TC 只降低轮上驱动力）；undriven/off-throttle 时无效果。track pivot 的强制 wheelSpin 不算 tractionSlip，不会削原地转向。
- 状态：`tractionSlip` 每 tick 在摩擦求解开始清、末尾重算；rollover/air 分支把 tractionSlip/tractionControlCut 清零。为预测各端一致，TC 只用本端同一摩擦解结果（无新增同步包）。

**防抱死（ABS，2026-12-29 用户需求：将刹车改为抱死轮胎，装有电子设备的载具限制抱死力度模拟 abs）**：
- **安装门**：与 TC 相同的 `!electronicStability.isEmpty()`（装了带 `electronic stability` 曲线的电子设备；空=无电子设备→脚刹直接抱死，见 §7）。
- **削减**：轮式脚刹需求被钳到 **调教"ABS介入率"（默认 0.9，2026-12-29 起逐车可调，见 §16）× capLon**——永远到不了锁定阈值（`mass·brakeDecel/n > capLon`），轮胎保持滚动：制动中**保持转向权**（横向需求与纵向需求仍共享摩擦椭圆，急弯同时满舵仍可能一起饱和——ABS 救不了物理上限）、不触发抱死烟/声、轮子照转。
- **代价**：直线刹停减速度 0.9×capLon（街胎 ≈7.07 m/s²，比抱死滑动的 7.85 长约 10%）——电子设备“限制抱死力度”换来的可控性。
- **不干预**：手刹仍是纯机械全轮锁死（ABS 不管手刹）；TC 只削驱动、ABS 只钳刹车，互不影响；履带脚刹维持原需求制（capLon 钳制，无锁可言）。
- 状态：`brakeLockActive` 每 tick 在 `updateFrictionPhysics` 内重算（本地+服务端同源），rollover/air/`syncPhysicsFromServer` 清零；无新增同步包。

## 9. 手刹（驾驶中按住空格）

按住**空格**（原版跳跃键）即拉手刹，松开恢复；**熄火/无人时 `handbrakeApplied()` 强制拉起**。§14 摩擦模型下的三个效果：

| 效果 | 实现 | 说明 |
| --- | --- | --- |
| **切断动力** | `updatePhysics` 的 `handbrake` 让 W/S/倒挡驱动分支不产生引擎推力 | W 不能前进、S 不会挂倒挡；`throttleLevel = 0`，引擎音效进入松油门状态 |
| **引擎怠速** | `updateEngineSpeed(..., handbrake)` 的目标转速改为 `idleRpm()` | 离合器分离，转速不再随齿比/车速；松手后按显示缓动回到 `rpmAt(速度, 当前挡)`。这是动力总成的第三种转速状态，见 [powertrain.md](powertrain.md) §1.3 |
| **全部轮胎抱死 → 滑动摩擦** | `locked = handbrake \|\| brakeLockActive`（**所有**接地点：轮式四轮 / 履带四点；`brakeLockActive` = 无电子设备的轮式脚刹力矩超上限，2026-12-29，见 §7/§8 ABS）；每个锁死点给**一个**与接地点速度反向的力，`fmag = min(lockCap, (m/n)·slip/Δt)`。**轮式 `lockCap = slip / hypot(vLon/capLon, vLat/capLat)`**（同一摩擦椭圆沿滑移方向：纯直滑→capLon、纯侧滑→capLat、斜滑在椭圆边界）；**履带 `lockCap = capLon`**（独立纵向上限） | 轮式锁死力方向仍反向于接地点速度，前轮不再有滚动横向抓地：直线拉手刹 yaw=0，A/D 不能像正常转向那样改变方向或救回甩尾（从甩尾中 A/D 0.5s 仅差 yaw 0.104°、ω 0.0075，远小于滚动时的几十度——各向异性椭圆只让制动力大小略随轮向变化，不恢复转向权）。**直滑制动力用纵向 μ，所以比旧总 μ=.8 弱**（8 m/s 手刹 1s 余 1.62 m/s、约1.25s 停）。不再有 `HANDBRAKE_LATERAL_GRIP`/`HANDBRAKE_BRAKE_RATIO` 常量 |

- **打滑/烟**：四轮车在 `handbrake && !reversing` 或 `brakeLockActive`（脚刹抱死，双向含倒车刹）且 v > STOP_DRIFT_SPEED(0.5) 时 `drifting = true`（由既有的 `spawnTireSmoke`/打滑声路径冒烟/出声）；直行抱死（手刹或脚刹）时用 `HANDBRAKE_SMOKE_COUNT` 保底。**履带**不走轮胎 `drifting` 状态（与原履带一致），只按滑动摩擦求解。
- **轮子视觉停转**（2026-12-29）：`handbrake || brakeLockActive` 时 `wheelAngle` 冻结——抱死的轮子是在地上**滑**不是滚（此前手刹滑移时轮子照转，一并修正）。本地驾驶端读数；远程观众没有该状态轮子照转，胎烟由服务端生成（与 `wheelSpin` 同限制）。
- **坡道静止**：重力先折入速度再由滑动摩擦抵消；轮式摩擦椭圆/手刹直滑用 μ_lon=.65 时探针 m12 手刹从静止在 5°/15°/20°/25°/28° 位移均为 0，**30° 起滑动**（30° 6s v0.85/−2.57m；32° v4.33/−13.1m；35° v9.87/−29.87m；40° v20.08/−60.75m）。从 6.28 m/s 拉手刹在 5° 坡的 **2.575 m** 是**刹停距离**，不是溜车。
- **拉手刹时不能正常控制方向（从抱死轮胎角度）**：探针 m12 8 m/s 手刹+A：方向盘照常到 −23.9°、`yaw=0、ω=0`；1s 时手刹+A v1.53、纯手刹 v1.62（椭圆各向异性使制动力略变，仍直行不偏），约1.25s 停住。从甩尾中（W+A 2 s）拉手刹再按 A 或 D 0.5 s：v4.053/4.005、yaw−67.469°/−67.365°、ω−0.2217/−0.2142（差 yaw **0.104°**、ω0.0075、v0.048，远小于滚动抓地时几十度），仍没有正常转向权。要制造/避免甩尾只能在拉手刹前用转向/动力建立滑移；拉手刹后 A/D 只是轮子视觉转角+轻微改变各向异性阻力。
- **输入来源**：读取驾驶者的原版 `jumping` 标志（默认空格；若玩家改了跳跃键，手刹跟随该键）。`LocalPlayer` 每 tick 把 `input.jumping` 写进该字段，服务端通过 `ServerboundPlayerInputPacket` → `ServerPlayer.setPlayerInput` 收到同一位；因此驾驶端预测与服务端权威读的是**同一个已同步输入**，不需要新增网络包。`LivingEntityJumpingAccessor` 只负责读 `LivingEntity` 的 protected `jumping` 字段。
- **远端旁观**：手刹状态本身不同步，也没有必要——引擎转速/油门/车速都已同步，胎烟由服务端生成；`isDrifting()` 与既有甩尾一样只服务本地驾驶者的打滑声。不要为它新增 `SynchedEntityData`（本类字段数已到上限，见类内警告）。
- **熄火时手刹是强制拉起的**（2026-11-22）：`handbrakeApplied()` = `!ignitionOn || 驾驶员按着空格`。车上没人 =
  钥匙关掉 = 手刹自己拉着，所以停着的车不会自己溜；打火过程中（钥匙已拧、还没转完）不算熄火，手刹不锁。
  实际使用的三个分支（地面 `updatePhysics`、腾空、翻车）都改成走这一个入口。

## 10. 转向轴 / 转向轮（`turning wheel locators`）

底盘 JSON 的可选字段：

```json
"turning wheel locators": [[-1.345, 0, 2.315], [1.345, 0, 2.315]]
```

- 这些是**会转向的轮子**的车体局部坐标（数量 >= 1）。§14 的地面摩擦求解器按它与每个轮位 `pz > 0 ? +φ : −φ` 给转向角：**所有**写进 `turning wheel locators` 的轮子都会转，后轮反向（m12 写 4 个 = 四轮转向；m274 只写前 2 个 = 普通前轮转向）。`m12` 的手感是四轮低速反向转向 + 全轮驱动摩擦产生的，不是旧"转向轴"模型的残留。
- **满舵角度与 4WS 后轮（2026-12-27 再修订）**：`steerMaxDeg()` 基准 `atan(wheelbase / turnRadius)`；若前后轴都检出转向轮，前轮 `tan_front = (wheelbase/turnRadius)/(1+0.30)`（m12 **24.0°**），后轮反向 `atan(0.30·tan_front)`（**7.6°**）；两者 tan 之和仍 = `wheelbase/turnRadius` → 数据 `turning radius: 8` **保持**。之前前后各 16.1° 虽同为 8 m，但后轮转向太强、反打时过转；现在后轮只占前轮 tan 的 30%。m274 只前两轮 → `atan(2.55/8)≈17.7°`。渲染用同一 `rearSteerRadFromFrontRad()` 缩放后轮骨。
- 它们的平均 x/z 仍存为 `steeringAxisLocal`，但**只有空中分支的 `updateSteering → applyYawRotation` 还用它**做转向轴补偿：旧 yaw → 新 yaw 时，实体原点需要平移
  `R(−oldYaw)·P − R(−newYaw)·P`，其中 `P` 是转向轴局部坐标。该平移在
  空中 `updateSteering` 里算好、由 `runPhysicsAndMove` 加进本 tick 的水平位移，所以仍然经过
  正常 `move()` 碰撞，不会瞬移穿墙。
- **地面**：`updateFrictionPhysics` 把 `steeringPivotDisplacement` 清零，车身作为刚体绕实体原点按 `omega` 积分 `yRot`；速度就是原点的平面速度，不再有"绕转向轴转"的额外位移。
- 不写 / 写空 / 全坏 → 回退到全部 `roll.locators`；对称四轮布局的中心就是原点，因此旧包行为不变。
- 视觉车轮的转向骨仍各自绕自己的 Y 轴转（`VehicleWheelModel`）；地面摩擦路径用本字段决定**哪些轮位转向及转向角**，只有空中转向轴补偿还把它当 yaw 轴。

## 11. 履带物理（`vehicle_track`）

> 适用底盘：`"physics": "vehicle_track"`（默认包的 m808 天蝎号）。载具仍是同一个 `vehicle_wheel` 实体。
> **2026-12-27 起履带与轮式共用 §14 的刚体 + 四接地点库仑摩擦求解器，但履带保留独立的纵/横上限（不吃轮式摩擦椭圆/总μ圆）**；本节只列履带特有部分（接地点来源、
> 差速转向、损伤分配、动画与常量）。

### 11.1 数据字段

```json
"physics": "vehicle_track",
"track locators": [[-3.86, 0, 6.5], [3.86, 0, 6.5], [-3.86, 0, -6.5], [3.86, 0, -6.5]],
"dual-flow transmission": true,
"visual wheel radius": 0.45
```

| 字段 | 说明 |
| --- | --- |
| `track locators` | 履带接地点（车体局部 `[x,y,z]`），数量 >= 1。应用后**整体替换** `wheelLocators`（`turningWheelLocators = wheelLocators`，即履带接地点不转向）；左右两侧的平均 x 差 = 履带中心距（gauge）。不写/写空 → 回退 `roll.locators`（旧包行为不变） |
| `dual-flow transmission` | `true` = 双流转向（转向泵与行走驱动共用引擎，两履带可反向，**能原地中心转向**）；`false`/不写 = 离合-制动转向（需要车速） |
| `visual wheel radius` | 负重轮动画半径（格），决定履带视觉转速 |
| `longitudinal friction` / `lateral friction` | 履带**独立的**纵/横库仑上限（轮式摩擦椭圆不适用于履带）。缺省时横向 = 1.0、纵向 = 1.6×横向；默认 `track_std.json` 写 1.0 / 0.6（**纵>横**，给差速原地转向留附着余量） |

履带配件（tag 一般写 `track`）提供 `longitudinal friction` / `lateral friction`（旧 `maximum lateral g` 已删除）、`overcoming heights`、`wheel radius`（齿比用）。它在底盘目录里的 `bone` 对象**每个槽位可以写骨骼数组**：m808 的 `"left wheel"` 绑 11 个负重轮、`"right wheel"` 绑另外 11 个，`number` 用于质量按条数计数（m808 是 4）。

### 11.2 运动模型（§14 求解器内）

- 接地点 = `trackLocators`（4 个）；每个 `nLoad = m g cosθ / 4`，`capLon = longitudinalFriction × gripMultiplier × nLoad`、`capLat = lateralFriction × gripMultiplier × nLoad`。**履带不套轮式摩擦椭圆**：横向与纵向各自按上限钳制（若套轮式圆/椭圆，双流原地转向会被压到约 −21°/2 s，见 §14.8 的对照）。转向角 φ 恒为 0。
- **转向 = 左右差速驱动力**。求解器把 `trackSteerOmega()` 的目标角速度 ω* 变成请求扭矩 `I(ω*−ω)·8`，再折成每侧接地点纵向力 ±`diffForce`（`diffForce = torqueReq / max(0.05, halfGauge·n)`）：
  - **双流**：`ω* = TRACK_STEER_OMEGA × (TRACK_STEER_IDLE + (1−TRACK_STEER_IDLE)×油门)`。满舵 1.1 rad/s（≈63°/s），怠速保留 50% 权限，因此**怠速也能原地慢慢转、给油更快**；
  - **离合-制动**：`ω* = min(|v| / turningRadius, OMEGA_CAP × steerSpeedDamp())`，停车不能转。
  - `diffForce` 与引擎驱动力相加后一起受每个接地点 `capLon` 钳制（需求饱和即滑动）；**不再有**旧 `TRACK_SCRUB` / `TRACK_BRAKE_STEER_DECEL` / `TURN_DRAG_COEFF` 的独立掉速公式，转向代价来自摩擦上限竞争。
- **引擎推力**：`forwardDriveAccel()/reverseDriveAccel()` 仍乘 `trackDriveEfficiency = 1 − TRACK_STEER_POWER_SPLIT·|ω|/TRACK_STEER_OMEGA`（转向泵分流）与 `driveThrustFactor = (left+right)/2`。驱动时求解器再按 `trackLeftFactor/trackRightFactor` 把引擎力分回左右：全健康无变化；**单侧全坏**只剩另一侧推、总推力减半并产生向坏侧的偏航（旧 `trackDriveAsymmetry` 的物理版本，不再直接加 yawRate）。
- **手刹**：`handbrake` → `trackSteerOmega()=0`、差速请求为 0；四个接地点全部 `locked`，改用反向于接地点速度的**滑动摩擦向量**（§14.6 / §9）。`drifting` 对履带保持 false（不进入轮胎甩尾状态/烟雾），但履带本身会冒烟见下一项。
- **原地转向空转/烟**：`vmag < TRACK_PIVOT_SPEED(1.0)`、`throttleLevel > 0`、按 A/D（或 viewSteer）、引擎运行 → `wheelSpin = true`（转速空转/履带烟）。**纯怠速转向**（无油门）不置 `wheelSpin`，但双流差速仍可慢慢原地转。
- **倒车**：履带 A 始终"车头向左"（车体相对），与轮式倒车镜像转向不同；差速转向目标与引擎反向推力叠加。
- **空中**（`runPhysicsAndMove` 的 else 分支，不跑 `updatePhysics`）：速度仍按 `NATURAL_DECEL×airResistance` 衰减；仍允许以 0.5×`trackSteerOmega()` 的旧权限缓慢 yaw；无前进推力（原样保留）。
- 旧的 `TRACK_LONGITUDINAL_GRIP_SCALE(1.30)`、`TRACK_ASYM_OMEGA`、`updateTrackPhysics/updateTrackScrub/trackDriveAsymmetry` 已删除。

### 11.3 差速与动画

- `VehicleWheelModel` 对履带绑定按左右**分别**取角度（一个 `wheelAngle` 表示不了差速）：
  每侧角度增量 = `(v ∓ ω × gauge/2) × DT / visualWheelRadius`。
- 模型左/右骨骼组在世界里是**镜像**的（渲染时整体绕 Y 转 180°），所以左转（A，ω<0）时模型“左”组是**外侧**、转得更快：
  代码里 `left = v − ω × gauge/2`。若以后改了渲染朝向，这个符号要跟着改。
- 远端客户端不跑物理：用同步的 `LAT_G` 反推 `ω = LAT_G × g / |v|` 来驱动差速。**停车原地转向时远端看不到履带转**（车身仍按服务端位置/yaw 同步；本地驾驶者能看到）。
- 履带板（tread）本身不做滚动：GeckoLib 没有 UV 偏移动画，目前只有负重轮在转。

### 11.4 可调常量（`VehicleWheelEntity` 类顶）

| 常量 | 默认 | 含义 |
| --- | --- | --- |
| `TRACK_STEER_OMEGA` | 1.1 rad/s | 双流满舵目标角速度（差速扭矩的 ω* 上限） |
| `TRACK_STEER_IDLE` | 0.5 | 怠速时保留的转向权限比例 |
| `TRACK_PIVOT_SPEED` | 1.0 m/s | 低于此速视为原地转向（给油触发空转/冒烟） |
| `TRACK_STEER_POWER_SPLIT` | 0.35 | 满舵转向泵分走的引擎推力比例（`trackDriveEfficiency`） |
| `TRACK_DEFAULT_GAUGE` | 2.7 格 | 没有 `track locators` 时的履带中心距 |
| （已删）`TRACK_SCRUB` / `TRACK_BRAKE_STEER_DECEL` / `TRACK_ASYM_OMEGA` / `TRACK_LONGITUDINAL_GRIP_SCALE` | — | 由 §14 摩擦上限、差速扭矩与左右驱动分配取代 |

### 11.5 调试与已知限制

- 调试：`/haloomi track [引擎] [变速箱] [涡轮]` 生成一台 m808（默认重型柴油 V12 `heavy_dieselengine_v12` + `track_std` + 重载 `trans_heavy`）。
- 原地转向的角速度不再直接写入 yawRate：由差速扭矩请求与每个接地点的纵向摩擦上限共同决定。离线探针（60000 kg，1.0/0.6，假设驱动加速度 1.0 m/s²）A-only 2 s → yaw −71.1°、ω −0.746 rad/s；W+A 2 s → v 1.19 m/s、yaw −71.3°。
- 四个接地点**均分**法向载荷，无左右/前后载荷转移；`trackDriveEfficiency` 的转向泵分流仍按旧式与 |ω| 线性缩放；差速扭矩请求饱和时会同时占用两侧纵向摩擦，带油门转向的加速因此较慢——所有这些待游戏内试驾确认。
- 单侧履带损坏偏航方向正确（探针左履带全坏、右完好 → yaw 负/向左）；幅度偏小（2 s ≈ −1.3°），因为差速回中扭矩部分抵消了不对称驱动力，若试驾觉得不够可调 `trackSteerOmega`/左右分配或给非对称驱动力加偏置。
- 只支持两条履带，铰接/多履带未建模；原地转向不产生平移。

## 12. 定速辅助（按住 Shift 踩住油门）

**一句话**：按住潜行键（默认 **Shift**）且**两只踏板都不碰**时，辅助把油门**踩到"刚好维持当前车速"的那个位置，然后就不动了**。

它是**油门保持**，不是速度保持（2026-11-24 改过一次，见 §12.2）：上坡掉速、下坡加速、甩尾刮速、换挡高挡推力变小……**一律如实发生，不会自动补回去**。这就是"踩住这个速度"和"定速巡航"的区别——前者是替你把脚放在某个位置，后者是替你把速度钉住。

### 12.1 什么时候接管

| 状态 | 辅助 | 说明 |
| --- | --- | --- |
| Shift 按住，W / S 都不按 | **接管油门** | 接管那一 tick 解出"维持当前车速的踏板"，然后**冻结** |
| Shift + W（或 Shift + S） | 不接管 | 手动优先；辅助永远不跟司机的脚抢 |
| 松开 W/S（Shift 仍按住） | 重新接管 | 按那一刻的车速重新解一次踏板 |
| 松开 Shift | 关闭 | 油门交还脚下（等于松油门滑行） |
| 空格手刹 / 熄火 / 无人 | 关闭 | 手刹 = 离合分离；熄火时手刹本来就被强制拉起（§9） |
| 倒挡 | 同样生效 | 接管的是"倒挡的油门"（S），按当时的倒挡速度求解 |

### 12.2 踩多少：解一次，然后冻结

```
pedal* = (drag + grade) / (thrust + drag)
```

- `drag` = §14 施加的 `NATURAL_DECEL`（质量、制动效率缩放；`(1 − pedal)` 线性退让），`grade` = **纯坡度项** `slopeAccel() = g·tanθ`（不再用含旧 `Crr/cosθ` 的 `gradeResistance()`），
  `thrust` = **一单位踏板能给出的推力**（`fullPedalThrust`，含 `trackDriveEfficiency`/`driveThrustFactor`，**不含换挡断油**）。
  在附着未饱和时这三项与求解器一致，所以"解出来的踏板"能维持当前速度；若引擎需求超过接地点摩擦上限（轮式摩擦椭圆归一化半径>1，履带 `capLon`；打滑区），
  纵向力被摩擦上限钳制，固定踏板可能保不住速度——这是摩擦模型的正常结果。
- 静止（`speed < 0.05 m/s`）时 `holdPedal()` 直接返回 0：§14 中没有任何滑移速度就没有拖阻可平衡，
  给正踏板会从静止加速；返回 0 让 Shift 辅助在原地保持不动，不会自己起步。
- **只在接管那一 tick 解一次**，之后 `cruisePedal` 再不更新。所以坡一变、速度就变，踏板不动。
- **接管时直接吸附到这个位置**（不做缓动）。没有反馈之后，缓动期间那零点几秒的欠油门会**永久**
  损失速度（实测：缓动版在平地接管 45 km/h，最后稳定在 43.9 km/h 回不来）。
- 之后松开 Shift / 松开刹车踏板再接管，都会用新速度重新解一次。

**为什么不需要 `NATURAL_DECEL` 之外的增益**：这里没有控制回路——踏板是常量，速度由 `推力 - 拖阻 - 坡度`
自然演化。上一版那套"前馈 + P + 死区"的代码（`CRUISE_SPEED_GAIN` 等）已经删掉：反馈恰恰是这次要取消的东西。

### 12.3 为此改动的物理：踏板成了真正的 0..1 量

§14 摩擦求解器里与踏板相关的两处（旧 `applyTractionLimit` / `updateLongitudinal` 已删除）：

| 位置（`updateFrictionPhysics`） | 表达式 | 说明 |
| --- | --- | --- |
| 引擎纵向力（每个接地点） | 轮式：`m · driveAccelSigned · w_i / Σw`（`drive torque bias` 权重；见 §14.4）；履带：`m · driveAccelSigned · pedal / n` 再按左右驱动系数与差速分配 | 轮式：与横向需求一起按摩擦椭圆（纵向半轴 `capLon=μ_lon·grip·N`、横向 `capLat=μ_lat·grip·N`）同比例钳制，i.e. 归一化半径>1 才缩；履带：各自受 `capLon = longitudinalFriction·…` 钳制。`pedal = throttleLevel` 是真正的 0..1 量 |
| 滑行拖阻（每个未锁死、非制动接地点） | `m · NATURAL_DECEL · brakingEfficiency · (1 − pedal) / n`，方向与滚动速度相反，并受 `(m/n)|vLon|/Δt` 限制 | 踩满 = 0；全松 = 与滑行分支相同的 `NATURAL_DECEL` 质量缩放值；中间按比例"发动机制动"。轮式进入同一摩擦椭圆缩放（纵向半轴 μ_lon）；履带受 `capLon` |

键盘玩家（踏板只能 0/1）时：满油门没有拖阻、松油门给完整滑行减速；中间踏板的线性混合只对 Shift 辅助生效。

### 12.4 HUD：速度数字两侧的 `-`

- 按住 Shift 时速度读数变成 **`-45-`**（数字前后各一个短横）。**它标的是按键，不是辅助状态**：
  只要按住就显示，`Shift + W` / `Shift + S`（辅助没接管）也照显；一松开立刻恢复成 `45`。
- 读数本来就是居中绘制的，所以两侧的短横只是让字符串对称变宽；可用的横向空间只有 **26 px**
  （读数的中心在 64 px 表盘的 x=50），三位数 + 两侧短横正好 26 px，所以**数字大小不变**，
  只有更离谱的值才会等比缩小（`SPEED_TEXT_MAX_W`）。
- 挡位字符**不再**带 `+`/`-`（那是上一版的写法，已移除）。

### 12.5 实测（§14 摩擦模型：`tools/FrictionProbe.py`）

探针假设 m12 2780 kg、恒定驱动加速度 4.0 m/s²、越野胎 `μ_lon=0.65 / μ_lat=0.80`、`NATURAL_DECEL` 质量缩放后 2.80 m/s²：

- 平地 W 4 s → 16.00 m/s；按公式解出 **pedal 0.412** 并保持 **8 s** → 仍 **16.000 m/s**（漂移 0.000）。
- W 2 s → 8.00 m/s，松油门 1 s → 5.20 m/s（−2.80 m/s²）。

**历史数据**：2026-11-24 的 `CruiseProbe` 表（旧速度状态机，m12 + V8 + 8 速 + 越野胎，0.376 → 45 km/h 等）是在 §14 摩擦模型之前测的；新模型下拖阻/抓地/转向全部变过，不能把这些数字当现行手感，需用真实 Powertrain 数据重测。本探针只验证公式/求解器一致性（不含真实引擎曲线/换挡）。

### 12.6 可调常量

**没有了**。上一版的 `CRUISE_SPEED_GAIN` / `CRUISE_SLEW_UP` / `CRUISE_SLEW_DOWN` / `CRUISE_HUD_BAND`
全部删除——现在只有 §12.2 那一条公式，唯一的"手感"就是它本身。想让辅助更"顶"或更"轻"，
改的是 `NATURAL_DECEL`（拖阻，物理量）或轮胎/引擎数据，而不是辅助的调参。

### 12.7 按键是怎么同步的（这一条踩过坑）

**第一版直接用 `driver.isShiftKeyDown()`，结果整条特性一次都没生效**——因为**原版在骑乘时会自己吃掉潜行位**：

- `Player.wantsToStopRiding()` 就是 `isShiftKeyDown()`，于是一按住 Shift 就"想下车"；
- 客户端 `LocalPlayer.rideTick()` 里 `if (wantsToStopRiding() && isPassenger()) input.shiftKeyDown = false;`
  —— 而 `LocalPlayer.isShiftKeyDown()` 返回的**正是这个被清掉的字段**；
- 服务端 `Player.rideTick()` 在尝试下车后同样 `setShiftKeyDown(false)`，而 `ServerboundPlayerInputPacket`
  里带的也是被清掉的值。

所以按住 Shift 一两 tick 之后，两端读到的都是"没按"。现在的做法：

| 端 | 来源 |
| --- | --- |
| 客户端（预测） | `Options.keyShift.isDown()`——**物理按键**，原版那套清理碰不到它；在 `ClientTickEvent.Pre` 里（**早于实体 tick**，NeoForge 的 `ClientHooks` 明确在 `Minecraft.tick()` 头部触发）写进 `VehicleWheelEntity.cruiseKey` |
| 服务端（权威） | 新动作 `VehicleActionPayload.CRUISE`（`key` = `"1"`/`"0"`），只在**状态变化**或**换了一辆车**时发一次；处理器只接受"发件人就是当前驾驶员"的那一条 |

`cruiseKey` 是普通字段（**不是** `SynchedEntityData`，本类不能再加同步字段），两端各写自己的那份；
没有驾驶员时 `updateCruiseAssist` 会把它清掉，所以不会有一个"上一任司机留下的按住状态"传给下一任。

### 12.8 一处顺带的 mixin：按住 Shift 不会让骑手蹲下

Shift 是**潜行键**，原版 `Player.updatePlayerPose` 会把按住的 sneak 变成 `Pose.CROUCHING`（眼高 1.62 → 1.27）。辅助要求长时间按住它，所以 `PlayerRiderPoseMixin` 在 `updatePlayerPose` 的 TAIL 上把**我们载具**上的蹲姿改回站立——否则没有 `advanced first-person offset` 的座位（第一人称退回用 `rider.getEyePosition()`）相机会下坠 0.35 格，第三人称里车手模型也会明显弓身。

**潜行标志本身一个字没动**：它照样阻止原版 Shift 下车（`removePassenger`）。船/矿车等其他载具保持原版行为。


## 13. 视角转向（光环电子设备 steer with view）

**数据字段**：电子设备配件 JSON 里可写 `"steer with view": true`（目前只有 `halo_electronic_devices` 写了）。
`PackManager` 解析为 `PartAppearance.steerWithView`，聚合到 `ResolvedVehicle.steerWithView`（任一已装配件为 true 即启用），
实体 `applyResolvedAttributes` 写入 `VehicleWheelEntity.steerWithView`。没装或写 false 时行为与原 A/D 转向**完全一致**。

**启用后（光环式）**：

- **转向目标 = 驾驶员视角朝向**：驾驶时玩家实体的 `yRot`（鼠标准星方向；原版骑乘时每 tick 由
  `ServerboundMovePlayerPacket.Rot` 同步到服务端，客户端预测与服务端都直接读得到，无新增网络包）。
  每 tick `err = wrapDegrees(viewYaw - hullYaw)`，`|err| < 0.75°` 视为已对齐（死区）。
- **轮式（§14 摩擦模型）**：**不再直接写 yawRate**。每 tick 给转向轮的目标转角
  `lock = clamp(errDeg / 45°, −1, 1)`，`targetSteer = lock × maxSteerDeg`
  （`maxSteerDeg = steerMaxDeg() × steerMultiplier × steerSpeedDamp()`；`steerMaxDeg()` 单轴为 `atan(wheelbase / turnRadius)`，4WS 时前轮 tan÷1.3、后轮 atan(0.3×前轮)，见 §10），
  `steerAngle` 以 `STEER_SMOOTH_RATE = 8/s` 平滑靠近。方向由轮胎摩擦产生：**静止时轮子会打角度，
  但没有接地点速度 → 没有横向力 → 不会原地打转**；高速锁舵仍缩小 `maxSteerDeg`。
  倒车时 `lock` 取反（车头仍朝视角、车往反方向退）。
- **履带**：同样不直接写 yawRate。求解器用 `errDeg` 与当前 ω 算目标角速度
  `omegaTarget = clamp(2.5·errRad − 0.40·ω, ±auth)`，其中 `auth = trackSteerOmega()`
  （双流怠速 0.5 权限 → 可原地追视角；离合-制动需车速）；再由 §14 的左右差速扭矩请求实现，
  受履带每个接地点的独立 `capLon` 钳制。
- **A/D 失效**：启用后 `a = d = false`，键盘横轴输入被完全忽略；骑手转向动画改由 `riderSteerDirection` 读视角误差/横摆率。
- **W/S 不变**：W 油门、S 刹车→停稳后挂倒挡（纵向动力/制动逻辑不变）；倒车时车头仍朝视角转
  （`velocityYaw` 由物理重建为与车头反向，即车往车头反方向退）。
- **腾空时同样可用**（原版空中分支仍用旧的 P-D：`desiredYawRate = clamp(2.5·errRad − 0.40·yawRate, ±|omega|)`，
  再用 `STEER_RAMP_RATE` 斜坡；空中没有摩擦）。
- **电子稳定**（§8）：只对轮式、甩尾且目标轮转角与 yawRate 同号时把 `targetSteer` 乘 `stabilitySensitivity(slide)`；
  履带没有目标轮转角，暂不套用。
- **客户端禁用速度跟随**：`HaloOmniMotiveClient.onClientTick` 里 `following = !stabilized && !vehicle.isSteerWithView() && speed > 15km/h`——
  装了该设备后准星完全是玩家鼠标的位置，不再被拉回速度方向，也不再有 1 秒自动回中。

**未改的东西**：键盘转向模式（`!steerWithView`）与视角模式共用 §14 摩擦求解器；没有新增 `SynchedEntityData` 字段；存档/网络格式不变。

## 14. 摩擦运动模型（2026-12-27，第四次修订：轮式摩擦椭圆——横向略大于纵向）

> **接地路径已整体替换为“刚体 + 逐接地点摩擦”求解器**（`VehicleWheelEntity.updateFrictionPhysics`）。
> 轮式与履带共用刚体、接地点、坡度、积分框架；**轮式轮胎使用摩擦椭圆**：横向半轴 `capLat = lateralFriction×grip×N`、
> 纵向半轴 `capLon = longitudinalFriction×grip×N`，数据横向略大于纵向；**履带保留独立的纵/横上限**（纵>横，否则双流原地转向会被压到 −21°/2 s），不套椭圆。
> 旧的速度/横摆率状态机已删除。2026-12-27 第二次修订：摩擦圆 + 4WS 半径 + 低速粘住 + 发动机轮速口径。
> 第三次修订（前一轮）：轮式横向需求欠松弛 `LAT_SOLVE_RELAX=0.5`（去普通4°~12°转弯的20 Hz过冲）；4WS后轮30%（m12前24.0°/后7.6°保持8m）；
> 底盘 `drive torque bias`（缺省0.5，m12=0.7→前30/后70）。
> **本次（第四次）**：轮式由总 μ 圆改为**摩擦椭圆**，横向用 `lateral friction`、纵向用 `longitudinal friction`（数据横比纵大 23~25%）；
> 轮式手刹抱死也沿滑移方向取同一椭圆（直滑用 μ_lon、侧滑用 μ_lat）；履带独立上限不变；设计台爬坡/换挡负荷的抓地腿改用纵向 μ。

### 14.1 数据字段与默认值

| 字段 | 位置 | 含义 |
| --- | --- | --- |
| `longitudinal friction` | 轮胎/履带配件顶层，可选 | **轮式椭圆纵向半轴** `capLon = μ_lon × gripMultiplier × N`（直行加速/刹车/手刹直滑的上限）；**履带**：独立纵向上限同名。默认未写 = 0.8×lateral（轮胎）/1.6×lateral（履带） |
| `lateral friction` | 同上 | **轮式椭圆横向半轴** `capLat = μ_lat × gripMultiplier × N`（通常比纵向大 23~25%）；**履带**：独立横向上限 `capLat = μ_lat × gripMultiplier × N` |
| `drive torque bias` | **底盘 JSON** 顶层，可选（不是配件） | 轮式 AWD 驱动扭矩的纵向重心：0=最前驱动轮、1=最后驱动轮、0.5=均衡；缺省0.5，clamp 0..1。m12 写 0.7。按 §14.4 的纵向权重分配；履带不使用 |

`PartAppearance` 读取两个新字段 → `ResolvedVehicle` 聚合（每个已装配配件的非 0 值覆盖上一层）→
实体 `applyResolvedAttributes` 写入 `longitudinalFriction` / `lateralFriction`（下限 0.01）。解析默认：

- `lateral friction` 未写（<=0）→ 默认 **1.0**（不再有 `maximum lateral g` 回退）；
- `longitudinal friction` 未写 → 轮胎 `0.8 × lateral`（即默认横向约大 25%）；履带 `1.6 × lateral`
  （履带独立纵>横，给差速原地转向留纵向附着）；
- **字段移除（2026-12-28）**：`maximum lateral g` 不再解析/保存；旧包若仍写它会被忽略。未写 lateral 的旧包改为默认 1.0（原来是读 maximum lateral g）。刹车需求参考 `gripLimit()` = `max(lateralFriction, longitudinalFriction) × gripMultiplier`（出货数据下等于旧 maximum lateral g：轮式=lat；track_std lat.6/lon1.0→1.0）。
- `drive torque bias` 未写 → 0.5（原全轮均分）；`BaseVehicleData.DEFAULT_DRIVE_TORQUE_BIAS=0.5`，PackManager clamp 到 0..1；`m12.json` 显式 0.7（后轴 70%）。
- 默认包显式值：

| 配件 | μ_lon（轮式纵向半轴 / 履带纵向） | μ_lat（轮式横向半轴 / 履带横向） |
| --- | ---: | ---: |
| `wheel_drift` | 0.32 | 0.40 |
| `wheel_offroad` | 0.65 | 0.80 |
| `wheel_street` | 0.80 | 1.00 |
| `wheel_sport` | 1.20 | 1.50 |
| `wheel_race` | 1.60 | 2.00 |
| `track_std` | 1.00 | 0.60 |

**轮式静止时各用自己半轴**：没有任何需求时，纵向最大静摩擦 = `capLon = μ_lon N`，横向 = `capLat = μ_lat N`（后者略大）；
一旦有纵向驱动/刹车需求就按椭圆 `(fLon/capLon)²+(fLat/capLat)²≤1` 共享预算，纵向用得多横向就少。**不再是各向同性总 μ 圆**。

### 14.2 刚体、接地点与法向载荷

- 状态：`speed`（m/s，非负）、`velocityYaw`（度）、`yawRate = ω`（rad/s）、`yRot`（度）。每 tick 先由
  `vx = −speed·sin(velocityYaw)`、`vz = speed·cos(velocityYaw)` 还原世界平面速度；车头 `f = (−sinψ, cosψ)`，
  横向局部 +x 轴 `L = (cosψ, sinψ)`。
- 接地点 `wheelLocators`：轮式 = `wheel locators`（实际为 `turning wheel locators` 匹配的轮位）；
  履带 = `track locators` 整体替换（`turningWheelLocators = wheelLocators`，全部不转向）。接点数 `n = locs.size()`。
- 每个点局部坐标 `(px, pz)`，接触点速度 `v_p = v + ω(px·f − pz·L)`（平面刚体 `v + ω×r`）；
  在轮胎纵/横轴上的分量为 `vLon`、`vLat`。
- **法向载荷均分**：`N_i = m·g·cosθ / n`（θ 为 `terrainPitch` 限幅到 ±`GradePhysics.MAX_GRADE_DEG`）。
  无加减速/左右载荷转移（已知简化）。`gripMultiplier` 是受损后的抓地系数（`updateDriveIntegrity` 每 tick 双端刷新）。
- **转动惯量**：`I = m·((maxX−minX)² + (maxZ−minZ)²) / 12`（由接地点包围盒估算；m12 4.63×2.69 → ≈6.6e3 kg·m²，
  m808 8×6 → 5e5 kg·m²）；若 <=0.01 回退 `I = m`。**旧漂移惯性/转向状态机常量已删，当前只有这一条车身惯性**。
  它是均质矩形板的惯性（k²=(W²+L²)/12），不是旧的 `DRIFT_*` 代码；若仍觉得太灵敏，调的是力/角度/重心，不是这里残留的旧惯性。

### 14.3 转向目标与接地点朝向

- **轮式满舵**：`maxSteerDeg = steerMaxDeg() × steerMultiplier × steerSpeedDamp()`。
  `steerMaxDeg()` 是**前轮**满舵：基准 `atan(wheelbase / turnRadius)`；若 `turning wheel locators` 同时有
  `pz>0.05` 与 `pz<−0.05`（4WS，m12 四个轮位），则 `tan_front = (wheelbase / turnRadius) / (1 + 0.30)`，
  后轮反向 `tan_rear = 0.30 × tan_front`；两者 tan 之和不变，所以数据 `turning radius: 8` **仍成立**
  （m12：前 **24.0°**、后 **7.6°**，不再是两轴各 16.1°）。m274 只有前两轮 → `atan(2.55/8)≈17.7°`。
- 键盘目标 `targetSteer = −input × maxSteerDeg`（A 输入 +1 → 负角度 = 左）；视角转向目标见 §13；
  履带 `targetSteer = 0`。
- 电子稳定（§8）：上一 tick `drifting` 且 `targetSteer × ω > 0`（正打）时把 `targetSteer` 乘 `stabilitySensitivity(slideDeg)`。
- `steerAngle += (targetSteer − steerAngle) × clamp(STEER_SMOOTH_RATE·DT, 0, 1)`（8/s）；
  `steerPhi = −radians(steerAngle)`。**转向轮（`turningWheelLocators` 内、容差 0.05）**：前轴 `pz>0 → φ=+steerPhi`；
  后轴在 4WS 时 `φ = atan(tan(radians(steerAngle)) × 0.30)`（带符号，满舵 **−7.6°**；由 `rearSteerRadFromFrontRad`
  同一 helper 供物理与渲染），只有后轮转向、没有前轮时才回退 `−steerPhi`；非转向轮 `φ=0`；履带恒 0。

### 14.4 每个接地点的力（轮式摩擦椭圆 / 履带独立上限）

接触点纵向/横向速度 `vLon`、`vLat` 同上；`share = m/n`。

**轮式（`!trackPhysics`）：摩擦椭圆**
1. **横向需求** `fLatDemand = −vLat × share / Δt × LAT_SOLVE_RELAX`，`LAT_SOLVE_RELAX = 0.5`（欠松弛）。
   α=1.0 是“本 tick 独立清零该点横向速度”，忽略四轮与横摆惯性的耦合：普通 4°~8° 转弯也会后轴交替打满、
   `ω` 每 tick ±0.14~0.28 rad/s 换向（20 Hz 极限环，drifting 常亮）。α=0.5 后 8 m/s 前轮 4°/8°/12° 定速转弯
   `ω` 稳定、无饱和、R=51.2/25.6/17.1 m（与几何半径一致），16°/24° 才真正达到附着极限。
2. **纵向需求** `fLonDemand`：
   - 驱动（轮式 AWD，**drive torque bias**）：设 `frontZ = max(pz)`、`rearZ = min(pz)`，每个驱动轮
     `t_i = (frontZ − pz_i)/(frontZ − rearZ)`（最前=0，最后=1），`w_i = max(0, 1−|t_i − bias|)`，
     `W = Σ w_i`。`fd = m · driveAccelSigned · w_i / W`（不再固定 /n）。
     bias=0.5 时两轴均分（与原相同）；**m12 bias=0.7 → 前轴总30%、后轴总70%**（每轮 flon 比 3:7）；
     bias=0→只有最前轴，1→只有最后轴。来源 `forwardDriveAccel()/reverseDriveAccel()`，已含换挡断油、引擎效率、`driveThrustFactor`。
     履带不用该字段（差速与损伤左右分配见 §11）。AWD 偏后减少前轮驱动摩擦预算，缓和动力推头。
   - 否则刹车：`brakeForce = m·brakeDecel/n`，`mag = min(brakeForce, share·|vLon|/Δt)`，方向与 `vLon` 相反（不越过零速）；
   - **非制动**再叠加滑行拖阻：`m·NATURAL_DECEL·brakingEfficiency·(1−pedal)/n` 方向与 `vLon` 相反，并受 `share·|vLon|/Δt` 限制。踩满=0，全松=完整 `NATURAL_DECEL`。
3. **椭圆上限**：`capLat = lateralFriction × gripMultiplier × N`，`capLon = longitudinalFriction × gripMultiplier × N`；
   `eNorm = hypot(fLonDemand / capLon, fLatDemand / capLat)`。

   - `eNorm > 1` → **两分量同乘 `1/eNorm`**（沿归一化半径缩到椭圆上）。此时若 `|vLat|>0.35` → `anyLatSlip=true`；
     若 `driving && fd≠0` → `anyLongSlip=true`。
   - 否则两分量照用。
   - 驱动/刹车（纵向分量）占用纵向半轴，归一化后越大，横向剩余的 `capLat×sqrt(1−(fLon/capLon)²)` 越小。静止无需求时纵向可用 `capLon=μ_lon N`、横向可用 `capLat=μ_lat N`（**横向略大**，这是本轮改动的核心）。
   - 现有数据：越野 .80/.65（横/纵=1.23×）、street 1.0/.8（1.25×）、sport 1.5/1.2（1.25×）、race2.0/1.6（1.25×）、drift .40/.32（1.25×）。

**履带（`trackPhysics`）：独立纵/横上限（轮式椭圆不适用于履带）**
1. 横向 `fLat = −sign(vLat)·min(capLat, share·|vLat|/Δt)`，`capLat = lateralFriction·gripMultiplier·N`；超限且 `|vLat|>0.35` → `anyLatSlip`。
2. 纵向 `fd = 引擎力 + ±diffForce`（见 §11.2）；`|fd|>capLon` → 只给 `sign(fd)·capLon` 并 `anyLongSlip=true`；否则给 `fd`。
3. 制动 `min(brakeForce, capLon, share·|vLon|/Δt)`；非制动叠加同一拖阻（最后钳到 `capLon`）。
4. `capLon = longitudinalFriction·gripMultiplier·N`。**若把履带也套用轮式总μ圆/椭圆，双流原地转 2 s 从 −71° 掉到约 −21°**，所以保留这条例外。

**锁死接地点（手刹 / 无 ABS 脚刹，两者共用）**
- **`locked = handbrake || brakeLockActive`：所有接地点都锁死**（轮式四个轮胎 + 履带四个接地点；不再区分前后轴。`brakeLockActive` = 无电子设备的轮式**脚刹**力矩超上限 `mass·brakeDecel/n > capLon`，2026-12-29，见 §7/§8）。不再分纵/横两个独立力，而是**一个滑动向量**：
  `slip = hypot(vLon, vLat)`，`F = −(vLon,vLat)/slip · min(lockCap, (m/n)·slip/Δt)`（slip=0 → 0）。
  - **轮式 `lockCap = slip / hypot(vLon/capLon, vLat/capLat)`**：同一摩擦椭圆沿滑移方向取边界（纯直滑→capLon=.65N；纯侧滑→capLat=.8N；斜滑在椭圆上），直滑制动力比旧总μ=.8圆低（约0.65g）。
  - **履带 `lockCap = capLon`**（独立纵向，不变）。
  锁死时 `fLon/fLat` 只是同一向量在轮坐标的分量，转回世界仍是 `−v_contact/|v_contact|·|F|`：力方向永远反向于接地点速度，锁死轮胎不能靠滚动横向力执行转向，所以拉手刹时 A/D 不再有正常转向权（从甩尾中 A/D 0.5s 仅差 yaw 0.104°、ω0.0075；各向异性椭圆只让力的大小略随轮向改变，不改变反向于速度的方向）。四条锁死路径共同作用在刚体平移+横摆力矩上。

**状态与轮速（发动机 RPM 口径）**
- `wheelSpin = anyDrive && anyLongSlip`（轮式即“有驱动且摩擦椭圆饱和”→ 驱动摩擦被削减）；履带另有原地给油 `TRACK_PIVOT_SPEED` 规则。
- 没有每轮角速度/角惯量状态；**“车轮转速”按发动机转速折算**，沿用现有 `getWheelSpinRate()`：
  `v_wheelSurface = displayRpm / (gearboxTotalRatio × 60) × 2π·visualWheelRadius`（m/s，所有轮共用）。
  正常滚动时 `displayRpm` 跟车速/档位；**打滑时** `wheelSpin=true` → `updateEngineSpeed` 走 `airborneRpm(pedal, displayRpm, DT)` 自由升到红线附近（所以仪表 RPM 会虚高）→ `getWheelSpinRate()` 变大 → `updateVisualState` 用 `wheelAngle += getWheelSpinRate() × SLIP_WHEEL_VISUAL_SCALE × DT / visualWheelRadius` 让轮胎空转。`wheelSpin` 由上面的摩擦椭圆/上限饱和触发，不是独立计时器。**起步打滑视觉（2026-12-29 六十二）**：街胎数学上永不饱和（m12 起步需求 ≈0.53g < 1g 上限），全套空转动画日常看不到——现补纯视觉层：摩擦解记录最载驱动轮 `launchSlipDemand=|fLonDemand|/capLon`，低速（<6 m/s）高油门（>0.5）起步时轮角在滚动率上叠加 `min(需求比例,1)×(1−车速/6)×油门因子 × getWheelSpinRate()`——轮子快转虚影、随车速淡出，抓地/烟/伤害物理不动；**手刹+油门**时 `updateEngineSpeed` 由死怠速改为 airborneRpm 轰转（轮子仍抱死不转）。

### 14.5 重力、半隐式顺序、静摩擦与低速粘住

```
gAccel = −g·tan(θ)                        // θ>0 = 车头上坡；沿坡的前向加速度（含符号）
vx += gAccel·fx·Δt ;  vz += gAccel·fz·Δt  // 先加进速度，再解接触点摩擦
…… 上面的逐点摩擦与力矩（用含重力增量的 v 计算）……
vx += (ΣFx/m)·Δt ;  vz += (ΣFz/m)·Δt ;  ω += (Στ/I)·Δt      τ_i = px·fF_i − pz·fL_i
（轮式低速粘住判定：见下；成立则 vx=vz=ω=0，且本 tick 不再加 yaw）
yRot += degrees(ω·Δt)
```
- **为什么先加重力**：若在摩擦之后才加重力，静止坡上车每 tick 被清零又被重力加 `g·tanθ·Δt`，会以 g·tanθ·Δt 蠕动（修复前 5° ≈0.043 m/s、15° ≈0.131 m/s）。折进速度后，锁死各轮静摩擦在同一 tick 内抵消：**全轮抱死（摩擦椭圆纵向 μ=.65，直滑）时 5°/15°/20°/25°/28° 手刹静止位移 0，30° 起滑动**（30° 6 s v0.85/−2.57 m；32° v4.33/−13.1；35° v9.87/−29.87；40° v20.08/−60.75）。**无输入滑行**（无手刹）：`NATURAL_DECEL`（m12 2.8 m/s²）能抵住到约 16°；5°/15° 从静止 v=0，**20° 起下滑**（20° 6 s −13.94 m/4.61 m/s；25° −32.16 m/10.63 m/s）。
- **LOW-SPEED STATIC STICK（仅轮式）**：显式逐点库仑投影在极低速会过冲。2026-12-27 实测（未加此门槛时）W+A 后松油门在 0.169 m/s 处出现 **20 Hz 极限环**：`ω` 每 tick 在 ±0.2295 rad/s 间换向、yaw 每 tick 跳约 0.66°；手刹+A 停在 v≈0.061 m/s、ω ±0.181 rad/s 的同类极限环。修复：在积分出 `vx,vz,omega` 后，若
  `!trackPhysics && !driving && brakeDecel<=0 && |gAccel| <= dragAccel + 1e−9 && vmag < STICK_SPEED(0.35 m/s) && |ω| < STICK_OMEGA(0.45 rad/s)`，
  则本 tick 直接 `vx=vz=omega=0`（不在该 tick 转 yaw），`anyLatSlip=false`。无驱动、非脚刹、坡度不超过滑行拖阻、速度与角速度都低 → 停住；踩油门/脚刹不会粘住；陡坡（g tanθ > dragAccel）不粘住仍下滑；手刹/转向状态允许粘住。**履带不套用该门槛**（否则会阻止双流原地转），轮式原地只按 A 无速度时本来就不转。
- 半隐式 + 粘住是有限步长下的工程处理（不是完整隐式库仑/接触求解器）；参数 `STICK_SPEED/STICK_OMEGA` 可调，若游戏里还有低速抖动/停得太突然，先调这两个。

### 14.6 积分、状态输出与倒挡

- 速度上限：`cap = reversing ? min(maxSpeed, reverseMaxSpeed()) : maxSpeed`，超限按比例缩放 `(vx,vz)`。
- 轮式粘住判定在 yaw 积分之前执行（见 §14.5）；`vmag=hypot(vx,vz)`；`speed = vmag`，`velocityYaw = degrees(atan2(−vx, vz))`；`vmag < 1e−3` → speed 0、`velocityYaw = yRot`。
- `steeringPivotDisplacement = Vec3.ZERO`（地面刚体绕实体原点转；`steeringAxisLocal` 只给空中旧路径用）。
- 倒挡状态机沿用旧规则：倒挡时 `vForward >= −1e−4` → 退倒挡；前进时 `!handbrake && s && !w && vmag < REVERSE_ENTER_SPEED(0.5) && vForward <= 0.3` → 进倒挡。
- 输出：`wheelSpin` 见 §14.4；`drifting = !trackPhysics && (anyLatSlip || (handbrake && !reversing && vmag > STOP_DRIFT_SPEED))`；
  `updateWallClamp()`；`updateEngineSpeed(true, throttleLevel, handbrake)`；`updateGForces(prevSpeed)`。
- 空中/翻车分支不动：`rollMode != NORMAL` 走残骸；不接地走 `else`（`NATURAL_DECEL×airResistance`、空中 `updateSteering`、无牵引）。

### 14.7 与既有系统的挂接

- **履带**：§11（ω*、diffForce、双流/离合、动画、独立纵/横上限例外）。
- **损伤**：`tick()` 在客户端/服务端分支前调用 `updateDriveIntegrity()`（**此前自 `baa0cab` 起只有定义、从未被调用**，导致 `gripMultiplier/steerMultiplier/trackLeftFactor/RightFactor` 永远是 1.0，损伤对物理完全失效）。现在 `gripMultiplier` 进入轮式椭圆 `capLat/capLon`、履带独立上限与 `brakeAccel()` 等，`steerMultiplier` 进 `maxSteerDeg`，`track*Factor` 进推力分配。
- **电子稳定**：§8；**视角转向**：§13；**油门保持**：§12（`holdPedal` 用纯 `slopeAccel()`，静止返回 0；直线/附着内仍一致）。
- **设计台爬坡极限**（`VehicleSummary`）：`GradePhysics.maxClimbGradeDeg` 的抓地腿对轮式与履带都用 `resolved.longitudinalFriction()`（直线爬坡由纵向半轴/纵向 cap 限制）；换挡负荷 `gradeResistance()` 也用 `longitudinalFriction×gripMultiplier`。近似读数。
- **删除**：旧接地状态机方法/常量（`updateLongitudinal/updateLateral/updateSlipAndDrift/updateTrackPhysics/applyTractionLimit/...` 与 `DRIFT_*/SLIP_*` 等）；`updateSteering` 只保留空中使用。
- **4WS / 驱动偏置**：`steerMaxDeg()` 前轮 tan÷1.3、后轮 tan=0.3×前轮（总 tan 不变→8 m；m12 24.0°/7.6°，§10/§14.3）；
  `drive torque bias` 按驱动轮纵向权重分配（§14.4；缺省0.5，m12=0.7）。渲染 `VehicleWheelModel` 的后轮角也走同一 30% 缩放。

### 14.8 数值探针与结果（`tools/FrictionProbe.py`，含 `ALL CHECKS OK`）

探针是 `updateFrictionPhysics` 的独立 Python 复刻（20 Hz、真实 locator 几何/默认摩擦系数、读取 m12 的 `drive torque bias`；
驱动/刹车加速度由场景假设，**不是**真实 Powertrain 曲线/换挡/碰撞，也不是游戏内运行）。探针包含：轮式**摩擦椭圆**
（`capLat=μ_lat·N=5454N`、`capLon=μ_lon·N=4432N`，越野 .80/.65 → 横向约大1.23×；归一化半径超1同比例缩）、
`LAT_SOLVE_RELAX=0.5`、履带独立上限、4WS 后轮30%角、`drive torque bias` 纵向权重、低速粘住、手刹全轮锁死（轮式沿滑移方向取椭圆边界）。
末尾断言覆盖本页关键性质：capLat/capLon=.80/.65、纯脚刹首tick=.65g、8m/s前轮8°定速无漂移/空转、手刹+A yaw不动、
坡道手刹 28°保持/30°下滑、A/D甩尾中差异极小等。

**m12（2780 kg，假设驱动加速度 4.0 m/s²、brake 9.85 m/s²，越野胎 μ_lon=0.65 / μ_lat=0.80，`drive torque bias=0.7`，满舵前轮 23.95°/后轮 7.6°，总半径 8 m）**

| 场景 | 结果 |
| --- | --- |
| 平地 W 2 s | 8.00 m/s |
| 此后松油门 1 s | 5.20 m/s（−2.80 m/s² = `NATURAL_DECEL` 质量/制动效率缩放，拖阻仍是滚动阻力不吃椭圆） |
| W 4 s 后按 Shift 公式解 pedal 0.412，持续 8 s | 16.000 → 16.000 m/s（漂移 0.000；总推力不变） |
| 静止只按 A 2 s | v=0、yaw=0（前轮 −23.9°、后轮 −7.6°，但无接地点速度 → 无横向力） |
| 静止 W+A（满舵四轮反向） | 0.5 s：1.96 m/s / −3.84° / ω −0.247 / R≈7.91 m，**drift=False spin=False**；1 s：3.88 / −14.55° / ω −0.476 / R≈8.15，仍无滑动标志；1.5 s：5.71 / −31.67° / ω −0.693 / R≈8.24，进入椭圆饱和（`drifting=true wheelSpin=true`）；**2 s：7.21 m/s / −54.12° / ω −0.855 / R≈8.43 m**；2.5 s：8.10 / −81.15° / ω −1.021；3 s：8.26 / −112.03° / ω −1.106 / R≈7.47 |
| **8 m/s 定速，前轮 4°（后轮 1.2°）** | ω **−0.156 ~ −0.157** 稳定、R≈51.2 m（几何 51.0）、`drift/spin=0/40` —— 20 Hz 过冲消失 |
| **8 m/s 定速，前轮 8°（后轮 2.4°）** | ω **−0.311 ~ −0.314**、R≈25.6 m（几何 25.4）、`drift/spin=0/40` |
| 8 m/s 定速，前轮 12°（后轮 3.6°） | ω −0.465~−0.472、R≈17.1 m、`drift/spin=0/40` |
| 8 m/s 定速，前轮 16°（后轮 4.8°） | ω −0.618~−0.632、R≈12.8 m、`drift/spin=25/40`（开始真正饱和，不是过冲抖动） |
| 8 m/s 定速，前轮 23.9°（后轮 7.6° 满舵） | 速度略降至7.98（pedal≈.83），ω −0.918~−0.992、R≈8.4 m、`drift/spin=40/40`（满舵极限） |
| **椭圆两半轴（首tick）** | `capLat=5454 N`（μ_lat .80×N）、`capLon=4432 N`（μ_lon .65×N）；横向=纵向×1.2308。**纯脚刹首tick减速度6.376 m/s²=0.65g**（不是 .8g） |
| S 2 s 倒车 → 再 S+A 2 s | 5.85 m/s rev=true → 7.49 m/s、yaw +118.22° / ω +1.355（镜像：A 在倒车时车头向右）、`drifting=true spin=true` |
| 8 m/s 脚刹到停 | **1.25 s**（被纵向半轴 0.65g 钳制；继续踩 S 进入倒挡，再 1 s → 反向 3.97 m/s） |
| 8 m/s 手刹直线 1 s | **1.62 m/s**、yaw=0、`drifting=true spin=false`；约1.25 s 停住（直滑用 μ_lon=.65，比旧总μ=.8圆制动弱） |
| 8 m/s 手刹 + A 1 s | **1.53 m/s**、**yaw=0、ω=0**、`drifting=true`（方向盘已到−23.9°；椭圆各向异性使制动力略大于直滑的1.62，但仍直行不偏、同样约1.25s停） |
| 5° 坡 W 2 s 后手刹 | **2.575 m** 后停住（从 6.28 m/s 全轮抱死沿 μ_lon 刹停） |
| 5°/15°/20°/25°/28° 坡手刹从静止 | 6 s 位移 0.000 m、v=0（全轮锁死沿直滑 μ_lon=.65）；**30° 起滑动**（30° 6 s v0.850/−2.570 m；32° v4.334/−13.111；35° v9.874/−29.870；40° v20.081/−60.746） |
| 5°/15° 坡无输入从静止 | v=0（`NATURAL_DECEL` 可抵消）；20° 起下滑（20° 6 s → 4.608 m/s / −13.939 m；25° → 10.632 m/s / −32.160 m）——与椭圆改动前相同 |
| **W+A 2 s 后松油门 5 s** | **v=0.000、ω=0.000、`drifting=false`**（低速粘住） |
| **W+A 2 s 后手刹+A 5 s** | **v=0.000、ω=0.000**（全轮抱死） |
| **甩尾中拉手刹再 A/D（W+A 2 s → 手刹 → 0.5 s）** | A：v4.053、yaw−67.469°、ω−0.2217；D：v4.005、yaw−67.365°、ω−0.2142。**差 yaw 0.104°、ω0.0075、v0.048**——椭圆各向异性使制动力略随轮向变，但仍远不是正常转向（滚动时方向盘能让车转几十度）。 |
| **drive torque bias 检查（先 W 一 tick）** | bias 0.7：前两个接地点 `flon`=1668 N/轮、后两个 3892 N/轮（合计11120 N；后/前=7/3=70/30）；bias .5 = 四轮各 2780 N（均分）；bias 0 = 只前轴、1 = 只后轴（单 tick 被纵向半轴 capLon=4432 N/轮钳制；旧圆下是5454） |

**m808（60000 kg，假设驱动加速度 1.0 m/s²；`track_std` μ_lon=1.0 / μ_lat=0.60，track_auth 1.1）——履带保留独立上限、不受轮式椭圆影响**

| 场景 | 结果 |
| --- | --- |
| 静止只按 A 2 s（双流怠速） | v=0、yaw −71.1°、ω −0.746 rad/s、`drifting=false`、`wheelSpin=false` |
| 静止 W+A 2 s | v 1.19 m/s、yaw −71.27°、ω −0.747 rad/s、`drifting=false`、`wheelSpin=false`（2 s 时 v 已超过 TRACK_PIVOT_SPEED=1；更低速给油时 wheelSpin=true） |
| 左履带全坏、右完好，W 2 s | v 1.00 m/s、yaw −1.30°（方向向坏侧，幅度偏小，待调） |
| 2 m/s 时手刹 1 s | v=0、yaw 0（四个接触点锁定为滑动摩擦，标量 capLon） |
| 履带分支是否过冲 | 逐 tick 看 m808 W+A 1.5~3 s：ω 恒 −0.747（给油后 −0.787 稳定），无 ±交替；因此 **α=0.5 只用于轮式椭圆**，履带保留原 `min(capLat, share·|vLat|/Δ t)` 投影 |

**反打救车只读对照（最终椭圆参数：m12，8→9 m/s，左满舵 0.75 s 制造甩尾，再打 D 反打 2 s）**

| 情形 | 左打 0.75 s 后 | D 反打 2 s 后 |
| --- | --- | --- |
| 当前 4WS 24/7.6 + bias .7，**继续全油门** | v8.92、yaw −35.72°、ω −1.042、slip +5.5° | v6.47、yaw+76.81°、ω **+1.057**、slip **−27.3°**、`drift/spin=true` —— 仍从一侧甩尾甩向另一侧 |
| 同上，反打时**松油门** | 同上 | v3.06、yaw+27.02°、ω +0.345、slip **+6.5°**、`drifting=false`，能收敛回右转 |
| 同上，反打时保持 pedal .412 | 同上 | v7.43、yaw+52.04°、ω +0.812、slip +2.1°、`drifting=true`（仍带滑，不继续放大） |
| 把后轮转向关掉、前轮仍24°、bias .7，**全油门** | v9.47、yaw−26.14°、ω −0.829、slip −4.3° | v10.61、yaw+44.00°、ω +0.739、slip **−3.4°** —— 能找回右转 |

对照说明：椭圆/手刹全锁不改变上轮结论——全油门反打仍会反向甩过头；松油门能收回。下一步可做后轮随速度/侧滑回中或反打回正，本轮未做。

### 14.9 已知限制 / 待游戏内试驾

- **尚未进游戏**：以上只是离线复刻数值；真实 `forwardDriveAccel`（扭矩曲线/齿比/换挡/涡轮）、碰撞、坡面、客户端预测、多人同步没有在游戏里验证。需试驾：m12 普通转弯（4°~12°）与满舵、m274前轮转向、倒车、**手刹全轮抱死（直滑用纵向μ更慢、打方向不偏航）**、脚刹到停再倒、坡道手刹、m808原地/带油门/单边损坏、Shift保持、光环视角转向、电子稳定曲线；重点确认**横向略大于纵向后转向是否更稳、给油推头是否加重、后轴70%与刹车距离是否合适**。
- **摩擦椭圆**：轮式 `(fLon/capLon)²+(fLat/capLat)²≤1`，`capLat=lateralFriction×grip×N`、`capLon=longitudinalFriction×grip×N`。现有轮胎数据横向约大 23–25%（offroad .80/.65，street1.0/.8，sport1.5/1.2，race2.0/1.6，drift.40/.32）；纯纵向加速/刹车上限从旧总μ=.8降到.65g（8→停1.25s），纯横向仍.8g。**履带不套椭圆**（纵1.0>横.6，保留原地转）。
- **手刹全轮抱死**：`locked=handbrake`（轮式四轮/履带四点）。轮式锁死用同一椭圆沿滑移方向：直滑 capLon、侧滑 capLat、斜滑在椭圆边界；履带仍标量 capLon。因此手刹直滑减速比上一轮总μ=.8时慢（1s余1.62，约1.25s停），坡道静止保持从30°降到28°。轮式锁死力仍反向于接触点速度，A/D没有正常转向权（甩尾中A/D0.5s仅差yaw0.104°/ω0.0075）；但椭圆各向异性使锁死制动力大小略随轮向变化——直线手刹+A比纯手刹略快地减速（1s 1.53 vs1.62），仍 yaw=0。
- **设计台/换挡**：`VehicleSummary` 爬坡抓地腿与 `gradeResistance()` 换挡负荷都改用 `longitudinalFriction`（轮式/履带）；`gripLimit()` 仍用于刹车需求 scaling（实际制动力由求解器椭圆钳制）。
- **20 Hz 过冲**：轮式横向需求 `×LAT_SOLVE_RELAX(0.5)` 欠松弛；4°/8°/12° 定速 ω 稳定、R 与几何一致；16° 以上才真正进椭圆极限。履带不欠松弛（ω稳定−0.747）。
- **4WS 后轮**：`REAR_STEER_RATIO=0.30`；前轮 `atan(tan(total)/(1+0.3))`、后轮反向 `atan(0.3·tanfront)`，总tan保持=数据 `turning radius`（m12 24.0°/7.6°，仍8m；渲染同步）。**全油门反打仍可能甩向另一侧**（见 §14.8 表）；松油门能收敛。下一步可做后轮随速度/侧滑回中或反打时后轮回正，暂未做。
- **AWD `drive torque bias`**：底盘可选字段 0..1（0最前驱动轮~1最后），缺省0.5，m12=.7；权重 `1−|t−bias|` 归一（多轮按纵向位置）；只影响轮式引擎力，履带不读。AWD 偏后把前轴驱动预算从50%降到30%，继续减少前轮动力推头余量。
- **停稳/坡度**：低速粘住阈值 `STICK_SPEED=0.35 / STICK_OMEGA=0.45`（仅轮式、无驱动/脚刹、坡度≤dragAccel才粘住）；履带不粘。手刹全轮抱死、无滑行手刹的静滑仍是20°起滑；法向载荷仍均分、无载荷转移；没有每轮角加速度状态（轮速由发动机 displayRpm→`getWheelSpinRate()`折算）。
- **附带修复**：`tick()` 补 `updateDriveIntegrity()`；`VehicleSummary` 爬坡μ用 `longitudinalFriction`（履带/轮式统一）；`longitudinal friction` 重新成为轮式纵向半轴（不再“兼容不用”）；`maximum lateral g` 旧作缺省/刹车需求/受损缩放（**2026-12-28 已删除**：grip参考改用 max(lateralFriction,longitudinalFriction)，缺省 lateral=1.0）。


## 15. 工作室区域（studio_cmd，2026-12-28 重构）

旧设计是玩家铺 `studio_base` 地毯组成 3×3~16×16 实心矩形，`studio_cmd` 背面贴地板才“连接”。**本轮彻底删除 `studio_base` 方块/物品/贴图/模型/语言键**，工作室改由控制台自己的数据定义，自动生成并标记区域：

- **数据与默认尺寸**：`StudioCmdBlockEntity` 存 `studio width` / `studio depth`（NBT），默认 **3×3**，可编辑范围 **3..16**（比例不限）。`studio_cmd` 仍两格高、四向朝向；**指挥台背后**（`FACING.getOpposite()`）为工作区延伸方向。
- **几何**：工作区（area）是 cmd 背后的 `width × depth` 格；另加 cmd 所在的**前沿行** `width × 1` —— 整个 footprint 默认 **3×4**（`width × (depth+1)`）。宽度以 cmd 所在列为中轴：横向偏移 `-floor(width/2) .. width-1-floor(width/2)`，深度 1..depth 向背后延伸。例如 facing=south（背朝北）时，工作区在 cmd 北侧 3 格。
- **四角 mark**：工作区的 4 个顶点（左右 × 前后，depth=1 与 depth=D）各放一个 `studio_mark` 标记方块（延用 `models/block/mark.json` 几何，复制到 `geo/mark.geo.json` 由 GeckoLib 渲染，贴图 `textures/block/mark.png`）。该方块无碰撞、无掉落、无物品、不可破坏；控制台放置时自动放 4 个，改尺寸时移动，破坏控制台时清除。服务器 tick 对缺失的空气角落会补标记。**2026-12-29 起四角 mark 是“火把信标”**（用户需求）：方块本身 `lightLevel 14`（火把亮度）；四个柱子按**周界顺时针顺序**（从控制台正面看：近左→近右→远右→远左，即 cornerCells 索引 0→1→3→2）**依次闪尺寸脉冲，颜色随占用**——每个角占一个 **0.5s** 回合（2026-12-29 五改提速：原 1s），辉光**快入缓出**（前 30%≈0.15s 快速长满、后 70%≈0.35s 缓落，`blinkSizeFactor` pow1.5 包络），一个角的过程一结束下一个角**立刻**接续，**整圈 2s** 巡回无全暗间隙；**无车停放时蓝光、有车时红光**（占用状态由 mark 每 2s 在客户端用 `vehiclesOn` 查询本工作室区域，无需额外同步）；辉光中心在 mark 块上方 1.6 格、`size 1.5`，用车灯同款**屏幕空间加法贴图**（`StudioMarkBloomRenderer`，pack 贴图 `default_vehicle:textures/bloom/blue_bloom.png`（空）/`red_bloom.png`（有车），`distance:64`，遮挡测试同车灯）；角序号由 `StudioMarkBlockEntity.blinkSlot`（2s 缓存 `findStudioContaining`）得出，控制台 `getUpdateTag` 补发宽/深给客户端（默认空 tag 会让客户端只认识 3×3 默认矩形）。
- **范围双线框（2026-12-29 用户需求：“工作区和机器区分开框2个框框…8格开始”；十改）**：**工作区框**（停车区地面矩形）**32 格**内淡入（24 格内全显，`OUTLINE_TRIGGER/SOLID 32/24`）；**机器区框**（控制台前沿行）改为**近距+瞄准**显示——玩家距该行 ≤ reach **4.5 格**、且准星世界点（选中方块位置；对空瞄准用视线×4.5 终点）距行矩形 ≤ **3 格**时淡入（1.5 格内全显，`OUTLINE_MACHINE_REACH/AIM`）。世界空间条带、深度测试不写深度、常开不依赖 F3+B、无四角竖线；工作区框无车 halo 蓝、有车黄橙（5/s 淡入），机器区框恒 halo 蓝；机器区共用边内收 `半宽+0.08` 不与停车框叠画；条带实心（半宽 0.05→0.09 随接近增粗）；矩形来自 mark 缓存的 `Studio`（`blinkStudio` + `loadedStudioAreas()` 按 cmdPos 去重；**六十六改**：控制台 `ensureMarkers` 给每个 mark **烙印**其 Studio 几何（cmdPos/朝向/宽/深，存 NBT + update tag），`blinkSlot()` 找不到控制台同步时退回烙印——修“调整大小后辉光与框框全消失”：客户端控制台尺寸没跟上 resize 时新角不在旧矩形里、`blinkStudio` 永久 null；**六十七改（二修，复现后）**：原版 BE 数据包通道在已加载客户端不可靠，`applyResize` 改经 `StudioResizePayload`（`sendToPlayersTrackingChunk`，调教/刷新同款自定义通道）直推新宽深，客户端 `adoptClientSize` 即时改写控制台 BE 并失效全部 mark 缓存，当帧恢复），渲染在 `HaloOmniMotiveClient.drawStudioAreaOutlines`（F3+B handler 内先画先 flush，调试层恒在其上）。**线条粗细**：每条边是**实心贴地条带**（一个有真实宽度的半透明四边形，半宽 0.05→0.09 随接近增大；五十版曾用“并排三线”模拟粗细，被用户看穿“一条边渲染了3条线”，改为条带）；**渲染顺序保证**（五十三改）：条带在 **AFTER_WEATHER 通道内最先提交并先行 flush**（`drawStudioAreaOutlines` 由 F3+B handler 在其 x-ray 段之前调用、独立 OBB_QUADS 批）——不依赖事件阶段/监听顺序，F3+B 的 OBB/探测点/重心**恒画在条带之上**；旧版复用无深度测试的透视 `OBB_LINES` 导致条带穿透遮挡上方一切（用户：“这个线为什么会遮挡他上方的东西，包括f3+b里面的obb碰撞箱和探测点之类的”），更早的 AFTER_PARTICLES 独立阶段方案实测仍会被盖（用户反馈），故合并进同一 handler 以调用顺序保证；**占用颜色淡入**（七改）：工作区框颜色在蓝↔黄橙间以 5/s 指数缓变（~0.2s，`OCCUPANCY_BLEND` 按控制台缓存、离开视野自动清理）；**机器区框内收**（七改）：前沿行与停车区共用的那条边向控制台方向内收 `半宽+0.08`，两条框线不叠画；矩形来自 mark 缓存的 `Studio`（`blinkStudio` + `loadedStudioAreas()` 按 cmdPos 去重），渲染在 `HaloOmniMotiveClient.onRenderLevelStageAreaOutline`。
- **放置前校验**（`StudioCmdBlockItem` + `StudioCmdBlock.getStateForPlacement` + `StudioCmdBlockEntity.checkPlacement`）：
  1. 候选 cmd 位置若落在**已有工作室 footprint**（工作区或前沿行）内 → 不允许（“位置不可用：此处位于已有工作室内”）。
  2. 放置后新工作室 footprint 与任何其它工作室 footprint 重合 → 不允许（“位置不可用：新区域会与其它工作室重合”）。
  3. 候选 footprint 在 y..y+2 三层内出现任何非空气方块（cmd 自身待放置格除外）→ 不允许（“位置不可用：工作室区域内有方块”）。
  成功才会 `super.place` 并初始化 3×3 区域和 4 个 mark。失败给玩家 action bar 红色提示。
- **编辑工作室页**：GUI 页签顺序为“载具详细” → “加油站1..N” → **最后 “编辑工作室”**。该页显示宽/长当前待定值（3..16），用**两条离散滑块**（3..16，可点击轨道或按住拖动；3=最左，16=最右，共14档）调整，另有 `应用`、`还原`；应用发送 `StudioEditPayload(pos,width,depth)` 到服务端。服务端 `validateResize` 校验范围、与其它工作室 footprint 重合（“不可用：扩大后的区域会与其它工作室重合”）、**新增的格子** y..y+2 有方块（“不可用：工作室区域内有方块”）、新四角被非 mark 方块占用；失败不改尺寸并提示，成功写入 NBT、移动 mark、提示“工作室尺寸已更新”。缩小允许丢弃旧外圈；老区域内已放置的工作方块（加油站）不会因缩小被移除（除非落在新角而被拒）。
- **检测区域**：加油站底部（`GasStationBlock.PART==0`）在 footprint（工作区或 frontier row）内即被控制台 `stationInfos()` 列出，不再要求朝向或背贴地板；`GasStationBlockEntity` 每 20 tick 用 `findStudioContaining` 找下标并给 `vehiclesOn(area)` 里的车辆加油。工作方块可放前沿行（cmd 两侧）或工作区内。
- **移除**：`StudioBaseBlock.java`、blockstate/model/item/texture/语言键、注册和创造页签项全部删除；旧存档里的 studio_base 会变未知方块，需重建工作室；控制台旧 NBT 缺 width/depth 时按默认 3×3 处理。

**验证**：`gradlew build -x test --console=plain -q` 退出0；jar **8,862,616 字节**，2026-12-28 09:18:52；`git diff --check`通过。**未进游戏实测**：需验证①新放置 cmd 自动出 3×3 区域+4 个 mark（默认占 3×4）②在已有工作室内/区域有方块/重合时放第二个 cmd 会被拒并显示红字③编辑页用两条滑块调宽/长到 3..16、应用后 markers 移动；扩大撞其它工作室/方块时提示不可用不改尺寸④加油站放前沿行或区域内可被检测并给区域里车辆加油⑤破坏 cmd 后 4 markers 消失、没有 studio_base 仍可合成/创造栏⑥驻车/下车后车体不再长时间摆动。

## 16. 载具调教（工作室控制台第二页，2026-12-29）

工作站 cmd 新增第二个页签**载具调教**（页序：载具详细 → **载具调教** → 加油站1..N → 编辑工作室），对**停在工作室里的那辆车**做逐实例调教。数值以**粗格 notch**（+1/+2、−1/−2 大块）调整，随车实体保存在 NBT（`tuning` 键）——同一底盘的两辆车可以带不同调教；换配件后以新解析值为**基线**重新折算（调教只存"相对基线的格数"）。

- **架构**：`VehicleTuning`（notch 状态 + 有效值换算 + int[]/NBT 序列化，逐槽钳制）→ `VehicleWheelEntity.applyTuning()` 把 notch 折进**既有**物理读点（`lockMaxRatio`/`mass`/`rollMassCenter`/`steerWithView`/`powertrain`/TC/ABS/椭圆 capLat/刹车需求）→ 控制台 `StudioTunePayload` 应用、`StudioTuneInfoPayload` 回显、`VehicleTunePayload` 同步（**司机上车即推**给其客户端做同源预测；控制台应用时广播给所有跟踪端）。
- **滑块**（**单列、一行一个**（用户 2026-12-29 二改：“一排只放一个”），按常用/简单程度从上到下；行距 48px；行数超出视口（147..366）时**整页上下滚动**——滚轮每格 2 行、右侧滚动条、`应用/还原`固定底部不随内容滚动；每行是**三段式**（用户三改：“滑条上方显示名称，下方显示数值，左右显示影响”）——名称居中在上、`[低影响] 滑条 [高影响]` 在中、格数 **+1/+2/-1/-2** 居中在下；**值=名义量**（用户八改：“不锁应该是0”、“abs介入强反而是负的”）——量型滑条（锁舵/ABS/TC）**0=没有该效果、右=更多**；平衡型滑条（转向过度/不足、刹车重心、驱动重心）**0=居中、负=稳端（抓）、正=甩端**，“左抓右甩”在平衡型上依旧成立；名称与提示词保持原样；换算率只在内部生效，下表为每格的内部换算）：

| 顺序 | 项目 | notch 与内部换算 |
| --- | --- | --- |
| 1 | 高速锁舵率 | 0..10 → `lockMaxRatio = 1.0 − n×10%`（钳 15..100%；**0=不锁**、10=锁死；八改：值=锁的量）；未调过的车按底盘值换算初始格（m12 0.7→格3），原厂手感不变；左“不锁”右“锁死” |
| 2 | 刹车重心 | −8..+8 → 前刹占比 `0.5−n×3%`（25..75%，**总需求不变**；六改翻转）；左“偏前刹”右“偏后刹” |
| 3 | 驱动重心 | −8..+8 → `driveTorqueBias = 底盘值 + n×3%`（钳 10..90%；**仅轮式且轮位存在前后跨距时显示**——履带/单轴布局没有前后驱动可言，该行直接不出现；左“靠前”右“靠后”） |
| 4 | 转向过度/不足 | −8..+8 → 前轴横抓地 ×(1+n×3%)、后轴 ×倒数（**乘积守恒**）；左“转向不足”右“转向过度”——**方向本就符合左抓右甩**（右=后轴横抓地↓=偏甩尾，左=偏稳定；六改还原五改的标签改名，名称与提示保持原词） |
| 5 | ABS介入率 | 0..10 → 需求钳制 `(0.5+n×5%)×capLon`（0=最弱0.5、10=最强1.0；默认 8=0.9；八改还原六改翻转：值=介入量）；左“介入弱”右“介入强” |
| 6 | 打滑功率限制 | 0..10 → TC 削减上限 `n×5%`（0=不削、10=最强50%；默认 3=15%；八改还原）；左“限制弱”右“限制强” |
| 7 | 方向视角操控（开/关按钮） | **总开关**（用户：“电子设备全部合为一个”，三改更名）：halo 视角转向 + TC + ABS + 甩尾稳定曲线**一体**；开=视角转向生效并启用全部电子辅助，关=纯机械；无电子配件置灰“无” |
| 8 | 涡轮段位 | −8..+8 → 起增压与满增压两点**整体**沿红线平移 ±1%/格（三改合一根滑条：负=前段早出低转有力，正=后段晚出高转爆发，窗口宽度不变；无涡轮置灰）；左“前段早出”右“后段晚出” |
| 9 | 换挡红线 | −8..+8 → 升挡 rpm = 功率峰 ±250/格；左“早升挡”右“晚升挡” |
| 10 | 换挡蓝线 | −16..0 → 降挡 rpm = 红线 −250/格（**0=红线 → 纯速度表原行为**）；左“降挡更早”右“贴红线降挡” |
| 11 | 前配重 | −8..+8 → 每格 ±50kg；左“减重”右“加配重” |
| 12 | 后配重 | −8..+8 → 同上 |
| 13 | **总齿比** | −6..+6 → finalDrive ×(1+n×5%)；左“拉高速”右“增扭力” |
| 14.. | **N挡齿比**（1挡齿比..） | −6..+6 → 齿比 ×(1+n×5%)，挡位数跟随当前车；左“变高速挡”右“变低速挡” |

- **配重物理**：每格 50kg 装在该端、**低置**（`rollHeight×0.25`）→ 总质量变化（`massScaled` 加速/刹车/滑行与翻滚惯量随之）、`rollMassCenter` 按质量加权**前后+高低**移动（翻面力矩 hCG/支点杠杆、g 探针下落杠杆都读它——加配重=重心外移+压低，减重反向）；CG 钳制与 PackManager 解析器一致。
- **换挡滞回**：`tunedGearFor(v)` 未调红线/蓝线时 = `Powertrain.gearFor`（纯速度表）；两线拉开后变成"**升过红线、降过蓝线**"的滞回走表，边界不再抖挡；`updateGear` 的坡度负载修正/换挡冷却照旧作用在其结果上（[powertrain.md](powertrain.md) §2.3）。
- **齿比/涡轮重建**：任一齿比/总比/涡轮 notch ≠ 0 时从解析基线重建 `Powertrain`（新 `Gearbox` ratios/finalDrive、`TurboSpec` 平移 spool 点），换挡车速表/极速/倒挡齿比自动重算；全 0 时直接复用基线。**底盘 `maxSpeed` 仍独立封顶**——加大总比提高轮上扭矩与换挡车速，极速仍受 chassis `maxSpeed` 钳制。
- **应用/还原**：拖完点`应用`一次发送（服务端重扫驻车→`fromArray` 逐槽钳制→写 NBT→广播跟踪端）；2s 自动心跳只在**服务端值变化**时覆盖本地拖动，未应用的编辑不会被冲掉；无车/区域无效显示"把车停进来再调教"。
- **履带**：刹车 bias 与横抓地分配不适用（恒 1.0）；锁舵/配重/电子开关/红蓝线/齿比对履带同样生效。
