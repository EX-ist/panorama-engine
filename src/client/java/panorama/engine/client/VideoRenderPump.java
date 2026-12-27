package panorama.engine.client;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

/**
 * Render-thread task queue shared by every WATERMeDIA OpenGL engine we create. This class
 * deliberately references only JDK types so the client can drain it while the optional
 * WATERMeDIA mods are not installed and their classes cannot be loaded.
 *
 * <p>WATERMeDIA keys its GLEngine hub by render thread and keeps the first engine's
 * executor for the lifetime of that hub. Giving each video its own executor and dropping
 * its tasks on release therefore also stops the next video from uploading frames. The
 * queue is intentionally owned by the mod, not by a single video.</p>
 */
final class VideoRenderPump {
	/** Only the vanilla client thread submits and drains, except WATERMeDIA executor calls. */
	private static final VideoRenderPump SHARED = new VideoRenderPump();
	private static final int FRAME_BUDGET = 64;
	private final Queue<Runnable> tasks = new ConcurrentLinkedQueue<>();

	/** Submits work for any engine; callers do not own or clear this queue. */
	static void enqueue(Runnable task) {
		SHARED.submit(task);
	}

	/** Runs at most 64 shared tasks every client tick or rendered frame. */
	static int drainShared(Consumer<RuntimeException> onFailure) {
		return SHARED.drain(FRAME_BUDGET, onFailure);
	}

	void submit(Runnable task) {
		if (task != null) {
			tasks.add(task);
		}
	}

	/** Runs at most {@code budget} tasks; a failing task does not stop the others. */
	int drain(int budget, Consumer<RuntimeException> onFailure) {
		int ran = 0;
		Runnable task;

		while (ran < budget && (task = tasks.poll()) != null) {
			ran++;

			try {
				task.run();
			} catch (RuntimeException exception) {
				if (onFailure != null) {
					onFailure.accept(exception);
				}
			}
		}

		return ran;
	}

	int pending() {
		return tasks.size();
	}
}