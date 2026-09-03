# 这个是一个综合的文档用于规范与演示配件的data应该怎么写
# 以下是的代码+配件

# wheel_offroad
{
  "id": "wheel_offroad",
  # 这里的tag对应底盘的"attachments"中填入的支持配件标签
  "tag": "medium wheel",
  "model": "default_vehicle:geo/appearance/wheel_offroad.json",
  "texture": "default_vehicle:textures/appearance/wheel_offroad.png",
  # 这里的质量是指单个配件的质量，最终载具质量为载具底盘+所有装载配件之和，对于轮胎质量为单个轮胎质量，需要在底盘中填入轮胎数量进行计算
  "mass": 30,
  # 从底盘文档可以得知最终载具数值为所有配件之和，对于不应该存在对应数据加成的配件可以留空或者填为0
  "health": 0,
  "reliability": 0,
  # "maximum lateral g"是指此轮胎能在抓地为前提的情况下承受的最大侧向g，也就是说侧向g超过这个值载具将会发生甩尾，在物理写法中可以注意到想要从甩尾恢复到抓地需要将侧向g值降低到一定，这个值应该为"maximum lateral g"x0.5
  "maximum lateral g":0.8,
  # "overcoming heights"是指装载此轮胎载具最大爬坡高度
  "overcoming heights":2

}

# carengine_v8
{
  "id": "carengine_v8",
  "tag": "car engine",
  "mass": 200,
  "health": 10,
  # 如同底盘文档中提到的，数值可以为负，最终进行计算
  "reliability": -0.1,
  # 为了区分不同引擎将引擎的加速度按速度段进行区分，速度节点间线性变化，注意若要限制引擎极速需要将极速加速度写为0,若速度段最后速度不为0则在设计台处显示极速机密
  "acceleration phase": [
    {"speed":0,"acceleration":7.5},
    {"speed":40,"acceleration":6.5},
    {"speed":80,"acceleration":4.5},
    {"speed":120,"acceleration":2.5},
    {"speed":150,"acceleration":1.5},
    {"speed":170,"acceleration":0.5},
    {"speed":180,"acceleration":0}
  ],
  # 这里是指载具燃料类型，预计支持"gasoline""diesel""Electricity",一个引擎只能支持一种燃料
  "fuel":"gasoline",
  # 这里是指最大燃料消耗，从速度0到上文速度段最大速度点线性增长到最大，对于液体燃料来说单位是mb/tick
  "max fuel consumption":0.017


}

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

