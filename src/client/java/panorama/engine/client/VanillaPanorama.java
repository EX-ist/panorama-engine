package panorama.engine.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.VanillaPackResources;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import panorama.engine.PanoramaEngine;

/**
 * Reads the title-screen panorama straight from the game's built-in pack, bypassing the
 * resource manager. Resource packs that replace the panorama therefore cannot influence the
 * current-release preset.
 *
 * <p>Development copies of the game ship 1x1 placeholder faces. Those are rejected and the
 * resource manager fallback is used, which keeps the development client usable.
 */
final class VanillaPanorama {
	private static final int MIN_USABLE_FACE = 64;
	private static boolean warnedAboutFallback;

	private VanillaPanorama() {
	}

	static List<NativeImage> readFaces(ResourceManager fallback) throws IOException {
		List<NativeImage> faces = new ArrayList<>(PanoramaLibrary.FACE_COUNT);

		try {
			for (int index = 0; index < PanoramaLibrary.FACE_COUNT; index++) {
				faces.add(readFace(fallback, index));
			}

			return faces;
		} catch (IOException | RuntimeException exception) {
			closeAll(faces);
			throw exception;
		}
	}

	static NativeImage readFace(ResourceManager fallback, int index) throws IOException {
		ResourceLocation id = PanoramaPresets.VANILLA_TEXTURE.withSuffix("_" + index + ".png");
		NativeImage fromVanilla = readFromVanillaPack(id);

		if (fromVanilla != null) {
			if (fromVanilla.getWidth() >= MIN_USABLE_FACE && fromVanilla.getHeight() >= MIN_USABLE_FACE) {
				return fromVanilla;
			}

			fromVanilla.close();
			warnFallback("face " + index + " in the vanilla pack is smaller than " + MIN_USABLE_FACE + "px");
		}

		Resource resource = fallback.getResource(id).orElse(null);

		if (resource == null) {
			throw new IOException("No panorama face " + id);
		}

		try (InputStream stream = resource.open()) {
			return NativeImage.read(stream);
		}
	}

	private static NativeImage readFromVanillaPack(ResourceLocation id) {
		Minecraft minecraft = Minecraft.getInstance();

		if (minecraft == null) {
			return null;
		}

		VanillaPackResources vanilla = minecraft.getVanillaPackResources();

		if (vanilla == null) {
			return null;
		}

		IoSupplier<InputStream> supplier = vanilla.getResource(PackType.CLIENT_RESOURCES, id);

		if (supplier == null) {
			return null;
		}

		try (InputStream stream = supplier.get()) {
			return NativeImage.read(stream);
		} catch (IOException | RuntimeException exception) {
			PanoramaEngine.LOGGER.warn("Could not read the built-in panorama face {}", id, exception);
			return null;
		}
	}

	private static void warnFallback(String reason) {
		if (warnedAboutFallback) {
			return;
		}

		warnedAboutFallback = true;
		PanoramaEngine.LOGGER.warn("The built-in panorama is not usable ({}); falling back to the resource manager", reason);
	}

	private static void closeAll(List<NativeImage> faces) {
		for (NativeImage face : faces) {
			face.close();
		}
	}
}