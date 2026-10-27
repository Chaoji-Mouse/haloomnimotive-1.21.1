# M12 载具动画（S1-2：轮子自转 / 车身倾斜）

> 本文档描述 M12 的**客户端模型动画**（纯视觉，不影响物理）。物理见 [new-physics.md](new-physics.md)（`physics.md` 已归档）。数值与公式可调；标注「可调」的参数是当前实现值。

## 1. 目标与状态

| # | 效果 | 状态 | 说明 |
| --- | --- | --- | --- |
| 1 | **4 个轮胎随速度自转** | ✅ | 自转角 = 行驶距离 / 轮胎半径；速度越高转越快，停车停转 |
| 2 | **前轮随转向输入有角度** | ✅ | A/D 时前轮转向到 ±10°（满舵），松手平滑回正（角度可调） |
| 3 | **车辆随地形 + G 力倾斜** | ✅ | 地形：4 个轮胎定位点向下射线取地形高 → pitch/roll；G 力：侧向 G 转向侧倾、纵向 G 加减速俯仰（**10°/g**） |
| 4 | **甩尾轮胎烟雾** | ✅ | 甩尾时服务端在 4 个轮胎定位点生成 `CAMPFIRE_SIGNAL_SMOKE`（见 [new-physics.md](new-physics.md)） |

## 2. 实现要点（对照 GeckoLib 4.8.1）

### 2.0 底盘动画（`idle` controller）

底盘的动画文件一直由 `BaseVehicleData.animation` 解析（`VehicleWheelModel.getAnimationResource`），但此前 `VehicleWheelEntity.registerControllers` 是**空的**，所以文件里的关键帧从未被播放。现在注册了一个控制器：

```java
private static final RawAnimation IDLE_ANIMATION = RawAnimation.begin().thenLoop("idle");

@Override
public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    controllers.add(new AnimationController<>(this, "chassis_idle", 0,
            state -> state.setAndContinue(IDLE_ANIMATION)));
}
```

- 约定：底盘动画文件里名为 **`idle`** 的 clip 常驻循环；m808 的 `root.scale` 就是通过它生效的。
- 支持 GeckoLib 的所有通道（`scale` / `rotation` / `position` 等）；`handleAnimations` 先跑控制器，再调用 `setCustomAnimations`，所以 `VehicleWheelModel` 里**程序化的轮子自转/转向在动画之后**，动画无法覆盖轮子的物理读数（不要在 idle 里转轮子）。
- `VehiclePartLayer` 的 `renderForBone` 在 `prepMatrixForBone` 之后执行，**会继承底盘的缩放/旋转**，所以缩放 `root` 时挂载的炮塔/武器也一起缩放。
- 空动画文件写成 `{"format_version":"1.8.0","animations":{}}`（之前是 `{}`，GeckoLib 加载时找不到 `animations` 成员会打印异常；现在不会）。没有 `idle` clip 的底盘是安全的 no-op。
- 底盘没有 `animation` 字段时回退到 `vehicle_wheel.animation.json`（同样是一个空动画集）。

### 2.1 程序化车轮

- **`VehicleWheelModel.setCustomAnimations`**：每渲染帧调用（`handleAnimations` → `setCustomAnimations`，bytecode 确认）。用 `getBone(name)` → `GeoBone.setRotX/setRotY`——**注意：GeckoLib 期望弧度**（渲染走 `Axis.rotation()` 收弧度，动画加载用 `Math.toRadians` 转弧度；传角度会放大 57.3×，这是「转速过快 + 转向转圈」的根因，已修）。
  - **自转**：4 个轮毂骨 `wheelR0Turn` / `wheelL0Turn` / `wheelR1` / `wheelL1` 绕 **X**（车轴）滚动，传弧度（`getWheelAngle` 直接是弧度）。
  - **转向**：前两骨 `wheelR0Turn`/`wheelL0Turn` 绕 **Y**（左右同向 = 平行），满舵角 **`STEER_MAX = atan(WHEELBASE / TURN_RADIUS)` ≈ 30°**（自行车模型/Ackermann：前轮角 = atan(轮距/转弯半径)，与物理 8 格转弯半径一致），度→弧度（`Math.toRadians`）。
- **`VehicleWheelRenderer.applyRotations`**：yaw 之后叠加 pitch / roll（PoseStack 旋转）。
- **`VehicleWheelEntity`**：提供插值后的动画值（`getWheelAngle` / `getPitch` / `getRoll`，partialTick 插值）；同步 `SPEED` 给远程观众做轮子自转。
- **地形适配 `terrain adaptation`**（轮式底盘，单位格）：每个轮胎骨骼可以独立上下浮动，上限 ±该值。地形残差取负；G 力前后取负；G 力左右取正（普通车与 `motorcycle center of gravity` 统一）。目标是在压弯/加减速/地形起伏时轮胎往贴地方向走，不过分陷地。行程按 `1 / base.modelScale()` 转模型单位后 `GeoBone.setPosY(initialY + lift)`；每帧用 `0.25` 指数平滑（首帧直接取目标），避免压上台阶时硬跳。履带底盘忽略此值。

### 2.2 独立轮胎模型（wheel_offroad，S1-3 改装系统预留）

M12 车身模型（`m12.geo.json`）**不再包含轮胎方块**——`wheel` 骨只作为空父骨，下面挂着 4 个预留轮位骨 `wheelR0Turn` / `wheelL0Turn` / `wheelR1` / `wheelL1`（pivot 即车轴位置）。轮胎是**独立 geo 模型** `geo/appearance/wheel_offroad.json`（单轮，贴图 `textures/appearance/wheel_offroad.png`），方便后续改装系统按车换装不同轮胎而不改车身。

- **`VehiclePartLayer`**（`GeoRenderLayer<VehicleWheelEntity>`，注册在 `VehicleWheelRenderer`）：在 `renderForBone` 匹配 4 个轮位骨——此时 PoseStack 已位于该骨 pivot（车轴）并叠加了 §2 的自转/转向旋转，直接在此渲染独立轮模即自动继承旋转：
  - **对齐方式 = 轮模自身驱轴点 ↔ 预留骨骼驱轴点**：渲染前取轮模 top-level 根骨（`wheel_offroad`）的 baked pivot（`axlePivot`，GeckoLib 已镜像 X 轴）。**关键**：`renderForBone` 时 PoseStack 并不是停在骨骼 pivot 上——它处于该骨的「pivot-rotation」变换（pose 局部点 q → 模型点 `P + R(q−P)`，P=轮骨 baked pivot，R=自转/转向），pose 原点实际在 `P − R(P)`（无旋转时 = 模型原点）。要让轮模驱轴点落在轮骨 pivot P 上，需平移 `T = (P − axlePivot)/16` 格（即 **轮骨 baked pivot 减去轮模根骨 baked pivot**）。不写死任何「相对载具原点」的偏移，轮模文件怎么改都自动跟随。若进游戏位置/朝向不对，改的是轮模文件里的根骨 pivot（或预留骨骼位置）。
  - **渲染**：直接用 `renderRecursively` 遍历轮模 top-level 骨骼 + 自带 `bufferSource.getBuffer(wheelRenderType)`（轮模独立贴图 `getRenderType(animatable, WHEEL_TEXTURE, …)`）。**不用** `GeoRenderer.reRender`：它会重跑完整实体管线（再次施加车身 yaw/pitch/roll = 双重旋转）且传 `null` buffer 时 `GeoEntityRenderer.actuallyRender` 的 `if (buffer != null)` 守卫让整个模型不绘制。轮模自带独立 `GeoModel` 实例（无动画文件，动画全靠父骨旋转继承）。
  - 偏移未做左右镜像：轮模 X 方向本就不对称（胎面偏 +X、轮毂/辐条偏 −X），若双侧朝向需镜像，后续按用户实测加每侧处理。

## 3. 数据流

### 3.1 同步（远程观众也能看到轮子自转）

远程/停放车辆不跑物理，靠同步数据做动画：

| 同步键 | 类型 | 写入方 | 用途 |
| --- | --- | --- | --- |
| `SPEED` | float | 服务端每 tick | 远程轮子自转速度 |

驾驶者客户端不依赖同步值（用自己的预测 `speed`，零延迟）。

### 3.2 客户端每 tick（`updateVisualState`，所有客户端实例）

- **轮子自转**：`wheelAngle += speed·DT / WHEEL_RADIUS`（模 2π 防精度损失）。速度来源：本地控制用预测 `this.speed`，远程用同步 `SPEED`。
- **地形倾斜**：`updateVisualTilt()` — 4 条向下射线取地形高 → 前/后均值差算 pitch、左/右均值差算 roll → 指数平滑 + 钳制。

### 3.3 渲染

```java
// VehicleWheelModel.setCustomAnimations（每帧）——setRotX/Y 传弧度！
float spinRad = animatable.getWheelAngle(partialTick);                                  // 弧度
float steerRad = (float) Math.toRadians(animatable.getSteerAngle(partialTick));         // 度→弧度
setWheelRotation("wheelR0Turn", spinRad, steerRad);  // 前右：自转 + 转向
setWheelRotation("wheelL0Turn", spinRad, steerRad);  // 前左：自转 + 转向（同向 = 平行）
setWheelRotation("wheelR1", spinRad, 0f);            // 后右：仅自转
setWheelRotation("wheelL1", spinRad, 0f);            // 后左：仅自转

// VehicleWheelRenderer.applyRotations —— rotationDegrees 收角度（正确）
poseStack.mulPose(Axis.YP.rotationDegrees(180f - yaw));
poseStack.mulPose(Axis.XP.rotationDegrees(pitch));   // 上坡车头上扬（符号已按游戏内修正）
poseStack.mulPose(Axis.ZP.rotationDegrees(roll));    // 符号进游戏核对
```

## 4. 地形倾斜计算

4 个定位点 = 车辆位置 + (轮轴偏移按 yaw 旋转)。轮轴偏移由模型 pivot 换算：

```
MODEL_SCALE = 5/68        （模型 z 幅 ~68 单位渲染 ~5 格，用户实测）
WHEEL_HALF_X = 18.32 × S   （半轮距）
WHEELBASE    = 63 × S      （前轴 z=-30.2 → 后轴 z=32.8）
TRACK        = 2 × WHEEL_HALF_X
```

4 点（本地坐标，+z = 车头方向）：`(±WHEEL_HALF_X, ±WHEELBASE/2)`（前 +z / 后 -z）。

```
pitch = clamp(atan2(前轮均值高 − 后轮均值高, WHEELBASE), ±45°)   # 正 = 车头上扬
roll  = clamp(atan2(左轮均值高 − 右轮均值高, TRACK),    ±45°)   # 正 = 左侧抬高
```

指数平滑：`current += (target − current) × min(1, TILT_RATE·DT)`。射线：从定位点上方 2 格向下 8 格（`level.clip` COLLIDER）；无命中视为极低 → 倾斜到极限。

### 4.1 G 力倾斜（10°/g，叠加在地形倾斜上）

```
G 力：
  侧向 G  latG = speed × yawRate / g    （带方向：左转负、右转正）→ 转向侧倾 roll
  纵向 G  longG = Δspeed / DT / g       （加速正=蹲、刹车负=点头）→ 加减速俯仰 pitch
倾斜：
  gPitch = 10° × longG
  gRoll  = 10° × latG × (motorcycle center of gravity ? -1 : 1)
总倾斜 = 地形倾斜 + G 力倾斜（钳制 ±45°）
```

- 驾驶者端用本地预测的 G 值；远程/停放用同步的 `LAT_G`/`LONG_G`。
- `6°/g`：1g 侧向 → 侧倾 6°，刹车 -0.8g → 点头 -4.8°。
- **`motorcycle center of gravity: true`**（高重心两轮车）：只把 **G 力侧倾**反向，让车**压弯**而不是像汽车那样向外侧倾；地形侧倾仍按地面走。车手座椅/相机和 OBB 都读同一个 `visualRoll`，所以整台车一起反向。
- **视角的左右倾斜符号**：模型用 `Z(+visualRoll)`，而 `Camera.setRotation` 的 quaternion 是 `rotationYXZ(..., -roll)`；所以相机 roll 常量必须是**负**的（第一人称 `FP_TILT_ROLL = -0.5`、第三人称 `TP_TILT_ROLL = -0.25`），否则视角会和车身往反方向倾斜。第一人称取一半、第三人称取四分之一，是为了避免转头时世界摆动过大。

## 5. 可调参数汇总（当前值）

| 参数 | 当前值 | 说明 |
| --- | --- | --- |
| `MODEL_SCALE` | 5/68 | 模型单位 → 格（用户实测车长 5 格） |
| `WHEEL_RADIUS` | 0.7 格 | 有效滚动半径（大→慢；用户反馈 0.5 偏快，调大，按外观可调） |

> ⚠️ **`WHEEL_RADIUS`（0.7）与配件数据里的 `"wheel radius"`（默认 0.35）是两个不同的东西**，别混：
> - 本表的 `WHEEL_RADIUS` 是 **Java 里的视觉常量**（`VehicleWheelEntity` 顶部），只决定**轮子贴图转多快**，不影响任何物理；
> - 轮胎配件 JSON 里的 `"wheel radius"` 是**物理量**（米），参与齿比：车轮转速 × 半径 = 车速，所以改它会改变**极速**（[powertrain.md](powertrain.md) §2.7）。
| `STEER_MAX` | ≈30° | 前轮满舵角 = `atan(WHEELBASE/TURN_RADIUS)` ≈ 30°（由转弯半径 8 与轮距 4.63 推导） |
| `STEER_SMOOTH_RATE` | 8 /s | 前轮转角跟随速率 |
| `TILT_RATE` | 4 /s | 车身倾斜平滑速率 |
| `TILT_DEG_PER_G` | 6°/g | G 力倾斜比例（用户调小：10→6） |
| `MAX_TILT` | ±45° | pitch/roll 钳制 |

## 6. 待进游戏校准

1. **自转速度**：行驶时轮胎应跟车速匹配——若仍偏快/偏慢，调 `WHEEL_RADIUS`（大 → 慢，小 → 快）。
2. **自转方向**：前进时轮子应向前滚（`setRotX` 正负号）。
3. **倾斜符号**：上坡车头应上扬（`+pitch`）；左右侧倾方向若反则改 `roll` 符号。

## 7. 已知限制

- **前轮转向视觉偏弱**：模型前轮是「竖鼓」（纹路绕 **Y** 成环），绕 **Y** 转向接近「自转」观感；已通过调小 `STEER_MAX`（10°）缓解。若仍不理想可继续调小，或改模型让转向更明显（前轮改垂直圆盘 / 加转向 pivot 骨）。
- **倾斜纯视觉**：碰撞箱保持水平，陡坡上轮子可能不贴地。
- **轮子自转是整体旋转**：刹车盘等随轮子一起转。
- **远程观众**依赖同步 `SPEED`（每 tick 更新，网络延迟下略滞后）。

## 8. 受伤镜头「踢」的部分刻插值（一个通用陷阱）

受伤时司机镜头会按随机方向甩出再回正（sin 曲线，`KICK_TOTAL_TICKS = 16` tick = 0.8 s，8 tick 出 + 8 tick 回），峰值 yaw/pitch/roll = ±30°/±20°/±15° 乘伤害缩放 `min(1, 伤害/15)`。

**它曾经卡顿，根因是漏了部分刻插值**：

| | |
| --- | --- |
| `kickTicks` 由 `updateVisualState()` 每 **tick** 递增 | **20 Hz** |
| `getKickOffsetYaw/Pitch/Roll()` 由 `ViewportEvent.ComputeCameraAngles` 每 **帧**读取 | 30–144+ FPS |

于是相机被一串**按 20 Hz 阶梯**的离散值驱动，而画面其余部分每帧都在平滑更新 —— 高刷新率下这个反差反而**更明显**（每帧位移更小、阶梯不变）。

**实测**（`tools/KickProbe.java`，yaw 峰值 30°）：

| 帧率 | 旧：最大帧间跳变 | 旧：完全不动的帧 | 新：最大帧间跳变 | 新：不动的帧 |
| --- | --- | --- | --- | --- |
| 30 fps | 5.85° | 36% | 3.92° | 4% |
| 60 fps | **5.85°** | **67%** | **1.96°** | **0%** |
| 144 fps | **5.85°** | **86%** | **0.82°** | **0%** |

峰值处包络变化率 117.8 °/s：一个 **tick**（50 ms）走 5.89°，一个 **帧**（60 fps）只该走 1.96°。旧代码把 3 帧的量压在 1 帧里，再空转 2 帧，每秒 20 次 —— 这就是"卡顿"。

**修法**（与 `getPitch` / `getRoll` / `getWheelAngle` 同一套契约）：

- 新增 `prevKickTicks`，每 tick 在 `kickTicks++` 之前记下旧值；
- `getKickOffset*(double partialTick)` 用 `Mth.lerp(partialTick, prevKickTicks, kickTicks)` 求插值进度，再喂给 sin 包络；
- 结束判定同时看 `prevKickTicks` 与 `kickTicks`，否则**最后一 tick 会被截断**在上一 tick 的值（5.85°）而不是插值到 0；
- 结束判定必须看**独立的动画时钟**（`kickProgress`），**不能**看 `(kickTicks, prevKickTicks)` 这一对 ——
  这正是一个真实 bug 的来源：`prevKickTicks` 一旦 `kickTicks` 到达上限就**不再前进**（上限的定义就是如此），
  所以 `kickTicks >= TOTAL && prevKickTicks >= TOTAL` 这种守卫**永远不可能成立**。结果是踢动结束后每帧仍在算
  `sin(π × lerp(partialTick, 15, 16) / 16)`，形成一个 **5.85°（峰值的 19.5%）的永久残差**，随帧率与 tick 的拍频摆动 —— 即"受伤后屏幕一直抖动"。`kickProgress` 越过上限继续计数，才真正到达 TOTAL 并停住。进度另做 0…TOTAL 钳制，避免部分刻把它推过端点让正弦翻过去。
- 新一次受伤重启踢动时（`kickTicks = 0`）**必须同时把 `prevKickTicks` 归零**，否则下一帧会从旧进度**倒着扫回**峰值；
- **刻意不提供无参重载**。名字 `getKickOffsetYaw()` 完全看不出它是阶梯值，留着它就等于留着再次踩坑的机会；要求必须传部分刻，这个错误就不可能"顺手"犯出来。

> **实测**（`tools/KickSettleProbe.java`）：受伤后 60 秒、18001 帧采样 ——
> 旧：偏移在 **+0.000 … +5.853°** 之间摆动（永不停止）；新：**恒为 0**。
> 而动画本身（16 tick，0→峰→0，逐 tick 数值）两者**完全一致**，修复只改变结束之后。

> **通用教训**：任何"每 tick 递增的状态 + 每帧读取的消费方"都必须插值。本项目里 `getPitch` / `getRoll` / `getWheelAngle` / `getSteerAngle` 都已经这样做了，踢动是漏掉的一个。`ComputeCameraAngles` 的 `getPartialTick()` 返回 **double**（不是 `DeltaTracker`，也别写成 `(float)` 强转 —— 那是有损转换，直接编译报错）。
