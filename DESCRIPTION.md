# Panorama Engine

Panorama Engine is a **client-side Fabric mod for Minecraft: Java Edition 26.3** that lets you choose, preview and switch the 3D panorama shown behind the title screen. It can also use your own images and videos as the title-screen background, and capture the world around you into a six-face panorama archive.

**What it does**

- **Switch panoramas from the title screen.** A small button with the vanilla painting item icon sits to the left of **Options**; clicking it opens the panorama picker (Mod Menu users can open it from the mod list too). The picker has four tabs: **Vanilla**, **Special**, **Custom** and **Options**.
- **Built-in gallery.** 18 Java Edition panorama folders are bundled (from 1.8 through 1.21.x and snapshot releases 26.1, 26.2, 26.4), and a **Current** preset is read from the game's built-in title-screen pack (26.3). 10 special panoramas are bundled too (April Fools' snapshots, Bedrock Edition, Minecraft Dungeons II and others). Hover a row to see a generated 256×256 preview; click to switch immediately. Your choice is saved and survives resource reloads and restarts.
- **Your own backgrounds.** Use the **Custom** tab's upload button or drop files into the game's `panorama/` folder. Three formats are accepted: a six-face ZIP containing exactly six same-sized square PNG/JPG images, a single PNG/JPG still image shown as a cover-fit background, and a video played through the optional WATERMeDIA backend. Uploads copy the file into `panorama/` and never overwrite an existing file.
- **Resource-pack panoramas.** Title panoramas found in installed resource packs (including packs that are not currently enabled) are listed on the Custom tab and can be previewed and selected like local ones.
- **Background effects.** A 0–100 strength slider applies either a Gaussian blur or pixelation to six-face panoramas and still-image backgrounds when their texture is loaded. Videos and preview thumbnails are not processed.
- **Mouse spin.** On screens showing a six-face panorama, drag horizontally with the left mouse button to spin the cube; releasing lets momentum glide to a stop while vanilla's own rotation continues. Buttons, sliders and lists keep priority.
- **Automatic switching.** When enabled, the panorama can change itself among the built-in presets every 1–60 minutes (default 5). Counting happens only while the title screen is shown; opening settings or other screens pauses the timer and keeps the remaining time. Launch randomisation is optional.
- **In-world panorama screenshot.** In vanilla Controls → Miscellaneous, bind **Save in-world panorama as zip** (unbound by default). In a loaded world, pressing it renders your surroundings in the six 90-degree directions from your current position and writes `panorama-screenshot-NNNN.zip` into `panorama/`, ready to pick as a custom panorama. The capture uses the game's six-view panorama renderer at high resolution, so expect a brief freeze while it renders and writes the six faces; HUD, crosshair and the player's hand are not included. The result can be reused on the Custom tab without conversion.
- **Interface languages.** English and Simplified Chinese.

**Requirements and optional pieces**

- Minecraft: Java Edition **26.3**, Java **25**, Fabric Loader 0.20.1+, Fabric API and Yet Another Config Lib (YACL) 3.9.7+ are required.
- Mod Menu 21.0.2+ is optional and only adds a config button in the mod list.
- Video playback is optional and requires both **WATERMeDIA** and **WATERMeDIA: Binaries** (3.0.4 or newer, below 3.1). Without them the game and all non-video panoramas still work; videos are then listed but cannot play. Recognised extensions do not guarantee every codec works — decoding depends on the installed WATERMeDIA build and your system.
- The mod is client-side only; nothing on the server needs it, and it does not change gameplay, worlds or blocks.

**Configuration and files**

Settings are saved in `config/panorama-engine.json` (nine options: panorama, enabled, launch, autoSwitch, staticBackground, mousePanorama, intervalMinutes, blurStrength, blurType). A configuration from the older `panorama-switcher.json` layout is read and migrated automatically. `config/panorama-engine/thumbnails/` is a regenerable preview cache; `panorama/` holds your own images, archives and videos and is **not** a cache. Built-in panorama art comes from the Minecraft Wiki and remains the property of Mojang/Microsoft.

**Notes and limits**

- Six-face ZIPs are used in the order their images appear sorted by full path; the mod checks that they are six same-sized squares but does not verify artistic orientation or seams.
- Custom files, resource-pack panoramas and videos are shown as-is; correct display depends on file format, face orientation and the optional video backend.
- Mouse inertia, blur/pixelation and auto-switch timers have logic-level checks, but visual quality, gesture feel, videos and resource packs still need in-game verification.
- Source, issues and updates: <https://github.com/EX-ist/panorama-engine>. Mod code is MIT licensed.