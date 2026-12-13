# 给 AI 助手的项目约束

你正在协助开发「**循此苦旅 以达天际 / Per Aspera Ad Astra**」，
一个 **Minecraft Java 版 1.21.1 / NeoForge 21.1.268** 模组。
以下规则是硬性约束，违反其中任何一条都会导致代码无法编译或游戏崩溃。

## 环境事实（不要臆测，以这里为准）

| 项 | 值 |
| --- | --- |
| Minecraft | 1.21.1 |
| NeoForge | 21.1.268 |
| Java | 21（Temurin） |
| 构建 | Gradle 9.2.1 + ModDevGradle 2.0.150 |
| mod_id | `perasperaadastra` |
| 包名 | `com.perasperaadastra` |
| 主类 | `com.perasperaadastra.PerAsperaAdAstraMod` |

## 一、禁止凭记忆写 API

1. 在写任何涉及 `net.minecraft.*` 或 `net.neoforged.*` 的代码之前，先在本项目内检索真实源码确认签名：
   - 反编译源码：`build/moddev/artifacts/` 下的 sources jar，或 IDE 中已挂载的依赖源码
   - Gradle 缓存：`%USERPROFILE%\.gradle\caches\modules-2\files-2.1\`
2. 如果检索不到，**明确说"需要确认"**，不要编造方法名、参数或类路径。
3. 1.20 → 1.21 之间发生了大量破坏性改动，训练数据里的旧写法大多已失效。典型陷阱：
   - 物品组件化：`Item.Properties#food(...)` 之外的能力改走 `DataComponents`
   - 数据包目录在 1.21 改为**单数**：`recipe/`、`loot_table/`、`advancement/`、`tags/item/`
   - `@EventBusSubscriber` 在 NeoForge 中的包名是 `net.neoforged.fml.common`
   - 战利品表根节点需要 `"type": "minecraft:block"`
   - 合成配方的产物用 `"id"` 而不是 `"item"`

## 二、注册规范

- 一律使用 `DeferredRegister`，不使用已废弃的旧注册方式。
- 新增物品/方块时，**五个文件必须同步创建**，少一个就会出现紫黑方块或"missing texture"：
  1. `src/main/java/com/perasperaadastra/PerAsperaAdAstraMod.java` 中的注册代码
  2. `assets/perasperaadastra/lang/en_us.json` + `zh_cn.json` 的翻译键
  3. `assets/perasperaadastra/models/item/<name>.json`
  4. `assets/perasperaadastra/textures/item/<name>.png`（物品）或 `blockstates/` + `models/block/` + `textures/block/`（方块）
  5. 方块必须有 `data/perasperaadastra/loot_table/blocks/<name>.json`，否则挖了不掉落
- 翻译键格式：物品 `item.perasperaadastra.<name>`，方块 `block.perasperaadastra.<name>`，标签页 `itemGroup.perasperaadastra`。

## 三、1.21.1 音频相关硬约束（已实测，改之前先读）

1. **`jukebox_song` 是动态注册表**（随存档/数据包加载），**不能**用 `DeferredRegister`
   注册，否则游戏启动即崩。做法只有两步：
   - 写 `data/<modid>/jukebox_song/<id>.json`（字段：`sound_event`、`description`、
     `length_in_seconds`、`comparator_output` 0-15）
   - 物品用 `new Item.Properties().jukeboxPlayable(ResourceKey.create(Registries.JUKEBOX_SONG, rl))`
     引用它，物品本身不需要任何数据文件
2. **音频只能是 Ogg Vorbis**。`JOrbisAudioStream` 按文件头里的 `rate` 和 `channels` 建
   `AudioFormat(rate, 16, channels)`，`SoundBuffer` 把 `format.getSampleRate()` 原样传给
   `alBufferData`，**引擎不做重采样、不做声道下混**，所以 48k/96k/192k、单/立体声都能直接透传。
3. 长曲（>60s）必须在 `sounds.json` 里写 `"stream": true`。否则整首歌在加载时一次性
   解码进内存：192kHz/立体声/16bit ≈ 768 KB/s，一首 6 分钟就是 276 MB。
4. 自定义方块要能放唱片，**不能指望** `JukeboxPlayable.tryInsertIntoJukebox`——它硬编码只认
   `Blocks.JUKEBOX`。必须自己实现 `useItemOn` 里的放入逻辑。
5. 播放靠原版链路：`JukeboxSongPlayer#play` → `levelEvent 1010` → 客户端
   `LevelRenderer#playJukeboxSong` → `SimpleSoundInstance.forJukeboxSong`（RECORDS、音量 4.0、
   LINEAR 衰减）。走这条路，Sound Physics Remastered 会自动接管，**不需要写兼容代码**。
6. 唱片时长 `length_in_seconds` 必须等于音频真实长度，否则歌曲被提前掐断或空转。
7. **单声道 / 立体声是两套文件**：`disc_NN.ogg`（单声道，默认）与 `disc_NN_stereo.ogg`
   （立体声，戴耳机时播放）。新增歌曲必须两个都生成，否则 `HeadphoneSoundHandler`
   的替换会静默失败、回退到单声道。
8. **Curios 是必需前置**（`implementation` + mods.toml 里 `required`）。可以直接调用
   Curios 的类，不需要 `ModList.isLoaded` 守卫；但仍把实际调用集中在 `CuriosBridge` 里，
   别把 Curios 类型撒到各处。
9. 耳机只能进 Curios 头饰栏，`HeadphonesItem#canEquip` 恒为 `false`。
   不要恢复"没装 Curios 就装备到原版头盔位"的退化路径，也不要为头盔位写渲染层。
10. Curios 槽位靠物品标签声明，不需要写代码：`data/curios/tags/item/head.json`。
    注意 1.21 的目录是单数 `tags/item/`。

## 四、改动纪律

1. **一次只做一个最小功能**，改完立刻能通过 `gradlew build`。
2. 不要修改 `build.gradle` / `settings.gradle` / `gradle.properties` 中的版本号、仓库地址和镜像配置，除非用户明确要求。
3. 不要引入未在 `build.gradle` 中声明的依赖。
4. 不要使用 Mixin，除非用户明确要求并确认目标方法签名。
5. 改完 Java 代码后，提醒用户跑 `gradlew runClient` 在游戏内验证——编译通过不等于功能正常。

## 五、网络环境说明

本机直连 `maven.neoforged.net` 会被 TLS 阻断，`neoform-runtime` 这类构件国内镜像也没有。
`gradle.properties` 里已经配好代理（`127.0.0.1:7890`），构建依赖代理运行，不要删掉这四行。

不开代理时，把 `gradle.properties` 的 `neoforge_mirror` 设为
`https://bmclapi2.bangbang93.com/maven/`（但镜像不覆盖 `neoform-runtime`，可能仍会失败）。

## 六、交付前自检

- [ ] `gradlew build` 通过
- [ ] 产物 `build/libs/perasperaadastra-<版本号>.jar` 存在
- [ ] 新增内容在创造模式标签页可见
- [ ] 有配方、有掉落物、有中英文翻译
- [ ] 唱片同时有 `disc_NN.ogg` 与 `disc_NN_stereo.ogg`
- [ ] `neoforge.mods.toml` 里 `curios` 仍是 `required`
- [ ] 没有残留"原版头盔位放耳机"的路径
