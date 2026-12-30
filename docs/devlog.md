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

---

### 2026-10-01 — 引擎音效系统（分层采样 + 零注册）

**需求（用户）**：实现两个 V8 引擎（`carengine_v8` / `dieselengine_v8`）的声音系统，音频文件已放入内容包。

**背景**：`docs/powertrain.md` §10 当时明确记着"整个音效系统都不存在（无 `SoundEvent`、无 `sounds.json`、无 `.ogg`）"，`RPM` 同步是它的前置，已落地。这是项目第一个音效系统。

**设计决策**：
- **分层采样**而非"单循环变速播放"。后者是整体频谱等比缩放、音色不变，听感像割草机；包提供五个递增转速下实录的循环，音色随转速自然变化，运行时只做相邻两层的交叉淡入淡出 + 温和全域变调填缝。
- **零注册**：包只需把 `.ogg` 放进引擎 JSON 指定的目录，不需要 `sounds.json`，也不需要把音频复制到模组命名空间。做法是**重写 `SoundInstance.resolve()`** 直接把构造好的 `Sound` 交给声音引擎，绕过 `SoundManager` 的注册表查找。
- **载荷由转速变化率反推**（油门未同步），按转速区间归一化 → 与挡位无关 → 车夫端（本地预测）与旁观端（只拿同步 rpm）结果一致，**无需新增网络包**。

**踩到的两个坑（都静默无声、不报错，已写入 docs/engine-sound.md §4.1）**：
1. **`Sound` 要的是「声音 ID」，不是「文件路径」**。`Sound.getPath()` 内部会拼 `"sounds/" + 路径 + ".ogg"`，直接给文件路径会变成 `sounds/sounds/...ogg.ogg`。因此解析后的层同时保存 `id`（喂 `Sound`）与 `file`（查存在性）。
2. **音量 0 的声道会被原版丢弃**。`SoundEngine.play()` 对 `volume == 0 && !canStartSilent()` 直接 `return`，而交叉淡入淡出必然让多数层音量恰为 0，加上"先入队、下一 tick 才消费"的时序 → 那些层永远拿不到声道。**症状：只有 `idle` 一层有声，车一开起来就完全静音。** 修法是覆盖 `canStartSilent()` 返回 `true`。
   排查手段：临时插桩打印 `SoundManager.isActive()` 的逐声道标志位，修复前 `A----`、修复后 `AAAAA`。

**数据格式**（用户后续把 `sound` 从字符串改为对象并要求按此实现）：

```json
"sound": {
  "file":    "default_vehicle:sounds/appearance/v8",
  "volume":  0.7,
  "idle": 0.1, "low": 0.4, "medium": 0.7, "high": 0.9, "redline": 1.1
}
```

- `volume`：本引擎总增益（与混音器调音相乘）。
- 五个层位：**各层在转速轴上的中心位置，以 0 转速为 0、红线为 1**（**不是**从怠速算起）。按用户定义实现，`rev = rpm / redline`。允许 >1/<0。
- ⚠️ 用户当前 `redline: 1.1` > 1，而 `rev` 上限为 1.0，因此红线处 `redline.ogg` 只占约 25% 权重、与 `high` 混合，**永远不会独占**。若想让红线处是纯 redline 采样，改成 `1.0`。已向用户说明。

**同时修掉的错误**：用户手改的两个 V8 JSON 的 `sound` 对象**缺闭合 `}`**（carengine 还缺后续逗号），文件当时是无效 JSON —— 后果不只是没声音，而是**整个引擎配件解析失败**。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；11 个引擎 JSON 全部通过 JSON 解析校验；层位换算与混音权重逐档手算核对。**真机验证**：修复坑 2 后以临时探针跑客户端确认五层声道全部获得（`AAAAA`），随后移除全部诊断代码。**未做主观试听**（换挡过渡是否平滑、怠速抖动是否合适仍待用户确认）。

---

### 2026-10-01 — 换挡动力中断改为完全断油（`SHIFT_TORQUE_SCALE` 0.35 → 0.0）

**需求（用户）**：`shift time` 期间推力下降到 **0**，而不是原来的 35%。

**改动**：`Powertrain.SHIFT_TORQUE_SCALE` 由 `0.35` 改为 `0.0`。运行时（`VehicleWheelEntity.forwardDriveAccel`）与设计台的 0-100 无头仿真（`Powertrain.timeToSpeed`）共用该常量，因此两边自动保持一致。

**影响与权衡**：换挡期间是**纯损失**（车只靠惯性滑行），所以 `shift time` 对加速的影响比过去大得多。想让换挡变轻快应当把它调**小**（现代双离合方向），而不是保留部分推力。文档中的量级（§7 各引擎 0-100 表）是在旧的 35% 下测的，**改后这些数字会变慢**，尚未重测。

**历史说明**：devlog 上方 2026-09-10 的条目记录的是当时的 35%，保留不改（历史即历史）。

---

### 2026-10-04 — 引擎音效扩到 6 层（新增 `max`）+ 层位重排

**需求（用户）**：把 V8 的 `sound` 改为六层，并给出新的层位。

**改动**：
- `EngineSoundSpec.LAYER_NAMES` 由 `{idle, low, medium, high, redline}` 改为
  `{idle, low, medium, high, max, redline}` —— 新增的 `max` 插在 `high` 与 `redline` 之间，覆盖"红线前最后一段"。
  新增音频文件 `max.ogg`（已校验：合法 Ogg Vorbis、48kHz 立体声）。
- `EngineSoundSpec.DEFAULT_KNOTS` 同步改为 `{0.10, 0.30, 0.50, 0.70, 0.90, 1.00}`（首尾落在两端）。
- 解析与混音代码**本来就是按层数遍历的**（`parseEngineSound` 按层名逐个读键、混音器按 `spec.layers()` 走），
  所以这次适配只动了层名表与默认值 + 文档，**没有改混音逻辑**。

**用户新层位**（`carengine_v8` / `dieselengine_v8`，两者相同）：

```json
"idle": 0.1, "low": 0.3, "medium": 0.5, "high": 0.7, "max": 0.9, "redline": 1.0
```

**这同时解决了上一轮留下的问题**：上一版 `redline` 写的是 `1.1` > 1，而 `rev` 上限为 1.0，导致红线处 `redline.ogg`
只占约 25% 权重、永不独占。现在首尾取 `0.1` 与 `1.0`，**每个层位点上都是该层独占**，层与层之间平滑过渡。
新层位也不再挤在低转速侧：0.1→0.9 均匀铺满，红线正好落在 `1.0`。

**顺带注意（不属于本次改动）**：用户把所有变速箱的 `"shift time"` 从 4 改成了 10（`trans_ele` 为 0），
这是对上一轮"换挡完全断油"的连带调整 —— 断油后换挡时长成为纯损失，需要重新权衡。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；6 个 `.ogg` 全部校验为合法 Vorbis；两个 V8 JSON 通过 JSON 解析校验；
`max` 键能被"按层名逐个读键"的解析器正确取到。**未做真机试听**。

---

### 2026-10-04 — 换挡 blip（脱开空转）+ 引擎声音转速缓动

**需求（用户）**：
1. 换挡时引擎应该"空转达到最高转速，等 `shift time` 结束后再降到较低值"，当时**没有空转感**；
2. 换挡时**引擎声音不平滑**，应该像 HUD 指针一样平滑过渡。

#### (1) 换挡 blip

**根因**：`displayRpm` 恒由「轮速 ÷ 齿比」推导；`updateGear()` 一改 `gear`，转速**瞬间**掉到新挡值，中间没有脱开空转那一段。而"脱开负载自由升转"的逻辑（`airborneRpm`）早已存在，只是被 `grounded` 挡住。

**改动**：
- `Powertrain.shiftRpm(throttle, from, dt)` —— 新增，与 `airborneRpm` 同一套一阶滞后，时间常数更快（`SHIFT_BLIP_SPINUP_SECONDS = 0.18 s`）。
- `VehicleWheelEntity.preShiftRpm` —— 在 `updateGear()` 改挡**之前**锁存起点（改挡后 `rpmAt(速度,新挡)` 已是低值，拿它当起点会"先掉后升"）。
- `updateEngineSpeed()` 三态：换挡中 → blip；接地 → 轮速；腾空 → 油门空转。
- **顺带修掉一个必须修的坑**：接地那次调用原本传的是字面量 `0.0`（以前不需要油门），现改传 `driver.zza`，否则"按油门大小决定升转速率"根本无从谈起。
- boost 按用户要求跟随 `displayRpm`，所以 blip 期间也会起压（用户明确选择"要"跟着涨，代价是削弱了换挡掉压特性）。

**关键发现（未预期）**：用真实 `Powertrain` 类做无头跑测后发现，**这套引擎的换挡点正好在断油转速上，没有上升余量**：

```
idle=800 redline=7000 powerPeak=7000 (shift-up rpm)
upshift 1->2 at 34.1 km/h : rpm 7000 -> 5169  (headroom to redline: +0)
upshift 2->3 at 46.2 km/h : rpm 7000 -> 5153  (headroom: +0)
```

原因是升挡转速取自扭矩曲线**功率峰值**，而 V8 的功率到红线仍在涨（4000 rpm/420 N·m = 1.68 MW vs 6500 rpm/330 N·m = 2.15 MW），于是 `powerPeakRpm()` 被 `Math.min(.., redline)` 钳到 7000。**换挡点 = 红线 ⇒ blip 只能表现为"平压在 7000 然后掉到 5169"，看不到上升。**
对功率峰值低于红线的引擎（V12：峰值 6000 / 红线 7300）blip 才有真实上升。已向用户说明，并提出三个方案（保持现状 / 加断油抖动 / 降低换挡点）待其决定。

#### (2) 声音转速缓动（用户后续要求，已实施）

**根因**：音效混音器直接读**原始** `displayRpm`，所以换挡那一下单 tick 掉 1831 转会让声音**硬切**（"咔"一声）；而 HUD 指针走的是指数缓动，所以**看到的比听到的顺**。

**改动**：混音器改为读**缓动后**的转速：

```java
active.mixRpm += ((float) liveRpm - active.mixRpm) * RPM_EASE;   // RPM_EASE = 0.45
```

`RPM_EASE` **刻意取与 HUD 指针相同的常数**（`HaloOmniMotiveClient.GAUGE_FRAME_EASE = 0.45`），保证耳朵与眼睛听到/看到同一个故事、不会各自漂移。首 tick 直接取读数值（不从 0 扫上来）；**载荷仍用原始读数**算（它是转速变化率，缓动它会抹掉"发动机在较劲"这个信息）。

**实测**（无头探针）：

| 场景 | 结果 |
| --- | --- |
| 换挡 7000 → 5169（单 tick 阶跃） | 约 **7 tick（0.35 s）**扫完，与指针一致 |
| 正常加速 200 rpm/tick | 稳态滞后约 **240 rpm（3.4%）**，听不出延迟 |

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。blip 与缓动都用真实/等价代码做过无头数值验证。**未做真机试听**。

**文档**：powertrain.md 新增 §2.4（换挡 blip，含"换挡点在红线上所以看不到上升"的说明）；原 §2.4 倒挡 → §2.5、原 §2.5 轮胎半径 → §2.6，并同步修正了 4 处跨文档引用（m12-animation.md、new-physics.md ×2、powertrain.md 内部 ×2）。engine-sound.md 新增 §3.3（转速平滑）。

---

### 2026-10-04 — 换挡音效 `shift.ogg`

**需求（用户）**：适配换挡音效。

**素材**：用户新增 `sounds/appearance/v8/shift.ogg`（已校验：合法 Ogg Vorbis、**单声道** 48kHz、约 **0.83 s**）——由时长与体积可判断是**一次性短音效**，不是循环层。

**改动**：
- `EngineSoundSpec` 增加 `shift` 字段（可空）与 `shiftId`/`shiftFile` 换算；`resolved(...)` 多收一个 `shiftPresent`，按文件是否存在决定保留或丢弃。`isEmpty()` **不计** shift，这样只放了 shift.ogg 的包不会去转一套引擎混音。
- 新增 `ShiftSoundInstance`：与 `EngineSoundInstance` 同一套"自建 `Sound` + 重写 `resolve()`"手法（所以仍然零注册、不需要 sounds.json），但**不循环、不是 `TickableSoundInstance`、不与转速混音挂钩**——它是一次性事件音，锚定在换挡发生的位置。
- `VehicleWheelEntity` 暴露 `getShiftTimer()` / `getGear()`（都是已有字段的只读访问）。
- `EngineSoundManager` 新增 `updateShiftSounds()`：观察 `shiftTimer` 的**上升沿**触发，并回收已播完的一次性声道。

**为什么用 `shiftTimer` 的上升沿做触发**：这个值纯由车速推导（powertrain.md §2.3），因此**每个客户端都能独立且一致地判断换挡时刻，无需新增网络包**——与引擎音效"只读既有同步字段"的既有原则一致。用齿轮变化判断也可以，但 `shiftTimer` 上升同时表达了"换挡刚开始"，语义更准。

**升/降挡区分**：只有一个采样，所以降挡时把音高乘以 `SHIFT_PITCH_DOWN = 0.92`，避免升挡与降挡听感完全相同。

**触发点选择**：定在换挡**开始**（挡位刚变、离合脱开）而非结束 —— 机械结合声属于换挡动作的起点。已在文档中标注，若想要"接合"听感可改为在 `shiftTimer` 归零时触发。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`shift.ogg` 经头部校验确认格式合法、可被 `SoundBufferLibrary` 解码。**未做真机试听**（触发时机是否自然、音量是否合适待用户确认）。

---

### 2026-10-04 — 修正：换挡掉转"太小"（RPM_EASE 0.45 → 0.7）

**问题（用户）**：换挡时掉的转速太少。问掉转量由什么决定。

**分析结论**：
1. **物理掉转量由齿比决定**，公式 `换挡后 = 换挡点 × (新挡总齿比 / 旧挡总齿比)`。`trans_12sp` 的 1→2 是 `7000 × 2.88/3.90 = 5169`，即**掉 1831 转（26%）**。四个变速箱的 1→2 齿比相同，所以掉转比例几乎一致 —— **不是齿比问题**。
2. **真正的原因是上一轮加的转速缓动把幅度吃掉了**（`RPM_EASE = 0.45`）。缓动要 8 tick 才落到 1% 以内，而换挡窗口只有 10 tick；车还没等它掉完就又开始加速，于是那 1831 转里**有一大半根本没播出来**：

| tick | 实际转速 | 0.45 时声音读到 |
| --- | --- | --- |
| 10（刚掉完） | 5169 | **6176（只掉了 45%）** |
| 11 | 5169 | 5723 |
| 12 | 5169 | 5474 |

3. 次要因素：音高只映射到 `0.94 → 1.10`（全转速范围仅 17%），所以 26% 的掉转只对应约 3.5% 的音高变化，耳朵听不出来。**该问题未处理**（用户只选了 A）。

**改动**：`EngineSoundManager.RPM_EASE` 与 `HaloOmniMotiveClient.GAUGE_FRAME_EASE` **同步** 0.45 → **0.7**（两者刻意共用同一常数，保证耳朵与眼睛一致）。改后 4 tick 内落到 1% 以内，完整掉落落在换挡窗口内。

**这是一个真实的权衡，已写入文档警示**：调大 → 更利落但过大最终会"咔"；调小 → 变糊**且掉转被吃掉**。

**未做（备选方案 B）**：放大音高随转速的变化范围（如让音高随 `rev` 覆盖 0.80→1.25，使 26% 掉转 ≈ 12% 音高下降），用户本轮未选。

**验证**：无头探针实测对比 0.45 与 0.7 的收敛曲线；`./gradlew build` **BUILD SUCCESSFUL**。**未做真机试听**。

---

### 2026-10-04 — 音效层间过渡：等功率交叉淡化 + 每层音高对齐（自动适配层位间距）

**需求（用户）**：不同音效（层）之间的过渡不够平滑真实，问如何更真实。

**诊断（均用无头数值验证）**：
1. **线性交叉淡化让每次换层凹陷约 3 dB**。两层互不相关的循环按线性权重叠加时，合成幅度 = `√((1-m)² + m²)`，在 50/50 处只有 **0.707（−3 dB）**；mix=0.3 时 −24%。听感就是过层时"软一下"。**这是"不平滑"的主因。**
2. **两层共用同一个音高值**，必然各错一半。失谐量随层位间距线性增大：间距 0.1 → 1.65%、0.2 → 3.35%、极不均匀的 3 层布局（0.45）→ **7.59%**。而且**每跨过一个层位就摆动一次**。
3. 每个瞬间只有 2 层参与、非相邻层直接归零，音色是逐点插值而非连续演化（**本轮未处理**，即方案 C）。

**改动 A — 等功率交叉淡化**：
权重由线性改为 `cos/sin`（等价 `sqrt`），使 `w₁² + w₂² ≡ 1`，**合成总幅度恒为 1**，凹陷消失。
> 实现中我一度把权重再除以中间值做了"归一化"，结果**反而把整体恒定压低 29%**——正是要修的那个 bug。无头探针立刻暴露了它，已改为不归一化的标准等功率对。记录此事因为这类"看起来更严谨的多余一步"很容易再犯。
> 注意等功率保证的是**合成总量**恒定；单个循环在正中间仍经过 0.707，这是淡化不相关素材的固有性质。

**改动 B — 每层对齐到同一条音高曲线（自动适配）**：
新增 `pack/model/PitchCurve.java`（纯数学，无 MC 依赖，两端共用）：`P(rev) = MIN + (MAX-MIN)×rev`。每层音高 = `P(rev) × [P(rev) / P(该层层位)]`。
因为参考值 `P(该层层位)` **只取决于该层自己的层位**，所以修正是**自动适配**的 —— 不需要知道包里层位间距。
`EngineSoundSpec.resolved(...)` 顺手把该参考值烘焙进 `Layer.pitchRef`，客户端混音器无需任何布局知识。

实测（旧失谐 → 新）：

| 层位布局 | 间距 | 旧 | 新 |
| --- | --- | --- | --- |
| 内置包 `0.1/0.3/0.5/0.7/0.9/1.0` | 0.2（末段 0.1） | 3.35% | **0.00%** |
| 均匀 0.18 / 均匀 0.20 | 0.18 / 0.20 | 3.01% / 3.40% | **0.00%** |
| 仅 3 层 `0.05/0.50/0.95` | 0.45 | 7.59% | **0.00%** |
| 7 层密集 0.10 | 0.10 | 1.65% | **0.00%** |

层位点上音高**连续**（实测台阶 < 0.0004）。

**未做（方案 C：多层核平滑）与 D（机械抖动等细节）**：经与用户确认，先做 A+B 建立正确基线，C/D 待试听后决定。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；A 与 B 均以无头探针逐项验证（含 5 种层位布局的自动适配）。**未做真机试听**（听感验收仍待用户）。

---

### 2026-10-04 — 方案 C（核平滑）与 D（机械抖动）+ 断油限转器

**需求（用户）**：① 层间过渡不够平滑真实，要求"全做"（即 C+D）；② 到达红线时（尤其空转）应当"闪一闪"。

#### C — 核平滑（多层参与）

由「相邻 2 层线性插值」改为**以当前转速为中心的高斯核**，所有层按距离加权，再做**等功率归一化**。
自动适配：层位密集自动多参与、稀疏自动少参与，无需知道包的层位间距。

**这里有一段走错路、必须记录**：

1. 先按 **max 归一化**（让主层永远满音量），实测**总响度在整个转速范围摆动 3.6 dB** —— 比原本要修的 3 dB 凹陷更糟（等于用一个更响的问题换掉原问题）。
2. 再扫 σ 与归一化方案，才发现**真正的矛盾**：「响度恒定」与「主层保持满音量」在多层叠加时**数学上互斥** —— 恒定总功率必然把每个参与者按 `√(参与者数)` 压低。
3. 最终选**纯等功率 + σ = 0.12**。等功率下响度波动 **0.00 dB**，主层在混音中为 −3 dB ——**与原来两层实现完全相同，因此没有退化**；核只是**额外增加**了参与层（实测平均 2.5 层 vs 原来恒定 2.0）。

σ 扫描结论：0.20 → 平均 3.8 层，会把怠速采样混进中转速（音色明显错）；0.08 → 退回两层插值。0.12 是实测平衡点。

#### D — 机械抖动

`JITTER_DEPTH = 1.5%` / `JITTER_HZ = 6.3` / `JITTER_RATE = 0.7`，作用在**音高**上（不动游戏 rpm）。频率刻意低于 20 Hz 的 tick 率避免混叠；幅度由**缓慢漂移的随机值**调制（每 tick 重掷在 20 Hz 下就是白噪声）。
**层间电平匹配未做** —— 需要离线解码分析各 `.ogg` 的真实 RMS，当前环境没有解码器；已向用户说明可做成可选数据字段。

#### 断油限转器（红线的"闪烁"）

`displayRpm` 到红线后不再钉住，改为 `VehicleWheelEntity.revLimiter` 的**占空比开关**：4 Hz、占空比 0.4（3 tick 断油滑落 + 5 tick 恢复），深度为红线的 5%（V8 即 6650 ↔ 7000）。

**参数为什么不是真车的 8–12 Hz**：受两个采样限制，**两个都必须考虑**：
1. **游戏 tick 是 20 Hz**：9.5 Hz 只有 **2.1 采样/周期**，已越过可表示上限，波形**混叠成错误图案**；
2. **音效还有转速缓动**（0.7/tick ≈ **4 Hz 低通**）。

所以 9.5 Hz 会**既混叠、又被缓动抹掉**，听感几乎什么都不剩。改 4 Hz 后两项都落到可承载范围。实测：转速表摆幅 350 rpm，**音效实际收到 241 rpm（保留 69%）**。
（这一版我先按 9.5 Hz 写了并已通过编译，是无头探针测出 2.1 采样/周期后才回头改的 —— 记录此事因为"照搬真车数值"在这里必然踩坑。）

与 blip 一样**只影响观感与声音，绝不影响推力**。

#### 文档

powertrain.md 新增 §2.4（blip）与 §2.5（限转器），**原 §2.4 倒挡 → §2.6、原 §2.5 轮胎半径 → §2.7**，并同步修正了 **8 处内文引用 + 2 处代码注释 + 3 处跨文档引用**（new-physics.md ×2、m12-animation.md）。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；C 的等功率/层数/自动适配、D 的频率、限转器的采样与缓动衰减全部以无头探针量化验证。**未做真机试听**。

---

### 2026-10-04 — 底盘一次性音效 + 摔落伤害

**需求（用户）**：① 落实底盘受伤 / 摔落 / 撞击音效（列表随机）；② 让载具**正常受到摔落伤害**；③ 落实轮胎打滑、刹车音效（**仅在触发时播放一次**，列表随机）。

**素材**：用户新增 `appearance/{hit 12, crash 4, break 2}`（其中 `hit/crash1-4` 与 `crash/` 内容相同，`hit/` 里的 12 个才是完整素材池；`break/` 目前未被引用）。已离线分析（RMS −16~−30 dBFS，属一次性音效）。

#### 数据

底盘 JSON 新增 `sound` 对象（`ChassisSoundSpec`）：`fall` / `crash` / `skid` / `brake` 各是**一个目录**，`hurt` 是**加权目录列表** `{persent, file}`。

**"列表随机"落在目录上**：系统枚举目录里的所有 `.ogg` 随机挑一个，因此加变化只需多丢文件，**不改数据也不改代码** —— 比在 JSON 里逐个列文件更符合本模组"包只提供数据"的方向。目录不存在/为空即静音，所以可以逐个目录补齐。

`hurt` 的加权选择实测：authored `0.05 : 1` → **4.86% : 95.14%**（20 万次），退化用例（空列表 / 全零 / 负权重）都不会抛异常也不会误选。

#### 为什么音效在**客户端**判定

常规做法是服务端广播，但**这里行不通**：包的音频**没有注册进任何 `sounds.json`**，而服务端广播走原版客户端的处理器去查注册表 → 查不到 → **静默丢弃**（这正是本系统当初重写 `resolve()` 的原因）。所以事件改为客户端本地判定 + 自建 `Sound` 播放（沿用 `ShiftSoundInstance` 的手法）。

成立的理由：触发这些事件的物理（下落速度、`move()` 碰撞、油门）**两端都有**。唯一客户端看不到的是**伤害值**（服务端权威），所以音效只依据**检测到的事件**，从不依赖伤害数字。
为此在实体上加了 take-and-clear 的事件出口：`consumeImpactSpeed()` / `consumeLandingSpeed()` / `isDrifting()` / `isWallSliding()` / `isBraking()`。

**一处必须小心的地方**：这些事件是 take-and-clear 的，所以 `VehicleSoundManager` **无条件先消费**、之后才做距离判断 —— 否则远处发生的事件会滞留，等玩家开回来时**响一声过期的撞击**。

**已知限制（已写入文档）**：`skid` / `brake` 依赖**本地物理预测**，因此只有驾驶者听得到（远程载具物理冻结、按同步值插值）。撞击与落地不受影响。

#### 摔落伤害（此前完全没有）

```
落地速度 < 6 m/s            → 无伤害
伤害 = 0.12 × (v - 6)²
```

用**平方**：落地吸收的是**能量**（∝ v²），所以"轻落无事、长坠很贵"自然成立，与撞墙的**线性**公式刻意不同。阈值 6 m/s ≈ 1.5 格；V8 约 15 m/s 终端速度 ≈ 10 点伤害。

**顺带完成**：§8「素材质量」实测数据（max/redline 余弦相似度 1.00、high 比 medium 暗、RMS 差 1.64 dB 等）写入 engine-sound.md，并在文首标注"机制正确但素材仍需替换"。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`m12.json` 通过 JSON 校验；加权随机以真实类跑 20 万次验证。**未做真机试听**，`skid`/`brake` 目录（`appearance/skid`、`appearance/brake`）**尚无素材**，放入 `.ogg` 即自动生效。

---

### 2026-10-04 — 补充：轮胎音效改由**轮胎配件**提供（发现的形状冲突）

**发现**：用户随后把 `sound` 块也加到了**轮胎配件**上（`wheel_*.json`，指向 `appearance/break`），而 `sound` 这个键**已经被引擎占用** —— 引擎用它描述循环层（`idle`/`low`/…），轮胎用它描述一次性音效目录。同一个键两种含义。

**处理**：按**块的形状**区分，而不是按配件类型 —— 只要 `sound` 里出现任一层位键（`EngineSoundSpec.knotKey`）就归引擎（`EngineSoundSpec`），否则归一次性音效（`PartSoundSpec`）。这样两种用法永不冲突，且第三方包无论把 `sound` 写在哪类配件上都能被正确理解。

**轮胎音效的归属**：轮胎才是打滑/刹车声的来源，所以
- 新增 `PartSoundSpec`（`file` 通用目录 + `volume` + `skid`/`brake`/`break` 可选覆盖）；
- 实体新增 `getTireSound()`（取已装配 `wheel` 配件的 `partSound`）；
- `VehicleSoundManager` 的**打滑/刹车优先用轮胎目录、回退到底盘**，撞击/摔落仍走底盘。于是"不同轮胎不同胎响"自然成立。

**顺带确认**：用户同时补了 `appearance/v12` 六层 + `shift.ogg`，`carengine_v12`/`dieselengine_v12` 已指向它 —— **无需改代码**（层名表与解析器本来就是按层名遍历的），已核验其 `sound` 键集合与 V8 完全一致。

**路径核验**：逐个目录确认文件数（`hit` 12、`crash` 4、`break` 2、`skid` 0、`brake` 0），并验证 `file → id → Sound.getPath()` 往返一致（`.../hit/hit1.ogg` ↔ `default_vehicle:appearance/hit/hit1`）。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。**未做真机试听**。

---

### 2026-10-04 — 修正：打滑/刹车音效**就是**轮胎配件上的那一个目录

**用户澄清**：刹车和打滑的音效就是轮胎里的 `sound`（即 `appearance/break`），不要单独的 `skid`/`brake` 目录。

**据此简化**（去掉我上一轮多加的、用不上的机制）：
- `ChassisSoundSpec` 去掉 `skid` / `brake` 字段 —— 底盘 `sound` 现在只管 **`fall` / `crash` / `hurt`**（撞击与摔落是**车体**属性）。
- `PartSoundSpec` 从"`file` + `volume` + `skid`/`brake`/`break` 三个可选覆盖"简化为**只有 `file` + `volume`**。
- `m12.json` 删掉 `skid` / `brake` 两个指向不存在目录的键。
- `VehicleSoundManager` 的打滑与刹车**直接读轮胎的 `folder()`**，不再有"回退到底盘"的分支。

**为什么共用一个目录是对的**：轮胎啸叫本来就是同一种声音，无论它是"滑出来"还是"刹到抱死"引起的，所以没有分开的必要，也就没有 per-event 的键要填。每个轮胎配件仍可各有 `file`，所以"换轮胎就换胎响"依然成立。

**顺带的行为说明**（已写入文档）：刹车声在**踩下刹车那一 tick** 触发（按键上升沿，12 tick 冷却），不是每 tick；打滑在**甩尾或贴墙滑行**且车速 ≥ 5 m/s 时触发（同样 12 tick 冷却）。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；确认无残留引用（`skidFolder` / `brakeFolder` / `optionalFolder` 等已全部移除）。**未做真机试听**。

---

### 2026-10-04 — 打滑改为循环 + 淡出，并取消刹车音效

**需求（用户）**：取消刹车音效、只保留打滑；打滑状态结束后应停止播放，且**停止时做淡出**。

**改动**：
- **删除刹车音效**：`BRAKE_*` 常量、`State.brakeCooldown`/`braking`、每按一次触发的逻辑，以及实体上为此加的 `brakingInput` 字段与 `isBraking()` 访问器全部移除（已确认无残留引用）。`m12.json` 里那两个空目录键此前也已去掉。
- **打滑从"一次性"改为"跟随状态的循环"**：新增 `SkidSoundInstance`（`AbstractTickableSoundInstance`）。
  - 打滑开始时从目录随机挑一个 `.ogg` **开始循环**；
  - 抓地恢复 / 停下 / 离地时调 `beginFadeOut()`，**6 tick 线性衰减到 0** 再 `stop()`。
  - 位置每 tick 跟随车辆（打滑是持续音，不像一次性事件锚定在原地）。

**为什么必须是循环**：打滑是一个**持续状态**。一次性音效要么滑到一半就没声，要么得按定时器反复重触发 —— 后者听起来是"一顿一顿"。循环 + 跟随状态才能做到**在抓地恢复那一刻正好停下**。

**为什么必须淡出**：把循环音在半个周期上硬切会有"咔"的一声。实测衰减曲线单调到 0（1.2 → 0.96 → 0.72 → 0.48 → 0.24 → 0），第 5 tick 归零并停止。

**过程中修掉的一个泄漏**：状态清理（车辆驶出听觉范围 / 被销毁）原本只是 `STATES.remove(...)`，而那时**声道仍在循环** —— 引用一丢就再也没人能停它，会永久播放。改为先 `release(...)`（触发淡出）再清理；驶出范围的情况保留 state 条目但置空声道，避免每 tick 重新分配。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；淡出曲线以无头探针核验。**未做真机试听**。

---

### 2026-10-04 — 打滑改为**短促重叠 burst**（连续摩擦感）

**需求（用户）**：打滑音效应该**重复播放**、互相叠着，而不是"等一个放完再放下一个"，要有持续摩擦的感觉。

**先量化素材（关键证据）**：用 numpy + soundfile 解码实测 `appearance/break/`：

| 文件 | 时长 | 主体 | 尾巴 | 结论 |
| --- | --- | --- | --- | --- |
| `break1.ogg` | 2.79 s | −16.2 dB | **−27.8 dB** | 尾巴明显衰减 |
| `break2.ogg` | 3.30 s | −17.7 dB | **−30.3 dB** | 尾巴明显衰减 |

**所以"一顿一顿"的根因是素材，不是播放方式**：把这种"一次性取音"直接循环，会约每秒涨起来又落下去（尾巴掉 11~13 dB），接缝处还会爆一下。这正是"等一个放完再放下一个"的听感来源。

**改动**：把一个长循环换成**短促重叠 burst**。
- `SkidSoundInstance` 改成"一个 burst"：**等功率包络**（前半 `sin` 升、后半 `cos` 降），整段寿命 = **2 × 重触发间隔**；
- 于是新 burst 正好在旧 burst 降到 0 时升到 1，**两者始终重叠**；
- 重触发间隔 **6 tick（0.3 s）**、寿命 **12 tick（0.6 s）**，常驻 2 个 burst 在响；
- 打滑结束时所有在响 burst 一起 `beginFadeOut()`（约 5 tick）。

**一次走错并修正**：第一版把 fade 放在 burst 两端（fade-in 3 tick、fade-out 4 tick，中间满音量），结果是**同一时刻只有一个 burst 在响**，音量在 1.20~1.80 之间波动 —— 实测 **3.5 dB ripple**，等于换了个方式继续"一顿一顿"。改成"包络铺满整个 burst + 寿命 = 2×间隔"后，实测 **ripple 0.00 dB**（等功率，能量恒定）。

**根子仍在素材**（已写入文档）：`break*.ogg` 是为"一次性撞击"做的取音，不是为循环做的。**把它们剪成 0.3~0.5 秒的无缝循环**会比任何重触发方案都干净；当前方案是不改素材前提下的近似。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；burst 重叠与包络以无头探针逐 tick 核验（含上面那次 3.5 dB 的返工）。**未做真机试听**。

---

### 2026-10-05 — 打滑改为**进入时响一次**；抽出通用一次性声道

**需求（用户）**：让打滑音效**只在触发打滑时播放一次**。

**改动**：
- 打滑由「持续 burst 重叠」改为**一次性**：只在**打滑状态的上升沿**（`drifting || wallSliding` 由假变真）响一个随机采样；持续期间不再重复，等打滑结束、再次进入才会再响。
- 因此 `SkidSoundInstance`（burst 包络 + 重触发 + 淡出）**整体删除**，相关常量一并移除。

**顺带重构**：`VehicleSoundManager` 里原有一个私有 `ChassisSoundInstance`，而 `ShiftSoundInstance` 里也有一份几乎相同的"自建 `Sound` + 重写 `resolve()`"样板（已是第三处）。抽成共用的 **`PackSoundInstance`**（通用一次性声道：`id` + 目录 + 位置 + 音量/音高），撞击 / 落地 / 打滑三方共用，私有内部类删除。

**反思（值得记住）**：这一轮把上一轮刚建好的 burst 机制整个删掉了。回头看，**在素材本身不是为循环设计的前提下**（实测 `break*.ogg` 是约 3 秒、尾巴衰减 11~13 dB 的一次性取音），"让它持续响"本来就是在跟素材对抗。**"进入时响一次"既贴合素材形态，代码也简单得多** —— 不该一开始就往重触发方向做。下次遇到"声音不够真实"，应优先判断**素材是否支持想要的播放方式**，再决定做多少 DSP。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；确认无残留引用（`SkidSoundInstance` / `ChassisSoundInstance` / `beginFadeOut` / `nextBurstIn` 等全部清除），`client/sound/` 现为 5 个类。**未做真机试听**。

---

### 2026-10-05 — 撤销"换挡空转 blip"，只保留腾空空转

**需求（用户）**：换挡时引擎不应该空转，仅保留腾空时的空转。

**改动**：把换挡 blip **整体撤销**，回到"接地时转速恒由轮速推导"。
- `Powertrain.shiftRpm(...)` 与 `SHIFT_BLIP_SPINUP_SECONDS` 删除；
- `VehicleWheelEntity.preShiftRpm` 字段删除，`updateGear()` 里的锁存、`resolveVehicle()` 与挂载重置里的清零一并去掉；
- `updateEngineSpeed()` 从**三态**回到**两态**：接地 → `rpmAt(速度, 挡)`；腾空 → `airborneRpm(油门, 当前, dt)`。

**换挡仍然平滑，只是不再"轰"一下**：新挡转速是单 tick 阶跃到位（断油转速升挡 7000 → 5169），但 HUD 指针与引擎音效共用同一条指数缓动（`GAUGE_FRAME_EASE` / `RPM_EASE`），所以看到/听到的是约 4 tick 扫过去。**换挡的"顿挫"由扭矩中断表达**（`SHIFT_TORQUE_SCALE = 0.0`），不由转速表达 —— 这与"换挡 = 扭矩中断"的模型也更自洽：既然发动机不脱离车轮，就没有理由空转。

**文档**：powertrain.md §2.4 由"换挡空转"改写为"**换挡期间引擎不空转**"（含"为什么"与历史说明），因此**后续小节编号无需变动**（仍为 §2.5 限转器 / §2.6 倒挡 / §2.7 轮胎半径，无跨文档引用需要改）。同时修正了 §2.5 内一处仍把"换挡 blip 冲顶"列为限转器触发场景的表述。

---

### 2026-10-05 — 修复：掉转速度与换挡时间**不匹配**（缓动绑定换挡窗口）

**需求（用户）**：掉转量是对的，但**经过测试发现换挡时间与掉转速的速度不匹配**，要求确认并给出方案修复。

**确认：问题真实存在，而且是"固定常数"的必然结果。** 实测（`shift time = 10` tick，7000 → 5570）：

| tick | 实际值 | 固定 0.7 的显示/音效 | 剩余断油 |
| --- | --- | --- | --- |
| 1 | 5570 | 5999（掉 70%） | 9 tick |
| 4 | 5570 | **5582（掉 99.2%）** | **6 tick** |
| 10 | 5570 | 5570 | 0 |

即**第 4 tick 就掉完了，之后 6 tick（0.3 s）转速纹丝不动地等断油结束**。缓动速率（固定 `RPM_EASE = 0.7` → 4 tick 收敛）与换挡窗口（10 tick）之间**没有任何联系**，所以必然错位。

**这是同一个坑的第二次**：上一轮把 0.45 调成 0.7 是因为 0.45 **太慢**（8 tick 才收敛，掉转被吃掉）；而 0.7 **太快**（4 tick 收敛，长窗口留空档）。**固定常数无论取多少都只能对某一个 `shift time` 正确**，用户一改 `shift time` 就重新错位。

**方案：把缓动速率从"换挡还剩多少 tick"推导出来**，让扫降恰好在窗口关闭时落到位：

```java
public static float displayEase(int shiftTimer) {
    if (shiftTimer >= MIN_SHIFT_EASE_TICKS) {          // 换挡中：时间常数 = 剩余时间 / 5
        float tau = shiftTimer / 20.0F / 5.0F;         // → 窗口关闭时约 99% 掉完
        return 1.0F - (float) Math.exp(-0.05 / tau);
    }
    return 1.0F - (float) Math.exp(-0.05 / 0.20F);     // 非换挡：固定 0.2 s（= 20 Hz 下的 0.7）
}
```

实测（用真实代码逐 tick 跑）：

| `shift time` | 窗口关闭时掉完 |
| --- | --- |
| 4 tick | 99.1% |
| 6 tick | 99.9% |
| **10 tick** | **100.0%** |
| 20 tick | 100.0% |

**顺带修掉一个更隐蔽的重复缓动**：缓动原本在**两处**各做一遍 —— 实体给 HUD 的 `displayRpm` 是原始值，然后 HUD 的 `tachFrame` 和音效的 `mixRpm` **各自**再缓动一次。虽然两者常数相同、不会互相漂移，但把缓动绑到换挡窗口时，两处各算一遍很容易走偏。

**改为缓动只在实体里做一次**（`VehicleWheelEntity.updateEngineSpeed`），HUD 与混音器**直接读这个已缓动的值**：
- 新增 `Powertrain.displayEase(...)` / `DISPLAY_RESPONSE_SECONDS`（放在 `pack.model`：纯数学，**实体与客户端都要用**，而专用服务端不能加载客户端的 sound 类）；
- HUD：删掉 `GAUGE_FRAME_EASE`，`tachFrame = dialFrame(vehicle)` 直接落帧（帧本身就量化到 57 格，平滑度来自这里）；
- 混音器：删掉 `RPM_EASE`、`Active.mixRpm` / `hasMixRpm`，`rpm = vehicle.getDisplayRpm()`；
- `displayRpm` 同时是同步给旁观者的 `RPM` 字段 → **指针、音效、旁观者读的是同一个数**。

**副产物**：`shift time` 现在同时决定断油时长与掉转快慢，**两者永远对齐**；把 `shift time` 调小，掉转自动变快，不会再留空档。

**文档**：engine-sound.md §3.3 重写（含"固定常数两次踩坑"的对照表与绑定窗口的公式）；powertrain.md §2.4/§2.5 的旧数值与常量名同步更新（`trans_8sp` 的 7000 → **5570**，旧文写的 5169 是 `trans_12sp` 的齿比）。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`displayEase` 用真实代码对 4/6/10/20 tick 四种窗口逐 tick 核验（见上表）；确认 `GAUGE_FRAME_EASE` / `RPM_EASE` / `mixRpm` 全仓库零残留（历史 devlog 条目除外）。**未做真机试听**。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；确认 `preShiftRpm` / `shiftRpm` / `SHIFT_BLIP` 全仓库零残留；`Powertrain` 现只剩 `airborneRpm` 一个自由升转入口。**未做真机试听**。

---

### 2026-10-05 — 引擎音效改为「怠速 + 1..N 平分 + 红线」，并加启动音效与"驾驶位有人才响"

**需求（用户）**：① 引擎音效改为**待机 idle**，之后**一次 1 2 3 4 5 … 到红线 redline 平分**；② 加入**启动音效 start**，在玩家**上车驾驶位**时播放；③ **驾驶位没有玩家时停止播放引擎音效**。

**先看素材（决定了契约）**：用户的 `appearance/v8/` 实际放的是
`idle.ogg` + **`1.ogg`…`10.ogg`** + `redline.ogg` + `shift.ogg` + **`start.ogg`**（全部 10/5 当天新加），
而**旧代码只认固定名** `low`/`medium`/`high`/`max` → **编号层一个都匹配不到**，只有 idle/redline/shift 生效。所以这不是调参，是**契约要改**。

#### (1) 分层契约：编号即位置，不均分不用写数据

层名从「固定六个名字」改为：
- `idle.ogg` —— 怠速，转速轴 **0**
- `1.ogg` `2.ogg` … `N.ogg` —— 运转层，`idle`→`redline` **自动 N+1 等分**（第 k 个在 `k/(N+1)`）
- `redline.ogg` —— 红线，转速轴 **1**

于是 v8 的 10 层 = `idle, 1/11, 2/11 … 10/11, redline`。
**加/减一个编号文件，区间自动重铺**，JSON 里**什么都不用写**（层位键仍在，用于覆盖自动平分；旧名 `low`/`medium`/`high`/`max` 保留为编号 1..4 的别名，所以 v12 的旧命名照常工作）。

**层位语义同时改了**：从「`rpm / redline`（0 转速 = 0）」改为「`(rpm - idle) / (redline - idle)`（**怠速 = 0**）」。这才能让 `idle.ogg` 真正对应"正在怠速"——按旧语义，800 转怠速在 7000 红线引擎上落在 0.11，`idle` 层（层位 0）**永远到不了**，底下 11% 是死区。

#### (2) 启动音效 + 驾驶位有人才运转

- `EngineSoundSpec` 新增 `start`（与 `shift` 并列的一次性音效，`start.ogg`）。
- 实体新增 `hasDriver()`（读 `getControllingPassenger()`，**走已同步的实体数据**，与船同源）与 `getIdleRpm()`。
- 混音器：**驾驶位空着 → 循环声道直接停止**；**上车（上升沿）→ 播一次 `start.ogg` 并重建循环声道**；下车 → 停止；再上车 → 再播一次。点火与"引擎开始运转"是同一件事，两者同时发生。
- 为此 `Active` 新增 `voicesRunning` 标志，用来区分"驾驶位空着"与"循环还没解析出来"——否则每次上车都会重复播 start。

#### (3) 采集过程中抓到的三个真 bug

都是**无头探针**（用真实 `EngineSoundSpec` 代码 + 真实目录文件清单跑）发现的，不是读代码看出来的：

1. **`List.copyOf` 拒绝 null** → `authored()` 直接 NPE。层位为 `null` 是**有意义的**（"该层用自动平分"），所以必须用 `Collections.unmodifiableList`。
2. **`matched[]` 默认 0 = "已找到"** → 连续编号扫描提前 break 后，**没被检查过的槽位仍是 0**，被当成"存在"，把等分分母算大（v8 的层位本该是 1/11，算成 1/25 之前的那一版）。修法：`Arrays.fill(matched, -1)`。
3. **红线被漏掉** → 红线是**最后一个槽位**，而编号扫描一旦遇到空档就 break，于是**永远走不到红线**（`endpointsOnly` 只剩 idle）。修法：编号槽位做连续扫描，**两个端点单独无条件检查**。

另外探针本身也错过一次：我第一版把"期待值"写成 `1/5, 2/5…`，而 `evenStepBand` 对 4 步给的正是 `0.2/0.4/0.6/0.8`（4 步 = 5 段）——**是期待值写错了，不是代码错**。修的是探针。

#### (4) 数据与文档

- `carengine_v12` / `dieselengine_v12`：删掉显式层位 `0.1/0.3/0.5/0.7/0.9/1`（否则会覆盖自动平分，与"平分"的要求矛盾）。v8 本来就没有层位键，正好走自动平分。
- 文档：engine-sound.md §2/§2.1/§2.2 重写（新分层、自动平分、层位改为以怠速为 0）、新增 §2.4（start + 驾驶位生命周期）；attachmentsdatasample.md / architecture.md / overview.md / README.md / roadmap.md 的旧契约描述同步。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；分层与层位以真实代码对 **v8(10 层)、v12(旧名 4 层)、仅端点、单层、中间断档** 五种目录布局逐一核对（见下），并顺带确认"可缓存"判定正确。

| 目录 | 解析结果 |
| --- | --- |
| v8（idle, 1..10, redline） | `idle@0, 1@1/11 … 10@10/11, redline@1` |
| v12（idle, low/max, redline） | `idle@0, low@0.2, medium@0.4, high@0.6, max@0.8, redline@1` |
| 仅 idle + redline | `idle@0, redline@1` |
| 仅 idle + 1 + redline | `idle@0, 1@0.5, redline@1` |
| idle,1,2,**缺3**,4,redline | `idle@0, 1@1/3, 2@2/3, redline@1`（断档在 3 截止，红线仍保留） |

**未做真机试听**。`start.ogg` 已存在（38.9 KB），`v8` 十个编号层齐备，所以这次可以直接试听：上车应听到点火 + 引擎开始怠速，下车引擎立即静音，再上车重新点火。

---

### 2026-10-05 — 点火音效加淡出

**需求（用户）**：给启动音效添加淡出。

**先测样本，确认确实需要**：离线分析 `v8/start.ogg`（3.85 s）：**最后 10% 的 RMS 是 −9.8 dB，与主体 −9.6 dB 几乎相同** —— 也就是这段点火声**不是自然衰减结束的**，靠"文件放完"收尾必然被**硬切**，每次上车尾巴上都会"啪"一声。淡出正是治这个。

**实现**：新增 `FadingOneShotSoundInstance`（可 tick 的一次性声道，与 `PackSoundInstance` 并列）：

| 阶段 | 长度 |
| --- | --- |
| 淡入 | 2 tick（避免起音咔哒） |
| 满音量 | 直到样本末端前 0.75 s |
| **淡出** | **最后 15 tick（0.75 s）线性到 0**，到 0 即 `stop()` |

- 混音器的 `Active` 新增 `startSounds` 列表（点火声可 tick，要 `queueTickingSound` 而非 `play`），淡出完成后自动回收；
- **下车时也会淡出**：熄火会先把在响的点火声 `beginFadeOut()`，而不是连带引擎一起硬停。

**一个必须记录的坑（同一处走了两次错）**：淡出位置由 `START_SAMPLE_SECONDS` 决定，而这个值**必须等于样本的真实长度**，不能用"够大的上限"：

1. 第一版把 `releaseAt` 写成 `时长 − 淡出`，但语义搞反，**整段提前 0.75 s 结束**，把样本尾部截掉了；
2. 发现"更长的样本会被截断"后改成 **10 s 上限**，但那让 3.85 s 的样本**在窗口结束前就自己放完并进入静音** —— **淡出根本没生效**，等于回到硬切。

**结论**：运行时**拿不到 `.ogg` 时长**（`Sound` 只带 id，不带解码音频），所以只能用实测长度，并在文档里写明"换更长的启动音效要同步改这个值"。这是本次唯一需要人工维护的耦合点，已在 `engine-sound.md` §2.4 与代码注释里都标出。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；包络以无头探针逐 tick 核验：

| 样本时长 | 声道寿命 | 淡出起点 | 起音 | 结束 |
| --- | --- | --- | --- | --- |
| **3.85 s（内置）** | 77 tick（= 3.85 s） | 3.10 s | 0.50（淡入，无咔哒） | **0.00，尾巴单调下降** |
| 1.50 s | 30 tick | 0.75 s | 0.50 | 0.00 |
| 0.10 s（极短） | 3 tick | 立即 | 0.50 | 0.00（仍会淡出，不会被跳过） |

并确认声道寿命**不会超过样本长度**（不会出现"音频放完了还在响"）。**未做真机试听**。

---

### 2026-10-05 — 落实踩油门 / 不踩油门的引擎声（`_i` 后缀）

**需求（用户）**：以 `_i` 结尾的为**不踩油门**时的声音，把踩油门与不踩油门的引擎声区分开，**注意平滑切换**；**换挡时（`shift time`）也应是不踩油门的声音**。

**素材**：检查 `appearance/v8/` 发现用户已放了**完整的两套**：`idle/1..10/redline`（19:23–19:30 的新文件，踩油门）+ `idle_i/1_i..10_i/redline_i`（18:07–18:16 的旧文件，不踩油门）。所以这是**每层两版**，不是"另加一层"。

#### 关键设计：两版**共享同一层位**

`_i` 文件是**同一个转速位置**的另一遍录音，所以解析时给两版**同一个 band**：

```
slot k → [ on: <name>.ogg @ band_k , off: <name>_i.ogg @ band_k ]
```

于是混音器做的不是"相邻两层淡化"，而是"**同一位置上两段素材按油门切换**"。`EngineSoundSpec.resolved` 因此改为按**变体对**输出层，混音器再按 band 把两者配成对（`offPartner[]`，构建声道时算一次）。

#### 平滑切换：联合等功率归一化

油门量 `onShare ∈ [0,1]` 按槽位权重拆给两版：`on = w·onShare`、`off = w·(1−onShare)`，然后**两套一起归一化**。实测总能量在**任何 (转速, 油门) 组合下恒为 1**（最大偏差 **6.7e-16**）。

**若不做联合归一化**（只把两套各自归一化），实测中点能量为 **1.17 对两端 2.34** —— 松油门到一半会**掉 3 dB**，"软一下"。这与 §3.1.1 里两层线性淡化凹陷是同一个错误。

#### 换挡 = 不踩油门

`shiftTimer > 0` 时把油门目标直接当 **0**：换挡是**完全断油**（`SHIFT_TORQUE_SCALE = 0`），整个 `shift time` 内引擎确实在滑行。淡化速率**绑定换挡窗口**（复用 `Powertrain.displayEase` 的规则），所以"抬脚"在换挡结束时正好完成，而不是早早回踩。

实测（`shift time = 10`、满油门换挡）：

| tick | 剩余 | ease | mixThrottle | 状态 |
| --- | --- | --- | --- | --- |
| 0 | 10 | 0.393 | 0.607 | 正在换挡（滑行） |
| 2 | 8 | 0.465 | 0.186 | 正在换挡 |
| 4 | 6 | 0.565 | 0.040 | 正在换挡 |
| **8** | 2 | 0.918 | **0.0001** | 已完全滑行 |
| 10 | 0 | 0.221 | 0.221 | 接合，开始回踩 |

非换挡时松油门：0.2 s 时间常数（10 tick 内到 0.08）。

#### 兼容与降级

- **`_i` 逐层可选**：某个位置没有 `_i`，该位置**始终用踩油门版**（松油门时不会变哑），其余位置照常切换；
- 整个目录一个 `_i` 都没有 → 混音器**完全跳过**该淡化（`hasOffThrottle=false`），行为与改动前一致；
- `v12` 没有 `_i`（走旧名），因此自动落入"跳过"分支，不受影响。

#### 其它改动

- 实体新增**同步字段 `THROTTLE`** 与 `getThrottleLevel()`（本地读实时值、远程读同步值，与 `RPM`/`SPEED` 同一套模式）——否则旁观者无法知道驾驶者的油门，踩/松淡化会失效；
- 油门量取"要求引擎做功的那个分量"：前进时取 W，倒车时取 S（倒车的加速踏板），其余为 0，所以**滑行与刹车都算松油门**。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；用真实 `EngineSoundSpec` 对**真实 v8 目录清单**核验配对（12 槽全部配对、band 完全相同），并对全部 (转速 × 油门) 网格核验能量恒为 1，以及换挡/松油门两种时序逐 tick 核验。**未做真机试听**。

---

### 2026-10-05 — 修复：混音"比素材更尖锐、更混乱"（按层校准音高导致层间失谐）

**需求（用户）**：经过测试，声音**比素材尖锐**且**更混乱**，要求分析原因并给出解决方案。

#### 这次不猜，改为**离线渲染混音并测量**

之前那轮我用"层数/失谐"这类**推算**给出结论，用户否决了改动。这次改成把**混音结果本身渲染出来**再测（按真实参数：核宽、音高曲线、抖动，逐层重采样后求和），这样诊断有据。

**第一个反直觉的发现**：混音的**频谱重心反而比素材低**（842 Hz vs 素材 980–1331 Hz，2 kHz 以上占比 7.5% vs 13–21%）。**所以"更尖"不是高频更多** —— 只测整体频谱是查不出来的，我一开始也判断错了方向。

#### 真正的原因：按层校准音高 → 各层以**不同倍率**播放

`该层音高 = P(rev) × [P(rev)/P(该层层位)]` 这句让每一层都"在自己层位上误差为 0"，**但各层因此倍率不同**，而混音器同时播放好几层。实测（rev 居中）：

| 层 | 权重 | 播放倍率 | 相对曲线 |
| --- | --- | --- | --- |
| 3 | 0.11 | ×1.0370 | **+63 音分** |
| 4 | 0.34 | ×1.0219 | +37 |
| 5 | 0.61 | ×1.0072 | +12 |
| 6 | 0.61 | ×0.9929 | −12 |
| 7 | 0.34 | ×0.9791 | −37 |
| 8 | 0.11 | ×0.9656 | **−61 音分** |

**同时发声的 6 层彼此相差 123 音分（超过半音）**。同一段谐波被以差半音的速度叠加 → 拍频/粗糙，听感就是**发尖、发乱**。

量化包络拍频（1–60 Hz 能量）：**按层校准 2.08 → 统一比值 1.33**（完全不动音高的下限是 1.23）。

#### 修法：所有层用**同一个比**值

`该层音高 = P(rev)`（删掉方括号那一项）。层间倍率差 **123 → 0 音分**。

**而且不需要补偿**：循环集**自带音高递进** —— 实测相邻文件基频相差 **150–370 音分**，交接时音高自然就升上去了，曲线只负责再叠一层整体的轻微上扬。

#### 保留记录，防止回退

- `PitchCurve.correction()` **保留但标注"禁止在混音器中使用"**，并写明它为什么错 —— 因为"让每层都精确落在曲线上"听起来非常合理，很容易被再次加回来；
- `Layer.pitchRef` 不再被混音器使用，注释言明；
- engine-sound.md §3.1.2 重写为「统一比值是必须的」+ 那张 123 音分对照表 + "**绝不要回到按层校准**"的警示。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；结论来自把混音**离线渲染后测量**（层倍率差、包络拍频能量、频谱重心），而不是推算。**未做真机试听**。

---

### 2026-10-05 — 混合改为**同时最多 2 段素材**（去掉高斯核）

**需求（用户）**：确认"同时发声 6 层"是否等于同时播 6 个素材；若是，**改为同时最多 2 个**，"不要把一大堆混在一起"。

**确认**：是。实测（层位间距 1/11 = 0.091、核宽 `σ = 0.12`、权重 >0.05 计数）**最坏 6 段素材同时发声**。层位越密，同一个核宽卷进来的层数越多 —— 6 层时代（间距 0.20）只有 ~2 层，换成 12 层后变成 6 层。

**改动**：`kernelWeights` 从"高斯核加权所有层"改为"**只取夹住当前转速的相邻两层**"，`cos/sin` 等功率交叉淡化（`w₀² + w₁² ≡ 1`）：

```java
raw[lower] = cos(t * PI/2);
raw[upper] = sin(t * PI/2);
// 其余层严格为 0
```

`KERNEL_SIGMA` 常量**整个删除** —— 这是个**故意去掉的旋钮**，一旦调宽就会重新叠出多段素材。

**实测对比**：

| | 旧（高斯核 σ=0.12） | 现（2 层） |
| --- | --- | --- |
| 同时发声层数（最坏） | **6 段** | **2 段** |
| 总能量波动 | 0.00 dB | 0.00 dB |
| 包络拍频能量 | 1.09–1.43 | **0.47–1.18（降 11–67%）** |

交接处（层位 5↔6）：`0.455 → (1.000, 0.008)`、`0.500 → (0.707, 0.707)`、`0.545 → (0.008, 1.000)`，**"其它层"整列恒为 0**，总能量恒为 1.000。

**代价（已写入文档）**：只播 2 段时，正在发声的那段在交接中点降到 **−3 dB**（等功率的必然结果）。这是"更干净"换"更少厚度"，而厚度本就该来自素材而非叠加。

**文档**：engine-sound.md §3.1.2 标题改为「所有层用同一个比值」，新增 **§3.1.3「同时只播 2 段素材」**（含 6→2 与拍频能量的对照表、交接数值），§2.2 的"混音规则"改为两层描述，§3.6 明确标注"不再有核宽参数，这是故意去掉的旋钮"。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；层数与拍频用真实权重公式对 101 个转速点核验，拍频能量由**离线渲染后测量**得出。**未做真机试听**。

---

### 2026-10-05 — 修复：声音**断断续续**（2 层混合的两个接缝缺陷）

**需求（用户）**：声音断断续续的，修复。

**这是我上一轮改成 2 层后引入的**，有两个独立缺陷。都用"把混音结果离线渲染/逐 tick 模拟"的方式定位。

#### 缺陷 ① 换对时权重有**硬台阶**（原实现每个层位都"咯"一下）

配对会随转速滑动 `(idle,1) → (1,2) → …`，两对在**交界处都成立**：转速正好在层 5 层位上时，`(4,5)` 里层 4 已淡到 0，`(5,6)` 里层 6 还没开始。

原实现在**层位点**换对 + `cos/sin` 等功率，于是交界处：正在主唱的层从 **0.707 直接跌到 0**，下一对的层从 **0 跳到 0.707** → 每个层位一个硬台阶。实测权重台阶 **1.0000**。

**修法**：在**中点**换对，权重用**线性斜坡 + 等功率校正** `1/√(1-2t+2t²)`：

- 换对瞬间，交接层在两对里**都是 1.00** → 连续；
- 实测台阶 **1.0000 → 0.00089**；
- 全转速能量 **恒为 1.0000（0.00 dB）**，中点两段各 0.707（−3 dB，等功率的必然）。

> 中途还写错过两次校正公式（先 `√(1+2t(1-t))` 造成 −2.5 dB 凹陷，再 `√2/√(...)` 造成整体 +6 dB），**都是探针量出来的**（能量 0.75 / 2.00），不是看出来的。

#### 缺陷 ② 配对**没有迟滞** → 每 tick 反复横跳

转速读数永远在抖动（怠速抖动 / 路面 / 缓动残差）。每 tick 按 `rev` 重新选对，当 `rev` 停在某层位附近时会**来回切对**：实测 **10.6 次/秒**。两对的音频**不同**，于是变成"咔咔咔"。

**修法**：保留上一 tick 的配对，只有 `rev` 越过中点一个余量（`PAIR_SWITCH_MARGIN = 0.02`）才换对。实测横跳 **10.6/s → 0**，而正常扫转速时配对仍单调前进 `0,1,…,10`。

#### 一并做的加固

- `isStillAlive` 从"**每一个**声道都必须活着"改为"**多数**活着"：2 层混合下大部分声道长期静音，个别静音层被回收是正常的，旧判定会因此**拆掉整套声道重建**（每个声道从头开始 = 又一处断续源）；
- 新增 `SILENT_VOLUME = 1e-4`（−80 dB，不可闻）作为下限，不再把声道写到**恰好 0**。

**文档**：engine-sound.md §3.1.3 增补两节「① 相邻两对的权重必须无缝衔接」与「② 配对必须有迟滞」，含台阶 1.0000→0.00089、横跳 10.6/s→0、能量恒为 1.0000 的实测。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；权重连续性、能量、横跳次数、同时发声层数（≤2）均以真实公式逐点核验，校正公式的两次错误由探针量出并修正。**未做真机试听**。

---

### 2026-10-05 — 再修：断续出现在**跨越层级**时（迟滞本身是 bug）

**需求（用户）**：还是断断续续的，**出现在跨越层级的时候**。

**关键线索是"跨越层级时"** —— 这直接指向上一轮加的**配对迟滞**。复查后发现**迟滞窗口有个洞**：

```java
// 旧代码：保留配对的条件
if (rev >= lo - MARGIN && rev <= (lo + hi) * 0.5F + MARGIN) { 用旧配对 }
```

上边界是 `中点 + 固定余量`。转速一旦漂出这个窗口，下面的重选逻辑**又算出同一个配对**（因为 `rev` 还没到下一个层位），于是配对**悄悄回退**到"按 rev 重选"的行为；抖动的转速于是**来回进出窗口**，**既切对、又把交叉淡化的斜坡重置**。这正是"跨层级时断续"。

**修法：把权重改成转速的纯函数，彻底去掉状态。**

每层给一个**帐篷基函数**，横跨左右两侧层位：

```
层 k： [band(k-1), band(k)] 从 0 升到 1；  [band(k), band(k+1)] 从 1 降到 0
最外侧两层向外保持 1
```

**相邻层的斜坡是同一条线**（层 k 的下降段 = 层 k+1 的上升段），所以权重场**在数学上不可能跳变**，也不需要任何迟滞。再做功率归一化（除以 `√Σw²`）使总能量恒为 1。

**实测（真实公式逐点核验）**：

| 指标 | 记住配对 + 迟滞（废） | 帐篷基（现） |
| --- | --- | --- |
| 配对横跳 | **10.6 次/秒** | **无状态，不可能横跳** |
| 最大权重台阶（漂出窗口处） | **0.414** | **0.00089**（跨全部层位 ≤0.00036） |
| 总能量波动 | — | **恒为 1.0000（0.00 dB）** |
| 同时发声层数（权重>0.05） | 2 | **2** |

交接处：`0.440 → (0.187, 0.982)`、`0.500 → (0.707, 0.707)`、`0.560 → (0.982, 0.187)`，能量恒 1.0000，发声层数恒 2。

**`pairIndex` / `PAIR_SWITCH_MARGIN` 整个删除** —— 它们是上一轮"修复"引入状态的根源。

**文档**：engine-sound.md §3.1.3 重写为「连续基函数，无状态」，并专门留下一节说明**"记住配对 + 迟滞"为什么是 bug**（保留窗口的上边界是固定偏移 → 漂出后悄悄回退 → 抖动时来回进出）。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；连续性、能量、同时层数均由真实公式对 20001 个转速点核验。**未做真机试听**。

---

### 2026-10-05 — 修复：声音"和素材不一样"（`_i` 两段反相，同播互相抵消）

**需求（用户）**：素材是**实录的原引擎声音**，现在听起来和素材不一样。

**先纠正我自己的一个错误前提**：我一直以为 `_i` 是"按油门在两者之间切换"。**实际实现是两个同时播**，各占 `0.707`。而用户的素材里这两段**经常是反相的**：

| 槽位 | 相关系数 r(on, `_i`) | 两段同播 | 若独立则应为 | 后果 |
| --- | --- | --- | --- | --- |
| **redline** | **−0.847** | −16.1 dB | −8.0 dB | **抵消 8.0 dB** |
| **5** | **−0.588** | −13.5 dB | −9.8 dB | 抵消 3.7 dB |
| 2 | −0.365 | −11.3 dB | −9.3 dB | 抵消 2.0 dB |
| idle/4/6/7/9 | +0.24…+0.74 | — | — | 正常相加 |

**这解释了"和素材不一样"**：两段反相录音叠加 → 共有频段被**梳状滤掉**，结果**既不像 on 也不像 `_i`**。素材没变，是混音把两段拆了台。而 `redline` 恰好还是**最响**的一段（−7.6 dB），被削 8 dB 后高转速段整体塌掉。

**根因**：等功率淡化（`Σw² = 1`）**只在两段互不相关时**成立。r = −0.85 时功率叠加的前提不成立 → 必然抵消。所以这里不能"淡化"，只能"**切换**"。

**修法（方案 A，用户选定）**：新增 `onTakeWeight(onShare)`

```
|onShare - 0.5| > 0.15  ->  硬 1 或硬 0（只播一段）
带内（0.35…0.65）          ->  线性过渡 + 等功率校正 1/√(w_on² + w_off²)
```

**实测找回的电平**（满油门时单槽）：

| 槽位 | 两段同播 | 只播一段 | 找回 |
| --- | --- | --- | --- |
| **redline** | −16.1 dB | **−7.6 dB** | **+8.4 dB** |
| **5** | −13.5 | −10.7 | +2.8 |
| 2 | −11.3 | −9.2 | +2.1 |

窄带内仍会短暂重叠，但**踏板扫过这条带约 3 tick（0.15 s）**，抵消来不及被听见；把两段常驻 `0.707` 才会让抵消变成永久性的。

**文档**：engine-sound.md §2.5 重写"平滑切换"为"**只播一段**"，并新增「为什么必须只播一段」一节，含相关系数与找回电平的实测表。

**仍未处理（已向用户说明，等待选择）**：
- **音高升幅只有应有的 7%**（`PitchCurve` 1.17 倍 vs 引擎应有的 8.75 倍）——这是"一直像低转速"的直接原因，方案 B1/B2/B3 待选；
- **增益曲线与素材电平相反**（曲线随转速降，而 `redline.ogg` 最响）；
- `SILENT_VOLUME` 下限属权宜之计。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；抵消量与找回电平由 numpy 对真实样本（含相关系数）逐一测量。**未做真机试听**。

---

### 2026-10-05 — 按"素材是准确实录"重做三项（原速播放 / 油门分离 / 增益对齐）

**需求（用户）**：① 踩油门播正常音频、松开播 `_i`，**不要混着播**；② 每两个层级之间要有**两层混音后的过渡感**；③ **素材是准确的实录**，现在听起来和素材不一样；要求检查并提出方案（已确认执行 1/2/3）。

#### 检查结论（四条要求逐条对照）

| 要求 | 状态 |
| --- | --- |
| ① 踩/松不混播 | 满油门与全松**已经是单段**；但 0.35–0.65 仍重叠（我留的过渡带） |
| ② 层级之间有两层混合的过渡感 | **已满足**：中点两层各 `0.707`，且相邻两段**互不相关**（r −0.06…+0.22，叠加损失 ±0.3 dB） |
| ③ 素材是准确实录、要和素材一样 | **未满足**：每段都被变速 **−6%…+10%**，另有 `PITCH_LOAD` ±4% 与 `JITTER` ±1.5% |
| — 增益曲线 | 增益随转速**升**（+3.1 dB），而素材**红线段最响** → 高转段双重叠加 |

#### 用户确认的三项改动

**(1) 停止改动录音** —— 这是"和素材不一样"的根因

| 项 | 前 | 后 |
| --- | --- | --- |
| `PitchCurve.MIN / MAX` | 0.94 / 1.10 | **1.0 / 1.0（原速）** |
| `PITCH_LOAD` | 0.04 | **删除** |
| `JITTER_DEPTH`（±1.5% @6.3 Hz，含 `jitterFactor` 与全部 jitter 状态） | 有 | **整个删除** |

**实测忠实度**（层位中心处只有那一段有权重，等于直接听那段录音）：

| | 原始录音 | 混音 | **相关系数** | 电平差 |
| --- | --- | --- | --- | --- |
| 全部 12 层 | −10.7…−7.6 dB | 同左 | **1.000** | **0.00 dB** |

即**输出就是素材本身**（只差总增益缩放）。

**(2) 油门切换带收窄**：`THROTTLE_BLEND_WIDTH` 0.15 → **0.05**（只有 0.45–0.55 重叠，约 1 tick）。
实测：0.45 以下纯 `_i`、0.55 以上纯 on、仅 0.50 一点两者各半。

**(3) 增益曲线对齐素材电平**：`GAIN_IDLE` 0.70→**0.88**、`GAIN_REV` 0.30→**0.12**、`GAIN_LOAD` 0.25→**0.12**。
从怠速到红线只加 **+1.1 dB**（旧值 +3.1 dB），不再在素材本已最响的高转段上再推。

> 保留**怠速脉动**（`RUMBLE_DEPTH`）：它是**幅度**调制，只改音量、不改音高，不违反"原速播放"；而抖动量是**变速**，已删除。

#### 素材侧的一项实测（已告知用户）

电平归一化后测明亮度：频谱重心只覆盖 **1.49 倍**（349→519 Hz）且**不单调**（第 8 段最亮，第 10 段反而低），而引擎 800→7000 转的点火频率应有 **8.75 倍**变化。**这几段录音的音色跨度小于引擎的实际转速跨度**，所以原速忠实播放后，高转段的"升高感"取决于素材本身有多大差异 —— 若嫌不够，正确做法是**补录缺失的转速**，而不是让混音端变调。

**文档**：engine-sound.md §3.1.2 重写为「原速播放（×1.000）」，含三处变速的清单、忠实度实测表、以及**两种已否定做法**（按层校准 / 用曲线填补空隙）的记录；§3.4 改名并注明"只改音量不改音高"；§2.5 的切换带改为 0.05；§3.6 增补"增益曲线跟着素材电平走"。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；忠实度（相关系数/电平差）、油门分离、增益曲线全部由 numpy 对真实样本渲染后测量。**未做真机试听**。

---

### 2026-10-05 — 定位并修复：待机时 **12 条声道同时发声**（帐篷建在了声道列表上）

**需求（用户）**：声音还是不对；待机（车停着、人在驾驶位、引擎怠速）听起来不是 `idle`/`idle_i`；**有杂音**；启动声没了。用户提示日志可直接查看。

#### 先排除"素材没同步"（用户的问题）

`runClient` 的工作目录是 `run/`，内置包同步到 `run/config/haloomnimotive/packs/`，**内容不同就覆盖**。按 MD5 逐一比对 26 个文件：

```
mismatches: none — 运行期副本与源码完全一致
```

**结论：`clean runClient` 用的就是最新素材**，可以排除。顺带发现 `run/` 里残留 4 个旧文件（`low/medium/high/max.ogg`，同步只增改不删），它们**不被使用**。

#### 从日志直接定位到 bug

```
[engine-sound] mount id=6 dir=.../v8 loops=24 coasting=true start=.../start shift=.../shift
[engine-sound] playing ignition .../start (77 ticks)
[engine-sound] id=6 rpm=800 rev=0.000 pedal=0.00 onTake=0.00 master=0.516
               loudest=appearance/v8/idle_i w=0.28   sounding=12
```

**`sounding=12`** —— 待机时应该有 **1** 条声道在响（权重 1.0），实际是 **12 条各 0.28**。这就是"杂音 / 不像素材 / 启动声被盖掉"。

**根因**：`kernelWeights` 是按**声道列表**找"相邻层位"的，但每个层位有**两条**声道（on 与 `_i`，**band 相同**）→ 找到的"上一个层位"是**同一层位的另一条**，间距为 0 → 帐篷全部张开 → 12 个层位一起点亮。归一化又把总能量守住（12×0.28²≈1），所以不是"更响"而是"糊成一片"。

**修法**：先把**互不相同的 band** 收集排序，按 band 算帐篷，再让落在该 band 上的每条声道分享这份权重（每条按 `/√2` 均分功率）。

**修复后实测**：

| 状态 | 发声声道 | 权重 |
| --- | --- | --- |
| 待机、**松油门** | **1** | `idle_i` = **1.000** |
| 待机、**踩油门** | 1 | `idle` = **1.000** |
| 层位之间 | 2 | 各 0.707 |

全转速、全油门位置**总能量恒为 1.0000**。

#### 为什么前面的验证没抓到

我此前的探针都构造**单条**层位列表（12 项），而运行期声道列表是 **24 项**（每层两条）。**形状不同，缺陷就藏住了。** 已把这条写进文档：验证必须用与运行期相同的形状。

#### 顺带修掉

`stop()` 清空点火声列表时**只丢引用、没 stop 声道** → 点火声变孤儿继续播，重上车还会再叠一个。已修。

**文档**：engine-sound.md §3.1.3 新增「帐篷必须建在层位**上**，不能建在声道列表上」，含 `sounding=12` 的实测症状与修复后的对照表。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；修复后以 24 声道列表逐点核验（待机 1 条 @1.000、层间 2 条、能量恒 1.0000）。**未做真机试听**。

---

### 2026-10-05 — 层间音高：按层自动适配（取代"原速播放"）+ 点火声不响的根因

**触发**：用户实测「素材确实是我的了，但每一层之间音高过渡不平滑」+「启动音效还是不播放」，并给出关键信息：**采样时转速间隔是相等的**。

#### 一、用素材本身量出层间关系（不靠猜）

单文件基频估计在这套素材上**不可靠**：V8 怠速的曲轴阶次在 ~27 Hz、点火阶次 ~53 Hz，那里素材能量很低，自相关/谐波筛都频繁锁到八度或第 5 次泛音（slot 1/2/8 回读成 ~45 Hz，在升速序列里不可能）。

改用**频谱重标定**（把 B 的频谱频率轴按 r 重采样去对齐 A）——它对八度错误免疫，因为第 h 次泛音重标定后仍是第 h 次泛音。配合对干净高音区的人工八度校正，得到**步进比**：

| 层 | 5 | 6 | 7 | (8) | (9) | (10) |
| --- | --- | --- | --- | --- | --- | --- |
| f0 | 77.5 | 88.1 | 101.6 | 83.4 | 91.7 | 100.0 |
| 步进比 | — | 1.137 | 1.154 | 1.100 | 1.091 | — |

步进比**单调递减**、量级 1.09–1.15，与**线性转速梯**（等转速间隔）预测的 `(N+k+1)/(N+k)` 在 N≈8 时（1.125, 1.111, 1.100, 1.091, 1.083）**吻合**。这独立验证了用户"等转速间隔"的说法，也说明层位 band 用线性转速划分是对的。

#### 二、根因：所有素材同一倍率播放 → 交接处必然跳音高

`PitchCurve` 是**平的 1.0**，即每段素材永远以录制速度播放。于是交接时音高台阶 = 相邻素材的录制转速比，实测 **145–900 音分（1.45–9 个半音）**。这正是"层间不平滑"。

历史注释里"绝不重采样"的结论只对**失败的那次**成立：那次是一条**全局曲线**，把每段素材都从自己的录音速度上**无理由**拉走。区分点是：修正必须**锚定到该素材自己的录制转速**——在每个 band 中心是恒等变换，而不是全局失谐。

#### 三、改动：新增 `LayerPitch`（删掉 `PitchCurve`）

```
nominalRpm(band) = idle + band × (redline − idle)      // band 就是该素材录制的转速
speed(band, rpm) = rpm / nominalRpm(band)              // 夹在 0.5..2.0
```

- 引擎处在该素材录制转速时倍率恰为 **1.0**；偏离多少就重采样多少（与真机音高随转速走一致）。
- **交接处连续性**：band 边界上引擎只有一个 rpm，两个层位**拿到同一个 rpm**，一个被推高、一个被拉低，在线性梯上两者对称 → **响度音高完全相同**。

**实测（`tools/verify_layer_pitch.py`、`tools/verify_pitch_points.py`）**：

| | 修改前（平 1.0） | 修改后 |
| --- | --- | --- |
| 4→5 交接处两素材音高差 | **290.8 音分** | **0.00 音分** |
| 层心处音高跳变 | 同上（台阶） | 0.25–1.29 音分（= 1 rpm 采样步长） |
| 全转速音高跨度 | 1.0 倍（靠素材阶梯） | 8.5 倍，与转速成正比、单调 |

- 代价：正在响的素材被重采样，**每层内 ±0.7 半音**（band 边缘最大、中心为 0，逐层变号，不累积）。这是用有限素材覆盖连续转速区间的必然代价。
- 峰值倍率 0.595–1.680，在 MC 可用区间 0.5–2.0 内。
- 关键点：**两个声道在交接处拿到同一个目标音高**，所以交接是**纯音色**变化，交叠区不再有拍频/粗糙感。

**顺带**：`Layer.pitchRef` 字段删除（已无人使用）；秒级诊断日志现在逐个声道输出 `w=`，便于核对"到底哪几段在响"。

#### 四、点火声不播放的根因（自锁）

`FadingOneShotSoundInstance` 构造时 `this.volume = 0.0F`，注释称"第一 tick 的斜坡会把它抬起来"。但 **`SoundEngine.play()` 会跳过初始音量为 0 的声音**，而 `AbstractTickableSoundInstance.tick()` 由 `SoundManager` 在声道**已激活后**驱动 —— 声音没进声道，`tick()` 永远不来。**渐入等 tick，tick 等声音先响。**

日志看不出来：`[engine-sound] playing ignition ... (77 ticks)` 每次上车照常打印。

**修**：构造时即以满音量启动（`start.ogg` 前 50 ms 自身就是 −70 dB 的极短起音，本就没有 click 要遮），删掉用不上的 `FADE_IN_TICKS`；淡出仍保留（该素材末 10% 与主体同电平，不淡出会硬切）。

**验证**：`tools/analyze_v8_pitch.py` 实测 `start.ogg` 时长 **3.853 s**、末尾仍在响（−9.3 dB）——与写死的 `START_SAMPLE_SECONDS = 3.85F` 一致，所以**不是**时长不匹配的问题。

**文档**：另行更新 engine-sound.md 相关小节。

---

### 2026-10-05 — 上坡减速（坡度阻力）：按攀爬高度 + 载具重量 + 轮胎计算

**需求**：上坡应该减速，且要按攀爬高度、载具重量、轮胎等计算。

**改动**：新增 `pack/model/GradePhysics.java`（纯数学，无 MC 依赖），接入 `VehicleWheelEntity.updateLongitudinal`。

```
a_grade = g·tanθ  +  g·Crr/cosθ,   Crr = RR_COEFF × μ × (REF_MASS/mass)
```

- **带符号**：正 = 上坡（掉速），负 = 下坡（**加速**），0 = 平地。取幅度会让每个下坡都被当成上坡。
- **`/cosθ` 投影**：实体积分的是**水平速度**，坡上每走 1 水平距离要爬 `tanθ`，所以沿坡减速度要再投影一次。漏掉在 30° 会高估约 15%。
- **可爬坡度 = μ**（`tanθ ≤ μ`）：由"滚动阻力借用轮胎 μ"自然得出，**不需要新常量**。
- 坡度复用 `updateVisualTilt()` 已有的 4 轮射线（`terrainPitch`），**不新增射线**；那是**未平滑、未混入 G 力**的原始地形角（`visualPitch` 是平滑合成量，不能给物理用）。该函数由 `updateObbState()` 调用，**两端都跑且顺序一致**，所以客户端预测与服务端读同一个坡度、不产生偏差（与 OBB 层当初搬到那里的理由相同）。

**实测（`tools/GradeProbe.java` 静态值 + `tools/GradeRunProbe.java` 逐 tick 整合）**：

| 坡度 | 3t+越野胎 全油门 20 s 后 |
| --- | --- |
| 0° | 27.78 m/s（到极速） |
| 5° | 27.78 m/s |
| 10° | 12.22 m/s |
| 13° | 1.48 m/s（渐近蠕动） |
| **≥14°** | **0（爬不上去）** |

- 3t 推力只有 2.5 m/s²，而 20° 的重力沿坡要 3.57 m/s² → **发动机不够力**，换什么胎都一样。可爬坡度被 **13° 的推力**卡住，不是 38.7° 的抓地极限。
- 质量：1.5t / 3t / 6t 在 10° 上 20 s 分别到 27.78 / 12.22 / **0**（6t 推力仅 0.884 m/s²，**5° 就上不去**）。
- 轮胎：μ 越高滚阻越大（10° 时 1.814→2.156 m/s²），但抓地极限涨得多得多，所以**抓地极限主导**，比赛胎在爬坡上是纯优势。

#### 两个我一开始写错、被验证抓出来的地方

1. **减速度符号**：初版按"永远对抗运动方向"写，那会让**下坡也被拖慢**。正确是按**坡度符号**加：正坡在前进时是损失、在倒车时是收益。
2. **`applyGrade` 的零穿越**：让 `forward` 变负会让车头朝上坡的车以正速度**倒着往下开**（`speed` 由 `sqrt(forward²+lateral²)` 重建，是无符号的，方向由 `velocityYaw` 单独带）。改成符号翻转即**钳在 0**。第一次改还漏了 `forward == 0` 这一支（探针刚好踩中，报出 −0.094 m/s 才暴露），已补。

**已知取舍**：停在坡上的车**不会自己溜坡**。要做溜车需让"滚动方向"成为运动模型的一等公民（允许朝向翻转或单独记录滚动状态），属整个纵向模型的改动，不在本功能内。

**其它**：设计台新增 `爬坡极限`（语言键 `haloomnimotive.design.grade`，中英均已加）＝ `atan(μ)`；服务端 20 tick 诊断日志补上 `grade=` / `gradeAccel=` / `mass=` / `mu=`，因为"5° 上净推力 −0.05"与"这车怎么这么肉"从外面看没有区别。

**文档**：physics.md 新增 §7.1（含公式、轮胎/质量/坡度实测表、实现要点与取舍），§9 参数表补 `RR_COEFF` / `MAX_GRADE_DEG`。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`GradePhysics` 以真实 Java 代码离线编译运行（无 MC 依赖），静态值与逐 tick 速度曲线均已核验。**未做真机试驾**。

---

### 2026-10-05 — 摔落音效：只在坠落 > 3 格（即会摔伤）时播放

**需求**：坠落距离大于 3 格（能造成坠落伤害）时才播放摔落音效。

**顺带发现的问题**：原先**伤害**与**音效**是两条独立的速度阈值 —— 伤害 6 m/s、音效 4 m/s。实测 2 格自由落体落地速度已达 **6.38 m/s**，**超过 6 m/s 的伤害阈值**，所以**在 3 格线之前伤害就已经在算**，音效更是 1.5 格左右就响。旧注释"6 m/s ≈ 1.5 格"是对的，但当时没人意识到这意味着 1.5 格就在扣血。

**改动**：

1. `VehicleWheelEntity` 新增**真实下落高度**累计（`trackFallDistance`，紧跟 `move()`，用**实际**位移而非意图位移），以及常量 `FALL_DAMAGE_MIN_BLOCKS = 3.0`（= 原版 `Entity.causeFallDamage` 忽略 ≤ 3.0 的起始线）。
2. 闸门收拢到实体：`onLanded` 计算一次 `lastLandingCanHurt`，**伤害与音效读同一个 flag**。为此新增 `Landing(canHurt, impactSpeed)` 记录 + `consumeLanding()`，取代 `consumeLandingSpeed()`；客户端的 `LANDING_SOUND_MIN_SPEED = 4.0` **删除**（不再复制实体的阈值），只保留一个 `FALL_SOUND_FLOOR_SPEED` 作为"高但慢"落地不响的地板。
3. **为什么用高度而不是速度**：① 下落速度被 `MAX_FALL_SPEED = 15 m/s` 封顶（约 11.4 格达到），之后 12 格与 80 格读到的速度**完全相同**，速度阈值无法区分，而伤害/观感/音效都该区分；② 20 Hz 离散积分下最后一步的位移落在哪两 tick 之间会影响读到的速度。高度是实际移动量的累积，与原版判据一致。

**被探针抓出的真实 bug**：第一版把每 tick 的下降量**累加**，但最高点在整个下落过程固定不动，于是"从峰算起的下落量"被**逐 tick 反复计数**，随 tick 数二次增长 —— 实测 **3 格落地报成 19.285 格**，会让**每一次落地**都判定摔伤。改成**相对峰值的 running max**（`fallDistance = max(fallDistance, fallPeakY - y)`）后不可能再发生，且对"半空被顶高"免疫而无需重新锚定。

**实测**（`tools/FallProbe.java`，复刻实体下落模拟）：

| 下落高度 | fallDistance | 撞击速度 | 伤害/音效 |
| --- | --- | --- | --- |
| 1.5 格 | 1.475 | 5.40 m/s | 无 |
| 2.0 格 | 1.975 | 6.38 m/s | **无**（旧实现此处已扣血并出声） |
| **3.0 格** | 2.975 | 7.85 m/s | **无** |
| 3.04 格 | 3.015 | 7.85 m/s | **有** |
| 15 格（终端） | 14.975 | 15.00 | 有，约 9.7 点 |
| 50 格 | 49.975 | 15.00（封顶） | 有，伤害与 12 格相同 |

`fallDistance` 比几何高度小约 1 tick 的位移（0.025 格），是离散积分的必然结果，所以 `> 3.0` 精确落在"超过 3 格"上。

爬升（原版踏步）不累计（被抬上去、无向下位移）：先上 2 格再掉回 2 格净结果 1.975 格，判定**无**伤害（该 2 格落地撞击速度 6.38 m/s 已过 6.0 阈值 —— 正是高度闸门把它拦住的）。

**文档**：engine-sound.md §7.6 重写为「摔落伤害与摔落音效（同一道闸门）」，含两条判据、为什么用高度、实测表与 running-max 那个坑。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`tools/FallProbe.java` 独立编译运行（无 MC 依赖）。**未做真机试跳**。

---

### 2026-10-05 — 车体一次性音效改为三事件一一对应、**全部取消阈值**

**需求**：只要**有掉落**就播放 `fall`，**撞车**就播放 `crash`，**受伤**就播放 `hurt`，均列表随机。

**澄清（用户确认）**：`fall` = **落地那一刻响一次**（不是下落过程持续响）；`hurt` = **只有被攻击/爆炸受伤才响**（撞车不响 `hurt`，避免同一次撞击响两个声音）。

**改动**：

| | 之前 | 现在 |
| --- | --- | --- |
| `fall` | 下落 > 3 格且落地速度 ≥ 4 m/s 才响 | **每次落地都响**，无阈值 |
| `crash` | 撞击速度 ≥ 4 m/s | **每次进入水平碰撞都响**，无阈值 |
| `hurt` | 与 `crash` 共用加权目录、由撞击触发 | **被攻击/爆炸**触发，独立事件 |

撞击速度**仍然参与，但只用于调音高**（撞得越狠音越高），不再决定响不响。

**关键技术点：`hurt` 的跨端传递**

`hurt()` 是**服务端专属**（开头 `if (this.level().isClientSide) return false;`），而包音频**必须由客户端播放**（没有注册在任何 `sounds.json`，服务端广播会被原版处理器静默丢弃——这是既有结论）。血量也不能用来判断：**撞墙一样掉血**，无法区分"你撞了墙"和"东西打中了你"。

因此新增**同步计数器** `HURT_EVENTS`（`EntityDataAccessor<Long>`），**只在 `hurt()` 里递增**；客户端在 `State` 里记住上次看到的值，变化即播放 `hurt`。

- 用**计数器**而非布尔：两个客户端 tick 之间的多次命中不会被合并成一次。
- 用 `long` 而非 `int`：不可能绕回客户端见过的值。
- 用**同步字段**而非网络包：保持"这套音效零新增网络包"的既有结构。
- 与 `consumeImpactSpeed` 同样在**耳闻范围判断之前**读取并记下，所以离开范围时发生的命中会被消费掉，而不是回到范围时补放一次。

**事件落地路径核对**（已用 grep 全量确认，无绕过 `hurt()` 的伤害源）：血量只由三处改动 —— `applyCollisionDamage`（撞击）、`onLanded`（坠落）、`hurt()`（受击）。`LargeCaliberBulletEntity` 的直击走 `target.hurt(...)`、爆炸走 `level().explode(...)`（内部同样调 `hurt`），因此**枪击与爆炸都会触发**。

**`hurt` 数据格式**：新增**普通字符串**支持（一个目录，内部等概率随机），与 `fall`/`crash` 一致；旧的 `{persent, file}` 加权数组**保留兼容**（已按旧格式写的包不会失效）。`m12.json` 的 `hurt` 改为字符串 `appearance/hit`。

**顺带清理**（阈值移除后成为死代码）：客户端 `IMPACT_SOUND_MIN_SPEED` / `FALL_SOUND_FLOOR_SPEED`、实体 `FALL_SOUND_MIN_SPEED`、`Landing` 记录与 `lastLandingCanHurt`、只写不读的 `lastLandingDistance`、无人调用的 `getLastLandingSpeed()`。

**保留**：实体的 `fallDistance` 累计与 `FALL_DAMAGE_MIN_BLOCKS = 3.0` —— **伤害的闸门不变**，只是音效不再读它。`tools/FallProbe.java` 的实测表仍然有效（新增一列区分伤害与音效）。

> **已知副作用**：日常碾过草地、上下小坎都会落地，所以 `fall` 会**明显比之前频繁**。这是"只要有掉落就播放"的直接结果。若嫌吵，正确做法是给 `fall` 换更轻的素材或降低包内音量，而不是重新加阈值。

**文档**：engine-sound.md §7 重写（标题、归属表、§7.1 三事件对照表、"为什么分开"、"为什么之前有阈值"、副作用），§7.5 改为"`hurt` 也可写成加权列表（旧写法，仍支持）"，§7.7 改为"摔落伤害有高度闸门，摔落音效**没有**"并补音效列；§8 补 `HURT_EVENTS` 这个"唯一例外"；文件表更新。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。**未做真机试听**——三个事件都要你实际试（跳一下、撞一下、被打一枪）。

---

### 2026-10-05 — 修复：`fall` 一直在响（落地事件每 tick 重复触发）+ 两个音效改为"造成损伤才播"

**用户反馈**：`fall` 一直在播放；要求改为「**掉落造成伤害**再播放，**撞击造成载具损伤**时再播放 `crash`」。

#### 一、`fall` 一直响的根因：落地判定写在了"贴地状态"上

落地判定原先是：

```java
if (this.verticalCollisionBelow) {
    this.onLanded(this.fallSpeed);
    this.fallSpeed = 0.0;
}
```

而 **`verticalCollisionBelow` 在车压在地面上的每一个 tick 都为真**——`move()` 每 tick 都试图向下、都被地面挡住；同时 `fallSpeed` 每 tick 从 0 重新累到 `GRAVITY × DT = 0.49 m/s` 再被清零。于是**停着不动的车每秒触发 20 次落地事件**，每次都播放 `fall`。

**为什么之前两轮都没暴露**：前面一直挡着一条"落地速度 ≥ 4 m/s"的阈值，而 0.49 永远达不到它 —— **阈值把这个重复完全掩盖了**。上一轮按需求去掉阈值，重复立刻露出来。这也解释了为什么"取消阈值"这个改动看起来只影响"响不响"，实际却放出了一个一直存在的 bug。

**修法**：加**落地跳变**判定——只有"上一 tick 下方还是空的、这一 tick 顶到地面"才算一次落地（`wasOnGroundBelow` 字段），这才是真正的 landing。`fallSpeed = 0.0` 仍在每 tick 执行（保持原有落地手感不变），只是 `onLanded` 不再跟着每 tick 跑。

**实测**（新增 `tools/LandingProbe.java`，逐 tick 复刻重力 → move → 碰撞标志 → onLanded）：

| 项目 | 修复前 | 修复后 |
| --- | --- | --- |
| 每次着陆触发次数 | 1 | **1** |
| **着陆后静置 5 秒触发次数** | **100（每秒 20 次）** | **0** |
| 平地停放时每次的"撞击速度" | 0.49 m/s（永远够不到旧阈值） | — |

#### 二、音效改为跟随损伤

| 键 | 新闸门 | 判据 |
| --- | --- | --- |
| `fall` | 落地**且造成摔落伤害** | 高度 > 3 格 且 落地速度 ≥ 6 m/s |
| `crash` | 撞墙**且造成车体损伤** | 撞击速度 ≥ 4 m/s（`COLLISION_DAMAGE_THRESHOLD`） |
| `hurt` | 被攻击/爆炸 | 无阈值（进入 `hurt()` 即响） |

**实现方式：判据在实体上、两端各算一遍**，通过事件对象交给客户端：

- 新增 `Impact(hurt, impactSpeed)` 与 `Landing(hurt, impactSpeed)` 两个 record；`consumeImpact()` / `consumeLanding()` 取代原来的 `consumeImpactSpeed()` / `consumeLandingSpeed()`。
- `hurt` 标志就是"这次会不会扣血"的**决定本身**，由**两端用同一套算式**各自计算（撞击速度、下落高度都是两端都有的量），因此客户端**不需要也读不到**血量就能让音效与伤害严格同步。
- 这是必须的：撞击伤害与摔落伤害**改的是同一个 `HEALTH` 字段**，客户端只看血量无法区分是哪一种，更无法判断"这次是否真的扣了"。

**实测**（`LandingProbe`）：0.5 / 1 / 1.5 / 2 / 3 格全部**静音且无伤害**；3.5 / 5 / 10 / 25 格**有伤害且播放**。`crash` 的闸门 4 m/s 与掉血阈值是同一个常量，不可能不一致。

#### 三、留了 `hurt` 不加伤害闸门

`hurt` 的触发本身就是"被攻击/爆炸"，已经等价于"受到伤害"，再加一道闸门是多余的；而且"伤害为 0 但 `hurt()` 被调用"无法从内部区分。需求说的是"受伤就播放 hurt"，当前实现与之一致。

**文档**：engine-sound.md §7 重写闸门对照表（三键判据各不相同）、§7.1 新增「曾经的 bug：`fall` 一直响」整节（含根因、为什么被阈值掩盖、修法与实测）、§7.7 改为"伤害闸门（音效与它一致）"并补事件计数表、§8 修正同步说明。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`tools/LandingProbe.java` 独立编译运行，确认每次着陆恰好 1 次、静置 0 次。**未做真机试听**。

---

### 2026-10-06 — 修复：受伤时屏幕偏移卡顿（漏了部分刻插值）

**用户反馈**：受伤时的屏幕偏移有点卡顿。

**根因**：受伤镜头「踢」的进度 `kickTicks` 由 `updateVisualState()` **每 tick** 递增（20 Hz），而读取它的 `getKickOffsetYaw/Pitch/Roll()` 由 `ViewportEvent.ComputeCameraAngles` **每帧**调用（30–144+ FPS）。中间**没有任何插值**，于是相机被一串 20 Hz 阶梯值驱动，而画面其余部分每帧都在平滑更新。

**为什么高刷新率下更糟**（反直觉但可推）：阶梯的步长只由 tick 率决定，与帧率无关；帧率越高，每帧应有的位移越小，于是"一帧跳一个 tick 的量 + 后面若干帧完全不动"的反差越大。实测不动的帧占比：30 fps **36%**、60 fps **67%**、144 fps **86%**。

**实测**（新增 `tools/KickProbe.java`，yaw 峰值 30°）：

| 帧率 | 旧：最大帧间跳变 | 旧：不动帧 | 新：最大帧间跳变 | 新：不动帧 |
| --- | --- | --- | --- | --- |
| 30 fps | 5.85° | 36% | 3.92° | 4% |
| 60 fps | **5.85°** | **67%** | **1.96°** | **0%** |
| 144 fps | **5.85°** | **86%** | **0.82°** | **0%** |

包络峰值变化率 117.8 °/s → 一个 tick（50 ms）5.89°、一个帧（60 fps）1.96°。旧代码把 3 帧的量压在 1 帧里再空转 2 帧，每秒 20 次。

**改动**（`VehicleWheelEntity` + `HaloOmniMotiveClient`）：

1. 新增 `prevKickTicks`，每 tick 在 `kickTicks++` **之前**记下旧值。
2. `getKickOffset*(double partialTick)` 用 `Mth.lerp(partialTick, prevKickTicks, kickTicks)` 求插值进度再喂 sin 包络；与 `getPitch` / `getRoll` / `getWheelAngle` 同一套契约。
3. **结束判定同时看两个值**（`prevKickTicks` 与 `kickTicks` 都 `>= KICK_TOTAL_TICKS`），否则**最后一 tick 会被截断**在上一 tick 的 5.85° 而不是插值到 0。
4. 新受伤重启踢动时（`kickTicks = 0`）**同时把 `prevKickTicks` 归零** —— 否则下一帧会从旧进度**倒着扫回**峰值，比原来的跳变更糟。
5. 保留无参重载（按部分刻 0 求值）供没有部分刻的调用方；**相机改用带参版本** —— 用阶梯值正是这次的 bug。
6. `ComputeCameraAngles` 处改用 `double pt = event.getPartialTick()`。**注意它返回 `double` 而非 float**：原来 `getPitch((float) event.getPartialTick())` 那个强转是必要的，我一开始照抄成 `float partialTick = event.getPartialTick();` 直接被编译器拦下（有损转换），已改回 double。

**顺带核对**：`CameraMixin` 在 `Camera.setup` **之后**运行，而 `ComputeCameraAngles` 在 setup **之内**，所以踢动通过 `this.xRot` 也带进了第三人称追尾视角（只有 roll 被混合器的 `TP_TILT_ROLL` 重算覆盖）——**第三人称同样受益于这次修复**。

**通用教训**（已写进文档）：任何"每 tick 递增的状态 + 每帧读取的消费方"都必须插值。本项目里其它动画值都已这样做，踢动是漏掉的一个。

**文档**：m12-animation.md 新增 §8「受伤镜头『踢』的部分刻插值（一个通用陷阱）」，含根因、三档帧率实测对照表、修法要点与通用教训。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`tools/KickProbe.java` 独立编译运行。**未做真机试看**。

**补充**：无参重载（`getKickOffsetYaw()` 等）在改完后已无任何调用方，因此**直接删除**而不是保留兼容。理由：从名字上看不出它返回的是 20 Hz 阶梯值，留着它就是把这次踩的坑重新放在那里等下一次；现在签名强制要求部分刻，同类错误无法"顺手"犯出。devlog 追加于本次改动之后。

---

### 2026-10-06 — 落实炮台（武器）开火音效

**需求**：落实炮台的 sound。

**现状**：`m41hmg.json` 的 `weapon` 条目里早就写着 `"sound": { "fire": ..., "volume": 1 }`，但 `WeaponDef` **完全没有 sound 字段**、`parseWeapons` 也整个跳过它——**已写但未落实**。`m68gau` / `m79roc` 没有 sound 块。

**改动**：

1. **新增 `pack/model/WeaponSoundSpec.java`**：`(fire, volume)` + `EMPTY`，与 `PartSoundSpec` / `ChassisSoundSpec` 同族。
2. **`WeaponDef` 增加 `sound` 字段**，`parseWeapons` 新增 `parseWeaponSound`（`fire` + `volume`，缺省 1.0，格式错只跳过该块不影响武器）。
3. **实体新增同步计数器 `WEAPON_FIRED`**（`EntityDataAccessor<Long>`），在 `fireWeapon` 里**成功 spawn 弹丸之后** +1 —— 放在 spawn 之后而非方法开头，是为了让"没有炮手"的提前返回不会计入一发假的开火（客户端是每计数播一声，多计就是多一声）。
4. **客户端在 `VehicleSoundManager` 里播放**（它已有目录枚举缓存与距离剔除）：
   - 按**差值**播对应发数，用计数器而非状态位——`TURRET_FIRING` 在整个连发期间都是 true，只说"在开火"不说"打了一发"，而 600 rpm 是每秒十发；
   - 与 `HURT_EVENTS` 一样在**耳闻判断之前**读取并记住，射程外打出的连发不会在你开回来时补放；
   - **播放位置是真实炮口**：`SeatCameraAnchor.muzzleWorld`（投射准星用的同一个函数，读同步的炮塔 yaw/俯仰），无炮口装置时回退车体中心上方；
   - 每发 **±3% 音高抖动**，避免同一个文件连发时十份完全同相叠加成"合成蜂鸣"；
   - 不做循环——素材本身就是自衰减的。
5. **实体新增 `getWeaponSlots()`**（`WeaponSlot(index, part, weapon)` 记录），镜像 `updateWeapons` 的遍历，让"哪个槽位归哪个部件"只有一个定义；客户端拿它找武器音效与 `muzzle` 装置。

**顺带发现并修掉一个会让它静音的问题**：`fire` 属"**目录**标识"（与 `fall`/`crash`/`hurt`、轮胎 `file` 同一约定，如 `break/` 里放 `break1.ogg`、`break2.ogg`），而 `hmg_fire.ogg` 是上层 `weapon/` 里的**一个文件**，所以标识解析不到任何 `.ogg`。

**处理方式**：不要求搬文件，改成**两种写法都支持**——目录（枚举随机挑）或单个文件（直接播）。理由：目录约定从外部看不出来，把 `fire` 写成文件名是很容易犯的错，而"静默无声"是最糟的报错方式；判定很便宜（资源管理器本来就有全部 `.ogg` 的索引），且目录名没有扩展名、不会与文件形式混淆。用户当前的布局**无需改动即可生效**。

**已知限制（已写进代码注释与文档）**：计数器只带"打了几发"，不带"是哪把武器打的"，所以装两把**都配了音效**的武器时一次开火会两个目录都播。当前不会触发（`m79roc` 是唯一多武器部件，两把都没音效，且 `updateWeaponSlot` 只驱动 `weapons().get(0)`）。等真有第二把带音效的武器时再同步开火槽位。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；源包路径核对（`sounds/appearance/weapon/hmg_fire` → 单文件形式解析到 `hmg_fire.ogg`）。**未做真机试听**。

> ⚠️ 运行期包副本（`run/config/haloomnimotive/packs/default_vehicle/`）**还没有** `weapon/` 目录、`m41hmg.json` 也是旧版；`clean runClient` 会把新增文件同步过去（同步逻辑只增改不删）。

---

### 2026-10-06 — 修复：受伤后屏幕一直抖动（我上一轮引入的 bug）

**用户反馈**：受伤后屏幕会一直抖动。

**根因**：上一轮为修卡顿加的**结束守卫永远不可能成立**。

```java
if (this.kickTicks < KICK_TOTAL_TICKS) {   // kickTicks 到 16 后整块不再执行
    this.prevKickTicks = this.kickTicks;   // → prevKickTicks 永远卡在 15
    this.kickTicks++;
}
...
if (this.kickTicks >= KICK_TOTAL_TICKS && this.prevKickTicks >= KICK_TOTAL_TICKS) return 0.0;
//                                              ^^^^^^^^^^^^^^^^^^^^^^^ 15 >= 16 永远为假
```

`prevKickTicks` 停止前进**正是上限的定义**，所以"两者都到上限"这个条件不可能满足。于是踢动结束后每帧仍在算
`sin(π × lerp(partialTick, 15, 16) / 16)` —— 一个**永久存在、随帧变化**的偏移，在 0 与 `sin(π·15/16) = 峰值 19.5%` 之间摆动。以 yaw 峰值 30° 计就是 **5.85° 的视角倾斜一直在抖**，频率是帧率与 20 Hz tick 的拍频（帧率越高越明显）。

我加了守卫，却从没让它有成立的可能 —— 而且**必然如此**，不是偶发。

**修法**：让"是否结束"**独立于用于插值的进度对**，新增 `kickProgress` 作为动画自己的时钟。

- `kickTicks` / `prevKickTicks` 仍然在上限处停住（插值需要它们停下）；
- `kickProgress` **越过上限继续每 tick +1**，因此真能到达 `KICK_TOTAL_TICKS` 并停住；
- 守卫改读 `kickProgress >= KICK_TOTAL_TICKS`；
- 进度额外做 `0…KICK_TOTAL_TICKS` 钳制，避免部分刻把它推过端点让正弦**翻过去**（会变成反向偏移）；
- 新受伤重启踢动时同时把 `kickProgress` 归零。

**实测**（新增 `tools/KickSettleProbe.java`，受伤后 60 秒 / 18001 帧采样）：

| | 偏移范围 | 结论 |
| --- | --- | --- |
| 旧守卫 | **+0.000 … +5.853°** | 永久摆动，永不停止 |
| 新守卫 | +0.000 … +0.000° | 恒为 0 |

而动画本身（16 tick，逐 tick 0→5.853→11.481→…→30.000→…→5.853→0）**两者完全一致** —— 修复只改变结束**之后**的行为，不碰踢动手感。字段随时间的取值也一并打印核对（`kickTicks=16 / prevKickTicks=15` 卡死 vs `kickProgress=16` 到位）。

**教训**：这次和上一轮的卡顿是**同一个改动的一体两面** —— 上一轮我只验证了"运动过程中是否平滑"，没有验证"**结束后是否真的停住**"。涉及动画的改动，两端状态（起始 / 结束）和中间过程一样要测。

**文档**：m12-animation.md §8 补该 bug 的根因、为什么守卫必然不成立、修法与实测对照。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`tools/KickSettleProbe.java` 独立编译运行。**未做真机试看**。

---

### 2026-10-06 — 自动换挡防抖（修复反复横跳 / gear hunting）

**需求**：自动换挡会反复横跳；改为"在当前挡等待 1 秒，这一秒内都满足换挡条件才换"。

**根因**：`gearFor()` 是一组**速度阈值**（纯函数，见 powertrain.md §2.3），而旧代码**即时跟随**：

```java
int next = this.powertrain.gearFor(this.speed);
if (next != this.gear) { this.gear = next; this.shiftTimer = shiftTime; }
```

车速停在某个换挡阈值附近来回浮动时，被要求的挡位就**每 tick 翻一次**，挡位跟着每 tick 切换；而且**每次切换都重新触发 `shiftTimer`**，于是换挡断油（`SHIFT_TORQUE_SCALE = 0.0`，完全断油）也被反复重置，推力同时抖动。听感和手感上就是"反复横跳"。

> 这正是纯函数挡位表的**直接后果**，不是偶发：§2.3 里"不需要滞回"的论证只考虑了**单向**通过阈值的情形，没考虑车速停在阈值上。

**改动**（`VehicleWheelEntity`）：

新增常量 `GEAR_HOLD_TICKS = 20`（1 秒 @ 20 tps）与字段 `gearPending` / `gearHoldTicks`，把 `updateGear()` 的即时跟随改成**候选 + 连续计时**：

- 被要求的挡位 == 当前挡 → 计数清零，什么都不做；
- 被要求的挡位 == 上次要求的 → `hold++`（条件**连续**满足）；
- 否则 → `pending = next; hold = 1`（**条件一变就从头计时**，包括"变回当前挡"）；
- `hold >= GEAR_HOLD_TICKS` 才真正换挡并触发 `shiftTimer`，然后计数清零。

**只延迟、不改阈值**：换挡点仍是那批速度，挡位依然跟随车速，只是滞后一步；正常加速时每个阈值只被跨过一次，所以**换挡次数不变**。

**实测**（新增 `tools/GearDebounceProbe.java`）：

| 场景 | 旧 | 新 |
| --- | --- | --- |
| 车速在阈值附近 ±0.3 m/s 抖动 10 s | **45 次换挡（4.5 次/秒）** | **0 次** |
| 持续满足条件 | — | 第 **19** tick（0.95 s）换挡，正好是防抖窗口 |
| 0 → 30 m/s 正常加速 | 4 次 | **4 次**（不受影响） |
| 条件断续（满足 15 tick、断 1 tick，反复 400 tick） | — | **0 次**，计数正确重置 |

> 探针第一版的第 2 项曾报 `-0.05 s`——那是**探针自己**的计数问题（换挡后 `gear` 已变，却仍在找"变成 3 挡"的瞬间），不是实现问题；已改为统计 `shifts` 增量。

**文档**：powertrain.md §2.3 新增防抖小节（含伪码、三条性质、实测对照表），并在"挡位是纯函数"的论证后补上**它的直接后果是 hunting、必须防抖**；同时更正一处**与代码不符**的旧说明（原文写"甩尾时冻结挡位"，而代码注释明确是"甩尾中仍会选挡，这是刻意的"）。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`tools/GearDebounceProbe.java` 独立编译运行。**未做真机试驾**。

---

### 2026-10-06 — 甩尾时允许换挡（防抖加"跨 2 挡立即换"）

**需求**：甩尾时允许换挡。

**现状核对**：代码里**没有任何甩尾守卫**，`updateGear()` 无条件跑 —— 甩尾本来就在换挡（与 `docs/powertrain.md` 的说明一致，那份文档上一轮我已按实际行为更正过）。所以问题不是"被禁止"，而是**我上一轮加的防抖把它卡住了**。

**根因**：甩尾时侧向分量按刹车率衰减，而这个损失落在**速度**上：`dv/dt = brakeAccel·sin²β`（β = 侧滑角）。β=26 m/s、57° 时约 **7.7 m/s²**，75° 时约 **10.3 m/s²**。速度掉得快，被要求的挡位就在 1 秒内跨过好几级；而"同一候选挡位必须保持 20 tick"的规则会被**每一次跨越重置**，于是整段甩尾可能一次都换不出去。

**实测**（`tools/DriftShiftProbe2.java`，三种策略对照）：

| 场景 | 同一候选保持 | 全部防抖 | 相邻才防抖 |
| --- | --- | --- | --- |
| 缓慢减速 4 m/s²（26→14） | 1 次 | 1 次 | **1 次** |
| **甩尾 57°（7.7 m/s²，26→3）** | **0 次（全程没换挡）** | 1 次 | **1 次** |
| 重度甩尾 75°（10.3 m/s²，26→0） | 1 次 | 2 次 | **2 次**（3→2） |
| 阈值附近抖动 10 s | 0 次 | 0 次 | **0 次** |

**改动**：防抖只对**相邻一挡**生效，**跨 2 挡及以上立即换挡**。

```
next == 当前挡        -> hold = 0，什么都不做
|next - 当前挡| > 1   -> 立即换（不等）
否则（相邻）           -> hold++，满 GEAR_HOLD_TICKS 才换
```

**为什么安全**（不会把抖动放回来）：抖动是**边界效应**——车速停在某个阈值上时，被要求的挡位只能是**当前挡 ±1**。要求"跨 2 挡"必须先**越过一整道中间的阈值**，靠在单个边界上浮动**不可能**产生。所以大步无需阻尼，只有相邻那一步需要。

顺带删掉了 `gearPending` 字段：新规则不再需要记住候选值，只看"差几步"。

**验证**：`tools/AdjacentProbe.java` 逐 tick 核对 —— 相邻升挡/降挡都在第 **19** tick（0.95 s）执行，跨 2 挡在 tick 0 立即执行；`./gradlew build` **BUILD SUCCESSFUL**。

> ⚠️ 这一轮我在**探针**上浪费了两轮：我写的 `gearFor` 用了一个带冗余首项的阈值数组，却把循环写成 `g < TOP`（= `length-1`），导致**最高挡不可达、每档偏移一位**，于是探针一直断言"15 m/s 要求 3 挡"（实际是 4 档），看起来像实现有 bug。真实实现是 `while (g < n && v >= shiftSpeed[g])`，`n = gearCount`，没有这个问题。**是探针错了，不是代码错了** —— 教训：探针一旦与实现"看起来不一样"，先怀疑探针，并且要打印阈值表本身来核对，而不是继续推断。

**文档**：powertrain.md §2.3 的防抖小节改为"只对相邻一挡生效"，含新伪码、为什么安全、以及三策略 × 四场景的实测对照表。

---

### 2026-10-06 — 换挡逻辑改为"升档后 0.5 s 降档冷却 / 降档后 0.5 s 升档冷却"

**需求**：升档后获得 0.5 秒降档冷却，降档后获得 0.5 秒升档冷却。

**改动**（替换掉上一轮的"必须连续保持 1 秒"防抖，不是叠加）：

- 删除 `GEAR_HOLD_TICKS` / `gearHoldTicks` / `gearPending`（全部无残留引用）。
- 新增 `GEAR_SHIFT_COOLDOWN_TICKS = 10`（0.5 s @ 20 tps）、`gearCooldownTicks`、`gearCooldownDir`（+1 封锁升档 / −1 封锁降档 / 0 无）。
- 换挡成功后 `cooldownDir = -direction`、`cooldown = 10`；冷却期间只拒绝**同号**方向的候选。

**为什么这条规则比防抖好**：防抖管的是"决定要换之后还等多久"，会把它**本来已经决定**的每一次换挡都推迟整个窗口——在甩尾里尤其致命（速度掉得快，窗口内能跨好几级阈值，上一轮实测出现"整段甩尾一次都没换挡"）。冷却只否掉**反方向**，所以**同方向的连续换挡一路畅通**。

**实测**（新增 `tools/GearCooldownProbe.java`、`GearCooldownTrace.java`、`GearHuntSweep.java`、`GearHuntRate.java`）：

| 场景 | 结果 |
| --- | --- |
| 甩尾 57°（7.7 m/s²，26→3） | 4 次降档 `4 3 2 1`，封锁 **0** 次 |
| 重度甩尾 75°（10.3 m/s²，26→0） | 4 次降档 `4 3 2 1`，封锁 **0** 次 |
| 正常加速 0→30 m/s | 4 次升档 `2 3 4 5`，封锁 **0** 次 |
| 升档后骤降（21→5 m/s） | 封锁降档 0.5 s，到期后立即降到 1 挡 |
| 匀速越阈值（0.5 / 2 / 8 m/s²） | 每次跨越恰好一挡，不延迟 |

#### ⚠️ 但必须说明：它**不能**消除"秒级周期的反复横跳"

封锁窗口 0.5 s，所以只能挡住**紧接着半秒内**的反向要求。车速以 **1 s 以上周期**在阈值附近摆动时，反向需求出现在半秒之后、冷却已到期，于是换挡次数与**完全不加规则**时**一模一样**：

| 波动周期 | 无规则 | 0.5 s 冷却 |
| --- | --- | --- |
| 20 s | 2 | **2** |
| 5 s | 8 | **8** |
| 2 s | 20 | **20** |
| 1 s | 40 | **40** |
| 0.6 s | 67 | 34 |
| 0.5 s | 89 | 30 |

**并且我上一轮用来"证明"防抖有效的那组数据是失真的**：`GearHuntRate.java` 反查出，原先探针用的 `sin(t*0.7)` 对应 **0.45 s 周期**——比 0.5 s 冷却还快，真实车速不会这样摆。所以"45 次/10 s"这个数字**不能**作为真实抖动速率的依据，我之前据此论证防抖有效是**过头了**。

**如果实际驾驶中仍能感到反复横跳**，两条路：① 把 `GEAR_SHIFT_COOLDOWN_TICKS` 加长；② **给阈值本身加滞回**（升档线与降档线用两条不同的速度）。后者才是根治——冷却只限制频率，滞回才让同一个边界不再同时充当升档线和降档线。

#### 本轮我在探针上又栽了两次（记录备查）

1. `GearCooldownProbe` 第 5 项在 `tick()` **之前**打印 `gear`，看到的是上一 tick 的残留值，于是显示"速度掉到 5 却仍是 4 挡、且未被封锁"，看起来像封锁方向反了。改用 `GearCooldownTrace` 打印每次决策后确认**实现完全正确**（4→1 立即降档）。
2. 上一轮 `gearFor` 的循环边界写错（`g < TOP` 而非 `g < gearCount`），导致最高挡不可达、每档偏移一位。

两次都是**验证工具错了**，不是代码错了。教训已写进 devlog：探针与实现"看起来不一样"时，先怀疑探针，并打印原始表/原始值核对。

**文档**：powertrain.md §2.3 换成冷却小节的伪码、性质、完整实测表，并明确写出"它不能消除秒级反复横跳"及两条后续路线。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。**未做真机试驾**。

---

### 2026-10-06 — 应用引擎 `startup time`（启动时间，单位 tick）

**需求**：应用 `startup time`，单位 tick，汽车启动时间；启动之前引擎无法工作，引擎声音也不应播放（`start` 除外，因为它就是启动的声音）。

**现状**：JSON 里 `carengine_v8` / `dieselengine_v8` 已经写了 `"startup time": 40`，但**完全没有被解析**，是"已写未落实"（其余 9 个引擎部件没写，缺省即 0 = 立即启动）。

**改动**：

1. **数据层**：`PartAppearance` + `ResolvedVehicle` 新增 `startupTicks`；`parseAttachments` 解析 `"startup time"`（缺省 0，负数夹到 0）；聚合时取**最大值**（加装第二个引擎不会让车启动得更快）。
2. **实体**：新增 `startupTicksLeft` / `startupTicksTotal` / `hadDriverLastTick` 与 `updateEngineStart()`，在 `tick()` 里**先于一切物理**推进（只在 `tick()` 里跑，因为 `updatePhysics` 在腾空时不执行，而启动计时是引擎状态、与是否着地无关）。
3. **闸门**（都由 `isEngineRunning()` 一处判定）：
   - `forwardDriveAccel()` / `reverseDriveAccel()` 启动期间返回 **0**；
   - `updateEngineSpeed()` 启动期间把 `displayRpm` 与 `boost` 都置 **0**（转速表因此指 0，且不会给涡轮积压）；
   - 新增公开访问器 `isEngineRunning()` / `isEngineCranking()`。
4. **音频**（`EngineSoundManager`）：把"上车 → 播点火 + 起循环"这一件事**拆成两个阶段**。
   - 点火声改由**独立标志** `Active.startFired` 控制"每次上车只播一次"。**不能**再用 `voicesRunning`：有了 `startup time` 后循环声道在整个启动期间本来就该停着，用它判断会让 `start.ogg` **每 tick 重播**。
   - 启动期间循环声道 `stop()`（不是静音），只留点火声；`gain` 顶到 1.0，这样引擎点着时是**按正常音量切入**而不是从 0 爬。
   - 下车时清 `startFired`，再上车重新点火。

**为什么不需要新增同步字段**：`hasDriver()` 读 `getControllingPassenger()`，而它走**已同步的 SEATS 映射**，所以两端在**同一 tick** 看到司机上车，各自确定性走完同一个倒计时。这点是必须的——引擎推力是驾驶端**预测**的物理量，计时不一致会造成**速度分叉**。

**实测**（新增 `tools/StartupProbe.java`，复刻实体 + 音频两端的阶段逻辑）：

| 检查 | 结果 |
| --- | --- |
| 启动期间推力 | **恒为 0** |
| 启动期间循环音 | **不播**（loop starts 保持 0） |
| `start` 点火音 | 每次上车**恰好 1 次**（在上车那一 tick 触发，不是在引擎点着时） |
| `startup time = 40` 时引擎启动 tick | **第 40 tick（2.00 s）** |
| 下车再上车 | 重新点火（ignitions = 2）且引擎重新熄火 |
| 无 `startup time`（缺省 0） | 上车即运转，**行为不变** |

> **探针抓到一个真 bug**：第一版 `updateEngineStart` 是"先赋 40 再自减"，于是挂载那一 tick 就把计数从 40 减到 39，实际只挡了 **39 tick**（探针报 `first tick with thrust: 39 / 1.95 s`）。改为**先自减、后启动**，现在是精确的 40 tick。

**文档**：
- `engine-sound.md` §2.4 —— 原文写着"点火与引擎开始运转是同一件事，两者同时发生"，**这正是本次改掉的行为**，已重写为两阶段（含启动期间的对照表、点火声为何用独立标志、为何无需同步字段），并说明"若 `startup time` 比 `start.ogg` 还长会有无声空档"；§2.1 补一句"启动时间由 `startup time` 决定，不由音频文件决定"。
- `attachmentsdatasample.md` —— 引擎示例补 `"startup time"` 及注释。
- `powertrain.md` §1.2 —— 新增"启动时间"小节（字段、两张对照表、聚合取最大、无需同步的原因）。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`tools/StartupProbe.java` 独立编译运行。**未做真机试听**。

> ⚠️ 运行期包副本若要生效，需 `clean runClient` 同步一次（`run/` 里的 `carengine_v8.json` 可能还是未含该字段的旧版；不过该字段本就在源 JSON 里，同步逻辑只增改不删，会自动覆盖）。

---

### 2026-10-08 — 删除换挡冷却，改为"降档线向低转速移动"的滞回

**需求**：删除自动换挡冷却时间，取而代之的是把降档判断点向低转速移动一点。结构是
`[0 — idle — 自动降档 — 一段距离 — 升档后初始转速 — 自动升档 — redline]`。

**改动**：

1. **删除冷却**：实体里的 `GEAR_SHIFT_COOLDOWN_TICKS` / `gearCooldownTicks` / `gearCooldownDir` 及其判定全部移除。
2. **`Powertrain` 加第二条线**：新增 `downSpeedMps[]` 与常量 `DOWNSHIFT_GAP_FRACTION = 0.7`；`gearFor(speed, currentGear)` 改为"每挡保持 `[降档线, 升档线]` 区间"——高于上沿升挡、低于下沿降档、**区间内不动**。`shiftDownRpm()` 保留为**显示用**值（`idle + 0.7×(升档转速−idle)`）。

**关键：降档线必须建在两条升档线之间，不能按"比升档转速低 15%"建**

我第一版就是按"独立降档转速 = `idle + 0.85×(升档转速 − idle)`"建的，探针实测**在 1→2 挡交叉**：

| | 1 挡 | 2 挡 |
| --- | --- | --- |
| 升档线 | 40.3 km/h | 54.5 km/h |
| 降档线 | 34.9 | **47.3** |

**2 挡的降档线（47.3）高于 1 挡的升档线（40.3）**。于是在 40.3 升到 2 挡后，该速度**已经低于 2 挡降档线**，立刻掉回 1 挡 —— 逐 tick 追踪实测 **40 tick 内换挡 26 次**。根因是 1→2 的齿比落差 **26%**（3.9→2.88），而"低 15%"在那个窄缝里放不下。

改为在**两条升档线之间插值**后，无论齿比间距或转速数值如何都**不可能交叉**（按构造保证）。

> **可用的滞回宽度上限 = 相邻升档线的间距**，所以低挡滞回天生更窄（齿比落差最大）——与真实自动挡"低挡最不愿降挡"一致。

**参数是用数据选的，不是猜的**（`tools/GapFractionSweep.java`，V8 + 6速 + 越野胎）：

| 分数 | 最小带宽（2挡） | 6挡带宽 | 抖动（6 条线各 ±0.5 km/h 抖 20 s） |
| --- | --- | --- | --- |
| 0.00 | 14.3 km/h | 48.2 | **445** ← **退化**：降档线压在**上一挡升档线**上，又变回单阈值 |
| 0.25 | 10.7 | 36.2 | 0 |
| 0.50 | 7.1 | 24.1 | 0 |
| **0.70** | **4.3** | **14.5** | **0** |
| 0.85 | 2.1 | 7.2 | 0 |

选 **0.7**：既"比升档线低一点"，又留出可用带宽。`0.0` 看似"最宽"实则**最坏**——它把降档线放回上一挡升档线上，正是要消除的单阈值。

**最终两条线**（`gearBand(g)`，km/h）：

| 挡 | 降档 | 升档 | 区间 |
| --- | --- | --- | --- |
| 1 | 0（一直保持） | 40.3 | — |
| 2 | 50.3 | 54.5 | 4.3 |
| 3 | 68.2 | 74.1 | 5.9 |
| 4 | 92.7 | 100.7 | 8.0 |
| 5 | 125.8 | 136.6 | 10.8 |
| 6 | 170.3 | 184.8 | 14.5 |

**抗抖实测**：±0.1 / 0.25 / 0.5 / 1.0 / **2.0 km/h** 的车速摆动下换挡次数**全为 0**（真实匀速行驶的车速摆动远小于 0.5 km/h）。

**为什么滞回比冷却好**：冷却只**限制频率**，而且会把它本来已经决定的反方向换挡**推迟整个窗口**（甩尾里尤其致命）；滞回**只移动换挡点的位置**，不延迟任何一次换挡，所以甩尾的连续降档一路畅通，同时边界上根本不存在可抖动的点。

**一致性**：`gearFor` 仍是**纯函数**（同样的 `(速度, 当前挡)` → 同样的结果），只是多了一个参数；状态存在实体上，而实体本来就同步，所以驾驶端预测与服务端仿真的**一致性不受影响**（这一直是挡位用纯函数而非滞回状态的理由，此处论证依然成立）。`topSpeedMs` 独立计算，**不受本次改动影响**。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`tools/GapFractionSweep.java`（参数选择）、`tools/GearForTrace.java`（逐 tick 交叉排查）、`tools/ShiftLinesProbe.java`（真实两条线）独立编译运行，用真实 `Powertrain` 代码与真实配件数据（`carengine_v8` + `trans_6sp` + `wheel_offroad`）。**未做真机试驾**。

> ⚠️ 本轮我在探针上又踩了一次：`GearForTrace` 初版打印的是 `shiftDownRpm`（显示值）而不是箱子实际使用的 `downSpeedMps`，导致"带宽表全为正、狩猎检查却是 225 次"这种自相矛盾的输出。为消除这类脱节，`Powertrain` 新增了 `gearBand(g)` 返回**真正使用的**两条线，探针一律读它。

---

### 2026-10-08 — 修正：滞回只该移动**降档**线，我上一轮把升档也拖慢了

**用户反馈**：升档变迟钝、换挡掉的转速变少；要的是"把降档的转速提前"，不是改别的。

**我做错了什么**：`DOWNSHIFT_GAP_FRACTION = 0.7` 把降档线放在**紧贴本挡升档线**的位置（2 挡降档线 50.3，升档线 54.5）。于是 **40.3–50.3 km/h 这一段掉回 1 挡**（原来 40.3 才降），一有阻力就掉挡、要推两次才上 2 挡 —— 手感就是"升档迟钝"，观察到的净升档也因此变少。

**第二个真实错误**：我把升档判定从 `>=` 写成了 `>`，箱子会在升档线上多停一 tick 再重新越过，读起来就是"升档犹豫"。**已改回 `>=`（含端点）**。

**改动**：`DOWNSHIFT_GAP_FRACTION` 0.7 → **0.5（中点）**。

**为什么是中点，而不是更低**：降档线唯一能放的位置是**两条升档线之间**（放别处会与下一挡升档线交叉，见上一轮）。中点就是它**能到的最低位置**，即**几何允许的最早降档**；再往低调不会"更积极降档"，只会离下一挡升档线更近、带宽更小。

**核对：升档完全没动**（`tools/ShiftLinesProbe.java`，真实 `Powertrain` + 真实配件数据）：

| 升档 | 在 km/h | 新挡转速 | 掉的转速 |
| --- | --- | --- | --- |
| 1→2 | 40.3 | 5169 | **1831** |
| 2→3 | 54.5 | 5153 | **1847** |
| 3→4 | 74.1 | 5151 | **1849** |
| 4→5 | 100.7 | 5160 | **1840** |
| 5→6 | 136.6 | 5174 | **1826** |

掉的转速是**齿比与升档转速的纯函数**，滞回**在原理上不可能**改到它。之前"掉的转速变少"是因为挡位更容易掉回去，而不是单次升档真的少掉了。

**最终两条线**：

| 挡 | 降档线 | 升档线 | 区间宽度 |
| --- | --- | --- | --- |
| 1 | 0（一直保持） | 40.3 | 40.3 |
| 2 | 47.4 | 54.5 | 7.1 |
| 3 | 64.3 | 74.1 | 9.8 |
| 4 | 87.4 | 100.7 | 13.3 |
| 5 | 118.6 | 136.6 | 17.9 |
| 6 | 160.7 | 184.8 | 24.1 |

**实测**：±0.1 / 0.5 / 1.0 / 2.0 km/h 车速摆动下**换挡次数全为 0**；五条升档边界各自的"与下一挡降档线间距"全部为正（+9.9 / +13.3 / +18.0 / +24.6 / +33.6 km/h），**无交叉**。

**文档**：`powertrain.md` §2.3 分数改为 0.5、伪码同步，补"升档完全没动"的掉转对照表、以及"为什么中点是能到的最低位置、再低不会更积极降档"的说明；并记录 `>=` 端点这个坑。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`tools/ShiftLinesProbe.java` / `GearForTrace.java` / `GapFractionSweep.java` 独立编译运行。**未做真机试驾**。

---

### 2026-10-08 — 还原：换挡回到"无状态单阈值"，并说明一次文档截断事故

**需求**：还原到"删除自动换挡冷却、改为降档线向低转速移动"这一要求**之前**的状态。

**代码还原**（已逐项核对，无残留）：删除 `DOWNSHIFT_GAP_FRACTION`、`downSpeedMps[]`、`shiftDownRpm()`、`gearBand()`、`gearFor` 的 `currentGear` 参数，以及实体的换挡冷却 `GEAR_SHIFT_COOLDOWN_TICKS` / `gearCooldownTicks` / `gearCooldownDir`。`gearFor` 回到：

```java
public int gearFor(double speedMs) {          // 单阈值、无状态、含端点
    int g = 1;
    while (g < n && v >= this.shiftSpeedMps[g]) g++;
    return g;
}
```

**未受影响**（逐文件核对引用数）：`startup time`（5 文件 28 处）、武器开火音效、引擎音效、坡度阻力、相机踢插值。同时删除了这几轮为换挡专门新建的 10 个探针文件。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；保留的 7 个探针全部编译并跑通（启动 40 tick = 2.00 s、相机踢稳定在 0、着陆仍精确一次）。

#### ⚠️ 事故：我截断了 `docs/powertrain.md`

还原该文档的滞回小节时，我用**行号**做文本替换，插入点算错导致文件被截断：**~990 行 → 272 行**，丢失 §2.4 起约 700 行。

**恢复尝试全部失败**：项目没有相关提交历史（最后一次 commit 远早于这些工作）、无编辑器本地历史、`.dsh` 会话记录尚未落盘且无 zstd 解码器、`git fsck` 的 dangling blob 仅 96 字节、回收站无副本。

**修复**：派子代理依据 `devlog.md` 里保存的原始素材（各次 τ、换挡窗口绑定、限转器、倒挡、轮胎半径等实测表）+ 代码与配件数据重建。子代理写完后在自查步骤失败，**但文件已完整**（1081 行，结构完整），故保留。

**重建内容我做了独立核对**（不是采信子代理自述）：

- **常量**：`SHIFT_TORQUE_SCALE = 0.0`、`LIMITER_HZ = 4.0`、`LIMITER_DUTY = 0.4`、`LIMITER_DROP_RATIO = 0.05`、`DISPLAY_RESPONSE_SECONDS = 0.20F`、`MIN_SHIFT_EASE_TICKS = 2` —— 全部与代码一致；
- **公式**：文中 `displayEase` 代码块与真实实现逐行一致；
- **换挡表**：用**真实 `Powertrain` 类**重算全部 4 款变速箱的 1→2 换挡点/换挡后转速/掉转/齿比步长，**16 个数字里 15 个完全正确**，只有 `trans_6sp` 的步长写成 0.737（实为 2.12/2.88 = **0.736**），**已修正**；
- **极速表**：四款变速箱的极速重算均为 **190.1 km/h**、倒挡 **30.0 km/h**，与文中一致；
- **已撤销的设计**：§5.3 与 §7 正确写明"防抖 / 冷却 / 滞回**三种都做过、已全部回退**，当前是无状态单阈值"，并保留了那几次尝试的实证（冷却对 20/5/2/1 s 周期摆动完全无效；滞回两版都改坏了升挡手感）。这点很关键——**没有把已撤销的机制写成现存特性**；
- **V12 数据缺陷**（§7.1）：`carengine_v12` / `dieselengine_v12` 的 `engine` 块**确实没有 `redline`**，而 `parseEngine` 缺省为 `0.0` → `validate()` 失败 → 整个 `engine` 块被丢弃，两台 V12 永远走 `acceleration phase` 回退曲线。且两个文件 `sound` 块末尾都有**多余逗号**。已确认为真。

**必须说明**：重建只能保证**内容正确**，**无法逐字还原**；文中"0-100、极速、掉转"等表由离线复刻脚本算出（子代理已自行标注"没有在游戏里跑过"），我已用真实类交叉核对了其中可核的部分。

**教训**：用**行号**做结构化文档的替换极不安全——一次边界算错就是数百行不可恢复的损失（本项目无有效版本控制）。此后对文档应**只做精确文本匹配的替换**，或先复制原文件再改。

---

### 2026-10-08 — 加回换挡冷却 + 新增"踩油门降档保持 1 秒"

**需求**：① 加回 0.5 秒自动换挡冷却（升档→0.5 s 内不许降档，降档→0.5 s 内不许升档）；② 踩油门时，降档条件必须**持续满足 1 秒**才降档。

**改动**（`VehicleWheelEntity.updateGear`，阈值本身**没动**——仍是单一阈值纯函数）：

| 常量 | 值 | 作用 |
| --- | --- | --- |
| `GEAR_SHIFT_COOLDOWN_TICKS` | **11** | 反向换挡冷却（实测被拒 **10 tick = 0.50 s**） |
| `GEAR_DOWNSHIFT_HOLD_TICKS` | **21** | 踩油门时降档需**不间断**满足（实测 **精确 1.00 s**） |

新增字段 `gearCooldownTicks` / `gearCooldownDir` / `gearDownHoldTicks`。判定顺序：先算 `next` → 累加保持计数 → **冷却**拦截 → **保持**拦截 → 执行换挡并武装冷却。

**三个刻意的设计点**：

1. **冷却只封锁"与上次相反"的方向**，所以同方向的连续换挡永不被推迟——甩尾一路降档、爬坡一路升档都不受影响。若两个方向都封锁，甩尾会被卡住（它掉速快，一个窗口内能跨好几级阈值）。实测：甩尾 5→4→3→2→1 共 4 次、**0 次被拒**；加速 1→2→3→4→5 共 4 次、**0 次被拒**。
2. **两项不叠加**：`downHold` 在冷却期间**照常累加**，所以需求全程存在时是 `max(0.5, 1.0) = 1.0 s`，而不是 1.5 s。实测确认。
3. **松油门时保持不生效**（降档立即执行）：滑行/刹车的掉速是真实意图，延迟它没有意义；踩油门时的掉速多半是换挡自身的扭矩中断或一个坡。

**常量为什么各多 1（都用真实数值实测出来的，不是推算）**：

- 冷却**先自减、后比较**，所以减到 0 的那个 tick 已经解除封锁 → 想要被拒 N tick 要填 `N+1`。实测：填 10 只拒 **9 tick（0.45 s）**，填 **11 拒 10 tick（0.50 s）**。
- 保持**在判定的同一 tick 自增** → 达到目标值发生在第 `目标-1` tick。实测：填 20 在第 **19** tick 就换（0.95 s），填 **21 在第 20** tick 换（**精确 1.00 s**）。

**实测总表**（`tools/ShifterProbe.java` + `tools/ShifterTimingProbe.java`，复刻 `updateGear`）：

| 检查 | 结果 |
| --- | --- |
| 踩油门降档需连续满足 | **精确 1.00 s** |
| 松油门降档 | **立即**（0.00 s） |
| 需求断续（满足 15 tick、断 1 tick，反复 400 tick） | **0 次换挡** |
| 冷却被拒时长 | **10 tick = 0.50 s** |
| 冷却 + 保持是否叠加 | **否**，需求全程存在时 1.0 s 而非 1.5 s |
| 甩尾连续降档 | 4 次，**0 次被拒** |
| 正常加速连续升档 | 4 次，**0 次被拒** |
| 阈值上 ±0.5 / ±2.0 km/h 摆动 20 s | **0 次换挡** |

**文档**：`powertrain.md` §2.3 重写伪码（含两道闸门的判定顺序）并新增"反复横跳的两道闸门"小节（对照表、三个设计点、两个 "+1" 的实测依据）；§5.3 更正为"阈值只有一条（无滞回），横跳由这两道与阈值无关的闸门压制"，并明确区分**已撤销的真滞回（两条线）**与**现存的冷却/保持**。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。**未做真机试驾**。

> 本轮我在探针上又踩了三次（都是探针错、不是实现错）：① 测试用例速度选错（15.0 m/s 在阈值表下要求 3 挡，所以"没升档"被误读成失败）；② 用 4→1 的**多挡**降档去测冷却，一次落到底、后面没得测；③ 从相位中点计数冷却，把 0.50 s 读成 0.45 s。三次都靠**打印字段逐 tick 追踪**定位。

---

### 2026-10-08 — 删除撞碎方块的速度惩罚

**需求**：删除破坏方块时的减速。

**改动**（`VehicleWheelEntity.smashBlocksWithObbs`）：删掉整段速度惩罚——每破坏一块记一次 `breakSpeedLoss`，最后 `speed = max(0, speed - loss)`，并在归零时同时把 `velocityYaw` 对齐车头。同时删除只有它使用的 `BREAK_COST_KMH`（10 km/h/块）与 `breakSpeedLoss()` 辅助方法。

**保留不动**：方块**照样被破坏**（服务端 `destroyBlock`，粒子照常），`clampVelocityToWall`（撞不动的墙仍然会被挡住），以及硬度曲线相关的 `BREAK_SPEED_MIN_KMH` / `BREAK_SPEED_FULL_KMH` / `BREAK_HARDNESS_MAX` / `BREAK_LOG_SPEED_KMH`（它们决定"能不能破"，与速度损失无关）。

**顺带修正两处已不成立的注释**：`smashBlocksWithObbs` 头部原写"两次扫掠共付**一次**速度代价"，以及块常量处的说明；现在都改为"只收集到一个目标列表（避免同一方块被破坏两次）"并注明**破坏不损失速度**。

**文档**：`m12datasample.md` 的 OBB 职责第 3 条补一句"**破坏方块不损失任何速度**——曾经每块扣 10 km/h，结果是'开过一排方块像被刹住'，已删除"。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；残留检查确认源码里不再有 `breakSpeedLoss` / `BREAK_COST_KMH`；核对 `smashBlocksWithObbs` 全函数体已不出现 `speed` / `velocityYaw`。**未做真机试驾**。

---

### 2026-10-08 — 逐台审计引擎，修复两台 V12 缺 `redline`

**需求**：V12 引擎似乎有问题；对**每一个**引擎进行检查并修复（已知 V8 没问题）。

**根因（唯一）**：`carengine_v12.json` 与 `dieselengine_v12.json` 的 `engine` 块**没有 `redline`**，而 `PackManager.parseEngine` 的缺省值是 `0.0` → `EngineCurve.validate()` 要求 `0 < idle < redline`，`0 > 800` 不成立 → **整个 `engine` 块被丢弃**，`powertrain` 恒为 `null`，两台 V12 一直走 `acceleration phase` 回退曲线（扭矩曲线完全没用上、HUD 也没有转速表）。

**修复值的来源不是猜的**：其余 **9 台引擎的扭矩曲线末节点 rpm 恰好等于它们的 `redline`**，所以两台 V12 按同一规律取末节点：

| 文件 | 补入 `redline` | 依据（扭矩末节点） |
| --- | --- | --- |
| `carengine_v12.json` | **7300** | `{"rpm": 7300, "torque": 470}` |
| `dieselengine_v12.json` | **5300** | `{"rpm": 5300, "torque": 640}` |

（7300 / 5300 也正是之前记录在案的"原定值"。）

**另外**：这两个文件的 `sound` 块末尾**曾有多余逗号**（Gson 宽松模式接受了它，所以问题才以 `redline` 的形式暴露出来）——**用户已自行删除**，本轮核实 43 个包内 JSON **严格解析全部有效**。

**逐台审计结果**（新增 `tools/EngineAudit.java`，用**真实** `EngineCurve` / `Powertrain` / `Gearbox` 类 + 真实配件数据，复刻 `parseEngine → validate` 路径）：

| 引擎 | redline | 校验 | 升挡转速 | 极速（6sp+0.36） | 起步 |
| --- | --- | --- | --- | --- | --- |
| carengine_l4 | 5800 | ok | 5800 | 157.5 | 0.37 g |
| carengine_l6 | 6000 | ok | 6000 | 162.9 | 0.63 g |
| carengine_v6 | 6200 | ok | 6200 | 168.4 | 0.50 g |
| carengine_v8 | 7000 | ok | 7000 | 190.1 | 0.76 g |
| **carengine_v12** | **7300（补）** | **ok** | 7300 | **198.2** | 0.79 g |
| dieselengine_l4 | 4800 | ok | 4175 | 130.3 | 0.71 g |
| dieselengine_l6 | 4900 | ok | 4675 | 133.1 | 0.75 g |
| dieselengine_v6 | 5000 | ok | 4650 | 135.8 | 0.74 g |
| dieselengine_v8 | 5200 | ok | 5200 | 141.2 | 0.76 g |
| **dieselengine_v12** | **5300（补）** | **ok** | 5300 | **143.9** | 0.79 g |
| electricmotor | 12000 | ok | 8500 | 119.7（配 `trans_ele`） | 0.89 g |

**结论：11/11 全部通过校验**；功率峰值全部落在 `[idle, redline]` 内；两台 V12 现在都在 200 km/h 上限内（198.2 / 143.9）。

#### 审计顺带查出的两点，已确认**不是**缺陷

1. **电动机配多挡箱会算出 325.9 km/h**（超 200 上限）。但它**装不上**多挡箱：`electricmotor` 声明了 `requirement: {attachment tag: transmission, attachment condition: electric}`，而 `trans_ele` 是唯一带 `condition: electric` 的变速箱。配自己的单速箱是 **119.7 km/h**，且单速箱 **从不升挡**（实测 `gearFor` 在 0–60 m/s 恒为 1），符合 §2.2 的说明。**未改动数据。**
   > 我曾就这一点向用户提了一个基于错误前提的问题（把电动机配多挡箱当作可能配置），用户指出配对规则后核实纠正。
2. **11 台引擎的扭矩首节点都在 1000 rpm，而 `idle` 是 800**，与"首节点应在 idle 或更低"的填写规则不符；效果是静止起步查到 1000 rpm 的扭矩（偏有力）。这是**全体一致的调校选择**（首节点值即"起步扭矩"），**用户确认保持现状**。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`tools/EngineAudit.java` 独立编译运行；11/11 引擎 JSON 与 43/43 包内 JSON **严格解析有效**。**未实机启动确认日志**。

> ⚠️ `run/config/haloomnimotive/packs/` 下的运行期副本仍是旧的，需要 `clean runClient` 同步一次才会带上补入的 `redline`。

---

### 2026-10-08 — V12 换挡声音：混音器交接**速率**上限

**需求（用户）**：V12 混出来的声音在换挡处有点怪，推测是混音算法问题，要求优化。

#### 根因（是数据规模问题，不是算法不连续）

V12 素材包有 **35 个层位**（`idle` + `1..33` + `redline`），V8 只有 **10 个**（`idle` + `1..8` + `redline`）。而**一次换挡掉的转速区间由变速箱齿比决定、与引擎无关**（`trans_6sp` 的 1→2 步长 0.738 → 约 29.4% 区间）。于是：

| | 层数 | 层位间距 | 换挡跨层 | 平均每层 | **最坏单 tick** |
| --- | --- | --- | --- | --- | --- |
| V8 | 10 | 0.1111 | **2.65** | 3.8 tick | 1.04 |
| V12 | 35 | 0.0294 | **10.00** | **1.0 tick** | **3.93** |

**V12 在一个 tick 内交叠 4 段不同录音（各自不同播放速率）**，半秒内拼接 10 段 —— 这就是怪声的来源。

先用复刻 `kernelWeights` 的探针确认**权重场本身没有缺陷**：帐篷基在全程**连续**（V8 最大权重台阶 0.0029、V12 0.0110），且任何时候**只有 2 层在响**（与设计一致）。所以问题**纯粹是速率**，不是连续性。

#### 改动

1. **新增 `MIX_MAX_BANDS_PER_TICK = 1.0`**：给**混音器自己的转速输入**加一道速率上限，单位是**层/tick**（`maxStep = 上限 × 层位间距 × (redline − idle)`）。按**层位间距**表达是关键 —— 密包自动放慢、疏包几乎不受影响，对 5 层或 50 层的包都成立，不需要针对某个包调参。
2. **`Active` 新增 `mixRpm` / `hasMixRpm` / `bandSpacing`**；`bandSpacing()` 取**互不相同 band 的最小间距**（最紧的交接，按最坏情况限速）。
3. **权重与音高都改用 `mixRpm`**：此前权重用 `rev`（显示缓动值）、音高用实时 `rpm`，两者在换挡中并不同步 —— 这本身就是一处不一致，一并修掉。

**参数用数据选**（`tools/MixRateProbe.java`）：全油门拉完整个区间约 3 秒，V12 需要 **0.57 层/tick**、V8 需要 0.15 —— 所以上限**必须 > 0.57** 才不干扰正常驾驶。`0.5` 会拖慢 V12 的普通加速（声音跟不上转速表），**故不可用**；`1.0` 是不干扰正常驾驶的**最低值**，且让 V12 换挡恰好铺满 **10 tick**（= 它本来该有的换挡窗口）。

| 上限（层/tick） | V8 最坏 | V12 最坏 | V12 铺开 |
| --- | --- | --- | --- |
| 无限（**前**） | 1.04 | 3.93 | ~5 tick |
| 0.50 | 0.50 | 0.50 | 20 tick（**干扰正常拉转**） |
| **1.00（现）** | **1.00** | **1.00** | **10 tick** |
| 1.50 | 1.04 | 1.50 | 7 tick |

**正常驾驶完全不受影响**：全油门 0.57 / 0.57、匀速 0.057、V8 全油门 0.15 —— 全部远低于 1.0，每 tick 目标都在限内、`mixRpm` 精确落在目标上。**只有阶跃（换挡、落地）才触发限速。**

#### 顺带发现并纠正一处**文档与注释的假断言**

`LayerPitch` 的头注释与 `docs/engine-sound.md` §3.1.2 都写着"交接处两层音高**完全相同**（0.00 音分）"。**这是错的。** 实测（`tools/PitchContinuityProbe.java`，用真实 `LayerPitch`）：

```
两层在交接点的播放比 = rpm/nu_k 与 rpm/nu_k+1  ->  比值 = nu_k+1/nu_k   （rpm 约掉了）
```

就是说不交接点音高差**恒等于相邻层位的录制转速比**，**与按层曲线无关**，所以"按层适配"与"平 1.0"在这一项上**一模一样**：

| 层位 | 平 1.0 | 按层适配 |
| --- | --- | --- |
| V8 `4→5` | 306.6 音分 | **306.6 音分（相同）** |
| V8 `0→1` | 1075.4 音分 | **1075.4 音分（相同）** |
| V12 `0→1`（35 层） | 371.0 音分 | **371.0 音分（相同）** |

**按层真正解决的是绝对音高**（输出音高与转速成正比且单调，层心处恒等变换），这一点仍然成立、必须保留。而**交接点音高差由几何决定**：要真正同音高，层位阶梯得按**等比**排（`idle × (redline/idle)^band`）；实测等比能把 V12 的 371 音分降到 113、V8 的 1075 降到 417，但代价是**每段素材都被重采样到没录过的音高**（V12 上限 1.033×、V8 1.128×），改变素材本身的性格 —— 而那正是这条曲线存在的意义。**故保持等差阶梯**，并且它在均匀阶梯下其实是**最优选择**：`音高差 = 1 + h/nu_k`，台阶越小越小，**所以层位越密的包在交接点反而越干净**（V12 的 371 优于 V8 的 1075）。

> ⚠️ 两个结论互为补充：**交接点的音高差改不了（改要动阶梯、有代价），交接的速率可以限、且无副作用**。密集包该修的是后者。

**文档**：`docs/engine-sound.md` §3.1.2 更正那处 0.00 音分断言并补上实测表 + 两种阶梯的权衡；新增 §3.1.4"交接速率上限"（速查表、上限选择依据、正常驾驶不受影响）；字段速查表同步。`LayerPitch` 头注释重写。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`tools/MixRateProbe.java`（选参数）、`tools/MixerLayerProbe.java`（权重场连续性、跨层计数）、`tools/PitchContinuityProbe.java`（音高连续性，用真实 `LayerPitch`）、`tools/MixerFixProbe.java`。**未在游戏内试听** —— 本机无法听到音频，参数是按"V8 无此问题"这一实测基准标定的。

> 教训（本轮）：**先量后改**。我先猜是"交接点音高不连续"，探针一测发现 V12 在那一项上**比 V8 还好**（371 vs 1075 音分），于是推翻该假设、回到真正的量（交接次数）。同时发现文档里一个流传已久的"0.00 音分"断言是错的 —— 它把一个**比值恒等式**（rpm 约掉）当成了实验结论。

---

### 2026-10-08 — 新增 `docs/grade.md`（爬坡减速专项文档）+ 修掉平地不连续

**需求（用户）**：关于爬坡减速部分，单独写一份文档解释原理与逻辑。

**产出**：`docs/grade.md`（403 行，10 节）。内容按"先现实原理、再本 mod 模型、再代码、再实测、再取舍"组织：

| 节 | 内容 |
| --- | --- |
| §1 | 现实原理：重力坡面分量 `g·sinθ`（**与质量无关**，`m` 在推导中约掉）+ 滚动阻力 `g·cosθ·Crr`（只有这项带质量） |
| §2 | 为什么是 `tan` 不是 `sin`：实体积分的是**水平速度**，沿坡面走单位距离只前进 `cosθ`，故除以 `cosθ` → `g[tanθ + Crr/cosθ]`。并说明 `Crr` 如何从轮胎 `maximum lateral g` 推出（不新增手填常数） |
| §3 | 代码逻辑：射线测坡（4 轮位、取轴平均、`WHEELBASE`/`TRACK`）、**物理用原始坡度而视觉用平滑坡度**（混用会导致两端分叉）、`applyGrade` 的符号与"符号翻转即夹到 0"（因为 `speed` 无符号，否则坡顶会反向操控） |
| §4 | 实测数据（`tools/GradeDocProbe.java`，用**真实** `GradePhysics`）：阻力 vs 坡度、质量敏感性、平地、下坡符号 |
| §5 | 牵引极限 `tanθ ≤ mu` 是**推论**而非写进去的规则；各胎 `atan(mu)` = 21.8°~63.4° |
| §6 | `MAX_GRADE_DEG = 60` 只是防射线异常（80° 会产生 55.6 m/s² 的瞬间减速度） |
| §7 | 取舍与限制（不含风阻、不溜车、不建模悬挂、`G`/`REF_MASS` 两处重复写的原因） |
| §8 | 参数速查表（两个类 + 配件数据） |
| §9 | 公式汇总 |
| §10 | 怎么验证（含游戏内 7 条未做项） |

`docs/README.md` 已登记（文档表 + "我要做的事"索引）。

#### 顺带修掉一个真 bug：`resistance()` 在平地不连续

写 §4.3（平地数据）时探针输出全是 `0.0000`，与 `GradePhysics` 自己的注释"θ=0 时只剩 cos 项，所以这个系数也就是平地滚阻"**直接矛盾**。追下去发现 `resistance()` 开头有一个 `gradeDeg == 0.0` 的提前返回：

| 角度 | 修复前 | 修复后 |
| --- | --- | --- |
| `0.000°` | **0.00000** | **0.17537** |
| `0.001°` | **0.17555** | 0.17555 |

**恰好水平**时滚阻完全不生效，千分之一度的坡就全额生效 —— 函数在 0 处**不连续**，而且与注释矛盾（当时**什么项都没剩**）。删除该提前返回后自然正确：`tan(0) = 0` 让重力项为 0、`cos(0) = 1` 让滚阻项正好等于 `G·Crr`，函数连续（0.17537 与 0.17555 相接）。

成因是典型的**用 `==` 判断浮点零**，把一个**恒等式本该自然成立**的情形写成了特例分支。

**影响面**：平地多出约 0.2 m/s²（越野胎，2685 kg）的滚阻，正是文档一直声称存在的那一项；坡度上几乎无感（10° 时滚阻仅占 9%）。

**回归验证**：重跑既有探针 `tools/GradeProbe.java` / `GradeRunProbe.java`（用真实类）—— 结论不变：重力项与质量无关（1.5t/3t/6t 的 tan 项相同）、**重车总阻力反而略小**（15° 时 3.116 vs 2.669，因为 `REF_MASS/mass`）、牵引极限不变。平地一行现在正确显示 `0.157` 而非 `0`。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`tools/GradeDocProbe.java`（文档里的表）、`GradeProbe` / `GradeRunProbe`（回归）。**未在游戏内逐坡试驾验证**（§10 列了 7 条待做）。

> 教训：**写文档时的"要一个数"往往会把隐藏的不一致逼出来**。这次是因为要给 §4.3 填平地数据，才发现一个与自身注释矛盾的提前返回 —— 若只读代码不跑数，会一直以为滚阻在平地生效。

---

### 2026-10-08 — 牵引极限 + 轮胎空转（坡上"爬不动"的正确表现）

**需求（用户）**：车停在坡上无法继续上坡，游戏表现是**踩油门时轮胎和引擎都不转**；应该表现为**打滑**——轮胎和引擎转动、轮胎摩擦产生烟雾，并且**可以转向但车留在原地**。

#### 根因：推力模型没有摩擦上限（一个原因、三个症状）

三个症状同源：

| 症状 | 代码原因 |
| --- | --- |
| 车无力地被"粘"在坡上 | **没有摩擦上限**：引擎出多少推力就全部施加到地面 |
| **引擎不转** | `updateEngineSpeed` 用 `rpmAt(speed, gear)`；`speed ≈ 0` → 显示**怠速 800**，即使全油门 |
| **轮胎不转** | `wheelAngle` 按 `speed × DT / R` 累加；`speed = 0` → 不转 |

加上真实上限后：`a_max = mu × G × cos(θ)`（沿法线 `N = m·g·cosθ`，除回质量）。坡越陡，能传的力越少；而传动链**要**传的 `driveAccel` 不随坡度变小 → **打滑**。

#### 改动

1. **`applyTractionLimit(driveAccel)`**：在**施加推力的两处**（前进 W 分支 2717/2740 行）调用。**加在推力上、不含重力分量**——重力不经过接地面，不是摩擦要传的力。顺序正确，所以"轮胎空转、车不上去"**自然出现**，无需专门写规则。
2. **`tractionLimitAccel()`**：`maxLateralG × G × LONGITUDINAL_GRIP_SCALE × cos(terrainPitch)`。用**原始** `terrainPitch`，与坡度阻力同一个量，两者不会各说各话。
3. **`LONGITUDINAL_GRIP_SCALE = 1.15`**。取 1.0 会**在平地上就打滑**，见下。
4. **`SLIP_GRIP_FRACTION = 0.75`**：打滑后抓地进一步下降（动摩擦 < 静摩擦），所以"失去抓地"是**陷阱**：维持一个坡所需油门 < 从打滑恢复所需油门。
5. **引擎自由升转**：打滑时 `updateEngineSpeed` 改走 `airborneRpm`（轮胎不再约束曲轴，与腾空同理）。
6. **轮胎空转**：`wheelAngle` 改由 `getWheelSpinRate()`（显示转速对应的该挡车速）驱动，乘 `SLIP_WHEEL_VISUAL_SCALE = 3.0` 以便看清。
7. **烟雾**：复用甩尾的 `spawnTireSmoke`，固定 `SLIP_SMOKE_COUNT = 3`/轮。
8. **同步**：新增 `WHEEL_SPIN` synced 布尔 —— 远端客户端不跑物理、也不做别人的地形射线，推不出这个状态，而"轮子转、车身不动"正是它唯一的可见信号（与 `REVERSING` 同理）。
9. **转向无需改动**：`yawRate` 向 `turn × omega` 爬升，本就与车速无关，零速也能转。

#### 关键：为什么 `LONGITUDINAL_GRIP_SCALE` 是 1.15 而不是 1.0

`maximum lateral g` 顾名思义是**侧向**抓地，而轮胎**纵向**抓地上限比侧向高 10~30%（滚动接触面沿行进方向发育抓地）。但选 1.15 还有一个**必须满足的硬约束**：出货数据里 `m12` 的 `engine efficiency` 是 **1**，于是 1 挡全油门需求为

| 引擎 | 1 挡需求 | 需要 ≥ | 1.15 的结果 |
| --- | --- | --- | --- |
| V8 | 0.873 g | 1.11× | **抓得住** |
| V12 / 柴油 V12 | 0.908 g | 1.135× | **抓得住** |

**任何 < 1.135 的值都会让 V12 在平地全油门起步时打滑**，那会破坏既有手感。我先试过 0.98 然后 1.0（都平地打滑），是被 `tools/TractionProbe.java` 逐值测出来的，不是推出来的。

> ⚠️ **值得记录**：出货载具起步时**几乎用满抓地**（0.87~0.91 g 推力对 0.92 g 纵向抓地）。这是**既有标定的性质**：文档一直建议底盘 `engine efficiency` 取 0.85~0.90，而 m12 填的是 **1**。若调到 0.9，此处余量会明显变宽。

#### 实测（`tools/TractionProbe.java`，真实 `Powertrain` + 真实配件数据）

打滑开始于（V8、1 挡全油门、越野胎）**18.4°**；各胎：drift 平地上就（其抓地远低于需求）、offroad **18.4°**、street 37.5°、sport 58.1°、race 66.7°。

坡度—结果（V8、越野胎）：

| 坡度 | 摩擦天花板 | 结果 |
| --- | --- | --- |
| 0° | 9.03 | 抓得住（需求 8.57） |
| 15° | 8.72 | 抓得住 |
| 20° | 8.48 | **打滑**，净推力 +2.79 → 缓慢上爬 |
| 30° | 7.82 | 打滑，净推力 +0.20 → 几乎不动 |
| **35°** | 7.39 | 打滑，净推力 **−1.32** → **原地不动**（用户报告的场景） |
| 45° | 6.38 | 打滑，净推力 −5.02 |

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；`tools/TractionProbe.java`。**未在游戏内试驾** —— 空转的视觉效果（轮子转速倍数、烟雾量）是按数值设的，**需要你实际看**。

**文档**：`docs/grade.md` 新增 §6"打滑与空转"（成因表、力上限推导、1.15 的依据、打滑后的三种表现、实测表），并重排 6~11 节编号、补 §9 参数速查与 §10 公式汇总；`§0` 那句过时的"1 挡起步 0.76 g"更正为实际口径 0.87 g（旧值来自已改写的 `Powertrain` 口径）；§11 验证清单补两条可观察现象。

> 教训（本轮）：**数值型参数一定要用探针逐值扫，不能"看着合理就填"**。我先填 0.98、再填 1.0，两次都平地打滑，直到扫出 1.135 这个下限才发现真约束在"出货效率填了 1"上，而不是在"合理的摩擦系数"上。

---

### 2026-10-08 — ⚠️ 严重事故：新增同步字段插入到中间，导致旧存档车辆消失 + 蓝图站崩溃（已修）

**用户报告**：车子没了；打开蓝图站让本地存档崩了。

**根因（我的错，机制已用字节码确认）**

给轮胎打滑加的 `WHEEL_SPIN` 是一个 `SynchedEntityData` 字段，我把它**声明在 `REVERSING` 后面（第 8 位）**。而：

```java
// ClassTreeIdRegistry.define(cls):  按“首次调用顺序”发号
// SynchedEntityData.Builder(entity): itemsById = new DataItem[ID_REGISTRY.getCount(cls)]
// SynchedEntityData.Builder.build(): 逐个检查 itemsById[i] != null，遇到 null 就抛
//     IllegalStateException: Entity class X has not defined synched data value N
```

也就是说**同步字段的编号完全由声明顺序决定**。插到中间会把它之后**所有**字段的编号往后挤一位（本次 20 个字段里有 12 个被挤），旧存档里按旧编号存储的实体数据于是对不上注册表 → `build()` 发现空槽并抛异常。

**后果链**：
1. `EntityType.loadStaticEntity` 抛异常 → 实体加载被跳过 → **车辆从世界里消失**（但存档里的数据没有被删除）；
2. 之后每一次与它交互（`ServerboundUseItemOnPacket`，也就是**打开蓝图站**）都在服务端线程抛同一个异常 → 报错刷屏、界面打不开。

日志证据（`run/logs/latest.log`）：

```
[Server thread/WARN] Exception loading entity:
java.lang.IllegalStateException: Entity class VehicleWheelEntity has not defined synched data value 16
    at SynchedEntityData$Builder.build(SynchedEntityData.java:187)
    at Entity.<init>(Entity.java:267)
    at VehicleWheelEntity.<init>(VehicleWheelEntity.java:598)
```

**修复**：把 `WHEEL_SPIN` **移到字段列表末尾**（现在是第 [19] 个，`WEAPON_FIRED` 之后），使 [0]…[18] 的编号与改动前**逐一相同**。并在该字段上写明铁律：

> **同步字段只能追加在末尾，绝不能插入到中间、也不能删除或调换顺序。**

**存档可恢复性（已核实）**：
- `loadStaticEntity` 只是**跳过**并记一条 WARN，**不会删除**实体数据；
- 崩溃后（21:11:46）世界确实在 21:12:22 保存过一次，但车辆所在的 `entities/r.-2.1.mca` 时间戳仍是 **2026/9/15 20:26** —— **没有被重写**，数据还在盘上；
- 修复后已验证完整备份：`run/saves/新的世界.backup-before-fix`（945 文件 / 1912.9 MB）。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；编译产物中 `EntityDataAccessor` 字段数为 20，顺序为 [0]VEHICLE … [16]THROTTLE [17]HURT_EVENTS [18]WEAPON_FIRED [19]WHEEL_SPIN。**⚠️ 尚未在游戏内确认车辆已回来** —— 需要用户进存档实测。

**教训**：这是一条**必须记入规范**的 Minecraft 平台铁律，而不是一次性疏忽：

1. **`SynchedEntityData` 的字段顺序 = 存档的线格式**。改它就是改存档格式；
2. **只能追加**。删除、插入、重排都会让所有既有存档的实体加载失败，且失败是**静默的**（只记 WARN，车直接消失），用户看到的是"东西没了"而不是"报错了"；
3. 因此**任何同步字段的改动都必须单独确认**，不能和功能改动混在一起顺手加。

---

### 2026-10-08 — ⚠️ 事故第二次：把 `WHEEL_SPIN` 移到末尾**并没有修好**，真正的修复是**去掉该字段**

**用户反馈**：`./gradlew.bat clean runClient` 后**仍然崩溃**。

**我上一次的修复是错的。** 我判断"插到中间挤掉了编号，移到末尾即可"，但实测证明：**加在末尾同样崩**，而且**这次连旧存档都没碰**（异常发生在 `Entity.<init>` 里，与存档无关）：

```
IllegalStateException: Entity class VehicleWheelEntity has not defined synched data value 27
    at SynchedEntityData$Builder.build(SynchedEntityData.java:187)
    at Entity.<init>(Entity.java:267)
    at VehicleWheelEntity.<init>(VehicleWheelEntity.java:610)
    at VehicleViewport.setVehicle(VehicleViewport.java:91)      <- 设计台预览直接 new 一个载具
    at DesignDeskScreen.init(DesignDeskScreen.java:133)
```

**真正机制（这次是用游戏内实测数据定位的，不是推断）**

我加了一个临时诊断打印 accessor 的真实 ID，跑游戏拿到：

```
[synchdiag] accessor ids = [8, 9, 10, ... 27]     // 20 个字段
[synchdiag] accessor ids = [8, 9, 10, ... 26]     // 19 个字段（去掉 WHEEL_SPIN 后）
```

- 原版 `Entity` **以 `Entity.class` 注册了 8 个** synched 字段（`DATA_SHARED_FLAGS_ID` … `DATA_TICKS_FROZEN`，已反汇编确认）
- `ClassTreeIdRegistry.define` 的号 = `getLastIdFor(cls) + 1`，而该查询**向上遍历父类** → 所以本类字段从 **8** 开始编号
- `Builder.itemsById` 按**最高 id + 1** 分配 → **0–7 槽本类永远填不到**
- `Builder.build()` 遍历数组，**遇到 null 就抛**

**结论**：不是"位置"问题，而是**这个类不能新增同步字段**。19 个可用、20 个必崩（加在哪儿都一样）。

**修复**：**完全删除 `WHEEL_SPIN`**（回到 HEAD 之前就存在的 19 个字段），打滑视觉改为**只服务本地驾驶员**（`isWheelSpin()` 直接返回本地字段）。代价：**远端旁观者看不到打滑车辆的轮子转动**（烟雾仍在，因为那是服务端生成的）。这是刻意接受的限制，理由与替代方案都写在字段块注释里（要同步就走 `network/` 自定义包）。

**这次做了确定性验证**（上一次的验证有漏洞：设计台是手动打开的，那几次运行根本没触发实体构造，所以"无报错"什么也证明不了）：
在 `onServerStarting` 里临时构造一个载具并打印结果 → `[selftest] vehicle constructed OK: true`，且整份日志 **0 个 ERROR / 0 个 `Exception loading entity`**。自检代码已删除。

**文档**：`docs/design.md` §3.1 更正——原来写"只能追加在末尾"，实际是"**不能新增任何同步字段**"，并补上实测对照表（19 可用 / 20 必崩）、机制推导与替代方案。

**教训（比上次更深一层）**：
1. 上一轮我**用推理代替了实验**，得出一个错误结论并写进了规范。这次靠"跑起来打印真实数字"才定位到 8–27 这个偏移。
2. 更严重的是**验证方法本身有漏洞**：我用"日志里没有报错"当作通过，但那条代码路径根本没被执行。**验证必须确定性地执行到被测代码**，而不是"看日志没红就算过"——已把 `onServerStarting` 自检这个手段记下来。

---

### 2026-10-08 — 修复：卡在坡上不打滑（牵引判据漏掉了重力沿坡分量）

**用户反馈**：并没有预期的"卡在半坡打滑"。

#### 根因

`applyTractionLimit` 最初只把**引擎推力**与摩擦上限比较，**没有算上"把车按在坡上不后退"所需的那部分力**。车快停下时引擎在低转、1 挡推力很小，于是判据得出"没打滑"：

| 越野胎 35°、1 挡低速 | 数值 |
| --- | --- |
| 摩擦上限 `mu·G·1.15·cosθ` | 7.39 m/s² |
| 重力沿坡分量（必须被按住） | 6.87 |
| 引擎推力 | **仅约 5** |
| **修复前判据** | 5 < 7.39 → **判定"抓得住"** ← 错 |
| **修复后判据** | 5 + 6.87 = 11.87 > 7.39 → **打滑** |

**修法**：摩擦需求改为**两件事之和**

```
摩擦需求 = 引擎推力 × 油门  +  max(0, 重力沿坡分量)
摩擦需求 > 摩擦上限  →  打滑，可传递的力降到 上限 × 0.75
```

- **重力分量不乘油门**：坡必须被按住，与油门无关。这也正是"收油不会掉抓地"的原因。
- **推力要乘油门**：`driveAccel` 是**全油门**值；不乘则轻点油门爬缓坡也会被判打滑。

于是"轮子空转、引擎升转、冒烟、车不动"**由模型自己得出**，不需要写特例。

#### 实测（`tools/TractionFixProbe.java`，真实 `Powertrain`）

打滑开始于（V8、1 挡、全油门 1.4 m/s）：越野胎 **2.7°**、街道胎 15.5°、运动胎 39.9°、竞赛胎 53.8°、漂移胎平地上就。

坡度—结果（越野胎）：

| 坡度 | 可传递 | 重力沿坡 | 净力 | 表现 |
| --- | --- | --- | --- | --- |
| 20° | 6.76 | 3.57 | +3.19 | 打滑，缓慢上爬 |
| 30° | 6.74 | 5.66 | +1.07 | 打滑，几乎不动 |
| **35°** | 6.72 | 6.87 | **−0.15** | **打滑且不动（冒烟）** |
| 40° | 6.70 | 8.23 | −1.53 | 打滑且不动 |

#### ⚠️ 必须说明的副作用：阈值偏低

越野胎 **2.7°** 就判打滑，这是**既有标定的必然结果**，不是这个特性的调参失误：出货载具 1 挡**全油门**推力 **0.873 g**，越野胎纵向抓地仅 **0.92 g**，余量只有 **5%**。再叠上任何坡度所需的重力分量就超了。而且 `W` 是**开关式**输入，所以"全油门"就是玩家按住 W 的常态。

想让缓坡不打滑，两条路（都不是我擅自改数据）：把 `LONGITUDINAL_GRIP_SCALE` 调大，或把底盘 `engine efficiency` 从 **1** 降到文档一直建议的 0.85~0.90（需求会降到 0.79 g，立刻宽裕）。

**文档**：`grade.md` §6.2 更正（原写"不含重力分量"，那正是缺陷）、§6.4 换成新实测与阈值说明；新增 `tools/TractionFixProbe.java`。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；探针用真实类算全部表格。**未在游戏内试驾**（本轮几次尝试自动运行客户端都在世界加载前卡住，未能取得驾驶中的实测数据；诊断代码已全部移除）。

> 教训：这个缺陷是**用推理定位的**，代价是绕了很久（先后误判为"没接线""轮胎不对""服务端 terrainPitch 没测"）。事后看，正确的第一步应该是：**把判据涉及的每个量在坡上打印出来**——`limit / driveAccel / gradeAccel` 三个数并排一看，"漏了 gradeAccel"是显然的。探针里我把三列并排之后，缺陷立刻可见。

---

### 2026-10-08 — 打滑时可以转向（甜甜圈）

**需求（用户）**：打滑时应该能进行转向，类似现实里的甜甜圈特技。

#### 根因：转向速率与车速成正比

```java
double omega = steering ? Math.min(this.speed / this.turnRadius, OMEGA_CAP * this.steerSpeedDamp()) : 0.0;
```

打滑时 `speed ≈ 0` → `omega ≈ 0` → **车完全转不动**。而现实中打滑的车恰恰能转：轮胎纵向滑着但**侧向仍有抓地**，所以车能绕自身打转。

> ⚠️ 这个缺陷源于我上一轮的**错误判断**：我在代码注释和 `grade.md` §6.3 里都写了"转向本来就不依赖车速…无需改动"。**那是错的**——它依赖车速，而且正是在打滑时依赖得最要命。已更正注释与文档。

#### 改动

```java
private static final double SPIN_TURN_OMEGA = 1.4;   // rad/s ≈ 80°/s，约 4.5 秒一圈
if (steering && this.wheelSpin) {
    omega = Math.max(omega, SPIN_TURN_OMEGA);
}
```

- 是**目标速率的下限**，**不绕过转向斜坡**（3.0 rad/s²），所以旋转在约 0.5 秒内逐渐加上去而不是瞬间锁定。
- 打滑时车速≈0，`steerSpeedDamp` 本来就是 1.0，不受影响。
- 速度上来后 `wheelSpin` 为假，恢复正常转向（8 m/s 时运动学速率 2.0 rad/s > 1.4，本就由它主导）。

#### ⚠️ 已知限制：是"原地打转"，不是"画圆轨迹"

本 mod 的车速是**无符号标量**（方向另由 `velocityYaw` 承载），打滑时车只能**绕自身旋转**，不会像真车那样一边转一边画出一个圆。要做真正的圆形轨迹，需要让侧向速度成为运动模型的一等公民——那是对整个纵向/侧向模型的重构，**本版没做**，已在 `grade.md` §6.3 明确写出。

**文档**：`grade.md` §6.3 更正"无需改动"的错误结论、补上甜甜圈实现与"原地打转 vs 画圆"的限制；§9.2 参数表同步（并移除已删除的 `WHEEL_SPIN` 行、补回"本类不能新增同步字段"的说明）。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**；转向速率与斜坡的配合用独立计算核对过（1.4 rad/s 经 3.0 rad/s² 斜坡 8 tick ≈ 0.4 s 达到；一圈 4.5 s）。**未在游戏内试驾**。

---

### 2026-10-14 — 落实炮台武器命中音效（`hit` / `super_hit` / `kill`）

**需求**：落实 `m41hmg.json` 的 `sound` 块里 `hit` / `super_hit` / `kill` 三个键。定义是：

| 键 | 触发 | 听众 |
| --- | --- | --- |
| `hit` | 子弹**击中实体** | **所有载具成员** |
| `super_hit` | 子弹击中实体，且**对该实体造成了 ≥ 其血量上限 1/2 的伤害** | 同上 |
| `kill` | 子弹**击杀**实体 | 同上 |

即这三个键是**乘员反馈**（"这发打实了 / 打得很重 / 打死了"），不是旁观者信息——炮手盯着瞄准镜，看不到命中提示，必须听得到。三者为**互斥的三种结果**，不叠加。

**现状**：`m41hmg.json` 里上一轮只落实了 `fire`（见同页 2026-10-06 那条），`hit` / `super_hit` / `kill` 与素材（`weapon/hit.ogg`、`super_hit.ogg`、`kill.ogg`）**都已存在但完全没接线**：解析器不认识这三个键，代码里也没有任何地方在命中时出声。

**改动**：

1. **`WeaponSoundSpec` 从 `(fire, volume)` 扩成 `(fire, hit, superHit, kill, volume)`**，新增 `impact(ImpactKind)` 取键与 `ImpactKind{HIT, SUPER_HIT, KILL}` 枚举；`isEmpty()` 改为"**四个键全空**"才算空。
2. **`PackManager` 逐键解析**（新 `soundFolder(s, key)` 助手）：**一个键写坏只丢它自己**，不会连开火声一起废掉——上一轮"整个 sound 块出错就整块丢弃"的写法在键变多之后代价太大。缺省的键就是 `null`（该结果静音）。
3. **子弹携带开火武器的 `sound` 块**：`LargeCaliberBulletEntity` 新增 `weaponSound` 字段与 `setWeaponSound`，`shoot(...)` 多一个参数，`VehicleWheelEntity.fireWeapon` 传 `weapon.sound()`。字段服务端 only、**不做同步**（客户端既不算伤害也不发包）。调试命令 `/haloomi fire` 打出的无主弹是 `EMPTY`，自然无声。
4. **分类在 `onHitEntity`**（顺带重构）：把 `hurt()` 的返回值记到 `connected`，**只有真正吃下伤害才出声**——盾牌弹开后 `hurt()` 返回 false、无敌目标与已经在死的怪同理，此时**一声不响**，而不是报一次没落地的伤害。分类：
   - 击杀：`target instanceof LivingEntity && isDeadOrDying()`（**读在受击之后**）→ `kill`；
   - 重击：`damage >= getMaxHealth() * 0.5F` → `super_hit`。`>=` 对应"大于等于 1/2"；分母是**目标当前的血量上限**，所以带属性修饰/装备加成的怪按它**实际**的血量判定；
   - 其它 → `hit`。
   优先级自上而下，**击杀只响 `kill`**（它必然也越过了重击线）。"伤害"取的是**这一发实际造成的伤害**（`effectiveDamage()`，已含 `decay start`→`range` 距离衰减）。
5. **新增 `entity/ImpactSoundDispatcher`（服务端）**：给一次命中定结果、取音效、发给**开火载具的全体乘员**（`shooter.getRootVehicle()` → 遍历 `getPassengers()` 里的 `ServerPlayer`）。武器没配那个结果**连包都不发**。
6. **新增 `network/WeaponImpactSoundPayload`（服务端 → 乘员）**：`sound` 标识 + **弹着点** + 音量，在 `registerPayloads` 里用 `playToClient` 注册。客户端 `VehicleSoundManager.playImpact` 复用已有的 `playOne`（目录或单文件两种形式都支持）。

**为什么这一条必须新增网络包**（本项目的音效此前一直标榜"零新增包"，见 engine-sound.md §8）：另外两个服务端事件（`HURT_EVENTS` / `WEAPON_FIRED`）都能用**同步计数器**解决，因为客户端要知道的只是"**发生了几次**"、事件本身**无参数**、判据客户端也看得到。命中有三个参数（**哪个结果**、**哪个音效**、**打在哪里**），而 `super_hit` 与 `kill` 的判据（伤害值、目标血量）**在客户端根本不存在**——不是懒得算，是没有可算的输入。所以这里破例加包，并且**只发给该车乘员**。

**与开火音效的已知限制对比**：开火那边计数器不带槽位，两把都配音效的武器会一起响（§7.7）；命中这边**更准**，因为分类发生在**子弹**上，而子弹知道自己是从哪把枪出来的。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。另写了一个临时校验器（跑完已删除，`build.gradle` 已还原），用**真实类**核对了三件事：

1. 用真实 `m41hmg.json` 按 `PackManager` 的同一套键查法解析 → `fire/hit/super_hit/kill` 四个标识与 `volume=1.0` 全部就位，`isEmpty()=false`；
2. 每个标识都能在**真实包资产目录**里解析到 `.ogg`（单文件形式与目录形式各查一遍）——这是"静默无声"的经典失败模式；
3. `WeaponImpactSoundPayload` 的 codec 形状（复用其**私有 `VEC3`**）在一个 `FriendlyByteBuf` 上往返，字段无缺失、无重复、**残留字节 0**。

**未做真机试听**（本环境无音频设备）：`getMaxHealth()` / `isDeadOrDying()` 的守卫、包注册（与 `DesignDeskHintPayload` 同一写法）、命中分类的实际听感都还没有在游戏里过一遍。

> ⚠️ 运行期包副本（`run/config/haloomnimotive/packs/default_vehicle/`）里的 `m41hmg.json` **已经**带上了三个新键（同步逻辑"只增改不删"）。注意 `run/config/` 是**可被覆盖的运行产物**，以 `src/main/resources/packs/` 为准。

**文档**：engine-sound.md §2.5 / §7.7（键表）扩写，新增 **§7.8「武器命中」**（分类规则与优先级、为什么必须发包、听众与位置、与开火音效限制的对比），§8 补上这条**唯一例外**的说明，§5 代码结构表加入三个新文件。

---

### 2026-10-15 — 落实底盘 `hitbox` 字段（原版碰撞箱尺寸）

**需求**：落实底盘的 `hitbox` 字段，对应**原版碰撞箱**大小。

**现状**：两个底盘 JSON（m12、m274）都已写好 `"hitbox":[{"height":2.5,"size":2.5}]` / `[{"height":1.25,"size":1.5}]`，但**全项目只有这两个 JSON 提到它**——`PackManager` 不解析、实体也不读，载具的原版盒一直是硬编码的 `WIDTH=2.0` / `HEIGHT=2.2`（`EntityType.Builder.sized(...)`）。也就是说"所有载具共用同一个碰撞盒"。

**字段语义**（按数据反推，见下"需要确认"）：`size` = **方形底面边长**（x 与 z 相同，原版盒就是方形的），`height` = 盒高，**盒底面贴在实体自身 Y 上**（`getY()` 就是车底）。

**改动**：

1. **新增 `pack/model/HitboxDef`**（纯数据）：`(width, height)` + `DEFAULT = (2.0, 2.2)` + `MIN_SIZE/MAX_SIZE`。`DEFAULT` 就是本字段出现之前硬编码的那个盒，所以**不写 = 行为完全不变**。
2. **`BaseVehicleData` / `ResolvedVehicle` 增加 `hitbox` 字段**；`PackManager` 新增 `parseHitbox`（数组**第一个合法条目**生效；缺 `size`/`height`、非正数 → 跳过并 warn；超出 4.0 → **夹到 4.0** 并 warn；多余条目 → warn 并忽略；全不合法 → `DEFAULT`）。
3. **`VehicleWheelEntity` 改为数据驱动**：新增 `boxWidth` / `boxHeight`，覆写
   `getDimensions(Pose) -> EntityDimensions.scalable(boxWidth, boxHeight)`。这是**唯一**需要的接入点——实体尺寸在 `Entity` 里都汇流到 `getDimensions`，所以子类按自己的盒作答，在原版看来就是"一个尺寸不同的实体"，不需要 mixin，移动/碰撞/踏步/渲染全都自动跟上。
   - `WIDTH`/`HEIGHT` 常量改为 `DEFAULT_WIDTH`/`DEFAULT_HEIGHT`（值取自 `HitboxDef.DEFAULT`，一处定义），`EntityType` 仍用它们做**未解析实例**（设计台预览、vehicle id 还没同步）与**未写该字段的底盘**的回退。
   - `stillAgainstWall` 的墙面探针与 `spawnCollisionSparks` 的贴墙侧位置改用 `boxWidth`（它们本来就该跟着盒边走）。
4. **生效时机放在 tick 里**（`hitboxDirty` 标志 + `refreshHitbox()`），不在解析处直接改盒。

**关键坑：`refreshDimensions()` 不能直接用。** 它是给普通生物的——那些实体的 `position` 是**盒中心**，而本实体的 `position` 是**盒底**（`getY()`）。原版 `refreshDimensions()` 结尾会 `reapplyPosition()` 按中心重算盒，对载具就等于把地板定在 `getY() - height/2`，**整车陷进地里半个车身**；而且它在服务端还会对"变大后卡进地形"的实体做 `fudgePositionAfterSizeChange()`。

**处理**：`refreshHitbox()` 记下 `x/y/z` → `refreshDimensions()` → `setPos(x, y, z)` 重建盒（用 `setPos` 而非 `moveTo`：前者不动 `xo/yo/zo` 与 `yRotO/xRotO`，远端插值不受影响）。**服务端那次"挤出去"的挪位被有意丢弃**：它的判据是服务端独有的（`isClientSide`/`firstTick`），而本载具的物理是**驾驶端客户端预测**的，照做就会把服务端挪到客户端从没预测过的位置 → 直接的位置分歧；不照做则只是"新盒与方块重叠"，下一 tick 由原本的移动碰撞正常解决。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。另写临时校验器（跑完已删除、`build.gradle` 已还原），在**真实 JSON + 真实原版类**上核对：

| 检查 | 结果 |
| --- | --- |
| m12 解析 | `2.5 x 2.5` |
| m274 解析 | `1.5 x 1.25` |
| `EntityDimensions.scalable(...)` 经 `makeBoundingBox` | 底面**正好**在 `getY()`、方形、高 = `height`、x/z 居中（m12/m274 均 true） |
| 无 `hitbox` 键 | 回退 `2.0 x 2.2` |
| 坏条目 + 多余条目 + 9×9 超限 | 取第一个合法条目 `3.0 x 2.0`，超限被夹住 |

**未做真机试驾**：手感变化（下面这条）没有实测。

> ⚠️ **这是一次玩法改动，不只是实现**：m12 的原版盒从 `2.0×2.0×2.2` 变成 **`2.5×2.5×2.5`**（更宽、更高），m274 变成 **`1.5×1.5×1.25`**（更窄、更矮）。这个盒**参与移动解算**，所以 m12 会更早被墙挡住/更难钻缝，m274 反过来。已写进 `m12datasample.md` 的字段说明与 OBB 段的对照。

**字段语义是推断的**：`size` 是单值，而 OBB 用的是 `size:[x,y,z]`，所以"`size` = 方形边长而非仅宽度"（配 `height` 正好是原版的 `sized(w, h)`）是最自然的读法；数组形状则是包作者留的扩展位（一车只有一个原版盒，故只取第一条）。若原意是 `[width, depth]` 或别的，改 `parseHitbox` 一处即可。

**文档**：`m12datasample.md` 新增 `hitbox` 字段说明并改写 OBB 段的"外壳比原版盒大"一段（现在两者都可调、互不相等）；`physics.md` §10 的实体尺寸条目由"硬编码 2×2×2.2"改为"数据驱动 + m12/m274 实际值 + 回退值"。

---

### 2026-10-15 — 落实配件 `appearance hide`、修正 m274 的 `turret index` 键名、确认"无 view = 用座位视角"

**需求**（一次提了三件事）：① 落实 m274 配件里的 `"appearance hide":"glass"`；② m274 司机的 `turret_index`；③ xm250grn 没有 `view` 字段时默认不覆盖视角，用对应座位原本的视角。

**② 键名写错了，已修正**：m274 司机座写的是 `"turret_index":0`（下划线），而解析器、`m12.json` 与 `m12datasample.md` 用的都是**带空格的 `"turret index"`**。写成下划线**不报错、不告警**，只是该座被当成普通乘客座 → 司机拿不到炮（`turretIndexOf` 返回 -1，开火按键直接当松开发送）。已改为 `"turret index":0`，与 `mini turret` 槽位的 `"index":0` 对上，于是**司机兼炮手**成立。文档里补了一条 ⚠️ 说明该键名不能写成下划线。

**① 新增 `appearance hide`**：

- **语义**：`appearance cover` 的反面——写在这里的**底盘**骨骼在**该槽位装上配件时被隐藏**（连同其子骨骼）。它**优先于** `appearance cover` 与底盘 `default appearance`，这正是它的用途：m274 默认外观里有挡风玻璃 `glass`，装上 `mini turret` 后那块位置被炮塔占据，于是把 `glass` 隐藏（若不强于 `default appearance`，这个键就永远没用）。
- **两种写法**：`appearance cover` 与 `appearance hide` 都接受**一个骨骼名**或**一个骨骼名数组**（m274 的槽位同时覆盖 `turret_grn` 与 `lancher_base`）。新助手 `PackManager.boneNames` 负责读取：空串/空白/数字/对象/缺键 → 空列表（`"appearance cover": ""` 仍表示"不覆盖"，与旧数据一致）。
- **数据链路**：`AttachmentDef` / `AttachmentBinding` 的 `appearanceCover` 由 `String?` 改为 `List<String>`（非 null，空列表 = 无），新增 `appearanceHide`；`ResolvedVehicle` 新增 `hiddenBones`（所有**已装备**槽位的 hide 并集，`LinkedHashSet` 去重保序）；渲染侧 `VehicleWheelModel.applyDefaultAppearance` 多收一个隐藏集合，并把它置于判定之前——隐藏的骨骼连同整棵子树一起隐藏，不再按"父显示则子显示"继续。

**顺带修掉一个会让 ① 完全失效的 bug**：①的槽位（`mini turret`）**没有 `bone`**，而它的配件 xm250grn **`model` 为空、也没有自己的 bones**——整块外观由底盘骨骼提供。而 `buildBinding` 在"目录里没有挂点骨"时**直接回退到配件自己的 bones，把目录的 cover 整个丢掉**，于是这个槽位既没有可渲染的骨、也没有被隐藏的骨。已改为：**无论走哪条分支，cover/hide 都取自目录**（它们命名的是底盘骨骼，本就与配件无关）。这个 bug 之前没暴露，是因为既有的每个 cover 槽位都同时有 `bone`，走的是另一条分支。

**③ 核对：已经是"不覆盖"的行为**，没有改代码。`SeatCameraAnchor.firstPersonWorld` / `thirdPersonWorld` / `thirdPersonDistance` 在**没有 `view`（或缺对应 offset）**时返回 null，调用方随即回退到座位自己的锚点：

| 视角 | 有 part `view` | 无 part `view` |
| --- | --- | --- |
| 第一人称 | 炮塔局部 rig（`applyAdvancedCameraAnchor`） | 座位 `advanced first-person offset` |
| 第三人称背面 | 炮塔锚点 + `distance`（`CameraMixin`） | 座位 `advanced third-person offset` |

因此 xm250grn 的炮手（m274 上就是司机）**看到的是驾驶座视角**，只是准心/弹道仍按炮塔算（`muzzle` 有、`weapon` 有、`crosshair` 为空 → 不画投影准心）。这一条已补进 `attachmentsdatasample.md` 的 `view` 说明（含"两个 offset 各自独立判断"）与 m274 例子的注释。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。临时校验器（跑完已删除、`build.gradle` 已还原）：

- **反射调用真实的 `PackManager.boneNames`**，对**真实**的 m12/m274 底盘文件跑一遍：m12 五个槽位 cover 各一个骨骼、hide 全空；m274 `mini turret` = cover `[turret_grn, lancher_base]` + hide `[glass]`；
- 键形态：字符串 / 数组 / 空串 / 空白串 / 数组里混非字符串 / 数字 / 缺键 → 全部按预期（空串与数字得到空列表）；
- `glass`、`turret_grn`、`lancher_base` **确实存在于 m274 模型**（骨骼清单核对），且 `glass` 在 `default appearance` 里（所以"hide 必须强于 default"是必要的，不是推测）；
- 可见性判定在合成骨树上逐例核对：默认显示 `glass`、未列出的子骨自行隐藏；**hide 强于 default 且整棵子树跟随、兄弟不受影响**；隐藏**容器**会隐藏整棵子树；`default appearance` 缺省时全显示但 hide 仍生效；hide 也强于"被配件绑定"；
- m274 司机座键名已是 `turret index`，且与槽位 `index` 相等；xm250grn 无 `view` 键。

**未做真机试看**：`glass` 隐藏后的观感、司机兼炮手的实际操作手感都没有进游戏确认。

> ⚠️ 提一下没动的地方：`buildBinding` 还会把 `["left ..."]` 之外的 `mirrorBones` 该做的事照旧；`appearance cover` 从 `String?` 变 `List` 后，`VehicleWheelModel` 里的 `!= null && !isEmpty()` 判断已随之去掉（空列表天然为空）。

**文档**：`m12datasample.md` 的配件目录说明扩写（cover 支持数组、新增 hide 的语义与优先级、m274 实例）、座位 `turret index` 处补键名警告与"无 view 用座位视角"的指引；`attachmentsdatasample.md` 的炮塔 `view` 段补"可选覆盖 + 各自独立回退"，配件文件段补槽位 cover/hide 的指引。

---

### 2026-10-15 — 落实炮台 `crosshair center dot`（屏幕中心的固定准心点）

**需求**：落实炮台的 `"crosshair center dot"` 字段——"现在中心点不再是原本固定的那个了"。

**现状**：四个炮塔 JSON（m41hmg / m68gau / m79roc / xm250grn）都已经写好该字段（前三个指向 `center_dot1.png`、xm250grn 指向 `center_dot2.png`，两张贴图也都已放在包资产里），但**代码完全不认识这个键**：屏幕中心那个固定准心一直是**硬编码**的 `haloomnimotive:textures/hud/center_dot.png`（`HaloOmniMotiveClient.GUNNER_CROSSHAIR`），所有炮台长得一模一样。

**改动**：

1. `PartAppearance` 新增 `@Nullable ResourceLocation crosshairCenterDot`；`PackManager` 解析 `"crosshair center dot"`（只认字符串，解析失败只丢这一个字段并记 error，与相邻的 `crosshair` 同风格）。
2. `HaloOmniMotiveClient.onRenderGunnerCrosshair` 改用 `gunnerCenterDot(mc)` 解析出的贴图：走**已有的** `SeatCameraAnchor.weaponPartFor(vehicle, seat.turretIndex())`（与投影准心、相机 rig 同一个"这个座位在操作哪个部件"的定义），取该部件的 `crosshair center dot`，**没填就回退到模组自带的通用点**——所以没写这个键的配件外观完全不变。
3. 贴图**按炮塔换**而不是按载具：换炮塔就换准心点，符合"每个炮台带自己的瞄具外观"的数据意图。

**尺寸按 16×16 画**：中心准心就是一个点，所以跨配件取常量（`GUNNER_CROSSHAIR_SIZE`）是自洽的；真正"按原图大小画"的是投影准心 `crosshair`（`GunnerCrosshair` 的既有行为）。已在文档里写明这一点，避免以后有人改了贴图尺寸却纳闷为什么没变化。

**顺带核对（不是本次改的，但值得记一句）**：xm250grn 现在**同时**有 `crosshair: crosshair_grn.png`，所以这个"迷你炮塔"除了中心点，还会在**预测弹着点**画一个投影准心。之前我按它"没有 `view`"推断过它 `crosshair` 为空——那个推断是错的，已在此更正：`view`（相机）与 `crosshair`（HUD）是相互独立的字段。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。临时校验器（跑完已删除、`build.gradle` 已还原）在**真实四个炮塔 JSON** 上核对：

| 检查 | 结果 |
| --- | --- |
| m41hmg / m68gau / m79roc | `center_dot1.png`，且该 `.png` 在包资产里**真实存在** |
| xm250grn | `center_dot2.png`，同样存在 |
| 缺该键的配件 | → null（回退通用点），不抛异常 |
| 非法 ID | → null，**不抛出**（解析被吞掉） |
| 回退用的 `haloomnimotive:textures/hud/center_dot.png` | 存在（否则没填该键的炮台会显示紫黑格） |

**未做真机试看**：两个点在实际画面里的观感（尤其第三人称下与投影准心的叠加）没有进游戏确认。

**文档**：`attachmentsdatasample.md` 的炮塔段补 `crosshair center dot` 的说明（与 `crosshair` 的区别、缺省回退、16×16、贴图要放包资产）。

---

### 2026-10-15 — 修复：m274 的特有车轮模型不显示

**现象**（用户报告）：m274 绑定的特有车轮模型不显示。

**根因：不在模型、不在绑定，在底盘 JSON 的 `visibility` 开关上。**

| 槽位 | `visibility` | 结果 |
| --- | --- | --- |
| m12 `medium wheel` | `true` | 配件模型正常绘制 |
| **m274 `medium wheel`** | **`false`** | `VehiclePartLayer` **整个跳过该配件** → 轮胎模型完全不画 |

`visibility` 管的是"**配件自己的模型画不画**"，与 `appearance cover`（**底盘骨骼**显不显示）是两件独立的事。m274 写了 `"appearance cover":"wheel"`、骨骼映射也齐全，所以 `appearance cover` 让底盘的 `wheel` 骨骼树照常显示——**底盘看起来没问题，唯独轮胎模型没有**，正是这个组合的症状。缺省规则是"有 `bone`（或轮胎骨骼映射）即为 true"，只有显式写了 `false` 才会关掉。

**修法**：m274 的 `medium wheel` 槽位 `"visibility": false` → `true`。

**为什么这是对的（而不是"把底盘轮子也换成配件模型"）**——核对了真实几何：

- m274 底盘 `wheel` 骨骼里是 **12 个小方块**（悬挂臂 `2×10×2`、轮轴/支架 `6×3×3`、`2×2×2` 等），散布在四个轴位周围，**不是轮胎**；
- `wheel_offroad` 配件 geo 里才是轮胎本体（12 个方块，约 `4.7×8.8×3.8`），由 `bone10/bone15/bone16/bone17` 组成，并按骨骼映射复制到四个轮骨。

两者**各画各的、本就该共存**，所以打开 `visibility` 得到的正是"底盘悬挂 + 四只配件轮胎"。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。临时校验器（跑完已删除、`build.gradle` 已还原）把两半判定都照生产代码重述后，跑在**真实**的 geo 与底盘 JSON 上：

| 底盘 | 基座外观 pass | 配件层 | 结论 |
| --- | --- | --- | --- |
| m12（参照） | `wheel` 骨骼树可见 | 有骨骼映射且 `visibility=true` | 绘制 ✔ |
| m274（修前） | `wheel` 骨骼树**可见** | `visibility=false` → **跳过** | **不绘制** ✘ |
| m274（修后） | 同左 | 同 m12 | 绘制 ✔ |

即：修前的 m274 在"底盘骨骼可见"这一项上与 m12 **完全一致**——这解释了为什么只有模型不出现、底盘却正常。

**未做真机试看**：四只轮胎与底盘悬挂的贴合（位置/尺寸/是否有穿插）需要进游戏确认。

**文档**：`m12datasample.md` 的配件目录段补了 `visibility` 的语义（与 `appearance cover` 的区别、缺省规则、这次的实例），因为它正是"模型不显示"最容易误判的一处。

> 另：用户同期把 m274 模型里的 `turret_grn` 骨骼改名为 `turret` 并给 `mini turret` 槽位补上了 `"bone":"turret"`，`appearance cover` 也相应从 `["turret_grn","lancher_base"]` 改为 `["turret","lancher_base"]`——**已核对，与新骨骼名一致**，因此 2026-10-15 上一节 devlog 里写的 `turret_grn` 是改名前的旧名。

---

### 2026-10-15 — 修复：`appearance cover` 只显示具名骨骼、不显示其子结构

**需求**（用户）：`appearance cover` 后绑定的骨骼如果存在子结构，它不会显示子结构；需要**显示绑定的骨骼与它的子结构**。

**背景（同时更正上一条的结论）**：上一节我判定"m274 轮胎模型不显示 = `visibility` 该改成 `true`"——**那个结论是错的方向**，用户随后把它改回了 `false`，理由正当：m274 **在 `wheel` 骨骼下自定义了自己的轮胎**，不该显示成通用轮胎模型。所以 `visibility:false` 是**正确**的配置（不画通用配件模型，外观全部由底盘骨骼提供），真正的毛病在**底盘骨骼这一侧**：`appearance cover` 没能把子结构显示出来。

**根因**：`VehicleWheelModel` 的可见性遍历里，每个骨骼只按**自己**是否被具名来决定（`default appearance` / 绑定骨 / 覆盖），父级的结果**不向下传递**。于是：

| m274 骨骼 | 方块数 | 改前 | 说明 |
| --- | --- | --- | --- |
| `wheel`（被 cover） | 12 | 显示 | 悬挂/轮轴一类结构件 |
| `wheelL0Turn`（直接子级） | 0 | 显示 | 只是个载体骨 |
| **`bone2`…（孙级，轮胎本体）** | **12** | **隐藏** | 谁都没提到它 |
| `turret`（被 cover） | 0 | 显示 | 载体骨 |
| **`barrel`（子级，炮管）** | **4** | **隐藏** | 同上 |

也就是说"覆盖"只覆盖到**它自己**（以及碰巧被具名的直接子级），**部件本体的几何体在更深一层，全被隐藏**——正是用户描述的"绑定的骨骼有子结构但不显示"。

**修法**：把可见性改成**子树判定**（`VehicleWheelModel.applyAppearanceToBone`），顺序为

1. `appearance hide` 命中 → 隐藏（数据显式指定，最优先，**即使在"被显示"的子树内也生效**）；
2. 处于**被隐藏**的子树内 → 隐藏（隐藏一个容器就隐藏它整棵子树，"hide 整块"与 `appearance hide` 都靠这条）；
3. 处于**被显示**的子树内 → 显示（**这就是本次要的递归覆盖**：具名/覆盖的骨骼带着整棵子树显示）；
4. 否则按 `default appearance` / 绑定骨判定，谁都没提到 → 隐藏。

> 每访问一个骨骼都必须 `setChildrenHidden(false)`：GeckoLib 的 `setHidden(x)` 内部会**顺带**调用 `setChildrenHidden(x)`（已核对其源码），不显式清掉的话，一个容器骨自己的判定就会把它下面全部抹掉，第 2/3 条也就无从生效。

**顺带修正的一处顺序问题**：实现初稿把"处于被显示子树内"排在 `appearance hide` **之前**，于是"`appearance hide` 优先于 `appearance cover`"这条不成立（一个被覆盖的骨骼在显示子树里就隐藏不掉了）。已把 hide 排到最前，与文档/devlog 一贯的说法一致。

**对既有载具的影响**：逐个核对了 m12 与 m274 的真实骨骼树——**m12 结果完全不变**（它的 `wheel` 树上没有更深的结构件），m274 这才把轮胎与炮管显示出来。其余底盘没有 `appearance cover` 的更深子树可受影响。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。临时校验器（跑完已删除、`build.gradle` 已还原）在**真实骨骼树 + 真实底盘数据**上跑新规则，四个场景全部通过：

| 场景 | 期望 | 结果 |
| --- | --- | --- |
| m274（装了轮 + mini turret） | `wheel`/`wheelL*`/`bone2..17`/`turret`/`barrel`/`lancher_base` 全显示；`glass` 仍被 hide | ✔ |
| m274（mini turret 空槽） | `glass` 回来；`turret`/`barrel` 属于车体、正常显示 | ✔ |
| `appearance hide` vs cover | hide 命中 → `turret` 连同 `barrel` 一起消失，其余不受影响 | ✔ |
| m12（参照） | 与改前一致 | ✔ |

**未做真机试看**：轮胎与炮管在实际画面里的显示需要进游戏确认。

**文档**：`m12datasample.md` 的配件目录段改写为"覆盖 = 整棵子树"、hide 也连子树、并写出完整判定顺序（并顺手把示例里的 `turret_grn` 更正为改名后的 `turret`）。

---

### 2026-10-15 — 落实炮台 `"fire mode": "rapid"`（点射 / 一轮齐射）

**需求**：落实炮台里的 `"fire mode": "rapid"`。

**现状**：`xm250grn.json` 的 `weapon` 条目里写着**两个**新键——`"fire mode": "rapid"` 与 **`"rapid number": 2`**——而代码两边都不认识。`WeaponDef.automatic()` 只认「空/`automatic` 为连发，其余皆单发」，于是 `rapid` 会**静默退化成 `single`**：一次扳机只出一发火箭，`"rapid number": 2` 完全被忽略。

**语义（由数据定）**：`rapid` = **点射**：一次扳机按 `rapid number` 发打出一轮齐射，按 `rpm` 的间隔连打，打完就停；扳机按住不放不会继续，**必须松手再按**才开始下一轮。这与三个既有模式都不同：`automatic` 看"扳机是否按住"，`single` 看"扳机上升沿"，`rapid` 看的是**自己那一轮还剩几发**。

**改动**：

1. `WeaponDef` 新增 `rapidNumber` 字段 + `rapid()` / `rapidCount()`；`rapidCount()` 夹到 **≥1**，所以缺省/0/负数都按 1 发处理（= 旧的单发行为），旧数据不受影响。`automatic()` 语义不变（`rapid` **不是** `automatic`）。
2. `PackManager` 解析 `"rapid number"`（缺省 1，`Math.max(1, …)`）。
3. `VehicleWheelEntity.TurretState` 新增 `burstLeft`（该槽位当前这一轮还剩几发）。它是**每槽位**的状态、与热量同级，所以像热量一样属于**枪**而不是炮手：炮手半路下车，那一轮会自己打完。
4. **开火闸门重构成三条互斥分支**（`updateWeaponSlot`）：

   | 模式 | 这一 tick 有资格开火的条件 |
   | --- | --- |
   | `automatic` | 扳机按住 |
   | `single` / `semi` | 扳机上升沿 |
   | **`rapid`** | **`burstLeft > 0`（那一轮还没打完）** |

   `burstLeft` 在**扳机上升沿**装填为 `rapidCount()`；一轮进行中再按扳机**故意不叠加、不重开**，这样"一轮几发"才严格等于包作者写的那个数。
5. **`burstLeft` 的递减放在"子弹真的出膛"之后**（成功路径），不是 tick 开头。理由是防一个真实陷阱：装填中/打空/过热时若在开头就扣，枪会**卡在"半轮"里**——弹匣一到货就自己把没人再要求的那几发补打出去；放在成功路径上则"弹药打空或过热就**当场**结束这一轮"。

**关于"中途松手"**：一轮齐射是**按下扳机就承诺打完的**，所以松手不会打断它（这也是"点射"该有的手感：按下去决定打几发，而不是按住多久打几发）。这一点与"过热/打空当场结束"并不矛盾——前者是玩家的意图，后者是枪已经打不出来了。

**顺带确认**：热量在**开火之后**才累加并可能上锁（既有行为），所以一轮齐射**不会因为自己产生的热量被截短**——xn250grn 一轮 2 发 × 50 热量正好顶到 100 上限，是"打完两发才过热"，不是"只打一发"。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。临时校验器（跑完已删除、`build.gradle` 已还原）在**真实 xm250grn 数据**（rpm 1200 → 间隔 1 tick、heat/shot 50、cap 100、cooldown 4、弹匣 2、装填 20 tick）上逐 tick 跑生产逻辑的判定与递减：

| 场景 | 结果 |
| --- | --- |
| 按住扳机 60 tick | **只出 2 发**（tick 1、2），之后按住也不再出——正是要的"打完即停" |
| **按 1 tick 就松手** | **仍然是 2 发**（tick 1、2）→ 按下去就承诺打完这一轮 |
| 按住 → 松手 → 再按 | 2 发 → 共 4 发 → 只有**新的上升沿**才开始下一轮 |
| `rapid number` = 0 | 夹到 1 发（不会出现"永远打不完的一轮"把扳机卡死） |
| 一轮 3 发、上限 50 热量 | 3 发全出、最后一发之后才上锁（burst 不被自己产生的热量截短） |
| `automatic` 按住 12 tick / `single` 按住 12 tick | 3 发 / 1 发 → 旧行为不变 |

**未做真机试射**：实际手感（两连发的间隔、与装填/过热的衔接）没有进游戏确认。

**文档**：`attachmentsdatasample.md` 的 `fire mode` 段改写为三模式说明 + `rapid number` 键（含"按下即承诺打完""打空/过热当场结束""≤0 视为 1"三条），并补了示例键；`GUIDE.md` 同步一句。

---

### 2026-10-15 — 修复：炮台俯仰锁死时转动视角，投影准心会偏离（并连带修正弹道）

**现象**（用户报告）：把炮台俯仰/旋转锁死（准心投影对应的弹着点不动）后，玩家**转动视角**时投影准心会偏离；**停止转动后恢复**。

**根因：弹着点（以及真实弹道）是通过"眼睛"算出来的，而眼睛就是相机的位置。**

`GunnerCrosshair.render` 与 `HaloOmniMotiveClient.updateGunnerAim` 里都是这样做的：

1. 从**眼睛**（`actualAimOrigin`：第一人称是炮塔瞄具锚点、第三人称是追尾机位锚点）沿**炮塔方向**做一次射线，取打到的那个面当"归零目标点"；
2. 再把**炮口**指向那个点（`fire = normalize(target - muzzle)`）。

眼睛是相机的锚点，**转动视角时它会绕着载具划一小段弧**（第三人称是整条追尾臂在转，第一人称是座位锚点重新解算），而炮口是固定的。于是"眼睛那条射线"相对"炮口→原弹着点"这条线**平移**，弹着点随之移动——**炮塔一动不动，弹着点却跟着视角跑**；视角一停，眼睛回到原位，弹着点就"恢复"。这正是用户描述的症状。服务端 `fireWeapon` 当时也是同一套算法（用客户端发来的 `target` 重新定向炮口），所以**真子弹也跟着偏**。

**实测偏差**（用日志里 `[aim]`/`[mark]` 的真实数字）：眼睛↔炮口相距约 1.3 格、目标约 65 格，所以

| 视角转过 | 炮口方向被带偏 | 65 格处弹着点偏移 |
| --- | --- | --- |
| 1° | 1.07° | **1.14 格** |
| 4° | 4.02° | 4.55 格 |
| 8° | 8.08° | 9.10 格 |
| 30° | 30.5° | **33.8 格** |

即"每转 1° 视角，弹道就跑 1.1 格多"——视角快速扫过时准心会明显甩出去，停下才回来。距离越近越夸张（偏移与目标距离无关，但相对误差按 1/距离 放大）。

**修法（两侧一起，让"准心画的" = "子弹走的"）**：

1. **客户端**（`GunnerCrosshair`）：投影准心改为**从炮口沿炮塔方向**直接投射，删掉"先打眼睛射线取目标点、再让炮口瞄准它"那一步。准心从此只反映炮塔自己的射线。
2. **服务端**（`VehicleWheelEntity.fireWeapon`）：子弹改为**沿炮塔实际方向**射出（`turretAimDir`），不再用客户端的 `target` 去重新定向炮口。`zeroedFire`（座位眼睛归零）只保留在"**还没收到第一帧瞄准包**"的回退分支里。
3. `GunnerAimPayload.target` 保留（回退分支的归零仍用它），但文档改为"**只用于归零回退，不再给活弹定向**"，并写明为什么不能用它定向；`updateGunnerAim` 的注释同步。

**口径变化（需要知道）**：以前"炮口→眼睛射线的交点"会让子弹**向准心收敛一点点**（实测固定偏 0.54°，约 0.6 格 @65 格），代价就是上面那条随视角漂移的项。现在弹道严格沿炮塔方向、与准心投影**完全同一条射线**，不再有这项收敛——换来的是**视角完全不影响弹道与准心**，这正是本次要的。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**（`--rerun-tasks` 全量重建）。临时校验器（跑完已删除、`build.gradle` 已还原）用**日志里真实的 `[aim]`/`[mark]` 帧**做算术核对：

- 复现了上面的偏差表（1°/1.14 格 …… 30°/33.8 格），确认"眼睛扫动 → 炮口方向偏移 → 弹着点移动"这条链路成立；
- 把真实帧送进与生产代码同一套投影公式：锁死状态下准心在屏幕上的漂移主要是**相机位置**造成的几何视差（记录到的帧里只有 1×7 px，且相机停下就回到同一像素）；而"用眼睛射线定目标"那一步是**额外的、随视角成比例**的偏移项，已删除。

**未做真机验证**：需要你进游戏确认——锁死炮塔后转动视角，投影准心应当**纹丝不动**地钉在世界的同一点上（它仍会随相机做正常透视，但不再随视角成比例地甩出去）。

**文档**：`GunnerAimPayload` / `updateGunnerAim` / `GunnerCrosshair` 三处注释重写，写清"眼睛定目标"为什么会随视角漂移、以及现在为什么只用炮塔方向。

---

### 2026-10-15 — 修复：载具不显示（上一轮可见性规则的致命顺序错误）+ 准心投影补上视角摇晃

**用户反馈**：载具不显示了；准心投影 bug 还是存在。

#### 一、载具不显示 —— 是我上一轮引入的，根因在 GeckoLib 的渲染遍历

GeckoLib 的 `GeoRenderer.renderRecursively` 是这样的：

```java
if (bone.isHidden()) return;          // ← 连整棵子树一起返回
draw bone.getCubes();
if (bone.isHidingChildren()) return;  // ← 只截断向下，自己的方块保留
for (child : bone.getChildBones()) renderRecursively(child, ...);
```

也就是说**隐藏一个骨骼会连带隐藏它下面的一切**，子骨骼自己的标记再正确也没用。而每个底盘的所有骨骼都挂在 `root` 下，`root` 又**不在** `"default appearance"` 里 —— 于是上一轮那条"被隐藏的骨骼连带隐藏整棵子树"的规则把 `root` 判为隐藏，**整车瞬间全空**。这条规则本身自洽，但和 GeckoLib 的遍历语义叠在一起就成了灾难。

**修法**：把可见性改成**自下而上**判定（先算子树，再决定自己），每个骨骼同时写 `hidden` 与 `childrenHidden` 两个标记：

| 判定 | 规则 |
| --- | --- |
| `visible(bone)` | `!parentHidden && !hide && (数据具名 \|\| 自己有方块 \|\| 子树里有要显示的)` |
| `childrenHidden` | `!(visible \|\| 子树里有要显示的)` |

- **自下而上**是关键：`root` 谁都没提到、自己也没有方块，但"子树里有要显示的"成立，于是它**显示但自身不画几何**（它本来就没方块），遍历得以穿过它下去。这正是 `childrenHidden` 那一半的用途。
- **`appearance hide` 命中 → `visible=false`**：骨骼连自己的方块一起不画，子树交给 `childrenHidden` 放行（这样"藏掉 `glass`"就是精确的，不会把它下面的东西一起带走，也不会把它自己露出来）。
- **具名骨骼的整棵子树跟着显示**（`parentHidden` 只在父级被 hide 或已在隐藏上下文里才为真），这才是上一轮真正想要的效果。

**逐模型核对**（用真实 geo + GeckoLib 真实遍历语义跑）：

| 底盘 | 结果 |
| --- | --- |
| m12 | 画出 10 个骨骼 / **140 个方块**：`base`、`decal`、`wheel`、四个保险杠/油箱/电子设备的 cover 挂点 |
| m274 | 画出 21 个骨骼 / **218 个方块**：`base`、`decal`、`wheel`、`lancher_base`、`barrel`，以及 `bone2..bone17`（用户自定义的四只轮胎） |
| m274 的 `glass` | **未画出**（`appearance hide` 生效） |
| m12 的对比 | 与改动前的可见骨骼集合**逐名一致** → 本次改动只多显示了"具名骨骼的深层子结构"，没有别的副作用 |

> 排查过程中的教训：我写的校验器一开始"复现"了旧实现的行为，结果它自己错了两次（一次把父级可见性当成覆盖、一次漏了"自下而上"这一必要条件）。最后是把 **GeckoLib 的遍历语义本身**写进校验器（`if hidden return; draw cubes; if childrenHidden return; recurse`）才对上——**校验器必须模拟真实消费方的语义，而不是复述我自己的规则**。

#### 二、准心投影 —— 补上从未计入的**视角摇晃**

`project()` 用的是 `camera.rotation()` + `getProjectionMatrix(fov)`，但原版 `renderLevel` 实际用的是

```java
Matrix4f matrix4f = this.getProjectionMatrix(d0);
this.bobHurt(posestack, camera.getPartialTickTime());      // 受伤晃动
if (this.minecraft.options.bobView().get()) {
    this.bobView(posestack, camera.getPartialTickTime());   // 走路摇晃（平移 + X/Z 旋转）
}
matrix4f.mul(posestack.last().pose());
```

**摇晃项被乘进了投影矩阵，而 `camera.rotation()` 里没有它** —— 也就是说准心一直是拿"少了摇晃的那一帧"去投影"带摇晃的那一帧绘制的世界"，两者天然对不上。现在按原版同样的两个字段复刻 `bobView` 的姿态并乘进投影（`bobHurt` 只在准心代码拿不到受伤状态时留作已知限制，已在注释里写明）。

#### 三、关于"投影准心随视角移动"还剩什么

上一轮已把**弹道与准心的来源**改成炮塔自己的方向（不再经眼睛），所以"转视角 → 炮塔方向被带偏"这条已经消失。剩下的**唯一**随视角变化的量是几何视差：第三人称的相机绕着锚点转、第一人称的眼位锚点重新解算，于是"世界固定的一点"在屏幕上必然跟着相机移动——**这是透视的必然**，相机停下就回到同一像素（用日志真实帧测过：1×7 px）。

若你要的是"**炮塔锁死时准心在屏幕上纹丝不动**"，那就必须**不再从相机位置投影**，而改用炮塔自己的参考点（炮口/挂点）当投影原点——屏幕位置会变得完全稳定，代价是它不再是"世界点在屏幕上的真实位置"（近距离约 0.5~1° 的偏差，纯属观感）。这需要你确认口径，我没有擅自改。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**（`--rerun-tasks` 全量重建）。临时校验器已删除、`build.gradle` 已还原。

**未做真机验证**：载具恢复显示与准心的实际观感都需要你进游戏确认。

---

### 2026-10-15 — 准心投影：改为**从炮口投影**，彻底消除"转视角时准心漂移"

**用户反馈**：准心投影还是有问题（上一轮之后）。

**这次先拿数据，定位到确凿的量**：从最新 session 的 `[mark]` 日志里读到

```
scr=(255,120) camP=(1114.662,65.0,2843.507)   ← 世界点与炮塔方向不变、视角已停
scr=(255,161) camP=(1115.609,65.0,2842.442)   ← 视角转动中，相机位置移动约 1.2 格
```

即：**炮塔锁死时弹着点是世界固定的，但相机自己在动** —— 第三人称的追尾臂绕着锚点转，第一人称的眼位锚点每 tick 重新解算，于是 `camera.getPosition()` 在视角转动时扫过一两格。**从一个移动的观察点投影一个世界固定的点，它在屏幕上必然滑动**，这与炮塔锁不锁无关。

**修法**：准心不再从**相机**投影，改为从**炮口**投影，朝向取**炮塔自己的方向**（`GunnerCrosshair.project(mc, origin, fire, hit)`）：

- 炮口在车上、视角转动时**不动**，所以屏幕位置**完全不受视角影响**；
- 这也是唯一自洽的选择：子弹正是沿"炮口 + 炮塔方向"这条射线飞出的，弹着点在这条轴线上**恰好 0 度**，因此投影出来**正好落在屏幕中心**；而"从相机投影"只可能在某一个相机位置上是对的；
- 代价：准心不再表示"该世界点在这台相机画面上的位置"，而是"炮口指向哪里"（瞄具语义）。两者在"相机顺着炮管看"时完全一致 —— 而那正是炮手瞄准时的状态。

**实测对照**（用日志真实几何：炮口、炮塔方向、锚点、追尾距离 3 格，模拟视角绕锚点转 ±30°）：

| 视角转过 | 从炮口投影（新） | 从相机投影（旧） |
| --- | --- | --- |
| −30° … −10° | (213,120) | 已在屏幕外 |
| 0° | **(213,120)** | (213,121) |
| +10° … +30° | **(213,120)** | (270,120) → (244,120) |

**漂移量：炮口 0 × 0 px，相机 270 × 121 px。** 这正是用户描述的现象，且现在被彻底消除。

**上一轮那两处改动仍然有效且必要**（它们解决的是另外两个问题，都已保留）：
1. 弹道不再"经眼睛重新定向"（否则转视角会把**炮口方向**带偏，实测每 1° 约 1.14 格）；
2. `project()` 曾漏掉原版乘进投影矩阵的走路摇晃项（`bobView`）。

**顺带**：`[mark]` 诊断日志精简为一行（`scr` / `from` / `aim` / `hit` / `camP`），它的用途就是验证本次这条不变性 —— **炮塔不动时 `scr` 必须纹丝不动**，请进游戏照此确认。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**（`--rerun-tasks` 全量重建）。临时校验器已删除、`build.gradle` 已还原。

**未做真机验证**：请进游戏确认——锁死炮塔、左右转视角，投影准心应当**停在同一个像素**（`[mark]` 里的 `scr` 不变）。

---

### 2026-10-15 — 修正：准心"固定在屏幕中间不再投影"（上一轮把取向也换掉了）

**用户反馈**：准心现在固定在屏幕中间，不投影了。

**原因（我上一轮的错）**：上一轮为了消除"转视角时准心漂移"，我把准心改成**从炮口投影、朝向取炮塔方向**。但弹着点**本来就在炮塔这条轴线上**（子弹正是沿它飞出的），所以从炮口沿炮塔方向投影出来**恒为 0 度偏角** → 永远落在屏幕正中，准心不再标示任何东西。**我把"观察点的位置"和"观察点的取向"一起换掉了，而只需要换前者。**

**正确口径**（现在实现的就是这个）：

| 要素 | 取值 | 为什么 |
| --- | --- | --- |
| **取向** | `camera.rotation()`（相机） | 这才是屏幕实际呈现的那一帧。准心因此仍会随视角滑动，并在"相机顺着炮管看"时正好落在固定准心点上 —— 这才是"投影准心"的意义 |
| **位置** | **炮口**（`origin`） | 相机不是固定观察者：第三人称追尾臂随视角绕锚点转（实测四分之一秒移动约 1.2 格）、第一人称眼位锚点每 tick 重算。**从移动的观察点投影世界固定点，它必然在屏上滑动** —— 这正是用户报告的漂移。炮口在车上、只转视角时不动，于是炮塔锁死时准心也锁死 |

**两条性质同时成立**（用真实几何 + 追尾距离 3 格做的数值核对）：

| 检验 | 结果 |
| --- | --- |
| 视角不动、相机位置扫 ±1.5 格 | 准心漂移 **0 × 0 px**（这就是原来那条漂移） |
| 视角转动（炮塔仍锁死） | 准心在屏上扫过 **198 px**，且在相机对准炮管时正好居中 —— **确实在投影** |

**代价**：观察点不是相机，所以准心严格说不是"该世界点在这台相机画面上的位置"，而是"该点以炮管为视点在相机坐标系里的位置"。两者只差炮口到相机的偏移（一两格），在任何实战距离上都不足 1 度，且相机顺着炮管看时完全重合。

**验证**：`./gradlew build` **BUILD SUCCESSFUL**（`--rerun-tasks` 全量重建）。临时校验器已删除、`build.gradle` 已还原。

> 教训（写进代码注释了）：**"观察点的位置"和"观察点的朝向"是两个独立的量**，改一个不能顺手改另一个。第一次只改朝向（留相机位置）→ 漂移；第二次两个都改 → 锁死在屏幕中心。正确解是"位置用炮口、朝向用相机"。

---

### 2026-10-15 — 准心投影：查明"不是投影的错"，并把我的三轮改动全部回退

**用户口径**：投影准心 = **炮口指向的落点**（现状语义），已确认选 A。

**结论：投影代码从来没错，错的是我。** 三轮改动（换朝向 → 换原点 → 换回相机）全部已回退，`GunnerCrosshair.java` 现在与 HEAD **逐字节一致**。

#### 怎么查明的（用用户日志里的真实帧）

复现帧的关键值：

```
[mark] … camF=(-0.247,-0.016,-0.969) aim=(-0.678,0.0,-0.735) tYaw=15.0 bPitch=0.0
```

而 `xm250grn.json` 写的是 `"yawlimits":[-15,15]`、`"pitchlimits":[0,10]` —— **炮塔正好卡在极限上**（+15° / 0°），此时相机相对车体偏航约 **+39°**。

由此算出的三个量互相吻合：

| 量 | 值 |
| --- | --- |
| 相机朝向 vs 炮塔指向 | ≈ **39°** |
| 相机 vs 弹着点 | ≈ **3.3°** |
| 投影准心离屏幕中心 | 26 px ≈ `f·tan(3.3°)`（f=171 px @70°FOV） ✔ |

也就是**准心画的就是炮管真正指向的那个点在相机画面里的位置**，分毫不差。

**回归检验**（78 帧最小二乘）：像素/角度斜率 `y = 3.07` vs 理论 `2.99`（误差 3%），`x = 2.32` vs `2.99`（受离群帧影响）—— **尺度量级正确**，没有会随离轴角增长的因子（若有，斜率会显著偏离且残差随角度增大）。所以"离屏幕中心越远偏差越大"这条也被数据否掉了。

#### 真正的现象

炮塔**卡在 ±15° 极限上、不再跟随视角**；你转视角时**世界点没动**，所以准心几乎不动，而目标随视角移开了 —— 看起来就是"准心没跟着目标走、留在目标右侧"。**投影是对的，是炮塔没跟。**

> ⚠️ 这也意味着一个玩法层面的问题：`xm250grn` 的 `yawlimits: [-15,15]` / `pitchlimits: [0,10]` 极窄，**玩家歪头超过 15°（或俯角超过 0°）就打不到自己瞄的地方**，而准心会诚实地停在炮口方向。若这不合预期，该改的是**炮塔限制**（或给它一个更大的活动范围），不是投影。

#### 教训（写给自己）

1. **不要把"我算出来的期望"当成"屏幕上的事实"**：我三次都基于纸面推导改动了投影，而每次的数据其实都说"投影没问题"。
2. **回退也是一种修复**：用户说"恢复原样"时，`git checkout HEAD -- <file>` 是最诚实、最快的动作，而不是继续在其上叠改动。
3. **先确认边界条件**：这次真正的钥匙是 `tYaw=15.0` 恰好等于 `yawlimits` 上限 —— 一个**先看数据里的极值**就能立刻发现的事实，我却绕了很多轮。

**状态**：`./gradlew build` BUILD SUCCESSFUL；`GunnerCrosshair.java` 与 HEAD 一致；临时校验器全部删除、`build.gradle` 已还原；`[mark]` 日志保持原版（含 `camF`，正是这次能算清的原因）。

---

### 2026-10-15 — 修复（真因）：弹着点被"眼睛"带着走，导致投影准心跟着视角跑

**用户口径（复述）**：炮塔锁死、投影准心在中心时落在标靶上；**只向左转视角**，投影准心跑到**标靶右侧**，而**弹着点仍在标靶**。要求分析原因再修（我此前连续几轮改错了地方）。

#### 真因（客户端 `GunnerCrosshair.render`）

```java
Vec3 eye    = actualAimOrigin(...);                     // “眼睛”＝相机的锚点
Vec3 target = surfaceTarget(level, player, eye, dir, maxDist);  // 以眼睛为起点、沿炮塔方向打一条射线
fire        = target.subtract(origin).normalize();      // ← 再把炮口重新指向那条射线的终点
```

**射线起点是眼睛，而眼睛就是相机**（第三人称在追尾臂上、第一人称每 tick 重新解算）。转视角时**眼睛平移**，于是那条射线的终点在世界里**横移**，`fire` 随之改变，**弹着点跟着视角移动**——准心自然"跟着视角跑"，而炮塔一点没动。这与你观察到的"弹着点仍在标靶（因为子弹是按服端方向打）/ 准心跑到标靶右侧"完全吻合。

**换句话说：我此前一直在验算投影公式（三次都证明它是对的），而真正错的是"被投影的那个点"本身依赖视角。**

**服务端同一处早就改对了**（`fireWeapon` 现在用 `turretAimDir(ta)`，只在"还没收到第一帧瞄准包"时才回退到 `zeroedFire`），所以两侧现在一致：

| 侧 | 弹道方向来源 |
| --- | --- |
| 客户端（投影准心） | **炮塔实际方向 `dir`**（本次修复） |
| 服务端（真实子弹） | **炮塔实际方向 `turretAimDir`**（已是此行为） |

#### 修复内容

客户端删掉"经眼睛取目标点、再让炮口瞄准它"那一段，改为：

```java
Vec3 fire = dir;                                   // 炮塔自己的方向
Vec3 hit  = surfaceTarget(level, player, origin, fire, maxDist);   // 从炮口沿炮塔方向打
```

于是 `hit` **只**取决于（炮口、炮塔方向），与视角/相机无关：**炮塔锁死时弹着点固定、准心固定**；炮塔转动时准心随之移动；相机顺着炮管看时准心正好落在中心（也正好压在固定准心上）。

#### 为什么前几轮的诊断把我带偏了

我用日志验算了三件事——投影函数（已知答案测试）、`Matrix4f.perspective` 的半角、把 `hit` 从相机重投影——**三件都通过**，于是得出"投影没问题"的结论。那个结论**本身没错，但推不出"准心没问题"**：投影是忠实的，被投影的点却在动。教训：**先确认"输入的物理量是否依赖了不该依赖的状态"，再去验算公式。**

**验证**：`./gradlew build` **BUILD SUCCESSFUL**。临时校验器全部删除、`build.gradle` 已还原。

---

### 2026-10-15 — 准心投影：最终定位（投影无误，炮塔被极限卡住）

用最新构建（日志含 `scr2`/`gui`/`vp`）的 **596 帧**真实数据，把这一串问题彻底量清了：

| 检验 | 结果 |
| --- | --- |
| 用日志里真实的 `gui=512x267`、`vp=2560x1334`（GUI 缩放 5）重做正切投影 | 与 mod 实际绘制**逐帧 0.0 px 偏差** |
| `scr2`（同帧二次投影） | 恒等于 `scr` → 相机在两次调用间没有被改 |
| 弹着点对相机的张角 vs 屏幕像素 | 完全一致（例：tYaw=-15.0、bPitch=0.0 时张角 **17.66°** → 屏幕 **85 px** 偏移，`tan` 换算吻合） |

**结论：投影是忠实的。**准心画在了"炮管指向的落点"投影处，分毫不差。

真正的现象是：**炮塔被它自己的极限卡住了**。`xm250grn` 写的是 `yawlimits:[-15,15]`、`pitchlimits:[0,10]`，日志里 `tYaw` 反复顶到 **-15.0** 与 **+15.0**，而相机比炮塔多转了 **20°+**。此时：

- 炮塔不再跟视角 → 世界里的弹着点不动 → 准心也**不动**（这是"标记落点"语义下的正确行为）；
- 目标随视角移开 → 看起来就是"准心没跟着目标走、停在目标一侧"。

**我此前的修复（客户端不再经"眼睛"取目标点再回瞄）依然是必要的**——它消除了"转视角时弹着点自己横移"的另一个独立缺陷；但"准心与目标错位"的主因是**炮塔行程不够**，那是玩法/数据层面的事，任何投影改动都无法消除。

**留给用户的三条路**（不再擅自改）：
1. 放宽 `xm250grn.json` 的 `yawlimits`/`pitchlimits`（例如 `[-180,180]`/`[-10,45]`）；
2. 改语义：准心改画"中心准心那条射线的落点"（永远跟随视角，但不再是炮管落点）；
3. 保留现状（准心 = 炮管落点，炮塔卡极限时自然偏离瞄准点）。

---

### 2026-10-15 — 修复（最终）：瞄准参考系不统一 —— `target` 用了炮塔方向而不是相机方向

**症状**：炮塔锁死时弹着点稳稳在标靶上，**投影准心却随视角左移、离开标靶**（用户连续四张截图证实：弹着点不动、红框随视角跑）。

**真因**（`HaloOmniMotiveClient.updateGunnerAim`）：

```java
Vec3 request = GunnerCrosshair.aimDirection(mc);              // 相机中心射线 = 固定准心那条线
Vec3 actual  = SeatCameraAnchor.turretAimDirection(vehicle, 0f);  // 炮塔方向
Vec3 target  = surfaceTarget(level, player, eye, actual, maxDist); // ← 错：取的是炮塔方向的落点
```

同一个函数里存在**两个参考方向**：`request` 用相机方向（注释明确写"the centre crosshair's ray"），而 `target` 用了炮塔方向。于是：

- **服务端**按 `target` 开枪 → 子弹落在"炮塔方向的落点"（用户看到的标靶）；
- **客户端准心**用 `dir`（炮塔方向）的射程端点投影 → 又是另一个点；
- 炮塔方向会随视角请求而变，所以准心跟着视角跑、子弹却稳定打在标靶上。

实测那一帧：`camF=(0.926,0.041,-0.375)` 与 `aim=(0.306,0.041,-0.951)` 相差 **42°**，投影 `scr=(28,129)`（屏幕最左），而 `hit` 与 `[gunfire] target` 完全一致 —— 铁证。

**修复**：把**整条链路统一到同一参考系（相机中心射线）**：

| 位置 | 参考方向 |
| --- | --- |
| `updateGunnerAim.request`（驱动炮塔转向） | `aimDirection(mc)` 相机方向 |
| `updateGunnerAim.target`（发给服务端的交汇点） | `surfaceTarget(eye, aimDirection(mc))` **（本次改正）** |
| `GunnerCrosshair` 准心（`sighted`/`fire`/`hit`） | 同一个 `aimDirection(mc)` **（本次改正）** |
| 服务端开火方向 | `(aim.target() − muzzle).normalize()`（交汇） |

于是：**准心 → 目标点 → 炮口 → 弹着点 → 准心投影** 全部是同一条线，子弹与准心在目标处交汇。

**教训（本次最贵的一课）**：一个函数里同时存在"请求方向"和"实际方向"时，**任何下游消费者都必须显式选边**。`target` 悄悄从"炮塔方向"派生，导致同一条弹道有四个互相不一致的"落点"。诊断时我只验证了"投影公式忠实"（它确实忠实），却没检查**每个消费者用的是哪个参考系**。

**验证**：`./gradlew build` BUILD SUCCESSFUL；临时诊断标记（红框/绿十字）已移除；`[mark]`/`[aim]`/`[gunfire]` 日志暂留。

---

### 2026-10-15 — 修复：炮塔"乱转 / 像没限制" = 请求被发出行程之外

**症状**：转视角时炮塔在两端之间全速来回、看起来完全没有角度限制。

**真因**（`HaloOmniMotiveClient.updateGunnerAim`）：发给服务端的 `request` 是**自由视角方向**（相机 forward，相对车体可摆到 ±180°），而它正是**唯一驱动炮塔转向的字段**。服务端把 `wantYaw` 钳到 ±15° 后，炮塔就永远在"从一端全速追到另一端"：

```
请求 wantYaw = -175.226   （相机方向 → 远超 ±15°）
服务端 targetYaw = clamp(-175.226, -15, +15) = -15
炮塔以 90°/s 冲向 -15 → 视角再动 → 又反向冲
```

日志实测：`[turret]` 样本里 `wantYaw` 经常是 101 / 114 / 163 / -175，而 `out yaw` 始终顶在 ±15 —— 数值没越界，但**运动永远是"顶死—反向—顶死"**，观感就是"限制没了、自己在转"。

**修复**：客户端发请求前，先把它**钳到炮塔自己的行程之内**（`clampToTurretArc`，与 `updateTurretState` 同一套 yaw/elevation 约定）：

```java
Vec3 request = clampToTurretArc(vehicle, seat.turretIndex(), GunnerCrosshair.aimDirection(mc));
```

请求从此**永远可达**：炮塔平滑跟到限位后就停住，不再来回抽。

**同时撤掉的东西**：我此前为修准心引入的"收敛（convergence）"机制（客户端把炮口重新瞄准到**瞄准射线**落点、服务端按 `aim.target()` 开火、准心按该点投影）**已全部回退**。它有两个已实测的副作用，且都不可接受：
1. 瞄准点常落在炮塔行程之外 → 炮塔顶死限位追视角（就是本条"乱转"）；
2. 瞄点落在相机轴线上时，弹道与准心**同时塌缩到屏幕正中** → "准心被贴死在屏幕中心"。

现在回到**炮塔自身方向**这条唯一自洽的线：炮塔按 `yawspeed/pitchspeed` 在 `yawlimits/pitchlimits` 内跟随，弹道沿炮塔方向，准心标记该方向的落点。

**教训**：当"唯一驱动某个执行器的输入"取自一个**可以任意远离该执行器能力范围**的信号（自由视角 vs ±15° 炮塔行程）时，执行器必然表现为"失控"。这类信号必须在**发送前**按执行器能力钳制，而不是靠接收端钳制输出。

---

### 2026-10-19 — 功能：手刹（按住空格）

**需求（用户）**：按住空格时切断载具动力、引擎空转，并强制车辆进入打滑状态。

**实现**：
- **输入**：复用驾驶者的原版 `jumping`（默认空格）。`LocalPlayer` 每 tick 把 `input.jumping` 写进该字段，服务端经 `ServerboundPlayerInputPacket` → `ServerPlayer.setPlayerInput` 收到同一位，因此客户端预测与服务端权威读的是同一个已同步输入，**不新增网络包**。新增 `LivingEntityJumpingAccessor`（Mixin `@Accessor("jumping")`）读取 protected 字段。
- **动力切断**：`updateLongitudinal` 顶部新增手刹分支，先于 W/S/倒挡返回；W 不推进、S 不挂倒挡，`wheelSpin=false`，按 `handbrakeAccel()`（0.55 × `brakeAccel()`）抱死后轮减速。
- **引擎怠速**：`updateEngineSpeed(grounded, throttle, handbrake)` 新增第三态，手刹时目标 `idleRpm()`，与车速/油门无关，松手按 `displayEase` 回到当前挡位转速；`throttleLevel=0`，音效进入松油门。
- **强制打滑**：`updateSlipAndDrift` 用 `handbrakeHolding`（车速 > 0.5 m/s 且非倒挡）无条件进入 `drifting` 并禁止按住期间退出；`updateLateral` 手刹时侧向衰减 ×0.35 保留滑动；`spawnTireSmoke` 在直线抱死时把每轮烟量下限抬到 2。
- **重新接管**：`syncPhysicsFromServer` 重置手刹状态，避免重新上车时带着旧预测。

**验证**：`./gradlew build` BUILD SUCCESSFUL。**未做游戏内试驾**；手感参数 `HANDBRAKE_BRAKE_RATIO` / `HANDBRAKE_LATERAL_GRIP` 在 `VehicleWheelEntity` 类顶，可直接调。

**文档**：`new-physics.md` 新增 §9；`powertrain.md` §1.3 的"接地两态"改为三态；`overview.md` / `GUIDE.md` 同步操作说明。

---

### 2026-10-19 — 功能：m12 车灯屏幕辉光（light_bloom）

**需求（用户）**：应用 m12 的 `light_bloom`；参考火箭/榴弹的屏幕辉光贴图，把贴图画在**屏幕**上而不是世界里；贴图大小按玩家距离与角度从 0 到最大值变化。

**数据字段**（用户已改）：`pitch angle range` / `yaw angle range` / `line direction` / `line pitch` / `distance` / `condition`。复查时发现数组的 key 被误删成空字符串 `""`，已恢复为 `"light_bloom"`。

**实现**：
- 新增 `LightBloomDef`（bones / size / texture / 两轴半角 / line direction+pitch / distance / condition），`BaseVehicleData` 增加 `lightBlooms`，`PackManager.parseLightBlooms` 解析并跳过坏条目。`condition` 是**或**语义（m12 的第一组同时写 driving/breaking/reversing/turning，不可能是与）；`breaking` 旧拼写兼容，`braking` 也接受。
- 新增 `VehicleLightBloomRenderer`：与 `BulletGlowLayer` 同一套屏幕空间投影 + additive blit，从 HUD 渲染阶段绘制；纹理尺寸用 `NativeImage` 读取一次并缓存，宽高比保留。
- **大小** = 纹理原始高度 × `size` × `SCREEN_SCALE(2.0)` × `(1 − 距离/最大距离)` × `偏航系数 × 俯仰系数`。角度是「灯→相机」方向与 `line direction`/`line pitch` 的夹角，数据里是**半角**（偏离 30 度降到 0）：正前方为 1，到边缘为 0，两轴相乘所以角落更暗。
- **灯的位置**：取 base geo 骨骼的**自身 pivot**（GeckoLib 的 pivot 是模型空间绝对坐标，不做父链累加——否则会踩到本日志 2026-09-xx 记录的 `accumulatePivot` 多算问题），按 GeckoLib 渲染单位 1/16 格换算，再应用车体 yaw + 视觉 pitch/roll（与 `VehicleWheelRenderer` 的 `YP(180-yaw)·XP(pitch)·ZP(roll)` 对齐）。
- **条件**：`driving` = 有司机且引擎已启动；`braking` = **踏板状态**（前进时 S、倒车时 W、或手刹；停下也成立），不再用 `LONG_G` 代理；`reversing` 用同步的 `REVERSING`；`turning left/right` 用同步的 `LAT_G` 符号。
- **遮挡**：从相机到灯做方块 COLLIDER 射线；车体是实体，不会挡住自己的灯。车头灯（line 0）只在车前方可见、尾灯（line 180）只在车后方可见，侧面看自然淡出。

**验证**：`./gradlew build` BUILD SUCCESSFUL。**未做游戏内目视验证**；`SCREEN_SCALE`、`TURN_LAT_G` 和每组数据的 `size`/角度范围都可调。

**文档**：`m12datasample.md` 新增 `light_bloom` 字段说明与示例；`architecture.md` 的 base 文件结构补一行。

**修复（同日，用户反馈"辉光像多个辉光拼贴、看不出随角度线性变小"）**：根因是 `GuiGraphics.blit` 的重载用错。10 参数重载把 `uWidth/vHeight` 同时当作**目标像素尺寸**和**源 UV 尺寸**，所以 32×16 的纹理画到 64×32 时 UV 跑到 2.0 → **2×2 平铺**，看起来就是多个小辉光拼在一起；平铺后的亮斑也掩盖了尺寸随角度的线性变化。改用 11 参数重载：`x/y/width/height` 是目标尺寸，`uWidth/vHeight` 固定为纹理原始尺寸，源区域 0..texW/0..texH 完整拉伸到目标框，不再平铺。`BulletGlowLayer` 的同类调用暂未改动（属于火箭/榴弹既有表现），本次只修车灯。

**修复（同日，用户反馈"辉光位置错位、贴图中心没对齐骨骼"）**：屏幕投影改为使用 **`AFTER_WEATHER` 阶段捕获的真实世界投影矩阵**（`HaloOmniMotiveClient.worldProjection`），不再用 `fov` 选项 + 自身修正重算。后者会漏掉原版动态 FOV（疾跑等）和其它 mod 的 `ComputeFov` 修改；一旦 FOV 不一致，越靠屏幕边缘的灯位偏移越大，看起来就是辉光从灯上"飘"出去。位置插值同时改用 `xOld/yOld/zOld`（与 `LevelRenderer.renderEntity` 完全一致），而不是 `xo/yo/zo`——后者在 `absMoveTo`/传送时可能与渲染插值字段不一致，造成一 tick 的位置错位。灯光位置本身仍取 base geo 骨骼自身 pivot（1/16 格）+ 车体 yaw/视觉 pitch/roll，与 `SeatCameraAnchor` 的模型坐标约定一致。

**修复（同日，用户反馈"手刹也算刹车"）**：`braking` 从 `LONG_G` 代理改为**踏板/手刹状态**：`handbrake || (S 且非倒挡) || (W 且倒挡)`，在 `updatePhysics` / 空中分支每 tick 计算。原地踩住刹车或拉手刹时车速为 0、`LONG_G` 也为 0，旧的代理会熄灭刹车灯，新状态不会。新增 `VehicleBrakeStatePayload`（server -> client，边沿触发 + 刹车期间每 10 tick 重发）同步到旁观者；不新增 `SynchedEntityData`。灯组条件改为读 `vehicle.isBraking()`；`getDisplayLongG()` 不再需要，已删除。验证：`./gradlew build` BUILD SUCCESSFUL。

---

### 2026-10-19 — 开镜：相机中心绑定投影准心

**需求（用户）**：开镜时把摄像头中心绑定到投影准心；原本的中心准心成为游走标记；开镜视角跟着投影准心走。

**实现**：
- `GunnerCrosshair.impactPoint`：把原先写在 `render` 里的"实际炮口方向 + zeroed 目标 + 射线落点"抽成公共方法，按帧缓存（`mc.getFrameTimeNs()`）。相机和 HUD 共用同一个落点，避免两次射线/实体扫描。
- `onComputeCameraAngles`：在应用车体倾斜/伤害抖动之后、覆盖视角之前，从相机角度捕获**原始请求方向** `scopeRawAimDirection`（世界方向，含车体倾斜）；开镜且第一人称且炮手时，用 `player.getEyePosition(partialTick)` 到 `impactPoint` 的方向覆盖 `event` 的 yaw/pitch（roll 保留车体倾斜）。这样相机中心落在实际弹着点上。
- `GunnerCrosshair.aimDirection` 在开镜时返回 `scopeRawAimDirection`，而不是被绑定的相机视线——炮塔请求仍由鼠标驱动，否则相机会自指落点、炮塔不再转。
- 原固定中心准心（`crosshair center dot`）在开镜时画在 `scopeMarkerScreen`：从实际相机位置沿原始请求方向 32 格的投影点，并夹到屏幕边缘；关镜恢复屏幕中心。
- `GunnerCrosshair.project` 改用 `HaloOmniMotiveClient.worldProjection`，与车灯辉光一样使用真实世界投影；开镜时投影准心的中心/游走标记不受动态 FOV 影响。
- 仍保留：炮塔实际指向滞后于请求（`yawspeed`/`pitchspeed`/限位）；开镜只改变**观察视角**，不改变炮塔转向速度或请求逻辑。

**未做游戏内验证**；`./gradlew build` BUILD SUCCESSFUL。已知取舍：开镜时鼠标不再直接转视角，而是改变"请求标记"（即原中心准心）；视角会等炮塔把落点带过来。

> 2026-10-21 已改回固定中心准星（撤销本条的相机绑定），见文末条目。

---

### 2026-10-19 — 炮塔三层结构（底盘 -> 炮塔底座 -> 武器）

**需求（用户）**：炮塔与底座拆成三层；转速/角度限制按“最深一层优先”遍历（底盘、炮塔底座、武器都写时以武器为准）。

**实现**：
- `AttachmentDef` 增加可选的槽位级 `traverse`；`PartAppearance` 增加子配件目录 `attachments`；`AttachmentBinding` 增加 `parentKey`，子配件渲染在父配件模型的骨上。
- `PackManager.resolve` 把配件解析成树：一级 = 底盘 `attachments`，子级 = 已装配件自己的 `attachments`（炮塔底座 -> `medium weapon` / `light weapon`）。新增 `WeaponMount` 作为“槽位 + 底座 + 武器”的唯一解析结果，`view`/`muzzle`/`crosshair`/`weapon`/`traverse` 均按最深层优先合并。
- `TurretTraverse` 改为**逐字段可空**并新增 `merge()`：例如武器只写 `yawspeed` 时角度限制仍继承底座，不会整体回退到默认值。
- 渲染：`VehiclePartLayer` 对炮塔底座应用 yaw/pitch，武器子配件画在底座的 `barrel` 骨上；武器自己的 idle/fire 动画也由 `TurretPartAnimation` 驱动。
- 设计台：选中炮塔底座后自动出现其子槽（`medium weapon`），蓝图/车钥匙仍按 `partType -> id` 保存；旧键找不到 partType 时按 id 回退。
- 数据：`vertical_turret` / `mini_turret` 为炮塔底座，`m41hmg`/`m68gau`/`m79roc`/`xm250grn` 移到 `weapon/` 并改用子槽标签；修正 `mini_turret` 的 tag 为 m274 槽位名 `mini turret`。
- 文档：`attachmentsdatasample.md` 新增三层结构与继承规则；`m12datasample.md`/`architecture.md`/`content.md`/`GUIDE.md` 同步。

**验证**：`./gradlew build` BUILD SUCCESSFUL；专用服务器启动 `Content packs loaded: 2 bases, 45 attachment files`；RCON 生成 m12 后解析到 `vertical_turret` 槽位 0、`armed=true`、`traverse=180/180 [-180,180] [-30,60]`；m274 + `xm250grn` 正确以武器的 `90/90 [-15,15] [0,10]` 覆盖底座。**未做游戏内目视/手感验证**。

---

### 2026-10-19 — 乘员随车体倾斜

**需求（用户）**：载具倾斜时，玩家的位置也要跟着倾斜/移动。

**实现**：新增 `VehicleWheelEntity.tiltVehicleLocal(local, partialTick)`，按渲染器的 `Y(180-yaw)·X(pitch)·Z(roll)` 在车体局部系里的镜像形式 `X(-pitch)·Z(-roll)` 处理座位点，再套 yaw。应用于：
- `getPassengerAttachmentPoint`：骑手坐标不再固定于水平座位面，车身俯仰/侧倾时随座位移动；
- `firstPersonCameraAnchor` / `thirdPersonCameraAnchor`：第一/第三人称高级机位锚点同步倾斜；
- `SeatCameraAnchor.toWorld` / `toWorldInterp`：炮手第一/第三人称、muzzle 与投影准心的世界坐标同步倾斜。

相机朝向本就由 `getPitch`/`getRoll` 倾斜（`onComputeCameraAngles` 与 `CameraMixin`），这次只补位置。`./gradlew build` BUILD SUCCESSFUL；**未做游戏内目视验证**（重点看上下坡、侧倾时司机是否仍贴在座椅上、第一人称视点是否跟着车身移动）。

---

### 2026-10-20 — 转向轴：车身绕转向轮中心旋转

**需求（用户）**：新增 `turning wheel locators`，用多个转向轮的位置确定转向旋转轴；在轮式物理中，转向轴应为这些轮子位置的中心。

**实现**：
- `BaseVehicleData` 新增 `turningWheelLocators`；`PackManager.parseTurningWheelLocators` 接受任意数量 >=1 的车体局部点，支持 `[x,z]` / `[x,y,z]`。缺省、空数组或全坏时回退到全部 `wheel locators`（对称布局中心仍在原点，旧包行为不变）。
- `VehicleWheelEntity.applyResolvedAttributes` 用 `centroidXZ()` 求平均 x/z 得到 `steeringAxisLocal`；y 忽略（yaw 轴是竖直的）。
- `updateSteering` 在写新 yaw 前计算这一 tick 的原点补偿：`R(old)·P − R(new)·P`（`P` 为转向轴局部点）。`runPhysicsAndMove` 把它加进本 tick 的 `h`，所以补偿仍走正常 `move()`/碰撞，而不是 `setPos` 瞬移。
- 结果：转向轴点按 `speed × DT` 沿速度方向前进，车身绕它 yaw；m12 的 4 个转向轮中心在原点（行为不变），m274 的前 2 个中心在前轴中点（车身绕前轴转）。
- 视觉车轮仍各自绕自己的 Y 轴转；本字段只改**物理/车身 yaw 轴**。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未做游戏内验证**。重点看 m274 停车/低速打方向时前轴是否像“钉住”一样、后车尾是否绕前轴摆，以及转向时贴墙是否不会瞬移穿墙。


---

### 2026-10-20 — 功能：m808 履带物理（`vehicle_track`）

**需求（用户）**：写了一个使用新履带物理的 m808 底盘（`"physics": "vehicle_track"`、`track locators`、`dual-flow transmission`），要求把履带物理落实；并说明 m808 很多配件目前只是占位符。

**先说一个此前就会让 m808 整个底盘加载失败的 bug**：`data/base/m808.json` 的履带槽位把 `bone` 的每个槽位写成**骨骼数组**（`"left wheel":["wheelL0", ..., "wheelL10"]`），而 `PackManager` 之前对每个值直接 `getAsString()` —— 数组会抛异常，被 `parseBaseFile` 的 catch 吞掉，**整个 m808 底盘根本没注册**（设计台看不到、召唤出来是占位符）。现在 `bone` 的每个槽位接受 `"bone"` 或 `["bone", ...]`，`AttachmentDef` / `AttachmentBinding` / `VehicleViewport` / `VehicleWheelModel` 全链路改为 `Map<String, List<String>>`。

**实现**：
- 数据：`BaseVehicleData` 新增 `trackLocators` 与 `dualFlowTransmission`；`PackManager.parseTrackLocators`（任意数量 >=1、支持 `[x,z]`/`[x,y,z]`，空则回退 `wheel locators`）；`resolve` 的 `hasPhysics` 接受 `vehicle_wheel` 与 `vehicle_track`。
- 物理：`VehicleWheelEntity.updatePhysics` 按 `trackPhysics` 分支到 `updateTrackPhysics`。车身速度 = 两条履带速度平均，yaw rate = 差 / `trackGauge`（由 `track locators` 的左右平均 x 求得）。转向复用 `updateSteering` 的斜率/转向轴补偿，但 `steerAngle` 恒 0。
  - 双流转向（`dual-flow transmission: true`）：`TRACK_STEER_OMEGA (1.1 rad/s) × (0.5 + 0.5×油门)`，怠速 0.55 rad/s，**可以原地中心转向**；倒车时 A 仍表示车头向左（坦克是车体相对转向，不像轮式镜像）。
  - 离合-制动（false）：`min(|v| / turning radius, ω_cap × 高速锁舵)`，停车不能转。
  - 代价：动力分流（满舵掉 35% 轮上推力）+ `TRACK_SCRUB 1.0 m/s²/(rad/s)` 刮擦 + 离合转向额外 3.5 m/s²；原有转弯阻力照旧。
  - 纵向复用 `updateLongitudinal`（W/S/倒挡/手刹/坡度/换挡/牵引），履带纵向附着 1.30 × `maximum lateral g`；横向不进入轮胎甩尾模型；原地转向时 `wheelSpin` 触发引擎空转与履带冒烟。
- 动画：新增每侧 `trackAngleLeft/Right`，按 `(v ∓ ω×gauge/2)` 累积；`VehicleWheelModel` 对履带绑定按左右分别驱动全部负重轮骨（m808 每侧 11 个）。远端客户端用同步的 `LAT_G` 反推 ω 做差速（停车原地转向时远端看不到履带转）。履带板本身没有 UV 滚动动画（GeckoLib 不支持）。
- 数据/内容：m808 的 `track locators` 从 m12 的占位值改为按模型量出的 `±3.86 / ±6.5`，补 `visual wheel radius: 0.45`；新增占位配件 `track_std`（tag `track`）与 `truck_trans`（tag `truck transmission`），让 m808 的三个必选槽位（履带 / 引擎 / 卡车变速箱）能在设计台里选满；补 m808 底盘名与两个配件的中英文。
- 调试：`/haloomi track [引擎] [变速箱] [涡轮]` 生成一辆 m808（默认 `track_std` + `dieselengine_v12` + `truck_trans`）。

**验证**：`./gradlew build`/`compileJava` BUILD SUCCESSFUL；专用服务器启动 `Content packs loaded: 3 bases, 47 attachment files`（m808 首次成功加载）。RCON 召唤 `m808`（裸底盘 / 带 `track_std`+`dieselengine_v12`+`truck_trans`）后实体落地、持续 tick 无异常；`health` 聚合值 296 = 200 + 40（履带）+ 26（柴油 V12）+ 30（卡车变速箱），实测 294.26 是落地摔掉的 1.7 点，确认 `track` / `truck transmission` 两个新 tag 都能被 `resolve` 正确装配。**未做游戏内试驾/目视验证**：重点看原地转向速度、转向掉速、左右履带差速方向（外侧应更快）与 m808 的模型/履带可见性；参数都在 `VehicleWheelEntity` 类顶的 `TRACK_*` 常量与 `docs/new-physics.md` §11.4 的表里。

---

### 2026-10-20 — 调整：自然减速 / 刹车跟随 `engine efficiency`

**需求（用户）**：载具的自然减速与刹车性能应该跟着底盘 `engine efficiency` 走。

**实现**：
- `VehicleWheelEntity` 新增 `engineEfficiency` 字段（`applyResolvedAttributes` 从 `v.base().engineEfficiency()` 读取，`>= 0`）。
- `brakeAccel()` 在原有 `抓地力 × (REF_MASS/mass)` 之后再 × `engineEfficiency`；`NATURAL_DECEL` 与 `REVERSE_BRAKE`（倒车时按 W 刹停）在 `massScaled` 之后再 × `engineEfficiency`。
- 手刹（`0.55 × brakeAccel`）与甩尾侧向掉速（drift 的 lateral bleed）共用 `brakeAccel`，因此自动跟随效率；轮式与履带共用 `updateLongitudinal`，两种物理同时生效。
- 倒挡**驱动**（S 加速）与前进推力不变：动力总成那条路本来就在 `Powertrain` 内乘效率；回退曲线仍按旧语义缩放速度节点。
- 效率 `1` = 行为完全不变（m12 / m274 / m808 当前都是 1）；`0` 会连刹车与滑行减速一起归零，属于无效数据（`Powertrain.validate` 本就要求 `engine efficiency > 0`）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未实测刹车距离 / 滑行距离**。0-100 只走轮上力，不受本次影响；刹车/滑行距离若要写进标定表需要重新实测。文档已同步：`new-physics.md` §1/§7、`powertrain.md` §4.2 与数据字段示例、`m12datasample.md` 的 `engine efficiency` 注释。

---

### 2026-10-20 — 调整：刹车 / 自然减速改用 `breaking efficiency`

**需求（用户）**：新增了 `"breaking efficiency"`，刹车/自然减速应受该倍率控制。

**实现**：
- `BaseVehicleData` 新增 `breakingEfficiency`；`PackManager` 读取 `breaking efficiency`（同时接受 `braking efficiency` 别名），默认 1、钳 `>= 0`。
- `VehicleWheelEntity` 用 `breakingEfficiency` 取代上一轮的 `engineEfficiency` 作为减速乘数：`brakeAccel()`、`NATURAL_DECEL`、`REVERSE_BRAKE` 全乘它；手刹与甩尾侧向刮擦共用 `brakeAccel`，自动跟随。
- `engine efficiency` 回到**只影响驱动推力**（上一轮把它接到刹车是新字段出现前的过渡）。两个效率独立，可以组合出"加速猛但刹不住"或"肉但刹得狠"的底盘。
- 轮式/履带共用 `updateLongitudinal`，两种物理同时生效。
- 数据：m808 现在写的是 `"engine efficiency":3, "breaking efficiency":7`（用户填的倍率），代码不改数据；其他底盘不写 = 1，行为不变。
- 顺带发现 m808 的配件目录已被用户整理：变速箱槽位改为 `transmission`、移除了 `track suspension`、删除了占位 `truck_trans`（现在 46 个配件文件）。`/haloomi track` 的默认变速箱随之从 `truck_trans` 改为 `trans_6sp`，否则会 resolve 不到配件；相关文档同步。

**验证**：`./gradlew compileJava` + `./gradlew build` BUILD SUCCESSFUL；专用服务器启动 `Content packs loaded: 3 bases, 46 attachment files`（m808 + `breaking efficiency` 正常解析）。**未做游戏内刹车距离实测**。注意 65t 的 m808 经 `massScaled` 后刹车基值只有 ~0.11 m/s²，`breaking efficiency: 7` 后约 0.75 m/s²（从 10 m/s 刹停约 13 s），若手感偏弱直接调这个倍率即可。

**文档**：`new-physics.md` §1/§7（新增"制动效率"行、两个效率分离）、`powertrain.md` §4.2/数据字段（引擎效率恢复只影响驱动）、`m12datasample.md`（新增 `breaking efficiency` 字段说明与示例）、`GUIDE.md`、`design.md` 示例。

---

### 2026-10-20 — 调整：爬坡极限 = min(抓地, 动力)，`engine efficiency` 进入爬坡

**需求（用户）**：载具爬坡性能应该和载具抓地力与载具 `engine efficiency` 有关。

**实现**：
- `GradePhysics.maxClimbGradeDeg(mu, driveAccel, mass)`：**抓地腿** `atan(mu)`，**动力腿** `atan(a_drive/g − Crr)`，两者取小并钳到 `[0, 60]°`；滚阻 `Crr` 与 `resistance()` 同源。
- `Powertrain.maxDriveAccel(mass)`：峰值扭矩 × 1 挡总齿比 × `efficiency` / (轮胎半径 × 质量)；boost 取 0（低速爬坡时涡轮还没起压）。
- 设计台"爬坡极限"从原来的 `climbableGradeDeg(mu)`（只看抓地）改为 `maxClimbGradeDeg(...)`：有动力总成用 `maxDriveAccel`，无变速箱用回退曲线首节点 × `(REF_MASS/mass)^1.5`，没选引擎显示"机密"。
- 实际物理**没有新增门槛**：`updateLongitudinal` 的推力减坡度阻力自然给出动力极限，`applyTractionLimit` 给出抓地极限；本次只是把"到底能爬多陡"变成和这两条一致的、可计算/可显示的值。
- `overcoming heights`（跨越高度/台阶）**不变**，仍是纯轮胎机械属性，不参与坡度极限。

**实测**（`tools/ClimbProbe.java`，真实 `Powertrain` + `GradePhysics`）：

| 组合 | a_drive | 抓地腿 | 动力腿 | 显示 |
| --- | --- | --- | --- | --- |
| m12 + V8 + `trans_6sp`（η1） | 9.97 | 38.7° | 44.9° | **38.7°** |
| m12 + L4 + `trans_6sp`（η1） | 5.11 | 38.7° | 26.7° | **26.7°** |
| m12 + V8 + `trans_6sp`（η0.7） | 6.98 | 38.7° | 34.8° | **34.8°** |
| m808 + 柴油 V12 + `trans_6sp`（η3，当前） | 2.47 | 45.0° | 14.0° | **14.0°** |
| m808 + 柴油 V12 + `trans_6sp`（η1） | 0.82 | 45.0° | 4.7° | **4.7°** |

**验证**：`./gradlew build` BUILD SUCCESSFUL；`ClimbProbe` 输出如上；**未进游戏实测**（可对照设计台数字与实际能爬的坡）。
**文档**：`grade.md` §5.1/§9.1/§11（含实测表与探针用法）、`new-physics.md` §4、`powertrain.md` §4.2、`GUIDE.md`、`content.md`。

---

### 2026-10-20 — 分析 + 修复：m808 爬坡只有 14°（汽车齿比装 65 t 车）

**现象（用户）**：m808 的爬坡性能"太垃圾"——设计台联合爬坡极限只有 14°。

**分析**（`tools/ClimbProbe`，64,975 kg，柴油 V12 峰值 1050 N·m，η3，`track_std` 半径 0.45，履带抓地 1.0）：
- 原来装的是**乘用车** `trans_6sp`：1 挡总齿比 22.9、6 挡 5.0。
  - 峰值推力 `1050 × 22.9 × 3 / (0.45 × 64975) = 2.47 m/s²`（0.25 g）→ 动力极限 **14.0°**；
  - 怠速扭矩只有 365 N·m → 起步推力 0.86 m/s² → 起步极限 **4.9°**；
  - 极速却被齿比拉到 **180 km/h**（65 t 坦克完全不合理）。
  - 抓地不是瓶颈：履带 1.0 g × 1.30 纵向系数允许 ~45°+。
- 结论：**不是 engine efficiency 不够，而是齿比完全不适合这个质量**；同时模型在接地时把发动机转速钳在怠速（`rpmAt` 的 `max(idle, ...)`），所以从静止起步只能用怠速扭矩，这解释了"停着上不去坡"。

**修复（数据）**：
- 新增 **`trans_heavy`**（`data/attachments/transmission/trans_heavy.json`，tag `transmission`）：6 挡 `5.5 / 3.9 / 2.8 / 2.0 / 1.4 / 0.9`，final drive **20.0**，倒挡 -5.0，shift time 14，质量 800。为 65 t 履带车标定：1 挡总齿比 110、6 挡 18。
- `/haloomi track` 默认变速箱改为 `trans_heavy`；`content.md` / `powertrain.md` 变速对比表 / `new-physics.md` §11.5 / `GUIDE.md` 同步。
- 没有改物理模型：联合爬坡公式（抓地 × 动力取小）不变，改的是喂给它的齿比。

**修复后（同车同引擎同效率）**：
| 项目 | `trans_6sp`（旧） | `trans_heavy`（新） |
| --- | --- | --- |
| 峰值推力 | 2.47 m/s² (0.25 g) | **11.72 m/s² (1.19 g)** |
| 行驶爬坡极限 | 14.0° | **45.0°**（回到抓地极限） |
| 起步爬坡极限（怠速扭矩） | 4.9° | **22.5°** |
| 极速 | 180 km/h | **约 50 km/h** |

η 降到 1 时 `trans_heavy` 仍有 21.6°（起步 7.8°），说明 `engine efficiency` 依然按上一轮的设计进入爬坡。

**剩余限制（明确记录）**：起步极限 22.5° 低于行驶极限 45°，因为模型没有离合器/液力变矩器，接地转速被钳在怠速。要像真坦克那样在 30° 坡上原地起步，需要补一个"起步离合/变矩器"模型（把低速时的有效转速抬到扭矩峰值）——这次没有做，先记录为后续项。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`ClimbProbe` 输出如上；未进游戏实测。
**文档**：`grade.md` §5.1（分析表 + 起步 vs 行驶）、§11（探针用法）、`powertrain.md` 变速对比、`content.md`、`GUIDE.md`、`new-physics.md`。

---

### 2026-10-20 — 再调 `trans_heavy` + 坡度负载换挡（m808 爬坡）

**问题（用户）**：m808 爬坡仍然"有点垃圾"。查下来是两件事叠加，不全是齿比：

1. `trans_heavy` 的 1 挡总齿比只有 110，怠速扭矩把**原地起步**极限只抬到 22.5°；30° 以上的坡仍然起不来。
2. 更关键的是**换挡策略在坡上失效**：自动挡按**车速**在功率峰值升挡，坡上会升到已经拉不住重力分量的高档，然后"踩油门降挡保持 1 s" + 14 tick 的换挡断油直接把 65 t 的车拉停——再好的齿比也会被这套逻辑毁掉。

**实现**：
- `trans_heavy` 重调：7 挡 `10.0 / 6.7 / 4.5 / 3.0 / 2.0 / 1.35 / 0.9`，final drive 20，1 挡总齿比 **200**、末挡 18；`shift time` **14 → 1** tick；质量 800→900（第一版先调到 160/31°，30° 起步仍吃力，最终加到 200）。
- `VehicleWheelEntity.updateGear` 新增**坡度负载修正**（对轮式/履带共用）：
  - 升挡前：若 `driveAccel(v, next, mass, boost=0) < gradeResistance()`，**保持低挡**（下一挡拉不住这个坡就不升）；
  - 如果**当前挡**已经拉不住坡度，立即降挡，跳过 1 s 踩油门保持与反向换挡冷却——否则这 1 s 足够把车停住；
  - 判断用 `boost=0`，不引入客户端/服务端不同的增压状态；基础挡位仍是车速纯函数，负载修正只保持低挡，不新增"存起来的挡位"。
- `ClimbProbe` / 新增 `ShiftClimbProbe` 重跑（同车、柴油 V12、η3、`track_std`）：

| 项目 | 旧 `trans_heavy`（1 挡 110 / shift 14） | 新 `trans_heavy`（1 挡 200 / shift 1） |
| --- | --- | --- |
| 峰值推力 | 11.72 m/s²（1.19 g） | **21.28 m/s²（2.17 g）** |
| 行驶爬坡极限 | 45.0° | **45.0°** |
| 起步爬坡极限（怠速扭矩） | 22.5° | **36.9°** |
| 极速 | 50 km/h | 50 km/h |
| 30° 坡换挡 | 升挡后掉速、可能被 1 s 保持拉停 | 保持能拉住的挡、1 tick 断油，不停 |

整段爬坡仿真（`ShiftClimbProbe`，从静止 W 按住，含换挡/断油/牵引力上限）：20° → 12 s 后 7.08 m/s（4 挡）；25° → 3.40 m/s（4 挡）；30° → 4.38 m/s（3 挡，打滑但持续爬升）；35° → 2.26 m/s（3 挡，能原地起步）；37° 起不来（怠速扭矩不足）。

- 其他载具仍**不推荐**：1 挡 200 对 2–3 t 车是 **7–13 g** 轮上推力，牵引力会削到打滑上限（~0.69 g），极速 42–51 km/h；只有 m808 这种 65 t 车需要它。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`ClimbProbe` / `ShiftClimbProbe` 输出如上；**未进游戏实测**（重点看 30–35° 坡原地起步、坡中换挡不再掉速到 0）。
**文档**：`grade.md` §5.1（表 + 分析）、`powertrain.md` §2.3（负载换挡 + 伪代码）/变速对比表、`content.md`、`GUIDE.md`、`new-physics.md`。

---

### 2026-10-20 — 修复：底盘动画不播放（m808 的 idle 缩放无效）

**现象（用户）**：在 m808 的 `idle` 动画里加了 `root` 缩放，进游戏模型没有变化。

**原因**：底盘 `.animation.json` 一直由 `BaseVehicleData.animation` 解析、由 `VehicleWheelModel.getAnimationResource` 加载并 baked，但 `VehicleWheelEntity.registerControllers` 是**空的**（早期注释写着"no animation controllers; wheel spin is procedural"）——文件在，但没有任何 controller 去播放里面的 clip，所以关键帧从未生效。

**实现**：
- 注册 `chassis_idle` controller，循环播放名为 **`idle`** 的 clip（`RawAnimation.begin().thenLoop("idle")`），m808 的 `root.scale` 由此生效。约定与炮塔配件的 `idle`/`fire` 一致。
- `handleAnimations` 先跑控制器、再调用 `VehicleWheelModel.setCustomAnimations`，所以程序化的轮子自转/转向仍在动画之后，动画不能覆盖轮子的物理读数（idle 里不要转轮子骨）。
- `VehiclePartLayer.renderForBone` 在 `prepMatrixForBone` 之后执行，会继承底盘骨骼的缩放/旋转，所以缩放 `root` 时挂载的炮塔/武器一起缩放。
- 空动画文件统一改成 `{"format_version":"1.8.0","animations":{}}`（原来是 `{}`；GeckoLib 的加载器会 `getAsJsonObject("animations")` 失败并打印异常）。涉及 `vehicle_wheel` / `m12` / `m274` / `design_desk` / `lathe` 五个文件。没有 `idle` clip 的底盘是安全 no-op。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏目视验证**（需要客户端确认 m808 的 `root.scale` 生效；重点看缩放是否同时作用于履带/车轮与挂载配件）。
**文档**：`m12-animation.md` 新增 §2.0（底盘 idle controller、通道约定、空动画文件格式）。

---

### 2026-10-21 — 重型柴油 V12（m808 专用引擎）

**需求**：填 `heavy_dieselengine_v12` 的数据。它之前只是 `dieselengine_v12` 的复制品（仅 tag 改成 `heavy engine`），不符合 65 t 车体的定位。

**数据**（`data/attachments/engine/heavy_dieselengine_v12.json`）：
- 质量 **1400 kg**、health 45、reliability 0.15、启动 30 tick、柴油、`v12` 声音音量 0.85。
- 怠速 **650**、红线 **4800**；扭矩曲线：650→**1200**、1100→**2300**、1600→**2500**、2400→2400、3400→1900、4800→1100 N·m（峰值 2500 N·m @1600，功率峰约 676 kW @3400）。
- tag 仍是 `heavy engine`；m808 的 engine 槽正好是这个 tag。`/haloomi track` 的默认引擎改为 `heavy_dieselengine_v12`（之前默认的 `dieselengine_v12` 是 `car engine` tag，换到 m808 的 `heavy engine` 槽后其实装不上）。
- 新增 `lang/part/heavy_dieselengine_v12.json`（重型柴油 V12 / Heavy Diesel V12）和 `haloomnimotive.tag.heavy engine` 的中英文本地化。

**性能**（m808 = 60 t 车体 + 4×1100 履带 + 1400 引擎 + 900 `trans_heavy` = **66.7 t**，`track_std`）：
| 配置 | `a_start` | `a_peak` | 行驶极限 | 起步极限 | 极速 |
| --- | --- | --- | --- | --- | --- |
| 重型柴油 V12 + `trans_heavy`，η 1 | 8.00 | 16.66 m/s² | 45.0°（抓地） | 39.1° | 45.2 km/h |
| 重型柴油 V12 + `trans_heavy`，η 5（当前 m808 数据） | 39.98 | 83.29 m/s² | 45.0°（抓地） | 45.0°（抓地） | 45.2 km/h |

- η1 时峰值 1.70 g、怠速 0.82 g，已经能把 66.7 t 车推过抓地极限；起步 39.1°。
- 写入这份数据时 m808 的 `engine efficiency` 是 **5**（推力 4.08 g / 8.49 g，**全程被 `applyTractionLimit` 削到约 0.97 g**，扭矩曲线被掩盖）；随后已改为 **1**（见下一条"极速 100"），所以上面 η5 的数值只是历史记录。`breaking efficiency: 50` 是另一套质量补偿，和引擎无关，保留。
- 当时的极速 45.2 km/h 由红线 4800 + 旧 `trans_heavy` 末挡 18 决定；后来加了第 8 挡超速挡（下一条），极速改为 100.0 km/h。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`ClimbProbe` 新增重型引擎两行、`ShiftClimbProbe` 改成重型引擎/η5（20°→24.7 km/h、25°→20.7、30°→40.1、35°→13.8、37°→3.3 km/h，无换挡停死）；服务器解析待确认；**未进游戏实测**。
**文档**：`content.md` 引擎表新增 `heavy engine` 行；`GUIDE.md` / `new-physics.md` 的 `/haloomi track` 默认引擎更新；`grade.md` §5.1 增加重型引擎行与 η1/η5 说明。

---

### 2026-10-21 — m808 极速 100 km/h（`trans_heavy` 第 8 挡超速挡）

**需求**：极速 100 km/h。

**实现**：
- `trans_heavy` 增加第 **8 挡 0.407**（final drive 20 → 总齿比 **8.14**），1–7 挡完全不动（1 挡总齿比仍 200，爬坡不受影响）。
- 重型柴油 V12 红线 **4800** × 8.14 × 0.45 m → `4800 / (60×8.14) × 2.827 = 27.8 m/s = 100.0 km/h`。
- 同时确认了用户已做的两处改动：m808 `engine efficiency` 从 5 改为 **1**；`trans_heavy` tag 改为 **`heavy transmission`**（m808 专用槽位，m12/m274 的 `transmission` 槽不再能装），倒挡 -10。

**性能（m808 = 66.7 t，η1，8 挡，`track_std`）**：
| 项目 | 数值 |
| --- | --- |
| `a_start` / `a_peak` | 8.00 / 16.66 m/s²（0.82 / 1.70 g） |
| 行驶 / 起步爬坡极限 | 45.0°（抓地） / 39.1° |
| **极速** | **100.0 km/h** |

`ShiftClimbProbe`（从静止、W 按住）：20°→10.2 km/h、25°→7.4、30°→6.4、35°→4.9、37°→2.0 km/h，全程没有换挡停死。8 挡是纯超速挡，坡度负载修正会在坡上拒绝升入 8 挡，所以爬坡仍用 1–7 挡。

**验证**：`./gradlew build`；服务器加载 48 个配件、无解析错误；`ClimbProbe` / `ShiftClimbProbe` 已重跑；**未进游戏实测**（重点看 8 挡升挡点、100 km/h 时是否在红线上）。
**文档**：`content.md` / `powertrain.md` 变速表、`grade.md` §5.1、`GUIDE.md` 命令说明。

---

### 2026-10-21 — 重型变速箱：3 个倒挡 + 前进挡等比化

**问题（用户）**：
1. `trans_heavy` 只有一个倒挡 `-10 × final 20 = 200`，倒车极速只有约 **4.1 km/h**，重车倒车几乎挪不动；
2. 前进挡 `10 / 6.7 / 4.5 / 3 / 2 / 1.35 / 0.9 / 0.407` 的前 7 挡都是约 1.5 的等比，唯独 7→8 是 **2.2 倍空档**，看起来不合理。

**实现**：
- `Gearbox` 新增 `reverseRatios`（低挡在前、绝对值递减），保留四参构造（单倒挡）兼容全部旧数据；`validate` 检查倒挡顺序。
- `PackManager` 支持 `"reverse ratios": [...]`（也接受 `"reverse ratio"` 写成数组）；旧单值仍解析为 1 个倒挡。
- `Powertrain`：每个倒挡预计算换挡车速；新增 `reverseGearFor`、`rpmReverse(v, R)`、`driveAccelReverse(v, mass, boost, R)`、`reverseGearCount`；`reverseTopSpeedMs` 取**最高（最后）**倒挡。
- `VehicleWheelEntity`：`reverseGear` 由车速推导，`updateGear` 在 `reversing` 时走倒挡分支（带 `reverseShiftCooldown` 防跳挡）；倒挡推力乘换挡断油系数；倒车时转速表用 `rpmReverse(v, reverseGear)`；`gearboxTotalRatio` 用对应倒挡。HUD 仍显示 **R**。
- `trans_heavy` 前进挡改为约 **1.58 等比**：`10.0 / 6.33 / 4.01 / 2.54 / 1.61 / 1.02 / 0.645 / 0.407`；倒挡 `-10 / -5 / -2.5`；final 20、shift 1、mass 900 不变。

**结果**：
- 前进极速仍 **100.0 km/h**（8 挡 0.407 × 20 = 8.14）。
- 倒挡自动选择：R1 约 4.1 km/h、R2 约 8.1、**R3 最高 16.3 km/h**（红线 4800）。
- `ClimbProbe`/`ShiftClimbProbe` 重跑：m808 η1 仍是 a_start 8.00 / a_peak 16.66 / 45° / 39.1° / 100.0；爬坡仿真 20°→9.9 km/h、25°→7.9、30°→6.2、35°→5.2、37°→2.0，无换挡停死。
- 新增 `tools/ReverseProbe.java` 验证 3 个倒挡的选挡/rpm/推力。

**验证**：`./gradlew build`；服务器解析；**未进游戏实测**（重点看倒挡 R1→R2→R3 的换挡和 16 km/h 封顶）。
**文档**：`powertrain.md` §2.2 字段表 / §2.6 倒挡、`content.md`、`grade.md`、`GUIDE.md`。

---

### 2026-10-21 — 倒挡再提速：R3 16.3 → 30.2 km/h

**需求（用户）**：倒挡速度再快点。

**实现**：`trans_heavy` 的倒挡从 `-10 / -5 / -2.5` 改为 **`-10 / -3.7 / -1.35`**（前进挡/最终传动完全不动）：
- R1（爬行）总齿比 200 → 约 4.1 km/h
- R2（调车）总齿比 74 → 约 11.0 km/h
- **R3（公路倒车）总齿比 27 → 约 30.2 km/h**（红线 4800）

`ReverseProbe` 实测：R1 怠速 8.00 m/s²；R1→R2 →R3 自动选择；最高倒挡 30.16 km/h。倒挡换挡仍是 1 tick 断油 + 0.55 s 防跳挡冷却。

**验证**：`./gradlew build`；服务器解析；**未进游戏实测**。如果还要更快，把 R3 从 -1.35 改成 -1.0 约 40.7 km/h，或再加 R4。
**文档**：`content.md`、`powertrain.md`（变速表 + §2.6 倒挡表）、`grade.md`、`devlog`。

---

### 2026-10-21 — 开镜改回固定中心准星（撤销相机绑定投影准心）

**需求（用户）**：开镜从跟随投影准心改回跟随固定准星。

**实现**：
- `HaloOmniMotiveClient.onComputeCameraAngles`：删除开镜时用 `GunnerCrosshair.impactPoint` 覆盖 `event` yaw/pitch 的整段。相机现在只保留车体倾斜 + 伤害抖动后的鼠标视角，不再被拉向弹着点。
- `scopeRawAimDirection` 仍在覆盖前捕获；`GunnerCrosshair.aimDirection` 开镜时继续用它作为炮塔请求。由于相机不再移动，它等于固定中心射线。
- 投影准心（`GunnerCrosshair.impactPoint` / `crosshair` 贴图）保留：画在炮塔当前指向的预测弹着点；开镜时它是**偏离指示**，不再把相机拉过去。
- 固定中心点（`crosshair center dot`）固定在屏幕中心；`scopeMarkerScreen` 仍投影原始方向，现在自然落在中心。

**行为**：
- 开镜时鼠标直接转视角（固定准星），炮塔按 `yawspeed`/`pitchspeed` 追固定中心；
- 炮塔还没追上时，投影准心偏离中心，作为落点提示；
- 松开右键退出开镜，行为与之前一致。

**验证**：`./gradlew build`；**未进游戏实测**（重点看开镜时视角是否保持固定、投影准心是否只作为偏离标记）。
**文档**：`GUIDE.md` 炮塔相机段、`devlog` 2026-10-19 条目标注已撤销。

---

### 2026-10-21 — 文档：炮塔 `view` 详解

**需求（用户）**：把炮塔的 `view` 详细写进文档。

**实现**：新增 [turret-view.md](turret-view.md)，覆盖：

- `view` 写在**炮塔底座**还是**武器**上，以及"武器写了就整对象覆盖底座"的规则；
- 坐标原点是炮塔挂点，单位是**格（1 = 1 格，不是模型单位/16）**，+Y 上 / +Z 前 / +X 车体左侧（与座位 offset 一致）；
- `first-person offset`（`position`、`canzoom`、`zoom distance`（FOV 除数）、`axial rotation`、`axial yaw`/`axial pitch` 的两轴链）；
- `third-person offset`（`anchor`、`distance`、只对背面视角生效、地形射线拉近）；
- 回退矩阵：view 缺失 / 只有 FP / 只有 TP / 只有 canzoom / 座位没有 `turret index`；
- `m41hmg` / `m808can` / `xm250grn` 三个现成例子；
- 常见坑（单位、整对象覆盖、`zoom distance` 是 FOV 除数、`axial rotation` 缺 pivot、`muzzle` 不是 `view` 等）；
- 代码位置与作者检查表。

同时修正/补充：[attachmentsdatasample.md](attachmentsdatasample.md) 的 `view` 段（单位 + 整对象覆盖 + 链接）、[GUIDE.md](GUIDE.md) 相机段链接、[m12datasample.md](m12datasample.md) 座位段链接（并修正 xm250grn "没有 view" 的旧说法——它其实有 view，只是没写 position）。

**验证**：纯文档，无代码改动；`./gradlew build` 不受影响（未跑）。

---

### 2026-10-21 — m808 三个 geo 模型烘焙 0.75 缩放

**需求（用户）**：三个 m808 模型做大了 4/3，之前只能用 `m808.animation.json` 的 `root.scale = 0.75` 把比例压回来；现在要把 0.75 烘焙进模型，不再依赖动画缩放。

**实现**：
- `tools/scale_m808_geos.py`（一次性脚本）：把三个模型的所有**位置类**数值乘以 **0.75**：
  - 骨骼 `pivot`
  - 方块 `origin` / `size` / `pivot` / `inflate`
  - `visible_bounds_width` / `visible_bounds_height` / `visible_bounds_offset`
  - 不动的：`rotation`（角度）、`uv`、`texture_width/height`、`name`/`parent`、`mirror`
- 三个文件：
  - [m808.geo.json](src/main/resources/packs/default_vehicle/assets/default_vehicle/geo/m808.geo.json)
  - [m808_turret.json](src/main/resources/packs/default_vehicle/assets/default_vehicle/geo/appearance/m808_turret.json)
  - [m808_cannon.json](src/main/resources/packs/default_vehicle/assets/default_vehicle/geo/appearance/m808_cannon.json)
- `m808.animation.json` 的 `idle` 改为空骨骼：`"bones": {}`，不再带 `root.scale = 0.75`。
- 同步了 `run/config/haloomnimotive/packs/default_vehicle/...` 下的三份 geo 和 animation，避免 dev 客户端继续读旧副本。
- 原始文件备份在 `C:\Users\cmhhn\AppData\Local\Temp\m808-geo-backup-20261021-114338\`。

**验证**：
- Python 对比备份：所有坐标正好 ×0.75，最大舍入误差 < 5e-7；`uv`/`rotation`/`mirror` 完全未变。
- `./gradlew build` BUILD SUCCESSFUL；`build/resources` 里已是缩放后的 geo 和空 idle。
- **未进游戏目视验证**：需要重启/`F3+T` 让 GeckoLib 重新 bake，确认整车、炮塔、炮管尺寸一致且不再是 0.75 动画在压。

**注意**：
- `m808can` 的 `view` / `muzzle` 是**格**坐标，不在这次 geo 缩放范围内；我**没有改**这两个数据（期间 `m808can` 的 view 已经被你手动调过）。如果缩放后瞄具视角偏了，再按 0.75 调整 view/muzzle。
- 座位偏移、OBB/hitbox 也没有随 geo 缩放；它们本来就不受动画 scale 影响，保持原样。
- `m808_lmg.json` 没有任何配件数据引用，未改动；以后要挂到 m808 上也需要同样 ×0.75。

---

### 2026-10-21 — 炮塔稳定器 `view.stabilizer`

**需求（用户）**：应用炮塔 `view` 里的 `stabilizer`；为 `true` 时视角不应跟着载具速度方向变化、不受 FOV 变化影响、不跟随车体旋转/倾斜。

**实现**：
- `TurretView` 新增 `stabilizer` 字段；`PackManager.parseTurretViewKey` 从 `view` **顶层**读取 `"stabilizer": true`（缺省 false）。它和 view 的其它字段一样是**整对象子件优先**：武器 view 没写就是 false，不继承底座。
- **客户端第一人称**（`HaloOmniMotiveClient.onComputeCameraAngles`）：稳定时不再叠加车体 `FP_TILT_PITCH/ROLL`，也不叠加司机伤害抖动。
- **客户端第三人称**（`CameraMixin`）：稳定时不再叠加 `TP_TILT_PITCH/ROLL`；相机仍随炮塔/车体平移，但视线保持水平。
- **速度方向跟随**（`onClientTick`）：稳定时跳过 `updateDriverCamera` 的“>15 km/h 把视角拉向速度方向”（m808 只有司机兼炮手座，这一条正是症状来源）。
- **速度 FOV**（`onComputeFov`）：稳定时即使走司机分支也不加 `+0..30°`；炮手本来就不加。右键 `canzoom`/`zoom distance` 是玩家主动变焦，仍保留。
- **炮塔世界朝向**（服务端 `VehicleWheelEntity.updateTurretState`）：`TurretAim` 记录上一 tick 的车体 yaw；稳定时先把 `state.yaw` 减去车体 yaw 增量（立即补偿，不受 `yawspeed` 限制），再按回转速度追鼠标目标。车体转向时炮塔保持世界朝向，`yawlimits`/`pitchlimits` 仍然生效。
- `m808can` 数据里已经写了 `"stabilizer": true`，现在会真正生效。

**行为/取舍**：
- 稳定的是**视线方向/炮塔世界朝向**，不是相机位置：炮手仍在炮塔里，车体移动时画面会平移；只是不再被车体转向/俯仰/滚转带歪。
- 鼠标仍然能自由转视角，炮塔按 `yawspeed` 追；开镜变焦仍可用（不想要 FOV 变化就把 `canzoom` 设 false）。
- 文档：[turret-view.md](turret-view.md) 新增 §7 稳定器、字段表、常见坑；`attachmentsdatasample.md` / `GUIDE.md` 已链接。

**验证**：`./gradlew build`；**未进游戏实测**（重点看 m808 高速转向时视角是否不再被速度方向拖动，以及车体倾斜时准星是否保持水平）。

---

### 2026-10-21 — 修复：炮弹落点与投影准心系统性偏差（m808 尤其明显）

**现象（用户）**：炮弹实际落点与投影准心有不小的偏差，不是随机扩散；m808 上尤其明显。

**算法对比（修前）**：
- 客户端 `GunnerCrosshair.impactPoint`：
  1. `dir` = 炮塔实际朝向；
  2. `origin` = 炮口；
  3. 先沿 **炮手眼睛** 的 `dir` 打一条射线取 `target`，再令 `fire = normalize(target - origin)`；
  4. 从 `origin` 沿 `fire` 打一条**直线**，作为准心落点。
- 服务端 `VehicleWheelEntity.fireWeapon`：
  1. `muzzle` = 客户端上报的炮口；
  2. `centre = turretAimDir(ta)`（炮塔实际朝向，**不是** `target - muzzle`）；
  3. `fire = scatter(centre, spread)`；
  4. 初速度 = `fire * initialSpeed + platformVel`（继承载具速度），然后每 tick **重力 −9.81**、无空气阻力、按 `range`/`life` 截止。

**三个系统性误差**：
1. **准心把炮口射线重新瞄向“眼睛射线的落点”**，而服务端沿炮塔实际朝向发射。眼睛和炮口不是同一点，`target - origin` 会把弹道掰向眼睛落点；m808 的瞄具位置（view position）离炮塔原点很远、炮口 `muzzle` 又在炮塔原点，视差最大，近距离尤其夸张。
2. **准心用直线，炮弹有重力**：500 m/s、256 m 处约下坠 `0.5×9.81×0.512² ≈ 1.29 m`；准心偏高。
3. **准心忽略载具速度继承**：服务端炮弹初速 = 炮口速度 + 载具速度。100 km/h（27.8 m/s）打 128 m（飞行 0.256 s）时，落点会沿行进方向偏移约 **7.1 m**；m808 能跑到 100 km/h，所以特别明显。旧代码注释里“reticle deliberately ignores the ground-frame drift”正是这条误差。

**修复**：
- 删除准心的 `eye -> target -> muzzle` 重瞄；**从炮口沿炮塔实际朝向**开始。
- 新增 `GunnerCrosshair.ballisticImpact`：按服务端同样的 20 Hz 步进重放炮弹：
  - 初速度 = `turretAim * initialSpeed + vehicle.getDeltaMovement() * 20`（载具速度继承）；
  - 每步 `vel += (0, -9.81*DT, 0)`，`move = vel*DT`；
  - 用 `surfaceTarget`（方块 + 可命中实体/OBB，排除本车）做逐段命中；
  - 按 `range` 截断、按 `lifeTicks` 限制步数；
  - 无命中时落在射程终点。
- 无 `muzzle` 的旧配件改为按服务端那条分支使用 **炮手原始 look**，不再用炮塔方向。
- 更新了 `fireWeapon` / `GunnerAimPayload` 的过时注释：正常炮塔弹丸沿**炮塔实际朝向**，`target` 只保留给无炮塔回退/诊断。

**性能**：m808 的 500 m/s/256 m 只需约 11 步；低速火箭最多约 100 步，按帧缓存（`impactFrame`），不会每帧重复。

**补充**：准心炮口改用 `HaloOmniMotiveClient.lastSentAimMuzzle()`（服务端实际收到的那一帧炮口），而不是更新的逐帧炮口；行驶中 100 km/h 时两者差约 1.4 m/tick，近距离会把命中看成偏移。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点看 m808 静止/100 km/h 下 20–256 m 的投影准心与实际弹着点是否重合，以及远距离是否不再偏高）。

---

### 2026-10-21 — 归零到屏幕中心：炮塔弹道归零（修正上一版的“准心跟炮管”）

**需求（用户）**：上一版把投影准心改成跟实际炮管/弹道后，**屏幕中心归零没有了**；要把归零到屏幕中心恢复。

**新设计（和上一版的区别）**：
- 投影准心 = **固定中心射线的落点**（从炮手眼睛/相机沿中心看出去的第一个表面），所以它**始终在屏幕中心**。
- 服务端把**炮管本身**归零到这个点：`updateTurretState` 用 `Ballistics.aimDirection(muzzle, target, speed, platform, life)` 求出“从炮口打到中心目标”的发射方向（含重力与载具速度补偿），炮塔朝这个方向转。于是**炮管略高于/偏于目标**，但**炮弹落在中心**。
- `GunnerAimPayload.target` 现在是**固定中心目标**并真正被服务端使用；`aim` 是请求方向，仅在无 target 时回退。
- `fireWeapon` 仍然沿炮塔实际朝向（现在这个朝向已经是归零方向），不再单独改弹道。

**弹道求解**：
```
target - origin = (dir*speed + platform)*t + (0, -0.5*g*t^2, 0)
=> dir*speed*t = (target-origin) - platform*t + (0, 0.5*g*t^2, 0)
```
对 t 做 64 点扫描 + 48 次二分，取最小正根，得到单位发射方向。`tools/BallisticsProbe.java` 用 20Hz 半隐式 Euler 重放验证：64/128/256 m、静止/100 km/h/斜向平台速度下，最近距离误差 **0.03–0.13 m**（连续解 vs 离散积分的正常差）。

**行为/取舍**：
- 中心固定准心与投影准心重合；炮塔炮管视觉上会略微抬头/侧偏（这是真实归零），但炮弹命中中心。
- 炮塔仍在 `yawlimits`/`pitchlimits` 内；目标在死角外时归零方向被钳制，命中会偏。
- 目标被地形挡住时，炮口到目标的弹道可能先撞掩体；准心仍画在中心目标，这是“准心看到哪、弹道被什么挡住”的正常情况。
- 当前炮塔同步有一 tick 延迟；移动/转塔瞬间仍可能有一帧级偏差。

**验证**：`./gradlew build`；`BallisticsProbe` 误差如上；**未进游戏实测**（重点看 m808 静止/100 km/h 下 64/128/256 m 中心准心与实际弹着点是否重合）。

---

### 2026-10-21 — 恢复准心投影（保留炮塔弹道归零）

**用户反馈**：上一版把投影准心改成画在固定中心目标，**准心投影功能没了**。

**修正**：
- [GunnerCrosshair.impactPoint](src/main/java/com/cmhh/haloomnimotive/entity/client/GunnerCrosshair.java#L58) **恢复为实际弹道重放**：从炮口（`lastSentAimMuzzle`）沿炮塔当前实际朝向，叠加载具速度继承、重力、射程/寿命，逐段检测方块/实体/OBB；投影准心重新跟随**真实落点**。
- 服务端 [updateTurretState](src/main/java/com/cmhh/haloomnimotive/entity/VehicleWheelEntity.java#L2485) 的 **Ballistics 归零保留**：炮塔仍然被归零到固定中心目标（含重力/平台速度补偿）。两者不冲突：
  - 炮塔收敛后，实际弹道落点 = 中心目标，投影准心落在屏幕中心；
  - 炮塔还在转、目标被掩体挡住、或目标超出限位时，投影准心显示**真实落点**（偏离中心），这就是投影功能。
- `GunnerAimPayload.target`（固定中心目标）继续用于服务端归零；`aim` 继续作为请求/回退。
- 没有改动炮塔数据、模型、配装或 `view` 字段。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`BallisticsProbe` 弹道归零误差 0.03–0.13 m；**未进游戏实测**。

---

### 2026-10-21 — 应用炮塔 `screen cover`（第一人称镜筒遮罩）

**需求（用户）**：应用 `view` 里的 `screen cover`。用户的数据已经写成对象：

```json
"screen cover": {
  "default texture": "default_vehicle:textures/hud/m808_screen.png",
  "zoom texture": "",
  "stretch": true,
  "zoom stretch": false
}
```

**实现**：
- 新增 [ScreenCover](src/main/java/com/cmhh/haloomnimotive/pack/model/ScreenCover.java) 记录；`TurretView.screenCover` 从 `ResourceLocation` 改为 `ScreenCover`。
- [PackManager.parseTurretViewKey](src/main/java/com/cmhh/haloomnimotive/pack/PackManager.java#L1604)：
  - 支持对象写法（`default texture` / `zoom texture` / `stretch` / `zoom stretch`）；
  - 也兼容旧的单个贴图字符串（等价 default + stretch true）；
  - 空 `zoom texture` = 开镜继续用 default；坏路径只丢这个字段并记日志。
- [HaloOmniMotiveClient.drawGunnerScreenCover](src/main/java/com/cmhh/haloomnimotive/HaloOmniMotiveClient.java)：
  - 只在**第一人称**绘制（开镜会强制第一人称，所以开镜也生效）；
  - `stretch:true` 铺满屏幕；`false` 按 PNG 原始像素尺寸居中（用 `NativeImage` 读尺寸并缓存）；
  - 开镜且 `zoom texture` 非空时替换为 zoom texture，并使用 `zoom stretch`；
  - alpha 混合；先画遮罩，再画固定中心点/投影准心，所以准心在镜筒之上。
- **m808can** 的 `screen cover` 对象现在会生效；`m808_screen.png` 已同步到 `run/config` 包。

**行为**：
- 普通第一人称：m808 镜筒遮罩铺满屏幕，中心透明区域看世界；
- 右键开镜：`zoom texture` 为空 → 继续用默认遮罩；
- 第三人称：不画；
- 没有 `screen cover` 的炮塔：完全不变。

**验证**：`./gradlew build`；服务器加载 50 个配件、无解析错误；**未进游戏实测**（重点看第一人称遮罩是否铺满、中心透明区域是否正常、遮罩是否在准心下方）。

---

### 2026-10-21 — `screen cover.default texture` 多图层叠加

**需求（用户）**：`default texture` 支持多个贴图叠加，列表顺序决定图层覆盖，**索引越靠前层级越高**。

**实现**：
- `ScreenCover` 从单个 `ResourceLocation` 改为 **`List<ResourceLocation> defaultTextures` / `zoomTextures`**（不可变列表）。
- `PackManager.parseTextureList`：`default texture` / `zoom texture` 都接受**单个字符串或字符串数组**；空串/坏路径跳过；旧的单字符串写法仍兼容。
- `HaloOmniMotiveClient.drawGunnerScreenCover`：选择 default/zoom 列表后，**从列表末尾往索引 0 绘制**，所以 **索引 0 最后画、在最上层**；每层都做 alpha 混合，上层透明处露出下层。
- `stretch`/`zoom stretch` 为一组图层共用。
- `m808can` 的 `default texture` 现在是：
  ```
  [".../m808_screen.png", ".../tv_screen.png"]
  ```
  即 `m808_screen.png` 在最上层，`tv_screen.png` 在它下面。
- 同步了 `run/config` 的 `m808can.json`、`m808_screen.png`、`tv_screen.png`。

**验证**：`./gradlew build`；服务器加载 50 个配件、无解析错误；**未进游戏实测**（重点看两层是否按 m808_screen 在上、tv_screen 在下的顺序叠加）。

---

### 2026-10-21 — 开镜时鼠标灵敏度 ×1.778（屏幕系数）

**需求（用户）**：缩放时灵敏度应该变化，按照屏幕系数 **1.778** 来算。

**实现**：
- 订阅 NeoForge `CalculatePlayerTurnEvent`（`MouseHandler.turnPlayer` 的官方钩子，无需 mixin）。
- 条件：`gunnerZoomWasActive` 为真且本地玩家是炮手（`playerIsGunner`）；否则完全不改。
- `event.setMouseSensitivity(event.getMouseSensitivity() * 1.778)`；常量 `HaloOmniMotiveClient.ZOOM_SENSITIVITY_SCREEN_FACTOR = 1.778`。
- 只影响本地开镜炮手的鼠标转向；普通视角、其它玩家、非炮手不受影响。FOV 缩放逻辑不变。

**注意**：按“屏幕系数 1.778”实现为**乘以 1.778**；如果实际想要的是**除以 1.778**（开镜更慢），把该常量改成 `1.0 / 1.778` 即可。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点看 m808can 右键开镜前后鼠标转速差异）。

---

### 2026-10-21 — 修正：开镜灵敏度按 `1.778 / zoomDistance` 随缩放变化

**用户澄清**：不是固定 ×1.778；要**保留屏幕距离**，用 16:9 的 1.778 屏幕系数让**不同缩放倍率下手感一致**。

**推导**：FOV = 基础FOV / `zoomDistance`，屏幕距离 ∝ 灵敏度 × zoomDistance。要让屏幕距离恒定：

```
sensitivity_zoom = sensitivity_base × (1.778 / zoomDistance)
屏幕距离 ∝ (1.778 / zoomDistance) × zoomDistance = 1.778（常数）
```

**实现**：
- `onCalculatePlayerTurn` 改为先取当前炮塔的 `TurretView.zoomDistance()`，再乘 `1.778 / zoomDistance`；
- 只在 `gunnerZoomActive` 且本地玩家是炮手时生效；普通视角、其它玩家不受影响；
- 常量：`HaloOmniMotiveClient.ZOOM_SENSITIVITY_SCREEN_COEFFICIENT = 1.778`。
- 不同 zoom：1.5 → ×1.185；10 → ×0.178（相对倍率严格按 1/zoom，屏幕距离一致）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点对比同一鼠标移动在不同 `zoom distance` 下准心/视角的屏幕位移是否一致）。

---

### 2026-10-21 — 应用开镜/关镜音效（zoomin / zoomout）

**需求（用户）**：应用 `zoomin`、`zoomout` 音效。

**数据**（`view.first-person offset.sound`）：
```json
"sound": {
  "zoomin": "default_vehicle:sounds/hud/zoomin",
  "zoomout": "default_vehicle:sounds/hud/zoomout",
  "volume": 1
}
```
- 支持 `.ogg` 文件；`sounds/` 前缀和 `.ogg` 后缀可省；不需要 `sounds.json`（走 `PackSoundInstance.resolve`）。
- `volume` 缺省 1。

**实现**：
- 新增 `ZoomSound` 模型；`TurretView.zoomSound`。
- `PackManager.parseTurretViewKey` 从 `first-person offset.sound` 读取 `zoomin`/`zoomout`/`volume`（`view` 顶层也兼容）。
- `HaloOmniMotiveClient.updateGunnerZoom`：
  - 按住右键进入开镜的**上升沿**播放 `zoomin`；
  - 松开右键退出开镜的**下降沿**播放 `zoomout`；
  - 只在本地炮手处播放（`PackSoundInstance` 在玩家眼睛位置），不影响其他玩家。
- `playZoomSound` 先检查包内 `.ogg` 是否存在，路径错误只记日志不抛异常；id 转成 vanilla `Sound` 需要的 `ns:path`（去掉 `sounds/` 与 `.ogg`）。
- 同步 `run/config` 的 weapon 数据与 `sounds/hud/zoomin.ogg`、`zoomout.ogg`。

**验证**：`./gradlew build`；服务器加载 50 个配件、无解析错误；**未进游戏实测**（重点听 m808can 右键开镜/松开的两个音效是否各响一次）。

---

### 2026-10-21 — 修复车体旋转时炮塔旋转（先车体后炮塔）

**用户反馈**：车体旋转时炮塔旋转有问题，表现为炮塔旋转速度不受车体旋转影响。

**根因**：
- 服务端原来的 tick 顺序是 `updateTurretState()` → `updateWeapons()` → `runPhysicsAndMove()`。
- `TURRET_YAW` 是**车体相对角**；炮塔状态先用**旧车体 yaw**算好并同步，之后车体才转。于是这一 tick 的车体 yaw 增量在同步后直接加到炮塔的**世界朝向**上：
  - 稳定器（`stabilizer:true`）每 tick 只能补到**上一 tick**的车体 yaw，炮塔实际会跟着车体甩一下再被拉回，看起来像“旋转速度不受车体影响/稳定器没生效”；
  - 非稳定器炮塔的相对目标也用了旧 yaw，世界旋转有一 tick 偏差。
- 另外 `updateWeapons()` 在车体移动前就按旧 yaw 计算炮管方向。

**修复**：
- 服务端 tick 改为 **`runPhysicsAndMove()/placeholderTick()` → `updateTurretState()` → `updateWeapons()`**。
- 稳定器补偿、目标相对角、炮口方向现在都用**本 tick 最终车体 yaw**：
  - 稳定器炮塔：相对 yaw 立即反向补偿车体增量，**世界朝向保持**；相对旋转速度包含车体反向旋转；
  - 普通炮塔：世界旋转 = 相对旋转 + 车体旋转，车体转向完整影响炮塔世界速度；
  - 武器从本 tick 最终炮管位置/方向开火。
- 只改服务端 tick 顺序，没有改数据/模型/配装。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：开着稳定器原地快速转向，炮塔世界朝向应保持不动、不再跟着车体甩；关掉稳定器时炮塔世界朝向应随车体转）。

---

### 2026-10-21 — 车体同向旋转参与炮塔瞄准（缩短瞄准时间）

**用户澄清**：不是“补偿/保持世界朝向”的问题；需求是**炮塔向左转、车体也向左转时，瞄准时间要比车体不转更短**。

**实现（稳定器炮塔）**：
- 每 tick 先算：
  ```text
  hullDelta  = wrap(vehicleYaw - lastVehicleYaw)
  worldError = wrap(wantYaw - wrap(vehicleYaw + state.yaw))
  ```
- 当 `manned && stabilized && |hullDelta|>1e-4 && |worldError|>0.01 && sign(hullDelta)==sign(worldError)` 时：
  - **不做**稳定器的车体 yaw 抵消；
  - 车体旋转直接叠加到炮塔世界旋转，世界转速 ≈ `yawspeed + 车体yaw角速度`；
  - 瞄准时间从 `|error|/yawspeed` 降到约 `|error|/(yawspeed+hullRate)`。
- 其它情况仍然抵消，保持世界朝向：
  - 已经瞄准（误差≈0）时车体转 → 保持；
  - 车体朝目标反方向转 → 不让车体把炮塔带偏，仍按 `yawspeed` 追。
- 非稳定器炮塔不变：本来就是相对车体，世界旋转 = 相对旋转 + 车体旋转。
- 上一版“先车体后炮塔”的 tick 顺序保留（避免同步后再叠加车体 yaw 的滞后）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：炮塔向左追目标时同时左转车体，应比车体不转更快到位；已瞄准后转车体应保持世界朝向）。

---

### 2026-10-21 — 应用 `hide hand` / `hide inventory`

**需求（用户）**：应用 `view.first-person offset` 里的 `"hide hand":true`、`"hide inventory":true`。

**实现**：
- `TurretView` 新增 `hideHand` / `hideInventory`；`PackManager.parseTurretViewKey` 从 `first-person offset`（`view` 顶层也兼容）读取，缺省 false。
- `hideHand`：订阅 `RenderHandEvent`，本地炮手第一人称时 `event.setCanceled(true)`（主手/副手/手持物都不画）。
- `hideInventory`：订阅 `RenderGuiLayerEvent.Pre`，取消以下 HUD 图层：
  - `VanillaGuiLayers.HOTBAR`
  - `VanillaGuiLayers.EXPERIENCE_BAR`
  - `VanillaGuiLayers.EXPERIENCE_LEVEL`
  - `VanillaGuiLayers.SELECTED_ITEM_NAME`
- 只对**本地炮手 + 第一人称**生效；第三人称、其他玩家、非炮手不变。
- 不禁用 E 键/物品栏界面；玩家生命/护甲/饥饿/氧气等状态栏不隐藏（只隐藏“物品栏”相关 HUD）。
- m808can 已带这两个字段；同步到 `run/config`。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点看第一人称炮手位手/快捷栏/经验条消失，退出炮塔或切第三人称恢复）。

---

### 2026-10-21 — 应用 `motorcycle center of gravity`（高重心两轮车压弯）

**需求（用户）**：应用底盘字段 `motorcycle center of gravity`；为 true 时载具的**左右倾斜反过来**。

**实现**：
- `BaseVehicleData` 新增 `motorcycleCenterOfGravity`；`PackManager` 从 base 解析
  `"motorcycle center of gravity"`（缺省 false）；`VehicleWheelEntity` 在 resolve 时缓存。
- `updateVisualTilt` 中：
  ```text
  gRoll = gDegPerG * latG * (motorcycleCenterOfGravity ? -1 : 1)
  ```
  只反转 **G 力侧倾**（汽车向外侧倾 → 摩托车向弯内压弯）；**地形侧倾 terrainRoll 不变**，仍按左右轮高差走。
- 车手座椅/相机和 OBB 都读同一个 `visualRoll`，所以整台车（模型、碰撞盒、第一/第三人称锚点）一起反向。
- m274 底盘已有 `"motorcycle center of gravity": true`；同步到 `run/config`。

**验证**：`./gradlew build` BUILD SUCCESSFUL；服务器加载 50 个配件、无解析错误；**未进游戏实测**（重点：m274 左右转时车身应朝弯内压，而不是像汽车一样朝外；上下坡的地形侧倾不受影响）。

---

### 2026-10-21 — 修复玩家视角左右倾斜反向

**用户反馈**：玩家视角的左右倾斜似乎反了。

**根因**：
- 车身模型渲染用 `Axis.ZP.rotationDegrees(+visualRoll)`；
- 相机 `Camera.setRotation(yaw, xRot, roll)` 内部是 `Quaternionf.rotationYXZ(π - yaw, -xRot, -roll)`，即相机的 **roll 符号是反的**；
- 原来的相机倾斜常量是正的（`FP_TILT_ROLL = +0.5`、`TP_TILT_ROLL = +0.25`），所以视角横滚与车身**反向**。模型本身没问题。

**修复**：
- `HaloOmniMotiveClient.FP_TILT_ROLL`: `+0.5` → `-0.5`；
- `CameraMixin.TP_TILT_ROLL`: `+0.25` → `-0.25`；
- 现在第一/第三人称都朝**车身倾斜的同一侧**横滚（第一人称取车身一半、第三人称取四分之一），pitch 符号不变。
- 摩托车压弯时视角也会跟着往弯内倾斜，不再是反向。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：左右转时车身与地平线应朝同一侧倾斜；第一人称和第三人称都看一下）。

---

### 2026-10-21 — 应用 `terrain adaptation`（轮胎骨骼上下适应地形）

**需求（用户）**：应用轮式槽位的 `"terrain adaptation":0.5`，让轮胎骨骼能上下各 0.5 格浮动以适应地形。

**实现**：
- `AttachmentDef` / `AttachmentBinding` 新增 `terrainAdaptation`（格）；`PackManager` 从轮式槽位解析，`getWheelTerrainAdaptation` 取已装配轮胎槽位的值。
- `VehicleWheelEntity.getWheelTerrainLift()`：
  - 四个轮位向下取地面高 `FL/FR/RL/RR`；
  - 相对**车身最佳拟合平面**的残差：
    ```
    liftFL = (FL - FR - RL + RR) / 4
    liftFR = (FR - FL - RR + RL) / 4
    liftRL = (RL - RR - FL + FR) / 4
    liftRR = (RR - RL - FR + FL) / 4
    ```
  - 纯上下坡/侧坡残差为 0（车身 tilt 负责）；只有不平的角会抬/降；钳制 ±`terrain adaptation` 格；
  - 用 `1 / base.modelScale()` 转模型单位。
- `VehicleWheelModel` 在每帧设置轮骨旋转后，用 `GeoBone.setPosY(initialY + lift)` 施加升降；初始 Y 从 `getInitialSnapshot().getOffsetY()` 取，不会累积。
- 履带底盘忽略此值（负重轮保持刚性）；没有 `terrain adaptation` = 0 = 原行为。
- m12/m274 的 `"terrain adaptation":0.5` 会生效；同步到 `run/config`。

**验证**：`./gradlew build` BUILD SUCCESSFUL；服务器加载 50 个配件、无解析错误；**未进游戏实测**（重点：单轮压上台阶/不平地面时只有该轮上下浮动，车身不跟着抖；上下坡时四轮仍贴地、不出现二次升降）。

---

### 2026-10-21 — 轮胎地形适配跟随 G 力倾斜 + 平滑过渡

**用户反馈**：G 力倾斜时轮胎上下浮动也要跟上，不要让轮胎过分陷地；轮胎浮动要平滑。

**修正**：
- 旧实现用“地形最佳拟合平面”的残差，只处理地形扭曲，不知道车身还叠加了 G 力侧倾/俯仰，所以压弯时低侧轮会陷进地面。
- 新实现 `getWheelTerrainLift()`：
  - 四个接地点 `groundHeightAt`；
  - 用 `tiltVehicleLocal(x, 0, z, 1.0)` 取**当前视觉车身平面**（`visualPitch` / `visualRoll`，已经包含地形 + G 力）；
  - `raw_i = ground_i - bodyPlaneY_i`；减去四轮平均值（公共 ride height/tire radius 抵消）；
  - `lift_i = raw_i - average`，钳制 ±`terrain adaptation` 格，再按 `1/base.modelScale()` 转模型单位。
  - 结果：G 力侧倾时低侧轮下沉、高侧轮上抬，轮胎贴地而不是陷进去；纯上下坡仍几乎为 0。
- 新增 `terrainAdaptationSmooth`（每个轮位一个值）：每渲染帧 `previous + (target - previous) × 0.25`，首帧直接取目标，避免压上台阶时瞬移。
- `VehicleWheelModel` 的 `setPosY(initialY + lift)` 不变。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：压弯时低侧轮胎不再陷地；单轮上台阶时上下浮动有短暂过渡而不是硬跳）。

---

### 2026-10-21 — 修正 G 力轮胎地形适配方向

**用户反馈**：G 力的轮胎地形适配反了。

**修正**：
- 地形部分保持之前验证过的四轮最佳拟合平面残差（纯上下坡为 0，不受影响）。
- G 力部分单独隔离：
  ```text
  terrainLift_i = 地形残差
  visualLift_i  = 视觉车身平面（地形 + G）残差
  gLift_i       = visualLift_i - terrainLift_i
  finalLift_i   = terrainLift_i - gLift_i   // G 分量反向
  ```
- 也就是只翻转 G 力补偿，地形适配方向不变；平滑逻辑（每帧 0.25，首帧直接取目标）不变。
- 没有改数据；`terrain adaptation` 仍由槽位控制。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：压弯时低侧轮胎不再被反向推入地面，而是回到贴地；单轮上台阶仍平滑）。

---

### 2026-10-21 — 轮胎适配按轴校正：只保留 G 左右正确

**用户反馈**：现在除了 G 力的左右是正的，其他都反了。

**修正**：把地形、G 左右、G 前后拆成三部分独立定符号：

```text
finalLift_i = -terrainLift_i
              - (G roll lift_i)      // 左右：保持（用户确认正确）
              + (G pitch lift_i)     // 前后：翻转
```

- `terrainLift_i`：四轮最佳拟合平面残差，取负；
- `G roll lift_i`：`bodyPlaneY(local, 0, gRoll)` 相对四轮平均，保持；
- `G pitch lift_i`：`bodyPlaneY(local, gPitch, 0)` 相对四轮平均，取反；
- `gPitch = visualPitch - terrainPitch`、`gRoll = visualRoll - terrainRoll`（已存 `terrainRoll`）；
- 平滑（0.25/帧，首帧目标）和 ±`terrain adaptation` 钳制不变。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：压弯 G 左右仍贴地；加速/刹车 G 前后不再反；上下坡/单轮台阶地形方向正确）。

---

### 2026-10-21 — 轮胎适配：G 前后翻回 + 摩托车 G 左右反向

**用户反馈**：现在 G 力的前后反了；另外 `"motorcycle center of gravity":true` 时 G 力左右应该反转。

**修正**：
```text
finalLift = -terrainLift
            + (motorcycle ? +1 : -1) × G_roll_lift
            - G_pitch_lift
```

- **地形**：保持取负（上一条已确认正确）；
- **G 左右**：普通车保持 `-G_roll`；`motorcycleCenterOfGravity` 为 true 时改成 `+G_roll`，因为该底盘的视觉车身本身已经反向压弯；
- **G 前后**：从 `+G_pitch` 翻回 `-G_pitch`；
- 钳制、平滑（0.25/帧）不变。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：普通车加速/刹车轮胎前后方向；摩托车压弯时左右轮胎方向；地形上下坡/单轮台阶方向）。

---

### 2026-10-21 — 轮胎适配：G 左右统一取正

**用户反馈**：一般载具的左右 G 轮胎适配反了，摩托类载具正常。

**修正**：
- G 左右（roll）不再区分底盘，统一用 **正号**：
  ```text
  finalLift = -terrainLift + G_roll_lift - G_pitch_lift
  ```
- 普通车从 `-G_roll` 改为 `+G_roll`；`motorcycleCenterOfGravity` 原本就是 `+G_roll`，保持不变。
- 地形仍取负、G 前后仍取负、钳制和平滑不变。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：普通车压弯时轮胎左右方向；摩托车应保持现状；G 前后和地形方向不变）。

---

### 2026-10-22 — 开镜缩放 0.5 秒平滑过渡

**需求（用户）**：给缩放添加一个 0.5 秒的平滑过渡。

**实现**：
- 新增 `gunnerZoomProgress` / `gunnerZoomProgressPrev`，每 client tick 线性推进 `1 / ZOOM_TRANSITION_TICKS`，`ZOOM_TRANSITION_TICKS = 10`（20 tps × 0.5 s）。
- `smoothZoomProgress` 做 smoothstep（`p²(3-2p)`），缓入缓出；FOV 用 `Mth.lerp(partialTick, prev, progress)` 做每帧插值，20Hz 步进不会显示为台阶。
- 新增 `zoomFovDivisor(view, partialTick)`：
  ```text
  divisor = 1 + (zoomDistance - 1) × smoothstep(progress)
  ```
  开镜时 FOV 从 `base` 平滑到 `base / divisor`，关镜时再平滑回 `base`；完全回零后才恢复相机类型（避免第三人称提前跳回）。
- 鼠标灵敏度也用**同一个有效除数**：
  ```text
  factor = 1.778 / divisor
  ```
  所以 FOV 和灵敏度同步过渡，不会出现画面还在缩放但鼠标已经变快/变慢。
- 只在可开镜炮手生效；普通视角、非炮手不变。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：右键开镜/松开的 0.5 s 缩放是否平滑、灵敏度是否随 FOV 一起过渡、松手后第三人称是否在缩放结束后才恢复）。

---

### 2026-10-22 — `zoom texture` HUD 平滑淡入

**需求（用户）**：zoom HUD 也要平滑淡入。

**实现**：
- `drawGunnerScreenCover` 不再用 `isGunnerZoomActive()` 在 default/zoom 贴图之间硬切。
- `default texture` 图层保持不透明；`zoom texture` 图层用与 FOV 相同的 `zoomTransitionSmooth(partialTick)` 作为 alpha：
  ```text
  zoomHudAlpha = smoothstep(lerp(prevProgress, progress, partialTick))
  ```
  开镜 0.5 秒内 alpha 0→1，关镜 1→0；多层 zoom HUD 仍按索引 0 最上层。
- 没有 default、只有 zoom 的武器（m41hmg / m68gau / m79roc / xm250grn）从透明淡入；m808can 的 zoom texture 为空，行为不变。
- HUD alpha 与 FOV 同步，缩放和 HUD 不会一个先一个后。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：m41hmg 等开镜时 zoom_screen/zoomdark_screen 是否 0.5 秒淡入、关镜是否淡出；m808can 不变）。

---

### 2026-10-22 — 缩放平滑时间 0.5 s → 0.25 s

**需求（用户）**：将平滑时间改为 0.25 秒。

**修改**：
- `ZOOM_TRANSITION_TICKS`: `10` → `5`（20 tps × 0.25 s）。
- FOV、鼠标灵敏度、`zoom texture` HUD 淡入/淡出、相机类型恢复全部使用同一个 0.25 s 进度；smoothstep 和帧 partial tick 插值不变。
- m808can 等没有 `zoom texture` 的武器仍只在开镜时缩放，没有 HUD 淡入。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：开镜/关镜是否约 0.25 秒完成，HUD 淡入淡出是否同步）。

---

### 2026-10-22 — 武器切换 + 右上角武器 HUD

**需求（用户）**：添加武器切换功能，HUD 放在右上角，与速度表上下对称。

**实现**：
- **数据**：`weapon[]` 的每一项现在都可选；m808can 的 AP/HE、m79roc 的 rocket/missile 可以直接切换。
- **按键**：新 KeyMapping **V**（`key.haloomnimotive.switch_weapon`），只对有多把武器的炮手发送 `SwitchWeaponPayload`；服务端 `VehicleWheelEntity.cycleWeapon` 校验座位/槽位后循环切换。
- **同步**：新增 synced `WEAPON_SELECTION`（CompoundTag：槽位 index -> 武器 index），服务端切换后 HUD 和开火端立即一致；随车保存 NBT。
- **开火**：`updateWeapons` / `updateWeaponSlot` / `updateTurretState` 的弹道归零 / `getWeaponSlots`（音效）全部改为读取当前选中武器。每个 `(slot, weapon)` 有自己的 `TurretState`，切回来不会重置弹匣/热量（避免刷弹）。
- **HUD**：本地炮手且该站武器数 >1 时，在**右上角**画面板；x/size 与速度表相同、y 在顶部，和底部速度表上下对称。显示武器列表（当前项高亮）、当前序号/总数和切换键 V；标签由 ammo id 生成（AP / HE / ROCKET / MISSILE）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；服务器加载 50 个配件无错误；**未进游戏实测**（重点：m808can 按 V 在 AP/HE 间切换，HUD 右上角高亮跟随；开火弹道/伤害/音效用选中项；切回来弹匣不重置）。

---

### 2026-10-22 — 武器 HUD 改用武器自带 `hud texture` + 0.3× 下一把预览

**用户要求**：不要自定义文字面板；原位置显示当前武器的 `hud texture`，下一把武器缩到 0.3×、右边对齐贴在上方，当前 HUD 右上角与下一个 HUD 右下角上下紧贴。

**实现**：
- `WeaponTextureSpec` 新增 `hudTexture`，从 weapon 的 `texture."hud texture"` 解析（旧数据没有该字段 = null，走“无 HUD”）。
- `drawWeaponHud` 删除文字/列表/按键提示，只画图片：
  - 当前武器：64×64（`32 * HUD_SCALE`），x 与速度表相同，右边缘 = 速度表右边缘；
  - 下一把武器：`round(64 × 0.3) = 19`×19，右边缘对齐；
  - 顶部：下一把在 `y=12`，当前在 `y=12+19`，所以 **当前右上角 = 下一把右下角**（都贴在同一右边缘）；
  - 纹理按原图（128×128）UV 0..1 缩放到对应尺寸。
- `hud texture` 缺失时该武器不画 HUD（m79roc 目前没有，m808can 有 AP/HE）。
- 仍由 V 切换；切换后当前/下一张图自动换。

**验证**：`./gradlew build` BUILD SUCCESSFUL；服务器加载 50 个配件无错误；**未进游戏实测**（重点：m808can 的 AP/HE 图标切换、右上角两张图右下/右上紧贴、右边缘与速度表对齐）。

---

### 2026-10-22 — 下一把武器 HUD 预览 0.3× → 0.7×

**用户要求**：缩小从 0.3 改为 0.7。

**修改**：
- `nextSize = round(currentSize × 0.7)`：64 → 45px（原来是 19px）。
- 几何不变：下一把在顶部 y=12，当前在 y=12+45=57；两图右边缘对齐，当前右上角仍等于下一把右下角。
- 只改预览大小，武器切换、选中 HUD、服务端同步不变。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：m808can 右上角下一把图标是否明显变大，仍与当前图标右下/右上紧贴）。

---

### 2026-10-22 — 武器 HUD 适配 128×48 标准分辨率

**用户说明**：HUD 图像分辨率改为 **128×48** 标准。

**修改**：
- 当前武器不再按 64×64 正方形拉伸，改为读取 `hud texture` 的**原生尺寸**（现在是 128×48）绘制；
- 下一把武器按当前尺寸的 **0.7×**：128×48 → **90×34**（四舍五入）；
- 几何保持：右边缘对齐速度表右边缘；下一把在 `y=12`，当前在 `y=12+34=46`；当前右上角 = 下一把右下角；
- 图片可以不是正方形，HUD 不再假设 1:1。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：m808can AP/HE 图标是否按 128×48 横向比例显示、不再被拉成方形，下一把 90×34 仍右下/右上紧贴）。

---

### 2026-10-22 — 武器 HUD 整体缩到 0.5

**用户要求**：图太大，两张图都缩小到原来的 0.5。

**修改**：
- 当前武器：128×48 → **64×24**（原生尺寸 × 0.5）；
- 下一把武器：90×34 → **45×17**（当前尺寸 × 0.7，即原来两张都减半）；
- 右边缘仍与速度表对齐；下一把在 `y=12`，当前在 `y=12+17=29`；当前右上角 = 下一把右下角；
- 不做其它布局/数据改动。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：m808can 右上角两张图是否各缩一半、仍紧贴且不超出屏幕）。

---

### 2026-10-22 — 主武器 HUD 下方显示装弹 / 备弹

**需求（用户）**：主武器 HUD 下方显示“当前装弹 / 备弹”；备弹 >9999 或创造模式显示 `INF`；弹链供弹只显示备弹。

**实现**：
- 新增 synced `WEAPON_AMMO`（CompoundTag，slot -> 选中武器的弹匣/备弹/创造/弹链状态）；服务端每 tick 比较后只在变化时同步。
- 服务端 `updateWeaponAmmoState`：
  - `magazine` = 弹匣当前发数（弹链为 -1）；
  - `reserve` = 炮手背包里该武器 `ammo` 物品总数（创造模式不数，显示 INF）；
  - `creative` = `abilities.instabuild`；`belt` = 非弹匣供弹。
- HUD 在当前武器图标**下方**右对齐绘制：
  - 弹匣供弹：`2 / 38`；创造或备弹 >9999：`2 / INF`；
  - 弹链供弹：只显示 `38` / `INF`，不画“/”；
  - 颜色 `0xFFB8E8FF`，带阴影。
- 每把武器独立 `TurretState`，切换后显示对应武器的弹匣/备弹。

**验证**：`./gradlew build` BUILD SUCCESSFUL；服务器加载 50 个配件无错误；**未进游戏实测**（重点：m808can AP/HE 弹匣 2 发、备弹数量、创造 INF、切枪后数字对应；弹链武器只显示一个数）。

---

### 2026-10-22 — `magazine index`：同井武器切换时清空并重新装填

**需求（用户）**：应用 `"magazine index"`；两种武器 index 相同时，切换武器应该重新装填。

**实现**：
- `WeaponDef` 新增 `magazineIndex`；`PackManager` 解析 `"magazine index"`，缺省 **-1**（独立弹匣）。
- `cycleWeapon`：
  - 若旧/新武器都弹匣供弹、且 `magazineIndex >= 0` 且相同：
    - 取新武器对应的 `TurretState`（没有就创建）；
    - `magazine = 0`，`reloadTicks = 新武器.reloadTimeTicks()`，`burstLeft = 0`；
    - 之后由 `updateReload` 按 `reload time` / `reload amount` 从新武器弹药里逐发装填；
  - 否则保持现有行为：每把武器独立弹匣，切换保留余弹。
- m808can AP/HE 都是 `"magazine index": 0`，切换会清空弹匣并开始重新装填；m79roc 没写（-1），火箭/导弹各自保留。
- HUD 的 `当前装弹 / 备弹` 会显示切换后的 0，装填过程中逐发增加。
- 同步了 runtime 的 m808can `magazine index`。

**验证**：`./gradlew build` BUILD SUCCESSFUL；服务器加载 50 个配件、无解析错误；**未进游戏实测**（重点：m808can AP→HE 切换后弹匣变 0 并按 80 tick/发装填；HE→AP 同理；m79 切换不重置）。

---

### 2026-10-22 — 武器 HUD 切换时两张图 0.25 秒交换位置

**需求（用户）**：切换武器时让两个 HUD 图片相互交替位置，时间 0.25 秒。

**实现**：
- 检测本地炮手的选中武器 index 变化；变化时快照旧布局：
  - 旧“当前”图：大图在下方；
  - 旧“下一把”图：小图在上方。
- 0.25 秒 smoothstep 动画：
  - 旧“当前”图从当前位（64×24，`y=当前`）移动到下一把位（45×17，`y=12`，上方）；
  - 旧“下一把”图从下一把位移动到当前位（放大到 64×24，下方）；
  - 右边缘全程对齐，所以两图位置/大小平滑互换；两把武器时动画结束正好等于新布局，无跳变。
- 动画期间隐藏弹药文字，结束后按新选中武器重新显示；`magazine index` 重装逻辑、V 切换、服务端同步不变。
- 只影响 HUD 显示，不改选中/开火数据。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：m808can 按 V 时 AP/HE 两张图是否 0.25 秒上下交换，结束位置无跳变）。

---

### 2026-10-23 — 应用 `keep view`：槽位配件不覆盖父级相机

**需求（用户）**：应用 `"keep view"`；为 true 时不应用配件的视角位置切换。

**实现**：
- `AttachmentDef` 新增 `keepView`；`PackManager` 解析槽位的 `"keep view"`（缺省 false）。
- `buildWeaponMounts`：
  - 顶层槽位 `keep view: true` → 不采用该配件自己的 `view`；
  - 子槽位 `keep view: true` → 该子配件的 `view` 不覆盖父级（位置/开镜/稳定器/遮罩都保持父级）；
  - `muzzle` / `crosshair` 等仍按原规则取配件自己的。
- m808can 的 `"light weapon"` 子槽已有 `"keep view": false`；改成 true 即可让挂载的副武器沿用主炮瞄具。
- 顺带修了 m808can 末尾 `"attachments": {...},` 的**尾逗号**（严格 JSON 会解析失败，导致服务器只加载 49 个配件）；现在恢复 **50**。
- 同步了 runtime 的 m808can。

**验证**：`./gradlew build` BUILD SUCCESSFUL；服务器加载 **3 底盘 / 50 配件**、无解析错误；**未进游戏实测**（重点：把某个副武器槽的 `keep view` 改 true，相机应保持父级主炮位置；改回 false 应切回副武器 view）。

---

### 2026-10-23 — 层级武器合并 + view / index 继承

**需求（用户）**：不覆盖时继承父级视角数据，操控索引也一样；结构为 底盘 → 重型炮塔(index 0) → m808 炮塔(继承 0) → 轻型炮塔(继承 0)，index 0 应有 3 把武器（m808 的 AP/HE + 轻武器 1 把）。

**实现**：
- `WeaponMount.weapons` 改为**各层 weapon 数组按层级拼接**；新增 `WeaponEntry`，每把武器携带贡献层解析后的 view/muzzle/crosshair/traverse。
- `PartAppearance` 保留原始 `view` JSON；`buildWeaponMounts` 沿链深合并：子层 view 覆盖父层同名字段，未写的字段（position/axial/third-person/stabilizer/hide/screen cover…）从父层继承；`keep view` 为 true 时跳过子层 view。
- 选中哪把武器，相机/开镜/稳定器/镜筒遮罩/准心/muzzle/弹道归零/traverse/音效查找都用该 `WeaponEntry`。
- 所有后代武器归入**顶层槽位的控制索引**（子层不写 index = 继承父级，index0 结构下三把都在 index0）；weapon 选择/`magazine index`/弹药 HUD 都按合并后的列表工作。
- 顺带修正 m808can 的 JSON 尾逗号（之前严格解析只加载 49 个配件）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；服务器加载 **3 底盘 / 50 配件**、无解析错误；**未进游戏实测**（重点：m808 index0 按 V 应在 3 把间循环；选轻武器时相机应继承 m808 的 position 但使用自己的 zoom 1.5/遮罩；选回 m808 AP/HE 应回到 m808 的 view）。

**已知限制**：xm250grn 目前没有 `hud texture`，选中轻武器时右上角武器 HUD 不画（补一张 128×48 的 `hud texture` 即可）；HE/missile 仍缺注册弹药物品。

---

### 2026-10-23 — 修复：装 light weapon 顶掉 heavy weapon（两者都消失）

**根因**：设计台的 `designParts()` 用 `app.partType()` 当 parts map 的键。`m808can` 和 `xm250grn` 都在 `attachments/weapon/` 下，`partType` 都是 `"weapon"`，于是先放进去的 m808can 被后选的 xm250 **覆盖**。`PackManager.resolve` 只看到 xm250，而它的 tag `"light weapon"` 找不到父级（m808can 已经不在），最终 heavy 和 light 都被跳过。

**修复**：
- `DesignDeskScreen.designParts()` 改用**槽位 tag**作键（`"heavy weapon": "m808can"`、`"light weapon": "xm250grn"`），同一 partType 的多把武器不再互相覆盖。
- `loadBlueprintDesign()` 改为按 **part id** 匹配 tag，因此新蓝图（tag 键）和旧蓝图/车钥匙（partType 键）都能加载。
- `PackManager.resolve` 本来就支持任意键并在 partType 查不到时按 id 回退，无需改格式版本。
- 文档更新：新蓝图 `parts` 键为槽位 tag，旧 `{partType: id}` 兼容。

**注意**：修复前已经生成/保存的蓝图或车辆，parts map 里 heavy 已经被覆盖掉，无法从旧数据恢复 heavy；需要重新在设计台生成一次。修复后重新装 light weapon 应保留 heavy，index0 仍为 3 把。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重点：设计台同时装 m808can + xm250，预览/生成后两把都在，index0 显示 3 把）。

---

### 2026-10-23 — 应用槽位 `cover` 强制覆盖配件参数

**需求（用户）**：应用 `"cover"` 覆盖配件参数。

**实现**：
- `AttachmentDef` 新增 `coverView` / `coverTraverse`；`PackManager` 解析槽位里的 `"cover"`。
- `cover` 是**最高优先级**层：
  - 直接 view 字段（`hide hand`、`hide inventory`、`zoom distance`、`canzoom`、`position`、`axial`…）与嵌套 `"view"` 里的 `screen cover` / `sound` / `stabilizer` 深合并到所装配件的有效 view；
  - `yawspeed`/`pitchspeed`/`yawlimits`/`pitchlimits` 覆盖有效 traverse；
  - 只覆盖写到的字段，其他继续按父/子继承。
- `buildWeaponMounts` 在 top 槽和每个子槽应用 cover：子槽 cover 只作用于该槽位配件及其子级；顶层 cover 作用于整站。
- m808can 的 `"light weapon"` cover（hide hand/inventory、zoom 1.5、m808 screen cover）现在会覆盖轻武器自己的 HUD/开镜参数；m274 的 `"mini turret"` cover（yaw/pitch speed + limits）会覆盖迷你炮塔 traverse。
- 修了 m808can cover 块里的 JSON 尾逗号（否则整份文件解析失败）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；m808can/m274 JSON 通过解析；服务器数据仍 3 底盘/50 配件；**未进游戏实测**（需要在已运行的客户端重启后测试：切到轻武器应隐藏手/物品栏、用 m808 遮罩、zoom 1.5；m274 迷你炮塔转速/角度应被 cover 限制）。

---

### 2026-10-23 — 炮弹不再被自身/发射载具碰炸

**需求（用户）**：炮弹引信不应该被自己碰炸；炮弹应该穿过发射它的载具与成员。

**根因**：`LargeCaliberBulletEntity` 依赖原版 `Projectile` 的 `leftOwner` 宽限期。炮弹从炮口生成后经常已经离开载具的 vanilla AABB，`leftOwner` 立刻变 true；之后沿车体/炮塔 OBB 飞行时会被 `sweptHit` 判定命中自己的载具，或者引信把炮弹自己/乘员当成目标。

**修复**：
- 新增 `canHitEntity` 覆写：`target != this && super.canHitEntity(target) && !isFriendly(target)`，**永久**排除炮弹自身、发射载具和载具成员，不再依赖 `leftOwner`。
- `isFriendly` 增加 `firingVehicleId`（spawn 时记录的发射载具 UUID），即使炮手之后下车也仍然排除该载具及成员；同时保留 owner 的 root vehicle 兜底。
- `onHitEntity` 开头再加一道 self/friendly 保护，防止任何路径误触发引信。
- `explosion` 的 `shouldDamageEntity` 继续走同一个 `isFriendly`，所以近距离爆炸不会伤到发射载具/乘员。
- 车辆 OBB 的 `sweptHit` 查询本来就用 `canHitEntity` 过滤，因此车体 OBB 也会被穿过。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（需要重启客户端；重点：贴脸/沿车体开炮不再自爆，炮弹穿过自己的车和乘员，命中其它载具/方块才引爆）。

---

### 2026-10-23 — 准心热量条使用 `hud/heat/crosshair_heat0..24`

**需求（用户）**：使用 `assets/haloomnimotive/textures/hud/heat` 的贴图，在屏幕准心位置表示武器过热量；0 = 热量 0，24 = 热量 100%。

**实现**：
- 在固定准心位置（屏幕中心；开镜时跟随 scope marker）叠加 `crosshair_heatN.png`，尺寸 24×24，居中于准心。
- 帧号 `round(clamp(heatFraction,0..1) * 24)`，0..24；热量来自同步的 `VehicleWheelEntity.turretHeatFraction()`。
- 所有 25 张帧在 HUD 预加载阶段注册，避免首次出现紫黑缺失贴图。
- 热量条画在中心点/准心下方（贴图本身是底部条），中心点仍保留在最上层。
- 移除了 `GunnerCrosshair` 之前用 shader 把投射准心染红的逻辑，避免和热量条重复表达热量。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（需重启客户端；重点：连续开火时热量条 0→24 逐帧填满，冷却时逐帧回落，0% 时无热量条）。

**后续修正（用户反馈）**：保留投射准心的热量变红 tint；现在热量条与准心白→红同时生效。

---

### 2026-10-23 — 过热冷却期间热量条覆盖为红色

**需求（用户）**：当武器被过热冷却时，将过热条颜色覆盖为红色。

**实现**：
- `VehicleWheelEntity` 新增同步的 `TURRET_OVERHEATED`：从热量到 cap 锁存过热开始为 true，一直保持到热量冷却回 0 才清除。
- `turretOverheated()` 供客户端 HUD 读取。
- 准心热量条在绘制完当前帧后，如果 `turretOverheated()`：
  - 按当前帧宽度覆盖底部 6px 热量条区域为红色（`0xFFFF0000`）；
  - 冷却过程中帧数下降，红色条同步缩短；
  - 非过热时仍使用原始蓝/红帧渐变。
- 准心本身的“白→红”tint 保留；现在过热冷却时准心和热量条都是红色。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（需重启客户端；重点：打满热量后停火，热量条应整段变红并随冷却缩短，冷却到 0 后恢复蓝色）。

**修正（用户反馈）**：过热红色不再用不透明矩形覆盖，而是为 0..24 每帧生成 `crosshair_heatN_red.png`：只把原贴图 alpha>0 的像素改成 `#B02424`，alpha 原样保留；过热冷却期间直接绘制红色帧，普通状态绘制原帧。渲染 alpha 仍为 128/256。

---

### 2026-10-23 — 武器连射加速 `rpm start` / `rpm per shot` / `rpm cooldown`

**需求（用户）**：存在这些字段时，连射初始射速为 `rpm start`，每开一枪增加 `rpm per shot` 直到 `rpm`，并像过热一样每 tick 下降 `rpm cooldown`。

**实现**：
- `WeaponDef` 新增 `rpmStart`（缺省 -1）、`rpmPerShot`（0）、`rpmCooldown`（0）；`PackManager` 解析。
- `TurretState` 新增 `spinRpm`：新武器从 `rpm start` 开始；没有这些字段时固定 `rpm`。
- 每次成功开火：`spinRpm = min(rpm, spinRpm + rpm per shot)`，下一发间隔用 `1200 / spinRpm`。
- **停火/过热**（不处于连射状态）时每 tick：`spinRpm = max(rpm start, spinRpm - rpm cooldown)`；开火期间不再额外扣，避免 `rpm per shot` 被每 tick 冷却抵消导致无法加速。
- 所有 `TurretState`（包括未选中/无人炮塔）都会冷却。
- m41hmg 数据 `rpm 600 / start 300 / per shot 60 / cooldown 20` 已同步到 runtime。

**验证**：`./gradlew build` BUILD SUCCESSFUL；服务器加载 50 配件无解析错误；**未进游戏实测**（重点：按住连射应从 ~300 rpm 逐发升到 600，松扳机后逐步回落；切走再切回保留当前 spin）。

**修正（用户反馈）**：`spinRpm` 达到 `rpm` 后锁存 `spinMaxed`；只要连射会话还在（扳机按住、automatic 的射击间隔中、rapid 的剩余 burst），`decaySpin` 直接返回，不再扣 `rpm cooldown`。只有松扳机、过热、弹匣/弹链打空、切武器等导致 `firingThisTick=false` 后，才解除锁存并每 tick 回落到 `rpm start`。

---

### 2026-10-23 — `"magazine type": "ammo rack"` 未选中/无人时静默自装填

**需求（用户）**：ammo rack 武器没被选中或无人操控时也应该自己静默装填；切换同种 `magazine index` 时仍应重新装填。

**实现**：
- `WeaponDef.ammoRack()` 识别 `magazine type: "ammo rack"`（大小写不敏感）。
- `updateWeapons` 每 tick 先遍历所有 `TurretState`：凡是 ammo rack，无论是否选中、是否有人，都调用 `updateReload`；不再依赖炮手/背包。
- ammo rack 自装填**不消耗背包弹药**（内部弹匣架），HUD 备弹显示 `INF`；其它弹匣类型仍走炮手背包，无人时暂停。
- 选中 ammo rack 时跳过 `updateWeaponSlot` 里的重复 reload，避免一 tick 装两次。
- `cycleWeapon` 的同 `magazine index` 逻辑保持：切换时把新武器状态清空、`reloadTicks = reload time`，下一 tick 由后台自装填开始计时；不同 index 的武器保留后台装好的余弹。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重启客户端后重点：AP/HE 切换仍是空弹匣重装；把 m808 切到轻武器/下车，m808 的 ammo rack 应继续静默装满；HUD 备弹显示 INF）。

---

### 2026-10-23 — 修复引擎声音消失（误加 SynchedEntityData accessor）

**症状（用户）**：引擎声音没有了。

**根因**：上一轮为过热条新增了 `TURRET_OVERHEATED` 的 `SynchedEntityData` accessor。`VehicleWheelEntity` 顶部有明确警告：这个类的同步数据数量已经贴着上限，再加一个会在实体构造时抛 `IllegalStateException`，实体/依赖它的客户端逻辑（包括引擎声音）全部失效。

**修复**：
- 删除 `TURRET_OVERHEATED` accessor 和 `builder.define`。
- 把过热锁存状态编码进已有的 `TURRET_HEAT` 符号：
  - `>=0`：普通热量；
  - `<0`：过热冷却中，绝对值仍是 0..1 热度。
- `turretHeatFraction()` 返回 `abs`；`turretOverheated()` 读符号。
- 没有再新增任何同步字段。

**验证**：`./gradlew build` BUILD SUCCESSFUL；需要重启客户端。引擎声音应恢复；过热条红色逻辑保持不变。

**真正根因（引擎声音仍无）**：设计台把 `parts` map 改成按**槽位 tag** 存后，`ResolvedVehicle.equippedParts()` 的键也变成 tag；`VehicleWheelEntity` 仍写死 `equippedParts().get("engine")`，找不到引擎 → `engineSound = null`，引擎声音系统直接跳过该车。轮胎音效的 `get("wheel")` 同样失效。

**修复**：引擎/轮胎音效改为遍历 `equippedParts().values()`，按 `partType`（`"engine"` / `"wheel"`）识别，兼容新 tag 键与旧 partType 键。

---

### 2026-10-23 — 单武器载具也显示武器 HUD 图标

**需求（用户）**：所有载具都应该显示武器图标，尽管只有一个武器。

**实现**：
- `drawWeaponHud` 不再因为 `mount.weapons().size() <= 1` 直接返回；单武器也绘制当前武器的 `hud texture`、弹量和热量 HUD。
- 单武器时 `hasNext=false`：不画“下一把武器”小图，当前图标直接贴速度表右上角；双/多武器仍保留上方预览和 0.25 秒交换动画。
- `V` 切换逻辑仍然只对多武器生效。

---

### 2026-10-26 — 车体倾斜参与炮塔俯仰/世界朝向

**需求（用户）**：载具的倾斜对炮塔的俯仰角应该有影响。

**实现**：
- 炮塔角度仍是**车体局部**的 yaw/pitch；新增世界↔车体局部的倾斜变换：
  - `worldToChassisLocalDir`：世界目标方向 → 去掉车体 yaw → 反向 pitch/roll；
  - `chassisLocalToWorldDir`：局部 yaw/pitch → 车体 pitch/roll → 车体 yaw。
- `updateTurretState` 先把瞄准世界方向转到车体局部得到目标 yaw/pitch，因此上坡/下坡/侧倾时炮塔会改变**局部俯仰/回转**来保持世界瞄准。
- 稳定器新增俯仰保持：车体俯仰变化时 `state.pitch` 立即加上车体 pitch delta，和原有 yaw 稳定器一致；非稳定器则按 `pitchspeed` 追随补偿目标。
- `turretAimDir`（服务端开火/弹道）与 `SeatCameraAnchor.turretAimDirection`（客户端准心/投射）都应用车体 pitch/roll，保证炮管视觉、准心和实际弹道一致。
- 无瞄准包时的枪口 fallback 也补上车体倾斜。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重启客户端后重点：上/下坡时炮塔局部俯仰应变化，准心/弹道仍落在目标；稳定器开关下俯仰补偿速度不同）。

---

### 2026-10-26 — 座位 `yaw min` / `yaw max` 改为相对车头

**问题（用户）**：m12 后排 `"yaw min":90, "yaw max":-90` 没有正确实现。

**根因**：`SeatDef.clampYaw` / `allowsYaw` 把配置的 yaw 当成**世界 yaw** 直接比较。这样后排的“后半圈”是固定世界方向，车一转向就不对了。

**修复**：
- 文档语义明确为**相对车头**：0 = 正前，180 = 正后。
- `VehicleWheelEntity.clampRiderYaw` 先算 `relative = wrap(yaw - vehicleYaw)`，用 `SeatDef.clampYaw(relative)` 夹紧，再加回 `vehicleYaw`。
- 客户端（乘客视角）和服务端 `clampRiderYaws` 都走这条路径，因此座位弧随车体旋转。
- `90..-90` 现在表示相对车头的**后半圈**，车怎么转都只允许看车尾方向。

---

### 2026-10-26 — 移除 OBB `bone` 后自动推断关节

**需求（用户）**：移除了 obb 字段中的 `bone`，OBB 的旋转应该自动适配。

**实现**：
- 新增 `inferObbJoint(part)`：
  - 配件自身有 `weapon` → `"barrel"`（炮塔 yaw + 炮管 pitch）；
  - 配件自身有子槽 `attachments`（炮塔底座/挂载）→ `"turret"`（炮塔 yaw）；
  - 静态配件/轮胎 → 无关节，只随车体。
- 配件自身 OBB、子配件 OBB 都使用自动推断；显式 `bone` 仍然优先。
- 底盘槽位 OBB 也按该槽位装配的配件自动推断（顶层车体 OBB 固定随车体）。
- `barrel` 关节的俯仰骨查找增加“直接子骨名包含 barrel”的兜底，修复 `m808_cannon` 的 `axial_barrel` 被漏掉、只降级成 yaw 的问题。
- 文档同步：`ObbDef`、`m12datasample.md` 的 OBB 关节说明。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重启后可用 F3+B 看炮塔/炮管 OBB 是否随 yaw/pitch 旋转，轮胎 OBB 仍只随车体）。

---

### 2026-10-26 — 修复嵌套子配件（xm250）OBB 锚点

**问题**：m808 上 xm250 的 OBB 位置不对。

**根因**：`addChildObbs` 对子配件用 `boneAnchors(parent, ...)`，而 `boneAnchors` 读的是**底盘模型**的骨。xm250 的绑定骨 `axial_barrel` 实际在**父配件 m808can 的模型**里，底盘模型没有它 → 锚点退化为 0 / 只加了父炮管的根偏移，导致箱子跑到车体原点附近。

**修复**：
- 新增递归 `partBindingAnchor`：顶层配件读底盘骨；子配件读**父配件模型**里该槽位的绑定骨，并沿父链累加。
- 新增 `stationAnchor`：子武器的 yaw 绕**顶层炮塔环**旋转（不是绕自己父级的炮管枢轴）。
- 子配件自己的 barrel pitch 轴心 = 子绑定锚点 + 子模型内部 barrel 骨偏移。
- `partBoneOffset` 支持任意骨名（如 `axial_barrel`），模型单位按 `model scale` 折算并镜像 x/z。
- 文档补充嵌套父链锚点说明。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重启后 F3+B：xm250 的小 OBB 应落在 m808can 的 `axial_barrel` 位置，随炮塔 yaw + 炮管 pitch 旋转，而不是车体原点）。

**修正（用户反馈：不要改数值，找错位原因）**：回退了 xm250 OBB 的临时 position 偏移。实际根因是 `findParentKey` 对重复子槽标签“先匹配先赢”：m808 同时装有 `m808can` 和 `mini_turret` 时，两者都提供 `light weapon` 子槽，xm250 可能被挂到顶层的 `mini_turret`，OBB 自然完全在另一个位置。现在改为选择**层级最深**的父级（`attachmentDepth`），即嵌套在 m808can 上的 light weapon，而不是顶层 mini turret；xm250 的 OBB 因此回到 m808can 的 `axial_barrel` 链上。

**进一步修复（用户：axial_barrel 在 OBB 的右后下方，未装 mini）**：上一轮父级歧义不适用。实际剩余原因是**单位换算不一致**：`VehiclePartLayer.renderChild` 把配件模型内部的骨偏移按 **1/16 格/单位** 放到 pose 上，而 OBB 的 `partBoneOffset` / barrel pivot 却用了底盘 `modelScale`（5/68）。xm250 的 `axial_barrel` 越在模型深处，偏差越大。已把**配件自身的骨偏移**统一改为 `/16`（底盘顶层骨仍用 `modelScale`），xm250 的 OBB 应向 `axial_barrel` 的实际渲染位置靠拢（后/下）。数据 position 仍为 `[0,0,0]`。

---

### 2026-10-26 — xm250 OBB 仍错位：锚点换算的三个根因（x 多翻一次 / 用错缩放 / 俯仰轴心错一层）

**问题（用户）**：上一轮把子配件骨偏移改成 `/16` 后，xm250 的 OBB 与 `axial_barrel` 仍不重合。

**根因（逐条复核 GeckoLib 4.8.1 源码 + 渲染链，不靠调数值）**：

1. **x 多翻了一次**。GeckoLib 烘焙模型时把**每个 pivot 与 cube 的 x 取反**
   （`BakedModelFactory.constructBone` 的 `-pivot.x`、`constructCube` 的 `-(origin.x + size.x)`），
   画骨时又按 `pivot/16` 平移；实体渲染器再套 `Ry(180 − yaw)`。**两次 x 取反互相抵消**，所以
   模型 → 车体局部的正确换算是
   `local = (+pivot.x/16, +pivot.y/16, −pivot.z/16)`（只有 z 带 180° yaw 的负号）。
   旧代码把 x 又翻了一次（`-x`），凡偏离中线的骨都镜像：轮胎、居中炮塔左右对称所以看不出来，
   而 `axial_barrel` 在 x = −14.246 单位处 → 箱子落到炮管另一侧，偏 1.78 格。这也是用户看到
   “骨在箱的右边”的原因（本地 +x = 车体左侧）。
2. **底盘骨锚点用了 `modelScale`**。1 模型单位 = **1/16 格**（GeckoLib 的平移就是 `/16`），
   `modelScale`(5/68) 是轮位/物理的调参系数，与渲染无关。两条独立证据：
   · 配件 geo 是按底盘 geo 原位建模的（m808_turret 的几何在根骨下方 3.2 单位，正好搭在车体环上），
     只有 `/16` 才贴齐；用 5/68 会整体抬高 0.43 格且与车体产生缝。
   · 包里自写的车体 OBB（m808 `[3,2.5,8]`、m12 `[3,2.5,5]`）只有按 `/16` 才与画出来的车壳吻合
     （m808 车壳 /16 实测 3.33×2.38×8.72）。
3. **骨位置不该累加父链**。GeckoLib 的 pivot 是**模型空间绝对坐标**，静止时每根骨都是
   `T(P)·R·T(−P)`，父链平移互相抵消 → 骨在静止时的位置**就是它自己的 pivot**。旧代码累加父链，
   会把 m808 的 `wheelL0`（父 `wheelsL`/`TrackL`）算到车外 6 格。
4. **俯仰轴心取错了一层**。`VehiclePartLayer.renderChild` 的 pitch 只加**一次**，加在
   “炮塔 → 第一层子配件”这一步的骨上（平移到该骨后 `Rx`），整棵子树都绕它转。所以 m808can 绕
   **自己**的绑定骨（m808_turret 的 `barrel`），而 xm250 绕**父配件 m808can 的**绑定骨，不是绕自己
   模型里的 `axial_barrel`。旧代码让 xm250 绕自己的 `axial_barrel` 转 → 俯仰时箱子不动、标记骨抬起
   （仰角 −10° 时差 0.35 格）。

**实现**：
- 新增 `PackManager.modelUnitsToLocal(x, y, z)`：`(x/16, y/16, −z/16)`，注释写清两次 x 取反的来历。
- `boneAnchors` / `partBoneOffset` / `resolvePartObb` / `addTopLevelObbs` / `addChildObbs` 全部改走它。
- `parseBonePivots` 只返回**自身** pivot，删除 `accumulatePivot`。
- 新增 `pitchAncestorKey`：取“炮塔下第一层”的绑定骨作为子配件 OBB 的俯仰轴心（第一层取自己）。
- 文档同步：`m12datasample.md` 的 OBB 坐标系段（`+x = 左`、`/16`、不累加、俯仰轴心层级、新算例）。

**数值核对**（临时脚本 `build/obbframe-check.py`，已删）：用 GeckoLib 的烘焙+PoseStack 链独立复算
`axial_barrel` 标记的**渲染位置**，与新 OBB 在 yaw/pitch = (0,0)、(0,−10)、(30,0)、(30,−5)、
(−60,12)、(180,0) 六组下**逐位相等（误差 0.0000）**。

- 新锚点 = (−0.8904, 3.5098, −0.5652)；上一版 = (+0.8904, 3.9441, −1.0161)；
  差 = (−1.7807, −0.4343, +0.4508) —— 与用户“骨在箱的右/下”的描述吻合。
- 数据 `position` 仍是 `[0,0,0]`，一个数值都没改。

**预期副作用（同向修正）**：所有骨锚定 OBB 一起归位——轮胎 OBB 从外扩 17.6% 处回到轮毂，
炮塔 OBB 降 0.43 格、前移 0.45 格。`SeatCameraAnchor.mountLocal`（炮手相机原点）仍用 `modelScale`，
那是 `view` 数据调参用的另一套约定，**未改动**，避免挪动已调好的视角。

**验证**：`./gradlew build`；**未进游戏实测**（重启后 F3+B：xm250 的小框应贴在 `axial_barrel`
标记上，并随炮塔 yaw 与炮管 pitch 一起动）。

---

### 2026-10-26 — 实现槽位 `cover.attachments`（给所装配件额外开子槽）

**问题（用户）**：m808 的 `"extra seats"` 槽位里写了
`"cover": { "attachments": { "light weapon": { "bone": "turret2_weapon", "keep view": true, "cover": {...} } } }`，
想让装座位架时额外露出一个轻武器槽（绑到**底盘骨** `turret2_weapon`，即迷你炮塔的武器骨），但「似乎没实现」。

**根因**：`cover` 之前只解析 `view` 字段和 traverse 字段（`parseCoverView` / `parseTurretTraverse`），
`cover.attachments` **整段被忽略**；而子槽标签只能来自配件自己的 `attachments`，`extra_seats`
配件本身没有任何子槽 → 那个 `light weapon` 永远没有父级，`resolve` 直接判为「no parent slot」。

**实现**：
- `AttachmentDef` 新增分量 `coverAttachments`（`cover.attachments` 的解析结果，永不 null）。
  `parseAttachmentCatalog` 里用**同一个解析器**递归解析它，所以槽位与配件的子槽写法绝不会分叉。
- 新增 `PackManager.childCatalog(part, base)`：配件**实际生效**的子槽目录 =
  配件自己的 `attachments` + 它的**底盘槽位** `cover.attachments`（同名标签由 cover **覆盖**）。
  只在**底盘槽位**生效（子槽里写 cover.attachments 不注入）。
- 所有判断子槽的地方改走 `childCatalog`：`findParentKey` / `attachmentDepth` / `defForKey` /
  `buildWeaponMounts` / `inferObbJoint`，设计台（`DesignDeskScreen`）的两处也改用它，
  所以「extra seats」行下面会真的出现「light weapon」子行。
- **底盘骨回落**：`partBoneOffset` 改为可返回 `null`（父配件模型里没有该骨），
  `partBindingAnchor` 此时再到**底盘模型**里找同一骨名（新增 `chassisBoneAnchor`），
  命中则作为**绝对锚点**（与顶层配件一致）。所以 `turret2_weapon`（在 m808.geo.json 里，
  不在座位架模型里）能正确解析：锚点 = (−0.5918, 2.2189, 1.5258)，
  yaw 绕本站挂点骨 `turret2`、pitch 绕 `turret2_weapon`。
- **同名子标签的优先级**（`findParentKey`）：cover 注入的槽位**压过**配件自写的子槽
  （底盘作者明确指定了这个标签在本车上的落点，否则 cover 就是死数据）；同类之间仍取**层级最深**的
  那一个。m808 的实测含义：装了「extra seats」时，唯一那把 `light weapon` 落在
  `turret2_weapon`（迷你炮塔位），而不是 m808can 的 `axial_barrel`（同轴位）；不装座位架就回到同轴位。
- `keep view` / `cover` 的 traverse 本来就由 `buildWeaponMounts` 逐层合并，子槽这条天然生效
  （yawspeed/pitchspeed 180、yawlimits ±120、pitchlimits −15..60 会覆盖武器自带值）。

**文档**：`docs/attachmentsdatasample.md` 的 `cover` 段补 `attachments` 键、底盘骨回落规则、优先级。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重启后：设计台「extra seats」
下面应出现「light weapon」子行；装上后按 V 应能选中那把轻武器，准心/开火使用站位的 traverse，
F3+B 看小框应落在迷你炮塔的武器骨上，且随 yaw/pitch 摆动）。

**补充（同一轮）：同 `index` 的多条武器站合并**
- `cover.attachments` 注入的武器挂在一个**独立的底盘槽位**上（m808 的 "extra seats"），
  而它和后炮塔都写 `index: 0`。原来的 `buildWeaponMounts` 是「一个顶层槽位一条站」，
  于是同一 index 会有两条站：`weaponMountForSlot` 只返回第一条（V/HUD 只看到主炮的 AP/HE），
  但 `updateWeapons` 会遍历**所有**站并各自响应同一个扳机 → 轻武器会跟着主炮一起开火。
- 现在 `buildWeaponMounts` 按 `slotIndex` 合并：`WeaponMount` 新增 `mountKeys`（这条站要瞄准的
  全部部件键，第一个仍是 `mountKey`），武器/条目按顺序拼接，`mount`/相机/traverse 取第一条；
  每把武器仍带着自己那层的 `WeaponEntry`（view/muzzle/crosshair/traverse），
  所以 V 切到轻武器时，转速/限位/瞄具都用 `extra seats` 那条 cover 里写的值。
- `VehicleWheelEntity.getWeaponMountForKey` 改用 `mount.isMountKey(key)`，
  渲染层仍能对每个挂载部件施加俯仰/回转并嵌套它的子级。
- 效果：m808 装了座位架时，index 0 的武器列表 = AP / HE / 轻武器（共 3 把），与
  `docs/GUIDE.md` 里写的聚合语义一致；不装座位架就回到 2 把。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未进游戏实测**（重启后：V 应在 AP/HE/轻武器间循环；
切到轻武器时回转/俯仰限位变成 ±120 / −15..60、转速 180；扳机只打当前那一把）。

**修正（同日）：`cover.attachments` 还必须能「压过」同名底盘槽位**
- 用户的 m808 数据里**同时**有：一级槽位 `"light weapon"`（`bone: turret2`, `index: 1`）和
  `"extra seats"` 的 `cover.attachments.light weapon`（`bone: turret2_weapon`）。
  只做「注入到所装配件的子槽」的话，xm250 这个标签先被**一级槽位**吃掉（`topKeys` 判定在任何
  子级匹配之前），cover 依旧不生效——服务端临时调试解析确认：当时 xm250 的 OBB 落在 `turret2`
  锚点 `(-0.5859, 2.2031, 1.1016)`，且作为独立站 `index=1` 存在。
- 现规则：被 cover 点名的标签，在覆盖它的那个槽位**有装配件时**会被**遮蔽（shadow）**——
  不再按一级槽位分类，改挂到覆盖槽位下，用 cover 里那份定义。覆盖槽位一空出来，
  标签立刻回到一级槽位。这样同一把武器可以有「两个备选落点」，由装配关系决定用哪个。
- `defForKey` 相应改为**先查父配件的（生效）子目录、再退回底盘槽位**，
  否则子级会拿到一级槽位那份（bone = turret2）而不是 cover 那份（bone = turret2_weapon）。

**服务端实测（临时调试解析，日志摘录；调试代码已删）**：
装入 heavy turret=m808_turret / heavy weapon=m808can / extra seats=extra_seats / light weapon=xm250grn 后：
```
equipped: [heavy turret, heavy weapon, extra seats, light weapon]
obb  c=(0.0000, 1.2500, -1.0000) s=(3.0, 2.5, 8.0)   (底盘壳)
obb  c=(0.0000, 2.9609, -2.5547) s=(2.0, 1.5, 3.0)   turretPivot=(0, 2.4609, -2.5547)      (m808_turret 箱)
obb  c=(0.0000, 3.7031,  0.9219) s=(1.0, 1.0, 6.5)   turretPivot=(0,2.4609,-2.5547) barrelPivot=(0,3.7031,-2.5781)  (m808can 箱)
obb  c=(-1.0000, 2.0000, 1.0000) s=(1.0, 1.0, 1.0)   turretPivot=(-0.5859, 2.2031, 1.1016)  (extra seats 槽位箱)
obb  c=(-0.5918, 2.2189, 1.5258) s=(0.5, 0.25, 0.5)  turretPivot=(-0.5859,2.2031,1.1016) barrelPivot=(-0.5918,2.2189,1.5258)  (xm250 → turret2_weapon ✓)
station index=0 mountKeys=[heavy turret, extra seats] weapons=[m808can, m808can, xm250grn]
  entry m808can   traverse=yaw 40/pitch 20, yaw[-180,180], elev[-15,60]
  entry m808can   traverse=yaw 40/pitch 20, yaw[-180,180], elev[-15,60]
  entry xm250grn  traverse=yaw 180/pitch 180, yaw[-120,120], elev[-15,60]   ← cover 生效 ✓
```
即：xm250 的箱子落在 `turret2_weapon`（yaw 绕 `turret2`、pitch 绕 `turret2_weapon`），
武器并入 index 0 一条站（AP / HE / 轻武器共 3 把），轻武器自带 cover 的转速与限位。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 启动日志 `Content packs loaded: 3 bases,
50 attachment files` 无解析错误；上述解析结果来自服务端临时调试日志（**未进游戏实测**：
重启客户端后看设计台「extra seats」下的「light weapon」行、V 循环 3 把、以及 F3+B 框的位置）。

---

### 2026-10-26 — 槽位/配件 `use tag`（同一配件标签可填多个槽位）

**需求（用户）**：新增 `use tag`——它存在时，配件使用的 tag 由原本的改成它给的值。

**数据现状**：m808 的 `"extra seats"` 用 `cover.attachments` 开的是一级 `light weapon`（`bone: turret2`,
`index: 1`）**同名的**槽位，导致两者互相遮蔽、只能装一把。用户于是把座位架那个槽改名成
`"light weapon1"` 并写 `"use tag": "light weapon"`——槽位名独立、但接受 `light weapon` 配件。

**实现（两个方向都支持，匹配规则统一为 `槽位.useTag == 配件.tag`）**：
- `AttachmentDef` 新增 `useTag` 分量：槽位**接受的配件标签**，缺省 = 槽位自己的名字（catalog 键）；
  `accepts(partTag)` 只比这个值，不比槽位名。`parseAttachmentCatalog` 读槽位里的 `"use tag"`。
- 配件侧：`parseAttachmentFile` 读配件里的 `"use tag"` 覆盖其 `tag`（用户描述的字面语义）。
- 匹配改成分层判定（`findParentKey` 打分）：
  1. **设计键 == 槽位名**（蓝图按槽位名存 `parts`，这是作者的显式落点，最高）；
  2. 底盘 `cover.attachments` 开出来的槽位 压过 配件自写的子槽；
  3. 否则层级最深者（沿用旧规则，避免挂错站导致 OBB 落点错）。
- `resolve` 的一级/子级分类也按「键名优先」：键是底盘槽位名且接受该配件 → 一级；键是某个已装部件的
  子槽名且接受该配件 → 子级；否则退回旧的「按配件 tag 判断」。
- `defForKey` / `attachmentDepth` / `isCoverInjected` / `buildWeaponMounts` 的槽位定义查询全部走
  `acceptingSlot(目录, 配件tag, 键名)`；`chassisSlotFor(key, app, base)` 统一「按键名、再按 tag」。
- 设计台：行名是**槽位名**，可选配件按该槽位的 `useTag` 查（新增 `acceptedTag(rowTag)`），
  `selectedPart` 改为按 id 查（避免 `useTag` ↔ `attachmentDef` 互相递归）。

**服务端实测（临时调试解析，日志摘录；调试代码已删）**，三套设计对比：
```
A: {heavy turret, heavy weapon, extra seats, light weapon1=xm250grn}
   part key='light weapon1' tag='light weapon'
   xm250 OBB c=(-0.5918, 2.2189, 1.5258) turretPivot=turret2 barrelPivot=turret2_weapon   ← 座位架上的武器骨
   station index=0 mountKeys=[heavy turret, extra seats] weapons=[m808can, m808can, xm250grn]
B: {heavy turret, heavy weapon, light weapon=xm250grn}   （不装座位架）
   xm250 OBB c=(-0.5859, 2.2031, 1.1016) turretPivot=turret2 barrelPivot=null
   station index=0 weapons=[m808can, m808can]; station index=1 mountKeys=[light weapon] weapons=[xm250grn]
C: 两者都装
   xm250 出现两次：座位架那个在 turret2_weapon（并入 index 0，共 3 把），
   一级槽那个在 turret2（独立 index 1，1 把）
```
即同一个 `light weapon` 配件标签可以**同时**填两个槽位，各自有独立的 bone/index。

**注意**：B 的箱子落在底盘 `turret2`（一级槽位自己写的 bone）——想让它也在武器骨上，把该槽位的
`bone` 改成 `turret2_weapon`；另外 m808 只有 `turret index: 0` 的座位，index 1 的站目前无人可操作
（这是数据侧的槽位号选择，不是新限制）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 包加载无错；解析结果来自服务端临时调试日志。

---

### 2026-10-26 — 武器站改为「一个挂载一条站」+ 各站独立瞄准（修 light weapon1 被主炮拖着转）

**问题（用户）**：`light weapon1`（座位架上的轻武器）必须和主炮那条 `light weapon` **完全独立**——
不联动主炮炮塔，有自己的 OBB / 声音 / 模型。上一轮我把同 `index` 的多个挂载**合并成一条站**，
结果选中轻武器时主炮也被它的 ±120° / 180°/s 拖着转（反过来也一样），这正好是"联动"。

**修正**：
1. **撤掉按 `index` 合并**：`buildWeaponMounts` 恢复「一个顶层挂载 = 一条站」。`index` 就是"谁操作"，
   不同挂载必须给不同 `index`（撞了就 warn 一次：两条站抢同一个炮手）。
2. **每个站独立瞄准**。车辆只有一份同步的炮塔角（`TURRET_YAW`/`BARREL_PITCH`/`TURRET_FIRING`/
   `TURRET_HEAT`），它只描述**当前被驱动的那条站**。为此：
   - 服务端在 `updateTurretState` 末尾把"驱动中的站号"发布到**已有的** `WEAPON_SELECTION`
     CompoundTag（保留键 `"aim"`）——本类**不允许**再加 `SynchedEntityData` 访问器。
   - 客户端按站缓存角度（`stationAimCache`）：被驱动的站用插值后的同步值，其它站用自己上次
     被驱动时的角度（从未驱动 = 0 = 中立）。
   - 新增 `getTurretYaw(int stationIndex, float partial)` / `getBarrelPitch(...)` / `isTurretFiring(int)`，
     渲染层（`VehiclePartLayer`，含 `renderChild`）和 F3+B 都改用它。
3. **OBB 也按站取角**：`ResolvedObb` 新增 `stationIndex`（-1 = 无关节）；`addTopLevelObbs` 用槽位自己的
   `index`，`addChildObbs` 用**最顶层祖先**的槽位号（新增 `stationSlotIndex`）。
   `buildObbs`（服务端用 `turretAims`，客户端用缓存）与 F3+B 渲染都按 `def.stationIndex()` 取角。
4. **模型也能落在底盘骨上**：`AttachmentBinding` 新增 `chassisBoneOffset`——当子槽的骨不在父配件模型里、
   而是底盘骨（`cover.attachments` 的 `turret2_weapon`）时，resolve 会把「父挂点 → 该骨」的车体局部
   偏移塞进 binding，`VehiclePartLayer.renderChild` 用它平移（车体局部 → 烘焙帧按 x/z 取反、y 不变，
   与既有的 pivot 平移同一条规则）。于是给它配模型的配件也能画在正确位置。
5. 声音/热量/装填/选择本来就是按站号（`turretStates`、`WEAPON_SELECTION`、`WEAPON_AMMO`）分开的，
   撤掉合并后天然独立（各站各自的 `traverse`、`view`、`sound`）。

**服务端实测（临时调试解析，日志摘录；调试代码已删）**：
```
design: heavy turret=m808_turret, heavy weapon=m808can, extra seats=extra_seats,
        light weapon1=xm250grn, light weapon=xm250grn（后者落到 m808can 的同轴槽）
station index=0 mountKeys=[heavy turret] weapons=[m808can, m808can, xm250grn]   ← 主炮站（含同轴）
station index=1 mountKeys=[extra seats]  weapons=[xm250grn]                     ← 座位架站，独立
obb ... station=0 turretPivot=(0,2.4609,-2.5547) barrelPivot=(0,3.7031,-2.5781)  （同轴那把）
obb ... station=1 turretPivot=(-0.5859,2.2031,1.1016) barrelPivot=(-0.5918,2.2189,1.5258)（turret2 → turret2_weapon）
chassis-offset binding 'light weapon1' = (-0.0059, 0.0158, 0.4242)              ← 渲染用底盘骨偏移
```
没有 "two mounts share slot index" 告警 → 两条站各占 index 0 / 1。

**仍然限制（既有设计，非本次引入）**：同一时刻只有**一个炮手的站**被驱动（`updateTurretState` 里
"one gunner drives the synced turret visual for now (multiple turrets later)"）。所以：
驾驶员 + 迷你炮塔炮手**同时**在车上时，只有先遍历到的那条站会被瞄准；单人在某个站上操作时，
该站完全正常。要支持两门同时各自瞄准，需要把 `updateTurretState` 改成逐站循环 + 把每站的
yaw/pitch/firing/heat 一起塞进 CompoundTag（同样不新增访问器），属于下一轮工作。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 启动无错（`Content packs loaded: 3 bases,
50 attachment files`）。**未进游戏实测**。

---

### 2026-10-26 — 多炮塔同时各自瞄准（解除"只有一条站被驱动"的限制）

**需求（用户）**：让两门同时各瞄各的（m808 主炮 + 座位架上的 light weapon1）。

**原状态**：`updateTurretState` 里写死 `break; // one gunner drives the synced turret visual for now
(multiple turrets later)` —— 只把**第一个被 manned 的站**的 yaw/pitch/firing/heat 写进四个同步访问器，
其它站渲染时只能借这几个值（所以第二门炮要么不动，要么跟着第一门转）。

**实现**：
1. **服务端逐站更新**：`updateTurretState` 遍历 `v.weaponMounts()`，每条站各自：
   找自己的炮手（座位 `turret index` == 站号）→ 取该玩家最近一次 `GunnerAimPayload`
   （含固定中心目标的弹道归零）→ 用**这条站自己的** `traverse` / `stabilizer` / 俯仰限位
   在自己的 `TurretAim`（`turretAims[slot]`）上做 slew；没人时按自己的转速回中位。
2. **按站发布**：结果写进**已有的** `WEAPON_SELECTION` CompoundTag（本类不许再加访问器）：
   `y<slot>` / `p<slot>`（度）、`f<slot>`（开火中）、`h<slot>`（带符号热量，负 = 过热闩锁）、
   `AIM_SLOT_KEY`（"primary" 站号 = 第一个被 manned 的，否则第一条）。整包只在内容变化时才 `set`。
3. **客户端逐站插值**：`updateVisualState` 里为每条站维护 `stationAimPrev/Cur`（首帧直接落位，不做 0→角度
   的插值）；访问器改为按站：`getTurretYaw(int, partial)`、`getBarrelPitch(int, partial)`、
   `isTurretFiring(int)`、`turretHeatFraction(int)`、`turretOverheated(int)`。
4. **消费方按站取**：`SeatCameraAnchor`（第一/第三人称机位、枪口点、`turretAimDirection`）、
   `GunnerCrosshair`（投影准心方向 + 准心随热量变红）、`HaloOmniMotiveClient` 的热量条 HUD 全部
   改用**本地炮手自己那条站**；F3+B 与碰撞箱早已按 `ResolvedObb.stationIndex()` 取角。
5. **删掉旧机制**：`lastTurretSlot`、客户端 `curTurretYaw/prevTurretYaw` 镜像、`stationAimCache`。
   四个单值访问器（`TURRET_YAW`/`BARREL_PITCH`/`TURRET_FIRING`/`TURRET_HEAT`）保留，仅承载
   "primary 站"的值给旧调用点兜底。

**效果**：驾驶员（index 0）和迷你炮塔炮手（index 1）可以**同时**各自瞄准/开火，各自的热量、转速、
限位、稳像、机位、准心互不影响；只有一个人时，另一条站按自己的速度回中位。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常启动
（`Content packs loaded: 3 bases, 50 attachment files`，无异常）。**未进游戏实测**。

---

### 2026-10-26 — 开炮音效按武器站独立

**问题（用户）**：开炮声音也要独立（主炮与座位架上的 light weapon1 各响各的）。

**根因**：客户端的开炮音是靠一个**全车累计**计数 `WEAPON_FIRED` 驱动的，而且 `playWeaponFire` 拿到差值后
会**遍历车上所有武器槽**、每个都按各自的 `sound` 播一次：

```java
for (WeaponSlot slot : vehicle.getWeaponSlots()) { ... playOne(sound.folder(), ...); }
```

所以任何一门开火，**车上每门炮的声音都会响**（位置还用各自的枪口算），两门节奏不同时更是乱套；
差值也只有全车一个，无法回答"是哪个站打的"。

**修复**：
- 服务端 `fireWeapon` 在原有全车计数之外，再给**本武器的站号**记一个计数：
  `WEAPON_SELECTION` tag 里的 `n<slot>`（Long）自增。tag 每 tick 只发一次，所以连射也是每 tick 一个包。
- 新增 `VehicleWheelEntity.getStationFiredEvents(int stationIndex)`。
- 客户端 `VehicleSoundManager`：`State` 里改为**按站**记"上次看到的值"（`Map<Integer, Long> lastFired`），
  每 tick 逐站求差（首帧直接对齐当前值，不会把进视野前打的子弹重播一遍）；
  `playWeaponFire(vehicle, mount, shots)` 只用**该站当前选中武器**的 `sound`，并用
  `SeatCameraAnchor.muzzleWorld(vehicle, mount.slotIndex(), ...)`（已按站取瞄准角）落在**该站自己的炮口**。
- 命中/击杀音（`hit`/`super_hit`/`kill`）本来就随弹丸带自己的 `WeaponSoundSpec` 走
  `WeaponImpactSoundPayload`，天然按武器区分，未改。

**效果**：主炮开火只有主炮的炮声、在它的炮口；light weapon1 开火只有它自己的炮声、在 `turret2_weapon`
的炮口。两门同时开火 = 两种音色同时响，互不冒名。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常启动（`Content packs loaded: 3 bases,
50 attachment files`，无异常）。**未进游戏实测**。

---

### 2026-10-26 — 弹甲对抗（ap/av + 入射角 + 部件结构伤害）

**需求（用户）**：细化弹甲对抗。50mm = 1AV，10 伤害 = 1AP；ap>av 200%、ap=av 170%、
ap<av 时 `max(0, 5-(av-ap)×10)%`（差半个 AV 就打不穿）；单次命中某个 OBB 最多吃掉自身 `av×10`
点伤害，溢出算到本体；入射角 0-25°→×1.0..0.9、25-60°→0.9..0.8、60-80°→0.8..0.7、≥80° 跳弹；
部件生命清零 → 损坏（50% 生命、0AV、失去功能），再清零 → 断裂（移除该配件及其子级）。

**新增数据字段**：
- 配件 `"armor"`（毫米，默认 0）——`PartAppearance.armor`。
- 底盘 `"armor"`（毫米，默认 0，裸车体）——`BaseVehicleData.armor`。
- 两者都由 `PackManager` 解析；既有数据不写 = 0，行为与以前一样（见下面的"注意"）。

**新增 `pack/model/ArmorMath`**（唯一的公式来源）：`av(mm)`、`ap(damage)`、`penetrationMultiplier`
（200/170/clamp%）、`angleMultiplier`（分段线性，含 band floor 0.9/0.8/0.7）、`ricochet`（≥80°）、
`impactAngle(法线, 飞行方向)`（0 = 垂直命中）。

**OBB 携带身份与装甲**：`ResolvedObb` 新增 `partKey`（null = 裸车体）与 `armorMm`（名义装甲，
损伤后按 0 处理），`PackManager` 在每条构造路径上用 `.part(key, app.armor())` 打上；
底盘 OBB 用 `.part(null, base.armor())`。`OrientedBox.faceNormal(point)` 给出命中面的**外法线**，
用来算入射角与跳弹。

**命中流程**（新增 `VehicleWheelEntity.hitObb(...)`，返回 `ObbImpact`）：
1. 法线 + 飞行方向 → 入射角；≥80° 直接**跳弹**（无伤害、不引爆）。
2. `ap = 伤害/10`、`av = 装甲/50`（损坏的部件 = 0）→ 穿透倍率 × 角度倍率 = 缩放伤害。
3. 命中盒最多吃掉 `av×10`：`toPart = min(缩放伤害, av×10)`，`toHull = 缩放伤害 - toPart`；
   未装甲（av=0）的盒吃掉 0，整发都进本体。
4. 部件 HP（来自配件的 `health`）扣 `toPart`：>0 记录；首次清零 → `damaged=true`、HP = 50%、
   AV 归 0、**失去功能**；第二次清零 → `destroyPart(key)`：从 `parts` 里移除该配件**和它整棵子树**，
   `setParts` 同步 → 正常 resolve 路径重建载具（最大 HP 也随之下降并夹住当前 HP）。
5. 溢出部分 `toHull` 走原有 `hurt`（保留可靠度减伤与死亡判定）。

**部件状态持久化**：NBT `part damage` = `{partKey: {hp, damaged}}`（不进同步 tag，只有服务端模拟损伤）。

**"失去功能"的落点**：
- 武器站：`isStationDamaged(mount)`（挂载件或贡献武器的层已损坏）→ 不能开火
  （`updateWeaponSlot` 直接跳过）、炮塔也不跟随瞄准（`updateTurretState` 按"无人"处理，按自己的转速回中位）。
- 引擎：已损坏 → `isEngineRunning()` 为 false（不出力、不出引擎声）。
- ⚠️ 轮胎/履带的抓地力暂未接入（损坏的轮子仍然有牵引力），后续可按同一开关扩展。

**弹丸侧**（`LargeCaliberBulletEntity`）：OBB 命中改为携带**箱体索引**的 `ObbHit`（`EntityHitResult` 子类），
`onHitEntity` 对载具改走 `hitObb`（不再整车 `hurt`）；跳弹则按法线反射速度（保留 60%、沿法线外推
0.05 格防重复命中）、不造成伤害也不引爆，撒一撮火星。未命中的旧分支（非 OBB 的实体命中）保持原样。

**注意（重要）**：现有 m808 数据一个 `armor` 都没写 → 所有 av=0 → 任何命中都是 ap>av → **200% 伤害**，
而且 av×10 = 0 表示配件永远不吃结构伤害。要让新系统真正生效，必须在底盘和配件上填 `"armor"`。
（不写时的行为 = 只有"200%"这一条生效；如果希望 av=0 走 x1.0，改 `ArmorMath.penetrationMultiplier`
的第一行即可。）

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常启动。**未进游戏实测**——建议先给
m808can/m808_turret 填 50~200 的 armor、给 m808 底盘填 100 左右，再用 AP/HE 分别打正面/侧面验证
倍率、跳弹（大角度擦射）与"两次清零断件"。

**补充（同日）：损坏部件的材质变暗 50%**
- 客户端也要知道"哪些部件已损坏"，但本类不能新增同步访问器 → 把损坏集合放进已有的
  `WEAPON_SELECTION` tag 的 `"dmg"` 复合标签（`{partKey: true}`），在 `updateTurretState` 里每 tick
  由服务端状态重建；因为整包是"内容变了才 set"，所以损坏/修复只会发一次。
- `isPartDamaged(key)` 现在两端都可用：服务端读本地 `partDamage`，其它端读同步集合。
- `VehiclePartLayer.renderBaked(...)` 增加 `damaged`：损坏部件在绘制前
  `RenderSystem.setShaderColor(0.5, 0.5, 0.5, 1)`，绘制后（finally）必定还原成白色，
  保证不会把整帧染暗。`renderPart`（挂载件）与 `renderChild`（子配件）两条路径都传
  `animatable.isPartDamaged(<partKey>)`，所以炮塔、炮管、轮胎等**自带模型**的部件损坏后整体变暗 50%。
- 只能染"配件自己的模型"：由**底盘模型骨**显示的外观（`appearance cover`，如 turret2_base）属于
  车体模型，不随单个部件变暗。

**修正（同日）：`health` 语义拆分 / 取消可靠度减伤 / 乘员连带伤害**
- **配件 `health` 只做自己的结构生命值**，不再加进载具的 HP 池（`PackManager.resolve` 里删掉了
  `health += app.health()`）；载具 HP = **底盘** 的 `health`（`BaseVehicleData.health`）。
  于是打掉/打断配件不会改变车体还剩多少血，配件的 `health` 就是它自己的耐久（装甲模型扣的那份）。
- **删除可靠度的车体减伤**：`hurt` 里原来按伤害类型给 `reliability * typeMult * 0.5` 的减免
  （爆炸 x0.2 / 近战 x0.8 / 远程 x1）整段移除，车体伤害按装甲/入射角公式全额结算。
- **可靠度改为保护乘员**：核心（车体 HP）每次受到伤害时，车上**每个乘客**额外受到
  `核心伤害 × clamp(1 - reliability, 0, 1) × 50%`（新增 `hurtCrew`，用同一个 DamageSource，
  所以击杀归属仍指向开火者）。可靠度为负时按 0 夹紧 → 乘员最多吃 50%。
  只作用于"攻击造成的核心伤害"（`hurt` 路径）；撞墙/坠落等走 `setHealth` 的物理伤害不牵连乘员。
- 设计台仍然显示"可靠性 %"与"生命值"（后者现在就是底盘 HP）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常启动（`3 bases, 50 attachment files`）。
**未进游戏实测**——填 armor 后打一发 AP：车体按公式掉血、驾驶员掉 `(100%-可靠度)*50%` 的那份、
被打坏的配件变暗且不加/减车体总血量。

**修正（同日）：入射角倍率档位下调**
按用户新数值，`ArmorMath.angleMultiplier` 的分段改为（法线夹角，线性插值、无跳变）：
0–25° → 1.00..0.90、25–60° → 0.90..0.60、60–80° → 0.60..0.30、≥80° 仍然跳弹（0 伤害 + 弹开）。
即：擦射角度的惩罚明显加重（60° 由原来 0.75 降到 0.56，79° 由 0.71 降到 0.30 附近）。
文档 `docs/m12datasample.md` 的 armor 段同步。

**修正（同日）：`armor` 原来是**六面对象**，解析器只吃数字 → 整块被忽略**
用户的 m808 数据写的是对象形式：
```json
"armor": { "front":16, "rear":10, "left":10, "right":10, "top":10, "bottom":10 }
```
而上一版解析是 `finiteOr(o, "armor", 0)`（只认数字）→ 对象被当成 0 → **装甲完全没生效**，所以"没看到"。

- 新增 `pack/model/ArmorSet`：六面 AV + `Face{FRONT,REAR,LEFT,RIGHT,TOP,BOTTOM}`；
  `ArmorSet.parse(JsonElement)` 同时接受**数字**（六面同值）与**对象**（按面，缺省面 = 0）。
- `PartAppearance.armor` / `BaseVehicleData.armor` / `ResolvedObb.armor` 全部改成 `ArmorSet`。
- 命中判定取**被击中的那个面**：新增 `OrientedBox.localFace(point)`（按 box 自身的三个局部轴算出
  哪个面最饱和 + 正负号，映射到 front/rear/left/right/top/bottom；局部 +x = 车体左侧、+z = 车头）。
  `hitObb` 用它取 `armor.av(face)` 去算 ap/av 倍率与 `av*10` 的吸收上限。
- **单位**：数据里的数值**直接就是 AV**（本次实现按这个理解；`ArmorMath.MM_PER_AV = 50` 只用于
  "按毫米写"的换算说明）。理由：m808 数据是 2/3/6/10/16 这种量级，若当毫米（=0.04~0.32 AV）
  任何弹丸都会 ap>av 恒 200%，装甲形同不存在。
- 服务端实测解析（临时调试，已删）：
  `m808 armor[F16 R10 L10 R10 T10 B10] health200`、`m808can [3×6] health20`、
  `m808_turret [F10 R6×5] health50`、`track_std [2×6] health40`、`xm250grn [0] health10`。

**修正（同日）：溢出伤害不再转移到车体；爆炸伤害不穿透**
- **溢出不再进核心**：`hitObb` 不再把超过 `av×10` 的部分打到车体；装甲盘能吃多少吃多少，剩下的被挡下（丢弃）。
  于是车体 HP 只会被**命中车体 OBB**（底盘 "obb"，`partKey == null`）的弹丸削减，零件被打穿也不会顺带削核心。
  未被装甲的盒（该面 av=0）挡不住任何东西，会整发吃满（且通常一发就损坏）。
  伤害落点收敛到一个函数 `applyArmorDamage`：命中零件 → 扣该零件 HP（0 一次损坏 / 第二次断裂），
  命中车体盒 → 扣车体 HP（并触发乘员连带伤害）。
- **爆炸不穿透**：爆炸不再走 ap/av 与入射角，也不跳弹；而是发射进**离爆心最近的装甲盒**，
  按该面 `av×10` 上限结算（车体盒同样受限），多余部分同样丢弃。实现为
  `VehicleWheelEntity.applyBlast(center, amount, source)`；`LargeCaliberBulletEntity.detonate` 的
  爆炸计算器把载具改成调用它并返回 0，避免原版再打一次。
  另外 `hurt()` 里对**任何来源**的爆炸伤害（原版 TNT/苦力怕等）也转发到 `applyBlast`
  （`applyingBlast` 布尔防递归），所以任何爆炸都不能绕过装甲。
- `ObbImpact.toPart / toHull` 语义明确为"实际落到零件 / 落到车体"的数值，二者之和可能小于 `damage`
  （差额就是被装甲挡掉的部分）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常启动（`3 bases, 50 attachment files`）。
**未进游戏实测**——重点看：AP 打炮塔只掉炮塔 HP、不再顺带削车体；HE 炸坦克按爆心最近的装甲面结算；
原版 TNT 同样被装甲限伤。

**修正（同日）：核心盒（裸车体）用独立的穿透曲线 100/70**
- `ArmorMath.corePenetrationMultiplier(ap, av)`：ap>av → **100%**、ap=av → **70%**、
  ap<av → 与配件相同的 `max(0, 5-(av-ap)×10)%`。
- `hitObb` 按命中盒的身份选择曲线：`def.partKey() == null`（底盘 "obb" = 车体/核心）走 core 曲线，
  配件盒继续走 200/170 曲线。入射角倍率、`av×10` 上限、跳弹、以及"溢出不进核心"三条对两者一致。
- 爆炸（`applyBlast`）依旧不吃任何穿透倍率。
- 文档 `docs/m12datasample.md` 的 armor 段同步标注两条曲线。

**修正（同日）：AP 单位改为 5 伤害 = 1AP**
`ArmorMath.DAMAGE_PER_AP` 由 10 改成 **5**（`ap = 伤害 / 5`）；AV 仍是 50mm = 1AV。apt 曲线与
`av×10` 单发上限、角度倍率、跳弹、溢出规则全部不变，只是同伤害的 ap 翻倍。
文档 `docs/attachmentsdatasample.md` / `docs/m12datasample.md` 里的 `ap(=伤害/5)` 已同步。

**修正（同日）：配件盒穿透曲线改为 130/100**
`ArmorMath.penetrationMultiplier`（配件 OBB 用）改成：ap>av → **130%**、ap=av → **100%**、
ap<av → 仍是 `max(0, 5-(av-ap)×10)%`。核心盒保持 100/70，爆炸仍不吃穿透倍率，入射角/上限/跳弹/溢出规则不变。
两份数据文档与 ArmorMath 头注释同步。

**新增（同日）：坠落 / 碰撞伤害随时间恢复（1 点 / 5 tick）**
- 只针对**物理伤害**：`applyCollisionDamage`（撞墙）与落地伤害改为走新的 `damageRecoverably(amount)`
  ——立刻扣血，同时把这份量记进 `repairPool`。
- `updateRepair()` 每 tick（服务端，`tick()` 里 `super.tick()` 之后）回 `REPAIR_HP_PER_TICK = 0.2`
  点血，也就是 **1 点 / 5 tick**；受 `repairPool` 与 `maxHealth` 双重夹紧，累计器 `repairAccum`
  保证不丢小数。回满时清空池子（如果 HP 被别的途径补满，池子也会清掉，避免以后"凭空回血"）。
- **攻击伤害不会自愈**：`hurt()`（弹丸/爆炸/近战）只扣血，不进池子；`hitObb` 的装甲伤害同理。
- 持久化：NBT `repair pool`（读档后接着回，不会白掉也不会白送）。
- 文档 `docs/m12datasample.md` 的 "health" 段已注明"坠落/撞墙可恢复、战斗伤害不恢复"。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常启动（`3 bases, 50 attachment files`）。
**未进游戏实测**——建议：撞墙掉 10 点 → 约 50 tick（2.5 秒）回到满；被炮打掉 10 点 → 一直不回。

**调整（同日）：坠落/碰撞自愈速率改为 1 点 / 20 tick**
`REPAIR_HP_PER_TICK` 由 0.2 改成 **0.05**（= 1 HP/秒）。逻辑不变：只回坠落/撞墙的伤害，
受池子与 max HP 双重夹紧，攻击伤害仍不自愈。文档同步。

### 2026-10-27 — 设计台 GUI 重做：720×405 自适应页签式菜单

**需求（用户）**：按 720×405 参考坐标重做设计台——`smooth_dark_bg.png` 拉伸铺满作底，其余元素不拉伸；`(0,123)` 放 `white_line_bg.png`，`(58,89)` 放 `design_station_text.png`；`(58,127)` 起一排 7px 高、间距 18px 的无背景文字页签（底盘/引擎/轮胎…）；`(58,147)` 起 5×3 的 118×66 卡片（4px 间距），选中卡换 `designh5_btnsec.png`，卡片不写字、悬停光标显示名称；可生成时页签末尾追加“生成设计”，该页下方只留一个“载具细节”卡片，点击生成设计。
**用户确认**：3D 模型与数值摘要**都移除**；页签 = 底盘 + 当前底盘的配件槽位（含子槽），网格不显示“无”卡、点已选中的卡取消选择；页签文字亮灰、当前页白色带阴影、不要下划线。

**改动（`DesignDeskScreen` 重写）**：
- 固定 720×405 设计坐标；`uiScale() = min(width/720, height/405)` 等比缩放、居中；**只有 `smooth_dark_bg.png` 按窗口全尺寸拉伸**。
- 顶部绘制白条 + 标题；页签用 `font.lineHeight` 缩放把行高定为 9px（默认字体 1:1），按文字宽度 + 18px 前进；页签内容为底盘 + `tags`（沿用 `rebuildTags` 的树形展开），生成条件满足时追加“生成设计”。中文标签正好放得下；若本地化/自定义标签更长，才按“先压缩间距、再压缩文字”的顺序兜底，保证“生成设计”不会被挤出屏幕。整块画布用 scissor 裁到 720×405，非 16:9 窗口不会把溢出内容画到渐变条上。
- 5×3 网格用 `designh5_btn.png` / `designh5_btnsec.png`；底盘页列 `bases`、配件页列 `acceptedTag` 对应的 `partsForTag`、生成页单卡；所有按钮用统一的 `Clickable` 记录做设计坐标命中测试，悬停 `renderTooltip` 显示名称。
- 删除 3D 视口渲染与鼠标拖拽/滚轮、`physicsTypes` 类型翻页、摘要/极速/0-100 计算及 `cachedResolved`；保留 `isTagRed` 判定并把错误页签标红（生成条件仍由 `noRed` + 空白蓝图/创造模式决定）。
- 所有 `blit` 前后手动 `RenderSystem.enableBlend()/defaultBlendFunc()`：`GuiGraphics.blit` 走裸 `position_tex` shader，不自带混合状态（vanilla 的 `renderMenuBackgroundTexture` 也是这么做的）；否则渐变会画成不透明黑、白条/标题/卡片会丢失透明度。
- 语言文件新增 `haloomnimotive.design.vehicle_details`（载具细节 / Vehicle Details）。

**调整（同日）**：用户反馈“翻页标签的字可以再大 2px”——页签行高由 7px 改为 **9px**（`TAB_TEXT_H = 9`，默认字体 1:1，不再缩放），按钮命中高度同步 9px；文字仍从 `(58,127)` 顶部开始，18px 间距不变。中文基础页（14 个页签）总宽 639px，仍在 720 画布内；出现子槽（如“主武器”）时按既有兜底略微压缩间距。

**验证**：`./gradlew.bat build` BUILD SUCCESSFUL。**未进游戏实测**——重点看：不同 GUI 尺寸下等比缩放与白条/标题位置、页签 9px 文字可读性与选中色、5×3 卡片间距、点已选卡取消选择、生成页单卡与 Tooltip；特别确认三张半透明 GUI 贴图（渐变/白条/卡片）的透明度正常。

### 2026-10-27 — 设计台底盘卡片显示 icon

**需求（用户）**：在对应按钮上显示 `icon`（目前只给 3 个底盘做了）。
**现状**：`BaseVehicleData.icon` 早已解析（`data/base/<id>.json` 的 `"icon"`），但设计台从未使用；m12/m274/m808 的图标是 `default_vehicle:textures/hud/<id>.png`，均为 **118×66、透明背景**。
**改动**：`drawChassisCards` 在 `designh5_btn(.sec)` 之上 1:1 叠画 `base.icon()`（118×66）；图标自身透明，选中卡的黄角/边框仍能从透明像素透出；`icon == null` 时只画卡片。配件卡/生成页卡没有图标字段，保持空白。
**文档**：`GUIDE.md` §5.2/§7.2 与 `m12datasample.md` 补 `icon` 的约定（118×66、透明背景、m12/m274/m808 的实际路径）。
**验证**：`./gradlew.bat build` BUILD SUCCESSFUL。**未进游戏实测**——重点看三张底盘卡的白色/灰色车影、选中卡黄角是否仍清晰；若以后给非 118×66 的图标，需要改成等比适配而不是 1:1 拉伸。

### 2026-10-27 — 设计台右上角“已选改装”图标条

**需求（用户）**：已选择的改装 icon 缩小到 18px 高，放在右上角 y=38，向左排列、右侧对齐 `(662,38)`。
**改动**：
- 新增右上角已选图标条（`drawSelectedIcons`）：收集当前底盘 icon + 各已选配件的 icon（按槽位顺序），每个等比缩到 **18px 高**、间距 **4px**，顶部 **y=38**、整体右边缘 **x=662**，行向左生长；超过画布左缘时由 scissor 裁掉。
- 图标尺寸不再写死：`iconSize()` 通过 `ResourceManager` + `NativeImage` 读取一次实际宽高并缓存，所以卡片与右上角都能保持宽高比（卡片最大 118×66、不放大；右上角固定 18px 高）。
- 为配件补齐可选 `"icon"`：`PartAppearance` 新增 `icon` 字段，`PackManager.parseAttachmentFile` 读取，配件卡与右上角条共用；当前 3 个底盘有 icon，配件 JSON 还没有，所以右上角现在通常只显示当前底盘一个，给配件写 `"icon"` 就会自动加入。
- `drawCardIcon` 改为等比适配并居中（118×66 的图标仍 1:1），缺失/损坏图标直接跳过，不显示 missing texture。
**文档**：`GUIDE.md` §7.2、`m12datasample.md`、`attachmentsdatasample.md` 补右上角条与配件 `"icon"` 的约定。
**验证**：`./gradlew.bat build` BUILD SUCCESSFUL。**未进游戏实测**——重点看当前底盘 18px 图标是否落在 (630..662, 38..56)、多图标时是否从右向左排列、以及带透明边距的图标是否仍露出选中卡黄角。

**修正（同日）**：用户反馈“右上角图标没有被缩放导致显示不全”。根因是用了 `GuiGraphics.blit` 的 **9 参重载**：它的 `width/height` 同时被当作**目标尺寸和 UV 跨度**，于是把 118×66 的 icon 画到 32×18 时只采样了纹理左上角 32×18 的一块（看起来像没缩放/被裁切）。改为 **11 参重载**，`uWidth/vHeight` 明确传**纹理原始宽高**、目标尺寸只负责缩放；`drawCardIcon` 的等比适配分支同样修正（118×66 的 1:1 不受影响）。`gradlew build` BUILD SUCCESSFUL，待进游戏确认右上角能看到完整车影。

### 2026-10-27 — 生成设计卡悬停显示车辆详细

**需求（用户）**：鼠标移到生成设计的大按钮上时，光标处显示车辆详细（极速、重量、0-100 等），而不是“载具细节”。
**改动**：
- 恢复旧设计台的车辆摘要计算：`resolveCurrent()` + `summaryLines()` / `buildSummaryLines()` / `timeToSpeedKmh()` / `partDisplayName()`，并把 `cachedResolved` / `cachedSummary` 纳入 `markDataDirty()`。
- `Clickable.tooltip` 从单行 `Component` 改为 `List<Component>`：页签/底盘卡/配件卡用 `List.of(名称)`，生成设计卡用 `summaryLines()`；悬停统一走 `gg.renderTooltip(font, lines, Optional.empty(), mouseX, mouseY)`，所以生成卡会显示 9 行——底盘 / 引擎 / 极速 / 0-100 / 重量 / 可靠性 / 生命值 / 跨越高度 / 爬坡极限。
- 数值来源仍是共享的 `Powertrain` / `GradePhysics`，与旧设计台一致，换配件会随缓存失效重新计算；生成卡只在“可生成”时出现，因此不会出现缺必选件的半成品摘要。
- 删除已不再使用的 `haloomnimotive.design.vehicle_details` 语言键。
**文档**：`GUIDE.md` §7.2 改为“生成设计卡悬停显示车辆详细”。
**验证**：`./gradlew.bat build` BUILD SUCCESSFUL。**未进游戏实测**——重点看 tooltip 是否完整显示 9 行且不超出屏幕、换引擎/轮胎/变速箱后极速/0-100/重量等数字是否跟着变。

**补充（同日）**：用户要求生成设计的大按钮也显示载具底盘图标——`drawGenerateCard` 现在在普通卡片背景上调用 `drawCardIcon(selectedBase().icon(), ...)`，与底盘页卡片共用 118×66 等比适配与“无 icon = 纯卡片”逻辑；悬停仍是车辆详细摘要，点击仍是生成设计。文档 §7.2 同步。

**补充②（同日）**：用户要求鼠标移到右上角小图标时显示对应配件名称——新增 `SelectedIcon(icon, name)` 与不可点击的 `HoverArea`，`drawSelectedIcons` 在画每个图标时登记 `(x,y,w,18)` 与名称（底盘用 `haloomnimotive.base.<id>`，配件用 `PartAppearance.displayName()`）；`render` 在没有任何按钮 tooltip 时按设计坐标命中并显示单行名称。图标本身仍不可点击。文档 §7.2 同步。

**补充③（同日）**：用户要求点击生成后自动关闭 GUI——`generateBlueprint()` 在 `PacketDistributor.sendToServer(...)` 之后调用 `this.onClose()`。服务端随后把设计写到手持蓝图，物品更新在界面关闭后到达；客户端无法同步得知服务端是否接受，因此按“点击即完成交互”处理。文档 §7.2 同步。`gradlew build` BUILD SUCCESSFUL。

### 2026-10-27 — 设计台配件按 id 排序

**需求（用户）**：配件的排列顺序应该按照 id 名称排列。
**改动**：`PackManager.partsForTag` 在返回前 `result.sort(Comparator.comparing(PartAppearance::id))`，所有用该列表的地方（设计台配件卡、蓝图匹配、`selectedParts`）都改为按 **id 字典序**；底盘页、页签顺序、右上角已选图标条不受影响。`import java.util.Comparator;` 补充。
**说明**：这是严格字符串字典序，所以 `v12` 会排在 `v6` 前、`trans_12sp` 会排在 `trans_4sp` 前；如果要“数字段按数值比较”的自然排序（v6 → v8 → v12），需要另外写比较器。
**验证**：`./gradlew.bat build` BUILD SUCCESSFUL。**未进游戏实测**——重点看引擎/变速箱页的卡片顺序是否变成确定性的 id 顺序。

### 2026-10-27 — 本地化补全：六语言键集统一

**需求（用户）**：核对本地化文件，修复不统一的地方，保证阿拉伯文、中文、英文、法文、俄文、西班牙文。
**主语言**：新增 `ar_sa.json` / `fr_fr.json` / `ru_ru.json` / `es_es.json`；六套主文件统一为 **95 个键**，`zh_cn` 补齐 7 个 `configuration.*` 键；补 `haloomnimotive.tag.heavy weapon`（m808 炮塔的 heavy weapon 子槽）、`haloomnimotive.tag.light weapon1`（m808 座位架的第二个轻武器槽，显示为“轻武器 1”）与 `haloomnimotive.physics.vehicle_track`（履带式）。逐键校验 `%s` / `%1$s` / `%2$s` 占位符一致。
**配件名**：`lang/part/*.json` 由 49 个补到 **51 个**，补 `m808_turret`（M808 Turret）与 `m808can`（M808 Cannon）；每个文件统一写 `en_us / zh_cn / ar_sa / fr_fr / ru_ru / es_es` 六种语言。修正中文不统一：`carengine_l4/l6/v12` 统一为“汽油引擎”、`mini_turret`→“微型炮塔”、`vertical_turret`→“垂直炮塔”、`truck_trans`→“卡车变速箱”、`extra_seats`→“额外座位”。
**说明**：`truck_trans.json` 这个语言文件对应不到现有配件（旧卡车变速箱残留），先保留未删；`m808_turret` 的 `icon` 指向 `textures/hud/wheel.png`，疑似占位，本次未改。另外核对 50 个配件的 `icon` 路径全部存在。
**验证**：95 keys × 6 主文件、51 part 文件 × 6 语言，key/placeholder/JSON 校验通过；`gradlew build` BUILD SUCCESSFUL。**未进游戏实测**——重点看中文/英文/阿拉伯文/法文/俄文/西班牙文下设计台页签、卡片 Tooltip、车床和创造标签的换行与截断。

### 2026-10-27 — 车床 GUI 重做 + 设计台平滑滚轮滚动

**需求（用户）**：车床照抄设计台 GUI（720×405），标题换成 `lathe_text.png`；中间小文字页签显示配件；下方大按钮改为 118×152 `latheh5_btn`，专门显示材料——`(0,132)–(117,151)` 材料名（留白）、`(0,0)–(117,131)` 材料物品图（留白、居中）、`(89,3)–(111,25)` 数量（留白、单个数字、居中）；材料满足时换 `latheh5_btn_c`、不满足换 `latheh5_btn_r`（只用这两种）。车床和设计台一样要手持蓝图互动，右上角仍显示载具详细改装；能访问相邻存储方块；材料齐全时追加“确认载具”页，点击直接给一把对应车钥匙（不再需要玩家准备空白钥匙），但材料里要有一页“车钥匙：1 红石中继器 + 1 铁锭”。另外鼠标滚轮要平滑滚动：设计台的大按钮上下滚，其余（含设计台页签、车床页签、车床材料卡）左右滚。

**布局/交互（`LatheScreen` 重写）**：
- 与设计台同一套画布：`smooth_dark_bg` 拉伸铺满；`(0,123)` 白条；`(58,89)` `lathe_text`；页签 `(58,127)` 9px/18px；材料卡 `(58,147)` 118×152、4px 间距。
- 页签 = 底盘 + 已装配件（按 `resolve` 顺序，重名加序号）+ 车钥匙 + 材料齐全时的“确认载具”。页签与材料卡都支持鼠标滚轮**平滑横向滚动**（缓动 0.35），材料行右侧会露出第 6 张卡提示可滚；切页签回到行首。
- 材料卡：物品图 16×16 放大到 96×96 居中；底部白条材料名（左右 4px、超长缩放）；右上 22×22 区域画总需求量（白色带阴影），并把卡面右上 30×28 的状态角重绘到物品图上，保证绿勾/红色警告不被大图标盖住。
- 绿/红按**整台载具的总需求**判定（同一材料跨页签合并），悬停显示“已有 X / 总共需要 Y（in total）”；创造模式全绿并显示“材料免费”。
- 右上角图标条复用：底盘 + 各已装配件 `icon`，18px 高、4px 间距、右边缘 662、y=38，悬停名称。
- 确认页：一张 `latheh5_btn_c` 卡，底盘 icon + 载具名，悬停 `VehicleSummary` 完整参数；点击 `CreateVehiclePayload` → 服务端校验手持已写蓝图 + 材料（含钥匙配方）→ 扣材料 → 直接生成绑定钥匙 → 关闭 GUI（背包满则掉落）。创造模式免扣。

**数据/服务端**：
- `PackManager` 新增 `recipeMaterials` / `partMaterials` / `keyMaterials` / `latheMaterials`；车钥匙配方为 1 `minecraft:repeater` + 1 `minecraft:iron_ingot`，与整车材料按物品合并。
- `LatheMenu` 去掉两个槽位，改读**手持已写蓝图**（主手优先、副手其次）；材料统计 = 玩家背包（含护甲/副手）+ 车床 2×2 脚印周围（含上下/斜角）所有 `Container` 方块；扣除时玩家背包优先，再扣相邻存储。旧 `machineContainer` 只为兼容旧存档保留，破坏车床仍会掉落。
- 新增 `LatheRequestPayload`（→服务端，打开/每秒请求）与 `LatheCountsPayload`（→客户端，物品 id→可用数）；payload 注册版本由 `2` 升到 `3`。
- `CreateVehiclePayload` 重写：不再读钥匙槽，改为校验/扣材料后 `new ItemStack(CAR_KEY)` + `CarKeyItem.bindVehicle(...)` 放进背包。
- `LatheBlock` 只认**已写蓝图**（主手/副手），否则动作栏提示“请手持已写好的蓝图”。
- 抽出 `VehicleSummary`，设计台生成卡与车床确认卡共用同一份 9 行摘要。

**平滑滚动（设计台）**：
- 页签行固定 9px/18px，不再压缩字号；超宽时滚轮横向平滑滚动。
- 卡片网格 5 列、可视区高 258px；超过 3 行时滚轮纵向平滑滚动（第 4 行露头提示），不再截断到 15 张。
- 新增 `mouseScrolled`、`updateScroll`、`designX/Y`、滚动裁切与 `addClippedButton`（只让可见部分可点）。

**本地化**：删除旧 `lathe.create` / `lathe.need_key` / `lathe.need_player` / `lathe.mods` / `lathe.materials`，新增 `lathe.key` / `lathe.confirm` / `lathe.material_status` / `lathe.creative` / `lathe.key_given`，六语言仍为 **95 键**、键序/占位符一致；`lathe.need_blueprint` 文案改为“请手持已写好的蓝图”。

**验证**：`./gradlew.bat build` BUILD SUCCESSFUL；六语言 95 键 × 6、键序/占位符一致。**未进游戏实测**——重点看车床材料卡 96×96 物品图与右上数量/状态角、页签/材料卡滚轮手感、相邻箱子计数与扣除、确认页生成钥匙并关闭、设计台页签横向与卡片纵向滚动、六语言长标签滚动可达。

**修正（同日，用户反馈）**：
- **黑边 / 背景不拉伸**：`GuiGraphics.enableScissor` 是 **栈**（push/pop），新滚动代码里画布/页签/卡片三层裁切多 push 了两次，最后一帧仍残留画布裁切（720×405 居中），所以左右黑边、整窗背景被裁成画布大小，退出车床后仍不消失。去掉页签后、卡片后两次多余的 `enableCanvasScissor`，两边恢复 **3 push / 3 pop**，最后一次 `disableScissor` 清空栈，背景恢复整窗拉伸。
- **数字处的白块**：不是代码画的白底，是整块 30×28 状态角（含半透明卡片底色）在物品图标上**二次叠画**，导致该矩形比卡片其它区域更不透明、更白。新增 badge-only 透明底贴图 `latheh5_badge_c.png` / `latheh5_badge_r.png`（从两张卡裁 30×28，去掉半透明底色、保留绿勾/白描边/红色警告），`drawStateOverlay` 改画 badge-only；现在状态角周围直接露出物品图/卡片底色，不再有白矩形。绿勾本身的白描边仍在（属于状态图标）。
- `.\gradlew.bat processResources compileJava` BUILD SUCCESSFUL。**未进游戏实测**——重点看左右黑边是否消失、背景是否整窗拉伸、数字周围白矩形是否消失。

### 2026-10-28 — m808 `extra seats` 的 OBB 错位（槽位级 OBB 被骨骼枢轴二次偏移）

**现象（用户）**：m808 的 extra seats OBB 错位。

**根因**：槽位级 OBB（底盘 `attachments.<slot>.obb`）作者写的是**整车局部坐标**，但带关节的槽位
走了 `ResolvedObb.turretJoint/barrelJoint`，而这两个工厂是给**配件自己/子配件**用的——它们把
`anchor + obb.position` 当中心，也就是"相对骨骼枢轴"。于是 `extra seats` 的 `[-1,2,1]` 被叠加上
turret2 的枢轴 `(-0.5859, 2.2031, 1.1016)`，盒子跑到 `(-1.586, 4.203, 2.102)`——高出炮塔环两格。

`extra seats` 是 `index: 1` 的武器站（`cover.attachments.light weapon1` 让它成为 mount），
`inferObbJoint` 因此给它 `turret` 关节：模型会随 1 号站转，盒子却在错误的高度/位置也不跟转。

**修复**：槽位级 OBB 的中心**按作者写的绝对值**使用，只有**枢轴**来自骨骼：
```java
if (joint.equals("turret")) {
    obbs.add(new ResolvedObb(d.center(), d.size(), anchor, null, stationIndex, key, app.armor()));
} else if (joint.equals("barrel")) {
    Vec3 barrelPivot = off == null ? null : anchor.add(modelUnitsToLocal(off[0], off[1], off[2]));
    obbs.add(new ResolvedObb(d.center(), d.size(), anchor, barrelPivot, stationIndex, key, app.armor()));
}
```
（配件自己的 OBB、子配件 OBB 仍走 turretJoint/barrelJoint，因为它们**确实**是骨骼相对坐标。）

**服务端实测**（临时探针，已删）：
```
obb part=extra seats st=1 c=(-1.0,2.0,1.0) size=(1,1,1) tp=(-0.5859,2.2031,1.1016) bp=null
obb part=light weapon1 st=1 c=(-0.5918,2.2189,1.5258) tp=(-0.5859,2.2031,1.1016) bp=(-0.5918,2.2189,1.5258)
obb part=heavy turret st=0 c=(0.0,2.9609,-2.5547) tp=(0.0,2.4609,-2.5547)
```
extra seats 盒子回到 (-1,2,1)，绕 turret2 枢轴 `(-0.5859,2.2031,1.1016)` 随 1 号站转动；
其它盒（车体 / 履带 / 主炮 / xm250）数值与修复前一致，没有回归。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 51 attachment files`）。
**未进游戏实测**：进游戏按 F3+B 看 extra seats 的框应贴着座圈、并随 1 号站（轻武器）一起转。

**修正（同日）：损坏部件改为**纯黑**，并修好变暗不生效的原因**
- **根因**：上一版用 `RenderSystem.setShaderColor(0.5…)` 调亮度。但实体几何是**先写进共享的
  RenderType 缓冲、之后再 flush 绘制**的，`setShaderColor` 是绘制时的 uniform——等到批量绘制时
  我早就在 finally 里把颜色还原成白色了，所以**一点效果都没有**（"变黑没生效"）。
- **修复**：把颜色写进**顶点色**。GeckoLib 的 `renderRecursively(..., int colour)` 会把它乘进每个
  顶点（`GeoRenderer.createVerticesOfQuad` → `buffer.addVertex(..., colour, ...)`），顶点数据跟着
  缓冲一起走，批量绘制也不会丢。
- 颜色取值：损坏 → **`0xFF000000`（纯黑）**，正常 → `0xFFFFFFFF`（原样）。`renderPart` / `renderChild`
  两条路径都按 `isPartDamaged(<partKey>)` 传这个颜色，所以炮塔、炮管、轮胎等自带模型的配件一坏就是纯黑剪影。
- 同步链路复查：`updateTurretState` 每 tick 无条件运行（只要 resolve 成功），把 `"dmg"` 集合写进
  `WEAPON_SELECTION` 并在内容变化时 `set`，客户端 `isPartDamaged` 读它——这条是通的，问题只在渲染。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`）。

### 2026-10-28 — 轮胎/履带按单元计算（每胎独立血量 + 抓地/转向/单边动力衰减）

**需求（用户）**：轮胎/履带损坏后不应该消失；每个轮胎单独算血量；失去轮胎按
`lostTires/totalTires*0.75` 扣抓地力（全坏还剩 25%），转向轮同理扣转向能力；履带按**单边**
`lostSide/totalSide` 扣该边动力（一边全失 = 只能转圈，全失 = 不能动）。

**数据**：连接点级 OBB 新增两个可选字段（`ObbDef`）：`"av"`（该盒自己的装甲值）与
`"health"`（该盒自己的血量）。用户已给 m808 履带写了
`{"position":[...], "size":[2,1,4], "av":1, "health":20}` ×4。

**新增 `pack/model/ObbUnit`**：一个"装甲单元" = 一颗轮胎 / 一段履带。
`Kind{WHEEL, STEERING_WHEEL, TRACK}` + `left`（履带的哪一边）+ `bone`（装在哪根骨骼上）。
`ResolvedObb` 增加 `unit` 字段；`PackManager.addTopLevelObbs` 按需生成：
轮式部件按**每根绑定骨**一个单元（数量 = 车轮骨数量），履带按**每个 obb** 一个单元；
转向轮由槽位 `bone` 映射的键名是否含 "steer" 判定（m12 的 "left front steering wheel" 等）。
单元 key = `partKey#n`，两侧 resolve 顺序一致 → 客户端/服务端键相同。

**伤害**（`applyArmorDamage`）：命中单元 → 扣该单元自己的 HP（0 一次即"失效"，**永不脱落**，
符合"轮胎/履带不该消失"）；已失效的单元视作破洞，之后的命中**穿到车体**（避免死钢当盾牌）。
装甲取单元自己的 `av`（有的话），否则部件的 `armor` 分面值。

**同步**：`WEAPON_SELECTION` 的 `"dmg"` 从布尔改成**按部件一个状态串**（`"1010"` = 4 颗轮子里 0/2 号失效），
`isUnitDown` 两端都能判（服务端读本地状态，客户端读串的第 n 位）。渲染层据此**按骨骼变黑**：
`VehiclePartLayer.renderForBone` 传 `isPartDamaged(key) || isUnitBoneDown(key, bone)` —— 打坏哪颗轮子哪颗变纯黑。

**物理**（每 tick `updateDriveIntegrity()`，两端都算以保证客户端预测一致）：
- `gripMultiplier = 1 - lostWheels/totalWheels*0.75`，物理里所有"轮胎能不能抓住"的地方改读
  `gripLimit() = maxLateralG * gripMultiplier`（牵引力限制、侧向抓地上限、漂移阈值、坡度阻力、刹车参考）；
- `steerMultiplier = 1 - lostSteering/totalSteering*0.75`，乘在转向角速度 `omega`/`driftOmega`/
  甩尾转速地板/前轮视觉转角上；
- 履带：`trackLeftFactor`/`trackRightFactor = 1 - lostSide/totalSide`，
  推进力乘 `(left+right)/2`（`trackThrustFactor`），另外按 `(left-right)` 叠加一个偏航
  （`TRACK_ASYM_OMEGA = 0.9 rad/s`，`trackDriveAsymmetry`）——一边全失时踩油门就自转，
  两边全失推进力为 0 = 不能动。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`）。
**未进游戏实测**。

**过程事故（已修复）**：本轮误用 write 覆盖了 `PackManager.java`，已用 `git show HEAD:…` 恢复，
并用 Vineflower 反编译 `build/classes` 里上一版 class 逐项核对，重新应用了本轮的两处改动
（`ObbDef` 的 av/health 解析、槽位级 OBB 绝对坐标修复 + 单元生成）。git diff 确认只剩本轮预期改动。

**补充（同日）：轮胎也扣加速；单元分别变黑**
- **加速**：`driveThrustFactor()` 对轮式底盘返回 `gripMultiplier`（= 1 - 失去轮胎/总轮胎 × 0.75），
  推进力（`forwardDriveAccel` / `reverseDriveAccel`）都乘它 —— 四颗全坏只剩 25% 加速。
  履带仍走 `(left+right)/2`（一边全失 = 半推力 + 自转偏航，两边全失 = 0）。
- **逐单元变黑**：原来只在整组单元全灭时才黑。现在渲染层给的是**每根地基骨**的状态：
  `VehiclePartLayer.renderPart` 把骨枢轴换算成车体局部坐标（`x/16, y/16, -z/16`，与
  `PackManager.modelUnitsToLocal` 同规则），调 `VehicleWheelEntity.isUnitAtDown(partKey, boneLocal)`
  —— 取该部件里**离这根骨最近的那个单元**，只黑它。于是：
  - 轮式（每根车轮骨一个单元）：打坏哪颗轮子哪颗变黑；
  - 履带（每段一个盒、骨不绑单元）：每根负重轮取最近的那一段，打坏的段只黑那一段附近的轮子。
  整组全灭时仍由 `isPartDamaged` 兜底整个部件变黑。

**服务端实测（临时探针，已删）**：
```
m12  medium wheel#0..#3  kind=STEERING_WHEEL hp=1 av=NaN bone=wheelL0Turn/wheelR0Turn/wheelL1/wheelR1  c=±1.02,0.54,±
m808 track#0..#3        kind=TRACK hp=20 av=1  left=true,true,false,false  c=(2.5/3.0/-2.5/-3.0, 0.5, ±)
```
（m12 四颗都命名为 "steering wheel" → 4 个转向单元，各占 25% 转向与 25% 抓地/加速。）

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`，无 TEMP-DEBUG）。

**修正（同日）：统一穿透曲线、取消跨部件伤害、乘员伤害改为平分**
- **曲线统一为 100/70**：`ArmorMath.penetrationMultiplier` = ap>av **100%** / ap=av **70%** /
  ap<av `max(0, 5-(av-ap)×10)%`；删除 `corePenetrationMultiplier`，`hitObb` 对所有盒（配件与车体）用同一条。
  **所有伤害都不再有 >100% 的"穿透加成"**。
- **伤害不再跨部件转移**：命中已失效的单元（打坏的轮胎/履带段）现在**完全不造成伤害**（之前会当"破洞"穿到车体）。
  即每个部件/单元只吃自己的命中，核心 HP 只被命中车体盒的伤害削减。
- **乘员伤害改为平分**：只有**核心（车体盒）**受伤才牵连乘员，公式
  `池 = max(0, 核心伤害 - 该面av × 5) × clamp(100% - 可靠度, 0, 1)`，然后是**全体成员平分**（`hurtCrew`），
  用同一个 DamageSource 结算。新增 `hurtCore(source, amount, faceAv)` 统一入口；`hurt()` 走
  `hurtCore(..., 0)`（无命中面信息时不减免），`HURT_EVENTS` 的一击音效也随之从 `hurt` 移到 `hurtCore`，
  保证炮击车体也会有"被击中"反馈。
- 文档 `docs/m12datasample.md` 的 armor / reliability 段同步。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`）。**未进游戏实测**。

### 2026-10-28 — 载具被击毁：概率殉爆 / 变残骸

**需求（用户）**：载具损坏时按 `100% - 可靠度` 的概率爆炸（威力由重量与可靠度决定）；没爆就整台变黑、
不可驾驶也不可乘坐、生命值保留 25%；这个残骸再被打掉时来一发威力 1、不破坏方块的爆炸。

**实现**（`VehicleWheelEntity`）：
- `setHealth` 血量归零不再直接 `discard`，改为 `onDestroyed()`：
  - 已是残骸 → `explodeVehicle(1.0, false)`（威力 1、`ExplosionInteraction.NONE` 不破坏方块）+ 移除；
  - 否则掷骰 `random < clamp(1 - reliability, 0, 1)`：命中 → 殉爆
    `explodeVehicle(detonationPower(), true)`（破坏地形）+ 移除；
  - 未爆 → 变残骸：`wrecked = true`、HP = `max(1, maxHealth * 25%)`、黑化、封车，`destructionHandled` 复位，
    之后被打掉会走上面第一条。
- `detonationPower()` = `clamp(sqrt(mass / 800) * (1 + 2 * clamp(1 - reliability, 0, 1)), 1, 32)`：
  质量越大、越不可靠，殉爆越大（m12 级 ≈ 2~3，m808 级 ≈ 10~13）。
- `destructionHandled` 防止殉爆的爆炸波把自己再打一次（递归）。
- 先 `ejectPassengers()` 再爆（乘员会被自己的殉爆波及，符合直觉）。
- **残骸状态同步**：`WEAPON_SELECTION` 新增 `"wreck"` 布尔（不新增同步访问器）；服务端在
  `updateTurretState` 每 tick 重新写入，掉血那一帧由 `publishWreck()` 立刻写一次。`isWrecked()` 两端可用。
- **封车**：`canAddPassenger` 与 `mobInteract` 的坐乘分支都加了 `!isWrecked()`，残骸不可驾驶/乘坐。
- **黑化**：`VehicleWheelRenderer.getRenderColor` 在残骸时返回 `0xFF000000`（GeckoLib 把它乘进底盘模型每个顶点，
  与部件黑化同一套机制），`VehiclePartLayer` 里 `damaged = isWrecked() || …` 让所有配件一起黑。
- 残骸**不再自愈**（`updateRepair` 直接返回），并持久化到 NBT `"wreck"`。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`）。**未进游戏实测**。

**补充（同日）：残骸自燃 —— 每 20 tick 掉 1 血 + 浓烟/岩浆粒子**
- `tick()` 里（仅服务端、仅残骸）调用 `updateWreckBurn()`：每 **20 tick 扣 1 点 HP**（`WRECK_TICKS_PER_HP`），
  扣到 0 自然走 `onDestroyed` → 那发威力 1、不破坏方块的收尾爆炸。
- 同函数每 tick 发粒子（`ServerLevel.sendParticles`，只发给看得到的人）：
  `LARGE_SMOKE` 每 tick 5 个、`LAVA` 隔 tick 3 个、`FLAME` 每 4 tick 4 个，散布半径按车体宽度算，
  所以是一台正在冒烟、冒火、往外崩岩浆的残骸。
- 残骸仍然不自愈（`updateRepair` 提前返回），所以 25% HP 会一路烧到 0。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`）。**未进游戏实测**。

### 2026-10-29 — 新增两种流体燃料：diesel / gasoline

**需求（用户）**：新增 `diesel`（深黄）与 `gasoline`（偏白淡黄）两种流体，桶装材质都用
`assets/haloomnimotive/textures/item/tank.png`；流动性同水；碰到岩浆/火/在下界放置会爆炸；
碰到水会把水顶掉。

**注册**（`HaloOmniMotive`，新增两个 DeferredRegister + 各自 `register(modEventBus)`）：
- `FLUID_TYPES`（`NeoForgeRegistries.Keys.FLUID_TYPES`）：`diesel` / `gasoline`，density 1000、
  viscosity 1000、`motionScale 0.014`（与水的运动手感一致）、`canDrown(false)`。
- `FLUIDS`（`Registries.FLUID`）：每种燃料一对 `BaseFlowingFluid.Source` / `.Flowing`，
  `Properties` 用 **水的参数**：`slopeFindDistance(4)`、`levelDecreasePerBlock(1)`、`tickRate(5)`、
  `explosionResistance(100)`，所以铺开/回落速度与水面完全一致。
- `BLOCKS`：`diesel` / `gasoline` 两个 `FuelFluidBlock`（`LiquidBlock` 子类），属性
  `replaceable/noCollission/liquid/randomTicks/pushReaction DESTROY`。
- `ITEMS`：`diesel_bucket` / `gasoline_bucket`（`BucketItem` + `craftRemainder(BUCKET)`），
  两个都进创造模式页签，物品模型 `layer0 = haloomnimotive:item/tank`。

**行为**（`fluid/FuelFluidBlock`）：
- `randomTick` / `onPlace` 触发一次 `react()`：邻接 **岩浆/火/灵魂火/岩浆块/营火/灵魂营火**，
  或所在维度 `dimensionType().ultraWarm()`（下界）→ 先 `removeBlock` 再 `explode`（柴油 3.0、汽油 4.0，
  破坏方块）+ 一撮岩浆粒子；这样一大滩燃料是"一格接一格"地炸，而不是同一 tick 连环炸成卡顿源。
- **顶掉水**：六个方向上的 `WATER` / `FLOWING_WATER` 直接被替换成本流体（燃料比水轻、把水挤开）。

**客户端**（`HaloOmniMotiveClient`）：
- `RegisterClientExtensionsEvent` 注册两种 `IClientFluidTypeExtensions`：still/flow 复用
  `minecraft:block/water_still|water_flow`，`getTintColor` 分别 **0xFFB08A1E（深黄）**、
  **0xFFF7EDC0（偏白淡黄）**——不需要新贴图。
- `FMLClientSetupEvent` 里 `ItemBlockRenderTypes.setRenderLayer(fluid, RenderType.translucent())`
  （source 与 flowing 都设），所以像水一样半透明而不是实心块。

**资源**：`models/item/{diesel,gasoline}_bucket.json`、`blockstates/{diesel,gasoline}.json`、
`models/block/{diesel,gasoline}.json`（只需 particle）、`lang/en_us|zh_cn` 的
`block./fluid_type./item.` 六条中英文名。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常启动（`3 bases, 52 attachment files`，无异常）。
**未进客户端实测**（客户端渲染/贴图需进游戏确认）。

**修复（同日）：燃料流体把水顶掉时栈溢出崩溃**
崩溃报告 `crash-2026-10-29_12.36.13-server.txt`：
```
java.lang.StackOverflowError: Exception ticking world
  at FuelFluidBlock.displaceWater
  at FuelFluidBlock.react
  at FuelFluidBlock.onPlace
  at Level.setBlock ...
```
**根因**：`onPlace` 里改方块 → 新方块又触发 `onPlace` → 又改方块 …… 燃料倒进水里时，替换水的每一次
`setBlock` 都在**同一个调用栈**上递归下去，水越多栈越深，直接爆栈。

**修复（按用户要求"接触的爆炸应该清除接触的部分"）**：
1. **`onPlace` 不再改世界**：只 `level.scheduleTick(pos, this, 1)`；所有实际工作移到
   `tick()`（延迟 tick）与 `randomTick()`——都在正常世界 tick 阶段，安全。
2. **爆炸前先清除接触的整片燃料**：`detonate()` 用 6 邻接洪水填充（上限 `MAX_POOL_CLEAR = 1024`）
   收集**连通的那一滩燃料**，用 `UPDATE_CLIENTS` 一次性清空，然后在接触点**只炸一次**
   （威力 = 基础值 + 池子大小的小幅加成）。这样一滩油是"一下炸掉"，不会再一格一格连环殉爆。
3. **点火检测更灵敏**：新增 `neighborChanged`——旁边出现岩浆/火/岩浆块/营火，立刻 `scheduleTick`
   （不再依赖随机 tick，加载但不 ticking 的区块也能响应）；`isHot(BlockState)` 抽成公共判定。
4. 实测（临时探针，已删）：把 6×6 柴油铺在水上并强制区块 ticking —— 水被逐格替换成柴油、
   **无异常无崩溃**（此前正是在这一步爆栈）；把岩浆放在边上会被 `hot=true` 命中并调度反应。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`），
临时探针与调试日志已全部移除。

**补充（同日）：爆炸后在原流体覆盖区留下火**
`FuelFluidBlock.detonate()` 在爆炸**之后**调用新增的 `igniteFootprint(level, pool)`：
遍历洪水填充收集到的、原本被燃料覆盖的每一格，若该格现在是空气、且其**下方方块是实心**（`isSolidRender`），
就在那里放 `minecraft:fire`（`UPDATE_CLIENTS`，不引发连锁方块更新）。
先炸后点火，避免自己刚放的火被爆炸吹灭；只放在有支撑的位置，避免放出一片下一个 tick 就消失的悬空火。

**调整（同日）：删除"顶掉水"机制**
`FuelFluidBlock` 里的 `displaceWater` 与其调用全部删除（以及 `FluidState` / `Fluids` 两个 import 和相关注释）。
现在燃料碰到水不会替换水，只是按正常流体规则被水挡住/共存；`tick()` / `randomTick()` 只剩点火判定，
点火检测（`neighborChanged` + `isHot` + 下界自动引爆）、整片清除后一次爆炸、以及爆炸后按原覆盖区留火全部保留。
（顺带说明：栈溢出崩溃的修复不依赖该机制——`onPlace` 只调度 tick 这一条是根本保障。）

### 2026-10-29 — 新增地毯形方块 `studio_base`

**需求（用户）**：做一个地毯模型的方块 `studio_base`，贴图用
`assets/haloomnimotive/textures/block/studio_base.png`，硬度同石头、不可燃、可含水。

**实现**：
- 新增 `block/StudioBaseBlock`：`extends CarpetBlock`（直接复用原版地毯的 1/16 形状/碰撞/支撑判定）
  并 `implements SimpleWaterloggedBlock`：
  - 新增 `WATERLOGGED` 状态 + `createBlockStateDefinition`；
  - `getFluidState`：含水时返回水源头 → 桶/流体逻辑能正常灌入与抽出；
  - `updateShape`：含水时 `scheduleTick(WATER)` 让水继续流动更新；
  - `propagatesSkylightDown = true`（薄块不挡光）。
- 注册：`STUDIO_BASE_BLOCK` + `STUDIO_BASE_BLOCK_ITEM`（`registerSimpleBlockItem`），已加进创造页签。
  属性 `.strength(1.5F, 6.0F)`（石头硬度/抗爆）、`.sound(SoundType.STONE)`、`noOcclusion`、
  不 `isViewBlocking`/`isSuffocating`；**没有** `ignitedByLava()`，所以不可燃。
- 资源：`blockstates/studio_base.json`（`waterlogged=false|true` 两个变体都指向同一模型）、
  `models/block/studio_base.json`（`parent: minecraft:block/carpet`，`wool` 换成
  `haloomnimotive:block/studio_base`）、`models/item/studio_base.json`（父块模型）、
  `lang/en_us|zh_cn` 名称（Studio Base / 工作室底板）。

**顺带修掉**：给 lang 追加条目时在最后一个条目留了逗号，导致
`MalformedJsonException ... Expected name at line 104`；已修好并用 JSON 解析校验两种语言各 102 条。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`，无 lang 报错）。
**未进客户端实测**（模型/贴图需进游戏确认）。

### 2026-10-29 — 新增 `studio_cmd`（录影棚控制台）+ 第一页 GUI

**需求（用户）**：`studio_cmd` 方块：2 格高、4 面朝向、背面可接 `studio_base`；水平摆放的
3x3~16x16（比例不限）`studio_base` 组成 studio 结构；单个 studio 能读取停在其上的载具信息；
`studio_cmd` 可连入 studio 获得控制台功能；GUI 照抄车床（`lathe_text` → `cmd_text`），第一页
"载具详细"，下方车床同款大按钮（`latheh5_btn.png`），依次列出底盘与改装、悬停显示细节，右上角保留小图标。

**实现**：
- `block/StudioCmdBlock`：`BaseEntityBlock`，状态 `FACING`（4 向）+ `HALF`（上下两半）。
  放置时要求**背面**（`FACING` 的反面）贴着 `studio_base`（`hasBaseBehind` / `canSurvive`）；
  自动放置/拆除上半；任一半消失整台消失；右键打开 GUI（锚定下半，它才持有方块实体）。
- `block/entity/StudioCmdBlockEntity`：
  - `scanStudio()`：从背面那格开始，在同一 Y 层做 6→4 邻接洪水填充（只走水平方向），
    得到 min/max 与格数，`Studio.valid()` 要求 3x3~16x16 **且** `area == w*d`（实心矩形）；
  - `parkedVehicle(studio)`：在底板范围内、底板上方 3 格内找最近的 `vehicle_wheel`；
  - `vehicleRows()`：第一行"底盘 · id"（质量/生命/可靠性/装甲/底板尺寸），之后每个已装配件一行
    （质量/生命/可靠性/装甲/是否损坏），行末附 `icon:<texture>` 供 GUI 取小图标。
- `menu/StudioCmdMenu`：无槽位，只带方块坐标（`stillValid` 同车床的写法）。
- `network/StudioInfoPayload`（服务端→客户端，行+提示）、`StudioRefreshPayload`（客户端→服务端，
  大按钮/打开界面时请求刷新）；已在 `registerPayloads` 注册。
- `menu/client/StudioCmdScreen`：沿用 720x405 画布：`smooth_dark_bg` 背景、`white_line_bg` 分隔线、
  **`cmd_text.png` 标题条**、页签"载具详细"（i18n）、7 行可滚动列表（悬停 `renderComponentTooltip`）、
  底部 `latheh5_btn.png` 大按钮（点一下重新扫描）、右上角最多 6 个配件图标。
- 资源：`blockstates/studio_cmd.json`（8 个 half×facing 变体）、`models/block|item/studio_cmd.json`
  （暂用 `block/studio_base` 贴图占位，等你给专属贴图）、`lang/en_us|zh_cn` 5 条（方块名/页签/刷新/提示/
  等待文案，各 107 条 JSON 校验通过）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`，无异常）。
**未进客户端实测**：需进游戏确认 2 格高摆放、背面贴底板才能放、GUI 外观与列表/悬停/图标。

**修正（同日）：studio_cmd 改名为"工作室控制台"、接上 geo 模型、修打开 GUI 崩溃**
- **崩溃根因**：`STUDIO_CMD_MENU` 注册成了**普通 `MenuType`**，但 `player.openMenu(provider, writer)` 会把方块坐标
  写进额外数据；客户端用普通 `MenuType::new` 建菜单时**从不读这段缓冲**，多出来的字节让打开界面直接崩。
  改为 `IMenuTypeExtension.create((id, inv, buf) -> new StudioCmdMenu(id, inv, buf.readBlockPos()))`，
  客户端工厂会 `readBlockPos()` 消费掉这段数据。
- **geo 模型接入**：`StudioCmdBlockEntity` 实现 `GeoBlockEntity`（空的 controller 列表 + 动画缓存），
  `StudioCmdBlock.getRenderShape` 改为 `ENTITYBLOCK_ANIMATED`；新增
  `block/entity/client/StudioCmdModel`（geo `geo/studio_cmd.geo.json`、贴图 `textures/block/studio_cmd.png`）
  与 `StudioCmdRenderer`（`GeoBlockRenderer`），并在 `EntityRenderersEvent.RegisterRenderers` 注册。
  动画资源暂时指向 `animations/lathe.animation.json`（控制台 geo 没有动画骨，不会播放；指向不存在的文件
  会让 GeckoLib 每帧报错）。上半格没有方块实体，因此不额外渲染，2 格高模型由下半锚点整体绘制。
- **改名**：`block.haloomnimotive.studio_cmd` 中文改为 **"工作室控制台"**（英文 Studio Console 不变）。
- **界面加固**：`StudioCmdScreen` 只接受**当前这台控制台**的 payload（坐标不匹配就忽略）、
  不再重复调用 `renderBackground`/`renderTooltip`（`super.render` 已经画了），滚动/图标都走 `rows()`。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`，无异常）。
**未进客户端实测**：请再打开一次控制台 GUI 确认不再崩溃、模型是否按 geo 显示。

**修正（同日）：工作室控制台 GUI 崩溃根因 + 放不下来**
从客户端日志 `logs/2026-10-29-2.log.gz` 找到真实异常：
```
Failed to handle advanced open screen from server.
java.lang.UnsupportedOperationException: Payload haloomnimotive:studio_refresh may not be sent to the server!
  at StudioCmdScreen.init(StudioCmdScreen.java:83)
  at Minecraft.setScreen ...
```
**根因**：`StudioRefreshPayload` / `StudioInfoPayload` **根本没有注册**（之前那次插入注册代码的替换因换行符没生效），
客户端一开界面就 `sendToServer` 一个"不允许发往服务端"的负载，异常穿过 `Minecraft.setScreen` 直接把客户端带崩。

**修复**：
1. 在 `registerPayloads` 里补上注册：`StudioRefreshPayload` → `playToServer`、`StudioInfoPayload` → `playToClient`。
2. `StudioCmdScreen.init()` 与按钮点击处都 try/catch 包住发包，网络异常只记一条 warn，绝不再拖崩界面。
3. **放不下来**：`getStateForPlacement` 不再要求"背面必须贴 studio_base"（返回 null 导致放不下），放置永远成功；
   `canSurvive` 只给上半格做支撑判断。新增 `StudioCmdBlock.findFloorSeed()`：扫描底板时依次尝试
   **背面 → 下方 → 四个水平邻格**，所以无论怎么摆只要贴着底板都能识别 studio；完全没贴则在 GUI 里显示
   "未连接 studio_base"。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`）。
**未进客户端实测**：请再试放一次控制台（应能放下）并打开 GUI（应不再崩、能显示行）。

**修正（同日）：工作室控制台 GUI 全面改用车床同款卡片**
用户指出"gui 按钮卡片要使用车床同款"。原来的自绘深色条 + 220x40 大按钮全部删掉，改为**完全复用 `LatheScreen` 的卡片体系**：
- 卡片尺寸/间距/起始点与车床完全一致：**118x152，间距 4，起点 (58,147)**，右侧视口、滚轮**横向滚动**（带缓动），并做 scissor 裁剪。
- **第 0 张卡片 = 车床同款大按钮**，材质 `latheh5_btn.png`（本身就是 118x152 的卡片），点击重新扫描；
  中间大字 "重新扫描/SCAN"（i18n `haloomnimotive.studio.refresh.short`），底部 20px 名条写 "刷新"。
- **其余卡片 = 每行一张**（先底盘，再每个配件）：正常用 `latheh5_btn_c.png`，
  异常/已损坏用 `latheh5_btn_r.png`；图标按车床的 `iconSize()` 读真实像素尺寸**等比塞进 118x131 图标区**并居中；
  没有图标就把标签画在图标区；底部 20px 名条按车床规则自动缩放字号（4px 内边距）。
- 悬停仍是整卡区域显示明细 tooltip（按横向滚动偏移换算坐标）。
- 右上角保留配件小图标（车床 selected-icons 的位置）。
- `cmd_text.png` 标题条、`white_line_bg.png` 分隔线、`smooth_dark_bg.png` 背景、720x405 画布与 UI 缩放全部沿用。

**同时修掉一个 lang 报错**：追加 `refresh.short` 时最后一条留了逗号导致 JSON 非法，已修正并校验（中英各 108 条）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`，无 lang 报错）。

**修正（同日）：文案统一为"工作室"**
`haloomnimotive.studio.refresh.tip` 里的"录影棚"改为"工作室"；现已确认 `zh_cn.json` 中：
`block.haloomnimotive.studio_base` = 工作室底板、`block.haloomnimotive.studio_cmd` = 工作室控制台、
`haloomnimotive.studio.page.detail` = 载具详细、`refresh` = 刷新、`refresh.tip` = 重新扫描工作室底板与停在上面的载具、
`refresh.short` = 重新扫描，全文件再无"录影棚"字样（JSON 108 条校验通过）。

**补充（同日）：工作室上有多台载具时只认最早停上去的那台**
- `StudioCmdBlockEntity` 新增 `parkedSince`（`UUID -> 首次进入底板的 gameTime`），由新增的
  **服务端 ticker**（`StudioCmdBlock.getTicker`，每 20 tick 扫一次底板）维护：
  车一进底板范围就盖时间戳，离开就删除条目 —— 所以"最早"是**实际停车时间**，而不是打开 GUI 的时间。
- `parkedVehicle()` 改为在候选车中取**时间戳最小**的那台（同 tick 才用距离做平手判定），
  不再单纯取离中心最近的。
- 该映射写入 NBT（`parked since`），重载后停车顺序不会重排。
- 只有**当前仍在底板上**的车参与比较：最早那台开走后，控制台自动换成剩下的最早一台。

**修正（同日）：工作室控制台 GUI 五项调整**
1. **移除"重新扫描"按钮**：卡片行的第 0 张按钮卡与它的点击逻辑删除；改为**屏幕每 2 秒自动请求刷新**
   （`renderBg` 里计数，`AbstractContainerScreen#tick` 是 final 不能覆盖），所以数据仍然实时。
2. **底盘显示图片**：`vehicleRows()` 给底盘行补了 `icon:<base.icon>`（`ResolvedVehicle.base().icon()`），
   卡片按车床规则等比塞进 118x131 图标区 —— 之前底盘行没有图标所以只能退化成文字。
3. **右上角小图标不再拉伸**：改为按 `iconSize()` 读真实尺寸、**保持宽高比**塞进 18x18 单元格居中
   （之前直接把整张贴图缩放到 18x18，非方形图标被压扁）。
4. **下方文字本地化恢复**：行标题与 tooltip 行改为**翻译键 + `|` 参数**（服务端只发键与数值，客户端用本地
   语言表解析）：`haloomnimotive.studio.row.chassis|m808`、`...row.part|槽位|id`、
   `...tip.mass|123`、`...tip.armor|16|10|10`、`...tip.damaged` 等；新增 17 条中英文（两种语言各 125 条校验通过）。
   非键文本仍在客户端原样显示，`icon:` 行单独抽出来当图片。
5. **卡片贴图**：所有卡片统一使用 **`gui/latheh5_btn.png`**（`_c`/`_r` 变体不再使用）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`）。**未进客户端实测**。

**修正（同日）：右上角图标尺寸 + 配件名本地化**
1. **右上角图标"太小"**：我上一版把图标**同时**限制在 18x18 内（`min(18/w, 18/h)`），宽图标就被压成 18x9。
   现在**照抄 `LatheScreen.drawSelectedIcons`**：高度固定 `SELECTED_ICON_HEIGHT = 18`，宽度按图标自身
   宽高比算（`18 * w / h`），整排右对齐、间隔 4 —— 宽的底盘/配件图会画成宽条而不是小方块。
2. **配件名没本地化**：配件名不在 mod 语言表里，而在**内容包**的 `name` 字段。改为在客户端用
   `PackManager.partLocalizedName(partId, language)` 取（与 `PartAppearance.displayName()` 同一来源），
   槽位名用 `haloomnimotive.tag.<槽位>`，底盘名用 `haloomnimotive.base.<id>`；
   行标题改为 `part|<槽位>|<配件id>` / `chassis|<id>` 的规格串，由客户端解析成
   "%s - %s"（`haloomnimotive.studio.row.part` / `row.chassis`）。之前直接发中文串所以切语言不生效。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`）。**未进客户端实测**。

**补充（同日）：右上角小图标补上悬停提示**
- `drawTopIcons()` 现在给每个图标登记一个 `HoverArea`，提示内容是**该行翻译后的名称**
  （`translate(row.label())`，即"槽位 - 配件名"/底盘名），与车床给 selected icons 加悬停提示的做法一致。
- `HoverArea` 新增 `scrolled` 标记：卡片行的区域随横向滚动偏移命中，**右上角图标不随滚动**，
  命中测试用未偏移的 `rawX`；之前只有一套坐标，加图标提示会点不到。

**修正（同日）：工作室控制台只允许"背面"连接底板**
`StudioCmdBlock.findFloorSeed()` 之前为了能放下而放宽成"背面 → 下方 → 四个水平邻格"，现在收紧为**只看背面**
（`pos.relative(facing.getOpposite())`）：只有贴着 `studio_base` 的那个面才算连接，下方/侧面都不算。
放置本身仍然不受限制（避免再次"放不下来"），背面没有底板时 GUI 第一行显示"未连接 studio_base"
（提示文案已写明"控制台必须贴着 studio_base"）。

### 2026-10-29 — 新增 `gas_station`（加油站）方块 + 控制台"加油站"页

**需求（用户）**：三格高、有储罐/电池属性（16 桶液体 或 1600 FE）、只接受汽油/柴油/电、
三者同时只允许存在一种（有其一即拒绝另外两者）、敲碎不保留内容、背面能连 `studio_base`；
连接后在工作室控制台的 GUI 里多出"加油站"页，下方大按钮显示储量/容量；一个地基可连多个加油站，
按"加油站1""加油站2"编号分页。

**实现**：
- `block/GasStationBlock`：`PART`(0..2) + `FACING` 三格高柱体；放置需上方两格空、三格同时生成，
  任意一格被破坏整柱一起消失（`playerWillDestroy` / `updateShape`）；仅底部格持有方块实体；
  `findFloorSeed()` 只认**背面**贴 `studio_base`；渲染 `ENTITYBLOCK_ANIMATED`（用你放的
  `geo/gas_station.geo.json` + `textures/block/gas_station.png`，新增 `GasStationModel`/`GasStationRenderer`）。
- `block/entity/GasStationBlockEntity`：实现 `IFluidHandler` 与 `IEnergyStorage`；
  `Kind{NONE, DIESEL, GASOLINE, ENERGY}` 做**互斥**：
  空罐时先到的类型锁定，之后 `fill`/`receiveEnergy` 对其它类型一律返回 0；抽空后回到 NONE 才接受另一种；
  储量 16000 mB / 1600 FE，NBT 持久化（`kind`/`fluid`/`energy`），破坏不保留内容。
- 能力注册：`RegisterCapabilitiesEvent` 里给 `GAS_STATION_BE` 注册
  `Capabilities.FluidHandler.BLOCK` 与 `Capabilities.EnergyStorage.BLOCK`（管道/电缆/桶都可接入）。
- 控制台侧：`StudioCmdBlockEntity.stationInfos()` 扫地板格的四邻，只接受**背面正对该地板格**的加油站，
  按坐标排序（编号稳定）；`StudioInfoPayload` 增加 `stations`（kind/amount/capacity）。
- GUI：`StudioCmdScreen` 增加**页签行**（载具详细 + 加油站1..N，可点击切换，当前页白色）；
  加油站页左侧是加油站卡片（汽油/柴油显示对应桶图标，电显示"电力"，空显示"空"），
  右侧"大按钮"卡片用 `latheh5_btn.png` 显示 **amount / capacity + 单位（mB / FE）**。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`，无异常）。
**未进客户端实测**：需确认三格高摆放/整柱拆除、互斥输入、控制台多页与编号。

**补充（同日）：加油站用桶右键输入 / Shift 右键取出**
`GasStationBlock.useItemOn()`：
- 手持**柴油桶 / 汽油桶**普通右键 → 往加油站里倒 1000 mB（`IFluidHandler.fill`），桶换成空桶；
  若加油站已存另一种燃料或已满，`fill` 返回 0，什么也不做（互斥规则在这里生效）。
- 手持**空桶** Shift 右键 → 从加油站抽 1000 mB（`drain`），得到对应燃料桶；没有可抽的则无事发生。
- 客户端这两个分支返回 `SUCCESS` 抢先消费交互，**避免桶把液体方块倒在地上**；其它物品（储罐、电缆、电池）
  仍然走 capability。
- `replaceHeld()`：生存消耗一个手持物，创造不消耗；手上还有剩就塞背包，塞不下就掉落。

**修复（同日）：Shift 右键抽不出液体**
根因在**原版**：`ServerPlayerGameMode.useItemOn` 里
```java
boolean flag1 = player.isSecondaryUseActive() && flag && ...;   // 潜行且手上有东西
if (event.getUseBlock().isTrue() || (event.getUseBlock().isDefault() && !flag1)) {
    blockstate.useItemOn(...)   // 潜行时整段被跳过
}
```
**潜行 + 手上有物品时方块交互被完全跳过**，改为走物品自身的 `useOn`，所以我的 `useItemOn` 从来没被调用到。

修复：
1. `HaloOmniMotive` 新增 `PlayerInteractEvent.RightClickBlock` 处理器：目标是加油站且手上是空桶/柴油桶/汽油桶时
   `event.setUseBlock(TriState.TRUE)`，强制走方块路径 —— 于是 **Shift 右键取液**生效。
2. 顺带放宽：**空桶普通右键**也能取液（空桶在这里没有别的用途），不再只依赖 Shift 手势。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`）。

**修复（同日）：设计台 / 车床的碰撞改成整机合并形状**
之前是"一个格子塞满 1x1 隐形方块"的笨办法：
- 每个 footprint 格都是一个满方块 → 车床上半（模型高约 1.9 格）**完全没有碰撞**，人可以直接走进机器里；
- 设计台的 2x1 满方块又把模型外的大片空气变成隐形墙。

现在：
- `MultiBlockHorizontalBlock` 用 `mergedShape(state)` 生成**整机一个形状**：footprint 的每个底层格贡献一根
  `0..bodyHeight*16` 的柱子，`getShape` 与 `getCollisionShape` 都用它（形状允许超出单格，MC 支持），
  所以选择框、碰撞都是整台机器一整块，高度覆盖到模型顶部。
- 高度由新抽象方法 `bodyHeight()` 提供：设计台/车床都是 **1.875 格**（按 geo 实际测得的模型高度）。
- `CollisionFillerBlock.getShape()` 改为 **`Shapes.empty()`**：它只作为"此格被占用、不可建造"的标记
  （以及破坏/右键转发给主机），不再自带 1x1 碰撞或描边。

**修复（同日）：碰撞只有一格 + 选择框巨大**
现象反馈："碰撞只有一格，准心的框巨大"。根因是我上一版把整机做成**一个跨格的大形状**：
- 大形状让**选择框**变成一整块（所以框巨大）✔
- 但**实体碰撞只查询实体自身覆盖到的格子**（`BlockCollisions` 按实体 AABB 覆盖的方块位置逐个取
  `getCollisionShape`），跨到邻格的那部分形状根本不会被查询到 → 只有主机那一格有碰撞（所以"只有一格"）。

正确做法是**每个 footprint 格各自持有本格形状**（碰撞与选择框都按格），于是：
- 恢复 `cellShape()` 抽象方法（设计台/车床都返回 `Block.box(0,0,0,16,16,16)`），`getShape` 用它，
  `getCollisionShape` 走默认（= getShape）；删掉 `mergedShape()`。
- `CollisionFillerBlock.getShape()` 恢复 `Shapes.block()`：占位格自己提供一格碰撞。
- **车床** footprint 补上**第二层**（2x2x2）：模型约 1.9 格高，之前只有底层 4 格，上半永远没碰撞；
  现在 8 格都有 filler，上半也实心。设计台本来就有两层（2x1x2）保持不动。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（`3 bases, 52 attachment files`）。

**调整（同日）：车床改为 高1 × 长2 × 宽2**
按反馈把刚才加的**第二层 filler 撤掉**：`LatheBlock.footprintOffsets()` 回到单层 2x2（4 格），
即车床碰撞为 **1 格高、2x2 平面**；`cellShape()` 仍是 `Block.box(0,0,0,16,16,16)`，每格自带碰撞与选择框。
设计台（2x1 两层）未动。

---

### 2026-10-30 — 功能：载具 GUI（维修 / 存储 / 燃料 / 成员）

**需求（用户）**：给载具加 GUI，先照抄车床；四页分别为维修、存储、燃料、成员。
（问过用户：打开方式 = **潜行右键 + 骑乘时按 E**；燃料页本轮**只显示**类型/容量/消耗，因为载具还没有真正的燃油存量；轮胎/履带**一次维修修全部**，未损坏部件 +20%，已损坏部件回到 20% 并解除损坏，且不受 <50% 限制。）

**界面**（`VehicleScreen`，完全复用 `LatheScreen` 的 720x405 画布方案）：
- 背景 `smooth_dark_bg.png`、横线 `white_line_bg.png`（y=123）、标题条 `lathe_text.png`（58,89，364x26）、
  页签行（58,127）、卡片行（58,147，118x152、间距 4、横向滚轮滚动）、右上角载具部件图标条。
- 四页页签：**维修 / 存储 / 燃料 / 成员**；卡片底部 20px 名称带写部件名，图标按真实像素等比缩放。
- 维修页卡片：图标 + 名称 + 生命值文本；右上角文字区（89,3)-(111,25) 平时显示百分比；
  **冷却时整页卡片材质切到 `latheh5_btn_r.png`**，该区域显示剩余秒数；可维修时文字转红、悬停提示"点击维修"。
- 存储页：每个带 `storage` 的部件一张卡（底盘也算一张），显示格数与已用格数，点击打开原版容器。
- 燃料页：燃料类型卡（柴油/汽油桶图标 + 本地化名称，无引擎则"无燃料"）+ 油箱容量卡（容量 mB / 最大消耗 mB/t）。
- 成员页：每位乘员一张卡——头像（`PlayerFaceRenderer` 画 uuid 对应皮肤）、名称、职务（驾驶员/炮手/乘员）、生命值。

**数据流**：屏幕完全不自己读世界——服务端 `VehicleWheelEntity.buildVehicleInfo()` 打包
`VehicleInfoPayload`（部件 HP/损坏/单元数、货舱格数、燃料、乘员），名称仍走**本地化 spec**
（`chassis|<id>` / `part|<槽位>|<配件id>`，客户端 `SpecText` 解析），与影棚控制台同一套约定。
按钮动作统一走 `VehicleActionPayload`（`refresh` / `repair` / `open` / `storage`），服务端校验距离后执行并总是回传新面板。

**维修规则**（`VehicleWheelEntity.tryRepair`）：
- 未损坏部件：HP < 50% 上限可修，恢复 **+20% 上限**；
- 已损坏（打穿一次）部件：**不受 50% 限制**，修复后解除损坏状态并回到 **20% 上限生命值**；
- 轮胎/履带这类**按单元计血**的部件：一次维修把该部件**所有**损坏单元全部复原；
- 底盘车体也有一张卡（用载具自己的 HP，同样 50% / +20% 规则），修车体会清掉碰撞衰减池；
- 任何一次成功维修都让**全车**进入 **60 秒**冷却（`repairReadyAt` 存绝对游戏时间，随存档持久化，客户端据此平滑倒数）。

**存储**（`storage` 字段落实）：
- `BaseVehicleData` / `PartAppearance` 新增 `storage`；`PackManager.parseStorage` 只接受
  `mini` / `medium` / `large`（写错会记一条数据问题并当作没有），`PackManager.storageSlots` → **9 / 27 / 54**。
- 新增 `storage/PartStorage`（继承 `SimpleContainer`）：货舱**挂在载具实体上**，随载具存档/移动；
  `stillValid` 用"实体还活着 + 玩家 8 格内"，所以载具没了或玩家走远，原版界面自己会关。
- 打开时按格数选择**原版**菜单/界面：9 格 → `DispenserMenu`（发射器 3x3）、27 格 → `ChestMenu.threeRows`、
  54 格 → `ChestMenu.sixRows`；标题用槽位/底盘名的翻译键（客户端解析）。
- 持久化：`addAdditionalSaveData` 把每个货舱写进 `part storage` 复合标签；读取时先放在
  `pendingStorageTag`（格数要等配件解析完才知道），首次访问时再装填——没碰过的货舱内容原样保留。
- 掉落：配件被打掉时该货舱原地掉落；载具被摧毁/被车钥匙收走（`remove` 且 `shouldDestroy`）时**所有**货舱一起掉落，物品不会凭空消失。

**打开方式**：
1. **潜行 + 右键载具**（`interact` 里，排在车钥匙之后，所以钥匙行为不变；载具未解析/残骸不开）；
2. **骑乘时按 E**：新增 mixin 注入 `Minecraft.setScreen` —— 原版 `E` 会 `setScreen(new InventoryScreen(...))`，
   玩家在载具上时改为请求服务端打开载具 GUI。**没有**注册第二个占用 E 的按键（否则一次按键会同时开两个界面）。

**验证**：`./gradlew compileJava` / `./gradlew build` BUILD SUCCESSFUL；专用服务器启动正常
（`3 bases, 52 attachment files`，`storage` 字段解析通过）。**未做游戏内验证**（界面像素位置、原版货舱界面、
按 E 的拦截都需要客户端确认）。
**文档**：`m12datasample.md` 与 `attachmentsdatasample.md` 新增 `storage` 字段说明。

---

### 2026-10-30 — 调整：载具 GUI / 工作室控制台的按钮文字改为白色

**需求（用户）**："除了大按钮下方显示的字之外将按钮上字的颜色改为白色，工作室 cmd 也一样"。

- `VehicleScreen`：卡片上的全部文字（部件名占位、生命值、格数/已用、燃料类型/容量/消耗、成员名/职务/生命值）
  统一为 `TEXT_ON_CARD = 0xFFFFFFFF`；冷却秒数与百分比（`topRightText`）本来就是白色。原来"可维修部件生命值转红"
  的高亮取消（统一白色），可维修性改为由悬停提示说明。
- `StudioCmdScreen`：行卡片的名称占位、"电力"/"空"、`amount / capacity` 与单位全部改白（`TEXT_ON_CARD`）。
- **唯一保留深色的地方**是卡片底部 20px 名称带（`nameBand` / `drawNameBand`）：那是卡片贴图里一条不透明的浅色
  条带，白字会看不见，所以用 `TEXT_ON_BAND = 0xFF1A1A1A`。
- 卡片上的白字全部带**投影**（`drawString(..., true)`），否则白字压在很浅的卡片底色上几乎看不出字形。
- 页签行（维修/存储/…、载具详细/加油站N）不是按钮，配色未动。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未做游戏内目视验证**（重点看白字 + 投影在 `latheh5_btn` 浅底上的
可读性，以及名称带仍是深色）。

---

### 2026-10-30 — 修复：残骸不掉货 / 手动维修后再也不自动回血

**反馈（用户）**："当载具损坏但未发生殉爆时应将存储的武器掉落，并且由于碰撞造成伤害使用修复后载具不再自动回血了"。

**问题 1：残骸吞掉货舱内容**
`onDestroyed()` 只有殉爆分支会 `discard()`（→ `remove()` → `dropStorages()`）；**变成残骸**的分支不销毁实体，
所以货舱里的东西（武器/弹药等）全被锁在"密封、不可再打开"的残骸里，只能等残骸烧完自爆时才掉（或者永远不掉）。
修复：残骸分支在设置 25% 生命值之前先 `dropStorages()`，车体被打穿的那一刻货舱原地洒落；
**殉爆分支相反**——先 `discardStorages()` 再炸，装载随爆炸一起烧掉（这正是"未发生殉爆"这个前提的意义）；
被车钥匙收走（`discard` 但不殉爆）仍走 `remove()` 掉落，物品不会凭空消失。

**问题 2：手动维修后不再自动回血（真因）**
`tryRepair` 修车体时写的是 `this.repairPool = 0.0f`（"付费维修覆盖免费碰撞修复"）。但 `repairPool` 是**碰撞/坠落
伤害的存根**，`updateRepair()` 每 tick 只从这个池子里回血——把池子清零等于**把这部分伤害永久变成不可恢复伤害**：
车体还剩 40% 缺口时，其中那部分碰撞伤害再也不会自己回来了。这就是"修过之后就不回血"。
修复：新增 `repairChassis(amount)`，**先赔付永久伤害（弹伤/爆炸/近战），剩下的才从碰撞池里扣**：
```
missing    = maxHealth - health
permanent  = max(0, missing - repairPool)     // 不会自己恢复的那部分
fromPool   = max(0, healed - permanent)       // 维修真正吃掉的可恢复伤害
repairPool = max(0, repairPool - fromPool)
```
于是修完之后，**没被修到的那部分碰撞伤害仍然会照常回血**。

**顺带修掉的第二个真因**：`repair pool` 一直被写进 NBT（`addAdditionalSaveData`）却**从来没有读回来**
（`readAdditionalSaveData` 里没有这一项）。也就是说任何一次存档/重载（包括退出重进游戏）都会把碰撞存根清零，
一辆受过碰撞伤的车重载后同样永远停在残血。现在读回来并钳到 `>= 0`（上限留给 `updateRepair` 按缺失值截断，
因为读档时 `maxHealth` 还没随配件解析出来，此时按 max 钳会把值错误地清零）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未做游戏内验证**（重点：撞墙掉血→撞墙后再手动修车→剩余部分应继续回血；
修车后退出重进→碰撞伤仍继续回血；把车打到 0 且未殉爆→货舱内容原地掉落）。

---

### 2026-10-30 — 载具 GUI：标题条换成 `vehicle_text.png`，去掉叠画的底盘名

**需求（用户）**："将载具 GUI 左上角的 lathe_text 换成 vehicle_text 并且删除在同样位置的黑色载具名称"。

- `VehicleScreen.TITLE_TEXTURE` 由 `lathe_text.png` 改为 `textures/gui/vehicle_text.png`（364x26，与原来同样的
  绘制位置 (58,89)，1:1 不缩放）。
- 删除 `chassisName()` 方法及其调用：之前会在标题条上叠一行 1.4 倍的深色底盘名（如"M808"），现在标题条只画贴图本身。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未做游戏内目视验证**（重点看标题条只剩贴图、没有任何文字叠加）。

---

### 2026-10-30 — 功能：维修方向指令（绝地潜兵式）+ 冷却改为分部件

**需求（用户）**：按下维修按钮后弹出 `fixing_title.png` 横条，上面用 `arrow_up/down/left/right.png` 组成方向指令；
随机方向，**每组 5~7 个、共 4 组**；输入正确一组后才显示下一组；**输错就打乱、要求重输 4 组**；4 组全对才真正维修并进入冷却；
同时**冷却时间改为分部件计算**。

**服务端（权威）** —— `VehicleWheelEntity`：
- `startRepairCode(player, key)`：校验"该部件确实可修 + 不在该部件冷却中"，然后**现摇 4 组**（每组 `5 + rand(0..2)` 个方向，
  方向从 up/down/left/right 里随机）并只把**当前组**放进面板。
- `stepRepairCode(player, dir)`：逐键判定。**错一个** → `repairCodeGroup/Step` 归零、`nonce++`、**整 4 组重新摇**；
  对 → 前进一步，组满则换下一组；**第 4 组完成**才调用 `tryRepair(key)`（此刻才真的回血/复活单元，并给**该部件**上冷却）。
- 会话只在发起者身上有效（`repairCodePlayer`），并随 GUI 关闭取消（`VehicleMenu.removed` → `cancelRepairCode`），
  所以关掉界面或走去开箱子不会带着半套指令回来。
- 客户端只上报"我按了哪个方向"，**判定全在服务端**——改客户端无法跳过指令白嫖维修。

**冷却分部件**：原来的单个 `repairReadyAt` 换成 `Map<String, Long> partRepairReadyAt`（键 = 槽位标签 / `$chassis`），
`tryRepair` 只给修好的那个部件上 60 秒冷却，并随存档持久化（`part repair ready` 复合标签）。

**面板协议**：`VehicleInfoPayload` 改为每个 `Part` 自带 `readyAt`（该部件冷却到什么时候），并新增可空的
`Code(active, partKey, group, groups, entered, arrows, nonce)`；`nonce` 只用来让客户端区分"进度前进"和
"输错被重摇"。`VehicleInfoPayload` 布局变了，载荷 registrar 版本从 3 升到 **4**（旧客户端握手直接失败，
不会错读面板）。`VehicleActionPayload` 的 `repair` 拆成 `repair_start` / `repair_step`。

**客户端（`VehicleScreen`）**：
- 点可修部件 → 发 `repair_start`（不再直接修）；面板带回 `code` 后，在卡片行下方（120,305）画 480x64 的
  `fixing_title.png` 横条，横条上按当前组画 26px 的箭头（64x64 贴图缩放），**已输入过的用半透明黑块压暗**，
  左上角一行小字"第 X / 4 组 · 按 W A S D 或方向键输入"。
- `keyPressed`：`code` 存在时把 **W/↑、S/↓、A/←、D/→** 转成方向发 `repair_step` 并吃掉按键；其余按键（E 关界面、ESC）照常。
  原版 `KeyboardHandler` 对 **PRESS 和 REPEAT 都会调 `keyPressed`**，所以按住的键会重复触发——用 `heldDirections`
  （`keyReleased` 里移除）保证**一次物理按键只发一步**。
- 指令进行中所有维修卡片暂时不可点（避免中途重开一套）；横条**在任何页都显示**，切页不会让正在监听按键的指令"隐身"。
- 每张维修卡改为**自己的冷却**：`part.readyAt` 与当前游戏时间比较，冷却中的卡才变红并显示自己的剩余秒数。
- 输错反馈：`nonce` 变化（且不是第一次看到这条指令）时，横条底部红字"指令错误，已打乱，从第 1 组重来"停留约 2 秒。

**验证**：`./gradlew build` BUILD SUCCESSFUL；**未做游戏内验证**（重点：横条位置/箭头是否清晰、按错是否立刻重摇并回到第 1 组、
第 4 组完成后才回血且只有该部件进冷却、切页时按键是否仍生效、关界面后重开是否没有残留指令）。

**修正（同日，用户反馈）**："输入错误将全部按钮颜色变红 0.5 秒后再打乱，不要错误和输入的文字提示，不要方向键输入，
并且箭头图片没显示全，未输入的箭头亮度 -50%（灰色），正确输入的箭头变回原来颜色，不要现在的一块变暗。"

1. **箭头被裁掉的真因**：用了 9 参数 `GuiGraphics.blit`，那个重载把**目标宽高同时当作源 UV 尺寸**，所以 64x64 的箭头只采样了
   左上 32x32 一块。改用 **11 参数重载**：`blit(rl, x, y, w, h, u, v, uW, vH, texW, texH)`，目标 32x32、源 64x64，整张箭头完整显示。
   箭头也从 26px 放大到 **32px**（间距 8），5~7 个都居中放得下。
2. **亮度逻辑反过来**：未输入的箭头用 `RenderSystem.setShaderColor(0.5,0.5,0.5,1)` 画成灰色，已正确输入的用 1.0 原色；
   删掉原来那块半透明黑遮罩（画在箭头上面、整块变暗的那段）。
3. **去掉所有文字**：横条上不再画"第 X / 4 组"和"指令错误…"，对应的两个语言键一并删除（`haloomnimotive.vehicle.code.hint` / `.wrong`）。
4. **只接受 WASD**：`directionOf` 去掉 ↑↓←→（GLFW_KEY_UP/DOWN/LEFT/RIGHT）。
5. **输错 → 全部卡片先红 0.5 秒再换新指令**：服务端仍然立刻重摇（判定不变），**客户端负责这半秒的呈现**——
   `nonce` 一变就把上一帧显示的箭头冻结成 `flashArrows`、`wrongFlashUntil = now + 10 tick`，期间：
   维修页**所有卡片都画成 `latheh5_btn_r`**、横条继续显示**旧箭头**；0.5 秒后才显示重摇后的新箭头。
   这半秒内**方向键被吞掉**（否则玩家会照着还没换的旧箭头继续按，被判错再重摇一次）。

**修正（同日，用户再反馈）**："变红是箭头变红不是卡片变红"。
→ 上面第 5 条里的**卡片变红撤掉**：卡片只在"该部件冷却中"才换 `latheh5_btn_r`；输错的 0.5 秒里改成
**横条上的箭头整体变红**（箭头是白色贴图，用 `RenderSystem.setShaderColor(1.0, 0.15, 0.15, 1)` 着色），
旧箭头仍然保持不动，0.5 秒后才换成重摇后的新箭头。

**微调（同日）**：可维修卡片的提示文字 `haloomnimotive.vehicle.repair_hint` 从"点击开始维修指令（共 4 组方向）"
改为 **"部件受损，可以维修"**（en_us: "Part damaged - repair available"）。

---

### 2026-10-30 — 引擎油耗以 V8 为基准重算

**需求（用户）**："以 v8 为准调整引擎的耗油参数"。

**基准**：`carengine_v8` 满负荷 `max fuel consumption` = **0.020 mB/t**（保持不动）。
用**峰值功率**做唯一尺度：`torqueAt(rpm) × rpm` 在 `[idle, redline]` 上按 25 rpm 采样取最大 —— 这和游戏里
`EngineCurve.powerPeakRpm()` / 自动换挡用的是**同一个模型**（曲线两端钳制），所以算出来的"功率"就是载具实际得到的功率。

`carengine_v8` = **241.9 kW @7000**，于是 **1 kW ≈ 8.27e-5 mB/t**，其余引擎按同一系数折算：

| 引擎 | 峰值扭矩 | 峰值功率 | 旧值 | 新值 | 相对 V8 |
| --- | --- | --- | --- | --- | --- |
| heavy_dieselengine_v12 | 2500 N·m @1600 | 676.5 kW @3400 | 0.03 | **0.0559** | 2.80× |
| carengine_v12 | 560 @4500 | 359.3 kW @7300 | 0.048 | **0.0297** | 1.49× |
| dieselengine_v12 | 1050 @1800 | 355.2 kW @5300 | 0.02 | **0.0294** | 1.47× |
| dieselengine_v8 | 780 @2000 | 266.8 kW @5200 | 0.02 / 0.013 | **0.0221** | 1.10× |
| **carengine_v8（基准）** | 420 @4000 | **241.9 kW @7000** | 0.02 | **0.02** | 1.00× |
| dieselengine_l6 | 620 @1900 | 190.3 kW @4675 | 0.011 | **0.0157** | 0.79× |
| carengine_l6 | 330 @4000 | 163.4 kW @6000 | 0.017 | **0.0135** | 0.68× |
| dieselengine_v6 | 520 @2100 | 163.3 kW @4650 | 0.011 | **0.0135** | 0.68× |
| carengine_v6 | 290 @3800 | 142.8 kW @6200 | 0.02 | **0.0118** | 0.59× |
| dieselengine_l4 | 430 @2000 | 123.5 kW @4175 | 0.01 | **0.0102** | 0.51× |
| carengine_l4 | 210 @3400 | 100.2 kW @5800 | 0.012 | **0.0083** | 0.41× |
| electricmotor | 900 @5000 | 567.5 kW @8500 | 0.03 | **0.03（不动）** | — |

- **电动机不参与**：它是 `electric`，单位是 FE 而不是 mB，按"每 kW 多少 mB"折算没有意义，保持原值。
- **说明：`run/config` 那份是镜像，不是另一套数据**。`ensureBundledPacksOnDisk` 每次启动都会用 build/resources 里的
  打包内容覆盖"内容不同"的文件（`filesMatch` 不一就重写），所以之前 run 里 V8 汽油 0.017 / V8 柴油 0.013 只是
  **上次启动时的旧镜像**（改完 src 还没启动过客户端）。这次除了改 src，也直接把 run 副本写成新值，两份立刻一致，
  下次启动的同步就是 no-op。
- 数据模型没动：`max fuel consumption` 仍是"满负荷、最高速时的 mB/t"，运行时依然只被聚合/显示，不扣油。

**验证**：`./gradlew build` BUILD SUCCESSFUL；11 个引擎 JSON 全部通过 JSON 解析校验，src 与 run 两份取值一致。
**未做游戏内验证**（燃料面板里每个引擎的"最大消耗"应显示上表新值）。

---

### 2026-10-30 — 功能：燃油系统（耗油 / 见底熄火 / 工作室加油站自动加油 / 创造不耗油）

**需求（用户）**："落实燃油系统，载具停在连接有对应加油站的工作室地基上时自动加油，创造模式不消耗燃油"。

**载具侧（`VehicleWheelEntity`）**
- 新增 `fuelLevel`（引擎单位：液体 mB，`electric` 为 FE）+ `fuelInitialised`。**新车油箱是满的**，
  之后按 NBT 的 `fuel` 续存（旧的存档没有这个标签 → 也按满油处理，不会因为更新把所有车变成没油）。
- `usesFuel()` = `tankSize > 0 && maxFuelConsumption > 0 && fuel 非空`；不满足就是**没有燃料系统**，
  永不耗油（所有没写 `tank size` 的旧包行为不变）。
- 消耗：每 tick `maxFuelConsumption × min(1, |speed| / maxSpeed)` —— 数据里 `max fuel consumption` 的注释
  本来就是"从 0 到最高速线性增长到最大"，所以没有再造一套"转速 × 负载"；静止不耗油。
- 见底：`isEngineRunning()` 增加 `&& hasFuel()` → 没油就没有推力/转速/增压，循环音也停；耗尽那一刻给司机发一次
  action bar「燃油耗尽，引擎熄火」。
- 创造：`isCreativeDriver()`（`getControllingPassenger()` 的 `instabuild`）为真时不扣油。
- **同步不新增 `SynchedEntityData`**：油量（向上取整）写进既有 `WEAPON_SELECTION` 复合标签的 `fuel` 键，
  由 `updateTurretState` 每 tick 顺带发布——向上取整是为了让"没油"在服务端与司机客户端**同一 tick** 成立，
  否则客户端预测会继续给推力。第一次同步前键不存在 → 客户端按"有油"处理。
- `buildVehicleInfo` 增加 `fuelAmount`，燃料页显示 `当前 / 容量`。

**加油站侧（`GasStationBlockEntity` + `GasStationBlock.getTicker`）**
- 加油站底部段现在**有服务端 ticker**（之前 `getTicker` 返回 null）：每 20 tick 一次。
- 每次：自己的**背面贴着 `studio_base`** → 洪泛扫出这层工作室地板（必须是合法的 3x3~16x16 实心矩形）→
  取出地板上**所有**载具 → 对引擎 `fuel` 与站里油种匹配的载具加 **400（mB 或 FE）/次**，
  只从站里抽走"油箱还装得下"的量（`floor(fuelSpace())`），不会把油抽出来丢掉。
- 这条线**不依赖工作室控制台**：加油站自己会 tick，所以只要地板 + 加油站就能加油（控制台只是显示）。
- 匹配表：`diesel → 柴油`、`gasoline → 汽油`、`electric → 电力(FE)`；残骸不加油。

**顺带重构**：`StudioCmdBlockEntity` 的洪泛扫描与"地板上的载具"抽成 `public static scanFloor(level, seed)` /
`vehiclesOn(level, studio)`，控制台与加油站共用同一套判定（消除两处各写一遍的风险）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常启动（`3 bases, 52 attachment files`，无异常）。
**未做游戏内验证**（重点：燃料页数值随行驶下降；停在加油站地板上数值回升；柴油车不吃汽油；
油表到 0 时熄火并提示；创造模式油量不动；重新召唤的车是满油）。




**验证**：`./gradlew build` BUILD SUCCESSFUL；**未做游戏内验证**（重点：箭头是否完整显示、未输入灰色/已输入原色、
按错后是否红 0.5 秒且旧箭头不动、0.5 秒后箭头整组变化、方向键无效）。







---

### 2026-10-30 — 功能：载具随机功能受损系统（随机故障：着火 / 漏油 / 电子 / 传动）

**需求（用户）**：核心单次受到 >= `总生命值 × 可靠度` 的伤害时，从四种失效里**随机抽取**一个：
电子设备损坏（炮塔不能转向；引擎燃料为电时还不能移动）、传动系统损坏（不能移动）、
燃油泄漏（汽油/柴油快速掉油，再受 `总生命值 × 可靠度 × 0.25` 的伤害时着火；电力载具直接着火）、
载具着火（载具带火、乘员灼烧，**水/雨/任何方式都无法自然熄灭**，其他原因引起的着火同样如此）。
异常可同时存在，**只能在载具 GUI 的修复里修**；有异常时打开 GUI **默认就显示箭头组**（同样 4 组、**无冷却**）；
多个异常只能一个个修，顺序 着火 → 燃油 → 电子设备 → 传动；异常图标竖排显示。

**确认过的口径（用户答复）**：图标 = 屏幕左侧中央竖排、**所有乘员可见**；伤害来源 = 炮弹/爆炸/近战
**+ 高速碰撞与坠落**；着火 = 乘员 **1 点/秒** + 载具本体 **最大生命 1%/秒**；漏油 = 油箱容量 **1%/秒**
（约 100 秒漏空），电载具抽到该异常**即直接着火**；修完一个异常**只消异常不回血**，仍有异常则**立刻重新洗牌
继续**（不关界面、无冷却），部件卡修血流程不变。

**实体侧（`VehicleWheelEntity`）**
- `enum Malfunction { FIRE, FUEL_LEAK, ELECTRONICS, DRIVETRAIN }`：**声明顺序 = 修复优先级**；
  `id()` 同时是语言键后缀、HUD 贴图名（`textures/hud/fault/<id>.png`）与载荷标识，`bit() = 1 << ordinal`。
- 状态是 `int faultMask`（可并存）。**不新增 `SynchedEntityData`**：掩码写进既有 `WEAPON_SELECTION` 的 `malf`
  键，由 `updateTurretState` 每 tick 发布；客户端 `malfunctionMask()` 读同步值，服务端读字段（残骸/未同步 = 0）。
- 判定 `faultThreshold() = maxHealth × clamp(reliability, 0, 1)`（**就是用户给的式子**；钳到 [0,1] 是为了让
  reliable 为负的拼装车不至于需要"负数伤害"才坏，代价是 0 可靠度 = 挨打就坏）。
- `onCoreDamage(amount)`：**唯一入口**，从 `hurtCore`（炮弹/爆炸/近战/火焰）与 `damageRecoverably`
  （撞墙/坠落，本来绕过 hurt）两处调用；已漏油时 `>= 门槛 × 0.25` 直接加点 FIRE（一次伤害只判一条），
  否则 `>= 门槛` 走 `rollFault()`。
- `rollFault()`：只在**尚未存在**的异常里等概率抽；`!usesFuel() || fuel == "electric"` 时把 FUEL_LEAK 从池里
  去掉 —— 电力车本来就没有油路，FIRE 已在池里，这就是"电载具抽到漏油 → 直接着火"的实现。
- 着火：伤害自己算（乘员 `1 HP/s` 走 `damageSources().onFire()`，本体 `maxHealth × 1%/s` 走 `setHealth`，
  这部分**不进 repairPool**，所以烧掉的不会自愈）；视觉用原版火焰 + 每 2 tick 的 FLAME/LARGE_SMOKE 粒子。
  - **无法熄灭**：覆写 `setRemainingFireTicks(int)`，着火时钉死在 `FIRE_TICKS_KEEP = 101`。选 101 不是随手的值：
    原版只在自己 `remainingFireTicks % 20 == 0` 时造成 1 点 `onFire` 伤害，且水/雨/细雪/`clearFire()` 全都
    最终调这个 setter，钉住 101 同时做到"浇不灭"和"不会在原版伤害上再叠一层"。
  - 任何 `DamageTypeTags.IS_FIRE` 的伤害（岩浆、着火的箭等）在 `hurtCore` 里**直接点亮 FIRE** —— 这就是
    "其他方式引起的着火也一样"。
- 漏油：每秒 `fuelLevel -= tankSize × 1%`（没人坐也漏；漏到 0 引擎自然就停），同步沿用既有的 `fuel` 键。
- 电子设备：`updateTurretState` 里每台炮塔在 slewing 前**快照** `yaw/pitch`、slewing 后**还原** —— 炮塔被焊在
  当时的车体相对角度上（车体转它跟着转），不跟炮手；**开火不受影响**（坏的是转向驱动）。
- 不能移动：`drivetrainFrozen() = DRIVETRAIN || (ELECTRONICS && fuel == "electric")`；`forwardDriveAccel()`、
  `trackSteerOmega()`、`trackDriveAsymmetry()` 直接返 0，所以是"没有推力"，滑行/刹车仍在；两侧读同一掩码，
  司机端预测与服务端同一 tick 生效。
- 持久化：NBT `faults`（int 掩码）。残骸 `onDestroyed` 的 wreck 分支清空异常（残骸有自己的烧毁逻辑）。

**修复流程（复用既有箭头组，不另写一套）**
- 修复指令的 key 增加特殊值 `FAULT_KEY = "$fault"`：`startRepairCode` 走无冷却的 `beginFaultCode`（不查
  `canRepair` / 冷却，只看是否真的有异常）。
- **默认显示**：`requestPanel()`（GUI 的 refresh，开界面即发、之后每 2 秒）与 `openVehicleMenu` 都会
  `ensureFaultCode` —— 没在跑指令 + 有异常就自动起 4 组箭头，玩家不用点任何卡片。
- 完成 4 组 → `completeFaultCode`：清掉**优先级最高**的那个异常；若还有异常，**不换界面、不加冷却**直接
  重摇 4 组继续（**故意不 bump nonce**，否则客户端会把"进度"当成"按错了"闪红 0.5 秒）。
- 部件卡片的修血流程完全没动（有异常时卡片是只读的，因为箭头组一直占着）。

**界面**
- 新增 4 张 32×32 图标 `textures/hud/fault/{fire,fuel_leak,electronics,drivetrain}.png`（火焰/油滴/闪电/裂齿轮）。
- HUD：`onRenderFaultHud`（独立于司机 HUD，**所有骑乘者**都画）——屏幕**左边缘、垂直居中**竖排，
  顺序即修复顺序，32px 图标 + 6px 间距，贴图在 `preloadHudTextures` 里预载（不会闪紫黑格）。
- GUI：箭头条左侧显示"正在修的那个异常"的图标 + 名称（`haloomnimotive.fault.<id>`），因为条上依旧不写任何字。
- 载荷 `VehicleInfoPayload` 增加 `faultMask`；注册版本 `"4"` → `"5"`（载荷布局变了）。

**语言**：`haloomnimotive.fault.{fire,fuel_leak,electronics,drivetrain}`（zh_cn / en_us，其余语言按惯例缺失回退）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 启动无异常（见当次日志）。
**未做游戏内验证**（重点：抽异常的门槛/概率、着火不能用水浇灭且每秒掉血、漏油速度、电载具抽到漏油直接着火、
炮塔锁死但能开火、传到/电载具开不动、打开 GUI 直接出现箭头组、连续修多个异常时旧 bug 的"闪红"没有出现、
左侧图标列对乘客也可见）。
---

### 2026-10-30 — 随机受损系统：无客户端实机功能验证（RCON 驱动）+ 顺带修掉两个旧 bug

客户端没法自动化，就用**专用服务器 + RCON** 做功能验证：`enable-rcon` + 一个小 Python RCON 客户端，
用 `/summon`、`/damage`、`/data get entity`、`/save-all` 真刀真枪跑。验证完已把 `run/server.properties`
的 rcon 恢复成关闭，测试载具与 forceload 区块也清掉了。

**结果（m12 = 100 HP、可靠度 0.5 → 门槛 50）**
- 40 点伤害：`health 100 → 60`，**不抽异常** ✓（低于门槛）
- 恰好 50 点伤害：抽出 `electronics` ✓（`>=` 边界成立，日志 `malfunction 'electronics'`）
- `minecraft:in_fire` 1 点：`faults = 1`（着火）✓，NBT `Fire` **恒为 101**（7 秒后仍是 101，钉住生效、不会倒计时）✓，
  本体随后以 ~1%/s 掉血 ✓（实测 7 秒约 7 点 + 载具自身物理的零头）
- `/save-all` + 重启服务器：`faults`、`Fire`、`health` 全部保留 ✓（NBT 读写正常，着火重启后继续烧）

**测试环境注意**：**没有玩家在线时区块不 tick** —— 不 `/forceload add` 的话载具连 `updateTurretState` 都不跑，
既不会 resolve 也不会烧血，只有 `/damage` 的同步调用会走。这也直接暴露了下面第 2 个 bug。

**顺带修掉的两个旧 bug**
1. **`hurt()` 的自伤判断把无来源伤害全挡了**：`source.getEntity() == this.getControllingPassenger()` 在
   "伤害没有来源实体"时是 `null == null` → 真 → 直接返回 false。于是魔法 / 岩浆 / 火焰 / 虚空 / `/damage`
   这类没有攻击者的伤害对**无人载具**完全无效（有司机时反而有效，因为两边的 null 只有一边成立）。
   现在写成 `attacker != null && attacker == 司机`。（这是 `/damage` 一开始报 "Target is invulnerable" 的原因。）
2. **首次 resolve 的"满血"会吃掉先落下的伤害**：`resolveVehicle()` 的 `firstResolve` 分支会把
   `health = maxHealth`（新车满血）。如果第一次结算发生在一发命中之后（未 tick 的载具、刚生成的载具），
   这发伤害会被覆盖回满血；而且结算前 `reliability` 还是 0 → 门槛 0 → **任何伤害都必抽异常**。
   现在 `hurt()` 与 `damageRecoverably()` 都在扣血**之前**先 `getResolvedVehicle()`。

**最终验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 无异常启动（`3 bases, 52 attachment files`）。
**未做游戏内验证**（仍需真人客户端确认）：左边缘图标列的实际观感与位置、GUI 里箭头组是否"打开即有"、
连续修多个异常时不会闪红、炮塔锁死但仍能开火、传到/电载具开不动、着火时的火焰与粒子。---

### 2026-10-30 — 调整：随机受损门槛改用"受伤前血量"，不再用总生命值

**需求（用户）**："将触发逻辑改为受到伤害大于等于（受到伤害前血量*可靠度）%，从漏油到点燃也从总生命值改为受伤前血量"。

- `faultThreshold(healthBefore) = max(0, healthBefore) × clamp(reliability, 0, 1)` —— 系数从 `maxHealth` 换成
  **这一发伤害落下之前**的当前血量。漏油→点燃的第二个门槛同样改为 `× 0.25` 的同一基数。
- 实现上 `onCoreDamage(amount, healthBefore)` 多带一个"伤害前血量"参数，由两个调用点各自在 `setHealth` **之前**
  采集（`hurtCore` 与 `damageRecoverably`），避免"先扣血再算门槛"导致基数被这一发本身影响。
- 效果：越残的车越容易再坏（半血车挨半血门槛就坏），一场拉锯战会逐步堆叠异常，而不是只有第一发大炮弹才有意义。

**实测（RCON，m12 100HP / 可靠度 0.5）**
- 100 HP 时打 45（门槛 50）→ `health 55`、**不抽异常** ✓
- 55 HP 时再打 45（门槛 55×0.5 = 27.5）→ **抽出 `electronics`** ✓
- 同一秒后一次落地伤害 9.72 打在 ~10 HP 上（门槛 5）→ 又抽出 `drivetrain` ✓ —— 顺带证明"基数确实跟着当前血量走"。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 启动无异常。文档同步：`design.md` 的 `reliability` 说明。---

### 2026-10-30 — 功能：载具之间的碰撞（原来两辆车会直接互相穿过）

**需求（用户）**："载具之间应该有碰撞"。

**问题根因**：载具没有原版实体碰撞 —— `isPushable()` 是 false，而且每辆车跑的是**自己的积分器**（不是
`Entity.move` 的实体碰撞列表），OBB 那一层又**显式把 `VehicleWheelEntity` 排除**在推挤目标之外
（`collideEntitiesWithObbs` 的谓词里有 `!(e instanceof VehicleWheelEntity)`）。所以两辆车可以停在同一个格子里。

**做法：每辆车只解算"自己"**
- 在自己 tick 的末尾（`updateObbState`，服务端 + 司机的本地预测）对附近每辆别的载具做
  **OBB vs OBB 分离轴**（新增 `OrientedBox.pushOutObb`，15 轴：双方 3 个面轴 + 9 个叉积），取最深的穿透，
  把**自己**沿最小平移向量推出去。这样两辆车各自解算自己，天然对称，不会互相抢位置；
  也不用把 vanilla 推挤打开（那会和自定义积分器打架）。
- 推出量按**质量**分摊：`自己移动 = 穿透 × 对方质量 / (双方质量和)` —— 坦克几乎不动，吉普被弹开；
  单 tick 上限 `MAX_CONTACT_PUSH = 0.6` 格，避免传送/生成时的重叠瞬间把车弹飞。
- 只做**水平**推挤（一辆车不会把另一辆往侧面挤着"爬"上去），基本垂直的重叠留给下一 tick。
- **速度吸收**：把打进接触面的法向分量从 `(speed, velocityYaw)` 上扣掉，保留切向 —— 正面撞停、斜撞擦着滑走，
  和撞墙的手感一致。
- **伤害**：沿用撞墙公式 `applyCollisionDamage(相对撞击速度)`，按对方质量占比加权（吉普撞坦克自己吃 ~2×），
  每对车 `VEHICLE_CONTACT_COOLDOWN = 4` tick 一次，rising edge 才响 —— 一次碰撞不会每 tick 掉血。
  撞击音复用 `VehicleImpactEventPayload`，只在 **entity id 较小**的那辆车发，避免一次碰撞播两遍。
- **广域搜索**：碰撞盒是粗的 AABB（m12 车长 ~4.6 m，AABB 只有 2.5 见方），所以用 `inflate(4.0)` 搜别的载具，
  真正的判定交给 OBB —— 1 格的膨胀会把"车头已经贴上但 AABB 还差 1.2 格"的情况整个漏掉（第一版就是这么漏的）。

**实测（RCON，m12 对 m12，石台地面）**
- 车头对车头、初始相距 3.7 格（已经重叠）：稳定停在 **5.0 格**（车头贴车头），3 秒后位置完全不变 ✓
- 并排、初始相距 1.0 格：稳定停在 **2.5 格**（车侧贴车侧）✓
- 两车静止相贴：两辆 health 都是 **100**、无 `faults` ✓ —— 静止接触不会刷碰撞伤害
- （第一版用 AABB 判定 + 1 格膨胀：车头对车头只推开 3.27 格、并排也推太远 —— 换成 OBB 判定 + 4 格膨胀后
  正好是车身尺寸）

**未验证**：真人驾驶撞击的手感（撞停/推走/掉血/音效）、与故障系统叠加时"高速撞车把变速箱撞坏"、
多车连环相撞、以及乘客视角是否同步（推挤在客户端预测里跑，远端车以服务端位置插值）。---

### 2026-10-30 — 调整：异常提示改成纯文字（去掉图标）

**需求（用户）**："异常提示只需要文字不需要图标"。

- HUD：左边缘那列不再是 32×32 图标，改成**竖排文字**（每行 `haloomnimotive.fault.<id>`，1.5 倍字号、
  `FAULT_TEXT_GAP = 4` 像素间距、整体垂直居中、带阴影以便压在世界上也看得清），所有乘员依旧都能看到，
  顺序仍是修复顺序（着火 → 燃油泄漏 → 电子设备 → 传动）。
- GUI：箭头条左侧的"正在修的异常"同样只剩文字（居中于那条 104 像素的空白带，长名字自动缩小而不是被裁）。
- 删掉 4 张 `textures/hud/fault/{fire,fuel_leak,electronics,drivetrain}.png`，以及客户端的预载与
  `faultIcon` 查表 —— 已确认打出来的 jar 里不再包含这些资源，代码里也没有残留引用。

**验证**：`./gradlew build` BUILD SUCCESSFUL（资源同步后 jar 内无 `textures/hud/fault`）；`runServer` 启动无异常。
**未做游戏内验证**（文字列的位置/字号/可读性、GUI 里长名字是否合适）。---

### 2026-10-30 — 调整：维修 / 解除异常只要输入一组指令

**需求（用户）**："维修和解除异常只需要输入一组指令"。

- `REPAIR_CODE_GROUPS` 从 **4 → 1**：现在一次维修（或清一个异常）只要求完成**一组 5~7 个方向**。
  其余规则不变：按键仍只认 W/A/S/D、按错整组重摇并闪红 0.5 秒、完成后才真正回血 / 清异常、部件仍进 60 秒冷却
  （异常维修依旧无冷却）、有异常时打开 GUI 仍会自动弹出这一组箭头。
- 载荷不动：`Code` 里的 `group` / `groups` 字段保留（现在恒为 0 / 1），所以**不需要**再升注册版本。
- 注释与文案同步：`VehicleWheelEntity` / `VehicleActionPayload` / `VehicleInfoPayload` / `VehicleScreen` 里
  所有"4 组 / 下一组"的说法都改掉了；语言文件里没有提到组数的键（`repair_hint` 早就是"部件受损，可以维修"）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 启动无异常。
**未做游戏内验证**（重点：一组箭头输完就生效、按错整组变化、异常与部件两条流程都只要一组）。---

### 2026-10-30 — 修复：传动系统损坏后 m808 仍能倒车

**现象（用户）**："传动系统损坏为什么 m808 还能倒车"。

**根因**：前进和倒车用的是**两个不同的函数**，而我第一版只在一个上加了门。
- 前进：`updateLongitudinal` 的 `w` 分支 → `applyTractionLimit(this.forwardDriveAccel(), …)` （**已加** `drivetrainFrozen()` 门）
- 倒车：同一段的 `reversing && s` 分支 → `applyTractionLimit(this.reverseDriveAccel(), …)` （**漏了**）
  → `reverseDriveAccel()` 照常从 `powertrain.driveAccelReverse(...)`（无变速箱时 `massScaled(REVERSE_ACCEL)`）取扭矩，
  于是传动坏了还能一路倒着开。
m808 本身和这个 bug 无关 —— 只是它倒挡扭矩大、`reverse ratio` 也长，最容易看出来。

**改动**：`reverseDriveAccel()` 里加同一个 `drivetrainFrozen()` 门（和 `forwardDriveAccel` 一致），
所以现在 传动系统损坏 = **前后都没有推力**（滑行、刹车、转向仍在）；电子设备损坏 + 电力驱动同理。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 启动无异常。
**未做游戏内验证**（需要司机按键，无法在专用服务器上自动化）：重点是挂"传动系统损坏"后 W 和 S 都不再有推力、
但松手后仍能滑行/刹车，以及电力载具挂"电子设备损坏"后同样前后都不动。---

### 2026-10-30 — 修复：载具里成员的摔落伤害不享受任何减免（原版把整份摔落伤害直接转发给乘客）

**需求（用户）**："玩家在载具里收到的摔落伤害应该和其他伤害一样计算减免"。

**根因（原版行为）**：载具是**非生物实体**，落地的摔落结算走的是 `Entity.checkFallDamage` → `Entity.causeFallDamage`，
而这个基类实现是：

```java
public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
    if (this.type.is(EntityTypeTags.FALL_DAMAGE_IMMUNE)) return false;
    if (this.isVehicle()) {                                   // ← 把整份摔落伤害原封不动发给每个乘客
        for (Entity entity : this.getPassengers()) entity.causeFallDamage(fallDistance, multiplier, source);
    }
    return false;
}
```

所以硬着陆时，**每个乘客都按"自己从这么高摔下来"吃满伤害**：没有车体装甲、没有可靠度、不按人数分摊 ——
和从炮弹打穿车体时走 `hurtCrew` 的减免完全不是一条路。20 血的生物从 27 格高坐车落地会直接摔死（实测消失）。

**改动**：覆写 `VehicleWheelEntity.causeFallDamage`，不再走原版转发，而是把落地当成一次**核心伤害**交给
`hurtCrew(source, (fallDistance - 3) × multiplier, 腹部装甲 AV)`：
- `faceAv` 取**底盘 `armor.bottom`**（车底那层板，落地时受力的是它），先扣掉 `AV × 5`；
- 再乘 `clamp(1 - reliability)`，最后**在乘员之间平均分**；
- 伤害源仍是 `fall`（死亡信息/统计不变），载具本体自己那份摔落伤害照旧由 `onLanded` 结算。
- 顺带：落在干草/粘液块上原版传的 `multiplier`（0.2 / 0.0）依旧生效 —— 缓冲块对乘员也有效。
- 注：走这条路之后，乘客自己的**摔落保护附魔不再额外生效**（伤害已经不是"他自己摔的"）—— 这正是
  "和载具其他伤害一样"的代价，若要保留附魔得另做一层个人减免。

**实测（RCON，m12 底装甲 AV=2 / 可靠度 0.5，僵尸乘客 20 血，从 27 格高坐车落地）**
- 修复前：僵尸**直接摔死**（实体消失）
- 修复后：僵尸 **20 → 13.30**（≈6.7 伤害；按公式 (27-3-10)×0.5 ≈ 7 ✓），载具本体同时掉 7.7 ✓

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 启动无异常。
**未做游戏内验证**：真人客户端的手感（普通跳跃落地应几乎无感、高层坠落明显但远小于徒手摔）、
空车与满员车的分摊、以及"落在粘液块上乘员完全不受伤"。---

### 2026-10-30 — 调整：载具互撞的伤害也走成员伤害管线

**需求（用户）**："撞车的伤害也这样走"（承接上一条：摔落伤害按"和其他伤害一样"的减免给成员）。

- 之前载具互撞只扣**车体**（`applyCollisionDamage`，可自愈的碰撞伤害），成员完全没事；现在车体那份照旧，
  同时把**同一次撞击**交给 `hurtCrew(source, coreDamage, 撞击面装甲)`：
  - `coreDamage` 就是这个撞击实际算给车体的伤害 `(有效撞击速度 - 4) × 2`（有效撞击速度已按对方质量占比加权）；
  - `faceAv` 取**被撞的那一面**：由接触法线反推（法线从对方指向我方，所以受力面朝 `-normal`），
    投影到车体本地轴，|右分量| ≥ |前分量| 取 `RIGHT/LEFT`，否则 `FRONT/REAR`；
  - 之后就是既有规则：先扣 `AV × 5`，再乘 `clamp(1 - reliability)`，最后在乘员之间平均分。
- 伤害源用模组自己的 `haloomnimotive:vehicle_crush`，直接实体是**对方载具**、原因是**对方司机**，
  所以死亡信息是"X 被 Y 碾碎"（对方司机），而不是模糊的"死亡"。
- 两辆车各在自己的 tick 里给自己这边算，所以两边乘员都会被伤到，各自用自己的装甲和可靠度；
  已有的 4 tick 每对车冷却照旧，一次碰撞不会每 tick 结算。
- **撞墙没改**：`applyCollisionDamage` 的墙体分支仍然只掉车体血、不伤成员（用户这次说的是"撞车"）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 启动无异常。
**未做游戏内验证**（专服无法给载具施加速度）：真人对撞时乘员的伤害数值需要游戏里看；
理论值举例 —— 吉普撞坦克约 30 km/h：相对速度 8.3 m/s，吉普侧有效 16 → 车体 24 伤害，
成员池 = (24 − 底/侧装甲 AV×5) × (1 − 可靠度)，再按人数分摊。
---

### 2026-11-03 — 材质：m808 `dressboard` 西侧按东侧镜像补齐

**需求（用户）**："我将 m808 的 dressboard 东边的材质做好了，帮我将 dressboard 西边的材质照东边对称过来。"

**现状勘察（先量再动手）**
- `dressboard` 骨共 **238 个 cube**，全部落在中线两侧：`origin.x >= 0` 的 **118** 个（+X 侧）与
  `origin.x + size.x <= 0` 的 **120** 个（-X 侧），**没有任何 cube 跨越 x=0**。
- 按"x→-x 镜像 = origin.x' = -(origin.x+size.x)、rotation' = (rx, -ry, -rz)、pivot' = (-px, py, pz)"
  配对，118 个 +X cube **全部**找到 -X 孪生，只剩 `[112]`/`[114]` 两个 -X cube 没有 +X 对应
  （`114` 与 `127` 的 origin/size/rotation/pivot 完全相同 = 旧遗留重复体，`112` 是 `128` 里的一段子板）。
- 两侧的 UV 岛互不重叠，也不与其它骨（base / wheel / decal / hanger / turret2_base …）的岛重叠，
  `up`/`down` 面在两侧都用**同号**的负 `uv_size`，即 atlas 里**没有**任何"已编码的镜像"。
- 逐面统计岛的**空间方差**（每通道 std，沿 y/x 而不是沿颜色通道）定位"哪边是画过的"：
  **+X 侧 118 个 cube 全部是纯色块（0 个有细节）**，**-X 侧有 61 个 cube 带细节**——
  所以画好的是 **-X 侧**，要补的是 **+X 侧**（注意：模型空间 -X 经渲染链路 `Ry(180−yaw)` + x/z 镜像后
  在游戏里落在东边，和用户口中的"东边"一致；工具里以"细节多的一侧"自动判定，不依赖叫法）。

**做法：只沿 u 翻转，不沿 v**
每个面按通常约定 —— uv 矩形原点 = **从外面看**的左上角，u 向屏幕右、v 向屏幕下。船体镜像
`x→-x` 把 +X 面上的点映到 -X 面上**屏幕横坐标取反、纵坐标不变**的点，所以
`dst(s, t) = src(1 - s, t)`，即**在 (s,t) 参数空间沿 u 翻转、不沿 v**。这条对六个面都成立
（north/south、up/down 是 u↔x；east/west 是 u↔z，但两张脸的"屏幕右"方向相反，结论同样是 1−s），
也**与 `uv_size` 的正负无关**（翻转在矩形内部做）——所以 `up`/`down` 的负尺寸不用特殊处理。

**工具** `tools/mirror_m808_dressboard.py`（可重复执行、幂等）
- 自动配对（origin/size/rotation/pivot 全等 + 镜像键），报告没有孪生的 cube。
- `--from auto|plus|minus` 选源（默认 auto = 空间方差大的那侧），`--mode flip|copy`
  （`copy` = 不翻转的直拷，若最终要"两侧一模一样"就用它），`--dry-run` 只报告。
- 备份写到 `tools/m808_before_dressboard_mirror.png`（**故意不放在资源包目录**，否则会被打进 jar）。

**结果**：708 个面的矩形全部重写，净改动 **2811 px**（+X 侧原本就是各岛的底色，镜像只把细节补上）；
改动全部落在 +X 侧 dressboard 岛内、alpha 通道一字未动。再跑一次 `--dry-run` 显示
`changed pixels: 0`，两侧空间方差 `+X=611.0 / -X=611.0` 完全相等 = **已严格互为镜像**（708/708 面
`np.array_equal(A, B[:, ::-1])` 成立；镜像前有 82 个面不成立）。

**验证**：脚本断言 + 3D 预览（`tools/m808_dressboard_mirror_3d.png`、`tools/m808_dressboard_mirror_tiles.png`）。
**未做游戏内验证**（需重新构建后进游戏看两侧裙板是否对称）。
**遗留**：`[112]` 与 `[114]` 两个 -X cube 没有对应体（`114` 还是 `127` 的完全重复），这次没动它们；
要彻底对称得删掉 `114`、给 `112` 补一个 +X 孪生。

---

### 2026-11-12 — `animation info` 落地：炮塔/炮管旋转改为数据驱动 + reload clip

**需求（用户）**：检查并落实 `animation info` 字段，用它规范炮塔/武器动画；把原本写死在代码里的
"炮塔转 yaw / 炮管转 pitch" 改成由此字段控制；顺带检查还有哪些地方需要它。
用户就三个开工确认：① 轴授权（true=跟随该轴）；② idle/fire/reload 全实现，**装填进度同步到客户端**；
③ 槽位绑定的底盘骨（m808 `turret2`/`turret2_base`）要跟随该站 yaw；④ 只修 m808can 的 JSON 语法与拼写，
缺失资产由作者自己补。

**开工前勘察（关键发现）**
- `animation info` 在 7 个 JSON 里存在，但 **Java 侧零解析**——它一直是完全的**死数据**。
  真正驱动动画的是硬编码：`TurretPartAnimation` 只认 clip 名 `idle`/`fire`，`applyAim` 无条件
  yaw 转顶层骨、pitch 转 `barrel*` 直接子骨。
- **`m808can.json` 语法非法**（`"anmiation info":{...}` 后缺逗号），Gson 在 line 168 抛
  `Unterminated object` → `parseAttachmentFile` 只记一条 error，**整个 m808 主炮配件静默消失**。
  同文件还有拼写 `anmiation` 与重复的 `"armor"` 键。扫全部 126 个包 JSON，只有这一个不合法。
- 三个配件的资产引用是断的（静默降级）：`m247lmg` 的 `textures/appearance/m808_lmg.png`、
  `m79roc` 的 `animations/turret_roc.animation.json`、`xm250grn` 的
  `geo/appearance/weapon/xm250grn.json`（实际文件叫 `geo/appearance/turret_grn.json`）。
  **按用户要求本轮不修**，留给作者补资产。

**改动**

数据模型：
- `pack/model/AnimationInfo.java`（**新增**）：`idleClip`/`fireClip`/`reloadClip` +
  `rollYaw`/`rollPitch`（`Boolean`，可空）+ `merge(parent, child)` 逐字段 child-wins。
  `EMPTY` 是"显式什么都不授权"的恒等元；`followYaw()`/`followPitch()` 把**整条链都没写**读成允许
  （所以老数据行为不变），`yawGrant()` 返回**原始**值供"必须显式 opt-in"的场合用。
- `PartAppearance` + `AttachmentDef` + `AttachmentBinding` + `WeaponMount` + `WeaponEntry`
  各加一个 `animationInfo` 字段（binding 里是合并后的结果，`WeaponEntry` 记住"选这把武器时"的有效值）。

解析与合并（`PackManager`）：
- `parseAnimationInfo(JsonObject)`：配件 / 槽位通用；`parseCoverAnimationInfo(coverBlock)`：槽位 `cover` 层。
  键是 `idle`/`fire`/`reload`/`roll yaw`/`roll pitch`，全部可选、坏值只丢那一个键。
- `effectiveAnimationInfo(part, slot, parent)`：`槽位 → 父层配件 → 本配件 → 槽位 cover`，
  逐字段最深一层优先（与 `TurretTraverse.merge` 同一套语义）。
- `parseCoverView` 新增跳过 `animation info` 与 `attachments`：否则它们会被当成第一人称 view 字段塞进镜头补丁。
- `ResolvedVehicle` 新增 `Map<String,Integer> stationBones`（底盘骨 → 站号），在
  `addTopLevelObbs` 里收集：**只有槽位自己写了 `"roll yaw": true`**、且该槽位的配件**没有可见模型**
  （`model == null` 或 `visibility == false`）时才登记——否则配件模型已自转，底盘骨再转一次就是双倍。

渲染：
- `TurretPartAnimation` 重写为数据驱动：`apply(...)` 多了 `AnimationInfo` / `reloading` / `shotClock` /
  `reloadProgress` 参数；clip 名从 `info` 取；`roll yaw`/`roll pitch` 决定 `applyAim` 是否施加该轴。
  新增 `position` 关键帧通道（m808_turret 的 `reload` clip 全是 position），支持 clip 的 `"loop": true`，
  一次性 `fire` clip 改为**每发重放一次**（用 `shotClock` 判窗口）而不是按住扳机时反复甩。
  `reload` 的时间轴直接由 `reloadProgress` 0..1 驱动（`t = progress × clip.length`），clip 长度不必和
  `reload time` 对齐，装填完 clip 正好走完。`resetBone` 也回正 position（用 `BoneSnapshot` 的原始 offset）。
- `VehiclePartLayer`：挂载件按 `info.followYaw()/followPitch()` 决定转不转；子武器同理，不再无条件 0/0 之外
  还固定跟随。**顺带修了一个渲染漏洞**：原先 `visibility:false` / 无模型的挂载件在 `preRender` 就被 `continue`
  掉，于是它的**子武器永远不渲染**——m808 的座位架和 m274 的迷你炮塔都是这个形态，等于"炮不显示"。
  现在不可见件也会登记到骨骼上（`PartBinding.visible`），只是跳过自己的模型、照常画子件。
  另外底盘骨已经被 `applyStationBones` 转过时，挂载件/子件**不再重复施加 yaw**（`mountYawed`）。
- `VehicleWheelModel`：新增 `applyStationBones`，把 `ResolvedVehicle.stationBones` 里的底盘骨按该站
  `getTurretYaw(...)` 旋转（`rotY = restRotY - radians(yaw)`，与 `applyAim` 的 `YAW_SIGN = -1` 同号）。

同步（不进 `SynchedEntityData`，遵守 design.md §3.1 铁律）：
- `TurretState` 新增 `lastShotTick` 和 `reloadProgress()`。
- `updateWeaponAmmoState` 在**已有的** `WEAPON_AMMO` tag 里多写两个**派生值**：
  `rp` = 装填进度 0..1、`sl` = 距上一发多少秒（99 = 没开过火）。两者只在变化时重发。
- `VehicleWheelEntity` 新增 `isReloading(slot)` / `reloadProgress(slot)` / `shotClock(slot)` 读这三个键。

数据：
- `m808can.json`：补上缺的逗号、`anmiation info` → `animation info`、删掉重复的第一个 `"armor"` 块
  （保留 3/3/3/3/3/3 那份，即原文件里 Gson 实际生效的后者）。**这是唯一一处"以前根本加载不出来"的修复**：
  改之前 m808 主炮整件不存在。
- `base/m808.json` 的 `extra seats` 槽位本来就已经写了 `{"roll yaw": true, "idle": "idle"}`（数据早就在，
  只是代码没读），本轮**未改数据**，改的是代码——现在这行真的会让 `turret2` 底盘骨跟随 1 号站 yaw。

**新增：加载期校验（避免"静默不播"）**
`animation info` 最大的坑是 clip 名写错时**完全没有反馈**——渲染器只是降级成"只转不播"，
看起来和"这个配件本来就没动画"一模一样。`PackManager.warnMissingAnimationClips` 在解析配件时读一次
该配件的动画文件，把**显式写出来的** clip 名逐个对照 `animations` 成员；缺失就 warn 一次
（每个 配件+文件 组合只 warn 一次，不刷屏）。默认回退名（没写 `fire` 却回退到 `"fire"`）不参与校验，
否则每个只有 idle 的配件都会被误报。

实测：第一次跑起来报了 5 条，逐条核对后确认**全部是误报**（报的是 `fire`/`reload` 这两个
"没写但会回退"的默认名），改成只校验显式名后归零，说明数据是对的。

**未做 / 有意为之**
- 缺失资产（§勘察第三条）按用户要求未动。
- 底盘 `idle` clip 名仍写死 `"idle"`（底盘没有 `animation info` 块）——本轮范围是配件/槽位级；
  底盘级若要支持，`BaseVehicleData` 加同一个字段即可，已在 devlog 记为后续项。
- 座位/相机（`SeatCameraAnchor`）仍读同步的 yaw/pitch，不读"实际骨骼姿态"，所以底盘骨被锁死时**相机仍会跟瞄准转**。
  这是既有设计（相机跟伺服角，不跟网格），本轮未改。

**验证**
- `./gradlew build` **BUILD SUCCESSFUL**；用 Gson 扫全部 126 个包 JSON：**0 个不合法**（修复前 1 个）。
- `runServer` 启动：`Content packs loaded: 3 bases, 52 attachment files`，无 attachment 解析错误。
- `runServer` 启动日志确认 **0 条 clip 缺失警告**（5 条误报修掉后）。
- ⚠️ **未做游戏内目视验证**（需要人在驾驶位上看炮塔/炮管/装填动作）。要看的点：
  ① m808 迷你炮塔座圈（底盘骨）是否随 1 号站转；② m808 主炮 `cannon_fire` 是否每发甩一次而不是连甩；
  ③ `m808_turret` 的 `reload` clip 是否随装填进度走完；④ 其他炮塔与改动前观感一致。
- ⚠️ 运行期读的是 `run/config/haloomnimotive/packs/...` 的磁盘副本（磁盘优先）；该副本已陈旧，
  测试前要么删掉它，要么确认启动日志出现 `Bundled pack ... synced N new file(s)`。

---

### 2026-11-12 — 修复：悬空时踩刹车会让引擎空转（转速被顶到红线）

**需求（用户）**："当载具悬空时踩刹车不应该导致引擎空转"。

**根因**：腾空分支把**原始输入轴**当油门用，并且下游又取了绝对值。
- `runPhysicsAndMove` 的空中分支：`throttleLevel = min(1, abs(zza))`、
  `updateEngineSpeed(false, zza, ...)`；
- `Powertrain.airborneRpm`：`target = idle + min(1, abs(throttle)) × (redline - idle)`。

`zza` 是"前后轴"：前进时 **W = +1、S = −1**。取绝对值后 **S（刹车）也等于 1**，
于是空中一踩刹车，转速目标直接变成红线，两处一起把"想减速"翻译成了"轰油门"。
（接地分支是对的：它用 `reversing ? |zza| : max(0, zza)`，S 在前进时读作 0。）

**改动**
- `Powertrain.airborneRpm(pedal, rpm, dt)`：参数改名为 `pedal`，内部由 `min(1, |x|)` 改为
  `min(1, max(0, x))`——**负值（刹车）一律读作 0**，并且不再悄悄接受未归一化的输入。
- 新增 `VehicleWheelEntity.acceleratorPedal(driver, reversing, handbrake)`，作为**输入轴 → 踏板**的
  **唯一转换点**（接地/腾空共用）：
  `reversing ? max(0, -zza) : max(0, zza)`，手刹或无人 = 0。它同时修掉同族的第二处错误：
  倒车时 **W 是刹车**，旧代码 `abs(zza)` 却把它读成满油门（只是倒车分支用的转速是齿比推导值，
  所以以前只体现在引擎声的"有载"层和打滑空转上，没人注意到）。
- `updateEngineSpeed(grounded, pedal, handbrake)`：形参改名 `pedal` 并写明契约是"归一化的
  0..1 加速踏板"。三个调用点统一：两个接地分支传 `this.throttleLevel`（原本传 `driver.zza`），
  腾空分支传 `airPedal` 并同时写 `throttleLevel`——所以**引擎音效的"有载/滑行"层也跟着不再被刹车骗到**。
- 空中的刹车灯逻辑未动：`braking = handbrake || (S && 非倒车) || (W && 倒车)`，
  正好与踏板的定义互补（踏板 > 0 ⟺ 没在刹车）。
- 手刹（SPACE）保持原行为：空中也切断踏板、目标转速 = 怠速。

**验证（数值探针，`tools` 外的一次性程序）**：用真实 `Powertrain` 跑 2 秒腾空，四种输入组合：

| 输入 | 旧踏板 | 旧 rpm | 新踏板 | 新 rpm |
| --- | --- | --- | --- | --- |
| W（前进挡，油门） | 1.0 | 6998 | 1.0 | 6998 |
| **S（前进挡，刹车）** | **1.0** | **6998** | **0.0** | **800** |
| **W（倒挡，刹车）** | **1.0** | **6998** | **0.0** | **800** |
| S（倒挡，油门） | 1.0 | 6998 | 1.0 | 6998 |

**为什么不是"刹车时降转更快"**：真实车在空中离合分离，踩刹车只作用在轮上、与曲轴无关；
踏板 0 时 `airborneRpm` 的目标本来就是怠速，所以表现为"松油回落"，
只是不再被错误地当成全油门。没有新增状态、没有改受力，落地仍直接切回齿比推导值。

**文档**：`powertrain.md` §1.4 的公式与说明改成"油门 = 加速踏板（0..1），不是输入轴"，
并写明 S/W 在各自方向上是刹车、读作 0，附本次 bug 的结论。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 启动无异常。
**未做游戏内验证**：需要在跳台上分别按 W / S / 空格看转速表与引擎声——预期只有 W（或倒车时的 S）
能把转速拉起来，S（前进时）与空格都回怠速。

---

### 2026-11-12 — 落地 `roll` 字段（底盘 `angle per g` 数据化）

**需求（用户）**："落实 m12 底盘中的 `roll` 字段，`angle per g` 参数改成目前的实际参数"。
开工前确认三点：① 只放 `angle per g`，**`max angle` / `response` 不收**（继续硬编码）；
② 填 **6**（代码里的 `TILT_DEG_PER_G`），**保留**按车重缩放；③ `motorcycle center of gravity` 保持独立顶层字段。

**开工前勘察**
- 全仓库（含 `run/config` 的磁盘副本、`bin`/`build`）**搜不到任何 `roll` 或 `angle per g`** ——
  这不是"已存在但没接"，而是**新字段**。侧倾参数原本全写死在 `VehicleWheelEntity`：
  `TILT_DEG_PER_G = 6.0`（再乘 `REF_MASS/mass`）、`MAX_TILT = 45°`、`TILT_RATE = 4/s`。
- 文档有一处过时：`m12-animation.md` 的 §1 表格与 §4.1 标题还写着 **10°/g**（§5 参数表已是 6）。

**改动**
- `BaseVehicleData`：新增分量 `rollAnglePerG`，以及常量 `DEFAULT_ROLL_ANGLE_PER_G = 6.0`
  （= 历史上所有底盘共用的那个硬编码值，未写 `roll` 的包行为完全不变）。
- `PackManager.parseBaseFile`：解析 `"roll": { "angle per g": <number> }`。
  缺块/缺键/非数字/NaN 一律回退 6.0，负值钳到 0（`"angle per g": 0` = 只跟地形、不吃 G 力）。
- `VehicleWheelEntity`：
  - 删掉常量 `TILT_DEG_PER_G`，改为按车解析的字段 `rollAnglePerG`（默认 6.0），在
    `applyResolvedAttributes` 里从底盘读入；
  - `tiltDegPerG()` → `rollAnglePerG × (REF_MASS / mass)`，**质量缩放保留**（用户确认）。
  - `MAX_TILT = 45°` 与 `TILT_RATE = 4/s` **按用户要求保持硬编码**，注释写明为什么（对所有载具一致）。
- 数据：`data/base/m12.json` 新增 `"roll": { "angle per g": 6 }`（放在 `storage` 之后）。
  m274 / m808 不写 → 走默认 6，行为与改动前逐字一致。
- 文档：
  - `m12datasample.md`：`roll` 段完整说明（参考质量 3000、实际值 = 值×3000/车重、纯视觉、
    0 的含义、为什么 max/response 不入数据）；
  - `m12-animation.md`：§1 表格与 §4.1 的 **10°/g → 6°/g** 更正，§5 参数表的那行从
    `TILT_DEG_PER_G` 改成 `roll.angle per g`（底盘数据字段）；
  - `new-physics.md` §7：`tiltDegPerG()` 那行改为引用数据字段，并写明 45°/4/s 仍是常量；
  - `GUIDE.md` §5.2 的 m12 示例补一行 `"roll": { "angle per g": 6 }`。

**验证**
- `./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 全部合法。
- `runServer`：3 个底盘全部正常覆盖加载，无 `Failed to parse base file`。
- 数值探针（直接读真实 JSON + 复刻解析回退）：m12 = 6.0（来自数据）、m274/m808 = 6.0（默认）；
  m12（总重≈2865 kg）实际 `6.0 × 3000/2865 = 6.28°/g`，与旧行为一致。
- ⚠️ **未做游戏内目视验证**：要看的是改 `angle per g` 之后过弯侧倾/刹车点头的幅度是否随之变化
  （建议临时把 m12 改成 `"angle per g": 0` 与 `12` 各试一次，确认读的是数据而不是残留常量）。

---

### 2026-11-12 — 翻车机制：`roll.max lr roll` / `roll.max fb roll`（取消角度钳制）

**需求（用户）**：`roll` 字段改成 `max lr roll`（左右最大倾角）+ `max fb roll`（前后最大倾角）；
某方向倾角超过上限时载具**翻滚**——向翻滚方向位移、滚一圈后在立起来的位置恢复、翻滚全程驾驶员**无法操作**
（转弯/油门/刹车），并**去掉角度限制**。数据：m12 填 45 / 60。

**开工时的状态**：用户改过的 `roll` 块一开始没在磁盘上找到（我上一轮跑 `runServer` 时内置包把
`run/config/...` 的副本同步覆盖了），确认后从 `src/.../base/m12.json` 读到新块，并且发现
`angle per g` 已被移除——所以解析按"三个键都可选、各自缺省"处理，删掉 `angle per g` 不会改变倾斜比例。

**改动**
- `BaseVehicleData`：新增 `rollMaxLr` / `rollMaxFb`（缺省 45 / 60）与 `MAX_ROLL_LIMIT = 180`；
  `rollAnglePerG` 保留（缺省 6）。
- `PackManager`：解析 `roll.max lr roll` / `roll.max fb roll`，缺块/缺键/非数字/NaN 回退缺省，
  负值钳 0，上界钳 180。**0 = 该轴永不翻车**。
- `VehicleWheelEntity`：
  - **删除 `MAX_TILT` 钳制**。倾角现在可以一路涨上去；只在**腾空**时保留 ±45° 的 sanity 上限
    （空中射线打的是载具下方、不是它踩着的地面，不钳制会挂出 70° 的怪姿态），且**空中不会翻车**。
  - 触发（仅服务端、仅接地、`rolloverSettle` 已归零）：用**平滑后**的 `visualRoll`/`visualPitch`
    与阈值比较——玩家看到的角度越过上限的那一刻开始翻。
  - 翻滚：20 tick（1 s）线性扫到 `dir×360`，另一根轴继续跟地形；`updatePhysics` 整个跳过
    （所以油门/刹车/转向自然无效），速度改写成沿翻滚方向的 4 m/s，引擎回怠速。
  - 竖直抬升 `h·(1−cos θ)`（h = 车体半高）：模型绕实体原点转，不抬的话有一半会穿进地里；
    这个量在 180° 达到峰值、360° 正好归零。
  - 结束：视觉角减去 `dir×360`（±360 与 0 同姿态，不减掉会让平滑把车"倒着转回来"）、
    速度归零、`rolloverSettle = 20` tick 后才允许再次触发。
  - 翻滚期间**不吃撞击伤害**（不因为打个滚把自己撞坏）。
  - 方向约定按现有实现反推并核对：`+roll` = 向**右**侧倾 → 向右侧翻、位移方向 `yaw − 90`；
    `+pitch` = **车头上扬** → 后仰翻、位移 `yaw + 180`。
- 新增 `VehicleRolloverPayload(entityId, axis, dir, ticks)` 并注册（`playToClient`）。
  翻滚是服务端决定、客户端无法从同步量推导的事件，单次下发；两端按同样 tick 数倒计时。
  额外**单独发给驾驶员**——他的客户端在预测、不走跟踪流，漏发就完全看不到翻滚。
- 远程观察者的视觉倾斜原本 10 Hz（隔 tick），翻滚时强制全速（18°/tick 隔 tick 会明显一顿）。

**验证**
- `./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 合法；`runServer` 正常加载 3 底盘、同步 1 个文件。
- 数值探针（复刻公式）：45.2° 起翻、向右 → 角度 45→124→203→281→344→360，
  抬升峰值 1.92 格、末帧回到 0，位移 4 格指向 `yaw−90`；前空翻 -61° 同理指向 `yaw`。
- 解析探针：m12 = `6 / 45 / 60`（`angle per g` 缺失回退 6），m274/m808 全部走缺省。
- ⚠️ **未做游戏内验证**。要看的点：① 平地正常行驶时**不再**出现 45° 夹住的感觉；
  ② 上陡坡/侧坡超限 → 朝倒下方向翻 360°、位移约 4 格、翻滚中按键完全无效、落地后立起来；
  ③ 旁观者看到的是同一次翻滚（而不是延迟/静止）；④ 翻滚中撞墙不掉血。

**已知取舍 / 可再调**
- 翻滚结束**速度归零**（"在立起来的位置恢复"按静止理解）。若想保留惯性/继续滑行，改 `tickRollover` 末行即可。
- 翻滚是"定点动画"：不模拟重心/接触，靠 `h·(1−cos)` 抬升避免穿地；坡上翻完可能仍超阈值，
  1 秒 settle 后会继续朝下翻（视作"滚下山坡"）。想禁止可在数据里把该轴写 0。
- 翻滚时长 `ROLLOVER_TICKS = 20`、位移速度 `ROLLOVER_TRAVEL_SPEED = 4.0`、settle 20 都是代码常量
  （用户只要求两个角度进数据）。

#### 2026-11-12 追加 — 翻滚放慢 + 视角不跟转、平滑回正

**需求（用户）**："侧翻旋转的速度慢点，视角不要跟着旋转，视角平滑回正"。

**改动**
- 翻滚时长 `ROLLOVER_TICKS` 20 → **40**（1 s → **2 s**，9°/tick）；位移速度 `ROLLOVER_TRAVEL_SPEED`
  4.0 → **2.0 m/s**，一圈的总位移仍约 4 格（只放慢旋转，不改"往倒下的方向挪多远"）。
- **视角（rig）与车身倾角分离**：新增 `rigPitch` / `rigRoll`（`getCameraPitch` / `getCameraRoll`），
  在 `updateVisualTilt` 里每 tick 跟随：
  - 翻滚中 → 目标 0，速率 `CAMERA_LEVEL_RATE = 12/s`（约 **4 tick / 0.2 s 就回平**，
    此时车体才转到 77°，不会出现"跟着转了小半圈再回正"）；
  - 翻完后的 `rolloverSettle`（1 s）→ 目标 = 车身倾角，速率 `CAMERA_RECOVER_RATE = 3/s`（**平滑回正**）；
  - 平时 → `k = 1` **直接等于**车身倾角，所以正常驾驶的手感/延迟**完全没变**，这个间接层是零成本的。
- 换用 rig 倾角的入口（只这几处，其余保持跟车转）：
  `HaloOmniMotiveClient` 第一人称视角、`CameraMixin` 第三人称背视、`tiltVehicleLocal`
  （→ 座位挂点 / `getPassengerAttachmentPoint` / 一等/三等机位锚点）。
  **没有**改：模型渲染 `VehicleWheelRenderer`、灯光 bloom、OBB 调试框、`VehicleWheelEntity.localToWorld`
  —— 它们必须跟着车身翻。
- 座位/乘客位置也走 rig 倾角，否则第一人称相机会被座位带到地底下（180° 时）。

**验证**
- `./gradlew build` BUILD SUCCESSFUL；`runServer` 正常加载 3 底盘。
- 数值探针：起翻 45.2° → 视角 18.1 → 7.2 → 2.9 → 1.2 → 0.5°（4 tick 回平），
  翻完 20 tick 内从 0 平滑爬到 7.70（目标 8.0）；时长 2.0 s、位移 4.0 格。
- ⚠️ **未做游戏内验证**：要确认 ① 2 s 一圈的节奏是否满意（再慢就改 `ROLLOVER_TICKS`）；
  ② 翻滚全过程屏幕**不跟着转**、翻完倾角平滑回来；③ 平时驾驶的侧倾手感没有变化（应该有，因为 k=1 直通）。

#### 2026-11-12 追加 — 成员跟翻 / `roll.center` 轴心 / 地形只往上抬

**需求（用户）**：① 成员位置也要跟着翻滚；② `roll` 里加了 `center` 作为翻滚的轴中心（m12 填 `[0,1,0]`）；
③ 地形跟随**只向上抬、不主动向下贴合**，只有探测点下方**无方块**时才向下倾斜，且向下**不限角度**。

**改动**
- **成员跟翻**：`tiltVehicleLocal` 改回用**车身**倾角（`getPitch/getRoll`），所以座位、乘客、
  `getPassengerAttachmentPoint` 全部跟着翻。相机机位锚点单独走新的 `tiltRigLocal`（稳定倾角），
  这样人跟着翻、镜头不被甩到车底。相机**角度**仍用 `getCameraPitch/getCameraRoll`（上一轮的行为）。
- **`roll.center`**：`BaseVehicleData` 新增 `rollCenter`（`Vec3`，缺省 `[0,1,0]`），`PackManager`
  用新的 `vec3Or` 解析（格式错就回退缺省）。翻滚不再用"半高 × (1−cos)"的近似抬升，而是真正的
  **绕轴心旋转**：实体偏移 = `C − R(θ)·C` 再按 −yaw 转到世界系。
  - 直接钉住轴心会在第一帧产生一次跳变（起翻时车本来就已经倾了），所以再减去
    `(C − R(起始角)·C) × (1−p)` 线性淡出：**p=0 和 p=1 时偏移都恰好为 0**，
    数值验证 45.2°→360° 全程 offset 起 0、峰值 (x+1.16, y+1.78)、末 0。
- **地形只往上抬**：`updateVisualTilt` 现在分别算两套坡度：
  - **物理**仍用原始射线高度（`terrainPitch/terrainRoll`），否则下坡会失去重力加速；
  - **视觉**每侧取 `max(均值, 车体 Y)` —— 比车低的地面**不会**把那端拉下去，只有比车高的会抬起来；
  - 例外：该侧任一探测点**下方无方块** → 那一端直接按合成深度 `车体 Y − 3×射程`（≈ −24 格）掉落，
    **不钳制**，得到决定性的"掉下悬崖"姿态（≈79°），而不是被 8 格射程卡在 60°。
  - 抬头方向不设限：爬到足够陡的坡就自然超过 `roll.max fb roll` → 翻车。

**验证**
- `./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 合法；`runServer` 正常（`reading from dir build/resources`）。
- 数值探针（m12 参数）：平地 0°；上坡前轮 +1 → +12.2°；下坡前轮 −1 → 视觉 +0 / 后轮抬高 −12.2°；
  前部悬空 → **−79.1°**（不限角度）；后部悬空 → +79.1°。
- 轴心偏移探针：起 0、峰值 (x+1.16, y+1.78)、终 0（40 tick 全程）。
- ⚠️ **未做游戏内验证**：① 乘客/车手模型是否跟着车一起翻；② 翻车是否绕车厢中部而不是绕地面扫；
  ③ 下坡不再"折"进地里、悬崖边有明显的掉头；④ 镜头仍然不跟转、翻完平滑回正。

**取舍**：`center` 只用 y 时是唯一安全的填法（x/z 会带来横向摆动）；物理坡度不受"只往上抬"影响；
`roll.center` 的坐标系与座位/相机同源（−yaw，X/Z 镜像），与其他字段的模型系在 x/z 上是反的。

#### 2026-11-12 修正 — "探测点下方无方块却不倾斜"

**用户实测**："经过测试探测点下无方块时载具不会向对应方向倾斜。"

**根因**：我上一轮把"有没有支撑"判成了**射线是否命中**，这是错的。
一个 1 格深的洞，洞底仍然是地面，射线**必然命中** → 那一端被判为"有支撑" → 又被
`max(均值, 车体 Y)` 夹回车体高度 → 倾角恒为 0。射线 8 格的射程让几乎所有坑都看起来"有支撑"，
所以这条规则实际上从来没生效过。

**改动**
- 新增常量 `TILT_SUPPORT_DROP = 0.45`（格）：**地面比车体低超过这个数就算够不着**，与射线是否命中无关。
- 新增 `visualSideHeight(avg, hit, base, unsupported)` 三态：
  - 射线打空 → 合成深坑 `base − 3×射程`（≈ −24 格 → 79°），不限角度；
  - 低超过 0.45 格 → 用**地面实际高度**（1 格洞 ≈ 12°，3 格台 ≈ 33°），不限角度；
  - 否则 → `max(均值, 车体 Y)`，即"只许被抬起、不被拉下去"。
- 物理的 `terrainPitch/Roll` 不受影响，仍用原始射线高度。

**验证（数值探针，m12 参数）**
| 场景 | 修正前 | 修正后 |
| --- | --- | --- |
| 平地 | 0° | 0° |
| **前部 1 格深洞** | **0°** | **−12.2°** |
| **前部 3 格台阶** | **0°** | **−32.9°** |
| **前部悬崖（射线打空）** | 0° | **−79.1°** |
| 单轮踩 1 格洞 | 0° | −6.2° |

`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常。
⚠️ 仍需游戏内确认：洞/台阶/悬崖三种情况下车头是否朝对应方向压下去；
若觉得"1 格洞就开始倾"太敏感，把 `TILT_SUPPORT_DROP` 调大（例如 1.0 就只对 ≥1 格的落差生效）。

#### 2026-11-12 追加 — 翻滚撞墙、爬坡、保留动量

**需求（用户）**：① 翻滚遇到墙时不应该继续前进；② 遇到可攀爬的坡时应该正常攀爬；
③ 翻滚应该**保留翻滚前的速度惯性**（保留惯性，自然减速等按正常算）。

**根因**：`updateRolloverMotion` 每 tick 都把 `speed` 强制写回常量 `ROLLOVER_TRAVEL_SPEED = 2.0`、
并把 `velocityYaw` 写成翻滚方向。于是：
- 撞墙时普通碰撞已经把速度削到 0（`clampVelocityToWall`），**下一刻又被写回 2.0**，车贴着墙继续怼；
- 而且翻滚中**砸方块仍然生效**（`smashBlocksWithObbs`），墙直接被撞碎，"继续前进"更明显；
- 翻前开得再快，一翻就变成固定 2 m/s；翻完还在 `tickRollover` 里把速度清零 → 死停。

**改动**
- 删除 `ROLLOVER_TRAVEL_SPEED`；`updateRolloverMotion` **不再写** `speed` / `velocityYaw`，
  只按普通滑行分支同一套 `brakingEfficiencyScaled(massScaled(NATURAL_DECEL))` 做自然减速。
- 新增 `inheritRolloverMomentum()`：翻滚瞬间**沿用当时的整个速度矢量**（方向 + 大小，即动量）。
  只有 `speed < ROLLOVER_IDLE_MOMENTUM (0.5 m/s)` 的"停着翻车"才改用倒下方向 +
  `ROLLOVER_MIN_TUMBLE_SPEED (1.0)` 的轻微位移（否则原地翻没有位移）。
- `tickRollover` 结束**不再把速度清零**：滚完继续按正常物理滑行/自然减速（横向分量由正常抓地力刮掉）。
- **翻滚中不砸方块**：水平扫掠与天花板扫掠两处都加了 `!isRollingOver()`。所以撞墙时由普通碰撞
  （`clampVelocityToWall`）把速度削掉 → 不再前进；而斜坡则照常由 `maxUpStep` / `airborneClimbLift`
  爬上去，不会被"砸穿"。翻滚期间不吃撞击伤害（上一轮已有）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常。
⚠️ **未做游戏内验证**。要确认：① 翻滚撞墙时明显停住（而不是贴墙滑行或砸墙）；
② 朝 1~2 格台阶/缓坡翻滚时能爬上去；③ 高速翻车后能带着速度跑一段再自然减速、不会瞬间停死；
④ 静止被推倒时仍有轻微位移。若"停着翻车"的 1 m/s 太小/太大，改 `ROLLOVER_MIN_TUMBLE_SPEED`。

#### 2026-11-12 修正 — 翻滚减速度改为"介于滑行与刹车之间"，恢复朝倒下方向移动

**用户反馈**：① 翻滚时的自然减速应该比正常大、比刹车小；② "翻滚的对应方向移动怎么没了"。

**原因**：上一轮我把"保留惯性"实现成了**连方向一起保留**（沿用翻滚前的速度矢量），
于是 `velocityYaw` 不再指向倒下方向，玩家看到的就是"翻车后没有朝侧面移动"。
减速也直接复用了普通滑行的 `NATURAL_DECEL`（2.5），对翻滚来说太"滑"。

**改动**
- 新增 `ROLLOVER_DECEL_REF = 6.0`（m/s²，REF_MASS 口径，同样乘 mass 与 breaking efficiency）：
  - 滑行 `NATURAL_DECEL` = 2.5 → m12 实际 ≈ 2.62
  - **翻滚 ≈ 6.28**
  - 刹车 `BRAKE_REF 11 × grip 0.8` ≈ 9.21
  数值探针确认落在两者之间。
- `inheritRolloverMomentum()` 改回**方向 = 倒下方向**（`velocityYaw = rolloverTravelYaw()`），
  但**速度大小沿用翻滚瞬间的**——即"惯性保留在速率上，方向是翻滚的"。
- `ROLLOVER_MIN_TUMBLE_SPEED` 1.0 → **3.0**：静止被推倒时也给一个看得出位移的翻滚初速
  （≈0.7 格），否则"停着翻"几乎原地不动。
- 撞墙即停、不砸方块、能爬的坡照常爬、滚完不清零速度：上一轮的行为全部保留。

**翻滚 2 s 内的位移（数值探针，m12 口径）**
| 翻前速度 | 滚完速度 | 位移 |
| --- | --- | --- |
| 3 m/s（静止起步） | 0 | 0.7 格 |
| 5 m/s | 0 | 1.9 格 |
| 10 m/s | 0 | 7.7 格 |
| 20 m/s | 7.4 m/s | 27.1 格 |

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常。
⚠️ 未做游戏内验证：确认静止/中速/高速三种翻车都朝倒下方向位移、速度掉得比滑行快但不会瞬间停死。
若觉得位移太远/太近，调 `ROLLOVER_DECEL_REF`（越小越远）；静止初速调 `ROLLOVER_MIN_TUMBLE_SPEED`。

#### 2026-11-12 修正 — 翻滚扎进地里 / 旋转由慢到快 / 回正回弹

**用户反馈**：① "翻滚为什么会翻地下去"；② "翻滚的速度应该是由慢到快然后回正后再回弹一下"。

**① 扎进地里的原因**：绕 `roll.center` 旋转需要把车体**抬起来**（`updateRolloverPivot` 每 tick 给实体加
竖直偏移，180° 时约 +2 格）。但同一个 tick 后面还会跑 `updateGravity()`，重力**每 tick 吃掉一点抬升**，
`move()` 最终把车体压回地面高度——而此刻模型已经是倒转 180° 的姿态，于是整台车落到地面**以下**。
修法：`runPhysicsAndMove` 里 `updateGravity()` 之后加 `if (isRollingOver()) fallSpeed = 0`，
翻滚期间不做竖直位移（2 秒的脚本动作，翻完立刻恢复重力，掉下悬崖照样会掉）。

**② 旋转曲线**：`rolloverAngle()` 由线性 p 改为 **p²（缓入）**：
| 剩余 tick | 角度 | 每 tick 转速 |
| --- | --- | --- |
| 40 | 45.2° | 0.2° |
| 30 | 64.9° | 3.7° |
| 20 | 123.9° | 7.7° |
| 10 | 222.3° | 11.6° |
| 0 | 360.0° | 15.5° |

**③ 回正回弹**：新增 `ROLLOVER_BOUNCE_TICKS = 12` / `ROLLOVER_BOUNCE_DEG = 8`：翻车结束、
视觉角归一化之后，在**同一条轴**上叠加一个阻尼正弦 `8° × sin(2πt) × (1−t)`：
+5.8° → +4.6° → 0 → −2.3° → −1.2° → 0（一正一负，衰减到 0）。
`rolloverSettle`（20 tick）覆盖整个回弹窗口，所以回弹的 8° 不可能再次触发翻滚。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常。
⚠️ 未做游戏内验证：① 翻车全过程车体不再钻进地面（尤其 90°~270° 那一段）；
② 起翻那一下明显"慢"，越翻越快；③ 回正后有一下轻微回弹；④ 翻完仍保留动量滑行。
若回弹太夸张改 `ROLLOVER_BOUNCE_DEG`（8），太短改 `ROLLOVER_BOUNCE_TICKS`（12）。

#### 2026-11-12 修正 — 翻滚时"车子往上飞"

**用户反馈**："翻滚的时候这个车子为什么向上飞啊"。

**根因**：竖直抬升用的是 `roll.center` 的公式 `C − R(θ)·C`，而 `center` 填的是 `[0,1,0]`。
这个公式只有在 **center 正好等于车身竖直中点**时才是"绕车身中心转"；m12 的车身模型是
**0.66 ~ 2.9 格**（另有 `electronic_devices` 到 4.08），中点约 1.45，而不是 1.0。
以 y=1 为轴心翻到 180° 只抬升 2 格，于是**车底悬空约 1.3 格、车顶埋进地里约 0.9 格** ——
玩家看到的就是"车往上飞"。

**改动**
- 新增 `rolloverGroundLift(angle)`：竖直偏移改由**车身 OBB 包围盒**算，让最低角贴地：
  `low = −halfAlong·|sinθ| + (cosθ ≥ 0 ? bottom : top)·cosθ`，`lift = −low`。
  直立 0、侧躺 → 半宽（lr）/ 半长（fb）、倒扣 → 车高。数据来自 `ResolvedVehicle.obbs()`（两端一致），
  无 OBB 的底盘回退到实体碰撞盒。
- `updateRolloverPivot` 里竖直分量换成这个 lift，`roll.center` 只保留**水平**轴心（`C − R·C` 的 x/z）。
- 起翻那一帧会突然抬起 ~0.89 格（45° 倾角时最低角已在地面下），所以按同样的 `(1−p)` 淡出起始值：
  **第一帧 lift = 0，最后一帧 lift = 0**（数值探针确认），中间平滑升到 ~2.5 格。
- 翻滚中依旧关重力（否则抬升会被重力吃掉）。

**验证（数值探针，m12 OBB 2.5×2.5×5）**
| 角度 | 旧 lift | 旧车底 | 新 lift | 说明 |
| --- | --- | --- | --- | --- |
| 45.2° | 0.00 | 悬空 0.47 | 0.00（淡出起点） | 不跳变 |
| 90° | 0.29 | 0.29 | 1.25 | 侧躺 = 半宽 |
| 180° | 1.70 | 1.04 | 2.50 | 倒扣 = 车高 |
| 360° | 0.30 | 0.96 | 0.00 | 落地齐平 |

`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常。
⚠️ 未做游戏内验证：翻车全程车底不应再悬空、车顶不应再埋地。
模型比 OBB 高 0.4 格（2.9 vs 2.5），倒扣时车顶理论上仍会轻微入地；若可见，把 `obb` 高度调大即可
（`rolloverGroundLift` 直接读它）。

#### 2026-11-12 修正 — 翻滚改用"正常下落物理"，抬升只作用于渲染

**用户反馈**："还是在往上飞，为什么不能用正常的下落物理"。

**结论：之前的方向错了。** 无论怎么调抬升公式，只要**移动实体本身**去实现"绕轴心转"，
就必然要抬高车体（绕中心转时实体原点必须升到 2 倍轴心高度），玩家看到的就是"车飞起来"。
上一版还为此关掉了翻滚期间的重力（否则抬升会被重力吃掉），于是车悬在空中不落 —— 正是用户描述的现象。

**改动**
- `updateRolloverPivot` **不再改动实体位置**，只计算一个**渲染偏移**：
  - 水平：`C − R(θ)·C`（`roll.center`，起止归零）
  - 竖直：`rolloverGroundLift`（按 OBB 包围盒让最低角贴地，起止归零）
  存到 `rolloverOffset`（世界）+ `rolloverOffsetLocal`（局部），每 tick 插值。
- `VehicleWheelRenderer.applyRotations` 在施加 yaw/pitch/roll **之前**把该偏移加进 poseStack：
  模型绕 `roll.center` 转，**实体本身一动不动**。
- **恢复重力**：删掉"翻滚中 `fallSpeed = 0`"的补丁。翻滚中实体照常受重力与碰撞 ——
  掉下悬崖会真的掉下去。
- 乘客：`tiltVehicleLocal` 额外加上同一个局部偏移，所以人仍然坐在**被画出来的**车壳上。
- 撞墙即停 / 不砸方块 / 能爬坡 / 保留动量 / 由慢到快 / 回正回弹：全部不变。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常。
⚠️ 未做游戏内验证。要确认：① 翻滚时车体**不再上升**、也不再悬空；
② 模型仍然绕车身中部翻转、落地后齐平；③ 翻滚中掉下悬崖会正常下落；④ 乘客跟着车壳转。
OBB 判定箱仍用实体的姿态（不含渲染偏移），翻滚这 2 秒里碰撞盒与画面会有轻微错位 —— 可接受。

#### 2026-11-12 修正 — 侧移消失 / 翻滚弹跳感

**用户反馈**：① "向侧边移动怎么没了"；② "翻滚动画有弹跳的感觉"。

**① 侧移为什么没了**：上一版把"绕 `roll.center` 转"做成**渲染横摆**（模型相对实体左右摆最多 1 格）。
慢速侧翻时物理侧移只有 0.7 格（3 m/s 起步 + 6.28 减速），与渲染横摆**方向相反、量级相当**，
两者正好抵消 → 看起来原地转。
- 渲染偏移改成**只保留竖直分量**，横向完全交给物理速度 → 侧移必定可见。
- `ROLLOVER_MIN_TUMBLE_SPEED` 3.0 → **5.0**（静止被推倒也能滑出约 1.9 格）。
- `roll.center` 因此暂时**不参与**计算（保留解析，字段待用，注释与文档都写明）。

**② 弹跳感从哪来**：旋转曲线用 `p²` 时，**最后一帧转速最高**（15.5°/tick）突然停住；
同一时刻贴地抬升正在从 ~1 格快速回落到 0 —— 两者叠加就是"砸一下 / 弹一下"。
- 曲线改为 `p²(2−p)`：起点导数 0（慢），中段最快，**末帧降到 8.1°/tick**（原来是 15.5）。
- 回正回弹幅度 8° → **4°**、时长 12 → **8 tick**（"回弹一下"保留，但不再是弹簧感）。

**验证（数值）**
| p | 角度 | deg/tick（旧 p² → 新 p²(2−p)） |
| --- | --- | --- |
| 0.03 | 45.6° | 0.4 → 0.4 |
| 0.25 | 79.6° | 6.1 → 6.1 |
| 0.75 | 266.5° | 11.6 → 10.4 |
| 1.00 | 360.0° | **15.5 → 8.1** |

翻滚 2 s 的侧移：5 m/s → 1.9 格；10 m/s → 7.7 格；20 m/s → 27.1 格。
`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常。
⚠️ 未做游戏内验证：确认静止/中速/高速翻车都能看出朝倒下方向的位移，且落地不再有砸/弹的感觉。

#### 2026-11-12 修正 — 翻滚侧移改为固定速度 / 去掉回弹

**用户反馈**：① "侧移不论载具速度大小都应该侧移相同距离与速度"；② "侧向翻滚动画还是在弹"。

**① 侧移固定**：上一版沿用翻前速度 + 按质量/制动效率缩放的减速，**每台车、每种车速滚出的距离都不同**。
改为**固定脚本速度**：`ROLLOVER_TRAVEL_SPEED = 2.5 m/s`，40 tick（2 s）→ **每次都是 5 格**，
与翻前速度无关；滚完把速度归零，不会变成一段额外的滑行（撞墙仍会被普通碰撞削速，这是唯一例外）。
- 删掉 `ROLLOVER_IDLE_MOMENTUM` / `ROLLOVER_MIN_TUMBLE_SPEED` / `ROLLOVER_DECEL_REF`
  以及 `inheritRolloverMomentum()`，换成 `startRolloverTravel()`。

**② "还在弹"**：上一版留了 4°/8 tick 的落地回弹摆动，即使幅度不大，叠加"由慢到快"的转速曲线后
仍然读作弹跳。**整套回弹删掉**（字段、常量、updateVisualTilt 里的叠加块全部移除），
角度单调走完 360°；曲线保持 `p²(2−p)`（起步慢、中段快、末段放缓冲，末帧 8.1°/tick）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常。
⚠️ 未做游戏内验证。要确认：① 静止 / 中速 / 高速翻车，横向位移都是同样的 5 格、同样快；
② 落地后没有多余的回弹/抖动；③ 撞墙仍然会停住。
若 5 格太远/太近，改 `ROLLOVER_TRAVEL_SPEED`（每格 = 0.4 m/s，例如 2.0 → 4 格、3.0 → 6 格）。

#### 2026-11-12 修正 — 翻滚过程中车身上下跳

**用户澄清**："弹跳"指的是**翻滚过程中载具上下跳**，不是落地后的回弹（上一轮删错了东西）。

**根因**：竖直渲染偏移用的是"**最低角贴地**"公式
`low = -halfAlong*|sinθ| + (cosθ≥0 ? bottom : top)*cosθ`。
盒子绕角翻过去时，为了让最低角始终贴地，**车体中心被迫抬高**：m12 实测中心高度
1.25 → **1.77** → 1.25 → **1.77** → 1.25，转一圈上下颠两次 —— 这就是"弹"。

**改动**：`rolloverGroundLift` → `rolloverCentreLift`，改成**绕车身中心转**：
```
lift = 半高 × (1 − cosθ)        # 半高来自底盘 OBB 的竖直范围
```
这样 `升降 + R(C)` 恒等于中心高度，整圈**中心高度不变**（数值验证：0°~360° 全程 1.25）。
代价是中段（135°/225°）车身角会穿进地面约 0.5 格 —— 真实翻滚本来也会啃地，比上下弹好。
上一轮删掉的落地回弹保持不变（仍然没有回弹）。

**验证（数值，m12 OBB 2.5 高 → 半高 1.25）**
| 角度 | 旧：车体中心 | 新：车体中心 |
| --- | --- | --- |
| 0° | 1.25 | 1.25 |
| 45° | **1.77** | 1.25 |
| 90° | 1.25 | 1.25 |
| 135° | **1.77** | 1.25 |
| 180° | 1.25 | 1.25 |

`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常。
⚠️ 未做游戏内验证：确认翻滚全程车体高度平稳、不再上下跳。

#### 2026-11-12 追加 — 恢复"由慢到快"与回正回弹

**需求（用户）**：把翻滚的**由慢到快**和**回正的回弹**加回来。

**改动**
- `rolloverAngle()` 曲线从 `p²(2−p)` 改回 **`p²`**：起步最慢（第 1 帧 0.2°/tick）、落地那一帧最快（15.5°/tick）。
  上一轮为了消除"落地砸一下"给末段缓冲，现在"上下跳"已由 `rolloverCentreLift` 解决，不需要缓冲了。
- 恢复**落地回弹**：`ROLLOVER_BOUNCE_TICKS = 10` / `ROLLOVER_BOUNCE_DEG = 6`，
  回正后在**同一条轴**上叠加阻尼正弦 `6° × sin(2πt) × (1−t)`：
  `+4.6° → +2.1° → 0 → −1.4° → −1.1° → 0`（10 tick / 0.5 s）。
  这是**旋转**上的回弹，不是竖直方向，所以不会再出现"上下跳"。
- `rolloverSettle`（20 tick）覆盖整个回弹窗口，回弹的 6° 不可能再次触发翻滚。

**保持不变**：固定 2.5 m/s 横向滑移（每次 5 格）、翻滚完速度归零、撞墙即停、不砸方块、能爬坡、
翻滚禁操作、走正常下落物理、抬升只作用于渲染。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常。
数值探针：转 1 圈 40 tick，末帧 15.5°/tick；回弹 10 tick 内 +4.6 → −1.1 → 0。
⚠️ 未做游戏内验证：确认起翻明显"慢→快"、落地后有一下轻微回弹，且**没有**上下跳动。

#### 2026-11-12 追加 — 更陡的由慢到快 / 更大回弹 / 退还翻前速度

**需求（用户）**：① 由慢到快的变化更明显；② 回正回弹幅度更大；③ 保留翻滚前速度怎么没了。

**改动**
- 曲线 `p²` → **`p³`**（三次方缓入）：起翻 0.18°/tick（几乎不动）→ 落地 23.0°/tick，对比非常明显。
- 回弹 `ROLLOVER_BOUNCE_DEG` 6 → **12**、`ROLLOVER_BOUNCE_TICKS` 10 → **12**：
  `+8.7° → +6.9° → 0 → −3.5° → −1.7° → 0`。
- **恢复"保留翻前速度"**：上一版滚完 `speed = 0`，所以车翻完就死停。
  现在 `startRolloverTravel()` 先把 `rolloverEntrySpeed = speed` 存下来，
  翻滚结束（`tickRollover`）再 `speed = rolloverEntrySpeed`、朝向还原为车头方向。
  翻滚**期间**的横向滑移仍是固定的 2.5 m/s（5 格）——两者不冲突：
  翻滚那段是脚本位移，翻完接回车自己的速度继续开。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常。
⚠️ 未做游戏内验证：确认 ① 起翻几乎静止、后半段明显加速；② 落地回弹到 12° 能看出来；
③ 高速翻完车还在跑（而不是停住）、低速翻完也按原速继续。

#### 2026-11-12 修正 — 翻滚中保留前进惯性（双分量）+ 阻力改为刹车

**用户澄清**：① "保留速度"指的是**翻滚过程中**保留，不是滚完再续上；② 翻滚的速度阻力改成**和刹车一样**。
按用户选择实现为：**前进惯性 + 固定的倒下方向侧移**（两个速度矢量相加，不是二选一）。

**改动**
- `startRolloverTravel()` 记录两个分量：
  - `rolloverForwardSpeed` / `rolloverForwardYaw` = 翻前的**整个速度矢量**（车头方向的惯性）；
  - `rolloverLateralSpeed` = 固定 `ROLLOVER_TRAVEL_SPEED = 2.5`，`rolloverLateralYaw` = 倒下方向。
- `updateRolloverMotion()` 每 tick：
  1. 前进分量按 **`brakeAccel()`**（= BRAKE_REF 11 × 抓地力 × 3000/车重 × 制动效率）衰减 —— 与 S 键同一套；
  2. 侧移分量恒为 2.5 m/s；
  3. 两者相加得到 `speed` / `velocityYaw`。
- 翻滚结束**不再重置也不再"续上"速度**：剩多少就是多少，正常物理接手。

**数值（m12，刹车 9.21 m/s²，2 s 翻滚）**
| 翻前速度 | 滚完剩余 | 总路程 | 其中侧移 |
| --- | --- | --- | --- |
| 0 | 0 | 5.0 格 | 5.0 |
| 5 | 0 | 5.6 格 | 5.0 |
| 10 | 0 | 8.4 格 | 5.0 |
| 20 | 1.6 | 21.9 格 | 5.0 |

侧移对每台车、每种车速都精确是 5 格；前进惯性则按翻前的速度保留并按刹车减速。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常。
⚠️ 未做游戏内验证：确认高速翻车是"边滚边往前冲（斜向滑出）"、静止翻车只有纯侧移、
重车（抓地/质量不同）减速更慢。

#### 2026-11-12 重做 — 翻滚改为**纯物理刚体盒子**（删除手写阈值，新增重心/尺寸/踢人/回正）

**需求（用户）**：`roll` 字段又改了，现在的翻滚要**按物理算**，保留 G 力倾斜与地形适配，
但按 `roll` 里构建的**带重心的立方体**计算翻滚；不再是"滚一圈自动滚回来"。腾空或角度超过
`max lr/fb angle` 时介入物理翻滚；超过 5 秒没回到范围内且已落地 → 强制把玩家踢下车，
之后右键不再上车、而是原地自动旋转回正，回正后才能上车。

**开工前确认（用户回答）**
1. `max lr angle` / `max fb angle` **删掉**，改成"按重心自动算翻车角"；
2. 翻滚时的垂直运动按**支点真实抬升/落下**（不为了平滑牺牲物理）；
3. 腾空时**保持倾角与角速度**，落地再判定；
4. 5 秒计时只在"**落地且超限**"时累计；
5. 翻覆时右键**一律回正、不上车**；
6. 回正动画 **2 秒**、绕接触边翻回；
7. 翻覆时**怠速、无驱动力**。

**数据格式（`roll` 现在是这样）**
```json
"roll":{ "height": 2, "width": 2.5, "length": 5, "mass center":[0,1,0] }
```
- `width/height/length` = 翻滚盒子的尺寸（格）；`mass center` = 盒子重心，原点 = 盒**底面中心**
（车体着地点），+y 上，+z 前。缺省 2.5 / 2 / 5 / [0,1,0]。
- **翻车角由盒子算出**：左右 `atan((width/2 ∓ cg.x) / cg.y)` = m12 **51.3°**；
  前后 `atan((length/2 ± cg.z) / cg.y)` = m12 **68.2°**。重心越高压越容易翻、越靠前越容易前空翻。
- `angle per g` 仍是可选（缺省 6），G 力倾斜与地形适配原样保留。

**物理（`stepHullAxis`，两个轴各是一块 1-DOF 截面矩形）**
```
alpha = g · (cgX − pivotX) / k² ,  k² = (half²/3 + h²/12) + d²
ω += alpha·dt ;  angle += ω·dt
→ 重心越过支点就加速倒下；没越过就往回压（所以"刚超一点"会先晃才倒，和真车一样）
→ 经过 90° 整数倍 = 着地面：角度钳到该面、ω 反向 ×0.22（落地那一下"砸"）
→ 面朝下 + 重心在支撑面内 + |ω| < 9°/s → 静止（REST），**不会自己起来**
```
- 关键坑：**用"角点贴近地面"判落地是错的** —— 落地角速度 ~100°/s、每 tick 5°，
  一次就可能跳过整个"两个角都贴地"的窄窗（≈0.5°），于是永远检测不到撞击、直接转穿地面。
  改成**按行进方向跨过 90° 整数倍**判落地，并把角度**钳到该面**。
- 绘制偏移 `P − R(θ)·P`（P = 着地那条边的角点）：0° 时 0、90° 时"横向半格 + 竖直半高"，
  即"翻过自己的边"。只加在渲染上（实体照常受重力/碰撞），起翻 0.25 s 内淡入（`pivotBlend`），
  避免那一帧突然抬 1 格。成员走 `tiltVehicleLocal`（含同一个偏移），相机机位锚点不跟。
- 翻滚中速度 = 翻前的速度矢量，按 `HULL_SLIDE_FRICTION = 6 m/s²`（车壳刮地）衰减；不砸方块、不吃撞击伤害。
- 腾空：四个轮子全部离地 → 姿态冻结、带角速度继续转（空中没有力矩）；落地再判定。

**状态机**（`hullMode`）：`NORMAL` → `AIR` → `TUMBLE` → `REST` → `RECOVER` → `NORMAL`。
- 服务端权威；客户端从**已有的同步标签** `WEAPON_SELECTION` 读 `"hull mode"` / `"hull roll"` /
  `"hull pitch"`（这个类不允许新增 `SynchedEntityData` 访问器）。翻滚中每 5 tick 重发，静止/回正只发一次。
- `VehicleRolloverPayload` **删除**（不再需要单次下发 + 倒计时）。
- 实体 NBT 存 `hull mode` / `hull lr` / `hull fb`，所以重进世界车还躺着（不会白捡一次回正）。

**踢人 / 回正**
- `HULL_EJECT_TICKS = 100`（5 s）：只在"落地 && 超限"时累计，回到范围内清零；满 5 s →
  `forceDismount = true; ejectPassengers()`。
- `HULL_RECOVER_TICKS = 40`（2 s）：`canBeRighted()`（REST + 空车）时右键 → `startRecovery()`，
  smoothstep 从当前角回到 0；期间 `isTumbling()` 为真，`canAddPassenger` 拒绝上车。
- 翻滚中的车右键不做事；`canAddPassenger` 也拒绝所有翻覆状态。

**改动文件**
- `BaseVehicleData`：删 `rollMaxLr/rollMaxFb/rollCenter`，加 `rollWidth/rollHeight/rollLength/rollMassCenter`
  + `DEFAULT_ROLL_*` / `MIN_ROLL_EXTENT`。
- `PackManager`：解析 `roll.width/height/length/mass center`（重心钳进盒子，避免翻车角退化）；
  `m12.json` 删掉 `max lr angle` / `max fb angle`。
- `VehicleWheelEntity`：整块 `ROLLOVER_*` → `HULL_*`（常量/字段/状态机/physics/offset/publish/adopt/
  recovery），删 `rolloverAngle/beginRollover/startRolloverFromServer/tickRollover/updateRolloverMotion/
  updateRolloverPivot/rolloverCentreLift`；`isRollingOver()` → `isTumbling()`；
  `getRolloverOffset()` → `getHullRenderOffset()`；`updateObbState` 服务端不再"有 OBB 才算倾角"
  （没有倾角就没法判翻车）；`interact` / `canAddPassenger` 加翻覆分支；NBT 存状态。
- `VehicleWheelRenderer`：改调 `getHullRenderOffset`。
- `HaloOmniMotive`：取消 `VehicleRolloverPayload` 注册；删 `network/VehicleRolloverPayload.java`。

**数值探针（Python 复刻 stepHullAxis，dt=0.05）**
| 起始角 | 结果 |
| --- | --- |
| 52°（刚过 51.34） | 2.55 s 落到 **90°**，落地反弹 −16.8°/s → 停 |
| 60° | 1.3 s 到 90° |
| 40°（未过翻车角） | 1.35 s 回 **0°**（会晃一下再停） |
| 120° | 1.3 s 回到 90° |
| 180°（底朝天） | 直接停在 180° |
| 50° 前后轴 | 回 0°；69°/80° → 90° |

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（3 bases / 52 attachments）；
`docs` JSON 校验 126 个文件通过。
⚠️ **未做游戏内验证**。要确认：
① 侧坡/踩空到 51° 左右会先"晃一下"再倒，倒下去躺在 90° 不起来；
② 倒的过程车身随支点先抬后落（不是平移）；
③ 躺 5 s 后玩家被弹出，右键 2 秒翻回来，期间上不去车；
④ 腾空时姿态不跟地面、落地才判定；
⑤ 重进世界车还躺着。

#### 2026-11-12 修正 — 前后轴（pitch）的力矩方向 / 重心偏移

**自查发现的 bug**：前后轴的截面坐标是"前方朝右"，所以 +pitch（抬头）是**逆时针**，
而左右轴（+roll = 右侧下沉）是**顺时针**。`hullContact()` 一开始对两个轴用了同一个顺时针公式，
结果 69°（刚过 68.2° 翻车角）不但不倒，反而**自己往回走**（数值探针：69° → 68.77°）。

**改动**
- `hullContact(..., boolean noseUp)`：pitch 轴用 `s = -sin(angle)`，即截面坐标里逆时针旋转。
- `stepHullAxis`：pitch 轴的力矩符号取反（逆时针正方向下，"重心在支点后方"才继续倒）。
- `restTumble` 只 snap **engaged** 的轴：没翻的那根轴保持地形倾角，不会因为另一根轴翻了就被拽平。

**修正后的数值探针（dt = 0.05）**
| 起始 | 结果 |
| --- | --- |
| roll +52 / −52 | → **+90 / −90**（侧躺），落地反弹 ±16.8°/s |
| roll 60 | → 90（1.3 s） |
| roll 40（未过 51.34） | → 0（1.35 s） |
| roll 120 / 180 | → 90 / 停在 180 |
| pitch +69 / +80 | → **+90**（立在后脸上） |
| pitch −69 / −80 | → **−90**（立在前脸上） |
| pitch ±50（未过 68.2） | → 0 |
| roll 52 且重心 y=0.6 | → 0（翻车角升到 64.4°，更稳） |
| roll +52 且重心 x=+0.3 | → 90（+侧翻车角降到 43.5°）；−52 时回到 0（−侧 57.2°） |

**验证**：`./gradlew build` BUILD SUCCESSFUL。
⚠️ 仍未做游戏内验证。

#### 2026-11-12 重做 — 翻滚改为 **8 顶点 + 重心 + 旋转中心**（修腾空抽搐 / 斜坡滚一半）

**用户反馈**：① `roll` 里加了 `center` 作为旋转中心；② 腾空时会**抽搐**；③ 在斜坡上**滚一半就不滚了**；
④ 应该按**8 个顶点与重心**结合计算倾斜与滚转。

**①②③ 的根因**
1. **腾空抽搐**：客户端进 `HULL_AIR`（姿态冻结）后，服务端隔几 tick 发布的旧标签仍是 `NORMAL`，
   `adoptHullState` 每 tick 把客户端拽回 `NORMAL`，下一 tick 又判成 `AIR` → 两态每 tick 来回跳，
   冻结/跟地形交替 = 抽搐。修法：客户端在 `HULL_AIR` 时**忽略**服务端的 `NORMAL`
   （AIR 是本地姿态状态，不是服务端指令）。
2. **斜坡滚一半**：旧模型把"着地面"当成**世界水平**的 90° 整数倍，力矩也算在水平面上；
   斜坡上永远等不到"两个角同高"，于是卡在半路。而且支撑力按竖直方向算，斜坡上永远存在一个
   无法平衡的力矩。

**新模型（`updateHullGeometry` + `stepHullTumble`，每 tick）**
1. 8 个顶点按当前 (roll, pitch) **绕 `roll.center`** 旋转到世界坐标；
2. 每个顶点**向下打射线**取地面高，穿透量 = 地面 − 顶点；
3. `lift = max(穿透)` → 只作为**渲染抬升**（实体照常受重力，不会飞）；
4. 离最深顶点 `HULL_CONTACT_BAND = 0.3` 格以内的顶点 = 被地面托住，按权重分担车重；
5. 支撑力方向 = 这些顶点的**地面点拟合出的平面法线**（3 个以上顶点才有；否则竖直向上）；
6. 对**重心**取矩 → 绕左右轴 / 前后轴的角加速度；惯量 = 盒子惯量 + `m·d²`（d = 重心到接触质心）；
7. 落地（≥3 顶点 + 还在转）→ 角速度反向 ×0.15；面朝下 + |角速度| < 4°/s 连续 0.5 s → REST。

**`roll.center`（旋转中心）**
- `PackManager` 解析 `"center"`，钳进盒子内；缺省 `[0,1,0]`（盒子中心）。
- 绘制偏移 = `center − R·center`（这个点原地不动、其余绕它翻）+ `(0, lift, 0)`；
  `pivotBlend` 淡入避免起翻那一帧跳一格。
- 成员跟同一个偏移（`tiltVehicleLocal`），相机锚点不跟（`tiltRigLocal`）。

**数值探针（Python 复刻同一份算法，dt = 0.05）**
| 情况 | 结果 |
| --- | --- |
| 平地 roll 60 | 0.55 s 落地，**1.65 s 静止在 90.2°** |
| 平地 roll 52（刚过 51.3） | 1.2 s 落地，2.75 s 静止在 89.7° |
| 平地 roll 40（未过翻车角） | 回 **−0.1°**，1.95 s 静止（然后回 NORMAL） |
| 20° 坡 roll 60（上坡侧） | 静止在 **69.7°** = 90 − 20.3（顺坡躺下） |
| 20° 坡 roll −60（下坡侧） | 静止在 **−109.7°** = −(90 + 20) |
| 35° 坡 | **54.7° / −125.4°** |
| pitch +75 / −75 | **+91.2° / −91.2°**（立在前/后脸上） |

**改动文件**
- `BaseVehicleData`：加 `rollCenter` + `DEFAULT_ROLL_CENTER`。
- `PackManager`：解析 `roll.center`（钳进盒子）。
- `VehicleWheelEntity`：删掉 `HullAxis` / `HullContact` / `stepHullAxis` / `snapToHullFace` /
  `hullContact`；新增 `hullToWorld` / `updateHullGeometry` / `stepHullTumble` / `hullSurfaceNormal`，
  字段换成 `hullRollRate` / `hullPitchRate` / 8 个顶点数组 / `hullLift` / `hullContacts`；
  `adoptHullState` 不再在 AIR 时接受 NORMAL；NBT 键 `hull lr/fb` → `hull roll/pitch`。
- 文档：`m12-animation.md` §4.2、`m12datasample.md`、`GUIDE.md`。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（3 bases / 52 attachments）。
⚠️ **未做游戏内验证**。要确认：① 腾空不再抽；② 斜坡上顺着坡躺下、不会卡在半路；
③ 平地上倒下去 1.5~2 s 静止；④ 回正 / 5 s 踢人 / 重进世界仍然生效。

#### 2026-11-13 移除 — 翻滚整块代码（保留 `roll` 盒子字段的解析）

**需求（用户）**："移除这一块翻滚的代码"；确认口径为"**物理和状态机全删，但 `roll` 的盒子字段继续解析、
只是不再使用**"。

**删掉的东西**
- `VehicleWheelEntity`：
  - 常量：`HULL_GRAVITY` / `HULL_CONTACT_BAND` / `HULL_CONTACT_EPS` / `HULL_REST_RATE` /
    `HULL_REST_TICKS` / `HULL_RESTITUTION` / `HULL_TUMBLE_DAMPING` / `HULL_FACE_DAMPING` /
    `HULL_MAX_OMEGA` / `HULL_PIVOT_BLEND_RATE` / `HULL_SLIDE_FRICTION` / `HULL_EJECT_TICKS` /
    `HULL_RECOVER_TICKS` / `HULL_NORMAL|AIR|TUMBLE|REST|RECOVER` / `CAMERA_LEVEL_RATE` /
    `HULL_MODE_KEY|HULL_ROLL_KEY|HULL_PITCH_KEY`。
  - 字段：`hullMode` / `hullRollRate` / `hullPitchRate` / `hullSettleTicks` / `hullContacts` /
    `hullImpactCooldown` / 8 个顶点数组 / `hullPen` / `hullWeight` / `hullLift` / `hullNormal*` /
    `hullCg*` / `tippedTicks` / `recoverTicks` / `recoverRoll0|Pitch0` / `pivotBlend` /
    `hullStateDirty` / `rolloverOffset|prevRolloverOffset|rolloverOffsetLocal` /
    `rigPitch|rigRoll|prevRigPitch|prevRigRoll` / 实体侧的 `rollWidth|Height|Length|MassCenter|Center`。
  - 方法：`balanceRoll` / `balancePitch` / `massCenterHeight` / `isOverturned` / `isTumbling` /
    `canBeRighted` / `hullToWorld` / `updateHullGeometry` / `hullSurfaceNormal` / `stepHullTumble` /
    `enterTumble` / `restTumble` / `resetHullState` / `updateHullOffset` / `clearHullOffset` /
    `getHullRenderOffset` / `publishHullState` / `adoptHullState` / `startRecovery` /
    `updateTumbleMotion` / `updateHullTimers` / `updateCameraTilt`。
  - 钩子：`canAddPassenger` 的翻覆判定、`interact` 的右键回正分支、`runPhysicsAndMove` 的翻滚分支、
    砸方块 / 撞击伤害 / 天花板砸击的 `!isTumbling()` 守卫、`updateObbState` 的倾斜更新条件、
    实体 NBT 的 `hull mode|roll|pitch`。
  - `tiltVehicleLocal` 不再加渲染偏移；`tiltRigLocal` 直接复用车身倾角；
    `getCameraPitch/Roll` 保留为 `getPitch/Roll` 的别名（相机代码不用改）。
- `VehicleWheelRenderer`：删掉绘制偏移的 `poseStack.translate`。
- **保留**：`BaseVehicleData.rollWidth/Height/Length/MassCenter/Center` 与 `PackManager` 对
  `roll.width/height/length/mass center/center` 的解析与钳制（数据文件保持兼容，只是没人用）。

**恢复的行为**
- `updateVisualTilt` 回到"4 个轮胎射线 + `angle per g` → 平滑"的单一分支，没有状态机；
  腾空时倾角钳在 ±45°（`AIR_TILT_LIMIT`，这个常量也回来了）。
- 翻滚中才会用到的"不砸方块 / 不吃撞击伤害 / 不上下车"全部去掉，普通驾驶行为与翻滚功能之前完全一致。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 校验通过。
⚠️ 未做游戏内验证。要看：① 正常驾驶的倾斜手感没变；② 陡坡上只是倾斜、不再翻车；
③ 车不会被"卡"在不能操作的状态（右键就是上车）。

#### 2026-11-13 重做 — 翻滚：4 个定位点 + 长方体 8 顶点 + 重心垂线选检测面

**需求（用户）**
1. `roll` 里的定位点规范成 4 个并搬进 `roll`：`roll.locators`；这 4 个点与 `roll.height` 组成一个
   **长方体**，其 8 个顶点就是翻滚检测点。
2. 从重心（`roll.mass center`）向下画垂线，垂线从哪个面穿出，那个面就是**检测面**；它的 4 个顶点
   = **激活监测点**，只有它们参与倾斜计算。
3. 逻辑照搬原来的监测点：某点下方为空、且车在地面上 → 车朝那个点转（转轴 `roll.center`，不限角度）。
4. 4 个激活点里只要有一个不是"原本的轮胎点"（重心垂线不在底面）→ **翻车状态**：切断驾驶、视角不跟
   倾斜、落地 **3 秒**后踢出全部成员；右键 **1 秒**回正。
5. 腾空时保留角速度惯性；顺手把"翻滚导致的位移"做出来。

**开工前的口径确认（用户回答）**
- 定位点 = 现在的 `wheel locators`，**搬进 `roll.locators`、旧顶层键作废**；
- 算法：**照搬 4 射线拟合** + 把翻滚位移做出来；
- 实心陡坡上"重心垂线离开底面"也算翻车，而且这种车**肯定会滚下坡**；
- 翻车状态下保留惯性、按车壳刮地减速；成员跟车身一起转、画面平视。

**数据格式**
```json
"roll": {
  "locators": [[-1.345,0,2.315],[1.345,0,2.315],[-1.345,0,-2.315],[1.345,0,-2.315]],
  "height": 2, "mass center": [0,1,0], "center": [0,1,0]
}
```
- 顶层 `wheel locators` **不再解析**（`roll.locators` 缺省时回退 wheelbase/track 矩形，等于旧行为）；
  `turning wheel locators` 仍在顶层（转向轴线用），缺省回退到 `roll.locators`。
- `width` / `length` 删掉——底面的长宽由 4 个点读出来。`mass center` 钳进盒子内部（贴到面上会让检测面
  不唯一），`center` 也钳进盒子。
- m12 / m274 补 `roll`（locators + height + mass center + center），m808 用履带接地点 + 高 2.5。

**算法（`updateVisualTilt` 整块重写）**
1. 8 个顶点按当前 (pitch, roll) 转到世界坐标；每个顶点向下打射线（上方 2.5 格 → 下方 8 格）。
2. **先把车壳放回地面**：旋转是绕实体原点做的，侧躺时长方体伸到原点下面，所以先按"最深的顶点正好贴地"
   平移实体（±0.6 格内才做，明显在半空就交给重力），并同步平移顶点表。
3. **检测面**：重心垂线与六个面求交，取最小正交点（凸体，不需要判断交点是否在面内）。
   检测面 ≠ 底面 → `ROLL_OVER`（带 2 tick 滞回）。
4. **目标高度**：无方块 → 顶点 − 24；地面低于**车底基准**（实体 Y）0.45 以上 → 地面；否则
   `max(地面, 基准)`。基准取实体 Y 而不是顶点自身高度——用顶点自身高度会让"已经抬起一点的车"变成
   自己拟合的不动点，卡在半路（第一版实测：40° 侧倾停在 9.18°）。
5. **拟合** (pitch, roll)：高斯-牛顿 + **线搜索**。纯 GN + 硬钳步长在陡坡上会振荡（60° 坡实测卡在
   −118°、永远滚不完），线搜索后才收敛。
6. **跟随**：`(target-current) × TILT_RATE·DT`，每 tick 最多 6°；角度不钳制。
7. **钉住接触棱**：转之前最低的顶点，转之后沿水平方向平移回原位 → 这就是**翻滚位移**（车壳绕棱滚过去）。
8. 落地修正 + 钉棱都只在 `ROLL_OVER / ROLL_RIGHTING` 期间做（正常行驶不钉，避免侧倾来回时横向漂移）。

**翻车状态 / 回正 / 踢人**
- 翻车中 `runPhysicsAndMove` 跳过 `updatePhysics`：无动力、无转向，速度按 `ROLL_SLIDE_FRICTION = 6 m/s²`
  衰减；不砸方块、不吃撞击伤害、天花板不砸。
- `getCameraPitch/Roll` 在翻车/回正中返回 0（机位仍跟着车走）；`canAddPassenger` 拒绝；右键 → 回正
  （`ROLL_RIGHT_TICKS = 20`，smoothstep 到 0，过程中照旧钉棱滚动）。
- 落地累计 `ROLL_EJECT_TICKS = 60`（3 s）→ `forceDismount + ejectPassengers()`。
- 状态与姿态存 NBT（`roll mode/pitch/roll/ticks`）；同步走已有的 `WEAPON_SELECTION` 复合标签
  （`hull mode` / `hull pitch` / `hull roll`），翻车中每 5 tick 重发；远程副本直接读它。
- 服务端**始终**跑姿态更新（`updateObbState` 不再"有 OBB 才算倾角"），否则翻车状态没人权威判定。

**数值探针（Python 复刻同一份算法，dt = 0.05）**
| 情况 | 结果 |
| --- | --- |
| 平地 roll 5 / 40（未过 51.3°） | 回到 **0°**，不翻 |
| 平地 roll 60（过平衡角） | 0.9 s 落到 **90°** 侧躺，y 抬 1.34、横移 0.67 格 |
| 平地 pitch 70（过 68.2°） | 落到 **89.4°** 立在后脸上 |
| 底朝天 roll 180 | 停在 **180°**（y 抬 2.0） |
| 20° / 40° 坡 | 贴合 **−20° / −40°**，不翻 |
| 60° 坡 | 越过平衡角 → 一路滚：4 s 转过 200°+、滚出约 6 格 |
| 悬崖边（一个角悬空） | 0.5 s 内翻过去，停在 **≈126°**（挂在崖边） |

**改动文件**：`BaseVehicleData`（删 `rollWidth/Length`、`rollHeight` 语义改为"底面之上多高"）、
`PackManager`（`roll.locators` 解析 + 旧键作废 + 重心/中心钳制）、`VehicleWheelEntity`（整块 ROLL_*）、
m12/m274/m808 的 `roll`，文档 m12datasample / m12-animation §4 / new-physics §7 / GUIDE / content。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 正常（3 bases / 52 attachments）；
126 个包 JSON 校验通过。
⚠️ **未做游戏内验证**。要看：
① 正常驾驶的倾斜手感没变（平地/缓坡不该有漂移）；
② 侧坡到 50° 左右开始翻，翻到底后不能开、视角是平的；
③ 悬崖边踩空会朝那个角翻下去、并且真的滚出一段距离；
④ 落地 3 秒踢人、右键 1 秒回正、回正后能正常上车；
⑤ 腾空翻滚有惯性（不再空中抽搐）；⑥ 重进世界车还躺着。

#### 2026-11-13 修正 — 翻滚抽搐 / 回正 1.5 秒 / 回正前禁止上车

**用户反馈**：① 基本上没问题，但**有抽搐**；② 回正改成 **1.5 秒**；③ **回正之前不许再上车**。

**抽搐的三个来源，逐个掐掉**

1. **躺着的车上下抖 20 Hz**（主因）。侧躺后长方体伸到实体原点**下面**，实体被抬高 1.3 格，于是原版
   `onGround()` 永远是 false：每 tick 重力把车往下拽 2.5 cm，接着"落地修正"又把它推回去 —— 静止的车
   一直在做 2.5 cm 的上下振动。
   修法：新增 `hullGrounded`（由落地修正那一趟算出来，表示"车壳下面确实有地"）。翻车状态下且
   `hullGrounded` 时**直接不加重力**（`fallSpeed = 0`），车壳完全静止；真的滚下悬崖时 `hullGrounded`
   为 false，重力照常。落地修正另加 5 mm 死区，避免毫米级 `setPos` 抖动。
2. **开着的时候上下点头**。上一版把"腾空保留角速度"用在了所有状态：车压过方块台阶时拟合步长会有几度/
   tick，一旦某一 tick 轮子离地，姿态就带着这个角速度继续转，落地再被掰回来 —— 反复点头。
   修法：**只有已经翻了的车**才在腾空时保留角速度；正常行驶离地时姿态**冻结**（空中没有力矩，本来就不该转）。
3. **旁观者看到一跳一跳**。远程副本的姿态只从同步标签读，而标签每 5 tick 才发一次 → 滚动时一顿一顿。
   修法：① 车在明显转动时（|角速度| > 20°/s）改成每 2 tick 发一次；② 远程副本不再"只会照抄"——
   它只在偏差超过 8° 时吸附到标签值，平时跑同一份拟合，所以是连续的。状态翻转滞回 2 → 3 tick。

**另外两项**
- `ROLL_RIGHT_TICKS` 20 → **30（1.5 秒）**。
- 回正之前不能上车：`canAddPassenger` 在 `rollMode != NORMAL`（含回正中）时一律拒绝，`interact` 的
  翻车分支也先返回 `CONSUME`、根本走不到上车那一支——这两条本来就成立，本轮又复核了一遍。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。
⚠️ 未做游戏内验证。要看：① 翻倒躺平后车身**完全静止**（不上下抖）；② 平地/台阶行驶不再点头；
③ 旁观者看到的是连续滚动；④ 右键 1.5 秒回正，回正完成前点不上去、完成后可以上车。

#### 2026-11-13 追加 — 抽搐定位到"翻滚过程中"（钉棱选点 + 落地慢一拍）

**用户反馈**：抽搐发生在**翻滚倒地的那一段**（不是躺着时，也不是开车时）。数值探针里一条理想平地滚转
是平滑的，所以问题在"每 tick 的两处修正互相追"：

1. **钉棱只钉"最低的那个顶点"**：一次滚转前后两个顶点（前/后）高度相同，浮点误差让"最低点"每 tick
   换一个，而两个顶点的水平位移不同 → 车壳每 tick 左右平移几厘米 → 规律抽。
   改成**接触带质心**：把"与最低点相差 0.06 格以内的顶点"全部算作接触点，取它们前后的平均水平位移。
   两个顶点谁最低都不影响结果。
2. **落地修正比姿态慢一拍**：原来只在姿态更新**之前**按旧姿态抬一次。滚转每 tick 转 6°、半径 1.3 格，
   等于车壳每 tick 比地面多埋 0.14 格，下一 tick 再弹出来 → 整段翻滚在"磕"地。
   改成**姿态更新之后再按新姿态**重算 8 个顶点并抬一次（翻车状态下每 tick 多 8 条射线，正常行驶不受影响）。

**探针（平地，初始 roll 55°，逐 tick）**：roll 60.6 → 89.8 单调，y 1.17 → 1.345 单调，x 0.11 → 0.77
单调 —— 没有反向，即没有振荡。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。
⚠️ 未做游戏内验证。若方块地形上翻滚仍有一下一下的顿挫（那是 8 个顶点跨方块边界时地面高度整格跳变），
下一步是把探测到的地面高度做每顶点低通平滑。

#### 2026-11-13 修正 — 右键回正"瞬间完成"

**用户反馈**：翻车时右键载具，回正还是瞬间就完成了。

**根因**：回正是**服务端**动作（`startRighting` 只在 `!isClientSide` 调），客户端只是从同步标签 `WEAPON_SELECTION` 的 `hull mode` 里读到
"模式变成 ROLL_RIGHTING"。但客户端自己那份动画起点 `rollRightPitch0 / rollRightRoll0` **从来没被赋值**
（它没走 `startRighting`），一直是 0 —— 于是 `stepRighting` 把姿态从 **0 插值到 0**，开局那一帧就把车
立起来了，而服务端还在慢慢摇。站着看的人（3 秒后成员已经被弹出，客户端那份是远程副本）看到的就是"秒回正"。

**修法（`syncRollState`，每 tick 在 `updateVisualTilt` 最前面跑）**
- 只要看到同步标签里模式翻成 `ROLL_RIGHTING`、而本地还是 `ROLL_OVER`，就**就地拍快照**：
  `rollRightPitch0/Roll0 = 当前姿态`、`rollRightTicks = 0`。之后每个副本各跑同一段 1.5 s 的 smoothstep，
  起点就是它自己现在躺着的样子 —— 服务端和客户端看到的动作一致。
- 顺手整理了状态归属：非权威副本的**模式**一律镜像标签（不再自己按几何判态），姿态只在偏差 > 8° 时吸附，
  免得两份拟合打架。
- 远程副本原本姿态更新是 10 Hz，而回正/翻滚是"每次调用推进一格"，会让旁观者看到 2 倍时长。
  已改成翻车期间远程副本也跑 20 Hz。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。
⚠️ 未做游戏内验证。要看：右键后 1.5 秒内车壳**缓慢**从躺姿摇到正，而不是一帧立起；期间点不上去，
结束之后可以上车。

#### 2026-11-13 调整 — 翻车踢人 3 秒 → 1 秒

**需求（用户）**：踢人下车从 3 秒改为 1 秒。

`ROLL_EJECT_TICKS` 60 → **20（1 秒）**。还是只累计"翻车状态 + 车壳贴地"的 tick，回正中不累计；
`ROLL_RIGHT_TICKS` 仍是 30（1.5 秒），所以正常玩法是**翻车 → 1 秒内被弹出 → 右键 1.5 秒回正 → 再上车**
（右键来得比 1 秒快时，模式先切到回正，计时就不再涨，人不会被踢）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-13 修正 — 右键回正不该有水平位移

**用户反馈**：右键手动回正时载具不应该位移。

**根因**：`stepRighting` 复用了翻滚那套 `pinHullCorner`（把接触棱钉回原处）。那是为了"盒子绕自己的棱
滚过去、会走"才需要的；用在回正上，就是把车壳从侧躺摇起来的同时**水平推出去最多约一格**。

**修法**
- `stepRighting` **不再钉接触棱**，只保留竖直方向的贴合（按新姿态重算 8 个顶点 → 最深顶点贴地）。
  车壳绕实体原点原地转正，水平坐标一点不动；过程中会从"侧躺时被抬起的高度"平滑落回轮子高度。
- 进入回正时把 `speed` 清零（服务端在 `startRighting`，各副本在 `syncRollState` 看到模式翻转时），
  残余惯性不会把车带着滑走。

**验证**：`./gradlew build` BUILD SUCCESSFUL。⚠️ 未做游戏内验证。要看：右键后车现场立起来、
水平位置不变（只有高度降低），站姿与地面贴合。

#### 2026-11-13 新增 — 座位 `vision`（上车自动切视角 + 平滑时间）

**需求（用户）**：应用 m12 座位里的 `"vision"` 字段：`"default": "TP"` = 上车后自动切第三人称，
`"FP"` = 第一人称；下车后自动切回上车前的人称；`"smooth time"` = 切换时相机从当前视角平滑移动到目标
视角花的秒数。

**开工前确认**：每个座位各自生效（m12 只写在司机座）；骑乘中允许手动按 F5（下车仍恢复上车前的视角）。

**数据**：`SeatDef` 新增 `visionDefault`（"TP"/"FP"/null）+ `visionSmoothTime`（秒，钳 0..5），
`PackManager` 解析座位里的 `vision` 对象。缺省 = 不动玩家视角，老包行为不变。

**客户端**（`entity/client/VehicleVision` + `CameraMixin`）
- 每 tick 观察"上/下车、换座"：上车时记住玩家当前 `CameraType` 并按座位切到目标视角；下车（含翻车
  被弹出）恢复；换座位按新座位重新套用。
- **相机 TYPE 立即切换**（否则角色模型显隐会晚一帧）；`smooth time` 由 **Camera Mixin** 每帧把相机
  **位置**从旧视角机位插值到新视角机位。两个视角朝向相同（都是玩家视线），所以平滑就是推近/拉远。
- 平滑起点取**上一帧相机实际位置**（mixin 在 `Camera.setup` HEAD 记录 `pos`），所以"从地面走进车里"
  和"从车里下车"都不会有跳变。
- 第一人称端点用座位锚点（`advanced first-person` / 炮塔 `view`，新增带 partialTick 的
  `firstPersonCameraAnchor` 重载，避免 20 Hz 台阶），第三人称端点是原来的
  `advanced third-person offset` anchor + distance（含防穿墙射线）。
- **手动 F5 优先**：平滑途中检测到 `CameraType` 被改成别的就取消平滑，模组不会每帧抢视角。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ **未做游戏内验证**（相机是客户端
效果，需要在客户端看）。

#### 2026-11-13 修正 — `vision` 上线时客户端启动崩溃（CameraMixin @Shadow 字段名错）

**现象**：客户端启动即崩，`MixinTransformerError / @Shadow field pos was not located in the target class
net.minecraft.client.Camera. No refMap loaded.`

**原因**：`Camera` 里存机位的字段叫 **`position`**（javap `neoforge-21.1.248-merged.jar` 确认：
`private net.minecraft.world.phys.Vec3 position;`），我写成了 `pos`。本模组的 mixin 配置没有 refmap，
所以 mixin 直接用源码里的名字去匹配目标类 → 找不到字段 → 整个 mixin 应用失败 → 启动崩溃。

**修法**：`@Shadow private Vec3 position;`，`this.pos` → `this.position`。顺手核对了其余 shadow
（`xRot` / `yRot` / `roll` / `setRotation(f,f,f)` / `setPosition(d,d,d)` 和 `setup` 的签名）都与目标类一致。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过；字段名已用 javap 对照真实类确认。
⚠️ 需要客户端再启动一次确认。

#### 2026-11-14 重新标定 — 全族极速压到 140 km/h（V12 = 140，坦克引擎除外）

**需求（用户）**：V12 极速 = 140 km/h，其余引擎按同一比例调整（坦克引擎不动）。

**开工前说明/确认**：用户选了 ① 改**引擎 `redline`**（`engine efficiency` 只乘轮上力，根本不影响极速）；
② **全部按同一比例下调**，V12 140 为天花板。

**做法**（`tools/retune_engines.py`，一次性脚本，可重跑）
- 比例 = `140 / 198.23 = 0.706265`（198.23 = V12 7300 rpm × 0.027155 km/h/rpm；0.027155 来自
  `2π × 0.36 × 3.6 / (60 × 0.85 × 5.88)`，即 trans_6sp 的末挡齿比 × 主减速比 + race 胎半径）。
- 每台引擎：`redline ×= 0.706265`；**扭矩曲线尾节点按原直线插值收到新红线**（红线以下扭矩值一字不变，
  只是不再有红线以上的死数据）；**`acceleration phase` 的速度节点整体缩放**，使末节点 = 新极速
  （这样"没装变速箱"的回退路径也落在同一个极速）。扭矩数值、`idle rpm`、质量、油耗、配方全部不动。
- 坦克引擎 `heavy_dieselengine_v12` 跳过。

**结果（配 trans_6sp + 0.36 胎）**

| 引擎 | 红线 | 极速 | | 引擎 | 红线 | 极速 |
| --- | --- | --- | --- | --- | --- | --- |
| `carengine_v12` | 7300 → **5156** | 198.2 → **140.0** | | `dieselengine_v8` | 5200 → **3673** | 141.2 → **99.7** |
| `carengine_v8` | 7000 → **4944** | 190.1 → **134.3** | | `dieselengine_v12` | 5300 → **3743** | 143.9 → **101.6** |
| `carengine_v6` | 6200 → **4379** | 168.4 → **118.9** | | `dieselengine_v6` | 5000 → **3531** | 135.8 → **95.9** |
| `carengine_l6` | 6000 → **4238** | 162.9 → **115.1** | | `dieselengine_l6` | 4900 → **3461** | 133.1 → **94.0** |
| `carengine_l4` | 5800 → **4096** | 157.5 → **111.2** | | `dieselengine_l4` | 4800 → **3390** | 130.3 → **92.1** |
| `electricmotor` | 12000 → **8475** | 119.7 → **84.6**（单速箱） | | `heavy_dieselengine_v12` | 4800（不动） | 不动 |

- **倒挡极速**跟着比例下降（V8 30.0 → 21.2 km/h、V12 31.3 → 22.1），这是同一个乘积决定的，没有单独改。
- 柴油 L4/V6/L6 的 `shiftUp` 以前是 4175~4675（功率峰值早于红线）；现在红线本身就低于那里 → 改成
  **在红线换挡**。汽油机仍是"接近红线换挡"。
- `Powertrain.TOP_SPEED_WARN_KMH` **仍是 200**：140 目前只是设计约束，代码没有跟着改。

**顺带修掉**：`m274.json` 的司机座里有**两个 `vision` 块**（重复键，Gson 会静默取后者）→ 删掉前一个。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过（含重复键检查）；`runServer` 正常
（3 bases / 52 attachments）。⚠️ 未做游戏内实测（极速数字是离线用同一套公式算的）。

#### 2026-11-14 修正 — 加载存档时崩溃（`PackManager` 静态缓存的跨线程竞态）

**现象**：加载存档时崩，`Description: Ticking entity`：

```
java.util.ConcurrentModificationException
  at java.util.HashMap.computeIfAbsent(HashMap.java:1229)
  at PackManager.baseModelBonePivots(PackManager.java:2174)
  at PackManager.boneAnchors -> addTopLevelObbs -> PackManager.resolve
  at VehicleWheelEntity.resolveVehicle -> availableSeats -> getControllingPassenger ...
```

**根因**：`BONE_PIVOT_CACHE` 是**静态 `HashMap`**，`resolve()` 在**客户端线程**（渲染/相机/姿态）和**集成服务端线程**
（实体 tick）上都会走。存档刚加载时两边同时第一次解析同一个底盘模型 →
`HashMap.computeIfAbsent` 计算期间另一边插了 key → modCount 变了 → CME。
这不是这次新功能引入的**逻辑**错误，而是**一直存在的线程安全问题**被这次更早/更频繁的 resolve 撞上了
（服务端现在每 tick 都要更新车壳姿态，客户端还多了相机/视角解析）。

**修法**（`PackManager`）
- `BONE_PIVOT_CACHE` → `ConcurrentHashMap`，并改成 **`get` + `putIfAbsent`**（解析期间不持锁，绝不会触发
  CHM 的递归更新保护；两个线程撞同一台新车 → 重复解析一次，无害）；
- `PART_BARREL_OFFSET_CACHE` → `ConcurrentHashMap`（它原来缓存 `null` 表示"已知缺失"，CHM 不接受 null →
  用 `MISSING_BARREL_OFFSET` 哨兵代替）；
- `OBB_JOINT_WARNED` / `ANIMATION_CLIP_WARNED` → `ConcurrentHashMap.newKeySet()`。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 需要在客户端重开存档确认（竞态只有
双线程同时 resolve 才会触发，服务端单跑测不出来）。

#### 2026-11-14 重做 — 腾空翻滚惯性：起跳瞬间按"重心垂线 vs 检测面法线"的夹角给角速度

**用户反馈**：上一版"腾空保留离地角速度"实际没用——空中根本没转，因为我在正常行驶离地时把
`pitchRate/rollRate` 清零了（那是为了治"过坎点头"）。

**新规则（用户定）**：**在腾空的那一瞬间**算
`夹角 = 世界竖直方向 与 当前检测面外法线 的夹角`，用它算角速度与翻滚量；方向取车体自己的倾斜方向，
所以**翘头 → 后空翻、低头 → 前空翻、侧倾 → 横滚**。

- `ω = clamp(夹角 × 4, 0, 180) °/s`，方向 = `(visualPitch, visualRoll)` 按比例分；`|倾斜| < 1°` 不转。
- 只在**正常状态**（没翻）起跳时套用；已经翻了的车保留翻滚那套速率（否则会把物理翻滚替换成这脚"起跳踢"）。
- 空中每 tick 按 ω 匀速积分（`visualPitch/Roll += ω·DT`），落地后照常被地形拟合接管。
- 顺带把"远程副本 10 Hz 更新姿态"的门槛也放开了：腾空时也跑 20 Hz，否则旁观者看到的转速只有一半。

**数值探针（`tools/takeoff_probe.py`，m12 包围盒）**

| 起跳姿态 | 检测面 | 夹角 | ω | 滞空 1.5 s 转 |
| --- | --- | --- | --- | --- |
| 翘头 10° | 底面 | 10° | 40 °/s | 60° |
| 翘头 20° | 底面 | 20° | 80 °/s | 120° |
| **翘头 40°** | 底面 | 40° | **160 °/s** | **240°** |
| 侧倾 40° | 底面 | 40° | 160 °/s | 240° |
| 翘头 80° | 后脸 | 10°（换面后回落） | 40 °/s | 60° |
| 侧倾 90° | 右脸 | 0° | 0 | 0（但那时车已是 ROLL_OVER） |

> 检测面永远是"最朝下的那个面"，所以正常状态下它就是底面 → **夹角 = 车身相对水平的总倾斜**。
> 只有绕过平衡角（m12 侧面 51.3° / 前后 68.2°）才会换面、夹角回落 —— 而那时车已经进 ROLL_OVER。

**已知副作用**：坡上小跳也会翻一点点（20° 坡跳 0.3 s ≈ 多转 24°），落地后被地形拟合拉回。若嫌多，
调小 `TAKEOFF_SPIN_GAIN` 或加一个最小夹角门槛。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-14 调整 — 起跳翻滚角速度减半

**需求（用户）**：值改小到原来的 0.5。

`TAKEOFF_SPIN_GAIN` 4 → **2**、`TAKEOFF_SPIN_MAX` 180 → **90**（两个一起减半，所以每个姿态下的 ω
都正好是原来的一半，响应曲线形状不变）。

| 起跳姿态 | 旧 ω | 新 ω | 旧 1.5 s 转 | 新 1.5 s 转 |
| --- | --- | --- | --- | --- |
| 翘头 20° | 80 °/s | **40 °/s** | 120° | **60°** |
| 翘头 40° | 160 °/s | **80 °/s** | 240° | **120°** |
| 翘头 60°（已到上限） | 180 °/s | **90 °/s** | 270° | **135°** |

**验证**：`./gradlew build` BUILD SUCCESSFUL。⚠️ 未做游戏内验证。

#### 2026-11-14 新增 — 落地瞬间拉回姿态 + 回弹

**需求（用户）**：落地后如果不在翻滚状态，姿态应该**瞬间**被拉回而不是缓慢回正，并且瞬间拉回要带**回弹动画**。

**做法（`VehicleWheelEntity`）**
- 新增 `justLanded`（上一 tick 在空中、这一 tick 落地的第一帧）。落地且 `rollMode == ROLL_NORMAL` 时：
  **跳过 `TILT_RATE` 的 6°/tick 跟随**，`visualPitch/Roll` 直接等于拟合目标 → 一帧到位。
- 被跳过的那段修正量变成**回弹**：新增 `bouncePitch/Roll` 偏移量，`BOUNCE_TICKS = 10`（0.5 s）的阻尼正弦
  `sin(2πt)·(1−t)`，幅度 = `修正量 × BOUNCE_GAIN(0.35)`、上限 `BOUNCE_MAX(8°)`；修正量小于
  `BOUNCE_MIN(1.5°)`（路沿小跳）不触发。先朝落地时的方向过冲 → 反向 → 归零。
- 回弹**只加在 `getPitch/getRoll` 上**（渲染器、座位、相机锚点、OBB 都读这个），不写回拟合状态，
  所以不会和地形拟合互相打架；`updateObbState` 也从读裸字段改成读 `getPitch(1)/getRoll(1)`，让判定箱跟着弹。
- 落地瞬间把 `pitchRate/rollRate` 清零：否则那一帧巨大的"快照步长"会变成角速度，车一弹起来就被
  起跳翻滚逻辑放大成后空翻。
- 翻车状态落地**不**快照（继续走翻滚逻辑慢慢躺平），符合"不在翻滚状态才瞬间拉回"。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-14 调整 — 落地改回"快速"而不是"瞬间"

**用户反馈**：瞬间回正有点快了，改为快速回正。

新增 `LANDING_TICKS = 4`（0.2 s）：落地那一帧起，用 smoothstep 从**落地时的姿态**过渡到（每 tick 重算的）
地形拟合目标，4 tick 完成；不再一帧瞬移，也不再用 6°/tick 的慢跟随（那是给地面微调用的，150° 要 1.5 s）。
回弹（`BOUNCE_*`）保持不变，恢复期 4 tick 内角速度保持 0。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证（0.2 s 太慢/太快就调
`LANDING_TICKS`）。

#### 2026-11-14 调整 — 踢人改判"慢 1 秒"；翻车加摩擦力翻滚

**需求（用户）**：① 踢人从"触地计时 1 秒"改成"速度小于 20 km/h 持续 1 秒"，**不论是否触地**，空中要把
下落速度算进去；② 翻车状态下车壳**触地时朝速度方向旋转**（模拟摩擦力）。

**① 踢人（`updateRollTimers`）**
- 判据改为 `hypot(speed, fallSpeed) < ROLL_EJECT_UNDER_KMH(20) / 3.6`，累计 `ROLL_EJECT_TICKS = 20`（1 s）；
  超过 20 km/h 计时清零。不再需要 `hullOnGround()`（那个方法已经删掉）。
- 效果：还在滑/还在滚的车不踢人；空中坠落时下落速度也算，掉得越久越不会踢；静止躺平 1 秒后弹人。

**② 摩擦力翻滚（`updateVisualTilt` 接地分支）**
- `rollMode == ROLL_OVER` 且 `speed >= ROLL_TUMBLE_MIN_SPEED(1 m/s)` 时，**用它替代地形拟合的跟随**：
  `ω = min(120°/s, v / r)`，`r` = 接触棱到重心的距离（`hypot(|along|·halfZ + |side|·halfX, cgY)`），
  按车身前后/左右轴分解速度方向 → **往前跑就车头往下压、往右跑就右侧往下压**（接触棱咬地、箱子朝行进
  方向倒）。慢下来后拟合接回来躺平。
- 连带守卫：翻滚时检测面会转到"底面朝下"的姿势，状态机加了"**还在跑就不退出翻车**"，否则每转一圈会
  "恢复"多次、把控制和翻滚都切断。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-14 修正 — 翻滚一整圈后"正好回正"视角错位

**用户反馈**：翻滚一圈后如果载具正好回正，视角错位。

**根因**：姿态角是**不折返**的。滚了一整圈（roll ≈ 360°）再回到"车是正的"状态后，状态里存的仍是 360°。
模型/座位/OBB 都是周期量（360 ≡ 0）所以看不出来，但**相机倾斜不是**——它按 `FP 0.5` / `TP 0.25`
缩放角度，360° × 0.5 = **180° 的画面滚转**，视角直接翻过来，而且就一直翻着（拟合在 360 附近稳定，
不会自己回到 0）。同理 `getWheelTerrainLift` 的 `visualPitch - terrainPitch` 残差也会变成 350 之类的疯值。

**修法**
1. `normaliseAttitude()`：翻车状态重新回到 `NORMAL` 后，把 `pitch/roll` 折进 (-180, 180]；`prev` 一起折，
   这样渲染插值不会扫一整圈（两个值只差一 tick 的步长）。
2. `getCameraPitch/getCameraRoll` 再包一层 `Mth.wrapDegrees` 兜底（覆盖过渡那一帧）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-14 调整 — 摩擦翻滚速度减半；翻车状态禁止爬坡

**需求（用户）**：① 翻滚载具模拟摩擦力的旋转速度改为原本的 0.5；② 翻滚状态下不应该爬坡。

**① 摩擦翻滚减半**
- 几何值 `ω = v / r` 再乘 `ROLL_TUMBLE_GAIN = 0.5`，封顶 `ROLL_TUMBLE_MAX_RATE` 120 → **60 °/s**。
  两个一起减半，所以任何车速下的转速都正好是原来的一半。

**② 翻车不爬坡**
- `maxUpStep()` 在 `rollMode != NORMAL` 时返回 **0**：翻着的车壳没有轮子，`Entity.collide` 的自动抬阶
  不再把它一级一级抬上路沿/斜坡（摩擦翻滚的"钉接触棱"也走同一个 `move`，所以同样受益）。
- 连带 `airborneClimbLift` 的 `maxUpStep() > 0` 守卫在翻车时失效，空中也不会再"找台阶上"。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-14 调整 — 摩擦翻滚按"边的力臂 / 重心高度"衰减（长边/低重心翻不动）

**需求（用户）**：模拟摩擦力的翻滚力度要跟着对应边长度与重心高度变化；边足够长 / 重心足够低时那个方向
应该**翻不动**。

**做法**：每个轴一个系数
```
strength = clamp(1 − halfExtent / (cgHeight × ROLL_TUMBLE_LIMIT), 0, 1)
step_pitch = −along × ω × DT × strength(halfZ)
step_roll  = +side  × ω × DT × strength(halfX)
```
`halfExtent` 是从接触棱到重心投影的力臂（横向 `halfX`、纵向 `halfZ`），`ROLL_TUMBLE_LIMIT = 3.0`。
物理直觉就是"摩擦在接地处产生的翻倒力矩（∝ 重心高度）打不过重力回正力矩（∝ 力臂）时箱子根本不翻"。

**实测系数（8 m/s 时的等效角速度）**

| 底盘 | 横向 strength → °/s | 纵向 strength → °/s |
| --- | --- | --- |
| m12（halfX 1.345 / halfZ 2.315 / cg 1.0） | 0.55 → 33 | 0.23 → 14 |
| m274（0.935 / 1.275 / cg 0.5） | 0.38 → 23 | 0.15 → 9.0 |
| m808 坦克（3.0 / 4.0 / cg 1.0） | **0 → 0** | **0 → 0** |

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证（嫌 m12 翻太慢就把
`ROLL_TUMBLE_LIMIT` 调大，比如 4 → 横向 0.66 / 纵向 0.42）。

#### 2026-11-14 调整 — 踢人计时改为"贴地 + 10 km/h"

**需求（用户）**：计时器在空中不计时；速度阈值改成 10 km/h。

- 新增 `hullSupported`（`updateVisualTilt` 每 tick 算出来的"车壳下面有地"，= `onGround() || 有顶点贴地`），
  `updateRollTimers` 用它判断是否贴地——**空中计时暂停**（既不累加也不清零）。
- `ROLL_EJECT_UNDER_KMH` 20 → **10**；超过阈值仍然清零重算。
- 净效果：滑行/翻滚中不踢人；掉下悬崖在空中不倒数（落地后才开始）；贴地且 ≤10 km/h 满 1 秒弹人。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-14 调整 — 摩擦翻滚更容易发生（几何系数改成吃满型曲线）

**用户反馈**：翻滚时模拟摩擦力那部分让车更容易翻滚些，而不是现在几乎只剩滑动。

**原因**：上一版的 `strength = clamp(1 − halfExtent / (cgHeight × 3), 0, 1)` 太狠 —— m12 横向只有 0.55、
纵向 0.23，看起来基本就是滑。

**改法**：换成
```
strength = clamp(cgHeight × ROLL_TUMBLE_GRIP(4) / halfExtent − 1, 0, 1)
```
力臂小于 **2 倍重心高度**时系数吃满 1（正常车体都是全力翻滚），到 **4 倍**才归 0（那个方向彻底翻不动）。
`ROLL_TUMBLE_LIMIT = 3.0` 删掉，换成 `ROLL_TUMBLE_GRIP = 4.0`。

| 底盘 | 旧 横向/纵向 | 新 横向/纵向 | 新等效角速度（8 m/s） |
| --- | --- | --- | --- |
| m12 | 0.55 / 0.23 | **1.00 / 0.73** | 60 / 44 °/s |
| m274 | 0.38 / 0.15 | **1.00 / 0.57** | 60 / 34 °/s |
| m808 坦克 | 0 / 0 | **0.33 / 0** | 20 / 0 °/s |

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-14 移除 — 摩擦翻滚的"按边长度 / 重心高度衰减"

**需求（用户）**：删掉"模拟摩擦力的翻滚力度跟着对应边长度与重心高度变化：当一个边足够长/重心足够低时
向那个方向应该翻不动"这个功能。

- `VehicleWheelEntity`：删掉 `tumbleStrength()` 与 `ROLL_TUMBLE_GRIP`，摩擦翻滚的 `stepP/stepR` 不再乘
  每轴的 strength，回到 `−along × ω × DT` / `+side × ω × DT`。
- 保留的是最初的滚动约束本身：`ω = min(60°/s, 0.5 × v / r)`，`r` 仍然是"接触棱到重心"的距离——
  所以尺寸还会通过 `r` 影响转速，但**没有"翻不动"的判定**了（坦克现在也会翻滚）。
- 文档 `m12-animation.md` §4.2 / 参数表同步（参数表删掉 `ROLL_TUMBLE_GRIP` 行）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-14 调整 — 踢人计时的速度阈值 10 → 3 km/h

`ROLL_EJECT_UNDER_KMH` 10 → **3**（贴地 + `hypot(水平速度, 下落速度) < 3 km/h` 满 1 秒才弹人；空中仍不计时）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。

#### 2026-11-15 修正 — 跳峡谷被踢下车；高速爬坡被判成撞墙

用户反馈（含现场描述）：① "开车越过一个峡谷，车没翻，越过峡谷后把我踢下车，下车后车才是翻的样子"；
② "高速下明明能攀爬的坡还是会触发碰撞"（火花 + 撞击声 + 掉血）。

**① 跳峡谷 → 前空翻 → 踢人（根因找到了）**
开下悬崖/峡谷时，前两个探点下面是空的 → 按 `ROLL_DEEP_DROP` 规则姿态被拽成**低头**（每 tick 最多 6°，
峡谷边缘挂 2~4 tick 就是 −12~−24°）。而上一版的"起跳翻滚"把这段低头按 `夹角 × 2` 放大成角速度：
−24° → −48°/s，滞空 1.5 s 再转 −72°，落地已经 −96° → **砸在车顶上** → 进翻车状态 → 1 秒后踢人。
玩家没察觉是因为**翻车状态相机不跟着倾斜**，所以是"下车后才发现车是翻的"。

修法：起跳翻滚只认"**从地面上起跳**"——起跳前那一 tick 四个激活探点都要有地面（新字段
`allProbesSupported`，地面比车体基准低不超过 `ROLL_LAUNCH_DROP = 2` 格）。探点下面是空的/深谷 → 不给角速度，
车保持离地姿态飞出去（−24° 落地，快恢复拉回，不翻）。坡/土包/路沿这种真正的起跳仍然照旧给翻滚。

**② 高速爬坡被当成撞墙**
两个叠加原因：
1. 一 tick 的位移随速度增长（140 km/h = **1.95 格/tick**），而原版 `Entity.collide` 的自动踏步只搜
   `maxUpStep` **一次**：一趟 1.9 格的位移爬陡坡需要一次抬升 1.9 格，低速明明能爬的坡在高速就踏步失败 →
   真的被挡停。修法：**分步移动**（`MOVE_SUBSTEP = 0.5` 格/段，逐段 `move()`），每段抬升需求
   ≤ 0.5×tan(坡度)，爬坡能力与速度无关；顺带消掉高速隧穿。
2. `impactSpeed = 位移丢失量 / DT`：爬坡被踏步吃掉一点点位移，在高速下 0.2 格/tick 就是 **4 m/s**
   （= 伤害阈值）→ 火花 + 掉血。修法：撞击（火花/声音/掉血/crash 音效）要求丢失量
   ≥ `COLLISION_HARD_BLOCK = 50%`；天花板撞击不受限。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-15 修正 — 起跳翻滚改回"用骑在地面时的姿态"，空中旋转恢复

**用户反馈**：载具空中根据角度旋转没了。

**原因**：上一版为了让"跳峡谷不翻车"，把起跳翻滚**整条**用 `allProbesSupported` 门控掉了 —— 而跨越边缘时
前两个探点常常已经不满足"2 格内有地面"，于是几乎所有起跳都被判成"掉下去"，角速度恒为 0。

**改法**：不加门控，改**取姿态的时刻**。
- 新增 `launchPitch/launchRoll`：每 tick 在"四个激活探点都在自己地面附近"（`allProbesSupported`）时记录当前
  姿态，也就是**还骑在地面上那一刻**的车身姿态。
- `applyTakeoffSpin` 用 `launchPitch/launchRoll` 算夹角与方向，而不是离地那一帧的 `visualPitch/Roll`。
- 效果：从坡/土包起跳 → 上沿那一刻本来翘头 → **后空翻照旧**；开下峡谷 → 上沿那一刻是平的，之后那段低头
  是"没有地面"规则拽出来的、不算特技 → **不给角速度**，不会前空翻砸车顶。
- 只有从来没骑过地面（空中生成）才真的不给翻滚。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-15 修正 — 翻滚回正后"前后颠倒"（yaw-flip 姿态）

**用户反馈**：载具在翻滚一圈后回正还是会出现视角错位，前后颠倒。

**根因（数值验证过）**：`(pitch 180°, roll 180°)` 的模型旋转是 `X(180)·Z(180)`，算出来是
**绕竖直轴转 180°**：

```
p=180 r=180 → up=(0, 1, 0)   fwd=(0, 0, -1)   right=(-1, 0, 0)
p=  0 r=  0 → up=(0, 1, 0)   fwd=(0, 0,  1)   right=( 1, 0, 0)
```

底面仍然朝下 → 检测面 = 底面 → 状态机认为"已回正"（`rollMode = NORMAL`），但整个车壳**朝向反了**，
而相机 pitch 也是 180°（`wrapDegrees(180) = -180`）→ 视角朝后看 = "前后颠倒"。
这个姿态**不是** (0,0) 的另一种写法（`X(180)Z(180)` 只能表示成 180° 偏航），所以上次的取模（wrap 到
±180）永远修不掉它，而且地形拟合只比较顶点**高度**，在这种姿态下高度和 (0,0) 完全一样 → 是个又平又稳的
极小值，车会**永久**保持朝后。

**修法**（`normaliseAttitude`）
- 保留原来的取模；
- 新增：在 `rollMode == NORMAL` 且 **`|pitch| > 90 && |roll| > 90`** 时，两个角**各折 180°**
  → 折成朝前的等价姿态。车壳的**倾斜量不变**（up 向量基本不动），只把朝向扳回来。
- `prevVisual*` 和 `landingFrom*` 同步平移同样的量，所以那一帧读起来是"转 180°"而不是"扫一圈"。
- 只在 NORMAL 时折：侧躺/倒扣时同样的角度是另一种姿态（而且那时 `rollMode` 也不是 NORMAL）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-15 修正 — 起跳翻滚恢复（改用"修源头"而不是"关功能"）

**用户反馈**：载具在空中根据角度旋转还是没生效。

**原因**：上次为了治"跳峡谷前空翻"，我把起跳翻滚**整条**门控掉了（要求起跳前四个探点都有地面），
实际上跨边缘时前两个探点常常已经悬空 → `allProbesSupported` 为假 → 角速度恒为 0。

**改法：把源头修掉，功能原样恢复。**
- `applyTakeoffSpin` 恢复成用户最初要的语义：**用离地那一帧的姿态**（`visualPitch/Roll`）算夹角与方向，
  删掉 `launchPitch/launchRoll` 与那条门控。
- 真正的源头是"车挂着悬崖时姿态被拽得太快"：悬空探点的目标在 `ROLL_DEEP_DROP = 24` 格以下，
  而追随上限是 `ROLL_MAX_STEP = 6°/tick` → 开下峡谷前 2~4 tick 就低头 12~24°，再被 ×2 放大成前空翻。
  现在新增 `ROLL_HANG_STEP = 2°/tick`：**正常状态**下只要有一个激活探点悬空（`allProbesSupported` 为假），
  姿态追随上限降到 2°/tick。于是开下峡谷只会低头 4~6° → 翻滚角速度约 10°/s → 落地 −20° 左右，不翻；
  坡/土包起跳时四个探点都在地面，仍旧 6°/tick 的全速追随 → **翘头照旧后空翻**。
- 只对**正常状态**生效：已经翻了的车需要 6°/tick 才能滚过去。

**验证**：`./gradlew build` BUILD SUCCESSFUL；126 个包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-16 新增 — 座位的玩家动画（PlayerAnimator）

**需求（用户）**：落实 `"animation"` 字段：`file` / `get in` / `get out`（播完才下车）/ `get in face` /
`get out face`（以车头为前方的朝向）/ `idle` / `left`（持续左转播到末帧停住、松开倒放）/ `right`，
全部用 PlayerAnimator 实现。字段已经写在 m12 的座位数据里。

**依赖**：`libs/player-animation-lib-forge-2.0.4+1.21.1.jar`（NeoForge 构建、`[1.21,1.21.2)`），
`build.gradle` 用 `implementation files(...)`（版本号进 `gradle.properties`），`neoforge.mods.toml` 加
`playeranimator` required/AFTER；dev 运行把同一个 jar 放进 `run/mods/`。`runServer` 已验证：
mod 列表里出现 `Player Animator 2.0.4+1.21.1 (playeranimator)`，包正常加载。

**数据层**
- 新 `pack/model/PlayerAnimationDef`（record），`SeatDef` 追加 `animation` 分量；
  `PackManager.parseSeatAnimation` 解析，`file` 必须是 ResourceLocation、`face` 必须是
  front/back/left/right，违规报 packIssue 并丢弃该项（不废整个底盘）。
- `PackManager.readAsset(rl)` 公开读包资产（动画 JSON 用同一套磁盘/内置查找）。
- `VehicleWheelEntity.seatOf(rider)` 公开座位查询（客户端动画层用）。

**客户端 `entity/client/RiderAnimations`**
- 给每个玩家注册一条 PlayerAnimator 动画层（`PlayerAnimationFactory.ANIMATION_DATA_FACTORY`）。
- clip 来源：`file` 指向的包 JSON，按动画名建索引（GeckoLib `animations` / Emotecraft `emote` 两种都认，
  每个文件只解析一次）。
- 状态机（优先级）：`get out` > `get in` > 转向 > `idle`。
  - `get in`：检测到骑上/换到该座位时播一次。
  - `get out`：长按 J 完成时**先不发**下车包，改播 clip；clip 结束（或 10 s 兜底）时由动画层发
    `DismountVehiclePayload`，所以"动画播完才下车"。
  - `left`/`right`：按 `player.xxa`（>0 = 左）逐帧拖动，末帧定格，松开倒放，回到 0 再回 idle。
  - `idle`：播完自动重播（不依赖 clip 自身的 loop 标记）。
- `get in/out face`：每 tick 把玩家身体 yaw 锁到 `车体 yaw + 0/180/-90/+90`（`yRotO` 让渲染平滑转过去）。
- 只有本人能看到 idle/转向（clip 选择是本地状态，不上行同步）；`get in/out` 每个客户端各自检测，所有人可见。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 检查通过；`runServer` 正常（PlayerAnimator 已加载）。
⚠️ 未做游戏内验证（动画资源本身还需要作者提供）。

#### 2026-11-16 修正 — 玩家动画"没生效"的两个真实原因

**日志证据**（用户客户端 `run/logs/latest.log`）：
```
Player animation clip 'drive_sit_lide' not found in default_vehicle:animations/player.animation.json - that animation is skipped
```
- 文件**读取成功**（没有 "Failed to read"）；
- `get_in` / `get_out` **没有**报缺 → 说明它们确实被播放了；
- 只有 `idle` 的名字对不上。

**原因 1（关键）：骨骼名不匹配。** 文件里是 Blockbench 的人类可读名：
`"Left Leg"`、`"Right Arm"`、`"Head"`、`"Body"`、`"Right Leg"`…… 而 PlayerAnimator 只认自己的部位名
（`head` / `body` / `rightArm` / `leftArm` / `rightLeg` / `leftLeg` / `*Item`），它把骨骼名按
`snake2Camel`（只处理下划线）转换 —— `"Right Arm"` 带着空格和首字母大写，查不到 → **动画被"播放"但一根骨骼都不动**。

修法：读文件时先把骨骼名规范化（`Right Arm` / `RightArm` / `right_arm` / `right arm` 全部 → `right_arm`
→ 库转成 `rightArm`）。躯干额外同时喂 `body` 和 `torso`（关键帧数据用 `body`、模型侧查 `torso`）。

**原因 2：数据里 idle 的 clip 名有拼写错误。** 文件里的名字是
`drive_sit_idle` / `passanger_standgun_idle`（用户资产里 `passanger` 少个 e），m12.json 写的是
`drive_sit_lide` / `passenger_standgun_lide`。已把 m12.json 改成与资产一致（`drive_sit_idle`、
`passanger_standgun_idle`）。

**附带**：缺 clip 的警告改成"每个 file|clip 只报一次"并列出文件里已知的 clip 名（原来每 tick 刷屏）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。⚠️ 未做游戏内验证。

#### 2026-11-16 排查 — 坐在座位上时玩家模型上下抽搐

**症状（用户）**：第三人称下，坐在座位上时**玩家模型上下抽搐**，频率很快（每秒十几次 = 每 tick）。

**判断**：PlayerAnimator 在 `PlayerRendererMixin.applyBodyTransforms` 里把**整个玩家模型**按动画的 `body`
位移量平移（`y + 0.7`，约 0.69 格）。"坐着"的姿势几乎全部来自这个平移，所以模型上下 0.7 格地抖 =
**动画在"生效 / 不生效"之间每 tick 翻转**（层里的动画被清掉/重设，或 `isActive()` 抖动）。

**顺手修掉一个确定存在的 bug**：转向动画的倒放**从来没执行过** —— 松开 A/D 后 `name` 变成 null，
`steerClip` 为 null，倒放的 `-1` 分支永远进不去。现在记住"最后按下的方向"，松开后继续用那条 clip 往回倒。
同时把"按住时每 tick 都重设动画"改成"**只有 scrub 到的帧真的变了才重设**"，减少不必要的 churn。

**加了诊断日志**（每次状态**变化**打一行，不是每 tick）：
```
[rider-anim] <玩家> mode=<0..4> clip=<名字> layer=<层里实际的 clip> active=<true/false> tick=<n>
```
如果抽搐是"每 tick 翻转"，日志会立刻出现两行交替刷屏；如果是别的原因，日志会显示状态平稳 —— 两种情况都能定位。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。⚠️ 待用户复现并回传日志。

#### 2026-11-16 修复 — "坐姿上下抽搐"：静态循环 clip 是 0 时长动画

**线索（用户）**：只有**驾驶座**抽搐；中途换到别的座位就没有。

**根因**：`drive_sit_idle` 这类坐姿动画在 JSON 里是**纯静态值 + 没有 `animation_length`**：
```json
"drive_sit_idle": { "loop": true, "bones": { "Body": { "rotation": [-5,0,0], "position": [0,-11.06813,0.56042] }, ... } }
```
解析出来就是 **0 tick 的动画**。库对循环动画的处理是"到末帧就绕回起始帧"，而末帧 = 起始帧 = tick 0，
于是**每一 tick 都算一次"循环开始"**，库在循环开始时的那一步（从静息姿势重新缓入）就每 tick 重放一遍 ——
而"坐着"这个姿势几乎全部来自 `body` 的位移平移（-11 像素 ≈ 0.69 格），所以模型在"坐着"和"站着"之间以
20 Hz 翻转 = **上下抽搐**。

**为什么只有驾驶座**：`drive_sit_idle` 只有驾驶座声明了 `"idle"`；其余座位（除炮手座）坐着时**不播任何动画**，
没有循环自然不抽。炮手座的 `passanger_standgun_idle` 同样是静态无时长，属于同一个坑，这次一起修了。

**修法（代码里做，不动用户的资产）**：读 GeckoLib 文件时给每个 clip 补齐"时长 + 两端关键帧"：
- 静态数组（`[x,y,z]`）→ `{"0.0": v, "<length>": v}`；
- 没有 `animation_length` 的 clip 补上 `animation_length = 1.0`。
于是静态姿势变成"1 秒的正常保持"，循环一秒一次而不是每 tick 一次。已经数值验证过转换结果
（`drive_sit_idle` 变成 `len=1.0`、`Body.position` 两端都是 `[0,-11.06813,0.56042]`）。

**同时**：删掉上一轮加的 `[rider-anim]` / `[rider-pos]` 诊断日志（排查用，已无用）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 修复 — "玩家直接沉地下去了"：GeckoLib 的 per-bone position 被误读

**线索（用户）**：不是抽，是玩家**直接沉到地下**；只有驾驶座。

**方法**：写了个 JVM 探针，直接调本库的 `GeckoLibSerializer.deserialize` + `KeyframeAnimationPlayer`
打印解析结果（`%TEMP%\panim\Probe*.java`，用 libs 里的 jar + gson + 合并 MC jar 当 classpath）：

```
输入 position = [0, 16, 0]
  body      → (0, 1.0, 0)             ← ÷16，单位是"格"，整模型平移
  head      → (0, -16, 0)             ← 取反，仍是"像素"
  left_leg  → (1.9, -4, 0.1)          ← pivot − value，仍是"像素"
  未知骨骼名 → (0,0,0)                ← 静默丢弃（这也再次证明骨骼名必须规范化）
```

GeckoLib 的骨骼是**绝对位置**，库按 `pivot − value` 反算；而**原版玩家**的 pivot 很大（头 y=24、手臂 x=±5/y=2、
腿 x=±1.9/y=12），于是作者写的 `[0,-8.36,-5.34]` 这种偏移被放大成 **1~1.3 格的位移**，腿脚被拽到车底以下 ——
就是"沉地下去了"。`body` 是唯一走 ÷16 的通道（整模型平移），所以它的 -11 像素 = -0.69 格是**作者想要的下沉量**。

**修法**：加载 GeckoLib clip 时**保留 `body.position`**，其余骨骼的 `position` 全部删除，四肢只用 rotation
摆姿势（文件里每个部位本来都有 rotation）。同时保留上一轮的"静态 clip 补时长"（治抽搐）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 回滚 — 不要删 per-bone position（会头身分离）

**用户反馈**：上一轮"只保留 body.position、删掉其它骨骼 position"的更改变得更诡异 —— **头身分离**。已**回滚**。

**原因**：原版玩家模型是**扁平**的（所有部位直接挂在 root 下，没有父子继承）。"坐着"这个姿势是靠
**每根骨骼各自的 position 一起下沉**实现的；只留 body 的位移时，躯干相对头/手/腿往下走 → 头身分离。
保留 position 时各部位同步下沉，所以"整体沉下去"而不是"分离"。

探针实测（同一库版本）：
```
输入 position=[0,0,0] → 库使用的 pivot：head(0,0,0) body(0,0,0)
                        leftArm(5,2,0) rightArm(-5,2,0) leftLeg(1.9,12,0.1) rightLeg(-1.9,12,0.1)
静态数组    → 传出 pivot − value（像素）
关键帧对象  → 传出 value 原样（像素）
body        → value/16（格，整模型平移）
```
所以"静态值补成关键帧"那一步（治抽搐用的）同时让每根骨骼的偏移变成**原样传递** = 作者在 Blockbench 摆的姿势。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 修复 — 转向动画播完不保住最后一帧

**用户反馈**：打方向的动画播到最后没有停在最后一帧，而是直接回到原版姿势。

**原因**：库的 `KeyframeAnimationPlayer.tick()` 在 `currentTick > stopTick` 时会 **`stop()` 自己**
（`isActive()` 变 false），层随即不再提供姿势 → 模型回到原版。我上一版为了减少 churn，只在
"scrub 到的帧变了"时才重设动画，于是**停在最后一帧时不再重设**，几 tick 后那条 clip 就被库退租了。

**修法**：转向动画**每 tick 都重设**（`play(player, clip, round(steer))`），保持"活着"并钉在 scrub 位置；
夹取上限改成 clip 的最后一个作者关键帧 `endTick`（而不是库内部的 `stopTick = endTick + 3`）。
重设的是同一帧，所以不会有视觉跳变。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 修复 — 转向动画"过程没了 + 持续时轻微上下抖"（改成"只上一次动画，永不退租"）

**用户反馈**：打方向的过程看不到（直接到位），并且按住时玩家小幅上下抖。

**原因**：上一版为了保住最后一帧，改成**每 tick 重设一次** `KeyframeAnimationPlayer`。重设会新建一个
player（`tickDelta` 归零），于是每 tick 的姿势都在"当前帧 → 下一帧"之间被重置 —— 就是那点小抖动；
而抖动盖过了本来 1 帧/tick 的推进，看起来就像"没有过程"。

**改法**：转向动画**只在按下瞬间上一次**，之后交给库自己推进：
- 给左/右 clip 生成一个"**永不退租**"的副本：`AnimationBuilder.stopTick = 1_000_000`（库在
  `currentTick > stopTick` 时会 `stop()` 自己、姿势随即掉回原版 —— 这正是"到末帧就弹回去"的原因）。
  副本在越过最后一个作者关键帧后，姿势自然是最后一帧（库对超出范围的状态取末端值）。
- 按住期间**完全不写层**，只把 `track.steer` 同步成层里实际的 tick（供松开时倒放用）。
- 松开后：库不能倒放，所以倒放仍然是"每 tick 重设到递减的帧"，但用的是同一个变体副本，所以快速
  再按下能接着走而不是从头开始。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 新增 — `animation.lock body`（躯干转动 ±30°）

**需求（用户）**：落实 `"lock body"`，为真时玩家身体只能向左/右各转 30°。

数据里这个键写在座位的 `"animation"` 对象里（m12 的驾驶座和炮手座已经是 `true`）。

- `PlayerAnimationDef` 追加 `boolean lockBody` + 常量 `BODY_LOCK_DEG = 30`；
  `PackManager.parseSeatAnimation` 解析 `"lock body"`，并且**即使没有 `file` 也保留它**
  （所以"只锁身体、不播动画"的座位也合法，不会报 issue）。
- 客户端 `RiderAnimations.clampBodyYaw`：把骑手的 **`yBodyRot`**（躯干）夹到 `车体 yaw ± 30°`，
  `yBodyRotO` 同步夹住（否则快速转头会有一帧甩过限位）。**头/视线不受影响**（MC 的头 yaw = 视线 − 躯干）。
- 对**每一个骑手**应用（不是只对本地玩家）：每个客户端自己算 body yaw，只夹本地玩家的话别人看还是没锁。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 修复 — 转向"过程缺失"的真凶：永不退租副本破坏了插值

**证据（JVM 探针，同一个库版本、同一份资产）**：

```
原版 clip 按 tick 采样 rightArm：
  startTick= 0 → x=-1.3090   4 → x=-1.6494   8 → x=-1.9899   10 → x=-2.1601   ← 平滑插值 ✓
stopTick=1_000_000 的副本：
  tick 0..7 → x=-1.3090 恒定                                          ← 插值失效 ✗
```

所以上一版"生成永不退租副本、只上一次"的做法，等于把动画变成了**定格在第一帧** —— 这就是"过程没了"。

**修法（回到逐帧 scrub，并保住末帧）**
- 删掉副本与 `layerTick` 同步；转向恢复成"每 tick 推进 1，帧变了才重设"。
- **末帧额外每 tick 重设一次**（`tick >= length`）：库在 `currentTick > stopTick` 时会自己 `stop()`、姿势掉回原版；
  每一 tick 重新喂一个"活着的" player 就能定住。末帧前后两帧的姿势相同，所以这点重设看不出抖动。

**`get in face` / `get out face` 的偏差**
`lock body` 每 tick 把躯干夹在车头 ±30°，而上下车动画要求的朝向可能是 `right`/`left`（±90°）——
两者互相打架，所以看到的方向不是设定的那个。现在 **get-in / get-out 期间跳过 `lock body`**，让 face 生效。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 修复 — 下车视角不平滑 + 下车动画结束后"又回到车上"一帧

**用户反馈**：① 下车的视角平滑出问题；② 下车动画播完后会有一帧看到玩家又坐回车上。

**② 原因**：下车是"客户端播完 get_out → 发 `DismountVehiclePayload` → 服务端真正下车"，中间有**一个来回的延迟**。
动画一播完我就把层清掉（回到原版姿势），玩家却还在座位上 —— 于是那几帧看到"人站在座位上/又坐回去了"。
**修法**：`get_out` 播完后**保留在最后一帧**（`play(player, out, out.endTick)`，每 tick 重设以保住 live），
直到玩家真的离开（`getVehicle()` 不再是我们这辆车时由清理分支收尾）。`beginGetOut` 里重置 `outSent`。

**① 原因**：`get in face` / `get out face` 之前用 `player.setYRot(...)` 实现 —— 而**玩家的 yaw 就是相机的 yaw**，
于是动画期间（尤其下车时）视角被硬拧，`vision` 的平滑过渡自然就乱了。
**修法**：face 改成只写 **`yBodyRot`（躯干）**，完全不碰视线的 yaw；相机和平滑过渡不再被打断。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 修复 — 转向"定住末帧"改用派生静态循环 clip（抖动根除）

**用户反馈**：按住方向时的小幅抖动又回来了。

**原因**：上一版为了定住末帧，在 `tick >= length` 时**每 tick 重设** `KeyframeAnimationPlayer`。重设会让
`tickDelta` 归零，于是每 tick 的姿势都在"末帧 → 下一帧"之间重置 = 1 帧锯齿 = 抖动。

**三条路的实测结论**
| 方案 | 结果 |
| --- | --- |
| 每 tick 重设同一帧 | 保住了末帧，但姿势 1 帧锯齿 → **抖** ✗ |
| 生成 `stopTick=1_000_000` 的永不退租副本 | 探针实测：整个 clip **插值失效**，定格在第一帧 → 过程消失 ✗ |
| **派生"末姿势"静态循环 clip** | ✓ 采用 |

**修法**：加载 GeckoLib 文件时，给每个 clip 额外生成 `<名字>__hold`：
- 取每根骨骼每个通道（rotation/position/scale）**最后一个关键帧的值**，写成静态值；
- `"loop": true` + `animation_length: 1.0`。
静态循环 clip 正是座位 `idle` 用的那套（不会退租、也不需要每 tick 重设）。按住方向键放到最后一帧时切到这个
hold clip，姿势完全静止；松开后切回原 clip 从末帧开始倒放。

**探针验证（末帧与 hold 逐部位对比，完全一致）**
```
rightArm  steerLast=(-2.160,-0.214,0.944)  hold=(-2.160,-0.214,0.944)
leftArm   steerLast=(-0.992,-0.146,0.859)  hold=(-0.992,-0.146,0.859)
body      steerLast=( 0.087, 0.000,0.000)  hold=( 0.087, 0.000,0.000)
rightLeg  steerLast=(-0.654, 0.000,0.000)  hold=(-0.654, 0.000,0.000)
hold: end=19 infinite=true
```

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 新增 — 左转 ↔ 右转之间加过渡（交叉淡化）

**需求（用户）**：从向左打方向切到向右打方向应该有过渡，而不是直接切换。

**原因**：`left` / `right` 是两个不同的 clip（姿势不同），切换时只是 `setAnimation` 换了一个，所以是硬切。

**修法**：方向变化（含第一次按下）时用库的**淡化修饰器**交叉过渡：
```java
layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_TICKS = 3, Ease.INOUTSINE), next);
```
它会以"当前层上的姿势"为起点，在 3 tick 内混到新 clip 的第 0 帧，所以左转姿势会**平滑**变到右转姿势。

配套：
- 按住期间不再逐帧 scrub，而是"上一次 + 让库自己推进"（探针已验证库对正常 clip 的插值是好的），
  每 tick 只把 `track.steer` 同步成层里的实际 tick —— 零逐帧写入，零锯齿。
- 到末帧切到派生的静态循环 `__hold` clip（上一轮加的），完全静止。
- 松开仍逐帧倒放（库不支持倒放）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 修复 — 下车动画结束后"被拉回车上 1 帧"：库的"回原点尾巴"

**用户反馈**：下车动画播完后玩家被拉回车上 1 帧，动画与下车时机没对齐。

**探针证据**（同一个 `get_out`，按 tick 采样 body 位置）：
```
tick= 6  body.pos=(0.000, 0.228,-0.370)
tick= 8  body.pos=(0.000, 0.180,-0.485)   ← endTick = 最后一个作者关键帧
tick= 9  body.pos=(0.000, 0.120,-0.324)
tick=10  body.pos=(0.000, 0.060,-0.162)
tick=11  body.pos=(0.000, 0.000, 0.000)   ← stopTick：姿势被缓回"原点"
```
库会把 `endTick` → `stopTick`（多 3 tick）这段用来**把姿势缓回原点**。对骑手来说"原点"就是座位 →
于是动画末尾那 3 tick 看到的正是"被拉回车上"。我之前把交接放在 `stopTick + 1`，正好把这段尾巴播了出来。

**修法**：**在最后一个作者关键帧（`endTick`）就交接**
- `get out`：`clock >= endTick` 时立刻切到派生的静态循环 `get_out__hold`（= tick 8 的姿势，探针核对完全一致），
  同时发下车包；不再经过 9~11 的回原点尾巴。
- `get in`：同样在 `endTick` 停下，然后**淡入** `idle`（用 `replaceAnimationWithFade`），不再回原点再突变。
- `idle` 首次进入也改成淡化，衔接更顺。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 数据修正 — 座位玩家动画块统一为 `"animation"`

**用户反馈**：其他载具（m274 / m808）没有玩家动画，怀疑没有自动适配。

**原因**：解析器读的是座位里的 `"animation"`（m12 的写法），而 m274（2 个座位）和 m808（6 个座位）写的是
**`"animations"`（复数）** —— 键名对不上，整块被当成"没有声明动画"，所以那些座位一条动画都不播。
代码本身是数据驱动的、没有任何 m12 特判，所以不是"没适配"，是**数据键名不统一**。

**修法（用户选择：统一为 `"animation"`）**：把 m274 与 m808 的所有座位块 `"animations"` → `"animation"`。
注意**不能**动底盘顶层的 `"animation": "default_vehicle:animations/mN.animation.json"`（那是载具自己的
GeckoLib 动画文件，值是字符串，不是座位块）。

**验证**：`m12 9/9`、`m274 2/2`、`m808 6/6` 座位现在都带 `animation`；包 JSON 检查通过（127）。

#### 2026-11-16 修复 — `body` 旋转被库应用两次（m274 坐姿过度前倾）

**用户反馈**：m274 驾驶位的动画比填的更前倾（整体角度问题）。

**根因（库字节码）**：`PlayerRendererMixin.applyBodyTransforms()` 在 `PlayerRenderer.render` 头部把 `body` 的
SCALE / POSITION / **ROTATION** 乘到**整个 PoseStack**：
```
159: Axis.ZP.rotation(body.rot.z) → poseStack.mulPose(...)
182: Axis.YP.rotation(body.rot.y) → poseStack.mulPose(...)
205: Axis.XP.rotation(body.rot.x) → poseStack.mulPose(...)
```
而躯干部位（`torso`）又会从逐部位姿势里再拿一次 `body` 旋转 → **躯干 2 倍、其它部位 1 倍**。
PlayerAnimator 是按表情动画设计的（`body` 旋转 = 整个人前倾），GeckoLib 的扁平骨骼里转 `body` 不会带动
兄弟骨 —— 两套语义撞车。

数据对照：m12 `drive_sit_idle` body **−5°**（翻倍也看不出）；m274 `drive_ride_idle` body **+37.5°**（翻倍到
~75°，四肢也白转 37.5°）。

**修法**：加载时 `splitBodyRotation()` 把 `body` 的旋转**减半**，其它骨骼各自**减去这半**
（没有旋转通道的骨骼补一条反向通道）。合成结果：躯干 = half+half = 作者值；四肢 = half+(作者−half) = 作者值。
**只拆旋转**：position 不动（m274/m808 的位置是按库的双倍平移调好的，动它会破坏已正确的手感）。

**探针核对（drive_ride_idle，弧度）**
```
body -0.33 (≈18.75° 一半)   head -0.33 (= 0 − 18.75)   rightArm -1.64 (≈ −75 − 18.75)
leftArm -1.68 (≈ −77.5 − 18.75)   rightLeg -0.97   leftLeg -0.88   ← 全部按设计偏移
```

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 回滚 — `body` 旋转减半的拆分方案

**用户反馈**：这个修法有问题，还原。

已移除 `splitBodyRotation()` 及其辅助函数（`scaleChannel` / `subtractChannel` / `sampleVector` /
`parseTick`），加载流程恢复为 `normaliseBoneNames → padStaticClips → addHoldClips`。
文档里对应那段说明也删掉了。

**保留**（与本次无关，仍然生效）：`body` 旋转被库应用两次这个**事实**已记录在 devlog 里（上一条），
后续如果要再处理，按数据侧（作者把 `body` 只写一半）或另找方案。

#### 2026-11-16 修正 — 去掉 `torso` 别名（`body` = 整角色，`torso` = 躯干部位）

**用户确认选 A**：只删掉加载器里给 `body` 加的 `torso` 别名。

**依据（探针实测，`drive_ride_idle`）**
```
不加别名： body rot=-0.654(-37.5°) pos.y=-0.006   torso rot=0.000 pos.y=0.000
加别名后： body rot=-0.654          pos.y=-0.006   torso rot=+0.654 pos.y=+0.101   ← 躯干多拿一次
```
库的语义：`body` = **整角色**变换（`applyBodyTransforms` 把它乘到整个 PoseStack），`torso` = 躯干部位；
GeckoLib 适配器只写 `body`。再加 `torso` 别名 → 躯干比头/手/腿多转一倍。

**现在**：只剩"整个人前倾 37.5°"（= 作者在 Blockbench 里给 `body` 的值），躯干不再翻倍，数据无需改动。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 改为方案 B — `body` 映射到 `torso`（只影响躯干）

**用户要求**：只有躯干前倾、头手腿不动；编辑器里的扁平骨骼要与游戏一一对应（`body` 只代表躯干）。

**做法**：`normaliseBoneNames` 里把 GeckoLib 的 `body` 骨骼**改写进 `torso` 通道，绝不写 `body`**：
- `body`（整角色）通道因此没有数据 → `applyBodyTransforms` 拿到全 0 → **不再有整体倾斜/整体位移**；
- 躯干通过 `torso` 通道拿到旋转/位移/缩放 → 只有躯干动；
- 头/手/腿仍走各自通道，互不影响 = 扁平语义 ✓。
- 库对两个通道的**符号相反**（`body` 取反、`torso` 直传），所以写入前把 rotation/position/scale 向量
  **取反一次**，保持原来的倾斜与偏移方向（`negateBone` / `negateVector`）。

**探针核对（`drive_ride_idle`）**
```
body  rot=(0,0,0)            pos=(0,0,0)              ← 整角色变换已消失
torso rot=(-0.654,0,0)       pos=(0,-0.101,2.428)     ← 作者 +37.5° 的躯干倾斜，方向与原来一致
head  rot=(0,0,0)            pos=(0,-1,-3)            ← 各自独立
rightArm rot=(-1.309,0,0)    pos=(-5,2.035,-3.864)
rightLeg rot=(-0.643,0.132,0.174) pos=(-2.947,8.919,2.504)
```

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 回滚 B — `torso` 通道会让躯干"脱离"

**用户反馈**：换成 B（`body` → `torso`）后躯干完全脱离，和编辑器里完全不一样。

**查明原因**：`PlayerModelMixin` 对 6 个部位一律调用 `AnimationApplier.updatePart(name, part)`
（`head` / `leftArm` / `rightArm` / `leftLeg` / `rightLeg` / **`torso`**），所以 `torso` 通道本身是通的；
问题是**原版玩家模型里 `body` 这个 ModelPart 的 pivot 在脖子（y=0）**，绕它转 37.5° 会让躯干下缘摆出去
`12·sin37.5° ≈ 7.3px ≈ 0.46 格` —— 腰部和腿之间就裂开了，看起来就是"躯干脱离"。

库真正用来"弯腰"的是 **`bend`** 通道（`BendHelper.initBend` 会把躯干拆成几段再弯，所以不会裂），
它是 `Pair<Float,Float>`（弯曲量 + 方向），不是三轴旋转。所以"只弯腰、腿不动"不能用 `torso` 旋转实现。

**处理**：回滚到 A（`body` 保留在 `body` 通道 = 整角色前倾/位移），并删除 `negateBone` / `negateVector`。
文档里把这条坑写清楚了。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 再试 B — `body` → `torso`，**这次不取反**

**用户要求**：还原 `body` → `torso` 的映射，但这次不要给躯干取反。

**做法**：`normaliseBoneNames` 把 GeckoLib 的 `body` 写进 `torso` 通道（绝不写 `body`），**数值原样直传**，
不做 `negateBone`。

**探针核对（原样到达）**
```
drive_ride_idle : body rot=(0,0,0) pos=(0,0,0)        ← 整角色通道无数据
                  torso rot=(+0.654,0,0) pos=(0,+0.101,-2.428)   ← 作者 +37.5° 与位移，原样
drive_sit_idle  : torso rot=(-0.087,0,0) pos=(0,-0.932,+0.560)   ← 作者 −5° 原样
head / rightArm / rightLeg 各自独立不变
```

**已知风险（未消除）**：原版 `body` ModelPart 的 pivot 在脖子（y=0），大角度下腰腿之间可能有缝隙；
库的 `bend` 通道是专门做弯腰的（会把躯干切段）。这次按用户要求先看原样直传的效果。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 修复 — m274 转向动画"重复最后几帧"

**用户反馈**：m274 的玩家转向动画会重复最后几帧。

**原因**：我在"按住方向"的分支里用**clip 名字**判断"方向变没变"：
```java
if (!name.equals(track.clip)) { track.steer = 0; fadeTo(...); }
```
但转到最后一帧后，层里放的是派生的 `__hold` clip，它的名字是 `drive_ride_left__hold`，永远不等于
`drive_ride_left` → **每一 tick 都判定成"方向变了"** → 每 tick 都 `fadeTo` 从第 0 帧重新淡入 → 于是动画
反复重播开头、卡在末尾附近来回 = "重复最后几帧"。（m274 的转向 clip 只有 0.3 s / 6 tick，所以特别明显。）

**修法**：比较**屏幕上正在播的方向**而不是 clip 名 —— 新增 `track.steerPlayedDir`，只在 `steerDir` 真的变了
时淡入并记录；倒放回到 0、离开转向时清 0。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 新增 — 底盘 `spring force rate`（G 力倾斜的除倍率）

**需求（用户）**：落实 m274 的 `"spring force rate"`，作为 g 力倾斜的除倍率（2 = 原本的 0.5）。

- `BaseVehicleData` 追加组件 `double springForceRate` + 默认值 `DEFAULT_SPRING_FORCE_RATE = 1.0`；
  `PackManager` 解析 `"spring force rate"`（下限 0.05，防手误把车掀翻），传进构造。
- `VehicleWheelEntity`：字段 `springForceRate`（默认 1）在 `applyResolved` 里读取，
  `tiltDegPerG()` 改成 `angle per g × REF_MASS / mass / springForceRate`。
  该方法**只被 G 力倾斜使用**（`updateVisualTilt` 里算 `targetPitch/targetRoll`），所以地形拟合、翻车判定、
  物理都不受影响。
- m274 现在是 `"spring force rate": 2` → G 力倾斜减半（横向过弯侧倾、纵向加速抬头/刹车点头都减半）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 新增 — 换座位动画（X）：反向 get out → 换座 → 反向 get in

**需求（用户）**：换座位时先播"方向反过来"的下车动画 → 换座 → 再播"方向反过来"的上车动画，并且视角平滑。
确认过的三个选择：① 反向 = 朝向翻转 180°；② 等第一个动画播完再换座；③ 视角沿用座位的 `vision` 平滑。

**做法（`RiderAnimations`）**
- 新增模式 `MODE_SWITCH_OUT` / `MODE_SWITCH_WAIT` 与入口 `beginSeatSwitch(player)`；
  `HaloOmniMotiveClient` 的 X 键改成：`beginSeatSwitch` 返回 false 才直接发 `SwitchSeatPayload`（老行为）。
- `MODE_SWITCH_OUT`：在旧座位播 `get out`，`yawOffset = faceYaw(get out face) + 180°`；到 `endTick`
  定格并发出换座包，转入 `MODE_SWITCH_WAIT`（记录 `switchFrom` 座位号）。
- `MODE_SWITCH_WAIT`：每 tick 比对 `seatIndexOf(player)`，变了就播**新座位**的 `get in`（朝向同样 +180°）
  并转入既有的 `MODE_IN`（末帧后淡入 idle）；超时 `SWITCH_WAIT_TICKS = 40`（2 s）兜底。
- 朝向仍只写 `yBodyRot`，不碰视线 yaw，所以 `vision` 的平滑换视角不被打断；换座本身由 `VehicleVision` 处理滑移。
- 等待期间停在 `get out` 最后一帧，不会闪回坐姿。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过；文档 §5.1c 已补。

#### 2026-11-16 移除 — 换座位动画

**用户要求**：移除换座动画。

- `HaloOmniMotiveClient`：X 键恢复为直接发 `SwitchSeatPayload`。
- `RiderAnimations`：删除 `beginSeatSwitch()`、`MODE_SWITCH_OUT` / `MODE_SWITCH_WAIT`、两个模式处理块、
  `switchOut` / `switchFrom` / `waitTicks` 字段、`SWITCH_WAIT_TICKS` 常量、`facingClip` 里的对应模式，
  以及 `SwitchSeatPayload` 的 import。
- 文档 §5.1c 已删。

**保留**：换座时**视角仍然平滑**（`VehicleVision` 的 `vision` 机制与本次改动无关，从未被移除）。

#### 2026-11-16 移除踢人 + 修复前后翻转落地"拧车头"

**需求（用户）**：① 删除把人踢下车的功能；② 空中转一圈、前后相反地平稳落地后，车头会被转到反方向。

**① 踢人已移除**
- 删掉 `ROLL_EJECT_TICKS`、`ROLL_EJECT_UNDER_KMH`、`rollGroundTicks`（含 NBT 读写与三处清零）、
  `hullSupported`（含两处赋值）；`updateRollTimers()` 现在只做状态发布（远程客户端读姿态用）。
- `ejectPassengers()` 保留给"载具被摧毁"用。
- 翻车后乘员一直留在车里，直到右键回正或车被摧毁。

**② 拧车头的原因**：姿态 `(180,180)` = `X(180)Z(180)` = 绕竖直轴 180°，底面朝下 → 判定"已回正"，但朝向反了
（"前后颠倒"）。`normaliseAttitude()` 把它折叠成朝前的代表时会**瞬间把模型拧 180°** —— 用户看到的就是
"落地平稳后车头被转到反方向"。

**修法**：折叠时**同时把车头朝向与动量一起翻 180°**：
```java
setYRot(wrap(getYRot() + 180)); yRotO += 180;
velocityYaw = wrap(velocityYaw + 180); speed = -speed;   // 动量向量不变
followYaw += 180;                                        // 追尾相机不跳
```
因为 `Y(180-yaw)·X(p∓180)Z(r∓180) == Y(-yaw)`，与折叠前**完全等价**：屏幕上**一帧都不变**，
但车头/朝向从此与模型一致，不会再出现"落地后被拧到反方向"的瞬间。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 应用 `crosshair` 新语义 — 屏幕中心扩散准心

**需求（用户）**：`crosshair` 不再是"投影准心"，而是**准心扩散**：扩散中心是屏幕中心，扩散到原来的投影位置。

**数据（用户已写好的对象形式）**
```json
"crosshair": {
  "center dot": "default_vehicle:textures/hud/center_dot1.png",
  "outer": { "way": "x-cross", "left-top": "...", "right-top": "...", "left-bottom": "...", "right-bottom": "..." }
}
```
`way` 另有 `"horziontal"`（左右两件 `left` / `right`）。贴图件都是原来 16×16 准心的切件
（`*1..4` 为 8×8 四角、`*1/*2` 为 8×16 左右半）。

**实现**
- 新记录 `CrosshairDef(centerDot, way, outer)`；`PartAppearance` / `WeaponMount` / `WeaponEntry` 各加一个
  组件并按"子层覆盖父层"的既有规则合并；`PackManager.parseCrosshairDef()` 解析对象形式，
  **旧的字符串形式仍兼容**（= 画在弹着点的单张准心）。
- `GunnerCrosshair.render()`：取预测弹着点 `scr`，算它与屏幕中心的偏差 `(dx, dy)`；每件按**件名的
  left/right/top/bottom** 决定推的方向，位置 = `中心 ± (自身半宽 + |dx|, 自身半高 + |dy|)` ——
  零偏差时各件拼回原准心，偏差越大推得越开，且每件**内边缘正好落在原投影位置**。
  不裁剪（用户要求"照实放大"），弹着点在相机后面时不画。
- 每件按**贴图原生像素尺寸**绘制：首次读取 PNG 头（IHDR）拿宽高并缓存，避免 8×8 / 8×16 被拉变形。
- `gunnerCenterDot()` 优先取 `crosshair.center dot`，其次旧的 `crosshair center dot`，最后模组自带点。
- 文档 `attachmentsdatasample.md` 的 `crosshair` 段改写为新语义 + 兼容说明。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 调整 — 扩散改用统一半径（围成圆）

**用户反馈**：扩散半径应统一，而不是各扩散各的，最终应围成一个圆。

**改法**：所有 `outer` 件共用**同一个扩散半径** `radius = hypot(弹着点 - 屏幕中心)`，每件的位置 =
`中心 + 自身基准偏移 × (base + radius) / base`：

- `base` = 该件在"完整准心"里的偏移长度（`hypot(±半宽, ±半高)`，由件名的 left/right/top/bottom 决定）；
- 所以零偏差时 `scale = 1` → 各件拼回原准心；
- 偏差增大时所有件的偏移**按同一比例**向外放大 → 各件中心始终落在 `base + radius` 的**同一个圆**上，
  不会像之前那样 X/Y 各自按 `|dx|`/`|dy|` 张开变成矩形。
- 件名没有方向词（如 `center`）的件留在正中心。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过；文档措辞同步更新。

#### 2026-11-16 修复 — 开镜后中心准心左移 1 px

**原因**：开镜时中心准心（`center dot` + 热条）不是画在屏幕正中，而是重定位到"瞄准方向的投影点"：
```java
int[] marker = GunnerCrosshair.scopeMarkerScreen(mc);
cx = Mth.clamp(marker[0], ...);  cy = Mth.clamp(marker[1], ...);
```
投影是 `(int)` 取整，屏幕中心到投影点在这种半像素情形下会算成 `cx - 1`，于是开镜瞬间准心往左跳 1 px。

**修法**：中心准心**永远钉在屏幕正中**（`width / 2`, `height / 2`），不再用投影点重定位 —— 开镜相机本身就把
瞄准射线压在中心射线上，所以"中心"本来就是瞄准点。删掉 `gunnerZoomWasActive` 那段重定位（含
`marker == null` 时隐藏准心的分支）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。

#### 2026-11-16 新增 — 乘员随车体倾斜（PlayerAnimator 层）

**需求（用户）**：用 PlayerAnimator 给载具成员加上"旋转"（跟车体一起倾）。

**可行性核实（字节码）**
- `PlayerRendererMixin.applyBodyTransforms()` 把 `body` 通道的 scale/position/**rotation** 乘到整个 PoseStack
  → `body` 的 rotation 就是**整模型旋转**。
- `AnimationStack.addAnimLayer(priority, layer)` 按 `priority` **升序插入**，`get3DTransform` 顺序累加
  （每层拿下层结果当默认值）→ 高优先级层可以**叠加**在座位 clip 之上。
- `Vec3f.add` 可用。

**实现**
- `VehicleWheelEntity`：新增 `visualPitchAt(pt)` / `visualRollAt(pt)`（带渲染插值的公开读取）。
- 新类 `RiderTilt implements IAnimation`：`get3DTransform` 只处理 `body` + `ROTATION`，返回
  `def.add((rad(pitch), 0, rad(roll)))` —— 与车体模型同一套 `X(pitch)·Z(roll)` 约定（正 pitch = 抬头）；
  第一人称 pass 直接返回原值；角度**钳制 ±40°**。
- 注册：`PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(rider_tilt, **1500**, …)`
  （> 座位 clip 层的 1000，所以叠在上面），在 `HaloOmniMotiveClient` 客户端初始化里 `RiderTilt.register()`。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。文档 §5.1d 已补。

#### 2026-11-16 修复 — 翻车时乘员翻滚方向"反了"：旋转顺序不一致

**原因**：车体模型用 `Y(180-yaw) · X(pitch) · Z(roll)`；而 PlayerAnimator 的 `body` 通道**固定按
Z → Y → X 顺序**应用（字节码：`Axis.ZP` → `Axis.YP` → `Axis.XP`，都是 `mulPose` 后乘）。单轴时两者相同，
但翻车时 pitch/roll 同时很大，`X·Z` 与 `Z·X` 是两个不同朝向 → 看起来就是翻滚方向反了。

**修法**：把目标朝向建成四元数
`Y(bodyYaw − vehicleYaw) · X(pitch) · Z(roll)`（多出的 yaw 项让朝后的座位也翻对方向），
再分解成库需要的 Z-Y-X 欧拉角：
```java
Matrix4f m = wanted.get(new Matrix4f());
z = atan2(m01, m00);  y = asin(−m02);  x = atan2(m12, m22);   // 返回 Vec3f(x, y, z)
```
分解公式先用 JOML 独立做了数值校验：600 组随机姿态最大轴误差 **0.028°**（无 gimbal 崩坏）。
另外角度改为读 `vehicle.getPitch/getRoll(partialTick)` —— 正是车体模型渲染用的值（含落地回弹）。
角度**不钳制**，翻车时乘员跟着翻。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过。文档 §5.1d 同步。

#### 2026-11-16 新增 — `lock body` 时头部最多再转 ±45°

**需求（用户）**：`lock body` 时，玩家模型上的头最多只能再相对身体转 45°。

**实现**：在 `RiderAnimations.clampBodyYaw()` 里，躯干锁定之后追加头部限制：
```java
HEAD_LOCK_DEG = 45;
yHeadRot  = yBodyRot  + clamp(wrap(yHeadRot  − yBodyRot ), ±45);
yHeadRotO = yBodyRotO + clamp(wrap(yHeadRotO − yBodyRotO), ±45);   // 渲染插值也用夹过的值
```
- 只改**模型头部**的 `yHeadRot`，不动视线 yaw（`getYRot`），所以相机/瞄准不受影响。
- `yHeadRotO` 同步夹紧，否则渲染会在一帧内扫过整个角度。
- 仅对声明 `lock body` 的座位生效；get-in / get-out 期间仍然跳过整个锁定（那两段要按 face 转身体）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过；文档 §5.1b-2 已补。

#### 2026-11-16 修正 — 头锁改为**纯渲染层**（不碰任何实体字段）

**用户强调**：不要锁玩家视角转动，玩家视角可以任意转，只是第三人称模型上的头看起来不跟着转。

**上一版的问题**：我在 tick 里改了 `yHeadRot` / `yHeadRotO`（实体字段），虽然相机不读它，但那是"改状态"而不是"改渲染"，
存在被其它系统读取的风险，也违背"纯视觉"的要求。

**现在的做法**：删除 tick 里对 `yHeadRot`/`yHeadRotO` 的写入，改到 `RiderTilt` 层的 `head` 通道：
- 返回 `Vec3f(玩家的 xRot, clamp(yHeadRot − yBodyRot, ±45), 0)`（弧度，带渲染插值）；
- 该值**替换**渲染时的头部姿势，**不写回实体** —— `yRot`/`xRot`（视线、相机、炮塔请求）完全没被碰过；
- 若 clip 自己给 `head` 写了旋转（累加值非零），尊重 clip、不覆盖；
- 仅对声明了 `lock body` 的座位生效。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过；文档 §5.1b-2 已改写。

#### 2026-11-16 修复 — 头锁"没生效"：`def` 就是当前头姿势

**用户反馈**：外观上的头还是能任意旋转。

**原因**：`AnimationApplier.updatePart(name, part)` 的字节码显示它把**部件当前值当作默认值**传进链条：
```java
get3DTransform(name, POSITION, new Vec3f(part.x, part.y, part.z))   // 旋转同理用 xRot/yRot/zRot
```
所以 `def` 里已经有香草算好的"视线 − 躯干"头部 yaw（或 clip 自己的头部值）。我上一版写了"def 非零就当成
clip 在动 → 直接返回"，结果**每次都被跳过** → 头自然还能任意转 ✗。

**修法**：不再看 def 是否为零，而是**直接夹 def 的 yaw**：
```java
float yaw = wrapDegrees(def.getY() 转成度);
return new Vec3f(def.getX(), clamp(yaw, ±45°) 转回弧度, def.getZ());
```
pitch / roll 原样透传；只写回 ModelPart，**不写回实体**（视线/相机/炮塔请求完全不受影响）；仅 `lock body` 生效。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过；文档 §5.1b-2 同步。

#### 2026-11-16 调整 — 头锁 45° → 120°（左右合计）

`HEAD_LOCK_DEG` 从 **45** 改为 **60**：头部相对躯干**左右各 60°，合计 120°**。
（代码里夹的是"偏离躯干的角度"，所以单侧值 = 总角度的一半。）

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过；文档同步为 ±60°/合计 120°。

#### 2026-11-16 调整 — 头锁 120° → 240°（左右合计）

`HEAD_LOCK_DEG` 从 60 改为 **120**：头部相对躯干**左右各 120°，合计 240°**（单侧值 = 总角度的一半）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过；文档同步。

#### 2026-11-16 修复 — 所有座位都像被 `lock body`：倾斜层多了 yaw 项

**用户反馈**：m12 驾驶员以外的座位（数据里**没有** `lock body`）也处于锁定身体的状态，且是最近两次改动后出现。

**原因**：`RiderTilt` 里为了让乘员"和车体朝向完全一致"，把目标姿态写成
`Y(bodyYaw − vehicleYaw) · X(pitch) · Z(roll)` 再分解进 `body` 通道。那个 **yaw 项会抵消玩家自己的
`yBodyRot`**，等于把**每个乘员的身体都强行转到车头方向** —— 所有座位看起来都被 `lock body` 锁住了。
而且该层对**所有乘员**生效，与座位是否声明 `lock body` 无关。

**修法**：删掉 yaw 项，只保留姿态部分 `X(pitch) · Z(roll)`（仍然走四元数 → Z-Y-X 欧拉分解，顺序问题照旧解决）。
乘员朝向仍由玩家自己的 `yBodyRot` 决定；`lock body` 依旧只影响声明了它的座位。

**验证**：`./gradlew build` BUILD SUCCESSFUL；包 JSON 通过；文档 §5.1d 加了"不要加 yaw 项"的警告。

#### 2026-11-22 新增 — 翻滚时的扶正力矩（只在翻滚中、大小 ∝ 翻滚角速度）

**需求（用户）**："载具在地面翻滚时给一个持续的微弱的力让检测面回到底面，也就是说让载具看起来有时
自己滚着滚着就翻回来了。" → 澄清："我的意思是在载具还在翻滚的时候才存在这个力，并且大点，当载具停下后
这个力应该消失，这个力大小应该跟着载具翻滚速度挂钩。"

**实现**（`VehicleWheelEntity.updateVisualTilt`，写在**摩擦翻滚分支内部**）：

```java
double rate = min(ROLL_TUMBLE_MAX_RATE, toDegrees(speed / radius) * ROLL_TUMBLE_GAIN); // 翻滚角速度
stepP = -along * rate * DT;   stepR = side * rate * DT;                                 // 翻滚本体
float push = (float) (ROLL_RIGHTING_GAIN * rate * DT);                                  // 扶正力矩
stepP += rightingStep(pitch0, push);   stepR += rightingStep(roll0, push);
```

- **只在翻滚时存在**：整支分支要求 `rollMode == ROLL_OVER && speed >= ROLL_TUMBLE_MIN_SPEED (1 m/s)`，
  所以车一停下力**直接为 0**，车壳保持停下的姿态（不再"躺着自愈"，要起来得右键 1.5 s）。
- **大小 ∝ 翻滚角速度**：`push = 0.5 × ω`，ω 就是这一 tick 翻滚用的角速度（封顶 60 °/s → 满速 ≈30 °/s）。
- **方向**：把检测面往底面推——`pitch`/`roll` 各朝**最近的整圈代表**（0/360），误差取 `-wrapDegrees(angle)`
  （翻滚会把整圈留在状态里，370° 只往回走 10°），并 `min(|误差|, push)` 不越过目标（最后一 tick 不会甩过水平）。

**为什么 GAIN 必须 < 1（探针实测，`%TEMP%\panim\TumbleProbe.java`：平地、m12 的 `roll` 数据、
速度按 `ROLL_SLIDE_FRICTION` 衰减，逐 tick 复算本方法）**

| GAIN（×ω） | 满速时的力矩 | 观感 / 结局 |
| --- | --- | --- |
| 0（旧） | 0 | 翻滚 60 °/s，滚约 8 圈，停在哪算哪（9/17 恰好落在轮子上） |
| **0.5（现在）** | ≈30 °/s | 翻滚仍在，角速度减半（60°→−47° 用 45 tick），后半圈推力同向而加速；结局看速度掉到 1 m/s 那一刻 |
| 1.0 | ≈60 °/s | **推力与翻滚正好抵消**：卡在离水平 ≈3° 贴地滑行、不转（400 tick 不变）→ 不能选 |
| 1.2 / 1.5 | 72 / 90 °/s | 力压过翻滚：55° 的翻车 10 tick 就被拽回 ≈0°，之后贴地滑行；**高速翻车翻不过 ~55°，翻滚动作消失** |

**中间先试过一版（已废弃）**：力只在"已经停下"时以 8 °/s 恒定推、并**覆盖**拟合的地形回拉——那版是
"躺着自愈"（侧躺 2.7 s、倒扣 10 s 自己起来），与"停下就该没力"正好相反，已整套删除
（`ROLL_RIGHTING_ASSIST_RATE` / `rightingAssist()`）。

**文档**：`new-physics.md` 新增 §3.3（含上表的取值理由）；`m12-animation.md` §4.2 加了同一条目，并把那里
**早就删掉**的"贴地 1 秒踢人"（`ROLL_EJECT_TICKS` 等）改写成"不踢人"；`content.md` 勾选行补一句。

**验证**：`./gradlew build` BUILD SUCCESSFUL；jar 已覆盖。
**待游戏内确认**：翻滚观感（减半后是否太慢/太"沉"）；若想让它真的"必被推回底面"，把 `ROLL_RIGHTING_GAIN`
改到 >1（但代价见上表：翻滚动作会消失）；想完全不干扰翻滚就设 0。
#### 2026-11-22 修复 — 翻着的车右键"直接上车"：判据用的是延迟 3 tick 的状态

**用户反馈**："车子翻了下车后右键应该反转载具而不是上车，载具在某些角度会直接上车。"
澄清后的判据（用户原话）："检测面不为底面就为翻车"。

**根因**：`interact` 用的是 `isRolledOver()`，也就是状态机的 `rollMode`，它有三种"落后"：
1. 进 `ROLL_OVER` 需要连续 `ROLL_MODE_HYST = 3` tick 检测面 ≠ 底面（防平衡角抖动），
   所以刚翻过去的那 0.15 s 里 `rollMode` 仍是 NORMAL；
2. **腾空时 `updateVisualTilt` 在 `updateRollMode` 之前就 return 了**，状态完全不更新——
   被抛出/翻滚中的翻壳读到的还是离地那一刻的值；
3. 远程副本的 `rollMode` 来自 `hullSync` 的 `WEAPON_SELECTION` 标签，天生晚一个来回。

这三种情况下 `rollMode == NORMAL`，右键就走进了上车分支（`canAddPassenger` 用的也是同一个状态，所以也放行）。

**修法**：新增 `hullFlipped()`——**当场**用和射线同一套 8 个顶点 + 重心算"竖直垂线从哪个面穿出"，
不走状态机；`interact` 与 `canAddPassenger` 都改用它：

```java
public boolean hullFlipped() {
    if (this.rollMode != ROLL_NORMAL) return true;          // 已经在翻车/回正中
    Vec3[] world = new Vec3[8];  this.hullCornersAt(this.visualPitch, this.visualRoll, world);
    return this.rollDetectionFace(world, centre, ...) != FACE_BOTTOM;
}
```

- `interact`：`hullFlipped()` → 右键一律 `/回正`（`CONSUME`），**空中**只吞点击、不启动回正
  （`startRighting()` 会把 `speed` 清零，会毁掉飞行）；
- `canAddPassenger`：同一个判据再挡一次，任何上车路径都过不去；
- `startRighting()` 的前提从 `rollMode == ROLL_OVER` 放宽为 `!= ROLL_RIGHTING`（状态可能还落后）；
- `syncRollState()` 的本地回正快照从 `rollMode == ROLL_OVER` 改为 `!= ROLL_RIGHTING`——
  否则"状态还是 NORMAL 就开始回正"的那种副本会 0 → 0 动画，车壳瞬间立起来（旧 bug 复现）。

代价：一次点击多算 8 个顶点变换（只在右键/上车尝试时跑），以及**空中翻壳右键不会立刻扶正**（落地后再点）。
**检测面判据本身没改**：车壳在 70°（侧倾）/ 78°（前后倾）以内仍算"正着"，这是 `roll` 长方体 + 重心决定的
物理平衡角，不属于本 bug。

**文档**：`m12-animation.md` §4.2 的右键条目改写。
**验证**：`./gradlew build` BUILD SUCCESSFUL；jar 已覆盖。
**待游戏内确认**：翻车后下车，右键一定扶正、绝不接手；空中翻滚的翻壳右键只吞点击。
#### 2026-11-22 修复 — 翻车后下车"载具错位"：车壳姿态两侧各跑一套拟合

**用户反馈**："翻车之后下车载具会错位，也就是说在车上时和下车之后载具的姿态不同。"
（追问现象时用户选了"说不清，反正姿态整体不对"，所以按"两侧数据不一致"这个共同根因修。）

**根因**：车壳姿态（`visualPitch` / `visualRoll` / `rollMode`）在**两侧各跑一套**：
驾驶者的客户端是预测、服务端也是权威，两者都从自己的位置/速度/射线里跑 `updateVisualTilt` 的拟合。
翻滚的角速度直接来自**预测速度**（`rate = 0.5 × v / r`，外加 `pinHullCorner` 的位移与 `restHullOnGround`
的抬升），两侧一定会漂开。以前看不出来，是因为玩家只看自己客户端那一份；**下车**那一刻客户端不再是
`hullAuthoritative()`，`syncRollState()` 开始按同步标签里的 `hull pitch/roll`（超过 8° 就吸附）把姿态换成
服务端那份 → 车壳当场变成另一副姿态。

**修法**：把姿态的**所有权**和位置对齐——驾驶者的客户端拥有，服务端镜像。

- 新包 `VehicleHullStatePayload`（客户端 → 服务端：`pitch` / `roll` / `mode`）：
  翻车中**每 tick 发一次**，并且**松开控制权的那一 tick 再发一次终帧**（`syncHullToServer`，
  用 `wasLocallyControlled && !controlled` 判断交接）。上行平静时（直立驾驶）不发，零额外流量。
- 服务端 `acceptDriverHullState()`：只接受**本车自己的驾驶者**（`getControllingPassenger() == sender`），
  **回正中一律不接受**（扶正是服务端行为）；收到后直接写 `visualPitch/visualRoll`、
  把 `pitchRate/rollRate` 归零、置 `hullMirrorTicks = 3`，模式若变了立即 `flashHullState()` 发布。
- `updateVisualTilt()` 在 `hullMirrorTicks > 0` 时**不跑拟合、不跑状态机**（模式由客户端随姿态一起报来），
  只调用 `restHullOnGround()` 把车壳摆到地面上，然后 return。这样服务端的姿态不会在 3 tick 内被自己的拟合
  拽回去（那正是要修的那个跳变）。
- 版本号：payload 注册器 `5` → **`6`**（新旧客户端握手时直接失败，不会互相读错包）。

**副作用（都是想要的）**：① 翻滚期间**别人看到的姿态 = 驾驶者看到的姿态**（此前是两份不同的翻滚）；
② 下车时服务端手里已经是玩家看到的那一帧，交接无缝；③ 右键扶正、状态机照旧在服务端跑。

- 标签保鲜：镜像来的姿态与上次发布会差超过 `ROLL_PUBLISH_STEP = 4°` 就立刻重发（否则静止态 5 tick 一次的发布节奏
  会让旁观副本攒到 >8° 再"吸附"一下）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；jar 已覆盖。
**待游戏内确认**：翻车中 / 刚翻完就下车，车壳**一帧都不跳**；多人时旁观者看到的翻滚姿态与驾驶者一致。
#### 2026-11-22 重做 — 驾驶 HUD：静态表盘 + 旋转指针 + 字体

**需求（用户）**：重做速度表与增压表——表盘用 `speed_dial.png`（64×64）/ `tb_dial.png`（128×64）、
指针用 `speed_pointer.png`（64×64）/ `tb_pointer.png`（31×31），两个表盘**圆心重合**；
指针**绕贴图中心**旋转；速度指针贴图中心与速度表中心重合，增压指针中心对齐增压贴图的 (16,48)；
**指针朝正下 = 0°，顺时针扫 225° / 230°**；速度数字区 (40,32)-(60,46)、下方 `kmh` 为数字的 0.5、
挡位区 (42,24)-(62,31) 且 **D/N/R 改用字体**；文字按**转速百分比**变红（红线 100%，0 转 0%，
<65% 白色，65%→100% 逐渐变红），并在**换挡转速下方 5% 红线**开始红白闪烁。
（中途先按"×0.5、扫角对称于正上方"做过一版，用户随后更正为**取消缩放、0° = 指针垂直向下**。）

**澄清确认**（用户选择）：① 指针读**转速**（有动力总成时）——和旧 HUD 一样"表扫转速、中间数字读车速"；
② 旧 `hp0..28` 血条与 `g-6..6` 侧向 G 指示**去掉**；③ 闪烁窗口的 5% 是**红线 ×5%**。

**实现**（`HaloOmniMotiveClient`，整体重写 `onRenderGui`）：

- 所有坐标都写在**速度表自己的 64×64 贴图空间**里并**1:1 绘制**（不缩放，所以贴图坐标 = 屏幕像素）：
  表盘画在 (0,0)-(63,63)，增压图 128 宽、**以速度表圆心为中心**（左上角 x = −32），
  所以小表盘自然落在速度表左下 48px/16px 处（贴图怎么画就怎么落），增压指针按贴图的 (16,48) 为轴。
- `drawNeedle()`：**朝正下 = 0°**，`angle = sweep × fraction`，`mulPose(ZP.rotationDegrees(angle))`——
  GUI 的 y 轴向下，**+Z 旋转就是屏幕顺时针**；指针绕**贴图中心**转（`translate(pivot)` → 旋转 →
  `translate(-half, -half)` → blit）。
- 速度表指针：`hasDrivetrain() && redline > 0` → `rpm / redline`，否则退回 `车速 / 极速`。
  **不再自己缓动**（`getDisplayRpm()` 在实体里已按 `displayEase` 缓动过一次）。
- 文字：`drawCentredText()`（按字号缩放后居中）——挡位 R/N/D/挡位数字、车速数字、`kmh`。
  字号常量：`SPEED_TEXT_SCALE = 1.0` / `GEAR_TEXT_SCALE = 0.75` / `UNIT_TEXT_SCALE = 0.5`。
- 颜色：`rpmColour(frac)`：≤0.65 白；0.65→1 线性把 G/B 从 255 压到 0（→ 纯红 `0xFFFF0000`）。
  闪烁窗口：`rpm >= shiftUp − 0.05 × redline` 时按 `gameTime / 3` 交替白/红。
  新增 `VehicleWheelEntity.getShiftUpRpm()`（= `Powertrain.shiftUpRpm()`，功率峰值，见 powertrain.md §2.3）。
- 删除整条旧链路：`HUD_SCALE`、`tachFrame`/`boostFrame`/`*FrameVehicleId`/`BOOST_FRAMES`、
  `updateTachNeedle()`/`dialFrame()`/`boostDialFrame()`，以及预载 57+29+13+3+31 张帧图的循环
  （现在只预载 4 张表盘/指针 + 准星 + 热量帧）。
- 武器 HUD 的右对齐基准从 `width − 32*HUD_SCALE − margin − 8` 改为 `dialRightEdge(mc)`——
  **数值完全一致**（都是 width−84），因为 1:1 的表盘正好占回旧 64px 帧图表盘的位置（右下角不变）。
- **离线预览**（`%TEMP%\hudzoom\preview.py`，按同一套几何合成、6× 放大）：确认圆心、指针轴 (16,48)、
  0° = 指针正下方、225°/230° 落在右上；整条扫程都在表盘的"亮"半区，**不压右下那块数字面板**。

**文档**：`powertrain.md` §6.1 重写（贴图尺寸/坐标/扫角/颜色规则/已移除项）、`GUIDE.md`、`overview.md`、
`roadmap.md`（E 项状态改为"驾驶 HUD 已完成"，并注明旧帧图已不再绘制）。

**验证**：`./gradlew build` BUILD SUCCESSFUL；jar 已覆盖。
**待游戏内确认**：① 数字与 `kmh` 大小（`SPEED_TEXT_SCALE`/`UNIT_TEXT_SCALE` 可调）；
② 变红/闪烁的节奏（`SHIFT_BLINK_WINDOW` = 0.05 红线，闪烁 `gameTime/3`）；
③ 增压小表盘叠在速度表左下是否符合预期。

#### 2026-11-22 调整 — HUD 右对齐 + 指针旋转中心改成实测轴心

**用户反馈**："仪表改为对齐右边缘，注意到两个指针的旋转中心存在偏移，并不在我的表盘中心。"

**① 右对齐**：`dialRightEdge(mc)` 改为 `窗口宽 − HUD_MARGIN(12)`（原来沿用旧 HUD 的
`宽 − 84`，即离右边缘 84px）。武器 HUD 的右对齐基准就是这条线，所以它跟着一起贴到右边缘。

**② 旋转中心**：之前用的是**贴图几何中心**（速度针 32,32；增压针用户给的 16,48），而两张表盘的
白色轴心点并不在那里。逐像素量了四张图：

| 元素 | 实测跨度（像素索引） | 连续坐标中心 |
| --- | --- | --- |
| `speed_dial` 面盘 | 0..63 | (32.0, 32.0) |
| `speed_dial` 白色轴心圈/点 | x30..33 / y29..32 | **(32.0, 31.0)** |
| `speed_pointer` 针身 | x31..32 / y31..61 | 轴线 x=32.0，基部 y≈31 |
| `tb_dial` 小表轴心点 | x15..17 / y47..49 | **(16.5, 48.5)** |
| `tb_pointer` 针身 | x=15 / y15..30 | 轴线 x=15.5，基部 y=15 |

所以改成 `SPEED_PIVOT = (32.0, 31.0)`、`BOOST_PIVOT = (16.5, 48.5)`（增压那两个值在**增压图自己的
坐标空间**里，绘制时和表盘图共用同一个 translate，所以不会引入额外偏移）。

**验证**：`preview.py` 新增 `pivot_check()`——把两根针在 0 / 25% / 50% / 75% / 100% 五个角度叠画在
同一张图上，青色点标出轴心：针根全部精确重合在轴心上（截图见回帖）。`./gradlew build` BUILD SUCCESSFUL。

**文档**：`powertrain.md` §6.1 补"右对齐"与"轴心实测值"两条。

#### 2026-11-22 修复 — 翻车后踩油门应该空转（原来只有怠速）

**用户反馈**："载具翻车之后踩油门载具应该空转。"

**根因**：`runPhysicsAndMove` 的翻车分支把发动机写死成"降到怠速"：

```java
this.throttleLevel = 0.0f;
this.updateEngineSpeed(false, 0.0f, false);   // pedal 恒为 0 → airborneRpm(0) → 怠速
```

所以车躺在侧面/车顶时，怎么踩油门都只有怠速，听感上像熄火。而车壳翻过来时轮子确实没有载荷，
物理上**本来就该是空转**（和腾空同一条路径，见 powertrain.md §1.4）。

**修法**：翻车分支按腾空分支那样读驾驶者的踏板：

```java
Player rolledDriver = this.getControllingPassenger() instanceof Player p ? p : null;
boolean rolledHandbrake = this.isHandbrakeHeld(rolledDriver);
float rolledPedal = acceleratorPedal(rolledDriver, false, rolledHandbrake);  // 翻车时挡位无意义 → W 就是油门
this.throttleLevel = rolledPedal;
this.updateEngineSpeed(false, rolledPedal, rolledHandbrake);   // grounded=false → airborneRpm 空转
```

- **不产生任何推力**：`speed` 仍然只按 `ROLL_SLIDE_FRICTION` 衰减，车壳还是刮到停；
- 转速表、排气声（`throttleLevel` 也喂给音效的 loaded/coasting 混合）、涡轮 `boost` 都会跟着油门走；
- 手刹按住依旧切断油门（`acceleratorPedal` 里 handbrake → 0）；
- 翻车分支里 `reversing` 传 `false`：躺着的车没有"倒挡"概念，W 就是油门、S 读 0。

**文档**：`powertrain.md` §1.4 把"翻滚"加进空转的适用状态；`m12-animation.md` §4.2 那句"油门/转向/刹车全部失效"
改成"驱动失效但发动机空转"。

**验证**：`./gradlew build` BUILD SUCCESSFUL；jar 已覆盖。
**待游戏内确认**：翻车后按住 W → 转速拉到红线、有排气声、增压表跟着上来，车**不动**；松开回怠速；按空格（手刹）切断。

#### 2026-11-22 修复 — 仪表指针"帧数低"：20 Hz 步进

**用户反馈**："仪表盘指针帧数有点低。"

**根因**：指针角度是每帧算的，但读的 `displayRpm` / `boost` / `speed` 都是**每 tick（20 Hz）**积分一次的量，
所以 60 FPS 下指针会**停 2~3 帧再跳一格**。旧 HUD 之所以看起来顺，是因为它把读数落成 57 帧再靠
frame 缓动，而新表盘是连续角度，步进就一眼能看出来。

**修法**：只做**帧间插值**，不额外缓动（缓动已经在源头：`Powertrain.displayEase` / `airborneRpm`，
再叠一层指数会把换挡掉转提前收完，见 powertrain.md §1.3/§2.5）。

- 实体 `tick()` 开头（物理之前）快照上一 tick 的读数：`prevDisplayRpm` / `prevBoost` / `prevHudSpeed`；
- 新增三个按 partial tick 插值的读取口：
  `displayRpmAt(pt)` / `displayBoostAt(pt)` / `displaySpeedKmhAt(pt)`；
- HUD 用 `event.getPartialTick().getGameTimeDeltaPartialTick(false)` 取 `pt`，指针角度与文字变色
  （`hudTextColour(vehicle, rpm, gameTime)`）都改用插值后的读数。
- 和 `getPitch`/`getRoll`/`getKickOffset*` 同一套约定（`prev` 在 tick 内先快照，再 lerp），所以不会引入
  额外一 tick 的延迟误差。

**文档**：`powertrain.md` §6.1 补"指针按 partial tick 插值"一条。
**验证**：`./gradlew build` BUILD SUCCESSFUL；jar 已覆盖。
**待游戏内确认**：低速 / 换挡 / 空转时指针应是连续滑动（不再是 20 Hz 台阶）。

#### 2026-11-22 重做 — 扶正力矩改为"每个翻滚轴各自一份、按轴定力"

**需求（用户）**：把原来的扶正力改成按翻滚轴分别给：
① 绕左右轴的前后翻跟头一直给回正力；② 绕前后轴的侧滚只在大约转到"底面朝下"时给（加或减）；
③ 第三种同侧滚；④ 力的大小跟着翻滚速度、停下就消失、能感觉到但不保证每次都能翻回来。
澄清（用户选择）：**都一直给，只是方向/大小不同**；回正力矩**加在同一个翻滚轴上**。

**实现**（`VehicleWheelEntity` 的摩擦翻滚分支）：把翻滚角速度 `ω` 按速度方向分解成两轴的角速度
`|along|·ω`（pitch 轴）与 `|side|·ω`（roll 轴），每轴各加一份回正步长：

| 常量 | 值 | 作用 |
| --- | --- | --- |
| `ROLL_RIGHTING_GAIN_PITCH` | 0.5 | 前后翻跟头：全程 `0.5 ×` 该轴角速度 |
| `ROLL_RIGHTING_GAIN_ROLL_NEAR` | 0.5 | 侧滚、`|wrapDegrees(roll)| ≤ ROLL_RIGHTING_NEAR_DEG` 时 |
| `ROLL_RIGHTING_GAIN_ROLL_FAR` | 0.15 | 侧滚的其余相位 |
| `ROLL_RIGHTING_NEAR_DEG` | 45° | "快到地面朝下"的窗口（每转一圈经过一次） |

- 方向仍取**最近的整圈代表**（`-wrapDegrees(angle)`）——从 350° 那边来就"加"（往 360 推）、从 10° 那边来就
  "减"（往 0 推），这正是需求里的"加或减"；`min(|误差|, push)` 保证不会推过头。
- 力只写在翻滚分支里（`speed >= ROLL_TUMBLE_MIN_SPEED`），所以**车一停力就为 0**。

**离线探针**（`%TEMP%\panim\TumbleProbe2.java`，平地 + m12 `roll` 数据，v=15 m/s、按 6 m/s² 衰减，
每种 17 组起始姿态）：

| 翻滚类型 | 自己回到轮子上 | 其余 |
| --- | --- | --- |
| 侧滚（绕前后轴） | **11/17** | 6 组保持侧躺/倒扣 |
| 前后翻跟头（绕左右轴） | **10/17** | 7 组保持倒扣/侧躺 |

即"能感觉到，但不保证每次翻回来"✓。增益仍然全部 < 1（`1.0` 会与翻滚正好抵消、卡住不转；`>= 1.2` 会压过翻滚）。

**文档**：`new-physics.md` §3.3 整节重写（含常量表与探针数字）；`m12-animation.md` §4.2 对应条目同步。
**验证**：`./gradlew build` BUILD SUCCESSFUL；jar 已覆盖。
**待游戏内确认**：① 侧滚时"最后被接住"的感觉；② 翻跟头全程有阻力是否有"沉"的感觉；③ 若侧滚接住得太少/太多，
调 `ROLL_RIGHTING_GAIN_ROLL_NEAR` 或窗口 `ROLL_RIGHTING_NEAR_DEG`。

#### 2026-11-22 新增 — 增压改为"有负载才建压"：松油门 / 换挡断扭会泄压（BOV）

**背景（上一轮的分析）**：换挡时增压几乎不抖。原因是 `boost` 的唯一输入是 `displayRpm`，而 `target` 在
`full boost ratio × redline` 之上是**饱和**的，自动挡又在功率峰值（≈红线）升挡 → 挡后转速仍高于满压点；
默认三件里 `turbo_twin`/`supercharger` 是完全不动，`turbo_std` 也只有 1.000 → 0.949（≈12° 指针，且用 1.5 s
才走完）。用户选择方案 2：**让 target 也看油门，松油门/断扭时归零，做出真正的 BOV 感觉**。

**模型**（`TurboSpec.step(boost, rpm, redline, loaded, dt)`）：

```
target = loaded ? clamp01((rpm - spinUp) / (fullBoost - spinUp)) : 0
τ      = loaded ? lag : dumpLag
boost += (target - boost) × (1 - exp(-DT / τ))
```

- `loaded` = **加速踏板 > `BOOST_LOAD_PEDAL_MIN`(0.05) 且 `shiftTimer <= 0` 且非手刹**（`updateEngineSpeed`）。
  也就是"脚在油门上 + 箱没在断扭"。没有负载就没有排气能量，blow-off 放气 → 目标 0 + 更快的 `dumpLag`。
- 新增数据字段 **`"dump lag"`**（秒，缺省 `0.1`）：`PackManager.parseTurbo` 解析，`TurboSpec.validate` 校验非负。
  出货数据：`turbo_std` **0.12**、`turbo_twin` **0.07**、`supercharger` **0.35**（皮带直驱泄得慢）。
- 键盘踏板只有 0/1，所以对键鼠玩家等价于**开关式 BOV**；手柄可以踩出中间值，`BOOST_LOAD_PEDAL_MIN`
  让最底部那点行程不建压。
- **设计台的无头仿真同规则**：`Powertrain.timeToSpeed` 在 `shiftTimer > 0` 时按无负载步进，所以它报的 0-100
  也含换挡掉压。

**实测**（`%TEMP%\panim\BoostSimProbe.java`，直接跑 `build/classes` 里真正的 `Powertrain`）：

| 配置 | 0-100 |
| --- | --- |
| 无泄压（dump lag = ∞） | 7.50 s |
| `dump lag` 0.12 s（现在） | **7.85 s**（+0.35 s，约 +5%） |

V8 + 6sp + `turbo_std` 一个 10 tick 的升挡窗口里的 boost：`1.000 → 0.659 → 0.287 → 0.016`（窗口结束），
之后按 0.40 s 建压：+2 tick 0.22、+10 tick 0.68、+30 tick 0.93。**每次升挡都会在仪表上掉一下再补回来。**

**注意**：`boost` 目前只有 HUD 增压表在读（引擎音效系统不读 boost），所以泄压**没有声音**；想要"呲——"
的放气声需要在 `EngineSoundManager` 里接一个 boost 下降沿的音效。

**文档**：`powertrain.md` §3（字段表/实测表/公式/换挡联动）、`attachmentsdatasample.md`（turbo 注释与三件对照表）、
`new-physics.md`、`GUIDE.md`、`design.md` 的字段清单都补了 `dump lag`。
**验证**：`./gradlew build` BUILD SUCCESSFUL；三个 turbo JSON 通过 JSON 校验。
**待游戏内确认**：① 升挡时增压表是否明显掉一下（想更脆就调小 `dump lag`，想更缓就调大）；② 0-100 变慢约 5% 是否可接受；③ 松油门滑行时增压归零的手感。

#### 2026-11-22 重做 — 涡轮改成两状态（涡轮轴 + 歧管压力）

**用户提问**："涡轮是一次性掉到底的吗？这是否拟真" → 选方案 **B**（真正的两状态模型）。

**为什么不拟真**：上一版只有一个 `boost`，把**涡轮轴转速**和**歧管压力**混成了一个一阶状态。真车这两个量
的时间尺度差一个量级：

| 量 | 真实 | 上一版 |
| --- | --- | --- |
| 涡轮轴转速 | 建压 0.2–0.5 s；无负载时秒级滑落 | 混在 boost 里 |
| 歧管压力（表读的） | 节气门一关几十毫秒泄光（BOV）；一开又几乎瞬间充满 | 只能用同一个 τ |

于是一个 τ 只能二选一：要么"换挡什么都看不出来"（慢），要么"换挡掉到 1.5% 还要等 1.5 s 才回来"（快，即上一版）。

**新模型**（`TurboSpec`，状态都在实体上）：

```
demand = clamp01((rpm - spinUp) / (fullBoost - spinUp))
shaft += (goal - shaft) × (1 - exp(-DT/τ_shaft))
        goal = loaded ? demand : 0 ;  τ_shaft = loaded ? lag : coast
boost += (shaft × gate - boost) × (1 - exp(-DT/τ_boost))
        gate = !loaded ? 0 : (cutting ? shiftDrop : 1) ;  τ_boost = 在涨 ? 0.05 s : dumpLag
```

- `loaded` = 踏板 > 0.05 且非手刹；`cutting` = `shiftTimer > 0`。**断扭不再等于松油门**：gate 只降到
  `shift drop`（0.45~0.60），所以歧管只掉一部分，断扭一结束**立刻弹回**，之后才跟轴慢慢补满。
- `lag = 0`（机械增压）时轴速**直接等于 demand**（皮带直驱，轴就是引擎），只有歧管在抖。
- 新增数据字段：**`coast`**（轴惯性，缺省 1.5 s）、**`shift drop`**（断扭时气门开度，缺省 0.5）。
  出货：std `1.6 / 0.45`、twin `1.2 / 0.50`、supercharger `1.0 / 0.60`。
- `boost` 仍是 HUD 与 `driveAccel` 读数；`turboShaft` 只在实体里（不联网，两端同 tick 序列一致）。
- 引擎不转 / 换动力总成 / 重新上车时 `turboShaft` 一并归零。

**实测**（`%TEMP%\panim\TurboTwoStateProbe.java`，直接跑 `build/classes` 里的真 `Powertrain`）：

| 工况（turbo_std） | shaft | boost |
| --- | --- | --- |
| 10 tick 升挡断扭结束瞬间 | 1.000 → **0.732** | 1.000 → **0.359** |
| 断扭结束后 2 tick | 0.780 | **0.718**（弹回） |
| +10 tick / +40 tick | 0.887 / 0.944 | 0.882 / 0.944 |

`supercharger`（无轴惯性）只掉到 0.696、6 tick 回到 0.999 —— 机械增压最"硬"。

0-100（V8 + 6sp，整车 2865 kg）：NA **9.45** / `turbo_std` **7.70** / `turbo_twin` **7.35** / `supercharger` **7.65**。
上一版单状态 + 全泄压是 7.85（turbo_std），现在 7.70——**抖动更明显、代价更小**。

**文档**：`powertrain.md` §3（字段表/三件对照/公式改两状态/换挡联动 + 实测）、`attachmentsdatasample.md`
（turbo 注释与对照表）、`new-physics.md`/`GUIDE.md`/`design.md` 字段清单都补了 `coast` / `shift drop`。
**验证**：`./gradlew build` BUILD SUCCESSFUL；turbo JSON 通过校验。
**待游戏内确认**：① 升挡时表针是不是"抖一下立刻回"而不是长塌；② 松油门再踩是否立刻有压（轴还在转）；
③ `shift drop` / `coast` 的手感调节范围。

#### 2026-11-22 修复 + 新增 — 下车动画里按 J 不再倒计时；载具打火/熄火状态

**① Bug：下车动画播放时按 J 还会起倒计时**
`updateDismountHold` 每 tick 数 `dismountHoldTicks`，满了就调 `RiderAnimations.beginGetOut()`。可是
`MODE_OUT` 播放期间**请求已经在路上了**（`RiderAnimations` 在 clip 最后一帧才发 `DismountVehiclePayload`），
再按住 J 就会每秒重新 `beginGetOut` 一次 → clip 从第一帧重播、`outSent` 被清掉 → **真正的下车被无限推后**。
修法：`updateDismountHold` 开头判 `RiderAnimations.isGettingOut(mc.player)`，是就清零计数并直接返回
（司机与乘客两个调用点都走这里）。

**② 新增：打火 / 熄火状态（`ignitionOn`）**

| 规则 | 实现 |
| --- | --- |
| 默认**熄火** | 字段默认 false；不从 NBT 恢复 |
| 坐上**驾驶座**自动打火 | `updateEngineStart()`：钥匙关 + 驾驶座有人 → `ignitionOn = true`、`startupTicksLeft = startupTicksTotal` |
| **换座不熄火** | 钥匙锁在"车上还有玩家"（`hasCrew()`，遍历乘客）而不是"驾驶座有人" |
| **无人自动熄火** | `!hasCrew()` → `ignitionOn = false`、`startupTicksLeft = 0` |
| 熄火后**转速归零** | `updateEngineSpeed` 在 `!isEngineRunning()` 时 `displayRpm = boost = turboShaft = 0`（**速度不动**） |
| 熄火后**停止耗油** | `updateFuel` 本来就以 `isEngineRunning()` 为门槛 ✓ |
| 熄火后**保持手刹** | 新入口 `handbrakeApplied(driver)` = `!ignitionOn \|\| isHandbrakeHeld(driver)`；地面/腾空/翻车三个分支都改走它 |
| **只有打火才亮灯** | `VehicleLightBloomRenderer.matches()` 开头 `if (!vehicle.isEngineRunning()) return false;`，并把 `driving` 条件简化为 `isEngineRunning()` |
| 引擎音效跟随点火 | `EngineSoundManager` 的门槛从 `hasDriver()` 改成 `isIgnitionOn()`（换座时引擎声不断） |

`isEngineRunning()` 现在是 `ignitionOn && startupTicksLeft <= 0 && !isEngineDamaged() && hasFuel()`——
不再要求"驾驶座有人"，所以只剩乘客时引擎继续怠速（钥匙还拧着，符合"无人=熄火"的定义）。

**关键点：仍然不需要新增同步字段。** `ignitionOn` 与倒计时都从**已同步的乘客列表**推导，两端在同一 tick 得出
同一结果——推力是驾驶端预测的物理量，状态不一致会造成速度分叉。

**文档**：`powertrain.md` §1.2 加了"打火/熄火状态"小节与对照表；`new-physics.md` §9 补"熄火强制手刹"；
`engine-sound.md` §2.4 的判定表改成按点火状态（含换座那一行）；`overview.md` 同步。
**验证**：`./gradlew build` BUILD SUCCESSFUL；jar 已覆盖。
**待游戏内确认**：① 召唤/落地后车是熄火的、灯不亮；② 坐上驾驶座按 `startup time` 打火（`start.ogg`），打火完才亮灯；
③ 按 X 换到乘客座引擎不断、再换回来不重新打火；④ 全员下车 → 引擎停、转速归零、灯灭、车被手刹按住不会溜；
⑤ 下车动画播放期间按住 J 不会重播动画。

#### 2026-11-22 新增 — 玩家自选座位（准心标记 + 强制换座 + 被赶者受击）

**需求**：玩家用准心挑座位。手能摸到（3 格）的座位在屏幕上用 `mark_down.png` 标出，离准心最近的那个换成
`mark_up.png`；此时右键载具坐进那一格。那格已经有人 → 标记变红，右键则**强制换座**：原乘客被赶下车
（播下车动画）、点击者上车（播上车动画），被赶者吃**一次近战伤害**（点击者的手持物品与效果生效）。
没有任何座位被点亮时右键**不上车**。动画选择：**两段动画同时进行，两个人都跟着载具走**。

**实现**

| 部分 | 落点 |
| --- | --- |
| 屏幕标记 | 新类 `entity/client/SeatMarkers`（屏幕空间 HUD 层，世界坐标投影 + 染红），挂在 `onRenderGunnerCrosshair` 末尾 |
| 座位世界坐标 | `VehicleWheelEntity.seatAnchorWorld(seat, partialTick)`（车壳倾斜 + −yaw + 插值位置，与乘客挂点同一套变换） |
| "离准心最近" | `VehicleWheelEntity.pickSeatNearCrosshair(level, player)`：**夹角**度量（屏幕距离 ∝ tan 夹角），客户端与服务端**共用同一个函数**，所以"标的"和"坐进的"永远一致 |
| 右键入口 | `interact`：无点亮 → `PASS`（不上车）；空座 → `seatPlayer`；有人 → `swapSeat` |
| 强制换座 | `swapSeat`：`clicker.attack(victim)`（完整近战：武器/附魔/暴击/蓄力/击退）→ 座位易主 → 两人**同时**播动画 |
| 两人同时挂在同一座位 | `SEATS` 值改成 `"<车主>[;<临时>...]"`：车主控制/占位，临时=正在被赶、仍随车走的乘客；`seatIndexOf` 两者都返回该座位，`passengerAt` 只看车主；`hasFreeSeat()` 为每个临时条目多算一个容量，整辆车坐满时用 `swapSeatPending` 单次放行 |
| 被赶者的动画 | `RiderAnimations.tickRider` 检测 `isBeingEjected` → 自己 `beginGetOut`；clip 最后一帧照旧发 `DismountVehiclePayload` → 服务端摘人（`isBeingEjected` 时先 `allowForcedDismount`，免得被按着 Shift 卡住） |

**为什么能"两个人同时跟着车走"**：老机制里 `RiderAnimations` 的 `get out` 是在**还骑着**的时候播的，
下车包在 clip 最后一帧才发。强制换座沿用这条路径：座位易主后，被赶的人仍以**临时条目**挂在同一座位上，
于是 `getPassengerAttachmentPoint` 照旧把他放在那一格、载具跑他就跟着跑；同时点的人已经是车主、也在车上。
两支 clip 并行播（一支往外、一支往里），播完才真正摘人。

**文档**：`m12-animation.md` 新增 §4.4（标记表、右键三分支、绑定格式、为什么能同乘）。
**验证**：`./gradlew build` BUILD SUCCESSFUL；jar 已覆盖。
**待游戏内确认**：① 3 格内标记出现、准心最近的那个换成 `mark_up`、有人的变红；② 空格上车（原"随便塞第一个
空位"已移除）；③ 强换时两人同时播动画且行进中不掉队；④ 伤害按手持武器结算（含击退）；⑤ 整辆车坐满时强换
依然能进（`swapSeatPending` 那条路径）；⑥ 被赶者在动画期间按 Shift 也能正常下车。

#### 2026-11-22 修复 — 乘客座的上车/换座镜头不再"瞬移"（只有驾驶座会滑）

**现象**：除了登上驾驶座，其它座位（自选座位后直接坐进去）镜头没有平滑过渡。

**根因（两处，缺一不可）**：

1. `VehicleVision.applySeat` 只在**相机类型真的变化**时才 `startBlend`。m12 的**所有**座位
   `vision.default` 都是 `"TP"`，站在地上本来就在第三人称，类型没变 → **根本不启动滑行**。驾驶座看起来
   "会滑"，是因为它还额外有 `advanced third-person offset`（见第 2 点的另一半）。
2. `CameraMixin` 的追尾分支要求座位**有 `advanced third-person offset`**（`chasePose` 走
   `SeatCameraAnchor.thirdPersonWorld` → 需要炮塔 `view.thirdPersonAnchor`；否则退回
   `vehicle.thirdPersonCameraAnchor`，而它只要座位没开 `advanced third-person` 就返回 null）。
   m12 只有驾驶座写了这个块，**所有乘客座都没有** → `chase == null` → 原代码直接 `return`，
   连滑行（`from.lerp(chase, progress)`）都跳过 → 相机瞬间跳到原版追尾机位。

**修法**：
- `applySeat`：每次上车 / 换座都 `startBlend`（不再以"类型变了"为前提）。两端重合时等于没动。
- `CameraMixin`：`chase == null` 时目标改成**原版这一帧的追尾机位**（`this.position`，`setup` 的 TAIL 上
  它已经是原版算好的），照样从旧机位插值过去。

**副作用检查**：滑行只在"上车 / 下车 / 换座"时启动（`tick()` 里按 `vehicle`/`seat` 变化触发），不会
在行驶中每帧抢相机；手动 F5 仍然取消滑行；`smooth time = 0` 的座位仍然硬切。
**文档**：`m12-animation.md` §4.3 补了两条（为什么类型不变也要滑、没有高级追尾锚点的座位怎么滑）。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 站在地上（第三人称）直接坐乘客座 → 镜头应平滑推过去；② 驾驶座 ↔ 乘客座按 X 互切也要滑；
③ 上下车仍然滑；④ 手动 F5 不被抢回。

#### 2026-11-22 调整 — 翻滚扶正力度加大（0.5/0.5/0.15 → 0.75/0.75/0.30）

**需求**："翻滚回正的力度再大点"。

**改法**：`ROLL_RIGHTING_GAIN_PITCH` 0.5→**0.75**、`ROLL_RIGHTING_GAIN_ROLL_NEAR` 0.5→**0.75**、
`ROLL_RIGHTING_GAIN_ROLL_FAR` 0.15→**0.30**（窗口 `NEAR_DEG` 45° 与 `DONE` 1° 不变）。

**离线探针**（`%TEMP%\panim\TumbleProbe2.java`，平地 + m12 `roll` 数据，v=15 m/s，17 组起始姿态/轴）：

| 指标 | 0.5 / 0.5 / 0.15 | 0.75 / 0.75 / 0.30 |
| --- | --- | --- |
| 侧滚自己回到轮子上 | 11/17 | 11/17 |
| 翻跟头自己回到轮子上 | 10/17 | 10/17 |
| 60° 侧滚停下的离水平角度 | 33.6° | **16.7°** |
| 180° 侧滚停下的离水平角度 | 16.2° | **0.0°** |
| 60° 翻跟头停下的离水平角度 | 31.3° | **15.8°** |
| 翻滚总行程（度，越大说明翻转越完整） | 120~181 | 94~189 |

即：**"抓回来"的次数不变，但每一次拉得更狠、停得更接近水平**——这正是"力度更大"该有的效果。

**上限**：0.85 以上开始出现副作用（部分姿态被**推过头**成倒扣，如 210° 翻跟头从 89° 变成 180°），
所以 0.75 是这一轮的推荐值；`1.0` 仍然会让车壳卡住不转（历史结论不变）。

**文档**：`new-physics.md` §3.3 的常量表与正文数字同步。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：翻滚时"被往回拉"的手感是否够，若还想更强在 0.75~0.85 之间微调（再往上会出现推过头）。

#### 2026-11-23 新增 — 牧师第 2 级卖柴油 / 汽油（8 绿宝石 1 桶，每轮 4 次）

**需求**："给村民牧师的第2级添加柴油和汽油的交易方式，8绿宝石1桶，单次最多交易4次"。

**实现**：新类 `VillagerTradeEvents`（`@EventBusSubscriber(modid = MODID)`），监听 `VillagerTradesEvent`，
`type == VillagerProfession.CLERIC` 时往 `getTrades().get(2)` 追加两条
`new VillagerTrades.ItemsForEmeralds(bucket, 8, 1, 4, 5)`（成本 8、数量 1、`maxUses` 4、村民经验 5）。
价格乘数取构造函数的默认 **0.05**（原版浮动，按需求保留）。

**服务器实机验证**（`runServer` + 临时 `ServerStartedEvent` 探针，探针已删除，日志为当时输出）：

```
[trade-probe] cost=minecraft:emerald x8 -> result=haloomnimotive:diesel_bucket x1 maxUses=4 xp=5 priceMultiplier=0.05 demand=0
[trade-probe] cost=minecraft:emerald x8 -> result=haloomnimotive:gasoline_bucket x1 maxUses=4 xp=5 priceMultiplier=0.05 demand=0
[trade-probe] cleric level-2 listings after event = 4
```

**关于"不一定两条都有"**（已知且按需求保留）：`Villager.updateTrades` 调
`addOffersFromItemListings(offers, listings, 2)`，每次升级只从该级数组里**随机抽 2 条**。牧师二级原有
2 条（3 金锭→1 绿宝石、1 绿宝石→1 青金石），加上这 2 条后共 4 条，抽中的组合概率：
**两条都有 1/6、只有一条 4/6、一条都没有 1/6**（即至少有一条 5/6）。另外已经升过级的老牧师不再重抽，
只影响新牧师 / 让它再升一级。

**价格**：`MerchantOffer.getModifiedCostCount` 按 `8 + floor(8 × demand × 0.05) + specialPriceDiff` 计算，
所以连续买又不补货会从 8 慢慢涨到 9~11；补货重置 `uses` 与声望/降价照常生效。

**文档**：`new-physics.md` §1 燃料段加了"燃料的来源"一条，`content.md` §3 燃料条目补了一句。
**验证**：`./gradlew build` BUILD SUCCESSFUL，jar 已重新生成（探针代码不在成品里）。
**待游戏内确认**：① 新刷的牧师升到 2 级后交易界面出现这两条（受随机抽取影响，可能只有一条）；
② 每条用满 4 次后变灰、补货后恢复；③ 价格随需求轻微上浮。
#### 2026-11-23 新增 — 起步打滑（动力过大）与上坡打滑合并成一条公式

**需求**："动力太大的车起步应该打滑，将打滑与上坡打滑写到一起"。

**根因（两处叠加）**：

1. `Powertrain.rpmAt(v, gear)` 把转速**下限钳在怠速**（800 rpm），静止时查到的是扭矩曲线的**首节点**
   （1000 rpm），只有峰值的 35%~84%（柴油 V12 只用到 **35%**）。于是 1 挡起步推力只有 0.4~0.9 g，
   **永远低于任何轮胎的上限**——真正"动力太大"的那部分扭矩从来没进过模型。
2. `LONGITUDINAL_GRIP_SCALE = 1.15` 当年就是为了"让出货载具恰好不打滑"定的系数（见 2026-10-08 的条目）。
   两件事叠起来，起步必然抓得住。

**改法（缺一不可）**：

1. **离合打滑起步**：`Powertrain.rpmUnderLoad(speed, gear, pedalDown)` =
   `1 挡 && 给油 ? max(rpmAt, launchRpm) : rpmAt`，`launchRpm = EngineCurve.torquePeakRpm()`；
   `driveAccelLaunching` / `driveAccelReverseLaunching` 走这个转速。**自限**：车速把转速拖过峰值后
   `max` 把控制权交回曲线（V8 6.0 m/s、柴油 V12 2.7 m/s、电动机 13.5 m/s）；**只作用于 1 挡 / R1**
   （离合只在静止起步时打滑）；**松油门不成立**。`forwardDriveAccel` / `reverseDriveAccel` 换用新入口，
   `updateEngineSpeed` 的接地分支也换成 `rpmUnderLoad`（仪表与引擎音跟着喷到峰值转速）。
2. **`LONGITUDINAL_GRIP_SCALE` 1.15 → 1.0**：`maximum lateral g` 写多少就是上限。履带仍 1.30
   （钢制履带不是充气胎，且 m808 的 200:1 会永远空转）。

判据一个字都没改（本来就是一条）：

```
推力 × 油门 + max(0, 重力沿坡分量)  >  mu × g × cos(θ)   →   wheelSpin，可传的力 = 上限 × 0.75
```

"起步打滑"只是这条公式里**坡 = 0** 的那个极端，所以两者现在写在 `grade.md` 同一节里。

**探针**（`tools/SlipProbe.java`，真实 `Powertrain` + 出货数据 + m12 底盘）：

起步推力（1 挡全油门静止，单位 g；"旧"= 怠速扭矩口径，"新"= 峰值扭矩口径）：

| 引擎 | 箱 | 旧 | 新 | 越野 0.8 | 街道 1.0 | 运动 1.5 | 竞赛 2.0 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `carengine_l4` | `trans_6sp` | 0.42 | 0.52 | 抓 | 抓 | 抓 | 抓 |
| `carengine_v6` | `trans_6sp` | 0.56 | 0.71 | 抓 | 抓 | 抓 | 抓 |
| `carengine_l6` | `trans_8sp` | 0.74 | 0.84 | 打 | 抓 | 抓 | 抓 |
| `carengine_v8` | `trans_8sp` | 0.90 | 1.07 | 打 | 打 | 抓 | 抓 |
| `carengine_v12` | `trans_12sp` | 0.89 | 1.38 | 打 | 打 | 抓 | 抓 |
| `dieselengine_l4` | `trans_6sp` | 0.80 | 1.04 | 打 | 打 | 抓 | 抓 |
| `dieselengine_v6` | `trans_6sp` | 0.81 | 1.24 | 打 | 打 | 抓 | 抓 |
| `dieselengine_l6` | `trans_6sp` | 0.81 | 1.45 | 打 | 打 | 抓 | 抓 |
| `dieselengine_v8` | `trans_8sp` | 0.85 | 1.89 | 打 | 打 | 打 | 抓 |
| `dieselengine_v12` | `trans_12sp` | 0.82 | 2.43 | 打 | 打 | 打 | 打 |
| `electricmotor` | `trans_ele` | 0.92 | 1.19 | 打 | 打 | 抓 | 抓 |

打滑的代价（平地全油门 0-100；"不滑"= 同车竞赛胎）：

| 胎 | 引擎 | 空转持续 | 空转结束车速 | 打滑 0-100 | 不滑 0-100 |
| --- | --- | --- | --- | --- | --- |
| 越野 | `carengine_v8` | 1.55 s | 9.1 m/s | 10.15 s | 9.45 s |
| 越野 | `carengine_v12` | 2.05 s | 12.1 m/s | 9.85 s | 8.80 s |
| 越野 | `dieselengine_v12` | 2.25 s | 13.2 m/s | 10.70 s | 9.50 s |
| 街道 | `carengine_v8` | 1.00 s | 7.4 m/s | 9.75 s | 9.45 s |
| 街道 | `electricmotor` | 2.50 s | 18.4 m/s | 3.60 s | 2.85 s |
| 竞赛 | `dieselengine_v12` | 0.35 s | 5.2 m/s | 9.50 s | 9.50 s |

上坡打滑门槛（1 挡 1.4 m/s 全油门；`0.0°` = **平地就已经在滑**）：V6+越野 5.1°、L4+越野 14.3°、
V8+竞赛 32.4°、柴油 V12 全绿 `0.0°`。完整矩阵见 `grade.md` §6.3。

离合打滑本身对 0-100 的贡献（不含轮胎，`timeToSpeed` 口径）只有 **−0.05 ~ −0.25 s**，所以这条特性
**几乎不改既有的加速手感**，改的是起步那一瞬间的抓地。

**文档**：`grade.md` §6 整体重写为"打滑：一条公式，两个来源"（6.1 上限 / 6.2 起步 / 6.3 坡道 + 矩阵 /
6.4 滑后抓地 / 6.5 画面音效 / 6.6 实测），§9.2 参数表、§10 公式、§11 验证清单同步；`powertrain.md`
§1.3（转速例外）、§1.4（与起步打滑的区别）、**§4.3 整节重写（0.8 g 填写规则退役）**、§7.2 的
"不做/可扩展"两张表同步；`new-physics.md` §4 与 §11.2（履带）；`attachmentsdatasample.md` 两处旧说明。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 越野胎 + V8/V12/柴油 1 挡地板油 → 轮子空转、胎烟、引擎吼、车速缓慢爬升；
② 同车换竞赛胎 → 只有柴油 V12 还会滑；③ 仪表在起步瞬间喷到峰值转速、随后被车速接管；
④ 松开油门立刻停止空转；⑤ 空转时打方向能原地转圈（甜甜圈）。
#### 2026-11-23 调整 — 异常提示从文字改回图标（四张专用 16×16）

**需求**："将燃油泄漏从文字提示改为图标"——给了四张图：
`fuel_lost.png`（燃油泄漏）、`engine_down.png`（传动故障）、`temp_high.png`（着火）、`ele_down.png`（电子设备损坏）。

**改动**：

- `HaloOmniMotiveClient.onRenderFaultHud` 不再 `drawString`，改成**竖排图标**：左边缘 x = 8、整体垂直居中、
  16×16 **1:1 不缩放**（GUI 采样是 nearest，非整数倍会让有的源像素占 1 px、相邻的占 2 px）、间距 3 px。
- 异常 → 图标（`FAULT_ICONS` 表）：

  | 异常 | 图标 |
  | --- | --- |
  | 着火 `FIRE` | `textures/hud/temp_high.png` |
  | 燃油泄漏 `FUEL_LEAK` | `textures/hud/fuel_lost.png` |
  | 电子设备损坏 `ELECTRONICS` | `textures/hud/ele_down.png` |
  | 传动系统损坏 `DRIVETRAIN` | `textures/hud/engine_down.png` |

- 四张图在 `preloadHudTextures()` 里预载（遍历 `FAULT_ICONS.values()`），故障出现的第一个 tick 不会闪紫黑格。
- 每张先画一层 **1 px 黑色剪影**（alpha 0.45）再画本体：原来那列文字带 drop shadow，这列图标同样压在世界上
  （雪地 / 岩浆 / 天空），只有红色本体在亮背景上会糊掉。
- 名称键 `haloomnimotive.fault.*` **保留**：维修界面（`VehicleScreen` 箭头条左侧）仍然显示"正在修的那个异常"的文字名。

**与 2026-10-30 的关系**：那一版用的是 32×32 图标（`textures/hud/fault/<id>.png`），当天按"只要文字不要图标"
删掉了；这轮按新画质恢复成图标。**16 而不是 32** 是因为这四张是 16×16 像素画，按原生尺寸画最清晰；
想放大只改 `FAULT_ICON_SIZE` 一个常量。

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 四个异常各自出现时左边缘出现对应图标（从上到下 = 修复顺序：着火 → 漏油 → 电子 → 传动）；
② 多个同时存在时垂直居中、间距均匀；③ 压在雪地/岩浆上仍看得清；④ 乘客也能看到；⑤ 维修界面里仍显示文字名称。
#### 2026-11-23 新增 — Shift 定速辅助（模拟"油门力度"，不是定速巡航）

**需求**："按住 shift 时自动稳定油门轴在允许范围内保持当前速度；shift+油门或刹车时不稳定速度，松开油门或刹车后以松开时的速度稳定；稳定启用时挡位字符前显示 `+`（当前速度比稳定低）/ `-`（比稳定高）。注意：按住 shift 时的稳定是模拟玩家控制油门力度，而不是让载具完全定速巡航。"

**实现**（`VehicleWheelEntity.updateCruiseAssist`，两端各自从已同步输入算，不需要新包）：

- 状态机：`Shift` 按住 && 无 W/S && 无手刹 && 引擎运转 → 接管；接管那一刻 `target = 当前车速`。
  手动（W/S/手刹）期间**每 tick 把 target 更新成当前车速** —— 所以"松开踏板就以松开时的速度稳定"
  不需要单独检测"松开"事件。松 Shift / 熄火 / 无人 → 关闭。
- 控制律用**前馈 + P**，不是积分器：踏板→推力→车速是双积分，`踏板 += k·误差` 会变成一个没有阻尼的
  振子。改成解出踏板：`pedal* = (want + drag + grade)/(thrust + drag)`，`want = 0.6 × 误差`，
  再按"踩 1.5 / 抬 4.0 踏板每秒"逼近（抬脚比踩脚快）。
- `thrust` 必须用**不含换挡断油**的值（新增 `fullPedalThrust`）。用断油后的值当分母时，每次换挡都会把
  可用推力读成 0、把踏板一路收到 0——探针显示车在每个挡位掉 2 m/s、20 s 都到不了目标。
- HUD：`gearLabel` 前加 `+`/`-`（`cruiseIndicator()`，死区 0.25 m/s ≈ 1 km/h 并记忆上一次符号，
  避免稳态时逐 tick 闪烁；接管瞬间正好相等不显示）。

**为此改动的物理（对键盘零影响）**：踏板现在是真正的 0..1 模拟量，所以
① `applyTractionLimit` 交出的推力 = `driveAccel × pedal`（以前只拿踏板判打滑、实际给全推力）；
② 驱动分支加 `− NATURAL_DECEL × (1 − pedal)`（踩满 = 0，全松 = 与滑行分支同一个 2.5 m/s²）。

**顺带修的蹲姿副作用**：Shift 是潜行键，原版 `Player.updatePlayerPose` 会让按住它的骑手变成
`Pose.CROUCHING`（眼高 1.62 → 1.27）。新建 `PlayerRiderPoseMixin`（`updatePlayerPose` 的 TAIL）把**我们
载具上**的蹲姿改回站立；潜行标志本身不动（服务端同步 + 阻止原版 Shift 下车都还要它）。船/矿车不受影响。

**探针**（`tools/CruiseProbe.java`，m12 + V8 + 8sp + 越野胎，2780 kg，20 Hz）：

| 场景 | 结果 |
| --- | --- |
| 45 km/h 平路接管（从踏板 1.0 开始） | 0.55 s 进入 ±1 km/h，超调 1.0 km/h，稳态踏板 0.376 |
| −10° / −5° / 0° / +3° / +6° / +10° | 全部误差 **0.00 km/h**，踏板 0.158 / 0.268 / 0.376 / 0.441 / 0.507 / 0.595 |
| 被撞到 5 km/h（目标仍 45） | 1.9 s 回到 30 km/h，9.7 s 回到 45 km/h，无超调、无打滑 |

**文档**：`new-physics.md` 新增 **§12**（状态机 / 控制律推导 / 物理改动 / HUD / 实测 / 常量 / mixin 说明）；
`powertrain.md` §1.3 补"油门是 0..1 模拟量"；`grade.md` §9.2 与 §10 的 `applyTractionLimit` 公式改为
`a·pedal`；`GUIDE.md` §4.3 与 §10 按键表、§11.2 调参速查。
**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 启动无异常，mixin 正常织入
（日志 `Mixing PlayerRiderPoseMixin ... into net.minecraft.world.entity.player.Player`）。
**待游戏内确认**：① 按住 Shift 不碰 W/S → 车速稳住、挡位前出现 `+`/`-`；② 按 W 或 S 期间辅助退出、
松开后以当时车速重新稳住；③ 上坡/下坡稳住时 `+`/`-` 的切换方向正确；④ 按住 Shift 时骑手不蹲、第一人称
视角不下坠；⑤ 倒挡里同样能用。
#### 2026-11-24 修复 — Shift 定速辅助"完全没反应"（原版会吃掉骑乘时的潜行位）

**用户反馈**："并没有起作用"。

**根因（不是逻辑写错，而是输入源根本读不到）**：第一版用 `driver.isShiftKeyDown()` 当"按住 Shift"。
但原版在骑乘时**会主动清掉这一位**：

- `Player.wantsToStopRiding()` 直接返回 `isShiftKeyDown()` → 一按住 Shift 就等于"想下车"；
- 客户端 `LocalPlayer.rideTick()`：`if (wantsToStopRiding() && isPassenger()) input.shiftKeyDown = false;`
  而 `LocalPlayer.isShiftKeyDown()` 返回的**就是这个字段**；
- 服务端 `Player.rideTick()` 在尝试下车后 `setShiftKeyDown(false)`，`ServerboundPlayerInputPacket`
  携带的也是被清掉的值。

所以按住 Shift 一两 tick 之后**两端读到的都是"没按"** → `held` 永远 false → 辅助从不接管；HUD 也没有
`+`/`-`。这解释了"完全没有反应"，也解释了为什么手刹（空格）没这个问题：`input.jumping` 不会被清。

**修法**：这一位自己管。

| 端 | 来源 |
| --- | --- |
| 客户端（预测） | `Options.keyShift.isDown()`（**物理按键**，原版清理碰不到），在新增的 `ClientTickEvent.Pre`（**早于实体 tick**，所以同一 tick 的预测就用上）写进 `VehicleWheelEntity.cruiseKey` |
| 服务端（权威） | 新动作 `VehicleActionPayload.CRUISE`（`key` = `"1"`/`"0"`），只在**状态变化**或**换车**时发一次；
  处理器只接受"发件人 == 当前 `getControllingPassenger()`" |

`cruiseKey` 是普通字段（本类不能再加 `SynchedEntityData`）；没有驾驶员时 `updateCruiseAssist` 会清它，
避免"上一任司机的按住状态"传给下一任。

**验证**：`./gradlew build` BUILD SUCCESSFUL；`runServer` 启动无异常（`Done (0.845s)`、数据包正常加载）。
**待游戏内确认**：① 按住 Shift 不碰 W/S → 挡位前出现 `+`/`-` 且车速稳住（这一条是整条特性的开关，
   出现 `+`/`-` 就说明按键到位了）；② 按 W 或 S 期间 `+`/`-` 消失、辅助退出；③ 松开 W/S 后重新稳住；
④ 松开 Shift 后 `+`/`-` 立刻消失。
#### 2026-11-24 改行为 — Shift 从"稳速度"改成"踩住油门"，HUD 标记改成速度两侧的 `-`

**需求**："现在改为踩住这个速度，由于甩尾、上坡等掉速度或下坡等加速度将不再自动升或降回去；并且把仪表盘的 +/- 改为在速度数字前后的 '-'，只要按下 shift 就显示，shift+油门或刹车也显示。"

**改法**：

1. **控制律从"速度反馈"改成"油门保持"**：接管那一 tick 解一次
   `pedal* = (drag + grade) / (thrust + drag)`（`thrust` 用不含换挡断油的 `fullPedalThrust`），
   然后 `cruisePedal` **冻结**——坡变、速度变，踏板不动。上一版的 `CRUISE_SPEED_GAIN` /
   `CRUISE_SLEW_UP` / `CRUISE_SLEW_DOWN` / `CRUISE_HUD_BAND` / `cruiseTarget` / `cruiseSign` / `cruiseIndicator()`
   **全部删除**（反馈正是这次要取消的东西）。
2. **接管时直接吸附**到解出的踏板，不做缓动：没有反馈之后，缓动期间那 0.25 s 的欠油门会**永久**损失速度
   （探针实测：缓动版在平地接管 45 km/h，最后稳定在 **43.9** 回不来；吸附版稳定在 **45.00**）。
3. **HUD**：挡位前缀的 `+`/`-` 移除；改为**速度读数两侧各一个短横**（`-45-`），由 `isCruiseKeyHeld()`
   驱动，所以**按住就显示**、`Shift+W`/`Shift+S` 也显示、松开立刻消失。读数居中绘制，可用横向空间
   26 px（三位数 + 两侧短横正好 26 px），所以数字大小不变，只有更离谱的值才等比缩小（`SPEED_TEXT_MAX_W`）。

**探针**（`tools/CruiseProbe.java` 按新律重写）：

| 场景 | 结果 |
| --- | --- |
| 平地接管 45 km/h | 踏板 **0.376**，6 s 后仍 **45.00 km/h** |
| 接管后坡度改成 −15/−10/−5/0/+5/+10/+15°（踏板不动） | 15 s 后 135.26 / 98.66 / 67.54 / 45.00 / 30.50 / 23.38 / **0.00** km/h |
| 在 −10/−5/+5/+10° 上接管、随后变平 | 踏板 0.158/0.268/0.485/0.595 → 变平后 0.00 / 20.29 / 63.39 / 82.20 km/h |

也就是说"接管那一刻的地形决定了脚踩多深"，之后**不再修正**——正是这次要的行为。

**文档**：`new-physics.md` §12 整节按新律重写（12.2 公式与"为什么解一次"、12.4 HUD、12.5 实测、12.6 明说
没有可调常量了）；`GUIDE.md` §4.3 / §10 按键表 / §11.2 同步。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 按住 Shift 不碰 W/S → 速度读数变 `-45-`、车速稳住；② 上坡掉速/下坡加速时
`-` 仍在、速度**不回来**（这是本次的核心）；③ Shift+W / Shift+S 时 `-` 照样显示但辅助不介入；
④ 松 Shift 后恢复成纯数字。
#### 2026-11-24 新增 — 挡位字符前的换挡临近标记（换挡转速前后各 5%）

**需求**："在升/降挡转速的前/后 5% 的时候在挡位字符前方加上 '+'/'-'。"（= 以换挡转速为基准，**前后各 5%**）

**实现**：

- **升挡侧**：`|rpm − shiftUpRpm| <= shiftUpRpm × 5%` → 挡位数字前加 **`+`**（`+3`）。`shiftUpRpm` 就是
  `Powertrain.shiftUpRpm()`（功率峰值，§2.3），和已有的"换挡前红白闪烁"同一个基准。
- **降挡侧**：新增 `VehicleWheelEntity.getShiftDownRpm()`：

  ```
  downshiftRpm = shiftUpRpm × totalRatio(gear) / totalRatio(gear − 1)
  ```

  即"降到低一挡的那条车速，用**当前挡**的齿比读出来的转速"（`gearFor` 在车速掉到低一挡升挡车速时降挡）。
  当 `|rpm − downshiftRpm| <= downshiftRpm × 5%` 时加 **`-`**（`-4`）。**两侧都要**是有意的：带挡减速时有 1 s 降挡保持，转速可能**低于**降挡点却还在这个挡里，那段时间也该显示 `-`。
- 标记读的是**显示转速**（partial tick 插值，和指针同源），所以跟着指针出现/消失，不按 20 Hz 跳。
- R / N / 无动力总成 / 静止（< 0.5 km/h）不带标记；**最高挡不出 `+`（没有可升的挡，红白闪烁保留）、1 挡不出 `-`**（`getShiftDownRpm()` 在 1 挡返回 0）。
- 两条带子不会重叠：同一挡里 `-` 的上界（≈0.88×shiftUp）远低于 `+` 的下界（0.95×shiftUp）。

**探针**（`tools/ShiftMarkProbe.java`，真实 `Powertrain`）：

| 组合 | 挡 | 升挡 km/h | 降挡 km/h | `+` band (rpm) | `-` band (rpm) |
| --- | --- | --- | --- | --- | --- |
| V8 + 8sp（shiftUp 4925） | 2 | 32.7 | 26.7 | 4679..5171 | 4018..4219 |
| | 5 | 65.4 | 54.8 | 4679..5171 | 4126..4333 |
| | 8 | 123.6 | 96.6 | 4679..5171 | 3846..4039 |
| 柴油 V8 + 12sp（shiftUp 3650） | 2 | 22.9 | 19.8 | 3468..3833 | 3160..3318 |
| | 12 | 96.4 | 83.6 | 3468..3833 | 3166..3325 |

**文档**：`powertrain.md` §6.1（HUD 那一节，与红白闪烁写在一起）、`GUIDE.md` §10 的 HUD 说明。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 拉到接近换挡点时挡位数字前出现 `+`，换挡后消失；② 松油门掉转时在降挡点上方出现 `-`；
③ 两条标记与红白闪烁的时机基本重合（汽油机 shiftUp ≈ redline，窗口本来就几乎一样）。
#### 2026-11-24 翻滚 — 扶正力再加大 + "底面回到探测面且翻不动"时立刻收平（带 G 冲击）【收平部分已回退】

**需求**："翻滚时让载具力回来的力应该再大点，并且载具在底面成为探测面之后如果此时翻滚速度*1.5不足以将载具掀翻时就应该让载具立刻回正并且有悬挂回弹效果。"
追问后确认：判据用"角速度 × 1.5 s = 还能转过的角度" vs "重心平衡角"；"立刻回正" = **当 tick 归零**；
"回弹" = **直接塞进现有的 `angle per g` 车身倾斜**，并且**对应 G 要真的存在**（可能带出侧滑）。

**改动**：

1. **扶正增益 0.75/0.75/0.30 → 0.90/0.90/0.40**。探针（每轴 17 组起始姿态、15 m/s）：
   侧滚抓回 11/17、翻跟头抓回 10/17（与 0.75 完全一致），但"被接住后的残余倾角"从 16.7°/15.8° 降到
   **7.9°/7.5°**；1.00/1.00/0.50 会开始把车壳推过头（侧滚 10/17、翻跟头 180° 变倒扣），所以 0.90 是上限。
2. **新增收平判定**（`VehicleWheelEntity.tumbleCannotFlip` / `settleTumble`）：
   - 条件：`rollMode == ROLL_OVER` + 本 tick 探测面 == 底面 + `|rate| × 1.5 < 平衡角 − 当前倾角`（两个轴都不够）；
   - **平衡角不写死**：`atan(半宽 / 重心高)`，取自同一块 `roll` 棱柱 → m12 侧滚 69.6°、前后 77.8°；
   - 动作：`visualPitch/Roll` 当 tick 归零、贴回地面、`rollMode = ROLL_NORMAL`、`flashHullState()` 立刻同步给远端。
3. **冲击走现有 G 倾斜**：收掉的角度 × 35%（上限 8°）→ 用 `tiltDegPerG()` 反算成 g（m12 约 1.3 g），
   写进 `updateGForces` 的 `signedLatG` / `longG`，8 tick（0.4 s）半正弦衰减——所以车身倾斜、HUD、远端同步
   用的是同一对 G，没有新增"垂直偏移"那套渲染改动。
4. **G 不是纯视觉**：同一瞬间按角度给车体一次真实速度冲量（`0.035 m/s/°`，上限 1.8 m/s，< 4° 不给），
   方向 = 车壳倒向那侧，加在 forward/lateral 上、交给 `updateLateral` 的抓地上限处理 → 冲量大就**突破抓地侧滑**。

**探针**（`%TEMP%\panim\TumbleProbe2.java` 加了同一条规则）：**被抓住的姿态现在全部停在 0.0°**
（之前 7.9~16.7°），抓回次数不变、没有"收平时被推过头"的新案例。

**文档**：`new-physics.md` §3.3（增益表 + 探针对比表）与新增 §3.4（收平判定 / G 冲击 / 侧推）。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 翻车后车壳回到轮子上、还在滑但已翻不过去时**啪一下水平**并晃一下（不是慢慢滚着停在十几度）；
② 收平瞬间能看到车身朝倒向那侧**甩一下**，必要时**侧滑/甩尾**；③ 高速侧滚该滚的还是会滚（没有被提前收平）；
④ 顶挡/1 挡的换挡标记、Shift 速度两侧 `-` 不受影响。
#### 2026-11-24 攀爬判定放松 — 用"这一 tick 有没有爬升"当闸门，别再把踏步当墙【已回退】

**需求**："把攀爬判定改松点，很多能爬上去的坡会触发碰撞。"（先出方案，确认后"试试"= 做 A + C）

**根因**：原版 `maxUpStep` 踏步的做法是"水平被挡 → 抬整车 → 继续走水平"，抬完之后那段水平**仍然被削短**，
所以爬坡时 `horizontalCollision` 每 tick 都为真；旧判据只看"水平位移变短了多少"（`achievedH < 0.5 × intendedH`），
而踏步**必然**削短水平位移 → 能爬的坡被判成撞墙（火花 + 撞击声 + 掉血），并且每 tick 触发
`clampVelocityToWall` 把朝坡的速度清零（爬坡发闷掉速）。判据里**没有任何"我确实爬上去了"的证据**。

**改动**（`VehicleWheelEntity.runPhysicsAndMove`）：

1. **爬升闸（核心）**：`move()` 前记 `oldY`，之后 `climbed = getY() - oldY`；`climbed > CLIMB_STEP_EPS(0.02 格)`
   → 判定"骑上了一级台阶"，**跳过整个墙体处理**（不清速度、不 wallSliding、不火花、不伤害），`blockedTicks` 归零、
   `wasInCollision` 归零（保住之后真墙的上升沿）。竖直位移里只有重力向下，所以向上增益只可能来自踏步。
2. **持续闸**：没爬升的阻挡要连续 `COLLISION_HIT_TICKS = 2` tick 才算撞击（单 tick 磕碰不算）。
   天花板撞击 `upCollision` 仍然即时生效。
3. **比例闸放宽**：`COLLISION_HARD_BLOCK` 0.5 → **0.75**（只作为"没爬升"情况的第二道防线）。

**副作用 / 取舍**：一边爬坡一边擦侧墙时那一 tick 不出火花（爬升停下后照常出）；真墙仍然 1~2 tick 内触发。
**几何范围**（m12，`hitbox` 2.5 → 半长 1.25）：踏步需抬升 ≈ `1.25 × tanθ` → 越野胎 `maxUpStep 2` 格约 **58°** 以内、
街道/运动胎（1 格）**38.6°**、竞速胎（0.5 格）**21.8°**；更陡的坡照样判墙（真爬不上去）。

**文档**：`new-physics.md` §4.2 整节重写（三道闸 + 为什么爬升是可靠证据 + 几何范围表）。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 之前会误报的土坡/路沿现在**不冒火花、不掉血、也不发闷**；② 正面撞墙 / 撞 2 格以上高出
轮胎上限的墙**仍然**冒火花掉血；③ 爬坡速度不被"滑墙"吃掉；④ 顶到天花板/悬空物仍然即时撞击。
#### 2026-11-24 回退 — "躺着开"：撤掉"立刻收平"与"攀爬闸门"两套改动，回到已知可用状态

**现象**：车出现"躺着开"（车壳躺着却还能开），并且原来的"能爬的坡误报撞击"并没有解决。

**处理**：把最近两批改动**整条撤回**，只保留明确要过的"扶正力加大（0.75/0.75/0.30 → 0.90/0.90/0.40）"：

1. 回退 **收平判定**：删掉 `tumbleCannotFlip` / `settleTumble` / `stepSettleImpact` / `balanceAngleDeg`、
   `ROLL_SETTLE_*` 与 `SETTLE_*` 常量、`settleAmp*/settleLatG/settleLonG/settleGTicks/settleSlide*` 字段、
   `updateVisualTilt` 里的收平分支与 `stepSettleImpact()` 调用、`updateGForces` 里的 G 叠加、
   轮式/履带两条物理路径里的"侧推"注入。翻滚回到"摩擦翻滚 + 扶正力矩 + 停在原地，右键 1.5 s 扶正"。
2. 回退 **攀爬闸门**：删掉 `CLIMB_STEP_EPS` / `COLLISION_HIT_TICKS` / `blockedTicks` / `oldY` / `climbedStep`，
   `COLLISION_HARD_BLOCK` 回到 **0.5**，碰撞判定回到"水平位移丢失 ≥ 50% + 上升沿"。
3. 文档同步：`new-physics.md` §3.3 去掉 settle 常量与 §3.4 整节；§4.2 恢复原文并注明"试过、已回退、待重新分析"。

**验证**：`./gradlew build` BUILD SUCCESSFUL；代码里已无 `settle*` / `climbedStep` / `blockedTicks` 残留。

**下一步（重新分析"躺着开"）**：可驾驶与"躺着"的矛盾只可能出在
① `rollMode` 与视觉姿态不一致（`updateRollMode` 在**空中**和**服务端镜像**两条路径上根本不跑）；
② `hullFlipped()`（实时探测面）判成"没翻"；
③ 纯渲染（模型/骑手姿态）。
需要二分确认：回退后的版本**是否还躺着开**——还在，则是既有问题，加一行 `rollMode/face/visualPitch/Roll/hullMirrorTicks/airborne/hullGrounded` 日志定位；
不在了，则确认是这两套改动之一，再分批单独加回（先加力，再加收平），每次进游戏验一次。
#### 2026-11-24 斜对角爬坡误报撞击 — 对角踏步补丁（物理）+ 撞击反馈闸门

**需求**："高速沿方块斜对角爬坡时会错误触发撞击"；确认后选择"两步一起做"。

**根因**：原版 `Entity.collide` 的踏步在两轴同时被挡时**会**触发（`xBlocked || zBlocked`），但它"抬整车 +
重试 dx/lift/dz"的搜索在**方块棱角**上失败（抬起来仍被相邻那一列挡住）→ 子步被削短 → ① 掉速、
② `wallSliding` + `clampVelocityToWall()`（发闷）、③ `achievedH < 50%` 判成 `hardHit`（火花/掉血）。

**改动 1（物理）：`moveWithStepAssist(piece)`**
- 子步水平只做到 < 90% 且车有地面支撑时，用 `0.08/0.2/0.45/0.9/1.6` 格由小到大抬起来重试这一小步，
  **只有真把水平位移找回来（≥97%）才保留**；否则还原位置并补一次原来的 `move()`（保证碰撞标志描述最终位置）。
- 安全性：树/墙抬起来也不会让水平变好 → 全部失败 → 还原，**车绝不比原版多爬一寸**（上限仍是 `maxUpStep`）；
  抬升量由小到大，最终离坡面最近（最小 0.08 格）。
- 效果：`achievedH ≈ intendedH` → `computeWallSides` 不再判"被挡" → **速度不再被钳制**（发闷一起解决）。

**改动 2（纯反馈）：`climbedStep` 闸门**
- `climbedStep = getY() - oldY > 0.02`，只用在 `if (!wasInCollision && hardHit && !climbedStep)`；
- **`wallSliding` / `clampVelocityToWall()` / `COLLISION_HARD_BLOCK = 0.5` 完全没动** —— 与上次失败尝试的
  关键区别：上次把"爬升"也用来跳过速度钳制，结果车顶着树干被踏步送上去，出现"车头朝上/躺着开"。

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 高速斜对角爬块状斜坡**不再火花/掉血**、也不再被卡一下；② 正面撞墙/撞树**照样**挡停 +
火花掉血，且**不会**再出现被送上树（车头朝上）；③ 1 格台阶/路沿照常上；④ 2 格以上墙照常挡；⑤ 爬坡时车壳
不抖、不弹跳（抬升量最小 0.08 格）。
#### 2026-11-24 复查 — 删掉"爬升反馈闸门"，修好"头顶方块被当地面"和"抬升撞天花板"

**用户新发现**：① 躺着开 = **车顶上方有方块**；② 手感怪 = **被判定成爬坡**。

**检查结论与本轮处理**：

1. **删（没必要）**：`climbedStep` / `CLIMB_STEP_EPS` / `oldY` 这套"爬升只用于反馈"的闸门**整条删除**。
   踩踏补丁把斜对角那一路的水平位移找回来了，真正的墙本来就会失败——这道启发式不再需要，碰撞路径回到
   "纯几何（`achievedH < 50%`）+ `wasInCollision` 上升沿"，没有任何"爬坡"判定参与。
2. **修（真正的问题 A）**：姿态拟合的探测射线从探测点上方 2.5 格往下打，**车壳正在钻的低天花板/树冠会
   被打在顶面**上，读回成"高出基准好几格的 ground"，`want[k] = g` 于是把车壳抬到方块顶上（视觉上躺着/立着，
   物理仍是平放箱子 → 还能开、手感怪）。现在加了上限：
   `highestGround = base + maxUpStep() + 0.1`，**高于它的"地面"按天花板处理**（用基准面）——只有轮胎真能
   骑上去的高度才会被抬上去。悬挂/下坡/贴地三支不变。
3. **修（问题 B）**：`moveWithStepAssist` 每次抬升前加 `level().noCollision(box.move(0, lift, 0))`，
   **绝不允许把车壳抬进方块**；抬不动直接放弃（更大的抬升只会更糟）。这同时也是"低天花板下不会硬顶"的保险。

**验证**：`./gradlew build` BUILD SUCCESSFUL；无 `climbedStep`/`CLIMB_STEP_EPS`/`oldY` 残留。
**待游戏内确认**：① 斜对角爬块状斜坡不再误报撞击、也不再被卡一下；② **开到低天花板/树冠/悬空方块下面**时
车壳不再被抬到方块顶上（不再"躺着开/立着开"），手感正常；③ 正面撞墙/撞树照常挡停 + 火花掉血；
④ ≤maxUpStep 的台阶照常爬、>maxUpStep 的墙照常挡。
#### 2026-11-24 翻滚扶正 — 推力改为按**车速**驱动，不再按翻滚角速度

**需求**："翻滚时使车子回正的力还是太小了，我推测是车子没有滚动起来的原因，将影响因素从翻滚速度改为速度。"

**改法**（`VehicleWheelEntity` 的摩擦翻滚分支）：

1. 新增 `ROLL_RIGHT_RATE_PER_MPS = 20`（每 m/s 给多少 "/s" 推力）与 `ROLL_RIGHT_MAX_RATE = 240`（12 m/s 触顶），
   扶正力矩用 `rightRate = min(240, speed × 20)`；**翻滚本身仍用原来的 `rate`**（车壳随行进方向滚）。
   - 3 m/s 以下与旧版等价（那个区间 `rate` 本来就 ∝ 速度）；以上继续线性增长，到 12 m/s 是旧版的 **4 倍**
     （翻跟头 2.7 → 10.8 °/tick）。
   - 关键：车壳**没在真转**时（地面拟合架住、接触棱没咬住、姿态恰好平），旧版推力随 `rate → 0` 一起消失；
     现在只看车速，**还在滑就还有推力**。
2. `rightingStep(angle, push)` → `rightingStep(angle, push, pastQuarterSign)`：**过了 90° 就沿它正在滚的方向
   继续推**。原因：从 1/4 圈往上"推回去"和"推过去"路程一样，旧逻辑用 `wrapDegrees` 选边、在**正好 180°** 处
   符号翻转 —— 推力一变大，180° 就变成一个稳定的"倒扣停车位"（探针实测：180/195/210 全部停在 180°）。
   现在过 90° 沿翻滚方向推，车壳把这一圈滚完、从另一侧落到轮子上（`mag >= 90` 连 90° 边界一起收进来）。

**探针**（`%TEMP%\panim\TumbleProbe2.java` 同步为"按速度 + 过 90° 顺滚"，每轴 17 组起始姿态、15 m/s）：

| 版本 | 侧滚抓回 | 翻跟头抓回 | 60° 侧滚残余 | 60° 翻跟头残余 |
| --- | --- | --- | --- | --- |
| 0.75/0.75/0.30 | 11/17 | 10/17 | 16.7° | 15.8° |
| 0.90/0.90/0.40（只加增益） | 11/17 | 10/17 | 7.9° | 7.5° |
| **+ 推力按速度 + 过 90° 顺滚** | **17/17** | **17/17** | **2.9°** | **1.0°** |

**代价**：只要车还在动，翻滚最终都会自己回到轮子上（不再是"停在哪算哪"），最大滚过 275° 才归位——是"滚完一圈"
而不是"原地弹回"。想弱一点就降 `ROLL_RIGHT_RATE_PER_MPS` / `ROLL_RIGHT_MAX_RATE`。

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 侧翻后车壳明显更快被拉回、不再"躺很久/停在哪算哪"；② 倒扣（180°）不会卡住不动，会继续滚一圈
回到轮子上；③ 翻滚动作仍然看得见（不是瞬间立正）；④ 停下后仍然保持姿态，右键 1.5 s 扶正那条路不变。
#### 2026-11-24 修 — 侧躺直着滑时完全没有扶正力（推力不再乘方向系数）

**现象**："侧着翻倒，载具不翻滚，向前滑行，载具没有回正的趋势。"

**根因**：扶正推力除了看 `rightRate`（上一轮已改成按车速），**还乘了一份方向系数**：

```java
rightRoll = rollGain * |side| * rightRate * DT;   // ← |side| 是问题
```

`side` 是速度在**车体侧向**的分量。车壳侧躺着、沿**车头方向**直着滑时 `side ≈ 0` → **roll 推力恰好为 0**，
同一时刻 roll 的翻滚也 ∝ `|side|` 所以也不转 —— 于是"不翻滚、一直滑、没有回正的趋势"。pitch 轴拿到了推力，
但它推的是一个本来就平的轴（`rightingStep` 里有 1° 死区），修不了侧倾。

**改动**：

1. **推力大小只跟车速走**，不再乘 `|along|` / `|side|`。哪个轴真的歪了由 `rightingStep` 逐轴判断（离水平 < 1°
   返回 0），所以不会去推平的轴，也不会漏掉歪的轴。
2. `rightingStep` 的**方向**规则细化为：
   - 0~90°：朝最近的整圈代表（0/360）推；
   - **过了 90°**：只有该轴**确实在翻滚**（方向系数 > `ROLL_RIGHT_TIE_MIN_FACTOR = 0.3`）才沿它正在滚的方向
     继续推；只是滑动（`|side| ≈ 0`、侧躺直着滑）则走**最短路径**回正。否则 `wrapDegrees` 在正好 180° 处
     符号翻转，推力一大就变成"倒扣停车位"。

**探针**（`%TEMP%\panim\TumbleProbe2.java` 同步）：**侧滚 17/17、翻跟头 17/17** 都回到轮子上，
60° 残余 **2.9° / 1.0°**（之前侧滚 11/17）。

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 侧躺后**直着往前滑**也会被拉回正位（这次的核心）；② 侧躺横着滑时仍然会边滚边回正；
③ 倒扣不会停在 180°；④ 停稳（< 1 m/s）后仍保持姿态、右键扶正照旧。
#### 2026-11-24 修 — 翻倒正回后被切断动力、"转速归零"两秒

**现象**："载具翻倒之后正回来为什么会被切断动力直到转速归零再恢复正常。"

**链路**（代码追踪）：
- `isEngineRunning()` = 钥匙 ON + 打火完成 + 引擎未损坏 + 有油。只有它成立才有推力、才有转速；它不成立时
  `updateEngineSpeed()` **直接把 `displayRpm` 置 0**——所以"转速归零"= 引擎没在运转，不是慢慢掉下来的。
- 钥匙 OFF 时 `handbrakeApplied()` 会**强制手刹** → `acceleratorPedal` 返回 0 → **动力被切断**，踩油门也不响应。
- 恢复路径只有"重新打火"：`startupTicksLeft = startupTicksTotal`。`carengine_v8` / `dieselengine_v8` 写的是
  `"startup time": 40` = **40 tick = 2 秒**，期间转速恒为 0、推力为 0——与现象完全吻合。
- 唯一把钥匙关掉的代码是 `updateEngineStart()` 里的 `if (!hasCrew())`，也就是**乘客列表为空**。

**根因**：`hasCrew()` 判断 `getPassengers()`，而旧代码**一 tick 没人就关钥匙**。翻滚过程正是座位/骑乘状态被
反复重写的时刻，乘客列表出现**一次瞬时为空**，钥匙就关一 tick、下一 tick 再打开——"再打开"等于**重新打火 2 秒**。
所以看起来像"翻车后引擎被打坏/要等转速归零"，实际是白白重新启动了一次。

**改动**：`KEY_OFF_EMPTY_TICKS = 10` —— 连续 10 tick（0.5 s）都检测不到乘员才关钥匙。瞬时抖动不再触发重新打火；
真下车仍在 0.5 s 后熄火（并照旧强制手刹）。

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 翻倒再正回来**立刻**就能给油（不再 2 秒死油门、转速不钉在 0）；② 正常下车后引擎仍会熄火
（0.5 s 内），再上车仍会打火（设计行为）；③ 听不到多余的启动声。

#### 2026-11-24 修 — 1 格深的坑在对面"撞墙"（踏步统一为一条路径 + 抬升后落面）

**现象**："载具在开过一个一格深的坑时会在原本能攀爬的坑对面触发碰撞。"

**根因**：车越过坑沿时**腾空**（`onGround()` false，下落也没被挡），而原版 `Entity.collide` 的踏步条件正是
`onGround() || 下落被挡` —— 两条都不成立，**原版踏步根本不尝试**；唯一能接手的是空中专用的
`airborneClimbLift`，但它的触发条件狭窄、还要求"抬起来后完全不碰任何方块"，坑沿处恰好卡在极限 → 这一 tick
不抬 → 水平位移被挡 → `achievedH ≈ 0 < 50%` 判 `hardHit`（火花 + 伤害 + 撞击声）+ `clampVelocityToWall()`
把速度清零 → 车在坑对面撞停。

**改动（A + B）**：

1. **A：一条踏步路径** —— 删掉 `airborneClimbLift`（以及它的调用点、`CLIMB_STEP` 与 `VoxelShape` 导入），
   `moveWithStepAssist` 去掉"必须着地"的闸门，**地面和空中都走它**；抬升阶梯补到
   `{0.08, 0.2, 0.45, 0.9, 1.6, 2.0}`（上限仍是 `maxUpStep`）。安全规则不变：
   抬升前 `noCollision` 检查、**只有把水平位移找回来（≥97%）才保留**、失败则还原并补一次原来的 `move()`。
2. **B：抬升后落面** —— 保留抬升后追加 `move(0, -lift, 0)`（碰到地面即停，不会穿下去），让 `onGround()` 同一
   tick 成立。否则车壳会悬浮 2~3 tick，而腾空分支**切断推力**，等于每上一级台阶都丢掉几 tick 动力，陡坡就爬不动。

**没动的**：`wallSliding` / `clampVelocityToWall()` / `COLLISION_HARD_BLOCK = 0.5` / 火花与伤害的上升沿 —— 物理墙
响应一个字没改，这次只改"这一步抬不抬得起来"。

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 高速开过 **1 格深坑**，对面 1 格坎直接爬出，**不冒火花、不掉血、速度不被清零**；
② 低速同样能出；③ 2 格深坑（越野胎上限内）能出，3 格以上撞停（正确）；④ 正面撞 3 格墙 / 撞树照常撞停 + 火花，
不会被送上树；⑤ 斜对角爬方块坡保持上一轮效果；⑥ 爬坡不再出现"上一级台阶掉一次速"。
#### 2026-11-24 翻滚 — 斜坡上会一路滚到山脚 + 悬空那侧被压下去

**需求**：①"斜坡翻车后载具应该继续向山脚滚下去，而不是翻到一半不动了"；②"载具处于地面时若探测面非水平且被抬起的一边两个探测点没接触地面时，载具应该有将被抬起边向下压的趋势（不是去吸附地面）"。

**① 为什么停在半路**：翻滚由速度驱动（`ω = min(60, deg(v/r) × 0.5)`），而翻滚分支里只有 `speed -= ROLL_SLIDE_FRICTION × DT`（6 m/s²）——**没有重力沿坡分量**，速度衰减到 0 就停；而且 `terrainPitch/Roll` 只在 `face == FACE_BOTTOM` 时更新，车躺着时**根本没有坡度信息**。

**改法**：

1. `updateRollSlope()`（新）：每 tick 用**当前探测面那 4 个探测点**里打到地面的点拟合平面（每个面是平行四边形，用两对中点连线当该面自己的前/右方向，对任意面成立）→ 得**下坡方向**与坡角；有效点 < 3 视为无支撑。
2. 翻滚分支：`friction = θ ≥ 6° ? ROLL_ROLL_FRICTION(0.5) : ROLL_SLIDE_FRICTION(6.0)`，然后
   `speed += g·sinθ·0.6·DT`，并把 `velocityYaw` 缓慢转向下坡方向（1.2 s）。翻滚继续由 `ω = v/r` 从速度得到 ——
   重力和翻滚是**同一条滚动约束的两个方向**，不是两个反馈环。
   - **摩擦必须分开**：6 m/s² 比任何坡上的重力分量都大（`g×0.6` ≤ 5.9），只留它残骸在坡上永远不会动。
   - **不朝墙发力**：`wallSliding` 且下坡方向指向被挡侧时不加推力。
   - **停留门**：θ < 6° 且速度很小 → 速度清零（平地/极缓坡才能真正停住）。
3. **悬空侧下压**：同一侧的**两个**探测点都没有地面（判据同 `allProbesSupported`）→ 给该侧 `ROLL_HANG_PUSH_DEG = 3.5°/tick`
   的**额外姿态步进**（前悬空压车头、左悬空压左侧…），方向与拟合目标一致，**只转姿态、不平移、不吸附**；
   只在**正立**时生效（已翻过去交给重力力矩，叠加会翻倍翻滚速度）；只有一个点悬空仍走 `ROLL_HANG_STEP = 2°/tick`。

**探针** `tools/RollSlopeProbe.java`（20 Hz、40 格坡、20 s）：

| 坡度 | 静止起步 | 已以 8 m/s 在滚 |
| --- | --- | --- |
| 0~5° | 立刻停住 | 平地约 5 格后停；5° 能到山脚 |
| 6° | 20 s 走 23.6 格、末速 2.33 m/s | 到山脚 |
| 8° | **15.8 s 到山脚、末速 5.05 m/s** | 到山脚 |
| 10/20/30/45° | 12.4 / 7.2 / 5.7 / 4.6 s 到底，末速 6.5 / 11.0 / 14.0 / 17.1 m/s | 到底 |

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 斜坡上侧翻 → 一路滚到山脚（不再半路停）；② 平地侧翻 → 滚一段后停住；③ 停在棱上、外侧两个探测点悬空 → 那侧被压下去并翻落；④ 卡在沟里/被墙挡住 → 不原地打转；⑤ 正立行驶手感不受影响。

#### 2026-11-24 修 — 溜坡/下压"看起来没实现"的三处结构性失效 + 翻回来的断动力

**反馈**："车子翻倒后两个探测点悬空但是并没有向那边倾斜，更不要说移动了，并且载具翻完再翻回来还是会被断动力一会儿。"

**三处失效（读代码定位）**：

1. **悬空下压被翻滚覆盖**：偏置原来加在拟合步进之后、但**在翻滚分支之前**，而翻滚分支是
   `stepP = -along * rate * DT`（**替换**而非相加）→ 车一翻过去（正是需要它的场景）偏置被丢掉。
   → 改到**翻滚/扶正都算完之后**再加；并且不再限定正立（只排除右键扶正）。
2. **下压方向写死**：原来按"正 pitch 抬头 / 正 roll 向右倾"推符号，容易反。
   → 改成**方向取自拟合目标**（`sign(targetPitch - pitch0)` / `sign(targetRoll - roll0)`），拟合目标≈0 时才退回按悬空侧。
3. **坡度拟合用错探测点**：原来用**当前探测面**的 4 点，但车躺下后那个面常有一半竖直、射线打不到地面 →
   `live < 3` 直接 return → **整条溜坡逻辑静默失效**。
   → 改成固定用**四个轮位定位点**（`world[0..3]` / `ground[0..3]`），与姿态无关，躺着也总有地面。

**断动力一会儿（新定位）**：车翻着时姿态是被 `restHullOnGround` **摆放**的（`setPos`），不会更新原版
`onGround`；所以刚正回来那几 tick 走**腾空分支**（冻结速度、无推力）。
→ `updateRollMode` 翻回 `ROLL_NORMAL` 时立刻做一次 5 cm 向下 `move()`，把 `onGround` 建立起来。

**顺带**：加了一行**临时诊断日志**（`HULL_DEBUG`，每秒最多一条，只在状态机/着地/引擎异常时打）：
`[hull] mode face air onGround hullGrounded fall speed slope(valid) down pitch roll ign crank running hb gear`。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认 + 请把日志发我**：斜坡侧翻后一路滚到山脚；棱上两个探测点悬空时那侧被压下去；翻回来立刻能给油。
若仍不对，`logs/latest.log` 里所有 `[hull]` 行足以定位是哪一步没按预期走（签收后我会删掉这段日志）。

#### 2026-11-24 镜头 — 翻车时的视角变化全部改平滑过渡

**需求**："当载具探测面不再是底面时将取消镜头倾斜（之前已经实现），现在再加上镜头平滑过渡（包括倾斜的平滑），第三人称视角旋转中心回到载具原点并且相机距离增加2格（也要平滑过渡），回正后平滑过渡回来。"

**改动**：

1. **新增 `cameraRolledBlend`（0..1，缓动）**：目标值 = `rollMode != ROLL_NORMAL ? 1 : 0`，按
   `CAMERA_ROLL_BLEND_SECONDS = 0.35 s` 指数缓动；`prev/cur` 两个值供 `partialTick` 插值，
   所以是"过渡"而不是一拍切换。每 tick 在 `updateVisualTilt()` 开头推进一次（两侧都算，只被渲染读）。
2. **倾斜平滑**：`getCameraPitch/Roll` 从 `rollMode == NORMAL ? tilt : 0` 改成
   `wrapDegrees(tilt) × (1 − blend)`。第一人称（`HaloOmniMotiveClient` 的 `FP_TILT_*`）和第三人称
   （`CameraMixin` 的 `TP_TILT_*`）都读这两个方法，所以**一套 blend 覆盖两个视角**：翻车时倾斜淡出、回正后淡入。
3. **第三人称旋转中心回原点 + 拉远 2 格**：
   - `VehicleWheelEntity.thirdPersonCameraAnchor`：座位锚点按 blend 向**载具原点**（插值后的实体位置）插值；
   - `thirdPersonCameraDistance`：`seat.distance + CAMERA_ROLLED_EXTRA_DISTANCE(2.0) × blend`；
   - 炮塔的 `SeatCameraAnchor.thirdPersonWorld/thirdPersonDistance` 同样处理（锚点向原点插值、距离 +2×blend）。
   回正时 blend 反向缓动 → 锚点与距离一起平滑回来。

**没动的**：镜头位置跟随、地形裁剪（`ClipContext` 那个 0.25 格余量）、受击 kick、FOV、稳定器炮塔视角（`stabilized` 时本来就不吃倾斜）。

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 翻车瞬间地平线不再"啪"地摆平，而是约 0.35 s 内淡出；② 第三人称在翻车时缓缓退到车体正后方并拉远 2 格，能看到整台车；③ 回正后两者一起缓缓回到原来的机位与倾斜；④ 右键 1.5 s 扶正期间同样走这套过渡；⑤ 稳定器炮塔视角不受影响。

#### 2026-11-24 换挡标记符号 `+`/`-` → `↑`/`↓`

**需求**："把挡位的 '+' '-' 改为 '↑' '↓'。"

**改动**：`HaloOmniMotiveClient.shiftMark` 的两个返回值改成 `"↑"`（升挡点，5% 前后）与 `"↓"`（降挡点，5% 前后）。
其余逻辑一字未动：只在 `gear < gearCount` 时出 `↑`、只在 `gear > 1` 时出 `↓`，R / N / 无动力总成 / 静止不带，
档位字符仍是"标记 + 数字"居中绘制。

**字体**：`↑`(U+2191) / `↓`(U+2193) 不在原版 ASCII 表里，由默认字体自带的 unicode 页渲染（比数字略宽，
居中绘制会自然处理），不需要额外资源。

**文档**：`powertrain.md` §6.1、`GUIDE.md` §10 同步为箭头。

**验证**：`./gradlew build` BUILD SUCCESSFUL；已核对编译产物里两个箭头字符串都在。
**待游戏内确认**：升挡点前显示 `↑3`、降挡点附近显示 `↓4`，最高挡不显示 `↑`、1 挡不显示 `↓`，箭头不压到挡位数字。

#### 2026-11-24 镜头 — 腾空也套用翻车那套视觉处理

**需求**："载具腾空也应用翻车的那套视觉效果。"

**改动**：`stepCameraRolledBlend` 的目标值从

```java
rollMode != ROLL_NORMAL                                  // 只认翻车
```
改成
```java
rollMode != ROLL_NORMAL || this.airborne                 // 翻车 或 腾空
```

于是腾空时自动获得与翻车完全相同的三件事（都已经是平滑的）：

1. 视角倾斜 `getCameraPitch/Roll` 按 `(1 - blend)` **淡出**；
2. 第三人称**旋转中心回到载具原点**（锚点向原点插值）；
3. 第三人称**相机距离 +2 格**（`2.0 × blend`）；
4. 落地后 blend 反向缓动 → 一起平滑回来。

**为什么用 `airborne` 而不是 `onGround()`**：`airborne` 是姿态层按"**所有探测点下方都没有地面**"判的整车腾空，而 `onGround()` 在压路沿、过坑、上台阶时会掉一两 tick —— 用后者会让视角在每次压边时抖一下。再加上 0.35 s 的缓动，单 tick 的小跳几乎不会推动 blend。

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 跳台/飞坡起跳后，视角倾斜淡出、第三人称退到车体正后方并拉远 2 格；② 落地后平滑恢复原机位与倾斜；③ 正常压路沿、过 1 格坑、上台阶**不再**触发这套变化（不抖）。

#### 2026-11-24 翻车屏幕效果 — `bolderdark_screen.png` 淡入铺满

**需求**："给翻车视觉效果添加淡入的 `hud/bolderdark_screen.png` 屏幕效果，拉伸覆盖，和开镜的效果一样处理。"

**实现**（`HaloOmniMotiveClient`）：

```java
private static final ResourceLocation ROLLOVER_SCREEN = hudTexture("bolderdark_screen"); // 256x144
...
float alpha = vehicle.cameraRolledBlend(partialTick);      // 0 = 正立着地，1 = 翻车/腾空
if (alpha <= 0.002f) return;
RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
RenderSystem.setShaderColor(1, 1, 1, clamp(alpha));
gui.blit(ROLLOVER_SCREEN, 0, 0, guiW, guiH, 0, 0, 256, 144, 256, 144);   // 拉伸铺满
RenderSystem.setShaderColor(1, 1, 1, 1); RenderSystem.disableBlend();
```

- **和开镜一样处理**：借用 `drawGunnerScreenCover` 的做法 —— 拉伸 `blit` + **用 shader 颜色带 alpha**（不是纹理里的 alpha）；
- **淡入淡出**：alpha 直接取 `cameraRolledBlend`，所以它和"取消倾斜 / 第三人称退回原点 / 拉远 2 格"**同一根缓动**，
  翻车时 0.35 s 淡入，回正时平滑淡出；因为 blend 现在也含腾空，所以**腾空时同样会淡入**（与上一轮的镜头处理一致）；
- **绘制顺序**：在 `onRenderGui` 里**最先**画，仪表盘/准星/座位标记都盖在它上面；
- **给所有乘员看**：这一段放在"只有司机才画 HUD"的判断**之前**（翻车是全车状态，不是司机专属）；
- 纹理在 `preloadHudTextures()` 里预载，避免首次出现闪缺失贴图。

**验证**：`./gradlew build` BUILD SUCCESSFUL（jar 包含该贴图）。
**待游戏内确认**：① 翻车时四周暗边在 ~0.35 s 内淡入，且不挡仪表盘；② 回正后平滑淡出；③ 腾空（跳台）时同样淡入——
如果**不想要腾空时出现**，改一行：`alpha` 换成只看 `rollMode != ROLL_NORMAL` 的独立缓动即可。

#### 2026-11-24 镜头 — 翻车/腾空过渡时长 0.35 s → 0.75 s

**需求**："平滑时间改为 0.75 秒。"

**改动**：`CAMERA_ROLL_BLEND_SECONDS = 0.35 → 0.75`。这一根缓动同时驱动：

1. 视角倾斜淡出/淡入（`getCameraPitch/Roll`，第一 + 第三人称）；
2. 第三人称旋转中心回到载具原点（锚点插值）；
3. 第三人称相机距离 +2 格（`2.0 × blend`）；
4. 翻车屏幕效果 `bolderdark_screen.png` 的 alpha（淡入淡出）。

所以四处一起变成 0.75 s，仍然同步。`GUIDE.md` 已同步。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：翻车/落地的视角、机位、暗边过渡是否够"缓"；觉得拖就把这个常量调回 0.5 左右。

#### 2026-11-24 镜头 — 过渡时长再调：0.75 s → 1.0 s

**需求**："改为 1 秒。"

**改动**：`CAMERA_ROLL_BLEND_SECONDS = 0.75 → 1.0`。同一根缓动仍然同时驱动：视角倾斜淡出/淡入、第三人称旋转中心回原点、
第三人称距离 +2 格、`bolderdark_screen.png` 的 alpha。`GUIDE.md` 已同步。
**验证**：`./gradlew build` BUILD SUCCESSFUL。

#### 2026-11-24 修（真凶）— 翻车后"没动力一会儿"是变速箱被冻结留下的陈旧挡位

**反馈**："翻车之后切断动力的问题还是没有解决，似乎不是简单的重新打火的问题，注意到每次似乎恰好转速掉底之后再重新接入动力，可能是之前翻车切断动力的代码遗留问题。"

**用户猜对了**。真正的链路：

1. `updateGear()` **只在落地的正常物理里跑**（`runPhysicsAndMove` 的 `else if (grounded) updatePhysics()`）。
   车壳翻着的那段时间它根本不运行 → **挡位冻结在"翻车那一刻车速"对应的挡**（比如 6 挡）。
2. 正回来时车速往往已经接近 0。6 挡在 0 车速下推力 ≈ 0 → 踩油门没反应。
3. 变速箱其实需要**降挡**，但踩油门降挡必须**不间断 1 s**（`GEAR_DOWNSHIFT_HOLD_TICKS = 21`）才执行，
   之后还有 `shiftTimer` 的断油。
4. 这段时间 `rpmUnderLoad(0, 6)` 被怠速下限钳住 → **转速表就是"掉到底"**。

所以"转速掉底之后动力才恢复"= 降挡终于执行的那一刻。**动力从来没被切断，是变速箱在错误的挡里等**。

**修法**：新增 `resyncDrivetrain()` —— 按**当前车速**重选挡位（前/倒挡都算），并把
`shiftTimer` / `gearDownHoldTicks` / `gearCooldownTicks` / `gearCooldownDir` / `reverseShiftCooldown` 全部清零。
调用点：`updateRollMode` 翻回 `ROLL_NORMAL`（自正回来）与 `stepRighting` 结束（右键扶正）两处。

**没有动**：换挡阈值、两道防横跳闸门、`shift time`、点火/起动机逻辑（那套的 0.75 s→宽限仍然保留，但**不是**本问题的主因）。

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 翻车正回来**立刻**给油就走（不再等一秒、转速表不再先掉到底）；② 右键扶正后同样立刻能走；
③ 正常行驶的换挡手感不变（阈值与闸门未改）。

#### 2026-11-24 修（真真凶）— 断动力期间"翻车视角还在"：翻滚状态根本没解除

**反馈**："还是断我动力，注意到断动力的时候翻车视角还在。"

**这条信息直接定位**：翻车镜头效果（倾斜取消 / 机位回原点 / 拉远 / 暗边）由 `cameraRolledBlend` 驱动，
它只认 `rollMode != NORMAL || airborne`。**镜头还在 = `rollMode` 仍是 `ROLL_OVER`** → 翻滚分支 → 不给推力 → 断动力。
也就是说动力不是被"切断又恢复"，而是**状态一直没回正**。

**为什么回不了正**：`updateRollMode` 的翻滚→正常判定除了"探测面是底面"，还要求 **`speed < 1 m/s`**：

```java
boolean stillMoving = this.speed >= ROLL_TUMBLE_MIN_SPEED;
this.rollFaceTicks = (over || stillMoving) ? 0 : this.rollFaceTicks + 1;
```

车壳已经压在轮子上、只是还在滑（很常见），`speed` 一直 ≥ 1 → 永远不进 `NORMAL`。
**而我上一轮加的下坡拉动正好让它永远掉不到 1 m/s 以下**，于是变成"永久断动力 + 永久翻车镜头"。

**改动**：

1. `updateRollMode`：回正判定**只看探测面** —— `rollFaceTicks = over ? 0 : +1`，连 3 tick 底面朝下就交还控制权，
   速度多快都算。不会"每圈反复交接"：回正后 `rollMode = NORMAL`，而摩擦翻滚只在 `ROLL_OVER` 里跑。
2. `updateRollGravity` 只在 **`rollFace != FACE_BOTTOM`** 时生效 —— 车壳已经压在轮子上时不再给"残骸"下坡加速度。
3. 保留上一轮的 `resyncDrivetrain()`（回正那 tick 重选挡位、清降挡保持/冷却/断油），否则会再等 1 s 降挡。

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 翻正后**立刻**能开，翻车镜头在 1 s 内淡出（不再一直挂着）；② 斜坡上侧翻仍然会滚下去（侧面/顶面朝下时下坡拉动仍然生效）；
③ 平地侧翻仍会滚一小段后停下。

#### 2026-11-24 速度效果 — `speed_g_screen.png` 与速度 FOV 同步淡入

**需求**："将 `hud/speed_g_screen.png` 作为速度效果，与 FOV 变化一样淡入。"

**实现**（`HaloOmniMotiveClient`）：

```java
alpha = clamp(displaySpeed / (maxSpeedKmh / 3.6), 0, 1);   // 与 onComputeFov 里那个 ratio 完全同一个式子
```

- 正好取 **`onComputeFov` 里驱动车速 FOV 的那个 ratio**（0 静止 → 1 极速，FOV +0..+30°），
  所以"视野变宽"和"暗角浮现"是同一根曲线，减速时一起退掉；
- 绘制方式与翻车屏幕效果一致：**拉伸铺满 + shader 颜色带 alpha**（和开镜盖板同一套做法）；
- **观众与 FOV 一致**：只有司机、且不在稳定器炮塔视野里才画（`stabilized` 时 FOV 不加，这里也不画）；
- 绘制顺序在 `drawRolloverScreen` 之后、仪表盘之前，HUD 仍然压在最上层；
- 纹理在 `preloadHudTextures()` 里预载；已确认打进 jar。

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 加速时暗角随 FOV 一起平滑浮现，静止时完全没有；② 减速/刹车时一起退掉；③ 不遮挡仪表盘；
④ 炮塔稳定器视野里不出现。

#### 2026-11-24 功能 — 原地烧胎（刹车 + 油门同时按住）

**需求**："原地同时按住刹车和油门时应该烧胎。"

**关键难点**：原版的移动轴把 **W+S 同时按住塌成 0**（`Input.forwardImpulse = forward == back ? 0 : ...`），
物理层 `zza` 读到 0 → `w`/`s` 都 false，"两个踏板都踩"和"什么都没踩"**无法区分**。所以必须另开输入位：

- 客户端（`onClientTickEarly`）：读**物理按键** `options.keyUp.isDown()` / `keyDown.isDown()` →
  `VehicleWheelEntity.setPedalKeys(throttle, brake)`（本地预测），并在**变化/换车**时发
  `VehicleActionPayload.PEDALS`（`key` = 两位 `"10"`）给服务端；服务端只接受"发件人是当前驾驶员"的那条。
- 实体：新增 `throttleKeyHeld` / `brakeKeyHeld` / `burnoutActive`，以及

```java
isBurnout = 油门键 && 刹车键 && !reversing && engineRunning && !handbrake
            && |speed| < 0.6 m/s && onGround() && rollMode == NORMAL
```

命中时（`updatePhysics`，在算完 `throttleLevel` 之后覆盖）：`w=false, s=true`（驱动分支整段跳过，车轮只看到刹车 →
**车不动**）、`braking=true`（刹车灯）、`throttleLevel=1`（全油门进引擎）、`wheelSpin=true`（轮毂转 + 冒烟 +
转速脱离车轮拉到红线、涡轮起压）。

**踩到的坑**：`updateLongitudinal` 的刹车分支在"停下且按着 S"时会**挂倒挡**，那样烧胎会在下一 tick 变成倒车。
→ 加 `burnoutActive` 标记，该 tick 跳过挂倒挡那一步。

**退出条件**：松开任一踏板 / 车开始移动（≥0.6 m/s）/ 手刹 / 熄火 / 翻车 → 立刻恢复正常驾驶；倒挡不触发（那里 S 是油门）。

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 停稳后同时按住 W+S，车不前进、轮子空转、转速拉红、轮胎冒烟；② 松开 S 立刻起步；
③ 不会自动挂倒挡；④ 正常 W 或 S 单踩的手感不变（其他输入仍走原版轴）。

#### 2026-11-24 镜头 — 翻车/腾空的拉远量 2 格 → 4 格

**需求**："将翻车视角的拉远两格改为拉远 4 格。"

**改动**：`CAMERA_ROLLED_EXTRA_DISTANCE = 2.0 → 4.0`（第三人称追尾吊臂在翻车/腾空时额外增加的距离，
仍然乘以 `cameraRolledBlend` 平滑过渡，回正/落地后平滑收回）。`GUIDE.md` 已同步。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
#### 2026-11-24 镜头 — 翻车/腾空拉远量 4 格 → 3 格

**需求**："将距离改为 3 格。"

**改动**：`CAMERA_ROLLED_EXTRA_DISTANCE = 4.0 → 3.0`（仍乘 `cameraRolledBlend` 平滑过渡）。`GUIDE.md` 已同步。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
#### 2026-11-24 镜头 — 翻车/腾空拉远量改回 2 格

**需求**："改回 2 格。"

**改动**：`CAMERA_ROLLED_EXTRA_DISTANCE = 3.0 → 2.0`（回到最初的值；仍乘 `cameraRolledBlend` 平滑过渡）。`GUIDE.md` 已同步。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
#### 2026-11-24 移除 — 原地烧胎（W+S）整条撤回

**需求**："移除烧胎。"

**撤回内容**（进游戏验证时轮胎不空转、不冒烟，功能没有达到目的，故整条移除）：

- `VehicleWheelEntity`：`throttleKeyHeld` / `brakeKeyHeld` / `burnoutActive` / `BURNOUT_MAX_SPEED`、
  `setPedalKeys()`、`isBurnout()`、`updatePhysics` 里的烧胎覆盖块、刹车分支的 `!burnoutActive` 闸门、
  烟雾条件里的 `|| burnoutActive`、`gearForDisplay()` 里"静止但 wheelSpin 时显示挡位"的特例；
- `VehicleActionPayload`：`PEDALS` 常量与 `case PEDALS`；
- `HaloOmniMotiveClient`：`onClientTickEarly` 里发送原始踏板键的那段，以及 `pedalThrottleSent` /
  `pedalBrakeSent` / `pedalKeysSentVehicle` 三个静态量；
- 诊断日志里的 `[burnout]` 行（`HULL_DEBUG` 本体保留，用于翻车/着地问题的验证）；
- 文档：`new-physics.md` 的 §13 整节删除，`GUIDE.md` 驾驶那一条里的"W+S = 烧胎"删除。

**保留**：换挡标记、定速辅助、翻车/腾空镜头与屏幕效果、下坡滚动、回正判定等全部不动。
**验证**：`./gradlew build` BUILD SUCCESSFUL；全库已无 `burnout` / `PEDALS` / `setPedalKeys` 残留。
#### 2026-11-24 翻滚 — 扶正推力加"单 tick 上限"（5°/tick）

**需求**："载具翻滚回正的力太大了，应该有一个上限。"

**背景**：上一轮把推力改成按车速驱动后，`rightRate = min(240, speed×20)`，12 m/s 以上单 tick 可推到
**10.8°**（0.9×240×0.05），读起来是"车壳被猛地掰正"而不是"滚起来"。

**改动**：新增 `ROLL_RIGHT_MAX_STEP_DEG = 5.0`，`rightPitch` / `rightRoll` 各自再 `min` 一层：

```java
float rightPitch = min(5.0f, GAIN_PITCH * rightRate * DT);
float rightRoll  = min(5.0f, rollGain   * rightRate * DT);
```

**取值依据**（`tools`/探针 TumbleProbe2 扫值，17 组起始姿态 ×2 轴）：

| cap | 侧滚回正 | 翻跟头回正 |
| --- | --- | --- |
| 3° | 15/17 | 17/17 |
| 4° | 16/17 | 17/17 |
| **5°** | **17/17** | **17/17** |
| 6~99°（≈不设上限） | 17/17 | 17/17 |

所以 5° 是"回正结果一点不变、只砍掉最猛那一下"的最小值。文档 `new-physics.md` §3.3 的常量表与说明已更新。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：翻滚时车壳是被"滚"回来的而不是"掰"回来的，且仍然会自己回到轮子上。
#### 2026-11-24 翻滚 — 回正从"额外推力"改为"预期角速度"，并且调小到 2.5°/tick

**需求**："向前翻滚时由于回正力的作用会导致载具向前翻滚非常快，将回正的力作为预期值，而不是直接加上去，并且让这个值小一些。"

**根因**：旧代码在摩擦翻滚分支里 `stepP += rightingStep(...)` —— **相加**。而**翻跟头**时翻滚与回正**同向**
（都在把它往那一侧翻），于是车壳以"翻滚角速度 **+** 回正推力"在转：翻滚本身上限 60°/s = 3°/tick，
加上回正 5°/tick → 最多 **8°/tick（160°/s）**，比翻滚快两倍多，读起来就是"向前翻滚非常快"。

**改动**：

1. **语义改为"预期值"**：新增 `expectedTumbleStep(tumble, expect)`，不再相加——
   - 方向相反 → 用**回正**（回正说了算）；
   - 同向且翻滚更快 → 用**翻滚**（不再被加速）；
   - 同向且回正更快 → 用**回正**（慢速残骸被提到预期速度）；
   - 回正为 0（已水平）→ 用翻滚。
2. **预期值调小**：`ROLL_RIGHT_MAX_STEP_DEG = 5.0 → 2.5`（50°/s，四分之一圈约 1.8 s）。

**探针**（17 组起始姿态 ×2 轴，`TumbleProbe2` 同步了这套语义）：

| 预期值 | 侧滚自回正 | 翻跟头自回正 |
| --- | --- | --- |
| 2.0° | 12/17 | 12/17 |
| **2.5°** | **12/17** | **12/17** |
| 3.5° | 13/17 | 14/17 |
| 4.5° | 14/17 | 16/17 |
| 5.0° | 14/17 | 17/17 |

代价说明：改成"预期值"之后回正变慢，剩下那些会停在原地等右键扶正——这与最初"只有慢到一定程度才被接住"的设计一致。
想更强就把 `ROLL_RIGHT_MAX_STEP_DEG` 调回 5（翻跟头 17/17、侧滚 14/17）；因为语义已改，翻跟头**不会**再被加速。

**验证**：`./gradlew build` BUILD SUCCESSFUL。文档 `new-physics.md` §3.3 已重写这段（含表格）。
**待游戏内确认**：① 向前翻跟头的转速明显变慢（回到翻滚本身的速度，不再自己加速）；② 侧翻/慢速翻倒仍会被缓缓扶正；
③ 不再出现"猛地被掰正"。

#### 2026-11-24 翻滚 — 回正预期值 2.5 → 5.0 °/tick（"想更强就调回 5"）

**需求**：把 `ROLL_RIGHT_MAX_STEP_DEG` 调回 5。

**改动**：`ROLL_RIGHT_MAX_STEP_DEG = 2.5 → 5.0`（= 100°/s，四分之一圈约 0.9 s）。
**注意语义已经是"预期角速度"**（`expectedTumbleStep`，不与翻滚相加），所以 5°/tick 只决定"回正多快"，
**不会**再把向前翻跟头加速成 8°/tick —— 那条已经修掉了。

**探针**（17 组姿态 ×2 轴）：5.0° → 侧滚 14/17、翻跟头 **17/17**（2.5° 时是 12/17、12/17）。

**验证**：`./gradlew build` BUILD SUCCESSFUL。`new-physics.md` §3.3 的常量表与说明已同步。
**待游戏内确认**：① 翻跟头不再"自己加速"，但被回正时回得更干脆；② 侧翻大多能自己回正，个别（3/17）仍需右键。

#### 2026-11-24 腾空 — 速度不再冻结，按"松油门自然减速"掉速

**需求**："载具腾空时应该被减速而不是维持腾空前速度，减速率使用松开油门的自然减速率。"

**改动**（`runPhysicsAndMove` 的腾空分支）：

```java
// 原来：速度整个冻结
// 现在：
this.speed = Math.max(0.0, this.speed
        - this.brakingEfficiencyScaled(massScaled(NATURAL_DECEL)) * DT);
```

用的是**地面松油门滑行完全同一个式子**（`updateLongitudinal` 的 coast 分支），即
`NATURAL_DECEL = 2.5 m/s²` 经 `massScaled`（质量越大掉速越慢）与 `brakingEfficiencyScaled`（制动效率越差掉速越慢）缩放。
所以：**重车、烂刹车的车在空中掉速更慢**——同一套参数，不需要新的常量。

**不变的部分**：飞行**方向** `velocityYaw` 仍然冻结（不会在空中拐弯）；空中转向、引擎空转、落地判定、踏步补丁全部不动。
副产物：空中转向的角速度 `min(speed / turnRadius, ...)` 现在也会随速度一起衰减，物理上更自然。

**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① 跳台/坡道起跳后，空中速度明显往下掉（不再原速飞到落点）；② 落点比之前近；
③ 空中仍然能转向、转速表仍然跟着油门空转。

#### 2026-11-24 翻滚 — 半山腰停住并抖动的真因：回正判定把翻滚打断了

**反馈**："载具还是翻到一半停在半山腰并且抖动，只不过比之前多翻一会儿了。"

**根因：上一轮我为了修"断动力"把速度条件从回正判定里删掉了，结果从另一头翻车。**

- v1 判定 = 底面朝下 **且** `speed < 1 m/s`：车壳回到轮子上但还在滑时永远不交还 → "断动力 + 翻车镜头一直挂着"；
- v2 判定 = **只看底面朝下 3 tick**（上一轮）→ 但**底面窗口极宽**（m12 横滚 ±69.6°、俯仰 ±77.8°），
  一个正在下坡翻滚的残骸**每一圈大部分时间都是底面朝下**，于是翻滚走到 3 tick 就被判"回正"、翻滚被打断 ——
  **"翻到一半停在半山腰并且抖动"**（`ROLL_OVER` ↔ `NORMAL` 反复横跳）。

**真正的修法：不动判定，改摩擦。**

| 车壳状态 | 摩擦 | 下坡拉动 | 结果 |
| --- | --- | --- | --- |
| 侧面/顶面朝下（真的在滚） | 0.5 滚动 | 有 | 一路滚到山脚 |
| **底面朝下（压在轮子上）** | **6 刮擦** | 无 | **0.3 s 内掉到 <1 m/s** → 判定放行 → 交还控制权 |

1. 翻滚分支的摩擦选择从"坡度 ≥ 6° 就给滚动摩擦"改成 **`onWheels = (rollFace == FACE_BOTTOM)` 时一律用刮擦摩擦 6 m/s²** ——
   趴在轮子上根本不在滚，整个侧面在刮地，本来就不该用滚动阻力；
2. 回正判定恢复 `stillRolling = speed >= ROLL_TUMBLE_MIN_SPEED`（速度条件回来了）；
3. 下坡拉动继续只在 `rollFace != FACE_BOTTOM` 时生效（上一轮的修正保留）。

**为什么不会再横跳**：坡上侧躺 → 摩擦 0.5 + 下坡拉力，`speed` 保持 ≥ 1 → 判定拒绝 → 滚到山脚；一旦压在轮子上 →
摩擦变 6 → 0.3 s 掉到 1 以下 → 3 tick 后交接一次 → 之后 `rollMode = NORMAL`，翻滚分支根本不跑，不会再翻回去。

**探针**（`tools/RollSlopeProbe`，侧躺那条路未变）：8° → 15.8 s 到山脚 5.05 m/s；30° → 13.95；45° → 17.05；
0~4° 仍然停下（`ROLL_SLOPE_STOP_DEG`）。

**验证**：`./gradlew build` BUILD SUCCESSFUL。`new-physics.md` §3.5 整节重写（把错误 A / 错误 B / 配对表都写进去）。
**待游戏内确认**：① 坡上侧翻会**一路滚到山脚**，中途不停、不抖；② 一旦压在轮子上，约 0.5 s 内恢复动力且镜头平滑退出；
③ 平地侧翻仍会滚一小段后停住。

#### 2026-11-26 腾空 — 速度衰减率改由底盘 `air resistance` 字段乘率控制

**需求**："应用 air resistance 字段作为载具腾空时速度减少的乘率。"

**发现**：`"air resistance"` 这个字段**每台车的数据里本来就有**（m12 = 1、m808 = 1、m274 = 0.1），
但**没有任何代码读取它** —— 是一个写了却从未被用上的字段。所以这条需求 = 把它接上。

**改动**：

1. `PackManager`：解析 `air resistance`（`Math.max(0, finiteOr(o, "air resistance", 1.0))`），
   作为 `BaseVehicleData.airResistance` 的新成员（插在 `breakingEfficiency` 之后）；
2. `VehicleWheelEntity`：新字段 `airResistance`，在 `applyVehicleData` 里从底盘数据赋值；
3. 腾空分支：

```java
this.speed = Math.max(0.0, this.speed
        - this.brakingEfficiencyScaled(massScaled(NATURAL_DECEL)) * this.airResistance * DT);
```

即"地面松油门的自然减速率 × 空阻乘率"。语义：**1** = 与地面同速率、**2** = 两倍、**0.5** = 一半、**0** = 不衰减。

**注意数据现状**：`m274` 的 `air resistance` 是 **0.1**，所以它腾空时几乎不掉速（0.25 m/s²）；
m12/m808 是 1（= 上一轮的行为）。要更强就改各车 JSON 的这个值，不需要动代码。

**文档**：`GUIDE.md` 的底盘字段表（示例 + 参数说明）与 `new-physics.md` §3 都补了该字段。
**验证**：`./gradlew build` BUILD SUCCESSFUL。
**待游戏内确认**：① m12 腾空掉速与上一版一致；② m274 腾空几乎不掉速；③ 改成 3 的车明显"刹车"式掉速。

#### 2026-11-26 协议 — ARR 改为 MIT，默认载具包资源保留且禁止商用

**需求**："将mod开源协议改为MIT，默认载具包资源保留且禁止商用，分析风险。"

**为什么不是"整个项目 MIT"**：默认载具包（模型/贴图/音效/数据）是这个项目的护城河，又恰好是 Halo 同人内容；给它发 MIT 等于把唯一值钱的东西送出去。所以按**目录**切：载具包用命名空间 `default_vehicle`、模组自身用 `haloomnimotive`，jar 里天然分两个目录，边界一眼可查。

**改动**：

1. `LICENSE`：MIT 正文 + 顶部范围表（写明例外目录，`SPDX-License-Identifier: MIT`），末尾注明 MIT 不授予商标权；
2. `LICENSE-ASSETS`（新建，**不是开源协议**）：默认载具包专用 —— 允许非商业使用、随模组或分支一起分发、进免费整合包（含平台自带广告/创作者分成），禁止售卖、付费墙、单独分发、发布改后的资源；私人改着玩可以，不得外发；
3. `NOTICE`（新建）：MDK 模板 MIT（`TEMPLATE_LICENSE.txt` 必须保留）、GeckoLib / PlayerAnimator（都不打进 jar）、Halo IP 归属与非官方声明；
4. `packs/default_vehicle/LICENSE.txt`（新建）：会随 `ensureBundledPacksOnDisk` 同步到 `config/haloomnimotive/packs/default_vehicle/`，改包的人第一眼就看见；
5. `gradle.properties`：`mod_license=MIT (code); default_vehicle pack assets: All Rights Reserved, non-commercial`，展开进 `neoforge.mods.toml`；
6. `build.gradle`：`jar` 任务把 `LICENSE` / `LICENSE-ASSETS` / `NOTICE` 打到 **jar 根** —— MIT 要求每个副本带版权与许可声明，只写 toml 字符串不够；
7. `README.md` 加双协议表；`docs/overview.md`、`docs/README.md`、`docs/GUIDE.md` 的协议描述同步；
8. 新增 `docs/license.md`：范围表、允许/禁止清单、风险清单 R1–R9。

**验证**：`./gradlew build` 通过；jar 内 `LICENSE` 2530 B、`LICENSE-ASSETS` 3192 B、`NOTICE` 1702 B、`packs/default_vehicle/LICENSE.txt` 292 B 均在；`META-INF/neoforge.mods.toml` 的 `license=` 已是新字符串；jar 内无第三方类（`com/` 下只有 `com/cmhh`）。

**风险摘要（详见 `docs/license.md`）**：R1 默认包是 Halo 同人内容（与协议无关，最大的法律风险）；R2 halovehicle 移植链的资源来源必须确认（唯一能让 MIT 部分失效的点）；R3 MIT 允许别人拿代码去卖，且已发出的授权不可撤回；R4 商用边界与整合包/平台分成的摩擦；R5 NC 执行力有限；R6 GitHub 徽章只会显示 MIT；R7 数据文件按资源归类；R8 上架 SPDX 选 MIT + 简介里贴双协议；R9 `AS IS` 免责保留。

**追加（同日）— 整合包口径定为 A**：作者确认取"更保守"的 A 案。

- **免费整合包一律允许**：平台自己放广告 / 给整合包作者分成都不算商用（钱不是从下载者手里收的）；
- **付费 / 会员限定 / 捐赠解锁的整合包一律禁止**：哪怕模组本身在别处免费下载，把它装进"要付费才能拿到的东西"里就算商用。

落地：`LICENSE-ASSETS` 第 1 条（"PROVIDED THE MODPACK ITSELF IS FREE OF CHARGE"）、第 2a 条（明确"即使模组别处免费"也算）、第 4 条（付费才可获取的整合包/服务器即商用）按此收紧措辞；`docs/license.md` 的允许/禁止表与 R4 记录了该决策、代价与被否决的 B 案（连付费整合包也放行）。

**追加（同日）— R2 关闭**：作者确认默认包的 geo 模型 / 动画 / 贴图 / 音效 / 数据**全部自建**（含从 halovehicle 移植的部分，halovehicle 也是同一作者的作品）。所以不存在"给别人的东西发许可"的权利链瑕疵，MIT（代码）+ NC（资源）的授予成立。

- `NOTICE` 新增 §5：把"全部由 CMHH 制作、无第三方资源"写进 jar，并附**维护规则** —— 以后只要引入任何非本人制作的资源，必须先在 `NOTICE` 里单独列出它自己的协议再发布；
- `docs/license.md` 的 R2 改为"已确认，已关闭"，工作口径改为：默认包资源变更时同步核对 NOTICE §5；
- 结论里只剩 **R1（Halo IP）** 这一条真正的外部风险 —— 自建不等于没有 IP 风险，"是谁做的"和"画的是谁的设计"是两件事。

#### 2026-12-23 翻滚 — 三点支撑：三个探测点着地时不再把悬空的第四个往下拉

**需求（用户原话）**："载具翻车后惯性不足以支撑继续旋转的情况下若载具停在不平整的地面上时载具会抖动，注意到此时 4 个探测点有 2 个对角线上的探测点接触到底面，另外一个对角线上的两个探测点处于悬空状态，悬空的两个探测点下落的逻辑会使载具摇晃，看看怎么添加一个修复进去，这种情况下如果有 3 个探测点接触地面时就不让悬空的探测点往下落了直到情况发生变化。"

**定位**：`updateVisualTilt` 里停驻姿态完全由探测点拟合接管（`speed < ROLL_TUMBLE_MIN_SPEED` 时翻滚那一支不执行）。每个探测点的目标高度 `want[k]` 对悬空点是 `w.y - ROLL_DEEP_DROP`（24 格），最小二乘每 tick 把它往深渊拽，`restHullOnGround` / `pinHullCorner` 又顶着着地角把它钉回来 —— 一拉一顶，姿态在 20 Hz 上来回跳。另外悬空那侧还有一条 `hangFront/hangLeft` 的 ±3.5°/tick 下压。

**改动**（`VehicleWheelEntity`）：

1. 新常量 `ROLL_CONTACT_GAP = 0.06`（格）：角点离其地面 ≤ 6 cm 算"接触"，与 `ROLL_PIN_BAND` 同值；
2. `updateVisualTilt` 的 `want[]` 循环之后：数出检测面 4 个探测点里"接触"的个数，`>= 3` 记 `threePointHold`；对不接触的那个把 `want[k]` 冻结成 `world[ci].y`（= 当前高度，残差 0）；
3. `hangRelevant = rollMode != ROLL_RIGHTING && !threePointHold`：三点支撑时同时屏蔽 `hangFront / hangLeft` 的下压；
4. 每 tick 重算，没有计时器/锁存 —— 接触点掉到 2 个以下或悬空点重新着地，逻辑立刻恢复原样；
5. 无新字段、无存档/网络格式变化、无数据字段。

**不碰的东西**：翻滚（`speed >= 1 m/s` 走摩擦翻滚 + 回正那一支，`stepP/stepR` 被整体替换）、下坡重力、回正判定（§3.5）、`air resistance`、`allProbesSupported`、`ROLL_HANG_PUSH_DEG` 本身。

**文档**：`docs/new-physics.md` §3.4.4a。

**验证**：`./gradlew compileJava` 通过（仅"deprecated API"提示）。离线探针 `tools/RockProbe.java`（按 `updateVisualTilt` + `runPhysicsAndMove` 逐步重放的解析地形模拟器，11 个场景：对角两柱、象限缺口、对角台阶、单块、斜坡、2 格悬崖上鼻头悬空的唇口、角点缺口）——**在探针的建模精度内，基线全部收敛，没有复现出 20 Hz 抖动**，说明真正触发抖动的地形/状态组合比探针能造出来的更细（例如探测点被埋后 `restHullOnGround` 的抬升方向、或"接触"的判定带）。所以本次**不做数值 A/B，靠游戏内验收**；签收标准：停下后不抖（画面上不晃、`[hull]` 日志里 pitch/roll 不再每 tick 交替）。

#### 2026-12-23 翻滚 — 移除翻滚时的“魔法回正力”（扶正力矩）

**需求**："移除翻滚时的魔法回正力"。

**删掉的东西（`VehicleWheelEntity`）**：

1. 摩擦翻滚分支（`updateVisualTilt` 的 `rollMode == ROLL_OVER && speed >= ROLL_TUMBLE_MIN_SPEED`）里，`stepP/stepR` 只保留翻滚本身 `-along * rate * DT` / `side * rate * DT`；`rightRate`、`expectPitch/expectRoll`、`expectedTumbleStep(...rightingStep(...))` 全部删除；
2. 方法 `rightingStep()` 与 `expectedTumbleStep()` 整段删除（已无调用者，且引用了被删常量）；
3. 常量全部删除：`ROLL_RIGHTING_GAIN_PITCH`、`ROLL_RIGHTING_GAIN_ROLL_NEAR`、`ROLL_RIGHTING_GAIN_ROLL_FAR`、`ROLL_RIGHTING_NEAR_DEG`、`ROLL_RIGHTING_DONE`、`ROLL_RIGHT_RATE_PER_MPS`、`ROLL_RIGHT_MAX_RATE`、`ROLL_RIGHT_MAX_STEP_DEG`、`ROLL_RIGHT_TIE_MIN_FACTOR`；原注释块换成一段“已移除”说明。

**保留的东西**：`ROLL_RIGHT_TICKS` / `stepRighting()` / `startRighting()` / `ROLL_RIGHTING` 状态 = **右键扶正绞盘**（1.5 s），这是玩家主动动作不是自动力；`ROLL_TUMBLE_MIN_SPEED` / `ROLL_TUMBLE_GAIN` / `ROLL_TUMBLE_MAX_RATE` = 翻滚本身；下坡重力；`threePointHold`；`air resistance`；`hangFront/hangLeft` 悬空下压（这是“压向地面”的趋势，不是回正）。

**行为变化**：车壳**只按行进速度翻滚**（`ω = min(60, deg(v/r) × 0.5)`，≤3°/tick）；速度 < 1 m/s 后停住并保持姿态，**不会自己站起来**；要起来只有右键扶正（1.5 s）或靠下坡继续滚到轮子朝下。之前“慢速/侧滚会被回正力接住”的现象不再存在。

**文档**：`new-physics.md` §3.3 整节改写为“已移除”+ 历史说明；`m12-animation.md`、`content.md` 里描述扶正力矩的段落同步改为“已移除”。


#### 2026-12-25 操控 — 光环电子设备启用「视角转向」（halo_electronic_devices）

**需求（用户原话）**：「落实 D:\halovecs-reb\haloomnimotive-1.21.1\src\main\resources\packs\default_vehicle\data\attachments\other\halo_electronic_devices.json，当载具装载了这个后方向操作方式将从左右方向键变为视角方向（和游戏光环一样），前进键油门，后退键倒车，左右方向键失去作用，不懂问我」

**需求澄清（逐一问过用户）**：① 车头朝视角追（受车速限制，静止时轮式不原地打转）；② 倒车时车头仍朝视角，车往反方向退；③ 用配件 JSON 字段开关（选「给该配件 JSON 加字段」）；④ 静止时完全靠车速；⑤ 倒车时仍朝视角转向；⑥ 履带车也启用；⑦ 禁用高速时鼠标视角被速度方向拉回的自动跟随。

**改动**：

1. 数据：`halo_electronic_devices.json` 新增 `"steer with view": true`；补本地化 `lang/part/halo_electronic_devices.json`（光环电子设备 / Halo Electronics）。
2. 数据模型：`PartAppearance` 新增 `boolean steerWithView`；`ResolvedVehicle` 新增 `boolean steerWithView`（任一已装配件为 true 即启用）；`PackManager.parseAttachmentFile` 解析 `steer with view`，resolve 聚合 `steerWithView |= app.steerWithView()`。
3. `VehicleWheelEntity`：字段 `steerWithView`（`applyResolvedAttributes` 读 `v.steerWithView()`）；`updatePhysics` 里 `viewSteer = steerWithView && driver != null`，启用时 `a = d = false`（A/D 失效）、W/S 照旧；`maxOmega` 提为变量，`viewSteer` 时把速度限幅后的权限传入 `updateSteering`；`slipSteering`/`intendedLatG` 由 `|viewSteerRate|` 给出。
4. `updateSteering` 开头新增视角分支：`errDeg = wrapDegrees(driver.getYRot() - getYRot())`，`desired = clamp(2.5*errRad - 0.40*yawRate, ±|omega|)`，死区 0.75°；前轮视觉 lock 按 `errDeg/45°` 满舵；沿用 `STEER_RAMP_RATE`（速度缩放）；末尾原旋转代码抽成 `applyYawRotation()` 共用。
5. 履带 `updateTrackPhysics`：`viewSteer` 时 `omega` 传 `trackSteerOmega()`（双流怠速可原地追视角、离合-制动需车速）；腾空分支同样允许 `viewSteer`。
6. `HaloOmniMotiveClient.onClientTick`：`following = !stabilized && !vehicle.isSteerWithView() && speed > 15km/h` —— 禁用速度跟随；`RiderAnimations` 驾驶转向动画改为读 `vehicle.riderSteerDirection(player)`（视角模式下由 heading 误差/横摆率符号给方向）。
7. 文档：`attachmentsdatasample.md` 补 `halo_electronic_devices` 示例与字段说明；`new-physics.md` 新增 §13。回归点：未装该设备（或 `steer with view: false`）时整条键盘转向路径与原先一致；电子稳定曲线照旧；未新增 SynchedEntityData 字段、无存档/网络格式变化。

**原版依据（已核对 1.21.1 源码）**：`LocalPlayer.tick` 骑乘时每 tick 发送 `ServerboundMovePlayerPacket.Rot(yRot, xRot, onGround)`；`ServerGamePacketListenerImpl.handleMovePlayer` 对乘客直接 `absMoveTo(x,y,z,yRot,xRot)`。故驾驶员 `yRot` 在服务端即视角准星朝向，直接可作目标，无需新增网络包。

**验证**：`./gradlew compileJava` 通过；`./gradlew build -x test` 通过（jar 22:44:25）。**未做**游戏内运行验证（无客户端），待玩家实测：装上光环电子设备后 A/D 无效、车头追鼠标准星、静止不转、W/S 前后、倒车朝视角、高速视角不被拉回。


#### 2026-12-27 载具物理 — 摩擦力运动模型（刚体 + 逐接地点库仑摩擦）

**需求（用户原话，2026-12-26）**：重做载具运动逻辑，改为摩擦力系统：轮胎与履带共用同一套；每个轮胎/履带单独计算摩擦；纵向/横向摩擦按各自朝向；前进动力来自传动轮向前的摩擦力；转向轮转向后摩擦的纵横方向随之改变；车身是带简单惯性的刚体，转向由多个轮胎摩擦力的力矩自然产生。
**用户已确认口径**：全轮驱动（总驱动力均分 4 接地点；履带左右各半）；不模拟轮胎转动/滑移率（库仑摩擦 + 驱动力钳制）；履带 4 接地点来自 `track locators`，转向用左右差速（双流可原地，离合-制动需车速）；保留高速锁舵 `steerSpeedDamp`；轮式静止不能原地打转；旧数据横向缺省 = `maximum lateral g`；**最终纠正：轮胎横向系数 > 纵向系数**（不是 1.5×纵向）；轮式/履带四接地点均分法向载荷。

**数据层**：`PartAppearance` / `ResolvedVehicle` 新增 `longitudinalFriction` / `lateralFriction`；`PackManager.parseAttachmentFile` 读 `longitudinal friction` / `lateral friction`（`finiteOr`，<=0 = 未写），resolve 聚合（每个已装配件的非 0 值覆盖）。缺省：横向 = `maximum lateral g`；纵向 = 轮胎 `0.8×横向`、履带 `1.6×横向`（履带例外纵>横，供差速原地转）。默认包写入：street .8/1.0、offroad .65/.8、drift .32/.4、sport 1.2/1.5、race 1.6/2.0、track_std 1.0/.6。`maximum lateral g` 旧语义（甩尾进入/×0.5 恢复、纵向 1.0 倍硬上限）作废，仅保留为缺省/`gripLimit()`（受损缩放、刹车需求参考、`GradePhysics.resistance`、设计台）。设计台 `VehicleSummary` 的爬坡抓地腿改读 `resolved.longitudinalFriction()`。

**核心 `VehicleWheelEntity.updateFrictionPhysics`（20 Hz）**：平面刚体 `(vx,vz,ω)`，`I = m((Δx)²+(Δz)²)/12`（接地点包围盒，回退 m）；`N_i = m g cosθ / n`（均分）；`capLon=μ_lon·gripMultiplier·N`、`capLat=μ_lat·gripMultiplier·N`；接触点速度 `v_p=v+ω(px f−pz L)`，按转向轮朝向（前 `+steerPhi`、后 `−steerPhi`，m12 四轮反向、m274 只前两轮）分解 vLon/vLat。横向：`fLat=−sign(vLat)·min(capLat, (m/n)|vLat|/dt)`；纵向：引擎力 `m·driveAccelSigned·pedal/n`（全轮均分；履带加 ±diffForce）、刹车 `min(m·brakeDecel/n, capLon, (m/n)|vLon|/dt)`、滑行拖阻 `m·NATURAL_DECEL·brakingEfficiency·(1−pedal)/n`，最后钳到 ±capLon；力矩 `Σ(px fF − pz fL)` 积分 ω、`yRot+=ω dt`；写回 `speed=|v|`、`velocityYaw=atan2(−vx,vz)`。履带差速：`ω*=trackSteerOmega()`（双流 1.1·(0.5+0.5·油门)，离合-制动 `min(|v|/turnRadius, OMEGA_CAP·steerSpeedDamp())`），`diffForce=I(ω*−ω)·8/max(0.05,halfGauge·n)`，与引擎力一起钳到 capLon。驱动/刹车/倒挡/换挡/`updateEngineSpeed`/`updateGForces` 等接管旧动力接口。

**本次续做补的 6 个修复（旧会话中断前的实现遗留）**：
1. **滑行阻力**：旧会话把滑行拖阻换成约 0.17 m/s² 的 `GradePhysics.RR_COEFF` 滚阻、驱动时还完全不加，导致松油门几乎不减速、`holdPedal()`（Shift 油门保持，用 `NATURAL_DECEL` 解的 pedal）偏高会自己加速。改为在 §14 每个未锁死接地点施加 `NATURAL_DECEL`（质量、制动效率缩放）× `(1−pedal)` 的纵向阻力；`holdPedal()` 的坡度项由含 Crr 的 `gradeResistance()` 改为纯 `slopeAccel()=g tanθ`，并在 `speed<0.05` 返回 0（无滑移速度时没有拖阻可平衡）。探针：W 2s 8.00 m/s 松油门 1s → 5.20（−2.80 m/s²）；16.00 m/s 解 pedal 0.412 保持 8s → 16.000 m/s。
2. **手刹**：旧实现只剩后轮纵向 lock，丢了旧模型的甩尾/烟。新增 `locked = handbrake && (trackPhysics || pz<0)` → **一个滑动摩擦向量** `−v/|v|·min(capLon,(m/n)|v|/dt)`（不是独立纵横 cap）；前轮保持滚动摩擦；`drifting = !trackPhysics && (anyLatSlip || (handbrake && 非倒挡 && v>0.5))`（履带不进入轮胎甩尾状态，只按横向摩擦物理饱和）。删掉 `HANDBRAKE_LATERAL_GRIP/HANDBRAKE_BRAKE_RATIO`。探针 8 m/s 手刹+A 1s → 2.40 m/s、yaw −41.78°、drifting=true（只直拉手刹 1s → 3.41 m/s）。
3. **坡道静摩擦溜车**：重力原先在摩擦求解之后才加，静止坡上车每 tick 清零→又加 g tanθ·dt → 手刹/滑行以 g tanθ·dt 蠕动（5° ≈0.043 m/s、15° ≈0.131 m/s）。改为**半隐式**：先把 `gAccel=−g tanθ` 折入 `vx,vz`，再用含该增量的接触点速度求摩擦，最后只积分轮胎力/力矩。修复后 5°/15° 手刹从静止 6 s 位移严格 0、v=0；25° 后轴附着不足才下滑；5° W 2s 后手刹 3.477 m 是刹停距离。
4. **`updateDriveIntegrity()` 从未被调用**：`tick()` 里只有定义无调用（`git show HEAD` 也已如此，自损伤系统加入起 `gripMultiplier/steerMultiplier/trackLeftFactor/RightFactor` 永远 1.0，损伤对物理完全失效）。在 `ensureFuel()/updateEngineStart()` 之后、客户端/服务端分支之前补 `this.updateDriveIntegrity();`（双端每 tick 刷新）。
5. **电子稳定 + 履带损伤分配**：甩尾时若目标轮转角与 yawRate 同号（正打），`targetSteer *= stabilitySensitivity(slideDeg)`（旧 yawRate 目标的等价物）；反打不动。驱动时履带按 `trackLeftFactor/RightFactor`（相对平均值）重分配引擎力（全健康无变化；单侧全坏 = 另一侧推、向坏侧偏航），不再用 `trackDriveAsymmetry` 直接加 yawRate。
6. **`VehicleSummary` 爬坡读数**：抓地腿由 `maxLateralG` 改 `resolved.longitudinalFriction()`，hasGrip 同改。

**旧代码清理**（本次执行）：删除死方法 `tractionLimitAccel/applyTractionLimit/handbrakeAccel/updateTrackPhysics/trackDriveAsymmetry/updateTrackScrub/updateSlipAndDrift/updateLongitudinal/applyGrade/updateTurnDrag/updateLateral/updateRecovery/rebuildVelocity`；删除 `DRIFT_*/SLIP_* 等 20+ 旧常量`（`DRIFT_STEER_INERTIA/DRIFT_COUNTER_RESISTANCE/DRIFT_LOW_INERTIA_RESPONSE/DRIFT_SMALL_RAMP_RATE/DRIFT_SMALL_COUNTER_RAMP/DRIFT_COUNTER_FULL_ANGLE/INERTIA_SPEED_SCALE/DRIFT_MIN_OMEGA/DRIFT_FLOOR_START/DRIFT_FLOOR_FULL/SLIP_DECAY_RATE/SLIP_CAP/DRIFT_MIN_TIME/DRIFT_SLIDE_FULL_G_DEG/GRIP_RECOVERY/TURN_DRAG_COEFF/SPIN_TURN_OMEGA/HANDBRAKE_BRAKE_RATIO/HANDBRAKE_LATERAL_GRIP/TRACK_SCRUB/TRACK_BRAKE_STEER_DECEL/TRACK_ASYM_OMEGA/TRACK_LONGITUDINAL_GRIP_SCALE/LONGITUDINAL_GRIP_SCALE/SLIP_GRIP_FRACTION`）；`updateSteering` 简化为**仅空中**（旧地面漂移/稳定分支不可达，已去掉；driftOmega 参数删）。实体 10043→9503 行。`updatePhysics` 现在收集输入/巡航/刹车灯后只调 `updateFrictionPhysics`。

**验证**：新增 `tools/FrictionProbe.py`（`updateFrictionPhysics` 的独立 20 Hz Python 复刻，读真实 locator 几何/默认系数；驱动/刹车加速度是场景假设，**不是**真实 Powertrain 曲线/换挡/碰撞/游戏运行）。
- **旧探针的 deg/rad bug**：旧 `build/tmp_friction_probe.py` 把 `self.yaw`（度）直接传给 `math.sin/cos`，大转角后结论作废；新探针已 `math.radians(self.yaw)`（Java 原实现本来就用 `Math.toRadians(getYRot())`，不受影响）。
- m12（2780 kg、假设 accel 4.0、brake 9.85、offroad .65/.8）：W 2s 8.00 m/s；松油门 1s 5.20；手刹 8→（1s）3.41 m/s；手刹+A 1s 2.40 m/s、yaw −41.78°、drifting；静止只按 A 2s v=0/yaw=0；静止 W+A 2s 6.01 m/s、yaw −94.4°、drifting，2.25s 峰 6.32 m/s；8 m/s 起 W+A 2s 2.42 m/s、yaw −204°；S 倒车 2s 5.85 m/s → S+A 2s 3.26 m/s、yaw +193.6°（镜像正确）；脚刹 8→停 1.25s（μ_lon 钳到 ≈6.4 m/s²），继续踩 S 1s → 反向 3.97 m/s。
- m808（60000 kg、假设 accel 1.0、track_std 1.0/.6、auth 1.1）：A-only 2s v=0、yaw −71.1°、ω −0.746 rad/s、drifting=false（履带不进轮胎甩尾）、wheelSpin=false；W+A 2s 1.19 m/s、yaw −71.27°；左履带全坏 W 2s → yaw −1.30°（方向对、幅度小，差速回中扭矩部分抵消，待调）；2 m/s 手刹 1s → 0。
- 坡道：手刹从静止 5°/15° 位移 0.000、v=0；25° 下滑；5°/15° 无输入 v=0；25° 6s→10.63 m/s 下坡加速。

**文档**：`docs/new-physics.md` 全面改：§1 数据表/§2 子系统/§4 抓地与爬坡/§7/§8 电子稳定/§9 手刹/§10 转向轴/§11 履带整节/§12 定速辅助（12.2 公式、12.3 表、12.5 旧实测标历史并给新数字）/§13 视角转向/新增 §14（14.1 字段默认、14.2–14.7 方程与挂接、14.8 探针表、14.9 限制与待试驾）；`docs/attachmentsdatasample.md` 补两个字段与缺省/默认表；本条目。`grade.md`/`GUIDE.md` 的旧 §6 公式已在 §4/§14 明确标注为历史口径（未逐段重写那两份长文）。

**未进游戏 / 待验收**：以上只有离线数值；无客户端可运行。需玩家试驾 m12 四轮满舵、m274 前轮转向、起步/倒车、手刹甩尾、脚刹到停再倒、坡道手刹、m808 双流原地/带油门/单边履带损坏、Shift 油门保持、光环电子设备视角转向、电子稳定曲线。模型取舍（均分载荷、无摩擦椭圆、无轮胎转动）与可能需调的数值见 §14.9。**未验证**：客户端预测/多人同步、真实 Powertrain 下的具体车速曲线、碰撞/腾空衔接。

**构建**：2026-12-27 00:46:39 `./gradlew build -x test --console=plain -q` 退出 0；`build/libs/haloomnimotive-26.1.1.jar` = 8,844,165 字节。`compileJava` 仅剩既有的 deprecated API 提示。


#### 2026-12-27（续）试驾反馈“转向太猛/易甩尾、停下后车身抖动” — 摩擦圆 + 4WS 轮角折算 + 低速粘住 + 发动机轮速口径

**用户反馈**：试驾后“转向的手感完全不对了”——太猛、易甩尾，并且停下后车身抖动；问“会不会是旧的惯性代码没改导致惯性太大”。随后补充：“轮胎的纵向最大静摩擦力应该跟着车轮转速变化，静止状态下横向应该等于纵向”，经澄清改为：**最大静摩擦按横向+纵向的合力算；轮子转起来后获得的向前摩擦也算进合力，结果可用于其他方向的最大静摩擦变小**。最终确认口径：① 总 μ 用 `lateral friction`（一次摩擦圆上限 `capTotal = lateral friction × gripMultiplier × N`，旧 `longitudinal friction` 对轮胎不再独立限幅）；② 超限时横/纵需求**同比例缩小**（标准摩擦圆）；③ “车轮转速”**根据发动机转速来，沿用现有 `getWheelSpinRate()`**，不再新增每轮角速度/角惯量；并要确认打滑时发动机 RPM 会虚高、轮胎会空转。

**诊断（三处根因，均用探针复现）**：
1. **4WS 半径被减半（“太猛”主因之一）**：`steerMaxDeg()` 原用单轴自行车公式 `atan(wheelbase/turnRadius)`（m12=30.05°），但 m12 的 `turning wheel locators` 有 4 个 → 前后同角反向，曲率 `(tanδf+tanδr)/L = 2tanδ/L` → 几何半径 = 4 m 而非数据写的 `turning radius: 8`。旧模型把 yawRate 直接写 `speed/turnRadius`，所以没暴露。2026-12-27 修前探针 t=3 s：v5.36 / ω−1.394 → R≈3.85 m；W+A 3 s yaw −213°。
2. **无摩擦圆（“太猛/易甩尾”主因之二）**：旧实现横/纵向各有独立 cap（μ_lat .80 / μ_lon .65），满油门时同时给满横向 .8N 与纵向 .65N，合成超过 μN；打滑也不消耗横向预算。改为轮式摩擦圆：横向归零需求 `fLatDemand=−vLat·(m/n)/dt` 与纵向需求（引擎/刹车/滑行拖阻）先合成 `demand=hypot(fLon,fLat)`，若 `>capTotal` 两分量同乘 `capTotal/demand`。静止无需求时横=纵=capTotal（旧 `longitudinal friction` 不再限轮胎）。**履带例外**：保留独立 `capLon=μ_lon·N / capLat=μ_lat·N`，否则双流原地转被圆压到 −21°/2 s（实测 μ_total 取 .6/.8/1.0/1.2 都一样 −21.3°~−21.8°/ω−.189），所以履带不套圆（回归 −71°/2 s）。
3. **显式逐点库仑在低速过冲 → 20 Hz 极限环（“停下后车身抖动”根因）**：不是悬挂/旧惯性。探针复现：W+A 2 s 后松油门，在 v≈0.169 m/s 时 `ω` 每 tick 在 ±0.2295 rad/s 之间换向、yaw 每 tick 跳约 0.66°（10 Hz 来回显式）；手刹+A 场景 v≈0.061、ω±0.181 同样不收敛。修复：**轮式低速粘住**（`STICK_SPEED=0.35 m/s`、`STICK_OMEGA=0.45 rad/s`）：积分后若 `!trackPhysics && !driving && brakeDecel<=0 && |gAccel|<=dragAccel+1e-9 && vmag<STICK_SPEED && |ω|<STICK_OMEGA` → 本 tick `vx=vz=ω=0`、`anyLatSlip=false`，yaw 在粘住判定**之后**才加（粘住 tick 不转）。无驱动/非脚刹/坡度不超过滑行拖阻才粘住；陡坡仍下滑、踩油门/脚刹不粘住、履带不粘（否则阻止双轮原地转）。

**改动（VehicleWheelEntity / VehicleSummary / 注释）**：
- `steerMaxDeg()`：检测 `turningWheelLocators` 中是否同时存在 `pz>0.05` 与 `pz<−0.05`；是（4WS）则 `tanδ ÷ 2`。m12 → **16.10°/轴**（m274 只前两轮 → 约 17.7° 不变）。
- `updateFrictionPhysics`：轮式分支改摩擦圆（上述）；履带分支拆出保留独立纵/横上限；`capTotal = lateralFriction × gripMultiplier × nLoad`；`capLon` 只用于履带；手刹 locked 向量 `lockCap = 轮式 capTotal / 履带 capLon`；`anyLongSlip` 在轮式“有驱动且合力圆被钳制”时置 true → `wheelSpin=anyDrive&&anyLongSlip`。
- 新增常量 `STICK_SPEED=0.35`、`STICK_OMEGA=0.45`；积分顺序改为 先 vx/vz/omega → vmag → 低速粘住 → 再 `setYRot(+ω·dt)`。
- **发动机 RPM / 轮胎空转确认**：没有改 `updateEngineSpeed`/`getWheelSpinRate()` 的结构——`wheelSpin=true` 时 `updateEngineSpeed(grounded=true)` 走 `airborneRpm(pedal, displayRpm, DT)`，`displayRpm` 向红线自由升（仪表虚高）；`getWheelSpinRate() = displayRpm/(gearboxTotalRatio·60)·2π·visualWheelRadius` 变大；`updateVisualState` 在 `getWheelSpin()` 时 `wheelAngle += getWheelSpinRate() × SLIP_WHEEL_VISUAL_SCALE × DT / visualWheelRadius` → 车轮空转。新摩擦圆下 `wheelSpin` 的触发条件由“引擎需求 > 纵向 cap”变为“有驱动且合力圆饱和”，所以带油门转向打滑也会虚高/空转。没有每轮角加速度/滑移率状态（按用户选定口径，轮速来自发动机）。
- `VehicleSummary`：爬坡抓地腿 μ 按底盘类型——轮式 `resolved.lateralFriction()`（总 μ），履带 `resolved.longitudinalFriction()`；`hasGrip` 改任一摩擦字段>0。上一轮把两者统一改成 longitudinal 的写法作废。
- 注释同步：`PartAppearance`/`ResolvedVehicle`/`PackManager`/实体字段、`updateFrictionPhysics` 头注、`wheelSpin` 注释都改为“轮式摩擦圆总 μ=lateral；履带独立上限；`longitudinal friction` 对轮胎仅兼容；发动机 RPM→轮速”。

**探针**（`tools/FrictionProbe.py`，已更新并可重复跑；新增 `ALL CHECKS OK` 断言）：
- 探针改为：轮式摩擦圆、履带独立上限、4WS `tanδ÷2`、低速粘住；新增第 8 组“停车稳定”；断言检查滑行 −2.80、巡航 8 s 零漂移、只按 A 不转、m12 W+A 2 s R∈(6.5,9.5)、松油门/手刹+A 停稳为 0、m808 原地转 yaw<−60。
- **m12 最终数值**（2780 kg、accel 4.0、brake 9.85、越野总 μ=.80、4WS 16.1°/轴）：W 2 s 8.00 m/s；松油门 1 s 5.20；巡航 pedal .412 8 s 零漂移；A only 静止 v=0/yaw=0；**W+A 从静止：0.5 s 1.98 m/s/−3.94°；1 s 3.93/−14.9°；2 s 7.07 m/s/−55.7°、ω−.888、R≈7.96 m；3 s 8.27/−115.8°；4 s 6.51/−186.9°**（`drift=true spin=true`）；8 m/s 满舵：0.5 s 8.82/−26.3°、1 s 8.58/−60.3°、2 s 5.79/−134°、3 s 3.97/−195.5°、4 s 7.03/−236°；S 2 s→5.85 rev；S+A 2 s→7.95/yaw+108.9°；8→停 1.05 s，继续 S 1 s 反向 4.05 m/s；手刹直线 1 s 2.67、手刹+A 1 s 2.56 m/s/yaw−31.85°；5° 坡 W 2 s 后手刹 3.039 m 停住；5°/15° 手刹静止位移 0，20°/25° 后轴附着不足下滑（6 s 20° −.228 m/.038；25° −.527 m/.089）；5°/15° 无输入静止 v=0，20° 起下滑（20° 6 s 4.61 m/s/−13.94 m；25° 10.63/−32.16 m）；**W+A 2 s 后松油门 5 s：v=0、ω=0、drift=false；W+A 2 s 后手刹+A 5 s：v=0、ω=0**。
- **m808 最终数值**（60000 kg、accel 1.0、track_std 1.0/.6）：A-only 2 s v=0、yaw−71.1°、ω−.746；W+A 2 s v1.19、yaw−71.27°、ω−.747；左履带全坏 W2s yaw−1.30°（方向对/幅度小）；2 m/s 手刹 1 s→0（履带仍不套摩擦圆/不进 `drifting`）。
- **旧值对比**：修前 m12 W+A 3 s yaw−213.2°/v5.48（且 4WS 半径 4 m）；修后 −115.8°/8.27 m/s；修前停车极限环 v≈0.169/ω±.2295，修后 0。

**文档**：`docs/new-physics.md` §1 数据表、§4、§7、§9、§10、§11（履带例外）、§12、§13 同步；**§14 整节重写**（14.1–14.9：数据/刚体/转向含 4WS 折算/摩擦圆与履带独立上限/半隐式+静摩擦+粘住/积分/挂接/探针结果/限制）；`docs/attachmentsdatasample.md` 注释、`docs/grade.md`/`docs/GUIDE.md` 顶部提示同步。`FrictionProbe.py` 新增断言与说明。

**未进游戏/待验收**：以上都是离线探针；无客户端可运行。**请试驾重点**：m12 四轮满舵（低速/8 m/s/高速）、m274 前轮转向、倒车、手刹甩尾、脚刹到停、坡道手刹、m808 双流原地/带油门、Shift 保持、视角转向；**确认停车后抖动是否消失、转向是否还太猛**。如果手感仍不对，下一步应先看：4WS 满舵 16.1° 是否仍偏大、摩擦圆同比例缩放是否合意、`STICK_SPEED/OMEGA` 是否让停得太突然、m808 单侧损坏偏航偏小、m12 满舵带油门仍会 `drifting/wheelSpin`（摩擦圆饱和）。

**构建**：2026-12-27 09:51:12 `./gradlew build -x test --console=plain -q` 退出 0；`build/libs/haloomnimotive-26.1.1.jar` = 8,845,019 字节（仅既有 deprecated API 提示）。


#### 2026-12-27（三）修 20 Hz 过冲 + 4WS 后轮改 30% + AWD `drive torque bias`

**用户需求**：修 20 Hz 过冲；4WS 后轮策略：将后轮转向角度改小；把 AWD 扭矩分配改成可偏后轴。补充口径（本轮问答确认）：
- 后轮改小后**保持 `turning radius: 8`**；
- 后轮≈前轮 **30%**（按 tan：`tan(rear)=0.30×tan(front)`，总 tan 保持 `wheelbase/turnRadius`）；
- AWD 增加底盘字段，语义是“最前方驱动轮→最后方驱动轮的扭矩重心”；定名 **`drive torque bias`**，0=最前、1=最后，缺省 0.5，m12=0.7；多驱动位置按纵向线性权重。

**只读分析结论（作为改动依据）**：
- 20 Hz 过冲不止低速停车：m12 8 m/s、前轮4°/8°定速/松油转弯时，`ω` 每 tick 在 −0.113↔−0.394 rad/s 间切、后轴交替打满 ±5454N，`drifting=true`；带油门 4° 甚至四轮轮换打满、`wheelSpin=true`。根因 `fLatDemand = −vLat·(m/n)/Δt` 是逐点显式清零，忽略四轮与横摆惯性耦合；上轮的低速 `stick` 只盖住停车段。
- 反打对照：旧参数（4WS 前后各 16.1°、均分 `.5`、α=1）左满舵 0.75 s 后 D 反打+全油门 2 s：ω+1.388 rad/s、slip−46.4°，反向甩过头；关后轮转向能收回（slip−2°）；松油门 4WS 也能收回。故改小后轮 + 偏后轴方向正确。

**实现**：
- `VehicleWheelEntity.LAT_SOLVE_RELAX = 0.5`：摩擦圆横向需求 `fLatDemand = −vLat·share/Δt × 0.5`（只轮式；履带分支不动——逐 tick 检查 m808 ω 恒 −0.747 无交替）。
- `REAR_STEER_RATIO = 0.30`；新增 `hasFrontSteeringWheels()/hasRearSteeringWheels()/steersBothAxles()`。
  `steerMaxDeg()` 现在是**前轮**满舵：`tan = (wheelbase/turnRadius)/(1+0.30)`（m12 23.95°）；后轮 = `atan(0.30×tan前)`（7.61°）。
  `updateFrictionPhysics` 的 `pz<0` 转向轮用同一带符号 helper `rearSteerRadFromFrontRad(radians(steerAngle))`（满舵 −7.6°）；无前轮只有后轮的旧情形保留 `−steerPhi`。
  `VehicleWheelModel` 的后轮骨骼（含 fallback wheelR1/L1）改用 `rearSteerRad = animatable.rearSteerRadFromFrontRad(steerRad)`，渲染与物理一致；前轮/仅前轮逻辑不变。
- `BaseVehicleData` 末尾新增 `double driveTorqueBias` + `DEFAULT_DRIVE_TORQUE_BIAS=0.5`；`PackManager` 读取底盘 `drive torque bias` 并 clamp 0..1；`m12.json` 加 `"drive torque bias": 0.7`（放在 turning radius 后）。
  实体缓存 `driveTorqueBias`；`applyResolvedAttributes` 从 `v.base().driveTorqueBias()` 写入。
  求解器每个驱动轮：`frontZ=maxZ`、`rearZ=minZ`，`t=(frontZ−pz)/(frontZ−rearZ)`（0最前~1最后），`w=max(0,1−|t−bias|)`，`W=Σw`，`fd = m·driveAccelSigned·w_i/W`（替换原 `/n`）。轮式摩擦圆分支用；履带保留 `m·…/n` + 左右损伤分配，不读该字段。bias=.5 等价原四轮均分；bias=0/1 分别纯前/纯后。
- 探针同步以上全部 + 新断言：m12 前满舵≈23.95°、drive_bias=0.7 首 tick 前 flon 1668/轮、后 3892/轮（7:3；.5 时 1:1）、8 m/s 前轮8° 定速最后 2 s `drifting/wheelSpin=false` 且 ω 波动<0.02；主探针 **`ALL CHECKS OK`**。

**最终探针数字（`tools/FrictionProbe.py`）**：
- m12（2780kg、accel4.0、brake9.85、offroad总μ.8、bias .7、前满舵23.95°/后7.6°）：
  - 平地 W2s 8.00 m/s；松油1s 5.20；Shift保持 pedal .412 8s → 16.000→16.000（零漂移）。
  - 静止只按 A：v=0 yaw=0，steer −23.9°。W+A 从静止：0.5s 1.96m/s/−3.84°/ω−0.247/R7.91 **drift=false spin=false**；1s 3.88/−14.55°/ω−0.476/R8.15 仍 false；1.5s 5.73/−31.61°/ω−0.687 起摩擦圆饱和（true）；**2s 7.34/−53.88°/ω−0.852/R8.61**；2.5s 8.33/−81.02°/ω−1.029；3s 8.48/−111.97°/ω−1.103/R7.69。
  - **8 m/s 定速：前轮4°/后1.2° → ω −0.156~−0.157、R51.2m（几何51.0）、drift/spin 0/40**；前8°/后2.4° → ω −0.311~−0.314、R25.6（几何25.4）、0/40；前12° → ω −0.465~−0.472、R17.1、0/40；前16° → R12.8、drift/spin 24/40；满舵23.9° → R9.0、40/40（真正极限）。**原 20 Hz 过冲在普通 4°~12° 转弯消失。**
  - S2s 5.85 rev -> S+A2s 7.40、yaw+121.55°/ω+1.426；脚刹8→停1.05s，继续S1s反向4.05；手刹直线1s 2.67；手刹+A1s 2.32m/s、yaw−36.51°、ω−0.355、drifting。
  - 坡道与前一轮相同：5°/15°手刹静止位移0；20°/25°滑（20°6s −.228m/.038，25° −.527m/.089）；5°/15°无输入静止v0，20°起滑（20°4.61/−13.94，25°10.63/−32.16）；5°坡 W2s→手刹 3.039m 停住。
  - 低速停车仍归零：W+A2s→松油5s v0/ω0；→手刹+A5s v0/ω0。
  - **drive torque bias=.7**：首tick W 前轮 flon1668/轮、后3892/轮（合计11120N）；bias.5→2780/轮；bias0→仅前、bias1→仅后（单tick顶到5454 cap）。
- m808（60000kg、accel1.0、track_std 1.0/.6）不变：A-only2s yaw−71.1°/ω−.746（drift=false spin=false）；W+A2s v1.19/yaw−71.27°/ω−.747（此时v>1→spin=false）；左履带全坏 W2s yaw−1.30°；2m/s手刹1s→0。履带逐 tick ω 稳定 −0.747/−0.787，无交替 → α只在轮式。
- **反打救车（最终参数，8→9 m/s、左满舵0.75s后D反打2s）**：
  - 当前 4WS24/7.6+bias.7，继续全油门：左打后 ω−1.022/slip+4.8° → 2s后 ω**+1.022**、slip**−26.0°**、drift/spin=true（仍反向甩过头，但较上轮 ω+1.388/slip−46.4° 轻）。
  - 同上松油门：2s后 ω+0.358、slip+6.4°、drifting=false → **能收回**；保持 pedal .412：ω+.823、slip+1.9°（仍带滑但不扩大）。
  - 关后轮转向（前轮24°、bias.7）全油门：ω+.682、slip−2.0° → 能救回（对照）。
  - 结论：后轮改小 + 偏后轴减轻但未根治“全油门反打救车”；下一步可做后轮随速度/侧滑回中或反打回正，本轮未做（用户仅要求改小后轮+偏后轴）。

**文档**：`docs/new-physics.md` §1/§10/§13/§14.1/§14.3/§14.4/§14.7 更新，§14.8/§14.9 整段重写（新数字+反打对照+限制）；`docs/m12datasample.md` 加 `drive torque bias` 字段说明并更新 turning locators 的旧 yaw 轴文字；`FrictionProbe.py` docstring/断言更新。

**构建**：2026-12-27 10:15:49 `./gradlew build -x test --console=plain -q` 退出 0；`build/libs/haloomnimotive-26.1.1.jar` = 8,845,757 字节（仅既有 deprecated API 提示）。**未进游戏**——请试驾 m12 普通转向（4°~12°）确认推头/抖动消失、急反打手感（全油门仍可能反甩，松油能收）、后轴70%是否合适；m274/手刹/坡道/履带回归。


#### 2026-12-27（四）手刹改为全轮抱死：锁死轮胎的滑动摩擦与转向无关

**用户需求**：按住手刹时应该抱死轮胎；从结果上拉住手刹时不应该还能正常控制方向，要从抱死轮胎的角度实现。

**实现**：`VehicleWheelEntity.updateFrictionPhysics` 的锁死条件由 `locked = handbrake && (trackPhysics || pz < 0)`（轮式仅后轴）
改为 **`locked = handbrake`：所有接地点都锁死**——轮式四个轮胎、履带四个接地点全部走同一个滑动摩擦向量分支。
`lockCap` 仍 = 轮式 `capTotal = lateralFriction×gripMultiplier×N`（总 μ）/ 履带 `capLon`。
锁死时 `fLon/fLat` 是 `F = −v_contact/|v_contact|·min(lockCap, (m/n)|v_contact|/Δt)` 在轮坐标的两个分量；
转回世界就是反向于接地点速度的力，**与 steering angle 无关**：锁死轮胎不能产生滚动横向力来执行转向，所以拉手刹时
A/D 只改视觉轮角，不能改变车辆方向或从甩尾中救车。四轮全锁也比旧“只锁后轴”制动更强。同步更新了顶注/字段/方法/轮胎烟等
“仅后锁”旧注释；履带原本就是四点全锁（`trackPhysics`），逻辑不变。

**探针（`tools/FrictionProbe.py` 同步 `locked = self.hb`，新增断言 `ALL CHECKS OK`）**：
- m12 8 m/s **手刹直线 vs 手刹+A**：从 t=.05 v7.608、.25 v6.038、.5 v4.076、**1.00 s v=0**，两条轨迹 yaw/ω 全程 0；
  手刹+A 的 `steer` 已到 −23.9°，但 yaw=0/ω=0，与直线完全同一结果；全程 1.00 s 停住（旧仅后轴时 1 s 还剩 2.67 m/s）。
- m12 从甩尾中（W+A 2 s）拉手刹 0.5 s，再按 A 或 D **结果完全一致**：v=3.62 m/s、yaw−68.39°、ω−0.154
  （steer 角度不同但不影响）；W+A 2 s → 手刹+A 5 s 最终 v=0/ω=0、yaw−66.36°（旧−97.55°，因为全锁后不再继续被方向盘带转）。
- 坡道（全轮抱死，m12 μ=.8）：从静止手刹 5°/15°/20°/25°/30° 位移均 0；**35° 起滑动**（35° 6s −7.992 m/末速2.642；40° −40.29 m）。
  旧仅后轴时 20° 已滑。5° 坡 W 2 s（6.28 m/s）后拉手刹，**2.110 m 停住**（旧 3.039 m）。
- 无手刹的滑行仍是 5°/15° 静止不动、20° 起滑（不变）；`STICK` 仅无驱动/无脚刹时仍归零；m808 履带回归不变
  （A-only −71.1°/ω−.746、W+A 2s v1.19/−71.27°、damage −1.30°、handbrake→0）。
- 新增断言：8m/s 手刹+A 0.5s 时 yaw/ω<1e−6、steer 确实已动 >0.25rad、1s 后 v=0；甩尾后手刹 A/D 轨迹/ω 差<1e−9 而 steer 差>0.1。

**文档**：`docs/new-physics.md` §9（手刹表格/坡道/手刹转向段）、§14.4（locked=handbrake 全接地点、与转向角无关）、§14.5（全轮抱死坡道：5–30° hold、35° 起滑）、§14.8（手刹/坡道/甩尾对照数字）、§14.9（限制与试驾重点）；`docs/GUIDE.md` 两处、`docs/overview.md`、`docs/m12datasample.md` 的旧“后轮抱死/手刹乘 breaking efficiency”描述同步；`FrictionProbe.py` docstring/断言。

**构建**：2026-12-27 10:23:02 `./gradlew build -x test --console=plain -q` 退出 0；`build/libs/haloomnimotive-26.1.1.jar` = 8,845,757 字节。**未进游戏**：请试驾手刹在直线/打方向/坡道的手感，确认方向确实不再可控、停车距离/坡道保持符合预期。


#### 2026-12-27（五）轮式摩擦改椭圆：横向略大于纵向

**用户需求**：让摩擦力横向略大于纵向。问答确认口径：**用现有两字段做摩擦椭圆**（不是另设固定倍数）；
**履带不变**（仍纵1.0>横0.6 的独立上限）；**手刹抱死也按同一椭圆**。

**实现**：
- `VehicleWheelEntity.updateFrictionPhysics`：删除轮式的 `capTotal = lateralFriction*N` 总μ圆，改为
  `capLat = lateralFriction*gripMultiplier*nLoad`、`capLon = longitudinalFriction*gripMultiplier*nLoad`（纵向字段重新参与轮式）。
  滚动时 `eNorm = hypot(fLonDemand/capLon, fLatDemand/capLat)`；`eNorm>1 && >1e-12` 时 `scale=1/eNorm`（原为 capTotal/demand）。
  静/无需求时两轴各有自己半轴：横向 μ_lat·N、纵向 μ_lon·N → 现有数据横向大 23~25%。
- 手刹全轮抱死（`locked=handbrake`）下，轮式不再用单一 capTotal，而是沿滑移方向取同一椭圆：
  `slip=hypot(vLon,vLat)`，`lockCap = slip / hypot(vLon/capLon, vLat/capLat)`；`fmag=min(lockCap, share*slip/DT)`，仍反向于接地点速度。
  纯直滑→capLon（μ_lon）、纯侧滑→capLat（μ_lat）、斜滑在椭圆边界。履带仍 `lockCap=capLon` 的标量独立上限。
- 抓地读取：`VehicleSummary` 爬坡抓地腿改为统一 `resolved.longitudinalFriction()`（原先轮式用 lateral，因为以前是总μ）；
  `VehicleWheelEntity.gradeResistance()` 换挡负荷改为 `longitudinalFriction*gripMultiplier`（原先用 gripLimit()=maxLateralG≈μ_lat）。
  `gripLimit()` 仍用于 `brakeAccel()` 的需求缩放（实际由求解器 capLon 钳制）。履带不变。
- 注释同步：VehicleWheelEntity/PartAppearance/ResolvedVehicle/PackManager/VehicleSummary 移除“横向是总μ、纵向兼容不用/摩擦圆”旧说法。

**探针同步（`tools/FrictionProbe.py`，`ALL CHECKS OK`）**：轮式 `cap_lat=self.mu_lat*nload`、`cap_lon=self.mu_lon*nload`；滚动 eNorm；
锁定轮式 `lock_cap = slip/hypot(vlon/cap_lon, vlat/cap_lat)`（履带仍 cap_lon）；`last_total` 末两项现在记 cap_lat/cap_lon。
新增断言：`capLat/capLon=0.80/0.65`（5454/4432N，1.2308×）、纯脚刹首tick=`mu_lon*g`、手刹静止坡道28°保持/30°下滑；
旧断言更新：手刹从8m/s停由1.00s变约1.25s、甩尾中手刹A/D不再逐位相同（放宽为yaw差<0.5°、ω<0.05、v<0.2）。

**新基线（m12 2780kg，accel4.0、brake9.85、offroad μ_lon=.65/μ_lat=.80、bias.7、满舵前24.0°/后7.6°）**：
- 椭圆 capLat=5454N、capLon=4432N；纯脚刹首tick减速度 **6.376 m/s²=0.65g**；8 m/s 脚刹到停 **1.25s**（旧 .8g 1.05s），继续S 1s 反向 **3.97 m/s**（旧4.05）。
- W 2s仍8.00 m/s（驱动4.0<0.65g），松油1s 5.20；Shift pedal.412 8s 16→16零漂移。
- W+A 从静止：0.5s 1.96/−3.84°/ω−.247/R7.91 drift=false spin=false；1s 3.88/−14.55°/−.476/R8.15 仍 false；1.5s 5.71/−31.67°/−.693/R8.24 true；**2s 7.21/−54.12°/−.855/R8.43**；3s 8.26/−112.03°/−1.106/R7.47。
- 8m/s 定速前轮4/8/12°：ω−.156/−.312/−.469、R51.2/25.6/17.1、drift/spin 0/40（20Hz仍无）；前16° R12.8 drift/spin25/40；满舵23.9° 7.98m/s/R8.4/drift40/40。
- 手刹8m/s：直线1s **1.62m/s**、+A 1s **1.53m/s**（椭圆各向异性，+A略快制动但 **yaw=0、ω=0**、steer已−23.9°）；约1.25s停。5°坡W2s后手刹 **2.575m** 停（旧2.110）。
- 手刹静止坡道：5°/15°/20°/25°/28°位移0，**30°起滑动**（30°6s v.850/−2.570m；32° v4.334/−13.111；35° v9.874/−29.870；40° v20.081/−60.746）；旧总μ.8时30°可停35°才滑。无手刹5°/15°静、20°起滑（4.608/−13.939；25°10.632/−32.160）不变；手刹+A5s归零。
- 甩尾中（W+A2s）拉手刹0.5s后：A v4.053/yaw−67.469°/ω−.2217；D v4.005/−67.365°/ω−.2142 → 差yaw **0.104°**、ω.0075、v.048（椭圆各向异性使制动力大小略随轮向变，但无正常转向权；不是旧“完全一致”）。
- drive bias首tick：.7 前1668N/轮、后3892N/轮（不变，均<capLon4432）；.5 各2780N；bias0/1 单轴被capLon 4432N钳制（旧圆5454N）。
- m808履带回归不变：A-only −71.1°/ω−.746；W+A2s v1.19/−71.27°；单边坏 −1.30°；手刹停0；履带未套椭圆。
- 反打对照（8→9m/s，左满舵.75s后D反打2s）：全油门4WS：左打后ω−1.042/slip+5.5° → 2s后 v6.47/yaw+76.81°/ω**+1.057**/slip**−27.3°**（仍反向甩过头）；松油 → v3.06/ω+.345/slip+6.5°/drift=false（能收）；pedal.412 → ω+.812/slip+2.1°；关后轮、前24°全油门 → v10.61/ω+.739/slip−3.4°（能找回右转）。

**文档**：`docs/new-physics.md` §1/§7/§9/§12/§14（§14 标题/总述/14.1/14.4/14.5/14.7/14.8/14.9）全部改为摩擦椭圆并对齐新数字；`docs/attachmentsdatasample.md` 注释、`docs/GUIDE.md`/`docs/grade.md` 顶部现行口径同步；已检索无残留“轮式总μ圆/纵向不用”等现行表述。

**构建**：2026-12-27 10:31:39 `./gradlew build -x test --console=plain -q` 退出 0；`build/libs/haloomnimotive-26.1.1.jar` = **8,845,721 字节**。**未进游戏**：请试驾确认转向是否更稳、给油推头是否好转、刹车距离/手刹变长（纵向.65g）和坡道保持（28°）是否可接受。


#### 2026-12-27（六）侧翻时按住油门自动回正（仅四个侧面）

**用户需求**：载具侧翻（指探测面为原本应该为侧面的 4 个面时）时踩油门应给一个力让载具返回来，即按住油门一会儿车自动返回。
（口径：探测面=前/右/后/左四个侧面，即 `ROLL_FACES` 的 2..5；不含正常底面0，也不含四轮朝天的顶面1。）

**实现**（`VehicleWheelEntity.updateVisualTilt`，2026-12-23 删掉的自主回正力矩以“司机油门+仅侧面”的新版本局部恢复）：
- 新常量 `ROLL_THROTTLE_RIGHT_MAX_STEP = 3.0f`（deg/tick 上限，即 ≤60°/s）；回正增益用现有 `TILT_RATE = 4.0/s`。
- 新 helper `isSideRollFace(int face) { return face >= 2 && face <= 5; }`（按 ROLL_FACES：2前/3右/4后/5左）。
- 在 `updateVisualTilt` 里，原本的 fit → landing → 摩擦翻滚 `stepP/stepR` → 悬空下压都算完后、写回 `visualPitch/Roll` 之前：
  当且仅当 `rollMode == ROLL_OVER && hullAuthoritative() && isSideRollFace(rollFace) && !airborne && isEngineRunning() && throttleLevel > 0`
  时，用
  ```
  wp = Mth.wrapDegrees(pitch0); wr = Mth.wrapDegrees(roll0);
  stepP = clamp(-wp * TILT_RATE * DT, ±ROLL_THROTTLE_RIGHT_MAX_STEP);
  stepR = clamp(-wr * TILT_RATE * DT, ±ROLL_THROTTLE_RIGHT_MAX_STEP);
  ```
  **接管（替换）** 本 tick 的 stepP/stepR（不是叠加）：避免被 fit/翻滚/悬挂项抵消，也不会加在翻滚速度上变成更快翻滚。
- 随后仍走正常 `pinHullCorner()` + `restHullOnGround()`（绕接触棱贴地），不是瞬间切模式/瞬移/位置冲量；不改 speed。
  姿态越过重心平衡角后底面重新成为探测面，现有 `updateRollMode`（底面且 `speed < ROLL_TUMBLE_MIN_SPEED` 连续3 tick）切回 `ROLL_NORMAL` → 恢复正常驾驶。
- **闸门**：远程镜像不执行（只 `hullAuthoritative()`：服务端/本地驾驶预测）；空中不执行；手刹/熄火时 rolledPedal=0 不执行；**顶面1（倒扣）不执行**（仍需右键 winch）；无油门不会自动站起（2026-12-23 的移除仍有效）。
- `throttleLevel` 来自 rolled 分支的 `rolledPedal = acceleratorPedal(driver,false,rolledHandbrake)`：W 加油门即1；S/手刹=0。侧翻期间轮/履带驱动仍被切断、引擎仍空转，这只是姿态回正力矩。
- 更新注释：`ROLL_*` 常量块、updateVisualTilt 旧“无自动回正/已删”注释、`isRolledOver` 附近加 helper。

**量级（纯数学按上式，TEMP 脚本 `roll-throttle-gain-math.py`；非游戏实测）**：从 ±90° 侧面起，3°/tick 上限、4/s 比例衰减：
- 约 **0.35s** 从 90° 降到 m12 的底面检测窗口约69.6°（之后由普通底面 fit 接手）；
- 约 **1.3s** 降到 <15°（趋于0）。
- 起步若还带速度，还要等侧翻刮地摩擦（6 m/s²）把 speed 降到 <1 m/s + 3 tick 探测滞回；从静止侧翻约半秒切回 NORMAL。倒扣 180° 测试 `sideTrigger=false`（不推）。
- 代码 build 通过；`FrictionProbe.py` 回归 **ALL CHECKS OK**（翻滚逻辑不在探针内，探针只确认本轮没碰坏地面摩擦）。

**文档**：`docs/new-physics.md` §3.3 由“已移除、无自动恢复”改为“2026-12-23 无条件力移除；2026-12-27 起仅司机油门+四个侧面恢复”，写明触发条件/公式/替换语义/不触发面/量级；§3.4停留门与 §3.5 旧说明补“回正（右键或侧面油门）”；`docs/m12-animation.md` 翻车段同步；`docs/GUIDE.md` 驾驶条目加一句。

**构建**：2026-12-27 10:55:07 `./gradlew build -x test --console=plain -q` 退出 0；`build/libs/haloomnimotive-26.1.1.jar` = **8,845,915 字节**。**未进游戏**：请试驾确认侧翻后按住 W 约1秒能自动回正、松油门/手刹立即停推、四轮朝天不触发、右键回正/翻坡滚动不回归；如回正快慢不合适调 `ROLL_THROTTLE_RIGHT_MAX_STEP`（3°/tick）。


#### 2026-12-27（七）低速动力极差 / 低挡急升：多挡箱 `shift time` 10→4 tick

**用户反馈**：载具低速状态动力极差，感觉齿比有问题；低速挡切换很快，然后困在后面几挡慢慢爬升。要求找出问题解决。

**排查（只读）**：
- 最新试驾日志（16:09–16:11）m12：`mass=3470kg grip=0.8g V8 8AT final=6.41 shiftUp=4925 R=0.35 boost=0.52`，**变速箱已从之前的 6AT 换成 trans_8sp**；m274 仍是 trans_4sp（L4, 520–600kg,grip0.8/1.5）。所以不再用 6sp 的换挡点看 m12。
- trans_8sp 齿比 3.8/3.03/2.42/1.93/1.54/1.23/.98/.78 final6.41 正常：1→2/2→3/3→4/4→5 约 **26.7 / 33.4 / 41.9 / 52.5 km/h**（shiftUp~4925=功率峰=红线附近）。比率本身无越界，非“齿比算错”；但低挡间隔只有 6.7–10.6km/h，**每个挡都要在升挡时全断扭 0.5s**。
- `Powertrain.SHIFT_TORQUE_SCALE=0.0`（全断扭） + 各 trans JSON `shift time=10 tick`（用户此前从4调到10）；`updateGear` 升挡后速度不变（平路 pedal=1 时 drag=0），下一挡不会马上掉回；所以问题不是“提前升挡/卡挡”，而是 **密齿比低挡连续升挡 × 0.5s 断扭=低挡段一半时间没有推力**。0–60km/h 需 1→2、2→3、3→4、4→5 四次升挡=2s 纯断扭。
- m274 4AT 1→2约30km/h、2→3约46、3→4约71，只3次升挡，不应与 m12 8AT 同样严重。
- 离线回放（20Hz，真实 V8/8AT 齿比+扭矩曲线、shiftUp4925、shiftTimer 全断扭、新椭圆直行 μlon=.65/bias .7；不含真实涡轮动态、非游戏实测）m12 3470kg 平路全油门 0–60 / 0–100：
  - 无增压近似：shiftTime10 → **5.5s / 11.1s**；shiftTime4 → **4.3s / 9.3s**。
  - 满增压 0.52 近似：10 → **4.95s / 8.95s**；4 → **3.75s / 7.15s**。
  - 换挡打断从0–100共3.5s降到1.4s；齿比/换挡点不变。
- 注意：前一轮 wheelSpin 横向触发改动（已按要求还原）发生在16:08:54，16:09–16:11的低动力试驾可能仍在该构建上；但 wheelSpin 只驱动空转显示/自由转/涡轮，不改变驱动力，且旧日志的8AT+全断扭已足以解释“低挡快切后无力”。两个问题分开处理。

**用户确认方案**：所有多挡变速箱一起把 `shift time` 从 10 改成 4 tick（0.5s→0.2s），保留全断扭与所有齿比；`trans_ele`(0)、`trans_heavy`(1) 已更短，不动。

**改动数据**（仅一个字段/文件）：
- `trans_4sp.json`、`trans_6sp.json`、`trans_8sp.json`、`trans_12sp.json`：`gearbox.shift time` **10 → 4**。
- 未改：齿比、final drive、reverse、质量、`SHIFT_TORQUE_SCALE`（仍0全断扭）、换挡逻辑/冷却/降挡hold、任何 Java 代码。
- `PackManager.ensureBundledPacksOnDisk()` 启动时会同步打包资源到 `run/config/haloomnimotive/packs/default_vehicle`，因此重启新 jar 后自动生效（无需手改 run/config）。

**验证**：
- 六个 transmission JSON 语法合法：4/6/8/12sp=4，trans_ele=0，trans_heavy=1；jar 内对应资源同样为4/4/4/4/0/1。
- `./gradlew build -x test --console=plain -q` 退出 0；`build/libs/haloomnimotive-26.1.1.jar` = **8,845,916 字节**，2026-12-27 16:21:10。
- **未进游戏实测**：请重启游戏（让 jar/配置同步）后试驾 m12 8AT 低速全油门：低挡换挡应明显更衔接、0–60/0–100 变快；m274 4AT/6AT/12AT 的换挡动作也会变短。若仍觉得低速很肉，下一步应查的是新椭圆纵向抓地 `.65g` 与 m12 8AT 低挡牵引/增压，而不是齿比表。

**文档**：`docs/powertrain.md` 示例与出货变速表的 `shift time` 现行值改4；旧 `shift time=10` 的加速实测表标明“旧数据/未重测”；本条 devlog。


#### 2026-12-27（八）翻车后抖动复发：1–2 角/棱支撑绕开三点支撑 → 低速低接触锁存

**用户反馈**："之前关于翻车后抖动的问题又出现了"，要求先分析不慌改；分析后在"落实"中实现。

**只读分析（本轮前）**：
- 最新日志 16:23:32–39、16:24:30–33：翻倒车 `mode=1 speed=0.00 hullGrounded=true rollSlopeValid=false`，Render/Server 20 tick 采样长期差约3.9°（roll −128.2↔−124.3 / pitch−131.4 roll55.7↔51.8）；引擎 running 但怠速（pitch/roll 多秒未动 → 不是油门回正）。按 m12 的真实 roll 几何复算，这些姿态都是 **face5**；server `face2` 是镜像期间旧值（`acceptDriverHullState` 不写 `rollFace`，`hullMirrorTicks>0` 分支直接 return，不跑 `updateRollMode(face)`）。
- **根因不是 12-23 的 threePointHold 失效，而是这次姿态只有 1–2 个接触角**：threePointHold 判据 `touching>=3` 不触发。4 个 active 角里 2–3 个悬空被 `want` 拉向地面，`restHullOnGround/pinHullCorner` 又顶回 → 每个 tick 在两个支撑解之间换（RockProbe 中 y 跳约0.485格、pitch/roll 3.7–4.4°），即20Hz抖。
- TEMP RockProbe 副本从日志姿态 `(48.6,−128.2)` 出发复现（未改项目）：H 半平面台阶 140 tick 内 **278 次方向翻转**、pitch跨度4.414°；J 小块顶 278 次、pitch3.844°/roll3.735°；原有 10 场景全 settle。仅把 hold 改≥1 虽可停住，但会在任意单角接触时冻结、阻止正常倾倒/滚坡，不采用。

**实现（`VehicleWheelEntity`，本轮）**：
1. 常量 `ROLL_LOW_CONTACT_LIMIT=2`、`ROLL_LOW_CONTACT_RELEASE_TICKS=3`、`ROLL_REST_REVERSE_STEP=0.25f`；字段 `lowContactLatchMask/Face/ReleaseTicks`、`restPrevStepP/R`。
2. `updateVisualTilt`：在 `touching` 计数时同时收集 `contactMask`（4角位掩码）。fit + hang push 后、写回姿态前：仅 `ROLL_OVER && !airborne && speed<ROLL_TUMBLE_MIN_SPEED && touching<=2 && !throttleRight` 时，若本 tick 的 `stepP/R` 与上 tick 的 `restPrevStepP/R` 都 >0.25° 且反号 → 锁存当前 `face + contactMask`、当 tick step=0；锁存期间 face/mask 相同就保持 step=0，只有**连续3 tick** face/mask 不同（真正换支撑）才释放。条件不满足或 throttleRight 时清 latch/prev，每 tick 重算。
3. `throttleRight` 提成局部布尔（条件不变），与 latch 互斥；其余油门回正、三点支撑、摩擦翻滚、下坡重力、右键 winch、力/速度/摩擦全部未改。低接触 latch 只影响停驻姿态，单调翻倒（step 同号）不受影响。
4. `startRighting()` 清 latch/prev。`acceptDriverHullState` 收到客户端 pitch/roll 后按 `rollCornersLocal + bodyToWorld + rollDetectionFace` 重算 `rollFace`（无 wire 格式变化），修 server 镜像时 face 停在旧值的问题。

**验证**：
- `tools/RockProbe.java`：默认 `FIX=true` = 当前代码（threePointHold + low-contact latch），`nofix` 可对照；新增 H（半平面台阶）/J（小块顶）场景，起始即日志姿态48.6/−128.2。默认 **13/13 `=> settles`，0 `=> OSCILLATES`**；H after240 pitch−21.58/roll−176.73，J pitch−8.81/roll−188.97（face1）；`nofix` H/J 各278次方向翻转、pitch跨度4.414/3.844。原 11 场景均不变 settle。
- `FrictionProbe.py` **ALL CHECKS OK**（本轮未碰摩擦/动力）。
- `gradlew build -x test --console=plain -q` 退出0；`build/libs/haloomnimotive-26.1.1.jar` = **8,846,664 字节**，2026-12-27 16:35:11。
- **未进游戏实测**：请重启新 jar 试：①翻到块边/单角支撑后停住应不再20Hz抖（可能先慢速倒到稳定面再停）；②原三点支撑、翻坡滚动、右键扶正、侧面油门回正仍正常；③server/client `[hull]` 的 face/pitch/roll 应一致。
- 文档：`new-physics.md` §3.4.4a 指引 + 新 **§3.4.4b**（日志证据、算法、RockProbe对照、rollFace修正）。


#### 2026-12-27（九）姿态惯性系统：pitch/roll 改为角弹簧+角速度，删除空中按角度自转/落地 blend

**用户需求**："给载具翻滚姿态写一个惯性系统，抛弃之前空中根据角度旋转得系统，载具地形适配与转向 g 力带来的倾斜都写入惯性，有问题问我"。问过并确认：①**全部姿态**含翻车/扶正统一；②**临界阻尼角弹簧**；③**按质量+roll几何算角惯量，统一 ωn/ζ 目标，G 倾角仍用现有 angle per g/spring force rate**。

**实现（VehicleWheelEntity）**：
- 常量 `ATTITUDE_SPRING_OMEGA=8.0 rad/s`、`ATTITUDE_DAMPING_RATIO=1.0`、`ATTITUDE_MAX_RATE=360°/s`、`ROLL_TUMBLE_RATE_GRIP=20/s`；字段 `attitudeInertiaPitch/Roll`。
- `updateAttitudeInertia()`（`applyResolvedAttributes` 末尾）用 rollCornersLocal 的 x/z 范围+roll.height+mass 算盒体 I_pitch=m/12(h²+l²)、I_roll=m/12(w²+h²)。
- `integrateAttitudeSpring(targetP,targetR,extraAlphaP,extraAlphaR)`：K=Iωn²、C=2ζIωn，α=(KΔθ−Cω)/I+extraAlpha（deg/s²）；半隐式更新 omega（+alpha·DT，钳360）→ angle（+omega·DT）。20Hz ζ1 无超调；90°阶跃2%约0.8s（旧 TILT_RATE≈0.75s）。
- `updateVisualTilt`：删 `justLanded`/landing/bounce/applyTakeoffSpin 及原 step 应用；`stepP/R` 仅保留为旧 TILT_RATE “wanted step”供低接触 latch 反向检测（`TILT_RATE` 不再驱动实际角度）。
  - NORMAL：fit + G(latG/longG tiltDegPerG) 为 target → 弹簧。
  - AIR：无弹簧，仅 angle+=omega·DT，保留离地角速度（不再由离地角度产生翻转）；落地同一 omega 进弹簧。
  - ROLL_OVER：fit target（含三点/低接触 hold）；速度≥1 时 tumble 不再直写 angle，而是接触摩擦把 ω 以 20/s 伺服到滚动约束 (−along·rate, side·rate)；悬空侧 3.5°旧 step → 额外角加速度 dir·3.5/DT²。
  - 低接触 latch：仍按 step 反向检测；latch 时 ω=0 并保持角度（RockProbe 13/13 仍 settle）。
  - 油门回正：条件不变，但 target=0 经同一弹簧积分（旧 3°/tick step / `ROLL_THROTTLE_RIGHT_MAX_STEP` 删除）。
  - 右键 winch：`startRighting` 清 rates/latch，`stepRighting` 用同一临界弹簧目标0，30 tick 后残余归0→NORMAL；删 `rollRightPitch0/Roll0`/smoothstep。
  - 删 `TAKEOFF_SPIN_GAIN/MAX/MIN`、`applyTakeoffSpin`、`detectionFaceTilt`（hullCornersAt 保留给 hullFlipped）、`LANDING_TICKS/landing*`、`BOUNCE_*/bounce*`、`startLandingBounce/stepLandingBounce`、getPitch/getRoll 的 bounce 加项、normaliseAttitude 的 landingFrom 折叠。
  - 保留：fit/三点/latch/pin/rest、rollDetectionFace/updateRollMode、下坡重力、normalise、OBB/相机（读 getPitch/getRoll 插值）。
- 网络：`VehicleHullStatePayload` 增 pitchRate/rollRate；syncHullToServer 发送；acceptDriverHullState 校验有限值/钳制/写入（不再归零）并重算 rollFace；syncRollState 进 RIGHTING 时清 rates+latch，handover 有角惯性。

**RockProbe**：同步惯性积分（FIX=true 新、nofix 旧直接 step 对照；加 pitchRate/rollRate）。默认 **13/13 settles、0 OSCILLATES**；H 240 tick 后 pitch−23.12/roll−176.01、J pitch−9.38/roll−189.58（face1）。nofix H/J 仍各278次翻转/140 tick、pitch跨4.414/3.844——惯性接入没有带回停驻20Hz抖。F/F2（2格悬崖掉落）在新惯性下会保持角速度多转后落稳，探针仅作停驻回归，不代表完整碰撞/多人模型。
**其他验证**：FrictionProbe.py ALL CHECKS OK；`gradlew build -x test --console=plain -q` 退出0；`build/libs/haloomnimotive-26.1.1.jar` **8,846,326 字节**（2026-12-27 16:48:06）。**未进游戏实测**：请重启试驾——①过坡/过坎车壳有惯性滞后，不再瞬间贴；②飞坡后按离地时的角速度转，不再按倾斜角度硬加翻转；③落地有自然回弹/衰减；④转弯给油 G 倾斜有延迟；⑤翻车后滚坡/停驻/右键扶正/侧面油门回正仍工作。可调常量在 VehicleWheelEntity 顶部：`ATTITUDE_SPRING_OMEGA`、`ATTITUDE_DAMPING_RATIO`、`ATTITUDE_MAX_RATE`、`ROLL_TUMBLE_RATE_GRIP`。
**文档**：new-physics §3.3 加旧油门公式被 §3.6 取代的注记，§3.4.4b 更新惯性后 H/J 终值，新增 §3.6 姿态惯性；m12-animation §4 顶部加历史提示；devlog 本条。


#### 2026-12-27（十）翻车后其他面着地按 μ=0.2 溜车

**用户需求**："翻车之后其他面着地也应该溜车，按μ=0.2算"。

**改动**（`VehicleWheelEntity.runPhysicsAndMove` 的 ROLLED 分支）：
- 新增 `ROLL_OTHER_FACE_MU=0.2`。`rollFace != FACE_BOTTOM`（侧面/车顶/前/后等着地）时，滑动摩擦 `friction = μ·g·cos(rollSlopeDeg)`（无坡度信息时cos=1）；`speed=max(0,speed-friction*DT)`。
- 删除旧 `ROLL_ROLL_FRICTION=0.5` 和“`rollSlopeDeg>=ROLL_SLOPE_STOP_DEG(6°)` 用0.5、否则用6.0”分支。平地非轮面由6.0 → **1.962 m/s²**（μ.2g），残留速度滑得更远。
- `rollFace==FACE_BOTTOM`（轮子/底面朝下、等待回正判定的短暂状态）仍用 `ROLL_SLIDE_FRICTION=6.0` 快速停稳；否则翻正前会久滑。
- 不变：`updateRollGravity`（slope≥6°时 `g·sinθ·ROLL_ROLL_ACCEL_FACTOR(.6)` 下坡加速度、朝下坡转向、wallSliding 抑制、θ<6°且speed<0.25归零）、翻滚角速度约束、惯性姿态系统、其他物理。
- `tools/RollSlopeProbe.java` 同步 μ=.2·cosθ；表见 new-physics §3.4.3。

**验证（RollSlopeProbe, 20Hz, 40格坡, 20s）**：
- **平地已有8m/s**：旧6 m/s²约滑5.3格；新μ.2 **16.1格** 才停（4.0s）。
- 5°初速8：16.2格停；10°初速8：35.5格停；20°初速8：4.8s到底末速8.81；30°：3.8s末速12.79。
- 静止起步：0~5°停住；6/8/10/15° 20s只蠕动0.6/0.8/1.0/1.5格（旧模型离散顺序的小残蠕）；20° 20s到35.8格末速3.48；30°7.9s到底末速9.97；45°5.3s到底末速14.91。约 **>18.4°**（atan(μ/.6)）才是静止明显下滑的阈值。
- 构建：`gradlew build -x test --console=plain -q` 退出0；`build/libs/haloomnimotive-26.1.1.jar` **8,846,372 字节**，2026-12-27 16:51:59（FrictionProbe无关此分支，本轮未碰轮式摩擦）。
- **未进游戏实测**：请重启后试：翻滚带初速在平地明显溜得更远；侧面/顶面在坡上按μ.2滑/滚；轮子落地后仍较快停稳并恢复控制。
**文档**：new-physics §3.4.3 重写现行公式/新表（旧6/0.5表替换并标历史）；RollSlopeProbe。


#### 2026-12-27（十一）姿态地形适配调慢：ωn 8→6、角速度帽360→120、去掉悬空额外角加速度

**用户反馈**："载具地形适配速度太快了，或者是说探测点没探测到方块时下落的速度太快了。"

**原因**（上一轮惯性系统的两处过猛）：
- 全局角速度帽 `ATTITUDE_MAX_RATE=360°/s`，而旧直接跟随的上限是 `ROLL_MAX_STEP=6°/tick=120°/s`；大目标/失支撑时可快3倍。
- 把旧悬空侧 `+3.5°/tick` 直接换成 `extraAlpha=3.5/DT²=1400°/s²`，再叠加深坑 fit 目标（want=w.y−24）和360帽，探测点没探到方块时会瞬间被拽到高角速度。

**改动**（VehicleWheelEntity 常量/积分；RockProbe 同步）：
- `ATTITUDE_SPRING_OMEGA 8.0 → 6.0` rad/s（ζ仍1）。小角度响应略慢，90°阶跃在120帽下约**1.25s**到2%（旧8/360约0.8s；旧直接TILT_RATE≈0.75s）。
- `ATTITUDE_MAX_RATE 360 → 120°/s`（普通与翻车同一帽，回到旧的6°/tick上限）。新增 `ROLL_RIGHTING_MAX_RATE=360°/s`，仅 `rollMode==ROLL_RIGHTING` 的右键 winch 使用（180°回正约1.15s，仍能在30 tick=1.5s窗口内完成）；其他状态不享受。
- 悬空侧 `extraAlphaP/R` 置0：旧`stepP/R +=±3.5°`仅保留给低接触 latch 的反向检测；实际倾倒由 fit target + 120°/s 帽负责。不再有“没探到方块猛地下坠”的额外角加速度。
- 其他不变：惯性积分/质量几何惯量、G lean target、空中只保角速度、翻滚速率伺服、油门/winch target0、低接触latch、μ=.2溜车等。

**验证**：
- `tools/RockProbe.java`：current **13/13 `=> settles`、0 OSCILLATES**；H 240tick终值 pitch−20.77/roll−179.42，J pitch−5.21/roll−187.04（face1）。nofix H/J仍278次翻转（对照未动）。变体扫过ωn 5/6/7/8、cap120/150/360、alpha0/1，全部仍13 settle。
- 数值（20Hz）：wn6 cap120 from90→0 约1.25s（8/360→1.10s）；winch cap360 from180→0 约1.15s（<1.5s timer）；说明 slow了地形适配但 winch 不被拖坏。
- `gradlew build -x test --console=plain -q` 退出0；`build/libs/haloomnimotive-26.1.1.jar` **8,846,381 字节**，2026-12-27 16:57:54。
- **未进游戏实测**：请试过坡/过坎看车壳跟随是否变柔、探测点落空时是否还猛倒；若仍偏快/偏慢调 `ATTITUDE_SPRING_OMEGA` 和 `ATTITUDE_MAX_RATE`（两者相乘决定峰值角速度）；winch速度由 `ROLL_RIGHTING_MAX_RATE` 单独管。
**文档**：new-physics §3.6 常量/响应/悬空说明/终值更新+调慢Note；§3.4.4b 括注同步；m12-animation 顶部提示同步ωn。


#### 2026-12-27（十二）油门回正力随速度线性衰减：0速最大（×0.04，90°约0.6s），16km/h降到0

**用户反馈**："我之前提到的按住油门翻回来的速度太快了，而且翻回来的力应该跟速度存在以下关系：速度0时最大，速度16时最小到0。"
**确认口径**（问过）：16 是 **HUD 的 16 km/h**（内部 4.444 m/s）；0速最大力也要降，约 **0.6s** 从90°到进入底面检测窗口69.6°（此前ωn6/全弹簧约0.2s）。

**改动**（VehicleWheelEntity）：
- 新常量 `ROLL_THROTTLE_RIGHT_SPEED = 16.0/3.6 m/s`（=16km/h）、`ROLL_THROTTLE_RIGHT_STRENGTH = 0.04`。
- `integrateAttitudeSpring` 增5参重载：弹簧/阻尼力矩整体乘 `springScale`（4参调用仍=1）。油门分支使用 `springScale = 0.04 * f`。
- `f = clamp(1 - speed / (16/3.6), 0, 1)`（speed 是内部 m/s 的当前车速）。`f==0`（≥16km/h）时 `throttleRight=false`：不接管，正常 fit/tumble；0时最大。
- 仅油门回正乘这个因子；地形适配/G倾斜/右键winch/翻车弹簧仍是正常力度（winch cap360不变）。低接触 latch 的 `!throttleRight` 判定也随 f 工作。
- 旧0速恒力（ωn6 full spring，90→69.6 约0.2s）取消。

**数值表**（20Hz 临界弹簧，纯侧面90°→69.6°角度窗口，未计地形/滚车速度）：
| 车速（HUD） | 到69.6°时间 | 峰值角速度 |
|---|---|---|
| 0 km/h | **0.60s** | 62.5°/s |
| 2 | 0.65s | 59.5°/s |
| 4 | 0.70s | 55.4°/s |
| 8 | 0.85s | 45.9°/s |
| 12 | 1.15s | 32.2°/s |
| ≥16 | 无油门回正力 | — |
- `speed` 是内部 m/s（HUD km/h = ×3.6）；0速/16km/h端点按 f 线性插值。

**验证/构建**：`gradlew compileJava` 通过；`gradlew build -x test --console=plain -q` 退出0；jar **8,846,590 字节**，2026-12-27 17:04:21。**未进游戏实测**：重启后试翻倒（侧面）按住W：静止时约0.6s开始翻回、低速随速度变慢、≥16km/h时踩油门不再回正（靠滚车/右键）；右键winch timing不变（cap360/1.5s）。
**文档**：new-physics §3.6 常量、THROTTLE RIGHTING 分支与速度表；§3.3 顶部提示补充；devlog 本条。


#### 2026-12-27（十三）纠正：只让“没探到方块”的探测点按 g=5 匀加速下落，地形适配上升恢复快

**用户澄清**："我只是说改探测点下落的速度，现在地形适配上升的速度也被改了，并且探测点下落应该是匀加速运动，g取5。"

**纠正上一轮误改**：
- 恢复全局 `ATTITUDE_SPRING_OMEGA 6→8 rad/s`、`ATTITUDE_MAX_RATE 120→360°/s`；删除只为上一轮调慢加的 `ROLL_RIGHTING_MAX_RATE`（恢复单帽）。正常地形 fit/上升/G倾斜回到8/360的原速度（90°阶跃约0.8s）。
- 由于ωn变回8，为保持上一轮用户确认的油门回正0.6s/@0km/h 速度表，`ROLL_THROTTLE_RIGHT_STRENGTH` 由0.04调为 **0.0225**（有效 ωn·√scale 不变：0.6s→0.6s，2/4/8/12km/h表同前）。
- `ROLL_OTHER_FACE_MU=.2`、翻车惯性、三点/低接触latch、油门速度衰减16km/h端点等不动。

**新增：探测点缺失 g=5 匀加速**（仅 `ground[active[k]] == NaN` 的 active 探测点，且不走 threePointHold/lowContact latch/throttleRight/tumble 优先级）：
- `ROLL_PROBE_FALL_G=5.0 blocks/s²`。
- `integrateProbeFall(...)`：取缺失点当前姿态的 fit 雅可比 `jp=dy/dpitch, jr=dy/droll`（blocks/deg，用同一 bodyToWorld/0.05°差分）的平均 `avgJp/avgJr`；方向 `u=normalize(targetPitch−pitch0,targetRoll−roll0)`（fit深坑方向；退化时用−avgJ 的梯度）。`coeff = −(avgJp*uP+avgJr*uR)`；`alphaDeg = 5.0 / coeff`（deg/s²）。`pitchRate += uP·alphaDeg·DT; rollRate += uR·…` → `visualPitch/Roll += rate·DT`。
- **没有弹簧、没有阻尼、没有角速度帽**：缺失探测点的竖直加速度恒为 g=5（按jacobian换算，多个缺失点取平均），因此是真正的匀加速（角速度每 tick 线性增长）。重新有地面/方块后正常弹簧用同一个ω接管；threePointHold仍冻结悬挂角、latch仍可停驻。
- 有地面但低（`want=g`）不属于“没探到方块”，仍走正常地形弹簧；旧 `dir·3.5/DT²=1400°/s²` 额外角加速度此前已删除，保持0。
- 为何用雅可比：探测点竖直落距每轴由 pitch/roll 共同决定；直接把5°/s²当角加速度是错的。雅可比换算保证“点”的竖直加速度=5 blocks/s²（g取5），并适配不同 lever/姿态。

**验证**：`tools/RockProbe.java` 恢复 ωn8/360、新增 same g5 missing 分支。默认 current **13/13 `=> settles`、0 OSCILLATES**；H 240tick 后 pitch−21.00/roll−179.44，J pitch−5.25/roll−187.13（face1）；nofix H/J 仍各278次翻转。`gradlew build -x test --console=plain -q` 退出0；jar **8,847,296 字节**，2026-12-27 17:12:55。**未进游戏实测**：请重启试——①正常过坡/过坎车壳上升跟随应恢复到上一轮前的快；②单轮/多轮悬空（脚下没方块）时应看到匀加速倾倒，不是瞬间被弹簧拽下去，也不是一卡一卡恒速；③翻车停驻/抖动/右键winch/油门速度衰减（0速0.6s，16km/h为0）仍正常。
**文档**：new-physics §3.6 常量/响应/悬空/latch/验证及"2026-12-27修正"注记；§3.3顶部；m12-animation 顶部；devlog 本条。


#### 2026-12-27（十四）探测点地形适配的“抬高”只在原版碰撞箱接地（onGround）时允许

**用户需求**："仅在载具原版碰撞箱接触地面时探测点地形适配抬高，也就是说原版碰撞箱悬空时不做地形适配的抬高"。

**定位/改动**（`VehicleWheelEntity.updateVisualTilt`）：
- `updateVisualTilt` 在 tick 末 `updateObbState()` 里运行（可控端 `runPhysicsAndMove()` 的 `move()` 之后；服务端同理），所以 `this.onGround()` 是本 tick 原版碰撞箱接地结果。
- want 计算处新增 `boolean allowProbeRaise = this.onGround()`。`wantK = g < base−TILT_SUPPORT_DROP ? g : Math.max(g, base)` 后：
  - `onGround()==true`：不变（正常地形适配可抬高上台阶）。
  - `onGround()==false`：`wantK = Math.min(wantK, w.y)`（w=当前 active 角点世界坐标）→ **探针目标不得高于角点当前高度**，只能下降/贴低。这样即便探针射线在1格 supported 范围内看到更高地面，也不会把车壳拉高；等原版箱接地后才恢复上抬。
- 不影响：`anyMissingProbe`(NaN) 的 g=5 匀加速下落（NaN want 是 w.y−24，不经过该 clamp 上限问题）、三点支撑/低接触 latch、G 倾斜（fit 之后加到 targetPitch/Roll，不经过此 clamp）、`rollMode!=NORMAL` 的 `restHullOnGround` 位置摆放、油门回正速度衰减、翻车 μ=.2、惯性弹簧(ωn8/360)等。
- `RockProbe` 不模拟原版碰撞箱（它只重放 probe fit），所以该 gate 只在 `VehicleWheelEntity` 生效，RockProbe 13/13 settle 仍作为其它回归。

**验证**：`gradlew build -x test --console=plain -q` 退出0；jar **8,847,362 字节**，2026-12-27 17:30:39；`git diff --check` 通过；RockProbe current 13/13 settles、0 OSCILLATES（未受 gate 影响）。**未进游戏实测**：请重启试——①在空中（原版碰撞箱悬空、探针仍能看到下方/前方方块）车壳不应被地形适配往上顶；②轮子/碰撞箱落地后才正常上抬上台阶；③下落/g5/翻车/油门回正/winch 不回归。
**文档**：new-physics §3.6 RAISE GATE；m12-animation 顶部；devlog 本条。


#### 2026-12-27（十五）修悬崖极速前滚翻：g5 雅可比奇点加力臂下限（α≤150°/s²）+ 下落降为 g=3

**用户反馈**："惯性怎么算的，现在载具冲下悬崖时有概率以极高的速度前滚翻旋转，找出问题，不慌改"（先只读分析）。分析后"1，并且将下落速度再改慢点"——选建议1（有下界的有效力臂），并再降下落速度。

**根因（只读复算）**：
- `integrateProbeFall` 的 g5 用当前垂直雅可比换算：`coeff= −(avgJp·uP+avgJr·uR)`，`alphaDeg=5/coeff`。m12 前对探针缺失、纯 pitch 时：pitch0 jp=.0404→124°/s²；−60 .0202→247；−70 .0138→361；−80 .007→711；−90→0（alpha→∞）；旧 guard 只挡 coeff≤1e-5，刚过门槛仍可达50万°/s²。
- 此分支无弹簧/阻尼/角速度帽（g5 uniform要求），且 `pitch/roll` 的角速度会保留进 AIR/ROLL_OVER；日志17:35:23.455→24.455 (Server) pitch −28.7→131.5（1s均速160.2°/s）；之后 ~60°/s（tumble≤60）；tumble伺服20/s反推需约2000°/s初速，符合奇异爆量。`ATTITUDE_MAX_RATE=360`只管弹簧分支，管不到这里。
- 触发条件：active探测点ground=NaN 且 !threePointHold、非latch/throttle/tumble；冲崖时NORMAL+onGround false部分探针NaN即可累计。

**修复（本轮）**：
- `ROLL_PROBE_FALL_G 5.0 → 3.0 blocks/s²`（下落再慢约40%）。
- 新增 `ROLL_PROBE_FALL_MIN_LEVER=0.02 blocks/deg`；`coeffEff = Math.max(coeff, ROLL_PROBE_FALL_MIN_LEVER)`；`alphaDeg = ROLL_PROBE_FALL_G / coeffEff`。`coeff<=1e-5`方向无效仍 return。
- 效果：正常m12前对缺失pitch0 α=3/.0404≈74°/s²（旧g5≈124）；coeff<.02时封顶 α=150°/s²（旧奇异可达数百~50万）；每tick最多+7.5°/s角速度。仍是无弹簧/阻尼/额外ω帽的匀加速（奇异区被力臂下限截断，竖直加速度略低于g=3）。
- 未动：ωn8/360正常地形弹簧、油门速度衰减/strength.0225、μ=.2、g5→g3仍只在missing为NaN且非hold/latch/throttle/tumble时触发；Raise gate等不变。
- RockProbe同步 g3/minlever；默认 current 仍 **13/13 settles、0 OSCILLATES**（H pitch−20.96/roll−179.42，J pitch−5.24/roll−187.12，轻微变化因g3）。nofix未动。
- 构建：`gradlew build -x test --console=plain -q`退出0；jar **8,847,399 字节**，2026-12-27 17:45:00；`git diff --check`0。**未进游戏实测**：重启后冲崖应不再偶发极速前滚翻；下落明显变慢。若还想更慢调 `ROLL_PROBE_FALL_G`（现3）；若α上限仍偏快调小 `ROLL_PROBE_FALL_MIN_LEVER`会提高上限，调大则降低（150 = g/floor）。
**文档**：new-physics §3.6 常量、g5段改为g3+floor、新增“极速前滚翻修复”注记；m12-animation top同步g3；devlog本条。


#### 2026-12-27（十六）更正根因：不是 g-fall 堆叠，而是地形弹簧下降目标“向下吸”→ 改为探针只抬不吸

**用户质疑**："g-fall为什么会异常堆叠？我不是模拟物体正常自由落体吗？短时间内速度不会叠那么快吧"；随后："意思就是说地形弹簧将探测点向下吸了对吧，探测点不应该主动向下吸，探测点仅保留向上抬"。问过口径并确认：**只取消低处地面的下拉，保留 NaN 缺失点的 g=3 匀加速下落**。

**撤回上一轮结论**：g=3 + 力臂下限0.02 → α≤150°/s²，1s 从静止也只有150°/s、平均角度75°；短时间叠不出日志的250°/s。上一轮把 air=false 阶段当g-fall证据不足。实际最新日志17:48:10.437→11.436 Render：`air=false,onGround=false,hullGrounded=true,fall4.91,speed15.49,pitch17.6,roll35.4` → `air=true,fall7.36,speed14.93,pitch−191.7,roll173.8`（1s矢量变化~250°）；`onGround=false && air=false` 说明 supported=true，**前探针若命中低处地面（非NaN）走ωn8/360地形弹簧**：α=64·Δθ，一 tick= α·0.05：Δθ30°→+96°/s，60°→+192°/s，90°→+288°/s（1–2 tick撞360帽）。离地后AIR仅保ω；且AIR分支不调updateRollMode→仍mode0/face0，无ROLL_OVER的60°/s tumble阻尼；pitch被缠到−295仍mode0。

**改动（VehicleWheelEntity.updateVisualTilt 的 want 计算）**：
- 非NaN探针：`wantK = g<base−TILT_SUPPORT_DROP ? g : max(g,base)` 后新增 **`wantK = Math.max(wantK, w.y)`** —— 目标不低于当前角点，**低处地面/低洼不再向下拉**。
- 原 `if(!allowProbeRaise) wantK=Math.min(wantK,w.y)` 保留 → onGround false时非NaN目标恰好=当前高度（零残差，不可抬也不下拉）；onGround true且地面高于角点时仍向上抬（上坡/台阶）。
- NaN（ground=NaN）分支不变：want=w.y−24、g3/力臂下限0.02→α≤150°/s² 仍走 integrateProbeFall（用户明确保留）。
- 其他不动：G倾斜、三点支撑/latch、ωn8/360地形弹簧、油门速度衰减、μ=.2、raise gate、AIR仅保ω等。
- tools/RockProbe.java 同步“非NaN want不低于当前角点”；current仍 **13/13 settle、0 OSCILLATE**；H/J 停在初始姿态（48.5/−128.58，face1）——没有向下吸就不再被拉翻。nofix未动。
- 构建：`gradlew build -x test --console=plain -q` 退出0；jar **8,847,420 字节**，2026-12-28 07:52:48；git diff --check0。**未进游戏实测**：重启后试冲崖/前轮先悬空：低处地面不应再把车头往下吸；g3缺失仍缓慢匀加速下落；上坡/台阶仍能抬；翻车/停驻/winch/油门回正检查回归。
**文档**：new-physics §3.6 推翻旧“g5堆叠”结论并新增 RAISE GATE+NO DOWNWARD PULL；m12-animation 顶部；devlog 本条。


#### 2026-12-28（十七）删除旧 `maximum lateral g` 字段：grip/刹车参考迁到 max(μ_lat, μ_lon)

**用户**：确认现在轮胎摩擦是横向大于纵向；"`maximum lateral g`字段是不是没用了，没用了的话把他删掉"。

**审查**：横向>纵向确认（数据：drift .4/.32、offroad .8/.65、street1/.8、sport1.5/1.2、race2/1.6；代码 capLat=μ_lat×grip×N，capLon=μ_lon×grip×N，轮式椭圆）。`maximum lateral g` **还不是完全没用**：
- `PartAppearance` / `ResolvedVehicle` / `VehicleWheelEntity` 字段传递；
- `VehicleWheelEntity.gripLimit()` 仅用于 `brakeAccel()` 的刹车需求缩放（`BRAKE_REF*(gripLimit/REF_GRIP)*massScaled*brakingEfficiency`，最终仍被 capLon/椭圆钳）；
- `PackManager` 解析/缺省：lateral friction 缺失回退 maximum lateral g；lateral 默认1.0逻辑；
- `vehicle_wheel resolved: grip={}g` debug 日志。
- 6 出货数据中：轮式 maximum lateral g == lateral friction；track_std maxLatG1.0，但 lat.6/lon1.0（≠lat），所以不能简单用 lat 替代，否则履带刹车参考变弱。

**迁移与删除**：
- `VehicleWheelEntity.gripLimit()`：`maxLateralG * gripMultiplier` → **`Math.max(lateralFriction, longitudinalFriction) * gripMultiplier`**；出货数据下：轮式=lat(.4/.8/1/1.5/2)、track_std=max(.6,1.0)=1.0 — 与原 maximum lateral g 完全一致 → 刹车需求/受损缩放/诊断值不变。
- debug `grip=` 同用 `Math.max(lateralFriction, longitudinalFriction)`。
- `PackManager`：删 `maximum lateral g` 解析与 `maxLateralG` resolve 变量/聚合/PackManager→PartAppearance→ResolvedVehicle 构造实参；默认改为 `lateralFriction<=0 → 1.0`（旧的“从 maximum lateral g 回退”取消）；`longitudinalFriction<=0 → lateral*(tracked?1.6:0.8)` 不变。
- `PartAppearance`/`ResolvedVehicle` 删除 record 字段（构造参数顺序同步）；`VehicleWheelEntity` 删除 `maxLateralG` 字段与赋值。
- 删除 6 个源 JSON（wheel_drift/offroad/race/sport/street + track_std）及 run/config 的 6 份运行同步副本里的 `"maximum lateral g"`；JSON 均校验有效。旧包若还写该字段会被忽略；若旧包只写了 maximum lateral g、没写 lateral friction，现在 lateral 默认1.0（不再继承旧值）——这是删除该字段的兼容性变化。
- 文档：new-physics §1字段表/§14.1/§14字段解析/缺省全部改为已删除+新默认+grip公式；attachmentsdatasample 示例移除；GUIDE/design/powertrain 作者文档同步；历史 grade.md/devlog 保留旧口径注明历史。工具注释更新 SlipProbe/ShiftClimbProbe。

**验证**：compileJava/build 退出0；jar **8,847,137 字节**，2026-12-28 07:57:38；6 JSON valid；src/main 无 `maxLateralG` 代码引用（仅注释提到旧字段）；git diff --check通过。**未进游戏实测**：请重启——确认换胎抓地/刹车/履带原地转/损坏后 grip 缩放与改动前一致（数值应完全一样，因为参考值相同），只是 JSON 不再需要写 maximum lateral g。


#### 2026-12-28（十八）恢复“短边比长边更容易翻滚”：在 tumble 目标角速度上乘短/长边强度

**用户**："之前实现过一个内容但是后来移除了，看看能不能重新实现：载具翻车时短边应该比长边更容易翻滚"。

**找回旧实现**：devlog 2026-11-14 9478–9544：旧 `tumbleStrength = clamp(cgHeight × ROLL_TUMBLE_GRIP(4) / halfExtent − 1, 0, 1)` 分别乘 pitch(halfZ)/roll(halfX) 的翻滚步长；后来改成吃满型曲线，最后“按要求删掉按边长度/重心高度衰减”，只剩 `ω=min(60,.5v/r)`。
**为什么不能原样恢复**：旧示例的 m12 cgHeight=1.0、m274=.5；但当前数据 `roll.mass center y`：m12 .2、m274 .1、m808 1.0（m12 halfX1.345/halfZ2.315）。按旧式：m12 `0.2*4/1.345−1<0`、`0.8/2.315−1<0` → 两轴0；m274 也两轴0；只有m808侧向.33、纵向0。直接恢复会让 m12/m274 永远无法翻滚，违背“可以重新实现”的目标。

**本次恢复（边长比例部分，适配当前低重心/惯量模型）**：
- 在 `updateVisualTilt` 的 `tumbleNow` 分支：`halfX/halfZ` 已由当前4个 roll locators 取最大半宽/半长；`shortHalf=min(halfX,halfZ)`。
  - `strengthPitch = min(1, shortHalf/halfZ)`（沿行进→pitch→跨长边 halfZ）
  - `strengthRoll  = min(1, shortHalf/halfX)`（侧向→roll→跨短边 halfX）
  - `tumbleRateP = -along * rate * strengthPitch; tumbleRateR = side * rate * strengthRoll`。
- `rate` 仍然先 `min(ROLL_TUMBLE_MAX_RATE=60, deg(speed/radius)*ROLL_TUMBLE_GAIN=.5)`，再乘强度；随后 20/s 角速度伺服、当前惯性积分不动（不再回到旧直接 step 写角度）。**短轴=1，长轴<1**。
- 数值：m12 halfX1.345,halfZ2.315 → roll(short)=1.0→60°/s、pitch(long)=.581→34.9°/s；m274 halfX.935,halfZ1.279 → pitch=.731→43.9°/s；m808 halfX3,halfZ4 → pitch=.75→45°/s（短向都60）。等边两者1。
- **未恢复CG高度衰减**：因为当前低重心数据会把它归零；只恢复用户这次要的“短边更容易”。若以后想按重心高度再衰减，需要先改 mass center 数据或定一个新的 cg 基准，不要直接套旧公式。
- 其他不变：`speed<1` 的 fit/latch/三点支撑；油门回正/winch；惯性 ωn8/ζ1；`radius` 仍随实际尺寸变化（因此尺寸既影响 radius 又影响 aspect strength）。

**验证**：`gradlew build -x test --console=plain -q` 退出0；jar **8,847,245 字节**，2026-12-28 08:00:53；`RockProbe` current 13/13 settle、0 limit cycle；`RollSlopeProbe` exit0（m12侧滚是短边 strength=1，数值不受影响）；未进游戏实测：请试侧翻/前翻：相同速度下侧翻（短边）应比前/后翻（长边）滚得更快，m12 长边约58%的目标角速度；如果长边衰减太强/太弱只调 `shortHalf/halfZ` 比例（或另定系数），不要改回零 strength。

**文档**：new-physics §3.6 ROLL_OVER公式更新；m12-animation§4.2正文+参数表更新（删除“不做几何衰减”旧说明）；devlog本条。


#### 2026-12-28（十九）缺失探测点下落 g 3.0 → 0.7 blocks/s²（只调 ROLL_PROBE_FALL_G，不动 Minecraft 重力）

**用户**："g改为0.7，你应该知道是哪个g的吧"——指 `integrateProbeFall` 的缺失探测点匀加速 **ROLL_PROBE_FALL_G**（此前 g5→g3 的那个），不是 Minecraft/物理重力，也不是已删除的 maximum lateral g。
- `VehicleWheelEntity.ROLL_PROBE_FALL_G = 3.0 → 0.7 blocks/s²`；`ROLL_PROBE_FALL_MIN_LEVER=0.02 blocks/deg` 不变。
- α = g / max(coeff,0.02)：**最大 0.7/0.02 = 35°/s²**（原150），m12 front-pair pitch0 正常值≈17.3°/s²（原≈74），每 tick 最多 +1.75°/s。仍无弹簧/阻尼/速度帽，远离奇异区按点竖直 g=0.7 匀加速；NaN 缺失才触发，非NaN只抬不吸/onGround raise gate/三点/latch/throttle/tumble 优先级不变；地形上升弹簧 ωn8/360 不动。
- RockProbe `ROLL_PROBE_FALL_G=0.7`；current **13/13 settle、0 limit cycle**；H/J 终值 pitch48.58/roll−128.30（g0.7 下落更少，停在初始附近）。nofix未动。
- 构建：`gradlew build -x test --console=plain -q` 退出0；jar **8,847,245 字节**，2026-12-28 08:03:42（大小与上一版相同，字节时间更新）；`git diff --check`0。**未进游戏实测**：重启后冲崖/前轮先悬空时 NaN 探针下落应比 g3 慢约4.3倍（0.7/3），不会再被任何向下弹簧吸。
- 文档：new-physics §3.6 常量/g公式/ROLL_OVER/NaN 段全部g0.7+α≤35；m12-animation 顶部同步；历史条目保留旧值。


#### 2026-12-28（二十）g0.7 下“探测点不往下掉”的修复：低处地面也进入 g 匀加速下落（不再只有 NaN）

**用户**："有bug啊，现在探测点不往下掉了"；给出选项后确认：**“低处地面也做g匀加速下落”**（g仍0.7；重力下落不是地形弹簧向下吸）。

**诊断**：g0.7 本身仍在执行，但很小：m12 front-pair pitch0 α=0.7/.0404≈17.3°/s²，支撑0.5s只转约2°。更重要的是上一轮按用户选的“探针只抬不吸”把低地面 want 改成了当前角点，因此只要探针仍看到低地面（非NaN），就走原弹簧且 target=当前→不再向下；只有完全没探到方块（NaN）才进 g-fall。最新日志显示 g0.7 试驾支持阶段 pitch只变0~1°（无翻滚），g3旧场有mode1。Fix=把“悬空”扩大为**任何 active 探针 gap=worldCorner.y−ground > ROLL_CONTACT_GAP=0.06 或 NaN**，都受 g=0.7 重力匀加速；低地面仍不设向下 want（want=max(...,w.y) 保持）——不是弹簧吸，是自由落体。

**代码**（VehicleWheelEntity.updateVisualTilt）：
- 删除旧 anyMissingProbe；`touching/contactMask` 循环同时算 `anyFallingProbe`：非NaN且 gap≤CONTACT_GAP 才 touching，否则（NaN 或 gap>0.06）anyFallingProbe=true。
- 动态优先级不变：restLatched → throttleRight → tumbleNow → **anyFallingProbe && !threePointHold → integrateProbeFall** → 否则地形弹簧。即≥3接触的三点支撑仍冻结第4点；latch/rollRight/tumble仍优先（tumbleNow speed≥1仍走短边强度tumble）。
- `integrateProbeFall(pitch0,roll0,yaw,local,active,ground)`：收集所有悬空点（NaN 或 h−g>0.06）的雅可比平均 avgJp/avgJr；方向改统一 `uP/uR=−avgJp/avgJr / hypot`（不再用 target−current，避免G倾斜/只抬不吸后 target=current 导致方向错）；`len=hypot(avgJp,avgJr)`；`coeffEff=max(len,0.02)`；`alphaDeg=0.7/coeffEff`（≤35°/s²）；ω+=u·α·dt，angle+=ωdt；无弹簧/阻尼/速度帽。非NaN want仍只抬不吸，raise gate(onGround)不动。
- RockProbe同步：`anyFalling = NaN || gap>CONTACT_GAP`，gfall过滤同一条件，方向统一梯度。

**验证**：compile/build 退出0；jar **8,847,114 字节**，2026-12-28 08:08:55；RockProbe current **13/13 settle、0 OSCILLATE**；H/J 在 g0.7+低地面gfall下从原停驻解继续缓慢落到 `mode1 face2 y64.321 pitch−90.48 roll−227.09` / `y65.327 pitch−89.79 roll−249.22`（12s内，非限环）；说明低地面探针确实会慢慢掉了——但停驻姿态可能与之前不同。**未进游戏实测**：重启后看到低地面/悬崖时，探针应持续缓慢往下加速（g0.7 很慢）；三点支撑≥3仍不会把单个悬空角吸下；tumble/latch/油门/winch照旧。若这导致静止低接触姿态缓慢蠕变，这是 low-ground gfall 的预期副作用，可再定是否要加“低速/停驻时不触发”。
**文档**：new-physics §3.6 常量/NaN段/ROLL_OVER/只抬不吸段改为 NaN 或 gap>0.06 + 梯度方向 + g0.7；m12-animation顶部；devlog本条。


#### 2026-12-28（二十一）g 0.7→10；修复地形抬高/适配被 g-fall 拖慢：anyRaiseTarget 时仍走 ωn8/360 弹簧

**用户**："g取10，并且现在的地形适配怎么变得这么慢？我不是说了不用动地形抬高等适配的速度吗？"

**根因**：上一轮（二十）为让低处地面也 g 下落，把 `anyFallingProbe = NaN || gap>ROLL_CONTACT_GAP(0.06)`，并在 dynamics 中 `else if (anyFallingProbe && !threePointHold) integrateProbeFall` **完全替代地形弹簧**。正常上坡/地形抬高时，总有某个非接触/低处探针 gap>0.06 → anyFallingProbe=true → 整个姿态由 g0.7 的匀加速接管（α~17°/s²、无弹簧阻尼），所以地形抬高/适配变得很慢。g0.7 太小又放大了这个现象。这不是地形参数被改，而是 g-fall 分支抢占了 spring。

**修复（2026-12-28）**：
- `ROLL_PROBE_FALL_G 0.7 → 10.0`；力臂下限0.02不变 → **αmax=10/0.02=500°/s²**；m12 front-pair pitch0 α=10/.0404≈247.5°/s²（每tick≤+25°/s）。
- 低地面 g-fall 阈值从 `gap>ROLL_CONTACT_GAP=0.06` 改为 **`gap>TILT_SUPPORT_DROP=0.45`**：普通行驶的几厘米悬隙不再触发 g-fall（touching/三点仍用0.06判定）。NaN 仍算 falling。
- 新增 **`anyRaiseTarget`**：want 循环里 `allowProbeRaise(onGround) && wantK>w.y+1e-3` → true。dynamics 分支改为 `else if (anyFallingProbe && !threePointHold && !anyRaiseTarget) integrateProbeFall`；有抬高目标时落到 else `integrateAttitudeSpring(targetPitch,targetRoll)`（ωn8、ζ1、cap360），**地形抬高/上坡 adapt 速度保持原快**。无抬高目标、确有 NaN或gap>0.45 的悬空探针时仍 g10 匀加速（另 restLatched/throttle/tumble 优先）。
- `integrateProbeFall` 的参与点过滤同步 `NaN || h−g>TILT_SUPPORT_DROP=0.45`；方向仍统一 −gradient；非NaN want仍只抬不吸；raise gate(onGround)不变。
- RockProbe同步：G=10；anyFalling = NaN || gap>TILT_SUPPORT_DROP；anyRaise=(want>w.y+1e-3)；分支加 `!anyRaise`；gfall过滤gap>TILT_SUPPORT_DROP。**current 13/13 settle、0 OSCILLATE**；H `mode1 face2 y64.411 pitch−87.59 roll−235.01`，J `y64.386 pitch1.13 roll−274.43`；nofix未动。
- 构建：`gradlew build -x test --console=plain -q` 退出0；jar **8,847,178 字节**，2026-12-28 08:13:17；diff check0。**未进游戏实测**：重启后地形抬高应恢复之前 ωn8 的响应；冲崖/低处地面探针按g10（比之前快14倍）匀加速；有抬高目标时不再被g-fall拖慢；三点/latch/tumble/油门照旧。

**文档**：new-physics §3.6 常量/2026-12-27块/2026-12-28注记/ROLL_OVER/NaN段改g10+0.45+anyRaise；m12-animation顶部；devlog本条。


#### 2026-12-28（二十二）电子设备载具的牵引力控制（TC）：检测到打滑时最多削15%驱动输出

**用户需求**："装了电子设备的载具应该在检测到打滑时略微限制发动机输出来使载具重新获得抓地"。

**实现**：
- 门：`!this.electronicStability.isEmpty()`（装带 `electronic stability` 曲线的电子设备；出货4种都有；空=无电子设备→不触发）。
- 新增字段 `tractionSlip`（`anyDrive && anyLongSlip`，在摩擦求解末尾 `this.wheelSpin=anyDrive&&anyLongSlip` 后赋值；履带原地 pivot 的强制 wheelSpin 之后才加，所以不算）与 `tractionControlCut`（0..0.15）。
- 触发：`tractionControlSlip = !electronicStability.isEmpty() && (tractionSlip || drifting)`（上一 tick 摩擦解结果；轮式纵向椭圆饱和或横向甩尾/手刹滑移）；在 `updateFrictionPhysics` 末尾对 `tractionControlCut` 做指数平滑：target 0.15 或0，attack 12/s、release 4/s；`cut += (target-cut)*(1-exp(-rate*DT))`。20Hz：1tick≈6.8%、2≈10.5%、3≈12.5%、封顶15%；释放≈0.25s到37%。
- 输出：`forwardDriveAccel()` 两条 return（legacy curve + powertrain driveAccelLaunching）和 `reverseDriveAccel()` 两条 return 都乘 `(1 − tractionControlCut)`（在换挡 cut、trackDriveEfficiency、driveThrustFactor、massScaled 之后）；**只削驱动**；不改摩擦 cap/载荷/刹车/手刹/换挡/引擎转速显示（wheelSpin仍让RPM free-rev）；off-throttle/undriven无效果；track pivot不计入 tractionSlip，不削原地转向。
- 重置：`updateFrictionPhysics` 开始 `tractionSlip=false`（不贸然清 cut：forwardDriveAccel 本 tick 还要读上一 tick 的 cut）；末尾重算 tractionSlip、更新 cut；ROLL_OVER/AIR 分支清 tractionSlip+cut；remote副本不参与本地驱动。
- 常量：`TRACTION_CONTROL_MAX_CUT=0.15`，`TRACTION_CONTROL_ATTACK_RATE=12.0/s`，`TRACTION_CONTROL_RELEASE_RATE=4.0/s`。

**验证**：`gradlew build -x test --console=plain -q` 退出0；jar **8,847,452 字节**，2026-12-28 08:18:41；RockProbe 13/13 settle（TC不参与低接触测试）；diff check0。**未进游戏实测**：装任一电子设备，给大油起步/湿滑地打滑时，发动机仍显示空转（现有 wheelSpin 反馈保留）但轮上驱动力应少一点（最多15%），帮助恢复抓地；不装电子设备保持原样；刹车/手刹/换挡/履带原地转向不应被 TC 误削。若15%太轻/太重改 `TRACTION_CONTROL_MAX_CUT`。

**文档**：new-physics §8 新增“牵引力控制（TC）”，顶部电子稳定字段行/ GUIDE 电子设备注释同步；devlog本条。


#### 2026-12-28（二十三）地形适配上抬再加速：anyRaiseTarget 的 spring ×2.25 → 等效 ωn 12/ζ1/cap360

**用户**："地形适配上抬的速度太慢了，再快一些"。

**改法（只影响上抬）**：
- 新增 `TERRAIN_RAISE_SPRING_SCALE=2.25`；动态分支 `else`（非rest/throttle/tumble/gfall，包含 anyRaiseTarget）改为 `springScale = anyRaiseTarget ? 2.25 : 1.0; integrateAttitudeSpring(targetPitch,targetRoll,extraA,extraR,springScale)`。
- `integrateAttitudeSpring` 的 springScale 同时乘 K=Iωn² 和 C=2ζIωn；2.25 → **等效 ωn=8√2.25=12 rad/s**，ζ仍1（临界不超调），`ATTITUDE_MAX_RATE` 仍360°/s；普通非 raise/G 倾斜/翻车/油门回正/winch完全不变（仍是8或各自scale）。
- 原 `Mth.clamp(springScale, 0.0, 1.0)` 会把2.25截成1→等于没加速；改为 `[0,4]`（throttle scale≤0.0225等其他调用不受影响）。响应约快1.5×（12/8），90°阶跃到2%约0.54s vs 0.8s（理想临界弹簧）。
- 不改任何下降/g-fall/探针只抬不吸/raise gate/短路；仅把“上抬”弹簧加快。

**验证**：gradlew build -x test 退出0；jar **8,847,509 字节**，2026-12-28 08:25:04；RockProbe current 13/13 settle（probe不跑raise spring）；diff check0。**未进游戏实测**：重启后上坡/上台阶车壳上抬应明显更快，转弯G倾/翻车回正/下落速度不应变。若还嫌慢只调 `TERRAIN_RAISE_SPRING_SCALE`（现2.25；等效ωn=8×√scale）或改cap；不要动基础 ATTITUDE_SPRING_OMEGA(8) 以免影响G倾/回正。

**文档**：new-physics §3.6 常量/2026-12-28旧注记/ROLL_OVER/NaN段；m12-animation顶部；devlog本条。


#### 2026-12-28（二十四）工作室重构：移除地板，cmd 自存区域 + 3×3自动生成 + mark四角 + 编辑工作室页 + 放置/扩域校验

**用户需求**："现在来改一下工作室：移除工作室地板；工作室cmd在最后方添加一页“编辑工作室”，可以在那一页编辑工作室长宽（3到16）；工作室cmd放置后自动在工作室方块背后生成一个3x3的工作室区域（可以编辑长宽），4个顶点用方块模型mark标记，cmd方块所在的那一条边为放置工作方块的检测区域（比如加油站放这个区域里面），也就是说实际上工作室默认占用了3x4的空间，工作室区域内无法放置第二个cmd，阻止放置并提示位置不可用，如果防止后区域会重合或者区域内有方块也提示不可用，扩大范围遇到这个情况也提示"。

**移除地板**：删 `block/StudioBaseBlock.java`、`STUDIO_BASE_BLOCK/ITEM`、创造栏项、`blockstates/studio_base.json`、`models/block|item/studio_base.json`、`textures/block/studio_base.png`、语言键 `studio_base/row.noBase/tip.noBase`；`StudioCmdBlock.findFloorSeed/isStudioBase`、`GasStationBlock.findFloorSeed`、`StudioCmdBlockEntity.scanFloor`/旧 scanStudio 全删。`GasStationBlockEntity.floorBehind`→`studioHere()`。旧世界 studio_base 变未知方块；旧 cmd NBT 缺宽深→默认3×3。
**新区域模型**（StudioCmdBlockEntity）：NBT `studio width`/`studio depth`，默认3，范围3..16。`Studio` 类由 cmd pos/FACING/width/depth 计算：工作区=背后 width×depth，前沿行=cmd所在 width×1，**footprint=工作区+前沿行（默认3×4）**；宽度以 cmd 为中轴 offsets `-floor(W/2)..W-1-floor(W/2)`，深度1..D沿 FACING.getOpposite()。`area()`=w*d；`footprintCells()`、`areaCells()`、`cornerCells()`（工作区前后×左右四角）。`vehiclesOn` 用工作区 bounds；`stationInfos` 扫 footprint 内所有 `GasStationBlock.PART==0`（不再要求背面贴 base/朝向）；`GasStationBlockEntity.studioHere` 用 `findStudioContaining`（footprint contains）并给 vehiclesOn 车辆加油。`scanStudio` 不再扫描方块，直接返回 cmd 自身区域。
**4角 mark**：新增 `StudioMarkBlock`（无碰撞、无物品、不可破坏、RenderShape.ENTITYBLOCK_ANIMATED）+ `StudioMarkBlockEntity`（GeoBlockEntity）+ `StudioMarkModel/Renderer`（geometry 从 `models/block/mark.json` 复制到 `geo/mark.geo.json`，texture `textures/block/mark.png`）；注册 `STUDIO_MARK_BLOCK`/`STUDIO_MARK_BE` 与客户端BER；`blockstates/studio_mark.json`+占位 `models/block/studio_mark.json`。`StudioCmdBlock.setPlacedBy` 放上后半后调 `initializeNewStudio()`：宽深=3×3，放4个mark；`onRemove` 调 `removeStudioMarkers()`清4角；`serverTick` 首次补缺失mark。
**放置校验**：`StudioCmdBlockEntity.checkPlacement(level,pos,facing,3,3)` 返回错误lang key/null；顺序：①候选 cmd 在任一已有studio footprint内→`place.inWorkshop`；②新footprint与任何已有footprint相交→`place.overlap`；③新footprint各格 y..y+2 非空气（cmd待放置格dy0除外）→`place.blocked`。`StudioCmdBlock.getStateForPlacement` 调它（无效 return null，防/setblock/发射器绕过）；新增 `StudioCmdBlockItem extends BlockItem` 在 `place` 前置校验，失败 `displayClientMessage(Component.translatable(error), true)` + FAIL；Halo 用 `ITEMS.register("studio_cmd", () -> new StudioCmdBlockItem(...))`。
**编辑工作室**：`StudioEditPayload(pos,width,depth)` C2S，注册playToServer；handler检查ServerPlayer距离≤64、getBlockEntity为StudioCmdBlockEntity→`cmd.requestResize(w,d)`→发回 `StudioInfoPayload`。`StudioCmdBlockEntity.validateResize`：范围3..16（`edit.outOfRange`）；目标footprint与其它studio（排除self）相交→`edit.overlap`；`target.footprint - old.footprint` 新增格 y..y+2 有非空气方块→`edit.blocked`；新四角非空气且非StudioMarkBlock→`edit.blocked`。成功 `applyResize`：remove old 4 marks→写宽深→ensure new 4 marks→setChanged→sendBlockUpdated→notice `edit.updated`；失败存editNotice并返回。`StudioInfoPayload` 增 `width/depth/notice`，StreamCodec同步；`StudioCmdScreen` 最后tab“编辑工作室”（in last after 加油站），页内显示宽/长数值、−/+/应用/还原（clamp3..16），`pendingWidth/Depth` 仅在服务器宽深变化时同步（自动刷新不会冲掉未应用值），notice红/绿显示；`StudioEditPayload` 服务端还会action bar显示notice。
**文档**：new-physics §1加油行更新 + 新增 §15 工作室区域说明；content 燃油行更新。
**验证**：`gradlew build -x test --console=plain -q` 退出0；jar **8,861,740 字节**，2026-12-28 09:02:06（之后 mark geo 路径复制与文档更新不改class逻辑，最终构建时间/大小见结尾）；`git diff --check`通过。**未进游戏实测**：重点试①放置cmd自动3×3+4 marks默认3×4②已有工作室内放第二cmd拒绝+提示；区域重合/有方块拒绝+提示③编辑页宽长3~16与应用；扩大撞重合/方块提示不可用且尺寸不变④加油站放区域或前沿行被列出并给车里加油⑤删cmd markers无残留、创造栏无studio_base。


#### 2026-12-28（二十五）修驻车异常抖动（驻车禁 g-fall + 上抬增益加条件）；编辑工作室改用滑块

**用户**："载具异常抖动" + "将调整工作室大小的方式改为滑块"。

**抖动诊断**（最新日志 + 实体/区域存档只读解析）：
- 09:04:17 起动 m12 在雪山快速行驶；09:05:18 司机下车时 `ign=false`；之后 Server `handbrake=true`、`speed=0`、发动机停机，但 `[hull]` 的 pitch/roll 在 09:05:19–30 仍交替大幅摆动（pitch −30→−16→−25.6，roll −43→−19→−31→−22.3，约11s才停）。车停在雪坡上（周围 snow 表面高度 66→69，不是平地）；该次世界存档里没有 studio_cmd/studio_mark（排除工作室方块碰撞）。
- 根因：`restingParked` 之前不存在。驻车时 `integrateProbeFall` 仍然按 g10 对 gap>0.45 的雪坡低处探针加速，下一次 raise 目标（want>w.y）又让地形弹簧拉回，反复“压下去—拉回来”；ωn12上抬增益又对任何 `anyRaiseTarget`（任意倾斜都可能有下方角点低于 base）生效，放大了陡坡上的姿态噪声。

**修复**：
- `restingParked = rollMode==ROLL_NORMAL && speed < ROLL_TUMBLE_MIN_SPEED(1.0) && (handbrakeApplied(driver) || !isEngineRunning())`；dynamics：`anyFalling && !threePointHold && !anyRaiseTarget && !restingParked` 才走 `integrateProbeFall`。驻车/熄火/低速拉手刹时改走原 ωn8 临界地形弹簧（非NaN want只抬不吸/零下拉，NaN want仍是深坑但有阻尼），不再由g10泵姿态。
- 上抬加速 `TERRAIN_RAISE_SPRING_SCALE=2.25`（等效ωn12/ζ1/cap360）改为在 `rollMode==NORMAL && speed>0.05 && maxRaiseDemand>TERRAIN_RAISE_BOOST_MIN_LIFT=0.05 blocks` 才启用；`maxRaiseDemand`=本tick `wantK - 当前角点高度` 的最大值（真正上坡/台阶抬升）。普通倾斜稳态残差<0.05格回ωn8，避免常规贴地/坡面噪声被 stiff 放大。`anyRaiseTarget` 仍按 >1e-3 阻止 gfall 抢占。
- 全部改动限定 ROLL_NORMAL；ROLL_OVER 的 g-fall/latch/ωn8 完全不变（保护此前 RockProbe 13/13）。

**滑块 UI**（`StudioCmdScreen`）：编辑工作室页删除 `−`/`+` 与 EDIT_MINUS/PLUS_*；新增 `drawSlider`（轨道+手柄，3..16 共14档，手柄吸附整数，右侧显示值）、`clickSlider`（点轨道即定位档位）、`mouseDragged`（按住拖动实时更新 pendingWidth/Depth）、`mouseReleased`（结束拖动）。宽/长各一条水平滑块：x=190..450，y=166/220，h=10；仍保留 应用（发送 StudioEditPayload）/还原（回服务器当前宽深）与范围/不可用提示；自动刷新仍不会冲掉未应用值。提示文案改为“拖动滑块选择 3–16，修改后点应用”。
**验证**：gradlew build -x test 退出0；jar **8,862,616 字节**，2026-12-28 09:18:52；`RockProbe` 13/13 settle、`RollSlopeProbe` exit0；`git diff --check`0。**未进游戏实测**：重点试①在雪坡开一段后停车熄火/下车，车体应在约1s内稳定不再长时间摆动②行驶中上坡/上台阶仍较快上抬（但稳态坡面不抖）③编辑页两条滑块可点击/拖动，数值3..16，应用后标记移动；扩大冲突仍提示不可用。


#### 2026-12-28（二十六）翻车统一动力学：不再两套物理；加滚阻；长边只滑不翻；静止不再“不倒翁”

**用户反馈**："载具经历角度变化后还是会小幅度抖动，像弹簧？载具翻车之后先像球一样滚动一段距离直到停下来之后又像不倒翁一样弹来弹去，修复这个问题，有速度时的翻滚阻力我没看出来，翻滚方向上如果边足够长是不能让车子翻过去的，车子应该滑行，停止后车子弹来弹去也是个问题，而且看起来像是有速度和没速度走的两种物理？"

**新日志证据（09:21–09:25，09:18版）**：
- 09:22:20 mode1 face3 speed5.85→3.89→1.92→0；speed=0 后 Server/Render pitch −203→−157→−214→… 到 09:25:03 才停，期间多次 mode1 自动转回 mode0 = “不倒翁”。
- 09:24:56–09:25:02：Server mode1 speed=0.00，而 Render 同一车 speed=18.10→16.14→…→4.51，hull/pitch 由 client 镜像；Server 按自己的0速度跑一套、客户端按18跑另一套 = “有速度/没速度两种物理”。
- 根因：原 `tumbleNow=speed≥1` 分支将≥1交给20/s滚动伺服、<1交给fit弹簧（+gfall），停下后弹簧把车体来回拉正；速度又没有随 VehicleHullStatePayload同步。

**实现**：
- **统一ROLL_OVER角动力学**（替代 tumbleNow 阈值分支）：所有速度连续混合 `mix=clamp(speed/ROLL_TUMBLE_MIN_SPEED,0,1)`；先加 fit临界弹簧（权重 `1−mix`, ωn8 ζ1 cap360），再以 `grip=ROLL_TUMBLE_REST_DAMPING(5)+(ROLL_TUMBLE_RATE_GRIP(20)−5)·mix` 的一阶接触伺服把 ω 拉向 `ω_tumble=(−along·rate·sPitch, side·rate·sRoll)`（rate=min(60,deg(v/r)*.5)）。speed≥1 时弹簧权重0→旧纯滚动；speed0→旧ωn8弹簧+**5/s粘性朝ω0**；中间无跳变。**ROLL_OVER 不再走 integrateProbeFall(g-fall)**，静止的g10泵消失；低接触latch/三点支撑/油门回正/winch保留。
- **长边 cutoff**：`tumbleStrength(extent,shortHalf)=clamp((2.0−extent)/(2.0−1.5),0,1)·min(1,shortHalf/extent)`（半尺寸块）。半长≥2.0→0完全只滑；≤1.5满(再乘aspect)。m12：pitch halfZ2.315→**0**（前后不翻只滑）、roll halfX1.345→1；m274：roll1、pitch（1.279）→.731；m808：roll halfX3→0、pitch4→0（只滑）。m12横滚、m274长轴仍能翻但阻力不同。
- **滚动阻力**：非轮面且 rollingStrengthAlongVelocity>0 时，速度额外 `ROLL_TUMBLE_ROLLING_RESISTANCE=1.2 m/s² × strength`（与μ=.2的1.96 m/s²叠加）；长边strength0不加→同 μ=.2滑动，不滚。斜坡下坡拉力+0.6g sinθ保持（30°净约0.2还能滚，<~28°停）。
- **速度同步**：`VehicleHullStatePayload` 增 `speed, velocityYaw`（stream codec/构造/handler）；`syncHullToServer` 发client当前speed/velocityYaw；`acceptDriverHullState` 校验有限性并采纳（非负speed）。驾驶客户端在翻天/交还控制时主导，server不再 speed0 vs client18分叉。
- 不动：ROLL_NORMAL弹簧/raise boost/gfall、G倾、油门回正速度衰减、winch、翻车非轮面μ=.2、下坡重力、短边/长边既有行为（excepted cutoff）、低接触 latch。
- `RockProbe` 同步 speed0 特例：ωn8弹簧+5/s粘性，无gfall；13/13 settle/0 oscillates/0 slowly；H/J新终值pitch48.09/roll−130.25(face1)（旧−21/−179→再改）。`RollSlopeProbe` 加入1.2滚阻+连续rate。
**验证**：gradlew build -x test 退出0；jar **8,863,550 字节**，2026-12-28 09:35:50；git diff --check通过；RockProbe13/13。**未进游戏实测**：重点试①平地侧翻（短边）仍滚动但明显更快停、停下不再弹回/左右摇；②m12前后滚（长边）应只滑不翻转；m274长轴仍滚弱、m808只滑；③翻滚中/停车后 server日志 speed 与 Render一致；④停车熄火后小抖动消失；若滚动阻力太强/太弱调 `ROLL_TUMBLE_ROLLING_RESISTANCE`(1.2)、长边阈值调 `ROLL_TUMBLE_LONG_EDGE_ZERO/FULL`(2.0/1.5)。

**文档**：new-physics §3.6 ROLL_OVER/网络/验证，m12-animation§4.2 同步；devlog本条。


#### 2026-12-28（二十七）更正翻滚阻力：非零连续 aspect^4（不是只滑不翻）；恢复探测点 g-fall 到滚动姿态

**用户反馈**："现在翻滚之后的物理效果没了"；追问后："想要向另一个面翻滚有阻力，不要阻止探测点正常的上抬与下落的物理，是翻不过去的感觉而不是翻都不翻"。

**上一版（二十六）错在哪**：`tumbleStrength` 把半长≥2.0的边直接归零（m12 halfZ2.315→0；m808两轴0），用户实测09:40日志出现 pitch−103.4° 恒定、roll几乎不转，只有滑行→“翻滚效果没了”；同时为了消抖动把 ROLL_OVER 的 g-fall 整个去掉，被用户指为阻止探测点正常下落。

**修正（2026-12-28）**：
- 删除 `ROLL_TUMBLE_LONG_EDGE_FULL/ZERO` 硬 cutoff。改 `tumbleStrength(halfExtent,shortHalf)=(min(1,shortHalf/halfExtent))^ROLL_TUMBLE_EDGE_RESISTANCE_POWER(4)`：无零强度。
  m12 roll=1.0（60°/s）；m12 pitch=.114（60°帽后约6.9°/s，约原.581的五分之一，有阻力很难翻过）、m274 pitch=.286、m808 pitch=.316、roll1。短边仍全速、长边衰减但非禁止。
- ROLL_OVER统一律里 **恢复探测点 g-fall**：抽 `probeFallAcceleration()` 返回{alphaP,alphaR}；rolled分支当 `anyFallingProbe&&!threePointHold&&!anyRaiseTarget` 且速度<1（权重`springWeight=1−mix`）时加g-fall（g=10/力臂.02）而不是spring；否则spring权重1−mix；两者之后都叠加 **5/s粘性阻尼朝ω=0**（伺服率5+15mix、目标tumbleRate）。speed≥1 spring/fall权重0，照旧20/s rolling servo；中途连续，无阈值跳变。滚动时探头正常上抬(拟合弹簧)/下落(gfall)都保留。
- 滚阻 `ROLL_TUMBLE_ROLLING_RESISTANCE=1.2 m/s² × rollingStrengthAlongVelocity` 保留：m12侧滚+1.2（总3.16）、m12前后仅+.137；m274 p+.343；m808 p+.379。坡下滑拉力照旧。
- `RockProbe` FIX段同步gfall+5/s：13/13 settle、0 OSCILLATES、0 slowly；H/J新终值pitch39.62/roll−137.16（face1）。
- 构建：`gradlew build -x test`退出0；jar **8,863,804 字节**，2026-12-28 10:10:20；`git diff --check`0。**未进游戏实测**：重点试①前后（长边）方向：车会吃力地滚一小段/倾—翻不过去，而不是完全不滚；②侧向短边可滚并更快停；③滚动/停下仍保有探头上抬/下落；④停下无持续不倒翁回弹；⑤翻滚时Server/Render speed一致。
**文档**：new-physics §3.6 ROLL_OVER修正为当前连续aspect^4+gfall权重；m12-animation§4.2同步；devlog本条。


#### 2026-12-28（二十八）上抬改瞬时对齐（防穿模）；翻滚滑行面贴地；翻面阻力随角度/重心变化

**用户反馈**（10:18）："探测点上抬应该几乎瞬间发生，而不是像现在这样慢慢抬，现在这样穿模的情况非常明显 / 翻车时关于翻面的阻力似乎没有什么问题了，但是滑行时应该是拿面贴地而不是现在哪个角度着地就哪个角度滑行，并且翻面所需力随着角度变化/重心位置变化应该发生改变"。

**日志依据**（10:13）：mode1 face3 speed5.07→2.97→0.87 期间 pitch−42.4→−48.0→−50.6、roll92.3→92.1→92.0 基本冻结，停在 roll92°（未贴面）；speed=0 后拟合弹簧才把它拉到 roll~127/pitch~10 → 滑行是斜着滑、停下才贴面。玩家还看到上抬弹簧慢导致车壳穿模。

**改动**：
- **NORMAL 上抬瞬时对齐**：`updateVisualTilt` 动态链新增 `else if (anyRaiseTarget)` → `visualPitch=targetPitch(拟合+G), visualRoll=targetRoll`，`pitchRate=rollRate=0`。只有 onGround && 有 wantK>w.y+1e-3 时成立；非上抬/下落/静止/G松开仍走 ωn8 临界弹簧。删除已无效的 `TERRAIN_RAISE_SPRING_SCALE=2.25 / TERRAIN_RAISE_BOOST_MIN_LIFT=.05 / maxRaiseDemand`。
- **ROLL_OVER 滑行面贴地**：原先 `springWeight=1−mix`、`grip=5+15mix`（由速度单独决定）。改 `contactMix = mix × tumbleRollingStrength()`（该 tick 运动方向在可滚方向的加权强度）；`springWeight=1−contactMix`、`grip=5+15×contactMix`。m12前后方向strength .114：即使 speed≥1，springWeight≈.89，拟合弹簧把当前检测面压平贴地后再滑；m12侧向/短边 strength1 才基本走滚动伺服。停下 speed0→contactMix0→完全拟合+5/s粘性。
- **翻面所需力随角度/重心**：贴面拟合目标随姿态角偏离增长（弹簧力矩∝角度差）；面切换由既有 `rollDetectionFace` 使用 `rollMassCenter` 决定重心垂线是否越过支撑棱，所以重心偏移(如m808 cg.z=−1)也改变换面阈值。没有新增固定阈值。
- 保留上次 aspect^4 非零阻力（m12前后.114/侧1，m274 .286，m808 .316）、滚阻1.2×strength、ROLL_OVER内gfall权重1−contactMix、5/s粘性、speed同步。
**验证**：gradlew build -x test 退出0；jar **8,863,759 字节**，2026-12-28 10:19:57；`git diff --check`0；RockProbe的speed0特例（gfall+5/s阻尼）仍13/13 settle（H/J 39.62/−137.16 face1；正常模式瞬时上抬不由RockProbe测试）。**未进游戏实测**：重点试①上坡/台阶：车壳应瞬时抬到地面，不再穿模（向下过渡仍有弹簧）；②侧翻滑行：车身以一个检测面平贴地滑而不是斜角度滑；③前后长边翻：仍有阻力/基本翻不过去但会稍微倾斜；④停下无持续摇摆；⑤翻滚时 server speed与render一致。


#### 2026-12-28（二十九）翻滚阻力改为“接触面摩擦 × 支点棱 × 重心杠杆”物理力矩；不再用 aspect^4 经验指数

**用户反馈**（10:30）："翻车的翻滚阻力是不是有点太大了，载具立起来了都滚不动，按照接触面摩擦力与翻滚支点还有重心杠杆计算"。

**根因**：上一版 `tumbleStrength=(short/long)^4` 固定按底盘轴长/短边比例算，完全不知道当前哪一面贴地、重心在多高、翻向哪条棱：m12 侧/前脸朝下时 CG 离轮侧支点只有 .2，摩擦翻倒力矩 μmg·hCG 足以翻回轮子，但旧指数固定成 roll1/pitch.114、向哪个方向都一样；同时旧方向映射 `along→pitch, side→roll` 只在底面朝下成立，车立起来时速度切向轴变了，所以出现“滚不动/物理效果没了”。用户要求物理计算。

**实现**（VehicleWheelEntity）：
- 删 `ROLL_TUMBLE_EDGE_RESISTANCE_POWER` / `tumbleStrength(extent,short)`；新增 `tumbleStrengths(face)` 返回 `{pitchPos,pitchNeg,rollPos,rollNeg}`：
  - `hCG`= `rollMassCenter` 到当前贴地面 `ROLL_FACES[face]` 平面的垂直高度（法线nFace.y<0，`hCG=nFace·(CG−facePoint)/nFace.y`）。
  - 对每个 Euler 旋转轴 a：pitch 轴=`Ry(yaw)e_x`；roll 轴=`Ry(yaw)Rx(-pitch)e_z`（`R=Ry(yaw)Rx(-pitch)Rz(-roll)`）。取水平 `n=up×a_horizontal`；支撑面四角投影 `d=n·corner`，`lever(+rate)=max(d)−n·CG`、`lever(−rate)=n·CG−min(d)`（+rate 时 n·r 大的一侧被压向地，即那条是支点棱）。轴近竖直 hy<.15→该DOF自旋，strength0。
  - `strength(sign)=clamp(ROLL_OTHER_FACE_MU(0.2)·hCG/lever(sign),0,1)` = 摩擦翻倒力矩/重力回正力矩。**随姿态角度/哪一面贴地/重心x、y、z偏移变化**。
  - `tippingLevers()` helper 复用支撑面投影。
- 方向映射修正：新增 `tumbleRateProjection(pitch,roll,yaw)`：纯滚动 `ω_dir=up×v`，投影到上述真实 pitch/roll 转轴（`projPitch=−(ω·aP)`, `projRoll=−(ω·aR)`），按符号选 signed strength；只有面内切向分量翻面，过法线自旋不翻（滑行贴面）。`tumbleRollingStrength()` 同样用 up×v+proj+按符号strength，供 contactMix（贴面滑行）和 1.2×strength 滚阻使用。
- 数值（m12，平放/yaw0）：
  roof pitch .156/roll .268；front(+z)down: pitch+ (向wheels) **1.0**, pitch− (向roof) .257；right(+x)down: pitch± .116, roll+ (向roof) .149, roll− (向wheels) **1.0**；bottom .017/.030。
  m274: roof .180/.246；front pitch+1/pitch−.222；right roll+.163/roll−1。
  m808: roof .060/.100；front pitch+1/pitch−.667；right roll+.400/roll−.600；back pitch+.400/pitch−.600。
  意义：车头/车身立起来（CG靠近轮侧支点）时 μh/lever>1 →强度1，摩擦转矩足以翻回轮子；向车顶/远端支点方向 μh<lever → strength低，重力回正占优仍翻不过去——这正是要求的随角度/重心变化。
- 保留：统一连续动力学、contactMix 面贴地、NORMAL 瞬时上抬、非零 aspect 阻力（已换物理强度）、滚阻1.2×strength、gfall恢复（权重1−contactMix）、5/s粘性、signed全速/低速伺服、speed/velocityYaw同步。旧硬编码 face switch 版本在开发中被替换（因为侧躺时 Euler pitch 轴是水平世界轴，不是本地X）。
**验证**：`gradlew build -x test`退出0；jar **8,864,970 字节**，2026-12-28 10:38:18；`git diff --check`0；RockProbe (speed0统一律/gfall+5s)未受强度影响仍13/13；独立Python重放旋转矩阵/支点投影核对 m12 bottom/roof/front/right-left 输出与Java公式一致（上表）。**未进游戏实测**：重点试①车头/侧面着地时会靠摩擦/重力翻回轮子而不是卡死；②向车顶方向仍难翻；③各面滑行贴地、停下不持续弹；④胎/壳无穿模；若某方向力度不对，调 `ROLL_OTHER_FACE_MU`(.2)或 `ROLL_TUMBLE_ROLLING_RESISTANCE`(1.2)，不要恢复固定指数。


#### 2026-12-28（三十）油门回正调慢到约2s；重新加入落地惯性→悬挂晃动（一次性欠阻尼窗口）

**用户反馈**："载具踩油门回转的速度应该再慢一点，2秒左右 / 载具腾空后落地姿态变化应该有惯性导致悬挂晃动，加上这个"。已向用户确认"踩油门回转"=**侧翻后踩油门回正的翻滚过程**（不是发动机转速响应）。

**日志依据**：10:42 试驾，mode1 face5 pitch−179.1 roll63.4 speed0→等；旧 `ROLL_THROTTLE_RIGHT_STRENGTH=.0225` 有效ωn=1.2 rad/s，在20Hz+真实 `rollDetectionFace` 模拟下从该姿态回到 face0 底面判定（可交还NORMAL）约1.6s；用户感受偏快。

**实现**：
- **油门回正**：`ROLL_THROTTLE_RIGHT_STRENGTH` .0225→**.014**（ωn_eff=8√.014≈0.947，仍ζ1临界；速度因子 f=clamp(1−speed/(16km/h)) 与≥16km/h为0不变）。同模拟下日志姿态恢复时间≈**2.00s**（旧1.6s），纯侧90°→底面≈0.7s。油门回正分支只改强度，trigger/弹簧目标0/winch等不动。
- **落地悬挂惯性**（用户要求；之前旧 LANDING_TICKS/BOUNCE_* 仍保持删除，不恢复旧代码）：
  - 新常量 `LANDING_SUSPENSION_DAMPING_RATIO=0.35`、`LANDING_SUSPENSION_TICKS=36`（1.8s）、`LANDING_SUSPENSION_MIN_IMPACT=1.0 m/s`；字段 `landingSuspensionTicks`。
  - `onLanded(impactSpeed)`（真实 airborne→ground 上升沿，impactSpeed≥1.0 且 `rollMode==NORMAL`）启动计时36；`updateVisualTilt` 在 `airborne=false` 后按 ROLL_NORMAL 递减、非NORMAL清零（tick顺序：runPhysicsAndMove→onLanded → updateObbState→updateVisualTilt 同帧生效）。
  - `integrateAttitudeSpring` 在 `rollMode==NORMAL && landingSuspensionTicks>0` 时 `ζ=0.35`（否则1.0）；ωn8，因此自然频率/衰减：周期≈0.84s、过冲≈30.9%、1s后幅值≈6%、1.8s≈0.65%。空中保留角速度+落地姿态误差共同产生过冲/回弹。
  - 窗口内 NORMAL 的 `anyRaiseTarget` 瞬时对齐 gate 加 `&& landingSuspensionTicks<=0`，让弹簧自由晃动；非上抬/其他逻辑仍走欠阻尼 spring。窗口结束恢复ζ1与瞬时贴合，不留永久抖动。ROLL_OVER 落地不走该窗口。
  - 仅影响姿态/相机/OBB（同 `visualPitch/Roll`），不改速度/碰撞伤害/落地音效。
**验证**：`gradlew build -x test`退出0；jar **8,865,164 字节**，2026-12-28 10:48:20；`git diff --check`0；Python 20Hz临界/欠阻尼模拟核对油门强度（.014→2.00s）与ζ.35响应；RockProbe speed0(翻滚律)不受影响仍13/13。**未进游戏实测**：重点试①侧翻后按住油门，回正翻滚约2s完成（比旧慢约25%）；②跳台落地，车身应有1–2下明显但衰减的悬挂前后/侧向晃动，随后静止；③上坡瞬时上抬/停车不抖不被破坏；④若晃动太猛/太小改 `LANDING_SUSPENSION_DAMPING_RATIO`(.35)，持续太久改 `LANDING_SUSPENSION_TICKS`(36)，油门快慢改 `ROLL_THROTTLE_RIGHT_STRENGTH`(.014)。


#### 2026-12-28（三十一）悬挂加“上下”晃动；翻面计算摩擦改0.8；油门回正改约5秒

**用户反馈**："给悬挂添加上下的晃动 / 测试发现翻滚时载具还是有点难翻面，将计算翻面的摩擦力改为0.8 / 踩油门把翻了的车回正时间改为5秒"。

**实现**：
- **垂直悬挂晃动（仅视觉）**：新常量 `LANDING_BOUNCE_OMEGA=10.0 rad/s`、`LANDING_BOUNCE_ZETA=0.28`、`VEL_PER_IMPACT=0.10`、`MIN=.15`、`MAX=1.0` blocks/s；字段 `suspensionOffsetY/prevSuspensionOffsetY/suspensionVelY`。`onLanded` 在启动俯仰/侧倾欠阻尼窗口(36ticks/1.8s)时同时令 `suspensionVelY=-clamp(.10*impact,.15,1.0)`（先向下压缩）；`updateVisualTilt` 在挂地后每 tick 做4子步半隐式阻尼振子 `y''=-100y-5.6y'`，计时结束或非NORMAL/airborne清零。模拟：影响10m/s→压缩6.4cm、反弹2.6cm；5→3.2cm/1.3cm；周期≈0.65s，1.8s归零。`suspensionOffsetYAt(partialTick)` 插值，加到：
  - `VehicleWheelRenderer.applyRotations` 开头 `poseStack.translate(0, offset,0)`（在yaw/pitch/roll之前=世界竖直；GeckoLib根渲染不调用getRenderOffset所以放这里）
  - 实体 `firstPersonCameraAnchor`(无/有partial) 与 `thirdPersonCameraAnchor`
  - `SeatCameraAnchor.toWorld/toWorldInterp`、`VehicleLightBloomRenderer.lightWorld`
  物理、碰撞箱/OBB、座位位置保持 getY() 不变（纯悬挂视觉偏移）。俯仰/侧倾窗口本身不变。
- **翻面摩擦μ=.8**：新增 `ROLL_TUMBLE_TIP_MU=0.8`，只在 `tumbleStrengths(face)` 的 `μ*hCG/lever` 中使用；`ROLL_OTHER_FACE_MU=0.2` 仍用于非轮面滑行减速度/滚动阻力基底。强度整体×4（clamp1）：m12 roof .624/1.0；front→roof1.0（.257×4）；right→roof .596；right侧pitch± .464；front→wheels/side→wheels仍1；bottom .068/.12。m274 roof .72/.984、front→roof .888；m808 roof .24/.4、其余多数1。翻滚强度更容易到1并驱动翻面，滑行摩擦不变。
- **油门回正5秒**：`ROLL_THROTTLE_RIGHT_STRENGTH` .014→**.0021**（有效ωn .947→.367，仍ζ1临界；速度因子/16km/h归零不变）。同一20Hz日志姿态(−179°,63°)模拟：0.0225=1.6s、0.014=2.00s、0.0021=**4.95s≈5s**。只影响回正翻滚，不影响正常弹簧/发动机。
**验证**：`gradlew build -x test`退出0；jar **8,865,804 字节**，2026-12-28 11:06:32；`git diff --check`0；Python垂直振子数值模拟（上面）；RockProbe speed0翻滚律仍13/13（强度函数改动不影响其speed0弹簧）。**未进游戏实测**：重点试①飞坡落地时车身上下有明显2–3次衰减晃动且不与碰撞/相机脱节；②翻滚更容易（侧面/车头翻向车顶）；③踩油门回正约5秒，不急。调参：上下晃动幅度 `LANDING_BOUNCE_VEL_PER_IMPACT`(.10)/MAX(1.0)/ZETA(.28)/OMEGA(10)；翻面易度 `ROLL_TUMBLE_TIP_MU`(.8)；油门速度 `ROLL_THROTTLE_RIGHT_STRENGTH`(.0021)。


#### 2026-12-29（三十二）脚刹改为轮胎抱死；电子设备=模拟ABS

**用户反馈**："将刹车改为抱死轮胎，装有电子设备的载具将限制抱死力度模拟abs"。

**实现**：
- **脚刹抱死（轮式、无电子设备）**：`updateFrictionPhysics` 在 `capLon` 之后新增 `brakeLockActive = !trackPhysics && electronicStability.isEmpty() && brakeDecel>0 && mass·brakeDecel/n > capLon`——刹车力矩超过轮胎纵向上限（真实车轮抱死的同一判据）时，本 tick 全部接地点走手刹同款 `locked` 滑动路径：一个反向于接地点速度的力、摩擦椭圆沿滑移方向取边界、失去滚动横向抓地（制动中 A/D 没有转向权）、`drifting=true`（脚刹抱死双向计入，含 W 刹倒车）→ 胎烟（`HANDBRAKE_SMOKE_COUNT` 保底）+ squeal。需求仍是调好的 `brakeAccel()`（11×grip×(REF_MASS/mass)^1.5×制动效率）：重车/弱刹车（需求<上限）不锁，制动效率字段保住含义。m12 满配 3345kg：需求≈9.3 > 街胎上限≈7.85 m/s² → 抱死（直线刹停数值与旧滚动钳制相同——同一上限，只是变成不可转向的滑动）；倒车刹 6 缩放后≈5.1 < 7.85 → 不锁（物理一致）。
- **ABS（装电子设备，`!electronicStability.isEmpty()`，与牵引力控制同门）**：轮式脚刹需求钳到 **`ABS_BRAKE_LIMIT(0.9)·capLon`**——永远到不了锁定阈值，轮胎保持滚动：制动中可转向、无抱死烟/声、轮子照转；直线刹停减速度 7.07 vs 抱死 7.85 m/s²（长约 10%），即"限制抱死力度"换可控性。手刹仍是纯机械全轮锁死，ABS 不干预；履带脚刹维持原需求制（capLon 钳制，无锁可言）；TC 只削驱动、ABS 只钳刹车，互不影响。
- **轮子视觉停转**：`updateVisualState` 新增分支——`handbrake || brakeLockActive` 时 `wheelAngle` 冻结（抱死轮是滑不是滚；含手刹，修正此前手刹滑移时轮子照转；本地读数，远程观众轮照转、胎烟由服务端负责）。
- 重置点：rolled / airborne / `syncPhysicsFromServer` 均清 `brakeLockActive`；类头注释与 §7/§8/§9/§14.4、m12-animation §3.2 文档同步。
**验证**：`gradlew build -x test` 退出0；jar **8,865,999 字节**，2026-12-29 09:30:21；`git diff --check` 0。**未进游戏实测**：重点试①无电子设备车 8m/s 踩 S：四轮抱死、直行不偏、A/D 不转向、冒烟+尖啸、轮子停转；②同车装电子设备踩 S：可转向、不冒烟、刹距略长约10%；③重车/弱刹车不锁仍滚动刹车；④倒车刹不锁；⑤急弯带刹：ABS 车仍可能一起饱和侧滑（物理上限）。调参：抱死门槛隐含在 `BRAKE_REF`(11)/`REVERSE_BRAKE`(6)；ABS 力度 `ABS_BRAKE_LIMIT`(.9)。


#### 2026-12-29（三十三）cmd 第二页“载具调教”

**用户需求**：“给工作站cmd添加载具调教功能，页面插入在cmd第二页的位置‘载具调教’，以滑块的方式调整值（不一定是数据里面的率，按照大概的+1+2，-1-2之类的大块），可以调整高速锁舵率，打滑发动机功率限制率，转向过度/不足，涡轮前后段，刹车重心，载具前配重/减重，载具后配重/减重（前后配重影响总总量，重心前后高低），abs介入率，是否启用halo操控，各挡位齿比与总比，自动换挡红线蓝线；gui顺序按照常用程度与复杂程度从上到下排序；任何问题拿不准的问我”。

**设计确认**（ask 后）：调教**跟车实例保存**（NBT `tuning` 键）；刹车重心=**前后制动力分配**；配重**每格 50kg、低置降重心**（rollHeight×0.25）；过度/不足=**前后轴横抓地分配**（乘积守恒）；齿比=**百分比乘率**（每挡/总比 ±5%/格）；**应用/重置按钮**；halo 开关按用户自定义答复“**电子设备全部合为一个**”——TC/ABS/稳定曲线/halo 视角转向一个总开关（没装电子配件的车置灰）。

**实现**：
- **新类 `VehicleTuning`**（entity 包）：13 固定槽 + 每挡 1 槽的 int notch（-8..8 / ABS·TC 0..10 / 蓝线 -16..0 / 齿比 -6..6），有效值换算、int[]/NBT 序列化、逐槽钳制（恶意包推不动物理值）。
- **实体接入**（`VehicleWheelEntity`）：`applyResolvedAttributes` 先记录**基线**（baseMass/baseLockMaxRatio/baseSteerWithView/baseRollMassCenter/basePowertrain，齿比变更检测改比 basePowertrain），末尾 `applyTuning()` 把 notch 折进既有读点：锁舵 `lockMaxRatio`、电子总门 `electronicsActive`、TC 削减/ABS 钳制上限、刹车 bias（逐接地点需求权重，总量不变）、前后轴横抓地（capLatPatch，椭圆/锁定路径同用）、配重（质量 + rollMassCenter 加权前后+高低，翻滚 hCG/g 探针杠杆随之）、齿比/总比/涡轮 spool 点（重建 Powertrain）、红蓝线（`tunedGearFor` 滞回走表，`updateGear` 改用之）。司机变更（服务端 tick 检测 UUID）即发 `VehicleTunePayload`。NBT `tuning` 键读写；`ABS_BRAKE_LIMIT`/`TRACTION_CONTROL_MAX_CUT` 常量删除（默认值移入 VehicleTuning：absRate 8→0.9、tcCut 3→15%）。
- **网络**：`StudioTunePayload`(应用 C→S)、`StudioTuneInfoPayload`(页面数据 S→C，12 字段含能力位/功率峰/红线/锁舵与涡轮基值)、`VehicleTunePayload`(调教值 S→C，上车即推+应用时跟踪广播)；`StudioRefreshPayload`/`StudioEditPayload` 应答附带调教信息；注册在 registrar "6"。
- **控制台**：`StudioCmdBlockEntity.requestTune`（重扫驻车→`fromArray` 钳制→广播→NBT，无车提示 `haloomnimotive.studio.tune.noVehicle`）与 `tuneInfo()`。
- **GUI**（`StudioCmdScreen`）：页序 载具详细→**载具调教**→加油站→编辑工作室（editPage=stations+2，加油站卡下标/编号整体 -1）；双列 22px 行滑块：左列=锁舵/刹车重心/过度不足/ABS/TC/电子开关/涡轮前后段/红线/蓝线+应用/还原（y372），右列=前/后配重/总比/1..N挡（尾部超出自动压缩步距 22→14）；值文本实时换算（锁舵%、前刹%、过度+3、≈4800rpm、±50kg、115%）；无车/无涡轮/无电子置灰；2s 心跳只在服务端值变化时覆盖未应用的拖动。中英 lang 各 21 键。
- 数值例：m12 满配 3345kg 前后各 +8 格 = +800kg → 4145kg（massScaled .85→.74，加速/刹车变肉、重心同时压低→更难翻）；横抓地 ±8 格 = 前/后 ×1.24/×0.81；红线默认=功率峰（拉红线换挡不变），蓝线默认=红线（纯速度表行为不变）。
**验证**：`gradlew build -x test` 退出0；jar **8,890,873 字节**，2026-12-29 10:01:54；`git diff --check` 0；compileJava 0。**未进游戏实测**：重点试①停车开第二页：滑块拖动/值显示/应用/还原；②无电子车把开关关掉→脚刹抱死；开着→ABS 钳制不锁可转向；③配重 +8 前后 → 车明显变肉、翻车更难（重心外移+压低）；④过度 +3 → 甩尾更易、不足 −3 → 推头；⑤红线拉高/蓝线拉低 → 挡位不再在边界抖；⑥齿比 ±30% → 0-100 变化、换挡车速表随新齿比重算；⑦下车再上车/存档重载调教仍在（NBT+上车推送）；⑧同底盘第二辆车调教互不影响。调参：各槽步长集中在 `VehicleTuning`（3%/5%/1%/50kg/250rpm/5%），页面布局在 `StudioCmdScreen` 顶部常量。


#### 2026-12-29（三十四）调教页二改：单列一行一个 + 整页滚动 + 值只显示±1±2

**用户反馈**："一排只放一个，页面可以上下滚动，每一个值只给玩家看+1+2-1-2"。

**实现**（仅 `StudioCmdScreen`，网络/实体/调教模型不动）：
- **单列**：`TCOL1/TCOL2` 双列布局删除，改 `TUNE_LX=66 / TUNE_TX=150 / TTRACK_W=260` 单列 22px 行；行序仍是常用优先：锁舵→刹车重心→过度不足→ABS→TC→电子开关→涡轮前→涡轮后→红线→蓝线→前配重→后配重→总比→1..N挡。
- **滚动**：行坐标在内容系，绘制按 `tuneScroll` 偏移并套 scissor（147..366 视口）；`tuneMaxScroll = contentBottom − 366`，滚轮每格 ±2 行（44px）、0.35/帧 平滑、右侧 704px 处滚动条；**应用/还原/提示固定底部（372 行）不随内容滚**；命中带只注册视口内的行（被裁剪的行不会吞掉上方点击）。
- **值只显示格数**：`drawTuneRow` 删除所有换算文本（%/rpm/kg/过度+3 全部移除），值文本统一 `notchText`：正数 "+n"、其余原样（"-4"/"8"）；换算仍在服务端/实体内部生效（`VehicleTuning` 不变）。页首 `总质量 a → b kg` 保留（整车统计，不是某一项的值）。
**验证**：`gradlew build -x test` 退出0；jar **8,890,897 字节**，2026-12-29 10:11:16；`git diff --check` 0。**未进游戏实测**：重点试①滚轮滚动流畅、滚动条可见、底部应用/还原不动；②视口外的行不可点击、滚回来可点；③每行右侧只显示 +2/-1 之类；④挡位多的车（8+挡）滚到底能看到全部挡位。


#### 2026-12-29（三十五）调教页三改：涡轮段位合一、开关更名方向视角操控、三行滑块布局

**用户反馈**：“涡轮前后端应该只用一根滑条调整是前端还是后段，电子设备开关是什么啊，不应该是‘方向视角操控’吗 / 改为滑条上方显示名称，下方显示数值，左右显示影响(如转向过度，转向不足) / 总比与123档名称写详细一点，总齿比”。

**实现**（仅 GUI + lang；调教模型/网络/实体不动）：
- **涡轮段位一根滑条**：删“涡轮前段/后段”两行，改一行**涡轮段位**（显示 slot5，拖动同时写 slot5/6）——起增压与满增压两点**整体**沿红线平移 ±1%/格（负=前段早出低转有力，正=后段晚出高转爆发），窗口宽度不变；左右影响“前段早出/后段晚出”。
- **开关更名“方向视角操控”**：仍是同一个总开关（用户此前指示“电子设备全部合为一个”）——开=halo 视角转向生效并一并启用 TC/ABS/甩尾稳定曲线；关=纯机械（辅助全停）。没装电子配件显示“无”。
- **三行式滑块布局**：行高 22→38，每行三段——名称居中在上、`[低影响] 滑条 [高影响]` 在中、格数(+2/-1)居中在下；每根滑条都有左右影响标签（转向不足↔转向过度、偏后刹↔偏前刹、拉高速↔增扭力、减重↔加配重、降挡更早↔贴红线降挡…）；视口约 5.7 行，滚动逻辑不变（滚轮 2 行/格、应用/还原固定底部）。
- **名称细化**：总比→**总齿比**；“N挡”→**“N挡齿比”**。
- lang：新增 `tune.turboShift` 与 `tune.side.*` 22 对（中英），删除 `turboFront/turboBack`，更名 `electronics→方向视角操控`、`finalDrive→总齿比`、`gear→%s挡齿比`。
**验证**：`gradlew build -x test` 退出0；jar **8,891,924 字节**，2026-12-29 14:07:01；`git diff --check` 0。**未进游戏实测**：重点试①涡轮一行左右拖动——整窗平移、前段早出/后段晚出手感差异明显；②“方向视角操控”开关同时启停视角转向与 ABS/TC；③三行布局滚动顺畅、左右影响标签与数值位置正确；④总齿比/N挡齿比名称显示。


#### 2026-12-29（三十六）调教页四改：新增“驱动重心”滑条

**用户反馈**：“再添加驱动重心，可以调整靠前靠后（疣猪号我记得之前调整过这个，如果驱动轮不存在前后说法的话就不显示这个）”。所指即底盘 `drive torque bias`（m12 基础值 **0.7** = 前30/后70，§14 的 AWD 前后分配权重 `weight = 1−|t−bias|`）。

**实现**：
- **调教槽位扩容**：`VehicleTuning` 新增 **slot 13 `driveBias`**（−8..+8，每格 `driveTorqueBias ±3%`，钳 10..90%），`FIXED_SLOTS` 13→**14**，挡位尾巴顺移到 **14+i**。注意：旧存档里已应用的调教数组（13+n 槽）读入时 slot13 会吃到旧 1挡格数、挡位尾巴越界保持 0——旧调教的挡位格需重拖一次。
- **实体接入**：`baseDriveTorqueBias` 记录底盘值；`applyTuning` 折算 `driveTorqueBias = clamp(base + n×3%, .1..9)`，`updateFrictionPhysics` 的 AWD 权重自动随之。新访问器 `tuneDriveBiasCapable()`：**非履带 且 轮位 z 跨距 > 0.1** 才算“存在前后轴说法”。
- **网络/页面**：`StudioTuneInfoPayload`/`TuneInfo` 增加 `driveBiasCapable`；GUI 在“刹车重心”之后按条件绘制该行（行序第 3， incapable 时整行不存在、行数计数与滚动高度同步减一）；左右影响标签“靠前/靠后”（en Front/Rear）。lang 中英各 3 键。
**验证**：`gradlew build -x test` 退出0；jar **8,892,599 字节**，2026-12-29 14:09:45；`git diff --check` 0。**未进游戏实测**：重点试①疣猪号拖“驱动重心”±：前轮驱动占比变化（起步转向特性/甩尾倾向随之）；②履带车/单轴车该行不出现；③挡位滑条在新槽位下读写正常（含旧存档车）。


#### 2026-12-29（三十七）调教页五改：行距 38→48；过度/不足改 NFS19 方向（抓地↔甩尾）

**用户反馈**："每一排距离拉大点，有点误导性了 / 试试nfs19的方向？向右的值会让车子偏甩尾，向左的值会让车子偏抓地"。

**实现**：
- **行距**：`TROW_STEP` 38→**48**——三段内容（名称9+滑条10+数值9=36px）不变，行间留 12px 空隙，上下行不再粘连（38 时上一行的左右影响标签容易误读成下一行的内容）。视口约 4.5 行，滚动逻辑不变。
- **NFS19 方向**：转向过度/不足滑条左右影响标签"转向不足/转向过度"→"**抓地/甩尾**"（en Grip/Drift）。机制自三改起未变（正=后轴横抓地↓=偏甩尾，负=前轴↓=偏稳定抓地），仅玩家侧措辞换成 NFS grip/drift 口径。
**验证**：`gradlew build -x test` 退出0；jar **8,892,618 字节**，2026-12-29 16:11:59；`git diff --check` 0。**未进游戏实测**：行距观感不再误导；抓地/甩尾方向与手感对应正确。


#### 2026-12-29（三十八）调教页六改：整页统一“左抓右甩”，名称提示不动

**用户反馈**：“不不不我的意思是所有值都按照左抓右甩，不要改名称与提示”。——上一轮把“转向过度/不足”的左右标签改名“抓地/甩尾”理解窄了；正确意图是**整页凡有抓地/滑动两端的滑条统一“左=更抓地更稳、右=更松更易滑”**，名称与左右提示词保持原描述。

**实现**：
- **翻转数值映射（VehicleTuning 内部换算，GUI/网络无改动）**：
  - **刹车重心**：前刹占比 `0.5+n×3%` → **`0.5−n×3%`**——负（左）=偏前刹（稳/抓），正（右）=偏后刹（松/易甩）；左右提示词随真实端点对调为左“偏前刹”右“偏后刹”。
  - **ABS介入率**：`0.5+n×5%` → **`1.0−n×5%`**——左0=介入最强1.0、右10=最弱0.5；**默认格 8→2**（仍=0.9）；提示词对调左“介入强”右“介入弱”。
  - **打滑功率限制**：`n×5%` → **`(10−n)×5%`**——左0=限制最强50%、右10=不削；**默认格 3→7**（仍=15%）；提示词对调左“限制强”右“限制弱”。
- **还原五改的标签改名**：转向过度/不足左右标签“抓地/甩尾”→**还原“转向不足/转向过度”**（其方向本就符合左抓右甩：右=后轴横抓地↓）；en Grip/Drift→Understeer/Oversteer。
- **本就符合方向的不再动**：高速锁舵率（左锁死=稳）、驱动重心（左靠前=稳）、转向过度/不足；涡轮段位/红蓝线/配重/齿比无抓滑两端，维持原向。
- **迁移提醒**：翻转使**旧存档里已应用过的刹车重心/ABS/TC 格数含义反转**（如旧 ABS 8 格原=0.9、现=0.6）——试驾过的车需重拖这三项。
**验证**：`gradlew build -x test` 退出0；jar **8,892,605 字节**，2026-12-29 16:15:57；`git diff --check` 0。**未进游戏实测**：重点试①刹车重心向右=后刹多→刹车间尾部更活；②ABS 向右=更容易抱死；③TC 向右=打滑更少被削；④名称/提示词全部保持原样。


#### 2026-12-29（三十九）高速锁舵提示词改“锁/不锁”

**用户反馈**：“高速锁舵应该只有从不锁到锁吧，高速灵敏是什么鬼”。——该滑条本质是 `lockMaxRatio`（满速保留的舵量比例），“高速灵敏”是自造词。

**实现**：仅换左右提示词（方向/机制不动，左=更锁=更稳符合左抓右甩）：左“高速锁死”→**“锁”**、右“高速灵敏”→**“不锁”**（en Locked/Unlocked）；§16 行1 同步注明“从不锁到锁”。
**验证**：build 退出0；jar **8,892,594 字节**，2026-12-29 16:17:15；`git diff --check` 0。**未进游戏实测**：提示词观感。


#### 2026-12-29（四十）调教页八改：值=名义量（锁舵0=不锁；ABS/TC 还原翻转）

**用户反馈**：“高速锁舵率不锁应该是0吧 / 怎么感觉给玩家看的值全出问题了？abs介入强反而是负的”。——六改为把强端朝左翻转了 ABS/TC 的数值映射，造成“介入强=0、不锁=+8”这种**数字与名称相反**的读数；锁舵的双极 ±（0=原厂半锁）同样反直觉。

**实现**（确立“**值=名义量**”规则：量型滑条 0=没有该效果、右=更多；平衡型滑条 0=居中、负=稳端、正=甩端，左抓右甩在平衡型上依旧成立）：
- **高速锁舵率改绝对量**：`steerLock` 槽 -8..+8（底盘值±3%）→ **0..10**，`lockMaxRatio = clamp(1.0 − n×10%, 0.15..1.0)`——**0=不锁**（满速保留全部舵量）、10=锁死；`VehicleTuning.LOCK_STEP=0.1`。**未调过的车**（无 tuning NBT 且未应用过，`tuningPristine` 标志）首次解析时按底盘值换算初始格（m12 0.7→格3），原厂手感不变；一旦应用过/NBT 存在则完全由滑条接管。滑条范围与左右提示词改为左“不锁”右“锁死”。
- **ABS介入率还原**：`absLimit = 0.5 + n×5%`（0=最弱、10=最强1.0），默认格回到 **8**（=0.9 原厂）；左右提示词还原左“介入弱”右“介入强”。
- **打滑功率限制还原**：`tcMaxCut = n×5%`（0=不削、10=最强50%），默认格回到 **3**（=15% 原厂）；左“限制弱”右“限制强”。
- 平衡型（转向过度/不足、刹车重心、驱动重心）不动：0=居中，负=稳端（不足/偏前刹/靠前），正=甩端（过度/偏后刹/靠后）。
- **迁移提醒**：锁舵槽含义改为绝对量——旧存档的锁舵格数会按新含义读取（旧-3→现0=不锁、旧+8→现8=接近锁死）；ABS/TC 六改期间应用过的格数再次反转回原义。
**验证**：`gradlew build -x test` 退出0；jar **8,892,698 字节**，2026-12-29 16:22:19；`git diff --check` 0。**未进游戏实测**：①新车锁舵显示初始格（m12=格3）而非0，且驾驶手感与原厂一致；②拖到0=高速不锁、拖到10=锁死；③ABS 数字大=介入强；④TC 数字大=限制强。


#### 2026-12-29（四十一）F3+B 显示探测点/重心/探测面/重心垂线

**用户需求**："让F3+b显示碰撞箱时把探测点也显示出来，重心也显示出来，探测面框出来，重心垂线画出来"。

**实现**：
- **实体调试访问器**（`VehicleWheelEntity`，bodyToWorld 之后）：`debugRollCornersWorld(partialTick)`（8 角世界系，插值原点+yaw+视觉 pitch/roll，同一 rotZ/rotX 复合）、`debugRollMassCenterWorld`、`debugRollFace()`、`debugRollFaceRing(face)`（ROLL_FACES 环）。
- **渲染**（`HaloOmniMotiveClient.onRenderLevelStage`，AFTER_WEATHER + `shouldRenderHitBoxes()` 门）：沿用既有 OBB_LINES 缓冲新增绘制——棱柱 12 棱（淡蓝 200,200,255）框出全部 6 个探测面；当前探测面 4 边**红色高亮**；8 个探测点白色小十字；重心绿色小方块（0.12 边）+ **绿色垂线**（上 +1.2 / 下 −3.0）。OBB 部分改为仅 `hasObbs()` 时画，无 OBB 的车也画翻滚棱柱。新 `debugLine/debugBox` 辅助。
- 用途：调教配重前后可直接看到 `rollMassCenter` 与垂线位置/垂线穿出面变化，翻滚检测行为可视化。
**验证**：`gradlew build -x test` 退出0；jar **8,894,271 字节**，2026-12-29 16:29:43；`git diff --check` 0。**未进游戏实测**：开 F3+B 看①正常行驶：白十字贴四轮+抬高角、绿方块在重心、绿竖线向下；②调教加前/后配重→重心与垂线移动；③翻滚时红色高亮面跟随检测面变化。


#### 2026-12-29（四十二）四角 mark 变火把亮度的顺时针蓝色信标

**用户需求**：“工作站用来定位的4个mark柱子应该发出和火把一样的光，4个柱子分别像车灯一样蓝色辉光（blue_bloom.png）顺时针依次闪烁，每一个亮0.5秒停0.5秒，distance:32，size:1”。

**实现**：
- **火把光照**：`studio_mark` 注册属性加 `lightLevel(state -> 14)`。
- **蓝色辉光**：新 `StudioMarkBloomRenderer`（block.entity.client），完全复用车灯 `light_bloom` 的屏幕空间加法 blit（HUD 层、AFTER_WEATHER 捕获的本帧投影、距离衰减 `1−d/32`、`size 1`、遮挡 clip、贴图原生尺寸缓存），贴图 `default_vehicle:textures/bloom/blue_bloom.png`；挂在 `VehicleLightBloomRenderer.render` 之后同一 HUD 钩子。辉光中心在 mark 块上方 1.1 格。
- **顺时针依次闪**：`StudioMarkBlockEntity` 新增 `blinkSlot()`（2s 缓存 `findStudioContaining` 找角序号，周界顺序 0→1→3→2=近左→近右→远右→远左）与 `blinkLit()`（10 tick=0.5s 一步：某角的回合亮 0.5s，随后 0.5s 全暗再轮下一个，4s 一圈）；客户端注册表 `LOADED`（onLoad/setRemoved/onChunkUnloaded 维护）+ `loadedNear` 免逐帧扫块。
- **控制台同步修复**：`StudioCmdBlockEntity.getUpdateTag` 默认是空 tag，客户端控制台 BE 一直是 3×3 默认值——补发 `studio width/depth`（loadAdditional 本就读这两个键；`applyResize` 已有 sendBlockUpdated，改动尺寸时客户端会收到新值）。
**验证**：`gradlew build -x test` 退出0；jar **8,901,232 字节**，2026-12-29 16:38:01；`git diff --check` 0。**未进游戏实测**：①四柱地面有火把级光；②蓝色辉光按 近左→近右→远右→远左 轮流、各亮0.5s停0.5s；③32格外不显示、隔墙不透光；④改工作室尺寸后角序号仍正确（客户端收到新宽深）。


#### 2026-12-29（四十三）mark 信标二改：辉光上半格、size 2、小→大→最小连续巡回

**用户反馈**：“辉光位置向上半格，size改为2，闪烁的方式是尺寸从小到大再最小，一个的小大小过程结束后另一个立刻开始小大小”。

**实现**：
- **辉光中心**：mark 块上方 1.1 → **1.6** 格（`GLOW_HEIGHT`）。
- **尺寸**：`SIZE` 1 → **2**。
- **闪烁改尺寸脉冲**：`blinkLit()`（亮/灭两态）→ `blinkSizeFactor(partialTick)`（0..1 三角包络）：每个角占一个 **1s 回合（20 tick）**，前 0.5s 从 0 长到满、后 0.5s 缩回 0；一个角缩到 0 的同一瞬间下一个角从 0 开始长——**连续巡回、无全暗间隙**（周期仍 4s，顺时针周界序不变）。渲染端高度乘以该因子（≤0.002 跳过），partialTick 参与相位使脉冲平滑无 20Hz 阶梯。
**验证**：`gradlew build -x test` 退出0；jar **8,901,391 字节**，2026-12-29 16:42:37；`git diff --check` 0。**未进游戏实测**：①辉光位置比柱顶再高半格、峰值明显更大；②尺寸呼吸“小→大→小”平滑、角与角无缝接续；③巡回方向仍为近左→近右→远右→远左。


#### 2026-12-29（四十四）mark 信标三改：distance 32→64

**用户反馈**：“距离改为64”。`StudioMarkBloomRenderer.DISTANCE` 32 → **64**（可见范围与渐隐半径随之加倍）。验证：build 退出0；jar **8,901,390 字节**，2026-12-29 16:43:15；`git diff --check` 0。未进游戏实测：64 格内信标可见。


#### 2026-12-29（四十五）mark 信标随占用变色：无车红光、有车蓝光

**用户需求**：“没车的时候闪红光（同目录下有材质），有车时闪蓝光”。

**实现**：
- **占用状态**：`StudioMarkBlockEntity` 在 2s 一次的角序号刷新里顺带用 `StudioCmdBlockEntity.vehiclesOn(level, studio)`（与服务端 `parkedVehicle` 同一区域查询，纯客户端可跑）算 `blinkOccupied`——无需新增同步包。
- **双色**：`StudioMarkBloomRenderer` 载入 `red_bloom.png`（空）/`blue_bloom.png`（有车）两张 pack 贴图（尺寸各自缓存），逐 mark 按占用取色；脉冲节奏/高度/size/distance 不变。
**验证**：`gradlew build -x test` 退出0；jar **8,901,602 字节**，2026-12-29 16:43:58；`git diff --check` 0。**未进游戏实测**：①空工作区四柱红光巡回；②把车停进区域→（≤2s）转蓝；③开走→转红。


#### 2026-12-29（四十六）mark 信标颜色对调：无车蓝、有车红

**用户反馈**：“没车的时候蓝光，有车红光，改过来”。——渲染取色对调：`blinkOccupied ? red : blue`（空=蓝、有车=红）；§15 同步。验证：build 退出0；jar **8,901,602 字节**，2026-12-29 16:44:23；`git diff --check` 0。未进游戏实测：空区蓝、停车转红。


#### 2026-12-29（四十七）范围双线框落地；信标 size 1.5 与快入缓出

**用户需求**（范围线框定稿）：“范围，工作区和机器区分开框2个框框，颜色用hud里面halo的蓝色，有车了就用红色，机器区用halo蓝色，8格开始”；（信标追加）“辉光大小改为1.5，灯光闪烁应该块入缓出”。

**实现**：
- **范围双框**：`HaloOmniMotiveClient.onRenderLevelStageAreaOutline`（AFTER_WEATHER、常开不依赖 F3+B）——玩家距两框并集 **8 格**内淡入（6 格内全显），画**工作区框**（停车区地面矩形+四角 0.3 格竖线：无车 halo 蓝/有车红）与**机器区框**（控制台前沿行 d=0，恒 halo 蓝）；线复用 OBB_LINES（深度测试，Create 风格）；颜色采样自 HUD bloom 贴图（blue_bloom 蓝 24,0,255 / red_bloom 红 255,0,0），与信标同一套色彩。数据：mark 缓存 `blinkStudio` + `loadedStudioAreas()`（按 cmdPos 去重，占用沿用 2s 缓存）；`debugLine` 增加带 alpha 重载。
- **信标 size**：`SIZE` 2 → **1.5**。
- **快入缓出**：`blinkSizeFactor` 由对称三角改为 **前 30%（0.3s）线性快升至满、后 70%（0.7s）pow1.5 缓落**（`BLINK_RISE=0.3`）——亮得快、灭得缓。
**验证**：`gradlew build -x test` 退出0；jar **8,905,056 字节**，2026-12-29 16:50:52；`git diff --check` 0。**未进游戏实测**：①靠近 8 格内浮现两框、6 格内全显；②工作区框空=蓝/有车=红，机器区框恒蓝；③信标更小（1.5）、快入缓出的呼吸感；④多工作室各自显示。


#### 2026-12-29（四十八）信标闪烁提速：每角 1s→0.5s（整圈 2s）

**用户反馈**：“闪烁速度快一点”。`SLOT_TICKS` 20→**10**：每角脉冲 1s→0.5s（0.15s 快入 + 0.35s 缓出，比例不变），顺时针整圈 4s→**2s**。验证：build 退出0；jar **8,905,056 字节**，2026-12-29 16:51:40；`git diff --check` 0。未进游戏实测：巡回节奏观感。


#### 2026-12-29（四十九）范围线框蓝色改用工作站 GUI 滑条蓝

**用户反馈**：“那个蓝色是工作站gui里面的那个蓝色”。`OUTLINE_BLUE` 由 bloom 采样 (24,0,255) 改为 **StudioCmdScreen 滑条填充色 #4EA3C4（78,163,196）**——工作区空/机器区框都用这个蓝；有车红 (255,0,0) 不变。验证：build 退出0；jar **8,905,065 字节**，2026-12-29 16:52:17；`git diff --check` 0。未进游戏实测：框色与 GUI 观感一致。


#### 2026-12-29（五十）线框六改：加粗、近处更粗、红改黄橙、去四角竖线

**用户反馈**：“框框线条粗细应该在粗些，进入范围之后应该再粗点，把红色改为黄橙色，框框4个角为什么有个向上的线条？”（四角竖线是四十七版自加的“角标”，按质疑移除。）

**实现**：
- **粗细**：GL 线宽驱动上限 1px——改为每条边**并排三线**（沿 XZ 垂直方向 ±偏移画平行线），偏移随接近从 0.03 → 0.06（`OUTLINE_SPACING_FAR/NEAR`），远处即粗、近处更粗。
- **有车颜色**：红 (255,0,0) → **黄橙 #FFB300（255,179,0）**（`OUTLINE_OCCUPIED`）。
- **四角竖线**：删除（`OUTLINE_CORNER_HEIGHT` 与竖线绘制一并移除），只留地面矩形。
**验证**：`gradlew build -x test` 退出0；jar **8,905,284 字节**，2026-12-29 16:56:00；`git diff --check` 0。**未进游戏实测**：①框线并排三线的“粗”观感、靠近后加宽；②有车黄橙、无车蓝；③四角无竖线。


#### 2026-12-29（五十一）线框七改：占用颜色淡入、机器区框内收

**用户反馈**：“颜色变化添加淡入，设备区的框框不应该覆盖停车区的框框”。

**实现**：
- **占用颜色淡入**：工作区框颜色不再随 2s 占用缓存瞬间跳变——按控制台维护 `OCCUPANCY_BLEND`（0=蓝..1=黄橙），指数 5/s 缓变（~0.2s），逐帧插值 RGB；离开视野的键自动 retainAll 清理。注意四角信标的辉光仍是贴图瞬间切换（本次只按反馈改框线）。
- **机器区框内收**：前沿行（d=0）与停车区共用的那条边向控制台方向内收 `线距+0.06`（四向通用的等边界判定），两条框线不再叠画在同一位置。
**验证**：`gradlew build -x test` 退出0；jar **8,905,974 字节**，2026-12-29 16:58:16；`git diff --check` 0。**未进游戏实测**：①停车/开走时框色 ~0.2s 渐变；②机器区框与停车区框边界分离、互不压线。


#### 2026-12-29（五十二）线框八改：三线改实心条带；修复透视遮挡

**用户反馈**：“怎么一条边渲染了3条线啊，而且这个线为什么会遮挡他上方的东西，包括f3+b里面的obb碰撞箱和探测点之类的”。

**根因**：
- “三条线”＝五十版用并排三线模拟粗细（GL 线宽驱动上限 1px），间距 0.03~0.06 在实际视角下被看穿。
- “遮挡上方一切”＝线框复用了 F3+B 的透视渲染类型 `OBB_LINES`（**无深度测试**、x-ray 设计），与调试框同在 AFTER_WEATHER 谁后画谁盖谁——线框把 OBB 黄框/探测点十字都压在下面。

**实现**：
- **实心条带**：新渲染类型 `OBB_QUADS`（POSITION_COLOR 半透明四边形、LEQUAL 深度测试、不写深度、NO_CULL）；每条边=一个沿 XZ 垂直方向膨胀 `半宽` 的贴地四边形，半宽 0.05→0.09 随接近增大（`OUTLINE_STRIP_FAR/NEAR`）——真实粗线，无线缝。
- **遮挡修复**：阶段挪到 **AFTER_PARTICLES**（早于 F3+B 的 AFTER_WEATHER）+ 不写深度——地形/车辆会正确挡住条带（Create 风格），F3+B 调试元素**恒画在条带上方**。
**验证**：`gradlew build -x test` 退出0；jar **8,906,116 字节**，2026-12-29 17:03:02；`git diff --check` 0。**未进游戏实测**：①每边一条实心粗带、无线缝；②条带被地形/车正确遮挡；③开 F3+B 时 OBB/探测点/重心都画在条带之上。


#### 2026-12-29（五十三）线框九改：F3+B 恒压线框——合并进同一 handler 按调用顺序保证

**用户反馈**：“开 F3+B 时，OBB 碰撞箱、探测点、重心永远画在线框上面，不再被盖这点没实现”。——五十二版把线框放在独立 AFTER_PARTICLES 阶段赌阶段顺序，实测仍被盖。

**实现**：不再依赖任何事件阶段/监听/懒 flush 顺序——删除独立 handler，把线框画改为 `drawStudioAreaOutlines(mc, event)` 私有方法，由 F3+B 的 AFTER_WEATHER handler 在其 x-ray 段**之前**调用；条带用独立 OBB_QUADS 批并在方法内先行 endBatch，随后才 getBuffer(OBB_LINES) 画调试层——同一方法内调用顺序绝对确定，调试元素恒在条带之上。F3+B 关闭时条带照常画（提前于 hitbox gate）。
**验证**：`gradlew build -x test` 退出0；jar **8,906,106 字节**，2026-12-29 17:07:49；`git diff --check` 0。**未进游戏实测**：开 F3+B 站在工作区边看 OBB 黄框/白十字/绿方块叠在条带上方、无被盖。


#### 2026-12-29（五十四）线框十改：停车框 32 格、机器框近距瞄准显示

**用户反馈**：“停车框显示距离改为32格，设备区框框只有当在玩家reach范围内且准心移动到附近时显示”。

**实现**：
- **停车框（工作区）**：`OUTLINE_TRIGGER/SOLID` 8/6 → **32/24**——32 格淡入、24 格内全显（条带宽度仍随接近 0.05→0.09 增粗）。
- **机器区框**：改**双条件**显示——①玩家距前沿行矩形 ≤ **reach 4.5 格**（`OUTLINE_MACHINE_REACH`）；②准星世界点距行矩形 ≤ **3 格**淡入、1.5 格内全显（`OUTLINE_MACHINE_AIM`；准星点=mc.hitResult 选中位置，对空瞄准取相机视线×4.5 终点）。两框距离判定各自独立（不再用并集），内收与占用色淡入不变。
**验证**：`gradlew build -x test` 退出0；jar **8,906,534 字节**，2026-12-29 17:09:26；`git diff --check` 0。**未进游戏实测**：①32 格外无框、内淡入；②走到控制台前 reach 内、准星扫过前沿行才出现机器框、移开即隐；③远看只有停车框。


#### 2026-12-29（五十五）【分析不改】低速过冰湖小坑诡异旋转立起

**现象**：低速开过冰湖上的小坑，车突然诡异地旋转、立起来。

**机制链（已逐行核实）**：
1. **探针入坑**（§3.6 fit，L8542）：轮位探针向下射线找到的地面低于角点 **超过 TILT_SUPPORT_DROP=0.45**，或 **NaN**（冰洞直通水面，射线无方块命中）→ 判为“下落探针”。冰湖小坑=垂直井：坑底 1+ 格深或下面是水，两者都命中该规则。常量注释（L274-278）甚至点名过这个场景（"1-block hole in a floor"），当年为悬崖把“必须掉进去”定成了规则。
2. **三点支撑只救单轮**（L8549）：≥3 探针触地时悬空探针冻结不下掉。但冰湖坑常为 2×2 或长条，**两个探针同时入坑** → touching≤2 → threePointHold 失效。
3. **g-fall 暴力且无上限**（L8838→integrateProbeFall，L230-239）：下落探针以 **g=10 格/s²** 匀加速下沉，换算角加速度 `alpha=10/lever`，Jacobian 杠杆下限 **0.02 格/度**——轮距转轴约 1 格时 Jacobian≈0.0175 已触底 → **α≈500 度/s²**；该路径**无弹簧/阻尼/速率上限**（ATTITUDE_MAX_RATE=360 只管弹簧路径）。ω 逐 tick 累积：0.3s≈150°/s、0.6s≈300°/s。
4. **低速是放大器**：2 m/s 过 2 格宽的坑≈1s 驻留 → 姿态横扫数百度 → 视觉上车头/车角猛砸向坑并继续转；15 m/s 仅 0.13s 驻留 → 轻微一顿被弹簧收回。这就是“低速才炸”。
5. **翻面状态 3 tick 即翻转**（ROLL_MODE_HYST=3）：俯冲姿态让重心垂线穿出侧面 3 tick → ROLL_OVER 接管；`mix=speed/1.0`——“低速”2-4 m/s 仍给**满速接触伺服（grip 20/s）**，而 μ=0.8 改动后翻面强度整体×4、坑沿几何 hCG/lever 常为 1 → **主动驱转**：立起来甚至翻过去。
6. **为什么显得“诡异”**：原版碰撞箱（宽~1.8）**桥接**了小坑——实体物理位置几乎不动，只有视觉壳在扎；探针是**一个点**而真实轮胎是有宽度的接触面本可跨过小洞；出坑瞬间又走“瞬时上抬”分支单帧弹回水平。物理没动、壳在旋转+瞬变，观感即“诡异”。NaN（水）探针永不计入触地 → 探针进出坑时 threePointHold 抖动，freeze/fall 交替加剧旋转感。

**候选修法（备选，未实施）**：
- A【物理正确，推荐】**探针足迹化**：每个轮位改 2-4 条射线（或沿轮胎宽度的小扫掠），足迹内任一点找到 0.45 内支撑即算“有支撑”——1×1/2×2 小洞被轮胎桥接，悬崖仍正确下掉。
- B 便宜版：下落探针先向坑沿补一条射线测试桥接。
- C 给 g-fall 加深度上限/速率上限，或把“掉落”阈值从 0.45 提到 ~1.0（只救浅坑，悬崖不受影响）。
- D “双轮浅坑”规则：两个下落探针的地面都在 N 格内（浅坑而非悬崖）时冻结不下掉。
- 验证工具已备好：开 F3+B 看白色探测十字何时落入坑、红色探测面何时翻转。

**结论**：主因为 1+3+4（点探针落入冰洞 → 500°/s² 无上限 g-fall → 低速驻留累积），ROLL_OVER+μ0.8（5）把视觉事故变成真实翻车；三点支撑（2）救不了双轮入坑。


#### 2026-12-29（五十五·修正）【分析不改】真正主因：NaN 拟合需求 −24 格 + 瞬时上抬单帧贴角

**用户纠正**："旋转的速度不像是 g-fall 叠起来的，而是突然间诡异旋转"。——正确：g-fall 首两 tick 只 1~2°，堆不出瞬移。重新逐行核实（L8492/L8590-8639/L8828-8837）：

1. **NaN 拟合需求 −24 格**（L8491-8493）：探针悬空（冰洞直通水面，水无碰撞体，8 格射线无命中）→ `want[k] = w.y − ROLL_DEEP_DROP(24)`，且 `continue` **跳过"只抬不吸"钳制**——这是为悬崖"翻过边缘"设计的。有底浅坑不会命中（被钳到当前角高，拟合保持水平）——所以偏偏是冰湖的通水洞。
2. **拟合目标瞬间 ≈87°**（L8590-8639）：对含 −24 需求的 want 做最小二乘 → targetPitch ≈ atan(24/半轮距) ≈ 87°——"立起来"的目标角在探针入洞的同一 tick 就存在，与累积无关。
3. **瞬时上抬分支单帧贴角**（L8828-8837）：g-fall 的前 1~2° 微潜让仍在冰面的探针角点低于自身地面 → `anyRaiseTarget=true` → `visualPitch=targetPitch` **一帧从水平瞬移到 ≈85°**、速率清零；洞沿探针 NaN↔冰面闪烁时每帧贴不同角 → **频闪式随机怪转**。这是"突然"的真正来源。
4. g-fall 的真实角色降级为"点火器"（贡献点燃 anyRaiseTarget 的那 1~2°），原 3+4 结论作废主因位。
5. 后续不变：3 tick 翻面滞回 → ROLL_OVER → μ0.8 接触伺服完成翻滚。

**修法方向（修正后候选，未实施）**：E【对症+便宜】瞬时上抬分支加门——存在 NaN 探针时禁止单帧贴角（退回弹簧路径），瞬移直接消失；F：NaN 需求深度封顶（−24→−3~4，悬崖需回归验证）；A：探针足迹化（通水洞被轮胎跨接，物理正确，悬崖不受影响）。


#### 2026-12-29（五十七）【实施】NORMAL 删除 NaN 拟合需求 −24；悬空探针冻结、只留 g-fall

**用户拍板**：“现在我有g-fall了还需要 NaN 拟合需求 −24 格 + 瞬时上抬分支单帧贴角吗，不需要就删了”。

**实现**（L8491-8493，一处改动）：
- **NORMAL 模式**：NaN 探针（下方无方块——冰洞通水）在拟合里的 want 由 `w.y − ROLL_DEEP_DROP(24格)` 改为**冻结于当前高度 `w.y`**（与三点支撑同一零残差规则：对拟合零贡献）。毒目标（≈87°“立起来”）从源头消失——瞬时上抬分支再也贴不出瞬移；悬空角的下潜只由 **g-fall** 物理驱动（这正是 g-fall 存在的意义）。冰湖小坑跨越 = 至多 1~2° 微抖（g-fall 一 tick 的量，且会被同轮冰面探针的抬升需求拉回）。
- **ROLL_OVER 保留 −24**：残骸翻滚中悬空探针仍给拟合深潜需求——翻下悬崖的拟合弹簧行为（悬崖轮已调）不动；瞬时上抬分支本来只属于 NORMAL 分支链，不受影响。
- **瞬时上抬分支保留**：它是 2026-12-28 用户要的“上坡瞬时贴地防穿模”；毒目标删除后它在坑上只会把姿态贴回干净的目标，上坡行为原样。
**验证**：`gradlew build -x test` 退出0；jar **8,906,739 字节**，2026-12-29 17:21:51；`git diff --check` 0；RockProbe 等探针工具不经过该 NORMAL 路径。**未进游戏实测**：①低速开过冰湖通水小坑：不再瞬移立起，最多轻微一顿；②悬崖正常翻下（ROLL_OVER 路径未动）；③上坡/路缘瞬时贴地防穿模不回归。


#### 2026-12-29（五十八）高坠落悬挂弹跳随惯性缩放：MAX_VEL 1.0→2.5

**用户需求**：“从高处摔落到底面时悬挂应该因惯性上下弹”。——（三十一）的垂直振子链路完好（上升沿→onLanded→kick→ω10/ζ.28 振子），问题在数值：`LANDING_BOUNCE_MAX_VEL=1.0` 把所有 ≥10 m/s 的落地压平成同一次 ~10cm 下蹲——20 格高坠落和小跳落手感完全一样，“因惯性”的缩放被上限吃掉。

**实现**：`LANDING_BOUNCE_MAX_VEL` 1.0 → **2.5 blocks/s**（一处常量）。kick=clamp(0.10×impact,0.15,2.5)：15 m/s 落地≈15cm、20 m/s≈20cm、≥25 m/s 封顶≈25cm 下砸；ζ=0.28 仍 2-3 次振铃，1.8s 窗口不变；小落（≤10 m/s）数值不变。相机锚点/灯光原点同随（驾驶员视角也吃到惯性下坠）。
**验证**：`gradlew build -x test` 退出0；jar **8,906,741 字节**，2026-12-29 17:26:43；`git diff --check` 0。**未进游戏实测**：①20-30 格坠落落地：车身大幅下砸→回弹 2-3 次衰减；②小跳落地弹跳不变小；③若 25cm 下砸觉得夸张（轮子插地感），回退上限至 1.5-2.0。


#### 2026-12-29（五十九）下车 1s→0.5s；翻滚非轮胎面磨地火花

**用户需求**：“下车从1秒改为0.5秒 / 载具翻滚时如果不是轮胎面触地的话应该在地上磨出火花，和撞车一样”。

**实现**：
- **下车**：`DISMOUNT_HOLD_TICKS` 20→**10**（长按 J 0.5s 下车；提示条剩余秒数改用常量推导，不再硬编码 1.0/20.0）。
- **磨地火花**：翻滚分支滑行段新增 `spawnScrapeSparks()`——`!onWheels`（检测面非底面）且未腾空且滑速 > `ROLL_SCRAPE_SPARK_MIN_SPEED(1.0 m/s)` 时每 2 tick（10Hz，与胎烟同节奏）在**滑行方向的前缘**（velocityYaw × boxWidth/2，y+0.3）喷岩浆火花，数量 `clamp(1+speed·0.4,1,4)` 随滑速增长；服务端 only（同撞车火花），轮面着地的打滑/滑行不触发（轮胎是黑的，金属面才磨火花）。
**验证**：`gradlew build -x test` 退出0；jar **8,906,929 字节**，2026-12-29 17:30:22；`git diff --check` 0。**未进游戏实测**：①长按 J 约 0.5s 下车、提示条 0.5→0 倒数；②侧翻/车顶滑行时前缘持续火花、停稳即止；③轮面着地滑行无火花。


#### 2026-12-29（六十）翻滚补“长方体感”：支点棱重力矩 + 拍面损失

**用户反馈**：“注意到翻滚的力矩感觉还是有问题，滚起来像个球，而不是一个长方体”。——诊断属实：统一翻滚律把 ω 伺服向纯滚动率 `v/r×增益`（球/轮物理），没有绕支点棱的重力矩、没有过顶点的减速、没有拍面掉能。

**实现**（增量两项，全部已调参数 μ/strengths/伺服/油门回正/gfall 不动）：
- **支点棱重力矩**：`tumbleStrengths` 的原始几何提取为新方法 `tumblingLevers(face)`（返回未钳制的 {leverP±, leverR±, hCG}，行为等价重构）；ROLL_OVER 积分块在弹簧/伺服之外叠加 `α = −sign(rate)·g·lever(selected)/d²·(180/π)`（d=hypot(hCG,lever) 下限 0.25，点质量惯量近似）——**lever>0 恢复**：翻滚向每个顶点爬升时减速（lever 随垂线逼近棱边缩到 0 = 顶点），换面后新 lever 从小恢复到满——周而复始的“翻面犹豫”节奏。速率≈0 时跳过（静止沉降由拟合弹簧负责）。腾空不作用。`ROLL_PIVOT_TORQUE=1.0` 权重（0=关）。
- **拍面损失**：`lastSlapFace` 跟踪检测面；ROLL_OVER 内翻转沿上若真旋转中（|pitchRate|+|rollRate|>15°/s 或 speed≥1）→ 角速度 ×0.60、平移速度 ×0.85——落面的“哐”；慢沉降/绞盘不扣。
- 数值：m12 底面侧滚 lever≈0.9、hCG≈1.0 → α≈280°/s²（每 tick 14°/s 的减速），叠加在伺服（blend 0.63/tick）上 ≈ 平衡点低于纯滚动率 ~22°/s 的下陷，随每个面周期起伏。
**验证**：`gradlew build -x test` 退出0；jar **8,907,475 字节**，2026-12-29 17:35:06；`git diff --check` 0；RockProbe speed0 沉降路径多了恢复矩（预期仍 settle 或更快，未重跑）。**未进游戏实测**：①悬崖/坡上翻滚：一面一面“犹豫-拍下”的节奏而非匀速球滚；②侧翻滑行/油门回正/右键绞盘手感不回归；③若翻不动了（力矩过强）调低 `ROLL_PIVOT_TORQUE`(1.0)或 slap 保速 `ROLL_FACE_SLAP_KEEP`(.60)/`SPEED_KEEP`(.85)。


#### 2026-12-29（六十一）摔落伤害在落地点生成火花

**用户需求**：“载具受到摔落伤害也应该在落地点生成火花”。——`onLanded` 的 `hurts` 门（`impactSpeed ≥ FALL_DAMAGE_THRESHOLD && fallDistance > 3 格`）与撞伤同一条判据：扣血的落地在服务端伤害应用处补 `spawnLandingSparks(impactSpeed)`——同撞车火花的岩浆粒子与数量曲线 `min(2+impact·0.5,10)`，但中心在**落点**（车体 XZ、y+0.3、扩散 0.4）而非墙缘；不扣血的软着陆无火花。悬停/翻滚中的磨地火花（六十）不受影响。
**验证**：`gradlew build -x test` 退出0；jar **8,907,579 字节**，2026-12-29 21:12:52；`git diff --check` 0。**未进游戏实测**：高处摔下扣血→落点岩浆火花迸发；软着陆（不扣血）无火花。


#### 2026-12-29（六十二）轮胎空转动画：起步打滑视觉 + 手刹轰油

**用户反馈**：“轮胎空转的动画效果没做出来”；追问选项后答“只是没有动画”。——链路逐段核实完好（椭圆饱和→wheelSpin→RPM free-rev→轮角快转→胎烟），但**街胎数学上永不饱和**（m12 起步单轮需求 ≈0.53g < 1g 上限，越野胎 0.93 临界，仅漂移胎 0.32 大幅饱和）→ 日常地板油起步轮子视觉冻结、毫无空转演出。修法（不改抓地/平衡）：
- **起步打滑视觉**：`updateFrictionPhysics` 记录最载驱动轮的 `|fLonDemand|/capLon`（`launchSlipDemand`，纯视觉量）；`updateVisualState` 新分支——引擎运行、非手刹/抱死、油门>0.5、车速<`LAUNCH_SLIP_FADE_SPEED(6 m/s)`、需求比例>0.5 时，轮角在滚动率上叠加 `min(比例,1)×(1−车速/6)×油门因子 × getWheelSpinRate()`（发动机转速折算轮速，起步 flare rpm 下 m12 街胎 ≈2 转/s 虚影）。低油门/高车速自动消失；纯本地视觉（同 wheelSpin 的远程限制）。
- **手刹轰油**：`updateEngineSpeed` 手刹分支改为“油门≤0→怠速；有油门→airborneRpm free-rev”（原来死怠速，轰油门毫无反应）；轮子仍走锁死冻结分支（抱死胎不转，物理正确）。
- 全饱和（漂移胎）路径不动：wheelSpin 分支 ×3 快转 + SLIP_SMOKE 烟 + 转速飙升照旧。
**验证**：`gradlew build -x test` 退出0；jar **8,907,844 字节**，2026-12-29 21:56:39；`git diff --check` 0。**未进游戏实测**：①街胎地板油起步：前 0.5-0.8s 轮子明显快转虚影、随车速淡出；②手刹+油门：转速表拉高、轮子不转、松手刹窜出；③漂移胎地板油：原全套（×3 快转+烟）不回归；④缓给油起步（<0.5 油门）无虚影。


#### 2026-12-29（六十三）翻车残骸不再滚上坡：下坡重力带符号化

**用户反馈**：“载具翻车之后不应该能滚上坡”。——根因在 `updateRollGravity`：`speed += g·sin·0.6·DT` **不看行进方向一律加速**。朝上坡滚的残骸也被“下坡重力”加速；缓坡（~20°）上 g·sin20°·0.6 ≈ μ0.2·g·cos20° 恰好抵消摩擦 → 残骸全速爬坡永不减速。

**实现**（一处）：重力项乘以行进方向与下坡方向的 `cos(diff)` 并钳 `speed≥0`——**上坡减速到 0**，停在最高点由下坡舵向（1.2s 时间常数）转 ~1-2s 掉头，再加速滚回下坡；横坡分量≈0 不变；下坡加速照旧。残余动量仍可冲上一小段（动能换势能，物理正确），但不再有“重力帮忙爬坡”。
**验证**：`gradlew build -x test` 退出0；jar **8,907,864 字节**，2026-12-29 21:58:31；`git diff --check` 0。**未进游戏实测**：①坡上翻车朝上坡滚：冲一小段→减速→停→滚回坡底；②朝下坡滚照旧加速到底；③横坡翻滚基本直行不变。


#### 2026-12-29（六十四）三类火花改在接触点密集产生

**用户需求**：“滑行，撞击，落地产生的火花应该在接触位置密集产生，而不是在实体位置产生”。——原实现：撞墙=实体位置+半盒偏移；磨地=实体位置+半盒沿滑向；落地=**实体正中心**（最离谱，火花飘在车底中心）。

**实现**：新增 `hullCornersWorld()`（roll 棱柱 8 角的世界坐标，F3+B 调试同一套几何），三类喷火全部改为**按真实接触角拆分爆发**、紧凑扩散（0.12-0.15）：
- **撞墙**：沿墙法向投影最远的角（前导面的竖直棱对，上下角天然覆盖撞击高度带），count 按角均分。
- **磨地滑行**：当前检测面贴地环的最低角带（0.25）内**沿滑向最前的 2 个角**（前导棱，磨得最凶处），count 对半。
- **落地**：全棱柱最低角带（0.25）内的所有角（整个底面一起拍地，平摔=4 角均分、斜摔=先着地的那 1-2 角全量）。
数量曲线不变（撞/落 `min(2+impact·0.5,10)`、磨 `clamp(1+speed·0.4,1,4)`）。
**验证**：`gradlew build -x test` 退出0；jar **8,908,988 字节**，2026-12-29 22:27:01；`git diff --check` 0。**未进游戏实测**：①摔落：火花从实际拍地的车角迸出而非车底中心；②撞墙：火花沿撞击面的竖直棱密集；③翻滚磨地：火花贴着前导棱蹭出。


#### 2026-12-29（六十五）【热修】支点棱力矩让位油门回正：修“闪烁+下车后翻着”

**用户反馈**：“载具驾驶一段时间之后会出现闪烁情况，下车后车子会翻过来”。——`run/logs/debug.log`（22:28:42-22:29:03）钉死机制：跳坡落地翻成 ROLL_OVER 后，**pitch 在 −143↔−195 摆动 20+ 秒永不衰减**（engine running、驾驶员按 W 油门回正）——回正弹簧有效 α≈10°/s² 被**六十的支点棱重力矩 ≈280°/s²** 压死，残骸永远翻不过平衡棱、来回荡（即“闪烁”），下车时仍扣着（即“翻过来”）。

**实现**（一处条件）：`ROLL_PIVOT_TORQUE` 分支加 `!throttleRight` 门——**油门回正是驾驶员指令、独占姿态**，力矩只塑造被动翻滚与静置沉降；回正行为恢复六十之前的手感（~5s 拉回）。右键绞盘本就走独立分支不受影响。
**验证**：`gradlew build -x test` 退出0；jar **8,908,984 字节**，2026-12-29 22:32:23；`git diff --check` 0。**未进游戏实测**：①翻车后按住 W：约 5s 拉回轮面（不再永远荡）；②不踩油门时翻滚的“犹豫-拍下”长方体节奏不回归丢失；③右键绞盘照旧。


#### 2026-12-29（六十六）修“调整大小后辉光与范围框全消失”：mark 烙印自己的 Studio

**用户反馈**：“工作站调整完大小后辉光贴图与范围框框都不显示了”。——你确认了 **mark 方块已挪到新四角但没辉光**：服务端 `applyResize` 链完整，坏在客户端——mark 靠 `findStudioContaining`（用**客户端控制台 BE 的 width/depth** 建矩形）认主，而客户端控制台的尺寸同步没跟上 resize → 新四角不在旧矩形里 → `blinkStudio=null` 永久 → 辉光、框框全灭。

**实现**（根治，mark 不再依赖控制台的客户端同步）：
- **mark 烙印**：`StudioMarkBlockEntity` 新增 `studioCmdPos/facing/width/depth` 四字段——控制台 `ensureMarkers` 对每个碰过的 mark（新放或已存在）调 `stampStudio(studio)`；`saveAdditional/loadAdditional` 持久化（区块重载也在）、`getUpdateTag` 覆写携带（BE 数据包随放随到，同控制台 width/depth 修法）。
- **退回链**：`blinkSlot()` 的 2s 刷新里 `findStudioContaining` 找不到时**退回烙印几何**（`stampedStudio()`，含 `inFootprint` 自校验拒旧烙印）→ 占用查询/辉光/框框全恢复。控制台同步正常时扫描优先，烙印只是兜底。
- 烙印随 `loadAdditional` 到达即失效 `blinkSlot` 缓存，下一查询帧立刻重解。
**验证**：`gradlew build -x test` 退出0；jar **8,910,253 字节**，2026-12-29 22:40:35；`git diff --check` 0。**未进游戏实测**：①改大小后立刻有辉光+框框（新角、新矩形）；②旧存档已处于“坏状态”的 mark 没烙印——控制台 GUI 里点一次“应用”（同尺寸也行）即补烙印恢复；③区块重载后照常。


#### 2026-12-29（六十七）【二修】resize 辉光消失：改走自定义 payload 直推尺寸

**用户复测**：“工作站调整完大小后辉光贴图与范围框框都不显示了，这个问题还存在”（六十六烙印版无效）。——烙印走的是和原 bug **同一条原版 BE 数据包通道**（`sendBlockUpdated`），该通道在已加载客户端处不可靠（方块状态包到了所以 mark 挪动看得见，BE 数据包没到所以控制台/mark 的尺寸数据全是旧的）。

**实现**：
- 新 payload `StudioResizePayload(pos, width, depth)`（服务端→客户端，`ByteBufCodecs.VAR_INT`）；`applyResize` 在 setChanged/sendBlockUpdated 之外经 **`PacketDistributor.sendToPlayersTrackingChunk`** 广播——自定义 payload 通道是调教/刷新数据一直在用的、从未出错的传输层。
- 客户端 handler：控制台 BE `adoptClientSize(w,d)` 直接改写宽深 + `StudioMarkBlockEntity.invalidateAllBlinkCaches()` 失效全部已加载 mark 缓存 → 下一渲染帧 `findStudioContaining` 用真实矩形重解，辉光/框框立即恢复。
- 六十六的烙印链保留（NBT 持久化对区块重载仍有价值）。
**验证**：`gradlew build -x test` 退出0；jar **8,912,968 字节**，2026-12-29 22:49:38；`git diff --check` 0。**未进游戏实测**：①改大小当帧辉光+框框即恢复（新角新矩形）；②多次连续改大小正常；③重进存档照常。


#### 2026-12-29（五十六）F3+B 调试线十一改：非乘坐车深度测试、乘坐车透视置顶

**用户澄清**：“不是开 F3+B 时 OBB 恒压线框没实现——而是开 F3+B 时，OBB 碰撞箱、探测点、重心**也要和线框一样不要覆盖在最上面**，但当玩家在这个载具上时要覆盖在最上面”。

**实现**：
- 新渲染类型 `OBB_LINES_DEPTH`（`OBB_LINES` 的孪生：**LEQUAL 深度测试**、不写深度、保留 VIEW_OFFSET_Z_LAYERING 防与重合的模型面 z-fight）：F3+B 调试线（OBB 黄框/棱柱/探测点十字/重心/垂线）对**所有非玩家乘坐**的载具用该批——被地形、墙、其他车体正确遮挡，与地面线框同一规则。
- 逐车选批：`e.is(mc.player.getVehicle()) ? OBB_LINES : OBB_LINES_DEPTH`（玩家乘坐中=透视无深度测试，穿透自己车身可见探测点/重心）；endBatch 两个类型都 flush。
- 五十三版的“线框恒在调试线之下”由同 handler 调用顺序继续保证；本改后非乘坐车的调试线还会被线框条带遮挡关系正常化（同为深度测试批，提交顺序：条带→调试线，等深度时调试线在上）。
**验证**：`gradlew build -x test` 退出0；jar **8,906,712 字节**，2026-12-29 17:14:08；`git diff --check` 0。**未进游戏实测**：①站着看别人的车：黄框/白十字/绿方块被地形和其他车遮挡、不再穿透；②上车后：自己车的调试线透视置顶可见；③线框与调试线叠加关系正常。
