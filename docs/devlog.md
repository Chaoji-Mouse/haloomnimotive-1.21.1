# Halo OmniMotive 开发日志

> 按时间顺序记录每一步开发过程，便于回溯与后续开发/AI 参考。相关规划见 [overview.md](overview.md) 与 [roadmap.md](roadmap.md)。

## 当前进度速览（2026-08-20）

- **S1-1 主体已完成**：carkey 物品、GeckoLib 前置、design_desk / lathe 方块实体、物品栏图标、FACING 朝向、多格碰撞结构、连锁破坏修复。
- **S1-2 主体已完成**：疣猪号（M12）实体 + 早期驾驶物理已实现，持续调参中（详见 [physics.md](physics.md)）：
  - 加减速 / 转向（线性爬升 + 8m 半径 + 角速度封顶）
  - 甩尾（抓地 G 1.0 触发、前/侧向分解、侧向按刹车衰减、惯性随速度、反打对抗、松手保持）
  - 攀爬 2 格 / 贴地下落 / 驾驶者端本地预测 + 服务端权威 / 模型随转向
- **S1-2 待办**：整体游戏内验证与手感调参（转向、甩尾、攀爬等）。
- **S1-1 待游戏内验证清单**（遗留）：
  - [ ] 相邻机器挖掘不再连锁破坏
  - [ ] design_desk 第二层填充、主方块 1 格碰撞
  - [ ] 物品栏 / 手持品红贴图、放置显示 geo 模型
  - [ ] 放置朝向、模型旋转、放置不崩溃
  - [ ] 覆盖格实体阻挡、破坏级联
- **待办**：正式模型 / 纹理替换、创造标签统一处理。

## 2026-08-18 — S1-1：注册车钥匙物品（carkey）

**目标**：进入 S1-1 基础开发，首先注册**车钥匙**物品（id：`carkey`），并预留纹理占位文件。

### 步骤记录

- [x] 创建本开发日志文件 `docs/devlog.md`
- [x] 在 `HaloOmniMotive.java` 建立物品注册表 `DeferredRegister.Items ITEMS`，注册 `carkey` 物品（堆叠上限 1）
- [x] 创建物品模型 `src/main/resources/assets/haloomnimotive/models/item/carkey.json`
- [x] 预留纹理占位 `src/main/resources/assets/haloomnimotive/textures/item/carkey.png`（16×16 品红，待后续替换正式纹理）
- [x] 更新语言文件：`en_us.json` 增加 "Car Key"；新建 `zh_cn.json` 增加 "车钥匙"
- [x] 编译验证：`gradle compileJava` → BUILD SUCCESSFUL
- [x] 完整构建验证：`gradle build` → BUILD SUCCESSFUL（984ms），jar 内确认包含 `models/item/carkey.json`、`textures/item/carkey.png`、`lang/en_us.json`、`lang/zh_cn.json`
- [x] 更新文档导航：`docs/README.md` 加入 devlog 条目

### 变更文件

- `src/main/java/com/cmhh/haloomnimotive/HaloOmniMotive.java` — 新增 `ITEMS` 注册表与 `CAR_KEY`（`haloomnimotive:carkey`）
- `src/main/resources/assets/haloomnimotive/models/item/carkey.json` — 新建
- `src/main/resources/assets/haloomnimotive/textures/item/carkey.png` — 新建（占位）
- `src/main/resources/assets/haloomnimotive/lang/en_us.json` — 增加车钥匙翻译
- `src/main/resources/assets/haloomnimotive/lang/zh_cn.json` — 新建
- `docs/devlog.md`、`docs/README.md` — 本次新建/更新

### 待办

- 正式纹理待用户后续添加（替换占位 PNG）
- 物品暂未加入创造标签（后续按制作流程/车钥匙系统统一处理）

## 2026-08-18 — S1-1：添加 GeckoLib（壁虎）前置依赖

**目标**：为模组添加 **GeckoLib** 动画库作为前置依赖（后续用于载具实体/方块的动画）。

### 步骤记录

- [x] `gradle.properties` 增加 `geckolib_version=4.8.1`
- [x] `build.gradle` 增加 GeckoLib 仓库（cloudsmith）与 `implementation` 依赖 `geckolib-neoforge-1.21.1:4.8.1`
- [x] `neoforge.mods.toml`（模板）增加 geckolib 前置声明（`type=required`，`versionRange=[4.8,)`）
- [x] 网络处理：Clash 代理当时未开启；确认 **cloudsmith.io 直连可达**（无需代理）→ 直连下载 geckolib 的 `.module` / `.pom` / `.jar` 并预置进 Gradle 模块缓存（sha1 路径）
- [x] 构建验证：`gradle build`（**无代理**）→ BUILD SUCCESSFUL（4s）
- [x] 验证产物 jar 的 `neoforge.mods.toml` 含 geckolib 依赖块

> 说明：geckolib 4.8.1 为自包含 jar（无 Maven 传递依赖）；构建已无需代理（其余依赖均缓存）。

### 变更文件

- `gradle.properties` — 增加 `geckolib_version`
- `build.gradle` — 增加 GeckoLib 仓库与依赖
- `src/main/templates/META-INF/neoforge.mods.toml` — 增加 geckolib 前置依赖
- `docs/devlog.md` — 本次记录

### 待办

- 后续用 GeckoLib API 为载具实体 / 方块制作动画

## 2026-08-18 — S1-1：添加 design_desk 方块实体（GeckoLib 动画）

**目标**：添加 `design_desk` 方块（方块实体 BlockEntity），使用 GeckoLib 自定义模型与纹理（模型/纹理**留占位**，用户后续填充）。**GUI 功能本次不实现**。

### 步骤记录

- [x] 新建 `block/DesignDeskBlock.java`（`BaseEntityBlock`，`RenderShape.INVISIBLE`）
- [x] 新建 `block/entity/DesignDeskBlockEntity.java`（实现 GeckoLib `GeoBlockEntity`）
- [x] 新建 `block/entity/client/DesignDeskModel.java` + `DesignDeskRenderer.java`（`GeoModel` / `GeoBlockRenderer`）
- [x] `HaloOmniMotive.java` 注册 `BLOCKS` / `BLOCK_ENTITY_TYPES` / design_desk 方块 + 方块物品
- [x] `HaloOmniMotiveClient.java` 注册 BlockEntity 渲染器（`EntityRenderersEvent.RegisterRenderers`）
- [x] 占位资源：geo 模型、品红纹理、空动画、blockstate、空方块模型
- [x] 语言文件：`en_us` "Design Desk" / `zh_cn` "设计台"
- [x] 编译迭代修复（3 处）：`BlockBehaviour` 包路径、1.21.1 `BaseEntityBlock.codec()`、GeckoLib 4.8.1 `GeoBlockRenderer` 构造器（`GeoModel` 版本）→ **BUILD SUCCESSFUL**
- [x] 完整构建 → **BUILD SUCCESSFUL**；jar 内确认 4 个类 + 5 个资源 + 语言键

### 变更文件

- 新增：`block/DesignDeskBlock.java`、`block/entity/DesignDeskBlockEntity.java`、`block/entity/client/DesignDeskModel.java`、`block/entity/client/DesignDeskRenderer.java`
- 修改：`HaloOmniMotive.java`（注册）、`HaloOmniMotiveClient.java`（渲染器注册）
- 新增资源：`geo/design_desk.geo.json`、`textures/block/design_desk.png`、`animations/design_desk.animation.json`、`blockstates/design_desk.json`、`models/block/design_desk.json`
- 修改：`lang/en_us.json`、`lang/zh_cn.json`

### 待办

- 正式模型 / 纹理待用户填充（替换 `geo/design_desk.geo.json` 与 `textures/block/design_desk.png`）
- GUI（菜单 / 界面）后续实现
- 方块暂未加入创造标签（后续统一处理）

## 2026-08-18 — 修复 gradlew 下载 Gradle 9.2.1 失败

**问题**：`./gradlew.bat build` 在 wrapper 下载 Gradle 9.2.1 时一直报 SSL 证书错误（`PKIX path building failed`）——本机 Java 不走系统代理，直连官方 CDN 被网络环境干扰。此前用缓存 Gradle 8.14.2 直接构建兜底。

**方案（用户确认：仅预置缓存，不改 distributionUrl）**：

- [x] 清理 wrapper 缓存残留（`.lck` / `.part` / `.sha256`），先记录官方 sha256
- [x] 从**腾讯云镜像**直连下载 `gradle-9.2.1-bin.zip`（~129MB，2 秒，~59MB/s，无需代理）
- [x] sha256 校验通过：`72f44c9f8ebcb1af43838f45ee5c4aa9c5444898b3468ab3f4af7b6076c5bc3f`（与官方一致）
- [x] 解压进 wrapper 缓存 `~/.gradle/wrapper/dists/gradle-9.2.1-bin/2t0n5ozlw9xmuyvbp7dnzaxug/gradle-9.2.1/`
- [x] **`./gradlew.bat build` → BUILD SUCCESSFUL（17s）**；配置缓存正常存储（Gradle 9.2.1 下 ModDevGradle 序列化报错消失）

### 变更文件

- 无仓库文件改动（仅 `~/.gradle` 缓存预置）
- `docs/devlog.md` — 本次记录

### 说明

- `gradle-wrapper.properties` 保持官方 `services.gradle.org`；日后清空 wrapper 缓存需重新预置
- 腾讯云镜像：`https://mirrors.cloud.tencent.com/gradle/gradle-9.2.1-bin.zip`（华为云 `repo.huaweicloud.com` 亦可用）

## 2026-08-18 — 修复 gradlew 使用 Java 8 导致构建失败

**问题**：下载问题修复后，`./gradlew.bat build` 报 `Gradle requires JVM 17 or later ... configured to use JVM 8`。

**根因**：`JAVA_HOME` 未设置，PATH 上同时存在多个 JDK（Zulu 8 / Zulu 17 / Eclipse Adoptium 21 / Microsoft 21）；用户 PowerShell 解析 `java` 到 **Zulu 8**，Gradle 9.2.1 无法启动（需 17+）。

**方案**：设置**用户级 `JAVA_HOME`** 指向 JDK 21 → `gradlew.bat` 检测到 JAVA_HOME 后直接使用，不再依赖 PATH 解析。

- [x] `[Environment]::SetEnvironmentVariable('JAVA_HOME', 'C:\Program Files\Eclipse Adoptium\jdk-21.0.9.10-hotspot', 'User')`
- [x] 模拟新会话验证（`JAVA_HOME=JDK21 ./gradlew.bat build`）→ **BUILD SUCCESSFUL**（960ms，配置缓存正常）
- [x] **额外加固**：修改 `gradlew.bat`——在 `@rem Find java.exe` 后插入默认值：`if not defined JAVA_HOME set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.9.10-hotspot"`。脚本每次调用重新读取，**旧会话也立即可用，无需重启终端**（因终端/VS Code 继承的是进程启动时的旧环境变量）
- [x] 验证：`env -u JAVA_HOME ./gradlew.bat build` → **BUILD SUCCESSFUL**（636ms，配置缓存复用）

### 变更文件

- 系统用户环境变量 `JAVA_HOME`（指向 JDK 21）
- `gradlew.bat` — 增加 JAVA_HOME 默认值（未定义时指向 JDK 21）
- `docs/devlog.md` — 本次记录

## 2026-08-19 — S1-1：添加 lathe（车床）方块实体（GeckoLib 动画）

**目标**：添加 `lathe` 方块实体，与 design_desk 同模式（GeckoLib 自定义模型/纹理，留占位待填充）；GUI 后续实现。纯机械复制已验证模式。

### 步骤记录

- [x] 新建 `block/LatheBlock.java`、`block/entity/LatheBlockEntity.java`、`block/entity/client/LatheModel.java`、`LatheRenderer.java`（复制 design_desk 模式改名）
- [x] `HaloOmniMotive.java` 注册 `LATHE_BLOCK` / `LATHE_BE` / `LATHE_BLOCK_ITEM`
- [x] `HaloOmniMotiveClient.java` 注册 Lathe BlockEntity 渲染器
- [x] 占位资源：`geo/lathe.geo.json`、`textures/block/lathe.png`、`animations/lathe.animation.json`、`blockstates/lathe.json`、`models/block/lathe.json`
- [x] 语言：`en_us` "Lathe" / `zh_cn` "车床"
- [x] **`./gradlew.bat build` → BUILD SUCCESSFUL（6s）**（标准构建链路已恢复），jar 确认 4 类 + 5 资源 + 语言键

### 变更文件

- 新增：`block/LatheBlock.java`、`block/entity/LatheBlockEntity.java`、`block/entity/client/LatheModel.java`、`LatheRenderer.java`
- 修改：`HaloOmniMotive.java`、`HaloOmniMotiveClient.java`、`lang/en_us.json`、`lang/zh_cn.json`
- 新增资源：`geo/lathe.geo.json`、`textures/block/lathe.png`、`animations/lathe.animation.json`、`blockstates/lathe.json`、`models/block/lathe.json`

### 待办

- 正式模型 / 纹理待用户填充（替换 `geo/lathe.geo.json` 与 `textures/block/lathe.png`）
- GUI（菜单 / 界面）后续实现
- 方块暂未加入创造标签（后续统一处理）

## 2026-08-19 — 修复 lathe / design_desk 物品栏无模型显示

**问题**：lathe 与 design_desk 方块放置后正常（GeckoLib 渲染器），但**物品栏无模型/材质**。

**根因（最终确认，用 1.21.1 反编译源码验证）**：
- **1.21.1 的物品栏图标对所有物品（含方块物品）都读 `models/item/<id>.json`**（`ModelBakery.loadItemModelAndDependencies`：`modelLocation.withPrefix("item/")`），**根本不读 blockstate**。
- lathe / design_desk **缺少 `models/item/*.json`** → 物品加载到 missing model → 图标空白。（carkey 有 `models/item/carkey.json`，所以一直正常。）
- 此前怀疑的 `blockstates/` / `models/block/` 被 geo 内容覆盖，实为**卫生问题**（这些层不参与物品栏渲染），也已一并修正。

**修复（本次真正的修复）**：
- 新建 `models/item/lathe.json`、`models/item/design_desk.json`，parent 指向对应 block 模型（`haloomnimotive:block/lathe` / `design_desk`）→ 物品栏显示纹理立方体。

**此前的修正**（保留，属正确卫生）：
- `blockstates/*.json` → 恢复有效 blockstate
- `models/block/*.json` → 改为 `cube_all` 方块模型（供 item 模型作 parent 引用）

- [x] 新建 `models/item/lathe.json`、`models/item/design_desk.json`
- [x] 确认 `geo/*.geo.json`（用户模型）完好未动
- [x] `./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 确认 `models/item/{lathe,design_desk}.json` 已打包

### 变更文件

- 新增：`models/item/lathe.json`、`models/item/design_desk.json`（**物品栏图标修复**）
- 此前：`blockstates/*.json`、`models/block/*.json` 修正为有效内容
- `docs/devlog.md` — 本次记录

### 说明（重要）

- **1.21.1 物品栏图标文件位置**：`models/item/<id>.json`。方块物品图标用 `{ "parent": "<ns>:block/<block>" }` 引用方块模型即可。
- **职责区分**：`models/item/*` = 物品栏图标；`blockstates/` + `models/block/*` = 方块默认模型；`geo/*.geo.json` = GeckoLib 放置渲染。

## 2026-08-19 — 让 lathe / design_desk 物品栏显示 geo 模型（而非方块模型）

**需求**：物品栏材质正常了，但图标是 `cube_all` 方块模型，希望显示用户的自定义 geo 模型（与放置后一致）。

**方案（经反编译源码验证）**：
- 1.21.1 的 `ItemRenderer.renderByItem` 走 `IClientItemExtensions.of(stack).getCustomRenderer()`（源码第 156 行确认）；
- 用 NeoForge 的 `RegisterClientExtensionsEvent` 给现有 BlockItem 注册客户端扩展（避免过时的 `Item.initializeClient`，`@Deprecated(forRemoval=true)`）；
- 扩展的 `getCustomRenderer()` 返回一个 **BEWLR**，渲染时构造占位方块实体并复用已注册的 `GeoBlockRenderer` → 物品栏显示 geo 模型。

**实现**：
- 新增 `item/client/GeoBlockItemRenderer`（共享 BEWLR：`BlockEntityWithoutLevelRenderer`，按 `Function<BlockPos, BlockEntity>` 构造占位实体，调 `BlockEntityRenderDispatcher.getRenderer(...).render(...)`）
- 新增 `item/client/LatheItemExtensions`、`DesignDeskItemExtensions`（`IClientItemExtensions.getCustomRenderer()` → 懒创建 BEWLR，避免注册期 `Minecraft.getInstance()` 未就绪）
- `HaloOmniMotiveClient` 注册 `RegisterClientExtensionsEvent`：`event.registerItem(extensions, LATHE_BLOCK_ITEM.get())` 等
- 物品注册保持 `registerSimpleBlockItem`（普通 BlockItem 即可，无需自定义物品类）

- [x] 新增 3 个客户端类并注册
- [x] `./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 确认 3 类已打包
- [ ] **待游戏内验证**：物品栏 / 地面掉落 / 手持应显示 geo 模型

### 变更文件

- 新增：`item/client/GeoBlockItemRenderer.java`、`item/client/LatheItemExtensions.java`、`item/client/DesignDeskItemExtensions.java`
- 修改：`HaloOmniMotiveClient.java`（注册 `RegisterClientExtensionsEvent`）
- `docs/devlog.md` — 本次记录

### 说明

- 该 BEWLR 方案**无需** `GeoItem` / 自定义物品类 / 复制模型类，直接复用方块实体渲染器。
- `models/item/*.json` 保留作后备模型（未走 BEWLR 时的兜底）。

## 2026-08-19 — 变更方案：物品栏/手持改为显示扁平物品贴图（撤销 BEWLR）

**需求变更**：lathe / design_desk 方块物品在物品栏与手持时**不再显示 geo 模型（方块预览）**，改为**扁平物品贴图**（`item/generated` 2D 图标），并创建两张物品贴图占位符。放置后仍显示 geo 模型（不变）。

**改动**：
- **撤销 BEWLR 方案**：`HaloOmniMotiveClient` 移除 `RegisterClientExtensionsEvent` 注册；删除 `item/client/GeoBlockItemRenderer.java`、`LatheItemExtensions.java`、`DesignDeskItemExtensions.java`
- `models/item/lathe.json` / `design_desk.json` → 改为 `item/generated`，`layer0` 指向 `haloomnimotive:item/<id>`
- 新建占位贴图 `textures/item/lathe.png`、`textures/item/design_desk.png`（16×16 品红，用户后续替换）

- [x] 撤销注册 + 删除 3 类
- [x] 物品模型改 `item/generated`
- [x] 两张占位贴图
- [x] `./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 确认 `item/generated` 模型 + 3 张贴图 + BEWLR 类已移除
- [ ] **待游戏内验证**：物品栏 / 手持显示品红物品贴图；放置后仍显示 geo 模型

### 变更文件

- 删除：`item/client/GeoBlockItemRenderer.java`、`LatheItemExtensions.java`、`DesignDeskItemExtensions.java`
- 修改：`HaloOmniMotiveClient.java`（移除扩展注册）、`models/item/lathe.json`、`models/item/design_desk.json`
- 新增：`textures/item/lathe.png`、`textures/item/design_desk.png`
- `docs/devlog.md` — 本次记录

### 说明

- 该方案为**标准物品模型路径**：`models/item/<id>.json`（`item/generated`）+ `textures/item/<id>.png`，与 `carkey` 一致。
- 后续用户填充正式贴图时，替换 `textures/item/lathe.png` / `design_desk.png` 即可。
- `blockstates/`、`models/block/*`、`geo/*`、方块实体渲染器均未变。

## 2026-08-19 — lathe / design_desk 添加水平朝向（FACING）属性

**需求**：两个方块赋予**水平 4 方向**（N/E/S/W）朝向属性，放置按玩家朝向确定，模型随朝向旋转。

**关键**：GeckoLib `GeoBlockRenderer` 已内置朝向处理（`getFacing()` 读 `HorizontalDirectionalBlock.FACING`，`rotateBlock()` 旋转模型）——渲染器零改动。

**改动**：
- `LatheBlock` / `DesignDeskBlock`：继承改为 `HorizontalDirectionalBlock implements EntityBlock`；新增 `getStateForPlacement`（`context.getHorizontalDirection().getOpposite()`）；保留 `codec()` / `newBlockEntity` / `getRenderShape → INVISIBLE`
- `blockstates/lathe.json` / `design_desk.json`：单变体 → 4 个 `facing` 变体（north 0° / east 90° / south 180° / west 270°）

- [x] 两个方块类重写 + blockstate 4 变体
- [x] `./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 确认 blockstate 含 4 朝向
- [ ] **待游戏内验证**：放置朝向随玩家、geo 模型按朝向旋转、物品栏仍为扁平贴图

### 变更文件

- 修改：`block/LatheBlock.java`、`block/DesignDeskBlock.java`、`blockstates/lathe.json`、`blockstates/design_desk.json`
- `docs/devlog.md` — 本次记录

### 说明

- 物品栏图标（`item/generated`）、`geo/*.geo.json`、方块实体/渲染器均未改动。
- 模型朝向约定：放置时方块正面朝向放置者；GeckoLib 按 FACING 自动旋转。

## 2026-08-19 — 修复：放置方块导致游戏崩溃（FACING 未注册）

**问题**：添加 FACING 后，放置 lathe / design_desk 方块时游戏崩溃。

**根因（源码验证）**：`HorizontalDirectionalBlock` **只定义了 `FACING` 常量，但不在 `createBlockStateDefinition` 中注册它**（vanilla 子类需自行注册）。我的方块没加该方法 → 状态定义里没有 `FACING` 属性 → 放置时 `getStateForPlacement` 里 `setValue(FACING, …)` 抛 `IllegalArgumentException` → 崩溃。

**修复**：在两个方块类补上
```java
@Override
protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    builder.add(FACING);
}
```
并补 `Block` / `StateDefinition` import。

- [x] `LatheBlock` / `DesignDeskBlock` 增加 `createBlockStateDefinition`
- [x] `./gradlew.bat build` → **BUILD SUCCESSFUL**
- [ ] **待游戏内验证**：放置不再崩溃，朝向随玩家、模型按朝向旋转

### 变更文件

- 修改：`block/LatheBlock.java`、`block/DesignDeskBlock.java`
- `docs/devlog.md` — 本次记录

## 2026-08-19 — 修复 design_desk 朝向相反

**问题**：design_desk 放置后模型朝向反了（lathe 正常）。

**修复**：`DesignDeskBlock.getStateForPlacement` 由 `context.getHorizontalDirection().getOpposite()` 改为 `context.getHorizontalDirection()`（朝向翻转 180°）。

- [x] 修改 `DesignDeskBlock.java` 放置朝向
- [x] `./gradlew.bat build` → **BUILD SUCCESSFUL**
- [ ] **待游戏内验证**：design_desk 正面朝向正确

### 变更文件

- 修改：`block/DesignDeskBlock.java`
- `docs/devlog.md` — 本次记录

## 2026-08-19 — 设置 design_desk / lathe 碰撞箱

**需求**：
- design_desk：长 2 × 宽 1 × 高 2（长轴随 FACING 旋转）
- lathe：长 2 × 宽 2 × 高 1（方形，无需旋转）

**实现**：两个方块类重写 `getShape`（碰撞箱默认继承 getShape，选中框/碰撞同步）：
- `DesignDeskBlock`：`SHAPE_Z = Block.box(0,0,-8,16,32,24)`（朝向 N/S 长轴 Z）、`SHAPE_X = Block.box(-8,0,0,24,32,16)`（朝向 E/W 长轴 X），按 `FACING.getAxis()` 选择
- `LatheBlock`：`SHAPE = Block.box(-8,0,-8,24,16,24)`（2×2 脚印、高 1、居中）

- [x] 两个方块类添加 `getShape`
- [x] `./gradlew.bat build` → **BUILD SUCCESSFUL**
- [ ] **待游戏内验证**：选中框/碰撞符合尺寸，design_desk 长轴随朝向旋转

### 变更文件

- 修改：`block/DesignDeskBlock.java`、`block/LatheBlock.java`
- `docs/devlog.md` — 本次记录

## 2026-08-19 — 调整 lathe / design_desk 碰撞箱偏移与长宽

**需求（按玩家放置方向）**：
- **lathe**：碰撞箱向右 0.5、向后 0.5（lathe FACING = 玩家朝向相反）
- **design_desk**：长宽搞反了（长轴应垂直朝向）+ 碰撞向左 0.5（FACING = 玩家朝向）

**实现**（`getShape` 内按 `FACING` 计算偏移）：
- `LatheBlock`：`playerDir = FACING.getOpposite()`；`right = playerDir.getClockWise()`、`back = playerDir.getOpposite()` → `SHAPE.move(右+后 ×0.5)`
- `DesignDeskBlock`：长轴选择改为 `axis==X ? SHAPE_Z : SHAPE_X`（长轴垂直朝向）；`left = FACING.getCounterClockWise()` → `shape.move(左 ×0.5)`

- [x] 两个方块 `getShape` 更新
- [x] `./gradlew.bat build` → **BUILD SUCCESSFUL**
- [ ] **待游戏内验证**：lathe 碰撞偏右后 0.5、design_desk 长宽正确且偏左 0.5

### 变更文件

- 修改：`block/LatheBlock.java`、`block/DesignDeskBlock.java`
- `docs/devlog.md` — 本次记录

## 2026-08-19 — 多格碰撞结构（Multi-block Collision）

**背景**：扩展碰撞箱存在固有限制——覆盖格为空 → 可在碰撞范围内放置方块、移动碰撞不稳定。用户选择**多格结构**方案彻底解决。

**实现**：
- 新增 `block/MultiBlockHorizontalBlock.java`（抽象基类）：覆盖格校验、放置填充方块、级联清理、并集碰撞
- 新增 `block/CollisionFillerBlock.java`：隐形整格碰撞方块（INVISIBLE、Shapes.block 碰撞、无遮挡/无光照/不可推动/无掉落）；`onRemove` 时 3×3 内找主方块级联破坏
- `LatheBlock` / `DesignDeskBlock` 改为继承基类：
  - lathe footprint = 主格 + 右 + 后 + 右下对角（2×2，高1）
  - design_desk footprint = 主格 + 左（2×1，高2，长轴垂直朝向）
- 注册 `COLLISION_FILLER_BLOCK`（无物品，不可获取）；Properties 谓词：`isSuffocating`/`isViewBlocking`/`isValidSpawn` 全 false
- 资源：`blockstates/collision_filler.json` + `models/block/collision_filler.json`

**关键点**：
- 放置校验：`getStateForPlacement` 检查所有覆盖格 `canBeReplaced`，被占则无法放置
- 幂等：`onPlace` 仅对空气格放置填充
- 级联：主 `onRemove` 清填充；填充 `onRemove` 破坏主方块（master 在 onRemove 前已置空气 → 递归有界）

**编译修复**：`isViewBlocking`/`isSuffocating`/`isValidSpawn` 是 BlockState 级方法不能 `@Override`，改用 `Properties` 谓词。

- [x] 新增 2 类 + 改造 2 主方块 + 注册 + 资源
- [x] `./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 确认类与资源
- [ ] **待游戏内验证**：覆盖格实体阻挡、范围内不可放方块、破坏级联

### 变更文件

- 新增：`block/MultiBlockHorizontalBlock.java`、`block/CollisionFillerBlock.java`、`blockstates/collision_filler.json`、`models/block/collision_filler.json`
- 修改：`block/LatheBlock.java`、`block/DesignDeskBlock.java`、`HaloOmniMotive.java`（注册填充方块）
- `docs/devlog.md` — 本次记录

## 2026-08-19 — 修正：design_desk 填充方块应 2 格高、主方块碰撞回归单格

**问题**：
1. design_desk 高 2 格，但填充方块固定 1 格高（碰撞只覆盖下半格）
2. 主方块碰撞仍是多格并集（应由填充方块覆盖其他格）

**修复**：
- `CollisionFillerBlock` 新增 `BooleanProperty TALL`：`getShape` 按 `tall` 返回 2 格（0..32）或 1 格（0..16）碰撞；`createBlockStateDefinition` 注册 `tall`；blockstate 补 `tall=false/true` 变体
- `MultiBlockHorizontalBlock.placeFillers`：按 `cellShape().max(Y) > 1.0` 设置填充方块的 `tall`（design_desk → 2 格、lathe → 1 格）
- `MultiBlockHorizontalBlock.getShape`：主方块碰撞**回归单格**（`cellShape()`），其他覆盖格由填充方块负责

- [x] 填充方块 TALL 属性 + 按高度放置
- [x] 主方块碰撞改回单格
- [x] `./gradlew.bat build` → **BUILD SUCCESSFUL**
- [ ] **待游戏内验证**：design_desk 填充方块 2 格高、主方块自身 1 格碰撞

### 变更文件

- 修改：`block/CollisionFillerBlock.java`（TALL）、`block/MultiBlockHorizontalBlock.java`（单格碰撞 + TALL 放置）、`blockstates/collision_filler.json`
- `docs/devlog.md` — 本次记录

## 2026-08-19 — 修正：design_desk 第二层用独立 1×1 填充方块堆叠（撤销 TALL 属性）

**需求澄清**：design_desk 的占位方块应**用 1×1 填充方块填充第二层**（堆叠），而不是把单格碰撞改为 2 格高。

**改动**：
- `CollisionFillerBlock`：**撤销 `TALL` 属性**，`getShape` 回归 `Shapes.block()`（固定 1×1 整格）；blockstate 回归单变体
- `MultiBlockHorizontalBlock.placeFillers`：移除 TALL 设置，直接用默认填充状态
- `DesignDeskBlock.footprintOffsets`：加入 **y=1 第二层**格子（主格上方 + 左格上方）→ 每个格子单独放 1×1 填充方块
- `DesignDeskBlock.cellShape`：回归 1 格高（`Block.box(0,0,0,16,16,16)`）；第二层由上方填充方块覆盖
- `LatheBlock`：无需改动（本就是 1 格高 + 水平 2×2 footprint）

- [x] 撤销 TALL、第二层用 1×1 填充堆叠
- [x] `./gradlew.bat build` → **BUILD SUCCESSFUL**
- [ ] **待游戏内验证**：design_desk 主格与左格上下两层各有 1×1 填充；主方块自身 1 格碰撞

### 变更文件

- 修改：`block/CollisionFillerBlock.java`（撤销 TALL）、`block/MultiBlockHorizontalBlock.java`（移除 TALL 逻辑）、`block/DesignDeskBlock.java`（footprint 加第二层 + 单格碰撞）、`blockstates/collision_filler.json`
- `docs/devlog.md` — 本次记录

## 2026-08-19 — 修复：相邻机器连锁破坏（填充方块归属校验）

**问题**：两台 lathe/design_desk 相邻放置时，挖掘其中一台的方块会**连锁破坏另一台**（部分被破坏、结构残留），多场景复现。

**根因**：`CollisionFillerBlock.onRemove` 用 3×3 **盲搜"任意主方块"**，相邻机器时可能误删邻居机器的主方块，且级联清理中每个填充方块再次盲搜 → 跨机器连锁。

**修复**：填充方块破坏时只破坏**其 footprint 包含自己**的主方块（归属校验）：
```java
if (s.getBlock() instanceof MultiBlockHorizontalBlock machine) {
    BlockPos offset = pos.subtract(p);
    if (machine.footprintOffsets(s.getValue(HorizontalDirectionalBlock.FACING)).contains(offset)) {
        level.destroyBlock(p, false);
        break;
    }
}
```
- 每台机器的 footprint 由其 FACING 决定，填充格只属于一台机器（放置校验已防重叠）→ 相邻机器互不影响
- 级联清理中，已被移除机器的填充方块搜索时找不到归属主方块（其 master 已为空气）→ 不再误删邻居

- [x] 归属校验修复
- [x] `./gradlew.bat build` → **BUILD SUCCESSFUL**
- [ ] **待游戏内验证**：相邻机器挖掘不再连锁破坏

### 变更文件

- 修改：`block/CollisionFillerBlock.java`（`onRemove` 归属校验）
- `docs/devlog.md` — 本次记录

## 2026-08-19 — 文档同步：核对进度并更新现状文档

**背景**：开发中讨论，先逐文件核对 docs 与真实代码 / 构建状态，再同步过时内容。

**核对结论**：S1-1 主体已完成（见本文档顶部「当前进度速览」）；`dev-guide.md` / `overview.md` / `roadmap.md` / `README.md` 存在过时描述（构建命令仍推荐旧规避方式、状态仍写 S0 无内容、代码结构缺实际包等）。

**改动**：
- `overview.md`：当前状态更新为 S1-1 主体完成；技术栈加 GeckoLib；代码结构更新为真实包结构
- `roadmap.md`：当前状态细化 S1-1 进展；S1-1 行标注进度
- `dev-guide.md`：构建主流程恢复为 `./gradlew.bat build`（wrapper 9.2.1）；旧规避命令移入「历史记录」；wrapper / 配置缓存章节更新为已修复现状
- `README.md`：术语表加「多格结构 / 填充方块」「GeckoLib（壁虎）」；导读技术栈加 GeckoLib
- `devlog.md`：顶部加「当前进度速览 + 待验证清单」

**说明**：纯文档改动，无代码变更；`architecture.md` / `content.md` 等前瞻规划文档未动。

## 2026-08-19 — 计划调整：疣猪号提前到 GUI 之前

**背景**：预期 GUI（设计台 / 车床）内容需要**渲染疣猪号模型预览**，因此将疣猪号相关项目提前到 GUI 之前。

**调整后的顺序**：
- **S1-2**：疣猪号**基本驾驶与物理**（驾驶、动态悬挂、甩尾、速度、侧翻；规范包格式写法等）——**提前**；
- **S1-3**：两个方块 **GUI** + 疣猪号 **3 项改装系统** + **车钥匙系统**（制作 GUI 的同时完成改装与车钥匙）——原 S1-1 的 GUI 与改装合并至此；
- **S1-4**：疣猪号炮台开发（原 S1-3）；
- **S1-5**：完全移植疣猪号和猫鼬号（原 S1-4）。

**改动**：`roadmap.md`（阶段表 / 当前状态 / 疣猪号目标）、`overview.md`（待办 / 下一步）、`README.md`（开发主线）、`devlog.md`（进度速览）。

**说明**：纯文档改动，无代码变更。

## 2026-08-19 — S1-2 准备：疣猪号（M12，内部名 `m12`）占位资源

**目标**：为疣猪号 M12 创建**动画 / 模型 / 纹理占位符**。疣猪号内部注册名定为 **`m12`**（显示名"疣猪号"；沿用 design.md snake_case 约定）。疣猪号为载具**实体**（非方块），Java 代码（实体 / 渲染器 / 物理）属 S1-2。

### 步骤记录

- [x] `geo/m12.geo.json` — 占位空 Geo 模型（`geometry.m12`）；**随后由用户替换为真实 M12 模型**（512×512，含 root / wheel / wheelL/R / base / front_bumper 等骨骼）
- [x] `textures/entity/m12.png` — 纯品红占位贴图（512×512，对齐模型贴图尺寸；`textures/entity/`，区别于方块贴图的 `textures/block/`）
- [x] `animations/m12.animation.json` — 空动画占位 `{}`（与 design_desk / lathe 一致）
- [x] 内部名称更正：资源文件与 geo identifier 由 `warthog` → `m12`；design.md 注册 ID 示例同步
- [x] 校验：仓库内无 `warthog` 残留；`./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 内确认 3 个资源以 `m12` 命名

### 变更文件

- 新增：`geo/m12.geo.json`（用户真实模型）、`textures/entity/m12.png`、`animations/m12.animation.json`
- `docs/design.md`（注册 ID / 命名空间示例 `warthog` → `m12`）、`docs/devlog.md`

### 待办

- 正式纹理待用户填充（替换 `textures/entity/m12.png`）
- S1-2：疣猪号实体类 + GeoModel + 渲染器 + 基本轮式物理

## 2026-08-19 — S1-2 讨论：M12 早期驾驶物理定稿（文档）

**背景**：规划 M12 载具的驾驶与物理（**早期简单物理，非最终**）。本次为**讨论 + 计划 + 文档书写**，代码实现留待下一步。

**讨论确认的物理规格**（写入新文档 `docs/physics.md`）：
- 加减速：W +2.5 m/s²（封顶 100 km/h = 27.78 m/s）；S −8 m/s²（**用户确认**）
- 转向：目标 ω = min(v/5, 2 rad/s)——恒定半径 5 m + 封顶角速度（**用户确认**）
- 侧向 G = v·ω/g；**G>0.6 进甩尾**（≈19.5 km/h 触发），**G<0.4 恢复**（滞回防抖）；甩尾中速度方向按 0.5ω 转，恢复后以 2 rad/s 平滑对齐（**用户确认**）
- 碰撞：θ>45° 清零；20°–45° **每 tick ×3/4**（**用户确认**）；<20° 不处理
- 跨越 2 格高：前进受阻且障碍 ≤2 格、顶可通行则自动抬升
- 贴地移动；无输入匀速滑行；驾驶位 1 人；进入方式 /summon + 右键上车

**改动**：
- 新建 `docs/physics.md`（完整物理设计：参数表 / 公式 / 状态机 / 可调参数 / 实现要点）
- `docs/roadmap.md`（当前状态与 S1-2 行细化）、`docs/overview.md`（S1-2 进行中）、`docs/README.md`（导航 + 术语表「侧向 G / 甩尾」）、`docs/design.md`（载具资源命名约定）

**说明**：纯文档改动，无代码变更；S1-2 实体与物理实现为下一步。

## 2026-08-20 — S1-2 实现：M12 载具实体 + 早期驾驶物理

**目标**：按 [physics.md](physics.md) 定稿规格实现 M12 载具实体（`haloomnimotive:m12`），可 `/summon` 生成、右键上车、WASD 驾驶。

### 新增

- `entity/M12Vehicle.java` — 载具实体（`extends Entity implements GeoEntity`）：
  - 物理仅在服务端 tick 运行（客户端跟随同步位置/朝向）
  - 加减速：W +2.5 m/s²、S −8 m/s²、无输入 −2.5 m/s²，封顶 27.78 m/s（100 km/h）
  - 转向：ω = min(v/5, 2 rad/s)，A 左转/D 右转
  - 侧向 G 与甩尾状态机：G>0.6 进甩尾、G<0.4 恢复（滞回）；甩尾中速度方向按 0.5ω 转，恢复后 2 rad/s 平滑回正
  - 碰撞：θ>45° 清零、20°–45° 每 tick ×3/4、<20° 不处理（用 speed/velocityYaw 方向取法线）
  - 2 格攀爬（按速度方向探测前柱）、贴地（3 格内吸附，否则重力下坠）
  - 右键上车、单驾驶位、座位随车身旋转；矩形碰撞箱按朝向就近轴向
- `entity/client/M12Model.java` + `M12Renderer.java` — GeckoLib 模型/渲染器（`geo/m12.geo.json`、`textures/entity/m12.png`、`animations/m12.animation.json`）

### 修改

- `HaloOmniMotive.java` — 新增 `ENTITY_TYPES` DeferredRegister + `M12`（`sized(6.0, 2.2)`、`clientTrackingRange(16)`、`updateInterval(1)`）
- `HaloOmniMotiveClient.java` — 注册 `M12Renderer`
- `docs/devlog.md` — 本次记录

### 复核（并行 agent 对照 physics.md 规格 + MC 1.21.1 API）

发现并修复：
- **碰撞惩罚失效（major）**：`Entity.move()` 在水平碰撞时会把被阻挡的 delta 分量清零，导致按 `getDeltaMovement()` 取方向时惩罚分支永不触发 → 改为用 `speed`/`velocityYaw`（预期运动方向）
- **座位旋转错误（major）**：`Vec3.yRot` 接收弧度且需负 yaw（对齐原版 Boat 写法）
- **矩形碰撞箱不随朝向旋转（major）**：改为按 yaw 就近轴向取向（长轴跟随行驶方向）
- **攀爬探测方向（minor）**：改为沿速度方向而非车头方向
- **甩尾状态机（minor）**：进入甩尾时复位 `recovering`
- **贴地（info）**：吸附距离收紧到 3 格（避免 1–9 格台阶瞬间传送）、下坠改用 g=9.81 并封顶
- **规格合规（info）**：正面碰撞分支移除 `velocityYaw = getYRot()`（规格只改大小不改方向）
- 碰撞 θ 约定加注释（`acos(dot)−90`，依赖 MC 外法线约定）

### 已知调试点（游戏内验证）

- 转向符号（A 左/D 右 的 yaw 增减）、模型朝向（front 为 -Z 处）
- 座位高度/横向、模型轮子与地面锚点（模型最低点在 y=4.8px，可能需要渲染/模型锚点调整）
- 尺寸 LENGTH 6.0 / WIDTH 2.6 / HEIGHT 2.2（按模型实测，可调）

### 待验证

- **待游戏内验证**：`/summon haloomnimotive:m12` 上车驾驶、加减速/极速、转弯、高速甩尾、碰撞三档、2 格攀爬、贴地

## 2026-08-20 — 修复 M12：碰撞箱锚点 + 客户端位置回拉

**问题 1（载具不动/插地）**：`makeBoundingBox` 用 `AABB.ofSize(position(), ...)` 把碰撞箱**以实体位置为中心**，而 MC 约定是**底部在 `getY()`**。载具生成时底部插进地里 1.1 格 → `move()` 被地面顶住 → 速度照涨但位置不动（日志佐证：speed 5.375、disp 0）。

**修复 1**：`makeBoundingBox` 改为底部对齐 `getY()`（长轴仍随朝向就近轴向）；`snapToGround`/`tryClimb` 同步改为按 `getY()` 算底部、吸附射线从碰撞箱上方投、攀爬探测加 +0.001 防把脚底地面误判为墙。

**问题 2（下车后才移动）**：骑行时客户端 `isControlledByLocalInstance()` 为 true（本地玩家是驾驶员）→ 每 tick 发 `ServerboundMoveVehiclePacket` 上报载具旧位置 → 服务端 `handleMoveVehicle`（检查 `getControllingPassenger()==玩家`）把载具**传送回旧位置**，与服务端物理每 tick 拉扯 → 车上几乎不动；**下车后**客户端不再发包，物理才生效。

**修复 2**：重写 `isControlledByLocalInstance()` → `false`，客户端不再发移动包，服务端物理成为唯一权威。

**验证**：日志确认上车驾驶时 `disp` 非 0、`move post` 位置变化、`hColl=false`（载具随 W 前进）。

> 调试日志（M12 tick/input/move pre/post）暂保留（1 秒/辆），待其余问题确认后移除。

## 2026-08-20 — M12 简化：移除碰撞物理，车身可旋转

**需求**：碰撞物理存在 bug，先移除；并确保车身能旋转（A/D 转向）。

**改动**：
- 删除 `handleCollision()` 及其调用（角度惩罚：θ>45° 清零 / 20–45° ×3/4 / <20° 不处理）——载具不再因撞击减速/停止
- 移除不再使用的 `Direction` import
- 保留 `move()` 的物理阻挡（方块仍会挡住 AABB），但无角度惩罚；`snapToGround`/`tryClimb` 不变
- 车身旋转链路确认：A/D → 服务端 `setYRot` → 同步 → `GeoEntityRenderer.applyRotations` 按 `180−yaw` 旋转模型（已验证渲染器源码）

**说明**：碰撞物理后续按新版设计再实现；本次为早期简化，让驾驶/转向先跑通。

## 2026-08-20 — M12 碰撞箱改为原版生物样式

**需求**：自制的矩形碰撞箱（按朝向就近轴向 6×2.6）存在 bug（45° 处跳变、与转向不匹配），改为**原版生物碰撞箱**。

**改动**：
- 移除 `makeBoundingBox()` / `getDimensions(Pose)` 重写 → 使用默认 `EntityDimensions.makeBoundingBox`（**方形底、底部在 `getY()`**）
- EntityType `.sized(WIDTH, HEIGHT)` = `.sized(2.6, 2.2)`（原 `max(LENGTH,WIDTH)=6.0`）
- `tryClimb` 探测距离按新箱子改为 `WIDTH/2 + 0.3`
- 移除未用的 `LENGTH` 常量与 `AABB`/`Pose` import

**说明**：箱子为 2.6×2.6×2.2 方形（底部贴 `getY()`），约 6 格长的模型前后会外露（原版船只/矿车同风格，碰撞箱小于模型）；尺寸可调。

## 2026-08-20 — M12 甩尾修正：松转向不再瞬间抓地 + 进入甩尾速度损耗

**需求（用户反馈）**：
1. 松 A/D 后侧向 G 立即归零 → 甩尾瞬间结束 → 应持续到侧滑自然恢复
2. 进入甩尾应有对应的速度损耗

**改动**（`updatePhysics` 甩尾状态机）：
- **进入**仍用转向侧向 G（>0.6）；进入瞬间按 `min(0.3, 0.1·G)` 比例损耗速度（可调）
- **甩尾中侧向 G 改为按侧滑角计算**：`driftG = slide/50`（50° 侧滑 = 1.0 G），**不依赖转向输入**——松 A/D 不会瞬间抓地
- **松转向**时速度方向以 `SLIP_DECAY`（0.8 rad/s，可调）滑移回正，侧滑自然消退
- **退出**：driftG < 0.4（≈ 侧滑 < 20°）→ 平滑回正（2 rad/s）
- 更新 `physics.md` §5 状态机、§6 标注碰撞已移除、§9 参数表

**待游戏内验证**：高速转向触发甩尾、甩尾中松 A/D 持续侧滑并自然回正、进入甩尾速度下降。

## 2026-08-20 — M12 移动平滑化：去掉每 tick 坐标覆写

**需求（用户反馈）**：载具移动不平滑，怀疑是强制覆写坐标而非自然移动。

**根因**：`snapToGround` 每 tick 用 `setPos` 硬改 Y（强制覆写），打断客户端位置插值（`handleMoveEntity` 对非本地控制实体做 3 步 lerp）。

**改动**：
- 删除 `snapToGround()`（每 tick `setPos`）
- 新增 `updateFallSpeed()`：向下按「地形落差 / 限速 15 m/s」计算下落速度，与水平位移合并进 `deltaMovement`，由 `move()` 碰撞自然落地（贴地但平滑）
- `move()` 后 `verticalCollisionBelow` 复位下落速度
- `SNAP_DISTANCE` 3→16（地形射线范围）、`MAX_FALL_SPEED` 40→15（下落上限）
- 保留 `tryClimb`（仅攀爬时 `setPos`，条件触发非每 tick）

**说明**：载具现在横向/纵向都通过 `move()` 移动，客户端 lerp 生效；仅攀爬（跨 2 格障碍）仍为一次抬升。

## 2026-08-20 — M12 甩尾侧向损耗 + 触发阈值 + 客户端预测平滑

**需求（用户反馈）**：
1. 甩尾应损失**侧向速度**而非整体速度，损耗效率 = 刹车（8 m/s²）
2. 低速转弯不应触发甩尾（希望 ~40 km/h 起）
3. 车身位置一跳一跳（渲染不平滑）

**改动**：
1. **甩尾侧向损耗**：速度改为**前/侧向分量分解**——前向由 W/S 驱动；甩尾期间**侧向分量按 8 m/s²（=刹车）衰减**；去掉进入时整体扣速
2. **触发阈值**：`DRIFT_G_ENTER` 0.6 → **2.25**（R=5m 下对应 ~40 km/h 全转向锁触发）
3. **渲染平滑（客户端预测）**：根因是客户端 `xo` 未刷新 → 渲染按 20TPS 数据包快照跳变。改为**本地玩家驾驶时客户端也跑同一套物理**（客户端每 tick 自己移动，渲染插值平滑；服务端仍权威、经位置包校准）

**说明**：客户端预测仅限「本地玩家驾驶」的载具；多人中其他玩家的载具仍跟随服务端同步位置。

**修复倒车 bug**：无输入时 `forward -= 自然减速` 减成负数 → `speed=√(f²+l²)` 为正但 `velocityYaw=yaw+180°` → 载具向后移且停不下来。已把**前进分量钳制 ≥0**（无倒档，W 前进 / S 刹车）。

## 2026-08-20 — M12 模型随转向旋转

**需求（用户反馈）**：载具转向时模型不跟着转。

**根因**：`GeoEntityRenderer.actuallyRender` 调 `applyRotations(..., lerpBodyRot, ...)`，而 `lerpBodyRot = (livingEntity == null) ? 0 : ...`——**纯 `Entity`（非 LivingEntity）时渲染 yaw 恒为 0** → 模型永远只转 180°，不随转向。

**修复**：`M12Renderer` 覆盖 `applyRotations`，直接用载具 `Mth.rotLerp(partialTick, yRotO, getYRot())` 旋转（`180 − yaw`，与 GeckoLib 朝向约定一致）。

## 2026-08-20 — M12 甩尾转向惯性（反打方向）

**需求（用户反馈）**：为甩尾的转向加入惯性，使玩家靠甩尾过弯需要**略微反打方向**。

**改动**（`updatePhysics`）：
- 新增 `yawRate`（车头角速度，rad/s）状态，替代原先瞬时 `setYRot(yaw+ω·dt)`
- 转向惯性：`yawRate` 以 `(目标−当前)·响应率·dt` 逼近目标——**抓地时响应快（15/s，几乎瞬时），甩尾时响应慢（2.5/s，有动量）**
- 甩尾中松转向后 yawRate 缓慢衰减 → 车头继续转（惯性）→ 需**反打方向**拉回
- 侧向 G 改用**实际 yawRate**（非目标值）计算进入阈值
- 进入条件加 `!recovering` 守卫（防止惯性衰减期反复进甩尾）

**修正**：原实现让抓地转向也有惯性、且用 `yawRate` 算进入侧向 G（建立期间自然减速 → 进不了甩尾）。改为：
- **抓地转向恢复瞬时**（无惯性，`setYRot(yaw+ω·dt)`）
- 进入侧向 G 恢复用**目标 omega**（瞬时判定）→ 甩尾可正常进入
- **惯性仅甩尾时生效**：`yawRate` 缓慢建立/衰减，需反打稳住
- `DRIFT_G_ENTER` 2.25→2.2（~39 km/h，留余量）

**可调**：`DRIFT_STEER_INERTIA=2.5`（甩尾转向响应越慢，惯性越强、越需要反打）。

**修复「无法进入甩尾」**：甩尾进入后第一帧侧滑角≈0，而退出条件「侧滑<20°」立即满足 → 一进入就退出、进 recovering → 无法再进。改为**退出需「未在转向 && 侧滑<20°」**——转向中甩尾不退出（侧滑有时间发展），松转向后侧滑衰减到阈值才恢复抓地。

**修正惯性方向（用户澄清）**：惯性**不是锁死在发起方向**，而是「转向有动量但 A/D 可双向微调、反打可对抗惯性」。甩尾中 `yawRate` 跟随输入方向（`turn·ω`）但因响应慢而抵抗变化——反打方向需持续按住才能逐渐把转速压过来。撤销 `driftDir` 锁定。

**加强反打阻力**：同向微调保持 2.5/s 响应，**反打（输入与当前转向相反）响应降为 0.8/s**——对抗惯性明显更难、需更长时间按住。

**保持惯性（松手不衰减）**：甩尾中**无输入时保持当前 yawRate**（车继续按惯性转向，不因松手变弱）；甩尾仅靠侧滑消退（侧向按刹车衰减、滑到 <20°）自然结束。

**惯性随速度变化**：甩尾响应率乘以 `1/(1+速度×0.05)`——速度越高响应越慢、惯性越强（阻力越大）。
**抓地转向线性增长**：抓地时 `yawRate` 以 `6 rad/s²` **线性爬升**到目标转速（按 A/D 不再瞬间满舵），松手线性回 0（4→6 加快）。
**极限抓地侧向 G 1.0**：`DRIFT_G_ENTER` 2.2 → **1.0**（轮胎抓地极限，甩尾触发速度 ~39 → ~25 km/h）。

**基础转向半径 5→8 m**：ω = v/8（低速恒 8 m，角速度封顶 2 rad/s 在 v=16 m/s≈57.6 km/h 处生效，之后 R=v/2）；甩尾触发速度随半径变为 ~32 km/h（G=v²/(8·g)=1.0 → v≈8.9 m/s）。

**甩尾旋转惯性调小**：同向响应 2.5→3.5 /s、反打阻力 0.8→1.2 /s（惯性更小、更好控制）。

## 2026-08-21 — M12 低速甩尾推头修复 + 转向爬升加快

**需求（用户反馈）**：低速（刚过甩尾触发阈值 ~32–40 km/h）甩尾时载具**推头**（画大弯、转弯不足），推测低速甩尾惯性偏大、转向线性爬升偏慢。

**根因**：甩尾目标角速度与抓地同为 `ω = min(speed/8, 2)`，低速时仅 ~1.1–1.3 rad/s，路径半径被钉在 8 m；且侧向衰减 8 m/s² 压过低速 `speed·ω` 能产生的侧滑（9 m/s 下净增仅 2.1 m/s²）→ 侧滑发展极慢，看起来就是推头。**只调响应/爬升不够——上限仍是 speed/8**。

**改动**：
- **转向爬升** 6 → **9 rad/s²**（+50%，更跟手，仍无瞬间满舵）。
- **甩尾响应**：同向 3.5 → **6.0 /s**、反打 1.2 → **2.0 /s**、惯性速度系数 0.05 → **0.12**（低速惯性变小、高速基本不变；v=9 → 2.41→2.88/s，v=27.78 → 1.46→1.39/s）。
- **新增甩尾最小角速度 `DRIFT_MIN_OMEGA = 1.5` rad/s**：甩尾分支目标 `ω_drift = min(max(speed/8, 1.5), 2.0)`；进入判定的侧向 G 与抓地转向仍用 kinematic `speed/8`。v < 12 m/s（<43 km/h）甩尾路径收紧（v=9 时 8 m → 6 m）、侧滑能快速发展，真正"甩"起来；v ≥ 12 m/s 自然失效，高速手感不变。

**可调**：仍推头 → 上调 `DRIFT_MIN_OMEGA`（1.5→1.8）；低速甩尾过猛 → 下调或回调响应。

## 2026-08-21 — M12 甩尾进入判定改为「实际侧向 G」

**需求（用户观察）**：甩尾进入临界值似乎按**速度**算而非按**实际侧向 G**。核对属实。

**根因**：`lateralG = speed · omega / g`，其中 `omega = min(speed/8, 2)` 是**满舵目标角速度**、由 speed 导出 → 封顶前 `lateralG = speed²/(8g)`，纯速度函数。进入判定等价于「speed > ~32 km/h 且按着 A/D」，与车辆实际转向角速度 `yawRate` 无关。

**改动**：`lateralG = speed · |yawRate| / g`（`M12Vehicle.updatePhysics`）——用**实际**转向角速度，车辆确实在过弯、实际 G 超过抓地极限才甩尾。
- 高速轻点 A/D 不甩尾（yawRate 未建立）；持续转向后 G 建立、随即甩尾。
- 进入有小段建立延迟（爬升 9 rad/s²，~0.04–0.12s），符合真实「打方向→车头转→突破抓地」。
- 阈值速度不变（满舵稳定后最大 G 仍 = speed²/(8g)），不回归「无法进入甩尾」。

**可调**：`DRIFT_G_ENTER=1.0` 现在对应**真实**抓地极限。

## 2026-08-21 — M12 抓地转向：基础速率 6 + 反打加速 12

**需求（用户反馈）**：抓地转向的方向变化速率改为基础 **6 rad/s²**；反打方向（输入与当前转向相反、方向盘未回正）时加速到 **12 rad/s²**。

**改动**（`M12Vehicle` 抓地分支）：
- `STEER_RAMP_RATE` 9 → **6.0 rad/s²**（按下/松手线性爬升）。
- 新增 `STEER_COUNTER_RAMP_RATE = 12.0 rad/s²`：条件 `steering && turn·yawRate < 0`（输入方向与当前旋转方向相反）时用 12，yawRate 越过 0 进入输入侧后自动回落 6。
- 仅抓地分支；甩尾惯性（`DRIFT_COUNTER_RESISTANCE`）不受影响。

**可调**：`STEER_RAMP_RATE=6`、`STEER_COUNTER_RAMP_RATE=12`。

## 2026-08-21 — M12 抓地松手瞬间回正（删除线性回正）

**需求（用户反馈）**：删除抓地状态下松手回正的线性过程——松手时方向盘瞬间回正。

**改动**（`M12Vehicle` 抓地分支）：`!steering` 时 `yawRate` 直接归 0（不再以 6 rad/s² 线性回 0）；按下/反打仍线性爬升（6/12 不变）。

## 2026-08-21 — M12 抓地转向统一 3 rad/s²

**需求（用户反馈）**：松开方向 **3 rad/s² 线性回正**、按下（同向/起打）**3 rad/s² 线性爬升**、反打（方向盘未回正）**3 rad/s²** 回正并打向另一侧。

**改动**（`M12Vehicle` 抓地分支）：
- 撤销"瞬间回正"，恢复松手线性回正；`STEER_RAMP_RATE` 6 → **3**、`STEER_COUNTER_RAMP_RATE` 12 → **3**（当前同基础，保留独立常量可单独调）。
- 抓地所有转向变化（按下/松手/反打）统一 **3 rad/s²** 线性。

## 2026-08-21 — M12 甩尾同向响应 6→8（反打保持 2.0）

**需求（用户反馈）**：甩尾转向惯性有点大，但反打方向阻力刚好。

**改动**：`DRIFT_STEER_INERTIA` 6.0 → **8.0 /s**（同向微调响应更高、惯性更小）；`DRIFT_COUNTER_RESISTANCE` 保持 **2.0 /s**。反打:同向比 0.33 → 0.25（反打相对更需按住）。

## 2026-08-21 — M12 修复甩尾停车后原地转向

**需求（用户反馈）**：甩尾状态下车停下来后仍能原地转向；甩尾时按住方向键停车后能一直原地转向。

**根因**：`driftOmega = min(max(speed/8, 1.5), 2.0)`——甩尾角速度下限 1.5 在 speed→0 时仍生效；且甩尾退出需松手（按住方向键永不退出）→ 停车后车头以最高 1.5 rad/s 原地旋转。

**改动**（`M12Vehicle`）：
- 甩尾下限**随速度平滑进入**：新增 `DRIFT_FLOOR_START=4.0`、`DRIFT_FLOOR_FULL=9.0`（m/s），`driftOmega = min(max(speed/8, 1.5·ramp), 2)`，ramp 在 4–9 m/s 从 0 线性到 1 → 4 m/s 以下无下限（停车不转）、≥9 m/s 满值 1.5。
- **停车自动退出甩尾**：新增 `STOP_DRIFT_SPEED=0.5`（m/s），甩尾退出条件加 `|| speed < 0.5`。

**惯性缩放**：保持按速度（用户确认），未改。

## 2026-08-21 — M12 修复移动抽搐：恢复本地预测 + 原版载具控制流

**需求（用户反馈）**：载具移动不平滑抽搐；移除客户端预测后**更严重**。

**排查结论**（对照原版源码）：
- 原版客户端 `Minecraft.runTick` 先处理位置包（`handleMoveEntity` 即时 `setPos`）后跑实体 tick（`setOldPosAndRot`），`xOld==x` 渲染插值窗口为零 → 20Hz 位置包渲染成离散跳变。
- 原版载具（Boat）给驾驶者做本地预测（`isControlledByLocalInstance` 对本地驾驶者为 true，跳过服务端位置包），远程观众才用 `Boat.lerpTo` 缓冲目标 + `lerpSteps` 逐步逼近。
- 之前强制 `isControlledByLocalInstance()=false` 使驾驶者客户端既跑预测又应用服务端位置包 → 锯齿抖动；移除预测后纯跟随 20Hz 包 → 跳变更明显。

**改动**（`M12Vehicle`）：
- **删除 `isControlledByLocalInstance() → false` 覆写**，用原版默认（本地驾驶者客户端 true，服务端/远程 false）。
- **恢复 `tick()` 客户端预测**（`isControlledByLocalInstance()` 为 true 时 `runPhysicsAndMove()`）。

**效果**：驾驶者端本地预测（平滑、零输入延迟），服务端仍权威（物理照跑 + `handleMoveVehicle` 每 tick 锚定客户端位置）。原「下车才动」bug 不会回归——那是客户端不预测发陈旧位置导致，现在发新鲜位置。
