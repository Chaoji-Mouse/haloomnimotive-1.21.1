# Halo OmniMotive 开发日志

> 按时间顺序记录每一步开发过程，便于回溯与后续开发/AI 参考。相关规划见 [overview.md](overview.md) 与 [roadmap.md](roadmap.md)。

## 当前进度速览（2026-08-20）

- **S1-1 主体已完成**：carkey 物品、GeckoLib 前置、design_desk / lathe 方块实体、物品栏图标、FACING 朝向、多格碰撞结构、连锁破坏修复。
- **S1-2 主体已完成**：疣猪号（M12）实体 + 早期驾驶物理已实现，持续调参中（详见 [physics.md](physics.md)）：
  - 加减速 / 转向（线性爬升 + 8m 半径 + 角速度封顶）
  - 甩尾（抓地 G 1.0 触发、前/侧向分解、侧向按刹车衰减、惯性随速度、反打对抗、松手保持）
  - 原版踏步攀爬 2 格 / 重力下落 / 驾驶者端本地预测 + 服务端权威 / 模型随转向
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

## 2026-08-21 — M12 甩尾反打阻力随侧滑角缩放（解决低速推头）

**需求（用户反馈）**：甩尾反打（对抗惯性）的阻力应随车头方向与速度方向的夹角（侧滑角）变化——夹角越小阻力越小，借此解决低速推头（低速甩尾车头转不进弯、往外推）。

**根因**：反打阻力是常量 `DRIFT_COUNTER_RESISTANCE=2.0`，与侧滑角无关。低速推头时侧滑角小（车还没真正横滑），反打却仍按高阻力 → 车头跟不上。

**改动**（`M12Vehicle`）：
- 新增 `DRIFT_COUNTER_EASY_RESPONSE=8.0`（侧滑角≈0 时反打响应，= 同向）、`DRIFT_COUNTER_FULL_ANGLE=30°`（侧滑角满值点）。
- 反打 base 改为按侧滑角插值：`base = lerp(clamp(slide/30, 0, 1), 8.0, 2.0)`——侧滑角 0→响应 8.0/s、≥30°→回到原 2.0/s 强阻力；随后仍除以 `(1 + speed·0.12)`。
- 退出状态机与其余物理不变。

**验证**：低速甩尾不再明显推头；满侧滑反打阻力手感不变。

## 2026-08-21 — M12 修复攀爬（改用原版踏步）+ 移除贴地吸附

**需求（用户反馈）**：载具无法爬上任何高度的方块（与预期的 2 格攀爬相悖）；不需要「贴地」下落吸附功能。

**根因**（对照原版源码 `Entity.collide` / `maxUpStep`）：
- 原版 `Entity` 默认 `maxUpStep()=0` → `move()` 不做自动踏步。
- 自定义 `tryClimb()` 每 tick 把载具 `setPos` 抬到墙顶，但同一 tick 的 `updateFallSpeed()` 算出 `fallSpeed = gap/DT`（1 格落差 → 20 m/s，封顶 15），`move()` 又立刻把载具砸回去 → 碰撞箱底低于墙顶、与墙体重叠 → 前方水平移动被永久卡死 → **任何高度都爬不上去**（在墙前上下抖动）。

**改动**（`M12Vehicle`）：
- 删除 `tryClimb()`（自定义抬升）与 `SNAP_DISTANCE`（射线贴地）。
- **覆写 `maxUpStep() = STEP_HEIGHT(2.0)`**——改用原版 `Entity.collide` 踏步机制：水平受阻且接地/下落时自动上 1–2 格障碍（顶部需可通行），>2 格为墙。
- `updateFallSpeed()`（射线吸附）→ `updateGravity()`：纯重力累积（终端限速 15 m/s），落地靠 `move()` 碰撞、下崖自然下落；接地复位用 `move()` 后已有逻辑。
- 清理不再使用的 import（`BlockPos`/`BlockState`/`ClipContext`/`BlockHitResult`/`HitResult`）。

**效果**：2 格攀爬可用（原版踏步，比自定义 probe 更稳）；无贴地吸附抖动；下台阶/断崖自然下落。

**验证**：1 格、2 格方块障碍可自动爬上；顶部有遮挡时不爬；3 格以上墙正确挡住。

## 2026-08-21 — M12 载具动画：轮子自转 + 前轮转向 + 地形倾斜

**需求（用户反馈）**：给载具制作动画——4 个轮胎随速度旋转、前轮随转向输入有角度、4 个轮胎处定位点 + 车辆随地形倾斜。

**设计决策（用户确认）**：直接旋转 `wheelR0Turn`/`wheelL0Turn`/`wheelR1`/`wheelL1` 4 个轮胎骨（不加独立旋转骨）；倾斜为**纯视觉**（碰撞箱保持水平）；定位点用**代码常量**（模型轮轴 × MODEL_SCALE）。

**关键 API（对照 GeckoLib 4.8.1 jar 确认）**：`GeoModel.setCustomAnimations` 每渲染帧被调用（`handleAnimations` → `setCustomAnimations`，bytecode 验证）；`getBone(name)` → `GeoBone.setRotX/setRotY`（度）。

**改动**：
- `M12Vehicle`：新增同步数据 `SPEED`/`STEER`（服务端每 tick 写，远程观众不跑物理也能动画）；`steerAngle` 视觉转向角（目标 = `-driver.xxa × 30°`，指数平滑）；客户端 `updateVisualState()` 累计 `wheelAngle`（= 距离/轮胎半径，模 2π）+ 4 点射线算 pitch/roll（指数平滑 + 钳 ±45°）；访问器带 partialTick 插值。
- `M12Model`：`setCustomAnimations` 转 4 个轮胎骨——`setRotX(自转)`，前两骨叠 `setRotY(转向)`（同向 = 平行转向）。
- `M12Renderer`：`applyRotations` 在 yaw 后叠加 `-pitch` / `roll`。
- 文档：新建 `docs/m12-animation.md`（设计 + 参数表 + 校准步骤）；physics.md §8/§10 补引用。

**待进游戏校准**：`MODEL_SCALE`（实测模型长）、自转方向、转向符号、倾斜符号（详见 m12-animation.md §7）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**；游戏内行驶看轮子转动、A/D 看前轮转角、上坡下坡看车身倾斜。

## 2026-08-21 — M12 动画修复：自转过快 / 转向转圈 / 倾斜反了

**问题（用户反馈，逐一解决）**：
1. 轮胎转速过快，与车速不匹配。
2. 前轮转向「转了几圈后停」，应连一圈都转不上。
3. 载具倾斜前后反了。

**排查**：
- 问题 1：`MODEL_SCALE` 原用 6/68（文档估「6格」），用户实测车长 **5 格**；`WHEEL_RADIUS=0.38`（估）小于真实轮胎半径（轮轴高 8.64×scale ≈ 0.635 格）→ 自转偏快。
- 问题 2：`rotY=steer` 有界 ±30°，组合旋转 Ry·Rx 数学正确。「转几圈后停」= 自转过快 + **轮角插值回绕 bug**（`Mth.lerp` 在 2π 处反向扫一整圈，高速每圈一次反向闪烁）；车速归零自转停 → 「后停」。
- 问题 3：pitch 应用符号反。

**改动**：
- `M12Vehicle`：`MODEL_SCALE = 5/68`；`WHEEL_RADIUS = 8.64 × MODEL_SCALE`（≈0.635，按外观可调）；`getWheelAngle` 插值**去回绕**（delta>π 时 ±2π 归一后再 lerp）。
- `M12Renderer`：倾斜 `-pitch` → `+pitch`。

**兜底**（若问题 2 仍在）：自转与转向拆到不同骨骼——自转转 16 个轮辋网格骨 rotX，转向保留 `wheelR0Turn`/`wheelL0Turn` rotY。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**；进游戏看：轮胎跟车速匹配、上坡车头上扬、按住转向是否还多圈乱转。

## 2026-08-21 — M12 动画修复②：自转校准 + 自转/转向拆骨

**问题（用户反馈）**：自转仍过快；转向仍「一次性转几圈」。

**排查/处理**：
- **自转**：用户实测轮胎直径约 **1 格** → `WHEEL_RADIUS = 0.5`（此前 0.38→0.635 均为估测）。
- **转向多圈**：自转(rotX)与转向(rotY)在同一前轮骨上组合旋转导致乱转 → **拆到不同骨骼**：转向只转 `wheelR0Turn`/`wheelL0Turn`（rotY，rotX 清零）；自转改转 **16 个轮辋网格骨**（bone6-9 / bone2-5 / bone10,15,16,17 / bone18-21）的 `rotX`（它们的 pivot 都在同一条车轴上，整体滚动一致）；后轮毂 `wheelR1`/`wheelL1` 清零。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖到实例 mods/。进游戏看：轮胎跟车速匹配（若还快/慢调 `WHEEL_RADIUS`）；转向时前轮只转到 ±30° 不再多圈。

## 2026-08-21 — M12 动画修复③：自转校准完成 + 前轮转向暂缓（模型竖鼓限制）

**问题（用户反馈）**：自转仍快；前轮「原地自转」（陀螺），无法表现转向。

**排查（加了调试日志 + bytecode 验证，数据确凿）**：
- 日志实测 `steer` **全程有界 ±29.4°**（平滑收敛正常）、`setRotX/Y` 是**设值**非累加（bytecode 确认 `putfield`）→ 数值层完全正常。
- 用户确认前轮形态为「**轮胎原地自转**」→ 根因是**模型几何**：前轮是「竖鼓」（轮胎纹路绕 **Y** 成环），绕中心 **Y** 旋转 = 轮胎绕自己转（陀螺）；竖鼓没有朝向，任何绕中心的旋转都表现不出「轮子指向一侧」。

**改动**：
- **前轮转向动画关闭**（`M12Model` 前两骨 `rotY=0`），只保留 4 轮自转（rotX）。
- 清理 M12Vehicle 中已无用的转向数据管线（`STEER` 同步 / `steerAngle` 字段 / 计算 / 访问器、`STEER_MAX`/`STEER_SMOOTH_RATE` 常量）。
- 移除调试日志。

**前轮转向的出路（需改模型，见 m12-animation.md §7）**：A. 前轮改垂直圆盘（纹路绕 X 成环）→ 绕 Y pivot 旋转才是转向；B. 加转向 pivot 骨（偏离轮心模拟主销偏距）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏看：4 轮滚动跟车速匹配、车身倾斜正常、前轮不再原地自转（车辆物理转向不受影响）。

## 2026-08-22 — M12 动画修复④：重新启用前轮转向（满舵 30°→10°）

**用户纠正**：前轮转向逻辑（前轮骨 `rotY=steer`）目测没有问题，只是**角度太大**（`STEER_MAX=30°`）。此前以「竖鼓无法表现转向」为由关闭转向属过度理论化——用户实测转向能正常表现。

**改动**：
- 恢复 `M12Model` 前两骨 `rotY=steer`（叠加 `rotX=spin` 自转），后两骨仅自转。
- 恢复 `M12Vehicle` 转向数据管线（`STEER` 同步给远程、`steerAngle` 字段/计算/访问器、`STEER_SMOOTH_RATE=8/s`），`STEER_MAX` 30° → **10°**（用户选定）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏按住 A/D：前轮转到约 ±10°（不再整圈转/自转）、松手平滑回正、车辆正常转弯。角度不合适调 `STEER_MAX`。

## 2026-08-22 — M12 动画根因修复：`GeoBone.setRotX/Y` 期望弧度，误传角度（57.3× 放大）

**问题（用户反馈）**：停车打方向前轮也转数圈，且**圈数 ∝ STEER_MAX**（30°→更多圈，10°→更少圈）——角度确实生效但被放大。

**根因（反编译 GeckoLib 4.8.1 + MC 1.21.1 确认）**：
- MC `Axis.rotation(float)` 是抽象方法，**收弧度**（`rotationDegrees()` 内部 ×π/180 后才调它，字节码确认）。
- GeckoLib 渲染 `rotateMatrixAroundBone` 用 `Axis.XP/Y/ZP.rotation(getRotX/Y/Z)`（非 rotationDegrees）→ 骨骼旋转字段是**弧度**。
- 动画加载 `BakedAnimationsAdapter` 用 `Math.toRadians` 转弧度、`AnimationProcessor` 直接 `setRotX(弧度)`（字节码确认）。
- 我的 `M12Model` 传**角度**：自转 `Math.toDegrees(wheelAngle)` 再传 → 57.3× 过快；转向 `steerAngle(度)` 直接传 → 10°→10rad≈573°、30°→30rad≈1719°。日志打印的是传进去的「角度值」所以有界正常——单位错在渲染端。

**改动**（`M12Model.setCustomAnimations`）：**改传弧度**——自转直接用 `getWheelAngle`（已是弧度，去掉 `Math.toDegrees`）；转向 `Math.toRadians(getSteerAngle)`。`M12Renderer` 的 `rotationDegrees`（yaw/pitch/roll）本来就对，未动。

**效果**：`WHEEL_RADIUS=0.5` 现在是真正确（之前 0.5 是在抵消 57× 放大）；转向 10° 就是 10°。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。停车打方向：前轮只转 ~10° 停住；行驶：滚动跟车速匹配。

## 2026-08-22 — M12 前轮转向角度与转弯半径挂钩（δ = atan(轮距/转弯半径)）

**需求（用户反馈）**：前轮满舵转向角度应与实际载具设置的转弯半径挂钩，而非固定角度。

**公式（自行车模型 / Ackermann 转向几何）**：`δ = atan(轮距 L / 转弯半径 R)`。
- `L = WHEELBASE`（模型前/后轴距 ≈ 4.632 格，MODEL_SCALE 派生）。
- `R = TURN_RADIUS = 8.0`（物理转弯半径）。
- `δ = atan(4.632/8) ≈ 30.1°`——正是让车以 8 格半径转弯所需的前轮角。此前「30° 太大」是 57.3× 单位 bug 的假象，弧度已修复后 30° 即正常。

**改动**（`M12Vehicle`）：`STEER_MAX` 固定 10.0f → `(float) Math.toDegrees(Math.atan(WHEELBASE / TURN_RADIUS))`（编译期算出 ≈30°）。其余（平滑、度→弧度）不变。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。低速满舵前轮转 ~30° 停住、车按 8 格半径转弯；停车打方向只转 ~30° 不再转圈。

## 2026-08-22 — M12 动画：修正转向/自转方向 + 减速（符号翻转）

**问题（用户反馈）**：
1. 前轮左右打方向反了。
2. 4 个轮胎旋转速度一样且数值过大。
3. 4 个轮胎旋转方向反了。

**改动**：
- `M12Model`：自转 `setRotX(-spinRad)`、转向 `setRotY(-steerRad)`——两个方向都翻转（模型符号与物理约定相反，已按游戏内观察修正）。
- `M12Vehicle`：`WHEEL_RADIUS = 0.5 → 0.7`（减速 ~29%）。

**说明**：弧度单位 bug 已修（部署 jar 确认 M12Model 无 toDegrees、转向走 toRadians），自转数值此时是物理正确（R=0.7 按用户反馈调大减速）。若仍偏快/慢，调 `WHEEL_RADIUS`。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏看：A=左转、D=右转时前轮方向正确；前进时 4 轮向前滚；转速匹配车速。

## 2026-08-22 — M12 动画：G 力车身倾斜（10°/g）

**需求（用户反馈）**：载具受到各项 G 时按 **10°/g** 相应倾斜（转向侧倾 + 加减速俯仰）。

**实现**（`M12Vehicle`）：
- 新增 G 力状态：`signedLatG = speed × yawRate / g`（带方向）、`longG = Δspeed / DT / g`（+ 加速 / − 刹车）。
- 同步 `LAT_G`/`LONG_G` 给远程观众（驾驶者端用本地预测值）。
- `updateVisualTilt`：总倾斜 = 地形倾斜 + **`TILT_DEG_PER_G`(10°) × G**，钳制 ±45°、指数平滑。
- 常量：`TILT_DEG_PER_G = 6.0`（°/g，用户 10→6 调小）。

**物理含义**：1g 侧向 → 侧倾 6°；刹车 −0.8g → 点头 −4.8°；全油门 +0.26g → 蹲尾 +1.6°。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏：转弯时车身向外侧倾、急刹车车头下压、全油门车尾下蹲；侧倾/俯仰方向若反，翻转对应符号。

## 2026-08-22 — M12 撞墙系统：速度投影（零化垂直分量）+ 贴墙滑行

**需求（用户反馈）**：重做撞墙系统。旧方案按碰撞角分段（θ>45° 清零 / 20–45° ×3/4 / <20° 不处理）阈值生硬；新方案把**垂直墙面法线的速度分量清零**、保留平行分量 → 沿墙滑行（非弹性碰撞响应）。**墙面 = 无法攀爬的高度**（`maxUpStep=2`，>2 格）。

**实现**（`M12Vehicle`）：
- `runPhysicsAndMove`：move 前记 oldX/oldZ，move 后若 `horizontalCollision` → `applyWallCollision`（比较期望/实际位移判 X/Z 被挡轴，记 `wallSide`，置 `wallSliding`，`clampVelocityToWall` 清零朝墙分量）；否则 `stillAgainstWall` 探针检测离开后清状态。
- `updatePhysics`：贴墙时跳过抓地 `lateral=0`（防每 tick 重新对准车头造成振荡）+ 重建 velocityYaw 后 `clampVelocityToWall` 保持贴墙滑行。
- `stillAgainstWall`：墙面侧探针（`getX()+wallSide×(WIDTH/2+0.1)`、y=getY()+1.0）查实体方块。

**分析要点**：仅 move 后投影一次会被抓地逻辑撤销（振荡），需持久贴墙状态；MC 墙轴对齐 → 法线判定简化为判被挡轴；≤2 格障碍由原版踏步处理不触发墙面。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏：撞 3 格+ 墙斜向沿墙滑过/正撞停下/持续顶墙不穿墙/滑行不抖；撞 1–2 格仍正常攀爬；墙角停住。

## 2026-08-22 — M12 添加倒挡（reverse gear）

**需求（用户反馈）**：给载具添加倒车功能。

**实现**（`M12Vehicle`）：
- 新增 `reversing` 状态 + `REVERSING` 同步（远程观众轮子反转）。
- 加减速逻辑：速度 < `REVERSE_ENTER_SPEED`(0.5 m/s) 时按住 S 进入倒挡；倒挡中 S 加速后退（`REVERSE_ACCEL`=2 m/s²、封顶 `REVERSE_MAX_SPEED`=10 m/s）、W 刹车（`REVERSE_BRAKE`=6 m/s²）、松手自然减速；前进分量（沿车头）为负 → 速度方向 = 车头 + 180°。速度回到 0 自动退出。
- 倒挡中不触发甩尾（drift 进入加 `!reversing` 守卫；进入倒挡时清 drift/recover）。
- 轮子自转方向：`isReversing()` → 倒转（本地用物理标志、远程用同步 REVERSING）；自转角改为**不取模**（配合 getWheelAngle 的去回绕插值，反转平滑）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏：S 刹车到停后继续按住 → 倒车；倒挡中 W 刹停、松手减速停；倒车时轮子反转、转向正常。

## 2026-08-22 — 倒挡转向反转

**需求（用户反馈）**：倒车时转向应该反转。

**实现**（`M12Vehicle`）：`int turn = this.reversing ? (a ? 1 : -1) : (a ? -1 : 1)`——倒挡中转向符号翻转，使倒车轨迹方向与前进时一致（A → 倒车轨迹转向驾驶者左侧，真车倒车行为）。前轮视觉转向角不翻转（真车方向盘与轮子机械联动）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。倒车时按 A/D，倒车轨迹方向应与前进时对应键一致。

## 2026-08-22 — 修复：下车后载具瞬移（Boat 式 lerp 跟随）

**问题（用户反馈）**：载具移动中下车 → 载具出现在其他地方，等待一会儿后瞬移到原位置。

**根因**（对照原版源码）：
- 驾驶时客户端本地预测（`handleMoveEntity` 对 `isControlledByLocalInstance` 实体跳过位置包）。
- 下车后变非本地控制 → 客户端开始应用服务端位置包，但 M12 用**默认 `Entity.lerpTo`（瞬间 `setPos`）** → 从「最后预测位置」瞬移到服务端位置。
- 原版 Boat 覆写 `lerpTo` 缓冲 + `tickLerp()` 逐步插值（3 tick）；1.21.1 里 `Entity` 没有 lerp 字段，Boat 用**自己的私有 `lerpSteps/lerpX/...` 字段**。

**实现**（`M12Vehicle`）：
- 声明自己的 `lerpSteps`/`lerpX/Y/Z`/`lerpYRot/lerpXRot` 字段。
- 覆写 `lerpTo`（缓冲服务端目标，`lerpSteps=steps`）、`lerpTargetX/Y/Z`。
- 新增 `tickLerp()`（本地控制时清 lerp + `syncPacketPositionCodec`；`lerpSteps>0` 时 `lerpPositionAndRotationStep` 逐步插值），`tick()` 里调用。

**效果**：下车后载具从预测位置**平滑过渡**到服务端位置（3 tick ≈ 0.15s），不再瞬移；远程/停放车辆也平滑跟随。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。行驶中按 Shift 下车 → 载具平滑滑到服务端位置；停下后再上车驾驶正常。

## 2026-08-23 — 修复：重新上车继承上次下车速度

**问题（用户反馈）**：行驶中下车，等载具滑行停止后再上车，会继承上次下车的速度。

**根因**：客户端在**非本地控制**（滑行/停车）期间不跑物理（`runPhysicsAndMove` 跳过），`speed` 字段**冻结**在下车瞬间的值；重新上车（恢复本地控制）后预测从冻结速度起步。服务端物理照跑（正确减速到 0），但客户端用陈旧速度。

**实现**（`M12Vehicle`）：
- 新增 `wasLocallyControlled`（客户端记录上一次 `isControlledByLocalInstance`）。
- `tick()` 检测 false→true 转换（上车）→ `syncPhysicsFromServer()`：`speed` 从同步 `SPEED` 重新初始化（服务端权威值，停车后为 0），并清 `velocityYaw`（对齐车头）/`yawRate`/`drifting`/`recovering`/`wallSliding`/`fallSpeed`。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。行驶中下车 → 等滑行停 → 再上车：从 0 正常起步（不再继承旧速度）。

## 2026-08-23 — 功能：M12 重量变量（为 S1-3 改装做准备）

**需求（用户）**：添加重量变量，重量影响——甩尾转向惯性、回打阻力、刹车距离（与甩尾侧向减速度**同值**）、加速度。M12 当前 **3t**。用户确认：① 全部力驱动项随质量缩放；② 实例字段存储。

**物理**：
- **a = F/m**：油门、刹车、自然减速、倒挡加减速常量是 **3t 参考值**（`REF_MASS = 3000`），按 `massScaled(base) = base × REF_MASS / MASS` 缩放 → 重车加速更肉、刹车更远、滑行更早停、倒车更慢。
- **刹车距离 == 甩尾侧向减速度**：`latDecay = massScaled(BRAKE) * DT` 与刹车共用同一值（用户要求）。
- **甩尾转向惯性 / 回打阻力**：`DRIFT_STEER_INERTIA` / `DRIFT_COUNTER_RESISTANCE` / `DRIFT_COUNTER_EASY_RESPONSE` 同因子缩放 → 重车甩尾更难回打。
- **不随质量变**：甩尾进入阈值（侧向抓地 G 是摩擦比 μ，`μ·N` 与 `m·v²/R` 抵消）、极速、转弯半径、重力。

**实现**（`M12Vehicle`）：实例字段 `private double mass = 3000.0` + `getMass()/setMass()`（钳制 ≥0.1）+ `massScaled()` 助手；`updatePhysics` 内 9 处力驱动常量用法改为 `massScaled(...)`。`MASS = REF_MASS`（3t）时 `massScale = 1.0`，手感与改动前完全一致。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。3t 基线手感不变；临时改 6000 确认缩放生效（加速更肉、刹车更远、甩尾更难回打）后改回。

## 2026-08-23 — 修复：连续点按方向键无法甩尾（保持抓地）

**问题（用户反馈）**：载具连续快速点击方向键时一直处于抓地状态，尽管侧向 G 应该使载具打滑。

**根因（两轮）**：
1. 甩尾进入判定用**瞬时实际 yawRate**（`lateralG = speed·|yawRate|/g > 1.0`）。点按期间 yawRate 被线性爬升限速（3 rad/s²），单次点按积累不起来、松手又衰减 → 快速点按时 yawRate 永远够不到 1.0 G 阈值，载具始终抓地。
2. 首轮改为累积 slip 后仍「未修复」：甩尾虽能**进入**，但点按松手的间隙（`!steering && 侧滑 < 0.4`）在侧滑还没发展起来时就把甩尾**立刻结束** → 进入 `recovering`、阻塞再进入 → 表现仍是一直抓地。

**修复**（`M12Vehicle`）：
- **累积转向载荷 slip**：`slip += 满舵意图侧向 G × DT`（转向时，意图 G = `speed·ω/g`，ω = min(speed/8, 2)）——用**意图**而非实际 yawRate，因为快速转向在车头真正转起来前已给轮胎施加载荷；`slip −= 0.8/s`（松手衰减），钳制 ≤4.0；进入条件 `意图 G > 1.0 且 slip > 1.0`。
- **最小甩尾时长 `driftTimer > 0.4s`**：新进入的甩尾前 0.4s 内不能被「松手 + 侧滑低」退出（`DRIFT_MIN_TIME`），让侧滑有时间甩出去；之后照常按侧滑消退自然结束。

**效果**：连续快速点按约 0.5–1s 内打滑且能**持续甩起来**（不再进入即被松手间隙掐死）；单次轻点载荷迅速衰减不触发；按住满舵手感基本一致。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏高速连续点按 A/D → 载具打滑且持续；单次轻点不甩；低速（<32 km/h）点按不甩。

## 2026-08-23 — 功能：甩尾轮胎烟雾（4 个轮胎定位点）

**需求（用户）**：载具甩尾时在 4 个轮胎定位点生成篝火烟雾。

**实现**（`M12Vehicle`）：
- 抽出共享定位点 `WHEEL_LOCAL`（前左/前右/后左/后右，同地形倾斜用同一组），新增 `wheelLocatorPos(i)` 按当前 yaw 旋转到世界坐标。
- 新增 `spawnTireSmoke()`：甩尾时每 2 tick 在 4 个定位点生成 `CAMPFIRE_SIGNAL_SMOKE`（1.21.1 里 `CAMPFIRE_SMOKE` 已改名）。
- **服务端生成**：`runPhysicsAndMove` 服务端分支 `!isClientSide && drifting` 时调用，用 `ServerLevel.sendParticles`（1.21.1 中 `Level.sendParticles` 已移除）广播给附近玩家；驱动端预测不重复生成。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏高速打滑 → 4 个轮子位置冒灰烟；停车/抓地不冒。

## 2026-08-25 — 调整：甩尾烟雾更密集（每 tick 2 个）+ 回归原版篝火烟

**需求（用户）**：① 烟雾生成再密集点（最终每 tick 2 次）；② 粒子寿命改回原版——**要的就是原版篝火烟粒子**。

**实现**：
- `spawnTireSmoke`：去掉 `% 2` 节流 → **每 tick 每轮 2 个**（8/tick 总量），保持用**原版 `CAMPFIRE_SIGNAL_SMOKE`**。
- 曾尝试自定义粒子 `haloomnimotive:drift_smoke`（`SmokeParticle` 复刻 + `particles/drift_smoke.json`，寿命 5s → 后改 `rand(50)+280`），用户确认**就要原版粒子** → 已回退并删除自定义粒子（`DriftSmokeParticle`、`drift_smoke.json`、注册代码）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏打滑 → 原版篝火烟、每 tick 每轮 2 个、更浓。

## 2026-08-25 — 功能：碰撞岩浆迸发粒子

**需求（用户）**：载具发生碰撞时在碰撞处产生一些岩浆迸发粒子。

**实现**（`M12Vehicle`）：
- 新增 `wasInCollision` 记录上一 tick 的 `horizontalCollision`——**碰撞上升沿**（首次撞墙那 tick）触发一次迸发，贴墙滑行不连续喷射。
- 新增 `spawnCollisionSparks(impactSpeed)`：服务端用 `ServerLevel.sendParticles(ParticleTypes.LAVA, ...)`，位置取**车辆贴墙侧边缘**（`getX/Z + wallSide×(WIDTH/2)`），粒子数随撞击速度 `min(2 + speed×0.5, 10)`——撞得越狠迸发越多。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏高速撞墙 → 碰撞处迸发岩浆粒子（一次）；慢速轻撞 → 少量/无。

## 2026-08-25 — 调整：粒子按状态缩放 + 四轮扬尘

**需求（用户）**：① 甩尾烟雾数量随甩尾角度；② 撞击火花数量随撞击速度（已实现）；③ 四轮位置加**脚下方块粒子**模拟扬尘，数量与扬尘高度力度随速度。

**实现**（`M12Vehicle`）：
- `spawnTireSmoke`：烟雾数量改为随**甩尾侧滑角**——`count = round(clamp(slide/45×4, 0, 4))`，小侧滑少烟、深甩尾每轮最多 4 个。
- `spawnCollisionSparks`：已按撞击速度 `min(2+speed×0.5, 10)`（保持）。
- `spawnWheelDust`（新）：四轮定位点下方取**地面方块** `BlockParticleOption(ParticleTypes.BLOCK, 地面方块)`；`count = clamp(1+(speed−3)/24×2, 1, 3)`，力度 `force = 0.08+speed×0.012`（velocity 幅度 = 扬尘高度/力度），纵向散布 `ySpread = 0.05+speed×0.015`；速度越大扬尘越多、抛得越高。落地行驶每 tick 服务端生成，轮下悬空（方块为空气）跳过。
- `sendParticles` 参数语义已核实：spread→位置高斯散布，最后 `speed` 参数→速度高斯幅度。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏高速行驶 → 四轮下扬尘（快=多且高）；甩尾越深烟越多；撞墙火花随速度。

## 2026-08-25 — 功能：载具生命值（100 HP）+ 碰撞扣血 + HP HUD

**需求（用户）**：载具 100 生命值；仪表盘同位置用 `hp0~hp28`（对应 0~100）显示；撞击按速度扣血；无法被击退；暂时无伤害抗性。

**实现**（`M12Vehicle` + `HaloOmniMotiveClient`）：
- `MAX_HEALTH = 100`，`health` 字段 + 同步 `HEALTH`（`getHealth/setHealth/getMaxHealth`）。
- **碰撞伤害**：碰撞上升沿按**入墙分速度**扣血——`impactSpeed = hypot(|期望位移|−|实际位移|, X/Z) / DT`；`伤害 = max(0, impactSpeed − 4) × 2`（阈值 4 m/s、系数 2，低于不扣）。驱动端同样应用（预测 HP 同步），重上车 `syncPhysicsFromServer` 从服务端重同步。
- **无法被击退 / 无攻击伤害**：覆写 `hurt()` 返回 false（普通 Entity 本就不可伤害，显式声明 + 挡未来击退）；`isPushable()` 已 false。
- **HP HUD**：仪表盘同位置叠加 `hp{frame}`（`frame = round(health/100×28)` 钳 0–28）。hp 图是 **64×32**（条在右侧）→ 比 32×32 表盘宽，条落在表盘右侧。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏撞墙 → HP 下降（速度越快扣越多）、HUD 血条变化；攻击载具不伤害、不击退。

## 2026-08-25 — 修正：攻击扣血（无抗性）+ 受损粒子效果

**需求（用户）**：① 载具**没有伤害抗性** → 攻击（如剑）应扣血；② HP<50% 起冒篝火烟、<30% 冒黑烟、<25% 冒岩浆迸发，均随生命值越低越浓。

**修正**（`M12Vehicle`）：
- `hurt()` 改为**应用全额攻击伤害**并返回 true（原版只对 `LivingEntity` 施加击退，M12 是普通 Entity → 伤害但不被击退）；碰撞伤害仍按入墙速度。碰撞伤害与客户端 HP 改为**服务端权威**：`applyCollisionDamage` 仅服务端执行，客户端 `updateVisualState` 每 tick 采纳同步 `HEALTH`（覆盖远程玩家造成的伤害）。
- 新增 `spawnDamageEffects()`：引擎处每 2 tick 生成——HP<50% 灰篝火烟、<30% 黑烟（`ParticleTypes.SMOKE`）、<25% 岩浆迸发；数量 `round(阈值差/阈值×上限)` 且至少 1（越低越浓）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏拿剑砍载具 → 掉血；打掉 HP 观察冒烟变化（<50 灰烟 → <30 黑烟 → <25 岩浆）。

## 2026-08-25 — 修正：黑烟粒子 + HP 归零死亡 + HP HUD 居中

**需求（用户）**：① 黑色烟雾没看到——要用**原版火焰燃烧烟雾粒子**；② HP 归零载具应死亡消失；③ HP 图（64×32）中心应与表盘（32×32）中心重合。

**修正**：
- 黑烟改用 **`ParticleTypes.LARGE_SMOKE`**（火焰燃烧时升起的大黑烟，比 `SMOKE` 明显得多）。
- `setHealth`：HP ≤ 0 时服务端 `ejectPassengers()` + `discard()` —— 载具销毁消失、驾驶者被弹出。
- HP HUD：平移 `hpOffsetX = (64−32)/2 × HUD_SCALE` → HP 图中心与表盘中心重合（原画在同一左上角，因宽度不同而偏右）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏：HP<30 能明显看到大黑烟；打空 HP → 载具消失、玩家落地；HUD 血条中心与表盘重合。

## 2026-08-25 — 修复：HP HUD 不同步

**问题（用户反馈）**：载具生命值 HUD 有时候不会同步变化。

**根因**：驾驶者客户端在 `updatePhysics` 里也执行 `entityData.set(HEALTH, this.health)`——用**本地陈旧的 `this.health`** 覆盖了刚同步到的服务端 HP（随后又被 `updateVisualState` 重新采纳），而服务端只在 HP **变化时**才重发 → 客户端卡在错误值，直到下一次伤害才纠正。

**修复**（`M12Vehicle`）：
- HP 只在服务端同步：`setHealth` 内（服务端）`entityData.set(HEALTH, this.health)`，删除 `updatePhysics` 里那份（客户端不再覆盖同步值）。
- `getHealth()`：客户端一律返回同步的 `entityData.get(HEALTH)`（服务端权威），服务端返回 `this.health`。
- 删除 `updateVisualState` 里多余的采纳逻辑。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏多次撞墙/被砍 → HP HUD 每次都正确变化（不再卡在旧值）。

## 2026-08-25 — 功能：禁止自伤 + 视角随速度方向 + 受伤震屏

**需求（用户）**：① 修复——玩家在载具上不应能攻击自己的载具；② 玩家视角跟随速度方向；③ 载具扣血时按伤害给屏幕加震动。

**实现**：
- **禁止自伤**（`M12Vehicle.hurt`）：`source.getEntity() == getControllingPassenger()` 时返回 false（覆盖近战与间接投射物，`getEntity()` 是所有者/施害者）。
- **视角随速度方向**（`HaloOmniMotiveClient.onClientTick`）：驾驶中（速度 > 0.5）把玩家 `yRot` 平滑（`Mth.rotLerp` 0.2/tick）转向 `getVelocityYaw()`（速度方向，甩尾时与车头不同）；停车可自由转头。新增 `getVelocityYaw()`。
- **受伤震屏**（`M12Vehicle` + `HaloOmniMotiveClient.onComputeCameraAngles`）：
  - `updateVisualState` 检测同步 HP 下降 → `shakeStrength = min(1, 伤害/15)`、`shakeTicks = 6 + 伤害×0.5`，逐 tick ×0.85 衰减。
  - `ViewportEvent.ComputeCameraAngles` 给驾驶者相机 yaw/pitch/roll 加随机偏移（幅度 `shakeStrength×0.6°`），随强度衰减。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏：载具上攻击自己不扣血；行驶中镜头随速度方向转（甩尾时朝滑动方向）；被撞/被砍时屏幕震动且伤越大越抖。

## 2026-08-25 — 调整：视角跟随后自由视角偏移

**需求（用户）**：移动鼠标时不应锁死视角；停鼠标 1 秒后再锁定；移动视角时仍跟随速度方向——即鼠标输入是**视角偏移**。

**实现**（`M12Vehicle.updateDriverCamera` + `HaloOmniMotiveClient.onClientTick`）：
- 相机基线 = 速度方向；每 tick 按 `velocityYaw` 变化量旋转视角（`newYaw = playerYaw + velDelta`）——保持玩家偏移的同时跟着速度转。
- **鼠标检测**：`playerYaw/Pitch` 与上次应用值的差 > 0.05° 视为移动 → `cameraIdleTicks` 归零（不锁定）；`> 20 tick`（1 秒）无输入后平滑回中（`rotLerp 0.15/tick`）。
- 首次上车建立基线（不转/不回中）；停车（速度 ≤ 0.5）完全自由视角。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏：行驶中移动鼠标可自由转头（视角仍随速度转）；停手 1 秒后视角平滑回正到速度方向；停车可随意看。

## 2026-08-25 — 调整：受伤相机「踢」+ 速度 FOV

**需求（用户）**：① 受伤视角震动不明显——改为**平滑偏转到随机方向再平滑转回**；② FOV 随速度动态变化（+0 ~ +30）；③ 任何状态下车后恢复原 FOV。

**实现**：
- **相机踢（`M12Vehicle`）**：受伤时取随机 `kickTargetYaw/Pitch`（峰值 ±20°/±10° × 伤害缩放 `min(1, 伤害/15)`），20 tick 正弦曲线 `sin(πt)` 0→峰→0——`getKickOffsetYaw/Pitch` 平滑偏出再回正；`ViewportEvent.ComputeCameraAngles` 叠加到相机 yaw/pitch。
- **速度 FOV（`HaloOmniMotiveClient.onComputeFov`）**：驾驶时 `fov += clamp(speed/maxSpeed, 0, 1) × 30`（静止 +0、极速 +30）；事件只在驾驶时修改，**下车/非驾驶自动恢复原 FOV**。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏：被撞/被砍 → 视角明显平滑甩向随机方向再回正；加速时 FOV 逐渐变宽、减速恢复；下车 FOV 回到原值。

## 2026-08-25 — 修复：速度方向突变时视角不平滑（撞墙/倒车）

**问题（用户反馈）**：速度方向突然变化（侧面撞墙、倒车等）时视角变化过于突然、不平滑，且因此撞墙的相机震动感受不出来。

**根因**：相机直接按 `velocityYaw` 的**全量变化**每 tick 旋转（`newYaw = playerYaw + velDelta`）——撞墙把入墙速度清零时 `velocityYaw` 突变（倒车甚至翻转 180°），相机瞬间大角度跳动，把伤害「踢」的效果盖住了。

**修复**（`M12Vehicle.updateDriverCamera`）：改为**低通跟随**——
- `followYaw = rotLerp(0.3, followYaw, velocityYaw)`：相机基线平滑追赶速度方向，突变不再瞬时跳到（侧面撞墙/倒车都平滑过渡）。
- 鼠标输入作为**自由视角偏移** `lookOffset`（叠加在 `followYaw` 上）；1 秒无输入后偏移平滑回中。
- 相机 yaw = `followYaw + lookOffset`。

**效果**：速度方向突变时视角平滑转向（不再瞬间跳变）；伤害「踢」的平滑偏转清晰可感。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏侧面撞墙/倒车 → 视角平滑转向；撞墙时相机踢明显可感。

## 2026-08-25 — 调整：低速（<15 km/h）不跟随视角

**需求（用户）**：低速度（15）下不应该有视角跟随。

**实现**（`HaloOmniMotiveClient.onClientTick`）：
- 跟随阈值从 0.5 m/s 改为 **15 km/h（15/3.6 m/s）**——低于此速度（及停车）完全自由视角。
- 跟随重新开始时（低于阈值 → 超过阈值）调用 `vehicle.resetDriverCamera()` 重建基线，避免自由视角期间的陈旧基线导致跳变；下车也重置。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏：低于 15 km/h 可自由转头（无跟随）；超过后开始平滑跟随速度方向；再次低于阈值恢复自由。

## 2026-08-25 — 修复：HP HUD 偶发紫方格

**问题（用户反馈）**：生命值 HUD 有几率变成紫方格（MC 缺失贴图）。

**排查**：全部 hud 贴图均在 jar 内且为合法 8-bit RGBA；帧号恒在 0–28 且 `hp0~hp28` 齐全——判定为**贴图首次引用时异步/渲染期加载的时序竞态**，某些帧在尚未加载完成时被 blit → 短暂渲染缺失贴图。

**修复**（`HaloOmniMotiveClient`）：`preloadHudTextures()` 在首次渲染 HUD 时把所有帧（速度 0–56、HP 0–28、G -6..6、档位 r/d/n）一次性 `TextureManager.getTexture` 加载进缓存，之后任何帧都不会再触发缺失贴图。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏长时间驾驶/多次扣血 → HP HUD 不再出现紫方格。

## 2026-08-25 — 调整：受伤镜头踢的幅度加大

**需求（用户）**：受伤的镜头偏移太小。

**调整**（`M12Vehicle`）：`kickTargetYaw` 峰值 **±20° → ±40°**、`kickTargetPitch` **±10° → ±25°**（仍按伤害缩放 `mag = min(1, 伤害/15)`，20 tick sin 曲线平滑出/回）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏被撞/被砍 → 镜头明显大幅甩向随机方向再回正。

## 2026-08-25 — 功能：下车改为按住 J 3 秒（Shift 不可下车）

**需求（用户）**：下车方式改为按住 J 3 秒，Shift 不再能下车。

**实现**：
- **屏蔽 Shift 下车**（`M12Vehicle.removePassenger` 覆写）：原版 `Player.rideTick` → `wantsToStopRiding()`(=Shift) → `stopRiding` → `vehicle.removePassenger`。覆写 `removePassenger`：乘客 `isShiftKeyDown()` 时直接 return（客户端与服务端同拦截，本地也下不了车）。载具销毁时 `forceDismount` 置真强制弹出。
- **按住 J 3 秒下车**：
  - 客户端注册按键绑定 `key.haloomnimotive.dismount`（默认 **J**），`onClientTick` 累计按住 ≥ 60 tick（3 秒）→ `PacketDistributor.sendToServer(new DismountVehiclePayload())`。
  - 新增 `network/DismountVehiclePayload`（CustomPacketPayload，`RegisterPayloadHandlersEvent` 注册 playToServer）；服务端收到后 `player.stopRiding()`（乘客未按 Shift → removePassenger 放行）。
- lang 增加键名。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏：按 Shift 不下车；按住 J 3 秒下车。

## 2026-08-25 — 修复：J 键下车无效 + 受伤踢迁移加快

**问题（用户反馈）**：① 按住 J 3 秒并不能下车；② 受伤震动迁移视角速度有点慢。

**根因①**：`RegisterKeyMappingsEvent` 是 **MOD bus** 事件，而 `HaloOmniMotiveClient` 的 `@EventBusSubscriber` 默认在 **GAME bus** → 按键绑定从未注册，`dismountKey` 为 null，J 键检测不触发。**修复**：构造函数里 `modEventBus.addListener(HaloOmniMotiveClient::onRegisterKeyMappings)` 显式注册。

**根因②**：受伤相机踢 20 tick（1s）偏慢。**修复**：`KICK_TOTAL_TICKS` 20 → **12**（0.6s，6 tick 出 + 6 tick 回，更干脆）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏：按住 J 3 秒下车成功；受伤视角快速甩出再回正。

## 2026-08-25 — 修复：按 Shift 后无法按 J 下车

**问题（用户反馈）**：按过 Shift 之后不再能按 J 下车。

**根因**：Shift 下车链路 `stopRiding` → `removeVehicle` 会**先把乘客的 `vehicle` 字段置 null** 再调 `removePassenger`。我的 `removePassenger` 屏蔽了下车但没恢复该引用 → 乘客（客户端与服务端）`getVehicle()` 变 null：客户端 `onClientTick` 的 `getVehicle() instanceof M12Vehicle` 不通过（J 检测失效），服务端 J 包处理器 `player.getVehicle()` 也不通过 → J 永远下不了车。

**修复**（`M12Vehicle.removePassenger` 屏蔽分支）：用 `ObfuscationReflectionHelper` 反射取 `Entity.vehicle` 字段并**恢复为 `this`**——乘客仍挂在车上（两端 `getVehicle()` 正常），之后按 J 可正常下车；载具销毁仍 `forceDismount` 强制弹出。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏：先按 Shift（不下车）→ 再按住 J 3 秒 → 正常下车。

## 2026-08-25 — 调整：受伤踢迁移/恢复放慢

**需求（用户）**：受伤视角迁移恢复的速度可以慢点。

**调整**（`M12Vehicle`）：`KICK_TOTAL_TICKS` **12 → 16**（0.8 秒，8 tick 甩出 + 8 tick 回正）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏受伤 → 视角偏转/回正节奏稍慢更明显。

## 2026-08-25 — 调整：受伤踢幅度减小

**需求（用户）**：受伤视角迁移的幅度可以小点。

**调整**（`M12Vehicle`）：踢峰值 **yaw 40→30、pitch 25→20、roll 20→15**（× 伤害缩放）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏受伤 → 视角偏转幅度更克制。

## 2026-08-25 — 调整：受伤视角加入滚转（倾斜）

**需求（用户）**：受伤时视角还应该有角度倾斜。

**实现**（`M12Vehicle` + `HaloOmniMotiveClient`）：相机踢新增随机 `kickTargetRoll`（峰值 ±20° × 伤害缩放），与 yaw/pitch 一样走 sin 曲线平滑甩出/回正，`ComputeCameraAngles` 叠加到 `roll`。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏受伤 → 视角偏转的同时还带滚转倾斜。

## 2026-08-25 — 功能：按住 J 下车提示（物品栏文字）

**需求（用户）**：按住 J 下车时在物品栏文字提示「长按{绑定按键}离开{剩余秒数}」。

**实现**（`HaloOmniMotiveClient.onClientTick`）：按住 J 期间（每 tick）用 `mc.gui.setOverlayMessage` 显示 `haloomnimotive.dismount.hint`（zh：`长按%s离开%ss`），第一个参数为按键名 `dismountKey.getTranslatedKeyMessage()`，第二个为剩余秒数 `3.0 − ticks/20`（一位小数）。到达 3 秒发包下车，提示随消息 2 秒自动消退。lang 中英文已加。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏按住 J → 物品栏上方显示「长按J离开3.0s」并倒数；3 秒后下车。

## 2026-08-23 — 调整：小角度甩尾时转向惯性接近 0

**需求（用户）**：小角度甩尾时的转向惯性有点大，小角度甩尾时惯性应接近 0。

**根因**：甩尾转向响应率 `base` 在同向时**恒定**用 `DRIFT_STEER_INERTIA = 8.0`（反打才随侧滑角缩放）→ 刚进入的甩尾（侧滑角还很小）也带着重惯性，跟手性差。

**调整**（`M12Vehicle`）：
- 新增 `DRIFT_LOW_INERTIA_RESPONSE = 50 /s`：侧滑角 ≈0 时的响应（近乎无惯性）。
- 同向与反打都改为随**侧滑角**插值：`base = lerp(角度因子, 50, 满值)`——侧滑角 0° → 50/s（即时跟手），≥ **30°** → 回到同向 8.0 / 反打 2.0（重惯性）。
- 指数因子加钳制 `min(response·DT, 1.0)`：高响应（低速时 50×0.05>1）不会过冲目标 yawRate。

**效果**：小角度甩尾车头立即响应转向、惯性≈0；侧滑发展起来后惯性逐步恢复（手感与之前一致）。低速推头也进一步缓解。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏进入甩尾初期打方向应立刻转；侧滑角大了惯性恢复。

## 2026-08-23 — 调整：低角度甩尾方向响应 = 抓地手感

**需求（用户澄清）**：让载具低角度甩尾时方向响应手感**更接近抓地**（跟手、直接、正常驾驶感），而不是变得十分笨重。之前两轮调法（近即时响应 → 目标角速度打 30% 起步）理解偏了：前者把车牵成大侧滑角，后者目标太小导致方向像「死了」。

**实现**（`M12Vehicle`）——甩尾转向按**侧滑角**在「抓地手感」与「甩尾惯性」之间连续混合：
- **侧滑角 ≈0**：完全按**抓地逻辑**转向——yawRate 线性爬升向 kinematic `omega`（3 rad/s²）、松手回正。方向响应跟手、直接，与正常驾驶一致。
- **侧滑角 0→30°**：混合系数 `clamp(侧滑角/30°, 0, 1)` 连续过渡到甩尾模型——指数逼近 `driftOmega`（车尾甩出）、带重惯性（同向 8.0 / 反打 2.0，随质量缩放）、松手保持旋转。
- 实现上同时算出抓地 yawRate 与甩尾 yawRate，按混合系数 lerp。

**效果**：低角度甩尾方向与正常驾驶手感一致（不再笨重、不再被牵大角度）；侧滑发展起来后逐步过渡到有惯性的甩尾操控。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏低角度甩尾打方向 → 跟手如抓地；侧滑变大后惯性逐步出现。

## 2026-08-25 — 功能：驾驶速度 HUD（右下角速度表）

**需求（用户）**：驾驶载具时在右下角显示速度 HUD——以 `textures/hud/` 下的图片为背景，上方显示速度；图片 `0.png`~`56.png` 分别对应速度 0 ~ 极速（100 km/h）。

**实现**：
- `M12Vehicle`：新增 `getDisplaySpeed()`（本地驾驶者用预测速度、远程/停放用同步 `SPEED`）与 `getMaxSpeedKmh()`。
- `HaloOmniMotiveClient`：`@SubscribeEvent RenderGuiEvent.Post` —— 检测本地玩家是 M12 的驾驶者后：
  - 帧号 `frame = round(speedKmh / 100 × 56)`，钳制 0–56；`blit` 对应 `textures/hud/{frame}.png`（32px 帧放大 `HUD_SCALE=2` 倍）到右下角。
  - **透明度修复**：`position_tex` 着色器不管 blend 状态、`RenderGuiEvent.Post` 时 blend 是关的 → 表盘半透明像素渲染成不透明。绘制前显式 `RenderSystem.enableBlend() + defaultBlendFunc()`。
  - 速度数字居中显示在表盘图片中心（用户要求）。
  - **高速告警**：速度 ≥ 极速 **80%**（80 km/h）时数字红白闪烁（**每 2 tick** 换色，`0xFFFF3030` ↔ 白）。
  - **侧向 G HUD（与速度表同位叠加）**：`g-6.png`~`g6.png` 对应 **−2 ~ +2 G**（向左最大抓地 G×2 ~ 向右最大侧向 G×2）；`getDisplayLatG()`（本地预测 / 远程同步 `LAT_G`），帧号 `gFrame = round(-latG/2 × 6)` 钳制 ±6（**符号取反**：左转显示左帧，用户反馈原方向反了）。G 指示条（帧内底部一条 12px 小标记）与速度表盘画在**同一位置**（速度表盘在下、G 指示在上、数字最上）。整体锚点移到原 G 表盘位置（比原来贴右缘的速度表靠左，用户：原本速度表太靠右）。
  - **档位指示 R/D/N**：与速度表同位叠加——`isReversing()` → `r.png`（倒车）；移动中 → `d.png`（前进）；停住（speed<0.5）→ `n.png`（不动）。
- 资源：57 张 32×32 PNG（`textures/hud/0.png`~`56.png`），含 alpha，颜色随速度白→蓝→红。

**可调**：`HaloOmniMotiveClient.HUD_SCALE`（表盘缩放，当前 2）、`margin`（右下边距，12）、帧映射（`getMaxSpeedKmh`）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏上车驾驶 → 右下角显示速度表（随速度换帧 + 上方数字）；下车/非驾驶不显示。

## 2026-08-25 — 功能：转弯损失速度

**需求（用户）**：让载具转弯时损失速度。

**实现**（`M12Vehicle`）：新增 `TURN_DRAG_COEFF = 0.06`——转弯减速 `a_turn = 系数 × speed × |yawRate|`（逆运动方向，抓地与甩尾均生效）。转弯越急 / 车速越高损失越大；满舵高速（v=20, ω=2）约 **2.4 m/s²**。**不随质量缩放**（转弯减速是轮胎抓地减速 a=μ·g，与质量无关）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**，jar 已覆盖。进游戏高速急转弯 → 车速下降；直线巡航不变。系数可调（大→转弯掉速更明显）。

## 2026-08-26 — 重构：轮胎分离为独立模型（wheel_offroad）+ 移除隐藏骨骼代码

**需求（用户）**：
1. 去掉之前「隐藏 M12 某些骨骼」的代码（`M12Model.setCustomAnimations` 里的 `hideBone("turret_gau"/"turret_hmg"/"turret_roc"/"extra_seats")`——这些骨骼在 geo 里根本不存在，调用全是空操作）。
2. 用户把轮胎等配件**分离成独立模型**（`geo/appearance/wheel_offroad.json` + `textures/appearance/wheel_offroad.png`，为 S1-3 改装系统做准备），要求把该轮胎模型**套用到 M12 上**——M12 已预留 4 个轮位骨骼（`wheelR0Turn`/`wheelL0Turn`/`wheelR1`/`wheelL1`），只需把 4 个轮胎实例放上去。

**实现**：
- **`M12Model`**：删除 `hideBone` 调用与辅助方法。
- **`m12.geo.json`**：删除 `wheel` 骨内 8 个旧占位轮子方块（保留了 4 个预留轮位骨骼作为空父骨的子节点）。
- **新增 `M12WheelLayer`**（`GeoRenderLayer<M12Vehicle>`）：
  - 在 `renderForBone` 里匹配 4 个轮位骨骼；此时 PoseStack 已位于轮骨 pivot（车轴）并叠加了 `setCustomAnimations` 的自转/转向旋转。
  - 先按轮模车轴偏移平移（轮模在 Blockbench 车轴 ≈(2.88, 8.84, -2.2)，GeckoLib 烘培镜像 X 轴 → 渲染空间平移 `(+2.88, -8.84, +2.2)/16` 格），再用 `GeoRenderer.reRender` 渲染独立轮模（独立贴图 `wheel_offroad.png`）。
  - 轮模是独立 `GeoModel` 实例（无动画文件，靠 M12 轮骨的旋转继承动画）。
- **`M12Renderer`**：构造时 `addRenderLayer(new M12WheelLayer(this))`。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 已覆盖实例（md5 `e3054133…` 一致）。进游戏确认：4 个新越野轮胎显示在 M12 四轮位、随速度自转、前轮随转向。

**待进游戏校准**（若位置/朝向不对，改 `M12WheelLayer.AXLE_X/Y/Z` 三常量）：轮子是否贴合轮拱、辐条朝向、双侧是否对称。

## 2026-08-26 — 修复：启动崩溃（options.txt 重复按键行）

**现象**：游戏一启动就在 FML 早期显示窗口崩溃：
```
java.lang.IllegalStateException: Duplicate key key_key.haloomnimotive.dismount
    at DisplayWindow.initialize(DisplayWindow.java:139)
```

**根因（非模组代码逻辑）**：FML 早期窗口 `DisplayWindow.initialize` 读 `options.txt` 时用 `Collectors.toMap` 解析按键行；游戏实例 `options.txt` 第 124/125 行是**两行完全相同的** `key_key.haloomnimotive.dismount:key.keyboard.j` → `toMap` 遇到重复 key 直接抛异常，游戏在加载任何 mod 前崩溃。

**重复行的由来**：早前某个会话把 `key.haloomnimotive.dismount` 注册了两次（两个同名 `KeyMapping`），MC 保存 options.txt 时同名按键写了两遍。当前代码只注册一次（`RegisterKeyMappingsEvent` 是 `IModBusEvent`，走 mod bus 的 `modEventBus.addListener`，`@EventBusSubscriber` 的 GAME bus 路径是死路径），但历史脏数据一直在 → 每次启动都崩。

**修复**：
1. **数据修复**：备份 `options.txt` 后删除第 125 行重复行（全文件已确认仅此一处重复 key）。→ 立即解除崩溃。
2. **代码防复发**：`HaloOmniMotiveClient.onRegisterKeyMappings` 加 `if (dismountKey != null) return;` 护栏——无论事件触发几次/走哪个总线，都只创建一个 `KeyMapping`，options.txt 不会再出现重复行。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 已覆盖（md5 `46bb08ed…` 一致）；options.txt 该行只剩一条。进游戏应正常通过早期显示窗口进入主菜单/世界。

### 修正（同一天）：轮胎不显示 → `reRender` 空 buffer 不绘制 + 双重旋转

**现象**：进游戏后 M12 四轮不显示（车身正常）。

**根因（`GeoEntityRenderer`/`GeoRenderer` 源码确认）**：`M12WheelLayer` 用的 `GeoRenderer.reRender` 有两个坑：
1. `GeoEntityRenderer.actuallyRender` 有 `if (buffer != null) GeoRenderer.super.actuallyRender(...)` 守卫——`reRender` 传 `null` buffer → **整个轮模压根不画**（静默）。
2. `reRender` 会重新跑完整实体渲染管线（`applyRotations` 再次施加车身 yaw/pitch/roll）——即使画出来也是**双重旋转**错位。

**修复**：`renderForBone` 不再用 `reRender`，改为**直接遍历轮模 top-level 骨骼调 `renderRecursively`**（`isReRender=true`，自带 `bufferSource.getBuffer(wheelRenderType)` 轮模缓冲）——绕开 `applyRotations`（不重复旋转），且明确传入非空缓冲（能画出来）。旋转只继承轮骨（`renderForBone` 时 PoseStack 已带自转/转向）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 已覆盖（md5 `336cd82a…`）。进游戏应看到 4 轮显示、随速度自转、前轮转向。

### 修正（同一天）：轮模对齐改为「驱轴点 ↔ 预留骨骼驱轴点」

**需求（用户）**：轮胎模型的**驱轴点（根骨 pivot）应该对应 M12 预留轮位骨的驱轴点**，而不是靠写死的偏移把轮胎相对「载具原点」摆放。

**改动**（`M12WheelLayer`）：删掉写死的 `AXLE_X/Y/Z` 常量；渲染前取轮模 top-level 根骨的 baked pivot，平移其负值 `(-pivotX, -pivotY, -pivotZ)/16` 格 → 轮模驱轴点正好落在预留轮位骨 pivot 上（pose 已在该 pivot）。轮模文件后续怎么改（根骨位置变了）都会自动跟随，无需改代码。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 已覆盖（md5 `a9b7ed04…`）。进游戏确认 4 轮在预留位置显示、自转/转向正常。

### 修正（同一天）：轮子错位根因 = `renderForBone` 的 pose 不在骨骼 pivot 上

**现象**：轮胎渲染了但错位（静止时甚至堆在载具原点）。

**根因（源码推导）**：`GeoRenderer.renderRecursively` 对骨骼做的是 **pivot-rotation 变换**：`translateToPivot → rotate → translateAway`，即 pose 局部点 q 映射到模型点 `P + R(q−P)`（P=轮骨 baked pivot，R=自转/转向）。因此 `renderForBone` 时的 **pose 原点在模型里是 `P − R(P)`，不是 P**——骨骼无旋转时 `P − P = 0` = 载具模型原点。之前代码只平移了 `-轮模根骨pivot`，等于把轮子画到了模型原点附近，且随自转/转向乱动。

**修复**（`M12WheelLayer.renderForBone`）：平移改为 `(轮骨baked pivot − 轮模根骨baked pivot)/16` 格。推导：轮轴 pose 局部点 = `T + axlePivot`，要等于轮骨 pivot P → `T = P − axlePivot`。这样轮轴**恰好落在预留骨骼 pivot 上**，且与自转/转向 R 无关。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 已覆盖（md5 `4643247a…`）。进游戏应看到 4 轮分居四轮位、随速度自转、前轮转向。

### 修正（同一天）：左侧轮胎内外反 + 偏内 → 左轮模型绕驱轴点旋转 180°

**需求（用户）**：左侧两个轮胎**内外反了**（轮毂朝外、胎面偏向车体 → 左侧轮胎比右侧更靠内）。用户明确：把**左侧两个轮胎**（`wheelR0Turn` / `wheelR1`）**沿驱轴点旋转 180°**——旋转的是**模型轮胎**（轮模自身），不是载具模型里预留的骨骼。只有绕驱轴点转 180° 能同时解决错位 + 内外反。

**实现**（`M12WheelLayer.renderForBone`）：左轮渲染前把**轮模根骨**（`wheel_offroad`）`setRotY(π)`（右轮 `0`）——绕其 pivot（驱轴点）旋转 180°，即把轮模镜像到左侧：轮毂转朝内、胎面朝外；旋转中心是驱轴点，轮子仍精确落在预留骨骼 pivot 上。载具模型的轮骨自转/转向不受影响（它们仍由 `M12Model.setCustomAnimations` 驱动，旋转加在轮模实例上）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 已覆盖（md5 `64404358…`）。进游戏确认：左右 4 轮内外朝向一致（轮毂都朝车体、胎面朝外）、不再偏内。

## 2026-08-26 — 甩尾→抓地速度方向过渡（恢复对齐改指数缓出）

**需求（用户反馈）**：载具从甩尾到抓地时速度方向似乎是**瞬时切换**，要求为这个过程添加平滑过渡。

**根因（对照代码推导）**：恢复对齐是**固定 2 rad/s（≈114°/s）线性旋转**，而甩尾尾段侧向衰减把速度方向转得**很慢**（侧滑 20° 处约 27–30°/s）。恢复接手的瞬间速度方向旋转速率跳升 ~4×，且线性旋转到目标后**戛然而止**——两者叠加读起来就是「瞬时切向」。

**改动**（`M12Vehicle.updatePhysics` 恢复块）：
- 固定角速度恢复 → **指数缓出**：每 tick `velocityYaw = yaw + diff × (1 − k·DT)`（`diff` = 剩余侧滑角，`k = GRIP_RECOVERY`）。对齐速率 ∝ 剩余侧滑角——接手时与甩尾尾段旋转速率基本连续（无跳变）、末端渐近缓停（无死停）。
- `GRIP_RECOVERY` 2.0（rad/s 固定速率）→ **3.0**（指数速率 1/s）；语义与量纲都变，注释与参数表同步更新。
- 恢复完成阈值改为剩余角 < 0.5° 时钳到车头并退出 `recovering`。

**效果**：甩尾→抓地现在是一段可见的渐变——速度方向从侧滑角先较快回摆（20°→约 4.5° 约 0.5s）再缓慢收敛（约 1.2s 内完全抓地），不再瞬跳。过渡长短可调：调大 `GRIP_RECOVERY` → 更快抓地；调小 → 更长更漂浮。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。进游戏高速甩尾松 A/D → 速度方向应平滑回摆至车头（不再瞬时切换）；过渡节奏不合适调 `GRIP_RECOVERY`。

## 2026-08-26 — 修复：恢复期阻塞再次甩尾（快速点按保持抓地回归）

**问题（用户反馈）**：快速点按转向保持抓地的 bug 复现了。

**根因**：上一改动把恢复对齐拉长到 ~1.2s（指数缓出），而甩尾进入条件带 `!recovering` 守卫——甩尾一旦进入恢复，整个恢复期间都**不能再次进入甩尾**。快速点按时甩尾退出进恢复 → 后续点按全被锁死在抓地 → 表现为一直抓地。（守卫本是 08-20 为「惯性衰减期反复进甩尾」加的，当时进入判定基于实际 yawRate；现改为 slip 累积后该守卫已无必要，反而与「恢复不阻塞」冲突。）

**改动**（`M12Vehicle` 甩尾状态机）：
- 进入条件**移除 `!recovering`**：恢复中重新转向、`slip` 重新超过阈值即再次进入甩尾（`recovering=false` 打断速度对齐）——快速点按能持续甩起来。
- **进入恢复时 `slip` 清零**：抓地重新接合、已消耗载荷清零，再次甩尾需**重新积累**（约 0.25–0.5s 持续转向）——恢复期正常转向不会因残留载荷瞬间再打滑。

**效果**：快速点按不再锁死在抓地；恢复期正常驾驶转向不受影响（需积累新载荷才会再滑）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。进游戏高速快速点按 A/D → 载具持续打滑；甩尾松手恢复中轻打方向 → 正常转向不突然打滑；持续按住 → 再次进入甩尾。

## 2026-08-26 — 调整：小角度甩尾转向变钝（防止一打方向甩进大角度）

**需求（用户反馈）**：08-23 让低角度甩尾方向响应 = 抓地手感后，小角度甩尾转向**太灵敏**——一打方向就直接切入大角度失控。要求小角度甩尾的转向**正反都变钝一点**。

**根因**：小角度甩尾分支的「抓地手感」转向**完全复用抓地 `STEER_RAMP_RATE`（3 rad/s²）**爬升 yawRate，且侧滑一发展 `DRIFT_LOW_INERTIA_RESPONSE`（50/s）就急切把 yawRate 拉向更高的 `driftOmega`——小角度输入 → 车头快速转 → 侧滑快速扩大 → 切入大角度。

**改动**（`M12Vehicle`）：
- 新增 `DRIFT_SMALL_RAMP_RATE` / `DRIFT_SMALL_COUNTER_RAMP` = **2 rad/s²**：甩尾分支小角度**同向/反打**转向输入爬升改用此值（比抓地 3 更钝）；**松手回正仍按抓地 3**（不改变正回正手感）。
- `DRIFT_LOW_INERTIA_RESPONSE` 50 → **30 /s**：甩尾模型接管不再那么急切（更慢切入大角度）。

**效果**：小角度甩尾打方向车头转得慢一些、不易一打就甩进大角度；松手回正不变；手感稍钝但仍在可控范围。

**可调**：仍太灵敏 → 下调 `DRIFT_SMALL_RAMP_RATE` / `DRIFT_SMALL_COUNTER_RAMP`（或 `DRIFT_LOW_INERTIA_RESPONSE`）；变太钝/推头 → 上调。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。进游戏小角度甩尾打方向 → 转向明显比之前钝、不易甩进大角度；持续给油打方向仍能正常甩起来；松手回正速度不变。

## 2026-08-26 — 调整：大角度同向（向内打方向）响应 8→6.5

**需求（用户反馈）**：大角度下向内打方向（顺着车头旋转方向、把车打进弯内的同向转向）的转向速度有点快了。

**改动**（`M12Vehicle`）：`DRIFT_STEER_INERTIA` 8.0 → **6.5 /s**——甩尾分支大侧滑角时的**同向**响应（非反打）。只影响大角度同向（`base = lerp(角度因子, 30, 6.5)`，小角度仍由 `DRIFT_LOW_INERTIA_RESPONSE`=30 主导）；**反打（2.0/s）不变**。

**效果**：大角度向内打方向车头收敛到 `driftOmega` 变慢（约 8→6.5 相应更缓），不易过转/失控；小角度与反打手感不变。

**可调**：仍太快 → 下调 `DRIFT_STEER_INERTIA`；太钝 → 上调（06-21 曾 6→8，可回中间值）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。进游戏大角度甩尾向内打方向 → 转向比之前慢一点、更可控；反打与小角度不受影响。

## 2026-08-26 — 功能：转向输入随速度阻尼（越快满舵越慢）

**需求（用户）**：车速越快，打方向到最大值（满舵）的速度应越慢——速度超过**极速 50%** 开始减小，到**极速 100%** 时满舵速度减到**原值的 50%**。

**实现**（`M12Vehicle`）：
- 新增 `speedScaledSteerRamp(base)`：系数 `1 − 0.5 × clamp((speed − 50%极速) / 50%极速, 0, 1)`——50% 极速（13.89 m/s）以下系数 1.0，线性降到极速时 0.5。
- 应用到**转向输入**爬升：抓地同向/反打（`STEER_RAMP_RATE`/`STEER_COUNTER_RAMP_RATE`）与小角度甩尾同向/反打（`DRIFT_SMALL_RAMP_RATE`/`DRIFT_SMALL_COUNTER_RAMP`）。
- **松手回正不缩放**（仍按基础速率）。

**效果**：低速转向跟手、高速满舵更慢更稳（不易高速猛打方向甩出去）；回正手感不变。极速时满舵时间约翻倍（目标 ω 封顶不变、爬升率减半）。

**可调**：阻尼比例（`0.5`）与起始速度（`0.5×极速`）都在 `speedScaledSteerRamp` 里；想更早/更狠阻尼 → 改这两个值。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。进游戏低速打方向快速满舵、到 ~50 km/h 以上明显变慢、极速最慢；松手回正速度不变。

## 2026-08-26 — 调整：速度阻尼也对最大转向角度生效（极速保留 70%）

**需求（用户）**：同样的速度阻尼也应用到**最大转向角度**——车速越快，满舵能达到的最大转向（目标角速度）也越低。用户已把阻尼比例从「极速 ×0.5」改成「极速保留 **70%**」（`speedScaledSteerRamp` 里 `1 − 0.3t`）。

**改动**（`M12Vehicle`）：
- 抽出共享阻尼 `steerSpeedDamp()` = `1 − 0.3 × clamp((speed − 50%极速)/50%极速, 0, 1)`——≤50% 极速 1.0，极速 0.7。
- `speedScaledSteerRamp` 改为复用 `steerSpeedDamp()`（爬升率阻尼不变，数值随用户 70% 调整）。
- **最大转向角度阻尼**：抓地满舵目标 `omega = min(speed/8, OMEGA_CAP × steerSpeedDamp())`；甩尾目标上限 `driftOmega` 的 `OMEGA_CAP` 同样 × `steerSpeedDamp()`。极速时最大转弯率 2 → **1.4 rad/s**（半径更大、更稳）。
- 甩尾进入的「意图 G」用阻尼后的 `omega` → 高速甩尾载荷积累略慢（进入门槛 ≤50% 极速不变，仍 >1.0 可触发）。

**效果**：高速满舵不仅转得慢（爬升），而且**转不到原来的最大角度**——极速时转弯半径约从 14 m 增至 20 m，高速更稳不易甩尾/过转；低速（≤50% 极速）完全不变。

**可调**：`steerSpeedDamp` 里的 `0.3`（阻尼比例）与 `0.5`（起始速度）集中在一处。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。进游戏高速满舵 → 既慢又转不到原来最大角度（急弯需提前减速）；低速不变；极速半径明显变大。

## 2026-08-26 — S1-2 框架：m12 泛化为 vehicle_wheel + 内容包加载

**需求（用户）**：把载具内容做成「包」形式并预留改装能力（对标 TACZ）。本步骤落地框架：`m12` 实体泛化为通用轮胎物理载具 **`vehicle_wheel`**；载具由**内容包**提供，玩家把包加入配置 `custom_pack`；自带 **`default_vehicle`** 包承载现有 m12 内容。

**实现**：

- **实体泛化**（`entity/M12Vehicle` → `entity/VehicleWheelEntity`）：新增同步 `vehicle` NBT 字段；`PackManager` 按 id 解析出 base 部件（驱动主模型 + 物理门控）与分层部件。**无 base 部件 = 静态占位符**（`geo/vehicle_wheel.json` 占位模型、无驾驶物理、不可上车、仅重力落地）；有 base 且 `physics:"wheel"` → 跑现有完整轮胎物理（甩尾/碰撞/粒子/HUD 全保留）。
- **内容包**（新 `pack/` 包）：`PackManager` 读 `custom_pack` 配置（默认 `["default_vehicle"]`），内置包从 jar classpath `/packs/<name>/` 读，玩家包从 `config/haloomnimotive/packs/<name>/` 读；解析 `info` / `data/vehicle/*.json` / `data/appearance/<part>/*.json`；后列包覆盖前列。`default_vehicle` 内置五个文件（info + vehicle/m12 + appearance/base/m12 + appearance/wheel/offroad）。
- **渲染泛化**（`M12Model/Renderer/WheelLayer` → `VehicleWheelModel/Renderer/PartLayer`）：主模型/贴图/动画按 base 外观动态返回（GeckoLib 按 location 缓存、缺失回退占位）；`VehiclePartLayer` 泛化原 `M12WheelLayer`——按部件外观的 `bones`/`mirrorBones` 在 base 骨上渲染任意部件模型（wheel=offroad 越野胎等）。
- **配置**：`Config.java` 重写为 `custom_pack` 列表。
- **命令**：`/haloomi test` 在玩家面前生成一辆 m12 的 vehicle_wheel。
- **测试路径**：`/summon haloomnimotive:vehicle_wheel`（占位符）与 `/summon haloomnimotive:vehicle_wheel {vehicle:"m12"}`（完整 m12）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 含 `packs/default_vehicle/...` 五文件、占位动画、改名类。进游戏：占位 vehicle_wheel 落地不可上车；`/haloomi test` / `{vehicle:"m12"}` 生成完整 m12（模型+越野胎+驾驶/甩尾/倒车/HUD 一致）。

**说明**：实体 id 由 `m12` 改为 `vehicle_wheel`，旧存档的 m12 实体不再加载（开发期可接受）。玩家包 `assets/` 资源加载与载具数值属性 Schema 留待后续。

## 2026-08-26 — 补充：载具/配件模型材质移入包内 + 包资产资源加载

**需求（用户）**：载具与配件的模型材质并没有移动到包内——之前外观 JSON 只引用 mod 内置 `haloomnimotive:` 资源。

**改动**：
- **资产搬迁**：m12（`geo/m12.geo.json`、`textures/entity/m12.png`、`animations/m12.animation.json`）与全部配件外观（`wheel_offroad`、`turret_gau/hmg/roc`、`ext_seats` 的 geo+png）从 `assets/haloomnimotive/` **git mv 到 `packs/default_vehicle/assets/default_vehicle/`**；新增 `assets/pack.mcmeta`。占位符 `vehicle_wheel` 与方块/HUD 资源仍属框架，留在 mod。
- **外观 JSON 改引用包命名空间**：`default_vehicle:geo/m12.geo.json`、`default_vehicle:geo/appearance/wheel_offroad.json` 等。
- **包资产资源加载**（`HaloOmniMotiveClient.onAddPackFinders`，`AddPackFindersEvent`，仅客户端 CLIENT_RESOURCES）：内置包经 `addPackFinders` 从 mod jar `packs/<name>/assets/` 注册为资源包；玩家包经自定义 `RepositorySource` + `PathPackResources` 读 `config/haloomnimotive/packs/<name>/assets/`（需 `pack.mcmeta`）。GeckoLib 资源重载时按命名空间烘焙 `geo/` → 包内模型贴图正常解析。
- `PackManager` 暴露 `bundledPackNames()` / `isBundledPack()`（磁盘源跳过内置包，避免重复注册）。

**效果**：载具内容（模型/贴图/定义）真正随包走——移除 `default_vehicle` 或改外观 JSON 即可换车，无需动 mod 本体；第三方包可用自己的 `assets/` 目录提供模型。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 内 `packs/default_vehicle/assets/default_vehicle/` 含全部载具模型贴图，`assets/haloomnimotive/` 无 m12/wheel 残留。进游戏：`/haloomi test` 应正常显示 m12（模型+越野胎）——若模型未加载，检查 `packs/default_vehicle/assets/pack.mcmeta` 与 `addPackFinders` 路径。

## 2026-08-26 — 修复：包资产未加载（m12 显示占位+丢材质）→ 内置包改为拷贝到磁盘

**问题（用户）**：`/haloomi test` 生成的 m12 显示为**占位模型 + 丢失材质**——数据解析成功（解析到 `default_vehicle:` 外观），但包 `assets/` 资源包没注册上：`default_vehicle:geo/m12.geo.json` 未烘焙 → 回退占位；`default_vehicle:textures/entity/m12.png` 找不到 → 紫黑贴图。

**根因**：内置包资产此前用 `AddPackFindersEvent.addPackFinders`（mod jar 内 `packs/<name>/assets/` 子路径）注册资源包——嵌套路径 + `Pack.readMetaAndCreate` 校验 `pack.mcmeta` 的链路在当前环境不可靠。

**改动**：
- **内置包首次启动拷贝到磁盘**（`PackManager.ensureBundledPacksOnDisk`，`commonSetup` 提前调用）：把 mod jar 的 `packs/default_vehicle/`（18 个文件：info + data + assets）拷贝到 `config/haloomnimotive/packs/default_vehicle/`，default_vehicle 变成**真正的磁盘包**（可编辑，更贴合「与玩家包一致」）。
- **统一磁盘资源加载**（`HaloOmniMotiveClient.onAddPackFinders`）：移除 `addPackFinders` 内置注册；所有已登记包（含已落盘的 default_vehicle）统一走 `RepositorySource` + `PathPackResources` 注册 `config/haloomnimotive/packs/<name>/assets/`。
- 移除不再使用的 `bundledPackNames()` / `isBundledPack()`。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。首次启动后 `config/haloomnimotive/packs/default_vehicle/` 应有完整包内容；进游戏 `/haloomi test` → m12 模型+越野胎正常显示（不再占位+紫黑）。

## 2026-08-26 — 最终修复：内置包资产改放 mod 内置命名空间（保证加载）

**问题（用户）**：拷贝到磁盘方案仍无法加载（日志刷纹理错误）。资源包注册链路（`AddPackFindersEvent` → 磁盘 `RepositorySource` → GeckoLib 烘焙）在玩家环境连续两次失败。

**改动**：
- **default_vehicle 的模型/贴图资产改放 mod 内置 `assets/default_vehicle/`**（mod 自带资源包恒定加载，与 `haloomnimotive:` HUD 贴图同一机制，**保证可用**）；外观 JSON 仍引用 `default_vehicle:geo/m12.geo.json`（命名空间不变，现在由 mod 内置提供）。
- **包文件夹只保留 `info`+`data`**（`ensureBundledPacksOnDisk` 只拷贝这 4 个定义文件；删除 `assets/pack.mcmeta`）。
- **第三方玩家包**的 `<pack>/assets/` 加载（`RepositorySource` + `PathPackResources`）保留，供未来第三方包自带模型。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 内 `assets/default_vehicle/geo/m12.geo.json` 等（内置命名空间）+ `packs/default_vehicle/{info,data}`。进游戏 `/haloomi test` → m12 模型+越野胎应正常显示（mod 内置命名空间的资源与占位符 `haloomnimotive:` 一样必能加载）。**测试前删除旧 `config/haloomnimotive/packs/`**（上一版可能残留带 assets 的旧目录）。

## 2026-08-26 — 数据驱动载具系统：m12datasample 全功能实现

**需求（用户）**：按 [m12datasample.md](m12datasample.md) 实现全部功能。包数据已重构为 `data/base/m12.json`（底盘全量规格）+ `data/attachments/wheel/offroad.json`（配件），删除 `data/vehicle`/`data/appearance`。

**实现**：

- **数据模型**（`pack/model/`）：新增 `BaseVehicleData`（外观 + mass/health/reliability/physics/`turning radius`/`high-speed steering lock`/`attachments` 目录/`recipe`）、`AttachmentDef`（标签的骨/6 轮骨/外观覆盖/可见性/不兼容）、`AttachmentBinding`（已装配配件的解析渲染绑定）；`PartAppearance` 扩展 `tag`/mass/health/reliability；`ResolvedVehicle` 重构为 base + equippedParts + bindings + 最终属性；删除旧 `VehicleDefinition`。
- **PackManager**：改解析 `data/base/*.json` + `data/attachments/*/*.json`；`resolve(vehicleId, parts)`——底盘 + 已装配配件（NBT parts），**不兼容标签检查**（冲突配件跳过+warn），最终 mass/health/reliability = 底盘 + 配件之和（reliability 钳 ≤100%），`physics:"vehicle_wheel"` 门控。
- **实体数据驱动**：`PARTS` 同步 CompoundTag + NBT 读写；解析后 `applyResolvedAttributes` 写入实例 `mass`/`maxHealth`/`turnRadius`/`lockTriggerRatio`/`lockMaxRatio`/`reliability`（替代硬编码）；`getMaxHealth()` 改实例；**`hurt()` 可靠度减免**按伤害类型（爆炸 ×0.2 / 近战 ×0.8 / 远程未知 ×1）。
- **渲染**：`VehicleWheelModel` 按轮子 6 骨绑定转向（前转向随输入、后转向反向、普通轮仅自转，左轮镜像由 layer 翻转）；`VehiclePartLayer` 用 `AttachmentBinding`（visibility:false 不渲染配件模型，外观覆盖由底盘骨自然显示）。
- **命令**：`/haloomi test` 生成时带 `parts:{wheel:"offroad"}`。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**；jar 含 `data/base/m12.json` + `data/attachments/wheel/offroad.json`。进游戏 `/haloomi test` → m12 完整（模型+越野胎，质量 3120 略肉、HP 100、可靠度 0.5）；`/summon ... {vehicle:"m12"}`（无 parts）→ 只有底盘、无轮胎但可驾驶；撞墙/被攻击按可靠度减免。

## 2026-08-26 — 物理重写：数据驱动物理 + 模块化（new-physics.md）

**需求（用户）**：按 [attachmentsdatasample.md](attachmentsdatasample.md) + [m12datasample.md](m12datasample.md) 实现全部配件物理字段，优化/重写物理中不合理不模块化处，并写 new-physics.md（旧 physics.md 归档）。

**实现**：

- **数据模型**：`AccelPhase`（引擎曲线节点）；`PartAppearance` 扩展 `Maximum lateral g`/`Overcoming heights`/`Acceleration phase`/`fuel`/`max fuel consumption`/`turning radius multiplier`/锁舵/tank size（model/texture 改可选）；`AttachmentDef` 加 `number`；`BaseVehicleData` 加 `tank size`；`ResolvedVehicle` 加聚合后的物理属性。
- **聚合**（PackManager.resolve）：质量按目录 `number`（轮胎 ×4）；转向半径 = 底盘 × 悬挂倍数；抓地极限/爬坡来自轮胎；引擎曲线/燃料来自引擎；锁舵来自悬挂→底盘→默认；极速 = 引擎曲线末段。
- **物理数据驱动**：W 加速用 `getAcceleration(speed)`（曲线插值）；极速 `getMaxSpeed()` 替代硬编码 MAX_SPEED（`getMaxSpeedKmh` 改实例）；甩尾阈值 = 抓地极限、恢复 = ×0.5；`maxUpStep` = 爬坡高度。
- **模块化**：`updatePhysics` 拆为 9 个子系统（`updateSteering`/`updateSlipAndDrift`/`updateLongitudinal`/`updateTurnDrag`/`updateLateral`/`rebuildVelocity`/`updateRecovery`/`updateWallClamp`/`updateGForces`）。
- **数据**：default_vehicle 用用户的示例配件（wheel_offroad、carengine_v8、三种悬挂、前后保险杠、电子设备）接入 `BUNDLED_PACK_FILES`；`/haloomi test` 装配 wheel_offroad + carengine_v8 + balanced_suspension。
- **文档**：新写 [new-physics.md](new-physics.md)；旧 [physics.md](physics.md) 顶部加「已归档」；design/architecture 同步。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。进游戏 `/haloomi test` → m12 完整：加速按 carengine_v8 曲线（0 速 7.5 m/s²、极速 180 km/h）、甩尾阈值 0.8G、爬坡 2 格、转向半径 8×1；HUD 极速随引擎曲线（180 km/h 帧）。**注意**：carengine_v8 极速 180 km/h（50 m/s），手感与旧 100 km/h 差异大，可调数据或换引擎。

## 2026-08-29 — 物理 §7 优化：刹车按抓地力×重量、倒挡=极速/6、重量缩放的倾斜

**需求（用户）**：new-physics.md §7「其余」部分需要优化——刹车按轮胎抓地力+重量变化（且略强一点）、自然减速按重量、倒挡上限=极速的 1/6、甩尾转向惯性按重量、G 力倾斜按重量；除刹车略强外其余维持原手感。

**现状核对**：自然减速、甩尾转向惯性本就用 `massScaled` 按重量缩放（§7 原文档写法有误）；真正改动的是刹车、倒挡上限、G 力倾斜。

**实现**（[VehicleWheelEntity.java](../src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java)）：

- **刹车 `brakeAccel()`**：`BRAKE_REF(11) × (maxLateralG/REF_GRIP=1.0) × (REF_MASS/mass)`。抓地越差刹车越弱、越重越弱；m12（0.8g/2865kg）≈ 9.2 m/s²（旧 8.0 → ~8.4），**略强**。甩尾侧向掉速 `updateLateral` 用同一刹车。
- **倒挡 `reverseMaxSpeed()`**：上限 = 极速的 1/6（替代固定 10 m/s；m12 50 m/s → 8.33 m/s）。
- **G 力倾斜 `tiltDegPerG()`**：参考 6°/g × (REF_MASS/mass)——越重倾斜越小；m12 ≈ 6.3°/g 维持原手感。
- 自然减速（2.5）、甩尾响应常量继续 `massScaled` 按重量缩放（保持原手感），§7 文档修正。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。进游戏 `/haloomi test`：刹车比之前略强且随油门变弱（0.8g）、倒挡约 30 km/h（50/6 m/s）、转弯/刹车倾斜越重越稳。

## 2026-08-29 — 底盘 "Engine efficiency"（引擎效率）：决定底盘极速上限

**需求（用户）**：在 docs/m12datasample.md（及 m12.json）添加底盘字段 `"Engine efficiency"`，请落实。该值不能为负，是引擎速度段与燃油消耗量的成倍（默认 1），用于区分不同底盘的上限；**不影响速度段之间的加速度，只影响速度段范围**。

**实现**：

- **数据模型**：`BaseVehicleData` 新增 `engineEfficiency`（默认 1.0，解析时钳 ≥0）。
- **PackManager.resolve**：取底盘 `Engine efficiency`，在引擎曲线聚合（含无引擎默认曲线）之后——每个速度节点 `speed × 效率`（加速度不变）+ `maxFuelConsumption × 效率`；`maxSpeed` 由缩放后曲线末段自动得出。例：效率 0.5 时 `[{0,7.5},{40,6.5},{80,4.5}]` → `[{0,7.5},{20,6.5},{40,4.5}]`（极速 80→40 km/h）。
- **实体无改动**：`getAcceleration`/`getMaxSpeed` 直接读解析后的最终曲线。
- **数据/文档**：m12.json 加 `"Engine efficiency":1`（行为不变）；new-physics.md §1 属性表、design.md 底盘示例、architecture.md §4.2 同步。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。进游戏 `/haloomi test`（m12 效率 1）手感不变；改 m12.json 效率为 0.5 后 carengine_v8 极速应降为 90 km/h、油耗减半（若已跑过首次启动需删 `config/haloomnimotive/packs/default_vehicle` 或改磁盘拷贝）。

## 2026-08-29 — 电子 G 锁舵：balanced_electronic_devices 的 trigger g force / trigger g scope

**需求（用户）**：落实 `balanced_electronic_devices` 配件的 `"trigger g force"`（向锁舵方向打舵阻力，1=原力）与 `"trigger g scope"`（甩尾触发 G 前后的 G 带半宽）。

**实现**：

- **数据模型**：`PartAppearance` 新增 `triggerGForce`（默认 1.0）/`triggerGScope`（默认 0.0）；`ResolvedVehicle` 聚合两字段（装 `triggerGScope > 0` 的配件才生效）。
- **PackManager**：解析 `trigger g force`/`trigger g scope`；`BUNDLED_PACK_FILES` 删除已删的 `electronic_devices.json`、改入 `balanced_electronic_devices.json`。
- **实体**（VehicleWheelEntity）：新增 `electronicLockFactor(latG)`——以抓地极限为中心、`scope` 为半宽的梯形包络，返回 `[1, triggerGForce]`；`updateSteering` 内当**实际侧向 G** 落入带内且**向锁舵方向**（turn×yawRate≥0）打舵时，转向响应（抓地 ramp 与甩尾 response）除以该因子。反打/回正不阻；深甩尾（G 远超带）无阻力。
- **数据/绑定**：m12.json 目录 `"electronic devices"` 改名为 `"balanced electronic devices"`（与配件 tag 对齐，沿用 electronic_devices 骨/外观覆盖/与 extra seats 不兼容）；`/haloomi test` 装配 `other:balanced_electronic_devices`。
- **文档**：new-physics.md §1 属性表、§2 updateSteering、新增 §8 电子 G 锁舵。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。进游戏 `/haloomi test`：抓地极限边缘（~0.7–0.9g）向锁舵方向打舵明显变钝（m12 0.8g、scope 0.1 → 0.7 触发 / 0.75–0.85 满阻力 / 0.9 解除）；反打救车不受影响。**测试前删旧 `config/haloomnimotive/packs/`**（首次拷贝仍含旧 electronic_devices.json）。

## 2026-08-29 — 电子稳定重写：electronic stability（slide 角曲线）替代 trigger g force/scope

**需求（用户）**：将 `balanced_electronic_devices` 的 `"trigger g force"/"trigger g scope"`（G 带阻力）改为 `"electronic stability"`——甩尾时按**速度方向与车头夹角**（slide 角，度）对**正打**（with-turn）转向**锁舵**（打舵目标 × 灵敏度）的曲线，首节点必须 `sensitivity:1`，反打不受影响。

**实现**：

- **数据模型**：新增 `StabilityNode(angle, sensitivity)` record；`PartAppearance`/`ResolvedVehicle` 的 `triggerGForce/triggerGScope` 改为 `List<StabilityNode> electronicStability`（空 = 无电子辅助）。
- **PackManager**：解析 `electronic stability` 数组；聚合取已装配件非空曲线。
- **实体**：字段改 `electronicStability`；`stabilitySensitivity(slideDeg)`（节点间线性插值、两端钳制）替代 `electronicLockFactor`；`updateSteering` 甩尾分支内，仅当**正打**（steering 且非 counter-steer）时按 slide 角把**打舵目标**（omega/driftOmega）× 灵敏度（**锁舵**，打舵响应速度不变）；反打/松开/抓地为 1（原手感）。
- **数据**：balanced_electronic_devices.json 已是新格式（用户改）。`/haloomi test` 装配不变。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。进游戏 `/haloomi test`：甩尾 slide 20° 内正打不锁，20–25° 打舵目标线性降到 30%（锁舵），25–35° 维持 30%，35° 后放宽到 50%；反打救车不受影响。

## 2026-09-02 — 设计台 UI 全面重做（新布局 + 内部重构）

**需求（用户）**：设计台 GUI 全面重做——**不再绘制背景图片**，3D 模型作为全屏背景；按用户给定布局重排三个面板：文字信息区 (0,0)-(32,96)、配件区 (0,97)-(169,127)、底盘区 (143,0)-(169,96)（画布 170×128 逻辑坐标，SCALE=2）。

**新布局**：
- **文字信息区**：照搬原摘要（底盘名/引擎名/极速/重量/可靠度），窄列自动换行 + scissor 裁剪；底部居中"生成设计"按钮（始终显示，禁用灰字 + `need_blank` tooltip）。
- **配件区**：2 排 3 列，**一次只显示一个"当前标签"**——第1行 `[《 标签 》]`（《》在标签间循环切换），第2行 `[《 配件 》]`（《》切换当前标签配件）；文字居中、左右短按钮紧贴文字动态定位（边界钳制）；必选未选/冲突标红。
- **底盘区**：竖直排布 `[↑]` 顶部对齐 + 底盘类型（physics 本地化）+ 底盘名称 + `[↓]`（位置随文字高度动态），↑/↓ 在底盘间循环（**修复原多底盘按钮重叠 bug**）。
- **模型背景**：3D 载具模型渲染全屏背景，拖拽旋转/滚轮缩放仅中间区 (33,0)-(142,96) 响应。

**内部重构**：
- **类型化按钮**：废弃 `String name` + 字符串前缀/后缀解析分发（`handleButton`/`tagFromRowName`），改 `BtnAction` 枚举 + `DesignButton(action, delta, x,y,w,h)`，`handleButton` 用 `switch` 分发。
- **统一坐标系**：全程屏幕像素 `px()/py()`，删除 `pose.scale(SCALE)` 混用；按钮/text/scissor 统一换算。
- **Viewport 去重**：新增 `GuiViewport` 公共抽象基类（相机/包围盒/鼠标处理/渲染模板 `render()`），`ModelViewport`/`VehicleViewport` 只保留模型来源钩子（`canRender`/`bakedModel`/`beforeRender`/`renderModel`），各删约 120 行重复。
- **缓存**：`currentTagParts/currentTagOptions/designParts/resolveCurrent/summaryLines` 变更时置脏懒重算，消除每帧 `partsForTag` 线性扫描。
- **初始状态**：打开自动选中首个底盘（`init()` 内 `selectChassis(0)`），仅无底盘时回退工作台预览 + `choose_chassis` 提示。
- **箭头字形**：短按钮上用 MC 字体画 `《》↑↓`（Unifont 含该字形），无新增纹理；仅用 `design_button_short.png`。

**变更文件**：
- 重写：`menu/client/DesignDeskScreen.java`
- 新增：`menu/client/GuiViewport.java`（公共视口基类）
- 重构：`menu/client/ModelViewport.java`、`menu/client/VehicleViewport.java`（改继承 `GuiViewport`）
- 修改：`lang/zh_cn.json`、`lang/en_us.json`（新增 `haloomnimotive.physics.vehicle_wheel` → 轮式 / Wheeled）

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：无背景图 + 模型全屏背景；三面板布局；配件区《》切标签/配件；底盘区 ↑/↓ 循环；生成按钮可用/禁用态；模型仅中间区可拖拽旋转缩放。

### 修正（同一天）：模型置底 + 底盘区双控制 + 扁平无纹理按钮

**需求（用户反馈）**：① 展示的模型应在图层最下方；② 底盘区应与配件区同构——**两个控制**，一个切换底盘类型、一个切换底盘，文字上下排布而非左右；③ 按钮/文字**不套用贴图材质**，背景不单独加深。

**改动**（`DesignDeskScreen`）：
- **模型置底**：移除三个面板的半透明深色底（`PANEL_BG` fill），模型作为唯一底层背景，文字/按钮直接叠在模型上（`drawString` 自带阴影保证可读）。
- **底盘区双控制**：新增 `BtnAction.CYCLE_TYPE`；`physicsTypes`（底盘去重的 physics 列表）+ `typeBases`（当前类型的底盘）+ `cycleType` 切换类型并重置到该类型首底盘。底盘列改为两个竖直控制 `[↑ 类型 ↓]` / `[↑ 底盘 ↓]`（`drawVerticalControl` 复用），各控 ↑ 顶对齐、↓ 随文字动态。
- **扁平无纹理按钮**：移除 `design_button_short.png` blit 与 `SHORT_TEX` 常量，按钮改为 `gg.fill` 纯色平板（`BUTTON_FILL=0x80101010`）+ 箭头字形（`《》↑↓`），生成按钮文字同样扁平。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：模型作为纯背景（面板不再有深色底）；底盘列两个 ↑/↓ 控制分别切类型/底盘；按钮为扁平平板无贴图。

### 修正②（同一天）：模型深度置底 + 底盘类型左置 + 文字区加宽 + 紧凑按钮 + 左右箭头

**需求（用户反馈）**：① 模型仍遮挡按钮——需真正位于图层最下方；② 底盘区**底盘类型应位于底盘左侧**而非上方；③ 文字区加宽、不再自动换行；④ 配件区按钮上下排布更紧凑；⑤ `《》` 改为左右箭头 `←→`。

**改动**：
- **模型深度置底**（`GuiViewport`）：`RenderSystem.disableDepthTest()/enableDepthTest()` 包裹模型 `renderModel` + `endBatch`——模型原 z=50 落在 GUI 深度较前，深度测试开启时挡住后画的按钮/文字；关掉后模型不写深度，后绘 GUI 元素（painter 顺序）必然在上。
- **底盘类型左置**（`DesignDeskScreen`）：底盘列改为**左右并排**两个竖直控制——左半栏 `[↑ 类型 ↓]`（`CYCLE_TYPE`）、右半栏 `[↑ 底盘 ↓]`（`CYCLE_CHASSIS`）；`drawVerticalControl(x0,x1,...)` 各自按半栏宽裁剪/折行，移除 `CHASSIS_CENTER_X` 与 `startY` 返回值。
- **文字区加宽**：`INFO_X1` 33→50、`MODEL_X0` 33→50；摘要 5 行不再 `wrap()`，直接单行绘制（scissor 兜底裁剪）。
- **紧凑按钮**：`PARTS_ROW1_Y` 99→100、`PARTS_ROW2_Y` 117→113（行距 9→4）。
- **左右箭头**：`ARROW_LEFT/RIGHT` 由 `《》` 改 `←→`（↑↓ 不变，均走 Unifont）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：模型真正置底不遮按钮；底盘列类型在左/底盘在右；文字区单行显示；配件行更紧凑；配件行按钮为 ←→ 箭头。

### 修正③（同一天）：底盘区文字竖排（一字一行）+ 模型默认缩放改小

**需求（用户反馈）**：① 底盘区文字应**竖向排布（一字一换行）**；② 模型默认缩放改小一点。

**改动**：
- **竖排文字**（`DesignDeskScreen.drawVerticalControl`）：底盘类型/底盘名称按字符逐个逐行绘制（`for (char c : label...)`，每字符一行、水平居中），替代原先按半栏宽折行；`wrap()` 方法随之删除（已无使用）。
- **模型默认缩放**（`GuiViewport.fitZoom`）：适配系数 `0.8f` → `0.6f`——模型更小、四周留白更多，更贴合"背景"观感。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：底盘列 "轮式" 显示为 轮/式 两行、"M12 疣猪号" 逐字竖排；模型默认更小。

### 修正④（同一天）：模型相机深度修复（近小远大）+ 默认位置上移 + 缩放再调小

**需求（用户反馈）**：① 模型相机奇怪，出现**近小远大**；② 模型默认位置上移；③ 默认缩放再改小。

**根因（查证 MC 1.21.1 源码）**：主 GUI 投影为 `setOrtho(0, 缩放宽, 缩放高, 0, 1000, getGuiFarPlane())`，JOML `setOrtho` 的 z 映射使**更大的 z 对应更近的深度**——模型在 z=50 比 GUI 的 z=0 更靠前。此前用 `disableDepthTest` 修复"模型遮挡按钮"，但关闭深度测试后模型**自身面片不再按深度排序**，远面覆盖近面 → 呈现"近小远大"。

**修复**（`GuiViewport`）：
- **改回深度测试开启** + 渲染完 `RenderSystem.clearDepth(1.0)` + `clear(GL_DEPTH_BUFFER_BIT)`——模型自身面片正确排序（消除近小远大），清空深度后 GUI 面板/按钮/文字（后绘）必然通过绘制在上层（不再遮挡）。
- **默认位置上移**：渲染中心 `centerY -= CENTER_Y_OFFSET(40)`（可见中央区比全画布中心高）。
- **默认缩放再小**：`fitZoom` 系数 0.6 → 0.45。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：模型不再近小远大、面片排序正常；默认位置更高；默认更小；按钮/文字不被模型遮挡。

### 修正⑤（同一天）：拖拽旋转方向翻转 + 切换改装类型时镜头聚焦配件骨骼

**需求（用户反馈）**：① 鼠标拖动模型旋转的方向反了（鼠标向左模型应顺时针，竖直方向同理）；② 切换改装类型时**镜头应跟着移动**，达到「镜头-对应改装骨骼-旋转中心」对齐。

**改动**：
- **旋转方向**（`GuiViewport.mouseDragged`）：`rotY += dragX` → `rotY -= dragX`、`rotX += dragY` → `rotX -= dragY`（Y 取反使轨道感翻转，两个轴同步取反以保持自然）。
- **镜头聚焦配件骨骼**：
  - `GuiViewport`：新增 `orbitToBone(Vector3f)`——按骨骼相对 bbox 中心的方向计算 `rotY = atan2(dx,dz)`、`rotX = atan2(dy,√(dx²+dz²))`（pitch 钳 ±89°），**保持旋转中心在 bbox 中心、模型不位移，仅视角轨道旋转**使骨骼朝向镜头；`resetCamera()` 归零 pan（切底盘回到整车视角）。
  - `VehicleViewport.focusTag(base, tag)`：按底盘 `AttachmentDef`（`bone` 单骨或 `wheelBones` 多骨，取非空骨）从烘焙模型取 `GeoBone.getModelPosition()` 求平均 → `orbitToBone`；无骨/未烘焙保持当前视角。
  - `DesignDeskScreen.cycleTagLabel`：切换标签后调用 `vehicleViewport.focusTag(selectedBase(), currentTag())`。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：① 鼠标向左拖拽模型顺时针旋转、竖直方向对应用户预期；② 在配件区《→》切换标签（如 车轮→引擎→悬挂）时，视角轨道旋转到对应配件骨骼朝向镜头（模型不位移）。

### 修正⑥（同一天）：轨道旋转总是转到车顶 → 骨骼位置空间不一致 + pitch 符号

**问题（用户反馈）**：切换标签后视角**不论如何都旋转到车顶**，未对准对应骨骼。

**根因（两处）**：
1. **骨骼位置空间不一致**：`GeoBone.getModelPosition()` 返回的位置与 bbox（烘焙 cube 顶点、block 单位）不在同一坐标系，导致所有骨骼的 Y 相对 bbox 中心都偏大 → 一律朝上 → 车顶。
2. **pitch 符号**：渲染变换 `scale(zoom,-zoom,zoom)` 在旋转之后取反 Y，屏幕 Y = `-zoom·y2`，因此骨骼在中心上方时需 `rotX = atan2(-dy, r)`（原为 `+dy`）。

**修复**：
- `VehicleViewport.focusTag`：改用 `boneCentroid(bone)`——按骨骼自身 cube 顶点（含子骨）求 **AABB 中心**，与 bbox 同一烘焙空间，位置一致。
- `GuiViewport.orbitToBone`：`rotX = atan2(-dy, r)`（Y 取反修正 pitch 方向）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：切换标签应旋转到各自骨骼朝向镜头（车轮→轮组、引擎→引擎位、炮塔→炮塔），不再固定转到车顶。若个别标签仍偏，可能需针对该骨骼做偏移调整。

### 修正⑦（同一天）：车轮聚焦取首个轮胎骨 + 无仰角钳制 + 旋转平滑过渡

**需求（用户反馈）**：① 车轮聚焦改为**底盘 data 文件中出现的第一个轮胎骨骼**为旋转目标（非平均）；② 旋转**不能有仰角**——摄像头不应转到车下面；③ 旋转要有**平滑过渡**过程。

**改动**：
- **首个轮胎骨**（`VehicleViewport.focusTag`）：去掉多骨平均，改为单目标——`def.bone()` 单骨优先，否则取 `def.wheelBones()` 中**第一个非空值**（map 顺序随 JSON 文件顺序，即 data 文件中首个轮胎骨）。
- **无仰角钳制**（`GuiViewport`）：新增 `MIN_PITCH=0`/`MAX_PITCH=89`，`clampPitch` 改钳制 `[0,89]`——`orbitToBone` 的目标 pitch 与 `mouseDragged` 的实时 pitch 都不再低于水平面（不会转到车下）。
- **平滑旋转**（`GuiViewport`）：新增 `targetRotY/targetRotX/targetPanX/targetPanY` + `animating` 标志 + `tickAnimation()`——每渲染帧以指数因子 `ANIM_SMOOTH=0.12` 向目标插值（`Mth.rotLerp` 处理角度回绕，pan 线性趋近），接近目标后锁定；`mouseDragged` 手动拖拽取消动画；`resetCamera` 取消动画。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：切标签时视角**平滑**转到骨骼（不再瞬跳）；车轮聚焦到首个轮胎骨；相机不会转到车底（pitch ≥ 0）；拖拽也不能把相机拉到车下。

### 修正⑧（同一天）：俯仰钳制方向反转 + 默认视角改车左前上方 + 无骨标签回默认

**需求（用户反馈）**：① 俯仰钳制**处理反了**——现在没有俯角（相机应在车上方俯视，禁止的是仰角/转到车下）；② 当前默认视角是"车右后下方"，应改为"**车左前上方**"；③ 切到**找不到骨骼**的标签时视角旋转回默认角度。

**改动**（`GuiViewport`）：
- **钳制反转**：`MIN_PITCH` 0→**-89**、`MAX_PITCH` 89→**0**——`clampPitch` 现钳制 `[-89, 0]`：负 pitch 为车上方俯视（俯角，正常），正 pitch 为车下方仰视（禁止），拖拽与 `orbitToBone` 目标均受此约束。
- **默认视角**：`DEFAULT_ROTX` 15→**-15**（由车下方改为车上方）、`DEFAULT_ROTY` 35→**215**（右后→左前，绕 Y 转 180°），初始字段改用常量；新增 `orbitToDefault()` 平滑回默认视角。
- **无骨标签**（`VehicleViewport.focusTag`）：`targetName == null` 时调用 `orbitToDefault()`（此前是保持当前视角）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：默认视角为车左前上方俯视；相机/拖拽不会到车下方（保留俯角、禁仰角）；切到无骨骼标签（如 `car engine`/`suspension`）时视角平滑回默认角度。

### 2026-09-02 — 信息区改为 8 行详细属性

**需求（用户）**：文字信息区按给定格式展示 8 行——底盘、引擎（含燃料）、极速、0-100 加速、重量、可靠性、生命值、跨越高度。

**格式**（`DesignDeskScreen.buildSummaryLines`）：
- 底盘：`M12 疣猪号 底盘`
- 引擎：`{引擎名} {燃料} 引擎`（无引擎时仅"无"）
- 极速：`极速 120km/h`（引擎不定极速时仍"机密"）
- 0-100：`0-100km/h 5s`（不可达时 `-`）
- 重量：`重量 2345kg`
- 可靠性：`可靠性 50%`
- 生命值：`生命值 100`
- 跨越高度：`跨越高度 2格`

**实现**：
- 新增 `timeToSpeedKmh(phases, targetKmh)`：按引擎加速曲线分段平均加速度积分（km/h 速度、m/s² 加速度，÷3.6 换算），返回 0-100 秒数或 -1（不可达）。
- 引擎行追加燃料：`haloomnimotive.fuel.{fuel}` 本地化（gasoline→汽油 / diesel→柴油 / electric→电动）。
- 新增翻译键：`design.accel`（0-100km/h）、`design.health`（生命值）、`design.climb`（跨越高度）、`design.unit_block`（格）、`fuel.*`；单位 km/h/kg/%/s 直接硬编码。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：信息区 8 行按格式显示；选装 carengine_v8 时 0-100 ≈ 5s；燃料显示"汽油"；生命值/跨越高度正确。

### 修正（同一天）：跨越高度未知时显示"机密"

**需求（用户）**：跨越高度未定义（未装轮胎等）时应显示"机密"，而非默认值。

**背景**：`PackManager.resolve` 在无轮胎时会把 `overcomingHeights` 回退为 `2.0`（原 `STEP_HEIGHT`），光看解析值无法判断是否真实定义。

**实现**（`DesignDeskScreen.buildSummaryLines`）：跨越高度行改为检查 `resolved.equippedParts()` 中是否存在定义 `overcomingHeights() > 0` 的已装配配件（即轮胎）；无则显示"跨越高度 机密"（不带"格"单位），有则显示 `跨越高度 X格`。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：车轮标签为空时显示"跨越高度 机密"；装轮胎后显示"跨越高度 2格"。

### 2026-09-02 — 信息区黄色缺失提示 + 生成按钮移配件区上方且不可生成时隐藏

**需求（用户）**：① 文字区**最后一行用黄色**显示缺失必要配件（如"缺失必要配件：引擎"）；② 生成设计按钮放在**配件类型正上方**；③ **可以生成设计前按钮隐藏**。

**改动**（`DesignDeskScreen`）：
- **黄色缺失行**：`missingRequiredText()`——遍历 `selection`，收集 `nonessential=false` 且未选（空串）的标签本地化名，以顿号连接；`drawInfoArea` 在摘要 8 行后追加该行（`TEXT_YELLOW=0xFFFFFF55`），无缺失则不显示。新增翻译键 `design.missing`（"缺失必要配件："/"Missing required part: "）。
- **生成按钮移位**：`drawGenerateButton` 改为以 `PARTS_CENTER_X` 居中、`GEN_Y=88`（配件区 y[97,128) 正上方），移除旧的 `INFO_CENTER_X`。
- **禁用隐藏**：`generateEnabled()` 为假（缺配件/冲突/无空白蓝图/非创造）时**不绘制也不注册按钮**（不再灰显）；删除 `need_blank` tooltip 与 `hoverGenerate`、`TEXT_GREY` 常量。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：未选引擎时文字区最后显示黄色"缺失必要配件：引擎"；生成按钮在配件区上方；设计不完整/无空白蓝图时按钮不出现，完整且有空白蓝图/创造时出现。

### 2026-09-02 — 手持蓝图才能打开设计台 + 读取已写蓝图设计

**需求（用户）**：① 玩家**手持蓝图**才能打开设计台 GUI；② 手持的是**已写蓝图**时读取其设计到设计台；③ 未手持蓝图时物品栏上方提示"**需要蓝图**"（不打开 GUI）。

**改动**：
- **方块交互**（`DesignDeskBlock.useWithoutItem`）：服务端检查主/副手持物是否为 `blue_print`——是则 `player.openMenu`；否则 `PacketDistributor.sendToPlayer` 发送 `DesignDeskHintPayload` 并消耗交互（不打开）。
- **新 payload** `DesignDeskHintPayload`（server→client，`design_desk_hint`）：客户端 `mc.gui.setOverlayMessage("haloomnimotive.design.need_blueprint")` 物品栏上方提示；`HaloOmniMotive.registerPayloads` 注册 `playToClient`。
- **读取蓝图设计**（`DesignDeskScreen.loadBlueprintDesign`）：`init()` 首次打开时（`blueprintLoaded` 标志防 resize 重复加载）读手持蓝图——空白蓝图则空设计；已写蓝图则按 `{vehicle, parts}` 切换物理类型→底盘→按 partType+id 匹配 tag 填入 `selection`，`markDataDirty` + `vehicleViewport.updateParts`。
- **翻译键**：`haloomnimotive.design.need_blueprint` → "需要蓝图"/"Need a blueprint"。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：空手右键设计台 → 物品栏上方"需要蓝图"且不打开；手持空白蓝图右键 → 打开空设计；手持已写蓝图右键 → 打开并载入该蓝图的设计（底盘+改装）。

### 修正（同一天）：占位符方块绕过蓝图检查 + 生成覆写手持蓝图 + 黄色提示换行

**需求（用户反馈）**：① 空手互动**占位符方块**仍能打开 GUI；② 生成设计应**覆写玩家手上的蓝图**而非新建；③ 黄色缺失提示需**自动换行**。

**改动**：
- **占位符转发**（`CollisionFillerBlock` → `MultiBlockHorizontalBlock`）：填充方块不再直接 `openMenu`（绕过蓝图检查），改为 `machine.useMachine(...)`——新增 `MultiBlockHorizontalBlock.useMachine` public 包装（`protected useWithoutItem` 跨包兄弟类实例不可直接调用），委托主方块的 `useWithoutItem`，蓝图检查对任意格点击生效。
- **生成覆写手持蓝图**（`GenerateBlueprintPayload`）：删除"消耗空白蓝图 + 发放新蓝图"（含 `giveWritten`/`ItemEntity`），改为直接对玩家主手（否则副手）的蓝图 `BlueprintItem.bindDesign(held, ...)` 原地覆写。
- **黄色提示换行**（`DesignDeskScreen.drawInfoArea`）：缺失必要配件行用 `wrap()` 按列宽自动换行（重新补回丢失的 `wrap` 方法）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：空手点占位符方块也提示"需要蓝图"；生成设计后手持蓝图被覆写（含已写蓝图重新生成场景）；缺失配件较多时黄色提示多行显示。

### 2026-09-02 — 创造标签页（图标车钥匙、模组名标题）

**需求（用户）**：创建创造标签页，图标用车钥匙，标题为模组名字；本地化中文名"光环全向驱动"。

**实现**（`HaloOmniMotive`）：
- 新增 `CREATIVE_TABS` DeferredRegister（`Registries.CREATIVE_MODE_TAB`）+ `CREATIVE_TAB`：标题 `itemGroup.haloomnimotive`、图标 `CAR_KEY`、内容含车钥匙 / 蓝图 / 设计台方块 / 车床方块（无物品的填充方块不入）。
- 构造器注册 `CREATIVE_TABS`。
- 本地化：`itemGroup.haloomnimotive` → zh `光环全向驱动` / en `Halo OmniMotive`。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：创造模式物品栏出现"光环全向驱动"标签页（中文客户端），图标为车钥匙，内含车钥匙/蓝图/设计台/车床。

### 2026-09-02 — M12 乘客座位功能（数据驱动多座乘车）

**需求（用户）**：实现 m12 data（`m12.json`）中新增的 `passenger` 乘客座位数组；并把代码同步到相关 docs。

**数据**（`packs/default_vehicle/data/base/m12.json`）：
- 新增 `passenger` 座位数组：① 司机座 `position [0.5,0.9,0]` + `"is driver":true`（首位上车者坐此座 = 操控者）；② 副驾 `[-0.5,0.9,0]`；③ 尾部座位 `[0,0.9,-1]`（`incompatible:["vertical turret","extra seats"]`，装炮塔/额外座位时该座失效）。
- **修正尾部多余逗号**：座位数组最后一个对象后有 `},` 尾逗号（非法 JSON），Gson 严格解析会抛错导致整个 m12 base 加载失败（车变占位符）——已删除。

**代码**：
- 新增 `pack/model/SeatDef.java`（记录：本地 x/y/z 偏移 + `is driver` + `incompatible` 标签列表；`DRIVER_DEFAULT` 为无 `passenger` 数据底盘的旧单驾驶座回退）。
- `BaseVehicleData` 增加 `List<SeatDef> seats` 字段（无数据为空列表）。
- `PackManager.parseBaseFile` 解析 `passenger` 数组并入 `BaseVehicleData`。
- `VehicleWheelEntity`：
  - 移除写死的单驾驶座（`cabinSeatHeight()`、固定 `Vec3(0.5,0.9,0)`）与"仅空车 1 人可上"。
  - `availableSeats()`：按底盘 `seats` 过滤——座位的 `incompatible` 命中已装配配件 tag 则该座失效（equippedTags 取 `ResolvedVehicle.equippedParts()` 各配件 `tag()`）；空/缺省回退单驾驶座。
  - `canAddPassenger`：`hasPhysics && instanceof Player && hasFreeSeat()`（座位容量内）。
  - `interact`：上车条件由 `getPassengers().isEmpty()` 改为 `hasFreeSeat()`——空车首人坐司机座（index 0 = 操控者），后续骑手依次坐后续座位。
  - `getPassengerAttachmentPoint`：按 `getPassengers().indexOf(entity)` 落座到对应座位（与 MC 1.21.1 原版 `getDefaultPassengerAttachmentPoint` 的 indexOf 座位分配一致）。
  - 司机离座后乘客**不自动接管**——座位按乘客身份绑定（SEATS 映射，非列表索引），剩余乘客保持原位（该行为随后修正为"按 X 换座"，见下方修正条目）。
  - Shift 下车屏蔽保持全员——司机防误下，乘客同样只能经长按 J 下车（用户选择）。
- `HaloOmniMotiveClient`：抽出 `updateDismountHold(mc)`；`onClientTick` 的非司机乘客分支也调用它——乘客长按 J 也能下车（HUD/跟随镜头仍仅司机可见）。

**docs 同步**：`m12datasample.md`（base 数据规范补 `passenger` 段含注释）、`design.md` §4（base 字段补 `passenger` 说明）、`architecture.md` §4.2（base 文件树补"座位(passenger)"）、本 devlog。另把修正后的 `m12.json` 同步到 `run/config` 的包副本（否则运行期旧磁盘副本覆盖新数据）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：① `/haloomi test` 空车右键 = 司机（驾驶位 0.5,0.9,0）；② 第二/三玩家右键上车分别坐副驾/尾部座（位置正确、随车转向）；③ 乘客长按 J 3 秒下车；④ 司机长按 J 下车后剩余乘客保持原座（不自动接管）；⑤ 载满 3 人时他人无法再上车；⑥ （未来）装 vertical turret/extra seats 配件后尾部座自动失效。

### 修正（同一天）：取消自动接管 + X 键换座位

**需求（用户反馈）**：① **不应有自动接管**——司机离座后剩余乘客保持原位，不顶替司机座/获得操控；② 玩家按 **X** 可换座位到**空闲座位**。

**改动**（`VehicleWheelEntity`）：
- **座位改按乘客身份绑定**，不再按乘客列表索引：新增同步字段 `SEATS`（`EntityDataAccessor<CompoundTag>`，可用座位索引 → 乘客 UUID，服务端权威、自动同步客户端）。
  - `addPassenger`（服务端）：新骑手绑定到最低空闲座位（空车首位 = 司机座）。
  - `removePassenger`（服务端）：下车时清除该骑手座位绑定（残留绑定按"无匹配乘客"视为空闲，自愈）。
  - `seatIndexOf` / `passengerAt` / `firstFreeSeat` / `setSeatBinding` / `clearSeatBinding` 座位映射辅助。
- `getPassengerAttachmentPoint` 改按骑手绑定座位取位置（不再 `indexOf`）——司机离座后乘客列表被原版压缩，但绑定保留 → 乘客**不**前移、**不**接管。
- `getControllingPassenger` 改返回**坐在司机座**的骑手（按座位定义 `driver()` 找）；司机座无人时返回 null → 无人驾驶（乘客不自动接管）。
- 新增 `switchToNextFreeSeat(rider)`（服务端，X 键）：从当前座位向后循环找下一个空闲座位换座（司机座空闲时乘客可换入 = 主动接管驾驶；司机换到乘客座则交权）。无其他空闲座位则不动。
- 新 payload `network/SwitchSeatPayload`（playToServer，`switch_seat`，`HaloOmniMotive.registerPayloads` 注册）；客户端新增键位 `key.haloomnimotive.switch_seat`（X，`HaloOmniMotiveClient` 注册 + `onClientTick` `consumeClick` 发送，司机/乘客皆可）。本地化：zh `换座位（X）` / en `Switch Seat (X)`。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：① 司机长按 J 下车后，剩余乘客**保持原座**且车辆无人驾驶（不自动接管）；② 乘客按 X → 换到下一个空闲座位；司机座空闲时乘客按 X 可坐进驾驶座并接管；③ 满座时按 X 无效；④ 两人同乘时 A 下车不影响 B 位置；⑤ 空车首位上车仍是司机。

### 补充（同一天）：司机按 X 也可换座 + 座位绑定服务端自愈

**需求（用户）**：司机按 X 也应该能切换座位。

**说明**：X 换座对司机/乘客本就生效——客户端 `onClientTick` 的 X 处理在司机/乘客分支之前（`HaloOmniMotiveClient`），服务端 `switchToNextFreeSeat` 对任何骑手生效（`VehicleWheelEntity`）。司机按 X 会换到下一个空闲座位（离开驾驶座即交权）；再按可循环回驾驶座。

**健壮性补充**：新增 `reconcileSeatBindings()`（服务端每 tick）——把 SEATS 映射与乘客表对齐：清除无匹配乘客的残留绑定、给无绑定骑手补绑最低空闲座。修复"载具带骑手重载/绑定丢失"后司机无座可驾、X 失效的问题（正常流程下为 no-op）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：司机在车上按 X 也会换到空闲座位（含换回驾驶座）。

### 2026-09-02 — 座位 Prerequisites + yaw min/max（视线钳制）+ data 键全小写

**需求（用户）**：① 实现 `Prerequisites`（前置条件）功能；② 实现 `yaw max/min`（其中 max < min 表示"后半圈"反向区间）；③ 统一 data 文件元素命名——**不应出现大写**。

**数据**（`m12.json` passenger 数组新增第 4 个座位）：
- `prerequisites:["rear bumper"]`——该座（尾部搭车位 `[0,0,-3]`）**必须装配后保险杠才可用**。
- `"yaw min":90, "yaw max":-90`——骑手视线钳在车尾方向的后半圈内（可转头但不能看穿车头方向）；max<min 表示区间反向经 ±180，即只允许"后半圈"。

**代码**：
- `SeatDef` 扩展 `prerequisites`（List<String>）+ `yawMin`/`yawMax`（Double，可空）；新增 `hasYawRange()`、`allowsYaw()`、`clampYaw()`——`yawMin<=yawMax` 为普通闭区间，`yawMax<yawMin` 为反向弧（经 ±180 seam，钳到更近边界）。
- `PackManager`：`passenger` 解析补 `prerequisites`、`yaw min`、`yaw max`。
- `VehicleWheelEntity`：
  - `availableSeats` 过滤加**前置条件**：座位可用需 `incompatible` 未命中 **且** `prerequisites` 全部装配。
  - 抽出 `riderSeat(rider)`；新增 `seatRestrictsYaw`/`clampRiderYaw` 公开方法。
  - 服务端每 tick `clampRiderYaws()`：把受约束座位骑手的 `yRot` 钳进区间（远端玩家看到一致朝向）。
  - 客户端 `HaloOmniMotiveClient`：非司机乘客若座位限制 yaw，`onClientTick` 里钳制本地视线（两端一致，无对抗）。
- **键名统一全小写**（数据 + 解析 + 规格文档）：`Engine efficiency`→`engine efficiency`、`Maximum lateral g`→`maximum lateral g`、`Overcoming heights`→`overcoming heights`、`Acceleration phase`→`acceleration phase`。包数据（9 个文件）已改并同步 `run/config` 副本；`design.md` §1 命名表新增"内容包数据键全小写"约定。历史 devlog 条目仍保留旧名（记录当时的实现）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：① 无后保险杠时尾部搭车位不载人（载客上限 3），设计/装配含 `rear bumper` 后可上第 4 人；② 尾部搭车位骑手视线钳在后半圈（`yaw min:90 / yaw max:-90`，可朝车尾转头但不能看穿车头）；③ 引擎/轮胎属性不受键名小写影响（极速/抓地/爬坡同前）。

### 2026-09-02 — Advanced first-person（第一人称绑车 + 随车倾斜）

**需求（用户）**：第一人称应"不再是自己视角"，而是把镜头绑到载具的对应位置并**随载具倾斜**。按座位配置：驾驶位绑定到 `base` 骨偏移 `[0.5, 1.5, 0.3]`；仅用事件实现（不加 Mixin）。

**数据**（`m12.json` 司机座新增）：
```json
"is driver":true,
"use advanced first-person":true,
"advanced first-person offset":{"position":[0.5, 1.5, 0.3], "bone":"base"}
```
- `use advanced first-person`（bool，可选）：该座开启 advanced first-person。
- `advanced first-person offset`：`position` 为该座第一人称镜头相对指定骨（本例 `base` 根骨，pivot 在载具原点）的本地偏移（格），`bone` 标记参照骨。

**代码**：
- `SeatDef` 增加 `advancedFirstPerson` + `cameraOffset`（`@Nullable Vec3`，来自 `advanced first-person offset.position`），`hasAdvancedFirstPerson()`；保留 yaw 钳制辅助方法。
- `PackManager` 解析 `use advanced first-person` 与 `advanced first-person offset.position`。
- `VehicleWheelEntity`：新增 `firstPersonCameraAnchor(rider)`——把座位相机偏移按载具 yaw 转到世界（与座位同局部系），返回锚点世界坐标（座未启用 → null）。
- `HaloOmniMotiveClient`：
  - `applyFirstPersonAnchor(vehicle, mc)`（`onClientTick` 司机/乘客两分支都调）：第一人称且座位启用时，把本地玩家脚位钉到"锚点 − 眼高"并同步 `xo/yo/zo`（避免 partial-tick 在座位与锚点间插值抖动）→ 原版 `Camera.setup` 据此把第一人称眼位放在车体锚点（第三人称不动，身体仍在座位）。
  - `onComputeCameraAngles`：第一人称骑手（司机/乘客）随车体倾斜——`FP_TILT_PITCH`（默认 -1，车头上扬 → 视线朝上）+ `FP_TILT_ROLL`（默认 +1，侧倾 → 镜头侧滚）乘载具 `getPitch/getRoll` 加到相机 pitch/roll；司机损伤 kick 逻辑保留（仅司机）。
  - 注：M12 司机座锚点 [0.5,1.5,0.3] 中 z=0.3 相对 base 为前向偏移，x=+0.5 落在模型左侧（驾驶侧，与座位一致）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：① 司机第一人称：视野锚在车体 FP offset（`m12.json` 现为 [0.3,2.0,0.3]），转弯/起伏时镜头随车体俯仰滚转倾斜；② 副驾/后排座位（未启用 advanced）第一人称不受影响（仅随车倾斜）；③ 若倾斜方向反了：翻转 `HaloOmniMotiveClient.FP_TILT_PITCH` / `FP_TILT_ROLL` 符号。

### 2026-09-02 — Advanced third-person（第三人称背面追尾相机：anchor 旋转中心 + distance 距离）

**需求（用户）**：第三人称也要 advanced 相机——**以 anchor 为锚点作为旋转中心，distance 为旋转中心到相机的距离，只影响第三人称背面视角**。

**数据**（`m12.json` 司机座追加）：
```json
"advanced third-person":true,
"advanced third-person offset":{"anchor":[0, 2, 0], "distance":4, "bone":"base"}
```
（司机座 FP offset 亦改为 `[0.3, 2.0, 0.3]`。）

**实现思路（无 Mixin）**：MC 的第三人称背面（detached back）相机**本来就以"本地角色眼睛"为旋转中心**、沿视线向后退 `zoom` 格。因此把 anchor 落成角色的眼睛位置即实现"anchor 旋转中心 + distance 距离"：
- `SeatDef` 增加 `advancedThirdPerson` + `thirdPersonAnchor`（`advanced third-person offset.anchor` 局部点）+ `thirdPersonDistance`（`distance`，缺省 4）；`hasAdvancedThirdPerson()`。
- `PackManager` 解析 `advanced third-person` / `advanced third-person offset`。
- `VehicleWheelEntity`：`thirdPersonCameraAnchor(rider)`（anchor 局部→世界，随载具 yaw 旋转）、`thirdPersonCameraDistance(rider)`（未启用返回 -1）。
- `HaloOmniMotiveClient`：
  - `applyAdvancedCameraAnchor`（原 `applyFirstPersonAnchor` 泛化）：`FIRST_PERSON` 用 FP offset；`THIRD_PERSON_BACK` 用 TP anchor——把本地角色脚位设为"anchor−眼高"（每次 tick 后、渲染前），anchor 即成为背面相机的旋转中心；**第三人称正面/镜像不受影响**。
  - 新增 `onDetachedCameraDistance`（`CalculateDetachedCameraDistanceEvent`）：`THIRD_PERSON_BACK` 且座位启用 advanced third-person 时，把退后距离设为 `distance`（除以实体缩放系数以抵消其倍率）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：① 司机第三人称背面视角绕车体 anchor [0,2,0] 转动、相机距中心 4 格；转向时相机跟着车转；② 第三人称正面视角与副驾/后排第三人称不受影响；③ 若角色在车内的观感位置不对（anchor 是旋转中心=角色眼睛），调 `anchor`（如 [0.5, 2.6, 0] 对准座位眼位）。

### 修正（同一天）：advanced third-person 改用 Camera Mixin + 镜头随车倾斜

**需求（用户）**：走 Mixin；第三视角（追尾）也应**随车体倾斜**。上一条"移角色到 anchor + detached 距离事件"的实现作废（它会让角色离开座位）。

**改动**：
- **Mixin 基建**：`build.gradle` 加 `compileOnly org.spongepowered:mixin:0.8.7`（仅编译注解，**不加 annotationProcessor**——NeoForge dev/运行时都 Mojmap，无需 refmap，其 AP 只认 MCP/notch 映射会报错）；`src/main/templates/META-INF/neoforge.mods.toml` 取消注释 `[[mixins]] config="${mod_id}.mixins.json"`；新增资源 `haloomnimotive.mixins.json`（`package com.cmhh.haloomnimotive.mixin`，`client:["CameraMixin"]`，无 refmap）。
- 新增 `mixin/CameraMixin.java`：`@Mixin(Camera.class)`，对 `setup` **TAIL** 注入——仅当 `detached && !thirdPersonReverse`（第三人称背面）、相机实体是本地玩家且骑着启用 advanced third-person 的 vehicle 座位时：
  1. 读取 MC 已定的 yaw/pitch/roll（含 ComputeCameraAngles 事件/kick 结果）；
  2. 随车倾斜：`pitch += TP_TILT_PITCH × getPitch`（默认 -1，车头上扬→镜头朝上）、`roll += TP_TILT_ROLL × getRoll`（默认 +1，侧倾→镜头侧滚）——**视角随载具倾斜**；
  3. `setRotation` 后 `setPosition(anchor 世界点)` 再 `move(-distance)`——相机位于"以 anchor 为旋转中心、距 distance 格"并看向 anchor 方向（anchor 居中）；角色**保持坐原座位**。
- **客户端回退**（`HaloOmniMotiveClient`）：删除 TP 的"移角色眼位到 anchor"与 `onDetachedCameraDistance` 事件——第三人称交给 Mixin；`applyAdvancedCameraAnchor` 还原为仅第一人称（仍无 Mixin，移本地角色眼位到 FP offset）。第一人称倾斜不变（`onComputeCameraAngles` 事件）。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**（Camera.setup/字段按 21.1.x Mojmap 名匹配；若运行期 `InvalidInjectionException` 或签名不匹配会响亮报错便于排查）。**待游戏内验证**：① 司机第三人称背面 = 相机绕 anchor [0,2,0]、距离 4 格，转向/起伏/过弯时镜头随车俯仰滚转倾斜；角色仍坐在驾驶位；② 第三人称正面/其它座位不受影响；③ 倾斜方向反了就翻 `CameraMixin.TP_TILT_PITCH`/`TP_TILT_ROLL`（与第一人称 `FP_TILT_*` 同步）；④ 若想让角色更居中，把 `anchor` 调近座位眼位（如 [0.5,2.6,0]）。

### 修正（同一天）：第三人称追尾相机视角抽搐

**反馈（用户）**：视角抽搐（抖动）。

**根因**：mixin 每帧用载具**每 tick 的离散位置/朝向**重放锚点——两次 tick 之间锚点不动，而车模/角色按 partialTick 平滑插值，相机固定、车在动 → 每 tick 一跳 = 抽搐。

**修复**（`VehicleWheelEntity.thirdPersonCameraAnchor`）：改为用渲染 partialTick 对载具位置/yaw 插值——`px = lerp(partial, xo, getX())`（xo/yo/zo 由 `ClientLevel.tickNonPassenger/tickPassenger` 每 tick 前 `setOldPosAndRot` 维护）、`yaw = rotLerp(partial, yRotO, getYRot())`，锚点随插值后的车体连续移动；mixin 调用传 `partialTick`。第一人称锚点走角色自身 xo→x 平滑，不受影响。

**验证**：`./gradlew.bat build` → **BUILD SUCCESSFUL**。**待游戏内验证**：第三人称追尾视角随车体连续（不再 20Hz 抽搐）。

### 2026-09-02 — 新增 docs/GUIDE.md 新手全面指南

**需求（用户）**：在 docs 中产出一份全面指导，让新手能详细了解项目任何部分。

**内容**（`docs/GUIDE.md`）：技术栈与 NeoForge 概念（够用版）→ 目录逐层讲解（Java 包/资源/内置内容包）→ 主数据流（JSON→PackManager→ResolvedVehicle→设计台/车床/车钥匙/实体驾驶）→ 底盘/配件/座位 JSON 字段速查与命名铁律 → `VehicleWheelEntity` 内部（外观/同步/骑乘座位/物理/客户端视觉）→ 方块与 GUI（多格结构、设计台、车床）→ 命令/网络 payload/键位与 HUD → 常见修改速查（加车/调手感/改座位相机）→ 文档地图 → 构建运行 → 术语表。已接入 `docs/README.md` 导航（建议阅读顺序第 1 位）。

**验证**：纯文档，无需构建。

### 2026-09-16 — 动力总成：引擎扭矩曲线 / 变速箱 / 涡轮增压器（并全面更新文档）

> 承接上文（09-02）之后的开发未逐条记录，本条补记**动力总成**这一大块，以及同期的武器数据扩展与 HUD 改动。

**需求（用户）**：把"引擎"从一个速度-加速度查表升级为拟真的**转速 + 挡位**系统；随后追加要求：涡轮拆成独立配件、`wheel radius` 从变速箱移到轮胎、换挡转速不写死而由引擎自动推导。

**改动 — 数据模型（新增 `pack/model/`）**：
- `TorqueNode(rpm, torque)` / `EngineCurve(idleRpm, redline, torque)`：引擎扭矩曲线（N·m），支持 `torqueAt(rpm)` 插值与 `powerPeakRpm()`（功率峰值 = `argmax(T×rpm)`）。
- `Gearbox(gears, finalDrive, reverseRatio, shiftTimeTicks)`：只含齿比与换挡时间。**不含** `wheel radius`（轮胎属性）与 `shift up`（推导值）。
- `TurboSpec(boostGain, spinUpRpm, fullBoostRpm, lagSeconds)`：增压目标曲线 + 一阶滞后。
- **`Powertrain`（纯数学、无 MC 依赖）**：组合上面三者 + 轮胎半径 + 底盘传动效率。**是类而非 record**——它缓存推导值（`shiftUp`、每挡换挡车速表、正/倒挡极速），`gearFor()` 每 tick 都要走那张表，不能每 tick 重扫扭矩曲线。`equals`/`hashCode` 按值实现，供实体判断"动力总成是否变了"。

**改动 — 物理（`VehicleWheelEntity`）**：
- 换挡：`updateGear()` 每 tick 用**车速的纯函数**选挡（`shiftSpeed[g]` 表），不做滞回——挡位直接决定驱动力，存成状态会在客户端预测与服务端之间分叉；换挡期间推力降到 35%（`SHIFT_TORQUE_SCALE`）。
- 推力：W 分支改走 `powertrain.driveAccel()`（有变速箱）或旧的 `getAcceleration()`（回退）；**动力总成不再走 `massScaled`**，因为它给的是诚实的 `F/m`。
- 倒挡：**只有"倒车加速"这一支走齿比**，W（刹停）与滑行仍是常量；倒挡极速由 `reverse ratio` 在红线处推导，取代旧的 `maxSpeed/6`；`rebuildVelocity` 的封顶**按方向分岔**（否则倒挡会被前进挡极速盖掉，能倒着开 180）。
- **腾空空转**：腾空时 `updatePhysics` 整体被跳过，而转速是从车速推导的——所以空中给油原本毫无反应。现在腾空分支里转速脱离车轮、由油门控制并向红线逼近（一阶滞后），落地切回推导值。它**不参与受力**（腾空物理本就冻结），只喂转速表与涡轮增压。
- 甩尾中挡位不再冻结（按用户要求去掉守卫）；实体会在腾空时清 `shiftTimer`、重新上车时重置挡位/增压。

**改动 — 数据（默认包）**：
- 引擎加 `engine` 块（L6 / V8）；`acceleration phase` **保留**作无变速箱时的回退。`carengine_v8t` 已删除——"涡轮 V8"改为 `carengine_v8` + `turbo_std`。
- 新配件类型 `transmission`（`trans_5sp` / `trans_5sp_od`）与 `turbocharger`（`turbo_std`）；底盘 `m12` 加对应两个槽位与本地化。
- 轮胎加 `wheel radius`（race 0.36 / offroad·sport 0.35 / street·drift 0.34）——**换轮胎现在会改变极速**。
- 武器数据扩展：`magazine size`/`reload time`/`reload amount`（弹匣供弹与自动装填）、`fire mode`（single/automatic）、`explosion`（半径/固定伤害/击退/是否破坏地形）。
- 新物品：`ap_bullet_core`、`ap_bullet`、`fuse`、`rocket`。

**改动 — HUD**：速度表盘复用同一套 57 帧贴图改作**转速表**（映射 `rpm/redline`），中央数字仍是车速；**表针在客户端 tick 里指数逼近**目标帧（`TACH_FRAME_EASE = 0.45`），所以转速断崖式变化时贴图会快速轮播经过中间帧而不是跳帧；挡位改文字数字（R/N 仍用贴图）。

**改动 — 设计台**：极速与 0-100 改用共享的 `Powertrain`（0-100 是无头仿真，含换挡与涡轮迟滞，且计入整车质量），「机密」规则只留给旧曲线路径。

**验证**：`./gradlew build` 通过；**`Powertrain` 等纯数学类脱离游戏编译运行**，实测 12 种引擎×变速箱×轮胎组合的极速（最大 196.3 km/h，全部 ≤200 上限）、起步加速度与 0-100；`./gradlew runClient` 实际启动确认模组加载无异常（此前修掉一处 `@SubscribeEvent` 被插到方法签名与注解之间的崩溃——**这类问题 `build` 抓不到**）。

**已知遗留**：m12 的 `engine efficiency` 仍是 `1`（建议 0.85~0.90，只影响加速不影响极速）；改换挡策略后 0-100 明显变快（L6 9.55→8.80 s、V8 7.55→6.40 s），**驾驶手感仍需游戏内验证**。

### 2026-09-16 — 文档全面更新

**改动**：新增 `docs/powertrain.md`（动力总成的现实原理 + 数据规范 + 代码改法 + 标定表 + 实测数值）；`attachmentsdatasample.md` 补引擎/变速箱/涡轮/轮胎半径的逐字段注释与「动力总成填写检查清单」；`m12datasample.md` 补两个新槽位；`new-physics.md` §1/§3/§7 标注引擎曲线已降级为回退路径、`engine efficiency` 语义变更、倒挡改由齿比推导；`README.md` 补全文档导航（原先漏了 5 篇）并加「按任务查」表；`overview.md` 重写当前状态与代码结构树；`architecture.md` 修正内置包资产位置（已改为随包放在 `<pack>/assets/`）、标记已实现项；`design.md` 更新实际包结构、物理属性按类型清单、数据键示例；`roadmap.md` / `content.md` 同步实际进度并列出待补项。

### 2026-09-16 — 文档复核时发现并修掉的两处数据问题

**1. `m12.json` 的 `extra seats` 不兼容列表写错了标签（已修）。**
`incompatible` 里的字符串是**配件的 tag**。电子设备类配件的 tag 是 `electronic devices`（与底盘槽位键一致），但 m12 里写的是 `balanced electronic devices`——这个字符串**永远匹配不上任何配件**，于是"额外座位"与"电子设备"实际上可以同时装配，而设计意图（与文档）是互斥的。已改为 `electronic devices`（`docs/m12datasample.md` 里本来就是对的，是数据写错了）。

**2. `docs` 里教的是座位相机的**旧字段名** `use advanced first-person`（已更新）。**
解析器现在读 `advanced first-person`，并把旧名 `use advanced first-person` **保留为兼容回退**（`PackManager` 座位解析处有注释）。也就是说旧写法仍然生效，只是不该继续教它。已在 `m12datasample.md` / `design.md` / `GUIDE.md` 改为新名并注明旧名兼容；`devlog.md` 里的历史记录保持原样不动。

**3. `PackManager.BUNDLED_PACK_FILES` 兜底白名单已删除。**
它是内置包同步的"最后手段"：`ensureBundledPacksOnDisk` 正常情况下**枚举包目录**（新文件自动同步、无需维护名单），只有当类加载器列不出目录项时才回退到这份写死的文件清单。问题在于它**注定腐烂**——每加一批内容都得回来补名单，而实际上已经烂了两处：① `carengine_L6.json` 大小写写错（实际是 `carengine_l6.json`），`readClasspath` 取不到会**静默跳过**；② 后来新增的 `transmission/*`、`turbocharger/*`、`turret/*`、其余轮胎、全部新增 `lang/part/*`、`pack.mcmeta` 等**一个都没收录**。更糟的是它**只在文件不存在时才拷贝**（不会覆盖改动过的文件），且一旦生效、名单又是旧的，同步出来的包会**缺文件却只在日志里写一句"synced N files"**，看起来一切正常。

已按"宁可响亮失败，也不要悄悄同步半个包"的原则删除：白名单常量、`copyWhitelist`、以及只被它使用的 `readClasspath` 一并移除；枚举失败时改为**记一条明确的 ERROR 日志**并提示手动拷贝 `src/main/resources/packs/<包名>/`。

**验证**：删掉 `run/config/haloomnimotive/packs/default_vehicle/` 后实跑 `runClient` → 日志 `synced 73 new file(s)`，磁盘上恰好 73 个文件（与源目录 73 个一致）、10 个配件类型目录齐全；二次同步为 0（幂等）；无任何 ERROR，无崩溃报告。

### 2026-09-16 — 变速箱从 2 款 5 速改为 4 / 6 / 8 / 12 速四款

**需求（用户）**：删掉 5 档变速箱，添加 4 / 6 / 8 / 12 档。

**改动**：删除 `trans_5sp` / `trans_5sp_od`，新增 `trans_4sp` / `trans_6sp` / `trans_8sp` / `trans_12sp`（含配件 JSON、`lang/part` 本地化、配方）。

**设计过程（为什么是这组数值）**：四款箱子**极速相同**（都用 race 胎 0.36 把 `final drive` 标定到 190 km/h），差别只在**加速**、质量与造价——这样"换更高挡数"是纯粹的升级路径，不用在极速上做取舍。挡数越多 → 齿比步长越接近 1（换挡掉转更少）→ 起步/0-100/0-160 单调变好；代价是重量（70→150）与配方。`shift time` 也随挡数下降（6→2 tick），否则换挡的扭矩削减会吃掉多挡的收益（初版没这么做，实测 8/12 速反而比 6 速慢）。

两个约束共同决定了数值上限：
- **极速 ≤ 200 km/h**（已确认的平衡红线）；
- **起步 ≤ 约 0.8 g**：本版没有纵向牵引力模型，1 挡齿比 × `final drive` 顶破这条线就会得到一辆"不打滑就超抓地"的车。8/12 速的 1 挡齿比（3.8 / 3.5）比 6 速（3.9）反而略小，就是因为它们的 `final drive` 更大，总减速比要压住。

**实测**（脱离游戏跑 `Powertrain`，整车 3065kg，race 胎 0.36）：

| 配置 | 极速 | 起步 | 0-100 | 0-160 |
| --- | --- | --- | --- | --- |
| V8 + `trans_4sp` | 190.1 | 0.58 g | 6.90 s | 15.75 s |
| V8 + `trans_6sp` | 190.1 | 0.74 g | 6.35 s | 15.05 s |
| V8 + `trans_8sp` | 190.0 | 0.79 g | 6.30 s | 14.75 s |
| V8 + `trans_12sp` | 190.1 | 0.79 g | **6.20 s** | **14.45 s** |
| V8 + `turbo_std` + `trans_6sp` | 190.1（不变） | 0.74 g | **4.85 s** | **10.95 s** |

全组合校验（2 引擎 × 4 变速箱 × 3 轮胎 = 24 种）：极速最大 190.1 km/h、起步最大 0.79 g，两项都在约束内；倒挡四款都标定在 30.0 km/h。
`final drive` 是调极速的旋钮——想要更高或更低的极速改它即可，不必重排齿比。

**文档同步**：`attachmentsdatasample.md`（变速箱示例换成 `trans_6sp` + 新增四款定位对比表）、`powertrain.md`（§2.2 示例、§5.4 引擎标定表不再列 `final drive`（它属于变速箱）、§8 实测表全部重算）、`content.md`、`GUIDE.md`、`m12datasample.md`。

**过程中的一次失误**：替换 `attachmentsdatasample.md` 的变速箱章节时，用于定位章节末尾的"第二个 `\n}\n`"实际落到了**下一个章节（涡轮）的结尾**，导致整个涡轮章节被删掉。已按原文恢复并用脚本逐字段校验（四个示例块的字段与真实配件文件完全一致）后才提交。教训：用"第 N 次出现"来定位代码/文本块边界很脆弱，应当用括号配对来切。

### 2026-09-16 — 强制进气扩展：双涡轮 / 机械增压（并修掉 `/haloomi test` 的一个静默 bug）

**需求（用户）**：添加双涡轮增压与机械增压。

**改动**：`turbocharger/` 下新增 `turbo_twin` 与 `supercharger`（含本地化与配方）。三者**共用同一个配件标签 `turbocharger`**（一件车只能装一件强制进气），所以底盘槽位不用改；但**槽位的显示名从"涡轮增压器"改成"强制进气"**——否则装机械增压时槽位名是错的。`Powertrain` 本来就只持有一个 `turbo` 字段，所以这次不需要改代码。

**数值设计**（差别就在"什么时候有增压、迟滞多大、峰值多高"）：

| 配件 | `boost` | 起压/满压（红线比例） | `lag` | 质量 |
| --- | --- | --- | --- | --- |
| `turbo_std` | 0.45 | 0.42 / 0.75 | 0.40 s | 35 |
| `turbo_twin` | 0.52 | 0.28 / 0.62 | 0.22 s | 55 |
| `supercharger` | 0.34 | 0.08 / 0.45 | **0.00 s** | 50 |

`lag` 写 0 时 `TurboSpec.step` 直接贴合目标值 = **零迟滞**，这正是机械增压（皮带直驱）与涡轮（等排气吹起来）的本质差别。

**实测**（V8 + `trans_6sp` + race 胎，整车 3120~3175 kg）：

| 配件 | 起步 | 0-100 | 0-160 | 怠速增压 | 升挡后(4100rpm)增压 |
| --- | --- | --- | --- | --- | --- |
| 自然吸气 | 0.742 g | 6.35 s | 15.10 s | 0 | — |
| `turbo_std` | 0.734 g | 4.95 s | 11.10 s | 0.00 | 0.50 |
| `turbo_twin` | 0.729 g | 4.74 s→**4.70 s** | **10.60 s** | 0.00 | **0.90** |
| `supercharger` | 0.731 g | 5.05 s | 11.70 s | **0.09** | **1.00** |

极速三者完全相同（190.1 km/h，强制进气不改红线）。"升挡后增压"这一列就是手感差异：涡轮版超车有"空档"，机械增压随踩随有。机械增压总成绩不是最好（峰值低 + 较重），它买的是**响应**——这个差别 0-100 数字体现不出来。

> 初版把机械增压给到 boost 0.30 / 质量 70，结果它被 `turbo_std` 全面压制（又慢又重）。调成 0.34 / 50 后至少不是纯劣势，剩下的差异交给"零迟滞"这个数字之外的手感。

**顺带修掉一个静默 bug**：`/haloomi test` 的第三个参数一直把配件放进 `parts.put("turbo", ...)`，但**配件类型键是目录名 `turbocharger`**。`resolve` 找不到 `turbo` 这个类型 → 只记一条 `missing attachment` 警告然后**静默不装**。也就是说之前 `/haloomi test <引擎> <变速箱> <涡轮>` 里的涡轮从来没生效过。已改为 `turbocharger`，并加了一条注释说明"键是配件类型（目录名），不是命令参数名"。顺手把测试命令里全部 7 个键与磁盘目录名做了比对，现在全对。

**文档同步**：`attachmentsdatasample.md`（新增"三种强制进气配件的定位"对比表 + 实测表）、`content.md`、`GUIDE.md`、`design.md`、`new-physics.md`。

### 2026-09-16 — 驾驶 HUD 新增增压表（tb0~tb30）

**需求（用户）**：在转速表的同样位置添加增压表（仅当载具有强制进气改装时显示），对应 `tb0`~`tb30`，指针变化规则与转速表一样平滑过渡。

**实现**：
- **实体**：新增 `BOOST` 同步字段（0~1），在 `updateGForces` 里发布；读取走 `getDisplayBoost()`（本地受控用预测值、其它客户端用同步值，与 `getDisplayRpm()` 同一套模式）与 `hasForcedInduction()`（= `powertrain.hasTurbo()`）。
- **客户端**：`tb0`~`tb30` 映射 **boost 0~1**；尺寸 64×32，与生命值条同尺寸、**同样居中套在表盘上**、同一 y（`x - (64-32)/2 * HUD_SCALE`）。仅在 `hasForcedInduction()` 为真时绘制。
- **平滑**：与转速表**共用同一个缓动常量**（原 `TACH_FRAME_EASE` 改名 `GAUGE_FRAME_EASE`），两个表针在同一个 `updateTachNeedle` 里按同一条指数逼近推进；换车时各自重置基线。帧在客户端 tick 里步进，所以扫过速度与帧率无关。
- `preloadHudTextures` 里预加载 tb0~tb30，避免首次引用时闪紫黑格。

**验证**：
- `tb0`~`tb30` 共 31 帧、**无缺号**，已打进 jar。
- 脱离游戏模拟了起步前 2.2 秒的表针轨迹（V8 + `trans_6sp`）：

| 配件 | 真实目标帧 | 平滑后显示帧 |
| --- | --- | --- |
| `turbo_std` | 前 13 格无增压，随后 `3 6 10 13 17 20 24 27 30` | `1 3 6 9 13 16 20 23 26 28 29 30` |
| `turbo_twin` | 前 9 格无增压，随后快速到 30 | 同上、更快 |
| `supercharger` | **第 1 帧就是 3**（怠速即建压），13 格到 30 | `3 3 3 3 5 7 9 12 15 17 21 24 27 28 29 30` |

显示帧总是落后目标几格再收敛 = 平滑扫过而非跳帧；三种配件的起压差异在表上也一眼可辨。

- `runClient` 实跑：模组加载正常、**无异常、无缺贴图警告**。

> **未验证的部分**：增压表只在"驾驶一辆带强制进气的车"时才绘制，而启动到主菜单不会走到那段代码，所以**绘制本身（位置/对齐/观感）没有在游戏里跑过**——需要实际上车确认居中与叠放是否符合预期。

### 2026-09-16 — 新增 L4 / V6 / V12 引擎（引擎族补到 5 台）

**需求（用户）**：制作 L4、V6、V12 引擎。加上原有的 L6 与 V8，引擎族成为 L4 / V6 / L6 / V8 / V12。

**数值**（每台都有 `engine` 扭矩曲线 + 保留 `acceleration phase` 回退曲线）：

| 引擎 | `redline` | 扭矩（1000 / 峰值 / 红线） | 质量 | `max fuel consumption` | 可靠性 |
| --- | --- | --- | --- | --- | --- |
| `carengine_l4` | 5800 | 170 / 210 @3400 / 165 | 130 | 0.012 | -0.05 |
| `carengine_v6` | 6200 | 230 / 290 @3800 / 220 | 175 | 0.020 | -0.08 |
| `carengine_l6` | 6000 | （原有，未改） | 200 | 0.017 | -0.1 |
| `carengine_v8` | 7000 | （原有，未改） | 200 | 0.017 | -0.1 |
| `carengine_v12` | 7300 | 380 / 560 @4500 / 470 | 300 | 0.048 | -0.15 |

**实测**（`trans_6sp` + race 胎 0.36）：

| 引擎 | 极速 | 起步 | 0-100 |
| --- | --- | --- | --- |
| L4 | 157.5 km/h | 0.37 g | 13.90 s |
| V6 | 168.4 km/h | 0.49 g | 9.95 s |
| L6 | 162.9 km/h | 0.62 g | 8.75 s |
| V8 | 190.1 km/h | 0.74 g | 6.35 s |
| V12 | 198.2 km/h | 0.78 g | **4.70 s** |

**两条约束决定了红线怎么排**：

1. **极速只由 `redline` 决定**（同一套齿比下），与扭矩无关。所以"引擎档次"直接体现在极速上，这一列就是红线的排序。
2. **200 km/h 上限反过来压住了红线**：四款变速箱的 `末挡齿比 × final drive` 都约等于 5.0，反推出来的**红线天花板约 7350 rpm**——超过就必然顶破 200。V12 选 7300 已经是贴着上限，**它靠"低转就有大扭矩"体现排量而不是靠拉高转**（真实的大排量 V12 也正是这种性格）。这也是为什么 V12 的 `T(1000)` 只能给到 380：`trans_6sp`（1 挡 3.9 × 主减速 5.88）下，起步扭矩再高就会突破 0.8 g 那条没有牵引力模型时的填写规则。

V6（6200）与 L6（6000）红线相近，性格区分放在扭矩曲线上：**V6 转得更高、极速略高；L6 低转更厚实**（`T(1000)` 291 vs 230）。

**顺带说明**：三台新引擎的 `acceleration phase` 回退曲线不是手编的，而是**用同一个 `Powertrain` 在参考质量 3000kg 上按各速度段的实际平均加速度采样出来的**——所以没装变速箱时它们的手感与装了变速箱时基本一致。

**文档同步**：`content.md`（引擎清单）、`powertrain.md`（§5.4 引擎标定表改成 5 台并说明红线天花板、§8 实测表补入 L4/V6/V12 行）。

### 2026-09-16 — 修复：设计台切换槽位时相机不转向该骨骼（炮塔/轮胎）

**反馈（用户）**：切换改装时视角没有自动转到对应骨骼位置（炮塔），这个应该是自动适配的。

**诊断**：功能其实**早就实现了**——`DesignDeskScreen.cycleTagLabel()` 每次切换槽位都会调 `VehicleViewport.focusTag(base, tag)`，由 `focusTag` 找到该槽位的骨骼、再交给 `GuiViewport.orbitToBone()` 做平滑轨道旋转（相机-骨骼-底盘三点一线）。问题出在**骨骼位置的取法**上：

`boneCentroid(bone)` 只按骨骼**自己的 cube 顶点**（含子骨）求 AABB 中心，**没有任何 cube 就返回 null**，于是 `orbitToBone` 根本不会被调用 —— 相机静静地不动。

而底盘 `m12.geo.json` 里：

| 骨骼 | cube 数 | 说明 |
| --- | --- | --- |
| `front_bumper` / `rear_bumper` / `electronic_devices` / `extra_gas` | 14 / 2 / 1 / 1 | **自带几何** → 一直能正常聚焦 |
| **`turret`** | **0** | **空的挂点**，炮塔几何在**配件自己的模型**里（`turret_*.json`，由 `VehiclePartLayer` 画在这个骨上） |
| **`wheelL0Turn` / `wheelR0Turn` / `wheelL1` / `wheelR1`** | **0** | 同理，轮胎几何在轮胎配件的模型里 |

所以**恰好是"几何在配件模型里"的那几个槽位（炮塔、轮胎）不生效**，而保险杠之类自带几何的槽位一直正常 —— 这正是用户"按前后保险杠的逻辑"应该生效却只有炮塔没反应的原因。（用户提到的是炮塔，但轮胎同样受影响。）

**修复**（`VehicleViewport.boneCentroid`）：骨骼子树里**完全没有几何**时，回退到**该骨骼自己的 pivot**（`getPivotX/Y/Z ÷ 16`）。坐标空间是先验证过的：底盘 JSON 里 pivots 与 cube 顶点的 AABB 中心处在**同一空间且无符号翻转**（对 `front_bumper`/`extra_gas`/`bone`/`bone11`/`bone12` 逐个比对确认），÷16 用的是与 `SeatCameraAnchor.UNIT_SCALE` 相同的换算。因此炮塔/轮胎现在走的是**与保险杠完全相同的代码路径**，只是位置来源不同。

**顺带补的一处**：骨骼名字在模型里找不到时（多半是包里写错了骨名）原先也是静默不动。现在改为记一条 WARN（带槽位、骨名、模型路径，方便包作者发现拼写错误）并 `orbitToDefault()` 回到默认视角——任何槽位切换都有可预期的结果。

**修复后各槽位的目标视角**（默认 215°/-15°）：

| 槽位 | 骨 | targetRotY | targetRotX |
| --- | --- | --- | --- |
| vertical turret / extra seats | `turret`（pivot 回退） | 0.1° | 0.0° |
| medium wheel | `wheelL0Turn`（pivot 回退） | 154.6° | 0.0° |
| front bumper | `front_bumper`（几何） | 179.9° | 0.0° |
| rear bumper | `rear_bumper`（几何） | 0.1° | 0.0° |
| electronic devices | `electronic_devices`（几何） | -21.9° | -12.6° |
| 引擎 / 变速箱 / 涡轮 / 尾翼 / 悬挂 | 无骨 → 回默认视角 | — | — |

**验证**：`./gradlew build` 通过；`runClient` 实跑无异常。**未验证**：设计台需要手动打开 GUI，那段绘制/相机代码没能在启动过程中跑到，炮塔槽位切换后的实际观感要你进游戏确认。

### 2026-09-17 — 新增柴油引擎族（L4 / V6 / L6 / V8 / V12），并修掉汽油 V12 的一处越界

**需求（用户）**：添加柴油的 L4、L6、V6、V8、V12。引擎总数达到 10 台（汽油 5 + 柴油 5）。

**柴油的设计取向**（对照汽油：高转、极速高）：

| 特征 | 汽油 | 柴油 |
| --- | --- | --- |
| `redline` | 5800~7300 | **4800~5300**（低 25~30%） |
| 扭矩峰值位置 | 3400~4500 | **1800~2100**（低转就有） |
| 质量 | 130~300 | **190~480**（更重） |
| `reliability` | −0.05 ~ −0.15 | **+0.00 ~ +0.15**（柴油更耐用） |
| `max fuel consumption` | 0.012~0.048 | 0.010~0.020（略省） |

| 引擎 | `redline` | 扭矩（1000 / 峰值 / 红线） | 质量 | 极速 | 起步 | 0-100 |
| --- | --- | --- | --- | --- | --- | --- |
| `dieselengine_l4` | 4800 | 330 / 430 @2000 / 240 | 190 | 130.3 km/h | 0.72 g | 10.80 s |
| `dieselengine_v6` | 5000 | 340 / 520 @2100 / 310 | 250 | 135.8 km/h | 0.72 g | 8.55 s |
| `dieselengine_l6` | 4900 | 345 / 620 @1900 / 370 | 290 | 133.1 km/h | 0.72 g | 7.55 s |
| `dieselengine_v8` | 5200 | 350 / 780 @2000 / 490 | 350 | 141.2 km/h | 0.72 g | 5.70 s |
| `dieselengine_v12` | 5300 | 365 / 1050 @1800 / 640 | 480 | 143.9 km/h | 0.73 g | **4.60 s** |

**性格结论**：柴油每一台的 0-100 都**不输同缸数汽油机**（L4 10.80 vs 13.90、V8 5.70 vs 6.35、V12 4.60 vs 4.75），但**极速只有汽油的 70~75%**。因为极速只由红线决定，而柴油红线低 25~30% —— 这是"起步猛、上限低"的必然结果，也正是柴油机的真实性格。

**数值怎么被两条约束卡住的**（与汽油族相同的两条）：
- **极速 ≤ 200** 在这个族里完全不成问题（红线低，最快 144）；
- **起步 ≤ 约 0.8 g** 反而是紧的：柴油的特点就是低转大扭矩，但 1 挡 × 主减速的放大下，怠速扭矩一高就突破抓地上限。所以每台柴油机的 **1000 rpm 节点都被压在约 0.72~0.73 g**（330~365 N·m），**扭矩峰值放到 1800~2100 rpm 才放开**（最高到 1050 N·m）。这样起步不越界，一起步之后的加速就是柴油标志性的大扭矩推力。

**顺带修掉一处既有越界**：复核时把**全部齿轮箱**都代进去算，发现汽油 `carengine_v12` 配 `trans_8sp` 时起步 **0.827 g**，超过 0.8 的填写规则（之前只按 `trans_6sp` 校过，0.778 是合规的）。`trans_8sp` 的 1 挡×主减速（3.80×6.41 = 24.36）比 6 速（3.90×5.88 = 22.93）更大，所以更吃起步扭矩。已把它的 1000 rpm 节点 380 → **365**（现 0.794 g），0-100 由 4.70 微调到 4.75 s。

> 教训：起步约束要对**所有齿轮箱**取最坏值，不能只按常用的那一个校。这次的复核脚本已经把 4 个齿轮箱 × 3 种轮胎全代进去了。

**文档同步**：`content.md`（引擎清单列全 10 台 + 修正两行过时的选项表——变速箱仍写着"5 速标准/5 速长齿比"、强制进气仍写着"自然/涡轮"）、`powertrain.md`（§5.4 标定表加入柴油 5 行并说明设计取向、§8 实测表加入柴油对照行并总结柴油 vs 汽油）。

### 2026-09-17 — 新增电动机（`electricmotor`）

**需求（用户）**：添加一个电动引擎——加速快、极速低、重量大。

**数值**：`redline 4400`、扭矩 **385 @1000 / 1500 @2200 / 1500 @3000 / 700 @4400**（2200~3000 是一段 **1500 N·m 平台**）、质量 **500**、`reliability +0.12`、`fuel: "electric"`、配方用**铜块 + 红石 + 金锭**（无 `flint_and_steel`——电动机不烧油）。

**实测**（`trans_6sp` + race 胎，整车 3370 kg）：

| 指标 | 值 | 在全族中的位置 |
| --- | --- | --- |
| 0-100 | **4.05 s** | **全场最快**（第二是柴油 V12 的 4.60 s） |
| 极速 | **119.5 km/h** | **全场最低**（第二低是柴油 L4 的 130.3 km/h） |
| 起步 | 0.79 g | 贴着 0.8 g 上限 |
| 质量 | 500 kg | 全族最重（第二是柴油 V12 的 480） |

三条要求都达成了，而且是"全场最快 + 全场最低极速"的极端组合。

**过程中发现的一处设计冲突（重要）**：**真正的电动车和 0.8 g 起步规则是矛盾的。**

电动机的物理特征就是**从 0 转就有满扭矩**，而 0.8 g 那条规则恰好规定起步扭矩不能超过抓地上限（因为本版**没有纵向牵引力/打滑模型**，超了也不会打滑，只会看起来"不打滑地暴力加速"）。按 1500 N·m 平推，起步会是 **3.06 g**，远超规则。

所以最终曲线是"**从 385 爬到 1500**"的上坡形，而不是电车应有的平顶——为了守住规则。要让它更像真电车，前置条件是**先做牵引力/打滑模型**（或放宽起步上限），这条已写进 `powertrain.md`。

> 顺带记录：柴油 V12 在 1 挡低速段本来就有约 **2.0 g**、电动机约 **2.9 g**——0.8 g 规则**只约束起步那一点**，中段一直没有上限。这条规则的实际作用比它字面上看起来要窄。

**文档同步**：`content.md`（引擎清单加电动一行、把"电动未实现"改成已实现）、`powertrain.md`（§5.4 标定表加电动行、§8 实测表加电动行并说明它与 0.8 g 规则的冲突）。

### 2026-09-17 — 配件配对规则 `requirement`/`condition` + 单速变速箱（电动机不再换挡）

**需求（用户）**：
1. 电动引擎不应该换挡——用户在 `electricmotor` 里加了 `"requirement"`、加了 `trans_ele` 并带 `"condition"`；
2. 说明语义：`requirement` = 这个配件特有的需求，`condition` = 配件达到的情况；**只有特有的需求对应达到的情况**，无需求配件不能和达到情况的配件兼容，有需求的配件不能和未达到情况的配件兼容，两者**互为交集**；
3. 修改电驱变速箱，让它符合"不换挡、只有 R/N/D 三档"。

**`requirement` / `condition`（新增的配件配对规则）**

- 数据形状：`requirement` 是对象（`"attachment tag"` + `"attachment condition"`），`condition` 是字符串；两者都可选。
- 语义按用户的描述实现为**互为配对**：一边的声明必须被另一边的声明接住。
  - `requirement(T, C)` ↔ 对方 `tag == T` 且 `condition == C` → 兼容
  - 有 `requirement`、对方无 `condition` → 不兼容
  - 有 `condition`、对方无 `requirement` → 不兼容
  - 两边都无声明 → 兼容（普通引擎 + 普通变速箱照旧）
- **按配件对该槽位校验，不是两两配对**：`requirement` 指明了它指向哪个标签，所以不会把无关槽位拖进来（引擎要求变速箱，不会因为车上同时装着轮子而被判冲突）——这一点如果不注意就会写成"任意两件都不兼容"。
- 落点：`PartRequirement` 记录 + `PartAppearance` 两个新字段 + `PackManager.requirementSatisfied/unsatisfiedRequirementTags/selectedParts`。
  **`resolve()` 因此改成三趟**：① 解析 + 现有的 `incompatible` 判定；② 对整个配件集跑配对规则（要迭代到稳定——丢掉一件可能让另一件的需求失去应答）；③ 聚合幸存者。这样被丢掉的配件不会把 mass 等属性算进去。
  设计台把不满足的槽位**标红并挡住"生成设计"**（`isTagRed` 复用同一套判定，缓存随其它 design 缓存一起失效）。

**单速变速箱**

- `Gearbox.validate()` 原来要求 `gears.size() >= 2`，已放宽为 **>= 1**：一个齿比就是单速箱，`gearFor()` 在 n=1 时恒返回 1 → **自动挡逻辑照旧但永远换不出去** → 挡位只剩 R/N/D，HUD 的挡位显示**自动**落成 RND，不需要任何特判。
- `trans_ele`：`gears: [1.96]`（总减速比 13.60）、`reverse ratio: -7.83`（倒挡 30.0 km/h）、`shift time: 0`。

**顺带把电动机的数值也调了（已与用户确认）**：单速箱必须**同时兼顾起步与极速**，而这两者只能靠转速区间拉开，所以红线必须够高：

| 方案 | 极速 | 起步 | 0-100 |
| --- | --- | --- | --- |
| 原样（红线 4400 + 12 速箱，作对照） | 119.5 | 0.773 g | 4.00 s |
| 保持红线 4400 + 单速箱 | 119.4 | **0.159 g** | **9.60 s** |
| **红线提到 12000 + 单速箱（采用）** | **119.7** | **0.776 g** | **3.45 s** |

`electricmotor` 现在：`redline 12000`、扭矩 **690 @1000 / 900 @5000 / 375 @12000**（低转平扭矩 + 恒功率区，正是真电车的形状）、起步 0.776 g、**0-100 3.45 s（全族最快）**、极速 119.7 km/h（全族最低）。12000 rpm 也正是现实电车电机的转速区间。

**验证**：
- `./gradlew build` 通过；`runClient` 启动无异常。
- 规则的四情形逐条手工推演与用户描述一致（电动+`trans_ele` ✅ / 电动+普通箱 ❌ / 普通引擎+`trans_ele` ❌ / 两者都普通 ✅）。
- 单速箱实测：`gearFor` 在 0/50/110 km/h 都返回 1，`validate()` 通过，0-100 3.45 s、倒挡 30.0 km/h。
- ⚠️ **未在游戏内验证**：配件解析、`resolve` 的丢弃告警、设计台的标红都只在打开设计台或生成载具时才会走到，裸启动跑不到；需要你实际打开设计台确认标红与拦截，以及把电动机与普通变速箱配在一起时的表现。

### 2026-09-17 — 配件自身的 `incompatible`（电动机排斥强制进气）

**需求（用户）**：落实电动机引擎的 `"incompatible"` 字段——用户在 `electricmotor.json` 里加了 `"incompatible": ["turbocharger"]`。

**改动**：配件现在可以声明自己**不能和哪些标签共存**，与配对规则（`requirement`/`condition`）独立。

- `PartAppearance` 新增 `List<String> incompatible`（解析自配件 JSON 的同名字段，`stringList`）；`PackManager.isConflicting` 增加两条判定：**本件声明了对方的标签**、或**已装备的配件声明了本件的标签**——任意一边声明即冲突。
- `isConflicting` 的签名相应改为接收 `PartAppearance app`（原来只有 `AttachmentDef`），因为槽位规则来自目录、配件规则来自配件自身，两者都要看。
- 新增 `PackManager.incompatiblePartTags(selection)` 给设计台用，与 `unsatisfiedRequirementTags` 同一套模式（缓存 + 随其它 design 缓存失效）；设计台把**冲突双方都标红**并挡住生成。

**⚠️ 文档里特意写清的一点**：现在有**两个同名字段**，位置和含义都不同：

| 位置 | 含义 |
| --- | --- |
| 底盘 `attachments.<标签>.incompatible` | **槽位**规则：装了该槽位的配件后，哪些标签不能再装 |
| 配件 `<id>.json` 的 `incompatible` | **配件**规则：这一件自己拒绝哪些标签 |

**验证**：`./gradlew build` 通过。按设计台的配件顺序（`car engine` 在 `turbocharger` 之前）推演：电动机会先装上，随后检查 `turbo_std` 时命中"已装备配件声明了本件标签" → **涡轮被丢弃、电动机保留**（正确的取舍）；设计台上两行都会标红。`runClient` 启动无异常。

⚠️ 与上一轮相同的验证缺口：解析与 `resolve` 的丢弃只在打开设计台/生成载具时才走到，**裸启动跑不到**，需要你实际在设计台上把电动机和涡轮选在一起确认标红与拦截。

### 2026-09-17 — 设计台：配件名称悬停提示"存在不兼容的配件"

**需求（用户）**：当配件存在不兼容时，鼠标移到配件名称上应出现"存在不兼容的配件：xxx"。

**实现**（`DesignDeskScreen`）：
- 画配件栏时记住**配件名称标签的屏幕矩形**（`partName*` 四个字段，随 `buttons.clear()` 一起每帧重置）；
- `render()` 里鼠标落在这个矩形内时弹 tooltip——与现有的"底盘名被裁切时悬停显示全名"同一套写法。
- 冲突清单由 `conflictingPartNames(tag)` 算出：只看设计里**真正选中**的配件，两个方向都查（本件声明的 `incompatible` 命中对方标签、或对方的声明命中本件标签），并附带底盘目录的槽位规则。输出的是对方配件的**本地化显示名**，多个用 `、` 连接（与"缺失必要配件"的写法一致）。
- 于是电动机 + 标准涡轮 → 悬停电动机名称 → **"存在不兼容的配件：标准涡轮增压器"**。

**顺带补上另一半**：行变红还有**第二个原因**——配对规则不成立（见上一轮）。如果只做 `incompatible` 的提示，这种情况会是"红了但悬停什么都不说"，等于把人晾在那儿。所以补了两条消息：
- 本件声明了 `requirement` 却没被满足 → **"需要配套的变速箱"**（`haloomnimotive.design.need_pair`，参数是该槽位标签的本地化名）
- 本件带 `condition` 却没人需要它 → **"没有与之配套的配件"**（`haloomnimotive.design.no_pair`）
这两条是用户没点名的，属于顺手补的缺口，若不想要可以只留 `haloomnimotive.design.incompatible`。

**验证**：`./gradlew build` 通过；两个语言的 4 个新 key（`design.incompatible` / `design.need_pair` / `design.no_pair`）已写入并通过 JSON 校验。
⚠️ **未在游戏内验证**：tooltip 只在打开设计台并悬停时才绘制，裸启动跑不到。需要你实际打开设计台确认：① 电动机 + 涡轮时悬停是否出现"存在不兼容的配件：标准涡轮增压器"；② 电动机 + 普通变速箱时是否出现"需要配套的变速箱"；③ 提示框位置是否跟随鼠标且不被裁切。

### 2026-09-17 — 提示简化：只保留"存在不兼容的配件：<标签>"

**反馈（用户）**：不需要特殊提示，只需要"存在不兼容的配件：tag"。

**改动**：
- **删掉**上一轮顺手补的两条配对提示（`haloomnimotive.design.need_pair` / `design.no_pair`）及其分支——配对不成立时行仍然标红，但悬停不再弹任何东西。
- 提示内容从"对方配件的**显示名**"改为"对方的**标签**"，与 `incompatible` 里填的值同一套写法。为此 `conflictingPartNames` 改成 `conflictingTags`（返回 `LinkedHashSet<String>`，去重保序）。
- 顺带修掉一个方向性问题：反向判定（是**对方**声明了本件）原来会把**本件自己的标签**报出来——悬停涡轮那行会显示"存在不兼容的配件：turbocharger"（等于报自己）。现在两个方向都报**对方的标签**，所以悬停涡轮显示"car engine"、悬停电动机显示"turbocharger"，各自说清是谁跟谁冲突。

**验证**：`./gradlew build` 通过；两个语言只剩 `haloomnimotive.design.incompatible` 一个相关 key（`need_pair`/`no_pair` 已删除并通过 JSON 校验）。

### 2026-09-28 — 开发路线图重写：落实 15 项开发序列

**需求（用户）**：给出 15 项（含 7.5）开发计划，要求讨论并写入文档。原 `roadmap.md` 只规划到 S5、S6/S7 标为"待补充"、状态时间停在 2026-09-16，而这 15 项把视野延伸到固定翼 / VTOL、装甲对抗、涂装，**远超原路线图**，因此做结构性重写而非追加。

**改动**：
- `docs/roadmap.md` 重写。新结构：愿景（保留）→ 当前状态（时间更新到 2026-09-28，并补记 OBB 系统的未提交状态）→ **开发序列 1–15**（每项列出 目标 / 所属主线 / 前置依赖 / 现状与风险 / 状态）→ 阶段映射（保留 S0–S5 骨架并把序列项挂入，补全 S6–S8）→ **已确认决策** → **依赖提示** → **待决策项** → 历史待办 → 注记。
- 15 项按性质归为 6 条主线：A. OBB 升格（1/2/3，7 亦挂此线）、B. 动力学泛化（6/8/9/10，含 5 的硬编码前置）、C. 武器泛化（11/12）、D. 载具级系统（13/14）、E. 表现层（4/7.5/15）、F. 伤害模型（7）。**归类不改变执行顺序**。
- 写入的 4 条已确认决策：① 严格按作者给出的序列执行，物理抽象层不提前插入独立阶段；② 第 2 项中**移动碰撞继续使用原版碰撞盒、不做改动**，OBB 只承担方块损坏判定；③ 第 14 项「infinity 待命系统」= 母舰空投 / 撤离支援（世界级玩法系统）；④ 第 5 项「驾驶位炮塔操作逻辑」= 司机兼炮手（需新的控制语义与键位分配）。
- 写入的现状事实（作为各项"起点与风险"）：OBB 姿态取自平滑后的 `visualPitch`/`visualRoll`（`VehicleWheelEntity.java:2745-2764`、`:2723`）、渲染侧另有 tick 间插值（`:3108`）→ 第 1 项的"判定姿态 vs 渲染姿态"风险；`updateObbState()` 两端每 tick 都跑（`:1779`/`:1800`）且内部做四轮射线；第 5 项的 m12 硬编码轴距常量（`:120-125`）与轮子固定 6 槽命名；`"wheel radius"` 的视觉常量 / 数据字段两个来源；`physics` 字段只在 `PackManager.java:1441` 比对一次、物理硬编码在 `updatePhysics()` 的 9 个私有方法里；`weapon[]` 只取第一项。
- 写入 6 条**依赖提示**（气动、多武器挂点、燃料、可靠度后效、性能预算等）与 4 条**待决策项**（涂装路线、装甲 schema、UI 重做范围、声音方案）。依赖提示与待决策项均明确标注为**提示，不构成计划项、不改变序列**。
- `docs/README.md` 导航表中 `roadmap.md` 一行的职责描述同步更新（改为概括"开发序列 + 阶段映射 + 已确认决策 + 依赖提示与待决策项"）。

**写作边界（本次遵守的约定）**：文档的计划内容**只有作者列出的这 15 项**——不新增 / 不删除 / 不重排 / 不合并；讨论内容限于客观依赖事实、现状事实、作者已确认的决策三类；一切技术选型建议一律降级为"待决策项"并标注为提示。

**验证**：
- 通读核对：`roadmap.md` 的计划项与作者原始 15 项一一对应，编号与顺序一致，无新增 / 删除 / 重排 / 合并。
- 交叉引用：`docs/README.md` 导航表与文末「按任务查」表均仍正确指向 roadmap；`docs/GUIDE.md` §12 文档地图中 roadmap 的描述（"S 阶段进度、待办、待决策"）与新内容不冲突。
- 不与权威文档矛盾：`new-physics.md`（现行物理）、`powertrain.md`（自述唯一未完阶段为 m12 `engine efficiency`）的状态陈述未被推翻。
- 术语沿用 docs 术语表用法（拓展包 / 内容包、配件 / part、底盘 / base、tag、ResolvedVehicle）与「S 阶段」体系，行文为中文。
- ⚠️ **本次为纯文档改动，未改任何代码**；构建与游戏内表现不受影响，故未运行 `./gradlew build`。
- ⚠️ **OBB 系统本身仍未提交**（工作树），且本轮未为 OBB 开发补写 devlog 条目——它属开发序列第 1 项的前置，待作者提交时补记。

### 2026-09-28 — 炮塔 OBB 随炮塔/炮管旋转（开发序列第 1 项）

**需求（用户）**：OBB 之前只随车体旋转，炮塔转到侧面时碰撞箱仍朝车头。作者已在三个炮塔配件 JSON 的 `obb` 条目里加了 `"bone":"turret"`，要求：`bone` 为 `turret` 时该箱处理**水平旋转**、为 `barrel` 时处理**竖直旋转**，关节连接方式为**车体 → turret → barrel**（barrel 继承炮塔 yaw）。

**三项开工前确认（用户）**：
1. `"turret"` / `"barrel"` 是**关节标识**，不是字面骨骼名。依据：`turret_gau` / `turret_roc` 的顶层骨实名并非 `turret`（只有 hmg 恰好叫 `turret`），字面查找会在三分之二配件上静默失效；关节语义与渲染侧 `TurretPartAnimation.applyAim`（yaw 转顶层骨、pitch 转顶层骨的 `barrel*` 直接子骨）一一对应。
2. `barrel` 轴心的换算尺度用 **`base.modelScale()`（5/68）**，与 OBB 层其余所有框保持同一单位系（渲染对齐配件用的 `/16` 与此差 17.6%，未采用）。
3. `bone` **仅在配件层生效**；底盘顶层与槽位 obb 是车体局部、无绑定骨锚点，写了会告警一次并忽略。

**改动**：
- `pack/model/ObbDef.java`：新增第三分量 `@Nullable String joint`（JSON 键 `"bone"`；内部名用 `joint` 以免与 `AttachmentDef.bone`「绑定骨」混淆，javadoc 写明两者层级与含义的区别）。
- `pack/model/ResolvedObb.java`（**新增**）：resolved 载体 `(center, size, turretPivot, barrelPivot)` + 工厂 `plain` / `turretJoint` / `barrelJoint`。两个 pivot 为空/非空编码了"无关节 / 只 yaw / 先 pitch 再 yaw"三种状态。
- `pack/model/ResolvedVehicle.java`：末位分量 `List<ObbDef>` → `List<ResolvedObb>`（**必须改**：原来 `resolve` 在把骨骼锚点烘进 `center` 时就丢弃了骨骼身份，实体侧无从分辨哪个框属于哪个关节）。
- `pack/PackManager.java`：
  - `parseObbs` 读第三个键 `"bone"`（trim，空串视作无关节）。
  - 新增 `partBarrelOffset(ResourceLocation)` + 缓存 `PART_BARREL_OFFSET_CACHE`：读**配件** geo，取「第一个无 parent 的根骨 → 其第一个名字以 `barrel` 开头的**直接子骨**」（镜像 `TurretPartAnimation.findPitchBone`）两者**自身 pivot 之差**。
  - 新增 `resolvePartObb` 与一次性告警 `warnObbJointOnce`（键 `OBB_JOINT_WARNED`）。
  - `resolve` 的 OBB 合成块改为产出 `List<ResolvedObb>`；底盘顶层/槽位带 `joint` 时告警并保持原样。
- `entity/OrientedBox.java`：新增 `of(ResolvedObb, origin, yaw, pitch, roll, turretYaw, barrelPitch)` 重载；把原 `of` 拆成"**先在车体局部系做关节旋转** → 再走既有 `Ry(180−yaw)·Rx(pitch)·Rz(roll)` + x/z 镜像链路"两段，杆箱的 `center` 与三个局部轴一起转；无关节时逐字走原路径（既有包零变化）。新增 `rotX`/`rotY`（与 `VehicleWheelEntity` 的同名私有方法等价）。
- `entity/VehicleWheelEntity.java`：`updateObbState()` 的 `defs` 改 `List<ResolvedObb>`，并把关节角传入新重载；更新字段处过时注释。
- `HaloOmniMotiveClient.java`：F3+B 线框改用同一重载，关节角用**渲染插值值**（`getTurretYaw/getBarrelPitch(partialTick)`）使线框贴合模型。
- `docs/m12datasample.md`：OBB 规范段补 `obb[i].bone` 键、两个取值、与槽位 `bone` 的命名区别、层级语义、barrel 轴心取法与降级规则；**删掉**原"本轮炮塔 OBB 不随炮塔自身转动…后续版本再接入"的注记。

**两处关键设计决定（踩点记录）**：

1. **barrel 轴心必须用"骨骼自身 pivot 之差"，不能用 `accumulatePivot` 的父链累加**。GeckoLib 的骨 pivot 是**模型空间绝对坐标**，骨旋转矩阵形如 `T(P_own)·R·T(−P_own)`（父变换在外层），`VehiclePartLayer` 再用 `translate((baseBonePivot − partRootPivot)/16)` 把配件根对齐到挂点。因此刚性附在炮管上的点映射为 `P_base + Ry(yaw)·(P_barrel + Rx(pitch)·(q − P_barrel) − P_root)`，barrel 轴心相对配件根 = `P_barrel_own − P_root_own`（hmg 为 `[0, 18.20797, −16]`）；用父链累加会多算根 pivot，错成 `[0, 21.79203, −16]`。这也是没有复用 `parseBonePivots` 的原因之一（它只返回 `name → 累加值`、不带父子关系，答不了"根骨的第一个 `barrel*` 直接子骨"）。
2. **关节角必须读同步的 `entityData`，不能读 `curTurretYaw`/`curBarrelPitch`**。后两者只在 `updateVisualState()`（`VehicleWheelEntity.java:2579-2582`）里赋值，而该方法**只在客户端分支**调用（`:1775`）→ 服务端恒为 0，读它会导致"服务端判定箱不动、客户端线框在转"的静默分歧。`entityData` 两端都持有本 tick 值（服务端在 `updateTurretState` 之后、`updateObbState` 之前读到本 tick 值）。
3. **符号推导**：模型系 → 车体系是 `M = diag(−1,1,−1) = Ry(180)`；`Ry` 与 `M` 可交换，但 `M·Rx(t)·M = Rx(−t)`。所以车体系下 yaw 仍为 `−turretYaw`（不变）、pitch 翻号为 `+barrelPitch`，顺序仍是先 pitch 后 yaw。该组符号与已在游戏里调过的相机常量 `MUZZLE_YAW_SIGN = −1` / `MUZZLE_PITCH_SIGN = +1` 一致（后者作用的 `turretLocalPoint` 注释明说结果就是"vehicle-local orientation"）——**不要为了对齐去改这些常量**。

**降级与边界**：未知 `bone` 值 → 只随车体 + 一次性告警；`"barrel"` 但配件模型读不到/无根骨/无 `barrel*` 直接子骨 → 降级为只随炮塔回转 + 一次性告警；底盘顶层/槽位带 `joint` → 忽略 + 告警；未绑定骨的配件 → 轴心为实体原点（与既有 `boneAnchors` 对未绑定配件的行为一致）。多炮塔：`updateTurretState` 目前只发布**单个** `TURRET_YAW`/`BARREL_PITCH`（代码 `break; // multiple turrets later`），故装两个炮塔时两个箱会同角旋转——这是**既有的渲染限制**，本项未改，已在代码注释中写明。

**验证**：
- `./gradlew build` **BUILD SUCCESSFUL**（compileJava 与 build 均通过）。
- ⚠️ **未在游戏内验证**。原因与必读提示：运行时包在 `run/config/haloomnimotive/packs/default_vehicle/` 是陈旧副本（不含新 `bone` 键），而 `loadPack` 磁盘优先 → 测试前须删掉该目录，或确认启动日志出现 `Bundled pack 'default_vehicle' synced N new file(s)`，并 grep 磁盘副本确认有 `"bone"`，否则关节不生效且无任何报错。
- ⚠️ **现有炮塔 obb 无法目视验证 yaw**：`position [0,0,0]` + `size [1.5,2,1.5]` 在 x/z 上各向同性，90° 回转映射 x↔z 而尺寸相同 → 视觉上完全看不出旋转。要目视确认须**临时**把尺寸改成非各向同性（如 `[1.5,2,1.0]`）或临时加一条长条框 `{"position":[0,0,2.0],"size":[0.3,0.3,3.0],"bone":"barrel"}`，验证后还原、不提交。
- 待做的游戏内检查：① 坐炮手位瞄准，yaw 侧转/俯仰时框跟随（长条框可一眼看出符号是否反）；② 同一几何换 `"bone":"turret"` 必须只 yaw 不 pitch；③ **服务端权威**：`runServer` + 另一客户端确认第三方看到的框与服务端命中判定一致（验证读的是 `entityData` 而非 `curTurretYaw`）；④ 回归：轮胎（无 `bone`、4 锚点）与 m12 底盘壳的框与改动前一致。

**范围外发现（本轮**未改**，待作者定夺）**：
1. `entity/OrientedBox.java` 的 `enclosing()` 中 `ez` 一行写的是 `Math.abs(this.ay.z) * this.half.z`，按 `ex`/`ey` 两行的同构写法应为 `this.half.y`——宽相 AABB 因此少膨胀，影响 `collideEntitiesWithObbs` 的实体查询范围。既有缺陷。
2. `PackManager.accumulatePivot` 的父链累加对"带非零 pivot 祖先"的骨会多算（例如 `m12.geo.json` 的 `bone`，父 `extra_gas`）。目前不发作只因没有绑定骨带非零 pivot 祖先。

### 2026-09-28 — 方块损坏判定移到 OBB（开发序列第 2 项）

**需求（用户）**：把"碰撞导致方块损坏"的判定从原版碰撞盒移到 OBB 上，让车头保险杠/炮塔/轮子按真实外形撞碎方块。

**开工前确认（用户）**：
1. **触发时机 = OBB 接触即触发**：不要求原版碰撞盒先被挡住，只要 OBB 与方块重叠且速度够就破坏。
2. **参与范围 = 全部已解析 OBB**（底盘壳 + 轮胎 + 保险杠 + 油箱 + 炮塔 + 炮管）。
3. **不可破坏方块只跳过它自己**，不中止整次撞击（原实现是"任一不可破坏则整次中止"，留下一堵真墙）。
4. 追加确认：**没写 `obb` 的载具就是不能撞碎方块**（接受这处功能回退）；**`breakOverheadForClimb` 一并改成 OBB**。

**改动**（全部在 `VehicleWheelEntity`，另有文档）：
- 抽出 `buildObbs(yaw, pitch, roll)`：由 `updateObbState` 与破坏扫掠共用。破坏扫掠在 tick 中段运行，必须用**当前 yaw** 重建盒子，不能复用上一 tick 末的 `worldObbs`。
- 新增 `smashBlocksWithObbs(Vec3 sweep, boolean climbBand)` 替换 `tryBreakObstacle`：对每个 OBB 做**扫掠外壳**测试并破坏穿过的可破方块。
- 新增 `collectSwept(box, sweep, limit, out)`（单个外壳的扫掠收集，返回"是否遇到实心方块"）与 `sweptCandidate(box, sweep)`（宽相 AABB）。
- `collectBreakable` 的返回值语义由"能否破坏（否则中止）"改为"该格是否实心"，不可破坏/过硬只跳过。
- 调用点：**`move()` 之前**主动调用 `smashBlocksWithObbs(h, true)`（先清路再移动，车才不会被"即将被自己撞碎的方块"挡住）；**向上顶到天花板**那次改为 `smashBlocksWithObbs(new Vec3(h.x, CEILING_SMASH_SWEEP, h.z), false)`（屋顶方块只有 move 之后才知道）。
- **删除 `breakOverheadForClimb`**，其逻辑并入同一 pass 的"爬坡带"（车顶上方一层，沿同一路径扫掠，仅当该层确实有实心方块时才清，避免啃掉车只是从底下开过的天花板）。
- 碰撞分支相应简化：OBB pass 已先跑，所以此处仍发生碰撞 = 障碍**活下来了**（不可破坏/当前速度过硬/不在任何外壳内）→ 照旧贴墙 + 火花 + 碰撞伤害；`smashed` 现在只在"向上顶"那一路可能为 true，用于清掉贴墙状态并跳过一次火花。
- 新常量：`CEILING_SMASH_SWEEP = 0.2`、`ROOF_BAND_SWEEP = 1.0`、`SWEEP_EPS = 0.05`（**只在水平面膨胀**）。
- `docs/m12datasample.md` 的 OBB 规范段：把"不参与方块碰撞"改为"不参与移动解算"并列出三项职责，补撞碎方块的规则、爬坡带、以及"无 obb = 不能撞碎"与"外壳比原版盒大导致擦身也会破坏"两条注意事项。

**关键设计决定与踩点**：

1. **扫掠测试用精确解，而不是近似**。扫掠 OBB 与方块求交 = 把方块沿反方向扫掠后与 OBB 求交；方块是 AABB，沿位移扫掠后仍是 AABB（凸体沿线段并集 = Minkowski 和），所以可以直接用现成的 `OrientedBox.pushOutAabb(块 AABB.expandTowards(sweep))` 做 SAT ——**复用已有代码且精确**。原 AABB 版的 `expandTowards` 对 AABB 是精确的，但对 OBB 会漏（高速穿透）。
2. **`SWEEP_EPS` 只在水平面膨胀**。车体有地形/加减速倾斜时，外壳一角会探到轮胎平面以下；若全向膨胀，只是擦到的地面方块也会被扫进来，把车底下的雪/玻璃之类极软方块刮掉。
3. **宽相不用 `OrientedBox.enclosing()`**，改由 8 个角点算包围盒——`enclosing()` 的 z 项有已知缺陷（`ay` 的系数写成了 `half.z` 而非 `half.y`），车体倾斜时会少算，导致**漏掉候选方块**。该缺陷本身仍**未修**（见上一轮"范围外发现"）。
4. **两个扫掠必须合并成"一个目标集、一次扣速"**。爬坡带与车体扫掠的区域必然重叠，而客户端**不真正移除方块**（破坏是服务端权威），若分成两个独立 pass，客户端第二个 pass 会再次收集同一批方块并**二次扣速** → 客户端与服务端速度分歧。所以爬坡带收集进自己的临时表、用一个"该层是否为实心"的守卫决定是否并入。
5. **无 obb = 无损坏判定**（作者已确认接受）：`buildObbs` 返回空即 `smashBlocksWithObbs` 直接返回 false。旧实现用原版盒做破坏，所以对未写 obb 的载具这是一处功能回退，已写进 `m12datasample.md`。

**已知的行为变化（由"OBB 接触即触发 + 全部 OBB"直接推出，非缺陷）**：m12 车体外壳 `3×2.5×5` 比原版盒 `2×2.2` 大，且触发不再要求先被挡住，因此**与方块擦身而过时外壳覆盖到的方块也会被破坏**：高速（≥30 km/h）穿过树林会削掉**车体两侧**的树干、压过雪/玻璃等极软方块会破坏它们。土地/草/沙/砾石的硬度（0.5~0.6）高于当前上限 0.4，**不受影响**，所以正常越野不会啃地形。

**验证**：
- `./gradlew build` **BUILD SUCCESSFUL**（compileJava 反复通过，末次 `UP-TO-DATE` 确认最新源码已编译）。
- ⚠️ **未在游戏内验证**。待做的游戏内检查：① 开车撞玻璃/雪：外壳先于原版盒接触时就应破坏；② 撞石头：因硬度 1.5 > 0.4，应**停住**（贴墙滑行 + 火花 + 血量损失），与旧行为一致；③ 撞树：≥30 km/h 应削掉车体两侧树干（若认为过宽需回退"全部 OBB"或限制为车头前方）；④ 撞基岩：应完全被挡住（跳过它自己、其余可破方块仍会碎）；⑤ 爬坡：3 格墙顶被清掉后可爬上去；⑥ 无 obb 的载具确认完全不能撞碎方块；⑦ 多人：`runServer` + 第二客户端，确认司机端与服务端位置/速度不出现可见回弹。
- ⚠️ 运行时包若为陈旧副本，`obb` 数据不会加载——但本次没有新增数据键，此项只影响上一轮（炮塔关节）。
- ⚠️ 客户端预测时序：破坏在服务端 `move()` 之前把方块清掉，而客户端此刻世界里该方块仍在 → 被撞碎的那一 tick 两端位置可能差一格，随服务端方块更新包收敛。这与旧实现的量级相同（只是相位从"move 之后"移到"move 之前"），但**值得在多人下实测确认**。

**未做（明确不在本次范围）**：移动碰撞仍走原版竖直碰撞盒（作者已确认）；`docs/roadmap.md` 中开发序列第 1、2 项的状态仍标"未开始"（未同步）；`OrientedBox.enclosing()` 的缺陷与 `PackManager.accumulatePivot` 的父链多算仍未修。

### 2026-09-28 — OBB 碰撞对生物造成碾压伤害（开发序列第 3 项）

**需求（用户）**：落实 OBB 碰撞对生物造成伤害，曲线为 **50 km/h → 1 点、100 km/h → 20 点**。

**开工前确认（用户）**：
1. **曲线形状 = 线性分段**：`d = 1 + 19×(v−50)/50`，即每 km/h 涨 0.38 点；**50 km/h 以下无伤害**（60→4.8、75→10.5）。
2. **超过 100 km/h 继续沿同一曲线增长**（150 → 39 点），不封顶。
3. **用原版 `hurt()` 结算**（自带 20 tick 无敌帧，受护甲/抗性减免），不自建冷却、不无视护甲。

**沿用既有前提（未额外询问）**：伤害对象沿用 `collideEntitiesWithObbs` 现成的谓词——**含玩家**，排除投射物 / 其它载具 / 自己的乘客 / 旁观 / 已死亡。伤害来源按项目既有模式（对标 `large_caliber_bullet`）新建数据驱动伤害类型。

**改动**：
- `HaloOmniMotive`：新增 `VEHICLE_CRUSH_DAMAGE` ResourceKey（`haloomnimotive:vehicle_crush`）。
- 新增 `data/haloomnimotive/damage_type/vehicle_crush.json`（`message_id`/`scaling: when_caused_by_living_non_player`/`exhaustion: 0.1`/`effects: hurt`，与子弹那份同构）。
- `lang/en_us.json` + `lang/zh_cn.json`：`death.attack.vehicle_crush` 与 `.player` 两个 key（"被载具碾碎" / "被 %2$s 碾碎"）。
- `VehicleWheelEntity`：
  - 新常量 `CRUSH_SPEED_MIN_KMH = 50.0`、`CRUSH_DAMAGE_AT_MIN_KMH = 1.0`、`CRUSH_DAMAGE_PER_KMH = (20−1)/(100−50)`。
  - 新增 `crushEntity(Entity)`：服务端、仅对 `LivingEntity`、车速低于阈值直接返回，否则 `living.hurt(source, damage)`，`source` 的 direct = 本载具、causing = `getControllingPassenger()`（有司机时击杀归司机）。
  - `pushEntityOutOfObbs` 由 `void` 改为**返回 boolean**（是否"真正重叠"——即使因为会顶进地形而放弃推动也返回 true）。
  - `collideEntitiesWithObbs` 中改为 `if (this.pushEntityOutOfObbs(e)) this.crushEntity(e);`，并把类的该段注释从"两个行为"改为"三个行为"。
- `docs/m12datasample.md` 的 OBB 规范段：把"推出实体"那条扩写为"推出 + 碾压伤害"，写入曲线、阈值、无敌帧限流、护甲生效、只在真正重叠时结算、**站在车顶的生物不受伤**、仅服务端、击杀归司机，以及"曲线是 Java 常量、不在包数据里"。

**关键设计决定**：
1. **用原版 `hurt()` 而不是直接扣血**：一是目标的 20 tick 无敌帧天然把"一直顶着生物开"限流为约每秒一次，无需自建冷却表；二是护甲/抗性按原版规则生效；三是原版在无敌帧窗口内对**更高**的伤害会补差值——所以加速顶上生物时每一次伤害增长都会落地，手感是连续的而不是每秒一跳。
2. **只在"真正重叠"时结算**：宽相 AABB 有意松弛 0.5 格（`broad.inflate(0.5)`），若在宽相范围内就结算，会让还没碰到车壳的生物凭空掉血。为此把 `pushEntityOutOfObbs` 的返回值用作"是否重叠"的判据（`pushOutAabb` 为 null 即不重叠）。
3. **站在车顶的生物不受伤**：`standOnObbs` 命中即 `continue`，碾压结算挂在推出那一路。被载在车顶不等于被碾——而且从实机路径看，**正面撞上去的生物走的是推出而非站立**（它的脚在车壳竖直范围内，`standOnObbs` 会跳过"探针起点已在盒内"的情形），所以这个划分不会漏掉真正被撞的目标。
4. **车速取 `this.speed`**：该字段在所有赋值点都是 `sqrt` 或 `Math.max(0,…)`，**恒非负**（倒车由 `reversing` 标志 + `velocityYaw` 方向表示），所以倒车碾压同样按速度生效，无需取绝对值。

**验证**：
- `./gradlew build` **BUILD SUCCESSFUL**。
- ⚠️ **未在游戏内验证**。待做的游戏内检查：① 100 km/h 撞生物应掉 20 点、50 km/h 附近掉 1 点、40 km/h 不掉血；② 驾车顶着生物不放，应约每秒结算一次（无敌帧），加速时伤害递增应连续落地；③ 生物走进**停放**的载具不应掉血（速度 0）；④ 站在车顶的生物（先跳上车顶再开）不应掉血；⑤ 穿全套护甲的玩家被撞，掉血应明显少于裸装；⑥ 无司机（溜车）撞死生物不应把击杀算给任何人；⑦ 多人下服务端与各客户端表现一致（伤害只在服务端结算）。

**未做（明确不在本次范围）**：撞到生物时载具自身掉血/掉速（用户未提）；对其它的**载具**造成伤害（属第 7 项"模块化甲弹对抗"）；`docs/roadmap.md` 中开发序列第 1~3 项的状态仍标"未开始"（未同步）。

### 2026-09-28 — 撞击击退：被撞生物获得与撞击速度相同的击退

**需求（用户）**：被撞击的生物应该受到**和撞击速度相同大小相同方向**的击退。

**开工前确认（用户）**：
1. **严格 1:1，无阈值无上限**：任何速度都生效（低速轻碰也会把生物弹开，只是幅度小）。
2. **水平 1:1 + 小幅上抛**。
3. **用原版 `knockback()`**（受击退抗性影响）。

**从 MC 源码核实公式（关键，先查再写）**：本项目所用版本的源码在 `build/moddev/artifacts/neoforge-21.1.248-sources.jar`，`LivingEntity.knockback(double strength, double x, double z)` 实为：

```java
// 先触发可取消的 NeoForge LivingKnockBackEvent（可改 strength/x/z）
strength *= 1.0 - this.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
if (strength > 0) {
    this.hasImpulse = true;
    Vec3 v = this.getDeltaMovement();
    while (x*x + z*z < 1.0E-5F) { x = 随机; z = 随机; }        // 方向退化时随机化
    Vec3 imp = new Vec3(x, 0.0, z).normalize().scale(strength);
    this.setDeltaMovement(v.x/2 - imp.x,
                          this.onGround() ? Math.min(0.4, v.y/2 + strength) : v.y,
                          v.z/2 - imp.z);
}
```

三点从源码得出的事实决定了实现方式：**推的方向是 `−normalize(x,z)`**；**目标现有速度会先被减半**；**上抛仅在地面时给，且封顶 0.4**。

**改动**（`VehicleWheelEntity`）：
- 新增 `knockbackFromImpact(Entity)`：服务端 + 仅 `LivingEntity`；方向取**运动方向** `velocityYaw`（`vx = −speed·sin(yaw)`、`vz = speed·cos(yaw)`，与 `clampVelocityToWall` 同一套约定），**不是**车头朝向 `getYRot()`（漂移时两者不同）；速度极小时直接返回。
- 实现严格 1:1 的手法：**先把目标速度清零**（`living.setDeltaMovement(Vec3.ZERO)`），再 `living.knockback(this.speed, -vx, -vz)`。代入公式即 `0/2 − normalize(−vx,−vz)·speed = (vx, vz)`——**精确等于载具的速度矢量**，同时 `strength` 仍会被乘 `(1 − 击退抗性)`，所以"受抗性"这一选择也保留。
- 调用点：与碾压伤害同一个"**真正重叠**"分支（`if (this.pushEntityOutOfObbs(e))`）。击退**无速度阈值**，伤害另有 50 km/h 阈值，所以两者在同一分支里各判各的。
- 类的行为注释由"两个行为"改为"三个行为"，`collideEntitiesWithObbs` 的 CRUSH 条同时写明伤害与击退。
- `docs/m12datasample.md` 的 OBB 规范段同步：推出那条扩写为"推出 + 碾压伤害 + 击退"，写入 1:1 语义、方向取运动方向、无阈值、受抗性、上抛来自原版 0.4 上限、目标速度先清零、以及"两者都仅服务端、站车顶都不生效"。

**关键设计决定**：
1. **必须清零目标速度才能叫"1:1"**。原版会把现有速度减半再加冲量，若不清零，结果就是"目标原速的一半 + 车速"，既不是 1:1 也不可预期。清零后才是纯粹的"把载具的速度矢量交给目标"。
2. **上抛事实上几乎不可见**：地面时原版给 `min(0.4, strength)` = 0.4 m/s，按 v²/2g 只有约 0.8 cm 抬升，所以效果是**接近贴地平飞 + 落地后滑行**，不是抛物线。这是"小幅上抛"选项的字面结果，已如实记录；若想要明显的抛物线（并由此产生落地摔落伤害），需要显式加大垂直分量——一行的事。
3. **仅服务端**：冲量很大（100 km/h = 27.8 m/s，原版击退通常 0.4~1 m/s 量级），而生物是服务端权威；客户端自行猜测会出现"先飞出去再被拉回"。速度能到客户端是靠 `knockback()` 内部设 `hasImpulse = true`（注意 `Entity.setDeltaMovement` 自身**不设**该标志，所以顺序必须是"先 setDeltaMovement(ZERO) 再 knockback"）。
4. **复用原版 `knockback()` 而非直接设速度**：拿到击退抗性减免与 `LivingKnockBackEvent`（其它模组可取消/改写），代价是需要上面那步清零来抵消它的减半行为。

**顺带发现（本轮未改，供作者定夺）**：`LargeCaliberBulletEntity` 第 ~352 行 `living.knockback(0.6, dir.x, dir.z)` 传的是**子弹飞行方向**，而按上面公式推的方向是 `−normalize(x,z)` → 实际把目标推向**射手方向**，与该处注释"away from the shot"相反。疑似既有符号 bug。本次只实现载具碾压击退，未触及该文件。

**验证**：
- `./gradlew build` **BUILD SUCCESSFUL**。
- ⚠️ **未在游戏内验证**。待做的游戏内检查：① 高速撞生物，生物应沿**车头前进方向**飞出（漂移状态下应沿**运动方向**、而非车头朝向）；② 击退速度应与车速目测一致（100 km/h ≈ 27.8 m/s，会飞/滑很远）；③ 给生物加击退抗性（或对带抗性的生物）确认幅度被减免；④ 低速（如 10 km/h）轻碰也应把生物弹开一小段（无阈值）；⑤ 生物整体表现为**贴地平飞 + 滑行**而非抛物线（原版 0.4 上抛上限所致）——若不符合预期需显式加大垂直分量；⑥ 多人下确认生物在客户端也是被"发射"出去而不是先飞后回弹（验证仅服务端结算 + hasImpulse 同步是否够快）。
- ⚠️ **潜在风险**：27.8 m/s 的水平速度会把生物甩进方块/墙里或挤出世界边缘外的地形，且滑行距离可能很远；因不产生抬升，不会有摔落伤害兜底。若实际表现过于夸张，可按"设上限"或"缩放系数"回调。

**未做（明确不在本次范围）**：击退幅度上限/缩放（用户选了无上限）；显式加大上抛（用户选了"小幅"）；把击退也施加给**玩家以外的非生物实体**（用户说的是"生物"）；载具撞生物时自身掉血/掉速。

### 修正（同一天）：击退强度错了 20 倍 —— m/s 与 格/tick 单位混淆

**反馈（用户）**：击退效果太强了。

**根因**：`VehicleWheelEntity.speed` 的单位是 **m/s**（证据：`horizontalDisplacement()` 用的是 `this.speed * DT`，`DT = 1.0/20.0` 秒/tick，且 `maxSpeed` 来自 `powertrain.topSpeedMs()`、HUD 用 `speed*3.6` 显示 km/h）；而 MC 的 `LivingEntity.knockback(strength, …)` 与 `setDeltaMovement` 的单位是**格/tick**。上一轮把 `this.speed` 直接当 strength 传入，等于强了 **20 倍**：100 km/h 本应是 `27.78 × DT = 1.389` 格/tick（地面推开约 **3 格**），实际给了 27.78 格/tick（约 61 格）。

**改动**（`VehicleWheelEntity.knockbackFromImpact`）：
- 强度改为 `this.speed * DT`，与 `horizontalDisplacement` 用同一个换算；`x/z` 只提供方向（`knockback()` 内部会 normalize），所以传单位方向 `(-dirX, -dirZ)` 即可，去掉了原先为了算方向而乘 `this.speed` 的 `vx/vz`。
- 空转判断简化成 `this.speed < 0.01`（m/s）。
- 注释补上 UNITS 段，明确"`this.speed` 是 m/s、`knockback` 的 strength 与 `setDeltaMovement` 是格/tick，直接用 m/s 会强 20 倍"，避免以后再踩。
- `docs/m12datasample.md` 的击退条目同步写入单位换算与实测推距（100 km/h：地面约 3 格、空中约 15 格）。

**换算后的实际量级**（供调参参考）：50 km/h → 1.53 格；20 km/h → 0.61 格；10 km/h → 0.31 格（地面目标，含摩擦 0.546/tick 的衰减）。空中目标的阻力只有 0.91/tick，同样速度会飞约 5 倍远。

**保留的取舍**：目标速度仍先清零（否则原版 knockback 会把它减半，就不是 1:1）。单位修正后这个取舍的副作用更明显了：低速（如 10 km/h → 0.31 格/tick ≈ 6 m/s 当量）轻碰时，会把正在跑的生物自身动量（约 0.23 格/tick）一并覆盖成载具方向的推力，表现为"被轻轻蹭到就被按着走"。若认为这个手感不对，两个一行级的选项：不清零（放弃严格 1:1，改为"目标原速一半 + 载具速度"）、或给低速段加阈值。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。⚠️ **未在游戏内验证**。待确认：100 km/h 撞生物应被推开约 3 格（而非上一版那种夸张的飞出场外）；20 km/h 只有约半格；空中被撞的生物会飞得明显更远。

### 修正（同一天）：击退改回纯原版 `knockback()`，去掉清零

**反馈（用户）**：不清零更自然（"目标原速一半 + 载具速度"）；清零会让生物被黏在车上；**尽量使用原版击退**。

**改动**（`VehicleWheelEntity.knockbackFromImpact`）：删掉 `living.setDeltaMovement(Vec3.ZERO)`，直接 `living.knockback(this.speed * DT, -dirX, -dirZ)`——不再覆盖目标自身当前的运动。注释同步更新，并把"门面理由"写清：符号沿用原版对投射物的约定、UNITS 说明（m/s vs 格/tick）、以及只有 `knockback()`（而非 `Entity.setDeltaMovement`）会设 `hasImpulse`。

**⚠️ 但要如实说明：清零并不是"黏在车上"的原因。** 代入核实过的公式 `final = 现有速度/2 − normalize(x,z)×strength`：

| 情形 | 结果 |
| --- | --- |
| 上一版（清零） | `final = d̂ × s` |
| 本版（不清零）且目标原本**静止** | `final = 0/2 + d̂ × s = d̂ × s` —— **与清零完全相同** |
| 本版且目标原本在动 | `final = 目标原速/2 + d̂ × s`（更自然，这部分确实变好了） |

也就是说：**对站立目标，改与不改结果一样**。真正的原因是 `s = 车速 × DT` **恰好等于载具自己的每 tick 位移**——目标于是与载具同步移动，被推出车壳后立刻又被追上，反复重新接触，表现为"被推着走/黏一下"。

要让被撞目标真的甩开，必须让冲量**大于**载具位移。最原版的做法是叠加**原版自己用的那个固定冲量**：`strength = 车速 × DT + 0.4` —— 100 km/h 时 1.79 格/tick，比载具位移多 0.4，足以拉开；低速时则由 0.4 主导，正好回到"原版被打一下"的手感。**此改动本轮未做**（会增大冲量，而作者此前对强度敏感），等确认。

**顺带确认**：原版对投射物的约定是 `LivingEntity.hurt` 里 `d0 = -projectile.calculateHorizontalHurtKnockbackDirection(...)`，即传**取反的飞行方向**——与本实现的符号一致。这再次印证 `LargeCaliberBulletEntity` 那处传正号（`living.knockback(0.6, dir.x, dir.z)`）是反的（会把目标推向射手方向）。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。⚠️ **未在游戏内验证**。待确认：① 静止生物被撞后是否仍表现为"被推着走"（按上表分析**会**，需靠 +0.4 那类额外冲量解决）；② 正在奔跑的生物被撞，应保留其一半原速并与载具方向叠加，手感比上一版自然。

### 调整（同一天）：击退冲量 ×1.5 —— 一个系数同时解决"太黏"与"要撞飞"

**需求（用户）**：将推力改为原本的 1.5 倍，要有被撞飞的感觉。

**改动**：新增常量 `IMPACT_KNOCKBACK_SCALE = 1.5`，冲量改为 `this.speed * DT * IMPACT_KNOCKBACK_SCALE`。仍走纯原版 `knockback()`（不清零、受击退抗性、可被 LivingKnockBackEvent 取消）。

**为什么 1.5 这个值正好**：上一轮已经证明"黏车"的成因**不是清零**，而是冲量恰好等于载具自己的每 tick 位移（目标与载具同步移动 → 被推出车壳后又被追上 → 反复接触）。所以：

| 系数 | 冲量与载具位移的关系 | 结果 |
| --- | --- | --- |
| 1.0 | 相等 | 站立目标与载具同步 → "被推着走" |
| **1.5** | **每次多 50%** | **任何速度下都会甩开 → "被撞飞"** |

也就是说乘 1.5 不只是"更用力"，而是**把黏车问题一并消除**——不再需要上一轮提议的"叠加固定 0.4"那种额外项。低速段同样成立（10 km/h 时冲量 0.21 格/tick，仍比载具的 0.14 快 50%）。

**换算后的量级**（地面目标，含 0.546/tick 摩擦衰减）：

| 车速 | 冲量 (格/tick) | 推开距离 |
| --- | --- | --- |
| 100 km/h | 2.08 | **约 4.6 格** |
| 50 km/h | 1.04 | 约 2.3 格 |
| 20 km/h | 0.42 | 约 0.9 格 |
| 10 km/h | 0.21 | 约 0.5 格 |

空中目标的阻力只有 0.91/tick，同样速度飞约 5 倍远（100 km/h ≈ **23 格**）。系数在 Java 常量里，随时可再调。

**未改（可能仍是"撞飞"感的缺口）**：上抛仍是原版**地面 0.4 格/tick 的上限**（≈0.8 cm 抬升，几乎不可见），所以目前的表现是**强力贴地平飞 + 长距离滑行**，不是抛物线滞空。若"撞飞"指的是要有**滞空弧线**，需要显式加大垂直分量（原版 `knockback()` 会把地面目标的上抛压到 0.4，只靠它做不到）——等确认。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。⚠️ **未在游戏内验证**。待确认：① 100 km/h 撞生物应被推开约 4~5 格且**不再贴着车走**；② 20 km/h 轻碰约 1 格；③ 生物是否只是"贴地平飞"，需不需要滞空弧线。
