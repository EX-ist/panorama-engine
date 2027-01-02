package panorama.engine.client;

import java.io.IOException;
import java.io.InputStream;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Cube map whose six faces are read directly from a selected resource pack. The pack is
 * reopened on every face, so a resource reload picks up the current pack contents.
 */
public final class PackCubeMapTexture extends FaceCubeMapTexture {
	private final String packId;

	public PackCubeMapTexture(ResourceLocation id, String packId) {
		super(id);
		this.packId = packId;
	}

	@Override
	protected NativeImage readFace(ResourceManager resourceManager, int index) throws IOException {
		try (ResourcePackPanoramas.PackAccess access = ResourcePackPanoramas.openAccess(this.packId)) {
			ResourceLocation id = ResourcePackPanoramas.findFace(access, index);

			if (id == null) {
				throw new IOException("The resource pack " + this.packId + " has no panorama face " + index);
			}

			try (InputStream stream = access.open(id)) {
				return PanoramaImages.read(stream);
			}
		}
	}

	@Override
	protected String sourceDescription() {
		return "resource pack " + this.packId;
	}
}
