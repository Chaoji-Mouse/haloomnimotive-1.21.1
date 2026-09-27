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
      "appearance cover":"wheel",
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
