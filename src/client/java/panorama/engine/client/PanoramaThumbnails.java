package panorama.engine.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.mojang.blaze3d.platform.NativeImage;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import panorama.engine.PanoramaEngine;

/** Resolves the preview texture for a preset: face _1 of its panorama. */
public final class PanoramaThumbnails {
	private static final int THUMBNAIL_SIZE = 256;
	private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

	private PanoramaThumbnails() {
	}

	/** The cached preview for any preset, or {@code null} when it cannot be produced. */
	public static Path pathFor(PanoramaPreset preset) {
		if (preset.isVideo()) {
			return videoPath(preset);
		}

		if (preset.isStatic()) {
			return stillPath(preset);
		}

		if (preset.isResourcePack()) {
			return packPath(preset);
		}

		if (preset.isCustom()) {
			return customPath(preset);
		}

		if (preset.isFolder()) {
			return folderPath(preset);
		}

		return builtinPath(preset);
	}

	/**
	 * Extracts face _1 of the vanilla panorama into the config cache and returns it, or null
	 * when the face is missing. Rendering the cached file through YACL's Path-based dynamic
	 * texture avoids relying on the texture manager's lazy Identifier loading.
	 */
	public static Path builtinPath(PanoramaPreset preset) {
		if (preset.isCustom() || preset.isFolder() || preset.isStatic() || preset.isResourcePack()) {
			return null;
		}

		try {
			Path directory = thumbnailDirectory();
			Path target = directory.resolve("builtin_" + PanoramaLibrary.safeToken(preset.id()) + "_" + cacheTag() + "_1.png");

			if (Files.isRegularFile(target) && Files.size(target) > 0L) {
				return target;
			}

			Path temporary = directory.resolve(target.getFileName() + ".tmp");

			try {
				try (NativeImage face = VanillaPanorama.readFace(Minecraft.getInstance().getResourceManager(), 1)) {
					writeThumbnail(face, temporary);
				}

				Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException | RuntimeException exception) {
				Files.deleteIfExists(temporary);
				PanoramaEngine.LOGGER.warn("Could not produce the built-in thumbnail for {}", preset.id(), exception);
				return null;
			}

			return Files.isRegularFile(target) ? target : null;
		} catch (IOException | RuntimeException exception) {
			PanoramaEngine.LOGGER.warn("Could not create a thumbnail for {}", preset.id(), exception);
			return null;
		}
	}

	/**
	 * Extracts face _1 of a version folder into the config cache and returns it, or null when
	 * the folder cannot provide a usable second face.
	 */
	public static Path folderPath(PanoramaPreset preset) {
		Path directory = preset.directory();

		if (directory == null) {
			return null;
		}

		try {
			Path source = PanoramaLibrary.faceFiles(directory).get(1);
			Path target = thumbnailDirectory().resolve("folder_" + PanoramaLibrary.safeToken(preset.id()) + "_" + cacheTag() + ".png");

			if (Files.isRegularFile(target)
					&& Files.getLastModifiedTime(target).compareTo(Files.getLastModifiedTime(source)) >= 0) {
				return target;
			}

			Path temporary = target.resolveSibling(target.getFileName() + ".tmp");

			try {
				try (InputStream stream = Files.newInputStream(source)) {
					writeThumbnail(stream, temporary);
				}

				Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException | RuntimeException exception) {
				Files.deleteIfExists(temporary);
				throw exception;
			}

			return Files.isRegularFile(target) ? target : null;
		} catch (IOException | RuntimeException exception) {
			PanoramaEngine.LOGGER.warn("Could not create a thumbnail for the folder {}", directory, exception);
			return null;
		}
	}

	/**
	 * Extracts face _1 of a custom archive into the config cache and returns it, or null when
	 * the archive cannot provide a usable second face.
	 */
	public static Path customPath(PanoramaPreset preset) {
		Path archive = preset.archive();

		if (archive == null || !Files.isRegularFile(archive)) {
			return null;
		}

		try {
			Path directory = thumbnailDirectory();
			Path target = directory.resolve(customCacheName(archive));

			if (Files.isRegularFile(target)
					&& Files.getLastModifiedTime(target).compareTo(Files.getLastModifiedTime(archive)) >= 0
					&& isPng(target)) {
				return target;
			}

			try (ZipFile zip = new ZipFile(archive.toFile())) {
				List<ZipEntry> entries = ZipCubeMapTexture.imageEntries(zip, archive);

				try (InputStream stream = zip.getInputStream(entries.get(1))) {
					writeThumbnailFile(stream, target);
				}
			}

			return target;
		} catch (IOException | RuntimeException exception) {
			PanoramaEngine.LOGGER.warn("Could not create a thumbnail for {}", archive, exception);
			return null;
		}
	}

	/** Writes the thumbnail for a still image preset, keeping the source aspect ratio. */
	public static Path stillPath(PanoramaPreset preset) {
		try {
			Path target = thumbnailDirectory().resolve("still_" + PanoramaLibrary.safeToken(preset.id()) + "_" + cacheTag() + ".png");

			if (preset.image() != null) {
				Path source = preset.image();

				if (source == null || !Files.isRegularFile(source)) {
					return null;
				}

				if (Files.isRegularFile(target)
						&& Files.getLastModifiedTime(target).compareTo(Files.getLastModifiedTime(source)) >= 0) {
					return target;
				}

				try (InputStream stream = Files.newInputStream(source)) {
					writeThumbnailFile(stream, target);
				}
			} else {
				if (Files.isRegularFile(target) && Files.size(target) > 0L) {
					return target;
				}

				try (InputStream stream = ResourcePackPanoramas.openStatic(preset.packId())) {
					writeThumbnailFile(stream, target);
				}
			}

			return Files.isRegularFile(target) ? target : null;
		} catch (IOException | RuntimeException exception) {
			PanoramaEngine.LOGGER.warn("Could not create a thumbnail for {}", preset.id(), exception);
			return null;
		}
	}

	/** Decodes the first video frame into the config cache, keyed by modification time. */
	public static Path videoPath(PanoramaPreset preset) {
		Path source = preset.video();

		if (source == null) {
			return null;
		}

		if (!WaterMediaSupport.installed()) {
			return null;
		}

		Path playback = source;

		try {
			Path directory = thumbnailDirectory();
			Path target = directory.resolve("video3_" + PanoramaLibrary.safeToken(preset.id()) + "_" + cacheTag()
					+ "_" + Files.getLastModifiedTime(playback).toMillis() + ".png");

			if (Files.isRegularFile(target) && Files.size(target) > 0L && isPng(target)) {
				return target;
			}

			Path temporary = target.resolveSibling(target.getFileName() + ".tmp");

			try {
				try (NativeImage frame = VideoFrames.firstFrame(playback, THUMBNAIL_SIZE, THUMBNAIL_SIZE)) {
					writeThumbnail(frame, temporary);
				}

				Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException | RuntimeException exception) {
				Files.deleteIfExists(temporary);
				throw exception;
			}

			return Files.isRegularFile(target) ? target : null;
		} catch (IOException | RuntimeException exception) {
			PanoramaEngine.LOGGER.warn("Could not create a thumbnail for the video {}", source, exception);
			return null;
		}
	}

	/** Extracts face _1 from a resource pack panorama into the config cache. */
	public static Path packPath(PanoramaPreset preset) {
		try {
			Path target = thumbnailDirectory().resolve("pack_" + PanoramaLibrary.safeToken(preset.id()) + "_" + cacheTag() + "_1.png");

			if (Files.isRegularFile(target) && Files.size(target) > 0L) {
				return target;
			}

			try (InputStream stream = ResourcePackPanoramas.openFace(preset.packId(), 1)) {
				writeThumbnailFile(stream, target);
			}

			return Files.isRegularFile(target) ? target : null;
		} catch (IOException | RuntimeException exception) {
			PanoramaEngine.LOGGER.warn("Could not create a thumbnail for the resource pack {}", preset.packId(), exception);
			return null;
		}
	}

	private static void writeThumbnailFile(InputStream stream, Path target) throws IOException {
		Path temporary = target.resolveSibling(target.getFileName() + ".tmp");

		try {
			writeThumbnail(stream, temporary);
			Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temporary);
		}
	}

	private static void writeThumbnail(InputStream stream, Path target) throws IOException {
		try (NativeImage source = PanoramaImages.read(stream)) {
			writeThumbnail(source, target);
		}
	}

	private static void writeThumbnail(NativeImage source, Path target) throws IOException {
		int width = source.getWidth();
		int height = source.getHeight();

		if (width <= 0 || height <= 0) {
			throw new IOException("The panorama face is empty");
		}

		if (width == THUMBNAIL_SIZE && height == THUMBNAIL_SIZE) {
			source.writeToFile(target);
			return;
		}

		try (NativeImage scaled = new NativeImage(source.format(), THUMBNAIL_SIZE, THUMBNAIL_SIZE, false)) {
			source.resizeSubRectTo(0, 0, width, height, scaled);
			scaled.writeToFile(target);
		}
	}

	private static boolean isPng(Path path) {
		try (InputStream stream = Files.newInputStream(path)) {
			return Arrays.equals(stream.readNBytes(PNG_SIGNATURE.length), PNG_SIGNATURE);
		} catch (IOException exception) {
			return false;
		}
	}

	private static Path thumbnailDirectory() throws IOException {
		Path directory = FabricLoader.getInstance().getConfigDir().resolve("panorama-engine/thumbnails");
		Files.createDirectories(directory);
		return directory;
	}

	/** Keeps a cached thumbnail from a previous mod version out of the way after an update. */
	private static String cacheTag() {
		return FabricLoader.getInstance().getModContainer(PanoramaEngine.MOD_ID)
			.map(container -> PanoramaLibrary.safeToken(container.getMetadata().getVersion().getFriendlyString()))
			.orElse("dev");
	}

	private static String customCacheName(Path archive) {
		String fileName = archive.getFileName().toString();
		String safe = fileName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
		return safe + "_" + Integer.toHexString(fileName.hashCode()) + ".png";
	}
}
