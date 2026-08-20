# Halo OmniMotive 设计规范

本文档约定项目的**命名、代码分层、注册、包格式、配置与翻译键**等开发规范。标注「待设计 / 待决策」的内容尚未定稿。架构与物理类型系统见 [architecture.md](architecture.md)。

## 1. 命名规范

| 场景 | 约定 | 示例 |
| --- | --- | --- |
| Java 包 | 统一位于 `com.cmhh.haloomnimotive` 之下 | `com.cmhh.haloomnimotive` |
| Mod ID | `haloomnimotive`，全小写，符合 `[a-z][a-z0-9_]` | `haloomnimotive` |
| 注册 ID | 资源路径（path）使用 `snake_case` | `m12`、`banshee` |
| 资源命名空间 | 模组自带内容用 `haloomnimotive`；外部包用各自命名空间 | `haloomnimotive:entities/m12` |
| 载具资源 | 实体用载具内部名：模型 `geo/<id>.geo.json`、贴图 `textures/entity/<id>.png`、动画 `animations/<id>.animation.json` | `geo/m12.geo.json`、`textures/entity/m12.png` |
| 语言键 | 以 `modid.` 前缀组织 | `haloomnimotive.configuration.*` |
| 常量类 | 注册常量集中定义，配合 `DeferredRegister` | 主类中 `public static final String MODID` |

## 2. 代码分层建议

> 待设计：包结构随开发阶段落地，以下为建议方向。

```
com.cmhh.haloomnimotive
├── core          # 载具核心框架：实体基类、物理类型抽象、注册体系、渲染接入
├── content       # 自带内容：Halo 载具包（模型/贴图/逻辑资源）
├── pack          # 内容包加载机制：扫描、定义解析、注册
├── client        # 客户端专属逻辑
└── （根包）       # 主类 HaloOmniMotive、客户端类、Config
```

> 现状注记（S1-1）：当前方块 / 方块实体 / 客户端渲染位于根包 `block/`、`block/entity/`、`block/entity/client/` 下；`core / content / pack` 分层待 S1-2 载具框架落地时引入。

## 3. 注册约定

- 沿用 NeoForge **`DeferredRegister`** 模式注册方块 / 物品 / 实体 / 创造标签等；
- 注册 ID 与命名规范见 §1。

## 4. 内容包格式约定

> 具体格式**待设计**。架构与加载机制思路见 [architecture.md](architecture.md)。

- 载具以内容包形式提供，定义与实现分离；
- 待设计项：载具定义 JSON Schema、加载时机、命名空间冲突处理、错误降级策略。

## 5. 配置与翻译键规范

- 配置：使用 NeoForge `ModConfigSpec`，现有骨架见 `Config.java`；
- 翻译键：配置项键前缀 `haloomnimotive.configuration.*`，与 `en_us.json` 保持一致（新增语言可增加对应文件）。

## 6. 移植约定（Halo 载具包）

- 从 halovehicle 移植时，模型 / 贴图 / 音效资源与代码逻辑拆分为**内容资源**与**框架代码**两部分；
- 内容资源归入内容包，框架代码对接 `core` 包接口；
- **待决策**：各 Halo 载具的移植顺序与对接点清单（见 [roadmap.md](roadmap.md)）。
