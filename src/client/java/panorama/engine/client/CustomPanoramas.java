package panorama.engine.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;

import panorama.engine.PanoramaEngine;

/**
	 * The panorama folder inside the game directory. Every zip, image, or supported video placed
 * there is offered as a custom panorama; the file name (without its extension) is shown in
 * the selection screen.
 */
public final class CustomPanoramas {
	private static final Path DIRECTORY = FabricLoader.getInstance().getGameDir().resolve("panorama");

	private CustomPanoramas() {
	}

	public static Path directory() {
		ensureDirectory();
		return DIRECTORY;
	}

	public static void ensureDirectory() {
		try {
			Files.createDirectories(DIRECTORY);
		} catch (IOException exception) {
			PanoramaEngine.LOGGER.warn("Could not create the panorama folder {}", DIRECTORY, exception);
		}
	}

	/** Lists every supported file in the panorama folder, sorted by file name. */
	public static List<PanoramaPreset> scan() {
		ensureDirectory();

		if (!Files.isDirectory(DIRECTORY)) {
			return List.of();
		}

		try (Stream<Path> files = Files.list(DIRECTORY)) {
			return files
				.filter(Files::isRegularFile)
				.filter(CustomPanoramas::isSupported)
				.sorted(Comparator.comparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER))
				.map(CustomPanoramas::toPreset)
				.toList();
		} catch (IOException exception) {
			PanoramaEngine.LOGGER.warn("Could not list the panorama folder {}", DIRECTORY, exception);
			return List.of();
		}
	}

	public static PanoramaPreset byId(String id) {
		for (PanoramaPreset preset : scan()) {
			if (preset.id().equals(id)) {
				return preset;
			}
		}

		return null;
	}

	static boolean isSupportedFileName(String fileName) {
		return isSupported(DIRECTORY.resolve(fileName));
	}

	private static boolean isSupported(Path path) {
		String lower = path.getFileName().toString().toLowerCase(Locale.ROOT);
		return lower.endsWith(".zip") || isImage(lower) || isVideo(lower);
	}

	private static boolean isImage(String lower) {
		return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg");
	}

	static boolean isVideoFile(Path path) {
		return path != null && isVideo(path.getFileName().toString().toLowerCase(Locale.ROOT));
	}

	private static boolean isVideo(String lower) {
		return lower.endsWith(".mp4") || lower.endsWith(".m4v") || lower.endsWith(".mov")
			|| lower.endsWith(".mkv") || lower.endsWith(".webm") || lower.endsWith(".avi");
	}

	private static PanoramaPreset toPreset(Path file) {
		String fileName = file.getFileName().toString();
		String lower = fileName.toLowerCase(Locale.ROOT);

		if (lower.endsWith(".zip")) {
			return archivePreset(file, fileName);
		}

		if (isVideo(lower)) {
			return videoPreset(file, fileName);
		}

		int dot = fileName.lastIndexOf('.');
		String label = dot > 0 ? fileName.substring(0, dot) : fileName;
		String safe = PanoramaLibrary.safeToken(label);
		String hash = Integer.toHexString(fileName.hashCode());
		ResourceLocation texture = PanoramaEngine.id("textures/imported/image_" + safe + "_" + hash);
		return PanoramaPreset.image("image:" + fileName, texture, label, file);
	}

	private static PanoramaPreset videoPreset(Path video, String fileName) {
		int dot = fileName.lastIndexOf('.');
		String label = dot > 0 ? fileName.substring(0, dot) : fileName;
		String safe = PanoramaLibrary.safeToken(label);
		String hash = Integer.toHexString(fileName.hashCode());
		ResourceLocation texture = PanoramaEngine.id("textures/imported/video_" + safe + "_" + hash);
		return PanoramaPreset.video("video:" + fileName, texture, label, video);
	}

	private static PanoramaPreset archivePreset(Path archive, String fileName) {
		String label = fileName.substring(0, fileName.length() - 4);
		String safe = label.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
		safe = safe.isEmpty() ? "zip" : safe;
		String hash = Integer.toHexString(fileName.hashCode());
		ResourceLocation texture = PanoramaEngine.id("textures/custom/" + safe + "_" + hash);
		return PanoramaPreset.custom("zip:" + fileName, texture, label, archive);
	}

	/** Copies an uploaded archive, image, or video into the panorama folder, renaming it if taken. */
	public static Path importFile(Path source) throws IOException {
		String sourceName = source.getFileName().toString();

		if (!isSupported(source)) {
			throw new IOException("Unsupported panorama file " + sourceName);
		}

		Path directory = directory();
		String fileName = sourceName;
		String lower = fileName.toLowerCase(Locale.ROOT);
		int dot = lower.lastIndexOf('.');
		String extension = dot > 0 ? fileName.substring(dot) : "";
		String base = dot > 0 ? fileName.substring(0, dot) : fileName;
		Path target = directory.resolve(fileName);

		for (int index = 2; Files.exists(target); index++) {
			target = directory.resolve(base + " (" + index + ")" + extension);
		}

		Files.copy(source, target);
		return target;
	}
}
