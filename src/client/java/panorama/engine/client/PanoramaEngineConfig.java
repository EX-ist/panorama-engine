package panorama.engine.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.loader.api.FabricLoader;

import panorama.engine.PanoramaEngine;

/**
 * JSON config: the selected panorama plus the behaviour switches shown on the Options tab.
 * A config written by the previous panorama-switcher layout is read once and migrated.
 */
public final class PanoramaEngineConfig {
	/** How the panorama is chosen when the game starts. */
	public enum LaunchMode {
		/** Keep the panorama selected last time. */
		DEFAULT,
		/** Pick another built-in panorama once per game start. */
		RANDOM;

		public String id() {
			return this.name().toLowerCase(Locale.ROOT);
		}

		static LaunchMode parse(String raw) {
			if (raw != null) {
				for (LaunchMode mode : values()) {
					if (mode.id().equalsIgnoreCase(raw)) {
						return mode;
					}
				}
			}

			return DEFAULT;
		}
	}

	/** Minimum and maximum auto-switch delay offered by the slider, in minutes. */
	public static final int MIN_INTERVAL = 1;
	public static final int MAX_INTERVAL = 60;
	private static final int DEFAULT_INTERVAL = 5;
	/** Blur/pixelation strength bounds shown by the slider. */
	public static final int MIN_BLUR_STRENGTH = 0;
	public static final int MAX_BLUR_STRENGTH = 100;

	private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("panorama-engine.json");
	private static final Path LEGACY_CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("panorama-switcher.json");

	private static String selectedId = PanoramaPresets.DEFAULT_ID;
	private static boolean enabled = true;
	private static LaunchMode launchMode = LaunchMode.DEFAULT;
	private static boolean autoSwitch;
	private static boolean staticBackground = true;
	private static boolean mousePanorama = true;
	private static int intervalMinutes = DEFAULT_INTERVAL;
	private static int blurStrength = MIN_BLUR_STRENGTH;
	private static PanoramaBlurType blurType = PanoramaBlurType.GAUSSIAN;
	private static boolean loaded;

	private PanoramaEngineConfig() {
	}

	public static String selectedId() {
		ensureLoaded();
		return selectedId;
	}

	public static void setSelectedId(String id) {
		ensureLoaded();
		selectedId = id;
		save();
	}

	public static boolean enabled() {
		ensureLoaded();
		return enabled;
	}

	public static void setEnabled(boolean value) {
		ensureLoaded();
		enabled = value;
		save();
	}

	public static LaunchMode launchMode() {
		ensureLoaded();
		return launchMode;
	}

	public static void setLaunchMode(LaunchMode mode) {
		ensureLoaded();
		launchMode = mode != null ? mode : LaunchMode.DEFAULT;
		save();
	}

	public static boolean autoSwitch() {
		ensureLoaded();
		return autoSwitch;
	}

	public static void setAutoSwitch(boolean value) {
		ensureLoaded();
		autoSwitch = value;
		save();
	}

	public static boolean staticBackground() {
		ensureLoaded();
		return staticBackground;
	}

	public static void setStaticBackground(boolean value) {
		ensureLoaded();
		staticBackground = value;
		save();
	}

	public static boolean mousePanorama() {
		ensureLoaded();
		return mousePanorama;
	}

	public static void setMousePanorama(boolean value) {
		ensureLoaded();
		mousePanorama = value;
		save();
	}

	public static int intervalMinutes() {
		ensureLoaded();
		return intervalMinutes;
	}

	public static void setIntervalMinutes(int minutes) {
		ensureLoaded();
		intervalMinutes = Math.max(MIN_INTERVAL, Math.min(MAX_INTERVAL, minutes));
		save();
	}

	public static int blurStrength() {
		ensureLoaded();
		return blurStrength;
	}

	public static void setBlurStrength(int value) {
		ensureLoaded();
		blurStrength = Math.max(MIN_BLUR_STRENGTH, Math.min(MAX_BLUR_STRENGTH, value));
		save();
	}

	public static PanoramaBlurType blurType() {
		ensureLoaded();
		return blurType;
	}

	public static void setBlurType(PanoramaBlurType value) {
		ensureLoaded();
		blurType = value != null ? value : PanoramaBlurType.GAUSSIAN;
		save();
	}

	private static void ensureLoaded() {
		if (!loaded) {
			load();
		}
	}

	private static void load() {
		loaded = true;
		boolean legacy = false;
		Path source = CONFIG_PATH;

		if (!Files.isRegularFile(CONFIG_PATH)) {
			if (!Files.isRegularFile(LEGACY_CONFIG_PATH)) {
				return;
			}

			source = LEGACY_CONFIG_PATH;
			legacy = true;
		}

		boolean needsSave = false;

		try {
			JsonObject json = JsonParser.parseString(Files.readString(source)).getAsJsonObject();

			if (json.has("panorama")) {
				String raw = stringValue(json, "panorama", PanoramaPresets.DEFAULT_ID);
				String migrated = migrate(raw);

				if (PanoramaPresets.byId(migrated) != null) {
					selectedId = migrated;
					needsSave = legacy || !migrated.equals(raw);
				}
			}

			enabled = booleanValue(json, "enabled", enabled);
			launchMode = LaunchMode.parse(stringValue(json, "launch", launchMode.id()));
			autoSwitch = booleanValue(json, "autoSwitch", autoSwitch);
			staticBackground = booleanValue(json, "staticBackground", staticBackground);
			mousePanorama = booleanValue(json, "mousePanorama", mousePanorama);

			int interval = intValue(json, "intervalMinutes", intervalMinutes);
			intervalMinutes = Math.max(MIN_INTERVAL, Math.min(MAX_INTERVAL, interval));

			blurStrength = Math.max(MIN_BLUR_STRENGTH, Math.min(MAX_BLUR_STRENGTH, intValue(json, "blurStrength", blurStrength)));
			blurType = PanoramaBlurType.parse(stringValue(json, "blurType", blurType.id()));

			if (needsSave) {
				PanoramaEngine.LOGGER.info("Migrated panorama selection {} to {}", source, selectedId);
				save();
			}
		} catch (IOException | RuntimeException exception) {
			PanoramaEngine.LOGGER.warn("Could not read {}", source, exception);
		}
	}

	private static String stringValue(JsonObject json, String key, String fallback) {
		JsonElement element = json.get(key);

		if (element == null || !element.isJsonPrimitive()) {
			return fallback;
		}

		try {
			return element.getAsString();
		} catch (RuntimeException exception) {
			return fallback;
		}
	}

	private static boolean booleanValue(JsonObject json, String key, boolean fallback) {
		JsonElement element = json.get(key);

		if (element == null || !element.isJsonPrimitive()) {
			return fallback;
		}

		try {
			return element.getAsBoolean();
		} catch (RuntimeException exception) {
			return fallback;
		}
	}

	private static int intValue(JsonObject json, String key, int fallback) {
		JsonElement element = json.get(key);

		if (element == null || !element.isJsonPrimitive()) {
			return fallback;
		}

		try {
			return element.getAsInt();
		} catch (RuntimeException exception) {
			return fallback;
		}
	}

	/**
	 * Maps the ids used by older releases (v1_21_4, be_preview, ...) to the folder-based ids.
	 * A currently valid selection is never rewritten: that is what makes the default launch
	 * option keep the panorama chosen before the game was closed. Ids whose source may only be
	 * available after a later resource-pack scan are also kept as-is; load() falls back to the
	 * current release in memory when it cannot resolve them, without overwriting the file.
	 */
	private static String migrate(String id) {
		if (id == null || id.isBlank()) {
			return PanoramaPresets.DEFAULT_ID;
		}

		if (PanoramaPresets.DEFAULT_ID.equals(id) || PanoramaPresets.LEGACY_ID.equals(id)) {
			return PanoramaPresets.DEFAULT_ID;
		}

		if (PanoramaPresets.byId(id) != null) {
			return id;
		}

		if (hasManagedPrefix(id)) {
			return id;
		}

		if (id.startsWith("v") && id.indexOf('_') > 1) {
			String candidate = "vanilla/" + id.substring(1).replace('_', '.');

			if (PanoramaLibrary.byId(candidate) != null) {
				return candidate;
			}

			return PanoramaPresets.DEFAULT_ID;
		}

		String special = "special/" + id;

		if (PanoramaLibrary.byId(special) != null) {
			return special;
		}

		return PanoramaPresets.DEFAULT_ID;
	}

	private static boolean hasManagedPrefix(String id) {
		return id.startsWith("vanilla/")
				|| id.startsWith("special/")
				|| id.startsWith("zip:")
				|| id.startsWith("image:")
				|| id.startsWith("video:")
				|| id.startsWith("pack:")
				|| id.startsWith("packimage:");
	}

	private static void save() {
		JsonObject json = new JsonObject();
		json.addProperty("panorama", selectedId);
		json.addProperty("enabled", enabled);
		json.addProperty("launch", launchMode.id());
		json.addProperty("autoSwitch", autoSwitch);
		json.addProperty("staticBackground", staticBackground);
		json.addProperty("mousePanorama", mousePanorama);
		json.addProperty("intervalMinutes", intervalMinutes);
		json.addProperty("blurStrength", blurStrength);
		json.addProperty("blurType", blurType.id());

		try {
			Files.createDirectories(CONFIG_PATH.getParent());
			Files.writeString(CONFIG_PATH, new GsonBuilder().setPrettyPrinting().create().toJson(json));
		} catch (IOException exception) {
			PanoramaEngine.LOGGER.warn("Could not write {}", CONFIG_PATH, exception);
		}
	}
}
