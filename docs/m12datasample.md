# 这个是以m12base的data作为示范的vehicle_wheel类载具填写规范
# 以下是原代码+注释
{
  "id": "m12",
  "model": "default_vehicle:geo/m12.geo.json",
  "texture": "default_vehicle:textures/entity/m12.png",
  "animation": "default_vehicle:animations/m12.animation.json",
  # "icon"（可选）：设计台“底盘”页卡片上叠画的图标，也用于右上角“已选图标条”。约定 **118×66、透明背景**，
  #   卡片上 1:1 绘制；右上角等比缩到 18px 高（当前 m12/m274/m808 用 default_vehicle:textures/hud/<id>.png）。
  #   缺省 = 该底盘卡片不画图标；写成不存在的路径会被跳过（不显示 missing texture）。
  "icon": "default_vehicle:textures/hud/m12.png",
  # "mass"为载具底盘物理数值，并不是载具最终数值，"mass"将影响载具加速、减速/甩尾时速度衰减、甩尾时转向的惯性与阻力
  "mass":2345,
  # "health"是**车体（核心）生命值**：只有底盘这一份，配件不再为载具加血（配件的 "health" 变成它自己的结构生命值，见 OBB 装甲段）
  #   坠落与撞墙造成的伤害是**可恢复的**：每 20 tick 回 1 点（0.05/tick），恢复到上限为止；
  #   被弹丸/爆炸/近战打掉的伤害**不会**自己恢复。
  "health":100,
  # "reliability"（0~1，可为负）**不再减免车体伤害**；它现在决定"核心受伤时乘员吃多少"：
  #   乘员伤害池 = max(0, 核心伤害 - 该面 av × 5) × (100% - reliability)，由**全车所有成员平分**
  #   最终值 = 底盘 + 所有配件之和，上限 100%。车体伤害本身按装甲/入射角公式全额结算（见 ArmorMath）。
  "reliability":0.5,
  # "physics"为底盘使用的实体，也可以说是载具的类。现在支持 "vehicle_wheel"（轮式）与 "vehicle_track"（履带）；
  # 其它值（直升机/固定翼/幽灵）尚未实现，会作为静态占位符。
  "physics": "vehicle_wheel",
  # "turning radius"是指载具在不锁舵且不考虑甩尾的理想情况下的转向半径，并不是最终值，后续可以通过配件与调教更改
  "turning radius": 8,
  # "drive torque bias"（可选，0~1，缺省 0.5）：轮式 AWD 驱动扭矩的纵向重心——0 = 最前方驱动轮，1 = 最后方驱动轮，0.5 = 均衡。
  #   每个驱动轮按纵向归一化位置 t（最前0，最后1）得权重 w=1-|t-bias|，归一化后分配引擎纵向力；两轴时前轴=(1-bias)、后轴=bias。
  #   m12 写 0.7 → 前轴总驱动 30%、后轴 70%（AWD 偏后，缓和给油推头）。缺省/没写=0.5 四轮均分；履带不使用该字段（仍左右差速）。
  #   见 docs/new-physics.md §14.4。
  "drive torque bias": 0.7,
  # "tank size"为底盘油箱容量（基础值），供燃料系统使用；最终值同样为底盘 + 配件之和,对于液体燃料来说单位是mb，对于电力燃料来说单位是 ---这个还没想好---
  "tank size": 1000,
  # "storage"（可选）：**底盘自己的货舱**，也是载具 GUI「存储」页里的一张卡片。取值只有三档：
  #   "mini"   = 9 格（打开时用原版**发射器**界面）
  #   "medium" = 27 格（原版**箱子**）
  #   "large"  = 54 格（原版**大箱子**）
  #   缺省 / 写错 = 底盘没有货舱（写错会在日志里报一条数据问题）。内容存在载具实体上，随载具存档、
  #   随载具移动；配件被打掉时它的货舱会原地掉落；载具被打成残骸（**未殉爆**）时所有货舱立刻原地掉落，
  #   而**殉爆**的载具会把装载一起烧掉；被车钥匙收走时也是原地掉落。
  #   配件也支持同名字段（见 docs/attachmentsdatasample.md）。
  "storage":"medium",
  # "engine efficiency"是**传动效率**（值不能为负），最终乘在**轮上力**上：
  #     轮上力 = 引擎扭矩 × 传动比 × engine efficiency / 轮胎半径
  # 所以它影响**加速快慢**，**不再限制极速**——极速由齿比（变速箱 final drive）、引擎红线、轮胎半径共同决定。
  # 现实中传动系（变速箱齿轮 + 传动轴 + 差速器）大约有 10~15% 的损失，所以合理取值是 0.85~0.90；
  # 想要"低效率底盘"做差异化可以更低（如 0.7~0.8），同样的引擎装上去会明显更肉。
  # 注意走 "acceleration phase" 回退曲线（没装变速箱）时，它按旧语义缩放曲线的速度节点与油耗（见 docs/powertrain.md §4.2）。
  "engine efficiency":1,
  # "breaking efficiency"是**制动效率**（可选，默认 1，不能为负；键名也接受 "braking efficiency"）：
  # 乘在**自然滑行减速与刹车需求**上（倒车踩 W 刹停也走这个）；手刹是全部轮胎抱死的滑动摩擦，不乘 breaking efficiency。
  #   >1 = 刹车更狠、滑行更短；<1 = 反之。与 "engine efficiency" 完全分开（引擎效率只管驱动）。
  # 重型履带/老旧车可以调低做差异化；调到 0 = 没有刹车、也永不滑行减速（等同失效，不建议）。
  "breaking efficiency":1,
  # "armor"（可选，缺省 = 全 0）：**裸车体**的装甲，**六个面各一个 AV 值**（数值就是 AV，
  #   1 AV = 50mm；想按毫米写就先除以 50）。写单个数字 = 六面同值：`"armor": 10`。
  #   命中判定用**被击中那个面**：ap(=伤害/5) 与 av 比较给穿透倍率（**所有盒统一** ap>av 100%、=av 70%、
  #   <av 时 max(0, 5-(av-ap)×10)%），再乘入射角倍率（0-25°→1.0..0.9、25-60°→0.9..0.6、
  #   60-80°→0.6..0.3、≥80° 跳弹）。配件的装甲写在配件 JSON 的 "armor" 上（同样六面）；
  #   一次命中某个 OBB 最多吃掉该面 av×10 点伤害，**多出来的部分被装甲挡下、不会转移到车体**；
  #   **爆炸伤害不穿透**（不吃 ap/av 倍率、不吃入射角），只按最近的那个装甲面的 av×10 结算。
  #   front=+z、rear=-z、left=+x（本模组 +x 在车体左侧）、right=-x、top=+y、bottom=-y。
  #   全 0 = 无装甲 = 任何弹丸都 ap>av（200% 伤害）。
  "armor":{ "front":16, "rear":10, "left":10, "right":10, "top":10, "bottom":10 },
  # 车轮几何（可选，但强烈建议新底盘填写）：用于地形俯仰/侧倾、轮胎烟尘位置、转向几何与轮子转速动画。
  #   "wheelbase" / "track"：前后轴距 / 左右轮距（格）。
  #   4 个"定位点"已经搬进 "roll.locators"（见下），顶层的 "wheel locators" **不再读取**。
  #   "turning wheel locators"：会转向的轮子的车体局部坐标（2 个前轮 / 四轮转向时 4 个都写），数量 >=1。
  #       2026-12-27 现行：轮式前后轴都写（4WS）时，前轮满舵 = atan((wheelbase/turning radius)/1.3)，
  #       后轮反向 = atan(0.3×tan前轮)（m12: 前24.0°、后7.6°）；两者 tan 之和仍=wheelbase/turning radius，
  #       所以数据里的 turning radius 仍成立、后轮只承担前轮 30% 的转向。m274 写前2个 → 只有前轮转向。
  #       这些点的平均 x/z 现在只供空中 updateSteering 的转向轴补偿；地面物理用刚体绕实体原点转（见 new-physics §10/§14）。
  #       不写/写空则回退到全部 "roll.locators"（旧包按四轮转向处理）。
  #   "visual wheel radius"：轮子旋转动画用的视觉半径（格），与轮胎配件的 "wheel radius"（齿比用）分开。
  # 不写这些字段时使用 m12 的旧常量，因此旧包行为不变。
  "wheelbase": 4.63,
  "track": 2.69,
  "turning wheel locators": [[-1.345, 0, 2.315], [1.345, 0, 2.315], [-1.345, 0, -2.315], [1.345, 0, -2.315]],
  "visual wheel radius": 0.7,
  # "roll"（可选）：G 力倾斜比例 + **翻滚盒子**。
  #   ① "angle per g"：每 1 g 加速度（横向 = 过弯侧倾，纵向 = 加速抬头 / 刹车点头）车身倾斜多少度，缺省 6。
  #      参考质量是 REF_MASS = 3000 kg：实际倾角 = `angle per g × 3000 / 车重`，所以重车自然更"稳"
  #      （m808 这种 65 t 几乎不倾），轻车更活泼。m12（≈2865 kg）实际约 6.3°/g。
  #      这是**纯视觉**量：只喂 visualRoll / visualPitch（相机、座位、OBB 判定箱跟着倾斜），不参与受力。
  #      写 0 = 车身完全水平（只跟地形，不吃 G 力）。
  #   ② "locators"：**4 个定位点**（车体局部 [x,y,z]，顺序前左、前右、后左、后右，必须正好 4 个）。
  #      它们既是车轮的接地点（地形倾斜 / 烟尘 / 转向支点回退都用它），也是翻滚盒子的**底面四角**。
  #   ③ "height"：盒子从这 4 个点向上多高（格）。4 个点 + height = 一个长方体，它的 **8 个顶点**就是
  #      翻滚的检测点。
  #   ④ "mass center"：重心（同一局部坐标）。从重心往下画垂线，垂线从长方体的哪个面穿出去，那个面就是
  #      **检测面**，它的 4 个顶点是**激活监测点**（参与倾斜计算）。检测面 = 底面 → 车是正的；
  #      = 其他任何面 → 重心已经出了底面，车**翻了**（详见 docs/m12-animation.md §4.2）。
  #   ⑤ "center"：旋转中心（保留字段）。翻滚时车壳被**钉在它踩着的那个角上**滚过去（这才会"滚"出位移），
  #      所以实际转轴是接触棱；这个点不再单独影响可见效果。
  #   另外：**地形只往上抬，不主动向下贴合** —— 激活点地面比车高就抬起那端；只低一点点（≤0.45 格）按
  #   车底基准算（车不会往浅坑里"折"下去）；地面低超过 0.45 格（踩空/深坑）或**下方完全没有方块**时
  #   那个角才向下掉，而且**不限角度**。
  "roll":{
    "locators": [[-1.345, 0, 2.315], [1.345, 0, 2.315], [-1.345, 0, -2.315], [1.345, 0, -2.315]],
    "height": 2,
    "mass center":[0, 1, 0],
    "center":[0, 1, 0]
  },
  # "motorcycle center of gravity"（可选，缺省 false）：true = 高重心两轮车，G 力侧倾反向（压弯），
  #   地形侧倾保持不变。m274 使用 true。
  # "spring force rate"（可选，数值，缺省 1，解析时下限 0.05）：**G 力倾斜的除倍率** —— 2 = G 力倾斜减半，
  #    0.5 = 加倍。只作用在 G 力那条视觉弹簧上（过弯侧倾 / 加速抬头 / 刹车点头），地形倾斜与翻车判定不受影响。
  #    例：m274 写 2，所以它的 G 力倾斜是 `angle per g × REF_MASS/车重 ÷ 2`。
  # "motorcycle center of gravity": true,
  # 履带底盘（"physics": "vehicle_track"）额外字段；轮式底盘不需要写：
  #   "track locators"：履带接地点 [x,y,z]，数量 >=1（左右各一点或四角都可以）。左右两侧平均 x 之差 =
  #       履带中心距（差速转向用），所有点平均 x/z = 车身 yaw 轴；地形俯仰/侧倾与履带烟尘也用它。
  #       不写/写空则回退 "roll.locators"。
  #   "dual-flow transmission"：true = 双流转向（能原地中心转向），false/不写 = 离合-制动转向（需要车速）。
  #   履带车同样用 "visual wheel radius" 控制负重轮动画转速。详见 docs/new-physics.md §11。
  # "physics": "vehicle_track",
  # "track locators": [[-3.86, 0, 6.5], [3.86, 0, 6.5], [-3.86, 0, -6.5], [3.86, 0, -6.5]],
  # "dual-flow transmission": true,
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
   # 每个槽位既可写**一个骨骼名**，也可写**骨骼名数组**：履带就是数组（m808 的 "left wheel" 绑 11 个负重轮）。
   # 履带车没有转向轮，只用到 "left wheel" / "right wheel" 两组；左右两侧的转速由履带物理的差速决定。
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
   # "appearance cover" 可以写**一个骨骼名**，也可以写**骨骼名数组**（如 m274 的 "mini turret" 槽位覆盖
   # "lancher_base"）。空字符串 = 不覆盖任何骨骼。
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
      "number":4,
   # "terrain adaptation"（可选，单位格，缺省 0）：每个轮胎骨骼可以上下浮动的**单侧上限**。
   #   地形残差取负；G 力前后取负；G 力左右**取正**（普通车与摩托统一；摩托的车身视觉已经反向压弯，
   #   轮胎补偿也往同侧跟）。目标是在压弯/加减速/地形起伏时轮胎都往贴地方向走，不过分陷进地里。
   #   纯上下坡四轮行程一致（≈0）；升降平滑过渡；履带底盘忽略此值（负重轮保持刚性）。
      "terrain adaptation":0.5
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
   # "use tag"（可选）：这个槽位**接受哪个配件标签**（缺省 = 槽位名本身）。用来让同一个配件标签
   #   能填两个不同的槽位——槽位名保持各自独立（各自有 bone/index/traverse/obb，蓝图按槽位名存），
   #   而配件匹配看 "use tag"。例：m808 的 "extra seats" 用 cover.attachments 开一个
   #   "light weapon1" 槽（"use tag":"light weapon"），于是它和底盘一级的 "light weapon" 槽
   #   各装一把 xm250，一个在座位架的 turret2_weapon 上、一个在底盘 turret2 上。
   #   反过来，配件文件里也可以写 "use tag"（表示"本配件算作这个标签"），两个方向等价。
      "index":0
    # "animation info"（可选，槽位级）：见 [animation-info.md](animation-info.md)。这里只强调两个与人相关的点：
    #   · 槽位写 "roll yaw": true 且该槽位的配件**没有可见模型**（visibility=false 或没有 model）时，
    #     该槽位绑定的**底盘骨**会跟着这条武器站的炮塔 yaw 转 —— 这是"座圈/炮塔壳画在底盘模型里、
    #     炮画在配件模型里"时唯一能让两者一起转的办法（m808 的 extra seats 就这么写）。
    #   · 槽位的 "idle"/"fire"/"reload" 只是给所装配件提供**缺省 clip 名**，配件自己的 animation info 会覆盖它。
    },
   # 炮塔是**三层**的：底盘槽位（这里）-> 炮塔底座配件（如 vertical_turret，有模型）-> 武器配件
   # （如 m41hmg，tag 为 "medium weapon"）。武器不是底盘的槽位，而是底座配件自己的 "attachments"
   # 子槽；底座的子槽用 "bone":"barrel" 把武器模型绑到**底座模型自己的炮管骨**上。
   # 数据按“最深一层优先”合并：底座和武器都写 yawspeed/pitchlimits 时以武器为准，武器没写的字段
   # 才回退到底座、再回退到本槽位。设计台选中底座后会自动出现 "medium weapon" 子槽。
   # 完整示例见 docs/attachmentsdatasample.md 的“炮塔/武器三层结构”。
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
  #  "yaw min"/"yaw max"（度，可选，**相对车头**：0=正前，180=正后）钳制该座骑手的视线朝向：只在区间内可转头；当 "yaw max" < "yaw min" 时区间
  #    反向（从 min 增到 +180/-180 再回 max），即只允许看"后半圈"（例如搭车兵只能朝车尾看）。
  #  "turret index"（可选）：该座可操作的炮塔槽位号，对应底盘 attachments 里炮塔标签的 "index"（缺省 -1 = 不是炮手）。
  #    ⚠️ 键名是**带空格的 "turret index"**（与本文档其它多词键一致，如 "is driver"）。写成下划线的
  #    "turret_index" **不会被解析**，该座就只是个普通乘客座——炮拿在手里却开不了火，且没有任何报错。
  #    示例（m274）：司机的座位写 "turret index":0，对应的 "mini turret" 槽位写 "index":0，于是**司机兼炮手**。
  #    该槽位装的是 xm250grn，它的 "view" 只写 canzoom/zoom distance（没有 position）→ 眼睛仍用该座位
  #    自己的视角，但右键能开镜；没有 view 的零件则完全用座位视角。炮塔 view 的完整规则见
  #    [turret-view.md](turret-view.md)。
  #  "vision"（可选，对象）：上车后自动切换到哪种视角。
  #    "default"： "TP" = 第三人称背面 / "FP" = 第一人称。写别的值会报 issue 并被忽略。
  #    "smooth time"：切换时相机从**当前视角**平滑移动到目标视角花多少秒（0 = 瞬间切；<=0.5 常用）。
  #    只作用于**声明了这一座的座位**：其他座位不写就完全不动玩家的视角（老包行为不变）。
  #    下车（含翻车被弹出）时自动切回**上车前**的视角；骑乘中按 F5 手动切视角仍允许（手动切会取消
  #    正在进行的平滑）。换座位（X）时按新座位的 "vision" 重新套用。
  #    实现：相机 TYPE 立即切换（否则模型显隐不对），"smooth time" 由 **Camera Mixin** 每帧把相机位置
  #    从旧视角的机位插值到新视角的机位（两个视角朝向相同，所以只是推拉）。
  #  "animation"（可选，对象）：这一座的**玩家动画**（PlayerAnimator 前置；详见 player-animation.md）。
  #    "file"：动画 JSON 的资源位置（我们自己的包资产，如 "default_vehicle:animations/player.animation.json"）。
  #            同一个文件里可以有多个动画，下面各键填的是**动画名**（不是文件名）。
  #    "get in" / "get out"：上车后播放 / 下车前播放。**"get out" 播完才真正下车**（长按 J 完成时先播，
  #            播完/超时 10 s 才发送下车），期间玩家仍在座位上。
  #    "get in face" / "get out face"：播这个动画时玩家**身体朝向**，以车头为前方，只能写
  #            "front" / "back" / "left" / "right"（= 相对车体 yaw 的 0 / 180 / -90 / +90）。
  #    "idle"：坐着时的循环动画（没有其它动画时）。
  #    "left" / "right"：转向动画——司机按 A/D 时正放到最后一帧停住，松开后倒放回正（只有本人看得到）。
  #    "lock body"（bool，可选，缺省 false）：为真时骑手的**身体**只能相对车头左右各转 30°
  #            （`PlayerAnimationDef.BODY_LOCK_DEG`），头/视线仍然自由——坐着开车回头看时躯干不会整圈转过去。
  #            只锁躯干（`yBodyRot`），对**所有客户端**都生效（每个客户端自己算 body yaw）。
  #    缺哪个键就跳过哪个行为；没有 "file" 或没有 "animation" 对象则该座完全不播动画（老包行为不变）。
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
     "advanced third-person offset":{"anchor":[0, 2, 0], "distance":4, "bone":"base"},
     "vision":{"default":"TP", "smooth time":0.5}},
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
#   - 底盘顶层与底盘槽位的 obb：**车体局部坐标**（与 passenger 座位偏移同系：x=左、y=自实体原点向上、
#     z=车头为正；渲染时模型有 180° yaw 翻转，所以本地 X 相对模型文件的 X 是镜像的）；
#   - 配件自身的 obb：**相对其绑定骨骼枢轴**（轴仍按车体方向），并**按绑定骨骼逐一复制**——一条
#     轮胎 obb 会自动落到 4 个轮骨上（wheelBones 映射的每个非空骨），炮塔 obb 挂在炮塔骨 pivot 上；
#     子配件的绑定骨在**父配件自己的模型**里（如 xm250 的 axial_barrel 在 m808can 模型里），
#     会沿父链逐层累加偏移，不会错误地落到车体原点；未绑定骨骼的配件回落为车体局部。
#     骨骼枢轴由底盘/父配件 geo 模型解析，换算到车体局部是
#         x = +pivot.x / 16, y = +pivot.y / 16, z = −pivot.z / 16
#     ——1/16 格/模型单位（GeckoLib 就是这么画骨与 cube 的），**不是**底盘的 "model scale"（那是
#     轮位/物理的调参系数 5/68，与渲染无关）；只有 z 带 180° yaw 的负号，x 不能再翻一次
#     （GeckoLib 烘焙时已经把 pivot/cube 的 x 取反，与 180° yaw 的 x 取反相互抵消）。
#     骨的位置取**该骨自己的 pivot**（GeckoLib 的 pivot 是模型空间绝对坐标，静止时父链平移互相抵消），
#     **不要**累加父骨骼 pivot。
#     例：m808 炮塔骨 pivot (0, 39.375, 40.875) -> 车体系 (0, 2.4609, −2.5547)；
#     m808_turret 的子槽骨 barrel pivot (0, 19.875, 0.375) -> 偏移 (0, 1.2422, −0.0234)；
#     再叠 m808_cannon 的 axial_barrel pivot (−14.24598, −3.09335, −32.20625) -> 偏移
#     (−0.8904, −0.1933, 2.0129)，于是 xm250 的锚点 = (−0.8904, 3.5098, −0.5652)。
# 关节（"bone"）：可选的显式覆盖。不写时按槽位/配件自动推断：
#   - 配件自身带 `weapon`（武器）→ "barrel"（俯仰 + 炮塔回转）；
#   - 配件自身带子槽 `attachments`（炮塔底座/挂载）→ "turret"（水平回转）；
#   - 静态配件/轮胎 → 不跟随关节，只随车体。
#   底盘槽位的 obb 也按该槽位装配的配件自动推断；底盘顶层的 obb 始终只随车体。
#   显式写法：
#     - "turret"：跟随炮塔**水平回转**（yaw）；
#     - "barrel"：跟随炮管**俯仰**（pitch），**并且**继承炮塔的水平回转（层级：车体 → turret → barrel）；
#     - 其它值：不旋转（只随车体），并告警一次。
#   ⚠️ 这个 "bone" 与底盘 attachments 里槽位的 "bone"（**绑定骨**）**同名但含义不同**，层级也不同：
#     槽位的是 attachments.<标签>.bone（配件外观绑到哪根骨），这里是 obb[i].bone（箱子跟随哪个关节）。
#   轴心：turret 关节的轴心 = 该配件的**绑定骨枢轴**（即上面的锚点）；barrel 关节的轴心 =
#     **离炮塔最近的那一层子配件**的绑定骨枢轴。理由：渲染时俯仰只施加一次，加在"炮塔 → 第一层
#     子配件"这一步的骨上（VehiclePartLayer.renderChild：平移到该骨 → Rx(pitch)），整棵子树都绕它转；
#     所以第一层子配件（如 m808can）绕**自己**的绑定骨俯仰，更深的孙配件（xm250）绕**父配件**的
#     绑定骨俯仰，而不是绕自己模型里的某个骨。炮塔配件**自己**（作为挂载层，其外观由
#     TurretPartAnimation.applyAim 驱动）则绕自己 geo 里的俯仰骨——即「根骨 → 名字以 "barrel" 开头
#     （或包含 "barrel"，如 axial_barrel）的**直接子骨**」两者**自身 pivot 之差**（不是父骨骼链累计
#     ——GeckoLib 的 pivot 是模型空间绝对坐标），再按上面的换算规则折算。
#     例：m41hmg 的根骨 turret pivot [0, 1.79203, 0]、子骨 barrel pivot [0, 20, -16]，差
#     [0, 18.20797, -16] -> 车体系偏移 (0, 1.34, 1.18)，加在炮塔锚点上即为 barrel 轴心。
#   降级：配件无模型（如引擎/变速箱）不适用关节；显式/自动 "barrel" 但配件模型读不到、没有根骨、或根骨
#     没有 barrel 直接子骨时，降级为只随炮塔回转，并告警一次。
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
