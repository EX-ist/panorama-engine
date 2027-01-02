package panorama.engine.client;

import java.util.concurrent.TimeUnit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;

/**
 * One-slot status notice for this mod. While a notice is showing, new text replaces it
 * instead of queueing another toast. It expires on the game's wall clock and can be
 * dismissed early without touching Minecraft's own toasts.
 *
 * <p>On 1.21.1 a {@link Toast} is a self-drawn component that returns {@link Visibility}
 * from {@code render(GuiGraphics, ToastComponent, long)}; the newer manager-driven
 * update/visibility callbacks do not exist. The actual drawing is delegated to a vanilla
 * {@link SystemToast} so the notice has the standard look and timing.</p>
 */
public final class PanoramaNotifications {
	private static final long SHOW_NANOS = TimeUnit.MILLISECONDS.toNanos(4000L);
	private static MessageToast current;
	private static boolean progressShowing;

	private PanoramaNotifications() {
	}

	/** Shows a message, replacing the current mod notice; it disappears after a few seconds. */
	public static void show(Component message) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null || minecraft.getToasts() == null) {
			return;
		}

		MessageToast toast = current;
		if (toast == null || !toast.isActive()) {
			toast = new MessageToast(message);
			current = toast;
			minecraft.getToasts().addToast(toast);
		} else {
			toast.replace(message);
		}
		progressShowing = false;
	}

	/** Shows import progress; a successful import dismisses this early. */
	public static void progress(Component message) {
		show(message);
		progressShowing = true;
	}

	/** Ends the import progress notice if it is still showing. */
	public static void dismissProgress() {
		if (progressShowing && current != null) {
			current.dismiss();
		}
		progressShowing = false;
	}

	private static final class MessageToast implements Toast {
		private final Object token = new Object();
		private SystemToast renderer;
		private long hideAt;
		private boolean dismissed;
		private boolean finished;

		private MessageToast(Component message) {
			this.renderer = createRenderer(message);
			this.hideAt = System.nanoTime() + SHOW_NANOS;
		}

		private static SystemToast createRenderer(Component message) {
			return new SystemToast(new SystemToast.SystemToastId(0x50414E4FL),
					Component.translatable("panorama-engine.screen.title"), message);
		}

		private boolean isActive() {
			return !this.dismissed && !this.finished;
		}

		private void replace(Component message) {
			this.renderer = createRenderer(message);
			this.hideAt = System.nanoTime() + SHOW_NANOS;
		}

		private void dismiss() {
			this.dismissed = true;
		}

		@Override
		public Visibility render(GuiGraphics graphics, ToastComponent toastComponent, long timeSinceLastVisible) {
			if (this.dismissed || System.nanoTime() >= this.hideAt) {
				this.finish();
				return Visibility.HIDE;
			}

			Visibility visibility = this.renderer.render(graphics, toastComponent, timeSinceLastVisible);

			if (visibility == Visibility.HIDE) {
				this.finish();
			}

			return visibility;
		}

		private void finish() {
			this.finished = true;
			if (current == this) {
				current = null;
				progressShowing = false;
			}
		}

		@Override
		public int width() {
			return this.renderer.width();
		}

		@Override
		public int height() {
			return this.renderer.height();
		}

		@Override
		public Object getToken() {
			return this.token;
		}
	}
}
