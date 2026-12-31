package panorama.engine.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.mojang.blaze3d.platform.NativeImage;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import panorama.engine.PanoramaEngine;

/**
 * Resolves the preview texture for a preset: face _1 of its panorama (or the only image for
 * stills / the first frame for videos). All sources share one cache routine that compares the
 * source modification time, writes through a temporary file and validates the cached PNG.
 */
public final class PanoramaThumbnails {
	private static final int THUMBNAIL_SIZE = 256;
	private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

	private PanoramaThumbnails() {
	}

	/** The cached preview for any preset, or null when it cannot be produced. */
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

	/** Face _1 of the vanilla panorama, used for the BUILTIN fallback preset. */
	public static Path builtinPath(PanoramaPreset preset) {
		if (preset.isCustom() || preset.isFolder() || preset.isStatic() || preset.isResourcePack()) {
			return null;
		}

		return cachedThumbnail(
				"builtin_" + PanoramaLibrary.safeToken(preset.id()) + "_" + cacheTag() + "_1.png",
				-1L,
				target -> {
					try (NativeImage face = VanillaPanorama.readFace(Minecraft.getInstance().getResourceManager(), 1)) {
						writeThumbnail(face, target);
					}
				},
				builtinSourceTag());
	}

	/** Face _1 of a version folder. */
	public static Path folderPath(PanoramaPreset preset) {
		Path directory = preset.directory();

		if (directory == null) {
			return null;
		}

		try {
			Path source = PanoramaLibrary.faceFiles(directory).get(1);
			return cachedThumbnail(
					"folder_" + PanoramaLibrary.safeToken(preset.id()) + "_" + cacheTag() + ".png",
					lastModifiedMillis(source),
					target -> {
						try (InputStream stream = Files.newInputStream(source)) {
							writeThumbnail(stream, target);
						}
					},
					"");
		} catch (IOException | RuntimeException exception) {
			PanoramaEngine.LOGGER.warn("Could not create a thumbnail for the folder {}", directory, exception);
			return null;
		}
	}

	/** Face _1 of a custom archive. */
	public static Path customPath(PanoramaPreset preset) {
		Path archive = preset.archive();

		if (archive == null || !Files.isRegularFile(archive)) {
			return null;
		}

		String name = customCacheName(archive);
		return cachedThumbnail(
				name,
				lastModifiedMillis(archive),
				target -> {
					try (ZipFile zip = new ZipFile(archive.toFile())) {
						List<ZipEntry> entries = ZipCubeMapTexture.imageEntries(zip, archive);

						try (InputStream stream = zip.getInputStream(entries.get(1))) {
							writeThumbnail(stream, target);
						}
					}
				},
				"");
	}

	/** The still image scaled into the cache, keeping the source aspect ratio. */
	public static Path stillPath(PanoramaPreset preset) {
		if (preset.image() != null) {
			Path source = preset.image();

			if (source == null || !Files.isRegularFile(source)) {
				return null;
			}

			return cachedThumbnail(
					"still_" + PanoramaLibrary.safeToken(preset.id()) + "_" + cacheTag() + ".png",
					lastModifiedMillis(source),
					target -> {
						try (InputStream stream = Files.newInputStream(source)) {
							writeThumbnail(stream, target);
						}
					},
					"");
		}

		return cachedThumbnail(
				"still_" + PanoramaLibrary.safeToken(preset.id()) + "_" + cacheTag() + ".png",
				-1L,
				target -> {
					try (InputStream stream = ResourcePackPanoramas.openStatic(preset.packId())) {
						writeThumbnail(stream, target);
					}
				},
				packSourceTag(preset));
	}

	/** The first decodable video frame, keyed by modification time. */
	public static Path videoPath(PanoramaPreset preset) {
		Path source = preset.video();

		if (source == null || !WaterMediaSupport.installed()) {
			return null;
		}

		Path playback = source;
		long modified = lastModifiedMillis(playback);
		String name = "video3_" + PanoramaLibrary.safeToken(preset.id()) + "_" + cacheTag() + "_" + modified + ".png";
		return cachedThumbnail(
				name,
				modified,
				target -> {
					try (NativeImage frame = VideoFrames.firstFrame(playback, THUMBNAIL_SIZE, THUMBNAIL_SIZE)) {
						writeThumbnail(frame, target);
					}
				},
				"");
	}

	/** Face _1 from a resource pack panorama; a changed pack description invalidates the cache. */
	public static Path packPath(PanoramaPreset preset) {
		return cachedThumbnail(
				"pack_" + PanoramaLibrary.safeToken(preset.id()) + "_" + cacheTag() + "_1.png",
				-1L,
				target -> {
					try (InputStream stream = ResourcePackPanoramas.openFace(preset.packId(), 1)) {
						writeThumbnail(stream, target);
					}
				},
				packSourceTag(preset));
	}

	/**
	 * Returns a usable cached PNG or creates it through {@code generator}. A non-negative
	 * {@code sourceMillis} invalidates the cache when the source is newer; a non-empty
	 * {@code sourceTag} is stored next to the cache and invalidates it when the tag changes
	 * (used for pack/video sources that have no single file timestamp).
	 */
	private static Path cachedThumbnail(String fileName, long sourceMillis, ThumbnailWriter generator, String sourceTag) {
		try {
			Path directory = thumbnailDirectory();
			Path target = directory.resolve(fileName);
			Path tag = tagFile(target);

			if (isCacheValid(target, sourceMillis, sourceTag, tag)) {
				return target;
			}

			Path temporary = target.resolveSibling(target.getFileName() + ".tmp");

			try {
				generator.write(temporary);
				Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
				writeSourceTag(tag, sourceTag);
			} finally {
				Files.deleteIfExists(temporary);
			}

			return Files.isRegularFile(target) ? target : null;
		} catch (IOException | RuntimeException exception) {
			PanoramaEngine.LOGGER.warn("Could not create a thumbnail for {}", fileName, exception);
			return null;
		}
	}

	private interface ThumbnailWriter {
		void write(Path target) throws IOException;
	}

	private static boolean isCacheValid(Path target, long sourceMillis, String sourceTag, Path tagFile) {
		try {
			if (!Files.isRegularFile(target) || Files.size(target) <= 0L || !isPng(target)) {
				return false;
			}

			if (sourceMillis >= 0L && Files.getLastModifiedTime(target).toMillis() < sourceMillis) {
				return false;
			}

			if (!sourceTag.isEmpty()) {
				return Files.isRegularFile(tagFile) && sourceTag.equals(Files.readString(tagFile));
			}

			return true;
		} catch (IOException exception) {
			return false;
		}
	}

	private static Path tagFile(Path target) {
		return target.resolveSibling(target.getFileName() + ".src");
	}

	private static void writeSourceTag(Path tagFile, String sourceTag) {
		if (sourceTag.isEmpty()) {
			return;
		}

		try {
			Files.writeString(tagFile, sourceTag);
		} catch (IOException exception) {
			PanoramaEngine.LOGGER.debug("Could not write thumbnail source tag {}", tagFile, exception);
		}
	}

	private static long lastModifiedMillis(Path source) {
		try {
			FileTime time = Files.getLastModifiedTime(source);
			return time.toMillis();
		} catch (IOException exception) {
			return -1L;
		}
	}

	/** A tag for resource-pack thumbnails: pack id plus the pack's description text. */
	private static String packSourceTag(PanoramaPreset preset) {
		try {
			net.minecraft.server.packs.repository.PackRepository repository = Minecraft.getInstance().getResourcePackRepository();
			net.minecraft.server.packs.repository.Pack pack = repository == null ? null : repository.getPack(preset.packId());
			if (pack != null) {
				return "pack:" + pack.getId() + ":" + pack.getDescription().getString();
			}
		} catch (RuntimeException exception) {
			PanoramaEngine.LOGGER.debug("Could not compute the resource pack tag for {}", preset.id(), exception);
		}
		return "pack:" + preset.packId();
	}

	private static String builtinSourceTag() {
		return "builtin:" + PanoramaLibrary.currentVersion();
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