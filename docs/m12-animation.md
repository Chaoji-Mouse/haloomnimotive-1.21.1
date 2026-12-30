# M12 载具动画（S1-2：轮子自转 / 车身倾斜）

> 本文档描述 M12 的**客户端模型动画**（纯视觉，不影响物理）。物理见 [new-physics.md](new-physics.md)（`physics.md` 已归档）。数值与公式可调；标注「可调」的参数是当前实现值。
>
> **炮塔 / 武器的动画不再走本文件的硬编码约定**：哪些 clip 对应 idle/fire/reload、模型跟不跟随瞄准轴，
> 全部由配件的 `animation info` 字段决定，见 [animation-info.md](animation-info.md)。本文件 §2.1 以下的
> 车轮/车身程序化动画仍然有效（那些是物理读数驱动的，不是 clip）。

## 1. 目标与状态

| # | 效果 | 状态 | 说明 |
| --- | --- | --- | --- |
| 1 | **4 个轮胎随速度自转** | ✅ | 自转角 = 行驶距离 / 轮胎半径；速度越高转越快，停车停转 |
| 2 | **前轮随转向输入有角度** | ✅ | A/D 时前轮转向到 ±10°（满舵），松手平滑回正（角度可调） |
| 3 | **车辆随地形 + G 力倾斜** | ✅ | 地形：4 个轮胎定位点向下射线取地形高 → pitch/roll；G 力：侧向 G 转向侧倾、纵向 G 加减速俯仰（**6°/g**，数据字段 `roll.angle per g`） |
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
- **抱死轮停转**（2026-12-29）：`handbrake` 或脚刹抱死（无电子设备底盘的 `brakeLockActive`）时 `wheelAngle` 冻结——抱死的轮子在地上滑，不再滚动（顺带修正了此前手刹滑移时轮子照转）。本地驾驶端读数：远程观众没有该状态，轮子照转；胎烟由服务端生成，与 `wheelSpin` 同限制。
- **地形倾斜**：`updateVisualTilt()` — 4 条向下射线取地形高 → 前/后均值差算 pitch、左/右均值差算 roll → 指数平滑。
  **只往上抬**：探测点地面高于车体 → 抬起那一端；低于车体 → 按车体自身高度算（不会往坑里折下去）；
  只有该探测点**下方没有方块**（悬崖/洞）时那一端才向下掉，且**不限角度**。
  **不钳制**：倾角可以一路涨上去，车身只是倾斜，不会翻车（§4.2）。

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

## 4. 车身姿态（地形跟随 + 翻滚）

> **2026-12-27 姿态惯性系统**：本节第 4 项的 `TILT_RATE` 直接跟随、空中按角度产生 `TAKEOFF_SPIN_*`、落地 `LANDING_TICKS`+`BOUNCE_*` 已被替换/删除。当前姿态是 角位移+角速度 的临界阻尼角弹簧（ωn=8, ζ=1；360°/s 帽），地形+G 是目标，NORMAL 有探针需上抬时当 tick 瞬时对齐目标（不等弹簧），向下仍弹簧；空中只保角速度；落地若为NORMAL且fallSpeed≥1.0 m/s，接下来1.8s内地面弹簧改用ζ=.35欠阻尼（悬挂惯性晃动，期间暂缓瞬时上抬，之后回ζ1）；探测点悬空时（ground=NaN 或角点比自身地面高> TILT_SUPPORT_DROP=0.45 的低地面）且本tick无任何地形抬高目标时，该点按竖直 g=10 匀加速下落（雅可比力臂下限0.02 → α≤500°/s²，方向=下降梯度，不经过弹簧）；**地形适配只向上抬、不向下吸**：所有非 NaN 探针目标不得低于当前角点（`want=max(want,w.y)`）；并且只有原版碰撞箱 `onGround()` 时才能上抬（悬空时 `want=当前角点高度`，零残差）；NaN 与 gap>0.45 的低地面悬空点都仍按 g=10 匀加速下落（非NaN want仍只抬不吸）；只要有抬高目标（onGround && want>当前角点）就绝不让 g-fall 接管，仍走地形弹簧；NORMAL有上抬目标时当tick直接瞬时对齐目标（不再等弹簧）；详见 [new-physics.md §3.6](new-physics.md)。以下 4.x 文字中涉及这些旧 step/回弹常量的部分仅作几何/历史参考。

车壳是一个**长方体**：底面四角 = `roll.locators` 的 4 个定位点（也是轮胎接地点），向上 `roll.height`。
8 个顶点每 tick 按当前 (pitch, roll) 转到世界坐标，然后：

1. **检测面**：从重心（`roll.mass center`）往下画一条竖线，看它从长方体的哪个面穿出去
   （凸体：六个面的平面求交，取最小的正交点，不需要判断交点是否在面内）。那个面就是检测面，
   它的 4 个顶点是**激活监测点**。
2. **探测**：4 个激活顶点各打一条竖直射线（从顶点上方 2.5 格向下 8 格，`level.clip` COLLIDER），
   由此定出"这个角应该落在哪"：
   ```
   完全没有方块             → 顶点高度 − 24          （悬空：把那个角拽下去，车朝它翻）
   地面比车底基准低 > 0.45  → 地面实际高度            （踩空/陡坡：贴着那块地）
   其他（低 ≤0.45）         → max(地面, 车底基准)      （只许被抬起，不被拉进浅坑）
   ```
   车底基准 = 实体 Y，**不是顶点自己的高度**——用顶点自己的高度会让"已经被抬起一点点的车"变成
   自己拟合的不动点，卡在半路不翻。
3. **拟合**：解 (pitch, roll) 让这 4 个顶点的世界高度最接近上面的目标（2 未知 / 4 方程的高斯-牛顿）。
   ⚠️ 纯 GN + 硬钳步长在陡坡上会来回振荡把车卡在半路，所以每步带**线搜索**（不降就减半）。
4. **跟随**：`target − current` 按 `TILT_RATE` 平滑，且每 tick 最多 `ROLL_MAX_STEP = 6°`；
   **角度完全不钳制**——目标超过平衡角就一直转过去。
5. **钉住接触棱**：姿态转完后，把"转之前贴地的那几个顶点"（取质心）沿水平方向平移回原位。这就是
   **翻滚产生的位移**：车壳绕自己的棱滚过去、会走，而不是原地转，也不会陷进地形里。⚠️ 必须取**接触带
   质心**——一次滚转前后两个顶点同样低，取单个"最低顶点"会在数值误差里每 tick 换一个，车壳就会来回平移
   几厘米（实测到的翻滚抽搐）。
6. **落地**：转完姿态后**再按新姿态重算一遍**8 个顶点并调整实体 Y，让最深顶点正好贴地（±0.6 格内才做，
   明显在半空就交给重力）。⚠️ 这一步必须排在姿态**之后**：只按旧姿态抬的话，每个 tick 停下时车壳比地面
   低 0.14 格（6° × 1.3 格半径），下一 tick 再被抬出来 —— 整整一段翻滚都在规律地"磕"地。

- **"有没有方块"看的是"够不够得着"**：`TILT_SUPPORT_DROP = 0.45` 格。一个 1 格深的洞底部仍然是地面，
  用"射线有没有命中"当判据会得出"任何坑都有支撑、永远不倾斜"（实测到的 bug）。
- 物理用的 `terrainPitch` / `terrainRoll` 仍是**原始坡度**（只在检测面 = 底面时测），否则下坡没有重力加速。
- **腾空（起跳翻滚惯性）**：空中不打射线、不拟合，而是**在离地的那一 tick 把姿态换算成角速度**，
  之后按这个角速度匀速转：
  ```
  夹角 = 世界竖直方向 与 当前检测面外法线 的夹角（度；满电平地 = 0）
  ω    = clamp(夹角 × TAKEOFF_SPIN_GAIN(2), 0, TAKEOFF_SPIN_MAX(90))   // °/s
  方向 = 车体自己的倾斜方向（pitch/roll 按比例分），所以**翘头 → 后空翻、低头 → 前空翻、侧倾 → 横滚**
  ```
  例（数值探针，滞空 1.5 s）：翘头 20° → 40°/s → 转 60°；翘头 40° → 80°/s → 转 120°；
  侧倾 40° → 同样 120°；`|倾斜| < 1°` 不转（平跳不翻）。
  - 检测面是"最朝下的那个面"，所以在**正常（没翻）状态**下它就是底面，夹角 = 车身相对水平的总倾斜；
    一旦绕过平衡角检测面会换到侧面、夹角回落（例：侧倾 90° 时侧面法线正对下方 → 夹角 0°）——
    但那时车已经是 ROLL_OVER 状态，走的是翻滚那套速率，不经过这里。
  - 这同时是老版本"空中抽搐"的解药：当时空中还在按脚下的地面拟合、再钳 ±45°。
  - ⚠️ 副作用：坡上小跳也会翻一点点（20° 坡上跳 0.3 s ≈ 多转 24°），落地后由地形拟合拉回。
- **落地悬挂惯性（2026-12-28 重加；旧 LANDING_TICKS/BOUNCE_* 仍已删除）**：落到地面前一帧 airborne=true；`onLanded(impactSpeed)` 在真实落地上升沿且 `rollMode==NORMAL`、冲击速≥`LANDING_SUSPENSION_MIN_IMPACT=1.0 m/s` 时启动 `landingSuspensionTicks=36`（1.8s）。窗口内 `integrateAttitudeSpring` 阻尼比 ζ=0.35（ωn8；旧临界ζ1），空中保留的 pitch/roll 角速度/与地形目标的差都会自然过冲 1–2 次并衰减（过冲30.9%，1s约6%，1.8s约0.65%）；期间 NORMAL `anyRaiseTarget` 的瞬时对齐暂缓，让弹簧真正晃动。窗口结束恢复ζ1/瞬时对齐，不留常驻抖动。若落地时是 ROLL_OVER 或冲击过小（<1m/s），不启动该窗口，仍用翻滚律/正常处理。
  - **上下悬挂（2026-12-28 用户：给悬挂添加上下的晃动）**：同一窗口叠加纯视觉垂直偏移 `suspensionOffsetY`：落地给向下速度 `clamp(0.10·impact,0.15,1.0)` blocks/s（落速5→.50、10→1.0），ω=10rad/s、ζ=.28 的垂直振子（4 substeps/20Hz），约0.65s周期；例如10m/s落地先压约6.4cm、回弹约2.6cm，1.8s内衰减归零。偏移只加在模型渲染（applyRotations 的 yaw/pitch/roll 之前）、实体第一/三人称相机锚点、座位相机/灯光原点；碰撞/物理OBB仍用getY()。窗口/ROLL_NORMAL外归零。

### 4.1 G 力倾斜（6°/g，叠加在地形倾斜上）

```
G 力：
  侧向 G  latG = speed × yawRate / g    （带方向：左转负、右转正）→ 转向侧倾 roll
  纵向 G  longG = Δspeed / DT / g       （加速正=蹲、刹车负=点头）→ 加减速俯仰 pitch
倾斜：
  gPitch = 6° × longG
  gRoll  = 6° × latG × (motorcycle center of gravity ? -1 : 1)
总倾斜 = 地形拟合 + G 力倾斜（**不钳制**；翻了就进 §4.2 的翻车状态）
```

- 驾驶者端用本地预测的 G 值；远程/停放用同步的 `LAT_G`/`LONG_G`。
- 比例来自底盘的 `"roll": {"angle per g": 6}`（缺省 6），再乘 `REF_MASS(3000) / 车重`：1g 侧向 → 侧倾约 6°，刹车 -0.8g → 点头约 -4.8°。m12 总重≈2865 kg，实际约 6.3°/g。
- **`motorcycle center of gravity: true`**（高重心两轮车）：只把 **G 力侧倾**反向，让车**压弯**而不是像汽车那样向外侧倾；地形侧倾仍按地面走。车手座椅/相机和 OBB 都读同一个 `visualRoll`，所以整台车一起反向。
- **视角的左右倾斜符号**：模型用 `Z(+visualRoll)`，而 `Camera.setRotation` 的 quaternion 是 `rotationYXZ(..., -roll)`；所以相机 roll 常量必须是**负**的（第一人称 `FP_TILT_ROLL = -0.5`、第三人称 `TP_TILT_ROLL = -0.25`），否则视角会和车身往反方向倾斜。第一人称取一半、第三人称取四分之一，是为了避免转头时世界摆动过大。

### 4.2 翻车（rolled over）

检测面一旦**不是底面**（4 个激活点里出现了"抬高的"顶点，即重心垂线已经出了底面）→ 进**翻车状态**：

- 转向 / 驱动 / 刹车全部失效，车壳按 `ROLL_SLIDE_FRICTION = 6 m/s²` 刮地减速（保留惯性，能被撞动）；
  **但发动机不会熄火**：轮子使不上力 = 无载荷，所以给油是**空转**——转速表、排气声、涡轮跟着油门上，
  只是不产生任何推力（和腾空同一条路径，见 [powertrain.md](powertrain.md) §1.4）。手刹按住仍然切断油门；
- **摩擦力翻滚（2026-12-28 统一律；最新：接触面摩擦×支点×重心杠杆）**：翻车壳的滚动驱动在所有速度连续存在：
  `mix=clamp(speed/ROLL_TUMBLE_MIN_SPEED=1,0,1)`；`contactMix=mix×rollingStrengthAlongVelocity`；弹簧权重`1−contactMix`、接触伺服率`grip=5+(20−5)·contactMix` s⁻¹。
  方向物理：`ω_dir=up×v`（纯滚动轴）投影到实际 pitch 轴 `Ry(yaw)e_x` / roll 轴 `Ry(yaw)Rx(-pitch)e_z`；`tumbleRateP/R = rate·proj·signedStrength`，只有面内切向分量驱动翻面，自旋分量只滑。
  **强度**：对当前贴地 face，`hCG`=重心到该面高度，`lever`=重心垂线到该方向支点棱的水平距离（`n=up×a`，+rate 支点在 max n·corner，−rate 在 min）；`strength=clamp(μ·hCG/lever,0,1)`（μ=.2）。随姿态/角度/重心坐标变化，无经验指数。m12 例：roof pitch .624/roll 1.0；front→wheels pitch+ **1.0**、front→roof 1.0；right side→roof roll+.596、side→wheels roll− **1.0**；bottom仅.017/.030。所以车头/车身立起来（CG靠近轮侧支点）时摩擦可把它翻回去，不再被旧 .114 固定指数卡死；向车顶/远端棱翻仍需 friction>gravity回正。
  speed≥1且 strength1→20/s rolling servo；speed0→ωn8临界拟合弹簧（或gfall）+5/s粘性朝0；中间连续。
  - **滚阻**：非轮面且rollingStrength>0时，速度额外减 `ROLL_TUMBLE_ROLLING_RESISTANCE=1.2 m/s² × rollingStrengthAlongVelocity`
    （与μ=.2的1.96叠加）；例如 m12 roof→side 1→+1.2，side→roof .596→+.715，side→wheels1→+1.2，front→roof1→+1.2。
  - **探测点物理保留**：ROLL_OVER speed<1时若 falling（NaN或gap>.45）、非三点hold/无raise，仍走g-fall（权重1−contactMix），
    否则ωn8拟合弹簧；两者都叠加5/s粘性朝0。若仍满足 `updateRollMode` 底面+低速3tick交还NORMAL；否则留在翻倒姿态，需油门回正/右键winch。
  - 翻滚期间**检测面会转到"底面朝下"的姿势**，所以状态机加了"还在跑就不退出翻车"的守卫，否则它会
    每转一圈"恢复"三次、把控制和翻滚都切断；
  - **翻车状态不能爬坡**：`maxUpStep()` 在翻车时返回 **0**。没有轮子就没有爬升能力，车壳只是一块刮地的
    壳——否则滑行时 `move()` 会把它一级一级抬上路沿和斜坡（摩擦翻滚的"钉接触棱"用的也是同一个 `move`）。
    同理 `airborneClimbLift` 的 `maxUpStep() > 0` 守卫也一并失效，空中不会再去"找台阶上"；
- **砸方块、吃撞击伤害**都关掉；
- **相机不再跟着车身倾斜**（`getCameraPitch/Roll` 归 0；机位仍然跟着车走）；
- **翻滚时的扶正力矩 —— 2026-12-23 移除；2026-12-27 起仅“司机油门 + 四个侧面”恢复**：无油门时统一翻滚律（见上）只由速度和接触粘性决定，停下即停不会自己站起来；若探测面是前/右/后/左四个侧面之一、引擎运行且司机按住油门，仍用油门回正弹簧（目标0，速度衰减factor）接管并切回 NORMAL。车顶面（倒扣）不触发；右键1.5s winch 对任意翻面仍可用，下坡仍可自然滚下。详见 [new-physics.md](new-physics.md) §3.3/§3.6。
- **不踢人**（2026-11-16 移除）：原来"贴地 + 慢速满 1 秒弹人"那一整套（`ROLL_EJECT_TICKS` /
  `ROLL_EJECT_UNDER_KMH` / `rollGroundTicks` / `hullSupported`）已删除，乘员一直留在车里，
  直到回正（右键，或四个侧面时按住油门；见 [new-physics.md](new-physics.md) §3.3）或载具被摧毁（§3.2）；
- 右键 → **1.5 秒回正**（`ROLL_RIGHT_TICKS = 30`，smoothstep 从当前姿态转到 0）。回正是**原地转正**：
  不做翻滚那套"钉接触棱"的水平位移，只有竖直方向按最深顶点贴合地面（所以车会从侧躺的高度落回轮子高度，
  但**水平不挪窝**）；开始回正时速度直接清零，残余惯性不会把车带着滑走；
- **右键的判据是"当场算的检测面"，不是状态机**（`hullFlipped()`）：只要**检测面 ≠ 底面**就必须回正、
  绝不接手，**正好把滞回/腾空的空窗补掉**。原因：状态进入 `ROLL_OVER` 需要连续 `ROLL_MODE_HYST = 3` tick，
  腾空时 `updateRollMode` 根本不跑（`updateVisualTilt` 提前 return），远程副本又比服务端晚一个来回——
  这几拍里 `rollMode` 还是 NORMAL，右键就会**直接上车**（"载具在某些角度会直接上车"）。
  现在 `hullFlipped()` 用和射线同一套 8 个顶点 + 重心现算，还额外对**空中**的翻壳只吞掉点击、
  不启动回正（`startRighting` 会把速度清零，会毁掉飞行）。
- 翻车中和回正中都**不能上车**（`canAddPassenger` 用同一个 `hullFlipped()` 再挡一次，右键只会触发回正）；
- 状态翻转带 2 tick 滞回，避免正好停在平衡角上抖动；状态与姿态存 NBT，重进世界车还躺着；
- **整圈翻滚后的角度归一**：滚了整整一圈又"正好回正"时，状态里的 `roll` 会是 ≈360°。模型、座位、OBB
  都是周期量（360 ≡ 0），但**相机倾斜不是**——它按 0.5（第一人称）/ 0.25（第三人称）缩放角度，
  360° 会变成 180° 的画面滚转，也就是视角整个翻过来。所以回正后把角度折进 (-180, 180]
  （`normaliseAttitude`，`prev` 一起折，避免渲染插值扫一整圈），`getCameraPitch/Roll` 另外再包一层
  `wrapDegrees` 兜底；轮距补偿用的 `visualPitch - terrainPitch` 也因此恢复正常；
- **"正着但朝向反了"也要折**：`(pitch 180, roll 180)` = `X(180)Z(180)` 是**绕竖直轴转 180°** ——
  底面仍然朝下（所以检测面 = 底面、状态判成"已回正"），但整个车壳**朝向反过来**、相机 pitch 也是 180
  （视角朝后看）。这个姿态**不是** (0, 0) 的另一种写法，光靠取模永远修不掉，所以 `normaliseAttitude`
  在"两个角都超过 90°"时把它们**各折 180°**到朝前的等价姿态（车壳的**倾斜量不变**，只把朝向扳回来）；
  只在 `rollMode == NORMAL` 时折——侧躺/翻面时同样的角度含义完全不同（那时是侧翻/倒扣的姿态）。
- 状态同步走已有的 `WEAPON_SELECTION` 复合标签（`hull mode` / `hull pitch` / `hull roll`），翻车中每
  5 tick 重发一次；远程副本直接读它，驾驶者本地预测。
- **车壳姿态的"所有权"（2026-11-22 修"下车后错位"）**：姿态和**位置**一样，**驾驶者的客户端拥有**，
  服务端镜像：`VehicleHullStatePayload`（客户端 → 服务端，翻车中每 tick 发一次 + **松开控制权的那一 tick
  再发一次终帧**），服务端 `acceptDriverHullState()` 收到后直接采用该姿态与状态、并**跳过自己那套地形拟合**
  （`hullMirrorTicks`，3 tick 余量），只保留"把车壳摆到地面上"。原因：车壳两侧各跑一套拟合，翻滚的角速度直接
  来自**预测速度**，两侧必然会漂开；以前没人发现，直到**下车**——下车后客户端不再拥有姿态，只能读服务端同步
  标签的那份 → 车壳当场换成另一副姿态（"翻车之后下车载具会错位"）。现在两侧在翻滚期间是同一份数据，
  下车时服务端手里已经是玩家看到的那一帧，交接没有任何要"对账"的东西。
  - 只有**该车自己的驾驶者**能发言（`getControllingPassenger() == sender`），且**回正中不接受**（扶正是服务端
    行为，姿态不谈判）；它只是让两个副本一致，不新增任何权限（车身预测本来就在客户端）。
  - 镜像来的姿态一旦和上次发布会差超过 `ROLL_PUBLISH_STEP = 4°` 就立刻重发标签（`updateRollTimers` 静止时
    是 5 tick 一次，翻滚会在这段时间里转过 >8°，旁观副本就会"吸附"）。

**滚下坡**：陡坡上 4 个点都有支撑时先按坡度倾斜；一旦倾斜超过平衡角（m12 侧面 ≈ 51.3°），检测面变成
侧面、重心落到支撑面外 → 侧面的"空中两个角"会被拽下去，车壳继续滚，直到侧面贴住地面。60° 坡上它
会一路滚下去（数值探针：4 秒滚出约 6 格、转过 200° 以上）。

> `roll.center` 仍然解析，但**不产生可见效果**：车壳被钉在接触棱上滚（上面的第 5 条），所以实际转轴
> 就是那条棱。想让车壳绕内部某个点原地转，把第 5 条"钉住接触棱"去掉即可。

### 4.3 座位视角（`vision`）

座位数据里的 `"vision": { "default": "TP"|"FP", "smooth time": 秒 }`（见 [m12datasample.md](m12datasample.md)）：

- **上车**：切到该座位的 `default`（`TP` = 第三人称背面，`FP` = 第一人称）；**下车**（含翻车被弹出）
  切回**上车前**的视角。换座位（X）时按新座位重新套用。座位没写 `vision` → 不动玩家视角。
- **平滑**：相机 **TYPE 立即切换**（否则角色模型的显隐会晚一帧），`smooth time` 由 **Camera Mixin**
  每帧把相机位置从旧视角的机位插值到新视角的机位；两个视角的朝向相同（都是玩家的视线），所以效果就是
  "推近 / 拉远"。起点取**上一帧相机实际所在的位置**（`noteCameraPose`），所以从地面走进车里、从车里
  下车都不会有跳变。
  - **不只视角类型变化时才滑**（2026-11-22 修）：m12 的**所有**座位 `vision.default` 都是 `TP`，站在地上
    已经是第三人称时，原逻辑看到"类型没变"就**根本不启动滑行**，于是除了有 `advanced third-person offset`
    的驾驶座（它还有一圈额外的机位要追），其它座位都是**瞬间跳过去**的。现在每次上车 / 换座都会
    `startBlend`（滑行的两端重合时等于没动）。
  - **没有 `advanced third-person offset` 的座位也要滑**：这类座位（m12 的乘客座全部如此）没有自己的追尾
    锚点，`CameraMixin` 原本直接 `return`，连滑行都跳过。现在目标改成**原版这一帧算出来的追尾机位**
    （`this.position`），照样从旧机位插值过去，所以乘客座的上车/换座同样是平滑的。
- **手动 F5 仍然允许**：骑乘中按 F5 会取消正在进行的平滑，模组不会每帧抢回视角（只在上下车/换座时动作）。
- 第一人称的眼睛位置仍是座位锚点（`advanced first-person` / 炮塔 `view`），第三人称仍是
  `advanced third-person offset` 的 anchor + distance。

### 4.4 自选座位（准心标记 + 强制换座）

上车不再是"随便塞进第一个空座"：玩家**用准心挑座位**。

**屏幕标记**（`entity/client/SeatMarkers`，屏幕空间 HUD 层）：

| 状态 | 贴图 | 条件 |
| --- | --- | --- |
| 可选 | `textures/hud/mark_down.png` | 座位锚点距玩家**眼睛 ≤ 3 格**（`SEAT_REACH`，原版实体交互距离） |
| 选中 | `textures/hud/mark_up.png` | 所有被标记座位里**离准心最近**的那一个 |
| 已占用 | 上面两张都**染红** | 该座位已有车主（`isSeatOccupied`） |

- 标记画在座位锚点的**世界坐标**上（`seatAnchorWorld`：车壳倾斜 + −yaw + 插值位置，与乘客挂点同一套变换），
  每帧投影到屏幕；相机背后的点直接跳过。只对**有物理、没报废、没翻车**的车生效，玩家自己骑在车上或按着
  潜行（Shift）时不画。
- "离准心最近"用的是**视线与座位方向的夹角**（`pickSeatNearCrosshair`）：屏幕上离中心的距离 ∝ tan(夹角)，
  所以排序与屏幕距离一致，而且**服务端也算得出来**（它没有相机）。客户端拿它决定哪张是 `mark_up`，
  服务端拿它决定右键坐哪个座位 —— 同一个函数，不会出现"标了 A 却坐进 B"。

**右键**（`VehicleWheelEntity.interact`）：

- 点中的车**没有任何一个座位被点亮**（全在 3 格外）→ **不上车**（`PASS`），只有潜行 GUI / 车钥匙 / 回正
  那几个既有分支照旧；
- 点亮的是**空座** → 直接坐进去（`seatPlayer`：`startRiding` 后把座位绑定改到那一格，否则
  `addPassenger` 会绑到"最低空位"）；
- 点亮的是**有人**的座位 → **强制换座**（`swapSeat`）：
  1. 座位上的人吃**一次真实近战伤害**（`clicker.attack(victim)`：手持武器、附魔、暴击、攻速蓄力、击退全都算）；
  2. 座位易主（`setSeatBinding` 把点的人写成车主，被赶的人**保留为同一个座位的"临时条目"**）；
  3. 两个人**同时**跑动画：被赶的人播 `get out`、点的人播 `get in`。因为两人**都还绑在这个座位上**，
     行进中的载具会**带着两个人一起走**，动画结束才真正下车；
  4. 被赶的人在自己客户端的 `get out` 最后一帧发 `DismountVehiclePayload`，服务端才把他摘下来
     （`RiderAnimations` 现在会检测 `isBeingEjected` 并自己起这段动画），座位随即归点的人独占。

**座位绑定格式**（`SEATS`，同步标签）：`"<车主UUID>[;<临时UUID>...]"`。第一个是车主（控制 / 开火 / 红色标记
按"有没有值"判），后面的都是"正在被赶下车、但还挂在车上的乘客"。`seatIndexOf` 对两种都返回座位号，所以
`getPassengerAttachmentPoint` 把被赶的人画在**同一格座位**上；`passengerAt`（占位 / 换座 / 驾驶权）只看车主；
`hasFreeSeat()` 会为每个临时条目**多算一个容量**，这样"两人同时挂在一个座位上"的那一小段时间里
`canAddPassenger` 不会拒绝新车主的 `startRiding`（`swapSeatPending` 再兜一层，用于整辆车坐满时）。

> 车主是谁决定谁开车：被赶的人即使原本是驾驶员，座位一易主就立刻交权（引擎不会熄火，见
> [powertrain.md](powertrain.md) §1.2 —— 车上还有人，钥匙就还拧着）。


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
| `ROLL_MAX_STEP` | 6°/tick | 每 tick 姿态最多追多少度（翻起来不会一帧翻过去） |
| `ROLL_HANG_STEP` | 2°/tick | **正常状态**下某个探点悬空（悬崖/深谷边）时的姿态追随上限——挂着边缘时低头变慢，所以起跳翻滚不会因此变成前空翻 |
| `TAKEOFF_SPIN_GAIN` | 2 °/s per ° | 起跳翻滚：每 1° 夹角给多少 °/s |
| `TAKEOFF_SPIN_MAX` | 90 °/s | 起跳翻滚角速度上限（滞空 1.5 s 最多转 135°） |
| `TAKEOFF_SPIN_MIN_TILT` | 1° | 夹角小于它就不转（平跳不翻） |
| `ROLL_LAUNCH_DROP` | 2 格 | 探点的地面比车体基准低超过这个就算"没有地面支撑" |
| `BOUNCE_TICKS` | 10 tick（0.5 s） | 落地回弹时长 |
| `LANDING_TICKS` | 4 tick（0.2 s） | 落地快恢复时长（从落地姿态跑到拟合目标） |
| `BOUNCE_GAIN` | 0.35 | 回弹幅度 = 被跳过的修正量 × 这个比例 |
| `BOUNCE_MAX` / `BOUNCE_MIN` | 8° / 1.5° | 回弹幅度上限 / 低于这个修正量不回弹 |
| `ROLL_SLIDE_FRICTION` | 6 m/s² | 翻车时车壳刮地减速 |
| `ROLL_EJECT_TICKS` | 20（1 s） | "慢"累计多久把成员弹出去 |
| `ROLL_EJECT_UNDER_KMH` | 3 km/h | 判"慢"的阈值（水平速度 + 下落速度；空中不计时） |
| `ROLL_TUMBLE_MIN_SPEED` | 1 m/s | 低于它摩擦翻滚停止（交给地形拟合） |
| `ROLL_TUMBLE_GAIN` | 0.5 | 摩擦翻滚角速度 = 0.5 × 几何值 `v/r` |
| `ROLL_TUMBLE_MAX_RATE` | 60 °/s | 摩擦翻滚角速度上限 |
| `tumble strength` | 短轴1 / 长轴shortHalf/longHalf | 2026-12-28恢复：按roll locator的半宽/halfX、半长/halfZ；短边更易翻滚；乘在tumble目标角速度上（帽后）。旧CG公式未恢复 |
| `ROLL_RIGHT_TICKS` | 30（1.5 s） | 右键回正耗时（回正完成前不能上车） |
| `roll.angle per g` | 6°/g（缺省） | **底盘数据字段**：G 力倾斜比例（参考 REF_MASS），实际值 = 该值 × 3000/车重 |

## 6. 待进游戏校准

1. **自转速度**：行驶时轮胎应跟车速匹配——若仍偏快/偏慢，调 `WHEEL_RADIUS`（大 → 慢，小 → 快）。
2. **自转方向**：前进时轮子应向前滚（`setRotX` 正负号）。
3. **倾斜符号**：上坡车头应上扬（`+pitch`）；左右侧倾方向若反则改 `roll` 符号。

## 7. 已知限制

- **前轮转向视觉偏弱**：模型前轮是「竖鼓」（纹路绕 **Y** 成环），绕 **Y** 转向接近「自转」观感；已通过调小 `STEER_MAX`（10°）缓解。若仍不理想可继续调小，或改模型让转向更明显（前轮改垂直圆盘 / 加转向 pivot 骨）。
- **倾斜只动视觉，不动碰撞箱**：OBB 会跟着（`buildObbs` 收同一个姿态），但原版碰撞箱保持水平，陡坡上轮子可能不贴地。
- **翻车是"盒子上尺"的模型**：车壳按长方体算，没有真正的刚体动力学；`roll.center` 解析但不产生可见效果。
- **陡坡上会一路滚**：60° 实心坡上不会停在侧面，会一直滚下去（直到地形变缓）。翻车状态下没有"沿坡下滑"的力，坡太缓时它会停在侧面。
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
