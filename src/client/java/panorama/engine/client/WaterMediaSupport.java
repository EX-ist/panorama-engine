package panorama.engine.client;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Optional WATERMeDIA integration boundary. This class only references FabricLoader and a
 * nested bridge that is loaded after the mod ids have been confirmed; the game starts normally
 * when WATERMeDIA is not installed.
 */
public final class WaterMediaSupport {
	public static final String MOD_ID = "watermedia";
	public static final String BINARIES_MOD_ID = "watermedia_binaries";
	public static final String MIN_VERSION = "3.0.4";
	private static volatile Boolean installed;

	private WaterMediaSupport() {
	}

	/** True when both WATERMeDIA and its required Binaries companion are installed at a compatible version. */
	public static boolean installed() {
		Boolean cached = installed;
		if (cached != null) {
			return cached;
		}

		boolean api = FabricLoader.getInstance().isModLoaded(MOD_ID);
		boolean binaries = FabricLoader.getInstance().isModLoaded(BINARIES_MOD_ID);
		boolean result = api && binaries;

		if (result) {
			try {
				String apiVersion = version(MOD_ID);
				String binVersion = version(BINARIES_MOD_ID);
				if (!atLeast(apiVersion, MIN_VERSION) || !atLeast(binVersion, MIN_VERSION)) {
					PanoramaLogger.warnOnce("watermedia-old", "WATERMeDIA " + apiVersion + " / Binaries " + binVersion + " is older than required " + MIN_VERSION + "; update both; video panoramas are disabled");
					result = false;
				}
			} catch (RuntimeException exception) {
				result = false;
				PanoramaLogger.warnOnce("watermedia-version", "Could not read WATERMeDIA versions; video panoramas are disabled");
			}
		}

		if (!api) {
			PanoramaLogger.warnOnce("watermedia-absent", "WATERMeDIA is not installed; video panoramas are disabled. The mod and all non-video panoramas still work");
		} else if (!binaries) {
			PanoramaLogger.warnOnce("watermedia-binaries-absent", "WATERMeDIA: Binaries is not installed; video panoramas cannot be decoded. Install both WATERMeDIA and WATERMeDIA: Binaries 3.0.4 or newer");
		}

		if (result) {
			installed = Boolean.TRUE;
		}
		return result;
	}

	private static String version(String modId) {
		return FabricLoader.getInstance().getModContainer(modId)
				.map(container -> container.getMetadata().getVersion().getFriendlyString())
				.orElse("0.0.0");
	}

	private static boolean atLeast(String actual, String minimum) {
		// Compare the numeric leading components; 3.0.4-beta and 3.0.4+26.3 both satisfy 3.0.4.
		int[] a = numbers(actual);
		int[] b = numbers(minimum);
		for (int i = 0; i < Math.max(a.length, b.length); i++) {
			int left = i < a.length ? a[i] : 0;
			int right = i < b.length ? b[i] : 0;
			if (left != right) {
				return left > right;
			}
		}
		return true;
	}

	private static int[] numbers(String text) {
		String[] parts = text.split("\\D+");
		int[] out = new int[Math.min(4, parts.length)];
		int count = 0;
		for (String part : parts) {
			if (part.isEmpty()) {
				continue;
			}
			if (count >= out.length) {
				break;
			}
			try {
				out[count++] = Integer.parseInt(part);
			} catch (NumberFormatException ignored) {
				break;
			}
		}
		return java.util.Arrays.copyOf(out, count);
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
			return "needs_watermedia";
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
