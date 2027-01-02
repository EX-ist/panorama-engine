package panorama.engine.client;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads the selected panorama into the slot the title screen renders from.
 *
 * <p>On 1.21.1 the title screen samples six separate textures named
 * {@code textures/gui/title/background/panorama_0.png .. panorama_5.png} and has no
 * reloadable cube-map object. Every cube source (vanilla pack, folder, ZIP, resource pack or
 * a built-in texture key) therefore decodes its six faces through
 * {@link FaceCubeMapTexture} into plain {@link DynamicTexture}s that are registered under
 * those six ids. {@link #ensureFacesApplied()} re-checks the registered textures so a
 * preload or resource reload cannot silently put the vanilla cube back.</p>
 */
public final class PanoramaManager {
	private static final Logger LOGGER = LoggerFactory.getLogger("panorama-engine");
	private static final int FACE_COUNT = PanoramaLibrary.FACE_COUNT;
	private static final ResourceLocation VANILLA_TEXTURE = PanoramaPresets.VANILLA_TEXTURE;
	private static boolean launchResolved;
	/** The six dynamic textures currently registered under the vanilla face ids. */
	private static volatile List<DynamicTexture> activeFaces = List.of();
	/** Cache key of the cube source those six textures were built from; null when none. */
	private static volatile String activeFaceKey;
	/** Cache key of the last cube source that failed to apply; not retried until asked to. */
	private static volatile String failedFaceKey;
	private static volatile StaticPanoramaTexture activeStatic;
	private static volatile WaterMediaVideo activeVideo;
	private static volatile WaterMediaVideo pendingVideo;
	private static volatile PanoramaPreset pendingVideoPreset;
	private static String pendingPreviousId;
	private static long pendingVideoToken;
	private static long videoTokenSequence;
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

	/** The vanilla face id for @param index (0..5), the ids the title-screen cube samples. */
	private static ResourceLocation faceId(int index) {
		return VANILLA_TEXTURE.withSuffix("_" + index + ".png");
	}

	/** The effect settings a face set was baked with; part of every cube cache key. */
	private static String effectKey() {
		int strength = PanoramaEngineConfig.blurStrength();
		return strength + "/" + (strength > 0 ? PanoramaEngineConfig.blurType().id() : "-");
	}

	/**
	 * Identifies the cube source for a preset. Two presets with the same key produce the same
	 * six faces, so the already registered textures can be kept. The optional blur/pixelation
	 * is baked into the faces, so a change of the effect settings produces a new key.
	 */
	private static String faceKey(PanoramaPreset preset) {
		if (preset == null || preset.isStatic() || preset.isVideo()) {
			return "vanilla";
		}

		if (preset.isCustom()) {
			return "archive|" + preset.archive() + "|" + effectKey();
		}

		if (preset.isFolder()) {
			return "folder|" + preset.directory() + "|" + effectKey();
		}

		if (preset.isResourcePack()) {
			return "pack|" + preset.packId() + "|" + effectKey();
		}

		if (VANILLA_TEXTURE.equals(preset.texture())) {
			return "vanilla|" + effectKey();
		}

		return "resource|" + preset.texture() + "|" + effectKey();
	}

	/**
	 * Builds the cube source for a preset: the built-in pack for the current release, a ZIP,
	 * a folder, a resource pack or an ordinary resource location. Still images and videos
	 * always leave the plain vanilla cube behind them.
	 */
	private static FaceCubeMapTexture facesProvider(PanoramaPreset preset) {
		if (preset == null || preset.isStatic() || preset.isVideo()) {
			return VanillaPackCubeMapTexture.plain(VANILLA_TEXTURE);
		}

		if (preset.isCustom()) {
			return new ZipCubeMapTexture(VANILLA_TEXTURE, preset.archive());
		}

		if (preset.isFolder()) {
			return new FolderCubeMapTexture(VANILLA_TEXTURE, preset.directory());
		}

		if (preset.isResourcePack()) {
			return new PackCubeMapTexture(VANILLA_TEXTURE, preset.packId());
		}

		if (VANILLA_TEXTURE.equals(preset.texture())) {
			// The current release is read from the built-in pack, so resource packs cannot replace it.
			return new VanillaPackCubeMapTexture(VANILLA_TEXTURE);
		}

		return new ResourceManagerCubeMapTexture(VANILLA_TEXTURE, preset.texture());
	}

	/**
	 * Replaces the six textures registered under the vanilla face ids. All faces are decoded
	 * and uploaded before any registration happens, so a bad source never disturbs the cube
	 * that is currently visible. The texture manager closes the textures it replaces.
	 */
	private static void applyFaces(String key, FaceCubeMapTexture provider) {
		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft == null || minecraft.getTextureManager() == null) {
			throw new IllegalStateException("The texture manager is not available yet");
		}

		TextureManager textureManager = minecraft.getTextureManager();

		// Already applied: the same six face textures are still registered.
		if (key.equals(activeFaceKey) && activeFaces.size() == FACE_COUNT && facesStillRegistered(textureManager, activeFaces)) {
			failedFaceKey = null;
			return;
		}

		ResourceManager resourceManager = minecraft.getResourceManager();
		List<NativeImage> images;

		try {
			images = provider.decodeFaces(resourceManager);
		} catch (IOException exception) {
			throw new RuntimeException("Cannot decode the panorama cube faces from " + provider.sourceDescription(), exception);
		}

		List<DynamicTexture> created = new ArrayList<>(FACE_COUNT);
		int registered = 0;

		try {
			for (NativeImage image : images) {
				// DynamicTexture owns its NativeImage from now on.
				created.add(new DynamicTexture(image));
			}

			for (DynamicTexture texture : created) {
				textureManager.register(faceId(registered), texture);
				registered++;
			}
		} catch (RuntimeException | Error failure) {
			// Images not yet adopted by a texture are still ours to close.
			for (int index = created.size(); index < images.size(); index++) {
				try {
					images.get(index).close();
				} catch (RuntimeException ignored) {
				}
			}

			// Unregistered textures are closed directly; registered ones are removed from
			// the texture manager so it also closes and releases their GL texture.
			for (int index = created.size() - 1; index >= 0; index--) {
				try {
					if (index < registered) {
						textureManager.release(faceId(index));
					} else {
						created.get(index).close();
					}
				} catch (RuntimeException ignored) {
				}
			}

			throw failure;
		}

		activeFaces = List.copyOf(created);
		activeFaceKey = key;
		failedFaceKey = null;
	}

	/**
	 * Makes sure the configured cube source is the one registered under the six vanilla face
	 * ids. Called at the start of every panorama draw; it is a cheap identity check once the
	 * right textures are in place, and it does nothing for still images and videos.
	 */
	public static void ensureFacesApplied() {
		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft == null || minecraft.getTextureManager() == null || minecraft.getResourceManager() == null) {
			return;
		}

		PanoramaPreset preset = null;
		String key;

		if (PanoramaEngineConfig.enabled()) {
			try {
				preset = selected();
			} catch (RuntimeException exception) {
				LOGGER.warn("Could not resolve the selected panorama", exception);
				return;
			}

			if (preset.isStatic() || preset.isVideo()) {
				// Those presets apply the vanilla cube behind themselves when they are activated.
				return;
			}

			key = faceKey(preset);
		} else {
			// The feature was switched off: put the built-in cube back.
			key = "vanilla";
		}

		TextureManager textureManager = minecraft.getTextureManager();
		List<DynamicTexture> faces = activeFaces;

		if (key.equals(activeFaceKey) && faces.size() == FACE_COUNT && facesStillRegistered(textureManager, faces)) {
			return;
		}

		if (key.equals(failedFaceKey)) {
			return;
		}

		try {
			applyFaces(key, preset != null ? facesProvider(preset) : VanillaPackCubeMapTexture.plain(VANILLA_TEXTURE));
		} catch (RuntimeException | LinkageError exception) {
			// Do not retry (and log) on every frame; an explicit re-apply clears this marker.
			failedFaceKey = key;
			LOGGER.warn("Cannot apply the panorama cube faces for {}; keeping the normal background",
					preset != null ? preset.id() : "the vanilla cube", exception);
		}
	}

	private static boolean facesStillRegistered(TextureManager textureManager, List<DynamicTexture> faces) {
		for (int index = 0; index < FACE_COUNT; index++) {
			if (textureManager.getTexture(faceId(index), null) != faces.get(index)) {
				return false;
			}
		}

		return true;
	}

	/** Registers the still image or video selected at launch, after the initial resource reload. */
	public static void applyOnStartup(TextureManager textureManager) {
		if (!PanoramaEngineConfig.enabled()) {
			return;
		}

		PanoramaPreset preset = selected();
		failedFaceKey = null;

		try {
			if (preset.isVideo()) {
				if (!WaterMediaSupport.available()) {
					LOGGER.info("Saved panorama video {} is waiting for optional WATERMeDIA; showing the normal background", preset.id());
					if (WaterMediaSupport.installed()) {
						PanoramaNotifications.show(Component.translatable("panorama-engine.video.watermedia_not_ready"));
					}
					return;
				}

				SelectionResult result = activateVideo(textureManager, preset, preset.id());

				if (result == SelectionResult.FAILED) {
					LOGGER.error("Cannot start the panorama video {}", preset.id());
				}
			} else if (preset.isStatic()) {
				applyStatic(textureManager, preset);
			} else {
				applyFaces(faceKey(preset), facesProvider(preset));
			}
		} catch (RuntimeException exception) {
			LOGGER.error("Cannot load the panorama {} at startup", preset.id(), exception);
		}
	}

	/**
	 * Applies the current configuration. Cube presets register six face textures under the
	 * vanilla face ids; a still image is registered under its own id and drawn over the title
	 * screen. A video becomes pending until its first frame is ready.
	 */
	public static void applyTo(TextureManager textureManager) {
		failedFaceKey = null;

		if (!PanoramaEngineConfig.enabled()) {
			restoreVanillaSlot(textureManager);
			releaseStatic(textureManager);
			releaseVideo(textureManager);
			return;
		}

		PanoramaPreset preset = selected();

		if (preset.isVideo()) {
			activateVideo(textureManager, preset, PanoramaEngineConfig.selectedId());
			return;
		}

		releaseVideo(textureManager);

		if (preset.isStatic()) {
			applyStatic(textureManager, preset);
			return;
		}

		applyFaces(faceKey(preset), facesProvider(preset));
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

		try {
			applyTo(minecraft.getTextureManager());
		} catch (RuntimeException exception) {
			logLoadFailure(preset, exception);
		}
	}

	private static void applyStatic(TextureManager textureManager, PanoramaPreset preset) {
		// Clear any previously registered cube faces so a failed still image falls back to vanilla.
		try {
			applyFaces("vanilla", VanillaPackCubeMapTexture.plain(VANILLA_TEXTURE));
		} catch (RuntimeException exception) {
			LOGGER.warn("Could not restore the vanilla cube faces behind the still panorama", exception);
		}

		StaticPanoramaTexture texture;

		try {
			texture = preset.image() != null
					? StaticPanoramaTexture.load(preset.texture(), preset.image())
					: StaticPanoramaTexture.load(preset.texture(), preset.packId());
		} catch (IOException exception) {
			throw new RuntimeException("Cannot load still panorama " + preset.id(), exception);
		}

		textureManager.register(preset.texture(), texture);

		StaticPanoramaTexture previous = activeStatic;
		activeStatic = texture;

		if (previous != null && !previous.resourceId().equals(texture.resourceId())) {
			textureManager.release(previous.resourceId());
		}
	}

	private static void releaseStatic(TextureManager textureManager) {
		StaticPanoramaTexture current = activeStatic;
		activeStatic = null;

		if (current != null && textureManager != null) {
			textureManager.release(current.resourceId());
		}
	}

	/** Starts a video as pending. The visible video/static image stays until its first frame. */
	private static WaterMediaVideo applyVideo(TextureManager textureManager, PanoramaPreset preset, String fallbackId) {
		WaterMediaVideo texture;

		try {
			texture = WaterMediaVideo.open(preset.video(), null);
		} catch (IOException | RuntimeException exception) {
			throw new RuntimeException("Cannot open the panorama video " + preset.video(), exception);
		}

		if (texture.hasFailed()) {
			texture.release();
			throw new RuntimeException("WATERMeDIA cannot play " + preset.video() + ": " + texture.failureDetail());
		}

		// A newer selection supersedes any previous pending video, but never the visible one.
		WaterMediaVideo oldPending = pendingVideo;
		String keepFallback = pendingVideo != null ? pendingPreviousId : fallbackId;
		if (oldPending != null) {
			oldPending.release();
		}

		long token = ++videoTokenSequence;
		pendingVideo = texture;
		pendingVideoPreset = preset;
		pendingPreviousId = keepFallback;
		pendingVideoToken = token;
		// Promotion is polled once per client tick after drawing checks. No render-thread
		// callback into the manager is needed, and a stale callback can never promote it.
		texture.setFailureListener(() -> schedulePendingVideoFailure(token));
		LOGGER.info("Video panorama {} is loading; keeping the previous background visible until it can draw", preset.id());
		return texture;
	}

	/**
	 * Called once per client tick on the render thread. Drains WATERMeDIA's shared GL queue
	 * and promotes a pending video only after it can actually draw a texture. The old video
	 * is not released before that point, so a failure or slow load cannot expose the vanilla
	 * cube or clear the newer player's state.
	 */
	public static void tickVideo() {
		// Pure-Java pump first: with WATERMeDIA absent, do not resolve WaterMediaVideo or
		// its optional field/lambda signatures (the static initializer would fail to link).
		VideoRenderPump.drainShared(exception -> LOGGER.error("WATERMeDIA OpenGL task failed", exception));
		WaterMediaVideo candidate = pendingVideo;

		if (candidate != null) {
			try {
				if (candidate.pollReady()) {
					onPendingVideoReady(pendingVideoToken);
				}
			} catch (RuntimeException exception) {
				LOGGER.warn("Could not inspect the pending WATERMeDIA video panorama", exception);
				failPendingVideo(pendingVideoToken);
			}
		}
	}

	/** Promotes a pending video to active; does nothing for superseded tokens. */
	private static void onPendingVideoReady(long token) {
		WaterMediaVideo next = pendingVideo;

		if (token != pendingVideoToken || next == null || next.hasFailed() || !PanoramaEngineConfig.enabled()) {
			return;
		}

		PanoramaPreset preset = pendingVideoPreset;

		if (preset == null || !preset.id().equals(PanoramaEngineConfig.selectedId())
				|| !next.hasDisplayableFrame()) {
			return;
		}

		WaterMediaVideo previous = activeVideo;
		activeVideo = next;
		pendingVideo = null;
		pendingVideoPreset = null;
		pendingPreviousId = null;
		pendingVideoToken = 0L;
		next.setFailureListener(() -> scheduleActiveVideoFailure(preset, next));

		// The video is drawn over the vanilla cube; clear the cube/static remnants now.
		TextureManager textureManager = Minecraft.getInstance().getTextureManager();
		registerVanillaPlaceholder(textureManager);
		releaseStatic(textureManager);

		if (previous != null && previous != next) {
			previous.release();
		}

		LOGGER.info("Video panorama {} is now active", preset.id());
		refreshPicker();
	}

	private static void registerVanillaPlaceholder(TextureManager textureManager) {
		try {
			applyFaces("vanilla", VanillaPackCubeMapTexture.plain(VANILLA_TEXTURE));
		} catch (RuntimeException exception) {
			LOGGER.warn("Could not clear the cube faces behind the video panorama", exception);
		}
	}

	private static void schedulePendingVideoFailure(long token) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null) {
			return;
		}
		Runnable notify = () -> failPendingVideo(token);
		if (minecraft.isSameThread()) {
			notify.run();
		} else {
			minecraft.execute(notify);
		}
	}

	/** Rolls back a failed pending video without restarting or releasing the visible background. */
	private static void failPendingVideo(long token) {
		WaterMediaVideo failed = pendingVideo;

		if (token != pendingVideoToken || failed == null) {
			return;
		}

		PanoramaPreset preset = pendingVideoPreset;
		String fallback = pendingPreviousId != null ? pendingPreviousId : PanoramaPresets.DEFAULT_ID;
		pendingVideo = null;
		pendingVideoPreset = null;
		pendingPreviousId = null;
		pendingVideoToken = 0L;
		failed.release();
		PanoramaEngineConfig.setSelectedId(fallback);

		if (preset != null) {
			LOGGER.warn("Cannot play WATERMeDIA video panorama {}: {}; kept the previous selection", preset.id(), failed.failureDetail());
			PanoramaNotifications.show(Component.translatable("panorama-engine.video.playback_failed", preset.name(), failed.failureDetail()));
		}

		refreshPicker();
	}

	private static void scheduleActiveVideoFailure(PanoramaPreset preset, WaterMediaVideo video) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null) {
			return;
		}
		Runnable notify = () -> {
			if (activeVideo != video) {
				return;
			}
			LOGGER.warn("Active WATERMeDIA video panorama {} failed: {}", preset.id(), video.failureDetail());
			PanoramaNotifications.show(Component.translatable("panorama-engine.video.playback_failed", preset.name(), video.failureDetail()));
			refreshPicker();
		};
		if (minecraft.isSameThread()) {
			notify.run();
		} else {
			minecraft.execute(notify);
		}
	}

	private static void releaseVideo(TextureManager textureManager) {
		WaterMediaVideo pending = pendingVideo;
		pendingVideo = null;
		pendingVideoPreset = null;
		pendingPreviousId = null;
		pendingVideoToken = 0L;
		if (pending != null) {
			pending.release();
		}

		WaterMediaVideo current = activeVideo;
		activeVideo = null;

		if (current != null) {
			current.release();
		}
	}

	/** Releases WATERMeDIA playback resources when the client stops. */
	public static void releaseAll() {
		releaseVideo(null);
		activeFaces = List.of();
		activeFaceKey = null;
		failedFaceKey = null;
		activeStatic = null;
	}

	private static void restoreVanillaSlot(TextureManager textureManager) {
		try {
			applyFaces("vanilla", VanillaPackCubeMapTexture.plain(VANILLA_TEXTURE));
		} catch (RuntimeException exception) {
			LOGGER.warn("Could not restore the vanilla cube faces", exception);
		}
	}

	/** True while the selected background is the six-face cube, not a still image or video. */
	public static boolean isShowingCubeMap() {
		return PanoramaEngineConfig.enabled() && !selected().isStatic() && !selected().isVideo()
				&& activeStatic == null && activeVideo == null;
	}

	/** Rebuilds the open picker after the custom folder gained a new screenshot zip. */
	public static void refreshPickerAfterFileChange() {
		refreshPicker();
	}

	/**
	 * Draws the active video, or failing that the active still image, as a cover-fit
	 * background. Returns false when no usable background is active, so the caller can keep
	 * the vanilla background.
	 */
	public static boolean renderFullscreenBackground(GuiGraphics graphics) {
		// Always pump the shared GL task queue, including while a video is pending or the
		// fullscreen background option is off; WATERMeDIA needs it to upload new frames.
		// Keep this call on the optional-free pump so no-WATERMeDIA launches never load it.
		VideoRenderPump.drainShared(exception -> LOGGER.error("WATERMeDIA OpenGL task failed", exception));
		ensureFacesApplied();
		WaterMediaVideo video = activeVideo;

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

	private static boolean drawCover(GuiGraphics graphics, ResourceLocation id, int imageWidth, int imageHeight) {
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
		// id, x, y, width, height, u, v, uWidth, vHeight, textureWidth, textureHeight.
		graphics.blit(id, x, y, drawWidth, drawHeight, 0.0F, 0.0F, imageWidth, imageHeight, imageWidth, imageHeight);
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
				// The old video/still/cube was never released: only undo the saved choice.
				// Re-applying it here would start a duplicate player or flash the vanilla cube.
				PanoramaEngineConfig.setSelectedId(previous);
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
			applyVideo(textureManager, preset, previous);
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

	private static void closeAll(List<NativeImage> faces) {
		for (NativeImage face : faces) {
			try {
				face.close();
			} catch (RuntimeException ignored) {
			}
		}
	}

	private static boolean hasValidArchive(PanoramaPreset preset) {
		try {
			closeAll(new ZipCubeMapTexture(VANILLA_TEXTURE, preset.archive()).decodeFaces(Minecraft.getInstance().getResourceManager()));
			return true;
		} catch (IOException | RuntimeException exception) {
			LOGGER.error("Panorama archive {} is not usable", preset.archive(), exception);
			return false;
		}
	}

	private static boolean hasValidFolder(PanoramaPreset preset) {
		try {
			closeAll(new FolderCubeMapTexture(VANILLA_TEXTURE, preset.directory()).decodeFaces(Minecraft.getInstance().getResourceManager()));
			return true;
		} catch (IOException | RuntimeException exception) {
			LOGGER.error("Panorama folder {} is not usable", preset.directory(), exception);
			return false;
		}
	}

	private static boolean hasValidImage(PanoramaPreset preset) {
		try {
			StaticPanoramaTexture texture = preset.image() != null
					? StaticPanoramaTexture.load(VANILLA_TEXTURE, preset.image())
					: StaticPanoramaTexture.load(VANILLA_TEXTURE, preset.packId());
			texture.close();
			return true;
		} catch (IOException | RuntimeException exception) {
			LOGGER.error("Still panorama {} is not usable", preset.id(), exception);
			return false;
		}
	}

	private static boolean hasValidPack(PanoramaPreset preset) {
		try {
			closeAll(new PackCubeMapTexture(VANILLA_TEXTURE, preset.packId()).decodeFaces(Minecraft.getInstance().getResourceManager()));
			return true;
		} catch (IOException | RuntimeException exception) {
			LOGGER.error("Resource pack {} does not provide a usable panorama", preset.packId(), exception);
			return false;
		}
	}
}
