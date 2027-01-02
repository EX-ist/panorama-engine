package panorama.engine.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.resources.ResourceLocation;

/** Public entry point for the panorama presets discovered from the mod, files, and packs. */
public final class PanoramaPresets {
	/**
	 * Id of the current-release preset. Its faces come from a {@code Vanilla/<version>} folder
	 * when one exists, otherwise from the vanilla title-screen texture slot.
	 */
	public static final String DEFAULT_ID = "current";

	/** Id written by versions before the folder-based layout; still accepted. */
	public static final String LEGACY_ID = "vanilla";

	/** The texture slot the vanilla title screen renders. */
	public static final ResourceLocation VANILLA_TEXTURE = ResourceLocation.withDefaultNamespace("textures/gui/title/background/panorama");

	private PanoramaPresets() {
	}

	public static PanoramaPreset current() {
		return PanoramaLibrary.current();
	}

	/** Every built-in preset: current release, then Vanilla, then Special. */
	public static List<PanoramaPreset> all() {
		return PanoramaLibrary.all();
	}

	/** A random built-in preset other than {@code currentId}, or {@code null} when none exists. */
	public static PanoramaPreset randomOther(String currentId) {
		List<PanoramaPreset> candidates = PanoramaLibrary.all().stream()
				.filter(preset -> !preset.id().equals(currentId))
				.toList();

		if (candidates.isEmpty()) {
			return null;
		}

		return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
	}

	/** Returns the presets of one tab; the custom tab is rescanned from files and packs. */
	public static List<PanoramaPreset> forCategory(PanoramaCategory category) {
		if (category == PanoramaCategory.CUSTOM) {
			List<PanoramaPreset> presets = new ArrayList<>(CustomPanoramas.scan());
			presets.addAll(ResourcePackPanoramas.scan());
			return List.copyOf(presets);
		}

		return PanoramaLibrary.forCategory(category);
	}

	public static PanoramaPreset byId(String id) {
		if (id == null) {
			return null;
		}

		if (LEGACY_ID.equals(id)) {
			return current();
		}

		PanoramaPreset preset = PanoramaLibrary.byId(id);

		if (preset != null) {
			return preset;
		}

		preset = CustomPanoramas.byId(id);

		if (preset != null) {
			return preset;
		}

		return ResourcePackPanoramas.byId(id);
	}
}
