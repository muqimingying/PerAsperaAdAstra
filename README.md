# ！！！全部内容由AI进行制作！！！

# 循此苦旅 以达天际 / Per Aspera Ad Astra

Minecraft **1.21.1** + **NeoForge 21.1.268** 模组。

现已包含：**41 张黑胶唱片**（一首歌一张）、**黑胶唱片机方块**（放入/取出唱片、计时、
红石比较器输出）、合成配方、掉落表、中英文翻译。

## 协议

本模组的源码和素材分别采用两种许可协议：

| 内容 | 协议 | 协议文本 |
|---|---|---|
| **源码**：Java 代码、脚本 | **MIT** | [LICENSE](LICENSE) |
| **资产**：模型、贴图、音效、数据文件等自制素材 | **CC BY-NC-SA 4.0** | [LICENSE-ASSETS.md](LICENSE-ASSETS.md) |

- **源码（MIT）**：任何人都可以自由使用、修改、再分发，包括放进整合包，前提是保留版权声明和协议文本。
- **资产（CC BY-NC-SA 4.0）**：可以复制、修改、再分发（包括放进整合包），但必须署名、不得用于商业目的，
  修改后的素材要继续使用同样的协议。

以下内容**不属于本模组作者**，两种协议都不涵盖，使用前需要取得原作者的授权：

- **唱片封面图**：DOU DOU 的专辑封面，版权归原作者所有。
- **模组图标和标签页图标**：DOU DOU 字样图，版权归原作者所有。
- **歌曲音频**：版权归 DOU DOU 所有，因此没有放进这个仓库，需要用 `tools\setup-real-discs.ps1` 从源文件重新生成。

## 唱片与音频

当前 41 首已全部编码入库，每首都有单声道与立体声两个版本（共 82 个文件，507.1 MB，
打包后 jar 498.5 MB）。采样率取 `min(源, 192000)`，不做虚假升频，q:a 6。
逐张对照见 `唱片清单.md`。

> 体积主要来自 192 kHz 立体声。若要瘦身，跑
> `pwsh -File tools\build-audio.ps1 -MaxRate 48000 -Quality 8`，
> 双版本合计可降到约 130 MB，听感在多数设备上没有差别（见下文「192 kHz 的真实收益」）。

| 项 | 实测事实（来自 1.21.1 反编译源码） |
|---|---|
| 容器格式 | **Ogg Vorbis（.ogg）**，唯一被支持的格式 |
| 声道 | `JOrbisAudioStream` 按文件头 `channels` 建 `AudioFormat`，双声道 → `AL_FORMAT_STEREO16`，**不下混** |
| 采样率 | `SoundBuffer` 把 `format.getSampleRate()` 原样传给 `alBufferData`，**不重采样**，192 kHz 可透传 |
| 播放方式 | `sounds.json` 写 `"stream": true`，走 `Library.Pool.STREAMING` 流式解码 |

### 缓冲与开销（`Channel.java` 实测）

`attachBufferStream` 用 `calculateBufferSize(format, 1)` = **1 秒音频**为一个缓冲区，一次压 4 个。
所以每张正在播放的唱片占 `采样率 × 声道 × 2 字节 × 4`：

| 采样率 | 单缓冲 | 4 缓冲 | 每秒解码量 |
|---|---|---|---|
| 48 kHz | 192 KB | 768 KB | 192 KB |
| 96 kHz | 384 KB | 1.5 MB | 384 KB |
| 192 kHz | 768 KB | **3 MB** | **768 KB** |

而且 `stream: true` 不是可选项：不写它整首歌会一次性解码进内存，192 kHz/立体声约 768 KB/s，
一首 7 分钟的歌就是 322 MB。

### 单声道 / 立体声双版本

每首歌在 `assets/perasperaadastra/sounds/` 下有两个文件：

| 文件 | 声道 | 何时播放 |
|---|---|---|
| `disc_NN.ogg` | 单声道 | 默认。引擎把它当作点声源，随站位左右摆、随转身改变声像 |
| `disc_NN_stereo.ogg` | 立体声 | 玩家**戴着耳机**时 |

切换发生在客户端 `HeadphoneSoundHandler`：`PlaySoundEvent` 在声源进入 `SoundEngine` 前
被拦截，若本地玩家戴着耳机，就把 `SimpleSoundInstance` 换成同位置、同音量（RECORDS / 4.0 /
LINEAR）的立体声实例。因为替换的是声源本身，距离衰减与 Sound Physics Remastered
的遮挡、混响全部保持不变。

代价：立体声缓冲不支持 HRTF，戴耳机时方位感减弱——这正是「戴耳机听唱片」应有的感受。

### 耳机（Curios 联动）

耳机是一个 `Equipable` 物品，行为随是否安装 Curios 而变：

| 环境 | 行为 |
|---|---|
| 装了 Curios | 右键直接放进**头饰栏**（`head`）。原版头盔位拒绝放入，避免同一个物品有两个入口 |
| 没装 Curios | 退化为头盔位装备，右键直接戴上 |

实现方式：`data/curios/tags/item/head.json` 把耳机加入 `curios:head` 标签（Curios 的
`head` 槽用 `curios:tag` 校验器），所以只要 Curios 存在就能被识别；
`HeadphonesItem#canEquip` 在 Curios 存在时拒绝 `EquipmentSlot.HEAD`。

Curios 9.x 起，槽位归属改由数据包声明，模组自带的 Curios 数据里**没有**玩家的槽位分配，
所以本模组补了一份 `data/perasperaadastra/curios/entities/player.json`，给玩家一个 `head` 槽。
注意 `slots` 必须是不带命名空间的字符串数组（`["head"]`），写成 `curios:head` 或对象会被
`CuriosEntityManager` 判为非注册槽位。

右键戴耳机的代码直接调用 `CuriosApi` 把物品塞进头饰栏的第一个空位，不依赖 Curios 的界面
（界面按钮打不开时也能戴）。整个过程只有音效，不弹屏幕提示。

判断是否戴着耳机时，头盔位和 Curios 槽位都会检查。Curios 的调用隔离在
`CuriosBridge` 里，并用 `ModList.isLoaded("curios")` 守住——没装 Curios 时这个类根本不会被加载。

Curios 在 `build.gradle` 里是 `compileOnly`（坐标 `maven.modrinth:curios:9.6.1+1.21.1`）
加 `localRuntime`（只在开发客户端里跑，方便调试），不随模组打包，运行时不强制安装。

### 192 kHz 的真实收益

管线是透传的，但终点是声卡：OpenAL Soft 会把缓冲重采样到设备实际采样率（多数 48 kHz），
默认用的是线性插值。也就是说 48 kHz 设备上播 192 kHz 文件，得到的是「192 kHz 解码 + 线性降采样」，
比直接用 48 kHz 母带多 4 倍解码和 4 倍内存，听感没有提升。**除非你的 DAC 真的跑 192 kHz，否则用 48 kHz。**
想改 OpenAL 的重采样质量，可在 `%APPDATA%\.minecraft\alsoft.ini` 里写 `resampler=bsinc24`。


## 目录说明

```
src/main/java/com/perasperaadastra/
  PerAsperaAdAstraMod.java        主类：注册唱片、唱片机、声音事件、创造标签页
  Disc.java                       41 张唱片的清单（id / 中文名 / 英文名 / 时长）
  RecordPlayerBlock.java          唱片机方块：放入、取出、比较器
  RecordPlayerBlockEntity.java    方块实体：存唱片、计时、驱动播放
  PerAsperaAdAstraModClient.java  仅客户端的初始化
src/main/resources/
  assets/perasperaadastra/        客户端资源：模型、材质、语言、sounds.json
  data/perasperaadastra/          服务端数据：配方、战利品表、jukebox_song 定义
src/main/templates/        带占位符的元数据模板（构建时替换）
tools/new-disc-assets.ps1  重新生成 41 张唱片的贴图/模型/声音定义
tools/encode-music.ps1      编码音频并回写真实时长
music/                     放源音频，不参与打包
AGENTS.md                  给 AI 助手的硬性约束，改代码前先读
```

## 环境

- Minecraft 1.21.1
- NeoForge 21.1.268
- Java 21（本机：`C:\Users\32926\jdks\jdk21\jdk-21.0.13.1+2`）
- Gradle 9.2.1（wrapper 已指向腾讯镜像）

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

## 注意

本机直连 `maven.neoforged.net` 会被 TLS 阻断，`gradle.properties` 里已配好本地代理
（`127.0.0.1:7890`）。**构建前请先打开代理**，否则拉依赖会失败。

不开代理时可把 `gradle.properties` 的 `neoforge_mirror` 设为
`https://bmclapi2.bangbang93.com/maven/`，但该镜像不含 `neoform-runtime`，通常仍会失败。
