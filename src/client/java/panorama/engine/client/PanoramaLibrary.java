package panorama.engine.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;

import panorama.engine.PanoramaEngine;

/**
 * Discovers the panorama folders shipped inside the mod:
 * {@code assets/panorama-engine/textures/panorama/<Vanilla|Special>/<name>/<0..5}.png}.
 *
 * The resource manager cannot enumerate these folders because resource identifiers only
 * accept lowercase characters, while the folder names follow the user-facing spelling
 * ({@code Vanilla}, {@code Special}). The mod container's file system is used instead, so a
 * new version folder is picked up without any code or language change.
 */
public final class PanoramaLibrary {
	static final String ASSET_ROOT = "assets/panorama-engine/textures/panorama";
	static final String VANILLA_DIRECTORY = "Vanilla";
	static final String SPECIAL_DIRECTORY = "Special";
	static final int FACE_COUNT = 6;

	private static volatile List<PanoramaPreset> presets;
	private static volatile boolean scanned;

	private PanoramaLibrary() {
	}

	/** The Minecraft version the mod is running on, e.g. {@code 26.3}. */
	public static String currentVersion() {
		return SharedConstants.getCurrentVersion().name();
	}

	/** Every discovered preset: the current release first, then Vanilla, then Special. */
	public static List<PanoramaPreset> all() {
		if (!scanned) {
			synchronized (PanoramaLibrary.class) {
				if (!scanned) {
					presets = List.copyOf(scan());
					scanned = true;
				}
			}
		}

		return presets;
	}

	public static PanoramaPreset current() {
		return all().get(0);
	}

	public static List<PanoramaPreset> forCategory(PanoramaCategory category) {
		return all().stream().filter(preset -> preset.category() == category).toList();
	}

	public static PanoramaPreset byId(String id) {
		if (id == null) {
			return null;
		}

		for (PanoramaPreset preset : all()) {
			if (preset.id().equals(id)) {
				return preset;
			}
		}

		return null;
	}

	/**
	 * Returns the six face files of a version folder in face order. The file-name order is
	 * the face order, matching the vanilla panorama_0..5 numbering.
	 */
	public static List<Path> faceFiles(Path directory) throws IOException {
		List<Path> files;

		try (Stream<Path> stream = Files.list(directory)) {
			files = stream
				.filter(Files::isRegularFile)
				.filter(path -> isImage(path.getFileName().toString()))
				.sorted((left, right) -> naturalCompare(left.getFileName().toString(), right.getFileName().toString()))
				.toList();
		}

		if (files.size() != FACE_COUNT) {
			throw new IOException("Expected exactly " + FACE_COUNT + " png/jpg images in " + directory + ", found " + files.size());
		}

		return files;
	}

	private static List<PanoramaPreset> scan() {
		List<PanoramaPreset> result = new ArrayList<>();
		String version = currentVersion();
		Path root = assetRoot().orElse(null);

		if (root == null) {
			PanoramaEngine.LOGGER.warn("Panorama asset folder {} was not found; only the current-release panorama is available", ASSET_ROOT);
			result.add(currentRelease(version, null));
			return result;
		}

		List<PanoramaPreset> vanilla = new ArrayList<>();
		PanoramaPreset[] current = new PanoramaPreset[1];
		scanCategory(root.resolve(VANILLA_DIRECTORY), PanoramaCategory.VANILLA, version, vanilla, current);

		List<PanoramaPreset> special = new ArrayList<>();
		scanCategory(root.resolve(SPECIAL_DIRECTORY), PanoramaCategory.SPECIAL, version, special, null);

		result.add(current[0] != null ? current[0] : currentRelease(version, null));
		vanilla.sort(PanoramaLibrary::comparePresets);
		special.sort(PanoramaLibrary::comparePresets);
		result.addAll(vanilla);
		result.addAll(special);
		PanoramaEngine.LOGGER.info("Discovered {} panorama preset(s) below {}", result.size(), root);
		return result;
	}

	private static void scanCategory(Path directory, PanoramaCategory category, String version, List<PanoramaPreset> out, PanoramaPreset[] current) {
		if (!Files.isDirectory(directory)) {
			PanoramaEngine.LOGGER.warn("Panorama category folder {} is missing", directory);
			return;
		}

		for (Path child : childDirectories(directory)) {
			String name = child.getFileName().toString();

			if (faceFilesOrNull(child) == null) {
				continue;
			}

			boolean isCurrent = category == PanoramaCategory.VANILLA && name.equals(version);
			String id = isCurrent ? PanoramaPresets.DEFAULT_ID : idFor(category, name);
			PanoramaPreset preset = PanoramaPreset.folder(id, textureId(category, name), category, name, child);

			if (isCurrent) {
				if (current != null) {
					current[0] = preset;
				}
			} else {
				out.add(preset);
			}
		}
	}

	private static PanoramaPreset currentRelease(String version, Path directory) {
		if (directory != null) {
			return PanoramaPreset.folder(PanoramaPresets.DEFAULT_ID, textureId(PanoramaCategory.VANILLA, version), PanoramaCategory.VANILLA, version, directory);
		}

		return PanoramaPreset.builtin(PanoramaPresets.DEFAULT_ID, PanoramaPresets.VANILLA_TEXTURE, PanoramaCategory.VANILLA);
	}

	private static List<Path> childDirectories(Path directory) {
		try (Stream<Path> stream = Files.list(directory)) {
			return stream
				.filter(Files::isDirectory)
				.sorted(Comparator.comparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER))
				.toList();
		} catch (IOException exception) {
			PanoramaEngine.LOGGER.warn("Could not list {}", directory, exception);
			return List.of();
		}
	}

	private static List<Path> faceFilesOrNull(Path directory) {
		try {
			return faceFiles(directory);
		} catch (IOException exception) {
			PanoramaEngine.LOGGER.warn("Skipping panorama folder {}: {}", directory, exception.getMessage());
			return null;
		}
	}

	private static Optional<Path> assetRoot() {
		Optional<ModContainer> container = FabricLoader.getInstance().getModContainer(PanoramaEngine.MOD_ID);
		Optional<Path> direct = container.flatMap(mod -> mod.findPath(ASSET_ROOT));

		if (direct.isPresent()) {
			return direct;
		}

		if (container.isPresent()) {
			for (Path root : container.get().getRootPaths()) {
				Path candidate = root.resolve(ASSET_ROOT);

				if (Files.isDirectory(candidate)) {
					return Optional.of(candidate);
				}
			}
		}

		return Optional.empty();
	}

	private static String idFor(PanoramaCategory category, String name) {
		return (category == PanoramaCategory.VANILLA ? "vanilla/" : "special/") + name;
	}

	private static Identifier textureId(PanoramaCategory category, String name) {
		String namespace = category.name().toLowerCase(Locale.ROOT);
		String hash = Integer.toHexString((category.name() + "/" + name).hashCode());
		return PanoramaEngine.id("textures/preset/" + namespace + "/" + safeToken(name) + "_" + hash);
	}

	static String safeToken(String value) {
		String safe = value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
		return safe.isEmpty() ? "preset" : safe;
	}

	private static boolean isImage(String name) {
		String lower = name.toLowerCase(Locale.ROOT);
		return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg");
	}

	private static int comparePresets(PanoramaPreset left, PanoramaPreset right) {
		return compareNames(labelOf(left), labelOf(right));
	}

	private static String labelOf(PanoramaPreset preset) {
		return preset.label() != null ? preset.label() : preset.id();
	}

	/**
	 * Version-like names (starting with a digit) are sorted newest first; everything else is
	 * sorted alphabetically. That keeps 26.4 above 26.3 above 1.21.11 while the Bedrock and
	 * April Fools panoramas keep a stable, readable order.
	 */
	static int compareNames(String left, String right) {
		boolean leftNumeric = !left.isEmpty() && Character.isDigit(left.charAt(0));
		boolean rightNumeric = !right.isEmpty() && Character.isDigit(right.charAt(0));

		if (leftNumeric != rightNumeric) {
			return leftNumeric ? -1 : 1;
		}

		if (leftNumeric) {
			return Integer.compare(0, naturalCompare(left, right));
		}

		return String.CASE_INSENSITIVE_ORDER.compare(left, right);
	}

	static int naturalCompare(String left, String right) {
		int i = 0;
		int j = 0;

		while (i < left.length() && j < right.length()) {
			char a = left.charAt(i);
			char b = right.charAt(j);

			if (Character.isDigit(a) && Character.isDigit(b)) {
				int startA = i;
				int startB = j;

				while (i < left.length() && Character.isDigit(left.charAt(i))) {
					i++;
				}

				while (j < right.length() && Character.isDigit(right.charAt(j))) {
					j++;
				}

				String numberA = stripLeadingZeros(left.substring(startA, i));
				String numberB = stripLeadingZeros(right.substring(startB, j));
				int comparison = Integer.compare(numberA.length(), numberB.length());

				if (comparison == 0) {
					comparison = numberA.compareTo(numberB);
				}

				if (comparison != 0) {
					return comparison;
				}
			} else {
				char lowerA = Character.toLowerCase(a);
				char lowerB = Character.toLowerCase(b);

				if (lowerA != lowerB) {
					return Character.compare(lowerA, lowerB);
				}

				i++;
				j++;
			}
		}

		return Integer.compare(left.length() - i, right.length() - j);
	}

	private static String stripLeadingZeros(String value) {
		int index = 0;

		while (index < value.length() - 1 && value.charAt(index) == '0') {
			index++;
		}

		return value.substring(index);
	}
}
