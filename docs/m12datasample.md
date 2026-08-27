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
      "nonessential":true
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
  # 这里"recipe"并不是最终配方花费，而是这个底盘单独的配方花费
  "recipe":[
    "minecraft:iron_block 3",
    "minecraft:leather 4",
    "minecraft:redstone 18"
  ]
  
}
