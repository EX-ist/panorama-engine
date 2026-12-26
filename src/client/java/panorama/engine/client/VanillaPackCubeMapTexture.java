package panorama.engine.client;

import java.io.IOException;
import java.util.List;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.CubeMapTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * A cube map loaded from the game's built-in pack rather than from the texture manager.
 * Never calls super.loadContents: the mixin on CubeMapTexture would otherwise recurse.
 */
public final class VanillaPackCubeMapTexture extends CubeMapTexture {
	public VanillaPackCubeMapTexture(Identifier id) {
		super(id);
	}

	@Override
	public TextureContents loadContents(ResourceManager resourceManager) throws IOException {
		List<NativeImage> faces = VanillaPanorama.readFaces(resourceManager);

		try {
			return PanoramaFaces.stack(faces, "the vanilla pack");
		} finally {
			for (NativeImage face : faces) {
				face.close();
			}
		}
	}
}
