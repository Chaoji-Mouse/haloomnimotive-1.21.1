# 这个是以m12base的data作为示范的vehicle_wheel类载具填写规范
# 以下是原代码+注释
{
  "id": "m12",
  "model": "default_vehicle:geo/m12.geo.json",
  "texture": "default_vehicle:textures/entity/m12.png",
  "animation": "default_vehicle:animations/m12.animation.json",
  # "mass"为载具底盘物理数值，并不是载具最终数值，"mass"将影响载具加速、减速/甩尾时速度衰减、甩尾时转向的惯性与阻力
  "mass":2345,
  # "health"数值同上，并不是最终数值，而是底盘基础数据，最终数据以最终所有配件之和，以下数据同理
  "health":100,
  # "realiability"数值为载具的伤害减免率，最终伤害减免率数值按照"realiability"远程或未知x1、近战x0.8、爆炸x0.2计算，数值可以为负，为负时载具将获得更大的伤害，但数值不能大于正100
  "reliability":0.5,
  # "physics"为底盘使用的实体，也可以说是载具的类
  "physics": "vehicle_wheel",
  # "turning radius"是指载具在不锁舵且不考虑甩尾的理想情况下的转向半径，并不是最终值，后续可以通过配件与调教更改
  "turning radius": 8,
  # "tank size"为底盘油箱容量（基础值），供燃料系统使用；最终值同样为底盘 + 配件之和,对于液体燃料来说单位是mb，对于电力燃料来说单位是 ---这个还没想好---
  "tank size": 1000,
  # "engine efficiency"是**传动效率**（值不能为负），最终乘在**轮上力**上：
  #     轮上力 = 引擎扭矩 × 传动比 × engine efficiency / 轮胎半径
  # 所以它只影响**加速快慢**，**不再限制极速**——极速由齿比（变速箱 final drive）、引擎红线、轮胎半径共同决定。
  # 现实中传动系（变速箱齿轮 + 传动轴 + 差速器）大约有 10~15% 的损失，所以合理取值是 0.85~0.90；
  # 想要"低效率底盘"做差异化可以更低（如 0.7~0.8），同样的引擎装上去会明显更肉。
  # 注意它**只影响动力总成那条路**；如果这辆车没装变速箱（走 "acceleration phase" 回退曲线），
  # 它仍按旧语义缩放曲线的速度节点与油耗（见 docs/powertrain.md §5.2 的语义变更说明）。
  "engine efficiency":1,
  # 底盘一次性音效（"sound"）。每个值都是**包内的目录**，系统枚举其中的 .ogg 并**随机挑一个**播放 ——
  # 想加变化就往目录里多丢文件，不需要改 JSON。目录不存在或没有 .ogg ＝ 该事件静音。
  #   触发时机：crash/hurt = 撞墙（水平碰撞上升沿，撞击速度 ≥ 4 m/s）
  #             fall       = 落地（下落速度 ≥ 4 m/s）
  #   "hurt" 是**加权**列表：先按 persent 权重挑一个目录，再从该目录随机挑文件，用于区分"蹭一下"与
  #   "撞狠了"。persent 是**相对权重**（不必和为 1；0 或负数 = 永不选中），下面 0.05:1 实测约 4.9%:95.1%。
  #   这些音效在**客户端本地判定**（包音频没有注册，服务端广播会被原版静默丢弃），详见 docs/engine-sound.md §7。
  #   摔落伤害由底盘统一处理：落地速度 ≥ 6 m/s 时 伤害 = 0.12 × (v-6)²（随速度平方增长）。
  #   ⚠️ 这里**只放撞击与摔落**。轮胎的**打滑**声写在**轮胎配件**上
  #      （data/attachments/wheel/<id>.json 的 sound.file）—— 因为轮胎才是打滑的那一个。
  #      见 docs/engine-sound.md §7.1 / §7.2。
  "sound": {
    "fall":  "default_vehicle:sounds/appearance/hit",
    "crash": "default_vehicle:sounds/appearance/crash",
    "hurt": [
      { "persent": 0.05, "file": "default_vehicle:sounds/appearance/hit"   },
      { "persent": 1,    "file": "default_vehicle:sounds/appearance/crash" }
    ]
  },
  # 车灯屏幕辉光（"light_bloom"）：以**屏幕空间**贴图的形式绘制在 HUD 上，不在世界里放 billboard。
  # 每组是一批共享同一张纹理与条件的灯骨；bone 可以写单个骨骼名，也可以写数组。
  #   "size"               —— 纹理原始像素的倍率（最终还会乘全局屏幕系数与下面的距离/角度衰减）
  #   "texture"            —— 包内 PNG；纹理可以是任意分辨率，宽高比会保留
  #   "pitch angle range"  —— 俯仰方向的**半角**（度）：相机偏离灯线达到该角度时降到 0
  #   "yaw angle range"    —— 偏航方向的**半角**（度）；两轴相乘，所以越靠边缘/角落越小
  #   "line direction"     —— 灯的朝向（车体局部 yaw，度）：0 = 车头方向，180 = 车尾方向
  #   "line pitch"         —— 灯的朝向（车体局部 pitch，度）：正 = 向上
  #   "distance"           —— 最大可见距离（格）；尺寸随距离线性降到 0
  #   "condition"          —— driving / braking（兼容旧拼写 breaking）/ reversing /
  #                           turning left / turning right，**任一为真**即显示；
  #                           braking = 前进时的 S 刹车、倒车时的 W 刹车，或手刹（停下也成立）；
  #                           不写 condition = 始终显示，写了但全部 false = 从不显示
  # 角度是「灯到相机」的方向与 line direction/line pitch 的夹角；因此车头灯只在车前方可见、尾灯只在
  # 车后方可见，侧面看会淡出，而不是隔着车体亮。被方块遮挡时不画（车体本身不算遮挡）。
  # 车灯位置来自 base geo 骨骼的**自身 pivot**（GeckoLib 的 pivot 是模型空间绝对坐标，不累加父链；
  # 渲染单位 1/16 格），并跟随车体 yaw 与视觉 pitch/roll。
  "light_bloom":[
    {
      "bone":["light1","light2","light3","light4","light5","light6"],
      "size":1,
      "texture":"default_vehicle:textures/bloom/white_bloom.png",
      "pitch angle range":30,
      "yaw angle range":30,
      "line direction":0,
      "line pitch":0,
      "distance":64,
      "condition":{
        "driving":true,
        "breaking":true,
        "reversing":true,
        "turning left":true,
        "turning right":true
      }
    }
  ],
  # 原版碰撞箱（"hitbox"）：**游戏真正用来挡住载具的那个盒**——撞墙、上台阶、F3+B 显示的白色盒都是它。
  # 与下面的 "obb" 各司其职，且**故意允许两者不一致**（见本文件后面的 OBB 段）：
  #   · "hitbox"（本节）= 原版方形盒，**不随车头旋转**，决定载具**被什么挡住**、能钻过多宽多高的缝；
  #   · "obb"（下文）= 车体真实外形，随车体旋转/倾斜，决定载具**撞碎什么方块**、**子弹打中哪里**、**碾压谁**。
  # 字段（数组的第一个合法条目生效；目前一车只有一个原版盒，多写会告警并忽略）：
  #   "size"   —— 底面**边长**（x 与 z 相同，原版盒就是方形），格
  #   "height" —— 盒高，格；盒**底面贴在实体自身的 Y 上**（即 getY() 就是车底），所以 height 只向上长
  # 示例 m12 是 2.5×2.5（车体比原来硬编码的 2.0×2.2 更大），m274 是 1.5×1.25（更小巧，能钻更窄的缝）。
  # 不写 / 写空 / 整段写坏 → 回退 **2.0 × 2.2**（本字段出现之前实体硬编码的那个盒），旧包行为不变。
  # 数值上限 4.0 格（超出会被夹到 4.0 并告警）：原版在盒子的宽或高**超过 4 格**时不再帮载具"挤出地形"，
  # 再大就可能长进方块里且无人处理。
  # ⚠️ 这个盒**参与移动解算**，改它等于改手感：变大 = 更容易被墙挡住、更难钻缝；变小 = 更容易挤过去。
  #    （"obb" 变大不会让车更容易被挡住，它只管破坏/命中。）
  "hitbox":[
    {"height":2.5,"size":2.5}
  ],
  # "attachments"中填入此底盘允许的配件与在此底盘上配件的属性
  "attachments": {
   # 轮胎类计划拥有3种标签"small wheel""medium wheel""large wheel"
   # 轮胎配件要较为特殊，在bone属性中需要填入6个属性的骨骼，"left front steering wheel""right front steering wheel"为前转向轮，车轮将根据载具输入方向进行转动，转动最大角度值由载具转向半径决定，"left rear steering wheel""right rear steering wheel"为后转向轮，与前转向轮一样，但是旋转方向要与其相反，"left wheel""right wheel"就是正常的非转向轮，关于左右问题，默认轮胎模型是右侧轮胎，进行左右区分方便针对性旋转左侧轮胎避免左侧轮胎出现错位与内外相反
    "medium wheel":{
      "bone":{
        "left front steering wheel":"wheelL0Turn",
        "right front steering wheel":"wheelR0Turn",
        "left rear steering wheel":"wheelL1",
        "right rear steering wheel":"wheelR1",
        "left wheel":"",
        "right wheel":""
      },
   # 一般来说配件对底盘应该拥有"bone""appearance cover""visibility"属性，其中"bone"属性为配件模型应该绑定的位置，"appearance cover"为外观覆盖，填入的骨骼将不论配件模型进行显示，一般作为链接模型如轮胎底盘之间的链接或某些情况下炮台的底座，搭配将"visibility"设置为false将配件模型隐藏可以做到外观覆盖功能，在下面的"electronic devices"中使用了这个技巧
   # "appearance cover" 可以写**一个骨骼名**，也可以写**骨骼名数组**（如 m274 的 "mini turret" 槽位同时覆盖
   # "turret" 与 "lancher_base"）。空字符串 = 不覆盖任何骨骼。
   # ⚠️ **覆盖是"整棵子树"**：写一个骨骼名，等于把**它和它下面的全部子骨骼**一起显示。因为一个外观"部件"
   #    （轮胎托架、炮塔座圈）的几何体往往挂在具名骨骼的下一层甚至更深——m274 自己的轮胎是
   #   `wheel` → `wheelL*Turn` → `bone2..bone17`，炮管是 `turret` → `barrel`。只显示具名骨骼本身
   #   （或只到直接子级）会把托架画出来、部件本体却一个方块都不显示。
   # "appearance hide" 是它的**反面**，可选：写在这里的骨骼会在**该槽位装上配件时被隐藏**（同样**连同
   # 整棵子树**）。它**优先于** "appearance cover" 与底盘 "default appearance" —— 这正是它的用途：那些
   # 本来属于底盘默认外观、却被配件占位的骨骼。示例（m274）：底盘默认显示挡风玻璃 "glass"，装上
   # "mini turret" 后该处被炮塔占据，于是把 "glass" 隐藏。同样是**一个名字或一个数组**。
   # 判定的完整顺序（`VehicleWheelModel.applyAppearanceToBone`）：
   #   "appearance hide" 命中 → 隐藏；否则处于**被隐藏的**子树内 → 隐藏；否则处于**被显示**的子树内 → 显示；
   #   否则按 "default appearance" / 绑定骨判定，谁都没提到就隐藏。
      "appearance cover":"wheel",
   # ⚠️ "visibility" 决定**配件自己的模型画不画**，与 "appearance cover"（底盘骨骼显不显示）是两件事：
   #    true  = 画配件模型（轮胎/炮塔/保险杠的模型来自配件 geo）→ 这是绝大多数槽位要的
   #    false = 不画配件模型，外观完全由底盘的骨骼提供（引擎/变速箱这类内部件，
   #            或像 m274 的 "mini turret" 那样整块外观就在底盘模型里的槽位）
   #    缺省 = 有 "bone"（或轮胎的骨骼映射）时为 true，否则为 false。
   # 踩过的坑：m274 的 "medium wheel" 一度写成 false，于是**底盘照常渲染、轮胎模型却完全不出现**
   # （底盘的 "wheel" 骨骼里只有悬挂/轮轴那些小方块，轮胎本体在配件 geo 里）——两者看起来都"没错"，
   # 排查时先看这个开关。
      "visibility":true,
   # "number"是指轮胎数量用于计算轮胎质量与配方花费
      "number":4
    },
# "vertical turret"为通用立式炮台标签，任何配件都可以使用"override"覆写其属性，这里没示例，但是通常会在炮塔用到
    "vertical turret":{
      "bone":"turret",
      "visibility":true,
   # "incompatible"是指不兼容的配件标签，而不是不兼容的单个配件，请与"black list"进行区分，"incompatible"是指装载此配件后无法兼容以下标签的配件
      "incompatible":[
        "extra seats"
      ],
   # "nonessential"标记该配件是否非必需（true = 非必需，缺少不影响载具正常装配/出场）
      "nonessential":true,
   # "index"是该标签在底盘上的**槽位号**（同底盘内唯一）。座位里的 "turret index" 对应这个号，
   # 决定"坐进哪个座位的人能操作这个槽位的武器"。没有炮塔类武器的底盘可以不填。
      "index":0
    },
    "extra seats":{
   # 允许多个配件绑定同一个骨骼
      "bone":"turret",
      "appearance cover":"",
      "visibility":true,
      "incompatible":[
        "vertical turret",
        "electronic devices"
      ],
      "nonessential":true
    },
    "car engine":{
      "visibility":false
    },
   # 变速箱与涡轮增压器槽位：内部件、无模型，与引擎同型。两者都是**可选**的：
   # 引擎 + 变速箱同时装备时载具才走扭矩/齿比模型，缺任何一个都回退到引擎的 "acceleration phase" 曲线。
   # 详见 docs/attachmentsdatasample.md 的 trans_6sp / turbo_std 与 docs/powertrain.md
    "transmission":{
      "visibility":false,
      "nonessential":true
    },
    "turbocharger":{
      "visibility":false,
      "nonessential":true
    },
   # 这里用到了上文提到的外观覆盖
    "electronic devices":{
      "bone":"electronic_devices",
      "appearance cover":"electronic_devices",
      "visibility":false,
      "incompatible":[
        "extra seats"
      ],
      "nonessential":true
    },
    "extra fuel tank":{
      "bone":"extra_gas",
      "appearance cover":"extra_gas",
      "visibility":false,
      "nonessential":true
    },
    "front bumper":{
      "bone":"front_bumper",
      "appearance cover":"front_bumper",
      "visibility":true,
      "nonessential":true
    },
    "rear bumper":{
      "bone":"rear_bumper",
      "appearance cover":"rear_bumper",
      "visibility":true,
      "nonessential":true
    },
   # 对于没有填"bone"的标签默认"visibility"为false
    "tail wing":{
      "nonessential":true
    },
    "suspension": {
    }
  },
  # 这里是指底盘默认显示的骨骼，没填进来的默认不显示，或者作为配件显示
  "default appearance":[
    "base",
    "decal"
  ],
  # 这里"recipe"并不是最终配方花费，而是这个底盘单独的配方花费
  "recipe":[
    "minecraft:iron_block 3",
    "minecraft:leather 4",
    "minecraft:redstone 18"
  ],
  # "passenger"为载具可乘坐座位数组，决定载具的载客功能：每个元素定义一个座位。
  #  position 为座位相对载具原点的本地偏移（格）：x 横向、y 高度（实体原点=碰撞箱底面，向上为正）、z 纵向（+z = 车头方向）。
  #   注意：渲染以 (180−yaw) 旋转模型而座位挂点以 −yaw 旋转，本地 X 相对可见模型是镜像的——x=+0.5 落在模型左侧（驾驶侧），x=−0.5 在右侧（副驾）。
  #  "is driver" 标记驾驶座：必须放在数组第一个，第一名上车的骑手会坐此位并成为操控者（司机）。
  #  incompatible 为装配了这些配件标签时会使该座位失效（例如炮塔/额外座位物理占用同一位）。
  #  prerequisites 为装配了这些配件标签时该座位才可用（例如需后保险杠才有的尾部搭车位）。
  #  "yaw min"/"yaw max"（度，可选）钳制该座骑手的视线朝向：只在区间内可转头；当 "yaw max" < "yaw min" 时区间
  #    反向（从 min 增到 +180/-180 再回 max），即只允许看"后半圈"（例如搭车兵只能朝车尾看）。
  #  "turret index"（可选）：该座可操作的炮塔槽位号，对应底盘 attachments 里炮塔标签的 "index"（缺省 -1 = 不是炮手）。
  #    ⚠️ 键名是**带空格的 "turret index"**（与本文档其它多词键一致，如 "is driver"）。写成下划线的
  #    "turret_index" **不会被解析**，该座就只是个普通乘客座——炮拿在手里却开不了火，且没有任何报错。
  #    示例（m274）：司机的座位写 "turret index":0，对应的 "mini turret" 槽位写 "index":0，于是**司机兼炮手**。
  #    该槽位装的是 xm250grn，它**没有 "view" 字段** → 不覆盖视角，**用该座位自己的视角**（即上面的
  #    "advanced first-person offset" 与 "advanced third-person offset"）。见下面"炮塔视角覆盖"一段。
  #  "advanced first-person"（bool，可选）+ "advanced first-person offset":{position:[x,y,z], bone:"<骨名>"}：
  #    开启后该座骑手第一人称**不再从自己眼睛看**，而是把镜头绑到车体上——position 为相对指定骨（本例 "base"
  #    根骨，pivot 在载具原点）的偏移（格），随载具转向且随车体俯仰/滚转倾斜。
  #    注：字段名早先是 "use advanced first-person"，解析器仍兼容旧名，但**新数据请用 "advanced first-person"**。
  #  "advanced third-person"（bool，可选）+ "advanced third-person offset":{anchor:[x,y,z], distance:格, bone:"<骨名>"}：
  #    开启后该座骑手**第三人称背面视角**（THIRD_PERSON_BACK）以 anchor 为旋转中心、distance 为中心到相机的距离
  #    （绕 anchor 转动、退 distance 格），且镜头随车体俯仰/滚转倾斜。实现：**Camera Mixin** 在背面视角把相机放到
  #    "anchor 旋转中心 + distance 距离"处，角色仍坐在原座位不动。第三人称正面/镜像视角不受影响。
  #  载具可载人数 = 既未被 incompatible 排除、又满足 prerequisites 的座位数；无 "passenger" 字段的底盘回退为单个驾驶座（0.5, 0.9, 0）。
  #  运行行为：骑手与座位逐一绑定（上车即落座、下车释放，不按列表顺序硬分配）；司机离座后剩余乘客保持原位、不会自动接管，
  #  按 X 键换到下一个空闲座位（司机座空闲时乘客换入即接管驾驶）。
  "passenger":[
    {"position":[0.5, 1.0, 0.0], "is driver":true,
     "advanced first-person":true,
     "advanced first-person offset":{"position":[0.3, 2.0, 0.3], "bone":"base"},
     "advanced third-person":true,
     "advanced third-person offset":{"anchor":[0, 2, 0], "distance":4, "bone":"base"}},
    {"position":[-0.7, 1.6, -0.5], "is driver":false},
    {"position":[0, 1.5, -2], "is driver":false, "incompatible":["vertical turret", "extra seats"]},
    {"position":[0, 1, -3], "is driver":false, "prerequisites":["rear bumper"],
     "yaw min":90, "yaw max":-90}
  ]
}

# ----------------------------------------------------------------------------------
# OBB 碰撞箱（"obb"）：实体碰撞、伤害检测与**方块损坏判定**用的定向包围盒。**不参与移动解算**——
# 车辆被什么挡住仍由原版竖直碰撞箱决定。它负责三件事：
#   1. 把与车体重叠的实体沿最小平移向量推出（人/生物不能穿模，车辆碾压会推开），并对生物结算**碾压
#      伤害 + 击退**：
#      · 伤害：以车速为曲线——50 km/h 起 1 点、100 km/h 达 20 点、之后继续增长，50 km/h 以下无伤害。
#        走原版 hurt()，故受护甲/抗性减免，且目标的 20 tick 无敌帧把"一直顶着生物开"限流为约每秒一次。
#      · 击退：沿载具的**运动方向**（velocityYaw，漂移时与车头朝向不同）弹开，**无速度阈值**——低速
#        轻碰也会弹，只是幅度小。走**纯原版 `knockback()`**：不覆盖目标自身当前的运动、受击退抗性
#        减免、可被 LivingKnockBackEvent 取消、地面目标的 0.4 格/tick 上抛上限即那个"小幅上抛"
#        （实际抬升极小，效果接近贴地平飞）。符号沿用原版对投射物的约定——`LivingEntity.hurt` 里传的是
#        **取反的飞行方向**，因为 `knockback()` 的推向是 `−normalize(x,z)`。
#        注意单位：`knockback()` 的强度是**格/tick**，所以传的是 `车速 × DT × 1.5`——`× DT` 与
#        `horizontalDisplacement` 同一换算（直接用 m/s 会强 20 倍），`× 1.5` 见下。据此 100 km/h 的
#        冲量约 2.08 格/tick，地面目标被推开约 **4.6 格**（地面摩擦 0.546/tick 吃掉大部分）、空中目标
#        约 **23 格**（空气阻力仅 0.91/tick）；50 km/h ≈ 2.3 格、20 km/h ≈ 0.9 格、10 km/h ≈ 0.5 格。
#        **× 1.5 的作用**：冲量若只等于载具自己的每 tick 位移，静止目标会与载具同步移动、被推出车壳后
#        又被追上，表现为"被车推着走"而不是被撞；× 1.5 让它每次都比载具快 50%，**任何速度下都会明显
#        甩开**，这才是"被撞飞"的感觉。倍数在 `IMPACT_KNOCKBACK_SCALE`（Java 常量，不在包数据里）。
#      两者都只在**真正重叠**时结算（仅仅落在宽相范围内不算），**都仅服务端**，且**站在车顶的生物都不会
#      被打到**（被载着不等于被碾）。有司机时伤害类型为 "vehicle_crush"、击杀归司机；伤害类型与死亡
#      消息在 data/haloomnimotive/damage_type/vehicle_crush.json 与 lang 里。**伤害曲线数值是 Java 常量**，
#      不在包数据里。
#   2. 炮弹/子弹的命中面（LargeCaliberBulletEntity.sweptHit 对 OBB 做射线 slab 测试，取最近命中）；
#   3. **撞碎方块**：每刻把每个 OBB 沿本 tick 的意图位移扫掠，外壳真正穿过的可破方块被破坏——车头
#      保险杠/炮塔/轮子撞到什么就坏什么，而不是按原版小盒判定。触发**不要求**原版盒先被挡住，所以
#      外壳先碰到方块就会削掉它。另含"爬坡带"：车顶上方一格的那层，也沿同一路径扫掠，但只在那一层
#      确实有方块时才清（避免把车只是从底下开过的天花板都啃掉）。可破与否仍由 Java 侧的硬度曲线决定
#      （10→14 km/h 从 0 升到 0.4；树叶无视阈值；原木 ≥30 km/h），不在包数据里。
#      **破坏方块不损失任何速度**——曾经每块扣 10 km/h，结果是"开过一排方块像被刹住"，已删除。
#      ⚠️ **没写 "obb" 的载具完全不能撞碎方块**（没有外壳就没有损坏判定）。
#   ⚠️ 因为判定用外壳、移动用原版盒，两者的**大小并不相等**（m12：外壳 3×2.5×5，原版盒 2.5×2.5），
#      **与方块擦身而过时外壳覆盖到的方块也会被破坏**（如高速（≥30 km/h）穿过树林会削掉车体两侧的
#      树干、压过雪/玻璃等极软方块会破坏它们）。这是"判定基于真实外形"的既定代价。
#      原版盒本身是**可调**的（底盘 "hitbox"，见本文件前面的说明），所以"车头探出多少才会削方块"
#      与"多大的缝才能钻过去"是**两个独立**的数值——想同时收紧就两边一起改。
# 可以出现在三个位置，优先级（高→低）：
#   1. 配件 JSON 自己的 "obb"（如炮塔 m68gau/m41hmg/m79roc）——配件最了解自己的外形，**覆盖**槽位数据；
#   2. 底盘 attachments 里槽位的 "obb"（如 m12 的 "extra seats"/"front bumper"）——该槽位没装出
#      自带 obb 的配件时使用的默认箱；
#   3. 底盘顶层的 "obb"——车体本身的外壳（与槽位/配件互相独立，始终生效）。
#   示例：底盘槽位给炮塔填 obb [1,1,1]、炮塔自己填 obb [2,2,2]，最终炮塔 OBB = [2,2,2]。
# 坐标系：position 为箱体**中心**、size 为三轴**全长**（格）。坐标系按出现位置区分：
#   - 底盘顶层与底盘槽位的 obb：**车体局部坐标**（与 passenger 座位偏移同系：x=右、y=自实体原点向上、
#     z=车头为正）；
#   - 配件自身的 obb：**相对其绑定骨骼枢轴**（轴仍按车体方向），并**按绑定骨骼逐一复制**——一条
#     轮胎 obb 会自动落到 4 个轮骨上（wheelBones 映射的每个非空骨），炮塔 obb 挂在炮塔骨 pivot 上；
#     未绑定骨骼的配件回落为车体局部。骨骼枢轴由底盘 geo 模型解析（含父骨骼链累计），模型单位按
#     底盘 "model scale"（格/单位，缺省 5/68，与 VehicleWheelEntity.MODEL_SCALE 一致）折算，
#     x/z 按渲染的 180-yaw 姿态镜像（如炮塔骨 pivot (0, 22.79, 29) -> 车体系 (0, 1.68, -2.13)）。
# 关节（"bone"）：配件 obb 可以再写一个 "bone" 键，让该箱跟随某个**关节**旋转。**只在配件层生效**：
#   底盘顶层与底盘槽位的 obb 是车体局部、没有绑定骨锚点，写了会告警一次并忽略。取值：
#     - "turret"：跟随炮塔**水平回转**（yaw）；
#     - "barrel"：跟随炮管**俯仰**（pitch），**并且**继承炮塔的水平回转（层级：车体 → turret → barrel）；
#     - 其它值：不旋转（只随车体），并告警一次。
#   ⚠️ 这个 "bone" 与底盘 attachments 里槽位的 "bone"（**绑定骨**）**同名但含义不同**，层级也不同：
#     槽位的是 attachments.<标签>.bone（配件外观绑到哪根骨），这里是 obb[i].bone（箱子跟随哪个关节）。
#   轴心：turret 关节的轴心 = 该配件的**绑定骨枢轴**（即上面的锚点）；barrel 关节的轴心在**配件自己的
#     geo** 里，取「根骨 → 名字以 "barrel" 开头的**直接子骨**」两者**自身 pivot 之差**（不是父骨骼链
#     累计——GeckoLib 的 pivot 是模型空间绝对坐标），再按上面的换算规则折算并镜像。
#     例：m41hmg 的根骨 turret pivot [0, 1.79203, 0]、子骨 barrel pivot [0, 20, -16]，差
#     [0, 18.20797, -16] -> 车体系偏移 (0, 1.34, 1.18)，加在炮塔锚点上即为 barrel 轴心。
#   降级：配件无模型（如引擎/变速箱）不适用关节；写了 "barrel" 但配件模型读不到、没有根骨、或根骨
#     没有 barrel* 直接子骨时，降级为只随炮塔回转，并告警一次。
# 姿态：OBB 每刻随车体重建——随 yaw 旋转，且随地形/加减速带来的车体俯仰与滚转一起倾斜（与渲染
#   姿态完全一致，服务端也计算同一俯仰值，命中判定与画面所见吻合）。带关节的箱在此基础上再叠加
#   炮塔/炮管的当前瞄准角：判定箱读**同步的权威值**（服务端每刻先更新炮塔再重建箱），F3+B 线框读
#   渲染**插值角**，所以快速回转时线框会略微领先/滞后于判定箱——这是"显示插值、判定逐刻"的既定取舍。
# 无 "obb" 数据的载具完全回退原版行为（方形碰撞箱、原版命中），并且**不能撞碎方块**。
# 调试与站立行为：
#   F3+B 开启时，载具的 OBB 会以黄色线框渲染（HaloOmniMotiveClient.onRenderLevelStage，
#   AFTER_WEATHER 阶段、免深度测试的自定义 RenderType "haloomnimotive_obb_lines"）：线框为透视
#   显示（不被模型/地形遮挡、不会与模型表面 z-fighting 闪烁），且按渲染插值位姿（xOld->x、
#   yRotO->yRot、俯仰滚转插值）逐帧重建，与载具模型完全同相滑动，不会随 tick 步进抽搐；
#   与原版白色方盒同屏对照，方便校准 position/size。注意这只是显示层——碰撞/命中仍用每 tick
#   的权威碰撞箱。
#   站立/跳跃：实体的脚位于某个 OBB 顶面（或在本刻下落范围内即将落到顶面）时，会被吸附到面高度并
#   置 onGround=true（standOnObbs），因此玩家可以像站在潜影贝上一样在车体/炮塔顶行走并跳跃；
#   吸附每刻清零 fallDistance（顶面站立无摔落伤害），且目标位置卡方块时放弃吸附（不会顶进天花板）。
#   玩家交互：准星拾取/左键攻击/右键交互/原版投射物命中全部走 ProjectileUtilMixin——射线按 OBB 外壳
#   求交（不再只认 2x2.2 的原版小箱），命中点即外壳上的精确点；命中自己所在的载具会被排除（司机的
#   眼睛在车体 OBB 内，否则准星会锁死在自己车上）。右键 hull 的交互以 interactAt 进入并委托
#   interact（上车/车钥匙），行为与点原版碰撞箱一致；交互距离仍受原版限制（命中点需在交互范围内，
#   服务端 reach 校验按原版 AABB+1 格宽松放行，无需改动）。
