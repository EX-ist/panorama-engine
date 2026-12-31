# Panorama Engine

[简体中文](#简体中文) · [English](#english)

Panorama Engine 是一个面向 Minecraft: Java Edition 的 Fabric 客户端模组，可在标题界面挑选、预览并切换 3D 全景图。内置历代版本与特殊预设，也支持自定义六面全景、静态图片和视频背景。

当前版本：**1.1.6+26.3**。界面语言：简体中文、English。

## 简体中文

### 环境与安装

| 项目 | 要求 |
| --- | --- |
| Minecraft: Java Edition | **26.3** |
| Java | **25** |
| Fabric Loader | **0.20.1 或更新版本** |
| Fabric API | 与 26.3 兼容的版本（开发时使用 `0.167.0+26.3`） |
| Yet Another Config Lib (YACL) | **3.9.7 或更新版本**，用于渲染设置界面 |
| Mod Menu（可选） | **21.0.2 或更新版本**，用于从模组列表打开选择界面 |
| WATERMeDIA 与 WATERMeDIA: Binaries（可选） | 两者均需安装，**3.0.4 至 3.1 之前**，用于视频播放 |

把 `panorama-engine-1.1.6+26.3.jar` 和必需的 Fabric API、YACL 放进游戏实例的 `mods` 文件夹，启动游戏即可。设置保存于客户端，普通服务端无需做任何配置。视频前置不是启动游戏的必需品：未安装时仅视频不能播放，其他全景图和游戏本体不受影响。

### 打开全景图界面

标题界面的「选项」按钮左侧有一个 **16×16 的原版 painting 物品图标**小按钮（按钮底色仍为原版按钮样式），悬停会显示「切换标题界面的全景图」；点击进入「选择全景图」。安装 Mod Menu 后，也可以从模组列表里的配置按钮进入。

界面顶部有四个标签页：

- **原版**：内置的 Java 版标题界面全景图，包括历史版本和当前版本。
- **特殊**：愚人节快照、基岩版和其他特殊的 Minecraft 标题界面全景图。
- **自定义**：`panorama` 文件夹中的本地文件，以及已安装资源包中的标题全景图。
- **选项**：模组设置，分为「全景图行为」「全景图效果」「视频与显示」三组。

在内置预设上悬停会显示预览（首次使用时生成 256×256 缩略图并缓存）。点击一项立即切换并保存；选中的行会显示「（已选）」。

### 选项

#### 全景图行为

| 设置 | 说明 |
| --- | --- |
| 启用全景图引擎 | 默认开启。关闭后，标题界面重新使用游戏和你启用的资源包提供的全景图，原选择会保留，重新启用时恢复。 |
| 进入游戏时的全景图 | **默认**：沿用上次选择；**随机**：每次启动时从内置预设中另选一项。 |
| 自动切换全景图 | 默认关闭。参见下方的自动切换说明。 |
| 自动切换频率 | 滑块，**1–60 分钟**，默认 5 分钟。 |
| 静态图/视频背景 | 默认开启。静态图片或视频在显示全景图的界面铺满（按比例裁剪填满，不拉伸）；关闭后这些界面回到六面全景。不可见的界面会暂停视频。 |
| 鼠标控制全景图 | 默认开启。参见下方的鼠标控制说明。 |

**自动切换的计时规则**：只有模组启用、开关开启且当前显示标题界面时才会计时。到点后切换到另一个内置预设（原版、特殊或当前版本），不会切到自定义文件。进入世界、打开设置或其他界面时暂停并保留剩余时间；回到标题后继续。手动选图、改变间隔或重新启用开关会重启倒计时。若没有其他内置预设可选，会等待下一个间隔再试。

**鼠标控制**：在显示六面全景图的界面空白处，按住鼠标左键水平拖动即可控制旋转；拖动影响旋转速度，松手后保留惯性并逐渐减速。原版的自动旋转始终叠加，鼠标只提供额外拖动和惯性。按钮、滑条和列表上的操作优先于拖动，不会被当成背景拖动。关闭该选项后恢复普通的自动旋转。该控制不作用于静态图片或视频背景。

#### 全景图效果

| 设置 | 说明 |
| --- | --- |
| 模糊程度 | 滑块，**0–100**，默认 0（不处理）。 |
| 模糊类型 | **高斯模糊**（默认）或**像素化**。 |

效果作用于六面全景图和静态图片背景，在载入/应用背景贴图时处理；强度为 0 时保持原图。视频由 WATERMeDIA 实时输出，不参与模糊或像素化；预览缩略图同样保持清晰。

#### 视频与显示

「WATERMeDIA 视频播放前置（可选）」一行显示视频后端状态：未安装、正在加载或初始化、已就绪。点击可重新检测。未安装或未就绪时只是视频无法播放；已保存的视频选择会保留。安装 WATERMeDIA 和 WATERMeDIA: Binaries 3.0.4–3.0.x 后重启游戏，再回来确认状态。

### 自定义全景图

把文件放进游戏目录（与 `mods`、`config` 同级）的 `panorama` 文件夹，或点击「自定义」页的「上传文件」选择。上传会把文件复制到 `panorama`，不移动或修改原文件；重名时在文件名后加 ` (2)`、` (3)` 等序号，不覆盖已有文件。导入是异步的，期间会显示「正在导入文件…」；失败时会提示无法导入并保留之前的选择。

支持三种形式，文件名（不含扩展名）作为列表中的显示名称：

**六面全景压缩包（`.zip`）**

- 压缩包内必须**正好有 6 张** PNG、JPG 或 JPEG 图片；非图片文件忽略。六张必须是**同边长的正方形**。
- 按完整路径忽略大小写排序后，依次对应 `panorama_0` 到 `panorama_5` 六个面。建议直接放在压缩包根目录，以 `0.png` 到 `5.png` 命名；`__MACOSX/` 下的元数据会被忽略。面的顺序决定接缝和方向，模组不会验证方向是否美术上正确。
- 缺面、多余图片、非图片或尺寸不符会导致该压缩包无法作为全景加载，并保留之前的选择。

**单张静态图片（`.png`、`.jpg`、`.jpeg`）**

开启「静态图/视频背景」时作为全屏背景，按窗口比例以 cover 方式铺满（多余部分裁掉）。关闭该选项后，选中的静态图片不会作为六面全景使用，界面保留原版流程。

**视频（`.mp4`、`.m4v`、`.mov`、`.mkv`、`.webm`、`.avi`）**

由外部的 WATERMeDIA 播放，不修改原文件。播放中的视频会在第一帧真正可显示后才替换当前背景；切换另一段视频时，旧视频保持可见直到新视频就绪，新视频启动失败则继续显示旧视频并保留原选择。未安装兼容视频前置时仍会列出但不能播放。列出扩展名不代表所有编码都受支持，解码依赖已安装的 WATERMeDIA 和系统环境。需要 **WATERMeDIA** 与 **WATERMeDIA: Binaries** 两个独立模组（3.0.4 或更新，低于 3.1）；它们不内置在本模组里，也不需要单独的 FFmpeg 路径配置。旧配置里的 `ffmpegPath` 会被忽略。

### 资源包提供的全景图

模组会扫描已安装资源包中的标题界面全景图，包括在「资源包」界面未启用的资源包；条目显示在「自定义」页，名称后带「（资源包）」或「（资源包，静态）」。可以像本地全景一样悬停预览和点击选择。

关闭「启用全景图引擎」后，标题界面回到原版流程，由已启用的资源包决定背景。资源包全景的正常显示取决于资源包文件完整性、face 朝向和格式。

### 全景截图快捷键

打开原版「选项 → 控制 → 杂项」找到「将游戏内景象保存为全景图压缩包」。它**默认不绑定按键**，玩家可像其他原版控制项一样自行设置。

进入一个已载入的世界后，在游戏内（没有打开其他界面）按一次快捷键：模组在当前位置当场渲染前、右、后、左、天顶、天底六个方向，使用 90° 全景相机，保存的是**你此刻周围的世界画面**，不是标题界面的旧全景贴图，也不是把窗口截图切成六份。六张图来自同一个视角位置，并在同一个世界刻紧接渲染；不包含物品栏、准星、文字或第一人称手持物，也不会为了截图改变你保存的 FOV、视角或渲染设置。世界的光照、天气、实体和方块按当时实况保留。

输出写入游戏目录的 `panorama/`，按已有最大编号递增：`panorama-screenshot-0001.zip`、`0002.zip`……不覆盖已有压缩包。zip 内固定是 `panorama_0.png` 到 `panorama_5.png`（Minecraft 六方向），可以直接在「自定义」页作为全景图预览和使用，不需要再转码。截图有独立的游戏内渲染流程，不要求先选择六面预设；放在标题界面时只能查看标题背景，不会截屏。捕获期间不要退出世界或再次按键。

截图时游戏会短暂渲染六个视角，随后在后台写入 PNG；模组把六张图放进自己的专用临时目录中转，等到六个文件都写完并校验为等大的正方形 PNG 后才生成你的 zip，随后删除临时目录。不会改动或占用你的 `screenshots/` 文件夹。失败或超时（60 秒）会给出提示，不留下不完整的 zip。此快捷键不依赖 WATERMeDIA，也不依赖你当前选择的是哪张全景图。

### 配置与缓存

界面里修改会自动保存到 `config/panorama-engine.json`。可手动编辑（建议先关闭游戏）；缺失或无效的字段回退到默认值，超范围数值会被限制到允许范围。

| 键 | 类型与默认值 | 作用 |
| --- | --- | --- |
| `panorama` | 字符串，默认 `current` | 上次选中的预设或自定义标识。 |
| `enabled` | 布尔，默认 `true` | 是否启用模组。 |
| `launch` | `default` 或 `random`，默认 `default` | 启动时沿用上次选择，或随机换一个内置预设。 |
| `autoSwitch` | 布尔，默认 `false` | 在标题界面停留时是否定时自动切换。 |
| `staticBackground` | 布尔，默认 `true` | 静态图片或视频是否铺满显示全景的界面。 |
| `mousePanorama` | 布尔，默认 `true` | 是否允许鼠标拖动与惯性。 |
| `intervalMinutes` | 整数，默认 `5` | 自动切换间隔，1–60 分钟。 |
| `blurStrength` | 整数，默认 `0` | 背景处理强度，0–100。 |
| `blurType` | `gaussian` 或 `pixelate`，默认 `gaussian` | 高斯模糊或像素化。 |

没有新配置但存在旧版 `config/panorama-switcher.json` 时，会读取旧选择并迁移到新配置；旧的无用字段忽略。

- `config/panorama-engine/thumbnails/`：悬停预览缩略图缓存，可安全删除，需要时重新生成。
- `panorama/`：你的自定义文件目录，首次使用时自动创建。**不是缓存**，不要连带里面的图片、压缩包和视频一起删除。

### 从源码构建

需要 JDK 25。在仓库根目录运行：

```powershell
& '.\gradlew.bat' build --console=plain
```

产物为 `build/libs/panorama-engine-<版本>+26.3.jar`；当前 `gradle.properties` 的版本是 `1.1.6+26.3`，所以文件名是 `panorama-engine-1.1.6+26.3.jar`。模组打包了大量 512×512 全景贴图，jar 约 100 MB。

项目使用 Fabric Loom 的 split sources：主要客户端代码位于 `src/client/java/panorama/engine/client/`，语言文件位于 `src/main/resources/assets/panorama-engine/lang/`。内置预设从 `src/main/resources/assets/panorama-engine/textures/panorama/` 的 `vanilla/` 与 `special/` 子文件夹自动扫描（目录名小写，符合资源路径规则）：版本文件夹名即显示名，每文件夹需正好六张按文件名排序的面图。要增加版本，放入同格式的六个面并重新构建即可；具体命名无需改 Java。

编译时引用 WATERMeDIA 静态 API。本地手动构建需要把官方**未修改**的 `watermedia-3.0.4.jar` 与 `watermedia_binaries-3.0.4.jar` 放到 `libs/watermedia/`（由 `build.gradle` 的本地仓库读取）。GitHub Actions 的 `build` 工作流会在构建前从 SrRapero720/watermedia 与 SrRapero720/watermedia-binaries 的 `3.0.4` release 下载这两个文件，并按固定 SHA-256 校验；校验失败会停止构建。这些二进制**不会提交到仓库**，也不作为 Actions 制品上传，也不会被本模组打包。玩家播放视频仍需自行安装对应运行前置。工作流构建成功后只上传 `panorama-engine-1.1.6+26.3.jar`（不再上传 sources jar 或编译依赖）。

附带三个不依赖 Minecraft 的纯 Java 验证程序（均需用 `javac -encoding UTF-8 -d build/<harness> <其源码>` 编译后运行对应类）：

```powershell
javac -encoding UTF-8 -d build/timer-harness src/client/java/panorama/engine/client/AutoSwitchTimer.java tools/AutoSwitchTimerHarness.java
java -Dfile.encoding=UTF-8 -cp build/timer-harness panorama.engine.client.AutoSwitchTimerHarness
```

- `tools/AutoSwitchTimerHarness.java`：用手动时钟验证自动切换的计时、暂停、重置与手动/自动切换语义。
- `tools/PanoramaScreenshotHarness.java`：验证截图压缩包的命名、ZIP 条目顺序与不覆盖已有文件（`PanoramaScreenshotArchive`）。
- `tools/VideoRenderPumpHarness.java`：验证共享的 WATERMeDIA OpenGL 任务队列（`VideoRenderPump`）。

这些检查不替代游戏内对渲染、鼠标手感、视频和资源包的测试。

### 说明、限制与许可

- 内置全景图随模组打包；素材来源为 Minecraft，版权归 Mojang/Microsoft 所有，用于展示历史标题界面。
- 自动切换只在标题界面计时，仅在内置全景预设间切换；没有候选时会再等一个间隔。
- 缺少兼容的 WATERMeDIA 双前置或未就绪时，视频无法播放；其它全景与功能继续工作。可到「选项 → 视频与显示」重新检测。
- 鼠标拖动、惯性、模糊与自动切换的数值行为已有部分逻辑验证，但实际观感、手感和不同环境下的显示仍需在游戏内确认。
- 模组代码采用 **MIT** 许可。源码、问题与更新：<https://github.com/EX-ist/panorama-engine>。

---

## English

Panorama Engine is a **client-side Fabric mod for Minecraft: Java Edition**. It lets you pick, preview and switch the 3D panorama behind the title screen: bundled panoramas from earlier releases and special editions, plus your own six-face cubes, still images and videos.

Current version: **1.1.6+26.3**. UI languages: Simplified Chinese and English.

### Requirements and installation

| Item | Version |
| --- | --- |
| Minecraft: Java Edition | **26.3** |
| Java | **25** |
| Fabric Loader | **0.20.1 or newer** |
| Fabric API | compatible with 26.3 (`0.167.0+26.3` used for development) |
| Yet Another Config Lib (YACL) | **3.9.7 or newer**, required for the settings UI |
| Mod Menu (optional) | **21.0.2 or newer**, to open the picker from the mod list |
| WATERMeDIA and WATERMeDIA: Binaries (optional) | both required for video playback, **3.0.4 up to but excluding 3.1** |

Put `panorama-engine-1.1.6+26.3.jar`, Fabric API and YACL in your instance's `mods` folder and launch the game. Settings are client-side; a normal server needs no setup. The video mods are optional at launch: without them only video playback is unavailable, and other panoramas and vanilla gameplay are unaffected.

### Opening the picker

A small button with the **vanilla 16×16 painting item icon** sits immediately left of **Options** on the title screen (the button background is still the vanilla button style). Its tooltip reads "Change the title screen panorama" and clicking opens **Select Panorama**. With Mod Menu installed, the config button in the mod list opens it too.

There are four tabs:

- **Vanilla**: bundled Java Edition title-screen panoramas, including historical releases and the current version.
- **Special**: April Fools' snapshots, Bedrock Edition and other special Minecraft title panoramas.
- **Custom**: files in your `panorama` folder and title panoramas found in installed resource packs.
- **Options**: mod settings, arranged in **Panorama Behavior**, **Panorama Effects** and **Video & Display** groups.

Hover a built-in preset for a preview (a 256×256 thumbnail is generated on first use and cached). A click applies the panorama immediately and saves it; the selected row shows **(selected)**.

### Options

#### Panorama Behavior

| Setting | What it does |
| --- | --- |
| Enable panorama engine | On by default. When off, the title screen uses the game's and your enabled resource packs' panorama again. Your saved choice is kept and restored on re-enable. |
| Panorama on launch | **Default** keeps the last choice; **Random** picks another built-in preset on each launch. |
| Auto switch panorama | Off by default. See the timing rules below. |
| Auto switch frequency | Slider, **1–60 minutes**, default 5. |
| Image/video background | On by default. A still image or video covers each screen that shows a panorama (cover-fit, cropped rather than stretched). When off, those screens return to the six-face panorama. Video pauses while its screen is hidden. |
| Mouse control panorama | On by default. See mouse controls below. |

**Auto switching** is counted only while the mod and this option are enabled and the title screen is shown. When the time is up it switches to another **built-in** preset (Vanilla, Special or Current), never a custom file. Entering a world, opening settings or any other screen pauses the timer and keeps the remaining time; returning to the title resumes it. Choosing a panorama manually, changing the interval or turning the switch on again restarts the countdown. If no other built-in preset is available, it waits another interval and tries again.

**Mouse control**: on a screen showing the six-face panorama, hold the left mouse button and drag horizontally on an empty area to spin it. Dragging adds speed; after release the momentum gradually slows while vanilla's own rotation continues. Buttons, sliders and lists keep priority and do not start a background drag. Turn the option off for ordinary automatic rotation only. It does not apply to a still-image or video background.

#### Panorama Effects

| Setting | What it does |
| --- | --- |
| Blur strength | Slider, **0–100**, default 0 (untouched). |
| Blur type | **Gaussian Blur** (default) or **Pixelate**. |

Effects are applied to six-face panoramas and still-image backgrounds while their texture is loaded or applied; zero strength keeps the original image. Videos are rendered live by WATERMeDIA and are not blurred or pixelated, and preview thumbnails stay sharp.

#### Video & Display

The **WATERMeDIA video backend (optional)** row shows the video backend state: not installed, loading or initializing, or ready. Click it to check again. If it is missing or not ready, only videos cannot play; a saved video selection is kept. Install both WATERMeDIA and WATERMeDIA: Binaries 3.0.4–3.0.x, restart the game, then check this row again.

### Custom panoramas

Place files in the `panorama` folder in the game directory (next to `mods` and `config`), or use **Upload file** on the Custom tab. Uploading copies the file into `panorama` without moving or changing the original. If the name is taken, ` (2)`, ` (3)` and so on are appended; existing files are never overwritten. Import runs asynchronously and shows "Importing file..."; a failure is reported while the previous selection remains active.

Three formats are accepted. The file name without its extension is the display name.

**Six-face archive (`.zip`)**

- The archive must contain **exactly six** PNG, JPG or JPEG images; other files are ignored. All six must be **square and the same size**.
- Images are sorted by full entry path, case-insensitively, and used as faces `panorama_0` through `panorama_5`. Keeping them at the archive root as `0.png`–`5.png` is recommended. `__MACOSX/` metadata is ignored. Face order determines seams and orientation; the mod does not check whether the artwork is oriented correctly.
- Missing faces, extra images or mismatched dimensions make the archive unusable as a panorama; the previous selection stays active.

**Single still image (`.png`, `.jpg`, `.jpeg`)**

With **Image/video background** on, it is drawn as a full-screen cover-fit background (centred, cropped to the window aspect). With that option off, a selected still image is not used as a six-face cube; the screens keep the vanilla flow.

**Video (`.mp4`, `.m4v`, `.mov`, `.mkv`, `.webm`, `.avi`)**

Played by external WATERMeDIA without modifying the original file. A playing video is replaced only when the next one has a displayable first frame: the old video stays visible while the new one loads, and a failed switch keeps the old video and its selection. Without compatible video mods the entry is still listed but cannot play. Recognising an extension does not guarantee every codec works; decoding depends on the installed WATERMeDIA and your system. Install the two separate mods **WATERMeDIA** and **WATERMeDIA: Binaries** (3.0.4 or newer, before 3.1). They are not bundled. No separate FFmpeg path is needed; an old `ffmpegPath` field is ignored.

### Panoramas from resource packs

The mod scans installed resource packs for title-screen panoramas, including packs not enabled on the Resource Packs screen. These entries appear on the **Custom** tab marked **(Resource Pack)** or **(Resource Pack, Still)**, and can be previewed and selected like local panoramas.

With **Enable panorama engine** off, the title screen returns to the vanilla flow driven by your enabled packs. Whether a pack panorama displays correctly depends on the pack's files, face orientation and format.

### Configuration and caches

Changes in the UI save automatically to `config/panorama-engine.json`. You may edit it manually (closing the game first is advised). Missing or invalid fields fall back to defaults; out-of-range numbers are clamped.

| Key | Type and default | Purpose |
| --- | --- | --- |
| `panorama` | string, default `current` | Last selected preset or custom identifier. |
| `enabled` | boolean, default `true` | Whether the mod is active. |
| `launch` | `default` or `random`, default `default` | Keep the last choice, or pick a random built-in preset at startup. |
| `autoSwitch` | boolean, default `false` | Automatically switch while the title screen stays open. |
| `staticBackground` | boolean, default `true` | Whether a still image or video fills panorama screens. |
| `mousePanorama` | boolean, default `true` | Whether mouse drag and inertia are enabled. |
| `intervalMinutes` | integer, default `5` | Auto-switch delay, 1–60 minutes. |
| `blurStrength` | integer, default `0` | Background effect strength, 0–100. |
| `blurType` | `gaussian` or `pixelate`, default `gaussian` | Gaussian blur or pixelation. |

If no new config exists but an old `config/panorama-switcher.json` is present, the old selection is read and migrated; obsolete fields are ignored.

- `config/panorama-engine/thumbnails/`: hover-preview cache. Safe to delete; regenerated as needed.
- `panorama/`: your custom files, created when first needed. It is **not a cache**; do not delete its images, archives or videos with it.

### Panorama screenshot shortcut

Open vanilla **Options → Controls → Miscellaneous** to find **Save in-world panorama as zip**. It is **unbound by default**; assign any key or mouse button on the Controls screen as usual.

Enter a loaded world and press the shortcut while in gameplay (no other screen open). The mod renders your surroundings on the spot in up, down and the four horizontal directions from your current position with a true 90-degree panorama camera. The zip contains what you actually see **around you in the world at that moment** — not the title screen's previously loaded panorama texture and not a window screenshot cut into six pieces. The six views share one eye position and are rendered back to back in the same world tick. They omit the hotbar, crosshair, text and first-person hand, and taking the picture does not change your saved FOV, view direction or render settings.

Files are named sequentially in the game directory's `panorama/` folder: `panorama-screenshot-0001.zip`, `panorama-screenshot-0002.zip` and so on. Existing archives are never overwritten. Entries are `panorama_0.png` through `panorama_5.png` in Minecraft's six-face convention: preview and pick the zip directly on the **Custom** tab; no conversion is needed. This real in-world capture works regardless of the currently selected preset and does not require WATERMeDIA. On the title screen there is no current in-world view to capture, so the shortcut explains that you need to enter a world.

The game briefly renders six views, then writes PNGs on a background thread. The mod stages them in its own temporary directory, waits until all six are written and checks that they are equally sized square PNGs, then creates your zip and removes that temporary directory. Your `screenshots/` folder is not changed or used. A failure or a 60-second timeout shows a notice and leaves no partial zip.

### Building from source

JDK 25 is required. From the repository root:

```powershell
& '.\gradlew.bat' build --console=plain
```

The output is `build/libs/panorama-engine-<version>+26.3.jar`; the current `gradle.properties` version is `1.1.6+26.3`, giving `panorama-engine-1.1.6+26.3.jar`. The bundled 512×512 panorama art makes the jar about 100 MB.

This is a Fabric Loom split-sources project. Client code lives mainly under `src/client/java/panorama/engine/client/`; language files live under `src/main/resources/assets/panorama-engine/lang/`. Built-in presets are discovered from subfolders of `src/main/resources/assets/panorama-engine/textures/panorama/vanilla/` and `special/` (lowercase folder names, valid resource paths): the folder name is the version label, and each folder needs exactly six face images sorted by file name. To add a version, add six faces in that layout and rebuild; no Java change is needed for that discovery.

Compilation references WATERMeDIA's static API. For a local build, place the unmodified official `watermedia-3.0.4.jar` and `watermedia_binaries-3.0.4.jar` in `libs/watermedia/` (the local repository in `build.gradle`). The GitHub Actions `build` workflow instead downloads those two files from the `3.0.4` releases of SrRapero720/watermedia and SrRapero720/watermedia-binaries before building and verifies their pinned SHA-256 checksums; a mismatch stops the build. These binaries are **not committed to this repository**, are not uploaded as Actions artifacts and are not packed into this mod. Players still install the matching video mods separately for playback. After a successful workflow build, only `panorama-engine-1.1.6+26.3.jar` is uploaded as an artifact (no sources jar or compile-time dependencies).

A Minecraft-independent harness checks the auto-switch state machine:

```powershell
javac -encoding UTF-8 -d build/timer-harness src/client/java/panorama/engine/client/AutoSwitchTimer.java tools/AutoSwitchTimerHarness.java
java -Dfile.encoding=UTF-8 -cp build/timer-harness panorama.engine.client.AutoSwitchTimerHarness
```

It drives `AutoSwitchTimer` through a manual clock and checks timing, pause, reset and manual/automatic switching semantics only. It does not replace in-game checks of rendering, mouse feel, videos or resource packs.

Two more pure-Java harnesses cover screenshot archive naming, ZIP entry order and no-overwrite writes (`PanoramaScreenshotArchive` + `tools/PanoramaScreenshotHarness.java`), and the shared WATERMeDIA GL task pump (`VideoRenderPump` + `tools/VideoRenderPumpHarness.java`). Compile each with `javac -encoding UTF-8 -d build/<harness> <its sources>` and run the matching class from `panorama.engine.client`. These checks do not cover real in-world frame rendering or the WATERMeDIA player; those need in-game verification.

### Notes, limitations and licence

- Built-in art is bundled with the mod and comes from the Minecraft, copyright Mojang/Microsoft; it is included to display historical title screens.
- Auto switching counts only on the title screen and chooses among built-in presets only; with no alternative it waits another interval.
- Without compatible WATERMeDIA mods, or while they are not ready, videos cannot play while other panoramas and features keep working. Check **Options → Video & Display** again to refresh the backend state.
- Some of the drag, inertia, blur and auto-switch numeric behaviour has logic-level checks, but visual results and feel still need in-game verification on the target environment.
- Mod code is **MIT** licensed. Source, issues and updates: <https://github.com/EX-ist/panorama-engine>.