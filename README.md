# Halo OmniMotive

NeoForge 1.21.1 的载具模组平台：模组本体只实现**拓展包机制**与载具运行框架，具体载具由内容包提供，自带 `default_vehicle` 载具包。

- 文档入口：[docs/README.md](docs/README.md)
- 项目总览：[docs/overview.md](docs/overview.md)
- 物理与动力：[docs/new-physics.md](docs/new-physics.md)、[docs/powertrain.md](docs/powertrain.md)
- 开发日志：[docs/devlog.md](docs/devlog.md)

## 协议（License）

**双协议**——代码开源，默认载具包资源不允许商用：

| 范围 | 协议 |
| --- | --- |
| 模组本体：Java 源码、文档、`assets/haloomnimotive/**`、工具与构建脚本 | **MIT**（[LICENSE](LICENSE)） |
| 默认载具包：`packs/default_vehicle/**`、jar 内 `assets/default_vehicle/**`、运行时 `config/haloomnimotive/packs/default_vehicle/**` | **保留所有权利 + 禁止商用**（[LICENSE-ASSETS](LICENSE-ASSETS)） |
| NeoForged MDK 模板文件 | MIT（[TEMPLATE_LICENSE.txt](TEMPLATE_LICENSE.txt)，不可删除） |

- 想用代码做分支、改造、二次分发：MIT 允许，保留版权与许可声明即可。
- 想用默认载具包的模型 / 贴图 / 音效 / 数据：可以随模组一起玩、录播、放进免费整合包；**卖、付费墙、单独分发、改后发布都不行**（个人本地改着玩可以）。
- 商用授权、整合包豁免有疑问：cmhhnb@163.com。

第三方声明（依赖、Halo IP 归属）见 [NOTICE](NOTICE)。

## 开发环境

从模板仓库克隆得到，用 IntelliJ IDEA 或 Eclipse 打开即可。缺依赖时跑 `gradlew --refresh-dependencies`，`gradlew clean` 可重置构建产物（不影响源码）。

## Mapping Names

By default, the MDK is configured to use the official mapping names from Mojang for methods and fields
in the Minecraft codebase. These names are covered by a specific license. All modders should be aware of this
license. For the latest license text, refer to the mapping file itself, or the reference copy here:
https://github.com/NeoForged/NeoForm/blob/main/Mojang.md

## Additional Resources

Community Documentation: https://docs.neoforged.net/  
NeoForged Discord: https://discord.neoforged.net/
