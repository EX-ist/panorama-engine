package panorama.engine.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * A single still image used as the title-screen background. The source is either a file in
 * the game's panorama folder or a still image inside a selected resource pack.
 */
public final class StaticPanoramaTexture extends ReloadableTexture {
	private final Path image;
	private final String packId;
	private volatile int width;
	private volatile int height;
	private volatile boolean failed;

	public StaticPanoramaTexture(Identifier id, Path image) {
		super(id);
		this.image = image;
		this.packId = null;
	}

	public StaticPanoramaTexture(Identifier id, String packId) {
		super(id);
		this.image = null;
		this.packId = packId;
	}

	@Override
	public TextureContents loadContents(ResourceManager resourceManager) throws IOException {
		NativeImage loaded = null;

		try {
			loaded = readImage();
			int imageWidth = loaded.getWidth();
			int imageHeight = loaded.getHeight();

			if (imageWidth <= 0 || imageHeight <= 0) {
				throw new IOException("The still panorama " + this.resourceId() + " is empty");
			}

			this.width = imageWidth;
			this.height = imageHeight;
			PanoramaEffects.apply(loaded);
			TextureContents contents = new TextureContents(
					loaded,
					new TextureMetadataSection(true, true, MipmapStrategy.AUTO, 0.0F));
			loaded = null;
			this.failed = false;
			return contents;
		} catch (IOException | RuntimeException exception) {
			this.failed = true;
			throw exception;
		} finally {
			if (loaded != null) {
				loaded.close();
			}
		}
	}

	private NativeImage readImage() throws IOException {
		if (this.image != null) {
			try (InputStream stream = Files.newInputStream(this.image)) {
				return PanoramaImages.read(stream);
			}
		}

		try (ResourcePackPanoramas.PackAccess access = ResourcePackPanoramas.openAccess(this.packId)) {
			Identifier id = ResourcePackPanoramas.findStatic(access);

			if (id == null) {
				throw new IOException("The resource pack " + this.packId + " has no still panorama image");
			}

			try (InputStream stream = access.open(id)) {
				return PanoramaImages.read(stream);
			}
		}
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
