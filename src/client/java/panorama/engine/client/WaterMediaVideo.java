package panorama.engine.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.mojang.renderpearl.backend.opengl.GlTextureView;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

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
 * WATERMeDIA renders decoded frames to its own OpenGL texture (player.texture()). We wrap that
 * live GL texture name as a RenderPearl GpuTextureView without copying its pixels and draw it
 * through the GUI blit path. The actual GL upload happens on Minecraft's render thread through
 * the per-frame executor that GLEngine expects.
 */
public final class WaterMediaVideo {
	private final Path source;
	private final Minecraft minecraft;
	private final Thread renderThread;
	private final ConcurrentLinkedQueue<Runnable> renderTasks = new ConcurrentLinkedQueue<>();
	private final AtomicBoolean releaseQueued = new AtomicBoolean();
	private GLEngine engine;
	private MediaPlayer player;
	private MRL mrl;
	private volatile boolean closing;
	private volatile String failure;
	private volatile int videoWidth;
	private volatile int videoHeight;
	private GpuTextureView surfaceView;
	private final GpuSampler sampler;
	private long boundHandle;
	private Runnable mrlReady;
	private Runnable onReady;
	private Runnable onFailure;
	private final java.util.concurrent.atomic.AtomicBoolean failureNotified = new AtomicBoolean();
	private int firstFrameWidth = -1;
	private int firstFrameHeight = -1;

	private WaterMediaVideo(Minecraft minecraft, Path source) {
		this.minecraft = minecraft;
		this.source = source.toAbsolutePath().normalize();
		this.renderThread = minecraft.getRunningThread();
		this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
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

		if (onReady != null) {
			video.mrl.subscribe(resolved -> minecraft.execute(() -> video.afterResolved(onReady)));
		}

		return video;
	}

	private void afterResolved(Runnable onReady) {
		if (this.closing) {
			return;
		}
		MRL.Status status = this.mrl.status();

		if (status == MRL.Status.LOADED) {
			try {
				this.startPlayer(onReady);
			} catch (RuntimeException exception) {
				this.fail(exception.getMessage() == null ? exception.toString() : exception.getMessage(), true);
			}
		} else {
			if (status != MRL.Status.FETCHING) {
				this.fail("WATERMeDIA source resolution failed: " + status, true);
			}
		}
	}

	private void startPlayer(Runnable onReady) {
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

	/**
	 * GLEngine requires its executor to run its queued tasks on the render thread. We queue them
	 * here and drain on every client tick from the render thread.
	 */
	private void submitRenderTask(Runnable task) {
		if (this.closing) {
			return;
		}
		this.renderTasks.add(task);
	}

	/** Drains GL tasks queued by WATERMeDIA's GLEngine. Called from the render thread each tick. */
	public void pumpRenderTasks() {
		if (this.closing) {
			return;
		}
		Runnable task;
		int budget = 64;
		while (budget-- > 0 && (task = this.renderTasks.poll()) != null) {
			try {
				task.run();
			} catch (RuntimeException exception) {
				this.fail("WATERMeDIA OpenGL task failed", true);
				PanoramaEngine.LOGGER.error("WATERMeDIA OpenGL task failed", exception);
			}
		}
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

	/** Draws the current WATERMeDIA texture as a cover-fit fullscreen background. */
	public boolean drawFullscreen(GuiGraphicsExtractor graphics) {
		if (this.closing || this.player == null || this.engine == null || this.player.status() == MediaPlayer.Status.ERROR) {
			return false;
		}

		long handle = this.player.texture();
		if (handle == 0L) {
			return false;
		}

		int texWidth = this.player.width();
		int texHeight = this.player.height();
		if (texWidth <= 0 || texHeight <= 0) {
			return false;
		}

		if (this.surfaceView == null || this.boundHandle != handle || this.firstFrameWidth != texWidth || this.firstFrameHeight != texHeight) {
			this.surfaceView = ExternalView.create(handle, texWidth, texHeight);
			this.boundHandle = handle;
			boolean firstFrame = this.firstFrameWidth <= 0 || this.firstFrameHeight <= 0;
			this.firstFrameWidth = texWidth;
			this.firstFrameHeight = texHeight;

			if (firstFrame && this.onReady != null) {
				this.onReady.run();
			}
		}

		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();
		if (screenWidth <= 0 || screenHeight <= 0) {
			return false;
		}

		float scale = Math.max((float) screenWidth / texWidth, (float) screenHeight / texHeight);
		int drawWidth = Math.max(1, Math.round(texWidth * scale));
		int drawHeight = Math.max(1, Math.round(texHeight * scale));
		int x = (screenWidth - drawWidth) / 2;
		int y = (screenHeight - drawHeight) / 2;
		graphics.blit(this.surfaceView, this.sampler, x, y, x + drawWidth, y + drawHeight, 0.0F, 1.0F, 0.0F, 1.0F);
		return true;
	}

	public void release() {
		if (!this.releaseQueued.compareAndSet(false, true)) {
			return;
		}
		this.closing = true;
		this.surfaceView = null;
		MediaPlayer toRelease = this.player;
		this.player = null;
		this.engine = null;
		if (toRelease != null) {
			this.minecraft.execute(() -> {
				try {
					toRelease.release();
				} catch (RuntimeException exception) {
					PanoramaEngine.LOGGER.warn("Could not release the WATERMeDIA player", exception);
				}
			});
		}
		this.renderTasks.clear();
	}

	/**
	 * RenderPearl 26.3 GL backend casts GUI blit texture views to GlTextureView. This thin
	 * subclass exposes WATERMeDIA's own GL texture name without transferring or destroying
	 * ownership; close() is a no-op because the WATERMeDIA player/engine owns the texture.
	 */
	private static final class ExternalView extends GlTextureView {
		private ExternalView(ExternalTexture texture) {
			super(texture, 0, 1, null);
		}

		static GpuTextureView create(long handle, int width, int height) {
			if (handle <= 0L || handle > Integer.MAX_VALUE) {
				throw new IllegalArgumentException("Invalid WATERMeDIA texture handle: " + handle);
			}
			return new ExternalView(new ExternalTexture((int) handle, width, height));
		}

		@Override
		public void close() {
		}
	}

	private static final class ExternalTexture extends GlTexture {
		private ExternalTexture(int glId, int width, int height) {
			super(GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_SRC, "panorama-engine-watermedia",
					GpuFormat.RGBA8_UNORM, width, height, 1, 1, glId, null);
		}

		@Override
		public void close() {
		}
	}
}