package panorama.engine.client;

import java.util.Optional;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

/**
 * Optional WATERMeDIA integration boundary. This class only references FabricLoader and a
 * nested bridge that is loaded after the mod ids have been confirmed; the game starts normally
 * when WATERMeDIA is not installed.
 */
public final class WaterMediaSupport {
	public static final String MOD_ID = "watermedia";
	public static final String BINARIES_MOD_ID = "watermedia_binaries";
	/** Supported range shared by both companion mods, matching fabric.mod.json. */
	public static final String SUPPORTED_RANGE = ">=3.0.4 <3.1";
	private static volatile Boolean installed;
	private static volatile String incompatibleReason;

	private WaterMediaSupport() {
	}

	/** True when both WATERMeDIA and its required Binaries companion are installed in the supported range. */
	public static boolean installed() {
		Boolean cached = installed;
		if (cached != null) {
			return cached;
		}

		boolean api = FabricLoader.getInstance().isModLoaded(MOD_ID);
		boolean binaries = FabricLoader.getInstance().isModLoaded(BINARIES_MOD_ID);
		boolean result = api && binaries;

		if (result) {
			VersionPredicate range = supportedRange();

			if (range == null) {
				incompatibleReason = "version_range";
				result = false;
			} else {
				String apiVersion = version(MOD_ID);
				String binVersion = version(BINARIES_MOD_ID);
				boolean apiSupported = supports(range, apiVersion);
				boolean binariesSupported = supports(range, binVersion);

				if (!apiSupported || !binariesSupported) {
					incompatibleReason = "version_range";
					PanoramaLogger.warnOnce("watermedia-old", "WATERMeDIA " + apiVersion + " / Binaries " + binVersion + " is outside the supported range " + SUPPORTED_RANGE + "; update both; video panoramas are disabled");
					result = false;
				}
			}
		}

		if (!api) {
			PanoramaLogger.warnOnce("watermedia-absent", "WATERMeDIA is not installed; video panoramas are disabled. The mod and all non-video panoramas still work");
		} else if (!binaries) {
			PanoramaLogger.warnOnce("watermedia-binaries-absent", "WATERMeDIA: Binaries is not installed; video panoramas cannot be decoded. Install both WATERMeDIA and WATERMeDIA: Binaries " + SUPPORTED_RANGE);
		}

		if (result) {
			installed = Boolean.TRUE;
		}
		return result;
	}

	/** True when both mods are present but at least one is outside the supported version range. */
	public static boolean incompatible() {
		return !installed() && incompatibleReason != null;
	}

	private static VersionPredicate supportedRange() {
		try {
			return VersionPredicate.parse(SUPPORTED_RANGE);
		} catch (VersionParsingException | RuntimeException exception) {
			PanoramaLogger.warnOnce("watermedia-range", "Could not parse the supported WATERMeDIA range " + SUPPORTED_RANGE);
			return null;
		}
	}

	private static String version(String modId) {
		Optional<ModMetadata> metadata = FabricLoader.getInstance().getModContainer(modId).map(container -> container.getMetadata());
		return metadata.map(value -> value.getVersion().getFriendlyString()).orElse("0.0.0");
	}

	/** Visible for the pure-Java harness; compares a friendly version string against the supported range. */
	static boolean supports(VersionPredicate range, String friendlyVersion) {
		try {
			Version parsed = Version.parse(friendlyVersion);
			return range.test(parsed);
		} catch (VersionParsingException | RuntimeException exception) {
			return false;
		}
	}

	/** Public runtime readiness flags; loaded only after installed() confirms both ids. */
	public static boolean available() {
		if (!installed()) {
			return false;
		}
		try {
			return WaterMediaBridge.isReady();
		} catch (Throwable failure) {
			PanoramaLogger.warnOnce("watermedia-readiness-failure", "WATERMeDIA is installed but not initialized yet: " + failure.getClass().getSimpleName());
			return false;
		}
	}

	public static String statusMessage() {
		if (!installed()) {
			return incompatible() ? "incompatible" : "needs_watermedia";
		}
		if (!available()) {
			return "watermedia_loading";
		}
		return "ready";
	}


	/** Direct typed bridge; only loaded after the mod ids/versions are verified. */
	private static final class WaterMediaBridge {
		private static boolean isReady() {
			return org.watermedia.WaterMedia.loaded() && org.watermedia.api.codecs.CodecsAPI.ffmpegLoaded();
		}
	}
}