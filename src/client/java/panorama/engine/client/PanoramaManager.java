package panorama.engine.client;

import java.io.IOException;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Loads the selected panorama into the slot the title screen renders from. */
public final class PanoramaManager {
	private static final Logger LOGGER = LoggerFactory.getLogger("panorama-engine");
	private static boolean launchResolved;
	private static volatile StaticPanoramaTexture activeStatic;
	private static volatile WaterMediaVideo activeVideo;
	private static boolean effectRefreshScheduled;

	private PanoramaManager() {
	}

	public enum SelectionResult {
		APPLIED,
		FAILED
	}

	public static PanoramaPreset selected() {
		resolveLaunchSelection();

		PanoramaPreset preset = PanoramaPresets.byId(PanoramaEngineConfig.selectedId());
		return preset != null ? preset : PanoramaPresets.current();
	}

	/** Picks the random launch panorama once per game start, when that mode is enabled. */
	private static void resolveLaunchSelection() {
		if (launchResolved) {
			return;
		}

		launchResolved = true;

		if (!PanoramaEngineConfig.enabled() || PanoramaEngineConfig.launchMode() != PanoramaEngineConfig.LaunchMode.RANDOM) {
			return;
		}

		String previous = PanoramaEngineConfig.selectedId();
		PanoramaPreset random = PanoramaPresets.randomOther(previous);

		if (random != null && !random.id().equals(previous)) {
			PanoramaEngineConfig.setSelectedId(random.id());
			LOGGER.info("Random launch panorama: {} -> {}", previous, random.id());
		}
	}

	/** Registers the still image or video selected at launch, after the initial resource reload. */
	public static void applyOnStartup(TextureManager textureManager) {
		if (!PanoramaEngineConfig.enabled()) {
			return;
		}

		PanoramaPreset preset = selected();

		if (!preset.isStatic() && !preset.isVideo()) {
			return;
		}

		try {
			if (preset.isVideo()) {
				if (!WaterMediaSupport.available()) {
					LOGGER.info("Saved panorama video {} is waiting for optional WATERMeDIA; showing the normal background", preset.id());
					if (WaterMediaSupport.installed()) {
						PanoramaNotifications.show(Component.translatable("panorama-engine.video.watermedia_not_ready"));
					}
					return;
				}

				SelectionResult result = activateVideo(textureManager, preset, null);

				if (result == SelectionResult.FAILED) {
					LOGGER.error("Cannot start the panorama video {}", preset.id());
				}
			} else {
				applyStatic(textureManager, preset);
			}
		} catch (RuntimeException exception) {
			LOGGER.error("Cannot load the panorama {} at startup", preset.id(), exception);
		}
	}

	/**
	 * Replaces the texture registered under the vanilla panorama id. CubeMap queries the
	 * texture manager every frame, so this takes effect immediately, including on the title
	 * screen. A still image is registered under its own id and drawn over the title screen.
	 */
	public static void applyTo(TextureManager textureManager) {
		if (!PanoramaEngineConfig.enabled()) {
			restoreVanillaSlot(textureManager);
			releaseStatic(textureManager);
			releaseVideo(textureManager);
			return;
		}

		PanoramaPreset preset = selected();

		if (preset.isVideo()) {
			activateVideo(textureManager, preset, null);
			return;
		}

		releaseVideo(textureManager);

		if (preset.isStatic()) {
			applyStatic(textureManager, preset);
			return;
		}

		if (preset.isCustom()) {
			textureManager.registerAndLoad(PanoramaPresets.VANILLA_TEXTURE, new ZipCubeMapTexture(PanoramaPresets.VANILLA_TEXTURE, preset.archive()));
			releaseStatic(textureManager);
			return;
		}

		if (preset.isFolder()) {
			textureManager.registerAndLoad(PanoramaPresets.VANILLA_TEXTURE, new FolderCubeMapTexture(PanoramaPresets.VANILLA_TEXTURE, preset.directory()));
			releaseStatic(textureManager);
			return;
		}

		if (preset.isResourcePack()) {
			textureManager.registerAndLoad(PanoramaPresets.VANILLA_TEXTURE, new PackCubeMapTexture(PanoramaPresets.VANILLA_TEXTURE, preset.packId()));
			releaseStatic(textureManager);
			return;
		}

		if (PanoramaPresets.VANILLA_TEXTURE.equals(preset.texture())) {
			// The current release is read from the built-in pack, so resource packs cannot replace it.
			textureManager.registerAndLoad(PanoramaPresets.VANILLA_TEXTURE, new VanillaPackCubeMapTexture(PanoramaPresets.VANILLA_TEXTURE));
		} else {
			textureManager.registerAndLoad(PanoramaPresets.VANILLA_TEXTURE, new CubeMapTexture(preset.texture()));
		}

		releaseStatic(textureManager);
	}

	/** Schedules one main-thread re-apply of the current texture so effect settings take effect. */
	public static void scheduleEffectRefresh() {
		if (effectRefreshScheduled) {
			return;
		}

		effectRefreshScheduled = true;
		Minecraft.getInstance().execute(() -> {
			effectRefreshScheduled = false;
			applyEffectSettings();
		});
	}

	/** Rebuilds the active panorama texture with the new effect settings, if it applies. */
	private static void applyEffectSettings() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null || minecraft.getTextureManager() == null) {
			return;
		}

		if (!PanoramaEngineConfig.enabled()) {
			return;
		}

		PanoramaPreset preset = selected();

		// Videos are rendered from WATERMeDIA's own texture and are not processed.
		if (preset.isVideo()) {
			return;
		}

		applyTo(minecraft.getTextureManager());
	}

		private static void applyStatic(TextureManager textureManager, PanoramaPreset preset) {
		// Clear any previously registered cube map so a failed still image falls back to vanilla.
		textureManager.registerAndLoad(PanoramaPresets.VANILLA_TEXTURE, new CubeMapTexture(PanoramaPresets.VANILLA_TEXTURE));
		StaticPanoramaTexture texture = preset.image() != null
				? new StaticPanoramaTexture(preset.texture(), preset.image())
				: new StaticPanoramaTexture(preset.texture(), preset.packId());
		textureManager.registerAndLoad(preset.texture(), texture);

		StaticPanoramaTexture previous = activeStatic;
		activeStatic = texture;

		if (previous != null && !previous.resourceId().equals(texture.resourceId())) {
			textureManager.release(previous.resourceId());
		}
	}

	private static void releaseStatic(TextureManager textureManager) {
		StaticPanoramaTexture current = activeStatic;
		activeStatic = null;

		if (current != null) {
			textureManager.release(current.resourceId());
		}
	}

	private static WaterMediaVideo applyVideo(TextureManager textureManager, PanoramaPreset preset) {
		WaterMediaVideo texture;

		try {
			texture = WaterMediaVideo.open(preset.video(), () -> refreshPicker());
		} catch (IOException | RuntimeException exception) {
			throw new RuntimeException("Cannot open the panorama video " + preset.video(), exception);
		}

		if (texture.hasFailed()) {
			texture.release();
			throw new RuntimeException("WATERMeDIA cannot play " + preset.video() + ": " + texture.failureDetail());
		}

		try {
			// Clear any cube map left from the previous preset; the video is drawn over the screen.
			textureManager.registerAndLoad(PanoramaPresets.VANILLA_TEXTURE, new CubeMapTexture(PanoramaPresets.VANILLA_TEXTURE));
		} catch (RuntimeException exception) {
			texture.release();
			throw exception;
		}

		// Keep any previous still background until the new video actually has a frame.
		WaterMediaVideo previous = activeVideo;
		activeVideo = texture;
		texture.setReadyListener(() -> onVideoFirstFrame(preset, textureManager));
		texture.setFailureListener(() -> onVideoFailure(preset));

		if (previous != null) {
			previous.release();
		}

		return texture;
	}

	private static void onVideoFirstFrame(PanoramaPreset preset, TextureManager textureManager) {
		if (!PanoramaEngineConfig.enabled() || activeVideo == null || !preset.id().equals(PanoramaEngineConfig.selectedId())) {
			return;
		}

		releaseStatic(textureManager);
		refreshPicker();
	}

	private static void onVideoFailure(PanoramaPreset preset) {
		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft == null) {
			return;
		}

		Runnable notify = () -> {
			if (!preset.id().equals(PanoramaEngineConfig.selectedId())) {
				return;
			}

			String detail = "";
			WaterMediaVideo current = activeVideo;
			if (current != null) {
				detail = current.failureDetail();
			}
			PanoramaNotifications.show(Component.translatable("panorama-engine.video.playback_failed", preset.name(), detail));
			refreshPicker();
		};

		if (minecraft.isSameThread()) {
			notify.run();
		} else {
			minecraft.execute(notify);
		}
	}

	private static void releaseVideo(TextureManager textureManager) {
		WaterMediaVideo current = activeVideo;
		activeVideo = null;

		if (current != null) {
			current.release();
		}
	}

	/** Releases the active WATERMeDIA playback resources when the client stops. */
	public static void releaseAll() {
		WaterMediaVideo current = activeVideo;
		activeVideo = null;

		if (current != null) {
			current.release();
		}
	}

	private static void restoreVanillaSlot(TextureManager textureManager) {
		textureManager.registerAndLoad(PanoramaPresets.VANILLA_TEXTURE, new CubeMapTexture(PanoramaPresets.VANILLA_TEXTURE));
	}

	/**
	 * Draws the active video, or failing that the active still image, as a cover-fit
	 * background. Returns false when no usable background is active, so the caller can keep
	 * the vanilla background.
	 */
	public static boolean renderFullscreenBackground(GuiGraphicsExtractor graphics) {
		WaterMediaVideo video = activeVideo;

		if (video != null) {
			// Always pump the GL task executor each frame, even while the background is disabled.
			video.pumpRenderTasks();
		}

		if (!PanoramaEngineConfig.enabled() || !PanoramaEngineConfig.staticBackground()) {
			return false;
		}

		if (video != null && video.drawFullscreen(graphics)) {
			return true;
		}

		StaticPanoramaTexture texture = activeStatic;

		if (texture == null || !texture.isUsable()) {
			return false;
		}

		return drawCover(graphics, texture.resourceId(), texture.width(), texture.height());
	}

	private static boolean drawCover(GuiGraphicsExtractor graphics, Identifier id, int imageWidth, int imageHeight) {
		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();

		if (screenWidth <= 0 || screenHeight <= 0 || imageWidth <= 0 || imageHeight <= 0) {
			return false;
		}

		float scale = Math.max((float) screenWidth / imageWidth, (float) screenHeight / imageHeight);
		int drawWidth = Math.max(1, Math.round(imageWidth * scale));
		int drawHeight = Math.max(1, Math.round(imageHeight * scale));
		int x = (screenWidth - drawWidth) / 2;
		int y = (screenHeight - drawHeight) / 2;
		graphics.blit(id, x, y, x + drawWidth, y + drawHeight, 0.0F, 1.0F, 0.0F, 1.0F);
		return true;
	}

	/**
	 * Validates and applies a panorama, saving it as the selected preset. A video becomes
	 * active once WATERMeDIA has started it; failures leave the previous selection intact.
	 */
	public static SelectionResult requestSelect(PanoramaPreset preset) {
		if (!PanoramaEngineConfig.enabled()) {
			PanoramaEngineConfig.setSelectedId(preset.id());
			return SelectionResult.APPLIED;
		}

		if (preset.isCustom() && !hasValidArchive(preset)) {
			LOGGER.error("Refusing to switch to panorama {}: the archive is missing or does not hold six usable images", preset.id());
			return SelectionResult.FAILED;
		}

		if (preset.isFolder() && !hasValidFolder(preset)) {
			LOGGER.error("Refusing to switch to panorama {}: its six faces are missing, not square, or differently sized", preset.id());
			return SelectionResult.FAILED;
		}

		if (preset.isStatic() && !hasValidImage(preset)) {
			LOGGER.error("Refusing to switch to panorama {}: the still image cannot be read", preset.id());
			return SelectionResult.FAILED;
		}

		if (preset.isResourcePack() && !preset.isStatic() && !hasValidPack(preset)) {
			LOGGER.error("Refusing to switch to panorama {}: the resource pack does not provide six usable faces", preset.id());
			return SelectionResult.FAILED;
		}

		String previous = PanoramaEngineConfig.selectedId();
		PanoramaEngineConfig.setSelectedId(preset.id());

		if (preset.isVideo()) {
			if (WaterMediaSupport.installed() && !WaterMediaSupport.available()) {
				PanoramaEngineConfig.setSelectedId(previous);
				PanoramaNotifications.show(Component.translatable("panorama-engine.video.watermedia_not_ready"));
				return SelectionResult.FAILED;
			}

			if (!WaterMediaSupport.installed()) {
				// Missing prerequisite: keep the saved selection untouched and leave whatever
				// background is currently visible. Avoid re-entering a previous video that
				// would emit the same warning twice.
				PanoramaEngineConfig.setSelectedId(previous);
				PanoramaNotifications.show(Component.translatable("panorama-engine.video.needs_watermedia"));
				return SelectionResult.FAILED;
			}

			TextureManager textureManager = Minecraft.getInstance().getTextureManager();
			SelectionResult result = activateVideo(textureManager, preset, previous);

			if (result == SelectionResult.FAILED) {
				restoreSelection(textureManager, previous);
			}

			return result;
		}

		TextureManager textureManager = Minecraft.getInstance().getTextureManager();

		try {
			applyTo(textureManager);
		} catch (RuntimeException exception) {
			logLoadFailure(preset, exception);
			restoreSelection(textureManager, previous);
			return SelectionResult.FAILED;
		}

		return SelectionResult.APPLIED;
	}

	/** Restores the saved selection and reapplies it after an immediate switch failure. */
	private static void restoreSelection(TextureManager textureManager, String previous) {
		PanoramaEngineConfig.setSelectedId(previous);
		PanoramaPreset restored = PanoramaPresets.byId(previous);

		if (restored != null) {
			try {
				applyTo(textureManager);
			} catch (RuntimeException exception) {
				logLoadFailure(restored, exception);
			}
		}
	}

	private static SelectionResult activateVideo(TextureManager textureManager, PanoramaPreset preset, String previous) {
		if (!WaterMediaSupport.installed()) {
			LOGGER.info("Video panorama {} needs optional WATERMeDIA and WATERMeDIA: Binaries; not playing it", preset.id());
			return SelectionResult.FAILED;
		}

		if (!WaterMediaSupport.available()) {
			LOGGER.info("WATERMeDIA is not ready yet for video panorama {}; retry after initialization", preset.id());
			return SelectionResult.FAILED;
		}

		try {
			applyVideo(textureManager, preset);
			return SelectionResult.APPLIED;
		} catch (RuntimeException exception) {
			LOGGER.warn("Cannot start the WATERMeDIA panorama video {}: {}", preset.id(), exception.getMessage());
			PanoramaNotifications.show(Component.translatable("panorama-engine.video.playback_failed", preset.name(), exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage()));
			return SelectionResult.FAILED;
		}
	}

	private static void refreshPicker() {
		PanoramaSelectScreen.refreshOpenScreen();
	}

	/** Logs a panorama that failed to load, so a bad folder does not break the resource reload. */
	public static void logLoadFailure(PanoramaPreset preset, Throwable throwable) {
		LOGGER.error("Cannot load panorama {}", preset.id(), throwable);
	}

	private static boolean hasValidArchive(PanoramaPreset preset) {
		try {
			TextureContents contents = new ZipCubeMapTexture(PanoramaPresets.VANILLA_TEXTURE, preset.archive()).loadContents(Minecraft.getInstance().getResourceManager());
			contents.close();
			return true;
		} catch (IOException | RuntimeException exception) {
			LOGGER.error("Panorama archive {} is not usable", preset.archive(), exception);
			return false;
		}
	}

	private static boolean hasValidFolder(PanoramaPreset preset) {
		try {
			TextureContents contents = new FolderCubeMapTexture(PanoramaPresets.VANILLA_TEXTURE, preset.directory()).loadContents(Minecraft.getInstance().getResourceManager());
			contents.close();
			return true;
		} catch (IOException | RuntimeException exception) {
			LOGGER.error("Panorama folder {} is not usable", preset.directory(), exception);
			return false;
		}
	}

	private static boolean hasValidImage(PanoramaPreset preset) {
		try {
			StaticPanoramaTexture texture = preset.image() != null
					? new StaticPanoramaTexture(PanoramaPresets.VANILLA_TEXTURE, preset.image())
					: new StaticPanoramaTexture(PanoramaPresets.VANILLA_TEXTURE, preset.packId());
			TextureContents contents = texture.loadContents(Minecraft.getInstance().getResourceManager());
			contents.close();
			return true;
		} catch (IOException | RuntimeException exception) {
			LOGGER.error("Still panorama {} is not usable", preset.id(), exception);
			return false;
		}
	}

	private static boolean hasValidPack(PanoramaPreset preset) {
		try {
			TextureContents contents = new PackCubeMapTexture(PanoramaPresets.VANILLA_TEXTURE, preset.packId()).loadContents(Minecraft.getInstance().getResourceManager());
			contents.close();
			return true;
		} catch (IOException | RuntimeException exception) {
			LOGGER.error("Resource pack {} does not provide a usable panorama", preset.packId(), exception);
			return false;
		}
	}
}
