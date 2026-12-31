package panorama.engine.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.opengl.GlTextureView;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

import org.watermedia.WaterMedia;
import org.watermedia.api.codecs.CodecsAPI;
import org.watermedia.api.player.GLEngine;
import org.watermedia.api.player.MRL;
import org.watermedia.api.player.MediaPlayer;
import org.watermedia.api.player.PlayerAPI;

import panorama.engine.PanoramaEngine;

/**
 * Optional WATERMeDIA-backed video playback. All org.watermedia references live here; callers
 * enter only after WaterMediaSupport confirms that both WATERMeDIA and Binaries are installed.
 *
 * WATERMeDIA renders decoded frames to its own OpenGL texture (player.texture()). This class
 * wraps that live GL texture name as a GpuTextureView without copying its pixels and draws it
 * through the GUI blit path. The actual GL upload happens on Minecraft's render thread through
 * the executor that GLEngine expects.
 */
public final class WaterMediaVideo {
	private static final Identifier LIVE_TEXTURE = PanoramaEngine.id("textures/video/panorama_live");

	private final Path source;
	private final Minecraft minecraft;
	private final Thread renderThread;
	private final AtomicBoolean releaseQueued = new AtomicBoolean();
	private GLEngine engine;
	private MediaPlayer player;
	private MRL mrl;
	private volatile boolean closing;
	private volatile String failure;
	private volatile int videoWidth;
	private volatile int videoHeight;
	private LiveTexture surface;
	private Runnable mrlReady;
	private Runnable onReady;
	private Runnable onFailure;
	private final AtomicBoolean failureNotified = new AtomicBoolean();
	private int firstFrameWidth = -1;
	private int firstFrameHeight = -1;

	private WaterMediaVideo(Minecraft minecraft, Path source) {
		this.minecraft = minecraft;
		this.source = source.toAbsolutePath().normalize();
		this.renderThread = Thread.currentThread(); // open() is always called on the render thread
	}

	/** WATERMeDIA is usable only when its API and its FFmpeg binaries were loaded. */
	private static boolean runtimeReady() {
		try {
			return WaterMedia.loaded() && CodecsAPI.ffmpegLoaded();
		} catch (Throwable failure) {
			return false;
		}
	}

	/**
	 * Starts a player for the local file. MRL resolution is asynchronous in WATERMeDIA:
	 * the player is created on a later render-thread tick once the MRL is LOADED.
	 */
	public static WaterMediaVideo open(Path source, Runnable onReady) throws IOException {
		if (source == null || !Files.isRegularFile(source)) {
			throw new IOException("The panorama video " + source + " does not exist");
		}
		if (!runtimeReady()) {
			throw new IOException("WATERMeDIA or WATERMeDIA: Binaries is not initialized");
		}

		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft == null) {
			throw new IOException("Minecraft client is not available");
		}

		WaterMediaVideo video = new WaterMediaVideo(minecraft, source);
		video.mrlReady = onReady;
		video.mrl = PlayerAPI.mrl(video.source.toUri());

		if (video.mrl == null) {
			throw new IOException("WATERMeDIA could not resolve the local video");
		}

		// Subscribe even without a ready callback: the source may already be cached as
		// LOADED (a previously played video), and MRL does not replay that state later.
		// The subscription either runs now or when fetching finishes, never both.
		video.mrl.subscribe(resolved -> minecraft.execute(video::afterResolved));

		return video;
	}

	private void afterResolved() {
		if (this.closing || this.player != null) {
			return;
		}
		MRL.Status status = this.mrl.status();

		if (status == MRL.Status.LOADED) {
			try {
				this.startPlayer();
			} catch (RuntimeException exception) {
				this.fail(exception.getMessage() == null ? exception.toString() : exception.getMessage(), true);
			}
		} else if (status != MRL.Status.FETCHING) {
			this.fail("WATERMeDIA source resolution failed: " + status, true);
		}
	}

	private void startPlayer() {
		this.engine = PlayerAPI.glEngine(this.renderThread, this::submitRenderTask);
		if (this.engine == null) {
			throw new IllegalStateException("WATERMeDIA could not create its OpenGL engine");
		}
		this.player = PlayerAPI.player(this.mrl, 0, () -> this.engine, () -> null);
		if (this.player == null) {
			GLEngine orphan = this.engine;
			this.engine = null;
			if (orphan != null) {
				orphan.release();
			}
			throw new IllegalStateException("WATERMeDIA could not create a video player for " + this.source);
		}

		// Keep native resolution: do not call scale(...) or lod(...).
		this.player.repeat(true);
		this.player.onStatus((changedPlayer, oldStatus, newStatus) -> {
			if (newStatus == MediaPlayer.Status.ERROR) {
				this.fail("WATERMeDIA reports a playback error", true);
			}
		});

		if (!this.player.start()) {
			MediaPlayer failedPlayer = this.player;
			this.player = null;
			failedPlayer.release();
			this.engine = null;
			throw new IllegalStateException("WATERMeDIA refused to start video playback");
		}

		PanoramaEngine.LOGGER.info("WATERMeDIA accepted panorama video {} (native resolution; initializing); hardware decoding is used when supported", this.source);
	}

	/** Queues a task from WATERMeDIA's GLEngine; the mod's pure-Java pump drains it. */
	private void submitRenderTask(Runnable task) {
		VideoRenderPump.enqueue(task);
	}

	private void fail(String message, boolean notify) {
		this.failure = message == null || message.isEmpty() ? "WATERMeDIA playback failed" : message;
		PanoramaEngine.LOGGER.warn("WATERMeDIA panorama video {} failed: {}", this.source, this.failure);
		if (notify) {
			Runnable callback = this.onFailure;
			if (callback != null && this.failureNotified.compareAndSet(false, true)) {
				callback.run();
			}
		}
	}

	public boolean hasFailed() {
		return this.failure != null && !this.failure.isEmpty();
	}

	public void setFailureListener(Runnable callback) {
		this.onFailure = callback;
		if (callback != null && this.hasFailed() && this.failureNotified.compareAndSet(false, true)) {
			callback.run();
		}
	}

	/** Called once when WATERMeDIA publishes its first frame dimensions. */
	public void setReadyListener(Runnable callback) {
		this.onReady = callback;
	}

	public String failureDetail() {
		return this.failure == null ? "" : this.failure;
	}

	/** True once WATERMeDIA has published a usable texture for this video. */
	public boolean hasDisplayableFrame() {
		return !this.closing && this.player != null && this.engine != null
				&& this.player.status() != MediaPlayer.Status.ERROR
				&& this.player.texture() != 0L && this.player.width() > 0 && this.player.height() > 0;
	}

	/**
	 * Binds the current WATERMeDIA texture without drawing it. A player that has just
	 * published its first usable texture is promoted and its ready callback runs once.
	 */
	public boolean pollReady() {
		if (!this.hasDisplayableFrame()) {
			return false;
		}
		this.prepareSurface(this.player.texture(), this.player.width(), this.player.height());
		return true;
	}

	private void prepareSurface(long handle, int texWidth, int texHeight) {
		if (this.surface == null) {
			this.surface = LiveTexture.create(this.minecraft);
		}
		if (this.surface.bind(handle, texWidth, texHeight)) {
			boolean firstFrame = this.firstFrameWidth <= 0 || this.firstFrameHeight <= 0;
			this.firstFrameWidth = texWidth;
			this.firstFrameHeight = texHeight;
			if (firstFrame && this.onReady != null) {
				this.onReady.run();
			}
		}
	}

	/** Draws the current WATERMeDIA texture as a cover-fit fullscreen background. */
	public boolean drawFullscreen(GuiGraphics graphics) {
		if (!this.hasDisplayableFrame() || this.surface == null || !this.surface.hasView()) {
			return false;
		}

		int texWidth = this.player.width();
		int texHeight = this.player.height();

		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();
		if (screenWidth <= 0 || screenHeight <= 0 || texWidth <= 0 || texHeight <= 0) {
			return false;
		}

		float scale = Math.max((float) screenWidth / texWidth, (float) screenHeight / texHeight);
		int drawWidth = Math.max(1, Math.round(texWidth * scale));
		int drawHeight = Math.max(1, Math.round(texHeight * scale));
		int x = (screenWidth - drawWidth) / 2;
		int y = (screenHeight - drawHeight) / 2;
		graphics.blit(LIVE_TEXTURE, x, y, x + drawWidth, y + drawHeight, 0.0F, 1.0F, 0.0F, 1.0F);
		return true;
	}

	public void release() {
		if (!this.releaseQueued.compareAndSet(false, true)) {
			return;
		}
		this.closing = true;
		if (this.surface != null) {
			this.surface.detach();
		}
		MediaPlayer toRelease = this.player;
		this.player = null;
		this.engine = null;
		this.onReady = null;
		this.onFailure = null;
		if (toRelease != null) {
			// WATERMeDIA's player releases its GL engine on the calling thread's executor.
			// Always release on the client render thread and keep pumping our GL task queue
			// while the asynchronous native teardown finishes.
			this.minecraft.execute(() -> {
				try {
					toRelease.release();
				} catch (RuntimeException exception) {
					PanoramaEngine.LOGGER.warn("Could not release the WATERMeDIA player", exception);
				}
			});
		}
	}

	/**
	 * Wraps a live GL texture name as an AbstractTexture so GuiGraphics.blit(Identifier, ...)
	 * can sample it. The texture is owned by WATERMeDIA; close() is a no-op here.
	 */
	private static final class LiveTexture extends AbstractTexture {
		private final Minecraft minecraft;
		private long handle = -1L;
		private int width;
		private int height;

		private LiveTexture(Minecraft minecraft) {
			this.minecraft = minecraft;
			this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		}

		static LiveTexture create(Minecraft minecraft) {
			LiveTexture texture = new LiveTexture(minecraft);
			minecraft.getTextureManager().register(LIVE_TEXTURE, texture);
			return texture;
		}

		boolean bind(long glHandle, int texWidth, int texHeight) {
			if (glHandle <= 0L || glHandle > Integer.MAX_VALUE) {
				throw new IllegalArgumentException("Invalid WATERMeDIA texture handle: " + glHandle);
			}
			if (this.handle == glHandle && this.width == texWidth && this.height == texHeight) {
				return false;
			}
			this.handle = glHandle;
			this.width = texWidth;
			this.height = texHeight;
			this.texture = new ExternalTexture((int) glHandle, texWidth, texHeight);
			this.textureView = new ExternalView((ExternalTexture) this.texture);
			return true;
		}

		boolean hasView() {
			return this.textureView != null;
		}

		void detach() {
			this.textureView = null;
			this.texture = null;
			this.handle = -1L;
		}
	}

	private static final class ExternalView extends GlTextureView {
		private ExternalView(ExternalTexture texture) {
			super(texture, 0, 1);
		}

		@Override
		public void close() {
		}
	}

	private static final class ExternalTexture extends GlTexture {
		private ExternalTexture(int glId, int width, int height) {
			super(glId, "panorama-engine-watermedia", TextureFormat.RGBA8, width, height, 1, 1, 0);
		}

		@Override
		public void close() {
		}
	}
}
