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

- **`VehicleWheelModel.setCustomAnimations`**：每渲染帧调用（`handleAnimations` → `setCustomAnimations`，bytecode 确认）。用 `getBone(name)` → `GeoBone.setRotX/setRotY`——**注意：GeckoLib 期望弧度**（渲染走 `Axis.rotation()` 收弧度，动画加载用 `Math.toRadians` 转弧度；传角度会放大 57.3×，这是「转速过快 + 转向转圈」的根因，已修）。
  - **自转**：4 个轮毂骨 `wheelR0Turn` / `wheelL0Turn` / `wheelR1` / `wheelL1` 绕 **X**（车轴）滚动，传弧度（`getWheelAngle` 直接是弧度）。
  - **转向**：前两骨 `wheelR0Turn`/`wheelL0Turn` 绕 **Y**（左右同向 = 平行），满舵角 **`STEER_MAX = atan(WHEELBASE / TURN_RADIUS)` ≈ 30°**（自行车模型/Ackermann：前轮角 = atan(轮距/转弯半径)，与物理 8 格转弯半径一致），度→弧度（`Math.toRadians`）。
- **`VehicleWheelRenderer.applyRotations`**：yaw 之后叠加 pitch / roll（PoseStack 旋转）。
- **`VehicleWheelEntity`**：提供插值后的动画值（`getWheelAngle` / `getPitch` / `getRoll`，partialTick 插值）；同步 `SPEED` 给远程观众做轮子自转。

### 2.1 独立轮胎模型（wheel_offroad，S1-3 改装系统预留）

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
  gRoll  = 10° × latG
总倾斜 = 地形倾斜 + G 力倾斜（钳制 ±45°）
```

- 驾驶者端用本地预测的 G 值；远程/停放用同步的 `LAT_G`/`LONG_G`。
- `6°/g`：1g 侧向 → 侧倾 6°，刹车 -0.8g → 点头 -4.8°。

## 5. 可调参数汇总（当前值）

| 参数 | 当前值 | 说明 |
| --- | --- | --- |
| `MODEL_SCALE` | 5/68 | 模型单位 → 格（用户实测车长 5 格） |
| `WHEEL_RADIUS` | 0.7 格 | 有效滚动半径（大→慢；用户反馈 0.5 偏快，调大，按外观可调） |

> ⚠️ **`WHEEL_RADIUS`（0.7）与配件数据里的 `"wheel radius"`（默认 0.35）是两个不同的东西**，别混：
> - 本表的 `WHEEL_RADIUS` 是 **Java 里的视觉常量**（`VehicleWheelEntity` 顶部），只决定**轮子贴图转多快**，不影响任何物理；
> - 轮胎配件 JSON 里的 `"wheel radius"` 是**物理量**（米），参与齿比：车轮转速 × 半径 = 车速，所以改它会改变**极速**（[powertrain.md](powertrain.md) §2.5）。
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
