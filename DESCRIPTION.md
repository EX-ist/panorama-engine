# Panorama Engine

Panorama Engine is a **Fabric client mod for Minecraft: Java Edition 26.3** that puts the title-screen panorama in your hands. Click the small button with the **vanilla painting item icon** to the left of **Options**, then pick from a built-in gallery of historical and special panoramas, or use your own images and videos.

**Highlights**

- **One click, saved instantly.** Switch the background on the title screen without restarting. Your choice survives resource reloads and the next launch; launch randomisation is optional.
- **A gallery, not a shortlist.** Vanilla releases, the current version, and special panoramas (April Fools' snapshots, Bedrock Edition and more) are bundled. Hover to preview a cached thumbnail.
- **Bring your own.** Drop in a six-face ZIP, a PNG/JPG still, or a video through the file picker or the game's `panorama` folder. ZIPs need six same-sized square faces; uploads never overwrite an existing file.
- **Make the background move the way you want.** Drag horizontally with the left mouse button to spin up the cube; release and its momentum glides to a stop while the original rotation continues. Add a Gaussian blur or pixelation to six-face and still-image backgrounds with a 0–100 strength slider.
- **Let it change by itself.** Optional auto switching moves among built-in panoramas every 1–60 minutes (5 by default), pausing on settings and other screens. Still/image, mouse control, launch mode and auto-switch behaviour can all be changed on the Options tab.
- **Take the whole cube with you.** In vanilla Controls → Miscellaneous, bind **Save current panorama as zip** (unbound by default). It saves the six loaded panorama faces to a sequential archive such as `panorama-screenshot-0001.zip` in `panorama/`, ready to reuse as a custom cube.
- **Play well with resource packs.** Title panoramas supplied by installed packs are also selectable, and disabling the mod returns control to the vanilla flow. The interface speaks English and Simplified Chinese.

**Requirements:** Minecraft 26.3, Java 25, Fabric Loader 0.20.1+, Fabric API and Yet Another Config Lib 3.9.7+. Mod Menu 21.0.2+ is optional for opening the picker from the mod list. Videos are optional and need both **WATERMeDIA** and **WATERMeDIA: Binaries** (3.0.4 or newer, below 3.1); without them the game and other panoramas still work. Nothing on the server needs this mod.

Settings are saved in `config/panorama-engine.json`. The mod is client-side and does not change gameplay, worlds or blocks.

**Source, usage and updates:** <https://github.com/EX-ist/panorama-engine>

MIT licence. Built-in panorama art comes from the Minecraft Wiki and remains the property of Mojang/Microsoft.
