package panorama.engine.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.isxander.yacl3.config.v2.api.ConfigClassHandler;
import dev.isxander.yacl3.config.v2.api.serializer.GsonConfigSerializerBuilder;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;

import panorama.engine.PanoramaEngine;

/**
 * JSON config: the selected panorama plus the behaviour switches shown on the Options tab.
 * Storage is delegated to YACL's {@code ConfigClassHandler} and Gson serializer; this class
 * keeps the historical public accessors, value clamping and the one-time migration from the
 * previous {@code panorama-switcher.json} layout.
 */
public final class PanoramaEngineConfig {
	/** How the panorama is chosen when the game starts. */
	public enum LaunchMode implements dev.isxander.yacl3.api.NameableEnum {
		/** Keep the panorama selected last time. */
		DEFAULT,
		/** Pick another built-in panorama once per game start. */
		RANDOM;

		public String id() {
			return this.name().toLowerCase(java.util.Locale.ROOT);
		}

		@Override
		public net.minecraft.network.chat.Component getDisplayName() {
			return net.minecraft.network.chat.Component.translatable("panorama-engine.option.launch." + id());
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
	private static final ConfigClassHandler<PanoramaConfigData> HANDLER = ConfigClassHandler.createBuilder(PanoramaConfigData.class)
			.id(ResourceLocation.fromNamespaceAndPath(PanoramaEngine.MOD_ID, "config"))
			.serializer(handler -> GsonConfigSerializerBuilder.create(handler)
					.setPath(CONFIG_PATH)
					.build())
			.build();
	private static boolean loaded;

	private PanoramaEngineConfig() {
	}

	private static void ensureLoaded() {
		if (loaded) {
			return;
		}

		synchronized (PanoramaEngineConfig.class) {
			if (!loaded) {
				load();
				loaded = true;
			}
		}
	}

	private static PanoramaConfigData data() {
		ensureLoaded();
		return HANDLER.instance();
	}

	public static String selectedId() {
		return data().panorama;
	}

	public static void setSelectedId(String id) {
		data().panorama = id == null ? PanoramaPresets.DEFAULT_ID : id;
		save();
	}

	public static boolean enabled() {
		return data().enabled;
	}

	public static void setEnabled(boolean value) {
		data().enabled = value;
		save();
	}

	public static LaunchMode launchMode() {
		return LaunchMode.parse(data().launch);
	}

	public static void setLaunchMode(LaunchMode mode) {
		data().launch = (mode != null ? mode : LaunchMode.DEFAULT).id();
		save();
	}

	public static boolean autoSwitch() {
		return data().autoSwitch;
	}

	public static void setAutoSwitch(boolean value) {
		data().autoSwitch = value;
		save();
	}

	public static boolean staticBackground() {
		return data().staticBackground;
	}

	public static void setStaticBackground(boolean value) {
		data().staticBackground = value;
		save();
	}

	public static boolean mousePanorama() {
		return data().mousePanorama;
	}

	public static void setMousePanorama(boolean value) {
		data().mousePanorama = value;
		save();
	}

	public static int intervalMinutes() {
		return clampInterval(data().intervalMinutes);
	}

	public static void setIntervalMinutes(int minutes) {
		data().intervalMinutes = clampInterval(minutes);
		save();
	}

	public static int blurStrength() {
		return clampStrength(data().blurStrength);
	}

	public static void setBlurStrength(int value) {
		data().blurStrength = clampStrength(value);
		save();
	}

	public static PanoramaBlurType blurType() {
		return PanoramaBlurType.parse(data().blurType);
	}

	public static void setBlurType(PanoramaBlurType value) {
		data().blurType = (value != null ? value : PanoramaBlurType.GAUSSIAN).id();
		save();
	}

	private static int clampInterval(int minutes) {
		return Math.max(MIN_INTERVAL, Math.min(MAX_INTERVAL, minutes));
	}

	private static int clampStrength(int value) {
		return Math.max(MIN_BLUR_STRENGTH, Math.min(MAX_BLUR_STRENGTH, value));
	}

	private static void load() {
		boolean legacy = false;
		Path source = CONFIG_PATH;

		if (!Files.isRegularFile(CONFIG_PATH) && Files.isRegularFile(LEGACY_CONFIG_PATH)) {
			source = LEGACY_CONFIG_PATH;
			legacy = true;
		}

		boolean needsSave = legacy;

		if (legacy) {
			readLegacySelection();
		}

		if (!legacy) {
			try {
				HANDLER.load();
			} catch (RuntimeException exception) {
				PanoramaEngine.LOGGER.warn("Could not read {}", CONFIG_PATH, exception);
			}
		}

		PanoramaConfigData data = HANDLER.instance();
		String raw = data.panorama;
		String migrated = migrate(raw);

		if (!java.util.Objects.equals(migrated, raw)) {
			data.panorama = migrated;
			needsSave = true;
		}

		int clampedInterval = clampInterval(data.intervalMinutes);
		if (clampedInterval != data.intervalMinutes) {
			data.intervalMinutes = clampedInterval;
			needsSave = true;
		}

		int clampedStrength = clampStrength(data.blurStrength);
		if (clampedStrength != data.blurStrength) {
			data.blurStrength = clampedStrength;
			needsSave = true;
		}

		if (needsSave) {
			if (legacy) {
				PanoramaEngine.LOGGER.info("Migrated panorama selection {} to {}", source, data.panorama);
			}
			HANDLER.save();
		}
	}

	/** Reads the old config file's keys directly through Gson; only fields that exist are taken. */
	private static void readLegacySelection() {
		try {
			JsonObject json = JsonParser.parseString(Files.readString(LEGACY_CONFIG_PATH)).getAsJsonObject();
			PanoramaConfigData data = HANDLER.instance();

			if (json.has("panorama") && json.get("panorama").isJsonPrimitive()) {
				data.panorama = json.get("panorama").getAsString();
			}

			if (json.has("enabled") && json.get("enabled").isJsonPrimitive()) {
				data.enabled = json.get("enabled").getAsBoolean();
			}

			if (json.has("launch") && json.get("launch").isJsonPrimitive()) {
				data.launch = json.get("launch").getAsString();
			}

			if (json.has("autoSwitch") && json.get("autoSwitch").isJsonPrimitive()) {
				data.autoSwitch = json.get("autoSwitch").getAsBoolean();
			}

			if (json.has("staticBackground") && json.get("staticBackground").isJsonPrimitive()) {
				data.staticBackground = json.get("staticBackground").getAsBoolean();
			}

			if (json.has("mousePanorama") && json.get("mousePanorama").isJsonPrimitive()) {
				data.mousePanorama = json.get("mousePanorama").getAsBoolean();
			}

			if (json.has("intervalMinutes") && json.get("intervalMinutes").isJsonPrimitive()) {
				data.intervalMinutes = json.get("intervalMinutes").getAsInt();
			}

			if (json.has("blurStrength") && json.get("blurStrength").isJsonPrimitive()) {
				data.blurStrength = json.get("blurStrength").getAsInt();
			}

			if (json.has("blurType") && json.get("blurType").isJsonPrimitive()) {
				data.blurType = json.get("blurType").getAsString();
			}
		} catch (RuntimeException | IOException exception) {
			PanoramaEngine.LOGGER.warn("Could not read legacy config {}", LEGACY_CONFIG_PATH, exception);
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
		try {
			HANDLER.save();
		} catch (RuntimeException exception) {
			PanoramaEngine.LOGGER.warn("Could not write {}", CONFIG_PATH, exception);
		}
	}
}