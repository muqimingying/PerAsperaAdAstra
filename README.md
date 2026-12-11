# My Mod — Minecraft 1.21.1 NeoForge 模组

一个可运行的最小骨架，已经包含自定义物品、方块、合成配方、掉落物和中英文翻译。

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
gradlew build         :: 打包，产物在 build\libs\mymod-0.1.0.jar
gradlew --stop        :: 停掉 Gradle 守护进程
```

启动后在创造模式搜索「红宝石」即可看到新增内容；9 个红宝石可以合成红宝石块。

## 目录说明

```
src/main/java/com/example/mymod/
  MyMod.java        主类：注册物品、方块、创造标签页
  MyModClient.java  仅客户端的初始化
src/main/resources/
  assets/mymod/     客户端资源：模型、材质、语言
  data/mymod/       服务端数据：配方、战利品表
src/main/templates/ 带占位符的元数据模板（构建时替换）
```

## 改名成你自己的模组

需要同时改这四处，`mod_id` 必须完全一致：

1. `gradle.properties` → `mod_id`、`mod_name`、`mod_group_id`
2. `MyMod.java` → `MODID` 常量、包名
3. `src/main/java/com/example/mymod/` → 改成新包名的目录结构
4. `src/main/resources/assets/mymod`、`data/mymod` → 改成新 mod_id 的目录名

改名后执行 `gradlew --stop` 再 `gradlew build`。

## 注意

本机直连 `maven.neoforged.net` 会被 TLS 阻断，`gradle.properties` 里已配好本地代理
（`127.0.0.1:7890`）。**构建前请先打开代理**，否则拉依赖会失败。

不开代理时可把 `gradle.properties` 的 `neoforge_mirror` 设为
`https://bmclapi2.bangbang93.com/maven/`，但该镜像不含 `neoform-runtime`，通常仍会失败。
