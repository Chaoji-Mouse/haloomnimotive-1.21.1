# Player Animator（玩家动画库）— 能力与接入笔记

> 依据：`libs/player-animation-lib-forge-2.0.4+1.21.1.jar` 本体（`javap` 逐个类核对），不是凭记忆。
> modid `playeranimator`、版本 `2.0.4+1.21.1`、`neoforge.mods.toml`（**NeoForge** 构建）、MC 范围 `[1.21, 1.21.2)`
> → 与我们的 1.21.1 / NeoForge 21.1 完全对得上。纯客户端动画库，服务端只负责同步你自己写。

## 1. 结论先说：**支持 JSON 动画**

```
资源包路径：assets/<namespace>/player_animations/<任意文件名>.json
注册键    ：ResourceLocation(<上面那个 namespace>, <JSON 里的动画名>)
            —— 不是文件名！名字取自 JSON 自己的 "name" / animations 的键
取用       ：PlayerAnimationRegistry.getAnimation(ResourceLocation)
```

注册表是一个**资源重载监听器**（`resourceLoaderCallback(ResourceManager)`，`listResources("player_animations", …)`），
所以丢进资源包、`/reload` 就能生效。扩展名决定用哪个解码器（`AnimationCodecs.getExtension` →
`AnimationCodecs.deserialize`），**同一个 `.json` 会被所有注册在 `json` 上的解码器依次尝试**：

| 解码器 | format name | 扩展名 | 说明 |
| --- | --- | --- | --- |
| `EmotecraftGsonCodec` | `emotecraft` | `.json` | Emotecraft / PlayerAnimator 自己的表情格式（`"emote": {...}`） |
| `LegacyGeckoJsonCodec` | `gecko_legacy` | `.json` | **GeckoLib 动画 JSON**（`"animations": {...}`），自动把骨骼名转成玩家部位 |

另外代码里还有 `player_animation`（**单数**，老路径）的兼容扫描，会打印警告让作者改用 `player_animations`。

## 2. 两种 JSON 方言

### 2.1 GeckoLib 风格（推荐：我们能直接复用 Blockbench/GeckoLib 的工作流）

```json
{
  "format_version": "1.8.0",
  "animations": {
    "m12_enter": {
      "loop": false,
      "animation_length": 1.0,
      "bones": {
        "body":      { "rotation": { "0.0": [0, 0, 0],   "0.5": [-10, 0, 0], "1.0": [0, 0, 0] } },
        "right_arm": { "rotation": { "0.0": [0, 0, 0],   "0.5": [-70, 0, 0], "1.0": [0, 0, 0] } },
        "left_leg":  { "rotation": { "0.0": [0, 0, 0],   "0.5": [-45, 0, 0] } }
      }
    }
  }
}
```

- 骨骼名会被 `GeckoLibSerializer.snake2Camel` 转成玩家部位：`head` / `body`（= torso）/ `right_arm` /
  `left_arm` / `right_leg` / `left_leg` / `right_item` / `left_item`。
- 支持 `rotation` / `position` / `scale` / `bend`（`readBoneBend`），角度是**度**。
- 动画名 = `animations` 里的键（所以上面注册键是 `haloomnimotive:m12_enter`）。

### 2.2 Emotecraft 风格

```json
{
  "emote": {
    "name": "m12_enter",
    "author": "you",
    "beginTick": 0,
    "endTick": 20,
    "isLoop": false,
    "returnTick": -1,
    "degrees": true,
    "moves": [
      { "rightArm": [ { "tick": 0, "rot": [0, 0, 0] }, { "tick": 10, "rot": [-70, 0, 0], "ease": "inOutSine" } ] },
      { "body":     [ { "tick": 0, "rot": [0, 0, 0] }, { "tick": 10, "bend": 20 } ] }
    ]
  }
}
```

- `moves` 是"部位 → 关键帧数组"；每帧可有 `tick` / `rot` / `pos` / `bend` / `ease`。
- 部位名同上但用驼峰：`head` / `body` / `torso` / `leftArm` / `rightArm` / `leftLeg` / `rightLeg` /
  `leftItem` / `rightItem`。

## 3. 代码侧 API（2.0.4 这一代）

```java
// 客户端初始化：给每个玩家注册一个"我的"动画层（factory 每玩家调用一次）
PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
        ResourceLocation.fromNamespaceAndPath("haloomnimotive", "player_layer"), 1000,
        player -> new ModifierLayer<>());

// 播放：拿到这一层，塞一个 KeyframeAnimationPlayer
KeyframeAnimation anim = (KeyframeAnimation) PlayerAnimationRegistry.getAnimation(rl("m12_enter"));
ModifierLayer<KeyframeAnimationPlayer> layer =
        (ModifierLayer<KeyframeAnimationPlayer>) PlayerAnimationAccess
                .getPlayerAssociatedData(player).get(LAYER_ID);
layer.setAnimation(new KeyframeAnimationPlayer(anim));
// 平滑切换 / 淡入淡出：
//   layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(5, Ease.INOUTSINE), player2);
// 停止：layer.setAnimation(null);
```

| 类 | 用途 |
| --- | --- |
| `PlayerAnimationRegistry` | JSON 动画注册表：`getAnimation` / `getAnimationOptional` / `getAnimations` / `getModAnimations` |
| `PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(id, priority, factory)` | 每个玩家建层（客户端启动时注册一次） |
| `PlayerAnimationAccess.getPlayerAssociatedData(AbstractClientPlayer)` | 取/放你那条层的动画实例（`get`/`set`） |
| `PlayerAnimationAccess.getPlayerAnimLayer(AbstractClientPlayer)` | 直接拿 `AnimationStack`，`addAnimLayer(int, IAnimation)` |
| `ModifierLayer<T>` | 可叠加修饰器（淡入淡出、速度、镜像、第一人称） |
| `KeyframeAnimationPlayer` | 播放器：`getTick` / `stop` / `setFirstPersonMode` / `setFirstPersonConfiguration` |
| `PlayerAnimationFrame` / `PlayerPart` | **代码构建**动画的基类（`pos`/`scale`/`rot`/`bend`），不想写 JSON 时用 |
| `AbstractFadeModifier` / `SpeedModifier` / `MirrorModifier` / `AdjustmentModifier` | 修饰器 |
| `BendHelper` / `IBendHelper` | 躯干弯曲（`bend` 通道） |

## 4. 限制（做"上车动画"前必须知道）

1. **只动玩家模型，不动实体**。`pos` 只是模型部件在玩家坐标系里的平移；玩家的世界坐标仍由
   `positionRider`（我们的座位系统）决定。所以"爬上车"如果要做**真实的位移**，得我们自己动玩家。
2. **纯客户端**。库没有"播放动画"的网络包（`NBSPacket` 只管 NBS 音乐），要联机所有人看到就得我们发
   自定义 payload（本项目已有 `VehicleImpactEventPayload` 之类的基础设施）。
3. **只有玩家部位**，没有载具骨骼概念；动画只能沿着玩家骨架播放。
4. 播放中玩家的姿态由动画**覆盖**原版走路/挥手等（层按 priority 叠加）。
5. 第一人称有独立配置（`FirstPersonMode` / `FirstPersonConfiguration`），可以隐藏手臂/物品等。

## 5. 本项目的接入状态（已实现）

1. **依赖**：jar 在 `libs/player-animation-lib-forge-2.0.4+1.21.1.jar`；`build.gradle`
   → `implementation files("libs/player-animation-lib-forge-${playeranimator_version}.jar")`
   （版本号在 `gradle.properties`）；`neoforge.mods.toml` → `playeranimator` **required**、`ordering="AFTER"`。
   dev 运行还需要把同一个 jar 放进 `run/mods/`（`run/` 已 gitignore）。
2. **数据**：座位里的 `"animation"` 块（`PlayerAnimationDef`），见下面的字段表。
3. **资源**：`file` 指向的 JSON 放在**我们自己的包资产**里（`assets/<namespace>/<path>`，走 `PackManager.readAsset`），
   不走 PlayerAnimator 的 `player_animations` 资源包路径 —— 这样它跟其它包资产同一套加载/热重载。
   两种方言都认（有 `"animations"` → GeckoLib，否则 → Emotecraft），文件名随便，**键是动画名**。
4. **播放**：`entity/client/RiderAnimations`（纯客户端）：每条玩家一个动画层，按状态机选 clip。

### 5.1 已实现的字段语义

| 字段 | 语义 | 实现要点 |
| --- | --- | --- |
| `file` | 动画 JSON 的资源位置 | 解析后按 **动画名** 建索引，缓存一份 |
| `get in` | 上车后播放的动画 | 客户端检测到"骑上这辆车"（含座位变化）就播一次；播完回 idle |
| `get out` | 下车动画，**播完才真正下车** | 长按 J 完成时**先不发送下车包**，改播该 clip；`RiderAnimations` 在 clip 结束（或 10 s 兜底）时才发 `DismountVehiclePayload` |
| `get in face` / `get out face` | 播这个动画时玩家**身体朝向**，以车头为前方 | `front`/`back`/`left`/`right` → 相对车体 yaw 的偏移 0 / 180 / −90 / +90，每 tick 锁 `setYRot`（`yRotO` 让渲染平滑转过去） |
| `idle` | 坐着时的循环动画 | 播完自动重播（不依赖 clip 自己的 loop 标记） |
| `left` / `right` | 转向动画 | 司机按 A / D 时**正放**（每 tick 前进 1 帧，到最后一帧停住），松开后**倒放**回第 0 帧再回 idle |

### 5.1b `lock body`

`"lock body": true`（写在座位的 `animation` 块里，**和有没有 clip 无关**）：骑手的**躯干**（`yBodyRot`）
只能相对车头左右各转 `PlayerAnimationDef.BODY_LOCK_DEG = 30°`，头/视线不受影响（MC 的头 yaw = 视线 − 躯干）。
在 `RiderAnimations` 里对**每一个**骑手应用，所以别人也能看到被锁住的身体；`yBodyRotO` 一起夹住，避免
快速转头时有一帧甩过头。

### 5.1d 乘员随车体倾斜（`RiderTilt` 层）

骑手的**位置**跟随车体倾斜（`tiltVehicleLocal`），但朝向原来只有 yaw —— 车倾斜时人是竖直的。现在多了一个
独立的 PlayerAnimator 层 `haloomnimotive:rider_tilt`（`RiderTilt`，优先级 **1500** > 座位 clip 层的 1000）：

- 只写 **`body` 通道的 ROTATION**，而 `body` 是**整角色**变换（`applyBodyTransforms` 乘到整个 PoseStack），
  所以整具玩家模型跟着车体倾 —— 弧度、符号与车体模型一致（`X(pitch)·Z(roll)`，正 pitch = 抬头）。
- 层级链式：`AnimationStack` 按优先级升序累加，每层拿到下层的值当默认值，所以它**叠加**在座位 clip 之上，
  不会覆盖坐姿/转向动画。
- 取车体自己的 `getPitch/getRoll(partialTick)`（= 车体模型渲染用的值，含落地回弹），**不钳制** ——
  翻车时人要跟着翻过去。旋转轴就是骑手自己的原点（座位那一点），而座位位置本来就完全跟随车体，所以不会甩出去。
- **旋转顺序必须换算**：车体是 `X(pitch)·Z(roll)`，而 `body` 通道固定按 `Z·Y·X` 应用 —— 单轴时两者一致，
  但翻车时 pitch/roll 同时很大，两种顺序就是两个不同朝向（表现为"翻滚方向反了"）。所以先把目标姿态
  `X(pitch)·Z(roll)` 建成四元数，再分解成库要的 Z-Y-X 欧拉角（公式已数值校验：600 组随机姿态最大轴误差 0.03°）。
  ⚠️ **不要**在这里加 `Y(bodyYaw−vehicleYaw)` 去"完全对齐车体" —— 那等于把每个乘员的身体都强行拧到车头方向，
  看起来就是**所有座位都被 `lock body` 锁住**（曾经踩过）。
- **第一人称跳过**（`FirstPersonMode.isFirstPersonPass()`），否则会把手/手臂一起拧了。

### 5.1b-2 `lock body` 时头部限制（**纯视觉**）

`lock body` 除了锁躯干，还限制**第三人称模型上的头**：头最多只能比躯干再转 **±120°**（`HEAD_LOCK_DEG = 120`，即左右一共 **240°**）。

做法在 `RiderTilt` 层的 `head` 通道里完成：`AnimationApplier.updatePart()` 调用 `get3DTransform` 时会把
**部件当前姿势**（`part.xRot/yRot/zRot`）当作默认值 `def` 传进来，那里面已经是香草算好的"视线 − 躯干"头部 yaw
（或某个 clip 自己的头部值）。所以只把这个 **yaw 夹到 ±120°（左右合计 240°）**，pitch / roll 原样透传：

```java
float yaw = wrapDegrees(def.y 转成度);
return new Vec3f(def.x, clamp(yaw, ±120°) 转回弧度, def.z);
```

- 只写回 **ModelPart**，不写回实体 → `yRot`/`xRot`（视线、相机、炮塔请求）完全不动，视角可以任意转；
- 只对声明了 `lock body` 的座位生效。

### 5.2 实现细节 / 已知边界

- **骨骼名会被规范化**：GeckoLib 导出常写成人类可读的 `"Right Arm"` / `"Left Leg"` / `"Body"`，而库只认
  `rightArm` / `leftArm` / `body` …（它只把下划线转驼峰）。读文件时会把
  `Right Arm` / `RightArm` / `right_arm` / `right arm` 统一成 `right_arm`（库再转 `rightArm`），
  躯干同时喂 `body` 与 `torso`。**没有这一步动画会被"播放"但一根骨骼都不动。**
- **转向"定住最后一帧"靠派生 clip**：加载时会给每个 clip 额外生成一个 `<名字>__hold` —— 把**最后一帧的姿势**
  写成**静态 + `loop: true`** 的动画。按住方向键时正放到最后一帧就切到这个 hold clip：静态循环永远不会被库
  "退租"，也不需要每 tick 重设（重设会让姿势 1 帧锯齿 = 抖动）。另外两条路都试过并已否决：
  每 tick 重设 = 抖；把 `stopTick` 改大（永不退租副本）= 整个 clip 插值失效（探针实测：姿势定格在第一帧）。
- **clip 名必须和文件里的动画名逐字符一致**（大小写、拼写）。缺 clip 时日志只报一次，并列出该文件里
  实际有哪些动画名，方便对照。
- **`body` → `torso`（数值原样直传）**：GeckoLib 的 `body` 骨骼是"只有躯干"，所以加载器把它写进
  PlayerAnimator 的 **`torso`** 通道（躯干部位），**绝不写 `body`**（`body` = 整角色，会被乘到整个 PoseStack 上）。
  数值**不做任何取反/换算**：`torso` 通道拿到的就是编辑器里的数（探针核对：`drive_ride_idle` 的 +37.5°、
  `drive_sit_idle` 的 −5° 都原样到达）。⚠️ 注意原版 `body` 部件的 pivot 在**脖子**，大角度弯腰时腰腿之间
  会出现缝隙；库真正用来弯腰的是 `bend` 通道（会把躯干切段再弯）。
- **`position`（每根骨骼的位移）要保留，别删**：原版玩家模型是**扁平**的（所有部位直接挂在 root 下，
  没有父子继承），所以坐着这个姿势必须靠**每根骨骼各自的 `position`** 一起下沉 —— 只留 `body` 的话，
  躯干会相对头/手/腿往下走，看起来就是"**头身分离**"（实测过，已回滚）。库对每根骨骼的换算是
  `pivot − value`（像素；`body` 例外，是 `value/16` 的整模型平移），所以"补充时长"那一步把静态值改成
  关键帧后，数值会**原样**传下去 = 作者在 Blockbench 里摆的偏移。
- **静态循环 clip 会被自动补时长**- **静态循环 clip 会被自动补时长**：Blockbench 常把"坐着不动"这种姿势导成**纯静态值 + 没有
  `animation_length`**（例如 `drive_sit_idle`）。它在库里解析出来是 **0 tick 动画**，于是"循环回起点"
  每 tick 都发生一次，库在循环起点的那步缓入每 tick 重放 → 模型在"坐着/站着"之间以 20 Hz 翻转
  = **坐姿上下抽搐**（只有声明了 `idle` 的座位会中招）。读文件时会给每个 clip 补齐
  `animation_length = 1.0` 且把静态数组改写成 `{"0.0": v, "<length>": v}`，静态姿势就变成"1 秒的正常保持"。
- **纯客户端**：clip 的选择不上行同步，所以"idle / left / right"只有**本人**看得到；`get in` / `get out` 是
  每个客户端各自检测上下车事件，所以**所有人都能看到**。
- 转向 clip 靠"每 tick 重新 set 一个指定 tick 的 `KeyframeAnimationPlayer`"实现拖动与**定格**：
  库对播完的非循环动画会直接丢弃（回到原版姿势），定不住最后一帧。
- 转向输入取 `player.xxa`（和载具自己读的是同一个值，>0 = 左）。
- `get out` 期间玩家仍在座位上（座位/相机都不变），只是被"锁"在动画里；被翻车踢人等异常下车不会走动画。
- 朝向按"**可见模型**"的左右理解（`right` = 司机右手边）。若游戏里发现左右相反，改
  `PlayerAnimationDef.faceYawOffset` 的两个符号即可。

## 6. 玩家骨骼：库**不提供**模型，只有部位名

jar 里没有任何模型资源（只有 class + mixins + `neoforge.mods.toml`，见 `jar tf` 的非 class 部分）。它直接驱动**原版**
`net.minecraft.client.model.PlayerModel`，对外只暴露 **8 个部位名**（`PlayerAnimationFrame` 的字段 / 
`KeyframeAnimationPlayer$BodyPart` / `PlayerModelMixin` 里映射的字符串）：

```
head, body (= torso), leftArm, rightArm, leftLeg, rightLeg, leftItem, rightItem
```

> 帽子 `hat`、夹克 `jacket`、袖子 `right_sleeve`/`left_sleeve`、裤腿 `right_pants`/`left_pants` 这些
> **overlay 层不在名单里**：JSON 里写它们不会有任何效果（查不到部位名就跳过），由库的模型 mixin 自己跟随
> 基础部位。`torso` 还额外支持 `bend`（`BendHelper` 会在躯干内部插入 `bend` 子段）。

### 6.1 层级关系：**扁平**，没有父子继承

原版玩家模型的所有部位都直接挂在 root 下（`HumanoidModel.createMesh` / `PlayerModel.createMesh` 全部是
`root.addOrReplaceChild(...)`，没有嵌套）。所以**转动手臂不会带动袖子、转动身体不会带动头** —— 每个部位独立，
想联动就在 JSON 里给每个部位都写关键帧。

```
root
├── head           (head)
├── hat            (head 的 overlay，库自动跟随)
├── body           (torso)
├── jacket         (body 的 overlay)
├── right_arm      → right_sleeve
├── left_arm       → left_sleeve
├── right_leg      → right_pants
├── left_leg       → left_pants
├── cloak          (披风)
└── ear            (只有特定皮肤层用到)
```

### 6.2 每一根骨骼的枢轴

取自 `neoforge-21.1.248-sources.jar` 里的 `HumanoidModel.createMesh` / `PlayerModel.createMesh`（`PartPose.offset`），
不是凭记忆。两种坐标系都给：

- **Blockbench 坐标**（y 向上、脚底 y=0，单位像素，1 px = 1/16 格）
- **MC 模型坐标**（y 向下、原点在脖子/肩线，`Blockbench_y = 24 − MC_y`）

| 部位（JSON 名） | 原版 ModelPart | 枢轴（Blockbench） | 枢轴（MC） | 立方体（addBox） |
| --- | --- | --- | --- | --- |
| `head` | `head` | **(0, 24, 0)** | (0, 0, 0) | −4…4, 16…24, −4…4（8³） |
| `hat` | `hat` | (0, 24, 0) | (0, 0, 0) | 同上 +0.5 外扩 |
| `body` / `torso` | `body` | **(0, 24, 0)** | (0, 0, 0) | −4…4, 12…24, −2…2（8×12×4） |
| `right_arm` | `right_arm` | **(−5, 22, 0)** | (−5, 2, 0) | 经典皮肤 −8…−4, 10…22, −2…2（4×12×4）；**细手臂 (Alex) 枢轴 y = 21.5**（MC 2.5）、宽 3 |
| `left_arm` | `left_arm` | **(5, 22, 0)** | (5, 2, 0) | 4…8, 10…22, −2…2；细手臂同上 |
| `right_leg` | `right_leg` | **(−1.9, 12, 0)** | (−1.9, 12, 0) | −3.9…0.1, 0…12, −2…2 |
| `left_leg` | `left_leg` | **(1.9, 12, 0)** | (1.9, 12, 0) | 0.1…4.1, 0…12, −2…2 |
| `right_item` / `left_item` | 手持物渲染 | 跟随手臂 | — | 由 `HeldItemMixin` 应用手臂变换 |

要点：

- 枢轴**由原版模型固定**，JSON 里**不能也不该**再指定 pivot —— 你只写关键帧的旋转/位移。
- 头部在同一坐标系里是"脖子"（y=24），所以点头是绕脖子转，不是绕头中心。
- 手臂枢轴在肩膀外侧（x=±5）、腿在髋部（y=12）。
- 旋转单位是**度**；`pos` 是模型像素（模型 1/16 格比例）。

### 6.3 想可视化地在这些骨骼上做动画，去哪儿拿模型

库本身不给，但两个现成来源都能直接对上上面这套骨骼：

1. **Blockbench**：新建项目 → "Minecraft Skin"（标准 64×64 皮肤模型）。它的 `head`/`body`/`arms`/`legs`
   枢轴就是上表的值（`head`、`body` (0,24,0)；手臂 (±5,22,0)；腿 (±1.9,12,0)），导出 GeckoLib 动画 JSON
   就能直接被本库读取。
2. **Emotecraft 的动画编辑器**：直接输出 2.2 节的格式。

## 7. 待定（问用户）

- 动画想用 **GeckoLib 风格 JSON**（Blockbench 直接导出/复用现有工作流）还是 **Emotecraft 风格**？
- 上车动画是"纯视觉"（玩家瞬间坐好、只播个攀爬动作），还是"要有真实位移"（玩家从车外走到座位上，
  需要我们自己插值玩家坐标并延迟就座）？
