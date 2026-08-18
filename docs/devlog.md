# Halo OmniMotive 开发日志

> 按时间顺序记录每一步开发过程，便于回溯与后续开发/AI 参考。相关规划见 [overview.md](overview.md) 与 [roadmap.md](roadmap.md)。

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
- 若希望物品栏显示完整 geo 立体预览，可后续用 GeckoLib `GeoItem` + `GeoItemRenderer`（较复杂，暂不做）。
