# 这个是一个综合的文档用于规范与演示配件的data应该怎么写
# 以下是的代码+配件

# wheel_offroad
{
  "id": "wheel_offroad",
  # 这里的tag对应底盘的"attachments"中填入的支持配件标签
  "tag": "medium wheel",
  # 【可选】"use tag"：本配件**算作**哪个标签（覆盖上面的 "tag"）。和槽位侧的 "use tag" 是同一件事的
  #   两个方向：槽位侧写 "use tag" = "本槽位接受这个配件标签"；配件侧写 "use tag" = "本配件算这个标签"。
  #   用途是让同一个配件标签能填进名字不同的槽位（例如底盘一级 "light weapon" 与 m808 座位架
  #   cover.attachments 开的 "light weapon1" 各装一把）。两边都写时以**槽位侧**为准（匹配永远是
  #   槽位.useTag == 配件.tag，配件侧只是改写了 配件.tag）。
  # "use tag": "light weapon",
  "model": "default_vehicle:geo/appearance/wheel_offroad.json",
  "texture": "default_vehicle:textures/appearance/wheel_offroad.png",
  # 【可选】"icon"：设计台配件卡与右上角“已选改装”图标条用的 ResourceLocation。
  #   约定 118×66、透明背景（与卡片同尺寸）；卡片上等比适配，右上角等比缩到 18px 高。
  #   不写 = 该配件没有图标（卡片与右上角都不画）。
  # "icon": "default_vehicle:textures/hud/<id>.png",
  # 这里的质量是指单个配件的质量，最终载具质量为载具底盘+所有装载配件之和，对于轮胎质量为单个轮胎质量，需要在底盘中填入轮胎数量进行计算
  "mass": 30,
  # 配件自己的**结构生命值**（不再是"给载具加血"）：装甲模型里，命中这个配件 OBB 的弹丸先从
  # 这份 HP 里扣（每次最多扣该配件的 av×10），归零一次 → 损坏（50% HP、0AV、失去功能、材质变暗），
  # 再归零 → 断裂（连子配件一起移除）。载具的 HP 只由**底盘**的 "health" 决定。
  "health": 0,
  "reliability": 0,
  # 【可选】"armor"：这个配件**六个面各自的装甲值**（数值就是 AV，1 AV = 50mm；按毫米写先除以 50）。
  #   写单个数字 = 六面同值；写对象则按面：front(+z) / rear(-z) / left(+x) / right(-x) / top(+y) / bottom(-y)。
  #   它决定两件事：
  #   ① 命中这个配件 OBB 的弹丸，用**被击中那个面**的 av 与 ap(=伤害/5) 比较算穿透倍率
  #      （ap>av 130%、=av 100%、<av 时 max(0, 5-(av-ap)×10)%，差半个 AV 就完全打不穿）；
  #   ② 一次命中这个配件最多吃掉该面 av×10 点伤害，溢出打到车体（本体 HP）。
  #   不写/全 0 = 配件不吃结构伤害，命中全部算到车体（且 ap>av → 200%）。
  # 轮胎 / 履带按**单元**算：每个"单元"（一颗轮胎 / 一段履带）有自己的 HP，`obb` 条目可单独写
  # `"av"` 与 `"health"` 覆盖（例如履带每段 `"av":1,"health":20`）；轮式部件默认按每根车轮骨各一个单元，
  # HP 取盒子 `health`，否则取部件 `health`（0 时按 1 算）。单元打光**不会脱落**（车不会掉轮子），
  # 只是失效、变黑，并按下式削弱载具：
  #   抓地 & 加速 = 1 - 失去轮胎/总轮胎 × 0.75（全坏剩 25%）
  #   转向      = 1 - 失去转向轮/总转向轮 × 0.75（全坏剩 25%）
  #   履带      = 该边 1 - 失去段数/该边总段数（一边全失 = 只能原地转圈，两边全失 = 不能动）
  "armor":{ "front":3, "rear":3, "left":3, "right":3, "top":3, "bottom":3 },
  # 2026-12-28：旧 "maximum lateral g" 字段已删除；gripLimit() 改用 max(lateral friction, longitudinal friction)。
  # 【可选】摩擦系数（docs/new-physics.md §14）
  #   轮式轮胎＝一个摩擦椭圆：横向半轴 = lateral friction×N，纵向半轴 = longitudinal friction×N（N=法向载荷）。
  #     横向通常略大于纵向（现有数据大 23~25%：street 1.0/0.8、offroad 0.8/0.65、drift 0.4/0.32 ...）。
  #     纵向（引擎/刹车/拖阻）与横向需求按 sqrt((fLon/capLon)^2+(fLat/capLat)^2) 归一化，>1 同比例缩；
  #     静止无需求时纵向用 capLon、横向用 capLat（横向略大）。轮式手刹抱死也沿滑移方向取同一椭圆
  #     （纯直滑用纵向 μ、纯侧滑用横向 μ），不再是一个各向同性总 μ 上限。
  #   履带例外：保留独立上限 capLon=longitudinal×N、capLat=lateral×N（纵>横，给差速原地转留附着），不套椭圆。
  #   未写时：lateral = 1.0；longitudinal = 轮胎 0.8×横向（→横向默认大25%）/ 履带 1.6×横向。
  #   默认包数值：street 0.8/1.0、offroad 0.65/0.8、drift 0.32/0.4、sport 1.2/1.5、race 1.6/2.0；track_std 1.0/0.6。
  "longitudinal friction":0.65,
  "lateral friction":0.8,
  # "overcoming heights"是指装载此轮胎载具最大爬坡高度
  "overcoming heights":2,
  # "wheel radius": 轮胎滚动半径（**米**）。它是动力链的最后一环：车轮转速 × 半径 = 车速，
  # 所以**半径越大 = 齿比越"高"** → 极速更高、加速更肉，反之亦然。换轮胎因此真的会改变极速。
  # 它属于轮胎而不是变速箱，因为这就是轮胎的物理属性。不填则回退到 0.35。
  # 同一组齿比下，半径 0.34 → 0.36 大约带来 ±6% 的极速差。
  "wheel radius":0.35,
  # 【可选】轮胎音效（"sound"）：**打滑**声，只有一个 "file" 和一个 "volume"。
  # 打滑声在**进入打滑的那一 tick 响一次**（开始甩尾或开始贴墙滑行，车速 ≥ 5 m/s），
  # **持续期间不再重复**，要等打滑结束、再次进入时才再响。
  # 系统枚举该目录里的 .ogg **随机挑一个**，所以加变化只需多丢文件。目录不存在/为空 = 没有胎响。
  # 每个轮胎可以有自己的 file，因此**换轮胎就换胎响**自然成立。
  # 撞击与摔落声不在这里，它们在**底盘**的 sound 块（见 docs/m12datasample.md）。
  "sound": {
    "file": "default_vehicle:sounds/appearance/break",
    "volume": 1
  }

}

# carengine_v8
{
  "id": "carengine_v8",
  "tag": "car engine",
  "mass": 200,
  "health": 10,
  # 如同底盘文档中提到的，数值可以为负，最终进行计算
  "reliability": -0.1,
  # 【可选】引擎声音块（**仅引擎配件**）。`file` 指向包内标准声音路径 `assets/<ns>/sounds/<目录>/`。
  # 该目录下放：
  #   idle.ogg          怠速（发动机静止时的声音），占转速轴最底端
  #   1.ogg 2.ogg ...   运转层，从怠速到红线**自动等分**（几个文件就分几段）
  #   redline.ogg       红线，占转速轴最顶端
  #   *_i.ogg           【可选】**不踩油门**的版本，与同名文件成对（idle_i / 1_i / ... / redline_i）
  #                     同一层的两版共享同一层位，按油门做等功率交叉淡化（松油门平滑过渡）
  #   start.ogg         【可选】玩家坐上**驾驶位**时的点火一次性音效（带淡出）
  #   shift.ogg         【可选】换挡时一次性播放的机械音
  # 引擎**只在驾驶位有玩家时运转**：无人时循环层全部停止；上车会播一次 start.ogg 并开始运转。
  # 换挡期间（shiftTimer > 0）视为**不踩油门**，因为换挡是完全断油。
  # 缺哪层就少哪层（其余层自动重新归一化，不会静音），所以采样没做完也能先接上。
  # 不需要 sounds.json，也不需要把音频复制到模组命名空间——详见 docs/engine-sound.md。不写 = 该引擎无声。
  "sound": {
    "file": "default_vehicle:sounds/appearance/v8",
    # "volume": 本引擎的总增益（默认 1.0）。用来平衡不同引擎的响度，不改混音器自身调音。
    "volume": 0.7
    # 还可以手写**层位**覆盖自动平分（键名与文件名一致：idle / 1 / 2 / ... / redline，
    # 旧名 low / medium / high / max 也认）。层位是「怠速到红线的比例」：怠速 = 0，红线 = 1。
    # 一般不用写——不写就是均分。层位允许 >1 或 <0。
    # "1": 0.09, "2": 0.18, ...
  },
  # 【旧】为了区分不同引擎将引擎的加速度按速度段进行区分，速度节点间线性变化，注意若要限制引擎极速需要将极速加速度写为0,若速度段最后速度不为0则在设计台处显示极速机密
  # 这套"速度→加速度"曲线是**回退路径**：只有引擎+变速箱同时装备时才会走下面的 "engine" 扭矩模型，
  # 否则（没装变速箱、或引擎没写 "engine" 块）整个载具仍然按这条曲线跑，与旧版本逐 tick 一致。
  # 留住它是为了让旧存档/第三方包不失效，新数据仍然建议保留一份作为兜底。
  "acceleration phase": [
    {"speed":0,"acceleration":7.5},
    {"speed":40,"acceleration":6.5},
    {"speed":80,"acceleration":4.5},
    {"speed":120,"acceleration":2.5},
    {"speed":150,"acceleration":1.5},
    {"speed":170,"acceleration":0.5},
    {"speed":180,"acceleration":0}
  ],
  # 【新】引擎本体：一条"转速→扭矩"曲线。实际的轮上推力 = 扭矩 × 传动比 × 传动效率 / (轮半径 × 整车质量)，
  # 所以同一台引擎挂 1 挡和 5 挡的加速能力完全不同——这正是变速箱存在的意义。详见 docs/powertrain.md
  "engine": {
    # "idle rpm": 怠速转速。静止时用它查扭矩（否则 v=0 → rpm=0 → 扭矩=0，车永远动不了）。
    # 【填写规则】扭矩曲线的第一个节点要落在 idle rpm **或更低**，否则起步查到的是首节点值而不是你想要的峰值。
    "idle rpm": 800,
    # "redline": 断油转速。末挡在该转速对应的车速就是这个载具的极速（由齿比决定，不再是曲线末节点）。
    # 换挡转速不用填（由功率峰值自动推导），但引擎自身要满足 idle < redline。
    "redline": 7000,
    # "torque": 扭矩曲线节点，单位 **N·m**（不是 kg·m，也不是"力"）。节点之间线性插值，两端钳制。
    # 量级参考：2700kg 的车想在 1 挡（3.5）× 主减速 6.41 下跑出 7.5 m/s²，起步扭矩约需 350 N·m。
    # 扭矩是齿轮**之前**的量，涡轮的增益会乘在它上面，再被齿比放大。
    "torque": [
      {"rpm": 1000, "torque": 351},
      {"rpm": 4000, "torque": 420},
      {"rpm": 6500, "torque": 330}
    ]
  },
  # 这里是指载具燃料类型，预计支持"gasoline""diesel""Electricity",一个引擎只能支持一种燃料
  "fuel":"gasoline",
  # 这里是指最大燃料消耗，从速度0到上文速度段最大速度点线性增长到最大，对于液体燃料来说单位是mb/tick
  # 【数值基准】以 carengine_v8 为准：满负荷油耗 ∝ 引擎**峰值功率**(kW，由扭矩曲线 × 转速取最大得到)。
  #   carengine_v8 峰值 241.9 kW @7000 → 0.020 mB/t（≈ 8.3e-5 mB/t 每 kW），其它引擎按同一比例折算：
  #   L4 0.0083 / L6 0.0135 / V6 0.0118 / V8 0.020 / V12 0.0297 /
  #   柴油 L4 0.0102 / L6 0.0157 / V6 0.0135 / V8 0.0221 / V12 0.0294 / 重型柴油 V12 0.0559。
  #   电动机(electricmotor)是电力，单位是 FE，不参与这套换算，保持原值。
  "max fuel consumption":0.02,
  # 启动时间，单位 tick（20 tick = 1 秒）。缺省 / 0 = 上车即运转（旧行为）。
  # 这段时间内引擎**不工作**（推力 0、转速 0、涡轮 0）且**循环音不出声**，
  # 只有引擎音频目录里的 start.ogg（点火声）在响——它就是启动马达的声音。
  # 多个引擎配件时取**最大值**，所以加装第二个引擎不会让车启动得更快。
  "startup time":40

}

# trans_6sp（变速箱配件）
# 变速箱负责"齿比"这一段动力链：把引擎的转速区间映射到不同的车速区间。
# 与引擎一样是**独立配件**——同一台引擎配不同变速箱，加速与极速都会变（这就是改装空间）。
# 现有 4 / 6 / 8 / 12 速四种，见本节末尾的对比表。
{
  "id": "trans_6sp",
  # tag 必须和底盘 "attachments" 里的 "transmission" 槽位对应
  "tag": "transmission",
  "mass": 95,
  "health": 5,
  "reliability": -0.1,
  "gearbox": {
    # "gears": 1 挡到 N 挡的齿比，**正数，至少 1 个**（只写一个 = 单速箱，见下）。齿比越大 = 轮上扭矩放大越多、该挡极速越低。
    # 挡数越多，相邻挡的步长（前/后比）越接近 1，换挡后转速掉得越少、引擎越贴近功率带。
    # 步长比越大，换挡后的"顿挫"越明显。
    "gears": [3.90, 2.88, 2.12, 1.56, 1.15, 0.85],
    # "final drive": 主减速比（差速器那一级的固定减速），把整个齿比谱整体拉高或压低。
    # 它是调**极速**最直接的旋钮：极速 = redline × 2π × 轮胎半径 / (60 × 末挡齿比 × final drive)。
    # 注意轮胎半径来自**轮胎配件**（"wheel radius"），所以同一套齿比换轮胎也会变极速。
    # 例：V8（redline 7000）+ 6.03 + 半径 0.35 → 184.6 km/h；换成半径 0.36 → 189.9 km/h。
    "final drive": 5.88,
    # "reverse ratio": 倒挡齿比。**只有绝对值参与计算**，负号只是"这一挡反向"的标记。
    # 绝对值越大倒挡越慢：按 -4.8 左右大致落在 30 km/h 上下。
    # 倒挡没有自动换挡，它是固定挡，不进挡位表。
    "reverse ratio": -5.39,
    # "shift time": 换挡耗时（**tick**）。这期间推力**降到 0**——完全断油，车在这几 tick 里只靠惯性滑行
    # （真实的"换挡动力中断"；见 docs/powertrain.md §2.3）。所以这个值是**纯损失**：写 4 就白丢 4 tick 的加速。
    # 想减少损失就把换挡做**快**（现代双离合方向），而不是靠保留部分推力。
    # 「只写一个齿比」= **单速箱**（电动车用）：自动挡逻辑照旧但永远换不出去，挡位只剩 R/N/D 三种，
    # 此时 "shift time" 无意义。单速箱要同时兼顾起步与极速，所以配它的引擎红线必须够高（见 trans_ele）。
    # 挡数越多越值得把换挡做快（现代双离合方向），否则换挡损失会吃掉多挡带来的收益。
    "shift time": 4

    # 【没有 "shift up" 字段】升挡转速是**从引擎自动算出来的**：取扭矩曲线的**功率峰值**
    # （即 torque × rpm 最大的转速），钳到红线以内。功率才是真正推动车加速的量，所以自动挡在功率
    # 峰值附近换挡最快。这样任意引擎配任意变速箱都不需要重新标一个换挡点。
    #
    # 挡位本身是**车速的纯函数**：每个挡算出"到达升挡转速时的车速"，车速超过就升挡。没有独立的
    # "降挡转速"字段——同一张表反着走就是降挡，也不需要滞回（同挡内受力不会反向，
    # 刹车时的降挡附加推力也压不过刹车力）。
  }
}

### 四种变速箱的定位

四者**极速相同**（都是把 190 km/h 定为目标反推 `final drive`），差别只在加速、重量与造价——
所以"换更高挡数的箱子"是一条**纯粹的升级路径**，不会牺牲极速。若想要不同的极速，改 `final drive` 即可。

| 配件 | 挡数 | `final drive` | 起步（V8，参考质量） | 0-100（V8） | 质量 | `shift time` |
| --- | --- | --- | --- | --- | --- | --- |
| `trans_4sp` | 4 | 5.26 | 0.58 g | 6.90 s | 70 | 6 |
| `trans_6sp` | 6 | 5.88 | 0.74 g | 6.35 s | 95 | 4 |
| `trans_8sp` | 8 | 6.41 | 0.79 g | 6.30 s | 115 | 3 |
| `trans_12sp` | 12 | 6.94 | 0.79 g | 6.20 s | 150 | 2 |
| `trans_ele` | **1（单速）** | 6.94 | —（见下） | —（配电动机 3.45 s） | 150 | 0 |

> **`trans_ele` 是单速箱**：只写一个齿比 1.96（总减速比 13.60），配 `electricmotor`（红线 **8475**）跑出极速 **84.6 km/h**（0.36 胎；2026-11-14 全族极速重新标定后）。
> 它带 `"condition": "electric"`，与电动机的 `requirement` 配对（见上一节）；用别的引擎配它会因为配对不成立而被判冲突。

> 起步值过去受一条**填写规则**约束（"1 挡齿比 × `final drive` 不能太大，否则起步加速度会超过约 0.8 g"）。
> **2026-11-23 起这条规则被模型取代**：纵向牵引力上限已经存在，推力超过轮胎抓地就**打滑**（轮子空转、
> 车慢慢走），不会再"不打滑地超抓地加速"。所以低挡齿比现在可以按性能填，超出抓地的那部分会被
> `applyTractionLimit` 削到打滑上限（见 [grade.md](grade.md) §6）。12 速的 1 挡齿比（3.5）比 8 速（3.8）
> 小，是历史标定，可以维持也可以按需调整。

# turbo_std（涡轮增压器配件）
# 涡轮**自己不产生动力**：它由废气驱动、把更多空气压进气缸，从而放大引擎的扭矩。
# 所以它是引擎扭矩的**倍率**，并且是带状态的——有迟滞、有起压点、有泄压平台。
{
  "id": "turbo_std",
  # tag 必须和底盘 "attachments" 里的 "turbocharger" 槽位对应
  "tag": "turbocharger",
  "mass": 35,
  "health": 5,
  "reliability": -0.1,
  "turbo": {
    # "boost": 满压时给扭矩加的倍率，0.45 = +45%。实际扭矩 = 曲线扭矩 × (1 + boost × 当前增压值)。
    # 增益是加在**齿轮之前**的，所以会被齿比放大——低挡的增益效果远大于高挡。
    "boost": 0.45,
    # "spin up ratio": 起压点，**写成红线的比例**而不是绝对转速。低于 `redline × 该值` 时排气能量
    # 不足，增压为 0（这就是"涡轮车低转肉"）。
    # 【为什么用比例】涡轮是独立配件，同一颗要能装到任何引擎上。写死 2500 rpm 的话，装在红线 6000 的
    # L6 上是 42% 处，装在红线 7000 的 V8 上就变成 36% 处——换台引擎就得重调一次涡轮。用比例则保证
    # 它永远落在**功率带里的同一个相对位置**。
    "spin up ratio": 0.42,
    # "full boost ratio": 满压点（同样是红线的比例）。到这里达到 "boost"，再往上由泄压阀持平。
    # 当前这组值在 L6（红线 6000）上 = 2520 / 4500 rpm，与旧版写死的 2500 / 4500 基本一致。
    "full boost ratio": 0.75,
    # "lag": 涡轮轴**建压**的一阶时间常数（**秒**）。踩下油门到增压建立需要这段时间，
    # 所以动力响应是"先等半秒、然后猛地来"，而不是自然吸气那样线性跟脚。
    # 另外：怠速时增压≈0，所以涡轮版**起步推力与自然吸气版几乎一样**，要起步猛得靠机械增压。
    # 写 0 = 皮带直驱（机械增压）：轴速直接跟着引擎转速，立刻有压。
    "lag": 0.4,
    # "dump lag": **歧管泄压**的一阶时间常数（秒），blow-off 放气那一侧。节气门一关（松脚）就把进气道放空。
    # 不写 = 0.1；0 = 瞬间泄光。机械增压泄得慢（出货数据 0.35），涡轮更快（0.12 / 0.07）。
    "dump lag": 0.12,
    # "coast": **涡轮轴惯性**（秒）：没有排气能量（松油门 / 换挡断扭）时，轴速靠惯性滑落的时间常数。
    # 这是"松一脚再踩，增压几乎立刻回来"的原因——歧管放空了，但轴还在转。不写 = 1.5。
    "coast": 1.6,
    # "shift drop": 换挡断扭期间节气门给压缩机的**开度**（0..1）。1 = 换挡完全不掉压；
    # 0 = 跟松油门一样关死（掉到底）。现代变速箱换挡会收一点油门，所以歧管只掉一部分，
    # 断扭一结束立刻弹回 → 仪表上"干脆地抖一下"。不写 = 0.5。
    "shift drop": 0.45
  }
}

### 配件配对规则：`requirement` / `condition`

有些配件只能**成对**出现——最典型的是电动机：它需要一只为电驱做的变速箱，而那只变速箱也只配电动机用。
用一个**互为配对**的声明来表达：

```jsonc
// 电动机（electricmotor）：我需要 transmission 槽位上的配件满足 "electric"
"requirement": {
  "attachment tag": "transmission",       // 我要哪个槽位
  "attachment condition": "electric"      // 那个槽位上必须带的条件
}

// 电驱变速箱（trans_ele）：我提供 "electric" 这个条件
"condition": "electric"
```

**规则是双向的，不只是一边要求一边满足：**

| 情形 | 结果 |
| --- | --- |
| 有 `requirement` ↔ 对方的 `condition` 正好对上 | ✅ 兼容 |
| 有 `requirement` + 对方**没有** `condition` | ❌ 不兼容（"有需求的配件不能和未达到情况的配件兼容"） |
| 有 `condition` + 对方**没有** `requirement` | ❌ 不兼容（"无需求配件不能和达到情况的配件兼容"） |
| 两边都**没有**声明 | ✅ 兼容（普通引擎配普通变速箱照旧） |
| 两边**都**有声明但条件对不上 | ❌ 不兼容 |

也就是：**一边的声明必须被另一边的声明接住**；什么都没声明的配件才是"百搭"的。

- `requirement` 是**对象**（`attachment tag` + `attachment condition`，两者都必填）；`condition` 是**字符串**。两者都是可选的，不写就是"无声明"。
- 校验是**按配件对该槽位**做的：`requirement` 指明了它指向哪个标签，所以不会牵连无关槽位（引擎要求变速箱，不会因为车上还装着轮子而被判冲突）。
- **设计台**会把不满足的槽位标红、并挡住"生成设计"；**resolve** 记录一条警告并把不匹配的配件丢弃（与 `incompatible` 的处理方式一致）。

### 配件自身的 `incompatible`

配件也可以声明自己**不能和哪些标签共存**——与配对规则独立，是"这件配件就是不要那种东西"：

```jsonc
// 电动机：不能和任何强制进气配件共存（电机没有废气，涡轮/机械增压都无从谈起）
"incompatible": [ "turbocharger" ]
```

- 里面填的是**标签**（不是配件 id）。任意一边声明了对方就算冲突——`A` 声明 `B`、或 `B` 声明 `A`，都会让这一对不成立，与底盘目录的规则一致。
- ⚠️ **注意有两个 `incompatible`，位置不同、含义不同**：

  | 位置 | 含义 |
  | --- | --- |
  | 底盘 `data/base/<id>.json` 的 `attachments.<标签>.incompatible` | **槽位**规则：装了这个槽位的配件之后，哪些标签的配件就不能再装（不关心具体装了哪件） |
  | 配件 `data/attachments/<类型>/<id>.json` 的 `incompatible` | **配件**规则：这一件配件自己拒绝哪些标签（槽位一无所知） |

- 与 `requirement`/`condition` 的区别：`requirement` 表达的是"我需要一个**带某条件**的搭档"（正向依赖），`incompatible` 表达的是"我不要**这类标签**"（负向排斥）。两者可以同时写。
- 设计台会把冲突双方都标红并挡住"生成设计"；**把鼠标移到配件名称上会提示"存在不兼容的配件：<标签>"**，
  里面列的是**标签**（与 `incompatible` 里填的值同一套写法），且只列设计里**真正选中**的那些件——声明了某个标签但车上没装它并不算冲突。
  `resolve` 记录警告并丢掉后到的那一件。

### 三种强制进气配件的定位

三者**共用同一个配件标签 `turbocharger`**（一个车只能装一件），差别在"什么时候有增压、迟滞多大、峰值多高"：

| 配件 | `boost` | 起压/满压（红线比例） | `lag`（轴建压） | `coast`（轴惯性） | `dump lag`（歧管泄压） | `shift drop` | 质量 | 定位 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `turbo_std` | 0.45 | 0.42 / 0.75 | 0.40 s | 1.6 s | 0.12 s | 0.45 | 35 | 单涡轮：便宜、轻，起压晚、迟滞明显 |
| `turbo_twin` | 0.52 | 0.28 / **0.62** | **0.22 s** | 1.2 s | **0.07 s** | 0.50 | 55 | 双涡轮：起压更早、迟滞减半、峰值最高、掉压最快 |
| `supercharger` | 0.34 | **0.08** / 0.45 | **0.00 s** | —（轴=引擎） | 0.35 s | 0.60 | 50 | 机械增压：**零迟滞**、怠速即建压，但峰值最低、泄压最慢 |

**`lag` 写 `0` 表示不迟滞**（轴速直接跟着引擎转速），这就是机械增压与涡轮的本质差别——皮带直驱，不存在排气吹涡轮的等待。
**`coast`** 是轴惯性（松油门后还在转多久，决定"再踩一脚增压多快回来"）；**`dump lag`** 是歧管泄压（越小小掉压越脆）；
**`shift drop`** 是换挡断扭期间节气门剩下的开度（1 = 不掉压）。

实测（V8 + `trans_6sp` + race 胎 0.36，整车约 3120~3175 kg）：

| 配件 | 起步 | 0-100 | 0-160 | 怠速增压 | 升挡后（4100 rpm）的增压 |
| --- | --- | --- | --- | --- | --- |
| 不装（自然吸气） | 0.742 g | 6.35 s | 15.10 s | 0 | — |
| `turbo_std` | 0.734 g | 4.95 s | 11.10 s | 0.00 | 0.50（掉得最多 → 最明显的"换挡空档"） |
| `turbo_twin` | 0.729 g | **4.70 s** | **10.60 s** | 0.00 | **0.90**（几乎不掉） |
| `supercharger` | 0.731 g | 5.05 s | 11.70 s | **0.09** | **1.00**（完全不掉） |

- 极速**三者完全相同**（2026-11-14 重新标定后是 **134.3 km/h**，见 [powertrain.md](powertrain.md) §4.4）——强制进气不改红线，极速只由齿比与红线决定。
- "升挡后的增压"这一列就是手感差异的来源：涡轮版升挡后增压回落、要等它重建，超车时能感觉到空档；机械增压没有这个过程，随踩随有。
- 机械增压**总成绩不是最好**（峰值低 + 最重），它买的是**响应**——这个差别在 0-100 数字上体现不出来，得实际开。

# balanced_suspension
{
  "id": "balanced_suspension",
  "tag": "suspension",
  # 悬挂系统原来这么重的吗
  "mass": 200,
  "health": 0,
  "reliability": 0,
  # 这里的"turning radius multiplier"是指底盘的转向半径乘的倍数，1为不变
  "turning radius multiplier":1,
  # 这里的"high-speed steering lock"为高速锁舵系统，"trigger speed ratio"为系统触发的速度百分比，也就是说在这里速度达到极速的50%以上将会触发系统，"max lock ratio"是指到达极速后玩家最大打舵的百分比，这里在极速的情况下只能达到原本的70%，打舵速度也要跟着同时消减，锁舵值从触发速度时的0到极速的最大值线性变化
  "high-speed steering lock":{
    "trigger speed ratio":0.5,
    "max lock ratio":0.7
  }
}

# --- 炮塔/武器是三层结构：底盘 -> 炮塔底座 -> 武器 ---
# 以前的写法是“底盘 -> 炮塔（模型+武器数据都在同一件配件上）”。现在拆成三层：
#   1. 底盘 data/base/<id>.json 的 attachments.<槽位标签>（如 "vertical turret"）只负责
#      挂点骨、index（对应座位的 "turret index"）、可选的外观 cover/hide 与可选的 traverse；
#   2. 炮塔底座配件（tag 对上底盘槽位，如 vertical_turret）自带模型，并可用 "attachments" 再声明
#      一个子槽（如 "medium weapon"）：子槽的 "bone" 指**底座模型自己的骨**（如 "barrel"）；
#   3. 每一层都可以提供 weapon 数组；最终 WeaponMount.weapons 是各层按顺序**拼接**（如 m808 的 2 把 + 轻武器 1 把 = index0 共 3 把）。每把武器保留自己那一层的 view/muzzle/crosshair/traverse；
#      子层没写的字段从父层继承（view 按 JSON 字段深合并，位置/轴向/稳定器/遮罩都可以只覆盖一部分）。
#   3. 武器配件（tag 对上子槽，如 "medium weapon"）提供 weapon 数组、view/muzzle/crosshair，
#      以及可选的 traverse 覆盖。它的模型画在底座模型的子骨上（炮管随底座 yaw + 自身 pitch）。
#
# 数据继承：每个字段按“最深一层写了谁就用谁”合并。转速/角度限制逐字段继承——
#   底盘槽位的 yawspeed/pitchspeed/yawlimits/pitchlimits
#     -> 底座配件的同名键
#       -> 武器配件的同名键（最优先）
# 例：vertical_turret 写 yawspeed/pitchspeed/yawlimits/pitchlimits；m41hmg 什么都不写 →
# 完全继承底座；xm250grn 自己写 yawspeed/pitchspeed/yawlimits/pitchlimits → 以 xm250grn 为准。
# view/muzzle/crosshair/weapon 同理：武器写了就用武器的，没写才回退到底座。
# 设计台会按这个树展开槽位：选中炮塔底座后，"medium weapon" 行才出现，并紧跟在它下面。

# vertical_turret（炮塔底座配件）
{
  "id": "vertical_turret",
  "tag": "vertical turret",
  "model": "default_vehicle:geo/appearance/vertical_turret.json",
  "texture": "default_vehicle:textures/appearance/turret_hmg.png",
  "mass": 15,
  "health": 20,
  "reliability": -0.05,
  # "storage"（可选）：**这个配件自己的货舱**，载具 GUI「存储」页会为它画一张卡片，点开是原版容器：
  #   "mini" = 9 格（发射器界面）、"medium" = 27 格（箱子）、"large" = 54 格（大箱子）；缺省 = 没有货舱。
  #   内容保存在载具实体上（随载具存档/移动），配件被打掉时原地掉落。
  "storage": "mini",
  # 底座自己的回转数据；武器的同名键会逐字段覆盖它
  "yawspeed": 180,
  "pitchspeed": 180,
  "yawlimits": [-180, 180],
  "pitchlimits": [-30, 60],
  "obb": [
    {"position": [0, 0, 0], "size": [1.5, 2, 1.5], "bone": "turret"}
  ],
  # 子槽：tag = "medium weapon"，bone = 底座模型里的炮管骨
  "attachments": {
    "medium weapon": {
      "bone": "barrel",
      # "keep view"（可选，缺省 false）：true = 挂在这个槽位的配件**不覆盖父级相机 view**
      #   （位置/开镜/稳定器/遮罩都保持父级），适合副武器沿用主炮瞄具；muzzle/crosshair 仍用配件自己的。
      #   写在底盘槽位或零件的子槽都可以；不写 = 最深一层有 view 的配件生效。
      "keep view": false,
      # "cover"（可选）：本槽位**强制覆盖**所装配件参数，优先级最高。
      #   traverse 字段（yawspeed/pitchspeed/yawlimits/pitchlimits）直接覆盖配件转速/限位；
      #   view 字段可直接写（position/axial/hide hand/hide inventory/zoom distance/canzoom…），
      #   也可写 "view": {...}（screen cover/sound/stabilizer 等）；只覆盖写到的字段，其余继承配件。
      #   子槽 cover 只作用于挂在该槽位的配件（其子级继续继承）；底盘/顶层槽 cover 作用于整站。
      #   "attachments": {...}（可选）：给**挂在本槽位的配件额外开子槽**（键/写法与配件的
      #     "attachments" 完全一样，同一个解析器）。槽位写了同名标签就**覆盖**配件自己的那一条
      #     （cover = 强制）。用途见底盘 m808 的 "extra seats"：装座位架时额外露出一个
      #     "light weapon" 槽，绑到**底盘骨** "turret2_weapon"（迷你炮塔的武器骨），
      #     于是没装迷你炮塔也能把轻武器架在那个位置。
      #     · 骨名先在**父配件自己的模型**里找；找不到再到**底盘模型**里找（所以底盘上的
      #       "turret2_weapon" 这种骨可用）。OBB 锚点随之落在该底盘骨上（yaw 绕本站的挂点骨、
      #       pitch 绕该骨）。
      #     · 只有**底盘槽位**的 cover.attachments 会生效（子槽里写它不会被注入）。
      #     · 同一个子标签被多处方提供时的优先级：cover 注入的**压过**配件自己写的；同类之间
      #       仍取层级最深的那一个（见 PackManager.findParentKey）。
      #     · 如果这个标签**同时是一级槽位**（如 m808 既有一级 "light weapon" 槽，又在
      #       "extra seats" 的 cover 里写了 "light weapon"）：覆盖它的槽位**装着东西时**，
      #       一级槽位被**遮蔽**，配件改挂到覆盖槽位下（用 cover 那份 bone/参数）；覆盖槽位空出来
      #       就自动回到一级槽位。所以同一把武器可以有两个备选落点，由装配关系决定用哪个。
      #     · 注入出来的槽位里的武器属于**本槽位 `index` 那一条武器站**，与其它挂载**互相独立**：
      #       各有自己的瞄准角、转速/限位、热量、OBB、声音、模型。所以每个挂载要给不同的 `index`
      #       （m808 的 "extra seats" 用 `"index": 1`），否则两条站抢同一个炮手（会告警）。
      #       每条站**各自瞄准**：每个炮手（座位 `"turret index"` 对上站号）的瞄准请求只驱动自己那条站，
      "cover": {
        "hide hand": true,
        "hide inventory": true,
        "zoom distance": 1.5,
        "view": {
          "screen cover": {
            "default texture": ["default_vehicle:textures/hud/m808_screen.png"],
            "stretch": true
          }
        },
        "attachments": {
          "light weapon": {
            "bone": "turret2_weapon",
            "visibility": true,
            "keep view": true,
            "cover": {"yawspeed": 180, "pitchspeed": 180, "yawlimits": [-120, 120], "pitchlimits": [-15, 60]}
          }
        }
      },
      "visibility": true,
      "nonessential": true
    }
  }
}

# m41hmg（武器类配件：挂在炮塔底座的 "medium weapon" 子槽）
{
  "id": "m41hmg",
  # tag 对应炮塔底座的 "attachments" 子槽标签，而不是底盘的一级槽位
  "tag": "medium weapon",
  "model": "default_vehicle:geo/appearance/turret_hmg.json",
  "texture": "default_vehicle:textures/appearance/turret_hmg.png",
  # "crosshair"（炮手 HUD 准心）：**对象形式**，不再是"画在弹着点上的投影准心"，而是**以屏幕中心为圆心扩散**的准心。
  #   "center dot"：屏幕正中那个固定点（标炮手正在瞄的方向，第三人称也有）；不填 → 模组自带通用点。
  #   "outer"     ：扩散件。way = "x-cross"（四角件 left-top / right-top / left-bottom / right-bottom）
  #                 或 "horizontal"（左右件 left / right，数据里拼作 "horziontal" 也能用）。
  #                 每件按**自己贴图的原尺寸**画；零偏差时各件正好拼回原准心。扩散用**统一半径**
  #                 （= 屏幕中心到预测弹着点的距离，各件共用同一个值），所以各件始终落在**同一个圆**上，
  #                 张开时是一圈圆环而不是被拉成长方形；整体半径膨胀到原来的投影距离。
  #                 件名里的 left/right/top/bottom 决定它往哪边推，所以新增排布只需写数据。
  "crosshair": {
    "center dot": "default_vehicle:textures/hud/center_dot1.png",
    "outer": {
      "way": "x-cross",
      "left-top": "default_vehicle:textures/hud/crosshair_hmg1.png",
      "right-top": "default_vehicle:textures/hud/crosshair_hmg2.png",
      "left-bottom": "default_vehicle:textures/hud/crosshair_hmg4.png",
      "right-bottom": "default_vehicle:textures/hud/crosshair_hmg3.png"
    }
  },
  # 旧写法仍兼容："crosshair" 直接给一个贴图路径 = 画在弹着点上的单张投影准心；
  # "crosshair center dot" 仍可作为独立的固定中心点（"crosshair" 对象里的 "center dot" 优先）。
  # ⚠️ 贴图走**包资产**：文件要放在 `<pack>/assets/<命名空间>/textures/hud/` 下，路径要带 `textures/` 与 `.png`。
  "mass": 100,
  "health": 20,
  "reliability": -0.1,
  # "animation"：本配件的 GeckoLib 动画文件（缺省=没有动画）。它的 clip 名由下面的 "animation info" 指定。
  "animation": "default_vehicle:animations/turret_hmg.animation.json",
  # "animation info"（可选）：**动画的唯一数据入口**。它决定两件事——
  #   ① 状态 → clip 名的映射（idle / fire / reload）；
  #   ② 这个模型**允许跟随哪几条瞄准轴**（"roll yaw" = 顶层骨吃炮塔水平回转；
  #      "roll pitch" = 名字以 "barrel" 开头的**直接子骨**吃炮管俯仰）。
  #   这两个轴以前是硬编码进代码的（所有炮塔底座都转、所有武器都被摆），现在**由数据说了算**：
  #   写 "roll yaw": false 就是"底座不跟转"（固定炮座/装饰件），写 "roll pitch": false 就是
  #   "只水平转、不俯仰"（固定仰角的发射架）。不写这个键 = 继承上一层；整条链都没写 = 都允许（旧行为）。
  #   完整字段、层级合并规则与常见坑见 [animation-info.md](animation-info.md)。
  "animation info": {
    # 状态 clip 名，写的是**动画文件里的 clip 名**（不是固定关键字）。每项都可单独省略：
    #   "idle"   —— 不射击时的循环 clip（缺省回退 "idle"）
    #   "fire"   —— 扣扳机时播放。clip 自己写了 "loop": true 就按住扳机循环；
    #              没写 loop（一次性 clip）则**每发重放一次**，不会在扳机按住期间反复甩动。
    #   "reload" —— 装填时播放，**由同步过来的装填进度 0..1 直接驱动 clip 时间轴**，
    #              所以 clip 长度不用和 "reload time" 对齐，装填完 clip 也正好走完。
    "idle": "idle",
    "fire": "fire",
    "reload": "reload",
    # 瞄准轴授权：true/缺省 = 跟随；false = 锁死在该轴（"roll yaw" 锁死 = 该件不随炮塔水平转）
    "roll yaw": true,
    "roll pitch": true
  },

  # --- 炮塔回转（度/秒，以及角度限制）——可选覆盖 ---
  # 本配件完全不写这些键 → 继承炮塔底座的 yawspeed/pitchspeed/yawlimits/pitchlimits。
  # 只写其中一部分也可以：例如只写 "yawspeed": 90，则转速用 90，角度仍继承底座。
  # 写成 0 表示不限制、直接跟手（旧行为）。
  # "yawlimits" 是相对车头的 [最小,最大]；"pitchlimits" 向上为正。
  # 完整覆盖示例见 xm250grn（它自己写了 90/90、[-15,15]、[0,10]）。

  # "view"是炮手相机机位（相对炮塔原点，即底盘炮塔挂点骨骼的pivot）；"first-person offset"用于第一人称，
  # "third-person offset"用于第三人称环绕机位。
  # 单位是**格（1 = 1 格）**，不是模型单位/16；+Y 向上，+Z 向前。完整字段、轴向链、回退规则、
  # 常见坑见 [turret-view.md](turret-view.md)。
  # ⚠️ "view" 是**整对象子件优先**：武器写了 view 就用武器的，没写才回退到底座的 view；不是逐字段合并。
  #    不写 view（或写了但缺对应的 offset）＝该 offset 不覆盖，用该座自己的视角
  #    （座位 JSON 里的 "advanced first-person offset" / "advanced third-person offset"，见
  #    docs/m12datasample.md）。两个 offset 各自独立判断，所以"只写第一人称、第三人称沿用座位"是合法的。
  #    例：xm250grn 的 view 只写 canzoom/zoom distance，没有 position → 眼睛仍用座位机位，但右键能开镜。
  # "stabilizer": true（可选，写在 view 顶层）→ 炮塔稳定器：视角不跟车体速度方向/俯仰/滚转/伤害抖动/
  #    速度 FOV，炮塔保持世界朝向。详见 [turret-view.md](turret-view.md#7-稳定器stabilizer)。
  # "screen cover"（可选，写在 first-person offset 内）：第一人称镜筒遮罩。对象写法：
  #    {"default texture": "..." 或 ["...","..."], "zoom texture": "", "stretch": true, "zoom stretch": false}
  #    多个贴图按列表叠加，**索引 0 在最上层**（从末尾往 0 画）；zoom texture 在开镜 0.25s 内淡入；只在第一人称绘制；透明区域露世界；
  #    先画遮罩再画准心。详见 [turret-view.md](turret-view.md#53-屏幕遮罩screen-cover)。
  # "sound"（可选，写在 first-person offset 内）：右键开关镜的音效：
  #    {"zoomin":"...sounds/hud/zoomin", "zoomout":"...sounds/hud/zoomout", "volume":1}
  #    .ogg 放包 assets/<ns>/sounds/...，不需要 sounds.json。
  # "hide hand" / "hide inventory"（可选，写在 first-person offset 内）：第一人称隐藏手/手持物，
  #    以及快捷栏、经验条/等级、选中物品名。只对本地炮手第一人称生效，不禁用物品栏界面。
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
  },
  # "muzzle"是枪口点（同样相对炮塔原点），子弹从这里生成；开火时用"view"/"muzzle"的轴向链跟着炮塔实际朝向走
  "muzzle": {
    "position": [0, 2, 1.5],
    "axial rotation": true,
    "axial yaw": [0, 0, 0],
    "axial pitch": [0, 1.25, 1]
  },
  # "weapon"数组里的每一项是一门武器；炮手按 V 循环选择，选中项驱动开火/弹道/热量和右上角武器 HUD，字段含义见下
  "weapon": [
    {
      "ammo": "large_caliber_bullet",
      # rpm: 每分钟射速，决定两发之间的间隔（1200/rpm tick）
      "rpm": 600,
      # 可选连射加速（三项通常一起写）：
      #   "rpm start"：连射第一发的射速；
      #   "rpm per shot"：每开一枪增加的射速，最高到 "rpm"；
      #   "rpm cooldown"：不处于连射状态（松扳机/过热）时每 tick 回落的射速，最低回到 "rpm start"。
      # 达到 "rpm" 后，只要连射还在继续，就保持满射速、不再扣 rpm cooldown；直到松扳机、过热、
      # 弹匣/弹链打空、切武器等连射结束，才开始回落。
      # 不写这三项 = 固定 "rpm" 射速。
      "rpm start": 300,
      "rpm per shot": 60,
      "rpm cooldown": 20,
      # "heat per shot": 每发增加的热度；"heat": 过热阈值；"cooldown": 每tick散掉的热度
      # “每tick”是字面意思——开火也照散，扳机按住不停。所以每发的净热量是
      # heat per shot - cooldown × 每发间隔(1200/rpm tick)：
      # 只要 cooldown ≥ heat per shot / 每发间隔，这杆枪边打边散、永远到不了 heat 阈值；
      # 想让它能过热就得把 cooldown 调小。打满后锁定，必须回到 0 才能再开火
      "heat per shot": 1,
      "heat": 100,
      "cooldown": 1,
      "damage": 6,
      "initial speed": 1000,
      # "spread": 每发在锥形内的最大随机偏角（度，每轴）
      "spread": 3,
      # "range": 弹丸飞行的最大距离（米），伤害从"decay start"处开始线性衰减到"range"处为0
      "range": 128,
      "decay start": 64,
      # "magazine type": 供弹方式（"chain" 弹链 / "ammo rack" 弹匣架）。
      #   "ammo rack" = 自装填弹匣架：不需要炮手、不需要背包弹药，静默自动补弹；
      #   即使没被选中或无人操控也会继续装填，HUD 备弹显示 INF。
      #   其它弹匣类型（如不写）仍从炮手背包扣弹，无人时暂停。
      "magazine type": "chain",
      # "magazine index"（可选，缺省 -1）：相同非负 index 的武器共用一个弹匣井；在它们之间切换会
      # 清空弹匣并按新武器重新装填（reload time 计时）。不写/-1 = 各自独立弹匣，切换时保留各自余弹。
      # "magazine size": 弹匣容量。写了这个字段（>0）这杆枪才变成弹匣供弹：开火从弹匣里扣，
      # 打完按 magazine type 的规则装回去；不写则维持弹链供弹（每发直接从背包扣，即上面 chain 的行为）
      "magazine size": 6,
      # "reload time": 每个装填周期耗时，单位是 tick（注意与 "life" 的秒不同）
      "reload time": 20,
      # "reload amount": 每个装填周期压进弹匣的发数
      "reload amount": 1,
      # 弹匣供弹时：只要弹匣不满就自动装填，装填与开火互不干扰——开火既不打断装填周期、
      # 也不妨碍下一个周期开始；弹匣里剩的弹随时能打出去，打空则哑火等装填。
      # 所以按住扳机时，打空后的持续射速由 "reload time" 决定（6 发弹匣 / 20 tick = 1 发每秒），
      # 想拉开"打一轮、歇一下"的节奏就调大 "reload time" 或调小 "magazine size"。
      # 载具造出来时弹匣是满的；创造模式同样扣弹匣、同样装填，只是弹药凭空来，方便测试；
      # "ammo rack" 无人/未选中也自装填；其它弹匣类型无人时暂停等待
      # "fire mode" 决定"扳机怎么变成子弹"，三选一：
      #   "automatic"（缺省）按住扳机持续射击，射速由 "rpm" 决定；
      #   "single" / "semi" 一次扳机只出一发，必须松手再按才能打下一发；
      #   "rapid" **点射**：一次扳机按 "rapid number" 发一轮齐射（按 "rpm" 的间隔连打），打完就停，
      #           扳机按住不放也不会继续；**必须松手再按**才开始下一轮。
      #   ⚠️ "rapid" 的"一轮"是**按一下扳机就承诺打完的**：中途松手不会打断这一轮（按下去的那一下就
      #      已经决定打完），但弹药打空或过热会**当场**结束这一轮（不会卡在"半轮"里等装填）。
      #   ⚠️ "rapid number" 只对 "rapid" 有意义；不写或 ≤0 都按 **1** 发处理（等同 "single"），
      #      所以旧数据里没有这个键也不会有行为变化。
      "fire mode": "automatic",
      # "rapid number": "fire mode":"rapid" 时一轮齐射的发数（例：2 = 一次扳机两连发）。只用 "rapid" 读它
      "rapid number": 2,
      # "life": 弹丸存活秒数
      "life": 1,
      # "texture"（可选）：弹丸贴图/大小、枪口闪光，以及右上角武器 HUD 的图标
      #   "entity_texture" 飞行中的弹丸贴图；"texture_size" 半径（格）
      #   "flash_texture"/"flash_size" 枪口闪光
      #   "hud texture" 武器 HUD 图标（标准 128×48）：当前武器按 0.5×（64×24）绘制；下一把武器再按 0.7×；当前图标下方显示装弹/备弹（弹链只显示备弹，>9999 或创造 = INF）
      #                 右对齐贴在上方（当前图标右上角 = 下一图标右下角）
      "texture": {
        "entity_texture": "default_vehicle:textures/weapon/shell.png",
        "texture_size": 1,
        "flash_texture": "default_vehicle:textures/weapon/flash.png",
        "flash_size": 0.5,
        "hud texture": "default_vehicle:textures/hud/m808_ap.png"
      },
      # "explosion"（可选）: 弹丸命中时额外产生一次爆炸，不写则只有动能直击
      "explosion": {
        # "radius": 爆炸威力，走原版爆炸语义：伤害/击退作用球半径为 radius*2 格，破方块范围约等于 radius
        "radius": 2,
        # "damage": 作用球内每个实体受到的固定伤害（不随距离衰减，也不是原版那条随半径放大的曲线）
        "damage": 10,
        # "knockback": 原版爆炸击退强度倍率，1 = 原版强度
        "knockback": 1,
        # "destroy blocks": 是否破坏地形；false 则只造成伤害与击退，方块不受影响
        "destroy blocks": true
      }
    }
  ]
}

# balanced_electronic_devices
{
  "id": "balanced_electronic_devices",
  "tag": "balanced electronic devices",
  "mass": 10,
  "health": -30,
  "reliability": 0.1,
  # "electronic stability"电子稳定系统用于在玩家甩尾时检测玩家速度与方向的角度对主动正打方向进行锁舵限制，注意反打方向不受影响，数值之间线性变化，第一个数值必须为"sensitivity":1
  "electronic stability":[
    {"angle":20, "sensitivity":1},
    {"angle":25, "sensitivity":0.3},
    {"angle":35, "sensitivity":0.3},
    {"angle":40, "sensitivity":0.5}
  ]

}

# halo_electronic_devices（光环电子设备）
{
  "id": "halo_electronic_devices",
  "tag": "electronic devices",
  "icon":"default_vehicle:textures/hud/sensitive.png",
  "mass": 10,
  "health": -30,
  "reliability": 0.1,
  # "steer with view": true —— 光环式视角转向。装上后驾驶员不再用 A/D 打方向，改用鼠标准星朝向：
  # 车头朝视角方向追（受车速/转弯半径限制，静止时轮式车不会原地打转）；W = 油门、S = 刹车/倒车，
  # 倒车时车头仍朝视角方向、车往反方向退；A/D 失效；高速时鼠标视角不再被速度方向自动拉回。
  # 没装这个配件（或写成 false）时维持原 A/D 转向。履带车同样适用（双流变速箱静止时可原地转向）。
  # 详见 docs/new-physics.md §13。
  "steer with view": true,
  "electronic stability":[
    {"angle":5, "sensitivity":1},
    {"angle":25, "sensitivity":0.7},
    {"angle":45, "sensitivity":0.9}
  ],
  "recipe":[
    "minecraft:redstone 18",
    "minecraft:gold_ingot 2"
  ]
}

# 动力总成填写检查清单（engine / gearbox / turbo）
#
# 单位是自洽的，整条链不需要任何换算系数：
#   mass 用 kg、扭矩用 N·m、轮半径用米 → N·m × 传动比 / m = N，N / kg = m/s²。km/h 只出现在设计台和 HUD。
#
# 推导极速与起步扭矩（按目标反推，比试出来的快）：
#   final drive = redline × 2π × 轮胎半径 × 3.6 / (60 × 目标极速kmh × 末挡齿比)
#   起步扭矩     = 目标起步加速度 × 3000 × 轮胎半径 / (1挡齿比 × final drive)     # 参考质量 3000kg
#
# 注意极速同时受**轮胎半径**影响（它来自轮胎配件），所以反推 final drive 时要先定好用哪条轮胎；
# 而且换一套轮胎就会改变实际极速。建议按**最大的那条轮胎**算，确保不超过下面的极速上限。
#
# 硬性约束：
#   1) 扭矩曲线第一个节点的 rpm <= "idle rpm"（否则起步查到的是首节点值）
#   2) "gears" 至少 2 个且都 > 0；"reverse ratio" 非 0；"final drive" > 0；轮胎 "wheel radius" > 0
#   3) 极速建议 **不超过 200 km/h**（地面载具的世界尺度撑不住更快）。超了会在解析时记一条告警日志。
#   4) 起步推力可以超过抓地——**那会变成打滑**（轮子空转、车慢慢走），不会再"不打滑地超抓地加速"。
#      想知道某台引擎在某条胎上会不会起步空转，看 docs/grade.md §6.2 的表，或直接跑 tools/SlipProbe。
#      想让它"不空转"，要么换抓地更高的胎，要么降低底盘 "engine efficiency"。
#
# （升挡转速不需要填，也不用校验——它是从引擎扭矩曲线算出来的，必然 <= 红线。）
#
# 配平提示：旧的 "acceleration phase" 曲线是单调下降的，而带齿比的模型是锯齿状的
# （每挡内加速度随转速上升、换挡掉一截），所以**两者不可能精确对上**。起步、极速、0-100 能配平，
# 中段瞬时曲线会对不上约 ±25%。想减小偏差就用更多、更密的挡位（6 挡、步长比 ≈0.82）。
