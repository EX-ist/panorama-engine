package panorama.engine.client;

import java.io.IOException;
import java.io.InputStream;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Cube map whose six faces are ordinary client resources resolved by the resource manager.
 * Used for built-in presets that ship their own texture key instead of the vanilla slot.
 */
public final class ResourceManagerCubeMapTexture extends FaceCubeMapTexture {
	private final ResourceLocation base;

	public ResourceManagerCubeMapTexture(ResourceLocation id, ResourceLocation base) {
		super(id);
		this.base = base;
	}

	@Override
	protected NativeImage readFace(ResourceManager resourceManager, int index) throws IOException {
		ResourceLocation faceId = this.base.withSuffix("_" + index + ".png");
		Resource resource = resourceManager.getResource(faceId)
				.orElseThrow(() -> new IOException("No panorama face " + faceId + " for " + this.base));

		try (InputStream stream = resource.open()) {
			return PanoramaImages.read(stream);
		}
	}

	@Override
	protected String sourceDescription() {
		return this.base.toString();
	}
}
