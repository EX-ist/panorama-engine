package panorama.engine.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * A single still image used as the title-screen background. The source is either a file in
 * the game's panorama folder or a still image inside a selected resource pack. It extends
 * {@link DynamicTexture} so the image is uploaded to the GPU at construction time and the
 * texture manager keeps it alive until released.
 */
public final class StaticPanoramaTexture extends DynamicTexture {
	private final ResourceLocation resourceId;
	private final Path image;
	private final String packId;
	private final int width;
	private final int height;
	private volatile boolean failed;

	private StaticPanoramaTexture(ResourceLocation id, Path image, String packId, NativeImage pixels) {
		super(pixels);
		this.resourceId = id;
		this.image = image;
		this.packId = packId;
		this.width = pixels.getWidth();
		this.height = pixels.getHeight();
	}

	/** Reads, validates and effects the still image, returning a ready-to-register texture. */
	public static StaticPanoramaTexture load(ResourceLocation id, Path image) throws IOException {
		return create(id, image, null);
	}

	/** Reads the still image from a selected resource pack. */
	public static StaticPanoramaTexture load(ResourceLocation id, String packId) throws IOException {
		return create(id, null, packId);
	}

	private static StaticPanoramaTexture create(ResourceLocation id, Path image, String packId) throws IOException {
		NativeImage loaded = readImage(image, packId, id);

		try {
			int imageWidth = loaded.getWidth();
			int imageHeight = loaded.getHeight();

			if (imageWidth <= 0 || imageHeight <= 0) {
				throw new IOException("The still panorama " + id + " is empty");
			}

			PanoramaEffects.apply(loaded);
			StaticPanoramaTexture texture = new StaticPanoramaTexture(id, image, packId, loaded);
			loaded = null;
			return texture;
		} finally {
			if (loaded != null) {
				loaded.close();
			}
		}
	}

	private static NativeImage readImage(Path image, String packId, ResourceLocation id) throws IOException {
		if (image != null) {
			try (InputStream stream = Files.newInputStream(image)) {
				return PanoramaImages.read(stream);
			}
		}

		try (ResourcePackPanoramas.PackAccess access = ResourcePackPanoramas.openAccess(packId)) {
			ResourceLocation imageId = ResourcePackPanoramas.findStatic(access);

			if (imageId == null) {
				throw new IOException("The resource pack " + packId + " has no still panorama image");
			}

			try (InputStream stream = access.open(imageId)) {
				return PanoramaImages.read(stream);
			}
		}
	}

	public ResourceLocation resourceId() {
		return this.resourceId;
	}

	public boolean isUsable() {
		return !this.failed && this.width > 0 && this.height > 0;
	}

	public int width() {
		return this.width;
	}

	public int height() {
		return this.height;
	}
}
