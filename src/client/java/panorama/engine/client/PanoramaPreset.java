package panorama.engine.client;

import java.nio.file.Path;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * One selectable title-screen panorama.
 *
 * @param id        stable id used in the config file
 * @param texture   texture key used by the texture manager and the thumbnail cache
 * @param category  tab the preset is listed under
 * @param label     display name taken from a folder, archive, image, video, or resource pack
 * @param archive   the .zip the faces are read from, or null
 * @param directory the asset folder the faces are read from, or null
 * @param image     the single still image, or null
 * @param video     the single video file, or null
 * @param packId    the resource pack id, or null
 * @param kind      where the pixels come from
 */
public record PanoramaPreset(
		String id,
		ResourceLocation texture,
		PanoramaCategory category,
		String label,
		Path archive,
		Path directory,
		Path image,
		Path video,
		String packId,
		Kind kind) {
	public enum Kind {
		BUILTIN,
		FOLDER,
		ARCHIVE,
		IMAGE,
		VIDEO,
		PACK_FACES,
		PACK_IMAGE
	}

	/** A panorama whose faces come from the vanilla title-screen texture slot. */
	public static PanoramaPreset builtin(String id, ResourceLocation texture, PanoramaCategory category) {
		return new PanoramaPreset(id, texture, category, null, null, null, null, null, null, Kind.BUILTIN);
	}

	/** A panorama whose six faces live in {@code directory} as six image files. */
	public static PanoramaPreset folder(String id, ResourceLocation texture, PanoramaCategory category, String label, Path directory) {
		return new PanoramaPreset(id, texture, category, label, null, directory, null, null, null, Kind.FOLDER);
	}

	/** A panorama read from a user-supplied .zip in the panorama folder. */
	public static PanoramaPreset custom(String id, ResourceLocation texture, String label, Path archive) {
		return new PanoramaPreset(id, texture, PanoramaCategory.CUSTOM, label, archive, null, null, null, null, Kind.ARCHIVE);
	}

	/** A panorama read from one still image in the panorama folder. */
	public static PanoramaPreset image(String id, ResourceLocation texture, String label, Path image) {
		return new PanoramaPreset(id, texture, PanoramaCategory.CUSTOM, label, null, null, image, null, null, Kind.IMAGE);
	}

	/** A panorama played from one video file in the panorama folder. */
	public static PanoramaPreset video(String id, ResourceLocation texture, String label, Path video) {
		return new PanoramaPreset(id, texture, PanoramaCategory.CUSTOM, label, null, null, null, video, null, Kind.VIDEO);
	}

	/** A six-face panorama read directly from a resource pack. */
	public static PanoramaPreset packFaces(String id, ResourceLocation texture, String label, String packId) {
		return new PanoramaPreset(id, texture, PanoramaCategory.CUSTOM, label, null, null, null, null, packId, Kind.PACK_FACES);
	}

	/** A still panorama read directly from a resource pack. */
	public static PanoramaPreset packImage(String id, ResourceLocation texture, String label, String packId) {
		return new PanoramaPreset(id, texture, PanoramaCategory.CUSTOM, label, null, null, null, null, packId, Kind.PACK_IMAGE);
	}

	public boolean isCustom() {
		return this.kind == Kind.ARCHIVE;
	}

	public boolean isFolder() {
		return this.kind == Kind.FOLDER;
	}

	public boolean isImage() {
		return this.kind == Kind.IMAGE;
	}

	public boolean isVideo() {
		return this.kind == Kind.VIDEO;
	}

	public boolean isStatic() {
		return this.kind == Kind.IMAGE || this.kind == Kind.PACK_IMAGE;
	}

	public boolean isResourcePack() {
		return this.kind == Kind.PACK_FACES || this.kind == Kind.PACK_IMAGE;
	}

	/**
	 * The name shown in the picker. Resource-pack entries carry a localised type note;
	 * still images and videos are marked as such; other built-in presets use a translation
	 * key when one exists (special panoramas) and fall back to the folder name.
	 */
	public Component name() {
		if (this.isResourcePack()) {
			String key = this.isStatic()
					? "panorama-engine.preset.resource_pack_static"
					: "panorama-engine.preset.resource_pack";
			return Component.translatable(key, this.label);
		}

		if (this.isVideo()) {
			return Component.translatable("panorama-engine.preset.video", this.label);
		}

		if (this.isImage()) {
			return Component.translatable("panorama-engine.preset.static_image", this.label);
		}

		if (this.isCustom()) {
			return Component.literal(this.label);
		}

		if (PanoramaPresets.DEFAULT_ID.equals(this.id)) {
			String version = this.label != null ? this.label : PanoramaLibrary.currentVersion();
			return Component.translatable("panorama-engine.preset.current", version);
		}

		String key = "panorama-engine.preset." + this.id;

		if (Language.getInstance().has(key)) {
			return Component.translatable(key);
		}

		return Component.literal(this.label != null ? this.label : this.id);
	}
}
