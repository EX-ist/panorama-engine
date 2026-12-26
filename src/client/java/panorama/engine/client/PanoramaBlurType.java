package panorama.engine.client;

import java.util.Locale;

import dev.isxander.yacl3.api.NameableEnum;
import net.minecraft.network.chat.Component;

/** Panorama effect applied to the background texture: a blur or a pixelation. */
public enum PanoramaBlurType implements NameableEnum {
	GAUSSIAN,
	PIXELATE;

	public String id() {
		return this.name().toLowerCase(Locale.ROOT);
	}

	public static PanoramaBlurType parse(String raw) {
		if (raw != null) {
			for (PanoramaBlurType type : values()) {
				if (type.id().equalsIgnoreCase(raw)) {
					return type;
				}
			}
		}

		return GAUSSIAN;
	}

	@Override
	public Component getDisplayName() {
		return Component.translatable("panorama-engine.option.blur_type." + id());
	}
}
