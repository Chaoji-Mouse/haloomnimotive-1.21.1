# Halo OmniMotive 开发指南

> 文档导航见 [README.md](README.md)。

本文档说明本项目的开发环境、构建流程，以及在本机遇到的**网络/代理问题及解决方案**。

## 环境要求

- **JDK 21**（Temurin / Eclipse Adoptium 均可；`gradlew.bat` 已内置本机 JDK 21 路径作为默认值）
- 构建工具：项目使用 Gradle Wrapper（`gradlew` / `gradlew.bat`，Gradle 9.2.1）
- IDE：VS Code（配合 Java 与 Gradle 扩展）或 IntelliJ IDEA

## 构建与运行

### 完整构建（产出 mod jar）

```bash
./gradlew.bat build
```

产物位于 `build/libs/haloomnimotive-1.0.0.jar`。

> **当前标准流程即 `./gradlew.bat build`**（Gradle 9.2.1，配置缓存正常，无需代理）。此前环境问题时的规避命令见下文「历史记录：旧规避方式」。

### 运行任务

| 任务 | 用途 |
| --- | --- |
| `runClient` | 启动客户端（开发环境） |
| `runServer` | 启动专用服务器（`--nogui`） |
| `gameTestServer` | 运行 GameTest 后退出 |
| `data` | 运行数据生成器（Datagen），输出到 `src/generated/resources/` |

例如：

```bash
gradle runClient
gradle data
```

## 网络 / 代理问题解决记录

> 本节记录本机（Windows + Clash 代理）遇到的 Gradle 网络问题及解决办法，供后续开发参考。**当前标准流程（wrapper 9.2.1，依赖已缓存）无需代理**；仅当环境变化 / 缓存清空需重新下载时参考本节。

### 现象

Gradle 下载依赖或 Gradle 发行版时抛异常：

```
javax.net.ssl.SSLHandshakeException: (certificate_unknown)
PKIX path building failed: unable to find valid certification path to requested target
```

看起来像"证书不受信任"，但**并非 JDK 证书库损坏**。

### 根因

本机启用了系统代理（Clash，监听 `127.0.0.1:7890`）：

- `curl` 等工具**走系统代理** → 下载正常；
- **Java 默认不走系统代理** → Gradle 直连国际源被网络环境干扰 → TLS 证书校验失败。

因此问题与 VPN 开关无关（Clash 为代理模式而非 TUN），开启 VPN 也不能自动解决 Java 的证书错误。

### 解决 A：构建时显式指定代理

在 Gradle 命令行传入 JVM 代理系统属性：

```bash
gradle -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890 \
       -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 build
```

> 若你的 Clash 端口不同，替换对应端口即可。

### 解决 B：慢节点 + 国内镜像预置缓存

- 某些 Clash 节点对**大文件传输限速严重**（实测低至 ~10KB/s）。可尝试**切换更快的节点**。
- 若仍太慢，可用**国内镜像**直接下载缺失的 jar，再按 Gradle 模块缓存的 **sha1 路径规则**预置进去，Gradle 会直接复用、跳过下载：

```
# 1) 找到缺失 jar 的官方 sha1（小文件走代理可快速拿到）
curl -x http://127.0.0.1:7890 -s https://maven.neoforged.net/releases/<组路径>/<artifact>-<版本>.jar.sha1

# 2) 从国内镜像下载 jar（无需代理，速度快）
#    NeoForge 系：BMCLAPI Maven 镜像
curl -sL -o <file>.jar https://bmclapi2.bangbang93.com/maven/<组路径>/<artifact>-<版本>.jar
#    Maven Central 系：阿里云中央仓镜像
curl -sL -o <file>.jar https://maven.aliyun.com/repository/central/<组路径>/<artifact>-<版本>.jar

# 3) 校验 sha1 后，放入 ~/.gradle/caches/modules-2/files-2.1/<组路径>/<artifact>/<版本>/<sha1>/<文件名>
```

**已用此方法预置过的依赖**（2026-08，NeoForge 21.1.248 构建）：
- `net.neoforged.jst:jst-cli-bundle:2.0.10`（BMCLAPI）
- `io.codechicken:DiffPatch:2.0.0.36`（BMCLAPI）
- `org.ow2.asm:asm-analysis:9.5`（阿里云）
- `software.bernie.geckolib:geckolib-neoforge-1.21.1:4.8.1`（**cloudsmith.io 直连可达，无需代理**，实测可直接下载）

> 补充：`dl.cloudsmith.io`（GeckoLib 仓库）在本机**不经代理即可直连**。若构建报 maven.neoforged.net 被墙超时，可加低超时参数让其在 geckolib 之外的仓库快速失败：`-Dorg.gradle.internal.http.connectionTimeout=8000 -Dorg.gradle.internal.http.socketTimeout=15000`。

### 关于 gradlew Wrapper 的说明

- 项目 `gradle/wrapper/gradle-wrapper.properties` 固定使用 **Gradle 9.2.1**；
- **现状：已修复，`./gradlew.bat build` 为标准构建流程。** 曾因本机 Java 不走系统代理导致 wrapper 下载 9.2.1 失败、缓存残留残缺 zip；已通过**腾讯云镜像**直连下载 `gradle-9.2.1-bin.zip`（sha256 校验与官方一致）并预置进 wrapper 缓存修复；
- `gradlew.bat` 已内置 **JAVA_HOME 默认值**（未定义时指向本机 JDK 21），旧终端 / IDE 直接可用，无需重启；
- 若日后清空 `~/.gradle/wrapper/dists/` 缓存需重新预置（镜像：`https://mirrors.cloud.tencent.com/gradle/gradle-9.2.1-bin.zip`，华为云 `repo.huaweicloud.com` 亦可用）。

### 配置缓存说明

本项目 `gradle.properties` 开启了 `org.gradle.configuration-cache=true`，**在 Gradle 9.2.1（wrapper 标准流程）下正常**。此前在 Gradle 8.14.2 兜底构建时曾遇 ModDevGradle 配置缓存序列化报错，故当时附加 `--no-configuration-cache` 规避（见下「历史记录」）。

### 历史记录：旧规避方式（Gradle 8.14.2 兜底构建）

> 环境问题修复前的临时方案，仅作排障参考。正常开发请直接用 `./gradlew.bat build`。

```bash
# 用缓存的 Gradle 8.14.2 直接构建（当时 wrapper 9.2.1 发行版损坏）
~/.gradle/wrapper/dists/gradle-8.14.2-bin/2pb3mgt1p815evrl3weanttgr/gradle-8.14.2/bin/gradle \
  -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890 \
  -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 \
  build --no-configuration-cache
```

## 常用调试技巧

- 查看 Gradle 状态：`gradle --status`
- 查看依赖报告：`gradle dependencies`
- 清理构建产物：`gradle clean`
- 增量日志调试：`--info` / `--debug`
