package panorama.engine.client;

import dev.isxander.yacl3.config.v2.api.SerialEntry;

/**
 * Plain data model for {@code config/panorama-engine.json}, stored through YACL's
 * {@code ConfigClassHandler}. Field names follow YACL's lowerCamelCase mapping and match the
 * historical JSON keys exactly, so existing configs keep loading.
 */
public final class PanoramaConfigData {
	@SerialEntry(required = false)
	public String panorama = PanoramaPresets.DEFAULT_ID;

	@SerialEntry(required = false)
	public boolean enabled = true;

	@SerialEntry(required = false)
	public String launch = PanoramaEngineConfig.LaunchMode.DEFAULT.id();

	@SerialEntry(required = false)
	public boolean autoSwitch = false;

	@SerialEntry(required = false)
	public boolean staticBackground = true;

	@SerialEntry(required = false)
	public boolean mousePanorama = true;

	@SerialEntry(required = false)
	public int intervalMinutes = 5;

	@SerialEntry(required = false)
	public int blurStrength = 0;

	@SerialEntry(required = false)
	public String blurType = "gaussian";
}
