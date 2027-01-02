package panorama.engine.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import panorama.engine.PanoramaEngine;

/**
 * Takes a real six-direction picture of the current world with the shortcut in vanilla Controls.
 *
 * <p>This is not a read of the title-screen cubemap or of the window. Minecraft's public
 * in-world panoramic renderer renders the player's surroundings from one eye position at a
 * square 90-degree field of view, in the six vanilla face directions, without the HUD or hand.
 * It schedules the GPU copies and rewrites PNGs asynchronously; this class waits for the
 * files on client ticks, validates them and only then packages the faces into our zip.</p>
 */
public final class PanoramaScreenshot {
	private static final int FACE_COUNT = 6;
	private static final long TIMEOUT_NANOS = 60_000_000_000L;
	private static KeyMapping captureKey;
	private static Capture pending;

	private PanoramaScreenshot() {
	}

	/** Registers the unbound-by-default key on the vanilla Controls screen (Miscellaneous). */
	public static void initialize() {
		if (captureKey != null) {
			return;
		}
		captureKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.panorama-engine.capture", InputConstants.Type.KEYSYM,
				InputConstants.UNKNOWN.getValue(), KeyMapping.CATEGORY_MISC));
	}

	/** Starts a capture from a key press, or checks a previously started capture's output. */
	public static void onClientTick() {
		KeyMapping key = captureKey;
		if (key == null) {
			return;
		}
		boolean pressed = false;
		while (key.consumeClick()) {
			pressed = true;
		}
		if (pressed && pending != null) {
			notify("panorama-engine.capture.waiting");
		} else if (pressed) {
			begin();
		}
		if (pending != null) {
			poll();
		}
	}

	private static void begin() {
		RenderSystem.assertOnRenderThread();
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft == null) {
			return;
		}
		if (minecraft.level == null || minecraft.player == null || minecraft.gameMode == null
				|| minecraft.player.isDeadOrDying()) {
			notify("panorama-engine.capture.in_world");
			return;
		}
		if (minecraft.screen != null) {
			notify("panorama-engine.capture.close_screen");
			return;
		}
		if (minecraft.getWindow() == null || minecraft.gameRenderer == null) {
			notify("panorama-engine.capture.in_world");
			return;
		}

		Path work = null;
		try {
			work = Files.createTempDirectory("panorama-engine-capture-");
			// Vanilla's in-world panoramic renderer (1.21.1): switches to a square 90-degree
			// panoramic camera, renders this world in all six vanilla directions (no hand/HUD),
			// GPU-copies each view into a screenshot file and restores the camera, window and
			// framebuffer. On this version it also reports the outcome as a chat component:
			// a failure is reported before it would be mistaken for a silently pending capture.
			// It leaves the screenshots to finish asynchronously, so capture lives across ticks.
			Component result = minecraft.grabPanoramixScreenshot(work.toFile(), minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight());

			if (result != null && result.getContents() instanceof TranslatableContents contents && "screenshot.failure".equals(contents.getKey())) {
				deleteTree(work);
				failed(new IOException(result.getString()));
				return;
			}

			if (result != null) {
				PanoramaEngine.LOGGER.info("In-game panorama capture result: {}", result.getString());
			}

			pending = new Capture(work, System.nanoTime() + TIMEOUT_NANOS);
			PanoramaEngine.LOGGER.info("Started in-world panorama capture from {} in {}", minecraft.player.position(), work);
		} catch (IOException | RuntimeException | LinkageError exception) {
			deleteTree(work);
			failed(exception);
		}
	}

	private static void poll() {
		Capture capture = pending;
		if (capture == null) {
			return;
		}
		// Minecraft.grabPanoramixScreenshot writes below <directory>/screenshots; the temporary
		// directory is ours, so the user's screenshots folder is never involved.
		Path shots = capture.directory().resolve("screenshots");
		List<Path> faces = new ArrayList<>(FACE_COUNT);
		for (int index = 0; index < FACE_COUNT; index++) {
			Path shot = shots.resolve(PanoramaScreenshotArchive.entryName(index));
			if (Files.isRegularFile(shot)) {
				faces.add(shot);
			}
		}

		if (faces.size() == FACE_COUNT) {
			try {
				// While the vanilla writer is still on a face, it can appear as a zero-byte
				// or partially flushed file. Treat that as not ready until the same deadline.
				if (faces.stream().anyMatch(path -> {
					try { return Files.size(path) == 0L; } catch (IOException ignored) { return true; }
				})) {
					if (System.nanoTime() < capture.deadlineNanos()) {
						return;
					}
					throw new IOException("Timed out waiting for the six panorama PNGs");
				}
				int side = validateFaces(faces);
				// The archive is final once writeNext returns. Release the in-flight guard
				// first; a later temporary-directory cleanup failure must not make us
				// misreport this completed save as failed.
				Path created = PanoramaScreenshotArchive.writeNext(CustomPanoramas.directory(), faces);
				pending = null;
				deleteTree(capture.directory());
				PanoramaEngine.LOGGER.info("Saved in-world panorama screenshot {} ({}x{} faces, six views)", created, side, side);
				PanoramaManager.refreshPickerAfterFileChange();
				notify("panorama-engine.capture.saved", created.getFileName().toString());
				return;
			} catch (IOException | RuntimeException exception) {
				// A file may still be finishing its asynchronous PNG write. Retry on the
				// next tick until the deadline; leave the directory untouched meanwhile.
				if (System.nanoTime() >= capture.deadlineNanos()) {
					pending = null;
					deleteTree(capture.directory());
					failed(exception);
					return;
				}
				return;
			}
		}

		if (System.nanoTime() >= capture.deadlineNanos()) {
			pending = null;
			deleteTree(capture.directory());
			PanoramaEngine.LOGGER.warn("Timed out waiting for in-world panorama screenshots; only {} of 6 faces arrived in {}", faces.size(), capture.directory());
			notify("panorama-engine.capture.timed_out");
		}
	}

	/** Reads each PNG fully before accepting it as one of the six equal, square views. */
	private static int validateFaces(List<Path> faces) throws IOException {
		int side = 0;
		for (int index = 0; index < faces.size(); index++) {
			Path path = faces.get(index);
			try (InputStream stream = Files.newInputStream(path); NativeImage image = NativeImage.read(stream)) {
				int width = image.getWidth();
				int height = image.getHeight();
				if (width <= 0 || width != height) {
					throw new IOException("Screenshot face " + index + " is not square: " + width + "x" + height);
				}
				if (side == 0) {
					side = width;
				} else if (width != side) {
					throw new IOException("Screenshot face " + index + " is " + width + "px, expected " + side + "px");
				}
			}
		}
		return side;
	}

	private static void failed(Throwable exception) {
		PanoramaEngine.LOGGER.warn("Could not save an in-world panorama screenshot", exception);
		String detail = exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
		notify("panorama-engine.capture.failed", detail);
	}

	private static void notify(String key, Object... arguments) {
		if (arguments.length == 0) {
			PanoramaNotifications.show(Component.translatable(key));
		} else {
			PanoramaNotifications.show(Component.translatable(key, arguments));
		}
	}

	private static void deleteTree(Path directory) {
		if (directory == null) {
			return;
		}
		try (Stream<Path> paths = Files.walk(directory)) {
			paths.sorted(Comparator.reverseOrder()).forEach(path -> {
				try {
					Files.deleteIfExists(path);
				} catch (IOException exception) {
					PanoramaEngine.LOGGER.debug("Could not delete panorama screenshot temporary file {}", path, exception);
				}
			});
		} catch (IOException exception) {
			PanoramaEngine.LOGGER.debug("Could not clean the panorama screenshot temporary directory {}", directory, exception);
		}
	}

	private record Capture(Path directory, long deadlineNanos) {
	}
}