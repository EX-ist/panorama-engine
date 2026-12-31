package panorama.engine.client;

import java.util.Locale;

import net.minecraft.network.chat.Component;

/** Groups presets in the selection screen. */
public enum PanoramaCategory {
	/** Panoramas shipped by the Java Edition title screen. */
	VANILLA,
	/** April Fools snapshots and Bedrock/Dungeons panoramas. */
	SPECIAL,
	/** User supplied panoramas, read from the panorama folder in the game directory. */
	CUSTOM,
	/** Mod settings, split into the behavior and video & display groups inside this tab. */
	OPTIONS;

	public Component label() {
		return Component.translatable("panorama-engine.category." + this.name().toLowerCase(Locale.ROOT));
	}
}
