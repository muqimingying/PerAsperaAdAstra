# 循此苦旅 以达天际 / Per Aspera Ad Astra

Minecraft **1.21.1** + **NeoForge 21.1.268** 模组。

现已包含：星辰碎片、星辰块、9→1 合成配方、方块掉落表、中英文翻译。
这是一个可运行的最小骨架，用来验证从代码到游戏的整条链路。

## 环境

- Minecraft 1.21.1
- NeoForge 21.1.268
- Java 21（本机：`C:\Users\32926\jdks\jdk21\jdk-21.0.13.1+2`）
- Gradle 9.2.1（wrapper 已指向腾讯镜像）

## 常用命令

```bat
set JAVA_HOME=C:\Users\32926\jdks\jdk21\jdk-21.0.13.1+2

gradlew runClient     :: 启动带模组的客户端
gradlew runServer     :: 启动带模组的服务端
gradlew build         :: 打包，产物在 build\libs\perasperaadastra-0.1.0.jar
gradlew --stop        :: 停掉 Gradle 守护进程
```

启动后在创造模式搜索「星辰」，或直接输入 `/give @s perasperaadastra:star_shard`。
9 个星辰碎片可以合成星辰块。

## 目录说明

```
src/main/java/com/perasperaadastra/
  PerAsperaAdAstraMod.java        主类：注册物品、方块、创造标签页
  PerAsperaAdAstraModClient.java  仅客户端的初始化
src/main/resources/
  assets/perasperaadastra/        客户端资源：模型、材质、语言
  data/perasperaadastra/          服务端数据：配方、战利品表
src/main/templates/        带占位符的元数据模板（构建时替换）
AGENTS.md                  给 AI 助手的硬性约束，改代码前先读
```

## 命名规则备忘

`mod_id` 只能是小写字母、数字、下划线，且以字母开头，所以
`Per aspera ad astra` 落地成 **`perasperaadastra`**。它在四个地方必须完全一致：

1. `gradle.properties` 的 `mod_id`
2. `PerAsperaAdAstraMod.MODID` 常量
3. `src/main/templates/META-INF/neoforge.mods.toml` 的 modId
4. `assets/perasperaadastra`、`data/perasperaadastra` 的目录名

## 注意

本机直连 `maven.neoforged.net` 会被 TLS 阻断，`gradle.properties` 里已配好本地代理
（`127.0.0.1:7890`）。**构建前请先打开代理**，否则拉依赖会失败。

不开代理时可把 `gradle.properties` 的 `neoforge_mirror` 设为
`https://bmclapi2.bangbang93.com/maven/`，但该镜像不含 `neoform-runtime`，通常仍会失败。
