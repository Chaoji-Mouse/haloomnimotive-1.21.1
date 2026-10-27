# 炮塔 `view`（炮手相机机位）详解

> 本文只讲**炮手视角**的数据：`view`（第一/第三人称机位）以及它和 `muzzle`、`crosshair`、座位机位的关系。回转见 [attachmentsdatasample.md](attachmentsdatasample.md) 的 `yawspeed` 段；炮塔三层结构见同文档开头。

## 1. 它是什么

`view` 是**炮塔配件**（炮塔底座或武器）上的一个可选对象，用来把炮手的相机钉在炮塔上：

- **第一人称**：把玩家的眼睛放到炮塔的瞄具位置（`first-person offset.position`），并让这个位置随炮塔的 yaw / pitch 一起动（可选的 `axial rotation` 两轴支架）。
- **第三人称**：把环绕中心放到炮塔上的 `third-person offset.anchor`，并按 `distance` 后退；只影响**第三人称背面视角**。
- **开镜**：`canzoom` + `zoom distance` 控制右键开镜的 FOV；与机位位置相互独立。
- **稳定器**：`stabilizer: true` 时，视角不跟车体的速度方向、俯仰/滚转、伤害抖动、速度 FOV 走；炮塔也保持**世界朝向**，车体转向时立即补偿而不是以 `yawspeed` 漂移。

`view` **不控制炮塔朝向**。炮塔仍然按 `yawspeed` / `pitchspeed` 追炮手的鼠标请求；`view` 只决定“炮手从哪里看”。

## 2. 写在哪一层

炮塔是三层结构：

```
底盘 attachments.<槽位>（挂点骨 + index + 可选 traverse）
  -> 炮塔底座（模型 + 可选 traverse + 可选 view/muzzle/crosshair）
    -> 武器（weapon + 可选 view/muzzle/crosshair/traverse 覆盖）
```

规则：

- `view` 可以写在**炮塔底座**或**武器**上；运行时用 `WeaponMount.view()`。
- **武器写了 `view`，就整对象替换底座的 `view`**，不是逐字段合并。武器只写第一人称、没写第三人称时，第三人称**不会**回退到底座的 `view`，而是回退到**座位/底盘**的机位。
- 武器没写 `view`，才用底座的 `view`；两层都没有，就用座位自己的机位。
- `muzzle`、`crosshair`、`crosshair center dot` 也是同样的“整对象子件优先”；只有 `traverse` 是**逐字段**合并。
- 只有 `turret index >= 0` 的座位才会读 `view`；底盘级座位（驾驶座）永远用自己的 `advanced first-person offset` / `advanced third-person offset`。

## 3. 坐标与单位

所有 `view` / `muzzle` 的坐标都相对**炮塔原点**：

- 炮塔原点 = 底盘炮塔槽位 `bone` 指向的**炮塔挂点骨骼 pivot**（经底盘 `model scale` 换算成格）。
  > 注意：这里的 `model scale` 是**相机/`view` 一侧**的既有约定（`SeatCameraAnchor.mountLocal` 沿用，`view`
  > 偏移都是照着它调出来的）。**OBB 锚点不用它**——OBB 与画出来的骨严格对齐，换算固定是 **1/16 格/模型单位**
  > （见 [m12datasample.md](m12datasample.md) 的 OBB 坐标系段）。两者相差 17.6%，不要互相套用。
- 单位是**格（block，1 = 1 格）**，**不是模型单位/16**。例如 `"position": [0, 2, 1.2]` = 炮塔原点上方 2 格、前方 1.2 格。
- 坐标轴：**+Y 向上，+Z 向前（炮塔/车头方向）**；+X 是车体局部 X（**+X 在车体左侧**，与座位 `position` 的约定一致）。模型渲染时有 180° yaw 翻转，所以不要直接拿模型文件的 X/Z 当 view 坐标；不确定时把 X 取反试一次。
- 这些坐标**不随底盘 `model scale` 缩放**：`model scale` 只缩放挂点 pivot，`view` 偏移始终按格写。
- `position`、`axial yaw`、`axial pitch`、`third-person anchor`、`muzzle.position` **全部使用同一套格坐标**。

## 4. 字段总表

```json
"view": {
  "first-person offset": {
    "position": [0, 2, 1.2],
    "canzoom": true,
    "zoom distance": 1.5,
    "axial rotation": true,
    "axial yaw": [0, 0, 0],
    "axial pitch": [0, 1.25, 1]
  },
  "third-person offset": {
    "anchor": [0, 2.5, 0],
    "distance": 3
  }
}
```

| 字段 | 类型 | 单位 | 缺省 | 含义 |
| --- | --- | --- | --- | --- |
| `first-person offset` | object | — | 无 | 第一人称机位。整个对象没有 → 不覆盖第一人称，回退座位机位 |
| `position` | `[x,y,z]` | 格 | 无 | 第一人称眼睛相对炮塔原点的位置。没有 → 第一人称回退（但 `canzoom` 仍可单独生效） |
| `canzoom` | boolean | — | `false` | 是否允许右键开镜。只从 `first-person offset` 里读 |
| `zoom distance` | number | — | `4.0` | **FOV 除数**，不是世界距离：`FOV = 基础FOV / zoom distance`。越大越“放大”（1.5 轻微、10 很强） |
| `axial rotation` | boolean | — | `false` | 是否启用两轴支架（眼睛随炮塔 pitch 绕 `axial pitch`、随 yaw 绕 `axial yaw`） |
| `axial yaw` | `[x,y,z]` | 格 | 无 | 两轴支架的 yaw 轴心；`axial rotation=true` 时必须和 `axial pitch` 同时存在才生效 |
| `axial pitch` | `[x,y,z]` | 格 | 无 | 两轴支架的 pitch 轴心；没有它时即使 `axial rotation=true` 也只做 yaw 跟随 |
| `third-person offset` | object | — | 无 | 第三人称机位。没有 → 不覆盖第三人称，回退座位/底盘机位 |
| `anchor` | `[x,y,z]` | 格 | 无 | 第三人称环绕中心；没有 → 第三人称回退 |
| `distance` | number | 格 | `4.0` | 从 `anchor` 沿视线后退的距离；`<= 0` 会被视为无效并回退 |
| `stabilizer` | boolean | — | `false` | 炮塔稳定器：不跟随车体速度方向/俯仰/滚转/伤害抖动/速度 FOV，并让炮塔保持世界朝向。写在 `view` 的**顶层** |
| `screen cover` | object/string | — | 无 | 第一人称镜筒/瞄具遮罩。对象：`default texture` / `zoom texture` / `stretch` / `zoom stretch`；也可写单个贴图字符串。只在第一人称画 |
| `hide hand` | boolean | — | `false` | 第一人称不画手 / 手持物 |
| `hide inventory` | boolean | — | `false` | 第一人称隐藏玩家物品栏 HUD（快捷栏、经验条/等级、选中物品名） |

> **`canzoom` 与 `position` 独立**：`xm250grn` 的 `view` 只写了 `canzoom: true` + `zoom distance: 1.5`，没有 `position`。它仍然能右键开镜，但眼睛位置用座位原本的第一人称机位。这是合法的“只加开镜、不动机位”写法。

## 5. 第一人称：眼睛位置 vs 相机朝向

### 5.1 眼睛位置

`firstPersonWorld` 的计算：

```
eye = 炮塔挂点（格）
    + turretLocalPoint(view, turretYaw, turretPitch)
```

`turretLocalPoint` 在 `axial rotation=true` 且有 `axial yaw`/`axial pitch` 时：

```
cameraRel = position - axialPitch
atPitch   = rotX(cameraRel, pitch)          // +pitch 把 -Z/前方一端抬起
pitchRel  = axialPitch - axialYaw
eye       = axialYaw + rotY(pitchRel + atPitch, yaw)
```

也就是 **眼睛 → pitch 轴 → yaw 轴** 的三段链：炮管俯仰时眼睛绕 pitch 轴转，炮塔左右转时整个支架绕 yaw 轴转。没有 `axial rotation`（或两个 pivot 不齐）时，只做 `rotY(position, yaw)`：眼睛随炮塔左右转，但不随炮管俯仰。

> 上面的 `rotX`/`rotY` 省略了符号常量。`SeatCameraAnchor` 里实际是 `PITCH_SIGN = +1`、`YAW_SIGN = -1`；如果某套模型看起来上下/左右反了，调的是这两个常量（或 view 坐标的符号），不要改回转数据。

客户端每帧把这个 `eye` 反算成玩家脚底位置，让原版第一人称相机正好落在眼睛上；相机**朝向**仍是玩家的鼠标视角（车体倾斜/伤害抖动会叠加），不是自动看向炮管方向。炮塔要转到鼠标方向，靠的是 `yawspeed` / `pitchspeed`。

### 5.2 开镜

- 只有 `canzoom: true` 且 `zoom distance > 0` 时，右键（`keyUse`）才会触发开镜。
- 开镜会**强制切到第一人称**（从第三人称也能开），FOV 在 **0.25 秒**内平滑过渡到 `基础FOV / zoomDistance`；松开右键再花 0.25 秒平滑回原 FOV，**回零后**才恢复原来的相机类型。过渡是 smoothstep（缓入缓出），FOV 按帧 partial tick 插值，20Hz 的 tick 步进不会显示成台阶。
- **开镜时鼠标灵敏度 ×(1.778 / 有效FOV除数)**：按 16:9 屏幕系数 1.778 归一化，使**屏幕上的鼠标移动距离**在不同缩放倍率下保持一致（`zoomDistance` 1.778 时等于未开镜手感；1.5 → ×1.185、10 → ×0.178）。过渡期间有效除数从 1 平滑变到 `zoomDistance`，灵敏度和 FOV 同步变化，不会出现“画面还在缩放、鼠标已经变快/变慢”。只对当前可开镜炮手生效，普通视角不变；灵敏度由 NeoForge `CalculatePlayerTurnEvent` 调整，不影响其它玩家或非炮手。
- **开镜音效**：`first-person offset.sound` 可写 `zoomin` / `zoomout` / `volume`；在按住右键进入开镜的瞬间播放 `zoomin`，松开右键退出时播放 `zoomout`。音效走包内 `.ogg`（不需要 `sounds.json`），只在本地炮手处播放。
- 开镜时相机保持**固定中心准星**，不会跟随投影准心/弹着点；炮塔仍按回转速度追固定中心。投影准心画在炮塔当前指向的预测弹着点，作为偏离指示。

### 5.3 屏幕遮罩（`screen cover`）

`screen cover` 是炮手**第一人称**的镜筒/瞄具遮罩（例如 m808 的 `m808_screen.png`）：整张 PNG 覆盖屏幕，透明区域露出世界，黑色边框/准线是瞄具外壳。它**不是**准心，和 `crosshair` / `crosshair center dot` 相互独立。

`default texture` 和 `zoom texture` 都可以写**单个路径**或**路径数组**。数组按**图层**叠加：**列表索引 0 在最上层**（绘制时从列表末尾往索引 0 画，后画的盖住先画的）。

```json
"screen cover": {
  "default texture": [
    "default_vehicle:textures/hud/m808_screen.png",
    "default_vehicle:textures/hud/tv_screen.png"
  ],
  "zoom texture": "",
  "stretch": true,
  "zoom stretch": false
}
```

| 键 | 类型 | 缺省 | 含义 |
| --- | --- | --- | --- |
| `default texture` | 路径或路径数组 | 无 | 普通第一人称使用的遮罩图层；为空/不写 = 普通视角不画 |
| `zoom texture` | 路径或路径数组 | 空 | 右键开镜时以 **0.25 秒淡入**叠加在 `default texture` 之上（alpha 与 FOV 同一个 smoothstep）；空/不写 = 没有 zoom HUD |
| `stretch` | boolean | `true` | 所有 default 图层 `true` = 铺满全屏（可能被屏幕比例拉伸）；`false` = 每张按 PNG 原始像素尺寸居中 |
| `zoom stretch` | boolean | `false` | 开镜图层是否铺满；只在 `zoom texture` 非空时生效 |

**图层顺序示例**（m808can）：

| 列表索引 | 贴图 | 层级 |
| --- | --- | --- |
| 0 | `m808_screen.png` | **最上层**（最后画） |
| 1 | `tv_screen.png` | 下层（先画） |

要点：

- **只在第一人称**绘制；第三人称不画。开镜会强制第一人称，所以开镜时也会画。
- **zoom HUD 淡入**：`zoom texture` 图层在开镜的 0.25 秒内 alpha 从 0 平滑到 1，叠在 `default texture` 上；关镜时再淡出。它和 FOV 用同一个 smoothstep / partial tick，所以画面缩放和 HUD 出现是同步的。
- **先画遮罩、再画准心**：固定中心点和投影准心会盖在遮罩上，不会被镜筒黑边盖住。
- 所有图层共用同一个 `stretch`（或开镜时的 `zoom stretch`）。
- 贴图走**包资产**：路径要带 `textures/` 和 `.png`，与 `crosshair` 同一个命名空间规则。
- PNG 的 **alpha** 生效。m808 的图中心透明、四周黑色，所以看起来像“从瞄具里看出去”；上层透明处会露出下层。
- `stretch:false` 需要读取 PNG 尺寸；读不到只记一条错误日志并退回铺满全屏。
- 也兼容旧的**单字符串**写法：`"screen cover":"default_vehicle:textures/hud/m808_screen.png"`，等价于只写 `default texture` + `stretch:true`。
- `screen cover` 写在 `first-person offset` 里（如 m808can）；写在 `view` 顶层也能解析，但推荐放在第一人称 offset 内。
- **`keep view`**：写在附件槽位（底盘槽或零件的子槽）上；true 时该槽位挂载的配件**不覆盖父级 `view`**（位置/开镜/稳定器/遮罩都保持父级），只有 `muzzle` / `crosshair` 等仍用配件自己的。适合副武器沿用主炮瞄具。
- **view 字段级继承**：没有 `keep view` 时，子配件的 `view` 会与父级 JSON **深合并**（子键覆盖、父键补缺），所以只写 `canzoom`/`zoom distance` 的副武器仍继承主炮的 `position`、`axial`、`third-person`、`stabilizer` 等。
- **槽位 `cover`**：写在附件槽位上，优先级最高。直接写的 view 字段（`hide hand`/`hide inventory`/`zoom distance`/`canzoom`/`position`…）和嵌套 `"view"` 里的 `screen cover`/`sound`/`stabilizer` 都会强制覆盖所装配件的有效 view；`yawspeed`/`pitchspeed`/`yawlimits`/`pitchlimits` 强制覆盖 traverse。只覆盖写到的字段。

### 5.4 隐藏手 / 物品栏

写在 `first-person offset` 里（`view` 顶层也兼容）：

```json
"hide hand": true,
"hide inventory": true
```

| 键 | 缺省 | 效果 |
| --- | --- | --- |
| `hide hand` | `false` | 取消第一人称的手 / 手持物渲染（`RenderHandEvent`） |
| `hide inventory` | `false` | 取消快捷栏 `HOTBAR`、经验条 `EXPERIENCE_BAR`、经验等级 `EXPERIENCE_LEVEL`、选中物品名 `SELECTED_ITEM_NAME` |

要点：

- 只对**本地炮手**生效；其他玩家、非炮手不受影响。
- 只处理**第一人称**；第三人称不隐藏（第三人称本来也没有手）。
- **不会禁用 E 键或物品栏界面**，只隐藏 HUD；要禁用交互需要另外的输入拦截。
- 和 `screen cover` 搭配时，先隐藏手/物品栏，再画镜筒遮罩，画面更干净。
- `hide inventory` 只隐藏上面四个“物品栏”图层；玩家生命/护甲/饥饿/氧气等状态栏不隐藏。
- 武器自己的 `view` 是整对象覆盖：武器没写这两个字段就是 `false`，不继承底座。

## 6. 第三人称

```json
"third-person offset": { "anchor": [0, 2.5, 0], "distance": 3 }
```

- `anchor` 是环绕中心（炮塔局部格坐标），会随**炮塔 yaw** 旋转；
- `distance` 是相机沿视线后退的格数；
- 只对**第三人称背面视角**生效；第三人称正面（`thirdPersonReverse`）不套用炮塔机位；
- 相机做地形/墙体射线检测，撞到方块会拉近到表面前 0.25 格，避免穿模；
- 相机随车体 pitch/roll 倾斜；
- `anchor` 缺失 → 回退到座位/底盘的 `advanced third-person offset`；`distance <= 0` 也回退。

## 7. 稳定器（stabilizer）

```json
"view": {
  "first-person offset": { ... },
  "third-person offset": { ... },
  "stabilizer": true
}
```

`stabilizer` 写在 `view` 的**顶层**（不是 `first-person offset` 里面），缺省 `false`。为 `true` 时：

| 项目 | 普通视角 | `stabilizer: true` |
| --- | --- | --- |
| 第一人称车体俯仰/滚转 | 跟着倾斜（`FP_TILT_PITCH` / `FP_TILT_ROLL`） | **不跟随**，视角保持水平 |
| 第三人称车体俯仰/滚转 | 跟着倾斜（`TP_TILT_PITCH` / `TP_TILT_ROLL`） | **不跟随** |
| 高速时的速度方向跟随 | 司机座 >15 km/h 时相机被 `updateDriverCamera` 拉向速度方向 | **不拉**，鼠标视角自由 |
| 司机速度 FOV | 随速度 +0..30° | **不加**（炮手本来就不加；稳定器再兜底） |
| 伤害抖动 | 司机座会加 kick yaw/pitch/roll | **不加**（稳定器滤掉） |
| 炮塔世界朝向 | 车体转向后，炮塔相对角不变，世界朝向会跟着车体转，再以 `yawspeed` 追 | **同向目标误差时让车体帮忙转**；其它情况立即补偿车体 yaw，世界朝向保持；鼠标仍能改目标，限位仍生效 |
| 右键开镜 | `canzoom` + `zoom distance` | 仍可用；这是玩家主动变焦，不是车体带动的 FOV |

要点：

- 稳定的是**视角/炮塔朝向**，不是位置。炮手仍然坐在炮塔里，眼睛会随车体平移；车体俯仰/滚转时**眼睛位置**也会跟着炮塔锚点走，但**视线方向**不再被车体带歪。
- 炮塔的世界朝向补偿是**服务端**做的：每 tick **先跑车体物理/转向，再 `updateTurretState`**。顺序很关键：如果先转炮塔、后转车体，车体这一 tick 的 yaw 增量会在同步后才加到炮塔世界上，炮塔会每 tick 跟着车体甩一下、稳定器看起来失效。
- **但稳定器不是无条件抵消车体旋转**：如果车体正朝炮塔**还需要转过去的方向**转（`hullDelta` 与剩余世界目标误差 `worldError` 同号），这一 tick **不补偿**，让车体旋转参与瞄准。这样炮塔向左转、车体也向左转时，世界转速约等于 `yawspeed + 车体yaw速度`，**瞄准时间比车体不转时短**。
- 反过来：已经瞄准（误差≈0）时车体转 → 补偿，世界朝向保持；车体朝目标反方向转 → 补偿，炮塔不让车体把自己带偏，仍按 `yawspeed` 追。
- 普通（`stabilizer:false`）炮塔没有这个补偿：它的 `state.yaw` 是相对车体的，车体 yaw 完整叠加到世界旋转上，所以车体转向会正常影响炮塔的世界旋转速度。
- **鼠标仍然有效**：稳定器只过滤车体运动，不锁死玩家的视角输入；你仍然可以自由转视角，炮塔按回转速度跟。
- **限位仍然生效**：世界朝向补偿后仍会 `yawlimits` / `pitchlimits` 钳制；如果车体转到炮塔死角，炮塔会停在限位上。
- **开镜变焦仍然生效**：`zoom distance` 是玩家按右键的主动放大；如果连这个也不想要，把 `canzoom` 设为 `false`。
- **整对象覆盖**：`stabilizer` 属于 `view`；武器写了 `view` 但没写 `stabilizer`，就是 `false`，不会继承底座的 `true`。要稳定就把 `stabilizer` 写进武器自己的 `view`。

### 7.1 车体辅助瞄准（同向时更快）

稳定器炮塔每 tick 计算：

```text
hullDelta  = wrap(当前车体yaw - 上一tick车体yaw)
worldError = wrap(炮塔世界目标yaw - (当前车体yaw + 炮塔相对yaw))
```

只有下面全部满足时，这一 tick **不抵消**车体旋转（让车体帮忙）：

- 炮塔有人操作，且 `stabilizer: true`；
- `|hullDelta| > 0.0001°`（车体确实在转）；
- `|worldError| > 0.01°`（炮塔还没瞄准）；
- `sign(hullDelta) == sign(worldError)`（车体转的方向，正是炮塔还要转过去的方向）。

此时世界转速约为：

```text
yawspeed + 车体yaw角速度
```

所以“炮塔向左转 + 车体向左转”的瞄准时间约为 `|worldError| / (yawspeed + hullRate)`，**短于**车体不转时的 `|worldError| / yawspeed`。

其它情况（已经瞄准、车体朝反方向转、车体不转）→ 正常补偿，世界朝向保持，炮塔仍按 `yawspeed` 转，不会被车体带偏。限位 `yawlimits` / `pitchlimits` 仍然生效。

> 这个“帮忙”只发生在**稳定器炮塔**上；`stabilizer:false` 的炮塔本来就是相对车体的，车体 yaw 直接叠加到世界旋转，不需要额外判断。

## 8. 回退规则（很重要）

| 情况 | 第一人称 | 第三人称 |
| --- | --- | --- |
| 武器/底座有完整 `view` | 用 `position` + 轴向支架 | 用 `anchor` + `distance` |
| 只有 `first-person offset` | 用它的 `position` | 回退座位/底盘 |
| 只有 `third-person offset` | 回退座位/底盘 | 用它的 `anchor` + `distance` |
| 只有 `canzoom`/`zoom distance` | 眼睛回退座位，但**开镜仍生效** | 回退座位/底盘 |
| `view` 整个缺失 | 座位 `advanced first-person offset` | 座位 `advanced third-person offset` |
| 座位没有 `turret index` | 座位/底盘机位 | 座位/底盘机位 |

“座位/底盘”指底盘数据里该座位的 `advanced first-person offset` / `advanced third-person offset`（见 [m12datasample.md](m12datasample.md)）；没有就继续用车辆默认锚点。

## 9. 现成例子

### 9.1 `m41hmg` / `m68gau` / `m79roc`：标准瞄具

```json
"view": {
  "first-person offset": {
    "position": [0, 2, 1.2],
    "canzoom": true,
    "zoom distance": 1.5,
    "axial rotation": true,
    "axial yaw": [0, 0, 0],
    "axial pitch": [0, 1.25, 1]
  },
  "third-person offset": { "anchor": [0, 2.5, 0], "distance": 3 }
}
```

- 眼睛在炮塔原点上方 2 格、前方 1.2 格；
- pitch 轴在 `[0,1.25,1]`，所以炮管俯仰时眼睛绕这个点转；
- 第三人称环绕 `[0,2.5,0]`，后退 3 格；
- 右键开镜 FOV 除以 1.5。

### 9.2 `m808can`：高倍镜 + 偏置瞄具

```json
"view": {
  "first-person offset": {
    "position": [1.3125, 1.6875, 1.875],
    "canzoom": true,
    "zoom distance": 10,
    "axial rotation": true,
    "axial yaw": [0, -1.65625, -0.03125],
    "axial pitch": [0, 0, 0],
    "hide hand": true,
    "hide inventory": true,
    "screen cover": {
      "default texture": [
        "default_vehicle:textures/hud/m808_screen.png",
        "default_vehicle:textures/hud/tv_screen.png"
      ],
      "zoom texture": "",
      "stretch": true,
      "zoom stretch": false
    },
    "sound": {
      "zoomin": "default_vehicle:sounds/hud/zoomin",
      "zoomout": "default_vehicle:sounds/hud/zoomout",
      "volume": 1
    }
  },
  "third-person offset": { "anchor": [0, 2, 0], "distance": 5 },
  "stabilizer": true
}
```

- 眼睛偏到 X=1.3125（瞄具在炮塔一侧），高 1.69、前 1.875；
- `zoom distance: 10` 是**很强的 FOV 缩小**（基础 70° → 7°）；
- `hide hand` / `hide inventory`：第一人称不画手，并隐藏快捷栏/经验条，配合镜筒遮罩；
- `screen cover` 在第一人称铺满 m808 的镜筒遮罩；开镜时 `zoom texture` 为空，继续用默认遮罩；
- 第三人称更像“炮塔后上方”的追尾视角（anchor 高 2、后退 5）；
- `stabilizer: true`：车体转向、俯仰、滚转、高速行驶时视角保持稳定，炮塔保持世界朝向。

### 9.3 `xm250grn`：只加开镜，不动机位

```json
"view": {
  "first-person offset": {
    "canzoom": true,
    "zoom distance": 1.5
  }
}
```

- 没有 `position` → 眼睛用座位原本的第一人称机位；
- 没有 `third-person offset` → 第三人称用座位/底盘；
- 右键开镜仍然有效。

## 10. 常见坑

1. **把 `position` 写成模型单位（/16）**：`view` 是**格**，不是模型单位。`[0, 2, 1.2]` 是 2 格高，不是 2/16 格。底盘 `model scale` 只影响挂点 pivot。
2. **以为武器只写第一人称、第三人称会继承底座**：不会。`view` 是**整对象子件优先**；要么武器写全两个 offset，要么两个都不写。
3. **`axial rotation: true` 但只写了一个 pivot**：`turretLocalPoint` 需要 `axial yaw` 和 `axial pitch` **同时存在**才启用两轴链，否则退化成“只随 yaw 转”。只想要俯仰跟随就两个都写。
4. **`zoom distance` 当成了“镜头离眼睛多远”**：它是 **FOV 除数**。1.5 = 轻微放大，10 = 高倍；数值越大越放大。
5. **`canzoom: true` 但没写 `zoom distance`**：默认 `4.0`，会得到一个中等放大，不是“无效果”。
6. **以为 `view` 会控制炮塔朝向**：不会。朝向由 `yawspeed` / `pitchspeed` / 限位控制，`view` 只决定炮手从哪里看。
7. **座位没有 `turret index`**：`view` 根本不会被读取；这是驾驶座/底盘级座位。
8. **第三人称正面视角不生效**：只有背面视角套用炮塔 `view`。
9. **`muzzle` 不是 `view`**：`muzzle` 直接写 `position` / `axial rotation` / `axial yaw` / `axial pitch`，没有 `first-person offset` 包装；它决定子弹生成点，不决定相机。
10. **相机在炮塔里/穿模**：第一人称机位不做方块碰撞（它应该位于瞄具内部），调 `position`；第三人称有射线拉近，调 `anchor`/`distance`。
11. **`stabilizer` 写错层级**：它写在 `view` 的**顶层**，不是 `first-person offset` 里。写在 `first-person offset` 里会被忽略。
12. **以为 `stabilizer` 会把相机钉在世界里**：它稳定的是**视线方向/炮塔世界朝向**，炮手的眼睛仍然随车体平移、随炮塔锚点走；车体移动时画面仍会移动。
13. **以为 `stabilizer` 会关闭开镜**：不会。`canzoom`/`zoom distance` 仍然生效；不想要任何 FOV 变化就把 `canzoom` 设为 `false`。
14. **武器 `view` 覆盖后忘了 `stabilizer`**：整对象覆盖；武器写了 `view` 但不写 `stabilizer`，就是 `false`，不会继承底座的 `true`。

## 11. 代码位置

| 作用 | 位置 |
| --- | --- |
| 数据结构 | [TurretView.java](../src/main/java/com/cmhh/haloomnimotive/pack/model/TurretView.java) |
| `stabilizer` 解析 | [PackManager.parseTurretViewKey](../src/main/java/com/cmhh/haloomnimotive/pack/PackManager.java#L1581) |
| 稳定器判定（客户端） | [SeatCameraAnchor.isStabilized](../src/main/java/com/cmhh/haloomnimotive/entity/client/SeatCameraAnchor.java#L107) |
| 第一/第三人称稳定、速度跟随/FOV/抖动过滤 | [HaloOmniMotiveClient](../src/main/java/com/cmhh/haloomnimotive/HaloOmniMotiveClient.java)（`onClientTick` / `onComputeCameraAngles` / `onComputeFov`）与 [CameraMixin](../src/main/java/com/cmhh/haloomnimotive/mixin/CameraMixin.java) |
| 炮塔世界朝向补偿（服务端） | [VehicleWheelEntity.updateTurretState](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L2480) |
| JSON 解析（含 `first-person offset`/`third-person offset`） | [PackManager.parseTurretViewKey](../src/main/java/com/cmhh/haloomnimotive/pack/PackManager.java#L1581) |
| 子件覆盖 / 合并 | [PackManager.resolve](../src/main/java/com/cmhh/haloomnimotive/pack/PackManager.java#L2605) |
| 第一/第三人称机位求值、轴向链 | [SeatCameraAnchor](../src/main/java/com/cmhh/haloomnimotive/entity/client/SeatCameraAnchor.java#L43) |
| 第三人称相机（含碰撞） | [CameraMixin](../src/main/java/com/cmhh/haloomnimotive/mixin/CameraMixin.java#L54) |
| 第一人称眼位应用 | [HaloOmniMotiveClient.applyAdvancedCameraAnchor](../src/main/java/com/cmhh/haloomnimotive/HaloOmniMotiveClient.java#L802) |
| 开镜/缩放 | [HaloOmniMotiveClient.updateGunnerZoom](../src/main/java/com/cmhh/haloomnimotive/HaloOmniMotiveClient.java#L512) |
| 炮塔/炮口轴向链（服务端同款） | [VehicleWheelEntity.turretLocalPoint](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L2420) |

## 12. 快速检查表

- [ ] 这个座位有 `turret index` 吗？
- [ ] `view` 写在武器还是底座？武器写了就是整对象覆盖。
- [ ] `position` 是**格**，且相对于炮塔挂点，不是车辆原点。
- [ ] 需要稳定器 → `view` 顶层写 `"stabilizer": true`（不是 `first-person offset` 里面）。
- [ ] 需要开镜 → `canzoom: true` + `zoom distance`（FOV 除数）。
- [ ] 第一人称 `position` 在瞄具附近，不在装甲里。
- [ ] 需要随俯仰动眼睛 → `axial rotation: true` + 两个 pivot 都写。
- [ ] 需要开镜 → `canzoom: true` + `zoom distance`（FOV 除数）。
- [ ] 第三人称 → `anchor` + `distance`；只对背面视角生效。
- [ ] 改完进游戏用 `/haloomi test` 或设计台装上炮塔，分别看第一/第三人称和右键开镜。
