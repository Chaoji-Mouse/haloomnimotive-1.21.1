# 动力总成：引擎 / 变速箱 / 涡轮增压器

> 本文说明**现实原理**与**改法方案**两件事：每一节先讲真实车辆里这套东西是怎么工作的，再讲在本 mod 里怎么用数据与代码表达它。
>
> **实现状态**：阶段 0~4 已落地（模型类、运行时、数据、仪表、设计台），阶段 6（同步其它文档）也已完成。**只剩阶段 5 未做**：m12 的 `engine efficiency` 仍是 `1`（建议 0.85~0.90），且驾驶手感尚未进游戏实测。
> 相关：[new-physics.md](new-physics.md)（现行物理总览）、[attachmentsdatasample.md](attachmentsdatasample.md)（配件数据规范）、[m12datasample.md](m12datasample.md)（底盘数据规范）。

---

## 0. 改造前与目标

### 改造前

改造前的"发动机"没有发动机。整个动力系统是**一条曲线**（**现已降级为无变速箱时的回退路径**）：

```json
"acceleration phase": [
  {"speed":0,"acceleration":7.5},
  {"speed":40,"acceleration":6.5},
  ...,
  {"speed":180,"acceleration":0}
]
```

`VehicleWheelEntity.getAcceleration(speed)` 按当前车速查这条曲线，把查到的 m/s² 直接加到前进速度上（[VehicleWheelEntity.java:491](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L491)、[:2030](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L2030)）。

这套模型的问题：**没有转速、没有挡位、没有扭矩、没有传动比**。唯一的"挡位"是 `reversing` 一个布尔值。玩家没有油门之外的任何操作，也没有转速/挡位可看，驾驶手感无法表达"低挡猛、高挡快"这类真实特性。

### 目标

拆成**三个可独立搭配的部件**，各自负责动力链上的一段：

| 部件（新配件标签） | 负责 | 现实对应 |
| --- | --- | --- |
| **引擎** `car engine`（已有，改数据） | 扭矩随转速变化 | 发动机本体 |
| **变速箱** `transmission`（新） | 齿比、主减速比、换挡 | 变速箱 + 终传 |
| **涡轮增压器** `turbocharger`（新） | 强制进气带来的扭矩增益 | 涡轮 + 中冷 |

这样 `carengine_v8t`（现在的"涡轮 V8"）就不再是一个独立的引擎数据，而是 **V8 引擎 + 涡轮增压器**两个部件的组合——三个部件自由搭配，改装深度与真实度都上来了。

### 已确认的设计选择

| 决策 | 选择 |
| --- | --- |
| 拟真程度 | 齿比**真正影响动力**；不做失速/熄火/离合惯性 |
| 换挡 | **自动挡**（按转速自动升降）+ 仪表显示，后期调试成熟后添加手动挡功能，暂时不考虑离合|
| 声音 | 本次不做 |
| 数据归属 | 变速箱、涡轮都是**独立配件** |
| 底盘 `engine efficiency` | 改为**传动效率**，只影响轮上力（**不再封顶极速**）；刹车/滑行由底盘独立的 `breaking efficiency` 控制。m12底盘的老数值需要进行调整，并且作为我的世界地面载具其极速最好能控制在200以内，这一点在后续填数据的时候需要注意平衡 |
| 仪表 | **程序绘制**（`gui.fill` + `drawString`），不新增贴图 |

---

## 1. 引擎：扭矩曲线

### 1.1 现实逻辑

发动机的输出特性由**扭矩曲线**描述：在某转速下曲轴能输出多大扭矩（N·m）。典型自然吸气汽油机：

- **怠速**约 800 rpm，此时扭矩不大但足以维持运转；
- 扭矩随转速上升，在**中等转速**（约 3000–4500 rpm）达到峰值；
- 过了峰值后扭矩回落，到**红线**（约 6000–7000 rpm）断油保护。

关键点：**扭矩不等于加速度**。加速度由轮上力决定，轮上力 = 引擎扭矩 × 传动比 / 轮半径。所以同一台引擎挂 1 挡和 5 挡，加速能力天差地别——这正是本次要引入变速箱的原因。

还有一点很重要：**功率 = 扭矩 × 转速**。扭矩峰值和功率峰值不在同一转速，这就是"红线附近扭矩虽降但功率仍涨"的来源，也是"拉到红线再换挡更快"的原因。

### 1.2 数据字段（引擎配件）

保留 `mass` / `health` / `reliability` / `fuel` / `max fuel consumption` / `recipe`，把 `acceleration phase` 换成：

```json
"engine": {
  "idle rpm": 800,
  "redline": 7000,
  "torque": [
    {"rpm": 1000, "torque": 351},
    {"rpm": 4000, "torque": 420},
    {"rpm": 6500, "torque": 330}
  ]
}
```

| 字段 | 单位 | 含义 | 缺省 |
| --- | --- | --- | --- |
| `idle rpm` | rpm | 怠速转速。静止时用它查扭矩（见 §1.3） | 800 |
| `redline` | rpm | 断油转速，末挡极速即由此决定 | 6500 |
| `torque` | N·m | 扭矩曲线节点，按 rpm 线性插值，两端钳制 | 必填，≥2 个节点 |

> **注意**：`redline` 留在引擎，因为它是发动机的机械上限；换挡时机属于变速箱（§2）。

#### 启动时间（`startup time`，部件级而非 `engine` 内）

```
"startup time": 40        // 单位 tick（20 tick = 1 秒）；缺省 / 0 = 上车即运转
```

引擎不会一上车就能用：`startup time` 走完之前**引擎不工作**。

| 启动中（`isEngineCranking()`） | 启动后（`isEngineRunning()`） |
| --- | --- |
| 油门推力 **0**（`forwardDriveAccel` / `reverseDriveAccel` 都返回 0） | 正常出力 |
| 转速 **0**、涡轮 **0**（转速表指 0） | 正常 |
| 引擎**循环音不出声**（只有 `start.ogg` 点火声） | 循环层工作 |

- 计时在**上车那一刻**开始，下车清零（引擎熄火），所以再上车要重新启动。
- 多个引擎配件时取**最大值**，加装第二个引擎**不会**让车启动得更快。
- **不需要新增同步字段**：`hasDriver()` 读的是已同步的 **SEATS 映射**（`getControllingPassenger` 走的就是它），两端在同一 tick 看到司机上车并确定性走完同一次倒计时 —— 这点很重要，因为推力是驾驶端**预测**的物理量，计时不一致会造成速度分叉。
- 循环音的处理见 [engine-sound.md](engine-sound.md) §2.4。


### 1.3 物理公式

```
rpm(v, g)   = max(idleRpm, |v| / (2π·R) × g × F × 60)
T(rpm)      = 扭矩曲线线性插值，两端钳制到首/末节点
```

- `v` 车速（m/s），`R` 轮半径（m），`g` 当前挡齿比，`F` 主减速比。
- 转速是**导出量**，不是独立积分的状态：离合接合时，转速被车轮通过齿比锁死。因为本次不做离合惯性/失火，这是最省事且正确的做法。**唯一的例外是腾空时**——车轮没有载荷，转速改由油门控制（见 §1.4）。
- `max(idleRpm, …)` 保证静止的车能以怠速扭矩起步。若不加这一层，`v=0 → rpm=0 → T(0)=0`，车永远动不了。
- **单位自洽**：`mass` 本来就是 kg、`acceleration` 本来就是 m/s²，所以 `N·m × 传动比 / m = N`，`N / kg = m/s²`，整条链路不需要任何换算系数。km/h 只在设计台和 HUD 里出现。

**一个必须遵守的填写规则**：扭矩曲线的第一个节点要落在 `idle rpm` **或更低**。否则静止起步时查到的是首节点值而不是你想要的值（§2.2 的标定表已按此填写）。

### 1.4 滞空与空转：转速的第二种来源

#### 现状问题

腾空时 `runPhysicsAndMove` 会**整个跳过** `updatePhysics`（[:1753](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L1753)），只跑一个"空中转向"的小分支。而转速是从车速推导出来的，车速在空中是冻结的——于是**空中给油毫无反应，转速表是一根死针**。跳台起跳后踩油门没有任何反馈，手感像"车在空中熄火了"。

#### 现实逻辑

车轮离开地面就没有载荷了。真实车辆此时分两种情况：

- **离合接合（在挡）**：发动机仍与车轮相连，给油会让**车轮在空中加速旋转**；落地瞬间轮胎突然咬住地面，车会顿一下甚至甩尾（这是"空中补油落地弹射"与"落地打滑"的来源）。
- **离合分离 / 空挡**：发动机与车轮脱开，给油就是**空转**——转速飙升到红线，动力一点都不传到车轮上。

本 mod 不做离合（已确认），所以统一切到第二种：**腾空 = 动力与地面脱开**。这也正是玩家期待的反馈——空中给油，听/看到发动机吼起来。

#### 模型

腾空时转速**不再由车速推导**，改为受油门控制的独立状态，带发动机惯量：

```
腾空（!grounded）：
    rpmTarget = idle + |油门| × (redline - idle)
    rpm += (rpmTarget - rpm) × (1 - exp(-DT / spinUp))      // spinUp = 空转响应时间常数
落地：
    rpm 立刻回到由车速 + 齿比推导的值（离合重新接合），boost 保留
```

- `spinUp` 是"空转跟脚快慢"，**建议 0.2~0.3 秒**。太小像开关（一点油门就满转），太大则踏板虚、没有"轰一脚"的快感。
- **不给油时 `rpmTarget = idle`**，所以空中松油门转速会掉回怠速——这就是真实的"松油降转"，也是跳台收油/给油手感差异的来源。
- **落地时转速直接切回推导值，不做插值**。这个跳变恰好表现"轮胎重新咬住地面"，而且实现最简单（不做落地离合结合过程）。
- 无人驾驶时没有油门输入，转速自然落回怠速。

#### 它为何不破坏 §2.3 的不变量

关键：**空转转速不参与任何受力计算**。腾空时物理本来就是冻结的，落地又被推导值覆盖，所以"挡位是车速的纯函数、受力只由车速与挡位决定"这条**仍然成立**，不存在客户端/服务端分叉。

它唯一的外溢影响是**涡轮的 `boost` 会跟着空转转速演化**（`boost` 本来就是一阶滞后的状态量，两端跑同样 tick 序列就一致）：

- 空中给油 → 转速拉起 → **增压建立** → 落地时带着现成的增压出来；
- 空中松油 → 转速下掉 → 增压回落。

这个连带效果真实且免费，正是"跳台给油"值得做的理由。

#### 实现位置

写进腾空的 `else` 分支（[:1756-1769](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L1756-L1769)），与现有的空中转向并列。该分支**服务端与驾驶端都会跑**（`runPhysicsAndMove` 两端共用），所以行为天然一致。

> **与音效的关系**：这一节是引擎声音最重要的前置。没有它，空中没有转速可言，音调也就无从谈起；有了它，跳台时能听到发动机在吼。声音本身仍不在本轮范围内。

---

## 2. 变速箱：齿比与自动换挡

### 2.1 现实逻辑

变速箱用**不同齿比**把引擎的转速区间映射到不同的车速区间：

- **1 挡**齿比大（约 3.5:1）：引擎转好几圈车轮才转一圈 → 轮上扭矩被放大数倍 → 起步猛，但引擎很快到红线，所以该挡极速低；
- **末挡**齿比小（约 0.8:1，即"超速挡"）：同样的车速对应的引擎转速低 → 省油、极速高，但轮上扭矩小 → 加速肉；
- **主减速比**（final drive，约 3.7–6.4）是差速器那一级的固定减速，把整个齿比谱整体拉高或压低。

自动变速箱按**转速**换挡：转速升到换挡点就升挡（升挡后转速掉到下一挡的对应值，然后继续爬），转速掉得太低就降挡。真实自动变速箱还有液力变矩器、锁止离合器、换挡时的扭矩中断——换挡瞬间动力是断的，这就是自动挡"换挡顿挫"的来源。

### 2.2 数据字段（变速箱配件）

新建 `data/attachments/transmission/*.json`：

```json
{
  "id": "trans_6sp",
  "tag": "transmission",
  "mass": 95,
  "health": 5,
  "reliability": -0.1,
  "gearbox": {
    "gears": [3.90, 2.88, 2.12, 1.56, 1.15, 0.85],
    "final drive": 5.88,
    "reverse ratio": -5.39,
    "shift time": 4
  },
  "recipe": [ "minecraft:iron_block 2", "minecraft:redstone 6", "minecraft:iron_ingot 4" ]
}
```

| 字段 | 单位 | 含义 | 缺省 |
| --- | --- | --- | --- |
| `gears` | — | 1 挡到 N 挡的齿比，正数，**至少 1 个** | 必填 |
| `final drive` | — | 主减速比 | 必填 |
| `reverse ratios` | — | 倒挡齿比数组，**低挡在前**（绝对值从大到小）。重载箱可以有多个倒挡（如 `[-10, -5, -2.5]`）；不写则用旧字段 `reverse ratio` 的单挡 | `[reverse ratio]` |
| `reverse ratio` | — | 旧字段/单倒挡齿比。**取绝对值参与计算**，负号只是"这一挡反向"的标记；绝对值越大倒挡越慢。也可以直接写成数组（等价于 `reverse ratios`） | -4.8 |
| `shift time` | tick | 换挡期间动力中断时长 | 4 |

> **`wheel radius`（轮胎滚动半径）在轮胎配件上，不在这里。** 它物理上就是轮胎的属性，而且它决定"车轮转一圈走多远"，是动力链的最后一环——放在轮胎上之后，**换轮胎真的会改变极速**（半径 0.34→0.36 约 ±6%）。见 §2.7。

> **没有 `shift up` 字段**。升挡转速**从引擎自动推导**（取扭矩曲线的功率峰值），见 §2.3。这样任意引擎配任意变速箱都不用重标换挡点。

> **只写一个齿比 = 单速（不换挡）**。电动车就是这种：一个减速比走天下，自动挡逻辑照旧但**永远换不出去**——`gearFor()` 在 n=1 时恒返回 1，于是"挡位"只剩 R / N / D 三种（倒挡、静止、前进），HUD 的挡位显示自动落成 RND，不需要任何特判。
> 代价是**单速箱必须同时兼顾起步与极速**，而这两者靠的是转速区间：红线越高越好。`electricmotor` 的 12000 rpm 正是为此——用 4400 红线配单速箱，0-100 会从 3.45 s 掉到 9.60 s。

> **没有 `shift down` 字段**。降挡由同一张**无状态挡位表**反推（§2.3），不需要单独的降挡转速，也不需要滞回参数。少一个字段就少一处可能填错的地方。

### 2.3 物理公式与换挡状态机

**换挡车速表**（每个挡位算一次，可预计算）：

```
shiftUp        = 引擎扭矩曲线的功率峰值 rpm（即 torque × rpm 最大处），钳到 redline 以内
shiftSpeed[g] = shiftUp × 2π·R / (60 × gears[g] × F)     // m/s，第 g 挡到升挡转速时的车速
```

**升挡转速不是写死的，是从引擎推出来的。** 功率（= 扭矩 × 转速）才是真正推动车加速的量，所以自动挡在**功率峰值**附近换挡最快。把它算出来而不是填死，好处是任意引擎配任意变速箱都不用重新标一个换挡点——这也正是把引擎和变速箱拆成两个配件的意义。

对当前两台引擎，功率峰值恰好落在红线上（扭矩衰减得比转速上升慢），所以它们表现为"拉红线换挡"。换一条扭矩在高转掉得更快的曲线，换挡点就会自动落到红线之前。

> 早期版本这里填的是 `"shift up": 5000`（L6）。改成自动推导后换挡点升到红线，实测 0-100 因此**变快了**：L6 9.55 s → 8.80 s，V8 7.55 s → 6.40 s。这不是调参，是换挡策略本身对了——挡位越靠近功率峰值，平均推力越大。

**挡位 = 车速推导 + 坡度负载修正**：

```java
int gearFor(double v) {
    int g = 1;
    while (g < n && Math.abs(v) >= shiftSpeed[g]) g++;
    return g;
}
```

速度表本身仍是**车速的纯函数**；在此之上 `VehicleWheelEntity.updateGear` 只在地面且坡度 > 0 时做一次**负载修正**：

- 如果 `next` 是升挡，而 `next` 挡在当前车速下的轮上推力（`driveAccel(v, next, mass, boost=0)`）小于 `gradeResistance()`，**拒绝升挡**——否则会升到拉不住坡的高档，掉速后憋停。
- 如果**当前挡自己**已经拉不住坡度，**立即降挡**：跳过"踩油门降挡保持 1 s"和反向换挡冷却。否则这 1 s 足够让 65 t 的车在坡上停住。

修正用的量两端都有：坡度来自 `terrainPitch`（客户端与服务端都在 `updateVisualTilt` 测同一地形）、质量、`Powertrain`；判断里 **boost 固定取 0**，不引入两端可能不同的增压状态。因此它没有"存起来的挡位"那种分叉风险：基础挡位由车速确定，负载修正只会**保持低挡**。

> 为什么需要它：速度表在功率峰值升挡，但坡上高档可能已经拉不住重力分量。m808 在 30° 坡上会 3→4→5 一路升到拉不动，然后被 1 s 的降挡保持直接停住。负载修正让它在能拉住的挡位停住；`trans_heavy` 的 `shift time` 也压到 **1 tick**，避免换挡瞬间的扭矩中断把重车在坡上拉到 0。

这里有一个关键设计取舍：**挡位不做成"存起来并靠滞回切换"的状态，而是从车速算出基础挡，再用坡度做一次无记忆的保持修正**。

理由不是省事，是**正确性**。物理在服务端（权威）和驾驶端（预测）各跑一遍。现有那些"存在但不联网同步"的状态（`drifting`/`slip`/`reversing`）之所以安全，是因为它们跑偏之后会**自我收敛**——`reversing` 在 0.5 m/s 附近翻转，那时受力几乎为零；`slip`/`drifting` 只影响偏航速率，而甩尾本身是指数衰减的。

**挡位不一样**：它直接决定驱动力，是动力链里最大的一项，一旦两端不一致会正反馈进车速。基础挡位做成车速的纯函数后，只要两端车速一致，它就**必然一致**；负载修正只是在"下一挡拉不住"时保持当前挡，判据同样是两端共有的坡度/质量/齿比，且不依赖增压等每端状态，因此不会产生"只有一边升了挡"的分叉。

> **挡位跟随车轮是刻意的**，甩尾中仍会选挡（见下面的"防抖"一节与本节末尾）。

**换挡与动力中断**：

```
每 tick（仅在地面）：
    if shiftTimer > 0: shiftTimer--
    if cooldown > 0:                      // 反向换挡冷却
        cooldown--
        if cooldown == 0: cooldownDir = 0
    next = gearFor(|v|)                   // 基础挡：车速纯函数，见上
    if next == 当前挡: downHold = 0; 返回
    direction = signum(next - 当前挡)      // -1 = 降档
    grade = gradeResistance()              // 上坡 > 0
    currentHolds = grade <= 0 or driveAccel(v, 当前挡, boost=0) >= grade
    if direction > 0 and grade > 0 and driveAccel(v, next, boost=0) < grade: 返回
                                          // (0) 负载保持：下一挡拉不住坡就不升
    if direction < 0 and 油门 > 0: downHold++ else downHold = 0
    if cooldown > 0 and direction == cooldownDir and currentHolds: 返回   // (1) 反向冷却
    if direction < 0 and 油门 > 0 and currentHolds and downHold < 20: 返回 // (2) 踩油门降档保持
                                          //     当前挡已经拉不住时不等待
    当前挡 = clamp(next, 1, gears.length)
    shiftTimer = shiftTime
    downHold = 0
    cooldownDir = -direction; cooldown = GEAR_SHIFT_COOLDOWN_TICKS

W 分支施加推力时：
    cut = (shiftTimer > 0) ? SHIFT_TORQUE_SCALE : 1.0     // 0.0，即完全断油
    if (shiftTimer > 0) shiftTimer--
    forward += driveAccel(v) × cut × DT
```

#### 反复横跳的两道闸门（都在"减速挡位判定之后"，**不动阈值**）

`gearFor` 是**单一阈值**的纯函数，所以车速停在阈值附近微小摆动时，挡位会在相邻两挡之间反复翻。两道**互相独立**的措施按需叠加：

| | `GEAR_SHIFT_COOLDOWN_TICKS` = **11** | `GEAR_DOWNSHIFT_HOLD_TICKS` = **21** |
| --- | --- | --- |
| 作用 | **反向**换挡冷却 | **踩油门时**降档需连续满足 |
| 时机 | 升档后 0.5 s 内不许降档；降档后 0.5 s 内不许升档 | 油门 > 0 时，降档条件必须**不间断**成立满 1 s 才降 |
| 松油门 | 同样生效 | **不生效**——松油门降档立即执行 |
| 实测 | 被拒 **10 tick = 0.50 s** | **精确 1.00 s** |

- **只封锁"与上次相反"的方向**，所以**同方向的连续换挡永不被推迟**：甩尾一路降档（实测 4 次，0 次被拒）、爬坡一路升档（实测 4 次，0 次被拒）。若两个方向都封锁，甩尾就会被卡住——甩尾掉速快，一个窗口内能跨好几级阈值。
- **两项不叠加**：`downHold` 在冷却期间**照常累加**，所以需求全程存在时是 `max(0.5, 1.0) = 1.0 s`，而不是 1.5 s（实测确认）。
- **松油门不设保持**，因为滑行/刹车时的掉速是**真实意图**，延迟它没有意义；踩油门时的掉速多半是换挡自身的扭矩中断或一个坡，不该立刻掉挡。
- **两个常量都各比"想要的 tick 数"多 1**，原因见下（自减/自增发生的时机不同）。
- 抗抖实测：车速在阈值上 ±0.5 与 ±2.0 km/h 摆动 20 s，**换挡 0 次**。

> **为什么冷却常量是 11 而不是 10**：`cooldown` 在 `updateGear()` **开头自减**、之后才比较，所以把它减到 0 的那个 tick **已经解除封锁**。想要"被拒 N tick"就得填 `N+1`。实测：填 10 只拒 9 tick（0.45 s），填 **11 拒 10 tick（0.50 s）**。
>
> **为什么保持常量是 21 而不是 20**：`downHold` 在**判定的同一 tick** 才自增，所以"达到目标值"发生在第 `目标-1` tick。实测：填 20 在第 19 tick 就换（0.95 s），填 **21 在第 20 tick 换（精确 1.00 s）**。

> **注意这与"滞回（两条线）"无关**：阈值仍然**只有一条**，两道闸门只是限制**在边界上来回翻**的频率与持续性。曾经试过把降档判断点整体下移（滞回），两次都改坏了升挡手感，已全部撤销——见 §5.3。

- **换挡期间给 0%，不是 35%**。`Powertrain.SHIFT_TORQUE_SCALE` 就是 `0.0`：一次换挡是**真正的扭矩中断**，这几 tick 里车只靠惯性滑行。这是刻意选的"狠"方案——代价是 `shift time` 现在**直接吃掉 0-100**，所以想要老版本那种温和手感，正确做法是把 `shift time` 做**短**（现代双离合方向），而不是保留部分推力。
- **`shift time = N` 精确断油 N tick**（不是 N-1、也不是 N+1）。`updateGear()` 在**每 tick 最先**把 `shiftTimer` 减一，然后 `forwardDriveAccel()` 才读它，所以计时器为正的那 N 个 tick 各自都乘上 `cut = 0`；最后那个 tick 读到的已经是 0，正好恢复出力。
- **动力中断只在 W 分支生效**，所以松油门滑行时的降挡是无声无息的，不会出现"滑行中一顿"。
- **甩尾中仍然选挡**（`updateGear()` 无条件跑，没有任何甩尾守卫）。这是刻意的——挡位跟随车轮——但要有意识地知道它的副作用：甩尾中过弯掉速会降挡，而降挡带来的推力阶跃会扰动甩尾的配平。

---

### 2.4 换挡期间引擎**不空转**

#### 它曾经空转过（两版，都已撤销）

换挡"轰一脚"是这个模型里最容易被想要的东西，也被做过两次、撤过两次：

| 版本 | 做法 | 为什么撤掉 |
| --- | --- | --- |
| v1：部分断油 | `cut = 0.35`，保留 35% 推力 | 换成"真断油"以表达真实的换挡顿挫 |
| v2：换挡 blip | `Powertrain.shiftRpm(...)` + `SHIFT_BLIP_SPINUP_SECONDS = 0.18 s`，接地时转速脱离车轮、向红线自由升转 | 用户要求"换挡时引擎不应该空转，仅保留腾空时的空转" → **整体撤销** |

v2 还撞上一个物理事实：**这套引擎的换挡点就在红线上**（功率峰值被 `Math.min(…, redline)` 钳住），所以 blip 根本没有上升余量，只能表现为"平压在 7000 然后掉到 5169"，看不到任何"轰"的效果。

#### 现在：换挡就是扭矩中断

```
接地（grounded，未拉手刹）：
    rpm = rpmAt(|v|, 当前挡)        // 换挡前后都是这一条
手刹（handbrake，按住空格）：
    rpm = idleRpm()                 // 离合器分离，与车速/油门无关
腾空（airborne）：
    rpm = airborneRpm(油门, 当前, dt)
```

**发动机不脱离车轮，就没有理由空转。** 除手刹外，接地时转速**恒**由车速经齿比推导，换挡期间也一样——`updateEngineSpeed()` 的接地分支 → `rpmAt(速度, 挡)`；腾空 → `airborneRpm(油门, 当前, dt)`。**手刹是 2026-10-19 新增的第三条路径**：按住空格时离合器分离，目标转速改为 `idleRpm()`，松手后按显示缓动回到齿比推导值（不引入新的自由升转模型，见 [new-physics.md](new-physics.md) §9）。`Powertrain` 里**仍然只剩 `airborneRpm` 一个自由升转入口**，全仓库没有 `shiftRpm` / `preShiftRpm` / `SHIFT_BLIP` 的残留。

于是"换挡"这件事在模型里**只由一处表达**：`SHIFT_TORQUE_SCALE = 0.0` 的扭矩中断。转速的"掉"是**齿比的算术结果**，不是被模拟出来的动作：

```
换挡后转速 = 换挡点 × (新挡总齿比 / 旧挡总齿比)
```

实测（V8，`shiftUp = 7000`，race 胎 0.36，由各箱齿比直接算出）：

| 变速箱 | 1→2 换挡点 | 换挡后转速 | 掉的转速 |
| --- | --- | --- | --- |
| `trans_4sp` | 53.1 km/h | 4571 | 2429 |
| `trans_6sp` | 41.4 km/h | 5169 | 1831 |
| `trans_8sp` | 39.0 km/h | 5582 | 1418 |
| `trans_12sp` | 39.1 km/h | 6060 | 940 |

这也解释了为什么 `attachmentsdatasample.md` 里说"**挡数越多，换挡后转速掉得越少**"：`trans_4sp` 的相邻齿比步长是 0.653、`trans_6sp` 是 0.736、`trans_8sp` 是 0.797、`trans_12sp` 是 0.866——步长越接近 1，掉转越少。

#### 掉转"看得见"靠的是显示缓动，不是物理

新挡转速是**单 tick 阶跃**到位（`trans_6sp` 那一下就是 7000 → 5169）。看到与听到的平滑来自**唯一的**一处缓动（`VehicleWheelEntity.updateEngineSpeed`），规则在 `Powertrain.displayEase(shiftTimer)`：

```java
public static float displayEase(int shiftTimer) {
    if (shiftTimer >= MIN_SHIFT_EASE_TICKS) {          // 换挡中：时间常数 = 剩余窗口 / 5
        float tauSeconds = Math.max(1.0e-4F, shiftTimer / 20.0F / 5.0F);
        return 1.0F - (float) Math.exp(-0.05 / tauSeconds);
    }
    return 1.0F - (float) Math.exp(-0.05 / DISPLAY_RESPONSE_SECONDS);  // 非换挡：固定 0.2 s
}
```

- `DISPLAY_RESPONSE_SECONDS = 0.20F`，在 20 Hz 下即每 tick 吃掉 0.7 的差值。
- `MIN_SHIFT_EASE_TICKS = 2`：短于 2 tick 的换挡退回基础响应——更快的箱应该读成"瞬间咬合"，而不是抖一下。
- 缓动**只在实体里做一次**，HUD 指针、引擎音效的混音、旁观者读的同步 `RPM` 三处读的是**同一个已缓动的数**。这一条是硬约束：混音器里曾经有一次独立缓动（`RPM_EASE`），当缓动被绑到换挡窗口时，两处各算一遍就会走偏。

#### 为什么缓动必须绑在换挡窗口上

这是同一个坑踩了两次的地方——**固定常数无论取多少，都只能对某一个 `shift time` 正确**：

| 做法 | `shift time` | 结果 |
| --- | --- | --- |
| 固定 0.45/tick | 10 tick | **8 tick 才落到 1% 以内** → 窗口关掉时掉转还没播完，一大半掉转被吃掉 |
| 固定 0.7/tick | 10 tick | **4 tick 就掉完 99%** → 剩下 6 tick（0.3 s）转速纹丝不动地等在断油里，指针"停"在换挡中途 |
| 由剩余窗口推导 | **任意** | 扫降恰好在窗口关闭时落到位 |

实测（`shift time` = 4 / 6 / 10 / 20 tick，窗口关闭时的完成度）：**99.1% / 99.9% / 100.0% / 100.0%**。

**副产物**：`shift time` 现在**同时**决定断油时长与掉转快慢，两者永远对齐。把 `shift time` 调小，掉转自动变快，不会再留空档。

#### 两个随之而来的细节

- **换挡状态不落地**：腾空分支直接 `shiftTimer = 0`（"空中没有换挡能活着落地：落地时是咬合的，不是换挡中途"）。
- **音效的"松油"也绑同一个窗口**：`EngineSoundManager.throttleEase(vehicle)` 用同一个 `MIN_SHIFT_EASE_TICKS` 与同一个"剩余窗口 / 5"推导——换挡被算作**松油门**（`SHIFT_TORQUE_SCALE = 0` 就是断了），否则会出现"耳朵已经回到带载音色、变速箱还在断油"的矛盾。详见 [engine-sound.md](engine-sound.md) §3.3。

---

### 2.5 断油限转器（红线的"闪烁"）

#### 现实逻辑

真实发动机撞到红线不是把转速**钉住**，而是**周期性地切断喷油**：转速掉一点、恢复喷油又爬上去、再切一次，如此往复。这个在红线下方来回踞动的摆动，就是驾驶者听到的限转器"**跳**"（bouncing off the limiter）。若不模拟它，转速表会冻结在红线上，声音也像合成器。

#### 模型：占空比开关

`VehicleWheelEntity.revLimiter(rpm)` 只作用在**显示的转速**（`displayRpm`，即指针、音效、同步 `RPM` 读的那个数），是三个常数：

| 常数 | 值 | 含义 |
| --- | --- | --- |
| `LIMITER_HZ` | `4.0` | 断油—恢复的循环频率（8 tick 一周期） |
| `LIMITER_DUTY` | `0.4` | 每个周期里断油占的比例（**3 tick 断油 + 5 tick 恢复**） |
| `LIMITER_DROP_RATIO` | `0.05` | 谷底深度，**红线的 5%** |

```
revLimiter(rpm):
    若 rpm < redline:  直接返回 rpm            // 没到限转器，什么都不做
    limiterPhase += LIMITER_HZ × DT
    limiterPhase -= floor(limiterPhase)        // 保持在 [0,1)，精度不会漂
    若 limiterPhase >= LIMITER_DUTY:  return redline          // 恢复供油：坐回红线
    return redline × (1 - LIMITER_DROP_RATIO × (1 - limiterPhase / LIMITER_DUTY))
```

- 门槛是 `rpm < redline` 就**原样放行**，所以日常驾驶完全不受影响；只有真的撞上限转器（低挡拉尽、腾空给油拉满）才会闪。
- **限转器不是物理改动**。它和曾经那个换挡 blip 一样只塑造读数：`driveAccel()` 自己从车速重新推导转速，所以限转器**不可能**反馈进加速度，客户端也**不可能**因此与服务端分叉。
- `limiterPhase` 是**无同步的本地状态量**，与 `boost` / `slip` 同类：两端跑同样的 tick 序列就一致（只有 `exp` 与取模，没有随机）。

V8 的数值：谷底 = `7000 × 0.95 = 6650` rpm，所以指针在 **6650 ↔ 7000** 之间踞动。

#### 为什么是 4 Hz，而不是真车的 8~12 Hz

受**两个采样限制**，而且两个都必须考虑：

1. **游戏 tick 是 20 Hz**：9.5 Hz 只有 **2.1 采样/周期**，已越过 20 Hz 能表示的上限，波形会**混叠成错误图案**；
2. **音效还有转速缓动**（`displayEase` 在非换挡时每 tick 吃 0.7 ≈ 一个 **4 Hz 低通**）。

也就是说 9.5 Hz 会**既混叠、又被缓动抹掉**，听感几乎什么都不剩。改成 4 Hz（8 tick 一周期）后两项都落进可承载范围。频率还刻意避开了机械抖动的 `JITTER_HZ = 6.3`，两者不会打拍。

> 记录一次返工：这一版**先按 9.5 Hz 写完并通过编译**，是用无头探针量出"2.1 采样/周期"之后才回头改成 4 Hz 的。教训是"照搬真车数值"在这个 20 Hz 的仿真里必然踩坑。

> **实测标注**：devlog 记的是"探针侧"的数字——转速表摆幅 **350 rpm**，而音效实际收到 **241 rpm（保留 69%）**（即缓动吃掉约 31% 的摆幅）。这两项均**未做真机试听**，摆幅的听感大小仍待验收。

---

### 2.6 倒挡

#### 现实逻辑

倒挡不是"反向的第一挡"，而是变速箱里**独立的挡位组**：

- 齿比通常与 1 挡相当甚至略大（约 3–5:1），因为它要克服同样的起步阻力，而倒车时视野差、需要低速可控；
- 它同样经过**主减速比**，所以严格算下来倒挡极速 ≈ 1 挡极速。现实中之所以倒车不会开那么快，是驾驶者自觉 + 部分车型的 ECU 限速，**不是机械上做不到**；
- 倒挡**没有同步器**，所以必须停车才能挂入——这就是"停稳才挂得上倒挡"的来源；
- 重载变速箱通常有**多个倒挡**（爬行/调车/公路倒车），轻卡/乘用车通常只有一个；
- 涡轮在倒挡同样起压（只要转速和负载够），虽然现实中很少用到。

#### 模型：复用同一条扭矩曲线与同一个涡轮，只换齿比

```
rpm_倒(v, R)   = max(idle, |v| / (2π·R) × |reverseRatios[R]| × F × 60)
推力_倒(v, R)  = T(rpm_倒) × (1 + boostGain × boost) × |reverseRatios[R]| × F × η / (R × mass)
倒挡极速        = redline × 2π·R / (60 × |reverseRatios[last]| × F)
```

多倒挡时，`reverseGearFor(|v|)` 像前进挡一样按预计算的**倒挡换挡车速表**选挡（R1 最低、末挡最高）；`reverseTopSpeedMs` 用**最后一个（最高）**倒挡。`reverseRatios` 的**绝对值越大，倒挡越慢**。

按出货数据实测（红线到极速，race 胎 0.36）：

| 变速箱 | 倒挡齿比 | `final drive` | V8（7000） | L6（6000） | 柴油 V8（5200） | 电动机（12000） |
| --- | --- | --- | --- | --- | --- | --- |
| `trans_4sp` | -6.02 | 5.26 | **30.0 km/h** | 25.7 | 22.3 | 51.4 |
| `trans_6sp` | -5.39 | 5.88 | **30.0 km/h** | 25.7 | 22.3 | 51.4 |
| `trans_8sp` | -4.94 | 6.41 | **30.0 km/h** | 25.7 | 22.3 | 51.4 |
| `trans_12sp` | -4.56 | 6.94 | **30.0 km/h** | 25.7 | 22.3 | 51.4 |
| `trans_heavy` | **-10 / -3.7 / -1.35** | 20.0 | 3 个倒挡；M808 的重型柴油（4800）最高 **30.2 km/h** | | | |
| `trans_ele` | -7.83 | 6.94 | 17.5 | 15.0 | 13.0 | **30.0** |

四款多挡箱的 `reverse ratio × final drive` 都被标定在同一个值上（约 **31.7**），所以**同一台引擎配任何一款多挡箱，倒挡极速都相同**——这是有意的：`reverse ratio` 随 `final drive` 反比调整，换箱不会连带改掉倒挡手感。电动机配 `trans_ele` 恰好也是 30.0 km/h（7.83 × 6.94 = 54.3，红线 12000 抵消了更小的减速比）。

#### 行为与代码

`updateLongitudinal` 的倒挡分支（[VehicleWheelEntity.java:2530](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L2530)）**只有 S 分支走动力总成**：

```java
if (this.reversing) {
    if (s) {
        forward -= this.reverseDriveAccel() * DT;          // 走扭矩曲线 × 倒挡齿比 × 涡轮
        forward = this.applyGrade(forward, gradeAccel);
    } else if (w) {
        forward += massScaled(REVERSE_BRAKE) * DT;         // W = 刹停，常量 6.0 m/s²，不变
    } else {
        forward += massScaled(NATURAL_DECEL) * DT;         // 滑行，常量不变
    }
    forward = Math.max(forward, -this.reverseMaxSpeed());  // 按方向封顶
    if (forward >= 0.0) { forward = 0.0; this.reversing = false; }
}
```

要点：

- **W 在倒挡里的语义是"刹停然后往前开"，不是发动机扭矩**，所以 `REVERSE_BRAKE = 6.0 m/s²` 保持常量、按质量缩放；滑行的 `NATURAL_DECEL` 同理（本次不做发动机制动）。把 W 也改成扭矩会让"刹停"这个动作变得又慢又不可控。
- **挂入条件**：`speed < REVERSE_ENTER_SPEED = 0.5 m/s` 且仍按着 S，并且此刻不在倒挡。进入时顺手清掉 `drifting` / `recovering` / `slip`（倒挡不甩尾）；`forward` 一旦回到 `>= 0` 就自动退出倒挡。
- **`REVERSE_ACCEL = 2.0 m/s²` 是回退值**：只在**没有动力总成**（没装变速箱、或引擎没写 `engine` 块）时使用。有总成时它不起作用——但常量本身仍留在代码里作为旧路径的手感。
- **倒挡免费获得涡轮迟滞**：`driveAccelReverse` 用同一个 `boost` 状态与同一条扭矩曲线，所以倒车也有起压与迟滞，不需要额外代码。
- **多倒挡自动选择**：`updateGear()` 在 `reversing` 时走自己的分支，用 `reverseGearFor(|v|)` 选 R1..Rn；换挡同样设置 `shiftTimer`（`reverseDriveAccel` 会乘上换挡断油系数），并用 `reverseShiftCooldown` 防止在阈值附近反复跳挡。HUD 仍只显示 **R**（不再细分 R1/R2）。
- **倒挡极速用最高（最后一个）倒挡**：`reverseTopSpeedMs`；`rebuildVelocity` 的倒挡封顶用它，而不是 R1 的齿比。
- **转速是真实推导的**：`rpmReverse(v, reverseGear)` 同样带 `max(idle, …)` 钳制，所以停稳挂倒挡时转速表指怠速，倒车时有真实读数（不是假值、也不是死针）。
- **封顶必须按方向分岔**（[VehicleWheelEntity.java:2666](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L2666)）：`rebuildVelocity` 里 `cap = reversing ? min(getMaxSpeed(), reverseMaxSpeed()) : getMaxSpeed()`。不分岔的话，齿比推导出来的倒挡上限会被前进挡极速盖掉，车能一路倒着开到 190。
- **转向在倒挡里镜像**（[VehicleWheelEntity.java:2393](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L2393)）：`int turn = this.reversing ? (a ? 1 : -1) : (a ? -1 : 1)`——倒车轨迹方向与前进时**在驾驶者看来一致**（A 让车尾往左摆），这是真车的倒车行为。**前轮的视觉转向角不翻转**（真车方向盘与轮子是机械联动的）。

#### 挡位编码（HUD / 同步）

`GEAR` 这个 `entityData`（Int）用一套编码同时表达 R / N / 前进挡（`gearForDisplay()`，[VehicleWheelEntity.java:2716](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L2716)）：

| 值 | 条件 | 含义 |
| --- | --- | --- |
| `-1` | `reversing` | R（倒挡） |
| `0` | 无动力总成且未倒车，**或**有总成且 `speed < 0.5` | N（静止 / 空挡） |
| `1..N` | 其余 | 前进挡（写数字文本） |

`-1` / `0` 落回现有的 `r.png` / `n.png` 贴图，`1..N` 直接 `drawString` 画数字——三者互不打架，单速箱（`trans_ele`）不需要任何特判就会显示成 R / N / D。

> **一处未实现（原始方案里有、代码里没有）**：原方案建议在 `reversing` 由假翻真的那一 tick 设 `shiftTimer = shiftTime`，用来模拟"停稳后挂入倒挡"的一次动力中断。**当前代码没有做这一步**，所以挂 R 是瞬间接合的。要做的话是一行，在 `updateLongitudinal` 那个 `forward >= 0.0` 的翻转处。

---

### 2.7 轮胎半径（`wheel radius`）放在轮胎上

`wheel radius` 是**车轮转一圈走多远**的换算系数，也就是动力链的最后一环：`车速 = 车轮角速度 × 半径`。它和 1 挡齿比、主减速比在公式里的地位**完全一样**，所以改变轮胎半径等于改变整车的"总齿比"——**半径越大越"高"：极速更高、轮上力更小（加速更肉）**。

物理上它显然属于轮胎，所以它写在**轮胎配件**里（和 `maximum lateral g` / `overcoming heights` 并列），不在变速箱里。字段是部件级顶层键：

```json
"wheel radius": 0.35        // 米；0 / 缺失 = 未声明
```

出货数据（`data/attachments/wheel/*.json`）：

| 轮胎 | `wheel radius` | 相对 0.35 的极速 | 相对 0.35 的轮上力 | 质量 |
| --- | --- | --- | --- | --- |
| `wheel_race` | **0.36** | ×1.0286 | ×0.972 | 20 |
| `wheel_offroad` / `wheel_sport` | **0.35** | ×1.000（基准） | ×1.000 | 30 / 25 |
| `wheel_street` / `wheel_drift` | **0.34** | ×0.9714 | ×1.029 | 20 / 20 |

打包内的半径跨度是 **0.34~0.36（±3%）**，也就是约 **±6% 的极速差**——有区别，但不至于让某一条轮胎变成唯一解。

**回退规则**：没装轮胎、或轮胎没写这个字段时，用 `Powertrain.DEFAULT_WHEEL_RADIUS = 0.35`（也就是内置齿比当初标定所依据的那条半径）。所以既有数据不会因为这次调整而改变。`wheelRadius <= 0` 会被 `Powertrain` 构造函数替换成 0.35，解析阶段 `PackManager` 也只在 `> 0` 时才采用配件值。

V8 + `trans_6sp` 的实测（同一条引擎、同一套齿比，只换轮胎）：

| 轮胎半径 | 极速 | 0-100 |
| --- | --- | --- |
| 0.34 | 179.5 km/h | 7.80 s |
| 0.35 | 184.8 km/h | 7.40 s |
| 0.36 | 190.1 km/h | 7.40 s |

> 由此产生的一个连带影响：**极速不再只由变速箱决定**。反推 `final drive` 时要先定好用哪条轮胎，并且建议按**最大的那条（0.36）**算，确保任何搭配都不超过 200 km/h 上限。

---

## 3. 涡轮增压器：强制进气

### 3.1 现实逻辑

涡轮增压器**自己不产生动力**。它用废气吹动排气侧的涡轮，同轴带动进气侧的压气机，把更多空气压进气缸；空气多了就能多喷油，于是扭矩上升。所以它是引擎扭矩的**放大系数**，不是独立动力源。

三个决定手感的特征：

1. **起压转速（boost threshold）**——转速太低时排气能量不够，涡轮转不起来，增压接近于零。这就是"涡轮车低转肉"。
2. **涡轮迟滞（turbo lag）**——从踩下油门到建立增压有一段延迟，因为涡轮叶轮有惯量、排气要先把它吹起来。所以涡轮车的动力响应是"先等半秒，然后猛地来"，而不是像自然吸气那样线性跟脚。
3. **泄压阀（wastegate）**——增压到设定值后废气被旁通，增压不再上升，扭矩进入平台区。所以增压曲线是"从起压转速升到满压转速，然后持平"。

还有一个容易被忽略的真实特征：**升挡之后增压会掉**。升挡后转速下降、排气能量减少，增压回落，然后随转速重新爬升再建立起来。这是涡轮车"换挡后有个再加速空档"的原因，也是这套模型做出来之后最能体现价值的地方。

### 3.2 数据字段（强制进气配件）

`data/attachments/turbocharger/*.json`，部件级 `turbo` 块：

```json
{
  "id": "turbo_std",
  "tag": "turbocharger",
  "mass": 35,
  "health": 5,
  "reliability": -0.1,
  "turbo": {
    "boost": 0.45,
    "spin up ratio": 0.42,
    "full boost ratio": 0.75,
    "lag": 0.4
  }
}
```

| 字段 | 单位 | 含义 | 缺省 |
| --- | --- | --- | --- |
| `boost` | — | 满压时的扭矩增益，`0.45` = +45% | 0 |
| `spin up ratio` | **红线的比例** | 起压转速（`redline × 该值`），此处增压为 0 | 0 |
| `full boost ratio` | **红线的比例** | 满压转速（`redline × 该值`），此处达到 `boost` | 1.0 |
| `lag` | 秒 | 一阶滞后时间常数（涡轮迟滞） | 0.4 |

**两个关键转速是"红线的比例"而不是绝对 rpm。** 因为强制进气是**独立配件**，同一颗涡轮要能装到任何引擎上——写死 2500 rpm 的话，装在红线 6000 的 L6 上是 42% 处，装在红线 7000 的 V8 上就变成 36% 处，等于换台引擎就得重调一次。写成比例之后，同一颗涡轮在每台引擎上都落在**功率带里的同一个相对位置**。

出货三件的实测对照（`spin`/`full` 换算成各引擎的绝对 rpm）：

| 配件 | `boost` | `spin up ratio` | `full boost ratio` | `lag` | 质量 | 在 V8（7000） | 在 L6（6000） | 在电动机（12000） |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `turbo_std` | +45% | 0.42 | 0.75 | 0.4 s | 35 | 2940 / 5250 rpm | 2520 / 4500 | 5040 / 9000 |
| `turbo_twin` | +52% | 0.28 | 0.62 | 0.22 s | 55 | 1960 / 4340 rpm | 1680 / 3720 | 3360 / 7440 |
| `supercharger` | +34% | 0.08 | 0.45 | **0.0 s** | 50 | 560 / 3150 rpm | 480 / 2700 | 960 / 5400 |

- **三件共用同一个配件标签 `turbocharger`**，所以一件车只能装一件强制进气，底盘槽位不用改（槽位显示名是"强制进气"而不是"涡轮增压器"，否则装机械增压时名字是错的）。
- **`lag = 0` 就是零迟滞**：`TurboSpec.step` 在 `lagSeconds <= 1e-6` 时**直接返回目标值**，不经过指数。这正是机械增压（皮带直驱）与涡轮（等排气吹起来）的本质差别——`supercharger` 从怠速 560 rpm 就开始建压、随踩随有；`turbo_twin` 起压点最低但仍有 0.22 s 的滞后。
- **`Powertrain` 本来就只持有一个 `turbo` 字段**，所以从"只有涡轮"扩展到"三件强制进气"没有改任何代码。

### 3.3 物理公式

```
增压目标   spinUp    = spinUpRatio × redline
          fullBoost = fullBoostRatio × redline
          target    = clamp01((rpm - spinUp) / (fullBoost - spinUp))
增压值     boost += (target - boost) × (1 - exp(-DT / lag))
有效扭矩   T_eff = T(rpm) × (1 + boostGain × boost)
```

- `boost ∈ [0,1]` 是**带状态的量**，与 `slip` / `drifting` 属于同一类"存在但不联网同步"的本地状态：两端跑同样的 tick 序列就一致。`Math.exp` 是同一段代码，不存在实现差异。
- 用一阶滞后而不是硬延迟，是为了让增压**连续**——硬延迟会让扭矩出现跳变，在 `DT = 1/20 s` 的离散仿真里手感很糙。
- `span <= 1e-6`（起压点与满压点重合）时退化成开关：`rpm >= fullBoost` 就返回 1，否则 0。
- `T_eff` 是**齿轮之前**的扭矩，所以涡轮增益会被齿比放大，低挡的扭矩增益效果远大于高挡——这与真实一致。
- `boost` 的输入是 **`displayRpm`**（不是 `rpmAt`），所以**腾空空转与限转器都会连带影响增压**：空中给油能把增压拉起来，落地带着现成的增压出来；而限转器造成的转速踞动也会让增压跟着轻微摆动（两者都是"两端同样的 tick 序列 → 同样的结果"，不会分叉）。

### 3.4 与换挡的联动（模型的价值所在）

把 `boost` 状态接到换挡上一跑，几个真实特征会**自动**出现，不需要额外代码：

- **起步**：怠速时 `rpm < spinUp`（V8 上 `turbo_std` 起压 2940 rpm，怠速只有 800），增压≈0，所以涡轮版**起步瞬间的推力与自然吸气版几乎一样**——这就是"涡轮车起步不猛"；
- **中段**：转速越过 `fullBoost` 后扭矩整体上抬，中段加速明显强于 NA；
- **换挡后掉压**：升挡 → 转速掉回 `fullBoost` 以下 → 增压按 `lag` 回落 → 再随转速爬升重建。这就是"换挡后有个空档"的来源。

V8 + `trans_6sp`（race 胎 0.36，`shift time = 10`，当前数据）的实测：

| 配置 | 极速 | 0-100 |
| --- | --- | --- |
| 无强制进气 | 190.1 km/h | 7.40 s |
| `turbo_std` | 190.1 km/h | **6.00 s** |
| `turbo_twin` | 190.1 km/h | **5.75 s** |
| `supercharger` | 190.1 km/h | **6.05 s** |

**极速三者完全相同**（强制进气不改红线，红线才是极速的定义值）。差别全在加速与"响应"上：`supercharger` 的峰值增益最低（+34%）但**没有迟滞**，数字上不是最好，它买的是随踩随有。0-100 这一个数字**体现不出**这个差别——这正是"强制进气的价值不在峰值"的意思。

---

## 4. 动力总成装配

### 4.1 四个量如何合成

三份独立数据（引擎 `engine` / 变速箱 `gearbox` / 涡轮 `turbo`）加上两个来自别处的量（轮胎 `wheel radius`、底盘 `engine efficiency`），合成为**唯一的推力公式**：

```
rpm(v,g)      = max(idle, |v| / (2π·R) × g × F × 60)          // R = 轮胎半径（轮胎配件）
T(rpm)        = 扭矩曲线插值（两端钳制）
T_eff(rpm,bo) = T(rpm) × (1 + boostGain × boost)               // 无涡轮 = 原曲线
driveAccel(v) = T_eff(rpm(v,g), boost) × g × F × η / (R × mass)
topSpeed      = redline × 2π·R / (60 × gears[末] × F)
```

- `η` = 底盘的 `engine efficiency`（传动效率）。
- **单位自洽**：`mass` 本来就是 kg、`acceleration` 本来就是 m/s²，所以 `N·m × 传动比 / m = N`，`N / kg = m/s²`，整条链路**不需要任何换算系数**。km/h 只在设计台和 HUD 里出现。
- 推力**不做 `massScaled` 的 1.5 次方缩放**：扭矩是以真实 N·m 写的，所以这里就是诚实的 `a = F/m`（指数 1.0）。`massScaled`（`(REF_MASS/mass)^1.5`）留在刹车 / 滑行 / 倒挡常量那一侧。这个不对称是**已知并有意接受**的：重装车会比旧曲线模型下**相对**更容易加速，同时相对更难刹车。

`Powertrain` 是一个**不依赖任何 MC 类型的纯数学类**，运行时物理与设计台估算**共用同一份实现**，所以设计台显示的数字与实际开出来的数字**不可能漂移**。

| 类型 | 来源 | 内容 |
| --- | --- | --- |
| `TorqueNode(double rpm, double torque)` | 引擎 | 曲线节点 |
| `EngineCurve(idleRpm, redline, List<TorqueNode>)` | 引擎 `engine` 块 | 引擎本体 + `powerPeakRpm()` |
| `Gearbox(List<Double> gears, finalDrive, reverseRatio, shiftTimeTicks)` | 变速箱 `gearbox` 块 | 传动（**不含**轮胎半径、**不含**升挡转速） |
| `TurboSpec(boostGain, spinUpRatio, fullBoostRatio, lagSeconds)` | 强制进气 `turbo` 块 | 增压（转速按红线比例表达） |
| `Powertrain(EngineCurve, Gearbox, double wheelRadius, @Nullable TurboSpec, double efficiency)` | `resolve` 聚合 | 上面的公式 + `timeToSpeed(target, mass)` |

`Powertrain` 是**类而不是 record**，因为它持有几个由上面几份数据**推导**出来、且算一次就该缓存的值：升挡转速 `shiftUpRpm`、每个挡的换挡车速表 `shiftSpeedMps[]`、正/倒挡极速。`gearFor()` 每个 tick 都要走那张表，不能每 tick 重扫扭矩曲线求功率峰值。`equals` / `hashCode` 按值实现，因为 `VehicleWheelEntity` 用它判断"动力总成是否变了"来决定要不要重置挡位与增压——`resolve()` 每次都构造新实例，用身份比较会导致换个保险杠就重置变速箱。

### 4.2 `engine efficiency`（传动效率）

它现在是**传动效率**：只乘在轮上力上，**不再封顶极速**。这是相对旧语义（缩放引擎曲线的速度节点、也就是底盘封顶极速的手段）的**语义变更**，已经在 `PackManager` / `VehicleWheelEntity` 里落地。

刹车与自然滑行减速**不由它控制**：那是底盘单独的 `breaking efficiency`（制动效率，见 [new-physics.md](new-physics.md) §7）。两个效率分开，才能做出"加速猛但刹不住"或"肉但刹得狠"的底盘。

它还有一个自然结果：**坡度爬坡极限也随它走**——设计台的"爬坡极限"取 `min(抓地 atan(mu), 动力 atan(a_drive/g − Crr))`，而 `a_drive` 里含 `engine efficiency`。详见 [grade.md](grade.md) §5.1。

后果要写清楚：**以后想用底盘限制极速，得改齿比或 `redline`**，没有一键手段了。

| 底盘 | `engine efficiency` | 效果 |
| --- | --- | --- |
| 现状（m12） | `1` | 轮上力无损失（不真实，且让所有底盘一样） |
| **建议** | **`0.85 ~ 0.90`** | 轮上力 ×0.88 左右，作为传动损耗（变速箱齿轮 + 传动轴 + 差速器约 10~15%） |
| 低效率底盘（重型履带 / 老旧车） | `0.7 ~ 0.8` | 同样的引擎装上去明显更肉，作为底盘差异化的手段 |

V8 + `trans_6sp` 的实测：`η = 1` → 0-100 **7.40 s**；`η = 0.88` → **8.20 s**；极速 **190.1 km/h 一字不变**。（`η` 只影响加速度，验证了语义变更。0-100 只走轮上力，刹车/滑行由独立的制动效率控制。）

> **未落地**：`m12.json` 里的值仍是 `1`，所以现实中的传动损耗目前**没有被表达**。这也是本文件开头"只剩阶段 5 未做"指的那一件事。

> 备注：如果以后发现"底盘封极速"这个能力还是需要，最自然的做法是把效率**同时乘到主减速比**上（`F_eff = F × η`）——那在物理上等价于换了个更短的尾牙，极速按比例下降，而且不需要新字段。本方案按已确认的"只影响轮上力"来做（制动另由 `breaking efficiency` 控制），这里只做记录。

### 4.3 质量与"起步不能超过约 0.8 g"这条填写规则

`updateLateral` 把侧向力限制在 `maxLateralG × g`，但**纵向力没有任何上限**。今天这个问题被掩盖着，因为旧的加速度曲线在默认测试平台上大约只到 0.77 g。换成扭矩曲线后，如果有人写出能产生 >1.0 g 的曲线，车就会**在不打滑的情况下加速得比抓地力还猛**。

**本版不引入纵向滑移 / 牵引力模型**——那是个新子系统，会改变所有既有手感。改为立一条**填写规则**：

```
T(idle) × gears[1] × F / (R × REF_MASS) ≤ 约 0.8 g        // REF_MASS = 3000
```

按出货数据实测的 1 挡起步加速度（`η = 1`、race 胎 0.36、按 `REF_MASS = 3000`）：

| 引擎 | `T(idle)` | + `trans_4sp` | + `trans_6sp` | + `trans_8sp` | + `trans_12sp` |
| --- | --- | --- | --- | --- | --- |
| `carengine_l4` | 170 N·m | 0.59 g | 0.75 g | 0.80 g | 0.80 g |
| `carengine_v6` | 230 N·m | 0.80 g | 1.02 g | 1.08 g | 1.08 g |
| `carengine_l6` | 291 N·m | 1.01 g | 1.29 g | 1.36 g | 1.36 g |
| `carengine_v8` | 351 N·m | 0.59 g | 0.76 g | 0.80 g | **0.80 g** |
| `dieselengine_v8` | 350 N·m | 0.59 g | 0.76 g | 0.80 g | 0.80 g |
| `electricmotor` | 690 N·m | 1.16 g | 1.49 g | 1.58 g | 1.58 g |

⚠️ **这张表说明该规则现在大面积不成立。** V8 / 柴油 V8 配 `trans_12sp` 恰好压在 0.80 g 上，但 V6 配 4 挡以上、L6 配任何箱、电动机配任何多挡箱都**超了**（最高 1.58 g）。原因是这条规则当初是按"1 挡齿比 × 主减速 ≈ 17~18"标定的，而后来 6/8/12 速箱的该乘积升到了 **22.9 / 24.4 / 24.3**。这不是代码 bug，是**数据平衡欠账**：要么把扭矩曲线起步段压下来，要么先做牵引力模型。已在这里标注，不要在没决定方向前改数据。

### 4.4 极速上限与标定表

**平衡红线：极速控制在 200 km/h 以内**——作为地面载具的设定上限（世界尺度有限，再快没有意义，也难控）。填数据时把它当作一条**硬约束**。

- 解析时会检查，超限记一条**告警日志**（`Powertrain.TOP_SPEED_WARN_KMH = 200.0`，**不阻断加载**）；
- **按最大的那条轮胎（半径 0.36）来算**，因为极速现在同时受轮胎半径影响（§2.7）；
- 四款多挡箱的 `末挡齿比 × final drive` 全部落在 **约 5.00**（4sp 5.00、6sp 4.998、8sp 5.00、12sp 4.997），所以**红线超过约 7364 rpm 就会顶破 200 km/h**。

反推公式：

```
F          = redline × 2π·R × 3.6 / (60 × Vmax_kmh × gears[末])   // R 取最大的那条轮胎
T(idle)    ≈ A0 × REF_MASS × R / (gears[1] × F × η)              // A0 = 起步目标加速度
R_rev      = redline × 2π·R × 3.6 / (60 × Vrev_kmh × F)          // 倒挡齿比（绝对值）
```

出货数据的引擎标定（`η = 1`，配 `trans_6sp` 与 race 胎 0.36）：

| 引擎 | 燃料 | `redline` | 自动 `shiftUp` | 扭矩峰值（N·m @ rpm） | 质量 | 配 `trans_6sp` 的极速 |
| --- | --- | --- | --- | --- | --- | --- |
| `carengine_l4` | 汽油 | 5800 | 5800（=红线） | 210 @ 3400 | 130 | 157.5 km/h |
| `carengine_v6` | 汽油 | 6200 | 6200（=红线） | 290 @ 3800 | 175 | 168.4 km/h |
| `carengine_l6` | 汽油 | 6000 | 6000（=红线） | 330 @ 4000 | 200 | 162.9 km/h |
| `carengine_v8` | 汽油 | 7000 | 7000（=红线） | 420 @ 4000 | 200 | 190.1 km/h |
| `dieselengine_l4` | 柴油 | 4800 | **4175** | 430 @ 2000 | 190 | 130.3 km/h |
| `dieselengine_v6` | 柴油 | 5000 | **4650** | 520 @ 2100 | 250 | 135.8 km/h |
| `dieselengine_l6` | 柴油 | 4900 | **4675** | 620 @ 1900 | 290 | 133.1 km/h |
| `dieselengine_v8` | 柴油 | 5200 | 5200（=红线） | 780 @ 2000 | 350 | 141.2 km/h |
| `electricmotor` | 电动 | 12000 | **8500** | 900 @ 5000 | 500 | 119.7 km/h（配 `trans_ele`） |
| `carengine_v12` | 汽油 | —— | —— | 560 @ 4500 | 300 | **数据不成立，见 §7.1** |
| `dieselengine_v12` | 柴油 | —— | —— | 1050 @ 1800 | 480 | **数据不成立，见 §7.1** |

- **`shiftUp` 那一列不是填的，是算的**（`EngineCurve.powerPeakRpm`，25 rpm 网格扫描后钳到红线）。汽油机都是"拉红线换挡"；**四台柴油 L4/V6/L6 的功率峰值落在 4175~4675 rpm**，即换挡点**早于红线**——这正是"柴油扭矩衰减快"的直接体现，也是"自动推导换挡点"这套设计唯一真正生效的地方。
- 柴油族的设计取向：红线低（4800~5300）、扭矩峰值在**低转**（1800~2100）、质量大、可靠性为**正值**。结果是"**起步猛、上限低**"：极速只有同缸数汽油机的 70~75%，因为**红线直接决定极速**。
- **`final drive` 不在引擎表里**：它属于变速箱，四款多挡箱各自把它标定到同一个约 190 km/h 的目标（以 V8 为准）。引擎表只负责"这台引擎有多少扭矩、红线在哪"。
- **涡轮不改极速**（它不改红线），只把扭矩乘上去。

> **200 km/h 的上限反过来压住了红线。** 四款多挡箱的末挡乘积都约等于 5.00，算下来红线超过约 **7364 rpm** 就会顶破 200。V12 原定的 7300 已经是贴着上限选的——它靠"低转就有大扭矩"而不是靠拉高转来体现排量。

### 4.5 出口与回退：`Powertrain` 何时为 `null`

`PackManager.resolve()` 里，动力总成**只在同时具备引擎扭矩曲线与变速箱时**才构造：

```java
Powertrain powertrain = null;
if (engineCurve != null && gearbox != null) {
    Powertrain candidate = new Powertrain(engineCurve, gearbox,
            wheelRadius > 0 ? wheelRadius : Powertrain.DEFAULT_WHEEL_RADIUS, turbo, engineEfficiency);
    String err = candidate.validate();
    if (err != null) {
        LOGGER.error("Vehicle '{}': ignoring drivetrain - {} (falling back to the acceleration curve)", vehicleId, err);
    } else {
        powertrain = candidate;
        LOGGER.info("Vehicle '{}': drivetrain {}", vehicleId, candidate.describe());
        if (candidate.topSpeedKmh() > Powertrain.TOP_SPEED_WARN_KMH) { ... 仅告警 ... }
    }
}
double maxSpeed = powertrain != null ? powertrain.topSpeedMs() : getMaxSpeedFromPhases(phases);
```

所以 `powertrain == null` 有**四种**互不相同的来源，行为完全一样（整体回退到 `acceleration phase` 曲线）：

| 情况 | 触发条件 |
| --- | --- |
| 没装变速箱 | `parts` 里没有 `transmission` 槽位，或该件没写 `gearbox` 块 |
| 引擎没有扭矩曲线 | 引擎件没写 `engine` 块（例如第三方包的老件） |
| 引擎数据被校验拒绝 | `parseEngine` 里 `validate()` 失败 → **返回 null 并记 error 日志**（见 §7.1） |
| 变速箱 / 涡轮 / 半径 / 效率校验拒绝 | `Powertrain.validate()` 任一条失败 → 记 error 并回退 |

回退时的行为要一字不差地保持旧版：`forwardDriveAccel()` / `reverseDriveAccel()` 走 `massScaled(getAcceleration(speed))` 与 `massScaled(REVERSE_ACCEL)`，`maxSpeed` 取曲线末节点的速度，HUD 保持"车速表 + R/D/N 贴图"，倒挡上限回到 `getMaxSpeed() / 6.0`。**没有动力总成的车在 HUD 上完全不显示转速表与挡位数字**（`hasDrivetrain()` 为 false）。

`Powertrain.describe()` 在解析成功时打一条单行日志，这是判断"到底走没走齿比"最快的办法：

```
idle=800 redline=7000 shiftUp=7000 gears=6 final=5.88 rev=-5.39 R=0.36 boost=0.45 -> top=190.1km/h reverse=30.0km/h
```

**校验清单**（任一不满足即记 error 并回退，不让坏数据把游戏搞崩）：

| 检查 | 防止 |
| --- | --- |
| `gears` **至少 1 个**，且每个 `> 0` 且有限 | 除零 / 无穷大极速 |
| `final drive > 0` 且有限 | 除零 |
| `reverse ratio != 0` 且有限 | 倒挡除零 / 无穷大倒挡极速 |
| `torque` **至少 2 个节点** | 空曲线 |
| `0 < idle rpm < redline` | 除零 / 空转速区间 |
| `shift time >= 0`（负值在解析时夹到 0） | 负计时 |
| 轮胎 `wheel radius > 0` 且有限 | 除零 |
| `engine efficiency > 0` 且有限 | 零推力 / 无穷大推力 |
| `boost >= 0`、`lag >= 0`、`0 <= spinUpRatio < fullBoostRatio <= 1` | 负增压 / 起压点越界 |
| 极速 `<= 200 km/h` | **只用告警**，不阻断 |

> 升挡转速**不需要校验**：它由 `powerPeakRpm()` 算出并钳到 `redline` 以内，**不可能**超过红线。

### 4.6 一个必须提前说明的局限

**旧的街机曲线无法被变速箱精确复现。**

旧曲线是一条**单调下降**的加速度-速度曲线；而带变速箱的模型每挡内加速度是**随转速上升**的（`a ∝ T(rpm)·g`），换挡瞬间掉一截，整体是**锯齿状**。

**结论**：**起步、极速、0-100 都能对上，但瞬时曲线对不上**，中段偏差约 ±25%（曲线越平越难拟合）。这不是调参能解决的，是两种模型的本质差异。缓解办法是**用更多挡位、更密的齿比步长**。这件事要写进文档，否则会陷入"怎么调都配不平"的无效劳动。

---

## 5. 客户端 / 服务端与服务端权威

### 5.1 物理跑两遍

`VehicleWheelEntity` 的物理在**两端各跑一次**：

- **服务端**是权威：它跑 `runPhysicsAndMove()`，并把 `SPEED` / `STEER` / `LAT_G` / `LONG_G` / `REVERSING` / `RPM` / `GEAR` / `BOOST` / `THROTTLE` 写进 `entityData`；
- **驾驶端的客户端**做**预测**：`isControlledByLocalInstance()` 为真时它跑同一套 `runPhysicsAndMove()`，并把预测出的位置每 tick 用 `ServerboundMoveVehiclePacket` 发上去。服务端的 `handleMoveVehicle` **把服务端载具重新锚定到驾驶端预测的位置**上，而服务端位置包**不会**被应用回驾驶端（`handleMoveEntity` 跳过本地受控实体）。所以预测是唯一在动的那个，零输入延迟。
- **远程客户端 / 停着的车**不跑物理，只按同步位置与偏航插值跟随。

这就是为什么 §2.3 里"挡位必须是车速的纯函数"不是洁癖：**它是客户端与服务端不产生速度分叉的前提**。`updatePhysics()` 不在空中跑（[VehicleWheelEntity.java:2204](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L2204)），而启动计时**必须在空中也继续走**，所以 `updateEngineStart()` 被放在 `tick()` 里、**先于任何物理**（[VehicleWheelEntity.java:2061](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L2061)）——它是引擎状态，不是牵引状态。

### 5.2 同步了什么、没同步什么

`entityData`（`SynchedEntityData`）里与动力总成有关的字段：

| Accessor | 类型 | 谁读 | 是否承重 |
| --- | --- | --- | --- |
| `SEATS` | CompoundTag | `getControllingPassenger()` / `hasDriver()` | **是**（启动计时靠它两端对齐） |
| `RPM` | Float | HUD 转速表（旁观者）、引擎音效 | 否（**只是读数**） |
| `GEAR` | Int | HUD 挡位（旁观者） | 否（**只是读数**） |
| `BOOST` | Float | 增压表（旁观者） | 否（**只是读数**） |
| `THROTTLE` | Float | 引擎音效的带载/松油混合 | 否（**只是读数**） |
| `SPEED` / `STEER` / `LAT_G` / `LONG_G` / `REVERSING` | Float/Float/Float/Float/Boolean | 远程渲染、轮子自转、HUD | 部分是（远程只做显示） |

**没有专门的"挡位"或"转速"同步字段之外的东西**：`displayRpm` / `gear` / `shiftTimer` / `boost` / `limiterPhase` 全都是**本地字段**，`RPM`/`GEAR`/`BOOST` 只是把它们**广播出去给旁观者看**。读取一律走"本地受控用预测值、其它客户端用同步值"的同一个模式：

```java
getDisplayRpm()   -> isControlledByLocalInstance() ? this.displayRpm : entityData.get(RPM)
getDisplayGear()  -> isControlledByLocalInstance() ? gearForDisplay() : entityData.get(GEAR)
getDisplayBoost() -> isControlledByLocalInstance() ? this.boost : entityData.get(BOOST)
getDisplaySpeed() -> isControlledByLocalInstance() ? this.speed : entityData.get(SPEED)
```

⚠️ **绝不能用同步值去做"纠正"逻辑。** `updateGForces()`（写这些 accessor 的地方）是在 `updatePhysics()` 里调用的，而 `updatePhysics()` **两端都跑**——所以驾驶端自己每 tick 也在往同一批 accessor 写值，它和服务端的写入是**互相覆盖**的关系。拿它当权威去校正本地状态会打架。这些字段存在的原因是**诊断分叉**（服务端日志）与**给旁观者/音效提供接口**，不是权威来源。

### 5.3 为什么挡位不会分叉（这是全章的重点）

| 量 | 会不会分叉 | 为什么 |
| --- | --- | --- |
| **挡位** | **不会** | `gearFor(|v|)` 是**纯函数**，同一 `v` 必然给出同一挡。只要两端车速一致，挡位就一致 |
| `shiftTimer` | 不会 | 由挡位变化触发的倒计时，挡位一致 → 倒计时一致 |
| `boost` | 不会 | 一阶滞后 + `exp`，两端从同样的 tick 序列、同样的 `redline`/`lag` 出发，逐 tick 相同 |
| `displayRpm` | 不会 | `displayEase(shiftTimer)` 是纯函数；非换挡时是固定常数 |
| `limiterPhase` | 不会 | 只由 `LIMITER_HZ × DT` 累加与取模，无随机 |
| `startupTicksLeft` | 不会 | 由**已同步的** `SEATS`（`getControllingPassenger()`）在两端同 tick 触发，确定性倒计时 |
| `drifting` / `slip` / `reversing` | 理论上会，但**自我收敛** | `reversing` 在 0.5 m/s 附近翻转，那时受力几乎为零；`slip`/`drifting` 只影响偏航速率，而甩尾本身是指数衰减的 |

**挡位不一样**：它直接决定驱动力，是动力链里最大的一项，一旦两端不一致会**正反馈进车速**。做成纯函数后，只要两端车速一致，挡位就必然一致，不存在"只有一边升了挡"这种分叉。

**代价只有一点：阈值只有一条，所以没有滞回。** 这是**明知而接受的取舍**，不是遗漏：

- 同一挡内受力不会反转 `dv` 的符号；刹车时的降挡附加推力也压不过刹车力；
- 但**车速停在阈值上**时，`gearFor` 会随车速的微小摆动在相邻两挡之间反复横跳（hunting）。这是纯函数挡位表的**直接后果**，不是偶发。**当前用两道与阈值无关的闸门压制它：反向换挡冷却（0.5 s）与踩油门降档保持（1 s）**，都在 `updateGear()` 里、都在减速挡位判定**之后**，见 §2.3。
- **曾经试过把降档判断点本身下移（真正的滞回，两条线），两版都撤销了**：`downSpeedMps[]` + `DOWNSHIFT_GAP_FRACTION`、`gearFor` 加第二个参数 `currentGear`。失败原因是**几何**——1→2 的齿比落差 26%，而"降档转速比升挡低 15%"换算到 2 挡仍高于 1 挡的升挡车速，两条线**交叉**，2 挡根本无法保持（实测 40 tick 内换 26 次）；改成在两条升挡线之间插值虽不再交叉，但会把降档线推到贴着本挡升挡线，**改坏升挡手感**（一有阻力就掉挡、要推两次才上 2 挡）。**所以那两版已从代码里彻底删除**，`Powertrain` 只有 `shiftSpeedMps[]` 与 `gearFor(double)`。
- 另有一个更早的"只对相邻一挡生效"的保持式防抖，也已撤销。
- 冷却那条闸门的实证（当时窗口为 0.5 s）：它**只能挡住紧接着半秒内**的反向要求，车速以 1 s 以上周期在阈值附近摆动时换挡次数与**完全不加规则时一模一样**（20 s/5 s/2 s/1 s 周期分别是 2/8/20/40 次）。真正让"阈值上 ±2 km/h 摆动换挡 0 次"的是**新增的踩油门降档保持**（它要求需求不间断）。

### 5.4 启动时间不需要新增同步字段

`startup time`（§1.2）是另一个"看起来必须同步、其实不必"的例子：

- 计时在两端的**同一个 tick** 启动，因为触发条件是 `hasDriver()`，而它读的是 `getControllingPassenger()` → **已同步的 SEATS 映射**（与船同源）；
- 之后就只是 `startupTicksLeft--`，**确定性的倒计时**；
- 因此**没有 `STARTUP` 字段**，两端各自算出同一个 `isEngineRunning()`。

**这为什么是必须的**：引擎推力是驾驶端**预测**的物理量。如果启动计时两端不一致，那几 tick 里就有一端给推力、另一端不给 → 速度分叉。

`updateEngineStart()` 还有两个刻意的细节：

- **先自减、后启动**（[VehicleWheelEntity.java:810](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L810)）。第一版是"先赋 40 再自减"，于是挂载那一 tick 就把计数从 40 减到 39，实际只挡了 **39 tick**。现在 `startup time = 40` 精确地挡住 **40 tick（2.00 s）**。
- **在上升沿启动，且下车清零**：`startupTicksLeft` 只有在**没有司机**时才被清零，所以离开再回来会重新点火，但**启动中途下车再上车会保留剩余时间**（发动机已经在转了）——除非中间至少空过一个 tick。

---

## 6. 设计台与仪表

### 6.1 HUD 转速表

**表盘复用现有贴图——把速度表改成转速表。** 现有的 `0.png`~`56.png` 这 57 帧表盘原本映射"车速 / 极速"，在有动力总成的车上映射 **`rpm / redline`**（[HaloOmniMotiveClient.java:229](../src/main/java/com/cmhh/haloomnimotive/HaloOmniMotiveClient.java#L229)）：

```java
double rpm     = vehicle.getDisplayRpm();
double redline = vehicle.getRedlineRpm();
boolean tacho  = vehicle.hasDrivetrain() && redline > 0.0;
int frame      = tacho ? (int) Math.round(tachFrame) : dialFrame(vehicle);
```

- **表盘中央的数字仍是车速**：表盘扫的是转速、数字读的是车速，两个读数互补（转速表里套一个速度数字）。
- **表针不再自己缓动**。`tachFrame` 只是"把已经缓动过的 `getDisplayRpm()` 落到帧上"——缓动已经在**源头**（`VehicleWheelEntity.updateEngineSpeed` 的 `Powertrain.displayEase`）做过一次了（[HaloOmniMotiveClient.java:164](../src/main/java/com/cmhh/haloomnimotive/HaloOmniMotiveClient.java#L164)）。**在这里再缓动一次会叠成两个指数**，把一次换挡的掉转在约 2.5 tick 内收完，而不是用满 `shift time`——这正是当初"掉转看起来和换挡对不上"的成因之一。
- **红线闪烁**跟着表盘走：有动力总成时按 `rpm >= redline × 0.92` 判断，无动力总成时仍是"超过 80% 极速"。注意这与 §2.5 的限转器**不是**同一件事：限转器改的是 `displayRpm` 本身（物理读数），闪烁是**画**的判定。
- **老车（无动力总成）完全不变**：表盘仍是车速表、中央仍是车速数字、挡位仍是 `d/n/r` 贴图，且速度表**不做平滑**（瞬时映射）。
- 帧纹理在 `preloadHudTextures()` 里一次性全部塞进 `TextureManager`（`0..56` 车速帧、`hp0..hp28`、`g-6..g6`、`r/d/n`、`tb0..tb30`、准星），避免运行中首次引用某帧时闪一下缺失贴图。

**增压表（有强制进气时才画）**：`tb0`~`tb30`（64×32）映射 **boost 0~1**，与生命值条同尺寸、同样**居中套在表盘上**、同一 y。它读的是 `getDisplayBoost()`，也就是**已经过同一套缓动的 `boost`**——所以它也**不再二次缓动**，只落帧。

**挡位显示**（`getDisplayGear()` 的 `-1 / 0 / 1..N` 编码，见 §2.6）：

| 状态 | 显示 |
| --- | --- |
| 倒挡（`-1`） | `r.png` 贴图 |
| 静止 / 空挡（`0`） | `n.png` 贴图 |
| 有动力总成的前进挡（`1..N`） | **文字数字 1..N**，画在原来 `d` 贴图的位置 |
| 无动力总成的行驶中 | `d.png` 贴图 |

> 挡位数字用 `gui.drawString` 直接画文字，**不需要任何数字贴图**。`hasDrivetrain()` 会懒解析（`resolveVehicle()`），所以对"还没 tick 过"的客户端实例（引擎音效系统很早就来问）也有效。

### 6.2 设计台

`DesignDeskScreen.buildSummaryLines` 只改两项，其余（重量 / 可靠性 / 生命值 / 跨越高度）不动：

- **极速**：依旧读 `resolved.maxSpeed() × 3.6`，但有动力总成时 `maxSpeed` 就是 `powertrain.topSpeedMs()`。现有"末节点加速度为 0 才显示、否则显示**机密**"的规则**只保留给旧曲线路径**——那条规则的本意是"这条曲线没有上限"，而对有齿比的动力总成来说极速**永远有定义**（末挡到红线）。所以判据是 `powertrain == null && !engineCapsSpeed` 才显示机密。
- **0-100**：

```java
double t = powertrain != null
        ? powertrain.timeToSpeed(100.0 / 3.6, resolved.mass())   // 无头仿真，含换挡与涡轮迟滞
        : timeToSpeedKmh(resolved.accelerationPhases(), 100.0);  // 旧曲线积分
accel = t < 0.0 ? "-" : (int) Math.round(t) + "s";
```

`Powertrain.timeToSpeed(targetMs, mass)` 是一次**无头回放**：以 `DT = 1/20 s` 从 0 开始，按同一张换挡表换挡、按同一个 `SHIFT_TORQUE_SCALE` 断油 `shiftTimeTicks`、按同一套 `stepBoost` 推进增压，直到达到目标车速（上限 120 s，够不到返回 `-1.0`，设计台显示 `-`）。**它与游戏内跑出来的结果逐 tick 一致**，因为两边用的是同一份实现。

要点：

- **它必须接收整车质量**（`resolved.mass()`）。旧的设计台 0-100 **完全忽略质量**，新算法不能忽略（`a = F/m`）。这是更准的数字（换轮胎、换保险杠都会改变质量，从而改变 0-100），但**显示值会变**，要当作已知变更来预期。
- 目标车速超过 `topSpeedMs` 时直接返回 `-1.0`（无论扭矩曲线怎么说都够不到），所以"这台车能不能跑 100"由**齿比**决定，不是由扭矩决定。
- 显示时 `Math.round` 取整秒。
- 有一处**已知的显示约定不一致**：0-100 用**整车质量**，而 §4.3 那条 0.8 g 填写规则用的是 `REF_MASS = 3000`。所以"设计台说 0.80 g 起步"与"设计台说 0-100"在重车上会讲两个略有出入的故事。

---

## 7. 已知限制与未做

### 7.1 ✅ 已修复：两台 V12 引擎曾**根本走不到动力总成**

`carengine_v12.json` 与 `dieselengine_v12.json` 曾各有两个独立致命的问题，**现已修好**：

1. **`engine` 块里没有 `redline` 字段**。`PackManager.parseEngine` 的缺省值是 `0.0`，于是 `EngineCurve.validate()` 的 `0 < idle < redline` 不成立 → **返回 `null` 并记一条 error 日志**，整个 `engine` 块被丢弃。**已补上 `redline`：`carengine_v12 = 7300`、`dieselengine_v12 = 5300`** —— 这两个值不是新定的，而是**它们的扭矩曲线末节点的 rpm**（其余 9 台引擎全是这个规律）。
2. **JSON 的 `sound` 块末尾有多余逗号**（`"volume": 0.7,` 后面直接 `}`）。Gson 宽松模式会接受，但严格校验会报错。**已删除**。

**曾经的后果**：这两台引擎拿不到 `engineCurve`，`powertrain` 恒为 `null` → 始终走 `acceleration phase` 回退曲线，扭矩曲线完全没被使用，HUD 也不显示转速表。

**修复后实测**（`tools/EngineAudit.java`，用真实 `EngineCurve` / `Powertrain` 类 + 真实配件数据）：**11 台引擎全部通过 `validate()`**，其中

| 引擎 | 红线 | 配 `trans_6sp` + race 胎 0.36 的极速 | 倒挡极速 | 起步（3000 kg） |
| --- | --- | --- | --- | --- |
| `carengine_v12` | 7300 | **198.2 km/h** | 31.3 | 0.79 g |
| `dieselengine_v12` | 5300 | **143.9 km/h** | 22.7 | 0.79 g |
| `carengine_v8`（对照） | 7000 | 190.1 km/h | 30.0 | 0.76 g |

> **顺带审计了全部 11 台**（不只是报错的 V12）：全部通过校验、功率峰值都落在 `[idle, redline]` 内、全部 43 个包内 JSON 严格有效。

**同一次审计查出的两点，已确认不是缺陷**：

- **`electricmotor` 配多挡箱会算出 325.9 km/h**，超 200 km/h 上限。但它**装不上**多挡箱：`electricmotor` 声明了 `requirement: {attachment tag: transmission, attachment condition: electric}`，而 `trans_ele` 是唯一带 `condition: electric` 的变速箱。配它自己的单速箱是 **119.7 km/h**，且单速箱**从不升挡**（恒 1 挡），符合 §2.2 对单速箱的说明。**不是缺陷，未改动数据。**
- **全部 11 台的扭矩首节点都是 1000 rpm，而 `idle` 是 800**，与"首节点应在 idle 或更低"这条填写规则不符。效果是静止起步查到 1000 rpm 的扭矩。**这是全体一致的调校选择**（首节点值本身就是"起步扭矩"，且 V12 的 `T(1000)` 正是按"起步不超 0.8 g"定的），**已决定保持现状**。

### 7.2 本次不做的事（明确边界）

| 不做 | 原因 |
| --- | --- |
| 失速 / 熄火 / 离合惯性 | 已确认不做。怠速钳制是它的替身 |
| 发动机制动（挡位相关的滑行阻力） | 需要 `f(rpm, gear)`，会改变每一次滑行手感，是独立特性 |
| 纵向牵引力 / 打滑 | 新子系统；本版用 §4.3 的填写规则代替 |
| 液力变矩器 / 锁止离合 | 本版用扭矩中断 + 怠速钳制代替 |
| 每轮独立扭矩 / 差速器 | 工程量与收益不成比例 |
| 换挡 blip（换挡时引擎空转） | **做过，已整体撤销**（§2.4）。接地时发动机不脱离车轮，就没有理由空转 |
| 换挡滞回 / 冷却 / 防抖 | **三种都做过，已全部撤销**（§5.3）。挡位现在是完全无状态的单阈值纯函数 |
| 油耗 | **已落地**（2026-10-30）：`tank size` / `fuel` / `max fuel consumption` 现在真的扣油，模型是 `maxFuelConsumption × 车速/极速`（静止不耗），见 `new-physics.md` §1 的"燃料系统"。没采用"转速 × 负载"是因为数据里的 `max fuel consumption` 本来就是按车速线性定义的 |
| 增压过压损伤 | 可以挂到 `reliability` 上，但属于可靠性系统的扩展 |
| `engine efficiency` 调到 0.85~0.90 | **本文件开头"只剩阶段 5"指的就是它**。`m12.json` 仍是 `1`（§4.2） |

**后续可扩展**（已确认方向，本版不做）：

| 扩展 | 前置条件 / 说明 |
| --- | --- |
| **手动挡** | 调参成熟后再做。本方案的模型**天然支持**：`gearFor()` 已经是纯函数，手动挡只需要在它外面加一层"玩家选择的挡位"覆盖，并在超转时断油、低转时拖挡。新增两个按键（升/降挡）+ 一个 C2S 包即可，服务端把玩家挡位当作权威值下发。**本版不做，但不要写出妨碍它的结构** |
| 离合接合的空转（空中带挡给油转轮子） | §1.4 现在按"离合分离"处理，空中给油只是空转。要做成"离合接合"版本需要一个**车轮转动惯量**模型（油门让轮子在空中加速，落地时轮速与车速不一致 → 顿挫/打滑），并且要引入纵向牵引力模型。工程量明显更大 |
| 纵向牵引力 / 打滑模型 | 它是解锁三件事的前置：① §4.3 那条 0.8 g 规则（尤其电动机 1.58 g 的违规）；② 真实电车的满扭矩起步；③ 上面那条"离合接合的空转" |
| 挂倒挡时的动力中断 | §2.6 末尾那条一行改动 |

---

## 8. 字段速查

### 引擎 `engine`（`data/attachments/engine/<id>.json`）

```json
"engine": { "idle rpm": 800, "redline": 7000,
            "torque": [{"rpm":1000,"torque":351}, {"rpm":4000,"torque":420}, {"rpm":6500,"torque":330}] }
```

### 变速箱 `gearbox`（`data/attachments/transmission/<id>.json`）

```json
"gearbox": { "gears": [3.90,2.88,2.12,1.56,1.15,0.85], "final drive": 5.88,
             "reverse ratio": -5.39, "shift time": 10 }
```

### 强制进气 `turbo`（`data/attachments/turbocharger/<id>.json`）

```json
"turbo": { "boost": 0.45, "spin up ratio": 0.42, "full boost ratio": 0.75, "lag": 0.4 }
```

### 轮胎 `wheel radius`（`data/attachments/wheel/<id>.json`）

```json
"wheel radius": 0.35
```

### 部件级字段（不在上面四个块里）

```json
"startup time": 40          // 引擎配件顶层；tick。多引擎取最大值
```

### 底盘侧字段（`data/base/<id>.json`）

```json
"engine efficiency": 1      // 传动效率 η，> 0。只乘轮上力，不封顶极速（§4.2）
"breaking efficiency": 1    // 制动效率（可选，默认 1，≥0；也认 "braking efficiency"）。乘自然滑行减速与刹车
```

### 出货变速对比（`final drive` / `reverse ratio` 已按"V8 极速 ≈190 km/h、倒挡 ≈30 km/h"标定）

| 变速箱 | 挡数 | 齿比 | 步长比 | `final drive` | `reverse ratio` | `shift time` | 质量 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `trans_4sp` | 4 | 3.4 / 2.22 / 1.45 / 0.95 | 0.653 | 5.26 | -6.02 | 10 | 70 |
| `trans_6sp` | 6 | 3.9 / 2.88 / 2.12 / 1.56 / 1.15 / 0.85 | 0.737 | 5.88 | -5.39 | 10 | 95 |
| `trans_8sp` | 8 | 3.8 / 3.03 / 2.42 / 1.93 / 1.54 / 1.23 / 0.98 / 0.78 | 0.797 | 6.41 | -4.94 | 10 | 115 |
| `trans_12sp` | 12 | 3.5 / 3.03 / 2.63 / 2.27 / 1.97 / 1.71 / 1.48 / 1.28 / 1.11 / 0.96 / 0.83 / 0.72 | 0.866 | 6.94 | -4.56 | 10 | 150 |
| `trans_ele` | 1（单速） | 1.96 | — | 6.94 | -7.83 | 0 | 150 |
| **`trans_heavy`** | 8 | 10.0 / 6.33 / 4.01 / 2.54 / 1.61 / 1.02 / 0.645 / **0.407** | 0.633 | **20.0** | **-10 / -3.7 / -1.35** | **1** | 900 |

> 前五行是**乘用车**齿比（V8 极速 ≈190 km/h）。`trans_heavy` 是 m808 专用的**重型变速箱**（tag `heavy transmission`，别的底盘装不上）：1 挡总齿比 **200**、8 挡总齿比 **8.14**（0.407 超速挡），前进挡按约 **1.58 的等比级数**排布（不再是 7 挡 0.9 直接跳 8 挡 0.407）；**3 个倒挡** -10/-3.7/-1.35 由 `reverseGearFor` 自动选择，最高倒挡约 **30.2 km/h**。配 0.45 m 履带与重型柴油 V12（红线 4800）极速约 **100 km/h**；`shift time` 只有 1 tick。

### 常数汇总

| 常量 | 值 | 位置 |
| --- | --- | --- |
| `SHIFT_TORQUE_SCALE` | `0.0` | `Powertrain`（换挡期间保留的扭矩） |
| `AIRBORNE_SPINUP_SECONDS` | `0.25` | `Powertrain`（腾空空转时间常数） |
| `DISPLAY_RESPONSE_SECONDS` | `0.20F` | `Powertrain`（**非换挡**时的显示缓动时间常数） |
| `MIN_SHIFT_EASE_TICKS` | `2` | `Powertrain`（短于此退回基础缓动） |
| `DEFAULT_WHEEL_RADIUS` | `0.35` | `Powertrain`（没装轮胎时的半径） |
| `TOP_SPEED_WARN_KMH` | `200.0` | `Powertrain`（**只告警**） |
| `LIMITER_HZ` / `LIMITER_DUTY` / `LIMITER_DROP_RATIO` | `4.0` / `0.4` / `0.05` | `VehicleWheelEntity`（断油限转器） |
| `REVERSE_ACCEL` | `2.0` m/s² | `VehicleWheelEntity`（**无动力总成时的回退值**） |
| `REVERSE_BRAKE` | `6.0` m/s² | `VehicleWheelEntity`（倒挡里 W 的刹停，恒定） |
| `REVERSE_ENTER_SPEED` | `0.5` m/s | `VehicleWheelEntity`（进入倒挡的速度门槛） |
| `REF_MASS` | `3000.0` kg | `VehicleWheelEntity`（`massScaled` 与 0.8 g 规则的参考质量） |

### 公式汇总

```
// --- 引擎 ---
rpm(v,g)      = max(idle, |v| / (2π·R) × g × F × 60)          // R = 轮胎半径（轮胎配件）
T(rpm)        = 扭矩曲线插值（两端钳制）
T_eff(rpm,bo) = T(rpm) × (1 + boostGain × boost)               // 无强制进气 = 原曲线
shiftUp       = 功率峰值 rpm = argmax(T(rpm) × rpm)，钳到 redline 以内

// --- 变速箱 ---
shiftSpeed[g] = shiftUp × 2π·R / (60 × gears[g] × F)           // 第 g 挡到升挡转速时的车速
gearFor(v)    = 1; while (g < n && |v| >= shiftSpeed[g]) g++    // 纯函数，单阈值，含端点
换挡后转速     = 换挡点 × (新挡总齿比 / 旧挡总齿比)                 // 掉转是齿比的算术结果，不是模拟出来的

// --- 推力与极速 ---
driveAccel(v) = T_eff(rpm(v,gearFor(v)), boost) × gearFor(v) × F × η / (R × mass)
topSpeed      = redline × 2π·R / (60 × gears[末] × F)
倒挡极速       = redline × 2π·R / (60 × |reverseRatio| × F)
倒挡推力       = T_eff(rpm_倒, boost) × |reverseRatio| × F × η / (R × mass)   // 方向取负

// --- 强制进气 ---
spinUp        = spinUpRatio × redline；fullBoost = fullBoostRatio × redline
target        = clamp01((rpm - spinUp) / (fullBoost - spinUp))
boost        += (target - boost) × (1 - exp(-DT / lag))

// --- 显示 ---
displayEase(shiftTimer) = shiftTimer >= 2 ? 1 - exp(-0.05 / (shiftTimer/20/5))
                                          : 1 - exp(-0.05 / 0.20)
revLimiter(rpm) = rpm < redline ? rpm
                : limiterPhase >= 0.4 ? redline
                : redline × (1 - 0.05 × (1 - limiterPhase/0.4))     // limiterPhase += 4.0 × DT，取小数部分

// --- 腾空空转（§1.4）：转速脱离车速，改由油门控制；不参与受力 ---
rpmTarget = idle + |油门| × (redline - idle)
rpm      += (rpmTarget - rpm) × (1 - exp(-DT / 0.25))              // 落地即 rpm = rpmAt(v, gear)，boost 保留
```

### 设计台 0-100 的无头仿真（`Powertrain.timeToSpeed`）

```
v = 0；boost = 0；gear = 1；shiftTimer = 0；DT = 1/20
循环（上限 120 s）：
    若 gearFor(v) != gear:  gear = gearFor(v); shiftTimer = shiftTime
    cut = shiftTimer > 0 ? 0.0 : 1.0
    若 shiftTimer > 0: shiftTimer--
    v = min(topSpeed, v + driveAccel(v, gear, mass, boost) × cut × DT)
    boost = stepBoost(boost, rpmAt(v, gear))
    若 v >= 目标: 返回 t
返回 -1（够不到：目标 > topSpeed，或 120 s 内没到）
```

---

> **文档范围与验证状态**
> 本文件的 §0~§2.3 沿用原文；§2.4 起为按当前代码与出货数据重建的内容。
> 代码事实来自 `Powertrain` / `Gearbox` / `EngineCurve` / `TurboSpec` / `PackManager.resolve` / `VehicleWheelEntity` 的直接阅读；数据事实来自 `src/main/resources/packs/default_vehicle/data/` 下 11 台引擎 / 5 款变速箱 / 3 件强制进气 / 5 条轮胎的 JSON。
> **上表所有 0-100、极速、倒挡极速、掉转、起步 g 值**是用一份忠实复刻 `Powertrain` / `timeToSpeed` / `shiftTime` / `stepBoost` 语义的离线脚本、喂入上述真实数据算出的（其中"历史核对"一节复现了 devlog 记的旧数据 V8 6.30 s、EV 3.45 s，用来确认模型本身没写错）。**这些数字没有在游戏里跑过**——不代表开起来的手感已被验证。
> devlog 里记录的实测值（限转器 350/241 rpm、`displayEase` 的 4/6/10/20 tick 完成度、换挡掉转 7000→5169 等）原样引用并已标注来源。
> 其它文档中指向旧编号的交叉引用（`§5.2` 传动效率、`§5.4` 标定表、`§6.3` 纵向抓地）需要按本文件的新编号重新对照：传动效率是 **§4.2**、标定表与 200 km/h 上限是 **§4.4**、0.8 g 填写规则是 **§4.3**。

