package panorama.engine.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.state.gui.PanoramaRenderState;

/**
 * Connects horizontal background drags on every screen to {@link PanoramaInertia}. Input is
 * taken only from an unhandled left click on the current screen, so widgets and list
 * dragging keep priority. The extra yaw is written into the panorama render state after the
 * screen has produced its normal background. No state, no input and no yaw is added.
 */
public final class PanoramaMouseControl {
	/** GUI width that DEGREES_PER_PIXEL was chosen for; positions are scaled to it. */
	private static final float REFERENCE_WIDTH = 480.0F;
	private static final PanoramaInertia INERTIA = new PanoramaInertia();
	/** The screen whose frame is being tracked; cleared as soon as another screen renders. */
	private static Screen trackedScreen;
	private static long lastPointerNanos;
	private static long lastFrameNanos;

	private PanoramaMouseControl() {
	}

	/**
	 * Fabric screen lifecycle hook. It runs for every init (including a reused screen)
	 * because Fabric drops per-screen listeners when that screen is refreshed or closed.
	 */
	public static void onScreenInit(Minecraft client, Screen screen, int width, int height) {
		ScreenEvents.remove(screen).register(PanoramaMouseControl::onScreenRemove);
		ScreenMouseEvents.afterMouseClick(screen).register(PanoramaMouseControl::afterClick);
		ScreenMouseEvents.beforeMouseDrag(screen).register(PanoramaMouseControl::beforeDrag);
		ScreenMouseEvents.beforeMouseRelease(screen).register(PanoramaMouseControl::beforeRelease);
	}

	/** Called at the start of each screen extraction. A new screen starts with a clean gesture. */
	public static void beginFrame(Screen screen) {
		useScreen(screen);
	}

	private static void useScreen(Screen screen) {
		if (screen != trackedScreen) {
			trackedScreen = screen;
			INERTIA.reset();
			lastPointerNanos = 0L;
			lastFrameNanos = 0L;
		}
	}

	private static void onScreenRemove(Screen screen) {
		if (trackedScreen == screen) {
			trackedScreen = null;
			INERTIA.reset();
			lastPointerNanos = 0L;
			lastFrameNanos = 0L;
		}
	}

	private static boolean isCurrentScreen(Screen screen) {
		Minecraft minecraft = Minecraft.getInstance();
		return minecraft != null && minecraft.gui != null && minecraft.gui.screen() == screen;
	}

	private static boolean mouseControlEnabled() {
		return PanoramaEngineConfig.enabled() && PanoramaEngineConfig.mousePanorama();
	}

	private static boolean afterClick(Screen screen, MouseButtonEvent event, boolean consumed) {
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !isCurrentScreen(screen)) {
			return consumed;
		}

		useScreen(screen);

		if (consumed) {
			// The widget owns this press. Drop only a stale pointer gesture, not coasting.
			INERTIA.cancelPointer();
			lastPointerNanos = 0L;
			return true;
		}

		if (mouseControlEnabled()) {
			INERTIA.press(normalizedX(screen, event.x()));
			lastPointerNanos = System.nanoTime();
		}

		return consumed;
	}

	private static void beforeDrag(Screen screen, MouseButtonEvent event, double horizontal, double vertical) {
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !isCurrentScreen(screen) || !mouseControlEnabled()) {
			return;
		}

		useScreen(screen);
		long now = System.nanoTime();
		float seconds = lastPointerNanos == 0L ? 0.0F : (now - lastPointerNanos) / 1_000_000_000.0F;
		lastPointerNanos = now;
		INERTIA.drag(normalizedX(screen, event.x()), seconds);
	}

	private static void beforeRelease(Screen screen, MouseButtonEvent event) {
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || !isCurrentScreen(screen)) {
			return;
		}

		useScreen(screen);
		long now = System.nanoTime();
		float idle = lastPointerNanos == 0L ? 0.0F : (now - lastPointerNanos) / 1_000_000_000.0F;
		lastPointerNanos = 0L;
		INERTIA.release(idle);
	}

	/**
	 * Advances coasting and adds the drag offset to the state created by this screen's own
	 * background extraction. The vanilla spin already in that state is preserved; when no
	 * cube was drawn this frame the state is absent and the gesture is discarded.
	 */
	public static void finishFrame(Screen screen) {
		if (screen != trackedScreen) {
			return;
		}

		if (!PanoramaEngineConfig.enabled() || !PanoramaEngineConfig.mousePanorama()) {
			INERTIA.reset();
			lastFrameNanos = 0L;
			return;
		}

		Minecraft minecraft = Minecraft.getInstance();

		if (!minecraft.isWindowActive()) {
			// The release may have been delivered to another window; do not hold a phantom drag.
			INERTIA.reset();
			lastFrameNanos = 0L;
			return;
		}

		PanoramaRenderState state = minecraft.gameRenderer.gameRenderState().guiRenderState.panoramaRenderState;

		if (state == null) {
			INERTIA.reset();
			lastFrameNanos = 0L;
			return;
		}

		long now = System.nanoTime();

		if (lastFrameNanos != 0L) {
			INERTIA.advance((now - lastFrameNanos) / 1_000_000_000.0F);
		}

		lastFrameNanos = now;
		float offset = INERTIA.offsetDegrees();

		if (offset == 0.0F) {
			return;
		}

		// The game stores the panorama state as negative spin (Panorama.extractRenderState).
		// Subtract the extra angle so a right drag and its coasting speed up the scroll
		// in the same direction as the normal rotation; vanilla's spin is preserved.
		minecraft.gameRenderer.gameRenderState().guiRenderState.panoramaRenderState =
				new PanoramaRenderState(wrapDegrees(state.spin() - offset));
	}

	private static float normalizedX(Screen screen, double x) {
		return (float) x * REFERENCE_WIDTH / Math.max(1, screen.width);
	}

	private static float wrapDegrees(float degrees) {
		float wrapped = degrees % 360.0F;

		if (wrapped >= 180.0F) {
			wrapped -= 360.0F;
		} else if (wrapped < -180.0F) {
			wrapped += 360.0F;
		}

		return wrapped;
	}
}
