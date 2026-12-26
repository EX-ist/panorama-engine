package panorama.engine.client;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import panorama.engine.PanoramaEngine;

/** Deduplicated logging helpers for optional integrations. */
final class PanoramaLogger {
	private static final Set<String> ONCE = ConcurrentHashMap.newKeySet();

	private PanoramaLogger() {
	}

	static void warnOnce(String key, String message) {
		if (ONCE.add(key)) {
			PanoramaEngine.LOGGER.warn(message);
		} else {
			PanoramaEngine.LOGGER.debug(message);
		}
	}

	static void infoOnce(String key, String message) {
		if (ONCE.add(key)) {
			PanoramaEngine.LOGGER.info(message);
		}
	}
}
